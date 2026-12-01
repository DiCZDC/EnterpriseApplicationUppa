package CDIs;

import java.io.IOException;
import java.io.Serializable;
import java.math.BigDecimal;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.json.JsonObject;
import logica.MPagos;
import logica.UppaException;

/**
 * H.U.13, DEMOSTRACIÓN: vistas/facturacion/checkout-simulado.xhtml, el init_point de la pasarela simulada.
 * Hace las veces del checkout de Mercado Pago: pide una tarjeta (no se valida contra nadie ni se guarda)
 * y al pagar redirige al back_url (resultado.xhtml?preapproval_id=...), igual que la pasarela real.
 *
 * Tarjeta de demostración: cualquier número de 16 dígitos se aprueba, salvo los que terminan en 0000 (rechazo).
 *
 * @author crstvbl
 */
@Named("aCheckout")
@ViewScoped
public class ACheckoutSimulado implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private MPagos mPagos;

    @Inject
    private ASesion sesion;

    private String idPreapproval;
    private String concepto;
    private BigDecimal monto;
    private String moneda;
    private String correo;

    private String numero = "4509 9535 6623 3704";
    private String titular;
    private String vencimiento = "11/30";
    private String cvv = "123";

    @PostConstruct
    public void init() {
        String id = FacesContext.getCurrentInstance().getExternalContext()
                .getRequestParameterMap().get("preapproval_id");
        if (sesion.getIdUsuario() == null || id == null || id.length() > 100) {
            return;
        }
        JsonObject orden = mPagos.ordenSimulada(sesion.getIdUsuario(), id);
        if (orden == null) {
            return;
        }
        idPreapproval = id;
        concepto = orden.getString("reason", "Suscripción Úppa");
        correo = orden.getString("payer_email", "");
        JsonObject rec = orden.getJsonObject("auto_recurring");
        monto = rec.getJsonNumber("transaction_amount").bigDecimalValue();
        moneda = rec.getString("currency_id", "MXN");
    }

    public void pagar() {
        String digitos = numero == null ? "" : numero.replaceAll("\\D", "");
        if (digitos.length() != 16) {
            Mensajes.error("El número de tarjeta debe tener 16 dígitos.");
            return;
        }
        if (titular == null || titular.isBlank()) {
            Mensajes.error("Escribe el nombre del titular como aparece en la tarjeta.");
            return;
        }
        if (vencimiento == null || !vencimiento.matches("(0[1-9]|1[0-2])/\\d{2}") || cvv == null || !cvv.matches("\\d{3,4}")) {
            Mensajes.error("Revisa la fecha de vencimiento (MM/AA) y el código de seguridad.");
            return;
        }
        boolean aprobado = !digitos.endsWith("0000");
        try {
            mPagos.pagarSimulado(sesion.getIdUsuario(), idPreapproval, marca(digitos), aprobado);
            irA("/faces/vistas/facturacion/resultado.xhtml?preapproval_id=" + idPreapproval);
        } catch (UppaException e) {
            Mensajes.error(e.getMessage());
        }
    }

    /** El comprador abandona el checkout: la suscripción queda pendiente (como en Mercado Pago). */
    public void abandonar() {
        irA("/faces/vistas/facturacion/index.xhtml");
    }

    private static String marca(String digitos) {
        switch (digitos.charAt(0)) {
            case '4': return "visa";
            case '5': return "master";
            case '3': return "amex";
            default: return "tarjeta";
        }
    }

    private static void irA(String ruta) {
        ExternalContext ec = FacesContext.getCurrentInstance().getExternalContext();
        try {
            ec.redirect(ec.getRequestContextPath() + ruta);
        } catch (IOException e) {
            Mensajes.error("No se pudo continuar: " + e.getMessage());
        }
    }

    public boolean isValida() { return idPreapproval != null; }
    public String getIdPreapproval() { return idPreapproval; }
    public String getConcepto() { return concepto; }
    public BigDecimal getMonto() { return monto; }
    public String getMoneda() { return moneda; }
    public String getCorreo() { return correo; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public String getTitular() { return titular; }
    public void setTitular(String titular) { this.titular = titular; }
    public String getVencimiento() { return vencimiento; }
    public void setVencimiento(String vencimiento) { this.vencimiento = vencimiento; }
    public String getCvv() { return cvv; }
    public void setCvv(String cvv) { this.cvv = cvv; }
}
