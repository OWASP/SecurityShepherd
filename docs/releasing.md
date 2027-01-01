# Releasing

## Version format

From 4.0.0 on, every version must comply with [Semantic Versioning 2.0.0](https://semver.org/) (SemVer). Always write it in full with no prefix: `4.0.0`, not `4.0` or `v4.0.0`.

- Releases are tagged as plain `MAJOR.MINOR.PATCH`, e.g. `4.0.0`, `4.0.1`, `4.1.0`. Don't use a `v` prefix, pre-release suffixes (`-rc.1`) or build metadata (`+build.1`).
- A release's Docker image is tagged with the same full version, and `latest`. Don't add shorter tags such as `4.0` or `4`: they move between releases, and the web app has to match the version of the database images.
- `dev` always carries a `-SNAPSHOT` version in `pom.xml` (e.g. `4.1.0-SNAPSHOT`). Snapshot versions are never tagged in git, but `dev` builds publish them as Docker image tags (see [Docker images](#docker-images)), and keep a signed [WAR and APK](verifying-images.md#snapshot-wars-and-apks) with the workflow run.
- Bump the version by the kind of change since the last release:
  - **MAJOR**: breaking changes, e.g. a new minimum Tomcat or Java version, removed features, or config and database changes that need manual migration.
  - **MINOR**: new modules, challenges or features that are backwards compatible.
  - **PATCH**: backwards-compatible bug fixes only.

Releases before 4.0.0 predate this rule, so they keep their names and tags (`2.3`, `2.4`, `v3.0`, `v3.1`).

## Docker images

Every push to `dev` publishes the `owasp/security-shepherd` image as `dev` and as the snapshot version in `pom.xml`, e.g. `4.1.0-SNAPSHOT`. Both tags move with each push. When `dev` starts the next snapshot, the previous snapshot tag stays on the last build of that version. Releases are published by the tag push described in [Release steps](#release-steps).

The image is built for `linux/amd64` and `linux/arm64` and pushed as one multi-platform image. The runner is amd64, so the arm64 image is built under QEMU emulation, which makes its `RUN` steps slower. Pull requests build both platforms too, so a Dockerfile change that breaks either one fails before it is merged.

Each registry's image is a separate build with its own workflow, and neither depends on the other. They have different digests and [are verified separately](verifying-images.md). Each follows its registry's own guidance, so if that changes, change its workflow only. Don't copy an image between them.

| | Docker Hub | GitHub's container registry |
| --- | --- | --- |
| Started by | `release-docker-hub.yml` | `release.yml` |
| Built, signed and published by | `release-docker-hub-build.yml` | `release-build.yml` |
| Provenance and SBOM | Made by BuildKit and kept in the image, as in [Docker's guide](https://docs.docker.com/build/ci/github-actions/attestations/#use-individual-actions) | Signed with `actions/attest` and pushed beside the image, as in [GitHub's guide](https://docs.github.com/en/actions/how-tos/secure-your-work/use-artifact-attestations/use-artifact-attestations) |
| Signature | `actions/attest`, as in [GitHub's guide for Docker Hub](https://docs.github.com/en/actions/tutorials/publish-packages/publish-docker-images#publishing-images-to-docker-hub) | `actions/attest` |
| VEX | Attached with Docker Scout, as in [Docker's guide](https://docs.docker.com/scout/how-tos/create-exceptions-vex/) | Not attached: GitHub doesn't document it |

What the two images have in common is set once. [`build-image`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/actions/build-image/action.yml) holds the tags, labels, platforms and build arguments, and [`project-version`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/actions/project-version/action.yml) reads the version and checks it against the release tag. Both workflows use them, so change those things there. Only what differs, such as the provenance, SBOM, signing and sign-in, belongs in a registry's own workflow. The steps that check and push the image are in both, because the jobs with credentials don't check out the repository: when you change them in one, change them in the other.

The Dockerfile builds the WAR, so an image needs nothing but the commit. Both workflows give it the commit's time, so every build of a commit makes the same WAR.

Before a release, scan the `dev` image with Docker Scout, Trivy and Grype. Fix each finding that affects Security Shepherd in the image. For one that doesn't, add a `not_affected` statement with its justification to [`.vex/security-shepherd.openvex.json`](https://github.com/OWASP/SecurityShepherd/blob/dev/.vex/security-shepherd.openvex.json), and bump the document's `version` and `timestamp`. [Vulnerability management](vulnerability-management.md#scan-an-image-yourself) shows how users apply it.

Users scan released images with the latest copy of that file, so keep the statements that cover a [supported release](https://github.com/OWASP/SecurityShepherd/blob/dev/SECURITY.md#supported-versions), and add new ones beside them. Remove a statement only when no supported release contains the component version it names, or when it turns out to be wrong.

### How the workflows contain a breach

Both build workflows are reusable workflows, which the workflow that starts them can't change. GitHub asks for that for [SLSA Build Level 3](https://docs.github.com/en/actions/how-tos/secure-your-work/use-artifact-attestations/increase-security-rating), so don't move their steps into `release.yml` or `release-docker-hub.yml`. The jobs that run code from the repository have no credentials, and the jobs with credentials run nothing from it.

When you change either build workflow:

- Never give credentials to a job that runs code from the repository. A job's permissions apply on pull requests from branches in this repository too, even when the steps that use them are skipped.
- Never add `always()`, `!cancelled()` or `continue-on-error`, which let a run carry on after a failure.
- Don't use the Actions cache, because another run could have changed what is in it.

This can't contain a breach of the build itself, such as a malicious dependency: the image would be signed and published like any other. A signature proves where an image came from, not that it is safe.

### GitHub's container registry

| Jobs | Credentials | Runs code from the repository |
| --- | --- | --- |
| `build`, `build-image`, `sboms` | None | Yes |
| `attest-war` | The signing identity (`id-token: write`) | No |
| `publish-ghcr` | The signing identity and `packages: write` | No |

Nothing is signed or published until every build and SBOM check has passed. `publish-ghcr` pushes the image without a tag, because `push-to-registry` needs the image to be there, then attests it, and tags it last. If anything fails before that, the tags still point to the previous image.

The registry lists each attestation as a `sha256-` tag on the [package's page](https://github.com/OWASP/SecurityShepherd/pkgs/container/security-shepherd). That's expected.

GitHub creates the package on the first push, as private. Someone with admin access to it then has to make it public once, in the package's settings under **Danger Zone**.

### Docker Hub

| Jobs | Credentials | Runs code from the repository |
| --- | --- | --- |
| `settings`, `build-image` | None | Yes |
| `publish` | The signing identity and the Docker Hub token | No |
| `attach-vex` | The Docker Hub token | No |

`publish` pushes the image without a tag, signs it, attaches the signature, and tags it last. If anything fails before that, the tags still point to the previous image. The signature covers the image index, which names BuildKit's provenance and SBOM by their digests.

`attach-vex` then attaches [`.vex/security-shepherd.openvex.json`](https://github.com/OWASP/SecurityShepherd/blob/dev/.vex/security-shepherd.openvex.json). Docker Scout can only attach it to an image that has a tag. If this job fails, the image is signed and published but has no VEX, so re-run the job. Scanners match a VEX statement to an image by its address, so each statement names the image in both registries.

The SBOM generator is pinned in the workflow. Dependabot doesn't update it, so change its version and digest by hand.

### Docker Hub credentials

The repository's `docker-hub` environment holds the token as the secret `DOCKERHUB_TOKEN` and the account name as the variable `DOCKERHUB_USERNAME`. It accepts only runs for `dev`, `master` and release tags. Don't add the token as a repository secret: a workflow on any branch can read those, so anyone who can push a branch could take it.

A job that logs in to Docker Hub has to name the environment. Pull requests can't use it, so such a job must not run for them.

To replace the token, create a new one on Docker Hub, update the environment's secret, check that the next push to `dev` publishes the image, and then delete the old token.

### Docker Hub overview

The overview on the [Docker Hub page](https://hub.docker.com/r/owasp/security-shepherd) is [`docker-hub-overview.md`](https://github.com/OWASP/SecurityShepherd/blob/dev/docs/docker-hub-overview.md), and its short description is set in [`release-docker-hub.yml`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/release-docker-hub.yml). The `docker-hub-description` job publishes both on each release tag, after the images are pushed. Edits on `dev` don't reach Docker Hub until the next release, and an edit made on Docker Hub itself is overwritten by it.

Docker Hub renders the overview on its own, so use absolute links, pointing at `master`. It is limited to 25,000 bytes, and the short description to 100. The job needs the Docker Hub account behind `DOCKERHUB_USERNAME` to have Admin on the repository, and `DOCKERHUB_TOKEN` to be a personal access token with read/write/delete scope.

## WAR

People who run Security Shepherd in their own Tomcat, as in [Manual setup](manual-setup.md), download the WAR from the GitHub release. `release-build.yml` builds it, writes its checksum and signs a SLSA build provenance attestation for it. It's the same file as the one in the image on `ghcr.io`, which the `sboms` job checks. The run keeps the WAR and its checksum as the artifact `security_shepherd_war`. For a release tag, `release.yml`'s `draft-release` job attaches them to a draft GitHub release, with the WAR's [SBOM](#sboms) and its signature file (`.intoto.jsonl`). The signature file is a copy of the attestation, which the job downloads from GitHub and checks first.

The Android app's workflow attaches its files to the same draft. Whichever runs first creates it. The two `draft-release` jobs share a concurrency group so that they never run at once and create a draft each, so keep the group's name the same in both.

## SBOMs

The release workflow publishes a [CycloneDX](https://cyclonedx.org/) SBOM for the WAR, on the GitHub release, and one for each platform's image on `ghcr.io`. The image on Docker Hub has BuildKit's SBOM instead. The `sboms` job builds them with [`build-sbom.sh`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/scripts/build-sbom.sh), taking each part from the tool that gets it right:

| Part | Source |
| --- | --- |
| Libraries in the WAR | The CycloneDX Maven plugin, which writes `target/bom.json` in every build |
| Code in the WAR that Maven doesn't know about | [`.sbom/bundled-code.cdx.json`](https://github.com/OWASP/SecurityShepherd/blob/dev/.sbom/bundled-code.cdx.json), kept by hand |
| Tomcat's libraries, and the `pebble` binary from the base image | Trivy |
| Ubuntu packages and the Java runtime | Syft |

The image's SBOM includes everything in the WAR's. The job fails if the image has another WAR, if the WAR's libraries don't match what Trivy finds in it, if a copied file doesn't match its hash in the hand-kept file, or if a component is listed twice. Pull requests that change the images, `pom.xml` or the copied JavaScript run it too, without publishing.

Update the hand-kept file when you:

- replace a library in `src/main/webapp/js/`: change its version, file name and SHA-256 hash;
- update `angus-mail`: change the version of the five libraries packed inside it;
- copy other third-party code into the repository: add it. No check can find this for you.

`attest-war` signs the WAR's SBOM, and `publish-ghcr` signs each image's SBOM for that platform's digest. Never sign one for the image index, or attach the WAR's SBOM to an image: a scanner that looks for an SBOM there could use an incomplete one instead of scanning the image.

Dependabot updates the actions that install Syft and Trivy, but not the versions of Trivy and `cyclonedx-cli` set in the job. To update `cyclonedx-cli`, change its version and its SHA-256, which GitHub shows next to the file on the [release](https://github.com/CycloneDX/cyclonedx-cli/releases).

## Android app

The [Release Android App](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/release-mobile.yml) workflow builds the app's release APK, signs it, and signs a SLSA build provenance attestation for it. It runs for release tags, and for pushes to `dev` that change the app or `pom.xml`. The run keeps the signed APK and its checksum as the artifact `mobile_release_apk`. For a release tag it also attaches both files, and the APK's signature file (`.intoto.jsonl`), to a draft GitHub release. Pull requests only build the APK, unsigned.

The app takes its version from `pom.xml`, so there is nothing to change in `mobile/` for a release. The workflow fails if the tag doesn't match.

The steps are in the reusable workflow [`release-mobile-build.yml`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/release-mobile-build.yml), and each job has only the access it needs. Keep it that way: `build` runs Gradle and must never get a secret, `sign` holds the signing key and must never check out the repository or run anything from it, and `attest` runs only the attest step.

### App signing key

Android only installs an update that is signed with the same key as the installed app. If the key is lost, everyone has to uninstall the app before they can install a new version. If it leaks, someone else can sign an app that installs over ours. So:

- Use the same key for every release, and only for this app.
- Keep a backup of the key file and its password in a password manager that at least two repository admins can open.
- Never commit the key, or send it by email or chat.

The repository's `mobile-signing` environment holds:

| Name | Kind | Value |
|---|---|---|
| `MOBILE_KEYSTORE` | Secret | The key file, Base64-encoded |
| `MOBILE_KEYSTORE_PASSWORD` | Secret | The key file's password |
| `MOBILE_SIGNING_CERT_SHA256` | Variable | The certificate's SHA-256 fingerprint, in lower case without colons. Signing fails if the key doesn't match it. |

It accepts only runs for `dev` and release tags. Don't add the key as a repository secret: a workflow on any branch can read those.

To set it up, a repository admin:

1. Creates the environment in the repository's settings, under **Environments**, **before** the workflow first runs. GitHub creates a missing environment by itself, without any restrictions. Under **Deployment branches and tags**, choose **Selected branches and tags** and add the branch `dev` and the tag `*.*.*`.
2. Creates the key on their own computer, outside the repository. `keytool` comes with the JDK, and asks for a password:
   ```bash
   keytool -genkeypair -storetype PKCS12 -keystore shepherd-mobile.p12 -alias shepherd-mobile -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=OWASP Security Shepherd, O=OWASP Foundation"
   ```
3. Shows the certificate's fingerprint, on the `SHA256:` line, and adds it to the environment as `MOBILE_SIGNING_CERT_SHA256`, in lower case without the colons:
   ```bash
   keytool -list -v -keystore shepherd-mobile.p12
   ```
4. Adds the two secrets, with the [GitHub CLI](https://cli.github.com/). The second command asks for the password:
   ```bash
   base64 < shepherd-mobile.p12 | gh secret set MOBILE_KEYSTORE --env mobile-signing --repo OWASP/SecurityShepherd
   gh secret set MOBILE_KEYSTORE_PASSWORD --env mobile-signing --repo OWASP/SecurityShepherd
   ```
5. Backs up the key file and its password, and deletes the file from their computer.

## Tag rules

Repository rulesets enforce the following for tags:

- New tags must match `^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$`.
- Only repository admins can create tags.
- Tags can't be deleted or moved once pushed, so check the commit before tagging.

## Release steps

1. **Set the release version on `dev`.** In a normal PR to `dev`, change `pom.xml` from `X.Y.Z-SNAPSHOT` to `X.Y.Z`. The version change has to land on `dev`, not only in the release PR, so that `dev` and `master` don't drift apart. Check that [`docker-hub-overview.md`](https://github.com/OWASP/SecurityShepherd/blob/dev/docs/docker-hub-overview.md) still describes the release, because the tag push publishes it.
2. **For 4.0.0 only, move the documentation site to `master`.** Until 4.0.0 the [Docs](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/docs.yml) workflow publishes the site from `dev`. In a PR to `dev`, change `dev` to `master` in its `push` branches and in the `deploy` job's `if`, and remove the "in development" announcement (`zensical-overrides/` and `custom_dir` in `zensical.toml`). Once that PR is merged, a repository admin changes the `github-pages` environment's deployment branch from `dev` to `master`, so the release PR's merge publishes the site from `master`. Delete this step afterwards.
3. **Open the release PR from `dev` to `master`** and merge it with a merge commit. `master` only allows merge commits.
4. **Tag the merge commit on `master`**:
   ```bash
   git fetch origin master
   git tag -a X.Y.Z origin/master -m "Security Shepherd X.Y.Z"
   git push origin X.Y.Z
   ```
   The tag push runs three workflows. The first two fail if the tag doesn't match the `pom.xml` version:
   - [Release](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/release.yml) publishes the image as `X.Y.Z` and `latest` on [GitHub's container registry](#githubs-container-registry), and attaches the [WAR](#war) to a draft GitHub release.
   - [Release to Docker Hub](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/release-docker-hub.yml) publishes the image with the same tags on [Docker Hub](#docker-hub), and then the [Docker Hub overview](#docker-hub-overview).
   - [Release Android App](#android-app) builds and signs the APK and attaches it to the same draft.
5. **Publish the GitHub release.** Once all three workflows from step 4 have passed, check that `docker pull ghcr.io/owasp/security-shepherd:X.Y.Z` works without logging in, and that the image from each registry passes its checks in [Verifying the images](verifying-images.md). Then open the draft on the [releases page](https://github.com/OWASP/SecurityShepherd/releases). Check that there is only one draft for the tag, and that the APK, the WAR, their `.sha256` and `.intoto.jsonl` files and the WAR's SBOM (`.cdx.json`) are attached. Then add the [release notes](#release-notes) and publish it. Files can't be added or replaced after that, because the repository has immutable releases turned on. If a file is missing, run the `draft-release` job again in the workflow that attaches it.
6. **Start the next snapshot on `dev`.** In a PR, set `pom.xml` to the next expected version, e.g. `X.(Y+1).0-SNAPSHOT`. If the next release turns out to be only fixes, set the release version in step 1 to the patch version instead.

### Release notes

GitHub lists only the files attached to a release, so the notes have to say where the Docker image is. Start with what changed, then paste this at the end and replace `X.Y.Z`:

````markdown
To run Security Shepherd, follow [Getting started](https://owasp.github.io/SecurityShepherd/getting-started/). It builds and starts everything with Docker Compose.

## Docker image

```
docker pull owasp/security-shepherd:X.Y.Z
```

It's also on GitHub as `ghcr.io/owasp/security-shepherd:X.Y.Z`. This is only the web app. It doesn't work without the MariaDB and MongoDB databases, which Getting started sets up for you.

## Files

- `SecurityShepherd-X.Y.Z.war`: the web app, to [run in your own Tomcat](https://owasp.github.io/SecurityShepherd/manual-setup/)
- `SecurityShepherdMobile-X.Y.Z.apk`: the Android app with the mobile levels. It's vulnerable on purpose, so install it only on an emulator or a test device.

Before you use them, [check that the image and files are genuine](https://owasp.github.io/SecurityShepherd/verifying-images/).
````
