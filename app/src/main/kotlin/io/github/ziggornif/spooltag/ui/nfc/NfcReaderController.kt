package io.github.ziggornif.spooltag.ui.nfc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.nfc.DiscoveredTag
import io.github.ziggornif.spooltag.nfc.TagDiscoveryBus
import io.github.ziggornif.spooltag.nfc.asDiscoveredTag

internal class NfcDiscoveryRouter<T> {
    var consumer: ((T) -> Unit)? = null
    fun dispatch(tag: T): Boolean {
        val receiver = consumer ?: return false
        receiver(tag)
        return true
    }
}

internal enum class NfcAvailability { ENABLED, OFF, UNAVAILABLE }

internal class NfcReaderController(private val activity: ComponentActivity) {
    private val adapter = NfcAdapter.getDefaultAdapter(activity)
    val router = NfcDiscoveryRouter<DiscoveredTag>()
    private var hardwareAvailability by mutableStateOf(readAvailability())
    val availability: NfcAvailability
        get() = availabilityOverride?.invoke() ?: hardwareAvailability

    companion object {
        internal var availabilityOverride: (() -> NfcAvailability?)? = null
    }
    private var token: Any? = null

    private fun readAvailability() = when {
        adapter == null -> NfcAvailability.UNAVAILABLE
        adapter.isEnabled -> NfcAvailability.ENABLED
        else -> NfcAvailability.OFF
    }

    private fun reconcile() {
        hardwareAvailability = readAvailability()
        val shouldEnable = hardwareAvailability == NfcAvailability.ENABLED &&
            activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        if (!shouldEnable) {
            disable()
        } else if (token == null) {
            val generation = Any()
            token = generation
            adapter?.enableReaderMode(activity, { tag ->
                activity.runOnUiThread {
                    if (token === generation) router.dispatch(tag.asDiscoveredTag())
                }
            }, NfcAdapter.FLAG_READER_NFC_V or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or
                NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS, null)
        }
    }

    private fun disable() {
        if (token == null) return
        token = null
        adapter?.disableReaderMode(activity)
    }

    fun attach(): () -> Unit {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = reconcile()
        }
        var unregisterDiscovery: (() -> Unit)? = null
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    unregisterDiscovery = TagDiscoveryBus.register(router::dispatch)
                    reconcile()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    unregisterDiscovery?.invoke()
                    unregisterDiscovery = null
                    disable()
                }
                else -> Unit
            }
        }
        ContextCompat.registerReceiver(activity, receiver, IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED)
        activity.lifecycle.addObserver(observer)
        return {
            unregisterDiscovery?.invoke()
            activity.lifecycle.removeObserver(observer)
            activity.unregisterReceiver(receiver)
            disable()
        }
    }
}

@Composable
internal fun NfcReaderController.ReceiveTags(active: Boolean, onTag: (DiscoveredTag) -> Unit) {
    val latest by rememberUpdatedState(onTag)
    DisposableEffect(this, active) {
        val receiver: (DiscoveredTag) -> Unit = { latest(it) }
        if (active) router.consumer = receiver
        onDispose {
            if (router.consumer === receiver) router.consumer = null
        }
    }
}

@Composable
internal fun NfcAvailabilityBanner(availability: NfcAvailability) {
    val context = LocalContext.current
    when (availability) {
        NfcAvailability.ENABLED -> Unit
        NfcAvailability.UNAVAILABLE -> Text(stringResource(R.string.scan_nfc_unavailable))
        NfcAvailability.OFF -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.scan_nfc_off), Modifier.weight(1f))
            TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }) {
                Text(stringResource(R.string.scan_nfc_settings))
            }
        }
    }
}
