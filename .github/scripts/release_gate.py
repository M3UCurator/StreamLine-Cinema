#!/usr/bin/env python3
"""Release gate for StreamLine Cinema.

`plan`  prints the version, build number, tag, release name and Android SDK
        packages the workflow installs, read from app/build.gradle.kts and
        release-config.json.
`keystore` reads the repository signing keystore with keytool and refuses it
        unless its certificate is the pinned one. It runs before the build so a
        wrong key fails in seconds rather than after the builds and a refused
        release.
`check` refuses a release unless every APK is signed by the same certificate as
        the previously published release (and by the pinned digest in
        release-config.json when one is set), then writes the
        .release-manifest.json attached to the new release.
"""

import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
GRADLE_FILE = ROOT / "app" / "build.gradle.kts"
CONFIG_FILE = ROOT / "release-config.json"
MANIFEST_SEED = ROOT / ".release-manifest.json"


def fail(message):
    print(f"::error::{message}", file=sys.stderr)
    raise SystemExit(1)


def load_json(path, default=None):
    path = Path(path)
    if not path.is_file() or not path.read_text().strip():
        return default
    try:
        return json.loads(path.read_text())
    except json.JSONDecodeError as error:
        fail(f"{path} is not valid JSON: {error}")


def read_version():
    """The cinemaIteration default and the versionCode app/build.gradle.kts derives from it."""
    match = re.search(
        r'gradleProperty\("cinemaIteration"\)\s*\.orElse\("([\d.]+)"\)',
        GRADLE_FILE.read_text(),
    )
    if not match:
        fail("app/build.gradle.kts no longer declares a cinemaIteration default")
    version = match.group(1)
    parts = [int(part) for part in version.split(".")]
    if len(parts) != 2:
        fail(f"cinemaIteration {version!r} is not major.minor")
    return version, parts[0] * 10_000 + parts[1]


def sdk_tool(name, build_tools):
    for home in (os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")):
        if home:
            candidate = Path(home) / "build-tools" / build_tools / name
            if candidate.is_file():
                return str(candidate)
    found = shutil.which(name)
    if not found:
        fail(f"{name} not found: set ANDROID_HOME or install build-tools {build_tools}")
    return found


def keytool_binary():
    found = shutil.which("keytool")
    if found:
        return found
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        candidate = Path(java_home) / "bin" / "keytool"
        if candidate.is_file():
            return str(candidate)
    fail("keytool not found: run with a JDK on PATH or set JAVA_HOME")


def keystore_certificates(path, storepass, alias=None):
    """SHA-256 of every certificate in a keystore, as keytool reports them."""
    command = [
        keytool_binary(),
        "-list",
        "-v",
        "-keystore",
        str(path),
        "-storepass",
        storepass,
    ]
    if alias:
        command += ["-alias", alias]
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        detail = (result.stderr or result.stdout).strip().splitlines()
        reason = detail[0] if detail else f"keytool exited {result.returncode}"
        fail(f"keytool could not read {path.name} (alias {alias or 'any'}): {reason}")
    digests = {
        match.group(1).replace(":", "").lower()
        for match in re.finditer(r"SHA256:\s*([0-9A-Fa-f:]+)", result.stdout)
    }
    if not digests:
        fail(f"keytool reports no certificate in {path.name}")
    return digests


def run(command):
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        fail(f"{' '.join(str(part) for part in command)} failed:\n{result.stdout}{result.stderr}".strip())
    return result.stdout


def signing_digests(apk, build_tools):
    """SHA-256 of every signing certificate in the APK, lowercase hex without colons."""
    output = run([sdk_tool("apksigner", build_tools), "verify", "--print-certs", str(apk)])
    digests = {
        match.group(1).replace(":", "").lower()
        for match in re.finditer(r"certificate SHA-256 digest:\s*([0-9a-fA-F:]+)", output)
    }
    if not digests:
        fail(f"{apk.name} reports no signing certificate")
    return digests


def apk_identity(apk, build_tools):
    """(package, versionCode, versionName) as the APK itself declares them."""
    output = run([sdk_tool("aapt2", build_tools), "dump", "badging", str(apk)])
    line = next((raw for raw in output.splitlines() if raw.startswith("package: ")), "")
    fields = {}
    for key in ("name", "versionCode", "versionName"):
        match = re.search(rf"{key}='([^']*)'", line)
        if not match:
            fail(f"{apk.name} declares no {key}")
        fields[key] = match.group(1)
    return fields["name"], fields["versionCode"], fields["versionName"]


def file_sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def release_body(config, version, name):
    """The notes section for this version, so the release carries the same text as the repository."""
    notes = ROOT / config.get("releaseNotes", "RELEASE_NOTES.md")
    if notes.is_file():
        for block in re.split(r"(?m)^(?=# )", notes.read_text())[1:]:
            if re.search(rf"v{re.escape(version)}\b", block.splitlines()[0]):
                return block.rstrip() + "\n"
        print(
            f"::warning::{notes.name} has no section for v{version}; "
            "the release body will not carry release notes",
            file=sys.stderr,
        )
    return f"{name}\n\nSee RELEASE_NOTES.md in the repository.\n"


def plan():
    config = load_json(CONFIG_FILE, {})
    version, build = read_version()
    android = config.get("android", {})
    compile_sdk = android.get("compileSdk", 37)
    print(f"version={version}")
    print(f"build={build}")
    print(f"tag={config.get('tagFormat', 'v{version}').format(version=version)}")
    print(
        "name="
        + config.get("releaseNameFormat", "{version} (build {build})").format(
            version=version, build=build
        )
    )
    print(f"platform=android-{compile_sdk}")
    # SDK 37 ships as platforms/android-37.0, and Gradle asks for android-37;
    # the workflow installs this package and adds the symlink.
    print(f"platformPackage={android.get('platformPackage', f'platforms;android-{compile_sdk}')}")
    print(f"buildTools={android.get('buildTools', '36.0.0')}")


def check_keystore(args):
    config = load_json(CONFIG_FILE, {})
    pinned = {
        digest.replace(":", "").lower()
        for digest in config.get("signing", {}).get("certificateSha256", [])
    }
    raw = args.file or os.environ.get("CINEMA_KEYSTORE_FILE", "")
    if not raw:
        fail("No keystore file: pass --file or set CINEMA_KEYSTORE_FILE")
    keystore = Path(raw)
    if not keystore.is_file():
        fail(f"{keystore} does not exist")
    storepass = args.storepass or os.environ.get("CINEMA_KEYSTORE_PASSWORD", "")
    if not storepass:
        fail("No keystore password: pass --storepass or set CINEMA_KEYSTORE_PASSWORD")
    alias = args.alias or os.environ.get("CINEMA_KEY_ALIAS") or None

    digests = keystore_certificates(keystore, storepass, alias)
    if not pinned:
        print(
            "::warning::release-config.json pins no certificate, so the "
            f"keystore is only reported: {', '.join(sorted(digests))}",
            file=sys.stderr,
        )
        return
    if digests != pinned:
        fail(
            f"The keystore (alias {alias or 'first key'}) holds "
            f"{', '.join(sorted(digests))} but release-config.json pins "
            f"{', '.join(sorted(pinned))}. An APK signed by it cannot install over "
            "an existing app, so this job stops now instead of after building: "
            "use the original keystore, signing/debug.keystore."
        )
    print(f"Keystore certificate matches the pin: {', '.join(sorted(digests))}")


def check(args):
    config = load_json(CONFIG_FILE, {})
    package = config.get("package", "")
    build_tools = config.get("android", {}).get("buildTools", "36.0.0")
    pinned = {
        digest.replace(":", "").lower()
        for digest in config.get("signing", {}).get("certificateSha256", [])
    }

    previous_path = Path(args.previous) if args.previous else MANIFEST_SEED
    seed = not previous_path.is_file()
    previous = load_json(previous_path if not seed else MANIFEST_SEED)
    published = {
        digest.lower() for digest in (previous or {}).get("signingCertificateSha256", [])
    }
    if previous:
        origin = "repository seed" if seed else previous_path.name
        print(
            f"Previous release ({origin}): {previous.get('tag')} "
            f"({previous.get('version')}, build {previous.get('build')})"
        )
    if published and pinned and published != pinned:
        fail("release-config.json pins a different certificate than the published .release-manifest.json")

    signatures = None
    reference = None
    assets = []
    for spec in args.apk:
        flavor, _, path = spec.partition("=")
        apk = Path(path)
        if not apk.is_file():
            fail(f"{flavor}: {path or '(no path)'} does not exist")
        suffixes = {"arm": "", "arm64": ".arm64-v8a", "allabis": "-allabis"}
        if flavor not in suffixes:
            fail(f"unknown APK flavor {flavor!r}; expected arm, arm64 or allabis")
        suffix = suffixes[flavor]
        if not re.fullmatch(
            rf"Cinema\d{{6}}v{re.escape(args.version)}{re.escape(suffix)}\.apk",
            apk.name,
        ):
            fail(f"{apk.name} is not the expected {flavor} name for {args.version}")

        digests = signing_digests(apk, build_tools)
        if len(digests) != 1:
            fail(f"{apk.name} carries {len(digests)} signing certificates; exactly one is expected")
        if signatures is None:
            signatures, reference = digests, apk
        elif digests != signatures:
            fail(f"{apk.name} is signed by a different certificate than {reference.name}")

        name, version_code, version_name = apk_identity(apk, build_tools)
        if name != package:
            fail(f"{apk.name} installs {name}, expected {package}")
        if version_code != args.build or version_name != args.version:
            fail(
                f"{apk.name} reports versionCode {version_code} / versionName {version_name}, "
                f"expected {args.build} / {args.version}"
            )

        assets.append(
            {
                "name": apk.name,
                "flavor": flavor,
                "size": apk.stat().st_size,
                "sha256": file_sha256(apk),
            }
        )

    debug_digests = {
        digest.replace(":", "").lower()
        for digest in config.get("signing", {}).get("debugCertificateSha256", [])
    }
    if signatures and debug_digests and signatures <= debug_digests:
        message = (
            "This release is signed with the public Android debug key, which anyone "
            "can reproduce: it proves continuity with earlier releases, not ownership. "
            "Switch to a private key (see RELEASE.md) to prove ownership."
        )
        if config.get("signing", {}).get("requirePrivateKey"):
            fail(
                "signing.requirePrivateKey is set but this release is signed with the "
                "public Android debug key. Restore the private keystore, or clear the "
                "flag deliberately if the debug key is intended."
            )
        print(f"::warning::{message}", file=sys.stderr)

    expected = published or pinned
    if expected:
        if signatures != expected:
            fail(
                f"signing certificate is {', '.join(sorted(signatures))} but "
                f"{'the published release' if published else 'release-config.json'} expects "
                f"{', '.join(sorted(expected))}. An APK signed by a different key cannot update "
                "an installed app: restore the original keystore instead of publishing this build."
            )
        print(f"Signature gate passed: {', '.join(sorted(signatures))}")
    else:
        print(
            "::warning::No published or pinned certificate yet, so this release adopts the "
            f"certificate it was signed with ({', '.join(sorted(signatures))}). Pin it in "
            "release-config.json to anchor later releases independently of this manifest.",
            file=sys.stderr,
        )

    manifest = {
        "schema": 1,
        "repository": config.get("repository"),
        "package": package,
        "version": args.version,
        "build": int(args.build),
        "tag": args.tag,
        "releaseName": args.name,
        "publishedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "signingCertificateSha256": sorted(signatures),
        "assets": assets,
    }
    out = Path(args.manifest_out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(manifest, indent=2) + "\n")
    print(f"Wrote {out}")

    if args.body_out:
        body = Path(args.body_out)
        body.parent.mkdir(parents=True, exist_ok=True)
        body.write_text(release_body(config, args.version, args.name))


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("plan", help="print version, build number, tag and SDK packages")

    keystore = commands.add_parser("keystore", help="verify a restored keystore against the pin")
    keystore.add_argument("--file", help="keystore path (default: $CINEMA_KEYSTORE_FILE)")
    keystore.add_argument("--storepass", help="store password (default: $CINEMA_KEYSTORE_PASSWORD)")
    keystore.add_argument("--alias", help="key alias (default: $CINEMA_KEY_ALIAS)")

    verify = commands.add_parser("check", help="verify APK signatures and write the release manifest")
    verify.add_argument("--previous", help=".release-manifest.json of the previously published release")
    verify.add_argument("--version", required=True)
    verify.add_argument("--build", required=True)
    verify.add_argument("--tag", required=True)
    verify.add_argument("--name", required=True)
    verify.add_argument("--apk", action="append", required=True, metavar="FLAVOR=PATH")
    verify.add_argument("--manifest-out", required=True)
    verify.add_argument("--body-out")
    args = parser.parse_args(argv)

    if args.command == "plan":
        plan()
    elif args.command == "keystore":
        check_keystore(args)
    else:
        check(args)


if __name__ == "__main__":
    main(sys.argv[1:])
