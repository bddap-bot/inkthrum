# Inkthrum

An original Android home screen for finding apps by name, handwriting and habit.
A quiet list keeps the next action close; hold-to-talk finds spoken app names offline.

**Development preview: not ready to replace your daily launcher.** There is no
published release yet. The [feature checklist](docs/FEATURES.md) records the full
scope, historical research, unfinished behavior and release gates.

## What works in the current implementation

The Rust core provides accent-insensitive Unicode search, typo-tolerant voice
candidate matching, time-of-day recommendations, profile-aware app identity,
versioned local learning, and cancellation-safe voice sessions. Handwriting
appends a letter after drawing over the home list. A small bundled classifier
runs in Rust and carries several letter hypotheses into app search. Draw another
letter to narrow results, swipe left to erase, or tap a letter alternative.
Type opens the keyboard when preferred.

**Handwriting remains below the release bar:** first-choice accuracy is 89.47%
(1,861/2,080) and top-three is 96.54% (2,008/2,080) on 20 held-out writers.
First-choice 92% is an aim; the gate is retrieval within three percentage points
of paired true-letter input at every length. Full-alphabet catalog scoring gives:

| Letters | Recognized | True letters | Loss (points) |
| --- | ---: | ---: | ---: |
| One | 50.78% | 55.98% | 5.20 |
| Two | 90.91% | 95.30% | 4.39 |
| Three | 95.58% | 97.01% | 1.43 |

Only the third-letter gate passes. See [writer splits, calibration and measurements](docs/HANDWRITING.md).
These are isolated stylus recordings, not a natural finger-writing study.

<details>
<summary>Held-out first-choice confusion by letter</summary>


Each row contains 80 held-out samples; error entries name predicted classes.
| Expected | Correct / 80 | Wrong first choices (predicted: count) |
| --- | ---: | --- |
| A | 79 | G: 1 |
| B | 76 | V: 3, F: 1 |
| C | 78 | E: 2 |
| D | 76 | B: 2, J: 1, U: 1 |
| E | 75 | L: 3, F: 2 |
| F | 76 | S: 3, G: 1 |
| G | 73 | S: 2, A: 2, H: 1, Z: 1, Q: 1 |
| H | 70 | U: 4, Y: 2, A: 2, F: 1, L: 1 |
| I | 65 | L: 4, J: 3, G: 2, S: 2, F: 1, Y: 1, O: 1, T: 1 |
| J | 64 | D: 5, F: 3, S: 3, Z: 2, U: 1, I: 1, Y: 1 |
| K | 70 | H: 5, N: 2, B: 1, X: 1, R: 1 |
| L | 67 | D: 5, E: 4, I: 2, C: 1, K: 1 |
| M | 72 | N: 5, U: 2, W: 1 |
| N | 64 | R: 3, M: 3, U: 3, W: 3, H: 2, V: 1, A: 1 |
| O | 78 | V: 1, G: 1 |
| P | 68 | R: 3, V: 3, F: 2, M: 2, L: 1, G: 1 |
| Q | 69 | G: 6, Z: 2, L: 1, O: 1, A: 1 |
| R | 71 | A: 2, B: 2, L: 1, Y: 1, T: 1, H: 1, Z: 1 |
| S | 71 | G: 5, J: 2, F: 1, V: 1 |
| T | 70 | I: 2, R: 2, C: 1, G: 1, B: 1, V: 1, H: 1, Z: 1 |
| U | 70 | N: 3, A: 2, W: 2, K: 1, J: 1, V: 1 |
| V | 74 | U: 4, R: 1, Y: 1 |
| W | 76 | V: 2, U: 1, A: 1 |
| X | 66 | I: 4, R: 2, K: 2, F: 2, A: 1, B: 1, J: 1, Y: 1 |
| Y | 71 | G: 3, F: 2, U: 2, I: 1, X: 1 |
| Z | 72 | E: 2, T: 1, D: 1, G: 1, Y: 1, O: 1, J: 1 |

</details>

Typed search handles Unicode labels, case folding and accents. Han labels also
match joined or spaced pinyin (for example, `ditu` or `di tu` for 地图), using
one default reading per character. Polyphonic phrases may need their native
spelling. Exact original labels rank above transliteration. Handwriting currently
offers Latin A–Z candidates only; it does not recognize Han, kana or other scripts,
and shorter-query retrieval remains below the release bars. Use the
system keyboard for those names. UI text and the speech model remain English.

The home screen shows time, date, app icons and compact navigation. Clock/date
open system actions; home-role setup and the input guide are in Launcher settings.
The Android bridge displays native controls, enumerates apps through
LauncherApps, forwards input to Rust, and requests the system home role. Four favorites can be pinned and managed; hidden suggestions can be restored in settings.
The drawer supports scrolling, an alphabet index and edge navigation. Long press
opens app information and, for personal-profile apps, the system uninstall confirmation. Optional web actions
open a chosen search provider in your browser (or Android’s configured link handler). Opt-in contact search opens a dialer or message draft for confirmation. An optional
calendar header shows the next event and opens it in the system-selected calendar
app. Optional media controls operate active Android playback sessions. Appearance
settings offer native or framed app icons and system wallpaper behind an opaque
content panel. A widget page supports the system picker, configuration, three sizes, ordering and removal. An optional weather header fetches current conditions from Open-Meteo after explicit consent.
Do not interpret a working core or a development APK as full feature parity.

## Install

No release APK is available. Developers can build a debug-signed APK using the
instructions below and install it into a disposable emulator with
`adb install -r build/inkthrum.apk`. Open Inkthrum from the app drawer. Use **Launcher settings → Set as default home** only if you want to test the system launcher role; Android's Default apps
settings lets you change it back.

Minimum Android version: Android 11, API 30 (2020). The current manifest targets
API 36. The feature matrix passes on API 30 and Android 17 QPR2 (API 37.2),
at both phone and tablet sizes. The planned production
APK includes arm64 phones and x86_64 emulators. No real phone has been tested.

## Screenshots

| Home | Search | Handwriting | Dark theme |
| --- | --- | --- | --- |
| ![Home](docs/screenshots/home.png) | ![Search](docs/screenshots/search.png) | ![Handwriting](docs/screenshots/ink.png) | ![Dark theme](docs/screenshots/dark.png) |

These API30 phone captures record the compatibility baseline. A fresh image-only
sanity check found portrait controls legible, but identified a partly obscured
result above the landscape phone keyboard and unfinished tablet composition.
This is not finished-product approval. Synthetic installed-app fixtures are visible in the list. See the [validation record](docs/VALIDATION.md)
for the exact binary and the limits of device coverage.

## Privacy and voice

There is no account or telemetry. Internet access is used only for optional weather requests described below. Learning stays in the
app's private storage, and Reset learning removes launch history while preserving favorites, hidden apps and settings; clearing app data resets all of them. No speech audio is saved.
Microphone and optional contacts, calendar and foreground location access are
requested only on interaction. Contact names/numbers and event titles remain in
memory and are never saved by Inkthrum. Disable a feature or revoke its permission
to remove its cached data. Contact actions only open a dialer or message draft;
the other app requires your confirmation before calling or sending. Calendar
events come from your visible device calendars; Inkthrum does not sync an account.
Location learning is disabled by default. Enable it in Launcher settings to learn
which apps you launch in nearby areas. Rust rounds fixes to a 0.05° latitude/longitude
grid (about 5.6 km north/south); only area counts attached to confirmed launches
are saved, never raw coordinates. Stale or unavailable fixes fall back to time
and frequency. Disable location learning or revoke permission to forget area
counts. Location learning sends no location; optional weather has separate consent and sends rounded coordinates only on explicit requests. Neither feature collects location in the background.
The [normal alarm permission](https://developer.android.com/reference/android/Manifest.permission#SET_ALARM)
lets the clock shortcut open the system alarm list;
Inkthrum does not create or change alarms. REQUEST_DELETE_PACKAGES lets a long press
open Android's uninstall confirmation; it grants no silent deletion ability.

Web actions are disabled by default. Enable them under Launcher settings, then
choose DuckDuckGo, Google or Bing. Tapping **Search web** opens the system-selected
browser with the query. The browser can send that query and its normal network
metadata to the chosen provider; its privacy settings apply. Typing, drawing,
ranking and changing providers send no query. Disable Web actions to remove the
web option. There is no remote suggestion service.

Hold to talk uses the bundled Vosk English model on API 30 and later. Press to
record, release to decode, and tap a candidate to launch it. No audio leaves the
phone, including when online: the weather transport does not receive audio, and Inkthrum calls no system or remote speech recognizer. At most 15 seconds of audio is recorded and held only in memory during processing; recording is canceled on interruption or newer input. Microphone denial
leaves typing and handwriting available. The model is English-only and unfamiliar
app names may need typing; matching considers several hypotheses and tolerates
misspellings. Recognition first considers installed app names present in the English
dictionary. When that produces no usable app candidate, general recognition supplies
fuzzy alternatives; this fallback is conditional and cannot guarantee unfamiliar
brand names. Unknown speech never opens an app. The model is extracted from the APK into private storage on first
use, so the first result takes longer.

Speech dependencies: [Vosk Android 0.3.47](https://github.com/alphacep/vosk-api)
and [small English US 0.15 model](https://alphacephei.com/vosk/models), both
Apache-2.0. Their pinned downloads are checked by SHA-256 during builds. APKs
include both supported architectures and the model; no runtime model download
or account is required. See [third-party notices](docs/THIRD-PARTY.md).

Media controls require an explicit opt-in and Android notification access to
discover active media sessions. Inkthrum uses session metadata and transport
controls only; it does not inspect or save notification content. Disable Media
controls to hide playback, or revoke notification access in Android settings.

## Optional weather

Weather uses [Open-Meteo](https://open-meteo.com/en/docs), with no key or account.
Its free endpoint is for personal, non-commercial use; this app has no advertising
or subscriptions. [Service terms](https://open-meteo.com/en/terms) apply. Weather
data is attributed to Open-Meteo in the header; the consent dialog names its
[CC BY 4.0 license](https://creativecommons.org/licenses/by/4.0/).

Choose **Launcher settings → Weather → Enable** to consent. Enable and each tap
on **Refresh** send latitude and longitude rounded to 0.1°, your IP address, and
normal HTTPS metadata (including the Inkthrum user agent) to `api.open-meteo.com`.
These actions run while Home is visible. There is no automatic or background
refresh. The same disclosure appears before consent. Location permission is
requested separately; weather does not enable location-based app learning.
Coordinates and weather readings remain in memory and are not saved.

The header shows a clear unavailable state when disabled, denied, offline,
without a recent location, or after a failed/stale response. Tap it to refresh;
long press or use Weather settings for units and consent. Celsius/Fahrenheit
conversion is local and makes no request. Disable prevents new requests and
discards pending results. A request already started may still transmit while
cancellation takes effect; transmitted data cannot be recalled.
Audio, contacts, app names and handwriting never enter the weather request.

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

The compatibility-matrix APK passes **352 checks across fourteen feature suites on each of
four profiles**: API 30 and API 37.2, each at 720×1280/320 dpi and
1440×2560/240 dpi. The [matrix records](docs/VALIDATION.md#current-compatibility-matrix)
identify the exact APK, image revisions, named assertions and test binaries.
Speech includes synthesized audio in airplane mode. Independent-writer
recognition and real-phone speech accuracy remain open. Accessibility layout
fixes and actual TalkBack checks are recorded separately in the
[accessibility validation](docs/ACCESSIBILITY.md); finished-product approval remains open. A reproduced synthesized-input failure was traced to missing decoder alternatives.
Vocabulary adaptation now passes 19 direct/replay/microphone checks, including ten
fresh virtual captures, plus the 20-case held-button suite. This narrow result
does not establish broad recognition accuracy. The first whole-product visual review remains **No, 6/10**;
[review findings](docs/REVIEW.md) document the remaining design and code issues.
A reproduced oversized-label startup failure now preserves configured widget
bindings and saved preferences; its Android regression is linked there.

Ten force-stop launches on the API 30 phone profile measured **2,176.3 ms median /
2,569.0 ms p95** to verified interaction. An observer in a separate process
checks that Inkthrum is stopped, starts it, injects a tap on Apps in the focused
window and waits for the alphabetical drawer to respond. This is an upper bound
including shell dispatch, accessibility reads and touch/response observation;
it is not a first-frame proxy or Android TTFD telemetry. The control itself was
observed at **1,506.6 ms median / 1,830.4 ms p95**. Percentiles use nearest rank;
with ten trials, p95 is the largest sample.

These are process-cold, filesystem-cache-warm launches after onboarding, with
optional providers and notification-listener access off, 40 launchable fixture
and system activities, two virtual CPUs, 2048 MiB guest RAM and SwiftShader
graphics at 720×1280/320 dpi. Idle memory was **29,645 KiB PSS**, ten seconds
after a further fresh launch. [All ten samples, raw memory output and exact
APK/image identities](docs/validation/startup-api30-phone.json) are recorded.
No real-phone, boot-cold, first-install or peak-memory claim is made.

Frame timing on the same API 30 profile does **not** pass the performance gate.
A stock Android list was measured first; it also missed most deadlines. The
required host-rendering attempt failed before boot because no valid GLES context
could be created. After restoring SwiftShader, the reference and app were
measured in the same emulator session:

| Flow | Frames | p50 / p95 / p99 (ms) | Over 16.67 ms |
| --- | ---: | --- | ---: |
| Stock list, 12 swipes | 488 | 51.75 / 90.22 / 118.88 | 444 (90.98%) |
| App drawer, 12 identical swipes | 265 | 117.73 / 204.95 / 253.34 | 246 (92.83%) |
| Draw and recognize L, 10 trials | 419 | 21.30 / 181.87 / 271.79 | 244 (58.23%) |

The app scroll is slower than the reference, and drawing has worse tail times,
so neither the zero-missed-frame target nor the allowed relative emulator gate
is met. **Real-phone frame timing was not measured.** The reference has 40 plain
text rows; the app retains its icons and header. Frames use `FrameCompleted`
minus `IntendedVsync`, with per-gesture resets to avoid ring-buffer rollover.
[Raw traces, flagged-row counts, the host-rendering failure and comparison](docs/validation/frames-api30-comparison.json)
retain all results. These measurements do not establish a performance improvement.

[CI builds and tests](https://github.com/bddap-bot/inkthrum/actions/workflows/checks.yml)
produce a development APK for arm64 and x86_64. A tag workflow is configured for
signed releases, but deliberately refuses publication while acceptance items
remain unchecked. There is no signed release URL yet.

## License

MIT OR Apache-2.0, at your option. See [MIT](LICENSE-MIT) and
[Apache-2.0](LICENSE-APACHE). No code, art or trademarks from another launcher are
included. The name was checked for repository availability and exact-name web
matches; this is not legal trademark clearance.
