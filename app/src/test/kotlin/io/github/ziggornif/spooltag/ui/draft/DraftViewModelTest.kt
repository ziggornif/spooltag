package io.github.ziggornif.spooltag.ui.draft

import android.app.Application
import io.github.ziggornif.spooltag.data.SnapshotFixture
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "fr-rFR")
class DraftViewModelTest : SnapshotFixture() {
    @Test fun invalidFieldBlocksWriteUntilReset() {
        val spec = SpecConfig.bundled()
        val initial = loadDraft(repository, spec, ASA, repository.packages(ASA).single().slug)
        val model = DraftViewModel(initial, spec)
        assertTrue(model.review.value.canWrite)
        model.editText("material_name", "a".repeat(100), Locale.FRANCE)
        assertFalse(model.review.value.canWrite)
        assertNull(model.review.value.size)
        assertEquals(setOf("material_name"), model.review.value.fieldErrors.keys)
        model.reset(DraftSection.IDENTITE)
        assertEquals(initial, model.draft.value)
        assertTrue(model.review.value.canWrite)
    }

    @Test fun relationProblemsUseFrenchLabels() {
        val spec = SpecConfig.bundled()
        val model = DraftViewModel(loadDraft(repository, spec, ASA, null), spec)
        model.set("max_print_temperature", FieldValue.IntV(210))
        assertFalse(model.review.value.canWrite)
        assertTrue("Température buse min (250) doit être ≤ Température buse max (210)" in model.review.value.issues.map { it.message.asString(RuntimeEnvironment.getApplication()) })
    }
}
