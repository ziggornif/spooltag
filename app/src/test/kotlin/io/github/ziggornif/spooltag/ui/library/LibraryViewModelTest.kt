package io.github.ziggornif.spooltag.ui.library

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import io.github.ziggornif.spooltag.data.SnapshotFixture
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.draft.loadDraft
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LibraryViewModelTest : SnapshotFixture() {
    @Test fun searchDebouncesAndFilters() = runTest {
        withModel { model ->
            val original = model.state.value.materials
            model.search("abs")
            advanceTimeBy(199)
            assertEquals(original, model.state.value.materials)
            advanceTimeBy(1)
            runCurrent()
            val matches = model.state.value.materials
            assertTrue(matches.any { it.brandSlug == "sunlu" })
            assertTrue(matches.any { it.brandSlug == "bambulab" })
            model.filter("sunlu")
            runCurrent()
            assertEquals(matches.filter { it.brandSlug == "sunlu" }, model.state.value.materials)
        }
    }

    @Test fun brandFilterWithEmptyQueryShowsBrandMaterialsUntilCleared() = runTest {
        withModel { model ->
            val templates = model.state.value.materials
            assertTrue(model.state.value.showsStartingTemplates)
            assertTrue(templates.isNotEmpty())
            assertTrue(templates.all { it.brandSlug == "spooltag-generic" })

            model.filter("sunlu")
            runCurrent()
            val filtered = model.state.value
            assertFalse(filtered.showsStartingTemplates)
            assertTrue(filtered.materials.isNotEmpty())
            assertTrue(filtered.materials.all { it.brandSlug == "sunlu" })

            model.filter(null)
            runCurrent()
            assertTrue(model.state.value.showsStartingTemplates)
            assertEquals(templates, model.state.value.materials)
        }
    }

    @Test fun multiplePackagesAsksChoice() = runTest {
        holder.info()
        holder.close()
        SQLiteDatabase.openDatabase(File(context.filesDir, "materials.db").path, null, SQLiteDatabase.OPEN_READWRITE)
            .use { database ->
                database.execSQL(
                    "INSERT INTO package (slug, material_slug, fields_json) VALUES (?, ?, ?)",
                    arrayOf("asa-1kg", ASA, """{"nominal_netto_full_weight":1000}"""),
                )
            }
        withModel { model ->
            val material = repository.material(ASA)
            model.select(material) { _, _ -> fail("Expected a package choice") }
            runCurrent()
            val choice = checkNotNull(model.state.value.packageChoice)
            assertEquals(material, choice.material)
            assertEquals(setOf("asa-1kg", "prusament-asa-jet-black-800-spool"), choice.packages.map { it.slug }.toSet())
        }
    }

    @Test fun manualEntryStartsFromGeneric() = runTest {
        withModel { model ->
            model.manualEntry(true)
            runCurrent()
            val templates = model.state.value.materials
            assertTrue(templates.isNotEmpty())
            assertTrue(templates.all { it.brandSlug == "spooltag-generic" })
            val pla = templates.single { it.type == "PLA" }
            var selected: Pair<String, String?>? = null
            model.select(pla) { material, pkg -> selected = material to pkg }
            runCurrent()
            assertEquals(pla.slug to null, selected)
            val baseline = loadDraft(repository, SpecConfig.bundled(), pla.slug, null)
            assertTrue(baseline.current.values.containsKey("material_type"))
            assertEquals(baseline.baseline, baseline.current)
        }
    }

    @Test fun namesAreTrimmedForDisplayAndSort() = runTest {
        holder.info()
        holder.close()
        val names = listOf(" « Zebra » ", "  Panchroma™  ", "\"Powertool Green\" rPETG", "“Alpha”")
        SQLiteDatabase.openDatabase(File(context.filesDir, "materials.db").path, null, SQLiteDatabase.OPEN_READWRITE)
            .use { database ->
                names.forEachIndexed { index, name ->
                    database.execSQL(
                        "INSERT INTO material (slug, brand_slug, name, fields_json) VALUES (?, ?, ?, '{}')",
                        arrayOf("test-sort-$index", "spooltag-generic", name),
                    )
                }
            }
        withModel { model ->
            val results = model.state.value.materials.filter { it.slug.startsWith("test-sort-") }
            assertEquals(listOf("Alpha", "Panchroma™", "Powertool Green rPETG", "Zebra"), results.map { it.displayName })
            assertEquals(names.toSet(), results.map { it.name }.toSet())
            val draft = loadDraft(repository, SpecConfig.bundled(), "test-sort-0", null)
            assertEquals(io.github.ziggornif.spooltag.opt.spec.FieldValue.Str("« Zebra »"),
                draft.current.values["material_name"])
        }
    }

    private fun kotlinx.coroutines.test.TestScope.withModel(block: (LibraryViewModel) -> Unit) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val model = LibraryViewModel(repository, dispatcher)
            runCurrent()
            block(model)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
