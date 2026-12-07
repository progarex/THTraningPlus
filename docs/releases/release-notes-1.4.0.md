# OpenTraining+ 1.4.0

Version code: **6**

Prepared: **2026-12-02**

## Google Play release notes

```text
<en-GB>
- See today's steps and total steps for 7, 30 or 90 days in Your training.
- Review average recorded heart rate during workouts for the selected period.
- Use the dedicated Cooper test feature to save predicted VO2 max and follow progress.
- Health Connect remains optional. Measurements require available source data; VO2 max is a fitness estimate, not a medical measurement.
</en-GB>
<es-ES>
- Consulta los pasos de hoy y el total de 7, 30 o 90 dias en Tu entrenamiento.
- Revisa la frecuencia cardiaca media registrada al entrenar.
- Guarda el VO2 max. estimado con la prueba de Cooper y sigue tu progreso.
- Health Connect sigue siendo opcional. Se necesitan datos de origen disponibles; el VO2 max. es una estimacion de forma fisica, no una medicion medica.
</es-ES>
```

## Scope and privacy

- Steps today use the current local day. Period steps use the selected
  7/30/90-day window, not just imported workout steps. Health Connect's
  aggregation handles activity-source priorities.
- Workout heart rate combines available recorded samples during completed
  workouts, rather than averaging averages or treating missing values as zero.
- Health history access can be partial, especially just after connection.
  The summary identifies partial coverage instead of requesting extra history
  or background permissions.
- An optional, explicitly confirmed 12-minute running assessment can produce
  a predicted VO2 max. Ordinary workouts are not automatically classified as
  tests. Source distance, timing, method and test history remain local.
- Predictions use the Cooper distance equation; they are not direct oxygen
  consumption measurements and have protocol/population limitations.
  See [published validation research](https://pmc.ncbi.nlm.nih.gov/articles/PMC4314605/).
- No additional Android health permissions, remote services or automatic
  uploads are introduced. Imported and derived health data are excluded from
  data exports and AI prompts.

## Publication checklist

- Update the Play Console Health apps declaration to describe daily and
  period step totals, workout heart rate, and the optional fitness assessment.
- Publish the updated public privacy pages together with the app release;
  Android and website privacy text must match.
- Provide review instructions and screenshots/video showing actual Health
  Connect measurements, not fixtures or empty fields.
- Use the existing upload certificate, never a new signing identity.
  Production workflow: `.github/workflows/android-release.yml`.
- This task prepares build artifacts; it does not upload to Google Play.

## Verification

- **40 JVM tests passed:** 36 health feature tests (including summary windows,
  sample aggregation, Cooper eligibility and persistent history) and four
  app/website privacy parity tests.
- **13 instrumented tests passed** on an isolated Android 16 / API 36 emulator:
  the health header/setup/summary tests and Home-to-assessment navigation.
- `:feature:health:ktlintCheck`, `:feature:workouts:ktlintCheck`,
  `:app:detekt` and `:app:lintRelease` passed.
- Release tasks `:app:bundleRelease :app:assembleRelease` succeeded with R8
  and resource shrinking enabled. APK metadata verifies
  `dev.trainingplus.journal`, versionName `1.4.0`, versionCode `6`,
  minSdk `26` and targetSdk `36`.
- The final APK has exactly the five existing Health Connect read permissions.
  No new health/history/background/VO2 permission was added.
- `zipalign -c -P 16 4` passed. A separate copy signed with the existing
  Android debug key passed v2/v3 signature checks and installed/cold-started
  successfully. Local onboarding and Home-to-Cooper navigation were also
  verified in that optimized release copy without an app crash.
- A transient emulator System UI ANR during the manual smoke check was
  dismissed; the app checks then passed. No physical wearable/source-app
  Health Connect ingestion test was performed.

## Artifacts and production signing

The original upload keystore was located and both release artifacts are now
signed with the **same upload certificate as version 1.3.0**. No replacement key
was generated. Certificate SHA-256:
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`.

The AAB JAR signature and APK Android signature were independently verified
against the previous release. All 861 original AAB entries and 854 original
APK entries are byte-for-byte unchanged; only signing metadata was added.
The signed APK also passed the package/version and 16 KB alignment checks.

**Use the versioned signed AAB below for Google Play**, not the earlier
unsigned AAB or the test-only APK. Existing unversioned Gradle outputs remain
the unsigned build inputs; no application code was rebuilt or changed during
this signing step.

Artifacts are in the ignored repository `build/` folder:

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.4.0-6-signed.aab` | 45,602,212 | `406FC8BC7BA77239FF98C6B00CEC3D715100008143A07E2A700ED96FB0F3B987` |
| `OpenTrainingPlus-1.4.0-6-signed.apk` | 84,125,969 | `703E8F67569502BA4B196CFDA5F3ABE427C16E2E9BE3884752D4D431C3174179` |
| `OpenTrainingPlus-1.4.0-6-unsigned.aab` | 45,523,233 | `216CBEE8D7C638C1D6D186AFC70B7D00E8B06428C07507A36C8E012BE6F74F42` |
| `OpenTrainingPlus-1.4.0-6-test-only.apk` | 84,121,877 | `A623A513BD578796CC17B1F64802488CD2DAD7721DB52DCC1FC64F7E55E77801` |

`OpenTrainingPlus-1.4.0-6-unsigned.apk` is also retained for authorized signing
(SHA-256 `BE6DADA1DB24F6F6C3025E1D7890F55D2F6BC3F43309958631D45DA88A7C1673`).
The test-only APK uses a debug certificate, not the production upload
certificate, and is for isolated testing only. It cannot update a production
installation signed with a different certificate; do not uninstall a real
installation or discard its local data just to install this test build.

No commit, push, Google Play upload or public website deployment was performed.
