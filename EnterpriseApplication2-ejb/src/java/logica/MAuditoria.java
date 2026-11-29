package logica;

import dao.BitacoraAnalisisFacade;
import dao.HongoFacade;
import dao.UsuarioFacade;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import modelo.BitacoraAnalisis;
import modelo.Hongo;
import modelo.Usuario;

/**
 * H.U.9: auditoría de la confiabilidad del modelo y curaduría del dataset sobre bitacora_analisis.
 *  - El usuario reporta un diagnóstico incorrecto (reportar).
 *  - El administrador filtra inferencias dudosas o reportadas, las etiqueta o corrige (revisar)
 *    y descarga las muestras con sus etiquetas (escribirZip).
 *
 * @author crstvbl
 */
@Stateless
@LocalBean
public class MAuditoria {

    private static final Logger LOG = Logger.getLogger(MAuditoria.class.getName());

    /** Máximo de muestras por ZIP (evita descargas de varios GB). */
    public static final int MAX_MUESTRAS_ZIP = 2000;
    public static final int MAX_COMENTARIO = 1000;

    /** Estados de salud que puede asignar el curador (etiquetas del modelo de salud) y "descartada". */
    public static final String ESTADO_DESCARTADA = "descartada";
    public static final List<String> ESTADOS_CURADURIA =
            Collections.unmodifiableList(Arrays.asList("sano", "moho_verde", ESTADO_DESCARTADA));

    @EJB
    private BitacoraAnalisisFacade bitacoraFacade;
    @EJB
    private HongoFacade hongoFacade;
    @EJB
    private UsuarioFacade usuarioFacade;

    // ───────────── Usuario: reportar diagnóstico incorrecto ─────────────

    /**
     * Marca la inferencia como reportada por su propietario.
     * @param especieSugerida texto libre opcional (nombre de la especie que el usuario cree correcta)
     */
    public void reportar(int idUsuario, int idBitacora, String comentario, String especieSugerida) throws UppaException {
        BitacoraAnalisis b = bitacoraFacade.findByIdYUsuario(idBitacora, idUsuario);
        if (b == null) {
            throw new UppaException("No encontramos este análisis en tu cuenta.");
        }
        StringBuilder texto = new StringBuilder();
        if (especieSugerida != null && !especieSugerida.isBlank()) {
            texto.append("Especie sugerida: ").append(especieSugerida.trim()).append(". ");
        }
        if (comentario != null && !comentario.isBlank()) {
            texto.append(comentario.trim());
        }
        String t = texto.toString().trim();
        if (t.length() > MAX_COMENTARIO) {
            t = t.substring(0, MAX_COMENTARIO);
        }
        b.setReportadoUsuario(true);
        b.setComentarioUsuario(t.isEmpty() ? null : t);
        bitacoraFacade.edit(b);
        LOG.info(() -> "Úppa: usuario " + idUsuario + " reportó el diagnóstico de la bitácora " + idBitacora);
    }

    public boolean yaReportado(int idUsuario, int idBitacora) {
        BitacoraAnalisis b = bitacoraFacade.findByIdYUsuario(idBitacora, idUsuario);
        return b != null && b.getReportadoUsuario();
    }

    // ───────────── Administrador: consulta y curaduría ─────────────

    public List<BitacoraAnalisis> dudosas(BigDecimal umbral, boolean soloReportadas, boolean soloSinRevisar,
            Date desde, Date hasta, int primero, int max) {
        return bitacoraFacade.dudosas(umbral, soloReportadas, soloSinRevisar, desde, hasta, primero, max);
    }

    public long contarDudosas(BigDecimal umbral, boolean soloReportadas, boolean soloSinRevisar, Date desde, Date hasta) {
        return bitacoraFacade.contarDudosas(umbral, soloReportadas, soloSinRevisar, desde, hasta);
    }

    /** [total de inferencias, reportadas por usuarios, revisadas] en el rango (fechas opcionales). */
    public long[] totales(Date desde, Date hasta) {
        return bitacoraFacade.totales(desde, hasta);
    }

    public BitacoraAnalisis buscar(int idBitacora) {
        return bitacoraFacade.find(idBitacora);
    }

    /**
     * Guarda la etiqueta del curador.
     * @param especieCorrecta nombre científico de una especie del catálogo (vacío = se mantiene la predicción)
     * @param estadoCorrecto  uno de ESTADOS_CURADURIA ("descartada" = no es un hongo o la imagen no sirve)
     */
    public void revisar(int idRevisor, int idBitacora, String especieCorrecta, String estadoCorrecto) throws UppaException {
        BitacoraAnalisis b = bitacoraFacade.find(idBitacora);
        if (b == null) {
            throw new UppaException("La muestra ya no existe.");
        }
        if (estadoCorrecto == null || !ESTADOS_CURADURIA.contains(estadoCorrecto)) {
            throw new UppaException("Selecciona el estado correcto de la muestra.");
        }
        Hongo hongo = null;
        if (!ESTADO_DESCARTADA.equals(estadoCorrecto)) {
            if (especieCorrecta != null && !especieCorrecta.isBlank()) {
                hongo = hongoFacade.findByNombreCientifico(especieCorrecta.trim());
                if (hongo == null) {
                    throw new UppaException("La especie \"" + especieCorrecta.trim() + "\" no está en el catálogo. Elígela de la lista.");
                }
            } else {
                hongo = b.getIdHongoPredicho();
                if (hongo == null) {
                    throw new UppaException("La IA no detectó una especie: indica la especie correcta o marca la muestra como descartada.");
                }
            }
        }
        Usuario revisor = usuarioFacade.find(idRevisor);
        b.setIdHongoCorregido(hongo);
        b.setEstadoCorregido(estadoCorrecto);
        b.setRevisado(true);
        b.setIdRevisor(revisor);
        b.setFechaRevision(new Date());
        bitacoraFacade.edit(b);
        String etiqueta = (hongo == null ? "-" : hongo.getNombreCientifico()) + " / " + estadoCorrecto;
        LOG.info(() -> "Úppa admin " + idRevisor + ": bitácora " + idBitacora + " revisada → " + etiqueta);
    }

    /** Autocompletado de especies (nombres científicos). */
    public List<String> buscarEspecies(String texto) {
        return hongoFacade.buscar(texto, 15).stream().map(Hongo::getNombreCientifico).collect(Collectors.toList());
    }

    /**
     * Escribe un ZIP con las imágenes en imagenes/ y un labels.csv con la predicción del modelo y la etiqueta
     * del curador (sin datos del usuario), listo para integrarlo al dataset de entrenamiento.
     * @return número de imágenes incluidas
     */
    public int escribirZip(OutputStream salida, BigDecimal umbral, boolean soloReportadas, boolean soloRevisadas,
            Date desde, Date hasta) throws IOException {
        List<BitacoraAnalisis> muestras = bitacoraFacade.dudosas(umbral, soloReportadas, false, desde, hasta, 0, MAX_MUESTRAS_ZIP);
        if (soloRevisadas) {
            muestras = muestras.stream().filter(BitacoraAnalisis::getRevisado).collect(Collectors.toList());
        }
        Path dir = Configuracion.directorioImagenes().normalize();
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss");
        StringBuilder csv = new StringBuilder(
                "archivo,id_bitacora,id_analisis,detectado,id_clase_predicha,especie_predicha,confianza_especie_pct,"
                + "estado_predicho,confianza_salud_pct,reportado_usuario,comentario_usuario,revisado,"
                + "id_clase_correcta,especie_correcta,estado_correcto,fecha\n");
        int n = 0;
        try (ZipOutputStream zip = new ZipOutputStream(salida, StandardCharsets.UTF_8)) {
            for (BitacoraAnalisis b : muestras) {
                String nombre = b.getImagen();
                Path img = nombre == null ? null : dir.resolve(nombre).normalize();
                boolean existe = img != null && img.startsWith(dir) && Files.isRegularFile(img);
                if (existe) {
                    zip.putNextEntry(new ZipEntry("imagenes/" + nombre));
                    Files.copy(img, zip);
                    zip.closeEntry();
                    n++;
                }
                Hongo p = b.getIdHongoPredicho();
                Hongo c = b.getIdHongoCorregido();
                csv.append(existe ? "imagenes/" + nombre : "(no encontrado) " + (nombre == null ? "" : nombre)).append(',')
                        .append(b.getIdBitacora()).append(',')
                        .append(b.getIdAnalisis() == null ? "" : b.getIdAnalisis()).append(',')
                        .append(b.getDetectado()).append(',')
                        .append(p == null ? "" : p.getIdHongo()).append(',')
                        .append(MAnalitica.csv(p == null ? null : p.getNombreCientifico())).append(',')
                        .append(MAnalitica.csv(b.getConfianzaEspecie())).append(',')
                        .append(MAnalitica.csv(b.getEstadoSalud())).append(',')
                        .append(MAnalitica.csv(b.getConfianzaSalud())).append(',')
                        .append(b.getReportadoUsuario()).append(',')
                        .append(MAnalitica.csv(b.getComentarioUsuario())).append(',')
                        .append(b.getRevisado()).append(',')
                        .append(c == null ? "" : c.getIdHongo()).append(',')
                        .append(MAnalitica.csv(c == null ? null : c.getNombreCientifico())).append(',')
                        .append(MAnalitica.csv(b.getEstadoCorregido())).append(',')
                        .append(iso.format(b.getFecha())).append('\n');
            }
            zip.putNextEntry(new ZipEntry("labels.csv"));
            zip.write(csv.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("LEEME.txt"));
            zip.write(("Muestras exportadas por Úppa (umbral de confiabilidad " + umbral + " %"
                    + (soloReportadas ? ", solo reportadas por usuarios" : "")
                    + (soloRevisadas ? ", solo revisadas" : "") + ").\n"
                    + "- especie_correcta / estado_correcto: etiqueta asignada por el curador en la plataforma.\n"
                    + "- estado_correcto = descartada: no es un hongo o la imagen no sirve; exclúyela del entrenamiento.\n"
                    + "- id_clase_* = id de clase del modelo YOLO (tabla hongo).\n"
                    + "Para reentrenar el detector hacen falta cajas delimitadoras: importa las imágenes en Label Studio\n"
                    + "o Roboflow y exporta en formato YOLO (ver docs/INSTRUCCIONES_DESARROLLO_PENDIENTES.md §3).\n")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return n;
    }
}
