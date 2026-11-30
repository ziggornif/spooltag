package io.github.ziggornif.spooltag.ui.home

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.ziggornif.spooltag.data.LastSpool
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "fr-rFR-w480dp-h800dp")
class HomeScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun homeShowsLogo() {
        compose.setContent { SpoolTagTheme { HomeScreen {} } }
        compose.onNodeWithContentDescription("SpoolTag").assertIsDisplayed()
    }

    @Test fun homeHeroUsesPhoneRingsIllustration() {
        compose.setContent { SpoolTagTheme { HomeScreen {} } }
        val insideHero = hasAnyAncestor(hasTestTag("homeScanHero"))
        compose.onNode(insideHero and hasTestTag("phoneRingsIllustration"), useUnmergedTree = true)
            .assertIsDisplayed()
        compose.onNode(insideHero and hasContentDescription("SpoolTag"), useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test fun homeShowsLastSpool() {
        val spool = LastSpool("PETG Prusa Orange", "Prusament", "ff6400ff", 195.0, 1022.0,
            System.currentTimeMillis(), "e00401086625da8e")
        var route: String? = null
        compose.setContent { SpoolTagTheme { HomeScreen(lastSpool = spool) { route = it } } }
        compose.onNodeWithText("Dernière bobine lue").assertIsDisplayed()
        compose.onNodeWithText("195\u00a0g restants").assertIsDisplayed()
        compose.onNodeWithText("PETG Prusa Orange").assertIsDisplayed().performClick()
        assertEquals("scan/read", route)
    }

    @Test fun homeHidesLastSpoolWhenNone() {
        compose.setContent { SpoolTagTheme { HomeScreen {} } }
        compose.onNodeWithText("Dernière bobine lue").assertDoesNotExist()
    }

    @Test fun homeSearchOpensLibraryWithQuery() {
        var route: String? = null
        compose.setContent { SpoolTagTheme { HomeScreen { route = it } } }
        compose.onNodeWithText("Rechercher un filament").performTextInput("PETG / Noir & café")
        compose.onNodeWithContentDescription("Ouvrir la bibliothèque").performClick()
        assertEquals("library?query=PETG%20%2F%20Noir%20%26%20caf%C3%A9", route)
    }
}
