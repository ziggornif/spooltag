# SpoolTag UI/UX redesign (v2) Implementation Plan

> **Execution:** each task is dispatched to a Codex worker (see `AGENTS.md`) with this plan and `BRIEF.md`; Claude reviews each delivery. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Restyle and restructure the Android app's screens after the validated mockups, fix the UX defects found on device, add a light theme that follows the phone, without changing the tag format, NFC or data layers.

**Architecture:** A small design-system layer (`ui/theme/` + `ui/components/`) holds colours, type and reusable components; every screen is rebuilt on it. Logic stays in the existing ViewModels and `TagSession`; only two small additions outside `ui/`: a write-progress callback in `TagSession` and a local "last read spool" store.

**Tech Stack:** unchanged (Kotlin, Jetpack Compose Material 3, Navigation Compose, Robolectric + Compose UI tests). Fonts bundled as resources (Space Grotesk, Inter, both SIL OFL 1.1).

**Spec:** validated mockups (7 phone screens, dark theme, real data of the owner's PETG Prusa Orange spool; kept privately, the shipped result is in `docs/screenshots/`) + this plan. `BRIEF.md` still applies. Logo and colours: `docs/brand/README.md`.

## Global Constraints

- No change to `opt-core/`, `tools/`, the tag format, `TagSession` write rules (only the progress callback of Task U6) or the SQLite snapshot schema.
- Display name "SpoolTag"; technical identifiers unchanged.
- No proprietary dependency: fonts are bundled files (no Google Play Services downloadable fonts). Add each font's `OFL.txt` under `app/src/main/assets/licenses/`.
- Theme follows the system (`isSystemInDarkTheme()`); **no dynamic colour** (brand colours always).
- UI copy in French; field labels and enum values always shown through `FieldLabels` (never raw spec names).
- Accessibility: touch targets ≥ 48 dp; every text ≥ 4.5:1 contrast on its background in both themes; icon-only buttons have a content description; colour swatches are never the only carrier of information (name is always shown).
- Keep all existing tests green; screens' existing behaviour (write, read, aux, reuse, password, abandon, NFC routing) must not regress.

### Design tokens (exact values)

| Token | Dark | Light |
| --- | --- | --- |
| `background` | `#121418` | `#F5F4F0` |
| `surface` (cards) | `#1C1F25` | `#FFFFFF` |
| `surfaceVariant` (fields, chips) | `#252931` | `#EEECE6` |
| `outline` | `#3A3F49` | `#D6D3CB` |
| `divider` | `#2A2E36` | `#E6E3DC` |
| `onBackground` / `onSurface` (primary text) | `#F2F1EC` | `#15171C` |
| `onSurfaceVariant` (secondary, non-bold text) | `#BFC3CA` | `#4F535B` |
| `primary` (buttons, meters, rings) | `#11A89A` | `#11A89A` |
| `onPrimary` | `#06231F` | `#06231F` |
| `accentText` (accent-coloured text, links) | `#3FD3BF` | `#086B62` |
| `error` (text, field border) | `#FF9B8F` | `#B3261E` |
| `swatchRing` | `rgba(242,241,236,0.45)` | `rgba(21,23,28,0.30)` |
| `disabledContainer` / `disabledContent` | `#2E333C` / `#8A8F98` | `#E6E3DC` / `#7A7E86` |

Type: headings Space Grotesk SemiBold (screen title 22 sp, hero 26 sp, big numbers 40–48 sp, tiles 20–22 sp, letter-spacing −0.01 to −0.02 em); body Inter (16 sp body, 15 sp secondary, 13 sp captions, uppercase section labels 13 sp SemiBold +0.06 em). Corner radii: cards 20–24 dp, tiles 18 dp, fields 14 dp, pills/buttons fully rounded. Primary button height 52 dp.

## Review Focus

1. **Light theme contrast**: secondary text and accent text on white/paper must stay ≥ 4.5:1 → use `accentText`, never `primary`, for text in light theme. Test in U1 (`tokenContrast`).
2. **Dark filament swatch** (e.g. PETG Jet Black `#24292A`) invisible on dark cards → every swatch draws `swatchRing`. Test in U1 (`swatchAlwaysHasRing`).
3. **Weighing mode with no empty-spool weight on the tag** → the field is editable and prefilled only when known; never compute with 0. Test in U7.
4. **Long names / big fonts** (system font scale 1.3+) → titles wrap, numbers never clipped, sticky footers stay usable. Compose tests at fontScale 1.3 in U5 and U7.
5. **Regression of NFC flows** while restyling (write, reuse with password, abandon incomplete write) → existing `TagOperationViewModelTest` stays green and each restyled scan screen keeps the same states.

---

### Task U1: Theme, fonts and component kit

**Files:** Create `ui/theme/SpoolTagTheme.kt`, `ui/theme/Tokens.kt`, `ui/theme/Type.kt`, `res/font/` (Space Grotesk 500/600, Inter 400/500/600), `assets/licenses/SpaceGrotesk-OFL.txt`, `assets/licenses/Inter-OFL.txt`, `ui/components/{SpoolSwatch,StatTile,SectionRow,PillButton,FillMeter,TopBar,SegmentedTabs,DashedAddButton,StepList}.kt`. Modify `ui/SpooltagApp.kt` (use `SpoolTagTheme`, drop dynamic colour), Settings "Licences" line listing the two fonts.
**Tests:** `ThemeTest` (`tokenContrast`: every text/background pair of the table ≥ 4.5:1 in both themes, computed with the WCAG formula; `followsSystemTheme`), `ComponentsTest` (`swatchAlwaysHasRing`, `fillMeterShowsPercent` "Tag rempli à 51 %" for 105/206, `statTileSemantics`).
**Interfaces (produced):** `SpoolTagTheme(content)`, `SpoolTagTheme.colors` (`accentText`, `swatchRing`, `divider`, `disabled*` as extra tokens via `CompositionLocal`), `SpoolSwatch(color: Color?, size: Dp, transparent: Boolean = false)` (null colour → outlined empty circle), `StatTile(label, value)`, `SectionRow(title, summary, modifiedCount: Int, onClick)`, `FillMeter(used: Int, capacity: Int)`, `TopBar(title, onBack: (() -> Unit)?, close: Boolean = false, actions)`, `SegmentedTabs(options, selected, onSelect)`, `DashedAddButton(label, onClick)`, `StepList(steps: List<Step(label, state: Done|Active|Pending)>)`.
Commit: `feat(app): theme, fonts and component kit`.

### Task U2: Field display fixes (labels, empty values)

**Files:** Modify `ui/draft/FieldLabels.kt` (+ enum value labels), wherever fields are listed (tag details, draft).
- French labels for every `tags_enum.yaml` and `material_certifications_enum.yaml` item used by the database (all items of the pinned spec), e.g. `industrially_compostable` → « Compostable industriellement », `glitter` → « Pailleté », `uv_resistant` → « Résistant aux UV », `filtration_recommended` → « Filtration recommandée ». Unknown keys fall back to the spec name with underscores replaced by spaces.
- Never render a field whose value is absent or an empty list (fixes the empty « Propriétés · » line).
**Tests:** `allTagEnumItemsHaveFrenchLabel` (iterates the bundled spec enum), `emptyListFieldHidden`.
Commit: `fix(app): french enum labels and hide empty fields`.

### Task U3: Home (mockup 1) and last read spool

**Files:** Create `data/LastSpoolStore.kt` (SharedPreferences: material name, brand, colour, remaining g, total g, read-at epoch, tag UID MSB hex); modify `ui/home/HomeScreen.kt`, the read flow to save after every successful read or aux write.
Layout per mockup 1: top bar logo + "SpoolTag" + settings icon button; hero card "Scanner une bobine" (illustration, text, primary "Scanner" → `scan/read`); card "Écrire une nouvelle bobine" with a search field that opens the library with the typed query; "Dernière bobine lue" row (swatch, name, remaining g, meter, brand · relative time) when the store has one, tapping it opens a read scan; footer "Base de matériaux du <date>". "Lecture brute (debug)" stays reachable only from Réglages (debug builds).
**Tests:** `homeShowsLastSpool`, `homeHidesLastSpoolWhenNone`, `homeSearchOpensLibraryWithQuery`.
Commit: `feat(app): redesigned home with last read spool`.

### Task U4: Library (mockup 2)

**Files:** `ui/library/LibraryScreen.kt`, `LibraryViewModel.kt`.
Search field (clear button), brand chips (selected chip filled with check; "Toutes les marques"), result count label, result cards (swatch, name, "Brand · min–max °C · weight" when known, type badge), dashed card "Pas dans la liste ?" with generic chips PLA, PETG, ASA, "Autre…" (opens the full generic list). Package choice keeps working (bottom sheet "Quel conditionnement ?").
**Tests:** `resultShowsTemperatureRange`, `genericChipOpensGenericDraft`, existing library tests stay green.
Commit: `feat(app): redesigned library`.

### Task U5: Review and section editors (mockups 3 and 4)

**Files:** `ui/draft/DraftScreen.kt`, new `ui/draft/SectionEditScreen.kt`, `FieldEditors.kt`, `DraftViewModel.kt`, navigation route `draft/section/{section}`.
- Review: hero card (swatch 64 dp, name, "Brand · type · package", accent line "Rempli depuis la base OpenPrintTag" or "Saisie manuelle"), 4 stat tiles (Buse min–max, Plateau min–max, Filament weight, Séchage temp · time; a tile is hidden when its data is missing), section rows with summary + "N valeur(s) modifiée(s)" + dot, sticky footer: `FillMeter` + primary "Écrire sur un tag" (disabled with the first problem shown above it).
- Section editor (one screen per `DraftSection`): top bar close + title + "Rétablir"; min/max pairs side by side for print, bed, chamber temperatures; **validation inline**: a relation error (from `SanityCheck`/`TagDraft.problems`) is shown under its pair with both fields outlined in `error`, field parse errors under the field, as you type; "Base OpenPrintTag : …" hint under a modified value; fields with no value are hidden behind `DashedAddButton` ("Ajouter les températures caisson"); sticky "Valider" disabled while the section has an error, with a one-line reason above it.
**Tests:** `relationErrorShownUnderPairWhileTyping` (260/245 → message under Buse, Valider disabled), `emptyFieldsHiddenBehindAdd`, `sectionRowShowsModifiedCount`, `fontScale13NoClipping` (fontScale 1.3, review screen: name and write button displayed).
Commit: `feat(app): redesigned review and section editors with inline validation`.

### Task U6: Scan / write progress (mockup 5)

**Files:** `nfc/TagSession.kt` (add optional `progress: (WriteProgress) -> Unit = {}` to `writeNew`, `updateAux`, `reuse`; `WriteProgress(phase: Detected|Writing|Verifying, written: Int, total: Int)`; no behaviour change), `ui/nfc/ScanScreen.kt`, `TagOperationViewModel.kt`.
Layout: material pill (swatch + name), ring illustration with progress arc, title per state ("Approche le téléphone de la bobine" / "Ne bouge pas le téléphone" / success / error), `StepList` (Tag détecté · <type> ; Écriture · n blocs sur m ; Vérification), outlined "Annuler". Existing error/password/incomplete/abandon states keep their copy, restyled.
**Tests:** `progressReportsEveryBlock` (FakeSlix2Tag: written goes 1..m, then Verifying), `scanScreenShowsBlockCount`; all `TagSessionTest` and `TagOperationViewModelTest` stay green.
Commit: `feat(app): write progress and redesigned scan screen`.

### Task U7: Scanned spool and weight update (mockups 6 and 7)

**Files:** `ui/tag/TagDetailsScreen.kt`, `ui/tag/AuxEditScreen.kt`, `ui/settings/SettingsScreen.kt` (restyle only).
- Scanned spool: hero (swatch, name, "Brand · type", protection badge: "Réutilisable" / "Protégé par mot de passe" / "Verrouillé"), remaining card (remaining g big, "restants sur <total> g", meter, estimated length "Environ N m de filament" when computable: `remaining × actual_full_length / actual_netto_full_weight`, else from density and filament diameter, else hidden; primary "Mettre à jour le poids"), stat tiles (Buse, Plateau, Fabriquée le, Densité), list: "Réutiliser pour un autre filament" (hidden when locked), "Toutes les données du tag" (full field list via FieldLabels, unknown fields count).
- Weight update: `SegmentedTabs` "Je la pèse" (default) / "Restant" / "Consommé"; weighing mode: scale weight input, "Bobine vide <brand/kind> : N g, lue sur le tag" (editable field when the tag has no `empty_container_weight`, prefilled when it has); live tiles Restant / Consommé; validation: remaining < 0 or > total → inline error, write disabled; "Emplacement (facultatif)" with `n / 8` counter; dashed "Ajouter la date et le prix d’achat"; sticky "Écrire sur le tag". `workgroup` still never written.
**Tests:** `weighingComputesRemainingAndConsumed` (472 g, empty 277, total 1022 → 195 / 827), `weighingWithoutEmptyWeightRequiresInput`, `negativeRemainingBlocksWrite`, `lengthEstimateFromTagLengths` (195 g → "Environ 64 m"), `protectionBadgeLabels`, `fontScale13NoClipping`.
Commit: `feat(app): redesigned spool details and weight update`.

### Task U8 (Claude, not Codex): README screenshots

After U1–U7 are merged: emulator (system image android-37.2 + AVD) for Home, Library, Review, Section editor, Settings; owner's Fairphone via `adb exec-out screencap` for Scan, Scanned spool, Weight update with the real Prusament spool. Both themes for Home and Scanned spool. Add to `docs/screenshots/` and README.

## Dependency graph

```
U1 ─┬─ U3
    ├─ U4
    ├─ U5 (needs U2)
    ├─ U6
    └─ U7 (needs U2)
U2 ─┘                 all merged → U8
```
U1 and U2 run in parallel; then U3, U4, U6 in parallel; then U5 and U7 (both touch navigation and FieldLabels). Coordinator merges, resolving `SpooltagApp.kt` routes.
