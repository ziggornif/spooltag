# SpoolTag v1 acceptance

Use a Fairphone 6 with NFC enabled and a Prusa Core One+ with its OpenPrintTag reader. Use a blank ICODE SLIX2 and the factory tag from the Prusament PETG Prusa Orange spool. Run the offline check before connecting a fresh installation to the network. Run the auxiliary update before reusing the factory tag.

## Format conformance

- [ ] Run `./gradlew :opt-core:test` with the specification submodule initialized. **Expected** — The format tests decode the official `tests/encode_decode/` fixtures and match the reference binaries byte for byte when encoding.

## Blank tag and printer readback

- [x] From **Écrire une bobine**, choose a material with a colour and nozzle and bed temperatures. Pick a package if **Quel conditionnement ?** appears. On **Vérifier la bobine**, record the material, colour, and temperatures. Fill missing values using **Modifier** and **Terminer**. Tap **Écrire sur un tag**, hold the phone on the blank tag until **Écriture vérifiée**, and present the tag to the Core One+. **Expected** — The printer reads the material, colour, and temperatures entered on the phone. **Observed on 2026-12-04** (Fairphone 6, Prusa Core One+ with its OpenPrintTag reader): the printer read the tag written by SpoolTag.

## Factory tag and unknown fields

- [x] From **Lecture brute (debug)**, read the PETG Prusa Orange factory tag on the Fairphone 6. **Expected and observed on 2026-11-26** — The dump decoded the Prusament material and showed an ICODE SLIX2 with `write_protection` absent (effectively `no`) and no locked blocks. The captured image is the [factory tag fixture](../opt-core/src/test/resources/real-tags/).
- [ ] Use a tag written by another tool that has an auxiliary region and a known unknown CBOR field. Capture its original bytes with **Lecture brute (debug)** → **Copier**. Open **Lire un tag**, scan it, tap **Terminer**, and check **Contenu du tag**. Use **Mettre à jour le suivi** to change a known auxiliary field, then capture another dump. **Expected** — The material and the **champ inconnu conservé** count match before and after, and the unknown field's encoded key and value are byte-for-byte identical. The Prusa Orange fixture has zero unknown fields, so this step needs a separate sample.

## Consumed weight in the factory tag's auxiliary region

- [x] Open **Lecture brute (debug)**, scan the Prusament tag, and use **Copier** to save the full hex dump. Open **Lire un tag**, scan it, tap **Terminer** → **Mettre à jour le suivi**, enter a different **Poids consommé (g)**, and tap **Écrire le suivi**. Hold the phone on the same tag until **Écriture vérifiée**. Read it again to check the saved value, then capture another dump via **Lecture brute (debug)** → **Copier**. **Expected** — The new weight appears under **Suivi de la bobine**. Split both 320-byte dumps into four-byte blocks, numbered from zero. At least one block differs, and every changed block is in 69–77 (byte offsets `0x114`–`0x137` inclusive). All other blocks are byte-for-byte identical.
  **Observed on 2026-11-27** (Fairphone 6, PETG Prusa Orange, spool weighed 472 g → 195 g left → 827 g consumed): the "before" dump matched the factory fixture; the "after" dump differs in 5 bytes only, all in blocks 69–70 (`0x114`: `a0` → `bf 00 19 03 3b ff`, i.e. `{consumed_weight: 827}`); the 315 other bytes are identical. Printer-side check pending: the Core One+ OpenPrintTag reader module is not mounted yet.

## Reuse and printer readback

- [x] Read the same Prusament tag with **Lire un tag** → **Terminer**. Tap **Réutiliser pour un autre matériau**, pick a different filament in **Bibliothèque**, review it in **Vérifier la bobine**, and tap **Écrire sur un tag**. Present the original tag on **Réutiliser un tag**. After **Écriture vérifiée**, reread it and present it to the Core One+. **Expected** — The new material replaces the previous material, **Suivi de la bobine** shows **Aucune donnée de suivi**, and the printer reads the new material, colour, and temperatures. **Observed on 2026-12-04** (Fairphone 6, Prusa Core One+ with its OpenPrintTag reader): the printer read the tag written by SpoolTag.
- [ ] Print with a spool whose tag was written or updated by SpoolTag, then read the tag again with **Lire un tag**. **Expected** — SpoolTag shows the consumed weight updated by the printer, and the material fields are unchanged.

## Protected tags

Irreversible and password-protected samples are still needed. Use a baseline **Lecture brute (debug)** dump and compare it after each refused operation.

- [ ] With an `irreversible` sample, use **Lire un tag** → **Terminer**. Then attempt **Écrire une bobine** → **Écrire sur un tag** with the same sample. **Expected** — The app explains « Ce tag est verrouillé définitivement par le fabricant : il ne peut pas être réutilisé. Utilise un tag vierge. » The reuse action is unavailable and the bytes are unchanged.
- [ ] With a `protect_page_unlockable` sample, open **Réutiliser pour un autre matériau** and proceed to **Réutiliser un tag**. Scan the tag, then test cancelling **Mot de passe d’écriture** and entering an incorrect password via **Saisir le mot de passe** in separate attempts. **Expected** — The app prompts before writing, reports **Mot de passe refusé** for an incorrect password, and leaves the bytes unchanged after both attempts. Repeat with the valid password to check for **Écriture vérifiée**, then confirm the new material and cleared tracking by rereading the tag.
- [ ] Record the printed password format on a real protected spool. **Expected evidence** — Verify whether it matches the app's **8 caractères hexadécimaux** input and whether the printed password unlocks the tag. Record the format and result without recording the password itself.
- [ ] Measure the SLIX2 security status for the protected pages with an ISO 15693 diagnostic reader before and after a successful authenticated attempt. **Expected evidence** — Record the raw status and page ranges and verify how those pages report password protection and permanent locking. Compare with the app's behaviour on the same sample.

## Offline library and snapshot refresh

- [x] Install without launching SpoolTag, enable airplane mode, then open it for the first time. Use **Écrire une bobine** → **Rechercher une marque ou un matériau**, search for Prusament and select a result. **Expected** — Results appear offline and selecting one pre-fills **Vérifier la bobine**.
  **Observed on 2026-11-27** (Fairphone 6, airplane mode): "prusament petg orange" returned 3 Prusament PETG results, "PLA générique" returned the generic template, and selecting a material pre-filled **Vérifier la bobine**. Same session: the NFC-off banner with **Réglages NFC** showed on **Lire un tag**, and a nozzle min above max disabled **Écrire sur un tag** with a red message at the bottom of the screen (UX: not shown next to the field yet).
- [ ] After the repository is public and a newer, changed `db-snapshot` is available, use an installation with the older embedded snapshot. Record the date and material count in **Réglages**, restore connectivity, tap **Rafraîchir la base**, and look up a material added or changed in the published snapshot. **Expected** — **Base mise à jour** appears, the displayed snapshot date reflects the new build, and the library shows the published change. A second refresh with the same snapshot shows **Base déjà à jour**.

## Interface language

- [x] With SpoolTag set to follow the system language, set the phone language to English and open the app, then switch the phone to French and reopen it. **Expected** — The interface appears in English and then in French. **Observed on 2026-11-30** (Fairphone 6, v0.2.0).
- [x] On Android 13 or later, open **Settings → Apps → SpoolTag → Language** and change the app language. **Expected** — SpoolTag switches to the selected language while the phone keeps its current language. **Observed on 2026-11-30** (Fairphone 6, v0.2.0): English then French, installed over v0.1.x with local data kept.

## Public repository

- [ ] Open the repository while signed out of GitHub. Check the README and MIT license, follow the recursive clone and debug build instructions, and install the APK with `adb`. **Expected** — The repository and submodules are publicly accessible, the license and build instructions are present, and the APK installs and opens on the Fairphone 6.
