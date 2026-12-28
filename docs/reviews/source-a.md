# Independent source review A

Candidate: landed base `8076c02eac3a2b4ca5d998236e5c15ee16179782` plus the pending-widget restoration changes present in the file hashes below. Read-only review; no other review reports consulted. No implementation changes and no emulator or independent test run performed.

## Finding: P2 — oversized calendar revalidation leaves an actionable stale snapshot

`android/src/dev/inkthrum/CalendarAccess.java:78` copies provider titles into JSON without bounding their size. The global transport guard at `bridge/src/lib.rs:848` rejects a request over 1 MiB before dispatching `Request::Calendar`, so the previous Rust event snapshot is preserved. Ordinary invalid calendar entries do clear the snapshot in `Events::replace`; the transport failure bypasses that protection.

This has an actionable path despite the error hiding the header: the header listener at `CalendarAccess.java:98` calls `sync(false)` and then unconditionally calls `calendar_action` for its previously captured event. Hiding the view or replacing its listener during `sync` does not stop the callback already executing. `bridge/src/lib.rs:436` and `core/src/calendar.rs:53` validate against the old snapshot and can return the old event if its cached end remains in the future. Consequently, a provider change discovered during a tap can still open an event that is no longer present in the current snapshot, after revalidation was rejected. The stale header cannot be tapped on subsequent normal UI frames once the failed sync has hidden it; that limits this finding to the in-flight click path.

Concrete trigger to exercise: first render a valid future event, then make the click-time provider query return an oversized aggregate (for example 512 rows with roughly 2.2 KiB titles), while the original event is absent or changed. Run the stored listener through its real Android click path. Assert that no event ACTION_VIEW intent is emitted and that the old Rust calendar_action is rejected after the failed refresh. A provider fixture must arrange the update/query timing; this review has not established a device reproduction. The aggregate size and early-return path are source evidence, not a claim of an observed Android failure. Fix only after that targeted reproduction, by invalidating the ephemeral snapshot through a small accepted request on transport failure and/or making action continuation conditional on successful revalidation.

## Coverage and limits

Read AGENTS.md, README.md and the feature contract. Inspected the Rust bridge request/state/persistence/provider paths; storage and preference validation; catalog ranking/search and handwriting query composition; contact, calendar, context, media, weather and voice state; widget transaction ownership and restore validation; native speech decoder ownership and JNI audio bounds. Inspected the Android provider, location, weather, profile, widget and speech adapters, settings dialogs, and HomeActivity lifecycle, refresh, input, launch and result paths. HomeActivity layout construction was sampled rather than exhaustively reviewed. Inspected manifest exposure/permissions and CI/release gate and publishing scripts.

The reviewed contact transport fallback clears the Rust contact snapshot on rejected refresh. Widget restoration validates host ownership and saved confirmed state before orphan reconciliation, and restores pending state in Rust. No additional concrete fault found in those changes. This is not proof of full correctness. No inference-model retraining/accuracy review, Android execution, performance measurement, design/usability review or signed-release verification was performed. H03, Q09, P06 and Q11/publication remain separate known gates, not newly reported source defects. Repository unit tests are not substituted for Android evidence.

## Candidate fingerprints

SHA-256 of inspected runtime and release-boundary files at report creation:

```text
df48aa014216a5f5312399d446957edfe7cc9650fc26e318ff19f3269d772487  bridge/src/lib.rs
e234ff25b1de7fd36804692be8b287cfb982281018f46072ae734f139530eb1e  bridge/src/decoder.rs
1a3902bba30a05d8047ac9b9f0ed58993a26fecd4cd4fca2453d05e3b51307d6  core/src/calendar.rs
6d80d4ad2b46e136e705155a9db5b5740c57938f86451ca63698dd633734d734  core/src/catalog.rs
81c613a8f3fb7c583937ca886c9b63986f634ae61f9bf4fd30d58a8a4f702ea0  core/src/contacts.rs
be1e383f7df52b397e3575448effaec3e1e99758a361dc71cc376710a927d040  core/src/context.rs
bd0fa0d026487e080126645a06f16beec0d5c739099376029642bd2167cffa94  core/src/input.rs
feb74df320765948ebc9e98777d2988c367de657e46085e79229e32edb3da7f2  core/src/media.rs
20fdc128f02f8a3c89208ef8895413cdf55982a111215cc144a89b2dc8ed33cd  core/src/preferences.rs
e3839d290e795cd2ae036f86e00d252dbfdf50de4d12faaf210e25472d009067  core/src/search.rs
fcb319d7e63a478a56f8e03cc779efc6cfb898298319b760f6c43bd8946b47ec  core/src/storage.rs
885eb31e93f0a81b9498f4f57d9a073095933027d4c2a4d0057bb018b9e47329  core/src/voice.rs
43458861a2285d95193d7553d48f6c57273de4e55fe2c46099b0f7c87c150406  core/src/weather.rs
1adb48eb0009c06e70506d270d4e650576e50bfdf2153ba10140fa3abb391e40  core/src/widgets.rs
95fec84af325b2fbeb31787795da05acc95ef612c3351bcf032965fe04b1bc9b  android/src/dev/inkthrum/CalendarAccess.java
43268847ecbb0ba4398a9102680a8055e301777c521ee6300536e85938e98996  android/src/dev/inkthrum/ContactAccess.java
960cff5480c3853d1f8ed78873aa2794473ca939eb72e5afe8ebca29e05676ee  android/src/dev/inkthrum/HomeActivity.java
836f3c635b585c0602172c183063965e5daddb51eb0db209e6918250d164850f  android/src/dev/inkthrum/LauncherSettings.java
5c4a85789c25d73395f6ab3ba79ddf3dc120f195423787da64490c98e0edd1a6  android/src/dev/inkthrum/LocationContext.java
ee43a5617d0c926a90df154b409bc318498534c3a7c82cf77004680c29974300  android/src/dev/inkthrum/MediaAccess.java
a390775ad1cea553a5a7e76109dda94c9e1e8d1e16f235dc94a356ba88c5f65c  android/src/dev/inkthrum/MediaListener.java
18ef0635d7c04005a9cdd4d0bf205331ae1826accd32168ccc40edeb62215319  android/src/dev/inkthrum/OfflineSpeech.java
0514029331aaa3f2e8331badbd13cf57479578f7e14a9eec64faac11066c3976  android/src/dev/inkthrum/ProfileAccess.java
06a72f6bac0cae00cc81c35d7ff81c3ac1a602889a91f81ae485de1e19014e98  android/src/dev/inkthrum/WeatherAccess.java
82199aeaaf5a3bb275d3d2be130ff0d5850c394c3bf5761c2c4749d0f82d92e5  android/src/dev/inkthrum/WidgetAccess.java
391f830ec953d641b9f589abbbd3213d7b0b3d13abf1e57e736933ed5a0ee397  android/AndroidManifest.xml
53f78a51ec8b60dff35b469ebc33f97c312fc67c7ca8d45929e47274e5a6286b  .github/workflows/checks.yml
3b1b3acecbdd504203b1180cc2e34f43b02a541b32d7dd87e958d89d741ac5d6  .github/workflows/release.yml
0ee839d9a4732ff8426d0d0aedf87a7c89045df61b05eb64606be9019d230c3f  scripts/check-release.py
356a33f89b0ccca765c0cc1b1c35f2f2706ccf2012c2594dcc174a3adec13eb1  scripts/publish-release.sh
```

## Closure after matched Android regression

The sole actionable finding from whole-product review A is now resolved on the reviewed candidate. This supersedes the pending-device condition above. I read both [old-control record](../validation/calendar-boundary-control-api30-phone.json) and [fixed boundary record](../validation/calendar-boundary-api30-phone.json) and checked their paired evidence; I did not execute the emulator myself.

The final fixture uses 32 titles of approximately 34 KiB each, avoiding a large individual Binder transaction while still producing the same over-limit calendar request path. Both runs record 32 rows and 1,090,554 request bytes, the same instrumentation APK SHA-256 `f917dd3826f133247a840852428a6ad65ea36d8e39268835f01af825f2e8b86e`, and the same harness SHA-256 `d9a0e8c0aeafbe218edda020ba7f5bbf0ad50c018ad07124ca61196d4d9c426f`.

Before: unchanged APK `8de72ee4ef3b04e211e4fd3bbe1320387fe8a3e6ae5a482a8b10e1d5aefbba11` passes all four trigger controls, then fails invalidation: old event 2098 remains authorized and its calendar URI is intercepted. After: APK `3f8dc475bc71c86d766bc5d0e5a1caddf1472fa65203e2c1f52ff664283c90c1` completes all 11 checks; the rejected action contains no event, `stale_intent` is `none`, and consent, visible guidance, valid refresh recovery, non-persistence and app search checks pass. Both runs verify fixture cleanup. The production diff remains the previously reviewed bounded error-snapshot fallback.

These records identify the actual installed APKs by byte hashes. Their `source_sha256` fields describe the worktree at harness execution, so the before-run source field is not interpreted as proof that the old APK contains the correction.

This closes my reported defect within the API 30 phone-emulator scope. Broader all-day/timed-calendar regression results are not graded by this addendum, and the source review is not a release approval or real-phone verification.

Record SHA-256s:

```text
58ec9e98557ad1a30fa33f092e7159f87e1ab543b552581208c8b19e4a8abafb  calendar-bounds-before-smaller/results.json
3e9cf60b057c19580d4ec0d714ee204109fad596658c1afdf20fc7dbad726971  calendar-bounds-final/results.json
```

The closure above covers the eleven boundary assertions. The completed 40 date and eight timed-event regressions are linked in the [validation record](../VALIDATION.md#calendar-refresh-boundary-follow-up).
