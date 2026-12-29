# Whole-product review status

Q12 is complete for the reviewed source snapshot: two fresh independent source
reviews have no unresolved findings after the calendar correction below.
Handwriting, frame timing, design, usability and publication gates remain open.

The initial two independent repository reviews examined
revision `f71ab0abf302f1d9a005c2a343730afa195fc309`; neither had access to the
other's report. Findings were initially source/control-flow observations, not
new Android UI evidence. The table separates reproduced fixes from open work.

| Finding | Status and evidence |
| --- | --- |
| Cold startup rejects an oversized installed label before loading preferences, then deletes native widget bindings from an empty default list | Reproduced on API 30 with a configured real widget and a 257-character label. Rust now loads preferences independently, requires authoritative state before reconciliation, and shortens oversized labels without discarding app identities. [Device regression](validation/widget-init-api30-phone.json). |
| Rotation reconstructs handwriting as typed text and loses speech-result presentation | Reproduced for both ink and accepted speech during actual Activity rotation. Rust now retains transient input during same-process recreation. [20 configuration checks](validation/configuration-api30-phone.json) pass, including night mode, cold restart and recording cancellation. |
| Failed writes during location/contact/calendar/media opt-out are not visibly reported | Reproduced on all four native controls. Each now shows the Rust failure before refresh can erase it. [32 Android checks](validation/opt-out-api30-phone.json) cover unchanged effective/committed consent on failure, visible explanation, retry and cold restart. |
| The first release workflow requires publication evidence before it can publish | Fixed policy: a quality-approved candidate may leave Q11, P07, Q14 and Q15 pending and is explicitly published as a prerelease. Final tags still require all 45 items. [Policy controls](RELEASE.md) exercise acceptance and rejection with a local publication stub; no release has been published. |
| All-day calendar events are treated as timed UTC instants | Reproduced at UTC+14: a later timed event displaced the current all-day event. Local date bounds now drive selection/expiry, while external intents retain provider timestamps. [40 date/provider checks](validation/calendar-dates-api30-phone.json) and [8 timed-event checks](validation/calendar-timed-dates-api30-phone.json) pass on one APK. |
| Work-profile widget configuration uses the current profile's direct activity launch | Reproduced: an allowed work widget opened its configuration in the personal user. The framework host API now routes it to its provider. [7 managed checks](validation/widgets-managed-api30-phone.json) and [11 personal regressions](validation/widgets-managed-personal-api30-phone.json) pass on the same APK. |
| Favorites and app-choice dialogs omit profile identity for duplicate names | Reproduced with personal/work counterparts: the app menu omitted the selected profile. One shared label now marks work choices and unavailable favorites. [21 choice checks](validation/profile-choices-api30-phone.json) verify visible/accessibility text and exact launched users. |
| Loaded preference JSON validates widgets but not all favorite/identity bounds | Reproduced with five saved favorites and a configured real widget. Load/save now validate favorite uniqueness/count, app identity keys and area-map bounds. [11 Android recovery checks](validation/preference-bounds-api30-phone.json) preserve original bytes and the native binding while allowing a selected app launch. |

All findings in the earlier review table are now fixed. Later source findings and
their verified corrections are recorded below. Failed opt-out writes deliberately
retain the prior choice and say so; this fix does not claim best-effort privacy
revocation when persistence fails. The person can retry after storage recovers.

The two native startup regressions cover rejected snapshots, unreadable saved
state, Unicode-safe label shortening and subsequent preference writes. They
supplement the configured-widget Android case; they do not replace it. The
[24-case Android storage suite](validation/storage-after-init-api30-phone.json)
also passes on the fixed APK, including interruption, failed replacement,
corruption, future schema, migration and restart. Both independent reviewers
accepted the scoped startup fix after matching source digests and reading the
12-case device evidence, including committed launch/widget storage readback.

## First visual review

A fresh viewer received only 32 screenshots (light/dark, phone/tablet, Home,
drawer, typed search, handwriting, settings, widgets and landscape states) and
sampled demo frames. The layout APK was
`0106492b472dfe2ab41df0a9f0d801e26a6fd36fbf89ea5927e8d23f9c531e3f`.
The final round-one judgment was **No, 6/10**. Remaining findings concern phone
header height and disabled-weather prominence, flat settings without grouping
or current values, the untitled sparse widgets panel, excessive tablet empty
space, wrapped handwriting guidance, unclear navigation/action distinction,
ambiguous result labels and weak drawer organization. P06 remains open.

Reinspection of individual original images retracted an apparent dark-icon
corruption finding. Two initially mistimed demo samples were replaced by exact
frames: handwriting and correction choices are visible at 36.37 seconds, and
completed external Android Settings at 84 seconds. These corrections do not
resolve the remaining design findings. The 91.03-second silent demonstration
is a presentation recording, not a frame-performance measurement.

## Saved-preference bounds

The pre-fix APK rendered five favorite controls from a valid JSON file that
exceeded the four-slot limit. Native regressions also showed that saving invalid
new preferences overwrote valid state. Validation now runs on both loading and
saving, before any replacement file is opened. It checks at most four unique favorites,
canonical profile/component keys, the existing 1,024-byte component limit,
at most 64 area keys per app and the runtime grid ranges. Favorite presentation separately
caps output at four. Existing widget validation remains in force.

The fixed candidate passes [11 recovery checks](validation/preference-bounds-api30-phone.json),
[24 storage checks](validation/storage-preference-bounds-api30-phone.json) and
[43 preference checks](validation/preferences-bounds-api30-phone.json) on API 30.
Recovery verifies visible native/accessibility text, unchanged malformed bytes,
a selected Clock launch and the existing configured widget binding. The same APK
passes legacy-field migration and normal favorite add/move/replace/remove flows.
[Source and binary identity](validation/preference-bounds-build.json) identify
this candidate. Other malformed identity/area combinations are native tests,
not additional Android runs.

Scoped correctness and design reviews found no remaining production defect.
They strengthened the notice visibility assertion and independent cleanup steps.
Tests caught 19 deliberate removals of validation checks and three narrower variants after
adding nonnumeric/overflow area, multibyte-component and nonadjacent-duplicate
fixtures. These were scoped reviews; the final independent source reviews are recorded below.

An APK-only usability review is still outstanding. Neither screenshots nor
repository reviews substitute for Q11.

## All-day calendar dates

The platform adapter reads the provider's all-day flag and converts its UTC
dates to local midnight bounds. Rust selects and expires events using those
bounds, including 23-hour and 25-hour days. Original provider timestamps remain
the identity used to validate a selected event and populate its external intent.
The header shows the date and “All day”, without a time of day. This follows the
[Android calendar contract](https://developer.android.com/identity/providers/calendar-provider#events).

The wider UTC query initially admitted expired history before the existing
512-entry bound. Provider controls reproduced this with 513 expired timed rows
and separately with 513 expired all-day rows. The final query excludes expired
rows using the appropriate timed or date window before forming the bounded
snapshot. The full suite now passes both crowded-history controls, the UTC+14
31-day horizon, UTC+14/UTC−10 dates and local-midnight expiry across both daylight
saving transitions. System clock and timezone are restored and checked.

The all-day tests intercept external intents to verify their event IDs and
original begin/end timestamps. The separate timed-event suite opens the actual
calendar app and checks permission denial, event deletion, opt-out and expiry.
[Binary/source identity](validation/calendar-dates-build.json) ties all 48 Android
checks to the same APK. These are API 30 phone results; the updated behavior has
not yet been rechecked on the other compatibility profiles.

Both native calendar regressions failed on the original code and pass after the
fix. Original-runtime and twelve targeted native mutation controls fail as
expected. Independent reviews found the expired-history query issue and an
installed-test-APK identity gap; both are fixed. A fresh correctness reviewer
accepted the delta. The profile-choice follow-up below leaves two whole-product findings open.

## Profile identity in choices

Work apps now use a leading “Work · ” marker in results, favorites, app menus,
pin slots, replacement choices and hidden-app choices. The prefix stays visible
when a narrow favorite truncates its label. Personal app labels remain unchanged.
Unavailable favorites retain display-only profile metadata and stay disabled;
they receive no launch identity until their app becomes available again.

The original APK failed the managed-profile app-menu title assertion. The fixed
APK passes [21 choice checks](validation/profile-choices-api30-phone.json) and
[14 lifecycle checks](validation/profile-lifecycle-choices-api30-phone.json) on
the same API 30 phone. Duplicate personal/work names exercise visible text,
accessibility descriptions, exact launched users, replacement persistence,
hide/restore isolation and paused-profile recovery. Dialog assertions require
visible text in the focused window. Both isolated test profiles were removed
and their cleanup verified. [Source and binary identity](validation/profile-choices-build.json)
ties these runs to the candidate. Accessibility-tree assertions do not measure
spoken TalkBack output. Other compatibility profiles have not been rerun.

Independent correctness and design reviews accepted the production change.
Review strengthened dialog visibility checks and the expected check inventory.
Four native mutation controls failed as expected; a fifth exposed a single-serial
fixture gap, then failed after the fixture covered serials 0, 7 and 42. No Android
mutants were run. A fresh correctness review accepted the strengthened delta.
At this stage, rotation restoration and managed-profile widget configuration remained open; the widget follow-up below resolves the latter.

## Managed-profile widget configuration

An allowed widget from a real isolated managed profile was bound to the personal
host, but the original APK opened its configuration Activity in personal user 0.
The adapter now uses [AppWidgetHost's configuration API](https://developer.android.com/reference/android/appwidget/AppWidgetHost#startAppWidgetConfigureActivityForResult(android.app.Activity,int,int,int,android.os.Bundle)),
which routes through the bound provider. Existing Rust configuration, cancellation
and persistence transitions are unchanged.

The [seven managed-provider checks](validation/widgets-managed-api30-phone.json)
verify the provider's actual resumed user, cancellation cleanup, exact committed
widget ID, visible saved RemoteViews and removal. A test-only profile owner allows
the provider package. These cases bind the real provider and inject the picker
result to isolate configuration; they do not exercise the work-profile picker UI.
The separate [eleven personal-widget checks](validation/widgets-managed-personal-api30-phone.json)
exercise the system picker, configuration, resize/reorder, removal and fresh-process
restoration on the [same APK and test APK](validation/widgets-managed-build.json).
The isolated managed profile was removed and cleanup verified. These are API 30
phone results; other compatibility profiles have not been rerun.

Scoped correctness, security and design reviews accepted the host API change.
Test review verified that the original-runtime control fails in the wrong user.
It also strengthened rendering checks to require exact visible text in the active
accessibility window, native visibility and clipped bounds within the host. A
Save-specific RemoteViews marker distinguishes configuration from the provider's
initial update. An added window-focus condition rejected visible content during
a transition and was replaced by the active-window assertion. Fresh correctness
reviews accepted the assertion changes. No additional Android mutants were run.
The configuration follow-up below resolves the remaining rotation/input finding.
Two additional whole-product source findings were opened at that stage; their resolution is tracked below.

## Configuration restoration

Actual rotation kept the ink's displayed letter but removed its correction
choices; accepted speech results reverted to Home suggestions. A same-process
Activity recreation token now lets the Rust engine retain its complete input
state. Accepted speech retains only matched app identities, in order. Rendering
resolves those identities against the current catalog and hidden-app preferences.
A fresh initialization or a different state path clears this transient state.
Audio and raw speech hypotheses are not persisted. Active recording is canceled
and late results remain rejected.

The [20 configuration checks](validation/configuration-api30-phone.json) cover
actual landscape and dark-mode recreation, injected touchscreen ink, visible
results/corrections, a selected correction, an exact Settings launch, saved-state
privacy, a force-stopped cold process with unchanged preference bytes, and an
active emulator AudioRecord interrupted by rotation. Speech-result restoration
uses injected decoder hypotheses; its recording case uses an isolated silent
monitor source. The separate [20 speech regressions](validation/speech-configuration-api30-phone.json)
exercise synthesized microphone audio, offline decoding, exact selection and
permission denial. [31 Home checks](validation/home-configuration-api30-phone.json)
and [124 recorded-handwriting checks](validation/handwriting-configuration-api30-phone.json)
also pass on the [same application and test APKs](validation/configuration-build.json).
These 195 Android checks are API 30 phone evidence; other compatibility profiles
have not been rerun.

All 88 Rust tests, formatting and warnings-denied Clippy pass. The three initial
native configuration regressions failed before the fix. Five mutation controls
were caught immediately; three exposed gaps for same-component profile identity,
typed input replacing speech, and changed-path retention. Added fixtures now
catch all eight. The configuration tests have their own small test module. Scoped
correctness/design reviews and a fresh delta review found no remaining defect
in this fix. Six phone captures received an independent image-only sanity check
and subsequent inspection; this did not approve the whole-product design gate.

## Latest independent source reviews

Two fresh reviewers independently examined the configuration candidate's Rust
logic, Android adapters and relevant tests/workflows, without reading each other's
report. Neither found another defect in configuration retention. Each reported
one additional source-level issue. Subsequent reproduction status is tracked below:

| Source finding | Current status |
| --- | --- |
| An oversized contact refresh is rejected at the JNI request-size boundary before clearing the old contact snapshot; the adapter ignores that failure and can continue with an old action | Fixed: the API 30 provider reproducer and recovery regression pass; see the contact-refresh follow-up below. |
| Process death while an external widget configuration Activity is open loses the pending Rust transaction; startup reconciliation can delete its binding before the result is processed | Fixed: actual stopped-process Save/Cancel and saved picker restoration pass; see the pending-widget follow-up below. |

The later calendar transport finding is resolved below. The source/binary record
above identifies the reviewed candidate; APK-only usability remains a separate gate.


## Rejected contact refresh

A real API 30 provider snapshot of 1,210,821 bytes exceeded the JNI request limit
after a selected synthetic contact had been deleted. The unchanged application
kept that contact searchable and produced its old dial intent. The synchronized
test intercepted the intent; no call was placed. The adapter now sends a bounded
empty-contact error snapshot when transport rejects a refresh. Rust clears the
ephemeral cache, rejects both phone actions and supplies recovery text while
preserving the explicit contact opt-in.

[Ten boundary checks](validation/contacts-boundary-api30-phone.json) and
[ten contact regressions](validation/contacts-boundary-regression-api30-phone.json)
pass on the [same application and test APKs](validation/contacts-boundary-build.json).
They cover actual provider deletion and oversized refresh, no stale dial intent,
visible recovery guidance, consent retention, a valid replacement number,
non-persistence and continued app search. The separate contact regression opens
the system dialer and message composer without placing a call or sending a message,
and exercises permission revocation. Synthetic boundary fixtures are deleted from
their own account; independent cleanup is required before the run is marked complete.
The boundary-specific Android action is Call; Rust also tests Message rejection.

All 89 Rust tests, formatting and warnings-denied Clippy pass. Independent
correctness and design reviews accepted the small contact-specific fallback.
Four native mutation controls fail as expected. Review strengthened exact visible
error text and prevented cleanup failures from leaving a completed evidence record.
A fresh delta review accepted those changes and the final navigation correction.
This is API 30 phone evidence at 720×1280 and 320 dpi. Other emulator profiles
have not been rerun, and no real-phone test was performed. Pending-widget restoration is covered by the follow-up below.


## Pending widget across process death

The unchanged application lost an in-progress configuration when its background
process was killed: Android recreated Home, but startup cleanup deleted the
pending widget binding and Save reported that the result was no longer current.
The new adapter transfers the pending ID and stage through Android saved instance
state. Rust validates ownership, capacity and absence from confirmed preferences
before binding cleanup. A newer live transaction takes precedence. Only the
existing accepted-result path writes a widget preference.

[28 pending-transaction checks](validation/widgets-pending-api30-phone.json),
[11 personal-widget regressions](validation/widgets-pending-personal-api30-phone.json),
[seven managed configuration checks](validation/widgets-pending-managed-api30-phone.json)
and [20 configuration regressions](validation/configuration-widgets-api30-phone.json)
pass on the [same application and test APKs](validation/widgets-pending-build.json).
The pending cases retain the exact binding through Save, discard it on Cancel,
render the provider's saved RemoteViews, and verify removal. Every killed launcher
is stopped with a framework-saved Bundle; each result returns to a different PID.
The picker case opens an opaque fixture over the system picker before killing
Home, then returns through Back and completes the original picker result chain.

The direct-kill variant with only the translucent API 30 picker visible did not
restore: Home was still visible/paused without saved state, and Android removed
its ActivityRecord. This observed case remains outside the fix. No low-memory
pressure or real-phone test is claimed. The 66 checks are API 30 phone evidence
at 720×1280 and 320 dpi; other compatibility profiles have not been rerun.

All 94 Rust tests, formatting and warnings-denied Clippy pass. Independent
correctness/design reviews accepted the restoration. Mutation review caught nine
controls, then two stricter-boundary controls after adding positive acceptance
at 1,024 owned IDs and seven confirmed widgets. A fresh delta review accepted
the lifecycle guards, asynchronous removal wait and explicit coverage limit.

Two further independent whole-product source reviews examined the candidate's
Rust logic, JNI boundary, Android adapters, tests and release workflows. Both
reported the same additional P2 finding: CalendarAccess can send a snapshot over
the JNI request limit; rejection occurs before clearing the cached Rust events,
and an already-running header click can continue to authorize its captured old
event. The real-provider reproduction and correction below close that finding.
Neither review found another concrete defect within its stated coverage.


## Rejected calendar refresh and final source review

The [unchanged APK control](validation/calendar-boundary-control-api30-phone.json)
issued an intent for a deleted event after a 1,090,554-byte provider snapshot
was rejected at the JNI boundary. The test used 32 provider rows and invoked the
visible previous-event header in the same UI callback as provider replacement,
keeping observer notifications queued. This reproduces an in-flight click whose
revalidation fails; the external intent was intercepted.

CalendarAccess now sends a small empty error snapshot when the transport response
lacks the calendar result. Existing Rust state transitions clear the cached
events, preserve consent and return recovery guidance. The original click then
fails authorization. A subsequent valid snapshot restores the header normally.

[Eleven boundary checks](validation/calendar-boundary-api30-phone.json),
[40 date/provider checks](validation/calendar-boundary-dates-api30-phone.json) and
[eight timed-event regressions](validation/calendar-boundary-timed-api30-phone.json)
pass on the [same application and test APKs](validation/calendar-boundary-build.json).
They verify rejected stale actions, no old intent, visible recovery, retained
consent, valid refresh, ephemeral content and continued app search. The date
suite covers UTC+14, UTC−10, 23/25-hour days, the query horizon and expired rows;
the timed suite opens the external calendar and exercises denial, expiry,
deletion and opt-out. Fixture cleanup and installed APK readback are verified.
These 59 checks cover API 30 at 720×1280 and 320 dpi. Other compatibility profiles
have not been rerun for this correction, and no real phone was tested.

All 95 Rust tests, formatting and warnings-denied Clippy pass. Four native fault
controls fail as expected. A fresh delta review accepted smaller per-row provider
writes after an initial fixture hit Binder's transaction buffer limit; both old
and fixed APKs were then rerun with identical final inputs.

Two fresh independent source reviewers ([review A and closure](reviews/source-a.md),
[review B and closure](reviews/source-b.md)) inspected Rust search/ranking, state and
storage, provider and speech boundaries, Android lifecycle/profile/widget
adapters, tests, CI and release policy. Each independently found the calendar
fault and no other concrete defect in that coverage. Each then inspected the
fix and matched old/new Android records, closing that sole finding. Home layout
construction was sampled in one review; neither reviewer performed APK usability,
visual design, model-accuracy or performance evaluation. Their source review
and evidence-based closure complete Q12 for this snapshot. The source digests in
the build records identify the reviewed runtime, including the pending-widget
correction. P06 and Q11 remain open.

## Published-candidate speech deadline correction

The first independent APK/README/emulator reviewer used signed v0.1.0-rc.2 and completed typed launch, browsing, handwriting correction/erase, favorites, denial recovery and home-role switching. Three synthetic speech attempts returned timeout, no match and timeout. Default-home setup also required searching below optional settings. The speech route had not explicitly enabled the emulator microphone bridge, so those attempts do not isolate recognition accuracy. The review remains a failed main-task review; the correction is published in [v0.1.0-rc.3](https://github.com/bddap-bot/inkthrum/releases/tag/v0.1.0-rc.3), and a fresh reviewer is required.

The timeout defect is independently reproduced by a Android instrumentation control using the old APK: twelve seconds recording plus four seconds waiting for the decoder cancels the old session. The corrected development APK (not yet published at this validation step) separates the fifteen-second recording cap from a thirty-second decode budget. Reaching the recording cap stops capture and starts decoding; cancellation removes both callbacks. Rust supplies both policy durations. Default-home setup now appears first in settings.

Two independent source reviews found no correctness or ownership issue. A mutation review inspected the same-test old/changed APK control: the old app fails the intended assertion and the correction passes all seven checks. It noted that this targeted suite does not prove every exact deadline boundary or touch path; the existing twenty-case virtual-audio and speech lifecycle suite also passes. [Device identities, seven deadline checks and twenty speech checks](validation/speech-deadlines-api30-phone.json). Formatting, warnings-denied Clippy, all 95 Rust tests and Java compilation pass. Real-phone speech remains untested.

## Large-text clock correction

The 200% text-size check reproduced clipping of a two-digit hour beside Settings. Removing the clock's forced single-line constraint lets it wrap without shrinking. The regression sets both clock formats to the literal `10:59 PM`, waits for layout, and inspects actual text bounds plus remaining app-result space.

In the API30 phone-portrait control, the same test APK fails only the clock-text assertion against the speech-corrected build `dc8dc81`. The corrected API30 app passes 73 phone-portrait, 69 phone-landscape, 73 tablet-portrait and 73 tablet-landscape assertions. Two independent source reviews found no blocking issue; the mutation reviewer verified the same-test old/new control and identified untested live formatting and locale coverage. [Matched control, corrected profiles, APK and source identities](validation/clock-wrap-api30.json).

## Recording past the button release

An independent source review of the 300 ms capture tail found two defects before
landing: stalled audio input could keep the microphone open until the 30-second
decode timeout, and a read error during the tail discarded speech already
captured. A main-thread deadline now stops the recorder 600 ms after release, and
a read that ends after release decodes what was recorded. The stall itself has no
automated test. [Before and after](validation/speech-release-tail-api30.json).

## Screen-edge swipes

An independent source review of the rc.5 corrections found five defects, fixed
before landing: the edge test ignored a side navigation bar's offset; cancelling
sideways drags early could stop a list scroll; a second finger could trigger an
edge swipe; a second pen stroke starting in the margin could lose the letter; and
"duo duo" ranked Duo above Duo Duo. The navigation-bar offset, second-finger and
second-stroke cases have no automated test. A second review, of the edges reserved
from gesture navigation, found that search results also reserved them and so lost
the Back gesture, and that a second finger could still finish an edge swipe. Both
are fixed; the first was reproduced and rechecked on Android 17 by an
[input script](validation/rc5-touch-suites.json), the second has no test.

A third review, of sideways drags over a list, found that the correction could
stop a diagonal scroll's fling and still opened the row when the finger returned
to where it started. A drag now counts as sideways from the moment it moves that
way until the list scrolls or the touch ends.

A fourth review, of the rc.6 corrections (edge swipes at any height, lists that
open at their top, speech header), found no defect. It asked for one check of
gesture navigation while another app is the default home, which is in the
[rc.6 record](validation/rc6-touch-suites.json).

## Letters that start outside the list

An independent source review of the rc.7 corrections found that a stroke dropped by
a second finger or by Hold to talk could start again, that ink outside the list was
not drawn, and then that the first repair for that let page sections overlap. All
are fixed: one flag drops the rest of such a touch, and the page itself draws the
ink. The second-finger case has a test. The Hold to talk case and the wallpaper
layout do not.
