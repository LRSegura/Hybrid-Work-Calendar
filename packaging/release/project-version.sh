#!/usr/bin/env bash
# Prints the version declared in pom.xml, as Maven resolves it. Maven is the only source of the
# application version: releases read it from here, never from the Git tag.
#
# Usage: packaging/release/project-version.sh   (from any working directory)

source "$(dirname "${BASH_SOURCE[0]}")/../linux/common.sh"

# Pinned so that the result does not depend on the latest plugin release.
readonly HELP_PLUGIN="org.apache.maven.plugins:maven-help-plugin:3.5.1"

select_maven
version="$(cd "$PROJECT_DIR" && "${MAVEN[@]}" --batch-mode --no-transfer-progress --quiet --non-recursive \
    "$HELP_PLUGIN:evaluate" -Dexpression=project.version -DforceStdout)"
[[ "$version" =~ ^[0-9][A-Za-z0-9.+-]*$ ]] || fail "Maven did not report a valid project version: '$version'."
printf '%s\n' "$version"
