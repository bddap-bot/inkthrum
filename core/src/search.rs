//! Bounded Unicode search shared by typing and speech candidates.
use pinyin::ToPinyin;
use unicode_casefold::UnicodeCaseFold;
use unicode_normalization::{char::is_combining_mark, UnicodeNormalization};

pub const MAX_QUERY_CHARS: usize = 64;

pub fn normalize(text: &str) -> String {
    text.nfkd()
        .filter(|c| !is_combining_mark(*c))
        .case_fold()
        .map(|c| if c.is_alphanumeric() { c } else { ' ' })
        .collect::<String>()
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

pub fn pinyin_aliases(normalized: &str) -> Vec<String> {
    let mut joined = String::new();
    let mut spaced = String::new();
    let mut converted = false;
    for character in normalized.chars() {
        if let Some(pinyin) = character.to_pinyin() {
            converted = true;
            joined.push_str(pinyin.plain());
            if !spaced.is_empty() && !spaced.ends_with(' ') {
                spaced.push(' ');
            }
            spaced.push_str(pinyin.plain());
            spaced.push(' ');
        } else {
            joined.push(character);
            spaced.push(character);
        }
    }
    if !converted {
        return Vec::new();
    }
    let mut aliases = vec![normalize(&joined), normalize(&spaced)];
    aliases.dedup();
    aliases
}

/// Optimal string alignment distance, with adjacent transposition tolerance.
/// Inputs are already bounded by the caller.
fn distance(a: &[char], b: &[char]) -> usize {
    let mut before = vec![0; b.len() + 1];
    let mut previous: Vec<_> = (0..=b.len()).collect();
    let mut current = vec![0; b.len() + 1];
    for (i, &x) in a.iter().enumerate() {
        current[0] = i + 1;
        for (j, &y) in b.iter().enumerate() {
            current[j + 1] = (previous[j + 1] + 1)
                .min(current[j] + 1)
                .min(previous[j] + usize::from(x != y));
            if i > 0 && j > 0 && x == b[j - 1] && a[i - 1] == y {
                current[j + 1] = current[j + 1].min(before[j - 1] + 1);
            }
        }
        std::mem::swap(&mut before, &mut previous);
        std::mem::swap(&mut previous, &mut current);
    }
    previous[b.len()]
}

/// Raw bytes are bounded before Unicode normalization. A query is prepared once
/// per catalog operation, not once for every candidate.
pub struct Query {
    text: String,
    chars: Vec<char>,
}

impl Query {
    pub fn new(raw: &str) -> Option<Self> {
        if raw.len() > 1024 {
            return None;
        }
        let text = normalize(raw);
        let chars: Vec<_> = text.chars().take(MAX_QUERY_CHARS + 1).collect();
        if chars.is_empty() || chars.len() > MAX_QUERY_CHARS {
            return None;
        }
        Some(Self { text, chars })
    }

    pub fn score(&self, normalized_label: &str) -> Option<u32> {
        let query = &self.text;
        let q = &self.chars;
        if normalized_label == query {
            return Some(1000);
        }
        if normalized_label.starts_with(query) {
            return Some(900);
        }
        if normalized_label
            .split_whitespace()
            .any(|w| w.starts_with(query))
        {
            return Some(800);
        }
        if normalized_label.contains(query) {
            return Some(700);
        }
        if q.len() < 4 {
            return None;
        }
        std::iter::once(normalized_label)
            .chain(normalized_label.split_whitespace())
            .filter_map(|part| {
                let p: Vec<_> = part.chars().take(MAX_QUERY_CHARS + 1).collect();
                if p.len() > MAX_QUERY_CHARS || p.len().abs_diff(q.len()) > q.len() / 3 {
                    return None;
                }
                let errors = distance(q, &p);
                if errors * 3 > q.len().max(p.len()) {
                    return None;
                }
                // Normalized penalty is bounded by 100, even for long names.
                Some(600 - (errors * 300 / q.len().max(p.len())) as u32)
            })
            .max()
    }
}

/// Convenience entry point for individual comparisons. Catalogs cache Query.
pub fn score(normalized_label: &str, query: &str) -> Option<u32> {
    Query::new(query)?.score(normalized_label)
}
