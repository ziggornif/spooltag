package io.github.ziggornif.spooltag.ui.theme

import android.app.Application
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ThemeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tokenContrast() {
        val themes = mapOf("dark" to (DarkScheme to DarkColors), "light" to (LightScheme to LightColors))
        for ((theme, palette) in themes) {
            val (scheme, extras) = palette
            val surfaces = mapOf(
                "background" to scheme.background,
                "surface" to scheme.surface,
                "surfaceVariant" to scheme.surfaceVariant,
            )
            val secondaryText = mapOf(
                "onSurfaceVariant" to scheme.onSurfaceVariant,
                "accentText" to extras.accentText,
                "error" to scheme.error,
            )
            assertContrast("$theme onBackground/background", scheme.onBackground, scheme.background)
            assertContrast("$theme onSurface/surface", scheme.onSurface, scheme.surface)
            assertContrast("$theme onSurface/surfaceVariant", scheme.onSurface, scheme.surfaceVariant)
            assertContrast("$theme onPrimary/primary", scheme.onPrimary, scheme.primary)
            for ((surfaceName, surface) in surfaces) {
                for ((textName, text) in secondaryText) {
                    assertContrast("$theme $textName/$surfaceName", text, surface)
                }
            }
            // WCAG 1.4.3 exempts inactive controls. Their specified ratios are 3.91 and 3.18.
        }
    }

    @Test fun followsSystemTheme() {
        val nightMode = mutableStateOf(Configuration.UI_MODE_NIGHT_NO)
        var background = Color.Unspecified
        var accent = Color.Unspecified
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current)
            configuration.uiMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightMode.value
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                SpoolTagTheme {
                    val scheme = MaterialTheme.colorScheme
                    val extras = SpoolTagTheme.colors
                    SideEffect {
                        background = scheme.background
                        accent = extras.accentText
                    }
                    Box {}
                }
            }
        }
        compose.runOnIdle {
            assertEquals(LightScheme.background, background)
            assertEquals(LightColors.accentText, accent)
            nightMode.value = Configuration.UI_MODE_NIGHT_YES
        }
        compose.runOnIdle {
            assertEquals(DarkScheme.background, background)
            assertEquals(DarkColors.accentText, accent)
        }
    }

    private fun assertContrast(label: String, text: Color, background: Color) {
        val first = luminance(text)
        val second = luminance(background)
        val ratio = (maxOf(first, second) + 0.05) / (minOf(first, second) + 0.05)
        assertTrue("$label has a contrast ratio of $ratio", ratio >= 4.5)
    }

    private fun luminance(color: Color): Double {
        fun linear(channel: Float): Double {
            val value = channel.toDouble()
            return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }
}
