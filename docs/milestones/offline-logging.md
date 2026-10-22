# Offline profiles, workout results and personal records

## Delivered behavior

- A branded welcome/loading surface uses the original bundled splash mark and
  horizontal logo from the supplied Android asset pack. Startup errors show a
  retry action rather than allowing access to incompletely loaded data.
- The first launch requires creation of one device-local account before library
  or result navigation appears. The profile contains a display name, default
  male/female Rx prescription and optional bodyweight. No email, password,
  network request or cloud identity is created. Settings exposes the profile
  for editing. Historical results retain the profile/Rx snapshot used at save.
- Library prescriptions now expose **Log result**. One score card is generated
  for each block, routed by its effective score type. All 13 score types are
  supported, including capped finishes, load sets and interval lists.
- Time entry uses right-to-left digits; count/load steppers have 56 dp targets
  and repeat while held. Load units are converted to kg; distance supports
  metres/km/miles and is stored as metres. Original prescription fields are
  visible without re-entering them.
- Each block records Rx/Scaled/Rx+. Modified results require an explicit
  description of changed movements/reps/loads; differing descriptions are
  isolated for PR comparison. RPE is optional (1-10); notes start collapsed;
  the result date defaults to today and can be edited.
- Draft edits are written to Room on IO. Back retains a draft, library entries
  offer resume, and discard requires confirmation. The draft captures its load
  unit so a later Settings change cannot reinterpret numeric inputs.
- Saving validates all blocks, writes a frozen prescription/profile/result and
  removes the draft in one transaction. The UI waits for durable success before
  showing the result history; duplicate submissions are disabled during save.
- Results show score summaries and per-block historical PR badges, with repeat
  logging and confirmed deletion. Last/PR targets appear on the score form.
  Deletion and backdated entries recompute records from persisted results.

## Comparison contract

PRs compare the same workout/benchmark identity, frozen block prescription,
block index, division, modification description and Rx standard. Relative-load
workouts require bodyweight in the local profile; differing bodyweights do not
share their PR bucket. Profile edits do not rewrite past performances.

- TIME: lower time wins.
- TIME_OR_REPS: finished beats capped; then lower time or greater capped reps.
- ROUNDS_REPS: greater total reps; DEATH_BY uses triangular completed-round
  totals and the next round's size to validate extra reps.
- ROUNDS/REPS/CALORIES/DISTANCE/LOAD: greater wins.
- LOAD_SETS: highest completed prescribed-rep set load; volume never breaks ties.
- EACH_ROUND_REPS: greater sum wins; EACH_ROUND_TIME: lower average wins.
- DISTANCE_TIME: distance, elapsed time and pace are recorded without automatic
  PR ranking, as previously confirmed by the user.
- COMPLETION: recorded without a PR ranking.
- Exact ties are not new PRs. The first valid rankable result establishes a
  baseline PR. Badges mark records achieved at that point in dated history,
  not exclusively the one current best score.

## Persistence

Room schema 5 adds `local_profile`, `training_results` and `log_drafts` using an
explicit additive 4-to-5 migration. Existing settings and library/import marker
remain intact. There is no destructive fallback. Earlier legacy reset behavior
remains the explicitly approved policy in ADR 0009; this update does not reset
any new-model results.

Results and drafts are serialized typed Kotlin models, not legacy movement
actuals. Completed result validation rejects impossible times, extra reps
outside their round, excessive EMOM rounds, nonfinite/nonpositive quantities,
incomplete set/interval lists and out-of-range RPE. Future dates are rejected at
save; a later device-clock change does not make saved history unreadable.

## Still outside this delivery

The account is not authentication, encryption, remote backup or multi-account
support. Data remains device-local, with Android system backup disabled.
Uninstalling/clearing application data removes it.

This delivers manual logging and offline result/PR history, not the complete
M1-M3 specification. The subsequent [Home/GPS delivery](home-gps.md) adds a
custom-workout builder and GPS prefills. Timer/round-counter, charting,
share/export, bodyweight history, estimated-1RM tracking and
per-movement structured scaling editors remain separate work. The current
scaling description is explicit and conservative, not an automatic substitute
or equipment-equivalence inference. The equipment proposal remains unapplied.

## Verification

- Debug APK and R8/resource-shrunk unsigned release APK build successfully.
- Android lint, app detekt without a baseline, and relevant model/domain/
  database/workout ktlint checks pass.
- 21 JVM tests pass: 12 new score/PR tests, four library tests and five settings
  tests. The score suite covers all 13 variants and serialized round-trips,
  time/cap validation, round boundaries, unit conversion, comparison direction,
  ties, backdating, result deletion effects and prescription/division isolation.
- Ten Room/database tests pass on API 26 and API 35, including additive migration to
  schema 5, profile/draft/result reopen persistence and transaction rollback on
  duplicate result insertion.
- All 11 app instrumentation tests pass on API 26 and API 35, including the new first-run
  account gate, account editing, draft resume, score/PR save, recreation,
  invalid-time rejection and an all-13-score-type UI routing test.
- After the final formatted time-field/accessibility refinement, all three
  directly affected logging/routing tests passed again on API 26. The complete
  21-test device suite then passed on API 35 with the final code.
- Actual APK manually exercised offline: create account, log Fran at 4:32,
  save, force-stop the process, relaunch and reopen Results. The profile,
  result and PR were loaded from Room. Account, score and result screenshots
  were captured from the emulator and checked visually.
- The source seed remains unchanged at SHA-256
  `F2A3DA48FFF14272C9BB7B0A1D1A7EBC71317E014718D0366FB0C5E7D6C431EC`.

Hosted CI remains deferred under the previously approved local-validation
exception. This is not a claim of the complete specification's screenshot
matrix, charting, timer/GPS or 100% scoring branch-coverage acceptance.
