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
API 36. Newest stable API certification is still pending. The planned production
APK includes arm64 phones and x86_64 emulators. No real phone has been tested.

## Screenshots

| Home | Search | Handwriting | Dark theme |
| --- | --- | --- | --- |
| ![Home](docs/screenshots/home.png) | ![Search](docs/screenshots/search.png) | ![Handwriting](docs/screenshots/ink.png) | ![Dark theme](docs/screenshots/dark.png) |

These captures document the earlier preview. Updated interaction evidence is
being collected; the images are not a release claim.

## Privacy and voice

There is no account, telemetry or internet permission. Learning stays in the
app's private storage, and clearing app data resets it. No speech audio is saved.
The bridge requests only the microphone permission and only on interaction.

Voice currently requires Android's explicitly on-device speech service, available
on some API 31+ devices. It never falls back to the generic recognizer, which
might send audio to a server. On unsupported devices, typing and drawing remain
available. A bundled offline decoder and synthesized-speech emulator tests are
still required before voice support can be considered complete. Optional future
web/weather actions will need their own clear network disclosures.

## Build and check

Tools: Rust 1.91.1 or newer with cargo, rustfmt and clippy; JDK 17; zip; Android SDK
platform 36 and build-tools 35.0.1; Android NDK 28.1.13356709. Set
`ANDROID_SDK_ROOT` and `ANDROID_NDK_HOME` to their installation directories.

```sh
rustup target add aarch64-linux-android x86_64-linux-android
cargo fmt --check
cargo clippy --workspace --all-targets -- -D warnings
cargo test --workspace
bash scripts/build-android.sh
```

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

The recorded API 30 phone smoke suite passed 15 checks; a later rerun passed
18 checks, including two keyboard/search-state regressions found by an APK reviewer. Two independent code reviews
verified the demonstrated fixes, and independent capture review found readable
screens without visible overlap. The [validation record](docs/VALIDATION.md)
describes exactly what was exercised and what remains.

The following measurements are historical, from the earlier preview binary
identified in the validation record. They do not benchmark the changed home UI.

On a 720 × 1280, 320 dpi emulator with two virtual CPUs, 1536 MiB RAM and software
graphics, ten cold launches measured **2135.5 ms median / 3301 ms p95** to the first
frame using `am start -W`. This is a startup proxy, not a direct measurement of
input readiness. Idle memory after ten seconds was **21,600 KiB PSS**. These are
emulator measurements, not phone performance. The complete UI matrix, direct
interactive timing and 60 Hz target remain unfulfilled.

Frame traces measured 120 scrolling frames (p50 **49.97 ms**, p95 **86.98 ms**,
p99 **103.13 ms**; **115** over 16.67 ms) and 38 drawing/recognition frames
(p50 **12.65 ms**, p95 **99.53 ms**, p99 **130.04 ms**; **14** over 16.67 ms).
The **zero-missed-frame target was not met** on this software-rendered profile.
These traces cover twelve drawer swipes and one injected 33-point L plus
recognition; they are not a general performance certification.

[CI builds and tests](https://github.com/bddap-bot/inkthrum/actions/runs/52018095949)
produce a development APK for arm64 and x86_64. A tag workflow is configured for
signed releases, but deliberately refuses publication while acceptance items
remain unchecked. There is no signed release URL yet.

## License

MIT OR Apache-2.0, at your option. See [MIT](LICENSE-MIT) and
[Apache-2.0](LICENSE-APACHE). No code, art or trademarks from another launcher are
included. The name was checked for repository availability and exact-name web
matches; this is not legal trademark clearance.
