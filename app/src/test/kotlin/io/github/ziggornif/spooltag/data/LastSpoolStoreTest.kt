package io.github.ziggornif.spooltag.data

import android.app.Application
import io.github.ziggornif.spooltag.nfc.fake.FakeSlix2Tag
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.nfc.ScanState
import io.github.ziggornif.spooltag.ui.nfc.TagOperation
import io.github.ziggornif.spooltag.ui.nfc.TagOperationViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LastSpoolStoreTest {
    @Test fun successfulReadAndAuxWritePersistTheLatestSpool() {
        val context = RuntimeEnvironment.getApplication()
        val spec = SpecConfig.bundled()
        val image = checkNotNull(javaClass.getResourceAsStream("/fake-tags/prusament-petg-prusa-orange.bin"))
            .use { it.readBytes() }
        val uid = "e00401086625da8e".hexToByteArray()
        val tag = FakeSlix2Tag(image, uidLsbFirst = uid.reversedArray())
        val store = LastSpoolStore(context)
        val result = TagOperationViewModel(TagOperation.READ, spec, lastSpoolStore = store).scan(tag)
            as ScanState.Success
        val read = checkNotNull(LastSpoolStore(context).spool.value)
        assertEquals("PETG Prusa Orange", read.materialName)
        assertEquals("Prusament", read.brand)
        assertEquals(uid.toHexString(), read.uidMsbHex)
        assertEquals(read.totalGrams, read.remainingGrams)
        assertTrue(read.readAtMillis > 0)

        val patch = Section(mapOf("consumed_weight" to FieldValue.Num(120.0)), emptyList(), emptyMap())
        val aux = TagOperationViewModel(TagOperation.AUX, spec, patch, uid, store, result.content)
        assertTrue(aux.scan(tag) is ScanState.Success)
        assertEquals(read.totalGrams!! - 120, checkNotNull(LastSpoolStore(context).spool.value?.remainingGrams), 0.0)
    }
}
