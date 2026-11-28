package io.github.ziggornif.spooltag.nfc

import android.nfc.Tag

interface DiscoveredTag {
    val uidMsbFirst: ByteArray
    val techs: List<String>
    fun open(): TagTransport?
}

fun Tag.asDiscoveredTag(): DiscoveredTag {
    val tag = this
    return object : DiscoveredTag {
        override val uidMsbFirst: ByteArray get() = tag.id.reversedArray()
        override val techs: List<String> = tag.techList.toList()
        override fun open(): TagTransport? = tag.toTransportOrNull()
    }
}

/** Delivery and listener registration run on the main thread. */
object TagDiscoveryBus {
    private var listener: ((DiscoveredTag) -> Boolean)? = null

    fun deliver(tag: DiscoveredTag): Boolean = listener?.invoke(tag) ?: false

    internal fun register(receiver: (DiscoveredTag) -> Boolean): () -> Unit {
        listener = receiver
        return { if (listener === receiver) listener = null }
    }
}
