use std::sync::OnceLock;

pub(super) fn weights() -> &'static [f32] {
    static WEIGHTS: OnceLock<Vec<f32>> = OnceLock::new();
    WEIGHTS.get_or_init(|| {
        include_bytes!("../data/handwriting.bin")
            .chunks_exact(4)
            .map(|b| f32::from_le_bytes(b.try_into().expect("four-byte weight")))
            .collect()
    })
}

pub(super) fn infer(image: &[f32], weights: &[f32]) -> Vec<f32> {
    let mut network = Network { weights, offset: 0 };
    let first = network.conv_pool(image, 32, 5, 24);
    let second = network.conv_pool(&first, 16, 24, 48);
    let third = network.conv_pool(&second, 8, 48, 64);
    let hidden = network.dense(&third, 128, true);
    let output = network.dense(&hidden, 26, false);
    debug_assert_eq!(network.offset, weights.len());
    output
}

struct Network<'a> {
    weights: &'a [f32],
    offset: usize,
}
impl Network<'_> {
    fn take(&mut self, count: usize) -> &[f32] {
        let start = self.offset;
        self.offset += count;
        &self.weights[start..self.offset]
    }
    fn conv_pool(
        &mut self,
        input: &[f32],
        side: usize,
        channels: usize,
        outputs: usize,
    ) -> Vec<f32> {
        let start = self.offset;
        self.offset += outputs * channels * 9 + outputs;
        let weights = &self.weights[start..self.offset - outputs];
        let biases = &self.weights[self.offset - outputs..self.offset];
        let next = side / 2;
        let mut pooled = vec![0.0_f32; outputs * next * next];
        for (channel, &bias) in biases.iter().enumerate() {
            for y in 0..side {
                for x in 0..side {
                    let mut sum = bias;
                    for c in 0..channels {
                        for ky in 0..3 {
                            for kx in 0..3 {
                                let yy = y as isize + ky as isize - 1;
                                let xx = x as isize + kx as isize - 1;
                                if yy >= 0 && yy < side as isize && xx >= 0 && xx < side as isize {
                                    sum += input
                                        [c * side * side + yy as usize * side + xx as usize]
                                        * weights[((channel * channels + c) * 3 + ky) * 3 + kx];
                                }
                            }
                        }
                    }
                    let pixel = channel * next * next + (y / 2) * next + x / 2;
                    pooled[pixel] = pooled[pixel].max(sum);
                }
            }
        }
        pooled
    }
    fn dense(&mut self, input: &[f32], outputs: usize, relu: bool) -> Vec<f32> {
        let start = self.offset;
        self.offset += outputs * input.len();
        let bias = self.take(outputs).to_vec();
        self.weights[start..start + outputs * input.len()]
            .chunks_exact(input.len())
            .zip(bias)
            .map(|(row, bias)| {
                let sum = row.iter().zip(input).fold(bias, |sum, (w, x)| sum + w * x);
                if relu {
                    sum.max(0.)
                } else {
                    sum
                }
            })
            .collect()
    }
}
