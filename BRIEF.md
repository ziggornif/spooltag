# spooltag — brief

Appli Android native et open source pour écrire, lire, mettre à jour et réutiliser des tags NFC [OpenPrintTag](https://openprinttag.org) sur des bobines de filament, en partant d'une bibliothèque de matériaux plutôt que d'une saisie manuelle.

## Objectif

Rendre le flashage d'une bobine aussi simple que : je cherche mon filament, je vérifie, je pose le téléphone sur le tag. Usage perso d'abord (Prusa Core One+ avec lecteur OpenPrintTag, téléphone Fairphone 6), puis publication open source et proposition à l'organisation OpenPrintTag.

### Pourquoi un nouveau projet

- Il n'existe pas d'appli mobile officielle dans l'org OpenPrintTag (seulement la lib [openprinttag-dart](https://github.com/OpenPrintTag/openprinttag-dart)).
- [dector/openprinttag-mobile](https://github.com/dector/openprinttag-mobile) (Kotlin Multiplatform) est en WIP, partiellement vérifié et inactif depuis août 2026.
- [paxx12/PrintTag-Web](https://github.com/paxx12/PrintTag-Web) passe par Web NFC (Chrome Android uniquement) et recommande des tags NTAG215/216 (NFC-A), alors que la spec vise du NFC-V.

## Périmètre v1

1. **Bibliothèque de matériaux** : recherche par marque puis par filament (Prusament, Bambu Lab, Sunlu, etc.) à partir de [openprinttag-database](https://github.com/OpenPrintTag/openprinttag-database) (~140 marques, ~16 500 matériaux, ~19 000 packages).
2. **Pré-remplissage** : choisir un matériau remplit tous les champs. Les champs sont affichés en lecture seule, avec un bouton « Modifier » par section, et les valeurs qui s'écartent de la base sont signalées visuellement. Saisie manuelle en secours, qui part idéalement d'un matériau générique (« PLA générique ») plutôt que d'un formulaire vide.
3. **Écriture d'un tag vierge** (cible : ICODE SLIX2 320 o, NFC-V / ISO 15693).
4. **Lecture d'un tag existant** et affichage de son contenu.
5. **Mise à jour de la zone auxiliaire** (poids consommé, emplacement de stockage, etc.) sans toucher au reste du tag (spec §3.2).
6. **Réutilisation d'un tag** pour un autre matériau (bobine finie → nouvelle bobine), spec §3.4 : on efface les zones principale et auxiliaire puis on réécrit la principale. L'appli détecte `write_protection` et :
   - `no` → réutilisation directe ;
   - `protect_page_unlockable` → demande le mot de passe (imprimé sur la bobine) ;
   - `irreversible` → explique clairement que le tag n'est pas réutilisable.
7. **Base embarquée + synchro** : un instantané de la base est livré dans l'appli (fonctionne dès l'installation, même hors ligne), mis à jour par une synchro quotidienne et un bouton « Rafraîchir » dans les réglages. Pas besoin de temps réel.

### Hors v1

- Scan du code-barres (GTIN) de la boîte pour retrouver le filament (les packages de la base ont souvent leur GTIN : bonne piste pour une v2).
- iOS.
- Champs absents de la spec (vitesse d'impression, débit volumétrique) : la spec décrit le matériau, pas un profil slicer.

## Champs OpenPrintTag (rappel)

Source : `data/main_fields.yaml` et `data/aux_fields.yaml` de [openprinttag-specification](https://github.com/OpenPrintTag/openprinttag-specification).

- **Zone principale** : identité (marque, nom, classe, type, abréviation, GTIN, UUIDs), couleurs (primaire RGB/LAB/RAL, jusqu'à 5 secondaires, `transmission_distance`), températures (buse min/max, préchauffe, plateau min/max, caisson min/max), physique (densité, diamètre, dureté Shore, buse minimale), bobine (poids nominal/réel, longueur, poids à vide, dimensions), séchage (température, durée), tags, certifications, dates, pays d'origine, `write_protection`.
- **Zone auxiliaire** : poids consommé, workgroup, emplacement, date/prix/devise d'achat, dernier brassage.

## Contraintes

- **Kotlin natif Android**, accès NFC via `android.nfc.tech.NfcV` / `Ndef`. Choix assumé du propriétaire (natif peu coûteux avec l'outillage LLM).
- **Format** : NDEF + CBOR selon la spec OpenPrintTag (`docs_src/nfc_data_format.md`, `docs_src/nfc_technical_details.md`). Pas de lib Kotlin officielle : l'encodage/décodage est à écrire. Le code de dector/openprinttag-mobile peut servir de référence, sous réserve de vérifier sa licence.
- **Respect des règles d'écriture de la spec** : une mise à jour n'écrit que les blocs modifiés, conserve les champs inconnus, ne déplace ni le record NDEF ni les régions.
- **Appareil de référence** : Fairphone 6 ; tags Prusa OpenPrintTag réinscriptibles.
- **Open source** dès le départ, avec à terme une proposition à l'org OpenPrintTag.
- **Source de la base** : les instantanés JSON précompilés de `database.openprinttag.org/api/...` s'ils sont exploitables, sinon une conversion des YAML du repo au build de l'appli.

## Critères de done (v1)

- Encodage et décodage conformes, vérifiés octet par octet contre les vecteurs de test de la spec (`tests/encode_decode/*_input.yaml` → `*_data.bin`).
- Sur Fairphone 6 : un tag vierge écrit par spooltag est lu correctement par la Prusa Core One+ (matériau, couleur, températures).
- Lecture d'un tag Prusament ou d'un tag écrit par un autre outil, sans perte de champs inconnus après une mise à jour.
- Mise à jour du poids consommé dans la zone aux sans réécrire le reste du tag.
- Réutilisation d'un tag réinscriptible pour un autre matériau, relu correctement par l'imprimante.
- Comportement clair et sans écriture partielle sur un tag `irreversible` ou protégé par mot de passe.
- Recherche dans la bibliothèque fonctionnelle hors ligne au premier lancement ; la synchro met à jour la base embarquée.
- Repo public avec README, licence et instructions de build.

## Questions ouvertes

1. **API de la base** : les JSON de `database.openprinttag.org/api/` sont-ils un contrat stable ou un détail interne du site ? À vérifier, voire à demander à l'org. Sinon : conversion des YAML au build.
   - **Tranché (26/11/2026)** : ce sont des prérendus de la SPA de l'éditeur (`ui-editor/scripts/prerender-api.ts`), sans garantie de stabilité. spooltag convertit les YAML en SQLite (`tools/db-snapshot`), embarque le résultat dans l'APK et le republie chaque jour en release GitHub `db-snapshot`, que l'appli synchronise.
2. **Protection des tags Prusament d'usine** : quel `write_protection` sur les bobines Prusament ? À lire sur un vrai tag. Ça détermine si le scénario « tag Prusament réutilisé sur une bobine Sunlu » est possible.
   - **Réponse (26/11/2026)** : tag d'une bobine PETG Prusa Orange (ICODE SLIX2) : `write_protection` absent (donc `no`), aucun bloc verrouillé. Réutilisable directement, sans mot de passe. À reconfirmer sur d'autres séries. Le format du mot de passe des bobines `protect_page_unlockable` reste inconnu faute de tag protégé.
3. **Antenne NFC du Fairphone 6** : la lecture et l'écriture NFC-V sont-elles fiables à la portée d'un tag sur bobine ? À tester tôt.
   - **Réponse partielle (26/11/2026)** : lecture fiable en approche simple. L'écriture reste à tester. Les tags Prusament portant un lien `3dtag.org`, Android ouvre l'appli Prusa si spooltag n'est pas en mode lecture : spooltag garde le mode lecture actif au premier plan.
4. **Licence** : non choisie (la spec et la base sont sous MIT ; MIT ou Apache-2.0 faciliteraient une reprise par l'org).
   - **Tranché (26/11/2026)** : MIT.
5. **Distribution** : F-Droid, Play Store, APK sur les releases GitHub ? Non décidé.
   - **Tranché (26/11/2026)** : APK signé sur les releases GitHub pour la v1. Aucune dépendance propriétaire, pour garder F-Droid possible plus tard.
6. **Licence de dector/openprinttag-mobile** : à vérifier avant de s'inspirer de son code.
   - **Vérifié (26/11/2026)** : MIT. Son encodeur n'étant pas vérifié contre les vecteurs, le format n'en est pas repris.
7. **Version minimale d'Android** : non fixée.
   - **Tranché (26/11/2026)** : Android 10 (API 29) ; compilation sur API 37.2.
