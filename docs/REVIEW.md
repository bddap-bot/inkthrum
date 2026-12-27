# Whole-product review status

The release gates remain open. Two independent repository reviews examined
revision `f71ab0abf302f1d9a005c2a343730afa195fc309`; neither had access to the
other's report. Findings were initially source/control-flow observations, not
new Android UI evidence. The table separates reproduced fixes from open work.

| Finding | Status and evidence |
| --- | --- |
| Cold startup rejects an oversized installed label before loading preferences, then deletes native widget bindings from an empty default list | Reproduced on API 30 with a configured real widget and a 257-character label. Rust now loads preferences independently, requires authoritative state before reconciliation, and shortens oversized labels without discarding app identities. [Device regression](validation/widget-init-api30-phone.json). |
| Rotation reconstructs handwriting as typed text and loses speech-result presentation | Open: lifecycle reproduction and Rust-owned transient restoration required. |
| Failed writes during location/contact/calendar/media opt-out are not visibly reported | Reproduced on all four native controls. Each now shows the Rust failure before refresh can erase it. [32 Android checks](validation/opt-out-api30-phone.json) cover unchanged effective/committed consent on failure, visible explanation, retry and cold restart. |
| The first release workflow requires publication evidence before it can publish | Fixed policy: a quality-approved candidate may leave Q11, P07, Q14 and Q15 pending and is explicitly published as a prerelease. Final tags still require all 45 items. [Policy controls](RELEASE.md) exercise acceptance and rejection with a local publication stub; no release has been published. |
| All-day calendar events are treated as timed UTC instants | Open: provider tests in positive/negative offsets and date-boundary correction required. |
| Work-profile widget configuration uses the current profile's direct activity launch | Open: allowed managed-provider configuration test and framework host API correction required. |
| Favorites and app-choice dialogs omit profile identity for duplicate names | Open: native and TalkBack tests with personal/work counterparts required. |
| Loaded preference JSON validates widgets but not all favorite/identity bounds | Reproduced with five saved favorites and a configured real widget. Load/save now validate favorite uniqueness/count, app identity keys and area-map bounds. [11 Android recovery checks](validation/preference-bounds-api30-phone.json) preserve original bytes and the native binding while allowing a selected app launch. |

Four independent-review findings remain open. Failed opt-out writes deliberately
retain the prior choice and say so; this fix does not claim best-effort privacy
revocation when persistence fails. The person can retry after storage recovers.

The two native startup regressions cover rejected snapshots, unreadable saved
state, Unicode-safe label shortening and subsequent preference writes. They
supplement the configured-widget Android case; they do not replace it. The
[24-case Android storage suite](validation/storage-after-init-api30-phone.json)
also passes on the fixed APK, including interruption, failed replacement,
corruption, future schema, migration and restart. Both independent reviewers
accepted the scoped startup fix after matching source digests and reading the
12-case device evidence, including committed launch/widget storage readback. Q12 is
not approved while the other findings remain unresolved.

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
fixtures. These scoped reviews do not close Q12 while other findings remain.

An APK-only usability review is still outstanding. Neither screenshots nor
repository reviews substitute for Q11.
