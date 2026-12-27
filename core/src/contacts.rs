//! Ephemeral contact search. Contact content is never part of Preferences.
use crate::search::{normalize, Query};
use serde::{Deserialize, Serialize};
use std::collections::BTreeSet;

#[derive(Clone, Deserialize, Serialize)]
pub struct Contact {
    pub id: u64,
    pub name: String,
    pub number: String,
}
#[derive(Default)]
pub struct Contacts(Vec<(Contact, String)>);
impl Contacts {
    pub fn replace(&mut self, enabled: bool, entries: Vec<Contact>) -> Result<(), &'static str> {
        self.0.clear();
        if !enabled {
            return Ok(());
        }
        if entries.len() > 2000 {
            return Err("Too many contact numbers. Open the Contacts app to browse all contacts.");
        }
        let mut ids = BTreeSet::new();
        let mut next = Vec::new();
        for contact in entries {
            if contact.id == 0
                || !ids.insert(contact.id)
                || contact.name.len() > 256
                || contact.number.len() > 64
            {
                return Err("Contacts could not be read safely. Open the Contacts app.");
            }
            if dial_number(&contact.number).is_some() {
                let normalized = normalize(&contact.name);
                next.push((contact, normalized));
            }
        }
        self.0 = next;
        Ok(())
    }
    pub fn search(&self, text: &str) -> Vec<&Contact> {
        let Some(query) = Query::new(text) else {
            return Vec::new();
        };
        let mut found: Vec<_> = self
            .0
            .iter()
            .filter_map(|(c, n)| query.score(n).map(|score| (c, score)))
            .collect();
        found
            .sort_by(|(a, sa), (b, sb)| sb.cmp(sa).then(a.name.cmp(&b.name)).then(a.id.cmp(&b.id)));
        found.into_iter().take(50).map(|(c, _)| c).collect()
    }
    pub fn action(&self, id: u64, message: bool) -> Result<String, &'static str> {
        let contact = self
            .0
            .iter()
            .find(|(c, _)| c.id == id)
            .ok_or("Contact is no longer available. Search again.")?;
        let number =
            dial_number(&contact.0.number).ok_or("This number cannot be opened safely.")?;
        Ok(format!(
            "{}:{number}",
            if message { "smsto" } else { "tel" }
        ))
    }
}
fn dial_number(number: &str) -> Option<String> {
    if number.is_empty()
        || number.len() > 64
        || !number
            .chars()
            .all(|c| c.is_ascii_digit() || "+ ()-.".contains(c))
    {
        return None;
    }
    let result: String = number
        .chars()
        .filter(|c| c.is_ascii_digit() || *c == '+')
        .collect();
    let digits = result.strip_prefix('+').unwrap_or(&result);
    (!digits.is_empty() && digits.bytes().all(|b| b.is_ascii_digit())).then_some(result)
}
#[cfg(test)]
mod tests {
    use super::*;
    fn entry(id: u64, name: &str, number: &str) -> Contact {
        Contact {
            id,
            name: name.into(),
            number: number.into(),
        }
    }
    #[test]
    fn contacts_require_opt_in_and_disappear_on_revocation() {
        let mut c = Contacts::default();
        c.replace(false, vec![entry(1, "Café Test", "+1 (555) 0100")])
            .unwrap();
        assert!(c.search("cafe").is_empty());
        c.replace(true, vec![entry(1, "Café Test", "+1 (555) 0100")])
            .unwrap();
        assert_eq!(c.search("cafe")[0].id, 1);
        assert_eq!(c.action(1, false).unwrap(), "tel:+15550100");
        assert_eq!(c.action(1, true).unwrap(), "smsto:+15550100");
        c.replace(false, vec![]).unwrap();
        assert!(c.action(1, false).is_err());
        assert!(c.search("cafe").is_empty());
    }
    #[test]
    fn malformed_or_oversized_contacts_clear_stale_data_and_never_form_service_codes() {
        let mut c = Contacts::default();
        c.replace(true, vec![entry(1, "Test", "5550100")]).unwrap();
        assert!(c
            .replace(
                true,
                vec![
                    entry(1, "Test", "5550100"),
                    entry(1, "Duplicate", "5550101")
                ]
            )
            .is_err());
        assert!(c.search("test").is_empty());
        for number in ["*123#", "1+2", "+", "tel:123", "123;456", "123\n456"] {
            assert!(dial_number(number).is_none());
        }
        assert!(c.replace(true, vec![entry(1, "Test", "1"); 2001]).is_err());
    }
}
