package io.github.ziggornif.spooltag.ui.nfc

import androidx.lifecycle.ViewModel
import io.github.ziggornif.spooltag.data.LastSpoolStore
import io.github.ziggornif.spooltag.nfc.IncompleteWrite
import io.github.ziggornif.spooltag.nfc.PasswordRequired
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.nfc.TagNotBlank
import io.github.ziggornif.spooltag.nfc.TagSession
import io.github.ziggornif.spooltag.nfc.TagTransport
import io.github.ziggornif.spooltag.nfc.UnsupportedTag
import io.github.ziggornif.spooltag.nfc.WriteProgress
import io.github.ziggornif.spooltag.nfc.WrongPassword
import io.github.ziggornif.spooltag.opt.container.NoOptRecord
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class TagOperation { WRITE, READ, AUX, REUSE }

internal sealed interface ScanState {
    data object Waiting : ScanState
    data object Working : ScanState
    data object DifferentTag : ScanState
    data object Password : ScanState
    data object Abandoned : ScanState
    data class Incomplete(val uid: ByteArray) : ScanState
    data class OfferReuse(val content: TagContent) : ScanState
    data class Success(val content: TagContent? = null) : ScanState
    data class Failure(val error: Exception) : ScanState
}

internal class TagOperationViewModel(
    val operation: TagOperation,
    private val spec: SpecConfig,
    private val input: Section? = null,
    expectedUid: ByteArray? = null,
    private val lastSpoolStore: LastSpoolStore? = null,
    private val auxSource: TagContent? = null,
) : ViewModel() {
    private var expectedUid = expectedUid?.copyOf()
    private var pendingUid: ByteArray? = null
    private var password: ByteArray? = null
    private val current = MutableStateFlow<ScanState>(ScanState.Waiting)
    val state = current.asStateFlow()
    private val currentProgress = MutableStateFlow<WriteProgress?>(null)
    val progress = currentProgress.asStateFlow()

    private fun reportProgress(progress: WriteProgress) {
        currentProgress.value = progress
    }

    val canScan: Boolean
        get() = when (val value = current.value) {
            ScanState.Waiting, ScanState.DifferentTag, is ScanState.Incomplete -> true
            is ScanState.Failure -> value.error !is WrongPassword
            else -> false
        }

    fun scan(
        uidMsbFirst: ByteArray,
        open: ((TagTransport) -> ScanState) -> ScanState,
    ): ScanState {
        val before = current.value
        if (!canScan || !current.compareAndSet(before, ScanState.Working)) return current.value
        currentProgress.value = null
        val result = try {
            val expected = pendingUid ?: expectedUid
            if (expected != null && !expected.contentEquals(uidMsbFirst)) ScanState.DifferentTag
            else open { execute(TagSession(it, spec), uidMsbFirst) }
        } catch (_: PasswordRequired) {
            expectedUid = uidMsbFirst.copyOf()
            ScanState.Password
        } catch (_: IncompleteWrite) {
            pendingUid = uidMsbFirst.copyOf()
            ScanState.Incomplete(uidMsbFirst)
        } catch (error: Exception) {
            if (error is WrongPassword) password = null
            if (operation != TagOperation.READ && TagSession.hasPending(uidMsbFirst)) {
                pendingUid = uidMsbFirst.copyOf()
            }
            ScanState.Failure(error)
        }
        if (result is ScanState.Success) {
            pendingUid = null
            password = null
        }
        current.value = result
        return result
    }

    fun scan(transport: TagTransport): ScanState =
        scan(transport.uidLsbFirst.reversedArray()) { it(transport) }

    private fun execute(session: TagSession, uid: ByteArray): ScanState = when (operation) {
        TagOperation.READ -> {
            val content = session.read()
            if (content.image.size < 64) throw UnsupportedTag(listOf("NfcV"), memorySize = content.image.size)
            if (content.record == null) throw NoOptRecord()
            lastSpoolStore?.save(content)
            ScanState.Success(content)
        }
        TagOperation.WRITE -> write(session, uid)
        TagOperation.AUX -> {
            val patch = checkNotNull(input).copy(values = input.values - "workgroup",
                untouchedRaw = emptyMap(), unknown = emptyList())
            session.updateAux(patch, ::reportProgress)
            auxSource?.let { lastSpoolStore?.save(it, patch.values) }
            ScanState.Success()
        }
        TagOperation.REUSE -> {
            session.reuse(checkNotNull(input), password, ::reportProgress)
            ScanState.Success()
        }
    }

    private fun write(session: TagSession, uid: ByteArray): ScanState {
        // A pending write may have damaged the format while leaving its retry target intact.
        if (!TagSession.hasPending(uid)) {
            val content = session.read()
            if (content.record != null) return ScanState.OfferReuse(content)
            if (!content.image.isEmptyTagMemory()) return ScanState.Failure(NonEmptyTag())
        }
        return try {
            session.writeNew(checkNotNull(input), ::reportProgress)
            ScanState.Success()
        } catch (_: TagNotBlank) {
            ScanState.OfferReuse(session.read())
        }
    }

    fun submitPassword(text: String): Boolean {
        val before = current.value
        if (before != ScanState.Password && (before as? ScanState.Failure)?.error !is WrongPassword) return false
        password = parseTagPassword(text) ?: return false
        current.value = ScanState.Waiting
        return true
    }

    fun abandon() {
        val before = current.value
        if (before == ScanState.Working) return
        val uid = pendingUid ?: return
        if (current.compareAndSet(before, ScanState.Abandoned)) {
            TagSession.discardPending(uid)
            pendingUid = null
            password = null
        }
    }

    fun hasIncompleteWrite() = pendingUid != null
}

internal class NonEmptyTag : Exception()

private fun ByteArray.isEmptyTagMemory(): Boolean {
    if (all { it == 0.toByte() } || all { it == 0xff.toByte() }) return true
    // A four-byte capability container can be followed by padding and an empty NDEF TLV.
    if (size < 4 || first() != 0xe1.toByte()) return false
    val start = (4 until size).firstOrNull { this[it] != 0.toByte() } ?: return true
    if (this[start] == 0xfe.toByte()) return true
    if (this[start] != 0x03.toByte() || start + 1 >= size) return false
    return this[start + 1] == 0.toByte() ||
        (start + 4 < size && this[start + 1] == 3.toByte() && this[start + 2] == 0xd0.toByte() &&
            this[start + 3] == 0.toByte() && this[start + 4] == 0.toByte())
}

// The printed order is assumed to be the byte order accepted by the tag.
internal fun parseTagPassword(text: String): ByteArray? =
    text.trim().takeIf { it.matches(Regex("[0-9a-fA-F]{8}")) }?.hexToByteArray()

internal fun auxPatch(original: Map<String, FieldValue>, edited: Map<String, FieldValue>) =
    Section(edited.filter { (name, value) -> name != "workgroup" && original[name] != value },
        emptyList(), emptyMap())
