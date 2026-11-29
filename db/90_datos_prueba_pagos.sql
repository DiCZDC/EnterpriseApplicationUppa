-- SOLO DESARROLLO: datos ficticios para probar los paneles de suscripciones (H.U.6) y finanzas (H.U.10)
-- sin la pasarela de Mercado Pago. No ejecutar en producción.
--
-- Uso:   psql -U postgres -d uppa -v email=correo@de.un.usuario -f db/90_datos_prueba_pagos.sql
-- Luego reinicia la aplicación (o Payara): EclipseLink usa caché compartida y no ve los INSERT hechos por fuera.
-- Limpieza: ver el bloque comentado al final.

BEGIN;

-- Suscripción Premium activa para el usuario indicado
INSERT INTO suscripcion (id_usuario, id_plan, fecha_inicio, estado, renovacion_automatica)
SELECT u.id_usuario, p.id_plan, current_date - 40, 'activa', true
FROM usuario u, plan p WHERE u.email = :'email' AND p.nombre = 'Premium';

-- Método de pago genérico de Mercado Pago (pago.id_metodo_pago es NOT NULL)
INSERT INTO metodo_pago (id_metodo_pago, id_usuario, tipo, token_pasarela, es_predeterminado, activo)
SELECT COALESCE((SELECT MAX(id_metodo_pago) FROM metodo_pago), 0) + 1, u.id_usuario, 'mercadopago', 'PRUEBA-token', true, true
FROM usuario u WHERE u.email = :'email';

-- Tres cobros: aprobado (mes pasado), aprobado (este mes) y rechazado (este mes)
INSERT INTO pago (id_pago, id_suscripcion, id_metodo_pago, monto, moneda, fecha_pago, estado, referencia_pasarela, descripcion)
SELECT COALESCE((SELECT MAX(id_pago) FROM pago), 0) + v.n, s.id_suscripcion, m.id_metodo_pago, 370.00, 'MXN',
       now() - v.hace, v.estado, 'PRUEBA-' || v.n || '-' || s.id_suscripcion, 'Dato de prueba'
FROM (VALUES (1, interval '35 days', 'aprobado'), (2, interval '2 days', 'aprobado'), (3, interval '1 hour', 'rechazado'))
       AS v(n, hace, estado),
     suscripcion s JOIN usuario u ON u.id_usuario = s.id_usuario
     JOIN metodo_pago m ON m.id_usuario = u.id_usuario AND m.token_pasarela = 'PRUEBA-token'
WHERE u.email = :'email' AND s.estado = 'activa';

COMMIT;

-- Limpieza:
-- DELETE FROM pago WHERE referencia_pasarela LIKE 'PRUEBA-%';
-- DELETE FROM metodo_pago WHERE token_pasarela = 'PRUEBA-token';
-- DELETE FROM suscripcion s USING usuario u WHERE u.id_usuario = s.id_usuario AND u.email = 'correo@de.un.usuario';
