package io.github.ziggornif.spooltag.ui.home

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w480dp-h800dp")
class HomeScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun homeShowsLogo() {
        compose.setContent { MaterialTheme { HomeScreen {} } }
        compose.onNodeWithContentDescription("spooltag").assertIsDisplayed()
    }
}
