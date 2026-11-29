package CDIs;

import javax.faces.application.FacesMessage;
import javax.faces.context.FacesContext;

/** Atajos para FacesMessage. */
final class Mensajes {

    private Mensajes() {
    }

    static void info(String m) {
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_INFO, m, null));
    }

    static void error(String m) {
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, m, null));
    }
}
