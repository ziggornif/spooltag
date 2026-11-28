<img src="docs/brand/logo-mark.svg" width="64" height="64" alt="SpoolTag logo">

# SpoolTag

SpoolTag is a native Android app for writing, reading, updating, and reusing OpenPrintTag NFC tags on filament spools. Search the material library by brand or filament, review the prefilled fields, and write a tag. You can also update the consumed weight and other spool tracking fields on an existing tag.

<p align="center">
  <img src="docs/screenshots/home-lastspool-dark.png" width="240" alt="Home screen with the last scanned spool">
  &nbsp;
  <img src="docs/screenshots/tag-dark.png" width="240" alt="Scanned spool with remaining weight">
  &nbsp;
  <img src="docs/screenshots/review-dark.png" width="240" alt="Review screen before writing a tag">
</p>

More in [Screenshots](#screenshots).

**Status:** v1 features and UI are complete. Reading and tracking updates are verified on a real Prusament tag with a Fairphone 6; printer-side checks with the Prusa Core One+ are in progress. The app uses French labels and requires Android 10 or later. Follow the [acceptance checklist](docs/acceptance.md) for the Fairphone 6 and Prusa Core One+.

## Supported tags

Use NFC-V (ISO 15693) tags. ICODE SLIX2 (320 bytes) is recommended. NFC-A NTAG chips such as NTAG215 and NTAG216 use a different protocol and memory layout. SpoolTag uses Android's NFC-V transport and the OpenPrintTag NFC-V layout, so these NFC-A chips are unsupported.

## Material library and updates

The build converts the pinned OpenPrintTag database YAML into a SQLite snapshot and embeds it in the APK for offline search from the first launch. The daily GitHub Actions workflow publishes changed snapshots to the `db-snapshot` release as `materials.db.gz` and `snapshot.json`. The app checks for updates daily. To check immediately, open **Réglages** and tap **Rafraîchir la base**.

## Build and install

Install JDK 17 or newer with a JDK 17 toolchain available to Gradle. Install Android SDK platform `android-37.2`, Build Tools `37.0.0`, and Platform Tools for `adb`. Set `ANDROID_HOME` to your SDK location and enable USB debugging on your Android device.

```sh
git clone --recursive https://github.com/ziggornif/spooltag.git
cd spooltag
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Testing

Run `./gradlew build` to build all modules and run their automated checks. The format tests compare encoded tag images byte for byte with the official OpenPrintTag vectors in `third_party/openprinttag-specification/tests/encode_decode/`. The [real Prusament tag fixture](opt-core/src/test/resources/real-tags/) tests reading, byte-for-byte main-section re-encoding, auxiliary update boundaries, and reuse of a factory tag.

Debug builds can receive simulated NFC tags through `adb`, so every NFC flow runs on an emulator without hardware. Release builds never contain them; `./gradlew check` fails if they do. With an emulator running, `./gradlew :app:connectedDebugAndroidTest` runs the end-to-end flows (read and weigh a spool, write a blank tag, reuse a password-protected tag, refuse locked and unsupported tags, retry an interrupted write). The `e2e` workflow runs them on GitHub Actions nightly and on demand. See [docs/fake-tags.md](docs/fake-tags.md).

## Release

Configure these GitHub Actions repository secrets before pushing a version tag:

- `SIGNING_KEYSTORE_BASE64` contains the base64-encoded Android signing keystore.
- `SIGNING_KEYSTORE_PASSWORD` opens the keystore.
- `SIGNING_KEY_ALIAS` identifies the signing key.
- `SIGNING_KEY_PASSWORD` unlocks the signing key.

Push a version tag, for example `v1.0.0`. The release workflow runs `assembleRelease` and `bundleRelease` and attaches the signed `spooltag-1.0.0.apk` for sideloading and `spooltag-1.0.0.aab` for Play Console to the matching GitHub release. Local release builds are unsigned by default. To sign locally, set `SIGNING_KEYSTORE_PATH` to the keystore file and supply the same password and alias variables.

For Google Play, enroll in Play App Signing and register the existing release keystore's certificate as the upload certificate. Keep the existing keystore to sign bundles for upload and APKs for GitHub. Google holds the app signing key and uses it to sign the APKs delivered by Play. With separate keys, Android requires an uninstall before switching between a GitHub APK and a Play install. [Play App Signing setup](https://support.google.com/googleplay/android-developer/answer/9842756)

The workflow passes the full `vX.Y.Z` tag as `-PreleaseVersion`. Gradle sets `versionName` to `X.Y.Z` and `versionCode` to `X × 1,000,000 + Y × 1,000 + Z`. Minor and patch versions must be below 1,000, and the code must fit Google Play's range of 1 to 2,100,000,000. Without the property, local builds use `0.1.0-dev` and code `1`.

## Screenshots

### Write a new spool

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/home-dark.png" width="240" alt="Home screen"><br>1. Home</td>
    <td align="center" width="33%"><img src="docs/screenshots/library-dark.png" width="240" alt="Material library search for Prusament PETG"><br>2. Find the filament</td>
    <td align="center" width="33%"><img src="docs/screenshots/package-dark.png" width="240" alt="Package choice showing empty spool weights"><br>3. Pick the package</td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/review-dark.png" width="240" alt="Review screen before writing a tag"><br>4. Review the prefilled tag</td>
    <td align="center" width="33%"><img src="docs/screenshots/editor-dark.png" width="240" alt="Temperature editor with an inline min/max error"><br>5. Adjust a value, checked as you type</td>
    <td align="center" width="33%"><img src="docs/screenshots/write-new-dark.png" width="240" alt="Verified write of a whole new tag"><br>6. Write the blank tag</td>
  </tr>
</table>

### Track a spool

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/scan-dark.png" width="240" alt="Scan screen waiting for a tag"><br>1. Scan the spool</td>
    <td align="center" width="33%"><img src="docs/screenshots/tag-dark.png" width="240" alt="Scanned spool with remaining weight"><br>2. See what is left</td>
    <td align="center" width="33%"><img src="docs/screenshots/weight-dark.png" width="240" alt="Weight update by weighing the spool"><br>3. Weigh it</td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/weight-write-dark.png" width="240" alt="Verified write of the tracking region"><br>4. Write only the tracking blocks</td>
    <td align="center" width="33%"><img src="docs/screenshots/home-lastspool-dark.png" width="240" alt="Home screen with the last scanned spool"><br>5. Back home, last spool shown</td>
    <td width="33%"></td>
  </tr>
</table>

### Light theme

The app follows the phone's theme.

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/home-lastspool-light.png" width="240" alt="Home screen, light theme"><br>Home</td>
    <td align="center" width="33%"><img src="docs/screenshots/review-light.png" width="240" alt="Review screen, light theme"><br>Review</td>
    <td align="center" width="33%"><img src="docs/screenshots/tag-light.png" width="240" alt="Scanned spool, light theme"><br>Scanned spool</td>
  </tr>
</table>

The tag screens were captured on an emulator with a simulated copy of a real Prusament factory tag (see [fake tags](docs/fake-tags.md)).

## License and credits

SpoolTag is released under the [MIT License](LICENSE).

The tag format and test vectors come from the [OpenPrintTag specification](https://github.com/OpenPrintTag/openprinttag-specification). The material data comes from the [OpenPrintTag database](https://github.com/OpenPrintTag/openprinttag-database). [dector/openprinttag-mobile](https://github.com/dector/openprinttag-mobile) is prior art.
