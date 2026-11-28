package io.github.ziggornif.spooltag.nfc.fake

import io.github.ziggornif.spooltag.nfc.TagConnectionLost
import io.github.ziggornif.spooltag.nfc.TagTransport

class FakeSlix2Tag(
    val memory: ByteArray = ByteArray(320),
    val lockedBlocks: Set<Int> = emptySet(),
    private val protectedBoundary: Int = 0,
    private val password: ByteArray = byteArrayOf(1, 2, 3, 4),
    override val uidLsbFirst: ByteArray = byteArrayOf(0xbc.toByte(), 0x6f, 0x2f, 0x66, 0x08, 1, 4, 0xe0.toByte()),
    private var loseOnceAfterChangedWrites: Int? = null,
) : TagTransport {
    val writes = mutableListOf<Int>()
    var loseAfterWrites: Int? = null
    var rejectMultiRead = false
    var corruptAfterWrites: Int? = null
    private var unlocked = false
    private var changedWrites = 0
    private var disconnected = false
    private val random = byteArrayOf(0x12, 0x34)

    override fun close() {
        unlocked = false
        disconnected = false
    }

    override fun transceive(cmd: ByteArray): ByteArray {
        if (disconnected) throw TagConnectionLost()
        if (loseAfterWrites?.let { writes.size >= it } == true) {
            unlocked = false
            throw TagConnectionLost()
        }
        check(cmd[0] == 0x22.toByte())
        val code = cmd[1].toInt() and 0xff
        val custom = code == 0xb2 || code == 0xb3
        val start = if (custom) 3 else 2
        if (custom) check(cmd[2] == 4.toByte())
        check(cmd.copyOfRange(start, start + 8).contentEquals(uidLsbFirst))
        val params = cmd.copyOfRange(start + 8, cmd.size)
        val first = params.firstOrNull()?.toInt()?.and(0xff) ?: 0
        return when (code) {
            0x2b -> byteArrayOf(0, 0x0f) + uidLsbFirst +
                byteArrayOf(0, 0, (memory.size / 4 - 1).toByte(), 3, 1)
            0x20 -> byteArrayOf(0) + memory.copyOfRange(first * 4, first * 4 + 4)
            0x23 -> if (rejectMultiRead) byteArrayOf(1, 1) else {
                val count = (params[1].toInt() and 0xff) + 1
                check(count <= 32)
                byteArrayOf(0) + memory.copyOfRange(first * 4, (first + count) * 4)
            }
            0x2c -> byteArrayOf(0) + ByteArray((params[1].toInt() and 0xff) + 1) {
                if (first + it in lockedBlocks) 1 else 0
            }
            0x21 -> {
                writes += first
                if (first in lockedBlocks || first < protectedBoundary && !unlocked) byteArrayOf(1, 0x12)
                else {
                    val offset = first * 4
                    if (!memory.copyOfRange(offset, offset + 4).contentEquals(params.copyOfRange(1, params.size))) {
                        changedWrites++
                        if (changedWrites == loseOnceAfterChangedWrites) {
                            loseOnceAfterChangedWrites = null
                            disconnected = true
                            unlocked = false
                        }
                    }
                    params.copyInto(memory, first * 4, 1)
                    if (writes.size == corruptAfterWrites) {
                        memory[first * 4] = (memory[first * 4].toInt() xor 1).toByte()
                    }
                    byteArrayOf(0)
                }
            }
            0xb2 -> byteArrayOf(0) + random
            0xb3 -> {
                unlocked = first == 2 && password.indices.all {
                    (params[it + 1].toInt() xor random[it % 2].toInt()).toByte() == password[it]
                }
                if (unlocked) byteArrayOf(0) else byteArrayOf(1, 0x0f)
            }
            else -> error("Unexpected command ${code.toString(16)}")
        }
    }
}
