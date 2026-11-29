import requests, re, warnings, os, struct, zlib, io, zipfile
warnings.filterwarnings("ignore")
exec(open("e2e.py").read().split("ERR = ")[0])
IMG = os.path.expanduser("~/uppa-imagenes/")
def cdata(t): return BeautifulSoup(t.replace("<![CDATA[", "").replace("]]>", ""), "html.parser")
def png_liso():
    raw = b"".join(b"\x00" + bytes([200, 200, 210]) * 64 for _ in range(64))
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    return b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", 64, 64, 8, 2, 0, 0, 0)) + ch(b"IDAT", zlib.compress(raw)) + ch(b"IEND", b"")
def subir(s, nombre, datos, tipo):
    p = s.get(B + "/faces/vistas/reconocimiento/index.xhtml")
    d = {"formAnalisis": "formAnalisis", "javax.faces.ViewState": vs(p.text), "formAnalisis:btnAnalizar": "Analizar foto"}
    return s.post(B + "/faces/vistas/reconocimiento/index.xhtml", data=d, files={"formAnalisis:foto": (nombre, datos, tipo)})
def boton(html, texto, dentro=None):
    for b in cdata(html).find_all("button"):
        if texto in b.text and (dentro is None or b["id"].startswith(dentro)): return b["id"]

u = requests.Session(); registrar(u, "Bita Prueba", "bita_prueba", "bita@uppa.test")
uid = sql("SELECT id_usuario FROM usuario WHERE email='bita@uppa.test'")
# 1. Análisis real → bitácora enlazada al análisis
real = IMG + sorted(f for f in os.listdir(IMG))[0]
r = subir(u, "hongo.jpg", open(real, "rb"), "image/jpeg")
fila = sql(f"SELECT id_bitacora, id_analisis, detectado, imagen, estado_salud, respuesta_api IS NOT NULL FROM bitacora_analisis WHERE id_usuario={uid}")
print("   bitácora (real):", fila)
c = fila.split("|")
ok(c[2] == "t" and c[1] != "" and c[5] == "t", "punto 1: análisis real → fila de bitácora con id_analisis y respuesta de la API")
ok(sql(f"SELECT COUNT(*) FROM analisis WHERE id_usuario={uid}") == "1", "punto 1: el análisis también se guarda en el historial")
ok("¿El diagnóstico es incorrecto?" in r.text, "punto 3: botón de reporte en el resultado")
# 2. Foto sin hongo → bitácora con detectado = false y foto guardada
r2 = subir(u, "liso.png", png_liso(), "image/png")
f2 = sql(f"SELECT id_bitacora, detectado, imagen, id_analisis FROM bitacora_analisis WHERE id_usuario={uid} AND NOT detectado")
print("   bitácora (sin hongo):", f2, "| respuesta API detectó?:", "No se detectó" in r2.text or "no se detect" in r2.text.lower())
ok(f2 != "" and f2.split("|")[3] == "", "punto 1: foto sin hongo registrada (detectado = false, sin análisis)")
if f2:
    bid2, img2 = f2.split("|")[0], f2.split("|")[2]
    ok(os.path.exists(IMG + img2), "punto 1: la foto sin hongo se guardó en disco")
    ok(u.get(B + "/imagenes/" + img2).status_code == 200, "la foto sin hongo se sirve a su propietario")
    otro = requests.Session(); registrar(otro, "Otro Prueba", "otro_prueba", "otro@uppa.test")
    ok(otro.get(B + "/imagenes/" + img2).status_code == 404, "otro usuario no puede ver esa foto (404)")
    # 3. Reportar desde el resultado (diagnóstico sin hongo)
    url = B + "/faces/vistas/reconocimiento/index.xhtml"
    btn = boton(r2.text, "¿El diagnóstico es incorrecto?")
    ok(btn is not None, "punto 3: botón de reporte también cuando no se detecta hongo")
    ra = ajax(u, url, r2.text, "formReporteBoton", btn, btn, "formReporte")
    env = boton(ra.text, "Enviar reporte")
    rb = ajax(u, url, r2.text, "formReporte", env, "formReporte", "formReporte formReporteBoton:estadoReporte",
              {"formReporte:especie_input": "Boletus edulis", "formReporte:comentario": "Sí es un hongo, salió borroso"})
    ok("enviado" in rb.text and "Reportaste" in rb.text, "punto 3: enviar reporte (AJAX) cierra el diálogo y muestra confirmación")
    com = sql(f"SELECT reportado_usuario, comentario_usuario FROM bitacora_analisis WHERE id_bitacora={bid2}")
    print("   BD:", com)
    ok(com.startswith("t|Especie sugerida: Boletus edulis. Sí es un hongo"), "punto 3: reporte guardado con especie sugerida y comentario")
# Reporte desde el detalle del análisis real
ida = c[1]
sh = u.get(B + f"/faces/vistas/reconocimiento/show.xhtml?id={ida}")
ok("¿El diagnóstico es incorrecto?" in sh.text, "punto 3: botón de reporte en el detalle")
btn = boton(sh.text, "¿El diagnóstico es incorrecto?")
url = B + f"/faces/vistas/reconocimiento/show.xhtml?id={ida}"
ajax(u, url, sh.text, "formReporteBoton", btn, btn, "formReporte")
ra = ajax(u, url, sh.text, "formReporteBoton", btn, btn, "formReporte")
env = boton(ra.text, "Enviar reporte")
ajax(u, url, sh.text, "formReporte", env, "formReporte", "formReporte", {"formReporte:comentario": "No tiene moho"})
ok(sql(f"SELECT reportado_usuario FROM bitacora_analisis WHERE id_bitacora={c[0]}") == "t", "punto 3: reporte desde el detalle")
ok("Reportaste este diagnóstico" in u.get(url).text, "punto 3: al recargar se muestra 'Reportaste' en lugar del botón")

# 4. Curaduría del administrador
a = requests.Session(); registrar(a, "Admin Prueba", "admin_e2e", "admin@uppa.test")
sql("INSERT INTO usuario_rol (id_usario, id_rol, fecha_asignacion) SELECT u.id_usuario, r.id_rol, now() FROM usuario u, rol r WHERE u.email='admin@uppa.test' AND r.nombre='administrador'")
a = requests.Session(); login(a, "admin@uppa.test")
aid = sql("SELECT id_usuario FROM usuario WHERE email='admin@uppa.test'")
url = B + "/faces/vistas/admin/auditoria.xhtml"
h = a.get(url).text
e = re.search(r"(javax\.el\.|Exception|Error 500)", h)
ok(not e and "Muestras a revisar" in h and img2 in h, "punto 4: la auditoría lista la foto sin hongo de la bitácora")
ok(a.get(B + "/imagenes/" + img2).status_code == 200, "el administrador ve la foto de la bitácora")
r = ajax(a, url, h, "formAuditoria", "formAuditoria:filtrar", "formAuditoria", "formAuditoria",
         {"formAuditoria:umbral_input": "50", "formAuditoria:reportadas_input": "on", "formAuditoria:sinRevisar_input": "on"})
kp = re.search(r"Muestras a revisar.*?kpi-valor\">(\d+)<", r.text, re.S)
ok(kp and kp.group(1) == "2", f"punto 4: filtro 'solo reportadas' → 2 muestras (obtuvo {kp.group(1) if kp else None})")
# revisar la foto sin hongo → descartada
def revisar(bid, estado, especie):
    hh = a.get(url).text
    sel = None
    for b in cdata(hh).find_all("button"):
        tr = b.find_parent("tr")
        if ("Revisar" in b.text or "Editar" in b.text) and tr and re.search(r">\s*%s\b" % bid, str(tr.find_all("td")[1])): sel = b["id"]
    rr = ajax(a, url, hh, "formAuditoria", sel, sel, "formRevision")
    g = boton(rr.text, "Guardar etiqueta")
    return ajax(a, url, hh, "formRevision", g, "formRevision", "formRevision formAuditoria",
                {"formRevision:estado": estado, "formRevision:especie_input": especie})
rv = revisar(bid2, "descartada", "")
d = sql(f"SELECT revisado, estado_corregido, id_hongo_corregido, id_revisor FROM bitacora_analisis WHERE id_bitacora={bid2}")
ok(d == f"t|descartada||{aid}", f"punto 4: marcar como descartada (BD: {d})")
rv = revisar(c[0], "sano", "Especie Inventada")
ok("no está en el catálogo" in rv.text, "punto 4: especie fuera del catálogo → error")
rv = revisar(c[0], "sano", "Boletus edulis")
d = sql(f"SELECT b.revisado, b.estado_corregido, h.nombre_cientifico FROM bitacora_analisis b JOIN hongo h ON h.id_hongo=b.id_hongo_corregido WHERE id_bitacora={c[0]}")
ok(d == "t|sano|Boletus edulis", f"punto 4: corregir especie y estado (BD: {d})")
z = a.get(B + "/admin/exportar/muestras.zip?umbral=50&reportadas=true&revisadas=true")
zf = zipfile.ZipFile(io.BytesIO(z.content)); lab = zf.read("labels.csv").decode()
print("   labels.csv:", lab.splitlines()[1:3])
ok("Boletus edulis,sano" in lab and ",descartada," in lab and len(lab.splitlines()) == 3, "punto 4: ZIP 'solo revisadas' con etiquetas del curador")
ok(any(n.startswith("imagenes/") for n in zf.namelist()), "punto 4: el ZIP incluye las imágenes")
# 2. Actividad cuenta la foto sin hongo
ac = a.get(B + "/faces/vistas/admin/actividad.xhtml").text
m = re.search(r"Sin hongo detectado</span>\s*<span class=\"kpi-valor\">(\d+)<", ac)
t = re.search(r"Imágenes procesadas</span>\s*<span class=\"kpi-valor\">(\d+)<", ac)
print("   actividad: total", t and t.group(1), "sin hongo", m and m.group(1))
ok(m and int(m.group(1)) >= 1 and "Sin hongo detectado" in ac and not re.search(r"javax\.el\.|Exception", ac), "punto 2: la actividad cuenta las fotos sin hongo")
ok(t and int(t.group(1)) >= 10, "punto 2: incluye los 8 análisis históricos más los 2 nuevos")
# archivos a borrar
print("FOTOS", sql("SELECT string_agg(imagen, ' ') FROM bitacora_analisis b JOIN usuario u USING(id_usuario) WHERE u.email LIKE '%@uppa.test'"))
