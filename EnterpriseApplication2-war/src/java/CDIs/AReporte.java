package CDIs;

import java.io.Serializable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import logica.MAuditoria;
import logica.UppaException;

/**
 * H.U.9: el usuario reporta un diagnóstico incorrecto (plantillas/reporte-diagnostico.xhtml),
 * incluido en el resultado del escaneo y en el detalle del análisis.
 *
 * @author crstvbl
 */
@Named("aReporte")
@ViewScoped
public class AReporte implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private MAuditoria mAuditoria;

    @Inject
    private ASesion sesion;

    private Integer idBitacora;
    private String comentario;
    private String especieSugerida;
    /** Caché por vista: idBitacora → ya reportado. */
    private final Map<Integer, Boolean> reportados = new HashMap<>();

    public void abrir(Integer id) {
        idBitacora = id;
        comentario = null;
        especieSugerida = null;
    }

    public void enviar() {
        if (idBitacora == null || sesion.getIdUsuario() == null) {
            return;
        }
        try {
            mAuditoria.reportar(sesion.getIdUsuario(), idBitacora, comentario, especieSugerida);
            reportados.put(idBitacora, true);
            org.primefaces.PrimeFaces.current().ajax().addCallbackParam("enviado", true);
            Mensajes.info("¡Gracias! Revisaremos este diagnóstico para mejorar el modelo.");
        } catch (UppaException e) {
            Mensajes.error(e.getMessage());
        }
    }

    public boolean reportado(Integer id) {
        if (id == null || sesion.getIdUsuario() == null) {
            return false;
        }
        return reportados.computeIfAbsent(id, k -> mAuditoria.yaReportado(sesion.getIdUsuario(), k));
    }

    public List<String> completarEspecie(String texto) {
        return mAuditoria.buscarEspecies(texto);
    }

    public int getMaxComentario() { return MAuditoria.MAX_COMENTARIO; }
    public Integer getIdBitacora() { return idBitacora; }
    public String getComentario() { return comentario; }
    public void setComentario(String comentario) { this.comentario = comentario; }
    public String getEspecieSugerida() { return especieSugerida; }
    public void setEspecieSugerida(String especieSugerida) { this.especieSugerida = especieSugerida; }
}
