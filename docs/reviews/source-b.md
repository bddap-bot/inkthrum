# Independent source review B

Read-only review of the current source snapshot, including the pending widget Bundle restoration changes. No other review report was read. No emulator, build, or test was run by this reviewer. This is a bounded source review, not an exhaustive assurance claim or an Android acceptance result.

## Finding

**P2 — Oversized calendar refresh can retain and authorize a stale event.**

`android/src/dev/inkthrum/CalendarAccess.java:74` copies provider titles into the snapshot without a byte bound. At line 84 the complete snapshot is passed to the bridge. `bridge/src/lib.rs:851` returns “Input is too large” for a request over 1 MiB before dispatching `Request::Calendar`; therefore `Events::replace` never clears the old snapshot. The header click handler (`CalendarAccess.java:98`) calls `sync(false)` and then unconditionally asks `calendar_action` for the previously captured event ID/start. `core/src/calendar.rs:53` authorizes that old cached event if its original end is still in the future.

Concrete reproduction path to verify on Android: enable calendar and display a valid future event; replace its provider data with an oversized snapshot (for example many moderate titles whose combined serialized size exceeds 1 MiB), then invoke the existing header click before the ContentObserver refresh runs. Its synchronous refresh rejects the snapshot, yet the following calendar_action returns the old event, permitting an external VIEW with stale event identity/time. A controlled instrumentation callback can mutate the provider and execute the old header click on the UI thread to exercise this ordering deterministically. Ordinary completed observer refresh hides the header, so this is specifically the click/revalidation interleaving, not a claim that a stale visible header remains indefinitely. A directly rejected bridge snapshot also demonstrably leaves the cache unchanged by source control flow.

Impact: failed provider revalidation can open a removed/changed event using stale metadata rather than fail closed. The calendar opt-in itself should remain enabled. Suggested correction to validate after reproduction: turn transport/schema failure into a bounded calendar refresh with empty entries and a recovery error, or require an explicit successful refresh before authorizing the click. Verify old calendar_action rejection and recovery on a later valid snapshot. Existing malformed-event tests exercise Events::replace and do not cover rejection before dispatch.

Status: source-inferred defect with a concrete test path; not executed on Android by this reviewer. No additional concrete correctness finding identified in this pass.

## Coverage

- Read the engineering contract, README and feature checklist before review.
- Rust catalog identity, unavailable/hidden filtering, normalized typed search, fuzzy voice matching, handwriting distributions and catalog-constrained ranking, bounded rasterization/network inference, query/correction/erase and refresh state.
- Persistence format validation, temporary-file replacement, permissions, preference bounds, favorites/profile identity, ephemeral contact/calendar/media snapshots, location and manual weather request state.
- JNI dispatch bounds, engine ownership, configuration restoration, speech session completion/cancellation and native decoder ownership.
- Android launcher catalog/launch adaptation, icon/profile presentation, lifecycle and ink handling, settings/system intents, contacts/calendar permissions and actions, media callbacks, location/weather request cancellation, speech recording/copy/decode, managed-profile adaptation and widget picker/configuration restoration/reconciliation.
- Widget restore native unit tests and the actual picker/configuration process-death harness were inspected as test source. The harness explicitly bounds its saved-state scenario and does not claim unsaved foreground process death recovery. No new defect found in the pending transaction restoration path.
- Contact rejection regression test source, calendar validation/date test coverage references, CI build/test workflow, release policy and publish scripts, and Android build/signing script. Release policy distinguishes candidate publication from final publication; known open accuracy/timing/design/usability/release gates are not being certified here.

## Limits

No APK usability/design review, screenshots, performance measurement, CI execution, provider/OEM interoperability test, or runtime permission exercise was performed. Test source inspection is not proof that tests passed. No cryptographic implementation analysis was undertaken; signing was reviewed only as established-tool workflow integration. The report does not tick any epic item.

## Snapshot

Base HEAD: `8076c02eac3a2b4ca5d998236e5c15ee16179782`. File SHA-256 values below identify the source snapshot at report creation (runtime files plus the policy/build files inspected); working-tree modifications are included.

- `.github/workflows/checks.yml` `53f78a51ec8b60dff35b469ebc33f97c312fc67c7ca8d45929e47274e5a6286b`
- `.github/workflows/release.yml` `3b1b3acecbdd504203b1180cc2e34f43b02a541b32d7dd87e958d89d741ac5d6`
- `AGENTS.md` `b0f90250dc02bbf50f362b257910570535e66bc469996d584ad910815a68571d`
- `README.md` `da5504de571d986e5e4e5d7b431d6cd17430e204ac9991c1384e5afef8579797`
- `android/src/dev/inkthrum/CalendarAccess.java` `95fec84af325b2fbeb31787795da05acc95ef612c3351bcf032965fe04b1bc9b`
- `android/src/dev/inkthrum/ContactAccess.java` `43268847ecbb0ba4398a9102680a8055e301777c521ee6300536e85938e98996`
- `android/src/dev/inkthrum/HomeActivity.java` `960cff5480c3853d1f8ed78873aa2794473ca939eb72e5afe8ebca29e05676ee`
- `android/src/dev/inkthrum/LauncherSettings.java` `836f3c635b585c0602172c183063965e5daddb51eb0db209e6918250d164850f`
- `android/src/dev/inkthrum/LocationContext.java` `5c4a85789c25d73395f6ab3ba79ddf3dc120f195423787da64490c98e0edd1a6`
- `android/src/dev/inkthrum/MediaAccess.java` `ee43a5617d0c926a90df154b409bc318498534c3a7c82cf77004680c29974300`
- `android/src/dev/inkthrum/MediaListener.java` `a390775ad1cea553a5a7e76109dda94c9e1e8d1e16f235dc94a356ba88c5f65c`
- `android/src/dev/inkthrum/OfflineSpeech.java` `18ef0635d7c04005a9cdd4d0bf205331ae1826accd32168ccc40edeb62215319`
- `android/src/dev/inkthrum/ProfileAccess.java` `0514029331aaa3f2e8331badbd13cf57479578f7e14a9eec64faac11066c3976`
- `android/src/dev/inkthrum/WeatherAccess.java` `06a72f6bac0cae00cc81c35d7ff81c3ac1a602889a91f81ae485de1e19014e98`
- `android/src/dev/inkthrum/WidgetAccess.java` `82199aeaaf5a3bb275d3d2be130ff0d5850c394c3bf5761c2c4749d0f82d92e5`
- `bridge/src/configuration_tests.rs` `8e7ad827587bd9b77544bbc457d3ad74643a2cb069cfef86302ba1de144c548d`
- `bridge/src/contact_tests.rs` `645499dd21528e8b3914164a8302b884669a0896297de998678c69ef78ca5fec`
- `bridge/src/decoder.rs` `e234ff25b1de7fd36804692be8b287cfb982281018f46072ae734f139530eb1e`
- `bridge/src/lib.rs` `df48aa014216a5f5312399d446957edfe7cc9650fc26e318ff19f3269d772487`
- `bridge/src/widget_restore_tests.rs` `489fad7238227a16f31ca6434690d88fb604e6b56d4afa66c7a378d9bb8fa683`
- `core/src/calendar.rs` `1a3902bba30a05d8047ac9b9f0ed58993a26fecd4cd4fca2453d05e3b51307d6`
- `core/src/catalog.rs` `6d80d4ad2b46e136e705155a9db5b5740c57938f86451ca63698dd633734d734`
- `core/src/contacts.rs` `81c613a8f3fb7c583937ca886c9b63986f634ae61f9bf4fd30d58a8a4f702ea0`
- `core/src/context.rs` `be1e383f7df52b397e3575448effaec3e1e99758a361dc71cc376710a927d040`
- `core/src/ink.rs` `3d5a2e6450f1dd711b5594ceb608b70a7ab4ba48bd5397cdae07038738aa0132`
- `core/src/ink_network.rs` `05198f0f35f97581a6d73be61536ea153b800d260b24d616f9898a1f56f1c832`
- `core/src/ink_raster.rs` `cc801dc36e1a19593d663f34fbd13ec677adf51d4d812edb131eb1e736e979a1`
- `core/src/input.rs` `bd0fa0d026487e080126645a06f16beec0d5c739099376029642bd2167cffa94`
- `core/src/lib.rs` `ad6c443102e4d3e8854c51a4c5d239fa6322b069a485932388f6be528fe8f263`
- `core/src/media.rs` `feb74df320765948ebc9e98777d2988c367de657e46085e79229e32edb3da7f2`
- `core/src/preferences.rs` `20fdc128f02f8a3c89208ef8895413cdf55982a111215cc144a89b2dc8ed33cd`
- `core/src/search.rs` `e3839d290e795cd2ae036f86e00d252dbfdf50de4d12faaf210e25472d009067`
- `core/src/storage.rs` `fcb319d7e63a478a56f8e03cc779efc6cfb898298319b760f6c43bd8946b47ec`
- `core/src/voice.rs` `885eb31e93f0a81b9498f4f57d9a073095933027d4c2a4d0057bb018b9e47329`
- `core/src/weather.rs` `43458861a2285d95193d7553d48f6c57273de4e55fe2c46099b0f7c87c150406`
- `core/src/widgets.rs` `1adb48eb0009c06e70506d270d4e650576e50bfdf2153ba10140fa3abb391e40`
- `docs/FEATURES.md` `05f412e88b0f74f0076037881d16498d4d91ba478567c5f7ecfdcd74fdc640c4`
- `scripts/android-widget-pending-ui.py` `08e9381ec8554b4d6b31bca2c909e3265527fde44e1624880448e977bc5f592a`
- `scripts/build-android.sh` `4de88e7d0fc8b69d49f1a96fd8ed1f85b99fb77cda8d71447a5e687c0c8addda`
- `scripts/check-release.py` `0ee839d9a4732ff8426d0d0aedf87a7c89045df61b05eb64606be9019d230c3f`
- `scripts/publish-release.sh` `356a33f89b0ccca765c0cc1b1c35f2f2706ccf2012c2594dcc174a3adec13eb1`

## Closure after matched Android regression

**The sole finding from independent whole-product review B is closed for the tested snapshot.** I inspected the raw [old-control record](../validation/calendar-boundary-control-api30-phone.json) and [fixed boundary record](../validation/calendar-boundary-api30-phone.json), checked the regression source change, and matched post-fix source hashes to the current files. I did not operate the emulator.

Both runs use the same instrumentation APK (`f917dd3826f133247a840852428a6ad65ea36d8e39268835f01af825f2e8b86e`) and harness (`d9a0e8c0aeafbe218edda020ba7f5bbf0ad50c018ad07124ca61196d4d9c426f`) on API 30, 720×1280, density 320. The fixture now writes 32 titles of roughly 34,000 characters each, avoiding a large individual provider transaction while retaining the same transport-bound condition: 1,090,554 serialized request bytes, well over 1 MiB and fewer than 513 entries. It still verifies the previous header is visible and invokes its real click handler before queued provider notifications. The production change remains the reviewed three-line fallback.

The old APK (`8de72ee4ef3b04e211e4fd3bbe1320387fe8a3e6ae5a482a8b10e1d5aefbba11`) fails the expected invalidation check: deleted ID 2098 is authorized and its old URI is intercepted. The fixed APK (`3f8dc475bc71c86d766bc5d0e5a1caddf1472fa65203e2c1f52ff664283c90c1`) passes all eleven checks. Its old action returns only the unavailable-event message and its recorded stale intent is `none`; consent, recovery guidance, valid-provider recovery, nonpersistence and app search checks pass. Both runs verify dedicated fixture cleanup independently.

The source manifest in the baseline rerun describes the checkout at run time; it is not proof that the old APK contains the patched source. Baseline identity is established by its installed APK hash, which matches the earlier reproduced old APK. The fixed run's source hashes identify the reviewed patch and test fixture.

This closes the reproduced calendar defect, not the broader date/time regression or release gates. The separate 40 date and eight timed-calendar checks were not graded in this closure. No open finding remains from my bounded whole-product review B.

Evidence SHA-256:
- [old-control record](../validation/calendar-boundary-control-api30-phone.json): `58ec9e98557ad1a30fa33f092e7159f87e1ab543b552581208c8b19e4a8abafb`
- [fixed boundary record](../validation/calendar-boundary-api30-phone.json): `3e9cf60b057c19580d4ec0d714ee204109fad596658c1afdf20fc7dbad726971`

The closure above covers the eleven boundary assertions. The completed 40 date and eight timed-event regressions are linked in the [validation record](../VALIDATION.md#calendar-refresh-boundary-follow-up).
