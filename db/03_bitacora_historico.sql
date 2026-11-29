-- Copia a bitacora_analisis los análisis guardados antes de que existiera la bitácora (requiere db/02).
-- Así el panel de actividad (H.U.7) y la auditoría (H.U.9) incluyen el histórico.
-- Idempotente: solo inserta los análisis que aún no tienen fila en la bitácora.
-- Uso: psql -U postgres -d uppa -f db/03_bitacora_historico.sql   (luego redesplegar: caché de EclipseLink)

INSERT INTO public.bitacora_analisis
    (id_usuario, fecha, imagen, detectado, id_hongo_predicho, confianza_especie,
     estado_salud, confianza_salud, respuesta_api, id_analisis, reportado_usuario, revisado)
SELECT a.id_usuario, a.fecha, a.imagen_analizada, true, a.id_hongo, a.precision_identificacion,
       CASE WHEN a.id_enfermedad IS NULL THEN 'sano'
            WHEN e.nombre_cientifico = 'Trichoderma spp.' THEN 'moho_verde'
            ELSE e.nombre_cientifico END,
       a.precision_diagnostico, NULL, a.id_analisis, false, false
FROM public.analisis a
LEFT JOIN public.enfermedad e ON e.id_enfermedad = a.id_enfermedad
WHERE NOT EXISTS (SELECT 1 FROM public.bitacora_analisis b WHERE b.id_analisis = a.id_analisis)
ORDER BY a.fecha;
