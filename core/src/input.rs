//! Handwriting query composition, independent of Android touch dispatch.
use crate::ink::{Recognizer, Stroke};

#[derive(Default)]
pub struct Input {
    query: String,
    alternatives: Vec<char>,
}

#[derive(Debug, PartialEq, Eq)]
pub enum InkResult {
    Letter,
    Erased,
    Unrecognized,
    Limit,
}

impl Input {
    pub fn query(&self) -> &str {
        &self.query
    }
    pub fn alternatives(&self) -> &[char] {
        &self.alternatives
    }

    pub fn set_text(&mut self, text: String) -> Result<(), &'static str> {
        if !valid_text(&text) {
            return Err("Enter an app name of at most 64 characters");
        }
        self.query = text;
        self.alternatives.clear();
        Ok(())
    }

    pub fn erase(&mut self) {
        self.query.pop();
        self.alternatives.clear();
    }

    pub fn correct(&mut self, letter: char) -> Result<(), &'static str> {
        if !self.alternatives.contains(&letter) || self.query.is_empty() {
            return Err("That handwriting alternative is no longer available");
        }
        self.query.pop();
        self.query.push(letter.to_ascii_lowercase());
        self.alternatives.clear();
        Ok(())
    }

    pub fn ink(&mut self, recognizer: &Recognizer, strokes: &[Stroke]) -> InkResult {
        self.alternatives.clear();
        if erase_gesture(strokes) {
            self.erase();
            return InkResult::Erased;
        }
        let candidates = recognizer.recognize(strokes);
        let Some(first) = candidates.first() else {
            return InkResult::Unrecognized;
        };
        let next = format!("{}{}", self.query, first.letter.to_ascii_lowercase());
        if !valid_text(&next) {
            return InkResult::Limit;
        }
        self.query = next;
        self.alternatives = candidates.iter().map(|c| c.letter).collect();
        InkResult::Letter
    }
}

fn valid_text(text: &str) -> bool {
    text.len() <= 1024 && text.chars().count() <= 64
}

fn erase_gesture(strokes: &[Stroke]) -> bool {
    if strokes.len() != 1 {
        return false;
    }
    let stroke = &strokes[0];
    if !(2..=2048).contains(&stroke.len())
        || stroke
            .iter()
            .any(|p| !p.x.is_finite() || !p.y.is_finite() || p.x.abs() > 1.0e6 || p.y.abs() > 1.0e6)
    {
        return false;
    }
    let first = stroke[0];
    let last = stroke[stroke.len() - 1];
    let distance = first.x - last.x;
    let min_y = stroke.iter().map(|p| p.y).fold(f32::INFINITY, f32::min);
    let max_y = stroke.iter().map(|p| p.y).fold(f32::NEG_INFINITY, f32::max);
    let travel: f32 = stroke.windows(2).map(|p| (p[1].x - p[0].x).abs()).sum();
    distance >= 48.0 && max_y - min_y <= distance * 0.18 && travel <= distance * 1.15
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::ink::Point;
    fn stroke(points: &[(f32, f32)]) -> Vec<Stroke> {
        vec![points.iter().map(|&(x, y)| Point { x, y }).collect()]
    }
    #[test]
    fn letters_compose_and_leftward_erase_removes_one_character() {
        let recognizer = Recognizer::default();
        let mut input = Input::default();
        assert_eq!(
            input.ink(&recognizer, &stroke(&[(0., 0.), (0., 100.), (100., 100.)])),
            InkResult::Letter
        );
        assert_eq!(input.query(), "l");
        assert_eq!(
            input.ink(&recognizer, &stroke(&[(50., 0.), (51., 100.)])),
            InkResult::Letter
        );
        assert_eq!(input.query(), "li");
        assert_eq!(
            input.ink(&recognizer, &stroke(&[(150., 50.), (90., 52.), (20., 50.)])),
            InkResult::Erased
        );
        assert_eq!(input.query(), "l");
        assert!(input.alternatives().is_empty());
    }
    #[test]
    fn erase_requires_a_leftward_line_and_taps_do_not_change_query() {
        let mut input = Input::default();
        input.set_text("日本語".into()).unwrap();
        assert!(!erase_gesture(&stroke(&[(0., 0.), (100., 0.)])));
        assert!(!erase_gesture(&stroke(&[(100., 0.), (0., 100.)])));
        assert!(!erase_gesture(&stroke(&[
            (100., 0.),
            (0., 0.),
            (90., 0.),
            (0., 0.)
        ])));
        assert_eq!(
            input.ink(&Recognizer::default(), &stroke(&[(10., 10.), (11., 11.)])),
            InkResult::Unrecognized
        );
        assert_eq!(input.query(), "日本語");
        input.erase();
        assert_eq!(input.query(), "日本");
    }
    #[test]
    fn corrections_expire_when_other_input_changes_query() {
        let mut input = Input::default();
        input.ink(
            &Recognizer::default(),
            &stroke(&[(0., 0.), (0., 100.), (100., 100.)]),
        );
        input.correct('L').unwrap();
        assert_eq!(input.query(), "l");
        assert!(input.correct('L').is_err());
        input.set_text("clock".into()).unwrap();
        assert!(input.correct('L').is_err());
        assert_eq!(input.query(), "clock");
    }
    #[test]
    fn nonmatching_typed_text_replaces_prior_query() {
        let mut input = Input::default();
        input.set_text("clock".into()).unwrap();
        input.set_text("---".into()).unwrap();
        assert_eq!(input.query(), "---");
        input.erase();
        assert_eq!(input.query(), "--");
    }
    #[test]
    fn punctuation_and_supplementary_characters_share_ink_and_text_limits() {
        let mut input = Input::default();
        for query in ["-".repeat(64), "😀".repeat(64)] {
            input.set_text(query.clone()).unwrap();
            assert_eq!(
                input.ink(&Recognizer::default(), &stroke(&[(0., 0.), (0., 100.)])),
                InkResult::Limit
            );
            assert_eq!(input.query(), query);
        }
    }
    #[test]
    fn rejected_text_and_ink_keep_the_bounded_query() {
        let mut input = Input::default();
        input.set_text("a".repeat(64)).unwrap();
        assert!(input.set_text("a".repeat(65)).is_err());
        assert_eq!(
            input.ink(&Recognizer::default(), &stroke(&[(0., 0.), (0., 100.)])),
            InkResult::Limit
        );
        assert_eq!(input.query(), "a".repeat(64));
    }
}

#[derive(Default)]
pub struct RefreshGate {
    held: bool,
    pending: bool,
}

impl RefreshGate {
    pub fn pointer(&mut self, held: bool) -> bool {
        self.held = held;
        self.settled()
    }

    pub fn settled(&mut self) -> bool {
        !self.held && std::mem::take(&mut self.pending)
    }

    pub fn request(&mut self, writing: bool) -> bool {
        self.pending = self.held || writing;
        !self.pending
    }
}

#[cfg(test)]
mod refresh_tests {
    use super::RefreshGate;

    #[test]
    fn catalog_refresh_waits_for_pointer_and_completed_ink() {
        let mut gate = RefreshGate::default();
        assert!(gate.request(false));
        assert!(!gate.pointer(true));
        assert!(!gate.request(false));
        assert!(!gate.request(false));
        assert!(gate.pointer(false));
        assert!(!gate.request(true));
        assert!(gate.pointer(false));
        assert!(gate.request(false));
        assert!(!gate.pointer(false));
    }

    #[test]
    fn settling_ink_cannot_release_a_newer_pointer() {
        let mut gate = RefreshGate::default();
        assert!(!gate.request(true));
        assert!(!gate.pointer(true));
        assert!(!gate.settled());
        assert!(!gate.request(false));
        assert!(gate.pointer(false));
        assert!(gate.request(false));
    }

    #[test]
    fn cancelled_ink_can_drain_without_another_touch() {
        let mut gate = RefreshGate::default();
        assert!(!gate.request(true));
        assert!(gate.settled());
        assert!(gate.request(false));
    }
}
