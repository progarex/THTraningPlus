# Android local energy slice handoff

## Producer and consumption

- Producer: `core/domain/EnergyEstimates` plus serializable `core/model/Energy`.
- Workout result consumer: `EnergyEstimates.forResult(result)`; returns frozen
  `result.energyEstimate` first. New saves freeze estimate and profile snapshot.
- GPS consumer: import `dev.trainingplus.core.database.energyEstimate`, then
  `track.energyEstimate()`. Do not supply current account values for old tracks.
- Shared public UI: `EnergyEstimateCard(estimate, spanish, modifier = Modifier,
  completeProfile: (() -> Unit)? = null)` in `feature:gps`; used by workout
  history as well. `ResultHistory` accepts the same optional callback.
- Navigation owner should wire callback to existing local account editor.

## Persistence

Room schema 9 is additive. Existing workout/profile JSON fields remain default
compatible. GPS profile is frozen when the service creates an activity; persisted
energy is frozen when finished by service or maintenance worker. Null legacy
snapshots deliberately stay null. `performedDurationMinutes` is an optional
draft field; saves validate 1 second–1440 minutes and store performed seconds,
never derive effort from saving timestamps.

## UI automation hooks

- Profile tags: `profile-age`, `profile-age-as-of`, `profile-height`,
  `profile-metabolic-sex-MALE`, `profile-metabolic-sex-FEMALE`,
  `profile-metabolic-sex-unspecified`.
- Energy tags: `energy-information`, `energy-complete-profile`.
- English headings/actions: “Optional metabolic profile”, “Estimated energy”,
  “How this estimate works”, “Complete local account”.
- Recorded duration: “Actual session duration in minutes (optional)”.

## Test sources and limits

`EnergyEstimatesTest` covers net/gross/RMR separation, Rx independence, resistance
intensity, actual-duration-only behavior, missing demographics/reference weight,
unsupported age, linked-GPS non-duplication, incomplete blocks, strict old JSON,
and persisted snapshots. `EnergyMigrationTest` covers additive 8→9 migration,
legacy null snapshots, original payload preservation and snapshot/frozen energy
reopen. Released migration paths now include version 8→9.

No Gradle command is run by this producer to avoid concurrent builds; the
coordinator owns serialized domain, compilation and emulator verification.
Source editor diagnostics alone are not a compilation or physical-device pass.
See ADR 0020 for verified formulas, curated source codes and model limitations.
