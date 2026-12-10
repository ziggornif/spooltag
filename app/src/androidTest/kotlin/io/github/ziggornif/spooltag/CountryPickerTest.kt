package io.github.ziggornif.spooltag

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.draft.DraftViewModel
import io.github.ziggornif.spooltag.ui.draft.FieldEditor
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class CountryPickerTest {
    @get:Rule val compose = createComposeRule()

    @Test fun countryPickerSearchesSelectsAndClears() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "country_of_origin"
        val section = Section(mapOf(name to FieldValue.Str("cz")), emptyList(), emptyMap())
        val model = DraftViewModel(TagDraft(section, section), SpecConfig.bundled())
        val field = checkNotNull(model.config.main.byName(name))
        compose.setContent {
            SpoolTagTheme {
                FieldEditor(field, model.review.collectAsState().value, model, null)
            }
        }

        compose.onNodeWithText("cz").assertIsDisplayed().performClick()
        compose.onNodeWithText(context.getString(R.string.country_search)).performTextInput("czech")
        val country = hasText("(CZ)", substring = true)
        val inDialog = hasAnyAncestor(isDialog())
        compose.onNode(country and inDialog).assertIsDisplayed().performClick()
        compose.onNode(country and !inDialog).assertIsDisplayed()
        assertEquals(FieldValue.Str("CZ"), model.draft.value.current.values[name])

        compose.onNode(country and !inDialog).performClick()
        compose.onNode(hasText(context.getString(R.string.common_clear)) and inDialog).performClick()
        compose.onNodeWithText(context.getString(R.string.common_choose)).assertIsDisplayed()
        assertNull(model.draft.value.current.values[name])
    }
}
