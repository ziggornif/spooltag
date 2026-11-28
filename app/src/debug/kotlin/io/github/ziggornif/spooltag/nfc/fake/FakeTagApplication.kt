package io.github.ziggornif.spooltag.nfc.fake

import android.content.IntentFilter
import androidx.core.content.ContextCompat
import io.github.ziggornif.spooltag.SpooltagApplication
import io.github.ziggornif.spooltag.ui.nfc.NfcAvailability
import io.github.ziggornif.spooltag.ui.nfc.NfcReaderController

class FakeTagApplication : SpooltagApplication() {
    override fun onCreate() {
        FakeTags.fixtureBytes = { filename -> assets.open("fake-tags/$filename").use { it.readBytes() } }
        NfcReaderController.availabilityOverride = {
            NfcAvailability.ENABLED.takeIf { FakeTags.simulateNfcEnabled }
        }
        super.onCreate()
        // Android routes action-only broadcasts through runtime receivers.
        ContextCompat.registerReceiver(
            this,
            FakeTagReceiver(implicitOnly = true),
            IntentFilter(FakeTagReceiver.ACTION),
            "android.permission.DUMP",
            null,
            ContextCompat.RECEIVER_EXPORTED,
        )
    }
}
