"""Tests for .github/scripts/release_check.py.

The check script needs no network when it reads a manifest file, so these tests
feed it manifests directly and never touch GitHub.
"""

import contextlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import release_check as check  # noqa: E402

PIN = "1b5d741a3b11236b43c78f4c5a91135d37ceddd305b5eb9c15aca1c0807da54c"
OTHER = "f" * 64
ARM_SHA = "a" * 64
ARM64_SHA = "c" * 64
ALLABIS_SHA = "b" * 64


def good_manifest():
    return {
        "schema": 1,
        "repository": "M3UCurator/StreamLine-Cinema",
        "package": "com.streamline.cinema",
        "version": "12.136",
        "build": 120136,
        "tag": "v12.136",
        "releaseName": "12.136 (build 120136)",
        "publishedAt": "2026-12-13T09:46:05Z",
        "signingCertificateSha256": [PIN],
        "assets": [
            {
                "name": "Cinema131226v12.136.apk",
                "flavor": "arm",
                "size": 77_348_524,
                "sha256": ARM_SHA,
            },
            {
                "name": "Cinema131226v12.136.arm64-v8a.apk",
                "flavor": "arm64",
                "size": 90_000_000,
                "sha256": ARM64_SHA,
            },
            {
                "name": "Cinema131226v12.136-allabis.apk",
                "flavor": "allabis",
                "size": 330_547_181,
                "sha256": ALLABIS_SHA,
            },
        ],
    }


class ReleaseCheckTest(unittest.TestCase):
    def setUp(self):
        self.config = {
            "schema": 1,
            "repository": "M3UCurator/StreamLine-Cinema",
            "package": "com.streamline.cinema",
            "tagFormat": "v{version}",
            "signing": {"certificateSha256": [PIN]},
        }
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self._saved = check.CONFIG_FILE
        self.config_path = self.root / "release-config.json"
        self.config_path.write_text(json.dumps(self.config))
        check.CONFIG_FILE = self.config_path

    def tearDown(self):
        check.CONFIG_FILE = self._saved
        self.tmp.cleanup()

    def run_main(self, *args):
        stdout, stderr = io.StringIO(), io.StringIO()
        code = 0
        with contextlib.redirect_stdout(stdout), contextlib.redirect_stderr(stderr):
            try:
                check.main(list(args))
            except SystemExit as exit_code:
                code = exit_code.code
        return code, stdout.getvalue(), stderr.getvalue()

    def write_manifest(self, manifest):
        path = self.root / "manifest.json"
        path.write_text(json.dumps(manifest))
        return str(path)

    # ---- a correct release ------------------------------------------------

    def test_good_manifest_prints_tag_build_cert_and_sizes(self):
        code, out, err = self.run_main("--manifest", self.write_manifest(good_manifest()))
        self.assertEqual(0, code, err)
        self.assertIn("release    : 12.136 (build 120136)", out)
        self.assertIn("tag        : v12.136", out)
        self.assertIn("build      : 120136", out)
        self.assertIn("certificate: 1b5d741a…7da54c (matches the pin)", out)
        self.assertIn("Cinema131226v12.136.apk  [arm]  77,348,524 bytes (73.8 MiB)", out)
        self.assertIn("Cinema131226v12.136.arm64-v8a.apk  [arm64]  90,000,000 bytes (85.8 MiB)", out)
        self.assertIn("Cinema131226v12.136-allabis.apk  [allabis]  330,547,181 bytes (315.2 MiB)", out)
        self.assertIn("OK: v12.136 (build 120136), signed with the pinned certificate", out)

    def test_sha256_digest_is_shortened_in_the_report(self):
        code, out, _ = self.run_main("--manifest", self.write_manifest(good_manifest()))
        self.assertEqual(0, code)
        self.assertIn("sha256 aaaaaaaa…aaaaaa", out)
        self.assertIn("sha256 cccccccc…cccccc", out)
        self.assertIn("sha256 bbbbbbbb…bbbbbb", out)

    # ---- certificate ------------------------------------------------------

    def test_a_different_certificate_fails(self):
        manifest = good_manifest()
        manifest["signingCertificateSha256"] = [OTHER]
        lines, problems = check.check(manifest, self.config)
        self.assertTrue(any("is not the pin" in problem for problem in problems))
        self.assertTrue(any("does not match the pin" in line for line in lines))

    def test_a_missing_certificate_fails(self):
        manifest = good_manifest()
        manifest["signingCertificateSha256"] = []
        _, problems = check.check(manifest, self.config)
        self.assertTrue(any("no signing certificate" in problem for problem in problems))

    def test_a_config_without_a_pin_fails(self):
        config = dict(self.config, signing={"certificateSha256": []})
        _, problems = check.check(good_manifest(), config)
        self.assertTrue(any("pins no certificate" in problem for problem in problems))

    # ---- assets -----------------------------------------------------------

    def test_a_missing_flavor_fails(self):
        manifest = good_manifest()
        manifest["assets"] = [a for a in manifest["assets"] if a["flavor"] != "arm64"]
        _, problems = check.check(manifest, self.config)
        self.assertEqual(["the manifest has no arm64 APK"], problems)

    def test_a_wrong_asset_name_fails(self):
        manifest = good_manifest()
        manifest["assets"][0]["name"] = "Cinema131226v12.135.apk"
        _, problems = check.check(manifest, self.config)
        self.assertTrue(any("names version 12.135" in problem for problem in problems))

    def test_accepts_the_old_hyphen_arm64_name(self):
        manifest = good_manifest()
        manifest["assets"][1]["name"] = "Cinema131226v12.136-arm64-v8a.apk"
        _, problems = check.check(manifest, self.config)
        self.assertEqual([], problems)

    def test_a_mislabeled_flavor_fails(self):
        manifest = good_manifest()
        manifest["assets"][2]["flavor"] = "arm"
        _, problems = check.check(manifest, self.config)
        self.assertTrue(any("labelled 'arm', expected 'allabis'" in problem for problem in problems))

    def test_a_zero_size_or_bad_digest_fails(self):
        manifest = good_manifest()
        manifest["assets"][0]["size"] = 0
        manifest["assets"][1]["sha256"] = "not-a-digest"
        _, problems = check.check(manifest, self.config)
        self.assertTrue(any("no usable size" in problem for problem in problems))
        self.assertTrue(any("no valid SHA-256" in problem for problem in problems))

    # ---- identity ---------------------------------------------------------

    def test_a_build_number_that_does_not_match_the_version_fails(self):
        manifest = good_manifest()
        manifest["build"] = 120135
        _, problems = check.check(manifest, self.config)
        self.assertTrue(any("does not match version 12.136" in problem for problem in problems))

    def test_a_tag_that_does_not_match_the_version_fails(self):
        manifest = good_manifest()
        manifest["tag"] = "v12.135"
        _, problems = check.check(manifest, self.config)
        self.assertTrue(any("does not match version 12.136" in problem for problem in problems))

    def test_another_package_fails(self):
        manifest = good_manifest()
        manifest["package"] = "com.example.other"
        _, problems = check.check(manifest, self.config)
        self.assertTrue(any("package" in problem for problem in problems))

    def test_a_failing_manifest_exits_nonzero(self):
        manifest = good_manifest()
        manifest["signingCertificateSha256"] = [OTHER]
        code, _, err = self.run_main("--manifest", self.write_manifest(manifest))
        self.assertEqual(1, code)
        self.assertIn("error:", err)

    def test_a_missing_manifest_file_fails_cleanly(self):
        code, _, err = self.run_main("--manifest", str(self.root / "absent.json"))
        self.assertEqual(1, code)
        self.assertIn("does not exist", err)

    # ---- helpers ----------------------------------------------------------

    def test_manifest_url_for_latest_and_a_tag(self):
        self.assertEqual(
            "https://github.com/o/r/releases/latest/download/default.release-manifest.json",
            check.manifest_url("o/r"),
        )
        self.assertEqual(
            "https://github.com/o/r/releases/download/v12.136/default.release-manifest.json",
            check.manifest_url("o/r", "v12.136"),
        )

    def test_size_format_and_short_digest(self):
        self.assertEqual("1,024 bytes (0.0 MiB)", check.format_size(1024))
        self.assertEqual("1,048,576 bytes (1.0 MiB)", check.format_size(1_048_576))
        self.assertEqual("unknown size", check.format_size(None))
        self.assertEqual("short", check.short_digest("short"))
        self.assertEqual("12345678…abcdef", check.short_digest("12345678" + "0" * 50 + "abcdef"))


if __name__ == "__main__":
    unittest.main()
