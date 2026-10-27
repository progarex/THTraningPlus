# Plan — Offline-only build, Programs, Export/Import, AI-agent readiness

Source brief: [`assets/OpenTraining_Offline_Programs_AI_Prompt.md`](../assets/OpenTraining_Offline_Programs_AI_Prompt.md).
Design tokens and rules: [`assets/README.md`](../assets/README.md), [`assets/HOME_SCREEN_BUILD.md`](../assets/HOME_SCREEN_BUILD.md), [`assets/BODY_MAP.md`](../assets/BODY_MAP.md).

## 1. Exploration findings

### Stack
- Kotlin 2.1.20, AGP 8.9.2, KSP 2.1.20-1.0.32 (KSP1), Compose BOM 2025.04.01, `compileSdk`/`targetSdk` 36, `minSdk` 26.
- Modules: `app`, `core/{database,datastore,designsystem,domain,model,network,sync,testing}`, `feature/{community,competition,gps,history,profile,records,session,share,workouts}`, `build-logic` convention plugins.
- DI: `@HiltAndroidApp` / `@AndroidEntryPoint` only; ViewModels are `AndroidViewModel`s that call `JournalDatabase.open(application)` directly. No Hilt modules.
- Serialization: `kotlinx.serialization` (`LibraryJson`, strict `ignoreUnknownKeys = false`). `org.json` is also on the classpath.
- Localisation: inline `wording(spanish, en, es)` / `if (spanish)`; locale comes from `AppPreferences.locale`.

### Navigation and UI
- No Navigation Compose. `OpenTrainingApp.kt` holds `var route by rememberSaveable { mutableStateOf("home") }` and composes screens conditionally. `BackHandler` per route.
- Bottom bar: Material 3 `NavigationBar` with Home · Library · Results · Settings (+ Clubs when the online club status is visible). Icons `ic_nav_*` from the design handoff; tags `nav-*`.
- Settings is inline in `OpenTrainingApp.kt`; sub-screens (Help & FAQ) are routes. Shared components: `OpenTrainingHeader` (logo + "On device" chip, `ic_on_device`), `OpenTrainingSheet` (bottom sheet with ✕), `OpenTrainingCard`, `homeDesignColors`, `homeTypography()`.
- Home is a `LazyColumn`: greeting → Track live → quick actions → More tools → (Clubs CTA) → Last workout → stats.

### Persistence
- `JournalDatabase` (Room 2.7.1) **version 10**, schemas exported to `core/database/schemas`.
- **There are no migrations.** The builder uses `.fallbackToDestructiveMigration(dropAllTables = true)`, so any version bump without a migration wipes every journal. Programs therefore must ship with a real `MIGRATION_10_11`. The destructive fallback stays only for unknown older/newer versions.
- Library: `library_workouts(id, payload JSON LibraryWorkout, searchText, hidden)`, `library_movements`, `library_metadata`. Seeded from `assets/opentraining_workout_library.json` plus an expansion catalogue (`BundledLibrary`).
- User workouts: `custom_workouts(id, payload)`; validated by `TrackingRules.validateCustom` against the movement catalogue keys.
- No delete for library or custom workouts exists today.
- Results: `training_results(id UUID, payload JSON TrainingResult, localDate, workoutId, …)`. `TrainingResult` embeds a full `LibraryWorkout` snapshot. Saved by `LibraryViewModel.saveResult()` from the active `LogDraft`.
- Settings: singleton `app_settings` row with JSON `AppPreferences`. Profile: `local_profile`.
- Existing export: `LocalDataExporter` (profile + results + tracks) through `CreateDocument("application/json")`. No import exists.

### Workout domain (this is what the brief's generic fields map to)

| Brief field | Real model |
|---|---|
| `type` | `WorkoutBlock.format: WorkoutFormat` (`FOR_TIME, AMRAP, EMOM, INTERVALS, TABATA, STRENGTH, MAX_REPS, DEATH_BY, ENDURANCE`) |
| `scoreType` | `WorkoutBlock.scoreType: ScoreType` (13 values) |
| `movements[]` | `WorkoutBlock.items: List<Prescription>` with `movement` = catalogue key |
| `divisions` | `Division { RX, SCALED, RX_PLUS }` (chosen when logging) |
| `muscles` | Derived from movements by `MovementMuscles` (not stored) |
| `timeCapSeconds` | `WorkoutBlock.timeCapSec` |
| free text only | `WorkoutBlock.freeform = true` (scanned quick-log blocks) |

Workouts can have several blocks. The exchange format exposes blocks, not a flat movement list.

### Online surface (everything that touches the network)

| Area | Files | Network |
|---|---|---|
| Account login/session | `feature/workouts/.../PasswordAccount.kt`, `AccountTokenStore.kt`, `OnlineAccountScreen.kt`, `OnlineApiConfig.kt` | `HttpURLConnection` |
| Clubs, club WODs, logos, membership, status | `ClubsViewModel.kt`, `ClubsScreen.kt`, `ClubComponents.kt`, `ClubMembership.kt`, `ClubWods.kt`, `ClubStatus.kt`, `PublicClub*.kt` | `HttpURLConnection`, `ConnectivityManager` |
| Route basemap | `feature/share/.../RouteBasemap.kt` (`HttpTileFetcher`, OSM tiles, opt-in toggle in Activity summary) | `HttpURLConnection` |
| Build config | `feature/workouts/build.gradle.kts` `APP_API_BASE_URL`, `APP_API_KEY`, `REQUIRE_ONLINE_RELEASE` | — |
| Manifest | `app`: `INTERNET`, `ACCESS_NETWORK_STATE`; `feature/workouts`: `ACCESS_NETWORK_STATE`; MapLibre dependency (`feature/gps`, unused in code) also merges network permissions | — |
| `core/network`, `core/sync` | Not depended on by any module | none at runtime |

- UI entry points: bottom-nav **Clubs**, Settings rows `settings-online-account` and `settings-clubs`, Home "Discover clubs" CTA, routes `clubs`/`online-account`, the "Clubs · Online" header variant, and the basemap toggle in the Activity summary.
- WorkManager jobs (`SessionBackfill`, `TrackingMaintenance`, `StudioFiles`) are local only.
- No Firebase, analytics, crash reporting or push.

## 2. Decisions

1. **Scope of "online" (product-owner steer, 25 Oct 2026)**: only the **clubs / online-account web connection** is disabled. Maps (OSM route basemap), GPS, sharing and everything else stay as they are, so the `INTERNET` permission stays.
2. **Build-time flag instead of product flavors**: because no permission is removed, flavors would only rename every Gradle task (`assembleOfflineDebug`, CI, release) without benefit. Instead a new tiny `core/featureflags` module exposes `FeatureFlags.ONLINE_ENABLED` from a `BuildConfig` field driven by the Gradle property `trainingplus.online` (default `false`; `-Ptrainingplus.online=true` rebuilds the online variant). It cannot change at runtime.
3. **Gating, not hiding**: with the flag off, the Clubs/online-account routes, bottom-nav Clubs, Settings rows (`settings-online-account`, `settings-clubs`), Home "Discover clubs" CTA, the "Clubs · Online" header variant, `ClubsViewModel` network callback / status refresh / account session refresh are never composed, constructed or scheduled. Online code stays compiled and gets a KDoc marker.
4. **Library workout deletion** (none exists today): when it is added, it will be a **soft delete** (`hidden = 1` / custom row kept) so program references always resolve. A program session whose workout is missing shows "Workout unavailable" and is skipped in Today's workout.
5. **Programs reference workouts by id** (library `id` or `custom_workouts.id`). Workouts created for a program (builder, seed, import) are stored as custom workouts with tag `program:<programId>`. Built-in program workouts are seeded the same way, marked built-in.
6. **Program/session context for logging**: `LogDraft` gains optional `programContext {enrollmentId, programSessionId}`. `saveResult()` writes the result and the `SessionCompletion` in the same transaction.
7. **Room v11** adds `programs`, `program_sessions`, `enrollments`, `session_completions`, `import_batches` (for 24-h undo) and `inbox_proposals` (for AppFunctions). `MIGRATION_10_11` creates them, with a `MigrationTestHelper` test.
8. **Exchange format** `format: "opentraining"`, `schemaVersion: 1`, JSON Schema at `app/src/main/assets/schema/opentraining.schema.json`. Movements may be given as a catalogue `movement` key **or** a free `name`. Names are resolved against English/Spanish catalogue names and aliases. If any movement cannot be resolved, that block is imported as a **freeform** block (text kept in the description), so AI output never fails just because of naming.
9. **Built-in programs** are JSON files in `app/src/main/assets/programs/`, loaded through the same import pipeline (source `BUILT_IN`, `reviewed: false`). 7 required plus 20+ more, listed in `docs/programs-content-review.md`.

## 3. Phases

### Phase 1 — Disable clubs / online account
- `core/featureflags` (`FeatureFlags.ONLINE_ENABLED`, `APP_FUNCTIONS_ENABLED`) driven by Gradle properties; gate the club/account entry points (above); the header always shows the On device chip; remove account/club copy from Help & FAQ and empty states when the flag is off.
- Tests: unit `FeatureFlags.ONLINE_ENABLED == false` by default; UI test that `nav-clubs`, `settings-online-account`, `settings-clubs` are absent; a build with `-Ptrainingplus.online=true` still compiles.
- Docs: `docs/online-feature.md`.

### Phase 2 — Programs
- Model (`core/model/Programs.kt`), pure rules (`core/domain/ProgramSchedule.kt`: completion %, next session, today's workout incl. behind/ahead/rest/completed/paused, suggested day), Room entities/DAO + `MIGRATION_10_11`.
- `ProgramsViewModel`; screens: Programs tab (Following, Browse with discipline chips, My programs, Create), Program detail (weeks, session states, Start with date/day picker, overflow sheet: Pause, Restart, Make primary, Edit/Copy, Export, Leave), Builder (step 1 meta + steppers; step 2 weeks × sessions grid with Add from library/Create new/Rest/notes/day/reorder/copy/clear week; draft save; empty-slot warning), Home "Today's workout" card.
- 5-tab nav with new `ic_nav_programs` vector.
- Seed programs (27+) and missing workouts.
- Tests: schedule unit tests, migration test, Programs tab + builder Compose tests, start → log → % instrumented test.

### Phase 3 — Export / Import
- `core/domain` exchange: envelope models, `ExchangeValidator` (schema + domain limits, sanitising), `LenientJsonExtractor`, `ImportPlanner` (counts, conflicts, errors), `ImportApplier` (single transaction, batch tracking, undo).
- Settings › Data screen: Full backup (`.otjson`), Results (`.otjson` + CSV), Import file, Paste, Undo last import (24 h), Create with AI. Share workout/program from detail via `FileProvider` + `ACTION_SEND`.
- `MainActivity` intent filters: `ACTION_VIEW` (`.otjson`, `application/json`), `ACTION_SEND` (`text/plain`, `application/json`), `opentraining://import?d=`.
- Import preview screen (labelled "From another app" for intents/paste) with per-conflict Skip / Copy / Replace and "Include results".
- Tests: round-trip export → wipe → import (instrumented), invalid inputs (malformed, wrong types, dangling ids, 10 000 items, 6 MB) with no partial writes, CSV, extractor.

### Phase 4 — AI readiness
- Layer 1 (ship): "Create with AI" screen with Copy AI instructions (`assets/ai/instructions.md` with runtime placeholders, optional list of existing workouts/movement keys), Paste, illustrated steps; reuses Phase 3 preview. Safety limits enforced in the validator.
- Layer 2 (flagged): see the open question below. Inbox / pending-review list for agent proposals + `AppFunctionsFacade` (pure Kotlin: `searchLibrary`, `getTodaysWorkout`, `listPrograms`, `proposeWorkout`, `proposeProgram`) reusing the validators.
- Docs: `docs/ai-integration.md`.

## 5. Approval record (25 Oct 2026)
- Plan approved with the pragmatic defaults (product owner unavailable): clubs-only online gate, build-time flag instead of flavors.
- **AppFunctions**: Layer 2 is prepared as a pure-Kotlin facade + Inbox behind `FeatureFlags.APP_FUNCTIONS_ENABLED = false`. The `androidx.appfunctions` dependency is deferred to a dedicated toolchain-upgrade change (Kotlin 2.4 / KSP2 / AGP 9).
- No commits are made as part of this work unless requested.
- Built-in programs: 7 required + 20 additional.

## 6. Implementation status

| Phase | Status | Where |
| --- | --- | --- |
| 1 — Clubs/online gate | Done | `core/featureflags`, `docs/online-feature.md`, `OfflineModeUiTest` |
| 2 — Programs | Done | `core/model/Programs.kt`, `core/domain/ProgramSchedule.kt`, `ProgramTables.kt`, `MIGRATION_10_11`, `ProgramsScreen.kt`, `ProgramsViewModel.kt`, 27 seed files in `assets/programs/`, `docs/programs-content-review.md` |
| 3 — Export/Import | Done | `Exchange.kt`, `ImportPlanner.kt`, `ResultsCsv.kt`, `ExchangeLink.kt`, `ExchangeStore.kt`, `ExchangeViewModel.kt`, `DataScreens.kt` (Data & sharing, import preview), `MainActivity` VIEW/SEND/`opentraining://import` intents, `assets/schema/opentraining.schema.json`, "Imported" chip |
| 4 — AI readiness | Layer 1 done; Layer 2 prepared | `assets/ai/instructions.md`, `AiInstructions.kt`, `AiScreens.kt` (Create with AI, Inbox), `AgentFacade.kt`, `docs/ai-integration.md`. The `androidx.appfunctions` wrapper waits for the toolchain upgrade (see §4). |

Implementation notes that differ from the plan wording:
- The validator, extractor and applier live in `ExchangeText`/`ExchangeConverter` (`Exchange.kt`), `ImportPlanner` and `ExchangeStore` rather than separate classes.
- The planner only carries profile and settings when *Include results* is on (they belong to backups).
- Imports apply in one Room transaction; deleting an opened Inbox proposal happens right after a successful import.
- Help & FAQ has entries for Programs, Data & sharing, Create with AI, undoing an import and AI safety.
## 4. Risks and open questions
- **AppFunctions toolchain**: `androidx.appfunctions:1.0.0-beta01` (21 Oct 2026) is published alongside a sample built with AGP 9.3, Kotlin 2.4 and KSP 2.3. This project is on AGP 8.9.2 / Kotlin 2.1.20 / KSP1, so adding the dependency very likely requires a major toolchain upgrade (Kotlin, KSP2, AGP, Compose compiler, Hilt) across all modules.
- The brief's acceptance item "no `INTERNET` permission" is intentionally not applied: the route basemap needs the network (product-owner steer).
- Seeded program content is not coach-reviewed (`reviewed: false` + review doc).
- The work tree already has ~210 uncommitted changes from earlier requests; this work will add to them unless committed first.
