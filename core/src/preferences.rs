use crate::{catalog::AppId, storage::Preferences};
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, Default, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "snake_case")]
pub enum Provider {
    #[default]
    DuckDuckGo,
    Google,
    Bing,
}
impl Provider {
    pub fn search_url(self, query: &str) -> Option<String> {
        let query = query.trim();
        if query.is_empty() || query.len() > 1024 {
            return None;
        }
        let mut encoded = String::new();
        for b in query.bytes() {
            if b.is_ascii_alphanumeric() || b"-._~".contains(&b) {
                encoded.push(char::from(b));
            } else {
                use std::fmt::Write;
                write!(encoded, "%{b:02X}").ok()?;
            }
        }
        let base = match self {
            Self::DuckDuckGo => "https://duckduckgo.com/?q=",
            Self::Google => "https://www.google.com/search?q=",
            Self::Bing => "https://www.bing.com/search?q=",
        };
        Some(format!("{base}{encoded}"))
    }
}

#[derive(Deserialize)]
#[serde(tag = "op", rename_all = "snake_case")]
pub enum Change {
    Favorite { id: AppId, slot: usize },
    MoveFavorite { from: usize, to: usize },
    RemoveFavorite { slot: usize },
    Hide { id: AppId },
    Unhide { id: AppId },
    Web { enabled: bool },
    Provider { provider: Provider },
    ResetLearning,
    Location { enabled: bool },
    Contacts { enabled: bool },
    Calendar { enabled: bool },
    Media { enabled: bool },
    Weather { enabled: bool },
    WeatherUnit { unit: crate::weather::Unit },
    Wallpaper { enabled: bool },
    FramedIcons { enabled: bool },
    AddWidget { id: i32 },
    WidgetContrast { id: i32, enabled: bool },
    WidgetBackground { id: i32, light: bool },
    ResizeWidget { id: i32, size: crate::widgets::Size },
    MoveWidget { id: i32, direction: i8 },
    RemoveWidget { id: i32 },
    TutorialSeen,
}
impl Change {
    pub fn app_id(&self) -> Option<&AppId> {
        match self {
            Self::Favorite { id, .. } | Self::Hide { id } | Self::Unhide { id } => Some(id),
            _ => None,
        }
    }
}
impl Preferences {
    pub fn apply(&mut self, change: Change) -> Result<(), &'static str> {
        match change {
            Change::Favorite { id, slot } => {
                if slot >= 4 || slot > self.favorites.len() {
                    return Err("Choose one of the four favorite slots");
                }
                let key = id.key();
                if let Some(old) = self.favorites.iter().position(|k| k == &key) {
                    if slot == self.favorites.len() {
                        return Err("App is already a favorite");
                    }
                    self.favorites.swap(old, slot);
                } else if slot == self.favorites.len() {
                    self.favorites.push(key.clone());
                } else {
                    self.favorites[slot] = key.clone();
                }
                self.hidden.remove(&key);
            }
            Change::MoveFavorite { from, to } => {
                if from >= self.favorites.len() || to >= self.favorites.len() {
                    return Err("Favorite is no longer available");
                }
                let key = self.favorites.remove(from);
                self.favorites.insert(to, key);
            }
            Change::RemoveFavorite { slot } => {
                if slot >= self.favorites.len() {
                    return Err("Favorite is no longer available");
                }
                self.favorites.remove(slot);
            }
            Change::Hide { id } => {
                let key = id.key();
                self.favorites.retain(|k| k != &key);
                self.hidden.insert(key);
            }
            Change::Unhide { id } => {
                self.hidden.remove(&id.key());
            }
            Change::Web { enabled } => self.web_enabled = enabled,
            Change::Provider { provider } => self.provider = provider,
            Change::ResetLearning => self.usage.clear(),
            Change::Location { enabled } => {
                self.location_enabled = enabled;
                if !enabled {
                    for usage in self.usage.values_mut() {
                        usage.areas.clear();
                    }
                }
            }
            Change::Contacts { enabled } => self.contacts_enabled = enabled,
            Change::Calendar { enabled } => self.calendar_enabled = enabled,
            Change::Media { enabled } => self.media_enabled = enabled,
            Change::Weather { enabled } => self.weather_enabled = enabled,
            Change::WeatherUnit { unit } => self.weather_unit = unit,
            Change::Wallpaper { enabled } => self.wallpaper = enabled,
            Change::FramedIcons { enabled } => self.framed_icons = enabled,
            Change::AddWidget { id } => self.add_widget(id)?,
            Change::WidgetContrast { id, enabled } => self.widget_mut(id)?.high_contrast = enabled,
            Change::WidgetBackground { id, light } => self.widget_mut(id)?.light_background = light,
            Change::ResizeWidget { id, size } => self.resize_widget(id, size)?,
            Change::MoveWidget { id, direction } => self.move_widget(id, direction)?,
            Change::RemoveWidget { id } => self.remove_widget(id)?,
            Change::TutorialSeen => self.tutorial_seen = true,
        }
        Ok(())
    }
}
