# Handwriting evaluation and limits

H03 remains **open**. The bundled model scores **1,861/2,080 (89.47%) top one**
and **2,008/2,080 (96.54%) top three** on the official 20 held-out UJI2 writers.
Both required letter floors, 92% and 98%, fail. These writers contributed no
fitting or model-selection samples. The [machine-readable results](validation/handwriting-held-out.json)
include the complete 26-by-26 confusion matrix.

The previous geometric prototype's 428/1,144 first-choice baseline used UJI
version 1. That corpus is a subset of version 2's training writers; it is not an
additional independent test set, and these two scores are not a paired comparison.
This evaluation uses stylus recordings, with synthetic replay timing, not natural
finger writing on a phone. Latin A–Z is case-insensitive; other alphabets require
the keyboard. A vertical stroke can be either I or lowercase L. Corrections are
visible, and search keeps up to three hypotheses per letter in a 32-query beam.
Typing replaces them; correction locks the last letter; erase removes one position.
Normal catalog/resume refresh preserves the existing hypotheses.

## Split, selection and fitting

[Exact writer IDs and counts](handwriting-split.json) separate 3,328 fitting
samples from 832 development samples, then reserve 2,080 official test samples.
Every fifth lexically sorted official training writer is a development writer.
All four case/repetition samples per ASCII letter stay with their writer.
The corpus contains 60 writers, not 60 independent repetitions of one writer.
[Dataset attribution and the CC BY 4.0 licence](../core/data/README.md) apply to
these derived weights; original recordings are downloaded separately.

Development-only probes used raster SVMs (best 83.65% top one), dense networks
(best 80.53%), and two compact convolutional architectures (best 90.26% and
91.59%). The selected network takes a 32-by-32 raster with occupancy and four
unoriented tangent channels. It has three convolution/pooling stages and two
dense layers. The final architecture, seed and epoch count were fixed before
opening test predictions. [Selection](validation/handwriting-model-selection.json)
chose zero-based epoch 106 of 150: 762/832 top one and 816/832 top three.
Final fitting uses all 40 official training writers for 107 epochs with seed
1731. The [fit record](validation/handwriting-model-fit.json) names versions and
the final weight digest. The 695,144-byte model evaluates directly in Rust;
training dependencies are not packaged in the APK.

The model is frozen for this evaluation. Test failures do not trigger fitting,
threshold or search-parameter changes against those test recordings.

## App retrieval

The [fixed catalog](handwriting-app-catalog.txt) contains 234 real-looking app
names. Each of its apps is equally weighted for each held-out writer and each of
the four case/repetition variants: 18,720 trials. Its first three letters are
assembled from that writer's isolated recordings. This is not naturally written
continuous app-name input. There is no usage history. Rust input composition and
catalog search run unchanged; normalized labels and app identities break ties.

| Input | In the scrollable results | In the first six rows | In the first eight rows |
| --- | ---: | ---: | ---: |
| One letter | 18,433/18,720 (98.47%) | 9,506/18,720 (50.78%) | 11,703/18,720 (62.52%) |
| Three letters | 17,216/18,720 (91.97%) | 16,678/18,720 (89.09%) | 16,979/18,720 (90.70%) |

The top-six and top-eight columns are host rank cutoffs, not native visibility
certification. Membership in a scrollable list does not prove visibility.
Neither cutoff meets the required 80% after one letter and 97% after three.
Even perfect first-letter recognition has a top-six ceiling of 131/234 (55.98%)
and a top-eight ceiling of 160/234 (68.38%) for this equally weighted catalog:
all apps with the same initial receive identical rows. This exposes a conflict
between one-letter ambiguity, the visible-row budget and the specified floor;
it does not change the floor or close H03.

## Android replay

[API30 phone replay](validation/handwriting-api30-phone.json) passes 124 checks
across 40 preselected recordings: one uppercase and lowercase sample per held-out
writer, cycling C/H/M/R/S/T/V/W. Native touch input appends one letter, exposes
corrections, retains the exact ordered alternatives/results on refresh, and hides
the resting writing prompt. An explicit correction works, and a tap appends no
letter. 36/40 first choices match their labels; this small eight-class subset is not
the letter-floor benchmark. Result lists with enough entries show six fully
visible rows on this 720 × 1280, 320 dpi profile.

The first fixture run stopped after 37 samples when four milliseconds per raw
point, including repeated identical coordinates, produced an artificial long
press and opened an app menu. The passing fixture sends the original points in
16-point MotionEvent history batches with eight milliseconds between batches and
30 milliseconds between strokes. The source corpus has no timestamps; neither
fixture establishes natural finger-writing accuracy. Both app and test APK
hashes are verified against the installed binaries. Checkout hashes are recorded
separately and do not alone prove source-to-binary reproducibility.

All [31 Home regression checks](validation/home-trained-ink-api30-phone.json) pass on the same APK, including sequential letters with explicit I correction, erase, no-match typing, navigation, rotation and external launches.

## Reproduce

Use Python with NumPy 2.3.4, SciPy and CPU PyTorch 2.9.1 for fitting; the normal
Rust toolchain for inference. Download the UCI archive linked from
https://archive.ics.uci.edu/dataset/177/uji+pen+characters+version+2 . The parser
verifies its pinned SHA-256. No account or paid service is used.

```sh
python scripts/train-handwriting.py --archive uji2.zip --out selection --epochs 150 --select
python scripts/train-handwriting.py --archive uji2.zip --out fitted --epochs 107
# Compare fitted/weights.bin with the committed digest before replacing a model.
python scripts/measure-handwriting-v2.py --archive uji2.zip --out evaluation --retrieval
```

The evaluator invokes the committed Rust model, not `fitted/model.pt`. It writes
samples, individual predictions, retrieval ranks and aggregate results. The
selection script uses only training/development features. Training reproducibility
can depend on numerical library versions; the weight digest identifies the
binary actually evaluated. A 104-sample development check verified identical
Python/Rust top-three rankings after fixing loss of tiny alternative probabilities.

## First-choice confusion table

Each row contains 80 held-out samples; error entries name predicted classes.
| Expected | Correct / 80 | Wrong first choices (predicted: count) |
| --- | ---: | --- |
| A | 79 | G: 1 |
| B | 76 | V: 3, F: 1 |
| C | 78 | E: 2 |
| D | 76 | B: 2, J: 1, U: 1 |
| E | 75 | L: 3, F: 2 |
| F | 76 | S: 3, G: 1 |
| G | 73 | S: 2, A: 2, H: 1, Z: 1, Q: 1 |
| H | 70 | U: 4, Y: 2, A: 2, F: 1, L: 1 |
| I | 65 | L: 4, J: 3, G: 2, S: 2, F: 1, Y: 1, O: 1, T: 1 |
| J | 64 | D: 5, F: 3, S: 3, Z: 2, U: 1, I: 1, Y: 1 |
| K | 70 | H: 5, N: 2, B: 1, X: 1, R: 1 |
| L | 67 | D: 5, E: 4, I: 2, C: 1, K: 1 |
| M | 72 | N: 5, U: 2, W: 1 |
| N | 64 | R: 3, M: 3, U: 3, W: 3, H: 2, V: 1, A: 1 |
| O | 78 | V: 1, G: 1 |
| P | 68 | R: 3, V: 3, F: 2, M: 2, L: 1, G: 1 |
| Q | 69 | G: 6, Z: 2, L: 1, O: 1, A: 1 |
| R | 71 | A: 2, B: 2, L: 1, Y: 1, T: 1, H: 1, Z: 1 |
| S | 71 | G: 5, J: 2, F: 1, V: 1 |
| T | 70 | I: 2, R: 2, C: 1, G: 1, B: 1, V: 1, H: 1, Z: 1 |
| U | 70 | N: 3, A: 2, W: 2, K: 1, J: 1, V: 1 |
| V | 74 | U: 4, R: 1, Y: 1 |
| W | 76 | V: 2, U: 1, A: 1 |
| X | 66 | I: 4, R: 2, K: 2, F: 2, A: 1, B: 1, J: 1, Y: 1 |
| Y | 71 | G: 3, F: 2, U: 2, I: 1, X: 1 |
| Z | 72 | E: 2, T: 1, D: 1, G: 1, Y: 1, O: 1, J: 1 |
