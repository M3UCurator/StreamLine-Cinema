"""Tests for .github/scripts/release_gate.py.

The gate guards the one irreversible thing in this project: an APK signed by a
different key cannot install over an existing app. Stub `apksigner` and `aapt2`
binaries let the checks run without an Android SDK.
"""

import argparse
import contextlib
import hashlib
import io
import json
import os
import stat
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import release_gate as gate  # noqa: E402

GOOD_DIGEST = "a" * 64
OTHER_DIGEST = "b" * 64
DEBUG_DIGEST = "c" * 64

STUB_ENV = (
    "STUB_DIGEST",
    "STUB_DIGEST_2",
    "STUB_COUNTER",
    "STUB_PACKAGE",
    "STUB_CODE",
    "STUB_NAME",
    "STUB_KEYSTORE_DIGEST",
    "STUB_KEYSTORE_FAIL",
    "STUB_KEYTOOL_ARGS",
)

# Prints one signing certificate. When STUB_DIGEST_2 and STUB_COUNTER are set,
# the second invocation in a test reports the other certificate, which is how
# "the flavors were signed by different keys" is simulated.
APKSIGNER_STUB = """#!/bin/sh
d=$STUB_DIGEST
if [ -n "${STUB_DIGEST_2:-}" ] && [ -n "${STUB_COUNTER:-}" ]; then
  n=$(cat "$STUB_COUNTER" 2>/dev/null || echo 0)
  n=$((n + 1))
  echo "$n" > "$STUB_COUNTER"
  [ "$n" -gt 1 ] && d=$STUB_DIGEST_2
fi
echo "Verifies"
echo "Signer #1 certificate DN: CN=Android Debug"
echo "Signer #1 certificate SHA-256 digest: $d"
"""

AAPT2_STUB = """#!/bin/sh
echo "package: name='$STUB_PACKAGE' versionCode='$STUB_CODE' versionName='$STUB_NAME' platformBuildVersionName='16'"
echo "native-code: 'arm64-v8a' 'armeabi-v7a'"
"""

# Prints one certificate the way `keytool -list -v` does. STUB_KEYSTORE_FAIL
# simulates a wrong password or a missing alias.
KEYTOOL_STUB = """#!/bin/sh
[ -n "${STUB_KEYTOOL_ARGS:-}" ] && echo "$@" >> "$STUB_KEYTOOL_ARGS"
if [ -n "${STUB_KEYSTORE_FAIL:-}" ]; then
  echo "keytool error: java.io.IOException: keystore password was incorrect" >&2
  exit 1
fi
echo "Keystore type: PKCS12"
echo "Your keystore contains 1 entry"
echo "Alias name: androiddebugkey"
echo "Certificate fingerprints:"
echo "\t SHA1: AA:BB"
echo "\t SHA256: $STUB_KEYSTORE_DIGEST"
"""


def write_stub(directory, name, body):
    path = Path(directory) / name
    path.write_text(body)
    path.chmod(path.stat().st_mode | stat.S_IEXEC | stat.S_IXGRP | stat.S_IXOTH)
    return path


class GateTestCase(unittest.TestCase):
    """Each test gets its own config, notes and APK files."""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.bin = self.root / "bin"
        self.bin.mkdir()
        write_stub(self.bin, "apksigner", APKSIGNER_STUB)
        write_stub(self.bin, "aapt2", AAPT2_STUB)
        write_stub(self.bin, "keytool", KEYTOOL_STUB)

        os.environ.update(
            STUB_DIGEST=GOOD_DIGEST,
            STUB_PACKAGE="com.streamline.cinema",
            STUB_CODE="120135",
            STUB_NAME="12.135",
            STUB_KEYSTORE_DIGEST=GOOD_DIGEST,
        )

        self.config = {
            "schema": 1,
            "repository": "M3UCurator/StreamLine-Cinema",
            "package": "com.streamline.cinema",
            "tagFormat": "v{version}",
            "releaseNameFormat": "{version} (build {build})",
            "releaseNotes": "RELEASE_NOTES.md",
            "android": {"compileSdk": 37, "buildTools": "36.0.0"},
            "signing": {"certificateSha256": []},
        }
        self.config_path = self.root / "release-config.json"
        self.write_config()
        (self.root / "RELEASE_NOTES.md").write_text(
            "# StreamLine Cinema v12.135\n\nNew in 12.135: cancel.\n\n"
            "# StreamLine Cinema v12.130 (previous)\n\nOlder work.\n"
        )

        self._saved = {
            "ROOT": gate.ROOT,
            "CONFIG_FILE": gate.CONFIG_FILE,
            "MANIFEST_SEED": gate.MANIFEST_SEED,
            "GRADLE_FILE": gate.GRADLE_FILE,
            "sdk_tool": gate.sdk_tool,
            "keytool_binary": gate.keytool_binary,
        }
        gate.ROOT = self.root
        gate.CONFIG_FILE = self.config_path
        gate.MANIFEST_SEED = self.root / "seed.json"
        gate.sdk_tool = lambda name, build_tools: str(self.bin / name)
        gate.keytool_binary = lambda: str(self.bin / "keytool")
        self.keystore = self.root / "cinema-release.jks"
        self.keystore.write_bytes(b"keystore")

        self.apk = self.root / "Cinema021226v12.135.apk"
        self.arm64 = self.root / "Cinema021226v12.135.arm64-v8a.apk"
        self.allabis = self.root / "Cinema021226v12.135-allabis.apk"
        self.apk.write_bytes(b"arm apk")
        self.arm64.write_bytes(b"arm64 apk")
        self.allabis.write_bytes(b"allabis apk")

    def tearDown(self):
        for name, value in self._saved.items():
            setattr(gate, name, value)
        for key in STUB_ENV:
            os.environ.pop(key, None)
        self.tmp.cleanup()

    def write_config(self):
        self.config_path.write_text(json.dumps(self.config))

    def args(self, **overrides):
        base = dict(
            previous=None,
            version="12.135",
            build="120135",
            tag="v12.135",
            name="12.135 (build 120135)",
            apk=[f"arm={self.apk}", f"arm64={self.arm64}", f"allabis={self.allabis}"],
            manifest_out=str(self.root / "out" / "manifest.json"),
            body_out=None,
        )
        base.update(overrides)
        return argparse.Namespace(**base)

    def run_check(self, **overrides):
        """Run the gate; return (exit code, stdout, stderr, manifest or None)."""
        kwargs = self.args(**overrides)
        manifest_path = Path(kwargs.manifest_out)
        stdout, stderr = io.StringIO(), io.StringIO()
        code = 0
        with contextlib.redirect_stdout(stdout), contextlib.redirect_stderr(stderr):
            try:
                gate.check(kwargs)
            except SystemExit as exit_code:
                code = exit_code.code
        text = manifest_path.read_text() if manifest_path.is_file() else None
        return code, stdout.getvalue(), stderr.getvalue(), (
            json.loads(text) if text else None
        )

    # ---- plan -----------------------------------------------------------

    def write_gradle(self, version):
        gradle = self.root / "app" / "build.gradle.kts"
        gradle.parent.mkdir(exist_ok=True)
        gradle.write_text(
            "val iteration = providers.gradleProperty(\"cinemaIteration\")"
            f".orElse(\"{version}\").get()\n"
        )
        gate.GRADLE_FILE = gradle
        return gradle

    def test_plan_prints_the_version_build_tag_and_sdk_packages(self):
        self.write_gradle("12.135")
        stdout = io.StringIO()
        with contextlib.redirect_stdout(stdout):
            gate.plan()
        output = stdout.getvalue()
        self.assertIn("version=12.135", output)
        self.assertIn("build=120135", output)
        self.assertIn("tag=v12.135", output)
        self.assertIn("name=12.135 (build 120135)", output)
        self.assertIn("platformPackage=platforms;android-37", output)
        self.assertIn("buildTools=36.0.0", output)

    def test_build_number_follows_the_documented_formula(self):
        self.write_gradle("9.7")
        self.assertEqual(gate.read_version(), ("9.7", 90007))

    def test_plan_prefers_an_explicit_platform_package(self):
        self.write_gradle("12.135")
        self.config["android"]["platformPackage"] = "platforms;android-37.0"
        self.write_config()
        stdout = io.StringIO()
        with contextlib.redirect_stdout(stdout):
            gate.plan()
        self.assertIn("platformPackage=platforms;android-37.0", stdout.getvalue())

    # ---- release body ---------------------------------------------------

    def test_release_body_is_only_the_section_for_this_version(self):
        body = gate.release_body(self.config, "12.135", "12.135 (build 120135)")
        self.assertIn("cancel", body)
        self.assertNotIn("Older work", body)

    def test_missing_section_falls_back_with_a_warning(self):
        stderr = io.StringIO()
        with contextlib.redirect_stderr(stderr):
            body = gate.release_body(self.config, "12.136", "12.136 (build 120136)")
        self.assertIn("12.136 (build 120136)", body)
        self.assertIn("no section for v12.136", stderr.getvalue())

    # ---- check ----------------------------------------------------------

    def test_accepts_matching_apks_and_writes_the_manifest(self):
        code, stdout, stderr, manifest = self.run_check()
        self.assertEqual(code, 0)
        self.assertIn("adopts the certificate", stderr)
        self.assertEqual(manifest["version"], "12.135")
        self.assertEqual(manifest["build"], 120135)
        self.assertEqual(manifest["signingCertificateSha256"], [GOOD_DIGEST])
        self.assertEqual(
            [asset["flavor"] for asset in manifest["assets"]],
            ["arm", "arm64", "allabis"],
        )
        self.assertEqual(manifest["assets"][0]["sha256"], hashlib.sha256(b"arm apk").hexdigest())
        self.assertEqual(
            manifest["assets"][1]["sha256"], hashlib.sha256(b"arm64 apk").hexdigest()
        )
        self.assertEqual(manifest["assets"][2]["size"], len(b"allabis apk"))

    def test_writes_the_notes_section_as_the_release_body(self):
        body_path = self.root / "out" / "body.md"
        code, _, _, _ = self.run_check(body_out=str(body_path))
        self.assertEqual(code, 0)
        body = body_path.read_text()
        self.assertIn("New in 12.135", body)
        self.assertNotIn("Older work", body)

    def test_rejects_a_certificate_that_is_not_the_pinned_one(self):
        self.config["signing"]["certificateSha256"] = [OTHER_DIGEST]
        self.write_config()
        code, _, stderr, manifest = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("different key", stderr)
        self.assertIsNone(manifest)

    def test_accepts_the_pinned_certificate_in_any_case(self):
        self.config["signing"]["certificateSha256"] = [GOOD_DIGEST.upper()]
        self.write_config()
        code, stdout, _, manifest = self.run_check()
        self.assertEqual(code, 0)
        self.assertIn("Signature gate passed", stdout)
        self.assertEqual(manifest["signingCertificateSha256"], [GOOD_DIGEST])

    def test_accepts_colons_in_the_pinned_certificate(self):
        spaced = ":".join(GOOD_DIGEST[i : i + 2] for i in range(0, 64, 2)).upper()
        self.config["signing"]["certificateSha256"] = [spaced]
        self.write_config()
        code, _, _, manifest = self.run_check()
        self.assertEqual(code, 0)
        self.assertEqual(manifest["signingCertificateSha256"], [GOOD_DIGEST])

    def test_rejects_the_debug_key_when_a_private_key_is_required(self):
        self.config["signing"] = {
            "certificateSha256": [DEBUG_DIGEST],
            "debugCertificateSha256": [DEBUG_DIGEST],
            "requirePrivateKey": True,
        }
        self.write_config()
        os.environ["STUB_DIGEST"] = DEBUG_DIGEST
        code, _, stderr, manifest = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("debug key", stderr)
        self.assertIsNone(manifest)

    def test_warns_about_the_debug_key_without_failing(self):
        self.config["signing"] = {"debugCertificateSha256": [DEBUG_DIGEST]}
        self.write_config()
        os.environ["STUB_DIGEST"] = DEBUG_DIGEST
        code, _, stderr, manifest = self.run_check()
        self.assertEqual(code, 0)
        self.assertIn("debug key", stderr)
        self.assertIsNotNone(manifest)

    def test_rejects_an_asset_named_for_another_version(self):
        moved = self.root / "Cinema021226v12.134.apk"
        self.apk.rename(moved)
        code, _, stderr, _ = self.run_check(
            apk=[f"arm={moved}", f"allabis={self.allabis}"]
        )
        self.assertEqual(code, 1)
        self.assertIn("not the expected arm name", stderr)

    def test_rejects_a_missing_flavor_suffix(self):
        code, _, stderr, _ = self.run_check(apk=[f"arm={self.allabis}"])
        self.assertEqual(code, 1)
        self.assertIn("not the expected arm name", stderr)

    def test_rejects_an_allabis_apk_without_its_suffix(self):
        code, _, stderr, _ = self.run_check(apk=[f"allabis={self.apk}"])
        self.assertEqual(code, 1)
        self.assertIn("not the expected allabis name", stderr)

    def test_rejects_an_arm64_apk_without_its_suffix(self):
        code, _, stderr, _ = self.run_check(apk=[f"arm64={self.apk}"])
        self.assertEqual(code, 1)
        self.assertIn("not the expected arm64 name", stderr)

    def test_rejects_the_old_hyphen_arm64_name(self):
        old = self.root / "Cinema021226v12.135-arm64-v8a.apk"
        self.arm64.rename(old)
        code, _, stderr, _ = self.run_check(apk=[f"arm64={old}"])
        self.assertEqual(code, 1)
        self.assertIn("not the expected arm64 name", stderr)

    def test_rejects_an_unknown_flavor(self):
        code, _, stderr, _ = self.run_check(apk=[f"x86={self.arm64}"])
        self.assertEqual(code, 1)
        self.assertIn("unknown APK flavor", stderr)

    def test_rejects_a_mismatched_version_code(self):
        os.environ["STUB_CODE"] = "120134"
        code, _, stderr, _ = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("reports versionCode 120134", stderr)

    def test_rejects_a_mismatched_version_name(self):
        os.environ["STUB_NAME"] = "12.134"
        code, _, stderr, _ = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("versionName 12.134", stderr)

    def test_rejects_a_mismatched_package(self):
        os.environ["STUB_PACKAGE"] = "com.example.other"
        code, _, stderr, _ = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("installs com.example.other", stderr)

    def test_rejects_flavors_signed_by_different_certificates(self):
        os.environ["STUB_DIGEST_2"] = OTHER_DIGEST
        os.environ["STUB_COUNTER"] = str(self.root / "counter")
        code, _, stderr, _ = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("signed by a different certificate", stderr)

    def test_rejects_a_missing_apk(self):
        self.allabis.unlink()
        code, _, stderr, _ = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("does not exist", stderr)

    # ---- keystore -------------------------------------------------------

    def run_keystore(self, file=None, storepass="storepass", alias="androiddebugkey"):
        """Run the keystore check; return (exit code, stdout, stderr)."""
        args = argparse.Namespace(
            file=str(self.keystore if file is None else file),
            storepass=storepass,
            alias=alias,
        )
        stdout, stderr = io.StringIO(), io.StringIO()
        code = 0
        with contextlib.redirect_stdout(stdout), contextlib.redirect_stderr(stderr):
            try:
                gate.check_keystore(args)
            except SystemExit as exit_code:
                code = exit_code.code
        return code, stdout.getvalue(), stderr.getvalue()

    def test_keystore_accepts_the_pinned_certificate(self):
        self.config["signing"]["certificateSha256"] = [GOOD_DIGEST]
        self.write_config()
        code, stdout, _ = self.run_keystore()
        self.assertEqual(code, 0)
        self.assertIn("matches the pin", stdout)

    def test_keystore_rejects_a_different_certificate(self):
        self.config["signing"]["certificateSha256"] = [GOOD_DIGEST]
        self.write_config()
        os.environ["STUB_KEYSTORE_DIGEST"] = OTHER_DIGEST
        code, _, stderr = self.run_keystore()
        self.assertEqual(code, 1)
        self.assertIn(OTHER_DIGEST, stderr)
        self.assertIn(GOOD_DIGEST, stderr)
        self.assertIn("cannot install over", stderr)

    def test_keystore_rejects_a_keystore_keytool_cannot_read(self):
        self.config["signing"]["certificateSha256"] = [GOOD_DIGEST]
        self.write_config()
        os.environ["STUB_KEYSTORE_FAIL"] = "1"
        code, _, stderr = self.run_keystore(storepass="wrong")
        self.assertEqual(code, 1)
        self.assertIn("could not read", stderr)

    def test_keystore_reports_a_missing_file(self):
        code, _, stderr = self.run_keystore(file=self.root / "absent.jks")
        self.assertEqual(code, 1)
        self.assertIn("does not exist", stderr)

    def test_keystore_warns_when_no_certificate_is_pinned(self):
        code, _, stderr = self.run_keystore()
        self.assertEqual(code, 0)
        self.assertIn("pins no certificate", stderr)

    def test_keystore_passes_the_alias_to_keytool(self):
        self.config["signing"]["certificateSha256"] = [GOOD_DIGEST]
        self.write_config()
        log = self.root / "keytool-args"
        os.environ["STUB_KEYTOOL_ARGS"] = str(log)
        code, _, _ = self.run_keystore(alias="androiddebugkey")
        self.assertEqual(code, 0)
        self.assertIn("androiddebugkey", log.read_text())


class FileDigestTest(unittest.TestCase):
    def test_sha256_matches_an_independent_hash(self):
        with tempfile.NamedTemporaryFile(delete=False) as handle:
            handle.write(b"streamline")
            path = Path(handle.name)
        try:
            self.assertEqual(
                gate.file_sha256(path), hashlib.sha256(b"streamline").hexdigest()
            )
        finally:
            path.unlink()


if __name__ == "__main__":
    unittest.main()
