/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package dao;

import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import modelo.Plan;

/**
 *
 * @author daniel
 */
@Stateless
public class PlanFacade extends AbstractFacade<Plan> {

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public PlanFacade() {
        super(Plan.class);
    }

    public Plan findByNombre(String nombre) {
        java.util.List<Plan> r = em.createNamedQuery("Plan.findByNombre", Plan.class)
                .setParameter("nombre", nombre).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** Planes activos ordenados por precio (Gratuito, Estándar, Premium). */
    public java.util.List<Plan> activos() {
        return em.createQuery("SELECT p FROM Plan p WHERE p.activo = TRUE ORDER BY p.precio", Plan.class)
                .getResultList();
    }
}
