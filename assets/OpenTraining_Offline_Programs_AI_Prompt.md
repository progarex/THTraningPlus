# Prompt: OpenTraining+ — go fully offline, add Programs, add export/import, and make the app AI-agent-ready

> Paste everything below this line into your coding agent (Claude Code, Cursor, Copilot agent, etc.) from the root of the OpenTraining+ Android repository. Attach or place the design handoff folder (`OpenTraining_Android_Handoff/`) in the repo so the agent can read it.

---

## Role and context

You are a senior Android engineer working on **OpenTraining+**, a workout tracking app (Kotlin, Jetpack Compose — confirm by inspecting the repo). The app is moving to an **offline-only** model: no servers, no accounts, all data stays on the device. A design refresh is in progress; its tokens, icons and specs are in  `README.md`, `HOME_SCREEN_BUILD.md`, `BODY_MAP.md`. Every new screen must use those tokens (colours, type, spacing, icons) and match that style.

There are four workstreams:

1. **Disable the online feature** — hidden and switched off, but the code is preserved for possible future use.
2. **Programs** — a new feature to follow multi-week training programs (built-in and user-made), reusing the existing workout library.
3. **Export / Import** — since there is no server, users move data in and out through files.
4. **AI-agent readiness** — no AI inside the app; instead, a documented, safe way for any AI chat app on the phone (ChatGPT, Claude, Gemini, etc.) to create workouts and programs that the user then imports.

## Ground rules

- **Start by exploring, not coding.** Map the architecture (modules, DI, navigation, persistence — Room/DataStore/other, how workouts and results are modelled, where network code lives). Write your findings and a phased plan to `docs/plan-offline-programs.md`.
- Work in **phases** (one per workstream, in the order above). Each phase: small. Summarise what changed at the end of each phase.
- Do **not** delete online code. Do not break existing data: every schema change needs a Room migration with a migration test.
- No new network dependencies. No analytics, crash reporting or telemetry that calls out.
- Follow existing code conventions. Ask before adding any third-party library (prefer Jetpack/Kotlin libraries already in use, e.g. `kotlinx.serialization`).
- Accessibility: 48dp touch targets, content descriptions on icon-only buttons, works at 200% font scale, light + dark mode.

---

## Phase 1 — Disable and hide the online feature (preserve the code)

**Goal:** the shipped app makes zero network calls and shows no trace of online features, while all online code still compiles and can be re-enabled with one switch.

1. Find everything online-related: sync, accounts/login, leaderboards/sharing to server, remote config, API clients, Retrofit/OkHttp/Ktor/Firebase usage, background sync workers, push notifications, and UI entry points (e.g. the "Local only" label, account settings, sync toggles).
2. Introduce a single source of truth for feature flags, e.g. `core/featureflags/FeatureFlags.kt`:
   ```kotlin
   object FeatureFlags {
       /** Online features (sync, accounts, remote APIs). Off for the offline build. */
       val ONLINE_ENABLED: Boolean = BuildConfig.ONLINE_ENABLED
   }
   ```
   Drive it from Gradle so it can't be flipped at runtime by accident. Preferred approach: product flavors `offline` (default, release) and `online` (kept for the future):
   - `buildConfigField("boolean", "ONLINE_ENABLED", "false")` in `offline`, `"true"` in `online`.
   - Move the `INTERNET` / `ACCESS_NETWORK_STATE` permissions and any network-only components (services, receivers, workers, Firebase init providers) from `src/main/AndroidManifest.xml` into `src/online/AndroidManifest.xml`, so the offline APK does not even request network access.
   - If flavors are too disruptive for this codebase, explain why in the plan and propose an alternative (flag + `tools:node="remove"` in the manifest).
3. Gate every entry point: navigation routes, menu items, settings rows, home cards, background work scheduling (`WorkManager` enqueues), app-start initialisers. When the flag is off they must not be composed, scheduled or initialised — not just hidden.
4. Keep online code compiling in both flavors. Mark online-only classes/packages with a short KDoc: `// Online feature — disabled in offline flavor. See FeatureFlags.ONLINE_ENABLED.`
5. Replace the "Local only" header label with the "On device" chip from the design (`ic_on_device`).
6. Clean up anything the user would see that implies an account or cloud (copy, empty states, onboarding screens).

**Acceptance**
- `offline` release build: no `INTERNET` permission in the merged manifest (verify with `aapt dump permissions` or the merged-manifest report); no online UI anywhere; app works in airplane mode end-to-end.
- `online` build still compiles.
- Unit test asserting `FeatureFlags.ONLINE_ENABLED == false` for the offline flavor; UI test that the online settings/menu entries are absent.
- `docs/online-feature.md` explains how to re-enable it.

---

## Phase 2 — Programs

### 2.1 Concepts

- **Program**: a multi-week plan for a goal, e.g. "First 5K". Has a discipline, duration in weeks, sessions per week, and an ordered grid of sessions.
- **Program session**: one slot (week N, session M) that points to a **workout from the existing library** (by id). Optional notes ("easy pace", "test day"). A slot can also be a rest/recovery note.
- **Enrollment**: the user started a program on a date. Tracks which sessions are done (linked to the actual logged result) and the completion percentage.
- Programs **reuse the workout library**. Never copy workout content into a program; reference it. When a program needs a workout that doesn't exist, create it in the library (tagged with the program) and reference it.

### 2.2 Data model (Room — adapt names to the codebase)

```kotlin
@Entity data class ProgramEntity(
    @PrimaryKey val id: String,            // UUID
    val name: String,
    val description: String,
    val discipline: Discipline,            // RUNNING, GYMNASTICS, HYROX, STRENGTH, HYBRID, OTHER
    val level: Level,                      // BEGINNER, INTERMEDIATE, ADVANCED
    val weeks: Int,                        // 1..52
    val sessionsPerWeek: Int,              // 1..7
    val source: Source,                    // BUILT_IN, USER, IMPORTED
    val createdAt: Instant, val updatedAt: Instant,
)

@Entity data class ProgramSessionEntity(
    @PrimaryKey val id: String,
    val programId: String,
    val week: Int,                         // 1-based
    val index: Int,                        // 1-based within the week
    val workoutId: String?,                // null = rest / note-only slot
    val title: String?,                    // optional override, e.g. "Long run"
    val notes: String?,
    val suggestedDayOfWeek: DayOfWeek?,    // optional
)

@Entity data class EnrollmentEntity(
    @PrimaryKey val id: String,
    val programId: String,
    val startDate: LocalDate,
    val status: EnrollmentStatus,          // ACTIVE, PAUSED, COMPLETED, ABANDONED
    val isPrimary: Boolean,                // the one shown on Home
)

@Entity data class SessionCompletionEntity(
    @PrimaryKey val id: String,
    val enrollmentId: String,
    val programSessionId: String,
    val resultId: String?,                 // link to the existing result/log entity
    val completedAt: Instant,
    val skipped: Boolean = false,
)
```

- Deleting a library workout that a program uses: block with a dialog listing the programs, or soft-delete (keep it resolvable). Choose one and document it.
- Editing a program that has an active enrollment: allowed; completions are keyed by `programSessionId`, so they survive. Removing a completed slot asks for confirmation.

### 2.3 Rules

- **Completion %** = completed (not skipped) sessions ÷ total non-rest sessions, rounded down. Show as a ring/bar and "12 of 18 sessions".
- **Today's workout** (sequential with a schedule hint):
  - The *next* session = the first incomplete, non-rest session in week/index order.
  - Planned week for today = `(today − startDate) / 7 + 1`.
  - If the next session is in the current or an earlier planned week → show it as **Today's workout** (with "Behind schedule" if earlier).
  - If it's ahead of schedule and this week's sessions are done → show "Rest day · Next: <session> on <day>".
  - If `suggestedDayOfWeek` is set, prefer the session matching today's day.
  - Logging any result started from a program session marks that session complete automatically. Users can also mark complete / skip manually.
- Multiple active enrollments are allowed; exactly one is **primary** (shown on Home). Starting a second program asks whether to make it primary.
- When all sessions are done → status COMPLETED, celebration state, offer "Restart" or "Find next program".

### 2.4 Screens (use the design tokens and components from the handoff)

1. **Bottom navigation** becomes 5 tabs: Home · **Programs** · Library · Results · Settings. New icon `ic_nav_programs`, same style as the set (24dp viewport, 2dp stroke, round caps). Suggested path data:
   `M4 6l1.5 1.5L8 5M4 12l1.5 1.5L8 11M4 18l1.5 1.5L8 17M11 6.5h9M11 12.5h9M11 18.5h9`
2. **Programs tab**
   - "Following" section: cards for each active enrollment — name, discipline chip, "Week 3 of 6", completion ring/%, next session, "Continue" button. Primary one badged.
   - "Browse" section: built-in programs grouped by discipline (Running, Gymnastics, HYROX…) with filter chips; "My programs" (user-made and imported).
   - FAB / top action: "Create program".
3. **Program detail**
   - Header: name, discipline, level, weeks × sessions/week, description, completion % (if enrolled).
   - Week-by-week plan: collapsible week sections; each session row shows workout name, type icon, duration/estimate, suggested day, and state (done ✓ / next / upcoming / skipped).
   - Primary button: **Start program** (date picker defaulting to today, option to set suggested days) or **Continue**. Overflow: Pause, Restart, Make primary, Edit (copy if built-in), Export, Leave program.
4. **Home**: when there's a primary enrollment, insert a **Today's workout** card directly under the greeting, above Track live:
   - Program name + "Week 2 · Session 3", workout title, short description/duration, completion progress bar, primary button "Start workout" (opens the existing workout flow with the session context), secondary "View plan".
   - Rest-day and behind-schedule variants as defined above. No enrollment → card hidden (optionally a small "Find a program" tile).
5. **Program builder** (create / edit / duplicate)
   - Step 1: name, discipline, level, description, **duration (weeks)** and **sessions per week** (steppers).
   - Step 2: grid of weeks × sessions. Each empty slot: "Add from library" (searchable picker over the existing library with filters) or "Create new workout" (opens the existing workout editor; on save, returns and fills the slot). Slots support notes, rest marker, suggested day, reorder (drag), "Copy week to…", "Clear week".
   - Validation: warn about empty slots before saving; allow saving as draft.
   - Built-in programs are read-only — "Edit" creates a user copy.

### 2.5 Built-in programs (seed data)

Ship these as JSON in `assets/programs/` using the same import format as Phase 3 (so the seeding path is the import path). Write sensible, progressive sessions; create any missing workouts in the library tagged `program:<id>`. Mark all seeded content with `"reviewed": false` in metadata and list them in `docs/programs-content-review.md` so a qualified coach can review before release. Include a general safety note in each description (warm up, stop if pain, consult a professional if unsure).

| Program | Discipline | Weeks × sessions | Notes |
|---|---|---|---|
| Your first 5K | Running | 6 × 3 | Run/walk intervals → continuous 5K |
| Your first 10K | Running | 8 × 3 | Assumes 5K base |
| Your first marathon | Running | 18 × 4 | Long run progression, taper |
| Your first muscle-up (bar) | Gymnastics | 8 × 3 | Pull strength, explosive pull, transition drills |
| Your first ring muscle-up | Gymnastics | 8 × 3 | False grip, ring dips, transitions |
| Prepare your first HYROX | HYROX | 8 × 4 | Running + 8 stations, compromised running |
| Improve your HYROX time | HYROX | 10 × 4 | Pacing, station efficiency, race simulation |

Find at least 20 more popular programs not already listed and create them

Durations are defaults, not hard-coded — the model supports any 1–52 weeks.

**Acceptance**
- Start a built-in program → Home shows Today's workout → logging it marks the session done → % updates.
- Create a 4-week × 3-session program mixing library workouts and a newly created workout; start it; it behaves identically to built-ins.
- Unit tests for completion %, next-session and today's-workout logic (on-schedule, behind, ahead/rest day, completed, paused). Room migration test. Compose UI tests for the Programs tab and builder happy path.

---

## Phase 3 — Export and import (offline data portability)

### 3.1 File format

One versioned JSON envelope for everything (also used for seeding and AI imports):

```json
{
  "format": "opentraining",
  "schemaVersion": 1,
  "exportedAt": "2026-10-25T10:00:00Z",
  "app": { "id": "com.opentraining", "version": "x.y.z" },
  "contents": {
    "workouts": [ /* Workout objects */ ],
    "programs": [ /* Program objects with sessions referencing workout ids */ ],
    "results":  [ /* Result objects — exports only by default */ ]
  }
}
```

- Write a JSON Schema at `app/src/main/assets/schema/opentraining.schema.json` (draft 2020-12) covering every object, field types, enums, required fields, min/max values and string length limits. This schema is the contract for backups, sharing and AI agents.
- Ids are UUID strings. Cross-references (program session → workout) use ids within the same file or existing library ids.
- File extension `.otjson` (MIME `application/json`), plus plain `.json` accepted.

### 3.2 Export (Settings › Data › Export)

Use the Storage Access Framework (`ActivityResultContracts.CreateDocument`) — no storage permissions.
- **Full backup**: workouts, programs, enrollments, completions, results, settings → `.otjson` (optionally zipped if large).
- **Results only**: `.otjson` and **CSV** (one row per result: date, workout, score type, score, division, duration, distance, notes, program/session if any).
- **Share a workout / program**: from the detail screens → Android share sheet (`ACTION_SEND`, file via `FileProvider`).

### 3.3 Import (Settings › Data › Import, plus "Open with OpenTraining+")

- Entry points: SAF `OpenDocument`; `ACTION_VIEW` intent filter for `.otjson`/`application/json`; `ACTION_SEND` intent filter for `text/plain` and `application/json` (so other apps can **share** content to OpenTraining+); paste from clipboard.
- Pipeline: read (max 5 MB) → parse → validate against the schema and domain rules → **Import preview screen** → user confirms → single Room transaction.
- Preview shows counts and lists: new workouts, new programs, conflicts (same id or same name), and errors with human-readable messages. Per-conflict choice: Skip / Import as copy / Replace (Replace not allowed for built-ins).
- Results are **not** imported unless the user ticks "Include results" (they're for restoring backups).
- Imported items get `source = IMPORTED` and an "Imported" badge; a single "Undo last import" action is available for 24h (track inserted ids).
- `schemaVersion` higher than supported → friendly error. Lower → run migrators.

**Acceptance**
- Round-trip test: export full backup → wipe → import → identical data (instrumented test).
- Invalid files (malformed JSON, wrong types, dangling workout ids, 10,000 items, 6 MB) fail safely with clear messages and no partial writes.

---

## Phase 4 — Let any AI chat app add workouts and programs (no AI inside the app)

### 4.1 Research summary (verify the current state before implementing)

- **AppFunctions** (Android 16+, `androidx.appfunctions` Jetpack library) lets an app expose annotated Kotlin functions as on-device tools — the Android equivalent of MCP tools — that system agents such as Gemini can discover and call. Callers need the `EXECUTE_APP_FUNCTIONS` permission. As of the official docs (updated Oct 2026) it is an **experimental preview**: only a limited set of apps and system agents can use the full pipeline, and Gemini integration is in private preview. Third-party chat apps (ChatGPT, Claude, etc.) cannot rely on it today. Docs: https://developer.android.com/ai/appfunctions — sample: https://github.com/android/appfunctions — agent skill: https://github.com/android/skills/tree/main/device-ai/appfunctions
- **What works today with every AI chat app**: the AI writes JSON in our documented format, and the user hands it to the app through the share sheet, a downloaded file, or the clipboard. This needs no network, no API keys and no special permissions, and it reuses Phase 3's import pipeline.

So build it in two layers.

### 4.2 Layer 1 (ship now): "Ask your AI" via share / file / paste

1. **AI instructions screen** — Settings › Data › "Create with AI" (also linked from Library and Programs empty states):
   - Short explanation: "Ask any AI chat app to create a workout or program, then share its answer to OpenTraining+."
   - **Copy AI instructions** button: copies a ready-made prompt to the clipboard (template below) that includes the schema summary, enums, limits and one example of each object, plus the **list of existing library workout names and ids** (optional toggle) so the AI can reference them instead of duplicating.
   - **Paste from clipboard** button → import preview.
   - Steps illustrated: 1) Copy instructions 2) Paste into your AI chat and ask 3) Tap Share on the AI's reply (or download the file) → choose OpenTraining+ 4) Review and confirm.
2. **Be lenient in what you accept**: AI replies often wrap JSON in prose or Markdown code fences. When text arrives via share/paste, extract the first JSON object that has `"format": "opentraining"` (strip fences, ignore surrounding text). Also accept a bare `{"workouts": […]}` or a single workout/program object and wrap it in the envelope.
3. **Always preview, never auto-save.** AI-provided content goes through the same validation and preview as any import, labelled "From another app". Nothing is written without the user's tap.
4. **Safety**: treat all incoming data as untrusted. Enforce schema limits (string lengths, max 200 workouts / 20 programs per import, weeks ≤ 52, sessions/week ≤ 7, numeric ranges), strip control characters, render text as plain text (no HTML/Markdown execution, no links auto-opened), and never execute anything from the payload.
5. Optional deep link for small payloads: `opentraining://import?d=<base64url-gzip-json>` (limit 32 KB; larger → file/share). Same preview flow.

**AI instructions template** (store in `assets/ai/instructions.md`, fill placeholders at runtime):

```
You are helping me add training content to my OpenTraining+ app.
Reply with ONE JSON object only, in a ```json code block, no other text.

Format:
{ "format": "opentraining", "schemaVersion": 1,
  "contents": { "workouts": [...], "programs": [...] } }

Workout fields: id (UUID), name, type (FOR_TIME | AMRAP | EMOM | INTERVALS | DISTANCE | STRENGTH | OTHER),
description, timeCapSeconds?, scoreType (TIME | REPS | ROUNDS_REPS | LOAD | DISTANCE | NONE),
divisions? ["RX","SCALED"], movements: [{ name, reps?, distanceM?, loadKg?, durationS?, notes? }],
tags: [ ... ], muscles: { primary: [...], secondary: [...] }  // ids: chest, shoulders, biceps,
triceps, forearms, abs, obliques, traps, lats, lower_back, glutes, quads, adductors, hamstrings, calves

Program fields: id (UUID), name, description, discipline (RUNNING | GYMNASTICS | HYROX | STRENGTH |
HYBRID | OTHER), level (BEGINNER | INTERMEDIATE | ADVANCED), weeks (1-52), sessionsPerWeek (1-7),
sessions: [{ week, index, workoutId | null, title?, notes?, suggestedDayOfWeek? }]
Every workoutId must match a workout in this file or one of my existing workouts:
{{EXISTING_WORKOUTS_LIST}}

Limits: names ≤ 80 chars, descriptions ≤ 2000 chars, ≤ 200 workouts, ≤ 20 programs.
Example: {{ONE_SMALL_VALID_EXAMPLE}}

My request: <describe what you want>
```

(Align field names with the real domain model you found in Phase 1 exploration; the schema file is the source of truth.)

### 4.3 Layer 2 (prepare, behind a flag): AppFunctions for Android 16+

- Add `androidx.appfunctions` (latest alpha at implementation time) in a separate module or source set, behind `FeatureFlags.APP_FUNCTIONS_ENABLED` (default `false`), `@RequiresApi(36)`.
- Expose a small, well-documented set (KDoc is what the agent reads — write it carefully):
  - `searchLibrary(query, type?, limit)` → workout summaries
  - `getTodaysWorkout()` → program + session + workout summary, or null
  - `listPrograms(status?)` → summaries with completion %
  - `proposeWorkout(params)` / `proposeProgram(params)` → validates, saves to an **"Inbox / Pending review"** list and returns its id. **Agents never write directly to the library**; the user approves from the Inbox (notification + badge on Library/Programs).
- Use `AppFunctionInvalidArgumentException` and friends for clear agent-facing errors. Reuse the Phase 3 validators.
- Test locally with `adb shell cmd app_function list-app-functions` and the execute commands from the docs. Document in `docs/ai-integration.md` that this only works on Android 16+ and only with agents granted access by the platform.

### 4.4 Documentation deliverable

`docs/ai-integration.md`: user-facing how-to (screenshots of the flow), the JSON format with examples, the schema location, limits, security model (untrusted input, preview-before-save, Inbox for AppFunctions), and the status/caveats of AppFunctions.

**Acceptance**
- From a real AI chat app: copy instructions → ask "Create a 4-week, 3 sessions/week program to improve my 1 km row" → share the reply to OpenTraining+ → preview shows 1 program + N workouts → import → program appears and can be started.
- Replies wrapped in prose/code fences import correctly; malicious/oversized payloads are rejected with no writes.
- AppFunctions module compiles with the flag off; with the flag on (Android 16 emulator), functions are listed by `adb shell cmd app_function list-app-functions`.

---

## Final deliverables checklist

- [ ] `docs/plan-offline-programs.md` (exploration + plan, approved before coding)
- [ ] Offline flavor with no network permission; online code preserved behind `ONLINE_ENABLED`; `docs/online-feature.md`
- [ ] Programs: data model + migrations, Programs tab (5-tab nav), detail, builder, Home "Today's workout" card, built-in seed programs + `docs/programs-content-review.md`
- [ ] Export (full backup, results JSON/CSV, share item) and Import (file, share, paste, deep link) with preview, conflict handling and undo
- [ ] `opentraining.schema.json`, AI instructions screen + template, lenient JSON extraction, safety limits
- [ ] AppFunctions module behind a flag + Inbox for pending AI proposals
- [ ] `docs/ai-integration.md`
- [ ] Tests: unit (schedule/completion/validation), Room migrations, import/export round-trip, Compose 
