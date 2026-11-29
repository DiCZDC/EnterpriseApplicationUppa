package CDIs;

import java.io.Serializable;
import java.util.List;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.inject.Inject;
import javax.inject.Named;
import logica.MSuscripcion;
import modelo.Plan;
import modelo.Suscripcion;

/**
 * H.U.13 (parcial): vista vistas/facturacion/index.xhtml (planes y plan actual).
 * La contratación con Mercado Pago se habilita al configurar uppa.mp.accessToken.
 *
 * @author crstvbl
 */
@Named("aFacturacion")
@RequestScoped
public class AFacturacion implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private MSuscripcion mSuscripcion;

    @Inject
    private ASesion sesion;

    private List<Plan> planes;
    private Plan actual;
    private Suscripcion suscripcion;
    private long analisisMes;

    @PostConstruct
    public void init() {
        planes = mSuscripcion.planes();
        if (sesion.getIdUsuario() != null) {
            actual = mSuscripcion.planActual(sesion.getIdUsuario());
            suscripcion = mSuscripcion.suscripcionActiva(sesion.getIdUsuario());
            analisisMes = mSuscripcion.analisisDelMes(sesion.getIdUsuario());
        }
    }

    public boolean esActual(Plan p) {
        return actual != null && actual.getIdPlan().equals(p.getIdPlan());
    }

    public boolean esGratuito(Plan p) {
        return p.getPrecio().signum() == 0;
    }

    /** Porcentaje (0-100) de análisis usados del límite mensual del plan. */
    public int getPorcentajeUso() {
        if (actual == null || actual.getLimiteAnalisis() == null) {
            return 0;
        }
        int limite = actual.getLimiteAnalisis();
        return limite <= 0 ? 100 : (int) Math.min(100, 100 * analisisMes / limite);
    }

    public List<Plan> getPlanes() { return planes; }
    public Plan getActual() { return actual; }
    public Suscripcion getSuscripcion() { return suscripcion; }
    public long getAnalisisMes() { return analisisMes; }
    public boolean isPagosHabilitados() { return mSuscripcion.pagosEnLineaHabilitados(); }
}
