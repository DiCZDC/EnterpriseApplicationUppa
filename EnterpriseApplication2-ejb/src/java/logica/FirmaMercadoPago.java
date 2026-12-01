package logica;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * H.U.13: validación de la firma de los webhooks de Mercado Pago.
 *
 * Encabezado x-signature: "ts=1704908010,v1=618c...e839".
 * Manifiesto firmado con HMAC-SHA256 y la clave secreta: "id:{data.id};request-id:{x-request-id};ts:{ts};".
 * data.id viene de la query string y va en minúsculas si es alfanumérico; las partes ausentes se omiten.
 *
 * Verifica el formato contra la documentación vigente: la página de webhooks solo lo muestra dentro de los SDK.
 * Si la firma no cuadra con el simulador de Mercado Pago, revisa primero el manifiesto (ver el log).
 *
 * @author crstvbl
 */
public final class FirmaMercadoPago {

    private FirmaMercadoPago() {
    }

    /** ¿La firma es válida? Devuelve false si falta algún dato obligatorio (x-signature, ts o v1). */
    public static boolean valida(String secreto, String xSignature, String xRequestId, String dataId) {
        if (secreto == null || xSignature == null) {
            return false;
        }
        String ts = null;
        String v1 = null;
        for (String parte : xSignature.split(",")) {
            String[] kv = parte.split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            String k = kv[0].trim();
            if ("ts".equals(k)) {
                ts = kv[1].trim();
            } else if ("v1".equals(k)) {
                v1 = kv[1].trim();
            }
        }
        if (ts == null || v1 == null) {
            return false;
        }
        String esperado = hmacHex(secreto, manifiesto(dataId, xRequestId, ts));
        return MessageDigest.isEqual(esperado.getBytes(StandardCharsets.US_ASCII),
                v1.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
    }

    static String manifiesto(String dataId, String xRequestId, String ts) {
        StringBuilder sb = new StringBuilder();
        if (dataId != null && !dataId.isEmpty()) {
            sb.append("id:").append(dataId.toLowerCase(Locale.ROOT)).append(';');
        }
        if (xRequestId != null && !xRequestId.isEmpty()) {
            sb.append("request-id:").append(xRequestId).append(';');
        }
        sb.append("ts:").append(ts).append(';');
        return sb.toString();
    }

    static String hmacHex(String secreto, String mensaje) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] h = mac.doFinal(mensaje.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(h.length * 2);
            for (byte b : h) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }
}
