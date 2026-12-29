# Interrupted interactions

On Android 11 x86-64, 720 × 1280 at 320 dpi with three buttons and Inkthrum as
default Home, [ReturnTests](../../android/tests/dev/inkthrum/tests/ReturnTests.java)
failed all six reachable assertions on rc.10 source (6dcd2b4, development APK
SHA-256 964b047be4a469e42f5db759e69c29b4fdab1af5a26f244b3238ecba1afcba64).

1. Pin Clock. The first chooser omitted the capacity.
2. Search for Clock. A result and a favorite both said Clock.
3. Hide Clock and hold it in Apps. Pin omitted the effect on search.
4. Open Widgets and press Android Home. Widgets stayed open.
5. Hold Add widget and press Back in Android's chooser. Add was unavailable.
6. Dismiss the alert and try Add again. The launcher refused a new choice.

This reduction needs neither a previously configured widget nor repeated retries.
The old adapter forwarded a result ID even on cancellation. If it differed from
the allocation, Rust rejected the result and kept waiting. Reusing one request
code for all picks also made a late callback with no ID ambiguous.

The corrected build (development SHA-256
b64b541538cdde0106b35e809b523a84df89e0d3a0cc829873ad5ab4acb68b04)
passed all six plus two more checks for Home from the picker and a late invalid
callback. [FirstUseTests](../../android/tests/dev/inkthrum/tests/FirstUseTests.java)
passed 26 checks. The [process restoration suite](../../scripts/android-widget-pending-ui.py)
passed 28 checks on the same build with real host process death during configuration
(save and cancel) and a covered picker (save). No memory pressure was induced.

## Lifecycle inventory

This table describes the paths inspected in code. The runs above exercise a
subset of the transitions.

| Wait | Exit and recovery |
| --- | --- |
| Android widget picker, then optional provider configuration | Each launch has its own request code. A canceled or mismatched current answer discards only the allocated binding. A late code is ignored. Home, screen off and starting another choice abandon the transaction. Rotation or process restoration can resume a saved choice if the host still owns the ID. An unsaved choice must be started again. |
| Microphone hold awaiting permission, contacts, calendar, location and weather prompts | One request code per launch. Android handles Back. Home and screen off retire the code. Recreation drops pending permission actions. The next explicit attempt checks current grants. Weather refresh waits for an accepted answer. |
| Default launcher role, app info, uninstall, notification access, wallpaper, clock, calendar, dialer, messages, web and app launches | No local control waits on a result. Role status and provider access are read from Android. Back or Home can return without completing the external action. |
| Writing, delayed letter commit, scrolling, edge gesture, long press, deferred catalog update | Pointer up or cancellation releases the refresh gate. Pause, Back and Home reset pending input and remove the letter timer. Rotation can retain settled input. No drag is persisted. |
| Recording, release tail, decoding and timeouts | Cancellation and pause invalidate the active session, cancel recording and remove both timers. Session identity rejects delayed completion. A new hold starts independently. |
| Guide, settings and nested choices, app menu, favorites, hidden apps, alphabet, contacts, widget page and management, confirmation and error dialogs | Back dismisses the top dialog. Home and screen off dismiss the stack. Activity destruction drops windows. An unseen guide may appear again. Only confirmed changes persist. |
| Keyboard, drawer, typed, ink and spoken results | Back exits the editor or returns home. Home clears the view. Recreation can restore a query or drawer without retaining a touch or recording. |
| Location and network callbacks, weather deadline, calendar changes, contacts, media, package and profile updates | Lifecycle listeners stop or unregister on pause or destruction. Weather invalidates outstanding work and checks request tokens. Contacts close on pause. A fresh foreground snapshot can replace stale data. |

## Repeated widget labels

Launching Android's APPWIDGET_PICK directly from the shell with a dummy widget ID,
without selecting anything, reproduced three Etar rows and two Messaging rows
in Android Settings. Android's widget service listed three distinct calendar
components (calendar, month and week) and two messaging components (list and
conversation). Inkthrum supplies no custom providers to the picker.
