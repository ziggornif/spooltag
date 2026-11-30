package io.github.ziggornif.spooltag.nfc

import java.io.IOException

sealed class TagError(message: String, cause: Throwable? = null) : Exception(message, cause)

// NoOptRecord and EncodedTooLarge propagate unchanged from opt-core.
class UnsupportedTag(val techs: List<String>, val memorySize: Int? = null) :
    TagError("Unsupported tag (${techs.joinToString()})")
class TagNotBlank : TagError("Tag already contains an OpenPrintTag record")
class NoAuxRegion : TagError("Tag has no auxiliary region")
class TagNotReusable : TagError("Tag cannot be reused")
class PasswordRequired : TagError("Write password required")
class WrongPassword(cause: Throwable? = null) : TagError("Incorrect write password", cause)
class BlocksLocked(val blocks: Set<Int>) :
    TagError("Locked blocks (${blocks.joinToString()})")
class WriteRejected(cause: Throwable) : TagError("Tag rejected the write", cause)
class IncompleteWrite(targetImage: ByteArray, cause: Throwable? = null) :
    TagError("Incomplete write", cause) {
    val targetImage: ByteArray = targetImage.copyOf()
}

class TagCommandError(val code: Int) : IOException("NFC-V error 0x${code.toString(16).padStart(2, '0')}")
class InvalidTagResponse : IOException("Invalid NFC-V response")
class TagConnectionLost(cause: Throwable? = null) : IOException("Tag connection lost", cause)
