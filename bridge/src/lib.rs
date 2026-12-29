//! Single JNI boundary. Android forwards events; Rust decides behavior.
use inkthrum_core::{
    catalog::{App, AppId, Catalog},
    ink::{Recognizer, Stroke},
    input::{InkResult, Input, RefreshGate},
    preferences::Change,
    storage::{self, Preferences},
    voice::{Effect, Voice},
};
use jni::{
    objects::{JClass, JString},
    sys::jstring,
    JNIEnv,
};
use serde::Deserialize;
use serde_json::{json, Value};
use std::{
    path::PathBuf,
    sync::{Mutex, OnceLock},
};

#[derive(Deserialize)]
#[serde(tag = "action", rename_all = "snake_case")]
enum Request {
    Init {
        path: PathBuf,
        apps: Vec<App>,
        now: u64,
        hour: u8,
        #[serde(default)]
        retain_input: bool,
    },
    Location {
        permission: bool,
        #[serde(default)]
        requested: bool,
        fix: Option<inkthrum_core::context::Fix>,
        now: u64,
    },
    Contacts {
        permission: bool,
        requested: bool,
        entries: Vec<inkthrum_core::contacts::Contact>,
        error: String,
    },
    ContactSearch {
        query: String,
    },
    ContactAction {
        id: u64,
        message: bool,
    },
    Calendar {
        permission: bool,
        requested: bool,
        entries: Vec<inkthrum_core::calendar::Event>,
        error: String,
        now: u64,
    },
    CalendarAction {
        id: u64,
        start: u64,
        now: u64,
    },
    Media {
        permission: bool,
        sessions: Vec<inkthrum_core::media::Session>,
    },
    MediaAction {
        id: String,
        command: String,
    },
    Widgets,
    WidgetRestore {
        pending: (i32, bool),
        owned: Vec<i32>,
    },
    WidgetBegin {
        id: i32,
    },
    WidgetResult {
        id: i32,
        configuration: bool,
        accepted: bool,
        needs_configuration: bool,
    },
    Settled,
    DismissNotices,
    Pointer {
        held: bool,
    },
    RefreshAllowed {
        writing: bool,
    },
    Refresh {
        apps: Vec<App>,
    },
    Home {
        now: u64,
        hour: u8,
    },
    WeatherState {
        permission: bool,
        online: bool,
        now: u64,
    },
    WeatherWatchStart,
    WeatherWatchStop,
    WeatherNetwork {
        token: u64,
        permission: bool,
        online: bool,
        now: u64,
    },
    WeatherRefresh {
        permission: bool,
        online: bool,
        fix: Option<inkthrum_core::context::Fix>,
        now: u64,
    },
    WeatherFinish {
        token: u64,
        body: Option<String>,
        failure: Option<inkthrum_core::weather::Failure>,
        now: u64,
    },
    WeatherCancel {
        now: u64,
    },
    CurrentSearch {
        #[serde(default)]
        now: Option<u64>,
        #[serde(default)]
        hour: Option<u8>,
    },
    Search {
        query: String,
    },
    All,
    Settings,
    FavoriteSlots {
        id: AppId,
    },
    Preference {
        change: Change,
    },
    Launched {
        id: AppId,
        now: u64,
        hour: u8,
    },
    Ink {
        strokes: Vec<Stroke>,
    },
    Correct {
        letter: char,
    },
    Erase,
    Press {
        permission: bool,
        on_device: bool,
    },
    Release,
    Cancel,
    Speech {
        session: u64,
        alternatives: Vec<String>,
    },
}

static ENGINE: OnceLock<Mutex<Engine>> = OnceLock::new();

#[derive(Default)]
struct Engine {
    catalog: Catalog,
    preferences: Preferences,
    path: Option<PathBuf>,
    recognizer: Recognizer,
    weather: inkthrum_core::weather::Weather,
    input: Input,
    refresh_gate: RefreshGate,
    context: (u64, u8),
    location: Option<inkthrum_core::context::Fix>,
    location_notice: Option<String>,
    contacts: inkthrum_core::contacts::Contacts,
    contacts_notice: Option<String>,
    events: inkthrum_core::calendar::Events,
    calendar_notice: Option<String>,
    media: inkthrum_core::media::Media,
    widgets: inkthrum_core::widgets::Flow,
    voice: Voice,
    // Accepted matches survive Activity recreation, never process persistence.
    speech_results: Option<SpeechResults>,
    storage_warning: Option<String>,
    preferences_initialized: bool,
    catalog_warning: Option<String>,
}

struct SpeechResults {
    heard: String,
    ids: Vec<AppId>,
}

impl Engine {
    #[cfg(any(test, target_os = "android"))]
    fn speech_has_matches(&self, decoded: &str) -> bool {
        let Ok(value) = serde_json::from_str::<Value>(decoded) else {
            return false;
        };
        let alternatives: Vec<String> = value
            .get("alternatives")
            .and_then(Value::as_array)
            .map(|items| {
                items
                    .iter()
                    .filter_map(|item| item.get("text").and_then(Value::as_str).map(str::to_owned))
                    .collect()
            })
            .unwrap_or_default();
        !self
            .catalog
            .voice_matches(&alternatives, &self.preferences)
            .is_empty()
    }

    fn respond(&mut self, request: Request) -> Result<Value, String> {
        let cancellation = if matches!(
            &request,
            Request::Home { .. }
                | Request::Search { .. }
                | Request::All
                | Request::Ink { .. }
                | Request::Correct { .. }
                | Request::Erase
        ) {
            self.voice.cancel()
        } else {
            Effect::None
        };
        let mut result = self.dispatch(request)?;
        if let Effect::Cancel(session) = cancellation {
            result["effect"] = json!("cancel");
            result["session"] = json!(session);
        }
        if result.get("apps").is_some() {
            result["contacts_enabled"] = json!(self.preferences.contacts_enabled);
            result["favorites"] = self.favorite_view();
            result["web_url"] = if self.preferences.web_enabled {
                json!(self.preferences.provider.search_url(self.input.query()))
            } else {
                Value::Null
            };
        }
        if let Some(warning) = &self.calendar_notice {
            if let Some(message) = result.get("message").and_then(Value::as_str) {
                if !message.contains(warning) {
                    result["message"] = json!(format!("{message} · {warning}"));
                }
            }
        }
        if let Some(warning) = &self.contacts_notice {
            if let Some(message) = result.get("message").and_then(Value::as_str) {
                if !message.contains(warning) {
                    result["message"] = json!(format!("{message} · {warning}"));
                }
            }
        }
        if let Some(warning) = &self.location_notice {
            if let Some(message) = result.get("message").and_then(Value::as_str) {
                result["message"] = json!(format!("{message} · {warning}"));
            }
        }
        if let Some(warning) = &self.storage_warning {
            if let Some(message) = result.get("message").and_then(Value::as_str) {
                if !message.contains(warning) {
                    result["message"] = json!(if message.is_empty() {
                        warning.to_owned()
                    } else {
                        format!("{message} · {warning}")
                    });
                }
            }
        }
        if let Some(warning) = &self.catalog_warning {
            if let Some(message) = result.get("message").and_then(Value::as_str) {
                if !message.contains(warning) {
                    result["message"] = json!(if message.is_empty() {
                        warning.to_owned()
                    } else {
                        format!("{message} · {warning}")
                    });
                }
            }
        }
        Ok(result)
    }
    fn dispatch(&mut self, request: Request) -> Result<Value, String> {
        match request {
            Request::Init {
                path,
                apps,
                now,
                hour,
                retain_input,
            } => {
                let retained = retain_input && self.path.as_ref() == Some(&path);
                self.voice.cancel();
                if !retained {
                    self.input = Input::default();
                    self.speech_results = None;
                }
                self.context = (now, hour);
                self.path = Some(path.clone());
                self.preferences_initialized = false;
                let warning = match storage::load(&path) {
                    Ok(prefs) => { self.preferences = prefs; self.preferences_initialized = true; None },
                    Err(_) => Some("Saved preferences could not be read. Your original file has been preserved."),
                };
                self.catalog_warning = self
                    .catalog
                    .replace(apps)
                    .err()
                    .or_else(|| self.catalog.label_warning())
                    .map(str::to_owned);
                let mut view = self.current_view("");
                view["input_retained"] = json!(retained);
                self.storage_warning = warning.map(str::to_owned);
                if let Some(warning) = warning {
                    view["message"] = json!(warning);
                }
                Ok(view)
            }
            Request::Location {
                permission,
                requested,
                fix,
                now,
            } => {
                if permission {
                    self.location_notice = None;
                } else if requested || self.preferences.location_enabled {
                    self.location_notice = Some("Location denied. Time-based suggestions, typing and handwriting still work. Enable location in Android app settings to try again.".into());
                }
                self.location = if permission && self.preferences.location_enabled {
                    fix.filter(|fix| fix.area(now).is_some())
                } else {
                    None
                };
                if !permission && self.preferences.location_enabled {
                    // Revocation forgets learned places even if storage is temporarily unwritable.
                    self.preferences
                        .apply(Change::Location { enabled: false })?;
                    if let Some(path) = &self.path {
                        if storage::save(path, &self.preferences).is_err() {
                            self.storage_warning = Some("Could not save location revocation. Retry Disable in Location learning.".into());
                        }
                    }
                }
                Ok(json!({}))
            }
            Request::Contacts {
                permission,
                requested,
                entries,
                error,
            } => {
                if !permission && (requested || self.preferences.contacts_enabled) {
                    self.contacts_notice = Some("Contacts denied. App search still works. Enable access in Android app settings and opt in again to search contacts.".into());
                    self.preferences.contacts_enabled = false;
                    if let Some(path) = &self.path {
                        if storage::save(path, &self.preferences).is_err() {
                            self.storage_warning =
                                Some("Could not save contact permission change.".into());
                        }
                    }
                } else if permission {
                    self.contacts_notice = None;
                }
                let enabled = permission && self.preferences.contacts_enabled;
                let problem = self
                    .contacts
                    .replace(enabled && error.is_empty(), entries)
                    .err();
                if let Some(problem) = problem {
                    self.contacts_notice = Some(problem.into());
                } else if !error.is_empty() {
                    self.contacts_notice = Some(error);
                }
                Ok(json!({}))
            }
            Request::ContactSearch { query } => {
                let contacts = self.contacts.search(&query);
                let message = if !self.preferences.contacts_enabled {
                    "Enable Contact search in Launcher settings."
                } else if let Some(notice) = &self.contacts_notice {
                    notice
                } else if query.trim().is_empty() {
                    "Type a contact name."
                } else if contacts.is_empty() {
                    "No matching contacts."
                } else {
                    "Choose a contact, then Call or Message."
                };
                Ok(json!({"contacts": contacts, "message": message}))
            }
            Request::ContactAction { id, message } => {
                Ok(json!({"uri":self.contacts.action(id,message)?}))
            }
            Request::Calendar {
                permission,
                requested,
                entries,
                error,
                now,
            } => {
                if !permission && (requested || self.preferences.calendar_enabled) {
                    self.calendar_notice = Some("Calendar denied. App search and the calendar shortcut still work. Enable access in Android app settings and opt in again to show events.".into());
                    self.preferences.calendar_enabled = false;
                    if let Some(path) = &self.path {
                        if storage::save(path, &self.preferences).is_err() {
                            self.storage_warning =
                                Some("Could not save calendar permission change.".into());
                        }
                    }
                } else if permission {
                    self.calendar_notice = None;
                }
                let enabled = permission && self.preferences.calendar_enabled;
                let problem = self
                    .events
                    .replace(enabled && error.is_empty(), entries)
                    .err();
                if let Some(problem) = problem {
                    self.calendar_notice = Some(problem.into());
                } else if !error.is_empty() {
                    self.calendar_notice = Some(error);
                }
                Ok(
                    json!({"enabled":enabled,"event":self.events.next(now),"message":"No upcoming events"}),
                )
            }
            Request::CalendarAction { id, start, now } => {
                let event = self
                    .events
                    .action(id, start, now)
                    .ok_or("Event is no longer available. The header has been refreshed.")?;
                Ok(json!({"event":event}))
            }
            Request::Media {
                permission,
                sessions,
            } => {
                self.media
                    .replace(permission && self.preferences.media_enabled, sessions)?;
                Ok(json!({"session":self.media.current()}))
            }
            Request::MediaAction { id, command } => {
                self.media.command(&id, &command)?;
                Ok(json!({"allowed":true}))
            }
            Request::Widgets => Ok(
                json!({"widgets":self.preferences.widgets,"pending":self.widgets.pending(),"pending_state":self.widgets.snapshot(),"can_reconcile":self.preferences_initialized && self.storage_warning.is_none(),
                "sizes":[{"id":"small","label":"Small"},{"id":"wide","label":"Wide"},{"id":"tall","label":"Tall"}]}),
            ),
            Request::WidgetRestore { pending, owned } => {
                if !self.preferences_initialized || self.storage_warning.is_some() {
                    return Err(
                        "Saved preferences are unavailable. The pending widget was not restored."
                            .into(),
                    );
                }
                self.widgets
                    .restore(pending, &owned, &self.preferences.widgets)?;
                Ok(json!({}))
            }
            Request::WidgetBegin { id } => {
                if self.preferences.widgets.len() >= 8 {
                    return Err(
                        "Eight widgets is the limit. Remove one before adding another.".into(),
                    );
                }
                self.widgets.begin(id)?;
                Ok(json!({"widget_effect":"pick","id":id}))
            }
            Request::WidgetResult {
                id,
                configuration,
                accepted,
                needs_configuration,
            } => {
                use inkthrum_core::widgets::Effect;
                match self
                    .widgets
                    .result(id, configuration, accepted, needs_configuration)?
                {
                    Effect::Configure(id) => Ok(json!({"widget_effect":"configure","id":id})),
                    Effect::Discard(id) => Ok(json!({"widget_effect":"discard","id":id})),
                    Effect::Commit(id) => match self.dispatch(Request::Preference {
                        change: Change::AddWidget { id },
                    }) {
                        Ok(_) => Ok(json!({"widget_effect":"added","id":id})),
                        Err(message) => {
                            Ok(json!({"widget_effect":"discard","id":id,"message":message}))
                        }
                    },
                }
            }
            Request::Settled => Ok(json!({"refresh":self.refresh_gate.settled()})),
            Request::DismissNotices => {
                self.dismiss_denials();
                Ok(json!({}))
            }
            Request::Pointer { held } => {
                if held {
                    self.dismiss_denials();
                }
                Ok(json!({"refresh":self.refresh_gate.pointer(held)}))
            }
            Request::RefreshAllowed { writing } => {
                Ok(json!({"allowed":self.refresh_gate.request(writing)}))
            }
            Request::Refresh { apps } => {
                self.catalog_warning = self
                    .catalog
                    .replace(apps)
                    .err()
                    .or_else(|| self.catalog.label_warning())
                    .map(str::to_owned);
                Ok(json!({}))
            }
            Request::Home { now, hour } => {
                self.context = (now, hour);
                self.input.set_text(String::new())?;
                self.speech_results = None;
                Ok(self.home(now, hour))
            }
            Request::Search { query } => match self.input.set_text(query) {
                Ok(()) => {
                    self.speech_results = None;
                    Ok(self.search_view(""))
                }
                Err(notice) => Ok(self.current_view(notice)),
            },
            Request::All => {
                self.input.set_text(String::new())?;
                self.speech_results = None;
                let apps: Vec<Value> = self
                    .catalog
                    .all()
                    .into_iter()
                    .map(|app| {
                        let mut row = json!(app);
                        if self.preferences.hidden.contains(&app.id.key()) {
                            row["hidden"] = json!(true);
                        }
                        row
                    })
                    .collect();
                Ok(
                    json!({ "query": "", "letters": [], "apps": apps, "message": "All apps · alphabetical", "sections": self.catalog.sections().into_iter().map(|(letter,position)| json!({"letter":letter,"position":position})).collect::<Vec<_>>() }),
                )
            }
            Request::Settings => Ok(self.settings_view()),
            Request::FavoriteSlots { id } => {
                let mut slots = self.favorite_view();
                let key = id.key();
                let pinned = self.preferences.favorites.iter().position(|k| *k == key);
                if self.preferences.favorites.len() < 4 && pinned.is_none() {
                    let slot = self.preferences.favorites.len();
                    slots
                        .as_array_mut()
                        .ok_or("Favorite slots unavailable")?
                        .push(json!({"label":"Empty", "slot":slot}));
                }
                Ok(
                    json!({"slots":slots, "pinned_slot":pinned, "hidden":self.preferences.hidden.contains(&key)}),
                )
            }
            Request::Preference { change } => {
                if let Some(id) = change.app_id() {
                    if !self.catalog.all().iter().any(|app| &app.id == id) {
                        return Err("This app is unavailable".into());
                    }
                }
                let location_change = matches!(change, Change::Location { .. });
                let mut next = self.preferences.clone();
                next.apply(change)?;
                let path = self.path.as_ref().ok_or("Storage is not initialized")?;
                storage::save(path, &next)
                    .map_err(|_| "Could not save preferences. Existing choices are unchanged.")?;
                self.preferences = next;
                self.preferences_initialized = true;
                if !self.preferences.weather_enabled {
                    self.weather.synchronize(false, false, false);
                }
                if !self.preferences.media_enabled {
                    self.media.replace(false, vec![])?;
                }
                if !self.preferences.calendar_enabled {
                    self.events.replace(false, vec![])?;
                    self.calendar_notice = None;
                }
                if !self.preferences.contacts_enabled {
                    self.contacts.replace(false, vec![])?;
                    self.contacts_notice = None;
                }
                if location_change {
                    self.location_notice = None;
                    self.location = None;
                }
                self.storage_warning = None;
                Ok(self.settings_view())
            }
            Request::Launched { id, now, hour } => {
                if !self.catalog.all().iter().any(|app| app.id == id) {
                    return Err("The app is no longer available".into());
                }
                let area = self.location.and_then(|fix| fix.area(now));
                self.preferences.record_context_launch(&id, area.as_ref());
                self.preferences.record_launch(&id, now, hour);
                let path = self.path.as_ref().ok_or("Storage is not initialized")?;
                if storage::save(path, &self.preferences).is_err() {
                    let warning = "Could not save learning. Existing data has been preserved.";
                    self.storage_warning = Some(warning.to_owned());
                    return Err(warning.into());
                }
                self.storage_warning = None;
                Ok(json!({}))
            }
            Request::WeatherWatchStart => Ok(json!({"token":self.weather.watch_network()?})),
            Request::WeatherWatchStop => {
                self.weather.stop_network_watch();
                Ok(json!({}))
            }
            Request::WeatherNetwork {
                token,
                permission,
                online,
                now,
            } => {
                let Some(cancel) = self.weather.network_changed(
                    token,
                    self.preferences.weather_enabled,
                    permission,
                    online,
                ) else {
                    return Ok(json!({}));
                };
                Ok(
                    json!({"cancel_transport":cancel,"weather":self.weather.view(self.preferences.weather_enabled,self.preferences.weather_unit,now)}),
                )
            }
            Request::WeatherState {
                permission,
                online,
                now,
            } => {
                self.weather
                    .synchronize(self.preferences.weather_enabled, permission, online);
                Ok(
                    json!({"weather":self.weather.view(self.preferences.weather_enabled,self.preferences.weather_unit,now)}),
                )
            }
            Request::WeatherRefresh {
                permission,
                online,
                fix,
                now,
            } => {
                let fetch = self.weather.refresh(
                    self.preferences.weather_enabled,
                    permission,
                    online,
                    fix,
                    now,
                );
                Ok(
                    json!({"fetch":fetch,"location_needed":self.weather.location_needed(),"weather":self.weather.view(self.preferences.weather_enabled,self.preferences.weather_unit,now)}),
                )
            }
            Request::WeatherFinish {
                token,
                body,
                failure,
                now,
            } => {
                let response = match failure {
                    Some(failure) => Err(failure),
                    None => body
                        .as_deref()
                        .ok_or(inkthrum_core::weather::Failure::Transport),
                };
                self.weather.finish(token, response, now);
                Ok(
                    json!({"weather":self.weather.view(self.preferences.weather_enabled,self.preferences.weather_unit,now)}),
                )
            }
            Request::WeatherCancel { now } => {
                self.weather.cancel();
                Ok(
                    json!({"weather":self.weather.view(self.preferences.weather_enabled,self.preferences.weather_unit,now)}),
                )
            }
            Request::CurrentSearch { now, hour } => {
                if let (Some(now), Some(hour)) = (now, hour) {
                    self.context = (now, hour);
                }
                Ok(self.current_view(""))
            }
            Request::Ink { strokes } => {
                let result = self.input.ink_for_apps(
                    &self.recognizer,
                    &strokes,
                    &self.catalog,
                    &self.preferences,
                );
                self.speech_results = None;
                let message = match result {
                    InkResult::Letter => "Swipe left to erase",
                    InkResult::Erased => "Last letter erased",
                    InkResult::Unrecognized => "Letter not recognized. Try again, or use Type.",
                    InkResult::Limit => "The query is full. Swipe left to erase a letter.",
                };
                Ok(self.search_view(message))
            }
            Request::Correct { letter } => {
                self.input.correct(letter)?;
                self.speech_results = None;
                Ok(self.search_view("Letter corrected"))
            }
            Request::Erase => {
                self.input.erase();
                self.speech_results = None;
                Ok(self.search_view("Last letter erased"))
            }
            Request::Press {
                permission,
                on_device,
            } => Ok(effect(self.voice.press(permission, on_device))),
            Request::Release => Ok(effect(self.voice.release())),
            Request::Cancel => Ok(effect(self.voice.cancel())),
            Request::Speech {
                session,
                alternatives,
            } => {
                if !self.voice.finish(session) {
                    return Ok(json!({}));
                }
                self.input.set_text(String::new())?;
                self.speech_results = Some(SpeechResults {
                    heard: alternatives
                        .first()
                        .map(|text| text.chars().take(120).collect())
                        .unwrap_or_default(),
                    ids: self
                        .catalog
                        .voice_matches(&alternatives, &self.preferences)
                        .into_iter()
                        .map(|app| app.id.clone())
                        .collect(),
                });
                Ok(self.current_view(""))
            }
        }
    }

    // A new user action dismisses permission guidance. Passive refreshes and
    // provider errors must survive until the user has had a chance to read them.
    fn dismiss_denials(&mut self) {
        self.location_notice = None;
        if !self.preferences.calendar_enabled {
            self.calendar_notice = None;
        }
        if !self.preferences.contacts_enabled {
            self.contacts_notice = None;
        }
    }

    fn favorite_view(&self) -> Value {
        let apps = self.catalog.all();
        json!(self
            .preferences
            .favorites
            .iter()
            .take(4)
            .enumerate()
            .map(|(slot, key)| {
                let mut value = apps
                    .iter()
                    .find(|app| app.id.key() == *key)
                    .map_or_else(
                        || json!({"label":"Unavailable app", "profile":key.split_once(':').and_then(|(profile,_)|profile.parse::<u64>().ok())}),
                        |app| json!(app),
                    );
                value["slot"] = json!(slot);
                value
            })
            .collect::<Vec<_>>())
    }
    fn settings_view(&self) -> Value {
        let all = self.catalog.all();
        let hidden: Vec<_> = all
            .iter()
            .filter(|app| self.preferences.hidden.contains(&app.id.key()))
            .collect();
        let launches: u64 = self
            .preferences
            .usage
            .values()
            .map(|u| u64::from(u.count))
            .sum();
        json!({"favorites":self.favorite_view(), "hidden":hidden, "all_apps":all,
            "web_enabled":self.preferences.web_enabled, "provider":self.preferences.provider,
            "tutorial_seen":self.preferences.tutorial_seen, "launches":launches,
            "learned_apps":self.preferences.usage.len(), "location_enabled":self.preferences.location_enabled, "contacts_enabled":self.preferences.contacts_enabled, "calendar_enabled":self.preferences.calendar_enabled, "media_enabled":self.preferences.media_enabled, "weather_enabled":self.preferences.weather_enabled, "weather_unit":self.preferences.weather_unit, "weather_consent":inkthrum_core::weather::CONSENT, "wallpaper":self.preferences.wallpaper, "framed_icons":self.preferences.framed_icons})
    }

    fn current_view(&self, notice: &str) -> Value {
        if let Some(speech) = &self.speech_results {
            let available = self.catalog.all();
            let apps: Vec<_> = speech
                .ids
                .iter()
                .filter_map(|id| {
                    available
                        .iter()
                        .find(|app| app.id == *id && !self.preferences.hidden.contains(&id.key()))
                })
                .collect();
            let message = if !notice.is_empty() {
                notice
            } else if apps.is_empty() {
                "No speech match. Try again or type an app name."
            } else {
                "Closest app names · tap to open"
            };
            json!({"query":"", "letters":[], "apps":apps, "message":message, "heard":speech.heard})
        } else if self.input.query().is_empty() && notice.is_empty() {
            self.home(self.context.0, self.context.1)
        } else {
            self.search_view(notice)
        }
    }

    fn search_view(&self, notice: &str) -> Value {
        let apps = if self.input.query().is_empty() {
            self.catalog.contextual_recommendations(
                &self.preferences,
                self.context.0,
                self.context.1,
                self.location
                    .and_then(|fix| fix.area(self.context.0))
                    .as_ref(),
            )
        } else {
            self.catalog.search_input(&self.input, &self.preferences)
        };
        let message = if apps.is_empty() {
            "No matching apps. Try another name or Apps."
        } else if notice.is_empty() {
            ""
        } else {
            notice
        };
        let letters: Vec<String> = self
            .input
            .alternatives()
            .iter()
            .map(char::to_string)
            .collect();
        json!({ "query": self.input.query(), "letters": letters, "apps": apps, "message": message })
    }

    fn home(&self, now: u64, hour: u8) -> Value {
        json!({ "query": "", "letters": [], "apps": self.catalog.contextual_recommendations(&self.preferences, now, hour, self.location.and_then(|fix| fix.area(now)).as_ref()), "message": "Suggested apps" })
    }
}

fn effect(effect: Effect) -> Value {
    match effect {
        Effect::None => json!({}),
        Effect::RequestPermission => {
            json!({ "effect": "permission", "message": "Microphone access is needed for hold-to-talk. Typing still works." })
        }
        Effect::Unavailable => {
            json!({ "message": "Offline speech is unavailable on this device. Type or draw an app name." })
        }
        Effect::Start(session) => {
            json!({ "effect": "start", "session": session, "timeout_ms": inkthrum_core::voice::RECORD_LIMIT_MS, "tail_ms": inkthrum_core::voice::RELEASE_TAIL_MS, "message": "Listening on device · release to find apps" })
        }
        Effect::Stop(session) => {
            json!({ "effect": "stop", "session": session, "timeout_ms": inkthrum_core::voice::FINISH_TIMEOUT_MS, "message": "Finding matching apps…" })
        }
        Effect::Cancel(session) => {
            json!({ "effect": "cancel", "session": session, "message": "Recording cancelled" })
        }
    }
}

fn dispatch(text: &str) -> Value {
    if text.len() > 1024 * 1024 {
        return json!({ "message": "Input is too large" });
    }

    let result = serde_json::from_str::<Request>(text)
        .map_err(|_| "Invalid input".to_owned())
        .and_then(|request| {
            ENGINE
                .get_or_init(|| Mutex::new(Engine::default()))
                .lock()
                .map_err(|_| "Launcher state is unavailable".to_owned())?
                .respond(request)
        });
    result.unwrap_or_else(|error| json!({ "message": error }))
}

// JNI requires an externally named symbol. All JNI operations below use the
// checked jni crate API; no raw pointer is dereferenced by application code.
#[no_mangle]
pub extern "system" fn Java_dev_inkthrum_HomeActivity_call(
    mut env: JNIEnv,
    _class: JClass,
    request: JString,
) -> jstring {
    let input: String = match env.get_string(&request) {
        Ok(s) => s.into(),
        Err(_) => return std::ptr::null_mut(),
    };
    let output = dispatch(&input).to_string();
    match env.new_string(output) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[cfg(test)]
mod configuration_tests;

#[cfg(test)]
mod contact_tests;

#[cfg(test)]
mod calendar_refresh_tests;

#[cfg(test)]
mod widget_restore_tests;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn unavailable_favorite_keeps_display_profile_without_becoming_launchable() {
        for profile in [0, 7, 42] {
            let mut engine = Engine::default();
            engine
                .preferences
                .favorites
                .push(format!("{profile}:example/.Main"));
            let view = engine.favorite_view();
            assert_eq!(view[0]["profile"], profile);
            assert_eq!(view[0]["label"], "Unavailable app");
            assert!(view[0].get("id").is_none());
        }
    }

    #[test]
    fn favorite_presentation_remains_bounded_for_invalid_memory_state() {
        let mut engine = Engine::default();
        engine.preferences.favorites = (0..5).map(|n| format!("0:test/App{n}")).collect();
        let view = engine.favorite_view();
        let rows = view.as_array().unwrap();
        assert_eq!(rows.len(), 4);
        assert_eq!(rows[3]["slot"], 3);
    }

    pub(super) fn app(label: &str) -> App {
        App {
            id: AppId {
                profile: 0,
                component: format!("test/{label}"),
            },
            label: label.into(),
            available: true,
        }
    }

    #[test]
    fn widget_reconciliation_requires_authoritative_preferences_even_with_bad_catalog() {
        let dir = std::env::temp_dir().join(format!("inkthrum-widget-init-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let path = dir.join("state.json");
        let mut engine = Engine::default();
        assert_eq!(
            engine.respond(Request::Widgets).unwrap()["can_reconcile"],
            false
        );
        let mut prefs = Preferences::default();
        prefs.widgets.push(inkthrum_core::widgets::Widget {
            id: 7,
            width: 1,
            height: 160,
            light_background: false,
            high_contrast: false,
        });
        storage::save(&path, &prefs).unwrap();
        let init = |apps| Request::Init {
            retain_input: false,
            path: path.clone(),
            apps,
            now: 0,
            hour: 0,
        };
        let view = engine
            .respond(init(vec![app("Duplicate"), app("Duplicate")]))
            .unwrap();
        assert!(view["message"]
            .as_str()
            .unwrap()
            .contains("Invalid or duplicate"));
        let widgets = engine.respond(Request::Widgets).unwrap();
        assert_eq!(widgets["widgets"][0]["id"], 7);
        assert_eq!(widgets["can_reconcile"], true);
        assert_eq!(storage::load(&path).unwrap(), prefs);
        std::fs::write(&path, "broken").unwrap();
        engine.respond(init(vec![])).unwrap();
        assert_eq!(
            engine.respond(Request::Widgets).unwrap()["can_reconcile"],
            false
        );
        assert_eq!(std::fs::read_to_string(&path).unwrap(), "broken");
        std::fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn oversized_label_keeps_catalog_and_preferences_usable() {
        let dir = std::env::temp_dir().join(format!("inkthrum-label-init-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let path = dir.join("state.json");
        let mut long = app("Long");
        long.label = "界".repeat(257);
        let mut engine = Engine::default();
        let view = engine
            .respond(Request::Init {
                retain_input: false,
                path: path.clone(),
                apps: vec![app("Clock"), long.clone()],
                now: 0,
                hour: 0,
            })
            .unwrap();
        assert!(view["message"].as_str().unwrap().contains("shortened"));
        let catalog = engine.catalog.all();
        assert_eq!(catalog.len(), 2);
        let bounded = catalog.iter().find(|app| app.id == long.id).unwrap();
        assert_eq!(bounded.label.chars().count(), 256);
        assert!(bounded.label.ends_with('…'));
        engine
            .respond(Request::Preference {
                change: Change::TutorialSeen,
            })
            .unwrap();
        assert!(storage::load(&path).unwrap().tutorial_seen);
        engine
            .respond(Request::Refresh {
                apps: vec![app("Clock")],
            })
            .unwrap();
        assert!(engine.catalog.label_warning().is_none());
        std::fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn location_revocation_forgets_context_even_without_writable_storage() {
        let mut engine = Engine::default();
        engine.preferences.location_enabled = true;
        let fix = inkthrum_core::context::Fix {
            latitude: 10.0,
            longitude: 20.0,
            accuracy: 10.0,
            time: 1000,
        };
        engine
            .preferences
            .record_context_launch(&app("Clock").id, fix.area(1000).as_ref());
        engine
            .respond(Request::Location {
                permission: true,
                requested: false,
                fix: Some(fix),
                now: 1000,
            })
            .unwrap();
        assert!(engine.location.is_some());
        engine
            .respond(Request::Location {
                permission: false,
                requested: true,
                fix: Some(fix),
                now: 1000,
            })
            .unwrap();
        assert!(engine.location.is_none());
        let denied = engine
            .respond(Request::Home { now: 1000, hour: 8 })
            .unwrap();
        assert!(denied["message"]
            .as_str()
            .unwrap()
            .contains("Location denied"));
        assert!(!engine.preferences.location_enabled);
        assert!(engine
            .preferences
            .usage
            .values()
            .all(|u| u.areas.is_empty()));
    }

    #[test]
    fn constrained_speech_falls_back_only_without_a_visible_match() {
        let mut engine = Engine::default();
        engine
            .catalog
            .replace(vec![App {
                id: AppId {
                    profile: 0,
                    component: "settings/Main".into(),
                },
                label: "Settings".into(),
                available: true,
            }])
            .unwrap();
        assert!(engine.speech_has_matches(r#"{"alternatives":[{"text":"open settings"}]}"#));
        assert!(!engine.speech_has_matches(r#"{"alternatives":[{"text":"[unk]"}]}"#));
        assert!(!engine.speech_has_matches(r#"{"alternatives":[{"text":"purple elephant"}]}"#));
        assert!(!engine.speech_has_matches("invalid"));
    }

    #[test]
    fn accepted_speech_clears_ink_but_stale_speech_preserves_it() {
        let mut engine = Engine::default();
        engine
            .catalog
            .replace(vec![app("Mail"), app("Files")])
            .unwrap();
        engine
            .respond(Request::Ink {
                strokes: vec![vec![
                    inkthrum_core::ink::Point { x: 0.0, y: 0.0 },
                    inkthrum_core::ink::Point { x: 0.0, y: 100.0 },
                    inkthrum_core::ink::Point { x: 100.0, y: 100.0 },
                ]],
            })
            .unwrap();
        let started = engine
            .respond(Request::Press {
                permission: true,
                on_device: true,
            })
            .unwrap();
        let session = started["session"].as_u64().unwrap();
        assert_eq!(
            engine
                .respond(Request::Speech {
                    session: session + 1,
                    alternatives: vec!["Mail".into()]
                })
                .unwrap(),
            json!({})
        );
        assert_eq!(engine.input.query(), "l");
        assert!(!engine.input.alternatives().is_empty());
        engine.respond(Request::Release).unwrap();
        let response = engine
            .respond(Request::Speech {
                session,
                alternatives: vec!["Mail".into()],
            })
            .unwrap();
        assert_eq!(response["apps"][0]["label"], "Mail");
        assert_eq!(response["query"], "");
        assert_eq!(response["letters"], json!([]));
        assert!(engine.input.query().is_empty());
        assert!(engine.respond(Request::Correct { letter: 'L' }).is_err());
    }

    #[test]
    fn already_pinned_app_has_no_impossible_empty_slot() {
        let mut engine = Engine::default();
        let pinned = app("Clock");
        engine.preferences.favorites.push(pinned.id.key());
        let existing = engine
            .respond(Request::FavoriteSlots { id: pinned.id })
            .unwrap();
        assert_eq!(existing["pinned_slot"], 0);
        assert_eq!(existing["slots"].as_array().unwrap().len(), 1);
        let new = engine
            .respond(Request::FavoriteSlots {
                id: app("Settings").id,
            })
            .unwrap();
        assert_eq!(new["slots"].as_array().unwrap().len(), 2);
        assert_eq!(new["slots"][1]["label"], "Empty");
    }

    #[test]
    fn newer_input_cancels_pending_speech_and_rejects_its_callback() {
        for request in [
            Request::Search {
                query: "Clock".into(),
            },
            Request::All,
            Request::Home { now: 0, hour: 0 },
            Request::Erase,
            Request::Ink { strokes: vec![] },
        ] {
            let mut engine = Engine::default();
            engine
                .catalog
                .replace(vec![app("Clock"), app("Settings")])
                .unwrap();
            let started = engine
                .respond(Request::Press {
                    permission: true,
                    on_device: true,
                })
                .unwrap();
            engine.respond(Request::Release).unwrap();
            let view = engine.respond(request).unwrap();
            assert_eq!(view["effect"], "cancel");
            let query = engine.input.query().to_string();
            assert_eq!(
                engine
                    .respond(Request::Speech {
                        session: started["session"].as_u64().unwrap(),
                        alternatives: vec!["Settings".into()]
                    })
                    .unwrap(),
                json!({})
            );
            assert_eq!(engine.input.query(), query);
        }
    }

    #[test]
    fn typed_replacement_and_rejection_always_return_authoritative_rows_and_query() {
        let mut engine = Engine::default();
        engine.catalog.replace(vec![app("Clock")]).unwrap();
        let matched = engine
            .respond(Request::Search {
                query: "clock".into(),
            })
            .unwrap();
        assert_eq!(matched["apps"][0]["label"], "Clock");
        let punctuation = engine
            .respond(Request::Search {
                query: "---".into(),
            })
            .unwrap();
        assert_eq!(punctuation["query"], "---");
        assert_eq!(punctuation["apps"].as_array().unwrap().len(), 0);
        let rejected = engine
            .respond(Request::Search {
                query: "x".repeat(65),
            })
            .unwrap();
        assert_eq!(rejected["query"], "---");
        assert_eq!(rejected["apps"].as_array().unwrap().len(), 0);
    }

    #[test]
    fn unmatched_ink_keeps_no_match_guidance() {
        let mut engine = Engine::default();
        engine.catalog.replace(vec![app("Clock")]).unwrap();
        engine
            .respond(Request::Search {
                query: "zzzz".into(),
            })
            .unwrap();
        let response = engine
            .respond(Request::Ink {
                strokes: vec![vec![
                    inkthrum_core::ink::Point { x: 0.0, y: 0.0 },
                    inkthrum_core::ink::Point { x: 0.0, y: 100.0 },
                ]],
            })
            .unwrap();
        assert!(response["query"].as_str().unwrap().starts_with("zzzz"));
        assert_eq!(response["query"].as_str().unwrap().len(), 5);
        assert_eq!(response["apps"].as_array().unwrap().len(), 0);
        assert!(response["message"]
            .as_str()
            .unwrap()
            .contains("No matching apps"));
    }

    #[test]
    fn rejected_catalog_refresh_keeps_rows_and_visible_warning() {
        let mut engine = Engine::default();
        engine.catalog.replace(vec![app("Clock")]).unwrap();
        engine
            .respond(Request::Refresh {
                apps: vec![app("Duplicate"), app("Duplicate")],
            })
            .unwrap();
        let view = engine.respond(Request::Home { now: 0, hour: 0 }).unwrap();
        assert_eq!(view["apps"][0]["label"], "Clock");
        assert!(view["message"]
            .as_str()
            .unwrap()
            .contains("Invalid or duplicate"));
        engine
            .respond(Request::Refresh {
                apps: vec![app("Clock")],
            })
            .unwrap();
        let view = engine.respond(Request::All).unwrap();
        assert_eq!(view["message"], "All apps · alphabetical");
    }

    #[test]
    fn corruption_notice_survives_initial_resume_and_search() {
        let dir = std::env::temp_dir().join(format!("inkthrum-bridge-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let path = dir.join("state.json");
        std::fs::write(&path, "broken").unwrap();
        let mut engine = Engine::default();
        engine
            .respond(Request::Init {
                retain_input: false,
                path: path.clone(),
                apps: vec![app("Clock")],
                now: 0,
                hour: 0,
            })
            .unwrap();
        engine
            .respond(Request::Refresh {
                apps: vec![app("Clock")],
            })
            .unwrap();
        for request in [
            Request::Home { now: 0, hour: 0 },
            Request::Search { query: "cl".into() },
        ] {
            let result = engine.respond(request).unwrap();
            assert!(result["message"].as_str().unwrap().contains("preserved"));
        }
        assert_eq!(std::fs::read_to_string(path).unwrap(), "broken");
        std::fs::remove_dir_all(dir).unwrap();
    }
    #[test]
    fn successful_save_clears_a_transient_storage_warning() {
        let dir =
            std::env::temp_dir().join(format!("inkthrum-bridge-recovery-{}", std::process::id()));
        let mut engine = Engine::default();
        let id = app("Clock").id;
        engine
            .respond(Request::Init {
                retain_input: false,
                path: dir.join("state.json"),
                apps: vec![app("Clock")],
                now: 0,
                hour: 0,
            })
            .unwrap();
        assert!(engine
            .respond(Request::Launched {
                id: id.clone(),
                now: 1,
                hour: 0
            })
            .is_err());
        assert!(engine.storage_warning.is_some());
        std::fs::create_dir_all(&dir).unwrap();
        engine
            .respond(Request::Launched {
                id,
                now: 2,
                hour: 0,
            })
            .unwrap();
        assert!(engine.storage_warning.is_none());
        std::fs::remove_dir_all(dir).unwrap();
    }
}

#[cfg(target_os = "android")]
mod decoder;

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_dev_inkthrum_OfflineSpeech_decode(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
    samples: jni::objects::JShortArray,
) -> jstring {
    let result = (|| {
        let length = env
            .get_array_length(&samples)
            .map_err(|_| "Missing audio")?;
        if !(1..=240000).contains(&length) {
            return Err("Invalid audio length");
        }
        let mut pcm = vec![0_i16; length as usize];
        env.get_short_array_region(&samples, 0, &mut pcm)
            .map_err(|_| "Cannot read audio")?;
        let path: String = env
            .get_string(&path)
            .map_err(|_| "Invalid model path")?
            .into();
        let phrases = {
            let engine = ENGINE
                .get_or_init(|| Mutex::new(Engine::default()))
                .lock()
                .map_err(|_| "Speech catalog unavailable")?;
            engine.catalog.speech_phrases(&engine.preferences)
        };
        decoder::decode(&path, &pcm, &phrases, |decoded| {
            ENGINE
                .get()
                .and_then(|engine| engine.lock().ok())
                .is_some_and(|engine| engine.speech_has_matches(decoded))
        })
    })();
    let json = result.unwrap_or_else(|error| json!({"error": error}).to_string());
    env.new_string(json)
        .map_or(std::ptr::null_mut(), |s| s.into_raw())
}

#[cfg(test)]
mod handwriting_refresh_tests {
    use super::*;
    use inkthrum_core::ink::Point;
    #[test]
    fn stem_prefers_visible_prefix_then_substring_and_keeps_both_choices() {
        for (labels, hidden, prefix, expected) in [
            (vec!["Lamp", "Files", "Mirror"], false, "", "l"),
            (vec!["Lamp", "Mirror"], true, "", "i"),
            (vec!["Clock"], false, "", "l"),
            (vec!["Files", "Flow", "Flute"], false, "f", "fl"),
            (vec!["Files", "Flow", "Film"], false, "f", "fi"),
        ] {
            let mut engine = Engine::default();
            engine
                .catalog
                .replace(
                    labels
                        .iter()
                        .map(|name| App {
                            id: AppId {
                                profile: 0,
                                component: name.to_string(),
                            },
                            label: name.to_string(),
                            available: true,
                        })
                        .collect(),
                )
                .unwrap();
            if hidden {
                engine.preferences.hidden.insert("0:Lamp".into());
            }
            engine.input.set_text(prefix.to_owned()).unwrap();
            let view = engine
                .respond(Request::Ink {
                    strokes: vec![vec![Point { x: 30., y: 100. }, Point { x: 31., y: 2. }]],
                })
                .unwrap();
            assert_eq!(view["query"], expected);
            let pair = &view["letters"].as_array().unwrap()[..2];
            assert!(pair.iter().any(|v| v == "I") && pair.iter().any(|v| v == "L"));
        }
    }
    #[test]
    fn ambiguous_ink_survives_catalog_and_non_edit_search_refresh() {
        let mut engine = Engine::default();
        engine
            .catalog
            .replace(vec![App {
                id: AppId {
                    profile: 0,
                    component: "fixture/.Ibis".into(),
                },
                label: "Ibis".into(),
                available: true,
            }])
            .unwrap();
        let view = engine
            .respond(Request::Ink {
                strokes: vec![vec![Point { x: 20., y: 20. }, Point { x: 21., y: 180. }]],
            })
            .unwrap();
        assert_eq!(view["query"], "i");
        assert_eq!(view["apps"][0]["label"], "Ibis");
        assert!(view["letters"].as_array().unwrap().iter().any(|v| v == "I"));
        let next = engine
            .respond(Request::CurrentSearch {
                now: None,
                hour: None,
            })
            .unwrap();
        assert_eq!(next["apps"], view["apps"]);
        assert_eq!(next["letters"], view["letters"]);
        engine
            .respond(Request::Search { query: "l".into() })
            .unwrap();
        let typed = engine
            .respond(Request::CurrentSearch {
                now: None,
                hour: None,
            })
            .unwrap();
        assert!(typed["apps"].as_array().unwrap().is_empty());
        assert!(typed["letters"].as_array().unwrap().is_empty());
    }
}
