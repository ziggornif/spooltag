package io.github.ziggornif.spooltag.ui.nfc

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.nfc.Protection
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.nfc.UnsupportedTag
import io.github.ziggornif.spooltag.nfc.WriteProgress
import io.github.ziggornif.spooltag.nfc.WriteProgress.Phase
import io.github.ziggornif.spooltag.nfc.WrongPassword
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.components.ScanIllustration
import io.github.ziggornif.spooltag.ui.components.SpoolSwatch
import io.github.ziggornif.spooltag.ui.components.Step
import io.github.ziggornif.spooltag.ui.components.StepList
import io.github.ziggornif.spooltag.ui.components.StepState
import io.github.ziggornif.spooltag.ui.components.toSwatchColor
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.tag.PasswordDialog
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    materialLabel: String? = null,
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
                        model.scan(tag.uidMsbFirst) { execute ->
                            val transport = tag.open() ?: throw UnsupportedTag(tag.techs)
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
            title = { Text(stringResource(R.string.scan_abandon_question)) },
            text = { Text(stringResource(R.string.scan_partial_write)) },
            confirmButton = {
                PillButton(stringResource(R.string.scan_abandon), onClick = { model.abandon(); abandonDialog = false })
            },
            dismissButton = {
                TextButton(onClick = { abandonDialog = false }) {
                    Text(stringResource(R.string.common_continue), color = SpoolTagTheme.colors.accentText)
                }
            },
        )
    }
    val completed = state is ScanState.Success
    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NfcAvailabilityBanner(controller.availability)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val viewportHeight = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = viewportHeight)
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ScanMaterialPill(material, materialLabel)
                val fraction = if (completed) 1f else progress?.let {
                    it.written.toFloat() / it.total.coerceAtLeast(1)
                }
                ScanIllustration(progress = fraction, animateWaiting = state == ScanState.Waiting)
                when (val result = state) {
                    ScanState.Waiting -> ScanTitle(stringResource(R.string.scan_hold_against_spool))
                    ScanState.Working -> ScanTitle(stringResource(R.string.scan_hold_still))
                    ScanState.DifferentTag -> ScanTitle(stringResource(R.string.scan_different_tag), error = true)
                    ScanState.Password -> PillButton(stringResource(R.string.scan_enter_password), onClick = { passwordDialog = true })
                    ScanState.Abandoned -> {
                        ScanTitle(stringResource(R.string.scan_partial_write))
                        PillButton(stringResource(R.string.scan_read_again), onClick = onReadAgain)
                    }
                    is ScanState.Incomplete -> ScanTitle(stringResource(R.string.error_incomplete_write), error = true)
                    is ScanState.Success -> ScanTitle(if (result.content == null) stringResource(R.string.scan_write_verified) else stringResource(R.string.scan_read_success))
                    is ScanState.OfferReuse -> {
                        val name = (result.content.record?.readMain()?.section?.values?.get("material_name")
                            as? FieldValue.Str)?.value ?: stringResource(R.string.scan_existing_material)
                        ScanTitle(stringResource(R.string.scan_tag_contains, name))
                        when (result.content.protection) {
                            Protection.IRREVERSIBLE -> Text(stringResource(R.string.error_irreversible))
                            Protection.UNKNOWN -> Text(stringResource(R.string.scan_unknown_protection))
                            else -> PillButton(stringResource(R.string.scan_offer_reuse), onClick = { onReuse(result.content) })
                        }
                    }
                    is ScanState.Failure -> {
                        ScanTitle(result.error.scanErrorMessage(model.hasIncompleteWrite()), error = true)
                        if (result.error is WrongPassword) {
                            PillButton(stringResource(R.string.scan_enter_password), onClick = { passwordDialog = true })
                        } else {
                            Text(stringResource(R.string.scan_hold_again), textAlign = TextAlign.Center)
                        }
                    }
                }
                if (model.operation != TagOperation.READ && state != ScanState.Abandoned) {
                    ScanWriteSteps(progress, completed)
                }
            }
        }
        if (model.hasIncompleteWrite() && state != ScanState.Working) {
            ScanOutlinedButton(stringResource(R.string.scan_abandon), enabled = !scanning, onClick = { abandonDialog = true })
        }
        if (completed) {
            PillButton(stringResource(R.string.common_done), modifier = Modifier.fillMaxWidth(), onClick = onDone)
        } else {
            ScanOutlinedButton(stringResource(R.string.common_cancel), enabled = !scanning, onClick = onCancel)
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
private fun ScanMaterialPill(material: Section?, label: String?) {
    val values = material?.values ?: return
    val name = label ?: (values["material_name"] as? FieldValue.Str)?.value?.takeIf { it.isNotBlank() } ?: return
    val color = (values["primary_color"] as? FieldValue.Rgba)?.toSwatchColor()
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpoolSwatch(color, 18.dp)
            Text(name, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun ScanWriteSteps(progress: WriteProgress?, completed: Boolean) {
    val locale = currentUiLocale()
    val verification = progress?.phase == Phase.Verifying
    val writing = if (progress == null) stringResource(R.string.scan_writing) else pluralStringResource(
        R.plurals.scan_block_progress, progress.total,
        formatNumber(progress.written, locale), formatNumber(progress.total, locale),
    )
    Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp)) {
            StepList(listOf(
                Step(
                    if (progress != null) stringResource(R.string.scan_detected_nfc_v) else stringResource(R.string.scan_detected),
                    if (progress != null) StepState.Done else StepState.Pending,
                ),
                Step(writing, when {
                    completed || verification -> StepState.Done
                    progress != null -> StepState.Active
                    else -> StepState.Pending
                }),
                Step(stringResource(R.string.scan_verifying), when {
                    completed -> StepState.Done
                    verification -> StepState.Active
                    else -> StepState.Pending
                }),
            ))
        }
    }
}
