package io.github.ziggornif.spooltag.ui.nfc

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.nfc.BlocksLocked
import io.github.ziggornif.spooltag.nfc.NoAuxRegion
import io.github.ziggornif.spooltag.nfc.Protection
import io.github.ziggornif.spooltag.nfc.TagConnectionLost
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.nfc.TagNotReusable
import io.github.ziggornif.spooltag.nfc.UnsupportedTag
import io.github.ziggornif.spooltag.nfc.WriteRejected
import io.github.ziggornif.spooltag.nfc.WriteProgress
import io.github.ziggornif.spooltag.nfc.WriteProgress.Phase
import io.github.ziggornif.spooltag.nfc.WrongPassword
import io.github.ziggornif.spooltag.nfc.toTransportOrNull
import io.github.ziggornif.spooltag.opt.container.EncodedTooLarge
import io.github.ziggornif.spooltag.opt.container.NoOptRecord
import io.github.ziggornif.spooltag.opt.container.UnsupportedTagFormat
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.components.SpoolSwatch
import io.github.ziggornif.spooltag.ui.components.Step
import io.github.ziggornif.spooltag.ui.components.StepList
import io.github.ziggornif.spooltag.ui.components.StepState
import io.github.ziggornif.spooltag.ui.tag.PasswordDialog
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val IRREVERSIBLE_MESSAGE =
    "Ce tag est verrouillé définitivement par le fabricant : il ne peut pas être réutilisé. Utilise un tag vierge."
internal const val UNKNOWN_PROTECTION_MESSAGE =
    "La protection de ce tag est inconnue. Utilise un tag vierge."

@Composable
internal fun ScanScreen(
    model: TagOperationViewModel,
    controller: NfcReaderController,
    visible: Boolean,
    isCurrent: () -> Boolean,
    onRead: (TagContent) -> Unit,
    onReuse: (TagContent) -> Unit,
    onDone: () -> Unit,
    onReadAgain: () -> Unit,
    onBusy: (Boolean) -> Unit,
    material: Section?,
    onCancel: () -> Unit,
) {
    val state by model.state.collectAsState()
    val progress by model.progress.collectAsState()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var passwordDialog by remember { mutableStateOf(false) }
    var abandonDialog by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    BackHandler(enabled = scanning) { }
    controller.ReceiveTags(visible) { tag ->
        if (isCurrent() && !scanning && model.canScan && !abandonDialog) {
            scanning = true
            onBusy(true)
            scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        model.scan(tag.id.reversedArray()) { execute ->
                            val transport = tag.toTransportOrNull() ?: throw UnsupportedTag(tag.techList.toList())
                            try {
                                execute(transport)
                            } finally {
                                runCatching { transport.close() }
                            }
                        }
                    }
                    if (result is ScanState.Success) {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    }
                } finally {
                    scanning = false
                    onBusy(false)
                }
            }
        }
    }
    LaunchedEffect(state, visible) {
        if (visible && isCurrent()) {
            if (state == ScanState.Password) passwordDialog = true
            (state as? ScanState.Success)?.content?.let(onRead)
        }
    }
    if (passwordDialog) {
        PasswordDialog(onDismiss = { passwordDialog = false }) { text ->
            model.submitPassword(text).also { if (it) passwordDialog = false }
        }
    }
    if (abandonDialog) {
        AlertDialog(
            onDismissRequest = { abandonDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            title = { Text("Abandonner l’écriture ?") },
            text = { Text("Le contenu du tag peut être partiellement écrit. Relis le tag avant de l’utiliser.") },
            confirmButton = {
                PillButton("Abandonner", onClick = { model.abandon(); abandonDialog = false })
            },
            dismissButton = {
                TextButton(onClick = { abandonDialog = false }) {
                    Text("Continuer", color = SpoolTagTheme.colors.accentText)
                }
            },
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NfcAvailabilityBanner(controller.availability)
        ScanMaterialPill(material)
        val completed = state is ScanState.Success
        ScanRing(progress, completed)
        when (val result = state) {
            ScanState.Waiting -> ScanTitle("Approche le téléphone de la bobine")
            ScanState.Working -> ScanTitle("Ne bouge pas le téléphone")
            ScanState.DifferentTag -> ScanTitle("Ce n’est pas le même tag. Approche la bobine d’origine.", error = true)
            ScanState.Password -> PillButton("Saisir le mot de passe", onClick = { passwordDialog = true })
            ScanState.Abandoned -> {
                ScanTitle("Le contenu du tag peut être partiellement écrit. Relis le tag avant de l’utiliser.")
                PillButton("Relire le tag", onClick = onReadAgain)
            }
            is ScanState.Incomplete -> ScanTitle("Écriture incomplète, repose le téléphone sur le tag", error = true)
            is ScanState.Success -> ScanTitle(if (result.content == null) "Écriture vérifiée" else "Tag lu")
            is ScanState.OfferReuse -> {
                val name = (result.content.record?.readMain()?.section?.values?.get("material_name")
                    as? FieldValue.Str)?.value ?: "un matériau OpenPrintTag"
                ScanTitle("Ce tag contient déjà $name.")
                when (result.content.protection) {
                    Protection.IRREVERSIBLE -> Text(IRREVERSIBLE_MESSAGE)
                    Protection.UNKNOWN -> Text(UNKNOWN_PROTECTION_MESSAGE)
                    else -> PillButton("Le réutiliser ?", onClick = { onReuse(result.content) })
                }
            }
            is ScanState.Failure -> {
                ScanTitle(errorMessage(result.error, model.hasIncompleteWrite()), error = true)
                if (result.error is WrongPassword) {
                    PillButton("Saisir le mot de passe", onClick = { passwordDialog = true })
                } else {
                    Text("Approche de nouveau le téléphone de la bobine", textAlign = TextAlign.Center)
                }
            }
        }
        if (model.operation != TagOperation.READ && state != ScanState.Abandoned) {
            ScanWriteSteps(progress, completed)
        }
        if (model.hasIncompleteWrite() && state != ScanState.Working) {
            ScanOutlinedButton("Abandonner", enabled = !scanning, onClick = { abandonDialog = true })
        }
        if (completed) {
            PillButton("Terminer", modifier = Modifier.fillMaxWidth(), onClick = onDone)
        } else {
            ScanOutlinedButton("Annuler", enabled = !scanning, onClick = onCancel)
        }
    }
}

@Composable
private fun ScanTitle(text: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.headlineLarge,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ScanOutlinedButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled = enabled,
        shape = CircleShape,
    ) {
        Text(label, color = if (enabled) SpoolTagTheme.colors.accentText else SpoolTagTheme.colors.disabledContent)
    }
}

@Composable
private fun ScanMaterialPill(material: Section?) {
    val values = material?.values ?: return
    val name = (values["material_name"] as? FieldValue.Str)?.value?.takeIf { it.isNotBlank() } ?: return
    val rgba = (values["primary_color"] as? FieldValue.Rgba)?.value
    val alpha = rgba?.getOrNull(3)?.toUByte()?.toInt() ?: 255
    val color = rgba?.takeIf { it.size == 3 || it.size == 4 }?.let {
        Color(it[0].toUByte().toInt(), it[1].toUByte().toInt(), it[2].toUByte().toInt(), alpha)
    }
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpoolSwatch(color, 18.dp, transparent = alpha < 255)
            Text(name, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ScanRing(progress: WriteProgress?, completed: Boolean) {
    val track = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    val fill = MaterialTheme.colorScheme.surfaceVariant
    val fraction = when {
        completed -> 1f
        progress != null && progress.total > 0 -> progress.written.toFloat() / progress.total
        else -> 0f
    }
    Canvas(Modifier.size(144.dp)) {
        val radius = size.minDimension / 2 - 4.dp.toPx()
        val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(track, radius, style = stroke)
        drawCircle(fill, radius * 0.76f)
        if (fraction > 0f) {
            drawArc(accent, -90f, 360f * fraction, false, center - Offset(radius, radius),
                Size(radius * 2, radius * 2), style = stroke)
        }
        for (index in 1..3) {
            val wave = radius * 0.16f * index
            drawArc(accent, 215f, 110f, false, center - Offset(wave, wave),
                Size(wave * 2, wave * 2), style = stroke)
        }
    }
}

@Composable
internal fun ScanWriteSteps(progress: WriteProgress?, completed: Boolean) {
    val verification = progress?.phase == Phase.Verifying
    val writing = if (progress == null) "Écriture" else "Écriture · ${progress.written} blocs sur ${progress.total}"
    Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp)) {
            StepList(listOf(
                Step(
                    if (progress != null) "Tag détecté · NFC-V" else "Tag détecté",
                    if (progress != null) StepState.Done else StepState.Pending,
                ),
                Step(writing, when {
                    completed || verification -> StepState.Done
                    progress != null -> StepState.Active
                    else -> StepState.Pending
                }),
                Step("Vérification", when {
                    completed -> StepState.Done
                    verification -> StepState.Active
                    else -> StepState.Pending
                }),
            ))
        }
    }
}

private fun errorMessage(error: Exception, pending: Boolean): String {
    val message = when (error) {
        is UnsupportedTag -> "Tag non supporté (NFC-V / ISO 15693 attendu, détecté : ${error.techs.joinToString()})"
        is UnsupportedTagFormat -> "Format non supporté (${error.message})"
        is TagNotReusable -> IRREVERSIBLE_MESSAGE
        is WrongPassword -> "Mot de passe refusé"
        is NoAuxRegion -> "Ce tag n’a pas de zone auxiliaire : impossible d’y enregistrer le poids consommé"
        is NonEmptyTag -> "Ce tag contient déjà des données dans un autre format. Utilise un tag vierge."
        is NoOptRecord -> "Ce tag ne contient aucun enregistrement OpenPrintTag"
        is EncodedTooLarge -> "Données trop volumineuses (${error.encoded} octets sur ${error.available})"
        is BlocksLocked -> "Blocs verrouillés (${error.blocks.sorted().joinToString()})"
        is WriteRejected -> "Écriture refusée par le tag"
        is TagConnectionLost -> "Connexion au tag interrompue"
        else -> "Opération impossible (${error.message ?: error.javaClass.simpleName})"
    }
    return when {
        pending -> "$message. Une écriture précédente reste incomplète."
        error is WrongPassword || error is EncodedTooLarge || error is BlocksLocked || error is WriteRejected ->
            "$message, rien n’a été écrit"
        else -> message
    }
}
