use super::*;

#[test]
fn contact_refresh_error_clears_actions_and_explains_recovery_without_revoking_consent() {
    let mut engine = Engine::default();
    engine.preferences.contacts_enabled = true;
    let snapshot = |number: &str| Request::Contacts {
        permission: true,
        requested: false,
        entries: vec![inkthrum_core::contacts::Contact {
            id: 1,
            name: "Boundary Friend".into(),
            number: number.into(),
        }],
        error: String::new(),
    };
    engine.respond(snapshot("5550100")).unwrap();
    assert_eq!(
        engine
            .respond(Request::ContactAction {
                id: 1,
                message: false
            })
            .unwrap()["uri"],
        "tel:5550100"
    );
    let notice = "Contacts could not be refreshed safely. Open the Contacts app.";
    engine
        .respond(Request::Contacts {
            permission: true,
            requested: false,
            entries: vec![],
            error: notice.into(),
        })
        .unwrap();
    for query in ["", "boundary friend"] {
        let view = engine
            .respond(Request::ContactSearch {
                query: query.into(),
            })
            .unwrap();
        assert_eq!(view["contacts"], json!([]));
        assert_eq!(view["message"], notice);
    }
    for message in [false, true] {
        assert!(engine
            .respond(Request::ContactAction { id: 1, message })
            .is_err());
    }
    assert!(engine.preferences.contacts_enabled);
    engine.respond(snapshot("5550102")).unwrap();
    assert!(engine.contacts_notice.is_none());
    assert_eq!(
        engine
            .respond(Request::ContactAction {
                id: 1,
                message: true
            })
            .unwrap()["uri"],
        "smsto:5550102"
    );
}
