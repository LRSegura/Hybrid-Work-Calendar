# Shared settings and steps of the Linux packaging scripts; sourced by build-app-image.sh and
# build-deb.sh, not run on its own.

set -euo pipefail

readonly APP_NAME="Hybrid Work Calendar"
readonly PACKAGE_NAME="hybrid-work-calendar"
readonly VENDOR="LRSegura"
readonly DESCRIPTION="Desktop application for visualizing and managing recurring hybrid work schedules."
readonly WEBSITE="https://github.com/LRSegura/Hybrid-Work-Calendar"
readonly MAIN_CLASS="com.github.lrsegura.hybridworkcalendar.Main"
readonly REQUIRED_JAVA_VERSION=25

PACKAGING_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$PACKAGING_DIR/../.." && pwd)"
readonly PACKAGING_DIR PROJECT_DIR
readonly TARGET_DIR="$PROJECT_DIR/target"
# Everything the packaging scripts create stays here, inside target/.
readonly WORK_DIR="$TARGET_DIR/jpackage"
readonly ICON_FILE="$PROJECT_DIR/src/main/resources/com/github/lrsegura/hybridworkcalendar/ui/icons/app-icon-512.png"
readonly LICENSE_FILE="$PROJECT_DIR/LICENSE"

info() {
    printf '==> %s\n' "$*"
}

fail() {
    printf 'Error: %s\n' "$*" >&2
    exit 1
}

require_command() {
    command -v "$1" > /dev/null 2>&1 || fail "'$1' was not found. $2"
}

# Checks the platform and the user, then selects the JDK and Maven.
check_prerequisites() {
    [[ "$(uname -s)" == "Linux" ]] || fail "These scripts build Linux packages and must run on Linux."
    [[ "$(id -u)" -ne 0 ]] || fail "Do not run the packaging scripts as root; they need no administrator privileges."
    [[ -f "$ICON_FILE" ]] || fail "The application icon $ICON_FILE is missing."
    [[ -f "$LICENSE_FILE" ]] || fail "The license file $LICENSE_FILE is missing."
    select_jdk
    select_maven
}

# Uses the JDK in JAVA_HOME if it is set, otherwise the one that provides jpackage on the PATH.
# Maven builds with the same JDK, and jpackage bundles a runtime made from it.
select_jdk() {
    local jpackage
    if [[ -n "${JAVA_HOME:-}" ]]; then
        jpackage="$JAVA_HOME/bin/jpackage"
        [[ -x "$jpackage" ]] || fail "JAVA_HOME ($JAVA_HOME) is not a JDK with jpackage. Set it to JDK $REQUIRED_JAVA_VERSION or newer."
    else
        jpackage="$(command -v jpackage || true)"
        [[ -n "$jpackage" ]] || fail "jpackage was not found. Install JDK $REQUIRED_JAVA_VERSION or newer, or set JAVA_HOME to it."
        jpackage="$(readlink -f "$jpackage")"
    fi
    JDK_HOME="$(cd "$(dirname "$jpackage")/.." && pwd)"
    JPACKAGE="$JDK_HOME/bin/jpackage"
    local version major
    version="$("$JPACKAGE" --version)"
    major="${version%%[.+-]*}"
    if [[ ! "$major" =~ ^[0-9]+$ ]] || (( major < REQUIRED_JAVA_VERSION )); then
        fail "JDK $REQUIRED_JAVA_VERSION or newer is required, but $JDK_HOME is version $version. Set JAVA_HOME to JDK $REQUIRED_JAVA_VERSION."
    fi
    export JAVA_HOME="$JDK_HOME"
    info "Using JDK $version at $JDK_HOME"
}

select_maven() {
    if [[ -x "$PROJECT_DIR/mvnw" ]]; then
        MAVEN=("$PROJECT_DIR/mvnw")
    else
        require_command mvn "Install Maven 3.9 or newer."
        MAVEN=(mvn)
    fi
}

# Builds the executable JAR from scratch, running every test, and reads the project version that
# Maven recorded for it.
build_project() {
    info "Building and testing the project (mvn clean verify)"
    (cd "$PROJECT_DIR" && "${MAVEN[@]}" --batch-mode --no-transfer-progress clean verify)

    local properties="$TARGET_DIR/maven-archiver/pom.properties"
    [[ -f "$properties" ]] || fail "The build did not create $properties."
    PROJECT_VERSION="$(sed -n 's/^version=//p' "$properties")"
    local artifact_id
    artifact_id="$(sed -n 's/^artifactId=//p' "$properties")"
    [[ -n "$PROJECT_VERSION" && -n "$artifact_id" ]] || fail "$properties does not name the artifact and its version."
    APP_JAR_NAME="$artifact_id-$PROJECT_VERSION.jar"
    PACKAGE_VERSION="$(to_package_version "$PROJECT_VERSION")"
    info "Project version $PROJECT_VERSION, package version $PACKAGE_VERSION"
}

# Converts a Maven version to a native package version. A qualifier such as -SNAPSHOT becomes
# ~SNAPSHOT: Debian sorts "~" before anything, even the end of the version, so a development build
# (0.1.0~SNAPSHOT) stays distinct from, and older than, the stable release (0.1.0). Any further "-"
# becomes ".". A stable version (0.1.0) is kept as it is.
to_package_version() {
    local maven_version="$1" converted
    converted="${maven_version/-/\~}"
    converted="${converted//-/.}"
    [[ "$converted" =~ ^[0-9][A-Za-z0-9.+~]*$ ]] || fail "The Maven version $maven_version cannot be converted to a package version."
    printf '%s' "$converted"
}

# Copies the executable JAR, and nothing else, to a dedicated jpackage input folder: target/ also
# holds classes, test reports and the JAR without dependencies.
prepare_input() {
    local jar="$TARGET_DIR/$APP_JAR_NAME"
    [[ -f "$jar" ]] || fail "The executable JAR $jar was not built."
    # Read the whole listing: grep -q would stop early and fail the pipeline with SIGPIPE.
    "$JDK_HOME/bin/jar" --list --file "$jar" | grep -x 'com/formdev/flatlaf/FlatLaf.class' > /dev/null \
        || fail "$jar does not bundle FlatLaf, so it is not the executable JAR built by Maven Shade."
    rm -rf "$WORK_DIR/input"
    mkdir -p "$WORK_DIR/input"
    cp "$jar" "$WORK_DIR/input/"
}

# Options shared by the application image and the Debian package.
common_jpackage_options() {
    local copyright
    copyright="$(grep -m 1 '^Copyright' "$LICENSE_FILE" || true)"
    [[ -n "$copyright" ]] || fail "$LICENSE_FILE has no Copyright line."
    JPACKAGE_OPTIONS=(
        --name "$APP_NAME"
        --app-version "$PACKAGE_VERSION"
        --vendor "$VENDOR"
        --copyright "$copyright"
        --description "$DESCRIPTION"
        --icon "$ICON_FILE"
        --input "$WORK_DIR/input"
        --main-jar "$APP_JAR_NAME"
        --main-class "$MAIN_CLASS"
    )
}
