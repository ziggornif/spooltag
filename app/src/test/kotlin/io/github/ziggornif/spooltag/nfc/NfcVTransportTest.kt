package io.github.ziggornif.spooltag.nfc

import android.nfc.Tag
import android.os.Bundle
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class NfcVTransportTest {
    @Test fun unsupportedTag() {
        assertNull(mockNfcATag(ByteArray(4)).toTransportOrNull())
    }

    @Test fun discoveredTagWrapsUnsupportedTechAsNull() {
        val tag = mockNfcATag(byteArrayOf(1, 2, 3, 4)).asDiscoveredTag()
        assertNull(tag.open())
        assertEquals(listOf("android.nfc.tech.NfcA"), tag.techs)
        assertArrayEquals(byteArrayOf(4, 3, 2, 1), tag.uidMsbFirst)
    }

    private fun mockNfcATag(uid: ByteArray): Tag {
        val factory = Tag::class.java.getMethod(
            "createMockTag", ByteArray::class.java, IntArray::class.java, Array<Bundle>::class.java,
            Long::class.javaPrimitiveType,
        )
        return factory.invoke(null, uid, intArrayOf(1), arrayOf(Bundle()), 0L) as Tag
    }
}
