//! Ephemeral calendar instances and deterministic upcoming-event selection.
use serde::{Deserialize, Serialize};
#[derive(Clone, Deserialize, Serialize)]
pub struct Event {
    pub id: u64,
    pub title: String,
    pub start: u64,
    pub end: u64,
}
#[derive(Default)]
pub struct Events(Vec<Event>);
impl Events {
    pub fn replace(&mut self, enabled: bool, entries: Vec<Event>) -> Result<(), &'static str> {
        self.0.clear();
        if !enabled {
            return Ok(());
        }
        if entries.len() > 512 {
            return Err("Too many upcoming events. Open Calendar to browse them.");
        }
        if entries
            .iter()
            .any(|e| e.id == 0 || e.title.len() > 256 || e.end <= e.start)
        {
            return Err("Calendar data is unavailable. Open Calendar to view events.");
        }
        self.0 = entries;
        Ok(())
    }
    pub fn next(&self, now: u64) -> Option<&Event> {
        self.0
            .iter()
            .filter(|e| e.end > now && e.start.saturating_sub(now) <= 31 * 86400000)
            .min_by_key(|e| (e.start, e.id))
    }
    pub fn action(&self, id: u64, start: u64, now: u64) -> Option<&Event> {
        self.0
            .iter()
            .find(|e| e.id == id && e.start == start && e.end > now)
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn next_event_handles_day_boundary_expiry_and_revocation() {
        let mut events = Events::default();
        let day = 86400000;
        events
            .replace(
                true,
                vec![
                    Event {
                        id: 1,
                        title: "Evening".into(),
                        start: day - 1000,
                        end: day + 1000,
                    },
                    Event {
                        id: 2,
                        title: "Morning".into(),
                        start: day + 2000,
                        end: day + 3000,
                    },
                ],
            )
            .unwrap();
        assert_eq!(events.next(day).unwrap().id, 1);
        assert_eq!(events.next(day + 1000).unwrap().id, 2);
        assert!(events.action(1, day - 1000, day + 1000).is_none());
        events.replace(false, vec![]).unwrap();
        assert!(events.next(day).is_none());
    }
    #[test]
    fn malformed_calendar_replaces_no_stale_event() {
        let mut events = Events::default();
        assert!(events
            .replace(
                true,
                vec![Event {
                    id: 0,
                    title: "Bad".into(),
                    start: 0,
                    end: 0
                }]
            )
            .is_err());
        assert!(events.next(0).is_none());
    }
}
