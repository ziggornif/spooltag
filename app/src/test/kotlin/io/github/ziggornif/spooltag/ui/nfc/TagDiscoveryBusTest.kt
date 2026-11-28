package io.github.ziggornif.spooltag.ui.nfc

import io.github.ziggornif.spooltag.nfc.DiscoveredTag
import io.github.ziggornif.spooltag.nfc.TagDiscoveryBus
import io.github.ziggornif.spooltag.nfc.fake.FakeTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagDiscoveryBusTest {
    @Test
    fun busDeliversOnlyWhenAScanScreenListens() {
        val tag = checkNotNull(FakeTags.get("ntag"))
        val router = NfcDiscoveryRouter<DiscoveredTag>()
        val seen = mutableListOf<DiscoveredTag>()
        assertFalse(TagDiscoveryBus.deliver(tag))
        val unregister = TagDiscoveryBus.register(router::dispatch)
        try {
            assertFalse(TagDiscoveryBus.deliver(tag))
            router.consumer = { seen += it }
            assertTrue(TagDiscoveryBus.deliver(tag))
            router.consumer = null
            assertFalse(TagDiscoveryBus.deliver(tag))
            assertEquals(listOf(tag), seen)
        } finally {
            unregister()
        }
        router.consumer = { seen += it }
        assertFalse(TagDiscoveryBus.deliver(tag))
    }
}
