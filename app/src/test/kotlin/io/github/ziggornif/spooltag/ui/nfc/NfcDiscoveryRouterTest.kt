package io.github.ziggornif.spooltag.ui.nfc

import org.junit.Assert.assertEquals
import org.junit.Test

class NfcDiscoveryRouterTest {
    @Test fun ignoresTagsUnlessScanRouteActive() {
        val router = NfcDiscoveryRouter<String>()
        val seen = mutableListOf<String>()
        router.dispatch("home")
        router.consumer = { seen += it }
        router.dispatch("scan")
        router.consumer = null
        router.dispatch("details")
        assertEquals(listOf("scan"), seen)
    }
}
