# Fake NFC tags (debug) and end-to-end tests — Implementation Plan

> **Execution:** each task is dispatched to a Codex worker (see `AGENTS.md`) with this plan and `BRIEF.md`; Claude reviews each delivery.

**Goal:** Drive every NFC flow of the app on an emulator (no NFC hardware) by injecting simulated OpenPrintTag tags in **debug builds only**, to take README screenshots and to run end-to-end UI tests.

**Architecture:** The UI stops depending on `android.nfc.Tag` directly: tag discovery delivers a small `DiscoveredTag` abstraction that opens a `TagTransport`. Real discoveries wrap `android.nfc.Tag` (unchanged behaviour); debug builds add a broadcast receiver that turns an `adb` command into a `DiscoveredTag` backed by a stateful in-memory SLIX2 simulator (today's `FakeSlix2Tag`, promoted from unit tests). Instrumented tests (`androidTest`) reuse the same injection.

**Why debug only:** a release build must never accept a tag that was not read by the NFC hardware. The fakes live in a source set that release builds never compile, and a build check fails if anything fake reaches the release APK.

## Global constraints

- No behaviour change for real NFC: `NfcReaderController` keeps reader mode, routing and error handling; existing tests stay green unchanged except for the type change below.
- Fakes and the receiver exist only in debug: code in `app/src/fakes/kotlin`, fixtures in `app/src/fakes/fixtures/`, wired into the `debug` and `test` (and `androidTest`) source sets only.
- The receiver is protected: registered in `app/src/debug/AndroidManifest.xml`, `android:exported="true"`, `android:permission="android.permission.DUMP"` (granted to `adb shell`, not to apps).
- Package: `io.github.ziggornif.spooltag.nfc.fake`.

## Interfaces

- `interface DiscoveredTag { val uidMsbFirst: ByteArray; val techs: List<String>; fun open(): TagTransport? }` (main source set, `nfc/DiscoveredTag.kt`). `open()` returns null for an unsupported technology (callers keep throwing `UnsupportedTag(techs)`).
- `fun android.nfc.Tag.asDiscoveredTag(): DiscoveredTag` (main) wraps today's `toTransportOrNull`.
- `NfcDiscoveryRouter<DiscoveredTag>` replaces `NfcDiscoveryRouter<Tag>`; `ReceiveTags { tag: DiscoveredTag -> }`.
- A process-wide entry point the debug receiver can reach: `object TagDiscoveryBus { fun deliver(tag: DiscoveredTag): Boolean }` (main, no-op-safe: returns false when no scan screen listens; `NfcReaderController` registers/unregisters its router with it while attached).
- Debug: `FakeTagReceiver` handling action `io.github.ziggornif.spooltag.debug.FAKE_TAG` with extras `tag` (fixture name) and optional `reset` (boolean, restore the fixture's original bytes). Fake tag state persists in memory per fixture until `reset` or process death, so writes are visible on the next read.
- Debug: `FakeTags` registry: `fun get(name: String): FakeDiscoveredTag?`, `fun reset(name: String)`, `val names: List<String>`.

## Fixtures (`app/src/fakes/fixtures/`)

| name | content | behaviour |
| --- | --- | --- |
| `prusament` | the real `prusament-petg-prusa-orange.bin` (move it here, keep the opt-core copy) | SLIX2, UID E00401086625DA8E, no protection |
| `blank` | 320 zero bytes | SLIX2 blank tag, UID E004010812345678 |
| `protected` | a valid OpenPrintTag image with `write_protection = protect_page_unlockable` | SLIX2, main blocks write-protected until password `01020304` is set |
| `locked` | a valid image with `write_protection = irreversible` | all blocks except aux reported locked |
| `ntag` | — | techs `[NfcA, MifareUltralight]`, `open()` returns null (unsupported) |
| `flaky` | copy of `prusament` | loses the connection after 3 written blocks once, then behaves normally (tests the incomplete-write / retry / abandon flow) |

Generated images (`protected`, `locked`) are produced by a small JVM test helper with `TagImage` + `OptRecord` and committed as `.bin`, with a `README.md` saying how they were built.

## Task F1: Discovery abstraction, fake tags, adb injection, release guard

- Refactor main code to `DiscoveredTag` / `TagDiscoveryBus` (ScanScreen, RawReadScreen, NfcReaderController).
- Create the `fakes` source set (Gradle: add `src/fakes/kotlin` to `debug`, `test` and `androidTest` Kotlin sources; add `src/fakes/fixtures` to debug assets under `fake-tags/` and to test resources), move `FakeSlix2Tag` there (unit tests keep using it), add `FakeDiscoveredTag`, `FakeTags`, `FakeTagReceiver`, debug manifest entry, fixtures.
- Release guard: Gradle task `verifyReleaseHasNoFakeTags` wired into `check`: assembles nothing new, but inspects the merged release manifest and the release APK (zip entries + dex class names via `apkanalyzer` or by reading `classes*.dex` strings) and fails if `FakeTagReceiver`, the `nfc.fake` package or `fake-tags/` assets are present.
- Docs: `docs/fake-tags.md` (how to use from adb, fixtures list, the safety rule).
- Tests (JVM): `discoveredTagWrapsUnsupportedTechAsNull`, `busDeliversOnlyWhenAScanScreenListens`, `fakeTagStatePersistsAcrossReads`, `resetRestoresFixture`, `flakyLosesConnectionOnceThenWorks`, `protectedFixtureNeedsPassword`, `lockedFixtureRefusesReuse`; all existing tests green.
- Manual check on the emulator (paste output): `adb shell am broadcast -a io.github.ziggornif.spooltag.debug.FAKE_TAG --es tag prusament` while "Lire un tag" is open shows "Bobine scannée" for PETG Prusa Orange; on a release build the same broadcast does nothing (receiver absent).
- Commit: `feat(app): debug-only fake NFC tags injectable via adb`.

## Task F2: End-to-end UI tests on an emulator

- `app/src/androidTest/`: Compose UI tests driving the real app (`createAndroidComposeRule<MainActivity>`), injecting tags through `TagDiscoveryBus`/`FakeTags` directly (no adb needed in-process):
  1. `readPrusamentThenWeighUpdatesRemaining`: read `prusament`, "Mettre à jour le poids", weigh 472 g, write, re-read → "195 g".
  2. `writeBlankTagFromLibrary`: library → PLA générique → "Écrire sur un tag" → inject `blank` → success; re-read shows the PLA.
  3. `reuseProtectedWithWrongThenRightPassword`.
  4. `lockedTagCannotBeReused`.
  5. `unsupportedTagShowsMessage` (`ntag`).
  6. `interruptedWriteCanBeRetried` (`flaky`).
- Each test resets the fixtures it uses.
- `.github/workflows/e2e.yml`: `workflow_dispatch` + nightly cron, `reactivecircus/android-emulator-runner` (latest major), an x86_64 emulator image available on GitHub runners (API 36 google_apis is fine: minSdk 29, compile 37), `./gradlew :app:connectedDebugAndroidTest`, upload reports on failure. Not part of `ci.yml` (too slow for every push).
- Local run documented in `docs/fake-tags.md` (`./gradlew :app:connectedDebugAndroidTest` with an emulator running).
- Commit: `test(app): end-to-end NFC flows on emulator with fake tags`.

## After F1 (Claude): README screenshots

Emulator + `adb` injection for Scan, "Bobine scannée" and weight update, both themes, then README update (plan-ui-v2 U8).
