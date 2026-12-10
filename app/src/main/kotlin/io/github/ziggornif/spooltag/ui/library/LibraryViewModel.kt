package io.github.ziggornif.spooltag.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.data.BrandRow
import io.github.ziggornif.spooltag.data.GENERIC_BRAND_SLUG
import io.github.ziggornif.spooltag.data.GENERIC_MATERIAL_PREFIX
import io.github.ziggornif.spooltag.data.MaterialRepository
import io.github.ziggornif.spooltag.data.MaterialRow
import io.github.ziggornif.spooltag.data.PackageRow
import io.github.ziggornif.spooltag.ui.UiText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RESULT_LIMIT = 100
internal val genericTypes = listOf("PLA", "PETG", "ASA")

internal data class LibraryState(
    val query: String = "",
    val brandSlug: String? = null,
    val manual: Boolean = false,
    val brands: List<BrandRow> = emptyList(),
    val brandNames: Map<String, String> = emptyMap(),
    val materials: List<MaterialRow> = emptyList(),
    val loading: Boolean = true,
    val error: UiText? = null,
    val packageChoice: PackageChoice? = null,
    val summaries: Map<String, LibraryResultSummary> = emptyMap(),
    val hasMoreResults: Boolean = false,
) {
    val showsStartingTemplates: Boolean get() = !manual && brandSlug == null && query.isBlank()
}

private val materialNameOrder = compareBy<MaterialRow, String>(String.CASE_INSENSITIVE_ORDER) { it.displayName }
    .thenBy { it.slug }

internal val MaterialRow.displayName: String
    get() {
        val trimmed = name.trim()
        val closingQuote = when (trimmed.firstOrNull()) {
            '"' -> '"'
            '“' -> '”'
            '«' -> '»'
            else -> null
        }
        val end = closingQuote?.let { trimmed.indexOf(it, startIndex = 1) } ?: -1
        val unquoted = if (end > 0) trimmed.removeRange(end, end + 1).drop(1) else trimmed
        return unquoted.trim { it.isWhitespace() || it in "\"“”«»" }
    }

data class PackageChoice(val material: MaterialRow, val packages: List<PackageRow>)

class LibraryViewModel(
    private val repository: MaterialRepository,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    initialQuery: String = "",
) : ViewModel() {
    private val mutableState = MutableStateFlow(LibraryState(query = initialQuery))
    internal val state = mutableState.asStateFlow()
    private var search: Job? = null
    private var selection: Job? = null
    private var catalogQuery = initialQuery
    private var catalogBrand: String? = null

    init {
        refresh()
    }

    fun search(query: String) {
        mutableState.update { it.copy(query = query) }
        refresh(200)
    }

    fun filter(brandSlug: String?) {
        mutableState.update { it.copy(brandSlug = brandSlug) }
        refresh()
    }

    fun manualEntry(manual: Boolean) {
        val current = state.value
        if (manual == current.manual) return
        if (manual) {
            catalogQuery = current.query
            catalogBrand = current.brandSlug
        }
        mutableState.update {
            it.copy(manual = manual, query = if (manual) "" else catalogQuery, brandSlug = if (manual) null else catalogBrand)
        }
        refresh()
    }

    fun selectGeneric(type: String, openDraft: (String, String?) -> Unit) {
        dismissPackages()
        openDraft("$GENERIC_MATERIAL_PREFIX${type.lowercase()}", null)
    }

    private fun refresh(debounceMillis: Long = 0) {
        search?.cancel()
        dismissPackages()
        mutableState.update { it.copy(loading = true, error = null) }
        search = viewModelScope.launch {
            delay(debounceMillis)
            val request = state.value
            try {
                val results = withContext(io) {
                    val allBrands = repository.brands("")
                    val matchingBrands = if (request.query.isBlank()) emptyList() else repository.brands(request.query)
                    val names = allBrands.associate { it.slug to it.name }
                    val brand = if (request.showsStartingTemplates || request.manual) GENERIC_BRAND_SLUG else request.brandSlug
                    val relevance = MaterialSearchRelevance(request.query, names)
                    val matches = repository.materials(brand, request.query, Int.MAX_VALUE)
                        .map { it to relevance.rank(it) }
                        .sortedWith(compareBy<Pair<MaterialRow, Int>> { it.second }
                            .thenBy(materialNameOrder) { it.first })
                        .map { it.first }
                    val materials = matches.take(RESULT_LIMIT)
                    val packages = repository.packageFields(materials.map { it.slug })
                    request.copy(
                        brands = (matchingBrands + allBrands).distinctBy { it.slug },
                        brandNames = names,
                        materials = materials,
                        summaries = materials.associate { material ->
                            material.slug to resultSummary(material, names[material.brandSlug], packages[material.slug].orEmpty())
                        },
                        hasMoreResults = matches.size > RESULT_LIMIT,
                        loading = false,
                    )
                }
                mutableState.value = results
            } catch (_: android.database.SQLException) {
                mutableState.update { it.copy(loading = false, error = UiText.Res(R.string.library_unavailable)) }
            }
        }
    }

    fun select(material: MaterialRow, openDraft: (String, String?) -> Unit) {
        selection?.cancel()
        selection = viewModelScope.launch {
            try {
                val packages = withContext(io) { repository.packages(material.slug) }
                if (packages.size > 1) {
                    mutableState.update { it.copy(packageChoice = PackageChoice(material, packages)) }
                } else {
                    openDraft(material.slug, packages.singleOrNull()?.slug)
                }
            } catch (_: android.database.SQLException) {
                mutableState.update { it.copy(error = UiText.Res(R.string.library_packages_unavailable)) }
            }
        }
    }

    fun dismissPackages() {
        selection?.cancel()
        mutableState.update { it.copy(packageChoice = null) }
    }
}
