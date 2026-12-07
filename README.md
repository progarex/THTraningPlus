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

The current release target is **1.4.2 / version code 8**
([release notes and verification status](docs/releases/release-notes-1.4.2.md)).
Health Connect reads completed exercise sessions, distance, active calories,
heart rate and steps with user permission. Your training shows today's steps,
selected-period step totals and average recorded workout heart rate.
The optional Cooper assessment keeps local predicted VO2 max results and progress.
Predictions are fitness estimates, not laboratory or medical measurements.

The static website includes a public [Health Connect demo](apps/site/health-connect-demo.html)
with labeled synthetic test records. Deploy using `npm run deploy:site`;
`npm run check:site` checks the deployable static asset bundle without uploading it.
Only video paths invoke a small streaming Worker to support browser byte ranges;
other pages remain static assets. Video sizes in `apps/site-video-metadata.json`
are checked against the actual files before deployment.

Optional repository/content checks use Node 24:

```powershell
npm ci --ignore-scripts
npm run check:repo
npm run check:seed
```

The website needs no framework build. Wrangler bundles its small video
range handler and publishes the static assets using
[wrangler.jsonc](wrangler.jsonc); no web deployment GitHub workflow is required.

Support: **opentrainingplus@gmail.com**.
Independent software; no affiliation with third-party sport organizations is
implied. Preserve the licenses and attribution accompanying bundled assets.
