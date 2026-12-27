use crate::context::Fix;
use serde::{Deserialize, Serialize};

pub const CONSENT: &str = "Optional weather from Open-Meteo's free service for personal, non-commercial use. Enable and each tap on Refresh send latitude and longitude rounded to 0.1°, plus your IP address and normal HTTPS metadata, to api.open-meteo.com. No key or account. Requests start only from these actions while Home is visible; there is no automatic or background refresh. Coordinates and weather are not saved. Disable prevents new requests and discards pending results; a request already started may still transmit while cancellation takes effect. Weather data: Open-Meteo, CC BY 4.0.";

#[derive(Debug, Clone, Copy, Default, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "snake_case")]
pub enum Unit {
    #[default]
    Celsius,
    Fahrenheit,
}
#[derive(Debug, Clone, Copy, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Failure {
    Offline,
    Transport,
}
#[derive(Debug, Clone, Serialize)]
pub struct Fetch {
    pub token: u64,
    pub url: String,
}
struct Reading {
    celsius: f64,
    code: u8,
    time: u64,
}

#[derive(Clone, Copy)]
enum Problem {
    Disabled,
    Permission,
    Offline,
    Location,
    Response,
    Transport,
    Interrupted,
}
impl Problem {
    fn text(self) -> &'static str {
        match self {
            Self::Disabled => "Weather unavailable · enable in settings",
            Self::Permission => "Weather unavailable · location permission needed",
            Self::Offline => "Weather unavailable · offline",
            Self::Location => {
                "Weather unavailable · no recent location; enable device location and retry"
            }
            Self::Response => "Weather unavailable · invalid or stale service response",
            Self::Transport => "Weather unavailable · service could not be reached; tap to retry",
            Self::Interrupted => "Weather unavailable · tap to refresh",
        }
    }
}
#[derive(Default)]
pub struct Weather {
    sequence: u64,
    network_sequence: u64,
    network_watch: Option<u64>,
    pending: Option<u64>,
    reading: Option<Reading>,
    problem: Option<Problem>,
}
#[derive(Serialize)]
pub struct View {
    pub text: String,
    pub loading: bool,
    pub enabled: bool,
}

impl Weather {
    pub fn watch_network(&mut self) -> Result<u64, &'static str> {
        self.network_sequence = self
            .network_sequence
            .checked_add(1)
            .ok_or("Network callback sequence exhausted")?;
        self.network_watch = Some(self.network_sequence);
        Ok(self.network_sequence)
    }
    pub fn stop_network_watch(&mut self) {
        self.network_watch = None;
    }
    pub fn network_changed(
        &mut self,
        token: u64,
        enabled: bool,
        permission: bool,
        online: bool,
    ) -> Option<bool> {
        if self.network_watch != Some(token) {
            return None;
        }
        self.synchronize(enabled, permission, online);
        Some(!enabled || !permission || !online)
    }
    pub fn cancel(&mut self) {
        if self.pending.take().is_some() {
            self.problem = Some(Problem::Interrupted);
        }
    }
    pub fn synchronize(&mut self, enabled: bool, permission: bool, online: bool) {
        let problem = if !enabled {
            Some(Problem::Disabled)
        } else if !permission {
            Some(Problem::Permission)
        } else if !online {
            Some(Problem::Offline)
        } else {
            None
        };
        if let Some(problem) = problem {
            self.cancel();
            self.reading = None;
            self.problem = Some(problem);
        } else if matches!(
            self.problem,
            Some(Problem::Disabled | Problem::Permission | Problem::Offline)
        ) {
            self.problem = None;
        }
    }
    pub fn refresh(
        &mut self,
        enabled: bool,
        permission: bool,
        online: bool,
        fix: Option<Fix>,
        now: u64,
    ) -> Option<Fetch> {
        self.synchronize(enabled, permission, online);
        if !enabled || !permission || !online || self.pending.is_some() {
            return None;
        }
        let Some(fix) = fix.filter(|fix| fix.area(now).is_some()) else {
            self.reading = None;
            self.problem = Some(Problem::Location);
            return None;
        };
        self.sequence = self.sequence.wrapping_add(1);
        self.pending = Some(self.sequence);
        self.problem = None;
        Some(Fetch{token:self.sequence,url:format!("https://api.open-meteo.com/v1/forecast?latitude={:.1}&longitude={:.1}&current=temperature_2m,weather_code&temperature_unit=celsius&timeformat=unixtime",(fix.latitude*10.).round()/10.,(fix.longitude*10.).round()/10.)})
    }
    pub fn location_needed(&self) -> bool {
        matches!(self.problem, Some(Problem::Location))
    }
    pub fn finish(&mut self, token: u64, response: Result<&str, Failure>, now: u64) {
        if self.pending != Some(token) {
            return;
        }
        self.pending = None;
        match response {
            Ok(body) => match parse(body, now) {
                Some(reading) => {
                    self.reading = Some(reading);
                    self.problem = None;
                }
                None => {
                    self.reading = None;
                    self.problem = Some(Problem::Response);
                }
            },
            Err(failure) => {
                self.reading = None;
                self.problem = Some(match failure {
                    Failure::Offline => Problem::Offline,
                    Failure::Transport => Problem::Transport,
                });
            }
        }
    }
    pub fn view(&self, enabled: bool, unit: Unit, now: u64) -> View {
        let text = if !enabled {
            "Weather unavailable · enable in settings".to_owned()
        } else if self.pending.is_some() {
            "Refreshing weather · Open-Meteo".into()
        } else if let Some(problem) = self.problem {
            problem.text().into()
        } else if let Some(reading) = self.reading.as_ref().filter(|r| fresh(r.time, now)) {
            let (temperature, suffix) = match unit {
                Unit::Celsius => (reading.celsius, "°C"),
                Unit::Fahrenheit => (reading.celsius * 1.8 + 32., "°F"),
            };
            format!(
                "{temperature:.0}{suffix} · {} · Open-Meteo",
                condition(reading.code)
            )
        } else {
            "Weather unavailable · tap to refresh".into()
        };
        View {
            text,
            loading: enabled && self.pending.is_some(),
            enabled,
        }
    }
}
fn fresh(time: u64, now: u64) -> bool {
    time <= now.saturating_add(900) && now.saturating_sub(time) <= 3600
}
fn parse(body: &str, now: u64) -> Option<Reading> {
    if body.len() > 65536 {
        return None;
    }
    let value: serde_json::Value = serde_json::from_str(body).ok()?;
    if value["current_units"]["temperature_2m"].as_str()? != "°C" {
        return None;
    }
    let current = &value["current"];
    let celsius = current["temperature_2m"].as_f64()?;
    let code = u8::try_from(current["weather_code"].as_u64()?).ok()?;
    let time = current["time"].as_u64()?;
    if !celsius.is_finite()
        || !(-100.0..=70.0).contains(&celsius)
        || !fresh(time, now)
        || condition(code) == "Unknown"
    {
        return None;
    }
    Some(Reading {
        celsius,
        code,
        time,
    })
}
fn condition(code: u8) -> &'static str {
    match code {
        0 => "Clear",
        1 | 2 => "Partly cloudy",
        3 => "Cloudy",
        45 | 48 => "Fog",
        51 | 53 | 55 | 56 | 57 => "Drizzle",
        61 | 63 | 65 | 66 | 67 | 80 | 81 | 82 => "Rain",
        71 | 73 | 75 | 77 | 85 | 86 => "Snow",
        95 | 96 | 99 => "Thunderstorms",
        _ => "Unknown",
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    fn fix() -> Fix {
        Fix {
            latitude: 10.1234,
            longitude: 20.5678,
            accuracy: 10.,
            time: 1000,
        }
    }
    fn body() -> String {
        serde_json::json!({"current_units":{"temperature_2m":"°C"},"current":{"temperature_2m":20.,"weather_code":0,"time":1000}}).to_string()
    }
    #[test]
    fn only_the_current_network_watch_can_cancel_or_clear_weather() {
        let mut weather = Weather::default();
        let old = weather.watch_network().unwrap();
        weather.stop_network_watch();
        assert_eq!(weather.network_changed(old, true, true, false), None);
        let current = weather.watch_network().unwrap();
        let fetch = weather
            .refresh(true, true, true, Some(fix()), 1000)
            .unwrap();
        assert_eq!(weather.network_changed(old, true, true, false), None);
        assert!(weather.view(true, Unit::Celsius, 1000).loading);
        weather.finish(fetch.token, Ok(&body()), 1000);
        assert_eq!(weather.network_changed(old, true, true, false), None);
        assert!(weather
            .view(true, Unit::Celsius, 1000)
            .text
            .contains("20°C"));
        assert_eq!(
            weather.network_changed(current, true, true, false),
            Some(true)
        );
        assert!(weather
            .view(true, Unit::Celsius, 1000)
            .text
            .contains("offline"));
        assert_eq!(
            weather.network_changed(current, true, true, true),
            Some(false)
        );
        assert!(!weather
            .view(true, Unit::Celsius, 1000)
            .text
            .contains("20°C"));
        weather.stop_network_watch();
        assert_eq!(weather.network_changed(current, true, true, false), None);
        weather.network_sequence = u64::MAX;
        assert!(weather.watch_network().is_err());
    }
    #[test]
    fn consent_permission_network_and_fresh_location_are_all_required() {
        let mut weather = Weather::default();
        for (enabled, permission, online) in [
            (false, true, true),
            (true, false, true),
            (true, true, false),
        ] {
            assert!(weather
                .refresh(enabled, permission, online, Some(fix()), 1000)
                .is_none());
            assert!(weather
                .view(enabled, Unit::Celsius, 1000)
                .text
                .contains("unavailable"));
        }
        assert!(weather.refresh(true, true, true, None, 1000).is_none());
        assert!(weather
            .refresh(true, true, true, Some(fix()), 5000)
            .is_none());
        let fetch = weather
            .refresh(true, true, true, Some(fix()), 1000)
            .unwrap();
        assert_eq!(fetch.url, "https://api.open-meteo.com/v1/forecast?latitude=10.1&longitude=20.6&current=temperature_2m,weather_code&temperature_unit=celsius&timeformat=unixtime");
        assert!(!fetch.url.contains("1234"));
        assert!(weather
            .refresh(true, true, true, Some(fix()), 1000)
            .is_none());
    }
    #[test]
    fn unit_conversion_is_local_and_old_or_disabled_requests_cannot_publish() {
        let mut weather = Weather::default();
        let first = weather
            .refresh(true, true, true, Some(fix()), 1000)
            .unwrap();
        weather.synchronize(false, true, true);
        weather.finish(first.token, Ok(&body()), 1000);
        assert!(weather
            .view(false, Unit::Celsius, 1000)
            .text
            .contains("unavailable"));
        weather.synchronize(true, true, true);
        assert!(weather
            .view(true, Unit::Celsius, 1000)
            .text
            .contains("unavailable"));
        let second = weather
            .refresh(true, true, true, Some(fix()), 1000)
            .unwrap();
        weather.finish(first.token, Ok(&body()), 1000);
        assert!(weather.view(true, Unit::Celsius, 1000).loading);
        weather.finish(second.token, Ok(&body()), 1000);
        assert_eq!(
            weather.view(true, Unit::Celsius, 1000).text,
            "20°C · Clear · Open-Meteo"
        );
        assert_eq!(
            weather.view(true, Unit::Fahrenheit, 1000).text,
            "68°F · Clear · Open-Meteo"
        );
        assert!(weather
            .view(true, Unit::Celsius, 5000)
            .text
            .contains("unavailable"));
        weather.synchronize(true, true, false);
        assert!(weather
            .view(true, Unit::Celsius, 1000)
            .text
            .contains("offline"));
    }
    #[test]
    fn malformed_bounded_and_stale_responses_fail_clearly() {
        let mut weather = Weather::default();
        for (body, now) in [
            ("{}".into(), 1000),
            (format!("{}{}", body(), " ".repeat(65537)), 1000),
            (body().replace("1000", "1901"), 1000),
            (
                body().replace("weather_code\":0", "weather_code\":999"),
                1000,
            ),
            (body().replace("20.0", "999.0"), 1000),
            (body(), 5000),
            (body().replace("°C", "°F"), 1000),
        ] {
            let request = weather
                .refresh(true, true, true, Some(Fix { time: now, ..fix() }), now)
                .unwrap();
            weather.finish(request.token, Ok(&body), now);
            assert!(weather
                .view(true, Unit::Celsius, now)
                .text
                .contains("invalid or stale"));
        }
        let request = weather
            .refresh(true, true, true, Some(fix()), 1000)
            .unwrap();
        weather.finish(request.token, Err(Failure::Transport), 1000);
        assert!(weather
            .view(true, Unit::Celsius, 1000)
            .text
            .contains("could not be reached"));
    }
}
