package io.github.ziggornif.spooltag.data

import android.database.sqlite.SQLiteDatabase
import io.github.ziggornif.spooltag.opt.section.SectionCodec
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class MaterialRepositoryTest : SnapshotFixture() {
    @Test fun firstLaunchSearchOffline() {
        assertEquals(ASA, repository.materials(null, "asa jet").single().slug)
        assertEquals(ASA, repository.materials("prusament", "ASA \"jet\"*").single().slug)
        assertTrue(repository.materials("sunlu", "asa jet").isEmpty())
        assertTrue(repository.materials(null, "+++").isEmpty())
        assertEquals("spooltag-generic", repository.brands("generique").single().slug)
    }

    @Test fun genericAliasesFindTemplatesInTheExistingSnapshot() {
        val expected = "spooltag-generic-pla"
        for (alias in listOf("generic", "generique", "générique")) {
            assertTrue(repository.brands(alias).any { it.slug == GENERIC_BRAND_SLUG })
            assertTrue(repository.materials(null, alias).any { it.slug == expected })
            assertTrue(repository.materials(GENERIC_BRAND_SLUG, "$alias PLA").any { it.slug == expected })
        }
    }

    @Test fun bundledAssetNotCopiedOnSecondStart() {
        var assetOpens = 0
        repeat(2) {
            DatabaseHolder(context, ::fixtureFreshness) {
                assetOpens++
                fixtureStream()
            }.use { database ->
                assertEquals(ASA, MaterialRepository(database).materials(null, "asa jet").single().slug)
            }
            assertEquals(1, assetOpens)
        }
    }

    @Test fun corruptInstalledDbFallsBackToBundled() {
        File(context.filesDir, "materials.db").writeText("not a SQLite database")
        assertEquals(ASA, repository.materials(null, "asa jet").single().slug)
    }

    @Test fun incompatibleInstalledDbFallsBackToBundled() {
        holder.info()
        holder.close()
        SQLiteDatabase.openDatabase(
            File(context.filesDir, "materials.db").path,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        ).use { it.version = 2 }
        assertEquals(ASA, repository.materials(null, "asa jet").single().slug)
        assertEquals(SNAPSHOT_SCHEMA_VERSION, holder.db.version)
    }

    @Test fun genericFirstWhenEmptyQuery() {
        assertEquals("spooltag-generic", repository.brands("").first().slug)
    }

    @Test fun draftFromPackage() {
        val config = SpecConfig.bundled()
        val material = repository.material(ASA)
        val pkg = repository.packages(ASA).single()
        val values = DraftMapper.toSection(material, pkg, "Prusament", config).let {
            assertTrue(SectionCodec.encode(config.main, it).isNotEmpty())
            it.values
        }
        val asa = config.main.byName("material_type")!!.enumItems!!.entries.single { it.value == "ASA" }.key
        assertEquals(FieldValue.EnumV(asa), values["material_type"])
        assertEquals(FieldValue.IntV(250), values["min_print_temperature"])
        assertEquals(FieldValue.Num(800.0), values["nominal_netto_full_weight"])
        assertEquals(FieldValue.Num(800.0), values["actual_netto_full_weight"])
        assertEquals(FieldValue.Num(277.0), values["empty_container_weight"])
        assertArrayEquals(byteArrayOf(0x29, 0x28, 0x24, 0xff.toByte()), (values["primary_color"] as FieldValue.Rgba).value)
        assertFalse(values.keys.any { it.endsWith("_uuid") })
    }

    @Test fun draftDropsUnknownEnumItemsAndInvalidValues() {
        val config = SpecConfig.bundled()
        val material = repository.material(ASA).copy(
            type = "unknown",
            fieldsJson = """{"tags":["uv_resistant","unknown"],"density":"invalid","no_such_field":1}""",
        )
        val section = DraftMapper.toSection(material, null, "é".repeat(16), config)
        val uvResistant = config.main.byName("tags")!!.enumItems!!.entries.single { it.value == "uv_resistant" }.key
        assertEquals(FieldValue.EnumArr(listOf(uvResistant)), section.values["tags"])
        assertTrue(listOf("material_type", "density", "brand_name", "no_such_field").none(section.values::containsKey))
        assertTrue(SectionCodec.encode(config.main, section).isNotEmpty())
    }
}
