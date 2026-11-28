package io.github.ziggornif.spooltag.nfc

import io.github.ziggornif.spooltag.nfc.fake.FakeSlix2Tag
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class Iso15693Test {
    private val uid = FakeSlix2Tag().uidLsbFirst

    @Test fun setPasswordXor() {
        assertArrayEquals(
            byteArrayOf(0x22, 0xb3.toByte(), 4) + uid + byteArrayOf(2, 0x13, 0x36, 0x11, 0x30),
            Iso15693.setPassword(uid, byteArrayOf(1, 2, 3, 4), byteArrayOf(0x12, 0x34)),
        )
    }

    @Test fun uidOrder() {
        assertArrayEquals(
            byteArrayOf(0xe0.toByte(), 4, 1, 8, 0x66, 0x2f, 0x6f, 0xbc.toByte()),
            Iso15693.uidMsbFirst(uid),
        )
        assertArrayEquals(byteArrayOf(0x22, 0x2b) + uid, Iso15693.getSystemInfo(uid))
    }

    @Test fun systemInfoWithOptionalFieldsMissing() {
        assertEquals(
            SystemInfo(4, 80, null),
            Iso15693.parseSystemInfo(byteArrayOf(0, 4) + uid + byteArrayOf(79, 3)),
        )
    }
}
