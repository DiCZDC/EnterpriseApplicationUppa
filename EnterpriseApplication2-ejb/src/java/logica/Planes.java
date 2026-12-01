package logica;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Constantes de planes, suscripciones, pagos y estatus de cuenta (H.U. 5, 6, 10 y 13).
 *
 * @author crstvbl
 */
public final class Planes {

    private Planes() {
    }

    // ── Planes (tabla plan, sembrados por InicializadorDatos) ──
    public static final String GRATUITO = "Gratuito";
    public static final String ESTANDAR = "Estándar";
    public static final String PREMIUM = "Premium";

    // ── suscripcion.estado ──
    public static final String SUSCRIPCION_ACTIVA = "activa";
    public static final String SUSCRIPCION_PENDIENTE = "pendiente";
    public static final String SUSCRIPCION_SUSPENDIDA = "suspendida";
    public static final String SUSCRIPCION_CANCELADA = "cancelada";
    public static final String SUSCRIPCION_VENCIDA = "vencida";

    // ── pago.estado (equivalen a approved / pending / rejected de Mercado Pago) ──
    public static final String PAGO_APROBADO = "aprobado";
    public static final String PAGO_PENDIENTE = "pendiente";
    public static final String PAGO_RECHAZADO = "rechazado";
    public static final List<String> ESTADOS_PAGO =
            Collections.unmodifiableList(Arrays.asList(PAGO_APROBADO, PAGO_PENDIENTE, PAGO_RECHAZADO));

    // ── metodo_pago.tipo del método genérico de Mercado Pago (no entrega los datos de la tarjeta) ──
    public static final String METODO_MERCADOPAGO = "mercadopago";

    // ── usuario.estado ──
    public static final String CUENTA_ACTIVA = "activo";
    public static final String CUENTA_SUSPENDIDA = "suspendido";
    public static final String CUENTA_CANCELADA = "cancelado";
    public static final List<String> ESTADOS_CUENTA =
            Collections.unmodifiableList(Arrays.asList(CUENTA_ACTIVA, CUENTA_SUSPENDIDA, CUENTA_CANCELADA));
}
