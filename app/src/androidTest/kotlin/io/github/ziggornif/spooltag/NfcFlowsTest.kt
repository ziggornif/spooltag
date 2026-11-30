package io.github.ziggornif.spooltag

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ziggornif.spooltag.nfc.TagDiscoveryBus
import io.github.ziggornif.spooltag.nfc.fake.FakeTags
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

// The snapshot's canonical material name is written to the tag verbatim.
private const val GENERIC_PLA_TAG_NAME = "PLA générique"

class NfcFlowsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val targetContext get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val genericPlaLabel get() = string(R.string.library_generic_material, "PLA")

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
        expect(R.string.tag_update_weight).performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText(string(R.string.tag_scale_weight)))
            .performScrollTo().performTextInput("472")
        expect(R.string.tag_write).performClick()
        expect(R.string.scan_hold_against_spool)
        expect(R.string.tag_update_weight).assertIsDisplayed()
        compose.injectTag("prusament")
        finishWrite()

        read("prusament")
        expect("195\u00a0g").assertIsDisplayed()
    }

    @Test fun writeBlankTagFromLibrary() {
        FakeTags.reset("blank")
        openGenericPlaWrite()
        compose.injectTag("blank")
        finishWrite()

        read("blank")
        expect(GENERIC_PLA_TAG_NAME).assertIsDisplayed()
    }

    @Test fun reuseProtectedWithWrongThenRightPassword() {
        FakeTags.reset("protected")
        openGenericPlaWrite()
        compose.injectTag("protected")
        expect(R.string.scan_offer_reuse).performScrollTo().performClick()
        expect(R.string.scan_reuse_title)
        expect(R.string.scan_hold_against_spool)
        compose.injectTag("protected")
        submitPassword("00000000")
        compose.injectTag("protected")
        expect(R.string.error_nothing_written, string(R.string.error_wrong_password)).performScrollTo().assertIsDisplayed()

        expect(R.string.scan_enter_password).performScrollTo().performClick()
        submitPassword("01020304")
        compose.injectTag("protected")
        finishWrite()

        read("protected")
        expect(GENERIC_PLA_TAG_NAME).assertIsDisplayed()
    }

    @Test fun lockedTagCannotBeReused() {
        FakeTags.reset("locked")
        openGenericPlaWrite()
        compose.injectTag("locked")
        expect(R.string.error_irreversible)
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(string(R.string.scan_offer_reuse)).assertDoesNotExist()
    }

    @Test fun unsupportedTagShowsMessage() {
        FakeTags.reset("ntag")
        startRead()
        compose.injectTag("ntag")
        expect(R.string.error_unsupported_tag, "NfcA, MifareUltralight")
            .performScrollTo().assertIsDisplayed()
    }

    @Test fun interruptedWriteCanBeRetried() {
        FakeTags.reset("flaky")
        openGenericPlaWrite()
        compose.injectTag("flaky")
        expect(R.string.scan_offer_reuse).performScrollTo().performClick()
        expect(R.string.scan_reuse_title)
        expect(R.string.scan_hold_against_spool)
        compose.injectTag("flaky")
        expect(R.string.error_incomplete_write).performScrollTo().assertIsDisplayed()
        expect(R.string.scan_abandon).assertIsDisplayed()

        compose.injectTag("flaky")
        finishWrite()

        read("flaky")
        expect(GENERIC_PLA_TAG_NAME).assertIsDisplayed()
    }

    private fun startRead() {
        expect(R.string.home_scan).performScrollTo().performClick()
        expect(R.string.scan_read_title)
        expect(R.string.scan_hold_against_spool)
        compose.onNodeWithText(string(R.string.scan_nfc_unavailable)).assertDoesNotExist()
    }

    private fun read(fixture: String) {
        startRead()
        compose.injectTag(fixture)
        expect(R.string.tag_scanned_spool).assertIsDisplayed()
    }

    private fun openGenericPlaWrite() {
        compose.onNodeWithContentDescription(string(R.string.home_open_library)).performScrollTo().performClick()
        expect(R.string.library_start_search)
        compose.onNodeWithTag("library-results").performScrollToNode(hasText(genericPlaLabel))
        expect(genericPlaLabel).performClick()
        expect(R.string.draft_write).performClick()
        expect(R.string.scan_hold_against_spool)
    }

    private fun submitPassword(password: String) {
        expect(R.string.tag_write_password)
        val hint = targetContext.resources.getQuantityString(R.plurals.tag_password_format_count, 8, 8)
        compose.onNode(hasSetTextAction() and hasText(hint))
            .performTextInput(password)
        expect(R.string.common_confirm).performClick()
        expect(R.string.scan_hold_against_spool)
    }

    private fun finishWrite() {
        expect(R.string.scan_write_verified).performScrollTo().assertIsDisplayed()
        expect(R.string.common_done).performClick()
    }

    private fun string(@StringRes id: Int, vararg args: Any): String =
        targetContext.getString(id, *args)

    private fun expect(@StringRes id: Int, vararg args: Any): SemanticsNodeInteraction =
        expect(string(id, *args))

    private fun expect(text: String): SemanticsNodeInteraction = compose.waitForText(text)
}

internal fun ComposeTestRule.waitForText(text: String): SemanticsNodeInteraction {
    val matcher = hasText(text)
    waitUntil(conditionDescription = "one node with text \"$text\"", timeoutMillis = 10_000) {
        onAllNodes(matcher).fetchSemanticsNodes().size == 1
    }
    return onNode(matcher)
}

internal fun ComposeTestRule.injectTag(fixture: String) {
    runOnIdle {
        val tag = checkNotNull(FakeTags.get(fixture))
        assertTrue("No scan screen listening for the $fixture fixture", TagDiscoveryBus.deliver(tag))
    }
}
