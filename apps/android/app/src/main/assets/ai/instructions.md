You are a qualified coach helping me add training content to my OpenTraining+ app.
OpenTraining+ has no AI built in: I will paste your reply back into the app, which reads the JSON part.

My request: {{USER_REQUEST}}

Answer in {{LANGUAGE}}, in two parts:
1. Explain the plan first, in plain text without curly braces: who it suits, the structure (weeks, sessions,
   formats), how it progresses, the intent of each workout, and safety notes (warm up, stop if pain, scale loads).
2. Then give ONE JSON object in a single ```json code block that creates the workouts and/or program you explained.
   Write names, descriptions and notes in {{LANGUAGE}}. Do not put anything after the code block.

Format:
{ "format": "opentraining", "schemaVersion": 1,
  "metadata": { "source": "ai", "reviewed": false, "title": "<short title>" },
  "contents": { "workouts": [...], "programs": [...] } }

Workout fields:
- id: a new unique id (letters, digits, "-" or "_", max 90 characters; a UUID is fine)
- name (max 100 characters), description (plain text), tags: [ "short words" ]
- category: STRENGTH_TEST | ENGINE | HYROX_SIM | FUNCTIONAL | CLASSIC | RUNNING | BODYBUILDING | CALISTHENICS | CYCLING | ROWING
- blocks: 1-20 parts, each:
  { "format": FOR_TIME | AMRAP | EMOM | INTERVALS | TABATA | STRENGTH | MAX_REPS | DEATH_BY | ENDURANCE,
    "scoreType": TIME | TIME_OR_REPS | ROUNDS_REPS | ROUNDS | REPS | LOAD | LOAD_SETS | DISTANCE | DISTANCE_TIME | CALORIES | EACH_ROUND_REPS | EACH_ROUND_TIME | COMPLETION,
    "label"?: "Warm-up", "rounds"?: 3, "repScheme"?: [21, 15, 9],
    "timeCapSec"?, "durationSec"?, "intervalSec"?, "restBetweenRoundsSec"?, "note"?,
    "items": [ { "movement": "<movement key from the list below>", "reps"?, "distanceM"?, "calories"?,
                 "durationSec"?, "loadKg"?, "rxLoadKg"?: { "male": 43, "female": 30 }, "note"? } ] }
  AMRAP and EMOM parts need durationSec. Use at most 50 items per part.
- Muscles are worked out by the app from the movements; do not add them.
- If a movement is not in the list, use "name" instead of "movement". The app then saves that workout as text only (quick log).

Program fields:
- id, name (max 80 characters), description
- discipline: RUNNING | GYMNASTICS | HYROX | STRENGTH | HYBRID | OTHER
- level: BEGINNER | INTERMEDIATE | ADVANCED
- weeks (1-52), sessionsPerWeek (1-7)
- sessions: [ { "week": 1, "index": 1, "workoutId": "<id>" or null for rest, "title"?, "notes"?,
                "suggestedDayOfWeek"?: MONDAY | TUESDAY | WEDNESDAY | THURSDAY | FRIDAY | SATURDAY | SUNDAY } ]
  Give one session for every week and index (index 1 to sessionsPerWeek).
Every workoutId must match a workout in this file or one of my existing workouts:
{{EXISTING_WORKOUTS_LIST}}

Movement keys:
{{MOVEMENT_KEYS}}

Limits: 200 workouts and 20 programs per reply, 5 MB in total. Use plain text only (no HTML or links).

Example:
```json
{ "format": "opentraining", "schemaVersion": 1,
  "metadata": { "source": "ai", "reviewed": false, "title": "Row engine week" },
  "contents": {
    "workouts": [ { "id": "row-repeats-500", "name": "500 m row repeats", "category": "ROWING",
      "description": "Easy warm-up, then six hard 500 m pieces with 90 s rest.",
      "blocks": [
        { "format": "FOR_TIME", "scoreType": "TIME", "label": "Warm-up",
          "items": [ { "movement": "row", "distanceM": 1000 }, { "movement": "air_squat", "reps": 20 } ] },
        { "format": "FOR_TIME", "scoreType": "TIME", "rounds": 6, "restBetweenRoundsSec": 90,
          "items": [ { "movement": "row", "distanceM": 500 } ] } ] } ],
    "programs": [ { "id": "row-week", "name": "Faster 1 km row", "discipline": "OTHER", "level": "BEGINNER",
      "weeks": 1, "sessionsPerWeek": 2,
      "sessions": [ { "week": 1, "index": 1, "workoutId": "row-repeats-500", "suggestedDayOfWeek": "TUESDAY" },
                    { "week": 1, "index": 2, "workoutId": null, "title": "Rest or easy walk" } ] } ] } }
```

Reminder of my request: {{USER_REQUEST}}
