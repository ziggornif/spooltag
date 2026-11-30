package io.github.ziggornif.spooltag.ui.nfc

import android.app.Application
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.nfc.WriteProgress
import io.github.ziggornif.spooltag.nfc.WriteProgress.Phase
import io.github.ziggornif.spooltag.nfc.fake.FakeTags
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.AppTopBar
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "fr-rFR-w390dp-h844dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScanScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun scanScreenShowsBlockCount() {
        val progress = mutableStateOf(WriteProgress(Phase.Writing, 3, 8))
        compose.setContent { SpoolTagTheme { ScanWriteSteps(progress.value, completed = false) } }

        compose.onNodeWithText("Tag détecté · NFC-V").assertIsDisplayed()
        compose.onNodeWithText("Écriture · 3 blocs sur 8").assertIsDisplayed()
        compose.onNodeWithText("Vérification").assertIsDisplayed()

        compose.runOnIdle { progress.value = WriteProgress(Phase.Verifying, 8, 8) }
        compose.onNodeWithText("Écriture · 8 blocs sur 8").assertIsDisplayed()
    }

    @Test fun scanIllustrationShowsSpoolMark() {
        showReadScan()
        compose.onNodeWithContentDescription("SpoolTag").assertIsDisplayed()
    }

    @Test fun scanContentIsVerticallyCentred() {
        showReadScan()
        val illustration = compose.onNodeWithContentDescription("SpoolTag").getUnclippedBoundsInRoot()
        assertTrue("Illustration starts at ${illustration.top}", illustration.top > 211.dp)
    }

    @Test fun scanTopBarUsesBackArrow() {
        showReadScan()
        compose.onNodeWithContentDescription("Retour").assertIsDisplayed()
        compose.onNodeWithText("Retour").assertDoesNotExist()
    }

    @Test fun simulatedNfcHidesUnavailableBanner() {
        NfcReaderController.availabilityOverride = {
            NfcAvailability.ENABLED.takeIf { FakeTags.simulateNfcEnabled }
        }
        try {
            showReadScan()
            val banner = compose.onNodeWithText("NFC indisponible sur cet appareil")
            banner.assertIsDisplayed()
            compose.runOnIdle { FakeTags.simulateNfcEnabled = true }
            banner.assertDoesNotExist()
            compose.runOnIdle { FakeTags.simulateNfcEnabled = false }
            banner.assertIsDisplayed()
        } finally {
            FakeTags.simulateNfcEnabled = false
            NfcReaderController.availabilityOverride = null
        }
    }

    @Test fun weightScanUsesWeightUpdateTitle() {
        compose.setContent {
            SpoolTagTheme { AppTopBar("scan/aux", backEnabled = true, onBack = {}) }
        }
        compose.onNodeWithText("Mettre à jour le poids").assertIsDisplayed()
    }

    private fun showReadScan() {
        val activity = compose.activity
        val model = TagOperationViewModel(TagOperation.READ, SpecConfig.bundled())
        val reader = NfcReaderController(activity)
        Settings.Global.putFloat(activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        compose.setContent {
            SpoolTagTheme {
                Scaffold(topBar = { AppTopBar("scan/read", backEnabled = true, onBack = {}) }) { padding ->
                    Box(Modifier.padding(padding)) {
                        ScanScreen(
                            model, reader, visible = false, isCurrent = { true },
                            onRead = {}, onReuse = {}, onDone = {}, onReadAgain = {}, onBusy = {},
                            material = null, onCancel = {},
                        )
                    }
                }
            }
        }
    }

}
