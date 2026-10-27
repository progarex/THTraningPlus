# core:designsystem

Brand tokens, theme, typography and procedural backgrounds shared by every Android module.

## Theme

```kotlin
OpenTrainingTheme(
    darkTheme = dark,                 // resolved from AppPreferences.theme: dark | light | system
    palette = preferences.paletteChoice,   // OpenTrainingPalette
    textScale = preferences.textScale,     // OpenTrainingTextScale
) { ... }
```

- `OpenTrainingPalette`: `SIGNAL_ORANGE` (`signal`, default), plus seven accent palettes. The home design
  colours are used on every route and preview; primary, secondary and tertiary accents follow the
  chosen palette while neutrals, surfaces and error colours remain shared. `HomeDesignTest` verifies
  accent contrast in light and dark.
- `OpenTrainingTextScale`: `COMPACT` (0.92), `STANDARD` (1.0), `LARGE` (1.12). The factor scales
  the `sp` sizes of the Material type ramp only, so Android's system font scale still multiplies on
  top. Compact never shrinks text below 12sp. Screens should use theme typography rather than fixed `sp` sizes.
- `LocalOpenTrainingAppearance` exposes the resolved appearance to descendants.
- Typography: Barlow Semi Condensed for metrics/display, Inter for every heading, title, body and label.
- `OpenTrainingHeader` provides the shared 30dp logo and status chip, with 20dp horizontal padding,
  status-bar insets and logo contrast based on the screen background. `OpenTrainingChip` also backs home chips.
- `OpenTrainingCard` matches home cards: 24dp corners, theme surface and a 1dp neutral outline.
  Page content uses 20dp horizontal padding.

## Procedural backgrounds

Static, deterministic Canvas line art (no 3D, no animation): `BackdropPreset.CONTOUR_MESH`
(`contour`), `VELOCITY_LINES` (`velocity`), `TOPOGRAPHIC_PULSE` (`topographic`), `PRISM_GRID`
(`prism`); stored key `none` maps to no backdrop and is the app/reset default on all routes, including home. Share-card defaults are unchanged.

- `BackdropGeometry.strokes(preset, variant, w, h)` is seeded and pure.
- `BackdropVariant.SCREEN` is restrained (sparse, edge-confined, low alpha);
  `BackdropVariant.SHARE` is expressive for share cards.
- `BackdropContrast.safeLayerAlpha` picks the highest layer alpha (capped by the variant) at
  which every text colour keeps 4.5:1 against every possible blended pixel, and every
  `BackdropColors.marks` colour keeps `markContrast` (3:1) over the base and neutral mesh.
- `BackdropRenderer.draw(canvas, preset, variant, w, h, colors)` draws onto an
  `android.graphics.Canvas` with an LRU path cache; used by both the app screen and the share card
  renderer (`BackdropColors.share(palette)`: dark Ink base with `OpenTrainingPalette.shareAccent`/
  `shareHighlight` accents; `BackdropColors.Share` is the Signal Orange default).
- `OpenTrainingBackground(preset, modifier) { content }` fills `colorScheme.background`, draws the
  SCREEN backdrop using the theme colours, and sets `LocalContentColor`. Containers placed above it
  (Scaffold/Surface) must use a transparent container colour for the backdrop to be visible.

## Secondary panels and workout descriptions

`LocalizedBottomSheet` wraps `OpenTrainingSheet` with an explicit localized close label, retaining
its expanded slide-up surface and scrollable body. Feature-local wrappers can keep their resource
lookup while sharing this implementation across independent modules.

`ResultDescriptionButton(title, description, spanish)` is the shared affordance beside the workout
title in regular result cards and GPS summaries. It is absent for blank descriptions and opens the
localized sheet with the saved workout description. Stable UI tags are `result-description-button`,
`result-description-sheet`, and `result-description-sheet-close`.