# Verifying the images

The Security Shepherd Tomcat image is published to Docker Hub as [`owasp/security-shepherd`](https://hub.docker.com/r/owasp/security-shepherd), and to GitHub's container registry as [`ghcr.io/owasp/security-shepherd`](https://github.com/OWASP/SecurityShepherd/pkgs/container/security-shepherd). Both have the same images, with the same digests and signatures. This page shows how to check where an image came from and what's inside it, before you run it. To scan it for known vulnerabilities, see [Vulnerability management](vulnerability-management.md).

If you downloaded a file from the [releases page](https://github.com/OWASP/SecurityShepherd/releases) instead, go to [The Android app](#the-android-app) or [The WAR](#the-war).

## Image tags

| Tag | What it is |
| --- | --- |
| `X.Y.Z`, e.g. `4.0.0` | A release. Never changes once published. |
| `X.Y`, `X`, `latest` | The newest release in that line. Moves with each release. |
| `X.Y.Z-SNAPSHOT`, e.g. `4.1.0-SNAPSHOT` | The latest `dev` build of the version in progress. Moves with each push to `dev`. |
| `dev` | The latest `dev` build. Moves with each push to `dev`. |

Snapshot and `dev` images are untested pre-releases. For anything you rely on, use a release tag.

Images from 4.0.0 on, and `dev` and snapshot builds, run natively on `linux/amd64` and `linux/arm64`, including Apple Silicon. The older images (`3.0`, `3.1`, and `latest` until 4.0.0 is released) are `linux/amd64` only, and have none of the SBOM, provenance or signature described below. They are only on Docker Hub.

## Choose the image to check

The commands below use these two variables, so set them first:

```bash
# A release: the tag, and the git tag it was built from
TAG=4.0.0
REF=refs/tags/4.0.0

# Or, to check a snapshot / dev build instead, uncomment these two lines
# TAG=4.0.0-SNAPSHOT
# REF=refs/heads/dev
```

The commands on this page check the image on Docker Hub. To check the one on GitHub, replace `docker.io/owasp/security-shepherd` or `owasp/security-shepherd` in them with `ghcr.io/owasp/security-shepherd`.

## 1. Verify where it came from

This is the check that matters. The release workflow signs a [SLSA](https://slsa.dev/) build provenance for every image it pushes, with [GitHub artifact attestations](https://docs.github.com/en/actions/concepts/security/artifact-attestations). It's signed through [Sigstore](https://www.sigstore.dev/) and recorded in its public transparency log. You need the [GitHub CLI](https://cli.github.com/), logged in with any GitHub account (`gh auth login`).

```bash
# Proves the image was built from OWASP/SecurityShepherd by its release workflow, from $REF.
# --signer-workflow rejects anything signed by another workflow, even one in this repository.
gh attestation verify "oci://docker.io/owasp/security-shepherd:$TAG" \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref "$REF"

# Same check, printing the whole provenance: the commit and the Actions run that built the image
gh attestation verify "oci://docker.io/owasp/security-shepherd:$TAG" \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref "$REF" --format json
```

The image is built and signed in a reusable workflow, [`release-build.yml`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/release-build.yml), that the workflow starting the build can't change. That makes the attestation [SLSA Build Level 3](https://slsa.dev/spec/v1.2/build-track-basics).

### The Android app

The APK on the [releases page](https://github.com/OWASP/SecurityShepherd/releases) has the same kind of attestation. Check it in the folder you downloaded it to:

```bash
gh attestation verify SecurityShepherdMobile-4.0.0.apk \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-mobile-build.yml \
  --source-ref refs/tags/4.0.0
```

### The WAR

The WAR on the releases page, for [running Security Shepherd in your own Tomcat](manual-setup.md), has one too. The workflow that builds the image also builds and signs the WAR:

```bash
gh attestation verify SecurityShepherd-4.0.0.war \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref refs/tags/4.0.0
```

### Without a GitHub login

The commands above fetch the signature from GitHub, so they need you to be logged in to the GitHub CLI. Each release from 4.0.0 on also has the signature as a file, named after the APK or the WAR with `.intoto.jsonl` added. Download it to the same folder and pass it with `--bundle`, and no login is needed:

```bash
# The Android app
gh attestation verify SecurityShepherdMobile-4.0.0.apk \
  --bundle SecurityShepherdMobile-4.0.0.apk.intoto.jsonl \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-mobile-build.yml \
  --source-ref refs/tags/4.0.0

# The WAR
gh attestation verify SecurityShepherd-4.0.0.war \
  --bundle SecurityShepherd-4.0.0.war.intoto.jsonl \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref refs/tags/4.0.0
```

### What the result means

`Verification succeeded!` means the file is exactly the one this project's release workflow built for that release. If the check fails, don't install or run the file. Check that the version in the file name matches the one in `--source-ref`, download the file again from the releases page, and try once more. If it still fails, [report it privately](vulnerability-management.md#report-a-vulnerability).

The `.sha256` files on the releases page only show that a download arrived intact. They don't show who built it.

### Snapshot WARs and APKs

To try a change before it's released, you can download the WAR or the Android app that was built when the change reached `dev`. These are untested pre-releases, so use them only for testing. They have the same kind of attestation as a release, but aren't on the releases page: GitHub keeps them with the workflow run that built them for 90 days, and you have to be logged in to download them.

These commands download the latest snapshot with the GitHub CLI and check it. Keep `--event push`, because pull requests build a WAR too, from code that may not have been reviewed.

```bash
# The WAR
RUN=$(gh run list --repo OWASP/SecurityShepherd --workflow release.yml \
  --branch dev --event push --status success --limit 1 \
  --json databaseId --jq '.[0].databaseId')
gh run download "$RUN" --repo OWASP/SecurityShepherd \
  --name security_shepherd_war --dir snapshot-war
gh attestation verify snapshot-war/SecurityShepherd-*.war \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref refs/heads/dev

# The Android app
RUN=$(gh run list --repo OWASP/SecurityShepherd --workflow release-mobile.yml \
  --branch dev --event push --status success --limit 1 \
  --json databaseId --jq '.[0].databaseId')
gh run download "$RUN" --repo OWASP/SecurityShepherd \
  --name mobile_release_apk --dir snapshot-apk
gh attestation verify snapshot-apk/SecurityShepherdMobile-*.apk \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-mobile-build.yml \
  --source-ref refs/heads/dev
```

`--source-ref refs/heads/dev` checks that the file was built from `dev`, so a file from a pull request fails. The app is only rebuilt when it or `pom.xml` changes, so its latest snapshot can be older than the WAR's.

To download in a browser instead, open the latest successful run for `dev` of [Release to Dockerhub](https://github.com/OWASP/SecurityShepherd/actions/workflows/release.yml?query=branch%3Adev+event%3Apush+is%3Asuccess) or [Release Android App](https://github.com/OWASP/SecurityShepherd/actions/workflows/release-mobile.yml?query=branch%3Adev+event%3Apush+is%3Asuccess). Under **Artifacts**, download `security_shepherd_war` or `mobile_release_apk`, unzip it, and check the file inside with the same `gh attestation verify` command.

## 2. See what's inside it (SBOM)

Each image has a signed software bill of materials in [CycloneDX](https://cyclonedx.org/) format. It lists the Ubuntu packages, the Java runtime, Tomcat, and the libraries in the Security Shepherd WAR. Each platform has its own, signed for that platform's image, so look up the platform's digest first:

```bash
# The amd64 image. Use "arm64" for the ARM image.
platform_digest=$(docker buildx imagetools inspect "owasp/security-shepherd:$TAG" \
  --format '{{range .Manifest.Manifests}}{{if eq .Platform.Architecture "amd64"}}{{.Digest}}{{end}}{{end}}')

# Checks the SBOM's signature, and saves the SBOM to use with other tools
gh attestation verify "oci://docker.io/owasp/security-shepherd@$platform_digest" \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref "$REF" \
  --predicate-type https://cyclonedx.org/bom \
  --format json --jq '.[0].verificationResult.statement.predicate' > "shepherd-$TAG.cdx.json"

# List what's in it (https://jqlang.org/)
jq -r '.components[] | "\(.name) \(.version)"' "shepherd-$TAG.cdx.json"
```

The WAR's own SBOM is on the [releases page](https://github.com/OWASP/SecurityShepherd/releases), as `SecurityShepherd-X.Y.Z.cdx.json`. That file isn't signed itself: the signed copy is attached to the WAR. This checks the signature and saves the signed copy, so use it instead of the download if you need to be sure of it:

```bash
gh attestation verify SecurityShepherd-4.0.0.war \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref refs/tags/4.0.0 \
  --predicate-type https://cyclonedx.org/bom \
  --format json --jq '.[0].verificationResult.statement.predicate' > SecurityShepherd-4.0.0.signed.cdx.json
```

## 3. See how it was built

```bash
# BuildKit's provenance for the amd64 image: base image, Dockerfile, build arguments.
# Stored next to the image but not signed, so it shows how the image says it
# was built. The check in step 1 is the one that proves it.
docker buildx imagetools inspect "owasp/security-shepherd:$TAG" \
  --format '{{ json (index .Provenance "linux/amd64").SLSA }}'
```

## 4. Run exactly what you checked

A tag can move. A digest can't, so verify the digest and run the same one.

```bash
# The tag's digest. For a multi-platform image it's the image index, which covers every platform
# and is what's signed. A single platform's digest only has its signed SBOM.
digest=$(docker buildx imagetools inspect "owasp/security-shepherd:$TAG" --format '{{ .Manifest.Digest }}')

# Verify it, then run it by digest
gh attestation verify "oci://docker.io/owasp/security-shepherd@$digest" \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref "$REF"
docker run --rm -p 8443:8443 "owasp/security-shepherd@$digest"
```

The image ships no TLS key: on its first start it generates its own self-signed certificate, so expect a browser warning at `https://localhost:8443`. For the full stack with its databases, see [Getting started](getting-started.md).
