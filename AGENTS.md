# Engineering contract

Read README.md and docs/FEATURES.md before changing behavior. Keep unchecked
acceptance boxes unchecked until device evidence exists. Never substitute a
native unit test for an Android UI test.

All search, ranking, handwriting, voice matching, state transitions and storage
belong in Rust. Android framework access uses a minimal Java bridge because
Activity lifecycle, native accessible Views, LauncherApps, role requests and
AudioRecord are Java APIs. OfflineSpeech adapts AudioRecord and packaged asset access only; the Rust JNI module invokes the bundled Apache-2.0 Vosk decoder. Third-party acoustic inference is a native library dependency, not application ranking or matching logic. Catalog vocabulary, whole-phrase dictionary validation, conditional general-recognition fallback, hypotheses, session transitions and app matching remain under Rust control. App icons are loaded with profile badges through
LauncherActivityInfo. TextClock and system intents supply clock/date formatting
and navigation. Framework Back callbacks, keyboard layout, focus restoration, touch interception,
stroke batching and native View accessibility
are Android presentation responsibilities; query composition, erase recognition
and correction validation remain in Rust. Rasterization, bundled-classifier inference, calibrated negative-log probabilities and catalog-constrained handwriting search are Rust responsibilities. Python tools fit and evaluate licensed model weights offline; they are not application runtime logic. Pointer lifecycle is forwarded to a Rust refresh gate; catalog-driven presentation waits until touch and batched handwriting finish. Unicode normalization and cached pinyin aliases are Rust search responsibilities. LocationContext adapts foreground LocationManager callbacks and runtime permission only; Rust validates fix freshness, quantizes areas, owns consent, and scores confirmed context launches. ContactAccess and CalendarAccess adapt ContentResolver, permission callbacks, native dialogs, system date formatting, conversion of provider all-day dates to local midnight bounds, and explicit external intents. Rust owns contact validation/search, safe telephone destinations, event selection, opt-in state and ephemeral snapshots; provider content is never persisted. MediaAccess/MediaListener adapt the notification-access binding, MediaSessionManager and transport callbacks; Rust selects sessions and validates controls. Wallpaper dispatch, icon framing and theme colors are Android presentation; their choices persist in Rust. WidgetAccess adapts AppWidgetHost, the system picker/configuration Activity, RemoteViews and sizing; Rust owns the bounded widget list, confirmed configuration transitions and saved order/size. The bridge must contain no scoring or prediction
rules. LauncherSettings presents Rust-supplied choices and delegates roles, app details and confirmed uninstall to Android. Explicit web actions use external browser intents; URLs and provider choices are constructed and persisted in Rust. ProfileAccess adapts managed-profile broadcasts and foreground UserManager availability checks; stopped/locked profiles are excluded from the platform snapshot. WeatherAccess adapts LocationManager, ConnectivityManager and bounded HTTPS transport only. Rust owns weather consent, coordinate rounding, request admission, response validation, freshness, temperature units and stale-callback rejection. No embedded browser, remote recognition, account or telemetry service.

Use small modules, explicit errors and bounded inputs. Persist only confirmed
launches and preferences. Do not save speech. Internet permission is limited to explicitly enabled, manually requested Open-Meteo weather; no audio or app query is transmitted. Treat
profile serial and component together as app identity. Never launch a best match
automatically: the person selects it.

Run `cargo fmt --check`, `cargo clippy --workspace --all-targets -- -D warnings`
and `cargo test --workspace`. Android evidence must identify API, resolution,
density, build revision, test cases and limitations. No performance claim without
raw measurements. A release requires the entire acceptance matrix, independent
usability review and two independent code reviews with findings resolved.

No signing material, personal data, private machine details or generated build
outputs belong in git. Build scripts must work from a checkout with documented
public tools. Signing material is passed through environment variables in CI.
