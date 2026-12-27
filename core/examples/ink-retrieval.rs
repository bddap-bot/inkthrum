//! Deterministic isolated-letter retrieval over a fixed catalog, with no learned usage.
use inkthrum_core::{
    catalog::{App, AppId, Catalog},
    ink::{Recognizer, Stroke},
    input::Input,
    storage::Preferences,
};
use serde::Deserialize;
use serde_json::json;
use std::{collections::BTreeMap, error::Error, fs, io::Read};
#[derive(Deserialize)]
struct Sample {
    writer: String,
    variant: String,
    label: String,
    strokes: Vec<Stroke>,
}
fn main() -> Result<(), Box<dyn Error>> {
    let args: Vec<_> = std::env::args().collect();
    if args.len() != 3 {
        return Err("Pass samples JSON and catalog text".into());
    }
    let samples: Vec<Sample> = serde_json::from_str(&read_bounded(&args[1], 16 * 1024 * 1024)?)?;
    let labels: Vec<_> = read_bounded(&args[2], 128 * 1024)?
        .lines()
        .map(str::to_owned)
        .collect();
    if samples.len() > 10000 || labels.len() < 200 || labels.len() > 1000 {
        return Err("Invalid benchmark size".into());
    }
    let mut groups: BTreeMap<(String, String), BTreeMap<char, Vec<Stroke>>> = BTreeMap::new();
    for sample in samples {
        groups
            .entry((sample.writer, sample.variant))
            .or_default()
            .insert(
                sample
                    .label
                    .to_ascii_lowercase()
                    .chars()
                    .next()
                    .ok_or("Empty label")?,
                sample.strokes,
            );
    }
    let mut catalog = Catalog::default();
    catalog.replace(
        labels
            .iter()
            .enumerate()
            .map(|(i, label)| App {
                id: AppId {
                    profile: 0,
                    component: format!("fixture/.App{i}"),
                },
                label: label.clone(),
                available: true,
            })
            .collect(),
    )?;
    let recognizer = Recognizer::default();
    let preferences = Preferences::default();
    let mut trials = Vec::new();
    for ((writer, variant), strokes) in groups {
        let mut prefixes: BTreeMap<String, Input> =
            BTreeMap::from([(String::new(), Input::default())]);
        for label in &labels {
            let mut prefix = String::new();
            let mut ranks = Vec::new();
            let mut true_ranks = Vec::new();
            for letter in label.chars().take(3).map(|c| c.to_ascii_lowercase()) {
                let previous = prefix.clone();
                prefix.push(letter);
                if !prefixes.contains_key(&prefix) {
                    let mut input = prefixes[&previous].clone();
                    input.ink(
                        &recognizer,
                        strokes.get(&letter).ok_or("Missing recorded letter")?,
                    );
                    prefixes.insert(prefix.clone(), input);
                }
                let input = &prefixes[&prefix];
                let rows = catalog.search_hypotheses(&input.search_queries(), &preferences);
                ranks.push(
                    rows.iter()
                        .position(|app| app.label == *label)
                        .map(|i| i + 1),
                );
                let mut truth = Input::default();
                truth.set_text(prefix.clone())?;
                let rows = catalog.search_hypotheses(&truth.search_queries(), &preferences);
                true_ranks.push(
                    rows.iter()
                        .position(|app| app.label == *label)
                        .map(|i| i + 1),
                );
            }
            trials.push(json!({"writer":writer,"variant":variant,"app":label,"ranks":ranks,"true_ranks":true_ranks}));
        }
    }
    println!("{}", serde_json::to_string(&trials)?);
    Ok(())
}

fn read_bounded(path: &str, limit: u64) -> Result<String, Box<dyn Error>> {
    let mut text = String::new();
    fs::File::open(path)?
        .take(limit + 1)
        .read_to_string(&mut text)?;
    if text.len() as u64 > limit {
        return Err("Benchmark input exceeds limit".into());
    }
    Ok(text)
}
