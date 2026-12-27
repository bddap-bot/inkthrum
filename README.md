# Inkthrum

An original Android home screen for finding apps by name, handwriting and habit.
A quiet list keeps the next action close; a hold-to-talk control is being built
for spoken app names.

**Development preview: not ready to replace your daily launcher.** There is no
published release yet. The [feature checklist](docs/FEATURES.md) records the full
scope, historical research, unfinished behavior and release gates.

## What works in the current implementation

The Rust core provides accent-insensitive Unicode search, typo-tolerant voice
candidate matching, time-of-day recommendations, profile-aware app identity,
versioned local learning, and cancellation-safe voice sessions. The geometric
handwriting prototype appends a letter directly after drawing over the home list.
Draw another letter to narrow the query, swipe left to erase, or use an optional
letter alternative to correct it. Type opens the keyboard when preferred. Its real-world recognition
accuracy has not been established.

The home screen shows time, date, app icons and compact navigation. Clock/date
open system actions; home-role setup and the input guide are in Launcher settings.
The Android bridge displays native controls, enumerates apps through
LauncherApps, forwards input to Rust, and requests the system home role. Widget,
contact, web, weather, calendar, media and favorites interfaces are unfinished.
Do not interpret a working core or a development APK as full feature parity.

## Install

No release APK is available. Developers can build a debug-signed APK using the
instructions below and install it into a disposable emulator with
`adb install -r build/inkthrum.apk`. Open Inkthrum from the app drawer. Use **Launcher settings → Set as default home** only if you want to test the system launcher role; Android's Default apps
settings lets you change it back.

Minimum Android version: Android 11, API 30 (2020). The current manifest targets
API 36. The bounded home-flow matrix covers API 30 and API 37; full newest-stable
certification is still pending. The planned production
APK includes arm64 phones and x86_64 emulators. No real phone has been tested.

## Screenshots

| Home | Search | Handwriting | Dark theme |
| --- | --- | --- | --- |
| ![Home](docs/screenshots/home.png) | ![Search](docs/screenshots/search.png) | ![Handwriting](docs/screenshots/ink.png) | ![Dark theme](docs/screenshots/dark.png) |

These captures show the handwriting-first development UI. They were independently
reviewed for visible layout and compared with established launcher designs;
they are not a release claim. See the [validation record](docs/VALIDATION.md)
for the exact binary and the limits of device coverage.

## Privacy and voice

There is no account, telemetry or internet permission. Learning stays in the
app's private storage, and clearing app data resets it. No speech audio is saved.
Microphone access is the only runtime permission request, made on interaction.
The [normal alarm permission](https://developer.android.com/reference/android/Manifest.permission#SET_ALARM)
lets the clock shortcut open the system alarm list;
Inkthrum does not create or change alarms.

Hold to talk uses the bundled Vosk English model on API 30 and later. Press to
record, release to decode, and tap a candidate to launch it. No audio leaves the
phone, including when online: Inkthrum has no network permission and calls no
system or remote speech recognizer. At most 15 seconds of audio is recorded and held only in memory during processing; recording is canceled on interruption or newer input. Microphone denial
leaves typing and handwriting available. The model is English-only and unfamiliar
app names may need typing; matching considers several hypotheses and tolerates
misspellings. The model is extracted from the APK into private storage on first
use, so the first result takes longer.

Speech dependencies: [Vosk Android 0.3.47](https://github.com/alphacep/vosk-api)
and [small English US 0.15 model](https://alphacephei.com/vosk/models), both
Apache-2.0. Their pinned downloads are checked by SHA-256 during builds. APKs
include both supported architectures and the model; no runtime model download
or account is required. See [third-party notices](docs/THIRD-PARTY.md).

## Build and check

Tools: Rust 1.91.1 or newer with cargo, rustfmt and clippy; JDK 17; Python 3; zip; Android SDK
platform 36 and build-tools 35.0.1; Android NDK 28.1.13356709. Set
`ANDROID_SDK_ROOT` and `ANDROID_NDK_HOME` to their installation directories.

```sh
rustup target add aarch64-linux-android x86_64-linux-android
cargo fmt --check
cargo clippy --workspace --all-targets -- -D warnings
cargo test --workspace
bash scripts/build-android.sh
```

Builds download the pinned speech dependencies once into the ignored build directory.
The script uses the SDK's aapt2, D8, zipalign and apksigner directly. It builds the
Rust shared library for both ABIs and a small Java framework bridge. No Gradle
plugin is required. Set `ABIS=x86_64` for an emulator-only development build.
Generated development signing keys remain under the ignored build directory.
The Java bridge contains Android API adaptation and native View presentation;
search, ranking, storage, handwriting and voice matching are Rust code.

## Validation status

Unit tests cover empty and large catalogs, install/removal snapshots, Unicode
names, fuzzy ranking, profile identity, time-of-day learning, storage corruption
and recovery, and voice lifecycle. Independent review found fuzzy-score overflow,
unbounded pre-normalization queries and incomplete Unicode case handling; each
has a regression test and fix.

The current home-flow suite passes 31 automated checks on each of four profiles:
API30 and API37, each at 720 × 1280 and 1200 × 1920. The
[validation record](docs/VALIDATION.md) identifies the APK, completed emulator
runs, source reviews and coverage limits. The complete feature matrix, real
speech, independent-writer recognition, TalkBack and large-font testing remain
open. A fresh image-only review scored the current design **7/10** and withheld
finished-product approval. Input-action grouping, search hierarchy, tablet
composition and instructional density still need refinement.

Current measurements use API 30 at 720 × 1280, 320 dpi, two virtual CPUs,
2048 MiB effective RAM and SwiftShader software graphics. Ten cold launches
measured **1127.5 ms median / 1292 ms p95** to first frame using `am start -W`.
This is a proxy, not direct input readiness. After ten seconds idle, memory was
**22,958 KiB PSS**. These are emulator measurements, not phone performance.

Across twelve drawer swipes, **115 of 119 frames** exceeded 16.67 ms
(p50 **63.80 ms**, p95 **108.04 ms**, p99 **114.44 ms**). One injected 33-point L
and recognition produced **10 of 35 frames** over budget (p50 **9.79 ms**,
p95 **86.24 ms**, p99 **108.59 ms**). The **zero-missed-frame target failed**.
[Exact samples, raw memory output and provenance](docs/validation/home-api30-metrics.json)
identify the development APK; a rebuilt or CI artifact is not certified
byte-identical. Earlier preview measurements remain separately qualified in the
validation record. Differences between emulator runs do not establish a
performance optimization.

[CI builds and tests](https://github.com/bddap-bot/inkthrum/actions/workflows/checks.yml)
produce a development APK for arm64 and x86_64. A tag workflow is configured for
signed releases, but deliberately refuses publication while acceptance items
remain unchecked. There is no signed release URL yet.

## License

MIT OR Apache-2.0, at your option. See [MIT](LICENSE-MIT) and
[Apache-2.0](LICENSE-APACHE). No code, art or trademarks from another launcher are
included. The name was checked for repository availability and exact-name web
matches; this is not legal trademark clearance.
