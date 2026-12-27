# Feature checklist and release acceptance

Status: implementation in progress. Every unchecked box is an unmet release
requirement. Rust unit tests alone do not close a feature. The UI evidence column
must link an automated API 30 phone case for feature completion; Q07 retains the full API and screen-size matrix before release.
No first release is approved yet.

## Delivery decision

Decision: Implement feature breadth first, including push-to-talk early, with Rust tests and automated API 30 phone evidence for H01–H03, H05–H21 and P01–P05; then complete robustness and the full matrix, performance and accessibility, whole-product reviews, and release. During feature, robustness and performance work use at most one screenshot sanity review per increment, defer nontrivial visual findings to the whole-product review, and cap that final visual loop at five fresh reviews — complete functionality before repeated presentation polish.

Decision: Prefer bundled on-device speech decoding with an APK under about 60 MB; if that cannot be met on API 30, permit the system recognizer in offline-preferred mode there only with an exact README disclosure of when audio may leave the phone — preserve usable speech on the minimum API.

Decision: Show app icons beside names; accept handwriting directly over the home list with automatic incremental results and a leftward erase gesture; replace the button block with compact navigation and one hold-to-talk control; show time and date instead of branding, keep home-role setup in onboarding/settings, and make typing secondary. Judge captures at phone size and obtain a fresh visual comparison with established launcher designs before release — the preview lacks the required handwriting-first interaction and visual polish.

Decision: Inspect each pushed commit's CI run with `gh run view`, fix failures, and confirm a successful run before reporting delivery — keeps the default branch buildable and verifies each delivered change in CI.

Decision: Compare H03 visible retrieval after one, two and three letters with true-letter input on the same held-out writers and catalog, allowing at most three percentage points of loss at each length and requiring at least 97% after three — a fixed 80% one-letter floor exceeds the six-row ceiling for a catalog of more than 200 names.

Decision: Measure a stock-list reference on the same emulator before judging Q09; if both miss similarly, try host GPU rendering, or accept app timing no worse than the reference with raw traces and a README comparison explicitly stating that real-phone frame timing was not measured — software rendering can limit the measurement.

## Research scope and sources

The comparison baseline is the last archived public release, 1.3.8-Beta, uploaded
in April 2016. The [archived publisher listing][S1] establishes handwriting,
contextual suggestions, app/contact/web launching, and standard Android widgets.
It is a mirror of publisher-supplied text, not a live official store page.
The [design studio's project account][S2] corroborates adaptive suggestions and
phone/tablet design; it is not an exhaustive behavioral specification.

Contemporary observations fill gaps: [widget update][S3], [hands-on description][S4],
[tablet review][S5], [gesture review][S6], [update notes][S7],
[long-press update][S8], [localization report][S9], and [settings review][S10].
The settings review identifies hiding, dock editing, search preferences and usage
insights. These remain requirements pending final-version verification.

Earlier articles disagree about widget availability and dock customization.
The later widget update supersedes the initial lack of widget support. Early
fixed-dock behavior is not the target. Reports disagree about swipe direction;
use a discoverable left widget pane and right app pane, with visible alternatives.
Weather/media/header details and localization need final-version confirmation.
The original APK has not been inspected. This is a sourced inventory, not a claim
that every final-version detail has already been recovered. Do not copy original
code, assets, icons or branding. Sources are behavioral references only.

## Historical behavior

Each feature requires Rust logic tests and automated UI coverage on the API 30 phone before its box can be checked. Q07 requires every feature on both sizes and both supported API extremes before release.

- [x] H01 Adaptive home list. Done when six relevant apps/actions appear, successful launches change predictions, and ordering remains stable while touched. Sources S1, S5. Evidence: [20-case API30 feature record](validation/breadth-api30-phone.json), including native held-pointer ordering and settled/canceled ink. Current refresh regression: [22 API30 breadth checks](validation/matrix-api30-phone.json), including actual package installation while an empty editor retains focus.
- [x] H02 Time and contextual learning. Done when time-of-day and opt-in location context alter predictions predictably, with useful results when location is denied. Sources S1, S9. Evidence: [14 API30 phone context checks](validation/context-api30-phone.json), including actual launches, system time, opt-in areas and permission revocation.
- [ ] H03 Handwritten letters. Done when independent recorded uppercase/lowercase strokes find matching apps, taps do not become letters, and uncertain input is correctable. Held-out writers, never used for fitting or tuning, must achieve at least 92% top-one and 98% top-three over 26 case-insensitive letter classes. Over at least 200 real-looking app names, held-out strokes must put the intended app in the visible list after one, two and three letters within three percentage points of the same run using true letters, and after three letters at least 97%. Report recognized and true-letter runs side by side. Record writer splits, counts and results in the repository; name a permitted dataset licence. If any floor fails, record its number and confusion table and leave this box open. Sources S1, S7. Evidence: [held-out results and confusion table](HANDWRITING.md); all accuracy and visible-retrieval floors remain unmet. [124 API30 replay checks](validation/handwriting-api30-phone.json) do not close this box.
- [x] H04 Incremental handwriting query. Done when sequential letters narrow results and a leftward erase gesture removes the last character without opening another page. Sources S5, S6. Evidence: synthetic L → LI → L → empty on [API30 phone](validation/home-api30-phone.json), [API30 tablet](validation/home-api30-tablet.json), [API37 phone](validation/home-api37-phone.json) and [API37 tablet](validation/home-api37-tablet.json). Independent-writer accuracy remains H03. Current input-path regression: [31 API30 phone cases](validation/home-features-api30-phone.json). Current refresh-gate regression: [31 API30 checks](validation/home-breadth-api30-phone.json).
- [x] H05 App launch. Done when tapping a result launches its exact activity/profile and only a successful launch trains ranking. Source S1. Evidence: [API30 exact component and rejected-profile launch cases](validation/breadth-api30-phone.json); managed-profile lifecycle remains Q03.
- [x] H06 Contact actions. Done when opted-in contacts can be searched and selected for call/message through system confirmation; revoked permission removes contact data. Sources S1, S4. Evidence: [10 API30 contact checks](validation/contacts-api30-phone.json), including system dialer/composer, opt-in and revoked data.
- [x] H07 Web results and website actions. Done when an explicit web action opens the chosen browser, web suggestions can be disabled, and network behavior is explained. Sources S1, S5. Evidence: [43-case API30 phone preferences and navigation suite](validation/features-api30-phone.json).
- [x] H08 Alphabetical app drawer. Done when all available activities are accessible by alphabet, scroll, visible button and edge navigation. Source S5. Evidence: [43-case API30 phone preferences and navigation suite](validation/features-api30-phone.json).
- [x] H09 Favorites dock. Done when four selected favorites can be added, reordered, replaced and removed without changing learned suggestions. Source S4. Evidence: [43-case API30 phone preferences and navigation suite](validation/features-api30-phone.json).
- [x] H10 Hidden suggestions. Done when a hidden item disappears from home/search, remains recoverable, and survives restart. Source S8. Evidence: [43-case API30 phone preferences and navigation suite](validation/features-api30-phone.json).
- [x] H11 App management. Done when long press offers app information and system-confirmed uninstall, and cancellation keeps the app usable. Source S8. Evidence: [43-case API30 phone preferences and navigation suite](validation/features-api30-phone.json).
- [x] H12 Widget page. Done when a standard widget can be added, configured, resized, moved and removed, surviving process death. Source S3. Evidence: [11 API30 phone widget cases](validation/widgets-api30-phone.json), including native binding/configuration, resize/reorder and fresh-process restoration.
- [x] H13 Clock and date. Done when time/date update, respect system format and open the appropriate clock/calendar action. Sources S4, S6. Evidence: [native header destination cases](validation/breadth-api30-phone.json) and [three system format/midnight checks](validation/clock-api30-phone.json).
- [x] H14 Upcoming calendar event. Done when authorized events display and open, update across date changes, and permission denial is explained. Source S6. Evidence: [8 API30 calendar checks](validation/calendar-api30-phone.json), using the Etar event handler because the image calendar crashes when opening events.
- [x] H15 Weather header. Done when location consent, refresh/offline behavior, temperature units and a clear unavailable state are tested. Source S4; final-version behavior unconfirmed. Evidence: [26 API30 weather checks](validation/weather-api30-phone.json), including live Open-Meteo HTTPS, consent, denial/revocation, offline, units, cancellation and restart. Ordered callback regression: [28 current API30 weather checks](validation/matrix-api30-phone.json), including stale registration rejection and automatic network loss.
- [x] H16 Media header. Done when an active playback session exposes working transport controls and disappears safely when playback ends. Source S4; final-version behavior unconfirmed. Evidence: [10 API30 silent MediaSession cases](validation/media-api30-phone.json), including real transport callbacks and session release.
- [x] H17 Settings and learning controls. Done when search-provider selection, usage insight, learning reset and default-home settings are reachable and persisted. Source S10; exact reset behavior needs confirmation. Evidence: [43-case API30 phone preferences and navigation suite](validation/features-api30-phone.json).
- [x] H18 Wallpaper and appearance. Done when system wallpaper, icon choice and light/dark contrast work without copying historical art. Source S7 for icon choice; wallpaper behavior needs confirmation. Evidence: [14 API30 native appearance cases](validation/appearance-api30-phone.json), including system wallpaper chooser, actual icon style, restart and light/dark contrast.
- [x] H19 Onboarding and home role. Done when a skippable input tutorial and system home-role chooser work; Home reliably returns here and changing launchers remains possible. Release requirement; historical tutorial verification pending. Evidence: [43-case API30 phone preferences and navigation suite](validation/features-api30-phone.json).
- [x] H20 International names and input. Done when accent/case folding, non-Latin labels, supported handwriting alphabets and pinyin behavior have documented coverage and explicit limitations. Source S9. Evidence: [visible API30 Unicode/pinyin cases](validation/breadth-api30-phone.json) and [documented alphabet/pronunciation limits](../README.md). Independent-writer accuracy remains H03.
- [x] H21 Final-version audit. Done when unresolved historical details above are checked against primary archival material or a permitted isolated observation, with conflicts and uncertainty recorded. Evidence: [primary-source comparison and explicit unknowns](HISTORICAL-AUDIT.md), with a [retrieval record](validation/historical-source-audit.json). No final binary observation or complete historical equivalence is claimed.

## Additional product requirements

- [x] P01 Hold-to-talk. Done when press begins recording, release stops it, and real synthesized/recorded speech in an emulator yields selectable installed-app candidates. Evidence: [20-case API30 phone speech suite](validation/speech-api30-phone.json). Current-APK regression: [20 cases](validation/speech-features-api30-phone.json). Current vocabulary/refresh-gate build: [20 API30 checks](validation/speech-breadth-api30-phone.json).
- [x] P02 Offline speech. Done when airplane-mode recognition succeeds on API 30 using a tested bundled on-device decoder within about 60 MB APK size; alternatively, if that limit cannot be met, API 30 system recognition prefers offline and the README states exactly when audio may leave the phone. Q07 covers the maximum API before release. Evidence: [20-case API30 phone speech suite](validation/speech-api30-phone.json). Current-APK regression: [20 cases](validation/speech-features-api30-phone.json). Current vocabulary/refresh-gate build: [20 API30 checks](validation/speech-breadth-api30-phone.json).
- [x] P03 Fuzzy speech matching. Done when misheard names and multiple hypotheses rank the intended app, with no automatic launch and a clear no-match result. Evidence: [20-case API30 phone speech suite](validation/speech-api30-phone.json). Current-APK regression: [20 cases](validation/speech-features-api30-phone.json). Current vocabulary/refresh-gate build: [20 API30 checks](validation/speech-breadth-api30-phone.json).
- [x] P04 Speech lifecycle. Done when denial, permanent denial, cancellation, interruptions, timeout and stale callbacks cannot leave recording active or publish stale results. Evidence: [20-case API30 phone speech suite](validation/speech-api30-phone.json). Current-APK regression: [20 cases](validation/speech-features-api30-phone.json). Current vocabulary/refresh-gate build: [20 API30 checks](validation/speech-breadth-api30-phone.json).
- [x] P05 Rust ownership. Done when ranking, prediction, handwriting, search, storage and voice matching execute in Rust; every Android bridge responsibility is justified in AGENTS.md. Evidence: [runtime ownership audit](RUST-OWNERSHIP.md), [API30 feature evidence](validation/breadth-api30-phone.json) and [current held-speech checks](validation/speech-breadth-api30-phone.json).
- [ ] P06 Original accessible design. Done when fresh visual review accepts coherent phone/tablet layouts, native TalkBack actions, focus order, contrast, large text and minimum touch targets.
- [ ] P07 No-cost distribution. Done when the public repository carries both licenses, human install instructions, screenshots and a downloadable APK without an account, paid API or store registration.
- [ ] P08 Naming. Done when repository availability and exact-name product searches find no conflict and the original name is documented; this is not a legal trademark clearance.

## Resilience, performance and delivery

- [x] Q01 Empty and large catalogs. Done when no results and at least 800 installed launchable entries pass Android UI tests without crashes or inaccessible rows. Evidence: [12 API30 large-catalog checks](validation/catalog-large-api30-phone.json): 800 distinct installed launcher entries, every native row visible with an accessible click action and 48dp target, native scrolling, empty results and three exact drawer launches.
- [x] Q02 Catalog changes. Done when installing, removing, disabling and replacing an app while open updates results and stale selections fail gracefully. Evidence: [12 API30 package-lifecycle checks](validation/catalog-changes-api30-phone.json): visible install/disable/enable/replace/remove updates and rejected stale selections without learning.
- [x] Q03 Work profiles. Done when work apps launch in the correct profile, badges distinguish duplicates, and locked/paused/removed profiles update live. Evidence: [14 API30 managed-profile checks](validation/profiles-api30-phone.json), with native displayed badges, exact resumed user, live pause/resume, stopped/not-unlocked, restart and removal; isolated profile cleanup verified.
- [x] Q04 Lifecycle. Done when rotation, dark mode, process death, restore, default-home selection and Home-button behavior pass emulator tests. Evidence: [31 current API30 Home checks](validation/home-profiles-api30-phone.json), including preserved query/result on rotation, dark mode, force-stop/relaunch, system default-home selection and real Home-button return from external apps. The unchanged system chooser flow is recorded under H19.
- [x] Q05 Permissions. Done when microphone, contacts, calendar and location denial/revocation each yield a clear prompt and useful remaining functionality. Evidence: [18 API30 denial/revocation checks](validation/permissions-api30-phone.json), with visible native/accessibility notices, explicit provider opt-ins, external revocation, a real Clock launch after every denial/revocation and verified cleanup.
- [x] Q06 Storage. Done when interrupted writes, corrupt state and schema upgrades preserve recoverable data and favorites/learning survive process death. Evidence: [24 API30 checks](validation/storage-api30-phone.json): interrupted/failed replacement, corrupt/future byte preservation, legacy-field defaults, complete seeded learning/favorite persistence and cleanup readback.
- [x] Q07 Compatibility matrix. Done when every H/P feature has automated UI evidence at two screen sizes on API 30 and the newest supported stable API, with exact SDK/image revisions recorded. Evidence: 352 checks each on [API30 phone](validation/matrix-api30-phone.json), [API30 tablet](validation/matrix-api30-tablet.json), [API37.2 phone](validation/matrix-api37-phone.json) and [API37.2 tablet](validation/matrix-api37-tablet.json), all on one APK. Exact image revisions and scope are in the [matrix summary](VALIDATION.md#current-compatibility-matrix). H03 accuracy and P06 visual/accessibility approval remain separate unmet gates.
- [x] Q08 Startup. Done when at least ten force-stop cold starts report time to interactive, median and p95, with device profile and measurement procedure in README. Evidence: [ten distinct process-cold launches and actual drawer responses](validation/startup-api30-phone.json), 2,176.3 ms median / 2,569.0 ms p95 verified interactive upper bound; [procedure and limits](../README.md#validation-status).
- [ ] Q09 Frame timing. Done when scroll and letter-drawing traces report frame count, p50/p95/p99 and frames missing the 16.67 ms deadline; the 60 Hz main-flow target is zero misses on the documented mid-range profile. If a stock-list reference misses similarly on the same emulator, try host GPU rendering; if unavailable, app frame times no worse than the reference satisfy the emulator gate, with traces, comparison and an explicit real-phone limitation in README. Evidence: [current three-flow comparison and host-rendering attempt](validation/frames-api30-comparison.json). Stock-list p95 is 90.22 ms, app scroll 204.95 ms and drawing 181.87 ms; the relative criterion also fails. Real-phone frame timing was not measured; this box remains open.
- [x] Q10 Memory. Done when idle PSS is measured after a defined settling interval on the same emulator profile, with raw output and README numbers. Evidence: [current API30 phone measurement and raw memory output](validation/breadth-memory.json), after ten seconds idle; [README numbers](https://github.com/bddap-bot/inkthrum#validation-status). No phone-memory or frame-time target claim.
- [ ] Q11 Independent usability review. Done when a fresh reviewer given only APK, README and emulator completes main tasks with no unresolved fault; each fix is checked by a new reviewer.
- [ ] Q12 Code quality and reviews. Done when formatting, warnings-denied clippy and meaningful Rust tests pass, unused code is removed, modules remain small, and two independent reviews have no unresolved findings.
- [x] Q13 Push CI. Done when every push builds the Rust library and Android APK and runs formatting, lint and tests successfully. Evidence: [successful CI run](https://github.com/bddap-bot/inkthrum/actions/runs/52052046203).
- [ ] Q14 Signed tag release. Done when a tag builds a signed APK in CI, verifies its signature, publishes it automatically, and the release URL/size are documented. The key is stored only in CI secrets with a private offline backup; it is never committed or logged.
- [ ] Q15 Evidence package. Done when four reviewed screenshots and a main-flow demo under 50 MB exist, every checklist item links its proof, and real-phone limitations are explicit.
- [ ] Q16 Scope accounting. Done when all cuts have names and reasons, all remaining work is listed, and no incomplete feature is represented as released.

[S1]: https://www.apkmirror.com/apk/nokia-apps-distribution-llc/z-launcher/z-launcher-1-3-8-beta-android-apk-download/
[S2]: https://moreair.co/case-study/z-launcher-app
[S3]: https://www.androidpure.com/z-launcher-gets-support-for-widgets/
[S4]: https://techbuzzireland.com/2014/11/19/enhance-your-android-experience-with-z-launcher-beta-from-nokia-android-homescreen-by-tiwaash/
[S5]: https://www.gsmarena.com/nokia_n1-review-1267p4.php
[S6]: https://nerdschalk.com/z-launcher-nokias-take-android-launchers/
[S7]: https://nokiapoweruser.com/nokia-z-launcher-update-brings-new-default-icons-ui-improvements-more-now-available-in-india-from-playstore/
[S8]: https://www.takesontech.com/nokias-z-launcher-android-gets-first-major-upgrade
[S9]: https://www.theregister.com/on-prem/2014/11/18/nokias-n1-fondleslabs-hidden-brilliance-the-z-launcher/1488530
[S10]: https://www.yahoo.com/news/z-launcher-nails-android-home-114314311.html
