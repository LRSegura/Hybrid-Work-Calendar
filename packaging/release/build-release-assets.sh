#!/usr/bin/env bash
# Builds every file of a release with the Linux packaging scripts and collects it outside target/:
#
#   hybrid-work-calendar_<version>_<architecture>.deb        Debian package
#   hybrid-work-calendar_<version>_linux_<architecture>.tar.gz  portable application image
#   hybrid-work-calendar-<version>.jar                        executable JAR (needs Java 25)
#   SHA256SUMS                                                SHA-256 of the three files above
#
# Usage: packaging/release/build-release-assets.sh [output-dir]   (default: dist/)
#
# It builds whatever version pom.xml declares, SNAPSHOT included, so it also serves for dry runs:
# validate-release-version.sh decides whether a version may be released. Both packaging scripts run
# "mvn clean verify", which deletes target/, so each result is copied away before the next build.
# Only the files named above are replaced in the output folder; nothing else in it is removed.

source "$(dirname "${BASH_SOURCE[0]}")/../linux/common.sh"

readonly RELEASE_DIR="$PACKAGING_DIR/../release"

(( $# <= 1 )) || fail "Usage: $0 [output-dir]"
output_dir="$(realpath --canonicalize-missing -- "${1:-$PROJECT_DIR/dist}")"
case "$output_dir/" in
    "$TARGET_DIR"/*) fail "The output folder must be outside $TARGET_DIR, which every build deletes." ;;
esac
mkdir -p -- "$output_dir"

require_command dpkg "Install it with: sudo apt install dpkg"
require_command sha256sum "Install it with: sudo apt install coreutils"
architecture="$(dpkg --print-architecture)"

# Reads the version of the last build, which Maven records next to the JAR.
built_version() {
    local properties="$TARGET_DIR/maven-archiver/pom.properties"
    [[ -f "$properties" ]] || fail "The build did not create $properties."
    sed -n 's/^version=//p' "$properties"
}

rm -f -- "$output_dir/$PACKAGE_NAME"[_-]*.deb "$output_dir/$PACKAGE_NAME"[_-]*.tar.gz \
    "$output_dir/$PACKAGE_NAME"[_-]*.jar "$output_dir/SHA256SUMS"

info "Release step 1 of 3: native application image and portable archive"
"$PACKAGING_DIR/build-app-image.sh"
version="$(built_version)"
[[ -n "$version" ]] || fail "The build did not record its version."
archive="${PACKAGE_NAME}_${version}_linux_${architecture}.tar.gz"
# The archive holds the image folder exactly as jpackage made it ("Hybrid Work Calendar/" with
# bin/, lib/app/ and lib/runtime/), with its permissions, owned by root as in the Debian package.
tar --create --gzip --file "$output_dir/$archive" --directory "$WORK_DIR/app-image" \
    --sort=name --owner=0 --group=0 --numeric-owner -- "$APP_NAME"
info "Created $archive"

info "Release step 2 of 3: Debian package and executable JAR"
"$PACKAGING_DIR/build-deb.sh"
[[ "$(built_version)" == "$version" ]] || fail "The second build reports version $(built_version) instead of $version."
shopt -s nullglob
packages=("$WORK_DIR/deb"/*.deb)
shopt -u nullglob
(( ${#packages[@]} == 1 )) || fail "Expected exactly one Debian package in $WORK_DIR/deb."
package="${PACKAGE_NAME}_${version}_${architecture}.deb"
cp -- "${packages[0]}" "$output_dir/$package"
# The JAR of this build is the one inside the Debian package.
jar="$PACKAGE_NAME-$version.jar"
cp -- "$TARGET_DIR/$jar" "$output_dir/$jar"
info "Created $package and $jar"

info "Release step 3 of 3: checksums and verification"
(cd "$output_dir" && sha256sum -- "$package" "$archive" "$jar" > SHA256SUMS)
"$RELEASE_DIR/verify-release-assets.sh" "$output_dir" "$version"
info "Release files for version $version are in $output_dir"
