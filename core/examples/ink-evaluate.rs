//! Diagnostic for recorded JSON strokes; never an Android UI acceptance substitute.
use inkthrum_core::ink::{Recognizer, Stroke};
use serde_json::{json, Value};
use std::{error::Error, fs::File, io::Read};
fn main() -> Result<(), Box<dyn Error>> {
    let path = std::env::args()
        .nth(1)
        .ok_or("Pass a recorded-stroke JSON file")?;
    let mut input = String::new();
    File::open(path)?
        .take(16 * 1024 * 1024 + 1)
        .read_to_string(&mut input)?;
    if input.len() > 16 * 1024 * 1024 {
        return Err("Input exceeds 16 MiB".into());
    }
    let samples: Vec<Value> = serde_json::from_str(&input)?;
    if samples.len() > 10000 {
        return Err("Too many samples".into());
    }
    let recognizer = Recognizer::default();
    let mut results = Vec::new();
    for sample in samples {
        let strokes: Vec<Stroke> = serde_json::from_value(sample["strokes"].clone())?;
        let candidates = recognizer.recognize(&strokes);
        let labels: String = candidates.iter().map(|c| c.letter).collect();
        results.push(
            json!({"id":sample["id"],"label":sample["label"],"candidates":labels,
            "errors":candidates.iter().map(|c|c.error).collect::<Vec<_>>() }),
        );
    }
    println!("{}", serde_json::to_string_pretty(&results)?);
    Ok(())
}
