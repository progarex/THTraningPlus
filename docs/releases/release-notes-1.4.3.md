# OpenTraining+ 1.4.3

Version code: **9**

Prepared: **2026-12-07**

## Google Play release notes

```text
<en-GB>
- New first-launch tour explains your profile and the main app sections.
- Follow a step-by-step guide when creating your first workout, with examples for formats, timing, movements and saving.
- Skip or replay either guide from Help & FAQ.
- Added Rate us on Google Play in Settings.
- Guides are available offline in English, Spanish, Catalan and Italian.
</en-GB>
<es-ES>
- Nueva visita inicial para conocer tu perfil y las secciones de la app.
- Guia paso a paso al crear tu primer entrenamiento, con ejemplos de formatos, tiempos, movimientos y guardado.
- Omite o repite las guias desde Ayuda.
- Nuevo boton para valorar la app en Google Play desde Ajustes.
- Guias sin conexion en ingles, espanol, catalan e italiano.
</es-ES>
```

## Behavior and compatibility

- The six-step app tour appears before a new local profile is created.
  Existing profiles are not interrupted; the tour is available in Help.
- The five-step workout guide appears beside the relevant builder fields.
  It preserves input, survives activity recreation and never creates a
  workout or result by stepping through instructions.
- Skip/completion flags are independent local settings. A successful first
  workout save also dismisses the automatic workout guide. Help can replay
  either guide; the builder also has its own field-guide replay action.
- Rate us is user-initiated. It opens the production Play listing, preferring
  the Play app with a browser fallback and an actionable error if neither
  is available. It does not submit a rating, reward reviews, filter by
  satisfaction or add a new review SDK.
- No permissions, server behavior, Health Connect scope or database schema
  are changed by this release. Database version remains 15; the existing
  five optional Health Connect read types remain supported.
- The [public Health Connect demo](https://opentrainingplus.opentrainingplus.workers.dev/health-connect-demo)
  remains available. Google Play approval is not guaranteed by this build.

## Validation and signing

The walkthrough implementation passed 17 targeted JVM tests, 10 Android 15
instrumented tests, debug build/lint, workouts ktlint and app detekt. A real
1.5x-text welcome-tour navigation check also passed. The general repository
link check has an unrelated missing historical preview APK reference; it was
not changed as part of this release.

### Release verification

- Original-key signed `:app:bundleRelease :app:assembleRelease` succeeded
  with R8 and resource shrinking enabled. `:app:lintRelease` passed.
- All 17 focused JVM tests were checked again for this build; workouts
  `ktlintCheck` and app `detekt` passed. The ten instrumented guide/rating/
  builder tests listed above passed during implementation; they were not
  rerun just for the version bump.
- The signed optimized APK upgraded in place over signed version 1.4.2
  and preserved a synthetic local profile on an isolated Android 15/API 35
  emulator. Settings contained Rate us, Help replayed the app tour and
  workout guide, and both guides advanced correctly.
- A fresh-install-state check of that same optimized signed APK verified
  the automatic welcome walkthrough and its Next action. No application
  crash was found. The rating action was not used to submit an actual review.
- APK and AAB signatures independently verified against the original upload
  certificate and previous release. APK metadata confirms
  `dev.trainingplus.journal`, version `1.4.3` (9), minSdk 26 and targetSdk 36.
- The final APK and AAB retain exactly the same five Health Connect read
  permissions. The AAB embeds its R8 obfuscation mapping, and the APK passed
  `zipalign -c -P 16 4`.

### Signed publishing artifacts

Certificate SHA-256, unchanged from 1.4.2:
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`.

Files are in the ignored repository `build/` directory:

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.4.3-9-signed.aab` | 45,609,380 | `76C52FB3598131457DB3D304F2F5732455281EA2E86FAD58478828DF0C40C694` |
| `OpenTrainingPlus-1.4.3-9-signed.apk` | 84,114,622 | `C699EF0C0186F0C899C40976538ED4E1DD8907C132E60C3F87A76E16E7E80CCF` |

Use the signed AAB for Google Play. A versioned copy of `mapping.txt` is also
retained as `OpenTrainingPlus-1.4.3-9-mapping.txt`; the same mapping is
embedded in the AAB.

No signing key was replaced. No source commit, push, Google Play upload or
website deployment was performed. These files are prepared for the owner
to upload; they do not imply Google Play policy approval.
