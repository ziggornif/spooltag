package io.github.ziggornif.spooltag.ui.draft

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w480dp-h800dp")
class DraftScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun editingShowsDeviationMarker() {
        val model = model("max_print_temperature" to FieldValue.IntV(220))
        show(model)
        compose.onAllNodesWithText("Modifier")[1].performClick()
        compose.onNodeWithText("Température buse max (°C)").performTextReplacement("230")
        compose.onNodeWithContentDescription("Modifié").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Base : 220 °C").assertIsDisplayed()
    }

    @Test fun oversizedDisablesWrite() {
        val model = model(
            "material_name" to FieldValue.Str("A".repeat(63)),
            "brand_name" to FieldValue.Str("B".repeat(31)),
            "brand_specific_material_id" to FieldValue.Str("C".repeat(16)),
            "brand_specific_package_id" to FieldValue.Str("D".repeat(16)),
            "brand_specific_instance_id" to FieldValue.Str("E".repeat(16)),
            "tags" to FieldValue.EnumArr((0..15).toList()),
            "primary_color_lab" to FieldValue.Lab(40.0, 20.0, -20.0),
            "primary_color_ral" to FieldValue.Str("9005"),
            "min_print_temperature" to FieldValue.IntV(190),
            "max_print_temperature" to FieldValue.IntV(220),
            "min_bed_temperature" to FieldValue.IntV(50),
            "max_bed_temperature" to FieldValue.IntV(60),
        )
        for (index in 0..4) {
            model.set("secondary_color_$index", FieldValue.Rgba(byteArrayOf(1, 2, 3, -1)))
        }
        val size = checkNotNull(model.review.value.size)
        assertTrue(size > MAIN_REGION_SIZE)
        show(model)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Écrire sur un tag"))
        compose.onNodeWithText("$size / 206 o").assertIsDisplayed()
        compose.onNodeWithText("Trop de données pour le tag : retire des champs").assertIsDisplayed()
        compose.onNodeWithText("Écrire sur un tag").assertIsNotEnabled()
    }

    private fun model(vararg values: Pair<String, FieldValue>): DraftViewModel {
        val section = Section(mapOf("material_class" to FieldValue.EnumV(0), *values), emptyList(), emptyMap())
        return DraftViewModel(TagDraft(section, section), SpecConfig.bundled())
    }

    private fun show(model: DraftViewModel) {
        compose.setContent { MaterialTheme { DraftScreen(model) { error("Unexpected write") } } }
    }
}
