package io.github.ziggornif.spooltag.nfc

data class SystemInfo(val blockSize: Int, val blockCount: Int, val icReference: Int?)

object Iso15693 {
    private const val ADDRESSED_HIGH_RATE: Byte = 0x22
    private const val NXP_MANUFACTURER: Byte = 0x04
    const val MAX_BLOCKS_PER_READ = 32

    fun uidMsbFirst(uid: ByteArray): ByteArray = uid.reversedArray()

    fun getSystemInfo(uid: ByteArray): ByteArray = command(uid, 0x2b)

    fun readMultipleBlocks(uid: ByteArray, first: Int, count: Int): ByteArray =
        command(uid, 0x23, blockRange(first, count))

    fun readSingleBlock(uid: ByteArray, block: Int): ByteArray =
        command(uid, 0x20, byteArrayOf(blockAddress(block)))

    fun writeSingleBlock(uid: ByteArray, block: Int, data: ByteArray): ByteArray =
        command(uid, 0x21, byteArrayOf(blockAddress(block)) + data)

    fun getMultipleBlockSecurityStatus(uid: ByteArray, first: Int, count: Int): ByteArray =
        command(uid, 0x2c, blockRange(first, count))

    fun getRandomNumber(uid: ByteArray): ByteArray = command(uid, 0xb2, nxp = true)

    fun setPassword(uid: ByteArray, password: ByteArray, random: ByteArray): ByteArray {
        require(password.size == 4 && random.size == 2)
        val masked = ByteArray(password.size) {
            (password[it].toInt() xor random[it % random.size].toInt()).toByte()
        }
        return command(uid, 0xb3, byteArrayOf(0x02) + masked, nxp = true)
    }

    fun responseData(response: ByteArray, expectedSize: Int? = null): ByteArray {
        if (response.isEmpty()) throw InvalidTagResponse()
        if (response[0].toInt() and 1 != 0) {
            val code = response.getOrNull(1) ?: throw InvalidTagResponse()
            throw TagCommandError(code.toInt() and 0xff)
        }
        if (expectedSize != null && response.size != expectedSize + 1) throw InvalidTagResponse()
        return response.copyOfRange(1, response.size)
    }

    fun parseSystemInfo(response: ByteArray): SystemInfo {
        val data = responseData(response)
        if (data.size < 9) throw InvalidTagResponse()
        val flags = data[0].toInt()
        if (flags and 0x04 == 0) throw UnsupportedTag(listOf("NfcV"))
        var offset = 9 // Information flags and UID.
        if (flags and 0x01 != 0) offset++ // DSFID
        if (flags and 0x02 != 0) offset++ // AFI
        val hasIcReference = flags and 0x08 != 0
        if (data.size < offset + 2 + if (hasIcReference) 1 else 0) throw InvalidTagResponse()
        return SystemInfo(
            blockSize = (data[offset + 1].toInt() and 0x1f) + 1,
            blockCount = (data[offset].toInt() and 0xff) + 1,
            icReference = if (hasIcReference) data[offset + 2].toInt() and 0xff else null,
        )
    }

    private fun command(uid: ByteArray, code: Int, params: ByteArray = byteArrayOf(), nxp: Boolean = false): ByteArray {
        require(uid.size == 8)
        val header = byteArrayOf(ADDRESSED_HIGH_RATE, code.toByte())
        return (if (nxp) header + NXP_MANUFACTURER else header) + uid + params
    }

    private fun blockRange(first: Int, count: Int): ByteArray {
        require(count in 1..MAX_BLOCKS_PER_READ && first <= 256 - count)
        return byteArrayOf(blockAddress(first), (count - 1).toByte())
    }

    private fun blockAddress(block: Int): Byte {
        require(block in 0..255)
        return block.toByte()
    }
}
