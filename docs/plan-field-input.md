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
