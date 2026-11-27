package io.github.ziggornif.spooltag.ui.library

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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

        val summary = "Prusament · 250–270 °C · 800 g"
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

        compose.onNode(hasText("PLA") and hasClickAction()).performClick()
        val (material, pkg) = compose.runOnIdle { checkNotNull(selected) }
        assertEquals("spooltag-generic-pla" to null, material to pkg)
        val draft = loadDraft(repository, SpecConfig.bundled(), material, pkg)
        assertEquals(draft.baseline, draft.current)
        assertTrue(draft.current.values.containsKey("material_type"))
    }
}
