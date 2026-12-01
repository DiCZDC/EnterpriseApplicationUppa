/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package dao;

import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import modelo.Suscripcion;

/**
 *
 * @author daniel
 */
@Stateless
public class SuscripcionFacade extends AbstractFacade<Suscripcion> {

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public SuscripcionFacade() {
        super(Suscripcion.class);
    }

    /** Suscripción activa más reciente del usuario, o null (= plan Gratuito). */
    public Suscripcion activa(int idUsuario) {
        java.util.List<Suscripcion> r = em.createQuery(
                "SELECT s FROM Suscripcion s WHERE s.idUsuario.idUsuario = :u AND s.estado = :e "
                + "ORDER BY s.fechaInicio DESC, s.idSuscripcion DESC", Suscripcion.class)
                .setParameter("u", idUsuario)
                .setParameter("e", logica.Planes.SUSCRIPCION_ACTIVA)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** Filas [idUsuario (Integer), nombrePlan (String)] de las suscripciones activas de esos usuarios. */
    public java.util.List<Object[]> planesActivos(java.util.Collection<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return em.createQuery(
                "SELECT s.idUsuario.idUsuario, s.idPlan.nombre FROM Suscripcion s "
                + "WHERE s.estado = :e AND s.idUsuario.idUsuario IN :ids ORDER BY s.fechaInicio", Object[].class)
                .setParameter("e", logica.Planes.SUSCRIPCION_ACTIVA)
                .setParameter("ids", ids)
                .getResultList();
    }

    /** Usuarios distintos con una suscripción activa de pago (precio > 0). */
    public long usuariosDePago() {
        return em.createQuery(
                "SELECT COUNT(DISTINCT s.idUsuario) FROM Suscripcion s WHERE s.estado = :e AND s.idPlan.precio > 0", Long.class)
                .setParameter("e", logica.Planes.SUSCRIPCION_ACTIVA)
                .getSingleResult();
    }

    /** Filas [nombrePlan (String), usuarios (Long)] de las suscripciones activas de pago. */
    public java.util.List<Object[]> usuariosPorPlanDePago() {
        return em.createQuery(
                "SELECT s.idPlan.nombre, COUNT(DISTINCT s.idUsuario) FROM Suscripcion s "
                + "WHERE s.estado = :e AND s.idPlan.precio > 0 GROUP BY s.idPlan.nombre", Object[].class)
                .setParameter("e", logica.Planes.SUSCRIPCION_ACTIVA)
                .getResultList();
    }

    /** MRR: suma del precio mensual de las suscripciones activas de pago. */
    public java.math.BigDecimal ingresoRecurrenteMensual() {
        java.math.BigDecimal r = em.createQuery(
                "SELECT SUM(s.idPlan.precio) FROM Suscripcion s WHERE s.estado = :e AND s.idPlan.precio > 0",
                java.math.BigDecimal.class)
                .setParameter("e", logica.Planes.SUSCRIPCION_ACTIVA)
                .getSingleResult();
        return r == null ? java.math.BigDecimal.ZERO : r;
    }

    /** H.U.13: suscripción por el id del preapproval de Mercado Pago, o null. */
    public Suscripcion findByReferenciaPasarela(String referencia) {
        java.util.List<Suscripcion> r = em.createNamedQuery("Suscripcion.findByReferenciaPasarela", Suscripcion.class)
                .setParameter("referenciaPasarela", referencia).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** H.U.13: suscripción más reciente del usuario en cualquier estado, o null. */
    public Suscripcion ultimaDelUsuario(int idUsuario) {
        java.util.List<Suscripcion> r = em.createQuery(
                "SELECT s FROM Suscripcion s WHERE s.idUsuario.idUsuario = :u ORDER BY s.idSuscripcion DESC", Suscripcion.class)
                .setParameter("u", idUsuario)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** H.U.13: suscripciones del usuario en un estado dado. */
    public java.util.List<Suscripcion> delUsuarioEnEstado(int idUsuario, String estado) {
        return em.createQuery(
                "SELECT s FROM Suscripcion s WHERE s.idUsuario.idUsuario = :u AND s.estado = :e", Suscripcion.class)
                .setParameter("u", idUsuario)
                .setParameter("e", estado)
                .getResultList();
    }
}
