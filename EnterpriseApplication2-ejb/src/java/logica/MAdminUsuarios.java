package logica;

import dao.CredencialFacade;
import dao.PlanFacade;
import dao.SuscripcionFacade;
import dao.UsuarioFacade;
import dao.UsuarioRolFacade;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;
import modelo.Credencial;
import modelo.Plan;
import modelo.Usuario;

/**
 * H.U.5: consulta, búsqueda, filtrado y gestión del estatus de las cuentas de usuario.
 *
 * @author crstvbl
 */
@Stateless
@LocalBean
public class MAdminUsuarios {

    private static final Logger LOG = Logger.getLogger(MAdminUsuarios.class.getName());

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @EJB
    private UsuarioFacade usuarioFacade;
    @EJB
    private CredencialFacade credencialFacade;
    @EJB
    private SuscripcionFacade suscripcionFacade;
    @EJB
    private UsuarioRolFacade usuarioRolFacade;
    @EJB
    private PlanFacade planFacade;

    /** Columnas por las que se permite ordenar (campo de la vista → expresión JPQL). */
    private static final Map<String, String> ORDEN = Map.of(
            "nombre", "u.nombre",
            "email", "u.email",
            "fechaRegistro", "u.fechaRegistro",
            "estado", "u.estado");

    /**
     * @param texto  busca en nombre, usuario o correo (vacío = todos)
     * @param estado activo | suspendido | cancelado (vacío = todos)
     * @param plan   nombre del plan (vacío = todos). "Gratuito" = sin suscripción de pago activa
     */
    public List<FilaUsuario> buscar(String texto, String estado, String plan, int primero, int tamano,
            String ordenarPor, boolean ascendente) {
        String orden = ordenarPor == null ? "u.fechaRegistro" : ORDEN.getOrDefault(ordenarPor, "u.fechaRegistro");
        String dir = ordenarPor == null ? "DESC" : (ascendente ? "ASC" : "DESC");
        TypedQuery<Usuario> q = em.createQuery(
                "SELECT u FROM Usuario u" + where(texto, estado, plan) + " ORDER BY " + orden + " " + dir + ", u.idUsuario",
                Usuario.class);
        parametros(q, texto, estado, plan);
        List<Usuario> usuarios = q.setFirstResult(primero).setMaxResults(tamano).getResultList();

        List<FilaUsuario> filas = new ArrayList<>();
        for (Usuario u : usuarios) {
            filas.add(new FilaUsuario(u.getIdUsuario(), u.getNombre(), u.getNombreUsuario(), u.getEmail(),
                    u.getFechaRegistro(), u.getEstado()));
        }
        completar(filas);
        return filas;
    }

    public int contar(String texto, String estado, String plan) {
        TypedQuery<Long> q = em.createQuery("SELECT COUNT(u) FROM Usuario u" + where(texto, estado, plan), Long.class);
        parametros(q, texto, estado, plan);
        return q.getSingleResult().intValue();
    }

    public FilaUsuario fila(int idUsuario) {
        Usuario u = usuarioFacade.find(idUsuario);
        if (u == null) {
            return null;
        }
        FilaUsuario f = new FilaUsuario(u.getIdUsuario(), u.getNombre(), u.getNombreUsuario(), u.getEmail(),
                u.getFechaRegistro(), u.getEstado());
        List<FilaUsuario> l = new ArrayList<>();
        l.add(f);
        completar(l);
        return f;
    }

    /** Nombres de los planes, para el filtro de la vista. */
    public List<String> nombresPlanes() {
        return planFacade.activos().stream().map(Plan::getNombre).collect(Collectors.toList());
    }

    /** Cambia usuario.estado. Un administrador no puede cambiar su propio estatus. */
    public void cambiarEstado(int idAdministrador, int idUsuario, String nuevoEstado) throws UppaException {
        if (!Planes.ESTADOS_CUENTA.contains(nuevoEstado)) {
            throw new UppaException("Estatus no válido.");
        }
        if (idAdministrador == idUsuario) {
            throw new UppaException("No puedes cambiar el estatus de tu propia cuenta.");
        }
        Usuario u = usuarioFacade.find(idUsuario);
        if (u == null) {
            throw new UppaException("El usuario ya no existe.");
        }
        u.setEstado(nuevoEstado);
        usuarioFacade.edit(u);
        LOG.info(() -> "Úppa admin " + idAdministrador + ": usuario " + idUsuario + " → " + nuevoEstado);
    }

    /**
     * Restablece las credenciales: genera una contraseña temporal, desbloquea la cuenta e invalida
     * cualquier token de recuperación. Devuelve la contraseña en claro para mostrarla UNA vez.
     */
    public String restablecerContrasena(int idAdministrador, int idUsuario) throws UppaException {
        Credencial c = credencialFacade.find(idUsuario);
        if (c == null) {
            throw new UppaException("El usuario no tiene credenciales registradas.");
        }
        String temporal = Contrasenas.temporal();
        String salt = Contrasenas.nuevoSalt();
        c.setSalt(salt);
        c.setPasswordHash(Contrasenas.hash(temporal, salt));
        c.setAlgoritmoHash(Contrasenas.ALGORITMO);
        c.setIntentosFallidos(0);
        c.setBloqueadoHasta(null);
        c.setTokenRecuperacion(null);
        c.setExpiracionToken(null);
        c.setFechaCambioPassword(new Date());
        credencialFacade.edit(c);
        LOG.info(() -> "Úppa admin " + idAdministrador + ": credenciales restablecidas del usuario " + idUsuario);
        return temporal;
    }

    // ───────────── auxiliares ─────────────

    private static String where(String texto, String estado, String plan) {
        List<String> c = new ArrayList<>();
        if (vacio(texto) != null) {
            c.add("(LOWER(u.nombre) LIKE :t OR LOWER(u.email) LIKE :t OR LOWER(u.nombreUsuario) LIKE :t)");
        }
        if (vacio(estado) != null) {
            c.add("u.estado = :e");
        }
        if (vacio(plan) != null) {
            if (Planes.GRATUITO.equals(plan)) {
                c.add("NOT EXISTS (SELECT s FROM Suscripcion s WHERE s.idUsuario = u AND s.estado = :sa AND s.idPlan.precio > 0)");
            } else {
                c.add("EXISTS (SELECT s FROM Suscripcion s WHERE s.idUsuario = u AND s.estado = :sa AND s.idPlan.nombre = :p)");
            }
        }
        return c.isEmpty() ? "" : " WHERE " + String.join(" AND ", c);
    }

    private static void parametros(TypedQuery<?> q, String texto, String estado, String plan) {
        if (vacio(texto) != null) {
            q.setParameter("t", "%" + texto.trim().toLowerCase() + "%");
        }
        if (vacio(estado) != null) {
            q.setParameter("e", estado);
        }
        if (vacio(plan) != null) {
            q.setParameter("sa", Planes.SUSCRIPCION_ACTIVA);
            if (!Planes.GRATUITO.equals(plan)) {
                q.setParameter("p", plan);
            }
        }
    }

    /** Añade a cada fila su plan activo y si es administrador (2 consultas por página). */
    private void completar(List<FilaUsuario> filas) {
        if (filas.isEmpty()) {
            return;
        }
        List<Integer> ids = filas.stream().map(FilaUsuario::getIdUsuario).collect(Collectors.toList());
        Map<Integer, String> planes = new HashMap<>();
        for (Object[] f : suscripcionFacade.planesActivos(ids)) {
            planes.put((Integer) f[0], (String) f[1]); // ordenado por fecha: queda el más reciente
        }
        List<Integer> admins = usuarioRolFacade.conRol(ids, InicializadorDatos.ROL_ADMIN);
        for (FilaUsuario f : filas) {
            f.setPlan(planes.getOrDefault(f.getIdUsuario(), Planes.GRATUITO));
            f.setAdministrador(admins.contains(f.getIdUsuario()));
        }
    }

    private static String vacio(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
