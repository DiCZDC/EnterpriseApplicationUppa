package logica;

import java.io.IOException;
import java.io.StringReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import javax.json.Json;
import javax.json.JsonArray;
import javax.json.JsonObject;
import javax.json.JsonReader;
import javax.json.JsonString;
import javax.json.JsonValue;

/**
 * H.U.13: cliente HTTP de la API de suscripciones de Mercado Pago (preapproval), sin SDK,
 * con java.net.http y JSON-P, igual que MUppaApi.
 *
 * Funciona igual en el sandbox y en producción: lo que cambia es el Access Token (uppa.mp.accessToken).
 * Con uppa.mp.simulado activo, todas las operaciones van a SimuladorMercadoPago (pasarela falsa de demostración).
 *
 * @author crstvbl
 */
@Stateless
@LocalBean
public class ClienteMercadoPago {

    private static final Logger LOG = Logger.getLogger(ClienteMercadoPago.class.getName());
    private static final String BASE = "https://api.mercadopago.com";

    private static final HttpClient CLIENTE = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @EJB
    private SimuladorMercadoPago simulador;

    private static boolean simulado() {
        return Configuracion.mercadoPagoSimulado();
    }

    /** POST /preapproval con status "pending": devuelve la suscripción creada (incluye "id" e "init_point"). */
    public JsonObject crearSuscripcion(JsonObject cuerpo) throws UppaException {
        if (simulado()) {
            return simulador.crearSuscripcion(cuerpo);
        }
        return enviar("POST", "/preapproval", cuerpo, true);
    }

    /** GET /preapproval/{id}. */
    public JsonObject obtenerSuscripcion(String id) throws UppaException {
        if (simulado()) {
            return simulador.obtenerSuscripcion(id);
        }
        return enviar("GET", "/preapproval/" + codificar(id), null, false);
    }

    /** PUT /preapproval/{id} con {"status":"cancelled"}. */
    public JsonObject cancelarSuscripcion(String id) throws UppaException {
        if (simulado()) {
            return simulador.cancelarSuscripcion(id);
        }
        JsonObject cuerpo = Json.createObjectBuilder().add("status", "cancelled").build();
        return enviar("PUT", "/preapproval/" + codificar(id), cuerpo, false);
    }

    /** GET /authorized_payments/{id}: un cobro recurrente de una suscripción. */
    public JsonObject obtenerPagoAutorizado(String id) throws UppaException {
        if (simulado()) {
            return simulador.obtenerPagoAutorizado(id);
        }
        return enviar("GET", "/authorized_payments/" + codificar(id), null, false);
    }

    /**
     * GET /authorized_payments/search?preapproval_id=...: cobros de una suscripción.
     * Se usa para sincronizar sin depender del webhook; si falla, devuelve una lista vacía.
     */
    public List<JsonObject> buscarPagosAutorizados(String idSuscripcion) {
        if (simulado()) {
            return simulador.buscarPagosAutorizados(idSuscripcion);
        }
        try {
            JsonObject r = enviar("GET", "/authorized_payments/search?preapproval_id=" + codificar(idSuscripcion),
                    null, false);
            JsonValue resultados = r.get("results");
            if (resultados instanceof JsonArray) {
                return ((JsonArray) resultados).stream()
                        .filter(v -> v instanceof JsonObject)
                        .map(v -> (JsonObject) v)
                        .collect(Collectors.toList());
            }
        } catch (UppaException e) {
            LOG.log(Level.WARNING, "No se pudieron buscar los cobros de la suscripción {0}: {1}",
                    new Object[]{idSuscripcion, e.getMessage()});
        }
        return Collections.emptyList();
    }

    private JsonObject enviar(String metodo, String ruta, JsonObject cuerpo, boolean idempotente) throws UppaException {
        String token = Configuracion.mercadoPagoAccessToken();
        if (token == null) {
            throw new UppaException("Los pagos en línea no están configurados (falta uppa.mp.accessToken).");
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + ruta))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json");
        if (idempotente) {
            b.header("X-Idempotency-Key", UUID.randomUUID().toString());
        }
        if (cuerpo != null) {
            b.header("Content-Type", "application/json")
                    .method(metodo, HttpRequest.BodyPublishers.ofString(cuerpo.toString(), StandardCharsets.UTF_8));
        } else {
            b.method(metodo, HttpRequest.BodyPublishers.noBody());
        }

        HttpResponse<String> resp;
        try {
            resp = CLIENTE.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UppaException("No se pudo contactar a Mercado Pago: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UppaException("La petición a Mercado Pago fue interrumpida.", e);
        }

        JsonObject json = leer(resp.body());
        if (resp.statusCode() / 100 != 2) {
            LOG.log(Level.WARNING, "Mercado Pago {0} {1} respondió {2}: {3}",
                    new Object[]{metodo, ruta, resp.statusCode(), resp.body()});
            String detalle = json != null && json.get("message") instanceof JsonString
                    ? json.getString("message") : "HTTP " + resp.statusCode();
            throw new UppaException("Mercado Pago rechazó la operación: " + detalle);
        }
        if (json == null) {
            throw new UppaException("Mercado Pago devolvió una respuesta no válida.");
        }
        return json;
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

    private static String codificar(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
