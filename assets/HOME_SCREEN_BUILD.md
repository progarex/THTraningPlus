# OpenTraining+ — Building the new Home screen (pixel-match guide)

This guide turns the "Home — light" / "Home — dark" boards into a Jetpack Compose screen that matches the design. Do the setup in `README.md` first (icons, `colors.xml`, `Color.kt`, `Theme.kt`, `Type.kt`, fonts).

The design board is 390 × 844 dp per phone screen (the board is drawn taller so the whole scroll is visible). All values below are **dp** for sizes and **sp** for text.

---

## 0. Screen anatomy

```
┌──────────────────────────────────────┐
│ [logo]                 (▯ On device) │  A. Header            padding 20 / top 16 / bottom 8
│                                      │
│ Saturday, 24 October                 │  B. Greeting          top 12
│ Good morning, Cristian               │
│ (🔥 7-day streak)                    │
│                                      │
│ ┌──────────────────────────────────┐ │  C. Track live card   top 20, height ≥ 96
│ │ [◎] Track live               (▶) │ │
│ │     Start a session and record…  │ │
│ └──────────────────────────────────┘ │
│ ┌────────┐ ┌────────┐ ┌────────┐     │  D. Quick actions     top 12, 3 cols, gap 12, height ≥ 104
│ │[+]     │ │[⌕]     │ │[▦]     │     │
│ │New     │ │Find    │ │More    │     │
│ └────────┘ └────────┘ └────────┘     │
│                                      │
│ Last workout                History ›│  E. Last workout      top 28
│ ┌──────────────────────────────────┐ │
│ │ QA · Amber Circuit          (⇪)  │ │
│ │ Today [RX]                       │ │
│ │ 5:00  Result · time              │ │
│ │ [⟳ Repeat]   [View details]      │ │
│ └──────────────────────────────────┘ │
│                                      │
│ Your training                        │  F. Training summary  top 28, bottom 24
│ [ 7 days | 30 days | 90 days ]       │
│ ┌──────────────────────────────────┐ │
│ │ Active days            7 of 7    │ │
│ │ (✓)(✓)(✓)(✓)(✓)(✓)(✓)            │ │
│ │ ──────────────────────────────── │ │
│ │ Sessions        Training time    │ │
│ │ 35              6:15:44          │ │
│ │ [↓ 1 · −3%]     [↑ 15:44 · +4%]  │ │
│ │ Distance        PRs              │ │
│ │ 13.14 km        0                │ │
│ │ [↓ 4.56 km·−26%][No change]      │ │
│ │ Compared with the previous 7 days│ │
│ └──────────────────────────────────┘ │
├──────────────────────────────────────┤
│  (⌂)     ◇      ▥       ⚙            │  G. Bottom nav (Scaffold bottomBar)
│  Home  Library Results Settings      │
└──────────────────────────────────────┘
```

**Global rules**

| Item | Value |
|---|---|
| Screen background | `ot_bg` (`MaterialTheme.colorScheme.background`) |
| Horizontal screen margin | 20 |
| Gap between sections (E, F) | 28 |
| Card | `ot_card` fill, 1 dp `ot_line` border, radius 24, padding 20, **no elevation** |
| Tile | `ot_card` fill, 1 dp `ot_line` border, radius 20, padding 14 |
| Button | height 44 (touch area 48), radius 14 |
| Section heading | Inter Bold 18/24, `ot_ink` |
| Labels | Inter Medium 13/18, `ot_ink2` |
| Numbers | Barlow Semi Condensed SemiBold, tabular figures |

Wrap everything in `OpenTrainingTheme { … }`. The page scrolls (`LazyColumn` or `Column + verticalScroll`); the bottom nav stays fixed.

---

## 1. Shared building blocks

Create `ui/home/HomeComponents.kt`:

```kotlin
package com.opentraining.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opentraining.ui.theme.OtTheme

val ScreenMargin = 20.dp
val CardShape = RoundedCornerShape(24.dp)
val TileShape = RoundedCornerShape(20.dp)
val ButtonShape = RoundedCornerShape(14.dp)

/** Flat bordered card used by Last workout and Your training. */
@Composable
fun OtCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, OtTheme.extra.line),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.padding(20.dp), content = content)
    }
}

/** Rounded square holding an icon (quick-action tiles, hero card). */
@Composable
fun IconBox(
    @DrawableRes icon: Int,
    background: Color,
    tint: Color,
    boxSize: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    corner: Dp = 12.dp,
) {
    Box(
        Modifier.size(boxSize).background(background, RoundedCornerShape(corner)),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Small pill: streak, "On device", RX, delta chips. */
@Composable
fun Chip(
    text: String,
    background: Color,
    content: Color,
    @DrawableRes icon: Int? = null,
    height: Dp = 24.dp,
    corner: Dp = 8.dp,
    iconSize: Dp = 12.dp,
    fontSize: Int = 12,
    weight: FontWeight = FontWeight.SemiBold,
) {
    Row(
        Modifier.height(height).background(background, RoundedCornerShape(corner)).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) Icon(painterResource(icon), null, tint = content, modifier = Modifier.size(iconSize))
        Text(text, color = content, fontSize = fontSize.sp, fontWeight = weight)
    }
}

@Composable
fun SectionHeader(title: String, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}
```

---

## 2. Section by section

### A. Header

| Property | Value |
|---|---|
| Padding | start/end 20, top 16, bottom 8 |
| Logo | **existing logo asset**, height 30, left aligned. Do not recolour. |
| Chip | height 32, radius full (16), padding h 12, bg `ot_muted`, text Inter Medium 13 `ot_ink2`, icon `ic_on_device` 16 `ot_ink2`, gap 6 |

```kotlin
@Composable
fun HomeHeader() {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.logo_opentraining), // existing asset
            contentDescription = "OpenTraining+",
            modifier = Modifier.height(30.dp)
        )
        Spacer(Modifier.weight(1f))
        Chip(
            text = "On device", icon = R.drawable.ic_on_device,
            background = OtTheme.extra.muted, content = OtTheme.extra.ink2,
            height = 32.dp, corner = 16.dp, iconSize = 16.dp, fontSize = 13, weight = FontWeight.Medium
        )
    }
}
```

> In dark mode the logo's dark arc must turn light (`ot_ink` dark = #F3F2EF). If the logo is a vector, tint only the arc/wordmark paths; the orange plus stays #F04E23. If it's a bitmap, add a `drawable-night` version.

### B. Greeting

| Element | Style |
|---|---|
| Date | Inter Medium 14, `ot_ink2`, format `EEEE, d MMMM` |
| Greeting | Inter Bold 28/34, letter-spacing −0.02em, `ot_ink` (`headlineMedium`) |
| Streak chip | top 8, height 28, radius 14, bg `ot_ember_soft`, text Inter SemiBold 13 `ot_ember_ink`, icon `ic_streak` 16, gap 6. **Hide when streak < 2.** |

Greeting text: 05:00–11:59 "Good morning", 12:00–17:59 "Good afternoon", else "Good evening", then `, {firstName}`.

```kotlin
@Composable
fun Greeting(dateText: String, greeting: String, streakDays: Int) {
    Column(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(dateText, color = OtTheme.extra.ink2, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(greeting, style = MaterialTheme.typography.headlineMedium)
        if (streakDays >= 2) {
            Spacer(Modifier.height(4.dp))
            Chip(
                text = "$streakDays-day streak", icon = R.drawable.ic_streak,
                background = OtTheme.extra.emberSoft, content = OtTheme.extra.emberInk,
                height = 28.dp, corner = 14.dp, iconSize = 16.dp, fontSize = 13
            )
        }
    }
}
```

### C. Track live (primary action)

| Property | Value |
|---|---|
| Container | full width, min height 96, radius 24, padding 20, bg `ot_ember` (`colorScheme.primary`), gap 16 |
| Left icon box | 52 × 52, radius 16, bg white @ 20% alpha, icon `ic_track_live` 28, tint `ot_on_ember` |
| Title | "Track live", Inter Bold 20/26, `ot_on_ember` |
| Subtitle | "Start a session and record as you go", Inter 14/20, `ot_on_ember` @ 90% alpha |
| Play button | 44 circle, bg `ot_on_ember`, icon `ic_play` 20 tinted `ot_ember` |
| Whole card is one click target | ripple on the card, `Role.Button`, semantics label "Track live" |

```kotlin
@Composable
fun TrackLiveCard(onClick: () -> Unit) {
    val on = MaterialTheme.colorScheme.onPrimary
    Surface(
        onClick = onClick,
        shape = CardShape,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp).heightIn(min = 96.dp)
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IconBox(R.drawable.ic_track_live, background = Color.White.copy(alpha = 0.2f), tint = on,
                boxSize = 52.dp, iconSize = 28.dp, corner = 16.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Track live", color = on, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
                Text("Start a session and record as you go", color = on.copy(alpha = 0.9f), fontSize = 14.sp, lineHeight = 20.sp)
            }
            Box(Modifier.size(44.dp).background(on, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_play), null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp))
            }
        }
    }
}
```

### D. Quick actions

| Property | Value |
|---|---|
| Row | padding h 20, top 12, 3 equal columns (`weight(1f)`), gap 12 |
| Tile | min height 104, radius 20, padding 14, `ot_card` + 1 dp `ot_line`, content top-left, gap 12 |
| Icon box | 40 × 40, radius 12, icon 22 |
| Label | Inter SemiBold 14/18, `ot_ink`, max 2 lines |

| Tile | Icon | Box bg | Icon tint |
|---|---|---|---|
| New workout | `ic_new_workout` | `ot_ember_soft` | `ot_ember_ink` |
| Find workout | `ic_find_workout` | `ot_ember_soft` | `ot_ember_ink` |
| More tools | `ic_more_tools` | `ot_muted` | `ot_ink` |

```kotlin
@Composable
fun QuickActions(onNew: () -> Unit, onFind: () -> Unit, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val x = OtTheme.extra
        QuickTile("New workout", R.drawable.ic_new_workout, x.emberSoft, x.emberInk, onNew, Modifier.weight(1f))
        QuickTile("Find workout", R.drawable.ic_find_workout, x.emberSoft, x.emberInk, onFind, Modifier.weight(1f))
        QuickTile("More tools", R.drawable.ic_more_tools, x.muted, MaterialTheme.colorScheme.onSurface, onMore, Modifier.weight(1f))
    }
}

@Composable
fun QuickTile(label: String, icon: Int, boxBg: Color, tint: Color, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick, shape = TileShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, OtTheme.extra.line),
        modifier = modifier.heightIn(min = 104.dp)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBox(icon, boxBg, tint)
            Text(label, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
        }
    }
}
```

### E. Last workout

| Element | Value |
|---|---|
| Section padding | h 20, top 28; header→card gap 12 |
| Header | "Last workout" (titleMedium) + "History" link: Inter SemiBold 14 `ot_ember_ink` + `ic_chevron_right` 18, min height 48 |
| Card | `OtCard`, inner gap 16 |
| Title | Inter SemiBold 18/24 `ot_ink` |
| Meta row | "Today" Inter 14 `ot_ink2`, gap 8, **RX badge**: height 22, radius 6, padding h 8, bg `ot_ink`, text `ot_bg`, Inter Bold 12, letter-spacing 0.04em |
| Share | `IconButton` 44 circle, bg `ot_muted`, `ic_share` 20 `ot_ink`, contentDescription "Share workout"; top-aligned to the title |
| Result | value `OtMetricXL` (48/48) + "Result · time" Inter 14 `ot_ink2`, baseline-aligned, gap 10 |
| Buttons | two equal (`weight(1f)`), gap 10, height 44, radius 14 |
| Repeat | bg `ot_ember_soft`, text/icon `ot_ember_ink`, `ic_repeat` 18, Inter SemiBold 15 |
| View details | `OutlinedButton`, 1 dp `ot_line`, text `ot_ink`, Inter SemiBold 15 |

Use "Result · reps" or "Result · load" instead of "Result · time" depending on the workout's score type.

```kotlin
@Composable
fun LastWorkout(w: WorkoutSummary, onHistory: () -> Unit, onShare: () -> Unit, onRepeat: () -> Unit, onDetails: () -> Unit) {
    val x = OtTheme.extra
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader("Last workout") {
            TextButton(onClick = onHistory, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("History", color = x.emberInk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Icon(painterResource(R.drawable.ic_chevron_right), null, tint = x.emberInk, modifier = Modifier.size(18.dp))
            }
        }
        OtCard {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(w.title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(w.dateLabel, color = x.ink2, fontSize = 14.sp)
                        w.division?.let {
                            Chip(it, background = MaterialTheme.colorScheme.onBackground,
                                content = MaterialTheme.colorScheme.background, height = 22.dp, corner = 6.dp,
                                weight = FontWeight.Bold)
                        }
                    }
                }
                IconButton(onClick = onShare, modifier = Modifier.size(44.dp).background(x.muted, CircleShape)) {
                    Icon(painterResource(R.drawable.ic_share), contentDescription = "Share workout", modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(w.result, style = OtMetricXL, modifier = Modifier.alignByBaseline())
                Text("Result · ${w.scoreType}", color = x.ink2, fontSize = 14.sp, modifier = Modifier.alignByBaseline())
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onRepeat, shape = ButtonShape, modifier = Modifier.weight(1f).height(44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = x.emberSoft, contentColor = x.emberInk),
                    elevation = null
                ) {
                    Icon(painterResource(R.drawable.ic_repeat), null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Repeat", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
                OutlinedButton(
                    onClick = onDetails, shape = ButtonShape, modifier = Modifier.weight(1f).height(44.dp),
                    border = BorderStroke(1.dp, x.line),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                ) { Text("View details", fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
            }
        }
    }
}
```

### F. Your training

**Segmented control**

| Property | Value |
|---|---|
| Track | full width, bg `ot_muted`, radius 14, padding 4, gap 4, 3 equal segments |
| Segment | height 44, radius 10, Inter SemiBold 14 |
| Selected | bg `ot_card`, text `ot_ink`, shadow 1 dp (`shadowElevation = 1.dp`) |
| Unselected | transparent, text `ot_ink2` |
| Semantics | `Modifier.selectable(selected, role = Role.Tab)` |

```kotlin
enum class Period(val days: Int, val label: String) { D7(7, "7 days"), D30(30, "30 days"), D90(90, "90 days") }

@Composable
fun PeriodSelector(current: Period, onSelect: (Period) -> Unit) {
    val x = OtTheme.extra
    Row(
        Modifier.fillMaxWidth().background(x.muted, RoundedCornerShape(14.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Period.values().forEach { p ->
            val selected = p == current
            Surface(
                modifier = Modifier.weight(1f).height(44.dp)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(p) }),
                shape = RoundedCornerShape(10.dp),
                color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                shadowElevation = if (selected) 1.dp else 0.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(p.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else x.ink2)
                }
            }
        }
    }
}
```

**Summary card** (`OtCard`, inner gap 20)

1. **Active days row** — label row: `ic_stat_active_days` 18 + "Active days" (label style) on the left; on the right `7` (Barlow SemiBold 20 `ot_ink`) + " of 7 · same as before" (Inter 13 `ot_ink2`).
2. **Week strip** — 7 equal columns, gap 6. Each: 34 circle + day label (Inter Medium 12 `ot_ink2`), gap 6.
   - Active day: circle `ot_ember`, `ic_check` 16 tinted `ot_on_ember`.
   - Inactive day: circle `ot_muted`, no icon.
   - Today: add a 2 dp `ot_ink` ring if not active yet.
   - For 30/90 days, replace the strip with a compact bar or dot grid of the same colours (one dot per day, 10 dp, gap 4).
3. **Divider** — 1 dp `ot_line`.
4. **Metrics grid** — 2 columns, column gap 16, row gap 20. Each cell, gap 6:
   - label row: icon 18 `ot_ink2` + label Inter Medium 13 `ot_ink2`, gap 6
   - value: `OtMetric` (Barlow SemiBold 34/38). Units ("km") Barlow Medium 18 `ot_ink2` via `buildAnnotatedString`.
   - delta chip (height 24, radius 8, Inter SemiBold 12, arrow 12):
     - increase → `ic_delta_up`, bg `ot_up_soft`, fg `ot_up`, text `"{abs} · +{pct}%"`
     - decrease → `ic_delta_down`, bg `ot_down_soft`, fg `ot_down`, text `"{abs} · −{pct}%"` (use the real minus sign U+2212)
     - zero → neutral chip "No change", bg `ot_muted`, fg `ot_ink2`
5. **Caption** — "Compared with the previous {N} days", Inter 12 `ot_ink2`.

Cells: Sessions (`ic_stat_sessions`), Training time (`ic_stat_training_time`), Distance (`ic_stat_distance`), PRs (`ic_stat_pr`).

```kotlin
data class Metric(val label: String, val icon: Int, val value: String, val unit: String?, val delta: Delta)
sealed interface Delta { data class Up(val text: String) : Delta; data class Down(val text: String) : Delta; object None : Delta }

@Composable
fun MetricCell(m: Metric, modifier: Modifier = Modifier) {
    val x = OtTheme.extra
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(m.icon), null, tint = x.ink2, modifier = Modifier.size(18.dp))
            Text(m.label, color = x.ink2, style = MaterialTheme.typography.labelMedium)
        }
        Text(
            buildAnnotatedString {
                append(m.value)
                m.unit?.let { withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium, color = x.ink2)) { append(" $it") } }
            },
            style = OtMetric
        )
        when (val d = m.delta) {
            is Delta.Up -> Chip(d.text, x.upSoft, x.up, R.drawable.ic_delta_up)
            is Delta.Down -> Chip(d.text, x.downSoft, x.down, R.drawable.ic_delta_down)
            Delta.None -> Chip("No change", x.muted, x.ink2)
        }
    }
}

@Composable
fun MetricsGrid(metrics: List<Metric>) {
    // 2 columns; collapse to 1 column at large font scale
    val cols = if (LocalDensity.current.fontScale >= 1.5f) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        metrics.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { MetricCell(it, Modifier.weight(1f)) }
                if (row.size < cols) Spacer(Modifier.weight(1f))
            }
        }
    }
}
```

Accessibility: merge each cell for TalkBack, e.g. `Modifier.semantics(mergeDescendants = true) { contentDescription = "Distance 13.14 kilometres, down 4.56 kilometres, 26 percent" }`.

### G. Bottom navigation

| Property | Value |
|---|---|
| Container | `ot_nav`, 1 dp top border `ot_line`, no elevation |
| Item | icon 22 + label Inter 12; min height 56 |
| Selected | indicator pill 56 × 32 `ot_ember_soft`, icon `ot_ember_ink`, label SemiBold `ot_ink` |
| Unselected | icon + label `ot_ink2`, Medium |

Use the `NavigationBar` snippet from `README.md`, and add the top border:

```kotlin
Column {
    HorizontalDivider(thickness = 1.dp, color = OtTheme.extra.line)
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) { /* items */ }
}
```

---

## 3. Putting the screen together

```kotlin
@Composable
fun HomeScreen(state: HomeUiState, actions: HomeActions) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { HomeBottomBar(current = Tab.Home, onSelect = actions::onTab) }
    ) { inner ->
        LazyColumn(contentPadding = PaddingValues(bottom = inner.calculateBottomPadding() + 24.dp)) {
            item { HomeHeader() }
            item { Greeting(state.dateText, state.greeting, state.streakDays) }
            item { TrackLiveCard(actions::onTrackLive) }
            item { QuickActions(actions::onNewWorkout, actions::onFindWorkout, actions::onMoreTools) }
            state.lastWorkout?.let { w ->
                item { LastWorkout(w, actions::onHistory, actions::onShare, actions::onRepeat, actions::onDetails) }
            }
            item {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Your training", style = MaterialTheme.typography.titleMedium)
                    PeriodSelector(state.period, actions::onPeriod)
                    OtCard {
                        ActiveDaysStrip(state.activeDays, state.period)
                        Spacer(Modifier.height(20.dp))
                        HorizontalDivider(color = OtTheme.extra.line)
                        Spacer(Modifier.height(20.dp))
                        MetricsGrid(state.metrics)
                        Spacer(Modifier.height(20.dp))
                        Text("Compared with the previous ${state.period.days} days",
                            color = OtTheme.extra.ink2, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
```

Edge-to-edge: call `enableEdgeToEdge()` in the Activity and let `Scaffold` handle insets; use a light status bar in light mode and a dark one in dark mode.

### Empty states

| Case | What to show |
|---|---|
| No workouts yet | Hide "Last workout"; show a card: "No workouts yet" + `Button` "Create your first workout" |
| No streak (< 2 days) | Hide the streak chip |
| No previous period data | Hide all delta chips and the caption |
| Distance 0 / not tracked | Show "—" in the value, no chip |

---

## 4. Match-check against the design

Put the phone (or emulator: Pixel 7, 412 dp wide, or a 390 dp custom device) next to the canvas board and check:

- [ ] Background is warm off-white (#F6F5F2), cards are pure white with a thin border, **no shadows**
- [ ] Side margins are 20 dp everywhere; tiles and cards line up on the same left/right edges
- [ ] Track live is the only solid-orange element above the fold
- [ ] Quick-action tiles are 104 dp tall, not the old 260 dp
- [ ] Numbers use Barlow Semi Condensed and don't shift width when they change
- [ ] Selected period is the **filled** segment
- [ ] Delta chips show arrow icon + coloured pill; no `▲ ▼ =` text glyphs
- [ ] Bottom nav: tinted pill behind the active icon; Results uses the bar-chart icon
- [ ] Dark mode (Settings › Display › Dark theme) matches the "Home — dark" board
- [ ] Largest font size: nothing clipped; metrics drop to one column
- [ ] Every tappable element ≥ 48 dp (Accessibility Scanner shows no target-size warnings)

Tip: take a screenshot at 390 dp width and overlay it at 50% opacity on the exported board PNG (Share › Export on the canvas) to spot spacing differences.
