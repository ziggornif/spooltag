package io.github.ziggornif.spooltag.ui.nfc

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.ziggornif.spooltag.nfc.WriteProgress
import io.github.ziggornif.spooltag.nfc.WriteProgress.Phase
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScanScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun scanScreenShowsBlockCount() {
        val progress = mutableStateOf(WriteProgress(Phase.Writing, 3, 8))
        compose.setContent { SpoolTagTheme { ScanWriteSteps(progress.value, completed = false) } }

        compose.onNodeWithText("Tag détecté · NFC-V").assertIsDisplayed()
        compose.onNodeWithText("Écriture · 3 blocs sur 8").assertIsDisplayed()
        compose.onNodeWithText("Vérification").assertIsDisplayed()

        compose.runOnIdle { progress.value = WriteProgress(Phase.Verifying, 8, 8) }
        compose.onNodeWithText("Écriture · 8 blocs sur 8").assertIsDisplayed()
    }
}
