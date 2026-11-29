/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package dao;

import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import modelo.Hongo;

/**
 *
 * @author daniel
 */
@Stateless
public class HongoFacade extends AbstractFacade<Hongo> {

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public HongoFacade() {
        super(Hongo.class);
    }

    public Hongo findByNombreCientifico(String nombre) {
        java.util.List<Hongo> r = em.createNamedQuery("Hongo.findByNombreCientifico", Hongo.class)
                .setParameter("nombreCientifico", nombre).setMaxResults(1).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** Autocompletado: especies cuyo nombre científico o común contiene el texto. */
    public java.util.List<Hongo> buscar(String texto, int max) {
        String t = "%" + (texto == null ? "" : texto.trim().toLowerCase()) + "%";
        return em.createQuery("SELECT h FROM Hongo h WHERE LOWER(h.nombreCientifico) LIKE :t OR LOWER(h.nombreComun) LIKE :t "
                + "ORDER BY h.nombreCientifico", Hongo.class)
                .setParameter("t", t).setMaxResults(max).getResultList();
    }
}
