package io.github.ziggornif.spooltag.ui.draft

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

internal class Country(val code: String, val name: String, englishName: String) {
    private val searchTerms = listOf(code, name, englishName).map(String::countrySearchKey)
    val value get() = FieldValue.Str(code)

    fun matches(searchKey: String): Boolean = searchTerms.any { searchKey in it }
}

internal fun countries(locale: Locale): List<Country> {
    val collator = Collator.getInstance(locale)
    return Locale.getISOCountries().map { code ->
        val region = Locale.Builder().setRegion(code).build()
        Country(code, region.getDisplayCountry(locale), region.getDisplayCountry(Locale.ENGLISH))
    }.sortedWith { first, second -> collator.compare(first.name, second.name) }
}

internal fun List<Country>.searchCountries(query: String): List<Country> {
    val key = query.trim().countrySearchKey()
    return filter { it.matches(key) }
}

private val combiningMarks = Regex("\\p{M}+")

private fun String.countrySearchKey(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(combiningMarks, "")

@Composable
internal fun CountryEditor(value: FieldValue.Str?, title: String, change: (FieldValue?) -> Unit) {
    val locale = currentUiLocale()
    val countries = remember(locale) { countries(locale) }
    val selected = countries.firstOrNull { it.code == value?.value }
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Text(title)
        OutlinedButton(
            onClick = { open = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = SpoolTagTheme.colors.accentText),
        ) {
            Text(selected?.label() ?: value?.value?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.common_choose))
        }
    }

    if (open) {
        var query by rememberSaveable { mutableStateOf("") }
        val results = remember(countries, query) { countries.searchCountries(query) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.country_search)) },
                        singleLine = true,
                    )
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(results, key = { it.code }) { country ->
                            DropdownMenuItem(
                                text = { Text(country.label()) },
                                onClick = {
                                    change(country.value)
                                    open = false
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    change(null)
                    open = false
                }) { Text(stringResource(R.string.common_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

@Composable
private fun Country.label(): String = stringResource(R.string.country_name_with_code, name, code)
