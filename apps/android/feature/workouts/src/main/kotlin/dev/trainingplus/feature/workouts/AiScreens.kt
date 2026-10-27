package dev.trainingplus.feature.workouts

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.domain.AiInstructions
import dev.trainingplus.core.featureflags.FeatureFlags
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

/** Create with AI: copy a ready-made prompt into any AI chat app, then bring the reply back through share or paste. */
@Composable
internal fun CreateWithAiScreen(
    spanish: Boolean,
    library: LibraryState,
    exchange: ExchangeViewModel,
    state: ExchangeState,
    openInbox: () -> Unit,
    back: () -> Unit,
) {
    fun t(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var includeLibrary by rememberSaveable { mutableStateOf(true) }
    var status by remember { mutableStateOf<String?>(null) }
    var pasting by rememberSaveable { mutableStateOf(false) }
    var request by rememberSaveable { mutableStateOf("") }

    fun withInstructions(use: (String) -> Unit) {
        scope.launch {
            try {
                use(exchange.aiInstructions(library.workouts, library.movements.keys, includeLibrary, request, spanish))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                status =
                    t("Could not prepare the instructions: ", "No se pudieron preparar las instrucciones: ") +
                    (error.message ?: error.javaClass.simpleName)
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("ai-screen"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("Create with AI", "Crear con IA"),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                TextButton(onClick = back, modifier = Modifier.testTag("ai-back")) { Text(t("Back", "Volver")) }
            }
        }
        item {
            Card(Modifier.fillMaxWidth().testTag("ai-disclaimer")) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        t(
                            "OpenTraining+ does not use or include any particular AI and sends nothing anywhere. " +
                                "It builds a ready-made prompt you can paste into the AI chat app you prefer. " +
                                "The AI explains the plan and returns a workout or program that you can import here.",
                            "OpenTraining+ no usa ni incluye ninguna IA concreta y no envía nada. " +
                                "Crea un prompt listo para pegar en la app de chat con IA que prefieras. " +
                                "La IA te explica el plan y devuelve un entrenamiento o programa que puedes importar aquí.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = request,
                onValueChange = { request = it.take(AiInstructions.MAX_REQUEST_CHARS) },
                modifier = Modifier.fillMaxWidth().testTag("ai-request"),
                label = { Text(t("What do you want to create?", "¿Qué quieres crear?")) },
                placeholder = {
                    Text(
                        t(
                            "e.g. 8-week plan to run my first 10K, 3 runs and 1 strength day per week",
                            "p. ej. plan de 8 semanas para correr mis primeros 10K, 3 carreras y 1 día de fuerza por semana",
                        ),
                    )
                },
                supportingText = {
                    Text(
                        t(
                            "Added to the prompt, so you can paste it as is without editing.",
                            "Se añade al prompt, así puedes pegarlo tal cual sin editarlo.",
                        ),
                    )
                },
                minLines = 3,
                maxLines = 6,
            )
        }
        item {
            Card(Modifier.fillMaxWidth().testTag("ai-steps")) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        t("Describe what you want above.", "Describe arriba lo que quieres."),
                        t(
                            "Copy or send the prompt and paste it into your AI chat as is.",
                            "Copia o envía el prompt y pégalo tal cual en tu chat de IA.",
                        ),
                        t(
                            "The AI explains the plan, then adds the workout or program data.",
                            "La IA explica el plan y después añade los datos del entrenamiento o programa.",
                        ),
                        t(
                            "Tap Share on the AI's reply and choose OpenTraining+, or copy the reply and paste it here.",
                            "Toca Compartir en la respuesta de la IA y elige OpenTraining+, o cópiala y pégala aquí.",
                        ),
                        t("Review the preview and confirm.", "Revisa la vista previa y confirma."),
                    ).forEachIndexed { index, step ->
                        Text("${index + 1}. $step")
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("Include my workout list", "Incluir mi lista de entrenamientos"), style = MaterialTheme.typography.titleSmall)
                    Text(
                        t(
                            "Lets the AI reuse workouts you already have instead of duplicating them.",
                            "Permite que la IA reutilice tus entrenamientos en lugar de duplicarlos.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(includeLibrary, { includeLibrary = it }, Modifier.testTag("ai-include-library"))
            }
        }
        item {
            Button(
                onClick = {
                    withInstructions {
                        clipboard.setText(AnnotatedString(it))
                        status = t("Prompt copied. Paste it into your AI chat.", "Prompt copiado. Pégalo en tu chat de IA.")
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("ai-copy"),
            ) { Text(t("Copy AI prompt", "Copiar prompt para IA")) }
        }
        item {
            OpenTrainingOutlinedButton(
                onClick = {
                    withInstructions { text ->
                        context.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                },
                                t("Send prompt to", "Enviar prompt a"),
                            ),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("ai-share"),
            ) { Text(t("Send prompt to an app", "Enviar prompt a una app")) }
        }
        item {
            OpenTrainingOutlinedButton(
                onClick = { pasting = true },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().testTag("ai-paste"),
            ) { Text(t("Paste the AI's reply", "Pegar la respuesta de la IA")) }
        }
        if (FeatureFlags.APP_FUNCTIONS_ENABLED) {
            item {
                OpenTrainingOutlinedButton(onClick = openInbox, modifier = Modifier.fillMaxWidth().testTag("ai-inbox")) {
                    Text(t("Inbox", "Bandeja") + if (state.inbox.isNotEmpty()) " (${state.inbox.size})" else "")
                }
            }
        }
        status?.let { item { Text(it, Modifier.testTag("ai-status")) } }
        state.error?.let { item { Text(t("Import failed: ", "No se pudo importar: ") + it, color = MaterialTheme.colorScheme.error) } }
        item {
            Text(
                t(
                    "AI answers can be wrong. Check loads, volume and safety before training.",
                    "Las respuestas de la IA pueden fallar. Revisa cargas, volumen y seguridad antes de entrenar.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (pasting) {
        PasteDialog(spanish, clipboard.getText()?.text.orEmpty(), { pasting = false }) { text ->
            pasting = false
            exchange.openText(text, t("AI reply", "Respuesta de IA"))
        }
    }
}

/** Proposals saved by on-device agents; each opens in the normal import preview. Only built with APP_FUNCTIONS_ENABLED. */
@Composable
internal fun InboxScreen(
    spanish: Boolean,
    state: ExchangeState,
    exchange: ExchangeViewModel,
    back: () -> Unit,
) {
    fun t(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    LazyColumn(
        Modifier.fillMaxSize().testTag("inbox-screen"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Inbox", "Bandeja"), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                TextButton(onClick = back, modifier = Modifier.testTag("inbox-back")) { Text(t("Back", "Volver")) }
            }
        }
        item {
            Text(
                t(
                    "Workouts and programs proposed by assistants on this phone. Nothing is saved until you review it.",
                    "Entrenamientos y programas propuestos por asistentes de este teléfono. No se guarda nada hasta que lo revises.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.inbox.isEmpty()) item { Text(t("No proposals.", "No hay propuestas."), Modifier.testTag("inbox-empty")) }
        items(state.inbox, key = { it.id }) { proposal ->
            Card(Modifier.fillMaxWidth().testTag("inbox-${proposal.id}")) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(proposal.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOf(
                            if (proposal.kind == "PROGRAM") t("Program", "Programa") else t("Workout", "Entrenamiento"),
                            proposal.source,
                            format.format(Date(proposal.createdAt)),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { exchange.openProposal(proposal.id) }, enabled = !state.busy) { Text(t("Review", "Revisar")) }
                        OpenTrainingOutlinedButton(onClick = { exchange.dismissProposal(proposal.id) }) { Text(t("Dismiss", "Descartar")) }
                    }
                }
            }
        }
    }
}
