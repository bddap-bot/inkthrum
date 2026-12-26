//! Original geometric letter templates. This is a recognizer prototype, not a
//! claim of production handwriting accuracy. No third-party handwriting data.
use serde::{Deserialize, Serialize};

const SAMPLES: usize = 64;
const MAX_POINTS: usize = 2048;

#[derive(Debug, Clone, Copy, Serialize, Deserialize)]
pub struct Point {
    pub x: f32,
    pub y: f32,
}

pub type Stroke = Vec<Point>;

#[derive(Debug, Clone, PartialEq)]
pub struct Candidate {
    pub letter: char,
    pub error: f32,
}

pub struct Recognizer {
    templates: Vec<(char, Vec<Point>)>,
}

impl Default for Recognizer {
    fn default() -> Self {
        Self {
            templates: geometry()
                .into_iter()
                .filter_map(|(letter, strokes)| normalize(&strokes).map(|points| (letter, points)))
                .collect(),
        }
    }
}

impl Recognizer {
    /// Returns alternatives, never an automatic launch. Empty means invalid ink
    /// or insufficient resemblance. Coordinates should be in density-independent
    /// pixels so a tap-size filter has the same physical meaning on every screen.
    pub fn recognize(&self, strokes: &[Stroke]) -> Vec<Candidate> {
        let Some(points) = normalize(strokes) else {
            return Vec::new();
        };
        let mut candidates: Vec<_> = self
            .templates
            .iter()
            .map(|(letter, template)| Candidate {
                letter: *letter,
                error: (cloud(&points, template) + cloud(template, &points)) / 2.0,
            })
            .filter(|c| c.error < 0.10)
            .collect();
        candidates.sort_by(|a, b| a.error.total_cmp(&b.error).then(a.letter.cmp(&b.letter)));
        candidates.truncate(3);
        candidates
    }
}

fn squared(a: Point, b: Point) -> f32 {
    (a.x - b.x).powi(2) + (a.y - b.y).powi(2)
}

fn cloud(a: &[Point], b: &[Point]) -> f32 {
    a.iter()
        .map(|p| {
            b.iter()
                .map(|q| squared(*p, *q))
                .fold(f32::INFINITY, f32::min)
                .sqrt()
        })
        .sum::<f32>()
        / a.len() as f32
}

fn normalize(strokes: &[Stroke]) -> Option<Vec<Point>> {
    if strokes.len() > 32 || strokes.iter().map(Vec::len).sum::<usize>() > MAX_POINTS {
        return None;
    }
    let points: Vec<_> = strokes.iter().flatten().copied().collect();
    if points.len() < 2
        || points
            .iter()
            .any(|p| !p.x.is_finite() || !p.y.is_finite() || p.x.abs() > 1.0e6 || p.y.abs() > 1.0e6)
    {
        return None;
    }
    let min_x = points.iter().map(|p| p.x).fold(f32::INFINITY, f32::min);
    let min_y = points.iter().map(|p| p.y).fold(f32::INFINITY, f32::min);
    let max_x = points.iter().map(|p| p.x).fold(f32::NEG_INFINITY, f32::max);
    let max_y = points.iter().map(|p| p.y).fold(f32::NEG_INFINITY, f32::max);
    let width = max_x - min_x;
    let height = max_y - min_y;
    if width.max(height) < 12.0 {
        return None;
    }
    // Preserve small transverse jitter for nearly one-dimensional glyphs.
    // Stretching a one-pixel wobble to full width would turn I into a diagonal.
    let x_scale = if width < height * 0.15 { height } else { width }.max(1.0);
    let y_scale = if height < width * 0.15 { width } else { height }.max(1.0);
    let segments: Vec<_> = strokes
        .iter()
        .flat_map(|s| s.windows(2))
        .filter_map(|pair| {
            let length = squared(pair[0], pair[1]).sqrt();
            (length > 0.0).then_some((pair[0], pair[1], length))
        })
        .collect();
    let total: f32 = segments.iter().map(|s| s.2).sum();
    if total < 12.0 {
        return None;
    }
    let mut output = Vec::with_capacity(SAMPLES);
    let mut segment = 0;
    let mut start = 0.0;
    for i in 0..SAMPLES {
        let target = total * i as f32 / (SAMPLES - 1) as f32;
        while segment + 1 < segments.len() && start + segments[segment].2 < target {
            start += segments[segment].2;
            segment += 1;
        }
        let (a, b, length) = segments[segment];
        let ratio = ((target - start) / length).clamp(0.0, 1.0);
        output.push(Point {
            x: (a.x + (b.x - a.x) * ratio - min_x) / x_scale,
            y: (a.y + (b.y - a.y) * ratio - min_y) / y_scale,
        });
    }
    Some(output)
}

fn geometry() -> Vec<(char, Vec<Stroke>)> {
    // Coordinates were authored here as simple block-letter polylines.
    const SHAPES: &[(char, &str)] = &[
        ('A', "0,100 50,0 100,100;25,55 75,55"),
        (
            'B',
            "0,100 0,0 60,0 90,20 90,35 60,50 0,50;60,50 95,65 95,85 65,100 0,100",
        ),
        ('C', "100,15 70,0 30,0 0,30 0,70 30,100 70,100 100,85"),
        ('D', "0,100 0,0 50,0 90,25 100,50 90,75 50,100 0,100"),
        ('E', "100,0 0,0 0,100 100,100;0,50 75,50"),
        ('F', "100,0 0,0 0,100;0,50 75,50"),
        (
            'G',
            "100,15 70,0 30,0 0,30 0,70 30,100 70,100 100,80 100,55 60,55",
        ),
        ('H', "0,0 0,100;100,0 100,100;0,50 100,50"),
        ('I', "50,0 50,100"),
        ('J', "100,0 100,75 75,100 30,100 0,75"),
        ('K', "0,0 0,100;100,0 0,50 100,100"),
        ('L', "0,0 0,100 100,100"),
        ('M', "0,100 0,0 50,60 100,0 100,100"),
        ('N', "0,100 0,0 100,100 100,0"),
        (
            'O',
            "50,0 15,10 0,40 0,60 15,90 50,100 85,90 100,60 100,40 85,10 50,0",
        ),
        ('P', "0,100 0,0 70,0 100,20 100,35 70,55 0,55"),
        (
            'Q',
            "50,0 15,10 0,40 0,60 15,90 50,100 85,90 100,60 100,40 85,10 50,0;60,70 110,110",
        ),
        ('R', "0,100 0,0 70,0 100,20 100,35 70,55 0,55;50,55 100,100"),
        (
            'S',
            "100,10 70,0 25,0 0,25 15,45 80,60 100,80 75,100 25,100 0,90",
        ),
        ('T', "0,0 100,0;50,0 50,100"),
        ('U', "0,0 0,75 25,100 75,100 100,75 100,0"),
        ('V', "0,0 50,100 100,0"),
        ('W', "0,0 20,100 50,40 80,100 100,0"),
        ('X', "0,0 100,100;100,0 0,100"),
        ('Y', "0,0 50,50 100,0;50,50 50,100"),
        ('Z', "0,0 100,0 0,100 100,100"),
    ];
    SHAPES
        .iter()
        .map(|(letter, shape)| {
            let strokes = shape
                .split(';')
                .map(|s| {
                    s.split_whitespace()
                        .filter_map(|pair| {
                            let (x, y) = pair.split_once(',')?;
                            Some(Point {
                                x: x.parse().ok()?,
                                y: y.parse().ok()?,
                            })
                        })
                        .collect()
                })
                .collect();
            (*letter, strokes)
        })
        .collect()
}
