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

# 1. Usuario normal: registro → tutorial
u = requests.Session()
r = registrar(u, "Fungi Prueba", "fungi_prueba", "fungi@uppa.test")
ok("dashboard" in r.url and "formTutorial" in r.text and "dlgTutorial" in r.text, "H.U.11/12 registro redirige al dashboard con tutorial")
ok("Administración" not in r.text, "usuario normal no ve el menú de administración")
for p in ["/faces/vistas/admin/usuarios.xhtml", "/vistas/admin/finanzas.xhtml", "/admin/exportar/analitica.csv", "/admin/exportar/muestras.zip"]:
    ok(u.get(B + p, allow_redirects=False).status_code == 403, "usuario normal recibe 403 en " + p)
an = requests.get(B + "/faces/vistas/admin/usuarios.xhtml", allow_redirects=False)
ok(an.status_code in (302, 303) and "login" in an.headers.get("Location", ""), "anónimo es redirigido al login en admin")
# completar tutorial (remoteCommand) y volver a cargar el dashboard
d = u.get(B + "/faces/vistas/dashboard.xhtml")
rc = re.search(r'uppaTutorialCompletado = function.*?s:"([^"]+)"', d.text, re.S) or re.search(r'"(formTutorial:j_idt\d+)"', d.text)
src = rc.group(1) if rc else None
if src:
    ajax(u, B + "/faces/vistas/dashboard.xhtml", d.text, "formTutorial", src, src, "@none")
ok(src and "formTutorial" not in u.get(B + "/faces/vistas/dashboard.xhtml").text, "H.U.12 al terminar/omitir el tutorial se oculta")
f = u.get(B + "/faces/vistas/facturacion/index.xhtml")
ok(f.status_code == 200 and "Gratuito" in f.text and "Premium" in f.text and "Plan actual" in f.text and not ERR.search(f.text), "H.U.13 página de planes (plan actual Gratuito)")
ok("370" in f.text and "270" in f.text, "H.U.13 precios $270 y $370")
u2 = requests.Session(); login(u2, "fungi_prueba")
ok("formTutorial" not in u2.get(B + "/faces/vistas/dashboard.xhtml").text, "H.U.11 segundo inicio de sesión no muestra el tutorial")

# 2. Administrador
a = requests.Session()
registrar(a, "Admin Prueba", "admin_e2e", "admin@uppa.test")
sql("INSERT INTO usuario_rol (id_usario, id_rol, fecha_asignacion) SELECT u.id_usuario, r.id_rol, now() FROM usuario u, rol r WHERE u.email='admin@uppa.test' AND r.nombre='administrador'")
a = requests.Session(); r = login(a, "admin@uppa.test")
ok("Administración" in r.text, "admin ve el menú de administración")

# Datos de prueba: análisis, suscripciones y pagos
ids = sql("SELECT id_usuario FROM usuario WHERE email IN ('fungi@uppa.test','admin@uppa.test') ORDER BY email DESC").split()
fu, ad = ids[0], ids[1]
mx = int(sql("SELECT COALESCE(MAX(id_analisis),0) FROM analisis"))
sql(f"""INSERT INTO analisis (id_analisis,id_usuario,id_hongo,id_enfermedad,id_version,fecha,imagen_analizada,precision_identificacion,precision_diagnostico)
SELECT {mx}+g, {fu}, 21, CASE WHEN g%3=0 THEN (SELECT MIN(id_enfermedad) FROM enfermedad) END,
 (SELECT MIN(id_version) FROM version_modelo), now() - (g||' days')::interval - (g||' hours')::interval,
 'e2e-prueba-'||g||'.jpg', CASE WHEN g%2=0 THEN 35 ELSE 88 END, CASE WHEN g%3=0 THEN 40 END
FROM generate_series(1,6) g""")
subprocess.run([PG, "-f", "../../db/03_bitacora_historico.sql"], capture_output=True)
sql(f"INSERT INTO suscripcion (id_usuario,id_plan,fecha_inicio,estado,renovacion_automatica) SELECT {fu}, id_plan, current_date, 'activa', true FROM plan WHERE nombre='Premium'")
sus = sql(f"SELECT id_suscripcion FROM suscripcion WHERE id_usuario={fu}")
sql(f"INSERT INTO metodo_pago (id_metodo_pago,id_usuario,tipo,token_pasarela,es_predeterminado,activo) VALUES (1,{fu},'mercadopago','e2e-token',true,true)")
sql(f"""INSERT INTO pago (id_pago,id_suscripcion,id_metodo_pago,monto,moneda,fecha_pago,estado,referencia_pasarela) VALUES
 (1,{sus},1,370,'MXN',now(),'aprobado','E2E-APR-1'),(2,{sus},1,370,'MXN',now(),'rechazado','E2E-REJ-2')""")

paginas = {"usuarios": ["fungi@uppa.test", "Premium", "Gestionar"],
           "suscripciones": ["Punto de equilibrio", "261", "400", "Tasa de conversión"],
           "actividad": ["Imágenes procesadas", "Horas de mayor tráfico"],
           "analitica": ["Especies más escaneadas", "Prevalencia global", "Descargar CSV"],
           "auditoria": ["Muestras a revisar", "e2e-prueba-2.jpg", "Descargar"],
           "finanzas": ["MRR", "E2E-REJ-2", "Suspender", "740" if False else "370"]}
htmls = {}
for p, textos in paginas.items():
    r = a.get(B + f"/faces/vistas/admin/{p}.xhtml"); htmls[p] = r.text
    faltan = [t for t in textos if t not in r.text]
    e = ERR.search(r.text)
    ok(r.status_code == 200 and not faltan and not e, f"admin/{p} carga" + (f" (faltan {faltan})" if faltan else "") + (f" (error: {e.group(0)})" if e else ""))

csv = a.get(B + "/admin/exportar/analitica.csv")
ok(csv.status_code == 200 and "mes,especie,familia" in csv.text and "@uppa.test" not in csv.text and "e2e-prueba" not in csv.text, "H.U.8 CSV anónimo sin correos ni imágenes")
print("    CSV:", csv.text.splitlines()[2:5])
z = a.get(B + "/admin/exportar/muestras.zip?umbral=50")
import zipfile, io
zf = zipfile.ZipFile(io.BytesIO(z.content)); names = zf.namelist()
lab = zf.read("labels.csv").decode()
ok(z.status_code == 200 and "labels.csv" in names and "(no encontrado) e2e-prueba-2.jpg" in lab and "e2e-prueba-1.jpg" not in lab, "H.U.9 ZIP con muestras < 50 % (labels.csv)")
ok(a.get(B + "/admin/exportar/muestras.zip?umbral=abc").status_code == 400, "H.U.9 umbral inválido → 400")

# H.U.5 AJAX: búsqueda, cambio de estatus y restablecer contraseña
url = B + "/faces/vistas/admin/usuarios.xhtml"; h = htmls["usuarios"]
r = ajax(a, url, h, "formUsuarios", "formUsuarios:texto", "formUsuarios:texto", "formUsuarios:tabla",
         {"formUsuarios:texto": "fungi", "javax.faces.behavior.event": "keyup", "javax.faces.partial.event": "keyup"})
ok("fungi@uppa.test" in r.text and "admin@uppa.test" not in r.text, "H.U.5 búsqueda por texto actualiza la tabla")
soup = BeautifulSoup(r.text.replace("<![CDATA[", "").replace("]]>", ""), "html.parser")
fila = [b for b in soup.find_all("button") if "Gestionar" in b.text]
btn = None
for b in fila:
    tr = b.find_parent("tr")
    if tr and "fungi@uppa.test" in tr.text: btn = b["id"]
r = ajax(a, url, h, "formUsuarios", btn, btn, "formGestion")
ok("Fungi Prueba" in r.text and "needs to have a Form" not in r.text, "H.U.5 abrir diálogo de gestión (sin avisos JSF)")
# localizar componentes del diálogo
g = BeautifulSoup(r.text.replace("<![CDATA[", "").replace("]]>", ""), "html.parser")
radio = g.find("input", {"value": "suspendido"})
guardar = [b for b in g.find_all("button") if "Guardar estatus" in b.text][0]["id"]
resta = [b for b in g.find_all("button") if "contraseña temporal" in b.text][0]["id"]
ajax(a, url, h, "formGestion", guardar, "formGestion", "formGestion", {radio["name"]: "suspendido"})
ok(sql(f"SELECT estado FROM usuario WHERE id_usuario={fu}") == "suspendido", "H.U.5 cambio de estatus a suspendido en BD")
ok("no está activa" in login(requests.Session(), "fungi_prueba").text, "H.U.5 cuenta suspendida no puede iniciar sesión")
r = ajax(a, url, h, "formGestion", resta, resta, "formGestion")
m = re.search(r'class="temporal">([A-Za-z0-9]{12})<', r.text)
ok(m is not None, "H.U.5 se genera contraseña temporal")
ajax(a, url, h, "formGestion", guardar, "formGestion", "formGestion", {radio["name"]: "activo"})
ok(sql(f"SELECT estado FROM usuario WHERE id_usuario={fu}") == "activo", "H.U.5 reactivar la cuenta")
if m:
    ok("dashboard" in login(requests.Session(), "fungi_prueba", m.group(1)).url, "H.U.5 la contraseña temporal permite entrar")
    ok("dashboard" not in login(requests.Session(), "fungi_prueba").url, "H.U.5 la contraseña anterior ya no funciona")
# auto-cambio de estatus prohibido
r = ajax(a, url, h, "formUsuarios", "formUsuarios:texto", "formUsuarios:texto", "formUsuarios:tabla",
         {"formUsuarios:texto": "admin@uppa", "javax.faces.behavior.event": "keyup", "javax.faces.partial.event": "keyup"})
fila = [b for b in BeautifulSoup(r.text.replace("<![CDATA[", "").replace("]]>", ""), "html.parser").find_all("button") if "Gestionar" in b.text]
selfbtn = None
for b in fila:
    tr = b.find_parent("tr")
    if tr and "admin@uppa.test" in tr.text: selfbtn = b["id"]
r = ajax(a, url, h, "formUsuarios", selfbtn, selfbtn, "formGestion")
ok("No puedes cambiar el estatus de tu propia cuenta" in r.text, "H.U.5 el admin no puede cambiar su propio estatus")

# H.U.10 suspender por pago fallido
url = B + "/faces/vistas/admin/finanzas.xhtml"; h = htmls["finanzas"]
sb = [b for b in BeautifulSoup(h, "html.parser").find_all("button") if "Suspender" in b.text][0]["id"]
ajax(a, url, h, "formFinanzas", sb, sb, "formFinanzas")
ok(sql(f"SELECT estado FROM suscripcion WHERE id_suscripcion={sus}") == "suspendida", "H.U.10 suspender suscripción con pago rechazado")

# H.U.7 cambio de agrupación (mes)
url = B + "/faces/vistas/admin/actividad.xhtml"; h = htmls["actividad"]
ap = [b for b in BeautifulSoup(h, "html.parser").find_all("button") if "Aplicar" in b.text][0]["id"]
r = ajax(a, url, h, "formActividad", ap, "formActividad", "formActividad", {"formActividad:unidad": "month",
        "formActividad:desde_input": "01/01/2026", "formActividad:hasta_input": "28/11/2026"})
ok("Imágenes procesadas por mes" in r.text and "Error" not in r.text, "H.U.7 agrupar por mes con rango de fechas")

# imágenes: el admin puede pedir la de otro usuario (404 porque el archivo de prueba no existe, no 401)
ok(a.get(B + "/imagenes/00000000-0000-0000-0000-000000000000.jpg").status_code == 404, "ImagenServlet sigue respondiendo 404 a imágenes desconocidas")
print("IDS", fu, ad, sus, mx)
