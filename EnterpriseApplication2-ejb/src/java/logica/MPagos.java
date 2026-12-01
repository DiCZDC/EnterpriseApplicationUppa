package logica;

import dao.MetodoPagoFacade;
import dao.PagoFacade;
import dao.PlanFacade;
import dao.SuscripcionFacade;
import dao.UsuarioFacade;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import javax.json.Json;
import javax.json.JsonNumber;
import javax.json.JsonObject;
import javax.json.JsonString;
import javax.json.JsonValue;
import modelo.MetodoPago;
import modelo.MetodoPagoPK;
import modelo.Pago;
import modelo.PagoPK;
import modelo.Plan;
import modelo.Suscripcion;
import modelo.Usuario;

/**
 * H.U.13 (y H.U.10 con datos reales): contratación y cobro recurrente con Mercado Pago (suscripciones sin plan asociado).
 *
 * Flujo:
 *  1. contratar(): POST /preapproval (status pending) → se guarda la suscripción 'pendiente' → el usuario paga en init_point.
 *  2. Mercado Pago avisa por webhook (servlets/WebhookMercadoPago → procesarNotificacion) y redirige al usuario al back_url
 *     (vistas/facturacion/resultado.xhtml → sincronizar). Las dos vías consultan la API, nunca confían en lo recibido.
 *  3. Cada cobro mensual llega como "authorized payment" y se registra en pago (idempotente por referencia_pasarela).
 *
 * @author crstvbl
 */
@Stateless
@LocalBean
public class MPagos {

    private static final Logger LOG = Logger.getLogger(MPagos.class.getName());
    /** Prefijo de pago.referencia_pasarela para los cobros recurrentes (id del authorized payment). */
    private static final String PREFIJO_COBRO = "mp-ap-";

    @EJB
    private ClienteMercadoPago mp;
    @EJB
    private PlanFacade planFacade;
    @EJB
    private SuscripcionFacade suscripcionFacade;
    @EJB
    private PagoFacade pagoFacade;
    @EJB
    private MetodoPagoFacade metodoPagoFacade;
    @EJB
    private UsuarioFacade usuarioFacade;
    @EJB
    private SimuladorMercadoPago simulador;

    /**
     * Crea la suscripción en Mercado Pago y devuelve la URL de pago (init_point).
     *
     * @param urlBase URL pública de la app con el contexto (sin barra final), para el back_url
     */
    public String contratar(int idUsuario, int idPlan, String urlBase) throws UppaException {
        Usuario u = usuarioFacade.find(idUsuario);
        Plan plan = planFacade.find(idPlan);
        if (u == null || plan == null || !plan.getActivo()) {
            throw new UppaException("El plan seleccionado no está disponible.");
        }
        if (plan.getPrecio().signum() <= 0) {
            throw new UppaException("El plan " + plan.getNombre() + " es gratuito: no requiere pago.");
        }
        Suscripcion activa = suscripcionFacade.activa(idUsuario);
        if (activa != null && activa.getIdPlan().getPrecio().signum() > 0) {
            throw new UppaException("Ya tienes el plan " + activa.getIdPlan().getNombre()
                    + ". Cancélalo antes de contratar otro.");
        }

        String payerEmail = Configuracion.mercadoPagoPayerEmailPrueba() != null
                ? Configuracion.mercadoPagoPayerEmailPrueba() : u.getEmail();
        JsonObject cuerpo = Json.createObjectBuilder()
                .add("reason", "Úppa Plan " + plan.getNombre())
                .add("external_reference", "uppa-u" + idUsuario + "-p" + idPlan + "-"
                        + UUID.randomUUID().toString().substring(0, 8))
                .add("payer_email", payerEmail)
                .add("back_url", urlBase + "/faces/vistas/facturacion/resultado.xhtml")
                .add("auto_recurring", Json.createObjectBuilder()
                        .add("frequency", 1)
                        .add("frequency_type", "months")
                        .add("transaction_amount", plan.getPrecio())
                        .add("currency_id", plan.getMoneda().trim()))
                .add("status", "pending")
                .build();

        JsonObject r = mp.crearSuscripcion(cuerpo);
        String id = texto(r, "id");
        String initPoint = texto(r, "init_point");
        if (id == null || initPoint == null) {
            LOG.log(Level.WARNING, "Respuesta de POST /preapproval sin id o init_point: {0}", r);
            throw new UppaException("Mercado Pago no devolvió la URL de pago. Intenta de nuevo.");
        }

        // Los intentos anteriores que el usuario no terminó de pagar quedan cancelados en Úppa
        // (si luego se pagan, el webhook o la sincronización los reactivan según Mercado Pago)
        for (Suscripcion p : suscripcionFacade.delUsuarioEnEstado(idUsuario, Planes.SUSCRIPCION_PENDIENTE)) {
            p.setEstado(Planes.SUSCRIPCION_CANCELADA);
            suscripcionFacade.edit(p);
        }

        Suscripcion s = new Suscripcion(null, hoy(), Planes.SUSCRIPCION_PENDIENTE, true);
        s.setIdUsuario(u);
        s.setIdPlan(plan);
        s.setReferenciaPasarela(id);
        suscripcionFacade.create(s);
        LOG.info(() -> "Úppa MP: usuario " + idUsuario + " inicia el pago del plan " + plan.getNombre() + " (preapproval " + id + ")");
        return initPoint;
    }

    /** Cancela en Mercado Pago la suscripción activa (o pendiente) del usuario y la marca como cancelada. */
    public void cancelar(int idUsuario) throws UppaException {
        Suscripcion s = suscripcionFacade.activa(idUsuario);
        if (s == null) {
            s = suscripcionFacade.ultimaDelUsuario(idUsuario);
            if (s != null && !Planes.SUSCRIPCION_PENDIENTE.equals(s.getEstado())
                    && !Planes.SUSCRIPCION_SUSPENDIDA.equals(s.getEstado())) {
                s = null;
            }
        }
        if (s == null) {
            throw new UppaException("No tienes una suscripción de pago que cancelar.");
        }
        if (s.getReferenciaPasarela() != null) {
            mp.cancelarSuscripcion(s.getReferenciaPasarela());
        }
        s.setEstado(Planes.SUSCRIPCION_CANCELADA);
        s.setRenovacionAutomatica(false);
        s.setFechaFin(hoy());
        suscripcionFacade.edit(s);
        int id = s.getIdSuscripcion();
        LOG.info(() -> "Úppa MP: usuario " + idUsuario + " canceló la suscripción " + id);
    }

    /**
     * Webhook: procesa una notificación consultando el recurso en la API.
     *
     * @return false si el tipo no se maneja o el recurso no pertenece a Úppa (se responde 200 de todos modos)
     */
    public boolean procesarNotificacion(String tipo, String id) throws UppaException {
        if (tipo == null || id == null || id.isBlank()) {
            return false;
        }
        switch (tipo) {
            case "subscription_preapproval": {
                Suscripcion s = suscripcionFacade.findByReferenciaPasarela(id);
                if (s == null) {
                    LOG.info(() -> "Úppa MP: preapproval " + id + " desconocido; se ignora");
                    return false;
                }
                actualizarSuscripcion(s, mp.obtenerSuscripcion(id));
                return true;
            }
            case "subscription_authorized_payment": {
                JsonObject ap = mp.obtenerPagoAutorizado(id);
                String idPre = texto(ap, "preapproval_id");
                Suscripcion s = idPre == null ? null : suscripcionFacade.findByReferenciaPasarela(idPre);
                if (s == null) {
                    LOG.info(() -> "Úppa MP: cobro " + id + " de una suscripción desconocida; se ignora");
                    return false;
                }
                registrarCobro(s, ap);
                return true;
            }
            default:
                // "payment" llega además del authorized payment para el mismo cobro: se ignora para no duplicarlo
                return false;
        }
    }

    /**
     * Pantalla de resultado: consulta en Mercado Pago el estado de la suscripción y sus cobros.
     * Permite completar el flujo aunque el webhook no llegue (sin túnel o con la configuración incompleta).
     */
    public Suscripcion sincronizar(int idUsuario, String idPreapproval) throws UppaException {
        Suscripcion s = ultima(idUsuario, idPreapproval);
        if (s == null || s.getReferenciaPasarela() == null) {
            return s;
        }
        actualizarSuscripcion(s, mp.obtenerSuscripcion(s.getReferenciaPasarela()));
        for (JsonObject ap : mp.buscarPagosAutorizados(s.getReferenciaPasarela())) {
            registrarCobro(s, ap);
        }
        return s;
    }

    /** Suscripción más reciente del usuario (para la pantalla de resultado), solo lectura. */
    public Suscripcion ultima(int idUsuario, String idPreapproval) {
        Suscripcion s = idPreapproval != null ? suscripcionFacade.findByReferenciaPasarela(idPreapproval)
                : suscripcionFacade.ultimaDelUsuario(idUsuario);
        return s != null && s.getIdUsuario().getIdUsuario() == idUsuario ? s : null;
    }

    // ── Pasarela simulada (uppa.mp.simulado, solo demostración) ──

    /** Orden de pago pendiente del checkout simulado, solo si pertenece al usuario; null si no. */
    public JsonObject ordenSimulada(int idUsuario, String idPreapproval) {
        if (!Configuracion.mercadoPagoSimulado() || idPreapproval == null || ultima(idUsuario, idPreapproval) == null) {
            return null;
        }
        return simulador.pendiente(idPreapproval);
    }

    /** El usuario "paga" en el checkout simulado; después se le redirige al back_url como haría Mercado Pago. */
    public void pagarSimulado(int idUsuario, String idPreapproval, String marca, boolean aprobado) throws UppaException {
        if (ordenSimulada(idUsuario, idPreapproval) == null) {
            throw new UppaException("Esta orden de pago ya no está disponible.");
        }
        simulador.pagar(idPreapproval, marca, aprobado);
    }

    /** Simula que pasó un mes: la pasarela genera el siguiente cobro de la suscripción activa y se registra. */
    public void simularCobroMensual(int idUsuario) throws UppaException {
        Suscripcion s = suscripcionFacade.activa(idUsuario);
        if (!Configuracion.mercadoPagoSimulado() || s == null || s.getReferenciaPasarela() == null) {
            throw new UppaException("No tienes una suscripción de pago activa.");
        }
        simulador.cobroSiguiente(s.getReferenciaPasarela(), s.getIdPlan().getPrecio(), s.getIdPlan().getMoneda().trim());
        sincronizar(idUsuario, s.getReferenciaPasarela());
    }

    // ── Internos ──

    private void actualizarSuscripcion(Suscripcion s, JsonObject pre) {
        String estadoMp = texto(pre, "status");
        String nuevo = estadoSuscripcion(estadoMp);
        if (nuevo == null) {
            LOG.log(Level.WARNING, "Úppa MP: estado de preapproval no reconocido: {0}", estadoMp);
            return;
        }
        String anterior = s.getEstado();
        if (nuevo.equals(anterior)) {
            return;
        }
        if (Planes.SUSCRIPCION_PENDIENTE.equals(nuevo)) {
            // Un intento abandonado (cancelado en Úppa al iniciar otro) no vuelve a "pendiente"
            return;
        }
        if (Planes.SUSCRIPCION_ACTIVA.equals(nuevo)) {
            if (Planes.SUSCRIPCION_PENDIENTE.equals(anterior)) {
                s.setFechaInicio(hoy());
            }
            s.setFechaFin(null);
            asegurarMetodoPago(s.getIdUsuario(), pre);
        } else if (Planes.SUSCRIPCION_CANCELADA.equals(nuevo)) {
            s.setRenovacionAutomatica(false);
            s.setFechaFin(hoy());
        }
        s.setEstado(nuevo);
        suscripcionFacade.edit(s);
        int id = s.getIdSuscripcion();
        LOG.info(() -> "Úppa MP: suscripción " + id + " " + anterior + " → " + nuevo);
    }

    /** authorized / paused / cancelled / pending de Mercado Pago → estado de suscripcion. */
    static String estadoSuscripcion(String estadoMp) {
        if (estadoMp == null) {
            return null;
        }
        switch (estadoMp) {
            case "authorized":
                return Planes.SUSCRIPCION_ACTIVA;
            case "paused":
                return Planes.SUSCRIPCION_SUSPENDIDA;
            case "cancelled":
                return Planes.SUSCRIPCION_CANCELADA;
            case "pending":
                return Planes.SUSCRIPCION_PENDIENTE;
            default:
                return null;
        }
    }

    /**
     * Registra o actualiza el cobro de un authorized payment. Solo se registra cuando ya hay un intento de cobro
     * (objeto "payment"); los cobros programados a futuro ("scheduled" sin payment) se omiten.
     */
    private void registrarCobro(Suscripcion s, JsonObject ap) {
        String idAp = texto(ap, "id");
        JsonValue pv = ap.get("payment");
        if (idAp == null || !(pv instanceof JsonObject)) {
            return;
        }
        JsonObject pago = (JsonObject) pv;
        String estado = estadoPago(texto(pago, "status"));
        String referencia = PREFIJO_COBRO + idAp;

        Pago existente = pagoFacade.findByReferenciaPasarela(referencia);
        if (existente != null) {
            if (!estado.equals(existente.getEstado())) {
                existente.setEstado(estado);
                pagoFacade.edit(existente);
            }
            return;
        }

        MetodoPago metodo = asegurarMetodoPago(s.getIdUsuario(), null);
        BigDecimal monto = decimal(ap, "transaction_amount");
        String moneda = texto(ap, "currency_id");
        Pago p = new Pago(new PagoPK(pagoFacade.siguienteId(), s.getIdSuscripcion()),
                metodo.getMetodoPagoPK().getIdMetodoPago(),
                monto != null ? monto : s.getIdPlan().getPrecio(),
                moneda != null ? moneda : s.getIdPlan().getMoneda().trim(),
                fecha(ap, "debit_date", "date_created"),
                estado, referencia);
        p.setSuscripcion(s);
        String idPago = texto(pago, "id");
        p.setDescripcion("Cobro " + s.getIdPlan().getNombre() + (idPago != null ? " · pago MP " + idPago : ""));
        pagoFacade.create(p);
        LOG.info(() -> "Úppa MP: cobro " + referencia + " (" + estado + ") de la suscripción " + s.getIdSuscripcion());
    }

    /** approved / rejected|cancelled|refunded|charged_back / otro → estado de pago. */
    static String estadoPago(String estadoMp) {
        if ("approved".equals(estadoMp)) {
            return Planes.PAGO_APROBADO;
        }
        if ("rejected".equals(estadoMp) || "cancelled".equals(estadoMp)
                || "refunded".equals(estadoMp) || "charged_back".equals(estadoMp)) {
            return Planes.PAGO_RECHAZADO;
        }
        return Planes.PAGO_PENDIENTE;
    }

    /**
     * pago.id_metodo_pago es NOT NULL y Mercado Pago no entrega la tarjeta: cada usuario tiene un método genérico
     * tipo 'mercadopago' con token_pasarela = payer_id.
     */
    private MetodoPago asegurarMetodoPago(Usuario u, JsonObject preapproval) {
        MetodoPago m = metodoPagoFacade.deMercadoPago(u.getIdUsuario());
        String payerId = preapproval == null ? null : texto(preapproval, "payer_id");
        if (m != null) {
            if (payerId != null && !payerId.equals(m.getTokenPasarela())) {
                m.setTokenPasarela(payerId);
                metodoPagoFacade.edit(m);
            }
            return m;
        }
        m = new MetodoPago(new MetodoPagoPK(metodoPagoFacade.siguienteId(), u.getIdUsuario()),
                Planes.METODO_MERCADOPAGO, payerId != null ? payerId : "mp-" + u.getIdUsuario(), true, true);
        String marca = preapproval == null ? null : texto(preapproval, "payment_method_id");
        if (marca != null) {
            m.setMarca(marca.length() > 30 ? marca.substring(0, 30) : marca);
        }
        m.setUsuario(u);
        metodoPagoFacade.create(m);
        metodoPagoFacade.flush();
        return m;
    }

    private static Date hoy() {
        return Date.from(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    /** Valor como texto: acepta cadenas y números (Mercado Pago usa ambos para los ids). */
    static String texto(JsonObject o, String k) {
        JsonValue v = o == null ? null : o.get(k);
        if (v instanceof JsonString) {
            String s = ((JsonString) v).getString();
            return s.isBlank() ? null : s;
        }
        if (v instanceof JsonNumber) {
            return ((JsonNumber) v).bigDecimalValue().toPlainString();
        }
        return null;
    }

    private static BigDecimal decimal(JsonObject o, String k) {
        String t = texto(o, k);
        try {
            return t == null ? null : new BigDecimal(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Date fecha(JsonObject o, String... claves) {
        for (String k : claves) {
            String t = texto(o, k);
            if (t != null) {
                try {
                    return Date.from(OffsetDateTime.parse(t).toInstant());
                } catch (DateTimeParseException e) {
                    // siguiente clave
                }
            }
        }
        return new Date();
    }
}
