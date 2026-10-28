# OpenTraining+ milestones and remaining gates

This consolidates historical delivery notes rather than claiming that every
old plan was implemented. Baseline for repository retirement: `5d26a7e`.
Historical test counts below are scoped evidence, not tests rerun by cleanup.

## Delivered progression

| Stage | Achieved | Evidence and limits |
| --- | --- | --- |
| Native foundation, 2026-10-21 | Gradle conventions, Kotlin/Compose modules, Hilt bootstrap, Room preservation, migration tests, R8/resource shrinking and quality gates | Original M0: debug/unsigned release/lint/detekt/ktlint passed; 24 JVM, 5 Room and 16 app/device tests. Module shells were not counted as working features. |
| Native profile/library/logging | Device-local profile, branded UI, bundled movement/workout domain, multi-block builder and score-specific logging with immutable historical snapshots | Authoritative source/tests remain in Android; seed-only totals are not the expanded runtime library. |
| Local tracking/dashboard | Free run/Hike/Bike/Walk/Trail run GPS, active-session service, summaries/splits, Home aggregates, search, Results calendar and personal bests | Migration and deterministic tests delivered; physical accuracy/battery/OEM behavior remains a separate gate. |
| Share Studio and GPS hardening | Offline preview/PNG, media-backed cards/video, route privacy, durable GPS facts, segments, interruption controls and local WorkManager maintenance | Keep foreground permission/type demonstrations and store evidence under `assets/store`. |
| Offline insights and UI | Snapshot-based optional energy estimates, running distance-cost method, primary/secondary muscle maps, shared option panels, configurable competition clock, palette/text/background options | Estimates/maps are labelled educational approximations, not measured physiology. |
| Programs and data exchange | Built-in/local programs, enrollment/today/progress, user-supplied AI prompt, validated preview/import/undo, default-off local Inbox/AppFunctions surface | Bundled content needs coach review; external AI services are not embedded. |
| Developer support | Optional repeatable consumable Play tips with pending/consume recovery | Google Play product/merchant/license testing is an external operational requirement. |
| External online platform experiments | Multiple admin/backend generations and latest same-origin React/Fastify/SQL design, accounts/clubs/membership/workout publishing | Historical implementation is now retired from this checkout; its separate reconstruction prompt preserves the actual architecture and unverified gates. |
| Health Connect and content languages | Optional foreground read-only source imports, source-labelled journal results, supplementary metrics, compatible automatic workout mapping and language dropdown | English/Spanish/Catalan/Italian content expanded; not all legacy UI is four-language. Real Garmin-provider acceptance remains open. |
| Imported running records | Continuous lap/distance-based shorter-distance efforts, estimated markers when interpolated, longest-run support and revocation/deletion integrity | A whole-run total never creates guessed 1/5/10 km performances. Missing source detail can legitimately mean no shorter record. |
| Android 1.1.0, code 3 | Signed incremental release using the original upload certificate, imported activity/settings/record improvements | [Preserved release notes](releases/release-notes-1.1.0.md); signing does not prove Play publication. |
| Android 1.2.0, code 4 | Imported Health Connect cards support both images and videos with available metrics/source; five-language website/policy update and successful static-site deployment | [Preserved release notes](releases/release-notes-1.2.0.md). Targeted 55 tests passed: 5 imported-card, 4 renderer, 1 real MP4 export, 34 Share Studio JVM, 7 policy/help parity and 4 export/privacy tests; no failures/skips. Release lint and R8 signed build passed. |
| Repository retirement, 2026-10-28 | Canonical documentation/recreation prompts, external online platform deletion, Android-only workflows, standalone offline seed tooling and removal of obsolete handoffs | Android source, version and existing outputs deliberately unchanged. No rebuild/release, commit/push, site deployment or cloud deletion. |

### Last prepared release identity

- App: `dev.trainingplus.journal`, version `1.2.0`, code `4`.
- Signed AAB SHA-256:
  `121BD4954213A3D3A7A0752B16EADE4D136D7B0950E50A781072DCD46AC8AD17`.
- Signed APK SHA-256:
  `CF509F6FDF11645A7A4ACAA981D176143A77EDABD703A79D10D216D5A6FAF1F8`.
- Last verified website revision:
  `81aaa7e4-a721-4c84-a5b2-35fa304c779b`.
- Website: <https://opentrainingplus.opentrainingplus.workers.dev/>.

The upload-key location and certificate are in [the app guide](APP-GUIDE.md).
Key passwords are not documented or stored in Git.

## Current milestones / not yet complete

1. **Physical Health Connect acceptance.** Test an actual supported phone with
   Garmin Connect publishing exercise/distance/heart-rate/calorie/step records.
   Exercise connection, revoke/regrant, source deletion/update, mirrors, local
   suppression, missing metrics and imported video/image review. Availability
   of Health Connect does not prove Garmin supplies detailed distance intervals.
2. **Four-language UI completion.** Audit every legacy screen, snackbar,
   accessibility label, permission path and dialog; current migrated surfaces
   and content do not establish exhaustive localization.
3. **Fitness/native-speaker and coach review.** Review CA/IT terminology,
   EN/ES/CA/IT programs/safety advice and all built-in `reviewed: false` content.
   Preserve original prescriptions and quantitative semantics.
4. **Physical media/GPS/accessibility acceptance.** Test recorder/audio/codec
   combinations, portrait/landscape/tablet behavior, low-memory cancellation,
   gallery cleanup, large type/TalkBack, locked/Doze GPS and OEM battery behavior.
   No claim of force-stop survival.
5. **Store and privacy operations.** Confirm current Play track, Data safety,
   Health Connect/foreground-service declarations, reviewer-video URLs,
   merchant products/license tests and publication. Local signed files and
   demonstration videos do not submit declarations or publish an app.
6. **Optional native-online retirement.** Deferred explicitly by the owner.
   Current native account/club code and models remain compiled/default-off.
   Removing them later needs serialization/backward-compatibility design,
   source changes, tests and a separately authorized Android release.
7. **Optional online restoration.** Not current product scope. Rebuild only
   from the [platform prompt](prompts/RECREATE-ONLINE-PLATFORM.md), with fresh
   secrets/infrastructure and actual API/security/SQL/deployment acceptance.
8. **Operational maintenance.** Back up the original upload key privately,
   retain R8/release evidence, verify supported Android/Play dependency changes
   when scheduling the next app release, and maintain policy parity.

## Repository-cleanup acceptance

- Canonical app, Android, website and retired-platform reconstruction documents
  replace contradictory historical prose.
- Release notes and licenses remain; immutable Android documentation/runtime
  assets remain exactly where the app/source expects them.
- Only Android development/release GitHub YAML remains.
- Offline generator/schema no longer rely on a deleted admin frontend.
- Android/site/config unchanged checks and existing AAB/APK hash verification
  are repository-only checks; **Android tests were intentionally not rerun**.
- No remote services are destroyed; removing deployment source does not prove
  Azure/Supabase/other resources are stopped or no longer charge money.

### Completed repository-only verification

- Markdown reduced from **100 to 18** files, including the four untouched
  Android documents; YAML reduced from **10 to 2** Android workflows.
- Parsed both workflows and syntax-checked all nine embedded Bash commands.
- Canonical Markdown targets and all 12 static HTML pages' local links/assets
  passed repository checks.
- Standalone seed `--check` passed: 61 workouts/66 movements, with the original
  schema preserved. This is the primary seed, not the expanded Android catalog.
- Git confirmed no staged/worktree changes under Android, the site or Worker
  config; Android baseline tree and both 1.2.0 signed hashes match.
- Git whitespace validation passed. No Android command, deployment, workflow
  dispatch, release, commit or push was performed.
