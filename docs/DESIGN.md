# Current design acceptance

Decision: design gate judged on the phone; tablet layout is a known gap — the bounded pass and single fresh full-set review accepted the phone and rejected only tablet composition.

The bounded pass removed the tablet floating card and dedicated writing panel,
kept one handwriting prompt, placed compact tablet typing results by the keyboard,
and added space at the phone settings sheet's lower edge. The single fresh viewer
inspected all 28 captures and accepted the phone. No new phone fault was found.
The remaining tablet findings are tracked individually in README known gaps.
[Fresh image-only account](reviews/phone-tablet-bounded.md) and
[capture identities](validation/design-bounded.json) distinguish visual approval
from functional testing. The previous rounds below are historical.

# Design gate

P06 remains open. Five independent screenshot-only rounds ended with **No**;
the final candidate scored **8/10** after reinspection. No release was cut.
This gate ran before the new CPU and writer-adaptation experiments.

Home now hides disabled weather and redundant status headings. Hold-to-talk has
its own lower control, navigation keeps stable positions, speech shows the heard
phrase and can edit it, corrections use compact native controls, and settings
show grouped choices with current values. Widgets has a themed empty state.
Tablet composition remains the main unresolved design issue.

The final viewer saw 28 images: seven screens in both themes at both sizes.
The four README screenshots use installed everyday apps, with test launcher
entries disabled. [Source, binary and image identities](validation/design-candidate.json)
record the candidate. Speech presentation captures inject a recognized phrase;
they do not measure audio recognition.

Scores across the five rounds were 6, 5, 6.5, 7 and 8 out of 10, all No.
Independent source reviews covered the layout changes, speech state and fixes;
source correctness does not substitute for visual approval.

## Native regression evidence

The final production APK passes [43 preference/restore checks](validation/design-preferences-api30-phone.json),
[11 widget checks](validation/design-widgets-api30-phone.json),
[14 appearance/contrast checks](validation/design-appearance-api30-phone.json), and
[28 weather checks](validation/design-weather-api30-phone.json) on API 30 phone.
The same production APK passes [73 portrait and 69 landscape phone assertions at 200% text](validation/design-large-text-api30-phone.json), and [93 assertions in each tablet orientation at 200% text](validation/design-large-text-api30-tablet.json).
[22 actual TalkBack checks](validation/design-talkback-api30-phone.json) pass using the emulator touchscreen path.
Tests identify their own binary and source hashes. Earlier failing attempts exposed
an edge-scroll gap, outdated offscreen settings selections, and redundant Home
button taps in helpers. The drawer now occupies the complete scroll surface;
tests scroll native choices and await the Home state after a Home intent.
Three asynchronous outcomes retain their exact assertions with a bounded wait on
the UI thread, after one physical tap.

These are scoped regressions. They do not renew the complete four-profile matrix
or establish visual approval. The accepted-phrase presentation checks pass nine
assertions in each of the four screenshot configurations.

## Historical fifth viewer’s answers

**Would I put this on my own phone as a finished launcher? No. Score: 8/10.**

I inspected all 28 PNGs in the final candidate: phone and tablet, light and dark, home, apps, typing, handwriting, speech, settings and widgets. This account uses only their visible appearance.

The phone composition is calm and readable. App names are generous, the green and cream palette is consistent, and search, correction and speech headers are understandable. Settings have clear grouping and the widget empty state has a prominent next action. These look like a coherent product.

What still looks unfinished:

- **The tablet presentation has too much empty framing.** Home, apps and speech sit in a large rounded panel with enormous unused regions above and below. The apps panel also contains a substantial blank lower half; the speech panel has a single result near its top and almost an entire empty panel beneath it. The surface looks like a floating demo canvas rather than a composed tablet home.
- **Tablet typing feels especially detached.** The search/result card and the full-width keyboard are separated by a broad empty strip. Inside the card, one Clock result sits at the top of a very tall otherwise blank area. The controls and result feel distant from the place where the user is typing.
- **Handwriting guidance is visually unresolved across sizes.** Tablet has a large dedicated-looking handwriting panel, yet also says “Write anywhere to find an app” on home. The handwriting result repeats “Keep writing” inside that panel and “Keep writing to narrow results” beneath it. Phone has no visible writing surface and its results occupy most of the screen. The screenshots give different visual answers to where writing belongs.
- **Phone settings ends awkwardly at a partly faded “Search provider” row.** A scrollbar indicates more content, but the label lies almost against the rounded lower edge. A little more breathing room at that boundary would look more finished.

The tablet spacing and handwriting guidance keep the overall presentation from feeling finished to me. The phone layout otherwise looks close. Screenshots cannot establish interaction quality or runtime reliability; this is a visual judgment only.

Clarification after reinspection: I withdrew the initial dark-icon damage claim. In individual full-resolution phone-dark-home and phone-dark-apps views, Etar clearly displays the complete “30”; Gallery and Messaging retain their artwork. I cannot substantiate missing pixels or damaged icons against the corresponding light views. That initial finding was an image-viewing interpretation error. With that blocker removed, my score is 8/10; the overall no verdict rests on the remaining layout findings, principally tablet composition.

## Development demonstration

The current [recording manifest](validation/design-demo-current.json) identifies
a 124.13-second, 682,300-byte silent demonstration on the clean API30 phone APK.
A fresh image-only review and a separate overview inspection saw Home, the drawer,
typed search and Clock launch, handwriting/correction results, grouped settings,
widgets, listening, the heard phrase with a selectable Settings result, and the
Android Settings destination. Input used synthesized speech through an isolated
virtual monitor. The four README screenshots were reviewed separately.

An earlier recording selected the heard-text editor instead of the result row;
its selector was corrected and the demonstration repeated with visible destination
checks. The retained final recording is development evidence, not design approval
or a published-APK usability verdict. The final design answer remains No, 8/10.
