# Dashboard sprint validation report

Role: QA Lead

## Decision

**Engineering handoff only; release sign-off withheld.** Local automated
validation is not a substitute for the complete acceptance/device matrix.
No hosted CI run, physical-device session or golden-image approval is implied.

The [QA plan](dashboard-sprint.md) and
[architecture decision](../adr/0010-dashboard-search-sharing-calendar.md)
preceded implementation. See the
[English/Spanish release notes](../milestones/offline-dashboard-sprint.md).

## Automated evidence

| Gate | Result |
| --- | --- |
| Debug APK | PASS |
| Minified/resource-shrunk release APK | PASS; unsigned artifact, not a store release |
| Android lint, app detekt, repository ktlint checks | PASS |
| Domain JVM tests | 38 passed |
| Share privacy/elevation JVM tests | 14 passed |
| Added domain algorithm line coverage | 168/172 lines, 97.7%; 90% gate passed |
| Room migrations | Versions 1 through 6 to schema 7 exercised, including original pre-Room SQLite |
| API 26 emulator | 18/18 app tests and 21/21 database tests passed |
| API 35 emulator | 18/18 app tests and 21/21 database tests passed |
| Clean API 35 visual rerun | 1/1 screenshot-matrix test passed with native foreground-window guard |
| Real APK deep link | GIRL link opened the blank-query library with 30 results |
| Actual process death | Background STOPPED/saved task, terminate exact app PID, reopen through Recents: `dominada`, Girls and the same 14 matches restored |

Coverage is deliberately scoped to the added formatter, search, session-fact and
weekly-period algorithm classes; it is not 97.7% coverage of the Android app.

Device suites exercise account onboarding, typed logging, drafts, PR rules,
custom GPS workouts, locked-screen recording, interruption/recovery, notification
finish, migration preservation, SQL aggregate updates, indexed month queries,
fixed historical dates/zones, midnight crossing and backfill idempotence.

Sprint UI coverage includes blank-query category selection, bilingual movement
search, rotation restoration, five share surfaces across the dashboard/logging
tests with explicit loaded-session ID assertions, deletion while sharing,
readable PNG/FileProvider export with temporary
read permission and an ACTION_CHOOSER intent, and idempotent 2,000-result fixtures.
The chooser intent is intercepted in the automated export test: this verifies
the outgoing Android contract, not successful delivery to another application.

The final ID-specific share assertions were rerun on API 35 after the complete
API 26 regression run. The API 26 run covers the same sharing behavior without
those last diagnostic tags/assertions.

No confirmed P0/P1 remains in the executed local checks. Untested acceptance
criteria are not thereby cleared. Test integration fixes included preserving
the external Room writer until multi-instance invalidation is delivered,
selecting the actual shared session rather than relying on semantics order,
and waiting for keyboard/inset changes before a lazy-list activity tap.
The API 35 emulator displayed a native System UI ANR, including during initial
captures. Those obstructed captures were rejected. After reboot/recovery, the
screenshot matrix was rerun with a foreground-package guard that rejects native
dialogs; all 16 clean captures were retained and visually inspected. This is
not a passed performance run.

## Screenshots

Device captures cover Last workout, Your week, calendar and day sheet in
English/Spanish and light/dark: 16 combinations per executed device.
The Spanish modal close label is asserted, not inferred from translated
background content. Final API 35 images are from the separate clean visual
rerun; its latest HTML test report contains one matrix test, not the earlier
18-test full-suite run. Full-run logs are retained with this session's QA
evidence.

Gradle collects images from the instrumentation `additionalTestOutputDir` into
`app/build/outputs/connected_android_test_additional_output/`; CI uploads that
directory. This survives test APK removal. These are reviewable device captures,
**not Roborazzi/Paparazzi golden-comparison tests**.

Visual inspection caught and fixed an English close label inside Spanish
dialogs and captures taken before the day sheet's first drawn frame.

## Acceptance status and remaining gates

| Area | Local evidence | Not yet accepted release-wide |
| --- | --- | --- |
| AC1: sharing | Five surfaces, offline reads, all-score formatter tests, strength total, privacy geometry/elevation rules, deletion, PNG/chooser contract | Visual approval for every score/preset/aspect; mid-range opening latency under 500 ms; real receiver handoff and rapid-tap/process-kill exploration |
| AC2: instant filters | Blank Girls gives 30, toggle back to All, bilingual movement matching, combinations/sorting in domain, rotation, real deep link, stopped-process death restoration | Hardware threshold under 300 ms; complete equipment filtering awaits approved source metadata |
| AC3: dashboard | SQL periods/day/sport aggregates, equivalent weekday windows, zero baseline, locale boundaries, GPS distance replacement, frozen dates/zones, live save/delete updates | Full manual week-boundary/date/timezone charter and matrix |
| AC4: calendar | SQL month/day aggregation, chronological day sheet/sharing, fixed start day, updates, locale labels and keyboard-focusable cells | Three-month visual/count audit, TalkBack session, measured greater-than-55-fps paging with 2,000 results |
| Device matrix | API 26 and 35 emulator runs; EN/ES light/dark captures, offline operation | API 30/34, small/large/tablet-foldable matrix, en-GB UI, 200% fonts, flaky-network matrix |
| Process | Kickoff ADR, test plan, release notes, local integration branch | Requested feature-per-branch PRs, Lead PR review, hosted green CI and published coverage |

The three requested 45-minute exploratory charters have not been performed.
Semantics and formatter/unit assertions do not constitute TalkBack or
full visual acceptance. No performance threshold is marked PASS without a
representative measurement.

## Known limitations

- The supplied library has no approved equipment metadata. The filter explicitly
  offers "Not specified"; it does not invent an equipment mapping.
- Historical manual sessions preserve their selected date and flag derived
  metadata. Missing start time/duration is not fabricated.
- Old routes have no altitude samples; ascent stays unavailable. New ascent
  requires sufficient contiguous, reliable readings.
- The optional session API is an additive schema contract only: this repository
  has no Azure Functions session deployment to change or validate.
- GPS cannot promise survival after force-stop, reboot or OEM battery killing.
- GPS time uses the existing active recording timer, excluding interrupted
  intervals. Motion-based moving-time classification/automatic pause is not
  implemented; strict moving-time acceptance is still open.

## Reproduction

From `apps/android`, with JDK 17 and the Android SDK configured:

```powershell
.\gradlew.bat :core:domain:jacocoTestCoverageVerification :core:domain:jacocoTestReport :feature:share:testDebugUnitTest
.\gradlew.bat lintDebug :app:detekt ktlintCheck :app:assembleDebug :app:assembleRelease
.\gradlew.bat :core:database:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

Set `ANDROID_SERIAL` to select one emulator; serial device execution avoids
unrepresentative host contention. Debug Settings -> Load QA fixtures adds marked
results and a geographic privacy zone; do not use this QA dataset as real
athlete history.
