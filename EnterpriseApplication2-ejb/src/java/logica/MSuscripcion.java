package logica;

import dao.AnalisisFacade;
import dao.PlanFacade;
import dao.SuscripcionFacade;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import modelo.Plan;
import modelo.Suscripcion;

/**
 * H.U.13 (parcial): planes, plan actual del usuario y límite de análisis por plan.
 * El cobro con Mercado Pago está documentado en docs/INSTRUCCIONES_DESARROLLO_PENDIENTES.md.
 *
 * @author crstvbl
 */
@Stateless
@LocalBean
public class MSuscripcion {

    @EJB
    private PlanFacade planFacade;
    @EJB
    private SuscripcionFacade suscripcionFacade;
    @EJB
    private AnalisisFacade analisisFacade;

    public List<Plan> planes() {
        return planFacade.activos();
    }

    /** Plan vigente: el de la suscripción activa o, si no hay, el Gratuito (puede ser null si no se sembró). */
    public Plan planActual(int idUsuario) {
        Suscripcion s = suscripcionFacade.activa(idUsuario);
        return s != null ? s.getIdPlan() : planFacade.findByNombre(Planes.GRATUITO);
    }

    public Suscripcion suscripcionActiva(int idUsuario) {
        return suscripcionFacade.activa(idUsuario);
    }

    public long analisisDelMes(int idUsuario) {
        Date inicio = Date.from(LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
        return analisisFacade.contarDesde(idUsuario, inicio);
    }

    /** Lanza UppaException si el usuario ya agotó los análisis de su plan este mes (limite_analisis NULL = sin límite). */
    public void verificarLimite(int idUsuario) throws UppaException {
        Plan p = planActual(idUsuario);
        if (p == null || p.getLimiteAnalisis() == null) {
            return;
        }
        if (analisisDelMes(idUsuario) >= p.getLimiteAnalisis()) {
            throw new UppaException("Alcanzaste el límite de " + p.getLimiteAnalisis()
                    + " análisis de este mes en el plan " + p.getNombre()
                    + ". Cambia de plan en la sección Planes para seguir analizando.");
        }
    }

    /** ¿Está configurada la pasarela? (sin Access Token el botón "Contratar" queda deshabilitado). */
    public boolean pagosEnLineaHabilitados() {
        return Configuracion.mercadoPagoAccessToken() != null;
    }
}
