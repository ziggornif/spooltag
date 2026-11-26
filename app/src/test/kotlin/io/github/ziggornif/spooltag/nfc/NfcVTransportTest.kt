package io.github.ziggornif.spooltag.nfc

import android.nfc.Tag
import android.os.Bundle
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class NfcVTransportTest {
    @Test fun unsupportedTag() {
        val factory = Tag::class.java.getMethod(
            "createMockTag", ByteArray::class.java, IntArray::class.java, Array<Bundle>::class.java,
            Long::class.javaPrimitiveType,
        )
        val nfcA = factory.invoke(null, ByteArray(4), intArrayOf(1), arrayOf(Bundle()), 0L) as Tag
        assertNull(nfcA.toTransportOrNull())
    }
}
