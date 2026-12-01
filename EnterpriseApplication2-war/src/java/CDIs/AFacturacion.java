package CDIs;

import java.io.Serializable;
import java.util.List;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.servlet.http.HttpServletRequest;
import logica.Configuracion;
import logica.MPagos;
import logica.MSuscripcion;
import logica.UppaException;
import modelo.Plan;
import modelo.Suscripcion;

/**
 * H.U.13: vista vistas/facturacion/index.xhtml (planes, plan actual, contratar y cancelar).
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

    @EJB
    private MPagos mPagos;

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

    /** Crea la suscripción en Mercado Pago y redirige al checkout (init_point). */
    public void contratar(Integer idPlan) {
        if (sesion.getIdUsuario() == null || idPlan == null) {
            return;
        }
        try {
            String initPoint = mPagos.contratar(sesion.getIdUsuario(), idPlan, urlBase());
            FacesContext.getCurrentInstance().getExternalContext().redirect(initPoint);
        } catch (UppaException e) {
            Mensajes.error(e.getMessage());
        } catch (java.io.IOException e) {
            Mensajes.error("No se pudo abrir Mercado Pago: " + e.getMessage());
        }
    }

    /** Cancela la suscripción en Mercado Pago; el usuario vuelve al plan Gratuito. */
    public void cancelar() {
        if (sesion.getIdUsuario() == null) {
            return;
        }
        try {
            mPagos.cancelar(sesion.getIdUsuario());
            Mensajes.info("Tu suscripción se canceló. Vuelves al plan Gratuito.");
            init();
        } catch (UppaException e) {
            Mensajes.error(e.getMessage());
        }
    }

    /** Pasarela simulada: genera y registra el cobro del mes siguiente (para mostrar la recurrencia y la H.U.10). */
    public void simularCobro() {
        if (sesion.getIdUsuario() == null) {
            return;
        }
        try {
            mPagos.simularCobroMensual(sesion.getIdUsuario());
            Mensajes.info("Se registró el cobro del mes siguiente. Puedes verlo en Finanzas.");
            init();
        } catch (UppaException e) {
            Mensajes.error(e.getMessage());
        }
    }

    /** uppa.publicUrl (túnel HTTPS) o, si no está, la URL con la que el usuario abrió la app. */
    private static String urlBase() {
        String publica = Configuracion.urlPublica();
        if (publica != null) {
            return publica;
        }
        ExternalContext ec = FacesContext.getCurrentInstance().getExternalContext();
        HttpServletRequest r = (HttpServletRequest) ec.getRequest();
        String url = r.getRequestURL().toString();
        return url.substring(0, url.indexOf(r.getRequestURI())) + r.getContextPath();
    }

    public List<Plan> getPlanes() { return planes; }
    public Plan getActual() { return actual; }
    public Suscripcion getSuscripcion() { return suscripcion; }
    public long getAnalisisMes() { return analisisMes; }
    public boolean isPagosHabilitados() { return mSuscripcion.pagosEnLineaHabilitados(); }
    public boolean isPagosSimulados() { return Configuracion.mercadoPagoSimulado(); }
}
