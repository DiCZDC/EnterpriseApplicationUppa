package logica;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Hash de contraseñas con PBKDF2-HMAC-SHA256 + salt aleatorio
 * (se guarda en credencial.password_hash / salt / algoritmo_hash).
 *
 * @author crstvbl
 */
public final class Contrasenas {

    public static final String ALGORITMO = "PBKDF2-SHA256-120000";
    private static final int ITERACIONES = 120_000;
    private static final int LONGITUD_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Contrasenas() {
    }

    /** Sin caracteres ambiguos (0/O, 1/l/I) para dictarla o copiarla sin errores. */
    private static final String LETRAS = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String DIGITOS = "23456789";

    /** Contraseña temporal aleatoria de 12 caracteres con letras y números (cumple validarContrasena). */
    public static String temporal() {
        String todos = LETRAS + DIGITOS;
        char[] c = new char[12];
        c[0] = LETRAS.charAt(RANDOM.nextInt(LETRAS.length()));
        c[1] = DIGITOS.charAt(RANDOM.nextInt(DIGITOS.length()));
        for (int i = 2; i < c.length; i++) {
            c[i] = todos.charAt(RANDOM.nextInt(todos.length()));
        }
        for (int i = c.length - 1; i > 0; i--) { // mezcla Fisher-Yates
            int j = RANDOM.nextInt(i + 1);
            char t = c[i];
            c[i] = c[j];
            c[j] = t;
        }
        return new String(c);
    }

    public static String nuevoSalt() {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    public static String hash(String contrasena, String saltBase64) {
        try {
            PBEKeySpec spec = new PBEKeySpec(contrasena.toCharArray(),
                    Base64.getDecoder().decode(saltBase64), ITERACIONES, LONGITUD_BITS);
            byte[] h = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            spec.clearPassword();
            return Base64.getEncoder().encodeToString(h);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("PBKDF2 no disponible en la JVM", e);
        }
    }

    public static boolean verificar(String contrasena, String saltBase64, String hashEsperado) {
        if (contrasena == null || saltBase64 == null || hashEsperado == null) {
            return false;
        }
        byte[] a = Base64.getDecoder().decode(hash(contrasena, saltBase64));
        byte[] b = Base64.getDecoder().decode(hashEsperado);
        return MessageDigest.isEqual(a, b);
    }
}
