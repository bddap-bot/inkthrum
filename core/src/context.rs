use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, Deserialize)]
pub struct Fix {
    pub latitude: f64,
    pub longitude: f64,
    pub accuracy: f64,
    pub time: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct Area(String);

impl Fix {
    pub fn area(self, now: u64) -> Option<Area> {
        if !self.latitude.is_finite()
            || !self.longitude.is_finite()
            || !self.accuracy.is_finite()
            || !(-90.0..=90.0).contains(&self.latitude)
            || !(-180.0..=180.0).contains(&self.longitude)
            || !(0.0..=5000.0).contains(&self.accuracy)
            || self.time > now
            || now - self.time > 900
        {
            return None;
        }
        Some(Area(format!(
            "{}:{}",
            (self.latitude * 20.0).floor() as i32,
            (self.longitude * 20.0).floor() as i32
        )))
    }
}
impl Area {
    pub fn key(&self) -> &str {
        &self.0
    }
}
