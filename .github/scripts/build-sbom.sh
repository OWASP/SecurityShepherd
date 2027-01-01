#!/usr/bin/env bash
# Builds and checks the CycloneDX SBOMs that release-build.yml signs, see docs/releasing.md.
# Needs cyclonedx-cli, jq and trivy, and syft for an image.
#
#   build-sbom.sh war WAR MAVEN_SBOM OUTPUT
#     The WAR: the libraries Maven put in it, and the code in .sbom/bundled-code.cdx.json that
#     Maven doesn't know about.
#
#   build-sbom.sh image IMAGE ARCH VERSION WAR_SBOM OUTPUT
#     The ghcr.io image for one platform: the WAR's SBOM and what the scanners find in the rest of
#     the image. IMAGE is the directory that release-build.yml saves the multi-platform image in, an
#     OCI image layout.
set -euo pipefail

bundled=$(cd "$(dirname "$0")/../.." && pwd)/.sbom/bundled-code.cdx.json
owner='{"name": "OWASP Security Shepherd", "url": ["https://github.com/OWASP/SecurityShepherd"]}'
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

fail() {
  echo "::error::$*"
  exit 1
}

sha256() {
  sha256sum | cut -d' ' -f1
}

merge() {
  cyclonedx merge --output-file "$work/merged.json" --output-version v1_6 --input-files "$@"
}

# The checks that every SBOM has to pass before it is published
check() {
  local repeated
  repeated=$(jq -r '[.components[].purl // empty], [.components[]."bom-ref"]
    | group_by(.)[] | select(length > 1) | first' "$1")
  [ -z "$repeated" ] || fail "$1 lists these more than once: $repeated"
  cyclonedx validate --input-file "$1" --input-version v1_6 --fail-on-errors
}

build_war_sbom() {
  local war=$1 maven=$2 output=$3 file hash

  # A new release of a library copied into the WAR has to be recorded in the hand-kept file too
  while read -r file hash; do
    [ "$(unzip -p "$war" "$file" | sha256)" = "$hash" ] ||
      fail "$file in the WAR doesn't match .sbom/bundled-code.cdx.json. Update its entry there."
  done < <(jq -r '.components[] | select(.evidence)
    | "\(.evidence.occurrences[0].location) \(.hashes[0].content)"' "$bundled")

  # cyclonedx-cli drops the product's own details, so they are put back from Maven's SBOM. The
  # list of libraries is recorded as complete because it is compared with a scan below. Nothing can
  # prove that for the hand-kept list.
  merge "$maven" "$bundled"
  jq --slurpfile maven "$maven" --argjson owner "$owner" --arg hash "$(sha256 < "$war")" '
    $maven[0].metadata.component as $war
    | [$maven[0].components[]."bom-ref"] as $libraries
    | .metadata += {
        lifecycles: [{phase: "build"}],
        manufacturer: $owner,
        supplier: $owner,
        component: ($war + {hashes: [{alg: "SHA-256", content: $hash}]})
      }
    | .components |= map(select(."bom-ref" != $war."bom-ref"))
    | ([.components[]."bom-ref"] - $libraries) as $bundled
    | .dependencies |= map(if .ref == $war."bom-ref" then .dependsOn += $bundled else . end)
    | .dependencies += ($bundled | map({ref: .}))
    | .compositions = [
        {aggregate: "complete", dependencies: $libraries},
        {aggregate: "unknown", dependencies: ([$war."bom-ref"] + $bundled)}
      ]' "$work/merged.json" > "$output"
  check "$output"

  # Trivy finds the libraries in the finished WAR without Maven, so the two lists have to match
  mkdir "$work/war"
  cp "$war" "$work/war/"
  trivy rootfs --cache-backend memory --format cyclonedx --output "$work/scan.json" "$work/war"
  jq -r '.components[].purl // empty | select(startswith("pkg:maven/")) | split("?")[0]' \
    "$output" | sort -u > "$work/listed"
  jq -r '.components[].purl // empty | select(startswith("pkg:maven/")) | split("?")[0]
    | select(startswith("pkg:maven/owaspSecurityShepherd/") | not)' \
    "$work/scan.json" | sort -u > "$work/found"
  diff -u --label "listed in the SBOM" --label "found in the WAR" "$work/listed" "$work/found" ||
    fail "The WAR's SBOM doesn't match the libraries in the WAR. For one packed inside another" \
      "library, update .sbom/bundled-code.cdx.json."
}

build_image_sbom() {
  local image=$1 arch=$2 version=$3 war_sbom=$4 output=$5 kind
  local index manifest digest layer layer_war war_hash=

  # A copy of the layout that lists only this platform's image, so that the scanners can't pick
  # another one
  index=$(jq -er '.manifests[0].digest | ltrimstr("sha256:")' "$image/index.json")
  manifest=$(jq -ec --arg arch "$arch" '.manifests[]
    | select(.platform.os == "linux" and .platform.architecture == $arch)' \
    "$image/blobs/sha256/$index")
  digest="@$(jq -r .digest <<< "$manifest")"
  mkdir "$work/image"
  ln -s "$(cd "$image" && pwd)/blobs" "$work/image/blobs"
  cp "$image/oci-layout" "$work/image/"
  jq -n --argjson manifest "$manifest" '{schemaVersion: 2, manifests: [$manifest]}' \
    > "$work/image/index.json"

  # The Dockerfile builds its own WAR, so make sure that it's the one the WAR's SBOM describes. The
  # last layer with the file has the image's copy.
  while read -r layer; do
    layer_war=$(tar -xzOf "$image/blobs/sha256/${layer#sha256:}" \
      usr/local/tomcat/webapps/ROOT.war 2> /dev/null | sha256) || continue
    war_hash=$layer_war
  done < <(jq -r '.layers[].digest' "$image/blobs/sha256/${digest#@sha256:}")
  [ "$war_hash" = "$(jq -r '.metadata.component.hashes[0].content' "$war_sbom")" ] ||
    fail "The WAR in the $arch image isn't the one in $war_sbom"

  # Syft guesses the Maven group of a jar that doesn't state it, and gets most of Tomcat's wrong.
  # Trivy looks jars up by checksum but doesn't list the Java runtime. So Syft lists the Ubuntu
  # packages and the Java runtime, and Trivy the libraries outside the WAR.
  syft scan "oci-dir:$work/image" --output "cyclonedx-json@1.6=$work/system.json" \
    --select-catalogers "-java-archive-cataloger,-go-module-binary-cataloger,-file"
  trivy image --cache-backend memory --pkg-types library \
    --skip-files usr/local/tomcat/webapps/ROOT.war \
    --format cyclonedx --output "$work/libraries.json" --input "$work/image"

  # The WAR's libraries stay in one flat list with the rest: Trivy doesn't look for
  # vulnerabilities in nested components
  merge "$work/system.json" "$work/libraries.json" "$war_sbom"
  jq --slurpfile war_sbom "$war_sbom" --argjson owner "$owner" --arg version "$version" \
    --arg hash "$(sha256 < "$war_sbom")" \
    --arg purl "pkg:oci/security-shepherd${digest/:/%3A}?arch=$arch&repository_url=ghcr.io%2Fowasp%2Fsecurity-shepherd" '
    $war_sbom[0] as $war
    | $war.metadata.component."bom-ref" as $war_ref
    | [.components[] | select(.type == "container") | ."bom-ref"] as $scanned
    | .components |= map(
        select(.type != "container")
        | if ."bom-ref" == $war_ref then .externalReferences = [{
            type: "bom",
            url: "urn:cdx:\($war.serialNumber | ltrimstr("urn:uuid:"))/\($war.version)",
            comment: "The SBOM of the WAR",
            hashes: [{alg: "SHA-256", content: $hash}]
          }] else . end)
    | .dependencies |= map(select(.ref as $ref | $scanned | index($ref) | not))
    | ([.components[]."bom-ref"] - [.dependencies[].dependsOn[]?]) as $top
    | .dependencies += [{ref: $purl, dependsOn: $top}]
    | .metadata += {
        lifecycles: [{phase: "build"}, {phase: "post-build"}],
        manufacturer: $owner,
        supplier: $owner,
        component: {
          type: "container", "bom-ref": $purl, name: "owasp/security-shepherd",
          version: $version, purl: $purl
        }
      }
    | .compositions = $war.compositions + [{aggregate: "unknown", dependencies: [$purl]}]' \
    "$work/merged.json" > "$output"
  check "$output"

  # A scanner that finds nothing still succeeds, so make sure that each part of the image is there
  for kind in pkg:deb/ubuntu/ pkg:generic/oracle/openjdk@ pkg:golang/ \
    pkg:maven/org.apache.tomcat/tomcat-catalina@ pkg:maven/owaspSecurityShepherd/ pkg:npm/jquery@; do
    jq -e --arg kind "$kind" 'any(.components[]; .purl // "" | startswith($kind))' "$output" \
      > /dev/null || fail "$output has no $kind component"
  done
}

case "${1:-} $#" in
  "war 4") build_war_sbom "${@:2}" ;;
  "image 6") build_image_sbom "${@:2}" ;;
  *) fail "Usage: build-sbom.sh war WAR MAVEN_SBOM OUTPUT | image IMAGE ARCH VERSION WAR_SBOM OUTPUT" ;;
esac
