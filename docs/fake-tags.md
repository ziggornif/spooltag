# Fake NFC tags

Install the debug build on an emulator or a connected Android device and open the scan screen for the operation you want to try.

```sh
./gradlew :app:installDebug
adb shell am broadcast -a io.github.ziggornif.spooltag.debug.FAKE_TAG --es tag prusament
```

For a read, tap **Scanner** on the home screen to open **Lire un tag**, then send the broadcast. The app handles the injected tag through its normal scan and tag-session code.

| Fixture | Simulated tag |
| --- | --- |
| `prusament` | Real PETG Prusa Orange image on an unprotected ICODE SLIX2 |
| `blank` | Empty 320-byte ICODE SLIX2 |
| `protected` | ICODE SLIX2 with password-protected main blocks, password `01020304` |
| `locked` | Irreversible OpenPrintTag with only the auxiliary blocks writable |
| `ntag` | Unsupported NFC-A / MIFARE Ultralight tag |
| `flaky` | Prusament image that loses the connection once after three changed blocks, then works on the next scan |

Each fixture keeps its bytes in memory for the life of the app process. Rescan the same fixture to see previous writes. Add `--ez reset true` to restore the original bytes before injecting it.

```sh
adb shell am broadcast -a io.github.ziggornif.spooltag.debug.FAKE_TAG --es tag prusament --ez reset true
```

On an emulator, pass `--ez nfc true` to hide the NFC availability banner. This only changes the displayed availability. The flag defaults to false at process start and `--ez nfc false` restores the hardware status. The extra also works without a tag name.

```sh
adb shell am broadcast -a io.github.ziggornif.spooltag.debug.FAKE_TAG --ez nfc true
```

Fake NFC is debug-only. Both the manifest receiver and the running debug app's receiver require Android's `android.permission.DUMP`, which the adb shell holds. Runtime registration lets the running debug app receive the action-only command. [Android broadcast limitations](https://developer.android.com/about/versions/oreo/background#broadcasts)

Release builds accept hardware discoveries only. The Gradle `check` task runs `:app:verifyReleaseHasNoFakeTags` against the merged release manifest and APK.

## Run the end-to-end tests

Start an Android emulator dedicated to testing and run:

```sh
./gradlew :app:connectedDebugAndroidTest
```

Gradle can uninstall the debug app and remove its local data after the run.

The six Compose tests use the debug app, enable simulated NFC availability and reset their fixtures before injecting tags in-process. The nightly **NFC end-to-end tests** workflow can also be run manually from GitHub Actions. It uploads the instrumentation reports if the run fails.
