package dev.trainingplus.feature.workouts

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.domain.MovementKnowledge
import dev.trainingplus.core.model.CatalogMovement

/** A bounded results list above the IME, rather than rows buried in the builder's scroll content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MovementSearchPicker(
    movements: List<CatalogMovement>,
    spanish: Boolean,
    label: String,
    initialCandidates: List<String> = emptyList(),
    select: (CatalogMovement) -> Unit,
) {
    val language = currentAppLanguage()
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current

    fun close() {
        keyboard?.hide()
        expanded = false
        query = ""
    }
    if (!expanded) {
        OutlinedTextField(
            query,
            {
                query = it
                expanded = true
            },
            label = { Text(label) },
            colors = trainingFieldColors(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OpenTrainingTextButton(onClick = { expanded = true }) {
            Text(wording(spanish, "Browse movements", "Ver movimientos"))
        }
    } else {
        val list = rememberLazyListState()
        val needle = LibraryRules.searchable(query.trim())
        val results =
            movements.mapNotNull { movement ->
                val name = LibraryRules.searchable(movement.name(language))
                val searchable =
                    LibraryRules.searchable(
                        dev.trainingplus.core.model.AppLanguage.entries.joinToString(" ") { appLanguage ->
                            val detail = MovementKnowledge.forMovement(movement).localized.forLanguage(appLanguage)
                            (listOf(movement.name(appLanguage)) + detail.aliases).joinToString(" ")
                        } + " " + movement.key,
                    )
                val rank =
                    when {
                        needle.isBlank() && movement.key in initialCandidates -> -1
                        needle.isBlank() -> 3
                        name == needle -> 0
                        name.startsWith(needle) -> 1
                        searchable.contains(needle) -> 2
                        else -> return@mapNotNull null
                    }
                rank to movement
            }.sortedBy { it.first }.map { it.second }
        LaunchedEffect(query) { list.scrollToItem(0) }
        LaunchedEffect(list) {
            list.interactionSource.interactions.collect { interaction ->
                if (interaction is DragInteraction.Start) keyboard?.hide()
            }
        }
        val focus = remember { FocusRequester() }

        ModalBottomSheet(
            onDismissRequest = { close() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            modifier = Modifier.fillMaxHeight().testTag("movement-picker"),
        ) {
            Column(Modifier.fillMaxHeight().imePadding().padding(horizontal = 20.dp)) {
                OpenTrainingTextButton(onClick = { close() }) { Text(wording(spanish, "Close", "Cerrar")) }
                OutlinedTextField(
                    query,
                    { query = it },
                    label = { Text(label) },
                    colors = trainingFieldColors(),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("movement-picker-search"),
                    singleLine = true,
                )
                LaunchedEffect(Unit) {
                    focus.requestFocus()
                    keyboard?.show()
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth().testTag("movement-picker-results"),
                    state = list,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(results, key = { it.key }) { movement ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            OpenTrainingTextButton(
                                onClick = {
                                    select(movement)
                                    close()
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text(movement.name(language)) }
                            MovementDetailButton(movement)
                        }
                    }
                    if (results.isEmpty()) {
                        item { Text(wording(spanish, "No movements found", "No se encontraron movimientos")) }
                    }
                }
            }
        }
    }
}
