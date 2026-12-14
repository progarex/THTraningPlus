package dev.trainingplus.feature.workouts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.designsystem.OpenTrainingCard
import dev.trainingplus.core.designsystem.OpenTrainingChip
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.core.domain.QuickJournal
import dev.trainingplus.core.domain.UserMovements
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.JournalBlockType
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID

/** Quick Journal: log what you did today (or a past day) block by block; saving writes one result to History. */
@Composable
fun QuickJournalScreen(
    library: LibraryState,
    createMovement: (String, UserMovements.Kind) -> CatalogMovement?,
    onClose: () -> Unit,
    initialDate: String? = null,
) {
    val model: QuickJournalViewModel = viewModel()
    val state by model.state.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val namePattern = stringResource(R.string.journal_workout_name)
    // One id per opening of the screen (kept across rotation): a new opening starts at initialDate or today.
    val session = rememberSaveable { UUID.randomUUID().toString() }
    LaunchedEffect(model, library, initialDate, session, namePattern, locale) {
        model.bind(library, initialDate, session) { date -> String.format(locale, namePattern, longDate(date, locale)) }
    }
    BackHandler(onBack = onClose)
    QuickJournalContent(state, library, model::onEvent, createMovement, onClose)
}

@Composable
internal fun QuickJournalContent(
    state: QuickJournalState,
    library: LibraryState,
    onEvent: (QuickJournalEvent) -> Unit,
    createMovement: (String, UserMovements.Kind) -> CatalogMovement?,
    onClose: () -> Unit,
) {
    val day = state.day
    val created = remember { mutableStateMapOf<String, CatalogMovement>() }
    val movements = remember(library.movements, created.toMap()) { library.movements + created }
    val records =
        remember(library.results, state.date) {
            QuickJournal.records(library.results, excludeResultId = QuickJournal.resultId(state.date), onOrBefore = state.date)
        }
    val recents = remember(library.results, movements) { QuickJournalEditor.recentMovements(library.results, movements) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var blockTypes by rememberSaveable { mutableStateOf(false) }
    var datePicker by rememberSaveable { mutableStateOf(false) }
    var pickerBlock by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerRow by rememberSaveable { mutableStateOf<Int?>(null) }
    val deletedMessage = stringResource(R.string.journal_block_deleted)
    val undoLabel = stringResource(R.string.journal_undo)
    val savedMessage = stringResource(R.string.journal_saved_message)
    LaunchedEffect(state.saved) {
        if (state.saved) {
            // Shown in the screen scope: consuming the event changes this effect's key and would cancel it.
            scope.launch { snackbar.showSnackbar(savedMessage, duration = SnackbarDuration.Short) }
            onEvent(QuickJournalEvent.ConsumeSaved)
        }
    }
    // An undo offer belongs to the day it was made on.
    LaunchedEffect(state.date) { snackbar.currentSnackbarData?.dismiss() }
    val focusManager = LocalFocusManager.current
    val context =
        JournalBlockContext(
            pounds = day.pounds,
            movements = movements,
            records = records,
            onEvent = onEvent,
            pickMovement = { blockId, rowIndex ->
                pickerBlock = blockId
                pickerRow = rowIndex
            },
            deleteBlock = { index, block ->
                val date = state.date
                onEvent(QuickJournalEvent.RemoveBlock(block.id))
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result =
                        snackbar.showSnackbar(
                            deletedMessage,
                            undoLabel,
                            withDismissAction = true,
                            duration = SnackbarDuration.Long,
                        )
                    if (result == SnackbarResult.ActionPerformed) onEvent(QuickJournalEvent.RestoreBlock(block, index, date))
                }
            },
        )
    Box(Modifier.fillMaxSize().testTag("journal-screen")) {
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "title") { JournalTitle(onClose) }
            item(key = "date") { DateSelector(state, onEvent) { datePicker = true } }
            state.dayError?.let { error -> item(key = "day-error") { JournalErrorText(error, "journal-day-error") } }
            state.storageError?.let {
                item(key = "storage-error") {
                    Text(
                        stringResource(R.string.journal_storage_error),
                        Modifier.testTag("journal-storage-error"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (state.loading) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            } else {
                if (day.blocks.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.journal_empty),
                            color = homeDesignColors.ink2,
                            modifier = Modifier.testTag("journal-empty"),
                        )
                    }
                }
                itemsIndexed(day.blocks, key = { _, block -> block.id }) { index, block ->
                    JournalBlockCard(index, day.blocks.size, block, state.errors[block.id], context, Modifier.animateItem())
                }
                item(key = "add") {
                    Button(
                        onClick = {
                            // A still-focused set field would scroll the list back to itself under the sheet.
                            focusManager.clearFocus()
                            blockTypes = true
                        },
                        enabled = day.blocks.size < QuickJournal.MAX_BLOCKS,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("journal-add-block"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text(stringResource(R.string.journal_add_block), Modifier.padding(start = 8.dp))
                    }
                }
                item(key = "notes") {
                    OutlinedTextField(
                        day.notes,
                        { onEvent(QuickJournalEvent.UpdateNotes(it)) },
                        label = { Text(stringResource(R.string.journal_day_notes)) },
                        colors = trainingFieldColors(),
                        minLines = 2,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth().testTag("journal-notes"),
                    )
                }
                item(key = "save") { SaveButton(state, onEvent) }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).imePadding().padding(16.dp))
    }
    if (blockTypes) {
        BlockTypeBottomSheet(
            onDismiss = { blockTypes = false },
            onSelect = { type ->
                blockTypes = false
                val id = QuickJournalEditor.nextId(day)
                onEvent(QuickJournalEvent.AddBlock(type))
                // Fewest taps: a new block asks for its (first) movement straight away.
                if (type != JournalBlockType.WARM_UP && day.blocks.size < QuickJournal.MAX_BLOCKS) {
                    pickerBlock = id
                    pickerRow = if (type == JournalBlockType.SETS) null else 0
                }
            },
        )
    }
    if (datePicker) {
        JournalDatePicker(state.date, dismiss = { datePicker = false }) {
            datePicker = false
            onEvent(QuickJournalEvent.SelectDate(it))
        }
    }
    pickerBlock?.let { blockId ->
        fun close() {
            pickerBlock = null
            pickerRow = null
        }
        MovementPickerSheet(
            movements = movements.values,
            recents = recents,
            onDismiss = ::close,
            onSelect = { movement ->
                if (movement.key !in library.movements) created[movement.key] = movement
                onEvent(QuickJournalEvent.SelectMovement(blockId, pickerRow, movement.key, movement))
                close()
            },
            createMovement = createMovement,
        )
    }
    state.pendingPrompt?.let { pending -> PendingSetsDialog(pending, onEvent) }
}

@Composable
private fun JournalTitle(onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(dev.trainingplus.core.designsystem.R.drawable.ic_quick_journal),
            contentDescription = null,
            Modifier.size(24.dp),
            tint = homeDesignColors.emberInk,
        )
        Text(
            stringResource(R.string.journal_title),
            Modifier.weight(1f).padding(start = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        IconButton(onClick = onClose, modifier = Modifier.testTag("journal-close")) {
            Icon(Icons.Default.Close, stringResource(R.string.journal_close))
        }
    }
}

@Composable
private fun DateSelector(
    state: QuickJournalState,
    onEvent: (QuickJournalEvent) -> Unit,
    openPicker: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val today = LocalDate.now()
    val date = runCatching { LocalDate.parse(state.date) }.getOrNull() ?: today
    val colors = homeDesignColors
    val short = date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE d MMM" else "d MMM yyyy", locale))
    val label =
        when (date) {
            today -> stringResource(R.string.journal_date_relative, stringResource(R.string.journal_today), shortDay(date, locale))
            today.minusDays(1) ->
                stringResource(R.string.journal_date_relative, stringResource(R.string.journal_yesterday), shortDay(date, locale))
            else -> short
        }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onEvent(QuickJournalEvent.PreviousDay) }, modifier = Modifier.testTag("journal-date-prev")) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.journal_previous_day))
            }
            TextButton(onClick = openPicker, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("journal-date")) {
                Icon(Icons.Default.DateRange, stringResource(R.string.journal_choose_date), Modifier.size(18.dp), tint = colors.ink2)
                Text(
                    label,
                    Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink,
                )
            }
            IconButton(
                onClick = { onEvent(QuickJournalEvent.NextDay) },
                enabled = date.isBefore(today),
                modifier = Modifier.testTag("journal-date-next"),
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.journal_next_day))
            }
        }
        if (!state.loading) {
            when (state.saveLabel) {
                JournalSaveLabel.SAVED ->
                    OpenTrainingChip(
                        stringResource(R.string.journal_saved_chip),
                        colors.upSoft,
                        colors.up,
                        modifier = Modifier.align(Alignment.CenterHorizontally).testTag("journal-status"),
                    )
                else ->
                    if (state.day.unsavedChanges) {
                        OpenTrainingChip(
                            stringResource(R.string.journal_unsaved),
                            colors.muted,
                            colors.ink2,
                            modifier = Modifier.align(Alignment.CenterHorizontally).testTag("journal-status"),
                        )
                    }
            }
        }
    }
}

@Composable
private fun SaveButton(
    state: QuickJournalState,
    onEvent: (QuickJournalEvent) -> Unit,
) {
    val label = state.saveLabel
    Button(
        onClick = { onEvent(QuickJournalEvent.Save()) },
        enabled = !state.saving && !state.loading && label != JournalSaveLabel.SAVED,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("journal-save"),
    ) {
        if (state.saving) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.journal_saving), Modifier.padding(start = 8.dp))
        } else {
            Text(
                stringResource(
                    when (label) {
                        JournalSaveLabel.SAVE -> R.string.journal_save_day
                        JournalSaveLabel.UPDATE -> R.string.journal_update_day
                        JournalSaveLabel.SAVED -> R.string.journal_saved
                    },
                ),
            )
        }
    }
}

@Composable
private fun PendingSetsDialog(
    pending: Int,
    onEvent: (QuickJournalEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onEvent(QuickJournalEvent.DismissPrompt) },
        title = { Text(stringResource(R.string.journal_pending_title)) },
        text = { Text(stringResource(R.string.journal_pending_message, pending)) },
        confirmButton = {
            Button(
                onClick = { onEvent(QuickJournalEvent.Save(markPendingDone = true)) },
                modifier = Modifier.testTag("journal-pending-mark"),
            ) {
                Text(stringResource(R.string.journal_pending_mark))
            }
        },
        dismissButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(
                    onClick = { onEvent(QuickJournalEvent.Save(markPendingDone = false)) },
                    modifier = Modifier.testTag("journal-pending-checked"),
                ) { Text(stringResource(R.string.journal_pending_checked)) }
                TextButton(
                    onClick = { onEvent(QuickJournalEvent.DismissPrompt) },
                    modifier = Modifier.testTag("journal-pending-cancel"),
                ) { Text(stringResource(R.string.journal_cancel)) }
            }
        },
        modifier = Modifier.testTag("journal-pending-dialog"),
    )
}

/** The four block types with icon and one-line description. */
@Composable
internal fun BlockTypeBottomSheet(
    onDismiss: () -> Unit,
    onSelect: (JournalBlockType) -> Unit,
) {
    LocalizedBottomSheet(
        title = stringResource(R.string.journal_block_types_title),
        onDismissRequest = onDismiss,
        tag = "journal-block-type-sheet",
    ) {
        listOf(JournalBlockType.SETS, JournalBlockType.SUPERSET, JournalBlockType.WORKOUT, JournalBlockType.WARM_UP).forEach { type ->
            OpenTrainingCard(
                onClick = { onSelect(type) },
                modifier = Modifier.fillMaxWidth().testTag("journal-block-type-${type.name}"),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(journalBlockIcon(type)), null, Modifier.size(28.dp), tint = homeDesignColors.emberInk)
                    Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(journalBlockTitle(type), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(
                                when (type) {
                                    JournalBlockType.WARM_UP -> R.string.journal_block_warm_up_description
                                    JournalBlockType.SETS -> R.string.journal_block_sets_description
                                    JournalBlockType.SUPERSET -> R.string.journal_block_superset_description
                                    JournalBlockType.WORKOUT -> R.string.journal_block_workout_description
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = homeDesignColors.ink2,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JournalDatePicker(
    current: String,
    dismiss: () -> Unit,
    pick: (String) -> Unit,
) {
    val today = LocalDate.now()
    val latest = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state =
        rememberDatePickerState(
            initialSelectedDateMillis =
                (runCatching { LocalDate.parse(current) }.getOrNull() ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = (today.year - 20)..today.year,
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= latest

                    override fun isSelectableYear(year: Int) = year <= today.year
                },
        )
    DatePickerDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            Button(
                onClick = {
                    state.selectedDateMillis?.let {
                        pick(
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString(),
                        )
                    }
                },
                enabled = state.selectedDateMillis?.let { it <= latest } == true,
                modifier = Modifier.testTag("journal-date-confirm"),
            ) { Text(stringResource(R.string.journal_ok)) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.journal_cancel)) } },
    ) {
        DatePicker(state, modifier = Modifier.fillMaxWidth().testTag("journal-date-picker"))
    }
}

private fun shortDay(
    date: LocalDate,
    locale: Locale,
): String = date.format(DateTimeFormatter.ofPattern("d MMM", locale))

/** Localized medium date for the saved result's name, e.g. "14 Dec 2026". */
internal fun longDate(
    date: String,
    locale: Locale,
): String =
    runCatching { LocalDate.parse(date).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) }
        .getOrDefault(date)
