use super::*;

#[test]
fn calendar_refresh_error_invalidates_actions_and_recovers_without_revoking_consent() {
    let mut engine = Engine::default();
    engine.preferences.calendar_enabled = true;
    let snapshot = |id, title: &str| Request::Calendar {
        permission: true,
        requested: false,
        entries: vec![inkthrum_core::calendar::Event {
            id,
            title: title.into(),
            start: 100,
            end: 200,
            all_day: None,
        }],
        error: String::new(),
        now: 110,
    };
    engine.respond(snapshot(1, "Previous event")).unwrap();
    assert!(engine
        .respond(Request::CalendarAction {
            id: 1,
            start: 100,
            now: 110
        })
        .is_ok());
    let notice = "Calendar could not be refreshed safely. Open Calendar.";
    let view = engine
        .respond(Request::Calendar {
            permission: true,
            requested: false,
            entries: vec![],
            error: notice.into(),
            now: 110,
        })
        .unwrap();
    assert_eq!(view["enabled"], true);
    assert!(view["event"].is_null());
    assert!(view["message"].as_str().unwrap().contains(notice));
    assert!(engine
        .respond(Request::CalendarAction {
            id: 1,
            start: 100,
            now: 110
        })
        .is_err());
    assert!(engine.preferences.calendar_enabled);
    let recovered = engine.respond(snapshot(2, "Current event")).unwrap();
    assert_eq!(recovered["event"]["id"], 2);
    assert!(engine.calendar_notice.is_none());
    assert!(engine
        .respond(Request::CalendarAction {
            id: 1,
            start: 100,
            now: 110
        })
        .is_err());
    assert_eq!(
        engine
            .respond(Request::CalendarAction {
                id: 2,
                start: 100,
                now: 110
            })
            .unwrap()["event"]["title"],
        "Current event"
    );
}
