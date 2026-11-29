package CDIs;

import com.uppa.beans.Graficos;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.inject.Named;
import logica.Configuracion;
import logica.MAnalitica;
import org.primefaces.model.charts.bar.BarChartModel;
import org.primefaces.model.charts.donut.DonutChartModel;

/**
 * H.U.8: vista vistas/admin/analitica.xhtml.
 *
 * @author crstvbl
 */
@Named("aAdminAnalitica")
@RequestScoped
public class AAdminAnalitica implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private MAnalitica mAnalitica;

    private Map<String, Long> ranking;
    private Map<String, Long> estado;
    private BarChartModel barrasRanking;
    private DonutChartModel donaSalud;
    private BarChartModel barrasSaludEspecie;
    private long total;

    @PostConstruct
    public void init() {
        ranking = mAnalitica.rankingEspecies(10);
        estado = mAnalitica.estadoGlobal();
        total = estado.values().stream().mapToLong(Long::longValue).sum();
        barrasRanking = Graficos.barras(ranking, "Escaneos", "Top 10 especies más escaneadas", true, true);
        donaSalud = Graficos.dona(estado, total + " análisis en la plataforma", true);
        Map<String, Map<String, Long>> porEspecie = mAnalitica.saludPorEspecie(8);
        barrasSaludEspecie = Graficos.barrasApiladas(porEspecie, mAnalitica.estados(porEspecie),
                "Sanos vs. infectados por patógeno (top 8 especies)");
    }

    /** Filas [estado, total, porcentaje] para la tabla de prevalencia. */
    public List<Object[]> getPrevalencia() {
        List<Object[]> r = new ArrayList<>();
        for (Map.Entry<String, Long> e : estado.entrySet()) {
            r.add(new Object[]{e.getKey(), e.getValue(), total == 0 ? 0 : Math.round(1000.0 * e.getValue() / total) / 10.0});
        }
        return r;
    }

    public BarChartModel getBarrasRanking() { return barrasRanking; }
    public DonutChartModel getDonaSalud() { return donaSalud; }
    public BarChartModel getBarrasSaludEspecie() { return barrasSaludEspecie; }
    public long getTotal() { return total; }
    public boolean isSinDatos() { return total == 0; }
    public int getMinimoGrupo() { return Configuracion.exportacionMinimoGrupo(); }
}
