package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.startPanel;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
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
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporter;

/**
 * Export from the window content: which period and which schedule are exported, when export is
 * possible, and that exporting changes nothing else. The action is wired as {@code MainFrame}
 * wires it, with scripted dialogs; files go to a temporary directory.
 */
@ExtendWith(FlatLafExtension.class)
class MainPanelExportTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);
    private static final LocalDate WEEK_OF_DECEMBER_6 = LocalDate.of(2026, 12, 6);
    private static final WorkSchedule SAVED = new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1);
    private static final String SAVED_CONTENT = "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
            + "referenceWeekStart=2026-12-13\ntheme=LIGHT\n";

    @TempDir
    Path temporaryDirectory;

    private ExecutorService ioExecutor;
    private final ScriptedExportDialogs dialogs = new ScriptedExportDialogs();

    @BeforeEach
    void createExecutor() {
        ioExecutor = Executors.newSingleThreadExecutor();
    }

    @AfterEach
    void stopExecutor() {
        ioExecutor.shutdownNow();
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

    /** The panel and its export action, sharing one executor as in the application window. */
    private record Window(MainPanel panel, PdfExportAction action) {
    }

    private Window open(Executor executor) {
        MainPanel panel = startPanel(CLOCK, new ApplicationConfigStore(configFile()), executor);
        PdfCalendarExporter exporter = new PdfCalendarExporter();
        PdfExportAction action = onEdt(() -> {
            PdfExportAction created = new PdfExportAction(panel::exportRequest, dialogs, exporter::export, executor,
                    panel::showExportSucceeded, panel::showExportFailed);
            panel.setExportableListener(created::refreshEnabled);
            return created;
        });
        return new Window(panel, action);
    }

    private Window open() {
        Window window = open(ioExecutor);
        waitUntilIdle(window);
        return window;
    }

    @Test
    @DisplayName("Without a cycle there is nothing to export; a successful Generate enables export")
    void enabledByGenerate() {
        Window window = open();
        assertAll(
                () -> assertFalse(onEdt(window.action()::isEnabled)),
                () -> assertEquals(Optional.empty(), onEdt(window.panel()::exportRequest)));
        selectWeek(window.panel(), WEEK_OF_DECEMBER_13);
        assertFalse(onEdt(window.action()::isEnabled), "a selected row is only pending");
        generate(window);
        assertTrue(onEdt(window.action()::isEnabled));
    }

    @Test
    @DisplayName("A cycle restored at startup can be exported at once")
    void restoredCycle() throws IOException {
        writeSavedCycle();
        Window window = open();
        assertAll(
                () -> assertTrue(onEdt(window.action()::isEnabled)),
                () -> assertEquals(Optional.of(CalendarExportRequest.forMonth(YearMonth.of(2026, 12), SAVED, Horizons.asOf(CLOCK))),
                        onEdt(window.panel()::exportRequest)));
    }

    @Test
    @DisplayName("Monthly exports the month shown; Annual exports the year shown, after navigation and opening a month")
    void periodShown() throws IOException {
        writeSavedCycle();
        Window window = open();
        MainPanel panel = window.panel();
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        assertEquals(CalendarExportRequest.forMonth(YearMonth.of(2027, 1), SAVED, Horizons.asOf(CLOCK)), request(panel));

        onEdt(() -> panel.getAnnualViewButton().doClick(0));
        assertEquals(CalendarExportRequest.forYear(Year.of(2027), SAVED, Horizons.asOf(CLOCK)), request(panel));
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        assertEquals(CalendarExportRequest.forYear(Year.of(2028), SAVED, Horizons.asOf(CLOCK)), request(panel));

        onEdt(() -> panel.getAnnualCalendarPanel().getMonthPanels().get(Month.MARCH.ordinal()).getHeadingButton().doClick(0));
        assertEquals(CalendarExportRequest.forMonth(YearMonth.of(2028, 3), SAVED, Horizons.asOf(CLOCK)), request(panel));

        onEdt(() -> panel.getTodayButton().doClick(0));
        assertEquals(CalendarExportRequest.forMonth(YearMonth.of(2026, 12), SAVED, Horizons.asOf(CLOCK)), request(panel));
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
        assertEquals(SAVED, request(panel).getSchedule().orElseThrow());
    }

    @Test
    @DisplayName("While Generate is saving, the cycle still active is exported; afterwards, the new one")
    void generateInProgress() throws IOException {
        writeSavedCycle();
        ManualExecutor manualExecutor = new ManualExecutor();
        Window window = open(manualExecutor);
        MainPanel panel = window.panel();
        onEdt(() -> {
            panel.getRemoteWeeksSpinner().setValue(2);
            panel.getOnSiteWeeksSpinner().setValue(2);
        });
        selectWeek(panel, WEEK_OF_DECEMBER_6);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        assertTrue(onEdt(panel::isBusy));
        assertEquals(SAVED, request(panel).getSchedule().orElseThrow(), "not applied before it is saved");

        manualExecutor.runNext();
        waitOnEdtUntil(() -> !panel.isBusy(), "the save finishes");
        assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_6, 2, 2), request(panel).getSchedule().orElseThrow());
    }

    @Test
    @DisplayName("A failed Generate or Reset leaves export as it was")
    void failedSaveChangesNothing() throws IOException {
        writeSavedCycle();
        Window window = open();
        MainPanel panel = window.panel();
        blockWrites();
        selectWeek(panel, WEEK_OF_DECEMBER_6);
        generate(window);
        onEdt(() -> panel.getResetButton().doClick(0));
        waitUntilIdle(window);
        assertAll(
                () -> assertTrue(onEdt(window.action()::isEnabled)),
                () -> assertEquals(SAVED, request(panel).getSchedule().orElseThrow()));
    }

    @Test
    @DisplayName("A successful Reset in the annual view leaves nothing to export")
    void resetDisables() throws IOException {
        writeSavedCycle();
        Window window = open();
        onEdt(() -> window.panel().getAnnualViewButton().doClick(0));
        onEdt(() -> window.panel().getResetButton().doClick(0));
        waitUntilIdle(window);
        assertAll(
                () -> assertFalse(onEdt(window.action()::isEnabled)),
                () -> assertEquals(Optional.empty(), onEdt(window.panel()::exportRequest)));
    }

    @Test
    @DisplayName("Exporting writes the document and changes nothing else: file, cycle, view, month, selection")
    void exportChangesNothingElse() throws IOException {
        writeSavedCycle();
        Window window = open();
        MainPanel panel = window.panel();
        onEdt(() -> panel.getAnnualViewButton().doClick(0));
        selectWeekInMonthly(panel);
        onEdt(() -> panel.getAnnualViewButton().doClick(0));
        byte[] configBefore = Files.readAllBytes(configFile());
        FileTime modifiedBefore = Files.getLastModifiedTime(configFile());
        Snapshot before = snapshot(panel);

        Path target = exportFolder().resolve("year");
        dialogs.choose(target);
        onEdt(window.action()::start);
        waitOnEdtUntil(() -> !window.action().isBusy(), "the export finishes");

        Path file = exportFolder().resolve("year.pdf");
        try (PDDocument document = Loader.loadPDF(file.toFile())) {
            assertEquals("Hybrid Work Calendar - 2026", document.getDocumentInformation().getTitle());
        }
        assertAll(
                () -> assertEquals(List.of(Path.of("work-calendar-2026.pdf")), dialogs.suggestions()),
                () -> assertEquals("Exported 2026 to " + file + ".", onEdt(panel::getStatusText)),
                () -> assertArrayEquals(configBefore, Files.readAllBytes(configFile())),
                () -> assertEquals(modifiedBefore, Files.getLastModifiedTime(configFile())),
                () -> assertEquals(List.of(file), filesIn(exportFolder())),
                () -> assertEquals(before, snapshot(panel)),
                () -> assertTrue(onEdt(window.action()::isEnabled)));
    }

    @Test
    @DisplayName("A failure while writing is shown as an error on the status line, and a retry succeeds")
    void failureOnStatusLine() throws IOException {
        writeSavedCycle();
        ManualExecutor manualExecutor = new ManualExecutor();
        Window window = open(manualExecutor);
        Path folder = exportFolder();
        dialogs.choose(folder.resolve("december.pdf"));
        onEdt(window.action()::start);
        // The folder disappears after it was chosen and before the document is written.
        Files.delete(folder);
        manualExecutor.runNext();
        waitOnEdtUntil(() -> !window.action().isBusy(), "the export fails");
        assertAll(
                () -> assertEquals(MainPanel.StatusSeverity.ERROR, onEdt(window.panel()::getStatusSeverity)),
                () -> assertTrue(onEdt(window.panel()::getStatusText).startsWith("Could not export December 2026 ("),
                        () -> onEdt(window.panel()::getStatusText)),
                () -> assertTrue(onEdt(window.panel()::getStatusText).endsWith("No document was saved.")),
                () -> assertFalse(Files.exists(folder)),
                () -> assertTrue(onEdt(window.action()::isEnabled)));

        dialogs.choose(exportFolder().resolve("december.pdf"));
        onEdt(window.action()::start);
        manualExecutor.runNext();
        waitOnEdtUntil(() -> !window.action().isBusy(), "the retry finishes");
        assertAll(
                () -> assertEquals(MainPanel.StatusSeverity.INFO, onEdt(window.panel()::getStatusSeverity)),
                () -> assertTrue(Files.isRegularFile(folder.resolve("december.pdf"))));
    }

    @Test
    @DisplayName("The page drawn is the same whichever theme the window uses")
    void independentOfTheme() throws IOException {
        writeSavedCycle();
        Window window = open();
        CalendarExportRequest request = request(window.panel());
        byte[] light = pageContent(request);
        assertTrue(FlatLafExtension.changeTheme(ApplicationTheme.DARK, window.panel(), window.panel()::refreshTheme));
        byte[] dark = pageContent(request);
        assertArrayEquals(light, dark);
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private record Snapshot(WorkSchedule active, CalendarView view, YearMonth cursor, LocalDate selected,
                            Object remoteWeeks, Object onSiteWeeks, Object type, Object onSiteDay) {
    }

    private static Snapshot snapshot(MainPanel panel) {
        return onEdt(() -> new Snapshot(panel.getActiveSchedule(), panel.getView(), panel.getNavigationCursor(),
                panel.getSelectedWeekStart(), panel.getRemoteWeeksSpinner().getValue(),
                panel.getOnSiteWeeksSpinner().getValue(), panel.getScheduleTypeComboBox().getSelectedItem(),
                panel.getOnSiteDayComboBox().getSelectedItem()));
    }

    private static CalendarExportRequest request(MainPanel panel) {
        return onEdt(panel::exportRequest).orElseThrow();
    }

    /**
     * The drawing instructions of the exported page. The whole file differs between two exports,
     * because PDFBox gives each document a unique identifier.
     */
    private static byte[] pageContent(CalendarExportRequest request) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new PdfCalendarExporter().writeTo(request, output);
        try (PDDocument document = Loader.loadPDF(output.toByteArray());
             InputStream content = document.getPage(0).getContents()) {
            return content.readAllBytes();
        }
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

    /** Opens the monthly view of December 2026 and selects a row there. */
    private static void selectWeekInMonthly(MainPanel panel) {
        onEdt(() -> panel.getMonthlyViewButton().doClick(0));
        selectWeek(panel, WEEK_OF_DECEMBER_6);
    }

    /** Makes every later configuration write fail: a non-empty directory cannot be replaced. */
    private void blockWrites() throws IOException {
        Files.delete(configFile());
        Files.createDirectories(configFile());
        Files.writeString(configFile().resolve("keep"), "content");
    }

    private static List<Path> filesIn(Path folder) throws IOException {
        try (var files = Files.list(folder)) {
            return files.sorted().toList();
        }
    }
}
