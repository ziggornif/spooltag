package io.github.ziggornif.spooltag.opt

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID

object Uuids {
    private val brandNamespace = UUID.fromString("5269dfb7-1559-440a-85be-aba5f3eff2d2")
    private val materialNamespace = UUID.fromString("616fc86d-7d99-4953-96c7-46d2836b9be9")
    private val packageNamespace = UUID.fromString("6f7d485e-db8d-4979-904e-a231cd6602b2")
    private val instanceNamespace = UUID.fromString("31062f81-b5bd-4f86-a5f8-46367e841508")

    fun brand(brandName: String): UUID = derive(brandNamespace, brandName.encodeToByteArray())

    fun material(brandUuid: UUID, materialName: String): UUID =
        derive(materialNamespace, brandUuid.toBytes(), materialName.encodeToByteArray())

    fun pkg(brandUuid: UUID, gtin: Long): UUID =
        derive(packageNamespace, brandUuid.toBytes(), gtin.toString().encodeToByteArray())

    fun instance(nfcUidMsbFirst: ByteArray): UUID {
        require(nfcUidMsbFirst.size == 8 && nfcUidMsbFirst[0] == 0xe0.toByte()) {
            "An NFC-V UID must be 8 bytes in MSB-first order and start with E0"
        }
        return derive(instanceNamespace, nfcUidMsbFirst)
    }

    private fun derive(namespace: UUID, vararg parts: ByteArray): UUID {
        val sha1 = MessageDigest.getInstance("SHA-1")
        sha1.update(namespace.toBytes())
        parts.forEach { sha1.update(it) }
        val bytes = sha1.digest()
        bytes[6] = ((bytes[6].toInt() and 0x0f) or 0x50).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3f) or 0x80).toByte()
        return uuidFromBytes(bytes)
    }
}

internal fun UUID.toBytes(): ByteArray =
    ByteBuffer.allocate(16).putLong(mostSignificantBits).putLong(leastSignificantBits).array()

internal fun uuidFromBytes(bytes: ByteArray): UUID {
    val buffer = ByteBuffer.wrap(bytes)
    return UUID(buffer.long, buffer.long)
}
