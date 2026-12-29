# Published candidate usability

The independent APK-only review has **not passed**. This record preserves the
failed rounds rather than treating recovery or a clean retry as approval.
Reviewers received only the published APK, README and an isolated API 30 phone
emulator. They did not read source, tests or earlier review findings. No physical
microphone or real phone was used.

## First review: v0.1.0-rc.2

APK SHA-256: `b6635ffba70b718b31d7e66f48c9c3b6a910f21354019cea4cef4959701d6617`.

Typed search, browsing, handwriting correction/erase, favorites, denial recovery
and home-role switching worked. Speech timed out in two attempts and returned
no match in another; default-home setup was buried in the settings list.
A separate controlled regression reproduced the deadline defect on the old APK.
The initial review did not independently verify the virtual microphone bridge,
so its recognition attempts alone do not identify the cause of every failure.
Recording and decoding now have separate deadlines, and default-home setup is
first in settings. These corrections shipped in rc.3 and have scoped Android
[regressions on both API levels and sizes](../validation/candidate-regressions.json).

## Second review: v0.1.0-rc.3

APK: 50,075,839 bytes, SHA-256
`5ad69a517d635bfeffdefda89e9641b71e1659d488eb19287e892fde1672bcb4`.
README SHA-256: `bf6d55355dd33401abff25b9baf652f9165b23347e86c2ecd6d9742692c5ca9b`.
Profile: Android 11/API 30 x86_64, 720×1280, 320 dpi, portrait, light theme,
normal font size. This was an automated reviewer using native UI hierarchies,
not a human participant study or a visual-design approval.

Clean installation/onboarding, typed explicit Clock launch, alphabetical drawer
and letter index, favorite pinning, microphone-denial fallback, handwriting
correction/erase, synthesized speech and explicit Settings launch were observed.
One straight stroke intended as I was recognized L; the offered I correction
worked. This is consistent with the disclosed handwriting cut and does not
establish an accuracy rate. Speech used one synthesized English word, “settings”,
through an isolated virtual monitor; a selectable result appeared before the
reviewer explicitly opened Android Settings.

After that launch, Back, return-home and launcher Settings produced Android's
“Inkthrum isn't responding” dialog. Input dispatch timed out waiting 5,002 ms
for a focus-loss event. The log records an 8,216 ms render frame, including about
5.80 seconds between issuing draw commands and swapping buffers. Late thread
stacks were idle; they do not establish the earlier blocking cause. A later
host observation showed emulator swap residency, which likewise does not prove
that paging caused this ANR. The cause remains unresolved; [issue #10](https://github.com/bddap-bot/inkthrum/issues/10) tracks it.

Choosing Wait recovered settings. Setting Inkthrum as default, pressing Home,
and switching back to the stock launcher through Android Settings then worked.
Recovery does not erase the failure. Several UI hierarchy reads failed during
transitions; stale or invalid reads were excluded explicitly.

The review did not assess optional providers, widgets, managed profiles,
accessibility services, tablet/landscape/dark layouts, browser installation,
natural speech, or long-term behavior. Those have separate implementation
records where available. Q11 remains open.

## Bounded follow-up

[Six navigation checks](../validation/anr-candidate.json) did not reproduce the
ANR. A separate fifteen-case traced comparison comprised five speech-launch
returns, five typed-launch returns and five direct-settings cases, also without
recurrence. All fifteen comparison cases restarted the app;
they do not recreate the original long-lived session and complete interaction
history. Trace intervals begin after input preparation, and closed synchronous
trace spans are not CPU measurements or bounds on every stall. An invalid
hierarchy attempt and a separate short synthetic recognition miss are retained
and excluded from those fifteen passes. Independent diagnostic review found
no basis to clear the ANR or attribute it solely to infrastructure. No speculative
application change was made.

## Comparison with the stock launcher

[140 interleaved runs](../validation/anr-stock-comparison.json) of rc.3 and the
stock launcher, with and without memory pressure, produced one ANR. It hit
Inkthrum during a freeze of the whole guest: `system_server` held its own
activity-manager lock for 18.2 seconds while Inkthrum's main thread waited for a
system reply. No fault was found in Inkthrum. The stock launcher never raised the
dialog, and one event cannot show that the rates differ; the original event has
no trace of its own. [Table and limits](https://github.com/bddap-bot/inkthrum/issues/10).

## Third review: v0.1.0-rc.4

APK: 50,075,839 bytes, SHA-256
`2a14f20bdb2e7dd836f30683b98c57f62f518d7f2771dc8b698672495720d298`, on the same
API 30 phone profile with three-button navigation. A new reviewer had only the
APK, the README and the emulator. The review **failed**. Every main task could be
completed, with no crash or ANR, including two spoken launches followed by Back,
return home and launcher settings. Four faults were found; rc.5 fixes them:

- A swipe starting in the outer 20 dp of the screen did nothing (24 of 24), although
  the first-run guide says to swipe in from the right edge. The gesture is now
  read across the whole screen edge.
- Speech heard "clock clock" and offered nothing. A name heard twice now matches
  the app.
- Launcher settings offered "Set as default home" when Inkthrum already was. The
  row now says so.
- A sideways drag over an app row opened that app (3 of 3). A slow one
  opened its long-press menu.

From the reviewer's remarks, rc.5 also adds an app icon and keeps the "Microphone
allowed" hint on screen. The edge and drag regressions fail on rc.4's source and
pass on rc.5's: [suites and profiles](../validation/rc5-touch-suites.json).

The review used three-button navigation. With gesture navigation on Android 17,
the system takes a swipe from either edge as Back, so the corrected gesture still
did nothing (0 of 3). rc.5 reserves the lower 200 dp of both edges on the plain
home screen: the swipe opens Apps (3 of 3), and Back still works from the drawer
and from search results.

## Fourth review: v0.1.0-rc.5

APK: 50,080,087 bytes, SHA-256
`0c58ebfa36fb177764fae2bf7dd2cb1e5d56ce8fdff1992add2288d71aab0a4c`, API 30 phone
profile with a three-button navigation bar on screen. A new reviewer had only the
APK, the README and the emulator. The review **failed**. Every main task could be
completed, with no crash or ANR, and speech was right in all five attempts whose
audio played. Four faults were found; rc.6 fixes them:

- The edge swipe did nothing beside the favorites, the talk button and the bottom
  controls (21 of 21), the lower right corner the guide points to. It now works at
  any height.
- After scrolling the app list, home opened with its first suggestion scrolled out
  of sight (4 of 4). Each list now opens at its top.
- The header read "Heard Speech" when nothing had been heard. It now reads "Speech".
- The settings window was titled "Home settings", unlike the README and its button.
  It is now "Launcher settings", and the README names the button that opens it.

rc.6 also breaks the first-run guide into short paragraphs. The first two faults
have regression checks that fail on rc.5's source: [suites, profiles and gesture
navigation](../validation/rc6-touch-suites.json).

The emulator process had 1.6 GB in swap against 2.1 GB resident by the end, over
the quiet bound of 10%. Host memory pressure (`full avg10`) was 0.23.

## Fifth review: v0.1.0-rc.6

APK: 50,080,087 bytes, SHA-256
`af94b787da14529c8b3684c4bae1f7aeff855008480441642a35b5fe9a7f065c`, API 30, 720x1280
at 240 dpi, three-button navigation bar on screen. A new reviewer had only the APK,
the README and the emulator. The review **failed** on two minor handwriting faults.
Every other main task passed with no crash or ANR, and speech was right in all
seven attempts.

- A letter or erase stroke starting on the line "Write anywhere to find an app" was
  ignored (9 of 9).
- Holding an app row and then drawing without lifting opened its menu and also
  entered a letter (3 of 3).

The emulator had nothing in swap at the start and 1.8 GB against 2.0 GB resident at
the end. Host memory pressure (`full avg10`) was 0.00 at both ends. A repeat was not
run, because swapping does not explain either fault.

rc.7 fixes both: a stroke can start anywhere no control is, the ink shows over the
whole page, and a touch that opened a menu or gained a second finger no longer
writes. A denied microphone notice now says that holding again asks again.
[Suites and the check that fails on rc.6](../validation/rc7-touch-suites.json).

This was the last of the two correction rounds allowed. **Q11 stays open:** rc.7 has
not been reviewed.
