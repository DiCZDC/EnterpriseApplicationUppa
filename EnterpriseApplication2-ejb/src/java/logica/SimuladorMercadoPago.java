package logica;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.ejb.ConcurrencyManagement;
import javax.ejb.ConcurrencyManagementType;
import javax.ejb.LocalBean;
import javax.ejb.Singleton;
import javax.json.Json;
import javax.json.JsonObject;
import javax.json.JsonObjectBuilder;

/**
 * H.U.13, DEMOSTRACIÓN: pasarela de pago FALSA que imita la API de suscripciones de Mercado Pago
 * (preapproval y authorized_payments) para enseñar el flujo completo sin credenciales ni internet.
 *
 * Devuelve JSON con la misma forma que la API real, así MPagos no distingue entre una y otra.
 * El "checkout" es vistas/facturacion/checkout-simulado.xhtml (init_point). No se hace ningún cargo real.
 *
 * Los datos viven en memoria: al redesplegar se pierden. Las suscripciones ya guardadas en la BD siguen activas
 * (cancelar y registrar cobros funcionan aunque el simulador no las conozca).
 *
 * Se activa con uppa.mp.simulado (por defecto, mientras no haya uppa.mp.accessToken).
 *
 * @author crstvbl
 */
@Singleton
@LocalBean
@ConcurrencyManagement(ConcurrencyManagementType.BEAN)
public class SimuladorMercadoPago {

    private static final Logger LOG = Logger.getLogger(SimuladorMercadoPago.class.getName());
    private static final String PAGINA_RESULTADO = "resultado.xhtml";
    private static final String PAGINA_CHECKOUT = "checkout-simulado.xhtml";

    private final Map<String, JsonObject> suscripciones = new ConcurrentHashMap<>();
    private final Map<String, JsonObject> cobros = new ConcurrentHashMap<>();
    private final AtomicLong secuencia = new AtomicLong(System.currentTimeMillis() / 1000);

    // ── API equivalente a ClienteMercadoPago ──

    /** POST /preapproval: guarda la suscripción en "pending" y devuelve el init_point del checkout simulado. */
    public JsonObject crearSuscripcion(JsonObject cuerpo) throws UppaException {
        String backUrl = MPagos.texto(cuerpo, "back_url");
        if (backUrl == null || !backUrl.endsWith(PAGINA_RESULTADO)) {
            throw new UppaException("Pasarela simulada: back_url no válido.");
        }
        String id = "sim-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String initPoint = backUrl.substring(0, backUrl.length() - PAGINA_RESULTADO.length())
                + PAGINA_CHECKOUT + "?preapproval_id=" + id;
        JsonObject s = Json.createObjectBuilder(cuerpo)
                .add("id", id)
                .add("status", "pending")
                .add("init_point", initPoint)
                .add("date_created", ahora())
                .build();
        suscripciones.put(id, s);
        LOG.info(() -> "Pasarela simulada: preapproval " + id + " creado (" + MPagos.texto(cuerpo, "reason") + ")");
        return s;
    }

    /** GET /preapproval/{id}. */
    public JsonObject obtenerSuscripcion(String id) throws UppaException {
        JsonObject s = suscripciones.get(id);
        if (s == null) {
            throw new UppaException("La pasarela simulada no conoce la suscripción " + id
                    + " (se reinició el servidor). Contrata de nuevo para repetir la demostración.");
        }
        return s;
    }

    /** PUT /preapproval/{id} {"status":"cancelled"}. Tolera ids desconocidos (simulador reiniciado). */
    public JsonObject cancelarSuscripcion(String id) {
        JsonObject s = suscripciones.get(id);
        JsonObject r = s == null
                ? Json.createObjectBuilder().add("id", id).add("status", "cancelled").build()
                : Json.createObjectBuilder(s).add("status", "cancelled").build();
        if (s != null) {
            suscripciones.put(id, r);
        }
        LOG.info(() -> "Pasarela simulada: preapproval " + id + " cancelado");
        return r;
    }

    /** GET /authorized_payments/{id}. */
    public JsonObject obtenerPagoAutorizado(String id) throws UppaException {
        JsonObject c = cobros.get(id);
        if (c == null) {
            throw new UppaException("La pasarela simulada no conoce el cobro " + id + ".");
        }
        return c;
    }

    /** GET /authorized_payments/search?preapproval_id=... */
    public List<JsonObject> buscarPagosAutorizados(String idSuscripcion) {
        return cobros.values().stream()
                .filter(c -> idSuscripcion.equals(MPagos.texto(c, "preapproval_id")))
                .collect(Collectors.toList());
    }

    // ── Acciones del checkout simulado (lo que en la realidad hace el comprador en Mercado Pago) ──

    /** Datos de la suscripción para mostrar en el checkout, o null si no existe o ya no está pendiente. */
    public JsonObject pendiente(String id) {
        JsonObject s = id == null ? null : suscripciones.get(id);
        return s != null && "pending".equals(MPagos.texto(s, "status")) ? s : null;
    }

    /**
     * El comprador paga: con tarjeta aprobada la suscripción pasa a "authorized" y se genera el primer cobro
     * aprobado; con tarjeta rechazada se registra el cobro rechazado y la suscripción queda cancelada.
     */
    public synchronized void pagar(String id, String marca, boolean aprobado) throws UppaException {
        JsonObject s = pendiente(id);
        if (s == null) {
            throw new UppaException("Esta orden de pago ya no está disponible.");
        }
        JsonObject recurrencia = s.getJsonObject("auto_recurring");
        BigDecimal monto = recurrencia.getJsonNumber("transaction_amount").bigDecimalValue();
        String moneda = recurrencia.getString("currency_id");

        suscripciones.put(id, Json.createObjectBuilder(s)
                .add("status", aprobado ? "authorized" : "cancelled")
                .add("payer_id", "sim-payer-" + Math.abs(MPagos.texto(s, "payer_email").hashCode()))
                .add("payment_method_id", marca)
                .add("next_payment_date", fecha(OffsetDateTime.now().plusMonths(1)))
                .build());
        agregarCobro(id, monto, moneda, OffsetDateTime.now(), aprobado);
        LOG.info(() -> "Pasarela simulada: preapproval " + id + (aprobado ? " autorizado" : " rechazado"));
    }

    /**
     * Simula el cobro del mes siguiente de una suscripción activa (como si hubiera pasado un mes).
     * Si el simulador se reinició y no la conoce, la recrea como autorizada con los datos de la BD.
     */
    public synchronized void cobroSiguiente(String id, BigDecimal monto, String moneda) {
        suscripciones.computeIfAbsent(id, k -> Json.createObjectBuilder()
                .add("id", k).add("status", "authorized").build());
        OffsetDateTime ultima = buscarPagosAutorizados(id).stream()
                .map(c -> OffsetDateTime.parse(MPagos.texto(c, "debit_date")))
                .max(OffsetDateTime::compareTo)
                .orElse(OffsetDateTime.now().minusMonths(1));
        agregarCobro(id, monto, moneda, ultima.plusMonths(1), true);
    }

    private void agregarCobro(String idSuscripcion, BigDecimal monto, String moneda, OffsetDateTime fecha,
            boolean aprobado) {
        String id = String.valueOf(secuencia.incrementAndGet());
        JsonObjectBuilder pago = Json.createObjectBuilder()
                .add("id", secuencia.incrementAndGet())
                .add("status", aprobado ? "approved" : "rejected");
        if (!aprobado) {
            pago.add("status_detail", "cc_rejected_other_reason");
        }
        cobros.put(id, Json.createObjectBuilder()
                .add("id", Long.parseLong(id))
                .add("preapproval_id", idSuscripcion)
                .add("type", "recurring")
                .add("status", "processed")
                .add("transaction_amount", monto)
                .add("currency_id", moneda)
                .add("date_created", ahora())
                .add("debit_date", fecha(fecha))
                .add("payment", pago)
                .build());
    }

    private static String ahora() {
        return fecha(OffsetDateTime.now());
    }

    private static String fecha(OffsetDateTime f) {
        return f.truncatedTo(ChronoUnit.MILLIS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }
}
