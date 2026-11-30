package io.github.ziggornif.spooltag.ui.tag

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.ziggornif.spooltag.nfc.fake.FakeSlix2Tag
import io.github.ziggornif.spooltag.nfc.Protection
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.nfc.TagSession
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
@Config(sdk = [35], application = Application::class, qualifiers = "fr-rFR-w480dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TagDetailsScreenTest {
    @get:Rule val compose = createComposeRule()
    private val spec = SpecConfig.bundled()

    @Test fun scannedPrusamentShowsOrangeSwatch() {
        show(realSpoolSession(spec).read())

        val pixels = compose.onNodeWithTag("tag-primary-swatch").captureToImage().toPixelMap()
        assertEquals(Color(0xFFEB5405), pixels[pixels.width / 2, pixels.height / 2])
    }

    @Test fun emptyListFieldHidden() {
        val content = realSpoolSession(spec).read()
        val values = checkNotNull(content.record).readMain().section.values
        assertEquals(FieldValue.EnumArr(emptyList()), values["tags"])

        show(content)
        compose.onNodeWithText("Toutes les données du tag").performScrollTo().performClick()
        compose.onNodeWithText("Nom du matériau · PETG Prusa Orange").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Propriétés", substring = true).assertDoesNotExist()
    }

    @Test fun lengthEstimateFromTagLengths() {
        val session = realSpoolSession(spec)
        session.updateAux(Section(mapOf("consumed_weight" to FieldValue.Num(827.0)), emptyList(), emptyMap()))
        show(session.read())

        compose.onNodeWithText("195\u00a0g").assertIsDisplayed()
        compose.onNodeWithText("restants sur 1\u202f022\u00a0g").assertIsDisplayed()
        compose.onNodeWithText("Environ 64\u00a0m de filament").assertIsDisplayed()
    }

    @Test fun lengthEstimateFallsBackToDensityAndDiameter() {
        val values = mapOf("density" to FieldValue.Num(1.25), "filament_diameter" to FieldValue.Num(2.0))
        assertEquals(25L, estimatedMeters(values, 100.0))
        assertEquals(null, estimatedMeters(emptyMap(), 100.0))
    }

    @Test fun protectionBadgeLabels() {
        val content = realSpoolSession(spec).read()
        val protection = androidx.compose.runtime.mutableStateOf(Protection.NONE)
        compose.setContent {
            SpoolTagTheme {
                TagDetailsScreen(content.copy(protection = protection.value), spec, onAux = {}, onReuse = {})
            }
        }
        compose.onNodeWithText("Réutilisable").assertIsDisplayed()
        compose.onNodeWithText("Réutiliser pour un autre filament").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { protection.value = Protection.PROTECT_PAGE_UNLOCKABLE }
        compose.onNodeWithText("Protégé par mot de passe").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Réutiliser pour un autre filament").assertExists()
        compose.runOnIdle { protection.value = Protection.IRREVERSIBLE }
        compose.onNodeWithText("Verrouillé").assertIsDisplayed()
        compose.onNodeWithText("Réutiliser pour un autre filament").assertDoesNotExist()
    }

    private fun show(content: TagContent) {
        compose.setContent { SpoolTagTheme { TagDetailsScreen(content, spec, onAux = {}, onReuse = {}) } }
    }
}

internal fun realSpoolSession(spec: SpecConfig): TagSession {
    val image = checkNotNull(TagDetailsScreenTest::class.java
        .getResourceAsStream("/fake-tags/prusament-petg-prusa-orange.bin")).use { it.readBytes() }
    return TagSession(FakeSlix2Tag(image), spec)
}
