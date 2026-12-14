package dev.trainingplus.feature.workouts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.domain.MovementKnowledge
import dev.trainingplus.core.domain.UserMovements
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.CatalogMovement

/** Instant movement search for the journal, as in [MovementSearchPicker]: names in all four languages plus aliases. */
internal object JournalMovementSearch {
    /** Lower-case, accent-free text with every localized name, the aliases and the key. */
    fun searchable(movement: CatalogMovement): String =
        LibraryRules.searchable(
            AppLanguage.entries.joinToString(" ") { language ->
                val detail = MovementKnowledge.forMovement(movement).localized.forLanguage(language)
                (listOf(movement.name(language)) + detail.aliases).joinToString(" ")
            } + " " + movement.key,
        )

    /**
     * Exact name first, then name prefix, then any word match; an empty query lists [recents] first and then everything
     * by name. [index] caches [searchable] per key.
     */
    fun rank(
        movements: Collection<CatalogMovement>,
        query: String,
        language: AppLanguage,
        recents: List<String> = emptyList(),
        index: Map<String, String> = emptyMap(),
    ): List<CatalogMovement> {
        val needle = LibraryRules.searchable(query.trim()).trim()
        if (needle.isEmpty()) {
            val byKey = movements.associateBy { it.key }
            val recent = recents.mapNotNull(byKey::get)
            val rest = movements.filter { it.key !in recents }.sortedBy { LibraryRules.searchable(it.name(language)) }
            return recent + rest
        }
        return movements.mapNotNull { movement ->
            val name = LibraryRules.searchable(movement.name(language))
            val searchable = index[movement.key] ?: searchable(movement)
            val rank =
                when {
                    name == needle -> 0
                    name.startsWith(needle) -> 1
                    name.split(' ').any { it.startsWith(needle) } -> 2
                    searchable.contains(needle) -> 3
                    else -> return@mapNotNull null
                }
            Triple(rank, name, movement)
        }.sortedWith(compareBy<Triple<Int, String, CatalogMovement>> { it.first }.thenBy { it.second }).map { it.third }
    }
}

/**
 * Bottom sheet to choose a movement: autofocused search, recents first, and a "Create “query”" row that defines a new
 * movement on the fly (or picks the existing one with the same name).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun MovementPickerSheet(
    movements: Collection<CatalogMovement>,
    recents: List<String>,
    onDismiss: () -> Unit,
    onSelect: (CatalogMovement) -> Unit,
    createMovement: (String, UserMovements.Kind) -> CatalogMovement?,
) {
    val language = currentAppLanguage()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val keyboard = LocalSoftwareKeyboardController.current
    var query by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var kind by rememberSaveable { mutableStateOf(UserMovements.Kind.WEIGHT) }
    var createFailed by rememberSaveable { mutableStateOf(false) }
    val index = remember(movements) { movements.associate { it.key to JournalMovementSearch.searchable(it) } }
    val results = remember(movements, query, language, recents) { JournalMovementSearch.rank(movements, query, language, recents, index) }
    val recentCount = if (query.isBlank()) recents.count { key -> movements.any { it.key == key } } else 0
    val list = rememberLazyListState()
    val focus = remember { FocusRequester() }
    val trimmed = query.trim()

    fun choose(movement: CatalogMovement) {
        keyboard?.hide()
        onSelect(movement)
    }

    fun create() {
        val existing = UserMovements.findExisting(trimmed, movements)
        val movement = existing ?: createMovement(trimmed, kind)
        if (movement == null) createFailed = true else choose(movement)
    }
    LaunchedEffect(query) { list.scrollToItem(0) }
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) keyboard?.hide() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.fillMaxHeight().testTag("movement-picker-sheet"),
    ) {
        // The sheet has its own window: keep the in-app language override.
        CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides configuration) {
            Column(Modifier.fillMaxHeight().imePadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.journal_picker_title),
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("movement-picker-close")) {
                        Icon(Icons.Default.Close, stringResource(R.string.journal_close))
                    }
                }
                OutlinedTextField(
                    query,
                    {
                        query = it.take(UserMovements.NAME_LIMIT)
                        createFailed = false
                    },
                    label = { Text(stringResource(R.string.journal_picker_search)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    colors = trainingFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { results.firstOrNull()?.let(::choose) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("movement-picker-query"),
                )
                LaunchedEffect(Unit) {
                    focus.requestFocus()
                    keyboard?.show()
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("movement-picker-results"), state = list) {
                    if (trimmed.isNotEmpty()) {
                        item(key = "picker:create") {
                            CreateMovementRow(
                                query = trimmed,
                                expanded = creating,
                                kind = kind,
                                failed = createFailed,
                                toggle = { creating = !creating },
                                selectKind = { kind = it },
                                confirm = ::create,
                            )
                        }
                    }
                    if (recentCount > 0) item(key = "picker:recent") { SectionTitle(stringResource(R.string.journal_picker_recent)) }
                    results.forEachIndexed { position, movement ->
                        if (query.isBlank() && position == recentCount && recentCount > 0) {
                            item(key = "picker:all") { SectionTitle(stringResource(R.string.journal_picker_all)) }
                        }
                        item(key = movement.key) {
                            Text(
                                movement.name(language),
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { choose(movement) }
                                    .padding(vertical = 12.dp)
                                    .testTag("movement-picker-option-${movement.key}"),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                    if (results.isEmpty()) {
                        item(key = "picker:empty") {
                            Text(
                                stringResource(R.string.journal_picker_empty),
                                Modifier.padding(vertical = 12.dp),
                                color = homeDesignColors.ink2,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = homeDesignColors.ink2,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateMovementRow(
    query: String,
    expanded: Boolean,
    kind: UserMovements.Kind,
    failed: Boolean,
    toggle: () -> Unit,
    selectKind: (UserMovements.Kind) -> Unit,
    confirm: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = toggle).testTag("movement-picker-create"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = homeDesignColors.emberInk)
            Text(
                stringResource(R.string.journal_picker_create, query),
                color = homeDesignColors.emberInk,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (expanded) {
            Text(stringResource(R.string.journal_picker_kind), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UserMovements.Kind.entries.forEach { option ->
                    FilterChip(
                        selected = option == kind,
                        onClick = { selectKind(option) },
                        label = { Text(kindLabel(option)) },
                        modifier =
                            Modifier.heightIn(min = 48.dp)
                                .semantics { selected = option == kind }
                                .testTag("movement-picker-create-kind-${option.name}"),
                    )
                }
            }
            if (failed) Text(stringResource(R.string.journal_picker_create_failed), color = MaterialTheme.colorScheme.error)
            Button(onClick = confirm, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("movement-picker-create-confirm")) {
                Text(stringResource(R.string.journal_picker_create_confirm))
            }
        }
        HorizontalDivider(color = homeDesignColors.line)
    }
}

@Composable
private fun kindLabel(kind: UserMovements.Kind): String =
    stringResource(
        when (kind) {
            UserMovements.Kind.WEIGHT -> R.string.journal_kind_weight
            UserMovements.Kind.BODYWEIGHT -> R.string.journal_kind_bodyweight
            UserMovements.Kind.CALORIES -> R.string.journal_kind_calories
            UserMovements.Kind.DISTANCE -> R.string.journal_kind_distance
            UserMovements.Kind.TIME -> R.string.journal_kind_time
        },
    )
