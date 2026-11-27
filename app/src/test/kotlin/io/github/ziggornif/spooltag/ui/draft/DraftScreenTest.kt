package io.github.ziggornif.spooltag.ui.draft

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w480dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DraftScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun editingShowsDeviationMarker() {
        val model = model("max_print_temperature" to FieldValue.IntV(220))
        showEditor(model)
        compose.onNodeWithText("Max (°C)").performTextReplacement("230")
        compose.onNodeWithText("Base OpenPrintTag : 220\u00a0°C").assertIsDisplayed()
        compose.onNodeWithText("Rétablir").performClick()
        compose.onNodeWithText("Base OpenPrintTag : 220\u00a0°C").assertDoesNotExist()
    }

    @Test fun pairHintSpansPairWithBaseRange() {
        showEditor(model(
            "min_print_temperature" to FieldValue.IntV(230),
            "max_print_temperature" to FieldValue.IntV(260),
        ))
        val min = compose.onNodeWithText("Min (°C)")
        val max = compose.onNodeWithText("Max (°C)")
        val hint = compose.onNodeWithText("Base OpenPrintTag : 230–260\u00a0°C")
        hint.assertDoesNotExist()
        max.performTextReplacement("270")
        hint.assertIsDisplayed()

        val hintBounds = hint.getUnclippedBoundsInRoot()
        val minBounds = min.getUnclippedBoundsInRoot()
        val maxBounds = max.getUnclippedBoundsInRoot()
        assertTrue(hintBounds.top >= maxOf(minBounds.bottom, maxBounds.bottom))
        assertTrue(hintBounds.left <= minBounds.left)
        assertTrue(hintBounds.right >= maxBounds.right)
        compose.onAllNodesWithText("Base OpenPrintTag", substring = true).assertCountEquals(1)
    }

    @Test fun pairErrorUsesShortCopy() {
        val model = model(
            "min_print_temperature" to FieldValue.IntV(220),
            "max_print_temperature" to FieldValue.IntV(245),
        )
        showEditor(model)
        val min = compose.onNodeWithText("Min (°C)")
        val max = compose.onNodeWithText("Max (°C)")
        val validate = compose.onNodeWithText("Valider")
        validate.assertIsEnabled()
        min.performTextReplacement("260")

        val error = compose.onNodeWithText("Le minimum doit être inférieur ou égal au maximum.")
        error.assertIsDisplayed()
        val hasError = SemanticsMatcher.keyIsDefined(SemanticsProperties.Error)
        min.assert(hasError)
        max.assert(hasError)
        assertTrue(error.getUnclippedBoundsInRoot().top >= min.getUnclippedBoundsInRoot().bottom)
        assertTrue(error.getUnclippedBoundsInRoot().top >= max.getUnclippedBoundsInRoot().bottom)
        validate.assertIsNotEnabled()
        compose.onNodeWithText("Buse : le min. dépasse le max.").assertIsDisplayed()

        max.performTextReplacement("265")
        validate.assertIsEnabled()
        error.assertDoesNotExist()

        min.performTextReplacement("260x")
        min.assert(hasError)
        max.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        min.assert(hasText("Valeur invalide"))
        validate.assertIsNotEnabled()
    }

    @Test fun emptyFieldsHiddenBehindAdd() {
        showEditor(model())
        val add = compose.onNodeWithText("+ Ajouter les températures caisson")
        add.assertIsDisplayed()
        compose.onNodeWithText("Min (°C)").assertDoesNotExist()
        compose.onNodeWithText("Max (°C)").assertDoesNotExist()
        add.performClick()
        compose.onNodeWithText("Min (°C)").assertIsDisplayed()
        compose.onNodeWithText("Max (°C)").assertIsDisplayed()
        add.assertDoesNotExist()
    }

    @Test fun sectionRowShowsModifiedCount() {
        val model = model(
            "min_print_temperature" to FieldValue.IntV(220),
            "max_print_temperature" to FieldValue.IntV(245),
        )
        model.set("min_print_temperature", FieldValue.IntV(225))
        model.set("max_print_temperature", FieldValue.IntV(250))
        show(model)
        val row = hasText("Températures") and hasText("2 valeurs modifiées")
        compose.onNode(hasScrollAction()).performScrollToNode(row)
        compose.onNode(row).assertIsDisplayed()
    }

    @Test fun fontScale13NoClipping() {
        val name = "PETG orange translucide haute vitesse pour grandes pièces"
        show(model("material_name" to FieldValue.Str(name)), fontScale = 1.3f)
        for (text in listOf(name, "Écrire sur un tag")) {
            val node = compose.onNodeWithText(text)
            node.assertIsDisplayed()
            val layouts = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertTrue(layouts.isNotEmpty())
            for (layout in layouts) {
                assertFalse("$text is clipped vertically", layout.didOverflowHeight)
                for (line in 0 until layout.lineCount) {
                    val lineWidth = layout.getLineRight(line) - layout.getLineLeft(line)
                    assertTrue(
                        "$text has a clipped line ($lineWidth > ${layout.size.width})",
                        lineWidth <= layout.size.width + 1,
                    )
                    assertFalse("$text is ellipsized", layout.isLineEllipsized(line))
                }
            }
        }
    }

    @Test fun reviewShowsRelationProblemAboveDisabledWrite() {
        val model = model(
            "min_print_temperature" to FieldValue.IntV(260),
            "max_print_temperature" to FieldValue.IntV(245),
        )
        show(model)
        val problem = compose.onNodeWithText("Température buse min (260) doit être ≤ Température buse max (245)")
        val write = compose.onNodeWithText("Écrire sur un tag")
        problem.assertIsDisplayed()
        write.assertIsNotEnabled()
        assertTrue(problem.getUnclippedBoundsInRoot().bottom <= write.getUnclippedBoundsInRoot().top)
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
        compose.onNodeWithContentDescription("Tag rempli à 100\u00a0%").assertIsDisplayed()
        compose.onNodeWithText("Trop de données pour le tag : retire des champs").assertIsDisplayed()
        compose.onNodeWithText("Écrire sur un tag").assertIsNotEnabled()
    }

    private fun model(vararg values: Pair<String, FieldValue>): DraftViewModel {
        val section = Section(mapOf("material_class" to FieldValue.EnumV(0), *values), emptyList(), emptyMap())
        return DraftViewModel(TagDraft(section, section), SpecConfig.bundled())
    }

    private fun show(model: DraftViewModel, fontScale: Float = 1f) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                SpoolTagTheme {
                    DraftScreen(model, onBack = {}, onEdit = { error("Unexpected edit") }) {
                        error("Unexpected write")
                    }
                }
            }
        }
    }

    private fun showEditor(model: DraftViewModel) {
        compose.setContent { SpoolTagTheme { SectionEditScreen(model, DraftSection.TEMPERATURES) {} } }
    }
}
