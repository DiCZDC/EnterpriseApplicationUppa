package CDIs;

import com.uppa.beans.Graficos;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Named;
import logica.MActividad;
import logica.UppaException;
import org.primefaces.model.charts.bar.BarChartModel;

/**
 * H.U.7: vista vistas/admin/actividad.xhtml.
 *
 * @author crstvbl
 */
@Named("aAdminActividad")
@ViewScoped
public class AAdminActividad implements Serializable {

    private static final long serialVersionUID = 1L;
    /** Series de la gráfica apilada ("Sano…" se pinta en verde en Graficos, así que se evita ese prefijo). */
    private static final String CON_HONGO = "Hongo identificado";
    private static final String SIN_HONGO = "Sin hongo detectado";

    @EJB
    private MActividad mActividad;

    private LocalDate desde = LocalDate.now().minusDays(29);
    private LocalDate hasta = LocalDate.now();
    private String unidad = MActividad.DIA;

    private MActividad.Reporte reporte;
    private BarChartModel barrasPeriodo;
    private BarChartModel barrasHora;

    @PostConstruct
    public void init() {
        consultar();
    }

    public void consultar() {
        try {
            reporte = mActividad.reporte(desde, hasta, unidad);
            Map<String, Map<String, Long>> apiladas = new LinkedHashMap<>();
            for (Map.Entry<String, Long> e : reporte.porPeriodo.entrySet()) {
                Map<String, Long> fila = new LinkedHashMap<>();
                fila.put(CON_HONGO, e.getValue());
                fila.put(SIN_HONGO, reporte.sinHongoPorPeriodo.getOrDefault(e.getKey(), 0L));
                apiladas.put(e.getKey(), fila);
            }
            barrasPeriodo = Graficos.barrasApiladas(apiladas, List.of(CON_HONGO, SIN_HONGO),
                    "Imágenes procesadas por " + nombreUnidad());
            Map<String, Long> horas = new LinkedHashMap<>();
            for (int h = 0; h < 24; h++) {
                horas.put(String.format("%02d h", h), reporte.porHora[h]);
            }
            barrasHora = Graficos.barras(horas, "Escaneos", "Escaneos por hora del día", false, false);
        } catch (UppaException e) {
            Mensajes.error(e.getMessage());
        }
    }

    /** Atajos de rango: 7, 30, 90 o 365 días. */
    public void ultimos(int dias) {
        hasta = LocalDate.now();
        desde = hasta.minusDays(dias - 1L);
        consultar();
    }

    private String nombreUnidad() {
        switch (unidad) {
            case MActividad.SEMANA: return "semana";
            case MActividad.MES: return "mes";
            case MActividad.ANIO: return "año";
            default: return "día";
        }
    }

    public String getHorasPicoTexto() {
        if (reporte == null || reporte.horasPico.isEmpty()) {
            return "Sin actividad";
        }
        return reporte.horasPico.stream()
                .map(h -> String.format("%02d:00–%02d:59 (%d)", h, h, reporte.porHora[h]))
                .collect(Collectors.joining(", "));
    }

    public List<Integer> getHorasPico() { return reporte == null ? List.of() : reporte.horasPico; }
    public MActividad.Reporte getReporte() { return reporte; }
    public BarChartModel getBarrasPeriodo() { return barrasPeriodo; }
    public BarChartModel getBarrasHora() { return barrasHora; }
    public LocalDate getDesde() { return desde; }
    public void setDesde(LocalDate desde) { this.desde = desde; }
    public LocalDate getHasta() { return hasta; }
    public void setHasta(LocalDate hasta) { this.hasta = hasta; }
    public String getUnidad() { return unidad; }
    public void setUnidad(String unidad) { this.unidad = unidad; }
    public LocalDate getHoy() { return LocalDate.now(); }
}
