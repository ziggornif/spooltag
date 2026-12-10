package io.github.ziggornif.spooltag.ui.draft

import android.app.Application
import io.github.ziggornif.spooltag.data.DraftMapper
import io.github.ziggornif.spooltag.data.SnapshotFixture
import io.github.ziggornif.spooltag.draft.DraftProblem
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.draft.TagDraft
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
    @Test fun colorInputFiltersPasteAndRetainsLengthValidation() {
        val spec = SpecConfig.bundled()
        val model = DraftViewModel(loadDraft(repository, spec, ASA, null), spec)
        val field = "primary_color"

        model.editText(field, "#FF8000AA11", Locale.FRANCE)
        assertEquals("#FF8000AA", model.review.value.inputs[field])
        assertEquals(FieldValue.Rgba("ff8000aa".hexToByteArray()), model.draft.value.current.values[field])
        model.editText(field, "#FF8000AAzz", Locale.FRANCE)
        assertEquals("#FF8000AA", model.review.value.inputs[field])
        model.editText(field, "zz", Locale.FRANCE)
        assertEquals("", model.review.value.inputs[field])
        assertFalse(field in model.review.value.fieldErrors)

        for (length in listOf(1, 2, 3, 4, 5, 6, 7, 8)) {
            model.editText(field, "a".repeat(length), Locale.FRANCE)
            assertEquals(length in listOf(6, 8), model.review.value.canWrite)
        }
    }

    @Test fun allSnapshotMaterialsAndPackagesPassDraftBounds() {
        val spec = SpecConfig.bundled()
        val materials = repository.materials(null, "", limit = Int.MAX_VALUE)
        val brands = repository.brands("").associateBy { it.slug }
        assertTrue(materials.isNotEmpty())
        val packages = materials.associate { it.slug to repository.packages(it.slug) }
        assertTrue(packages.values.any { it.isNotEmpty() })
        for (material in materials) {
            for (pkg in listOf(null) + packages.getValue(material.slug)) {
                val section = DraftMapper.toSection(material, pkg, brands.getValue(material.brandSlug).name, spec)
                val errors = TagDraft(section, section).problems(spec).filter {
                    it is DraftProblem.OutsideBounds || it == DraftProblem.OutsideLabBounds
                }
                assertTrue("${material.slug} / ${pkg?.slug}: $errors", errors.isEmpty())
            }
        }
    }

    @Test fun materialNamePasteStopsAtTheLastWholeUtf8Character() {
        val spec = SpecConfig.bundled()
        val model = DraftViewModel(loadDraft(repository, spec, ASA, null), spec)
        val field = "material_name"

        model.editText(field, "é".repeat(32), Locale.FRANCE)
        val expected = "é".repeat(31)
        assertEquals(62, expected.encodeToByteArray().size)
        assertEquals(expected, model.review.value.inputs[field])
        assertEquals(FieldValue.Str(expected), model.draft.value.current.values[field])
        assertFalse(field in model.review.value.fieldErrors)

        val prefix = "A".repeat(60)
        model.editText(field, prefix + "😀B", Locale.FRANCE)
        assertEquals(prefix, model.review.value.inputs[field])
    }

    @Test fun gtinPasteKeepsOnlyTheFirstFourteenDigits() {
        val spec = SpecConfig.bundled()
        val model = DraftViewModel(loadDraft(repository, spec, ASA, null), spec)
        val field = "gtin"

        model.editText(field, "X1234abc567890123456", Locale.FRANCE)
        assertEquals("12345678901234", model.review.value.inputs[field])
        assertEquals(FieldValue.IntV(12345678901234), model.draft.value.current.values[field])
        assertTrue(model.review.value.canWrite)
    }

    @Test fun invalidFieldBlocksWriteUntilReset() {
        val spec = SpecConfig.bundled()
        val initial = loadDraft(repository, spec, ASA, repository.packages(ASA).single().slug)
        val model = DraftViewModel(initial, spec)
        assertTrue(model.review.value.canWrite)
        model.set("material_name", FieldValue.Str("a".repeat(100)))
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
