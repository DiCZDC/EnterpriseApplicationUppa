#!/bin/sh
# Borra del disco las fotos de bitácora/análisis de los usuarios de prueba (@uppa.test)
for f in $(./pg.sh -c "SELECT imagen FROM bitacora_analisis b JOIN usuario u USING(id_usuario) WHERE u.email LIKE '%@uppa.test' AND imagen ~ '^[0-9a-f-]{36}\.(jpg|png|webp)$' UNION SELECT imagen_analizada FROM analisis a JOIN usuario u USING(id_usuario) WHERE u.email LIKE '%@uppa.test' AND imagen_analizada ~ '^[0-9a-f-]{36}\.(jpg|png|webp)$'"); do
  rm -f "$HOME/uppa-imagenes/$f" && echo "borrada $f"
done
