# Preference and navigation tests

Build the app and test APK with `scripts/build-android.sh` and
`scripts/build-android-tests.sh`. Use a disposable API 30 phone emulator at
720 × 1280 and 320 dpi. The test package contributes one launchable activity,
**Test Orbit**, for exact launch and system-confirmed uninstall cancellation.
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
