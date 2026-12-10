# Plan: field bounds and colour picker

Owner feedback from the closed test (2026-12-10):

1. Temperature fields accept more than 3 digits, and drying time accepts any number of minutes (years of drying).
2. Spool colours can only be typed as hex: there is no colour picker.

The OpenPrintTag spec gives these fields a plain `int` type with no bounds, so the limits are an app rule. Owner decisions:

- Temperatures: 0 to 500 °C. Database values today: nozzle 25–450, bed 0–215, chamber 15–215, drying 40–150.
- Drying time: 1 to 1440 min (24 h included). Database values today: 60–1440.
- No bounds on the other int fields for now.

## Task F1: bounds on temperatures and drying time

Fields at 0..500 °C: `min_print_temperature`, `max_print_temperature`, `preheat_temperature`, `min_bed_temperature`, `max_bed_temperature`, `min_chamber_temperature`, `max_chamber_temperature`, `chamber_temperature`, `drying_temperature`.
Field at 1..1440 min: `drying_time`.

- One app-level table of bounds (field name → `IntRange`), in the draft layer (`draft/`), not in the spec config or the codec: reading and decoding must keep accepting any int the spec allows.
- Editor input (`ui/draft/FieldEditors.kt`): refuse typing beyond the digit count of the max (3 digits for temperatures, 4 for drying time). Characters past the limit are ignored, not shown as an error.
- Validation: a value outside its range is a draft problem shown on the field (localized message giving the range, e.g. "Between 0 and 500 °C" / "Entre 0 et 500 °C") and blocks writing, like the existing min ≤ max check (`DraftProblem`, `SanityCheck`).
- A tag already holding an out-of-range value is still read and displayed normally. The bound applies to the draft being written: if an out-of-range value is kept unchanged in an edit, show the same field error so the user can fix it before writing.
- Strings in `res/values` and `res/values-fr` (lint MissingTranslation must stay green).

Acceptance:
- Unit tests: 500 and 0 accepted, 501 and -1 rejected for each temperature; 1440 accepted, 1441 and 0 rejected for drying time; other int fields unbounded.
- Unit test: decoding a tag with `max_print_temperature = 600` still succeeds.
- Unit test: every material in the bundled test snapshot passes the bounds (no false positive on library data).
- `./gradlew build` green.

## Task F2: colour picker for `color_rgba` fields

Fields: `primary_color`, `secondary_color_0` … `secondary_color_4` (type `color_rgba`).

- Keep the hex text field and its swatch. Tapping the swatch (or a trailing "pick" icon button, with a content description) opens a picker dialog.
- Picker, built in Compose without a new dependency:
  - a row of presets with common filament colours (white, black, grey, silver, red, orange, yellow, green, blue, purple, pink, brown, beige, transparent-natural);
  - hue / saturation / brightness controls (a saturation-value square plus a hue bar, or three sliders);
  - an opacity slider, defaulting to fully opaque;
  - a live preview swatch and the hex value;
  - Cancel / OK, and a Clear action to remove the colour.
- OK writes the value through the same path as typing hex (`viewModel.editText` or `viewModel.set`), so validation and the encoded size update.
- Opaque colours are stored as 3 bytes (RGB), translucent as 4 bytes (RGBA), matching the spec ("the alpha channel can be left out"). Opening the picker on an existing value starts from that value, alpha included.
- Works in light and dark themes, at phone width, and with TalkBack (labels on sliders and presets).
- Strings in EN and FR.

Acceptance:
- Unit tests for the colour conversion (hex ↔ HSV ↔ RGBA bytes, 3 vs 4 bytes, round trip on existing values).
- Compose test: open the picker on `primary_color`, pick a preset, confirm, the field shows the new hex and the draft holds the value; Cancel leaves the value unchanged; Clear removes it.
- `./gradlew build` green.

## Task F3: colour input cap and date checks

Owner feedback (2026-12-10): the colour text field accepts any length, the manufacturing date can be in the future, and the expiration date can be before the manufacturing date.

Colour fields (`color_rgba`):
- The text field only accepts an optional leading `#` followed by at most 8 hex characters. Other characters and characters past the limit are ignored as they are typed or pasted (same approach as the digit cap in F1).
- 6 or 8 hex characters stay the only valid values; 1–5 or 7 characters keep the existing invalid-value error.

Dates (`manufactured_date`, `expiration_date`), compared as calendar days in the phone's time zone:
- `manufactured_date` must not be after today. The date picker disables future days; a value already in the draft that is after today is a field error ("Cannot be in the future" / "Ne peut pas être dans le futur") and blocks writing.
- `expiration_date` must not be before `manufactured_date` when both are set. The picker for `expiration_date` disables days before the manufacturing date; a draft that breaks the rule shows a relation issue on both fields, like the existing min ≤ max check, and blocks writing. Same day is allowed.
- An expiration date in the past is allowed (expired spools exist).
- Reading a tag never fails on these rules; they only apply to the draft being written, as in F1.
- These are app rules in the draft layer, not in `opt-core`.

Acceptance:
- Unit tests: colour input filtering (paste of `#FF8000AA11` keeps `#FF8000AA`, `zz` ignored); manufactured today accepted, tomorrow rejected; expiration same day accepted, day before rejected, only one of the two set accepted; decoding a tag with a future manufacturing date still succeeds.
- Compose test: the manufacturing date picker does not allow selecting tomorrow.
- Strings in EN and FR. `./gradlew build` green.

## Task F4: bounds on every measurement

Owner decision (2026-12-10): every measurement shown in the editors gets a maximum. Same mechanism as F1 (one bounds table in the draft layer, input capped to the digits of the max, field error that blocks writing, reading never fails). Number fields cap the integer part to the digits of the max and keep the existing decimal handling.

| Field | Range | Database today |
| --- | --- | --- |
| `nominal_netto_full_weight`, `actual_netto_full_weight` | 1 … 20 000 g | 15 … 15 000 |
| `empty_container_weight` | 1 … 5 000 g | 39.5 … 1 050 |
| `nominal_full_length`, `actual_full_length` | 1 … 10 000 000 mm (10 km) | 101 010 … 684 462 |
| `container_width`, `container_outer_diameter`, `container_inner_diameter`, `container_hole_diameter` | 1 … 1 000 mm | 30 … 390 |
| `density` | 0.1 … 10 g/cm³ | 0.43 … 4.12 |
| `filament_diameter` | 1 … 5 mm | 1.73 … 3 |
| `min_nozzle_diameter` | 0.1 … 5 mm | 0.2 … 0.4 |
| `hardness_shore_a`, `hardness_shore_d` | 0 … 100 (Shore scale) | 30 … 100 |
| `transmission_distance` | 0.1 … 100 | 0.1 … 100 |
| `primary_color_lab` | L* 0 … 100, a* and b* −150 … 150 (spec bounds) | — |

The bounds table must hold decimal ranges (the F1 `IntRange` table becomes a numeric range type); keep the F1 values unchanged.

Tracking update (`ui/tag/AuxEditScreen.kt`):
- `consumed_weight` entered or computed from a weighing must be between 0 and the spool's full weight (`actual_netto_full_weight`, else `nominal_netto_full_weight`, when one is present). A weighing that would give a negative remaining weight is refused with a field error.

Not bounded: SLA fields (not shown in the editors), `gtin` (identifier, already validated as such), `purchase_price`.

The existing nominal ≤ actual relation checks (ported from the official `opt_check.py`) stay as they are.

Acceptance:
- Unit tests: lower and upper bound accepted, just outside rejected, for each row above; LAB components checked separately.
- Unit test: every material and package in the bundled test snapshot passes all bounds.
- Unit test: consumed weight above the full weight, or negative, is refused; equal to the full weight is accepted.
- Strings in EN and FR. `./gradlew build` green.

## Task F5: country picker

Owner feedback (2026-12-10): `country_of_origin` is a two-letter ISO 3166-1 alpha-2 code (spec `max_length: 2`), but the free text field does not say so.

- Replace the text field with a picker button showing the selected country as "Czechia (CZ)" / "Tchéquie (CZ)", or "Choose" when empty.
- The picker is a dialog with a search field and a list of countries: names from `Locale.getISOCountries()` displayed with `Locale("", code).getDisplayCountry(uiLocale)`, sorted by name in the UI language, each row showing the name and the code. Search matches the localized name, the English name and the code, ignoring case and accents. Plus a Clear action.
- The value written is the uppercase code.
- A tag holding a code that is not in the ISO list (or lowercase) is still read and shown as its raw value in the button; picking a country replaces it.
- No new dependency. Strings in EN and FR.

Acceptance:
- Unit tests: list contains `CZ` and `FR`; search "tch", "czech" and "cz" find Czechia in French; "etats" finds États-Unis; picking writes `"CZ"`.
- Compose test: open the picker, search, pick, the button shows the country and the draft holds the code; Clear removes it.
- `./gradlew build` green.

## Task F6: length limits on identifiers and text

Owner feedback (2026-12-10): GTIN and the brand identifiers accept unlimited input.

The spec gives a `max_length` (UTF-8 bytes, already enforced by `SectionCodec` at encode time, which today only surfaces as a late "Value out of range" error):
`brand_specific_instance_id`, `brand_specific_package_id`, `brand_specific_material_id` 16; `material_name` 63; `material_abbreviation` 7; `brand_name` 31; `primary_color_ral` 16; aux `workgroup`, `general_purpose_range_user`, `storage_location` 8; `purchase_currency` 3.

- Every editable string field with a `max_length` caps input at that many UTF-8 bytes (typed or pasted text is cut at the last whole character that fits) and shows a counter "12/16" as supporting text. Read the limit from the spec config (`FieldDef.maxLength`), no duplicated table.
- `gtin` (spec `int`, GTIN-8/12/13/14): digits only, at most 14. No check-digit validation: 7 entries of the material library have a wrong check digit and must stay writable.
- Reading a tag never fails on these rules (the codec already rejects over-long values only when writing).

Acceptance:
- Unit tests: byte-based cap with multibyte characters (e.g. `material_name` filled with "é" stops at 31 characters = 62 bytes); `gtin` keeps 14 digits from a 16-digit paste and ignores letters.
- Compose test: the counter shows on `brand_specific_package_id` and typing past 16 bytes is ignored.
- Strings in EN and FR if any. `./gradlew build` green.

## Task F7: library search relevance

Owner feedback (2026-12-10): searching "abs+" lists 3DXTech "PC-ABS" and "ESD-ABS" first; ABS+ filaments come much later. Today `searchTokens` drops symbols ("abs+" becomes the prefix token "abs") and results are only sorted by name, so any ABS-like material matches equally. The library has `ABS+` (7), `PLA+` (57), `PETG+` (20), `PETG+CF`, `TPU+` abbreviations, and 110 names containing "ABS+".

Keep the FTS prefix match for recall, then rank the matches in Kotlin before the 100-result cap (the view model already sorts all matches before taking 100). Ranking, best first:

1. Abbreviation or material type equal to the whole query (case and accents folded, spaces collapsed, symbols such as `+` kept): "abs+" → `ABS+` materials.
2. Brand name + material: the query starts or ends with the brand name and the rest equals the abbreviation or type ("prusament petg", "petg prusament").
3. The whole query, symbols kept, appears in the name at a word start ("abs+" in "eSUN ABS+ Black", but not "PC-ABS+…" mid-word unless nothing better).
4. Every token matches a whole word (not only a prefix) in name, abbreviation, type or brand.
5. Other FTS prefix matches.

Ties keep the current order (display name, then slug). Generic templates follow the same ranking. A selected brand filter still restricts results first.

Acceptance (unit tests on the repository or the view model with the test snapshot or a small fixture):
- "abs+": every result in rank 1 has abbreviation or type `ABS+`, and they come before any `PC-ABS` or `ESD-ABS` material.
- "pla+": `PLA+` materials before plain `PLA`.
- "petg": materials whose abbreviation is `PETG` before `PETG-CF` and `PCTG`.
- "prusament petg": Prusament PETG materials first.
- Existing search tests stay green (generic alias, accents, empty query).
- `./gradlew build` green.
