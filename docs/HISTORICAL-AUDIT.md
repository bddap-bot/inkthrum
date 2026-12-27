# Final-version behavioral audit

The unresolved checklist details have been checked against the available primary
material below. The table separates confirmed behavior from remaining
uncertainty. No feature is cut by this audit.

## Material checked

[P: archived publisher description and release notes for 1.3.8-Beta](https://www.apkmirror.com/apk/nokia-apps-distribution-llc/z-launcher/z-launcher-1-3-8-beta-release/z-launcher-1-3-8-beta-android-apk-download/)
confirm adaptive suggestions, scribbling, app/contact/site launching and standard
Android widgets. The final notes concern stability, data use and performance.
This is publisher text preserved by a third-party mirror, not a live official
store listing or complete manual.

[D: the design studio's primary account](https://moreair.co/case-study/z-launcher-app)
describes a contextual phone list/header and a distinct tablet grid with a
dedicated scribble area. Its authors participated in the design; the account
does not identify the final version or document each setting.

## Unresolved details checked against P and D

| Detail | Finding and remaining uncertainty |
|---|---|
| Widget add/configure/move/resize/remove | P confirms standard widgets; neither source specifies the editing lifecycle. |
| Contact call/message confirmation | P confirms contact launching; confirmation behavior is unspecified. |
| Hide, reset, favorites and dock editing | Neither source settles final editing or reset semantics. |
| Weather and temperature units | D establishes a contextual header, not its weather service, units, consent or failure behavior. |
| Clock and calendar header | D confirms a contextual area, not event selection, date transitions or external destinations. |
| Media header | D does not specify session selection or transport controls. |
| Wallpaper and icon choices | Neither source describes final settings. |
| Handwriting alphabets and pinyin | P confirms scribbling, not alphabet coverage. Packaged UI languages prove no recognition capability. |
| Tutorial, badges and drawer icon toggle | Neither source settles their final interactions. |
| Tablet composition | D confirms a separate grid and scribble area; exact final dimensions remain unknown. |

## Conflicts and disposition

Early no-widget reports cannot override P's explicit standard-widget support.
Early fixed-dock accounts and later drag-to-replace reports describe different
versions; final edit semantics remain unknown. Conflicting swipe directions are
not resolved by these primary sources. Inkthrum retains visible navigation.

[Archived 1.3.7 notes](https://www.apkmirror.com/apk/nokia-apps-distribution-llc/z-launcher/z-launcher-1-3-7-beta-release/z-launcher-1-3-7-beta-android-apk-download/)
mention an optional drawer icon. This is an additional historical lead, not
proof of a final interaction. Earlier reports of dock badges likewise remain
unconfirmed. Neither is silently represented as implemented parity.

The [independent final-version listing](https://www.apk4fun.com/apk/27300/)
agrees on version and a 10,978,732-byte APK. Its binary endpoint returned HTTP
403 during this audit. No binary was obtained, executed or inspected. The
[source record](validation/historical-source-audit.json) identifies the retrieved
material and the unsuccessful binary attempt.

The checklist remains a product specification with declared historical limits.
No original code, artwork, resources or recordings were copied. Feature tests
prove Inkthrum's stated behavior, not undocumented equivalence to the original.
