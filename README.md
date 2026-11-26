<img src="docs/brand/logo-mark.svg" width="64" height="64" alt="spooltag logo">

# spooltag

spooltag is a native Android app for writing, reading, updating, and reusing OpenPrintTag NFC tags on filament spools. Search the material library by brand or filament, review the prefilled fields, and write a tag. You can also update the consumed weight and other spool tracking fields on an existing tag.

**Status:** v1 feature implementation is complete. Hardware acceptance is in progress. The app uses French labels and requires Android 10 or later. Follow the [acceptance checklist](docs/acceptance.md) for the Fairphone 6 and Prusa Core One+.

## Supported tags

Use NFC-V (ISO 15693) tags. ICODE SLIX2 (320 bytes) is recommended. NFC-A NTAG chips such as NTAG215 and NTAG216 use a different protocol and memory layout. spooltag uses Android's NFC-V transport and the OpenPrintTag NFC-V layout, so these NFC-A chips are unsupported.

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

## Release

Configure these GitHub Actions repository secrets before pushing a version tag:

- `SIGNING_KEYSTORE_BASE64` contains the base64-encoded Android signing keystore.
- `SIGNING_KEYSTORE_PASSWORD` opens the keystore.
- `SIGNING_KEY_ALIAS` identifies the signing key.
- `SIGNING_KEY_PASSWORD` unlocks the signing key.

Push a tag matching `v*`, for example `v1.0.0`. The release workflow runs `./gradlew assembleRelease` and attaches the signed `spooltag-1.0.0.apk` to the matching GitHub release, creating the release if needed. Local release builds are unsigned by default. To sign locally, set `SIGNING_KEYSTORE_PATH` to the keystore file and supply the same password and alias variables.

## Screenshots

Screenshots will be added after on-device acceptance.

## License and credits

spooltag is released under the [MIT License](LICENSE).

The tag format and test vectors come from the [OpenPrintTag specification](https://github.com/OpenPrintTag/openprinttag-specification). The material data comes from the [OpenPrintTag database](https://github.com/OpenPrintTag/openprinttag-database). [dector/openprinttag-mobile](https://github.com/dector/openprinttag-mobile) is prior art.
