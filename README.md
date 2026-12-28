<p align="center">
  <img src="src/main/resources/com/github/lrsegura/hybridworkcalendar/ui/icons/app-icon-256.png"
       alt="Hybrid Work Calendar icon: a calendar with a house and an office building" width="128" height="128">
</p>

<h1 align="center">Hybrid Work Calendar</h1>

<p align="center">
  An open-source Java Swing desktop application for visualizing recurring hybrid work schedules.
</p>

<p align="center">
  <a href="https://github.com/LRSegura/Hybrid-Work-Calendar/actions/workflows/ci.yml"><img
     src="https://github.com/LRSegura/Hybrid-Work-Calendar/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI status"></a>
</p>

Hybrid Work Calendar shows a large monthly calendar in which every working day is marked as
**remote** or **on-site**, following one of two repeating schedules:

- a **weekly cycle**, such as one on-site week followed by three remote weeks: you choose how many
  weeks of each kind the cycle has and which calendar week starts the on-site block;
- **one on-site day every 4 weeks**: you choose a week and one of its working days, which is
  on-site again every 28 days, while every other working day is remote.

The application then shows how you work on every day ahead, from the week you choose on. An **annual view** shows the twelve
months of a year at a glance with the same colors, and opens any of them in the monthly calendar.
The month or year shown can be **exported to PDF**, as a one-page A4 document ready to print or
share, or **exported to iCalendar** to import into another calendar. A **vacation planner** shows,
in the same calendars, when a vacation would end, which on-site days it avoids and which dates are
best. **Work statistics** count the on-site and remote days and weeks that the month or year shown
still has ahead. **Help → About** tells which
version is running. The interface is available in **English** and **Spanish**. It runs entirely
offline and keeps only the last applied schedule, the chosen theme and language, and the holidays,
company days off and vacation plan you save in a small local file. Holidays and company days off are
entered by hand or imported from an iCalendar file of your computer.

If your work is not hybrid, choose **100% on-site** or **100% remote** instead (new in
0.4.0, not yet published): there is no cycle to set up, and the application is your vacation planner.

It is not an appointment, attendance or HR tool: there are no vacation balances or approvals,
holidays downloaded from the Internet, exceptions to the cycle, accounts or synchronization.

## Download and install

The latest public release is [0.3.0](https://github.com/LRSegura/Hybrid-Work-Calendar/releases/tag/v0.3.0), published on 2026-12-26; earlier releases stay on the [Releases page](https://github.com/LRSegura/Hybrid-Work-Calendar/releases). The source now sets version `0.4.0`, the candidate for the next release; it is not published until the maintainer tags it (see [Build and test](#build-and-test) to build it), and its planned files have the same names with 0.4.0 (`hybrid-work-calendar_0.4.0_amd64.deb`, `hybrid-work-calendar_0.4.0_linux_amd64.tar.gz`, `hybrid-work-calendar-0.4.0.jar` and `SHA256SUMS`). What this document describes as new in 0.4.0 is not in the 0.3.0 files. The 0.3.0 release provides these files:

| File | For |
| --- | --- |
| `hybrid-work-calendar_0.3.0_amd64.deb` | Ubuntu, Debian and other Debian-based distributions. Includes its own Java runtime. |
| `hybrid-work-calendar_0.3.0_linux_amd64.tar.gz` | Compatible x86-64 Linux distributions, without installation. Includes its own Java runtime; system libraries and a graphical desktop are still required. |
| `hybrid-work-calendar-0.3.0.jar` | A graphical desktop with Java 25 or newer (Linux verified; Windows and macOS untested). |
| `SHA256SUMS` | SHA-256 checksums of the three files above. |

The [changelog](CHANGELOG.md) lists the changes of every version.

### Verify the download

Download `SHA256SUMS` to the same folder as the files, then run there:

```bash
sha256sum --check --ignore-missing SHA256SUMS
```

Every downloaded file must be reported as `OK`; do not use a file reported as `FAILED`. Without
`sha256sum`, compute the SHA-256 of the file with the tool of your system (for example
`shasum -a 256 <file>` on macOS or `certutil -hashfile <file> SHA256` on Windows) and compare it
with the line of that file in `SHA256SUMS`.

### Debian package

```bash
sudo apt install ./hybrid-work-calendar_0.3.0_amd64.deb
```

Then start **Hybrid Work Calendar** from the application menu. Java does not need to be installed.
Uninstall it with `sudo apt remove hybrid-work-calendar`. Installing, upgrading and uninstalling
never change your settings; see [Installation](#installation) and
[Uninstallation](#uninstallation) for details.

### Portable Linux archive

```bash
tar -xzf hybrid-work-calendar_0.3.0_linux_amd64.tar.gz
"./Hybrid Work Calendar/bin/Hybrid Work Calendar"
```

The archive holds the [native application image](#building-the-native-application-image): the
`Hybrid Work Calendar` folder with the launcher (`bin/`), the application and its Java runtime
(`lib/`). It runs from any folder without installation, root privileges or Java, but adds no menu
entry. To remove it, delete the folder; your settings stay in `~/.hybrid-work-calendar`.

### Executable JAR

With Java 25 or newer installed (check with `java -version`):

```bash
java -jar hybrid-work-calendar-0.3.0.jar
```

## Requirements

To build from source and run the JAR:

- JDK 25 or newer (compilation target and CI version: Java 25; check with `java -version` and `mvn -version`)
- Maven 3.9 or newer, to build
- A graphical desktop to run the application (verified on Linux; the code uses only portable Java
  APIs, but Windows and macOS have not been tested)

The runtime dependencies, all under the Apache License 2.0, are:

- [FlatLaf](https://www.formdev.com/flatlaf/) 3.8, which gives the interface its look;
- [Apache PDFBox](https://pdfbox.apache.org/) 3.0.8, which writes the PDF export, with the libraries
  it requires: Apache PDFBox io and Apache FontBox 3.0.8, and Apache Commons Logging 1.4.0.

The build bundles them into the executable JAR, so running the application needs only a compatible
Java runtime and a graphical desktop. JUnit Jupiter (JUnit BOM 6.1.3) is used for tests only.

To use the application without Java or Maven, download the Debian package or the portable Linux
archive instead; see [Download and install](#download-and-install).

## Build and test

```bash
mvn clean verify
```

This compiles the code, runs all automated tests and builds
`target/hybrid-work-calendar-0.4.0.jar`, a self-contained executable JAR that includes
FlatLaf, PDFBox and their licenses (the Maven Shade plugin also leaves the JAR without dependencies as
`target/original-hybrid-work-calendar-0.4.0.jar`). Once Maven has downloaded the
dependencies, later builds also work offline (`mvn -o clean verify`). The build fails early with a
clear message if it is not run on JDK 25 or newer. Tests run headless (`java.awt.headless=true`), never open windows,
and never touch your real configuration: every file test uses a temporary directory.

To run only the tests:

```bash
mvn clean test
```

The [CI workflow](#continuous-integration) runs exactly the same build,
`mvn --batch-mode --no-transfer-progress clean verify`, and also runs the Bash release-notes regression checks separately. To reproduce those checks locally, run `packaging/release/test-release-notes.sh`.

## Run

After building:

```bash
java -jar target/hybrid-work-calendar-0.4.0.jar
```

or, from the compiled classes, with the dependencies from the local Maven repository:

```bash
repo="$HOME/.m2/repository"
java -cp "target/classes:$repo/com/formdev/flatlaf/3.8/flatlaf-3.8.jar:$repo/org/apache/pdfbox/pdfbox/3.0.8/pdfbox-3.0.8.jar:$repo/org/apache/pdfbox/pdfbox-io/3.0.8/pdfbox-io-3.0.8.jar:$repo/org/apache/pdfbox/fontbox/3.0.8/fontbox-3.0.8.jar:$repo/commons-logging/commons-logging/1.4.0/commons-logging-1.4.0.jar" \
  com.github.lrsegura.hybridworkcalendar.Main
```

(on Windows, separate the classpath entries with `;` instead of `:`).

The application starts with the theme saved in the configuration file, or with the Light theme if
none is saved (see [Themes](#themes)). If the look and feel or its theme resources cannot be
loaded, it reports the error in a dialog and on the standard error output, and exits with status 1.

### Display scaling

FlatLaf follows the scale factor of the desktop. To force one, for example on Linux desktops that
do not report it, start the application with `-Dflatlaf.uiScale`:

```bash
java -Dflatlaf.uiScale=1.5 -jar target/hybrid-work-calendar-0.4.0.jar
```

Window sizes grow with the scale factor: at 100% the window opens at 1100×800 and can be made as
small as 800×600 plus the height of the menu bar, but it is never larger than the usable screen area.

### Small windows and screens

The content adapts to the size of the window instead of being cut:

- With less width, the settings and the toolbar move to more rows, always in whole groups, and the legend
  too. The summary of the vacation planner goes below the calendar when there is no room beside it.
- With less height, each date of the monthly calendar has one line instead of two. In narrow dates the
  work mode is a letter: `R` for remote and `O` for on-site (`P` in Spanish). The colors stay the same, and
  the tooltip still says it in full.
- The annual view shows the whole year at the initial size. When its months do not fit, it uses fewer
  columns and they scroll inside the calendar area.
- With still less room, for example on a small screen at 200%, the whole content scrolls. With the
  keyboard, the control or the date you move to is scrolled into view.

The dialogs open no larger than the screen and can be made smaller; their final buttons, such as
**Apply** and **Cancel**, always stay in view. The size of the window is not saved.

## Native packaging

Hybrid Work Calendar can be packaged as a native Linux application with the JDK's own tools:
`jpackage`, which also creates the bundled Java runtime with `jlink`. Two scripts in
`packaging/linux/` build:

- a **native application image**: a folder with a native launcher, a private Java runtime, the
  executable JAR (FlatLaf and PDFBox included), the icon and the launcher configuration, which runs without
  installation;
- a **Debian package** (`.deb`) that installs that application under
  `/opt/hybrid-work-calendar` and adds it to the desktop menu.

Users of the package need neither Java nor Maven: the launcher always uses its own runtime and
ignores `JAVA_HOME`, the `java` command on the `PATH` and any JDK or JRE installed on the system.
Packaging is optional and separate from the regular build: `mvn clean verify` does not need any of
the tools below.

### Packaging requirements

These are needed only on the machine that builds the packages, not by its users:

- Linux, x86-64 or another architecture supported by the JDK (the package is built for the
  architecture of the build machine)
- JDK 25 or newer with `jpackage`, `jlink` and `jar` (included in standard JDK distributions).
  The scripts use the JDK in `JAVA_HOME` if it is set, otherwise the one that provides `jpackage`
  on the `PATH`, and refuse older versions. The bundled runtime is made from this JDK.
- Maven 3.9 or newer
- For the Debian package only: `dpkg-deb` and `fakeroot`
  (`sudo apt install dpkg fakeroot`; `dpkg` is always present on Debian and Ubuntu)

The scripts need no administrator privileges (they refuse to run as root), can be run from any
directory, work with paths that contain spaces, stop at the first error, and never install
anything. Each one runs `mvn clean verify` first, so the package always contains a freshly built
and tested JAR, and removes its previous results, so it can be run again at any time. Because of
`mvn clean`, each script also removes the result of the other one; build the one you need last.

### Building the native application image

```bash
packaging/linux/build-app-image.sh
```

The result is `target/jpackage/app-image/Hybrid Work Calendar/`. Run it without installing:

```bash
"target/jpackage/app-image/Hybrid Work Calendar/bin/Hybrid Work Calendar"
```

The image contains `bin/Hybrid Work Calendar` (the native launcher), `lib/app/` (the executable
JAR and the launcher configuration `Hybrid Work Calendar.cfg`), `lib/runtime/` (the Java runtime,
with the licenses of its modules in `legal/`) and `lib/Hybrid Work Calendar.png` (the icon).

### Building the Debian package

```bash
packaging/linux/build-deb.sh
```

The result is `target/jpackage/deb/hybrid-work-calendar_<version>_<architecture>.deb`, for example
`hybrid-work-calendar_0.4.0_amd64.deb` (`hybrid-work-calendar_0.4.0~SNAPSHOT_amd64.deb` for a
development version). Other files of the process stay in
`target/jpackage/`: `input/` holds only the executable JAR given to `jpackage` (never the whole
`target/` folder, which also holds classes, test reports and the JAR without dependencies), and
`resources/` the desktop entry template. Everything is under `target/`, which Git ignores.

| Property | Value |
| --- | --- |
| Package name | `hybrid-work-calendar` |
| Application name | Hybrid Work Calendar |
| Vendor | LRSegura |
| License | MIT (installed as `/opt/hybrid-work-calendar/share/doc/copyright`) |
| Section | `utils` |
| Menu categories | `Office;Calendar;` |
| Website | https://github.com/LRSegura/Hybrid-Work-Calendar |
| Installed size | about 140 MB, almost all of it the Java runtime |

The package version comes from the Maven project version. A qualifier becomes `~`: `0.4.0-SNAPSHOT`
gives `0.4.0~SNAPSHOT`, and a stable `0.4.0` stays `0.4.0`. Debian sorts `~` before anything else,
so a development build is always older than the stable release of the same version and is replaced
by it on upgrade.

The package declares `LRSegura <Unknown>` as its maintainer, the `jpackage` default when no address
is given. To set a real address, build with
`DEB_MAINTAINER_EMAIL=<address> packaging/linux/build-deb.sh`.

The runtime is the one `jpackage` creates by default: every standard module of the JDK, without
debugging information, man pages or commands. A smaller runtime is possible (`jdeps` reports only
`java.base` and `java.desktop` for the JAR), but it is not used yet: modules needed only through
services or reflection are not always detected, and stability comes first.

### Installation

```bash
sudo apt install ./target/jpackage/deb/hybrid-work-calendar_0.4.0_amd64.deb
```

`apt` also installs the few system libraries the runtime needs (X11, ALSA and `xdg-utils`). The
application is installed in `/opt/hybrid-work-calendar`, and its menu entry is registered with
`xdg-desktop-menu`. Start it from the application menu (search for *Hybrid Work Calendar*,
*calendar* or *hybrid*), or from a terminal with
`"/opt/hybrid-work-calendar/bin/Hybrid Work Calendar"`. Always run it as your own user, never
with `sudo`: the configuration belongs to the user who runs it.

Installing, upgrading or reinstalling never creates, changes or removes the
[configuration file](#configuration-file): `~/.hybrid-work-calendar/config.properties` is created by
the application itself, on its first start, and the package does not touch home folders. A new
version therefore starts with the saved cycle, reference week and theme. To upgrade, install the new
package the same way. Going back to an earlier version is not supported: if you may need to, first copy the
configuration file (see [Files of earlier versions](#files-of-earlier-versions)).

### Uninstallation

```bash
sudo apt remove hybrid-work-calendar
```

This removes `/opt/hybrid-work-calendar` and the menu entry. The configuration file of each user
stays in place, so a later installation starts where it left off; delete
`~/.hybrid-work-calendar` to remove it as well. After `apt remove`, `dpkg` still lists the package
as `deinstall ok config-files`, although it installs no configuration files;
`sudo apt purge hybrid-work-calendar` removes that record too, and it does not touch the user
configuration either.

### Desktop integration

The package installs a standard desktop entry
(`/opt/hybrid-work-calendar/lib/hybrid-work-calendar-Hybrid_Work_Calendar.desktop`, registered in the
system applications folder) with the application name, an English description, search keywords,
the launcher path, the official icon (`app-icon-512.png`), `Terminal=false`, `Type=Application` and
the `Office` and `Calendar` categories.

The entry also declares `StartupWMClass=com-github-lrsegura-hybridworkcalendar-Main`. Java does
not let an application choose its window class: on X11, AWT names it after the main class, with
`.` replaced by `-`. Without this key, GNOME could not match the open window to the menu entry
(whose file name is different), and the dock would show the running application as a second,
generic icon next to the pinned one. With it, the menu entry, the pinned favorite, the dock, the
task bar and the window switcher (Alt+Tab) all show the same application with the same icon. The
value is derived from the main class when the package is built, from the template
`packaging/linux/hybrid-work-calendar.desktop.template`; the rest of the entry is filled in by
`jpackage`.

On a Wayland session (the default in recent Ubuntu releases), Java applications run through
XWayland, so the same X11 window class applies.

### Supported platforms

| Platform | Status |
| --- | --- |
| Ubuntu and Debian-based distributions, x86-64, GNOME | Supported. Built, installed, reinstalled and removed on Ubuntu 26.04 (GNOME on Wayland); other releases and desktops are expected to work but have not been tested |
| Other Linux distributions | The application image is expected to work on compatible systems of the matching architecture; not independently verified; no other package format is provided |
| Windows, macOS | Not packaged or tested yet; the JAR is intended to run with Java 25 or newer |

## Continuous integration

The [CI workflow](.github/workflows/ci.yml) (GitHub Actions) builds the project and runs every
automated test:

- on every push to `main` and to `feature/**` branches, on every pull request to `main`, and on
  demand (**Actions → CI → Run workflow**);
- on Ubuntu 24.04 with JDK 25 (Eclipse Temurin), using the Maven installed on the runner and a
  cache of the Maven dependencies, after installing the DejaVu fonts (the runner has no regular
  fonts, and Swing needs one even in headless tests);
- with `mvn --batch-mode --no-transfer-progress clean verify`: tests run headless, as they do
  locally. A compilation error or any failed test fails the workflow, and the test reports of a
  failed run are kept as a workflow artifact for 7 days. Maven Central sometimes rate-limits the
  shared GitHub runners (HTTP 429); both workflows therefore let Maven retry each download up to
  six times with growing waits.

Before the Maven build, the same job runs `packaging/release/test-release-notes.sh`, the regression
checks of the release notes script (see [Release dry run](#release-dry-run)); it needs only Bash
and can be run locally the same way.

It has read-only access to the repository, builds no native packages and publishes nothing. A new
commit to a branch or pull request cancels the run of the previous one; on `main` every commit
keeps its own run. A commit of a branch with an open pull request is built twice on purpose: once
as pushed, and once merged with `main`. The third-party actions are pinned to the commit of a
release, so they only change when the workflow is edited.

### Dependency updates

[Dependabot](.github/dependabot.yml) checks the GitHub Actions used by the workflows every Monday at
09:00 (America/Santo_Domingo) and opens a pull request for each new release, at most five at a
time, with commit messages prefixed `ci`. Its pull requests keep the actions pinned to a commit SHA
and update the version comment beside it. They are never merged automatically: review the release
notes of the action, let CI pass and merge them by hand like any other change.

Dependabot does not update the Maven dependencies or plugins in `pom.xml`; they are updated by
hand. Dependabot security alerts are a separate repository setting.

### Protection of main

`main` should only change through pull requests that passed CI. The recommended protection, as a
branch ruleset (**Settings → Rules → Rulesets**) or a branch protection rule for `main`, is:

- require a pull request before merging, with every conversation resolved;
- require the status check **Build and test (JDK 25)** (the CI job, which also runs the release
  notes checks) to pass, with the branch up to date with `main`;
- block force pushes and deletion of `main`;
- no bypass list, so the rules also apply to administrators.

Approving reviews can be required as well once the project has more than one maintainer. This
protection is a setting of the GitHub repository, not a file of this repository: check it on
GitHub. Release tags are not protected by it; they are created only by hand (see
[Releasing a new version](#releasing-a-new-version)).

## Releases

### Versioning

Hybrid Work Calendar follows [Semantic Versioning](https://semver.org/): `MAJOR.MINOR.PATCH`. While
the major version is 0, the minor version grows with new features and the patch version with
fixes. The first release, `0.1.0`, was published on 2026-12-14, and the latest, `0.3.0`, on
2026-12-26.

The version in `pom.xml` is the only source of the application version:

- Between releases it is a development version, `<next version>-SNAPSHOT` (`0.4.0-SNAPSHOT` during
  the 0.4.0 cycle). Development builds, including the Debian packages built locally
  (`0.4.0~SNAPSHOT`), carry it.
- A release is the commit that sets the plain version (`<version>0.4.0</version>`) and is tagged
  `v` plus that version (`v0.4.0`). Pre-release versions such as `0.4.0-rc.1` are not used.
- The source now sets `0.4.0`, the release candidate; it becomes the release only when the
  maintainer tags it and the release workflow publishes it. Published versions and their tags
  (`v0.1.0`, `v0.2.0`, `v0.3.0`) are never changed or tagged again.

The build never changes the version and never creates tags: every version change is a reviewed
commit, and every tag is created by hand.

The application learns its version from that same place: when Maven builds it, it fills in
`src/main/resources/com/github/lrsegura/hybridworkcalendar/info/application-info.properties`
(name, version, project address and FlatLaf version) from `pom.xml`, and **Help → About** reads
it. That file is the only one Maven alters while copying resources; there is no version written in
the Java code.

### Release automation

The [release workflow](.github/workflows/release.yml) runs when a tag starting with `v` is pushed.
On the tagged commit, it:

1. checks that the tag is `v<MAJOR>.<MINOR>.<PATCH>`, that `pom.xml` declares exactly that version
   (not a SNAPSHOT), that `CHANGELOG.md` has a dated entry for it, and that the commit is on
   `main` (`packaging/release/validate-release-version.sh`);
2. compiles the project and runs all tests on JDK 25;
3. builds the native application image and archives it as the portable `.tar.gz`, builds the
   Debian package, collects the executable JAR and writes `SHA256SUMS`
   (`packaging/release/build-release-assets.sh`, which runs the scripts of `packaging/linux/` and
   copies each result out of `target/` before the next `mvn clean` removes it);
4. checks the four files: names, checksums, the launcher, Java runtime, icon and JAR in both native distributions, the desktop entry in the Debian package, and that the Debian maintainer scripts contain no references to the user configuration or home directories
   (`packaging/release/verify-release-assets.sh`);
5. creates the GitHub Release `v<version>` as a draft with the four files and a description made from
   the changelog entry and download, installation and verification instructions
   (`packaging/release/release-notes.sh`), and publishes it once every file is attached.

If any step fails, nothing is published: the files are built in one job, and only the last job,
which runs after all the others succeeded, can write to the repository. It is the only job with
`contents: write` permission, it uses the repository's `GITHUB_TOKEN` (no personal token is
needed), and it refuses to replace an existing release. If attaching the files fails, the release
stays a draft that only maintainers can see.

### Release dry run

A dry run builds and checks the release files without publishing anything:

- **On GitHub**: **Actions → Release → Run workflow**, on any branch. The files are kept as a
  workflow artifact (`release-<version>`, 14 days) together with the release notes. Enter a tag such
  as `v0.4.0` to also run the tag and version checks exactly as a real release would; they fail, as
  they should, while `pom.xml` holds a SNAPSHOT. Leave it empty to build the version in `pom.xml`
  without them, which works for a development version too and never publishes. Pull requests to `main` that change the packaging,
  `pom.xml`, `CHANGELOG.md` or the release workflow get a dry run automatically.
- **Locally**, with the [packaging requirements](#packaging-requirements):

  ```bash
  packaging/release/build-release-assets.sh                  # files in dist/
  packaging/release/release-notes.sh "$(packaging/release/project-version.sh)" dist
  packaging/release/validate-release-version.sh v0.4.0 "$(packaging/release/project-version.sh)"
  ```

  The first command runs both packaging scripts, so it takes about as long as both, and replaces
  only the release files in `dist/` (ignored by Git; any folder outside `target/` can be given
  instead). The last one only checks; it fails, as it should, while the version is a SNAPSHOT, and
  passes only for a stable version with its dated changelog entry, such as `0.4.0`.

The release notes take the changes from `CHANGELOG.md`. For a development (SNAPSHOT) version they
come from the entry of the version it leads to (`0.4.0` for `0.4.0-SNAPSHOT`) or, if it has none,
from **Unreleased**. When neither lists any change, as right after a release, a development build
still gets its notes, with *No changes documented yet. This is a development build.* instead of the
changes. A stable version never falls back like that: without changes in its own entry, the notes,
and with them the release, fail. `packaging/release/test-release-notes.sh` checks these cases with
temporary changelogs, without touching `CHANGELOG.md`.

### Releasing a new version

Only a maintainer releases, by hand, in this order:

1. On a new branch, set the release version in `pom.xml`, for example
   `<version>0.4.0</version>`. In `CHANGELOG.md`, move the changes from **Unreleased** to a new
   entry `## [0.4.0] - YYYY-MM-DD` with the date of the release, and add the link for it at the
   end of the file.
2. Open a pull request to `main`. When CI and the automatic release dry run pass, optionally run a
   dry run with the tag (`v0.4.0`), then merge the pull request.
3. Tag the merge commit on `main` and push the tag:

   ```bash
   git switch main
   git pull
   git tag -a v0.4.0 -m "Hybrid Work Calendar 0.4.0"
   git push origin v0.4.0
   ```

4. Follow the run in **Actions → Release**. When it succeeds, the release is on the Releases page;
   download its files and check them with `SHA256SUMS`.
5. Start the next development version: on a new branch, set `pom.xml` to the next SNAPSHOT (for
   example `0.5.0-SNAPSHOT` after 0.4.0), keep an empty **Unreleased** section in `CHANGELOG.md`, update its comparison link to the latest published tag, and update development-version examples in the documentation. Merge through a pull request.

If the release workflow rejects the tag (wrong version, SNAPSHOT, missing changelog entry), nothing
was published: delete the tag (`git push --delete origin v0.4.0` and `git tag -d v0.4.0`), fix the
cause through a pull request, and tag again. If it failed after creating the draft release, delete
the draft on the Releases page before tagging again. A published release is never replaced; fix
it with a new patch version.

## Usage

1. Leave **Schedule type** on **Weekly cycle** (the default) and set **Remote weeks** and
   **On-site weeks** (whole numbers from 1 to 52). Without a saved cycle, the defaults are 3
   remote weeks and 1 on-site week (3×1). For a single on-site day every four weeks, see
   [One on-site day every 4 weeks](#one-on-site-day-every-4-weeks).
2. Select the first on-site week: click any day of a row, weekends included, or move between rows
   with the Up/Down arrow keys and press Enter or Space. The whole week (Sunday to Saturday) is
   selected and its range is shown in the **First on-site week** field, for example
   `Dec 13 – Dec 19, 2026`. It can also be selected in the [annual view](#annual-view).
3. Press **Generate**. The cycle is saved and then applied: Monday to Friday are colored and
   labeled `Remote` (green) or `On-site` (orange), from the selected week or from today on, whichever
   is later. Saturday and Sunday always stay neutral gray.
4. Changing the schedule type, the spinners, the on-site day or the selected week has no effect,
   and is not saved, until you press **Generate** again. Generating again replaces the cycle.
5. Use the arrow buttons on either side of the month to change month and **Today** to return to
   the current month. Navigation keeps the selection and is never saved. **Annual** shows the
   whole year (see [Annual view](#annual-view)).
6. **Reset** saves the state without a cycle, then removes the cycle and the selection, returns
   to the weekly cycle with 3×1, clears the on-site day and returns to the current month. It also
   removes the hybrid cycle kept while your work is [not hybrid](#100-on-site-or-100-remote), and
   keeps the holidays, the vacation plan, the theme and the language.

The applied cycle is summarized above **Reset** and **Generate**, for example
`Active: 3 remote + 1 on-site` (its tooltip names the first on-site week), separately from the
pending values in the fields. Messages appear below the fields.

The next time the application starts, it restores the last generated cycle (schedule type,
spinners or on-site day, selected week and colors) and shows the current month, without pressing
**Generate**. With 100% on-site or 100% remote it starts in the vacation planner instead.

The legend explains the colors; today has a red border and the selected week a blue one. Every
day also has a tooltip describing its date and work mode.

### Dates ahead

*New in version 0.4.0, not yet published; version 0.3.0 also shows and selects past dates.*

Hybrid Work Calendar plans what is ahead; it is not a record of what you worked.

- **Past dates** are dimmed and cannot be chosen, neither as the first week of a cycle nor as the start
  of a vacation. The present week can be chosen, from today on, while it has a workday left.
- The calendar begins at the **current month**, or the current year in **Annual**, where the months that
  are over can be read but not opened.
- **A cycle begins in the week you choose.** Days before it have no color. If you choose a week two months
  ahead, the days until then stay neutral, and you can still plan holidays and vacations on them.
- **What you had saved stays valid.** A cycle that began in the past keeps its week and its phase. To change
  its settings, choose a week that is not over.
- A saved vacation that has begun is shown as **Vacation in progress** with its original dates. After you
  return, it is a **Saved vacation completed**, until you replace or delete it.
- When the day changes with the window open, the calendar follows. Nothing is saved because of it.

### One on-site day every 4 weeks

1. Choose **One on-site day every 4 weeks** in **Schedule type**. The week counts are replaced by
   **On-site day**, and the row field is called **Reference week**. No day is chosen for you.
2. Select a week in the calendar, as for the weekly cycle, and choose its on-site day, Monday to
   Friday, in **On-site day**. Either can come first; Saturday and Sunday can still be clicked to
   select the row, but cannot be on-site days. The message below the fields names the date that
   will be on-site, for example `Press Generate to apply: on-site on Wednesday, Dec 2, 2026, then
   every four weeks.` Selecting another row keeps the chosen day.
3. Press **Generate**. That day is `On-site`; the other four working days of its week and every
   working day of the next three weeks are `Remote`; and the same weekday is on-site again in the
   fifth week, and so on. In the present week, the on-site day cannot be one that has passed. The summary reads, for example,
   `Active: Wednesday every 4 weeks`.

This is a recurring **28-day** schedule, not a monthly one: the on-site day comes back every four
weeks, so some months have two on-site days and others one, and changing month never moves it.
Switching between the two types keeps the selected row and what you entered for each type during
the session; only the visible type is checked and applied by **Generate**, so an invalid value
left in the hidden week counts does not prevent a single-day **Generate**.

### 100% on-site or 100% remote

*New in version 0.4.0, not yet published; version 0.3.0 does not have it.*

If every working day is the same for you, choose **100% on-site** or **100% remote** in **Schedule
type** and press **Generate**. There is no week to select and nothing else to set.

- The application then shows the [vacation planner](#vacation-planner), now and at every start, in
  the monthly and annual calendars. **Work Schedule** is disabled, because there is no cycle to see:
  dates have no remote or on-site colors. The summary has no lines about on-site and remote days, and
  **Find best dates...** looks for **Continuous days off** or **Weekday holidays**.
- **Schedule type**, **Reset** and **Generate** are beside the calendar of the planner. Change there
  from one to the other.
- **To go back to a hybrid schedule**, choose **Weekly cycle** or **One on-site day every 4 weeks**
  there. **Work Schedule** opens to set it up; the last cycle you applied is still there, with its
  week and settings, also after closing the application, and you can select another week in either
  view. Nothing changes until you press
  **Generate**; to stay as you were, choose again 100% on-site or 100% remote.
- Both exports have only the vacation, the holidays and the company days off, never workdays. **Export to PDF...** needs one
  of them in the month or year shown.
- **Reset** removes the kept cycle too.

### Work statistics

*New in version 0.4.0, not yet published; version 0.3.0 does not have it.*

Beside the calendar, **Work Schedule** shows how the working days of the month or year you are looking at
are shared out: **On-site days**, **Remote days**, **On-site weeks**, **Remote weeks** and **Total working
days**, with a bar and both percentages. In a narrow window they are below the legend.

- Only **working days that you still have ahead** count: from today on, once your cycle has begun, from
  Monday to Friday, without public holidays, company days off, and the days of your **saved** vacation. The
  present month and year therefore count only what is left of them. A vacation that you are only trying out
  changes nothing until you save it.
- A week goes from Sunday to Saturday. It is an **on-site week** if at least one of its days counted is
  on-site, even if the others are remote, and a **remote week** if all of them are remote. A week with no
  day that counts is neither.
- Only the dates of the period shown count. A week that spans two months is in both, but only once in the
  year, so the weeks of the twelve months can add up to more than those of the year.
- They follow the cycle you applied, not the settings you are editing. Without an active cycle there are none.
- They are not part of the exports, and nothing is saved.

### Annual view

**Monthly** and **Annual**, on the left of the navigation bar, switch the calendar area between
the large monthly calendar (the default at every start) and an overview of the twelve months of
the year, January to December. Both buttons can be reached with Tab and pressed with Space, or with
`Alt+M` and `Alt+N`. The settings, the messages, the navigation bar and the legend stay as they are,
and switching views changes, applies and saves nothing.

- Each month shows its name, the weekday columns `Su` to `Sa` and its dates, colored like the
  monthly calendar: green **Remote**, orange **On-site**, gray Saturdays and Sundays, and white
  (dark gray in the Dark theme) when no cycle is active. Days of the neighboring months are left
  blank, so every date of the year appears once. Today has its red border. Hovering a date shows
  its full description, for example `Wednesday, December 2, 2026 — On-site`.
- The colors are always those of the **active** schedule, the one last applied with **Generate**,
  for either schedule type; editing the settings changes nothing until **Generate** succeeds.
- In **Annual**, the title shows the year, the arrows go to the previous or next year, and
  **Today** goes to the current year, the first one. The monthly view remembers its month: from June 2027,
  **Annual** shows 2027, the next year arrow shows 2028, and **Monthly** then shows June 2028.
- **Click a month name** (or move to it with Tab and press Enter or Space) to open that month in
  the monthly view. Opening a month selects nothing.
- **Click a date to select its whole week**, Sunday to Saturday, as in the monthly view (*new in
  version 0.4.0, not yet published*). A week that spans two months is outlined in both, and one that
  spans two years continues in the next one: July 1, 2027 selects June 27 – July 3. It is the same
  selection in both views, and nothing is applied until you press **Generate**, which colors the
  year being shown and never jumps to the selected week. With one on-site day every 4 weeks, the
  date you click gives only the week; the day is the one in **On-site day**.
- **The mouse wheel** over the months changes the year (see
  [Mouse wheel](#mouse-wheel)).
- **With the keyboard**, Tab reaches the dates of the year as a whole. The arrow keys move by a day or
  a week within the year, and Enter or Space selects the week.
- **Reset** returns to the monthly view of the current month, without a cycle.

At the usual window size the twelve months fit four by three. In a smaller window, or with larger
fonts or scaling, the months scroll vertically (and fewer fit side by side if needed). The view,
the year shown and the scroll position are not saved: the application always starts in the monthly
view of the current month.

### Mouse wheel

*New in version 0.4.0, not yet published; version 0.3.0 does not have it.*

With the pointer over the calendar, turn the wheel, or make the same gesture on a touchpad, to change
the period as the arrows of the navigation bar do. No click is needed, and it works in **Work
Schedule** and in **Vacation Planner**.

| | Up | Down |
| --- | --- | --- |
| **Monthly** | Previous month | Next month |
| **Annual** | Previous year | Next year |

It stops at the current month or year, and only changes what you see: it selects, applies and saves
nothing. A very fast or long gesture is held to about eight steps a second, and nothing moves after you stop. The wheel does nothing together
with Ctrl, Alt or Shift, or over the rest of the window.

When the twelve months do not fit in the window, the wheel over them still changes the year. To move
within the year, use the scroll bar beside the months, or the arrow keys.

### Vacation planner

*New in version 0.3.0; earlier versions do not have it.*

**Vacation Planner**, at the start of the navigation bar, plans one vacation in the same monthly and
annual calendars. **Work Schedule** goes back to choosing the work cycle; switching loses nothing.

1. Enter the **Vacation days** to spend: working days, from 1 to 366. Anything else is explained and
   stays as you typed it, without a result, until you correct it.
2. Click the first day of the vacation in the monthly or the annual calendar, or move with the
   arrow keys and press Enter or Space. It must be a working day, today or later: Monday to Friday and
   not a registered holiday or company day off.
3. The result is shown at once: a solid violet strip marks each vacation day, and a hollow one the
   weekends and holidays around and between them. The panel on the right shows:
   - **Vacation starts**, **Vacation ends** (the last vacation day) and **Return to work**;
   - **Vacation days used** and **Calendar days** from the first to the last one;
   - **Continuous days off**, which also counts the weekends and holidays right before and after;
   - **Weekday holidays** during the vacation, and **Company days off** if you have registered any;
   - **On-site days avoided** and **Remote days covered** by the active cycle (`Unavailable`
     without one or if some vacation day is past or before the cycle begins, and not shown if you work
     100% on-site or 100% remote).
4. **Save plan** keeps it. Until then it is an **Unsaved simulation**: try as many as you like.

For example, 10 days from Monday, January 11, 2027 end on Friday, January 22, with 16 continuous
days off. With a holiday on Thursday, January 21, they end on Monday, January 25, with 17.

There is one saved plan. It is shown in Work Schedule too, and restored at the next start. Saving
another replaces it, after asking. **Options** has **Clear simulation**, **Restore saved plan** and
**Delete saved plan...**. **Reset** and **Generate** keep the holidays and the plan.

**Holidays.** **Non-working days...** (**Manage holidays...** in 0.3.0) holds the list of public
holidays, which you enter by hand or import: the application does not know or download the holidays
of any country. Each is one date, with an optional
name, and does not repeat the next year. Nothing changes until **Apply**. Holidays have a teal
diamond in both calendars; one on a weekend changes no calculation. If a holiday falls on the start
of your plan, the plan is kept but not shown until you choose another start or remove the holiday.

**Company days off** (*new in version 0.4.0, not yet published*) are the days your company does not work
although they are not public holidays, such as a closure between two of them. They have their own tab
in **Non-working days...** and a pink square in both calendars. They work like holidays: they spend no
vacation days and cannot start a vacation. A date can be both, and still counts once; the summary
counts it as a holiday.

For example, 3 days from Monday, December 20, 2027, with company days off on the 23rd and 24th, end on
Wednesday, December 22, and give 9 continuous days off, until Sunday the 26th.

To add several days in a row, check **Through** and enter the last one: every date between them is
added with the same name. If some are already registered, you are told which ones; press **Add** again
to add only the others. **Apply** saves both tabs, and **Cancel** discards the changes of both.

**Import days from a calendar** (*new in version 0.4.0, not yet published*). Many calendars and web sites
offer holidays as an iCalendar file (`.ics`). Download it yourself: the application only reads a file
of your computer or text that you paste, and never connects to an address.

1. In **Non-working days...**, press **Import...**.
2. Choose what the days are, **Public holidays** or **Company days off**. A calendar does not tell it
   reliably, so check it: events are not proof that a day is an official holiday.
3. Choose the file, or paste the text, and the years to look at, at most 10. The year your calendar
   shows is proposed.
4. Press **Preview** and review the dates. New ones are selected; if a date has several names, even if
   only one of them is valid, choose one. What you had registered always stays: a date already in the
   list cannot be selected.
5. **Import selected** adds them to the list. Nothing is saved until you press **Apply** there.

- Only whole-day events are read. Those of several days give each of their dates, and those that
  repeat every year, on a date or on a day such as the third Monday of January, give their dates in the
  years you chose. The repetition itself is not kept: import again for other years.
- Events with a time, cancelled ones, those that repeat in other ways (every week or month, for
  example) and those with errors are left out, and the reason is shown. An event that repeats and is
  not fully understood is left out completely rather than imported in part.
- A name that is too long or has line breaks is not imported until you correct it in the list:
  double-click it, change it and press Enter. Of a long name only the beginning is shown.
- A file that is damaged, incomplete, larger than 2 MB or with more than 10,000 events is refused.
- Importing the same calendar again adds nothing new.

**Best dates.** **Find best dates...** tries every working day between two dates, from today on and at
most 366 days apart, as the start of a vacation with the days you entered, and lists the ten best by on-site days
avoided, continuous days off or weekday holidays; ties are decided by the other two and then by the
earliest start. A vacation whose on-site days are not known, because the cycle begins later, is not
compared by them. The vacation may end after the range. **Use this start** shows the selected one as a
simulation, without saving it.

**Exports.** Both exports take the vacation shown: the saved plan in Work Schedule, the simulation in
the planner. Exporting a simulation does not save it.

### Export to PDF

**File → Export to PDF...** (or `Ctrl+E`; with the keyboard, Alt+F then E) saves what the calendar
shows as a one-page PDF document:

- in the **Monthly** view, the month shown, with its dates labeled `Remote`, `On-site` or
  `Non-working day`;
- in the **Annual** view, the twelve months of the year shown, four by three, with `R` or `O` next
  to the working days, whatever part of the year is scrolled into view.

Past dates, and those before the cycle begins, are printed without a work mode or marks of past
holidays; the legend tells them apart.

The document is in the language the application shows when you choose **Export to PDF...** (see
[Language](#language)): in Spanish, `Remoto`, `Presencial` and `Día no laborable`, and `R` or `P`
in the annual view, with Spanish month and weekday names and schedule lines. The
[suggested file name](#file-names-and-confirmation) follows the language too.

The document is an A4 landscape page with white background and the light colors, whatever the
theme. It names the period, describes the active schedule and its reference (for example
`Weekly cycle: 3 remote weeks + 1 on-site week, repeating` and `Reference: week starting Sunday
2027-01-03, the first on-site week of the cycle`), and has a legend. Its text is real, selectable
text, and the labels and letters keep it readable when printed in black and white. Neighboring
months' days are left blank, and today is not marked.

- Holidays, company days off and the vacation shown (see [Vacation planner](#vacation-planner)) are
  marked too, with a legend and a line with the dates of the whole vacation. The names of the holidays
  and company days off are not printed.
- Export is available when the period shown has something from today on: workdays of the active
  cycle, a holiday, a company day off or part of the vacation. It always exports the **active** schedule:
  changes not yet applied with **Generate** are never exported.
- The save dialog suggests a [name](#file-names-and-confirmation) such as `work-calendar-2027-01.pdf`.
  A name without an extension gets `.pdf`; a name with another extension, such as `.txt`, is refused so
  that you can correct it.
- Choosing an existing file asks whether to **Replace** it; the default is **Cancel**, which lets
  you pick another name. Cancelling the save dialog does nothing.
- The document is written in the background; a [confirmation](#file-names-and-confirmation) and the
  message below the settings say where it was saved, or the message says why it could not be saved. The file appears under its name only once complete: if
  saving fails, no partial file is left behind and a replaced document stays as it was, so you
  can simply try again.
- A new file is created as a hard link to the finished document, which most Linux, macOS and
  Windows drives support. Drives formatted as FAT or exFAT, such as many USB sticks and memory
  cards, and some network shares, do not: exporting a new file there fails with "this folder's
  file system cannot create the file safely" and saves nothing. Export to another folder and copy
  the file there instead.
- The document is written first to a hidden file named after it, such as
  `.work-calendar-2027-01.pdf.1234.tmp`, which is removed afterwards. If that removal fails
  after the document is saved, the message still reports the export and names the hidden file,
  which you can delete.
- Exporting changes nothing in the application and saves nothing in the configuration file; the
  last folder used is remembered only until the application closes. Exporting works offline.

### Export to iCalendar

**File → Export to iCalendar...** (or `Ctrl+I`; with the keyboard, Alt+F then I) saves workdays of
the active schedule as an iCalendar (`.ics`) file, which most calendar applications can import:
Google Calendar, Outlook, Apple Calendar, Thunderbird and others.

A small dialog asks what to export:

- **Export period**: the month or the year the calendar is on, such as `Month — January 2027` or
  `Year — 2027`. The monthly view selects the month first; the annual view selects the year first,
  and its month is the one the arrows are on (the annual view of 2028 reached from June 2027
  offers June 2028), not the part of the year scrolled into view.
- **Include**: the **Work schedule**, the **Vacation days**, the **Public holidays** and the **Company
  days off** (see [Vacation planner](#vacation-planner)), in any combination of those available. Work
  Schedule starts with the first alone, and Vacation Planner with the others.
- **Include workdays**, for the work schedule: **On-site days only** (the default), **Remote days
  only**, or **On-site and remote days**.

Each workday, Monday to Friday, becomes its own all-day event named `On-site Work` or
`Remote Work` (in Spanish, `Trabajo presencial` or `Trabajo remoto`, depending on the language
shown when the export starts), marked as free so that it does not block your availability. Weekends and the
neighboring months' days are never included. For example, with a 3×1 cycle that starts the week of
Sunday, January 3, 2027, January 2027 has 5 on-site days (January 4 to 8) and 16 remote days. The
events do not repeat by themselves: export a longer period, or export again, when you need more.

- A vacation day, a holiday or a company day off that you include replaces the workday of its date, as
  `Vacation`, `Public holiday: <its name>` or `Company day off: <its name>`; a date that is both is one
  event with both. If you include only the work schedule, the file has every workday of
  the cycle, vacation or not. Holidays and company days off on a weekend are included too.
- Nothing before today is included, nor workdays before the cycle begins. **Include** offers what the
  period chosen has. Export is available when the month or its year has something, and always uses the
  **active** schedule: changes not yet applied with **Generate** are never exported. Only one
  export, PDF or iCalendar, runs at a time.
- If the choice has no matching workday, for example a month inside a long remote block with
  **On-site days only**, the dialog says so and opens again so that you can pick another period or
  filter; no file is created.
- The save dialog suggests the [name](#file-names-and-confirmation) shown in the dialog, such as
  `work-calendar-2027-01.ics`. A name without an extension gets `.ics`, a name with
  another extension is refused, and an existing file is replaced only after you confirm. The file
  is written safely, exactly like a PDF export (see above, including the note on FAT and exFAT
  drives), and on Linux it is readable only by you.
- The file holds only the dates and summaries: no names, folders, accounts, times, time zones or
  reminders. Exporting works offline and changes nothing in the application or the configuration
  file; the choices in the dialog are not remembered.

**Importing.** Import the file by hand in your calendar application; Hybrid Work Calendar does not
connect to any calendar service. In Google Calendar, use **Settings → Import & export → Import**
(see [Import events to Google Calendar](https://support.google.com/calendar/answer/37118)).

- Import into a **separate calendar** created for this purpose, such as "Hybrid work". That keeps
  the events apart from your appointments, lets you hide them, and makes them easy to remove.
- Every export is a new snapshot: importing the same or overlapping periods again may **duplicate**
  the events, and importing a new file does not change or remove events imported before, even
  when it was exported in another language. When your schedule changes, delete the old events (or
  the separate calendar) and import a new file.
- Reminders and notifications are not included; set them up in your calendar application if you
  want them.

### File names and confirmation

Both exports suggest a file name that tells where you started the export and the period (new
in 0.4.0, not yet published):

| Export started in | English | Spanish |
| --- | --- | --- |
| **Work Schedule**, January 2027 | `work-calendar-2027-01` | `calendario-laboral-2027-01` |
| **Work Schedule**, 2027 | `work-calendar-2027` | `calendario-laboral-2027` |
| **Vacation Planner**, January 2027 | `vacation-calendar-2027-01` | `calendario-vacaciones-2027-01` |
| **Vacation Planner**, 2027 | `vacation-calendar-2027` | `calendario-vacaciones-2027` |

The extension is `.pdf` or `.ics`. What the file contains does not change the name: an export from Work
Schedule that shows your saved vacation is still a work calendar. You can type any other name.

Once the file is saved, a small window shows where it is, with three buttons:

- **Open file** opens it with the application your system uses for that type of file.
- **Show in folder** asks your file manager to open the folder with the file selected. On Linux this works
  with file managers that offer it to other applications, such as GNOME Files, and uses the `gdbus`
  program, which most desktops already have (package `libglib2.0-bin` on Ubuntu and Debian). Without
  them the folder is opened instead, and the window says that the file may not be selected.
- **Close**, which Enter and Escape also press, opens nothing.

Nothing is opened or imported unless you press one of the first two buttons. Opening an iCalendar file
may make your calendar application offer to import it; to keep the events apart, import it by hand as
described above. If the system cannot open the file, the window says so; the file is still saved.

### About

**Help → About** (with the keyboard: Alt+H, then A) opens a small window about the application.
It is available at any time, with or without a schedule, in both views and while a document is
being exported, and it changes nothing: closing it returns to the calendar exactly as it was.

- It shows the icon, the name, the **version** of the running build, such as `Version
  0.4.0`, with `Development build` underneath for a development version (one ending in
  `-SNAPSHOT`; a stable version such as `0.4.0` has no such line), and the description, author,
  copyright and license (`MIT License`).
- **GitHub** opens the project page and **Report an issue** its issue list in your default
  browser. Nothing is opened until you click; if no browser can be opened from the application,
  the address is shown, so that you can select it and open it yourself.
- **System information**, collapsed at first, lists the application version, the Java version,
  the operating system, the architecture and the FlatLaf version. **Copy information** copies them
  as text for an issue report, for example:

  ```text
  Hybrid Work Calendar
  Application version: 0.4.0
  Java version: 25.0.1
  Operating system: Linux 6.8.0-generic
  Architecture: amd64
  FlatLaf version: 3.8
  ```

  In Spanish, the labels are in Spanish (`Versión de la aplicación: 0.4.0`, and
  `Desconocido` for an unknown version), with the same facts in the same order. It holds no user
  name, folder, host name or schedule, and is copied only when you ask and never sent anywhere. If the clipboard is unavailable, the text is shown so that you can select it.
- **Third-party licenses**, collapsed at first, lists the libraries the application includes and
  their license (see [Third-party software](#third-party-software)); the complete license texts
  stay in the JAR file.
- Close it with **Close**, Escape or the window's close button. Showing it needs no internet
  connection: everything it shows is part of the application.

The version shown is the one in `pom.xml`, which Maven writes into the application when it builds
it (see [Versioning](#versioning)); the Debian package's own version (such as `0.4.0~SNAPSHOT` for a
development build) is not used. A copy started from source files that Maven has not built shows `Version Unknown`.

### Themes

The application has two themes, **Light** and **Dark**, chosen in **View → Appearance** (with the
keyboard: Alt+V, then A, then L or D). Both have the same layout and the same meaning for every
color: green remote, orange or amber on-site, gray non-working days, a blue outline for the
selected week and a red one for today; the dark theme uses muted, darker versions of them.

The theme changes immediately, without restarting and without touching anything else: the visible
month, the active cycle, the selected week, the pending values (even text still being typed in a
field), the message below the fields and the window size and position stay as they are. Changing
the theme never applies or saves pending settings, and **Reset** does not change the theme.

The chosen theme is saved at once in the [configuration file](#configuration-file), without
pressing **Generate** or closing the application, and the next start opens directly with it: the
configuration is read before the window is created, so the window never appears in Light and then
switches to Dark. Light remains the default: it is used on first start, when the file has no
`theme` (files written by earlier versions), when the saved value is not valid, and when the file
cannot be read. **Generate** and **Reset** keep the saved theme, and saving the theme keeps the
saved cycle.

- If a theme cannot be loaded, an error dialog explains it, the previous theme stays active and
  nothing is saved. If the saved theme cannot be loaded at startup, the application starts with
  Light and leaves the saved preference as it is.
- If the theme is applied but cannot be saved (for example, the directory is read-only), it stays
  active for the session, the file is left as it was, and the message below the fields says so.
  Choosing the same theme again retries the save; when it succeeds, the message says so.
- Choosing the theme that is already active and saved does nothing at all.

The window keeps the operating system's own title bar in both themes, and the
[application icon](#application-icon) is the same in both.

### Language

The application can be shown in **English** or **Spanish**, chosen in **View → Language** (with
the keyboard: Alt+V, then L; in Spanish, **Vista → Idioma**, Alt+V, then I). The two items are
always named in their own language, `English` and `Español`, so you can always find your way
back, whichever language is shown. English is the default, even when the operating system uses
Spanish or another language: the application never chooses a language by itself.

The language changes immediately, without restarting: menus, buttons, fields, both calendars,
the legend, tooltips, the message below the fields and every dialog opened afterwards, including
the standard file and confirmation dialogs. Nothing else changes: the schedule, the selected week,
pending values (even text still being typed), the view, the month or year shown and the scroll
position stay as they are, and **Generate** is not needed. The keyboard shortcuts `Ctrl+E` and
`Ctrl+I` are the same in both languages; menu mnemonics follow the language (in Spanish, Alt+A
opens **Archivo** and Alt+Y **Ayuda**).

- The chosen language is saved at once in the [configuration file](#configuration-file) and
  restored at the next start. **Generate**, **Reset** and a theme change keep it, and choosing a
  language keeps the schedule and the theme.
- If the language is applied but cannot be saved, it stays for the session and the message below
  the fields says so; choosing it again retries the save.
- If a language cannot be shown, the application stays in the language it was in and says why.
  If the saved language cannot be used at startup, the application starts in English and leaves
  the saved preference as it is.
- Exports use the language shown when they start: a PDF or iCalendar export that is still being
  written when you switch keeps its language. So does the file name it suggests; the date in it is
  written in the same way in both languages.
- The application name, technical names such as Java, FlatLaf or iCalendar, versions, the author,
  the copyright line and the `MIT License` name are not translated; neither is this documentation.
- Texts that come from the operating system or Java itself, such as the window's title bar
  buttons or the detail of a file system error, may follow the operating system's language.
- Spanish texts are longer, so in a narrow window the settings may need one more row than in English (see
  [Small windows and screens](#small-windows-and-screens)).

### Example patterns

The notation **R×O** means *R remote weeks × O on-site weeks*. The cycle always starts with the
on-site block, so the selected row is the first on-site week. The dates below are only an example, and
weeks before the selected one have no work mode.

**3×1**: select one row; it is on-site, the next three weeks are remote, and so on.

| Week starting | Mode (Monday–Friday) |
| --- | --- |
| Sun, Dec 6, 2026 | None (before the cycle) |
| **Sun, Dec 13, 2026** (selected) | **On-site** |
| Sun, Dec 20, 2026 | Remote |
| Sun, Dec 27, 2026 | Remote |
| Sun, Jan 3, 2027 | Remote |
| Sun, Jan 10, 2027 | On-site |

**2×2**: select only the first of the two on-site weeks; the second follows automatically.

| Week starting | Mode (Monday–Friday) |
| --- | --- |
| Sun, Dec 6, 2026 | None (before the cycle) |
| **Sun, Dec 13, 2026** (selected) | **On-site** |
| Sun, Dec 20, 2026 | On-site |
| Sun, Dec 27, 2026 | Remote |
| Sun, Jan 3, 2027 | Remote |
| Sun, Jan 10, 2027 | On-site |

A week that spans two months or years, such as Dec 27, 2026 – Jan 2, 2027, keeps the same mode
in both months.

**One on-site day every 4 weeks**, with the week of Sunday, Nov 29, 2026 and Wednesday:

| Week starting | Mon | Tue | Wed | Thu | Fri |
| --- | --- | --- | --- | --- | --- |
| **Sun, Nov 29, 2026** (selected) | Remote | Remote | **On-site** (Dec 2) | Remote | Remote |
| Sun, Dec 6, 2026 | Remote | Remote | Remote | Remote | Remote |
| Sun, Dec 13, 2026 | Remote | Remote | Remote | Remote | Remote |
| Sun, Dec 20, 2026 | Remote | Remote | Remote | Remote | Remote |
| Sun, Dec 27, 2026 | Remote | Remote | On-site (Dec 30) | Remote | Remote |

The next on-site days are Jan 27 and Feb 24, 2027; December 2026 has two of them.

## Configuration file

The last applied schedule, the chosen theme and language, the holidays, the company days off and the
saved vacation plan are stored locally in a Java properties file:

| System | Location |
| --- | --- |
| Linux, macOS | `~/.hybrid-work-calendar/config.properties` |
| Windows | `%USERPROFILE%\.hybrid-work-calendar\config.properties` |

The location is derived from the Java `user.home` property. No other data is stored (no window
size, visited month, export folder, history or personal data), and nothing is sent over the network.
Exported PDF documents are written only where you choose to save them.

With an active weekly cycle, the Dark theme and Spanish:

```properties
schemaVersion=3
scheduleType=WEEKLY
remoteWeeks=3
onSiteWeeks=1
referenceWeekStart=2026-12-13
theme=DARK
language=SPANISH
```

With one on-site day every four weeks:

```properties
schemaVersion=3
scheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS
referenceWeekStart=2026-11-29
onSiteDay=WEDNESDAY
theme=DARK
```

With 100% on-site, after the weekly cycle above:

```properties
schemaVersion=3
scheduleType=FULLY_ON_SITE
lastHybrid.scheduleType=WEEKLY
lastHybrid.remoteWeeks=3
lastHybrid.onSiteWeeks=1
lastHybrid.referenceWeekStart=2026-12-13
theme=DARK
```

- `scheduleType` is `WEEKLY`, `SINGLE_DAY_EVERY_FOUR_WEEKS`, `FULLY_ON_SITE` or `FULLY_REMOTE`. Each
  type has only its own entries: saving one type removes the entries of the others. The last two
  have none.
- `lastHybrid.` entries, only with the last two types, are the last hybrid cycle applied, to go back
  to it. It is not active.
- `remoteWeeks` and `onSiteWeeks` (weekly cycle) are whole numbers from 1 to 52.
- `onSiteDay` (single-day schedule) is `MONDAY`, `TUESDAY`, `WEDNESDAY`, `THURSDAY` or `FRIDAY`.
- `referenceWeekStart` is the Sunday of the first on-site week, or of the week of the on-site day,
  as an ISO-8601 date (`yyyy-MM-dd`). Empty, in a weekly entry, means that no cycle is active; a
  single-day schedule always has one.
- `theme` is `LIGHT` or `DARK`, exactly as written here. It is optional: a file without it, such as
  one written by an earlier version, is valid and uses Light; it is not rewritten for that reason,
  and gets the property on its next save.
- `language` is `ENGLISH` or `SPANISH`, exactly as written here. Like `theme`, it is optional: a
  file without it uses English and is not rewritten for that reason.
- `holiday.<date>` (since 0.3.0) is one registered holiday, such as `holiday.2027-01-21=Example`; its
  value is its name, or nothing.
- `companyDayOff.<date>` (new in 0.4.0, not yet published) is one company day off, such as
  `companyDayOff.2027-12-24=Closure`, in the same way. Earlier versions ignore these entries and would
  count those dates as working days.
- `vacation.start` and `vacation.days` (since 0.3.0) are the saved vacation plan, such as
  `vacation.start=2027-01-11` and `vacation.days=10`: both, or neither. Its dates are calculated each
  time, and simulations are never saved.
- On first start, the directory and the file are created with `schemaVersion=3`,
  `scheduleType=WEEKLY`, `remoteWeeks=3`, `onSiteWeeks=1`, an empty `referenceWeekStart`,
  `theme=LIGHT` and `language=ENGLISH`. **Reset** writes the same cycle values and keeps the saved
  theme and language, so after **Reset** in Dark the file holds `referenceWeekStart=` and
  `theme=DARK`, whichever type was active.

The file is written by **Generate**, **Reset**, **Save plan**, **Delete saved plan...**, **Apply** in
**Non-working days**, a theme change and a language change, immediately, and never when the
application closes. **Generate** and **Reset** save before the new state is shown. Every save reads
the current file and changes only its own entries: **Generate** and **Reset** keep the theme, and
a theme or language change keeps the cycle exactly as the file holds it, even if it is invalid. Each write goes
to a temporary file in the same directory, which then replaces `config.properties` (atomically
where the file system supports it, otherwise with a plain replace), so the file is never left
half-written. File operations run in the background, one at a time and in the order they were
requested, so quick theme changes or a theme change during **Generate** lose nothing; closing the
window lets queued saves finish. **Generate** and **Reset** are disabled while one of them is in
progress. Navigation, the calendar view (monthly or annual), the month or year shown and the annual
scroll position are never saved.

### Files of earlier versions

Version 0.4.0 reads the files of every earlier version, and starting it does not rewrite them.

**Files of version 0.1.0** have `schemaVersion=1` and no `scheduleType`; they always hold a weekly
cycle. They keep working without any change: the saved cycle and theme are restored, and the file
is not rewritten at startup. Choosing a theme keeps it in version 1; the next **Generate** or
**Reset** converts it to version 3, keeping the theme.

**Files of versions 0.2.0 and 0.3.0** have `schemaVersion=2`, with the first two types only. They keep
working in the same way, and are converted by the next **Generate** or **Reset**.

**Going back is not supported.** Versions 0.1.0 to 0.3.0 cannot read a file with `schemaVersion=3`: they
report an unknown `schemaVersion` and start without a cycle, leaving the file unchanged until you press
**Generate** or **Reset** there. A file that still has an earlier `schemaVersion` can be read, but if you
have saved company days off in it, those versions count them as working days. If you may need an earlier
version again, copy `~/.hybrid-work-calendar/config.properties` before upgrading and restore that copy
instead.

### Errors and recovery

- If the file is unreadable, malformed, has an unknown `schemaVersion`, a missing or unknown
  `scheduleType`, out-of-range week counts, an `onSiteDay` that is not a working day (or missing
  for a single-day schedule), or a `referenceWeekStart` that is not a valid Sunday, the
  application shows a warning and starts without a cycle. The file is **not** modified; fix it by hand, or press **Generate** or **Reset**
  to replace it. A valid `theme` is still restored if only the cycle values are invalid; if the
  file cannot be read at all or has an unknown `schemaVersion`, the application starts with Light.
- An invalid `theme` (for example `theme=UNKNOWN`) starts the application with Light and logs a
  warning on the standard error output; a valid cycle in the same file is restored, and the file
  is not modified. **Generate**, **Reset** or choosing a theme writes a valid value.
- An empty or unknown `language` (for example `language=FRENCH`) starts the application in
  English and logs a warning; a valid cycle and theme in the same file are restored, and the file
  is not modified. **Generate** and **Reset** keep the value as written; choosing a language in
  **View → Language** writes a valid one. A file that cannot be read at all starts in English.
- A theme or language change never replaces a file it cannot keep as it is (unreadable, malformed or with an
  unknown `schemaVersion`): the theme stays active for the session and the message explains why
  it was not saved. **Generate** and **Reset** replace such a file, with the Light theme.
- An invalid or incomplete group of `lastHybrid.` entries is reported when the application starts and
  not used, and the file is not modified: 100% on-site or 100% remote stays active, and going back
  to a hybrid schedule starts from the default settings.
- An invalid `holiday.<date>` or `companyDayOff.<date>` entry, or an invalid or incomplete vacation plan, is reported when the
  application starts and not used; the cycle, the preferences and the other holidays are restored,
  and the file is not modified. Save a plan (it asks before replacing the
  entries), or delete it, to repair it; correct an invalid holiday
  entry by hand. Holidays and plans are never saved over a file that cannot be read or has an
  unknown `schemaVersion`. **Generate** and **Reset** can replace it, but then lose the holidays and
  the plan it held: make a copy first.
- Versions before 0.3.0 do not have the planner, and going back to one is not supported: if you may
  need it, keep a copy of the file before upgrading and restore it instead.
- If the file cannot be created on first start, a warning is shown and the calendar opens
  without a cycle; **Generate** and **Reset** try again.
- If saving a cycle fails (for example, the directory is read-only), an error is shown and the
  previous cycle stays active, both on screen and in the file.
- To start over completely, close the application and delete the `.hybrid-work-calendar`
  directory.

## Project structure

```text
.github/
├── dependabot.yml       Weekly pull requests that update the GitHub Actions
└── workflows/
    ├── ci.yml           Builds and tests main/feature pushes, PRs to main and manual runs
    └── release.yml      Builds, checks and publishes a release when a version tag is pushed

packaging/release/
├── build-release-assets.sh     Builds the release files with the scripts of packaging/linux/
├── verify-release-assets.sh    Checks the names, checksums and contents of the release files
├── validate-release-version.sh Checks a release tag against the Maven version and the changelog
├── project-version.sh          Prints the version declared in pom.xml
├── release-notes.sh            Writes the description of a GitHub Release
└── test-release-notes.sh       Regression checks of release-notes.sh, run by CI

packaging/linux/
├── build-app-image.sh   Builds the native application image
├── build-deb.sh         Builds the Debian package
├── common.sh            Settings and steps shared by both scripts
└── hybrid-work-calendar.desktop.template  Desktop entry template used by jpackage

src/main/java/com/github/lrsegura/hybridworkcalendar/
├── Main.java    Entry point; loads configuration off the EDT, then installs the theme and opens the window on the EDT
├── domain/      Schedule types, date classification, month dates, non-working days, and vacation calculation
│                and search, without Swing or file I/O
├── config/      The configuration file (ApplicationConfigStore) and the saved theme
│                (ThemePreference), without Swing
├── export/      The PDF document of a month or a year (PdfCalendarExporter, with Apache PDFBox),
│                the iCalendar file of its workdays (ICalendarExporter, with the JDK only), and
│                their safe writing (ExportFiles), without Swing
├── imports/     Reading of iCalendar files and text to import days, with the JDK only and without Swing
├── i18n/        The two languages (ApplicationLanguage), their texts and formats (Messages), and
│                messages shown again in another language, with the JDK only
├── info/        Build information (ApplicationInfo), runtime facts and bundled libraries for
│                Help → About, without Swing
└── ui/          Swing window, monthly calendar grid, annual overview, controls, the
                 vacation planner, the PDF and iCalendar export actions and dialogs, the About dialog, and the FlatLaf appearance

src/main/resources/META-INF/
├── NOTICE       Licenses of this project and of every bundled library
└── licenses/    License and notice files of PDFBox, PDFBox io, FontBox and Commons Logging

src/main/resources/com/github/lrsegura/hybridworkcalendar/info/
└── application-info.properties  Name, version, address and FlatLaf version, filled in by Maven

src/main/resources/com/github/lrsegura/hybridworkcalendar/i18n/
├── messages.properties      Every text of the interface and the exports, in English
└── messages_es.properties   The same texts in Spanish, with exactly the same keys

src/main/resources/com/github/lrsegura/hybridworkcalendar/ui/
├── icons/                   The application icon (see Application icon below)
└── theme/
    ├── FlatLaf.properties       Shapes, sizes, typography and style classes shared by every theme
    ├── FlatLightLaf.properties  Colors of the light theme (FlatLaf Light)
    └── FlatDarkLaf.properties   Colors of the dark theme (FlatLaf Dark)
```

The look of the application lives in these theme files, which FlatLaf loads on top of its own
defaults; the two color files define the same keys, and the Java code only refers to those keys and
to the style classes. In `ui/`, `Appearance` installs and changes the theme (it never reads or
writes files), `ApplicationTheme` links each saved `ThemePreference` to its FlatLaf look and feel,
and `MainMenuBar` holds the File → Export to PDF... and Export to iCalendar..., View → Appearance, View → Language and Help → About menus. The theme files are unrelated to the user
configuration file.

[`CHANGELOG.md`](CHANGELOG.md) lists the changes of every version. [`SPECIFICATION.md`](SPECIFICATION.md) describes the requirements, current architecture, and completed development phases; [`AGENTS.md`](AGENTS.md) defines the development conventions and constraints. All three project documents are maintained in English.

## Application icon

The icon shows a calendar holding two equal sections: a house on green for remote work and an
office building on orange for on-site work. It stands for hybrid work in general, not for one
particular cycle, and is the same in the Light and Dark themes.

| Element | Color |
| --- | --- |
| Background tile | `#263548` |
| Calendar sheet | `#F8FAFC` |
| Calendar header | `#64748B` |
| Remote work section | `#48A879` |
| On-site work section | `#DB9147` |
| House and building | `#FFFFFF` |

All its files are in `src/main/resources/com/github/lrsegura/hybridworkcalendar/ui/icons/`:

| File | Purpose |
| --- | --- |
| `app-icon.svg` | Master vector source: a 256-unit square grid, transparent around the tile, with only simple shapes (no text, embedded images or external references), editable in Inkscape or any SVG editor. Its edges sit on multiples of 8 units, so they stay sharp at 32, 64, 128, 256 and 512 pixels (48 pixels is slightly softer). |
| `app-icon-16.svg` | The same design simplified for 16 × 16 pixels: drawn one unit per pixel, with wider sections and pixel-aligned symbols so that the house and the building stay distinct. Only its rounded corners are transparent. |
| `app-icon-16.png` … `app-icon-512.png` | 16, 32, 48, 64, 128, 256 and 512 pixels, with transparency, rendered from the SVG files: 16 from `app-icon-16.svg`, the others from `app-icon.svg`. |

The window passes all the PNG sizes to Swing (`Window.setIconImages`), and the operating system
picks the most suitable one for the title bar, task bar or window switcher; where and how the icon
appears depends on the platform and the desktop environment (on Linux, Java hands the window
manager the sizes up to 128 pixels). The images are loaded from the classpath, so they work the
same from the IDE and from the JAR, which includes the whole folder. Nothing is rendered at run
time and no SVG library is used. If a PNG file is missing or cannot be read, a warning is logged
and the other sizes are used; without any, the window keeps the platform's default icon and the
application works as usual. The same files are meant to be reused for packaging (the
Debian package uses `app-icon-512.png` for its menu entry; see
[Native packaging](#native-packaging)) and in documentation.

### Regenerating the PNG files

After changing an SVG file, render every PNG again from it, never by enlarging a smaller PNG. The
committed files were rendered with [librsvg](https://gitlab.gnome.org/GNOME/librsvg) 2.61, the
library behind `rsvg-convert` (on Debian or Ubuntu, package `librsvg2-bin`):

```bash
cd src/main/resources/com/github/lrsegura/hybridworkcalendar/ui/icons
rsvg-convert --width 16 --height 16 --output app-icon-16.png app-icon-16.svg
for size in 32 48 64 128 256 512; do
  rsvg-convert --width "$size" --height "$size" --output "app-icon-$size.png" app-icon.svg
done
```

Inkscape 1.x gives an equivalent result
(`inkscape app-icon.svg --export-type=png --export-width=64 --export-height=64 --export-filename=app-icon-64.png`),
with slightly different anti-aliasing. Then run `mvn clean verify`: `ApplicationIconsTest` checks
that every size exists, has the declared dimensions and transparent corners, and uses the palette
above.

## License

MIT — see [LICENSE](LICENSE).

### Third-party software

The executable JAR bundles these libraries, each licensed under the
[Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0):

- [FlatLaf](https://github.com/JFormDesigner/FlatLaf) (Copyright FormDev Software);
- [Apache PDFBox](https://pdfbox.apache.org/), Apache PDFBox io and Apache FontBox, and
  [Apache Commons Logging](https://commons.apache.org/proper/commons-logging/)
  (Copyright The Apache Software Foundation). PDFBox and FontBox include third-party material, such
  as the Adobe Glyph List, Unicode data and the Liberation Sans font, under the terms given in their
  license files.

The JAR keeps FlatLaf's license as `META-INF/LICENSE`, the license of this project as
`META-INF/LICENSE-hybrid-work-calendar.txt`, the unchanged license and notice files of the other
libraries in `META-INF/licenses/<library>/`, and a `META-INF/NOTICE` that describes them all.
After updating one of these libraries, copy its new license and notice files into
`src/main/resources/META-INF/licenses/`; `ThirdPartyLicensesTest` fails until they match. **Help →
About → Third-party licenses** summarizes the same list (`info/BundledLibrary`), which the same
test keeps equal to the libraries actually bundled.
