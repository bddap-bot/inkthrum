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

The deployed model remains frozen. The later augmentation experiment below
used development writers for every numerical choice; neither fit used test
recordings for fitting, threshold selection or search-parameter tuning.

## App retrieval

The [fixed catalog](handwriting-app-catalog.txt) contains 234 real-looking app
names. Each of its apps is equally weighted for each held-out writer and each of
the four case/repetition variants: 18,720 trials. Its first three letters are
assembled from that writer's isolated recordings. This is not naturally written
continuous app-name input. There is no usage history. Rust input composition and
catalog search run unchanged; normalized labels and app identities break ties.

The [paired control measurement](validation/handwriting-paired-baseline.json)
uses the same trials and unchanged search with true letters supplied as one
zero-cost hypothesis per position. The six-row results are:

| Letters | Recognized | True letters | Loss (percentage points) |
| --- | ---: | ---: | ---: |
| One | 9,506/18,720 (50.78%) | 10,480/18,720 (55.98%) | 5.20 |
| Two | 16,692/18,720 (89.17%) | 17,840/18,720 (95.30%) | 6.13 |
| Three | 16,678/18,720 (89.09%) | 18,160/18,720 (97.01%) | 7.92 |

Every loss exceeds the three-percentage-point allowance, and recognized
three-letter retrieval is below 97%. H03 remains open. The old fixed 80%
one-letter floor was replaced because it exceeded the catalog's six-row ceiling.
The true-letter three-letter result is only slightly above the absolute floor.

For eight rows, recognized retrieval is 62.52%, 91.78% and 90.70%, versus
68.38%, 97.86% and 98.72% with true letters. This alternative does not establish
six-row acceptance. Top-six and top-eight are host rank cutoffs; native viewport
coverage remains a separate Android measurement. Scrollable membership is not
visibility. Exact trial-set, uniqueness, rank-bound and cross-writer control
invariants guard against incomplete or duplicated output. Independent counts
from prefix-group sizes agree with all six true-letter control counts.

## Stronger-augmentation experiment

A second, development-selected experiment increased affine deformation, added
smooth local raster deformation, and used cosine learning-rate decay. It used
the same licensed data and writer split. Over 200 development epochs, the first
best checkpoint was epoch 113: 765/832 top one and 819/832 top three. Final fitting
used all 40 training writers for the selected 114 epochs, preserving the
200-epoch decay schedule and seed 1731. [Selection](validation/handwriting-augmentation-selection.json)
and [fit, held-out counts and full confusion matrix](validation/handwriting-augmentation-held-out.json)
identify the exact experiment. Cached fitting features matched recomputation
exactly over all 4,160 training/development samples.

The same 20 held-out writers score **1,863/2,080 (89.57%) top one** and
**2,006/2,080 (96.44%) top three**. Both floors fail. This is a repeated benchmark
on the same official test cohort, not newly collected writers. The earlier
aggregate failure motivated the experiment; its hyperparameters and stopping
point were selected on development writers only. No further tuning followed
this candidate evaluation.

Its paired six-row retrieval on the unchanged 234-app catalog is:

| Letters | Recognized | True letters | Loss (percentage points) |
| --- | ---: | ---: | ---: |
| One | 9,491/18,720 (50.70%) | 10,480/18,720 (55.98%) | 5.28 |
| Two | 16,620/18,720 (88.78%) | 17,840/18,720 (95.30%) | 6.52 |
| Three | 16,608/18,720 (88.72%) | 18,160/18,720 (97.01%) | 8.29 |

Every paired loss exceeds three points, and three-letter retrieval is below 97%.
Before candidate inference, deployment was conditioned on passing every H03 floor.
The candidate therefore is not bundled; the deployed weights and Android behavior
remain unchanged. H03 stays unchecked. The baseline/control table above describes
the deployed model. Host rank cutoffs remain separate from native viewport evidence.

Reproduce the experimental selection with `--epochs 200 --select --elastic --cosine`,
then fit with `--epochs 114 --elastic --cosine --schedule-epochs 200`. Other
arguments are the archive/output paths in the reproduction commands below.
The evaluator must use the experimental weights to reproduce this candidate;
the default checkout evaluates the unchanged deployed model.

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
