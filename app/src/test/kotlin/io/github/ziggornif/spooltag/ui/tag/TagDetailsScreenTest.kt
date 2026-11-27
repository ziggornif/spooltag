package io.github.ziggornif.spooltag.ui.tag

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.ziggornif.spooltag.nfc.FakeSlix2Tag
import io.github.ziggornif.spooltag.nfc.TagSession
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w480dp-h800dp")
class TagDetailsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun emptyListFieldHidden() {
        val image = checkNotNull(javaClass.getResourceAsStream("/real-tags/prusament-petg-prusa-orange.bin"))
            .use { it.readBytes() }
        val spec = SpecConfig.bundled()
        val content = TagSession(FakeSlix2Tag(image), spec).read()
        val values = checkNotNull(content.record).readMain().section.values
        assertEquals(FieldValue.EnumArr(emptyList()), values["tags"])

        compose.setContent { MaterialTheme { TagDetailsScreen(content, spec, onAux = {}, onReuse = {}) } }

        compose.onNodeWithText("Nom du matériau · PETG Prusa Orange").assertIsDisplayed()
        compose.onNodeWithText("Propriétés", substring = true).assertDoesNotExist()
    }
}
