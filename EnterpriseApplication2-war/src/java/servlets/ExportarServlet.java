package servlets;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Date;
import javax.ejb.EJB;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import logica.Configuracion;
import logica.MAnalitica;
import logica.MAuditoria;

/**
 * Descargas del administrador (protegidas por FiltroAdministrador):
 *   /admin/exportar/analitica.csv                              → H.U.8 resumen anónimo
 *   /admin/exportar/muestras.zip?umbral=50&desde=AAAA-MM-DD&hasta=AAAA-MM-DD&reportadas=true&revisadas=true
 *                                                              → H.U.9 muestras dudosas de la bitácora
 *
 * @author crstvbl
 */
@WebServlet(name = "ExportarServlet", urlPatterns = {"/admin/exportar/*"})
public class ExportarServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @EJB
    private MAnalitica mAnalitica;
    @EJB
    private MAuditoria mAuditoria;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        String ruta = req.getPathInfo() == null ? "" : req.getPathInfo();
        String hoy = LocalDate.now().toString();
        switch (ruta) {
            case "/analitica.csv": {
                byte[] csv = mAnalitica.resumenAnonimoCsv().getBytes(StandardCharsets.UTF_8);
                res.setContentType("text/csv; charset=UTF-8");
                res.setHeader("Content-Disposition", "attachment; filename=\"uppa-resumen-anonimo-" + hoy + ".csv\"");
                res.getOutputStream().write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}); // BOM para Excel
                res.getOutputStream().write(csv);
                break;
            }
            case "/muestras.zip": {
                BigDecimal umbral;
                Date desde;
                Date hasta;
                try {
                    String u = req.getParameter("umbral");
                    umbral = u == null || u.isBlank() ? BigDecimal.valueOf(Configuracion.umbralAuditoria()) : new BigDecimal(u);
                    desde = fecha(req.getParameter("desde"), 0);
                    hasta = fecha(req.getParameter("hasta"), 1); // exclusivo: día siguiente
                } catch (NumberFormatException | DateTimeParseException e) {
                    res.sendError(HttpServletResponse.SC_BAD_REQUEST, "Parámetros no válidos");
                    return;
                }
                if (umbral.signum() < 0 || umbral.compareTo(BigDecimal.valueOf(100)) > 0) {
                    res.sendError(HttpServletResponse.SC_BAD_REQUEST, "El umbral debe estar entre 0 y 100");
                    return;
                }
                res.setContentType("application/zip");
                res.setHeader("Content-Disposition", "attachment; filename=\"uppa-muestras-" + umbral.toPlainString()
                        + "pct-" + hoy + ".zip\"");
                mAuditoria.escribirZip(res.getOutputStream(), umbral, "true".equals(req.getParameter("reportadas")),
                        "true".equals(req.getParameter("revisadas")), desde, hasta);
                break;
            }
            default:
                res.sendError(HttpServletResponse.SC_NOT_FOUND);
        }
    }

    private static Date fecha(String s, int diasExtra) {
        if (s == null || s.isBlank()) {
            return null;
        }
        return Date.from(LocalDate.parse(s.trim()).plusDays(diasExtra).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
