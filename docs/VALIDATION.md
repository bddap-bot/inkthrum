# Development validation

## Release matrix

The [rc.14 run](https://github.com/bddap-bot/inkthrum/releases/download/v0.1.0-rc.14/matrix-rc14.json) covers the same app source as v0.1.0.
Each profile passed all 369 checks across 14 suites. The
[release commit run](https://github.com/bddap-bot/inkthrum/releases/download/v0.1.0-rc.14/matrix-v0.1.0.json) records the revision, image, application
and instrumentation hashes and named assertions. Instrumentation uses the
x86_64 development build with a matching test key. The separate
[recording and screenshots](reviews/published-demo.md) use the public signed APK.

Both Android 11 profiles passed in one invocation each on rc.14. Android 17
needed retries. The phone hit a slow message composer, missed a widget,
displayed the previous clock format, missed the first-run guide and once
produced an empty handwriting query. The tablet encountered the known
[taskbar overlap](https://github.com/bddap-bot/inkthrum/issues/12) with buttons.
Gesture navigation was used for subsequent tablet runs. A favorite action,
the composer, the guide and permission UI also missed deadlines. On one
attempt a stopped work app remained visible after 15 seconds.

Restoring stock Home before instrumentation avoided the launcher automatically
starting between clearing its data and opening the guide. Several Android 17
tablet replays split multistroke letters, including H, T and V. Two diagnostic
runs logging touch delivery passed and are excluded. A clean replay passed all
128 checks. The [intermittent split](https://github.com/bddap-bot/inkthrum/issues/9)
remains unexplained. Complete suite retries establish coverage, not reliability.
The sections below retain earlier measurements at their original revisions.

## Candidate correction regressions

[684 scoped assertions](validation/candidate-regressions.json) cover speech capture/lifecycle, separate recording/decoding deadlines, visible home-role setup, and 200% text at phone/tablet sizes on API30 and API37.2. The phone profiles each contribute 169 checks; tablet profiles each contribute 173. Each phase identifies its APK; API30 phone speech predates the clock-only correction, while the large-text phases use the corrected clock. The historical full feature matrix below remains the baseline for unchanged features.

The API37 test setup fixes display rotation to the requested orientation, restores stock home before instrumentation, and waits for the actual permission dialog. Its successful speech fixture plays at eight seconds and releases at fourteen. Two shorter synthetic attempts returned no match and `open safety`; direct PCM and a six-second virtual route capture both recognized `open settings`. These observations do not establish a general speech accuracy rate, and short-input variability is not claimed fixed. No application code changed during these setup corrections.


This is scoped implementation evidence, not release approval. Unchecked items in
FEATURES.md remain release requirements. A signed candidate is now published;
see README for its URL, accepted phone design and named cuts. Historical reports
below retain their original build identities and gate status.

## Current compatibility matrix

The compatibility baseline uses one 45,864,953-byte APK across all fourteen feature
suites on all four profiles, 352 checks per profile and 1,408 checks in total. Its SHA-256 is
`bc97a2d0d40246dfca372109447ca9cafb9040a4e5e9f40c026d77ea6490ce97`.

| Profile | Image | Display | Evidence |
| --- | --- | --- | --- |
| Android 11 / API 30 phone | default x86_64 revision 10 | 720×1280, 320 dpi | [352 checks](validation/matrix-current-api30-phone.json) |
| Android 11 / API 30 tablet | default x86_64 revision 10 | 1440×2560, 240 dpi | [352 checks](validation/matrix-current-api30-tablet.json) |
| Android 17 QPR2 / API 37.2 phone | Google APIs x86_64 revision 8 | 720×1280, 320 dpi | [352 checks](validation/matrix-current-api37-phone.json) |
| Android 17 QPR2 / API 37.2 tablet | Google APIs x86_64 revision 8 | 1440×2560, 240 dpi | [352 checks](validation/matrix-current-api37-tablet.json) |

Both images use two virtual CPUs and SwiftShader OpenGL, with Vulkan disabled.
Effective guest RAM is 2048 MiB on API 30 and 4096 MiB on API 37.2. Records
include full image fingerprints, application source hashes, individual test
APK hashes, source revisions and original result digests. The collector checks
all fourteen suites, exact assertion counts, successful outcomes and matching
application/device identity. Test-only repairs may split a profile over several
invocations; failed attempts are excluded and retained in the raw evidence.

Coverage includes prediction and catalog refresh, preferences and Home roles,
context, contacts, calendar, media, appearance, widgets, weather, clock, Home
interactions, handwriting replay, offline speech and managed profiles. H03's
shorter-query held-out retrieval floors remain unmet; successful replay does not close
them. Historical research and Rust ownership are documented separately.

[Fresh image-only accounts of 24 captures](validation/matrix-current-capture-review.json)
preceded the implementer's inspection. These verify visible Home, search,
handwriting-result, dark, landscape-typing and landscape-Home states. Fixture
apps are intentional in this compatibility run. Static captures cannot establish
interaction behavior or design acceptance. At that baseline, the design review was **No, 8/10**. The later
[bounded design review](reviews/phone-tablet-bounded.md) accepts the phone and
retains tablet composition as a known gap under the amended P06 decision.
Q07 establishes feature compatibility, not release readiness. No real phone was tested.

The current run retained an intermittent API37 role-dialog tap failure; the
unchanged retry passed both actual Home-role transitions. API30 retained an
initial UiAutomation connection failure and a disabled personal-profile fixture
from demonstration setup. The unchanged tests passed after retry/setup repair.
One API37 tablet replay split a recorded H into `ij`; an unchanged repeat of all
40 samples passed, including that H as `h`. Its cause was not established; the
failed transcript is retained and no reliability claim is inferred from the retry.
Two test-only corrections align handwriting guidance with the visible continuation
prompt and select the speech result by its accessibility description before heard
text. No production source was changed during this matrix rerun. API30 RAM
metadata corrections explicitly preserve original child result hashes and record
the emulator's increase from requested 1536 MiB to effective 2048 MiB.

## Accessibility follow-up

The [accessibility validation](ACCESSIBILITY.md) records enlarged controls,
keyboard clearance and actual TalkBack checks with their separate APK identities.
The full feature matrix and startup measurement here use the clean current build;
the five-round visual gate remains open. Historical reports below retain their
original binary identities and are not relabeled as current-build measurements.

## Interactive cold startup

[Ten API 30 phone launches](validation/startup-current-api30-phone.json) have distinct
process IDs and verified native drawer responses. The observer runs in the test
package, so stopping Inkthrum does not stop the measurement. Before each trial
it force-stops the app, checks that no PID exists, waits 500 ms and checks again.
The timer uses device `elapsedRealtimeNanos` from immediately before `am start`
until a DOWN/UP tap on the first available focused Apps control produces the
alphabetical drawer label. The test rejects missing responses and warm processes.

The current design build median is 1,687.5 ms and nearest-rank p95 is 2,377.0 ms.
Control availability alone is 1,158.2 ms median / 1,967.4 ms p95. The verified endpoint includes shell,
accessibility and input-observation overhead; it is an upper bound on readiness,
not platform TTFD telemetry. Android distinguishes [initial display from usable
startup](https://developer.android.com/topic/performance/issues/launch-time).
This measurement exercises a response rather than treating `am start -W` as
proof of readiness.

The record identifies the APK, test binary, observer source, image, 40 launchable
components, display and animation settings. First-run setup is outside the ten
trials, and filesystem caches remain warm. Optional providers and the media
notification-listener grant are off. No partial attempt contributes to the ten
samples. The stock launcher is default during measurement. One further launch,
followed by ten seconds idle, measured
28,421 KiB PSS; the raw memory dump is included. No phone or peak-memory behavior
is inferred. This is a new run, not a controlled comparison with the earlier
2,176.3 / 2,569.0 ms run; no causal improvement is claimed.

```sh
python3 scripts/android-startup-ui.py --serial emulator-5554 --adb-port 5037 --apk build/inkthrum.apk --tests build/tests.apk --image-info docs/validation/matrix-image-api30.json --out build/startup-evidence
```

## Earlier frame reference and unmet performance gate

The newer [rendering investigation](PERFORMANCE.md) records the current candidate,
its bracketing references and regression checks. The measurements below describe
the earlier APK and remain historical evidence.

The [earlier frame comparison](validation/frames-api30-comparison.json) retains
all raw per-gesture traces. A plain framework `ListView` with 40 text-only rows
first measured 293 misses among 316 frames. A host-rendering attempt under an
isolated display then exited before boot: the emulator reported no usable
hardware rendering path, zero GLES 2.x configurations and framebuffer failure.
Its exact errors and full-log digest are recorded. Software rendering was
restored, and all three comparison flows ran in that same fresh session.

| Flow | Valid frames | p50 / p95 / p99 ms | Deadline misses | Flagged rows excluded |
| --- | ---: | --- | ---: | ---: |
| [Stock list](validation/frames-api30-reference.json) | 488 | 51.75 / 90.22 / 118.88 | 444 / 488 | 2 |
| [App drawer](validation/frames-api30-scroll.json) | 265 | 117.73 / 204.95 / 253.34 | 246 / 265 | 0 |
| [Drawing and recognition](validation/frames-api30-draw.json) | 419 | 21.30 / 181.87 / 271.79 | 244 / 419 | 1 |

Both lists receive twelve alternating 400 ms swipes at identical coordinates.
The reference uses default framework rows and a full-screen viewport; the app
uses its ordinary icons, row presentation and header. Ten separate 33-point L
strokes use 40 ms point intervals and include the first classifier invocation.
Each trace starts after navigation/settling and a `gfxinfo` reset, and is captured
after visible row movement or the L result is verified. Buffers remain below
120 rows. Invalid/incomplete rows are counted, and the unfiltered raw output is
retained. The existing independent summary script reproduces every reported
frame count, percentile and missed-deadline count from the concatenated traces.

The comparison uses the earlier APK on API 30, 720×1280/320 dpi, two virtual CPUs,
2048 MiB guest RAM, SwiftShader and Vulkan disabled. It does not pass Q09: app
scroll percentiles and missed-frame fraction exceed the reference, and drawing
has worse p95/p99 despite its lower median. Neither absolute zero misses nor the
relative emulator allowance is claimed. Real-phone frame timing was not measured.
The unsuccessful host-rendering attempt and this complete comparison are the
bounded emulator investigation; performance remains a release blocker.

```sh
python3 scripts/android-frames-ui.py --serial emulator-5554 --adb-port 5037 --apk build/inkthrum.apk --tests build/tests.apk --image-info docs/validation/matrix-image-api30.json --case reference --out build/frame-reference
```

Use `--case scroll` and `--case draw` with distinct output directories on the
same emulator. The fixture Activity is part of the test APK, not the application.

## Durable preferences

The [semantic-bounds recovery](REVIEW.md#saved-preference-bounds) adds 11 Android
checks with a real widget and 43 ordinary preference checks on the same candidate.

[24 API30 checks](validation/storage-preference-bounds-api30-phone.json) cover a partial temporary
write, a forced replacement failure, corrupt JSON, a future schema, older
version-one fields and process restarts. The seeded Clock favorite and its complete
learning record survive. A confirmed provider change persists after migration and
restart; the stored file remains mode 600. Corrupt and future-schema bytes are
preserved while real app launches remain available. Dismissing onboarding in
those recovery cases shows the save-failure notice because the original file is
intentionally protected.

The tested development APK is non-debuggable. Same-signature test instrumentation
injects files with Home stopped; separate UI instrumentation exercises native
choices and actual launches. The runner verifies installed APK hashes, exact
case names, committed bytes and cleanup. Two Rust tests independently check
committed-state recovery, failed replacement and legacy defaults. Test interactions wait for onboarding, keyboard dismissal and settled
dialog/row bounds.

This simulates interruption with a partial temporary file and forces save failure
with a directory at the temporary path. It does not simulate hardware power loss
or certify fsync behavior. The older field shape uses the existing version-one
schema; future versions are preserved, not migrated. Other profiles remain Q07.

```sh
python3 scripts/android-storage-ui.py --serial emulator-5554 --adb-port 5037 --apk build/inkthrum.apk --tests build/tests.apk --out build/storage-evidence
```

## Permission denial and revocation

[Eighteen API30 checks](validation/permissions-api30-phone.json) cover microphone,
contacts, calendar and location. Native dialogs deny access; all five runtime
permissions are then granted, the three optional providers explicitly enabled,
and access externally revoked before a fresh process starts. Notices must be
visible in both native Views and the accessibility tree. Every denial and
revocation is followed by an actual Clock launch. No recorder is opened.

The test waits for permission results, keyboard dismissal, settled row bounds
and actual resumed activities. Early assertions and taps during transitions
caused test failures; the final run required no production change. Cleanup
force-stops the app, verifies all five grants are gone, and restores presentation
settings. This is API30 phone evidence; other profiles remain Q07.

```sh
python3 scripts/android-permission-ui.py --serial emulator-5554 --adb-port 5037 --apk build/inkthrum.apk --tests build/tests.apk --out build/permission-evidence
```

## Managed profiles and lifecycle

[Fourteen managed-profile checks](validation/profiles-api30-phone.json) pass on
API30 with the same fixture installed in personal and work users. Native rows
have distinct accessible labels and different displayed badge drawables; launches
are checked against the actual resumed user. Pause/resume, stop/restart and
removal update the visible list without navigation. The isolated profile is
removed and cleanup verified. Stopped/locked means UserManager reports not
unlocked; credential entry and enterprise-policy breadth were not tested.

Testing reproduced stale paused and stopped profile rows. ProfileAccess now
adapts managed-profile broadcasts and, while Home is foreground and a secondary
profile exists, samples availability every two seconds. Only state changes or
broadcasts refresh the catalog through the Rust refresh gate. A removed profile
is treated as unavailable if its status read fails. This handles the API30 stop
transition observed without a public parent-profile notification.

[All 31 Home lifecycle checks](validation/home-profiles-api30-phone.json) pass on
the same final APK. They cover rotation with query/results preserved, dark mode,
keyboard-visible results, full landscape touch targets, force-stop/relaunch,
default Home set through the system package command and actual Home-button return
from external apps. The existing H19 system chooser evidence remains unchanged.
Other API/screen profiles remain Q07.

To reproduce after the application, test APK and catalog fixtures are built:

```sh
python3 scripts/android-profile-ui.py --serial emulator-5554 --adb-port 5037 --apk build/inkthrum.apk --tests build/tests.apk --out build/profile-evidence
```

The runner requires an owned API30 phone emulator initially containing only the
personal user. It creates and removes its own managed profile.

## Installed catalog robustness

[Q01's 12 API30 checks](validation/catalog-large-api30-phone.json) use 800 distinct
installed launcher aliases in one isolated fixture package. Every row is scrolled
onscreen and checked for a visible, enabled native accessibility click action and
a target of at least 48dp. A native swipe scrolls the list; entries 0, 399 and 799
are found through search and launched from the drawer with their exact component
verified by the destination. Empty search and drawer recovery also pass. This is
not an 800-package installation or TalkBack certification.

[Q02's 12 API30 checks](validation/catalog-changes-api30-phone.json) install,
disable, enable, replace and remove a separate signed fixture while Home stays
open. Both model state and visible rows must update. Captured stale selections
invoke the production launch handler and fail clearly without increasing learning.
Installed app/test hashes, fixture hashes and source snapshots identify the run.
Source snapshots alone are not a source-to-binary derivation proof.

Reproduce after building the app with the README instructions:

```sh
bash scripts/build-android-tests.sh
python3 scripts/build-catalog-fixtures.py
python3 scripts/android-catalog-ui.py --serial emulator-5554 --adb-port 5037 --apk build/inkthrum.apk --tests build/tests.apk --case large --out build/catalog-large
python3 scripts/android-catalog-ui.py --serial emulator-5554 --adb-port 5037 --apk build/inkthrum.apk --tests build/tests.apk --case changes --out build/catalog-changes
```

Use an owned API30 emulator at 720×1280 and 320dpi. Fixture signing uses the
development keystore created by the app build. Test fixtures do not ship in the
launcher. The shared fixture handles subsequent launch intents, and the test
reacquires native views after Activity recreation; these test-fixture repairs
required no launcher changes.

## Opt-in weather

[26 API30 phone checks](validation/weather-api30-phone.json) exercise the consent
screen, denied/revoked location, manual live Open-Meteo HTTPS, Celsius/Fahrenheit,
offline recovery without automatic requests, malformed/stale responses,
Disable, active/queued cancellation, a 16-second total deadline, and restart.
The live reading was 34°C / 92°F using synthetic coordinates; conversion was
local. Both installed APK hashes and source digests identify the tested build.

Live service evidence is separate from controlled failure evidence. Invalid and
stale JSON enter the real Rust bridge directly; a blocking HTTPS fixture tests
transport cancellation and deadline after the live fetch. This does not certify
all socket timing races. An admitted request can still transmit while cancellation
takes effect; consent and README disclose that limit. Weather saves no coordinates or readings. Its requests contain only the disclosed
rounded location and normal HTTPS metadata; audio, contacts and app queries are
not sent. The test checks persisted state.
The new header initially clipped landscape suggestions after microphone denial.
Hiding the introductory hint in compact phone landscape restores the space;
[all 31 Home regressions](validation/home-weather-api30-phone.json) pass, including
six landscape suggestions with 48dp targets and a keyboard-visible result.
Other API/screen profiles remain Q07.

## Historical audit

[The final-version audit](HISTORICAL-AUDIT.md) checks each unresolved group against
the archived publisher text and the design studio's primary account. It records
conflicts and remaining uncertainty explicitly. An alternate binary endpoint
returned HTTP 403; no original binary was observed. H21 is an audit completion,
not a claim that undocumented historical behavior has been reproduced.

## Writer-isolated handwriting

The [handwriting report](HANDWRITING.md) records 20 held-out writers and 2,080
letters: 1,861 top-one, 2,008 top-three. First-choice accuracy remains below the 92% aim; current full-alphabet scoring passes only the three-letter retrieval gate. The 234-app,
18,720-trial retrieval measurement also fails the visible-list floors; scrollable
membership is reported separately. The split, selection, fit digest and full
confusion matrix are committed. The [previous replay](validation/handwriting-api30-phone.json) and [previous Home regressions](validation/home-trained-ink-api30-phone.json) identify the earlier APK; current search evidence is linked from the handwriting report. The historical H03 gate was not met. The classifier and hypothesis
search replace the geometric prototype; the older baseline below is historical.

## Earlier phone captures and newest-API smoke

[Capture provenance](validation/current-captures.json) records hashes for an earlier set of
README screenshots, the [weather-consent capture](screenshots/weather-consent.png)
and the silent 51-second demo.
A fresh viewer inspected five stills and four video samples before maintainer
inspection. Text and controls were legible, without obvious overlap. The erase
hint wraps into three narrow lines and the last result sits near the viewport
edge; these remain composition considerations for phase D. Consent is dense but
complete. Synthetic installed-app fixtures are visible.

Maintainer video inspection confirms typed search, the Clock destination,
an L result, the alphabetical drawer at 23–24 seconds, weather consent, dark mode
and the input guide. The recording was trimmed after the final Home return,
removing the idle tail. It contains no audio. This bounded phone sanity check does
not establish writer accuracy, speech recognition, TalkBack, tablet composition,
rendering performance or the final design/usability gates.

[31 current Home checks](validation/home-current-api37-phone.json) pass on
Android 17 QPR2, API 37.2, Google APIs x86_64 image revision 8, 720×1280 at 320dpi,
with two virtual CPUs, a requested 2GiB RAM and software graphics. The exact fingerprint and
installed APK hashes are recorded. Image selection uses the official stable
[catalog](https://dl.google.com/android/repository/sys-img/google_apis/sys-img2-3.xml)
and [QPR2 release documentation](https://developer.android.com/about/versions/17/qpr2).

The first installation exceeded the old 45-second harness limit; a separate
180-second bounded installation succeeded. The tests now accept the exact Google
Clock component as well as AOSP Clock. An initial drawer swipe started within
the system Home-gesture region; an interior drag preserves drawer mode. The
harness uses the middle 60% of list height. This assertion proves mode retention,
not scroll displacement; Q01 separately exercises actual scrolling. No launcher
change was required. The adjusted harness also passes [31 API30 phone cases](validation/home-current-api30-phone.json). This is one newest-API Home smoke run, not the all-feature,
two-size compatibility matrix. Q07 remains open.

## Standard widgets

[Eleven widget cases](validation/widgets-api30-phone.json) cover the visible page,
system picker, canceled and accepted configuration, actual AppWidgetHostView,
a second widget, tall sizing, reordering, left-edge navigation, process death,
restored binding/size and removal. The fixture is a standard AppWidgetProvider
with a configuration Activity and RemoteViews. Its explicit Cancel button returns
a null Intent; this is not a claim about Back during configuration.

Rust owns the eight-widget bound, three sizes, ordered preferences and the
picker/configuration transaction. Android hosts native views and dispatches system
activities. Testing reproduced an API30 AppWidgetService failure when stopping a
host with an unbound allocated ID; stopping before allocation avoids it.
[All 31 Home regression checks](validation/home-widgets-api30-phone.json) pass on
the same universal APK (48,597,185 bytes), including typing, synthetic incremental
ink, external launches, dark mode, rotation and visible landscape keyboard.
The Settings launch oracle accepts the documented entry Activity or its resumed
homepage task; it still verifies the actual foreground component. Source/APK
hashes, API30 image fingerprint, 720 × 1280 resolution and 320 dpi are recorded.
Other profiles, broad widget compatibility and final accessibility remain open.

## Media and appearance

[Ten media cases](validation/media-api30-phone.json) exercise explicit opt-in and
Android notification-access settings, discovery of an active MediaSession,
Pause/Play/Next/Previous callbacks, disappearance after release and usable app
search afterward. The fixture is silent; no music or household microphone is
used. Rust selects a playing/paused session and rejects unavailable or stale
commands. The bridge dispatches validated native transport operations.

[Fourteen appearance cases](validation/appearance-api30-phone.json) verify the
system wallpaper flag and chooser, opaque content background, actual native
versus framed icon drawables, persistence after process restart, and native
light/dark app/action/message text contrast of at least 4.5:1. Framing retains the
LauncherActivityInfo badged icon. This is API30 phone coverage, not full visual
acceptance, icon-pack support, TalkBack or managed-profile badge certification.

An [independent handwriting diagnostic](validation/handwriting-independent-baseline.json)
uses the [UJI Pen Characters dataset](https://doi.org/10.24432/C5731G), supplied by
its creators through UCI under CC BY 4.0. No corpus data is bundled in the app.
All 1,144 recorded letters were scored without fitting: 428 first choices and
518 top-three sets contain the intended letter. Uppercase is 296/572 first
choices; lowercase is 132/572. These poor results expose a substantial H03
blocker. This host diagnostic does not replace independent-stroke Android UI
testing or establish finger-writing accuracy. The original geometric recognizer
is unchanged; no benchmark result closes H03.

## Contacts and upcoming events

[Ten contact checks](validation/contacts-api30-phone.json) cover opt-in, denial,
accent-folded matching of a synthetic provider contact, selection of its number
in the system dialer, opening the message composer, disable, and revocation with
a fresh process. No call or message is sent. Private-state assertions confirm
that contact content is absent from the preferences file. Rust bounds the
snapshot to 2,000 phone records and prevents service codes or URI control
characters from entering destinations.

[Eight calendar checks](validation/calendar-api30-phone.json) cover opt-in and
denial, the next provider event in the header, actual external event opening,
local date/time changes and expiry, live provider deletion, disable and absence
of event titles in preferences. Rust bounds snapshots to 512 instances over the
next 31 days. The Android provider observer is registered only after permission
and opt-in; testing reproduced and fixed a startup permission exception.

The API30 image's bundled Calendar crashes on event opening with a missing
ExpandableTextView class. The event-opening case therefore uses
[Etar 1.0.59](https://github.com/Etar-Group/Etar-Calendar/releases/tag/v1.0.59),
downloaded from F-Droid; the evidence identifies its APK and source. This is a
real external calendar handler, not a test stub. No compatibility claim is made
for the image's broken Calendar. Both suites use the production universal APK
identified in their records, API30 at 720 × 1280 and 320 dpi. No real contacts,
calendar account or phone are used. Other API/size profiles remain Q07.

## Optional location and time learning

[API30 phone context cases](validation/context-api30-phone.json) exercise denial,
explicit opt-in, two mocked LocationManager areas with actual app launches,
disable and saved-area removal, system-time changes with actual morning/evening
launches, and platform revocation followed by process restart. Instrumentation
reads private state under the app UID; the production APK is not debuggable.
The denial explanation is Rust-owned so Android resume cannot erase it.

Fix freshness, coordinate/accuracy bounds, area quantization, history limits,
time/location ranking and consent removal have Rust tests. A 0.05° grid and at
most 64 areas per learned app bound stored context. No raw coordinates are saved.
The framework supplies foreground fixes at a one-minute update interval; the UI
test re-enters Home to read each new mock fix immediately. Test clock changes are
restored. This is one emulator profile, not physical-location accuracy or the
full API/size matrix. H21 remains open after bounded alternate archive attempts;
the [audit](HISTORICAL-AUDIT.md) records the sources and unresolved details.

## Prediction, launch, international input and clock increment

The [20-case API30 feature record](validation/breadth-api30-phone.json) verifies
six native predictions, changed ranking after successful launches, exact targets
for two activities in one package, and rejection of absent activities/profiles
without training. A controlled new ranking snapshot previously changed rows
while a pointer was held. Rust now defers catalog refresh until pointer and ink
settle; tests include a newer touch during ink completion and cancellation via
Back. These do not close work-profile or live package-change robustness.

Visible installed fixtures cover accent/case folding, Japanese and Chinese
labels, and Latin pinyin finding a Han label. Cached pinyin aliases use default
character readings, with exact original labels ranked higher. Polyphonic phrase
pronunciation and non-Latin handwriting are unsupported; independent Latin
writer accuracy remains open. The [ownership audit](RUST-OWNERSHIP.md) maps each
implemented behavior to Rust and justifies the Android framework adapters.

The date shortcut previously failed to resolve the installed Calendar handler;
it now supplies the standard time MIME type. Actual header clicks open Clock
and Calendar. [Three system-setting checks](validation/clock-api30-phone.json)
verify live 24/12-hour changes and time/date crossing midnight, restoring the
emulator's settings afterward. No custom Rust date calculation is involved.

All 45 Rust tests, formatting and warnings-denied clippy pass. The same
48,433,345-byte universal APK passes [20 held-speech checks](validation/speech-breadth-api30-phone.json)
and [31 handwriting/home checks](validation/home-breadth-api30-phone.json).
A [fresh-process ten-second idle sample](validation/breadth-memory.json) records
27,898 KiB PSS before speech decoding on the same profile; it is not peak
memory or a phone/performance claim. The test fixtures and controlled-race limits are described in
[Feature tests](FEATURE-TESTS.md). Independent reviews fixed the two ink-drain
edge cases and strengthened native-view assertions; three host mutations fail
their intended regressions. This remains a feature increment, not whole-product
review or release approval.

## Speech repeatability repair

A [baseline decoder probe](validation/speech-decoder-baseline.json) reproduced
missing Settings alternatives in two of five six-second AudioRecord captures of
the same synthesized phrase. Audio was present below clipping; the direct
waveform included Settings, whereas one captured waveform decoded only to
“open standings” and “open sanding.” This identifies a decoder-vocabulary
failure in the reproduced attempts, not a cause for every historical failure.

The decoder now uses complete installed-app phrases supported by its dictionary,
with an unknown-speech escape. Unmatched constrained recognition falls back to
the general decoder; unknown tokens never become app queries. The matcher and
explicit selection requirement are unchanged. [Nineteen API30 checks](validation/speech-repeatability-api30-phone.json)
pass: direct PCM, silence, unrelated speech, an unfamiliar installed alias,
all five captured-waveform replays, and ten fresh virtual microphone captures.
The native candidate row is checked. The [20-case held-button suite](validation/speech-vocabulary-api30-phone.json)
also passes on the same production APK, including actual selection and lifecycle
recovery. All 41 Rust tests, formatting and warnings-denied clippy pass; both
Android ABIs build. Independent reviews resolved unknown-token matching and
unfamiliar-name fallback, and checked the native UI assertions and test timeouts.

This is a narrow repeatability repair, not real-phone, accent or broad ASR
accuracy certification. One target phrase and one unrelated phrase were tested.
The test-only alias/capture instrumentation is described in [Speech verification](SPEECH-TESTS.md).

## End of the spoken word

Off the device, the decoder recognizes every recording tried. Remove the last
100 ms of the word and one-word queries match nothing. The app used to stop the
microphone the instant the button was released; it now records for another 300 ms,
and stops at 600 ms even if audio stalls. Cancelling still stops it at once.
The [regression](validation/speech-release-tail-api30.json) fails on the old app
and passes on the new one. Released near the end of the word, the new app offered
Settings in 10 of 20 attempts and the old one in 5 of 20, too few to measure the
gain. Misses with the button held well past the word remain open in
[issue #11](https://github.com/bddap-bot/inkthrum/issues/11).

## Preferences and navigation increment

The [43-case API 30 phone record](validation/features-api30-phone.json) covers
H07–H11, H17 and H19: explicit browser submission and provider controls;
alphabet navigation, real touch scrolling and edge navigation; four editable
favorites; persistent hiding and recovery; system app information and canceled
uninstall; learning insight/reset; and skippable onboarding and Home-role changes.
The [test guide](FEATURE-TESTS.md) describes the fixture and execution sequence.
Preferences, valid choices, URLs and persistence execute in Rust. Native Android
controls supply presentation and system intents. All 37 Rust tests, formatting
and warnings-denied clippy pass. Source review findings about stale alphabet
choices, swallowed edge gestures and invalid favorite slots were fixed and
covered by Android checks. A mutation resetting all preferences fails the
learning-reset preservation test.

The tested universal development APK is 48,236,737 bytes, identified by SHA-256
in the records. [Speech regression](validation/speech-features-api30-phone.json)
passes all 20 cases on that APK, and the [home regression](validation/home-features-api30-phone.json) passes all 31 cases, including sequential handwriting, erase, typing, landscape input and navigation. Some virtual-input runs, including a screen-recorded run, returned no
match; the cause is unproven. The passing harness waits for the isolated virtual
microphone stream to become active before playback. This is not a real-world
speech accuracy or reliability measurement. A [fresh-process idle measurement](validation/features-api30-memory.json) records
28,313 KiB PSS after ten seconds on the same profile, before speech decoding.
Startup, frames and peak speech memory have not been remeasured.

The [capture record](validation/features-api30-media.json) identifies four refreshed
screenshots and a 64.86-second, 2,035,883-byte silent demo. A fresh image-only
viewer inspected the screenshots and five sampled recording frames before
maintainer viewing. Controls were readable and consistent; a partly visible
drawer row was the only clipping concern. An [actual scroll check](validation/features-drawer-boundary.json)
fully exposed that Phone row above the favorites strip. This was the increment’s one sanity
review, not final design acceptance. The demo preserves a speech no-match and
typing recovery; it does not depict the separate successful speech suite.

These feature tests cover the personal profile on API 30 only. Work-profile
uninstall and duplicate labels in preference pickers remain Q03; larger-screen
composition remains for whole-product review. No real phone or physical
microphone was used. The full matrix and unfinished checklist remain open.

## Offline speech increment

The bundled Vosk decoder runs through the Rust JNI boundary, using the English
US small 0.15 model on both packaged architectures. Android supplies microphone
PCM and asset access; Rust owns session cancellation and fuzzy app matching.
The APK has no network permission and uses no external recognition service.

The API 30 phone [speech test record](validation/speech-api30-phone.json)
identifies the exact APK, synthesized waveform and harness. The test feeds
English synthesized “settings” through the emulator's isolated virtual audio
input in airplane mode with Wi-Fi and mobile data disabled, asserts selectable
Settings without automatic launch, and taps it to verify the destination.
Separate instrumentation tests inject decoder hypotheses for fuzzy/no-match
cases and inspect AudioRecord state after timeout, cancellation and interruption.
Permission-dialog tests cover denial, permanent denial and useful typing.
These are scoped feature tests; the other API/size combinations remain Q07.

Source reviews found and resolved startup recorder cleanup, capture queueing
behind canceled decoding, and late callbacks overwriting newer typing or ink.
A mutation check confirms removing Rust input cancellation fails its regression.
An inspected arm64 decoder has 4 KiB ELF alignment; 16 KiB-page compatibility
remains an explicit Q07 concern. English-only decoding and real-phone accuracy
remain limitations. Current source changes have not been benchmarked; earlier
performance measurements below apply only to their named APKs.

## Handwriting-first home

The current Rust input controller appends recognized letters automatically,
recognizes a leftward erase gesture, validates optional corrections and bounds
queries and stroke input. Accepted speech expires obsolete handwriting state;
stale speech callbacks preserve newer input. That speech transition has a host
regression, not real on-device speech recognition evidence.

Android supplies native app icons with profile badges, TextClock formatting,
accessible Views, touch interception and batched strokes, keyboard/focus handling,
window insets, rotation and framework Back callbacks. A native landscape grid
keeps the six suggestions visible on the two tested profiles. Narrower landscape
windows stack the toolbar to preserve navigation target width. Large portrait displays and landscape use two columns within a centered workspace. Ranking and recognition
remain in Rust; AGENTS.md explains the Android boundary.

The build record identifies the exact locally tested development APK and source.
It contains arm64 and x86_64 libraries. The local compiler differs from CI, and
rebuilding can change ZIP timestamps, so this evidence does not certify a later CI
artifact as byte-identical. The measurements below apply to this APK; they fail the frame-time target.

## Automated Android scope

The suite in scripts/android-home-ui.py installs the supplied APK and verifies
the installed base APK hash. It deletes old hierarchy dumps before inspections
and records incomplete runs as incomplete. A fresh startup accessibility dump
may be retried up to three times only when XML is malformed or absent; application
assertions are not retried. Permission denial selects the native resource ID
because API30 and API37 use different visible wording. Per-run harness hashes
identify the selector adaptation separately from the unchanged APK. It covers direct synthetic L input,
automatic I append, two leftward erases, no-match guidance, the actual clock
header shortcut, secondary typing,
Apps navigation and Back, typed Settings search and exact activity launch, Home,
punctuation replacement, dark mode, microphone denial and typing fallback,
rotation, selectable landscape results with the keyboard open, six visible
landscape home targets, force-stop relaunch and the input guide.

This is a subset of the release matrix. A drawer swipe checks mode retention,
not a large installed catalog. No independent writer, real speech decoder,
managed profile, contacts/location permission, TalkBack or large-font
certification is claimed. A force-stop relaunch is not a complete process-death
restore test. Native tests never substitute for Android UI evidence.

## Review and media limits

Required formatting, warnings-denied clippy and all 29 Rust tests pass. Two
independent source reviews found and verified repairs to accepted-speech state,
modern Back handling, stale XML/APK identity in the harness, hidden no-match
feedback, row sizing, typing focus and narrow landscape touch widths. Their
scope is the changed implementation, not a complete finished-product review.

The API30 capture profile uses the AOSP keyboard's Material Dark theme with
correction suggestions disabled. This is emulator configuration, not a launcher
feature or a claim of control over a user's keyboard. Emulator app icons retain
their platform-provided artwork. Capture review judges visible presentation;
still images do not establish recognition accuracy, TalkBack or performance.

The latest fresh image-only review scored the current captures **7/10** and
answered “not yet” to finished-launcher approval. Its remaining concerns are the
shared Type/Hold-to-talk capsule, tall search/correction hierarchy, top-heavy
tablet composition and persistent instructional emphasis. Fifteen layout review
rounds were retained, with a best earlier score of 7.5/10; a sixteenth fresh
review assessed the captures after the clock permission fix. This remains a
development advance with the visual gate still open. Reviewed screenshots are not approved release screenshots.

## Current binary and emulator evidence

[Build identity](validation/home-build.json) records source `003f02d`, both ABIs,
APK SHA-256 `9f38791065c9befa32d4006a80d2a1e1915cd28248c1941dacc827c560b1d5ab`
and size 807548 bytes. This is development signing, not a release signature.
Emulator 37.3.10.0 build 16970787 used default x86_64 images (API30 revision10,
API37 revision6), two virtual CPUs, SwiftShader and disabled audio. Requested
1536 MiB RAM was automatically raised to 2048 MiB on API30 and 4096 MiB on API37;
these are not equivalent physical mid-range devices. Each API uses 720 × 1280
at 320 dpi and 1200 × 1920 at 240 dpi, with portrait and landscape cases.

The bounded 31-case suite results are linked individually:
[API30 phone](validation/home-api30-phone.json),
[API30 tablet](validation/home-api30-tablet.json),
[API37 phone](validation/home-api37-phone.json), and
[API37 tablet](validation/home-api37-tablet.json).
All four records are completed with 31 of 31 checks passing on the same APK.
All four runs use the same reviewed harness with permission-selector,
fresh-dump, actual clock-header and explicit software-keyboard assertions. Earlier API37 runs with the hardware-keyboard override disabled established
editing only and were superseded. Current runs enable the software
keyboard and require a shown IME with a nonempty native touchable region while
the landscape result remains selectable. API30 keyboard visibility is also
visible in the independently reviewed landscape captures. Only completed,
all-passing records count. API37 is the newest stable runtime
for this matrix ([Android 17 release](https://android-developers.googleblog.com/2026/06/Android-17.html));
manifest target36 is a separate build setting. This matrix does not close the
all-feature acceptance requirement.

## Current measurements

[Exact measurements](validation/home-api30-metrics.json) identify the same APK
on the API30 phone profile. Ten force-stop cold starts gave first-frame median
1127.5 ms and nearest-rank p95 1292 ms. The launcher was temporarily replaced as
default Home during force-stop/start measurement to avoid an automatic warm
restart. `am start -W TotalTime` is a first-frame proxy; direct interactive
readiness remains unmeasured. Idle PSS after ten seconds was 22958 KiB. The
measurement JSON includes the full application-specific raw `dumpsys meminfo`
output and raw cold-start outputs.

Twelve alternating drawer swipes produced 119 frames: p50 63.798176 ms,
p95 108.042206 ms, p99 114.436853 ms, with 115 above 16.67 ms. Drawing one
injected 33-point L and allowing recognition produced 35 frames: p50 9.793105 ms,
p95 86.238039 ms, p99 108.586638 ms, with 10 above budget. Raw `gfxinfo framestats`
were retained; duration is FrameCompleted minus IntendedVsync, not GPU execution
time. The zero-miss60Hz target fails. No extrapolation to phone performance or
optimization claim from differences between emulator runs is justified.
Historical measurements below remain attached to their older binary.

## Current interaction review and media

A fresh APK-only review of the preceding home candidate reproduced a clock
shortcut permission denial on API37. The current APK declares the normal
SET_ALARM permission used by that system intent. The actual clock-header
regression now passes on both APIs and both screen sizes. Query text survives
rotation, but editing ends and Type/Edit must be reopened; this remains an
explicit usability consideration for the unfinished product.

A new APK-only review of the current binary found that API30 microphone denial
says to enable access in Android settings to speak, although this build has no
supported API30 speech decoder. This misleading recovery guidance remains an
unresolved usability finding; permission alone cannot provide speech support.

The current silent demo is 86.8 seconds and 916221 bytes. Fresh image-only review
preceded parent video inspection. It shows the clock destination, incremental
query/erase states, Apps scrolling, the software keyboard, a Settings result and
destination, denial guidance, dark mode and the input guide. An early sampled
clock frame caught a blue loading transition; a later frame and closer video
inspection show the actual alarm screen. This sampling correction is retained.
Partial rows at scrolling boundaries and native app loading transitions are
visible. Video encoding at30fps is for playback and proves no rendering target.
The media does not establish speech recognition, handwriting accuracy,
accessibility or full feature completion.

## Historical preview: build and code checks

The implementation at `f014dbe` passed [CI](https://github.com/bddap-bot/inkthrum/actions/runs/52018095949): formatting, warnings-denied clippy, 20 Rust tests in debug and release, and an Android APK build containing arm64 and x86_64 libraries. The uploaded artifact is development-signed, not a published release.

Two independent code reviews found and verified fixes for fuzzy-score overflow,
raw query bounds, Unicode case folding, storage-warning persistence, stale ABI
packaging, stale displayed results, and drawing-to-typing transitions. Geometry
review also caught the narrow-stroke regression after improving wide letters.
Independent-writer handwriting accuracy remains unmeasured.

An APK-only usability review subsequently found that entering Draw from typing
left the keyboard obscuring the canvas, and All apps retained stale query text.
The bridge now focuses the canvas and hides the keyboard for Draw, and clears
the query when opening All apps. Focused code review found no further issue.
A new reviewer given only the updated APK, README and emulator reproduced no
blocking fault in search, All apps, drawing, denial fallback, app launch, Home
and rotation. The reviewer noted that the emulator's landscape keyboard uses a
full-screen editor: results and Draw remain hidden until it is dismissed. The
unbounded blank ink surface was also a discoverability suggestion. This bounded
preview review is not a fault-free release verdict or full-feature approval.

## Emulator scope

The [automated suite results](validation/api30-smoke.json) contain 15 passing checks on one API 30 emulator at 720 × 1280, density
320, with two virtual CPUs, 1536 MiB RAM and software graphics. It covers home and
alphabetical views, typed search, launching Settings, default Home behavior,
empty results, an injected L stroke and letter selection, dark mode, microphone
denial with visible fallback guidance, typed search after denial, force-stop
restart, and rotation. It does not test all checklist features, real recognized
speech, managed profiles, large installed catalogs, widgets or real phones.

During development, the suite exposed a wrong handwriting candidate, clipped
content in drawing mode, a lost denial message, and an input timeout while a
permission window opened during a held gesture. Those triggered changes and
reruns. The permission prompt now waits for touch release. A single passing
run does not establish robustness under every timing or load condition.

The [home](https://github.com/bddap-bot/inkthrum/blob/951f0b2/docs/screenshots/home.png), [search](https://github.com/bddap-bot/inkthrum/blob/951f0b2/docs/screenshots/search.png),
[ink](https://github.com/bddap-bot/inkthrum/blob/951f0b2/docs/screenshots/ink.png), and [dark](https://github.com/bddap-bot/inkthrum/blob/951f0b2/docs/screenshots/dark.png) captures were reviewed
independently. They show readable content without visible overlap. Image review
does not establish interaction behavior or TalkBack compatibility.

The updated APK passed [18 automated checks](validation/api30-usability.json),
including regressions that enter Draw with the keyboard visible and verify a
usable canvas, then open All apps and verify that the query is cleared. This
rerun was not recorded; the reviewed demo and performance traces remain from
the earlier build. The updated APK SHA-256 is
`3fac2e7aeeba73086c1397f0faed2df365ed8c8c490d454b0298c8bec2a60b44`.

## Performance and demo

The [measurement record](validation/api30-metrics.json) contains the ten cold first-frame samples, idle PSS, and frame-trace
percentiles. Startup uses `am start -W TotalTime`; interactive readiness is not
measured directly. Measurements identify the local optimized APK hash and toolchain; the CI artifact
uses a different Rust toolchain and was not benchmarked. The frame traces use `FrameCompleted - IntendedVsync` from
`dumpsys gfxinfo framestats`: 120 scroll frames and 38 drawing/recognition frames.
The 60 Hz target failed on the software renderer. No real-phone extrapolation
is justified.

A silent main-flow recording was sampled independently and inspected with Video
Understanding. The retained demo is the first 100 seconds of that recording,
removing the idle tail. Search, letter selection, permission denial and rotation
are visible. Settings selection shows a transition to a blank destination before
returning Home; the separate activity assertion, not the pixels, verifies the
launch target. Restart is established by the command log, not by video alone.
Partial rows at the list viewport edge and landscape letterboxing remain visible.
These are disclosed capture limitations, not a fault-free release verdict.

## Expanded feature matrix

The earlier expanded product passed [348 checks across fourteen suites on the API 30
phone](https://github.com/bddap-bot/inkthrum/blob/0e00050937df1729395f2200d8e7b8b95a28e29e/docs/validation/matrix-api30-phone.json), at 720×1280 and 320 dpi. The exact
system image is default x86_64 revision 10; its fingerprint and renderer are in
the record. Suites cover breadth, preferences and restore, context, contacts,
calendar, media, appearance, widgets, weather, clock, Home, recorded handwriting,
speech, and managed profiles. The app APK is 49,961,153 bytes, SHA-256
`56126724bc0015f1442e966b1ab0baee1ce2dfdb16d20aa6a458035d3ea4a65c`.

Completed suites were collected from separate invocations after test-only
repairs. Each retains its test APK hash, source revision, named assertions and
original result digest. The collector rejects missing, duplicate, failed or
changed results and mismatched device/application metadata. Weather now waits
for Android to report disconnection and verifies the automatic network callback
without forcing an application refresh. A stale synthetic catalog fixture was
removed before the managed-profile run because its debug signature differed.
No application code changed.

The [earlier API 30 tablet also passed all 348 checks](https://github.com/bddap-bot/inkthrum/blob/a9b7e5452bb31aa2e7d70100622d15c0a4395e37/docs/validation/matrix-api30-tablet.json)
at 1440×2560 and 240 dpi (960 dp width), using the same app APK and image. Android
clamps the requested override width to twice this image's physical width; the
harness rejected the initial 1600-pixel request before running tests. The final
tablet profile is checked explicitly. Twenty synthetic launcher aliases make
the drawer taller than its viewport, so the scrolling assertion requires actual
row movement. Role checks wait for the selected launcher to resume, and each
suite resets the default Home fixture after the role suite selects another app.
At that revision the two newest-API combinations remained open; these runs did not complete Q07 or
the independent-writer H03 gate.

### Empty editor during catalog refresh

The newest-API run exposed a presentation fault: installing an app while the
empty typing editor was open returned to resting Home and cleared input focus.
A [native API 37 phone diagnostic and regression](validation/empty-editor-api37-phone.json)
reproduces that with an actual synthetic package installation. The refresh path
now requests the updated Rust suggestions while preserving the active native
editor. All 22 breadth checks pass, including visible updated suggestions and
the empty editor retaining input focus.

The repaired APK is 49,961,153 bytes, SHA-256
`55e7415306c8dab8f7364b42dc51a3119d8ef650a2b56e6f8a2fcd7816565400`.
Its native libraries and bundled models are byte-identical to the preceding
APK; only Java bytecode and signing metadata changed. The diagnostic record
identifies the checkout base, patch digest and actual application source hashes.
The full matrix was restarted on this APK with 350 checks per profile. The
348-check API 30 records above remain historical evidence for the earlier APK.

The newest-image test harness identifies permission denial by the platform
button resource ID, waits for focused and settled touch targets, and verifies
the actual default Home after the system's additional confirmation. Contact
destinations are checked against the image's resolved dialer and message
handlers. Calendar testing selects the real Etar fixture through the system
chooser when needed and grants that fixture its own provider permissions;
Inkthrum's denial and opt-in assertions remain separate. Each calendar result
records the external fixture APK hash. These are test adaptations, with no
additional application behavior change.

Appearance checks also resolve the actual wallpaper destination through the
test shell and wait for it to resume. The newest image's longer widget picker
requires scrolling to the fixture. Its configuration Activity now uses a
title-free theme and explicit system-bar insets: the previous fixture placed
Save underneath the action bar on the newest API, despite exposing the button
in the accessibility tree. Widget tests continue to use injected touch input.

### Weather network callback ordering

The API 37 phone run reproduced a stale temperature after actual radio
disconnection: the platform was offline, but the registered foreground bridge
had kept the reading. A controlled lost-network callback with an online
synchronous snapshot reproduced the ordering fault separately. Android's
[callback contract](https://developer.android.com/reference/android/net/ConnectivityManager.NetworkCallback)
warns that synchronous queries from callbacks can return stale state.

The adapter now forwards callback arguments on the main handler. Rust issues
foreground registration tokens, rejects obsolete callbacks, updates weather
availability and decides when transport must stop. A Rust regression checks
that an old token can neither cancel a new request nor clear its reading.
[All 28 Android weather checks](validation/weather-network-api37-phone.json)
pass, including the original radio-off case, controlled callback ordering,
foreground restart, live HTTPS, cancellation, deadlines and revocation.

The revised APK is 49,965,249 bytes, SHA-256
`4acfc5bec64f58aa57f8022d16cd2ec186ed4a7c600ac1a371449c6bd634a0cc`.
Formatting, warnings-denied Clippy and all 70 Rust tests pass. The complete
matrix is being rerun with 352 checks per profile. Earlier matrix attempts
retain their own APK identities and do not certify this revision.

### Complete newest-API phone run

[All 352 checks across fourteen suites](validation/matrix-api37-phone.json)
pass on the revised APK, at 720×1280 and 320 dpi. The image is Android 17 QPR2,
API 37.2, Google APIs x86_64 revision 8. It uses two virtual CPUs and an effective
4GiB guest RAM, increased by the emulator from the requested 2GiB, with
SwiftShader OpenGL and Vulkan disabled. The record identifies the exact image,
application source hashes, installed APK and each suite's test APK.

Context checks wait for the actual Settings-to-Home transition before reading
location-based suggestions. Clock checks verify the system setting and await
the displayed 12/24-hour format and midnight date change, preserving each XML
sample. Speech checks accept both Android activity-dump field names, still
require the exact foreground package in the personal user, and use the shared
single-task Home startup helper. All twenty speech cases and fourteen
managed-profile cases pass. H03's writer-accuracy floors remain unmet; the
124 handwriting cases here establish replay and correction interactions.

The [newest-API tablet also passes all 352 checks](validation/matrix-api37-tablet.json)
on the same APK and image, at 1440×2560 and 240 dpi. The test fixture setup is
explicit: Google Messages uses its no-account first-run choice, and Etar has
its own calendar permissions plus exact-alarm access on API 31 and later.
Without these, the external apps redirected to setup screens. The calendar
runner records the fixture APK hash and alarm-access mode.

The contact case now requires an enabled, visible editable message field in the
resolved external app. Post-revocation checks wait for Home guidance, retaining
each XML sample. The calendar chooser handles its transition to a remembered
Etar selection while still requiring the actual event title and destination.
An [18-check phone follow-up](validation/external-apps-api37-phone.json) also
passes both complete contact and calendar suites with this fixture setup and
the stronger composer assertion. No account was added, call placed or message
sent. These runs complete both newest-API sizes.

The [current API 30 phone run](validation/matrix-api30-phone.json) also passes
all 352 checks on the same revised APK, at 720×1280 and 320 dpi. It uses the
default x86_64 revision 10 image, two virtual CPUs, 2048 MiB effective guest RAM
and SwiftShader OpenGL with Vulkan disabled. This includes the 22-case catalog
refresh regression and all 28 ordered weather callback checks. The [current
API 30 tablet run](validation/matrix-api30-tablet.json) also passes all 352
checks at 1440×2560 and 240 dpi, completing the current compatibility matrix.

## Release blockers

At the time of this earlier evidence, no release tag existed. The [release policy](RELEASE.md) permits a prerelease
candidate after the quality gates pass, with only Q11, P07, Q14 and Q15 allowed to
remain pending. Final tags require every acceptance item and its evidence.
Signing secrets are configured, but signed release publication has not been exercised.

Held-out handwriting retrieval, stock-reference frame parity, whole-product
design/usability, signed publication and the
complete release evidence package remain open. The epic and
FEATURES.md are the current completion record; earlier sections above describe
historical increments and retain their original scope and limitations.

## All-day calendar follow-up

The [40-check API 30 date suite](validation/calendar-dates-api30-phone.json) and
[8-check timed-event regression](validation/calendar-timed-dates-api30-phone.json)
pass on the [same APK](validation/calendar-dates-build.json). The
[review record](REVIEW.md#all-day-calendar-dates) describes the reproduced bug,
expired-history query controls and current compatibility limits.

## Profile-choice follow-up

The [21-check choice suite](validation/profile-choices-api30-phone.json) and
[14-check profile lifecycle suite](validation/profile-lifecycle-choices-api30-phone.json)
pass on the [same API 30 phone APK](validation/profile-choices-build.json).
The [review record](REVIEW.md#profile-identity-in-choices) describes the original
menu failure, exact-user launches and accessibility/compatibility limits.

## Managed-widget follow-up

[Seven managed configuration checks](validation/widgets-managed-api30-phone.json)
and [eleven personal-widget regressions](validation/widgets-managed-personal-api30-phone.json)
pass on one API 30 phone [candidate](validation/widgets-managed-build.json).
The [review record](REVIEW.md#managed-profile-widget-configuration) distinguishes
the targeted work-provider configuration test from full personal-picker coverage.

## Configuration restoration follow-up

The [20 configuration checks](validation/configuration-api30-phone.json),
[31 Home checks](validation/home-configuration-api30-phone.json),
[124 recorded-handwriting checks](validation/handwriting-configuration-api30-phone.json)
and [20 speech regression checks](validation/speech-configuration-api30-phone.json)
pass on one API 30 phone [candidate](validation/configuration-build.json).
The [review record](REVIEW.md#configuration-restoration) states the same-process
retention policy, cold-process and audio limits, and subsequent source findings.


## Contact-refresh boundary follow-up

[Ten real-provider boundary checks](validation/contacts-boundary-api30-phone.json)
and [ten contact regressions](validation/contacts-boundary-regression-api30-phone.json)
pass on one API 30 phone [candidate](validation/contacts-boundary-build.json).
The [review record](REVIEW.md#rejected-contact-refresh) describes the original
stale action, invalidation and recovery, fixture cleanup and compatibility limits.


## Pending-widget restoration follow-up

[28 pending-widget checks](validation/widgets-pending-api30-phone.json),
[11 personal-widget checks](validation/widgets-pending-personal-api30-phone.json),
[seven managed checks](validation/widgets-pending-managed-api30-phone.json) and
[20 configuration checks](validation/configuration-widgets-api30-phone.json)
pass on one API 30 phone [candidate](validation/widgets-pending-build.json).
The [review record](REVIEW.md#pending-widget-across-process-death) distinguishes
stopped-process restoration from the observed unsaved visible-process limitation.


## Calendar-refresh boundary follow-up

[Eleven real-provider boundary checks](validation/calendar-boundary-api30-phone.json),
[40 date/provider checks](validation/calendar-boundary-dates-api30-phone.json) and
[eight timed-event checks](validation/calendar-boundary-timed-api30-phone.json)
pass on one API 30 phone [candidate](validation/calendar-boundary-build.json).
The [review record](REVIEW.md#rejected-calendar-refresh-and-final-source-review)
describes the rejected stale action, bounded recovery, paired old/new fixture,
independent source-review closure and compatibility limits. All 95 Rust tests,
formatting and warnings-denied Clippy pass. Q12 is complete for this snapshot;
remaining release gates are listed above.
