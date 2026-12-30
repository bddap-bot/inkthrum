# Published candidate usability

Q11 passed after the single independent rc.13 review and verification of
both wording repairs. Earlier rounds below document how the problems
were found.

## Final review and verification

The signed rc.12 failed on wallpaper repainting, clock legibility and
ambiguous repeated handwriting. See the failing checks and wider sweeps
for [Customize](../validation/settings-surfaces.md),
[contrast](../validation/legibility.md) and [ink](../validation/ink-feedback.md).

A fresh reviewer received only the [signed rc.13 APK](https://github.com/bddap-bot/inkthrum/releases/tag/v0.1.0-rc.13),
its README and an isolated Android 11 emulator at 720 × 1280, 320 dpi,
three-button navigation. Installed SHA-256 matched
`3fad4ff73a5d29f0dee67558ce31fec11523b458e21b53bb2a3429ac62a5316f`.
After boot the memory ceiling settled above use (6,042,943,488 vs
4,184,125,440 bytes). One warm-up pass preceded a data reset.
Swap/RSS was 0% then 4.193%, host memory full avg10 was 0.07 then
0.54. Both readings passed. Input and system traces stayed active.
Nine existing ANR files remained unchanged.

The reviewer completed onboarding, default Home selection, typed Clock
launch, drawing, correction and erase, favorites, hiding and restoring,
drawer swipe and jump, time/date shortcuts and Digital clock addition
and removal. Synthetic speech returned Settings alone and waited for a tap.

### Faults

1. Drawing C then a stem yielded cl and Clock first, but also Files,
   Search and Etar without explanation. A two-stem query also returned
   alternate readings. Checking for an explanation failed on signed rc.13.
   The same check passed with “Other readings included” next to the
   erase instruction. A fresh image reader confirmed the revised hint
   fits and explains the extra matches. All 128 handwriting checks passed.
2. Hiding a pinned Settings entry also unpinned it, so restoring search
   visibility left the dock empty. The action did not disclose the loss.
   The pinned Clock menu likewise failed an explicit unpin-label check
   on signed rc.13. The same check passed with “Unpin and hide from
   home and search”. An independent image reader confirmed both lines
   are fully visible. ReturnTests passed all 11 checks after an initial
   miss finding Favorite Clock during setup. Three further starts from
   Home passed unchanged. The isolated miss remains unexplained.

Both fixes change wording only. The verification build (x86_64 SHA-256
`46d6b66c5d720e2aaf0ba5c76d65815b8547252b420e786e2c4183bc08fd3f77`)
also passed two walks beginning with two pins and an interrupted swap,
250 verified actions in gesture navigation (seed −3140) and 250 with
three buttons (−3141). Android recorded a timeout in the external Etar
calendar during the latter walk. No Inkthrum ANR occurred.

### Polish and observations

- Three Etar and two Messaging labels in the system widget chooser
  were indistinguishable. [Issue #14](https://github.com/bddap-bot/inkthrum/issues/14)
  tracks the limitation. A fresh image reader confirmed the duplicates.
- Separate slow shell motion events triggered the long-press menu.
  Continuous drawing worked. A rapid injected sequence opened Contacts
  while aiming at Settings. The reviewer could not isolate a launcher
  failure. Neither is counted as evidence of physical touch behavior.

## Historical reviews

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

[142 interleaved runs](../validation/anr-stock-comparison.json) of rc.3 and the
stock launcher, with and without memory pressure, produced one ANR. It hit
Inkthrum during a freeze of the whole guest: `system_server` held its own
activity-manager lock for 18.2 seconds while Inkthrum's main thread waited for a
system reply. No fault was found in Inkthrum. The stock launcher never raised the
dialog, and one event cannot show that the rates differ; the original event has
no trace of its own. [Table and limits](https://github.com/bddap-bot/inkthrum/issues/10).
A later ANR, with memory to spare, reopened the issue: see
[the repeats](#repeats-on-an-emulator-with-nothing-in-swap).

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

The emulator had nothing in swap at the start (host memory pressure `full avg10`
0.87) and 1.7 to 2.0 GB in swap against 1.7 to 2.1 GB resident at the end
(`full avg10` 2.21), over the quiet bounds of 10% and 1.0. It was
[repeated once](#repeats-on-an-emulator-with-nothing-in-swap).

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

The emulator had 0.6 GB in swap against 1.8 GB resident at the start (`full avg10`
1.42) and 1.6 GB against 2.1 GB at the end (0.23), over the quiet bounds. It was
[repeated once](#repeats-on-an-emulator-with-nothing-in-swap).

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
the end, over the quiet bound. Host memory pressure (`full avg10`) was 0.00 at both
ends. It was [repeated once](#repeats-on-an-emulator-with-nothing-in-swap).

rc.7 fixes both: a stroke can start anywhere no control is, the ink shows over the
whole page, and a touch that opened a menu or gained a second finger no longer
writes. A denied microphone notice now says that holding again asks again.
[Suites and the check that fails on rc.6](../validation/rc7-touch-suites.json).

## Repeats on an emulator with nothing in swap

The rc.4, rc.5 and rc.6 reviews each ended outside the quiet bounds (emulator swap
under 10% of resident memory, host `full avg10` under 1.0, before and after). Each
was repeated once on a fresh boot by a new reviewer with only that APK, its README
and the emulator. The emulator had nothing in swap in any sample, start to end.

| Candidate | Resident GB, start / end | Host `full avg10`, start / end | Inside bounds | Verdict |
| --- | ---: | ---: | --- | --- |
| rc.4 | 2.4 / 3.6 | 1.88 / 0.67 | No, pressure at the start | Failed |
| rc.5 | 2.4 / 3.9 | 0.55 / 0.03 | Yes | Failed |
| rc.6 | 2.4 / 3.8 | 0.09 / 0.00 | Yes | Failed |

Every repeat found the main fault of its first review again: the dead edge swipe in
rc.4 (18 of 18) and beside the bottom controls in rc.5, and letters ignored outside
the list in rc.6 (7 of 7). Later candidates fix those. The five rc.6 starting points
were tried on rc.7 on the same emulator: the header, the hint line, the space beside
Hold to talk and the empty favorites row now take ink. The date does not (3 of 3),
because it is a button that opens the calendar. New in the repeats:

- rc.5: "Inkthrum isn't responding" appeared once while a slow stroke was opening
  an app's long-press menu; Wait recovered it. Samples 7 s before and
  23 s after show nothing in swap and `full avg10` at 0.00 and 0.02, and the guest
  had 1.17 GB available. Android had waited 5 s for a move event while Inkthrum's main
  thread sat idle, so the cause is unknown. It did not come back in the reviewer's
  14 further strokes, nor in 40 aimed at the same moment on rc.5, 40 on rc.7 and 40
  on the stock launcher ([record](../validation/anr-stroke-repeats.json)).
  [Issue #10](https://github.com/bddap-bot/inkthrum/issues/10) is open again.
- rc.6: "Hide from suggestions" also hides the app from search. That is the intended
  behaviour, but the label does not say so
  ([issue #13](https://github.com/bddap-bot/inkthrum/issues/13)).
- rc.6: after one denial, holding to talk showed two microphone messages run
  together. Seen once. rc.7 reworded that notice; it has not been checked again.

## State

rc.6 was the last of the two correction rounds allowed. **Q11 stays open:** rc.7 has
not been reviewed.

## rc.8

A fresh reviewer used the signed APK (SHA-256
`94cd685bbcd67fe47f704c2b200ab8dfce0db1bfa94bfb4f50fcba6e21027910`),
README and Android 11 phone emulator. Before and after, swap was 8.012%
and 6.130% of resident memory and host memory pressure full avg10 was
0.89 and 0.00. No new system ANR trace appeared.

**Failed.** Clock appeared in both suggestions and the favorite dock.
Holding the favorite offered Pin again with no direct way to unpin.
Typing, selecting a result, adapting to a launch, correcting and erasing a
letter, hiding, restoring, the alphabet jump and changing Home worked.
The emulator failed to start its audio driver. Four holds returned no match
and the virtual monitor stayed idle during a hold, so this review did not
verify recognition.

[Android regression](../../android/tests/dev/inkthrum/tests/FirstUseTests.java)
failed on both the duplicate and the menu using the rc.8 application source.
The [Rust regression](../../core/tests/behavior.rs) reproduced the duplicate
with two profiles. Home now fills the list with other apps while preserving
learned scores. The dock menu offers Unpin, and Swap with multiple favorites.
The Android test verifies unpinning restores Clock to suggestions and removes
the dock entry. The Rust test checks that search retains both profiles, only
the pinned profile leaves suggestions and its rank returns on unpin.

On Android 11 at 720 × 1280 and 320 dpi, the rc.9 application source
(development APK SHA-256 `78300deec71ae9609ca1c624d47603fa44e079ea36fd18bc8e31b9f94c46cb06`)
passed 23 first-use assertions, 56 preference checks, 14 profile lifecycle
checks and 21 profile-choice checks. The latter includes swapping choices
with personal and work copies pinned together.

### v0.1.0-rc.9

A fresh reviewer used only the [signed APK](https://github.com/bddap-bot/inkthrum/releases/tag/v0.1.0-rc.9),
its README and the Android 11 phone emulator. Installed SHA-256
`0c6c746bbee3bf7eddc8f3e20ca7ca74963272fe146c9134a00112201db7c89f`.
Before and after, emulator swap was 0 KiB with 2,914,856 and 3,396,216 KiB
resident. Host full memory avg10 was 0.82 and 0.00. No new ANR trace appeared.

The reviewer followed the guide, found Files by typing mixed case, corrected
a vertical stroke from L to I, erased it, used a lower-right swipe and the
index, selected default Home and checked the Home button. They pinned, hid,
searched for and restored Clock and opened Widgets. After microphone consent,
one synthetic “settings” produced a single match. It waited for selection and
opened Android Settings. Curved and multi-letter strokes were not verified.

All those tasks worked, but two minor problems kept the gate open. The header
and a suggested system app both read Settings. The reviewer had to hold Clock
in the drawer to tell whether it was hidden. Both assertions failed against
rc.9 in [FirstUseTests](../../android/tests/dev/inkthrum/tests/FirstUseTests.java).
The next build labels the header Customize and marks hidden apps visually and
in their spoken description. Restore removes the marker. With development APK
SHA-256 `f6d9b6e960f9c5ed5270c14b480117dbf8e162bc06ca6becc4d7448b99ed5402`,
26 first-use assertions, 56 preference and 31 Home checks passed on that profile.

## rc.10 and rc.11

The [rc.10 review](https://github.com/bddap-bot/inkthrum/issues/1#issuecomment-8183626838)
failed on a stuck widget choice and unclear favorite behavior. See the
[interruption checks](../validation/interrupted-flows.md) and
[seeded walks](../validation/sequence-testing.md) for reproduction and repairs.

A fresh reviewer used only the signed [rc.11 APK](https://github.com/bddap-bot/inkthrum/releases/tag/v0.1.0-rc.11),
README and a warmed Android 11 phone emulator (720×1280, 320 dpi, three buttons).
The installed APK matched SHA-256
`02ffba4aaaf0da927a38370983192d52815e5f62bd0174edfcaabd82b10b4144`.
Swap/RSS was 0% before and after. Host full avg10 was 0.23 then 0.00.
There were no new ANR traces. The reviewer passed the tasks, including
default Home, typed search, learning, corrected ink, a synthetic spoken
Settings search, pinning, unpinning, hiding and restoring. Q11 still
failed its stricter criterion. The reviewer confirmed two unresolved
usability faults. Only the first of four slots appeared without explanation,
and the small green favorite label looked like a hint and led to missed taps.

Both new ReturnTests assertions failed on rc.11 source. The next build
explains sequential filling and reordering and uses distinct filled
buttons with 15 sp labels. All 11 checks passed on the same profile.
