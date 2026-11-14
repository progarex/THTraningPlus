# Offline Android video analysis skills

Workspace skills for VS Code / GitHub Copilot. No existing skill directory or
Cursor/Claude workspace configuration was present when this selection was made.
Only `.github/skills` is used; nothing is installed globally.

## Installed selection

| Skill | Origin | Use |
| --- | --- | --- |
| [camerax](./camerax/SKILL.md) | Google, `android/skills` | Camera acquisition, analysis and lifecycle |
| [android-permissions-security](./android-permissions-security/SKILL.md) | Google, `android/skills` | Camera permission, user-selected media and URI grants |
| [jetpack-compose-performance](./jetpack-compose-performance/SKILL.md) | Google, `android/skills` | Drawing performance, state, effects and lifecycle |
| [biomechanics-mediapipe-kotlin](./biomechanics-mediapipe-kotlin/SKILL.md) | Project-authored, **not an official Google or JetBrains skill** | PoseLandmarker VIDEO/LIVE_STREAM, offline video, coroutines/Flow, angles, smoothing, calibrated velocity and power |

The three Google skill directories are unmodified upstream copies, including
their reference bundles. Each includes the upstream Apache-2.0 `LICENSE.txt`.
References about other camera form factors remain for upstream integrity;
they are not separate installed skills and are outside this project's analysis
workflow. No upstream scripts, plugins or MCP servers are installed or executed.

## Verified provenance

Inspected on 2026-11-14. Revisions are pinned, not floating `main` references.

| Catalog | Revision | Selected upstream directories |
| --- | --- | --- |
| [android/skills](https://github.com/android/skills/tree/5815d27fda564aa9f07ebdcb5e57ed3e8d904e0d) | `5815d27fda564aa9f07ebdcb5e57ed3e8d904e0d` | `camera/camerax`, `security/android-permissions-security`, `jetpack-compose/jetpack-compose-performance` |
| [Kotlin/kotlin-agent-skills](https://github.com/Kotlin/kotlin-agent-skills/tree/087f5689c1934135ed58718cdf524525e452b7e9) | `087f5689c1934135ed58718cdf524525e452b7e9` | None: no Android runtime coroutines, Flow or concurrency skill in this revision |

MediaPipe provides an official [Pose Landmarker specification](https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker),
not an official `SKILL.md` in the reviewed sources. The custom skill synthesizes
that API contract with official Android/Kotlin guidance and explicit engineering
rules for biomechanics. Its filter choices and physical models are project
guidance, not capabilities or accuracy guarantees supplied by MediaPipe.

## Filtering decisions

| Excluded skills / group | Reason |
| --- | --- |
| `play-billing-library-version-upgrade`, `engage-sdk-integration`, `play-policy-insights` | Payments, engagement or store policy; not local pose analysis |
| `wear-compose-m3`, `wear-widgets`, TV, XR and car skills | Other device targets |
| `media3-cast-integration` | Cast devices and sessions; not offline frame extraction |
| `adaptive`, `edge-to-edge`, Ink, navigation and XML-to-Compose migration | Not needed for the selected analysis pipeline; no generic Canvas skill was found |
| Android identity, device AI, build tooling, profilers and broad audit/testing skills | Outside the requested targeted selection; LiteRT/ML Kit are not PoseLandmarker Tasks substitutes |
| `kotlin-backend-jpa-entity-mapping` | Server-side persistence |
| `kotlin-tooling-cocoapods-spm-migration`, `kotlin-tooling-native-build-performance` | KMP/iOS and Kotlin/Native build performance, not Android frame-processing concurrency |
| Kotlin AGP, toolchain, Java conversion and immutable-collection migration skills | Build/language/library migrations, not runtime coroutines or Flow |

No dedicated push-notification, ads or Ktor skill was found in these catalog
revisions. Do not claim those were available, or invent an official Kotlin
coroutines skill to fill the gap.

## How to use and update

For this feature, explicitly load `biomechanics-mediapipe-kotlin` first, then
the applicable official skill. Example request:

> Use biomechanics-mediapipe-kotlin to implement local video pose analysis in
> the existing Android app, with ordered VIDEO processing and Compose overlays.

The custom skill defines the **MediaPipe-specific integration**:
`ImageAnalysis.Analyzer`, not the generic `camerax` recommendation of
`MlKitAnalyzer`, which accepts ML Kit detectors. Do not substitute ML Kit Pose
Detection for MediaPipe. Only apply API advice supported by the project's
actual dependency versions; installation does not authorize upgrades.

Review future upstream changes before selectively replacing a directory.
Keep its references and license together and update the pinned revision above.
Do not install entire catalogs or their agent plugins as an update shortcut.

These are development instructions, not an implementation or a runtime
dependency. No Android source, permissions, Gradle dependencies or model assets
are changed by installing them. Runtime offline acceptance requires a later
device test, including first launch without network access.
