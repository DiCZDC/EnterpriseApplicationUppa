"""H.U.13 con la pasarela simulada (uppa.mp.simulado): contratar → checkout → resultado → cobro mensual → cancelar."""
import os, re, subprocess, sys, requests, warnings
warnings.filterwarnings("ignore")
from bs4 import BeautifulSoup
B = os.environ.get("UPPA_URL", "http://localhost:8090/EnterpriseApplication2-war")
PG = "./pg.sh"
def sql(q): return subprocess.run([PG, "-c", q], capture_output=True, text=True).stdout.strip()
ok = lambda c, m: print(("PASS " if c else "FAIL ") + m) or c

def vs(html): return BeautifulSoup(html, "html.parser").find("input", {"name": "javax.faces.ViewState"})["value"]

def registrar(s, nombre, usuario, email, pw="Prueba123"):
    r = s.get(B + "/faces/auth/registro.xhtml")
    d = {"formRegistro": "formRegistro", "formRegistro:nombre": nombre, "formRegistro:usuario": usuario,
         "formRegistro:email": email, "formRegistro:contrasena": pw, "formRegistro:confirmacion": pw,
         "javax.faces.ViewState": vs(r.text)}
    btn = BeautifulSoup(r.text, "html.parser").find("button")
    d[btn["name"]] = ""
    return s.post(B + "/faces/auth/registro.xhtml", data=d)

def login(s, ident, pw="Prueba123"):
    r = s.get(B + "/faces/auth/login.xhtml")
    d = {"formLogin": "formLogin", "formLogin:identificador": ident, "formLogin:contrasena": pw,
         "javax.faces.ViewState": vs(r.text)}
    d[BeautifulSoup(r.text, "html.parser").find("button")["name"]] = ""
    return s.post(B + "/faces/auth/login.xhtml", data=d)

def ajax(s, url, html, form, source, execute, render, extra=None):
    d = {"javax.faces.partial.ajax": "true", "javax.faces.source": source, "javax.faces.partial.execute": execute,
         "javax.faces.partial.render": render, source: source, form: form, "javax.faces.ViewState": vs(html)}
    d.update(extra or {})
    return s.post(url, data=d, headers={"Faces-Request": "partial/ajax"})

ERR = re.compile(r"(javax\.el\.|PropertyNotFound|Exception|Error 500|HTTP Status 500|/vistas/.*: )")
import os, re, sys, requests
from bs4 import BeautifulSoup

def enviar(s, html, url, texto_boton, cerca=None, campos=None):
    """Envía (no AJAX) el formulario que contiene el botón con ese texto; 'cerca' acota al bloque que lo contiene."""
    soup = BeautifulSoup(html, "html.parser")
    for b in soup.find_all("button"):
        if texto_boton not in b.get_text():
            continue
        form = b.find_parent("form")
        if cerca and cerca not in (b.find_parent(class_="plan") or form).get_text():
            continue
        d = {i["name"]: i.get("value", "") for i in form.find_all("input") if i.get("name")}
        d[b["name"]] = ""
        for k, v in (campos or {}).items():
            d[form["id"] + ":" + k if not k.startswith(form["id"]) else k] = v
        return s.post(url, data=d)
    raise AssertionError(f"no se encontró el botón {texto_boton!r}")

FACT = B + "/faces/vistas/facturacion/index.xhtml"
u = requests.Session()
registrar(u, "Pago Prueba", "pago_prueba", "pago@uppa.test")
uid = sql("SELECT id_usuario FROM usuario WHERE email='pago@uppa.test'")

f = u.get(FACT)
ok("Modo demostración" in f.text and "Contratar" in f.text and not ERR.search(f.text), "planes en modo demostración con botón Contratar")

# 1. Contratar Premium → redirige al checkout simulado
r = enviar(u, f.text, FACT, "Contratar", cerca="Premium")
ok("checkout-simulado.xhtml?preapproval_id=sim-" in r.url and "Pasarela de pago de prueba" in r.text and "370" in r.text,
   "contratar redirige al checkout simulado con el monto ($370)")
ok(sql(f"SELECT estado FROM suscripcion WHERE id_usuario={uid}") == "pendiente", "suscripción guardada como pendiente")
pre = re.search(r"preapproval_id=(sim-\w+)", r.url).group(1)

# 2. Otro usuario no puede abrir la orden
otro = requests.Session(); registrar(otro, "Otro Prueba", "otro_prueba", "otro@uppa.test")
ok("no existe o ya fue procesada" in otro.get(r.url).text, "otro usuario no puede ver ni pagar la orden ajena")

# 3. Pagar con tarjeta aprobada → resultado → plan activo
url_ck = r.url
# los inputs de PrimeFaces llevan ids generados: rellenar titular buscando el placeholder
soup = BeautifulSoup(r.text, "html.parser")
titular = soup.find("input", {"placeholder": "Como aparece en la tarjeta"})["name"]
r2 = enviar(u, r.text, url_ck, "Pagar y suscribirme", campos={titular: "APRO PRUEBA"})
ok("resultado.xhtml" in r2.url and "está activo" in r2.text, "pago aprobado → resultado con plan Premium activo")
ok(sql(f"SELECT estado FROM suscripcion WHERE id_usuario={uid} AND referencia_pasarela='{pre}'") == "activa", "BD: suscripción activa")
ok(sql(f"SELECT count(*) FROM pago p JOIN suscripcion s USING (id_suscripcion) WHERE s.id_usuario={uid} AND p.estado='aprobado'") == "1",
   "BD: primer cobro aprobado registrado")
ok("ya fue procesada" in u.get(url_ck).text, "la orden pagada no se puede volver a pagar")

# 4. Simular el cobro del mes siguiente
f = u.get(FACT)
ok("Tu plan actual: <b>Premium" in f.text and "Cancelar suscripción" in f.text, "planes muestra Premium como plan actual")
r3 = enviar(u, f.text, FACT, "Simular cobro del mes siguiente")
ok("cobro del mes siguiente" in r3.text, "simular cobro mensual")
ok(sql(f"SELECT count(*) FROM pago p JOIN suscripcion s USING (id_suscripcion) WHERE s.id_usuario={uid} AND p.estado='aprobado'") == "2",
   "BD: segundo cobro aprobado (un mes después)")

# 5. Cancelar
r4 = enviar(u, r3.text, FACT, "Cancelar suscripción")
ok("se canceló" in r4.text, "cancelar suscripción")
ok(sql(f"SELECT estado FROM suscripcion WHERE referencia_pasarela='{pre}'") == "cancelada", "BD: suscripción cancelada")

# 6. Tarjeta rechazada (termina en 0000)
f = u.get(FACT)
r = enviar(u, f.text, FACT, "Contratar", cerca="Estándar")
soup = BeautifulSoup(r.text, "html.parser")
titular = soup.find("input", {"placeholder": "Como aparece en la tarjeta"})["name"]
numero = [i["name"] for i in soup.find_all("input") if i.get("value", "").startswith("4509")][0]
r5 = enviar(u, r.text, r.url, "Pagar y suscribirme", campos={titular: "OTHE PRUEBA", numero: "4509 9535 6623 0000"})
ok("resultado.xhtml" in r5.url and "no se completó" in r5.text, "tarjeta rechazada → resultado con aviso")
ok(sql(f"SELECT count(*) FROM pago p JOIN suscripcion s USING (id_suscripcion) WHERE s.id_usuario={uid} AND p.estado='rechazado'") == "1",
   "BD: cobro rechazado registrado")
ok("Tu plan actual: <b>Gratuito" in u.get(FACT).text, "tras el rechazo sigue en Gratuito")
