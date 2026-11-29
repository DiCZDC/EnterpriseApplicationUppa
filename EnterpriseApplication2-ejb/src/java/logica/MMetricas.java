package logica;

import dao.PlanFacade;
import dao.SuscripcionFacade;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import modelo.Plan;

/**
 * H.U.6: indicadores de usuarios registrados y su distribución por plan de suscripción.
 *
 * @author crstvbl
 */
@Stateless
@LocalBean
public class MMetricas {

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @EJB
    private SuscripcionFacade suscripcionFacade;
    @EJB
    private PlanFacade planFacade;
    @EJB
    private MGraficas mGraficas;

    public long totalUsuarios() {
        return em.createQuery("SELECT COUNT(u) FROM Usuario u", Long.class).getSingleResult();
    }

    public long usuariosDePago() {
        return suscripcionFacade.usuariosDePago();
    }

    /**
     * Plan → número de usuarios, en el orden de precio de los planes (Gratuito primero).
     * Gratuito = usuarios sin suscripción de pago activa.
     */
    public Map<String, Long> usuariosPorPlan() {
        Map<String, Long> pago = new LinkedHashMap<>();
        for (Object[] f : suscripcionFacade.usuariosPorPlanDePago()) {
            pago.put((String) f[0], ((Number) f[1]).longValue());
        }
        long total = totalUsuarios();
        long dePago = usuariosDePago();

        Map<String, Long> r = new LinkedHashMap<>();
        List<Plan> planes = planFacade.activos();
        for (Plan p : planes) {
            r.put(p.getNombre(), Planes.GRATUITO.equals(p.getNombre())
                    ? Math.max(0, total - dePago)
                    : pago.getOrDefault(p.getNombre(), 0L));
        }
        if (planes.isEmpty()) {
            r.put(Planes.GRATUITO, Math.max(0, total - dePago));
        }
        for (Map.Entry<String, Long> e : pago.entrySet()) { // planes inactivos con suscriptores
            r.putIfAbsent(e.getKey(), e.getValue());
        }
        return r;
    }

    /** Porcentaje 0-100 (con un decimal) de usuarios de pago sobre el total. */
    public double tasaConversion() {
        long total = totalUsuarios();
        return total == 0 ? 0 : redondear(100.0 * usuariosDePago() / total);
    }

    /** Porcentaje (0-100, tope 100) hacia el punto de equilibrio de usuarios de pago. */
    public double avanceEquilibrio() {
        return porcentaje(usuariosDePago(), Configuracion.metaEquilibrio());
    }

    /** Porcentaje (0-100, tope 100) hacia la meta anual de usuarios registrados en el año en curso. */
    public double avanceMetaAnual() {
        return porcentaje(registradosEsteAnio(), Configuracion.metaAnual());
    }

    public long registradosEsteAnio() {
        Date inicio = Date.from(YearMonth.now().withMonth(1).atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
        return em.createQuery("SELECT COUNT(u) FROM Usuario u WHERE u.fechaRegistro >= :d", Long.class)
                .setParameter("d", inicio)
                .getSingleResult();
    }

    /** Altas de usuarios por mes de los últimos n meses (alineado con MGraficas.ultimosMeses(n)). */
    public long[] altasPorMes(int n) {
        ZoneId zona = ZoneId.systemDefault();
        YearMonth inicio = YearMonth.now().minusMonths(n - 1L);
        Date desde = Date.from(inicio.atDay(1).atStartOfDay(zona).toInstant());
        long[] r = new long[n];
        List<Date> fechas = em.createQuery("SELECT u.fechaRegistro FROM Usuario u WHERE u.fechaRegistro >= :d", Date.class)
                .setParameter("d", desde)
                .getResultList();
        for (Date f : fechas) {
            int idx = (int) java.time.temporal.ChronoUnit.MONTHS.between(inicio,
                    YearMonth.from(f.toInstant().atZone(zona)));
            if (idx >= 0 && idx < n) {
                r[idx]++;
            }
        }
        return r;
    }

    public List<String> ultimosMeses(int n) {
        return mGraficas.ultimosMeses(n);
    }

    private static double porcentaje(long valor, int meta) {
        return meta <= 0 ? 0 : Math.min(100, redondear(100.0 * valor / meta));
    }

    private static double redondear(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
