package io.github.ziggornif.spooltag.ui.draft

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "fr-rFR-w480dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DraftScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun packageIdShowsUtf8CounterAndIgnoresTextPastTheByteLimit() {
        val name = "brand_specific_package_id"
        val model = model(name to FieldValue.Str("abc"))
        showEditor(model, DraftSection.IDENTITE)
        val field = compose.onNodeWithText("Identifiant du conditionnement").performScrollTo()
        field.assert(hasText("3/16"))

        val full = "é".repeat(8)
        field.performTextReplacement(full)
        field.performTextInput("A")
        field.assertTextContains(full)
        field.assert(hasText("16/16"))
        assertEquals(FieldValue.Str(full), model.draft.value.current.values[name])
    }

    @Test fun temperatureBoundsApplyToUnchangedValuesAndIgnoreExtraDigits() {
        val model = model("max_print_temperature" to FieldValue.IntV(600))
        showEditor(model)
        val max = compose.onNodeWithText("Max (°C)")
        val confirm = compose.onNodeWithText("Valider")
        max.assert(hasText("600"))
        max.assert(hasText("Entre 0 et 500 °C"))
        confirm.assertIsNotEnabled()
        max.performTextReplacement("500")
        max.performTextInput("0")
        max.assert(hasText("500"))
        confirm.assertIsEnabled()
        assertTrue(model.review.value.canWrite)
    }

    @Test fun dryingTimeRejectsOutOfBoundsAndIgnoresFifthDigit() {
        val model = model("drying_time" to FieldValue.IntV(60))
        showEditor(model, DraftSection.SECHAGE)
        val duration = compose.onNodeWithText("Durée de séchage (min)")
        duration.performTextReplacement("1441")
        duration.assert(hasText("Entre 1 et 1440 min"))
        assertFalse(model.review.value.canWrite)
        duration.performTextReplacement("1440")
        duration.performTextInput("0")
        duration.assert(hasText("1440"))
        assertTrue(model.review.value.canWrite)
    }

    @Test fun densityCapsIntegerDigitsAndKeepsFrenchDecimals() {
        val model = model("density" to FieldValue.Num(0.09))
        showEditor(model, DraftSection.PHYSIQUE)
        val density = compose.onNodeWithText("Densité (g/cm³)")
        density.assert(hasText("Entre 0,1 et 10 g/cm³"))
        compose.onNodeWithText("Valider").assertIsNotEnabled()

        density.performTextReplacement("10,1")
        density.assert(hasText("Entre 0,1 et 10 g/cm³"))
        density.performTextReplacement("100,1")
        density.assertTextContains("10,1")
        density.performTextReplacement("1,234")
        density.assertTextContains("1,234")
        compose.onNodeWithText("Valider").assertIsEnabled()
        assertEquals(FieldValue.Num(1.234), model.draft.value.current.values["density"])
    }

    @Test fun manufacturingDatePickerDisablesTomorrow() {
        val tomorrow = LocalDate.now().plusDays(1)
        val timestamp = utcTimestamp(tomorrow)
        val model = model("manufactured_date" to timestamp)
        showEditor(model, DraftSection.DATES)

        val date = tomorrow.format(DateTimeFormatter.ofPattern("dd/MM/uuuu"))
        compose.onNodeWithText("Valider").assertIsNotEnabled()
        assertFalse(model.review.value.canWrite)
        compose.onNodeWithText(date).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Error, "Ne peut pas être dans le futur"),
        ).performClick()
        val inDialog = hasAnyAncestor(isDialog())
        val futureDay = pickerDay(tomorrow)
        futureDay.assertIsDisplayed().assertIsNotEnabled()
        futureDay.performTouchInput { click() }
        compose.onNode(hasText("Valider") and inDialog).assertIsNotEnabled()
        assertEquals(timestamp, model.draft.value.current.values["manufactured_date"])
    }

    @Test fun expirationPickerDisablesDaysBeforeManufactureAndAllowsSameDay() {
        val manufactured = LocalDate.of(2026, 1, 15)
        val model = model(
            "manufactured_date" to utcTimestamp(manufactured),
            "expiration_date" to utcTimestamp(manufactured.minusDays(1)),
        )
        showEditor(model, DraftSection.DATES)

        assertFalse(model.review.value.canWrite)
        val hasError = SemanticsMatcher.keyIsDefined(SemanticsProperties.Error)
        compose.onNodeWithText("15/01/2026").assert(hasError)
        compose.onNodeWithText("14/01/2026").assert(hasError).performClick()
        val inDialog = hasAnyAncestor(isDialog())
        pickerDay(manufactured.minusDays(1)).assertIsNotEnabled()
        pickerDay(manufactured).assertIsEnabled().performClick()
        compose.onNode(hasText("Valider") and inDialog).performClick()
        assertTrue(model.review.value.canWrite)
        assertEquals(utcTimestamp(manufactured), model.draft.value.current.values["expiration_date"])
    }

    @Test fun manufacturingPickerDisplaysAndStoresUtcDaysInANonUtcZone() {
        val previousZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val initial = LocalDate.of(2026, 1, 14)
            val selected = initial.plusDays(1)
            val model = model("manufactured_date" to utcTimestamp(initial))
            showEditor(model, DraftSection.DATES)

            compose.onNodeWithText("14/01/2026").performClick()
            pickerDay(selected).performClick()
            compose.onNode(hasText("Valider") and hasAnyAncestor(isDialog())).performClick()
            compose.onNodeWithText("15/01/2026").assertIsDisplayed()
            assertEquals(utcTimestamp(selected), model.draft.value.current.values["manufactured_date"])
        } finally {
            TimeZone.setDefault(previousZone)
        }
    }

    @Test
    @Config(qualifiers = "fr-rFR-w360dp-h720dp-night")
    fun primaryColorPickerConfirmsCancelsAndClears() {
        val initial = FieldValue.Rgba("12345680".hexToByteArray())
        val red = FieldValue.Rgba("ff0000".hexToByteArray())
        val model = model("primary_color" to initial)
        val initialSize = checkNotNull(model.review.value.size)
        showEditor(model, DraftSection.COULEURS)
        val pick = compose.onNodeWithContentDescription("Choisir : Couleur principale")

        pick.performClick()
        compose.onNode(hasText("#12345680") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithContentDescription("Rouge").performClick()
        compose.onNodeWithText("#FF0000").assertIsDisplayed()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Couleur principale").assert(hasText("#FF0000"))
        assertEquals(red, model.draft.value.current.values["primary_color"])
        assertEquals(initialSize - 1, model.review.value.size)

        pick.performClick()
        compose.onNodeWithContentDescription("Noir").performClick()
        compose.onNodeWithText("Annuler").performClick()
        compose.onNodeWithText("Couleur principale").assert(hasText("#FF0000"))
        assertEquals(red, model.draft.value.current.values["primary_color"])

        pick.performClick()
        compose.onNodeWithText("Effacer").performClick()
        compose.onNodeWithText("Couleur principale").assert(hasText(""))
        assertFalse("primary_color" in model.draft.value.current.values)
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h720dp-notnight")
    fun secondaryColorPickerSupportsAccessibleSliders() {
        val model = model()
        showEditor(model, DraftSection.COULEURS)
        compose.onNodeWithText("Add · Secondary color 1", substring = true).performClick()
        compose.onNodeWithContentDescription("Pick Secondary color 1").performClick()
        compose.onNodeWithText("#FFFFFF").assertIsDisplayed()
        for ((label, progress) in listOf("Hue" to 240f, "Saturation" to 1f, "Brightness" to 0.5f, "Opacity" to 0.5f)) {
            compose.onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.SetProgress) { it(progress) }
        }
        compose.onNodeWithText("#00008080").assertIsDisplayed()
        compose.onNodeWithText("OK").performClick()
        assertEquals(FieldValue.Rgba("00008080".hexToByteArray()), model.draft.value.current.values["secondary_color_0"])
    }

    @Test fun editingShowsDeviationMarker() {
        val model = model("max_print_temperature" to FieldValue.IntV(220))
        showEditor(model)
        compose.onNodeWithText("Max (°C)").performTextReplacement("230")
        compose.onNodeWithText("Base OpenPrintTag : 220\u00a0°C").assertIsDisplayed()
        compose.onNodeWithText("Rétablir").performClick()
        compose.onNodeWithText("Base OpenPrintTag : 220\u00a0°C").assertDoesNotExist()
    }

    @Test fun pairHintSpansPairWithBaseRange() {
        showEditor(model(
            "min_print_temperature" to FieldValue.IntV(230),
            "max_print_temperature" to FieldValue.IntV(260),
        ))
        val min = compose.onNodeWithText("Min (°C)")
        val max = compose.onNodeWithText("Max (°C)")
        val hint = compose.onNodeWithText("Base OpenPrintTag : 230–260\u00a0°C")
        hint.assertDoesNotExist()
        max.performTextReplacement("270")
        hint.assertIsDisplayed()

        val hintBounds = hint.getUnclippedBoundsInRoot()
        val minBounds = min.getUnclippedBoundsInRoot()
        val maxBounds = max.getUnclippedBoundsInRoot()
        assertTrue(hintBounds.top >= maxOf(minBounds.bottom, maxBounds.bottom))
        assertTrue(hintBounds.left <= minBounds.left)
        assertTrue(hintBounds.right >= maxBounds.right)
        compose.onAllNodesWithText("Base OpenPrintTag", substring = true).assertCountEquals(1)
    }

    @Test fun pairErrorUsesShortCopy() {
        val model = model(
            "min_print_temperature" to FieldValue.IntV(220),
            "max_print_temperature" to FieldValue.IntV(245),
        )
        showEditor(model)
        val min = compose.onNodeWithText("Min (°C)")
        val max = compose.onNodeWithText("Max (°C)")
        val validate = compose.onNodeWithText("Valider")
        validate.assertIsEnabled()
        min.performTextReplacement("260")

        val error = compose.onNodeWithText("Le minimum doit être inférieur ou égal au maximum.")
        error.assertIsDisplayed()
        val hasError = SemanticsMatcher.keyIsDefined(SemanticsProperties.Error)
        min.assert(hasError)
        max.assert(hasError)
        assertTrue(error.getUnclippedBoundsInRoot().top >= min.getUnclippedBoundsInRoot().bottom)
        assertTrue(error.getUnclippedBoundsInRoot().top >= max.getUnclippedBoundsInRoot().bottom)
        validate.assertIsNotEnabled()
        compose.onNodeWithText("Buse : le min. dépasse le max.").assertIsDisplayed()

        max.performTextReplacement("265")
        validate.assertIsEnabled()
        error.assertDoesNotExist()

        min.performTextReplacement("260x")
        min.assert(hasError)
        max.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        min.assert(hasText("Valeur invalide"))
        validate.assertIsNotEnabled()
    }

    @Test fun emptyFieldsHiddenBehindAdd() {
        showEditor(model())
        val add = compose.onNodeWithText("+ Ajouter les températures caisson")
        add.assertIsDisplayed()
        compose.onNodeWithText("Min (°C)").assertDoesNotExist()
        compose.onNodeWithText("Max (°C)").assertDoesNotExist()
        add.performClick()
        compose.onNodeWithText("Min (°C)").assertIsDisplayed()
        compose.onNodeWithText("Max (°C)").assertIsDisplayed()
        add.assertDoesNotExist()
    }

    @Test fun sectionRowShowsModifiedCount() {
        val model = model(
            "min_print_temperature" to FieldValue.IntV(220),
            "max_print_temperature" to FieldValue.IntV(245),
        )
        model.set("min_print_temperature", FieldValue.IntV(225))
        model.set("max_print_temperature", FieldValue.IntV(250))
        show(model)
        val row = hasText("Températures") and hasText("2 valeurs modifiées")
        compose.onNode(hasScrollAction()).performScrollToNode(row)
        compose.onNode(row).assertIsDisplayed()
    }

    @Test fun sectionRowsShowCompactSummaries() {
        val fields = SpecConfig.bundled().main
        val petg = checkNotNull(fields.byName("material_type")?.enumItems).entries.single { it.value == "PETG" }.key
        val tags = checkNotNull(fields.byName("tags")?.enumItems)
        val model = model(
            "brand_name" to FieldValue.Str("Prusament"),
            "material_name" to FieldValue.Str("PETG Prusa Orange"),
            "material_type" to FieldValue.EnumV(petg),
            "primary_color" to FieldValue.Rgba("eb5405ff".hexToByteArray()),
            "transmission_distance" to FieldValue.Num(6.2),
            "min_print_temperature" to FieldValue.IntV(240),
            "max_print_temperature" to FieldValue.IntV(260),
            "min_bed_temperature" to FieldValue.IntV(70),
            "max_bed_temperature" to FieldValue.IntV(90),
            "nominal_netto_full_weight" to FieldValue.Num(1000.0),
            "empty_container_weight" to FieldValue.Num(277.0),
            "container_outer_diameter" to FieldValue.Num(200.0),
            "density" to FieldValue.Num(1.27),
            "filament_diameter" to FieldValue.Num(1.75),
            "drying_temperature" to FieldValue.IntV(55),
            "drying_time" to FieldValue.IntV(360),
            "tags" to FieldValue.EnumArr(listOf("matte", "silk", "transparent").map { name ->
                tags.entries.single { it.value == name }.key
            }),
            "manufactured_date" to utcTimestamp(LocalDate.of(2026, 5, 3)),
        )
        var edited: DraftSection? = null
        show(model, onEdit = { edited = it })
        val summaries = mapOf(
            DraftSection.IDENTITE to "Prusament · PETG",
            DraftSection.COULEURS to "#EB5405 · TD 6,2",
            DraftSection.TEMPERATURES to "Buse 240–260\u00a0°C · Plateau 70–90\u00a0°C",
            DraftSection.PHYSIQUE to "Densité 1,27 · Ø 1,75\u00a0mm",
            DraftSection.BOBINE to "1\u202f000\u00a0g · vide 277\u00a0g · Ø 200\u00a0mm",
            DraftSection.SECHAGE to "55\u00a0°C · 6\u00a0h",
            DraftSection.TAGS to "Mat · Soyeux +1",
            DraftSection.DATES to "Fabriquée le 03/05/2026",
        )
        for ((section, summary) in summaries) {
            val row = hasText(RuntimeEnvironment.getApplication().getString(section.title)) and hasText(summary) and hasClickAction()
            compose.onNode(hasScrollAction()).performScrollToNode(row)
            compose.onNode(row).assertIsDisplayed().performClick()
            assertEquals(section, compose.runOnIdle { edited })
        }
    }

    @Test fun fontScale13NoClipping() {
        val name = "PETG orange translucide haute vitesse pour grandes pièces"
        show(model("material_name" to FieldValue.Str(name)), fontScale = 1.3f)
        for (text in listOf(name, "Écrire sur un tag")) {
            val node = compose.onNodeWithText(text)
            node.assertIsDisplayed()
            val layouts = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertTrue(layouts.isNotEmpty())
            for (layout in layouts) {
                assertFalse("$text is clipped vertically", layout.didOverflowHeight)
                for (line in 0 until layout.lineCount) {
                    val lineWidth = layout.getLineRight(line) - layout.getLineLeft(line)
                    assertTrue(
                        "$text has a clipped line ($lineWidth > ${layout.size.width})",
                        lineWidth <= layout.size.width + 1,
                    )
                    assertFalse("$text is ellipsized", layout.isLineEllipsized(line))
                }
            }
        }
    }

    @Test fun reviewShowsRelationProblemAboveDisabledWrite() {
        val model = model(
            "min_print_temperature" to FieldValue.IntV(260),
            "max_print_temperature" to FieldValue.IntV(245),
        )
        show(model)
        val problem = compose.onNodeWithText("Température buse min (260) doit être ≤ Température buse max (245)")
        val write = compose.onNodeWithText("Écrire sur un tag")
        problem.assertIsDisplayed()
        write.assertIsNotEnabled()
        assertTrue(problem.getUnclippedBoundsInRoot().bottom <= write.getUnclippedBoundsInRoot().top)
    }

    @Test fun oversizedDisablesWrite() {
        val model = model(
            "material_name" to FieldValue.Str("A".repeat(63)),
            "brand_name" to FieldValue.Str("B".repeat(31)),
            "brand_specific_material_id" to FieldValue.Str("C".repeat(16)),
            "brand_specific_package_id" to FieldValue.Str("D".repeat(16)),
            "brand_specific_instance_id" to FieldValue.Str("E".repeat(16)),
            "tags" to FieldValue.EnumArr((0..15).toList()),
            "primary_color_lab" to FieldValue.Lab(40.0, 20.0, -20.0),
            "primary_color_ral" to FieldValue.Str("9005"),
            "min_print_temperature" to FieldValue.IntV(190),
            "max_print_temperature" to FieldValue.IntV(220),
            "min_bed_temperature" to FieldValue.IntV(50),
            "max_bed_temperature" to FieldValue.IntV(60),
        )
        for (index in 0..4) {
            model.set("secondary_color_$index", FieldValue.Rgba(byteArrayOf(1, 2, 3, -1)))
        }
        val size = checkNotNull(model.review.value.size)
        assertTrue(size > MAIN_REGION_SIZE)
        show(model)
        compose.onNodeWithText("Tag rempli à 100\u00a0%").assertIsDisplayed()
        compose.onNodeWithText("Trop de données pour le tag : retire des champs").assertIsDisplayed()
        compose.onNodeWithText("Écrire sur un tag").assertIsNotEnabled()
    }

    private fun utcTimestamp(day: LocalDate): FieldValue.Timestamp =
        FieldValue.Timestamp(day.atStartOfDay(ZoneOffset.UTC).toEpochSecond())

    private fun pickerDay(day: LocalDate): SemanticsNodeInteraction {
        val date = day.format(DateTimeFormatter.ofPattern(" d MMMM uuuu", Locale.FRANCE))
        return compose.onNode(hasText(date, substring = true) and hasAnyAncestor(isDialog()))
    }

    private fun model(vararg values: Pair<String, FieldValue>): DraftViewModel {
        val section = Section(mapOf("material_class" to FieldValue.EnumV(0), *values), emptyList(), emptyMap())
        return DraftViewModel(TagDraft(section, section), SpecConfig.bundled())
    }

    private fun show(
        model: DraftViewModel,
        fontScale: Float = 1f,
        onEdit: (DraftSection) -> Unit = { error("Unexpected edit") },
    ) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                SpoolTagTheme {
                    DraftScreen(model, onBack = {}, onEdit = onEdit) {
                        error("Unexpected write")
                    }
                }
            }
        }
    }

    private fun showEditor(model: DraftViewModel, section: DraftSection = DraftSection.TEMPERATURES) {
        compose.setContent { SpoolTagTheme { SectionEditScreen(model, section) {} } }
    }
}
