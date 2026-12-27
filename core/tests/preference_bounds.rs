use inkthrum_core::storage::{self, Preferences};
use serde_json::{json, Value};

fn invalid_preferences() -> Vec<(&'static str, Value)> {
    let mut cases = vec![
        (
            "five-favorites",
            json!({"favorites":["0:p/A","0:p/B","0:p/C","0:p/D","0:p/E"]}),
        ),
        (
            "duplicate-favorites",
            json!({"favorites":["0:p/A","0:p/A"]}),
        ),
        (
            "nonadjacent-duplicate-favorites",
            json!({"favorites":["0:p/A","0:p/B","0:p/A"]}),
        ),
    ];
    for (name, key) in [
        ("missing-profile", "p/A".to_owned()),
        ("negative-profile", "-1:p/A".to_owned()),
        ("overflow-profile", "18446744073709551616:p/A".to_owned()),
        ("noncanonical-profile", "01:p/A".to_owned()),
        ("empty-component", "0:".to_owned()),
        ("long-component", format!("0:{}", "x".repeat(1025))),
        (
            "long-multibyte-component",
            format!("0:{}", "é".repeat(1024)),
        ),
    ] {
        cases.push((name, json!({"favorites":[key.clone()]})));
        cases.push((name, json!({"hidden":[key.clone()]})));
        cases.push((
            name,
            json!({"usage":{key: {"count":0,"last_launch":0,"hours":vec![0;24]}}}),
        ));
    }
    for key in [
        "broken",
        "x:0",
        "0:x",
        "2147483648:0",
        "0:2147483648",
        "1801:0",
        "0:-3601",
        "0:3601",
        "-1801:0",
        "00:0",
    ] {
        cases.push(("invalid-area", json!({"usage":{"0:p/A":{"count":0,"last_launch":0,"hours":vec![0;24],"areas":{key:1}}}})));
    }
    let areas: serde_json::Map<String, Value> =
        (0..65).map(|n| (format!("0:{n}"), json!(1))).collect();
    cases.push((
        "too-many-areas",
        json!({"usage":{"0:p/A":{"count":0,"last_launch":0,"hours":vec![0;24],"areas":areas}}}),
    ));
    cases
}

#[test]
fn malformed_preference_snapshots_are_rejected_and_preserved() {
    let root =
        std::env::temp_dir().join(format!("inkthrum-preference-bounds-{}", std::process::id()));
    std::fs::create_dir_all(&root).unwrap();
    let path = root.join("state.json");
    for (name, prefs) in invalid_preferences() {
        let original = serde_json::to_vec(&json!({"version":1,"preferences":prefs})).unwrap();
        std::fs::write(&path, &original).unwrap();
        assert_eq!(
            storage::load(&path).unwrap_err().kind(),
            std::io::ErrorKind::InvalidData,
            "{name}"
        );
        assert_eq!(
            storage::save(&path, &Preferences::default())
                .unwrap_err()
                .kind(),
            std::io::ErrorKind::InvalidData,
            "{name}"
        );
        assert_eq!(std::fs::read(&path).unwrap(), original, "{name}");
    }
    std::fs::remove_dir_all(root).unwrap();
}

#[test]
fn invalid_new_preferences_cannot_replace_a_valid_snapshot() {
    let root = std::env::temp_dir().join(format!(
        "inkthrum-preference-save-bounds-{}",
        std::process::id()
    ));
    std::fs::create_dir_all(&root).unwrap();
    let path = root.join("state.json");
    storage::save(&path, &Preferences::default()).unwrap();
    let original = std::fs::read(&path).unwrap();
    for (name, prefs) in invalid_preferences() {
        let prefs: Preferences = serde_json::from_value(prefs).unwrap();
        assert_eq!(
            storage::save(&path, &prefs).unwrap_err().kind(),
            std::io::ErrorKind::InvalidData,
            "{name}"
        );
        assert_eq!(std::fs::read(&path).unwrap(), original, "{name}");
    }
    std::fs::remove_dir_all(root).unwrap();
}

#[test]
fn preference_bounds_accept_runtime_boundaries_and_legacy_defaults() {
    let root = std::env::temp_dir().join(format!(
        "inkthrum-preference-valid-bounds-{}",
        std::process::id()
    ));
    std::fs::create_dir_all(&root).unwrap();
    let path = root.join("state.json");
    let max_key = format!("{}:{}", u64::MAX, "x".repeat(1024));
    let mut prefs = Preferences {
        favorites: vec![
            max_key.clone(),
            "0:p/B".into(),
            "0:p/C".into(),
            "0:p/D".into(),
        ],
        ..Preferences::default()
    };
    let usage = inkthrum_core::storage::Usage {
        areas: (0..60)
            .map(|n| (format!("0:{n}"), n as u32))
            .chain(["-1800:-3600", "1800:3600", "-1800:3600", "1800:-3600"].map(|k| (k.into(), 1)))
            .collect(),
        ..inkthrum_core::storage::Usage::default()
    };
    prefs.usage.insert(max_key, usage);
    storage::save(&path, &prefs).unwrap();
    assert_eq!(storage::load(&path).unwrap(), prefs);
    std::fs::write(&path, br#"{"version":1,"preferences":{}}"#).unwrap();
    assert_eq!(storage::load(&path).unwrap(), Preferences::default());
    std::fs::remove_dir_all(root).unwrap();
}
