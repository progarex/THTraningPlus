# 0006: Adopt the supplied OpenTraining+ brand

## Context

The user supplied the original OpenTraining+ brand pack in the repository's
`assets/` directory and explicitly requested that name and branding throughout
the Android app. This supersedes the temporary neutral-branding decision and the
Terra Hybrid branding requirement. The existing app and user data must survive.

## Decision

- Use **OpenTraining+** for the launcher label, accessible app-header logo, share
  chooser and exported-result branding.
- Consume `assets/android/res/` directly as a shared design-system resource
  source. Do not redraw logos or duplicate the original assets into each module.
- Integrate the supplied adaptive/round/monochrome launcher icons and splash
  mark using AndroidX SplashScreen, including the API 26 compatibility path.
- Use the exact supplied Signal/Ink/Chalk palette and Archivo/Inter fonts.
  Complete Material 3 container, outline and inverse roles with the same neutral
  palette so default purple tones do not survive in cards, dialogs or navigation.
  Dynamic color stays disabled; Volt is reserved for PR-specific treatments.
- Ink text is used on Signal-filled controls. System-bar icon appearance follows
  the actual in-app dark/light preference, not only the device setting.
- Text/outlined actions and focused input labels use the high-contrast surface
  foreground, not Signal text on white, which would fail 4.5:1 body-text contrast.
  Shared action components enforce this consistently across existing screens
  without changing the supplied primary palette or filled-button appearance.
- Use Material navigation icons with accessible text labels rather than
  font-dependent Unicode glyphs. At font scales of 150% and above, use icon-only
  tabs with full accessibility descriptions rather than clipped/wrapped labels.
  Preserve navigation behavior.
- Render the official vector wordmark and bundled fonts into existing PNG
  result cards. New export filenames use `opentraining-plus`.
- Bundle both supplied SIL Open Font License files in the APK's assets.

Keep `dev.trainingplus.journal`, Kotlin namespaces, Hilt application identity,
database paths, entity IDs, FileProvider authority and the `training-plus-backup`
wire-format marker unchanged. These are compatibility identifiers, not displayed
branding. Changing them would break updates, grants or old backup imports.
The legacy Flutter/admin implementations are not the active Android app and
are not migrated as part of this Android branding request.

## Validation

Build debug and R8 release, run Android lint/static checks and existing regression
tests, and add checks for the launcher name, packaged fonts, light/dark logo
semantics, typography, body-text contrast and exact brand pixels in rendered PNG
cards. Inspect actual dark/light screens, large text and card output on-device.

Local verification on 2026-10-21 passed:

- Debug APK and R8-minified/resource-shrunk unsigned release build.
- Android lint, app detekt against the unchanged legacy baseline, and design
  system ktlint.
- All 24 existing JVM tests and 20 API 35 instrumentation tests, with no failures
  or skips. These include light/dark typography and real action-text contrast,
  bundled fonts/launcher identity, branded pixels in all three existing PNG
  dimensions, and usable navigation at 200% font scaling.
- Actual dark/light dashboards and 200% font scaling inspected on the emulator;
  branded PNG exported through the real share flow and inspected.
- Release APK metadata reports OpenTraining+ with the unchanged application ID.
  Both supplied font license files are present in the release APK.

Screenshots and the actual exported PNG are saved as session deliverables.
API 26 device execution and hosted CI remain pending from M0; these local
results do not claim that those checks, later milestones or performance targets
have passed.

## Alternatives

- Rename application IDs and database formats: rejected because visible branding
  must not reset user data or break old backups.
- Approximate logos or use system-font substitutes: rejected; originals exist.
- Copy resources into every feature: rejected; the asset pack remains the source
  of truth for all Android branding.
