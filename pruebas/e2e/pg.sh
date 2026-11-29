#!/bin/sh
# Ejecuta SQL en la BD uppa. La contraseña se toma de PGPASSWORD o, si no existe,
# del pool JDBC de Payara (propiedad "password" junto a databaseName=uppa en domain.xml). No se imprime.
D=${PAYARA_DOMAIN_XML:-$HOME/Payara_Server/glassfish/domains/domain1/config/domain.xml}
if [ -z "$PGPASSWORD" ]; then
  PGPASSWORD=$(grep -B2 -A2 'name="databaseName" value="uppa"' "$D" | grep 'name="password"' | head -1 | sed -E 's/.*value="([^"]*)".*/\1/')
fi
PGPASSWORD="$PGPASSWORD" psql -h localhost -U postgres -d uppa -At "$@"
