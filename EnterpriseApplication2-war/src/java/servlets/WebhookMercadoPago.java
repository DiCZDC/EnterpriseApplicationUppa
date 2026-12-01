package servlets;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.json.Json;
import javax.json.JsonNumber;
import javax.json.JsonObject;
import javax.json.JsonReader;
import javax.json.JsonString;
import javax.json.JsonValue;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import logica.Configuracion;
import logica.FirmaMercadoPago;
import logica.MPagos;
import logica.UppaException;

/**
 * H.U.13: recibe las notificaciones (webhooks) de Mercado Pago.
 * URL: https://<túnel>/EnterpriseApplication2-war/webhooks/mercadopago (fuera de /vistas: ningún filtro de sesión la cubre).
 *
 * - Valida la firma x-signature si está configurada uppa.mp.webhookSecret (si no coincide: 401).
 * - Nunca confía en el cuerpo: MPagos vuelve a consultar el recurso en la API con el Access Token.
 * - 200 si se procesó o se ignoró; 500 si la API de Mercado Pago falló (Mercado Pago reintenta).
 *
 * @author crstvbl
 */
@WebServlet(name = "WebhookMercadoPago", urlPatterns = {"/webhooks/mercadopago"})
public class WebhookMercadoPago extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final Logger LOG = Logger.getLogger(WebhookMercadoPago.class.getName());

    @EJB
    private MPagos mPagos;

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        if (Configuracion.mercadoPagoAccessToken() == null) {
            res.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            return;
        }
        String cuerpo = new String(req.getInputStream().readNBytes(64 * 1024), StandardCharsets.UTF_8);
        JsonObject json = leer(cuerpo);

        // Query string primero (es lo que firma Mercado Pago); el cuerpo como respaldo
        String idQuery = req.getParameter("data.id");
        String tipo = primero(req.getParameter("type"), req.getParameter("topic"), texto(json, "type"));
        String id = primero(idQuery, json != null && json.get("data") instanceof JsonObject
                ? texto(json.getJsonObject("data"), "id") : null);

        String secreto = Configuracion.mercadoPagoWebhookSecret();
        if (secreto != null) {
            String xSignature = req.getHeader("x-signature");
            String xRequestId = req.getHeader("x-request-id");
            if (!FirmaMercadoPago.valida(secreto, xSignature, xRequestId, idQuery != null ? idQuery : id)) {
                LOG.log(Level.WARNING, "Webhook MP con firma no válida (type={0}, data.id={1}, x-request-id={2})",
                        new Object[]{tipo, id, xRequestId});
                res.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
        }

        LOG.log(Level.INFO, "Webhook MP recibido: type={0}, data.id={1}", new Object[]{tipo, id});
        try {
            mPagos.procesarNotificacion(tipo, id);
            res.setStatus(HttpServletResponse.SC_OK);
        } catch (UppaException e) {
            LOG.log(Level.WARNING, "Webhook MP no procesado (se reintentará): {0}", e.getMessage());
            res.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Webhook MP: error inesperado", e);
            res.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    private static JsonObject leer(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try (JsonReader r = Json.createReader(new StringReader(texto))) {
            JsonValue v = r.readValue();
            return v instanceof JsonObject ? (JsonObject) v : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String texto(JsonObject o, String k) {
        JsonValue v = o == null ? null : o.get(k);
        if (v instanceof JsonString) {
            return ((JsonString) v).getString();
        }
        if (v instanceof JsonNumber) {
            return ((JsonNumber) v).bigDecimalValue().toPlainString();
        }
        return null;
    }

    private static String primero(String... valores) {
        for (String v : valores) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }
}
