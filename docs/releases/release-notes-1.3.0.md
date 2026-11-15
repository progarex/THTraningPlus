# OpenTraining+ 1.3.0

Version code: **5**

Prepared: **2026-11-15**

## Google Play release notes

Each language block is under 500 characters.

```text
<en-GB>
- Get cardio sessions (intervals, fartlek, threshold) or strength workouts with a simpler Routine Suggestion.
- Set weekly and long-term goals, and track weekly progress from Home.
- Previous weeks are tucked away until you choose to view them.
- Log strength sets, body measurements and equipment profiles.
- Video biomechanics and velocity analysis have been removed; the RM calculator remains.
</en-GB>
<es-ES>
- Obtén sesiones de cardio (intervalos, fartlek, umbral) o rutinas de fuerza con Sugerencia de Rutina.
- Define metas semanales y a largo plazo, y revisa el progreso semanal en Inicio.
- Las semanas anteriores quedan plegadas hasta que quieras consultarlas.
- Registra series de fuerza, medidas corporales y perfiles de material.
- Se eliminó el análisis biomecánico y de velocidad por vídeo; se mantiene la calculadora de RM.
</es-ES>
```

## Scope and privacy

- **Routine Suggestion** is a local questionnaire (goal, place, equipment,
  duration, effort). Cardio sessions are built as steady aerobic running,
  fartlek, threshold blocks or intervals, guided by RPE and the talk test with
  no invented paces or heart rates. Strength sessions use sets x reps at a %
  of 1RM for back squat, bench press, deadlift and strict press, and RPE for
  the rest. Kilograms are shown only from a 1RM the user types.
- The library gains 36 original routines and six four-week plans, with
  equipment profiles and substitutions. Earlier generic suggested routines are
  hidden by a content migration, not deleted from the database.
- **Weekly goal**: training days per week x active minutes per training day;
  Home shows whether the week is on track, behind or met. In-app only, with no
  notification permission. **Long-term goals** track one lift weight or the
  longest finished GPS run.
- Confirmed strength sets, body measurements and equipment profiles are stored
  locally. Shared images no longer show "Rx" on outdoor activities such as
  running or cycling; CrossFit workouts keep it.
- Video biomechanics and velocity/power analysis were removed, together with
  their on-device model assets. The RM calculator remains.
- No new permissions, accounts, servers or paid services. Data stays on the
  device; nothing here is a medical prescription.

## Release status

Signed with the original upload key (certificate SHA-256
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`,
the same as 1.1.0/1.2.0). Built locally with
`:app:bundleRelease :app:assembleRelease :app:lintRelease --no-configuration-cache`
(R8 + resource shrinking), build successful, `lintRelease` passed.

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.3.0-5-signed.aab` | 45,252,580 | `197F15EF56A6E29ADF79F21D548E8AE4A14E8A441970FD1DB55A3B9DE3034C48` |
| `OpenTrainingPlus-1.3.0-5-signed.apk` | 83,890,754 | `46A2C07AB9497FDEBEF29B91FFFFB6BE60FE4112084E48CFB723EA67C51FA4F2` |

- Files: `apps/android/app/build/outputs/bundle/release/` and
  `apps/android/app/build/outputs/apk/release/`; copies in the ignored `build/`
  folder. The 1.1.0 and 1.2.0 bundles stay beside the new AAB.
- Independent checks: `apksigner verify` (v2) passes; `aapt2 dump badging` shows
  `dev.trainingplus.journal`, versionCode 5, versionName 1.3.0, minSdk 26,
  targetSdk 36; `zipalign -c -P 16 4` passes; `jarsigner -verify` reports the AAB
  verified and `keytool -printcert -jarfile` shows the expected upload fingerprint.
- Quality gates: `ktlintCheck`, `:app:detekt` and 10/10 device UI tests
  (`TrainingToolsUiTest`, `HomeHubUiTest`, `RoutineSuggestionUiTest`) on an
  Android 16 (API 36) emulator after the goals change; domain tests and previous
  validation are in [PLAN-SUGERENCIA-RUTINA.md](../PLAN-SUGERENCIA-RUTINA.md)
  section 12.
- Smoke test: the signed R8 APK installed and cold-started on the emulator
  without crashes. A physical-device check is still pending.
- No Google Play upload, tag, push or commit was performed; publication awaits
  the owner's approval.
