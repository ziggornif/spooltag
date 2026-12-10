package io.github.ziggornif.spooltag.ui.tag

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "fr-rFR-w360dp-h720dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AuxEditScreenTest {
    @get:Rule val compose = createComposeRule()
    private val spec = SpecConfig.bundled()

    @Test fun weighingComputesRemainingAndConsumed() {
        var saved: Section? = null
        show(onSave = { saved = it })
        field("Poids sur la balance (g)").performTextInput("472")
        compose.onNodeWithText("195\u00a0g").assertIsDisplayed()
        compose.onNodeWithText("827\u00a0g").assertIsDisplayed()
        compose.onNodeWithText("Écrire sur le tag").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(mapOf("consumed_weight" to FieldValue.Num(827.0)), saved?.values)
        }
    }

    @Test fun weighingShowsFrenchTareWithBrand() {
        show()
        compose.onNodeWithText("Bobine vide Prusament : 277\u00a0g, lue sur le tag").assertIsDisplayed()
    }

    @Test fun weighingShowsFrenchTareWithoutBrand() {
        show(spoolWithBlankBrand())
        compose.onNodeWithText("Bobine vide : 277\u00a0g, lue sur le tag").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h720dp")
    fun weighingShowsEnglishTareWithBrand() {
        show()
        compose.onNodeWithText("Prusament empty spool: 277\u00a0g (read from the tag)").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h720dp")
    fun weighingShowsEnglishTareWithoutBrand() {
        show(spoolWithBlankBrand())
        compose.onNodeWithText("Empty spool: 277\u00a0g (read from the tag)").assertIsDisplayed()
    }

    @Test fun weighingWithoutEmptyWeightRequiresInput() {
        val content = realSpoolSession(spec).read()
        val record = checkNotNull(content.record)
        val main = record.readMain().section
        show(content.copy(record = record.withMain(main.copy(values = main.values - "empty_container_weight"))))

        field("Poids sur la balance (g)").performTextInput("472")
        compose.onNodeWithText("Saisis le poids de la bobine vide").assertIsDisplayed()
        compose.onNodeWithText("Écrire sur le tag").assertIsNotEnabled()
        compose.onNodeWithText("550\u00a0g").assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasText("Bobine vide", substring = true))
            .performTextInput("277")
        compose.onNodeWithText("195\u00a0g").assertIsDisplayed()
        compose.onNodeWithText("Écrire sur le tag").assertIsEnabled()
    }

    @Test fun negativeRemainingBlocksWrite() {
        show()
        field("Poids sur la balance (g)").performTextInput("200")
        compose.onNodeWithText("Le poids restant ne peut pas être négatif").assertIsDisplayed()
        compose.onNodeWithText("Écrire sur le tag").assertIsNotEnabled()
        field("Poids sur la balance (g)").performTextReplacement("1300")
        compose.onNodeWithText("Le poids restant dépasse le poids total").assertIsDisplayed()
        compose.onNodeWithText("Écrire sur le tag").assertIsNotEnabled()
    }

    @Test fun consumedWeightUsesActualFullWeightAndAcceptsEquality() {
        var saved: Section? = null
        show(onSave = { saved = it })
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText("Consommé"))
            .performClick()
        val consumed = field("Poids consommé (g)")
        val write = compose.onNodeWithText("Écrire sur le tag")
        consumed.performTextReplacement("-1")
        compose.onNodeWithText("Le poids consommé ne peut pas être négatif").assertIsDisplayed()
        write.assertIsNotEnabled()
        consumed.performTextReplacement("1022,1")
        compose.onNodeWithText("Le poids consommé dépasse le poids total").assertIsDisplayed()
        write.assertIsNotEnabled()
        consumed.performTextReplacement("1022")
        write.assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(mapOf("consumed_weight" to FieldValue.Num(1022.0)), saved?.values)
        }
    }

    @Test fun locationPasteUsesTheSpecByteLimitAndCounter() {
        var saved: Section? = null
        show(onSave = { saved = it })
        val location = field("Emplacement (facultatif)").performScrollTo()
        location.performTextReplacement("é".repeat(5))
        location.assertTextContains("é".repeat(4))
        location.assert(hasText("8/8"))
        compose.onNodeWithText("Écrire sur le tag").assertIsEnabled().performClick()
        assertEquals(FieldValue.Str("é".repeat(4)), saved?.values?.get("storage_location"))
    }

    @Test fun modeSwitchPreservesPendingWeight() {
        show()
        field("Poids sur la balance (g)").performTextInput("472")
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText("Restant")).performClick()
        field("Poids restant (g)").assertTextContains("195")
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText("Consommé")).performClick()
        field("Poids consommé (g)").assertTextContains("827")
    }

    @Test fun fontScale13NoClipping() {
        show(fontScale = 1.3f)
        field("Poids sur la balance (g)").performTextInput("472")
        compose.onNodeWithText("195\u00a0g").assertIsDisplayed()
        compose.onNodeWithText("827\u00a0g").assertIsDisplayed()
        compose.onNodeWithText("Écrire sur le tag").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("+ Ajouter la date et le prix d’achat").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Écrire sur le tag").assertIsDisplayed()
    }

    private fun spoolWithBlankBrand(): TagContent {
        val content = realSpoolSession(spec).read()
        val record = checkNotNull(content.record)
        val main = record.readMain().section
        val values = main.values + ("brand_name" to FieldValue.Str(" "))
        return content.copy(record = record.withMain(main.copy(values = values)))
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))

    private fun show(content: TagContent = realSpoolSession(spec).read(), fontScale: Float = 1f,
                     onSave: (Section) -> Unit = {}) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                SpoolTagTheme { AuxEditScreen(content, spec, onSave = onSave) }
            }
        }
    }
}
