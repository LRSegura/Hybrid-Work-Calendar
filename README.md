<p align="center">
  <img src="src/main/resources/com/github/lrsegura/hybridworkcalendar/ui/icons/app-icon-256.png"
       alt="Hybrid Work Calendar icon: a calendar with a house and an office building" width="128" height="128">
</p>

<h1 align="center">Hybrid Work Calendar</h1>

<p align="center">
  An open-source Java Swing desktop application for visualizing and managing recurring hybrid work schedules.
</p>

Hybrid Work Calendar shows a large monthly calendar in which every working week is marked as
**remote** or **on-site**, following a repeating cycle such as one on-site week followed by three
remote weeks. You choose how many weeks of each kind the cycle has and which calendar week starts
the on-site block; the application then classifies any past or future week. It runs entirely
offline and keeps only the last applied cycle and the chosen theme in a small local file.

It is not an appointment, attendance or HR tool: there are no holidays, vacations, exceptions,
accounts or synchronization.

## Requirements

- JDK 25 (check with `java -version` and `mvn -version`)
- Maven 3.9 or newer, to build
- A graphical desktop to run the application (verified on Linux; the code uses only portable Java
  APIs, but Windows and macOS have not been tested)

The only runtime dependency is [FlatLaf](https://www.formdev.com/flatlaf/) 3.8, which gives the
interface its look; the build bundles it into the executable JAR, so running the application needs
only the JDK. JUnit is used for tests only.

## Build and test

```bash
mvn clean verify
```

This compiles the code, runs all automated tests and builds
`target/hybrid-work-calendar-0.1.0-SNAPSHOT.jar`, a self-contained executable JAR that includes
FlatLaf (the Maven Shade plugin also leaves the JAR without dependencies as
`target/original-hybrid-work-calendar-0.1.0-SNAPSHOT.jar`). Once Maven has downloaded the
dependencies, later builds also work offline (`mvn -o clean verify`). The build fails early with a
clear message if it is not run on JDK 25 or newer. Tests run headless (`java.awt.headless=true`), never open windows,
and never touch your real configuration: every file test uses a temporary directory.

To run only the tests:

```bash
mvn clean test
```

## Run

After building:

```bash
java -jar target/hybrid-work-calendar-0.1.0-SNAPSHOT.jar
```

or, from the compiled classes, with FlatLaf from the local Maven repository:

```bash
java -cp target/classes:$HOME/.m2/repository/com/formdev/flatlaf/3.8/flatlaf-3.8.jar com.github.lrsegura.hybridworkcalendar.Main
```

(on Windows, separate the classpath entries with `;` instead of `:`).

The application starts with the theme saved in the configuration file, or with the Light theme if
none is saved (see [Themes](#themes)). If the look and feel or its theme resources cannot be
loaded, it reports the error in a dialog and on the standard error output, and exits with status 1.

### Display scaling

FlatLaf follows the scale factor of the desktop. To force one, for example on Linux desktops that
do not report it, start the application with `-Dflatlaf.uiScale`:

```bash
java -Dflatlaf.uiScale=1.5 -jar target/hybrid-work-calendar-0.1.0-SNAPSHOT.jar
```

Window sizes grow with the scale factor (the initial size is 1000×760 and the minimum 720×560 plus
the height of the menu bar, 720×585, at 100%), but never beyond the usable screen area. The menu
bar is added to the minimum height so that the calendar keeps the room it needs to show the work
mode in all six weeks.

## Usage

1. Set **Remote weeks** and **On-site weeks** (whole numbers from 1 to 52). Without a saved
   cycle, the defaults are 3 remote weeks and 1 on-site week (3×1).
2. Select the first on-site week: click any day of a row, weekends included, or move between rows
   with the Up/Down arrow keys and press Enter or Space. The whole week (Sunday to Saturday) is
   selected and its range is shown in the **First on-site week** field, for example
   `Dec 13 – Dec 19, 2026`.
3. Press **Generate**. The cycle is saved and then applied: Monday to Friday are colored and
   labeled `Remote` (green) or `On-site` (orange), in past and future months alike. Saturday and
   Sunday always stay neutral gray.
4. Changing the spinners or the selected week has no effect, and is not saved, until you press
   **Generate** again. Generating again replaces the cycle for every date.
5. Use the arrow buttons on either side of the month to change month and **Today** to return to
   the current month. Navigation keeps the selection and is never saved.
6. **Reset** saves the state without a cycle, then removes the cycle and the selection, restores
   3×1 and returns to the current month.

The applied cycle is summarized above **Reset** and **Generate**, for example
`Active: 3 remote + 1 on-site` (its tooltip names the first on-site week), separately from the
pending values in the fields. Messages appear below the fields.

The next time the application starts, it restores the last generated cycle (spinners, selected
week and colors) and shows the current month, without pressing **Generate**.

The legend explains the colors; today has a red border and the selected week a blue one. Every
day also has a tooltip describing its date and work mode.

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

### Example patterns

The notation **R×O** means *R remote weeks × O on-site weeks*. The cycle always starts with the
on-site block, so the selected row is the first on-site week. The dates below are only an example.

**3×1**: select one row; it is on-site, the next three weeks are remote, and so on.

| Week starting | Mode (Monday–Friday) |
| --- | --- |
| Sun, Dec 6, 2026 | Remote |
| **Sun, Dec 13, 2026** (selected) | **On-site** |
| Sun, Dec 20, 2026 | Remote |
| Sun, Dec 27, 2026 | Remote |
| Sun, Jan 3, 2027 | Remote |
| Sun, Jan 10, 2027 | On-site |

**2×2**: select only the first of the two on-site weeks; the second follows automatically.

| Week starting | Mode (Monday–Friday) |
| --- | --- |
| Sun, Dec 6, 2026 | Remote |
| **Sun, Dec 13, 2026** (selected) | **On-site** |
| Sun, Dec 20, 2026 | On-site |
| Sun, Dec 27, 2026 | Remote |
| Sun, Jan 3, 2027 | Remote |
| Sun, Jan 10, 2027 | On-site |

A week that spans two months or years, such as Dec 27, 2026 – Jan 2, 2027, keeps the same mode
in both months.

## Configuration file

The last applied cycle and the chosen theme are stored locally in a Java properties file:

| System | Location |
| --- | --- |
| Linux, macOS | `~/.hybrid-work-calendar/config.properties` |
| Windows | `%USERPROFILE%\.hybrid-work-calendar\config.properties` |

The location is derived from the Java `user.home` property. No other data is stored (no window
size, visited month, history or personal data), and nothing is sent over the network.

With an active cycle and the Dark theme:

```properties
schemaVersion=1
remoteWeeks=3
onSiteWeeks=1
referenceWeekStart=2026-12-13
theme=DARK
```

- `remoteWeeks` and `onSiteWeeks` are whole numbers from 1 to 52.
- `referenceWeekStart` is the Sunday of the first on-site week, as an ISO-8601 date
  (`yyyy-MM-dd`). Empty means that no cycle is active.
- `theme` is `LIGHT` or `DARK`, exactly as written here. It is optional: a file without it, such as
  one written by an earlier version, is valid and uses Light; it is not rewritten for that reason,
  and gets the property on its next save. `schemaVersion` stays `1`.
- On first start, the directory and the file are created with `remoteWeeks=3`, `onSiteWeeks=1`,
  an empty `referenceWeekStart` and `theme=LIGHT`. **Reset** writes the same cycle values and keeps
  the saved theme, so after **Reset** in Dark the file holds `referenceWeekStart=` and `theme=DARK`.

The file is written by **Generate**, **Reset** and a theme change, immediately, and never when the
application closes. **Generate** and **Reset** save before the new state is shown. Every save reads
the current file and changes only its own entries: **Generate** and **Reset** keep the theme, and
a theme change keeps the cycle exactly as the file holds it, even if it is invalid. Each write goes
to a temporary file in the same directory, which then replaces `config.properties` (atomically
where the file system supports it, otherwise with a plain replace), so the file is never left
half-written. File operations run in the background, one at a time and in the order they were
requested, so quick theme changes or a theme change during **Generate** lose nothing; closing the
window lets queued saves finish. **Generate** and **Reset** are disabled while one of them is in
progress.

### Errors and recovery

- If the file is unreadable, malformed, has an unknown `schemaVersion`, out-of-range week counts,
  or a `referenceWeekStart` that is not a valid Sunday, the application shows a warning and starts
  without a cycle. The file is **not** modified; fix it by hand, or press **Generate** or **Reset**
  to replace it. A valid `theme` is still restored if only the cycle values are invalid; if the
  file cannot be read at all or has an unknown `schemaVersion`, the application starts with Light.
- An invalid `theme` (for example `theme=UNKNOWN`) starts the application with Light and logs a
  warning on the standard error output; a valid cycle in the same file is restored, and the file
  is not modified. **Generate**, **Reset** or choosing a theme writes a valid value.
- A theme change never replaces a file it cannot keep as it is (unreadable, malformed or with an
  unknown `schemaVersion`): the theme stays active for the session and the message explains why
  it was not saved. **Generate** and **Reset** replace such a file, with the Light theme.
- If the file cannot be created on first start, a warning is shown and the calendar opens
  without a cycle; **Generate** and **Reset** try again.
- If saving a cycle fails (for example, the directory is read-only), an error is shown and the
  previous cycle stays active, both on screen and in the file.
- To start over completely, close the application and delete the `.hybrid-work-calendar`
  directory.

## Project structure

```text
src/main/java/com/github/lrsegura/hybridworkcalendar/
├── Main.java    Entry point; opens the window on the Event Dispatch Thread
├── domain/      Cycle calculation and month dates, without Swing or file I/O
├── config/      The configuration file (ApplicationConfigStore) and the saved theme
│                (ThemePreference), without Swing
└── ui/          Swing window, calendar grid, controls and the FlatLaf appearance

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
and `MainMenuBar` holds the View → Appearance menu. The theme files are unrelated to the user
configuration file.

`SPECIFICATION.md` describes the requirements and `AGENTS.md` the development conventions.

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
application works as usual. The same files are meant to be reused for future packaging (for
example `jpackage` and native installers) and in documentation.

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

The executable JAR bundles [FlatLaf](https://github.com/JFormDesigner/FlatLaf)
(Copyright FormDev Software), licensed under the
[Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0). The JAR keeps its license
as `META-INF/LICENSE`, the license of this project as `META-INF/LICENSE-hybrid-work-calendar.txt`, and
a `META-INF/NOTICE` that describes both.
