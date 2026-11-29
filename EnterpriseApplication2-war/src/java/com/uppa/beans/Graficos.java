package com.uppa.beans;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.primefaces.model.charts.ChartData;
import org.primefaces.model.charts.axes.cartesian.CartesianScales;
import org.primefaces.model.charts.axes.cartesian.category.CartesianCategoryAxes;
import org.primefaces.model.charts.axes.cartesian.linear.CartesianLinearAxes;
import org.primefaces.model.charts.axes.cartesian.linear.CartesianLinearTicks;
import org.primefaces.model.charts.bar.BarChartDataSet;
import org.primefaces.model.charts.bar.BarChartModel;
import org.primefaces.model.charts.bar.BarChartOptions;
import org.primefaces.model.charts.donut.DonutChartDataSet;
import org.primefaces.model.charts.donut.DonutChartModel;
import org.primefaces.model.charts.donut.DonutChartOptions;
import org.primefaces.model.charts.line.LineChartDataSet;
import org.primefaces.model.charts.line.LineChartModel;
import org.primefaces.model.charts.line.LineChartOptions;
import org.primefaces.model.charts.optionconfig.legend.Legend;
import org.primefaces.model.charts.optionconfig.title.Title;

/**
 * Constructores de gráficas (PrimeFaces 13 / Chart.js) con la paleta de Úppa,
 * compartidos por los tableros del administrador.
 *
 * @author crstvbl
 */
public final class Graficos {

    /** Paleta de Úppa (paleta.css): verde, rosa, naranja, azul, dorado, uva, gris. */
    public static final String[] COLORES = {"#80b67e", "#d45656", "#fba518", "#368ab8", "#f9cb43", "#3c3546", "#8a8395"};
    public static final String[] RELLENOS = {"rgba(128, 182, 126, 0.18)", "rgba(212, 86, 86, 0.18)",
        "rgba(251, 165, 24, 0.18)", "rgba(54, 138, 184, 0.18)", "rgba(249, 203, 67, 0.18)",
        "rgba(60, 53, 70, 0.18)", "rgba(138, 131, 149, 0.18)"};

    private Graficos() {
    }

    /** Dona; si colorearSanos, la etiqueta "Sanos"/"Sano" va en verde y el resto toma la paleta restante. */
    public static DonutChartModel dona(Map<String, ? extends Number> datos, String titulo, boolean colorearSanos) {
        DonutChartModel m = new DonutChartModel();
        ChartData data = new ChartData();
        DonutChartDataSet ds = new DonutChartDataSet();
        ds.setData(new ArrayList<>(datos.values()));
        List<String> colores = new ArrayList<>();
        int i = 0;
        for (String k : datos.keySet()) {
            if (colorearSanos) {
                colores.add(k.startsWith("Sano") ? COLORES[0] : COLORES[1 + (i++ % (COLORES.length - 1))]);
            } else {
                colores.add(COLORES[i++ % COLORES.length]);
            }
        }
        ds.setBackgroundColor(colores);
        data.addChartDataSet(ds);
        data.setLabels(new ArrayList<>(datos.keySet()));
        m.setData(data);
        DonutChartOptions o = new DonutChartOptions();
        o.setTitle(titulo(titulo));
        o.setLegend(leyenda(true));
        m.setOptions(o);
        return m;
    }

    /** Barras de una serie. horizontal = ranking (indexAxis "y"). */
    public static BarChartModel barras(Map<String, ? extends Number> datos, String serie, String titulo,
            boolean horizontal, boolean multicolor) {
        BarChartModel m = new BarChartModel();
        ChartData data = new ChartData();
        BarChartDataSet ds = new BarChartDataSet();
        ds.setLabel(serie);
        ds.setData(new ArrayList<>(datos.values()));
        if (multicolor) {
            List<String> c = new ArrayList<>();
            for (int i = 0; i < datos.size(); i++) {
                c.add(COLORES[i % COLORES.length]);
            }
            ds.setBackgroundColor(c);
        } else {
            ds.setBackgroundColor(COLORES[0]);
        }
        data.addChartDataSet(ds);
        data.setLabels(new ArrayList<>(datos.keySet()));
        m.setData(data);
        BarChartOptions o = new BarChartOptions();
        if (horizontal) {
            o.setIndexAxis("y");
        }
        o.setScales(escalas(false, horizontal));
        o.setTitle(titulo(titulo));
        o.setLegend(leyenda(false));
        m.setOptions(o);
        return m;
    }

    /** Barras apiladas: categoría → (serie → valor). colorSerie decide el color de cada serie. */
    public static BarChartModel barrasApiladas(Map<String, Map<String, Long>> datos, List<String> series, String titulo) {
        BarChartModel m = new BarChartModel();
        ChartData data = new ChartData();
        int i = 0;
        for (String s : series) {
            BarChartDataSet ds = new BarChartDataSet();
            ds.setLabel(s);
            List<Number> v = new ArrayList<>();
            for (Map<String, Long> fila : datos.values()) {
                v.add(fila.getOrDefault(s, 0L));
            }
            ds.setData(v);
            ds.setBackgroundColor(s.startsWith("Sano") ? COLORES[0] : COLORES[1 + (i++ % (COLORES.length - 1))]);
            ds.setStack("salud");
            data.addChartDataSet(ds);
        }
        data.setLabels(new ArrayList<>(datos.keySet()));
        m.setData(data);
        BarChartOptions o = new BarChartOptions();
        o.setScales(escalas(true, false));
        o.setTitle(titulo(titulo));
        o.setLegend(leyenda(true));
        m.setOptions(o);
        return m;
    }

    /** Líneas: serie → valores alineados con etiquetas. */
    public static LineChartModel lineas(List<String> etiquetas, Map<String, ? extends List<? extends Number>> series,
            String titulo, int colorInicial) {
        LineChartModel m = new LineChartModel();
        ChartData data = new ChartData();
        int i = colorInicial;
        for (Map.Entry<String, ? extends List<? extends Number>> e : series.entrySet()) {
            int c = i++ % COLORES.length;
            LineChartDataSet ds = new LineChartDataSet();
            ds.setLabel(e.getKey());
            ds.setData(new ArrayList<Object>(e.getValue()));
            ds.setBorderColor(COLORES[c]);
            ds.setBackgroundColor(RELLENOS[c]);
            ds.setFill(true);
            ds.setTension(0.38);
            data.addChartDataSet(ds);
        }
        data.setLabels(new ArrayList<>(etiquetas));
        m.setData(data);
        LineChartOptions o = new LineChartOptions();
        o.setTitle(titulo(titulo));
        o.setLegend(leyenda(true));
        m.setOptions(o);
        return m;
    }

    private static CartesianScales escalas(boolean apilado, boolean horizontal) {
        CartesianScales sc = new CartesianScales();
        CartesianLinearAxes valores = new CartesianLinearAxes();
        valores.setBeginAtZero(true);
        valores.setStacked(apilado);
        CartesianLinearTicks t = new CartesianLinearTicks();
        t.setPrecision(0);
        valores.setTicks(t);
        CartesianCategoryAxes categorias = new CartesianCategoryAxes();
        categorias.setStacked(apilado);
        if (horizontal) {
            sc.addXAxesData(valores);
            sc.addYAxesData(categorias);
        } else {
            sc.addXAxesData(categorias);
            sc.addYAxesData(valores);
        }
        return sc;
    }

    private static Title titulo(String texto) {
        Title t = new Title();
        t.setDisplay(texto != null);
        t.setText(texto);
        return t;
    }

    private static Legend leyenda(boolean visible) {
        Legend l = new Legend();
        l.setDisplay(visible);
        l.setPosition("bottom");
        return l;
    }
}
