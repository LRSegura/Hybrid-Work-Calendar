#!/usr/bin/env bash
# Builds the native application image of Hybrid Work Calendar: a folder with a native launcher, a
# private Java runtime and the executable JAR, which runs without installation.
#
# Usage: packaging/linux/build-app-image.sh   (from any working directory)
# Result: target/jpackage/app-image/Hybrid Work Calendar/

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

check_prerequisites
build_project
prepare_input
common_jpackage_options

output_dir="$WORK_DIR/app-image"
rm -rf "$output_dir"
info "Creating the application image with jpackage"
"$JPACKAGE" --type app-image --dest "$output_dir" "${JPACKAGE_OPTIONS[@]}"

launcher="$output_dir/$APP_NAME/bin/$APP_NAME"
[[ -x "$launcher" ]] || fail "jpackage did not create the launcher $launcher."
# jpackage strips the runtime's commands (there is no bin/java); the JVM library is what it needs.
[[ -f "$output_dir/$APP_NAME/lib/runtime/lib/server/libjvm.so" ]] || fail "The application image has no Java runtime."
info "Application image created: $output_dir/$APP_NAME"
info "Run it with: \"$launcher\""
