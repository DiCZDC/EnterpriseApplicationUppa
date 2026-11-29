package CDIs;

import com.uppa.beans.Graficos;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import logica.MFinanzas;
import logica.MGraficas;
import logica.Planes;
import logica.UppaException;
import org.primefaces.model.FilterMeta;
import org.primefaces.model.LazyDataModel;
import org.primefaces.model.SortMeta;
import org.primefaces.model.charts.line.LineChartModel;

/**
 * H.U.10 (parcial): vista vistas/admin/finanzas.xhtml.
 *
 * @author crstvbl
 */
@Named("aAdminFinanzas")
@ViewScoped
public class AAdminFinanzas implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final int MESES = 12;

    @EJB
    private MFinanzas mFinanzas;
    @EJB
    private MGraficas mGraficas;

    @Inject
    private ASesion sesion;

    private String estado;
    private BigDecimal ingresosMes;
    private BigDecimal ingresosAnio;
    private BigDecimal ingresosHistoricos;
    private BigDecimal mrr;
    private Map<String, Long> porEstado;
    private LineChartModel lineaIngresos;
    private LazyDataModel<MFinanzas.FilaPago> transacciones;

    @PostConstruct
    public void init() {
        cargarIndicadores();
        transacciones = new LazyDataModel<MFinanzas.FilaPago>() {
            private static final long serialVersionUID = 1L;

            @Override
            public int count(Map<String, FilterMeta> filterBy) {
                return mFinanzas.contarTransacciones(estado);
            }

            @Override
            public List<MFinanzas.FilaPago> load(int first, int pageSize, Map<String, SortMeta> sortBy,
                    Map<String, FilterMeta> filterBy) {
                return mFinanzas.transacciones(estado, first, pageSize);
            }

            @Override
            public String getRowKey(MFinanzas.FilaPago f) {
                return f.getIdPago() + "-" + f.getIdSuscripcion();
            }
        };
    }

    private void cargarIndicadores() {
        ingresosMes = mFinanzas.ingresosMes();
        ingresosAnio = mFinanzas.ingresosAnio();
        ingresosHistoricos = mFinanzas.ingresosHistoricos();
        mrr = mFinanzas.mrr();
        porEstado = mFinanzas.transaccionesPorEstado();
        Map<String, List<BigDecimal>> serie = new LinkedHashMap<>();
        serie.put("Ingresos aprobados (MXN)", Arrays.asList(mFinanzas.ingresosPorMes(MESES)));
        lineaIngresos = Graficos.lineas(mGraficas.ultimosMeses(MESES), serie, "Ingresos por mes (últimos 12 meses)", 0);
    }

    /** Muestra solo las transacciones rechazadas (criterio 3). */
    public void verFallidas() {
        estado = Planes.PAGO_RECHAZADO;
    }

    public void suspender(int idSuscripcion) {
        try {
            mFinanzas.suspenderSuscripcion(sesion.getIdUsuario(), idSuscripcion);
            Mensajes.info("Suscripción #" + idSuscripcion + " suspendida.");
            cargarIndicadores();
        } catch (UppaException e) {
            Mensajes.error(e.getMessage());
        }
    }

    public String claseEstado(String e) {
        if (Planes.PAGO_APROBADO.equals(e)) {
            return "tag-sano";
        }
        return Planes.PAGO_PENDIENTE.equals(e) ? "tag-amarillo" : "tag-rojo";
    }

    public boolean puedeSuspender(MFinanzas.FilaPago f) {
        return f.isFallido() && (Planes.SUSCRIPCION_ACTIVA.equals(f.getEstadoSuscripcion())
                || Planes.SUSCRIPCION_PENDIENTE.equals(f.getEstadoSuscripcion()));
    }

    public List<String> getEstados() { return Planes.ESTADOS_PAGO; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public BigDecimal getIngresosMes() { return ingresosMes; }
    public BigDecimal getIngresosAnio() { return ingresosAnio; }
    public BigDecimal getIngresosHistoricos() { return ingresosHistoricos; }
    public BigDecimal getMrr() { return mrr; }
    public long getFallidas() { return porEstado.getOrDefault(Planes.PAGO_RECHAZADO, 0L); }
    public long getPendientes() { return porEstado.getOrDefault(Planes.PAGO_PENDIENTE, 0L); }
    public long getAprobadas() { return porEstado.getOrDefault(Planes.PAGO_APROBADO, 0L); }
    public LineChartModel getLineaIngresos() { return lineaIngresos; }
    public LazyDataModel<MFinanzas.FilaPago> getTransacciones() { return transacciones; }
}
