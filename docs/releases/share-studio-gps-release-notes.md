# Share Studio v2 and GPS hardening - candidate release notes

Role: Release & Compliance Engineer

Status: local QA candidate, not a production release or field-test sign-off.

## English

- Build share cards with six contextual layouts and four aspect ratios using the
  official OpenTraining+ branding. Export PNGs, including transparent overlays.
- Sharing uses plain-language Create snapshot / Share labels. A gear button opens
  size/format, background, photo/video and crop options; Done returns to the preview.
- GPS-enabled activities use one GPS-marked Track live action instead of a
  separate enable switch. Stop asks for confirmation and ends the recording;
  cancelling keeps it running. Opening the saved summary or logging a workout
  remains optional.
- Live screens emphasize current metrics and actions rather than repeated
  guidance. Snapshot settings show a compact basic panel; extra adjustments are
  disclosed separately instead of appearing all at once.
- Pick a photo/video or capture with the device camera. Adjust crop, zoom and
  pan; trim and mute video. Offline H.264/AAC processing includes progress,
  cancellation, one lower-resolution retry and an explicit still-image fallback.
- Export first, then explicitly open the system share chooser. Exports use
  temporary content-URI read grants; the app does not upload media automatically.
- Start GPS recording through an explanation, precise-location permission and
  a separate notification request. Resolve disabled location and warm up the
  signal before starting; a poorer signal requires explicit consent after 30 s.
- Pause without finishing, confirm Finish or Discard, undo a discard within
  10 s, and lock the on-screen controls. Auto-pause is opt-in per activity.
- Recover saved recordings without bridging gaps. Moving, manual-pause,
  auto-pause and elapsed time remain distinct persisted facts.
- Review a finished activity independently of a manually scored workout. Edit
  its title, notes or sport without changing measured facts or fabricating a PR.
- Activity summaries and share cards use the same recorded ascent and moving
  splits. Endpoint/privacy trimming changes route geometry, not activity totals.
  Older recordings without measured moving counters do not invent moving splits.
- View and share a private, route-only map offline. The bundled MapLibre style
  is neutral and makes no external tile requests. Online/cached geographic tiles
  and tile-backed MapSnapshotter captures are not configured in this candidate.
- No background-location or broad photo/video-library permission is requested.

### Remaining release gates

Physical Pixel/Samsung/Xiaomi accuracy, locked-screen gaps and battery tests;
the complete OS/device matrix; approved screenshot goldens and video performance;
online/cached tile integration; Play Console declarations and Data safety review;
workstream PRs, hosted CI and final QA approval.

## Español

- Crea tarjetas con seis diseños contextuales y cuatro proporciones usando la
  identidad oficial de OpenTraining+. Exporta PNG, incluidas capas transparentes.
- La interfaz usa Crear captura / Compartir. Un botón de engranaje muestra tamaño,
  formato, fondo, foto/video y recorte; Listo vuelve a la vista previa.
- Las actividades con GPS usan una sola acción con icono de GPS para registrar
  en vivo, sin interruptor adicional. Detener pide confirmación y termina el
  registro; cancelar lo mantiene activo. El resumen y el resultado manual son
  opcionales.
- La pantalla en vivo prioriza métricas y acciones. La configuración de capturas
  muestra opciones básicas compactas y permite abrir ajustes adicionales.
- Selecciona una foto o un video, o usa la cámara del dispositivo. Ajusta el
  recorte, zoom y posición; recorta y silencia videos. La exportación H.264/AAC
  sin conexión ofrece progreso, cancelación, un reintento a menor resolución y
  una alternativa explícita de imagen estática.
- Primero exporta y después abre el selector del sistema para compartir. Se
  conceden permisos temporales de lectura; no se suben archivos automáticamente.
- Inicia el GPS con una explicación, permiso de ubicación precisa y una
  solicitud separada de notificaciones. Activa la ubicación y espera una señal
  adecuada; usar una señal menos precisa requiere consentimiento tras 30 s.
- Pausa sin finalizar, confirma Finalizar o Descartar, deshaz el descarte durante
  10 s y bloquea los controles. La pausa automática se activa por actividad.
- Recupera registros guardados sin unir artificialmente los tramos perdidos.
  El tiempo en movimiento, las pausas manuales y automáticas y el tiempo total
  se conservan por separado.
- Revisa una actividad terminada sin crear un resultado manual ficticio. Edita
  el título, las notas o el deporte sin modificar las mediciones ni inventar PR.
- El resumen y las tarjetas usan el mismo desnivel y parciales medidos. La
  privacidad modifica la geometría, no los totales. Los registros antiguos sin
  tiempo medido en movimiento no generan parciales de movimiento ficticios.
- Consulta y comparte una ruta privada sin conexión. El estilo neutro de
  MapLibre no solicita mapas externos. Esta versión candidata no configura
  mapas geográficos en línea/en caché ni capturas MapSnapshotter con esos mapas.
- No se solicita ubicación en segundo plano ni acceso general a fotos o videos.

### Pendiente antes de publicar

Pruebas físicas de precisión, pantalla bloqueada y batería en Pixel/Samsung/Xiaomi;
matriz completa de sistemas y dispositivos; aprobación de imágenes de referencia
y rendimiento de video; integración de mapas; declaraciones de Play Console y
revisión de Seguridad de los datos; PR por área, CI y aprobación final de QA.
