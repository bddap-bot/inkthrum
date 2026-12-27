# Final-version source audit: remaining uncertainty

The [archived publisher listing for 1.3.8-Beta](https://www.apkmirror.com/apk/nokia-apps-distribution-llc/z-launcher/z-launcher-1-3-8-beta-release/z-launcher-1-3-8-beta-android-apk-download/)
identifies version code 1308, a 10,978,732-byte APK uploaded in April 2016, and
minimum API 16. Its publisher description confirms adaptive app promotion,
letter scribbling, contact/site launching and standard Android widgets. The
final release notes describe stability/data-use and performance work; they do
not enumerate a new header design or remove these features.

The same archive lists calendar, contacts, location, wallpaper, widget and a
weather-clock-provider permission. These are evidence of declared integration
capabilities, not proof of a visible weather panel, exact media controls, consent
flow or widget editing behavior. Its 67 packaged languages do not establish
handwriting support for 67 alphabets. H14–H16 and H20 must not infer those
behaviors from permission/resource metadata alone.

The [design studio's own account](https://moreair.co/case-study/z-launcher-app)
corroborates contextual suggestions and a contextual header. It describes a
separately designed tablet grid with a dedicated scribble area. That distinguishes
the tablet from a merely enlarged phone list, but does not settle each header
mode or final settings option.

The downloadable final APK could not be obtained in this audit: its download
endpoint returned HTTP 403. No original code, artwork or binary resources were
copied into this repository or run. The archive's final APK digest is
`c945c61857b1b945a4b8f965df3be9015168720331cb9d541896f1b1ab21ee0a`;
this is the archive's claim, not a locally verified binary hash.

Earlier absence-of-widgets descriptions conflict with the final publisher
listing and cannot override it. Reports of a fixed dock or a particular swipe
direction remain insufficient to settle final behavior. Precise hide/reset/dock
editing, weather/media modes, icon selection and handwriting/pinyin language
coverage still need primary instructions or isolated final-binary observation.
H21 remains open. All named product requirements remain in scope regardless of
whether their historical implementation can be confirmed.
