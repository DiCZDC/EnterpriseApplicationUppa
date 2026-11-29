package modelo;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import javax.persistence.Basic;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.NamedQueries;
import javax.persistence.NamedQuery;
import javax.persistence.Table;
import javax.persistence.Temporal;
import javax.persistence.TemporalType;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import javax.xml.bind.annotation.XmlRootElement;

/**
 * Bitácora de cada inferencia de la IA, incluidas las fotos en las que no se detecta un hongo
 * (H.U.7 conteo exacto, H.U.9 auditoría y curaduría). Tabla creada por db/02_bitacora_y_tutorial.sql.
 *
 * id_analisis es un enlace lógico (no FK) porque la PK de analisis es compuesta.
 *
 * @author crstvbl
 */
@Entity
@Table(name = "bitacora_analisis")
@XmlRootElement
@NamedQueries({
    @NamedQuery(name = "BitacoraAnalisis.findAll", query = "SELECT b FROM BitacoraAnalisis b"),
    @NamedQuery(name = "BitacoraAnalisis.findByIdBitacora", query = "SELECT b FROM BitacoraAnalisis b WHERE b.idBitacora = :idBitacora"),
    @NamedQuery(name = "BitacoraAnalisis.findByFecha", query = "SELECT b FROM BitacoraAnalisis b WHERE b.fecha = :fecha"),
    @NamedQuery(name = "BitacoraAnalisis.findByImagen", query = "SELECT b FROM BitacoraAnalisis b WHERE b.imagen = :imagen"),
    @NamedQuery(name = "BitacoraAnalisis.findByDetectado", query = "SELECT b FROM BitacoraAnalisis b WHERE b.detectado = :detectado"),
    @NamedQuery(name = "BitacoraAnalisis.findByIdAnalisis", query = "SELECT b FROM BitacoraAnalisis b WHERE b.idAnalisis = :idAnalisis"),
    @NamedQuery(name = "BitacoraAnalisis.findByReportadoUsuario", query = "SELECT b FROM BitacoraAnalisis b WHERE b.reportadoUsuario = :reportadoUsuario"),
    @NamedQuery(name = "BitacoraAnalisis.findByRevisado", query = "SELECT b FROM BitacoraAnalisis b WHERE b.revisado = :revisado")})
public class BitacoraAnalisis implements Serializable {

    private static final long serialVersionUID = 1L;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Basic(optional = false)
    @Column(name = "id_bitacora")
    private Integer idBitacora;
    @JoinColumn(name = "id_usuario", referencedColumnName = "id_usuario")
    @ManyToOne
    private Usuario idUsuario;
    @Basic(optional = false)
    @NotNull
    @Column(name = "fecha")
    @Temporal(TemporalType.TIMESTAMP)
    private Date fecha;
    @Size(max = 500)
    @Column(name = "imagen")
    private String imagen;
    @Basic(optional = false)
    @NotNull
    @Column(name = "detectado")
    private boolean detectado;
    @JoinColumn(name = "id_hongo_predicho", referencedColumnName = "id_hongo")
    @ManyToOne
    private Hongo idHongoPredicho;
    @Column(name = "confianza_especie")
    private BigDecimal confianzaEspecie;
    @Size(max = 50)
    @Column(name = "estado_salud")
    private String estadoSalud;
    @Column(name = "confianza_salud")
    private BigDecimal confianzaSalud;
    @Size(max = 2147483647)
    @Column(name = "respuesta_api")
    private String respuestaApi;
    @Column(name = "id_analisis")
    private Integer idAnalisis;
    @Basic(optional = false)
    @NotNull
    @Column(name = "reportado_usuario")
    private boolean reportadoUsuario;
    @Size(max = 2147483647)
    @Column(name = "comentario_usuario")
    private String comentarioUsuario;
    @JoinColumn(name = "id_hongo_corregido", referencedColumnName = "id_hongo")
    @ManyToOne
    private Hongo idHongoCorregido;
    @Size(max = 50)
    @Column(name = "estado_corregido")
    private String estadoCorregido;
    @Basic(optional = false)
    @NotNull
    @Column(name = "revisado")
    private boolean revisado;
    @JoinColumn(name = "id_revisor", referencedColumnName = "id_usuario")
    @ManyToOne
    private Usuario idRevisor;
    @Column(name = "fecha_revision")
    @Temporal(TemporalType.TIMESTAMP)
    private Date fechaRevision;

    public BitacoraAnalisis() {
    }

    public BitacoraAnalisis(Integer idBitacora) {
        this.idBitacora = idBitacora;
    }

    public BitacoraAnalisis(Integer idBitacora, Date fecha, boolean detectado, boolean reportadoUsuario, boolean revisado) {
        this.idBitacora = idBitacora;
        this.fecha = fecha;
        this.detectado = detectado;
        this.reportadoUsuario = reportadoUsuario;
        this.revisado = revisado;
    }

    public Integer getIdBitacora() { return idBitacora; }
    public void setIdBitacora(Integer idBitacora) { this.idBitacora = idBitacora; }
    public Usuario getIdUsuario() { return idUsuario; }
    public void setIdUsuario(Usuario idUsuario) { this.idUsuario = idUsuario; }
    public Date getFecha() { return fecha; }
    public void setFecha(Date fecha) { this.fecha = fecha; }
    public String getImagen() { return imagen; }
    public void setImagen(String imagen) { this.imagen = imagen; }
    public boolean getDetectado() { return detectado; }
    public void setDetectado(boolean detectado) { this.detectado = detectado; }
    public Hongo getIdHongoPredicho() { return idHongoPredicho; }
    public void setIdHongoPredicho(Hongo idHongoPredicho) { this.idHongoPredicho = idHongoPredicho; }
    public BigDecimal getConfianzaEspecie() { return confianzaEspecie; }
    public void setConfianzaEspecie(BigDecimal confianzaEspecie) { this.confianzaEspecie = confianzaEspecie; }
    public String getEstadoSalud() { return estadoSalud; }
    public void setEstadoSalud(String estadoSalud) { this.estadoSalud = estadoSalud; }
    public BigDecimal getConfianzaSalud() { return confianzaSalud; }
    public void setConfianzaSalud(BigDecimal confianzaSalud) { this.confianzaSalud = confianzaSalud; }
    public String getRespuestaApi() { return respuestaApi; }
    public void setRespuestaApi(String respuestaApi) { this.respuestaApi = respuestaApi; }
    public Integer getIdAnalisis() { return idAnalisis; }
    public void setIdAnalisis(Integer idAnalisis) { this.idAnalisis = idAnalisis; }
    public boolean getReportadoUsuario() { return reportadoUsuario; }
    public void setReportadoUsuario(boolean reportadoUsuario) { this.reportadoUsuario = reportadoUsuario; }
    public String getComentarioUsuario() { return comentarioUsuario; }
    public void setComentarioUsuario(String comentarioUsuario) { this.comentarioUsuario = comentarioUsuario; }
    public Hongo getIdHongoCorregido() { return idHongoCorregido; }
    public void setIdHongoCorregido(Hongo idHongoCorregido) { this.idHongoCorregido = idHongoCorregido; }
    public String getEstadoCorregido() { return estadoCorregido; }
    public void setEstadoCorregido(String estadoCorregido) { this.estadoCorregido = estadoCorregido; }
    public boolean getRevisado() { return revisado; }
    public void setRevisado(boolean revisado) { this.revisado = revisado; }
    public Usuario getIdRevisor() { return idRevisor; }
    public void setIdRevisor(Usuario idRevisor) { this.idRevisor = idRevisor; }
    public Date getFechaRevision() { return fechaRevision; }
    public void setFechaRevision(Date fechaRevision) { this.fechaRevision = fechaRevision; }

    @Override
    public int hashCode() {
        return idBitacora != null ? idBitacora.hashCode() : 0;
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof BitacoraAnalisis)) {
            return false;
        }
        BitacoraAnalisis other = (BitacoraAnalisis) object;
        return (this.idBitacora != null || other.idBitacora == null)
                && (this.idBitacora == null || this.idBitacora.equals(other.idBitacora));
    }

    @Override
    public String toString() {
        return "modelo.BitacoraAnalisis[ idBitacora=" + idBitacora + " ]";
    }
}
