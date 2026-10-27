# ADR 0020 — Optional local energy estimates

Status: implemented Android slice; runtime verification is reported separately.

## Decision

Keep optional metabolic demographics in the device-only `LocalProfile`: bodyweight,
metabolic sex, age and its ISO reference date, height in cm, and usual resistance
intensity. Metabolic sex never derives from the independently selected Rx prescription.
All new serialized properties have defaults; strict legacy JSON remains readable.
No cloud account, upload, analytics event, or new dependency is introduced.

`EnergyEstimates` produces a versioned immutable `EnergyEstimate` with status,
active/gross calories, optional separate resting kcal/day, inputs, missing fields,
assumptions and source URLs. Saved workout JSON freezes it alongside the original
profile. A performed session duration may be recorded explicitly; otherwise only
complete, valid timed performed scores count. Save/start/end timestamps, prescribed
caps, programmed intervals, repetitions, lifted load and machine calorie scores
never become elapsed effort or calories. Mixed sessions with missing timed scores
remain unavailable unless the user records duration. Linked GPS results show no
second exercise estimate.

Room migration 8→9 adds nullable profile-snapshot and energy payload columns to
`live_tracks` without replacing data. The GPS service captures the account once,
at new activity creation. Finished activities freeze estimates both in the service
and maintenance-worker finish path. Legacy tracks without a snapshot never use the
current account: the UI information dialog discloses a 70 kg reference, and unknown moving time
remains unavailable. A persisted estimate remains unchanged if the activity sport
or current account is subsequently edited.

## Methods and evidence

Sources checked on 2026-10-23:

- https://pacompendium.com/ defines 1 MET as approximately 1 kcal/kg/hour and
  permits commercial use of unaltered MET values. This implementation contains
  an original tiny curated mapping, not a redistributed activity table.
- https://pacompendium.com/conditioning-exercise/: codes 02054 (3.5, general
  multiple-exercise resistance), 02050 (6.0, vigorous resistance), 02035 (5.0,
  moderate circuit). Circuit mapping is explicitly an assumption, not inferred
  physiological intensity.
- https://pacompendium.com/walking/: 17250 (3.5, pleasure walking);
  17080 (6.0, cross-country hiking).
- https://pacompendium.com/running/: 12020 (7.5, general jogging/free run);
  12140 (9.3, cross-country running as the trail-run reference).
- https://pacompendium.com/bicycling/: 01014 (7.0, general cycling).

All five persisted GPS sport IDs have explicit entries. These are coarse
reference activities, not measurements of actual terrain, grade, pack weight,
speed-dependent effort or individual physiology. Unsupported/custom sports still
remain unavailable rather than borrowing an unrelated activity.
- https://reference.medscape.com/calculator/846/mifflin-st-jeor-equation-calculator:
  adult Mifflin–St Jeor: `10*kg + 6.25*cm - 5*age + 5` (male) or `-161`
  (female). Requires all demographics and recorded age date. Age is the recorded
  snapshot, never recomputed against today's date.

Active kcal = `(MET-1)*kg*hours`; gross = `MET*kg*hours`. Daily resting kcal is
separate, not added to active calories. Missing demographics do not prevent a
weight-based exercise approximation but produce a visible warning. Missing
weight produces only a labelled 70 kg reference, not a personal estimate.
The adult Compendium covers 19–59; age 18 is disclosed as an adult approximation.
Known ages under 18 or over 59 suppress both exercise and resting output with an
unsupported-age state. Missing age assumes an adult and is disclosed.

## Limitations

### Distance-based running follow-up

New running/free-run/trail-run estimates with measured distance use
`running-distance-v1/mifflin-v1`: approximately `1 kcal * kg * km` of active
energy at average level-ground running cost
([Margaria et al., 1963](https://pubmed.ncbi.nlm.nih.gov/13932993/)).
Moving duration determines the implied average hourly effort and separate gross
energy, not extra active calories just for taking longer over the same distance.
GPS uses raw measured distance and the activity-start weight snapshot, not the
rounded display distance. Pure endurance running manually logged with performed
distance/time uses the same cost; mixed circuits do not borrow this rule.

This is a coarse average, including for trails: no terrain, gradient, wind or
individual economy multiplier is invented. Invalid/zero measured distance or
duration remains unavailable. Missing historical weight keeps the explicit
70 kg reference. Inputs persist distance and the cost coefficient. Already frozen
estimates retain their original method; running records without distance retain
the previous general-effort MET method. Other sports are unchanged.

Not calorimetry, diagnosis, a food prescription, an accurate measurement, or a
fitness-specific prediction. No heart rate, terrain, mechanical efficiency,
individual training response, or load-times-repetitions conversion is inferred.
No physical-device, SQLite migration, or instrumentation pass is implied merely
by source implementation.

## Compact display follow-up

Workout and GPS cards show only rounded active kcal and an accessible information/
warning icon. Gross energy and daily resting metabolism remain model facts, not
additional activity metrics. Unavailable/linked/unsupported estimates show a dash,
never a fabricated zero. The icon opens a short bilingual explanation including
the reference-weight or incomplete-account warning when relevant, and links to
Local account. Detailed MET/resting equations, applicability, sources, privacy
and snapshot limitations are available under Settings > Local account > About
calorie estimates, rather than repeated in every result.
