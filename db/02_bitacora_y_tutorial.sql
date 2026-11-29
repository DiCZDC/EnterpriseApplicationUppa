-- Migración aplicada en la BD de desarrollo el 2026-11-28 (respaldo previo con pg_dump).
-- En otros equipos, ejecútala después de db/01_esquema.sql. Ver docs/INSTRUCCIONES_DESARROLLO_PENDIENTES.md.
-- Habilita: H.U.7 (conteo exacto), H.U.9 completa (marcado por el usuario, corrección y curaduría),
--           H.U.12 (tutorial persistente), H.U.2 (tratamiento por especie) y H.U.13 (id del preapproval).
-- Es idempotente: se puede ejecutar más de una vez.
-- Uso: psql -U postgres -d uppa -f db/02_bitacora_y_tutorial.sql

BEGIN;

-- H.U.7 / H.U.9: bitácora de TODAS las inferencias (también las que no detectan hongo)
CREATE TABLE IF NOT EXISTS public.bitacora_analisis (
    id_bitacora        serial PRIMARY KEY,
    id_usuario         integer REFERENCES public.usuario(id_usuario),
    fecha              timestamp without time zone NOT NULL,
    imagen             character varying(500),
    detectado          boolean NOT NULL,
    id_hongo_predicho  integer REFERENCES public.hongo(id_hongo),
    confianza_especie  numeric(5,2),
    estado_salud       character varying(50),
    confianza_salud    numeric(5,2),
    respuesta_api      text,
    id_analisis        integer,
    reportado_usuario  boolean NOT NULL DEFAULT false,
    comentario_usuario text,
    id_hongo_corregido integer REFERENCES public.hongo(id_hongo),
    estado_corregido   character varying(50),
    revisado           boolean NOT NULL DEFAULT false,
    id_revisor         integer REFERENCES public.usuario(id_usuario),
    fecha_revision     timestamp without time zone
);
CREATE INDEX IF NOT EXISTS ix_bitacora_fecha ON public.bitacora_analisis (fecha);
CREATE INDEX IF NOT EXISTS ix_bitacora_reportado ON public.bitacora_analisis (reportado_usuario) WHERE reportado_usuario;

-- H.U.12: el tutorial se muestra hasta que el usuario lo termine u omita (opción B)
ALTER TABLE public.usuario ADD COLUMN IF NOT EXISTS tutorial_completado boolean NOT NULL DEFAULT false;
-- Las cuentas que ya habían entrado alguna vez no vuelven a ver el tutorial
UPDATE public.usuario u SET tutorial_completado = true
  FROM public.credencial c WHERE c.id_usuario = u.id_usuario AND c.ultimo_acceso IS NOT NULL AND NOT u.tutorial_completado;

-- H.U.1 (opcional): síntomas visibles separados de la descripción
ALTER TABLE public.enfermedad ADD COLUMN IF NOT EXISTS sintomas text;

-- H.U.2 (opcional): tratamiento específico de la combinación hongo-enfermedad (NULL = genérico)
ALTER TABLE public.tratamiento ADD COLUMN IF NOT EXISTS id_hongo integer REFERENCES public.hongo(id_hongo);

-- H.U.13: id del preapproval (suscripción) de Mercado Pago
ALTER TABLE public.suscripcion ADD COLUMN IF NOT EXISTS referencia_pasarela character varying(100);
CREATE UNIQUE INDEX IF NOT EXISTS ux_suscripcion_referencia ON public.suscripcion (referencia_pasarela)
  WHERE referencia_pasarela IS NOT NULL;
-- Idempotencia del webhook: una transacción de la pasarela se registra una sola vez
CREATE UNIQUE INDEX IF NOT EXISTS ux_pago_referencia ON public.pago (referencia_pasarela);

-- analisis.id_analisis: secuencia en lugar de MAX + 1 (concurrencia)
CREATE SEQUENCE IF NOT EXISTS public.analisis_id_seq;
SELECT setval('public.analisis_id_seq', COALESCE((SELECT MAX(id_analisis) FROM public.analisis), 0) + 1, false);

COMMIT;
