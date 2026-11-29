package logica;

import dao.SuscripcionFacade;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;
import modelo.Pago;
import modelo.Suscripcion;

/**
 * H.U.10 (parcial): ingresos, MRR e historial de transacciones registradas en la tabla pago.
 * Los pagos los registrará el webhook de Mercado Pago (H.U.13); mientras tanto el panel
 * funciona con los datos que existan (o con db/90_datos_prueba_pagos.sql en desarrollo).
 *
 * @author crstvbl
 */
@Stateless
@LocalBean
public class MFinanzas {

    private static final Logger LOG = Logger.getLogger(MFinanzas.class.getName());

    @PersistenceContext(unitName = "EnterpriseApplication2-ejbPU")
    private EntityManager em;

    @EJB
    private SuscripcionFacade suscripcionFacade;

    /** Fila del historial de transacciones. */
    public static class FilaPago implements Serializable {
        private static final long serialVersionUID = 1L;
        private final int idPago;
        private final int idSuscripcion;
        private final Date fecha;
        private final String referencia;
        private final String usuario;
        private final String email;
        private final String plan;
        private final BigDecimal monto;
        private final String moneda;
        private final String estado;
        private final String estadoSuscripcion;

        FilaPago(Pago p) {
            Suscripcion s = p.getSuscripcion();
            idPago = p.getPagoPK().getIdPago();
            idSuscripcion = p.getPagoPK().getIdSuscripcion();
            fecha = p.getFechaPago();
            referencia = p.getReferenciaPasarela();
            usuario = s.getIdUsuario().getNombre();
            email = s.getIdUsuario().getEmail();
            plan = s.getIdPlan().getNombre();
            monto = p.getMonto();
            moneda = p.getMoneda();
            estado = p.getEstado();
            estadoSuscripcion = s.getEstado();
        }

        public int getIdPago() { return idPago; }
        public int getIdSuscripcion() { return idSuscripcion; }
        public Date getFecha() { return fecha; }
        public String getReferencia() { return referencia; }
        public String getUsuario() { return usuario; }
        public String getEmail() { return email; }
        public String getPlan() { return plan; }
        public BigDecimal getMonto() { return monto; }
        public String getMoneda() { return moneda; }
        public String getEstado() { return estado; }
        public String getEstadoSuscripcion() { return estadoSuscripcion; }
        public boolean isFallido() { return Planes.PAGO_RECHAZADO.equals(estado); }
    }

    /** Ingresos aprobados del mes en curso. */
    public BigDecimal ingresosMes() {
        return aprobadosDesde(LocalDate.now().withDayOfMonth(1));
    }

    /** Ingresos aprobados del año en curso. */
    public BigDecimal ingresosAnio() {
        return aprobadosDesde(LocalDate.now().withDayOfYear(1));
    }

    /** Ingresos aprobados históricos. */
    public BigDecimal ingresosHistoricos() {
        BigDecimal r = em.createQuery("SELECT SUM(p.monto) FROM Pago p WHERE p.estado = :e", BigDecimal.class)
                .setParameter("e", Planes.PAGO_APROBADO)
                .getSingleResult();
        return r == null ? BigDecimal.ZERO : r;
    }

    public BigDecimal mrr() {
        return suscripcionFacade.ingresoRecurrenteMensual();
    }

    /** estado del pago → número de transacciones (los tres estados siempre presentes). */
    public Map<String, Long> transaccionesPorEstado() {
        Map<String, Long> r = new LinkedHashMap<>();
        for (String e : Planes.ESTADOS_PAGO) {
            r.put(e, 0L);
        }
        for (Object[] f : em.createQuery("SELECT p.estado, COUNT(p) FROM Pago p GROUP BY p.estado", Object[].class)
                .getResultList()) {
            r.put((String) f[0], ((Number) f[1]).longValue());
        }
        return r;
    }

    /** Ingresos aprobados por mes de los últimos n meses. */
    public BigDecimal[] ingresosPorMes(int n) {
        ZoneId zona = ZoneId.systemDefault();
        java.time.YearMonth inicio = java.time.YearMonth.now().minusMonths(n - 1L);
        BigDecimal[] r = new BigDecimal[n];
        java.util.Arrays.fill(r, BigDecimal.ZERO);
        for (Object[] f : em.createQuery(
                "SELECT p.fechaPago, p.monto FROM Pago p WHERE p.estado = :e AND p.fechaPago >= :d", Object[].class)
                .setParameter("e", Planes.PAGO_APROBADO)
                .setParameter("d", Date.from(inicio.atDay(1).atStartOfDay(zona).toInstant()))
                .getResultList()) {
            int idx = (int) java.time.temporal.ChronoUnit.MONTHS.between(inicio,
                    java.time.YearMonth.from(((Date) f[0]).toInstant().atZone(zona)));
            if (idx >= 0 && idx < n) {
                r[idx] = r[idx].add((BigDecimal) f[1]);
            }
        }
        return r;
    }

    /** Historial de transacciones (más recientes primero). estado vacío = todos. */
    public List<FilaPago> transacciones(String estado, int primero, int max) {
        TypedQuery<Pago> q = em.createQuery("SELECT p FROM Pago p" + filtro(estado) + " ORDER BY p.fechaPago DESC", Pago.class);
        if (estado != null && !estado.isBlank()) {
            q.setParameter("e", estado);
        }
        List<FilaPago> r = new ArrayList<>();
        for (Pago p : q.setFirstResult(primero).setMaxResults(max).getResultList()) {
            r.add(new FilaPago(p));
        }
        return r;
    }

    public int contarTransacciones(String estado) {
        TypedQuery<Long> q = em.createQuery("SELECT COUNT(p) FROM Pago p" + filtro(estado), Long.class);
        if (estado != null && !estado.isBlank()) {
            q.setParameter("e", estado);
        }
        return q.getSingleResult().intValue();
    }

    /** Suspende la suscripción asociada a un pago fallido (acción manual del administrador). */
    public void suspenderSuscripcion(int idAdministrador, int idSuscripcion) throws UppaException {
        Suscripcion s = suscripcionFacade.find(idSuscripcion);
        if (s == null) {
            throw new UppaException("La suscripción ya no existe.");
        }
        if (!Planes.SUSCRIPCION_ACTIVA.equals(s.getEstado()) && !Planes.SUSCRIPCION_PENDIENTE.equals(s.getEstado())) {
            throw new UppaException("La suscripción no está activa (estado: " + s.getEstado() + ").");
        }
        s.setEstado(Planes.SUSCRIPCION_SUSPENDIDA);
        suscripcionFacade.edit(s);
        LOG.info(() -> "Úppa admin " + idAdministrador + ": suscripción " + idSuscripcion + " suspendida por pago fallido");
    }

    private BigDecimal aprobadosDesde(LocalDate desde) {
        BigDecimal r = em.createQuery(
                "SELECT SUM(p.monto) FROM Pago p WHERE p.estado = :e AND p.fechaPago >= :d", BigDecimal.class)
                .setParameter("e", Planes.PAGO_APROBADO)
                .setParameter("d", Date.from(desde.atStartOfDay(ZoneId.systemDefault()).toInstant()))
                .getSingleResult();
        return r == null ? BigDecimal.ZERO : r;
    }

    private static String filtro(String estado) {
        return estado == null || estado.isBlank() ? "" : " WHERE p.estado = :e";
    }
}
