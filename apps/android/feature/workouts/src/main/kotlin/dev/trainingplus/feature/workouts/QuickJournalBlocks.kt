package dev.trainingplus.feature.workouts

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingCard
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.core.domain.JournalError
import dev.trainingplus.core.domain.JournalPrKind
import dev.trainingplus.core.domain.MovementPersonalRecord
import dev.trainingplus.core.domain.QuickJournal
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.JournalBlock
import dev.trainingplus.core.model.JournalBlockType
import dev.trainingplus.core.model.JournalMovementRow
import dev.trainingplus.core.model.JournalVolume
import dev.trainingplus.core.model.JournalWodFormat
import java.text.NumberFormat
import dev.trainingplus.core.designsystem.R as BrandR

/** What every block card needs from the canvas. */
internal class JournalBlockContext(
    val pounds: Boolean,
    val movements: Map<String, CatalogMovement>,
    val records: Map<String, MovementPersonalRecord>,
    val onEvent: (QuickJournalEvent) -> Unit,
    /** Opens the movement picker for the block's movement (null) or a row. */
    val pickMovement: (blockId: String, rowIndex: Int?) -> Unit,
    val deleteBlock: (index: Int, block: JournalBlock) -> Unit,
)

@Composable
internal fun JournalBlockCard(
    index: Int,
    count: Int,
    block: JournalBlock,
    error: JournalError?,
    context: JournalBlockContext,
    modifier: Modifier = Modifier,
) {
    BlockFrame(index, count, block, error, context, modifier) {
        when (block.type) {
            JournalBlockType.WARM_UP -> WarmUpBlockCard(index, block, context)
            JournalBlockType.SETS -> StrengthSetBlockCard(index, block, context)
            JournalBlockType.SUPERSET -> SupersetBlockCard(index, block, context)
            JournalBlockType.WORKOUT -> MetconWorkoutBlockCard(index, block, context)
        }
    }
}

@DrawableRes
internal fun journalBlockIcon(type: JournalBlockType): Int =
    when (type) {
        JournalBlockType.WARM_UP -> BrandR.drawable.ic_streak
        JournalBlockType.SETS -> BrandR.drawable.ic_tool_strength
        JournalBlockType.SUPERSET -> BrandR.drawable.ic_repeat
        JournalBlockType.WORKOUT -> BrandR.drawable.ic_stat_training_time
    }

@Composable
internal fun journalBlockTitle(type: JournalBlockType): String =
    stringResource(
        when (type) {
            JournalBlockType.WARM_UP -> R.string.journal_block_warm_up
            JournalBlockType.SETS -> R.string.journal_block_sets
            JournalBlockType.SUPERSET -> R.string.journal_block_superset
            JournalBlockType.WORKOUT -> R.string.journal_block_workout
        },
    )

@Composable
private fun BlockFrame(
    index: Int,
    count: Int,
    block: JournalBlock,
    error: JournalError?,
    context: JournalBlockContext,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = homeDesignColors
    OpenTrainingCard(modifier.fillMaxWidth().testTag("journal-block-$index")) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            if (block.type == JournalBlockType.SUPERSET) {
                Box(Modifier.width(5.dp).fillMaxHeight().background(colors.ember))
            }
            Column(
                Modifier.weight(1f).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(journalBlockIcon(block.type)), null, Modifier.size(20.dp), tint = colors.emberInk)
                    Text(
                        journalBlockTitle(block.type),
                        Modifier.weight(1f).padding(start = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    BlockMenu(index, count, block, context)
                }
                Column(Modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    content()
                    error?.let { JournalErrorText(it, "journal-block-$index-error") }
                }
            }
        }
    }
}

@Composable
private fun BlockMenu(
    index: Int,
    count: Int,
    block: JournalBlock,
    context: JournalBlockContext,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.testTag("journal-block-$index-menu")) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.journal_block_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.journal_move_up)) },
                onClick = {
                    expanded = false
                    context.onEvent(QuickJournalEvent.MoveBlock(block.id, up = true))
                },
                enabled = index > 0,
                modifier = Modifier.testTag("journal-block-$index-up"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.journal_move_down)) },
                onClick = {
                    expanded = false
                    context.onEvent(QuickJournalEvent.MoveBlock(block.id, up = false))
                },
                enabled = index < count - 1,
                modifier = Modifier.testTag("journal-block-$index-down"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.journal_delete_block), color = MaterialTheme.colorScheme.error) },
                onClick = {
                    expanded = false
                    context.deleteBlock(index, block)
                },
                modifier = Modifier.testTag("journal-block-$index-delete"),
            )
        }
    }
}

@Composable
internal fun StrengthSetBlockCard(
    index: Int,
    block: JournalBlock,
    context: JournalBlockContext,
) {
    val language = currentAppLanguage()
    val unit = loadUnit(context.pounds)
    val record = block.movement?.let(context.records::get)
    JournalMovementField(
        block.movement?.let { key -> context.movements[key]?.name(language) ?: key },
        "journal-block-$index-movement",
        onClick = { context.pickMovement(block.id, null) },
    )
    record?.let { RecordHint(it, context.pounds, "journal-block-$index-best") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val header = MaterialTheme.typography.labelMedium
        val ink = homeDesignColors.ink2
        Text(stringResource(R.string.journal_set_number), Modifier.width(24.dp), style = header, color = ink, textAlign = TextAlign.Center)
        Text(unit, Modifier.weight(1f), style = header, color = ink, textAlign = TextAlign.Center)
        Text(stringResource(R.string.journal_reps), Modifier.weight(1f), style = header, color = ink, textAlign = TextAlign.Center)
        Text("✓", Modifier.width(48.dp), style = header, color = ink, textAlign = TextAlign.Center)
        Box(Modifier.width(48.dp))
    }
    block.sets.forEachIndexed { setIndex, set ->
        val number = setIndex + 1
        val doneDescription = stringResource(R.string.journal_set_done, number)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "$number",
                Modifier.width(24.dp),
                style = MaterialTheme.typography.titleSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                textAlign = TextAlign.Center,
            )
            JournalNumberField(
                set.load,
                { context.onEvent(QuickJournalEvent.UpdateSet(block.id, setIndex, load = it)) },
                JournalNumberKind.DECIMAL,
                "journal-set-$index-$setIndex-load",
                Modifier.weight(1f),
                description = stringResource(R.string.journal_set_load, number),
            )
            JournalNumberField(
                set.reps,
                { context.onEvent(QuickJournalEvent.UpdateSet(block.id, setIndex, reps = it)) },
                JournalNumberKind.WHOLE,
                "journal-set-$index-$setIndex-reps",
                Modifier.weight(1f),
                description = stringResource(R.string.journal_set_reps, number),
            )
            Checkbox(
                set.done,
                { context.onEvent(QuickJournalEvent.UpdateSet(block.id, setIndex, done = it)) },
                Modifier.size(48.dp).semantics { contentDescription = doneDescription }.testTag("journal-set-$index-$setIndex-done"),
            )
            IconButton(
                onClick = { context.onEvent(QuickJournalEvent.RemoveSet(block.id, setIndex)) },
                modifier = Modifier.testTag("journal-set-$index-$setIndex-remove"),
            ) {
                Icon(Icons.Default.Close, stringResource(R.string.journal_remove_set, number), tint = homeDesignColors.ink2)
            }
        }
        PrBadge(
            prKinds(context, block.movement, set.load, set.reps.trim().toIntOrNull()),
            "journal-set-$index-$setIndex-pr",
            Modifier.padding(start = 30.dp),
        )
    }
    AddButton(
        stringResource(R.string.journal_add_set),
        "journal-add-set-$index",
        enabled = block.sets.size < QuickJournal.MAX_SETS,
    ) { context.onEvent(QuickJournalEvent.AddSet(block.id)) }
}

@Composable
internal fun SupersetBlockCard(
    index: Int,
    block: JournalBlock,
    context: JournalBlockContext,
) {
    JournalNumberField(
        block.rounds,
        { context.onEvent(QuickJournalEvent.UpdateBlockField(block.id, JournalBlockField.ROUNDS, it)) },
        JournalNumberKind.WHOLE,
        "journal-rounds-$index",
        Modifier.fillMaxWidth(),
        label = stringResource(R.string.journal_rounds),
        prominent = true,
    )
    block.rows.forEachIndexed { rowIndex, row ->
        MovementRow(index, rowIndex, block, row, context) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                JournalNumberField(
                    row.load,
                    { context.onEvent(QuickJournalEvent.UpdateRow(block.id, rowIndex, load = it)) },
                    JournalNumberKind.DECIMAL,
                    "journal-row-$index-$rowIndex-load",
                    Modifier.weight(1f),
                    label = loadUnit(context.pounds),
                )
                JournalNumberField(
                    row.amount,
                    { context.onEvent(QuickJournalEvent.UpdateRow(block.id, rowIndex, amount = it, volume = JournalVolume.REPS)) },
                    JournalNumberKind.WHOLE,
                    "journal-row-$index-$rowIndex-amount",
                    Modifier.weight(1f),
                    label = stringResource(R.string.journal_reps),
                )
            }
            PrBadge(prKinds(context, row.movement, row.load, row.amount.trim().toIntOrNull()), "journal-row-$index-$rowIndex-pr")
        }
    }
    AddButton(stringResource(R.string.journal_add_movement), "journal-add-row-$index", block.rows.size < QuickJournalEditor.MAX_ROWS) {
        val newRow = block.rows.size
        context.onEvent(QuickJournalEvent.AddRow(block.id))
        context.pickMovement(block.id, newRow)
    }
    BlockNotes(index, block, context, stringResource(R.string.journal_block_notes))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MetconWorkoutBlockCard(
    index: Int,
    block: JournalBlock,
    context: JournalBlockContext,
) {
    fun field(
        field: JournalBlockField,
        value: String,
    ) = context.onEvent(QuickJournalEvent.UpdateBlockField(block.id, field, value))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        JournalWodFormat.entries.forEach { format ->
            FilterChip(
                selected = block.format == format,
                onClick = { context.onEvent(QuickJournalEvent.UpdateWodFormat(block.id, format)) },
                label = { Text(formatLabel(format)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("journal-format-$index-${format.name}"),
            )
        }
    }
    when (block.format) {
        JournalWodFormat.FOR_TIME ->
            JournalNumberField(
                block.timeCapMin,
                { field(JournalBlockField.TIME_CAP, it) },
                JournalNumberKind.DECIMAL,
                "journal-timecap-$index",
                Modifier.fillMaxWidth(),
                label = stringResource(R.string.journal_time_cap),
            )
        JournalWodFormat.AMRAP ->
            JournalNumberField(
                block.durationMin,
                { field(JournalBlockField.DURATION, it) },
                JournalNumberKind.DECIMAL,
                "journal-duration-$index",
                Modifier.fillMaxWidth(),
                label = stringResource(R.string.journal_duration),
            )
        JournalWodFormat.EMOM ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                JournalNumberField(
                    block.everyMin,
                    { field(JournalBlockField.EVERY, it) },
                    JournalNumberKind.DECIMAL,
                    "journal-every-$index",
                    Modifier.weight(1f),
                    label = stringResource(R.string.journal_every),
                )
                JournalNumberField(
                    block.totalMin,
                    { field(JournalBlockField.TOTAL, it) },
                    JournalNumberKind.DECIMAL,
                    "journal-total-$index",
                    Modifier.weight(1f),
                    label = stringResource(R.string.journal_total),
                )
            }
        JournalWodFormat.TABATA_OTHER ->
            JournalNumberField(
                block.rounds,
                { field(JournalBlockField.ROUNDS, it) },
                JournalNumberKind.WHOLE,
                "journal-rounds-$index",
                Modifier.fillMaxWidth(),
                label = stringResource(R.string.journal_rounds) + " (${QuickJournal.DEFAULT_TABATA_ROUNDS})",
            )
    }
    block.rows.forEachIndexed { rowIndex, row ->
        MovementRow(index, rowIndex, block, row, context) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AmountField(index, rowIndex, block, row, context, Modifier.weight(1f))
                VolumeDropdown(index, rowIndex, block, row, context)
                JournalNumberField(
                    row.load,
                    { context.onEvent(QuickJournalEvent.UpdateRow(block.id, rowIndex, load = it)) },
                    JournalNumberKind.DECIMAL,
                    "journal-row-$index-$rowIndex-load",
                    Modifier.weight(1f),
                    label = loadUnit(context.pounds),
                )
            }
            PrBadge(prKinds(context, row.movement, row.load, null), "journal-row-$index-$rowIndex-pr")
        }
    }
    AddButton(stringResource(R.string.journal_add_movement), "journal-add-row-$index", block.rows.size < QuickJournalEditor.MAX_ROWS) {
        val newRow = block.rows.size
        context.onEvent(QuickJournalEvent.AddRow(block.id))
        context.pickMovement(block.id, newRow)
    }
    MetconResult(index, block, context)
    BlockNotes(index, block, context, stringResource(R.string.journal_block_notes))
}

@Composable
private fun MetconResult(
    index: Int,
    block: JournalBlock,
    context: JournalBlockContext,
) {
    fun field(
        field: JournalBlockField,
        value: String,
    ) = context.onEvent(QuickJournalEvent.UpdateBlockField(block.id, field, value))
    when (block.format) {
        JournalWodFormat.FOR_TIME -> {
            val capped = block.timeCapMin.isNotBlank()
            if (capped) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.journal_finished_under_cap), Modifier.weight(1f))
                    Switch(
                        block.finished,
                        { context.onEvent(QuickJournalEvent.UpdateFinished(block.id, it)) },
                        Modifier.testTag("journal-finished-$index"),
                    )
                }
            }
            val time = !capped || block.finished
            JournalNumberField(
                block.result,
                { field(JournalBlockField.RESULT, it) },
                if (time) JournalNumberKind.TIME else JournalNumberKind.WHOLE,
                "journal-result-$index",
                Modifier.fillMaxWidth(),
                label = stringResource(if (time) R.string.journal_result_time else R.string.journal_reps_at_cap),
                prominent = true,
            )
        }
        JournalWodFormat.AMRAP ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                JournalNumberField(
                    block.result,
                    { field(JournalBlockField.RESULT, it) },
                    JournalNumberKind.WHOLE,
                    "journal-result-$index",
                    Modifier.weight(1f),
                    label = stringResource(R.string.journal_rounds),
                    prominent = true,
                )
                JournalNumberField(
                    block.resultReps,
                    { field(JournalBlockField.RESULT_REPS, it) },
                    JournalNumberKind.WHOLE,
                    "journal-result-reps-$index",
                    Modifier.weight(1f),
                    label = stringResource(R.string.journal_extra_reps),
                    prominent = true,
                )
            }
        JournalWodFormat.EMOM -> Unit
        JournalWodFormat.TABATA_OTHER ->
            JournalNumberField(
                block.result,
                { field(JournalBlockField.RESULT, it) },
                JournalNumberKind.WHOLE,
                "journal-result-$index",
                Modifier.fillMaxWidth(),
                label = stringResource(R.string.journal_total_reps),
            )
    }
}

@Composable
internal fun WarmUpBlockCard(
    index: Int,
    block: JournalBlock,
    context: JournalBlockContext,
) {
    block.rows.forEachIndexed { rowIndex, row ->
        MovementRow(index, rowIndex, block, row, context) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AmountField(index, rowIndex, block, row, context, Modifier.weight(1f))
                VolumeDropdown(index, rowIndex, block, row, context)
            }
        }
    }
    AddButton(stringResource(R.string.journal_add_movement), "journal-add-row-$index", block.rows.size < QuickJournalEditor.MAX_ROWS) {
        val newRow = block.rows.size
        context.onEvent(QuickJournalEvent.AddRow(block.id))
        context.pickMovement(block.id, newRow)
    }
    BlockNotes(index, block, context, stringResource(R.string.journal_warm_up_notes))
}

/** Movement selector with a remove button, followed by the row's own fields. */
@Composable
private fun MovementRow(
    index: Int,
    rowIndex: Int,
    block: JournalBlock,
    row: JournalMovementRow,
    context: JournalBlockContext,
    fields: @Composable ColumnScope.() -> Unit,
) {
    val language = currentAppLanguage()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            JournalMovementField(
                row.movement?.let { key -> context.movements[key]?.name(language) ?: key },
                "journal-row-$index-$rowIndex-movement",
                onClick = { context.pickMovement(block.id, rowIndex) },
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { context.onEvent(QuickJournalEvent.RemoveRow(block.id, rowIndex)) },
                modifier = Modifier.testTag("journal-row-$index-$rowIndex-remove"),
            ) {
                Icon(Icons.Default.Close, stringResource(R.string.journal_remove_movement), tint = homeDesignColors.ink2)
            }
        }
        fields()
    }
}

@Composable
private fun AmountField(
    index: Int,
    rowIndex: Int,
    block: JournalBlock,
    row: JournalMovementRow,
    context: JournalBlockContext,
    modifier: Modifier,
) {
    JournalNumberField(
        row.amount,
        { context.onEvent(QuickJournalEvent.UpdateRow(block.id, rowIndex, amount = it)) },
        when (row.volume) {
            JournalVolume.TIME -> JournalNumberKind.TIME
            JournalVolume.METRES -> JournalNumberKind.DECIMAL
            else -> JournalNumberKind.WHOLE
        },
        "journal-row-$index-$rowIndex-amount",
        modifier,
        label = stringResource(R.string.journal_amount),
    )
}

@Composable
private fun VolumeDropdown(
    index: Int,
    rowIndex: Int,
    block: JournalBlock,
    row: JournalMovementRow,
    context: JournalBlockContext,
) {
    var expanded by remember { mutableStateOf(false) }
    val tag = "journal-row-$index-$rowIndex-unit"
    val description = stringResource(R.string.journal_unit)
    Box {
        OpenTrainingOutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = description }.testTag(tag),
        ) {
            Text(volumeLabel(row.volume), maxLines = 1)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            JournalVolume.entries.forEach { volume ->
                DropdownMenuItem(
                    text = { Text(volumeLabel(volume)) },
                    onClick = {
                        expanded = false
                        context.onEvent(QuickJournalEvent.UpdateRow(block.id, rowIndex, volume = volume))
                    },
                    modifier = Modifier.testTag("$tag-${volume.name}"),
                )
            }
        }
    }
}

@Composable
private fun BlockNotes(
    index: Int,
    block: JournalBlock,
    context: JournalBlockContext,
    label: String,
) {
    OutlinedTextField(
        block.notes,
        { context.onEvent(QuickJournalEvent.UpdateBlockField(block.id, JournalBlockField.NOTES, it)) },
        label = { Text(label) },
        colors = trainingFieldColors(),
        minLines = if (block.type == JournalBlockType.WARM_UP) 2 else 1,
        maxLines = 6,
        modifier = Modifier.fillMaxWidth().testTag("journal-block-$index-notes"),
    )
}

@Composable
private fun AddButton(
    label: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OpenTrainingTextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp).testTag(tag)) {
        Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
        Text(label, Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun RecordHint(
    record: MovementPersonalRecord,
    pounds: Boolean,
    tag: String,
) {
    val load = record.maxLoadKg?.let { formatLoad(it, pounds) } ?: return
    val oneRepMax = record.bestOneRepMaxKg?.let { formatLoad(it, pounds) }
    Text(
        if (oneRepMax == null) {
            stringResource(R.string.journal_best_load, load)
        } else {
            stringResource(R.string.journal_best, load, oneRepMax)
        },
        Modifier.testTag(tag),
        style = MaterialTheme.typography.bodySmall,
        color = homeDesignColors.ink2,
    )
}

private fun prKinds(
    context: JournalBlockContext,
    movement: String?,
    load: String,
    reps: Int?,
): Set<JournalPrKind> {
    val record = movement?.let(context.records::get) ?: return emptySet()
    return QuickJournal.evaluate(QuickJournal.loadKg(load, context.pounds), reps, record)
}

@Composable
private fun loadUnit(pounds: Boolean): String = stringResource(if (pounds) R.string.journal_unit_lb else R.string.journal_unit_kg)

@Composable
private fun formatLoad(
    kg: Double,
    pounds: Boolean,
): String {
    val locale = LocalConfiguration.current.locales[0]
    val number =
        NumberFormat.getNumberInstance(locale).apply {
            maximumFractionDigits = 1
            isGroupingUsed = false
        }
    return number.format(if (pounds) kg / ScoreRules.POUNDS_TO_KG else kg) + " " + loadUnit(pounds)
}

@Composable
private fun formatLabel(format: JournalWodFormat): String =
    stringResource(
        when (format) {
            JournalWodFormat.FOR_TIME -> R.string.journal_format_for_time
            JournalWodFormat.AMRAP -> R.string.journal_format_amrap
            JournalWodFormat.EMOM -> R.string.journal_format_emom
            JournalWodFormat.TABATA_OTHER -> R.string.journal_format_tabata_other
        },
    )

@Composable
private fun volumeLabel(volume: JournalVolume): String =
    stringResource(
        when (volume) {
            JournalVolume.REPS -> R.string.journal_volume_reps
            JournalVolume.CALORIES -> R.string.journal_volume_calories
            JournalVolume.METRES -> R.string.journal_volume_metres
            JournalVolume.TIME -> R.string.journal_volume_time
        },
    )
