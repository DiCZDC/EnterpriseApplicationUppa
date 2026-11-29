/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package dao;

import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import modelo.UsuarioRol;

/**
 *
 * @author daniel
 */
@Stateless
public class UsuarioRolFacade extends AbstractFacade<UsuarioRol> {

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public UsuarioRolFacade() {
        super(UsuarioRol.class);
    }

    /** ¿El usuario tiene asignado el rol con ese nombre? */
    public boolean tieneRol(int idUsuario, String nombreRol) {
        Long n = em.createQuery(
                "SELECT COUNT(ur) FROM UsuarioRol ur WHERE ur.usuarioRolPK.idUsario = :u AND ur.rol.nombre = :r", Long.class)
                .setParameter("u", idUsuario)
                .setParameter("r", nombreRol)
                .getSingleResult();
        return n > 0;
    }

    /** Ids de los usuarios (de la lista dada) que tienen el rol indicado. */
    public java.util.List<Integer> conRol(java.util.Collection<Integer> ids, String nombreRol) {
        if (ids == null || ids.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return em.createQuery(
                "SELECT ur.usuarioRolPK.idUsario FROM UsuarioRol ur WHERE ur.usuarioRolPK.idUsario IN :ids AND ur.rol.nombre = :r",
                Integer.class)
                .setParameter("ids", ids)
                .setParameter("r", nombreRol)
                .getResultList();
    }
}
