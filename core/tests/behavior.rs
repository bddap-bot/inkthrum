use inkthrum_core::{
    catalog::{App, AppId, Catalog},
    ink::{Point, Recognizer},
    search,
    storage::{self, Preferences},
    voice::{Effect, State, Voice},
};

fn app(name: &str, profile: u64) -> App {
    App {
        id: AppId {
            profile,
            component: format!("test/{name}"),
        },
        label: name.into(),
        available: true,
    }
}

fn catalog(apps: Vec<App>) -> Catalog {
    let mut c = Catalog::default();
    c.replace(apps).unwrap();
    c
}

#[test]
fn unicode_search_and_transposed_speech_names() {
    let c = catalog(vec![
        app("Café Notes", 0),
        app("Calendar", 0),
        app("Camera", 0),
    ]);
    let prefs = Preferences::default();
    assert_eq!(c.search("CAFE", &prefs)[0].label, "Café Notes");
    assert_eq!(c.search("clanedar", &prefs)[0].label, "Calendar");
    assert!(c.search("zzzzzz", &prefs).is_empty());
    assert!(c.search("", &prefs).is_empty());
    assert!(c.search(&"a".repeat(65), &prefs).is_empty());
    assert_eq!(search::normalize("音楽"), "音楽");
}

#[test]
fn speech_uses_alternatives_without_duplicate_or_blank_matches() {
    let c = catalog(vec![app("Calendar", 0), app("Camera", 0)]);
    let prefs = Preferences::default();
    let results = c.voice_matches(&["open calender".into(), "Calendar".into()], &prefs);
    assert_eq!(results.len(), 1);
    assert_eq!(results[0].label, "Calendar");
    assert!(c.voice_matches(&["   ".into()], &prefs).is_empty());
    assert!(c.voice_matches(&[], &prefs).is_empty());
}

#[test]
fn exact_beats_prefix_and_fuzzy_and_ties_are_deterministic() {
    let c = catalog(vec![
        app("Calendar Pro", 0),
        app("Calender", 0),
        app("Calendar", 1),
        app("Calendar", 0),
    ]);
    let prefs = Preferences::default();
    let found = c.search("Calendar", &prefs);
    assert_eq!(found[0].id.profile, 0);
    assert_eq!(found[1].id.profile, 1);
    assert_eq!(found[2].label, "Calendar Pro");
    assert_eq!(found[3].label, "Calender");
}

#[test]
fn profile_identity_availability_and_hidden_are_independent() {
    let mut work = app("Calendar", 10);
    work.available = false;
    let c = catalog(vec![app("Calendar", 0), work]);
    let mut prefs = Preferences::default();
    prefs.hidden.insert(app("Calendar", 0).id.key());
    assert!(c.search("Calendar", &prefs).is_empty());
    assert!(c.recommendations(&prefs, 0, 0).is_empty());
    assert_eq!(c.all().len(), 1); // hidden apps remain reachable in the drawer
}

#[test]
fn ranking_learns_confirmed_launches_and_time_of_day() {
    let c = catalog(vec![app("Camera", 0), app("Calendar", 0), app("Notes", 0)]);
    let mut prefs = Preferences::default();
    for _ in 0..3 {
        prefs.record_launch(&app("Notes", 0).id, 100, 8);
    }
    for _ in 0..3 {
        prefs.record_launch(&app("Camera", 0).id, 100, 20);
    }
    assert_eq!(c.recommendations(&prefs, 200, 8)[0].label, "Notes");
    assert_eq!(c.recommendations(&prefs, 200, 20)[0].label, "Camera");
    assert_eq!(c.recommendations(&prefs, 50, 8)[0].label, "Notes");
}

#[test]
fn installs_removals_and_large_catalog_refresh() {
    let mut c = catalog((0..800).map(|i| app(&format!("App {i:03}"), 0)).collect());
    assert_eq!(c.all().len(), 800);
    assert_eq!(c.recommendations(&Preferences::default(), 0, 0).len(), 6);
    assert_eq!(
        c.search("App 799", &Preferences::default())
            .first()
            .unwrap()
            .label,
        "App 799"
    );
    c.replace(vec![app("New App", 0)]).unwrap();
    assert!(c.search("App 799", &Preferences::default()).is_empty());
    assert_eq!(c.all()[0].label, "New App");
    assert!(c
        .replace(vec![app("Duplicate", 0), app("Duplicate", 0)])
        .is_err());
    assert_eq!(c.all()[0].label, "New App");
}

#[test]
fn voice_denial_and_unavailable_never_record() {
    let mut v = Voice::default();
    assert_eq!(v.press(false, true), Effect::RequestPermission);
    assert_eq!(v.release(), Effect::None);
    assert_eq!(v.press(true, false), Effect::Unavailable);
    assert_eq!(v.state(), State::Idle);
}

#[test]
fn voice_release_cancel_and_late_callbacks() {
    let mut v = Voice::default();
    assert_eq!(v.press(true, true), Effect::Start(1));
    assert_eq!(v.press(true, true), Effect::None);
    assert_eq!(v.release(), Effect::Stop(1));
    assert_eq!(v.release(), Effect::None);
    assert_eq!(v.cancel(), Effect::Cancel(1));
    assert_eq!(v.press(true, true), Effect::Start(2));
    assert!(!v.finish(1));
    assert_eq!(v.state(), State::Recording(2));
    assert!(v.finish(2));
    assert!(!v.finish(2));
    assert_eq!(v.state(), State::Idle);
}

fn temporary(name: &str) -> std::path::PathBuf {
    let path = std::env::temp_dir().join(format!("inkthrum-{}-{name}", std::process::id()));
    std::fs::create_dir_all(&path).unwrap();
    path.join("state.json")
}

#[test]
fn state_round_trip_and_stale_temporary_file() {
    let path = temporary("roundtrip");
    let mut prefs = Preferences::default();
    prefs.record_launch(&app("Notes", 10).id, 1234, 8);
    prefs.hidden.insert("10:test/Hidden".into());
    prefs.favorites.push("10:test/Notes".into());
    std::fs::write(path.with_file_name("state.json.tmp"), "partial").unwrap();
    storage::save(&path, &prefs).unwrap();
    assert_eq!(storage::load(&path).unwrap(), prefs);
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        assert_eq!(
            std::fs::metadata(&path).unwrap().permissions().mode() & 0o777,
            0o600
        );
    }
    std::fs::remove_dir_all(path.parent().unwrap()).unwrap();
}

#[test]
fn corrupt_or_future_state_is_preserved() {
    for (name, contents) in [
        ("corrupt", "{partial"),
        (
            "future",
            "{\"version\":2,\"preferences\":{\"usage\":{},\"hidden\":[],\"favorites\":[]}} ",
        ),
    ] {
        let path = temporary(name);
        std::fs::write(&path, contents).unwrap();
        assert!(storage::load(&path).is_err());
        assert!(storage::save(&path, &Preferences::default()).is_err());
        assert_eq!(std::fs::read_to_string(&path).unwrap(), contents);
        std::fs::remove_dir_all(path.parent().unwrap()).unwrap();
    }
}

#[test]
fn ink_rejects_taps_nonfinite_and_excessive_input() {
    let r = Recognizer::default();
    let p = Point { x: 0.0, y: 0.0 };
    assert!(r.recognize(&[]).is_empty());
    assert!(r.recognize(&[vec![p, p]]).is_empty());
    assert!(r
        .recognize(&[vec![
            p,
            Point {
                x: f32::NAN,
                y: 100.0
            }
        ]])
        .is_empty());
    assert!(r.recognize(&[vec![p; 2049]]).is_empty());
}

#[test]
fn ink_is_translation_and_uniform_scale_invariant() {
    let r = Recognizer::default();
    // Independently specified L, away from template origin and size.
    let shape = vec![
        Point { x: 30.0, y: 20.0 },
        Point { x: 30.0, y: 220.0 },
        Point { x: 230.0, y: 220.0 },
    ];
    assert_eq!(r.recognize(&[shape])[0].letter, 'L');
    let c = vec![
        Point { x: 90.0, y: 20.0 },
        Point { x: 60.0, y: 5.0 },
        Point { x: 25.0, y: 10.0 },
        Point { x: 5.0, y: 35.0 },
        Point { x: 7.0, y: 72.0 },
        Point { x: 25.0, y: 94.0 },
        Point { x: 65.0, y: 98.0 },
        Point { x: 95.0, y: 80.0 },
    ];
    assert_eq!(r.recognize(&[c])[0].letter, 'C');
}

#[test]
fn long_fuzzy_inputs_never_overflow_or_outrank_exact() {
    assert_eq!(search::score(&"a".repeat(21), &"b".repeat(21)), None);
    let label = "a".repeat(63);
    let query = format!("{}{}", "b".repeat(21), "a".repeat(42));
    let fuzzy = search::score(&label, &query).unwrap();
    assert!((500..=600).contains(&fuzzy));
    assert!(fuzzy < search::score(&label, &label).unwrap());
}

#[test]
fn raw_query_limits_apply_before_normalization() {
    assert_eq!(search::score("a", &format!("{}a", " ".repeat(1024))), None);
    let c = catalog(vec![app("Camera", 0)]);
    assert!(c
        .voice_matches(
            &[format!("{}camera", " ".repeat(1024))],
            &Preferences::default()
        )
        .is_empty());
}

#[test]
fn full_unicode_case_folding_matches_equivalent_names() {
    let c = catalog(vec![app("ΟΣ", 0), app("Straße", 0)]);
    let p = Preferences::default();
    assert_eq!(c.search("ος", &p)[0].label, "ΟΣ");
    assert_eq!(c.search("STRASSE", &p)[0].label, "Straße");
}

#[test]
fn wide_handwritten_l_keeps_its_identity() {
    let r = Recognizer::default();
    let shape = vec![
        Point { x: 40.0, y: 20.0 },
        Point { x: 40.0, y: 100.0 },
        Point { x: 340.0, y: 100.0 },
    ];
    assert_eq!(r.recognize(&[shape])[0].letter, 'L');
}

#[test]
fn nearly_vertical_ink_keeps_i_and_l_as_alternatives() {
    let r = Recognizer::default();
    let shape = vec![Point { x: 30.0, y: 20.0 }, Point { x: 31.0, y: 120.0 }];
    let letters: Vec<_> = r.recognize(&[shape]).iter().map(|c| c.letter).collect();
    assert!(letters.contains(&'I') && letters.contains(&'L'));
}

#[test]
fn speech_interruptions_finish_once_and_allow_a_fresh_hold() {
    for finishing in [false, true] {
        let mut voice = Voice::default();
        let Effect::Start(old) = voice.press(true, true) else {
            panic!()
        };
        if finishing {
            assert_eq!(voice.release(), Effect::Stop(old));
        }
        assert_eq!(voice.cancel(), Effect::Cancel(old));
        assert_eq!(voice.state(), State::Idle);
        assert!(!voice.finish(old));
        let Effect::Start(new) = voice.press(true, true) else {
            panic!()
        };
        assert_ne!(old, new);
        assert!(!voice.finish(old));
        assert_eq!(voice.release(), Effect::Stop(new));
        assert!(voice.finish(new));
        assert!(!voice.finish(new));
    }
}

#[test]
fn speech_vocabulary_tracks_available_visible_apps_and_preserves_unknown() {
    let mut unavailable = app("Removed", 0);
    unavailable.available = false;
    let hidden = app("Hidden", 0);
    let catalog = catalog(vec![
        app("Settings", 0),
        app("Settings", 1),
        app("Café", 0),
        app("時計", 0),
        hidden.clone(),
        unavailable,
    ]);
    let mut prefs = Preferences::default();
    prefs.hidden.insert(hidden.id.key());
    assert_eq!(
        catalog.speech_phrases(&prefs),
        vec![
            "[unk]",
            "cafe",
            "launch cafe",
            "launch settings",
            "open cafe",
            "open settings",
            "settings"
        ]
    );
    assert_eq!(Catalog::default().speech_phrases(&prefs), vec!["[unk]"]);
}

#[test]
fn unknown_speech_tokens_are_not_app_names() {
    let catalog = catalog(vec![
        app("Unknown", 0),
        app("Unkilled", 0),
        app("Settings", 0),
    ]);
    let prefs = Preferences::default();
    for hypothesis in ["[unk]", "open [unk]", "settings [unk]"] {
        assert!(catalog
            .voice_matches(&[hypothesis.into()], &prefs)
            .is_empty());
    }
    let matches = catalog.voice_matches(&["[unk]".into(), "open setings".into()], &prefs);
    assert_eq!(matches[0].label, "Settings");
}

#[test]
fn speech_dictionary_never_shortens_an_unknown_app_name() {
    let phrases = [
        "[unk]",
        "settings",
        "open settings",
        "open unfamiliar settings",
    ]
    .map(str::to_owned);
    assert_eq!(
        inkthrum_core::voice::supported_phrases(&phrases, |word| ["open", "settings"]
            .contains(&word)),
        vec!["[unk]", "settings", "open settings"]
    );
}

#[test]
fn pinyin_finds_han_labels_without_replacing_native_names() {
    let c = catalog(vec![
        app("地图", 0),
        app("Ditu", 0),
        app("地图 HD", 0),
        app("時計", 0),
    ]);
    let prefs = Preferences::default();
    let matches = c.search("DITU", &prefs);
    assert_eq!(matches[0].label, "Ditu");
    assert!(matches.iter().any(|app| app.label == "地图"));
    assert_eq!(c.search("di tu", &prefs)[0].label, "地图");
    assert_eq!(c.search("ditu hd", &prefs)[0].label, "地图 HD");
    assert_eq!(c.search("地图", &prefs)[0].label, "地图");
    assert_eq!(c.search("時計", &prefs)[0].label, "時計");
    assert!(inkthrum_core::search::pinyin_aliases("cafe").is_empty());
}

#[test]
fn interrupted_and_failed_replacement_preserve_committed_choices() {
    let path = temporary("replacement_failure");
    let mut prefs = Preferences::default();
    let clock = app("Clock", 0).id;
    prefs.record_launch(&clock, 1234, 8);
    prefs.favorites.push(clock.key());
    storage::save(&path, &prefs).unwrap();
    let committed = std::fs::read(&path).unwrap();
    let temporary = path.with_file_name("state.json.tmp");
    std::fs::write(&temporary, b"{partial").unwrap();
    assert_eq!(storage::load(&path).unwrap(), prefs);
    assert_eq!(std::fs::read(&path).unwrap(), committed);
    std::fs::remove_file(&temporary).unwrap();
    std::fs::create_dir(&temporary).unwrap();
    let mut changed = prefs.clone();
    changed.provider = inkthrum_core::preferences::Provider::Bing;
    assert!(storage::save(&path, &changed).is_err());
    assert_eq!(std::fs::read(&path).unwrap(), committed);
    assert_eq!(storage::load(&path).unwrap(), prefs);
    std::fs::remove_dir(&temporary).unwrap();
    storage::save(&path, &changed).unwrap();
    assert_eq!(storage::load(&path).unwrap(), changed);
    std::fs::remove_dir_all(path.parent().unwrap()).unwrap();
}

#[test]
fn legacy_field_shape_upgrades_without_losing_favorites_or_learning() {
    let path = temporary("legacy_fields");
    let mut prefs = Preferences::default();
    let clock = app("Clock", 0).id;
    prefs.record_launch(&clock, 1234, 8);
    prefs.favorites.push(clock.key());
    let mut legacy = serde_json::to_value(&prefs).unwrap();
    legacy
        .as_object_mut()
        .unwrap()
        .retain(|key, _| matches!(key.as_str(), "usage" | "hidden" | "favorites"));
    for usage in legacy["usage"].as_object_mut().unwrap().values_mut() {
        usage.as_object_mut().unwrap().remove("areas");
    }
    std::fs::write(
        &path,
        serde_json::to_vec(&serde_json::json!({"version":1,"preferences":legacy})).unwrap(),
    )
    .unwrap();
    let restored = storage::load(&path).unwrap();
    assert_eq!(restored, prefs);
    storage::save(&path, &restored).unwrap();
    assert_eq!(storage::load(&path).unwrap(), prefs);
    let saved: serde_json::Value = serde_json::from_slice(&std::fs::read(&path).unwrap()).unwrap();
    assert_eq!(saved["preferences"]["weather_enabled"], false);
    assert_eq!(saved["preferences"]["widgets"], serde_json::json!([]));
    std::fs::remove_dir_all(path.parent().unwrap()).unwrap();
}

#[test]
fn a_name_heard_twice_still_finds_the_app() {
    let c = catalog(vec![
        app("Clock", 0),
        app("Settings", 0),
        app("Duo", 0),
        app("Duo Duo", 0),
    ]);
    let p = Preferences::default();
    let first = |heard: &str| {
        c.voice_matches(&[heard.into()], &p)
            .first()
            .map(|app| app.label.clone())
    };
    assert_eq!(first("clock clock").as_deref(), Some("Clock"));
    assert_eq!(first("open setting setting").as_deref(), Some("Settings"));
    assert_eq!(first("duo duo").as_deref(), Some("Duo Duo"));
    assert_eq!(first("clock lamp"), None);
}

#[test]
fn home_suppresses_only_the_pinned_profile_without_forgetting_its_rank() {
    let personal = app("Clock", 0);
    let work = app("Clock", 10);
    let c = catalog(vec![
        personal.clone(),
        work.clone(),
        app("Dial", 0),
        app("Files", 0),
        app("Mail", 0),
        app("Maps", 0),
        app("Music", 0),
    ]);
    let mut prefs = Preferences::default();
    prefs.record_launch(&personal.id, 100, 8);
    prefs.favorites.push(personal.id.key());
    let rows = c.recommendations(&prefs, 100, 8);
    assert_eq!(rows.len(), 6);
    assert!(!rows.iter().any(|a| a.id == personal.id));
    assert!(rows.iter().any(|a| a.id == work.id));
    assert_eq!(c.search("Clock", &prefs).len(), 2);
    prefs.favorites.clear();
    assert_eq!(c.recommendations(&prefs, 100, 8)[0].id, personal.id);
}
