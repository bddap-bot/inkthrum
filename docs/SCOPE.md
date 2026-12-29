# Scope and remaining release work

A signed [pre-release candidate](https://github.com/bddap-bot/inkthrum/releases/tag/v0.1.0-rc.7)
is published. The phone design is accepted after one bounded tablet pass and a
fresh full-set viewer. Tablet composition remains a known gap; each finding is
linked from README. Final-release validation is still in progress.

## Named cuts and limitations

- **H03 handwriting retrieval accuracy:** ship the unadapted recognizer. On 20
  held-out writers, two-letter retrieval loses 4.0 points and three-letter
  retrieval loses 1.2 versus perfect letters. Adaptation on 30 letters reached
  3.3 points at two letters and is not shipped. [Measurements](HANDWRITING.md#bounded-owner-adaptation-experiment).

- **Resume an unsaved visible widget-picker transaction after process death:**
  cut from the current candidate. The system picker can leave the launcher visible
  without saved Activity state. Killing that process loses the result recipient,
  so selection/configuration cannot resume. Restart deletes the orphan host
  binding and leaves confirmed widget preferences unchanged. Users must add the
  widget again. [Current-build reproduction](validation/widgets-visible-unsaved.json).
  Existing stopped/saved-process restore checks cover a different lifecycle state.
- **Owner handwriting adaptation:** not shipped. The fixed offline attempt missed
  the two-letter retrieval bar at 3.296 points loss, even though its initial
  coverage-limited subset passed. [Both paired tables](HANDWRITING.md#bounded-owner-adaptation-experiment).
- **Non-Latin handwriting and non-English speech/UI:** outside the current
  implementation; the bundled recognizer has 26 Latin letter classes and the
  packaged offline speech model and UI are English. The system keyboard handles
  other app labels, with pinyin aliases available for typed Han search.
- **Real-phone timing and microphone quality:** not measured. All Android evidence
  comes from owned emulators; voice inputs are synthesized or recorded fixtures.
  Software-rendered wall-clock frame timings cannot establish phone smoothness.

- **Q09 frame CPU cost:** unmeasured by an accepted method. The known-work calibration harness failed its burn-overshoot guard; a numerical result within 20% does not override its failed record. [Failure and unvalidated calculations](PERFORMANCE.md#unvalidated-aggregate-cpu-attempt). No additional timing run was made.

## Open acceptance items

| ID | Remaining work | Evidence/status |
| --- | --- | --- |
| Q11 | Obtain fresh published-APK usability approval of rc.7 or later. | [Five reviews and three repeats, all failed](reviews/candidate-usability.md); the bound of two correction rounds was reached at rc.6. rc.7 fixes the faults found in rc.6 but has had no review. One ANR in the rc.5 repeat is [open and unreproduced](https://github.com/bddap-bot/inkthrum/issues/10). |
| Q15 | Complete the reviewed evidence package with links for every item. | [Reviewed candidate demo and four screenshots](validation/published-candidate-demo.json) exist; final evidence approval awaits Q11. |

The compatibility baseline passes [352 checks on each of all four profiles](VALIDATION.md#current-compatibility-matrix),
API30 and API37.2 at phone and tablet sizes, with exact binary and test identities.
Later speech deadlines, default-home placement and large-font clock wrapping pass
[684 focused assertions across these profiles](validation/candidate-regressions.json).
The record distinguishes each tested APK and preserves short-speech variability
on the newest image; it does not claim a complete matrix rerun on the candidate. A reviewed published-candidate demo and four screenshots exist;
published-APK usability approval and final evidence approval remain open. Final release requires
all acceptance items.

The current matrix retains two unexplained intermittent observations: an API37
role-dialog tap did not settle, and one tablet handwriting replay split an H
into `ij`. Unchanged complete suite retries passed. The [failed-attempt account](VALIDATION.md#current-compatibility-matrix)
preserves both; neither is represented as a fixed application defect.
