package logica;

import dao.AnalisisFacade;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;

/**
 * H.U.8: analítica global (todas las cuentas) de especies e infecciones detectadas por la IA.
 *
 * @author crstvbl
 */
@Stateless
@LocalBean
public class MAnalitica {

    public static final String SANO = "Sano";

    @EJB
    private MGraficas mGraficas;
    @EJB
    private AnalisisFacade analisisFacade;

    /** Ranking de especies más escaneadas en la plataforma. */
    public Map<String, Long> rankingEspecies(int max) {
        return mGraficas.especiesIdentificadas(null, max);
    }

    /** "Sanos" + cada enfermedad → número de análisis en toda la plataforma. */
    public Map<String, Long> estadoGlobal() {
        return mGraficas.estadoGeneral(null);
    }

    /**
     * Especie (abreviada) → (estado → total), para las maxEspecies especies con más análisis.
     * El estado es "Sano" o el nombre común de la enfermedad.
     */
    public Map<String, Map<String, Long>> saludPorEspecie(int maxEspecies) {
        Map<String, Map<String, Long>> todas = new LinkedHashMap<>();
        Map<String, Long> totales = new LinkedHashMap<>();
        for (Object[] f : analisisFacade.saludPorEspecie()) {
            String especie = MGraficas.abreviar((String) f[0]);
            String estado = f[1] == null ? SANO : (String) f[1];
            long n = ((Number) f[2]).longValue();
            todas.computeIfAbsent(especie, k -> new LinkedHashMap<>()).merge(estado, n, Long::sum);
            totales.merge(especie, n, Long::sum);
        }
        List<String> orden = new ArrayList<>(totales.keySet());
        orden.sort((a, b) -> Long.compare(totales.get(b), totales.get(a)));
        Map<String, Map<String, Long>> r = new LinkedHashMap<>();
        for (String e : orden.subList(0, Math.min(maxEspecies, orden.size()))) {
            r.put(e, todas.get(e));
        }
        return r;
    }

    /** Estados presentes en saludPorEspecie ("Sano" primero). */
    public List<String> estados(Map<String, Map<String, Long>> saludPorEspecie) {
        TreeSet<String> enf = new TreeSet<>();
        boolean haySanos = false;
        for (Map<String, Long> m : saludPorEspecie.values()) {
            for (String k : m.keySet()) {
                if (SANO.equals(k)) {
                    haySanos = true;
                } else {
                    enf.add(k);
                }
            }
        }
        List<String> r = new ArrayList<>();
        if (haySanos) {
            r.add(SANO);
        }
        r.addAll(enf);
        return r;
    }

    /**
     * Resumen estadístico anónimo en CSV (UTF-8), para colaboración científica (p. ej. ITVO).
     * No incluye usuario, imagen ni ubicación, y omite los grupos con menos de k análisis.
     */
    public String resumenAnonimoCsv() {
        int k = Math.max(1, Configuracion.exportacionMinimoGrupo());
        StringBuilder sb = new StringBuilder();
        sb.append("# Úppa - resumen anónimo de análisis fitosanitarios\n");
        sb.append("# Grupos con menos de ").append(k).append(" análisis omitidos para proteger la privacidad\n");
        sb.append("mes,especie,familia,estado_salud,total_analisis,confianza_media_especie_pct\n");
        for (Object[] f : analisisFacade.resumenAnonimo(k)) {
            sb.append(csv(f[0])).append(',').append(csv(f[1])).append(',').append(csv(f[2])).append(',')
                    .append(csv(f[3])).append(',').append(csv(f[4])).append(',').append(csv(f[5])).append('\n');
        }
        return sb.toString();
    }

    /** Escapa un valor CSV (RFC 4180) y neutraliza fórmulas de hoja de cálculo. */
    static String csv(Object v) {
        if (v == null) {
            return "";
        }
        String s = v.toString();
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0 && !(v instanceof Number)) {
            s = "'" + s;
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
