# spooltag v1 Implementation Plan

> **Execution:** each task is dispatched to a Codex worker (see `AGENTS.md`) with this plan and `BRIEF.md`; Claude reviews each delivery. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Native Android app that writes, reads, updates (aux region) and reuses OpenPrintTag NFC-V tags, starting from an embedded, synced snapshot of openprinttag-database.

**Architecture:** Three Gradle modules. `:opt-core` is a pure-Kotlin JVM library holding the whole OpenPrintTag format (CBOR subset, field registry loaded from the spec YAML, NDEF/TLV container, regions, update diff, UUIDs), validated byte-for-byte against the spec vectors. `:tools:db-snapshot` is a JVM CLI that converts the database YAML into a compact SQLite file, embedded in the APK at build time and republished daily by CI as a GitHub release asset. `:app` is the Android app (Compose): ISO 15693 transport over `NfcV`, tag operations built on `:opt-core`, material library on the SQLite snapshot, UI.

**Tech Stack:** Kotlin (JDK 17 toolchain), Gradle version catalog, AGP, Jetpack Compose + Material 3, Navigation Compose, WorkManager, OkHttp, snakeyaml-engine, sqlite-jdbc (tool only), JUnit 5 (JVM modules), JUnit 4 + Robolectric (app), MockWebServer. Pin the latest stable versions at implementation time in `gradle/libs.versions.toml`.

**Spec:** `BRIEF.md` (scope, done criteria). Format reference: `third_party/openprinttag-specification/docs_src/nfc_data_format.md`, `nfc_technical_details.md`, and the Python reference implementation `utils/fields.py`, `utils/record.py`, `utils/nfc_initialize.py` (the vectors were produced by it; when the prose and the Python disagree on bytes, the Python wins).

## Global Constraints

- License: **MIT** (owner decision 2026-11-26). Copyright holder: spooltag contributors.
- `minSdk = 29` (Android 10) (owner decision). `compileSdk` = API 37.2, the latest stable platform installed (`platforms/android-37.2`): AGP DSL `compileSdk { version = release(37) { minorApiLevel = 2 } }`. `targetSdk = 37`. Do not download other platforms.
- Local toolchain (checked 2026-11-26): `ANDROID_HOME=~/Library/Android/sdk`, build-tools 37.0.0, platform-tools 37.0.3, cmdline-tools 23.0, JDK 21 for Gradle, JDK 17 available for the toolchain. No device/emulator: all automated tests run on JVM/Robolectric.
- Distribution: signed APK attached to GitHub Releases by CI (owner decision). No proprietary dependency (no Google Play Services, Firebase, analytics) so F-Droid stays possible later.
- Database source: spooltag-owned SQLite snapshot built from the database YAML; app embeds one at build and syncs from `https://github.com/ziggornif/spooltag/releases/download/db-snapshot/` (owner decision). The `database.openprinttag.org/api/*.json` files are SPA prerenders, not a contract: never call them.
- Package / applicationId: `io.github.ziggornif.spooltag`.
- External sources are git submodules, pinned: `third_party/openprinttag-specification` @ `979482192cd38f98066d4e64377c224d47810b14`, `third_party/openprinttag-database` @ `723ed1864210889c7c1e4f0bc5466a5f48c592f9`. Never edit them.
- dector/openprinttag-mobile is MIT (checked): may be read for inspiration, credit it in README if code is adapted. Its encoder is not vector-verified: do not copy format logic from it.
- Format rules that are non-negotiable (BRIEF "Contraintes"): an update writes only changed blocks, keeps unknown fields, never moves the NDEF record, never changes region offsets/sizes or the meta section.
- Target tag: ICODE SLIX2 (NFC-V / ISO 15693). Reference phone: Fairphone 6.
- UI copy in French (owner's language); code, comments, commits in English.

## Review Focus

1. **Tag pulled away mid-write** → the user expects either the old content or the new one. Every write is followed by a read-back; on mismatch or `TagLostException` the app says "Écriture incomplète, repose le téléphone sur le tag" and the retry rewrites the same target image (idempotent). Test in Task 6.
2. **Draft too big for the main region** (long names, 16 tags, 5 secondary colours, LAB + RAL) → refused before any NFC I/O, with the encoded size vs region size. Test in Task 4 (`encodeRejectsOversizedSection`) and Task 9 (form shows error, write button disabled).
3. **Tag written by another tool**: URI record before the OPT record, 2-byte TLV length, non-canonical or definite-length maps, padding garbage after a section, no aux region → read works; aux update on a tag without aux region is refused with a clear message, never "creates" one. Tests in Task 4 and Task 6.
4. **Unsupported tag** (NFC-A NTAG from PrintTag-Web, NFC-V smaller than the minimum layout) → "Tag non supporté" with the detected type, no write. Test in Task 6.
5. **Snapshot sync failure** (offline, 404, truncated download, bad sha256, newer schema) → the current database stays in use, search keeps working, settings show the error. Test in Task 8.

---

## File Structure

```
settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml
LICENSE (MIT), README.md, .gitmodules, .github/workflows/{ci.yml,db-snapshot.yml,release.yml}
third_party/openprinttag-specification/   (submodule)
third_party/openprinttag-database/        (submodule)
opt-core/src/main/kotlin/io/github/ziggornif/spooltag/opt/
  cbor/CborWriter.kt        encoder subset + canonical map sort + compact numbers
  cbor/CborReader.kt        decoder subset, raw item slicing
  cbor/Half.kt              float16 <-> float conversion
  spec/SpecConfig.kt        loads config_nfcv.yaml + field files (bundled or directory)
  spec/FieldDef.kt          field types, enums
  spec/FieldValue.kt        typed values
  section/SectionCodec.kt   CBOR map <-> known values + unknown raw entries
  container/TagImage.kt     CC/TLV/NDEF parse + initialize
  container/OptRecord.kt    regions, read, update, reuse
  container/BlockDiff.kt
  Uuids.kt                  UUIDv5 derivation
opt-core/src/test/kotlin/...  VectorTest.kt, CborTest.kt, SectionCodecTest.kt, ...
tools/db-snapshot/src/main/kotlin/.../SnapshotBuilder.kt, Main.kt
tools/db-snapshot/src/test/resources/mini-db/   fixture YAML tree
app/src/main/kotlin/io/github/ziggornif/spooltag/
  nfc/Iso15693.kt          command builders/parsers
  nfc/TagTransport.kt      interface + NfcVTransport
  nfc/TagSession.kt        read / writeNew / updateAux / reuse
  data/MaterialRepository.kt, data/DraftMapper.kt, data/SnapshotSync.kt, data/SyncWorker.kt
  draft/TagDraft.kt        draft + baseline + deviations
  ui/...                   screens (Task 9, 10)
app/src/test/...           JVM/Robolectric tests, FakeSlix2Tag.kt
docs/acceptance.md         on-device checklist (Task 11)
```

---

### Task 1: Project scaffolding

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, Gradle wrapper, `opt-core/build.gradle.kts`, `tools/db-snapshot/build.gradle.kts`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/kotlin/.../MainActivity.kt` (empty Compose screen "spooltag"), `LICENSE`, `.gitmodules`, `.gitignore`, `.github/workflows/ci.yml`
- Test: `opt-core/src/test/kotlin/.../SmokeTest.kt`

**Interfaces:**
- Produces: modules `:opt-core` (kotlin-jvm, JUnit 5), `:tools:db-snapshot` (kotlin-jvm + `application`), `:app` (Android, depends on `:opt-core`). `:opt-core` `processResources` copies `third_party/openprinttag-specification/data/**` to resource path `opt-spec/data/`. A test-only system property `spec.dir` = absolute path of `third_party/openprinttag-specification` is set on `:opt-core` tests.

- [ ] **Step 1:** Add both submodules at the pinned commits (Global Constraints).
- [ ] **Step 2:** Write `SmokeTest.specResourcesBundled`: asserts `javaClass.getResource("/opt-spec/data/main_fields.yaml") != null` and `File(System.getProperty("spec.dir"), "tests/encode_decode/01_data.bin").length() == 312L`.
- [ ] **Step 3:** Run `./gradlew :opt-core:test` → FAIL (no build yet), then create the Gradle setup until it passes.
- [ ] **Step 4:** Manifest: `<uses-permission android:name="android.permission.NFC"/>`, `<uses-permission android:name="android.permission.INTERNET"/>`, `<uses-feature android:name="android.hardware.nfc" android:required="true"/>`.
- [ ] **Step 5:** `ci.yml`: on push/PR, checkout with `submodules: recursive`, JDK 17, `./gradlew build` (runs all tests + lint, assembles debug).
- [ ] **Step 6:** Verify `./gradlew build` green locally. Commit `chore: scaffold gradle project`.

---

### Task 2: CBOR subset

**Files:**
- Create: `opt-core/.../cbor/CborWriter.kt`, `CborReader.kt`, `Half.kt`
- Test: `opt-core/src/test/.../cbor/CborTest.kt`

**Interfaces:**
- Produces:
  - `class CborWriter { fun uint(v: Long); fun int(v: Long); fun bytes(b: ByteArray); fun text(s: String); fun bool(b: Boolean); fun raw(b: ByteArray); fun number(v: Double); fun beginArray(size: Int?); fun beginMap(size: Int?); fun end(); fun toByteArray(): ByteArray }` — `size == null` means indefinite (`0x9F`/`0xBF` … `0xFF`); `end()` emits `0xFF` only for indefinite containers.
  - `fun compactNumber(v: Double): CompactNumber` (sealed: `IntNum(Long)`, `F16(Double)`, `F32(Double)`, `F64(Double)`), used by `number()`.
  - `fun canonicalOrder(entries: List<Pair<ByteArray, ByteArray>>): List<Pair<ByteArray, ByteArray>>` — sorts encoded keys by (length, then unsigned bytewise), RFC 7049 §3.9.
  - `class CborReader(data: ByteArray, offset: Int = 0) { val position: Int; fun peekType(): CborType; fun readRawItem(): ByteArray; fun readValue(): CborValue }` — `CborValue` sealed: `UInt`, `NInt`, `Bytes`, `Text`, `Array(List)`, `Map(List<Pair<CborValue,CborValue>>)`, `Float(Double)`, `Bool`, `Null`, `Tagged(tag: Long, value: CborValue)`, `Simple(value: Int)` (undefined `f7`, `e0`–`f3`, `f8 xx`). Supports definite and indefinite arrays/maps/strings, half/single/double floats, tags and simple values, so `readRawItem()` can skip any well-formed item (spec §3.1: unknown keys of any type SHALL be skipped). Throws `CborException` only on truncation or malformed input (reserved additional info 28–30, stray break).
  - `object Half { fun toHalfBits(d: Double): Int /* round-half-even */; fun fromHalfBits(bits: Int): Double }`

`compactNumber` reproduces `CompactFloat` in `utils/fields.py` exactly:
```
if v is integer            -> IntNum
elif |v - f16(v)| < 0.001  -> F16(f16(v))
elif |v - f32(v)| < 0.001  -> F32(f32(v))
else                       -> F64(v)
```
then the float is written in its shortest exact form (an `F32` value that is exactly representable in f16 is written as f16, as cbor2 canonical does).

- [ ] **Step 1: Write failing tests** (hex from `tests/encode_decode/01_info.yaml` raw_data):
  - `numberDensity`: `number(1.24)` → `f93cf6`
  - `numberLab`: array of `number(50.0), number(11.3), number(129.3)` with `beginArray(3)` → `831832fa4134cccdfa43014ccd`
  - `uintSizes`: 23→`17`, 24→`1818`, 1000→`1903e8`, 8594173675001→`1b000007d0fcab45f9`
  - `indefiniteArray`: `[23, 9429]` indefinite → `9f171924d5ff`
  - `canonicalOrderSortsByLengthThenBytes`: keys `19ffff`, `181b`, `08`, `181c` → `08`, `181b`, `181c`, `19ffff`
  - `readRawItemReturnsExactBytes`: `readRawItem()` on `fb4014666666666666` returns those 9 bytes and leaves `position == 9`
  - `readerHandlesIndefiniteMapAndTrailingZeros`: main raw_data of vector 01 decodes to a map of 28 entries; `position` stops right after the `ff` (176 bytes)
  - `halfRoundTrip`: `fromHalfBits(toHalfBits(1.24)) == 1.240234375`
- [ ] **Step 2:** `./gradlew :opt-core:test --tests '*CborTest*'` → FAIL.
- [ ] **Step 3:** Implement the three files.
- [ ] **Step 4:** Run → PASS. Commit `feat(opt-core): cbor subset with compact numbers`.

---

### Task 3: Spec field registry and section codec

**Files:**
- Create: `opt-core/.../spec/SpecConfig.kt`, `FieldDef.kt`, `FieldValue.kt`, `section/SectionCodec.kt`, `Uuids.kt`
- Test: `SectionCodecTest.kt`, `UuidsTest.kt`

**Interfaces:**
- Consumes: Task 2 `CborWriter`, `CborReader`, `canonicalOrder`, `compactNumber`.
- Produces:
  - `class SpecConfig(val mimeType: String, val meta: FieldSet, val main: FieldSet, val aux: FieldSet) { companion object { fun bundled(): SpecConfig; fun fromConfigFile(path: java.io.File): SpecConfig } }` — parses `config_nfcv.yaml`-shaped files; field and enum files resolved relative to the config file (bundled: classpath `opt-spec/data/`).
  - `class FieldSet(val fields: List<FieldDef>) { fun byKey(k: Int): FieldDef?; fun byName(n: String): FieldDef? }`. Deprecated rows are skipped.
  - `data class FieldDef(val key: Int, val name: String, val type: FieldType, val required: Required /* NO, RECOMMENDED, YES */, val maxLength: Int?, val category: String?, val enumItems: Map<Int, String>?)`; `enum class FieldType { BOOL, INT, NUMBER, STRING, ENUM, ENUM_ARRAY, TIMESTAMP, COLOR_RGBA, COLOR_LAB, UUID }`. Enum names come from `name_field` when set (`material_type` uses `abbreviation`), else `name`.
  - `sealed interface FieldValue`: `Bool(Boolean)`, `IntV(Long)`, `Num(Double)`, `Str(String)`, `EnumV(Int)`, `EnumArr(List<Int>)`, `Timestamp(Long)`, `Rgba(ByteArray /* 3 or 4 */)`, `Lab(Double, Double, Double)`, `UuidV(java.util.UUID)`. Enums are stored as integer keys so unknown items (0..65535) survive.
  - `data class RawEntry(val key: ByteArray, val value: ByteArray)`
  - `data class Section(val values: Map<String, FieldValue>, val unknown: List<RawEntry>, val untouchedRaw: Map<String, RawEntry>)` — `untouchedRaw` keeps original bytes of known fields so re-encoding an unchanged field never alters it.
  - `object SectionCodec { fun decode(fields: FieldSet, region: ByteArray): DecodedSection; fun encode(fields: FieldSet, section: Section, indefinite: Boolean = true): ByteArray }`, `data class DecodedSection(val section: Section, val usedSize: Int, val invalidKeys: List<Int>)`. Decode: first CBOR item only (trailing bytes ignored); a known key whose value does not match its type goes to `unknown` and to `invalidKeys` (spec 3.2: invalid data SHALL be preserved). An empty region or a region not starting with a map decodes to an empty section with `usedSize = 0` and a `corrupt` flag (add `val corrupt: Boolean`).
  - Encode rules (from `utils/fields.py`): map indefinite when `indefinite`, entries in `canonicalOrder` (known + unknown together); `NUMBER` via `compactNumber`; `ENUM_ARRAY` as indefinite array when `indefinite`; `COLOR_LAB` always definite `0x83` with compact numbers; `COLOR_RGBA`, `UUID` as byte strings; `STRING` max length checked on UTF-8 bytes, `ENUM_ARRAY` on item count → `FieldValidationException(fieldName, reason)`.
  - `object Uuids { fun brand(brandName: String): UUID; fun material(brandUuid: UUID, materialName: String): UUID; fun pkg(brandUuid: UUID, gtin: Long): UUID; fun instance(nfcUidMsbFirst: ByteArray): UUID }` — UUIDv5 (SHA-1), namespaces from `nfc_data_format.md` §3.2.1, numbers as decimal strings, UUIDs as 16 binary bytes.

- [ ] **Step 1: Write failing tests**
  - `UuidsTest.vector01`: brand "Prusament" → `ae5ff34e-298e-50c9-8f77-92a97fb30b09`; material "PLA Prusa Galaxy Black" → `1aaca54a-431f-5601-adf5-85dd018f487f`; gtin 8594173675001 → `6e0aece2-1daf-5f2a-ba20-697968ec7d14`; uid `E0040108662F6FBC` → `bf63e92d-9ca5-53d7-9fab-ffdd0240c585`.
  - `SectionCodecTest.encodesVector01Main`: build the `Section` from `01_input.yaml` `data.main` (test helper `fun sectionFromYaml(fields: FieldSet, map: Map<String, Any?>): Section` lives in test sources, converts YAML names/values, `"#rrggbbaa"` → `Rgba`, enum names → keys) → encode → equals `01_info.yaml` `raw_data.main` truncated to `regions.main.used_size` (176 bytes).
  - `decodePreservesUnknownRaw`: decode vector 05 main raw_data → `unknown` contains `181b`/`fb4014666666666666` and `19ffff`/`6474657374` verbatim; re-encode equals the original 31 used bytes.
  - `unknownEnumItemSurvives`: vector 05 tags decode to `EnumArr([23, 9429])`.
  - `decodeIgnoresTrailingGarbage`: main bytes + `deadbeef` → same section, `usedSize` unchanged.
  - `definiteMapFromOtherToolDecodes`: `a2 08 00 0a 63 504c41` decodes to class FFF, name "PLA".
  - `invalidTypeKeptAsUnknown`: `bf 0a 01 ff` (material_name as int) → `invalidKeys == [10]`, re-encoded bytes keep `0a01`.
  - `encodeRejectsTooLongString`: brand_name of 32 ASCII chars → `FieldValidationException("brand_name", …)`.
- [ ] **Step 2:** Run `./gradlew :opt-core:test` → FAIL.
- [ ] **Step 3:** Implement. YAML parsing with snakeyaml-engine.
- [ ] **Step 4:** Run → PASS. Commit `feat(opt-core): field registry, section codec, uuid derivation`.

---

### Task 4: Tag image, regions, update and reuse — vector-verified

**Files:**
- Create: `opt-core/.../container/TagImage.kt`, `OptRecord.kt`, `BlockDiff.kt`, `opt-core/.../SanityCheck.kt`
- Test: `VectorTest.kt` (parameterized over `tests/encode_decode/*_input.yaml`), `OptRecordTest.kt`

**Interfaces:**
- Consumes: Task 3 `SpecConfig`, `SectionCodec`, `Section`.
- Produces:
  - `object TagImage { fun initialize(config: SpecConfig, sizeBytes: Int, auxRegionSize: Int? = 32, blockSize: Int = 4, ndefUri: String? = null): ByteArray }` — exact port of `utils/nfc_initialize.py` (CC `E1 40 size/8 01`, TLV `03` with 1- or 3-byte length, optional NDEF URI record first with URI prefix abbreviation, OPT MIME record (short or long payload length), meta definite map `{2: aux_offset}` only, aux offset aligned down to `blockSize` in absolute tag coordinates, empty main `a0` and aux `a0`, `FE` terminator, zero fill).
  - `class OptRecord private constructor(...) { val image: ByteArray; val payloadOffset: Int; val main: RegionRef; val aux: RegionRef?; val uri: String?; fun readMain(): DecodedSection; fun readAux(): DecodedSection?; fun withMain(section: Section): OptRecord; fun withAux(section: Section): OptRecord; fun reused(newMain: Section): OptRecord; companion object { fun parse(image: ByteArray, config: SpecConfig): OptRecord } }`
    - `data class RegionRef(val absoluteOffset: Int, val size: Int)`
    - `parse`: CC magic `E1` (4-byte CC only, else `UnsupportedTagFormat`), walk TLVs (skip `00` NULL TLV, skip non-`03` TLVs, `FE` ends), decode NDEF records (short/long, ID length flag, chunked → `UnsupportedTagFormat`), find type `application/vnd.openprinttag`, regions per `utils/record.py` `_setup_regions`. No OPT record → `NoOptRecord`. Region > 512 B → `UnsupportedTagFormat`.
    - `withMain`/`withAux`: encode with `indefinite = true`, `EncodedTooLarge(region, encoded, available)` if it does not fit, then zero the region and copy (same as `Region.update` in `record.py`). Nothing outside the region changes.
    - `reused(newMain)`: spec §3.4 — aux region becomes `a0` + zeros (if present), main region written with `newMain`; meta, NDEF header, other records untouched.
  - `fun diffBlocks(old: ByteArray, new: ByteArray, blockSize: Int): List<Int>` — indices of blocks whose bytes differ.

- [ ] **Step 1: Write failing tests**
  - `VectorTest` for each `NN` (01–05, including 03): `initialize(bundled, 312, 32, 4, test_config.uri)` then `withMain(sectionFromYaml(data.main + unknown_fields.main))` (and `withAux` when `data.aux` present) → `image` equals `NN_data.bin` byte for byte. Vector 03 encodes fine; its `expect_success: false` comes from the semantic checks (`SanityCheck`, Step 3 below), which must return exactly the 7 errors listed in `03_info.yaml` `opt_check.errors`.
  - `VectorTest.decode`: `parse(NN_data.bin).readMain()` values equal `NN_info.yaml` `data.main` (numbers compared after rounding to 3 decimals, as `CompactFloat.decode`), `payloadOffset`/region offsets/sizes equal `regions.*.absolute_offset`/`size`.
  - `unknownConfigRoundTrip`: with `SpecConfig.fromConfigFile(spec.dir/tests/specific/unknown_config.yaml)`, init + write `unknown_data.yaml` → equals `specific/unknown_data_1.bin`; then parse that bin with **bundled** config, `withMain(main + material_class=FFF)` → equals `specific/unknown_data_2.bin`.
  - `auxUpdateTouchesOnlyAuxBlocks`: from vector 01, `withAux(consumed_weight=120)` → every index from `diffBlocks` lies inside the aux region blocks.
  - `reusedKeepsUriAndMeta`: vector 01 → `reused(PLA generic)` → bytes before main region identical, `uri == "https://3dtag.org/s/334c54f088"`, aux decodes to empty.
  - `encodeRejectsOversizedSection`: main with 63-char name, 16 tags, 5 secondary colours, LAB, RAL, all temperatures on a 312 B image → `EncodedTooLarge` with `available == 206`.
  - `parseOtherToolLayouts`: hand-built images with (a) 3-byte TLV length, (b) a `00` NULL TLV before the NDEF TLV, (c) no aux region → parse OK; (c) has `aux == null`.
  - `parseRejectsNonOpt`: CC + NDEF with only a URI record → `NoOptRecord`.
  - `sanityCheckVector03`: `SanityCheck.check(parse(03_data.bin).readMain().section)` → the 7 relation errors of `03_info.yaml` (field pairs), and no errors for vectors 01, 02, 04, 05.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement, plus `object SanityCheck { fun check(main: Section): List<RelationError>; fun missingRequired(fields: FieldSet, main: Section): List<String> }` in `opt-core/.../SanityCheck.kt`, porting the `check_relation` calls of `utils/opt_check.py` (all field groups listed there, pairwise `a <= b` in list order) and `required: true` fields (`material_class`). `data class RelationError(val fieldA: String, val fieldB: String)`.
- [ ] **Step 4:** Run `./gradlew :opt-core:test` → all PASS, including the 5 vectors and both `specific/unknown_data_*` files. Commit `feat(opt-core): tag image, regions, update and reuse`.

---

### Task 5: Database snapshot tool and CI publication

**Files:**
- Create: `tools/db-snapshot/src/main/kotlin/io/github/ziggornif/spooltag/dbsnapshot/{Main.kt,SnapshotBuilder.kt,Schema.kt}`, `tools/db-snapshot/src/test/resources/mini-db/**` (3 brands incl. `prusament`, ~6 materials, packages, 1 container, `manifest.yaml`), `.github/workflows/db-snapshot.yml`
- Modify: `app/build.gradle.kts` (asset generation)
- Test: `SnapshotBuilderTest.kt`

**Interfaces:**
- Produces:
  - CLI: `db-snapshot --db <openprinttag-database dir> --spec <spec dir> --out <file.db> [--manifest-out <snapshot.json>]`.
  - SQLite schema, `PRAGMA user_version = 1` (= `SNAPSHOT_SCHEMA_VERSION`):
    - `meta(key TEXT PRIMARY KEY, value TEXT)` with `data_hash`, `last_modified` (from database `data/manifest.yaml`), `built_at` (ISO-8601 UTC), `spec_commit`, `db_commit`.
    - `brand(slug TEXT PRIMARY KEY, uuid TEXT, name TEXT NOT NULL)`
    - `material(slug TEXT PRIMARY KEY, uuid TEXT, brand_slug TEXT NOT NULL, name TEXT NOT NULL, class TEXT, type TEXT, abbreviation TEXT, primary_color TEXT, fields_json TEXT NOT NULL)` — `fields_json` holds the material's tag-relevant data flattened to **spec main-field names**: every `properties.*` key that is a main field, `transmission_distance`, `tags`, `certifications`, `primary_color` (from `primary_color.color_rgba`), `primary_color_lab` (`color_lab`), `primary_color_ral` (`color_ral`), `secondary_color_0..4` (from `secondary_colors[i].color_rgba`), `brand_specific_material_id` (`brand_specific_id`). Unknown keys dropped, photos dropped.
    - `package(slug TEXT PRIMARY KEY, uuid TEXT, material_slug TEXT NOT NULL, gtin INTEGER, fields_json TEXT NOT NULL)` — spec names: `gtin`, `nominal_netto_full_weight`, `filament_diameter`, `nominal_full_length`, `brand_specific_package_id`, plus container fields mapped `empty_weight→empty_container_weight`, `width→container_width`, `outer_diameter→container_outer_diameter`, `inner_diameter→container_inner_diameter`, `hole_diameter→container_hole_diameter`.
    - `material_fts` FTS4 table on (`name`, `brand_name`, `type`) with `unicode61 remove_diacritics=1` tokenizer, rowid = material rowid.
    - Generic templates: brand `slug = 'spooltag-generic'`, `name = 'Générique'`, one material per `material_type_enum.yaml` item (`name = "<abbreviation> générique"`, `class = FFF`, `type = abbreviation`, `fields_json` = `default_properties` filtered to main-field names, `material_type`). No UUID for these.
  - `snapshot.json`: `{"schema_version":1,"data_hash":…,"built_at":…,"sha256":"<of materials.db.gz>","size":<bytes>,"file":"materials.db.gz"}`.
  - Gradle: `:app` task `generateMaterialsDb` runs the tool on the submodules into `app/build/generated/snapshot/assets/materials.db` (registered as an assets source dir, up-to-date check on submodule commits).

- [ ] **Step 1: Write failing tests** on `mini-db`:
  - `brandsAndCounts`: 3 brands + 1 generic, material and package counts match fixture.
  - `materialFieldsUseSpecNames`: `prusament-asa-jet-black` `fields_json` has `min_print_temperature = 250`, `primary_color = "#292824ff"`, `transmission_distance = 0.4`, `tags` contains `uv_resistant`, no `photos`.
  - `packageMergesContainer`: `prusament-asa-jet-black-800-spool` has `gtin 8594173675216`, `nominal_netto_full_weight 800`, `empty_container_weight 277`, `container_outer_diameter 200`.
  - `ftsFindsWithoutAccents`: FTS `MATCH 'asa jet*'` returns the material; `'generique'` matches "PLA générique".
  - `genericTemplatesFromSpec`: 43 generic materials (one per enum item); PLA has `density 1.24`, `max_print_temperature 220`.
  - `userVersionIs1`.
- [ ] **Step 2:** Run `./gradlew :tools:db-snapshot:test` → FAIL. Implement. → PASS.
- [ ] **Step 3:** Run the tool on the full submodule; record output size and build time in the commit body. Expectation: `.db` under 30 MB, `.gz` under 10 MB. If larger, drop `fields_json` whitespace and keys with null values before asking the owner.
- [ ] **Step 4:** `db-snapshot.yml`: daily cron `0 3 * * *` + `workflow_dispatch`; checkout with submodules, `git -C third_party/openprinttag-database pull origin main`, run tool, gzip, compute sha256, upload `materials.db.gz` and `snapshot.json` to the release tagged `db-snapshot` (create if missing, `gh release upload --clobber`), skip upload when `data_hash` equals the published one.
- [ ] **Step 5:** `./gradlew :app:assembleDebug` → APK contains `assets/materials.db`. Commit `feat(tools): database snapshot builder and daily publication`.

---

### Task 6: NFC-V transport and tag operations

**Files:**
- Create: `app/.../nfc/Iso15693.kt`, `nfc/TagTransport.kt`, `nfc/TagSession.kt`, `nfc/TagErrors.kt`, `ui/debug/RawReadScreen.kt` (+ entry in `MainActivity`)
- Test: `app/src/test/.../nfc/FakeSlix2Tag.kt`, `TagSessionTest.kt`, `Iso15693Test.kt`

**Interfaces:**
- Consumes: Task 4 `TagImage`, `OptRecord`, `diffBlocks`; Task 3 `Section`, `SpecConfig`, `Uuids`.
- Produces:
  - `interface TagTransport { val uidLsbFirst: ByteArray; fun transceive(cmd: ByteArray): ByteArray }`; `class NfcVTransport(tag: android.nfc.Tag) : TagTransport` wraps `NfcV` (connect, timeout 1000 ms). `fun Tag.toTransportOrNull(): TagTransport?` returns null when `NfcV` is not in `techList`.
  - `Iso15693` command builders, all **addressed + high data rate** (flags `0x22`, then command, [IC mfr `0x04` for custom], UID LSB-first as given by `Tag.getId()`, params):
    - `getSystemInfo` `0x2B` → `SystemInfo(blockSize: Int, blockCount: Int, icReference: Int?)`
    - `readMultipleBlocks` `0x23` (first block, count−1), chunks of ≤ 32 blocks; fallback `readSingleBlock` `0x20` if `0x23` errors
    - `writeSingleBlock` `0x21`
    - `getMultipleBlockSecurityStatus` `0x2C`
    - SLIX2 custom: `getRandomNumber` `0xB2` → 2 bytes; `setPassword` `0xB3` with password id `0x02` (write) and `pwd XOR [r0, r1, r0, r1]`.
    - Response byte 0 = flags; bit 0 set → `TagCommandError(code = response[1])`.
  - `class TagSession(transport: TagTransport, config: SpecConfig) { fun read(): TagContent; fun writeNew(main: Section): WriteResult; fun updateAux(aux: Section): WriteResult; fun reuse(newMain: Section, password: ByteArray?): WriteResult }`
    - `data class TagContent(val uidMsbFirst: ByteArray, val image: ByteArray, val record: OptRecord?, val blank: Boolean, val protection: Protection, val lockedBlocks: Set<Int>)`; `enum class Protection { NONE, IRREVERSIBLE, PROTECT_PAGE_UNLOCKABLE, UNKNOWN }` from main field `write_protection` (absent → `NONE`).
    - `blank` = no CC magic or no OPT record.
    - Image size for init: `usable = blockCount * blockSize`; **SLIX2** (UID MSB-first starts `E0 04 01`, or ICRef matches SLIX2) → `312` (the spec vector layout); other NFC-V → `floor(usable / 8) * 8` capped at 2040; below 64 B → `UnsupportedTag`.
    - `writeNew`: only on `blank`; `TagImage.initialize(size, 32, blockSize, null)` + `withMain(main)`; no `instance_uuid` (first use, spec §3.2.0.2).
    - `updateAux`: requires record with `aux != null` else `NoAuxRegion`; writes only `diffBlocks` indices.
    - `reuse`: `IRREVERSIBLE` → `TagNotReusable` without any I/O write; `PROTECT_PAGE_UNLOCKABLE` and `password == null` → `PasswordRequired`; with password → `getRandomNumber` + `setPassword` first, failure → `WrongPassword`. New main gets a fresh `instance_uuid` (UUIDv4, spec §3.2.0.2). Writes `diffBlocks` of `record.reused(newMain)`.
    - Every write path: refuse if any target block is in `lockedBlocks` (`BlocksLocked`); **probe** by rewriting the first target block with its current bytes, rejection → `WriteRejected` with nothing changed; then write blocks in ascending order; then read back the written range; mismatch or `TagLostException` → `IncompleteWrite(targetImage)`, and calling the same operation again on that tag converges.
  - `sealed class TagError : Exception` with the names above + `UnsupportedTag(techs: List<String>)`, `NoOptRecord`, `EncodedTooLarge` (re-thrown from opt-core).
  - Debug screen "Lecture brute" (menu in `MainActivity`): reader mode, shows UID, system info, write_protection, lock status, hex dump and decoded main/aux. Ships early so the owner can answer open questions 2 (Prusament `write_protection`) and 3 (Fairphone 6 antenna) on hardware before the UI tasks.

`FakeSlix2Tag` (test): in-memory 80 × 4 B blocks, UID `E0040108662F6FBC`, implements the commands above, optional `lockedBlocks`, optional protect-page (blocks `< protectedBoundary` reject writes until correct password set), `loseAfterWrites: Int?` to simulate the tag leaving the field.

- [ ] **Step 1: Write failing tests**
  - `Iso15693Test.setPasswordXor`: random `[0x12,0x34]`, password `01 02 03 04` → params `02 13 36 11 30`.
  - `Iso15693Test.uidOrder`: `Tag.getId()` bytes `BC 6F 2F 66 08 01 04 E0` → `uidMsbFirst` `E0 04 01 08 66 2F 6F BC`.
  - `writeNewOnBlankMatchesOptCore`: blank fake + vector 01 main section → fake memory first 312 B equal `TagImage.initialize(bundled, 312, 32, 4, null)` + `withMain(section)` from opt-core (no URI, so not the vector file itself).
  - `writeNewRefusesNonBlank`.
  - `updateAuxWritesOnlyAuxBlocks`: count `0x21` commands, all addresses inside aux region; main bytes unchanged.
  - `updateAuxKeepsUnknownFields`: image from `specific/unknown_data_2.bin`-like aux with key `19ffdc` → still present after update.
  - `updateAuxWithoutAuxRegionFails`: → `NoAuxRegion`, zero writes.
  - `reuseIrreversibleNoWrite`, `reuseProtectedNeedsPassword`, `reuseWrongPasswordNoWrite`, `reuseProtectedWithPassword` (main rewritten, aux cleared, fresh `instance_uuid` present).
  - `lockedBlocksRefusedBeforeWrite`: zero `0x21` commands.
  - `tagLostMidWriteThenRetryConverges`: `loseAfterWrites = 3` → `IncompleteWrite`; new session on same fake → final memory equals target.
  - `unsupportedTag`: NFC-A-only tech list → `toTransportOrNull() == null`; 16-block NFC-V fake → `UnsupportedTag` on `writeNew`.
- [ ] **Step 2:** `./gradlew :app:testDebugUnitTest --tests '*nfc*'` → FAIL. Implement → PASS.
- [ ] **Step 3:** Commit `feat(app): nfc-v transport and tag operations`. Report to Claude that the debug screen is ready for owner hardware checks.

---

### Task 7: App data layer — repository, draft mapping, sync

**Files:**
- Create: `app/.../data/MaterialRepository.kt`, `data/DraftMapper.kt`, `data/SnapshotSync.kt`, `data/SyncWorker.kt`, `data/DatabaseHolder.kt`
- Test: `MaterialRepositoryTest.kt` (Robolectric, fixture DB built by the Task 5 tool from `mini-db` via a Gradle test-resource task), `SnapshotSyncTest.kt` (MockWebServer)

**Interfaces:**
- Consumes: Task 5 schema; Task 3 `Section`, `FieldValue`, `SpecConfig`.
- Produces:
  - `class DatabaseHolder(context)`: on first use copies `assets/materials.db` to `files/materials.db` (or keeps an installed one whose `built_at` is newer than the asset's), exposes `val db: SQLiteDatabase` (read-only), `fun swap(newFile: File)` (close, atomic rename, reopen), `fun info(): SnapshotInfo(builtAt, dataHash, materialCount)`.
  - `class MaterialRepository(holder) { fun brands(query: String): List<BrandRow>; fun materials(brandSlug: String?, query: String, limit: Int = 100): List<MaterialRow>; fun packages(materialSlug: String): List<PackageRow>; fun material(slug: String): MaterialRow }`. Query text: prefix match on each token via FTS (`token*`), generic brand listed first when `query` empty.
  - `object DraftMapper { fun toSection(material: MaterialRow, pkg: PackageRow?, brandName: String, config: SpecConfig): Section }` — fills `material_class`, `material_type` (enum key from abbreviation), `material_name`, `brand_name`, `material_abbreviation`, all `fields_json` + package fields, `actual_netto_full_weight = nominal_netto_full_weight`; for non-generic rows, writes no `*_uuid` (derivable). Values outside field type rules are dropped and logged, never crash.
  - `class SnapshotSync(holder, http: OkHttpClient, baseUrl: String = BuildConfig.SNAPSHOT_BASE_URL) { suspend fun syncNow(): SyncOutcome }` — GET `snapshot.json`; `schema_version != 1` → `Incompatible`; same `data_hash` → `UpToDate`; else download `.gz` to cache, check `size` and `sha256`, gunzip, open and check `user_version == 1`, `holder.swap`. Any failure → `Failed(reason)` and current DB untouched. Last outcome persisted in `SharedPreferences`.
  - `SyncWorker`: `PeriodicWorkRequest` 24 h, `NetworkType.UNMETERED`, unique name `db-sync`, `KEEP`; enqueued at app start.

- [ ] **Step 1: Write failing tests**
  - `firstLaunchSearchOffline`: fresh Robolectric context, no network → `materials(null, "asa jet")` returns `prusament-asa-jet-black`.
  - `genericFirstWhenEmptyQuery`.
  - `draftFromPackage`: ASA Jet Black + 800 g spool → section has `material_type` key of `ASA`, `min_print_temperature 250`, `nominal_netto_full_weight 800.0`, `empty_container_weight 277.0`, `primary_color` bytes `29 28 24 ff`, and `SectionCodec.encode` succeeds.
  - `syncSwapsOnNewHash`, `syncUpToDate`, `syncBadSha256KeepsOld`, `syncTruncatedKeepsOld`, `syncSchema2Incompatible`, `sync404Failed` — after each failure `materials(null,"asa")` still works.
- [ ] **Step 2:** Run → FAIL. Implement → PASS. Commit `feat(app): material repository and snapshot sync`.

---

### Task 8: Draft model with baseline and deviations

**Files:**
- Create: `app/.../draft/TagDraft.kt`, `draft/FieldSections.kt`
- Test: `TagDraftTest.kt`

**Interfaces:**
- Consumes: Task 3 `Section`, `FieldValue`, `SpecConfig`; Task 4 `EncodedTooLarge`.
- Produces:
  - `enum class DraftSection(val title: String, val fields: List<String>)` — UI groups (French titles): `IDENTITE` (brand_name, material_name, material_class, material_type, material_abbreviation, gtin, brand_specific_*_id, country_of_origin), `COULEURS` (primary_color, primary_color_lab, primary_color_ral, secondary_color_0..4, transmission_distance), `TEMPERATURES` (min/max_print, preheat, min/max_bed, chamber, min/max_chamber), `PHYSIQUE` (density, filament_diameter, hardness_shore_a/d, min_nozzle_diameter), `BOBINE` (nominal/actual_netto_full_weight, nominal/actual_full_length, empty_container_weight, container_width/outer/inner/hole_diameter), `SECHAGE` (drying_temperature, drying_time), `TAGS` (tags, certifications), `DATES` (manufactured_date, expiration_date). Fields not listed (SLA, UUIDs, write_protection) are kept but not shown.
  - `data class TagDraft(val baseline: Section, val current: Section) { fun deviations(): Set<String>; fun set(name: String, value: FieldValue?): TagDraft; fun resetSection(s: DraftSection): TagDraft; fun encodedSize(config: SpecConfig): Int; fun fits(regionSize: Int, config: SpecConfig): Boolean; fun problems(config: SpecConfig): List<String> }` — `problems` = `SanityCheck.missingRequired` + `SanityCheck.check` (Task 4) rendered in French; any problem blocks writing. — a field deviates when present in one and absent or different (numbers compared after `compactNumber`) in the other.
  - Manual fallback = a `TagDraft` whose baseline is a generic template (Task 7 `DraftMapper` on a `spooltag-generic` row).

- [ ] **Step 1: Write failing tests**: `noDeviationInitially`, `editTemperatureDeviates`, `sameValueAfterCompactIsNotDeviation` (1.24 vs 1.2402), `removeFieldDeviates`, `resetSectionClears`, `oversizedDraftDoesNotFit206`, `minAboveMaxIsProblem` (min_print 240 / max_print 210), `missingMaterialClassIsProblem`.
- [ ] **Step 2:** Run → FAIL. Implement → PASS. Commit `feat(app): tag draft with baseline deviations`.

---

### Task 9: UI — library and draft review

**Files:**
- Create: `app/.../ui/SpooltagApp.kt` (NavHost, theme), `ui/home/HomeScreen.kt`, `ui/library/{LibraryScreen.kt,LibraryViewModel.kt}`, `ui/draft/{DraftScreen.kt,DraftViewModel.kt,FieldEditors.kt}`
- Test: `LibraryViewModelTest.kt`, `DraftViewModelTest.kt`, `DraftScreenTest.kt` (Compose UI test under Robolectric)

**Interfaces:**
- Consumes: Task 7 `MaterialRepository`, `DraftMapper`; Task 8 `TagDraft`, `DraftSection`.
- Produces: routes `home`, `library`, `draft/{materialSlug}?package={packageSlug}`, and `DraftViewModel.draft: StateFlow<TagDraft>` consumed by Task 10's write flow through a shared `DraftStore` (singleton holding the draft being written).

Behaviour:
- Home: three actions "Écrire une bobine", "Lire un tag", "Réglages".
- Library: one search field (debounced 200 ms) over brands and materials; brand chips filter; result rows show colour swatch, material name, brand, type. Selecting a material with several packages asks "Quel conditionnement ?" (weight, diameter); zero packages → draft without package fields. Row "Saisie manuelle" at the top opens the generic templates list.
- Draft: one card per `DraftSection` with at least one field set, values read-only; "Modifier" per card toggles editors for that card only (text, number, colour hex with swatch, enum dropdown from `FieldDef.enumItems`, multi-select for tags/certifications, date picker for timestamps). Deviating fields show a marker dot and the base value in secondary text; "Rétablir" per card. Footer shows `encodedSize / 206 o`; above capacity the write button is disabled with "Trop de données pour le tag : retire des champs". `TagDraft.problems` are listed above the button and also disable it.
- Button "Écrire sur un tag" → Task 10 write route.

- [ ] **Step 1: Write failing tests**: `searchDebouncesAndFilters`, `multiplePackagesAsksChoice`, `manualEntryStartsFromGeneric`, `editingShowsDeviationMarker` (Compose: set max_print_temperature 230 → node with content description "Modifié" visible and "Base : 220"), `oversizedDisablesWrite`.
- [ ] **Step 2:** Run → FAIL. Implement → PASS. Commit `feat(app): material library and draft review screens`.

---

### Task 10: UI — tag flows and settings

**Files:**
- Create: `app/.../ui/nfc/{NfcReaderController.kt,ScanScreen.kt,TagOperationViewModel.kt}`, `ui/tag/{TagDetailsScreen.kt,AuxEditScreen.kt,ReuseFlow.kt,PasswordDialog.kt}`, `ui/settings/SettingsScreen.kt`
- Test: `TagOperationViewModelTest.kt` (with `FakeSlix2Tag`), `SettingsViewModelTest.kt`

**Interfaces:**
- Consumes: Task 6 `TagSession`, `TagError`, `toTransportOrNull`; Task 7 `SnapshotSync`, `DatabaseHolder.info`; Task 9 `DraftStore`, routes.
- Produces: routes `scan/{operation}` (`write`, `read`, `aux`, `reuse`), `tag`, `tag/aux`, `settings`.

Behaviour:
- `NfcReaderController`: `NfcAdapter.enableReaderMode(activity, cb, FLAG_READER_NFC_V or FLAG_READER_SKIP_NDEF_CHECK or FLAG_READER_NO_PLATFORM_SOUNDS, null)` while a scan route is visible; disabled otherwise. NFC off → banner with button to `Settings.ACTION_NFC_SETTINGS`. Operation runs on `Dispatchers.IO`; haptic feedback on success.
- Scan screen: "Approche le téléphone de la bobine", then progress, then result. Error copy per `TagError`:
  - `UnsupportedTag` → "Tag non supporté (NFC-V / ISO 15693 attendu, détecté : …)"
  - `IncompleteWrite` → "Écriture incomplète, repose le téléphone sur le tag" and stays in scan mode to retry with the same target
  - `TagNotReusable` → "Ce tag est verrouillé définitivement par le fabricant : il ne peut pas être réutilisé. Utilise un tag vierge."
  - `PasswordRequired` → password dialog (8 hex chars = 4 bytes, typed as printed on the spool) then rescan; `WrongPassword` → "Mot de passe refusé, rien n'a été écrit"
  - `NoAuxRegion` → "Ce tag n'a pas de zone auxiliaire : impossible d'y enregistrer le poids consommé"
  - `EncodedTooLarge`, `BlocksLocked`, `WriteRejected` → explicit message, always ending with "rien n'a été écrit" when no block changed.
- Write flow: scanning a non-blank tag during `write` offers "Ce tag contient déjà <matériau>. Le réutiliser ?" → `reuse` operation.
- Tag details (after `read`): brand, material, colour swatch, temperatures, weights, remaining weight = `actual_netto_full_weight` (else nominal) − `consumed_weight`, aux fields, protection status, count of unknown fields ("N champs inconnus conservés"), buttons "Mettre à jour le suivi" and "Réutiliser pour un autre matériau" (hidden when `IRREVERSIBLE`, replaced by the explanation above).
- Aux edit: consumed weight (or remaining, converted), storage location (max 8 bytes), purchase date/price/currency; only changed fields go into the `Section`; existing `workgroup` is preserved, never set by spooltag (setting it would make the printer prompt to wipe the aux region).
- Reuse: library → draft → scan `reuse` with the tag UID remembered from details; a different UID at scan time → "Ce n'est pas le même tag".
- Settings: snapshot date, material count, last sync outcome, button "Rafraîchir la base" (`syncNow`), app version, licence, link to the repo.

- [ ] **Step 1: Write failing tests**: `writeBlankSuccess`, `writeOnExistingOffersReuse`, `reuseIrreversibleShowsNotReusableAndNoWrite`, `reusePasswordFlow`, `incompleteWriteStaysInScanAndRetries`, `auxUpdateOnlyChangedFields`, `differentUidRejectedForReuse`, `settingsRefreshShowsOutcome`.
- [ ] **Step 2:** Run → FAIL. Implement → PASS.
- [ ] **Step 3:** `./gradlew build` green. Commit `feat(app): tag read, write, aux update, reuse and settings`.

---

### Task 11: Release, docs, on-device acceptance

**Files:**
- Create: `.github/workflows/release.yml`, `docs/acceptance.md`
- Modify: `README.md`, `app/build.gradle.kts` (release signing from env)

**Interfaces:**
- Consumes: everything.

- [ ] **Step 1:** `release.yml` on tag `v*`: build `assembleRelease` signed with secrets `SIGNING_KEYSTORE_BASE64`, `SIGNING_KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`; attach `spooltag-<version>.apk` to the GitHub release. Without secrets the release build stays unsigned and the job fails with a clear message.
- [ ] **Step 2:** README: what it does, screenshots placeholder, supported tags (NFC-V, SLIX2 recommended; NTAG not supported and why), build instructions (`git clone --recursive`, JDK 17, `./gradlew assembleDebug`), how the DB snapshot works, licence MIT, credits (OpenPrintTag spec and database, dector/openprinttag-mobile if any code was adapted).
- [ ] **Step 3:** `docs/acceptance.md`: checklist mapping each BRIEF done criterion to a manual step on Fairphone 6 + Core One+ (blank tag written then read by the printer: material, colour, temperatures; Prusament tag read; aux consumed weight updated and checked with the debug hex dump that only aux blocks changed; tag reuse read back by printer; irreversible/protected behaviour; airplane-mode first launch search; settings refresh).
- [ ] **Step 4:** `./gradlew build` green and `actionlint .github/workflows/*.yml` clean. Commit `docs: readme, release workflow, acceptance checklist`.

---

## Dependency graph (for dispatch)

```
T1 ─┬─ T2 ── T3 ── T4 ─┬─ T6 ───────────┐
    │                  └─ T8 ─┐          ├─ T10 ── T11
    └─ T5 ── T7 ──────────────┴─ T9 ─────┘
```
T2→T4 and T5→T7 can run in parallel after T1. T8 needs T3/T4 only. The owner's hardware check (debug screen) happens right after T6.

## Points to confirm on hardware (not decided here)

- Open question 2: `write_protection` value on factory Prusament tags (debug screen, Task 6).
- Open question 3: NFC-V read/write reliability of the Fairphone 6 antenna at spool distance (debug screen, Task 6).
- Password format printed on protected spools (assumed 4 bytes as 8 hex chars, byte order as printed) — confirm on a real protected tag before closing Task 10.
- SLIX2 init size `312` matches the spec vectors (`--size=312`); confirm the Core One+ reads a spooltag-written tag (acceptance checklist).
