# Applying Customize changes

On the signed rc.12 APK on Android 11, 720×1280 at 320 dpi with three buttons,
start on plain Home in light mode. Tap Customize → Appearance → Show wallpaper.
Compare the settled screenshot with the same screen after force-stop and start.
Excluding system bars and the changing time, 123,724 pixels differed by more
than three channel levels. A viewer saw a cream margin and a dark crescent
above the clock. Starting the activity with wallpaper already on, hiding and
showing it gave zero differences. Requesting a translucent surface from the
start lets the renderer clear the old opaque margin. The original plain-start
check then gave zero differences on the development APK
`4b0eda8d730bcef39cc6f23a72b35747daad0cfc13ebdf30d39b7257c66ab357`.

[SurfaceTests](../../android/tests/dev/inkthrum/tests/SurfaceTests.java)
compares screenshots after each UI choice with a fresh Activity and window.
It checks the stored selection too. This is Activity recreation for the sweep,
with a separate process restart for the original failure. Each theme passed
67 comparisons with zero differing pixels outside the clock and system bars.
Both plain and wallpaper layouts cover icon framing, web actions, all three
search providers, contacts, location learning, calendar, media, weather and
both units. Boolean choices cycle on, off, on. Lists and one-shot actions
such as resetting learning are outside the switch test. The wallpaper is the
stock image, shown or hidden by the launcher.

Use the English API 30 phone above with animations off, default Home set to
Inkthrum and test APK installed. On this disposable emulator, disable the
test package's Accent and Pinyin aliases for the comparison. Two preliminary
comparisons varied only inside those two default fixture icons. Clear launcher
data, grant contacts, calendar and both location permissions and notification
listener access. Disable data and Wi-Fi to avoid changing weather content.
Run each theme from cleared data with those grants restored.

```sh
adb shell am instrument -w dev.inkthrum.tests/.SurfaceTests
```

Restore both aliases and connectivity before other suites. The test checks
settled Home rendering. It cannot establish freshness of live provider data.
An independent viewer of the repaired pair saw only the minute change and no stale marks.
