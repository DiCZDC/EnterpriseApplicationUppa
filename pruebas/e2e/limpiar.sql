DELETE FROM pago WHERE referencia_pasarela LIKE 'E2E-%';
DELETE FROM metodo_pago WHERE token_pasarela = 'e2e-token';
DELETE FROM suscripcion WHERE id_usuario IN (SELECT id_usuario FROM usuario WHERE email LIKE '%@uppa.test');
DELETE FROM analisis WHERE imagen_analizada LIKE 'e2e-prueba-%' OR id_usuario IN (SELECT id_usuario FROM usuario WHERE email LIKE '%@uppa.test');
DELETE FROM bitacora_analisis WHERE id_usuario IN (SELECT id_usuario FROM usuario WHERE email LIKE '%@uppa.test');
DELETE FROM usuario_rol WHERE id_usario IN (SELECT id_usuario FROM usuario WHERE email LIKE '%@uppa.test');
DELETE FROM credencial WHERE id_usuario IN (SELECT id_usuario FROM usuario WHERE email LIKE '%@uppa.test');
DELETE FROM usuario WHERE email LIKE '%@uppa.test';
