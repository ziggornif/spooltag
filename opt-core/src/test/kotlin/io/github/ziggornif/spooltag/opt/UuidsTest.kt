package io.github.ziggornif.spooltag.opt

import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class UuidsTest {
    @Test
    fun vector01() {
        val brand = Uuids.brand("Prusament")
        assertEquals(UUID.fromString("ae5ff34e-298e-50c9-8f77-92a97fb30b09"), brand)
        assertEquals(UUID.fromString("1aaca54a-431f-5601-adf5-85dd018f487f"), Uuids.material(brand, "PLA Prusa Galaxy Black"))
        assertEquals(UUID.fromString("6e0aece2-1daf-5f2a-ba20-697968ec7d14"), Uuids.pkg(brand, 8594173675001))
        assertEquals(UUID.fromString("bf63e92d-9ca5-53d7-9fab-ffdd0240c585"), Uuids.instance("e0040108662f6fbc".hexToByteArray()))
    }
}
