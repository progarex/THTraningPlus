package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingChip
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.core.domain.JournalError
import dev.trainingplus.core.domain.JournalPrKind
import dev.trainingplus.core.designsystem.R as BrandR

private const val MAX_PENDING_ECHOES = 16

/** What a [JournalNumberField] accepts and which keyboard it opens. */
enum class JournalNumberKind {
    /** Loads and minutes: digits with one optional comma or dot. */
    DECIMAL,

    /** Reps, rounds and calories: whole numbers. */
    WHOLE,

    /** Time digits shown as mm:ss (e.g. 1500 -> 15:00). */
    TIME,
    ;

    /** [raw] if acceptable for this kind, otherwise null (the edit is ignored). */
    fun accept(raw: String): String? =
        when (this) {
            DECIMAL ->
                raw.takeIf { text ->
                    text.length <= 7 && text.all { it.isDigit() || it == '.' || it == ',' } && text.count { it == '.' || it == ',' } <= 1
                }
            WHOLE -> raw.takeIf { text -> text.length <= 6 && text.all(Char::isDigit) }
            TIME -> raw.takeIf { text -> text.length <= 6 && text.all(Char::isDigit) }
        }
}

/**
 * Numeric journal input: selects all text on focus so typing replaces the value, numeric/decimal keyboard, Next IME
 * action, tabular numerals and at least a 48dp touch target. [label] null keeps the field compact (table cells); pass a
 * [description] then for accessibility.
 */
@Composable
internal fun JournalNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    kind: JournalNumberKind,
    tag: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    description: String? = null,
    prominent: Boolean = false,
    isError: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    var focused by remember { mutableStateOf(false) }
    var selectAllPending by remember { mutableStateOf(false) }
    var external by remember { mutableStateOf(value) }
    val sent = remember { ArrayDeque<String>() }
    if (value != external) {
        // Own edits come back a frame later (possibly several while typing fast); only outside changes (undo,
        // reload, another day) replace what is shown.
        external = value
        val echo = sent.indexOf(value)
        if (echo >= 0) {
            repeat(echo + 1) { sent.removeFirst() }
        } else {
            sent.clear()
            if (value != field.text) field = TextFieldValue(value, TextRange(value.length))
        }
    }
    val base = if (prominent) MaterialTheme.typography.headlineSmall else LocalTextStyle.current
    OutlinedTextField(
        value = field,
        onValueChange = { next ->
            if (selectAllPending && next.text == field.text) {
                // The tap that focused the field also moves the cursor; keep the whole value selected instead.
                field = next.copy(selection = TextRange(0, next.text.length))
                selectAllPending = false
                return@OutlinedTextField
            }
            selectAllPending = false
            val accepted = kind.accept(next.text) ?: return@OutlinedTextField
            field = next.copy(text = accepted)
            if (accepted != (sent.lastOrNull() ?: external)) {
                if (sent.size >= MAX_PENDING_ECHOES) sent.removeFirst()
                sent.addLast(accepted)
                onValueChange(accepted)
            }
        },
        label = label?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        singleLine = true,
        isError = isError,
        colors = trainingFieldColors(),
        textStyle =
            base.merge(
                TextStyle(
                    fontFeatureSettings = "tnum",
                    fontWeight = if (prominent) FontWeight.SemiBold else null,
                    textAlign = if (label == null) TextAlign.Center else TextAlign.Start,
                ),
            ),
        visualTransformation = if (kind == JournalNumberKind.TIME) MicrowaveTime else VisualTransformation.None,
        keyboardOptions =
            KeyboardOptions(
                keyboardType = if (kind == JournalNumberKind.DECIMAL) KeyboardType.Decimal else KeyboardType.Number,
                imeAction = imeAction,
            ),
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .onFocusChanged { state ->
                    if (state.isFocused && !focused) {
                        field = field.copy(selection = TextRange(0, field.text.length))
                        selectAllPending = true
                    }
                    focused = state.isFocused
                }.then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
                .testTag(tag),
    )
}

/** Field-like button that opens the movement picker. */
@Composable
internal fun JournalMovementField(
    name: String?,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    OpenTrainingOutlinedButton(onClick = onClick, modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)) {
        Text(
            name ?: stringResource(R.string.journal_choose_movement),
            Modifier.weight(1f),
            color = if (isError && name == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (name != null) FontWeight.SemiBold else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }
}

/** "PR" chip for a typed set or row that beats a previous record; nothing when [kinds] is empty. */
@Composable
internal fun PrBadge(
    kinds: Set<JournalPrKind>,
    tag: String,
    modifier: Modifier = Modifier,
) {
    if (kinds.isEmpty()) return
    val colors = homeDesignColors
    val description =
        kinds.sorted().map {
            when (it) {
                JournalPrKind.MAX_LOAD -> stringResource(R.string.journal_pr_load)
                JournalPrKind.EST_ONE_REP_MAX -> stringResource(R.string.journal_pr_one_rep_max)
            }
        }.joinToString(" · ")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        OpenTrainingChip(
            text = stringResource(R.string.journal_pr),
            background = colors.upSoft,
            ink = colors.up,
            icon = BrandR.drawable.ic_stat_pr,
            modifier = Modifier.semantics { contentDescription = description }.testTag(tag),
        )
        Text(description, style = MaterialTheme.typography.labelSmall, color = colors.ink2)
    }
}

/** Localized error text shown on the offending card or at the top of the day. */
@Composable
internal fun JournalErrorText(
    error: JournalError,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Text(
        journalErrorMessage(error),
        modifier.fillMaxWidth().padding(top = 4.dp).testTag(tag),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
internal fun journalErrorMessage(error: JournalError): String =
    stringResource(
        when (error) {
            JournalError.NO_BLOCKS -> R.string.journal_error_no_blocks
            JournalError.TOO_MANY_BLOCKS -> R.string.journal_error_too_many_blocks
            JournalError.FUTURE_DATE -> R.string.journal_error_future_date
            JournalError.MOVEMENT_MISSING -> R.string.journal_error_movement_missing
            JournalError.SET_INCOMPLETE -> R.string.journal_error_set_incomplete
            JournalError.NO_COMPLETED_SET -> R.string.journal_error_no_completed_set
            JournalError.ROUNDS_INVALID -> R.string.journal_error_rounds_invalid
            JournalError.ROWS_MISSING -> R.string.journal_error_rows_missing
            JournalError.ROW_INCOMPLETE -> R.string.journal_error_row_incomplete
            JournalError.RESULT_MISSING -> R.string.journal_error_result_missing
            JournalError.RESULT_INVALID -> R.string.journal_error_result_invalid
            JournalError.DURATION_MISSING -> R.string.journal_error_duration_missing
            JournalError.TIME_OVER_CAP -> R.string.journal_error_time_over_cap
        },
    )
