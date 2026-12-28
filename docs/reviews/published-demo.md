# Published candidate demonstration review

This is a capture review, not final usability approval. The [candidate demo](https://github.com/bddap-bot/inkthrum/releases/download/v0.1.0-rc.3/demo.mp4) shows selected main flows; [the unresolved ANR](https://github.com/bddap-bot/inkthrum/issues/10) remains release-blocking.

## Independent image-only account

Scope: I inspected only the 17 supplied PNGs listed below. No source, logs, reports, metadata, other frames, or emulator were inspected. Filenames are treated as the supplied second labels. Still images establish visible states, not gestures, taps, audio content, or causal transitions.

| Frame(s) | Visible evidence |
| --- | --- |
| 003, 015 | Same launcher home layout: time/date and Settings at top; Clock, Contacts, Etar, Files, Gallery, Messaging rows; “Write anywhere to find an app”; Hold to talk; Widgets, Type, Apps bottom controls. These frames do not show a distinct drawer. |
| 035 | Search header says “Find clock” with back and Edit controls. One Clock result is visible. No keyboard or typing action is pictured. |
| 051 | Clock application alarm screen, with Alarm/Clock/Timer/Stopwatch tabs and two alarms. This establishes that Clock is displayed, not how it was opened. |
| 059–062 | Green marks on a blank launcher writing area: short vertical at 059, longer vertical at 060, L shape at 061, wider L at 062. Text says “Writing · lift to search.” Stills show stroke shapes, not pointer movement or lift. |
| 063, 069 | Header “Find L”; “Try instead” with outlined i and H controls; Clock, Files, Gallery, Contacts, Etar, Messaging result rows. Controls and results appear available, but selection behavior is not established. |
| 081 | “Home settings” modal with Close, Set as default home, Appearance (Plain background), Favorites (0 pinned), Hidden apps (0 hidden), Widgets, and Search section heading. Scroll indicator is visible. |
| 095 | Widgets empty-state modal: “A little more at a glance,” explanatory text, Add widget button, Close widgets. No installed widget, picker, configuration, or arrangement is pictured. |
| 107 | Home layout with “Listening on device · release to find apps” and a darker Hold to talk button. No actual finger hold or audio is observable. |
| 112 | “Finding matching apps...” above home app rows. |
| 120 | Header “Heard open settings,” Edit, “Closest app names · tap to open,” and one Settings result. This establishes the displayed recognized text and a separate result screen. |
| 133 | Android Settings screen with Search settings and categories including Network & internet, Connected devices, Apps & notifications, Battery, Display, Sound, Storage. The tap/explicit selection that opened it is not in these stills. |
| 142 | Launcher home again, now with Settings first, followed by Clock, Contacts, Etar, Files, Gallery. Bottom controls and writing prompt are visible. |

### Coverage gaps and visual observations

- No distinct alphabetical drawer is visible in this sample. Frames 003 and 015 show the same home presentation, although their six app names happen to be alphabetical.
- The clock query and subsequent Clock app screen are visible; typed input, keyboard display, and explicit result selection are not.
- L-shaped ink, a recognized L, alternatives, and app results are visible. Neither an alternative selection nor a handwriting-result launch is pictured.
- Launcher settings and a widgets empty state are covered; widget addition/configuration is not.
- Listening, matching, recognized phrase, Settings result, Android Settings, and later home are covered as separate states. These stills cannot prove speech audio, press/release mechanics, explicit launch selection, offline processing, or timing/performance.
- Text and primary controls are legible in the supplied images; I see no obvious overlapping labels, error dialogs, or crash screens. The Search heading near the bottom of Home settings has no accompanying choices in frame 081, consistent with more content beyond the visible area but not evidence of what it contains. Android Settings has a partially visible next row at the bottom of frame 133.
- API level, density, build revision, accessibility behavior, actual touch targets, and functional correctness cannot be established from these images alone.

## Supplemental image-only account

Scope: inspected only supplemental PNGs 014_333.png and 028_600.png. No logs, metadata, source, or other images were inspected for this supplement. The initial report remains unchanged. These are still-image observations; gestures and causal transitions cannot be established.

- **014_333.png:** A distinct “All apps” screen is visible, with “A–Z ↓” at top right and “All apps · alphabetical” below the title. Visible rows are Clock, Contacts, Etar, Files, Gallery, Messaging, and Phone, in alphabetical order. Hold to talk, Home, and Type controls are visible near the bottom. This supplies visual coverage of an alphabetical app drawer, but does not establish scrolling, completeness of the catalog, or how the drawer was opened.
- **028_600.png:** A search screen shows “Find clock,” a Done control, and one Clock result. A full on-screen QWERTY keyboard occupies the lower portion, with Home and Apps controls above it. This supplies coverage of the keyboard-visible query state. No finger, key press, insertion caret, or intermediate letter entry is visible, so the still does not independently prove the method of entering the query or a subsequent result-selection tap.

Text, app labels, keyboard keys, and controls are legible in both supplied images. No obvious label overlap, error dialog, or crash screen is visible. API, density, build revision, accessibility behavior, touch-target behavior, timing, and functional correctness remain outside what these stills establish.

## Primary recording inspection

Inspected the 144.666667-second silent 720x1280/15fps recording with Video Understanding: an 11-frame overview across 0–144.66 seconds, plus 58–64 at 1fps, 78–96 at 0.15fps, and 106–125 at 0.33fps, including both paginated continuations. The independent 17-image account preceded this inspection.

Visible: home at 0; distinct All apps/alphabetical drawer at 14.333; clock query with keyboard at 28.600; external Clock at 42.867; a growing green L at 59–62, then L query/alternatives/results at 63; Home settings at 78 with default-home first and intact visible rows; widgets empty state at 91.333; listening at 106, matching at 109–115, Heard open settings with a selectable Settings result at 118–121, transition at 124.182, external Android Settings at 128.600, and learned Settings-first home at 142.867.

Main labels and controls are legible in the inspected states. No ANR dialog or crash is visible in those samples. This is not evidence that the separately observed ANR is fixed, not a complete feature matrix, and not a frame-performance or natural-speech claim. The video has no audio track; synthesized input and explicit selection are established by the retained script/flow log, not by hearing the silent recording. No real phone was used.

The first independent sample missed drawer and keyboard because 15 and 35 seconds followed those brief states. Supplemental 14.333- and 28.600-second PNGs were supplied to the same image-only reviewer; the supplemental account above confirms those visible states. No new design approval round is implied.
