use super::*;

#[test]
fn widget_restore_requires_authoritative_preferences_and_valid_payload() {
    let mut engine = Engine::default();
    for (initialized, warning) in [(false, None), (true, Some("Unreadable preferences".into()))] {
        engine.preferences_initialized = initialized;
        engine.storage_warning = warning;
        assert!(engine
            .respond(Request::WidgetRestore {
                pending: (12, true),
                owned: vec![12]
            })
            .is_err());
        assert!(engine.widgets.snapshot().is_none());
        assert_eq!(
            engine.respond(Request::Widgets).unwrap()["can_reconcile"],
            false
        );
    }
    for text in [
        r#"{"action":"widget_restore","pending":[12,"true"],"owned":[12]}"#,
        r#"{"action":"widget_restore","pending":[12,true,13],"owned":[12]}"#,
        r#"{"action":"widget_restore","pending":[2147483648,true],"owned":[12]}"#,
    ] {
        assert!(serde_json::from_str::<Request>(text).is_err());
    }
}

#[test]
fn restored_widget_is_ephemeral_until_confirmed_result_is_saved() {
    let dir = std::env::temp_dir().join(format!("inkthrum-widget-restore-{}", std::process::id()));
    std::fs::create_dir_all(&dir).unwrap();
    let path = dir.join("state.json");
    storage::save(&path, &Preferences::default()).unwrap();
    let original = std::fs::read(&path).unwrap();
    let mut engine = Engine::default();
    engine
        .respond(Request::Init {
            path: path.clone(),
            apps: vec![],
            now: 1,
            hour: 0,
            retain_input: false,
        })
        .unwrap();
    engine
        .respond(Request::WidgetRestore {
            pending: (12, true),
            owned: vec![12],
        })
        .unwrap();
    let state = engine.respond(Request::Widgets).unwrap();
    assert_eq!(state["pending"], 12);
    assert_eq!(state["pending_state"], json!([12, true]));
    assert_eq!(state["widgets"], json!([]));
    assert_eq!(std::fs::read(&path).unwrap(), original);
    let result = engine
        .respond(Request::WidgetResult {
            id: 12,
            configuration: true,
            accepted: true,
            needs_configuration: true,
        })
        .unwrap();
    assert_eq!(result["widget_effect"], "added");
    assert_eq!(storage::load(&path).unwrap().widgets[0].id, 12);
    assert!(engine.widgets.snapshot().is_none());
    assert!(engine
        .respond(Request::WidgetRestore {
            pending: (12, true),
            owned: vec![12]
        })
        .is_err());
    std::fs::remove_dir_all(dir).unwrap();
}
