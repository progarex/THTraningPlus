# Offline dashboard sprint

## Android Lead / Architect

The implementation plan and decisions were recorded before implementation in
[ADR 0010](../adr/0010-dashboard-search-sharing-calendar.md); the QA acceptance
matrix was recorded in [the test plan](../qa/dashboard-sprint.md).

The current new-only tree had no share renderer or Azure/session API. This
delivery adds a renderer rather than restoring deleted legacy workflows.
The supplied seed is unchanged: 30 Girls, 43 Heroes and 135 workouts total.

## Release notes — English

- Share completed results from the saved result/list, session detail, Home's
  last workout and calendar day sheet using one shared action. Select a preset
  and aspect ratio, preview and export a PNG through Android's chooser offline.
  All 13 score types and multi-block strength totals use shared formatting.
- Sharing GPS routes is opt-in; endpoint trimming and persisted geographic
  privacy zones apply before rendering, including thumbnails. New recordings
  retain reliable altitude samples; measured ascent requires sufficient
  continuous coverage. Unmeasured elevation is unavailable, never invented.
- Category chips apply instantly with an empty query. Search combines category,
  score/duration, logged/PR filters and sort; text is debounced by 150 ms.
  Query/filter/selection/scroll state is saved for restoration. Search deep links
  use `opentraining://search?category=GIRL`.
- Home shows the latest completed result and local weekly/rolling aggregates:
  sessions, active days, known training time, distance and historical PRs,
  fair prior-period deltas, distance breakdown and ghost/current daily bars.
- Results adds a locale-ordered month calendar, counts/PR markers, bounded month
  navigation and a chronological day sheet. History and dashboard update from
  Room flows.
- Schema 7 preserves existing results, profile, drafts and GPS routes. An
  idempotent WorkManager backfill indexes date/zone and performed-work facts;
  saves/deletes rebuild derived PR facts transactionally.
- Debug Settings provides an idempotent deterministic 2,000-result QA dataset.
  It adds clearly prefixed results; it never replaces an athlete's existing data.

## Notas de versión — Español

- Comparte resultados desde la lista y el resultado guardado, el detalle,
  el último entrenamiento y la hoja diaria del calendario. Elige estilo y
  proporción, previsualiza y exporta una imagen PNG sin conexión.
- Las rutas GPS se comparten solo al activarlo; se ocultan los extremos y las
  zonas geográficas privadas guardadas. El ascenso solo se muestra con
  suficientes muestras fiables; sin ellas se indica como no disponible.
- Las categorías filtran inmediatamente sin escribir. Se combinan con búsqueda
  bilingüe, duración, tipo de resultado, registros propios y PR. Se conservan
  los filtros, la búsqueda y la posición al volver.
- Inicio muestra el último entrenamiento y estadísticas semanales o móviles
  calculadas desde Room, con comparación equivalente y desglose de distancia.
- Resultados incluye calendario mensual, cantidades y marcas de PR, navegación
  entre meses y sesiones diarias en orden cronológico.
- La migración conserva los datos existentes y fija fecha/zona histórica.
  Los datos QA solo están disponibles en compilaciones de depuración.

## Full-stack Engineer: compatibility and data limits

See [the additive session DTO contract](../api/session-dto.md). No network or
server-side aggregate dependency has been added.

- Old manual results have a selected training date but no measured start/end
  time. Keep that historical date; flag derived metadata rather than inventing
  a session start. Unknown duration is excluded with an explicit UI notice.
- New GPS recordings freeze their start zone and finish timestamp. A recording
  crossing midnight remains on its start day after timezone changes.
- Distance uses actual scored work. GPS replaces its corresponding block's
  measured distance once; distinct non-GPS distance blocks remain included.
  Where partial reps cannot identify completed distance, do not guess.
- The source lacks equipment metadata. The filter exposes "Not specified";
  the unapproved equipment mapping is intentionally not applied.

## QA Lead: acceptance gate

See the [validation/sign-off report](../qa/dashboard-sprint-report.md) for
executed checks, measured coverage and outstanding acceptance criteria.
The sprint is **not signed off for release**.

Outstanding release-wide gates that local implementation cannot imply:

- Full small-phone/tablet/foldable and API 30/34 physical-device matrix.
- TalkBack exploratory sessions and 45-minute exploratory charters.
- Hosted CI, CI coverage publication and reviewed feature PRs.
- Measured mid-range share/filter latency and >55 fps calendar benchmark.
- Roborazzi/Paparazzi golden comparisons: current device screenshots are
  captured for visual inspection, not asserted against approved golden images.
- Representative hardware latency/frame measurements remain distinct from
  successful builds. Actual search task restoration after process death and
  the GIRL deep link were verified separately on API 35.
- GPS time is active recording time, not motion-classified moving time.

Compatibility limits are not defects to conceal: older GPS routes contain no
altitude samples, so their ascent remains unavailable. There is no existing
Azure Functions deployment in this repository; the additive OpenAPI contract is
schema-only, not a deployed or remotely tested endpoint. Equipment metadata
remains unknown until its mapping is approved.
