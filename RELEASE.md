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
3. Push to `main`. The job plans the release, stops if `v<version>` is already published, builds both flavors, runs the signature gate and creates the release marked **Latest**.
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
2. `signing.certificateSha256` in [release-config.json](release-config.json), when it is non-empty — this is the independent anchor and always wins a mismatch against the manifest.

When neither records a certificate (the first automated release), the gate logs a warning and adopts the certificate the build was signed with, recording it in the new manifest. Pin it right after that release so later runs do not depend on the manifest alone:

```bash
apksigner verify --print-certs Cinema<ddMMyy>v<version>.apk | grep 'SHA-256 digest'
```

Put the lowercase digest, colons removed, into `signing.certificateSha256` in `release-config.json`. A mismatch is never resolved by deleting the list or republishing: it means the build used a different keystore, and the fix is to sign with the original key.

The releases are currently signed with the public Android debug key (`~/.android/debug.keystore`, `CN=Android Debug`). The gate guarantees continuity — the same key as every earlier release — not secrecy: anyone holding that keystore can sign a build the gate would accept. Move `signingConfigs.release` in [app/build.gradle.kts](app/build.gradle.kts) to a private keystore to close that, and expect the gate to reject the first release after the switch until `signing.certificateSha256` is updated deliberately.

## Files

| File | Role |
| --- | --- |
| [release-config.json](release-config.json) | Tag and title formats, package, SDK packages the workflow installs, pinned certificate |
| [.release-manifest.json](.release-manifest.json) | Seed record of the last published release; each release attaches its own copy, which the next run downloads and trusts |
| [.github/workflows/release.yml](.github/workflows/release.yml) | Plan → build both flavors → gate → publish |
| [.github/scripts/release_gate.py](.github/scripts/release_gate.py) | `plan` and `check` |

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
