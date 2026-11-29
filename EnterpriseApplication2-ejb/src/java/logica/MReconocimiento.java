package logica;

import dao.AnalisisFacade;
import dao.BitacoraAnalisisFacade;
import dao.HongoFacade;
import dao.UsuarioFacade;
import dao.VersionModeloFacade;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import modelo.Analisis;
import modelo.AnalisisPK;
import modelo.BitacoraAnalisis;
import modelo.Enfermedad;
import modelo.Hongo;
import modelo.Usuario;
import modelo.VersionModelo;

/**
 * Flujo principal de reconocimiento de hongos (equivale a ReconocimientoController +
 * componente Livewire file.upload de Laravel), ahora con persistencia en "analisis".
 *
 * @author crstvbl
 */
@Stateless
@LocalBean
public class MReconocimiento {

    private static final Logger LOG = Logger.getLogger(MReconocimiento.class.getName());

    /** Tamaño máximo de imagen: 10 MB (igual que la validación de Laravel max:10240). */
    public static final long TAMANO_MAXIMO = 10L * 1024 * 1024;

    @EJB
    private MUppaApi api;
    @EJB
    private MEnfermedad mEnfermedad;
    @EJB
    private HongoFacade hongoFacade;
    @EJB
    private AnalisisFacade analisisFacade;
    @EJB
    private UsuarioFacade usuarioFacade;
    @EJB
    private VersionModeloFacade versionModeloFacade;
    @EJB
    private MSuscripcion mSuscripcion;
    @EJB
    private BitacoraAnalisisFacade bitacoraFacade;

    /**
     * Envía la imagen a la API y la enriquece con la BD. Con usuario en sesión, guarda SIEMPRE la foto
     * y una fila en bitacora_analisis (H.U.7 y H.U.9), incluso si no se detectó un hongo; si se identificó
     * una especie del catálogo, registra además el análisis en su historial (tabla analisis).
     */
    public ResultadoAnalisis analizar(byte[] imagen, String nombreArchivo, String contentType,
            Integer idUsuario, String ubicacion) throws UppaException {

        String extension = validarImagen(imagen, contentType);
        if (idUsuario != null) {
            mSuscripcion.verificarLimite(idUsuario); // H.U.13: análisis incluidos en el plan
        }
        ResultadoAnalisis r = api.catalogarHongo(imagen, nombreArchivo, contentType);

        Hongo hongo = r.getIdEspecie() != null ? hongoFacade.find(r.getIdEspecie()) : null;
        r.setHongo(hongo);

        Enfermedad enfermedad = Boolean.FALSE.equals(r.getSano()) ? mEnfermedad.porEtiquetaModelo(r.getEstado()) : null;
        r.setEnfermedad(enfermedad);
        r.setTratamientos(mEnfermedad.tratamientos(enfermedad));

        Usuario usuario = idUsuario == null ? null : usuarioFacade.find(idUsuario);
        String archivo = null;
        BitacoraAnalisis bitacora = null;
        if (usuario != null) {
            archivo = guardarImagen(imagen, extension);
            r.setImagen(archivo);
            bitacora = registrarBitacora(usuario, archivo, r, hongo);
            r.setIdBitacora(bitacora.getIdBitacora());
        }

        if (r.isDetectado() && hongo != null && usuario != null) {
            VersionModelo version = versionModeloFacade.findByNombre(InicializadorDatos.VERSION_ESPECIES);
            if (version != null) {

                Analisis a = new Analisis(new AnalisisPK(analisisFacade.siguienteId(),
                        hongo.getIdHongo(), version.getIdVersion()));
                a.setFecha(new Date());
                a.setImagenAnalizada(archivo);
                a.setUbicacion(recortar(ubicacion, 255));
                a.setPrecisionIdentificacion(decimal(r.getConfianzaPct()));
                a.setPrecisionDiagnostico(decimal(r.getConfianzaSalud()));
                a.setHongo(hongo);
                a.setVersionModelo(version);
                a.setIdUsuario(usuario);
                a.setIdEnfermedad(enfermedad);
                analisisFacade.create(a);

                if (enfermedad != null) {
                    mEnfermedad.vincularHongo(enfermedad, hongo);
                }
                r.setIdAnalisis(a.getAnalisisPK().getIdAnalisis());
                bitacora.setIdAnalisis(r.getIdAnalisis()); // entidad administrada: se actualiza al confirmar
            } else {
                LOG.warning("No se guardó el análisis: falta la versión del modelo en la BD.");
            }
        }
        return r;
    }

    /** Una fila de bitácora por inferencia, con la predicción tal como la devolvió la IA. */
    private BitacoraAnalisis registrarBitacora(Usuario usuario, String archivo, ResultadoAnalisis r, Hongo hongo) {
        BitacoraAnalisis b = new BitacoraAnalisis();
        b.setIdUsuario(usuario);
        b.setFecha(new Date());
        b.setImagen(archivo);
        b.setDetectado(r.isDetectado());
        b.setIdHongoPredicho(r.isDetectado() ? hongo : null);
        b.setConfianzaEspecie(r.isDetectado() ? decimal(r.getConfianzaPct()) : null);
        b.setEstadoSalud(recortar(r.getEstado(), 50));
        b.setConfianzaSalud(decimal(r.getConfianzaSalud()));
        b.setRespuestaApi(r.getRespuestaCruda());
        b.setReportadoUsuario(false);
        b.setRevisado(false);
        bitacoraFacade.create(b);
        bitacoraFacade.flush(); // obtiene id_bitacora (IDENTITY) para el botón de reporte
        return b;
    }

    public List<Analisis> recientes(int idUsuario, int max) {
        return analisisFacade.findByUsuario(idUsuario, max);
    }

    public List<Analisis> historial(int idUsuario) {
        return analisisFacade.findByUsuario(idUsuario, 0);
    }

    public Analisis buscar(int idAnalisis, int idUsuario) {
        return analisisFacade.findByIdYUsuario(idAnalisis, idUsuario);
    }

    /** ¿La imagen es de un análisis o de una fila de bitácora del usuario? */
    public boolean imagenPerteneceA(String imagen, int idUsuario) {
        return analisisFacade.existeImagenDeUsuario(imagen, idUsuario) || bitacoraFacade.existeImagen(imagen, idUsuario);
    }

    /** Para el administrador (auditoría H.U.9): ¿la imagen pertenece a algún análisis o fila de bitácora? */
    public boolean imagenRegistrada(String imagen) {
        return analisisFacade.existeImagen(imagen) || bitacoraFacade.existeImagen(imagen, null);
    }

    /** id de la bitácora asociada a un análisis del usuario (para el botón de reporte del detalle), o null. */
    public Integer bitacoraDeAnalisis(int idAnalisis, int idUsuario) {
        BitacoraAnalisis b = bitacoraFacade.findByIdAnalisis(idAnalisis);
        return b != null && b.getIdUsuario() != null && b.getIdUsuario().getIdUsuario() == idUsuario
                ? b.getIdBitacora() : null;
    }

    /** Valida tamaño y tipo (jpg, jpeg, png, webp) y devuelve la extensión a usar. */
    private static String validarImagen(byte[] imagen, String contentType) throws UppaException {
        if (imagen == null || imagen.length == 0) {
            throw new UppaException("Selecciona o captura una foto antes de analizar.");
        }
        if (imagen.length > TAMANO_MAXIMO) {
            throw new UppaException("La imagen no debe superar los 10 MB.");
        }
        String tipo = contentType == null ? "" : contentType.toLowerCase();
        switch (tipo) {
            case "image/jpeg":
            case "image/jpg":
            case "image/pjpeg":
                return "jpg";
            case "image/png":
                return "png";
            case "image/webp":
                return "webp";
            default:
                throw new UppaException("Formato no admitido. Usa una imagen JPG, PNG o WEBP.");
        }
    }

    private static String guardarImagen(byte[] imagen, String extension) throws UppaException {
        try {
            Path dir = Configuracion.directorioImagenes();
            Files.createDirectories(dir);
            String nombre = UUID.randomUUID() + "." + extension;
            Files.write(dir.resolve(nombre), imagen);
            return nombre;
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "No se pudo guardar la imagen", e);
            throw new UppaException("No se pudo guardar la imagen en el servidor.", e);
        }
    }

    private static BigDecimal decimal(Double v) {
        return v == null ? null : BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }

    private static String recortar(String s, int max) {
        if (s == null || s.isBlank()) {
            return null;
        }
        return s.length() > max ? s.substring(0, max) : s;
    }
}
