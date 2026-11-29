package dao;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;
import modelo.BitacoraAnalisis;

/**
 * Acceso a bitacora_analisis (H.U.7 y H.U.9).
 *
 * @author crstvbl
 */
@Stateless
public class BitacoraAnalisisFacade extends AbstractFacade<BitacoraAnalisis> {

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public BitacoraAnalisisFacade() {
        super(BitacoraAnalisis.class);
    }

    /** Fila de bitácora asociada a un análisis guardado, o null. */
    public BitacoraAnalisis findByIdAnalisis(int idAnalisis) {
        List<BitacoraAnalisis> r = em.createNamedQuery("BitacoraAnalisis.findByIdAnalisis", BitacoraAnalisis.class)
                .setParameter("idAnalisis", idAnalisis).setMaxResults(1).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** Busca una fila solo si pertenece al usuario (para el reporte "diagnóstico incorrecto"). */
    public BitacoraAnalisis findByIdYUsuario(int idBitacora, int idUsuario) {
        List<BitacoraAnalisis> r = em.createQuery(
                "SELECT b FROM BitacoraAnalisis b WHERE b.idBitacora = :id AND b.idUsuario.idUsuario = :u", BitacoraAnalisis.class)
                .setParameter("id", idBitacora).setParameter("u", idUsuario).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** ¿La imagen está registrada en la bitácora del usuario? (o de cualquiera si idUsuario es null) */
    public boolean existeImagen(String imagen, Integer idUsuario) {
        TypedQuery<Long> q = em.createQuery("SELECT COUNT(b) FROM BitacoraAnalisis b WHERE b.imagen = :img"
                + (idUsuario == null ? "" : " AND b.idUsuario.idUsuario = :u"), Long.class)
                .setParameter("img", imagen);
        if (idUsuario != null) {
            q.setParameter("u", idUsuario);
        }
        return q.getSingleResult() > 0;
    }

    /**
     * Auditoría (H.U.9): inferencias sin hongo detectado, con confianza de especie o de salud menor al umbral,
     * o reportadas por el usuario.
     * @param soloReportadas solo las marcadas por el usuario
     * @param soloSinRevisar excluye las ya revisadas por un curador
     */
    public List<BitacoraAnalisis> dudosas(BigDecimal umbral, boolean soloReportadas, boolean soloSinRevisar,
            Date desde, Date hasta, int primero, int max) {
        TypedQuery<BitacoraAnalisis> q = em.createQuery("SELECT b" + filtroDudosas(soloReportadas, soloSinRevisar, desde, hasta)
                + " ORDER BY b.reportadoUsuario DESC, b.confianzaEspecie ASC, b.fecha DESC", BitacoraAnalisis.class);
        parametros(q, umbral, soloReportadas, desde, hasta);
        q.setFirstResult(primero);
        if (max > 0) {
            q.setMaxResults(max);
        }
        return q.getResultList();
    }

    public long contarDudosas(BigDecimal umbral, boolean soloReportadas, boolean soloSinRevisar, Date desde, Date hasta) {
        TypedQuery<Long> q = em.createQuery("SELECT COUNT(b)" + filtroDudosas(soloReportadas, soloSinRevisar, desde, hasta), Long.class);
        parametros(q, umbral, soloReportadas, desde, hasta);
        return q.getSingleResult();
    }

    // ───────────── H.U.7: actividad de la plataforma (todas las fotos procesadas) ─────────────

    /**
     * Filas [inicioDelPeriodo (java.util.Date), total (Number), sinHongo (Number)] entre dos fechas.
     * @param unidad day | week | month | year (validado: se concatena en el SQL)
     */
    public List<Object[]> escaneosPorPeriodo(String unidad, Date desde, Date hasta) {
        if (!java.util.Arrays.asList("day", "week", "month", "year").contains(unidad)) {
            throw new IllegalArgumentException("Unidad no válida: " + unidad);
        }
        @SuppressWarnings("unchecked")
        List<Object[]> r = em.createNativeQuery(
                "SELECT date_trunc('" + unidad + "', fecha) AS p, COUNT(*), COUNT(*) FILTER (WHERE NOT detectado) "
                + "FROM bitacora_analisis WHERE fecha >= ?1 AND fecha < ?2 GROUP BY p ORDER BY p")
                .setParameter(1, desde, javax.persistence.TemporalType.TIMESTAMP)
                .setParameter(2, hasta, javax.persistence.TemporalType.TIMESTAMP)
                .getResultList();
        return r;
    }

    /** Filas [hora 0-23 (Number), total (Number)] entre dos fechas. */
    public List<Object[]> escaneosPorHora(Date desde, Date hasta) {
        @SuppressWarnings("unchecked")
        List<Object[]> r = em.createNativeQuery(
                "SELECT CAST(EXTRACT(HOUR FROM fecha) AS integer) AS h, COUNT(*) FROM bitacora_analisis "
                + "WHERE fecha >= ?1 AND fecha < ?2 GROUP BY h ORDER BY h")
                .setParameter(1, desde, javax.persistence.TemporalType.TIMESTAMP)
                .setParameter(2, hasta, javax.persistence.TemporalType.TIMESTAMP)
                .getResultList();
        return r;
    }

    /** H.U.7: [total de inferencias, sin hongo detectado, usuarios distintos] entre dos fechas. */
    public long[] totalesEntre(Date desde, Date hasta) {
        Object[] r = em.createQuery("SELECT COUNT(b), SUM(CASE WHEN b.detectado = FALSE THEN 1 ELSE 0 END), "
                + "COUNT(DISTINCT b.idUsuario) FROM BitacoraAnalisis b WHERE b.fecha >= :d AND b.fecha < :h", Object[].class)
                .setParameter("d", desde).setParameter("h", hasta).getSingleResult();
        return new long[]{numero(r[0]), numero(r[1]), numero(r[2])};
    }

    /** H.U.9: total de inferencias (opcionalmente en un rango) y cuántas reportó el usuario. */
    public long[] totales(Date desde, Date hasta) {
        String w = " WHERE 1 = 1" + (desde == null ? "" : " AND b.fecha >= :desde") + (hasta == null ? "" : " AND b.fecha < :hasta");
        javax.persistence.Query q = em.createQuery("SELECT COUNT(b), SUM(CASE WHEN b.reportadoUsuario = TRUE THEN 1 ELSE 0 END), "
                + "SUM(CASE WHEN b.revisado = TRUE THEN 1 ELSE 0 END) FROM BitacoraAnalisis b" + w);
        parametros(q, null, true, desde, hasta);
        Object[] r = (Object[]) q.getSingleResult();
        return new long[]{numero(r[0]), numero(r[1]), numero(r[2])};
    }

    private static String filtroDudosas(boolean soloReportadas, boolean soloSinRevisar, Date desde, Date hasta) {
        StringBuilder w = new StringBuilder(" FROM BitacoraAnalisis b WHERE ");
        w.append(soloReportadas ? "b.reportadoUsuario = TRUE"
                : "(b.reportadoUsuario = TRUE OR b.detectado = FALSE OR b.confianzaEspecie < :umbral "
                + "OR b.confianzaSalud < :umbral)");
        if (soloSinRevisar) {
            w.append(" AND b.revisado = FALSE");
        }
        if (desde != null) {
            w.append(" AND b.fecha >= :desde");
        }
        if (hasta != null) {
            w.append(" AND b.fecha < :hasta");
        }
        return w.toString();
    }

    private static void parametros(javax.persistence.Query q, BigDecimal umbral, boolean soloReportadas, Date desde, Date hasta) {
        if (!soloReportadas) {
            q.setParameter("umbral", umbral);
        }
        if (desde != null) {
            q.setParameter("desde", desde);
        }
        if (hasta != null) {
            q.setParameter("hasta", hasta);
        }
    }

    private static long numero(Object o) {
        return o == null ? 0 : ((Number) o).longValue();
    }
}
