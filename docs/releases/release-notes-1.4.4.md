# OpenTraining+ 1.4.4

Version code: **10**

Prepared: **2026-12-07**

## Google Play release notes

```text
<en-GB>
- Improved edge-to-edge layouts on Android 15 and 16.
- Headers, navigation and forms now account for screen cutouts and system bars in portrait and landscape.
- Improved system-bar and keyboard handling on the Health Connect explanation screen.
- Updated AndroidX window and splash-screen compatibility.
</en-GB>
<es-ES>
- Mejoras de pantalla de borde a borde en Android 15 y 16.
- Cabeceras, navegacion y formularios respetan recortes y barras del sistema en vertical y horizontal.
- Mejor manejo de barras y teclado en la explicacion de Health Connect.
- Compatibilidad de ventanas y pantalla de inicio de AndroidX actualizada.
</es-ES>
```

## Root cause and changes

- MainActivity already called the Activity `enableEdgeToEdge()` extension.
  Adding another copy of that call would not fix inset handling.
- Both release activities now use the official
  `WindowCompat.enableEdgeToEdge(window)` API from Core 1.17.0; the separate
  Health Connect rationale previously lacked explicit setup and safe-area
  padding. It now also draws an opaque Material surface with matching icons.
- Core SplashScreen moves from 1.0.1 to stable 1.2.0. Its old system-UI
  restoration path is guarded to Android versions below 33 in the public
  library source. No broad Activity or Compose upgrade was needed.
- The shared header handles safe top, caption and horizontal/cutout areas,
  rather than status-bar height alone.
- Every app Scaffold supplies safe-drawing insets and consumes its applied
  padding before passing content down. Nested forms/fullscreen tools can
  handle IME and system-bar changes without applying the same insets twice.
- Navigation uses navigation-bar plus cutout insets, without adding the
  keyboard height to the navigation bar.
- No target-SDK downgrade, edge-to-edge opt-out, hidden API, bytecode patch
  or deprecated app-owned system-bar color setter is introduced.
- Training data, guides, rating behavior and health permission scope are
  unchanged. Database version remains 15.

## Important distinction: Play deprecated-API analysis

These are real application layout/API updates, not a promise that the Play
Console static analyzer will display zero deprecation warnings.

Even maintained AndroidX releases include platform methods used for older
Android compatibility. Google tracks this exact SplashScreen/Play warning in
[issue 503810638](https://issuetracker.google.com/issues/503810638). Removing
all compatibility bytecode or suppressing warnings would not be a sound fix.
The new bundle must be re-analyzed by Play. If it reports additional call
sites, use the method list from the new version's report to distinguish
library compatibility code from application behavior.

The final DEX audit still finds references to `Window.setStatusBarColor`,
`Window.setNavigationBarColor` and `Window.setStatusBarContrastEnforced`
inside the packaged compatibility stack. The former Activity EdgeToEdge
implementations are removed by R8, and the final APK was checked to contain
Core 1.17.0 and SplashScreen 1.2.0. **The deprecated-API Play warning is not
proven cleared, and these references have not been disguised or stripped.**

Official references:

- [Set up edge-to-edge](https://developer.android.com/develop/ui/compose/system/setup-e2e)
- [Compose inset handling and consumption](https://developer.android.com/develop/ui/compose/system/insets-ui)
- [WindowCompat API](https://developer.android.com/reference/androidx/core/view/WindowCompat)
- [AndroidX Core and SplashScreen releases](https://developer.android.com/jetpack/androidx/releases/core)

## Verification and signed artifacts

### Device matrix

| Android | Navigation | Passing checks |
| --- | --- | ---: |
| 15 / API 35 | Gestures, tall simulated cutout | 6 |
| 15 / API 35 | Three buttons, tall simulated cutout | 4 |
| 16 / API 36 | Gestures, tall simulated cutout | 4 |
| 16 / API 36 | Three buttons, tall simulated cutout | 4 |
| 8.0 / API 26 | Default three-button navigation | 3 |

These are **21 successful matrix checks**, including repeated execution of
the same targeted tests in different configurations. They measure actual
safe bounds, edge-to-edge content size, light/dark icon appearance, side
cutouts after landscape rotation, keyboard-visible save controls, the modal
movement picker, scrollable rationale controls and fullscreen bar restoration.
The API 35 gesture run also includes the two walkthrough regressions.

An emulator System UI ANR was dismissed before rerunning API 35 successfully.
On the first API 36 gesture run the existing timer's ten-second preparation
phase elapsed before its assertion; the isolated fullscreen test then passed.
The API 26 rationale check explicitly scrolls each long-page control into
view before checking its safe bounds. No application exception was concealed.

### Build and artifact verification

- 17 focused guide/preferences/help JVM tests passed after the dependency
  updates. Design-system, health and workouts ktlint checks and app detekt
  passed.
- Original-key signed `:app:bundleRelease :app:assembleRelease` succeeded
  with R8 and resource shrinking; `:app:lintRelease` passed.
- The signed optimized APK upgraded over signed version 1.4.3 on an isolated
  Android 16 emulator and preserved its synthetic local profile. Main app and
  rationale rendering, three-button navigation, cutout and rotation smoke
  checks passed without an application crash.
- APK/AAB signatures verified against the previous original upload key.
  Final metadata is `dev.trainingplus.journal`, version `1.4.4` (10),
  minSdk 26 and targetSdk 36.
- The APK and AAB retain exactly the five existing Health Connect read
  permissions. APK 16 KB alignment passed and the AAB embeds its R8 mapping.
- The Windows Gradle accessor-cache move failed once during initial
  configuration; retrying with a fresh Gradle process succeeded without
  deleting shared caches.

### Signed files

Original upload certificate SHA-256, unchanged:
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`.

Files are in the ignored repository `build/` directory:

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.4.4-10-signed.aab` | 45,552,030 | `9214B152B2B7E69084A04A4391430B6D8DD73FB76E7D9061FB38879328EDA8A1` |
| `OpenTrainingPlus-1.4.4-10-signed.apk` | 84,058,112 | `07CB415698756C04CAC0AE1A7084B0F012A4EFEE4C72AE91ECEA382B0D6EC096` |

The versioned mapping file is also retained as
`OpenTrainingPlus-1.4.4-10-mapping.txt`.

No signing key was replaced. No source commit, push, Google Play upload or
website deployment was performed. Upload the new AAB for Play's authoritative
analysis; this release does not certify that both Console warnings disappear.
