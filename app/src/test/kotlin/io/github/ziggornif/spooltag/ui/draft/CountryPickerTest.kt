package io.github.ziggornif.spooltag.ui.draft

import io.github.ziggornif.spooltag.opt.spec.FieldValue
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CountryPickerTest {
    private val countries = countries(Locale.FRANCE)

    @Test fun listIncludesCzechiaAndFrance() {
        assertTrue(countries.map { it.code }.containsAll(listOf("CZ", "FR")))
    }

    @Test fun matchesFrenchNameEnglishNameAndCodeWithoutCaseOrAccents() {
        for (query in listOf("tch", "czech", "cz", "TCHÉ")) {
            assertTrue(countries.searchCountries(query).any { it.code == "CZ" })
        }
        assertTrue(countries.searchCountries("etats").any { it.code == "US" })
    }

    @Test fun selectedCountryProducesUppercaseCode() {
        assertEquals(FieldValue.Str("CZ"), countries.single { it.code == "CZ" }.value)
    }
}
