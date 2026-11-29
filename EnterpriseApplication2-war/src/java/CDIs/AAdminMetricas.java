package CDIs;

import com.uppa.beans.Graficos;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.inject.Named;
import logica.Configuracion;
import logica.MMetricas;
import org.primefaces.model.charts.donut.DonutChartModel;
import org.primefaces.model.charts.line.LineChartModel;

/**
 * H.U.6: vista vistas/admin/suscripciones.xhtml.
 *
 * @author crstvbl
 */
@Named("aAdminMetricas")
@RequestScoped
public class AAdminMetricas implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final int MESES = 12;

    @EJB
    private MMetricas mMetricas;

    private long total;
    private long dePago;
    private long registradosAnio;
    private double conversion;
    private double avanceEquilibrio;
    private double avanceMeta;
    private Map<String, Long> porPlan;
    private DonutChartModel donaPlanes;
    private LineChartModel lineaAltas;

    @PostConstruct
    public void init() {
        total = mMetricas.totalUsuarios();
        dePago = mMetricas.usuariosDePago();
        registradosAnio = mMetricas.registradosEsteAnio();
        conversion = mMetricas.tasaConversion();
        avanceEquilibrio = mMetricas.avanceEquilibrio();
        avanceMeta = mMetricas.avanceMetaAnual();
        porPlan = mMetricas.usuariosPorPlan();
        donaPlanes = Graficos.dona(porPlan, "Usuarios por plan", false);

        List<Long> altas = new ArrayList<>();
        for (long v : mMetricas.altasPorMes(MESES)) {
            altas.add(v);
        }
        Map<String, List<Long>> serie = new LinkedHashMap<>();
        serie.put("Nuevos usuarios", altas);
        lineaAltas = Graficos.lineas(mMetricas.ultimosMeses(MESES), serie, "Altas por mes (últimos 12 meses)", 3);
    }

    public long getTotal() { return total; }
    public long getDePago() { return dePago; }
    public long getRegistradosAnio() { return registradosAnio; }
    public double getConversion() { return conversion; }
    public double getAvanceEquilibrio() { return avanceEquilibrio; }
    public double getAvanceMeta() { return avanceMeta; }
    public int getMetaEquilibrio() { return Configuracion.metaEquilibrio(); }
    public int getMetaAnual() { return Configuracion.metaAnual(); }
    public long getFaltanEquilibrio() { return Math.max(0, Configuracion.metaEquilibrio() - dePago); }
    public List<Map.Entry<String, Long>> getPorPlan() { return new ArrayList<>(porPlan.entrySet()); }
    public DonutChartModel getDonaPlanes() { return donaPlanes; }
    public LineChartModel getLineaAltas() { return lineaAltas; }
    public boolean isSinUsuarios() { return total == 0; }
}
