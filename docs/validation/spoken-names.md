# One-word speech on Android 11

The intended label was visible without scrolling in **90 of 90** trials on the
rc.7 application source (36d3aff), and 90 of 90 in a separate repeat using
the packaged test script. These were 30 English labels, each spoken once per
eSpeak NG voice (en-us, en-gb+f3, en-sc+m2), 145 words per minute. Eight were
system apps and 22 were installed launcher aliases. All labels were in the model
dictionary. The same synthesized inputs recur across runs. This does not estimate
accuracy for people, unfamiliar names, other microphones or devices.

The test injects Down and Up on Hold to talk. Playback starts about 350 ms after
the recording signal, with release scheduled 50 ms after the last sample above
200 in magnitude, subject to playback and input latency. It reads the heard
phrase and visible Android rows after each decode. The first run used two
instrumentation invocations (2 and 88 trials). The repeat used one.
[Trial records](spoken-names.json) include every visible label.

Android 11 x86_64 default revision 10, 720×1280 at 320 dpi, airplane mode,
isolated virtual audio. Development APK SHA-256
`a490ad282ade5bee474c9a2f1e20eff563b4be70738375a7427278fedb8fcfcd`,
button test APK `83f1be237b189328cf6ef5893bce993085e87d9bd398222f1e26d951d4d88b4f`.

## Where a word was lost

A separate AudioRecord probe used 3 s captures and the same Android decoder,
Rust matcher and list. Playback 850 ms after recording started gave 90/90.
At 30 ms, with low playback latency, the first four names gave 11/12.
The missed “phone” (en-sc+m2) had five internal gaps of approximately
30, 30, 14, 14 and 29 ms with sample magnitude at most 3. The source had
none over 6 ms. Peak levels were 25,926 originally and 26,034 in capture,
below saturation. The captured word spanned 511 ms versus 470 ms originally.
Replaying the captured PCM directly on Android again gave an empty hypothesis,
“oh yeah” and “yeah”, with no rows. Direct source PCM gave “phone” and a
visible Phone row. The later-start capture of the same word matched too.
This miss occurred upstream of matching. It doesn't establish the cause of
all previous failures. No audio processing change was made. The decoder
already uses the available, non-hidden catalog and a general fallback.

## Repeat the button test

Use a disposable Android 11 emulator with only a virtual monitor named
`game.monitor` as input, enable emulator microphone forwarding to this source,
and grant the test installation microphone permission. Build the development
and test APKs, then run `python3 scripts/build-catalog-fixtures.py`. Install
`build/inkthrum.apk`, `build/tests.apk` and `build/catalog-fixtures/spoken.apk`.
Use eSpeak NG, FFmpeg and PulseAudio utilities. Supply the emulator serial,
dedicated adb port and isolated PulseAudio server.

```sh
python3 scripts/android-spoken-names.py --serial "$SERIAL" --adb-port "$PORT" \
  --pulse-server "$PULSE_SERVER" --out build/word-results
```
