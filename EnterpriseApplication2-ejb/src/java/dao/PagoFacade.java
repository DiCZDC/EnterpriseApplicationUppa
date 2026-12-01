/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package dao;

import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import modelo.Pago;

/**
 *
 * @author daniel
 */
@Stateless
public class PagoFacade extends AbstractFacade<Pago> {

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public PagoFacade() {
        super(Pago.class);
    }

    /** H.U.13: pago por el id de la transacción en Mercado Pago (índice único de db/02), o null. */
    public Pago findByReferenciaPasarela(String referencia) {
        java.util.List<Pago> r = em.createNamedQuery("Pago.findByReferenciaPasarela", Pago.class)
                .setParameter("referenciaPasarela", referencia).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /**
     * Siguiente id_pago (la tabla no tiene secuencia; MAX + 1 global). Si dos webhooks chocan, el segundo falla por la
     * llave primaria, responde 500 y Mercado Pago lo reintenta.
     */
    public int siguienteId() {
        return ((Number) em.createNativeQuery("SELECT COALESCE(MAX(id_pago), 0) + 1 FROM pago")
                .getSingleResult()).intValue();
    }
}
