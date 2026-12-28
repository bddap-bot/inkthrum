# Accessibility validation

The candidate clock correction is covered by [current 200% native layout checks on both sizes and both API endpoints](validation/candidate-regressions.json). A fixed two-digit time exposes the old single-line clipping; the corrected clock wraps without reducing its text size. These layout checks supplement the earlier TalkBack evidence below.

These checks exercise native Android Views. They do not establish finished-product
visual approval, physical-phone behavior or usability for a blind person. P06
remains open until the independent design gate also passes.

The presentation has since changed in the [design gate](DESIGN.md). The records
below describe the earlier layout. The current candidate passes
[22 TalkBack checks](validation/design-talkback-api30-phone.json),
[73 portrait and 69 landscape phone assertions at 200% text](validation/design-large-text-api30-phone.json), and
[93 tablet assertions in each orientation at 200% text](validation/design-large-text-api30-tablet.json).

## Recorded checks

The earlier layout APK is 49,965,249 bytes, SHA-256
`0106492b472dfe2ab41df0a9f0d801e26a6fd36fbf89ea5927e8d23f9c531e3f`.
[Archive comparison](validation/accessibility-apk-delta.json) confirms that only
Java bytecode and signing metadata differ from the compatibility baseline;
all bundled native libraries and model assets are byte-identical.

- [API 37.2 phone, 200% text](validation/large-text-api37-phone-2.0.json): 115 portrait and 77 landscape assertions.
- [API 37.2 tablet, 200% text](validation/large-text-api37-tablet-2.0.json): 123 assertions in each orientation.
- At normal text size, [API 30 phone](validation/accessibility-regression-api30-phone.json), [API 30 tablet](validation/accessibility-regression-api30-tablet.json), [API 37.2 phone](validation/accessibility-regression-api37-phone.json) and [API 37.2 tablet](validation/accessibility-regression-api37-tablet.json) each pass all 31 Home and 14 appearance checks.

These include a visible native editor and system keyboard before text entry,
continued editor/keyboard visibility after input, real handwriting correction
controls and a first app result at least 48 dp high. The newer image has 4096 MiB
effective guest RAM.

The same final APK also passes:

- [API 30 phone, 130% text](validation/large-text-api30-phone-1.3.json): 115 portrait and 105 landscape assertions.
- [API 30 tablet, 130% text](validation/large-text-api30-tablet-1.3.json): 123 assertions in each orientation.
- [API 30 phone, 200% stress configuration](validation/large-text-api30-phone-2.0.json): 115 portrait and 77 landscape assertions. This is an explicit stress setting, not a claim about the API 30 Settings slider.

All five configurations total 1,096 assertions. The scope is Home, Apps, typing,
search and handwriting correction; this is not a claim that every optional
provider dialog or populated widget has had a maximum-font audit.

Phone geometry is 720×1280/320 dpi; tablet geometry is 1440×2560/240 dpi.
Both use two virtual CPUs and SwiftShader OpenGL with Vulkan disabled. Exact
image fingerprints, revisions and APK/test/source digests accompany each record.
Measurements taken before landing identify their base revision and exact source
digests; the base revision alone is not the source identity of those APKs.
The API 30 image has 2048 MiB guest RAM. One enlarged tablet attempt stalled in
the emulator EGL context creation; its timeout and thread trace were retained,
and the same binary passed after restarting that emulator. No application fix
is attributed to that renderer stall.

## Large text

`LargeTextTests` navigates Home, Apps, typing and search in both orientations.
It inspects the laid-out control bounds, font metrics, clipping and ellipsis.
Main controls and the first app result must expose a 48 dp touch target; the
Clock result must remain at least 48 dp high above the system keyboard. Partially
scrolled list rows are recorded but are not mistaken for clipped main controls.
The result records actual font scale, density, orientation, application/test
hashes, image fingerprint and each assertion. This is an Android UI test, not a
native-core test.

Reproduced faults included the header's baseline alignment clipping Widgets,
Settings/Back glyph padding, a clipped Done label, a partly hidden result above
the landscape keyboard and date/navigation clipping with enlarged text. The
presentation now measures text controls, stacks enlarged navigation/header rows,
and temporarily hides supporting headers while editing or viewing enlarged
search results on a landscape phone. Enlarged correction choices show the letter
with the complete native accessibility action label.

```sh
python3 scripts/android-large-text-ui.py --serial emulator-5554 --adb-port 5037 --size phone --font-scale 1.3 --apk build/inkthrum.apk --tests build/tests.apk --image-info docs/validation/matrix-image-api30.json --out build/large-text-evidence
```

Run only against an owned emulator. Select its real image descriptor and repeat
for tablet and the maximum font setting on the newer Android image. Android
[documents 200% font testing and nonlinear scaling](https://developer.android.com/about/versions/14/features#non-linear-font-scaling);
checks use actual native font metrics rather than multiplying a scalar.

## Actual TalkBack

[The final API 30 phone run](validation/talkback-api30-phone.json) passes 23
assertions on the same latest APK, including actual focus observations and
visible outcomes. The emulator remains in airplane mode with Wi-Fi off.

The test uses the [upstream TalkBack source](https://github.com/google/talkback/tree/229212fdf5842191d0a93fc95d9ca1423b346866),
not a substitute accessibility service. [Fixture provenance](validation/talkback-fixture.json)
records its exact revision, build tools, binary digest and the upstream eSpeak
APK used for offline speech. Neither fixture is bundled with Inkthrum.

To reproduce the fixture, check out that revision, apply
[the emulator build patch](fixtures/talkback-emulator.patch) with
`git apply --unidiff-zero`, and run
`gradle --no-daemon --max-workers=2 --no-parallel assemblePhoneDebug` with
Gradle 8.13, JDK 17 and the SDK/NDK versions in the provenance record. The patch
selects x86_64, pins public build tools, bounds native parallelism and enables
standard core-library desugaring. The latter is required for upstream's use of
`Collectors.toUnmodifiableSet` on API 30. No TalkBack application logic changes.
Use `MAKEFLAGS=-j2` and `MALLOC_ARENA_MAX=2` for a memory-bounded build.

Install the fixture and eSpeak into the disposable emulator. Initialize eSpeak's
bundled voices with `com.reecedunn.espeak/.DownloadVoiceData`, select it as the
system TTS engine, and enable
`com.android.talkback/com.google.android.marvin.talkback.TalkBackService`.
The measured run uses airplane mode with Wi-Fi off and an isolated emulator
sound server. Only the isolated emulator audio route is used.

The observer keeps TalkBack bound with
`UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES`. Ordinary UiAutomation
input injection bypasses touch exploration, so it cannot prove TalkBack gesture
behavior. Instead the harness verifies the primary direct touchscreen's display
mapping and sends bounded Linux multitouch frames through it. The root-only
`KernelTouch` adapter runs only on an x86_64 Android emulator; it is test code,
not part of the application. Each gesture has on-device timing and an explicit
completion acknowledgement before the observer advances. Failed unsynchronized
harness attempts are excluded from the accepted result.

The run starts with cleared app data. Checks cover guide dismissal, actual spoken
service/touch exploration, double-tap activation, Home → Apps → Type → Hold focus
order, the native editable query, Done, selected-app launch, double-tap-and-hold
microphone permission, denial and the explained fallback. Query text uses the
native editable accessibility action. Synthesized speech recognition itself is
covered by the separate P01–P04 suites; this test does not claim a blind-user
speech-entry study.

```sh
python3 scripts/android-talkback-ui.py --serial emulator-5554 --adb-port 5037 --input-device /dev/input/event2 --apk build/inkthrum.apk --tests build/tests.apk --fixture-info docs/validation/talkback-fixture.json --image-info docs/validation/matrix-image-api30.json --out build/talkback-evidence
```

The event device is an example: use `getevent -lp` and `dumpsys input` on your own
rooted emulator. The harness rejects a device that does not map to display 0.
It requires portrait orientation with automatic rotation off and verifies all
installed APK digests before interacting.
