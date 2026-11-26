package io.github.ziggornif.spooltag.ui.nfc

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.nfc.BlocksLocked
import io.github.ziggornif.spooltag.nfc.NoAuxRegion
import io.github.ziggornif.spooltag.nfc.Protection
import io.github.ziggornif.spooltag.nfc.TagConnectionLost
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.nfc.TagNotReusable
import io.github.ziggornif.spooltag.nfc.UnsupportedTag
import io.github.ziggornif.spooltag.nfc.WriteRejected
import io.github.ziggornif.spooltag.nfc.WrongPassword
import io.github.ziggornif.spooltag.nfc.toTransportOrNull
import io.github.ziggornif.spooltag.opt.container.EncodedTooLarge
import io.github.ziggornif.spooltag.opt.container.NoOptRecord
import io.github.ziggornif.spooltag.opt.container.UnsupportedTagFormat
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.tag.PasswordDialog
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
) {
    val state by model.state.collectAsState()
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
            title = { Text("Abandonner l’écriture ?") },
            text = { Text("Le contenu du tag peut être partiellement écrit. Relis le tag avant de l’utiliser.") },
            confirmButton = {
                TextButton(onClick = { model.abandon(); abandonDialog = false }) { Text("Abandonner") }
            },
            dismissButton = { TextButton(onClick = { abandonDialog = false }) { Text("Continuer") } },
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NfcAvailabilityBanner(controller.availability)
        when (val result = state) {
            ScanState.Waiting -> Text("Approche le téléphone de la bobine")
            ScanState.Working -> {
                CircularProgressIndicator()
                Text("Garde le téléphone sur la bobine…")
            }
            ScanState.DifferentTag -> Text("Ce n’est pas le même tag. Approche la bobine d’origine.")
            ScanState.Password -> Button(onClick = { passwordDialog = true }) { Text("Saisir le mot de passe") }
            ScanState.Abandoned -> {
                Text("Le contenu du tag peut être partiellement écrit. Relis le tag avant de l’utiliser.")
                Button(onClick = onReadAgain) { Text("Relire le tag") }
            }
            is ScanState.Incomplete -> Text("Écriture incomplète, repose le téléphone sur le tag")
            is ScanState.Success -> {
                Text(if (result.content == null) "Écriture vérifiée" else "Tag lu")
                Button(onClick = onDone) { Text("Terminer") }
            }
            is ScanState.OfferReuse -> {
                val name = (result.content.record?.readMain()?.section?.values?.get("material_name")
                    as? FieldValue.Str)?.value ?: "un matériau OpenPrintTag"
                Text("Ce tag contient déjà $name.")
                when (result.content.protection) {
                    Protection.IRREVERSIBLE -> Text(IRREVERSIBLE_MESSAGE)
                    Protection.UNKNOWN -> Text(UNKNOWN_PROTECTION_MESSAGE)
                    else -> Button(onClick = { onReuse(result.content) }) { Text("Le réutiliser ?") }
                }
            }
            is ScanState.Failure -> {
                Text(errorMessage(result.error, model.hasIncompleteWrite()))
                if (result.error is WrongPassword) {
                    Button(onClick = { passwordDialog = true }) { Text("Saisir le mot de passe") }
                } else {
                    Text("Approche de nouveau le téléphone de la bobine")
                }
            }
        }
        if (model.hasIncompleteWrite() && state != ScanState.Working) {
            OutlinedButton(enabled = !scanning, onClick = { abandonDialog = true }) { Text("Abandonner") }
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
