# Handwriting weights

`handwriting.bin` holds little-endian float32 parameters for the fixed network in
`ink_network.rs`. It is a model trained here from UJI Pen Characters (Version 2),
not code or parameters from another launcher. The 173,786 parameters occupy
695,144 bytes. No inference framework or network request is required at runtime.

Dataset attribution: Prat, F., Castro, M., Llorens, D., Marzal, A., and Vilar, J.
(2008), [UJI Pen Characters (Version 2)](https://doi.org/10.24432/C5FG8S),
UCI Machine Learning Repository. UCI distributes it under
[Creative Commons Attribution 4.0 International](https://creativecommons.org/licenses/by/4.0/).
These derived weights are distributed under CC BY 4.0 with that attribution.
Original recordings are not bundled in the application. Changes: select ASCII
letters, fold case into 26 classes, rasterize occupancy and four unoriented
tangent channels, augment affine transforms, and train a small convolutional
classifier. Corpus recordings were made with a stylus, not a phone finger.

The [writer split](../../docs/handwriting-split.json) reserves the official 20
test writers. Model selection uses 32 fitting and eight development writers;
final fitting uses all 40 training writers for the fixed selected epoch count.
See [reproduction and limits](../../docs/HANDWRITING.md). The source code retains
the repository's MIT OR Apache-2.0 license.

`handwriting-parity.bin` is a numeric cross-language regression fixture for four
authored polylines. `scripts/handwriting-parity.py` generates its rasters and
model logits; Rust checks every value and stroke-order/direction invariance.
Its model-derived outputs carry the same CC BY 4.0 notice above.

`handwriting-temperature.txt` holds the scalar fitted on development writers
using the fitting-only selection checkpoint. The final weights are unchanged.
[Calibration provenance](../../docs/validation/handwriting-calibration.json)
records writer lists, checkpoint identity and negative log-likelihood.

`handwriting-match-prior.txt` stores the match-tier penalty in millinats.
[Development selection](../../docs/validation/handwriting-prior-selection.json)
records the candidate scales and the authored-L regression constraint.
