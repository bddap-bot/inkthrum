use super::tests::app;
use super::*;

#[test]
fn configuration_retention_requires_the_same_state_path() {
    let first = std::env::temp_dir().join(format!("inkthrum-retain-first-{}", std::process::id()));
    let second = first.with_extension("other");
    let mut engine = Engine::default();
    engine.respond(configuration_init(&first, false)).unwrap();
    engine
        .respond(Request::Search {
            query: "Clock".into(),
        })
        .unwrap();
    let changed = engine.respond(configuration_init(&second, true)).unwrap();
    assert_eq!(changed["query"], "");
    assert_eq!(changed["message"], "Suggested apps");
    assert_eq!(engine.respond(current_input()).unwrap()["query"], "");
}

#[test]
fn configuration_speech_results_keep_profile_identity_when_components_match() {
    let mut personal = app("Settings");
    personal.available = false;
    let mut work = app("Settings");
    work.id.profile = 7;
    let mut engine = Engine::default();
    engine
        .respond(Request::Refresh {
            apps: vec![personal.clone(), work.clone()],
        })
        .unwrap();
    let accepted = accepted_settings(&mut engine);
    assert_eq!(accepted["heard"], "open settigns");
    assert_eq!(
        engine.respond(current_input()).unwrap()["heard"],
        "open settigns"
    );
    assert_eq!(accepted["apps"].as_array().unwrap().len(), 1);
    assert_eq!(accepted["apps"][0]["id"]["profile"], 7);
    personal.available = true;
    engine
        .respond(Request::Refresh {
            apps: vec![personal.clone(), work],
        })
        .unwrap();
    assert_eq!(
        engine.respond(current_input()).unwrap()["apps"],
        accepted["apps"]
    );
    engine
        .respond(Request::Refresh {
            apps: vec![personal],
        })
        .unwrap();
    assert_eq!(engine.respond(current_input()).unwrap()["apps"], json!([]));
}

#[test]
fn configuration_speech_results_yield_to_new_typed_input() {
    let mut engine = Engine::default();
    engine
        .respond(Request::Refresh {
            apps: vec![app("Clock"), app("Settings")],
        })
        .unwrap();
    assert_eq!(
        accepted_settings(&mut engine)["apps"][0]["label"],
        "Settings"
    );
    let typed = engine
        .respond(Request::Search {
            query: "Clock".into(),
        })
        .unwrap();
    assert_eq!(typed["apps"][0]["label"], "Clock");
    let refreshed = engine.respond(current_input()).unwrap();
    assert_eq!(refreshed["apps"], typed["apps"]);
    assert_eq!(refreshed["query"], "Clock");
    assert!(refreshed.get("heard").is_none());
}

fn configuration_init(path: &std::path::Path, retain: bool) -> Request {
    serde_json::from_value(json!({"action":"init", "path":path,
        "apps":[app("Clock"),app("Files"),app("Launcher"),app("Settings")],
        "now":0,"hour":0,"retain_input":retain}))
    .unwrap()
}

fn current_input() -> Request {
    serde_json::from_value(json!({"action":"current_search"})).unwrap()
}

fn accepted_settings(engine: &mut Engine) -> Value {
    let start = engine
        .respond(Request::Press {
            permission: true,
            on_device: true,
        })
        .unwrap();
    engine.respond(Request::Release).unwrap();
    engine
        .respond(Request::Speech {
            session: start["session"].as_u64().unwrap(),
            alternatives: vec!["open settigns".into()],
        })
        .unwrap()
}

#[test]
fn configuration_keeps_ink_choices_but_fresh_initialization_clears_them() {
    let path = std::env::temp_dir().join(format!("inkthrum-retain-ink-{}", std::process::id()));
    let mut engine = Engine::default();
    engine.respond(configuration_init(&path, false)).unwrap();
    let ink = engine
        .respond(Request::Ink {
            strokes: vec![vec![
                inkthrum_core::ink::Point { x: 0., y: 0. },
                inkthrum_core::ink::Point { x: 0., y: 100. },
                inkthrum_core::ink::Point { x: 100., y: 100. },
            ]],
        })
        .unwrap();
    assert_eq!(ink["query"], "l");
    assert!(ink["letters"].as_array().unwrap().len() > 1);
    engine.respond(Request::Cancel).unwrap();
    let retained = engine.respond(configuration_init(&path, true)).unwrap();
    for key in ["query", "letters", "apps"] {
        assert_eq!(retained[key], ink[key], "{key}");
    }
    let alternative = ink["letters"][1].as_str().unwrap().chars().next().unwrap();
    let corrected = engine
        .respond(Request::Correct {
            letter: alternative,
        })
        .unwrap();
    assert_eq!(
        corrected["query"],
        alternative.to_ascii_lowercase().to_string()
    );
    assert_eq!(corrected["letters"], json!([]));
    let retained = engine.respond(configuration_init(&path, true)).unwrap();
    for key in ["query", "letters", "apps"] {
        assert_eq!(retained[key], corrected[key], "{key}");
    }
    engine.respond(configuration_init(&path, false)).unwrap();
    assert_eq!(engine.respond(current_input()).unwrap()["query"], "");
}

#[test]
fn accepted_speech_survives_configuration_and_refresh_without_persisting_hypotheses() {
    let dir = std::env::temp_dir().join(format!("inkthrum-retain-speech-{}", std::process::id()));
    std::fs::create_dir_all(&dir).unwrap();
    let path = dir.join("state.json");
    let mut engine = Engine::default();
    engine.respond(configuration_init(&path, false)).unwrap();
    let speech = accepted_settings(&mut engine);
    assert_eq!(speech["apps"][0]["label"], "Settings");
    engine.respond(Request::Cancel).unwrap();
    assert_eq!(
        engine.respond(current_input()).unwrap()["apps"],
        speech["apps"]
    );
    let retained = engine.respond(configuration_init(&path, true)).unwrap();
    for key in ["query", "letters", "apps", "message", "heard"] {
        assert_eq!(retained[key], speech[key], "{key}");
    }
    engine
        .respond(Request::Preference {
            change: Change::TutorialSeen,
        })
        .unwrap();
    let saved = std::fs::read_to_string(&path).unwrap();
    assert!(!saved.contains("settigns"));
    engine
        .respond(Request::Refresh {
            apps: vec![app("Clock")],
        })
        .unwrap();
    assert_eq!(engine.respond(current_input()).unwrap()["apps"], json!([]));
    let mut renamed = app("Settings");
    renamed.label = "System settings".into();
    engine
        .respond(Request::Refresh {
            apps: vec![renamed.clone()],
        })
        .unwrap();
    assert_eq!(
        engine.respond(current_input()).unwrap()["apps"][0]["label"],
        "System settings"
    );
    engine.preferences.hidden.insert(renamed.id.key());
    assert_eq!(engine.respond(current_input()).unwrap()["apps"], json!([]));
    engine.respond(configuration_init(&path, false)).unwrap();
    assert_eq!(
        engine.respond(current_input()).unwrap()["message"],
        "Suggested apps"
    );
    let mut cold = Engine::default();
    assert_eq!(
        cold.respond(configuration_init(&path, true)).unwrap()["message"],
        "Suggested apps"
    );
    assert!(cold.preferences.tutorial_seen);
    std::fs::remove_dir_all(dir).unwrap();
}

#[test]
fn configuration_cancels_pending_speech_and_rejects_its_late_result() {
    let path = std::env::temp_dir().join(format!("inkthrum-retain-cancel-{}", std::process::id()));
    let mut engine = Engine::default();
    engine.respond(configuration_init(&path, false)).unwrap();
    engine
        .respond(Request::Search {
            query: "Clock".into(),
        })
        .unwrap();
    let start = engine
        .respond(Request::Press {
            permission: true,
            on_device: true,
        })
        .unwrap();
    engine.respond(configuration_init(&path, true)).unwrap();
    assert_eq!(
        engine
            .respond(Request::Speech {
                session: start["session"].as_u64().unwrap(),
                alternatives: vec!["Settings".into()]
            })
            .unwrap(),
        json!({})
    );
    assert_eq!(engine.respond(current_input()).unwrap()["query"], "Clock");
    assert_eq!(
        engine
            .respond(Request::Press {
                permission: true,
                on_device: true
            })
            .unwrap()["effect"],
        "start"
    );
}
