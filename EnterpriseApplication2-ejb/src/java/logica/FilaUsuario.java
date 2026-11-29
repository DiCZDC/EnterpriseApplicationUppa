package logica;

import java.io.Serializable;
import java.util.Date;

/**
 * Fila de la tabla de administración de usuarios (H.U.5). No expone la entidad
 * para no serializar colecciones perezosas en la vista.
 *
 * @author crstvbl
 */
public class FilaUsuario implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int idUsuario;
    private final String nombre;
    private final String nombreUsuario;
    private final String email;
    private final Date fechaRegistro;
    private final String estado;
    private String plan = Planes.GRATUITO;
    private boolean administrador;

    public FilaUsuario(int idUsuario, String nombre, String nombreUsuario, String email, Date fechaRegistro, String estado) {
        this.idUsuario = idUsuario;
        this.nombre = nombre;
        this.nombreUsuario = nombreUsuario;
        this.email = email;
        this.fechaRegistro = fechaRegistro;
        this.estado = estado;
    }

    public int getIdUsuario() { return idUsuario; }
    public String getNombre() { return nombre; }
    public String getNombreUsuario() { return nombreUsuario; }
    public String getEmail() { return email; }
    public Date getFechaRegistro() { return fechaRegistro; }
    public String getEstado() { return estado; }
    public String getPlan() { return plan; }
    public void setPlan(String plan) { this.plan = plan; }
    public boolean isAdministrador() { return administrador; }
    public void setAdministrador(boolean administrador) { this.administrador = administrador; }
}
