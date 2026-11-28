package io.github.ziggornif.spooltag.nfc.fake

import io.github.ziggornif.spooltag.nfc.DiscoveredTag
import io.github.ziggornif.spooltag.nfc.TagTransport

class FakeDiscoveredTag internal constructor(
    private val uid: ByteArray,
    override val techs: List<String>,
    private val transport: FakeSlix2Tag?,
) : DiscoveredTag {
    override val uidMsbFirst: ByteArray get() = uid.copyOf()
    override fun open(): TagTransport? = transport
}
