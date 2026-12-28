# Hybrid Work Calendar — Functional and Technical Specification

- **Status:** MVP completed (phases 1 through 8) and released as version 0.1.0 on 2026-12-14. RF-11 to RF-16 are included in version 0.2.0, published on 2026-12-24 (tag `v0.2.0`, section 11.23). The vacation planner (RF-17, section 11.25) is included in version 0.3.0, published on 2026-12-26 (tag `v0.3.0`, section 11.26). Version 0.4.0, published on 2026-12-28 (tag `v0.4.0`, section 11.36), includes its eight stages: work that is not hybrid, 100% on-site or 100% remote (RF-18, section 11.28), the selection of the reference week in the annual view (RF-19, section 11.29), navigation with the mouse wheel (RF-20, section 11.30), the import of days from iCalendar (RF-21) and company days off (RF-22, both in section 11.31), suggested names and a confirmation for exports (RF-23, section 11.32), adaptive layouts and reviewed texts (RF-24, section 11.33), planning from the current date on (RF-25, section 11.34), and the statistics of the work schedule (RF-26, section 11.35). The source now uses the development version `0.5.0-SNAPSHOT` (section 11.37), without a defined feature scope or release date.
- **Application type:** desktop, Java Swing.
- **Objective:** visualize a hybrid work calendar based on a configurable cycle of on-site and remote weeks, or on one on-site day every four weeks (RF-11), and plan a vacation, also for work that is not hybrid (RF-18).
- **Persistence:** local properties file; no database.
- **Java:** 25 LTS compilation target and minimum runtime; build requires JDK 25 or newer and Maven 3.9.0 or newer.
- **License:** MIT; public repository.

> Visual details and helper class names are proposals subject to revision. The dates in the examples are illustrative and do not necessarily represent the user's actual work schedule.

## 1. Context and problem

The user works according to a repeating hybrid schedule. Currently, one on-site week is followed by three remote weeks. Another on-site week follows, and the cycle repeats indefinitely.

Manually determining which weeks will be on-site in future months or which were on-site in previous months is difficult. The application must solve this problem without relying on an external service and allow the pattern to change if the work schedule changes (for example, two on-site weeks and two remote weeks).

After the 0.1.0 release, the user requested a second schedule type (RF-11): a single on-site working day in a reference week, with the other four working days of that week and the following three weeks remote, repeating every four weeks (28 days). The weekly cycle remains the default type.

After the 0.3.0 release, the user requested support for people who do not work a hybrid schedule (RF-18): every working day on-site, or every working day remote. They have no cycle to look at, and use the application as a vacation planner.

## 2. Objectives and scope

### 2.1. MVP objectives

- Display a large, readable, resizable monthly calendar within the main window.
- Allow configuration of the number of remote and on-site weeks in a cycle.
- Allow selection of an entire calendar week as the start of the on-site block.
- As of RF-11, alternatively apply one on-site day every four weeks, chosen as a weekday of the selected week.
- As of RF-12, also view the twelve months of a year at a glance, with the same active schedule, and open any month from it.
- As of RF-13, export the month or year shown, with the active schedule, as a one-page A4 landscape PDF document.
- As of RF-15, export the on-site days, remote days, or both of a month or year of the active schedule as an iCalendar (`.ics`) file that other calendar applications can import.
- As of RF-14, identify the running build in `Help → About`: name, exact Maven version, author, copyright, license, project and issue links, copyable system information, and the third-party licenses.
- As of RF-16, show the whole interface and both exports in English or Spanish, switched at runtime from `View → Language` and restored at startup.
- As of RF-17, plan one vacation in the same calendars: register public holidays by hand, choose a start and a number of vacation days, see when it ends, what it covers and when work resumes, save the plan, export it, and search for the best dates.
- As of RF-18, use the application without a hybrid schedule, as 100% on-site or 100% remote, with the vacation planner as its main view, and go back to the last hybrid cycle at any time.
- As of RF-19, select the reference week in the annual view as well as in the monthly one.
- As of RF-20, go to the previous or next period with the mouse wheel over the calendar.
- As of RF-21, add days to the planner from a local iCalendar file or pasted text, after reviewing them.
- As of RF-23, open a file just exported, or its folder, from a confirmation.
- As of RF-24, use every window in both languages also with a small screen, a large scale, or a wide font.
- As of RF-25, plan from the current date on: choose, see, search, and export only dates that are not past, with a cycle that begins at its reference.
- As of RF-26, see how many on-site and remote working days and weeks the month or year shown has.
- As of RF-22, register company days off, which are not working days either, apart from public holidays.
- Restore the last applied cycle when the application restarts (and, as of RF-10, the last saved theme).
- Calculate the work mode for any date before or after the reference (as of RF-25, the application shows it only from today and the reference on).
- Visually distinguish remote and on-site weeks using colors and a legend.
- Allow navigation between months, returning to the current month, and resetting the configuration.
- Operate locally and without an Internet connection.

### 2.2. Outside the MVP scope

- Databases, configuration history, and preference synchronization.
- Users, authentication, backend, REST APIs, cloud services, or synchronization.
- Integration with Google Calendar, Outlook, or other calendars.
- Vacations, holidays, leave, absences, exceptional changes, or different patterns for historical periods. (The user subsequently requested a vacation planner with manually registered holidays, see RF-17 and 11.25, and company days off and an import from local iCalendar data, see RF-21, RF-22, and 11.31; leave management, balances, exceptions to the cycle, and historical patterns remain out of scope.)
- Export to PDF, CSV, or ICS, annual view, notifications, and advanced theme customization. (The user subsequently requested an annual view, see RF-12 and 11.18, PDF export of the month or year shown, see RF-13 and 11.19, and iCalendar export of a month or year, see RF-15 and 11.21; CSV export, printing, and the other items remain out of scope.)
- Native installers and package publication for each operating system. (The user subsequently requested a Debian package for Linux, see 11.13, and automated release publication on GitHub Releases, see 11.14. Windows and macOS installers remain out of scope.)

These features may be considered later but must not be implemented as part of the MVP without an explicit request.

## 3. Conceptual model and terminology

| Concept | Definition |
| --- | --- |
| Calendar week | Sunday-to-Saturday row; working days are Monday through Friday. |
| Schedule type (`ScheduleType`) | How a schedule repeats: `WEEKLY` (a weekly cycle) or `SINGLE_DAY_EVERY_FOUR_WEEKS` (RF-11), which are hybrid; or that it does not: `FULLY_ON_SITE` or `FULLY_REMOTE` (RF-18). Not to be confused with the work mode of a date. |
| Hybrid cycle | An active schedule of one of the two hybrid types. A schedule that is not hybrid has no reference and no parameters, and is different from having no active schedule. |
| Work mode (`WorkMode`) | `REMOTE` or `ON_SITE`, the classification of a date. |
| On-site week (`ON_SITE`) | Week belonging to an on-site block. |
| Remote week (`REMOTE`) | Week belonging to a remote block. |
| On-site block | One or more consecutive on-site weeks. |
| Remote block | One or more consecutive remote weeks. |
| Cycle | An on-site block followed by a remote block. |
| Reference (`referenceWeekStart`) | Sunday of the first week of the on-site block, or, for a single-day schedule, of the week that holds the on-site day. It is a week identifier, not a working day. |
| On-site day (`onSiteDay`) | Single-day schedule only: the weekday, Monday through Friday, that is on-site in each recurrence week. |
| Recurrence week | Single-day schedule only: the reference week and every week a multiple of four weeks before or after it. |
| Today | The local date of the application's clock (RF-25). It can be planned; the dates before it are past. |
| Coverage of a cycle | The dates from the later of today and the reference on, the only ones whose work mode is shown, counted, or exported (RF-25). |
| Planned working day | A date that the statistics of RF-26 count: a working day in the coverage of the cycle that no saved vacation day is spent on. |
| Selected week | Row chosen as the pending reference; does not change the active cycle by itself. |
| Visible month | Month and year currently displayed. |
| Active configuration | Last valid parameters (schedule type and its parameters) applied through `Generate` or recovered from the file. |

The **3×1** notation uses the remote × on-site order. Chronologically, the cycle starts with the on-site block and continues with the remote block. For 2×2, the selected row identifies the first of the two on-site weeks; the second is calculated automatically.

## 4. Functional requirements

### RF-01. Initial state

> RF-18 changes this for a saved schedule that is not hybrid: the application then starts in the vacation planner.

- Display the current month, obtained from the local system clock.
- Read the persisted configuration according to RF-08. If it contains a valid cycle, restore the schedule type, its controls (both spinners for a weekly cycle, the on-site day for a single-day schedule), the selected reference, and the active cycle; color the calendar immediately without requiring `Generate`.
- If no cycle is saved, use the weekly cycle with 3 remote weeks and 1 on-site week and no on-site day chosen, with no selection or work-mode colors.
- Highlight the current day if visible. Never use illustrative dates as actual defaults.

### RF-02. Cycle configuration

> RF-25 supersedes this section where it allows weeks that are over: a new reference needs a workday from today on.

| Field | Control | Value without configuration | Rule |
| --- | --- | --- | --- |
| `Schedule type` | `JComboBox` | `Weekly cycle` | `Weekly cycle`, `One on-site day every 4 weeks` (RF-11), `100% on-site`, or `100% remote` (RF-18, without any of the fields below). |
| `Remote weeks` | `JSpinner` | 3 | Integer between 1 and 52. Weekly cycle only. |
| `On-site weeks` | `JSpinner` | 1 | Integer between 1 and 52. Weekly cycle only. |
| `On-site day` | `JComboBox` | None (`Choose a day`) | Monday through Friday. Single-day schedule only. |
| `First on-site week` (`Reference week` for a single-day schedule) | Calendar row selection and read-only range field | `Click a week in the calendar` | Sunday of the first on-site week, or of the week of the on-site day. |

Only the controls of the selected type are shown. Hidden controls keep their in-session values but are neither validated nor applied; no draft is persisted.

Remove the date text field and any DatePicker used to choose the reference. Do not allow selection of individual days. Display the selected range in the language shown (RF-16; for example, `Dec 13 – Dec 19, 2026`, `13 – 19 dic 2026` in Spanish). Weeks spanning two months or years can be selected, and only weeks with a workday from today on (RF-25).

### RF-03. Generate calendar

When **Generate** is clicked:

1. Commit pending spinner values and validate the parameters of the selected schedule type (the week counts, or the on-site day) and the selected week.
2. Construct an immutable candidate configuration of that type with the selected Sunday as the reference.
3. Save the configuration safely according to RF-08 and, if successful, make it the new active cycle.
4. Redraw the visible month and update the active configuration information. Preserve the selection and visible month.

If there is no selection (or, for a single-day schedule, no on-site day), disable `Generate` or display a clear validation message in the language shown (RF-16). If parameters are invalid or writing fails, display an error in that language; preserve the active cycle and last valid file. Selecting another row or editing the spinners does not change work-mode colors or the file until generation succeeds. Applying again replaces the previous cycle, whose work modes are not shown any more, not even before the new reference (RF-25). A schedule that is not hybrid (RF-18) needs no selection or parameter.

### RF-04. Monthly calendar

- Seven columns from Sunday to Saturday, with headers `Sun`, `Mon`, `Tue`, `Wed`, `Thu`, `Fri`, `Sat`.
- Stable, resizable grid of six rows and seven columns (42 consecutive dates), built with Swing.
- Each cell displays the day number. Days from adjacent months appear muted but belong to their actual row.
- Each row represents a single week, identified by its actual Sunday. Preserve the same classification across month or year changes.
- Saturday and Sunday appear visually disabled: neutral background, muted text, and no remote/on-site colors. They do not represent working days or have individual selection.
- With a single-day schedule (RF-11), a recurrence week has one on-site cell and four remote working-day cells; the row selection is a reference indication, not a work-mode color.
- Weekends remain part of the row interaction surface; hovering or clicking over them must highlight or select the entire week, not the day. Do not use `setEnabled(false)` on a receiving component if it prevents this interaction.
- Correctly display months with 28, 29, 30, and 31 days and year transitions.
- The annual view selects the same weeks (RF-19), with one selection for both views.
- Past dates are neutral and cannot be chosen, and a week partly over is highlighted only from today on (RF-25).

### RF-05. Visual identification

- `Remote`: soft green (`#DDF2E4` in Light, `#233E34` in Dark). `On-site`: soft orange/amber (`#FFE7C2` in Light, `#503C26` in Dark). Monday through Friday only; working-day cells also show the work-mode text when a cycle is active.
- Without an active cycle: neutral working-day background (`#FFFFFF` in Light, `#282E38` in Dark). `Non-working days`: neutral gray background (`#EDF0F3` in Light, `#21262E` in Dark).
- Past dates: dimmed number on a neutral background (`#F5F7F9` in Light, `#242932` in Dark), without work mode or marks. Dates before the reference have the neutral background of a calendar without a cycle (RF-25).
- Current day: border or indicator independent of the work mode, including on weekends.
- Permanent legend in the language shown (RF-16); tooltip or textual description of work mode to avoid relying on color alone. Weekends are described as `Non-working day`.
- Hover: when entering any cell or child component of a row, subtly highlight all seven cells as a unit. Moving the cursor within the same row must not cause flickering. Restore the previous appearance on exit.
- Selection: clicking anywhere in a row replaces the previous selection with that week and keeps it highlighted after the cursor leaves. Use a continuous blue outline and subtle translucent tint distinct from hover. In the current theme resources, selection/hover use 4%/8% accent overlays in Light and 6%/10% selection-color overlays in Dark. Do not permanently replace work-mode colors or turn weekends into working days. Prefer borders or subtle overlays and preserve contrast.
- Selection and hover are independent states: hover never clears selection. Only one week can be selected; selecting both rows is not required for 2×2.
- Provide keyboard selection (for example, arrow keys between rows and Enter/Space to select), with a focus indicator. Keep dates, work mode, current day, selection, and hover distinguishable.
- Both themes preserve the same semantic colors: green for `Remote`, orange or amber for `On-site`, gray for `Non-working days`, blue selection outline, and red today outline (lighter outlines in Dark). The theme property files are the source of actual color values.

### RF-06. Navigation

| Control | Behavior |
| --- | --- |
| `Previous month` / `Next month` | Go back or forward one month; not before the current one (RF-25). |
| `Today` | Return to the current month. |
| Month indicator | Name in the language shown (RF-16), for example `January 2027` or `Enero de 2027`. |

Navigation does not modify the schedule type, spinners, on-site day, pending selection, active cycle, or file. Identify selection by `LocalDate`, not row index; restore its highlight when it becomes visible again. If the week is not visible, retain its range in the `First on-site week` field. Clear hover when rebuilding the view.

The same toolbar also switches to the annual view (RF-12), where the arrows move by a year and `Today` returns to the current year; the monthly behavior in this table is unchanged.

The mouse wheel over the calendar does the same as the arrows (RF-20).

### RF-07. Reset configuration

When **Reset** is clicked:

- Save the state without an active cycle (3×1, no reference) in the configuration file, and remove the last hybrid cycle kept by RF-18.
- If writing succeeds, remove the active cycle and pending selection, return to the weekly cycle type, restore the spinners, clear the chosen on-site day, clear hover and messages, return to the current month, and remove work-mode colors. Keep weekends visually disabled and retain today's indicator.
- If writing fails, report it in the language shown and preserve the previous state; do not claim that the persisted configuration has been reset.

No confirmation is required. Restarting the application after a successful reset must not recover the deleted cycle.

### RF-08. Local persistence

**Proposed design:** Java properties text file at `~/.hybrid-work-calendar/config.properties` (Linux), resolved portably using `Path.of(System.getProperty("user.home"), ".hybrid-work-calendar", "config.properties")`. Do not hard-code `/home/username`, write in the repository directory, or use a database or external libraries. Use `java.util.Properties` and `java.nio.file`.

Example file with an active weekly cycle (the `theme` property is described in RF-10, `language` in RF-16):

```properties
schemaVersion=3
scheduleType=WEEKLY
remoteWeeks=3
onSiteWeeks=1
referenceWeekStart=2026-12-13
theme=DARK
language=SPANISH
```

Example file with an active single-day schedule (RF-11):

```properties
schemaVersion=3
scheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS
referenceWeekStart=2026-11-29
onSiteDay=WEDNESDAY
theme=DARK
```

Example file with an active schedule that is not hybrid and the last hybrid cycle applied before it (RF-18):

```properties
schemaVersion=3
scheduleType=FULLY_ON_SITE
lastHybrid.scheduleType=WEEKLY
lastHybrid.remoteWeeks=3
lastHybrid.onSiteWeeks=1
lastHybrid.referenceWeekStart=2026-12-13
theme=DARK
```

The date is stored in ISO-8601 format (`LocalDate.toString()`), always a Sunday. The initial file contains `schemaVersion=3`, `scheduleType=WEEKLY`, `remoteWeeks=3`, `onSiteWeeks=1`, `referenceWeekStart=`, `theme=LIGHT`, and `language=ENGLISH`; a reset file contains the same cycle values and the previously saved theme and language. An empty reference in a weekly entry means there is no active cycle; do not apply colors automatically in that case. A single-day schedule always has a reference and an `onSiteDay` from `MONDAY` to `FRIDAY`; an empty reference is invalid for that type. Each entry holds only the keys of its type: no recurrence interval or calculated date is stored, and a schedule that is not hybrid has only its type.

Schema versions:

- **Version 1** (0.1.0): weekly cycles only, without `scheduleType`. Still read, unchanged, as a weekly cycle or as no cycle; a `scheduleType` or `onSiteDay` entry in it is ignored. It is never rewritten at startup, even when invalid. A theme-only save keeps it in version 1.
- **Version 2** (0.2.0 and 0.3.0): both hybrid types. Still read, unchanged, and never rewritten at startup; preference and planner saves keep it in version 2. The types of RF-18 are unknown in it.
- **Version 3** (RF-18): the four types and the `lastHybrid.` entries. Written by the first startup, `Generate`, and `Reset`, which migrate a file of version 1 or 2. A missing or unknown `scheduleType` is invalid, never read as weekly. When the type changes, the keys of the other type are removed, so no stale count or day survives; unrelated entries and the theme are kept.
- Any other version is unknown. Earlier applications reject files of a later version as an unknown schema (0.1.0 those of version 2, and 0.2.0 and 0.3.0 those of version 3), so they never misinterpret a type they do not know; downgrading after saving a later version is not supported (the old version starts without a cycle and does not overwrite the file unless `Generate` or `Reset` is used).

- On first startup, create the directory and file with initial values if they do not exist. If this is not possible, report it in the language shown and allow the neutral view to open; the application can retry on generation or reset.
- Read and validate the schema version, schedule type, counts or on-site day, and reference at startup. If the file is unreadable, corrupt, contains invalid values, or has an unknown version, display a warning in the language shown and open the initial state without silently overwriting the file. An explicit `Generate` or `Reset` may replace it.
- Save immediately after validating `Generate` and when executing `Reset`, before confirming the new state in memory, after applying a theme change (RF-10), and after showing another language (RF-16). Do not save pending edits, hover, or navigation. Do not rely on normal window closure.
- Write to a temporary file in the same directory and replace the file using `Files.move` with `ATOMIC_MOVE` and `REPLACE_EXISTING` when supported by the system; provide a fallback using `REPLACE_EXISTING` and clean up temporary files. Do not truncate the valid file directly. Report write errors.
- Load the last cycle, theme, and language on startup and display the current month; do not yet persist the visited month, window size or position, or other preferences.
- Isolate file operations in `ApplicationConfigStore`, solely responsible for writing the file, with an injectable path for testing. Each save reads the current file and modifies only its own entries so that no operation overwrites another with a stale copy. Do not perform file I/O inside the domain or calendar painting code. Perform I/O off the EDT and coordinate the result on the EDT; avoid simultaneous save/reset operations.
- As of RF-17, the file may also hold the registered holidays and one saved vacation plan, and as of RF-22 the company days off, as optional entries that do not change the schema version (see RF-17 and RF-22).
- Do not store other personal data or synchronize configuration with third parties. Document the path, format, and recovery behavior in the README.

### RF-09. Application themes

Requirement added after the MVP at the user's explicit request.

- Offer two themes: `Light` (FlatLaf Light) and `Dark` (FlatLaf Dark). Both share layout, typography, interaction, and color semantics; the light theme retains the existing appearance.
- Select them through a standard menu bar (`JMenuBar`) with the `View` menu and `Appearance` submenu, whose `Light` and `Dark` options are mutually exclusive `JRadioButtonMenuItem` instances in a `ButtonGroup`. The checked option always matches the installed look and feel. Keyboard accessible (`Alt+V`, `A`, `L`/`D`). Do not add empty menus or a theme toggle to the calendar bar. Preserve the operating system's native title bar.
- Theme changes are immediate and occur on the EDT, without restarting or recreating the window, state, or cycle configuration. Selecting the active, already saved theme does nothing.
- A theme change preserves the visible month, active cycle, selected and focused weeks, pending spinner values (including uncommitted or invalid text), status message and severity, window size and position, ongoing file operations, and enabled state of `Generate` and `Reset`. It never applies or saves pending settings or executes `Generate` or `Reset`; the only write it causes is saving the theme itself (RF-10).
- The selected theme is saved and restored at startup according to RF-10. `Reset` resets only the cycle, not the theme.
- If a theme cannot be installed or validated, reinstall the previous theme, reselect its menu option, refresh the interface with it, log the failure, and display a clear message in the language shown without terminating the application or altering state. If the previous theme cannot be restored either, report this explicitly.

### RF-10. Appearance preference persistence

Requirement added after the MVP at the user's explicit request.

- Save the theme in the RF-08 file as an optional `theme` property, with stable values `LIGHT` and `DARK` (independent of menu labels). The property does not change the meaning of the others, so it did not require a new schema version, and a theme-only save keeps the schema version of the file (1 or 2, RF-08).
- Save immediately after a successfully installed theme change, without `Generate` or closing the application. Do not save a theme whose installation failed. Selecting the active, already saved theme does not reinstall or write anything; if its previous save failed, retry without reinstalling it.
- At startup, read configuration once, off the EDT and before creating the window; install the saved theme before constructing any component, without visibly transitioning through `Light`. If the saved theme cannot be installed, use `Light` without modifying the preference; if that fails too, apply the existing initialization error handling.
- `Light` is the default: first startup, file without `theme` (older versions, which remain valid and are not rewritten for that reason alone; the property is added on the next save), invalid value (log a warning and do not modify the file; a valid cycle is still restored), and an unreadable, corrupt, or unknown-schema file.
- An invalid cycle in a file with a recognized schema does not invalidate a valid theme: restore the theme and handle the cycle according to RF-08.
- `Generate` and `Reset` preserve the saved theme (or write `LIGHT` if the file did not have a valid one or is replaced because it is unusable). Saving the theme preserves the rest of the file as it is, including invalid work-cycle values; if the file cannot be preserved (unreadable, corrupt, or unknown schema), theme saving fails without modifying it.
- If the theme is installed but cannot be saved, retain it for the session, preserve the previous file, and report the error in the language shown in the message area, indicating that the user can retry by selecting it again. The result of an earlier selection that has already been superseded is not reported as if it were the latest selection. Asynchronous responses never change the active theme.
- All file operations run on a single thread, in order; closing the window allows pending operations to finish. Rapid theme changes or a change during `Generate` or `Reset` do not lose information.

### RF-11. One on-site day every four weeks

> RF-25 supersedes this section where it shows on-site days before the reference: the calculation still repeats in both directions, but only the days from today and the reference on are used, and the on-site day of a new reference week must not be past.

Requirement added after the 0.1.0 release at the user's explicit request.

- A second schedule type, selected with `Schedule type`: exactly one chosen working day of the reference week is on-site; the other four working days of that week and every working day of the following three weeks are remote. In the fifth week the same weekday is on-site again, and the cycle repeats indefinitely in both directions. It is a recurring 28-day schedule, not a calendar-month schedule: some months contain two on-site days, and navigation never realigns it.
- The user chooses the type, selects a calendar row with the existing mouse or keyboard interaction, chooses the weekday in `On-site day` (Monday through Friday), and clicks `Generate`. The week and the day can be chosen in either order; `Generate` requires both. No day is assumed when the type is first selected. Selecting another row keeps the chosen day and recomputes its pending date, which the status hint shows (for example `Press Generate to apply: on-site on Wednesday, Dec 2, 2026, then every four weeks.`). Saturday and Sunday can still be clicked to select the row but cannot be on-site days. No date text field is added.
- The recurrence interval is fixed: no week counts or frequency can be edited for this type. Multiple on-site weekdays, user-defined daily schedules, and exceptions are out of scope.
- The pending type, row, day, and counts change nothing until a successful `Generate` (RF-03); the active summary then reads `Active: <Weekday> every 4 weeks`, with the reference date and a full explanation in its tooltip and accessible description. The weekly summary (`Active: 3 remote + 1 on-site`) is unchanged.
- Switching types preserves the selected row and the in-session drafts of each type; invalid text in the hidden week counts does not block a single-day `Generate`.
- Restart restores the type, reference, and on-site day (RF-01, RF-08); `Reset` returns to the weekly cycle (RF-07), and restarting after it does not recover the single-day schedule.

### RF-12. Annual calendar view

> RF-25 supersedes this section where it opens earlier years or months: the first year is the current one, and its months that are over are shown but not opened.

Requirement added after the 0.1.0 release at the user's explicit request. It supersedes the exclusion of an annual view from the MVP (section 2.2); the monthly calendar remains the main view. As of RF-19, which supersedes the statements below that differ, the reference week can also be selected in the annual view.

**View switching.**

- The navigation toolbar holds a `Monthly` / `Annual` selector: two mutually exclusive standard toggle buttons, reached with Tab and pressed with Space or their mnemonics (`Alt+M`, `Alt+N`). The application always starts in `Monthly`, showing the current month.
- `Annual` replaces only the central calendar area; the settings, active-cycle summary, status area, toolbar, and legend stay in place and are shared. No second window or form is opened.
- Switching views performs no file I/O and does not change the schedule type, spinners (or their text being edited), on-site day, selected week, or active schedule. The selector and the visible view always agree, also after opening a month from the annual view and after `Reset`.

**Layout and semantics.**

- Exactly twelve miniature months of the selected year, January to December, in chronological row-major order. Each shows the full month name, in the language shown (RF-16), as a button that opens the month (with a chevron, tooltip `Open <Month> <year> in the monthly view`), the headings `Su Mo Tu We Th Fr Sa`, and a stable six-by-seven grid built from `CalendarMonth`.
- Only the dates of the month itself are numbered. Slots of adjacent months are blank, neutral, non-interactive placeholders without date, color, outline, tooltip, or today marker, so every real date of the year appears exactly once: 365 or 366 dated cells, February 29 included in leap years.
- Dated cells use the existing colors: green `Remote`, orange/amber `On-site`, gray non-working Saturdays and Sundays, and the neutral working-day background when no cycle is active. Today keeps its work color with the existing today outline and a bold number; years that do not contain today have no marker.
- Each dated cell shows only its number; its tooltip and accessible name give the full date and `Remote`, `On-site`, `Non-working day`, or `No active cycle`, plus `(Today)` when applicable (for example `Wednesday, December 2, 2026 — On-site`). The legend remains visible, with the same entries as in `Monthly`. The hover and the selected week are those of RF-19.
- At the initial window size (1100×800 at 100% as of RF-24, 1000×760 before) the months are laid out four by three and fit without scrolling. When they do not fit, the annual area scrolls vertically; when four months do not fit side by side (large fonts or scaling, constrained screens), fewer columns are used, down to one, keeping the row-major order. The months grow with the window. Text is not shrunk to force a fit, and the minimum window size is unchanged. The mouse wheel over the months changes the year instead of scrolling (RF-20); the scroll bar and the keyboard scroll within the year.

**Navigation context.** A single in-memory cursor (`YearMonth`, held as the visible `CalendarMonth`) serves both views: the monthly view shows its month, the annual view its year.

| User action | Result |
| --- | --- |
| Monthly → Annual while viewing June 2027 | Annual 2027; the cursor keeps June (the month is scrolled into view if needed). |
| Annual → Monthly without opening a month | The cursor month of the displayed year (June 2027). |
| Previous / next in Monthly | One calendar month, as before (RF-06). |
| Previous / next in Annual | One calendar year, keeping the month (June 2027 → June 2028). |
| Open September in Annual 2028 | Monthly September 2028; no week is selected and nothing is applied. |
| `Today` in Monthly | Current month, as before. |
| `Today` in Annual | Current year, still in Annual, cursor at the current month, scrolled into view if needed. |
| Restart | Saved schedule and theme restored; Monthly, current month. |
| Successful `Reset` | Monthly, current month, weekly 3×1, no selection, day, or active cycle (RF-07). |

In Annual, the title shows only the year (for example `2027`) and the arrows and `Today` read `Previous year`, `Next year`, and `Go to the current year` (tooltips and accessible names); Monthly restores its month title and names. The title stays centered and the controls do not move when switching. The selected reference is independent of the cursor and may lie in another month or year.

**Opening a month.** Each month heading is a standard button, activated with the mouse or with Enter/Space; the twelve headings are Tab stops, and so is the grid of dates as a whole while a date in it can be chosen (RF-17, RF-19), but never a day cell. Opening a month switches the selector to `Monthly`, shows that month in the large calendar, keeps the active schedule, pending controls, and reference (by date), and moves the focus to the calendar weeks so that the usual week selection can follow.

**Active and pending state.**

- Both views always show the last successfully applied schedule, never the pending controls.
- `Generate` works from either view with the existing inputs; there is no default reference. In Annual without a selected week, the status area asks for one (for example `Select the first on-site week in the calendar.`), and the `Generate` and selected-week tooltips are those of Monthly; other status messages are not replaced by switching views.
- A save in progress is not cancelled, repeated, or changed by switching views or navigating: on success the captured schedule colors the view and period being viewed, without moving to the reference; edits made meanwhile stay pending. A failed `Generate` or `Reset` keeps the view, the cursor, the previous active schedule, and the file, and reports the existing English error.
- Theme changes refresh both views (the hidden one included) without changing the view, period, scroll position, selection, controls, or active schedule.
- Nothing about the annual view is persisted: the view, cursor, and scroll position are session-only. The file format (`schemaVersion=2`, version 1 compatibility), path, and saving rules are unchanged (RF-08).

### RF-13. PDF export

> RF-25 supersedes this section where it describes past dates or dates before the reference, which are printed without a work mode, and makes the export depend on what the period has from today on.

> RF-17 extends this export with the vacation and holidays shown, and makes it available without an active schedule when there is one of them to export. The rest of this section applies unchanged.

Requirement added after the 0.1.0 release at the user's explicit request. It supersedes the exclusion of PDF export from the MVP (section 2.2) and authorizes Apache PDFBox for it (section 7.1). It does not add printing, CSV, or any other export; iCalendar export was requested later as RF-15.

**Action.**

- A `File` menu (mnemonic `Alt+F`), placed before `View`, holds `Export to PDF...` (mnemonic `E`, accelerator `Ctrl+E`, or the platform's menu shortcut key), with the description `Save the month or year shown, with the active cycle, as a PDF document` as its accessible description.
- The action is enabled only while a schedule is active (restored at startup or applied by a successful `Generate`) and no export is in progress, of either format once RF-15 added the iCalendar export; a successful `Reset` disables it. The action checks both conditions again when it runs, so a stale menu item or accelerator never opens a dialog or writes a file.

**What is exported.**

- `Monthly` exports the month shown; `Annual` exports the twelve months of the year shown, whatever its scroll position.
- The period and the active `WorkSchedule` are captured on the EDT when the action starts, before the save dialog opens. Pending controls (schedule type, spinners, on-site day, selected week) are never exported, not even while a `Generate` is saving: until it succeeds, the previous active schedule is exported. Navigation, a new active schedule, or a `Reset` after the capture do not change that export.
- Exporting changes nothing else: no setting, view, period, scroll position, selection, theme, or configuration file entry. No export folder, file name, or history is saved; the last folder is remembered for the session only.

**Save dialog and file names.**

- A standard save dialog titled `Export calendar to PDF`, with a `PDF documents (*.pdf)` filter, suggests `work-calendar-2027-01.pdf` for a month and `work-calendar-2027.pdf` for a year (zero-padded month, independent of the locale), or the name of RF-23 for the vacation planner and for Spanish.
- Cancelling it does nothing. A name without an extension receives `.pdf`; `.pdf` in any letter case is kept; another extension (`notes.txt`) is refused with an explanation and the dialog opens again, rather than writing a PDF under a misleading name.
- An existing file is replaced only after an explicit `Replace` confirmation (`Cancel` is the default); refusing reopens the dialog. A missing folder or a folder chosen as the file is explained and the dialog opens again; folders are never created.

**Document.**

- One A4 landscape page (841.89 × 595.28 points) with 10 mm margins, white background, and the Light print palette whatever the installed theme: green remote, orange on-site, and gray non-working days. Vector shapes and real, selectable text in the standard Helvetica fonts (not embedded); no screen capture or image. The metadata hold only the title (`Hybrid Work Calendar - January 2027` or `Hybrid Work Calendar - 2027`) and the creator `Hybrid Work Calendar`: no author, date, or personal data. There is no today marker.
- Header: the period title (`January 2027` or `2027`), the application name, and two lines describing the active schedule and its reference, for example `Weekly cycle: 3 remote weeks + 1 on-site week, repeating` and `Reference: week starting Sunday 2027-01-03, the first on-site week of the cycle`, or `One on-site day every 4 weeks: Wednesday; every other working day is remote` and `Reference: on-site on Wednesday 2026-12-02 (week starting Sunday 2026-11-29), then every 28 days`.
- Monthly: `Sunday` to `Saturday` headings and six rows of seven cells from `CalendarMonth`. Each date shows its number and the label `Remote`, `On-site` (bold), or `Non-working day`; adjacent-month slots are blank. Legend: `Remote`, `On-site`, `Non-working day (Saturday and Sunday)`.
- Annual: the twelve months, four columns by three rows in reading order, each with its name, `Su`–`Sa` headings, and a six-by-seven grid in which only its own dates appear (365 or 366 in all). Working days carry the mark `R` or `O` next to the number; weekends carry none. Legend: `Remote (R)`, `On-site (O)`, `Non-working day (Saturday and Sunday)`.
- Classification comes only from `WorkSchedule`; Saturdays and Sundays are always printed as non-working days. The text labels and marks keep the document unambiguous in grayscale.

**Execution and file safety.**

- The document is generated and written off the EDT, on the single executor that serializes the configuration file operations; one export at a time. The outcome is shown on the status line: `Exported January 2027 to <file>.` or `Could not export January 2027 (<reason>). No document was saved.`, never as success after a failure. Closing the window lets a queued export finish.
- The document is written completely to a hidden temporary file in the destination folder, flushed to disk, and closed before publication, which is a single file system operation, so the destination never holds an incomplete document:
  - A new file is published as a hard link to the temporary file (`Files.createLink`), which fails if a file with that name exists, so a file another program creates meanwhile is never overwritten. File systems without hard links (for example FAT, exFAT, and some network shares) cannot publish a new file this way: the export fails with `this folder's file system cannot create the file safely` and the file system's own reason, and nothing is saved. There is no fallback to a copy, which would expose a partial file, or to a move without replacement, which some file systems may perform by replacing.
  - A confirmed replacement uses an atomic move with replacement; if the file system cannot do that, the export fails and the existing document is left intact.
- On a failure of generation or publication, the temporary file is removed (a removal failure is attached to the original error, not reported instead of it), nothing is published, and an existing document is left intact; the user may retry.
- Once the document is published, the export has succeeded. If its temporary file then cannot be removed, the status line still reports the export, followed by `Its temporary file <file> could not be removed (<reason>); you can delete it.`; the failure is logged, and the published document is never deleted. It is never reported as `No document was saved`.
- On POSIX file systems the temporary file is created readable and writable by its owner only (the default of `Files.createTempFile`), and the published document, which is that file, keeps those permissions: exporting, and replacing a private document in particular, never widens access to a document. A document that was readable by others before a confirmed replacement becomes owner-only; earlier permissions are not copied.
- The export makes no network connection and does not read or scan the system's fonts.

### RF-14. About dialog

Requirement added after the 0.1.0 release at the user's explicit request. It supersedes the exclusion of an About window in 11.12. It adds no update check, telemetry, issue submission, or network access by the application; following a link is the only way the user may reach an online service from it, and only on request.

**Entry point and lifecycle.**

- A `Help` menu (mnemonic `Alt+H`), to the right of `View`, holds one item, `About` (mnemonic `A`), without a global shortcut. The existing mnemonics and `Ctrl+E` keep working.
- `About` is always enabled: before a schedule is configured, in both views, and while a configuration save or a PDF export is in progress, which complete normally.
- It opens an application-modal `JDialog` owned by the main window, titled `About Hybrid Work Calendar`, sized to its content (`pack()`), centered on the main window, and kept within the usable screen area; when its content is taller, it scrolls vertically, and the `Close` button stays outside the scrolling area. Expanding a section resizes the dialog in the same way.
- `Close`, Escape (bound in the dialog's window only), and the window manager's close control dispose of the dialog; focus returns to the main window. `Close` is the default button and has the initial focus; Enter on another focused button activates that button. A new dialog is created at each opening, in the installed theme; while one is open, another request only brings it to the front.
- Opening or closing it changes nothing in the main window: size, period, view, selection, pending controls, active schedule, theme, status message, or configuration file.

**Identity.**

- The application icon (the existing PNGs, drawn at 64 pixels from the nearest larger size, with the larger sizes kept for displays Java scales itself), the name, `Version <version>` with the exact Maven project version of the running build, and `Development build` for a version ending in `-SNAPSHOT` only (never for a stable or unknown version).
- `A desktop application for planning and visualizing hybrid work schedules.`, `Developed by Luis Rafael Segura`, `Copyright © 2026 Luis Rafael Segura` (the year and owner of the copyright notice in `LICENSE`, not the current year), and `MIT License`.
- The version is never the latest release on GitHub, the Java version, or the Debian package version (such as `0.5.0~SNAPSHOT` for a development build).

**Links.**

- `GitHub` (mnemonic `G`) opens the project page and `Report an issue` (mnemonic `R`) its `/issues` page, in the default browser through `java.awt.Desktop`, after checking `Desktop` and `BROWSE` support, on a short-lived thread of their own (never the file executor). Their addresses come from the build information; a missing or invalid address falls back to `https://github.com/LRSegura/Hybrid-Work-Calendar`. No shell command, no browser is assumed, and nothing opens without a click.
- If browsing is unsupported or fails, a selectable message under the content says so and gives the address to open by hand: `This system cannot open a web browser from the application. Open this address in your browser:` or `The web browser could not be opened (<reason>). Open this address in your browser:`. There is no success message, since the browser's own window shows the result.

**System information** (expandable section, collapsed at each opening, mnemonic `S`).

- `Application version` (as in the identity), `Java version` (`java.version`), `Operating system` (`os.name` and `os.version`), `Architecture` (`os.arch`), and `FlatLaf version` (from the build information). A missing value is `Unknown`, never empty, `null`, or a Maven expression.
- `Copy information` (mnemonic `C`) copies, only when pressed, this plain text, one line each and a final line feed:

  ```text
  Hybrid Work Calendar
  Application version: 0.5.0-SNAPSHOT
  Java version: 25.0.1
  Operating system: Linux 6.8.0
  Architecture: amd64
  FlatLaf version: 3.8
  ```

  It then shows `System information copied to the clipboard.`; if the clipboard is missing, busy, or refused, it shows `Could not copy the system information (<reason>). Select the text below and copy it:` followed by the same text, selectable. The report never contains user names, folders, host names, addresses, environment variables, machine identifiers, configuration contents, or schedules, and is never sent anywhere.

**Third-party licenses** (expandable section, collapsed at each opening, mnemonic `T`).

- Each library distributed in the executable JAR with its license: FlatLaf, Apache PDFBox, Apache PDFBox io, Apache FontBox, and Apache Commons Logging, all `Apache License 2.0`; then `Hybrid Work Calendar itself is under the MIT License.` and where the complete texts are (`META-INF/NOTICE`, `META-INF/LICENSE`, and `META-INF/licenses/` in the JAR). It is a summary: the legal source remains the distributed license and notice files, which are unchanged. Test libraries are not listed.

**Build information.**

- `pom.xml` stays the only source of the version. Maven resource filtering completes `com/github/lrsegura/hybridworkcalendar/info/application-info.properties` (`application.name`, `application.version`, `application.url`, `flatlaf.version`) from the POM; only that resource is filtered, and it is excluded from the unfiltered resources, so it is in the JAR once and every other resource (icons, themes, licenses, notices) is copied unchanged. No version constant in Java, no reading of the POM, JAR name, or manifest at runtime, no Maven or network call.
- `ApplicationInfo` reads it once at startup on the main thread, before the window exists, with UTF-8. A missing, unreadable, blank, malformed, or unresolved value (a launch from sources Maven did not process) is not shown as real: the version and FlatLaf version are `Unknown` (without the development indicator), the name falls back to `Hybrid Work Calendar`, the project page to the address above; the problems are logged as a warning and the application starts. A normal Maven build never shows this fallback.
- Expanded sections are session-only and never saved; the configuration file is not read or written.

### RF-15. iCalendar export

> RF-25 supersedes this section where it includes past dates or dates before the reference, which give no workday events.

> RF-17 extends this export with the vacation and holidays shown, and makes it available without an active schedule when there is one of them to export. The rest of this section applies unchanged.

Requirement added after the 0.1.0 release at the user's explicit request. It supersedes the exclusion of ICS export (section 2.2). It is a static snapshot to import by hand, not a subscription, synchronization, or integration with any calendar service; it needs no account or network access and adds no dependency.

**Action.**

- The `File` menu holds, after `Export to PDF...`, `Export to iCalendar...` (mnemonic `I`, accelerator `Ctrl+I` or the platform's menu shortcut key), with the accessible description `Save a month or year of the active cycle as an iCalendar file`. `Export to PDF...` and `Ctrl+E` are unchanged; no component of the window binds `Ctrl+I` or `Ctrl+E` itself.
- Both exports share one export in progress: from the moment either action starts (its first dialog included) until it is cancelled, refused, or its file is written, neither action is enabled, opens a dialog, or queues a file. Each is enabled only while a schedule is active and no export is in progress, and checks both again when it runs. A successful `Reset` disables both; a failed `Generate` or `Reset` leaves them as they were. About and the theme items stay available during an export.

**Snapshot.**

- When the action starts, before any dialog, it captures on the EDT the active `WorkSchedule`, the navigation cursor (`YearMonth`, shared by both views, RF-12), and the view. The file is built from that snapshot and the options, never from the controls: pending settings are never exported, not even while a `Generate` is saving, and navigation, theme changes, a new active schedule, or a `Reset` after the capture do not change it.
- Exporting changes nothing else: no setting, view, period, scroll position, selection, theme, or configuration file entry. The options, folder, and file names are not saved; the save dialog's last folder is remembered for the session only.

**Options dialog.**

- An application-modal dialog owned by the main window, titled `Export to iCalendar`, with two groups of standard radio buttons:
  - `Export period`: `Month — <month of the cursor>` (`M`), such as `Month — January 2027`, and `Year — <year of the cursor>` (`Y`), such as `Year — 2027`. Both are offered from either view. Monthly selects the month first, Annual the year. In Annual, the month is the cursor's, not today's nor the month scrolled into view: Annual 2028 reached from June 2027 offers `Month — June 2028` and `Year — 2028`.
  - `Include workdays`: `On-site days only` (`O`, the default), `Remote days only` (`R`), and `On-site and remote days` (`A`).
- It shows the suggested file name of the selected period, and `Export...` (`E`, the default button) and `Cancel`; Escape and the window's close button cancel. The choices start from the defaults at each opening.
- If the choice has no matching workday (for example a month inside a long remote block), `No matching workdays in January 2027. Choose another period or workday filter.` is shown before any save dialog, and the options open again with the choice kept; no file is created. A period an iCalendar date cannot hold is explained in the same way (see below).

**Events.**

- The period is exactly the month (its first day up to the first day of the next month, exclusive) or the year (January 1 up to January 1 of the next year), never the 42 slots of a month grid: no adjacent-month dates and no duplicates, in date order.
- Saturdays and Sundays are always left out, before the filter: `WorkSchedule.getWorkMode` classifies weekends too, so it does not tell what a working day is. Each remaining date takes its work mode from `WorkSchedule.getWorkMode` only, and is kept if the filter includes that mode.
- One independent all-day event per kept workday; no event spans several days, and there is no recurrence.
- An iCalendar `DATE` has a four-digit year: the period's first day and the day after it must be in the years 0001 to 9999. December 9999 and the year 9999 are refused (their last workday would end on January 1, 10000), as are years before 0001, with `<period> cannot be exported to iCalendar, which can only hold dates of the years 0001 to 9999. Choose another period.`; navigation and the schedule are not limited.

**File format (RFC 5545).**

- One `VCALENDAR` with `VERSION:2.0` and `PRODID:-//Hybrid Work Calendar//EN`, then one `VEVENT` per workday, in date order, with exactly:
  - `UID`: a new random UUID (`UUID.randomUUID()`) per event, unique in the file and across exports, without personal data.
  - `DTSTAMP`: the moment of the export in UTC (`yyyyMMdd'T'HHmmss'Z'`), the same for every event of the file.
  - `DTSTART;VALUE=DATE` (the workday, `yyyyMMdd`) and `DTEND;VALUE=DATE` (the next day, exclusive, also after a Friday or December 31).
  - `SUMMARY`: `On-site Work` or `Remote Work`.
  - `TRANSP:TRANSPARENT`, so the events do not mark the user busy.
- No `RRULE`, `RDATE`, `EXDATE`, `TZID`, `VTIMEZONE`, `VALARM`, `METHOD`, `ORGANIZER`, attendees, locations, provider-specific properties, or personal metadata.
- UTF-8 without a byte order mark; every line, the last included, ends with CRLF; lines longer than 75 octets are folded with a CRLF and one space (which counts toward the 75), never inside a character; TEXT values escape `\`, `;`, `,`, and line breaks (`\n`), so a value can never start a property. The writer is a small part of the application written with the Java standard library, not a general iCalendar library.
- Example of a one-event file (UID and stamp illustrative):

  ```text
  BEGIN:VCALENDAR
  VERSION:2.0
  PRODID:-//Hybrid Work Calendar//EN
  BEGIN:VEVENT
  UID:550e8400-e29b-41d4-a716-446655440000
  DTSTAMP:20261223T220000Z
  DTSTART;VALUE=DATE:20270104
  DTEND;VALUE=DATE:20270105
  SUMMARY:On-site Work
  TRANSP:TRANSPARENT
  END:VEVENT
  END:VCALENDAR
  ```

- An export without events is never written: a calendar needs a component (RFC 5545, section 3.4), and the exporter refuses an empty request before writing or publishing anything.
- Each export is a new snapshot with new UIDs: importing the same or overlapping periods twice may duplicate events, depending on the calendar application, and a new export does not update or remove events imported before. The application creates no alarms or notifications; the receiving calendar handles reminders.

**Save dialog and file safety.**

- A standard save dialog titled `Export calendar to iCalendar`, with an `iCalendar files (*.ics)` filter, suggests `work-calendar-2027-01.ics` for a month and `work-calendar-2027.ics` for a year, or the name of RF-23 for the vacation planner and for Spanish, from the chosen period and where the export started (not the filter, what is included, theme, or current date). The PDF rules apply with `.ics`: a name without extension receives `.ics`; `.ics` in any case is kept; another extension (`.pdf`, `.txt`) is refused with an explanation; a missing folder or a folder chosen as the file is explained; an existing file is replaced only after an explicit `Replace` (`Cancel` is the default); each of these reopens the save dialog, not the options. Cancelling the save dialog ends the export without writing anything.
- The file is written by `ExportFiles` exactly as RF-13 describes: completely to a private temporary file in the destination folder, then published by a hard link (new file; refused on file systems without hard links, without fallback) or an atomic move (confirmed replacement); a failure leaves an existing file intact and no temporary file; a temporary file left after publication is reported with the success; on POSIX the file is owner-only and a private file stays private.

**Execution and messages.**

- The options and file dialogs run on the EDT; the file is created and written on the single executor that serializes the configuration file operations and PDF exports, in order with them; closing the window lets a queued export finish. The outcome is shown on the status line: `Exported 5 workdays for January 2027 to <file>.` (`1 workday` in the singular), with the cleanup note of RF-13 when a temporary file remains, or `Could not export January 2027 (<reason>). No file was saved.`; an unexpected error is logged and shown as `unexpected error`.

### RF-16. Interface language

Requirement added after the 0.1.0 release at the user's explicit request. It supersedes the English-only requirements on user-visible text in the rest of this document: where they say "in English", read "in the language shown". It changes presentation only: the Gregorian calendar, Sunday-to-Saturday weeks, Monday-to-Friday workdays, both schedule types, their rules, and the colors are the same in every language.

**Languages.**

| Language | Saved value | Locale | Menu item |
| --- | --- | --- | --- |
| English (default) | `ENGLISH` | `Locale.ENGLISH` | `English` |
| Spanish | `SPANISH` | `es` | `Español` |

- Spanish is neutral, for Latin American users; there is no country variant, third language, or system-language option. English is the default even on a Spanish or other operating system: the language is never detected from the host, and the host's default locale never selects the application's texts or a standard dialog's.
- Application branding (`Hybrid Work Calendar`), technical names (Java, FlatLaf, PDFBox, iCalendar, GitHub), versions, addresses, the author, the copyright line, `MIT License`, enum values, and saved values are never translated. The suggested names of exported files are (RF-23).

**Menu.**

- `View → Language` (`Alt+V`, `L`; in Spanish `Vista → Idioma`, `Alt+V`, `I`) follows `Appearance` and holds two mutually exclusive radio items, `English` and `Español`, always named in their own language, so a user who chose a language by mistake can always find the way back. The checked item is always the language shown, never a failed request.
- In Spanish: `Archivo` (`A`), `Exportar a PDF...` (`P`), `Exportar a iCalendar...` (`I`), `Vista` (`V`), `Apariencia` (`A`), `Claro` (`C`), `Oscuro` (`O`), `Idioma` (`I`), `Ayuda` (`Y`), `Acerca de` (`A`). Each mnemonic is a letter of its text and unique in its menu; `Ctrl+E` and `Ctrl+I` are the same in both languages. Accessible descriptions are translated.

**Switching.**

- On the EDT, the requested texts are loaded and checked first; then the existing window is shown in the new language in place (menus, actions, settings, both calendars including the hidden one, legend, status, tooltips, accessible names, and measured sizes), and the standard Swing texts (file chooser, option pane buttons) follow for the dialogs opened afterwards. The window, its panel, the actions, and the file executor are not created again, and the look and feel is not reinstalled.
- A switch keeps everything else: the active and saved schedule, every pending setting (schedule type, spinner values and uncommitted or invalid text, on-site day, selected week), the cursor, the view, the annual scroll position, the focused and hovered week, the theme, the window, the busy state, the export guard, and queued operations. It runs no `Generate` or `Reset`, and a translated label in a selector never changes its value or fires its action.
- The status message is kept as a message and its parameters, not as text, so the message shown is rendered again in the new language with the same severity.
- The choice is then saved in the background (see below). Choosing the language shown, once saved, does nothing; choosing it after a failed save retries the save without showing anything again.
- If the texts cannot be loaded, or showing them fails, the previous language is shown again throughout, its menu item stays checked, nothing is saved, and `The application could not be shown in <language> (<reason>). It is still shown in <previous language>.` is reported in the previous language.
- At startup, saved Spanish texts that cannot be used start the application in English, with a logged warning and the file unchanged; English texts that cannot be used stop the startup with an error dialog.

**Texts and formats.**

- All texts are in two UTF-8 resource bundles with identical keys, `messages.properties` (English, the base) and `messages_es.properties`, loaded without falling back to the host's locale; a missing key is a test failure, never a partially English Spanish window. Messages are formatted with `MessageFormat` in the chosen locale.
- Month and weekday names are in the bundles, not taken from the JDK's locale data: `January 2027` / `Enero de 2027`, `Sun`–`Sat` / `Dom`–`Sáb`, `Su`–`Sa` / `Do`–`Sá`; a month after a preposition is lowercase in Spanish (`Se exportó enero de 2027 a ...`). Weeks still start on Sunday in both languages. Saved values, the ISO reference date, technical timestamps, and the dates in file names are formatted independently of the language.
- Expected failures carry a reason that is rendered in the language shown (for example `permiso denegado`); an operating system's own message, a path, or a library's detail is shown as it is. Technical logs and exception messages stay in English.

**Exports.**

- The language shown is captured with the rest of the export's snapshot on the EDT, before the first dialog (RF-13, RF-15): the export's dialogs and its document use that language, whatever language is shown when the file is written. The outcome on the status line is rendered in the language shown when it is displayed, and again after a later switch.
- PDF: title (also the document's metadata title), month and weekday names, schedule and reference lines, labels, and legend in the captured language; annual marks `R`/`O` in English and `R` (`Remoto`) / `P` (`Presencial`) in Spanish, chosen by work mode. Standard Helvetica and Helvetica-Bold (WinAnsi) hold every Spanish character used; layout, margins, palette, and the one A4 landscape page are unchanged, and no font is scanned or embedded.
- iCalendar: only `SUMMARY` is translated, `On-site Work` / `Trabajo presencial` and `Remote Work` / `Trabajo remoto`; `PRODID:-//Hybrid Work Calendar//EN` and every other property, rule, and byte format of RF-15 are unchanged. Exporting again in another language does not change events imported before, and may duplicate them.
- The suggested file names are in the captured language (RF-23); their dates are the same digits in every language.

**About.** The dialog opened after a switch is in the new language: its labels, section states, messages, and the copied system information (`Versión de la aplicación: ...`, `Desconocido` for an unknown version), with the same fields in the same order and no personal data.

**Persistence.**

- The RF-08 file holds an optional `language` property, `ENGLISH` or `SPANISH`; no schema version is added. A missing property means English, is not an error, and does not cause a rewrite; the first startup writes `language=ENGLISH`. An empty or unknown value means English with a logged warning and the file unchanged, and invalidates neither a valid cycle nor a valid theme; a valid language in a file with an invalid cycle or theme is still used. An unreadable, malformed, or unknown-schema file gives English and is preserved.
- A language save, after a successful switch, runs on the single file executor and keeps the schema version and every other entry, invalid ones included; it never rewrites an unreadable, malformed, or unknown-schema file. It does not disable `Generate`, `Reset`, or the exports.
- `Generate` and `Reset` keep the saved language and theme, and keep an invalid stored language as written; a theme save keeps the language and a language save keeps the theme. An empty or unknown value is not a saved language, before or after a cycle save, so choosing `English`, already shown, saves it and repairs the entry; a missing entry is the saved English of older files.
- A failed language save keeps the language for the session and reports `The language was applied, but your language preference could not be saved (<reason>). Choose the language again in View > Language to retry.`; a later success reports `Your language preference was saved.` Saves are tracked like the theme's: rapid switches leave the last choice in the file, a completion that has been superseded is not reported as the latest, a successful save does not replace an unrelated message, and a successful cycle save does not count a language whose own save failed as saved.

### RF-17. Vacation planner

> RF-25 supersedes this section where it allows starts and search ranges before today, or gives on-site and remote days that the cycle does not cover.

Requirement added after the 0.2.0 release at the user's explicit request. It supersedes, for the planner only, the exclusion of holidays, vacations, and the selection of individual days, and the rule that an export needs an active schedule. It changes no rule of the work cycle: `WorkSchedule` never sees a holiday or a vacation, and a date can be both nominally on-site and a vacation day.

> RF-22 adds company days off, which are excluded from the working days as holidays are, and RF-21 lets days be imported as well as entered by hand. Where they differ from this section, they prevail: the working day, the dialog (now `Non-working days...`), one more measure, one more mark, and one more kind of event. The rest applies unchanged.

**Terms.**

| Term | Meaning |
| --- | --- |
| Working day | Monday to Friday, except a registered holiday. |
| Vacation day | A working day spent by the vacation. |
| Vacation | From its start to the last vacation day, both included, with the weekends and holidays between them. |
| Continuous days off | The vacation extended over the non-working days right before and after it. |
| Return to work | The first working day after the vacation. |
| Simulation | The start and number of days being tried, in memory only. |
| Saved plan | At most one start and number of days, saved explicitly. |

**Planning modes.** `Work Schedule | Vacation Planner` (Spanish: `Calendario laboral | Vacaciones`) at the start of the navigation bar chooses what the calendars are for, independently of `Monthly | Annual`. The application always starts in Work Schedule; the mode is not saved. Each mode shows its own settings; the cursor, `Today`, and the view are shared, and switching keeps the pending settings of both modes, invalid text included. The status line is shared too: information about one mode (such as the restored cycle or a saved plan) goes when that mode is left, while errors, warnings, and messages about neither mode stay.

| | Work Schedule | Vacation Planner |
| --- | --- | --- |
| Monthly | Selects whole weeks, as in RF-04 | Selects a working day, also of an adjacent month (the month shown stays) |
| Annual | Selects weeks, as in RF-19 | Selects a working day of the year; blank slots do nothing; month headings still open the month |
| Vacation shown | The saved plan | The simulation |
| Settings | Schedule type, counts or day, `Reset`, `Generate` | `Vacation days`, start (read-only), `Find best dates...`, `Manage holidays...`, `Options`, `Save plan` |

- Weekends and holidays cannot start a vacation: choosing one keeps the start and explains why on the status line.
- Keyboard: in both views the arrows move the focused date by a day or a week, and Enter or Space chooses it. The twelve months of Annual are one Tab stop for dates, besides the month headings.

**Holidays.** Registered by hand in `Manage holidays...`: a date of the years 0001 to 9999, unique, and an optional name of up to 120 Unicode characters on one line, trimmed and never translated. Each is one date that never repeats; none is downloaded, computed, or moved to a weekday. A weekend holiday is marked and changes no calculation. The dialog edits a copy: `Apply` saves the whole list in the background and only then changes the calendars and results; a failed save keeps the dialog open with its edits; `Cancel` and Escape discard them. `Apply` saves the list, not a date or name still in the fields and not added to it.

**Calculation** (`VacationCalculator`). From the start, which must be a working day, each working day spends one vacation day until the count (1 to 366, 20 by default) is spent; the other days are skipped. A start is never moved. A result that would leave the years 0001 to 9999 is refused.

| Measure | Definition |
| --- | --- |
| Vacation days used | The vacation days, equal to the count. |
| Calendar days | From the start to the last vacation day, both included. |
| Continuous days off | See above; includes the adjacent weekends and holidays. |
| Weekday holidays | Registered holidays from Monday to Friday within the vacation. |
| On-site days avoided, remote days covered | Vacation days by their mode in the active schedule, so never a holiday or weekend; they add up to the count. Without a schedule, `Unavailable`, not zero. |

Worked examples, with illustrative holidays:

| Start | Days | Holidays | Last vacation day | Return | Calendar days | Continuous days off |
| --- | ---: | --- | --- | --- | ---: | ---: |
| Mon 2027-01-11 | 10 | None | Fri 2027-01-22 | Mon 2027-01-25 | 12 | 16 |
| Mon 2027-01-11 | 10 | Thu 2027-01-21 | Mon 2027-01-25 | Tue 2027-01-26 | 15 | 17 |
| Mon 2027-01-11 | 10 | Sun 2027-01-17 | Fri 2027-01-22 | Mon 2027-01-25 | 12 | 16 |
| Fri 2027-01-15 | 1 | None | Fri 2027-01-15 | Mon 2027-01-18 | 1 | 3 |
| Wed 2026-12-30 | 3 | Fri 2027-01-01 | Mon 2027-01-04 | Tue 2027-01-05 | 6 | 6 |

With a 3×1 cycle whose first on-site week starts on 2027-01-17, the second example avoids 4 on-site days and covers 6 remote days.

**Simulation and saved plan.**

- Choosing a start or changing the count recalculates at once and writes nothing. A count that is not a whole number from 1 to 366 shows no result, only its explanation, and disables `Save plan` and `Find best dates...`. Such text stays as typed: leaving the field, Enter, Escape, the arrows, and changes of start, view, mode, language, or theme never turn it into a number. Only valid text, `Restore saved plan`, or a result of `Find best dates...` replaces it. The arrows start from the number typed.
- The first visit to the planner starts from the saved plan, or from no start and 20 days. The summary says `No vacation selected`, `Unsaved simulation`, or `Saved plan`.
- `Save plan` saves the start and the count; replacing another plan asks first, also when the file holds `vacation` entries that are not a valid plan, which the question then says. A simulation changed during the save stays an unsaved simulation. A failed save keeps the previous plan and the simulation.
- `Options` holds `Clear simulation` (removes the start, keeps the count and the plan), `Restore saved plan`, and `Delete saved plan...`, which asks first and keeps a simulation other than the deleted plan.
- `Reset` and `Generate` keep the holidays, the plan, and the simulation; only the on-site and remote measures change.
- If a holiday falls on the start of the plan or the simulation, the request is kept, its result and marks are removed, and the reason is shown; removing the holiday makes it valid again.

**Marks.** Work-mode colors and labels stay. A filled violet strip marks a vacation day, a hollow one a day off that spends none (the weekends and holidays of the continuous days off), and a teal diamond a holiday, with the words `Vacation` and `Holiday` in the monthly cells wide enough for them, the holiday and its name in the tooltip and accessible name, and legend entries while they are relevant. The legend uses one row when it fits, and otherwise two: the marks of the planner on the second one, or two balanced rows if that would leave an entry alone.

**Best dates.** `Find best dates...` tries every working day of an inclusive range (at most 366 days; the month or year shown is suggested) as the start of the number of vacation days entered; the vacation may end after the range. Up to ten starts are listed, with dates aligned to the left and numbers to the right, from best to worst by:

| Look for | Then |
| --- | --- |
| On-site days avoided (default with an active schedule, unavailable without one) | Continuous days off, weekday holidays, earliest start |
| Continuous days off (default without a schedule) | On-site days avoided, weekday holidays, earliest start |
| Weekday holidays | Continuous days off, on-site days avoided, earliest start |

`Use this start` makes the selected result the simulation and goes to its month in the view shown; it saves nothing. The search uses the calculation of the manual planner, and is run again if the cycle or the holidays changed before a result is used.

**Exports.** Both capture, with the rest of their snapshot and before the first dialog, the holidays and the vacation shown: the saved plan in Work Schedule, the simulation in the planner, said to be unsaved, and none when it is not valid. Exporting saves nothing.

- PDF (RF-13) prints the period with the marks and their legend, and one line with the whole plan when it touches the period. Without a schedule it is available when the period has a holiday or a day of the vacation, and says `No active work cycle`. Holiday names are not printed, because the standard fonts cannot write every name.
- iCalendar (RF-15) adds `Include`: `Work schedule` (with its three filters), `Vacation days`, and `Public holidays`, each available only with something to export. Work Schedule selects the first alone when there is a cycle; the planner, or Work Schedule without a cycle, selects the other two where available. An included vacation day or holiday replaces the workday of its date; one that is not included leaves it, so the work schedule alone is the file of RF-15. Summaries are `Vacation` / `Vacaciones` and `Public holiday` / `Día feriado`, followed by `: <name>`. Weekend holidays are included; other days off are not. A choice without events creates no file.

**Persistence.** Optional entries in the RF-08 file, in any schema version:

```properties
holiday.2027-01-21=Illustrative holiday
holiday.2027-02-15=
vacation.start=2027-01-11
vacation.days=10
```

- One `holiday.<ISO date>` per holiday, with its name or nothing; both `vacation` entries or none. Results, simulations, and search options are never saved. A file without them is valid and is not rewritten.
- Each entry is validated by itself. Invalid holidays are left out and an invalid plan is not used; both are reported on the status line, kept in the file, and discard neither the valid holidays nor the cycle, theme, or language. The warnings name entries of the user's file, so they are never logged.
- A holiday save changes only the holiday entries, and a plan save or deletion only the two `vacation` entries; the schema version and all others, invalid ones included, are kept. Neither rewrites an unreadable, malformed, or unknown-schema file. `Generate`, `Reset`, theme, and language saves keep the planner's entries, except that a `Generate` or `Reset` that replaces such a file cannot keep what it could not read.
- All saves run on the single file executor. Versions before 0.3.0 have no planner; going back to one is not supported.

**Out of scope:** vacation balances or entitlement, several plans, history, approvals, half-days, other working weeks, recurring, regional, or downloaded holidays, reminders, and synchronization.

### RF-18. Work that is not hybrid

> With RF-25, also in these modes nothing before today is chosen, marked, or exported. The last hybrid cycle can be applied again with its past reference, unchanged.

Requirement added after the 0.3.0 release at the user's explicit request, for version 0.4.0. It lets people who work every day at the same place use the planner and its exports. Where it differs from RF-01 to RF-17, it supersedes them; with a hybrid cycle or without a schedule, they apply unchanged.

**Types.** `Schedule type` also offers `100% on-site` (`FULLY_ON_SITE`; Spanish `100% presencial`) and `100% remote` (`FULLY_REMOTE`; `100% remoto`), after the two hybrid types. Every date has that one work mode in the domain. They have no reference, week counts, or on-site day, and asking for one is a programming error. They are applied only by choosing them and pressing `Generate`: missing or invalid data is never read as one of them, and an applied one is not the same as having no schedule. A new installation still starts with the unconfigured weekly cycle.

**Choosing one.** The week counts, the on-site day, and the reference week are hidden, and weeks can be neither hovered nor selected; the selection comes back with a hybrid type. `Generate` is enabled at once, in both views, whatever the hidden controls hold. Until it is saved, the active schedule, its colors, and the exports stay, and the status line says what `Generate` would apply.

**With one active.**

| | Behavior |
| --- | --- |
| Planning mode | `Vacation Planner` is shown and `Work Schedule` is disabled, with the reason in its tooltip. The view and the cursor are kept, and Monthly and Annual both work. |
| Schedule type, `Reset`, `Generate`, active schedule | Beside the calendar of the planner, above the summary: the same controls as in Work Schedule, moved there, so there is only one pending choice. |
| Calendars | No work-mode colors, labels, descriptions, or legend, and no selected week. Weekends, today, holidays, and the vacation as always. |
| Planner | Same calculation, plan, simulation, and holidays. On-site and remote days are not applicable, so their lines are left out (without a schedule they are still `Unavailable`). |
| Best dates | `On-site days avoided` is not offered, and refused by the domain; `Continuous days off` is the default. The order is that of a search without a schedule. The columns about work modes are left out. |
| PDF | Available when the period has a holiday or a day of the vacation. It names the work mode (`Work mode: 100% on-site`) instead of a cycle, without marks or legend of work modes. |
| iCalendar | `Work schedule` is not available; the vacation and the holidays are. |

**Going back.** Choosing a hybrid type makes `Work Schedule` available again and opens it, only to set the cycle up: nothing is colored or exported, and the search and the summary do not change, until `Generate` saves it. The type of the last applied hybrid cycle shows its reference and parameters, unless the user has already changed that type since; the other one shows its own settings of the session or the defaults, never the reference of the kept cycle. Choosing again a type that is not hybrid returns to the planner. One type that is not hybrid can replace the other directly in the planner.

One rule decides all of this: Work Schedule is available unless the active schedule is not hybrid and the chosen type is not either.

**Saving.** A `Generate` that fails keeps everything, and the choice, to be tried again. Changes made during the save are not applied, and stay pending.

**Startup.** With a saved schedule that is not hybrid, the application starts in the planner, in the monthly view of the current month, with the saved plan, holidays, theme, and language.

**Reset.** Also available from the planner. It removes the schedule and the last hybrid cycle, and shows Work Schedule, Monthly, and the current month with the unconfigured weekly cycle. It keeps the holidays, the plan, the simulation, the theme, and the language; its tooltip says so. Choosing or applying a type that is not hybrid is not a reset.

**Persistence.** Schema version 3 (RF-08). `scheduleType` alone describes a schedule that is not hybrid. The last applied hybrid cycle, never a draft, is kept with it under the prefix `lastHybrid.`, in the entries it would have as the active schedule. It is taken from the file by the same save, kept by every later save that is not a hybrid `Generate` or a `Reset`, and never used as the active schedule. If it is invalid or incomplete, it is reported on the status line, kept in the file, and not used, and discards nothing else.

**Out of scope:** schedules with other fixed days or partly remote weeks, and work modes changing on a date.

### RF-19. Reference week selection in the annual view

> RF-25 supersedes this section where it selects weeks through past dates or starts the focus on them.

Requirement added after RF-18 at the user's explicit request, for version 0.4.0. It supersedes the statements of RF-12 that reserved the selection to the monthly view. It adds no schedule type, setting, or saved entry.

**When.** In Work Schedule, while the chosen schedule type is hybrid, with or without an active schedule, and so also while a cycle is being set up to replace work that is not hybrid (RF-18). With a chosen type that is not hybrid, dates have neither hover nor selection. In the vacation planner, dates choose the start of the vacation, as in RF-17, whatever the type.

**Mouse.** Pointing at a date highlights its whole week, Sunday to Saturday, and a click with the main button selects it, also on a weekend or a holiday. The narrow gap between two dates of a month belongs to them, so the hover does not flicker. Empty slots, month names, weekday headings, the space between months, and the other buttons select nothing, and the selected week clicked again changes nothing. The view, year, cursor, scroll position, and the other settings stay; nothing is applied or written. The hover goes when the pointer leaves the dates, and with a change of year, view, planning mode, or type.

**One week, several months.** A week is identified by its Sunday and marked on every date it has in the year shown, in two months if it is split; the empty slots of adjacent months stay empty.

| Date clicked | Reference | Marked |
| --- | --- | --- |
| June 30 or July 1, 2027 | June 27, 2027 | June 27–30 and July 1–3 |
| December 31, 2026 or January 1, 2027 | December 27, 2026 | December 27–31 in 2026; January 1–2 in 2027 |
| February 29, 2028 | February 27, 2028 | February 27–29 and March 1–4 |

**Appearance.** The colors of the monthly view: a tint for the hover, and an outline around the dates of the week in each month. The selected week shows no hover. Today keeps its outline whole, and the work color, the holiday diamond, and the vacation strips are not covered. No size changes. `Selected week` is in the legend of both views while the chosen type has a reference, and not in the planner.

**Keyboard and accessibility.** The dates are one Tab stop before the month names, as in the planner, and none when nothing can be chosen. The arrows move a focused date by a day or a week within the year, scrolling to it if needed, and select nothing; Enter or Space selects its week. The focus starts on the first date of the selected week in the year, else today, else January 1. The accessible description gives the date, its week, and the keys.

**State.** There is one pending reference, in `MainPanel`, which both views show and change in the same way. It survives navigation, opening a month, and changes of view, mode, language, and theme. In a single-day schedule a date gives the week only, never the on-site day. `Generate`, `Reset`, saving, restoring, and exporting are unchanged: colors and exports are those of the active schedule, `Generate` keeps the view and the year, and a week selected during a save stays pending.

**Out of scope:** selection of single days or ranges of weeks, changing year with the arrow keys, and navigation with the mouse wheel (later added by RF-20).

### RF-20. Navigation with the mouse wheel

> With RF-25, the wheel stops at the current month or year, as the arrows do.

Requirement added after RF-19 at the user's explicit request, for version 0.4.0. It supersedes the exclusion of RF-19. It is a shortcut for the previous and next arrows, which stay as they are, and it adds no control, setting, or saved entry.

**What it does.** Over the calendar shown, the wheel or the equivalent touchpad gesture goes to the previous period (up) or the next one (down): a month in Monthly, and a year in Annual, keeping the month of the cursor, whatever month is under the pointer. The result is that of the arrow. It works in both planning modes, with or without a schedule, whatever the schedule type, and needs neither a click nor the focus.

**Where.** Over the whole content of the calendar: in Monthly, the dates of the month and of adjacent ones, their labels, the weekday headings, and the gaps; in Annual, the visible area of the months, with their names, weekday headings, dates, empty slots, and gaps. Not over the toolbar, settings, summary, legend, or status, nor in dialogs or menus, which keep the wheel they had. The calendar that is hidden does nothing. With Ctrl, Alt, Shift, or Meta the wheel does nothing over the calendar, and neither does a horizontal movement, which arrives as the wheel with Shift.

**Annual scrolling.** When the months do not fit, the wheel over them still changes the year, at any scroll position and also at both ends, and never scrolls. The scroll bar (thumb, track, and the wheel over the bar itself, as before) and the keyboard focus move within the year. The scroll position after a change of year is that of the arrows.

**Amount.** A whole notch is one step at once. Parts of a notch, as touchpads and high-resolution wheels send, are added up until they make one. A movement gives one step at most, however large, and steps in the same direction are at least 120 ms apart. What is left over is discarded: nothing moves after the gesture ends. The opposite direction answers at once and starts from zero. An unfinished part is forgotten after 400 ms without movement, when the pointer leaves the calendar, and when the view changes.

**What it keeps.** Navigation is presentation only: the active schedule, the pending settings with their text, the selected week, the planner's start, simulation, plan, and holidays, the status, the focus, and the configuration file do not change. The hover goes, as with the arrows, and so does an open tooltip, whose date is no longer there. During a save or an export the wheel behaves as the arrows.

**Out of scope:** horizontal navigation, zoom, scrolling by weeks, other gestures, and a sensitivity setting.

### RF-21. Import of days from iCalendar

Requirement added after RF-20 at the user's explicit request, for version 0.4.0. It supersedes the rule of RF-17 that days are only entered by hand. It imports concrete dates once, on request and from local data: there is no address, subscription, synchronization, or download, and no repeating holiday is stored.

**Source.** `Import...` in the dialog of non-working days opens an import dialog, with a local `.ics` file or text pasted into a field. The clipboard is read only by pasting, and nothing a calendar refers to is opened. The user chooses what the days are, `Public holidays` or `Company days off` (the tab shown is proposed), because no calendar tells it reliably, and an inclusive range of at most 10 years (the year the calendar shows when the dialog of non-working days is opened is proposed for both ends, whatever day is selected or typed there).

**What is read** (RFC 5545). Only `VEVENT`s of whole days, those with `DTSTART;VALUE=DATE`. An event lasts until the day before `DTEND`, or for its `DURATION` of days or weeks, or one day. Dates are calendar dates and never converted between time zones. UTF-8 (a byte order mark is accepted), CRLF or LF, folded lines, escapes, and names in any case are understood; other components and unrelated properties are ignored.

| Event | Result |
| --- | --- |
| Repeats with `FREQ=YEARLY`, and optionally `INTERVAL`, `COUNT` or `UNTIL`, `BYMONTH`, `BYMONTHDAY`, `BYDAY`, `BYSETPOS` | Its dates in the years chosen, counted from its own start. February 29 is never moved. |
| `EXDATE` and `RDATE` with dates; one occurrence moved or cancelled | Respected |
| With a time, from midnight to midnight too, or a date without `VALUE=DATE` | Left out |
| Cancelled, or in a calendar with `METHOD:CANCEL` | Left out |
| Any other rule, a start outside its own rule, or an exception or change that is not supported | The whole series is left out, its first date too |
| Different events with one `UID`, or a change without its series | Left out |
| Dates that do not exist, ends that are not after the start, or lines that cannot be read | Left out |

Each event left out is told with the reason; the others are offered. A text that is not a whole calendar (not UTF-8, cut short, unbalanced, another version) is refused entirely, as is one over a limit: 2 MiB, 10,000 events, 20,000 dates with their names, or a bounded amount of work.

**Preview.** Reading adds nothing. The preview lists the dates in order, with their name and status, compared with the days in the dialog, those not yet applied included:

| Status | Selection |
| --- | --- |
| New | Selected at first |
| Several names for one new date, those that are not valid included | None selected, not even the only valid one, and `Select all new` selects none; the user can select one |
| Already registered with that name | Cannot be selected |
| Already registered with another name, which stays | Cannot be selected |
| A name of more than 120 characters, or with a line break or control character, also at its ends | Cannot be selected until the user corrects it, on all its dates at once; it is never cut or changed otherwise |

Spaces around a name are removed, and a name with nothing else is empty. A name that is not valid is shown on one line and, if it is long, by its first 120 characters and an ellipsis, with the reason. What is shown is not the name: it becomes one only if the user changes it or accepts it with Enter, and never the shortened one; leaving the editor untouched corrects nothing. A correction selects its dates that have no other name. Where other names remain it selects nothing, and another name chosen before stays chosen; a date that gets a second name has to be chosen again.

A day of the other category on the date is told too, and does not prevent the import. The counts say whether they are of dates or of events, and include the repeated dates, those outside the years (of events that do not repeat), and the series limited to the years. `Select all new` and `Clear selection` change the selection. `Import selected` adds the selected days to the list of the dialog, which saves them only with its `Apply`; it never replaces or removes a day, so importing the same calendar again adds nothing. Any change of the source, category, or years discards the preview, and an analysis that ends late is ignored. `Cancel`, Escape, and closing change nothing.

**Privacy.** Reading runs in the background. The source, its path, and the choices are neither saved nor logged.

**Out of scope:** addresses and subscriptions, other frequencies and rules, events with a time, automatic classification, and updating or removing days from a calendar.

### RF-22. Company days off

Requirement added with RF-21 at the user's explicit request, for version 0.4.0. A company day off (`Company day off`, Spanish `Día libre de empresa`) is a date on which the company does not work, such as a closure between holidays, with an optional name or reason. It is not a public holiday, and the two are kept, shown, counted, and exported apart.

**Working day.** Monday to Friday, neither a public holiday nor a company day off. `HolidayCalendar.isWorkingDay` is the only rule, for the start, the calculation, the search, and the days off. The work schedule is unaware of both: the mode of the date and its color stay.

- A company day off spends no vacation day and cannot start a vacation; choosing one keeps the start and explains why. A plan that starts on one is kept without a result, as with a holiday.
- A date may be in both categories, each with its name. It is one non-working day, and removing one leaves the other.
- On a weekend it is marked and changes no calculation.

**Measures.** `Company days off` (Spanish `Libres de empresa`) counts those from Monday to Friday within the vacation that are not public holidays too; `Weekday holidays` counts the public holidays, so no date is counted twice. The line is shown while any company day off is registered. The search has the same options and order as in RF-17: `Weekday holidays` means public holidays, and `Continuous days off` includes both.

Worked examples, with illustrative dates, from Monday 2027-12-20:

| Days | Company days off | Holidays | Last vacation day | Return | Continuous days off |
| ---: | --- | --- | --- | --- | ---: |
| 3 | Dec 23 and 24 | Sat Dec 25 | Wed Dec 22 | Mon Dec 27 | 9 |
| 5 | Dec 23 and 24 | None | Tue Dec 28 | Wed Dec 29 | 11 |
| 5 | Dec 22 | Dec 22 | Mon Dec 27 | Tue Dec 28 | 10 |

**Dialog.** `Non-working days...` (Spanish `Días no laborables...`) replaces `Manage holidays...`, with one tab for each category. `Add`, `Update selected`, and `Remove selected` work on the tab shown. `Through` adds every date from the first to a last one, both included and at most 366, weekends too, with the same name. If some are already registered, they are told first, and pressing `Add` again adds the others; none is replaced. `Apply` saves both categories in one write, and only then changes the calendars; `Cancel` discards the edits of both.

**Marks.** A pink square in both calendars and both modes, with the word `Company` in the monthly cells wide enough for it, both names in the tooltip and accessible name, and a legend entry while any is registered. On a date in both categories the square and the diamond of the holiday are both shown.

**Exports.**

- PDF: the same marks and a legend entry, when the period has any; names are not printed. Without a hybrid schedule, a period with a company day off can be exported.
- iCalendar: `Include` adds `Company days off`, available when the chosen period has any, and selected at first when the public holidays are. An included one replaces the workday of its date, with the summary `Company day off`, or `Company day off: <name>`. With both categories included, a date in both is one event, such as `Public holiday: <name> / Company day off: <name>`. The work schedule alone is the file of RF-15.

**Persistence.** `companyDayOff.<ISO date>=<name or empty>`, with the rules of `holiday.` entries: optional, without a new schema version or a rewrite at startup, validated one by one, and with invalid ones reported, not used, and kept. `Generate`, `Reset`, and every other save keep them. An earlier version ignores them and would count those dates as working days, so going back is not supported.

### RF-23. Suggested names and confirmation of an export

Requirement added after RF-22 at the user's explicit request, for version 0.4.0. It supersedes the names of RF-13 and RF-15, which began with `hybrid-work-calendar-`, the rule of RF-16 that they do not depend on the language, and the exclusion of opening the file in 11.19. What is exported, when an export is available, the format of the files, and their safe publication do not change.

**Suggested names.** The name tells the planning mode the export started in, in the language shown then, and the period:

| Started in | Language | Month | Year |
| --- | --- | --- | --- |
| Work Schedule | English | `work-calendar-2027-01` | `work-calendar-2027` |
| Vacation Planner | English | `vacation-calendar-2027-01` | `vacation-calendar-2027` |
| Work Schedule | Spanish | `calendario-laboral-2027-01` | `calendario-laboral-2027` |
| Vacation Planner | Spanish | `calendario-vacaciones-2027-01` | `calendario-vacaciones-2027` |

- PDF adds `.pdf` and iCalendar `.ics`. The digits are ASCII, with four for the year and two for the month, whatever the locale of the computer.
- The mode and the language are captured with the rest of the export, before its first dialog. The mode is not deduced from what is exported: from Work Schedule, an export with the saved vacation is a work calendar, and from the planner one with holidays only is a vacation calendar. It is neither the view (Monthly or Annual) nor the schedule type.
- In the iCalendar options, the period changes the date of the name, and what is included changes nothing. The save dialog suggests the name the options show.
- It is only a suggestion: any name and folder can be chosen, with the rules of RF-13 for the extension and for existing files. No file is renamed, and earlier ones are not touched.

**Confirmation.** Once the file is published, the status line tells it as before, and an application-modal dialog of the main window, the same for both formats, titled `Export completed` (Spanish `Exportación completada`), shows:

- `Calendar exported successfully.`, `Saved to:`, and the absolute path of the published file as plain text that can be selected and copied. A long text wraps, up to four lines, and then scrolls, so no path makes the dialog outgrow the screen.
- On a small screen, or with a large scale, the dialog takes the room there is inside its title bar and borders. The texts scroll together, and the buttons, outside what scrolls, take the rows they need, so they are always whole. The outcome of a request is scrolled into view. With enough room there is one row of buttons and no scroll bar.
- The system may tell the size of the title bar only once the dialog is open. The dialog then grows; the title bar never takes room from the texts. A new outcome gives the dialog the size it needs, larger or smaller.
- The note about a temporary file that could not be removed, if any.
- `Open file` (`O`), `Show in folder` (`S`), and `Close` (`C`); in Spanish, `Abrir archivo` (`A`), `Mostrar en carpeta` (`M`), and `Cerrar` (`C`).

`Close` is the default button and has the focus at first, so Enter alone opens nothing; Enter on another button presses that one. Escape and the window's own button close it. It is in the language shown when it opens. Nothing is opened or imported by itself.

There is no confirmation after a cancellation, a refused replacement, a choice without events, or a failure, nor once the window is closed, when an accepted export is still written. If another dialog is open, such as About, the confirmation waits until it closes. Confirmations are shown one at a time. While one is open no export is in progress.

**Opening.** The desktop is asked through `java.awt.Desktop`, only when a button is pressed, on a short-lived thread apart from the file executor. The only exception is the selection of the file on a Linux desktop, described below.

- `Open file` gives the file to the application associated with it. Nothing else is opened in its place.
- `Show in folder` asks the file manager to show the folder with the exported file selected, in the first of these ways that exists:
  1. `Desktop.browseFileDirectory`, where Java supports it.
  2. On a Linux desktop, the method `ShowItems` of the service `org.freedesktop.FileManager1` of the session bus, which GNOME Files and other file managers offer. It is called once with `/usr/bin/gdbus`, a fixed program with separate arguments and no shell; the only one that varies is the address (URI) of the file. The file manager has 5 seconds to answer and the program 8 to end, or it is ended; its words are never shown or logged.
  3. Where neither exists (another system, no display, no `gdbus`, no session bus, or no such service or method), the folder is opened instead, once, and the dialog says that the file may not be selected in it.
- If the file manager was asked and refused, or did not answer in time, that is told, and nothing else is opened: it may still have opened a window. The same holds for a failure of Java's own way.
- `gdbus` is optional: it is neither a dependency of the build nor of the packages.
- If the file is gone, it is told, and `Show in folder` becomes `Open folder`, for the folder it was in, if that can be opened.
- A success only says that the system was asked: what the other application does is not known. An unsupported action or a failure is told in the dialog, never as a failure of the export, and can be tried again.
- One request runs at a time; more clicks meanwhile do nothing. The dialog can be closed without waiting, and an answer that arrives later is ignored. Both actions stay available after a success.

The dialog changes no file and no state, and nothing about it is saved.

**Out of scope:** preview, printing, opening or importing by itself, remembering or listing exported files, and a preference to hide the confirmation.

### RF-24. Adaptive layout and consistent texts

Requirement added after RF-23 at the user's explicit request, for version 0.4.0. It changes presentation only: no schedule rule, plan, import, export content, saved value, or configuration entry changes.

**Main window.** It opens at 1100×800 and can be made as small as 800×600 plus the menu bar (section 6.2), both scaled, never larger than the usable area of its screen, which may begin anywhere. It is not resized or moved when the language or the theme changes, and its size is not saved. What does not fit moves, in whole groups, before anything is cut:

- **Settings.** A caption is always with its control, and the two week counts are together. Everything is on one row if it fits. Otherwise the last field, the reference week, goes to a second row beside the active cycle, `Reset`, and `Generate`; with still less room the fields fill the rows they need and the actions take one of their own. Room is kept for the longest active summary and week, so that applying a cycle or choosing a week moves nothing.
- **Toolbar.** One row with the period in the center; or the two selectors above, and the period and `Today` below; or one row for each selector and one for the period. The arrows do not move with the length of the month.
- **Calendar.** Monthly always shows its six weeks. A date without the height for two lines has one: the day number, then the work mode, the marks, and the word of the plan if there is room. If the longest name of a work mode does not fit, every date shows its letter instead (`R`/`O`, or `R`/`P` in Spanish, as in the PDF); the color, the legend, the tooltip, and the accessible name stay. The smallest date has room for its number, that letter, and the marks of a holiday and a company day off at once, one above the other if they do not fit side by side, and no arrangement gives it less. Annual uses fewer columns and scrolls, as in RF-12.
- **Legend.** As few rows as fit, with no entry alone on one if another division avoids it.
- **Planner.** Its summary stays beside the calendar while the dates keep the width they need in Monthly, whichever view is shown, and scrolls by itself; otherwise it goes below the legend.
- **Last resort.** With less room than all of that needs, for example a small screen at 200%, the content of the window scrolls. A control that gets the keyboard focus, and a date reached with the arrow keys, is scrolled into view, through every scroll pane around it; so is the row or the caret that the keys move in a table or a text. A click never scrolls the window. The wheel over a calendar still changes the period (RF-20), and over the rest it scrolls.

**Dialogs.** The search, the non-working days, the import, and the iCalendar options open at the size of their content, or at the room on the screen if there is less, and can be made smaller. Fields and buttons go to more rows, lists become shorter, wide tables scroll sideways instead of cutting their columns, and the rest scrolls above the final buttons, which are always in view. Nothing entered or selected is lost. The confirmation of RF-23 and About keep their own rules. Message boxes and confirmations fit the usable screen as a whole, with their icon, buttons, title bar, and borders: a long text or path wraps, scrolls above the buttons, and is shown as plain text. `Cancel` stays the default of a confirmation, and only its own button confirms. File dialogs are no larger than the screen.

**Texts.** Each concept has one name in each language, in full wherever there is room: `Día feriado`, `Día libre de empresa`, `Día no laborable`, `Día de vacaciones`, and `Día de descanso` in Spanish. Only a date of the calendar, a table heading, and a line of the summary use a shorter one (`Feriado`, `Empresa`, `Descanso`). The button of the planner is `Vacaciones`, and its tooltip and dialogs say `Planificador de vacaciones`.

**Out of scope:** a saved window size, a smaller font to make things fit, other languages, and a new design.

### RF-25. Planning from the current date on

Requirement added after RF-24 at the user's explicit request, for version 0.4.0. The application plans what is ahead; it is not a record of what was worked. RF-25 supersedes the earlier sections wherever they select, show, search, or export dates before today or before the start of the cycle. The calculation of the cycle (section 5.2), the saved file, and the types of RF-18 do not change.

**Terms.** *Today* is the local date of the application's clock, and it is included in what can be planned. The *coverage* of a hybrid cycle starts on the later of today and the Sunday of its reference.

**Dates that can be chosen.**

| Choice | Rule |
| --- | --- |
| Reference week | Through a date from today on, in a week with a Monday to Friday from today on. The reference is still the true Sunday, also if it is past or in the previous year. Holidays do not count here. |
| On-site day of a single-day schedule | Its date in the reference week must be today or later. Otherwise `Generate` is disabled and a message asks for another day or a later week; neither is changed for the user. Either can be chosen first. |
| Start of a vacation | Today or later, and a working day as in RF-17. |

- It is the same with the mouse and the keyboard, in both views, and in the adjacent dates of Monthly. On Wednesday, the present week is chosen from Wednesday to Saturday; on Saturday, the first one is the next. On Friday, January 1, 2027, the week of December 27, 2026 can be chosen through January 1 or 2.
- A date that cannot be chosen has no hover, and choosing it changes nothing and says why. The keyboard starts on the first date or week that can be chosen and does not go before it. The outline and the hover of a week cover only its dates from today on.

- What counts is the date the user acted on and the day it is then, not the day the calendar was drawn: just after midnight, a click on yesterday, or `Enter` on it in Annual, selects nothing, although its week can still be chosen through today. The arrow keys of Monthly act on a whole week, so there `Enter` still selects the present one. If the clock went back, a date still drawn as past can be chosen.

**Periods.** The first one is the current month in Monthly and the current year in Annual. There the previous arrow is disabled, and its tooltip says why; the wheel does nothing. Going back to the current year in Annual moves the cursor from a month that is over to the current one. Annual keeps the twelve months of the current year, but the names of those that are over do not open them. The next arrow is disabled at the last period that can be shown.

**What the dates show.**

| Date | Shown |
| --- | --- |
| Past | Its number, dimmed, on a neutral background, and `Past date, unavailable for planning` in its description. No work mode, holiday, vacation, or selection. |
| From today on, before the reference | A neutral date, `Work cycle has not started`, with its holidays and vacation. |
| In the coverage, Monday to Friday | The work mode of the cycle, with its phase: a cycle that began long ago is neither moved nor restarted. |
| Saturday and Sunday | As before. |

For example, as of June 15, 2027, a 3×1 cycle with its reference on July 4 shows no work mode until July 5; July 5 to 9 are on-site, July 12 to 30 remote, and August 2 to 6 on-site. A cycle that starts later and replaces the active one leaves the days before it without a work mode, once it is saved: there is one cycle, not a sequence of them.

**Saved cycles.** A valid reference in the past is restored as it is, whatever its age, and nothing is rewritten. `Generate` accepts it again if nothing else changed, and so it does with the last hybrid cycle (RF-18). A candidate that differs in anything from both needs a reference that can be chosen today.

**Vacations.**

- A saved vacation that has started keeps its start, count, last day, and return; it is a `Vacation in progress` until the day of return, and only its remaining dates are marked and exported. From the day of return on it is a `Saved vacation completed`, without marks or exports, and stays in the file until it is replaced or deleted.
- `Save plan` accepts only starts from today on. A simulation whose start passes is kept with the reason, and is neither saved nor exported; it does not become a vacation in progress.
- On-site and remote days are given only if every vacation day is in the coverage. Otherwise both are `Unavailable`, with the reason in the tooltip, never zero or a part. The dates and the other measures are given all the same.

**Best dates.** The suggested range starts no earlier than today, and a range that does is refused. For `On-site days avoided`, starts whose on-site days are not known are left out; if none is left, the message suggests another range or measure. For the other measures they are listed, and in a tie they go after any known count, zero included. `Use this start` checks the date again.

**Exports.** The day an export begins is captured with the rest of its snapshot, before the first dialog, and decides everything in it; the writers never read the clock for that (`DTSTAMP` is still the moment of writing).

- A period that is over is refused. An export is available only if something of the period from that day on can be exported: a workday in the coverage, a holiday or company day off, or a day of the vacation.
- PDF keeps the whole month or year. Past dates and dates before the cycle are neutral, and are in the legend if there are any. If the period has a cycle but no workday, a line says so. The line of the vacation has its original dates.
- iCalendar has no event before that day, and no workday before the cycle. The kinds of event available are those of the period chosen in the options, which change with it; a kind wanted for one period is selected again when it is available.

**Change of day.** The date is checked every minute while the window exists, when it gets the focus, and before each choice, navigation, `Generate`, `Save plan`, search, and export. A new date moves today, the first period, and the coverage. The active cycle, the saved plan, valid pending choices, a later period, the mode, the view, the theme, and the language stay. A pending choice that is no longer valid stays shown, with the reason, and is not replaced. Nothing is written. What was accepted before the change of day is finished.

**Out of scope:** a history of work or of earlier cycles, several saved plans, the days left of a vacation, and hiding past days from the list of non-working days or from the import.

### RF-26. Work schedule statistics

Requirement added after RF-25 at the user's explicit request, for version 0.4.0. `Work Schedule` shows how the working days of the period shown are shared out between on-site and remote work. It tells what is planned from today on, not what was worked.

**Period.** In Monthly, from the first to the last day of the month shown, without the dates of other months in its rows. In Annual, from January 1 to December 31 of the year shown, calculated as one period. There is no other range to choose.

**Planned working days.** A date of the period counts if all of these are true:

- the active hybrid cycle gives it a work mode as in RF-25: Monday to Friday, from the later of today and the reference on;
- it is a working day: neither a public holiday nor a company day off, and a date that is both is left out once;
- no day of the **saved** vacation is spent on it, also while it is in progress. A simulation, a restored plan that is not saved, and a vacation that is not valid or is completed change nothing.

**Values.**

| Line | Value |
| --- | --- |
| `On-site days` | Dates that count and are on-site. |
| `Remote days` | Dates that count and are remote. |
| `On-site weeks` | Weeks, Sunday to Saturday, with at least one on-site date that counts. They may have remote ones too. |
| `Remote weeks` | Weeks with remote dates that count and no on-site one. |
| `Total working days` | On-site days plus remote days. |

A week is classified by its dates in the period only, and a week without any is neither. One that is in two months counts in each, by its dates there, and once in the year. The weeks of the twelve months can therefore add up to more than those of the year; the days do not. With one on-site day every four weeks, its week is on-site although it has four remote days.

**Distribution.** A bar with the colors of the calendar, in proportion to the days, and below it both percentages, with at most one decimal, in the format of the language shown. The remote one is what the rounded on-site one leaves up to 100%. A work mode without days has no part of the bar.

**Without values.** Without an active hybrid cycle, also while one is being set up from 100% on-site or remote, the panel says `No active cycle` and shows no values. With a cycle but no date that counts, the five lines are 0 and `No planned working days in this period` takes the place of the distribution.

**Examples**, with a 3×1 cycle whose reference is January 31, 2027, in February 2027, as on-site days, remote days, on-site weeks, remote weeks, and total:

| Case | Values |
| --- | --- |
| As of January 31 | 5, 15, 1, 3, 20 |
| As of February 3 | 3, 15, 1, 3, 18 |
| Holiday on the 1st, company day off on the 2nd, and a saved vacation of 2 days from the 3rd | 1, 15, 1, 3, 16 |
| Saved vacation of 5 days from the 1st | 0, 15, 0, 3, 15 |
| Reference on March 7 instead | 0, 0, 0, 0, 0 |
| One on-site day, Wednesday, instead | 1, 19, 1, 3, 20 |
| One on-site day, Wednesday, with the 3rd as a company day off | 0, 19, 0, 4, 19 |

**Changes.** The values follow the period shown, the applied schedule, the registered days and the vacation once saved, and the current date. Pending settings, a save in progress, and a save that fails change nothing. Nothing is saved, and the planner keeps its own summary, which takes the place of the statistics in `Vacation Planner`.

**Place.** Beside the calendar, or below the legend in a narrow window, as the summary of the planner (RF-24). Its size does not depend on the values. It has no control to reach with the keyboard; the title and the lines explain in their tooltips and accessible descriptions what counts.

**Out of scope:** statistics in the exports or in `Vacation Planner`, days already worked, hours, averages, other ranges, and saving any of it.

## 5. Business rules and algorithm

### 5.1. Principles

1. Each week starts on Sunday and ends on Saturday. The five days from Monday through Friday are working days.
2. The reference is the Sunday of the selected row, the first week of the on-site block.
3. The calculation repeats the cycle without interruption backward and forward in time; its duration is the sum of both blocks. The application uses its result only from today and the reference on (RF-25), through `PlanningHorizon`.
4. It is not affected by holidays, vacations (RF-17), company days off (RF-22), month or year transitions, or leap years.
5. Do not generate or store a history of dates. The domain can classify any day by its week, but the UI does not paint work-mode colors on weekends.

Changing from 3×1 to 2×2, or between schedule types, replaces the global pattern; no configuration history is retained and actual historical changes are not reproduced.

### 5.2. Algorithm

Use `LocalDate`, `DayOfWeek`, `TemporalAdjusters`, `ChronoUnit.WEEKS`, and `Math.floorMod`.

```java
LocalDate weekStart = date.with(
    TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)
);

long weeks = ChronoUnit.WEEKS.between(referenceWeekStart, weekStart);
long cycleLength = (long) onSiteWeeks + remoteWeeks;
long position = Math.floorMod(weeks, cycleLength);

return position < onSiteWeeks
        ? WorkMode.ON_SITE
        : WorkMode.REMOTE;
```

Validate the reference before calculating. `Math.floorMod` is mandatory for weeks before the reference; do not replace it with `%`. Calculation must have constant cost with respect to the distance from the reference. The start date of each row and domain classification must use exactly the same Sunday convention.

For a single-day schedule (RF-11), with `onSiteDay` from Monday to Friday:

```java
long weeks = ChronoUnit.WEEKS.between(referenceWeekStart, weekStart);
boolean recurrenceWeek = Math.floorMod(weeks, 4L) == 0;

return recurrenceWeek && date.getDayOfWeek() == onSiteDay
        ? WorkMode.ON_SITE
        : WorkMode.REMOTE;
```

The domain returns `REMOTE` for weekends of a single-day schedule; as with the weekly cycle, the UI shows weekends neutral. Calendar month numbers are never used, the calculation does not iterate from the reference, and no calculated date is persisted.

### 5.3. Example: 3×1 pattern

Illustrative reference: Sunday, December 13, 2026, whose workweek begins on Monday, December 14, 2026.

| Sunday of the row | Offset | Position | Monday-to-Friday work mode |
| --- | ---: | ---: | --- |
| 15/11/2026 | -4 | 0 | On-site |
| 22/11/2026 | -3 | 1 | Remote |
| 29/11/2026 | -2 | 2 | Remote |
| 06/12/2026 | -1 | 3 | Remote |
| 13/12/2026 | 0 | 0 | On-site |
| 20/12/2026 | 1 | 1 | Remote |
| 27/12/2026 | 2 | 2 | Remote |
| 03/01/2027 | 3 | 3 | Remote |
| 10/01/2027 | 4 | 0 | On-site |
| 17/01/2027 | 5 | 1 | Remote |

The row from December 27, 2026 to January 2, 2027 retains the same mode in both months; Sunday and Saturday appear neutral.

### 5.4. Example: 2×2 pattern

Same illustrative reference; selecting a single row starts two consecutive on-site weeks.

| Sunday of the row | Monday-to-Friday work mode |
| --- | --- |
| 29/11/2026 | Remote |
| 06/12/2026 | Remote |
| 13/12/2026 | On-site |
| 20/12/2026 | On-site |
| 27/12/2026 | Remote |
| 03/01/2027 | Remote |
| 10/01/2027 | On-site |
| 17/01/2027 | On-site |

### 5.5. Example: one on-site day every four weeks

Illustrative reference: the week of Sunday, November 29, 2026, with Wednesday as the on-site day.

| Sunday of the row | Mon | Tue | Wed | Thu | Fri |
| --- | --- | --- | --- | --- | --- |
| 29/11/2026 | Remote | Remote | On-site (Dec 2) | Remote | Remote |
| 06/12/2026 | Remote | Remote | Remote | Remote | Remote |
| 13/12/2026 | Remote | Remote | Remote | Remote | Remote |
| 20/12/2026 | Remote | Remote | Remote | Remote | Remote |
| 27/12/2026 | Remote | Remote | On-site (Dec 30) | Remote | Remote |

The next on-site dates are 2027-01-27 and 2027-02-24; the preceding one is 2026-11-04. December 2026 contains two on-site dates by design. Each 28-day cycle has exactly 1 on-site and 19 remote working days. Any other working weekday follows the same rule; for example, Thursday from the week of Sunday 2024-02-25 is on-site on the leap day 2024-02-29 and again on 2024-03-28.

## 6. User interface design

### 6.1. Layout sketch

```text
+-----------------------------------------------------------------------+
| Hybrid Work Calendar                                                  |
| Schedule type [Weekly cycle v]  Remote weeks [3]  On-site weeks [1]   |
| First on-site week: Jan 10 – Jan 16, 2027        [Reset] [Generate]   |
+-----------------------------------------------------------------------+
| [<]                       January 2027                    [>] [Today] |
+---------+---------+---------+---------+---------+---------+-----------+
|   Sun   |   Mon   |   Tue   |   Wed   |   Thu   |   Fri   |    Sat    |
+---------+---------+---------+---------+---------+---------+-----------+
|  (27)   |   28    |   29    |   30    |   31    |    1    |    (2)    |
|   (3)   |    4    |    5    |    6    |    7    |    8    |    (9)    |
|  (10)   |   11    |   12    |   13    |   14    |   15    |   (16)    | <- selected row
|  (17)   |   18    |   19    |   20    |   21    |   22    |   (23)    |
|  (24)   |   25    |   26    |   27    |   28    |   29    |   (30)    |
|  (31)   |    1    |    2    |    3    |    4    |    5    |    (6)    |
+---------+---------+---------+---------+---------+---------+-----------+
| Remote [green]  On-site [orange]  Non-working days [gray]             |
| Active: 3 remote + 1 on-site                                           |
+-----------------------------------------------------------------------+
```

Annual view (RF-12), with the same settings, status, and legend:

```text
+-----------------------------------------------------------------------+
| [Monthly][Annual]          [<]   2027   [>]                   [Today] |
+-----------------------------------------------------------------------+
| January >          February >         March >          April >        |
| Su Mo Tu We Th Fr Sa   ...                                            |
| ...                                                                   |
| May >              June >             July >           August >       |
| September >        October >          November >       December >     |
+-----------------------------------------------------------------------+
| Remote [green]  On-site [orange]  Non-working days [gray]  Today      |
+-----------------------------------------------------------------------+
```

These are conceptual sketches, not screenshots or exact layout contracts. With `One on-site day every 4 weeks`, `On-site day [Wednesday v]` replaces the two week counts and the row caption reads `Reference week`. The current UI has a native title bar, View → Appearance menu, wrapping input fields, an active-cycle summary above the action buttons, a status area below the fields, a month toolbar, and a footer legend. Parentheses indicate non-working days in this sketch, not a mandatory format. The selected row has a persistent highlight; another row may have a hover highlight. The grid expands in both dimensions.

### 6.2. Components and layouts

| Element | Component or strategy |
| --- | --- |
| Main window | `JFrame` whose content, laid out by `MainLayout`, is in a `FittingScrollPane` (RF-24). |
| Configuration area | `JPanel` using `StackLayout` and `ActionRowLayout` for the fields and the actions (RF-24); the schedule type and on-site day are standard non-editable `JComboBox` controls, and the fields of the other type are hidden. |
| Navigation | `JPanel` with `ToolbarLayout` (RF-24), the `Monthly` / `Annual` toggle buttons (`ButtonGroup`), arrow buttons, month or year label, and `Today`. |
| Central area | `CardLayout` switching between `CalendarPanel` and `AnnualCalendarPanel`. |
| Annual view | `AnnualCalendarPanel`: a `JScrollPane` (vertical only) whose `Scrollable` view lays out twelve `CompactMonthPanel`s in up to four columns; each has a borderless heading `JButton`, a `GridLayout(1, 7)` of weekday headings, and a `GridLayout(6, 7)` of `CompactDayCell` labels. |
| Day headers | Separate panel with `GridLayout(1, 7)`. |
| Date grid | `JPanel` with `GridLayout(6, 7, 4, 4)`. |
| Individual cell | `DayCell` (`JPanel`) with separate day and work-mode labels, on two lines or on one (RF-24), border, and background according to work mode. |
| Legend and status | Footer with labels and color swatches; status text area below configuration fields. |
| Statistics | `WorkScheduleStatisticsPanel`, in the same side area as the summary of the planner; one of them is shown at a time (RF-26). |
| Validation | Status area for input and persistence messages; dialogs for appearance installation failures. |

Use layout managers rather than absolute positioning. As a proposal, start with a preferred size of approximately 1000×720 pixels and a minimum that prevents controls from being hidden; exact sizes can be adjusted during visual testing. The implementation uses 1000×760 as the initial size and 1000×560 as the minimum, scaled by FlatLaf and constrained to the screen; as of RF-09, the minimum includes the menu bar height (1000×585 at 100%) so that the calendar retains space for its six weeks. The minimum width was 720 until RF-11: it grew so that the schedule type selector, the week counts or on-site day, and the selected week stay on one row next to the actions; wrapping them onto a second row would leave the six weeks too little height. The width leaves room for the longest active summary (`Active: Wednesday every 4 weeks`) next to the weekly fields, also with wider desktop fonts such as DejaVu Sans, the default on many Linux systems and on the CI runner, which need about 980 pixels where Noto Sans needs about 925. Narrower content (larger fonts or a constrained screen) still wraps without overlapping.

RF-24 supersedes those sizes. The initial size is 1100×800: the settings and the toolbar are on one row each in both languages, also with DejaVu Sans, and the annual view shows the whole year. The minimum is 800×600 plus the menu bar: the settings and the toolbar take two rows each, the summary of the planner is still beside a calendar that shows the day number, the work mode, and the marks of each date, and nothing scrolls. It is smaller than before because nothing depends on it any more: the layouts adapt to any size, and the content scrolls below what they need. A wider minimum would not have helped on a small screen, where the window cannot have it.

### 6.3. Calendar date generation

Maintain the visible month using `YearMonth`. For each rendering:

```java
LocalDate firstOfMonth = visibleMonth.atDay(1);
LocalDate firstVisibleDay = firstOfMonth.with(
    TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)
);

for (int index = 0; index < 42; index++) {
    LocalDate date = firstVisibleDay.plusDays(index);
    // Create or update the cell for this date.
}
```

The cell must determine whether it belongs to the visible month by comparing `YearMonth.from(date)` with `visibleMonth`. Identify each row by its Sunday (`firstVisibleDay.plusWeeks(index / 7)`). For working days, if a cycle is active, consult `WorkSchedule` for each date (of either schedule type); for weekends, apply the neutral style. Keep row listeners active on child labels as well. When rebuilding components, call `revalidate()` and `repaint()` as appropriate.

## 7. Technical architecture

### 7.1. Technologies and initial decisions

- Java 25 LTS as the compilation target and minimum runtime version; JDK 25 or newer for builds, with JDK 25 used by CI.
- Java Swing and AWT (`java.desktop`) for the UI.
- `java.time` API for dates and calendar calculations.
- Maven 3.9.0 or newer with standard structure, JAR packaging, and `maven.compiler.release=25`.
- Public repository under the MIT license; retain `LICENSE` and include its metadata in the POM.
- JUnit Jupiter as a test-only dependency (JUnit BOM 6.1.3); Maven Surefire runs the Java tests headlessly.
- FlatLaf (`com.formdev:flatlaf`, version 3.8, Apache 2.0) for the FlatLaf Light and FlatLaf Dark themes (RF-09), by the user's explicit decision after the MVP.
- Apache PDFBox (`org.apache.pdfbox:pdfbox`, version 3.0.8, Apache 2.0) for PDF export (RF-13), with the dependencies it requires at runtime: `pdfbox-io` and `fontbox` 3.0.8 and `commons-logging` 1.4.0, all Apache 2.0. Authorized by the user for RF-13 only.
- Both are included in a self-contained executable JAR using Maven Shade, with their license and notice files. Do not introduce other external runtime dependencies.
- Build information for `Help → About` (RF-14) comes from Maven resource filtering of one properties file, with the existing `maven-resources-plugin`; no plugin is added.
- Interface texts (RF-16) use `ResourceBundle`, `Locale`, and `MessageFormat` from the Java standard library, in two UTF-8 bundles that are not filtered; no library or translation service.
- No Spring, Quarkus, ORM, external dependency injection, or distributed architecture.
- A small monolithic desktop application, modularized by packages.

First review the POM and existing repository structure.

### 7.2. Current repository organization

```text
hybrid-work-calendar/
├── AGENTS.md
├── SPECIFICATION.md
├── README.md
├── CHANGELOG.md
├── LICENSE
├── pom.xml
├── .gitignore
├── .mvn/
│   ├── jvm.config
│   └── maven.config
├── .github/
│   ├── dependabot.yml
│   └── workflows/
│       ├── ci.yml
│       └── release.yml
├── packaging/
│   ├── linux/
│   │   ├── build-app-image.sh
│   │   ├── build-deb.sh
│   │   ├── common.sh
│   │   └── hybrid-work-calendar.desktop.template
│   └── release/
│       ├── build-release-assets.sh
│       ├── verify-release-assets.sh
│       ├── validate-release-version.sh
│       ├── project-version.sh
│       ├── release-notes.sh
│       └── test-release-notes.sh
└── src/
    ├── main/
    │   ├── resources/
    │   │   ├── META-INF/
    │   │   │   ├── NOTICE
    │   │   │   └── licenses/{pdfbox,pdfbox-io,fontbox,commons-logging}/{LICENSE,NOTICE}.txt
    │   │   └── com/github/lrsegura/hybridworkcalendar/
    │   │       ├── info/
    │   │       │   └── application-info.properties   (completed by Maven resource filtering)
    │   │       ├── i18n/
    │   │       │   ├── messages.properties           (English, the base bundle)
    │   │       │   └── messages_es.properties        (Spanish)
    │   │       └── ui/
    │   │           ├── icons/
    │   │           │   ├── app-icon.svg
    │   │           │   ├── app-icon-16.svg
    │   │           │   └── app-icon-{16,32,48,64,128,256,512}.png
    │   │           └── theme/
    │   │               ├── FlatLaf.properties
    │   │               ├── FlatLightLaf.properties
    │   │               └── FlatDarkLaf.properties
    │   └── java/
    │       └── com/github/lrsegura/hybridworkcalendar/
    │           ├── Main.java
    │           ├── domain/
    │           │   ├── ScheduleType.java
    │           │   ├── WorkMode.java
    │           │   ├── WorkSchedule.java
    │           │   ├── WorkScheduleStatistics.java        (RF-26)
    │           │   ├── CalendarMonth.java
    │           │   ├── PlanningHorizon.java               (RF-25)
    │           │   ├── {Holiday,HolidayCalendar,PlannerDates}.java     (RF-17, with the files below)
    │           │   ├── {RegisteredDay,DayCategory,CompanyDayOff}.java  (RF-22)
    │           │   ├── {VacationRequest,VacationCalculator,VacationOutcome,VacationResult}.java
    │           │   ├── {VacationSearch,VacationObjective}.java
    │           │   └── CalendarOverlay.java
    │           ├── i18n/
    │           │   ├── ApplicationLanguage.java
    │           │   ├── Messages.java
    │           │   ├── Localizable.java
    │           │   ├── LocalizedMessage.java
    │           │   ├── LocalizedValue.java
    │           │   ├── LocalizedReason.java
    │           │   ├── LocalizedIOException.java
    │           │   ├── LocalizedIllegalArgumentException.java
    │           │   └── FileProblems.java
    │           ├── config/
    │           │   ├── ApplicationConfigStore.java
    │           │   ├── ConfigLoadResult.java
    │           │   ├── {SavedPreferences,StoredHybrid}.java
    │           │   └── ThemePreference.java
    │           ├── info/
    │           │   ├── ApplicationInfo.java
    │           │   ├── SystemInformation.java
    │           │   ├── DiagnosticReport.java
    │           │   └── BundledLibrary.java
    │           ├── export/
    │           │   ├── CalendarExportRequest.java
    │           │   ├── ExportScope.java
    │           │   ├── ExportOrigin.java                 (RF-23)
    │           │   ├── WorkdayFilter.java
    │           │   ├── EventCategory.java
    │           │   ├── ICalendarExportRequest.java
    │           │   ├── ICalendarExporter.java
    │           │   ├── ICalendarContentWriter.java
    │           │   ├── PdfCalendarExporter.java
    │           │   ├── ExportFiles.java
    │           │   ├── PrintedMonth.java
    │           │   ├── ScheduleDescription.java
    │           │   ├── CalendarPages.java
    │           │   ├── PdfCanvas.java
    │           │   ├── PdfStyle.java
    │           │   └── BundledFontMapper.java
    │           ├── imports/                              (RF-21)
    │           │   ├── CalendarImporter.java
    │           │   ├── {ImportSource,ImportAnalysis,ImportedName,SkipReason}.java
    │           │   ├── {ICalendarDocument,ContentLine,ICalendarDates}.java
    │           │   └── {YearlyRule,WorkBudget}.java
    │           └── ui/
    │               ├── Appearance.java
    │               ├── ApplicationTheme.java
    │               ├── ApplicationIcons.java
    │               ├── MainFrame.java
    │               ├── MainMenuBar.java
    │               ├── MainPanel.java
    │               ├── CalendarPanel.java
    │               ├── DayCell.java
    │               ├── CalendarView.java
    │               ├── AnnualCalendarPanel.java
    │               ├── CompactMonthPanel.java
    │               ├── CompactDayCell.java
    │               ├── PdfExportAction.java
    │               ├── ICalendarExportAction.java
    │               ├── ICalendarOptionsPanel.java
    │               ├── ICalendarExportDialogs.java
    │               ├── ExportGuard.java
    │               ├── ExportFileDialogs.java
    │               ├── ExportDestinations.java
    │               ├── FileChooserExportDialogs.java
    │               ├── ExportCompletion.java             (RF-23, with the files below)
    │               ├── ExportConfirmations.java
    │               ├── {ExportCompletionPanel,ExportCompletionDialog}.java
    │               ├── {ExportedFileLauncher,DesktopService,FileRevealer,LinuxFileManager}.java
    │               ├── WindowPlacement.java
    │               ├── {Reflow,StackLayout,ActionRowLayout,ToolbarLayout,MainLayout}.java (RF-24)
    │               ├── {FittingScrollPane,Reveal,WrappingLabel,AdaptiveContent,MessageBox}.java (RF-24)
    │               ├── AboutPanel.java
    │               ├── AboutDialog.java
    │               ├── CalendarStyle.java
    │               ├── ChevronIcon.java
    │               ├── IndicatorIcon.java
    │               ├── WeekRangeFormat.java
    │               ├── SwatchIcon.java
    │               ├── PlanningMode.java                 (RF-17, with the files below)
    │               ├── PlannerState.java
    │               ├── CalendarPlan.java
    │               ├── PlanMarks.java
    │               ├── VacationPlanner.java
    │               ├── {VacationDaysFormatter,LegendLayout}.java
    │               ├── VacationSummaryPanel.java
    │               ├── VacationSearchPanel.java
    │               ├── HolidayManagerPanel.java
    │               ├── DateField.java
    │               ├── {PlannerDialogs,SwingPlannerDialogs}.java
    │               ├── {ImportPreview,ImportPanel}.java  (RF-21)
    │               ├── WheelNavigation.java
    │               └── WrapLayout.java
    └── test/
        └── java/
            └── com/github/lrsegura/hybridworkcalendar/
                ├── ThirdPartyLicensesTest.java
                ├── MainStartupLanguageTest.java
                ├── i18n/
                │   └── MessagesTest.java
                ├── domain/
                │   ├── WorkScheduleTest.java
                │   ├── HolidayCalendarTest.java
                │   ├── VacationCalculatorTest.java
                │   ├── VacationSearchTest.java
                │   ├── WorkScheduleStatisticsTest.java
                │   └── CalendarMonthTest.java
                ├── config/
                │   ├── ApplicationConfigStoreTest.java
                │   ├── ApplicationConfigStoreLanguageTest.java
                │   └── ApplicationConfigStorePlannerTest.java
                ├── imports/
                │   ├── CalendarImporterTest.java         (fixture in src/test/resources)
                │   └── ImportedNameTest.java
                ├── info/
                │   ├── ApplicationInfoTest.java
                │   └── DiagnosticReportTest.java
                ├── export/
                │   ├── CalendarExportRequestTest.java
                │   ├── ExportFileNameTest.java
                │   ├── PrintedMonthTest.java
                │   ├── ExportFilesTest.java
                │   ├── PdfCalendarExporterTest.java
                │   ├── PdfWords.java
                │   ├── ICalendarExportRequestTest.java
                │   ├── ICalendarContentWriterTest.java
                │   ├── ICalendarExporterTest.java
                │   ├── ICalendarReader.java
                │   ├── LocalizedExportTest.java
                │   └── PlannerExportTest.java
                └── ui/
                    ├── AboutPanelTest.java
                    ├── AnnualCalendarPanelTest.java
                    ├── AnnualWeekSelectionTest.java
                    ├── AppearancePreferenceTest.java
                    ├── AppearanceTest.java
                    ├── ApplicationIconsTest.java
                    ├── CalendarPanelTest.java
                    ├── CalendarPanelInteractionTest.java
                    ├── FlatLafExtension.java
                    ├── MainPanelTest.java
                    ├── MainPanelExportTest.java
                    ├── ManualExecutor.java
                    ├── MainPanelLayoutTest.java
                    ├── MainMenuBarTest.java
                    ├── MainPanelPersistenceTest.java
                    ├── PdfExportActionTest.java
                    ├── {ExportCompletionTest,ExportCompletionPanelTest,ExportCompletionLayoutTest}.java
                    ├── ExportedFileLauncherTest.java
                    ├── FakeDesktop.java
                    ├── {FileSelectionTest,FakeProcess}.java
                    ├── ICalendarExportActionTest.java
                    ├── ICalendarOptionsPanelTest.java
                    ├── LanguageSwitchTest.java
                    ├── LocalizedDialogsTest.java
                    ├── MainPanelICalendarExportTest.java
                    ├── ScriptedICalendarDialogs.java
                    ├── ScriptedExportDialogs.java
                    ├── SwingTestSupport.java
                    ├── ThemeContrastTest.java
                    ├── ThemeSwitchTest.java
                    ├── HolidayManagerPanelTest.java
                    ├── {ImportPreviewTest,ImportPanelTest}.java
                    ├── LegendLayoutTest.java
                    ├── PlannerExportActionTest.java
                    ├── ScriptedPlannerDialogs.java
                    ├── VacationPlannerTest.java
                    ├── VacationSearchPanelTest.java
                    ├── WeekRangeFormatTest.java
                    ├── WheelNavigationTest.java
                    ├── WorkScheduleStatisticsPanelTest.java
                    └── WrapLayoutTest.java
```

Classes in `ui` other than `Appearance`, `MainFrame`, `MainPanel`, and `CalendarPanel` are presentation helpers and are declared with package visibility. In `export`, only `CalendarExportRequest`, `ExportScope`, `PdfCalendarExporter`, `ExportFiles`, and, for RF-15, `WorkdayFilter`, `ICalendarExportRequest`, and `ICalendarExporter` are public; the page layout classes and `ICalendarContentWriter` are package-private. `export` depends on `domain`, `i18n`, and PDFBox, never on Swing, `ui`, or `config`, and only `export` uses PDFBox; the iCalendar export uses the Java standard library only. `info` (RF-14) holds the build and runtime information of `Help → About`; its classes are public, immutable, and independent of Swing, the domain, and the configuration. `i18n` (RF-16) holds the languages, the bundles' lookup and formatting, and the messages that are rendered when shown; it depends only on the JDK, and `config`, `export`, and `ui` use it.

`Appearance` registers resources from `ui/theme` as a source of FlatLaf defaults and installs the saved theme on the EDT before creating the window, falling back to Light if needed; it is the only class that installs a look and feel. `FlatLaf.properties` contains radii, sizes, typography, and style classes shared by all themes; `FlatLightLaf.properties` and `FlatDarkLaf.properties` define the same `HybridWorkCalendar.*` keys with each theme's colors. `ApplicationTheme` enumerates the themes. `CalendarStyle` retains only the keys, reads values through `UIManager` when needed, and does not store colors in static fields. These resources are independent of the user's configuration file.

Runtime theme switching: `Appearance.changeTheme` ignores the active theme; installs and validates the requested theme; updates delegates in all windows using `FlatLaf.updateUI()`; and performs an application presentation refresh (`MainPanel.refreshTheme()`, which refreshes cells, day names, the legend, icons, the cycle indicator, the status message according to severity, and font-measured sizes). The refresh does not call `showMonth()`, execute actions, read or write files, or change window size. If installation fails, reinstall the previous theme and refresh with it. Colors and margins set by the application are not `UIResource` objects because Swing replaces such values when updating delegates.

Application icon: `app-icon.svg` is the primary vector source (256-unit grid) and `app-icon-16.svg` is its simplified version for 16 × 16 pixels. PNGs from 16 to 512 pixels are generated from these sources using librsvg (`rsvg-convert`) and included in the repository and JAR; SVG is not rendered, and only the About dialog (RF-14) draws a PNG at another size, from the nearest larger one. `ApplicationIcons` loads them from the classpath with `ImageIO`, and `MainFrame` passes them to `Window#setIconImages` before becoming visible so the operating system can choose the size. A missing or unreadable file is logged as a warning and skipped; if none is available, the platform's default icon is retained. The icon is the same in both themes, and switching themes neither modifies nor reloads it.

`com.github.lrsegura.hybridworkcalendar` is the current Java package namespace; Maven coordinates are `com.github.lrsegura:hybrid-work-calendar`. Preserve the namespace. Do not use default packages in a new implementation.

### 7.3. Class responsibilities

| Class | Responsibility |
| --- | --- |
| `Main` | Entry point; read configuration and the build information (`ApplicationInfo`) off the EDT and, on the EDT, install the saved theme and create the window. |
| `WorkMode` | Enum with `REMOTE` and `ON_SITE`. |
| `ScheduleType` | Enum with `WEEKLY`, `SINGLE_DAY_EVERY_FOUR_WEEKS`, `FULLY_ON_SITE`, and `FULLY_REMOTE`, and whether each is hybrid (RF-18); its names are persisted (RF-08). |
| `WorkSchedule` | Immutable model of the active configuration of any type, invariant validation, work-mode calculation by date, and `hybridCycleOf`, the cycle to show or export, if any (RF-18). Does not depend on Swing. |
| `PlanningHorizon` | The current date as an immutable value, and all rules that depend on it (RF-25): past dates, periods, new references, phases of a date, and the work mode of a date in the coverage. No clock, no Swing. |
| `WorkScheduleStatistics` | The planned working days and weeks of a month or a year by work mode (RF-26), as an immutable value, and their only calculation; empty without a hybrid cycle. |
| `CalendarMonth` | Dates of the visible month: 42 consecutive dates, rows identified by their Sunday, days of the month and adjacent days. Does not depend on Swing or know about work modes. |
| `Appearance` | Installation of the saved theme at startup (with `Light` as a fallback) and runtime theme switching with validation and recovery; registers resources from `ui/theme`. Does not read or write files. |
| `ApplicationTheme` | Enum with `LIGHT` and `DARK`, their display name, FlatLaf look and feel, and `ThemePreference`. |
| `ApplicationIcons` | Loads the application icon from PNGs in `ui/icons` in all sizes, skipping missing or unreadable files with a warning. Does not generate or transform images. |
| `MainFrame` | Main window (title, icon, size, closing behavior, and menu bar); contains `MainPanel`, connects the menu to `Appearance` and theme saving, and opens one `AboutDialog` at a time with the build information. |
| `MainMenuBar` | `File → Export to PDF...` and `Export to iCalendar...` (RF-15), `View → Appearance → Light/Dark` (synchronized with the installed theme), and `Help → About` (always enabled, runs the handler it is given). |
| `AboutDialog` | `Help → About` (RF-14): application-modal dialog owned by the main window, sized to its content within the usable screen, centered, closed by `Close`, Escape, or the window control; uses `Desktop` and the system clipboard through `AboutPanel`'s production adapters. |
| `AboutPanel` | Content of the About dialog, testable headless: identity, `GitHub` and `Report an issue`, the collapsed `System information` (with `Copy information`) and `Third-party licenses` sections, messages, and `Close`. The browser opener, its executor, and the clipboard are injected; nothing happens without a click. |
| `ApplicationInfo` | Immutable build information from the Maven-filtered `application-info.properties`: name, exact version, development indicator, project and issue addresses, FlatLaf version; validates every value and falls back to `Unknown` or the established name and address. In `info`, without Swing. |
| `SystemInformation`, `DiagnosticReport` | Runtime facts (Java version, operating system, architecture) and the labeled entries shown and copied as plain text by the About dialog; nothing personal. In `info`. |
| `BundledLibrary` | The third-party libraries distributed in the JAR, with their license and license files, as the About dialog summarizes them; `ThirdPartyLicensesTest` checks the list against the dependencies. In `info`. |
| `MainPanel` | Window content: controls (shown according to the schedule type), input validation, construction of the candidate schedule, coordination of pending, active, and persisted states (cycle and theme), the view selector, and navigation with a single cursor for both views. Separated from `MainFrame` so this coordination can be tested without a graphical environment. |
| `CalendarPanel` | Display 42 cells, manage row hover and selection, and notify the chosen reference without duplicating the work-cycle algorithm. |
| `CalendarView` | Enum with `MONTHLY` and `ANNUAL`: the calendar shown in the central area, for the session only (RF-12). |
| `AnnualCalendarPanel` | Annual overview: shows the twelve months of a year for a given current date and active schedule, lays them out and scrolls them, and reports the month the user opens and the week (RF-19) or vacation start the user chooses. Reads and writes no file and keeps no schedule of its own. |
| `CompactMonthPanel` | One miniature month: heading button, weekday headings, and 42 slots from `CalendarMonth`; adjacent-month slots are placeholders. Work modes come from `WorkSchedule`. |
| `CompactDayCell` | One compact slot: day number on the work-mode color with today's outline, description as tooltip and accessible name, or an empty placeholder. Not focusable. |
| `PdfExportAction` | `Export to PDF...` action (RF-13): enabled with an active schedule and no export of either format in progress; captures the request, runs the save dialog loop, queues one export on the shared executor, and reports the outcome on the EDT. Dialogs and the exporter are injected. |
| `ICalendarExportAction` | `Export to iCalendar...` action (RF-15): same eligibility; captures a `Snapshot` (active schedule, cursor, view) before any dialog, loops on the options until a period with matching workdays is chosen, runs the save dialog loop, queues one export on the shared executor, and reports the outcome on the EDT. Dialogs and the exporter are injected. |
| `ICalendarOptionsPanel` / `ICalendarExportDialogs` | The options content (period and workday radio groups, suggested file name, `Export...`, `Cancel`, Escape), testable headless, and its application-modal dialog, with the iCalendar file dialogs and the no-match message. |
| `ExportGuard` | The export in progress shared by both formats: acquired when an action starts, released when it is cancelled or its file is written; tells both actions to update their enabled state. |
| `ExportFileDialogs` / `ExportDestinations` | The file dialogs every export uses, and the shared save dialog loop (extension, folder, and replacement checks), cleanup note, and menu shortcut key. |
| `ExportCompletion` | A published export: its file, the note about a temporary file, and the status message (RF-23). Both actions give it to their success handler; a failure is another handler. |
| `ExportConfirmations` | Shows one confirmation for each completion, one at a time, once no other dialog of the window is open, and none after it closes (RF-23). |
| `ExportCompletionPanel` / `ExportCompletionDialog` | The content of the confirmation, testable headless, and its application-modal dialog, with the thread of the requests to the desktop (RF-23). |
| `ExportedFileLauncher` / `DesktopService` | Open file, Show in folder, and Open folder with their checks, fallback, and outcome, and the calls to `java.awt.Desktop`, replaceable in tests (RF-23). They block, so never on the EDT. |
| `FileRevealer` / `LinuxFileManager` | The ways to select the file in its folder: Java's own, or else the file manager of a Linux desktop through `gdbus`, bounded in time and output (RF-23). The program is replaced in tests. |
| `Reflow` | The size a component needs in a given width (RF-24), asked to the layouts and components that adapt to it. |
| `StackLayout` / `ActionRowLayout` / `ToolbarLayout` / `MainLayout` / `WrapLayout` / `LegendLayout` | The arrangements of RF-24. They keep no state about what they lay out, so a size does not depend on the ones before it. |
| `FittingScrollPane` | Content as wide and as high as the room there is, which scrolls only below its minimum, and follows the keyboard focus. |
| `Reveal` | Scrolls what the keyboard reaches into view through every scroll pane around it (RF-24). |
| `MessageBox` | The message boxes and confirmations: a `JOptionPane` that fits the usable screen (RF-24). |
| `AdaptiveContent` / `WindowPlacement` | What the dialogs share to adapt, and the sizes and places of windows on a screen. |
| `FileChooserExportDialogs` | The Swing file dialogs of an export, with its title and filter (one for PDF, one for iCalendar): `JFileChooser` save dialog, replacement confirmation, and problem messages; remembers the last folder for the session. |
| `ApplicationLanguage` / `Messages` | The two languages (locale, autonym, saved value), and the checked texts of one language: lookup, `MessageFormat` formatting, month, weekday, date, and week names, and rendering of a `Localizable`. Immutable and safe on any thread (RF-16). |
| `LocalizedMessage` / `LocalizedValue` / `LocalizedReason` | A message key with typed arguments, rendered only when shown, so a status, warning, or reason can be shown again in another language; `LocalizedReason` exceptions keep an English `getMessage()` for logs. `FileProblems` turns file exceptions into reasons. |
| `SavedPreferences` | The theme, language, and last hybrid cycle (RF-18) a configuration save leaves in the file, so the window knows what is durable. |
| `CalendarExportRequest` | Immutable export request: scope (`ExportScope.MONTH` or `YEAR`), period, the captured active `WorkSchedule`, the captured language (RF-16), and where the export started (`ExportOrigin`, RF-23); period title in that language, first day and exclusive end, and the only builder of the suggested file name, with `.pdf` or another extension. |
| `WorkdayFilter` / `ICalendarExportRequest` | Which workdays an iCalendar export holds, and the immutable request: a `CalendarExportRequest` and a filter, with its workdays (Monday to Friday of the period, classified by `WorkSchedule`, filtered) computed once; refuses periods outside the years 0001 to 9999. |
| `ICalendarExporter` / `ICalendarContentWriter` | Write the RFC 5545 file of a request (one all-day event per workday, UTC stamp from an injected clock, random UIDs) to a stream or, through `ExportFiles`, to a file, refusing a request without events; UTF-8, CRLF, folding at 75 octets, and TEXT escaping. No Swing, no configuration access. |
| `PdfCalendarExporter` | Writes the one-page A4 landscape document of a request with PDFBox, to a stream or, through `ExportFiles`, to a file. No Swing, no configuration access. |
| `ExportFiles` | PDF and iCalendar file name rule (one rule, two extensions) and safe publication: complete temporary file in the destination folder, a hard link for a new file (never overwriting a file that appeared meanwhile, and refused on file systems without hard links) or an atomic move for a confirmed replacement, cleanup on failure, and a cleanup failure after publication reported in the `Publication` result rather than as a failed export. File system operations are replaceable in tests only. |
| `PrintedMonth` / `CalendarPages` | The 42 printed slots of a month (blank, non-working, remote, on-site) from `CalendarMonth` and `WorkSchedule`, and their monthly and annual page layout. |
| `ApplicationConfigStore` | Read (schema versions 1 to 3), validate, and save the cycle of either type and the theme using a properties file; solely responsible for writing it; injectable path. Does not depend on Swing. |
| `ConfigLoadResult` | Immutable load result: file created, no cycle, cycle restored, invalid or inaccessible file, with the corresponding warning, the saved theme with its possible warning, and the last hybrid cycle (`StoredHybrid`, RF-18). |
| `StoredHybrid` | The last hybrid cycle read from the file, or the warning about it (RF-18). In `config`. |
| `ThemePreference` | `LIGHT`/`DARK` enum for the saved theme, without Swing or FlatLaf dependencies. |
| `RegisteredDay`: `Holiday`, `CompanyDayOff` | A registered date with its optional name, of one `DayCategory`: a public holiday (RF-17) or a company day off (RF-22). In `domain`. |
| `HolidayCalendar` | The immutable collection of the days of both categories, with the only answer to whether a date is a working day. In `domain`. |
| `CalendarImporter` | Reads a source as an immutable `ImportAnalysis`: the dates it offers in a range of years, and the events left out with their `SkipReason` (RF-21). Bounded and cancellable; blocks. In `imports`, with its package-private reader (`ICalendarDocument`, `ContentLine`, `ICalendarDates`) and recurrence (`YearlyRule`). |
| `ImportPreview` / `ImportPanel` | What of an analysis can be added to the days in the dialog, without Swing, and the content of the import dialog, testable headless (RF-21). |
| `VacationRequest` / `VacationCalculator` / `VacationOutcome` | The start and count, the only calculation of a vacation, and its outcome: a `VacationResult` with the dates and measures, or the problem that prevents it. In `domain`. |
| `VacationSearch` / `VacationObjective` | Bounded search of the best starts of a range, with a total and repeatable order. In `domain`. |
| `CalendarOverlay` | What a date is besides its work mode: its holiday, its company day off, and whether it is a vacation day or a day off. Shared by the calendars and the exports. In `domain`. |
| `StoredPlanner` | The holidays, company days off, and saved plan read from the file, with their warnings. In `config`. |
| `PlanningMode`, `PlannerState`, `CalendarPlan` | The two modes; the holidays, saved plan, and simulation of the window, without Swing; and what a calendar shows and lets choose. |
| `VacationPlanner` | The planner's settings and actions: count, start, menu, background saves, dialogs, and messages. `MainPanel` hosts it and knows the mode. |
| `VacationDaysFormatter` | The only rule for the text of the vacation days field, for typing and for everything that commits it. |
| `WheelNavigation` | The mouse wheel over a calendar as steps to the previous or next period (RF-20): adds up parts of a notch and bounds large and fast movements. |
| `LegendLayout` | The rows of the legend: one if it fits, otherwise two without a single entry on one. |
| `VacationSummaryPanel`, `HolidayManagerPanel`, `VacationSearchPanel`, `DateField` | The summary, the contents of the two dialogs, and their date input, testable headless. |
| `WorkScheduleStatisticsPanel` | Shows the statistics it is given beside the calendar of the work schedule (RF-26): lines, bar, percentages, and why there are none. Calculates nothing. |
| `PlannerDialogs` / `SwingPlannerDialogs`, `PlanMarks` | The planner's dialogs behind an interface that tests script, and the painting of the vacation strips, the holiday diamond, and the company square. |
| `EventCategory` | What an iCalendar file includes: `WORK_SCHEDULE`, `VACATION`, `HOLIDAYS`, `COMPANY_DAYS_OFF`. In `export`. |

A helper class for month dates or a custom cell may be extracted if it improves clarity and testability. Do not introduce additional layers, interfaces, or patterns without a concrete need.

Proposed domain contract:

```java
public enum WorkMode {
    REMOTE,
    ON_SITE
}
```

```java
public enum ScheduleType {
    WEEKLY,
    SINGLE_DAY_EVERY_FOUR_WEEKS
}
```

```java
public final class WorkSchedule {
    public WorkSchedule(LocalDate referenceWeekStart,
                        int remoteWeeks,
                        int onSiteWeeks) {
        // Weekly cycle: validate invariants and store immutable parameters.
    }

    public static WorkSchedule singleDayEveryFourWeeks(LocalDate referenceWeekStart,
                                                       DayOfWeek onSiteDay) {
        // Single-day schedule (RF-11).
    }

    public WorkMode getWorkMode(LocalDate date) {
        // Classify the date according to the schedule type.
    }

    public ScheduleType getType() { ... }
    public int getRemoteWeeks() { ... }  // weekly only
    public int getOnSiteWeeks() { ... }  // weekly only
    public DayOfWeek getOnSiteDay() { ... }  // single-day only
}
```

Each type stores only its own parameters. The getters of one type throw `IllegalStateException` for the other, so that no consumer mistakes a single-day schedule for a weekly one; consumers check `getType()` first. Equality and `hashCode` include the type and its parameters: two single-day schedules with different weekdays are not equal.

`WorkSchedule` must reject null references, reference dates that are not Sundays, counts outside the valid range, and, for a single-day schedule, a null on-site day or Saturday or Sunday. Query dates cannot be null. Use appropriate standard exceptions and clear messages. The UI must handle expected input errors without displaying a stack trace to the user.

### 7.4. State and data flow

```text
CalendarPanel / AnnualCalendarPanel -- selected week --> MainPanel (pending state) --> both calendars
MainPanel -- Generate / Reset / theme --> ApplicationConfigStore (local file)
MainPanel -- applied cycle --> WorkSchedule (immutable)
MainPanel -- month, selection, and cycle --> CalendarPanel (42 dates from CalendarMonth)
CalendarPanel -- classification --> WorkSchedule
CalendarPanel / AnnualCalendarPanel -- wheel (WheelNavigation) --> MainPanel (previous or next period, as the arrows)
MainPanel -- year, today, and active cycle --> AnnualCalendarPanel (12 CalendarMonth grids)
AnnualCalendarPanel -- opened month (YearMonth) --> MainPanel (navigation only)
CompactMonthPanel -- classification --> WorkSchedule
Main -- one-time startup load --> ApplicationConfigStore
Main -- saved theme --> Appearance (before creating the window)
Main -- loaded configuration --> MainFrame / MainPanel
Main -- build information (application-info.properties) --> MainFrame --> AboutDialog / AboutPanel
MainPanel -- period shown + active schedule --> PdfExportAction (CalendarExportRequest, captured on the EDT)
PdfExportAction -- request + chosen file (background) --> PdfCalendarExporter --> ExportFiles (user's file)
MainPanel -- active schedule + cursor + view --> ICalendarExportAction (Snapshot, captured on the EDT before the options)
ICalendarExportAction -- options --> ICalendarExportRequest (workdays from WorkSchedule)
ICalendarExportAction -- request + chosen file (background) --> ICalendarExporter --> ExportFiles (user's file)
PdfExportAction / ICalendarExportAction -- one export at a time --> ExportGuard
PdfCalendarExporter -- classification --> WorkSchedule (via PrintedMonth)
CalendarPanel / AnnualCalendarPanel -- chosen date (planner mode) --> VacationPlanner --> PlannerState (simulation)
PlannerState -- start, count, holidays, active schedule --> VacationCalculator --> VacationResult
VacationPlanner -- holidays / saved plan --> ApplicationConfigStore (background, single executor)
PlannerState -- CalendarOverlay (saved plan or simulation, by mode) --> both calendars, CalendarExportRequest
```

- Separate pending state (schedule type, spinners, on-site day, `selectedWeekStart`), active state (`WorkSchedule`), presentation state (`visibleMonth`, the navigation cursor shared by both views, the `CalendarView`, `hoveredWeekStart`, the annual scroll position, the `PlanningMode`, and the vacation simulation, none of them saved), and persisted state (last valid cycle, holidays, and saved plan).
- While the active schedule is not hybrid (RF-18), the pending state also holds the week selected for each hybrid type, and the last hybrid cycle of the file is kept apart from the active schedule. `MainPanel` derives the availability of Work Schedule and the place of the shared controls from the active schedule and the chosen type, in one method.
- Whether there is a cycle to color, compare, or export is decided by `WorkSchedule.hybridCycleOf`, never by comparing the active schedule with null.
- The active cycle may be absent; do not add a third enum mode solely to represent missing configuration or weekends.
- Rendering does not modify the cycle or write files. Do not use mutable global variables or singletons.
- After loading configuration, restore the schedule type, selection, and spinners or on-site day from the active cycle. Programmatic restoration and reset do not show pending hints or trigger `Generate`. Keep the current month as the initial view.

### 7.5. Event Dispatch Thread (EDT)

Create and display the UI using `SwingUtilities.invokeLater` or `EventQueue.invokeLater`. The current startup flow (simplified from `Main.main`, omitting logging and failure handling) is:

```java
public static void main(String[] args) {
    ApplicationConfigStore configStore = new ApplicationConfigStore(
            ApplicationConfigStore.defaultConfigFile());
    ConfigLoadResult loaded = configStore.load();
    ApplicationInfo applicationInfo = ApplicationInfo.load();
    // English fallback; the configuration warnings are logged with the English texts, so texts
    // that cannot be used always reach the fatal startup error.
    Messages messages = startupMessages(loaded, Messages::of, warning -> LOGGER.log(Level.WARNING, warning));
    JComponent.setDefaultLocale(messages.getLocale());
    SwingUtilities.invokeLater(() -> {
        Appearance.installAtStartup(loaded.startupTheme());
        MainFrame.useLocale(messages.getLocale()); // standard Swing texts, after the look and feel
        MainFrame frame = new MainFrame(configStore, loaded, applicationInfo, messages);
        frame.setVisible(true);
    });
}
```

All mutations of Swing components must occur on the EDT. Calculating 42 dates is lightweight and can be performed directly in event handlers. The calculation does not require `SwingWorker`; file reading and writing must run off the EDT. The implementation loads configuration on the main thread at startup, then uses a single-thread executor owned by `MainFrame` for file operations, configuration saves and PDF and iCalendar exports (RF-13, RF-15) alike, and updates the UI on the EDT. Closing the window lets queued saves and exports finish. The About dialog (RF-14) reads no file: its build information was read at startup, and a link is handed to the browser on a short-lived virtual thread, so it never waits behind a save or an export; its failure is shown on the EDT.

## 8. Non-functional requirements

| ID | Requirement |
| --- | --- |
| RNF-01 | Run on a Linux desktop with Java 25 or newer, or the private runtime bundled in the native Linux packages. Use portable APIs to facilitate execution on Windows and macOS; the latter platforms are not considered verified without testing. |
| RNF-02 | Operate without Internet access once compiled and with runtime requirements available. |
| RNF-03 | Navigate and redraw the calendar without perceptible freezes under normal conditions. |
| RNF-04 | Use bounded memory: represent only the visible month (42 dates) or, in the annual view (RF-12), the visible year (12 × 42 slots), not all possible years. |
| RNF-05 | Separate domain logic and the graphical UI to allow testing without a graphical environment. |
| RNF-06 | Use English class, method, variable, and package names, comments, logs, and documentation. User-visible text, including month and day names, tooltips, accessible names, messages, dialogs, and exported documents, is in the language shown, English or Spanish (RF-16), from the resource bundles only; never from the host's default locale. |
| RNF-07 | Keep dates as `LocalDate` or `YearMonth`, not strings or timestamps, for cycle calculation. |
| RNF-08 | Persist only the valid cycle, theme (RF-10), language (RF-16), registered holidays, company days off (RF-22), and one saved vacation plan (RF-17) in the local file defined in RF-08; do not send data outside the application. A PDF document (RF-13) or an iCalendar file (RF-15) is written only where and when the user chooses; neither is sent anywhere. The About dialog (RF-14) sends nothing and copies its system information only on request; its links open in the browser only when clicked. |
| RNF-09 | Maintain readable contrast, keyboard navigation, and standard Swing controls whenever possible. In both themes, text maintains at least 4.5:1 contrast against its actual backgrounds (including translucent hover and selection overlays), and essential outlines and indicators, as well as muted text for days in adjacent months, maintain at least 3:1. |
| RNF-10 | Provide reproducible build, test, and execution instructions in `README.md`. |

## 9. Testing strategy

### 9.1. Automated domain tests

Use fixed dates. Reference: Sunday, December 13, 2026, unless otherwise specified.

| ID | Scenario | Expected result |
| --- | --- | --- |
| T01 | 3×1, reference and Monday 14/12/2026 | ON_SITE. |
| T02 | 3×1, Mondays 21/12, 28/12/2026 and 04/01/2027 | REMOTE. |
| T03 | 3×1, 11/01/2027 | ON_SITE. |
| T04 | 3×1, 07/12 and Saturday 12/12/2026 | REMOTE. |
| T05 | 3×1, 16/11/2026 | ON_SITE. |
| T06 | 3×1, Saturday 19/12 and Sunday 20/12/2026 | ON_SITE and REMOTE, respectively, in the domain; both neutral in the UI. |
| T07 | 2×2, 14 and 21/12/2026 | ON_SITE. |
| T08 | 2×2, 28/12/2026 and 04/01/2027 | REMOTE. |
| T09 | 2×2, 30/11 and 07/12/2026 | REMOTE. |
| T10 | 3×1, 31/12/2026 and 01/01/2027 | REMOTE. |
| T11 | Counts of 0, negative, or greater than 52 | Rejected. |
| T12 | Reference Monday 14/12/2026 or null | Rejected. |
| T13 | Null query date | Explicit rejection. |
| T14 | 1×1 and 52×52 patterns | Correct boundaries. |
| T15 | Date shifted by one full cycle in both directions | Same work mode. |
| T16 | Dates several years away | Correct direct calculation. |
| T32 | Single-day worked example (section 5.5) for every working day of five weeks | Only Wednesday 02/12 and 30/12/2026 ON_SITE. |
| T33 | Single-day for each weekday Monday–Friday, cycles −5 to +5 | First week 1 on-site and 4 remote working days; next three weeks 5 remote each. |
| T34 | Single-day, week offsets −4 to +5, 28-day shift in both directions, dates decades away, leap day | Recurrence weeks at multiples of 4; same mode after ±28 days; Thursday 29/02/2024 and 28/03/2024 ON_SITE. |
| T35 | Single-day with null or non-Sunday reference, null, Saturday, or Sunday day; equality | Rejected; type and weekday distinguish schedules; weekly getters throw for single-day and vice versa. |

### 9.2. Calendar and selection tests

| ID | Scenario | Expected result |
| --- | --- | --- |
| T17 | February 2024 and 2027 | 29 and 28 days; 42 cells in both. |
| T18 | August 2026 (starts on Saturday) | Six rows, no dates omitted. |
| T19 | November 2026 (starts on Sunday) | First cell 01/11/2026. |
| T20 | Navigate December ↔ January | Correct month and year. |
| T21 | Click Monday, Saturday, or Sunday of the same row | Same Sunday reference, no individual selection. |
| T22 | Hover between children of a row, exit, click another row | Hover without flickering, persistent single selection. |
| T23 | Select a row spanning a month/year boundary and navigate | Stable identity; highlight on return, range visible even outside the month. |
| T24 | Edit spinners or select another row without Generate | Active cycle and file unchanged. |
| T25 | Generate 2×2 by selecting one row | Two on-site weeks, then two remote weeks. |
| T36 | Choose the single-day type, a row, and a day in either order; Generate | Only the chosen weekday of recurrence weeks on-site, neutral weekends; consistent in adjacent-month cells and after navigation. |
| T37 | Pending type, day, row, or count changes after a single-day Generate; invalid hidden spinner text | Active schedule and colors unchanged; hidden counts do not block single-day Generate. |
| T41 | Annual view of 2024, 2026, 2027, 2028, and 2100 | Twelve months January–December, 42 slots each, Su–Sa columns matching the real weekday; every date of the year exactly once (365/366), February 29, 2024 on Thursday; adjacent-month slots blank; no date of another year. |
| T42 | Annual work modes for 3×1, 2×2, 5×3, and the single-day schedule on each weekday, over 2025–2028; no active cycle | Same mode as `WorkSchedule` and as the monthly calendar for every date; neutral weekends; `No active cycle` descriptions; worked example (section 5.5): December 2 and 30, 2026 in one December, January 27, 2027 next. |
| T43 | View switching and navigation: June 2027 → Annual → Monthly; year arrows; December/January; opening September 2028; `Today` in both views | Cursor rules of RF-12; selector, title, tooltips, and accessible names follow the view; no selection, schedule, or pending change. |
| T44 | Annual with pending edits, `Generate` from Annual, guidance without a selected week, `Reset` from Annual | Annual shows only the active schedule; Generate colors the viewed year after the save; hints follow the view without replacing other messages; Reset returns to Monthly, then Annual is neutral. |

### 9.3. Persistence tests

Use temporary directories (JUnit `@TempDir`), never the actual home directory.

| ID | Scenario | Expected result |
| --- | --- | --- |
| T26 | First startup without a file or directory | Initial file created, no active cycle. |
| T27 | Save a 3×1 or 2×2 cycle and load a new instance | Same parameters and reference Sunday; same classification. |
| T28 | Malformed file, unknown version, non-Sunday reference, or invalid counts | Warning, initial state, original file unchanged. |
| T29 | Reset and restart | 3×1 without reference or cycle. |
| T30 | Write error during generation/reset | Visible error, previous cycle preserved; no false success. |
| T31 | Selection and navigation without applying | File unchanged. |
| T38 | Version 1 files (weekly, no cycle, without theme) | Loaded unchanged and not rewritten; a theme save keeps version 1; `Generate` or `Reset` migrates to version 2. |
| T39 | Version 2 round trips, type switches, invalid type, day, or reference | Both types and no cycle restored; no stale keys of the other type; invalid entries reported without rewriting, valid theme kept. |
| T40 | Restart after a single-day Generate or Reset; write error and edits during a save | Type, day, and reference restored, or no cycle; previous state kept on failure; edits made while saving stay pending and are not saved. |
| T45 | Annual navigation, view switching, and opening months; restart after Annual; failed Generate or Reset in Annual; switching views and years during a save | File bytes and timestamp unchanged; restart opens Monthly in the current month with no new keys; failures keep view, cursor, and active schedule; the captured schedule colors the year in view afterwards. |

### 9.4. Manual UI verification

- First startup, restoration of the saved cycle, current month, and all text in English.
- Language (RF-16): `View → Language → Español` and back several times, with the mouse and with `Alt+V`, `L` / `Alt+V`, `I`, in both views, both themes, with pending settings, a visible error, and an export in progress; no English left in Spanish (menus, settings, both calendars, tooltips, legend, status, About, export dialogs, the file chooser's own buttons); Spanish layout at 100–200% scaling and at the minimum window size, without cut text; restart in Spanish; Spanish PDF and iCalendar files opened in a viewer and imported into a test calendar.
- Row hover from any day, including weekends and child components; selection maintained after moving the cursor; distinguish hover from selection.
- Verify neutral Saturday/Sunday even when selected; check legend, today's indicator, contrast, and keyboard navigation.
- Generate 3×1 and 2×2, compare examples, navigate in both directions, and verify shared weeks.
- Single-day schedule (RF-11): switch types, select a row and Wednesday, confirm that pending changes keep the old colors until `Generate` succeeds, navigate at least two months in both directions to verify the 28-day recurrence, switch back to weekly and again to single-day, both themes, minimum size, keyboard operation, restart, and `Reset`.
- Test invalid spinners, generation without selection, and file errors; verify that they do not change the previous cycle.
- Resize/maximize; test `Today`, `Reset`, and restart after generating and after resetting.
- Annual view (RF-12): with an isolated configuration, switch to `Annual` and check twelve legible months and the weekday columns; compare 3×1, 2×2, and Wednesday every 4 weeks from the week of November 29, 2026 (December 2 and 30; January 27, 2027) with the monthly view; previous/next year, `Today` in both views, opening months with the mouse and the keyboard, focus after opening; pending edits, `Generate` from Annual, `Reset`, restart; Light↔Dark in both views; initial, minimum, and maximized sizes and 100–200% scales, with scrolling where needed and nothing clipped.
- PDF export (RF-13): with an isolated configuration, `File → Export to PDF...` and `Ctrl+E` are unavailable without a cycle and available after `Generate` or restart; export January 2027 (3×1 from the week of January 3) in Monthly and 2027 in Annual and compare them with the views; export 2024 and the Wednesday every four weeks example; open the files in a PDF reader at 100% and fit-to-page, and in grayscale; navigate, scroll, edit settings without applying, and switch themes before exporting; cancel, other extensions, paths with spaces, refuse and confirm replacement, an unwritable folder and retry; from the JAR and the application image.
- iCalendar export (RF-15), with an isolated configuration and a dedicated test calendar, never the user's real work calendar: `File → Export to iCalendar...`, `Alt+F`, `I`, and `Ctrl+I` unavailable without a cycle, available after `Generate` and restart, unavailable after `Reset`; `Ctrl+E` and `Alt+F`, `E` unchanged; open the options from Monthly and Annual (default period, month and year labels, the cursor's month in Annual, the other period selectable, the suggested name), with the keyboard only, Escape and the close button, Light and Dark, and larger scales; export January 2027 and 2027 for 3×1 from the week of January 3 with each filter and compare with the views; the Wednesday example of December 2026 and January 2027, 2024, and a period before the reference (no weekends, no adjacent-month days); a choice with no match, then another filter or Cancel; a path with spaces, a wrong extension, cancel, refuse and confirm replacement, an unwritable folder and retry, and the permissions on Linux; import a file into at least one available calendar application (event count, dates, all-day duration, summaries, free/busy transparency, December 31 not on January 1) and record the application and version, or report the check as pending; pending edits, navigation, and theme changes before exporting; PDF export unchanged and About available during an export; from the JAR and, where available, the application image or Debian package.
- About (RF-14): `Help → About` with the mouse and with `Alt+H`, `A`; exact version, icon, author, copyright, and license; modal, centered, closed by `Close`, Escape, and the window control, and reopened without leftovers; from Monthly and Annual, with and without a cycle, and the window unchanged afterwards; expand both sections with the keyboard, Tab and Shift+Tab order, copy the information and paste it in a text editor (nothing private); both links open the right pages when a browser is available, and the dialog works offline; Light and Dark, larger fonts or 125–200% scales, and a small screen (the content scrolls, `Close` stays visible); the application image or Debian package shows the same Maven version as the JAR.
- Vacation planner (RF-17), with an isolated configuration and illustrative dates: repeat the worked examples in both views with the mouse and the keyboard, in both languages and themes; weekend and holiday starts; add, change, remove, cancel, and apply holidays, one of them on the saved start; save, replace, restore, clear, delete, and restart; `Reset` and `Generate` with a plan, and a plan without a cycle; `Find best dates...` with the three criteria, compared by hand, and a start used; monthly and annual PDF and iCalendar files with each choice of `Include`, opened in a viewer and imported into a test calendar; 100–200% scaling and the minimum window size; from the JAR and the application image.
- Themes (RF-09): start in `Light`; switch to `Dark` and back several times; menu checkmarks; switch while viewing another month, with pending settings and a visible error; today and selected week overlapping; colors and legend; menus, tooltips, dialogs, and focus; initial, minimum, and maximized sizes; 100%, 125%, 150%, and 200% scales when available; `Generate` and `Reset` in both themes; execution from the JAR.

Run the full automated Maven suite in CI/headless environments, including headless Swing component tests; record pending manual visual verifications when no graphical environment is available.

### 9.5. Theme tests

- Installation of both themes, resources present, identical keys in both color files, complete defaults, and a single source of values after repeated installations.
- Switch themes and return to `Light` with light-theme values; selecting an active, already saved theme is a no-op; selecting an active theme whose save failed retries persistence; repeated changes are stable.
- Contrast calculated with colors loaded from each theme according to RNF-09.
- Cells, today's borders, day names, legend, arrows, cycle indicator, and messages adopt the new theme; geometry of all components is identical in both themes.
- Preserve cycle (of either type), selection, month, focused week, schedule type, on-site day, spinners (including uncommitted text), message and severity, ongoing operations, and buttons; no cycle changes or duplicate listeners. As of RF-10, only the theme preference is written. `Reset` does not change the theme. An operation that finishes after a change uses the active theme.
- A simulated installation failure restores the previous theme, its menu option, and state.
- Annual view (RF-12): compact cells, outlines, headings, and weekday names take the installed theme, also when the annual view was hidden during the change; the view, year, scroll position, and legend are kept; geometry is identical in both themes.

### 9.6. PDF export tests (RF-13)

Generated documents are opened with PDFBox and inspected: page count and size, extracted text with its font size and position, and the colors of the rendered page. Expected classifications come from worked examples and from `WorkSchedule`, not from the renderer. Files are written to `@TempDir`; dialogs are scripted and the export executor is run by the test.

| ID | Scenario | Expected result |
| --- | --- | --- |
| T46 | Requests and file names for months and years, nulls, another default locale | Period title, zero-padded default names, equality; null period or schedule rejected. |
| T47 | Monthly and annual documents for 3×1, 2×2, 1×1, 5×3, 52×52, and the single-day schedule on each weekday, months and years before and after the reference | One A4 landscape page; title, schedule lines, headings, and legend as real text; each date once under its weekday and in its week (365/366 in a year, February 29); label or mark equal to `WorkSchedule`, weekends non-working; monthly and annual agree; worked examples of RF-13; text inside the margins and never overlapping; work colors behind dates, blank slots white; metadata only title and creator; PDFBox's font mapper does not scan system fonts. |
| T48 | File names and writing | `.pdf` appended or kept, other extensions refused; new file, refused and confirmed replacement, a file created meanwhile kept, generation and unexpected failures, missing folder, folder chosen as file, unwritable folder and retry: existing documents intact and no temporary file left. With simulated file operations: a new file appears only as a link to the complete temporary file, a replacement is one atomic move of it, a file created just before publication is kept, failed publication and replacement, hard links unsupported or refused (no copy or move fallback), permission denied, a cleanup failure after publication (success, document kept, leftover reported), and cleanup failing after a failed publication (original error with the cleanup failure attached); on POSIX, owner-only temporary file while written and before publication, owner-only new documents, and a private (0600) document still private after a confirmed replacement. |
| T49 | Export action | Enabled only with an active schedule; mnemonic and `Ctrl+E`; cancel, other extension, missing folder, folder, refused and confirmed replacement; capture before the dialog; one export at a time under repeated commands; `Reset` during an export; failure then retry; a file system that cannot publish safely; a temporary file left after publication reported as success with a warning, never `No document was saved`; unexpected error; work done off the EDT. |
| T50 | Window content | Restored cycle exportable; `Generate` enables and `Reset` in Annual disables export; month and year shown after navigation and opening a month; pending edits ignored, also during a save; failed `Generate` or `Reset`; full export leaves the configuration bytes, timestamp, view, period, selection, and controls unchanged; failure on the status line and retry; same page in both themes. |
| T51 | Third-party licenses | The license and notice copies in `META-INF/licenses/` equal those in the dependency JARs; `META-INF/NOTICE` names every bundled library. |

### 9.7. About dialog tests (RF-14)

Headless: the panel is tested without a dialog, the browser opener and clipboard are scripted, and no browser or real clipboard is used; the expected version is the Maven project version passed by Surefire, not a copy of it.

| ID | Scenario | Expected result |
| --- | --- | --- |
| T52 | Build information | The filtered resource holds the POM's exact version and FlatLaf version and no Maven expression; SNAPSHOT and stable examples; blank, unresolved, malformed versions, invalid project addresses, missing, empty, unreadable, and malformed resources fall back as RF-14 describes and are reported. |
| T53 | Runtime information and report | Fields from injected system properties, `Unknown` for missing ones; exact deterministic text; no user name or folder, even when the properties hold them. |
| T54 | About panel | Icon, name, version, development indicator (SNAPSHOT only), description, author, copyright matching `LICENSE`, license; both sections collapsed with accessible collapsed/expanded states, toggled by their headers; system values equal the report; every bundled library and the project's license; fixed link destinations, nothing opened or copied at creation, link opened by the given executor off the EDT, unsupported and failed browser with the address shown, exact copied text, busy, missing, and refused clipboard with the text shown; `Close` and Escape; focusable named buttons in a logical order; both themes' styles; nothing cut at the preferred size, collapsed or expanded. |
| T55 | Menu and window | Exactly `File`, `View`, `Help`; `Help → About` with its mnemonics and description and no accelerator; enabled without a cycle, in both views, and during an export; one handler call per click; using every About action leaves the configuration file's bytes and timestamp, the cycle, view, period, selection, pending values, status, and theme unchanged. |
| T56 | Bundled libraries | The About list equals the runtime libraries in the JAR, each matching its dependency JAR, named in `META-INF/NOTICE`, with its license files present; every `META-INF/licenses/` folder is listed. The release check (`verify-release-assets.sh`) finds the build information once in the executable JAR and in the application image's JAR, with the POM version and no Maven expression. |

### 9.8. iCalendar export tests (RF-15)

Files are read back with a small test reader that checks the octets (UTF-8 without BOM, CRLF only, at most 75 octets a physical line), unfolds them as RFC 5545 describes, and splits the events; no third-party parser. Expected dates come from worked examples or from the week arithmetic of the specification, computed in the test, not from the exporter. Clocks are fixed, files are in `@TempDir`, and dialogs are scripted.

| ID | Scenario | Expected result |
| --- | --- | --- |
| T57 | Workdays and filters | 3×1, 2×2, 1×1, 5×3, 52×52, and the single-day schedule on each weekday; months and years before and after the reference; all three filters: exactly the expected dates in order, modes equal to `WorkSchedule`, weekends and adjacent-month dates excluded, no duplicates, a year equal to its twelve months, on-site and remote together equal to all workdays; the worked examples (January 2027: 5 on-site, 16 remote, 21 in all; December 2 and 30, 2026, and January 27, 2027); leap day, blocks across the new year, far dates; empty results allowed in the request; years 0001 to 9999 only. |
| T58 | File content | The exact one-event file apart from its UID; one calendar with `VERSION` and `PRODID`; exactly six properties once in every event; summaries, `TRANSP`, UTC `DTSTAMP` from a fixed clock in another zone, exclusive `DTEND` (Friday, December 31, 9999-11-30); no recurrence, time zone, alarm, attendee, or location; TEXT escaping, no injected property, folding at exactly 75 octets with the continuation space counted, multibyte and supplementary characters never split, exact unfolding. |
| T59 | Identity and empty files | Distinct random version-4 UUIDs in a file and across exports; no user name, folder, or address; an empty request refused before writing to a stream or creating, replacing, or leaving any file. |
| T60 | Files | `.ics` name rule (with spaces and non-ASCII names, mixed case, numeric suffixes, `.pdf` refused) alongside the unchanged PDF rule; through `ExportFiles` with the real exporter: complete new file, a file created meanwhile kept, confirmed replacement, write failure, failed publication, unsupported hard links, failed atomic replacement, cleanup failure after publication; on POSIX, owner-only temporary and new files, and a private file still private after replacement. |
| T61 | Action and options | Enabled only with an active schedule, `Ctrl+I`, `I`, description; checks eligibility itself; defaults per view and reset at each opening; options labels with the cursor's month (`Month — June 2028` in Annual 2028), file name following the period only, mnemonics, Tab order, Escape, both themes; cancel at each step; no-match message before the save dialog, options reopened with the choice kept, then export or cancel; unsupported year; save dialog checks returning to the save dialog; capture before the options; one export at a time under repeated commands; shared guard with PDF in both directions; `Reset` during an export; failure and retry; cleanup warning; unexpected error; refused submission; work off the EDT. |
| T62 | Window | Both exports disabled without a cycle and enabled by `Generate` or a restored cycle; snapshot of the cursor and view (annual scroll ignored, opening a month); the cursor's month exported from Annual; pending edits ignored; an export started during a `Generate` save written after it with the previous schedule; `Reset` during a write leaving both disabled; both disabled while either's dialogs are open; About and themes available meanwhile; configuration bytes and timestamp, cycle, view, cursor, selection, controls, and theme unchanged, and only the chosen file created; same events in both themes; failure on the status line and retry; `Ctrl+E` and `Ctrl+I` bound by no component of the window. |

### 9.9. Language tests (RF-16)

Headless, with `@TempDir` configuration files, scripted dialogs, and no real clipboard, browser, or network; the host's default locale is changed only inside tests that restore it.

| ID | Scenario | Expected result |
| --- | --- | --- |
| T63 | Bundles | Both bundles exist as UTF-8 files with identical keys, no blank or duplicate key, valid `MessageFormat` patterns, and the same arguments; Spanish accents read back; English is chosen on a Spanish, Turkish, or other host; no fallback to the host's bundle. |
| T64 | Startup language | Saved Spanish starts in Spanish; Spanish texts that cannot be used start in English; English texts that cannot be used stop the startup. |
| T65 | Persistence | First start writes `language=ENGLISH`; absent, empty, and unknown values give English without a rewrite; a valid language survives an invalid cycle or theme; unreliable files give English and are kept; language saves keep everything else and refuse unreliable files; `Generate`, `Reset`, and theme saves keep the language, and an empty or unknown value they keep is repaired by choosing English; older readers still parse the file. |
| T66 | Menus and switching | Spanish menus, mnemonics unique and present in their texts, autonyms, accelerators, one handler per item, exact selection; the saved language is a no-op; a failed load or presentation shows the previous language again and saves nothing. |
| T67 | State and status | Repeated switches keep the cycle, selection, hover, uncommitted spinner text, single-day drafts, view, cursor, and annual scroll, and change the file only in its language line; status and warnings rendered again with their severity; save failure, retry, rapid switches, and a cycle save after a failed language save. |
| T68 | Themes | Every theme and language combination keeps the texts and state; the standard Swing texts follow the language after a theme change. |
| T69 | Exports | Spanish PDF title, metadata, schedule lines, names, labels, marks counted against `WorkSchedule`, margins and overlaps, Helvetica in WinAnsi; Spanish `SUMMARY` with the same dates and properties; suggested names in the language with the same dates; an export keeps the language it began in while the window switches. |
| T70 | Dialogs and About | Spanish destination problems, options labels and mnemonics, no-match and unsupported-year messages, cleanup note; About labels, copied report, `Desconocido`, clipboard and browser failures in Spanish. |

### 9.10. Vacation planner tests (RF-17)

Expected dates and counts come from the worked examples of RF-17 and from dates counted by hand, never from the calculator. Dialogs are scripted, the file executor is run by the test, and holidays are illustrative.

| ID | Scenario | Expected result |
| --- | --- | --- |
| T71 | Holidays and working days | Unique dates, copies, names trimmed, their length and forbidden characters, leap day, weekend holidays, years 0001 to 9999. |
| T72 | Calculation | The worked examples; adjacent, consecutive, and weekend holidays; year and leap boundaries; both schedule types on both sides of the reference and no schedule; invalid starts and counts; the limits of the supported years. |
| T73 | Persistence | Files without the entries, in both schema versions, unchanged; round trips; invalid entries reported, kept, and discarding nothing else; each save changing only its entries, interleaved with cycle, theme, and language saves; unreliable files refused and kept. |
| T74 | Planner in the window | Mouse and keyboard selection in both views, refused dates, adjacent months, blank slots; weeks still selected in Work Schedule; the same marks in both views; invalid counts without a stale result, kept as typed by focus loss, Enter, Escape, and the arrows; save, replace (unreadable entries too), delete, restore, and clear; edits during a save; failures and retry; startup; holidays that invalidate and repair the plan; `Reset` and `Generate`; no writes from navigation, modes, or simulations. |
| T75 | Dialogs | Holidays: add, update, remove, duplicates, invalid dates and names, cancel, failed `Apply`. Best dates: ranges, criteria, results, changed inputs, use and cancel. |
| T76 | Search | Exactly the working days of the range; the three orders and their ties, with and without a schedule; ranges of one day, reversed, and too long. |
| T77 | Exports | PDF text, marks, legend, and plan line in both languages and views, with and without a schedule, on one page; iCalendar categories, precedence, weekend holidays, names escaped and folded; availability by period; the snapshot captured before the dialogs; no configuration write. |
| T78 | Presentation | Both languages at the initial and minimum sizes without cut text; mnemonics unique in each mode; switches of language and theme that keep the simulation and invalid text; contrast of the marks in both themes; the status line across modes; the rows of the legend; the alignment of the results. |

### 9.11. Tests of work that is not hybrid (RF-18)

| ID | Scenario | Expected result |
| --- | --- | --- |
| T79 | Domain | The two factories, one work mode for any date, getters of a cycle refused, equality; the same vacation dates as without a schedule, without work-mode measures; the on-site objective refused, and the order of a search without a schedule. |
| T80 | Persistence | Round trips in version 3; versions 1 and 2 read unchanged and migrated only by `Generate` and `Reset`; the last hybrid cycle kept through both types and restarts, removed by a hybrid `Generate` and by `Reset`, and untouched by other saves; invalid or partial `lastHybrid.` entries reported and kept; the new types never inferred, nor read in version 2. |
| T81 | Window | The four types; hidden and invalid settings that do not matter; nothing changes before a successful save; Work Schedule disabled, available to set a cycle up, and disabled again; kept, newer, and other drafts; changes during a save; failures and retry; startup; `Reset`. |
| T82 | Calendars and planner | No work mode, selected week, or legend in either view, the hidden one included; holidays and vacation still marked; summary lines, objectives, and columns that do not apply left out. |
| T83 | Exports | Availability by period; PDF in both languages and views equal to the one without a schedule except for the work mode; no workday events. |
| T84 | Presentation | Both languages at the initial and minimum sizes without cut text; unique mnemonics; switches of language and theme that keep the active, pending, and kept schedules. |

### 9.12. Tests of the reference week in the annual view (RF-19)

`AnnualWeekSelectionTest`, with real mouse events and key bindings, a fixed clock, and temporary configurations. Expected dates come from worked examples.

| ID | Case | Expected result |
| --- | --- | --- |
| T85 | Hover and selection | The whole week, in one or two months, at both ends of a year, and on February 29; every date of three years selects the week of `WorkSchedule.weekStartOf`; other buttons, empty slots, and headings do nothing; no hover left behind. |
| T86 | Keyboard and accessibility | One Tab stop; movement across months and up to the ends of the year; first focused date; scrolling to it; description in both languages; inert with a type that is not hybrid. |
| T87 | Shared state | A week selected in either view shown in both; navigation, opening a month, and the planner keep it; showing a week reports nothing. |
| T88 | Applying | 3×1 and single-day schedules from Annual; colors, exports, and file unchanged before the save; changes during a save, failure and retry, restart, `Reset`, and transitions of RF-18. |
| T89 | Presentation | Outline in both themes without covering today, holidays, or vacation marks; no cut text in both languages at the initial and minimum sizes. |

### 9.13. Tests of the mouse wheel (RF-20)

`WheelNavigationTest`, with real wheel events, times given by the test, and temporary configurations. Without a display AWT does not pass a wheel event on to an ancestor, so the test does it by the rules of the JDK; real wheels and touchpads are checked by hand.

| ID | Case | Expected result |
| --- | --- | --- |
| T90 | Direction and periods | Months across years and February of 2027 and 2028; years with the month of the cursor; the same state as after the arrow, scroll position included. |
| T91 | Targets | One step for every kind of component in both calendars; none outside, with a modifier key, for a handled event, or in the hidden or disabled view. |
| T92 | Annual scrolling | At the top, middle, and end the year changes without scrolling; the scroll bar and the keys scroll without changing the year. |
| T93 | Amount | Parts, large movements, bursts, reversal, pauses, leaving the calendar, and changing the view; nothing left for later. |
| T94 | State | Pending settings and invalid text, both hybrid types and those that are not, the selected week, the planner, saves in progress, exports, and the file; one step after repeated changes of view, language, and theme. |

### 9.14. Tests of the import and of company days off (RF-21, RF-22)

Expected dates come from the worked examples of RF-22 and from calendars counted by hand. The calendars are small and synthetic, one of them a file in `src/test/resources`; none is downloaded.

| ID | Case | Expected result |
| --- | --- | --- |
| T95 | Company days off in the domain | Worked examples; one rule for both categories; a date in both counted once; a start refused with its reason; the search gives what the calculator gives. |
| T96 | Entries of the file | Both categories in one save, in schema versions 1 to 3; kept by every other save; invalid ones reported apart and kept; no rewrite at startup. |
| T97 | Dialog | Tabs, a date in both, ranges and their limits, registered dates told before adding, one `Apply`, imported days in the draft only. |
| T98 | Whole days read | Exclusive end, durations, years 1 and 9999, clipping to the years, any time zone and language of the computer; times and impossible dates left out. |
| T99 | Recurrence | Fixed dates, nth weekdays, `INTERVAL`, `COUNT`, `UNTIL`, February 29, exceptions, moved and cancelled occurrences; anything else leaves out the whole series. |
| T100 | Text and limits | Folds within a character, escapes, encodings, broken structures, sizes and counts at their limits, hostile rules, cancellation, nothing of the user in logs; a file exported by the application gives its dates back. |
| T101 | Preview and import dialog | Every status, one name for a date, valid and invalid names of one date, corrections and choices, an editor left untouched, invalidation by any change, late outcomes ignored, reading off the EDT, no file write, keyboard, both languages; the year of the calendar proposed. |
| T102 | Marks and exports | Both marks on a date, legend and measure only when relevant, contrast in both themes; PDF in both languages and scopes; events of one or both categories, and the schedule alone unchanged. |
| T103 | Names of a calendar | Line breaks and control characters at the ends and inside, spaces, folds, and escapes; 120 and 121 characters of two units; a name of 450,000 characters on 3,653 dates checked once, and shown short. |

### 9.15. Tests of the end of an export (RF-23)

The desktop is replaced by one that only records what it is asked, and the dialog by a list: no test starts an application or shows a window.

| ID | Case | Expected result |
| --- | --- | --- |
| T104 | Names | Every mode, language, period, and format; years 1 and 9999; several locales of the computer; copies of a request; neither the filter nor what is included changes them. |
| T105 | Origin in the window | Both modes with both hybrid types, work that is not hybrid, no schedule, and a saved, unsaved, or missing vacation or holidays only; the options show what the save dialog suggests; changes of mode, view, period, and language after the start change nothing. |
| T106 | One confirmation | For each published file, once, on the EDT, with the path the user chose and the status; none after a cancellation, a refused replacement, no events, a failure, a refused task, or a closed window; another dialog or confirmation is waited for. |
| T107 | Desktop | The exact path once; every capability present or missing; the fallback to the folder only when showing the file is not supported; missing file and folder; failures of every kind, and a retry. Selection: Java's own way first and alone; on Linux, one call with the exact address and an empty startup identifier; names with spaces, accents, quotes, `%`, `#`, backslashes, and line breaks; no client, bus, service, or method opens the folder once; an error, a timeout, an interruption, and endless output open nothing else and leave no program running. |
| T108 | Content of the dialog | Both languages and themes, names, mnemonics, Tab order, Enter, Escape; long paths; requests off the EDT and one at a time; dismissal during one. In constrained areas such as 800 × 600 and 1024 × 550, at 100%, 150%, and 200% scaling: every button whole, every text shown or reachable by scrolling, a stable layout; with enough room, one row of buttons and no scroll bar. The content is the same with any title bar and borders, known or not, on screens with any origin, and follows each outcome. |

### 9.16. Tests of the adaptive layout (RF-24)

Real component trees are laid out in a content area of a given size, never at the size they ask for, with the scale of FlatLaf set and restored by each test. `LayoutChecks` requires that every control is whole in each of its containers, or in what a scroll pane reaches, with its whole text, over no other control, and that a second layout moves nothing.

| ID | Case | Expected result |
| --- | --- | --- |
| T109 | Main window | Both languages and themes, 100%, 150%, and 200%, both modes and views, every kind of schedule, at the initial, minimum, large, and smaller sizes, such as 1024×488 and 640×420: all is whole, with six weeks or at least a whole month. |
| T110 | Changes of rows | Every few pixels between 560 and 1200: no cut text in any arrangement; growing and shrinking ends in the layout of a new window; other weeks, months, and summaries move no control. |
| T111 | Compact dates and legend | A letter on every working day when a name does not fit, with the same tooltip; names again with room; no entry of the legend alone. |
| T112 | Scrolling | To a control that gets the focus and to a week reached with the keyboard; the wheel changes the period over a calendar and scrolls elsewhere. |
| T113 | State | Invalid text, mode, and view through changes of language, theme, and size. |
| T114 | Dialogs | Each content at its own size and in smaller areas, at each scale: no larger than the area, all whole or reached by scrolling, final buttons outside what scrolls; what was entered is kept; Escape; long messages and paths as plain text. |
| T115 | Placement | Sizes and places in usable areas that begin elsewhere than at zero, or that are not known. |
| T116 | Message boxes | The whole box and a frame in usable areas of 800×600 and 1024×550, one on a screen at the left, at each scale: buttons whole and in view, all of a long path, markup, and many lines within reach; a short text at its usual size; buttons one below another in the smallest areas; `Cancel`, Escape, and closing never confirm. |
| T117 | Nested scrolling | A target outside a larger inner scroll pane and outside the outer one, on both axes, is in view in both; nothing moves if it already is; dates of Annual and Monthly at 200%, on Tab and with the arrow keys; rows of a table while it has the focus; no scrolling after a click or when the window is activated. |
| T118 | Both marks on a date | At the least size of a date, and in the calendar at every width in both modes: number, letter, and both marks whole and apart, in both languages and themes and at each scale; the name again with room; no letter without a work mode. |

### 9.17. Tests of planning from the current date on (RF-25)

The clock is given by the test and moved by it, never by waiting. Expected dates come from worked examples or from a calculation of the test (`Horizons`), not from the classes tested. Earlier tests whose dates were past were moved to an earlier today.

| ID | Case | Expected result |
| --- | --- | --- |
| T119 | Date policy (`PlanningHorizonTest`) | Yesterday, today, and tomorrow over months, years, and the leap day; reference weeks on Wednesday, Friday, Saturday, and Sunday, and across two years; on-site day; periods without overflow. |
| T120 | Coverage | The example of RF-25, also opened in the middle of the cycle; several patterns; no work mode without a hybrid cycle. |
| T121 | Vacations and search | In progress and completed, unknown and zero work modes, order of unknown counts, ranges from today on. |
| T122 | Window (`FuturePlanningTest`) | Refused and accepted dates with mouse and keyboard in both views, outline of a week partly over, single day in either order, limits of navigation and months that are over, descriptions, saved and last cycles, failed save of a later cycle. |
| T123 | Change of day | Midnight, new year, days of clock changes, pending week, simulation, accepted save, no write, check only while in a window. |
| T124 | Exports (`FutureExportTest`) | Periods that are over, availability by period, captured day, events of the months equal to those of the year, vacation in progress, one PDF page with neutral dates, legend, and labels in both languages. |
| T125 | Appearance | Contrast of past dates in both themes, and an unavailable arrow painted as disabled. |
| T126 | Choice in a calendar drawn before the day changed | Yesterday refused by click in both views and by keyboard in Annual, whole week accepted by keyboard in Monthly; earlier choice, active cycle, and file unchanged; end of the week, new year, adjacent dates, clock going back, single day, old reference, and vacation start. |

### 9.18. Tests of the statistics (RF-26)

Expected values are counted by hand on the calendar, not taken from the class tested.

| ID | Case | Expected result |
| --- | --- | --- |
| T127 | Calculation (`WorkScheduleStatisticsTest`) | The examples of RF-26; other patterns and every on-site day; registered days, both on one date and on weekends; vacations across months and in progress; no hybrid cycle; far years to their last day; counts whose weeks cannot hold their days refused, partial and mixed weeks accepted. |
| T128 | Weeks | Split between months and years, once in the year, mixed, and without days; months of six rows and a leap day; the days of the months add up to those of the year. |
| T129 | Window (`WorkScheduleStatisticsPanelTest`) | Arrows, wheel, `Today`, view, and month opened from Annual; pending settings, edits during a save, and failed saves; `Reset`; work that is not hybrid and the way back; both modes; holidays; simulated, saved, replaced, and deleted vacation; change of day; no write. |
| T130 | Presentation | Decimal sign, texts, and descriptions in both languages; proportions and colors of the bar in both themes; the same size whatever it shows. |
| T131 | Layout (`AdaptiveLayoutTest`) | With values, without days, and without a cycle, in both views, languages, and themes, at 100%, 150%, and 200%, from 560 to 1100 wide: whole, not under its scroll bar, and complete when it is below the calendar. |

## 10. MVP acceptance criteria

- [x] Builds with Maven and Java 25 LTS; retains the MIT license.
- [x] Large calendar, 42 cells, Sunday through Saturday, UI entirely in English.
- [x] Saturday and Sunday visually disabled without work-mode colors but allow row interaction.
- [x] Subtle full-row hover and persistent single selection, without individual day selection or manual date entry.
- [x] Configurable 3×1 and 2×2 patterns; selected row identifies the first on-site week.
- [x] The cycle is applied only on generation and is calculated correctly backward and forward in time.
- [x] Navigation, legend, today's indicator, and visual states work and preserve selection by date.
- [x] Initial file created and last valid cycle automatically restored after restart.
- [x] Reset clears the cycle, selection, and reference in the file; restarting does not revive the cycle.
- [x] Invalid inputs and write errors preserve the previous active configuration.
- [x] Relevant automated tests pass; visual verifications are reported; README documents usage, execution, and local file.

Acceptance criteria for RF-11 (post-MVP, included in the published version 0.2.0; see 11.17):

- [x] The weekly cycle remains the default and its behavior, tests, and file format meaning are unchanged.
- [x] One on-site day every four weeks repeats exactly every 28 days in both directions, for all five working weekdays.
- [x] Type, reference week, and weekday can be configured; only a successful `Generate` applies them.
- [x] The calendar shows mixed remote and on-site days with neutral weekends in both themes.
- [x] Version 1 files load without losing saved cycles or themes; version 2 restores either type.
- [x] `Generate`, `Reset`, and theme persistence keep their safety and error semantics.

Acceptance criteria for RF-12 (post-MVP, included in the published version 0.2.0; see 11.18):

- [x] The application starts in Monthly as before and offers a working annual view of twelve months.
- [x] Every date of the year appears exactly once in Annual, with correct placement, colors, and descriptions for both schedule types and neutral weekends.
- [x] Annual/monthly navigation, `Today`, and opening a month follow the cursor rules; month and week interactions still work.
- [x] Active and pending settings stay separate; `Generate`, `Reset`, and theme persistence keep their guarantees.
- [x] No file format or schema change; the view, year, cursor, scroll position, and drafts are not saved.
- [x] Both themes and the initial and constrained sizes remain usable in automated layout checks, without clipped or overlapping content.
- [ ] Manual graphical verification (section 9.4) in a desktop session.

Acceptance criteria for RF-13 (post-MVP, included in the published version 0.2.0; see 11.19):

- [x] `File → Export to PDF...` and `Ctrl+E` are accessible, and enabled only with an active schedule and no export in progress.
- [x] Monthly exports the month shown and Annual the twelve months of the year shown, each as one A4 landscape page, for both schedule types, with correct dates and classifications from `WorkSchedule` and neutral weekends.
- [x] The document is print-friendly real text and vector shapes, with the schedule, its reference, labels or marks, and a legend, independent of the theme.
- [x] Naming, cancel, extension checks, explicit replacement, and failure cleanup never lose an existing document; outputs open in PDF readers.
- [x] Only the active schedule captured at the start is exported; exporting changes no state or configuration file.
- [x] Generation is off the EDT, one export at a time, with outcomes reported on the EDT.
- [x] PDFBox 3.0.8 with only its required runtime dependencies; the executable JAR includes their licenses and notices, FlatLaf, and the MIT license.
- [ ] Manual graphical verification (section 9.4) in a desktop session.

Acceptance criteria for RF-14 (post-MVP, included in the published version 0.2.0; see 11.20):

- [x] `Help → About` exists (`Alt+H`, `A`), is always enabled, and opens one application-modal dialog owned by the main window, titled `About Hybrid Work Calendar`, closed by `Close`, Escape, or the window control.
- [x] The icon, name, exact Maven version, author, copyright, `MIT License`, and description are shown; a SNAPSHOT build shows `Development build`, a stable or unknown one does not.
- [x] The version comes only from `pom.xml` through one filtered resource, present once in the executable JAR and the application image's JAR; no version is written in Java.
- [x] `GitHub` and `Report an issue` open the project's pages through `Desktop` only on request; unsupported or failed browsing shows the address to open by hand.
- [x] `System information` and `Third-party licenses` start collapsed; the information is copied only on request, without personal data, and clipboard failures show the text; the license summary matches the bundled libraries, whose legal files are unchanged.
- [x] Using About writes nothing and changes no window state, cycle, theme, or configuration.
- [ ] Manual graphical verification (section 9.4) in a desktop session.


Acceptance criteria for RF-15 (post-MVP, included in the published version 0.2.0; see 11.21):

- [x] `File → Export to iCalendar...` (`Alt+F`, `I`, `Ctrl+I`) exists next to an unchanged `Export to PDF...`; both are enabled only with an active schedule and no export of either format in progress.
- [x] The options dialog offers the cursor's month and year from either view and the three workday filters, `On-site days only` by default; nothing is saved.
- [x] The file holds one independent, transparent, all-day event per matching Monday to Friday of exactly the chosen period, classified only by `WorkSchedule`, for both schedule types.
- [x] RFC 5545 structure, UTF-8, CRLF, TEXT escaping, folding, random UIDs, UTC `DTSTAMP`, and exclusive `DTEND` are verified on the actual octets.
- [x] A choice without matching workdays, or a period outside the years 0001 to 9999, creates no file.
- [x] The snapshot is captured before the options; pending settings, saves in progress, navigation, and theme changes do not change the file; exporting changes no state or configuration.
- [x] The save dialog rules and the safe, owner-only publication of RF-13 apply to iCalendar files; PDF export and About are unchanged.
- [ ] Manual graphical verification and a manual import into a calendar application (section 9.4) in a desktop session.

Acceptance criteria for RF-16 (post-MVP, included in the published version 0.2.0; see 11.22):

- [x] `View → Language` holds `English` and `Español`; the whole interface, both calendars, the dialogs, About, and both exports are shown in the chosen language, English by default whatever the host's locale.
- [x] Switching is immediate and in place, keeps every state and pending setting, and saves only the language; the saved language is restored at startup.
- [x] Missing or invalid language values give English without invalidating the cycle or theme or rewriting the file; `Generate`, `Reset`, and theme saves keep the language.
- [x] A failed switch keeps the previous language and saves nothing; a failed save keeps the language for the session and can be retried.
- [x] Exports keep the language they began in, as do their suggested names (RF-23); `PRODID`, saved values, and the schedule rules are the same in both languages.
- [x] Both bundles are in the executable JAR, unfiltered; the packaged runtime shows Spanish standard Swing texts.
- [ ] Manual graphical verification (section 9.4) in a desktop session, in both languages.

Acceptance criteria for RF-17 (post-MVP, included in the published version 0.3.0; see 11.25 and 11.26):

- [x] Holidays are registered, changed, and removed by hand, saved only by `Apply`, and restored at startup.
- [x] A start chosen in either calendar and a number of days give the dates and measures of the worked examples at once, without writing.
- [x] One plan is saved, replaced, restored, and deleted explicitly; simulations are never saved.
- [x] The work cycle, its colors, weekly selection, `Generate`, and `Reset` behave as before, and the planner works without a cycle.
- [x] Both exports include the vacation and holidays shown, from a snapshot; the work schedule alone gives the file of RF-15.
- [x] The search is bounded and deterministic, and changes only the simulation.
- [x] Both languages and themes, keyboard selection, and the minimum window size are covered by automated tests.
- [x] Follow-up manual checklist of the planner in a desktop session, confirmed by the maintainer (scope in section 11.26).
- [ ] The rest of the manual verification of section 9.4, including a manual import of an exported file into a calendar application.

Acceptance criteria for RF-18 (post-MVP, included in the published version 0.4.0; see 11.28 and 11.36):

- [x] 100% on-site and 100% remote are applied without a reference, saved, and restored at startup, where the planner is shown.
- [x] Neither calendar nor export shows a work cycle with them, and on-site measures and searches are not offered.
- [x] The last applied hybrid cycle can be recovered, also after a restart, until `Reset` or another cycle replaces it, and is never shown as active before `Generate`.
- [x] Files of versions 1 and 2 load as before and are not rewritten at startup.
- [x] The behavior with a hybrid cycle and without a schedule is unchanged, covered by the existing tests.
- [ ] Manual graphical verification in a desktop session (checklist in section 11.28).

Acceptance criteria for RF-19 (post-MVP, included in the published version 0.4.0; see 11.29 and 11.36):

- [x] The reference week is selected in the annual view with the mouse and the keyboard, for both hybrid types, and is the same in the monthly view.
- [x] Hover and selection mark the whole week across months, without marking empty slots or covering other marks.
- [x] The planner still chooses single dates, and a type that is not hybrid selects no week.
- [x] `Generate`, `Reset`, the configuration file, and the exports behave as before.
- [ ] Manual graphical verification in a desktop session (checklist in section 11.29).

Acceptance criteria for RF-20 (post-MVP, included in the published version 0.4.0; see 11.30 and 11.36):

- [x] The wheel over the calendar shown goes to the previous or next month or year, in both planning modes, without focus or modifier keys.
- [x] Every component of the calendars gives one step, and nothing outside them or in the hidden view gives any.
- [x] In Annual the wheel changes the year without scrolling, and the scroll bar and the keyboard still scroll.
- [x] Small, large, and fast movements are bounded, and nothing moves after the gesture.
- [x] No schedule, setting, selection, vacation, or file changes.
- [ ] Manual verification with a real wheel and a touchpad (checklist in section 11.30).

Acceptance criteria for RF-21 and RF-22 (post-MVP, included in the published version 0.4.0; see 11.31 and 11.36):

- [x] Public holidays and company days off are apart in the dialog, storage, measures, marks, and exports, and each date is excluded once from the vacation.
- [x] Days are added, changed, and removed by hand in both categories, one by one or as a range, and saved together by `Apply`.
- [x] A local file or pasted text gives a bounded preview of its whole-day and yearly events; nothing registered is replaced, and nothing is saved before `Apply`.
- [x] What is not certain is left out with its reason, and a broken or oversized calendar is refused.
- [x] Existing files work unchanged, and failed saves, repeated imports, and cancellations change nothing.
- [x] Both languages and themes, both views and modes, all schedule types, and no schedule.
- [ ] Manual verification on a desktop (checklist in section 11.31).

Acceptance criteria for RF-23 (post-MVP, included in the published version 0.4.0; see 11.32 and 11.36):

- [x] The suggested name tells the mode the export started in, its language, and its period, in both formats and in the iCalendar options, and can be changed.
- [x] Each published file, and nothing else, is confirmed once with its real path, next to the message on the status line.
- [x] Nothing is opened unless the user asks for it; an unsupported or failed request is told in the confirmation and never as a failure of the export.
- [x] Requests to the desktop block neither the window nor the file executor.
- [x] The confirmation shows its message and an ordinary path without scrolling, whenever the system tells its title bar.
- [x] `Show in folder` selects the exported file where the desktop offers it, and never says so when only the folder was opened.
- [x] Eligibility, content, safe publication, configuration, and dependencies are unchanged.
- [ ] Manual verification on a desktop (checklist in section 11.32).

Acceptance criteria for RF-24 (post-MVP, included in the published version 0.4.0; see 11.33 and 11.36):

- [x] No control or text of the main window is cut in either language, theme, mode, or view, at any size and at 100% to 200% scaling; what does not fit is reached by scrolling.
- [x] Settings, toolbar, legend, and summary move in whole groups, and applying, navigating, and selecting move nothing.
- [x] The dialogs fit the usable screen, with their final buttons always in view, and keep what was entered.
- [x] Changes of language, theme, and size keep every pending and active state.
- [x] Each concept has one name in each language; both bundles have the same keys and arguments.
- [x] Schedule rules, export contents apart from the two legend names, configuration, and dependencies are unchanged.
- [ ] Manual verification on a desktop (checklist in section 11.33).

Acceptance criteria for RF-25 (post-MVP, included in the published version 0.4.0; see 11.34 and 11.36):

- [x] A new vacation starts today or later; a new reference is a week with a workday left, and a new single-day schedule has its on-site day ahead.
- [x] No way of navigating reaches an earlier month or year; Annual keeps the twelve months of the current year.
- [x] Work modes are shown, counted, searched, and exported only from today and the reference on, with the phase of the cycle unchanged.
- [x] Saved cycles with a past reference and vacations in progress are kept as they are, and nothing is written when the date changes.
- [x] Unknown on-site days are never shown or compared as zero.
- [x] Both exports use one captured day, and hold no past event, mark, or work mode.
- [x] Configuration format, dependencies, and the behavior of RF-18 are unchanged.
- [ ] Manual verification on a desktop (checklist in section 11.34).

Acceptance criteria for RF-26 (post-MVP, included in the published version 0.4.0; see 11.35 and 11.36):

- [x] The values are those of the month or year shown, for both hybrid types, without adjacent months, past dates, dates before the reference, registered days, and saved vacation days.
- [x] Each week is on-site, remote, or neither, and counted once in the period.
- [x] The total and the percentages follow from the two day counts, and no cycle is told from no days.
- [x] Only what is applied and saved changes them, at once, and showing them writes nothing.
- [x] They are whole in both languages and themes, at any size and at 100% to 200% scaling.
- [x] The summary of the planner, exports, configuration, and dependencies are unchanged.
- [ ] Manual verification on a desktop (checklist in section 11.35).

## 11. Incremental development plan

The original MVP was developed in eight phases ordered by dependency. The completed phases below are retained as historical milestones; later iterations extend their initial scope. Each phase must produce a verifiable increment and keep the project buildable. Business logic will be implemented and tested before connecting it to Swing; persistence will be integrated once the interaction flow works in memory.

This plan organizes the already defined requirements; it does not introduce new functionality or modify the acceptance criteria in section 10. Intermediate phases may lack features planned for later phases and do not constitute the finished MVP by themselves.

### 11.1. Phase 1 — Project initialization and review

**Objective:** establish a reproducible Maven foundation on the existing repository.

**Tasks:**

- [x] Review `AGENTS.md`, this specification, the file tree, the POM, and Git status before modifying code.
- [x] Verify that Maven uses JDK 25 and configure `maven.compiler.release=25`, UTF-8, and JAR packaging.
- [x] Review Maven plugin versions and test configuration; use Java 25-compatible versions and JUnit Jupiter as a test dependency.
- [x] Preserve the existing namespace, `LICENSE` (MIT), `.gitignore`, README, and any prior user work. Include MIT metadata in the POM.
- [x] Establish the standard `src/main/java` and `src/test/java` structure, with the necessary packages as classes are implemented.
- [x] Review Maven archetype sample code and remove or replace it when no longer needed; do not delete existing functional code.

**Deliverable:** base Maven project with reproducible build and test configuration.

**Acceptance criteria:** `mvn -version` identifies Java 25; `mvn clean verify` completes successfully; there are no external runtime dependencies or license changes. Record any environmental obstacles.

### 11.2. Phase 2 — Domain model and cycle calculation

**Objective:** implement the calculation engine independently of the UI and storage.

**Tasks:**

- [x] Implement `WorkMode` with `REMOTE` and `ON_SITE`.
- [x] Implement `WorkSchedule` as an immutable model and validate the Sunday reference, counts between 1 and 52, and non-null query dates.
- [x] Implement the algorithm in section 5 with `LocalDate`, `ChronoUnit.WEEKS`, and `Math.floorMod`.
- [x] Implement unit tests T01–T16, including 3×1 and 2×2 patterns, boundaries, dates before and after the reference, and year transitions.

**Deliverable:** functional domain, without Swing or I/O dependencies, accompanied by its tests.

**Acceptance criteria:** T01–T16 and `mvn clean verify` pass; the reference always identifies the first on-site week and calculation works in both directions without storing histories.

**Associated requirements:** RF-02, RF-03 (validation and calculation), section 5, RNF-04, RNF-05, and RNF-07.

### 11.3. Phase 3 — Monthly calendar model

**Objective:** generate dates and week identities without depending on graphical components.

**Tasks:**

- [x] Represent the visible month with `YearMonth` and generate exactly 42 consecutive dates, starting from the Sunday preceding or coinciding with the first day of the month.
- [x] Identify each row by its actual Sunday and distinguish days of the visible month, adjacent days, and weekends.
- [x] Extract a helper class only if it facilitates reuse and testing; do not duplicate domain logic.
- [x] Verify navigation between months and years and cover T17–T20 with automated date logic tests.

**Deliverable:** calendar generation logic testable without a graphical environment.

**Acceptance criteria:** all weeks have seven dates from Sunday to Saturday; months with 28 to 31 days, leap years, and weeks shared between months or years are represented correctly. Tests from previous phases and T17–T20 pass.

**Associated requirements:** RF-04, RF-06 (dates), section 6.3, RNF-04, and RNF-07.

### 11.4. Phase 4 — Base UI and neutral calendar

**Objective:** provide an initial executable Swing window and a navigable monthly calendar, without applying a work cycle yet.

**Tasks:**

- [x] Implement `Main`, `MainFrame`, and `CalendarPanel` respecting the responsibilities in section 7.
- [x] Create the window on the EDT and build panels using standard layout managers, without absolute positions.
- [x] Display the six-row, seven-column grid with English headers from `Sun` to `Sat`, dates, and muted adjacent days.
- [x] Display Saturday and Sunday with neutral styling and today's indicator independently of work mode.
- [x] Implement `Previous month`, `Next month`, and `Today`; display the current month at startup in this intermediate version.
- [x] Check behavior when resizing and maximizing the window and verify that visible text is in English.

**Deliverable:** initial Swing application, neutral calendar, and functional navigation.

**Acceptance criteria:** the application starts and allows navigation without errors; the grid retains its 42 cells and adapts to the window; weekends appear visually disabled. If no graphical environment is available, record the manual check as pending without claiming it was performed.

**Associated requirements:** RF-01 (initial view), RF-04, RF-05 (neutral styles and today), RF-06, RNF-03, RNF-06, and RNF-09.

### 11.5. Phase 5 — Weekly selection and visual interaction

**Objective:** select an entire week as the pending reference, without individual date selection.

**Tasks:**

- [x] Implement subtle hover over all seven cells of a row and avoid flickering when moving between child components.
- [x] Implement persistent single row selection using clicks and keyboard, with a style distinct from hover.
- [x] Allow interaction from any cell in the row, including Saturday and Sunday, without changing their non-working status.
- [x] Display the selected week and its range in English (now labeled `First on-site week`); identify selection using `LocalDate`, not row index.
- [x] Preserve selection during navigation; restore its highlight when returning to a view containing it and clear only hover when rebuilding the grid.
- [x] Verify T21–T23 and keyboard navigation; automate state checks that can be isolated from Swing and perform visual checks manually.

**Deliverable:** calendar with full-week selection, independent of the applied cycle.

**Acceptance criteria:** clicking any day of a row produces the same Sunday reference; hover and selection are distinguishable and do not cancel each other; selection persists between months. No date field or DatePicker exists.

**Associated requirements:** RF-02, RF-04, RF-05, RF-06, and RNF-09.

### 11.6. Phase 6 — Cycle configuration and domain integration

**Objective:** complete the functional in-memory work-cycle flow before integrating the local file.

**Tasks:**

- [x] Add the `Remote weeks` and `On-site weeks` spinners, with initial values of 3 and 1 and integer validation from 1 to 52.
- [x] Add `Generate`, `Reset`, the English legend, and active cycle information.
- [x] Separate pending configuration, selection, and active `WorkSchedule`; editing controls or selecting another week must not automatically recalculate the cycle.
- [x] When generating with valid data, provisionally apply the new cycle in memory and redraw the calendar without changing the visible month.
- [x] Display remote/on-site colors only from Monday through Friday; preserve weekend, selection, hover, adjacent-date, and today indicator styles.
- [x] Implement in-memory reset, restoring 3×1 with no selection or active cycle and returning to the current month.
- [x] Verify the in-memory state portion of T24, T25, invalid inputs, and navigation in both directions with active cycles.

**Deliverable:** complete functional visualization and calculation flow in memory, suitable for an intermediate demonstration.

**Acceptance criteria:** 3×1 and 2×2 patterns are generated by selecting a single week; pending edits do not change work-mode colors until `Generate`; reset returns the view to the initial state. Persistence and its guarantee of saving before applying must be completed in phase 7; this intermediate version does not yet fully satisfy RF-03, RF-07, or RF-08.

**Associated requirements:** RF-02, RF-03, RF-05, RF-06, and RF-07 (in-memory portions).

### 11.7. Phase 7 — Local persistence and cycle restoration

**Objective:** preserve and recover the last valid cycle through the configuration file, with safe error handling.

**Tasks:**

- [x] Implement `ScheduleConfigStore` (renamed `ApplicationConfigStore` in 11.11) with an injectable path, `java.util.Properties`, `java.nio.file`, and `schemaVersion=1`.
- [x] Create the directory and initial file when absent, and validate the loaded configuration according to RF-08.
- [x] Integrate restoration of spinners, reference, and active cycle at startup; display the current month and do not require `Generate`.
- [x] Replace the provisional in-memory application from phase 6 with the definitive flow: validate, save, and only after success apply the cycle or reset the state.
- [x] Write through a temporary file and safe replacement; preserve the previous cycle and report errors without silently overwriting invalid configurations during loading.
- [x] Perform I/O off the EDT and update the UI on the EDT; prevent simultaneous save and reset operations, and avoid saving pending changes or navigation.
- [x] Implement T26–T31 using temporary directories and complete verification of T24 regarding the file.

**Deliverable:** application integrated with local storage at `~/.hybrid-work-calendar/config.properties` and persistence tests.

**Acceptance criteria:** first startup creates the configuration; restarting restores the last cycle; a persisted reset does not revive the previous cycle; read or write errors are reported according to RF-08; pending and active states are not confused. Tests do not modify the user's actual home directory.

**Associated requirements:** RF-01, RF-03, RF-07, RF-08, RNF-02, RNF-03, and RNF-08.

### 11.8. Phase 8 — Comprehensive verification and documentation

**Objective:** complete the MVP by checking all requirements and providing reproducible instructions for users and contributors.

**Tasks:**

- [x] Run `mvn clean verify` with Java 25 and review the results of all automated tests and regressions from previous phases.
- [x] Perform the manual verification in section 9.4 on a graphical desktop when available and record results and pending checks.
- [x] Review the acceptance criteria in section 10, the conventions in `AGENTS.md`, and the absence of external runtime dependencies.
- [x] Verify that the generated JAR can run with the required JDK and document the actual launch command in the README.
- [x] Update the README with description, requirements, build, tests, execution, calendar usage, example patterns, MIT license, and local file location/format/recovery.
- [x] Review the final diff: avoid generated files, personal configuration, unrequested changes, or out-of-scope features.

**Deliverable:** verifiable MVP, source code, tests, and usage and development documentation.

**Acceptance criteria:** all criteria in section 10 are met; automated tests pass; visual checks have been performed or are clearly identified as pending. Do not declare the MVP fully validated while mandatory checks remain pending or defects violate requirements.

**Status:** completed. The MVP, together with the subsequent iterations in sections 11.10 through 11.15, was published as version 0.1.0 (section 11.14).

### 11.9. Workflow and progress control

Apply these rules together with `AGENTS.md`:

1. Before starting a phase, review the actual repository state and the previous phase's criteria. If a task is already implemented correctly, verify it rather than rewriting it.
2. Present the objective, tasks, and affected files for the requested phase. Resolve material contradictions before implementation.
3. Implement only the scope of the authorized phase, including its tests. Do not introduce later features ahead of schedule except for minimal adjustments necessary to maintain architecture and buildability.
4. Run `mvn clean verify` upon completing the phase, along with the relevant specific checks. Do not present unexecuted tests as successful.
5. Report what was implemented, which files changed, which tests were run and their results, which criteria are met, and which limitations or tasks remain pending. Check boxes in this plan only when tasks have been completed and verified.
6. Present the increment for user review before proceeding to the next phase, unless the user explicitly authorizes multiple phases in one task. Do not commit or push without authorization, according to `AGENTS.md`.

A phase is considered closed when its deliverables and criteria are satisfied and the user has authorized proceeding. If a blocker prevents verifying a criterion, document it and leave it pending; do not conceal it or remove tests to obtain a successful build.

### 11.10. Post-MVP iteration — Light and dark theme support

**Objective (historical, before RF-10):** offer `Light` and `Dark` themes and switch between them at runtime without altering state or cycle configuration (RF-09), as the foundation of a future preferences system.

**Tasks:**

- [x] Stage 1: `ApplicationTheme` enum, installation of both themes in `Appearance`, `FlatDarkLaf.properties`, and validation of both themes' defaults, with tests.
- [x] Stage 2: dark palette with hover, pressed, focus, adjacent-day, no-cycle, message, and overlay states; contrast validated according to RNF-09; light theme unchanged.
- [x] Stage 3: runtime switching with presentation refresh of custom components, state preservation, and failure recovery, with component and state tests.
- [x] Stage 4: `View → Appearance` menu bar with mutually exclusive options synchronized with the installed theme; minimum window size includes menu bar height to avoid clipping the calendar.
- [x] Stage 5: complete test suite, graphical verification of both themes, repeated changes, scales and sizes, executable JAR, and documentation.

**Acceptance criteria (at this iteration; startup now follows RF-10):** starts with the existing light theme; both themes are selected through `View → Appearance` and switch without restarting; all components adopt the theme without residual colors; state and pending settings are preserved; `Reset` does not change the theme; switching does not modify the saved cycle; repeated changes are stable; both themes are usable at supported sizes; tests pass and the JAR works.

**Outside this iteration's scope:** persistence of the theme or other preferences, system theme detection, a `System` option, additional themes, theme editors, and preferences dialogs.

### 11.11. Post-MVP iteration — Appearance preference persistence

**Objective:** save the selected theme and restore it at startup (RF-10), without altering the work cycle or existing behavior.

**Tasks:**

- [x] `ThemePreference` in `config`; `ApplicationTheme` maps each value to its look and feel.
- [x] `ScheduleConfigStore` becomes `ApplicationConfigStore`: reads the theme with the cycle and saves the cycle or theme by reading the current file and preserving the rest; `ConfigLoadResult` reports the theme and its warning.
- [x] Startup: one-time load off the EDT, installation of the saved theme before creating the window, and `Light` fallback.
- [x] Theme saving after a successful change, without redundant writes, with retry and error messages in English; operations serialized in the existing executor.
- [x] Persistence, startup, and dynamic switching tests; verification in the actual window from the JAR; documentation.

**Acceptance criteria:** the last saved theme is restored without flickering; `Light` remains the default; switching themes does not modify the cycle; `Generate` and `Reset` preserve the theme; older files continue to work; persistence errors are handled; rapid changes do not lose configuration; I/O does not block the EDT.

**Out of scope:** additional themes, system theme detection, custom colors, preferences window, and persistence of window size or position and the last visited month.

### 11.12. Post-MVP iteration — Visual identity and application icon

**Objective:** establish the official Hybrid Work Calendar icon (a calendar with a house in a green section representing remote work and an office building in an orange section representing on-site work), integrate it into the window, and prepare its resources for future packaging, without changing functionality.

**Tasks:**

- [x] Original editable SVG (`app-icon.svg`) and simplified 16-pixel version (`app-icon-16.svg`), with the palette `#263548`, `#F8FAFC`, `#64748B`, `#48A879`, `#DB9147`, and `#FFFFFF`, without text, images, or external references.
- [x] Transparent PNGs at 16, 32, 48, 64, 128, 256, and 512 pixels, rendered from the SVGs.
- [x] `ApplicationIcons` and `Window#setIconImages` in `MainFrame`, with tolerance for missing or invalid resources.
- [x] Tests for existence, dimensions, transparency, palette, self-contained SVGs, and loading with missing or invalid resources, without windows.
- [x] README header with the icon and documentation of resources and their regeneration.

**Acceptance criteria:** the house and building are recognizable at 16 and 32 pixels as well; the icon is the same in both themes; resources are included in the JAR; no dependencies are added; tests pass.

**Out of scope:** `.ico` and `.icns` files, `jpackage`, installers, `.desktop` files, splash screen, About window (added later as RF-14, see 11.20), system tray icon, and changes to the calendar palette.

### 11.13. Post-MVP iteration — Native packaging and operating system integration

**Objective:** install, run, and uninstall Hybrid Work Calendar on Ubuntu and Debian-based distributions as a conventional desktop application, without requiring Java or Maven from the user and without changing its behavior.

**Decisions:**

- JDK tools: `jpackage` (application image and `.deb` package) with the runtime it creates by default using `jlink`. The project remains without `module-info.java` or Maven plugins for `jpackage`; `mvn clean verify` does not require packaging tools.
- Bash scripts in `packaging/linux/` (`build-app-image.sh`, `build-deb.sh`, and `common.sh`): run `mvn clean verify`, read the version from `target/maven-archiver/pom.properties`, copy only the shaded JAR (verified to contain FlatLaf) into `target/jpackage/input`, and place all results in `target/jpackage/`. They do not require root or install anything.
- Package version: Maven version with the first `-` converted to `~` (and subsequent ones to `.`): `0.1.0-SNAPSHOT` → `0.1.0~SNAPSHOT`, earlier than `0.1.0` according to Debian; a stable version is unchanged.
- Metadata: application `Hybrid Work Calendar`, package `hybrid-work-calendar`, vendor `LRSegura`, MIT license, section `utils`, categories `Office;Calendar;` (only one main category, to avoid duplicating the entry in categorized menus), repository website. No invented maintainer email: `DEB_MAINTAINER_EMAIL` allows specifying it; otherwise, the `jpackage` default remains.
- `jpackage` `.desktop` entry, customized through `--resource-dir` only to add `Keywords` and `StartupWMClass`. AWT names the X11 window class after the main class (`com-github-lrsegura-hybridworkcalendar-Main`, verified with `xprop` in the packaged application); without that key, GNOME does not associate the window with the launcher. No reflection on internal APIs is used.
- Icon: `app-icon-512.png` for the launcher (`--icon`); the window retains `ApplicationIcons` and `setIconImages()`.
- Installation and uninstallation do not touch `~/.hybrid-work-calendar/config.properties`.

**Out of scope:** Windows and macOS installers, RPM, AppImage, Flatpak, Snap, GraalVM Native Image, automatic updates, code signing, automated release publication (added later in 11.14), runtime size reduction, and functional or UI changes.

### 11.14. Post-MVP iteration — Continuous integration and release preparation

**Objective:** automatically build and test each change, and generate, verify, and publish each release's files to GitHub Releases from a manually created tag, without changing the application.

**Decisions:**

- `ci.yml`: pushes to `main` and `feature/**`, pull requests to `main`, and manual execution; Ubuntu 24.04, Temurin 25 with Maven caching (`actions/setup-java`), `mvn --batch-mode --no-transfer-progress clean verify` (headless tests), read-only permissions, concurrency per branch or pull request that cancels obsolete runs except on `main`. No packaging or publication. Actions pinned to commit SHA.
- `release.yml`: runs on `v*` tags (publishes), manually (dry run, with an optional tag to validate), and on pull requests that change packaging, `pom.xml`, `CHANGELOG.md`, or the workflow itself (dry run). Three jobs: `validate` (tag, version, and commit on `main`), `build` (tests, release files, verification, notes, artifact), and `publish` (the only one with `contents: write`, only for a pushed tag). The release is published as a draft with all files and made public afterward; it does not replace existing releases. Uses `GITHUB_TOKEN` without a personal token.
- Maven is the single source of version information (read with pinned `maven-help-plugin` 3.5.1). The tag must be `v<MAJOR>.<MINOR>.<PATCH>` without leading zeros or suffixes, matching the POM version without `v`; `-SNAPSHOT` and malformed tags are rejected, and a `## [<version>] - YYYY-MM-DD` entry with a valid date is required in `CHANGELOG.md`. The build does not modify the POM or create tags.
- `packaging/release/` reuses scripts from `packaging/linux/` and copies each result outside `target/` before the next `mvn clean`. Files: `hybrid-work-calendar_<version>_<architecture>.deb`, `hybrid-work-calendar_<version>_linux_<architecture>.tar.gz` (intact `Hybrid Work Calendar/` directory from `jpackage`), `hybrid-work-calendar-<version>.jar` (the same JAR contained in the `.deb`), and `SHA256SUMS`; architecture from `dpkg --print-architecture`.
- `CHANGELOG.md` in Keep a Changelog format, with `Unreleased` and the planned 0.1.0 entry; release notes are generated from it.

**Tasks:**

- [x] CI workflow and release workflow with validation, dry run, and protected publication.
- [x] Scripts for generation, verification, version validation, and release notes.
- [x] `CHANGELOG.md` and README documentation (CI, automation, versioning, local build, download, installation, portable archive, JAR, checksums, and release procedure).
- [x] Local validations: build, rejection of mismatched tags, SNAPSHOT and malformed tags, files and checksums for a simulated 0.1.0 release, packaging failure, preservation of files, and build failure when a test fails.
- [x] Verify CI execution and the release dry run in GitHub Actions: CI on push and pull request #7, and dry run for pull request #7 (files generated and verified on the runner, publication skipped). To achieve this, the runner installs DejaVu fonts, Maven retries downloads rate-limited by Maven Central (HTTP 429), and spinners use the common control height with any font.
- [x] First release `v0.1.0`, created manually by the project maintainer: tag `v0.1.0` on the `main` commit that sets version 0.1.0, release workflow completed, and GitHub Release published on 2026-12-14 with the `.deb`, `.tar.gz`, JAR, and `SHA256SUMS`.

**Out of scope:** automatic version increments, release bots, prereleases (`-rc`), artifact signing, publication in APT repositories, and Windows and macOS installers.

### 11.15. Post-MVP iteration — Hardening before the first release

**Objective:** complete release infrastructure before publishing 0.1.0, without changing the application, the POM version, or the 0.1.0 entry in `CHANGELOG.md`.

**Decisions:**

- `release-notes.sh` preserves changelog extraction: a SNAPSHOT version uses the entry for the version it leads to and, if that contains no changes, `Unreleased`. If neither documents changes, the SNAPSHOT version (development build, for example immediately after publishing a release) generates notes with the text `No changes documented yet. This is a development build.`. A stable version without changes in its own entry still fails and never uses `Unreleased`. Tag, version, date, file, and publication validations remain unchanged.
- `packaging/release/test-release-notes.sh`: Bash regression tests that copy the script and `common.sh` into a temporary project with its own `CHANGELOG.md` (SNAPSHOT and stable, with and without changes, empty entry, stable with changes only in `Unreleased`, and missing version file). They do not read or modify the actual `CHANGELOG.md`. CI runs them as a step in the `Build and test (JDK 25)` job so that the required check covers them.
- `.github/dependabot.yml` (version 2): only the `github-actions` ecosystem in `/`, weekly on Mondays at 09:00 (`America/Santo_Domingo`), at most five open pull requests and commit prefix `ci`. Dependabot keeps actions pinned to SHA and updates the version comment. Maven updates and automatic merging are not configured: each pull request is reviewed and must pass CI.
- Recommended protection for `main` (repository setting in GitHub, not a file): required pull request with resolved conversations, required `Build and test (JDK 25)` check with the branch up to date, no force pushes or deletion, and no exceptions. Required approvals can be added when there is more than one maintainer.

**Tasks:**

- [x] Release notes for development builds without documented changes, with regression tests in CI.
- [x] Dependabot configuration for GitHub Actions.
- [x] Documentation in README, AGENTS.md, and this specification.
- [x] Check `main` protection: on 2026-12-14 the GitHub API showed the `Protect main` ruleset active on the default branch, without exceptions, with deletion and force pushes blocked, a required pull request (0 approvals, resolved conversations), and the required `Build and test (JDK 25)` check with the branch up to date.
- [x] Verify CI execution in GitHub Actions with the new step: 10 out of 10 checks and 405 tests in pull request #8.
- [ ] Verify the first Dependabot run (as of 2026-12-14 no Dependabot pull request was present; this alone does not establish whether the scheduled check ran).

**Out of scope:** Maven dependency updates, automatic merging, application changes, and publication of 0.1.0.

### 11.16. Start of development version 0.2.0

**Objective:** prepare the repository for the next development cycle after publishing 0.1.0, without changing the application, workflows, `v0.1.0` tag, or its GitHub Release.

**Tasks:**

- [x] POM version `0.2.0-SNAPSHOT`, without dependency or plugin changes.
- [x] `CHANGELOG.md`: Dependabot and development release-note entries, already included in 0.1.0, move to its entry; `Unreleased` is empty and its link compares `v0.1.0` with `HEAD`.
- [x] README and AGENTS.md: development build files (`0.2.0-SNAPSHOT`, `0.2.0~SNAPSHOT`) and release procedure examples for the next version; download instructions continue to describe the published version 0.1.0.

At that time, the contents of version 0.2.0 were not defined: any new functionality required an explicit user request (section 12). They were later requested as RF-11 to RF-16 (sections 11.17 through 11.22) and published in 0.2.0 (section 11.23).

### 11.17. Post-0.1.0 iteration — One on-site day every four weeks

**Objective:** add the single-day schedule type (RF-11) while preserving the configurable weekly cycle, existing configurations, and all other behavior. No version change, release, or packaging change.

**Decisions:**

- Domain: `ScheduleType` enum; `WorkSchedule` keeps the weekly constructor and adds `singleDayEveryFourWeeks`; type-specific getters throw for the other type. No strategy hierarchy for two variants.
- Persistence: schema version 2 with `scheduleType` and `onSiteDay`; version 1 remains readable and is migrated only by an explicit `Generate` or `Reset` (RF-08).
- UI: `Schedule type` and `On-site day` combo boxes in the existing settings section; the fields of the other type are hidden. The single-day label is `One on-site day every 4 weeks`, shorter than the proposed `… every four weeks`, for the layout; the tooltip gives the full explanation.
- Minimum window width 1000 (previously 720, the same as the initial width) so that the settings stay on one row at the minimum size, also with wider fonts such as DejaVu Sans (section 6.2).

**Tasks:**

- [x] Domain type, construction, 28-day classification, equality, and tests (T32–T35), with weekly regressions unchanged.
- [x] Configuration store: version 1 and 2 reading, mode-specific validation and saving, migration, stale-key removal, theme preservation, and tests (T38, T39).
- [x] UI: selectors, conditional controls, validation, pending hints, summaries, restoration, `Reset`, layout at the minimum size, and tests (T36, T37, T40, layout and theme tests).
- [x] Documentation: this specification, `AGENTS.md`, `README.md`, and `CHANGELOG.md`.
- [ ] Manual graphical verification (section 9.4) in a desktop session.

**Out of scope:** multiple on-site weekdays, configurable recurrence intervals for this type, user-defined daily schedules, holidays and exceptions, schedule history, annual view, exports, notifications, new themes, and packaging or release changes.

### 11.18. Post-0.1.0 iteration — Annual calendar view

**Objective:** add the annual overview (RF-12) next to the monthly calendar, for both schedule types, without changing the domain rules, the configuration file, the monthly interactions, or the theme support. No version change, release, or packaging change.

**Decisions:**

- No new domain class: the twelve grids come from `CalendarMonth` and every work mode from `WorkSchedule`; the UI does not reimplement any recurrence.
- UI: `CalendarView` enum, `CardLayout` central area, and `AnnualCalendarPanel` with `CompactMonthPanel` and `CompactDayCell` (a `JLabel`, lighter than the interactive `DayCell`). `MainPanel` keeps the only active, pending, and navigation state; its visible `CalendarMonth` is the cursor of both views. The annual view is refreshed only while visible, and when it is shown.
- Layout: four columns by three rows at the initial size; vertical scrolling, and fewer columns when four do not fit, in the annual area only. The minimum window size is unchanged. Compact cells have no vertical padding and the rows a 1-pixel gap so the year fits at the initial size with the regular text size.
- Theme: no new colors; new shared style classes (`viewToggle`, `monthHeading`, `compactDayName`, `compactDayNumber`, `compactTodayNumber`) and the `compactCellArc` size, checked by `CalendarStyle.requireDefaults()`.
- Guidance: in Annual without a selected week, the status hint and tooltips tell the user to open a month; no default reference is created.

**Tasks:**

- [x] Annual panel, compact months and cells, layout and scrolling, theme refresh, and tests (T41, T42, layout and theme tests).
- [x] `MainPanel` integration: selector, cursor rules, `Today`, opening months, legend, guidance, `Generate` and `Reset` from Annual, and tests (T43–T45).
- [x] Documentation: this specification, `AGENTS.md`, `README.md`, and `CHANGELOG.md`.
- [ ] Manual graphical verification (section 9.4) in a desktop session.

**Out of scope:** exports, printing, statistics or totals, events, holidays and exceptions, alerts, localization, other schedule types, schedule history, a direct year input, new preferences, new dependencies, and notifications.

### 11.19. Post-0.1.0 iteration — PDF export

**Objective:** export the month or year shown, with the active schedule, as a one-page PDF document (RF-13), for both schedule types and both views, without changing the domain rules, the configuration file, or the existing interactions. No version change or release.

**Decisions:**

- Dependency: Apache PDFBox 3.0.8, the latest 3.x release, and its required runtime dependencies (`pdfbox-io`, `fontbox`, `commons-logging`), authorized for this feature only. No other library.
- Fonts: the standard Helvetica and Helvetica-Bold fonts, not embedded, which every PDF reader provides. PDFBox's default font mapper would scan the system fonts and write a cache file in the user's home on first use; `BundledFontMapper` replaces it with the Liberation Sans font shipped inside PDFBox, used only for internal metrics, so export reads no system font and writes nothing but the chosen document.
- Layout: monthly cells with text labels and annual cells with `R`/`O` marks, so that the document reads without color; fixed sizes checked to fit the page (`IllegalStateException` otherwise), never shrunk except for the schedule lines.
- Snapshot: `MainPanel.exportRequest()` gives the period shown and the active schedule; `PdfExportAction` captures it before the dialog. Export shares the configuration executor, so a queued export runs after a save in progress, with the schedule captured before it.
- Files: write to a temporary file in the destination folder, then an atomic move for a confirmed replacement or a hard link for a new file, which exposes only the complete document and never replaces a file created meanwhile; no non-atomic fallback, which could expose a partial file or lose the existing document, so file systems without hard links cannot receive new exports. A temporary file that cannot be removed after publication is a warning, not a failure. (The first version published a new file with an exclusive creation followed by a copy, which could expose a partial document if interrupted; corrected before merging.)
- Packaging: the dependencies' license and notice files would overwrite one another in the executable JAR, so Shade leaves them out and identical copies are included from `META-INF/licenses/<artifact>/`, checked by `ThirdPartyLicensesTest`; their manifests and module descriptors are left out. The executable JAR grows from about 1.3 MB to about 5.1 MB.

**Tasks:**

- [x] `export` package: request, printed month, schedule description, page layout, exporter, safe file writing, and tests (T46–T48).
- [x] UI: `File` menu, `PdfExportAction`, Swing dialogs, `MainPanel` and `MainFrame` wiring, and tests (T49, T50, menu tests).
- [x] Build: dependency, Shade filters, license copies and notice (T51), release asset checks for PDFBox and its licenses.
- [x] Documentation: this specification, `AGENTS.md`, `README.md`, and `CHANGELOG.md`.
- [ ] Manual graphical verification (section 9.4) in a desktop session.

**Out of scope:** printing or print dialogs, PDF preview or opening the file (opening it was added later as RF-23), CSV, ICS (added later as RF-15), or other formats, custom periods, paper sizes, orientations, or styles, export preferences or history, password protection or PDF/A, statistics, and new schedule types.

### 11.20. Post-0.1.0 iteration — About dialog

**Objective:** identify the running build and its legal attribution in `Help → About` (RF-14), with links to the project and copyable system information, without changing the calendar, the configuration, the dependencies, or the version. No release.

**Decisions:**

- Build information: one Maven-filtered resource, `info/application-info.properties`, read once by `ApplicationInfo` at startup on the main thread. Not the JAR manifest, which a run from compiled classes does not have and which Shade merges from dependencies. Invalid or unresolved values are `Unknown` or fall back, and are logged.
- Package `info` for the build and runtime information, independent of Swing, the domain, and the configuration; `AboutPanel` is the testable content and `AboutDialog` only places and closes it.
- Browser and clipboard behind two small interfaces of `AboutPanel`, with production adapters over `Desktop` and the system clipboard that check support first (and, headless, never touch the platform); a link opens on a short-lived virtual thread, not the file executor.
- Expandable sections: borderless header buttons with FlatLaf's tree arrows, whose accessible state set reports `EXPANDABLE` and `EXPANDED` or `COLLAPSED`; messages in a non-editable, selectable text area so that an address or the report can be copied by hand.
- Appearance: four style classes in `FlatLaf.properties` (`aboutTitle`, `aboutSecondary`, `aboutBadge`, `aboutSection`) that reuse existing color keys; no new color key, so the theme files are unchanged.
- The release check verifies the build information in the executable JAR and in the application image's JAR.

**Tasks:**

- [x] Build: scoped resource filtering, Surefire properties with the expected versions, release asset checks.
- [x] `info` package and tests (T52, T53, T56).
- [x] UI: `AboutPanel`, `AboutDialog`, `Help` menu, `MainFrame` and `Main` wiring, and tests (T54, T55).
- [x] Documentation: this specification, `AGENTS.md`, `README.md`, and `CHANGELOG.md`.
- [ ] Manual graphical verification (section 9.4) in a desktop session.

**Out of scope:** update checks or notifications, telemetry or crash reports, automatic issue submission, build timestamps or commit hashes, a license text viewer, new artwork, new themes, preferences, and Windows or macOS packaging.

### 11.21. Post-0.1.0 iteration — iCalendar export

**Objective:** export the on-site days, remote days, or both of the cursor's month or year as an iCalendar file (RF-15), for both schedule types and both views, reusing the PDF export's request, file safety, and save dialog, without changing the domain, the configuration file, the dependencies, or the version. No release.

**Decisions:**

- Format: a small RFC 5545 writer in `export` with the Java standard library (`ICalendarContentWriter`): only the properties used, UTF-8, CRLF, folding, and TEXT escaping; no parser, recurrence, or iCalendar library.
- Events: one all-day event per workday, never a multi-day span or a recurrence rule, so every client shows the same dates; transparent, so they do not block availability; new random UIDs at each export, since the file is a snapshot and not a synchronization.
- Empty choices: an iCalendar file must hold a component, so the action refuses an empty choice before the save dialog and the exporter refuses it again before writing.
- Dates: an iCalendar `DATE` has four digits, so periods are limited to the years 0001 to 9999 in the request, without limiting navigation.
- Reuse: `CalendarExportRequest` gained the period's bounds and a file name with another extension; `ExportFiles` one extension rule for two extensions; the PDF action's save dialog loop moved to `ExportDestinations` with identical messages; `FileChooserExportDialogs` takes its title and filter.
- One export at a time across formats: `ExportGuard`, shared by both actions in `MainFrame` and told of schedule changes, replaces the PDF action's own busy flag (a PDF action created alone gets a guard of its own).
- The options are captured from a `Snapshot` (schedule, cursor, view) rather than a request, since the period is chosen in the dialog; options are per export and never saved.
- Appearance: two style classes (`optionsHeading`, `optionsHint`) that reuse existing keys; no new color.

**Tasks:**

- [x] Request, filter, writer, and exporter, with tests (T57–T60).
- [x] Shared file name rule, destination loop, file dialogs, and export guard, with the PDF tests unchanged.
- [x] Options panel and dialog, action, menu item, `MainPanel` and `MainFrame` wiring, and tests (T61, T62, menu tests).
- [x] Documentation: this specification, `AGENTS.md`, `README.md`, and `CHANGELOG.md`.
- [ ] Manual graphical verification and a manual import (section 9.4) in a desktop session.

**Out of scope:** subscriptions, synchronization, online calendar integrations, automatic import, alarms or notifications, recurrence rules, working hours, time zones, holidays or vacations, CSV export, new schedule types, export preferences or history, and Windows or macOS packaging.

### 11.22. Post-0.1.0 iteration — Internationalization (English and Spanish)

**Objective:** show the interface, its dialogs, and both exports in English or Spanish (RF-16), switched in place and restored at startup, without changing the domain, the schema version, the dependencies, or the version. No release.

**Decisions:**

- Texts: two UTF-8 `ResourceBundle` files loaded with no host fallback, and `Messages`, an immutable language-bound lookup passed explicitly (no global current language); month and weekday names in the bundles, so Spanish needs no JDK locale data.
- Re-rendering: status messages, configuration warnings, and file problems are kept as keys with typed arguments (`LocalizedMessage`, `LocalizedReason`) and rendered when shown, so a switch shows them again in the new language, and identity comparisons replace text comparisons for save errors.
- In place: `MainFrame` applies a language to the actions, the panel, and the menu bar; selectors keep their enum models and change renderers only, so no action fires.
- Standard dialogs: the component and `UIManager` default locales are set on the EDT, also after a theme change; the JVM's default locale is never changed.
- Exports: the language is part of the export snapshot; the PDF keeps the standard Helvetica fonts, whose WinAnsi encoding holds the Spanish characters used.
- Persistence: an optional `language` entry like `theme`, with its own save; saves report the preferences they leave in the file (`SavedPreferences`), so a cycle save cannot pass a failed language save for durable.
- Startup: an unusable Spanish bundle falls back to English; an unusable English bundle stops with an error.

**Tasks:**

- [x] `i18n` package and bundles, with tests (T63).
- [x] Configuration language, load warnings as messages, and tests (T64, T65).
- [x] Localized calendars, settings, status, menus, actions, dialogs, About, and language switching, with tests (T66–T68, T70).
- [x] Localized PDF and iCalendar exports, with tests (T69).
- [x] Release checks for both bundles; a Spanish smoke test with the packaged runtime's modules.
- [x] Documentation: this specification, `AGENTS.md`, `README.md`, and `CHANGELOG.md`.
- [ ] Manual graphical verification (section 9.4) in a desktop session.

**Out of scope:** other languages or variants, detecting the system language, translating the documentation or license texts, right-to-left layouts, downloadable translations, and changes to schedules, export formats, or themes.

### 11.23. Release 0.2.0 preparation

**Objective:** turn the completed 0.2.0 development (RF-11 to RF-16, sections 11.17 through 11.22) into a stable release candidate on `release/0.2.0`, without changing the application, its dependencies, the configuration schema, the workflows, or the release scripts. The maintainer reviews, merges, tags, and publishes it.

**Decisions:**

- POM version `0.2.0`, still the single source of the version; its description also names iCalendar export and English/Spanish. The filtered `application-info.properties` therefore gives About `0.2.0` without `Development build`.
- `CHANGELOG.md`: the `Unreleased` changes move to `## [0.2.0] - 2026-12-24` (the proposed release date, to be corrected before tagging if publication moves), with a one-line summary and an explicit compatibility note: schema 1 files load unchanged, `Generate` or `Reset` converts them to schema 2, `language` is an optional entry rather than a third schema version, and 0.1.0 does not read schema 2 files. `Unreleased` stays empty and compares `v0.2.0` with `HEAD`.
- README and `AGENTS.md`: build, run, and packaging examples use `0.2.0`; download instructions keep 0.1.0 as the current public release and name the planned 0.2.0 files without describing them as published; SNAPSHOT examples remain where they explain version qualifiers.
- The public download references and `0.3.0-SNAPSHOT` belong to a separate change after publication.

**Tasks:**

- [x] POM version and description, `CHANGELOG.md` entry and links, README, `AGENTS.md`, and this specification.
- [x] Local validation: `mvn clean verify`, release notes regression checks, version validation for `v0.2.0`, release files built and verified, and their checksums.
- [x] CI and the release dry run on pull request #17 (build and test, tag and version validation, files built and verified, publication skipped), and a manual dry run of `release/0.2.0` with the tag input `v0.2.0` (its validation reported that the tag matches version 0.2.0; publication skipped).
- [ ] Manual verification of the release candidate in a desktop session (section 9.4 and the earlier iterations' pending checks), including the upgrade from the 0.1.0 Debian package and the packaged builds. Not confirmed: the successful publication is not evidence that these checks were performed.
- [x] Pull request #17 merged into `main` (merge commit `092b730`), tag `v0.2.0` created and pushed by the maintainer, and the release workflow completed (validation, build and package, and publication). The GitHub Release `v0.2.0` was published on 2026-12-24 with `hybrid-work-calendar_0.2.0_amd64.deb`, `hybrid-work-calendar_0.2.0_linux_amd64.tar.gz`, `hybrid-work-calendar-0.2.0.jar`, and `SHA256SUMS`.

The post-publication documentation and the next development version are a separate iteration (section 11.24).

**Out of scope:** new features, dependency upgrades, schema changes, workflow or script changes, and the next development version.

### 11.24. Start of development version 0.3.0

**Objective:** prepare the repository for the next development cycle after the publication of 0.2.0, without changing the application's functionality, dependencies, configuration format, release automation, or the published releases.

**Decisions:**

- The `v0.1.0` and `v0.2.0` tags and their GitHub Releases are unchanged; `CHANGELOG.md` already keeps both dated entries, an empty `Unreleased` section, and a comparison link from `v0.2.0` to `HEAD`, so it is not modified.
- README download instructions describe the published 0.2.0 and its files; build, run, local packaging, and About examples of the current source use `0.3.0-SNAPSHOT` (`0.3.0~SNAPSHOT` for the Debian package); release procedure examples use the next prospective stable version, `0.3.0` and `v0.3.0`.

**Tasks:**

- [x] Set the Maven development version to 0.3.0-SNAPSHOT.
- [x] Verify the empty Unreleased section and comparison link to v0.2.0.
- [x] Align README.md, AGENTS.md, and SPECIFICATION.md with the published and development versions.
- [x] Run automated validation and review the changes.

At that time, the feature scope of version 0.3.0 was not defined. The maintainer later requested the vacation planner (RF-17, section 11.25); any other functionality requires an explicit request (section 12).

### 11.25. Post-0.2.0 iteration — Vacation planner

**Objective:** plan one vacation around the hybrid schedule (RF-17), with manual holidays, exports, and a search for the best dates, without changing the work cycle, the schema version, the dependencies, or the version. No release.

**Decisions:**

- Only the start and the count are saved; every date and measure is derived when needed by one calculator, shared by the planner, the search, and both exports.
- The number of vacation days has its own strict formatter (`VacationDaysFormatter`), because the one Swing gives a number spinner reads `2.5` and `2abc` as 2 and goes back to the previous number for other text. The spinners of the work cycle keep theirs and are validated by `Generate`.
- Holidays and the plan are optional entries of the existing file, so old files stay valid and no migration is needed.
- `CalendarOverlay` answers what a date is besides its work mode; the calendars and the exports receive it and compute nothing.
- The search runs on the EDT: the largest one (366 starts of 366 days) was measured at about 45 ms cold and 15 ms warm.
- `Clear simulation`, `Restore saved plan`, and `Delete saved plan...` are in an `Options` menu, and Spanish uses the short labels `Vacaciones` and `Buscar fechas...`, so that the settings stay on one row at the minimum window size, also with the wide DejaVu Sans font of CI.
- PDF documents mark holidays without their names, which the standard fonts may not be able to write; iCalendar files include them.
- If a hand-edited file repeats a `holiday.<date>` entry, the last one counts, as in any properties file.

**Tasks:**

- [x] Holidays, their dialog, and their persistence.
- [x] Vacation calculation and measures.
- [x] Planner mode, selection in both calendars, marks, and summary.
- [x] One saved plan.
- [x] PDF and iCalendar exports.
- [x] Search for the best dates.
- [x] Automated tests and documentation.
- [x] Follow-up manual checklist of the planner, confirmed by the maintainer (scope in section 11.26).
- [ ] Remaining manual verification of section 9.4, including the calendar import.

**Out of scope:** see RF-17.

### 11.26. Release 0.3.0 preparation

**Objective:** turn the completed 0.3.0 development (the vacation planner, RF-17, section 11.25) into a stable release candidate on `release/0.3.0`, without changing the application, its dependencies, the configuration schema, the workflows, or the release scripts. The maintainer reviews, merges, tags, and publishes it.

**Decisions:**

- POM version `0.3.0`, still the single source of the version; its description already names the planner and both exports. The filtered `application-info.properties` therefore gives About `0.3.0` without `Development build`, and the Debian package version is `0.3.0`.
- `CHANGELOG.md`: the `Unreleased` changes move to `## [0.3.0] - 2026-12-26` (the proposed release date, to be corrected before tagging if publication moves), with a summary and an explicit compatibility note: the planner's entries are optional, the schema version does not change, files of earlier versions load unchanged, and going back to a version without the planner is not supported. `Unreleased` stays empty and compares `v0.3.0` with `HEAD`.
- README and `AGENTS.md`: build, run, packaging, and About examples use `0.3.0`; download instructions keep 0.2.0 as the current public release and name the planned 0.3.0 files without describing them as published; SNAPSHOT examples remain where they explain version qualifiers.
- The public download references and `0.4.0-SNAPSHOT` belong to a separate change after publication.

**Tasks:**

- [x] POM version, `CHANGELOG.md` entry and links, README, `AGENTS.md`, and this specification.
- [x] Local validation with JDK 25: `mvn clean verify` (1,436 tests, no failures, errors, or skips), release notes regression checks (10 of 10), version validation for `v0.3.0`, release files built and verified, their checksums, and the release notes generated from the dated 0.3.0 entry.
- [x] Follow-up manual checklist of the planner, which the maintainer confirmed as completed. The confirmation was for the checklist as a whole: replacing an unreadable saved plan and both exports with a vacation were not confirmed one by one, so they stay in the pending manual verification below. They have automated tests, which are not a desktop check.
- [x] CI ([run 51921346756](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/51921346756)) and the automatic release dry run ([run 51921346704](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/51921346704)) on pull request #20, and a manual dry run of `release/0.3.0` with the tag input `v0.3.0` ([run 51921929019](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/51921929019)): its validation reported that the tag matches version 0.3.0 and the changelog entry dated 2026-12-26. Both dry runs skipped publication.
- [ ] Manual verification in a desktop session: replacing an unreadable saved plan, the installation and the upgrade from the 0.2.0 Debian package with the settings kept, both modes and both exports in the packaged builds, About showing `0.3.0`, the import of an exported file into a calendar application, and the other pending checks of section 9.4. Not confirmed: the successful publication is not evidence that these checks were performed.
- [x] [Pull request #20](https://github.com/LRSegura/Hybrid-Work-Calendar/pull/20) merged into `main` (merge commit `668cfe0`) with successful CI on that commit ([run 51924822361](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/51924822361)), tag `v0.3.0` created and pushed by the maintainer, and the release workflow completed ([run 51925340358](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/51925340358): validation, build and package, and publication). The GitHub Release [`v0.3.0`](https://github.com/LRSegura/Hybrid-Work-Calendar/releases/tag/v0.3.0) was published on 2026-12-26 with `hybrid-work-calendar_0.3.0_amd64.deb`, `hybrid-work-calendar_0.3.0_linux_amd64.tar.gz`, `hybrid-work-calendar-0.3.0.jar`, and `SHA256SUMS`.

The vacation planner had been merged with [pull request #19](https://github.com/LRSegura/Hybrid-Work-Calendar/pull/19). The post-publication documentation and the next development version are a separate iteration (section 11.27).

**Out of scope:** new features, dependency upgrades, schema changes, workflow or script changes, and the next development version.

### 11.27. Start of development version 0.4.0

**Objective:** close the 0.3.0 cycle after its publication and prepare the repository for the next development cycle, without changing the application's functionality, dependencies, configuration format, packaging, release automation, or the published releases.

**Decisions:**

- The `v0.1.0`, `v0.2.0`, and `v0.3.0` tags and their GitHub Releases are unchanged; `CHANGELOG.md` already keeps the three dated entries, an empty `Unreleased` section, and a comparison link from `v0.3.0` to `HEAD`, so it is not modified.
- README download instructions describe the published 0.3.0 and its files; build, run, local packaging, and About examples of the current source use `0.4.0-SNAPSHOT` (`0.4.0~SNAPSHOT` for the Debian package); release procedure examples use the next prospective stable version, `0.4.0` and `v0.4.0`, as illustrations only.
- The manual checks not confirmed for 0.3.0 stay pending in sections 10, 11.25, and 11.26.

**Tasks:**

- [x] Set the Maven development version to 0.4.0-SNAPSHOT.
- [x] Verify the empty Unreleased section and comparison link to v0.3.0.
- [x] Align README.md, AGENTS.md, and SPECIFICATION.md with the published 0.3.0 and the current development build.
- [x] Run automated validation and review the changes, with JDK 25: `mvn clean verify` (1,436 tests, no failures, errors, or skips); release notes regression checks (10 of 10); `project-version.sh` reports `0.4.0-SNAPSHOT`; `validate-release-version.sh v0.4.0` rejects the SNAPSHOT, as intended; the development `.deb` (`0.4.0~SNAPSHOT`), `.tar.gz`, and JAR built and verified with their checksums; the release notes say `No changes documented yet. This is a development build.`; and About, opened from the JAR in a desktop session with an isolated configuration, shows `0.4.0-SNAPSHOT` and `Development build`.

At that time, no feature scope or release date for version 0.4.0 had been defined. The maintainer later requested work that is not hybrid (RF-18, section 11.28), the reference week in the annual view (RF-19, section 11.29), the mouse wheel (RF-20, section 11.30), the import of days and company days off (RF-21 and RF-22, section 11.31), suggested names and a confirmation for exports (RF-23, section 11.32), adaptive layouts (RF-24, section 11.33), planning from the current date on (RF-25, section 11.34), and the statistics of the work schedule (RF-26, section 11.35); any other functionality requires an explicit request (section 12).

### 11.28. Post-0.3.0 iteration — Work that is not hybrid (stage 1 of 0.4.0)

**Objective:** let people who work 100% on-site or 100% remote use the application, without a made-up cycle or reference date, and without losing the last hybrid cycle (RF-18).

**Decisions:**

- Two more values of `ScheduleType` rather than a separate setting: there is one schedule, one `Generate`, and one place that says what is active. `WorkSchedule.hybridCycleOf` gives the cycle there is to show, or none, to the calendars, the planner, and both exports.
- Schema version 3, because 0.2.0 and 0.3.0 would refuse the new types as invalid data without saying that the file is newer. The last hybrid cycle uses its own prefix, so no version can take it for the active schedule.
- The last hybrid cycle comes from the file at the moment of saving, not from the window, so a draft can never be kept as if it had been applied.
- The schedule type, `Reset`, and `Generate` move to the column of the summary, not to another row above the calendar: at the minimum window size the monthly calendar has no height to give up. The two summary lines that do not apply make the room.

**Tasks:**

- [x] Domain: types, factories, classification, vacation measures, and search.
- [x] Persistence: version 3, compatibility with versions 1 and 2, the last hybrid cycle, and scoped saves.
- [x] Window: selector, transitions, configuration-only access to Work Schedule, startup, and `Reset`.
- [x] Calendars, summary, search, legend, and both exports.
- [x] English and Spanish texts, tooltips, and accessible descriptions.
- [x] Automated tests (section 9.11) and documentation; `mvn clean verify` (1,511 tests, no failures, errors, or skips) and release notes regression checks (10 of 10), run locally.
- [ ] Manual verification by the maintainer, with a disposable configuration: both types applied from a new installation and from a cycle, in both views; the planner, its search, and a restart; from one type to the other, and back to each hybrid type, with and without `Generate`; a failed save; both exports opened in other applications; both languages and themes at the minimum size, with the keyboard; and `Reset` followed by a restart.

### 11.29. Post-0.3.0 iteration — Reference week in the annual view (stage 2 of 0.4.0)

**Objective:** select the reference week directly in the annual view (RF-19), without opening a month first.

**Decisions:**

- The date interaction the annual view already had for the planner is extended, not duplicated: the planner's dates go first, then weeks, then nothing, decided in one place from the state `MainPanel` gives.
- `MainPanel` keeps the only pending reference and gives it to both views, the hidden one too. Showing a week never reports it as a choice, and a choice that comes too late is undone.
- The outline goes around the dates of the week in each month, mostly over the gaps between them, rather than around each cell, where it would cover the vacation strips and the outline of today.
- The guidance to open a month is removed; both views now use the same texts.

**Tasks:**

- [x] Annual hover, selection, keyboard, focus, and accessible descriptions.
- [x] Synchronization of both views, legend, and guidance in English and Spanish.
- [x] Automated tests (section 9.12) and documentation; `mvn clean verify` (1,546 tests, no failures, errors, or skips) and release notes regression checks (10 of 10), run locally.
- [ ] Manual verification by the maintainer, with a disposable configuration: hover and selection with the mouse and the keyboard, split weeks at the ends of months and years, both hybrid types, and going back from 100% on-site or remote; the planner in Annual; focus and scrolling at the minimum size; both languages and themes; exports with a pending week; a restart and `Reset`.

### 11.30. Post-0.3.0 iteration — Mouse wheel (stage 3 of 0.4.0)

**Objective:** go to the previous or next period with the mouse wheel over either calendar (RF-20).

**Decisions:**

- AWT gives a wheel event to the closest ancestor that listens to it, and only to that one. One listener on `CalendarPanel` and one on the viewport of the annual scroll pane therefore cover all their content exactly once. The viewport comes before the scroll pane, so native scrolling needs neither to be disabled nor avoided, and the scroll bar, which is beside the viewport, keeps its wheel.
- `WheelNavigation` is the only wheel policy, one instance per calendar. It uses the times of the events, without timers, so nothing can move later.
- Both calendars report a step to `MainPanel`, which ignores it unless they are the view shown, and then does what the arrows do.

**Tasks:**

- [x] Wheel policy, routing in both calendars, and guard of the view shown.
- [x] Automated tests (section 9.13) and documentation.
- [ ] Manual verification by the maintainer, with a disposable configuration: a conventional wheel and a touchpad, slow, fast, and in the other direction, over dates, names, empty slots, and gaps in both views; Annual at the minimum size, at the top, middle, and end, and its scroll bar; the wheel over the settings, toolbar, and legend; both planning modes; a click right after the wheel; and both languages and themes.

### 11.31. Post-0.3.0 iteration — Import of days and company days off (stage 4 of 0.4.0)

**Objective:** register company days off apart from public holidays (RF-22), and add days of either category from local iCalendar data after a review (RF-21).

**Decisions:**

- **A reader of our own, without a new dependency.** iCal4j 4.5.2 needs four more libraries (SLF4J, Commons Codec, Commons Lang, and ThreeTen Extra), and the alternatives need two or three each, to use a small part of them. The part needed here is closed: whole days and yearly rules. `imports` reads exactly that and refuses everything else, so an unknown feature leaves an event out and never gives a wrong date. During development its yearly rules were compared with iCal4j on 53,074 random rules and ranges, without a difference; iCal4j is not part of the project.
- `VALUE=DATE` is required, as the format does: a date written without it is left out rather than guessed.
- Both categories are in `HolidayCalendar`, with one rule for working days, one editable copy, and one save.
- `companyDayOff.` entries need no new schema version: earlier readers ignore entries they do not know, as with the planner's in RF-17.
- The square is pink and not blue, because blue is the outline of the selected week and start.
- A range registers its weekends too: they are the dates the user asked for, and change no calculation.
- Names are checked and prepared for display with the analysis, once each (`ImportedName`): one may be as long as the file and be on thousands of dates, so the window never reads a whole one.
- The analysis runs on the file executor, so a file is never read on the EDT and no second writer exists; its work is bounded because saves wait for it.

**Tasks:**

- [x] Company days off in the domain, the file, the calendars, the summary, and both exports.
- [x] Reader and recurrence, preview, import dialog, and dialog with both categories and ranges.
- [x] Automated tests (section 9.14) and documentation.
- [ ] Manual verification by the maintainer, with a disposable configuration and illustrative dates: add, change, and remove days in both tabs, and ranges with registered dates; import real files of a few providers and pasted text, in both categories, twice, and cancel at each step; the file dialog, and a file without permission; Tab order, Space, Escape, and the focus after each dialog; both marks on one date in both views and themes, at the minimum size and at 100% to 200% scales; the worked examples of RF-22; a holiday and a company day off on the saved start; restart; both exports with every combination of `Include`, opened in other applications, and a PDF printed in gray; both languages.

### 11.32. Post-0.3.0 iteration — End of an export (stage 5 of 0.4.0)

**Objective:** suggest a name that tells what was exported, and let the user open the file or its folder once it is saved (RF-23).

**Decisions:**

- The English names are the equivalents of the Spanish ones the maintainer asked for.
- `ExportOrigin` is in `export`, which cannot use `PlanningMode` of `ui`. It is captured in the request, so one method builds every name.
- The actions give an `ExportCompletion` to their success handler instead of a message, so no path is ever taken from a text. `ExportGuard` is released first, as before: a confirmation that stays open is not an export in progress.
- The confirmation is shown in an event of its own. It is modal, and the end of an export may arrive in the same event as the end of a configuration save, which would otherwise wait for the user.
- Capabilities are asked when a button is pressed rather than when the dialog opens: the answer is current, and an unavailable action can say why where it can be read, instead of being disabled.
- A path is shown without `..` only if it is still the same file, which a symbolic link may change.
- `PdfExportAction` now handles an executor that is shutting down as `ICalendarExportAction` did, and releases the guard.
- Correction, after the maintainer saw the dialog too short to read on Ubuntu: the dialog was packed and then given the same size again with `setSize`. AWT keeps the content of a packed window when the window manager tells the title bar later, but keeps the outer size of a window whose size was set, so 37 pixels of title bar were taken from the texts. `WINDOW_OPENED` comes from Java, not from the window manager, so adjusting there could be too early. The dialog is now always sized with `pack()`, only moved afterwards, and measured again when its title bar or borders change.
- The file is selected through `gdbus` rather than a D-Bus library, which would be another runtime dependency for one call. What tells that nobody took the request is the name of the D-Bus error, never the text of a message.

**Tasks:**

- [x] Names, completion, confirmation, and requests to the desktop, in English and Spanish.
- [x] Automated tests (section 9.15) and documentation; `mvn clean verify` (1,792 tests, no failures, errors, or skips) and release notes regression checks (10 of 10), run locally.
- [ ] Manual verification by the maintainer, with a disposable configuration and a temporary folder, and never importing into a real calendar: names from both modes, languages, formats, and periods, also with a saved vacation in Work Schedule and without a schedule; a custom name in a folder with spaces and accents; `Close`, Escape, and the window's button; `Open file` for a PDF, and for iCalendar with and without an associated application; `Show in folder` on the Linux desktop; a cancelled, refused, confirmed, and failed save; long paths, both themes, 100–200% scaling, Tab order, Enter, and the focus afterwards; changes of mode and language during an export; About open when an export ends; closing the application during an export; and the JAR and the Debian package.

### 11.33. Post-0.3.0 iteration — Adaptive layout and consistent texts (stage 6 of 0.4.0)

**Objective:** keep every window usable in both languages whatever the screen, the scale, and the font, and review the texts (RF-24).

**Problems reproduced first:** at 1000×560 in Spanish with DejaVu Sans the settings wrapped and the cells were 3 pixels short for their two lines; at 200% on 800×600 and 1024×550, fields and planner buttons were cut, `Today` left the toolbar, and the calendar had no height; the legend left `Día libre de empresa` alone on a third row; the planner's and export dialogs could not be smaller than their content, whatever the screen.

**Decisions:**

- The layouts are asked for the height they need in a width (`Reflow`), instead of answering with a preferred size that depends on the width they had before. One layout is enough, and it does not depend on the sizes before it.
- The initial width grew so that both languages are on one row with either font; the minimum shrank, because the arrangement for a narrow window is a designed one and no longer an accident.
- Room is reserved for the longest summary instead of the present one: otherwise `Generate` could move the fields to other rows.
- All dates show names or all show letters, decided with the longest name of the language, so that the calendar is even.
- A click does not scroll, because the release of the button would then find another component under it.
- Swing scrolls only the closest scroll pane to a component, which may itself be out of view in the window. `Reveal` goes through all of them, from the inside out, with the date, row, or caret that the keys act on rather than the whole component.
- `MessageBox` measures a standard `JOptionPane` with everything but its text, and gives the text the room that is left on the screen. A limit for the text alone did not keep the box on a small screen at 200%.
- The marks of a holiday and a company day off are two labels, which a narrow date puts one above the other. Reserving their width side by side would have moved the planner's summary below the calendar at the minimum size.
- The label of a button is never shortened to fit: `Vacaciones` was already the short name of the planner.
- Corrections in Spanish: `Día feriado` and `Día de descanso` in the legend, the PDF legend, the tooltips, and the iCalendar options; quotation marks `« »` in the import; the tooltip of `Quitar selección`. In both languages, the tooltip of `Monthly` no longer says that weeks are only selected there. No keyboard shortcut changes.

**Tasks:**

- [x] Layouts, main window, dates, legend, dialogs, message boxes, and placement on the screen.
- [x] Review of the texts and mnemonics of both languages.
- [x] Automated tests (section 9.16) and documentation; `mvn clean verify` (1,928 tests with the corrections of the review, no failures, errors, or skips), also with only DejaVu Sans, and release notes regression checks (10 of 10), run locally.
- [ ] Manual verification by the maintainer, with a disposable configuration: the main window at its initial and minimum sizes, maximized, and resized slowly across each change of rows, in both languages, themes, modes, and views; 100%, 150%, and 200% scaling and a second screen with another scale; a small screen or resolution, where the content scrolls; Tab and Shift+Tab through scrolled content, the arrow keys in both calendars, and clicks on dates that are partly in view; the wheel over each calendar, the rest, and the summary; a change of language and theme with pending and invalid settings; each dialog on a small screen, resized, and with a long list; a message box with a long path; the file dialogs; and the JAR and the Debian package.

### 11.34. Post-0.3.0 iteration — Planning from the current date on (stage 7 of 0.4.0)

**Objective:** make the application plan from today on, with a cycle that begins at its reference (RF-25).

**Decisions:**

- `PlanningHorizon`, an immutable value with the current date, is the only place with the rules about past dates, coverage, reference weeks, and periods. It is passed to the calendars, the calculator, the search, and the exports; `WorkSchedule` still classifies any date and knows no clock.
- A date without a work mode is an empty value, never `REMOTE` or a weekend.
- The rules about new choices are applied to choices, not when the file is read, so old configurations stay valid without a migration.
- A candidate equal to the active schedule or to the last hybrid cycle is a restoration. Comparing whole schedules leaves no way to change an old cycle while keeping its reference.
- A saved vacation in progress is told from an expired simulation by being the saved plan, unchanged.
- The search puts unknown counts after every known one in a single order, so that the comparison stays transitive.
- The calendars give the controller the date the user acted on, or the row for the keyboard in Monthly, before they change anything; it takes the current date and accepts or refuses. A Sunday alone would not tell a date that has just passed from one that is left in the same week.
- A Swing timer once a minute, plus a check before each action, is enough and leaves nothing running when the window is closed.
- In Annual the names of the months that are over are disabled buttons without the chevron, so the months keep their places.

**Tasks:**

- [x] Date policy in the domain, vacations, and search.
- [x] Calendars, navigation, `Generate`, planner, and change of day.
- [x] PDF and iCalendar exports.
- [x] Texts in both languages, automated tests (section 9.17), and documentation; `mvn clean verify` (2,088 tests, no failures, errors, or skips) and the release notes regression checks.

Manual checks pending on a desktop, with an isolated configuration (`java -Duser.home=<temporary folder> -jar ...`):

- [ ] An old saved cycle keeps its phase and its reference.
- [ ] Past vacation starts and weeks cannot be chosen, with mouse and keyboard in both views; today and later dates can.
- [ ] One on-site day every four weeks with a day of the present week that is over, then with one that is left.
- [ ] A cycle that begins months ahead: neutral dates before it, colors from it on.
- [ ] Previous at the first month and year with button, wheel, and keyboard; names of months that are over; `Today`, `Reset`, and the return from a later year.
- [ ] Vacations before, across, and after the start of a cycle, and `Find best dates...` around it.
- [ ] A vacation in progress and a completed one.
- [ ] PDF and iCalendar of the current period and of a later one, from both modes.
- [ ] 100% on-site and 100% remote, and the return to the last hybrid cycle.
- [ ] Both languages and themes, larger fonts and scales: past dates can be read and look unavailable.
- [ ] A change of day with the window open, if practical (covered only by automated tests otherwise).

### 11.35. Post-0.3.0 iteration — Work schedule statistics (stage 8 of 0.4.0)

**Objective:** show how the planned working days and weeks of the month or year shown are shared out between on-site and remote work (RF-26).

**Decisions:**

- `WorkScheduleStatistics` in the domain does the whole calculation from the period, the schedule, `PlanningHorizon`, and `CalendarOverlay`, so the panel repeats no rule. It returns an empty value without a hybrid cycle, which is not zero.
- The plan comes from the overlay that `Work Schedule` already shows, which has the saved vacation and never the simulation.
- The dates of a period are numbered from its first day, so that not even the last supported year needs a date after it.
- One method of `MainPanel` shows them, called wherever the calendar is already refreshed; there is no listener, timer, or thread for them.
- The panel shares the side area with the summary of the planner, and reuses its section, lines, and scrolling. At the initial size Annual still shows the whole year.

**Tasks:**

- [x] Calculation in the domain.
- [x] Panel, texts in both languages, and its place in the window.
- [x] Automated tests (section 9.18) and documentation; `mvn clean verify` (2,166 tests, no failures, errors, or skips) and the release notes regression checks.

Manual checks pending on a desktop, with an isolated configuration (`java -Duser.home=<temporary folder> -jar ...`):

- [ ] The values of a month and of the year against the calendar, for both hybrid types, with a week in two months.
- [ ] Arrows, wheel, `Today`, and a month opened from Annual.
- [ ] Pending settings change nothing; `Generate`, `Reset`, and the way to and from 100% on-site or remote do.
- [ ] A holiday, a company day off, and both on one date; a vacation simulated, saved, replaced, and deleted.
- [ ] A month before the cycle, and one without working days.
- [ ] Both languages and themes, changed while the panel is shown and while it is hidden.
- [ ] Resizing the window, a small screen, and larger scales.
- [ ] The same values after a restart, and unchanged exports.

### 11.36. Release 0.4.0 preparation

**Objective:** turn the completed 0.4.0 development (RF-18 to RF-26, sections 11.28 to 11.35) into a stable release candidate on `release/0.4.0`, without changing the application, its dependencies, the configuration format, the workflows, or the release scripts. The maintainer reviews, merges, tags, and publishes it.

**Decisions:**

- The base is `main` at `e6c34fb`, the merge of [pull request #29](https://github.com/LRSegura/Hybrid-Work-Calendar/pull/29), with successful CI ([run 52208975621](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/52208975621)).
- POM version `0.4.0`, still the single source of the version. The filtered `application-info.properties` therefore gives About `0.4.0` without `Development build`, and the Debian package version is `0.4.0`.
- `CHANGELOG.md`: the `Unreleased` changes move to `## [0.4.0] - 2026-12-28` (the proposed release date, to be corrected before tagging if publication moves), with a summary and a compatibility warning right after it. `Unreleased` stays empty and compares `v0.4.0` with `HEAD`.
- Compatibility, unchanged by this preparation: files of schema versions 1 and 2 load and are not rewritten at startup, and `Generate` and `Reset` write version 3 (section 11.28). Versions 0.1.0 to 0.3.0 refuse version 3, and ignore the company days off of a file that they can read. Going back to them is not supported, and the changelog and README recommend a copy of the file before upgrading.
- README and `AGENTS.md`: build, run, packaging, and About examples use `0.4.0`; download instructions keep 0.3.0 as the current public release and name the planned 0.4.0 files without describing them as published; SNAPSHOT examples remain where they explain version qualifiers. The README review also corrected statements that RF-23 and RF-25 had left out of date: the name of an exported PDF depends on the language, and weeks before the selected one have no work mode.
- The public download references and the next development version belong to a separate change after publication.

**Tasks:**

- [x] POM version, `CHANGELOG.md` entry and links, README, `AGENTS.md`, and this specification.
- [x] Local validation with JDK 25: `mvn clean verify` (2,166 tests, no failures, errors, or skips), the same tests with only DejaVu Sans, release notes regression checks (10 of 10), and version validation, which accepts `v0.4.0` and refuses `v0.3.0`.
- [x] Release files built and verified with their checksums (`hybrid-work-calendar_0.4.0_amd64.deb`, `hybrid-work-calendar_0.4.0_linux_amd64.tar.gz`, `hybrid-work-calendar-0.4.0.jar`, and `SHA256SUMS`), and the release notes generated from the dated 0.4.0 entry.
- [x] Smoke check in a private, headless GNOME session with disposable configurations, which is not a check on the maintainer's desktop: About of the stable JAR shows `Version 0.4.0` without `Development build`; a version 1 file (weekly, Dark) and a version 2 file (single day, Spanish, a holiday, and a saved vacation) are restored and stay byte for byte the same after a start; the native launcher of the portable archive opens the application.
- [x] CI ([run 52228074196](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/52228074196)) and the automatic release dry run ([run 52228074240](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/52228074240)) on [pull request #30](https://github.com/LRSegura/Hybrid-Work-Calendar/pull/30), and a manual dry run of `release/0.4.0` with the tag input `v0.4.0` ([run 52228959855](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/52228959855)): its validation reported that the tag matches version 0.4.0 and the changelog entry dated 2026-12-28. All three ran on commit `2fac4e8`, and both dry runs skipped publication.
- [ ] Manual verification of the candidate by the maintainer in a desktop session: the pending checklists of sections 11.28 to 11.35, both exports opened in other applications, the installation, the upgrade from the 0.3.0 Debian package with the settings kept, and the removal. Not confirmed: the successful publication is not evidence that these checks were performed.
- [x] [Pull request #30](https://github.com/LRSegura/Hybrid-Work-Calendar/pull/30) merged into `main` (merge commit `05c3f32`) with successful CI on that commit ([run 52231874215](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/52231874215)), tag `v0.4.0` created and pushed by the maintainer, and the release workflow completed ([run 52232421739](https://github.com/LRSegura/Hybrid-Work-Calendar/actions/runs/52232421739): validation, build and package, and publication). The GitHub Release [`v0.4.0`](https://github.com/LRSegura/Hybrid-Work-Calendar/releases/tag/v0.4.0) was published on 2026-12-28, the date proposed in the changelog, with `hybrid-work-calendar_0.4.0_amd64.deb`, `hybrid-work-calendar_0.4.0_linux_amd64.tar.gz`, `hybrid-work-calendar-0.4.0.jar`, and `SHA256SUMS`.
- [x] Published files downloaded after the publication: the checksums match and `verify-release-assets.sh` accepts them. This does not install or use them, which stays in the manual verification above.

The post-publication documentation and the next development version are a separate iteration (section 11.37).

**Out of scope:** new features, dependency upgrades, configuration format changes, workflow or script changes, and the next development version.

### 11.37. Start of development version 0.5.0

**Objective:** close the 0.4.0 cycle after its publication and prepare the repository for the next development cycle, without changing the application's functionality, dependencies, configuration format, packaging, release automation, or the published releases.

**Decisions:**

- The `v0.1.0`, `v0.2.0`, `v0.3.0`, and `v0.4.0` tags and their GitHub Releases are unchanged; `CHANGELOG.md` already keeps the four dated entries, an empty `Unreleased` section, and a comparison link from `v0.4.0` to `HEAD`, so it is not modified.
- README download instructions describe the published 0.4.0 and its files; build, run, local packaging, and About examples of the current source use `0.5.0-SNAPSHOT` (`0.5.0~SNAPSHOT` for the Debian package); release procedure examples use the next prospective stable version, `0.5.0` and `v0.5.0`, as illustrations only.
- The manual checks not confirmed for 0.4.0 stay pending in sections 10, 11.28 to 11.35, and 11.36.

**Tasks:**

- [x] Set the Maven development version to 0.5.0-SNAPSHOT.
- [x] Verify the empty Unreleased section and comparison link to v0.4.0.
- [x] Align README.md, AGENTS.md, and SPECIFICATION.md with the published 0.4.0 and the current development build.
- [x] Run automated validation and review the changes, with JDK 25: `mvn clean verify` (2,166 tests, no failures, errors, or skips), also with only DejaVu Sans; release notes regression checks (10 of 10); `project-version.sh` reports `0.5.0-SNAPSHOT`; `validate-release-version.sh v0.5.0` rejects the SNAPSHOT, as intended; the development `.deb` (`0.5.0~SNAPSHOT`), `.tar.gz`, and JAR built and verified with their checksums; the release notes say `No changes documented yet. This is a development build.`; and, in a private, headless GNOME session with disposable configurations, About of the JAR shows `0.5.0-SNAPSHOT` and `Development build`, and the native launcher of the portable archive opens the application.

No feature scope or release date for version 0.5.0 has been defined. New functionality requires an explicit request from the maintainer (section 12).

## 12. Possible future enhancements (not committed)

- Indicator of the next on-site week and countdown.
- Direct month and year selector.
- Export to CSV (PDF export was added as RF-13, iCalendar export as RF-15).
- Additional themes, system theme detection, and custom colors.
- Additional interface languages (English and Spanish were added as RF-16).
- Additional preferences (window size or position, last visited month) in the existing local file.
- Cycle changes from a specified date, several vacation plans, vacation balances, and recurring or downloaded holidays (one manual vacation plan and manual holidays were added as RF-17, and the import of a local calendar as RF-21).

None of these enhancements must be added automatically to the MVP.
