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
