# OpenTraining+: Muscle map (body front/back, male/female)

After a workout, the summary screen shows a front and back body figure and colours the muscle groups the session worked. This guide covers the assets, the data model and the Compose code. Design reference: the **"Workout summary: muscles worked"** and **"Body map: views + muscle groups"** boards on the design canvas.

## 1. Files

| Path | What it is |
|---|---|
| `android/compose/bodymap/BodyMapPaths.kt` | **Generated** path data for all 4 views + `MuscleGroup`, `BodyType`, `BodySide` enums |
| `android/compose/bodymap/BodyMap.kt` | `BodyMap`, `BodyMapPair`, `BodyMapLegend` composables + `Intensity`, `BodyMapColors` |
| `android/res/drawable/body_{male,female}_{front,back}.xml` | Static Vector Drawables (all muscles idle, each in a named `<group>`) for places that can't use Compose |
| `android/res/values(-night)/colors.xml` | New tokens: `ot_body_neutral`, `ot_muscle_idle`, `ot_muscle_secondary`, `ot_muscle_primary` |
| `body_map/body_map.json` | Source of truth: viewport, group ids, path data per view (use for iOS/web too) |
| `body_map/svg/` | Clean SVGs per view (`<g id="chest">` …) + highlighted examples (light/dark) |
| `body_map/preview_*.png` | Previews: all idle, example highlight light, example highlight dark |

Copy `bodymap/*.kt` into `com.opentraining.ui.bodymap` (change the package if needed).

## 2. Geometry

- Viewport **200 × 400** (1:2). Figure is centred on x = 100 and mirrored left/right.
- Shapes are flat and stylised, with small gaps between muscles. There are no outlines, so the figures stay clean at any size.
- Neutral parts (head, neck, hands, hips, knees, feet) are never highlighted.
- Female figures use narrower shoulders and waist, wider hips and a different chest shape. The muscle ids are the same.

## 3. Muscle groups

| id | Label | Front | Back |
|---|---|:-:|:-:|
| `chest` | Chest | ✓ | |
| `shoulders` | Shoulders | ✓ | ✓ |
| `biceps` | Biceps | ✓ | |
| `triceps` | Triceps | | ✓ |
| `forearms` | Forearms | ✓ | ✓ |
| `abs` | Abs | ✓ | |
| `obliques` | Obliques | ✓ | |
| `traps` | Traps | ✓ | ✓ |
| `lats` | Lats | | ✓ |
| `lower_back` | Lower back | | ✓ |
| `glutes` | Glutes | | ✓ |
| `quads` | Quads | ✓ | |
| `adductors` | Adductors | ✓ | |
| `hamstrings` | Hamstrings | | ✓ |
| `calves` | Calves | ✓ | ✓ |

A group that appears in both views (shoulders, forearms, traps, calves) is highlighted in both automatically.

## 4. Colours (intensity)

| Level | Light | Dark | Meaning |
|---|---|---|---|
| `PRIMARY` | #C93A12 | #FF6A3D | Main target of at least one exercise |
| `SECONDARY` | #F2A48A | #8A3A22 | Assisting muscle only |
| `NONE` (idle) | #DCD8D0 | #30353C | Not worked |
| Neutral body | #ECEAE5 | #22262C | Head, hands, knees, feet |

Colour is never the only cue: always show the legend and the Primary/Secondary chip lists under the figures.

## 5. Data model: from exercises to highlighted muscles

Each exercise in the library stores which muscles it targets:

```kotlin
data class Exercise(
    val id: String,
    val name: String,
    val primary: Set<MuscleGroup>,
    val secondary: Set<MuscleGroup> = emptySet(),
)
```

Aggregate the session. A muscle is **PRIMARY** if any exercise lists it as primary, otherwise **SECONDARY** if any lists it as secondary:

```kotlin
fun musclesWorked(exercises: List<Exercise>): Map<MuscleGroup, Intensity> {
    val out = mutableMapOf<MuscleGroup, Intensity>()
    exercises.forEach { e ->
        e.secondary.forEach { out.putIfAbsent(it, Intensity.SECONDARY) }
        e.primary.forEach { out[it] = Intensity.PRIMARY }
    }
    return out
}
```

Starter mapping (adjust with your coaches):

| Exercise | Primary | Secondary |
|---|---|---|
| Push-up / Bench press | chest, triceps | shoulders, abs |
| Overhead press / Push press | shoulders, triceps | traps, abs |
| Pull-up / Lat pulldown | lats, biceps | forearms, traps |
| Row (DB/barbell) | lats, traps | biceps, lower_back, forearms |
| Deadlift | hamstrings, glutes, lower_back | traps, forearms, quads |
| Back / Front squat | quads, glutes | adductors, lower_back, abs |
| Lunge | quads, glutes | hamstrings, adductors, calves |
| Thruster | quads, shoulders | glutes, triceps, abs |
| Kettlebell swing | glutes, hamstrings | lower_back, shoulders, forearms |
| Burpee | chest, quads | shoulders, triceps, abs |
| Sit-up / Toes-to-bar | abs | obliques, forearms |
| Run / Row erg | quads, calves | hamstrings, glutes (run) / lats, biceps (row) |
| Double-under | calves | shoulders, forearms |
| Wall ball | quads, shoulders | glutes, triceps |

Store this in the exercise library (DB/JSON), not hard-coded in UI.

**Optional (v2):** weight by volume. Count sets × reps (or time) per muscle, normalise to 0–1, and map ≥ 0.5 → PRIMARY, > 0 → SECONDARY.

## 6. Body type setting

- Add **Settings › Profile › Body figure: Male / Female** (default: Male, or ask during onboarding).
- Store as `BodyType` in local preferences (the app is "On device").
- The summary card offers a small Male/Female toggle that only changes the view. The saved setting stays as it is.

## 7. Building the "Muscles worked" card

Layout (matches the design board):

| Element | Spec |
|---|---|
| Card | `OtCard` (white, 1dp `ot_line`, radius 24, padding 20), inner gap 16 |
| Header row | "Muscles worked" (Inter Bold 18) + Male/Female segmented (height 40, radius 9, track `ot_muted`) |
| Figures | `BodyMapPair`: two columns, gap 16, each figure max height 280dp, caption "Front"/"Back" Inter Medium 12 `ot_ink2` |
| Legend | `BodyMapLegend`: 12dp dots + labels, gap 16 |
| Divider | 1dp `ot_line` |
| Chip lists | "Primary" label (Inter SemiBold 13 `ot_ink2`), chips height 32 radius full: Primary = `ot_ember` bg + `ot_on_ember` text; Secondary = `ot_ember_soft` bg + `ot_ember_ink` text; `FlowRow` gap 8 |

```kotlin
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusclesWorkedCard(worked: Map<MuscleGroup, Intensity>, savedType: BodyType) {
    var type by rememberSaveable { mutableStateOf(savedType) }
    val x = OtTheme.extra
    OtCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Muscles worked", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            BodyTypeToggle(type) { type = it }          // same pattern as PeriodSelector, 2 segments
        }
        Spacer(Modifier.height(16.dp))
        BodyMapPair(type, worked)
        Spacer(Modifier.height(16.dp))
        BodyMapLegend()
        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = x.line)
        Spacer(Modifier.height(16.dp))
        MuscleChips("Primary", worked.filterValues { it == Intensity.PRIMARY }.keys,
            bg = MaterialTheme.colorScheme.primary, fg = MaterialTheme.colorScheme.onPrimary)
        Spacer(Modifier.height(12.dp))
        MuscleChips("Secondary", worked.filterValues { it == Intensity.SECONDARY }.keys,
            bg = x.emberSoft, fg = x.emberInk)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleChips(title: String, groups: Set<MuscleGroup>, bg: Color, fg: Color) {
    if (groups.isEmpty()) return
    Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OtTheme.extra.ink2)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.sortedBy { it.ordinal }.forEach {
            Box(Modifier.height(32.dp).background(bg, RoundedCornerShape(50)).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center) {
                Text(it.label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
```

`BodyMap` animates each muscle's colour (450 ms) so the highlight fades in when the summary opens. It also sets a TalkBack description such as "Front view. Primary: Chest, Shoulders. Secondary: Abs."

## 8. Where it appears

1. **Workout summary** (after Finish in Track live / logging a result): the card above, under the result.
2. **Results › workout detail**: same card.
3. **Optional:** a Home "Your training" mini map showing muscles worked over the selected period (7/30/90 days). Use the same `BodyMapPair` at max height 180dp, and set intensity from frequency (worked on ≥ 3 days = PRIMARY).

## 9. Static use (no Compose)

`body_*.xml` drawables show every muscle as idle. To highlight in Views code, either:
- host `BodyMap` in a `ComposeView` (recommended), or
- copy the drawable, change `android:fillColor` of the named groups to `@color/ot_muscle_primary` / `secondary`, and make one drawable per state (only for fixed marketing/onboarding images).

## 10. QA checklist

- [ ] All 4 views render with no gaps or overlaps at 120dp, 200dp and 280dp heights
- [ ] Shared groups (shoulders, forearms, traps, calves) light up on both views
- [ ] Dark mode uses the dark intensity colours
- [ ] Legend + chip lists present (meaning not by colour alone)
- [ ] TalkBack reads front/back descriptions with the muscle names
- [ ] Body type follows Settings; the in-card toggle doesn't overwrite it
- [ ] A workout with no muscle data hides the card (don't show an all-grey figure)
