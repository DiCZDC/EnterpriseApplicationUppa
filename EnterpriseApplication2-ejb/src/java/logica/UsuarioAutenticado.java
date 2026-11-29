package logica;

import java.io.Serializable;

/**
 * Datos básicos del usuario que inicia sesión o se registra (lo que guarda ASesion).
 *
 * @author crstvbl
 */
public class UsuarioAutenticado implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int idUsuario;
    private final String nombre;
    private final String nombreUsuario;
    private final String email;
    private final boolean administrador;
    /** H.U.11/12: el usuario no ha terminado ni omitido el tutorial (usuario.tutorial_completado = false) → mostrarlo. */
    private final boolean primerAcceso;

    public UsuarioAutenticado(int idUsuario, String nombre, String nombreUsuario, String email,
            boolean administrador, boolean primerAcceso) {
        this.idUsuario = idUsuario;
        this.nombre = nombre;
        this.nombreUsuario = nombreUsuario;
        this.email = email;
        this.administrador = administrador;
        this.primerAcceso = primerAcceso;
    }

    public int getIdUsuario() { return idUsuario; }
    public String getNombre() { return nombre; }
    public String getNombreUsuario() { return nombreUsuario; }
    public String getEmail() { return email; }
    public boolean isAdministrador() { return administrador; }
    public boolean isPrimerAcceso() { return primerAcceso; }
}
