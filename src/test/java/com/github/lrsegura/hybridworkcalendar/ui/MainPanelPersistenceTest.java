package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Properties;
import java.util.Set;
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

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Headless checks of how the window content saves and restores the cycle. Every test uses its own
 * temporary configuration file, never the real one in the user's home.
 */
@ExtendWith(FlatLafExtension.class)
class MainPanelPersistenceTest {

    /** Friday, December 11, 2026, at noon UTC. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);
    private static final LocalDate WEEK_OF_DECEMBER_6 = LocalDate.of(2026, 12, 6);
    private static final String NO_CYCLE_CONTENT =
            "schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=LIGHT\n";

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
        ApplicationConfigStore store = new ApplicationConfigStore(configFile());
        MainPanel panel = startPanel(CLOCK, store, ioExecutor);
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
                () -> assertEquals(NO_CYCLE_CONTENT + "language=ENGLISH\n", Files.readString(configFile())),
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
                () -> assertTrue(onEdt(() -> panel.getGenerateButton().isEnabled())),
                () -> assertEquals(ScheduleType.WEEKLY, onEdt(() -> panel.getScheduleTypeComboBox().getSelectedItem())),
                () -> assertTrue(onEdt(panel::isShowingWeeklyControls)),
                () -> assertEquals("schemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2025-01-05\n",
                        Files.readString(configFile()), "a version 1 file is not rewritten at startup"));
        assertCellsMatch(panel, expected);
    }

    @Test
    @DisplayName("A saved single-day schedule is restored at startup with its type, day and week")
    void restoresSingleDaySchedule() throws IOException {
        String content = "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2025-01-05\n"
                + "onSiteDay=THURSDAY\ntheme=LIGHT\n";
        writeConfig(content);

        MainPanel panel = start();

        WorkSchedule expected = WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2025, 1, 5), DayOfWeek.THURSDAY);
        assertAll(
                () -> assertEquals(expected, onEdt(panel::getActiveSchedule)),
                () -> assertEquals(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS,
                        onEdt(() -> panel.getScheduleTypeComboBox().getSelectedItem())),
                () -> assertEquals(DayOfWeek.THURSDAY, onEdt(() -> panel.getOnSiteDayComboBox().getSelectedItem())),
                () -> assertTrue(onEdt(panel::isShowingSingleDayControls)),
                () -> assertEquals(LocalDate.of(2025, 1, 5), onEdt(() -> panel.getCalendarPanel().getSelectedWeekStart())),
                () -> assertEquals(3, onEdt(() -> panel.getRemoteWeeksSpinner().getValue()), "weekly drafts stay initial"),
                () -> assertEquals(YearMonth.of(2026, 12), onEdt(panel::getVisibleMonth).getYearMonth()),
                () -> assertEquals("Restored the saved cycle.", onEdt(panel::getStatusText)),
                () -> assertEquals("Active: Thursday every 4 weeks", onEdt(panel::getActiveCycleSummaryText)),
                () -> assertTrue(onEdt(() -> panel.getGenerateButton().isEnabled())),
                () -> assertEquals(content, Files.readString(configFile())));
        assertCellsMatch(panel, expected);
    }

    @Test
    @DisplayName("A generated single-day schedule is saved and restored by the next start")
    void generatedSingleDaySurvivesRestart() throws IOException {
        MainPanel first = start();
        generateSingleDay(first, WEEK_OF_DECEMBER_13, DayOfWeek.WEDNESDAY);

        assertEquals("schemaVersion=3\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-12-13\n"
                + "onSiteDay=WEDNESDAY\ntheme=LIGHT\nlanguage=ENGLISH\n", Files.readString(configFile()));

        MainPanel second = start();
        WorkSchedule expected = WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_DECEMBER_13, DayOfWeek.WEDNESDAY);
        assertAll(
                () -> assertEquals(expected, onEdt(second::getActiveSchedule)),
                () -> assertEquals(DayOfWeek.WEDNESDAY, onEdt(() -> second.getOnSiteDayComboBox().getSelectedItem())));
        assertCellsMatch(second, expected);
    }

    @Test
    @DisplayName("Generate migrates a version 1 file; a weekly schedule after a single-day one leaves no stale day")
    void generateMigratesAndSwitchesTypes() throws IOException {
        writeConfig("schemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\ntheme=DARK\n");
        MainPanel panel = start();
        generateSingleDay(panel, WEEK_OF_DECEMBER_6, DayOfWeek.FRIDAY);
        assertEquals("schemaVersion=3\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-12-06\n"
                + "onSiteDay=FRIDAY\ntheme=DARK\n", Files.readString(configFile()));

        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.WEEKLY));
        generate(panel);
        assertEquals("schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=2\nonSiteWeeks=2\n"
                + "referenceWeekStart=2026-12-06\ntheme=DARK\n", Files.readString(configFile()));
    }

    @Test
    @DisplayName("Reset after a single-day schedule is saved, and the next start does not bring it back")
    void singleDayResetSurvivesRestart() throws IOException {
        MainPanel first = start();
        generateSingleDay(first, WEEK_OF_DECEMBER_13, DayOfWeek.MONDAY);
        reset(first);
        assertEquals(NO_CYCLE_CONTENT + "language=ENGLISH\n", Files.readString(configFile()));

        MainPanel second = start();
        assertAll(
                () -> assertNull(onEdt(second::getActiveSchedule)),
                () -> assertEquals(ScheduleType.WEEKLY, onEdt(() -> second.getScheduleTypeComboBox().getSelectedItem())),
                () -> assertNull(onEdt(() -> second.getOnSiteDayComboBox().getSelectedItem())));
        assertCellsMatch(second, null);
    }

    @Test
    @DisplayName("An invalid single-day file shows a warning, opens neutral in the weekly cycle and is not overwritten")
    void invalidSingleDayFileIsKept() throws IOException {
        String content = "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nreferenceWeekStart=2026-12-13\n"
                + "onSiteDay=SATURDAY\n";
        writeConfig(content);
        MainPanel panel = start();
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).contains("'onSiteDay' must be a working day"),
                        () -> onEdt(panel::getStatusText)),
                () -> assertNull(onEdt(panel::getActiveSchedule)),
                () -> assertEquals(ScheduleType.WEEKLY, onEdt(() -> panel.getScheduleTypeComboBox().getSelectedItem())),
                () -> assertEquals(content, Files.readString(configFile())));
        assertCellsMatch(panel, null);
    }

    @Test
    @DisplayName("A failed single-day save keeps the previous weekly cycle; a failed reset keeps the single-day one")
    void singleDayWriteErrorsKeepPreviousState() throws IOException {
        MainPanel panel = start();
        selectWeek(panel, WEEK_OF_DECEMBER_13);
        generate(panel);
        WorkSchedule weekly = onEdt(panel::getActiveSchedule);

        blockWrites();
        generateSingleDay(panel, WEEK_OF_DECEMBER_6, DayOfWeek.TUESDAY);
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Could not save the cycle (")),
                () -> assertEquals(weekly, onEdt(panel::getActiveSchedule)),
                () -> assertEquals("Active: 3 remote + 1 on-site", onEdt(panel::getActiveCycleSummaryText)));
        assertCellsMatch(panel, weekly);

        unblockWrites();
        generate(panel);
        WorkSchedule singleDay = WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_DECEMBER_6, DayOfWeek.TUESDAY);
        assertEquals(singleDay, onEdt(panel::getActiveSchedule));

        blockWrites();
        reset(panel);
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Could not reset the saved configuration (")),
                () -> assertEquals(singleDay, onEdt(panel::getActiveSchedule)),
                () -> assertEquals(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS,
                        onEdt(() -> panel.getScheduleTypeComboBox().getSelectedItem())),
                () -> assertEquals(DayOfWeek.TUESDAY, onEdt(() -> panel.getOnSiteDayComboBox().getSelectedItem())));
        assertCellsMatch(panel, singleDay);
    }

    @Test
    @DisplayName("A first single-day Generate that fails to save leaves the calendar neutral")
    void firstFailedSingleDayGenerateStaysNeutral() throws IOException {
        MainPanel panel = start();
        blockWrites();
        generateSingleDay(panel, WEEK_OF_DECEMBER_13, DayOfWeek.WEDNESDAY);
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Could not save the cycle (")),
                () -> assertNull(onEdt(panel::getActiveSchedule)));
        assertCellsMatch(panel, null);
    }

    @Test
    @DisplayName("T27 a generated cycle is saved and restored by the next start")
    void generatedCycleSurvivesRestart() throws IOException {
        MainPanel first = start();
        selectWeek(first, WEEK_OF_DECEMBER_13);
        setSpinners(first, 2, 2);
        generate(first);

        assertEquals("schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=2\nonSiteWeeks=2\n"
                + "referenceWeekStart=2026-12-13\ntheme=LIGHT\nlanguage=ENGLISH\n", Files.readString(configFile()));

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
        assertEquals("schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
                + "referenceWeekStart=2026-12-13\ntheme=LIGHT\n", Files.readString(configFile()));
    }

    @Test
    @DisplayName("T28 an unknown schema version is reported and the file is kept")
    void unknownSchemaVersionIsKept() throws IOException {
        String content = "schemaVersion=4\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n";
        writeConfig(content);
        MainPanel panel = start();
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).contains("unknown schemaVersion '4'")),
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
                () -> assertEquals(NO_CYCLE_CONTENT + "language=ENGLISH\n", Files.readString(configFile())),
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
    @DisplayName("Single-day type, day and row changes never touch the file")
    void pendingSingleDayChangesAreNotSaved() throws IOException {
        MainPanel panel = start();
        generateSingleDay(panel, WEEK_OF_DECEMBER_13, DayOfWeek.WEDNESDAY);
        byte[] before = Files.readAllBytes(configFile());
        FileTime modifiedBefore = Files.getLastModifiedTime(configFile());

        onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.FRIDAY));
        selectWeek(panel, WEEK_OF_DECEMBER_6);
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.WEEKLY));
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS));
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        onEdt(() -> panel.getTodayButton().doClick(0));

        assertAll(
                () -> assertArrayEquals(before, Files.readAllBytes(configFile())),
                () -> assertEquals(modifiedBefore, Files.getLastModifiedTime(configFile())),
                () -> assertEquals(WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_DECEMBER_13, DayOfWeek.WEDNESDAY),
                        onEdt(panel::getActiveSchedule)));
    }

    @Test
    @DisplayName("Edits made while a single-day schedule is saving are neither applied nor saved with it")
    void editsDuringSaveStayPending() throws IOException {
        ManualExecutor manualExecutor = new ManualExecutor();
        MainPanel panel = startPanel(CLOCK, new ApplicationConfigStore(configFile()), manualExecutor);
        onEdt(() -> {
            panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.WEDNESDAY);
        });
        selectWeek(panel, WEEK_OF_DECEMBER_13);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        assertTrue(onEdt(panel::isBusy));

        // While saving: another day, another row, then the other type.
        onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.FRIDAY));
        selectWeek(panel, WEEK_OF_DECEMBER_6);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        assertEquals(1, manualExecutor.pendingCount(), "no second Generate while saving");

        manualExecutor.runNext();
        waitUntilIdle(panel);
        WorkSchedule captured = WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_DECEMBER_13, DayOfWeek.WEDNESDAY);
        assertAll(
                () -> assertEquals(captured, onEdt(panel::getActiveSchedule)),
                () -> assertEquals(captured, new ApplicationConfigStore(configFile()).load().schedule().orElseThrow()),
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Calendar generated and saved. Settings changed"),
                        () -> onEdt(panel::getStatusText)),
                () -> assertEquals(DayOfWeek.FRIDAY, onEdt(() -> panel.getOnSiteDayComboBox().getSelectedItem())),
                () -> assertEquals(WEEK_OF_DECEMBER_6, onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(0, manualExecutor.pendingCount()));
        assertCellsMatch(panel, captured);
    }

    @Test
    @DisplayName("Generate saves first and applies only after the save completes; controls wait meanwhile")
    void savesBeforeApplying() throws IOException {
        ManualExecutor manualExecutor = new ManualExecutor();
        ApplicationConfigStore store = new ApplicationConfigStore(configFile());
        MainPanel panel = startPanel(CLOCK, store, manualExecutor);
        // The configuration was read before the panel was created: no file operation is queued.
        assertAll(
                () -> assertFalse(onEdt(panel::isBusy)),
                () -> assertEquals(0, manualExecutor.pendingCount()));

        selectWeek(panel, WEEK_OF_DECEMBER_13);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        assertAll(
                () -> assertTrue(onEdt(panel::isBusy)),
                () -> assertFalse(onEdt(() -> panel.getGenerateButton().isEnabled())),
                () -> assertFalse(onEdt(() -> panel.getResetButton().isEnabled())),
                () -> assertNull(onEdt(panel::getActiveSchedule), "Not applied before it is saved"),
                () -> assertEquals(NO_CYCLE_CONTENT + "language=ENGLISH\n", Files.readString(configFile())));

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

    @Test
    @DisplayName("Switching views, year navigation, opening months and Today never touch the file")
    void annualNavigationIsNotSaved() throws IOException {
        MainPanel panel = start();
        selectWeek(panel, WEEK_OF_DECEMBER_13);
        generate(panel);
        byte[] before = Files.readAllBytes(configFile());
        FileTime modifiedBefore = Files.getLastModifiedTime(configFile());

        onEdt(() -> {
            panel.getAnnualViewButton().doClick(0);
            panel.getNextMonthButton().doClick(0);
            panel.getNextMonthButton().doClick(0);
            panel.getPreviousMonthButton().doClick(0);
            panel.getAnnualCalendarPanel().getMonthPanels().get(Month.MARCH.ordinal()).getHeadingButton().doClick(0);
            panel.getAnnualViewButton().doClick(0);
            panel.getTodayButton().doClick(0);
            panel.getMonthlyViewButton().doClick(0);
        });
        waitUntilIdle(panel);

        assertAll(
                () -> assertArrayEquals(before, Files.readAllBytes(configFile())),
                () -> assertEquals(modifiedBefore, Files.getLastModifiedTime(configFile())),
                () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()),
                () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1), onEdt(panel::getActiveSchedule)));
    }

    @Test
    @DisplayName("The view, year and scroll position are not saved: a restart opens Monthly in the current month")
    void restartOpensMonthly() throws IOException {
        MainPanel panel = start();
        generateSingleDay(panel, WEEK_OF_DECEMBER_13, DayOfWeek.WEDNESDAY);
        onEdt(() -> {
            panel.getAnnualViewButton().doClick(0);
            panel.getNextMonthButton().doClick(0);
            panel.getNextMonthButton().doClick(0);
        });
        assertEquals(YearMonth.of(2028, 12), onEdt(panel::getNavigationCursor));

        MainPanel restarted = start();
        Properties saved = new Properties();
        try (var reader = Files.newBufferedReader(configFile(), StandardCharsets.ISO_8859_1)) {
            saved.load(reader);
        }
        assertAll(
                () -> assertEquals(CalendarView.MONTHLY, onEdt(restarted::getView)),
                () -> assertTrue(onEdt(() -> restarted.getMonthlyViewButton().isSelected())),
                () -> assertEquals(YearMonth.of(2026, 12), onEdt(restarted::getNavigationCursor)),
                () -> assertEquals(WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_DECEMBER_13, DayOfWeek.WEDNESDAY),
                        onEdt(restarted::getActiveSchedule)),
                () -> assertEquals(Set.of("schemaVersion", "scheduleType", "referenceWeekStart", "onSiteDay", "theme",
                        "language"), saved.stringPropertyNames()));
    }

    @Test
    @DisplayName("A failed Generate or Reset from Annual keeps the view, the year, the active cycle and the file")
    void annualWriteErrorsKeepState() throws IOException {
        MainPanel panel = start();
        selectWeek(panel, WEEK_OF_DECEMBER_13);
        generate(panel);
        WorkSchedule previous = onEdt(panel::getActiveSchedule);
        blockWrites();

        selectWeek(panel, WEEK_OF_DECEMBER_6);
        onEdt(() -> {
            panel.getAnnualViewButton().doClick(0);
            panel.getNextMonthButton().doClick(0);
        });
        generate(panel);
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Could not save the cycle (")),
                () -> assertEquals(previous, onEdt(panel::getActiveSchedule)),
                () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)),
                () -> assertEquals(YearMonth.of(2027, 12), onEdt(panel::getNavigationCursor)),
                () -> assertEquals(previous, onEdt(() -> panel.getAnnualCalendarPanel().getWorkSchedule())));

        reset(panel);
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Could not reset the saved configuration (")),
                () -> assertEquals(previous, onEdt(panel::getActiveSchedule)),
                () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)),
                () -> assertEquals(YearMonth.of(2027, 12), onEdt(panel::getNavigationCursor)),
                () -> assertEquals(WEEK_OF_DECEMBER_6, onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals("content", Files.readString(configFile().resolve("keep"))));
    }

    @Test
    @DisplayName("Switching views and years while Generate saves: the captured cycle colors the year in view afterwards")
    void annualNavigationDuringSave() throws IOException {
        ManualExecutor manualExecutor = new ManualExecutor();
        MainPanel panel = startPanel(CLOCK, new ApplicationConfigStore(configFile()), manualExecutor);
        selectWeek(panel, WEEK_OF_DECEMBER_13);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        assertTrue(onEdt(panel::isBusy));

        // While saving: other settings, then the annual view of the next year.
        onEdt(() -> {
            panel.getRemoteWeeksSpinner().setValue(2);
            panel.getAnnualViewButton().doClick(0);
            panel.getNextMonthButton().doClick(0);
        });
        assertAll(
                () -> assertNull(onEdt(() -> panel.getAnnualCalendarPanel().getWorkSchedule()), "not applied before it is saved"),
                () -> assertTrue(onEdt(() -> annualCells(panel).stream().allMatch(cell -> cell.getWorkMode() == null))),
                () -> assertEquals(1, manualExecutor.pendingCount()));

        manualExecutor.runNext();
        waitUntilIdle(panel);
        WorkSchedule captured = new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1);
        assertAll(
                () -> assertEquals(captured, onEdt(panel::getActiveSchedule)),
                () -> assertEquals(captured, new ApplicationConfigStore(configFile()).load().schedule().orElseThrow()),
                () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)),
                () -> assertEquals(YearMonth.of(2027, 12), onEdt(panel::getNavigationCursor)),
                () -> assertEquals(Year.of(2027), onEdt(() -> panel.getAnnualCalendarPanel().getYear())),
                () -> assertEquals(2, onEdt(() -> panel.getRemoteWeeksSpinner().getValue()), "still pending"),
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Calendar generated and saved. Settings changed")),
                () -> assertEquals(0, manualExecutor.pendingCount()));
        for (CompactDayCell cell : onEdt(() -> annualCells(panel))) {
            LocalDate date = cell.getDate();
            assertEquals(CalendarMonth.isWeekend(date) ? null : captured.getWorkMode(date), cell.getWorkMode(), date::toString);
        }
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private static List<CompactDayCell> annualCells(MainPanel panel) {
        return panel.getAnnualCalendarPanel().getMonthPanels().stream()
                .flatMap(month -> month.getCells().stream()).filter(cell -> !cell.isPlaceholder()).toList();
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
            calendar.moveFocus(CalendarMonth.WEEK_COUNT);
            calendar.moveFocus(row - CalendarMonth.WEEK_COUNT + 1);
            calendar.selectFocusedWeek();
        });
    }

    /** Makes every later write fail: a non-empty directory cannot be replaced by the new file. */
    private void blockWrites() throws IOException {
        Files.deleteIfExists(configFile());
        Files.createDirectories(configFile());
        Files.writeString(configFile().resolve("keep"), "content");
    }

    private void unblockWrites() throws IOException {
        Files.delete(configFile().resolve("keep"));
        Files.delete(configFile());
    }

    private static void generateSingleDay(MainPanel panel, LocalDate weekStart, DayOfWeek day) {
        onEdt(() -> {
            panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            panel.getOnSiteDayComboBox().setSelectedItem(day);
        });
        selectWeek(panel, weekStart);
        generate(panel);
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
            WorkMode expected = Horizons.expectedMode(date, schedule, LocalDate.now(CLOCK));
            assertEquals(expected, cell.getWorkMode(), date::toString);
        }
    }
}
