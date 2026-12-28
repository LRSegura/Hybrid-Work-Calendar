package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.startPanel;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExporter;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarReader;
import com.github.lrsegura.hybridworkcalendar.export.WorkdayFilter;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;

/**
 * The iCalendar export in a running window: what it starts from (the active cycle, the navigation
 * cursor and the view, never pending settings), how it is enabled by Generate, Reset and the
 * restored cycle, its order with configuration saves on the shared executor, the guard it shares
 * with the PDF export, and that it changes nothing but the chosen file. Files are real and read
 * back with {@link ICalendarReader}.
 */
@ExtendWith(FlatLafExtension.class)
class MainPanelICalendarExportTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);
    private static final LocalDate WEEK_OF_DECEMBER_6 = LocalDate.of(2026, 12, 6);
    private static final WorkSchedule SAVED = new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1);
    private static final String SAVED_CONTENT = "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
            + "referenceWeekStart=2026-12-13\ntheme=LIGHT\n";

    @TempDir
    Path temporaryDirectory;

    private ExecutorService ioExecutor;
    private final ScriptedICalendarDialogs dialogs = new ScriptedICalendarDialogs();
    private final ScriptedExportDialogs pdfDialogs = new ScriptedExportDialogs();

    @BeforeEach
    void createExecutor() {
        ioExecutor = Executors.newSingleThreadExecutor();
    }

    @AfterEach
    void stopExecutor() {
        ioExecutor.shutdownNow();
    }

    /** The panel and both export actions, sharing one executor and one guard as in the window. */
    private record Window(MainPanel panel, ICalendarExportAction action, PdfExportAction pdf) {
    }

    private Window open(Executor executor) {
        MainPanel panel = startPanel(CLOCK, new ApplicationConfigStore(configFile()), executor);
        ICalendarExporter exporter = new ICalendarExporter(CLOCK);
        return onEdt(() -> {
            ExportGuard guard = new ExportGuard();
            PdfExportAction pdf = new PdfExportAction(panel::exportRequest, pdfDialogs,
                    (request, file, replace) -> new ExportFiles.Publication(file, Optional.empty()), executor, guard,
                    panel::showExportSucceeded, panel::showExportFailed);
            ICalendarExportAction action = new ICalendarExportAction(panel::exportSnapshot, dialogs, exporter::export,
                    executor, guard, panel::showExportSucceeded, panel::showExportFailed);
            panel.setExportableListener(guard::refresh);
            return new Window(panel, action, pdf);
        });
    }

    private Window open() {
        Window window = open(ioExecutor);
        waitUntilIdle(window);
        return window;
    }

    // ---- ICS-11: what is exported -----------------------------------------------------------

    @Test
    @DisplayName("Without a cycle both exports are unavailable; a successful Generate enables both")
    void enabledByGenerate() {
        Window window = open();
        assertAll(
                () -> assertFalse(onEdt(window.action()::isEnabled)),
                () -> assertFalse(onEdt(window.pdf()::isEnabled)),
                () -> assertEquals(Optional.empty(), onEdt(window.panel()::exportSnapshot)));
        selectWeek(window.panel(), WEEK_OF_DECEMBER_13);
        assertFalse(onEdt(window.action()::isEnabled), "a selected row is only pending");
        generate(window);
        assertAll(
                () -> assertTrue(onEdt(window.action()::isEnabled)),
                () -> assertTrue(onEdt(window.pdf()::isEnabled)));
    }

    @Test
    @DisplayName("A restored cycle can be exported at once, from the current month in the monthly view")
    void restoredCycle() throws IOException {
        writeSavedCycle();
        Window window = open();
        assertAll(
                () -> assertTrue(onEdt(window.action()::isEnabled)),
                () -> assertEquals(Optional.of(new ICalendarExportAction.Snapshot(SAVED, YearMonth.of(2026, 12), CalendarView.MONTHLY, ApplicationLanguage.ENGLISH, Horizons.asOf(CLOCK))),
                        onEdt(window.panel()::exportSnapshot)));
    }

    @Test
    @DisplayName("The snapshot follows the cursor and the view; scrolling the annual view does not move the month")
    void cursorAndView() throws IOException {
        writeSavedCycle();
        Window window = open();
        MainPanel panel = window.panel();
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        assertEquals(snapshot(YearMonth.of(2027, 1), CalendarView.MONTHLY), currentSnapshot(panel));
        onEdt(() -> panel.getAnnualViewButton().doClick(0));
        assertEquals(snapshot(YearMonth.of(2027, 1), CalendarView.ANNUAL), currentSnapshot(panel));
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        onEdt(() -> panel.getAnnualCalendarPanel().scrollToMonth(Month.DECEMBER));
        assertEquals(snapshot(YearMonth.of(2028, 1), CalendarView.ANNUAL), currentSnapshot(panel),
                "the cursor's month, January, not the month scrolled into view");
        onEdt(() -> panel.getAnnualCalendarPanel().getMonthPanels().get(Month.MARCH.ordinal()).getHeadingButton().doClick(0));
        assertEquals(snapshot(YearMonth.of(2028, 3), CalendarView.MONTHLY), currentSnapshot(panel));
    }

    @Test
    @DisplayName("From Annual 2028, the month offered is the cursor's, and the file holds that month")
    void monthFromAnnual() throws IOException {
        writeSavedCycle();
        Window window = open();
        MainPanel panel = window.panel();
        onEdt(() -> {
            for (int month = 0; month < 18; month++) {
                panel.getNextMonthButton().doClick(0);
            }
            panel.getAnnualViewButton().doClick(0);
        });
        dialogs.chooseOptions(new ICalendarExportAction.Options(ExportScope.MONTH, WorkdayFilter.ON_SITE_ONLY));
        Path file = exportFolder().resolve("june.ics");
        dialogs.files().choose(file);
        exportAndWait(window);
        ICalendarReader read = ICalendarReader.read(Files.readAllBytes(file));
        assertAll(
                () -> assertEquals(YearMonth.of(2028, 6), dialogs.shownOptions().getFirst().snapshot().cursor()),
                () -> assertEquals(new ICalendarExportAction.Options(ExportScope.YEAR, WorkdayFilter.ON_SITE_ONLY),
                        dialogs.shownOptions().getFirst().initial(), "Annual offers the year first"),
                () -> assertEquals(Path.of("work-calendar-2028-06.ics"), dialogs.files().suggestions().getFirst()),
                () -> assertTrue(read.startDates().stream().allMatch(date -> YearMonth.from(date).equals(YearMonth.of(2028, 6)))),
                () -> assertEquals(read.startDates(), read.startDates().stream()
                        .filter(date -> SAVED.getWorkMode(date) == com.github.lrsegura.hybridworkcalendar.domain.WorkMode.ON_SITE)
                        .toList()));
    }

    @Test
    @DisplayName("Pending edits are never exported: other spinners, type, day and row keep the active cycle")
    void pendingEditsIgnored() throws IOException {
        writeSavedCycle();
        Window window = open();
        MainPanel panel = window.panel();
        onEdt(() -> {
            panel.getRemoteWeeksSpinner().setValue(2);
            panel.getOnSiteWeeksSpinner().setValue(2);
            panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.FRIDAY);
        });
        selectWeek(panel, WEEK_OF_DECEMBER_6);
        Path file = exportFolder().resolve("december.ics");
        dialogs.confirmOptions();
        dialogs.files().choose(file);
        exportAndWait(window);
        assertEquals(datesOf(2026, 12, 14, 15, 16, 17, 18), ICalendarReader.read(Files.readAllBytes(file)).startDates(),
                "the on-site week of December 13 of the saved 3×1 cycle");
    }

    @Test
    @DisplayName("While Generate is saving, the cycle still active is exported, after the save, in order")
    void generateInProgress() throws IOException {
        writeSavedCycle();
        ManualExecutor manualExecutor = new ManualExecutor();
        Window window = open(manualExecutor);
        manualExecutor.runAll();
        waitUntilIdle(window);
        MainPanel panel = window.panel();
        onEdt(() -> {
            panel.getRemoteWeeksSpinner().setValue(2);
            panel.getOnSiteWeeksSpinner().setValue(2);
        });
        selectWeek(panel, WEEK_OF_DECEMBER_6);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        assertTrue(onEdt(panel::isBusy));
        Path file = exportFolder().resolve("december.ics");
        dialogs.confirmOptions();
        dialogs.files().choose(file);
        onEdt(window.action()::start);
        assertEquals(2, manualExecutor.pendingCount(), "the save, then the export");
        manualExecutor.runNext();
        waitOnEdtUntil(() -> !panel.isBusy(), "the save finishes");
        assertFalse(Files.exists(file), "the export waits for the save");
        manualExecutor.runNext();
        waitOnEdtUntil(() -> !window.action().isBusy(), "the export finishes");
        assertAll(
                () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_6, 2, 2), onEdt(panel::getActiveSchedule)),
                () -> assertEquals(datesOf(2026, 12, 14, 15, 16, 17, 18), ICalendarReader.read(Files.readAllBytes(file)).startDates(),
                        "the cycle active when the export began"));
    }

    @Test
    @DisplayName("A successful Reset while the file is being written: the file is complete, and both exports end disabled")
    void resetDuringExport() throws IOException {
        writeSavedCycle();
        ManualExecutor manualExecutor = new ManualExecutor();
        Window window = open(manualExecutor);
        manualExecutor.runAll();
        waitUntilIdle(window);
        Path file = exportFolder().resolve("december.ics");
        dialogs.confirmOptions();
        dialogs.files().choose(file);
        onEdt(window.action()::start);
        onEdt(() -> window.panel().getResetButton().doClick(0));
        manualExecutor.runAll();
        waitUntilIdle(window);
        assertAll(
                () -> assertEquals(5, ICalendarReader.read(Files.readAllBytes(file)).events().size()),
                () -> assertEquals(null, onEdt(window.panel()::getActiveSchedule)),
                () -> assertFalse(onEdt(window.action()::isEnabled)),
                () -> assertFalse(onEdt(window.pdf()::isEnabled)));
    }

    // ---- ICS-12: one export at a time, of either format -------------------------------------

    @Test
    @DisplayName("While the options or the save dialog is open, neither export is available nor starts")
    void bothDisabledDuringDialogs() throws IOException {
        writeSavedCycle();
        Window window = open();
        List<Boolean> availableDuringOptions = new java.util.ArrayList<>();
        dialogs.confirmOptions().whileChoosingOptions(() -> {
            availableDuringOptions.add(window.action().isEnabled());
            availableDuringOptions.add(window.pdf().isEnabled());
            window.pdf().start();
        });
        dialogs.files().whileChoosing(() -> {
            availableDuringOptions.add(window.pdf().isEnabled());
            window.pdf().start();
        }).cancel();
        onEdt(window.action()::start);
        assertAll(
                () -> assertEquals(List.of(false, false, false), availableDuringOptions),
                () -> assertEquals(List.of(), pdfDialogs.suggestions(), "no PDF dialog opened"),
                () -> assertTrue(onEdt(window.action()::isEnabled), "available again after cancelling"),
                () -> assertTrue(onEdt(window.pdf()::isEnabled)));
    }

    // ---- ICS-13: nothing else changes -------------------------------------------------------

    @Test
    @DisplayName("Exporting writes the file and changes nothing else: configuration, cycle, view, month, selection, theme")
    void exportChangesNothingElse() throws IOException {
        writeSavedCycle();
        Window window = open();
        MainPanel panel = window.panel();
        selectWeek(panel, WEEK_OF_DECEMBER_6);
        onEdt(() -> panel.getAnnualViewButton().doClick(0));
        byte[] configBefore = Files.readAllBytes(configFile());
        FileTime modifiedBefore = Files.getLastModifiedTime(configFile());
        State before = state(panel);
        List<Path> otherFilesBefore = filesUnder(temporaryDirectory);

        dialogs.chooseOptions(new ICalendarExportAction.Options(ExportScope.YEAR, WorkdayFilter.ON_SITE_AND_REMOTE));
        dialogs.files().choose(exportFolder().resolve("year"));
        exportAndWait(window);

        Path file = exportFolder().resolve("year.ics");
        assertAll(
                () -> assertEquals(Path.of("work-calendar-2026.ics"), dialogs.files().suggestions().getFirst()),
                () -> assertEquals("Exported 14 workdays for 2026 to " + file + ".", onEdt(panel::getStatusText)),
                () -> assertEquals(MainPanel.StatusSeverity.INFO, onEdt(panel::getStatusSeverity)),
                () -> assertEquals(14, ICalendarReader.read(Files.readAllBytes(file)).events().size()),
                () -> assertArrayEquals(configBefore, Files.readAllBytes(configFile())),
                () -> assertEquals(modifiedBefore, Files.getLastModifiedTime(configFile())),
                () -> assertEquals(before, state(panel)),
                () -> assertEquals(List.of(file), filesIn(exportFolder())),
                () -> assertEquals(otherFilesBefore.size() + 2, filesUnder(temporaryDirectory).size(),
                        "only the export folder and the file are new"),
                () -> assertFalse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
                        .contains(temporaryDirectory.toString()), "no path in the file"),
                () -> assertTrue(onEdt(window.action()::isEnabled)));
    }

    @Test
    @DisplayName("The events are the same whichever theme the window uses")
    void independentOfTheme() throws IOException {
        writeSavedCycle();
        Window window = open();
        dialogs.confirmOptions().confirmOptions();
        Path light = exportFolder().resolve("light.ics");
        Path dark = exportFolder().resolve("dark.ics");
        dialogs.files().choose(light).choose(dark);
        exportAndWait(window);
        assertTrue(FlatLafExtension.changeTheme(ApplicationTheme.DARK, window.panel(), window.panel()::refreshTheme));
        exportAndWait(window);
        assertEquals(ICalendarReader.read(Files.readAllBytes(light)).startDates(),
                ICalendarReader.read(Files.readAllBytes(dark)).startDates());
    }

    @Test
    @DisplayName("A failure while writing is shown as an error on the status line, and a retry succeeds")
    void failureOnStatusLine() throws IOException {
        writeSavedCycle();
        ManualExecutor manualExecutor = new ManualExecutor();
        Window window = open(manualExecutor);
        manualExecutor.runAll();
        waitUntilIdle(window);
        Path folder = exportFolder();
        dialogs.confirmOptions().confirmOptions();
        dialogs.files().choose(folder.resolve("december.ics"));
        onEdt(window.action()::start);
        // The folder disappears after it was chosen and before the file is written.
        Files.delete(folder);
        manualExecutor.runNext();
        waitOnEdtUntil(() -> !window.action().isBusy(), "the export fails");
        assertAll(
                () -> assertEquals(MainPanel.StatusSeverity.ERROR, onEdt(window.panel()::getStatusSeverity)),
                () -> assertTrue(onEdt(window.panel()::getStatusText).startsWith("Could not export December 2026 ("),
                        () -> onEdt(window.panel()::getStatusText)),
                () -> assertTrue(onEdt(window.panel()::getStatusText).endsWith("No file was saved.")),
                () -> assertFalse(Files.exists(folder)),
                () -> assertTrue(onEdt(window.action()::isEnabled)));

        dialogs.files().choose(exportFolder().resolve("december.ics"));
        onEdt(window.action()::start);
        manualExecutor.runNext();
        waitOnEdtUntil(() -> !window.action().isBusy(), "the retry finishes");
        assertAll(
                () -> assertEquals(MainPanel.StatusSeverity.INFO, onEdt(window.panel()::getStatusSeverity)),
                () -> assertEquals(5, ICalendarReader.read(Files.readAllBytes(folder.resolve("december.ics"))).events().size()));
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private record State(WorkSchedule active, CalendarView view, YearMonth cursor, LocalDate selected,
                         Object remoteWeeks, Object onSiteWeeks, Object type, Object onSiteDay,
                         Optional<ApplicationTheme> theme) {
    }

    private static State state(MainPanel panel) {
        return onEdt(() -> new State(panel.getActiveSchedule(), panel.getView(), panel.getNavigationCursor(),
                panel.getSelectedWeekStart(), panel.getRemoteWeeksSpinner().getValue(),
                panel.getOnSiteWeeksSpinner().getValue(), panel.getScheduleTypeComboBox().getSelectedItem(),
                panel.getOnSiteDayComboBox().getSelectedItem(), Appearance.activeTheme()));
    }

    private static ICalendarExportAction.Snapshot snapshot(YearMonth cursor, CalendarView view) {
        return new ICalendarExportAction.Snapshot(SAVED, cursor, view, ApplicationLanguage.ENGLISH, Horizons.asOf(CLOCK));
    }

    private static ICalendarExportAction.Snapshot currentSnapshot(MainPanel panel) {
        return onEdt(panel::exportSnapshot).orElseThrow();
    }

    private static void exportAndWait(Window window) {
        onEdt(window.action()::start);
        waitOnEdtUntil(() -> !window.action().isBusy(), "the export finishes");
    }

    private static List<LocalDate> datesOf(int year, int month, int... days) {
        return IntStream.of(days).mapToObj(day -> LocalDate.of(year, month, day)).toList();
    }

    private Path configFile() {
        return temporaryDirectory.resolve(".hybrid-work-calendar").resolve("config.properties");
    }

    private Path exportFolder() throws IOException {
        return Files.createDirectories(temporaryDirectory.resolve("exports"));
    }

    private void writeSavedCycle() throws IOException {
        Files.createDirectories(configFile().getParent());
        Files.writeString(configFile(), SAVED_CONTENT, StandardCharsets.ISO_8859_1);
    }

    private static void waitUntilIdle(Window window) {
        waitOnEdtUntil(() -> !window.panel().isBusy() && !window.action().isBusy(), "background work finishes");
    }

    private static void generate(Window window) {
        onEdt(() -> window.panel().getGenerateButton().doClick(0));
        waitUntilIdle(window);
    }

    private static void selectWeek(MainPanel panel, LocalDate weekStart) {
        onEdt(() -> {
            CalendarPanel calendar = panel.getCalendarPanel();
            int row = calendar.getVisibleMonth().getWeekStarts().indexOf(weekStart);
            assertTrue(row >= 0, () -> weekStart + " is not visible");
            calendar.moveFocus(CalendarMonth.WEEK_COUNT);
            calendar.moveFocus(row - CalendarMonth.WEEK_COUNT + 1);
            calendar.selectFocusedWeek();
        });
    }

    private static List<Path> filesIn(Path folder) throws IOException {
        try (var files = Files.list(folder)) {
            return files.sorted().toList();
        }
    }

    private static List<Path> filesUnder(Path folder) throws IOException {
        try (var files = Files.walk(folder)) {
            return files.sorted().toList();
        }
    }
}
