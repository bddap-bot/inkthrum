# Runtime ownership

The production launcher loads `libinkthrum_android.so`; every request from
`HomeActivity.call` reaches the Rust engine. This is the ownership audit for the
implemented product, not completion of unfinished features.

| Responsibility | Rust implementation | Android boundary |
| --- | --- | --- |
| App identity, six predictions, successful-launch learning | `core/src/catalog.rs`, `core/src/storage.rs`, Rust `Launched` request | `LauncherApps` supplies component/profile identity and reports a successful platform launch before training |
| Typing, Unicode folding, pinyin, fuzzy search | `core/src/search.rs`, cached aliases in `core/src/catalog.rs` | Native EditText supplies characters; native rows display returned labels |
| Handwriting, incremental query, erase and correction | `core/src/ink.rs`, `core/src/ink_raster.rs`, `core/src/ink_network.rs`, `core/src/input.rs` | MotionEvent samples and batched strokes cross JNI; Canvas draws the temporary stroke |
| Refresh ordering during touch/ink | `RefreshGate` in `core/src/input.rs` | Activity forwards pointer lifecycle and completed/canceled ink; framework catalog callbacks request a refresh |
| Favorites, hiding, provider settings, learning reset | `core/src/preferences.rs`, `core/src/storage.rs` | `LauncherSettings` renders choices and forwards selections |
| Persisted state | Versioned JSON, bounded reads, atomic synchronized replacement in `core/src/storage.rs` | Android supplies its private storage directory; saved-instance UI fields restore native editing/focus |
| Speech sessions and matching | `core/src/voice.rs`, `core/src/catalog.rs`, Rust engine | `AudioRecord` supplies bounded PCM and Android handles microphone permission/lifecycle |
| Offline acoustic decoding | `bridge/src/decoder.rs` invokes bundled native Vosk, builds supported vocabulary and selects conditional fallback | `OfflineSpeech` adapts assets, the recorder and callback delivery; it does not rank or persist audio |
| Weather consent, URL, response freshness and units | `core/src/weather.rs`, preferences and Rust engine request tokens | `WeatherAccess` adapts Android location/connectivity and bounded HTTPS; foreground lifecycle cancels transport |
| Clock/date | No custom calendar calculation | Android TextClock respects the system locale, format and time updates; standard alarm/calendar intents open native handlers |
| Work-profile availability | Rust catalog excludes unavailable entries and preserves component/profile identity; Rust refresh gate defers changes during input | `ProfileAccess` adapts broadcasts and foreground UserManager status; Android provides badged icons and exact-profile launch APIs |
| Presentation and system integration | Semantic results/choices are supplied by Rust | Native Views, icons/profile badges, insets, keyboard, accessibility, orientation, package callbacks, role chooser, details/uninstall and browser intents require Android APIs |

Production Java classes adapt Android framework APIs; optional providers and
widget hosting use separate small adapters. Test instrumentation is separate and does not ship in the app.
The packaged speech model is an acoustic dependency, not application search or
ranking code. AGENTS.md governs additions to this boundary.

The API30 [feature record](validation/breadth-api30-phone.json) checks native
prediction, launch, Unicode/pinyin and clock behavior. The
[clock-setting record](validation/clock-api30-phone.json) checks system changes;
[current held-speech regression](validation/speech-breadth-api30-phone.json)
checks recording, decoder, matching and lifecycle. Rust regression tests cover
ranking/time buckets, handwriting, search, preferences/storage and speech state.

Optional provider data: core/contacts.rs validates and searches ephemeral phone
contacts and constructs bounded tel/smsto destinations. core/calendar.rs validates
event instances and selects the upcoming event. Rust preferences own opt-in state;
permission changes clear snapshots. ContactAccess/CalendarAccess only adapt native
providers, permission UI, date formatting and system intent dispatch.

Widget preferences and picker/configuration transitions live in core/widgets.rs
and the Rust engine. WidgetAccess adapts AppWidgetHost, system activities, native
RemoteViews and pixel layout. Only accepted configuration is persisted; canceled
or orphan host IDs are removed. Eight widgets and three explicit sizes bound the
interface. API30 device checks include process death and actual restored bindings.
