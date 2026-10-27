# OpenTraining+ — Home redesign: Android handoff

This package contains everything needed to apply the new icon set, colours and type to the Android app. The logo is **unchanged** — keep using the existing logo asset.

## Package contents

> **To build the screen so it matches the design, follow `HOME_SCREEN_BUILD.md`** (exact sizes, colours and Compose code per section).

| Path | What it is |
|---|---|
| `HOME_SCREEN_BUILD.md` | Step-by-step guide to build the Home screen to match the design |
| `android/res/drawable/ic_*.xml` | 22 Vector Drawables (24dp, 2dp stroke). **Use these.** |
| `android/res/values/colors.xml` | Light colour tokens (`ot_*`) |
| `android/res/values-night/colors.xml` | Dark colour tokens (same names) |
| `android/res/values/dimens.xml` | Spacing, radius and size tokens |
| `android/compose/Color.kt`, `Theme.kt`, `Type.kt` | Jetpack Compose theme (Material 3) |
| `icons/svg/` | Source SVGs (for Figma, Asset Studio, iOS) |
| `icons/png/drawable-*dpi/` | PNG fallbacks per density — only if a vector can't be used |
| `previews/icon_sheet.png` | Visual reference of all icons with their names |
| `design-canvas/` | Source of the design canvas (`canvas.json` + `.dc.html` boards) |

Screen mockups (Home light/dark, Colour + type, Icon set, Guide) can be exported as PNG/PDF from the design canvas via **Share › Export**.

---

## 1. Icon spec

- 24 × 24dp viewport, 2dp stroke, round caps and joins, ~2dp padding.
- Single colour; drawables ship as `#111418` and are **tinted at the use site**. Never hard-code a colour in the XML.
- One family only — remove the old icons (including the old calendar "Results" tab icon and the `▲ ▼ =` text glyphs).

## 2. Icon mapping (old → new)

| Where | Old | New drawable | Tint |
|---|---|---|---|
| Quick action: Create a new workout | doc + plus | `ic_new_workout` | `ot_ember_ink` on `ot_ember_soft` box |
| Quick action: Find a workout | magnifier | `ic_find_workout` | `ot_ember_ink` on `ot_ember_soft` box |
| Primary card: Track live | curved line | `ic_track_live` | `ot_on_ember` on 20% white box |
| Track live play button | — | `ic_play` | `ot_ember` on `ot_on_ember` circle |
| "More" button → "More tools" tile | — | `ic_more_tools` | `ot_ink` on `ot_muted` box |
| Last workout: share | share | `ic_share` | `ot_ink` on `ot_muted` 44dp circle |
| Last workout: Repeat | — | `ic_repeat` | `ot_ember_ink` |
| "History" link | — | `ic_chevron_right` | `ot_ember_ink` |
| Tab: Home / Library / Results / Settings | mixed | `ic_nav_home`, `ic_nav_library`, `ic_nav_results`, `ic_nav_settings` | selected `ot_ember_ink`, unselected `ot_ink2` |
| Stat labels | none | `ic_stat_sessions`, `ic_stat_training_time`, `ic_stat_distance`, `ic_stat_active_days`, `ic_stat_pr` | `ot_ink2`, 18dp |
| Delta chips | `▲ ▼` | `ic_delta_up`, `ic_delta_down` | `ot_up` / `ot_down`, 12dp |
| Streak chip | — | `ic_streak` | `ot_ember_ink` |
| "Local only" → "On device" chip | text | `ic_on_device` | `ot_ink2`, 16dp |
| Active-day markers | — | `ic_check` | `ot_on_ember` on `ot_ember` 34dp circle |

## 3. Add the icons to the project

1. Copy `android/res/drawable/*.xml` into `app/src/main/res/drawable/`.
2. Delete the replaced old icon resources and fix references (Android Studio: *Refactor › Find usages*).
3. Re-importing from SVG instead? Use **File › New › Vector Asset › Local file** with `icons/svg/*.svg`, keep the 24dp size, and keep the same `ic_*` names.

### Compose

```kotlin
Icon(
    painter = painterResource(R.drawable.ic_find_workout),
    contentDescription = null,           // decorative: the tile label says it
    tint = OtTheme.extra.emberInk,
    modifier = Modifier.size(22.dp)
)

// Icon-only buttons MUST have a description and a 48dp target
IconButton(onClick = onShare) {
    Icon(painterResource(R.drawable.ic_share), contentDescription = "Share workout")
}
```

### Bottom navigation (Compose)

```kotlin
NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
    tabs.forEach { tab ->
        NavigationBarItem(
            selected = tab == current,
            onClick = { onSelect(tab) },
            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
            label = { Text(tab.label) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = OtTheme.extra.emberInk,
                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                indicatorColor = OtTheme.extra.emberSoft,
                unselectedIconColor = OtTheme.extra.ink2,
                unselectedTextColor = OtTheme.extra.ink2,
            )
        )
    }
}
// tabs: Home=ic_nav_home, Library=ic_nav_library, Results=ic_nav_results, Settings=ic_nav_settings
```

### Views / XML

```xml
<ImageView
    android:layout_width="24dp"
    android:layout_height="24dp"
    android:src="@drawable/ic_stat_distance"
    app:tint="@color/ot_ink2"
    android:importantForAccessibility="no" />
```

For `BottomNavigationView`, set `app:itemIconTint` to a selector of `ot_ember_ink` (checked) / `ot_ink2`, and `app:itemActiveIndicatorStyle` colour to `ot_ember_soft`.

## 4. Colours

Copy both `colors.xml` files into `res/values/` and `res/values-night/`. Dark mode then follows the system automatically.

| Token | Light | Dark | Use |
|---|---|---|---|
| `ot_bg` | #F6F5F2 | #0E1013 | Screen background |
| `ot_card` | #FFFFFF | #181B20 | Cards |
| `ot_muted` | #ECEAE5 | #22262C | Chips, segmented track, icon buttons |
| `ot_line` | #E4E1DB | #2A2E35 | 1dp card borders, dividers |
| `ot_ink` | #111418 | #F3F2EF | Primary text |
| `ot_ink2` | #565B63 | #A6ABB3 | Labels, secondary text, unselected icons |
| `ot_ember` | #C93A12 | #FF6A3D | Primary action, selected states |
| `ot_on_ember` | #FFFFFF | #1A0A04 | Text/icons on ember |
| `ot_ember_soft` | #FCE9E2 | #3A1E15 | Icon tiles, nav indicator |
| `ot_ember_ink` | #A82F0D | #FF8A63 | Links, icons on ember-soft |
| `ot_up` / `ot_up_soft` | #17704F / #E2F2EA | #4CC08F / #15302A | Increase chip |
| `ot_down` / `ot_down_soft` | #9A4A00 / #FBEBDD | #F0A35A / #352616 | Decrease chip (amber, not red) |
| `ot_brand_plus` | #F04E23 | #F04E23 | Logo only — never text |

- Remove the old mustard `#9C6200` and the old grey card colour.
- Turn **off** Material You dynamic colour on this screen so the brand accent stays consistent (already done in `Theme.kt`).
- All text pairs are ≥ 4.5:1 (WCAG 2.2 AA). Check any new colour before adding it.

## 5. Fonts

- **Inter** (400/500/600/700) for UI text, **Barlow Semi Condensed** (500/600) for metric numbers. Both are free Google Fonts.
- Option A: download the `.ttf` files from fonts.google.com and add to `res/font/` as `inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf`, `inter_bold.ttf`, `barlow_semi_condensed_medium.ttf`, `barlow_semi_condensed_semibold.ttf` (names used in `Type.kt`).
- Option B: Downloadable Fonts (*Layout editor › font › More fonts…*) to avoid bundling.
- Numbers must use tabular figures (`fontFeatureSettings = "tnum"`) so timers don't jitter.
- Use `sp` everywhere; test at the largest font scale. At ≥ 1.5× scale let the 2 × 2 stats grid become one column.

## 6. Layout rules (Home)

Order top → bottom: header (logo + "On device" chip) → greeting + date + streak → **Track live** card → 3 quick-action tiles → Last workout → Your training (7/30/90 segmented, week strip, 2 × 2 stats) → bottom nav.

- 20dp screen margins; 8dp spacing scale; 12dp between tiles; 28dp between sections.
- Radii: cards 24dp, tiles 20dp, buttons 14dp, icon boxes 12dp, chips 8dp.
- Cards: `ot_card` + 1dp `ot_line` border; no elevation (except selected segment).
- Every tappable element ≥ 48dp (share, segments, "History" link included).
- Segmented control: **selected = filled `ot_card` + bold**; unselected = transparent on `ot_muted`.
- Delta chips: arrow icon + colour + text, e.g. `↓ 1 · −3%`. Hide the chip when the change is 0. Add one caption: "Compared with the previous N days".
- Remove the decorative diagonal background line.

## 7. Copy changes

| Old | New |
|---|---|
| Your training starts here / Cristian | Good morning, Cristian (time-aware) + date |
| Create a new workout | New workout |
| Find a workout | Find workout |
| More (button) | More tools (tile) |
| Local only | On device |
| Last 7 days / 30 / 90 | 7 days / 30 days / 90 days |

## 8. QA checklist

- [ ] All old icons removed; no `▲ ▼ =` glyphs remain
- [ ] Icons tinted from tokens (no hard-coded colours) and correct in dark mode
- [ ] Icon-only buttons have `contentDescription`; decorative icons have `null`
- [ ] Touch targets ≥ 48dp (Accessibility Scanner passes)
- [ ] Largest font scale: nothing clipped
- [ ] TalkBack reads tiles, stats and deltas in order
