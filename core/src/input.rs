//! Handwriting query composition, independent of Android touch dispatch.
use crate::ink::{Candidate, Recognizer, Stroke};

#[derive(Default, Clone)]
pub struct Input {
    query: String,
    typed: String,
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
        self.choices.clear();
        self.typed = text.clone();
        self.query = text;
        self.alternatives.clear();
        Ok(())
    }

    pub fn erase(&mut self) {
        self.query.pop();
        if self.choices.pop().is_none() {
            self.typed.pop();
        }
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
        self.compose(recognizer, strokes, |_| (0, 0))
    }

    pub fn ink_for_apps(
        &mut self,
        recognizer: &Recognizer,
        strokes: &[Stroke],
        catalog: &crate::catalog::Catalog,
        prefs: &crate::storage::Preferences,
    ) -> InkResult {
        self.compose(recognizer, strokes, |query| {
            catalog.ink_support(prefs, query)
        })
    }

    fn compose(
        &mut self,
        recognizer: &Recognizer,
        strokes: &[Stroke],
        support: impl Fn(&str) -> (usize, usize),
    ) -> InkResult {
        self.alternatives.clear();
        if erase_gesture(strokes) {
            self.erase();
            return InkResult::Erased;
        }
        let mut candidates = recognizer.recognize(strokes);
        // A straight stem has no distinguishing foot or dot. Resolve only
        // this ambiguity, leaving the classifier and all other shapes alone.
        if let [line] = strokes {
            if !candidates.is_empty() && line.len() >= 2 {
                let height = (line[0].y - line[line.len() - 1].y).abs();
                if height >= 20.
                    && line
                        .iter()
                        .all(|p| (p.x - line[0].x).abs() <= height * 0.12)
                {
                    let i = support(&format!("{}i", self.query));
                    let l = support(&format!("{}l", self.query));
                    let preferred = if i >= l { 'I' } else { 'L' };
                    let cost = candidates[0].error;
                    candidates
                        .sort_by_key(|c| (c.letter != preferred, !matches!(c.letter, 'I' | 'L')));
                    candidates[0].error = cost;
                    candidates[1].error = cost;
                }
            }
        }
        self.append_candidates(&candidates)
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
        self.alternatives = candidates.iter().take(3).map(|c| c.letter).collect();
        InkResult::Letter
    }

    pub(crate) fn has_ink(&self) -> bool {
        !self.choices.is_empty()
    }

    pub(crate) fn search(&self) -> InkSearch<'_> {
        let with_sentinel = crate::search::normalize(&format!("{}a", self.typed));
        InkSearch {
            typed: with_sentinel.strip_suffix('a').unwrap_or("").to_owned(),
            choices: &self.choices,
            prior: include_str!("../data/handwriting-match-prior.txt")
                .trim()
                .parse()
                .expect("development-selected match prior"),
            primary: crate::search::Query::new(&self.query),
            primary_cost: self
                .choices
                .iter()
                .filter_map(|c| c.first())
                .fold(0_u32, |sum, (_, cost)| sum.saturating_add(*cost)),
        }
    }
}

pub(crate) struct InkSearch<'a> {
    typed: String,
    choices: &'a [Vec<(char, u32)>],
    prior: u32,
    primary: Option<crate::search::Query>,
    primary_cost: u32,
}

impl InkSearch<'_> {
    pub(crate) fn alias_penalty(&self) -> u32 {
        self.prior
    }

    pub(crate) fn label_cost(&self, normalized: &str) -> Option<u32> {
        let exact = normalized
            .char_indices()
            .filter_map(|(start, _)| {
                let suffix = normalized[start..].strip_prefix(&self.typed)?;
                let mut letters = suffix.chars();
                let mut cost = 0_u32;
                for choices in self.choices {
                    let next = letters.next()?;
                    cost = cost.saturating_add(choices.iter().find(|(c, _)| *c == next)?.1);
                }
                let penalty = if start == 0 && letters.next().is_none() {
                    0
                } else if start == 0 {
                    self.prior
                } else if normalized[..start].ends_with(' ') && !self.typed.contains(' ') {
                    self.prior * 2
                } else {
                    self.prior * 3
                };
                Some(cost.saturating_add(penalty))
            })
            .min();
        // Keep the primary query's bounded typo recovery after typed/ink mixing.
        // Alternative letters use catalog-constrained matching, without a beam.
        let fuzzy = self
            .primary
            .as_ref()
            .and_then(|q| q.score(normalized))
            .filter(|score| *score < 700)
            .map(|score| ((1000 - score) * self.prior / 100).saturating_add(self.primary_cost));
        exact.into_iter().chain(fuzzy).min()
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
    use crate::{
        catalog::{App, AppId, Catalog},
        storage::Preferences,
    };

    fn candidate(letter: char, probability: f32) -> Candidate {
        Candidate {
            letter,
            error: -probability.ln(),
        }
    }

    fn catalog(labels: &[&str]) -> Catalog {
        let mut catalog = Catalog::default();
        catalog
            .replace(
                labels
                    .iter()
                    .map(|label| App {
                        id: AppId {
                            profile: 0,
                            component: label.to_string(),
                        },
                        label: label.to_string(),
                        available: true,
                    })
                    .collect(),
            )
            .unwrap();
        catalog
    }

    #[test]
    fn fourth_choice_survives_without_combinatorial_beam() {
        let mut input = Input::default();
        for _ in 0..8 {
            input.append_candidates(&[
                candidate('A', 0.4),
                candidate('B', 0.3),
                candidate('C', 0.2),
                candidate('D', 0.1),
            ]);
        }
        let catalog = catalog(&["dddddddd tool", "aaaaaaaa tool"]);
        let prefs = Preferences::default();
        let rows = catalog.search_input(&input, &prefs);
        assert_eq!(
            rows.iter().map(|a| a.label.as_str()).collect::<Vec<_>>(),
            ["aaaaaaaa tool", "dddddddd tool"]
        );
        assert_eq!(input.alternatives(), ['A', 'B', 'C']);
        assert!(input.correct('D').is_err());
        input.correct('C').unwrap();
        assert!(catalog
            .search_input(&input, &prefs)
            .iter()
            .all(|app| app.label != "dddddddd tool"));
        input.erase();
        assert_eq!(catalog.search_input(&input, &prefs).len(), 2);
    }

    #[test]
    fn typed_unicode_boundaries_and_hidden_apps_keep_their_contract() {
        let mut input = Input::default();
        input.set_text("CAFÉ-".into()).unwrap();
        input.append_candidates(&[candidate('I', 0.6), candidate('L', 0.4)]);
        let catalog = catalog(&["Café Lunar", "Café Ink", "写真"]);
        let mut prefs = Preferences::default();
        assert_eq!(catalog.search_input(&input, &prefs)[0].label, "Café Ink");
        prefs.hidden.insert("0:Café Ink".into());
        assert_eq!(catalog.search_input(&input, &prefs)[0].label, "Café Lunar");
        input.correct('L').unwrap();
        assert_eq!(catalog.search_input(&input, &prefs).len(), 1);
        input.erase();
        assert_eq!(input.query(), "CAFÉ-");
        input.erase();
        assert_eq!(input.query(), "CAFÉ");
        input.set_text("写真".into()).unwrap();
        assert_eq!(catalog.search_input(&input, &prefs)[0].label, "写真");
    }
    #[test]
    fn mixed_input_retains_typo_recovery_and_multiword_match_tiers() {
        let mut input = Input::default();
        input.set_text("clok".into()).unwrap();
        input.append_candidates(&[candidate('S', 0.8), candidate('E', 0.2)]);
        let catalog = catalog(&["Clocks"]);
        assert_eq!(
            catalog.search_input(&input, &Preferences::default()).len(),
            1
        );
        input.set_text("foo ".into()).unwrap();
        input.append_candidates(&[candidate('B', 1.0)]);
        assert_eq!(
            input.search().label_cost("x foo bar"),
            Some(input.search().prior * 3)
        );
        assert_eq!(
            input.search().label_cost("foo bar"),
            Some(input.search().prior)
        );
    }
    #[test]
    fn original_label_precedence_survives_probable_pinyin_alternative() {
        let mut input = Input::default();
        input.set_text("dit".into()).unwrap();
        input.append_candidates(&[candidate('U', 0.6), candidate('A', 0.4)]);
        let catalog = catalog(&["Dita tool", "地图工具"]);
        let rows = catalog.search_input(&input, &Preferences::default());
        assert_eq!(
            rows.iter()
                .map(|app| app.label.as_str())
                .collect::<Vec<_>>(),
            ["Dita tool", "地图工具"]
        );
    }
    #[test]
    fn confident_substring_match_beats_improbable_prefixes() {
        let mut input = Input::default();
        input.ink(
            &Recognizer::default(),
            &[vec![
                crate::ink::Point { x: 0., y: 0. },
                crate::ink::Point { x: 0., y: 100. },
                crate::ink::Point { x: 100., y: 100. },
            ]],
        );
        assert_eq!(input.query(), "l");
        let catalog = catalog(&[
            "Clock",
            "Zebra fixture 01",
            "Zebra fixture 02",
            "Zebra fixture 03",
            "Zebra fixture 04",
            "Zebra fixture 05",
            "Zebra fixture 06",
        ]);
        assert_eq!(
            catalog.search_input(&input, &Preferences::default())[0].label,
            "Clock"
        );
    }
}
