# OpenTraining+

A native Android training journal with local workouts, programs, GPS recording,
Health Connect imports and image/video sharing. Personal training data remains
on the phone unless the user explicitly shares it. No cloud account is required
for the default app.

## Documentation

- [Complete app guide](docs/APP-GUIDE.md): features, architecture, development,
  signing-key location, privacy, website operations and support.
- [Recreate the Android app](docs/prompts/RECREATE-ANDROID.md).
- [Recreate the static website](docs/prompts/RECREATE-WEBSITE.md).
- [Rebuild the retired online platform](docs/prompts/RECREATE-ONLINE-PLATFORM.md).
- [Android agent skills](.github/skills/README.md): camera, permissions and UI
  guidance. The video-biomechanics workflow is retained only as reference;
  video analysis is no longer part of the app.
- [Historical biomechanics, velocity/power and RM plan](docs/PLAN-BIOMECANICA-VELOCIDAD-RM.md):
  archived design and development evidence. Biomechanics and velocity/power
  video analysis were removed; the RM calculator remains available.
- [Milestones and remaining work](docs/MILESTONES.md).
- [Routine suggestions and catalog expansion](docs/PLAN-SUGERENCIA-RUTINA.md):
  researched questionnaire, equipment metadata, 36 original routines (running
  intervals, fartlek, threshold, %1RM and RPE strength), six four-week plans
  and manual-testing APK evidence (Spanish; not a release).
- [New tools and professional-use audit](docs/PLAN-NUEVAS-HERRAMIENTAS.md):
  confirmed strength sets, weekly goals (days × active minutes, Home notice),
  long-term goals, body measurements, equipment profiles and substitutions;
  offline implementation and separate test APK.
- [Release notes](docs/releases/).
- [Cleanup decisions and scope](docs/REPOSITORY-CLEANUP-PLAN.md).

## Repository

| Location | Purpose |
| --- | --- |
| [apps/android](apps/android/) | Existing Kotlin/Compose application, tests, schemas and runtime assets |
| [apps/site](apps/site/) | Static EN/ES/CA/IT/FR website and privacy policies |
| [assets](assets/) | Branding, licensed fonts, source artwork, content and store materials |
| [tools/seed](tools/seed/) | Offline library generator and its validation schema |
| [.github/workflows](.github/workflows/) | Android development verification and manually dispatched signed releases |

The external SPA, backend and deployment projects have been retired from this
checkout. **Android was deliberately left unchanged:** its optional, default-off
club/account integration and legacy attribution models still exist. They are
not a working replacement for the removed server. See the reconstruction prompt.

## Development

Android requires JDK 17, Android SDK 36 and the checked-in Gradle wrapper.
From `apps\android` on Windows:

```powershell
.\gradlew.bat :app:assembleDebug
```

This is a future development command, not something run by the repository
cleanup. The last prepared signed app is **1.3.0 / version code 5**
([release notes](docs/releases/release-notes-1.3.0.md)). This cleanup
does not increment, build or publish it.

Optional repository/content checks use Node 24:

```powershell
npm ci --ignore-scripts
npm run check:repo
npm run check:seed
```

The website has no build step. Its Cloudflare assets configuration is
[wrangler.jsonc](wrangler.jsonc); no web deployment GitHub workflow is required.

Support: **opentrainingplus@gmail.com**.
Independent software; no affiliation with third-party sport organizations is
implied. Preserve the licenses and attribution accompanying bundled assets.
