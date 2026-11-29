import requests, re, warnings, os
warnings.filterwarnings("ignore")
exec(open("e2e.py").read().split("ERR = ")[0])
# H.U.12 persistente
s = requests.Session()
r = registrar(s, "Tuto Prueba", "tuto_prueba", "tuto@uppa.test")
ok("formTutorial" in r.text, "tutorial tras el registro")
ok(sql("SELECT tutorial_completado FROM usuario WHERE email='tuto@uppa.test'") == "f", "BD: tutorial_completado = false al registrarse")
s2 = requests.Session(); r = login(s2, "tuto_prueba")
ok("formTutorial" in r.text, "H.U.12 si no lo terminó, vuelve a salir en el siguiente inicio de sesión")
d = s2.get(B + "/faces/vistas/dashboard.xhtml")
src = re.search(r'"(formTutorial:j_idt\d+)"', d.text).group(1)
ajax(s2, B + "/faces/vistas/dashboard.xhtml", d.text, "formTutorial", src, src, "@none")
ok(sql("SELECT tutorial_completado FROM usuario WHERE email='tuto@uppa.test'") == "t", "BD: tutorial_completado = true al terminar/omitir")
ok("formTutorial" not in login(requests.Session(), "tuto_prueba").text, "H.U.12 ya no se muestra en el siguiente inicio de sesión")
# Análisis real con la API Python → id desde analisis_id_seq
antes = int(sql("SELECT last_value FROM analisis_id_seq"))
img = os.path.expanduser("~/uppa-imagenes/") + sorted(os.listdir(os.path.expanduser("~/uppa-imagenes")))[0]
p = s2.get(B + "/faces/vistas/reconocimiento/index.xhtml")
d = {"formAnalisis": "formAnalisis", "javax.faces.ViewState": vs(p.text), "formAnalisis:btnAnalizar": "Analizar foto"}
for i in BeautifulSoup(p.text, "html.parser").find("form", {"id": "formAnalisis"}).find_all("input", {"type": "hidden"}):
    if i.get("name") and i["name"] not in d: d[i["name"]] = i.get("value", "")
r = s2.post(B + "/faces/vistas/reconocimiento/index.xhtml", data=d, files={"formAnalisis:foto": ("foto.jpg", open(img, "rb"), "image/jpeg")})
fila = sql("SELECT id_analisis, imagen_analizada FROM analisis a JOIN usuario u USING(id_usuario) WHERE u.email='tuto@uppa.test'")
print("    análisis:", fila, "| secuencia antes:", antes)
ok(fila and int(fila.split("|")[0]) >= antes, "análisis guardado con id de analisis_id_seq")
if fila:
    f = os.path.expanduser("~/uppa-imagenes/") + fila.split("|")[1]
    ok(s2.get(B + "/imagenes/" + fila.split("|")[1]).status_code == 200, "la foto del análisis se sirve al propietario")
    if os.path.exists(f): os.remove(f); print("    foto de prueba borrada")
