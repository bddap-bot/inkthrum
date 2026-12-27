//! Handwriting query composition, independent of Android touch dispatch.
use crate::ink::{Candidate, Recognizer, Stroke};

#[derive(Default, Clone)]
pub struct Input {
    query: String,
    alternatives: Vec<char>,
    choices: Vec<Vec<(char, u32)>>,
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
        self.choices = text.chars().map(|c| vec![(c, 0)]).collect();
        self.query = text;
        self.alternatives.clear();
        Ok(())
    }

    pub fn erase(&mut self) {
        self.query.pop();
        self.choices.pop();
        self.alternatives.clear();
    }

    pub fn correct(&mut self, letter: char) -> Result<(), &'static str> {
        if !self.alternatives.contains(&letter) || self.query.is_empty() {
            return Err("That handwriting alternative is no longer available");
        }
        self.query.pop();
        self.query.push(letter.to_ascii_lowercase());
        if let Some(last) = self.choices.last_mut() {
            *last = vec![(letter.to_ascii_lowercase(), 0)];
        }
        self.alternatives.clear();
        Ok(())
    }

    pub fn ink(&mut self, recognizer: &Recognizer, strokes: &[Stroke]) -> InkResult {
        self.alternatives.clear();
        if erase_gesture(strokes) {
            self.erase();
            return InkResult::Erased;
        }
        self.append_candidates(&recognizer.recognize(strokes))
    }

    fn append_candidates(&mut self, candidates: &[Candidate]) -> InkResult {
        let Some(first) = candidates.first() else {
            return InkResult::Unrecognized;
        };
        let next = format!("{}{}", self.query, first.letter.to_ascii_lowercase());
        if !valid_text(&next) {
            return InkResult::Limit;
        }
        self.query = next;
        self.choices.push(
            candidates
                .iter()
                .map(|c| {
                    (
                        c.letter.to_ascii_lowercase(),
                        (c.error.max(0.) * 1000.).round() as u32,
                    )
                })
                .collect(),
        );
        self.alternatives = candidates.iter().map(|c| c.letter).collect();
        InkResult::Letter
    }

    pub fn search_queries(&self) -> Vec<(String, u32)> {
        let mut beam = vec![(String::new(), 0_u32)];
        for choices in &self.choices {
            let mut next = Vec::new();
            for (prefix, cost) in &beam {
                for &(letter, letter_cost) in choices {
                    let mut query = prefix.clone();
                    query.push(letter);
                    next.push((query, cost.saturating_add(letter_cost)));
                }
            }
            next.sort_by(|a, b| a.1.cmp(&b.1).then(a.0.cmp(&b.0)));
            next.truncate(32);
            beam = next;
        }
        beam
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
        assert!(input.alternatives().contains(&'I'));
        input.correct('I').unwrap();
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

#[cfg(test)]
mod hypothesis_tests {
    use super::*;
    fn candidate(letter: char, probability: f32) -> Candidate {
        Candidate {
            letter,
            error: -probability.ln(),
        }
    }
    #[test]
    fn ambiguity_survives_until_corrected_erased_or_replaced() {
        let mut input = Input::default();
        input.append_candidates(&[candidate('I', 0.6), candidate('L', 0.4)]);
        input.append_candidates(&[candidate('O', 0.7), candidate('C', 0.3)]);
        assert_eq!(input.query(), "io");
        assert!(input.search_queries().iter().any(|(q, _)| q == "lc"));
        input.correct('C').unwrap();
        assert!(input.search_queries().iter().all(|(q, _)| q.ends_with('c')));
        input.erase();
        assert_eq!(input.search_queries().len(), 2);
        input.set_text("写真".into()).unwrap();
        assert_eq!(input.search_queries(), vec![("写真".into(), 0)]);
    }
    #[test]
    fn ambiguity_is_bounded_and_cannot_leak_hidden_apps() {
        use crate::{
            catalog::{App, AppId, Catalog},
            storage::Preferences,
        };
        let mut input = Input::default();
        input.append_candidates(&[candidate('I', 0.6), candidate('L', 0.4)]);
        let mut catalog = Catalog::default();
        catalog
            .replace(vec![App {
                id: AppId {
                    profile: 0,
                    component: "letters/.Mail".into(),
                },
                label: "Lunar".into(),
                available: true,
            }])
            .unwrap();
        let mut preferences = Preferences::default();
        assert_eq!(
            catalog
                .search_hypotheses(&input.search_queries(), &preferences)
                .len(),
            1
        );
        preferences.hidden.insert("0:letters/.Mail".into());
        assert!(catalog
            .search_hypotheses(&input.search_queries(), &preferences)
            .is_empty());
        for _ in 0..10 {
            input.append_candidates(&[
                candidate('A', 0.5),
                candidate('B', 0.3),
                candidate('C', 0.2),
            ]);
        }
        assert_eq!(input.search_queries().len(), 32);
    }
}

#[cfg(test)]
mod catalog_hypothesis_tests {
    use crate::{
        catalog::{App, AppId, Catalog},
        storage::Preferences,
    };
    #[test]
    fn hypothesis_costs_order_candidates_and_excess_queries_are_ignored() {
        let mut catalog = Catalog::default();
        catalog
            .replace(
                ["Amber", "Zebra"]
                    .into_iter()
                    .map(|label| App {
                        id: AppId {
                            profile: 0,
                            component: label.into(),
                        },
                        label: label.into(),
                        available: true,
                    })
                    .collect(),
            )
            .unwrap();
        let prefs = Preferences::default();
        let found = catalog.search_hypotheses(&[("a".into(), 2000), ("z".into(), 100)], &prefs);
        assert_eq!(
            found.iter().map(|a| a.label.as_str()).collect::<Vec<_>>(),
            vec!["Zebra", "Amber"]
        );
        let mut queries = vec![("no match".into(), 0); 32];
        queries.push(("z".into(), 0));
        assert!(catalog.search_hypotheses(&queries, &prefs).is_empty());
    }
}
