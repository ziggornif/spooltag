package io.github.ziggornif.spooltag.opt.spec

import java.io.File
import java.io.InputStream
import java.util.Locale
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings

class SpecConfig(val mimeType: String, val meta: FieldSet, val main: FieldSet, val aux: FieldSet) {
    companion object {
        private val bundledConfig by lazy {
            load("config_nfcv.yaml") { name ->
                requireNotNull(SpecConfig::class.java.getResourceAsStream("/opt-spec/data/$name")) {
                    "Missing bundled OpenPrintTag spec file $name"
                }
            }
        }

        fun bundled(): SpecConfig = bundledConfig

        fun fromConfigFile(path: File): SpecConfig {
            val directory = path.absoluteFile.parentFile
            return load(path.name) { directory.resolve(it).inputStream() }
        }

        private fun load(configName: String, open: (String) -> InputStream): SpecConfig {
            val yaml = Load(LoadSettings.builder().build())
            fun read(name: String): Any? = open(name).use { yaml.loadFromInputStream(it) }
            fun rows(name: String): List<Map<*, *>> =
                (read(name) as List<*>).map { it as Map<*, *> }.filter { it["deprecated"] != true }

            val config = read(configName) as Map<*, *>
            fun fieldSet(property: String): FieldSet {
                val name = config[property] as String? ?: return FieldSet(emptyList())
                return FieldSet(rows(name).map { row ->
                    val itemsFile = row["items_file"] as String?
                    val enumItems = itemsFile?.let {
                        val indexField = row["index_field"] ?: "key"
                        val nameField = row["name_field"] ?: "name"
                        rows(it).associate { item -> item[indexField].toString().toInt() to item[nameField].toString() }
                    }
                    FieldDef(
                        key = row["key"].toString().toInt(),
                        name = row["name"] as String,
                        type = FieldType.valueOf((row["type"] as String).uppercase(Locale.ROOT)),
                        required = when (row["required"]) {
                            true -> Required.YES
                            "recommended" -> Required.RECOMMENDED
                            else -> Required.NO
                        },
                        maxLength = (row["max_length"] as Number?)?.toInt(),
                        category = row["category"] as String?,
                        enumItems = enumItems,
                    )
                })
            }

            return SpecConfig(
                config["mime_type"] as String,
                fieldSet("meta_fields"),
                fieldSet("main_fields"),
                fieldSet("aux_fields"),
            )
        }
    }
}
