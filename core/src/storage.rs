use crate::catalog::AppId;
use serde::{Deserialize, Serialize};
use std::{
    collections::{BTreeMap, BTreeSet},
    fs::{self, OpenOptions},
    io::{self, Read, Write},
    path::Path,
};

const SCHEMA: u32 = 1;
const MAX_BYTES: u64 = 4 * 1024 * 1024;

#[derive(Debug, Clone, Default, Serialize, Deserialize, PartialEq, Eq)]
pub struct Usage {
    pub count: u32,
    pub last_launch: u64,
    pub hours: [u32; 24],
    #[serde(default)]
    pub areas: BTreeMap<String, u32>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize, PartialEq, Eq)]
#[serde(default)]
pub struct Preferences {
    pub usage: BTreeMap<String, Usage>,
    pub hidden: BTreeSet<String>,
    pub favorites: Vec<String>,
    pub web_enabled: bool,
    pub provider: crate::preferences::Provider,
    pub tutorial_seen: bool,
    pub location_enabled: bool,
    pub contacts_enabled: bool,
    pub calendar_enabled: bool,
    pub media_enabled: bool,
    pub weather_enabled: bool,
    pub weather_unit: crate::weather::Unit,
    pub wallpaper: bool,
    pub framed_icons: bool,
    pub widgets: Vec<crate::widgets::Widget>,
}

impl Preferences {
    pub fn record_context_launch(&mut self, app: &AppId, area: Option<&crate::context::Area>) {
        if !self.location_enabled {
            return;
        }
        if let Some(area) = area {
            let areas = &mut self.usage.entry(app.key()).or_default().areas;
            if areas.contains_key(area.key()) || areas.len() < 64 {
                let count = areas.entry(area.key().to_owned()).or_default();
                *count = count.saturating_add(1);
            }
        }
    }
    pub fn record_launch(&mut self, app: &AppId, now: u64, local_hour: u8) {
        let usage = self.usage.entry(app.key()).or_default();
        usage.count = usage.count.saturating_add(1);
        usage.last_launch = now;
        let hour = &mut usage.hours[usize::from(local_hour % 24)];
        *hour = hour.saturating_add(1);
    }
}

#[derive(Serialize, Deserialize)]
struct Snapshot {
    version: u32,
    preferences: Preferences,
}

fn invalid(message: impl Into<String>) -> io::Error {
    io::Error::new(io::ErrorKind::InvalidData, message.into())
}

fn validate(preferences: &Preferences) -> io::Result<()> {
    if preferences.favorites.len() > 4
        || preferences.favorites.iter().collect::<BTreeSet<_>>().len()
            != preferences.favorites.len()
    {
        return Err(invalid("Invalid favorite preferences"));
    }
    if !preferences
        .favorites
        .iter()
        .chain(preferences.hidden.iter())
        .chain(preferences.usage.keys())
        .all(|key| AppId::valid_key(key))
    {
        return Err(invalid("Invalid saved app identity"));
    }
    if preferences.usage.values().any(|usage| {
        usage.areas.len() > 64
            || !usage
                .areas
                .keys()
                .all(|key| crate::context::Area::valid_key(key))
    }) {
        return Err(invalid("Invalid saved location areas"));
    }
    if !crate::widgets::validate(&preferences.widgets) {
        return Err(invalid("Invalid widget preferences"));
    }
    Ok(())
}

pub fn load(path: &Path) -> io::Result<Preferences> {
    let file = match fs::File::open(path) {
        Ok(file) => file,
        Err(e) if e.kind() == io::ErrorKind::NotFound => return Ok(Preferences::default()),
        Err(e) => return Err(e),
    };
    let mut data = Vec::new();
    file.take(MAX_BYTES + 1).read_to_end(&mut data)?;
    if data.len() as u64 > MAX_BYTES {
        return Err(invalid("State is too large"));
    }
    let snapshot: Snapshot = serde_json::from_slice(&data).map_err(|e| invalid(e.to_string()))?;
    if snapshot.version != SCHEMA {
        return Err(invalid("Unsupported state version"));
    }
    validate(&snapshot.preferences)?;
    Ok(snapshot.preferences)
}

/// Atomic replacement for one writer per path. Never overwrites corrupt or
/// future-version state. Stale temporary files from process death are replaced.
pub fn save(path: &Path, preferences: &Preferences) -> io::Result<()> {
    load(path)?;
    validate(preferences)?;
    let parent = path
        .parent()
        .filter(|p| !p.as_os_str().is_empty())
        .unwrap_or(Path::new("."));
    let name = path
        .file_name()
        .ok_or_else(|| invalid("Missing state filename"))?;
    let mut temp_name = name.to_os_string();
    temp_name.push(".tmp");
    let temp = parent.join(temp_name);
    let bytes = serde_json::to_vec(&Snapshot {
        version: SCHEMA,
        preferences: preferences.clone(),
    })
    .map_err(|e| invalid(e.to_string()))?;
    if bytes.len() as u64 > MAX_BYTES {
        return Err(invalid("State is too large"));
    }
    let mut options = OpenOptions::new();
    options.write(true).create(true).truncate(true);
    #[cfg(unix)]
    {
        use std::os::unix::fs::OpenOptionsExt;
        options.mode(0o600);
    }
    let mut file = options.open(&temp)?;
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        file.set_permissions(fs::Permissions::from_mode(0o600))?;
    }
    file.write_all(&bytes)?;
    file.sync_all()?;
    fs::rename(&temp, path)?;
    fs::File::open(parent)?.sync_all()?;
    Ok(())
}
