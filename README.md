# Inkthrum

An original Android home screen for finding apps by name, handwriting and habit.
A quiet list keeps the next action close; hold-to-talk finds spoken app names offline.

Download the
[signed v0.1.0 APK](https://github.com/bddap-bot/inkthrum/releases/download/v0.1.0/inkthrum.apk)
(about 50 MB), available without an account.
[Release notes](https://github.com/bddap-bot/inkthrum/releases/tag/v0.1.0) list the remaining limitations. The [feature checklist](docs/FEATURES.md) records the full
scope, historical research, unfinished behavior and release gates.

## What works in the current implementation

The Rust core provides accent-insensitive Unicode search, typo-tolerant voice
candidate matching, time-of-day recommendations, profile-aware app identity,
versioned local learning, and cancellation-safe voice sessions. Handwriting
appends a letter after drawing over the home list. A small bundled classifier
runs in Rust and carries several letter hypotheses into app search. Draw another
stroke within 420 ms to finish the same letter. After the choices appear,
drawing adds a letter even if you start over a choice. Tap a choice to replace
the last letter, or swipe left to erase. A straight line favors visible app
names starting with the resulting query, then names containing it. Search
ignores case, so the choices show **i** and **L** for the two letter shapes. Results can include other readings of the strokes, even when a name doesn’t contain the displayed letters.
Slide up or down over the icons to scroll a long list of matches. You can scroll
spoken results from anywhere on a row. Tap **Type** to use the keyboard.

**Handwriting accuracy is a named first-release cut.** The recognizer ships
unadapted: on 20 held-out writers in the broader remaining-sample comparison,
retrieval loses **4.0 percentage points after two letters** and **1.2 after three**
against perfect letters. Adaptation on 30 confirmed letters reached **3.3 points**
after two and is not shipped. The first release does not wait for further fitting.

In the earlier full-alphabet evaluation, first-choice accuracy is 89.47%
(1,861/2,080) and top-three is 96.54% (2,008/2,080) on 20 held-out writers.
First-choice 92% was an aim; the former gate required retrieval within three percentage points
of paired true-letter input after two and three letters. One-letter retrieval is reported without a gate. Full-alphabet catalog scoring gives:

| Letters | Recognized | True letters | Loss (points) |
| --- | ---: | ---: | ---: |
| One | 50.78% | 55.98% | 5.20 |
| Two | 90.91% | 95.30% | 4.39 |
| Three | 95.58% | 97.01% | 1.43 |

This earlier protocol also missed the former two-letter bar. See [writer splits, calibration and measurements](docs/HANDWRITING.md).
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
and two-letter retrieval remains below the former accuracy target. Use the
system keyboard for those names. UI text and the speech model remain English.

The home screen shows time, date, app icons and compact navigation. Clock/date
open system actions; home-role setup and the input guide are in Launcher settings, opened by **Customize** at the top right.
The Android bridge displays native controls, enumerates apps through
LauncherApps, forwards input to Rust, and requests the system home role. Long press an app to pin it to the next of four favorite slots. Use **Customize → Favorites** to reorder them. While pinned, it
stays out of the suggestions above the dock. Long press it again to unpin it.
The dock appears on Home. Pinning a hidden app restores it to search.
Hiding an app removes it from favorites, suggestions and search.
It stays in **Apps**. Restoring search visibility leaves it unpinned. Choose **Pin favorite and restore to search** to do both. Long press it there to restore it or use **Hidden apps** in settings.
The drawer supports scrolling and an alphabet index. Swipe in from the lower right screen edge to open it. With gesture navigation, Android can reserve the upper edge for Back. Start beside the bottom controls. Long press
opens app information and, for personal-profile apps, the system uninstall confirmation. Optional web actions
open a chosen search provider in your browser (or Android’s configured link handler). Opt-in contact search opens a dialer or message draft for confirmation. An optional
calendar header shows the next event and opens it in the system-selected calendar
app. Optional media controls operate active Android playback sessions. Appearance
settings offer native or framed app icons and system wallpaper behind an opaque
content panel. A widget page supports the system picker, configuration, three sizes, ordering and removal. Under **Manage widget**, switch to a light background for dark lettering or boost contrast for pale text on a pale background. Boosting can lose photo detail. An optional weather header fetches current conditions from Open-Meteo after explicit consent.
If the launcher dies while a widget picker is visible and unsaved, add the widget
again after restart; that pending transaction cannot resume. [Cuts and remaining
release work](docs/SCOPE.md).

## Install

1. On your Android phone, download **inkthrum.apk** from the
   [release](https://github.com/bddap-bot/inkthrum/releases/tag/v0.1.0).
   No GitHub account is required.
2. Open the downloaded file. If Android blocks installation, follow its Settings
   prompt to allow **Install unknown apps** for the browser or file manager you used,
   then return to the file and tap **Install**. You can turn that permission off afterward.
3. Open **Inkthrum** from your current app drawer. Follow the input guide or tap
   **Skip**. Try typing, handwriting, or holding **Hold to talk** and releasing it.
   Grant microphone permission when prompted if you want speech search.
4. To use it as your launcher, tap **Customize** at the top right of Inkthrum, then **Set as default home**,
   and select **Inkthrum** in Android's chooser. To switch back, use Android
   **Settings → Apps → Default apps → Home app**, then select your previous launcher
   (wording varies by phone). To remove Inkthrum afterward, open Android
   **Settings → Apps → Inkthrum → Uninstall**.

For an emulator, use `adb install -r inkthrum.apk`. A development APK uses a
separate signing key: uninstall that build before installing the signed release;
uninstalling erases its saved preferences and learning.

Minimum Android version: Android 11, API 30 (2020). The current manifest targets
API 36. The feature matrix passes on API 30 and Android 17 QPR2 (API 37.2),
at both phone and tablet sizes. The signed release
APK includes arm64 phones and x86_64 emulators. No real phone has been tested.

## Screenshots

| Home | Search | Handwriting | Dark theme |
| --- | --- | --- | --- |
| ![Home](docs/screenshots/home.png) | ![Search](docs/screenshots/search.png) | ![Handwriting](docs/screenshots/ink.png) | ![Dark theme](docs/screenshots/dark.png) |

These are from the signed v0.1.0-rc.14 APK on an Android 11 emulator. A fresh viewer
accepted the phone design from an earlier set of 28 phone and tablet captures; the
tablet layout remains unfinished. [That review](docs/validation/design-bounded.json).

[Watch the demo of v0.1.0-rc.14](https://github.com/bddap-bot/inkthrum/releases/download/v0.1.0-rc.14/demo.mp4) (72 seconds, 0.49 MB, silent). [What it shows and how it was checked](docs/reviews/published-demo.md).

## Known gaps

All testing used emulators. No real phone, physical touch, natural voice,
physical microphone, vendor Home handling, hardware frame pacing or battery
use has been checked.

- **Multistroke letters can split during automated replay.** On the Android 17 tablet, some attempts returned two or more letters for a single sample. The [cause is unresolved](https://github.com/bddap-bot/inkthrum/issues/9). One stopped work profile also remained visible beyond the test deadline. [Matrix results and retries](docs/VALIDATION.md#release-matrix).

- [Android’s widget picker](https://github.com/bddap-bot/inkthrum/issues/14) can show different widgets with the same label. On Android 11, Etar and Messaging each had several indistinguishable entries. [Independent picker check](docs/validation/interrupted-flows.md).

- **Q09 frame CPU cost is unmeasured by an accepted method:** the calibration harness failed its burn-overshoot guard. The numerical 20% comparison does not override that failed record; [raw calculations and failure](docs/PERFORMANCE.md#unvalidated-aggregate-cpu-attempt) are retained as an explicit first-release cut.

- **“Inkthrum isn't responding” on an emulator:** seen three times in reviews. Twice the emulator was short of memory. The third time, on rc.5, it had memory to spare; the cause is unknown, and it did not recur in 40 repeats on rc.5 or 40 on rc.7. Tapping Wait recovered it. [Issue #10](https://github.com/bddap-bot/inkthrum/issues/10) has the comparison with the stock launcher. [Sequence tests](docs/validation/sequence-testing.md) also exposed input timeouts during long presses. Menus now open on lift. It has not been checked on a real phone.
- **Short spoken queries can miss.** On an Android 11 emulator the intended app appeared without scrolling in **90/90** button holds (30 English names × three synthetic voices, one word each). A separate fast-start probe missed one of 12. That capture had five gaps in the word, and the same decoder recognized the undamaged input. [Protocol and results](docs/validation/spoken-names.md). This does not measure natural speech, unusual brand names or physical microphones. [Issue #11](https://github.com/bddap-bot/inkthrum/issues/11) records an earlier 34/54 result for “settings”. Try holding briefly before speaking, or type or draw the name.

The design gate is judged on the phone; tablet layout is a known gap:

- [Home suggestions are far from navigation](https://github.com/bddap-bot/inkthrum/issues/2).
- [The app drawer leaves excessive empty space](https://github.com/bddap-bot/inkthrum/issues/3).
- [Typing shifts the working area between input modes](https://github.com/bddap-bot/inkthrum/issues/4).
- [Handwriting results underuse tablet width](https://github.com/bddap-bot/inkthrum/issues/5).
- [Speech results are far from retry and navigation](https://github.com/bddap-bot/inkthrum/issues/6).
- [Android 17's taskbar covers part of the Apps button](https://github.com/bddap-bot/inkthrum/issues/12).

[Two-letter handwriting accuracy](https://github.com/bddap-bot/inkthrum/issues/7) is
a named cut; the recognizer is unadapted. Frame CPU cost is also cut as unmeasured because calibration failed; the unvalidated arithmetic is retained below.
Intermittent emulator observations remain tracked: [Home selection occasionally fails to settle](https://github.com/bddap-bot/inkthrum/issues/8) and [one tablet letter occasionally becomes two](https://github.com/bddap-bot/inkthrum/issues/9). No real phone has
been checked for installation, timing, microphone quality or daily launcher use.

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
record, release to decode (the microphone stays on for 0.3 seconds so the end of the word is kept), and tap a candidate to launch it. No audio leaves the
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

Disabled weather shows no header. Enabled weather shows a clear unavailable state when denied, offline,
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

The release candidate passed **369 checks across fourteen feature suites on each of
four profiles**: API 30 and API 37.2, each at 720×1280/320 dpi and
1440×2560/240 dpi. The [matrix records](docs/VALIDATION.md#release-matrix)
identify the exact APK, image revisions, named assertions and test binaries.
Earlier candidate corrections have [684 scoped speech, deadline and large-text assertions](docs/validation/candidate-regressions.json) across these four profiles, with each phase's APK identified. API37 uses a long virtual speech capture; two shorter synthetic attempts returned no match and “open safety.” That variability is tracked in [issue #11](https://github.com/bddap-bot/inkthrum/issues/11). Speech includes synthesized audio in airplane mode. Independent-writer
recognition and real-phone speech accuracy remain open. Accessibility layout
fixes and actual TalkBack checks are recorded separately in the
[accessibility validation](docs/ACCESSIBILITY.md); the [independent review](docs/reviews/candidate-usability.md) records the fixes and verification. A reproduced synthesized-input failure was traced to missing decoder alternatives.
Vocabulary adaptation now passes 19 direct/replay/microphone checks, including ten
fresh virtual captures, plus the 20-case held-button suite. This narrow result
does not establish broad recognition accuracy. The bounded follow-up accepts the phone;
[latest design record](docs/DESIGN.md) documents the remaining tablet findings,
and the [code-review record](docs/REVIEW.md) retains verified corrections.
A reproduced oversized-label startup failure now preserves configured widget
bindings and saved preferences; its Android regression is linked there.

Ten force-stop launches on the API 30 phone profile measured **1,687.5 ms median /
2,377.0 ms p95** to verified interaction. An observer in a separate process
checks that Inkthrum is stopped, starts it, injects a tap on Apps in the focused
window and waits for the alphabetical drawer to respond. This is an upper bound
including shell dispatch, accessibility reads and touch/response observation;
it is not a first-frame proxy or Android TTFD telemetry. The control itself was
observed at **1,158.2 ms median / 1,967.4 ms p95**. Percentiles use nearest rank;
with ten trials, p95 is the largest sample.

These are process-cold, filesystem-cache-warm launches after onboarding, with
optional providers and notification-listener access off, 40 launchable fixture
and system activities, two virtual CPUs, 2048 MiB guest RAM and SwiftShader
graphics at 720×1280/320 dpi. Idle memory was **28,421 KiB PSS**, ten seconds
after a further fresh launch. [All ten samples, raw memory output and exact
APK/image identities](docs/validation/startup-current-api30-phone.json) are recorded.
No real-phone, boot-cold, first-install or peak-memory claim is made.

**Frame CPU cost is a named first-release cut.** The calibration harness failed its burn-overshoot guard, so frame cost remains unmeasured by an accepted method. Raw arithmetic yielded app/stock totals of 10.42/19.83 ms per frame and drawing UI 1.80, but these are **unvalidated**, not passing performance claims. [Failed calibration and retained raw table](docs/PERFORMANCE.md#unvalidated-aggregate-cpu-attempt). Historical wall-clock measurements followed caching rasterized app icons
and removing redundant background fills. On one API 30 software-rendered boot,
the app drawer measured **183.57 / 557.49 ms p50/p95** and drawing a letter
**85.78 / 481.50 ms**. Stock-list references before and after measured
**76.74 / 310.07 ms** and **171.77 / 513.12 ms**. These wall-clock values were taken on a software renderer and are not comparable for acceptance. No fitting or builds overlapped
these runs, but other host load was uncontrolled. A causal speedup is not claimed.

**Real-phone frame timing was not measured.** The [rendering investigation](docs/PERFORMANCE.md)
contains frame counts, p99, missed deadlines, raw traces, profiles, exact binary
identities and the previous failed host-GPU attempt. These emulator results do
not establish a smooth 60 Hz experience.

[CI builds and tests](https://github.com/bddap-bot/inkthrum/actions/workflows/checks.yml)
produce a development APK for arm64 and x86_64. A tag workflow is configured for
signed releases. Final tags require every acceptance item. The tablet pass is complete and frame CPU cost remains unmeasured.
H03, P06, P07, Q09, Q11, Q14 and Q15 may remain open for a pre-release; all
requirements must be checked or explicitly cut before the final release.
In the broader remaining-sample adaptation comparison, the
candidate’s unadapted handwriting on 20 held-out writers loses
4.0 percentage points after two letters and 1.2 after three versus perfect letters.
Adaptation on 30 letters reached 3.3 points after two letters and is not shipped.
Frame CPU cost is cut as unmeasured because calibration failed, tablet layout is unfinished, and nothing has
been checked on a real phone.

## License

MIT OR Apache-2.0, at your option. See [MIT](LICENSE-MIT) and
[Apache-2.0](LICENSE-APACHE). No code, art or trademarks from another launcher are
included. The name was checked for repository availability and exact-name web
matches; this is not legal trademark clearance.

The [name and exact-name search record](docs/NAMING.md) document Inkthrum’s origin
and the checked repository/product search scope.

## Owner-adaptation result

A bounded offline test used 30 confirmations per held-out writer, then tested the
remaining letters. The bundled model is unchanged. The initial conditional subset
covered only 39.32% of retrieval combinations:

| Letters | Unadapted | Adapted | True letters | Loss: unadapted / adapted (points) |
| --- | ---: | ---: | ---: | ---: |
| One | 3,786/7,360 (51.44%) | 3,786/7,360 (51.44%) | 4,160/7,360 (56.52%) | 5.082 / 5.082 |
| Two | 6,743/7,360 (91.62%) | 6,772/7,360 (92.01%) | 6,989/7,360 (94.96%) | 3.342 / 2.948 |
| Three | 7,036/7,360 (95.60%) | 7,004/7,360 (95.16%) | 7,105/7,360 (96.54%) | 0.938 / 1.372 |

The broader remaining-sample protocol covered 18,688 of 18,720 combinations,
using the same 234-app catalog and identical trials for all conditions:

| Letters | Unadapted | Adapted | True letters | Loss: unadapted / adapted (points) |
| --- | ---: | ---: | ---: | ---: |
| One | 9,449/18,688 (50.56%) | 9,467/18,688 (50.66%) | 10,448/18,688 (55.91%) | 5.346 / 5.249 |
| Two | 17,059/18,688 (91.28%) | 17,192/18,688 (91.99%) | 17,808/18,688 (95.29%) | 4.008 / 3.296 |
| Three | 17,909/18,688 (95.83%) | 17,840/18,688 (95.46%) | 18,128/18,688 (97.00%) | 1.172 / 1.541 |

Adaptation still misses the former two-letter bar, so it was not shipped; H03 is
closed as the named accuracy cut above. First-choice letters were unchanged at 89.86%; top-three letters decreased
from 96.76% to 96.62%. These are offline simulated confirmations, not an Android
adaptation feature. [Protocol, counts and both confusion matrices](docs/HANDWRITING.md#bounded-owner-adaptation-experiment).
