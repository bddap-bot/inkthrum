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


# Bounded historical source audit

Verdict: leave H21 open. Alternative primary and archive routes were tried once; no final-version binary or complete final-version instruction set was obtained. This is a source-availability limit, not evidence that any requested feature can be cut.

## Accessible sources and what they establish

- Primary design-studio account: https://moreair.co/case-study/z-launcher-app . Retrieved through web browsing. The studio says it collaborated within Nokia's UX team. It describes contextual app promotion, a contextual area above the list, and a distinct tablet grid with a dedicated scribble area. It does not identify weather/media states, icon or wallpaper settings, contact confirmation, reset semantics, or supported alphabets in version 1.3.8.
- Archived publisher listing: https://www.apkmirror.com/apk/nokia-apps-distribution-llc/z-launcher/z-launcher-1-3-8-beta-release/z-launcher-1-3-8-beta-android-apk-download/ . Search/browser record confirms 1.3.8-Beta (1308), 10,978,732 bytes, API16 minimum/API22 target, and April 2016 upload. Mirrored publisher prose supports adaptive app suggestions, scribble, app/contact/website launching, and standard Android widgets. The update summary concerns stability, data use, performance and bugs. It does not settle the unresolved interactions.

## Alternative primary/archive routes attempted

- Live publisher domain https://www.zlauncher.com : browser reported inaccessible.
- Exact primary widget blog, discovered through GSMArena's source link: https://www.zlauncher.com/blog/2015/06/04/its-got-a-widget.html . Browser reported inaccessible.
- Wayback lookup https://web.archive.org/web/20160601000000/https://www.zlauncher.com/blog/2015/06/04/its-got-a-widget.html : browser reported inaccessible; no snapshot content recovered.
- CDX query https://web.archive.org/cdx/search/cdx?url=zlauncher.com/blog/*&output=json&filter=statuscode:200&filter=mimetype:text/html&collapse=urlkey : curl timed out after 25 seconds with zero bytes. No index was obtained.
- Publisher announcement candidate https://www.nokia.com/about-us/news/releases/2014/11/18/nokia-marks-return-to-consumer-devices-with-n1-android-tablet/ : browser reported inaccessible. Treat this as an attempted URL, not an independently confirmed canonical page.
- Older APKMirror route https://www.apkmirror.com/apk/nokia-apps-distribution-llc/z-launcher/z-launcher-1-0-2-beta-release/z-launcher-1-0-2-beta-android-apk-download/ : browser reported inaccessible. No binary was downloaded or executed. The preceding audit's final-APK 403 was not repeatedly retried.

## Corroboration with lower evidentiary weight

- https://blog.gsmarena.com/nokias-z-launcher-gets-widget-support/ describes the left widget pane, right alphabetical app pane and widget resize. Its direct publisher-blog source above is unavailable. This supports superseding early no-widget reviews, without proving every final-version widget behavior.
- https://cmhacked.blogspot.com/2014/11/z-launcher-102-beta-for-android-device.html mirrors 1.0.2 uploader notes: music transport, weather Celsius/Fahrenheit, a widget carousel, tutorial, web-suggestion choice and missed-call/SMS dock badges. This is an unattributed mirror of uploader notes, predates the final version, and must not be promoted to final primary evidence. Badge behavior is an additional historical lead; no conclusion that the current checklist exhausts every detail follows.
- https://nokiapoweruser.com/nokia-z-launcher-update-brings-new-default-icons-ui-improvements-more-now-available-in-india-from-playstore/ reproduces a 1.1.15/1.1.14 changelog describing optional default icons, improved scribble and a tap-misrecognition repair. It supports icon choice and tap rejection as historical requirements, but does not establish final-version settings or wallpaper behavior.
- https://www.theregister.com/on-prem/2014/11/18/nokias-n1-fondleslabs-hidden-brilliance-the-z-launcher/1488530 reports pinyin support for the N1 and location/time adaptation. It is contemporary secondary coverage, not final-version alphabet certification.

## Detail disposition

Confirmed at the available source level: adaptive suggestions; app/contact/site launching; standard widget support; contextual header existence; separate tablet composition.

Still unresolved against final primary material: exact widget configuration/move/resize lifecycle; contact call/message confirmation; hide/reset/dock editing details; weather source, consent and failure behavior; media controls/session lifecycle; wallpaper behavior; exact icon choices; full handwriting/pinyin language coverage; final onboarding; historical dock badges. Permissions and packaged-language counts cannot substitute for observing these behaviors.

No source code, original artwork, APK resources or recordings were copied. No claims about cryptographic authenticity or binary behavior were made from listing metadata. All named product requirements remain in scope.
