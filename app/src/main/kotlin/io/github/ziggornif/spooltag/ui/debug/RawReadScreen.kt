package io.github.ziggornif.spooltag.ui.debug

import android.content.ClipData
import android.content.ClipboardManager
import android.nfc.NfcAdapter
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.nfc.TagSession
import io.github.ziggornif.spooltag.nfc.UnsupportedTag
import io.github.ziggornif.spooltag.nfc.toTransportOrNull
import io.github.ziggornif.spooltag.opt.section.DecodedSection
import io.github.ziggornif.spooltag.opt.spec.FieldSet
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.util.concurrent.atomic.AtomicReference

@Composable
fun RawReadScreen(activity: ComponentActivity, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val adapter = remember(activity) { NfcAdapter.getDefaultAdapter(activity) }
    val clipboard = remember(activity) { activity.getSystemService(ClipboardManager::class.java) }
    var dump by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Approchez un tag NFC-V") }
    var copied by remember { mutableStateOf(false) }

    DisposableEffect(activity, adapter) {
        // A reader callback may finish after the activity pauses or the screen closes.
        val active = AtomicReference<Any?>(null)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    status = when {
                        adapter == null -> "NFC indisponible sur cet appareil"
                        !adapter.isEnabled -> "Activez le NFC dans les paramètres"
                        else -> "Approchez un tag NFC-V"
                    }
                    if (adapter != null) {
                        val token = Any()
                        active.set(token)
                        adapter.enableReaderMode(activity, { tag ->
                            if (active.get() == token) {
                                val result = runCatching {
                                    val transport = tag.toTransportOrNull()
                                        ?: throw UnsupportedTag(tag.techList.toList())
                                    transport.use {
                                        val config = SpecConfig.bundled()
                                        formatDump(TagSession(it, config).readForDiagnostics(), config)
                                    }
                                }
                                activity.runOnUiThread {
                                    if (active.get() == token) {
                                        result.onSuccess {
                                            dump = it
                                            status = "Tag lu"
                                            copied = false
                                        }.onFailure {
                                            dump = null
                                            status = it.message ?: "Lecture impossible"
                                            copied = false
                                        }
                                    }
                                }
                            }
                        }, NfcAdapter.FLAG_READER_NFC_V or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, null)
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (active.getAndSet(null) != null) adapter?.disableReaderMode(activity)
                }
                else -> Unit
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose {
            activity.lifecycle.removeObserver(observer)
            if (active.getAndSet(null) != null) adapter?.disableReaderMode(activity)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Lecture brute")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBack) { Text("Retour") }
            Button(
                enabled = dump != null && clipboard != null,
                onClick = {
                    dump?.let {
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Lecture brute OpenPrintTag", it))
                        copied = true
                    }
                },
            ) { Text("Copier") }
        }
        Text(if (copied) "Copié dans le presse-papiers" else status)
        dump?.let {
            Text(it, Modifier.weight(1f).verticalScroll(rememberScrollState()), fontFamily = FontFamily.Monospace)
        }
    }
}

private fun formatDump(content: TagContent, config: SpecConfig): String = buildString {
    val (blockSize, blockCount, icReference) = content.systemInfo
    appendLine("UID (MSB) : ${content.uidMsbFirst.toHexString(HexFormat.UpperCase)}")
    appendLine("Blocs : $blockCount × $blockSize octets")
    appendLine("Référence IC : ${icReference?.let { "0x%02X".format(it) } ?: "indisponible"}")
    val main = content.record?.readMain()
    val protection = main?.section?.values?.get("write_protection")
    val formattedProtection = protection?.let { formatValue(it, config.main.byName("write_protection")?.enumItems) }
    appendLine("write_protection : ${formattedProtection ?: "absent"} (${content.protection})")
    appendLine("Blocs verrouillés : ${content.lockedBlocks.joinToString().ifEmpty { "aucun" }}")
    val ccSize = if (content.image[0] == 0xe2.toByte()) 8 else 4
    appendLine("CC : ${content.image.copyOfRange(0, minOf(ccSize, content.image.size)).toHexString()}")
    content.formatError?.let { appendLine("Format non supporté : ${it.message}") }
    if (content.blank) appendLine("Aucun enregistrement OpenPrintTag")
    appendLine()
    appendLine("Image (${content.image.size} octets)")
    for (offset in content.image.indices step 16) {
        val row = content.image.copyOfRange(offset, minOf(offset + 16, content.image.size))
        appendLine("%04X  %s".format(offset, row.toHexString(HexFormat { bytes.byteSeparator = " " })))
    }
    if (main != null) appendSection("Zone principale", config.main, main)
    content.record?.readAux()?.let { appendSection("Zone auxiliaire", config.aux, it) }
}

private fun StringBuilder.appendSection(title: String, fields: FieldSet, decoded: DecodedSection) {
    appendLine()
    appendLine(title)
    if (decoded.corrupt) appendLine("Données CBOR illisibles")
    for ((name, value) in decoded.section.values) {
        appendLine("$name = ${formatValue(value, fields.byName(name)?.enumItems)}")
    }
    for (entry in decoded.section.unknown) {
        appendLine("Champ brut 0x${entry.key.toHexString()} = 0x${entry.value.toHexString()}")
    }
}

private fun formatValue(value: FieldValue, enumItems: Map<Int, String>?): String = when (value) {
    is FieldValue.Bool -> value.value.toString()
    is FieldValue.IntV -> value.value.toString()
    is FieldValue.Num -> value.value.toString()
    is FieldValue.Str -> value.value
    is FieldValue.EnumV -> enumItems?.get(value.value)?.let { "$it (${value.value})" } ?: value.value.toString()
    is FieldValue.EnumArr -> value.values.joinToString { enumItems?.get(it) ?: it.toString() }
    is FieldValue.Timestamp -> value.value.toString()
    is FieldValue.Rgba -> "#${value.value.toHexString()}"
    is FieldValue.Lab -> "${value.l}, ${value.a}, ${value.b}"
    is FieldValue.UuidV -> value.value.toString()
}
