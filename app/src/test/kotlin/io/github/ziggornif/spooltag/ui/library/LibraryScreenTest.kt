package io.github.ziggornif.spooltag.ui.library

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithTag
import io.github.ziggornif.spooltag.data.SnapshotFixture
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.draft.loadDraft
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w480dp-h800dp")
class LibraryScreenTest : SnapshotFixture() {
    @get:Rule val compose = createComposeRule()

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
