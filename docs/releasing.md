# Releasing SpoolTag

Maintainer notes. Users only need the APK attached to each [GitHub release](https://github.com/ziggornif/spooltag/releases).

## Publish a version

```sh
git tag v0.1.1 && git push origin v0.1.1
```

The `release` workflow builds and signs both artifacts and attaches them to the GitHub release of that tag:

- `spooltag-0.1.1.apk`: for direct installation (sideloading),
- `spooltag-0.1.1.aab`: Android App Bundle for the Play Console.

Version numbers come from the tag: `vX.Y.Z` gives `versionName` `X.Y.Z` and `versionCode` `X × 1,000,000 + Y × 1,000 + Z` (minor and patch below 1,000). Builds without a tag use `0.1.0-dev` / `1`.

## Signing key

Every update must be signed with the same key, otherwise users have to uninstall first (and lose the app's local data). Back up the keystore file and its password in a password manager.

### Create it (once)

```sh
mkdir -p ~/.spooltag-signing && chmod 700 ~/.spooltag-signing
keytool -genkeypair -v \
  -keystore ~/.spooltag-signing/spooltag-upload.jks -storetype PKCS12 \
  -alias spooltag -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=SpoolTag, O=ziggornif"
keytool -list -v -keystore ~/.spooltag-signing/spooltag-upload.jks | grep -E "Alias|SHA256"
```

With PKCS12 the keystore and key share one password.

### GitHub Actions secrets

| Secret | Value |
| --- | --- |
| `SIGNING_KEYSTORE_BASE64` | the keystore, base64-encoded |
| `SIGNING_KEYSTORE_PASSWORD` | keystore password |
| `SIGNING_KEY_PASSWORD` | same password (PKCS12) |
| `SIGNING_KEY_ALIAS` | `spooltag` |

```sh
base64 -i ~/.spooltag-signing/spooltag-upload.jks | gh secret set SIGNING_KEYSTORE_BASE64 -R ziggornif/spooltag
gh secret set SIGNING_KEYSTORE_PASSWORD -R ziggornif/spooltag
gh secret set SIGNING_KEY_PASSWORD -R ziggornif/spooltag
gh secret set SIGNING_KEY_ALIAS -R ziggornif/spooltag -b spooltag
```

Repository secrets are never exposed to forks or pull requests from outside contributors, and the release workflow only runs on tags pushed by a maintainer.

### Sign locally (optional)

```sh
export SIGNING_KEYSTORE_PATH=~/.spooltag-signing/spooltag-upload.jks SIGNING_KEY_ALIAS=spooltag
read -rs SIGNING_KEYSTORE_PASSWORD && export SIGNING_KEYSTORE_PASSWORD SIGNING_KEY_PASSWORD="$SIGNING_KEYSTORE_PASSWORD"
./gradlew :app:assembleRelease :app:bundleRelease -PreleaseVersion=0.1.1
```

Without these variables, local release builds are unsigned.

## Google Play

Enroll in [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756) and register this keystore's certificate as the **upload** certificate: it signs the `.aab` you upload, Google signs what Play delivers. A Play install and a GitHub APK are then signed by different keys, so switching between them requires an uninstall.

Store listing texts, screenshots, and the feature graphic are in [docs/play-store](play-store/listing.md). The privacy policy is [PRIVACY.md](../PRIVACY.md).

## Material database snapshot

The `db-snapshot` workflow runs daily: it rebuilds the SQLite snapshot from the latest OpenPrintTag database and republishes `materials.db.gz` and `snapshot.json` on the `db-snapshot` release when the data changed. Run it by hand with `gh workflow run db-snapshot.yml`.
