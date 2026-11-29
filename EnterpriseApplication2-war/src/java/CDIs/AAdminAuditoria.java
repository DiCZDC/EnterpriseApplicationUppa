package CDIs;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import logica.Configuracion;
import logica.MAuditoria;
import logica.UppaException;
import modelo.BitacoraAnalisis;

/**
 * H.U.9: vista vistas/admin/auditoria.xhtml (auditoría y curaduría sobre bitacora_analisis).
 *
 * @author crstvbl
 */
@Named("aAdminAuditoria")
@ViewScoped
public class AAdminAuditoria implements Serializable {

    private static final long serialVersionUID = 1L;
    /** Filas mostradas en la tabla (el ZIP incluye hasta MAuditoria.MAX_MUESTRAS_ZIP). */
    public static final int MAX_FILAS = 500;

    @EJB
    private MAuditoria mAuditoria;

    @Inject
    private ASesion sesion;

    // Filtros
    private Integer umbral = Configuracion.umbralAuditoria();
    private LocalDate desde;
    private LocalDate hasta;
    private boolean soloReportadas;
    private boolean soloSinRevisar = true;

    private List<BitacoraAnalisis> muestras;
    private long dudosas;
    private long total;
    private long reportadas;
    private long revisadas;

    // Diálogo de revisión
    private BitacoraAnalisis seleccionada;
    private String especieCorrecta;
    private String estadoCorrecto;

    @PostConstruct
    public void init() {
        consultar();
    }

    public void consultar() {
        if (umbral == null || umbral < 0 || umbral > 100) {
            Mensajes.error("El umbral debe estar entre 0 y 100.");
            return;
        }
        if (desde != null && hasta != null && hasta.isBefore(desde)) {
            Mensajes.error("La fecha final no puede ser anterior a la inicial.");
            return;
        }
        BigDecimal u = BigDecimal.valueOf(umbral);
        Date d = fecha(desde, 0);
        Date h = fecha(hasta, 1);
        muestras = mAuditoria.dudosas(u, soloReportadas, soloSinRevisar, d, h, 0, MAX_FILAS);
        dudosas = mAuditoria.contarDudosas(u, soloReportadas, soloSinRevisar, d, h);
        long[] t = mAuditoria.totales(d, h);
        total = t[0];
        reportadas = t[1];
        revisadas = t[2];
    }

    public void seleccionar(int idBitacora) {
        seleccionada = mAuditoria.buscar(idBitacora);
        if (seleccionada == null) {
            return;
        }
        especieCorrecta = seleccionada.getIdHongoCorregido() != null ? seleccionada.getIdHongoCorregido().getNombreCientifico()
                : seleccionada.getIdHongoPredicho() != null ? seleccionada.getIdHongoPredicho().getNombreCientifico() : null;
        estadoCorrecto = seleccionada.getEstadoCorregido() != null ? seleccionada.getEstadoCorregido()
                : MAuditoria.ESTADOS_CURADURIA.contains(seleccionada.getEstadoSalud()) ? seleccionada.getEstadoSalud() : null;
    }

    public void guardarRevision() {
        if (seleccionada == null) {
            return;
        }
        try {
            mAuditoria.revisar(sesion.getIdUsuario(), seleccionada.getIdBitacora(), especieCorrecta, estadoCorrecto);
            Mensajes.info("Muestra #" + seleccionada.getIdBitacora() + " etiquetada.");
            org.primefaces.PrimeFaces.current().ajax().addCallbackParam("guardado", true);
            consultar();
        } catch (UppaException e) {
            Mensajes.error(e.getMessage());
        }
    }

    public List<String> completarEspecie(String texto) {
        return mAuditoria.buscarEspecies(texto);
    }

    private static Date fecha(LocalDate f, int diasExtra) {
        return f == null ? null : Date.from(f.plusDays(diasExtra).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    /** URL de descarga del ZIP con los filtros actuales. */
    public String urlZip(boolean soloRevisadas) {
        StringBuilder sb = new StringBuilder(FacesContext.getCurrentInstance().getExternalContext().getRequestContextPath())
                .append("/admin/exportar/muestras.zip?umbral=").append(umbral == null ? "" : umbral);
        if (desde != null) {
            sb.append("&desde=").append(desde);
        }
        if (hasta != null) {
            sb.append("&hasta=").append(hasta);
        }
        if (soloReportadas) {
            sb.append("&reportadas=true");
        }
        if (soloRevisadas) {
            sb.append("&revisadas=true");
        }
        return sb.toString();
    }

    /** URL de la foto de una fila de bitácora (ImagenServlet permite al administrador verlas todas). */
    public String urlImagen(BitacoraAnalisis b) {
        return b.getImagen() == null ? null
                : FacesContext.getCurrentInstance().getExternalContext().getRequestContextPath() + "/imagenes/" + b.getImagen();
    }

    public boolean esBaja(BigDecimal p) {
        return p != null && umbral != null && p.compareTo(BigDecimal.valueOf(umbral)) < 0;
    }

    public String etiquetaEstado(String e) {
        if (e == null) {
            return "Sin determinar";
        }
        switch (e) {
            case "sano": return "Sano";
            case "moho_verde": return "Moho verde";
            case MAuditoria.ESTADO_DESCARTADA: return "Descartada (no es hongo / imagen inválida)";
            default: return e;
        }
    }

    public double getPorcentajeDudosas() {
        return total == 0 ? 0 : Math.round(1000.0 * dudosas / total) / 10.0;
    }

    public List<String> getEstadosCuraduria() { return MAuditoria.ESTADOS_CURADURIA; }
    public long getMaxZip() { return Math.min(dudosas, MAuditoria.MAX_MUESTRAS_ZIP); }
    public int getMaxFilas() { return MAX_FILAS; }
    public List<BitacoraAnalisis> getMuestras() { return muestras; }
    public long getDudosas() { return dudosas; }
    public long getTotal() { return total; }
    public long getReportadas() { return reportadas; }
    public long getRevisadas() { return revisadas; }
    public Integer getUmbral() { return umbral; }
    public void setUmbral(Integer umbral) { this.umbral = umbral; }
    public LocalDate getDesde() { return desde; }
    public void setDesde(LocalDate desde) { this.desde = desde; }
    public LocalDate getHasta() { return hasta; }
    public void setHasta(LocalDate hasta) { this.hasta = hasta; }
    public boolean isSoloReportadas() { return soloReportadas; }
    public void setSoloReportadas(boolean soloReportadas) { this.soloReportadas = soloReportadas; }
    public boolean isSoloSinRevisar() { return soloSinRevisar; }
    public void setSoloSinRevisar(boolean soloSinRevisar) { this.soloSinRevisar = soloSinRevisar; }
    public BitacoraAnalisis getSeleccionada() { return seleccionada; }
    public String getEspecieCorrecta() { return especieCorrecta; }
    public void setEspecieCorrecta(String especieCorrecta) { this.especieCorrecta = especieCorrecta; }
    public String getEstadoCorrecto() { return estadoCorrecto; }
    public void setEstadoCorrecto(String estadoCorrecto) { this.estadoCorrecto = estadoCorrecto; }
}
