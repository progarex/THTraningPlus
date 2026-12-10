# OpenTraining+ 1.5.1

Version code: **12**

Prepared: **2026-12-09**

## Google Play release notes

```text
<en-GB>
- Updated Android build tooling and enabled optimized code and resource shrinking.
- Improved edge-to-edge window setup while preserving support for older Android versions.
- Competition recording detects orientation automatically and uses a larger landscape preview with side controls.
- Improved camera lifecycle handling during repeated rotations.
- Training data and Health Connect permission scope are unchanged.
</en-GB>
<es-ES>
- Herramientas de Android actualizadas y optimización integrada de código y recursos.
- Mejor configuración de pantalla de borde a borde, manteniendo compatibilidad con Android anteriores.
- Orientación automática en grabación de competición y vista previa horizontal más grande con controles laterales.
- Mejor gestión de la cámara al girar repetidamente el teléfono.
- Sin cambios en datos de entrenamiento ni permisos de Health Connect.
</es-ES>
<ca>
- Eines d’Android actualitzades i optimització integrada de codi i recursos.
- Millor configuració de pantalla de vora a vora, mantenint compatibilitat amb Android anteriors.
- Orientació automàtica en gravació de competició i previsualització horitzontal més gran amb controls laterals.
- Millor gestió de la càmera en girar repetidament el telèfon.
- Sense canvis en dades d’entrenament ni permisos de Health Connect.
</ca>
<it-IT>
- Strumenti Android aggiornati e ottimizzazione integrata di codice e risorse.
- Migliore configurazione edge-to-edge, mantenendo il supporto alle versioni Android precedenti.
- Orientamento automatico nei video gara e anteprima orizzontale più grande con controlli laterali.
- Migliore gestione della fotocamera durante rotazioni ripetute.
- Dati di allenamento e permessi Health Connect invariati.
</it-IT>
```

## Play recommendations and changes

### Deprecated window color APIs

The published 1.5.0 mapping retraces **`r3.c.n`** to
**`androidx.core.view.WindowCompat.enableEdgeToEdge(Window)`**. The apparent
`AudioManagerCompat` owner is an R8 class merge, not the original source of the
window calls. AndroidX Core 1.17.0's helper calls both `setStatusBarColor`
and `setNavigationBarColor` unconditionally.

Both activities now use Android's documented manual setup:

- Android 15+ uses platform-enforced edge-to-edge for the existing target SDK.
- Android 14 and older call `WindowCompat.setDecorFitsSystemWindows(false)`.
- Version-qualified themes supply legacy transparent system bars, cutout
  handling and contrast settings. The Android 15+ theme omits deprecated
  bar-color and status-contrast attributes.
- Existing safe-area, keyboard, light/dark icon and fullscreen handling stays
  in place. No reflection, warning suppression, bytecode patching, SDK downgrade
  or edge-to-edge opt-out is used.

### R8 and optimized resource shrinking

- AGP **8.9.2 -> 9.0.1**, Gradle **8.11.1 -> 9.1.0**; JDK 17 and target SDK 36
  are unchanged. The wrapper distribution is pinned to its official SHA-256.
- Android modules use built-in Kotlin instead of the incompatible standalone
  Kotlin Android plugin. Kotlin/Compose compiler **2.2.10**, KSP **2.3.4** and
  Hilt **2.59.2** provide the required compatible integration.
- Release builds keep `isMinifyEnabled = true`, `isShrinkResources = true`
  and `proguard-android-optimize.txt`. Optimized resource shrinking and strict
  R8 full mode use AGP 9 defaults; neither is disabled.
- Generated workout-library assets are wired through the variant Sources API.
  Preview-only generated resource values are explicitly enabled under the new
  DSL. No unrelated UI dependency upgrades or broad application keep rules
  are introduced.

## Verification

- **397 JVM tests passed:** 256 domain, 91 workouts and 50 competition tests.
  Model compilation passed; that module has no standalone tests.
- Debug/release lint, app detekt, relevant ktlint checks and both optimized
  signed release builds passed with the migrated toolchain.
- **20 edge-to-edge matrix checks passed:**

  | Android | Navigation / cutout | Checks |
  | --- | --- | ---: |
  | 8.0 / API 26 | Default three-button navigation | 4 |
  | 14 / API 34 | Three buttons, tall cutout | 4 |
  | 15 / API 35 | Gestures, tall cutout | 4 |
  | 15 / API 35 | Three buttons, tall cutout | 4 |
  | 16 / API 36 | Three buttons, tall cutout | 4 |

  These measure full-window content, light/dark icon appearance, legacy
  transparent bar colors, navigation contrast, cutout mode and safe bounds,
  keyboard-visible save actions, movement sheets and fullscreen restoration.
  API 26 fullscreen visibility is checked with its actual decor flag rather
  than newer insets-visibility emulation.
- Camera UI regression scenarios passed on Android 15 and 16, including four
  portrait/landscape cycles, reverse landscape, retained
  fields, preview-area thresholds, controls outside the frame, empty category
  and actual landscape MP4/audio output. Existing pause/restart, timer setup
  and durable workout-result linking regressions also passed.
- All **16 real camera/renderer/persistence checks passed**, including
  independent encoded timer/name glyph checks, original audio, interruption,
  pause/resume, both-aspect logo/background alpha and immutable attempt settings.
- A real **signed 1.5.0 -> 1.5.1 upgrade** on Android 16 preserved a synthetic
  profile. The optimized signed recorder automatically detected landscape
  and published a **1280 x 720** clip with a blank category.
- Initial cold-emulator System UI faults were identified and dismissed before
  successful reruns. An early Android 16 launcher had no focused accessibility
  root; launching the app directly restored the emulator window. Failed
  diagnostic attempts are not presented as passing checks or screenshot evidence.

### Final artifact audits

- The final APK DEX audit finds **zero references** to
  `Window.setStatusBarColor`, `Window.setNavigationBarColor`,
  `Window.setNavigationBarDividerColor` or `Window.setStatusBarContrastEnforced`.
  The reported `WindowCompat.enableEdgeToEdge` helper is absent from the final
  mapping. This checks the actual optimized artifact, not just application source.
- The AAB's own metadata reports **AGP 9.0.1**, **R8 9.0.32**,
  `resourceOptimization.isOptimizedShrinkingEnabled = true`,
  `isOptimizationsEnabled = true` and
  `isProGuardCompatibilityModeEnabled = false`.
- APK and AAB DEX payloads match. The variant-generated offline library asset
  matches the checked-in JSON byte-for-byte; the bundle embeds its R8 mapping.
- APK/AAB signatures match the original upload certificate. Package metadata
  is `dev.trainingplus.journal`, **1.5.1 (12)**, minSdk 26, targetSdk 36.
  APK 16 KB alignment passed. Permissions are unchanged from 1.5.0.
- AAB size decreased by **511,950 bytes**, and APK size by **684,614 bytes**
  versus 1.5.0. No measured RAM, startup-time or FPS improvement is claimed.

Play must re-analyze the new version-12 AAB. Its report for the already
published 1.5.0 artifact will not be retroactively changed by local fixes.

## Competition recording rotation and layout

- The forced orientation buttons are removed. Before recording, the camera
  follows the screen orientation and respects Android's auto-rotate setting.
  Each take still locks its initial orientation; no mid-video stitching or
  aspect-ratio changes are introduced.
- Camera bindings have generation guards so obsolete frame/error callbacks
  cannot mutate a new binding. Each binding also keeps its own frame clock.
  Start waits for both camera frames and the compatible preview's streaming
  state, not just an intermediate pipeline callback.
- A single lazy process-lifetime background GL dispatcher services late
  CameraX surface-return callbacks. Effects/listeners are closed per binding,
  teardown is idempotent and display listeners are unregistered. There are no
  arbitrary teardown sleeps or main-thread OpenGL operations.
- Display rotation changes also refresh an idle camera for reverse landscape
  without relying solely on activity recreation. Recording remains protected
  from orientation changes.
- Wide landscape windows use a persistent preview and a scrollable side panel;
  the large shared app header is removed from camera setup/recording. The
  fitted 16:9 video is tested to occupy at least half the usable window.
  Recording controls are beside the video in landscape and below it in
  portrait, so they do not obscure names or the logo.

## Signed artifacts and screenshots

Original upload certificate SHA-256, unchanged:
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`.

Files are in the ignored repository `build/` directory:

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.5.1-12-signed.aab` | 45,147,858 | `3DDF3B36B5F747F6052138CD8D59DC96571801ADEC00C8D1A0AE9D8A65A05BF7` |
| `OpenTrainingPlus-1.5.1-12-signed.apk` | 83,492,667 | `0AAB6E0B12852F3C84A68FC0056E4F1068536ED6592168ABB46A59B47575119C` |

The original mapping is retained as `OpenTrainingPlus-1.5.1-12-mapping.txt`.
`OpenTrainingPlus-1.5.1-12-screenshots.zip` contains three unedited native
screenshots: automatic landscape preview, overlay options and recording in
the optimized signed build. Names and camera calibration imagery are synthetic.

## Official references

- [AGP 9.0.1 requirements and behavior changes](https://developer.android.com/build/releases/agp-9-0-0-release-notes)
- [Built-in Kotlin migration](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [Optimized resource shrinking](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization#optimize-resource-shrinking)
- [Manual edge-to-edge configuration](https://developer.android.com/develop/ui/views/layout/edge-to-edge-manually)
- [Hilt AGP 9 support](https://github.com/google/dagger/releases/tag/dagger-2.59)

No signing key replacement, commit, push or Google Play upload is performed.
