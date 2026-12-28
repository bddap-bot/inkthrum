//! Framework-neutral push-to-talk sessions. Audio never enters persisted state.
pub const RECORD_LIMIT_MS: u64 = 15_000;
/// People release as the word ends; 100 ms of lost ending is enough to lose a short name.
pub const RELEASE_TAIL_MS: u64 = 300;
pub const FINISH_TIMEOUT_MS: u64 = 30_000;
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum State {
    Idle,
    Recording(u64),
    Finishing(u64),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Effect {
    None,
    RequestPermission,
    Unavailable,
    Start(u64),
    Stop(u64),
    Cancel(u64),
}

pub struct Voice {
    state: State,
    next_id: u64,
}

impl Default for Voice {
    fn default() -> Self {
        Self {
            state: State::Idle,
            next_id: 0,
        }
    }
}

impl Voice {
    pub fn state(&self) -> State {
        self.state
    }

    pub fn press(&mut self, permission: bool, on_device: bool) -> Effect {
        if self.state != State::Idle {
            return Effect::None;
        }
        if !permission {
            return Effect::RequestPermission;
        }
        if !on_device {
            return Effect::Unavailable;
        }
        let Some(id) = self.next_id.checked_add(1) else {
            return Effect::Unavailable;
        };
        self.next_id = id;
        self.state = State::Recording(id);
        Effect::Start(id)
    }

    pub fn release(&mut self) -> Effect {
        if let State::Recording(id) = self.state {
            self.state = State::Finishing(id);
            Effect::Stop(id)
        } else {
            Effect::None
        }
    }

    pub fn cancel(&mut self) -> Effect {
        let old = std::mem::replace(&mut self.state, State::Idle);
        match old {
            State::Recording(id) | State::Finishing(id) => Effect::Cancel(id),
            State::Idle => Effect::None,
        }
    }

    /// The bridge calls this for final results, errors and timeout. Stale
    /// callbacks cannot finish a later session or replace its candidates.
    pub fn finish(&mut self, session: u64) -> bool {
        if matches!(self.state, State::Recording(id) | State::Finishing(id) if id == session) {
            self.state = State::Idle;
            true
        } else {
            false
        }
    }
}

/// Keep the unknown escape and whole phrases, never a shortened app name.
pub fn supported_phrases(phrases: &[String], mut known: impl FnMut(&str) -> bool) -> Vec<&str> {
    phrases
        .iter()
        .map(String::as_str)
        .filter(|phrase| *phrase == "[unk]" || phrase.split_whitespace().all(&mut known))
        .collect()
}
