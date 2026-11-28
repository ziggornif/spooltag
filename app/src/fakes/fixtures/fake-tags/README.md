# Fake tag images

- `prusament-petg-prusa-orange.bin` is the captured Prusament SLIX2 image also used by opt-core. The `flaky` fixture starts from an independent in-memory copy of this image.
- `blank.bin` contains 320 zero bytes.
- `protected.bin` and `locked.bin` use a 320-byte `TagImage` with a default auxiliary region. The JVM helper in `FakeTagsTest` writes a Generic PLA main section via `OptRecord.withMain`, with `write_protection` set to `protect_page_unlockable` and `irreversible` respectively.

Generate the two protected images from the repository root.

```sh
SPOOLTAG_GENERATE_FAKE_FIXTURES="$PWD/app/src/fakes/fixtures/fake-tags" ./gradlew :app:testDebugUnitTest \
  --tests '*FakeTagsTest.protectedFixtureNeedsPassword' \
  --tests '*FakeTagsTest.lockedFixtureRefusesReuse' --rerun-tasks
```

A normal test run checks that the committed bytes match the generator and exercises both fixtures through the NFC session.
