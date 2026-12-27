# AGENTS.md — Hybrid Work Calendar

## 1. Purpose of this file

This file provides context and working instructions for Codex and any other development agent working on this repository. Read it before planning, modifying, or generating code.

These instructions apply to the entire project unless more specific instructions exist for a subdirectory or an explicit user request changes the scope. Always follow the higher-priority instructions of the execution environment.

## 2. Project context

Hybrid Work Calendar is a Java desktop application that helps users identify their remote and on-site workweeks through a monthly calendar.

The application offers two hybrid schedule types (`ScheduleType`):

- **Weekly cycle** (`WEEKLY`, the default): the current pattern is 3×1, one on-site week followed by three remote weeks, repeating indefinitely. The application must support other patterns, such as 2×2, without code changes. The user provides the week counts and selects an entire calendar row as the first week of the on-site block.
- **One on-site day every four weeks** (`SINGLE_DAY_EVERY_FOUR_WEEKS`, RF-11, requested after 0.1.0): the user selects a row and chooses one working day (Monday–Friday) of it; that day is on-site, every other working day is remote, and the same weekday is on-site again every 28 days. It is not a calendar-month schedule.

The Sunday of the selected row identifies the reference. Work modes are calculated backward and forward from that reference. Saturday and Sunday are non-working days and appear visually disabled, but still allow row interaction.

Two more types are not hybrid (RF-18, requested after 0.3.0): `FULLY_ON_SITE` (`100% on-site`) and `FULLY_REMOTE` (`100% remote`). They have no reference, counts, or weekday, and there is no cycle to show: the vacation planner is then the main mode, and Work Schedule is disabled until a hybrid type is chosen. Do not confuse the schedule type, the planning mode (`Work Schedule | Vacation Planner`), and the calendar view (`Monthly | Annual`).

Next to the monthly calendar, an **annual view** (RF-12, requested after 0.1.0) shows the twelve months of a year at a glance with the same active schedule. The reference week can be selected in either view (RF-19, requested after RF-18), and a month heading of the annual view opens that month in the monthly one. The mouse wheel over either calendar goes to the previous or next period (RF-20). The application always starts in the monthly view.

`File → Export to PDF...` (**PDF export**, RF-13, requested after 0.1.0) saves the month shown (monthly view) or the twelve months of the year shown (annual view), with the active schedule, as a one-page A4 landscape PDF document in a file the user chooses. It never exports pending settings and changes no state or configuration.

`Help → About` (**About dialog**, RF-14, requested after 0.1.0) identifies the running build: icon, name, the exact Maven version (with `Development build` for a SNAPSHOT), author, copyright, MIT license, `GitHub` and `Report an issue` links, a collapsed `System information` section that can be copied, and a collapsed `Third-party licenses` summary. It is informational only: it writes nothing and changes no state.

`File → Export to iCalendar...` (**iCalendar export**, RF-15, requested after 0.1.0) saves the on-site days, remote days, or both of the cursor's month or year, chosen in an options dialog, as an RFC 5545 `.ics` file of independent all-day events that the user imports by hand into another calendar application. It is a static snapshot: no subscription, synchronization, online integration, alarm, or recurrence, and it changes no state or configuration.

`View → Language` (**internationalization**, RF-16, requested after 0.1.0) shows the whole interface, its dialogs, About, and both exports in English (the default, whatever the operating system's language) or Spanish, switched in place without restarting and restored at startup. It changes presentation only: the calendar, the schedule rules, and the colors are the same in both languages.

`Work Schedule | Vacation Planner` (**vacation planner**, RF-17, requested after 0.2.0) plans one vacation in the same two calendars: registered holidays and, as of RF-22, company days off, entered by hand or imported from local iCalendar data (RF-21), a start chosen directly in the calendar, a number of vacation days, the resulting dates and measures, one explicitly saved plan, both exports, and a search for the best dates. It never changes the work cycle.

After an export of either format, a **confirmation** (RF-23, requested after RF-22) shows where the file is, with `Open file`, `Show in folder`, and `Close`. The suggested file name tells the planning mode the export started in, its language, and its period.

This is not an appointment, attendance, human resources, or event management application. It is a local viewer of a repeating work cycle and a planner of one vacation, with local persistence of the last applied cycle, selected theme, language, holidays, and saved plan, without a database, and PDF and iCalendar export on demand.

## 3. Sources of truth

- `SPECIFICATION.md`: functional requirements, business rules, scope, proposed architecture, and acceptance criteria. Read it before implementing any functionality.
- `AGENTS.md`: technical conventions, constraints, and agent workflow.
- `README.md`: usage, build, and execution instructions, which must remain aligned with the actual code.
- Existing code and tests: describe the current implementation; they do not supersede requirements when a discrepancy exists.

If an explicit user instruction changes a requirement, update the affected documentation as appropriate. Do not silently resolve contradictions that change important business rules. If a minor, reversible decision does not prevent progress, choose the simplest option and document the assumption.

## 4. Technology stack and constraints

- Java 25 LTS as the compilation target and minimum runtime version; use `maven.compiler.release=25`. The Maven Enforcer rules require JDK 25 or newer and Maven 3.9.0 or newer; CI uses JDK 25.
- Swing and AWT for the graphical user interface.
- `java.time` for dates and the work cycle.
- `ResourceBundle`, `Locale`, and `MessageFormat` from the JDK for the interface texts (RF-16), in two UTF-8 bundles; no translation library or service.
- Maven as the build tool, with JAR packaging. Respect the existing namespace.
- Public repository under the MIT license; retain `LICENSE` and include license metadata in the POM.
- JUnit Jupiter is a test-only dependency (JUnit BOM 6.1.3 in the current POM). Surefire runs all Java tests headlessly.
- Permitted runtime dependencies, each authorized by the user after the MVP and packaged in a self-contained JAR with Maven Shade:
  - FlatLaf (`com.formdev:flatlaf`, currently 3.8) for appearance (FlatLaf Light and FlatLaf Dark themes).
  - Apache PDFBox (`org.apache.pdfbox:pdfbox`, currently 3.0.8, pinned with the `pdfbox.version` property) for PDF export (RF-13) only, with the runtime dependencies it requires: `pdfbox-io` and `fontbox` (same version) and `commons-logging`. Only the `export` package uses PDFBox. Keep it on the 3.x line; do not add other PDFBox modules (such as `pdfbox-tools` or `pdfbox-examples`) or libraries for PDF features.
  - Do not add other external runtime dependencies.
- The executable JAR carries the dependencies' license and notice files: FlatLaf's as `META-INF/LICENSE`, and those of PDFBox and its dependencies as identical copies in `src/main/resources/META-INF/licenses/<artifact>/`, because their own files share names; Shade leaves the originals out. When a dependency version changes, copy its files again (`ThirdPartyLicensesTest` fails until then) and keep `META-INF/NOTICE` up to date.
- Do not use Spring Boot, Quarkus, JavaFX, web frameworks, ORM, databases, or external services.
- Persist only the valid cycle, selected theme, language, holidays, and one saved vacation plan in `~/.hybrid-work-calendar/config.properties`, using `java.util.Properties` and `java.nio.file`; do not use databases, object serialization, or `java.util.prefs.Preferences`.
- Do not make network connections from the application. The About dialog's links are handed to the user's browser, and an exported file or its folder to the desktop (RF-23), through `java.awt.Desktop`, only when clicked and never with a shell command; the application itself requests nothing. PDF export must not read or scan system fonts either: it uses the standard Helvetica fonts, and `BundledFontMapper` keeps PDFBox from building its font cache in the user's home.
- Prioritize standard JDK APIs and a small architecture that is easy to understand and maintain.

Java 25, Maven, and MIT are confirmed decisions. If code already exists, inspect the POM and preserve its namespace. Do not migrate technologies or upgrade major versions without appropriate justification and authorization.

## 5. Expected architecture

Maintain a simple separation between the domain and the user interface:

| Class | Responsibility |
| --- | --- |
| `Main` | Loads configuration and the build information (`ApplicationInfo`) once off the EDT, resolves the saved language and logs the configuration warnings in English (`startupMessages`: English if the Spanish texts cannot be used, an error dialog and exit if the English ones cannot, whatever the warnings), installs the saved theme on the EDT (Light fallback) and the language's Swing locale, then creates and displays the main window. |
| `WorkMode` | Enum with `REMOTE` and `ON_SITE`: the classification of a date. |
| `ScheduleType` | Enum with `WEEKLY` and `SINGLE_DAY_EVERY_FOUR_WEEKS`, how a hybrid schedule repeats, and `FULLY_ON_SITE` and `FULLY_REMOTE`, which are not hybrid (`isHybrid()`). Its names are persisted; do not rename them. |
| `WorkSchedule` | Immutable configuration of any type and date classification, without Swing/AWT dependencies. Weekly constructor plus `singleDayEveryFourWeeks(...)`, `fullyOnSite()`, and `fullyRemote()`; type-specific getters, the reference included, throw `IllegalStateException` for the other types, so consumers check `getType()` first. `hybridCycleOf(schedule)` is the cycle to color, compare, or export, or null: use it instead of a null check of the active schedule. |
| `CalendarMonth` | Dates of the visible month (42 dates, rows identified by their Sunday), without Swing or work modes. |
| `Appearance` | The only class that installs a look and feel: the saved theme (or Light as a fallback) on the EDT before components are created, and runtime theme switching with validation, refresh, and failure recovery. Registers resources from `ui/theme`. Does not read or write files. |
| `ApplicationTheme` | Enum with `LIGHT` and `DARK` and their FlatLaf look and feel. |
| `ApplicationIcons` | Loads icon PNGs from `ui/icons` on the classpath using `ImageIO`; skips missing or unreadable files with a warning. |
| `MainFrame` | Main window (title, icon, size, closing behavior, and menu bar); contains `MainPanel`; opens one `AboutDialog` at a time. Owns the language shown: `chooseLanguage` loads and checks the texts, `presentLanguage` applies them to the actions, the panel, and the menu bar in place (shown again in the previous language if that fails), then the panel saves the choice; `useLocale` sets the component and `UIManager` default locales for the standard dialogs, also after a theme change. |
| `MainMenuBar` | `File → Export to PDF...` and `Export to iCalendar...`, `View → Appearance → Light/Dark`, `View → Language → English/Español` (autonyms, the item of the language shown checked), and `Help → About` menus; texts, mnemonics, and descriptions from `applyLanguage`; the theme items are synchronized with the installed theme; About is always enabled and runs the handler it is given. |
| `AboutDialog` | Application-modal dialog owned by the main window, titled `About Hybrid Work Calendar`: packs and keeps itself within the usable screen, centers on the owner, `Close` as default button with initial focus; disposed by `Close`, Escape, or the window control. Production browser (on a virtual thread) and clipboard adapters. |
| `AboutPanel` | Headless-testable About content: identity, links, collapsed `System information` (with `Copy information`) and `Third-party licenses` sections with accessible expanded state, selectable messages, `Close` and Escape. Browser opener, its executor, and clipboard injected (`LinkOpener`, `ClipboardWriter`). |
| `ApplicationInfo` | Immutable build information from the Maven-filtered `info/application-info.properties`: name, exact version (`Unknown` if missing, blank, malformed, or unresolved), development indicator (`-SNAPSHOT` only), GitHub project and issue addresses (validated, with the established address as fallback), FlatLaf version. In `info`, without Swing. |
| `SystemInformation`, `DiagnosticReport` | Java version, operating system, and architecture from system properties, and the labeled entries the About dialog shows and copies as deterministic plain text; nothing personal. In `info`. |
| `BundledLibrary` | The runtime libraries in the JAR with their license and license files, for the About summary; checked against the dependencies by `ThirdPartyLicensesTest`. In `info`. |
| `MainPanel` | Window content: input (schedule type, week counts or on-site day, shown by type), validation, candidate construction, the `Monthly` / `Annual` view selector, navigation with one cursor shared by both views, and coordination of pending, active, and persisted state. It is a panel so that it can be tested without a graphical environment. |
| `CalendarPanel` | Presentation of dates, work modes, row hover and selection; communicates the selected week. |
| `CalendarView` | Enum with `MONTHLY` and `ANNUAL`: the calendar shown in the central area, for the session only (never persisted). |
| `AnnualCalendarPanel` | Annual overview: twelve `CompactMonthPanel`s for a year, the current date, and the active schedule it is given, in a vertically scrolling grid of up to four columns; reports the month the user opens and the week (RF-19) or vacation start the user chooses. Shows the pending week it is given on its dates of the year. No file access, no schedule state of its own. |
| `CompactMonthPanel` | One miniature month: heading button that opens it, `Su`–`Sa` headings, and 42 slots from `CalendarMonth`, adjacent-month slots blank; work modes from `WorkSchedule`. Paints the outline of the selected week around its dates of the month. |
| `CompactDayCell` | One compact slot (`JLabel`): day number on the work-mode color, today outline, description as tooltip and accessible name, or an empty placeholder; not focusable. |
| `WheelNavigation` | The only mouse wheel policy (RF-20), one instance per calendar: a listener on its content, notches added up from their parts, at most one step per event and 120 ms, by event times and without timers. Reports -1 or 1. |
| `PdfExportAction` | `Export to PDF...` action: enabled with an active schedule and no export of either format in progress (and checked again when run); captures the `CalendarExportRequest` before the save dialog; save dialog loop through `ExportDestinations`; one export at a time on the shared file executor; outcome reported on the EDT. Dialogs and exporter are injected for tests. |
| `ICalendarExportAction` | `Export to iCalendar...` action (RF-15): same eligibility; captures a `Snapshot` (active schedule, cursor, view) before any dialog; options loop (no-match message and unsupported years reopen the options with the choice kept); save dialog loop; one export on the shared file executor; outcome reported on the EDT. Dialogs and exporter are injected for tests. |
| `ICalendarOptionsPanel`, `ICalendarExportDialogs` | The options content (`Export period` and `Include workdays` radio groups, suggested file name, `Export...`, `Cancel`, Escape), headless-testable, and its application-modal dialog titled `Export to iCalendar`, plus the iCalendar file dialogs and the no-match message. |
| `ExportGuard` | The one export in progress shared by both formats, held from an action's first dialog until it is cancelled or its file is written; refreshes both actions' enabled state. EDT only. |
| `ExportFileDialogs`, `ExportDestinations` | The file dialogs every export uses, and the shared save dialog loop (extension, folder, and replacement checks), cleanup note, and menu shortcut key. |
| `ExportCompletion` | What both actions give to their success handler, only after publication (RF-23): the published file, the note about a temporary file, and the status message. Never take a path from a status text. |
| `ExportConfirmations` | One confirmation for each completion, in an event of its own, one at a time, waiting for any other modal dialog of the window, and none once it is closed. Its `Host` is replaced in tests. |
| `ExportCompletionPanel`, `ExportCompletionDialog` | The headless-testable content of the confirmation (requests one at a time on the executor it is given, late outcomes ignored after dismissal), and its application-modal dialog, with a virtual thread for each request. |
| `ExportedFileLauncher`, `DesktopService` | The checks, fallback, and localized outcome of `Open file`, `Show in folder`, and `Open folder`, and the only calls to `Desktop` for files. Blocking: never on the EDT or the file executor. |
| `WindowPlacement` | Keeps the application's own dialogs on their screen. |
| `FileChooserExportDialogs` | An export's Swing dialogs (`JFileChooser` save dialog titled `Export calendar to PDF` or, from `forICalendar`, `Export calendar to iCalendar`, replacement confirmation, problems); last folder remembered for the session only. |
| `CalendarExportRequest` | Immutable export request (`ExportScope.MONTH`/`YEAR`, period, captured active `WorkSchedule`, captured language from `inLanguage`, captured `ExportOrigin` from `startedFrom`), period title in that language, first day and exclusive end, and the only builder of the suggested file name (`.pdf` or another extension). In `export`, without Swing. |
| `WorkdayFilter`, `ICalendarExportRequest` | Which workdays an iCalendar file holds (`ON_SITE_ONLY`, `REMOTE_ONLY`, `ON_SITE_AND_REMOTE`), and the immutable request: period, filter, and its workdays (Monday–Friday, modes from `WorkSchedule`), refusing periods outside the years 0001–9999. In `export`. |
| `ICalendarExporter`, `ICalendarContentWriter` | Write the RFC 5545 file of a request (one transparent all-day event per workday, random UIDs, UTC `DTSTAMP` from an injectable clock) to a stream or, through `ExportFiles`, to a file; refuse a request without events. The package-private writer does UTF-8, CRLF, 75-octet folding, and TEXT escaping with the JDK only. |
| `PdfCalendarExporter` | Writes the one-page document of a request with PDFBox to a stream or, through `ExportFiles`, to a file. No Swing, `ui`, or `config` dependency. |
| `ExportFiles` | PDF and iCalendar (`.ics`) file name rule and safe publication: complete temporary file in the destination folder, atomic move for a confirmed replacement, hard link for a new file (never overwriting a file created meanwhile, never exposing a partial one; refused on file systems without hard links), cleanup on failure; a cleanup failure after publication is returned in `Publication`, not thrown. Its `FileOperations` seam exists for tests only. |
| `PrintedMonth`, `ScheduleDescription`, `CalendarPages`, `PdfCanvas`, `PdfStyle`, `BundledFontMapper` | Package-private: printed slots from `CalendarMonth` and `WorkSchedule` (weekends always non-working), English schedule lines, monthly and annual layout, drawing helpers, the print palette and sizes, and the PDFBox font mapper that avoids system font scanning. |
| `ApplicationConfigStore` | Reads (schema versions 1 to 3), validates, and safely writes the local file (schedule of any type, last hybrid cycle, theme, and language; `saveLanguage` for the language alone); load warnings are `LocalizedMessage`s and saves return the `SavedPreferences` they leave; solely responsible for writing it; each save preserves entries it does not change, except the obsolete keys of the other schedule types; injectable path, no Swing dependency. |
| `ThemePreference` | Enum `LIGHT`/`DARK` for the saved theme, in `config`, without Swing or FlatLaf. |
| `StoredHybrid` | The last hybrid cycle read from the file with a schedule that is not hybrid, or its warning (shown, never logged). In `config`. |
| `SavedPreferences` | The theme, language, and last hybrid cycle a configuration save leaves in the file, so the window never counts a preference whose own save failed as saved; the language is empty for an empty or unknown entry, which choosing English then repairs. In `config`. |
| `ApplicationLanguage` | Enum `ENGLISH`/`SPANISH`: locale, autonym (`English`, `Español`), saved value (persisted; do not rename), English default. In `i18n`, JDK only. |
| `Messages` | The checked texts of one language from `i18n/messages*.properties` (no fallback to the host's locale): lookup, `MessageFormat` in that locale, month, weekday, date, and week-range names, and `render(Localizable)`. Immutable, cached per language, safe on any thread; passed explicitly, never a global current language. |
| `Localizable`, `LocalizedMessage`, `LocalizedValue` | A text rendered only when shown: a key with typed arguments (dates, months, counts, nested messages), so a status or warning is shown again in another language; identity, not text, tells messages apart. |
| `LocalizedReason`, `LocalizedIOException`, `LocalizedIllegalArgumentException`, `FileProblems` | Expected failures with a reason rendered in the language shown; `getMessage()` stays English for logs. `FileProblems` turns a file exception into a reason (`permission denied`, `no space left`...), keeping the operating system's own text as it is. |

The vacation planner (RF-17) adds:

| Class | Responsibility |
| --- | --- |
| `RegisteredDay` (`Holiday`, `CompanyDayOff`), `DayCategory` | A date with an optional name, a public holiday or a company day off (RF-22). In `domain`. |
| `HolidayCalendar` | The immutable collection of both categories, with the only working-day rule (`isWorkingDay`). In `domain`; do not repeat its conditions anywhere else. |
| `ImportedName` | A name of a calendar, checked before trimming and prepared for display once, in the background; the whole text of an invalid one is never given. In `imports`. |
| `CalendarImporter`, `ImportSource`, `ImportAnalysis`, `SkipReason` | Read a local file or pasted text as the dates it offers in a range of years and the events left out (RF-21): bounded, cancellable, stateless, never on the EDT. In `imports`, with its package-private reader and `YearlyRule`. |
| `ImportPreview`, `ImportPanel` | What may be added to the days in the dialog, without Swing, and the headless-testable content of the import dialog; an outcome that arrives after a change of the input is ignored. |
| `VacationRequest`, `VacationCalculator`, `VacationOutcome`, `VacationResult` | The start and count, the only vacation calculation, and its result or problem. In `domain`; do not derive vacation dates or measures anywhere else. |
| `VacationSearch`, `VacationObjective` | The bounded, deterministic search for the best starts, with that same calculator. In `domain`. |
| `CalendarOverlay` | The holiday, company day off, and vacation status of a date, given to the calendars and both exports. In `domain`. |
| `StoredPlanner` | The planner's entries read from the file, with their warnings (shown, never logged). In `config`. |
| `PlannerState`, `PlanningMode`, `CalendarPlan` | Holidays, saved plan, and simulation without Swing; the mode; what a calendar shows and lets choose. |
| `VacationPlanner` | Controller and settings section of the planner, hosted by `MainPanel`; saves on the shared file executor. |
| `VacationDaysFormatter` | The only parser of the vacation days field, for typing, focus loss, Enter, and the arrows; refused text stays as typed. The work-cycle spinners do not use it. |
| `LegendLayout` | Rows of the legend: one if it fits, otherwise two without a single entry on one. |
| `VacationSummaryPanel`, `HolidayManagerPanel`, `VacationSearchPanel`, `DateField`, `PlanMarks` | Summary, dialog contents (headless-testable), date input of the dialogs, and mark painting. |
| `PlannerDialogs`, `SwingPlannerDialogs` | The planner's dialogs, scripted in tests with `ScriptedPlannerDialogs`. |
| `EventCategory` | What an iCalendar file includes. In `export`. |

Use `domain`, `ui`, `config`, `export`, `imports`, `info`, and `i18n` packages under the project namespace. `imports` depends on `domain`, `i18n`, and the JDK only, and is used by `ui`. `i18n` depends on the JDK only; `config`, `export`, and `ui` use it, `domain` and `info` do not. `export` depends on `domain`, `i18n`, and PDFBox only; the iCalendar export uses the JDK only (no iCalendar library). `info` (build and runtime information for About) depends on nothing of the application and has no Swing. For a new Maven project, use `src/main/java` and `src/test/java`. The proposed namespace is `com.github.lrsegura.hybridworkcalendar`; preserve the repository namespace if already defined.

Small helper classes are allowed when they reduce duplication or facilitate testing. Do not introduce additional repository or infrastructure service layers, dependency injection containers, event buses, or generic interfaces without a real use case.

Do not duplicate the date classification algorithm in the UI or the export. `CalendarPanel`, `CompactMonthPanel`, and `PrintedMonth` must delegate to `WorkSchedule` and limit themselves to presentation and grid construction.

## 6. Business rules that must not be changed

1. Calendar weeks start on Sunday and end on Saturday; working days are Monday through Friday.
2. The reference (`referenceWeekStart`) is the Sunday of the selected row, identifying the first week of the on-site block (weekly cycle) or the week of the on-site day (single-day schedule). Individual calendar days are not selected, and a date is not entered in a text field; the single-day on-site weekday is chosen with the `On-site day` selector.
3. The weekly cycle starts with all on-site weeks, followed by all remote weeks. For 2×2, select only the first on-site row.
4. In 3×1 notation, the first number represents remote weeks and the second represents on-site weeks.
5. Single-day schedule: a date is `ON_SITE` only when `floorMod(weeks between referenceWeekStart and its Sunday, 4) == 0` and its weekday is the chosen `onSiteDay` (Monday–Friday); every other date is `REMOTE`. The interval is fixed at four weeks, not configurable, and never uses calendar months; a month may hold two on-site days.
6. Classify past and future dates, including weeks spanning months or years.
7. Use `Math.floorMod`, not `%` alone, for negative offsets.
8. Do not store a history of dates; calculate on demand with `ChronoUnit.WEEKS` between Sundays.
9. Validate integer counts from 1 to 52, non-null references that fall on Sunday, and, for a single-day schedule, a non-null `onSiteDay` from Monday to Friday.
10. Weekends have no work-mode color in the UI; the domain may classify them (by their week in a weekly cycle, as `REMOTE` in a single-day schedule). Holidays and vacations (rule 20) never change the classification; do not model other exceptions. Do not disable row interaction over weekends.
11. Pending schedule type, selection, spinners, and on-site day do not change the active cycle until a valid `Generate` has been successfully saved. Only the controls of the selected type are validated; hidden drafts are kept for the session but never applied or saved. An error preserves the last active cycle and is not reported as success.
12. `Reset` saves the state without a cycle and, if successful, returns to the weekly cycle with 3×1, clears the on-site day, selection, and hover, and returns to the current month without work-mode colors. Restarting must not recover a deleted cycle.
13. At startup, automatically restore the last valid saved cycle, its type, its reference, and its counts or on-site day; display the current month in the monthly view. Do not use illustrative dates as actual defaults.
14. Navigation, hover, and switching between the monthly and annual views do not change or save the cycle, the pending controls, or the selection; selection is identified by date, not by row index.
15. Annual view (RF-12): exactly the twelve months of the cursor's year, each real date once (adjacent-month slots blank), colored from the active schedule only. Its arrows move by a year keeping the month, `Today` goes to the current year and month, opening a month shows it in the monthly view without selecting anything, and a successful `Reset` returns to the monthly view of the current month. A date selects its whole week (RF-19) in Work Schedule while the pending type is hybrid, whatever the active schedule, and a vacation start in the planner (rule 20), which goes first; otherwise nothing. The week is `WorkSchedule.weekStartOf(date)`, marked on every date it has in the year and never on a blank slot. `MainPanel.selectedWeekStart` is the only pending reference: both views show it, and showing it never counts as a choice of the user.
    The mouse wheel (RF-20) over the content of the calendar shown, in both planning modes and whatever the schedule, does exactly what the arrows do: both end in `MainPanel.navigate`, and a step from the calendar that is not shown is ignored. In Annual it changes the year and never scrolls; the scroll bar and the keyboard scroll within the year. It selects, applies, and saves nothing.
16. PDF export (RF-13): enabled only with an active schedule, or with a holiday or vacation in the period shown (rule 20), and no export in progress. It exports the period shown (the month in Monthly, the twelve months of the year in Annual) with the active schedule, both captured on the EDT before the save dialog; pending controls are never exported, not even during a `Generate` save. One A4 landscape page in the Light print palette whatever the theme, real text and vector shapes, classification only from `WorkSchedule`, weekends always non-working, schedule lines with the reference, text labels (`Remote`, `On-site`, `Non-working day`) or `R`/`O` marks, and a legend. Default names of rule 23; a missing extension receives `.pdf`, other extensions are refused; an existing file is replaced only after explicit confirmation, and a failure never leaves a partial file or damages an existing document. Exporting changes no state and writes nothing but the chosen file.
17. About (RF-14): always enabled; shows the exact Maven version of the running build from the filtered resource (never a Java constant, the latest GitHub release, the Java version, or the Debian package version), `Development build` only for a `-SNAPSHOT` version, `Unknown` for a missing or invalid value; the author, `Copyright © 2026 Luis Rafael Segura`, and `MIT License` as in `LICENSE`. Links open only on click; system information is copied only on request and contains no personal data. Opening, using, or closing it changes no state and writes no file.
18. iCalendar export (RF-15): enabled only with something to export (an active schedule or, by rule 20, a valid vacation or a holiday) and no export of either format in progress (`ExportGuard`, shared with PDF export). The active schedule, cursor, and view are captured on the EDT before the options dialog; pending controls are never exported. The options offer the cursor's month (`Month — January 2027`) and year (`Year — 2027`) in both views, the month first in Monthly and the year first in Annual, and `On-site days only` (default), `Remote days only`, or `On-site and remote days`; they are never saved. The file holds one all-day event per matching Monday–Friday of exactly that period (no adjacent-month dates; weekends excluded before the filter; modes only from `WorkSchedule.getWorkMode`), with exactly `UID` (random UUID), `DTSTAMP` (UTC, one per file), `DTSTART;VALUE=DATE`, `DTEND;VALUE=DATE` (next day), `SUMMARY` (`On-site Work` or `Remote Work`), and `TRANSP:TRANSPARENT`, inside a `VCALENDAR` with `VERSION:2.0` and `PRODID:-//Hybrid Work Calendar//EN`; never `RRULE`, `TZID`, `VALARM`, attendees, or personal data. UTF-8 without BOM, CRLF, folding at 75 octets, TEXT escaping. A choice without workdays shows `No matching workdays in <period>. Choose another period or workday filter.` and creates no file; periods outside the years 0001–9999 are refused. Default names of rule 23, with the RF-13 extension, replacement, and safe publication rules. Each export has new UIDs, so reimporting may duplicate events.

19. Internationalization (RF-16): English (`ENGLISH`, default) and Spanish (`SPANISH`, neutral for Latin America) only; the language is never detected from the operating system, and the host's default locale never selects a text. `View → Language` holds `English` and `Español` in every language; the checked item is the language shown. A switch happens on the EDT, in place: texts checked first, then the window, both calendars (the hidden one too), status, actions, and menus; it keeps every state, pending setting, and queued operation, runs no `Generate` or `Reset`, and fires no selector action; then the language alone is saved. A failed switch shows the previous language again and saves nothing. The saved language is a no-op; choosing it after a failed save, or over an empty or unknown entry that `Generate` and `Reset` keep, saves it. Exports capture the language with their snapshot, before the first dialog; PDF marks `R`/`O` (English) and `R`/`P` (Spanish); only the iCalendar `SUMMARY` is translated (`PRODID` stays `-//Hybrid Work Calendar//EN`); suggested file names are in the captured language (rule 23). Branding, technical names, versions, addresses, the author, copyright, `MIT License`, and saved values are never translated.
20. Vacation planner (RF-17): a working day is Monday to Friday and neither a registered holiday nor a company day off (rule 21); the start must be one and is never moved; each working day from it spends one of the 1–366 days (default 20) and other days are skipped; years 0001–9999. Holidays are single dates, entered by hand or imported (rule 22), unique, with a name of at most 120 code points that is never translated or logged; weekend holidays change no calculation. The mode is not saved and starts in Work Schedule (in the planner with a schedule that is not hybrid, 6.2), which shows the saved plan and selects weeks as always; the planner shows the simulation and selects dates in both views. Simulations write nothing; only `Save plan`, `Delete saved plan...`, and the holidays' `Apply` do, and replacing or deleting the plan, unreadable `vacation` entries included, asks first. An invalid count shows no stale result. A holiday on the start invalidates the plan without changing or deleting it. `Reset` and `Generate` keep holidays, plan, and simulation. On-site and remote measures count vacation days only and are unavailable, not zero, without a schedule. The search tries each working day of a range of at most 366 days, orders by the chosen measure, the others (days off, on-site days avoided, weekday holidays, in this order), and the earliest start, and its result only becomes the simulation. Exports take the vacation shown, say when it is unsaved, never print holiday names in PDF, and in iCalendar an included vacation day or holiday replaces the workday of its date; the work schedule alone gives exactly the file of rule 18.
21. Company days off (RF-22): a second category beside public holidays, never merged with them. `HolidayCalendar.isWorkingDay` excludes both; `WorkSchedule` sees neither. A date may be in both: excluded once, counted as a weekday holiday and not as a company day off, both reasons shown, and one iCalendar event with both when both are included. The dialog edits one copy of both and `Apply` saves them in one write. A range (at most 366 days, weekends included) never replaces a registered day and tells the registered ones first. The measure, its line, and the legend entry appear only when relevant. The search objectives stay: `WEEKDAY_HOLIDAYS` means public holidays.
22. iCalendar import (RF-21): only a local file or pasted text, only on request; never an address, the clipboard by itself, or anything a calendar refers to. The user chooses the category; never infer it. Only `VALUE=DATE` events and `FREQ=YEARLY` rules are read; what is not certain leaves out the whole event or series with its reason, and must never give a partial or guessed date. A text that is not whole or exceeds a limit gives nothing. An import adds chosen dates to the draft of the dialog and never replaces, converts, or removes one; only `Apply` saves. A date with several names, invalid ones included, is selected only by the user, and no correction makes or changes that choice. A name with a forbidden character, at its ends too, or too long is invalid until the user corrects it; what is shown of it never becomes a name by itself. The proposed years are that of the calendar cursor. Rules, identifiers, sources, paths, and choices are neither saved nor logged. Do not replace the reader with a library, or extend the rules it accepts, without authorization; new rules need expected dates worked out independently.
23. End of an export (RF-23): suggested names are `work-calendar-` or `vacation-calendar-` (Spanish `calendario-laboral-`, `calendario-vacaciones-`) and `YYYY-MM` or `YYYY`, only from the captured `ExportOrigin`, language, and period. The origin is the planning mode when the export starts; never deduce it from what is exported, the simulation, the view, or the schedule type. Only a published file is confirmed, once, next to the status message; a cancellation, refusal, empty choice, or failure is not, and nothing is shown once the window is closed. Release the guard before the confirmation. Nothing is opened unless the user presses its button: `Close` is the default and has the focus. `Open file` never opens anything else in its place; `Show in folder` opens the folder only when showing the file is not supported, once, and says so. A failure of the desktop is told in the confirmation and is never an export failure; a success only says that the system was asked. The confirmation changes no file, state, or configuration.

### 6.1. Local persistence

- Path: `Path.of(System.getProperty("user.home"), ".hybrid-work-calendar", "config.properties")`. Do not use user-specific absolute paths or the repository directory.
- Create the directory and initial file on first startup. Use `schemaVersion=3`, `scheduleType=WEEKLY`, `remoteWeeks=3`, `onSiteWeeks=1`, `referenceWeekStart=` as the state without a cycle, `theme=LIGHT`, and `language=ENGLISH`. `language` (`ENGLISH`/`SPANISH`, RF-16) is optional like `theme`, with no schema change: absent means English without a rewrite; empty or unknown means English with a logged warning, without invalidating a valid cycle or theme; an unreadable, malformed, or unknown-schema file gives English and is kept. `theme` (`LIGHT`/`DARK`) is optional: its absence means Light, is not an error, and is not a reason to rewrite the file; an invalid value falls back to Light with a logged warning and does not invalidate a valid cycle. For an active weekly cycle, save `scheduleType=WEEKLY`, the counts, and the Sunday reference in ISO-8601 format (`yyyy-MM-dd` for ordinary dates); for a single-day schedule, save `scheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS`, the reference, and `onSiteDay` (`MONDAY`–`FRIDAY`), without counts or a recurrence interval. Saving one type removes the keys of the other.
- Schema version 1 (0.1.0, weekly only, no `scheduleType`) must keep loading unchanged and is never rewritten at startup; a theme-only save keeps it in version 1. Version 2 (0.2.0 and 0.3.0, the two hybrid types only) is read in the same way and never rewritten at startup either. `Generate` and `Reset` write version 3 (RF-18). A missing or unknown `scheduleType` in versions 2 and 3 is invalid, never read as weekly. Running an earlier version on a file of a later one is not supported (it reports an unknown schema).
- Read and validate all fields of the file's version and schedule type; on errors or an unknown version, display a warning in the language shown and open the initial view without silently overwriting the file. An explicit `Generate` or `Reset` may replace it.
- Write a temporary file in the same directory and replace the destination atomically when possible, with a documented fallback if the system does not support `ATOMIC_MOVE`. Clean up temporary files; do not truncate the valid file directly.
- Save immediately when applying `Generate` or `Reset` and after successfully installing a theme, not when closing or editing pending controls. Keep the previous state in memory if saving the cycle fails; if saving the theme fails, keep the theme for the session and report the error. `Generate` and `Reset` preserve the theme; saving the theme preserves the cycle as it exists in the file, and fails without modifying it if the file is unreadable or has an unknown schema. The language is saved the same way after a successful switch (`saveLanguage`, keeping the schema version and every other entry, invalid ones included); `Generate`, `Reset`, and theme saves keep it, even an invalid stored value; a failed language save keeps the language for the session and is retried by choosing it again, and a later cycle save does not count it as saved.
- Read the configuration once at startup, off the EDT and before creating the window, and install the saved theme and language before constructing components.
- Planner entries (RF-17), optional and without a schema change: `holiday.<yyyy-MM-dd>=<name or empty>`, `companyDayOff.<yyyy-MM-dd>=<name or empty>` (RF-22, both written by `saveHolidays`), and `vacation.start` with `vacation.days`, both or neither. Absent entries are valid and cause no rewrite. Each is validated by itself; invalid ones are reported on the status line without being logged, kept in the file, and discard nothing else. `saveHolidays`, `saveVacation`, and `deleteVacation` change only their own entries and refuse a file they cannot keep; every other save keeps them.
- Do not save window size or position, planning mode, vacation simulation, search options or results, visited month, calendar view, annual year or scroll position, hover, drafts, history, export folder or file names, iCalendar export options, expanded About sections, or personal data. Do not introduce external synchronization.
- Perform I/O off the EDT (for example, with `SwingWorker`), serialize operations, and update Swing on the EDT. Do not perform I/O in the domain or during calendar painting. PDF and iCalendar exports run on the same single-thread executor as configuration saves.
- Exported documents are not configuration: `ExportFiles` writes them completely to a temporary file in the chosen folder, then publishes them with an atomic move (confirmed replacement) or a hard link (new file, which fails if the name exists). There is no fallback to a copy, a non-atomic move, or a move without replacement: on a file system without hard links a new export fails with a clear reason. Once published, the export has succeeded; a temporary file that cannot be removed is reported as a warning with the success, never as a failure, and the document is never deleted.
- Inject the path into the persistence component and use temporary directories in tests. Never modify the user's actual configuration when running tests.
- Document the file location, format, restoration, reset, and error handling in the README.

### 6.2. Work that is not hybrid (RF-18)

- `FULLY_ON_SITE` and `FULLY_REMOTE` are applied only by choosing them and a successful `Generate`, never inferred from missing or invalid data, and are not the same as no schedule. They need no reference; hidden settings, invalid text included, are not read. Never invent a reference or counts for them.
- With one active, no calendar, legend, tooltip, summary line, search objective, or export shows a work mode or a cycle: `WorkSchedule.hybridCycleOf` decides. On-site measures are not applicable (their lines are hidden), while without a schedule they are `Unavailable`. `VacationObjective.ON_SITE_DAYS` is refused by the domain. PDF needs a holiday or vacation in the period and names the work mode; iCalendar has no work schedule.
- One rule, `MainPanel.isWorkScheduleAvailable()`: Work Schedule is available unless the active schedule is not hybrid and the chosen type is not either. `updateModeAvailability()` applies it to the mode, its button, and the place of the schedule type, active label, `Reset`, and `Generate`, which are the same components in the cycle settings and, while a schedule that is not hybrid is active, above the planner's summary. Do not duplicate those controls or scatter the rule among listeners.
- Choosing a hybrid type while one is active opens Work Schedule only to set the cycle up: neutral dates, no work exports, no hybrid measures or objective until `Generate` succeeds. The last applied hybrid cycle fills the settings of its type unless the user changed them since; the other type never takes its reference.
- The last applied hybrid cycle is kept in the file under `lastHybrid.` (the keys of a schedule with that prefix), only beside a type that is not hybrid. The save takes it from the file, never from a draft; a hybrid `Generate` and `Reset` remove it, and every other save keeps it, invalid entries included. Invalid entries are reported on the status line and discard nothing else.
- With one saved, the application starts in the planner, Monthly, current month. `Reset` works from the planner, returns to Work Schedule, and keeps the holidays, plan, simulation, theme, and language.

## 7. Code conventions

### Language and naming

- Code, class, method, variable, package, enum, and Java file names in English.
- Code, comments, logs, exception messages, and project documentation in English. User-visible text (buttons such as `Generate`, `Reset`, `Today`, captions, months, days, legends, tooltips, accessible names, messages, dialogs, and exported documents) comes only from `i18n/messages.properties` (English, the base) and `messages_es.properties`, which must hold exactly the same keys with the same `MessageFormat` arguments (`MessagesTest`); never hard-code a user-visible string or take one from an exception message. Add a key to both files, in UTF-8 with real accents; quote apostrophes as `''` in patterns with arguments. Month and weekday names come from the bundles, not from the JDK's locale data. Format saved values, ISO dates, technical timestamps, and file names with `Locale.ROOT`, never with the language or the host's locale. Do not translate keys, enum names, or saved values, and do not filter the bundles with Maven.
- Classes and enums in `PascalCase`; methods and variables in `camelCase`; constants in `UPPER_SNAKE_CASE`; packages in lowercase.
- Prefer descriptive names: `remoteWeeks`, `onSiteWeeks`, `referenceWeekStart`, `selectedWeekStart`, `hoveredWeekStart`, `visibleMonth`, `activeSchedule`.
- Avoid obscure abbreviations, generic names, and accented characters in Java identifiers.

### Design and style

- Use four-space indentation, conventional Java-style braces, and UTF-8.
- One public top-level class per file; keep imports explicit, without wildcards unless an existing convention requires them.
- Prefer `private final` fields and immutable objects where appropriate.
- Avoid mutable global state, unnecessary singletons, and exposure of internal fields.
- Keep methods small and focused, without duplicating business rules.
- Use `LocalDate` and `YearMonth`, not `java.util.Date`, `Calendar`, or dates converted to text for domain arithmetic.
- Do not introduce a manual date field. Strictly parse the persisted reference using `LocalDate.parse` and validate that it is a Sunday; do not silently normalize invalid dates.
- Handle expected input errors explicitly; do not swallow exceptions or catch `Exception` indiscriminately.
- Do not add Lombok or other dependencies to save trivial code.
- Write comments explaining non-obvious decisions (for example, `floorMod` for negative weeks), not redundant comments repeating what each line does.
- Respect existing conventions and formatting if compatible with these instructions; avoid unrelated mass reformatting.

## 8. Swing conventions

- Create and display the window using `SwingUtilities.invokeLater` or `EventQueue.invokeLater`.
- Create and modify Swing components on the Event Dispatch Thread (EDT).
- Use `BorderLayout`, `GridLayout`, `FlowLayout`, and other standard layout managers; avoid `null` layouts and absolute positioning.
- The main calendar must be a large, resizable monthly panel, not a DatePicker.
- The annual view replaces only the central calendar area (`CardLayout`); the settings, status, toolbar, and legend stay outside its scroll pane. At the initial size it shows the twelve months four by three without scrolling; when constrained it scrolls vertically and uses fewer columns, in row-major order, without shrinking the text or raising the minimum window size. The twelve month headings are Tab stops, and so is the grid of dates, as one, only while a week or a vacation start can be chosen; day cells are not focusable. Refresh it only while visible (and when shown), and in `refreshTheme()` also while hidden.
- AWT gives a wheel event only to the closest ancestor with a wheel listener. Keep one listener per calendar, on `CalendarPanel` and on the annual viewport, and add none to their children, which would hide events from it, nor a global one. Do not disable the wheel of the annual scroll pane: its scroll bar uses it.
- Represent 42 consecutive dates in six rows and seven columns (Sun–Sat), with day headers in a separate panel.
- Treat the row as the interaction unit: subtle hover across all seven cells and persistent single selection when clicking any cell, including Saturday and Sunday. The single-day on-site weekday is chosen with a standard keyboard-accessible `JComboBox`, not by redesigning cell interaction. Child components must receive/delegate events correctly; avoid flickering within the same row.
- Saturday and Sunday must look disabled (neutral), receive no work-mode color, and have no individual selection. Avoid `setEnabled(false)` if it prevents row events.
- Distinguish selection, hover, focus, today's indicator, and base colors; use borders or subtle tints. Do not clear selection when the cursor leaves or during navigation; identify it by the actual Sunday. Allow keyboard selection and display the selected range in English.
- The week must remain visually consistent when it spans a month or year boundary.
- Use a textual legend, indicate work mode in addition to color when possible, and highlight the current day without replacing its work-mode color.
- Keep editable control state separate from active configuration; commit pending spinner values before applying changes.
- When rebuilding the grid, use `revalidate()` and `repaint()` as appropriate.
- Do not block the EDT with expensive operations. Calculating 42 dates is lightweight; reserve background work for configuration I/O and PDF generation and writing, not ordinary calculations or cell creation.
- Export dialogs (save dialog, replacement confirmation, problems, and the iCalendar options and no-match message) are standard `JFileChooser`, `JOptionPane`, and `JDialog` dialogs behind `PdfExportAction.Dialogs` and `ICalendarExportAction.Dialogs`, so tests script them; tests never open a real dialog. The options content is the headless-testable `ICalendarOptionsPanel`; its headings and caption use the `optionsHeading` and `optionsHint` style classes, which reuse existing keys. The printed document has its own fixed Light palette in `export/PdfStyle`: it does not read `UIManager`, theme resources, or UI scaling.
- Vacation planner (RF-17): the mode selector is at the start of the toolbar and each mode has its own settings section; keep the planner's settings on one row at the minimum window size in both languages, also with DejaVu Sans. `CalendarPanel` and `AnnualCalendarPanel` select dates only while their `CalendarPlan` is selectable, and otherwise weeks; the annual dates have one focused date for both. Vacation strips, the holiday diamond, and the company square (pink, because blue is the selection) are painted by `PlanMarks` over the work-mode color, never instead of it, and the words in `DayCell` give way to the day number and the diamond in narrow cells.
- Avoid complex graphical customizations if standard Swing components satisfy the requirement.
- Define colors, radii, sizes, and typography in FlatLaf theme resources (`ui/theme/*.properties`) and apply them with style classes; do not scatter `UIManager.put()` calls or hard-coded colors throughout the code. Use `UIScale` to scale custom painting pixels and layout spacing, without scaling twice what FlatLaf already scales (FlatLaf borders, fonts, `iconTextGap`).
- Light and dark themes define the same `HybridWorkCalendar.*` keys (`FlatLightLaf.properties` and `FlatDarkLaf.properties`); shared definitions belong in `FlatLaf.properties`. Every new color key must be added to both files and validated with `CalendarStyle.requireDefaults()` and contrast tests.
- Application icon: `ui/icons/app-icon.svg` is the design source and `app-icon-16.svg` is its simplified 16 px version; PNGs (16 to 512 px) are regenerated from them using `rsvg-convert` (procedure in `README.md`) and tracked in version control. Do not render SVG or add libraries for it at runtime. The icon is the same in all themes: do not reload or replace it when switching themes. Do not change the design without regenerating all PNGs and running `ApplicationIconsTest`.
- About dialog (RF-14): a new `AboutDialog` per opening, modal, so it needs no `refreshTheme()`; its texts use the `aboutTitle`, `aboutSecondary`, `aboutBadge`, and `aboutSection` style classes, which reuse existing color keys. Expandable sections are borderless header buttons whose accessible state set reports `EXPANDED` or `COLLAPSED`; the `Close` row stays outside the scrolling content. Escape is bound in the dialog's window only. Tests never create the dialog (it needs a display): they test `AboutPanel` with scripted browser and clipboard, and never touch the real clipboard or open a browser.
- The language can change at runtime (RF-16): keep model values (enums, dates) in components and render them with the current `Messages`; a component that shows text implements `applyLanguage(Messages)` (texts, mnemonics from `*.mnemonic` keys, tooltips, accessible names, measured sizes), without changing state, firing listeners, or reinstalling the look and feel. Combo boxes keep their enum models and change renderers only. Keep status and warnings as `Localizable` and render them when shown; compare messages by identity, never by text. Information about one planning mode is shown with that mode (`showInfo(PlanningMode, ...)`) and goes when it is left; errors and warnings stay. A new dialog takes the language when it opens; modal dialogs prevent a switch while they are open.
- The theme can change at runtime: do not store theme colors in static fields; a component that sets colors, icons, borders, or font-measured sizes must update them in its `refreshTheme()` method, without changing state or executing actions. Do not use `FlatEmptyBorder` or other `UIResource` objects for custom margins (Swing replaces them when updating delegates); use `CalendarStyle.padding(...)`.

## 9. Tests and commands

The work cycle algorithm must be testable without launching the UI or depending on a display server. Add or update automated tests when modifying logic.

Minimum expected coverage:

- 3×1 and 2×2 patterns, as well as boundary values.
- Sunday reference, weeks before and after it, block boundaries, and Saturday/Sunday transition.
- Month and year transitions, leap-year months, and months occupying six rows.
- Validation of counts, null reference, non-Sunday reference, and invalid file.
- Row selection from any day, neutral weekends, hover and navigation without changing active state.
- First startup, save/load, persistent reset, corrupt file or unknown version, write error, and no saving of pending edits; use `@TempDir`.
- Saved theme: default, files without `theme`, invalid values, mutual preservation of cycle and theme, save errors and retry, consecutive changes, and startup with the saved theme.
- Single-day schedule: every working weekday, 1 on-site and 19 remote working days per 28 days, weeks −4 to +5, far dates, leap day, validation and equality; version 1 compatibility, version 2 round trips, migration, type switching without stale keys; UI selectors, hidden controls, pending state, edits during a save, restoration, and `Reset`.
- Periodic repetition of the cycle and dates far from the reference.
- Annual view: twelve months in order, Sunday-first columns, each date once (365/366, leap day), blank placeholders, parity with `WorkSchedule` and the monthly calendar for both schedule types, today, month headings with mouse and keyboard, cursor rules for both views, pending versus active state, `Generate` and `Reset` from Annual, saves in progress, no file writes when navigating, layout at the initial and minimum sizes, and both themes (including a hidden view).
- About dialog: filtered build information against the Maven version passed by Surefire (`hybridworkcalendar.test.projectVersion`), stable and malformed values injected through `ApplicationInfo.of(Properties)` (never by editing the POM), runtime fields and the exact copied text without personal data, panel identity and sections, scripted links and clipboard with failures, menu structure and availability, no configuration write or state change, and the library list against the dependencies.
- PDF export: open the generated documents with PDFBox (`Loader`, text with positions, `PDFRenderer`) rather than checking only a header or comparing bytes (each document has a unique identifier); one A4 landscape page, title and schedule lines, each date once under its weekday, labels and marks equal to `WorkSchedule` for both schedule types and years before and after the reference, leap years, margins and overlaps; file name rules, confirmed and refused replacement, failures without partial files, publication only of the complete file (simulated failures through `ExportFiles.FileOperations`, without sleeps), unsupported hard links, cleanup failures after publication reported as success with a warning, `@TempDir` only; action enablement, capture before the dialog, pending edits and saves in progress, one export at a time, no state or configuration change; identical license copies (`ThirdPartyLicensesTest`).
- Internationalization (RF-16): bundles with identical keys and arguments, valid patterns, UTF-8 accents, no host fallback (`MessagesTest`, also on a Spanish or Turkish host locale restored after the test); startup language and fallbacks; the language entry against every persistence case (`ApplicationConfigStoreLanguageTest`); Spanish menus, mnemonics, accelerators, listeners, failed switches, state kept across switches, status re-rendering, save failures and retries, rapid switches, theme combinations, export snapshots (`LanguageSwitchTest`); Spanish dialogs and About (`LocalizedDialogsTest`); Spanish PDF and iCalendar content, fonts, margins, and counts (`LocalizedExportTest`); Spanish layout with no cut text at the minimum and initial sizes, valid whether the settings fit on one row or wrap (the CI font, DejaVu Sans, is wider than many desktops'). Never change the JVM's default locale outside a test that restores it.
- End of an export (RF-23): `ExportFileNameTest`, `ExportCompletionTest` (real panel, actions, and writers, with recorded confirmations), `ExportedFileLauncherTest` and `ExportCompletionPanelTest` with `FakeDesktop`. Never call the real `Desktop` in a test, and run a scripted file executor off the EDT.
- Vacation planner (RF-17): expected dates from worked examples or counted by hand (`HolidayCalendarTest`, `VacationCalculatorTest`, `VacationSearchTest`); entries and scoped saves (`ApplicationConfigStorePlannerTest`); selection, simulation, saved plan, failures, and layout (`VacationPlannerTest`); dialogs (`HolidayManagerPanelTest`, `VacationSearchPanelTest`); documents, options, and snapshots (`PlannerExportTest`, `PlannerExportActionTest`). Use illustrative dates and names only.
- Work that is not hybrid (RF-18): both types in the domain, the calculator, and the search; version 3, retention, and compatibility (`ApplicationConfigStoreNonHybridTest`); transitions, drafts, failures, startup, `Reset`, calendars, layout, and mnemonics (`NonHybridModesTest`); documents and events (`PlannerExportTest`); dialog (`VacationSearchPanelTest`).
- Reference week in the annual view (RF-19, `AnnualWeekSelectionTest`): dispatch real mouse events on a laid-out panel; split weeks, state shared by both views, keyboard, changes during a save, transitions of RF-18, `Reset`, and painted marks.
- Mouse wheel (RF-20, `WheelNavigationTest`): dispatch wheel events with times given by the test, never sleeps; headless, pass them on to the closest listening ancestor as AWT does; test annual scrolling with a scroll bar that has room to move.
- Import and company days off (RF-21, RF-22): `CalendarImporterTest` and `ImportedNameTest` with small synthetic calendars and dates worked out by hand, never downloaded ones; `ImportPreviewTest`, `ImportPanelTest` (outcomes given by the test, late ones included), `HolidayManagerPanelTest`, and company days off in the planner's domain, storage, window, and export tests.
- iCalendar export: read the actual octets back with the test `ICalendarReader` (no BOM, CRLF only, at most 75 octets a line, unfolding, events), not a third-party parser; expected dates from worked examples and independent week arithmetic, never from the exporter; 3×1, 2×2, and other weekly patterns and the single-day schedule on each weekday with all three filters, months and years before and after the reference, leap day, year boundaries, empty results, the years 0001–9999; the exact one-event file with a fixed clock in a non-UTC zone, escaping, folding with multibyte characters, unique random UIDs, no personal data, empty requests refused; `.ics` name rule and `ExportFiles` publication cases with `@TempDir`; options panel (labels from the cursor, defaults per view, mnemonics, Tab order, Escape, both themes); action (cancel at each step, no-match loop, capture before the options, guard shared with PDF, `Reset` during an export, failures, work off the EDT); window (pending edits, saves in progress, no state or configuration change, `Ctrl+I` and `Ctrl+E` bound by no component).

With JDK 25 active (`mvn -version`), run from the root:

```bash
mvn clean test
mvn clean package
```

If a Maven Wrapper exists, prefer `./mvnw` over `mvn`. `mvn clean package` generates a self-contained executable JAR with Maven Shade, including FlatLaf, Apache PDFBox and its dependencies, and their licenses:

```bash
java -jar target/hybrid-work-calendar-0.4.0-SNAPSHOT.jar
```

To run from compiled classes, FlatLaf, PDFBox, and PDFBox's dependencies must be on the classpath (see the command in `README.md`). Keep the actual execution command documented in `README.md` if packaging changes.

Native packaging for Linux (optional, requested by the user after the MVP), with JDK 25 and, for the `.deb`, `dpkg-deb` and `fakeroot`:

```bash
packaging/linux/build-app-image.sh   # target/jpackage/app-image/Hybrid Work Calendar/
packaging/linux/build-deb.sh         # target/jpackage/deb/hybrid-work-calendar_<version>_<architecture>.deb
```

The scripts use `jpackage` (without Maven plugins or `module-info.java`), run `mvn clean verify` before packaging, and place everything in `target/jpackage/`. Do not install packages or use `sudo` from an agent; the user performs installation. If the main class changes, review `StartupWMClass` (derived from it in `build-deb.sh`) and verify the actual `WM_CLASS` using `xprop`. Packaging must not modify users' configuration.

Continuous integration and releases (requested by the user after the MVP): `.github/workflows/ci.yml` runs the release-notes Bash regression checks and `mvn --batch-mode --no-transfer-progress clean verify` on pushes to `main` and `feature/**`, pull requests targeting `main`, and manual runs. `.github/workflows/release.yml` starts on pushed `v*` tags and publishes only if the tag is a valid `v<MAJOR>.<MINOR>.<PATCH>` matching a stable POM version, with a dated changelog entry, a tagged commit on `main`, and successful checks. Manual runs and qualifying pull requests are dry runs that never publish. To simulate a release without publishing:

```bash
packaging/release/build-release-assets.sh                     # dist/: .deb, .tar.gz, JAR and SHA256SUMS
packaging/release/validate-release-version.sh v0.4.0 "$(packaging/release/project-version.sh)" # expected to fail while the version is a SNAPSHOT
```

The version in `pom.xml` is the single source of version information (`X.Y.Z-SNAPSHOT` between releases). The About dialog takes it from `info/application-info.properties`, the only resource Maven filters (excluded from the unfiltered resource set so it is copied once); do not add a version constant, read the POM or JAR name at runtime, or filter other resources. `verify-release-assets.sh` checks the resource in the release JARs. Version 0.1.0, the first public release with the complete MVP, was published on 2026-12-14 (tag `v0.1.0`), version 0.2.0, with RF-11 to RF-16, on 2026-12-24 (tag `v0.2.0`), and version 0.3.0, with the vacation planner (RF-17), on 2026-12-26 (tag `v0.3.0`). The current development version is `0.4.0-SNAPSHOT`, without a release date: its first five stages, requested by the user, are work that is not hybrid (RF-18), the reference week in the annual view (RF-19), navigation with the mouse wheel (RF-20), the import of days with company days off (RF-21, RF-22), and suggested names and a confirmation for exports (RF-23), and any other functionality requires an explicit request. Only the maintainer creates and pushes release tags and approves a publication. Published releases and their tags are not modified. An agent does not create or push tags, publish releases, change the POM or `CHANGELOG.md` version without explicit instruction, or add write permissions outside the `publish` job. Keep actions pinned to commit SHAs with their version in a comment. Record relevant changes in the `Unreleased` section of `CHANGELOG.md`.

Release notes (`packaging/release/release-notes.sh`) take changes from `CHANGELOG.md`: for a SNAPSHOT version, from its version entry or from `Unreleased`, and if neither documents changes, generate `No changes documented yet. This is a development build.`; a stable version without changes in its own entry must still fail. When modifying the script, run `packaging/release/test-release-notes.sh` (Bash only; CI runs it in the `Build and test (JDK 25)` job) and extend its cases if behavior changes.

Dependabot (`.github/dependabot.yml`) updates only GitHub Actions every Monday and preserves SHA pinning. Do not add Maven updates or automatic merging without authorization; its pull requests are reviewed like any other change. If the CI job is renamed, also update the required check in `main` protection.

Protection of `main` is a GitHub setting, not a repository setting. The recommended configuration is: required pull request with resolved conversations, required `Build and test (JDK 25)` check with the branch up to date, and no force pushes or deletion (see `README.md`). An agent does not modify it or claim it is configured without checking (for example, `gh api repos/LRSegura/Hybrid-Work-Calendar/rulesets`).

Do not claim that tests pass, the application compiles, or the interface was verified without having run the corresponding checks. If the environment is headless, run the full headless Maven suite (including Swing component tests) and indicate which manual graphical validations remain pending.

## 10. Agent workflow

Before implementation:

1. Read `AGENTS.md`, `SPECIFICATION.md`, and existing documentation.
2. Inspect the repository structure, build files, and Git status (if applicable).
3. Identify which requirements are pending and which affect the requested task.
4. Propose or follow a plan scoped to the requested change; do not rewrite the project by default.

During implementation:

1. Implement and test domain logic first when the task affects it.
2. Keep changes small, coherent, and compilable.
3. Integrate the UI through domain contracts without duplicating their behavior.
4. Run available checks and fix regressions introduced by the change.
5. Update documentation if behavior, structure, or execution commands change.

On completion, communicate:

- What was implemented or modified and which requirements it satisfies.
- Which relevant files were created or modified.
- Which commands and tests were run and their actual results.
- Which verifications could not be performed, outstanding errors, or relevant assumptions.

Do not revert pre-existing user changes or delete files unrelated to the task. Do not commit, push, publish, change the license, or perform destructive Git operations without explicit instruction. Do not include secrets, credentials, or personal data in the repository.

## 11. Scope control

The MVP does not include:

- Databases, cycle history, synchronization, or user accounts. Local persistence under RF-08 is part of the MVP.
- Integration with other calendars, external services, or APIs.
- Exceptions to the cycle and historical schedule changes. Holidays, company days off (RF-22), and vacations are limited to the vacation planner (RF-17), requested after 0.2.0: no balances, several plans, approvals, half-days, or recurring, regional, or downloaded holidays.
- Annual view, exports, notifications, additional or customizable themes, system theme detection, a preferences window, or native installers (except the Linux Debian package and its publication on GitHub Releases, requested after the MVP). Light and dark themes (RF-09) and persistence of the selected theme (RF-10) are included at the user's request. The annual view (RF-12), the single-day schedule (RF-11), PDF export of the month or year shown (RF-13), the About dialog (RF-14), iCalendar export of a month or year (RF-15), and English and Spanish interface languages (RF-16) were requested after 0.1.0 and are included in the published 0.2.0; other languages or variants, system language detection, and translated documentation are not; update checks, telemetry, automatic issue reports, build timestamps or commit hashes, and a license viewer are not; subscriptions, calendar synchronization or online integrations, alarms, CSV export, printing, PDF preview or customization, statistics, and the other enhancements remain out of scope.

Do not implement future enhancements simply because they appear in `SPECIFICATION.md`. Their inclusion requires a new user request.

## 12. Definition of Done

A task can be considered complete when it meets the applicable requirements, respects the scope and conventions of this file, maintains separation between Swing and the domain, and has the relevant tests or verifications. To consider the entire MVP complete, also review the acceptance criteria in `SPECIFICATION.md`.

If a verification cannot be performed, state the reason and residual risk. Do not present partially verified work as fully validated.
