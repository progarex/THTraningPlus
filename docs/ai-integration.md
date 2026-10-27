# AI integration — create workouts and programs with any AI chat app

OpenTraining+ has **no AI inside the app** and never calls an AI service. Instead, any AI chat app (ChatGPT, Claude,
Gemini, Copilot, a local model…) can write content in the app's documented JSON format, and the user hands that reply to
the app. Everything goes through the same validated import pipeline as backups, and **nothing is saved until the user
reviews a preview and taps Import**.

## User flow

Settings › **Data & sharing** › **Create with AI** (also reachable from Programs › Create with AI):

1. Read the disclaimer: the app does not use or include any particular AI; it only builds a prompt.
2. Describe what you want in **What do you want to create?**, for example
   *"Create a 4-week, 3 sessions/week program to improve my 1 km row."* The request (max 2,000 characters) and the
   app language are written into the prompt, so it can be pasted as is.
3. **Copy AI prompt** (or **Send prompt to an app**). The prompt explains the format, the allowed values and the limits,
   includes one valid example, and asks the AI to **first explain the plan** (who it suits, structure, progression,
   intent, safety) and **then** return one JSON block. Turn on *Include my workout list* to add the names and ids of your
   workouts so the AI can reuse them instead of duplicating them.
4. Paste the prompt into the AI chat without editing it.
5. Bring the reply back in any of these ways (the importer ignores the explanation and reads only the JSON):
   - tap **Share** on the reply and choose **OpenTraining+**;
   - download the file the AI created and open it (`.otjson` or `.json`) — or use *Import from a file*;
   - copy the reply and tap **Paste reply** (or *Paste text* in Data & sharing);
   - open an `opentraining://import?d=…` link (small payloads only, see below).
6. Review the **import preview**: counts, names, warnings, conflicts (*Skip* / *Import as copy* / *Replace* when
   allowed) and a banner for content that was made by an AI and is not coach-reviewed. Tap **Import**.
7. Imported programs show an **Imported** chip (and **Not coach-reviewed** for AI content) and can be started like any
   other program. **Undo last import** is available in Data & sharing for 24 hours.

## Format

The contract is the JSON Schema at
[`apps/android/app/src/main/assets/schema/opentraining.schema.json`](../apps/android/app/src/main/assets/schema/opentraining.schema.json)
(draft 2020-12). A unit test keeps its enums and limits in sync with the app. The prompt template the app copies is
[`apps/android/app/src/main/assets/ai/instructions.md`](../apps/android/app/src/main/assets/ai/instructions.md); its
example is imported in a unit test, so it is always valid.

```json
{
  "format": "opentraining",
  "schemaVersion": 1,
  "metadata": { "reviewed": false, "source": "ai", "title": "Row engine" },
  "contents": {
    "workouts": [
      {
        "id": "row-intervals-1",
        "name": "Row 6 x 500 m",
        "category": "ROWING",
        "blocks": [
          {
            "format": "INTERVALS",
            "scoreType": "EACH_ROUND_TIME",
            "rounds": 6,
            "restBetweenRoundsSec": 90,
            "items": [{ "movement": "row", "distanceM": 500 }]
          }
        ]
      }
    ],
    "programs": [
      {
        "id": "row-4w",
        "name": "Faster 1 km row",
        "discipline": "OTHER",
        "level": "INTERMEDIATE",
        "weeks": 4,
        "sessionsPerWeek": 3,
        "sessions": [{ "week": 1, "index": 1, "workoutId": "row-intervals-1", "suggestedDayOfWeek": "MONDAY" }]
      }
    ]
  }
}
```

Key rules:

- Workouts are made of `blocks`; each block has a `format` (`FOR_TIME`, `AMRAP`, `EMOM`, `INTERVALS`, `TABATA`,
  `STRENGTH`, `MAX_REPS`, `DEATH_BY`, `ENDURANCE`), an optional `scoreType`, and `items` (movements).
- Movements should use a catalogue key in `movement` (`row`, `air_squat`, `pull_up`…). A `name` in English or Spanish
  is also matched. If a movement can't be matched, the workout is still imported as a **text-only quick-log workout** and
  the preview shows a warning.
- Program sessions reference workouts by id — from the same file or from the user's library. `workoutId: null` is a
  rest / note-only slot.
- Ids are remapped on import when they clash, so a file can be imported twice as a copy.

The importer is lenient about **where** the JSON is: it strips Markdown fences and surrounding prose and takes the first
JSON object. It also accepts a bare `{"workouts": [...]}`, `{"contents": {...}}`, or a single workout or program object.

### Limits

| Item | Limit |
| --- | --- |
| File / pasted text | 5 MB |
| Workouts / programs / results per file | 200 / 20 / 10,000 |
| Blocks per workout / movements per block | 20 / 50 |
| Program weeks / sessions per week | 1–52 / 1–7 |
| Workout name / program name / description | 100 / 80 / 30,000 (programs 2,000) characters |
| Notes, labels and other text | 500 characters |
| `opentraining://import?d=` link | 32 KB (gzip + base64url); larger content must be shared as a file |

## Security model

- **All incoming data is untrusted.** Text is size-capped before parsing, control characters are removed, every field is
  validated against the domain rules, and text is rendered as plain text (no HTML/Markdown execution, links are never
  opened automatically). Nothing in a payload is ever executed.
- **Preview before save.** Opening a file, link or shared text only opens the preview. Imports are applied in a single
  database transaction — an invalid file writes nothing — and can be undone for 24 hours.
- **Results, profile and settings** are only applied from a backup when the user turns on *Include results*.
- **AI content is flagged.** `metadata.reviewed: false` (or an AI source) shows a "not reviewed" banner in the preview
  and a *Not coach-reviewed* chip on programs.
- No network access, API keys or extra permissions are involved; the AI reply travels through the clipboard, the share
  sheet or a file the user picks (Storage Access Framework).

## On-device agents (Android 16 AppFunctions) — status

Android 16's [AppFunctions](https://developer.android.com/ai/appfunctions) let system agents call app functions as
on-device tools. The library and the agent pipeline are still an **experimental preview** limited to selected apps and
agents, so OpenTraining+ does not ship it yet. The app is prepared for it:

- `AgentFacade` (`core:database`) holds the tool logic, written so AppFunctions can wrap it directly:
  `searchLibrary(query, category?, limit)`, `getTodaysWorkout()`, `listPrograms(status?)` and
  `propose(WORKOUT | PROGRAM, json, source)`.
- Proposals never touch the journal. They are validated with the same import rules and stored in an **Inbox**
  (max 50). The user opens a proposal, sees the normal import preview and confirms or dismisses it.
- The Inbox UI is behind `FeatureFlags.APP_FUNCTIONS_ENABLED` (Gradle property `-Ptrainingplus.appFunctions=true`,
  default off).

When AppFunctions becomes generally available, add the `androidx.appfunctions` dependency in a module behind the same
flag (`@RequiresApi(36)`), annotate thin wrappers around `AgentFacade` with KDoc written for the agent, and verify with
`adb shell cmd app_function list-app-functions`. It will only work on Android 16+ and only with agents the platform has
granted `EXECUTE_APP_FUNCTIONS`.

## Testing

- `core:domain` unit tests: `ExchangeAiAndCsvTest` (template example imports cleanly, replies in prose/fences parse,
  placeholders filled, link round-trip, CSV safety, schema enums match the app), plus the importer/planner tests.
- `core:database` device tests: `ExchangeRoundTripTest` (full backup → fresh database → identical backup, results only
  when requested, invalid files write nothing, agent proposals reach only the Inbox, agent queries) and
  `ProgramPersistenceTest` (apply and undo).
