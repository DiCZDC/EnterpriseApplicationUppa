package logica;

import dao.BitacoraAnalisisFacade;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;

/**
 * H.U.7: volumen y frecuencia de escaneos por periodo configurable.
 *
 * Cuenta TODAS las fotos procesadas por la IA (tabla bitacora_analisis), incluidas aquellas
 * en las que no se detectó un hongo. Los análisis anteriores a la bitácora se migraron con
 * db/03_bitacora_historico.sql.
 *
 * @author crstvbl
 */
@Stateless
@LocalBean
public class MActividad {

    public static final String DIA = "day";
    public static final String SEMANA = "week";
    public static final String MES = "month";
    public static final String ANIO = "year";

    private static final Locale ES = new Locale("es", "MX");

    @EJB
    private BitacoraAnalisisFacade bitacoraFacade;

    /** Resultado del tablero de actividad. */
    public static class Reporte implements java.io.Serializable {
        private static final long serialVersionUID = 1L;
        public final Map<String, Long> porPeriodo = new LinkedHashMap<>();
        /** Fotos sin hongo detectado por periodo (alineado con porPeriodo). */
        public final Map<String, Long> sinHongoPorPeriodo = new LinkedHashMap<>();
        public long sinHongo;
        public final long[] porHora = new long[24];
        public long total;
        public long usuariosActivos;
        public long dias;
        /** Escaneos por usuario activo por día. */
        public double promedioDiarioPorUsuario;
        public double promedioDiario;
        /** Las 3 horas con más escaneos (de mayor a menor), solo las que tienen actividad. */
        public final List<Integer> horasPico = new ArrayList<>();

        public Map<String, Long> getPorPeriodo() { return porPeriodo; }
        public Map<String, Long> getSinHongoPorPeriodo() { return sinHongoPorPeriodo; }
        public long getSinHongo() { return sinHongo; }
        public long[] getPorHora() { return porHora; }
        public long getTotal() { return total; }
        public long getUsuariosActivos() { return usuariosActivos; }
        public long getDias() { return dias; }
        public double getPromedioDiarioPorUsuario() { return promedioDiarioPorUsuario; }
        public double getPromedioDiario() { return promedioDiario; }
        public List<Integer> getHorasPico() { return horasPico; }
    }

    /**
     * @param desde   primer día (inclusive)
     * @param hasta   último día (inclusive)
     * @param unidad  day | week | month | year
     */
    public Reporte reporte(LocalDate desde, LocalDate hasta, String unidad) throws UppaException {
        if (desde == null || hasta == null) {
            throw new UppaException("Selecciona la fecha inicial y la final.");
        }
        if (hasta.isBefore(desde)) {
            throw new UppaException("La fecha final no puede ser anterior a la inicial.");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) > 3660) {
            throw new UppaException("El rango máximo es de 10 años.");
        }
        ZoneId zona = ZoneId.systemDefault();
        Date d = Date.from(desde.atStartOfDay(zona).toInstant());
        Date h = Date.from(hasta.plusDays(1).atStartOfDay(zona).toInstant()); // exclusivo

        Reporte r = new Reporte();

        // Rellena todos los periodos del rango con 0 para que la gráfica no tenga huecos
        Map<LocalDate, Long> conteo = new HashMap<>();
        Map<LocalDate, Long> sinHongo = new HashMap<>();
        for (Object[] f : bitacoraFacade.escaneosPorPeriodo(unidad, d, h)) {
            LocalDate inicio = new Date(((Date) f[0]).getTime()).toInstant().atZone(zona).toLocalDate();
            conteo.put(inicio, ((Number) f[1]).longValue());
            sinHongo.put(inicio, ((Number) f[2]).longValue());
        }
        for (LocalDate p = truncar(desde, unidad); !p.isAfter(hasta); p = siguiente(p, unidad)) {
            String e = etiqueta(p, unidad);
            r.porPeriodo.put(e, conteo.getOrDefault(p, 0L) - sinHongo.getOrDefault(p, 0L));
            r.sinHongoPorPeriodo.put(e, sinHongo.getOrDefault(p, 0L));
        }

        for (Object[] f : bitacoraFacade.escaneosPorHora(d, h)) {
            int hora = ((Number) f[0]).intValue();
            if (hora >= 0 && hora < 24) {
                r.porHora[hora] = ((Number) f[1]).longValue();
            }
        }
        List<Integer> horas = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            if (r.porHora[i] > 0) {
                horas.add(i);
            }
        }
        horas.sort((a, b) -> Long.compare(r.porHora[b], r.porHora[a]));
        r.horasPico.addAll(horas.subList(0, Math.min(3, horas.size())));

        long[] t = bitacoraFacade.totalesEntre(d, h);
        r.total = t[0];
        r.sinHongo = t[1];
        r.usuariosActivos = t[2];
        r.dias = ChronoUnit.DAYS.between(desde, hasta) + 1;
        r.promedioDiario = redondear((double) r.total / r.dias);
        r.promedioDiarioPorUsuario = r.usuariosActivos == 0 ? 0
                : redondear((double) r.total / r.dias / r.usuariosActivos);
        return r;
    }

    private static LocalDate truncar(LocalDate f, String unidad) {
        switch (unidad) {
            case SEMANA: return f.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)); // igual que date_trunc('week')
            case MES: return f.withDayOfMonth(1);
            case ANIO: return f.withDayOfYear(1);
            default: return f;
        }
    }

    private static LocalDate siguiente(LocalDate f, String unidad) {
        switch (unidad) {
            case SEMANA: return f.plusWeeks(1);
            case MES: return f.plusMonths(1);
            case ANIO: return f.plusYears(1);
            default: return f.plusDays(1);
        }
    }

    private static String etiqueta(LocalDate f, String unidad) {
        switch (unidad) {
            case SEMANA: return "Sem. " + f.format(DateTimeFormatter.ofPattern("dd/MM/yy", ES));
            case MES: return f.format(DateTimeFormatter.ofPattern("MMM yyyy", ES));
            case ANIO: return String.valueOf(f.getYear());
            default: return f.format(DateTimeFormatter.ofPattern("dd/MM/yy", ES));
        }
    }

    private static double redondear(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
