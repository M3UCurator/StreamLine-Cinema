# Releasing StreamLine Cinema

Every release is built, gated and published by `.github/workflows/release.yml` on a push to `main`. The gate refuses to publish an APK whose signing certificate does not match the previously published release, because an APK signed by a different key cannot install over an existing one: it would break every current install and the in-app updater at once.

## Release naming

| Field | Value | Example |
| --- | --- | --- |
| Release title | `<version> (build <number>)` | `12.134 (build 120134)` |
| Tag | `v<version>` — the tag never carries the build number; it stays `v` plus the dotted version | `v12.134` |
| Assets | `Cinema<ddMMyy>v<version>.apk` and `Cinema<ddMMyy>v<version>-allabis.apk` | `Cinema021226v12.134.apk` |
| Manifest | `.release-manifest.json` | — |

`<version>` is the `cinemaIteration` default in [app/build.gradle.kts](app/build.gradle.kts); `<number>` is the `versionCode` the same file derives from it (`major * 10000 + minor`). The in-app updater compares the tag with the installed iteration as numbers, so the tag must never carry a suffix the parser cannot read ahead of the digits.

## Cutting a release

1. Bump `cinemaIteration` in [app/build.gradle.kts](app/build.gradle.kts) (`orElse("12.134")` → the next version). This sets `versionName`, derives `versionCode`, names both APKs and forms the tag.
2. Add the new section to the **top** of [RELEASE_NOTES.md](RELEASE_NOTES.md), headed `# StreamLine Cinema v<version>`. The workflow copies that section into the release body; a missing section publishes with a placeholder and logs a warning.
3. Push to `main`. The job plans the release, stops if `v<version>` is already published, installs the SDK, builds both flavors, runs the signature gate and creates the release marked **Latest**.
4. Check **Settings → About** in the installed app: the updater reads `/releases/latest`, so a release that is not Latest is invisible to it.

Push permission for workflows is required: **Settings → Actions → General → Workflow permissions → Read and write permissions**.

## Signature gate

`python3 .github/scripts/release_gate.py check` runs before `gh release create` and fails the job when:

- an APK does not verify (`apksigner verify --print-certs`), or carries more than one signing certificate;
- the two flavors are not signed by the same certificate;
- the APK's package or `versionCode`/`versionName` is not the one this release claims;
- the asset names are not `Cinema<ddMMyy>v<version>[-allabis].apk`;
- the signing certificate differs from the expected one.

The expected certificate comes from, in order:

1. `.release-manifest.json` downloaded from the previous release (`signingCertificateSha256`), and
2. `signing.certificateSha256` in [release-config.json](release-config.json) — this is the independent anchor and always wins a mismatch against the manifest.

The certificate is pinned, so every release is checked against it even when the previous release's manifest is missing or was itself attached to a release nobody inspected. The pin is the key that signed **every published release** — the debug keystore on the machine that built them:

```
1b5d741a3b11236b43c78f4c5a91135d37ceddd305b5eb9c15aca1c0807da54c
```

A debug keystore is generated per machine, which is the trap this pin exists to catch: a build made anywhere else gets its own `CN=Android Debug` certificate that looks legitimate but cannot install over an existing app. No such key is ever accepted or pinned, and `app/build.gradle.kts` no longer signs with one — it only signs with the keystore supplied for the build.

A mismatch is never resolved by deleting the pin or republishing: it means the build used a different keystore, and the fix is to sign with the original key.

## Signing

The current pin is the **public Android debug key** (`CN=Android Debug`, `~/.android/debug.keystore` on the machine that builds the releases). Every release so far is signed with it, so it is what keeps updates installing over existing installs — but it is public and per-machine: anyone can generate one that looks identical, and a build from a different machine produces a different key. The gate therefore warns on every debug-signed release, fails on any certificate that is not the pinned one, and fails outright when `signing.requirePrivateKey` is `true`.

A GitHub runner has no `~/.android/debug.keystore`, so Gradle generates a fresh one there: CI-built debug-signed releases will not install over existing installs, and the gate refuses them. Supplying a keystore through the secrets below is what makes the release job able to publish at all.

To sign with a private key:

1. Generate and keep a keystore (never commit it):

   ```bash
   keytool -genkeypair -v -keystore cinema-release.jks -alias cinema \
     -keyalg RSA -keysize 4096 -validity 10000
   base64 -w0 cinema-release.jks > cinema-release.jks.b64
   ```

2. Add these repository secrets: `CINEMA_KEYSTORE_BASE64` (the `.b64` file's contents), `CINEMA_KEYSTORE_PASSWORD`, `CINEMA_KEY_ALIAS` (`cinema`) and `CINEMA_KEY_PASSWORD`. `release.yml` decodes them into a temporary file and exports `CINEMA_KEYSTORE_FILE` and friends; `signingConfigs.release` in [app/build.gradle.kts](app/build.gradle.kts) signs only with them: a release build without `CINEMA_KEYSTORE_FILE` fails (`verifyReleaseKeystore`) rather than falling back to a keystore generated on the build machine.

   The release job fails before building when `CINEMA_KEYSTORE_BASE64` is missing, and the message names the certificate it expects. That is deliberate: a runner has no debug keystore to fall back on, so an unconfigured job could only produce an APK nobody can install over the current one.

   Once the keystore is restored, the job reads its certificate with `keytool` (`release_gate.py keystore`) and stops if it is not the pinned one, before either build runs. A wrong or newly generated keystore therefore costs seconds, not an hour of building followed by a refused gate. For the existing installs the secret must hold **the original debug keystore** — base64 of that machine's `~/.android/debug.keystore`, password `android`, alias `androiddebugkey` — whose certificate is `1b5d741a…7da54c`, not a newly generated key.

3. Pin the new certificate and flip the flag in the same commit: replace `certificateSha256` with the new digest (`apksigner verify --print-certs` on a build signed by it), and set `requirePrivateKey` to `true` so a missing or broken secret fails the release.

A new key cannot install over a debug-signed install: existing users must uninstall and reinstall once, and the release notes must say so. The in-app updater refuses the download for the same reason (its signature check fails), which is the intended behaviour — it cannot distinguish a legitimate key change from an attack.

## Continuous integration

[.github/workflows/ci.yml](.github/workflows/ci.yml) runs on every push and pull request: the JVM unit suite (`:app:testDebugUnitTest`) and the release gate's own tests (`.github/scripts/tests`, 27 cases covering version parsing, notes extraction, asset naming, version/package checks, the restored-keystore check, certificate pinning, the debug-key warning and flavor mismatch). The gate tests need no Android SDK — they stand in stub `apksigner` and `aapt2` binaries — so they run in seconds and can be run locally:

```bash
python3 -m unittest discover -s .github/scripts/tests -v
```

## Files

| File | Role |
| --- | --- |
| [release-config.json](release-config.json) | Tag and title formats, package, SDK packages the workflow installs, pinned certificate, private-key requirement |
| [.release-manifest.json](.release-manifest.json) | Seed record of the last published release; each release attaches its own copy, which the next run downloads and trusts |
| [.github/workflows/release.yml](.github/workflows/release.yml) | Plan → install SDK → restore and verify the keystore → build both flavors → gate → publish |
| [.github/workflows/ci.yml](.github/workflows/ci.yml) | Unit suite and gate self-test on every push and pull request |
| [.github/scripts/release_gate.py](.github/scripts/release_gate.py) | `plan`, `keystore` and `check` |
| [.github/scripts/tests](.github/scripts/tests) | The gate's own tests (no SDK needed) |

## Release log

Newest first. Each automated release adds a row on top; the attached `.release-manifest.json` is the authoritative record of what shipped.

| Release | Tag | Assets | Signing certificate |
| --- | --- | --- | --- |
| 12.130 (build 120130) | `v12.130` | `Cinema241126v12.130.apk`, `Cinema241126v12.130-allabis.apk` | `CN=Android Debug` (recorded in RELEASE_NOTES.md) |

## Local dry run

The plan needs no SDK; the check needs `apksigner` and `aapt2` from `build-tools` (`ANDROID_HOME` or `PATH`).

```bash
python3 .github/scripts/release_gate.py plan

./gradlew :app:assembleRelease
./gradlew :app:assembleRelease -PallAbis=true

python3 .github/scripts/release_gate.py check \
  --version 12.134 --build 120134 --tag v12.134 --name "12.134 (build 120134)" \
  --apk "arm=Cinema021226v12.134.apk" \
  --apk "allabis=Cinema021226v12.134-allabis.apk" \
  --manifest-out /tmp/.release-manifest.json \
  --body-out /tmp/release-body.md
```
