package io.github.ziggornif.spooltag.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ziggornif.spooltag.data.BrandRow
import io.github.ziggornif.spooltag.data.MaterialRepository
import io.github.ziggornif.spooltag.data.MaterialRow
import io.github.ziggornif.spooltag.data.PackageRow
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val GENERIC_BRAND = "spooltag-generic"
private const val RESULT_LIMIT = 100
internal val genericTypes = listOf("PLA", "PETG", "ASA")

data class LibraryState(
    val query: String = "",
    val brandSlug: String? = null,
    val manual: Boolean = false,
    val brands: List<BrandRow> = emptyList(),
    val brandNames: Map<String, String> = emptyMap(),
    val materials: List<MaterialRow> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val packageChoice: PackageChoice? = null,
    val summaries: Map<String, String> = emptyMap(),
    val hasMoreResults: Boolean = false,
)

data class PackageChoice(val material: MaterialRow, val packages: List<PackageRow>)

class LibraryViewModel(
    private val repository: MaterialRepository,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    initialQuery: String = "",
) : ViewModel() {
    private val mutableState = MutableStateFlow(LibraryState(query = initialQuery))
    val state = mutableState.asStateFlow()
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
        openDraft("$GENERIC_BRAND-${type.lowercase()}", null)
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
                    val brand = if (request.manual) GENERIC_BRAND else request.brandSlug
                    val matches = repository.materials(brand, request.query, RESULT_LIMIT + 1)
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
                mutableState.update { it.copy(loading = false, error = "Bibliothèque indisponible") }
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
                mutableState.update { it.copy(error = "Conditionnements indisponibles") }
            }
        }
    }

    fun dismissPackages() {
        selection?.cancel()
        mutableState.update { it.copy(packageChoice = null) }
    }
}
