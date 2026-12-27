use super::{Point, Stroke};

pub(super) const SIDE: usize = 32;

pub(super) fn raster(strokes: &[Stroke]) -> Option<Vec<f32>> {
    if strokes.len() > 32 || strokes.iter().map(Vec::len).sum::<usize>() > 2048 {
        return None;
    }
    let points: Vec<_> = strokes.iter().flatten().copied().collect();
    if points.len() < 2
        || points
            .iter()
            .any(|p| !p.x.is_finite() || !p.y.is_finite() || p.x.abs() > 1e6 || p.y.abs() > 1e6)
    {
        return None;
    }
    let low = Point {
        x: points.iter().map(|p| p.x).fold(f32::INFINITY, f32::min),
        y: points.iter().map(|p| p.y).fold(f32::INFINITY, f32::min),
    };
    let width =
        f64::from(points.iter().map(|p| p.x).fold(f32::NEG_INFINITY, f32::max)) - f64::from(low.x);
    let height =
        f64::from(points.iter().map(|p| p.y).fold(f32::NEG_INFINITY, f32::max)) - f64::from(low.y);
    let extent = width.max(height);
    let length: f64 = strokes
        .iter()
        .flat_map(|s| s.windows(2))
        .map(|p| {
            (f64::from(p[1].x) - f64::from(p[0].x)).hypot(f64::from(p[1].y) - f64::from(p[0].y))
        })
        .sum();
    if extent < 12. || length < 12. {
        return None;
    }
    let mut image = vec![0.0_f32; 5 * SIDE * SIDE];
    let mut budget = 8192;
    for stroke in strokes {
        let mut points: Vec<[f64; 2]> = Vec::new();
        let mut distances = Vec::new();
        for point in stroke {
            let p = [
                (f64::from(point.x) - f64::from(low.x)) / width.max(extent * 0.25) * 27. + 2.,
                (f64::from(point.y) - f64::from(low.y)) / height.max(extent * 0.25) * 27. + 2.,
            ];
            let distance = points
                .last()
                .map_or(0., |q| (p[0] - q[0]).hypot(p[1] - q[1]));
            if points.is_empty() || distance > 0. {
                points.push(p);
                distances.push(distances.last().unwrap_or(&0.) + distance);
            }
        }
        let Some(&total) = distances.last() else {
            continue;
        };
        if points.len() == 1 {
            let [x, y] = points[0].map(|p| p.round_ties_even() as usize);
            image[4 * SIDE * SIDE + y * SIDE + x] = 1.;
            continue;
        }
        let count = ((total * 3.) as usize + 1).max(2);
        if count > budget {
            return None;
        }
        budget -= count;
        let mut sampled = Vec::with_capacity(count);
        let mut segment = 1;
        for i in 0..count {
            let target = total * i as f64 / (count - 1) as f64;
            while segment + 1 < points.len() && distances[segment] < target {
                segment += 1;
            }
            let ratio = ((target - distances[segment - 1])
                / (distances[segment] - distances[segment - 1]))
                .clamp(0., 1.);
            sampled.push(std::array::from_fn::<_, 2, _>(|axis| {
                points[segment - 1][axis]
                    + ratio * (points[segment][axis] - points[segment - 1][axis])
            }));
        }
        for (i, point) in sampled.iter().enumerate() {
            let a = sampled[i.saturating_sub(3)];
            let b = sampled[(i + 3).min(count - 1)];
            let angle = (b[1] - a[1])
                .atan2(b[0] - a[0])
                .rem_euclid(std::f64::consts::PI)
                / std::f64::consts::PI
                * 4.;
            let bin = angle as usize % 4;
            let ratio = (angle - angle.floor()) as f32;
            let [x, y] = point.map(|p| p.round_ties_even() as usize);
            let pixel = y * SIDE + x;
            image[bin * SIDE * SIDE + pixel] = image[bin * SIDE * SIDE + pixel].max(1. - ratio);
            image[((bin + 1) % 4) * SIDE * SIDE + pixel] =
                image[((bin + 1) % 4) * SIDE * SIDE + pixel].max(ratio);
            image[4 * SIDE * SIDE + pixel] = 1.;
        }
    }
    Some(blur(&image))
}

fn blur(image: &[f32]) -> Vec<f32> {
    let mut kernel: Vec<f64> = (-3..=3)
        .map(|i| (-0.5 * (i as f64 / 0.7).powi(2)).exp())
        .collect();
    let total: f64 = kernel.iter().sum();
    kernel.iter_mut().for_each(|v| *v /= total);
    let reflect = |p: isize| {
        if p < 0 {
            (-p - 1) as usize
        } else if p >= SIDE as isize {
            (2 * SIDE as isize - p - 1) as usize
        } else {
            p as usize
        }
    };
    let mut vertical = vec![0.; image.len()];
    let mut output = vec![0.; image.len()];
    for c in 0..5 {
        for y in 0..SIDE {
            for x in 0..SIDE {
                vertical[c * SIDE * SIDE + y * SIDE + x] = kernel
                    .iter()
                    .enumerate()
                    .map(|(i, w)| {
                        *w * f64::from(
                            image
                                [c * SIDE * SIDE + reflect(y as isize + i as isize - 3) * SIDE + x],
                        )
                    })
                    .sum::<f64>() as f32;
            }
        }
    }
    for c in 0..5 {
        for y in 0..SIDE {
            for x in 0..SIDE {
                output[c * SIDE * SIDE + y * SIDE + x] = kernel
                    .iter()
                    .enumerate()
                    .map(|(i, w)| {
                        *w * f64::from(
                            vertical
                                [c * SIDE * SIDE + y * SIDE + reflect(x as isize + i as isize - 3)],
                        )
                    })
                    .sum::<f64>() as f32;
            }
        }
    }
    output
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn stroke_and_raster_work_limits_are_independent_of_point_limit() {
        let line = vec![Point { x: 20., y: 20. }, Point { x: 20., y: 180. }];
        assert!(raster(&vec![line; 33]).is_none());
        let zigzag: Vec<_> = (0..2048)
            .map(|i| Point {
                x: if i % 2 == 0 { 0. } else { 100. },
                y: if i % 2 == 0 { 0. } else { 100. },
            })
            .collect();
        assert!(raster(&[zigzag]).is_none());
    }
}
