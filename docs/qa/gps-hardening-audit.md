# GPS baseline audit

Role: Location Engineer / Android Lead

Audit recorded before implementation of the new workstream.

| Baseline observation | Required action |
| --- | --- |
| Location FGS type and fine/coarse/FGS/location-FGS/notification permissions already declared | Preserve; assert merged manifest; no background-location permission |
| LocationManager requests fixed 2 s / zero-distance updates | Replace with high-accuracy Fused, sport intervals and minimum distance |
| User entry point has no visible-lifecycle guard | Reject user starts outside a resumed/visible Activity; test API restrictions |
| Location and notifications requested in one launcher | Separate ordered explanation/location/notification steps |
| Already-granted location can skip notification request; denial conflates permissions | Request separately; explain denial without claiming location was denied |
| No SettingsClient resolution or warm-up gate | Add resolution and <=20 m / 30 s foreground warm-up |
| Service returns START_NOT_STICKY and restart requires manual action | Sticky recovery with persisted active ID and Room reconciliation |
| Points written transactionally one at a time | Retain bounded one-point durability; persist state/timing atomically |
| elapsedMs is active timer, not measured moving time | Add distinct moving, manual-pause and auto-pause facts |
| STOP immediately finishes, including notification | Pause first; confirmed finish in app; notifications cannot finish silently |
| No persisted manual pause, undo discard or long-pause policy | Add state machine, undo window, 2 h reminder and 24 h finalization |
| Completed tracks require navigating into a manual log; no summary map | Add independent GPS Activity Summary and Studio sharing without fabricated WOD scores |
| No physical field evidence | Keep distance/locked/Doze/battery acceptance open until measured |

The service already uses a partial wake lock, accuracy/age/speed/gap guards and
Room cross-instance invalidation. Preserve these protections where applicable.
Re-evaluate additional findings during implementation and append verified fixes
to the final QA report; do not label this a vulnerability/security audit.

## Engine implementation follow-up

Role: Location Engineer

The engine now replaces LocationManager with Fused, implements the five-state
machine, one-point atomic persistence, five-second accounting checkpoints,
DataStore/Room reconciliation, segmented recovery, separate moving/pause facts,
undo tombstones and persistent pause maintenance. Exact thresholds and timing
semantics are recorded in ADR 0012. Schema 7 remains intact; schema 8 is additive.
Finish notifications open confirmation rather than invoking the finish action.
EN/ES service errors and notification labels are resources.

This is an implementation inventory, not a passed-test claim. Compilation and
instrumentation are serialized by the Android Lead. UI permission/warm-up,
summary/private map and notification intent handling remain owned by the lead;
the pre-code plan and physical/release gates above still apply.

Focused verification: 16 GPS-engine and SessionFacts JUnit assertion tests
passed using the installed Kotlin compiler directly (no Gradle). This checks
the pure policies/timing only, not Android service compilation or device behavior.

Permission-revocation follow-up: foreground Pause/confirmed Finish/Discard/Undo
now have a Room-only path when no live service or precise permission exists.
Offline undo restores manual pause; recording facts and route points are
unchanged. A live writer is detached before the fallback transaction. Twenty
pure GPS/interrupted-command/timing tests passed through the direct Kotlin/JUnit
runner. Added `InterruptedControlsTest` for Room round-trip fact preservation
and rejecting service starts; Android instrumentation remains pending the
lead's serialized run. `SessionIndex.rebuild(database)` remains the metadata
reindex API.
