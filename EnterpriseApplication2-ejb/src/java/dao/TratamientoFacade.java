/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package dao;

import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import modelo.Tratamiento;

/**
 *
 * @author daniel
 */
@Stateless
public class TratamientoFacade extends AbstractFacade<Tratamiento> {

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public TratamientoFacade() {
        super(Tratamiento.class);
    }

    /** Tratamientos de una enfermedad ordenados por su id (orden de los pasos). */
    public java.util.List<Tratamiento> findByEnfermedad(int idEnfermedad) {
        return em.createQuery("SELECT t FROM Tratamiento t WHERE t.tratamientoPK.idEnfermedad = :e "
                + "ORDER BY t.tratamientoPK.idTratamiento", Tratamiento.class)
                .setParameter("e", idEnfermedad).getResultList();
    }

    /**
     * H.U.2: tratamientos de la combinación hongo-enfermedad: primero los específicos de esa especie
     * y después los genéricos (id_hongo NULL). Con hongo null devuelve solo los genéricos.
     */
    public java.util.List<Tratamiento> findByEnfermedadYHongo(int idEnfermedad, Integer idHongo) {
        javax.persistence.TypedQuery<Tratamiento> q = em.createQuery(
                "SELECT t FROM Tratamiento t LEFT JOIN t.hongo h WHERE t.tratamientoPK.idEnfermedad = :e "
                + "AND (h IS NULL" + (idHongo == null ? "" : " OR h.idHongo = :h") + ") "
                + "ORDER BY t.tratamientoPK.idTratamiento", Tratamiento.class)
                .setParameter("e", idEnfermedad);
        if (idHongo != null) {
            q.setParameter("h", idHongo);
        }
        java.util.List<Tratamiento> r = new java.util.ArrayList<>(q.getResultList());
        r.sort(java.util.Comparator.comparing((Tratamiento t) -> t.getHongo() == null)); // estable: específicos primero
        return r;
    }
}
