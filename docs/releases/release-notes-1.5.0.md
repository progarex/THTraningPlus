# OpenTraining+ 1.5.0

Version code: **11**

Prepared: **2026-12-08**

## Google Play release notes

```text
<en-GB>
- Record competition videos in portrait or landscape.
- Customize the size, corner and background of the timer and name/workout overlays.
- Athlete and workout names are required; category is optional.
- A smaller, transparent logo stays at the bottom right.
- New workout timer faces: Ring, Gym LED and Minimal, with portrait, landscape or automatic display.
</en-GB>
<es-ES>
- Graba vídeos de competición en vertical u horizontal.
- Personaliza tamaño, esquina y fondo del reloj y del panel de nombre/entrenamiento.
- Nombre del atleta y del entrenamiento obligatorios; categoría opcional.
- Logo más pequeño, transparente y fijo abajo a la derecha.
- Nuevos relojes: Anillo, LED de gimnasio y Minimalista, con vista vertical, horizontal o automática.
</es-ES>
<ca>
- Grava vídeos de competició en vertical o horitzontal.
- Personalitza mida, cantonada i fons del rellotge i del panell de nom/entrenament.
- Nom de l’atleta i de l’entrenament obligatoris; categoria opcional.
- Logotip més petit, transparent i fix a baix a la dreta.
- Nous rellotges: Anell, LED de gimnàs i Minimalista, amb vista vertical, horitzontal o automàtica.
</ca>
<it-IT>
- Registra video gara in verticale o orizzontale.
- Personalizza dimensione, angolo e sfondo del timer e del pannello nome/allenamento.
- Nome atleta e allenamento obbligatori; categoria facoltativa.
- Logo più piccolo, trasparente e fisso in basso a destra.
- Nuovi timer: Anello, LED da palestra e Minimalista, con vista verticale, orizzontale o automatica.
</it-IT>
```

## Recording and timer behavior

- Choose video orientation before recording, rotate the phone to match, then
  check the preview. Orientation and overlay settings remain locked until
  finalization finishes. The camera viewport also follows the selected aspect
  ratio on large screens where Android can ignore orientation requests.
- Timer and name/workout overlays have independent small/medium/large sizes,
  corner selection and background switches. Panels automatically move apart
  when choices would overlap. The logo has no footer or background panel.
- A blank category does not block recording or leave an empty category line.
  Athlete and workout names are validated in both the UI and recorder.
- Preview and saved frames use the same renderer and geometry, including
  rotation/crop transforms. Each attempt preserves its settings locally;
  existing journal entries remain readable without a database migration.
- Ring, seven-segment Gym LED and Minimal are presentation options for the
  existing clock. Interval timing, sounds, pause/resume and workout logging
  behavior are unchanged. Display orientation is restored when exiting.
- All new controls have offline English, Spanish, Catalan and Italian copy.
  No new permissions or Health Connect data types are requested.

## Verification and signed artifacts

### Checks

- **50 competition JVM tests passed**, including required names, optional
  category, legacy journal decoding and 864 layout combinations covering
  corners, sizes, category visibility and portrait/landscape safe areas.
- Android 15: **14 app UI checks passed**; one existing permission-dialog
  scenario was skipped by the runner. **16 camera, renderer and persistence
  checks passed**, including actual encoded MP4s, advancing timers, countdown,
  original audio tracks, pause/resume, interruption and saved settings.
- Android 16: **five new-feature UI scenarios passed**, covering all three
  landscape clock styles, portrait selection, recreation without resetting
  paused time, restored orientation and customized landscape recording.
- Pixel/alpha checks verify independent background switches and the small,
  background-free bottom-right logo in both aspect ratios. The landscape
  camera fixture is white behind the white wordmark, so its logo is checked
  separately on a transparent Canvas rather than claiming a reliable
  encoded white-on-white glyph match. Portrait encoded logo matching passes.
- The independent scaled-text oracle preserves base-font glyph advances;
  its match threshold was not lowered.
- Debug/release lint, relevant ktlint checks and app detekt passed. Release
  AAB/APK builds completed with R8 and resource shrinking.
- A real original-key **signed 1.4.4 -> 1.5.0 upgrade** on Android 16 retained
  its synthetic profile. The optimized Gym LED timer ran in landscape, and
  the optimized recorder saved/published a **1280 x 720** landscape MP4 with
  a blank category and validated audio. The crash buffer remained clear.
- APK/AAB signatures match the original upload certificate. Package metadata
  is `dev.trainingplus.journal`, version `1.5.0` (11), minSdk 26, targetSdk 36.
  The APK permission set is unchanged from 1.4.4. APK 16 KB alignment passed,
  and the AAB embeds its R8 mapping.

Initial screenshot attempts were rejected because of an emulator System UI
ANR and Android's first-use fullscreen education panel. The system fault was
dismissed and the normal fullscreen tutorial acknowledged on the isolated
test emulator. Final native screenshots require the app's window to be
foreground; obstructed diagnostic captures are not in the deliverable.

### Screenshot evidence

The ignored `build/OpenTrainingPlus-1.5.0-11-screenshots.zip` contains **eight
unedited images**: six native Android 16 screens, including a screenshot of
the optimized signed release, and two frames decoded from actual Android 15
recordings. Names and camera calibration imagery are synthetic test content,
not personal or real competition footage.

- `competition-overlay-options.png`
- `competition-landscape-saved-frame.png`
- `competition-portrait-saved-frame.png`
- `timer-ring-landscape.png`
- `timer-gym_led-landscape.png`
- `timer-minimal-landscape.png`
- `timer-ring-portrait.png`
- `signed-timer-led-landscape.png`

### Signed files

Original upload certificate SHA-256, unchanged:
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`.

Files are in the ignored repository `build/` directory:

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.5.0-11-signed.aab` | 45,659,808 | `CFF99A45AB466F662087CB3CD3153462970F65EEC6E82A32DC76DAF2275A3A13` |
| `OpenTrainingPlus-1.5.0-11-signed.apk` | 84,177,281 | `60DABDE47EA41B1BE72CB06251F41FDEB2B3A79C8915EE1294081E3096D81F13` |

The versioned mapping file is retained as
`OpenTrainingPlus-1.5.0-11-mapping.txt`.

Google Play must analyze the new AAB. This release does not certify that
Health Connect declarations will be approved or that the previously
documented AndroidX static deprecated-API warnings will disappear.

No signing key replacement, source commit, push, Google Play upload or website
deployment is part of this release preparation.
