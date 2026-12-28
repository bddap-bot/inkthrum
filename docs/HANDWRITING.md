# Handwriting evaluation and limits

H03 is a **named first-release cut**. The recognizer ships unadapted; on 20
held-out writers in the broader remaining-sample comparison, two-letter retrieval
loses 4.0 points and three-letter retrieval loses 1.2 versus perfect letters.
Adaptation on 30 confirmed letters reached 3.3 points at two letters and is not
shipped. [Follow-up issue](https://github.com/bddap-bot/inkthrum/issues/7).

The following reports retain the earlier evaluation protocols. The bundled model scores **1,861/2,080 (89.47%) top one**
and **2,008/2,080 (96.54%) top three** on 20 held-out UJI2 writers. The 92%
first-choice aim is not a release gate. Retrieval must lose at most three
percentage points against true-letter input after two and three letters.
The two-letter gate still fails; the three-letter gate passes. One-letter retrieval is reported without a gate.

The classifier keeps all 26 letter probabilities. App names are scored directly
by joint negative-log probability with development-selected exact/prefix/word/substring
match priors, without enumerating or cutting a query beam. Only the top three
letters appear as correction choices. Correction locks the final position;
erase removes one position; typing replaces ink. The primary query retains typo
recovery; alternative letters require a direct catalog match. Typed-only search
retains Unicode normalization and its existing fuzzy matching.

These are isolated stylus recordings with synthetic replay timing, not natural
finger writing. Latin A–Z is case-insensitive; other alphabets require the keyboard.
A vertical stroke can be either I or lowercase L. The older UJI1 prototype corpus
is a subset of UJI2 training writers, not another independent test cohort.

## Full-alphabet retrieval and calibration

A fresh baseline reproduced the previous top-three/32-query results in the historical table below. Of the three-letter
trials visible with true input but missed by recognition, **1,482 of 1,483**
lacked a true letter in the top three; none of their true prefixes was removed
by the 32-query beam. At one letter, only 345 of 974 lost trials lacked the true
letter: 629 were ranking losses despite retaining it. The [cutoff diagnostic](validation/handwriting-cutoff-diagnosis.json)
separates these causes. Cubing aggregate top-three accuracy is suggestive but
assumes independent letter errors and is not a retrieval measurement.

Temperature **1.96478678** was fitted by minimizing negative log-likelihood over
832 samples from the eight development writers. The selection checkpoint was
trained on only the 32 fitting writers. Development negative log-likelihood fell
from 0.44472 to 0.33206. The temperature transfers to the unchanged final weights,
which were previously fitted on all 40 training writers. The [calibration record](validation/handwriting-calibration.json)
binds checkpoint, writer lists and archived training-source identities. The
metadata verifies recorded provenance consistency, not independent proof of the
historical training execution. No held-out samples selected the temperature,
match tiers or weights.

The initial full-alphabet ablation retained 100-nat match-type bonuses. It
improved three-letter retrieval but reproduced an Android regression: a confident
L ranked improbable Zebra prefixes above Clock. It was rejected. The final
match prior is **4 nats** per tier (exact 0, prefix 4, word prefix 8, substring 12;
pinyin adds 4). [Development selection](validation/handwriting-prior-selection.json)
compared 0.5/1/2/4/8/16/32-nat scales on 7,488 development trials per length,
minimizing the worst paired loss, then total loss, then scale. Scales failing the
same authored-L regression were ineligible. Eight nats initially won the
unconstrained development comparison but failed that fixture; four won among
eligible scales. The guard uses the existing authored-polyline parity fixture,
not held-out writer samples. No match prior was tuned on the following results.

Using the same 234-app catalog and 18,720 trials per length:

| Letters | Full alphabet | Paired true letters | Loss (points) |
| --- | ---: | ---: | ---: |
| One | 9,506 (50.78%) | 10,480 (55.98%) | 5.20 |
| Two | 17,019 (90.91%) | 17,840 (95.30%) | 4.39 |
| Three | 17,892 (95.58%) | 18,160 (97.01%) | 1.43 |

[Measured report](validation/handwriting-full-alphabet.json). All intended apps
remain in the ranked results, but scrollable membership is not visibility.
Top-six host ranks proxy six visible phone rows; native replay checks integration
separately. First-choice accuracy and the confusion table are unchanged.
This repeated benchmark establishes improved retrieval, not H03 completion.
Further data or adaptation work is needed for shorter queries; adaptation must
report unadapted and held-out-within-writer results separately.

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

## Previous truncated retrieval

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

Every loss exceeds the three-percentage-point allowance. H03 remained open. The old fixed 80%
one-letter floor was replaced because it exceeded the catalog's six-row ceiling.
The true-letter three-letter result was only slightly above the now-retired absolute floor.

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
**2,006/2,080 (96.44%) top three**. Both earlier letter floors failed. This is a repeated benchmark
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

Every paired loss exceeds three points.
Before candidate inference, deployment was conditioned on passing every H03 floor.
The candidate therefore is not bundled; that experiment retained the earlier weights and Android behavior. H03 stays unchecked. The historical baseline/control table describes that earlier search pipeline. Host rank cutoffs remain separate from native viewport evidence.

Reproduce the experimental selection with `--epochs 200 --select --elastic --cosine`,
then fit with `--epochs 114 --elastic --cosine --schedule-epochs 200`. Other
arguments are the archive/output paths in the reproduction commands below.
The evaluator must use the experimental weights to reproduce this candidate;
the default checkout evaluates the unchanged deployed model.

## Android replay

[Current API30 phone replay](validation/handwriting-full-alphabet-api30-phone.json) passes 124 checks
across 40 preselected recordings: one uppercase and lowercase sample per held-out
writer, cycling C/H/M/R/S/T/V/W. Native touch input appends one letter, exposes
corrections, retains the exact ordered alternatives/results on refresh, and hides
the resting writing prompt. An explicit correction works, and a tap appends no
letter. 36/40 first choices match their labels; this small eight-class subset is not
the full letter-accuracy benchmark. Result lists with enough entries show six fully
visible rows on this 720 × 1280, 320 dpi profile.

The first fixture run stopped after 37 samples when four milliseconds per raw
point, including repeated identical coordinates, produced an artificial long
press and opened an app menu. The passing fixture sends the original points in
16-point MotionEvent history batches with eight milliseconds between batches and
30 milliseconds between strokes. The source corpus has no timestamps; neither
fixture establishes natural finger-writing accuracy. Both app and test APK
hashes are verified against the installed binaries. Checkout hashes are recorded
separately and do not alone prove source-to-binary reproducibility.

The [31 current Home regression checks](validation/home-probabilistic-search-api30-phone.json) pass on the same APK and cover sequential letters with explicit I correction, erase, no-match typing, navigation, rotation and external launches. In particular, an authored L followed by I and erase again finds Clock; probability-scale match priors preserve this substring match.

## Reproduce

Use Python with NumPy 2.3.4, SciPy and CPU PyTorch 2.9.1 for fitting; the normal
Rust toolchain for inference. Download the UCI archive linked from
https://archive.ics.uci.edu/dataset/177/uji+pen+characters+version+2 . The parser
verifies its pinned SHA-256. No account or paid service is used.

```sh
python scripts/train-handwriting.py --archive uji2.zip --out selection --epochs 150 --select
python scripts/calibrate-handwriting.py --archive uji2.zip --checkpoint selection/selected.pt --selection-metadata selection/selection-metadata.json --out calibration
python scripts/select-handwriting-prior.py --calibration calibration --out prior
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

## Development-only raster pretraining experiment

A later experiment pretrained the same network on 12,824 Latin touchscreen
rasters from [CoMNIST](https://github.com/GregVial/CoMNIST/blob/3716a52d7b7571e71b347039b167ea3359d14e7e/README.md),
whose publisher licenses the dataset under CC BY-SA 4.0. Images were composited
on white, inverted, cropped, normalized to 32×32 and blurred at sigma 0.7.
They initialized only the occupancy channel; no stroke directions or writer
identities were inferred. Pretraining used 20 epochs and seed 1731, followed by
stroke fitting on the existing 32 fitting writers and selection on the same eight
development writers. The unchanged bundled model does not contain these weights.

Selected zero-based epoch 110 scored 771/832 (92.67%) first-choice letters and
817/832 (98.20%) top-three letters on development writers. Temperature 1.86691441
reduced development negative log likelihood from 0.35204 to 0.27175. With the
4-nat match prior, six-row retrieval was:

| Letters | Raster-pretrained candidate | Paired true letters | Loss (points) |
| --- | ---: | ---: | ---: |
| One | 3,912/7,488 | 4,192/7,488 | 3.7393 |
| Two | 6,994/7,488 | 7,136/7,488 | 1.8964 |
| Three | 7,256/7,488 | 7,264/7,488 | 0.1068 |

A subsequent fixed five-mixture comparison combined this checkpoint with the
original selection checkpoint. Its best eligible mixture used 75% original and
25% pretrained probabilities, with a newly fitted development temperature of
0.89482488. It retained 771/832 first choices and retrieved 3,928/7,488 one-letter
targets against the same 4,192 true-letter targets: a 3.5256-point loss.

Both candidates still missed the one-letter development allowance and were
rejected. Neither was evaluated on held-out writers or integrated into Android.
These are repeated development-set selection results, not H03 evidence or a new
independent cohort. The deployed held-out table above did not pass the former gate.
No on-device adaptation experiment has been completed; the bounded offline attempt below was rejected.

The [development experiment record](validation/handwriting-raster-development.json)
contains the source revision, writer split, calibration, candidate comparisons
and explicit rejection status.

## Bounded owner-adaptation experiment

The fixed offline experiment used 30 confirmed letters from each of the 20
held-out writers and evaluated the remaining 74 letters per writer. It fit a
26-class probability residual with ridge regularization 1 and applied strength
0.5; constants were frozen before evaluation. No further fitting followed the
results. Confirmation labels were simulated as correct; production app-choice
alignment and persistence were not implemented. The bundled recognizer is unchanged.

The initial protocol retained original case/repetition combinations only when
all three prefix recordings remained in testing. Its 7,360 triples covered just
39.32% of the original matrix, so its narrow numerical pass was rejected as
acceptance evidence:

| Letters | Unadapted | Adapted | True letters | Loss: unadapted / adapted (points) |
| --- | ---: | ---: | ---: | ---: |
| One | 3,786/7,360 (51.44%) | 3,786/7,360 (51.44%) | 4,160/7,360 (56.52%) | 5.082 / 5.082 |
| Two | 6,743/7,360 (91.62%) | 6,772/7,360 (92.01%) | 6,989/7,360 (94.96%) | 3.342 / 2.948 |
| Three | 7,036/7,360 (95.60%) | 7,004/7,360 (95.16%) | 7,105/7,360 (96.54%) | 0.938 / 1.372 |

A broader protocol kept the same confirmations and algorithm. Four replay slots
per writer cycle through every remaining recording for each letter. The complete
234-app catalog remains the ranking reference. Only app/writer combinations
requiring a letter with no remaining recording are omitted: 32 of 18,720 slots
(V for one writer and J for another). All conditions use identical trials:

| Letters | Unadapted | Adapted | True letters | Loss: unadapted / adapted (points) |
| --- | ---: | ---: | ---: | ---: |
| One | 9,449/18,688 (50.56%) | 9,467/18,688 (50.66%) | 10,448/18,688 (55.91%) | 5.346 / 5.249 |
| Two | 17,059/18,688 (91.28%) | 17,192/18,688 (91.99%) | 17,808/18,688 (95.29%) | 4.008 / 3.296 |
| Three | 17,909/18,688 (95.83%) | 17,840/18,688 (95.46%) | 18,128/18,688 (97.00%) | 1.172 / 1.541 |

The two-letter adapted loss **3.296 points fails the 3-point bar**. Even assigning
all 32 omitted slots maximally favorable paired outcomes would leave 3.120 points
of loss. The attempt stopped; adaptation is not shipped. H03 is now closed as the named first-release accuracy cut.
All 1,480 remaining letters were classified: first choice is unchanged at
1,330/1,480 (89.86%); top three falls from 1,432/1,480 (96.76%) to
1,430/1,480 (96.62%). These reused-recording trials are not independent users or
a real-phone accuracy estimate. Python adapted ranking is an offline surrogate;
no claim of runtime adaptation parity follows.

The [experiment record](validation/handwriting-owner-adaptation.json) includes
the disjoint sample IDs, both confusion matrices, counts, fixed policies and hashes.
