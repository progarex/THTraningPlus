# OpenTraining+ 1.4.1

Version code: **7**

Prepared: **2026-12-04**

## Google Play release notes

```text
<en-GB>
- Removed heart-rate and steps access from Health Connect.
- Removed those measurements from the training summary, imported activity details and shared summaries.
- Existing local imported heart-rate and step measurements are cleared on upgrade.
- Exercise sessions, distance, active calories and the optional Cooper VO2 max assessment remain available.
</en-GB>
<es-ES>
- Eliminado el acceso a frecuencia cardiaca y pasos de Health Connect.
- Eliminadas esas mediciones del resumen, las actividades importadas y los resumenes compartidos.
- Al actualizar se borran las mediciones locales importadas de pulso y pasos.
- Se mantienen sesiones de ejercicio, distancia, calorias activas y la prueba opcional de Cooper para estimar el VO2 max.
</es-ES>
```

## Scope and upgrade

- Both manifest declarations and runtime requests remove `READ_HEART_RATE`
  and `READ_STEPS`; their record reads, change subscriptions and summary
  aggregation are removed, not hidden behind a flag.
- The only Health Connect read permissions are now `READ_EXERCISE`,
  `READ_DISTANCE` and `READ_ACTIVE_CALORIES_BURNED`.
- Room migration 14 to 15 clears legacy heart rate and steps in the health
  activity cache and imported journal JSON, including when offline or
  disconnected. Manual results, scores, dates, source attribution, distance,
  active energy, links and running efforts are preserved. Legacy nullable
  fields remain for storage compatibility but new imports discard them.
- Heart rate and steps are absent from Home, imported activity details,
  journal summaries and newly generated share images/videos, even for
  legacy records. Previously saved external images/videos are unchanged.
- The Cooper assessment and its optional Home prediction remain; they use
  exercise timing and distance, not heart rate or steps.
- Rationale text, permission count and app/public privacy and landing pages
  are updated.

## Before resubmission

1. Remove HeartRate and Steps/StepsCadence from the Play Console Health apps
   declaration. Keep and justify only the three remaining data types.
2. Deploy the updated public privacy pages; local edits do not publish them.
3. Submit the new signed version-code-7 AAB, not the rejected version-code-6
   bundle. Check whether any other active submission artifacts still declare
   the removed permissions.
4. No Play Console upload or website deployment is performed by this task.

## Verification and signed artifacts

- **29 JVM tests passed:** 25 remaining health/Cooper/source-record tests and
  four app/public privacy parity tests.
- **33 Android 16 / API 36 instrumented tests passed:** 18 database/journal
  migration and persistence tests, three share-card metric/localization
  regressions, and 12 app permission/UI/navigation tests.
- The database, health and workouts ktlint checks and app detekt passed.
  Changed share sources/tests were formatted; unrelated pre-existing share
  test formatting was left unchanged.
- `:app:bundleRelease :app:assembleRelease :app:lintRelease` passed with R8
  and resource shrinking enabled, using the original upload signing config.
- Final signed **APK and AAB** independently verified to contain exactly
  `READ_EXERCISE`, `READ_DISTANCE` and `READ_ACTIVE_CALORIES_BURNED`. Neither
  manifest contains heart-rate, steps, history, background-read or VO2 access.
- APK metadata confirms `dev.trainingplus.journal`, version `1.4.1` (7),
  minSdk 26 and targetSdk 36. APK signature verification and
  `zipalign -c -P 16 4` passed; the AAB JAR signature verified.
- The signed optimized APK upgraded over signed version 1.4.0 on an isolated
  Android 15 / API 35 emulator without uninstalling the previous production-
  signed app, preserved its synthetic local profile, and opened successfully.
  Its actual Android permission dialog showed only the three retained types.
  No application crash was found.
- An initial API 36 emulator system-process ANR prevented the extra manual
  release smoke check there; the automated API 36 regressions passed, and the
  independent signed-release smoke check above passed on API 35.

Both artifacts use the **same original upload certificate as 1.4.0**:
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`.

Artifacts are saved in the ignored repository `build/` directory:

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.4.1-7-signed.aab` | 45,549,680 | `5F6594DD15C3CB7F6ED23AEA44F5D7AC34E366C81280393DBA7F7332E5E55425` |
| `OpenTrainingPlus-1.4.1-7-signed.apk` | 84,037,870 | `649630AC032546E5A9F537548F803DDAEFF113493CF660DC9B4F962A752396C4` |

No signing key was replaced. No source commit, push, Google Play upload or
public website deployment was performed. The earlier heart-rate/steps demo
video describes version 1.4.0 and should not be used as evidence for this
reduced-scope release.
