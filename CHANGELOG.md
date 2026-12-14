# Changelog

All notable changes to Hybrid Work Calendar are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Each release has a Git tag
`v<version>` and a [GitHub Release](https://github.com/LRSegura/Hybrid-Work-Calendar/releases)
with its files; see "Releasing a new version" in the README.

## [Unreleased]

### Changed

- The release notes of a development (SNAPSHOT) build with no documented changes say so instead
  of failing; a stable release without documented changes is still rejected. CI runs regression
  checks of the release notes script.
- Dependabot opens weekly pull requests that update the GitHub Actions of the workflows.

## [0.1.0] - Unreleased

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

[Unreleased]: https://github.com/LRSegura/Hybrid-Work-Calendar/commits/main
[0.1.0]: https://github.com/LRSegura/Hybrid-Work-Calendar/releases/tag/v0.1.0
