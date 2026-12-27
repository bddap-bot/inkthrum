//! Session selection and transport availability, independent of Android.
use serde::{Deserialize, Serialize};
use std::collections::BTreeSet;
#[derive(Clone, Deserialize, Serialize)]
pub struct Session {
    pub id: String,
    pub title: String,
    pub playing: bool,
    pub paused: bool,
    pub play: bool,
    pub pause: bool,
    pub next: bool,
    pub previous: bool,
}
#[derive(Default)]
pub struct Media(Vec<Session>);
impl Media {
    pub fn replace(&mut self, enabled: bool, sessions: Vec<Session>) -> Result<(), &'static str> {
        self.0.clear();
        if !enabled {
            return Ok(());
        }
        if sessions.len() > 32 {
            return Err("Too many playback sessions. Open the player to control playback.");
        }
        let mut ids = BTreeSet::new();
        if sessions.iter().any(|s| {
            s.id.is_empty() || s.id.len() > 256 || s.title.len() > 256 || !ids.insert(s.id.clone())
        }) {
            return Err("Playback controls are unavailable. Open the player.");
        }
        self.0 = sessions;
        Ok(())
    }
    pub fn current(&self) -> Option<&Session> {
        self.0
            .iter()
            .filter(|s| s.playing || s.paused)
            .min_by_key(|s| !s.playing)
    }
    pub fn command(&self, id: &str, command: &str) -> Result<(), &'static str> {
        let s = self
            .current()
            .filter(|s| s.id == id)
            .ok_or("Playback session ended. Choose a current player.")?;
        let available = match command {
            "play" => s.play && s.paused,
            "pause" => s.pause && s.playing,
            "next" => s.next,
            "previous" => s.previous,
            _ => false,
        };
        if available {
            Ok(())
        } else {
            Err("This playback action is unavailable.")
        }
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    fn session(id: &str, playing: bool) -> Session {
        Session {
            id: id.into(),
            title: "Sample".into(),
            playing,
            paused: !playing,
            play: true,
            pause: true,
            next: false,
            previous: false,
        }
    }
    #[test]
    fn media_selects_active_player_and_rejects_stale_or_unsupported_controls() {
        let mut m = Media::default();
        m.replace(
            true,
            vec![session("paused", false), session("playing", true)],
        )
        .unwrap();
        assert_eq!(m.current().unwrap().id, "playing");
        assert!(m.command("playing", "pause").is_ok());
        assert!(m.command("playing", "next").is_err());
        assert!(m.command("paused", "play").is_err());
        m.replace(true, vec![]).unwrap();
        assert!(m.current().is_none());
        assert!(m.command("playing", "pause").is_err());
        m.replace(false, vec![session("playing", true)]).unwrap();
        assert!(m.current().is_none());
    }
}
