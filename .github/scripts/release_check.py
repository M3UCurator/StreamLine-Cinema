#!/usr/bin/env python3
"""Check a published StreamLine Cinema release from its manifest.

Reads the `.release-manifest.json` attached to a release (the latest release by
default) and prints its tag, build number, signing certificate and asset sizes
with their SHA-256 digests. It exits non-zero when the certificate is not the
pinned one in release-config.json, when an expected APK is missing or named
wrongly, or when the manifest does not describe the release it claims.

    python3 .github/scripts/release_check.py                    # latest release
    python3 .github/scripts/release_check.py --tag v12.136
    python3 .github/scripts/release_check.py --manifest default.release-manifest.json
"""

import argparse
import json
import re
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CONFIG_FILE = ROOT / "release-config.json"

# Cinema<ddMMyy>v<version>[.arm64-v8a|-allabis].apk (the old -arm64-v8a form is still read)
ASSET_NAME = re.compile(
    r"Cinema\d{6}v(?P<version>[0-9.]+)(?P<suffix>\.arm64-v8a|-arm64-v8a|-allabis)?\.apk"
)
HEX64 = re.compile(r"^[0-9a-f]{64}$")
FLAVORS = ("arm", "arm64", "allabis")
FLAVOR_BY_SUFFIX = {
    None: "arm",
    ".arm64-v8a": "arm64",
    "-arm64-v8a": "arm64",
    "-allabis": "allabis",
}


def fail(message):
    print(f"error: {message}", file=sys.stderr)
    raise SystemExit(1)


def load_json(path):
    path = Path(path)
    if not path.is_file():
        fail(f"{path} does not exist")
    try:
        return json.loads(path.read_text())
    except json.JSONDecodeError as error:
        fail(f"{path} is not valid JSON: {error}")


def manifest_url(repository, tag=None):
    """Where GitHub serves the manifest asset, without needing an API token."""
    if tag:
        return f"https://github.com/{repository}/releases/download/{tag}/default.release-manifest.json"
    return f"https://github.com/{repository}/releases/latest/download/default.release-manifest.json"


def fetch_manifest(url):
    request = urllib.request.Request(url, headers={"User-Agent": "streamline-release-check"})
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            body = response.read().decode("utf-8")
    except Exception as error:  # URLError, HTTPError, timeout, ...
        fail(f"could not download {url}: {error}")
    try:
        return json.loads(body)
    except json.JSONDecodeError as error:
        fail(f"{url} did not return JSON: {error}")


def format_size(size):
    if not isinstance(size, int) or size < 0:
        return "unknown size"
    mib = size / (1024 * 1024)
    return f"{size:,} bytes ({mib:,.1f} MiB)"


def short_digest(digest):
    digest = str(digest)
    if len(digest) <= 20:
        return digest
    return f"{digest[:8]}…{digest[-6:]}"


def check(manifest, config):
    """Return (report lines, problems) for a manifest against the repository config."""
    lines = []
    problems = []

    repository = config.get("repository", "")
    package = config.get("package", "")
    pinned = {
        digest.replace(":", "").lower()
        for digest in config.get("signing", {}).get("certificateSha256", [])
    }

    version = str(manifest.get("version", ""))
    build = manifest.get("build")
    tag = str(manifest.get("tag", ""))
    published = str(manifest.get("publishedAt", ""))

    if not version:
        problems.append("the manifest has no version")
    if not isinstance(build, int):
        problems.append(f"the manifest build number {build!r} is not a number")
    else:
        parts = version.split(".")
        if len(parts) == 2 and all(part.isdigit() for part in parts):
            expected_build = int(parts[0]) * 10_000 + int(parts[1])
            if build != expected_build:
                problems.append(
                    f"build {build} does not match version {version} (expected {expected_build})"
                )
    if version:
        expected_tag = config.get("tagFormat", "v{version}").format(version=version)
        if tag != expected_tag:
            problems.append(f"tag {tag!r} does not match version {version} (expected {expected_tag!r})")
    if repository and manifest.get("repository") not in (None, repository):
        problems.append(
            f"manifest repository {manifest.get('repository')!r} is not {repository!r}"
        )
    if package and manifest.get("package") not in (None, package):
        problems.append(f"manifest package {manifest.get('package')!r} is not {package!r}")

    certificates = sorted(
        digest.lower() for digest in manifest.get("signingCertificateSha256", [])
    )
    if not certificates:
        problems.append("the manifest names no signing certificate")
    elif pinned and set(certificates) != pinned:
        problems.append(
            "signing certificate "
            + ", ".join(certificates)
            + " is not the pin "
            + ", ".join(sorted(pinned))
        )
    elif not pinned:
        problems.append("release-config.json pins no certificate to compare against")

    assets = manifest.get("assets") or []
    seen_flavors = set()
    asset_lines = []
    for asset in assets:
        name = str(asset.get("name", ""))
        flavor = str(asset.get("flavor", ""))
        size = asset.get("size")
        sha256 = str(asset.get("sha256", "")).lower()
        match = ASSET_NAME.fullmatch(name)
        if not match:
            problems.append(f"{name or '(unnamed asset)'} is not a Cinema<ddMMyy>v<version> APK name")
        elif version and match.group("version") != version:
            problems.append(f"{name} names version {match.group('version')}, not {version}")
        expected_flavor = FLAVOR_BY_SUFFIX[match.group("suffix")] if match else None
        if match and flavor != expected_flavor:
            problems.append(f"{name} is labelled {flavor!r}, expected {expected_flavor!r}")
        if flavor not in FLAVORS:
            problems.append(f"{name or '(unnamed asset)'} has unknown flavor {flavor!r}")
        elif flavor in seen_flavors:
            problems.append(f"two assets claim the {flavor} flavor")
        else:
            seen_flavors.add(flavor)
        if not isinstance(size, int) or size <= 0:
            problems.append(f"{name or '(unnamed asset)'} has no usable size ({size!r})")
        if not HEX64.fullmatch(sha256):
            problems.append(f"{name or '(unnamed asset)'} has no valid SHA-256 digest")
        asset_lines.append((name, flavor, size, sha256))
    for flavor in FLAVORS:
        if flavor not in seen_flavors:
            problems.append(f"the manifest has no {flavor} APK")

    lines.append("StreamLine Cinema release check")
    lines.append(f"repository : {manifest.get('repository') or repository}")
    lines.append(f"release    : {manifest.get('releaseName') or f'{version} (build {build})'}")
    lines.append(f"tag        : {tag}")
    lines.append(f"build      : {build}")
    lines.append(f"published  : {published or 'unknown'}")
    lines.append(f"package    : {manifest.get('package') or package}")
    for digest in certificates or ["(none)"]:
        verdict = "matches the pin" if pinned and digest in pinned else "does not match the pin"
        lines.append(f"certificate: {short_digest(digest)} ({verdict})")
    lines.append("assets     :")
    for name, flavor, size, sha256 in asset_lines:
        lines.append(
            f"  {name}  [{flavor}]  {format_size(size)}  sha256 {short_digest(sha256) or '(none)'}"
        )
    if not asset_lines:
        lines.append("  (none)")
    return lines, problems


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tag", help="release tag to read (default: the latest release)")
    parser.add_argument("--manifest", help="read a manifest file instead of downloading one")
    parser.add_argument("--repo", help="owner/name (default: repository in release-config.json)")
    args = parser.parse_args(argv)

    config = load_json(CONFIG_FILE)
    if args.manifest:
        manifest = load_json(args.manifest)
    else:
        repository = args.repo or config.get("repository")
        if not repository:
            fail("no repository: pass --repo or set repository in release-config.json")
        manifest = fetch_manifest(manifest_url(repository, args.tag))

    lines, problems = check(manifest, config)
    print("\n".join(lines))
    if problems:
        for problem in problems:
            print(f"error: {problem}", file=sys.stderr)
        raise SystemExit(1)
    print(f"OK: {manifest.get('tag')} (build {manifest.get('build')}), signed with the pinned certificate")


if __name__ == "__main__":
    main(sys.argv[1:])
