# Speech verification

Use a disposable API 30 x86_64 emulator at 720 × 1280, 320 dpi. Enable emulator
audio input. Connect the emulator to a separate PulseAudio server containing
only a null sink and its monitor source; make the monitor the default input.
Do not attach physical inputs. `android-speech-ui.py` refuses a server with
non-monitor sources and refuses non-emulator ADB serials.

Build the app and instrumentation APK with the same development signing key:

```sh
bash scripts/build-android.sh
bash scripts/build-android-tests.sh
espeak-ng -v en-us -s 130 -w phrase.wav 'open settings'
ffmpeg -i phrase.wav -af 'adelay=750,apad=pad_dur=0.5' -ar 16000 -ac 1 speech.wav
python3 scripts/android-speech-ui.py \
  --serial emulator-5554 --adb-port 5038 \
  --apk build/inkthrum.apk --tests build/tests.apk \
  --audio speech.wav --pulse-server "$PULSE_SERVER" \
  --out evidence/speech --revision "$(git rev-parse HEAD)"
```

The supplied audio must be the generated phrase above. The harness enables
virtual microphone input, installs and hash-checks the APK, clears only the app's
data, sets it as the emulator's Home, and disables connectivity. It presses the
real button, plays PCM into the virtual sound device, releases, inspects native
results and then selects Settings. It records the resumed activity before and
after selection. The instrumented cases use the normal Rust decoder-result
boundary for controlled hypotheses and inspect the actual recorder after
lifecycle events. They do not substitute a fake transcript for the real waveform
case. Native permission dialogs exercise denial and permanent denial.

The test writes its checks even on failure, with `completed: false`. A missing or
malformed accessibility dump after process startup is retried at most twice;
application assertions are never retried. Evidence identifies the APK, waveform,
harness, runtime fingerprint and screen profile. No speech or real-phone
accuracy claim follows from one generated phrase.

## Repeatability and decoder isolation

`SpeechRouteProbe` is test-only instrumentation. It can decode supplied 16 kHz
mono signed little-endian PCM or record six seconds from the isolated virtual
microphone. It renders decoder hypotheses through the real Rust speech matcher
and asserts the native candidate row. It also reports PCM length, peak, RMS and
nonzero sample count. Synthetic captured PCM stays in the test artifacts;
production recording never writes audio.

`android-speech-reliability.py` runs direct speech, silence, unrelated speech,
an installed `Setings` test alias, optional captured-PCM replays, and ten new
microphone captures. The deliberately misspelled alias exercises the general
recognizer fallback when its name is absent from the model dictionary. Use the
same isolated monitor-only server as above; the harness requires a disposable
root-capable emulator to transfer PCM to the test process. Generate unrelated
speech with eSpeak NG saying `purple elephant`, with the same silence and sample
format as the Settings fixture.

```sh
python3 scripts/android-speech-reliability.py \
  --serial emulator-5554 --adb-port 5038 \
  --apk build/inkthrum.apk --tests build/tests.apk \
  --audio speech.wav --unrelated unrelated.wav --pulse-server "$PULSE_SERVER" \
  --out evidence/repeatability --revision "$(git rev-parse HEAD)"
```

The bundled decoder first uses complete installed-app phrases that exist in its
English dictionary, plus an unknown-speech escape. If those alternatives match
no visible app, it runs general recognition using the same loaded model. Rust
rejects unknown tokens and applies the existing fuzzy matcher. A constrained
match suppresses the fallback; unfamiliar-name recognition is not guaranteed.
This is vocabulary adaptation, not pronunciation learning. The API behavior is
documented by the [decoder's C interface](https://github.com/alphacep/vosk-api/blob/master/src/vosk_api.h).
