package io.github.ziggornif.spooltag

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import io.github.ziggornif.spooltag.nfc.TagDiscoveryBus
import io.github.ziggornif.spooltag.nfc.fake.FakeTags
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class NfcFlowsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Before fun enableSimulatedNfc() {
        compose.runOnIdle { FakeTags.simulateNfcEnabled = true }
    }

    @After fun restoreNfcAvailability() {
        compose.runOnIdle { FakeTags.simulateNfcEnabled = false }
    }

    @Test fun readPrusamentThenWeighUpdatesRemaining() {
        FakeTags.reset("prusament")
        read("prusament")
        expect("PETG Prusa Orange").assertIsDisplayed()
        expect("Mettre à jour le poids").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Poids sur la balance (g)"))
            .performScrollTo().performTextInput("472")
        expect("Écrire sur le tag").performClick()
        expect("Approche le téléphone de la bobine")
        expect("Mettre à jour le poids").assertIsDisplayed()
        inject("prusament")
        finishWrite()

        read("prusament")
        expect("195\u00a0g").assertIsDisplayed()
    }

    @Test fun writeBlankTagFromLibrary() {
        FakeTags.reset("blank")
        openGenericPlaWrite()
        inject("blank")
        finishWrite()

        read("blank")
        expect("PLA générique").assertIsDisplayed()
    }

    @Test fun reuseProtectedWithWrongThenRightPassword() {
        FakeTags.reset("protected")
        openGenericPlaWrite()
        inject("protected")
        expect("Le réutiliser ?").performScrollTo().performClick()
        expect("Réutiliser un tag")
        expect("Approche le téléphone de la bobine")
        inject("protected")
        submitPassword("00000000")
        inject("protected")
        expect("Mot de passe refusé, rien n’a été écrit").performScrollTo().assertIsDisplayed()

        expect("Saisir le mot de passe").performScrollTo().performClick()
        submitPassword("01020304")
        inject("protected")
        finishWrite()

        read("protected")
        expect("PLA générique").assertIsDisplayed()
    }

    @Test fun lockedTagCannotBeReused() {
        FakeTags.reset("locked")
        openGenericPlaWrite()
        inject("locked")
        expect("Ce tag est verrouillé définitivement", substring = true)
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Le réutiliser ?").assertDoesNotExist()
    }

    @Test fun unsupportedTagShowsMessage() {
        FakeTags.reset("ntag")
        startRead()
        inject("ntag")
        expect("Tag non supporté (NFC-V / ISO 15693 attendu, détecté : NfcA, MifareUltralight)")
            .performScrollTo().assertIsDisplayed()
    }

    @Test fun interruptedWriteCanBeRetried() {
        FakeTags.reset("flaky")
        openGenericPlaWrite()
        inject("flaky")
        expect("Le réutiliser ?").performScrollTo().performClick()
        expect("Réutiliser un tag")
        expect("Approche le téléphone de la bobine")
        inject("flaky")
        expect("Écriture incomplète, repose le téléphone sur le tag").performScrollTo().assertIsDisplayed()
        expect("Abandonner").assertIsDisplayed()

        inject("flaky")
        finishWrite()

        read("flaky")
        expect("PLA générique").assertIsDisplayed()
    }

    private fun startRead() {
        expect("Scanner").performScrollTo().performClick()
        expect("Lire un tag")
        expect("Approche le téléphone de la bobine")
        compose.onNodeWithText("NFC indisponible sur cet appareil").assertDoesNotExist()
    }

    private fun read(fixture: String) {
        startRead()
        inject(fixture)
        expect("Bobine scannée").assertIsDisplayed()
    }

    private fun openGenericPlaWrite() {
        compose.onNodeWithContentDescription("Ouvrir la bibliothèque").performScrollTo().performClick()
        expect("Tape une marque, un matériau ou une couleur")
        compose.onNodeWithTag("library-results").performScrollToNode(hasText("PLA générique"))
        expect("PLA générique").performClick()
        expect("Écrire sur un tag").performClick()
        expect("Approche le téléphone de la bobine")
    }

    private fun submitPassword(password: String) {
        expect("Mot de passe d’écriture")
        compose.onNode(hasSetTextAction() and hasText("8 caractères hexadécimaux"))
            .performTextInput(password)
        expect("Valider").performClick()
        expect("Approche le téléphone de la bobine")
    }

    private fun finishWrite() {
        expect("Écriture vérifiée").performScrollTo().assertIsDisplayed()
        expect("Terminer").performClick()
    }

    private fun expect(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        val matcher = hasText(text, substring = substring)
        compose.waitUntil(conditionDescription = "one node with text \"$text\"", timeoutMillis = 10_000) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().size == 1
        }
        return compose.onNode(matcher)
    }

    private fun inject(fixture: String) {
        compose.runOnIdle {
            val tag = checkNotNull(FakeTags.get(fixture))
            assertTrue("No scan screen listening for the $fixture fixture", TagDiscoveryBus.deliver(tag))
        }
    }
}
