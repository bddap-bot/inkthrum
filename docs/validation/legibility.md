# Phone legibility

Android 11, English, 720×1280 at 320 dpi, three buttons. On signed rc.12 the
white analog rim and hands and digital digits against #f7f4ec measured 1.10:1.
A viewer could barely see the analog clock. Use an opaque dark host for
transparent providers, independent of theme, with a light option per widget.
The launcher cannot control colors baked into provider artwork. The stock
Search image had faint lettering even on dark paper. Manage widget offers
a reversible highlight stretch for that case. Leave it off for photos.

| Widget | Both themes |
| --- | --- |
| Stock analog and digital | White on #18201e, 16.61:1. Hands can coincide at some times. |
| Search | In the lettering crop the first percentile gray level rose in contrast from 179 against median 238 to 87 against 255 with boost. |
| Configured RemoteViews test provider | Black text on its own white panel, 21:1. Light host selection survived restart independently of Search boost. |

The four-widget checks used development builds 99a77ddc and c3d3b391.
An independent viewer could read the boosted Search, configured widget and
clocks. This is evidence for four providers, not a guarantee about every
third-party design.

## Screen sweep

[LegibilityTests](../../android/tests/dev/inkthrum/tests/LegibilityTests.java)
captured 208 screenshots on development APK SHA-256
`b00776ce81c0676dcdb70a3e3ed069ed87c6489df0322c6074dea52e6861598f`.
Run both modes below for night mode yes and no, each with paper yes and no.
Start each from cleared data with default Home assigned, animations off,
READ_CONTACTS granted and the matching test APK installed. Use an isolated
emulator with virtual audio. For extra mode also grant calendar, microphone,
coarse and fine location and notification access, with data and Wi-Fi off.
The media session is silent. The widget error uses the actual dialog invoked
directly. Pull the app's files/screens directory before clearing data.

```sh
adb shell am instrument -w -e paper no dev.inkthrum.tests/.LegibilityTests
adb shell am instrument -w -e paper no -e extra yes dev.inkthrum.tests/.LegibilityTests
python3 scripts/measure-legibility.py capture-folders/*
```

Includes guide, Home, drawer, alphabet, ink, typing, results, no matches, app
menus, favorites, hidden apps, settings at five offsets, all preference dialogs,
contacts and actions, widget views, management, resize, error, web, speech
hold and release, offline weather, calendar and media. System pickers, IME and
other apps are outside the launcher palette. This samples screen states, not
all possible content. Two image-only viewers inspected 104 images each and
reported no hard-to-read foreground controls or text.

| Screenshot samples | Light | Dark |
| --- | ---: | ---: |
| Lowest text, native dialog actions | 4.54 | 5.39 |
| Lowest sampled non-text controls, pressed talk outline | 4.16 | 5.08 |
| Settings thumb and section titles | 6.37 | 10.16 |
| Contact name hint | 7.00 | 6.15 |
| Listening status | 12.02 | 14.32 |

The script compares solid pixels in label bounds with the dominant local
background using sRGB relative luminance. It also samples radio marks,
outlines and the persistent scrollbar. Of 1,908 regions, 13 had only blank
padding at scroll edges (Search, Optional features, Files), also captured
fully elsewhere. All 1,895 remaining samples passed 4.5 for text or 3 for
controls. Mixed-color boxes require visual inspection. Before repair the
contact hint measured 2.68 on white, the light scrollbar 1.97, and edge
fading reduced Learning to 2.00 and 3.06. Removed fading, tinted the hint
and thumb, outlined the query and speech controls and increased status size
and contrast after a viewer found the speech status easy to miss.
