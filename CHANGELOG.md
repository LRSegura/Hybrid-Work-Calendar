# Changelog

All notable changes to Hybrid Work Calendar are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Each release has a Git tag
`v<version>` and a [GitHub Release](https://github.com/LRSegura/Hybrid-Work-Calendar/releases)
with its files; see "Releasing a new version" in the README.

## [Unreleased]

### Added

- New schedule type **One on-site day every 4 weeks**, chosen in **Schedule type** next to the
  existing **Weekly cycle**: one chosen working day (Monday to Friday) of the selected week is
  on-site, every other working day is remote, and the same weekday is on-site again every 28 days,
  in past and future months alike. The week and the day can be chosen in either order; nothing is
  applied or saved until **Generate**, and **Reset** returns to the weekly 3×1 settings.

### Changed

- The configuration file is now written with `schemaVersion=2`, which names the schedule type
  (`scheduleType`) and holds only the entries of that type (`onSiteDay` for the new type). Files
  of version 0.1.0 (`schemaVersion=1`) still load unchanged and are converted by the next
  **Generate** or **Reset**; version 0.1.0 does not read files written in the new format.
- The minimum window width is now 1000 pixels (previously 720) at 100% scale, so that the schedule
  settings stay on one row at the minimum size.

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

[Unreleased]: https://github.com/LRSegura/Hybrid-Work-Calendar/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/LRSegura/Hybrid-Work-Calendar/releases/tag/v0.1.0
