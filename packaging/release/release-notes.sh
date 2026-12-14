#!/usr/bin/env bash
# Writes the description of a GitHub Release to standard output: the changes of the version, taken
# from CHANGELOG.md, followed by download, installation and verification instructions that name
# the files in the assets folder.
#
# Usage: packaging/release/release-notes.sh <version> <assets-dir>
#
# For a SNAPSHOT version (dry runs), the CHANGELOG.md entry of the version it leads to is used if
# it exists, otherwise the Unreleased section; if both are empty or missing, the notes say "No
# changes documented yet. This is a development build." A stable version needs its own entry with
# changes, or the script fails. packaging/release/test-release-notes.sh checks these cases.

source "$(dirname "${BASH_SOURCE[0]}")/../linux/common.sh"

readonly CHANGELOG_FILE="$PROJECT_DIR/CHANGELOG.md"

(( $# == 2 )) || fail "Usage: $0 <version> <assets-dir>"
version="$1"
assets_dir="$2"
[[ -f "$CHANGELOG_FILE" ]] || fail "$CHANGELOG_FILE is missing."

# Prints the body of a CHANGELOG.md section, without its heading and surrounding blank lines.
changelog_section() {
    awk -v heading="## [$1]" '
        index($0, heading) == 1 && (length($0) == length(heading) || substr($0, length(heading) + 1, 1) == " ") {
            found = 1; next
        }
        found && (/^## / || /^\[[^]]+\]: /) { exit }
        found {
            if ($0 == "") { blank++; next }
            if (printed) { while (blank-- > 0) print "" }
            blank = 0; printed = 1; print
        }
    ' "$CHANGELOG_FILE"
}

# GitHub shows every line break of a release description, so the lines that CHANGELOG.md wraps
# inside a paragraph or a list item are joined again. Headings, list items, tables, quotes and code
# blocks keep their own lines.
unwrap() {
    awk '
        function flush() { if (pending) print text; pending = 0 }
        /^```/ { flush(); print; code = !code; next }
        code { print; next }
        /^$/ { flush(); print; next }
        /^(#|[-*+] |[0-9]+\. |\||>)/ { flush(); text = $0; pending = 1; if (/^#/) flush(); next }
        {
            line = $0
            sub(/^ +/, "", line)
            if (pending) text = text " " line; else { text = $0; pending = 1 }
        }
        END { flush() }
    '
}

changes="$(changelog_section "${version%-SNAPSHOT}" | unwrap)"
if [[ -z "$changes" && "$version" == *-SNAPSHOT ]]; then
    changes="$(changelog_section Unreleased | unwrap)"
fi
if [[ -z "$changes" ]]; then
    if [[ "$version" == *-SNAPSHOT ]]; then
        changes="No changes documented yet. This is a development build."
    else
        fail "CHANGELOG.md has no changes listed for version $version."
    fi
fi

find_asset() {
    local matches=("$assets_dir"/$1)
    [[ -f "${matches[0]}" && ${#matches[@]} -eq 1 ]] || fail "Expected exactly one file $1 in $assets_dir."
    basename -- "${matches[0]}"
}
package="$(find_asset "${PACKAGE_NAME}_${version}_*.deb")"
archive="$(find_asset "${PACKAGE_NAME}_${version}_linux_*.tar.gz")"
jar="$(find_asset "$PACKAGE_NAME-$version.jar")"
architecture="${package%.deb}"
architecture="${architecture##*_}"
# Dry runs have no tag yet.
source_ref="v$version"
[[ "$version" != *-SNAPSHOT ]] || source_ref="main"

cat << EOF
Hybrid Work Calendar $version: a desktop application for visualizing and managing recurring hybrid work schedules.

## Changes

$changes

## Downloads

| File | For |
| --- | --- |
| \`$package\` | Ubuntu, Debian and other Debian-based distributions ($architecture). Includes its own Java runtime. |
| \`$archive\` | Any Linux distribution ($architecture), without installation. Includes its own Java runtime. |
| \`$jar\` | Any system with Java 25 installed. |
| \`SHA256SUMS\` | SHA-256 checksums of the three files above. |

## Verify the download

In the folder that holds the downloaded files and \`SHA256SUMS\`:

\`\`\`bash
sha256sum --check --ignore-missing SHA256SUMS
\`\`\`

Each downloaded file must be reported as \`OK\`.

## Install the Debian package

\`\`\`bash
sudo apt install ./$package
\`\`\`

Start **Hybrid Work Calendar** from the application menu. Java does not need to be installed. To uninstall it, run \`sudo apt remove $PACKAGE_NAME\`. Installing, upgrading and uninstalling never change your settings in \`~/.hybrid-work-calendar/config.properties\`.

## Run the portable archive

\`\`\`bash
tar -xzf $archive
"./$APP_NAME/bin/$APP_NAME"
\`\`\`

Java does not need to be installed. To remove it, delete the \`$APP_NAME\` folder.

## Run the JAR

With Java 25 or newer:

\`\`\`bash
java -jar $jar
\`\`\`

See the [README]($WEBSITE#readme) for details, and [CHANGELOG.md]($WEBSITE/blob/$source_ref/CHANGELOG.md) for the full history.
EOF
