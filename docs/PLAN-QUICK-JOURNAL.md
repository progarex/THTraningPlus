# Plan: Quick Journal (diario rápido de entrenamiento)

Estado: **en implementación** (rama local, sin publicar). Publicación bloqueada
hasta validación manual del usuario.

## 1. Objetivo y principios

- **Log-first.** El usuario abre un día (hoy por defecto, nunca futuro), añade
  bloques y registra lo que hizo. Sin rutinas, plantillas ni "repetir".
- **Integrado con el historial existente** (decisión del usuario, 2026-12-14):
  guardar el día escribe **un `TrainingResult` normal**. Así aparece en
  Historial (lista y calendario), Marcas personales, rachas, estadísticas
  semanales, exportación y copia/importación sin código paralelo.
- **PRs derivados del historial**, no una segunda fuente de verdad: se calculan
  en memoria a partir de los resultados (igual que `ScoreRules.isPr` y
  `PersonalBests`). No hay tabla de PRs.
- Offline, sin permisos nuevos, sin red, EN/ES/CA/IT.
- Copiar una serie **no la confirma** (regla existente de Strength sets); al
  guardar se ofrece marcar como hechas las series pendientes con datos.

## 2. Entrada en Home

- Fila de acciones: **Quick Journal** (tarjeta propia, icono `ic_quick_journal`,
  tag `home-journal`) → **Buscar entrenamiento** (`home-find`) → **Más
  herramientas** (`home-more`).
- **Nuevo entrenamiento** pasa a ser la primera herramienta dentro de Más
  herramientas (se conserva el tag `home-create`).
- Ruta `quick-journal`; cierre y Atrás vuelven a Home.

## 3. Mapeo de bloques a `WorkoutBlock` (sin cambios de modelo de resultados)

| Bloque journal | `WorkoutBlock` guardado | Resultado (`BlockResult`) |
| --- | --- | --- |
| Warm-up | `EMOM`, `COMPLETION`, `label = ExpansionWorkouts.WARM_UP`, items = filas con movimiento (puede estar vacío), `note` = texto libre | `Completion(true)`; excluido de PBs/energía por `isWarmUp` |
| Sets | `STRENGTH`, `LOAD_SETS`, `recordActualSets = true`, 1 item (reps de la 1.ª serie), `rounds` = nº series guardadas (1–20) | `LoadSets` + `performedSets` COMPLETED |
| Superset (≥2 movimientos) | **un bloque Sets por movimiento**, consecutivos, `label = "Superset N"`, `rounds` = rondas (1–20) | R series idénticas (kg, reps) COMPLETED por movimiento |
| Workout · For Time | `FOR_TIME`, `TIME`, `timeCapSec` opcional | `Time`, o `Capped` (terminado / reps) |
| Workout · AMRAP | `AMRAP`, `ROUNDS_REPS`, `durationSec`; si alguna fila no es de reps → `freeform = true` (no se rankea) | `RoundsReps` |
| Workout · EMOM | `EMOM`, `COMPLETION`, `intervalSec`, `durationSec`, `rounds = total/cada` | `Completion(true)`; notas en `note` |
| Workout · Tabata/Otro | `TABATA`, `REPS` si hay total, si no `COMPLETION`; `rounds` (8 por defecto) | `Count` o `Completion(true)` |

Filas de Workout: `Prescription(movement, reps | calories | distanceM |
durationSec, rxLoadKg = RxLoad(kg, kg))`. En resultados del journal ese peso es
**realizado**, por eso cuenta para "peso máximo".

Resultado: `id = "journal-<yyyy-MM-dd>"` (uno por día), `workout.tags =
["quick-journal"]`, nombre localizado "Quick Journal · <fecha>". Re-guardar el
día **actualiza ese mismo resultado** (`updateResultPayload`) para no romper
vínculos. Borrar el resultado en Historial borra también el lienzo del día.

## 4. Contratos (para implementación en paralelo)

### 4.1 `core/model` – `QuickJournal.kt` (`@Serializable`, `LibraryJson`)

```kotlin
enum class JournalBlockType { WARM_UP, SETS, SUPERSET, WORKOUT }
enum class JournalWodFormat { FOR_TIME, AMRAP, EMOM, TABATA_OTHER }
enum class JournalVolume { REPS, CALORIES, METRES, TIME }

data class JournalSet(val load: String = "", val reps: String = "", val done: Boolean = false)

data class JournalMovementRow(
    val movement: String? = null,
    val amount: String = "",          // reps / cal / metros / dígitos de tiempo (mmss)
    val volume: JournalVolume = JournalVolume.REPS,
    val load: String = "",            // kg o lb según JournalDay.pounds; vacío = sin carga
)

data class JournalBlock(
    val id: String,
    val type: JournalBlockType,
    val movement: String? = null,                 // SETS
    val sets: List<JournalSet> = emptyList(),     // SETS
    val rows: List<JournalMovementRow> = emptyList(), // WARM_UP, SUPERSET, WORKOUT
    val rounds: String = "",                      // SUPERSET, TABATA_OTHER
    val format: JournalWodFormat = JournalWodFormat.FOR_TIME,
    val timeCapMin: String = "",
    val durationMin: String = "",                 // AMRAP
    val everyMin: String = "",                    // EMOM
    val totalMin: String = "",                    // EMOM
    val result: String = "",   // FOR_TIME: dígitos de tiempo; AMRAP: rondas; TABATA_OTHER: reps totales; capped: reps
    val resultReps: String = "",                  // AMRAP: reps extra
    val finished: Boolean = true,                 // FOR_TIME con cap
    val notes: String = "",                       // WARM_UP texto libre; notas EMOM/otro
)

data class JournalDay(
    val date: String,                 // ISO yyyy-MM-dd
    val blocks: List<JournalBlock> = emptyList(),
    val notes: String = "",
    val pounds: Boolean = false,
    val resultId: String? = null,     // resultado guardado
    val unsavedChanges: Boolean = false,
)
```

### 4.2 `core/domain` – `QuickJournal` y `UserMovements`

```kotlin
object QuickJournal {
    const val TAG = "quick-journal"
    const val SUPERSET_LABEL = "Superset"           // label = "Superset 1", "Superset 2"…
    const val MAX_BLOCKS = 20                         // límite de intercambio
    fun resultId(date: String): String                // "journal-$date"
    fun isJournal(workout: LibraryWorkout): Boolean
    fun newBlock(type: JournalBlockType, id: String): JournalBlock
    fun addSet(block: JournalBlock): JournalBlock     // duplica kg+reps de la última serie, done = false
    fun pendingSets(day: JournalDay): Int             // series con datos sin confirmar
    fun build(day, profile: LocalProfile, movements: Map<String, CatalogMovement>,
              workoutName: String, savedAt: Long, markPendingDone: Boolean,
              today: LocalDate = LocalDate.now()): JournalBuild
    fun fromResult(result: TrainingResult): JournalDay
    fun records(results: List<TrainingResult>, excludeResultId: String?, onOrBefore: String?):
        Map<String, MovementPersonalRecord>
    fun evaluate(loadKg: Double?, reps: Int?, record: MovementPersonalRecord?): Set<JournalPrKind>
    fun loadKg(raw: String, pounds: Boolean): Double?   // admite coma decimal; vacío = null
}
data class JournalBuild(val result: TrainingResult?, val errors: Map<String, JournalError>, val dayError: JournalError?)
enum class JournalError { NO_BLOCKS, TOO_MANY_BLOCKS, FUTURE_DATE, MOVEMENT_MISSING, SET_INCOMPLETE,
    NO_COMPLETED_SET, ROUNDS_INVALID, ROWS_MISSING, ROW_INCOMPLETE, RESULT_MISSING, RESULT_INVALID,
    DURATION_MISSING, TIME_OVER_CAP }
enum class JournalPrKind { MAX_LOAD, EST_ONE_REP_MAX }
data class MovementPersonalRecord(val movement: String, val maxLoadKg: Double?, val maxLoadDate: String?,
    val bestOneRepMaxKg: Double?, val bestOneRepMaxDate: String?)

object UserMovements {
    const val PREFIX = "user-"
    enum class Kind { WEIGHT, BODYWEIGHT, CALORIES, DISTANCE, TIME }
    fun create(name: String, kind: Kind, existingKeys: Set<String>): CatalogMovement
    fun findExisting(name: String, movements: Collection<CatalogMovement>): CatalogMovement?
}
```

Reglas de PR: fuentes = series reales completadas (no calentamiento, carga > 0)
de cualquier resultado, `PerformedScore.Load` de bloques de un solo
movimiento, y filas con carga de resultados **del journal**. Se excluyen
resultados de Health Connect, bloques de calentamiento y bloques con
modificaciones. 1RM estimado = `StrengthSets.oneRepMax` (Epley, 2–10 reps; 1
rep = real). Badge solo si **existe marca previa** y se supera estrictamente.

### 4.3 `core/database`

- Tabla `journal_days(date TEXT PK, payload TEXT, updatedAt INTEGER, resultId TEXT NULL)`
  + índice en `resultId`; `JournalDao`: `observe(date): Flow<JournalDayRow?>`,
  `day(date)`, `upsert(row)`, `delete(date)`, `deleteForResult(resultId)`.
- Versión **16**, `MIGRATION_15_16`, schema `16.json` exportado y test 15→16.
- Movimientos de usuario en `library_movements` (clave `user-…`); se incluyen
  en la copia de seguridad (campo nuevo opcional) y se insertan si faltan al
  importar. "Borrar todos los datos locales" los elimina (`clearAllTables`).

### 4.4 `feature/workouts`

- `QuickJournalViewModel` (UDF, `StateFlow<QuickJournalState>`, `onEvent`),
  autosave del lienzo (debounce) en `journal_days`.
- `QuickJournalScreen(library: LibraryState, createMovement: (String, UserMovements.Kind) -> CatalogMovement?, onClose: () -> Unit, initialDate: String? = null)`.
- Componentes: `BlockTypeBottomSheet`, `WarmUpBlockCard`,
  `StrengthSetBlockCard`, `SupersetBlockCard`, `MetconWorkoutBlockCard`,
  `MovementPickerSheet` (buscar + crear), `JournalNumberField` (selecciona todo
  al enfocar, teclado `Decimal`/`Number`), `PrBadge`.
- Textos en `journal_strings.xml` (values, -es, -ca, -it) con test de paridad.
- Historial: los resultados del journal no muestran "Registrar de nuevo";
  muestran "Abrir en Quick Journal".

## 5. Criterios de aceptación

1. Ejemplo real: Back Squat 3×5 @120 kg, Push Press 3×5 @80 kg y For Time
   (cap 20 min: Rowing 100 cal, Box Jump 90, Burpees 80; resultado 15:00) se
   registra y guarda sin pantallas intermedias; el resultado aparece en
   Historial con 3 bloques y la serie duplicada repite 120×5.
2. Con una marca previa de Back Squat 110×5, registrar 120×5 muestra "PR".
3. Sin marca previa no se muestra "PR".
4. Las series duplicadas quedan pendientes; al guardar se pregunta si marcarlas
   como hechas.
5. Re-guardar el día actualiza el mismo resultado (sin duplicados).
6. Cerrar y reabrir la app conserva el lienzo sin guardar.
7. Un movimiento creado al vuelo aparece en el buscador, sobrevive reinicios y
   viaja en la copia de seguridad.
8. Fechas futuras no se pueden seleccionar ni guardar.
9. EN/ES/CA/IT sin claves faltantes; teclado numérico/decimal en cargas y reps.

## 6. Verificación

Publicado en 1.5.4 (código 15); detalle en
[release-notes-1.5.4.md](releases/release-notes-1.5.4.md).

- Tests JVM de todos los módulos, lint (debug y release), ktlint y detekt: OK.
- Emulador API 36: los 4 escenarios de `QuickJournalUiTest` pasan (criterios
  1–5). Suite de base de datos 47/48 y suite de app 126/130; los fallos
  restantes son previos (fallan igual en 1.5.3) o intermitentes que pasan al
  repetirlos solos.
- Revisión aplicada: deshacer respeta la fecha y no se pierde al repetirse, el
  aviso de guardado se muestra completo, el selector de movimiento se abre al
  añadir bloque o fila, cambiar de unidad limpia la cantidad, los WOD del
  journal no cuentan como PR, los movimientos de usuario viajan también en
  resultados y entrenamientos compartidos, y un día guardado se reabre en lb
  si es la unidad del usuario.
