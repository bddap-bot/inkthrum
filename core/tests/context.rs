use inkthrum_core::{
    catalog::{App, AppId, Catalog},
    context::Fix,
    preferences::Change,
    storage::Preferences,
};
fn app(name: &str) -> App {
    App {
        id: AppId {
            profile: 0,
            component: name.into(),
        },
        label: name.into(),
        available: true,
    }
}
fn fix(lat: f64) -> Fix {
    Fix {
        latitude: lat,
        longitude: 20.0,
        accuracy: 100.0,
        time: 1000,
    }
}
#[test]
fn area_requires_fresh_bounded_fix_and_rounds_coordinates() {
    assert_eq!(fix(10.001).area(1000), fix(10.049).area(1000));
    assert_ne!(fix(10.001).area(1000), fix(11.0).area(1000));
    assert!(fix(91.0).area(1000).is_none());
    assert!(fix(f64::NAN).area(1000).is_none());
    assert!(fix(1.0).area(999).is_none());
    assert!(fix(1.0).area(1901).is_none());
    assert!(Fix {
        accuracy: 5001.0,
        ..fix(1.0)
    }
    .area(1000)
    .is_none());
}
#[test]
fn time_and_opted_in_area_change_predictions_without_affecting_denied_results() {
    let a = app("Alpha");
    let b = app("Beta");
    let mut catalog = Catalog::default();
    catalog.replace(vec![a.clone(), b.clone()]).unwrap();
    let mut prefs = Preferences::default();
    prefs.apply(Change::Location { enabled: true }).unwrap();
    let east = fix(10.0).area(1000).unwrap();
    let west = fix(20.0).area(1000).unwrap();
    prefs.record_launch(&a.id, 1000, 8);
    prefs.record_context_launch(&a.id, Some(&east));
    prefs.record_launch(&b.id, 1000, 20);
    prefs.record_context_launch(&b.id, Some(&west));
    assert_eq!(catalog.recommendations(&prefs, 1000, 8)[0].label, "Alpha");
    assert_eq!(catalog.recommendations(&prefs, 1000, 20)[0].label, "Beta");
    assert_eq!(
        catalog.contextual_recommendations(&prefs, 1000, 12, Some(&east))[0].label,
        "Alpha"
    );
    assert_eq!(
        catalog.contextual_recommendations(&prefs, 1000, 12, Some(&west))[0].label,
        "Beta"
    );
    prefs.apply(Change::Location { enabled: false }).unwrap();
    assert!(prefs.usage.values().all(|u| u.areas.is_empty()));
    prefs.record_context_launch(&a.id, Some(&east));
    assert!(prefs.usage[&a.id.key()].areas.is_empty());
    assert_eq!(
        catalog.contextual_recommendations(&prefs, 1000, 20, Some(&east))[0].label,
        "Beta"
    );
    prefs.apply(Change::ResetLearning).unwrap();
    assert!(prefs.usage.is_empty());
}
#[test]
fn area_history_is_bounded() {
    let a = app("Alpha");
    let mut p = Preferences::default();
    p.apply(Change::Location { enabled: true }).unwrap();
    for i in 0..100 {
        p.record_context_launch(&a.id, fix(i as f64 / 10.0).area(1000).as_ref());
    }
    assert_eq!(p.usage[&a.id.key()].areas.len(), 64);
}
