# Interrupted sequences before rc.11

Android 11 AOSP x86_64 phone, 720×1280 at 320 dpi, animations off.
The three-hour wall limit included reduction, rebuilding and recovery.
These are the main runs, with dispatched actions and actions through
the last complete checkpoint. Runs with the same seed can diverge as
visible targets and timing change. Counts exclude rejected touches,
stale accessibility targets and checkpoint work.

| Navigation | Seed | Actions | Checked | Outcome |
| --- | ---: | ---: | ---: | --- |
| Gesture | 310773 | 6735 | 6700 | Next MOVE timed out during hold and drag |
| Three buttons | 330881 | 400 | 350 | Native system server crash |
| Three buttons | 330881 | 3491 | 3450 | Etar ANR |
| Three buttons | 330882 | 100 | 50 | Android dropped picker Back during app switch |
| Three buttons | 330882 | 1368 | 1350 | Etar ANR |
| Three buttons | 330883 | 2763 | 2763 | Passed |
| Gesture | 310773 | 1550 | 1500 | Touch changed the system Home role |
| Gesture | 310774 | 2246 | 2246 | Passed |

Totals are 10,531 / 10,446 gesture and 8,122 / 7,963 three-button.
Neither reached 20,000. Only the first row precedes the menu repair.
The repaired development APK SHA-256 was
`ae066e354d9ced608eda63048b6f5a68e843dfc56b33152b3b134fe7aaf80f08`.
These runs sample reachable controls and interruptions. They cannot
establish exhaustive coverage or a failure rate on physical phones.

## Reductions

* Gesture pilot 3107 twice stalled on MOVE for 5,005 ms, once after
  34 actions. Dispatch tracing showed DOWN delivered and finished, then
  MOVE pending as focus changed to a second window. Drawing continued
  without a corresponding MOVE delivery. Unbuffered dispatch passed a
  250-action pilot but failed on 310773 (5,004 ms). The original window
  still owned the pointer without focus. All three runs exceeded the
  quiet limits (swap/RSS 115%, full avg10 2.37, swap/RSS 38% respectively).
  This does not resolve the older focus event in #10.
* Seed 0 isolates the window transition. Rotate to landscape, hold Café,
  move right and lift. A check that the touched window retained focus
  failed before MOVE at 1,090 ms on trial three. Defer menu opening to
  lift and discard it on cancellation. The focus, motion and menu checks
  passed 15/15 across 1,000–1,180 ms. First-use checks passed 26/26.
* The Android server fault was a SIGSEGV in Binder during WindowState
  construction after a clock hold. Android restarted and clients lost
  the system connection. Repeating 330881 passed that point. Rapid date
  launches followed by input produced timeouts in the calendar activity
  (MOVE or no focused window), also seen in gesture testing. These are
  external failures. Allow a transition after external launch targets.
* Widgets → Add → immediate Back left the system picker visible. InputDispatcher
  logged a dropped event during an overdue app switch. Back after settling
  dismissed it. Wait half a second before checkpoint Back. Default home →
  immediate touch while the old tree was visible selected the stock launcher.
  Android confirmed the changed role. Wait for the chooser before sampling.
  Earlier pilot harness corrections included waiting for editor focus and
  using the editable accessibility action to set a letter.

## Replay

On a disposable English emulator with the above geometry, install matching
development and test APKs from scripts/build-android.sh and
scripts/build-android-tests.sh. Use only a virtual audio source. Select
gesture or three-button navigation in Android. With adb scoped to that
emulator, reset the fixture before each run.

```sh
adb shell am start -W -a android.settings.SETTINGS
adb shell pm clear dev.inkthrum
adb shell cmd package set-home-activity dev.inkthrum/.HomeActivity
adb shell pm grant dev.inkthrum android.permission.RECORD_AUDIO
adb shell am instrument -w -e seed 310773 -e actions 20000 -e seconds 900 dev.inkthrum.tests/.SequenceTests
```

The walker samples visible enabled controls, holds, movement, edge swipes,
drawing, key events, rotation, sleep/wake, recents, Back and Home. Every
50 actions and at the end it checks clean Home, typing, starting and
cancelling the Android widget picker, and starting and cancelling speech.
Watch Android logs for crashes and ANRs alongside the instrumentation
result. SequenceWalk logs individual actions, including the last partial
block if instrumentation dies. CI uses 50 actions with seed 3107.

## Targeted rerun after rc.11

Negative seeds pin Clock and Files, open Swap favorite, interrupt with
Home and require both buttons to return before the random walk.
On the same phone profile, development APK SHA-256
`3dbf62099440997e94667a70bc52f88d28ef6dc13a848af44c90f77a13742d68`,
gesture seed −3120 and three-button seed −3121 each passed 250 actions
including taps and holds on favorites. No crash or ANR appeared.
