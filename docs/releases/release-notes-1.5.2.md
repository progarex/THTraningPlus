# OpenTraining+ 1.5.2

Version code: **13**

Prepared: **2026-12-09**

## Google Play release notes

```text
<en-GB>
- Discard a competition recording with confirmation, without saving a partial clip.
- Restart the whole recording with a fresh video and reset workout timer.
- Overlay text now follows the selected left or right edge.
- Tighter spacing between name/workout, timer and bottom-right logo.
- Turning off a background also hides its orange accents.
</en-GB>
<es-ES>
- Descarta una grabación de competición con confirmación, sin guardar una toma parcial.
- Reinicia toda la grabación con vídeo nuevo y reloj reiniciado.
- El texto se alinea al borde izquierdo o derecho elegido.
- Menos espacio entre nombre/entrenamiento, reloj y logo inferior derecho.
- Sin fondo tampoco aparecen los adornos naranjas.
</es-ES>
<ca>
- Descarta una gravació de competició amb confirmació, sense desar una presa parcial.
- Reinicia tota la gravació amb vídeo nou i rellotge reiniciat.
- El text s’alinea a la vora esquerra o dreta triada.
- Menys espai entre nom/entrenament, rellotge i logotip inferior dret.
- Sense fons tampoc hi ha adorns taronges.
</ca>
<it-IT>
- Scarta una registrazione gara con conferma, senza salvare una ripresa parziale.
- Riavvia l’intera registrazione con un nuovo video e timer azzerato.
- Il testo segue il bordo sinistro o destro scelto.
- Meno spazio fra nome/allenamento, timer e logo in basso a destra.
- Senza sfondo scompaiono anche gli accenti arancioni.
</it-IT>
```

## Behavior and safety

### Discard and whole-take restart

- Discard recording and Back during an active take open the same confirmation.
  Keep recording dismisses it without stopping, resuming or resetting the take.
- Confirmed discard first persists the intent in the existing attempt JSON.
  CameraX is stopped and allowed to finalize/release its descriptor before the
  unpublished MediaStore row and that attempt's metadata are removed.
- Discard never publishes the canceled video or invokes the saved-video callback.
  Its elapsed video/workout times reset, including cancellation during camera
  preparation or while paused. Previously saved or linked videos are protected.
- **Restart intentionally no longer keeps the old take as a partial clip.**
  Its confirmation explains that the entire current take will be deleted.
  The new take receives a fresh video/attempt ID, retains setup/overlay choices,
  and resets the workout timer to Ready. Press Start workout timer when ready.
- Interrupted deletion is retried during recovery, including after the file was
  removed but metadata cleanup did not finish. Storage/deletion failures remain
  explicit and prevent automatic restart. Leaving the foreground cancels a
  pending automatic restart; recording is not started in the background.
- Existing attempts without the optional discard-intent field decode normally.
  No SQLite schema migration or permission changes are needed.

### Alignment and compact overlays

- Name, optional category, workout, timer phase, digits and interval/footer text
  all use the selected side. Right-aligned lines are painted right-aligned, not
  merely moved inside a right-hand panel.
- Shared physical text padding keeps the chosen edge consistent at all sizes.
  The small transparent logo remains bottom-right and matches the right-side
  text edge.
- Panel gaps are four logical pixels at the renderer's 720-pixel reference
  width, down from sixteen. Bottom stacks keep name/workout above timer above
  logo when those blocks share the bottom-right corner, without overlap.
- Transparent blocks also remove unused panel padding and all their orange
  accents. Background and decoration switches remain independent per block.
- The same renderer and geometry are used for preview and encoded frames.
  Automatic orientation, spacious landscape controls, monotonic timing and
  the process-lifetime camera GL dispatcher are preserved.

## Verification

- **53 competition JVM tests passed**, including legacy discard-field decoding,
  safe geometry across sizes/corners/orientations, four-pixel stack gaps and
  compact transparent bottom stacks.
- **Six Android 15 recording UI scenarios passed.** Confirmation can keep a
  take unchanged or discard it; Back opens the discard confirmation; paused
  discard protects a previously saved video; restart removes the old take,
  creates a new ID with the same setup and resets workout elapsed time to zero.
  Existing auto-rotation, landscape preview area, timer and result-link flows
  remain covered.
- **Two Android 16 UI scenarios passed** for complete restart and paused
  discard/saved-video protection.
- **All 21 real camera, pixel-rendering and persistence checks passed:**
  - A take canceled during preparation is deleted without a saved callback;
    the same recorder can immediately produce a normal valid recording.
  - Decoded landscape MP4 frames independently match right-aligned name,
    workout and timer glyphs in a compact bottom-right stack. Encoded timers
    still advance and original audio is present.
  - Native transparent Canvas checks verify no orange decoration and matching
    chosen-side text edges for every line at all three sizes.
  - Background switches, logo alpha, pending-row privacy, durable discard
    recovery, interrupted cleanup and published-video protection are checked.
- Debug/release lint, competition ktlint and app detekt passed. Optimized
  AAB/APK builds completed with R8 and resource shrinking.
- A real **original-key signed 1.5.1 -> 1.5.2 upgrade** on Android 16 preserved
  a synthetic profile. In the optimized signed app, whole-take restart deleted
  the old pending MediaStore row and created a fresh one with the workout timer
  Ready. Confirmed discard deleted the new row without publication.
- APK/AAB signatures match the existing upload certificate. Package metadata is
  `dev.trainingplus.journal`, **1.5.2 (13)**, minSdk 26, targetSdk 36.
  APK 16 KB alignment passed. Permissions are unchanged from 1.5.1.
- The final APK DEX audit still finds no references to the previously reported
  deprecated Window bar-color setters. APK/AAB DEX payloads match; the AAB
  retains its R8 mapping, optimized resource shrinking/full mode and intact
  offline workout-library asset.

## Signed artifacts

Original upload certificate SHA-256, unchanged:
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`.

Files are in the ignored repository `build/` directory:

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.5.2-13-signed.aab` | 45,153,373 | `E3C8FFE815F4343D6BF17B132CDA09348CB9D70872859A32CAF3234BC29E212D` |
| `OpenTrainingPlus-1.5.2-13-signed.apk` | 83,495,383 | `80E3EC570310FA93A4EA8B3302DBC006F39F2245CAB05EE5B26225134143BDEC` |

The matching mapping is retained as `OpenTrainingPlus-1.5.2-13-mapping.txt`.
`OpenTrainingPlus-1.5.2-13-overlay-frame.png` is an unedited frame decoded from
the actual landscape MP4 regression. Its labels and calibration imagery are
synthetic test content.

No signing key replacement, commit, push or Google Play upload is performed.
