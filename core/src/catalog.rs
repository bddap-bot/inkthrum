use crate::{search, storage::Preferences};
use serde::{Deserialize, Serialize};

const MAX_APPS: usize = 4096;
const MAX_LABEL_CHARS: usize = 256;

#[derive(Debug, Clone, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize)]
pub struct AppId {
    pub profile: u64,
    pub component: String,
}

impl AppId {
    pub fn key(&self) -> String {
        format!("{}:{}", self.profile, self.component)
    }

    pub(crate) fn valid_key(key: &str) -> bool {
        let Some((profile, component)) = key.split_once(':') else {
            return false;
        };
        !component.is_empty()
            && component.len() <= 1024
            && profile
                .parse::<u64>()
                .is_ok_and(|serial| serial.to_string() == profile)
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct App {
    pub id: AppId,
    pub label: String,
    pub available: bool,
}

struct Entry {
    app: App,
    normalized: String,
    pinyin: Vec<String>,
}

impl Entry {
    fn score(&self, query: &search::Query) -> Option<u32> {
        query
            .score(&self.normalized)
            .into_iter()
            .chain(
                self.pinyin
                    .iter()
                    .filter_map(|alias| query.score(alias).map(|score| score.saturating_sub(100))),
            )
            .max()
    }
}

#[derive(Default)]
pub struct Catalog {
    entries: Vec<Entry>,
    shortened_labels: bool,
}

impl Catalog {
    pub(crate) fn ink_support(&self, prefs: &Preferences, query: &str) -> (usize, usize) {
        let needle = search::normalize(query);
        self.entries
            .iter()
            .filter(|e| {
                e.app.available
                    && e.normalized.contains(&needle)
                    && !prefs.hidden.contains(&e.app.id.key())
            })
            .fold((0, 0), |(starts, contains), e| {
                (
                    starts + usize::from(e.normalized.starts_with(&needle)),
                    contains + 1,
                )
            })
    }

    /// Reject incomplete snapshots rather than silently dropping installed apps.
    /// Failed refreshes preserve the previous catalog.
    pub fn replace(&mut self, apps: Vec<App>) -> Result<(), &'static str> {
        if apps.len() > MAX_APPS {
            return Err("Too many apps in catalog");
        }
        let mut ids = std::collections::BTreeSet::new();
        for app in &apps {
            if app.id.component.is_empty()
                || app.id.component.len() > 1024
                || app.label.trim().is_empty()
                || !ids.insert(app.id.clone())
            {
                return Err("Invalid or duplicate app entry");
            }
        }
        let mut shortened_labels = false;
        let mut entries: Vec<_> = apps
            .into_iter()
            .map(|mut app| {
                if app.label.chars().count() > MAX_LABEL_CHARS {
                    app.label = app.label.chars().take(MAX_LABEL_CHARS - 1).collect();
                    app.label.push('…');
                    shortened_labels = true;
                }
                let normalized = search::normalize(&app.label);
                Entry {
                    pinyin: search::pinyin_aliases(&normalized),
                    normalized,
                    app,
                }
            })
            .collect();
        entries.sort_by(|a, b| {
            a.normalized
                .cmp(&b.normalized)
                .then(a.app.id.cmp(&b.app.id))
        });
        self.entries = entries;
        self.shortened_labels = shortened_labels;
        Ok(())
    }

    pub fn label_warning(&self) -> Option<&'static str> {
        self.shortened_labels
            .then_some("Some app labels were shortened for display.")
    }

    pub fn all(&self) -> Vec<&App> {
        self.entries
            .iter()
            .filter(|e| e.app.available)
            .map(|e| &e.app)
            .collect()
    }

    pub fn sections(&self) -> Vec<(String, usize)> {
        let mut sections = Vec::new();
        for (position, app) in self.all().iter().enumerate() {
            let letter = search::normalize(&app.label)
                .chars()
                .next()
                .filter(|c| c.is_alphabetic())
                .map_or_else(|| "#".into(), |c| c.to_uppercase().to_string());
            if sections
                .last()
                .is_none_or(|(previous, _)| previous != &letter)
            {
                sections.push((letter, position));
            }
        }
        sections
    }

    pub fn recommendations(&self, prefs: &Preferences, now: u64, hour: u8) -> Vec<&App> {
        self.contextual_recommendations(prefs, now, hour, None)
    }

    pub fn contextual_recommendations(
        &self,
        prefs: &Preferences,
        now: u64,
        hour: u8,
        area: Option<&crate::context::Area>,
    ) -> Vec<&App> {
        let mut entries: Vec<_> = self
            .entries
            .iter()
            .filter(|e| {
                let key = e.app.id.key();
                e.app.available && !prefs.hidden.contains(&key) && !prefs.favorites.contains(&key)
            })
            .collect();
        entries.sort_by_cached_key(|e| {
            let score = prefs.usage.get(&e.app.id.key()).map_or(0, |u| {
                let frequency = u.count.min(1000) as u64;
                let context = u.hours[usize::from(hour % 24)].min(100) as u64 * 10;
                let recency = 240_u64.saturating_sub(now.saturating_sub(u.last_launch) / 60);
                let location = if prefs.location_enabled {
                    area.and_then(|a| u.areas.get(a.key()))
                        .copied()
                        .unwrap_or(0)
                        .min(100) as u64
                        * 20
                } else {
                    0
                };
                frequency + context + recency + location
            });
            std::cmp::Reverse(score)
        });
        entries.into_iter().take(6).map(|e| &e.app).collect()
    }

    pub fn search(&self, query: &str, prefs: &Preferences) -> Vec<&App> {
        let Some(query) = search::Query::new(query) else {
            return Vec::new();
        };
        let mut matches: Vec<_> = self
            .entries
            .iter()
            .filter(|e| e.app.available && !prefs.hidden.contains(&e.app.id.key()))
            .filter_map(|e| e.score(&query).map(|score| (score, &e.app)))
            .collect();
        matches.sort_by_key(|(score, _)| std::cmp::Reverse(*score));
        matches.into_iter().map(|(_, app)| app).collect()
    }

    pub fn search_input(&self, input: &crate::input::Input, prefs: &Preferences) -> Vec<&App> {
        if !input.has_ink() {
            return self.search(input.query(), prefs);
        }
        let search = input.search();
        let mut matches: Vec<_> = self
            .entries
            .iter()
            .filter(|e| e.app.available && !prefs.hidden.contains(&e.app.id.key()))
            .filter_map(|e| {
                search
                    .label_cost(&e.normalized)
                    .into_iter()
                    .chain(e.pinyin.iter().filter_map(|alias| {
                        search
                            .label_cost(alias)
                            .map(|cost| cost.saturating_add(search.alias_penalty()))
                    }))
                    .min()
                    .map(|cost| (cost, &e.app))
            })
            .collect();
        matches.sort_by_key(|(cost, _)| *cost);
        matches.into_iter().map(|(_, app)| app).collect()
    }

    pub fn speech_phrases(&self, prefs: &Preferences) -> Vec<String> {
        let mut phrases = std::collections::BTreeSet::from(["[unk]".to_owned()]);
        for entry in &self.entries {
            if !entry.app.available || prefs.hidden.contains(&entry.app.id.key()) {
                continue;
            }
            let label = &entry.normalized;
            if label.is_empty() || !label.is_ascii() {
                continue;
            }
            phrases.insert(label.clone());
            phrases.insert(format!("open {label}"));
            phrases.insert(format!("launch {label}"));
        }
        phrases.into_iter().collect()
    }

    /// Multiple speech hypotheses share one deduplicated, deterministic ranking.
    pub fn voice_matches(&self, alternatives: &[String], prefs: &Preferences) -> Vec<&App> {
        let queries: Vec<_> = alternatives
            .iter()
            .take(8)
            .filter(|s| s.len() <= 1024 && !s.contains("[unk]"))
            .flat_map(|s| {
                let s = search::normalize(s);
                let name = s
                    .strip_prefix("open ")
                    .or_else(|| s.strip_prefix("launch "))
                    .unwrap_or(&s);
                [Some((name, 0)), heard_twice(name).map(|once| (once, 1))]
                    .into_iter()
                    .flatten()
                    .filter_map(|(name, penalty)| Some((search::Query::new(name)?, penalty)))
                    .collect::<Vec<_>>()
            })
            .collect();
        let mut matches: Vec<_> = self
            .entries
            .iter()
            .filter(|e| e.app.available && !prefs.hidden.contains(&e.app.id.key()))
            .filter_map(|e| {
                queries
                    .iter()
                    .filter_map(|(q, penalty)| Some(e.score(q)? - penalty))
                    .max()
                    .map(|score| (score, &e.app))
            })
            .collect();
        matches.sort_by_key(|(score, _)| std::cmp::Reverse(*score));
        matches.into_iter().take(12).map(|(_, app)| app).collect()
    }
}

/// The decoder sometimes reports one spoken name twice: "clock clock".
fn heard_twice(name: &str) -> Option<&str> {
    let (first, second) = name.split_at_checked(name.len() / 2)?;
    (second.strip_prefix(' ') == Some(first)).then_some(first)
}
