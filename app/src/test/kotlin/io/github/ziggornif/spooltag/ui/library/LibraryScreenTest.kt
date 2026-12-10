package io.github.ziggornif.spooltag.ui.library

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.ziggornif.spooltag.data.MaterialRow
import io.github.ziggornif.spooltag.data.PackageRow
import io.github.ziggornif.spooltag.data.SnapshotFixture
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.draftTemplateLabel
import io.github.ziggornif.spooltag.ui.draft.loadDraft
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "fr-rFR-w480dp-h800dp")
class LibraryScreenTest : SnapshotFixture() {
    @get:Rule val compose = createComposeRule()

    @Test fun absPlusMatchIsVisibleAtTheTopOfCappedResults() {
        holder.addSearchMaterials(
            List(100) { SearchMaterial("pc-abs-$it", "A PC-ABS $it", "ABS", "PC-ABS") } +
                SearchMaterial("abs-plus", "Z ABS+ Black", "ABS", "ABS+"),
        )
        val model = LibraryViewModel(repository, Dispatchers.Unconfined, initialQuery = "abs+")
        var selected: String? = null
        compose.setContent {
            SpoolTagTheme { LibraryScreen(model, onBack = {}) { slug, _ -> selected = slug } }
        }

        compose.waitUntil(5_000) { !model.state.value.loading }
        assertEquals("abs-plus", model.state.value.materials.first().slug)
        assertTrue(model.state.value.hasMoreResults)
        compose.onNodeWithText("Z ABS+ Black").assertIsDisplayed().performClick()
        assertEquals("abs-plus", compose.runOnIdle { selected })
    }

    @Test
    @Config(qualifiers = "en-rUS-w480dp-h800dp")
    fun genericNamesShowEnglishOnAnExistingSnapshot() {
        val model = LibraryViewModel(repository, Dispatchers.Unconfined, initialQuery = "generic pla")
        compose.setContent { SpoolTagTheme { LibraryScreen(model, onBack = {}) { _, _ -> } } }

        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Generic PLA")).fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText("Generic PLA").assertIsDisplayed()
        compose.onNode(hasText("Generic") and hasClickAction()).assertIsDisplayed()

        val draft = loadDraft(repository, SpecConfig.bundled(), "spooltag-generic-pla", null)
        val resources = RuntimeEnvironment.getApplication().resources
        assertEquals("Generic PLA", resources.draftTemplateLabel(draft, "material_name"))
        assertEquals("Generic", resources.draftTemplateLabel(draft, "brand_name"))
        assertEquals(FieldValue.Str("PLA générique"), draft.current.values["material_name"])
        assertEquals(null, resources.draftTemplateLabel(
            draft.set("material_name", FieldValue.Str("My PLA")), "material_name",
        ))
    }

    @Test fun packageLabelsShowEmptyWeight() {
        val material = MaterialRow(
            "orange", null, "prusament", "PETG Prusa Orange", "FFF", "PETG", null, null,
            """{"filament_diameter":1.75}""",
        )
        fun spool(slug: String, weight: Int, emptyWeight: Int) = PackageRow(
            slug, null, material.slug, 123,
            """{"nominal_netto_full_weight":$weight,"container_outer_diameter":200,"empty_container_weight":$emptyWeight}""",
        )
        val old = spool("old", 1000, 186)
        val newer = spool("new", 1000, 277)
        val smaller = spool("small", 500, 186)
        val duplicate = newer.copy(slug = "duplicate", gtin = 456)
        val options = packageOptions(PackageChoice(material, listOf(old, newer, duplicate, smaller)), Locale.FRANCE, RuntimeEnvironment.getApplication().resources)
        assertEquals(listOf(smaller, newer, old), options.map { it.pkg })
        assertEquals(
            listOf(
                "500\u00a0g · 1,75\u00a0mm · Bobine Ø 200\u00a0mm · vide 186\u00a0g",
                "1\u202f000\u00a0g · 1,75\u00a0mm · Bobine Ø 200\u00a0mm · vide 277\u00a0g",
                "1\u202f000\u00a0g · 1,75\u00a0mm · Bobine Ø 200\u00a0mm · vide 186\u00a0g",
            ),
            options.map { it.label },
        )
    }

    @Test fun resultShowsTemperatureRange() {
        val model = LibraryViewModel(repository, Dispatchers.Unconfined, initialQuery = "Prusament ASA Jet Black")
        compose.setContent { SpoolTagTheme { LibraryScreen(model, onBack = {}) { _, _ -> } } }

        val summary = "Prusament · 250–270\u00a0°C · 800\u00a0g"
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(summary)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(summary).assertIsDisplayed()
    }

    @Test fun genericChipOpensGenericDraft() {
        val model = LibraryViewModel(repository, Dispatchers.Unconfined, initialQuery = "Prusament ASA Jet Black")
        var selected: Pair<String, String?>? = null
        compose.setContent {
            SpoolTagTheme {
                LibraryScreen(model, onBack = {}) { material, pkg -> selected = material to pkg }
            }
        }

        compose.onNodeWithTag("library-results").performScrollToNode(hasText("Pas dans la liste ?"))
        compose.onNode(hasText("PLA") and hasClickAction()).performClick()
        val (material, pkg) = compose.runOnIdle { checkNotNull(selected) }
        assertEquals("spooltag-generic-pla" to null, material to pkg)
        val draft = loadDraft(repository, SpecConfig.bundled(), material, pkg)
        assertEquals(draft.baseline, draft.current)
        assertTrue(draft.current.values.containsKey("material_type"))
    }

    @Test fun emptyQueryShowsHintAndGenerics() {
        val model = LibraryViewModel(repository, Dispatchers.Unconfined)
        var selected: String? = null
        compose.setContent { SpoolTagTheme { LibraryScreen(model, onBack = {}) { slug, _ -> selected = slug } } }

        val hint = "Tape une marque, un matériau ou une couleur"
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(hint)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(hint).assertIsDisplayed()
        compose.onNodeWithText("Toutes les marques", substring = true).assertIsDisplayed()
        val materials = model.state.value.materials
        assertTrue(materials.all { it.brandSlug == "spooltag-generic" })
        val pla = materials.single { it.type == "PLA" }
        compose.onNodeWithTag("library-results").performScrollToNode(hasText(pla.displayName))
        compose.onNode(hasText(pla.displayName) and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(pla.slug, compose.runOnIdle { selected })
    }

    @Test fun notInListBlockScrollsWithResults() {
        val model = LibraryViewModel(repository, Dispatchers.Unconfined, initialQuery = "Générique")
        compose.setContent { SpoolTagTheme { LibraryScreen(model, onBack = {}) { _, _ -> } } }

        val results = compose.onNodeWithTag("library-results")
        compose.waitUntil(5_000) { model.state.value.materials.size > 10 }
        val footer = "Pas dans la liste ?"
        compose.onNodeWithText(footer).assertDoesNotExist()
        results.performScrollToNode(hasText(footer))
        compose.onNodeWithText(footer).assertIsDisplayed()
    }
}
