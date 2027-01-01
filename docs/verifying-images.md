# Verifying the images

The Security Shepherd Tomcat image is published in two places:

- Docker Hub, as [`owasp/security-shepherd`](https://hub.docker.com/r/owasp/security-shepherd)
- GitHub's container registry, as [`ghcr.io/owasp/security-shepherd`](https://github.com/OWASP/SecurityShepherd/pkgs/container/security-shepherd)

Both are built from the same commit, but they are separate builds. So **the two have different digests, and the checks for one don't work on the other**. Follow the section for the registry you pulled the image from:

- [The image on Docker Hub](#the-image-on-docker-hub)
- [The image on GitHub](#the-image-on-github)

| | Docker Hub | GitHub |
| --- | --- | --- |
| Signed build provenance | Yes | Yes |
| SBOM | Yes, in the image, SPDX | Yes, signed separately, CycloneDX |
| VEX document attached | Yes | No, use [the file in the repository](vulnerability-management.md#scan-an-image-yourself) |
| Built and signed by | `release-docker-hub-build.yml` | `release-build.yml` |

Both are signed with [GitHub artifact attestations](https://docs.github.com/en/actions/concepts/security/artifact-attestations). To check either one you need Docker and the [GitHub CLI](https://cli.github.com/), logged in with any GitHub account (`gh auth login`).

If you downloaded a file from the [releases page](https://github.com/OWASP/SecurityShepherd/releases) instead, go to [The Android app](#the-android-app) or [The WAR](#the-war). To scan an image for known vulnerabilities, see [Vulnerability management](vulnerability-management.md).

## Image tags

| Tag | What it is |
| --- | --- |
| `X.Y.Z`, e.g. `4.0.0` | A release. Never changes once published. |
| `latest` | The newest release. Moves with each release. |
| `X.Y.Z-SNAPSHOT`, e.g. `4.1.0-SNAPSHOT` | The latest `dev` build of the version in progress. Moves with each push to `dev`. |
| `dev` | The latest `dev` build. Moves with each push to `dev`. |

Snapshot and `dev` images are untested pre-releases. For anything you rely on, use a release tag.

Images from 4.0.0 on, and `dev` and snapshot builds, run natively on `linux/amd64` and `linux/arm64`, including Apple Silicon. The older images (`3.0`, `3.1`, and `latest` until 4.0.0 is released) are `linux/amd64` only, and have none of the SBOM, provenance or signature described below. They are only on Docker Hub.

On GitHub, the [package's page](https://github.com/OWASP/SecurityShepherd/pkgs/container/security-shepherd) also lists `sha256-…` tags. These are the image's signatures and SBOMs, not images. GitHub often shows one as the latest version and puts it in the `docker pull` command, so use a tag from the table above instead.

## Choose the image to check

The commands for both registries use these two variables, so set them first:

```bash
# A release: the tag, and the git tag it was built from
TAG=4.0.0
REF=refs/tags/4.0.0

# Or, to check a snapshot / dev build instead, uncomment these two lines
# TAG=4.0.0-SNAPSHOT
# REF=refs/heads/dev
```

## The image on Docker Hub

### Verify where the Docker Hub image came from

This is the check that matters:

```bash
IMAGE=docker.io/owasp/security-shepherd

# The digest of the image index, which covers every platform and is what's signed
DIGEST=$(docker buildx imagetools inspect "$IMAGE:$TAG" --format '{{ .Manifest.Digest }}')

# Proves the image was built from OWASP/SecurityShepherd by its Docker Hub workflow, from $REF.
# --signer-workflow rejects anything signed by another workflow, even one in this repository.
# Add --format json to see the whole provenance: the commit and the Actions run that built it.
gh attestation verify "oci://$IMAGE@$DIGEST" \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-docker-hub-build.yml \
  --source-ref "$REF"
```

The attestation is stored with GitHub and beside the image. Add `--bundle-from-oci` to read the copy beside the image. The image is built and signed in a reusable workflow, [`release-docker-hub-build.yml`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/release-docker-hub-build.yml), that the workflow starting the build can't change. That makes the attestation [SLSA Build Level 3](https://slsa.dev/spec/v1.2/build-track-basics).

### See what's in the Docker Hub image

Docker's build tools put an SBOM and a detailed provenance in the image for each platform. They have no signature of their own, but the digest you verified covers them, so read them from that digest:

```bash
ARCH=amd64   # or arm64

# The SBOM, in SPDX format: the packages and libraries in the image
docker buildx imagetools inspect "$IMAGE@$DIGEST" \
  --format "{{ json (index .SBOM \"linux/$ARCH\").SPDX }}" > "shepherd-$TAG.spdx.json"

# The provenance: the commit, base image, Dockerfile and build arguments
docker buildx imagetools inspect "$IMAGE@$DIGEST" \
  --format "{{ json (index .Provenance \"linux/$ARCH\").SLSA }}"
```

Docker's SBOM generator guesses the names of some of Tomcat's libraries, such as `org.apache.tomcat-catalina/catalina` for `org.apache.tomcat/tomcat-catalina`. A scanner that relies on those names can miss vulnerabilities in Tomcat, so scan the image itself as well.

### Run the Docker Hub image you checked

A tag can move. A digest can't, so run the digest you verified:

```bash
docker run --rm -p 8443:8443 "$IMAGE@$DIGEST"
```

## The image on GitHub

### Verify where the GitHub image came from

This is the check that matters:

```bash
IMAGE=ghcr.io/owasp/security-shepherd

# The digest of the image index, which covers every platform and is what's signed
DIGEST=$(docker buildx imagetools inspect "$IMAGE:$TAG" --format '{{ .Manifest.Digest }}')

# Proves the image was built from OWASP/SecurityShepherd by its release workflow, from $REF.
# --signer-workflow rejects anything signed by another workflow, even one in this repository.
# Add --format json to see the whole provenance: the commit and the Actions run that built it.
gh attestation verify "oci://$IMAGE@$DIGEST" \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref "$REF"
```

The attestation is stored with GitHub and beside the image. Add `--bundle-from-oci` to read the copy beside the image. The image is built and signed in a reusable workflow, [`release-build.yml`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/release-build.yml), that the workflow starting the build can't change. That makes the attestation [SLSA Build Level 3](https://slsa.dev/spec/v1.2/build-track-basics).

### See what's in the GitHub image

Each platform has its own SBOM in [CycloneDX](https://cyclonedx.org/) format, signed for that platform's image. It lists the Ubuntu packages, the Java runtime, Tomcat, and the libraries in the Security Shepherd WAR.

```bash
# The amd64 image. Use "arm64" for the ARM image.
PLATFORM_DIGEST=$(docker buildx imagetools inspect "$IMAGE@$DIGEST" \
  --format '{{range .Manifest.Manifests}}{{if eq .Platform.Architecture "amd64"}}{{.Digest}}{{end}}{{end}}')

# Checks the SBOM's signature, and saves the SBOM to use with other tools
gh attestation verify "oci://$IMAGE@$PLATFORM_DIGEST" \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref "$REF" \
  --predicate-type https://cyclonedx.org/bom \
  --format json --jq '.[0].verificationResult.statement.predicate' > "shepherd-$TAG.cdx.json"

# List what's in it (https://jqlang.org/)
jq -r '.components[] | "\(.name) \(.version)"' "shepherd-$TAG.cdx.json"
```

### Run the GitHub image you checked

A tag can move. A digest can't, so run the digest you verified:

```bash
docker run --rm -p 8443:8443 "$IMAGE@$DIGEST"
```

## Run the full application

The image ships no TLS key: on its first start it generates its own self-signed certificate, so expect a browser warning at `https://localhost:8443`. For the full stack with its databases, see [Getting started](getting-started.md).

## Files from the releases page

### The Android app

The APK on the [releases page](https://github.com/OWASP/SecurityShepherd/releases) has a signed build provenance, a [GitHub artifact attestation](https://docs.github.com/en/actions/concepts/security/artifact-attestations). You need the [GitHub CLI](https://cli.github.com/), logged in with any GitHub account (`gh auth login`). Check it in the folder you downloaded it to:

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

### The WAR's SBOM

The WAR's software bill of materials (SBOM) is on the [releases page](https://github.com/OWASP/SecurityShepherd/releases), as `SecurityShepherd-X.Y.Z.cdx.json`. That file isn't signed itself: the signed copy is attached to the WAR. This checks the signature and saves the signed copy, so use it instead of the download if you need to be sure of it:

```bash
gh attestation verify SecurityShepherd-4.0.0.war \
  --repo OWASP/SecurityShepherd \
  --signer-workflow OWASP/SecurityShepherd/.github/workflows/release-build.yml \
  --source-ref refs/tags/4.0.0 \
  --predicate-type https://cyclonedx.org/bom \
  --format json --jq '.[0].verificationResult.statement.predicate' > SecurityShepherd-4.0.0.signed.cdx.json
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

To download in a browser instead, open the latest successful run for `dev` of [Release](https://github.com/OWASP/SecurityShepherd/actions/workflows/release.yml?query=branch%3Adev+event%3Apush+is%3Asuccess) or [Release Android App](https://github.com/OWASP/SecurityShepherd/actions/workflows/release-mobile.yml?query=branch%3Adev+event%3Apush+is%3Asuccess). Under **Artifacts**, download `security_shepherd_war` or `mobile_release_apk`, unzip it, and check the file inside with the same `gh attestation verify` command.
