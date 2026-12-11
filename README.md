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
The build uses AGP 9.0.1, Gradle 9.1.0 and built-in Kotlin. Android modules
must not also apply `org.jetbrains.kotlin.android`; their JVM target follows
the shared Java 17 compile options. Generated workout-library assets use the
variant Sources API so their task dependency is tracked by AGP.
From `apps\android` on Windows:

```powershell
.\gradlew.bat :app:assembleDebug
```

## First-use help and ratings

- A skippable six-step tour appears before a new local profile is created.
  It explains profile fields, Home, Library, Programs, Results and Settings.
- The first visit to New workout includes a five-step field guide beside
  the name/GPS, format/score, timing, movements and review/save sections.
  Fields stay editable; stepping through the guide never creates a workout
  or logs a result. Completion, skipping or successfully saving the first
  workout dismisses the automatic guide.
- Replay either guide from Settings → Help & FAQ. The builder also has its
  own field-guide replay button. Independent completion flags are stored
  in the existing local app settings and reset with Delete all local data.
- Settings → Rate us on Google Play opens the production store listing,
  preferring the Play app and falling back to a browser. It never submits
  a rating automatically, offers rewards or filters users by satisfaction.
  A visible error includes the listing URL when no app can open it.
- Guide copy and rating messages are available offline in English, Spanish,
  Catalan and Italian. Only opening the Play listing needs an external app
  and internet; the walkthroughs request no permissions.

## Competition video and workout timer

- Competition recording automatically follows screen rotation before a take;
  Android auto-rotate applies, without forced portrait/landscape switches.
  Camera/orientation and overlay choices stay locked until recording finishes
  saving. In landscape, a large persistent preview sits beside a scrollable
  setup/recording panel. Controls do not cover the video or bottom-right logo.
- Athlete and workout names are required; category is optional. Recording
  options independently control the timer and name/workout panel corner,
  small/medium/large size, and background visibility. Conflicting panels
  move apart automatically. The same geometry is burned into preview and MP4;
  the small transparent logo always stays in the bottom-right corner.
- Discard recording (also offered by Back during a take) asks for confirmation,
  then deletes only the current unpublished clip after camera finalization.
  Restart also discards that take, starts a new video with the same settings,
  and resets the workout timer to Ready. Previously saved clips are untouched.
- Overlay text follows its selected left/right edge at every size. Blocks use
  compact four-pixel logical gaps; bottom stacks keep name/workout above the
  timer, with the bottom-right logo aligned to the same right-hand text edge.
  Transparent panels have no orange line/dot and reduced unused padding.
- The standalone workout timer offers Ring, seven-segment Gym LED and Minimal
  faces, with automatic, portrait or landscape fullscreen presentation.
  These choices do not change interval timing, pause/resume, sounds or results.
  Display orientation is restored when leaving the tool.

## Prepared release

The current release target is **1.5.3 / version code 14**
([release notes and verification status](docs/releases/release-notes-1.5.3.md)).
Health Connect reads completed exercise sessions, distance, active calories,
heart rate and steps with user permission. Your training shows today's steps,
selected-period step totals and average recorded workout heart rate.
The optional Cooper assessment keeps local predicted VO2 max results and progress.
Predictions are fitness estimates, not laboratory or medical measurements.

Both release activities use the documented manual edge-to-edge setup.
Android 15+ uses platform-enforced edge-to-edge; older versions call
`WindowCompat.setDecorFitsSystemWindows(window, false)` with transparent
system bars supplied by version-qualified themes. The Android 15+ window
theme does not set deprecated status/navigation color attributes or status
contrast settings. Cutout handling and navigation contrast are also themed.
The shared header handles top/caption/cutout insets, Scaffold content consumes
its padding, and navigation avoids bottom and side cutouts without duplicating
keyboard insets. Keep system-bar backgrounds in Compose, not deprecated Window
color setters or edge-to-edge opt-outs.

Release builds retain R8 full-mode code optimization and resource shrinking.
AGP 9 enables optimized resource shrinking by default when
`isShrinkResources = true`; do not disable it or add broad keep rules.
The 1.5.0 Play caller `r3.c.n` retraces to `WindowCompat.enableEdgeToEdge`,
which itself calls both deprecated color setters. That helper is no longer
called. Other AndroidX compatibility code must be audited separately rather
than assuming obfuscated names identify the original owning class.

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
