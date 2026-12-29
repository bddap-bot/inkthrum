# Published candidate demonstration review

The [v0.1.0-rc.7 demo](https://github.com/bddap-bot/inkthrum/releases/download/v0.1.0-rc.7/demo.mp4)
and the four [screenshots](../screenshots) were captured from the signed rc.7 APK.
This reviews the captures; it is not usability approval. [Identities](../validation/published-candidate-demo.json).

## Independent image-only account

A fresh viewer saw only 17 frames and the four screenshots, with a list of the
screens they should show. Stills show screens, not taps, audio or timing.

| Frame | Visibly there |
|---|---|
| 0004.50 | Light home, 10:34 PM, Mon, Dec 28: Clock, Contacts, Etar, Files, Gallery, Messaging; "Hold to talk"; Widgets / Type / Apps |
| 0011.60 | "All apps · alphabetical": the same six, then Phone |
| 0020.00 | "Find clock", one result (Clock), dark on-screen keyboard |
| 0024.29 | Same search and result, no keyboard; "Keep writing to narrow results" |
| 0027.79 | Search screen shifted left; pink/purple wallpaper strip; blue panel at right edge |
| 0032.79 | Clock app, Alarm tab: 8:30 AM and 9:00 AM, both toggles off |
| 0040.00 | Home header, app list absent; one vertical green stroke; "Writing · lift to search" |
| 0041.20 | Complete L stroke, same caption |
| 0042.01, 0043.01, 0045.91 | "Find L"; "Try instead" i, H; Clock, Files, Gallery, Contacts, Etar, Messaging; all three look identical |
| 0055.24 | "Launcher settings" panel over dimmed home: Default home, Appearance, Favorites, Hidden apps, Widgets; "Search" heading |
| 0063.88 | "Widgets" panel over dimmed home: "A little more at a glance", "Add widget" |
| 0074.15 | Home, 10:36 PM; "Listening on device · release to find apps"; darker "Hold to talk" button |
| 0081.56 | "Heard open settings"; "Closest app names · tap to open"; one result, Settings |
| 0090.52 | Android Settings list, Network & internet to Storage, Privacy partly shown |
| 0094.93 | Home; Settings now first, then Clock, Contacts, Etar, Files, Gallery |
| shot-home | Light home, same list as 0094.93 |
| shot-search | "Find clock", Clock result, no keyboard |
| shot-ink | "Find L", same suggestions and results as 0042.01 |
| shot-dark | Dark home, 10:37 PM, light text, same list as shot-home |

**Expected but not visible**

- No actual widget: the Widgets panel holds only text and an "Add widget" button.
- No keyboard in shot-search (it is in 0020.00).
- No drawn stroke in shot-ink; only the recognised "L" and results.
- Every expected screen appears in at least one image.

**Overlap, clipping, readability, errors**

- 0027.79: search screen cut off at the left, including the Clock icon; status-bar battery icon is dark on dark blue and barely visible.
- 0055.24: panel edges cut through the dimmed header text above and navigation labels below. Nothing shows under the "Search" heading; a scrollbar is visible.
- 0063.88: panel covers most of the dimmed app list and cuts the "Write anywhere…" line to fragments.
- 0090.52: Privacy row cut by the screen bottom.
- 0042.01–0045.91 and shot-ink: Contacts, Etar and Messaging are listed for "L" though their names contain no L.
- No other unreadable text; no error dialog or crash message in any image.

## Second inspection

The frame at 27.79 s is Android's own window animation while Clock opens. A drawn
letter reorders apps and keeps near matches, so the lower rows for "L" need not
contain one. Reading the same frames and screenshots gave the same account, with
no other fault. The recording is silent; the spoken input is a synthesized file.
