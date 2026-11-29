/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package dao;

import java.util.Date;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import modelo.Analisis;

/**
 *
 * @author daniel
 */
@Stateless
public class AnalisisFacade extends AbstractFacade<Analisis> {

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public AnalisisFacade() {
        super(Analisis.class);
    }

    /**
     * Siguiente id_analisis desde la secuencia analisis_id_seq (db/02_bitacora_y_tutorial.sql), segura con
     * concurrencia. id_analisis forma parte de una PK compuesta, por eso no se usa @GeneratedValue.
     */
    public int siguienteId() {
        return ((Number) em.createNativeQuery("SELECT nextval('analisis_id_seq')").getSingleResult()).intValue();
    }

    /** Análisis de un usuario, del más reciente al más antiguo. max <= 0 = sin límite. */
    public List<Analisis> findByUsuario(int idUsuario, int max) {
        javax.persistence.TypedQuery<Analisis> q = em.createQuery(
                "SELECT a FROM Analisis a WHERE a.idUsuario.idUsuario = :u ORDER BY a.fecha DESC", Analisis.class)
                .setParameter("u", idUsuario);
        if (max > 0) {
            q.setMaxResults(max);
        }
        return q.getResultList();
    }

    /** Busca un análisis por su id lógico, restringido al usuario propietario. */
    public Analisis findByIdYUsuario(int idAnalisis, int idUsuario) {
        List<Analisis> r = em.createQuery(
                "SELECT a FROM Analisis a WHERE a.analisisPK.idAnalisis = :id AND a.idUsuario.idUsuario = :u", Analisis.class)
                .setParameter("id", idAnalisis)
                .setParameter("u", idUsuario)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** Análisis guardados por el usuario desde una fecha (límite mensual del plan, H.U.13). */
    public long contarDesde(int idUsuario, Date desde) {
        return em.createQuery(
                "SELECT COUNT(a) FROM Analisis a WHERE a.idUsuario.idUsuario = :u AND a.fecha >= :d", Long.class)
                .setParameter("u", idUsuario)
                .setParameter("d", desde)
                .getSingleResult();
    }

    public boolean existeImagenDeUsuario(String imagen, int idUsuario) {
        Long n = em.createQuery(
                "SELECT COUNT(a) FROM Analisis a WHERE a.imagenAnalizada = :img AND a.idUsuario.idUsuario = :u", Long.class)
                .setParameter("img", imagen)
                .setParameter("u", idUsuario)
                .getSingleResult();
        return n > 0;
    }

    // ───────────── Consultas para las gráficas ─────────────
    // idUsuario == null → toda la plataforma (analítica global del administrador, H.U.8).

    private static String deUsuario(Integer idUsuario, String conector) {
        return idUsuario == null ? "" : " " + conector + " a.idUsuario.idUsuario = :u";
    }

    private static <Q extends javax.persistence.Query> Q conUsuario(Q q, Integer idUsuario) {
        if (idUsuario != null) {
            q.setParameter("u", idUsuario);
        }
        return q;
    }

    public long contarSanos(Integer idUsuario) {
        return conUsuario(em.createQuery(
                "SELECT COUNT(a) FROM Analisis a WHERE a.idEnfermedad IS NULL" + deUsuario(idUsuario, "AND"), Long.class),
                idUsuario).getSingleResult();
    }

    /** Filas [nombreComunEnfermedad (String), total (Long)]. */
    public List<Object[]> contarPorEnfermedad(Integer idUsuario) {
        return conUsuario(em.createQuery(
                "SELECT e.nombreComun, COUNT(a) FROM Analisis a JOIN a.idEnfermedad e"
                + deUsuario(idUsuario, "WHERE") + " GROUP BY e.nombreComun ORDER BY COUNT(a) DESC", Object[].class),
                idUsuario).getResultList();
    }

    /** Filas [nombreCientificoHongo (String), total (Long)], las max especies más escaneadas. */
    public List<Object[]> contarPorHongo(Integer idUsuario, int max) {
        return conUsuario(em.createQuery(
                "SELECT h.nombreCientifico, COUNT(a) FROM Analisis a JOIN a.hongo h"
                + deUsuario(idUsuario, "WHERE") + " GROUP BY h.nombreCientifico ORDER BY COUNT(a) DESC", Object[].class),
                idUsuario).setMaxResults(max).getResultList();
    }

    /** Filas [fecha (Date), nombreComunEnfermedad (String)] de análisis con enfermedad desde una fecha. */
    public List<Object[]> enfermedadesDesde(Integer idUsuario, Date desde) {
        return conUsuario(em.createQuery(
                "SELECT a.fecha, e.nombreComun FROM Analisis a JOIN a.idEnfermedad e "
                + "WHERE a.fecha >= :desde" + deUsuario(idUsuario, "AND"), Object[].class)
                .setParameter("desde", desde), idUsuario).getResultList();
    }

    /** H.U.8: filas [nombreCientificoHongo, nombreComunEnfermedad o null (sano), total] de toda la plataforma. */
    public List<Object[]> saludPorEspecie() {
        return em.createQuery(
                "SELECT h.nombreCientifico, e.nombreComun, COUNT(a) FROM Analisis a JOIN a.hongo h LEFT JOIN a.idEnfermedad e "
                + "GROUP BY h.nombreCientifico, e.nombreComun", Object[].class)
                .getResultList();
    }

    /**
     * H.U.8: resumen anónimo (sin usuario, imagen ni ubicación) agrupado por mes, especie y estado de salud.
     * Se omiten los grupos con menos de minimoGrupo análisis. Filas
     * [mes 'YYYY-MM', nombreCientifico, familia, estado, total, confianzaMedia].
     */
    public List<Object[]> resumenAnonimo(int minimoGrupo) {
        @SuppressWarnings("unchecked")
        List<Object[]> r = em.createNativeQuery(
                "SELECT to_char(a.fecha, 'YYYY-MM'), h.nombre_cientifico, h.familia, "
                + "COALESCE(e.nombre_cientifico, 'Sano'), COUNT(*), ROUND(AVG(a.precision_identificacion), 2) "
                + "FROM analisis a JOIN hongo h ON h.id_hongo = a.id_hongo "
                + "LEFT JOIN enfermedad e ON e.id_enfermedad = a.id_enfermedad "
                + "GROUP BY 1, 2, 3, 4 HAVING COUNT(*) >= ?1 ORDER BY 1, 2, 4")
                .setParameter(1, minimoGrupo)
                .getResultList();
        return r;
    }

    /** ¿Existe algún análisis con esa imagen? (el administrador puede ver cualquier muestra). */
    public boolean existeImagen(String imagen) {
        return em.createQuery("SELECT COUNT(a) FROM Analisis a WHERE a.imagenAnalizada = :img", Long.class)
                .setParameter("img", imagen)
                .getSingleResult() > 0;
    }
}
