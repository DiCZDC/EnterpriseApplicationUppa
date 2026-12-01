# Pruebas de extremo a extremo (HTTP)

Scripts que se usaron para verificar las H.U. implementadas. Hablan con la app desplegada por HTTP
(`requests` + `bs4`, incluidas peticiones AJAX de JSF/PrimeFaces) y consultan la BD con `pg.sh`.

| Script | Qué prueba | Requiere |
|---|---|---|
| `e2e.py` | Seguridad de admin, tutorial, planes, las 6 vistas de administración, H.U.5 (búsqueda, estatus, contraseña temporal), CSV, ZIP, H.U.7 y H.U.10 (33 comprobaciones) | Payara |
| `e2e2.py` | Tutorial persistente y análisis real con id de la secuencia (7) | Payara + API Python |
| `e2e_pagos.py` | H.U.13 con la pasarela simulada: contratar, checkout, pago aprobado y rechazado, cobro mensual, cancelar (16) | Payara con `uppa.mp.simulado` activo (por defecto sin Access Token) |
| `e2e3.py` | Bitácora, foto sin hongo, reporte del usuario, curaduría y ZIP de revisadas, actividad (23) | Payara + API Python + fotos en `~/uppa-imagenes` |

Uso (desde esta carpeta; cada corrida necesita la BD limpia de datos de prueba):
```bash
pip install requests beautifulsoup4
export UPPA_URL=http://localhost:8080/EnterpriseApplication2-war   # por defecto se usa :8090
./pg.sh -f limpiar.sql >/dev/null
python3 -I e2e.py
./borrar_fotos.sh; ./pg.sh -f limpiar.sql   # SIEMPRE al terminar: borra fotos y usuarios *@uppa.test
```
- Los usuarios de prueba usan correos `@uppa.test`. `limpiar.sql` solo borra esos (no toca `admin_prueba@uppa.local` ni los usuarios reales).
- `borrar_fotos.sh` debe ejecutarse **antes** de `limpiar.sql` (lee de la BD qué fotos borrar).
- `e2e.py` inserta análisis, suscripciones y pagos ficticios con SQL. Como EclipseLink tiene caché, no repitas una corrida
  sin limpiar ni modifiques con SQL datos que la app ya cargó.
