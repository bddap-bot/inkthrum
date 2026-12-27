use inkthrum_core::{
    catalog::AppId,
    preferences::{Change, Provider},
    storage::Preferences,
};
fn id(name: &str) -> AppId {
    AppId {
        profile: 0,
        component: format!("example/{name}"),
    }
}
#[test]
fn four_favorites_add_move_replace_remove_without_training() {
    let mut p = Preferences::default();
    p.record_launch(&id("Learned"), 1, 8);
    let usage = p.usage.clone();
    for (slot, name) in ["A", "B", "C", "D"].into_iter().enumerate() {
        p.apply(Change::Favorite { id: id(name), slot }).unwrap();
    }
    let original = p.clone();
    assert!(p
        .apply(Change::Favorite {
            id: id("E"),
            slot: 4
        })
        .is_err());
    assert_eq!(p, original);
    p.apply(Change::MoveFavorite { from: 3, to: 0 }).unwrap();
    assert_eq!(p.favorites[0], id("D").key());
    p.apply(Change::Favorite {
        id: id("E"),
        slot: 1,
    })
    .unwrap();
    assert_eq!(p.favorites[1], id("E").key());
    p.apply(Change::RemoveFavorite { slot: 2 }).unwrap();
    assert_eq!(p.favorites.len(), 3);
    assert_eq!(p.usage, usage);
    p.apply(Change::Favorite {
        id: id("D"),
        slot: 2,
    })
    .unwrap();
    assert_eq!(
        p.favorites.iter().filter(|x| **x == id("D").key()).count(),
        1
    );
}
#[test]
fn hiding_is_recoverable_and_does_not_keep_a_visible_favorite() {
    let mut p = Preferences::default();
    p.apply(Change::Favorite {
        id: id("A"),
        slot: 0,
    })
    .unwrap();
    p.apply(Change::Hide { id: id("A") }).unwrap();
    assert!(p.favorites.is_empty());
    assert!(p.hidden.contains(&id("A").key()));
    p.apply(Change::Unhide { id: id("A") }).unwrap();
    assert!(p.hidden.is_empty());
}
#[test]
fn web_requires_explicit_preference_and_encodes_untrusted_queries() {
    let mut p = Preferences::default();
    assert!(!p.web_enabled);
    p.apply(Change::Web { enabled: true }).unwrap();
    assert!(p.web_enabled);
    assert_eq!(
        Provider::DuckDuckGo.search_url("café &?#"),
        Some("https://duckduckgo.com/?q=caf%C3%A9%20%26%3F%23".into())
    );
    assert!(Provider::Google.search_url("  ").is_none());
    assert!(Provider::Bing.search_url(&"x".repeat(1025)).is_none());
    p.apply(Change::Provider {
        provider: Provider::Bing,
    })
    .unwrap();
    assert_eq!(p.provider, Provider::Bing);
}
#[test]
fn reset_learning_preserves_explicit_preferences_and_old_snapshots_default() {
    let mut p = Preferences::default();
    p.record_launch(&id("A"), 1, 8);
    p.apply(Change::Favorite {
        id: id("B"),
        slot: 0,
    })
    .unwrap();
    p.apply(Change::Hide { id: id("C") }).unwrap();
    p.apply(Change::ResetLearning).unwrap();
    assert!(p.usage.is_empty());
    assert_eq!(p.favorites.len(), 1);
    assert_eq!(p.hidden.len(), 1);
    let old: Preferences =
        serde_json::from_str(r#"{"usage":{},"hidden":[],"favorites":[]}"#).unwrap();
    assert!(!old.web_enabled);
    assert!(!old.tutorial_seen);
}

#[test]
fn drawer_sections_follow_folded_alphabetical_positions() {
    use inkthrum_core::catalog::{App, Catalog};
    let mut catalog = Catalog::default();
    catalog
        .replace(
            ["Zebra", "Café", "2 Notes", "Camera"]
                .map(|label| App {
                    id: id(label),
                    label: label.into(),
                    available: true,
                })
                .to_vec(),
        )
        .unwrap();
    assert_eq!(
        catalog.sections(),
        vec![("#".into(), 0), ("C".into(), 1), ("Z".into(), 3)]
    );
}

#[test]
fn appearance_and_media_choices_survive_serialization_and_learning_reset() {
    let mut prefs = inkthrum_core::storage::Preferences::default();
    prefs
        .apply(inkthrum_core::preferences::Change::Wallpaper { enabled: true })
        .unwrap();
    prefs
        .apply(inkthrum_core::preferences::Change::FramedIcons { enabled: true })
        .unwrap();
    prefs
        .apply(inkthrum_core::preferences::Change::Media { enabled: true })
        .unwrap();
    prefs
        .apply(inkthrum_core::preferences::Change::ResetLearning)
        .unwrap();
    let restored: inkthrum_core::storage::Preferences =
        serde_json::from_slice(&serde_json::to_vec(&prefs).unwrap()).unwrap();
    assert!(restored.wallpaper && restored.framed_icons && restored.media_enabled);
}

#[test]
fn weather_consent_and_units_persist_without_enabling_location_learning() {
    use inkthrum_core::weather::Unit;
    let mut prefs = Preferences::default();
    assert!(!prefs.weather_enabled);
    assert_eq!(prefs.weather_unit, Unit::Celsius);
    prefs.apply(Change::Weather { enabled: true }).unwrap();
    prefs
        .apply(Change::WeatherUnit {
            unit: Unit::Fahrenheit,
        })
        .unwrap();
    prefs.apply(Change::ResetLearning).unwrap();
    let restored: Preferences =
        serde_json::from_slice(&serde_json::to_vec(&prefs).unwrap()).unwrap();
    assert!(restored.weather_enabled);
    assert!(!restored.location_enabled);
    assert_eq!(restored.weather_unit, Unit::Fahrenheit);
    let old: Preferences = serde_json::from_str("{}").unwrap();
    assert!(!old.weather_enabled);
    assert_eq!(old.weather_unit, Unit::Celsius);
}
