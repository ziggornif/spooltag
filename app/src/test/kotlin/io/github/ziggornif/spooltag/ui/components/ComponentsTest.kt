package io.github.ziggornif.spooltag.ui.components

import android.app.Application
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.ui.theme.DarkColors
import io.github.ziggornif.spooltag.ui.theme.DarkScheme
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "fr-rFR")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComponentsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun swatchAlwaysHasRing() {
        val filament = Color(0xFF24292A)
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current)
            configuration.uiMode = Configuration.UI_MODE_NIGHT_YES
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                SpoolTagTheme {
                    Row {
                        Box(Modifier.testTag("filled").background(MaterialTheme.colorScheme.surface)) {
                            SpoolSwatch(filament, 40.dp)
                        }
                        Box(Modifier.testTag("empty").background(MaterialTheme.colorScheme.surface)) {
                            SpoolSwatch(null, 40.dp)
                        }
                    }
                }
            }
        }
        for ((tag, fill) in mapOf("filled" to filament, "empty" to DarkScheme.surface)) {
            val pixels = compose.onNodeWithTag(tag).captureToImage().toPixelMap()
            val center = pixels.height / 2
            assertColor(fill, pixels[pixels.width / 2, center])
            assertColor(DarkColors.swatchRing.compositeOver(fill), pixels[1, center])
        }
    }

    @Test fun fillMeterLabelIsPercent() {
        compose.setContent { SpoolTagTheme { FillMeter(158, 206) } }
        compose.onNodeWithText("Tag rempli à 77\u00a0%").assertIsDisplayed()
        compose.onNodeWithContentDescription("158 octets sur 206").assertIsDisplayed()
        compose.onNodeWithText("158", substring = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun fillMeterLabelUsesEnglishPercentSpacing() {
        compose.setContent { SpoolTagTheme { FillMeter(158, 206) } }
        compose.onNodeWithText("Tag 77% full").assertIsDisplayed()
    }

    @Test fun noProgressBarHasStopIndicator() {
        var track = Color.Unspecified
        var indicator = Color.Unspecified
        compose.setContent {
            SpoolTagTheme {
                track = MaterialTheme.colorScheme.surfaceVariant
                indicator = MaterialTheme.colorScheme.primary
                ProgressBar(progress = { 0.25f }, modifier = Modifier.testTag("progress"))
            }
        }
        val pixels = compose.onNodeWithTag("progress").captureToImage().toPixelMap()
        val center = pixels.height / 2
        assertColor(indicator, pixels[pixels.width / 8, center])
        for (x in pixels.width * 3 / 4 until pixels.width - 2) {
            assertColor(track, pixels[x, center])
        }
    }

    @Test fun statTileSemantics() {
        compose.setContent { SpoolTagTheme { StatTile("Poids restant", "560\u00a0g") } }
        compose.onNodeWithText("Poids restant").assertTextEquals("Poids restant", "560\u00a0g")
    }

    private fun assertColor(expected: Color, actual: Color) {
        assertEquals("red", expected.red, actual.red, 0.02f)
        assertEquals("green", expected.green, actual.green, 0.02f)
        assertEquals("blue", expected.blue, actual.blue, 0.02f)
    }
}
