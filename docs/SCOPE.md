# Scope and known limits

The phone design was accepted after one bounded tablet pass and a fresh viewer. [Tablet findings and real-device limits](../README.md#known-gaps) remain.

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

## Release evidence

The [independent review](reviews/candidate-usability.md) records both faults,
their failing checks and the repairs. The [demo review](reviews/published-demo.md)
covers the signed candidate. See the [compatibility results and retries](VALIDATION.md#release-matrix)
and [all 45 decisions and proof links](FEATURES.md).
