package CDIs;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import logica.FilaUsuario;
import logica.MAdminUsuarios;
import logica.Planes;
import logica.UppaException;
import org.primefaces.model.FilterMeta;
import org.primefaces.model.LazyDataModel;
import org.primefaces.model.SortMeta;
import org.primefaces.model.SortOrder;

/**
 * H.U.5: vista vistas/admin/usuarios.xhtml.
 *
 * @author crstvbl
 */
@Named("aAdminUsuarios")
@ViewScoped
public class AAdminUsuarios implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private MAdminUsuarios mAdminUsuarios;

    @Inject
    private ASesion sesion;

    // Filtros
    private String texto;
    private String estado;
    private String plan;

    private LazyDataModel<FilaUsuario> modelo;
    private List<String> planes;

    // Diálogo de gestión
    private FilaUsuario seleccionado;
    private String nuevoEstado;
    private String contrasenaTemporal;

    @PostConstruct
    public void init() {
        planes = mAdminUsuarios.nombresPlanes();
        modelo = new Modelo();
    }

    /** Modelo perezoso: cada página se consulta en la BD con los filtros actuales. */
    private class Modelo extends LazyDataModel<FilaUsuario> {
        private static final long serialVersionUID = 1L;

        @Override
        public int count(Map<String, FilterMeta> filterBy) {
            return mAdminUsuarios.contar(texto, estado, plan);
        }

        @Override
        public List<FilaUsuario> load(int first, int pageSize, Map<String, SortMeta> sortBy, Map<String, FilterMeta> filterBy) {
            String campo = null;
            boolean asc = true;
            if (sortBy != null && !sortBy.isEmpty()) {
                SortMeta s = sortBy.values().iterator().next();
                campo = s.getField();
                asc = s.getOrder() != SortOrder.DESCENDING;
            }
            return mAdminUsuarios.buscar(texto, estado, plan, first, pageSize, campo, asc);
        }

        @Override
        public String getRowKey(FilaUsuario f) {
            return String.valueOf(f.getIdUsuario());
        }
    }

    /** Al cambiar un filtro se vuelve a la primera página de la tabla. */
    public void filtrar() {
        javax.faces.component.UIComponent c = javax.faces.context.FacesContext.getCurrentInstance()
                .getViewRoot().findComponent(":formUsuarios:tabla");
        if (c instanceof org.primefaces.component.datatable.DataTable) {
            ((org.primefaces.component.datatable.DataTable) c).setFirst(0);
        }
    }

    public void limpiarFiltros() {
        texto = estado = plan = null;
        filtrar();
    }

    public void seleccionar(int idUsuario) {
        seleccionado = mAdminUsuarios.fila(idUsuario);
        nuevoEstado = seleccionado == null ? null : seleccionado.getEstado();
        contrasenaTemporal = null;
    }

    public void guardarEstado() {
        if (seleccionado == null) {
            return;
        }
        try {
            mAdminUsuarios.cambiarEstado(sesion.getIdUsuario(), seleccionado.getIdUsuario(), nuevoEstado);
            Mensajes.info("Estatus de " + seleccionado.getNombre() + " actualizado a \"" + nuevoEstado + "\".");
            seleccionado = mAdminUsuarios.fila(seleccionado.getIdUsuario());
        } catch (UppaException e) {
            Mensajes.error(e.getMessage());
        }
    }

    public void restablecer() {
        if (seleccionado == null) {
            return;
        }
        try {
            contrasenaTemporal = mAdminUsuarios.restablecerContrasena(sesion.getIdUsuario(), seleccionado.getIdUsuario());
            Mensajes.info("Credenciales restablecidas. Comparte la contraseña temporal por un canal seguro.");
        } catch (UppaException e) {
            Mensajes.error(e.getMessage());
        }
    }

    public boolean esPropio(FilaUsuario f) {
        return f != null && sesion.getIdUsuario() != null && f.getIdUsuario() == sesion.getIdUsuario();
    }

    public String claseEstado(String e) {
        if (Planes.CUENTA_ACTIVA.equals(e)) {
            return "tag-sano";
        }
        return Planes.CUENTA_SUSPENDIDA.equals(e) ? "tag-amarillo" : "tag-rojo";
    }

    public List<String> getEstados() { return Planes.ESTADOS_CUENTA; }
    public List<String> getPlanes() { return planes; }
    public LazyDataModel<FilaUsuario> getModelo() { return modelo; }
    public String getTexto() { return texto; }
    public void setTexto(String texto) { this.texto = texto; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getPlan() { return plan; }
    public void setPlan(String plan) { this.plan = plan; }
    public FilaUsuario getSeleccionado() { return seleccionado; }
    public String getNuevoEstado() { return nuevoEstado; }
    public void setNuevoEstado(String nuevoEstado) { this.nuevoEstado = nuevoEstado; }
    public String getContrasenaTemporal() { return contrasenaTemporal; }
}
