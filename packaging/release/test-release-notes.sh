#!/usr/bin/env bash
# Regression checks for release-notes.sh: how it picks the changes of a version from CHANGELOG.md,
# for SNAPSHOT (development) and stable versions, with and without documented changes.
#
# Usage: packaging/release/test-release-notes.sh
#
# Each case copies release-notes.sh and the common.sh it sources into a temporary project with its
# own CHANGELOG.md and a folder of empty release files, so the real CHANGELOG.md, dist/ and target/
# are never read or changed. Needs only Bash and coreutils; CI runs it on every push.

set -euo pipefail

readonly RELEASE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
readonly LINUX_DIR="$RELEASE_DIR/../linux"
readonly EMPTY_MESSAGE="No changes documented yet. This is a development build."

work_dir="$(mktemp -d)"
trap 'rm -rf -- "$work_dir"' EXIT

failures=0
cases=0
output=""
errors=""
status=0

# Creates a temporary project whose CHANGELOG.md is read from standard input, with empty release
# files for <version> (all but the JAR when "without-jar" is given), and runs release-notes.sh on
# it. Sets output, errors and status.
run_release_notes() {
    local version="$1" files="${2:-all}"
    local project="$work_dir/project-$cases"
    mkdir -p -- "$project/packaging/linux" "$project/packaging/release" "$project/assets"
    cp -- "$LINUX_DIR/common.sh" "$project/packaging/linux/"
    cp -- "$RELEASE_DIR/release-notes.sh" "$project/packaging/release/"
    cat > "$project/CHANGELOG.md"
    touch -- "$project/assets/hybrid-work-calendar_${version}_amd64.deb" \
        "$project/assets/hybrid-work-calendar_${version}_linux_amd64.tar.gz" \
        "$project/assets/hybrid-work-calendar-${version}.jar"
    [[ "$files" == "all" ]] || rm -- "$project/assets/hybrid-work-calendar-${version}.jar"
    status=0
    output="$(bash "$project/packaging/release/release-notes.sh" "$version" "$project/assets" \
        2> "$project/errors")" || status=$?
    errors="$(< "$project/errors")"
}

# Prints the "## Changes" section of the generated notes, without its heading.
changes_section() {
    awk '/^## Changes$/ { found = 1; next } found && /^## / { exit } found && NF { print }' <<< "$output"
}

check() {
    local description="$1"
    shift
    cases=$((cases + 1))
    if "$@"; then
        printf 'ok   %s\n' "$description"
    else
        failures=$((failures + 1))
        printf 'FAIL %s\n' "$description"
        printf '     exit status: %s\n' "$status"
        [[ -z "$errors" ]] || printf '     stderr: %s\n' "$errors"
        [[ -z "$output" ]] || printf '     changes: %s\n' "$(changes_section | head -n 3)"
    fi
}

succeeds_with_changes() {
    [[ "$status" -eq 0 && "$(changes_section)" == "$1" ]]
}

fails_with() {
    [[ "$status" -ne 0 && -z "$output" && "$errors" == *"$1"* ]]
}

# 1. SNAPSHOT with documented changes in the entry of the version it leads to.
run_release_notes 0.2.0-SNAPSHOT << 'EOF'
# Changelog

## [Unreleased]

## [0.2.0] - Unreleased

### Added

- Feature of the next version.
EOF
check "SNAPSHOT with an entry for its version uses that entry" \
    succeeds_with_changes "$(printf '### Added\n- Feature of the next version.')"

# 2. SNAPSHOT with documented changes only in Unreleased.
run_release_notes 0.2.0-SNAPSHOT << 'EOF'
# Changelog

## [Unreleased]

### Fixed

- A fix that is not released yet,
  written on two lines.

## [0.1.0] - 2026-12-01

- First release.
EOF
check "SNAPSHOT without an entry for its version uses Unreleased" \
    succeeds_with_changes "$(printf '### Fixed\n- A fix that is not released yet, written on two lines.')"

# 3. SNAPSHOT without documented changes: empty Unreleased and no entry for the version.
run_release_notes 0.2.0-SNAPSHOT << 'EOF'
# Changelog

## [Unreleased]

## [0.1.0] - 2026-12-01

- First release.

[Unreleased]: https://example.com/compare/v0.1.0...HEAD
[0.1.0]: https://example.com/releases/tag/v0.1.0
EOF
check "SNAPSHOT without documented changes is a development build" \
    succeeds_with_changes "$EMPTY_MESSAGE"

# 3b. SNAPSHOT whose version entry exists but is empty, with an empty Unreleased.
run_release_notes 0.2.0-SNAPSHOT << 'EOF'
# Changelog

## [Unreleased]

## [0.2.0] - Unreleased

## [0.1.0] - 2026-12-01

- First release.
EOF
check "SNAPSHOT with empty version and Unreleased entries is a development build" \
    succeeds_with_changes "$EMPTY_MESSAGE"

# 4. Stable version with documented changes.
run_release_notes 0.2.0 << 'EOF'
# Changelog

## [Unreleased]

## [0.2.0] - 2026-12-20

### Changed

- Something released.

## [0.1.0] - 2026-12-01

- First release.
EOF
check "Stable version with an entry uses that entry" \
    succeeds_with_changes "$(printf '### Changed\n- Something released.')"
check "Stable version notes never use the development message" \
    eval '[[ "$output" != *"$EMPTY_MESSAGE"* ]]'

# 5. Stable version without documented changes: no entry for the version.
run_release_notes 0.2.0 << 'EOF'
# Changelog

## [Unreleased]

## [0.1.0] - 2026-12-01

- First release.
EOF
check "Stable version without an entry fails" \
    fails_with "CHANGELOG.md has no changes listed for version 0.2.0."

# 5b. Stable version with an empty entry of its own.
run_release_notes 0.2.0 << 'EOF'
# Changelog

## [Unreleased]

## [0.2.0] - 2026-12-20

## [0.1.0] - 2026-12-01

- First release.
EOF
check "Stable version with an empty entry fails" \
    fails_with "CHANGELOG.md has no changes listed for version 0.2.0."

# 5c. Stable version whose changes are still under Unreleased: Unreleased is only for SNAPSHOTs.
run_release_notes 0.2.0 << 'EOF'
# Changelog

## [Unreleased]

- Not moved to a 0.2.0 entry yet.

## [0.1.0] - 2026-12-01

- First release.
EOF
check "Stable version never falls back to Unreleased" \
    fails_with "CHANGELOG.md has no changes listed for version 0.2.0."

# The checks of the release files still run for a development build without changes.
run_release_notes 0.2.0-SNAPSHOT without-jar << 'EOF'
## [Unreleased]
EOF
check "A development build without changes still requires every release file" \
    fails_with "Expected exactly one file hybrid-work-calendar-0.2.0-SNAPSHOT.jar"

printf '\n%d of %d checks passed.\n' "$((cases - failures))" "$cases"
(( failures == 0 ))
