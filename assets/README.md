# OpenTraining+ brand assets

## Android (`android/res/`)
Merge into `app/src/main/res/` (or your `:core:designsystem` module's `res/`).

- **Launcher icon.** `mipmap-anydpi-v26/ic_launcher*.xml` is the adaptive icon (API 26+), with a monochrome layer for Android 13 themed icons. `mipmap-*dpi/*.png` are the legacy fallbacks. In the manifest: `android:icon="@mipmap/ic_launcher"` and `android:roundIcon="@mipmap/ic_launcher_round"`.
- **Splash screen.** `values/splash.xml` defines `Theme.OpenTraining.Splash` and needs `androidx.core:core-splashscreen`. Point `postSplashScreenTheme` at your real app theme.
- **Logos.**
  - `drawable/logo_horizontal.xml` for light UI.
  - `logo_horizontal_on_dark.xml` for dark UI and share cards.
  - `logo_horizontal_white.xml` for the transparent share-card overlay.
  - `ic_mark.xml` is the mark alone, at 24dp.
- **Notifications.** Use `drawable/ic_stat_opentraining.xml` for the timer and GPS foreground-service notifications.
- **Colours.** `values/colors.xml`.
- **Fonts.** Static Archivo (Medium, ExtraBold at 92% width) and Inter (400–700) in `font/`.

## Compose (`compose/`)
`Color.kt` contains the light and dark Material 3 colour schemes. `Type.kt` contains the typography. Update the package and `R` import to match your module.

## Logo masters (`logo/`)
- `svg/` holds vector masters for design tools. The text is converted to outlines, so no fonts are needed.
- `png/` holds raster exports at 2× and 4×, plus 1024 px marks and app icons.

Variants:
- `mark_color` for light backgrounds
- `mark_reversed` for dark backgrounds
- `mark_on_signal` for orange backgrounds
- `mono_*` for single-colour use

## Store (`store/`)
- `play_store_icon_512.png`: Google Play hi-res icon. Full-bleed; Play applies the mask itself.
- `play_feature_graphic_1024x500.png`: Google Play feature graphic.

## Marketing (`marketing/`)
- Web/social header, Instagram post and story.
- Brand sheet and icon sheet for reference.
- The story's CTA pill is a placeholder: "[Coming soon on Google Play]".

## Rules
- Text on Signal orange is Ink, never white, except display sizes of 24 px and above.
- Volt is only for PR badges.
- Keep clear space around the mark equal to the plus sign's height.
- Fonts are SIL Open Font License; see `licenses/`.

## Original workout library

`opentraining_workout_library.json` is an original library, generated 2026-10-23, with no third-party benchmark names. It contains 61 original prescriptions (including one multi-block strength session, `three-lift-ledger`) and preserves the 66 generic movement IDs and their English/Spanish definitions. Workout names use the schema's single name field; descriptions and movement names are bilingual. Existing category strings remain compatible, but GIRL, HERO and HYROX_SIM are not used.

Regenerate deterministically with `node tools/seed/generate-library.mjs`; verify generated output and every prescription against `contracts/workout.schema.json` with `node tools/seed/generate-library.mjs --check`. The generator uses AJV from the existing `apps/admin-web` dependencies. `tools/seed/movements.json` is the retained catalog source. Android `LibraryRulesTest` also decodes the complete asset and validates format/score combinations, positive quantities and movement references.

Android Room baseline 10 discards all older databases (including their import markers), so the original seed is imported once on the next launch. The library wire schema and import marker remain version 1; neither is a content revision.
