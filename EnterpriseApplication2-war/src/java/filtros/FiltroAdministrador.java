package filtros;

import CDIs.ASesion;
import java.io.IOException;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/**
 * Protege el panel de administración (H.U. 5 a 10): vistas en /vistas/admin/* y
 * descargas en /admin/*. Requiere sesión con el rol "administrador".
 *
 * @author crstvbl
 */
@WebFilter(filterName = "FiltroAdministrador",
        urlPatterns = {"/faces/vistas/admin/*", "/vistas/admin/*", "/admin/*"})
public class FiltroAdministrador extends HttpFilter {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpSession s = req.getSession(false);
        if (s == null || s.getAttribute(ASesion.ATRIBUTO_USUARIO) == null) {
            res.sendRedirect(req.getContextPath() + "/faces/auth/login.xhtml");
            return;
        }
        if (!Boolean.TRUE.equals(s.getAttribute(ASesion.ATRIBUTO_ADMIN))) {
            res.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        res.setHeader("Cache-Control", "no-store");
        chain.doFilter(req, res);
    }
}
