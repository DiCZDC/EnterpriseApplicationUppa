package CDIs;

import java.io.Serializable;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import logica.MPagos;
import logica.Planes;
import logica.UppaException;
import modelo.Suscripcion;

/**
 * H.U.13: vistas/facturacion/resultado.xhtml, el back_url al que Mercado Pago regresa al usuario.
 * El estado se lee de la BD tras consultar la API (sincronizar), nunca de los parámetros de la URL.
 * Mientras siga "pendiente" la vista vuelve a consultar cada 3 s durante un minuto como máximo.
 *
 * @author crstvbl
 */
@Named("aResultadoPago")
@ViewScoped
public class AResultadoPago implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final int MAX_CONSULTAS = 20;

    @EJB
    private MPagos mPagos;

    @Inject
    private ASesion sesion;

    /** preapproval_id que Mercado Pago agrega al back_url (solo para elegir la suscripción; se verifica el dueño). */
    private String idPreapproval;
    private Suscripcion suscripcion;
    private int consultas;
    private String error;

    @PostConstruct
    public void init() {
        idPreapproval = FacesContext.getCurrentInstance().getExternalContext()
                .getRequestParameterMap().get("preapproval_id");
        if (idPreapproval != null && (idPreapproval.isBlank() || idPreapproval.length() > 100)) {
            idPreapproval = null;
        }
        refrescar();
    }

    public void refrescar() {
        if (sesion.getIdUsuario() == null) {
            return;
        }
        consultas++;
        try {
            suscripcion = mPagos.sincronizar(sesion.getIdUsuario(), idPreapproval);
            error = null;
        } catch (UppaException e) {
            error = e.getMessage();
            suscripcion = mPagos.ultima(sesion.getIdUsuario(), idPreapproval);
        }
    }

    public boolean isPendiente() {
        return suscripcion != null && Planes.SUSCRIPCION_PENDIENTE.equals(suscripcion.getEstado());
    }

    public boolean isActiva() {
        return suscripcion != null && Planes.SUSCRIPCION_ACTIVA.equals(suscripcion.getEstado());
    }

    /** Seguir consultando: pendiente y sin agotar el minuto. */
    public boolean isSondear() {
        return isPendiente() && consultas < MAX_CONSULTAS;
    }

    public Suscripcion getSuscripcion() { return suscripcion; }
    public String getError() { return error; }
}
