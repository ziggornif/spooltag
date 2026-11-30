# Plan: English and French UI

Goal: the app follows the phone's language. French phone → French UI (today's texts, unchanged). Any other language → English.

## Starting point

- Only `app_name` is in `res/values/strings.xml`. About 500 UI texts are hard-coded in Kotlin, spread over 21 files (screens, view models, `FieldLabels.kt`, `FieldSections.kt`, `TagErrors.kt`, `TagDraft.kt`).
- Formats are fixed to French: `Locale.FRANCE` for numbers (`FieldLabels.kt`) and dates (`FieldEditors.kt`), `ULocale.FRENCH` for relative times (`HomeScreen.kt`).
- Input parsing reads `,` as the decimal separator and removes only the narrow no-break space.
- The e2e tests (`NfcFlowsTest.kt`) look up nodes by their French text.

## Decisions

1. `res/values/` holds English (the default for every language that is not French). `res/values-fr/` holds today's French texts, copied as they are.
2. Supported locales: `en` and `fr`, declared with `androidResources { generateLocaleConfig = true }` and `localeFilters += listOf("en", "fr")`. The locale filter also removes unused library translations from the APK. With the generated locale config, Android 13+ shows a per-app language setting (Settings → Apps → SpoolTag → Language) at no extra cost.
3. Material data (brands, names, descriptions from the OpenPrintTag database) is not translated: it is shown as it comes.
4. Texts written on the tag are not affected: only the display changes.
5. Number and date formats follow the UI language: French keeps `1 234,5 g` (narrow no-break space, comma); English shows `1,234.5 g`. Parsing accepts the decimal separator of the current language. In French it also accepts `.`. In English, `,` is a grouping separator.

## English glossary

So that all screens use the same words:

| French | English |
| --- | --- |
| bobine | spool |
| tag | tag |
| bobine vide (poids) | empty spool weight |
| poids consommé | consumed weight |
| poids restant | remaining weight |
| base / bibliothèque de matériaux | material library |
| Rafraîchir la base | Refresh library |
| zone auxiliaire | tracking region |
| mot de passe d'écriture | write password |
| Écrire sur le tag | Write to tag |
| Approche le téléphone de la bobine | Hold your phone against the spool |
| Réglages | Settings |

Field names follow the English terms of the OpenPrintTag specification when they read naturally (for example "Minimum print temperature"). English uses the imperative voice, like the French UI does.

## Tasks

The tasks are sequential: they all touch the same resource files.

### I1: Foundation

- Locale config and filters (decisions 1–2). Add an empty `values-fr/strings.xml` file with `app_name`.
- `UiText`: a small sealed type (`Res(@StringRes id, args)`, `Plural(@PluralsRes id, count, args)`, `Raw(String)`) for texts produced outside Compose (view models, sync status, validation). It is resolved in Compose with `asString()`.
- `TagError` and the IO errors no longer carry a user-facing message: a single `TagError.toUiText()` (or `@StringRes` mapping) lives in the UI layer. The exception messages stay in English for logs.
- Locale-aware formatting: `formatNumber`, the date format and the relative time take the current locale (`LocalConfiguration.current.locales[0]`, or the `Context` locale outside Compose). French output stays byte for byte as it is today (non-regression).
- Locale-aware parsing (decision 5).
- Tests: JVM unit tests for formatting and parsing in `fr` and `en` (`1 234,5`, `1,234.5`, `12.5` in French, negative values, the 3-decimal rounding).
- Acceptance: `./gradlew build` is green. The French UI is unchanged on the emulator.

### I2: Extract and translate the texts

- Move every UI text from Kotlin to `values-fr/strings.xml` (French, as today) and write `values/strings.xml` (English) from the glossary. Use `plurals` wherever a count is shown. Name keys by screen (`home_…`, `scan_…`, `draft_…`, `tag_…`, `library_…`, `settings_…`, `field_…`, `enum_…`, `error_…`).
- `FieldLabels.kt` and `FieldSections.kt`: map field, section and enum labels to string resources (`@StringRes` tables). There are no `when` branches built from strings.
- The debug screen (`RawReadScreen`) and the debug-only fake tags may stay in English and hard-coded.
- Lint: set `MissingTranslation` and `ExtraTranslation` to error, so a missing key in either language fails `check`.
- Guard: a JVM test scans `app/src/main/kotlin` (except `ui/debug`) for string literals that contain French accented letters, or that are passed as the first argument of `Text(`, and fails if it finds any. It keeps an explicit allowlist (units, hex prefixes, format patterns).
- Acceptance: `./gradlew build` is green. The emulator in `en-US` shows no French text on any screen of both journeys (write a new spool, track a spool), including the errors (`protected`, `locked`, `ntag` fake tags) and the empty or failed sync states. The emulator in `fr-FR` looks the same as before.

### I3: Tests and docs

- E2E: `NfcFlowsTest` looks up texts through `R.string` (`InstrumentationRegistry` context), so it no longer depends on the device language. CI runs it in English (default emulator image). Add one French smoke test that forces `fr` with `AppCompatDelegate`/`LocaleManager` (or the test rule's locale) and checks the home screen and one write.
- README: replace "The interface is in French" with "The interface is in English and French (it follows the phone's language)". The screenshots are retaken in English (README in English) by Claude on the emulator. The French captures stay in `docs/screenshots/fr/` (not linked from the README; they are useful for a future French store listing).
- `docs/acceptance.md`: add a check "phone in English → English UI; in French → French UI; Android 13+ per-app language switch".

## Out of scope

- Other languages: the structure allows adding them later as `values-xx/`.
- Translating the material database.
- Play Store listing texts (Play Store topic).
