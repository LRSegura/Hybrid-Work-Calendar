#!/usr/bin/env bash
# Checks the release files made by build-release-assets.sh: their names, checksums and contents.
# It only reads them.
#
# Usage: packaging/release/verify-release-assets.sh <assets-dir> <version>
#
# Needs dpkg-deb, tar, unzip, cmp and sha256sum. The architecture in the file names is the one of
# the machine that runs the check, which is also the one that built the files.

source "$(dirname "${BASH_SOURCE[0]}")/../linux/common.sh"

(( $# == 2 )) || fail "Usage: $0 <assets-dir> <version>"
assets_dir="$1"
version="$2"
[[ -d "$assets_dir" ]] || fail "$assets_dir is not a folder."
for command in dpkg dpkg-deb tar unzip cmp sha256sum; do
    require_command "$command" "It is needed to check the release files."
done

architecture="$(dpkg --print-architecture)"
package="${PACKAGE_NAME}_${version}_${architecture}.deb"
archive="${PACKAGE_NAME}_${version}_linux_${architecture}.tar.gz"
jar="$PACKAGE_NAME-$version.jar"
readonly INSTALL_DIR="./opt/$PACKAGE_NAME"
readonly IMAGE_DIR="$APP_NAME"
# The build information Maven writes for Help → About.
readonly INFO_RESOURCE="com/github/lrsegura/hybridworkcalendar/info/application-info.properties"
# The texts of the interface, in English (the base bundle) and Spanish.
readonly MESSAGES_PREFIX="com/github/lrsegura/hybridworkcalendar/i18n/messages"

work_dir="$(mktemp -d)"
trap 'rm -rf -- "$work_dir"' EXIT

failures=0
check() {
    local description="$1"
    shift
    if "$@"; then
        printf '  ok    %s\n' "$description"
    else
        printf '  FAIL  %s\n' "$description" >&2
        failures=$((failures + 1))
    fi
}

# True if the listing file contains exactly this line.
listed() {
    grep -F -x -q -- "$2" "$1"
}

# Checks that a JAR is the executable JAR of this version, with FlatLaf, PDFBox, their licenses,
# the icons, the texts in both languages and the build information of Help → About.
check_jar() {
    local file="$1" name="$2" listing="$work_dir/$2.list"
    unzip -Z1 "$file" > "$listing"
    check "$name: Main-Class is $MAIN_CLASS" \
        grep -F -x -q -- "Main-Class: $MAIN_CLASS" <(unzip -p "$file" META-INF/MANIFEST.MF | tr -d '\r')
    check "$name: contains the application" listed "$listing" "${MAIN_CLASS//.//}.class"
    check "$name: bundles FlatLaf" listed "$listing" "com/formdev/flatlaf/FlatLaf.class"
    check "$name: bundles Apache PDFBox" listed "$listing" "org/apache/pdfbox/pdmodel/PDDocument.class"
    local license
    for license in pdfbox/LICENSE.txt pdfbox/NOTICE.txt pdfbox-io/LICENSE.txt pdfbox-io/NOTICE.txt \
        fontbox/LICENSE.txt fontbox/NOTICE.txt commons-logging/LICENSE.txt commons-logging/NOTICE.txt; do
        check "$name: includes META-INF/licenses/$license" listed "$listing" "META-INF/licenses/$license"
    done
    check "$name: has no module descriptor" bash -c '! grep -E -q "(^|/)module-info\.class$" "$1"' _ "$listing"
    check "$name: contains the application icon" \
        listed "$listing" "com/github/lrsegura/hybridworkcalendar/ui/icons/app-icon-512.png"
    check "$name: was built as version $version" grep -F -x -q -- "version=$version" \
        <(unzip -p "$file" "META-INF/maven/com.github.lrsegura/$PACKAGE_NAME/pom.properties")
    local bundle
    for bundle in "$MESSAGES_PREFIX.properties" "${MESSAGES_PREFIX}_es.properties"; do
        check "$name: includes the texts $bundle" listed "$listing" "$bundle"
    done
    check "$name: the Spanish texts are intact UTF-8" bash -c \
        'unzip -p "$1" "$2" | iconv -f UTF-8 -t UTF-8 > /dev/null && unzip -p "$1" "$2" | grep -F -q "Exportar a PDF"' \
        _ "$file" "${MESSAGES_PREFIX}_es.properties"
    check "$name: holds the build information exactly once" \
        test "$(grep -c -F -x -- "$INFO_RESOURCE" "$listing")" == 1
    check "$name: build information says version $version" grep -F -x -q -- "application.version=$version" \
        <(unzip -p "$file" "$INFO_RESOURCE")
    check "$name: build information has no unresolved Maven expression" \
        bash -c '! unzip -p "$1" "$2" | grep -F -q "\${"' _ "$file" "$INFO_RESOURCE"
}

info "Checking the release files of version $version in $assets_dir"

expected="$(printf '%s\n' SHA256SUMS "$archive" "$jar" "$package" | sort)"
actual="$(cd "$assets_dir" && find . -mindepth 1 -maxdepth 1 -printf '%P\n' | sort)"
check "the folder holds exactly $package, $archive, $jar and SHA256SUMS" test "$actual" == "$expected"
(( failures == 0 )) || fail "Unexpected release files. Expected:"$'\n'"$expected"$'\n'"Found:"$'\n'"$actual"

# --- Checksums
check "SHA256SUMS lists the three distribution files" test \
    "$(awk '{ print $2 }' "$assets_dir/SHA256SUMS" | sort)" == "$(printf '%s\n' "$archive" "$jar" "$package" | sort)"
check "every SHA-256 checksum matches" \
    bash -c 'cd "$1" && sha256sum --check --strict --quiet SHA256SUMS' _ "$assets_dir"

# --- Executable JAR
check_jar "$assets_dir/$jar" "$jar"

# --- Portable archive
tar --list --gzip --file "$assets_dir/$archive" > "$work_dir/archive.list"
check "$archive: every entry is inside '$IMAGE_DIR/'" \
    test -z "$(awk -v prefix="$IMAGE_DIR/" 'index($0, prefix) != 1' "$work_dir/archive.list")"
check "$archive: no entry leaves the folder" test -z "$(grep -E -e '(^|/)\.\.(/|$)' -e '^/' "$work_dir/archive.list" || true)"
check "$archive: native launcher is executable" \
    grep -E -q '^-rwx' <(tar --list --verbose --gzip --file "$assets_dir/$archive" -- "$IMAGE_DIR/bin/$APP_NAME")
check "$archive: bundles a Java runtime" listed "$work_dir/archive.list" "$IMAGE_DIR/lib/runtime/lib/server/libjvm.so"
check "$archive: includes the runtime licenses" grep -F -q -- "$IMAGE_DIR/lib/runtime/legal/java.base/" "$work_dir/archive.list"
check "$archive: includes the launcher configuration" listed "$work_dir/archive.list" "$IMAGE_DIR/lib/app/$APP_NAME.cfg"
check "$archive: includes the executable JAR" listed "$work_dir/archive.list" "$IMAGE_DIR/lib/app/$jar"
tar --extract --gzip --file "$assets_dir/$archive" --directory "$work_dir" -- \
    "$IMAGE_DIR/lib/app/$APP_NAME.cfg" "$IMAGE_DIR/lib/app/$jar" "$IMAGE_DIR/lib/$APP_NAME.png"
check "$archive: launcher starts $MAIN_CLASS" \
    grep -F -x -q -- "app.mainclass=$MAIN_CLASS" "$work_dir/$IMAGE_DIR/lib/app/$APP_NAME.cfg"
check "$archive: icon is app-icon-512.png" cmp -s -- "$work_dir/$IMAGE_DIR/lib/$APP_NAME.png" "$ICON_FILE"
check_jar "$work_dir/$IMAGE_DIR/lib/app/$jar" "$archive: $jar"

# --- Debian package
package_version="$(to_package_version "$version")"
check "$package: name is $PACKAGE_NAME" test "$(dpkg-deb --field "$assets_dir/$package" Package)" == "$PACKAGE_NAME"
check "$package: version is $package_version" \
    test "$(dpkg-deb --field "$assets_dir/$package" Version)" == "$package_version"
check "$package: architecture is $architecture" \
    test "$(dpkg-deb --field "$assets_dir/$package" Architecture)" == "$architecture"
dpkg-deb --fsys-tarfile "$assets_dir/$package" > "$work_dir/package.tar"
tar --list --file "$work_dir/package.tar" > "$work_dir/package.list"
check "$package: installs the native launcher" listed "$work_dir/package.list" "$INSTALL_DIR/bin/$APP_NAME"
check "$package: bundles a Java runtime" listed "$work_dir/package.list" "$INSTALL_DIR/lib/runtime/lib/server/libjvm.so"
check "$package: includes the license" listed "$work_dir/package.list" "$INSTALL_DIR/share/doc/copyright"
desktop_file="$INSTALL_DIR/lib/$PACKAGE_NAME-${APP_NAME// /_}.desktop"
check "$package: installs the desktop entry" listed "$work_dir/package.list" "$desktop_file"
mkdir "$work_dir/package"
tar --extract --file "$work_dir/package.tar" --directory "$work_dir/package" -- \
    "$desktop_file" "$INSTALL_DIR/lib/$APP_NAME.png" "$INSTALL_DIR/lib/app/$jar"
check "$package: desktop entry declares StartupWMClass=${MAIN_CLASS//./-}" \
    grep -F -x -q -- "StartupWMClass=${MAIN_CLASS//./-}" "$work_dir/package/$desktop_file"
check "$package: icon is app-icon-512.png" cmp -s -- "$work_dir/package/$INSTALL_DIR/lib/$APP_NAME.png" "$ICON_FILE"
check "$package: contains the published $jar" cmp -s -- "$work_dir/package/$INSTALL_DIR/lib/app/$jar" "$assets_dir/$jar"
mkdir "$work_dir/control"
dpkg-deb --control "$assets_dir/$package" "$work_dir/control"
check "$package: maintainer scripts never touch home folders or the user configuration" \
    test -z "$(grep -l -E -e 'HOME|/home/|/root|\.hybrid-work-calendar|config\.properties' -r "$work_dir/control" || true)"

(( failures == 0 )) || fail "$failures check(s) failed."
info "All release files of version $version are correct"
