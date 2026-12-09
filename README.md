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

## Install

Download the APK from the [latest release](https://github.com/ziggornif/spooltag/releases/latest) and open it on your phone (allow installs from that app when Android asks). Requires Android 10 or later and a phone with NFC. The interface is in English and French (it follows the phone's language).

**Status:** reading and weight tracking are verified on a real Prusament tag with a Fairphone 6; checks with a Prusa Core One+ are in progress ([acceptance checklist](docs/acceptance.md)).

## Supported tags

NFC-V (ISO 15693) tags, ICODE SLIX2 recommended: the format used by OpenPrintTag and Prusament spools. NFC-A stickers such as NTAG215/216 are not supported.

## Material library

About 16,800 filaments from the [OpenPrintTag database](https://github.com/OpenPrintTag/openprinttag-database) ship inside the app, so search works offline from the first launch. The app fetches a newer copy once a day (or on demand from **Réglages → Rafraîchir la base**).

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

## Build from source

```sh
git clone --recursive https://github.com/ziggornif/spooltag.git
cd spooltag
./gradlew assembleDebug    # JDK 17+, Android SDK platform android-37.2
./gradlew build            # all tests, including the official OpenPrintTag vectors
```

Debug builds accept simulated NFC tags from `adb`, so every flow can be run and tested on an emulator: see [docs/fake-tags.md](docs/fake-tags.md). Maintainers publish releases as described in [docs/releasing.md](docs/releasing.md).

## License and credits

SpoolTag is released under the [MIT License](LICENSE). It collects no personal data: see the [privacy policy](PRIVACY.md).

The tag format and test vectors come from the [OpenPrintTag specification](https://github.com/OpenPrintTag/openprinttag-specification). The material data comes from the [OpenPrintTag database](https://github.com/OpenPrintTag/openprinttag-database).
