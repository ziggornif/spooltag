package io.github.ziggornif.spooltag.ui.debug

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.nfc.TagSession
import io.github.ziggornif.spooltag.nfc.UnsupportedTag
import io.github.ziggornif.spooltag.opt.section.DecodedSection
import io.github.ziggornif.spooltag.opt.spec.FieldSet
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.UiText
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.draft.displayHex
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.nfc.NfcAvailabilityBanner
import io.github.ziggornif.spooltag.ui.nfc.NfcReaderController
import io.github.ziggornif.spooltag.ui.nfc.ReceiveTags
import io.github.ziggornif.spooltag.ui.nfc.toUiText
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun RawReadScreen(
    controller: NfcReaderController,
    visible: Boolean,
    isCurrent: () -> Boolean,
    onBack: () -> Unit,
) {
    val locale = currentUiLocale()
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    val scope = rememberCoroutineScope()
    var dump by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<UiText>(UiText.Res(R.string.settings_debug_hold)) }
    var copied by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }

    controller.ReceiveTags(visible) { tag ->
        if (isCurrent() && !reading) {
            reading = true
            scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val transport = tag.open() ?: throw UnsupportedTag(tag.techs)
                            transport.use {
                                val config = SpecConfig.bundled()
                                formatDump(TagSession(it, config).readForDiagnostics(), config, locale, context)
                            }
                        }
                    }
                    dump = result.getOrNull()
                    status = result.fold(
                        onSuccess = { UiText.Res(R.string.scan_read_success) },
                        onFailure = { it.toUiText(locale) },
                    )
                    copied = false
                } finally {
                    reading = false
                }
            }
        }
    }

    val clipboardLabel = stringResource(R.string.settings_debug_clipboard_label)
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NfcAvailabilityBanner(controller.availability)
        Text(stringResource(R.string.settings_debug_raw))
        Button(
            enabled = dump != null && clipboard != null,
            onClick = {
                dump?.let {
                    clipboard?.setPrimaryClip(ClipData.newPlainText(clipboardLabel, it))
                    copied = true
                }
            },
        ) { Text(stringResource(R.string.common_copy)) }
        Text(if (copied) stringResource(R.string.common_copied) else status.asString())
        dump?.let {
            Text(it, Modifier.weight(1f).verticalScroll(rememberScrollState()), fontFamily = FontFamily.Monospace)
        }
    }
}

private fun formatDump(content: TagContent, config: SpecConfig, locale: Locale, context: Context): String = buildString {
    val (blockSize, blockCount, icReference) = content.systemInfo
    appendLine(context.getString(R.string.settings_debug_uid, content.uidMsbFirst.toHexString(HexFormat.UpperCase)))
    appendLine(context.resources.getQuantityString(R.plurals.settings_debug_blocks, blockSize,
        formatNumber(blockCount, locale), formatNumber(blockSize, locale)))
    appendLine(context.getString(R.string.settings_debug_ic_reference, icReference?.let { "0x%02X".format(it) } ?: context.getString(R.string.common_unavailable)))
    val main = content.record?.readMain()
    val protection = main?.section?.values?.get("write_protection")
    val formattedProtection = protection?.let { formatValue(it, config.main.byName("write_protection")?.enumItems, locale) }
    appendLine(context.getString(R.string.settings_debug_protection, formattedProtection ?: context.getString(R.string.settings_debug_absent), content.protection))
    appendLine(context.getString(R.string.settings_debug_locked, content.lockedBlocks.joinToString { formatNumber(it, locale) }.ifEmpty { context.getString(R.string.settings_debug_none) }))
    val ccSize = if (content.image[0] == 0xe2.toByte()) 8 else 4
    appendLine(context.getString(R.string.settings_debug_cc, content.image.copyOfRange(0, minOf(ccSize, content.image.size)).toHexString()))
    content.formatError?.let { appendLine(it.toUiText(locale).asString(context)) }
    if (content.blank) appendLine(context.getString(R.string.settings_debug_no_record))
    appendLine()
    appendLine(context.resources.getQuantityString(R.plurals.settings_debug_image, content.image.size,
        formatNumber(content.image.size, locale)))
    for (offset in content.image.indices step 16) {
        val row = content.image.copyOfRange(offset, minOf(offset + 16, content.image.size))
        appendLine("%04X  %s".format(offset, row.toHexString(HexFormat { bytes.byteSeparator = " " })))
    }
    if (main != null) appendSection(context.getString(R.string.settings_debug_main), config.main, main, locale, context)
    content.record?.readAux()?.let { appendSection(context.getString(R.string.settings_debug_aux), config.aux, it, locale, context) }
}

private fun StringBuilder.appendSection(title: String, fields: FieldSet, decoded: DecodedSection, locale: Locale, context: Context) {
    appendLine()
    appendLine(title)
    if (decoded.corrupt) appendLine(context.getString(R.string.settings_debug_corrupt))
    for ((name, value) in decoded.section.values) {
        appendLine("$name = ${formatValue(value, fields.byName(name)?.enumItems, locale)}")
    }
    for (entry in decoded.section.unknown) {
        appendLine(context.getString(R.string.settings_debug_raw_field, entry.key.toHexString(), entry.value.toHexString()))
    }
}

private fun formatValue(value: FieldValue, enumItems: Map<Int, String>?, locale: Locale): String = when (value) {
    is FieldValue.Bool -> value.value.toString()
    is FieldValue.IntV -> formatNumber(value.value, locale)
    is FieldValue.Num -> formatNumber(value.value, locale)
    is FieldValue.Str -> value.value
    is FieldValue.EnumV -> enumItems?.get(value.value)?.let { "$it (${formatNumber(value.value, locale)})" } ?: formatNumber(value.value, locale)
    is FieldValue.EnumArr -> value.values.joinToString { enumItems?.get(it) ?: formatNumber(it, locale) }
    is FieldValue.Timestamp -> formatNumber(value.value, locale)
    is FieldValue.Rgba -> value.displayHex()
    is FieldValue.Lab -> "${formatNumber(value.l, locale)} ; ${formatNumber(value.a, locale)} ; ${formatNumber(value.b, locale)}"
    is FieldValue.UuidV -> value.value.toString()
}
