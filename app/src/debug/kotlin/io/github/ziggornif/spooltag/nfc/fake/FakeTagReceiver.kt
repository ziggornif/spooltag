package io.github.ziggornif.spooltag.nfc.fake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.ziggornif.spooltag.nfc.TagDiscoveryBus

class FakeTagReceiver(private val implicitOnly: Boolean = false) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        if (implicitOnly && (intent.component != null || intent.`package` != null)) return
        if (intent.hasExtra("nfc")) FakeTags.simulateNfcEnabled = intent.getBooleanExtra("nfc", false)
        val name = intent.getStringExtra("tag") ?: return
        if (intent.getBooleanExtra("reset", false)) FakeTags.reset(name)
        FakeTags.get(name)?.let(TagDiscoveryBus::deliver)
    }

    internal companion object {
        const val ACTION = "io.github.ziggornif.spooltag.debug.FAKE_TAG"
    }
}
