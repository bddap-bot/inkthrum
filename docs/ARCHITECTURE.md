# Requirement and simplest design

Provide an original Android home screen that finds installed apps by habit,
letters drawn with a finger, typed text, or a spoken name. Selection must always
be explicit. It must remain usable without microphone, contacts or location
permission, and without a network connection.

Use one Rust library for normalized app identity, deterministic ranking, fuzzy
search, letter recognition, voice-session state and versioned local persistence.
An Android Activity forwards framework data and input to the library and displays
native Views with accessibility semantics. No application server is necessary.

The first supported minimum is Android 11 (API 30), released in 2020. This covers
approximately six years of phones. Newest API certification is a release gate,
not inferred from compilation. SDK catalog availability and the current Android
platform documentation must be checked again at release time.

Ranking combines successful launches with recency and local time-of-day buckets.
Only the launching profile/component counts as the identity; a package can have
several activities and appear in more than one profile. Search folds Unicode case
and accents and caches joined/spaced pinyin aliases for Han labels; exact original-label
matches outrank transliteration; fuzzy results must clear a similarity threshold. Ranking must not
turn an unrelated name into a search result. No query means recommendations;
empty spoken results must never mean recommendations.

Handwriting recognition compares resampled paths against original letter geometry.
It must reject taps, invalid coordinates, and ambiguous inputs. Real handwriting
accuracy across independent writers remains an acceptance requirement; geometric
self-tests alone are insufficient.

Voice recognition uses a bundled on-device Vosk decoder. Rust builds supported
app-name vocabulary and conditionally falls back to general recognition when no
visible app matches; there is no remote service. Rust owns candidate matching and the
press/release/cancel state machine, including stale callbacks.

State uses a versioned JSON snapshot written to a temporary file, synchronized,
then atomically renamed in the same directory. Corrupt state is reported and
preserved. Future schema versions must not be overwritten. Audio is never saved.

Release work includes widgets, contacts, web actions, context header, settings,
profile lifecycle, adaptive layout, UI tests and measured frame timing. The
feature checklist is the scope of that work; architecture prose is not proof.
