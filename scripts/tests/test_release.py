"""Publication policy controls; no tag, signing material or network is used."""
import importlib.util
import itertools
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

SOURCE = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location("readiness", SOURCE / "scripts/check-release.py")
readiness = importlib.util.module_from_spec(spec)
spec.loader.exec_module(readiness)


EXPECTED_IDS = {f"H{n:02}" for n in range(1, 22)} | {f"P{n:02}" for n in range(1, 9)} | {f"Q{n:02}" for n in range(1, 17)}


class ReleasePolicy(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        (self.root / "docs").mkdir()
        self.pending = set()
        self.evidence = {key: {"artifact_url": "https://example.org/evidence/" + key}
                         for key in EXPECTED_IDS}
        self.write()

    def write(self):
        (self.root / "docs/FEATURES.md").write_text("\n".join(
            f"- [{' ' if key in self.pending else 'x'}] {key} Done when verified."
            for key in sorted(EXPECTED_IDS)))
        (self.root / "docs/release-evidence.json").write_text(json.dumps(self.evidence))

    def test_inventory_has_all_contract_ids(self):
        self.assertEqual(readiness.EXPECTED, EXPECTED_IDS)

    def test_workflows_enforce_policy_before_build_and_publication(self):
        release = (SOURCE / ".github/workflows/release.yml").read_text()
        gate = 'run: python3 scripts/check-release.py --tag "$GITHUB_REF_NAME"'
        publish = 'run: bash scripts/publish-release.sh'
        self.assertEqual(release.count(gate), 1)
        self.assertEqual(release.count(publish), 1)
        self.assertLess(release.index(gate), release.index("- name: Build signed APK"))
        self.assertLess(release.index("- name: Build signed APK"), release.index(publish))
        self.assertNotIn("gh release create", release)
        checks = (SOURCE / ".github/workflows/checks.yml").read_text()
        self.assertIn("run: python3 -m unittest discover -s scripts/tests -v", checks)

    def test_final_requires_all_boxes(self):
        self.assertFalse(readiness.check(self.root, "v1.0.0"))
        for key in EXPECTED_IDS:
            with self.subTest(key=key):
                self.pending = {key}
                self.write()
                with self.assertRaisesRegex(ValueError, key):
                    readiness.check(self.root, "v1.0.0")

    def test_candidate_allows_only_declared_pending_checks(self):
        allowed = {"H03", "P06", "P07", "Q09", "Q11", "Q14", "Q15"}
        for count in range(len(allowed) + 1):
            for pending in itertools.combinations(sorted(allowed), count):
                self.pending = set(pending)
                self.evidence = {key: {"artifact_url": "https://example.org/proof"}
                                 for key in EXPECTED_IDS - self.pending}
                self.write()
                self.assertTrue(readiness.check(self.root, "v1.0.0-rc.1"))
        for key in EXPECTED_IDS - allowed:
            with self.subTest(key=key):
                self.pending = allowed | {key}
                self.write()
                with self.assertRaisesRegex(ValueError, key):
                    readiness.check(self.root, "v1.0.0-rc.1")

    def test_checked_publication_items_also_need_evidence(self):
        for key in EXPECTED_IDS:
            with self.subTest(key=key):
                original = self.evidence.pop(key)
                self.write()
                for tag in ("v1.0.0", "v1.0.0-rc.1"):
                    with self.assertRaisesRegex(ValueError, key):
                        readiness.check(self.root, tag)
                self.evidence[key] = original

    def test_unknown_or_duplicate_inventory_refused(self):
        path = self.root / "docs/FEATURES.md"
        for bad in ("", path.read_text().replace("H01", "H99"),
                    path.read_text() + "\n- [x] H01 Duplicate"):
            path.write_text(bad)
            with self.assertRaisesRegex(ValueError, "inventory"):
                readiness.check(self.root, "v1.0.0-rc.1")

    def test_missing_or_invalid_evidence_refused(self):
        path = self.root / "docs/release-evidence.json"
        path.unlink()
        with self.assertRaisesRegex(ValueError, "missing"):
            readiness.check(self.root, "v1.0.0")
        for value in ("{", "[]", "null"):
            path.write_text(value)
            with self.assertRaises(ValueError):
                readiness.check(self.root, "v1.0.0")
        for value in ({}, None, {"artifact_url": "http://example.org/proof"},
                      {"artifact_url": "https://"}, {"artifact_url": 42}):
            self.evidence["H01"] = value
            self.write()
            with self.assertRaisesRegex(ValueError, "H01"):
                readiness.check(self.root, "v1.0.0-rc.1")

    def cut(self, key, reason="Named limitation. Decision: explicitly deferred with a documented limitation."):
        path = self.root / "docs/FEATURES.md"
        path.write_text(path.read_text().replace(f"- [x] {key} Done when verified.",
                                                f"- CUT {key} {reason}"))

    def test_authorized_cuts_require_decisions_and_evidence(self):
        for key in ("H03", "Q09"):
            self.write()
            self.cut(key)
            self.assertFalse(readiness.check(self.root, "v1.0.0"))
            original = self.evidence.pop(key)
            (self.root / "docs/release-evidence.json").write_text(json.dumps(self.evidence))
            with self.assertRaisesRegex(ValueError, key):
                readiness.check(self.root, "v1.0.0")
            self.evidence[key] = original
            self.write()
            for reason in ("No recorded decision", "Decision:", "Named limitation. Decision:", "Decision: reason without a name"):
                self.write()
                self.cut(key, reason)
                with self.assertRaisesRegex(ValueError, "Decision"):
                    readiness.check(self.root, "v1.0.0")
        self.write()
        self.cut("H01")
        with self.assertRaisesRegex(ValueError, "authorized"):
            readiness.check(self.root, "v1.0.0")
        self.write()
        path = self.root / "docs/FEATURES.md"
        path.write_text(path.read_text() + "\n- CUT H03 Named limitation. Decision: duplicate")
        with self.assertRaisesRegex(ValueError, "inventory"):
            readiness.check(self.root, "v1.0.0")

    def test_tag_formats_are_explicit(self):
        for tag in ("v1", "v1.0.0-beta.1", "v1.0.0-rc.0", "v1.0.0-rc.01",
                    "v01.0.0", "v1٢.0.0", "v1.0.0-rc.1٢", "v1.0.0-rc.1-extra", "v1.0.0\n", "--latest"):
            with self.subTest(tag=tag), self.assertRaisesRegex(ValueError, "tag must"):
                readiness.check(self.root, tag)

    def publish(self, tag):
        scripts = self.root / "scripts"
        scripts.mkdir(exist_ok=True)
        for name in ("check-release.py", "publish-release.sh"):
            shutil.copyfile(SOURCE / "scripts" / name, scripts / name)
        mock = scripts / "gh"
        mock.write_text('#!/usr/bin/env python3\nimport json,os,sys\n'
                        'open(os.environ["MOCK_GH_ARGS"],"w").write(json.dumps(sys.argv[1:]))\n')
        mock.chmod(0o755)
        arguments = self.root / "gh-arguments.json"
        arguments.unlink(missing_ok=True)
        environment = dict(os.environ, GITHUB_REF_NAME=tag, MOCK_GH_ARGS=str(arguments),
                           PATH=str(scripts) + os.pathsep + os.environ["PATH"])
        result = subprocess.run(["bash", str(scripts / "publish-release.sh")],
                                env=environment, capture_output=True, text=True, timeout=10)
        return result, json.loads(arguments.read_text()) if arguments.exists() else None

    def test_candidate_publish_is_prerelease_and_never_latest(self):
        self.pending = {"Q11", "P07", "Q14", "Q15"}
        for key in self.pending:
            del self.evidence[key]
        self.write()
        result, args = self.publish("v1.0.0-rc.1")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(args[:3], ["release", "create", "v1.0.0-rc.1"])
        self.assertIn("--prerelease", args)
        self.assertIn("--latest=false", args)
        self.assertIn("--verify-tag", args)
        self.assertIn("build/inkthrum.apk", args)
        self.assertIn("build/inkthrum.apk.sha256", args)

    def test_final_publish_and_failed_gate(self):
        result, args = self.publish("v1.0.0")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertNotIn("--prerelease", args)
        self.pending = {"Q14"}
        self.write()
        result, args = self.publish("v1.0.0")
        self.assertNotEqual(result.returncode, 0)
        self.assertIsNone(args)
        self.pending = {"H01"}
        self.write()
        result, args = self.publish("v1.0.0-rc.1")
        self.assertNotEqual(result.returncode, 0)
        self.assertIsNone(args)
        result, args = self.publish("v1.0.0-beta.1")
        self.assertNotEqual(result.returncode, 0)
        self.assertIsNone(args)


if __name__ == "__main__":
    unittest.main()
