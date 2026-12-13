#!/usr/bin/env bash
# Builds the Debian package of Hybrid Work Calendar for Ubuntu and other Debian-based
# distributions. The package bundles a private Java runtime and adds the application to the
# desktop menu. It is only built, never installed.
#
# Usage: packaging/linux/build-deb.sh   (from any working directory)
# Result: target/jpackage/deb/hybrid-work-calendar_<version>_<architecture>.deb
#
# Optional: DEB_MAINTAINER_EMAIL=<address> sets the Maintainer address of the package. Without
# it, jpackage writes "LRSegura <Unknown>".

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

# Main menu category, plus Calendar (an additional category of Office) so that the entry appears
# once in category menus. See the Freedesktop menu specification.
readonly MENU_CATEGORIES="Office;Calendar;"
# Debian archive section.
readonly DEB_SECTION="utils"

check_prerequisites
require_command dpkg-deb "Install it with: sudo apt install dpkg"
require_command fakeroot "Install it with: sudo apt install fakeroot"
build_project
prepare_input
common_jpackage_options

# jpackage replaces its default desktop entry with a file named after the launcher in the resource
# folder. Ours adds StartupWMClass, so that the desktop matches the running window to the menu entry
# and shows one icon for both. On X11 (and XWayland, which Java uses on Wayland desktops) AWT names
# the window class after the main class, with "." replaced by "-".
resource_dir="$WORK_DIR/resources"
rm -rf "$resource_dir"
mkdir -p "$resource_dir"
sed "s/STARTUP_WM_CLASS/${MAIN_CLASS//./-}/" "$PACKAGING_DIR/hybrid-work-calendar.desktop.template" \
    > "$resource_dir/$APP_NAME.desktop"

deb_options=(
    --linux-package-name "$PACKAGE_NAME"
    --linux-shortcut
    --linux-menu-group "$MENU_CATEGORIES"
    --linux-app-category "$DEB_SECTION"
    --about-url "$WEBSITE"
    --license-file "$LICENSE_FILE"
    --resource-dir "$resource_dir"
)
if [[ -n "${DEB_MAINTAINER_EMAIL:-}" ]]; then
    deb_options+=(--linux-deb-maintainer "$DEB_MAINTAINER_EMAIL")
fi

output_dir="$WORK_DIR/deb"
rm -rf "$output_dir"
info "Creating the Debian package with jpackage"
"$JPACKAGE" --type deb --dest "$output_dir" "${JPACKAGE_OPTIONS[@]}" "${deb_options[@]}"

shopt -s nullglob
packages=("$output_dir"/*.deb)
(( ${#packages[@]} == 1 )) || fail "jpackage did not create exactly one package in $output_dir."
package="${packages[0]}"
dpkg-deb --field "$package" Package Version Architecture Installed-Size
info "Debian package created: $package"
info "Install it with: sudo apt install \"$package\""
