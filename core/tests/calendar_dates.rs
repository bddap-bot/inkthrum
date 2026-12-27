use inkthrum_core::calendar::{Event, Events};
use serde_json::json;

#[test]
fn all_day_selection_uses_local_dates_but_actions_keep_provider_times() {
    let day = 100 * 86_400_000;
    for (offset, length) in [
        (14 * 3_600_000_i64, 24),
        (-10 * 3_600_000, 24),
        (-8 * 3_600_000, 23),
        (-4 * 3_600_000, 25),
    ] {
        let local = (day as i64 - offset) as u64;
        let local_end = local + length * 3_600_000;
        let all_day: Event = serde_json::from_value(json!({
            "id":1,"title":"All-day Plan","start":day,"end":day+86_400_000,
            "all_day":{"start":local,"end":local_end}
        }))
        .unwrap();
        let timed: Event = serde_json::from_value(json!({
            "id":2,"title":"Timed Later","start":local+12*3_600_000,"end":local+13*3_600_000
        }))
        .unwrap();
        let mut events = Events::default();
        events.replace(true, vec![timed, all_day]).unwrap();
        assert_eq!(events.next(local + 300_000).unwrap().id, 1);
        let action = events.action(1, day, local_end - 1).unwrap();
        assert_eq!((action.start, action.end), (day, day + 86_400_000));
        assert!(events.action(1, local, local_end - 1).is_none());
        assert_eq!(events.next(local_end - 1).unwrap().id, 1);
        assert!(events.next(local_end).is_none());
        assert!(events.action(1, day, local_end).is_none());
    }
}

#[test]
fn all_day_horizon_and_invalid_bounds_fail_closed() {
    let day = 100 * 86_400_000;
    let mut events = Events::default();
    let valid: Event = serde_json::from_value(
        json!({"id":1,"title":"Later","start":day,"end":day+86_400_000,
        "all_day":{"start":day+3_600_000,"end":day+90_000_000}}),
    )
    .unwrap();
    events.replace(true, vec![valid]).unwrap();
    assert!(events.next(day - 31 * 86_400_000).is_none());
    assert!(events.next(day - 31 * 86_400_000 + 3_600_000).is_some());
    for end in [day - 1, day] {
        let invalid: Event = serde_json::from_value(
            json!({"id":1,"title":"Bad","start":day,"end":day+86_400_000,
            "all_day":{"start":day,"end":end}}),
        )
        .unwrap();
        assert!(events.replace(true, vec![invalid]).is_err());
        assert!(events.next(day).is_none());
    }
}
