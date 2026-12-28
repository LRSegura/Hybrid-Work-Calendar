# Changelog

All notable changes to Hybrid Work Calendar are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Each release has a Git tag
`v<version>` and a [GitHub Release](https://github.com/LRSegura/Hybrid-Work-Calendar/releases)
with its files; see "Releasing a new version" in the README.

## [Unreleased]

## [0.4.0] - 2026-12-28

Fourth public release: work that is not hybrid, the first week of the cycle chosen in the annual view,
navigation with the mouse wheel, imported non-working days and company days off, a confirmation after each
export, layouts that adapt to the window, planning from today on, and monthly and annual work statistics.

**Compatibility:** 0.4.0 reads the configuration of every earlier release and does not rewrite it at startup.
What it saves may have the new `schemaVersion=3` and company days off: versions 0.1.0 to 0.3.0 cannot read a
file of that version, and ignore company days off in one that they can read. Going back to an earlier version
is not supported: back up `~/.hybrid-work-calendar/config.properties` before upgrading if you may need to
return to one.

### Added

- **100% on-site** and **100% remote** in **Schedule type**, for work that is not hybrid. They need no
  reference week or other settings: press **Generate** and the application becomes a vacation
  planner, also at the next start, with holidays, the saved plan, the search for the best dates and
  both exports. Nothing about a work cycle is shown or exported, so **Work Schedule** is disabled.
- The last hybrid cycle is kept while one of them is active. Choose its type again, in the planner, to
  get its settings back in **Work Schedule**; **Generate** applies them.
- The reference week can be selected in the **Annual** view too: click a date, or move to it with the
  arrow keys and press Enter or Space. The whole week is outlined, also across two months, and it is
  the same selection as in the monthly view. **Generate** still applies it.
- The mouse wheel, or the same gesture on a touchpad, over the calendar goes to the previous or next
  month, or year in the **Annual** view, as the arrows do. In **Annual** it no longer scrolls: the
  scroll bar moves within the year when the months do not fit.
- **Company days off**, apart from public holidays: dates on which your company does not work. They spend
  no vacation days, cannot start a vacation, have a pink square in both calendars and a line in the
  summary, and can be included in both exports.
- **Import...** adds public holidays or company days off from a local iCalendar file (`.ics`) or pasted
  text. You review the dates first, and nothing already registered is replaced. Whole-day events are
  read, and those that repeat every year; the rest are left out with the reason.
- Several consecutive days can be added at once with **Through**.
- After exporting to PDF or iCalendar, a small window shows where the file was saved, with **Open file**
  and **Show in folder**, which selects the file in your file manager, also on Linux desktops such as
  GNOME. Nothing is opened unless you ask for it. Where the system cannot select a file, its folder is
  opened.
- The calendar shows when a saved vacation is in progress or completed.
- **Work statistics** in **Work Schedule**: the on-site and remote working days and weeks that the month or year
  shown has from today on, their total and their percentages, without holidays, company days off and the days
  of your saved vacation.

### Changed

- The application plans from today on. Past dates are dimmed and cannot be chosen as the first week of a cycle or
  the start of a vacation, the calendar begins at the current month or year, and the search for the best
  dates begins today.
- A cycle has work modes only from the week you choose on: earlier days are neutral, instead of repeating the cycle
  backward. Cycles saved with a past week keep working as they were, with the same phase.
- On-site and remote days of a vacation are **Unavailable** when the cycle does not cover all of it.
- Exports hold nothing before today: PDF prints past dates and dates before the cycle without a work mode, and
  iCalendar has no events for them. An export is available only if the period has something left.
- The window adapts to its size, so nothing is cut in Spanish, with large scaling, or on a small screen: the
  settings, the toolbar and the legend move to more rows, the vacation summary goes below the calendar, dates
  use one line, and when even that does not fit, the content scrolls. It opens at 1100×800 and can be made
  smaller than before, down to 800×600.
- The dialogs open no larger than the screen, can be made smaller, and keep their final buttons in view.
- In Spanish, the legends, tooltips and export options say **Día feriado** and **Día de descanso**, as the rest of
  the application does.
- Exports suggest a file name that tells where they started: `work-calendar-2027-01.pdf` from **Work
  Schedule** and `vacation-calendar-2027-01.pdf` from **Vacation Planner**, or `calendario-laboral-` and
  `calendario-vacaciones-` in Spanish, instead of `hybrid-work-calendar-`. You can still type any name.
- **Reset** also removes the last hybrid cycle, kept with **100% on-site** or **100% remote**. Its tooltip now says what it removes and what it keeps.
- **Manage holidays...** is now **Non-working days...**, with a tab for each kind of day. **Apply** saves both.
- The configuration file has a new version (`schemaVersion=3`), written by **Generate** and **Reset**.
  Files of earlier versions keep working and are not rewritten at startup, but versions 0.1.0 to 0.3.0
  cannot use a file of the new version.
- Keyboard shortcuts: **Schedule type** is now `Alt+T` instead of `Alt+S` in English, and
  the button of the holidays, now **Días no laborables...**, is `Alt+L` instead of `Alt+G` in Spanish,
  so that they do not clash with other controls.

## [0.3.0] - 2026-12-26

Third public release: a vacation planner in the same calendars, with public holidays registered by
hand, one saved plan, a search for the best dates, and vacations and holidays in both exports.

### Added

- **Vacation Planner**, chosen with **Work Schedule** / **Vacation Planner** in the navigation bar:
  click a working day in the monthly or annual calendar, or choose it with the arrow keys and
  Enter, and enter the number of vacation days to see at once when the vacation ends, when you
  return to work, the calendar days and continuous days off, the weekday holidays, and the on-site
  days avoided and remote days covered by the active cycle. Weekends and holidays spend no
  vacation days. A number of days that is not valid stays as typed, with an explanation and without
  a result, until it is corrected. The planner also works without a cycle, and never changes one.
- **Manage holidays...** registers public holidays by hand, with an optional name. They are marked in
  both calendars and taken into account by the planner.
- **Save plan** keeps one vacation plan, shown again at the next start in both modes. Until then it is
  a simulation that is never saved; the plan can be replaced, restored or deleted, and replacing or
  deleting it asks first.
- **Find best dates...** compares every possible start in a range of up to 366 days and lists the best
  ten by on-site days avoided, continuous days off or weekday holidays.
- PDF documents show the vacation and the holidays of the period, and iCalendar files can include
  **Vacation days** and **Public holidays**, alone or with the work schedule, where they replace the
  workday of their date.

### Changed

- Both exports are now also available without an active cycle when there is a vacation or a holiday
  to export.
- The configuration file can hold the holidays (`holiday.<date>`) and the saved plan
  (`vacation.start` and `vacation.days`). They are optional entries, without a new schema version:
  files of earlier versions keep working and are not rewritten at startup. Going back to a version
  without the planner (0.2.0 or earlier) is not supported, so keep a copy of
  `~/.hybrid-work-calendar/config.properties` before upgrading if you may need to go back.

## [0.2.0] - 2026-12-24

Second public release: a second schedule type, an annual view, PDF and iCalendar export, a fuller
About window, and the interface in English or Spanish.

### Added

- New schedule type **One on-site day every 4 weeks**, chosen in **Schedule type** next to the
  existing **Weekly cycle**: one chosen working day (Monday to Friday) of the selected week is
  on-site, every other working day is remote, and the same weekday is on-site again every 28 days,
  in past and future months alike. The week and the day can be chosen in either order; nothing is
  applied or saved until **Generate**, and **Reset** returns to the weekly 3×1 settings.
- **Annual** view, chosen with **Monthly** / **Annual** in the navigation bar: the twelve months of
  a year at a glance (four by three at the usual window size, scrolling when space is short), with
  the colors of the active schedule of either type, neutral weekends, today and a description of
  every date. The arrows move by a year, **Today** goes to the current year, and clicking a month
  name opens it in the monthly calendar, where weeks are still selected. The view, the year shown
  and the scroll position are not saved; the application still starts in the monthly view, and
  the configuration file is unchanged.
- **File → Export to PDF...** (`Ctrl+E`): saves the month shown in the monthly view, or the twelve
  months of the year shown in the annual view, as a one-page A4 landscape PDF document with the
  active schedule of either type, its reference, a text label or `R`/`O` mark for every working
  day and a legend, in print-friendly light colors whatever the theme. Available once a schedule
  is active; unapplied changes are never exported. An existing file is replaced only after
  confirmation, a new file appears only once complete, and a failed export leaves no partial
  file; folders on file systems without hard links (such as FAT or exFAT drives) cannot receive a
  new export. Nothing is saved in the configuration file.
- **File → Export to iCalendar...** (`Ctrl+I`): saves the on-site days, remote days, or both of
  the month or year the calendar is on, chosen in a small dialog, as an iCalendar (`.ics`) file to
  import by hand into Google Calendar, Outlook, Apple Calendar, Thunderbird or another calendar
  application. Each workday becomes its own all-day event (`On-site Work` or `Remote Work`) marked
  as free; weekends are never included, and there are no repeating events, time zones, reminders
  or personal details. Available once a schedule is active, from either view; one export (PDF or
  iCalendar) at a time, written as safely as the PDF export. Choices without a matching workday
  create no file. Each export is a new snapshot, so importing again may duplicate events; nothing
  is saved in the configuration file, and no calendar service is contacted.
- **Help → About**: shows the icon, name and exact version of the running build (with
  `Development build` for a SNAPSHOT version), the description, author, copyright and MIT license,
  and buttons that open the project page and its issue list in the default browser. Two sections,
  collapsed at first, list the system information (application, Java, operating system,
  architecture and FlatLaf versions), which **Copy information** copies as text for an issue
  report, and the bundled third-party libraries with their licenses. It works offline and changes
  nothing in the application.
- The version shown comes from `pom.xml`, which Maven writes into the application at build time
  (`application-info.properties`); the release checks verify it in the JAR and the application
  image.
- Internationalization (English and Spanish): **View → Language** shows the whole application in
  **English** or **Español**, immediately and without restarting, keeping the schedule, pending
  values, view and scroll position. Menus, settings, both calendars, the legend, messages, tooltips,
  the standard dialogs, About and both exports follow the language; PDF documents and iCalendar
  event names (`Trabajo presencial`, `Trabajo remoto`) use the language shown when the export
  starts, and file names do not change. English remains the default whatever the operating
  system's language. The choice is saved as an optional `language` entry (`ENGLISH` or
  `SPANISH`) in the configuration file, without a new schema version; files without it start in
  English and are not rewritten. The release checks verify both translation files in the JAR.

### Changed

- The configuration file is now written with `schemaVersion=2`, which names the schedule type
  (`scheduleType`) and holds only the entries of that type (`onSiteDay` for the new type). Files
  of version 0.1.0 (`schemaVersion=1`) still load unchanged, are not rewritten at startup, and are
  converted by the next **Generate** or **Reset**; choosing a theme or a language alone keeps them
  in version 1. The language is an optional entry, not a third schema version. Version 0.1.0 does
  not read files written in the new format (it reports an unknown `schemaVersion` and starts
  without a cycle), so keep a copy of `~/.hybrid-work-calendar/config.properties` before upgrading
  if you may need to go back to 0.1.0.
- The minimum window width is now 1000 pixels (previously 720) at 100% scale, so that the schedule
  settings stay on one row at the minimum size.
- The executable JAR, the portable archive and the Debian package now also bundle Apache PDFBox
  3.0.8 with Apache PDFBox io, Apache FontBox and Apache Commons Logging (all Apache License 2.0),
  for the PDF export; their license and notice files are included in `META-INF/licenses/`. The JAR
  grows from about 1.3 MB to about 5.1 MB.

## [0.1.0] - 2026-12-14

First public release.

### Added

- Large, resizable monthly calendar (Sunday to Saturday, six weeks) that marks Monday to Friday of
  every week as **Remote** or **On-site**, in past and future months alike.
- Configurable repeating cycle of 1 to 52 remote weeks and 1 to 52 on-site weeks (3×1 by default,
  2×2 and any other combination), started from a whole calendar week chosen with the mouse or the
  keyboard.
- **Generate** and **Reset**, month navigation, **Today**, a legend, tooltips with the work mode of
  every day, and neutral weekends.
- Local configuration file, `~/.hybrid-work-calendar/config.properties`, that restores the last
  generated cycle and the chosen theme on the next start, is written safely, and is never
  overwritten silently when it is invalid.
- Light and Dark themes based on FlatLaf, switchable at run time from **View → Appearance** and
  remembered between sessions.
- Application icon for the window, the task bar and the desktop menu.
- Self-contained executable JAR that bundles FlatLaf and runs with Java 25.
- Native Linux application image and Debian package built with `jpackage`, with a private Java
  runtime, a desktop menu entry and integration with the GNOME dock; installing, upgrading and
  uninstalling keep the user configuration.
- Continuous integration on GitHub Actions, and an automated release workflow that publishes the
  Debian package, a portable Linux archive, the executable JAR and their SHA-256 checksums.
- Release notes for development (SNAPSHOT) builds with no documented changes, which say so
  instead of failing; a stable release without documented changes is rejected. CI runs regression
  checks of the release notes script.
- Dependabot, which opens weekly pull requests that update the GitHub Actions of the workflows.

[Unreleased]: https://github.com/LRSegura/Hybrid-Work-Calendar/compare/v0.4.0...HEAD
[0.4.0]: https://github.com/LRSegura/Hybrid-Work-Calendar/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/LRSegura/Hybrid-Work-Calendar/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/LRSegura/Hybrid-Work-Calendar/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/LRSegura/Hybrid-Work-Calendar/releases/tag/v0.1.0
