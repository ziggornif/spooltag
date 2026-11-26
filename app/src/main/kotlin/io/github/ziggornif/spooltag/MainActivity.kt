package io.github.ziggornif.spooltag

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.ziggornif.spooltag.ui.SpooltagApp
import io.github.ziggornif.spooltag.ui.nfc.NfcReaderController

class MainActivity : ComponentActivity() {
    private var detachReader: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val reader = NfcReaderController(this)
        detachReader = reader.attach()
        setContent { SpooltagApp(reader) }
    }

    override fun onDestroy() {
        detachReader?.invoke()
        super.onDestroy()
    }
}
