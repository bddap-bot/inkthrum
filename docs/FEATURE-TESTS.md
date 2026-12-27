# Preference and navigation tests

Build the app and test APK with `scripts/build-android.sh` and
`scripts/build-android-tests.sh`. Use a disposable API 30 phone emulator at
720 × 1280 and 320 dpi. The test package contributes **Test Orbit**, a second activity with a distinct
task affinity, and synthetic international-label aliases. They exercise exact
launch, international search and system-confirmed uninstall cancellation.
It is separate from the launcher and contains no user data.

Install both APKs, clear Inkthrum's data, set Inkthrum as the emulator's Home,
and run the following instrumentation components in order:

```sh
adb shell am instrument -w dev.inkthrum.tests/.PreferenceTests
adb shell am force-stop dev.inkthrum
adb shell am instrument -w dev.inkthrum.tests/.RestoreTests
```

Both must return `INSTRUMENTATION_CODE: -1` with no `failure` result. The first
case drives native controls, actual touch gestures, installed-app launches,
external browser selection and the system uninstall prompt. It also exercises
safe selection from an alphabet dialog whose backing sections changed. The
second starts a fresh process and checks persisted choices through UI, requests
the system Home role, and switches to the API 30 image's Quickstep launcher.
It intentionally leaves Quickstep as Home. It does not uninstall the fixture.

The tests follow the currently resumed Activity after external app visits,
keep one down-time across each injected touch gesture, and wait for native
accessibility events to settle before inspecting results. Rust state is read
at the existing JNI boundary to check invariants such as unchanged learning;
preferences are changed through the actual native menus, not injected state.
The alphabet-race case replaces only the presentation snapshot and does not
claim real package install/removal coverage.

Coverage is personal-profile only. Work-profile deletion, duplicated Work
labels in preference pickers, lock/pause behavior, large catalogs and the full
API/size matrix remain separate requirements.

The handwriting regression harness also installs the test APK. Its InputDriver
injects each complete stroke using one down-time and 40 ms spacing, avoiding
ADB process startup delays that otherwise turn a drawing into a long press.
It targets the fixture package, so injection does not restart the launcher.


## Prediction, international search and native headers

After installing both APKs and clearing launcher data, run
`adb shell am instrument -w dev.inkthrum.tests/.BreadthTests`.
The test explicitly returns to Inkthrum between external destinations; it does
not certify the Home button or role lifecycle (those retain their separate tests).
It verifies actual launches of two activities in one package, failed component
and profile selection without training, six native suggestions, prediction after
a successful launch, and deferred catalog presentation during held input.
Controlled confirmed-launch events create a different ranking snapshot for the
mid-touch race; that part is not a concurrent real app launch or Q02 catalog test.
Additional cases exercise ink settlement during a newer touch and cancellation
through Back, visible accent/case/native-script/pinyin results, and clicks on the
actual clock and date header Views.

Run `android-clock-ui.py` on the same APK after completing onboarding. It requires
Inkthrum to be the active Home and validates the package before reading the
header. On a disposable root-capable emulator it changes 24/12-hour formatting
and moves time across midnight, then restores time, time zone and format in a
finally block. Native TextClock/system intents are Android responsibilities;
there is no duplicate Rust date formatter to test.


## Optional device providers

Build the production and instrumentation APKs with the documented scripts.
Install them on an explicitly owned emulator and run android-contact-ui.py and
android-calendar-ui.py with --serial, --adb-port, --out and --apk. Each suite
clears launcher preferences and uses synthetic local provider records.
ContactTests temporarily adopts shell provider-write permission for its fixture;
the launcher itself requests only READ_CONTACTS. CalendarTests similarly writes
a local calendar only from instrumentation. No provider-write permission is
declared by the launcher. These fixtures are not personal data.

The calendar suite needs a functioning external event handler and asserts the
actual resolved package and visible event title. The recorded API30 run uses
Etar 1.0.59 with its calendar permissions granted, because that image's bundled
Calendar crashes in its own event-info layout. Test clock changes are restored.
Contact search and calendar selection remain Rust operations; the UI harness
uses native dialogs, providers, app launches and system permission revocation.

The optional media/appearance suite is android-extra-ui.py with --case media or
--case appearance plus the same emulator/output/APK arguments. MediaTests uses a
real, silent MediaSession and validates its transport callbacks; it does not
generate or play a soundtrack. AppearanceTests waits for row redraw, checks the
actual drawable and compares native text colors against the opaque panel.

For the independent handwriting diagnostic, obtain the UJI archive from the
source recorded in handwriting-independent-baseline.json, then run
python3 scripts/measure-handwriting.py --archive ARCHIVE.zip --out OUTPUT.
The archive digest is checked before parsing. The Rust ink-evaluate example
accepts only bounded JSON input. Raw recorded strokes and per-sample predictions
remain in OUTPUT; no third-party handwriting data is shipped by the app.
This diagnostic never checks H03's Android UI acceptance box.
