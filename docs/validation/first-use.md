# First use on an Android 11 phone

The comparison uses a 720 × 1280 emulator at 320 dpi. The baseline is the
rc.7 application source at 36d3aff, built locally for x86-64 so instrumentation
can share its signature. Its APK SHA-256 starts with a490ad28. These are
development builds, separate from the signed APK used for usability review.

## Faults and regression checks

[FirstUseTests](../../android/tests/dev/inkthrum/tests/FirstUseTests.java)
exercises the following thirteen assertions. All thirteen failed on the baseline.
The tests use real touch dispatch. For overflow they render a fixed long set of
installed apps as results so the recognizer and installed names cannot change
the number of rows during the comparison.

| What went wrong | What the check requires |
| --- | --- |
| Holding again after denying the microphone combined the old and new prompts. | One microphone notice during retry. |
| After a second denial the prompt still promised a new request. | Point to Android app settings when the system stops asking. |
| Microphone denial text followed the user back home and into other screens. | Clear guidance on deliberate navigation. |
| A sideways swipe on Appearance opened it. | Stay in launcher settings. |
| A sideways swipe on Pin favorite opened the slot picker. | Keep the app menu open. |
| A sideways swipe selected a letter. | Keep the alphabet index open. |
| A vertical stroke over an icon added a letter while lower matches were out of reach. | Scroll a long result list from its icons without changing the query. |
| A vertical drag replaced spoken results with handwriting. | Scroll spoken matches and keep the heard phrase. |
| The location denial persisted after Home, leaving room for five suggestions. | Restore all six rows after Home. |
| The hint promised writing anywhere, including controls that handle their own touches. | Name the list as the drawing area. |
| Empty Hidden apps guidance mentioned only suggestions. | Explain the effect on search. |
| The hide action omitted its effect on search and favorites. | Name home and search in the action. |
| A hidden app in the drawer still offered Hide. | Offer Restore for that app. |

## Sweep procedure

Start with cleared app data and Inkthrum selected as Home. Inspect the active
window and launcher state after each action, including which view has focus,
the query, list position and row actions. Repeat with Android gesture navigation
and three buttons. Test the guide before skipping it, deny microphone access
twice, then pin Clock. Start strokes on clock, date, Settings, the writing
prompt, a favorite, Widgets, Type, Apps and Hold to talk. Read the controls
and the denial and retry messages at each step.

On Home, Apps, keyboard editor, completed typed search, no matches,
handwriting, speech results, Widgets, Settings, letter index and the app menu,
start at both screen edges at two heights. Swipe both ways across a row and
vertically in both directions. Hold still, then try a drag after a hold on a
fresh copy of the page. Inspect the dialog or destination before resetting.
Speech here uses the results view directly. The [spoken-name experiment](spoken-names.md)
exercises capture, decoding and matching separately.

Use horizontal strokes in both directions, vertical drags both ways, diagonal
drags, holds and edge swipes in the settings dialogs. Check Appearance, Icon
style, Favorites, Hidden apps, Web actions, Search provider, Contact search,
Location learning, Calendar events, Media controls, Weather, temperature
units, Usage insight, Reset learning, Input guide and the favorite slot picker.
If a choice dismisses a dialog, inspect its effect before reopening. Restoring
the last hidden app replaces the chooser with empty-list guidance.

## Reading the results

[Recorded states and assertions](first-use.json) give the result of each of
the ten main gestures in order. A focused activity means there is no modal
dialog in front of it. The first accessibility label distinguishes the widgets
page, guide, menu, drawer, index and settings. A stationary hold on a choice
can select it on release. A hold on a launcher row opens its menu. Dragging
after that hold must leave only the menu. No match means there is no row
to hold, so moving after a hold there can still write.

On gesture navigation the lower edge beside the controls opened Widgets
from the left and Apps from the right. Android took the upper edge as Back
during instrumentation, even with the Home role held. From the drawer,
either system Back gesture returned home. The editor closed to the query.
Back closed an open panel. The drawer scrolled vertically without writing.
Controls handled their own strokes. Starting on the prompt or a row label
wrote a letter. Swiping left over the writing surface erased one letter.
The icon and speech overflow checks isolate scrolling from recognition.

The settings checks compare the summaries and controls to the following
observable effects.

| Area | Checks |
| --- | --- |
| Your home | Use the system Home chooser, check the default status, change back. Show wallpaper, open its chooser, change icons and restore native icons. Pin, reorder, replace and remove favorites. Hide and restore, including after a restart. Add, configure, resize, move, restore and remove widgets. |
| Search | Choose a provider, open the explicit web action and disable it. Check provider selection after restart. Deny, enable, use, disable and revoke contact access. |
| Optional features | Verify time and place suggestions with and without permission. Add and delete a calendar event. Exercise media controls against playback. Check weather consent, refresh, units, offline status and disabled state. |
| Learning and Getting started | Inspect launch counts, reset history, check retained choices and the selected launcher, reopen the guide and confirm Skip survives restart. Reopen settings after scrolling to the end and check the first section. |

All 13 regressions passed in each navigation mode. The nine settings and Home
suites contributed 182 passing checks per mode. During the gesture run, an
immediate assertion raced Android's asynchronous Back callback. The recorded
window already showed Home. The test now waits for Home. Two test gestures
also targeted the part of the screen reserved by Android. The settings and
widget checks now use the lower edge with gesture navigation and keep the
midpoint with three buttons. The sweep still probes both heights.

The matrix collector rejected the successful 56-check preference suite because
it expected 43. Runner and collector now share [one inventory](../../scripts/matrix_counts.py).
An incomplete suite set still fails collection.

In the three-button pass a hold on Choose system wallpaper opened Android's
chooser on release. The original instrumentation could not send Back to
another app. The secondary dialog loop was repeated with system Back. Both
navigation runs reached all 16 dialog groups. Settings reopened at Your home.
The first-use pass found no further unresolved launcher fault.
