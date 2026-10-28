# Local Health Connect and four-language support

## Data boundary

OpenTraining+ reads completed exercise sessions and their available distance,
heart-rate, active-calorie and step records from the phone's Health Connect
store. This integration is read-only. It does not use a Garmin account, a
wearable cloud API, a server, direct Bluetooth access, advertising identifiers,
background health reads or exercise-route access.

Garmin Connect and other source applications can use their own cloud services
before publishing data to Health Connect. OpenTraining+ cannot change those
applications' behavior. Garmin compatibility must be checked on a real device;
Health Connect availability alone does not establish that a provider publishes
every supported record type.

Raw supplementary health readings remain in the separate health cache.
Completed activities also create source-tagged journal results with measured
duration/distance and a short description such as "Source: Garmin". Journal
results keep provider identity internally for updates and duplicate prevention;
package names are not shown as source labels. Health-derived results and
generated workout templates are excluded from normal data exports and AI prompts,
including dependent program metadata in backups.
As explicitly requested for 1.2.0, users can preview, save and share a summary
image or video of an imported result with measured metrics and source attribution.
Nothing is sent automatically; the receiving app's policy applies after sharing.
Android cloud backup and device transfer remain disabled. The in-app policy
and public policies in `apps/site` describe the same boundary.

## User experience

- Connecting is optional and requires the user's Health Connect consent.
- After connection, refresh automatically when the app enters the foreground.
- A refresh/status action beside the header's "On device" indicator also
  refreshes on demand. Refresh must not block the rest of the journal.
- Show completed activities and source attribution. Do not construct workouts
  from all-day steps or calorie totals.
- Show no more than four supplementary metrics: average heart rate, peak heart
  rate, provider-reported active calories, and session-window steps.
  Preserve these available readings in source-owned journal entries, including
  non-running/non-walking activities, and show them on result details and the
  latest-workout card. Missing readings remain absent; reported zeroes remain
  actual zeroes.
- Missing and unavailable values are not zero. Do not add a device calorie
  estimate to the app's own calorie estimate or treat exercise-machine calorie
  scores as energy expenditure.
- Runs and trail runs with positive distance use the existing Free run
  workout; walks with positive distance use Walk. Running without distance is
  not saved as Free run: it uses the source activity name and available duration.
- Other activities reuse a unique, compatible same-name workout (ignoring case
  and repeated whitespace), or get a new local duration-only workout. Repeated
  activities reuse that template. Do not invent missing reps, loads or rounds.
  If a generated template is edited into an incompatible workout, preserve it
  and create a separate compatible template. Ordinary refreshes and source
  deletion do not prune saved templates.
- Free run and Walk PRs compare average elapsed-time pace only when the two
  measured distances differ by no more than 1% of the shorter distance.
  Separate distances and different workouts are not ranked against each other.
  Duration-only imported activities remain unranked.
- Personal Bests also considers standard running distances inside longer
  imports, including 1 km, 5 km and 10 km, plus the longest complete run.
  Read optional Health Connect exercise laps and source-filtered distance
  intervals using the existing exercise/distance permissions; do not request
  routes, coordinates or another permission.
  Use the fastest continuous elapsed-time window, keeping pauses and refusing
  to bridge missing intervals or sum overlaps. Recorded distance boundaries
  give measured times. Interpolation is permitted only within intervals no
  longer than 1 km and is explicitly labelled as estimated in Personal Bests.
  A single 12 km total never produces guessed 1/5/10 km times from average pace.
  Eligible whole-run records still use their actual complete elapsed time.
  If the distance aggregate is missing, measured lap lengths may supply the
  total only when every lap has a length and the laps continuously cover the
  complete session. Partial laps never invent a whole-run distance.
  Records retain the short source name and link back to the journal activity.
- Results contains only List, Calendar and Personal Bests. Import management
  and the source activity list live under Settings > Health Connect; the top
  sync icon remains available and Back returns to the originating screen.
- The language setting is one dropdown with native language names, selected
  state and persistent selection, rather than one button per language.
- Do not infer strength scores or program completions from a wearable session.
  Manual results are never overwritten. An explicit link to a manual result
  replaces the automatic copy instead of counting both; PRs are recalculated.
  Similar records explicitly linked to different manual results are not merged.
- Disconnecting stops reads. Removing imported data does not delete the source
  records. Disconnect-and-remove also deletes automatic journal entries and
  unused health-generated templates, leaving manual results unchanged.
  Deleting an automatic journal result suppresses its source import and known
  mirrors. Delete all local data must also disable automatic importing.

## Import integrity

Persist source record identities and timestamps. Commit a page of changes and
its next checkpoint atomically; cancellation must not advance a checkpoint past
uncommitted data. Initial reads must establish their change checkpoint before
enumerating records. Handle pagination, source updates and deletions, expired
tokens, partial permissions, revocation and foreground cancellation.

Repeated refreshes must be idempotent. Exact record identity handles repeated
imports; source selection and conservative session matching handle overlapping
phone/watch data. Never sum overlapping providers indiscriminately. Local
removal must not immediately re-import a suppressed activity. Source deletion
must remove imported measurements without deleting user-authored workouts.

Schema upgrades must preserve the existing version-11 journal, including
results, routes, preferences, custom workouts and program progress. Retain the
old Room schemas and test the upgrade rather than relying on destructive
migration fallback.

Automatic journal reconciliation and the provider checkpoint commit in the
same transaction. Provider updates retain result identity; source deletion and
exercise-permission revocation remove source-owned automatic results without
deleting manual results. Revoking distance access removes distance-based scores
and their PR eligibility immediately. A local profile is required for journal
entries; missing-profile failures must leave both the import page and its
checkpoint uncommitted and show an actionable setup message.

Schema 13 adds only a nullable derived-running-efforts payload to the private
health cache. Keep the version-12 schema and apply the non-destructive 12-to-13
migration; old rows have no invented splits. Journal provenance stores the
four optional readings and derived standard-distance efforts, not raw samples
or routes. Distance revocation clears cached efforts and removes their record
eligibility even if the next provider read fails; other metric revocations
also remove the corresponding journal readings.

## Static feature pages

The English, Spanish, Catalan, Italian and French landing pages include a
Health Connect feature card and wearable FAQ. They describe optional read-only
imports, short source attribution, the four supplementary measurements,
foreground/header refresh, Android/provider requirements, user-initiated summary
image/video sharing, and exclusion from data exports/AI. Garmin support is conditional on Garmin Connect
publishing compatible records; the pages do not promise a direct Garmin
account connection or control over Garmin's own cloud.

## Languages and content

Supported app languages are English (`en`), Spanish (`es`), Catalan (`ca`) and
Italian (`it`). Bundle translations and OCR language data; no runtime
translation service or language-model download is part of this feature.

Coverage includes navigation, notifications, errors, permission explanations,
accessibility labels, activity metrics, sharing renderers, help/privacy,
movement search/parser aliases, bundled workout instructions and the complete
program/session/progression/rest/safety text.

Preserve stable content IDs, benchmark names, prescriptions, canonical units,
historical snapshots and user edits. New translations must also apply to
existing installations. Never rewrite a score because the display language
changed. User-authored and imported free text remains as authored unless the
user supplies a translation.

## Implementation checkpoint

The complete coverage described above is the target, not a claim that every
screen is finished.

- The top sync action is implemented immediately beside "On device": a refresh
  icon when idle, a disabled spinner while refreshing, and a warning after a
  failed refresh. Connected taps refresh; disconnected/error taps open setup
  or status. Accessible descriptions follow the selected language.
- The localized Health Connect screen preserves its Activity context so the
  permission launcher remains available. Android tests cover opening setup in
  Catalan and Italian as well as the four header states.
- Catalan/Italian bundled workout and program projections have exhaustive
  catalog, prescription/identity, user-edit preservation and search tests.
  Recursive phrase searches cache failed matches as well as successful ones,
  avoiding exponential startup work without changing translation results.
- Automatic journal regression tests cover running/trail/walking mapping,
  actual persisted PR counts, missing distance, compatible name reuse, edited
  template collisions, idempotency, source updates/deletions, manual links,
  suppression, atomic rollback and backup exclusion.
- Debug app/test assembly, domain/health/workouts unit suites, Health Connect
  Android lint and modified-module formatting checks pass.
  Seventeen database Android tests, eight header/setup/source-label/metric tests and
  the Android catalog/search-index test pass. The latter requires packaged
  catalog search indexing to finish within ten seconds.
- The final APK reached usable Home in approximately ten seconds on the
  software-rendered API-36 emulator with the upgraded journal, and tapping
  the top icon opened Health Connect setup. This is not a physical-device
  performance benchmark.
- The five static landing-page locales passed browser checks at mobile and
  desktop widths (ten configurations), including the feature card, four
  bullets, wearable FAQ link, metadata, Garmin disclaimer and no horizontal
  overflow. Deployed to the existing Cloudflare Worker on 2026-10-28
  ([live feature](https://opentrainingplus.opentrainingplus.workers.dev/en/#health-connect),
  version `f8982f7d-6d95-4759-8aa8-4c9abe098a5e`). Production checks passed
  for all ten locale/viewport combinations and all five privacy pages; the
  live English HTML also matched the local asset byte for byte.
- Eight running-effort domain regressions and four real Health Connect SDK
  lap/distance-record mapping tests cover a 12 km import, 1/5/10 km records,
  longest distance, estimated boundaries, whole-run-only and missing-length
  inputs, coarse intervals, pauses, gaps, overlaps and invalid input.
  Persistence tests cover the version-12 upgrade, supplementary journal
  readings, derived records and permission revocation.
- Actual-app UI acceptance verified all three Results views, import management
  inside Settings > Health Connect and return navigation, all four dropdown
  choices, menu dismissal, and Catalan selection surviving a cold restart.
  The original English selection was restored afterwards.
- The version-11 fixture upgraded to version 12 with all original journal
  tables unchanged except the derived library search text and its marker.
  All 559 original workout payloads, identities and visibility flags were
  separately verified unchanged.

Still unfinished: full four-language UI coverage outside the migrated
program/library/health surfaces, end-to-end provider permission/change-token
acceptance, and visual OCR/share/notification acceptance. In particular, some
logging, results, dashboard, profile, timer, scanner and data/support labels
still use English/Spanish-only branches. This work is not release complete;
the physical-device and publishing gates below also remain open.

## Verification and release gates

Automated checks must cover:

- Room version-11 upgrades without journal loss.
- Duplicate imports, updates, source deletion, suppression and cancellation.
- Missing and partial metrics, source attribution and calorie non-duplication.
- Permission denial/revocation and unsupported Health Connect devices.
- Exclusion of health data from data exports/AI, with only explicit previewed
  image/video sharing enabled, including restored Studio background choices.
- All four locales and complete built-in-content coverage, preserving numeric
  prescriptions and IDs.
- Privacy text parity between app and website.
- Existing English/Spanish behavior and legacy import compatibility.

External gates, not satisfied by unit tests or an emulator:

- Verify actual Garmin-to-Health Connect records on a physical Android device.
- Review Catalan/Italian fitness and safety terminology with native speakers.
- Inspect large-text/TalkBack layouts and generated image/video overlays.
- Complete the Google Play Health apps/data-type declarations, review Data
  safety against actual behavior, and publish the updated privacy pages.

## Official references

- [Health Connect setup](https://developer.android.com/health-and-fitness/health-connect/get-started)
- [Reading data and history limits](https://developer.android.com/health-and-fitness/health-connect/read-data)
- [Aggregating source-filtered data](https://developer.android.com/health-and-fitness/health-connect/aggregate-data)
- [Change-token synchronization](https://developer.android.com/health-and-fitness/health-connect/sync-data)
- [Source attribution](https://developer.android.com/health-and-fitness/health-connect/ui/data)
- [Google Play declarations](https://developer.android.com/health-and-fitness/health-connect/publish)
- [Garmin Health Connect support](https://support.garmin.com/en-US/?faq=JToBEy0jfe6pIygark2Ui5)
