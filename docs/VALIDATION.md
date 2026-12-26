# Development validation

This document describes partial implementation evidence, not release approval.
The first release remains blocked by the unchecked items in FEATURES.md.

## Build and code checks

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

The [home](screenshots/home.png), [search](screenshots/search.png),
[ink](screenshots/ink.png), and [dark](screenshots/dark.png) captures were reviewed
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

## Release blockers

No release tag exists. The tag workflow deliberately refuses any unchecked
acceptance item or missing evidence reference. Signing secrets are configured,
but signed release publication has not been exercised.

The complete historical behavior audit, widgets, contacts, web actions,
favorites and hiding interfaces, contextual header, localization, offline voice
fallback, synthesized-speech tests, all-feature UI matrix, work-profile tests,
large-catalog UI stress, large-font and TalkBack testing, measured interactive
startup, 60 Hz performance target and a fault-free independent APK review remain
open. Nothing in this document marks them complete or removes them from scope.
