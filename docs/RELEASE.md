# Candidate and final releases

A signed candidate makes the APK available for the published-artifact usability
and distribution checks. The first candidate precedes the bounded design and performance passes.
It is not final-release approval.

| Tag | Required before publication | GitHub release status |
| --- | --- | --- |
| `vX.Y.Z-rc.N`, with N starting at 1 | All acceptance items except H03, P06, P07, Q09, Q11, Q14 and Q15 must be checked and link published evidence. Checked publication items also need evidence. | Prerelease, explicitly excluded from latest |
| `vX.Y.Z` | All 45 acceptance items checked or authorized CUT lines, each with published evidence | Final release |

Version components are ASCII decimal integers without leading zeroes. Other tag
forms are refused. The inventory in [FEATURES.md](FEATURES.md) must contain exactly H01–H21, P01–P08 and
Q01–Q16, with no duplicate IDs. Evidence is recorded in
`docs/release-evidence.json`, mapping each checked or cut ID to an `artifact_url` using
HTTPS. The checker validates inventory and references; reviewers must establish
that the linked artifacts actually meet each requirement.

The tag workflow checks readiness before building. After the signed build,
`scripts/publish-release.sh` repeats the check and calls `gh release create` with
`--verify-tag`. Candidate publication includes `--prerelease --latest=false`,
using the [GitHub CLI release options](https://cli.github.com/manual/gh_release_create).
Q15 may remain pending because its complete proof index includes those
published-artifact checks; it is still required before the final tag.
The candidate can then be installed and reviewed for Q11, downloaded for P07,
and inspected for the signature/publication proof in Q14. Final publication
waits for these checks and their recorded evidence.

Run `python3 -m unittest discover -s scripts/tests -v` to exercise the policy.
The tests cover all individual unfinished items for final tags, every allowed
candidate subset, each prohibited candidate gap, missing evidence for every
checked item, malformed inventories/evidence/tags, and the publication command.
A local `gh` stub records arguments: candidate flags, final flags and rejection
before publication are checked without creating a tag or contacting GitHub.
Push CI runs these controls. These tests establish the policy fix, not an actual
signed release; Q11, P07, Q14 and Q15 remain open until the published APK is checked.

H03 and Q09 may use `- CUT ID ... Decision: ...` lines instead of checkboxes,
with a named limitation and published evidence. Other cuts require a new policy
decision. Duplicate IDs, missing decisions and missing cut evidence are refused.
