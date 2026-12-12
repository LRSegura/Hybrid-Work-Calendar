package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import javax.swing.JFormattedTextField;
import javax.swing.JSpinner;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import com.github.lrsegura.hybridworkcalendar.config.ScheduleConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Headless checks of how the window content saves and restores the cycle. Every test uses its own
 * temporary configuration file, never the real one in the user's home.
 */
@ExtendWith(FlatLafExtension.class)
class MainPanelPersistenceTest {

    /** Friday, December 11, 2026, at noon UTC. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);
    private static final LocalDate WEEK_OF_DECEMBER_6 = LocalDate.of(2026, 12, 6);
    private static final String NO_CYCLE_CONTENT =
            "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n";

    @TempDir
    Path temporaryDirectory;

    private ExecutorService ioExecutor;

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

    /** Opens the window content as at application startup and waits until loading finishes. */
    private MainPanel start() {
        ScheduleConfigStore store = new ScheduleConfigStore(configFile());
        MainPanel panel = onEdt(() -> new MainPanel(CLOCK, store, ioExecutor));
        waitUntilIdle(panel);
        return panel;
    }

    private void writeConfig(String content) throws IOException {
        Files.createDirectories(configFile().getParent());
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
    }

    @Test
    @DisplayName("T26 the first start creates the file and opens without a cycle")
    void firstStartCreatesFile() throws IOException {
        MainPanel panel = start();
        assertAll(
                () -> assertEquals(NO_CYCLE_CONTENT, Files.readString(configFile())),
                () -> assertNull(onEdt(panel::getActiveSchedule)),
                () -> assertNull(onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(" ", onEdt(panel::getStatusText)),
                () -> assertTrue(onEdt(() -> panel.getResetButton().isEnabled())),
                () -> assertFalse(onEdt(() -> panel.getGenerateButton().isEnabled())));
    }

    @Test
    @DisplayName("T26 a configuration that cannot be created is reported and the neutral view still opens")
    void firstStartWithoutWritableLocation() throws IOException {
        Files.writeString(temporaryDirectory.resolve(".hybrid-work-calendar"), "a file, not a directory");
        MainPanel panel = start();
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Could not create the configuration file")),
                () -> assertEquals(CalendarStyle.color(CalendarStyle.STATUS_ERROR_TEXT), onEdt(panel::getStatusColor)),
                () -> assertNull(onEdt(panel::getActiveSchedule)),
                () -> assertEquals(YearMonth.of(2026, 12), onEdt(panel::getVisibleMonth).getYearMonth()));
    }

    @Test
    @DisplayName("RF-01 a saved cycle is restored at startup without Generate, showing the current month")
    void restoresSavedCycle() throws IOException {
        LocalDate reference = LocalDate.of(2025, 1, 5);
        writeConfig("schemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2025-01-05\n");

        MainPanel panel = start();

        WorkSchedule expected = new WorkSchedule(reference, 2, 2);
        assertAll(
                () -> assertEquals(expected, onEdt(panel::getActiveSchedule)),
                () -> assertEquals(reference, onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(reference, onEdt(() -> panel.getCalendarPanel().getSelectedWeekStart())),
                () -> assertEquals(2, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())),
                () -> assertEquals(2, onEdt(() -> panel.getOnSiteWeeksSpinner().getValue())),
                () -> assertEquals("2", onEdt(() -> textOf(panel.getRemoteWeeksSpinner()))),
                () -> assertEquals("Jan 5 – Jan 11, 2025", onEdt(panel::getSelectedWeekText)),
                () -> assertEquals(YearMonth.of(2026, 12), onEdt(panel::getVisibleMonth).getYearMonth()),
                () -> assertEquals("Restored the saved cycle.", onEdt(panel::getStatusText)),
                () -> assertTrue(onEdt(() -> panel.getGenerateButton().isEnabled())));
        assertCellsMatch(panel, expected);
    }

    @Test
    @DisplayName("T27 a generated cycle is saved and restored by the next start")
    void generatedCycleSurvivesRestart() throws IOException {
        MainPanel first = start();
        selectWeek(first, WEEK_OF_DECEMBER_13);
        setSpinners(first, 2, 2);
        generate(first);

        assertEquals("schemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\n",
                Files.readString(configFile()));

        MainPanel second = start();
        assertAll(
                () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(second::getActiveSchedule)),
                () -> assertEquals(WEEK_OF_DECEMBER_13, onEdt(second::getSelectedWeekStart)));
        assertCellsMatch(second, new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2));
    }

    @Test
    @DisplayName("T28 an invalid file shows a warning, opens neutral and is not overwritten")
    void invalidFileIsReportedAndKept() throws IOException {
        String content = "schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-14\n";
        writeConfig(content);

        MainPanel panel = start();

        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).contains("must be a Sunday"),
                        () -> onEdt(panel::getStatusText)),
                () -> assertEquals(CalendarStyle.color(CalendarStyle.STATUS_ERROR_TEXT), onEdt(panel::getStatusColor)),
                () -> assertNull(onEdt(panel::getActiveSchedule)),
                () -> assertNull(onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(3, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())),
                () -> assertEquals(content, Files.readString(configFile())));
        assertCellsMatch(panel, null);

        // An explicit Generate may replace the invalid file.
        selectWeek(panel, WEEK_OF_DECEMBER_13);
        generate(panel);
        assertEquals("schemaVersion=1\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n",
                Files.readString(configFile()));
    }

    @Test
    @DisplayName("T28 an unknown schema version is reported and the file is kept")
    void unknownSchemaVersionIsKept() throws IOException {
        String content = "schemaVersion=2\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n";
        writeConfig(content);
        MainPanel panel = start();
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).contains("unknown schemaVersion '2'")),
                () -> assertNull(onEdt(panel::getActiveSchedule)),
                () -> assertEquals(content, Files.readString(configFile())));
    }

    @Test
    @DisplayName("T29 a reset is saved, and the next start does not bring the cycle back")
    void resetSurvivesRestart() throws IOException {
        MainPanel first = start();
        selectWeek(first, WEEK_OF_DECEMBER_13);
        generate(first);
        reset(first);

        assertAll(
                () -> assertEquals(NO_CYCLE_CONTENT, Files.readString(configFile())),
                () -> assertNull(onEdt(first::getActiveSchedule)));

        MainPanel second = start();
        assertAll(
                () -> assertNull(onEdt(second::getActiveSchedule)),
                () -> assertNull(onEdt(second::getSelectedWeekStart)),
                () -> assertEquals(3, onEdt(() -> second.getRemoteWeeksSpinner().getValue())),
                () -> assertEquals(1, onEdt(() -> second.getOnSiteWeeksSpinner().getValue())));
        assertCellsMatch(second, null);
    }

    @Test
    @DisplayName("T30 a failed save shows an error and keeps the previous cycle; a failed reset changes nothing")
    void writeErrorsKeepPreviousState() throws IOException {
        MainPanel panel = start();
        selectWeek(panel, WEEK_OF_DECEMBER_13);
        generate(panel);
        WorkSchedule previous = onEdt(panel::getActiveSchedule);

        // Make every later write fail: a non-empty directory cannot be replaced by the new file.
        Files.delete(configFile());
        Files.createDirectories(configFile());
        Files.writeString(configFile().resolve("keep"), "content");

        selectWeek(panel, WEEK_OF_DECEMBER_6);
        setSpinners(panel, 2, 2);
        generate(panel);
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Could not save the cycle ("),
                        () -> onEdt(panel::getStatusText)),
                () -> assertTrue(onEdt(panel::getStatusText).endsWith("The previous cycle is still active.")),
                () -> assertEquals(CalendarStyle.color(CalendarStyle.STATUS_ERROR_TEXT), onEdt(panel::getStatusColor)),
                () -> assertEquals(previous, onEdt(panel::getActiveSchedule)),
                () -> assertTrue(onEdt(panel::getActiveCycleText).contains("3 remote weeks + 1 on-site week")));
        assertCellsMatch(panel, previous);

        onEdt(() -> panel.getNextMonthButton().doClick(0));
        reset(panel);
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Could not reset the saved configuration (")),
                () -> assertEquals(previous, onEdt(panel::getActiveSchedule)),
                () -> assertEquals(WEEK_OF_DECEMBER_6, onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(2, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())),
                () -> assertEquals(YearMonth.of(2027, 1), onEdt(panel::getVisibleMonth).getYearMonth()),
                () -> assertEquals("content", Files.readString(configFile().resolve("keep"))),
                () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        assertCellsMatch(panel, previous);
    }

    @Test
    @DisplayName("T31 / T24 selection, spinners, navigation and invalid input never touch the file")
    void pendingChangesAreNotSaved() throws IOException {
        MainPanel panel = start();
        selectWeek(panel, WEEK_OF_DECEMBER_13);
        generate(panel);
        byte[] before = Files.readAllBytes(configFile());
        FileTime modifiedBefore = Files.getLastModifiedTime(configFile());

        selectWeek(panel, WEEK_OF_DECEMBER_6);
        setSpinners(panel, 5, 4);
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        onEdt(() -> panel.getPreviousMonthButton().doClick(0));
        onEdt(() -> panel.getTodayButton().doClick(0));
        onEdt(() -> panel.getCalendarPanel().moveFocus(2));
        onEdt(() -> textField(panel.getOnSiteWeeksSpinner()).setText("99"));
        generate(panel);

        assertAll(
                () -> assertArrayEquals(before, Files.readAllBytes(configFile())),
                () -> assertEquals(modifiedBefore, Files.getLastModifiedTime(configFile())),
                () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()),
                () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1), onEdt(panel::getActiveSchedule)));
    }

    @Test
    @DisplayName("Generate saves first and applies only after the save completes; controls wait meanwhile")
    void savesBeforeApplying() throws IOException {
        ManualExecutor manualExecutor = new ManualExecutor();
        ScheduleConfigStore store = new ScheduleConfigStore(configFile());
        MainPanel panel = onEdt(() -> new MainPanel(CLOCK, store, manualExecutor));

        // The startup load is pending: Reset waits for it.
        assertAll(
                () -> assertTrue(onEdt(panel::isBusy)),
                () -> assertFalse(onEdt(() -> panel.getResetButton().isEnabled())));
        manualExecutor.runNext();
        waitUntilIdle(panel);

        selectWeek(panel, WEEK_OF_DECEMBER_13);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        assertAll(
                () -> assertTrue(onEdt(panel::isBusy)),
                () -> assertFalse(onEdt(() -> panel.getGenerateButton().isEnabled())),
                () -> assertFalse(onEdt(() -> panel.getResetButton().isEnabled())),
                () -> assertNull(onEdt(panel::getActiveSchedule), "Not applied before it is saved"),
                () -> assertEquals(NO_CYCLE_CONTENT, Files.readString(configFile())));

        // A second Generate or Reset while saving starts no other operation.
        onEdt(() -> panel.getGenerateButton().doClick(0));
        onEdt(() -> panel.getResetButton().doClick(0));
        assertEquals(1, manualExecutor.pendingCount());

        manualExecutor.runNext();
        waitUntilIdle(panel);
        assertAll(
                () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1), onEdt(panel::getActiveSchedule)),
                () -> assertEquals("Calendar generated and saved.", onEdt(panel::getStatusText)),
                () -> assertTrue(onEdt(() -> panel.getGenerateButton().isEnabled())),
                () -> assertTrue(onEdt(() -> panel.getResetButton().isEnabled())),
                () -> assertEquals(0, manualExecutor.pendingCount()));
    }

    // ---- Helpers ---------------------------------------------------------------------------

    /** Queues tasks until the test runs them, on the test thread rather than the EDT. */
    private static final class ManualExecutor implements Executor {

        private final Queue<Runnable> tasks = new ArrayDeque<>();

        @Override
        public synchronized void execute(Runnable task) {
            tasks.add(task);
        }

        void runNext() {
            Runnable task;
            synchronized (this) {
                task = tasks.remove();
            }
            task.run();
        }

        synchronized int pendingCount() {
            return tasks.size();
        }
    }

    private static void waitUntilIdle(MainPanel panel) {
        waitOnEdtUntil(() -> !panel.isBusy(), "the configuration operation finishes");
    }

    private static void generate(MainPanel panel) {
        onEdt(() -> panel.getGenerateButton().doClick(0));
        waitUntilIdle(panel);
    }

    private static void reset(MainPanel panel) {
        onEdt(() -> panel.getResetButton().doClick(0));
        waitUntilIdle(panel);
    }

    private static void selectWeek(MainPanel panel, LocalDate weekStart) {
        onEdt(() -> {
            CalendarPanel calendar = panel.getCalendarPanel();
            int row = calendar.getVisibleMonth().getWeekStarts().indexOf(weekStart);
            assertTrue(row >= 0, () -> weekStart + " is not visible");
            calendar.moveFocus(-CalendarMonth.WEEK_COUNT);
            calendar.moveFocus(row);
            calendar.selectFocusedWeek();
        });
    }

    private static void setSpinners(MainPanel panel, int remoteWeeks, int onSiteWeeks) {
        onEdt(() -> {
            panel.getRemoteWeeksSpinner().setValue(remoteWeeks);
            panel.getOnSiteWeeksSpinner().setValue(onSiteWeeks);
        });
    }

    private static JFormattedTextField textField(JSpinner spinner) {
        return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
    }

    private static String textOf(JSpinner spinner) {
        return textField(spinner).getText();
    }

    private List<Path> filesInConfigDirectory() throws IOException {
        try (Stream<Path> files = Files.list(configFile().getParent())) {
            return files.map(Path::getFileName).toList();
        }
    }

    /** Checks every cell against the schedule; null means no work colors at all. */
    private static void assertCellsMatch(MainPanel panel, WorkSchedule schedule) {
        List<DayCell> cells = onEdt(() -> panel.getCalendarPanel().getCells());
        for (DayCell cell : cells) {
            LocalDate date = cell.getDate();
            WorkMode expected = schedule == null || CalendarMonth.isWeekend(date) ? null : schedule.getWorkMode(date);
            assertEquals(expected, cell.getWorkMode(), date::toString);
        }
    }
}
