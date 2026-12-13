#!/usr/bin/env bash
# Checks that a Git tag may publish a release of the given Maven project version. It changes
# nothing: it neither edits pom.xml nor creates tags.
#
# Usage: packaging/release/validate-release-version.sh <tag> <maven-version>
# Example: packaging/release/validate-release-version.sh v0.1.0 "$(packaging/release/project-version.sh)"
#
# A release needs:
#   - a tag v<MAJOR>.<MINOR>.<PATCH> (Semantic Versioning, without pre-release or build suffixes);
#   - a project version that is not a -SNAPSHOT and equals the tag without its "v";
#   - an entry "## [<version>] - <YYYY-MM-DD>" in CHANGELOG.md.

source "$(dirname "${BASH_SOURCE[0]}")/../linux/common.sh"

# MAJOR.MINOR.PATCH without leading zeros, as Semantic Versioning requires.
readonly SEMVER_PATTERN='(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)'
readonly CHANGELOG_FILE="$PROJECT_DIR/CHANGELOG.md"

(( $# == 2 )) || fail "Usage: $0 <tag> <maven-version>"
tag="$1"
maven_version="$2"

[[ "$tag" =~ ^v${SEMVER_PATTERN}$ ]] \
    || fail "'$tag' is not a release tag. Use v<MAJOR>.<MINOR>.<PATCH>, for example v0.1.0."
[[ "$maven_version" != *SNAPSHOT* ]] \
    || fail "The project version is $maven_version, and a SNAPSHOT version cannot be released. Set <version>${maven_version%-SNAPSHOT}</version> in pom.xml in the commit to release."
[[ "$maven_version" =~ ^${SEMVER_PATTERN}$ ]] \
    || fail "The project version '$maven_version' is not a release version <MAJOR>.<MINOR>.<PATCH>."
[[ "${tag#v}" == "$maven_version" ]] \
    || fail "The tag $tag does not match the project version $maven_version: the tag for this commit must be v$maven_version."

[[ -f "$CHANGELOG_FILE" ]] || fail "$CHANGELOG_FILE is missing."
release_date="$(sed -n "s/^## \[${maven_version//./\\.}\] - \([0-9]\{4\}-[0-9]\{2\}-[0-9]\{2\}\)\$/\1/p" "$CHANGELOG_FILE")"
[[ -n "$release_date" ]] \
    || fail "CHANGELOG.md has no entry '## [$maven_version] - YYYY-MM-DD'. Move the changes of this release under that heading, with the release date."
[[ "$(date --utc --date "$release_date" +%F 2> /dev/null || true)" == "$release_date" ]] \
    || fail "The date of the CHANGELOG.md entry for $maven_version, $release_date, is not a valid date."

info "Tag $tag matches project version $maven_version (CHANGELOG.md entry dated $release_date)"
