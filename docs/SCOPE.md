# Scope and remaining release work

A signed [pre-release candidate](https://github.com/bddap-bot/inkthrum/releases/tag/v0.1.0-rc.1)
is published. The phone design is accepted after one bounded tablet pass and a
fresh full-set viewer. Tablet composition remains a known gap; each finding is
linked from README. Final-release validation is still in progress.

## Named cuts and limitations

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

## Open acceptance items

| ID | Remaining work | Evidence/status |
| --- | --- | --- |
| H03 | Meet two- and three-letter paired retrieval bars on held-out writers in a shipped implementation. | [Bounded adaptation failed](HANDWRITING.md#bounded-owner-adaptation-experiment); deployed two-letter loss remains 4.39 points. |
| P07 | Verify human installation instructions, accepted-design screenshots and anonymous APK download. | Candidate is published; distribution review pending. |
| Q09 | Validate CPU-per-frame accounting, run five interleaved actual-stock pairs and meet drawing UI p95 below 8 ms. | [Current parser rejected its probe](PERFORMANCE.md#cpu-accounting-probe-after-the-redesign). |
| Q11 | Fresh APK/README/emulator-only usability review without unresolved faults. | Requires the published candidate. |
| Q15 | Complete the reviewed evidence package with links for every item. | Current screenshots exist; published-APK and remaining-gate proofs are absent. |

The current design build passes [352 checks on each of all four profiles](VALIDATION.md#current-compatibility-matrix),
API30 and API37.2 at phone and tablet sizes, with exact binary and test identities.
This closes the redesign's compatibility recheck, while the remaining acceptance
items above remain open. A reviewed development demo and four screenshots exist;
published-APK and unfinished-gate proofs are still absent. Final release requires
all acceptance items.

The current matrix retains two unexplained intermittent observations: an API37
role-dialog tap did not settle, and one tablet handwriting replay split an H
into `ij`. Unchanged complete suite retries passed. The [failed-attempt account](VALIDATION.md#current-compatibility-matrix)
preserves both; neither is represented as a fixed application defect.
