package io.github.ziggornif.spooltag.nfc

import io.github.ziggornif.spooltag.opt.cbor.CborException
import io.github.ziggornif.spooltag.opt.cbor.CborReader
import io.github.ziggornif.spooltag.opt.cbor.CborValue
import io.github.ziggornif.spooltag.opt.container.NoOptRecord
import io.github.ziggornif.spooltag.opt.container.OptRecord
import io.github.ziggornif.spooltag.opt.container.TagImage
import io.github.ziggornif.spooltag.opt.container.UnsupportedTagFormat
import io.github.ziggornif.spooltag.opt.container.diffBlocks
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.section.SectionCodec
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.io.IOException
import java.util.UUID

data class TagContent(
    val uidMsbFirst: ByteArray,
    val image: ByteArray,
    val record: OptRecord?,
    val blank: Boolean,
    val protection: Protection,
    val lockedBlocks: Set<Int>,
    val systemInfo: SystemInfo,
    val formatError: UnsupportedTagFormat? = null,
)

enum class Protection { NONE, IRREVERSIBLE, PROTECT_PAGE_UNLOCKABLE, UNKNOWN }

data class WriteResult(val writtenBlocks: List<Int>)

data class WriteProgress(val phase: Phase, val written: Int, val total: Int) {
    enum class Phase { Detected, Writing, Verifying }
}

class TagSession(private val transport: TagTransport, private val config: SpecConfig) {
    private val uid = transport.uidLsbFirst.copyOf()
    private val uidKey = uid.toList()

    fun read(): TagContent = readForDiagnostics().also { content ->
        content.formatError?.let { throw it }
    }

    fun readForDiagnostics(): TagContent {
        val snapshot = snapshot()
        val (record, error) = try {
            parseRecord(snapshot.image) to null
        } catch (failure: UnsupportedTagFormat) {
            null to failure
        }
        return TagContent(
            Iso15693.uidMsbFirst(uid), snapshot.image, record, record == null && error == null,
            record?.let(::protection) ?: Protection.NONE, snapshot.lockedBlocks, snapshot.info, error,
        )
    }

    fun writeNew(main: Section, progress: (WriteProgress) -> Unit = {}): WriteResult {
        val instanceKey = config.main.byName(INSTANCE_UUID)?.key?.toLong()
        val fresh = main.copy(
            values = main.values - INSTANCE_UUID,
            untouchedRaw = main.untouchedRaw - INSTANCE_UUID,
            unknown = main.unknown.filterNot { entry ->
                val key = try {
                    CborReader(entry.key).readValue() as? CborValue.UInt
                } catch (_: CborException) {
                    null
                }
                instanceKey != null && key?.value == instanceKey
            },
        )
        return perform(Operation.NEW, fresh, progress = progress) { snapshot ->
            val size = initializationSize(snapshot)
            if (parseRecord(snapshot.image) != null) throw TagNotBlank()
            val blank = try {
                TagImage.initialize(config, size, 32, snapshot.info.blockSize, null)
            } catch (_: UnsupportedTagFormat) {
                throw unsupported()
            }
            val image = OptRecord.parse(blank, config).withMain(fresh).image
            Target(snapshot.image.copyOf().apply { image.copyInto(this) })
        }
    }

    fun updateAux(aux: Section, progress: (WriteProgress) -> Unit = {}): WriteResult =
        perform(Operation.AUX, aux, progress = progress) { snapshot ->
            val record = parseRecord(snapshot.image) ?: throw NoAuxRegion()
            if (record.aux == null) throw NoAuxRegion()
            val current = checkNotNull(record.readAux()).section
            val unknown = current.unknown + aux.unknown.filter { addition ->
                current.unknown.none { it.key.contentEquals(addition.key) }
            }
            val updated = Section(current.values + aux.values, unknown, aux.untouchedRaw + current.untouchedRaw)
            Target(record.withAux(updated).image)
        }

    fun reuse(newMain: Section, password: ByteArray?, progress: (WriteProgress) -> Unit = {}): WriteResult =
        perform(Operation.REUSE, newMain, password, progress) { snapshot ->
            val record = parseRecord(snapshot.image) ?: throw NoOptRecord()
            val needsPassword = when (protection(record)) {
                Protection.IRREVERSIBLE, Protection.UNKNOWN -> throw TagNotReusable()
                Protection.PROTECT_PAGE_UNLOCKABLE -> true
                Protection.NONE -> false
            }
            if (needsPassword && password == null) throw PasswordRequired()
            val fresh = newMain.copy(values = newMain.values + (INSTANCE_UUID to FieldValue.UuidV(UUID.randomUUID())))
            Target(record.reused(fresh).image, needsPassword)
        }

    private fun perform(
        operation: Operation,
        section: Section,
        password: ByteArray? = null,
        progress: (WriteProgress) -> Unit,
        prepare: (Snapshot) -> Target,
    ): WriteResult = synchronized(pendingWrites) {
        val pending = pendingWrites[uidKey]
        val fields = if (operation == Operation.AUX) config.aux else config.main
        if (pending != null && (operation != pending.operation ||
                !SectionCodec.encode(fields, section).contentEquals(pending.input))
        ) {
            throw IncompleteWrite(pending.target.image)
        }

        val current = try {
            snapshot()
        } catch (failure: TagConnectionLost) {
            if (pending != null) throw IncompleteWrite(pending.target.image, failure)
            throw failure
        }
        val target = pending?.target ?: prepare(current)
        val input = pending?.input ?: SectionCodec.encode(fields, section)
        if (current.image.size != target.image.size || pending?.info?.let { it != current.info } == true) {
            throw unsupported()
        }
        val blockSize = current.info.blockSize
        val blocks = diffBlocks(current.image, target.image, blockSize)
        fun report(phase: WriteProgress.Phase, written: Int) {
            // An observer failure must not interrupt a write or affect retry bookkeeping.
            runCatching { progress(WriteProgress(phase, written, blocks.size)) }
        }
        report(WriteProgress.Phase.Detected, 0)
        if (pending != null && !pending.blocks.containsAll(blocks)) {
            // Another writer changed bytes outside the original write. Preserve those bytes.
            throw IncompleteWrite(target.image)
        }

        val locked = blocks.toSet() intersect current.lockedBlocks
        if (locked.isNotEmpty()) throw BlocksLocked(locked)
        if (target.needsPassword && password == null) throw PasswordRequired()
        if (blocks.isNotEmpty()) {
            if (target.needsPassword) authenticate(checkNotNull(password))
            try {
                probe(current, blocks.first())
                for ((index, block) in blocks.withIndex()) {
                    writeBlock(block, blockBytes(target.image, blockSize, block))
                    report(WriteProgress.Phase.Writing, index + 1)
                }
                report(WriteProgress.Phase.Verifying, blocks.size)
                val first = blocks.first()
                val count = blocks.last() - first + 1
                val actual = readBlocks(first, count, blockSize)
                val expected = target.image.copyOfRange(first * blockSize, (first + count) * blockSize)
                if (!actual.contentEquals(expected)) throw IncompleteWrite(target.image)
            } catch (error: Exception) {
                if (error !is IOException && error !is IncompleteWrite) throw error
                pendingWrites[uidKey] = pending ?: Pending(operation, input, target, current.info, blocks.toSet())
                throw if (error is IncompleteWrite) error else IncompleteWrite(target.image, error)
            }
        }
        pendingWrites.remove(uidKey)
        WriteResult(blocks)
    }

    private fun probe(snapshot: Snapshot, block: Int) {
        try {
            writeBlock(block, blockBytes(snapshot.image, snapshot.info.blockSize, block))
        } catch (error: TagConnectionLost) {
            throw error
        } catch (error: IOException) {
            throw WriteRejected(error)
        }
    }

    private fun authenticate(password: ByteArray) {
        if (password.size != 4) throw WrongPassword()
        try {
            val random = exchange(Iso15693.getRandomNumber(uid), 2)
            exchange(Iso15693.setPassword(uid, password, random), 0)
        } catch (error: IOException) {
            throw WrongPassword(error)
        }
    }

    private fun initializationSize(snapshot: Snapshot): Int {
        val msb = Iso15693.uidMsbFirst(uid)
        val slix2 = msb.take(3) == listOf(0xe0.toByte(), 4.toByte(), 1.toByte()) ||
            snapshot.info.icReference == 0x01
        val usable = snapshot.image.size
        val size = if (slix2) 312 else minOf(usable / 8 * 8, 2040)
        if (size !in 64..usable) throw unsupported()
        return size
    }

    private fun parseRecord(image: ByteArray): OptRecord? {
        if (image[0].toInt() and 0xff !in 0xe1..0xe2) return null
        return try {
            OptRecord.parse(image, config)
        } catch (_: NoOptRecord) {
            null
        }
    }

    private fun protection(record: OptRecord): Protection {
        val decoded = record.readMain()
        if (decoded.corrupt) return Protection.UNKNOWN
        val value = decoded.section.values[WRITE_PROTECTION]
        return when ((value as? FieldValue.EnumV)?.value) {
            null -> if (config.main.byName(WRITE_PROTECTION)?.key in decoded.invalidKeys) {
                Protection.UNKNOWN
            } else {
                Protection.NONE
            }
            0 -> Protection.NONE
            1 -> Protection.IRREVERSIBLE
            2 -> Protection.PROTECT_PAGE_UNLOCKABLE
            else -> Protection.UNKNOWN
        }
    }

    private fun snapshot(): Snapshot {
        val info = Iso15693.parseSystemInfo(transport.transceive(Iso15693.getSystemInfo(uid)))
        val image = readBlocks(0, info.blockCount, info.blockSize)
        val locked = buildSet {
            for (start in 0 until info.blockCount step Iso15693.MAX_BLOCKS_PER_READ) {
                val count = minOf(info.blockCount - start, Iso15693.MAX_BLOCKS_PER_READ)
                val status = exchange(Iso15693.getMultipleBlockSecurityStatus(uid, start, count), count)
                status.forEachIndexed { index, flags ->
                    if (flags.toInt() and 1 != 0) add(start + index)
                }
            }
        }
        return Snapshot(info, image, locked)
    }

    private fun readBlocks(first: Int, count: Int, blockSize: Int): ByteArray {
        val image = ByteArray(count * blockSize)
        val end = first + count
        for (start in first until end step Iso15693.MAX_BLOCKS_PER_READ) {
            val chunk = minOf(end - start, Iso15693.MAX_BLOCKS_PER_READ)
            try {
                exchange(Iso15693.readMultipleBlocks(uid, start, chunk), chunk * blockSize)
                    .copyInto(image, (start - first) * blockSize)
            } catch (error: IOException) {
                if (error is TagConnectionLost) throw error
                for (block in start until start + chunk) {
                    exchange(Iso15693.readSingleBlock(uid, block), blockSize)
                        .copyInto(image, (block - first) * blockSize)
                }
            }
        }
        return image
    }

    private fun writeBlock(block: Int, data: ByteArray) {
        exchange(Iso15693.writeSingleBlock(uid, block, data), 0)
    }

    private fun exchange(command: ByteArray, expectedSize: Int): ByteArray =
        Iso15693.responseData(transport.transceive(command), expectedSize)

    private fun blockBytes(image: ByteArray, size: Int, block: Int): ByteArray =
        image.copyOfRange(block * size, (block + 1) * size)

    private fun unsupported() = UnsupportedTag(listOf("NfcV"))

    private data class Snapshot(val info: SystemInfo, val image: ByteArray, val lockedBlocks: Set<Int>)
    private data class Target(val image: ByteArray, val needsPassword: Boolean = false)
    private enum class Operation { NEW, AUX, REUSE }
    private data class Pending(
        val operation: Operation,
        val input: ByteArray,
        val target: Target,
        val info: SystemInfo,
        val blocks: Set<Int>,
    )

    companion object {
        private const val INSTANCE_UUID = "instance_uuid"
        private const val WRITE_PROTECTION = "write_protection"

        // Android supplies a new Tag/transport on rediscovery. Keep the exact target
        // through that handoff, including a generated reuse UUID. Never retain passwords.
        private val pendingWrites = mutableMapOf<List<Byte>, Pending>()

        fun hasPending(uidMsbFirst: ByteArray): Boolean = synchronized(pendingWrites) {
            pendingWrites.containsKey(uidMsbFirst.reversed())
        }

        /** Drops the retry target. The caller must read the tag again to learn its actual state. */
        fun discardPending(uidMsbFirst: ByteArray) {
            synchronized(pendingWrites) { pendingWrites.remove(uidMsbFirst.reversed()) }
        }
    }
}
