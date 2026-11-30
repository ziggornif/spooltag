package io.github.ziggornif.spooltag

import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ziggornif.spooltag.nfc.fake.FakeTags
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 33)
class FrenchLocaleTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun readsPrusamentWithFrenchAppLocale() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val localeManager = checkNotNull(context.getSystemService(LocaleManager::class.java))
        val previousLocales = localeManager.applicationLocales
        try {
            localeManager.applicationLocales = LocaleList.forLanguageTags("fr")
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.runOnIdle { FakeTags.simulateNfcEnabled = true }
                FakeTags.reset("prusament")

                // Pin French copy so that falling back to English fails this smoke test.
                compose.waitForText("Scanner une bobine").assertIsDisplayed()
                compose.waitForText("Scanner").performScrollTo().performClick()
                compose.waitForText("Lire un tag").assertIsDisplayed()
                compose.injectTag("prusament")
                compose.waitForText("Bobine scannée").assertIsDisplayed()
                compose.waitForText("PETG Prusa Orange").assertIsDisplayed()
            }
        } finally {
            FakeTags.simulateNfcEnabled = false
            localeManager.applicationLocales = previousLocales
        }
    }
}
