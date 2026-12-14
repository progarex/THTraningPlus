# OpenTraining+ 1.5.4

Version code: **15**

Prepared: **2026-12-14**

## Google Play release notes

Paste the block below into Play Console → Release → Release notes. Each
language is under the 500-character limit (en-GB 416, es-ES 468, ca 440,
it-IT 458).

```text
<en-GB>
- New Quick Journal, first on Home: log today's training without building a workout first.
- Add Warm-up, Strength sets, Superset or Workout blocks (For Time, AMRAP, EMOM, Tabata); a new set copies the last one.
- Search movements or create your own on the fly.
- A PR badge shows when a set beats your best load or estimated 1RM.
- Each day saves to History; reopen it to edit.
- New workout now sits in More tools.
</en-GB>
<es-ES>
- Nuevo Diario rápido, primero en Inicio: registra tu entrenamiento de hoy sin crear antes un entrenamiento.
- Añade bloques de Calentamiento, Series de fuerza, Superserie o WOD (For Time, AMRAP, EMOM, Tabata); cada serie nueva copia la anterior.
- Busca movimientos o crea los tuyos al momento.
- Insignia PR cuando una serie supera tu mejor carga o 1RM estimado.
- Cada día se guarda en el Historial y se puede reabrir.
- Nuevo entrenamiento pasa a Más herramientas.
</es-ES>
<ca>
- Nou Diari ràpid, primer a l’Inici: registra l’entrenament d’avui sense crear abans un entrenament.
- Afegeix blocs d’Escalfament, Sèries de força, Supersèrie o WOD (For Time, AMRAP, EMOM, Tabata); cada sèrie nova copia l’anterior.
- Cerca moviments o crea'n de nous al moment.
- Insígnia PR quan una sèrie supera la teva millor càrrega o 1RM estimat.
- Cada dia es desa a l’Historial i es pot reobrir.
- Nou entrenament passa a Més eines.
</ca>
<it-IT>
- Nuovo Diario rapido, primo nella Home: registra l’allenamento di oggi senza crearne prima uno.
- Aggiungi blocchi Riscaldamento, Serie di forza, Superserie o WOD (For Time, AMRAP, EMOM, Tabata); ogni nuova serie copia la precedente.
- Cerca movimenti o creane di nuovi al volo.
- Badge PR quando una serie supera il tuo miglior carico o 1RM stimato.
- Ogni giornata si salva nella Cronologia e si può riaprire.
- Nuovo allenamento ora è in Altri strumenti.
</it-IT>
```

## Behavior

### Quick Journal

- New first tile on Home (**Quick Journal** / Diario rápido / Diari ràpid /
  Diario rapido), followed by Find workout and More tools. **New workout** is
  now the first tile inside More tools.
- Log-first: a day is a list of Warm-up, Strength sets, Superset and Workout
  (For Time with cap, AMRAP, EMOM, Tabata/other) blocks. No routines,
  templates or repeat.
- Adding a block or a movement row opens the movement picker straight away.
  The picker searches the catalogue and creates movements on the fly
  (`user-…` keys). Tapping **Add block** closes the keyboard first.
- A new set copies the previous load and reps and stays unconfirmed; on save,
  unconfirmed sets are offered to be marked done.
- Number fields use the decimal/number keyboard and select their content on
  focus.
- **PR** badge when a set beats every earlier result for that movement (max
  load or estimated 1RM). Journal WOD blocks never count as PRs: each journal
  day is a one-off workout.
- Saving writes one History result per date (`journal-<date>`); saving again
  updates it. History opens journal results in Quick Journal.
- The unsaved canvas survives restarts (Room table `journal_days`, database
  15 → 16 migration). Future dates are not selectable.
- Deleting a block offers Undo; Undo is ignored after the date changes, and a
  repeated Undo restores the block under a new id.
- Changing a row's unit clears the amount typed for the old unit.
- A saved day reopens in the user's kg/lb unit (225 lb stays 225 lb).

### Backups and sharing

- User-created movements travel in full backups, results files and shared
  single workouts that use them (`movements`, exchange schema 5). Import adds
  missing movements and keeps existing keys unchanged.

No new permissions.

## Verification

- Unit tests for all modules, debug and release lint, ktlint and detekt
  passed; R8 and resource shrinking ran for the AAB and APK. Quick Journal
  adds domain, editor, history, resource-parity and movement tests, including
  new ones for undo-by-date, repeated undo, unit change, lb reopening and
  journal WODs not being PRs.
- **Database device tests: 47 of 48 passed** on Android 16 (API 36 emulator).
  `ExchangeRoundTripTest.unsafeProgramReplacementCannotInvalidateFollowedProgress`
  fails identically on 1.5.3 (pre-existing).
- **App UI tests: 126 of 130 passed in the full run**, including all 4 Quick
  Journal scenarios (the 45-second example session with 3 blocks reaching
  History, PR shown / not shown, pending sets and re-save updating the same
  result). Of the 4 failures, 3 passed when rerun alone (ActivitySummary,
  Competition paused-discard, WorkoutLibrary language recreation).
  `ScoreRoutingUiTest.allThirteenTypesRouteToOnlyTheirRequiredScoreFields`
  ("Load (kg)" field) fails identically on 1.5.3 (pre-existing).
- A real **original-key signed 1.5.3 → 1.5.4 upgrade** installed in place on
  Android 16; the app reported 1.5.4 (15) and launched without a crash.
- APK and AAB are signed with the existing upload certificate. Package
  `dev.trainingplus.journal`, **1.5.4 (15)**, minSdk 26, targetSdk 36. APK
  16 KB alignment passed. Permissions are identical to 1.5.3.

## Signed artifacts

Original upload certificate SHA-256, unchanged:
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`.

Files are in the ignored repository `build/` directory:

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.5.4-15-signed.aab` | 45417515 | `7be3533dcd1d621c42bcf0134af4e48f5071622285f63b24d7f0a3053fa7e786` |
| `OpenTrainingPlus-1.5.4-15-signed.apk` | 83657227 | `c19dc3db318549d588a169d20c37372eb4fbfa0d97e72822547b7d43409cf4a2` |
| `OpenTrainingPlus-1.5.4-15-mapping.txt` | 102712259 | `1f3ef49cf596c2211b5f7906ad5b70093a7f309cda5c525b3e2b98efe291fbd8` |
