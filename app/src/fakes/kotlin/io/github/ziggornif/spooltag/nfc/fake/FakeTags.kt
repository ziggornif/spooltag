package io.github.ziggornif.spooltag.nfc.fake

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.ziggornif.spooltag.nfc.TagSession
import io.github.ziggornif.spooltag.opt.container.OptRecord
import io.github.ziggornif.spooltag.opt.spec.SpecConfig

object FakeTags {
    var simulateNfcEnabled by mutableStateOf(false)

    private const val PRUSAMENT_IMAGE = "prusament-petg-prusa-orange.bin"
    private data class Fixture(val uid: String, val image: String?)

    private val fixtures = mapOf(
        "prusament" to Fixture("E00401086625DA8E", PRUSAMENT_IMAGE),
        "blank" to Fixture("E004010812345678", "blank.bin"),
        "protected" to Fixture("E004010812345679", "protected.bin"),
        "locked" to Fixture("E00401081234567A", "locked.bin"),
        "ntag" to Fixture("04123456", null),
        "flaky" to Fixture("E00401081234567B", PRUSAMENT_IMAGE),
    )
    val names: List<String> = fixtures.keys.toList()
    private val tags = mutableMapOf<String, FakeDiscoveredTag>()
    private val config by lazy { SpecConfig.bundled() }
    internal var fixtureBytes: (String) -> ByteArray = { filename ->
        checkNotNull(FakeTags::class.java.getResourceAsStream("/fake-tags/$filename")).use { it.readBytes() }
    }

    @Synchronized
    fun get(name: String): FakeDiscoveredTag? {
        val fixture = fixtures[name] ?: return null
        return tags.getOrPut(name) { create(name, fixture) }
    }

    @Synchronized
    fun reset(name: String) {
        val tag = tags.remove(name) ?: return
        TagSession.discardPending(tag.uidMsbFirst)
    }

    private fun create(name: String, fixture: Fixture): FakeDiscoveredTag {
        val uid = fixture.uid.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val filename = fixture.image
            ?: return FakeDiscoveredTag(uid, listOf("NfcA", "MifareUltralight"), null)
        val image = fixtureBytes(filename)
        val aux = when (name) {
            "protected", "locked" -> checkNotNull(OptRecord.parse(image, config).aux)
            else -> null
        }
        val lockedBlocks = if (name == "locked") {
            (image.indices step 4).filter { offset ->
                val region = checkNotNull(aux)
                offset < region.absoluteOffset || offset + 4 > region.absoluteOffset + region.size
            }.map { it / 4 }.toSet()
        } else {
            emptySet()
        }
        val simulator = FakeSlix2Tag(
            memory = image,
            lockedBlocks = lockedBlocks,
            protectedBoundary = if (name == "protected") checkNotNull(aux).absoluteOffset / 4 else 0,
            uidLsbFirst = uid.reversedArray(),
            loseOnceAfterChangedWrites = if (name == "flaky") 3 else null,
        )
        return FakeDiscoveredTag(uid, listOf("NfcV"), simulator)
    }
}
