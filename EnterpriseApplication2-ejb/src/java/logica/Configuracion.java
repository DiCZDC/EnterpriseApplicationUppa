package logica;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Configuración externa de Úppa (equivalente al .env de Laravel).
 *
 * Orden de resolución de cada valor:
 *   1. Propiedad de sistema de la JVM de Payara  (asadmin create-system-properties uppa.api.url=...)
 *   2. Variable de entorno                       (UPPA_API_URL=...)
 *   3. Valor por defecto
 *
 * @author crstvbl
 */
public final class Configuracion {

    private Configuracion() {
    }

    /** URL base del microservicio Python (FastAPI + YOLO). Equivale a UPPA_API_URL de Laravel. */
    public static String apiUrl() {
        String url = valor("uppa.api.url", "UPPA_API_URL", "http://localhost:8000");
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** Tiempo máximo de espera de la API en segundos. */
    public static int apiTimeoutSegundos() {
        try {
            return Integer.parseInt(valor("uppa.api.timeout", "UPPA_API_TIMEOUT", "60"));
        } catch (NumberFormatException e) {
            return 60;
        }
    }

    /** Carpeta donde se guardan las fotos analizadas. */
    public static Path directorioImagenes() {
        String defecto = Paths.get(System.getProperty("user.home"), "uppa-imagenes").toString();
        return Paths.get(valor("uppa.imagenes.dir", "UPPA_IMAGENES_DIR", defecto));
    }

    /**
     * Correo del usuario que recibe el rol "administrador" al registrarse o iniciar sesión
     * (uppa.admin.email / UPPA_ADMIN_EMAIL). Vacío = no se asigna automáticamente.
     */
    public static String adminEmail() {
        String v = valor("uppa.admin.email", "UPPA_ADMIN_EMAIL", "");
        return v.isEmpty() ? null : v.toLowerCase();
    }

    /** H.U.6: usuarios de pago mensuales necesarios para el punto de equilibrio. */
    public static int metaEquilibrio() {
        return entero("uppa.meta.equilibrio", "UPPA_META_EQUILIBRIO", 261);
    }

    /** H.U.6: meta anual de usuarios registrados. */
    public static int metaAnual() {
        return entero("uppa.meta.anual", "UPPA_META_ANUAL", 400);
    }

    /** H.U.9: confiabilidad (%) por debajo de la cual un análisis se considera dudoso. */
    public static int umbralAuditoria() {
        return entero("uppa.auditoria.umbral", "UPPA_AUDITORIA_UMBRAL", 50);
    }

    /** H.U.8: tamaño mínimo de grupo en la exportación anónima (k-anonimato). */
    public static int exportacionMinimoGrupo() {
        return entero("uppa.exportacion.k", "UPPA_EXPORTACION_K", 3);
    }

    /** H.U.13: Access Token de Mercado Pago. Mientras no exista, la contratación en línea queda deshabilitada. */
    public static String mercadoPagoAccessToken() {
        String v = valor("uppa.mp.accessToken", "UPPA_MP_ACCESS_TOKEN", "");
        return v.isEmpty() ? null : v;
    }

    /**
     * H.U.13: clave secreta de los webhooks de Mercado Pago (uppa.mp.webhookSecret). Si está vacía, no se valida la firma.
     * Aun así no hay riesgo de datos falsos: el webhook nunca confía en el cuerpo y vuelve a consultar la API.
     */
    public static String mercadoPagoWebhookSecret() {
        String v = valor("uppa.mp.webhookSecret", "UPPA_MP_WEBHOOK_SECRET", "");
        return v.isEmpty() ? null : v;
    }

    /**
     * H.U.13, SOLO PRUEBAS: correo del comprador de prueba de Mercado Pago (uppa.mp.payerEmailPrueba).
     * Si existe, se envía como payer_email en lugar del correo del usuario de Úppa, porque el sandbox solo acepta
     * cuentas de prueba. No definirla en producción.
     */
    public static String mercadoPagoPayerEmailPrueba() {
        String v = valor("uppa.mp.payerEmailPrueba", "UPPA_MP_PAYER_EMAIL_PRUEBA", "");
        return v.isEmpty() ? null : v;
    }

    /**
     * H.U.13, DEMOSTRACIÓN: pasarela simulada (uppa.mp.simulado). En lugar de llamar a la API de Mercado Pago,
     * ClienteMercadoPago usa SimuladorMercadoPago y el checkout es vistas/facturacion/checkout-simulado.xhtml.
     * Por defecto está activa mientras no exista uppa.mp.accessToken; con "false" se desactiva siempre.
     */
    public static boolean mercadoPagoSimulado() {
        String defecto = mercadoPagoAccessToken() == null ? "true" : "false";
        return Boolean.parseBoolean(valor("uppa.mp.simulado", "UPPA_MP_SIMULADO", defecto));
    }

    /** H.U.13: hay pasarela disponible (Mercado Pago real o la simulada). */
    public static boolean pagosEnLinea() {
        return mercadoPagoSimulado() || mercadoPagoAccessToken() != null;
    }

    /**
     * URL pública de la aplicación, con el contexto y sin la barra final (uppa.publicUrl).
     * Ejemplo: https://abc.trycloudflare.com/EnterpriseApplication2-war. Null = se usa la URL de la petición.
     */
    public static String urlPublica() {
        String v = valor("uppa.publicUrl", "UPPA_PUBLIC_URL", "");
        if (v.isEmpty()) {
            return null;
        }
        return v.endsWith("/") ? v.substring(0, v.length() - 1) : v;
    }

    private static int entero(String propiedad, String variableEntorno, int defecto) {
        try {
            return Integer.parseInt(valor(propiedad, variableEntorno, String.valueOf(defecto)));
        } catch (NumberFormatException e) {
            return defecto;
        }
    }

    private static String valor(String propiedad, String variableEntorno, String defecto) {
        String v = System.getProperty(propiedad);
        if (v == null || v.isBlank()) {
            v = System.getenv(variableEntorno);
        }
        return (v == null || v.isBlank()) ? defecto : v.trim();
    }
}
