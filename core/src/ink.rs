//! Latin letter classifier fitted on writer-isolated, licensed pen recordings.
use serde::{Deserialize, Serialize};
#[path = "ink_network.rs"]
mod network;
#[path = "ink_raster.rs"]
mod raster;

#[derive(Debug, Clone, Copy, Serialize, Deserialize)]
pub struct Point {
    pub x: f32,
    pub y: f32,
}
pub type Stroke = Vec<Point>;
#[derive(Debug, Clone, PartialEq)]
pub struct Candidate {
    pub letter: char,
    /// Negative log probability, retained without subtracting tiny values from one.
    pub error: f32,
}
pub struct Recognizer {
    weights: &'static [f32],
    temperature: f32,
}
impl Default for Recognizer {
    fn default() -> Self {
        Self {
            weights: network::weights(),
            temperature: include_str!("../data/handwriting-temperature.txt")
                .trim()
                .parse()
                .expect("fitted temperature"),
        }
    }
}
impl Recognizer {
    /// Coordinates are density-independent pixels. Invalid, tap-size and bounded
    /// adversarial paths return no letter. Valid paths retain all 26 letter probabilities.
    pub fn recognize(&self, strokes: &[Stroke]) -> Vec<Candidate> {
        let Some(image) = raster::raster(strokes) else {
            return Vec::new();
        };
        let logits: Vec<_> = network::infer(&image, self.weights)
            .into_iter()
            .map(|x| x / self.temperature)
            .collect();
        let maximum = logits.iter().copied().fold(f32::NEG_INFINITY, f32::max);
        let log_total = logits.iter().map(|x| (x - maximum).exp()).sum::<f32>().ln();
        let mut candidates: Vec<_> = logits
            .iter()
            .enumerate()
            .map(|(i, logit)| Candidate {
                letter: (b'A' + i as u8) as char,
                error: maximum - logit + log_total,
            })
            .collect();
        candidates.sort_by(|a, b| a.error.total_cmp(&b.error).then(a.letter.cmp(&b.letter)));
        candidates
    }
}

#[cfg(test)]
mod parity_tests {
    use super::*;
    #[test]
    fn a_valid_letter_keeps_a_normalized_distribution_over_every_class() {
        let candidates = Recognizer::default().recognize(&[vec![
            Point { x: 0., y: 0. },
            Point { x: 0., y: 100. },
            Point { x: 100., y: 100. },
        ]]);
        let mut letters: Vec<_> = candidates.iter().map(|c| c.letter).collect();
        letters.sort();
        assert_eq!(letters, ('A'..='Z').collect::<Vec<_>>());
        let probability: f32 = candidates.iter().map(|c| (-c.error).exp()).sum();
        assert!((probability - 1.).abs() < 0.0001);
    }

    #[test]
    fn raster_and_logits_match_the_training_implementation() {
        let shapes = vec![
            vec![vec![(0., 0.), (0., 100.), (100., 100.)]],
            vec![vec![
                (100., 10.),
                (70., 0.),
                (20., 10.),
                (0., 50.),
                (20., 90.),
                (70., 100.),
                (100., 90.),
            ]],
            vec![
                vec![(0., 0.), (0., 100.)],
                vec![(100., 0.), (100., 100.)],
                vec![(0., 50.), (100., 50.)],
            ],
            vec![
                vec![(60., 20.), (60., 85.), (40., 100.), (10., 90.)],
                vec![(60., 0.), (60., 0.)],
            ],
        ];
        let expected: Vec<_> = include_bytes!("../data/handwriting-parity.bin")
            .chunks_exact(4)
            .map(|b| f32::from_le_bytes(b.try_into().unwrap()))
            .collect();
        let mut offset = 0;
        for shape in shapes {
            let strokes: Vec<Stroke> = shape
                .into_iter()
                .map(|s| s.into_iter().map(|(x, y)| Point { x, y }).collect())
                .collect();
            let raster = raster::raster(&strokes).unwrap();
            for (&actual, &reference) in raster.iter().zip(&expected[offset..]) {
                assert!(
                    (actual - reference).abs() < 0.00001,
                    "raster {actual} != {reference}"
                );
            }
            offset += raster.len();
            let logits = network::infer(&raster, network::weights());
            for (&actual, &reference) in logits.iter().zip(&expected[offset..]) {
                assert!(
                    (actual - reference).abs() < 0.001,
                    "logit {actual} != {reference}"
                );
            }
            let temperature: f32 = include_str!("../data/handwriting-temperature.txt")
                .trim()
                .parse()
                .unwrap();
            let scaled: Vec<_> = expected[offset..offset + logits.len()]
                .iter()
                .map(|x| x / temperature)
                .collect();
            let maximum = scaled.iter().copied().fold(f32::NEG_INFINITY, f32::max);
            let log_total = scaled.iter().map(|x| (x - maximum).exp()).sum::<f32>().ln();
            for candidate in Recognizer::default().recognize(&strokes) {
                let reference =
                    maximum - scaled[candidate.letter as usize - 'A' as usize] + log_total;
                assert!((candidate.error - reference).abs() < 0.001);
            }
            offset += logits.len();
            let reversed: Vec<Stroke> = strokes
                .into_iter()
                .rev()
                .map(|mut s| {
                    s.reverse();
                    s
                })
                .collect();
            let reverse_raster = raster::raster(&reversed).unwrap();
            for (&forward, &backward) in raster.iter().zip(&reverse_raster) {
                assert!((forward - backward).abs() < 0.00001);
            }
        }
        assert_eq!(offset, expected.len());
    }
}
