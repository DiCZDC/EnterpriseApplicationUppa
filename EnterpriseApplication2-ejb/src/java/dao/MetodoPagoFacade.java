/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package dao;

import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import modelo.MetodoPago;

/**
 *
 * @author daniel
 */
@Stateless
public class MetodoPagoFacade extends AbstractFacade<MetodoPago> {

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public MetodoPagoFacade() {
        super(MetodoPago.class);
    }

    /** H.U.13: método de pago genérico de Mercado Pago del usuario (tipo = 'mercadopago'), o null. */
    public MetodoPago deMercadoPago(int idUsuario) {
        java.util.List<MetodoPago> r = em.createQuery(
                "SELECT m FROM MetodoPago m WHERE m.metodoPagoPK.idUsuario = :u AND m.tipo = :t", MetodoPago.class)
                .setParameter("u", idUsuario)
                .setParameter("t", logica.Planes.METODO_MERCADOPAGO)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** Siguiente id_metodo_pago (la tabla no tiene secuencia; MAX + 1 global, como db/90_datos_prueba_pagos.sql). */
    public int siguienteId() {
        return ((Number) em.createNativeQuery("SELECT COALESCE(MAX(id_metodo_pago), 0) + 1 FROM metodo_pago")
                .getSingleResult()).intValue();
    }
}
