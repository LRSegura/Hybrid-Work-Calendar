package com.github.lrsegura.hybridworkcalendar.ui;

import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import javax.swing.AbstractButton;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkScheduleStatistics;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.ui.WorkScheduleStatisticsPanel.Metric;

/**
 * The statistics of the work schedule (RF-26) in the window: they follow the period shown and what
 * is applied, and nothing else. The expected values are counted by hand: February 2027 has four
 * weeks from Monday to Friday, and the cycle of most tests is on-site in the first.
 */
@ExtendWith(FlatLafExtension.class)
class WorkScheduleStatisticsPanelTest {

    private static final String REST = "theme=LIGHT\nlanguage=ENGLISH\n";
    private static final String NO_CYCLE =
            "schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n" + REST;
    private static final String CYCLE = NO_CYCLE.replace("Start=", "Start=2027-01-31");
    private static final String REMOTE = "schemaVersion=3\nscheduleType=FULLY_REMOTE\n" + REST;
    private static final String NONE = "No planned working days in this period";

    @TempDir
    Path temporaryDirectory;

    private final MutableClock clock = new MutableClock("2027-02-01T08:00", ZoneId.of("Europe/Madrid"));
    private final ManualExecutor executor = new ManualExecutor();
    private final ScriptedPlannerDialogs dialogs = new ScriptedPlannerDialogs();
    private MainPanel panel;
    private WorkScheduleStatisticsPanel statistics;
    private VacationPlanner planner;

    private Path configFile() {
        return temporaryDirectory.resolve("config.properties");
    }

    private String config() throws IOException {
        return Files.readString(configFile(), StandardCharsets.ISO_8859_1);
    }

    private void open(String content) throws IOException {
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
        ApplicationConfigStore store = new ApplicationConfigStore(configFile());
        ConfigLoadResult loaded = store.load();
        panel = onEdt(() -> new MainPanel(clock, store, loaded, executor, Messages.of(ApplicationLanguage.ENGLISH)));
        statistics = panel.getStatisticsPanel();
        planner = panel.getPlanner();
        planner.setDialogs(dialogs);
        onEdt(() -> LayoutChecks.show(panel, new Dimension(1100, 760)));
    }

    private static void click(AbstractButton button) {
        onEdt(() -> button.doClick(0));
    }

    private void finish() {
        executor.runAll();
        waitOnEdtUntil(() -> !panel.isBusy() && !planner.isBusy(), "the file operation finishes");
    }

    private void generate() {
        click(panel.getGenerateButton());
        finish();
    }

    /** Makes the next save fail, until {@link #allowSaves}. */
    private void refuseSaves() throws IOException {
        Files.delete(configFile());
        Files.createDirectories(configFile().resolve("inside"));
    }

    private void allowSaves(String content) throws IOException {
        Files.delete(configFile().resolve("inside"));
        Files.delete(configFile());
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
    }

    private void choose(ScheduleType type) {
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(type));
    }

    private void show(PlanningMode mode) {
        click(panel.getModeButton(mode));
    }

    private void applyDays(HolidayCalendar days) {
        dialogs.applied = days;
        click(planner.getHolidaysButton());
    }

    private void simulate(LocalDate start, int days) {
        onEdt(() -> {
            planner.getDaysSpinner().setValue(days);
            planner.chooseDate(start);
        });
    }

    private static LocalDate february(int day) {
        return LocalDate.of(2027, 2, day);
    }

    private List<String> values() {
        return onEdt(() -> Arrays.stream(Metric.values()).map(metric -> statistics.getValueLabel(metric).getText()).toList());
    }

    /** On-site days, remote days, on-site weeks, remote weeks and total, and their distribution. */
    private void assertCounts(int onSiteDays, int remoteDays, int onSiteWeeks, int remoteWeeks) {
        boolean any = onSiteDays + remoteDays > 0;
        assertAll(
                () -> assertTrue(onEdt(statistics::isVisible)),
                () -> assertEquals(List.of("" + onSiteDays, "" + remoteDays, "" + onSiteWeeks, "" + remoteWeeks,
                        "" + (onSiteDays + remoteDays)), values()),
                () -> assertTrue(onEdt(() -> statistics.getValueLabel(Metric.TOTAL_DAYS).getParent().getParent().isVisible())),
                () -> assertEquals(any, onEdt(() -> statistics.getBar().getParent().isVisible())),
                () -> assertEquals(any ? "" : NONE, onEdt(statistics::getMessageText)));
    }

    private void assertUnavailable() {
        assertAll(
                () -> assertTrue(onEdt(statistics::isVisible)),
                () -> assertEquals("No active cycle", onEdt(statistics::getMessageText)),
                () -> assertEquals(List.of("", "", "", "", ""), values()),
                () -> assertFalse(onEdt(() -> statistics.getValueLabel(Metric.TOTAL_DAYS).getParent().getParent().isVisible())),
                () -> assertFalse(onEdt(() -> statistics.getBar().getParent().isVisible())),
                () -> assertEquals("", onEdt(() -> statistics.getShareText(WorkMode.ON_SITE)
                        + statistics.getShareText(WorkMode.REMOTE))));
    }

    private void assertShares(String onSite, String remote) {
        assertEquals(List.of(onSite, remote), onEdt(() -> List.of(statistics.getShareText(WorkMode.ON_SITE),
                statistics.getShareText(WorkMode.REMOTE))));
    }

    // ---- The period shown ------------------------------------------------------------------

    @Test
    @DisplayName("They are those of the period shown, whatever leads to it, and going through periods writes nothing")
    void navigation() throws IOException {
        open(CYCLE);
        assertCounts(5, 15, 1, 3);
        assertShares("25% on-site", "75% remote");
        click(panel.getNextMonthButton());
        // On-site on March 1 to 5 and 29 to 31.
        assertCounts(8, 15, 2, 3);
        assertShares("34.8% on-site", "65.2% remote");
        CalendarPanel monthly = panel.getCalendarPanel();
        onEdt(() -> monthly.dispatchEvent(new MouseWheelEvent(monthly, MouseEvent.MOUSE_WHEEL, 1, 0, 5, 5, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 1)));
        // April: on-site on 1 and 2, and on 26 to 30.
        assertCounts(7, 15, 2, 3);
        click(panel.getAnnualViewButton());
        // From February 1 on: twelve on-site weeks, of 48 up to that of December 26, whose days are all in 2027.
        assertCounts(60, 180, 12, 36);
        click(panel.getNextMonthButton());
        // 260 weekdays from Monday, January 3, 2028 to Friday, December 29: on-site in thirteen weeks.
        assertCounts(65, 195, 13, 39);
        click(panel.getTodayButton());
        assertCounts(60, 180, 12, 36);
        click(onEdt(() -> panel.getAnnualCalendarPanel().getMonthPanels().get(2).getHeadingButton()));
        assertCounts(8, 15, 2, 3);
        click(panel.getTodayButton());
        assertCounts(5, 15, 1, 3);
        assertAll(() -> assertEquals(0, executor.pendingCount()), () -> assertEquals(CYCLE, config()));
    }

    @Test
    @DisplayName("Without a cycle there are none; before it begins they are zero, and the period says why")
    void states() throws IOException {
        open(NO_CYCLE);
        assertUnavailable();
        click(panel.getAnnualViewButton());
        assertUnavailable();
        open(NO_CYCLE.replace("Start=", "Start=2027-03-07"));
        assertCounts(0, 0, 0, 0);
        assertShares("", "");
        click(panel.getNextMonthButton());
        // On-site on March 8 to 12, and remote from the 15th to the 31st.
        assertCounts(5, 13, 1, 3);
        click(panel.getPreviousMonthButton());
        assertCounts(0, 0, 0, 0);
        assertShares("", "");
    }

    @Test
    @DisplayName("A change of day takes the days that pass away, up to the last one, and writes nothing")
    void changeOfDay() throws IOException {
        open(CYCLE);
        clock.set("2027-02-03T00:00");
        onEdt(panel::refreshDate);
        assertCounts(3, 15, 1, 3);
        clock.set("2027-02-26T23:59");
        onEdt(panel::refreshDate);
        assertCounts(0, 1, 0, 1);
        assertShares("0% on-site", "100% remote");
        clock.set("2027-02-27T00:00");
        onEdt(panel::refreshDate);
        assertCounts(0, 0, 0, 0);
        assertAll(() -> assertEquals(0, executor.pendingCount()), () -> assertEquals(CYCLE, config()));
    }

    // ---- What is applied -------------------------------------------------------------------

    @Nested
    @DisplayName("The active cycle")
    class Cycle {

        @Test
        @DisplayName("Pending settings change nothing; Generate counts what it saved, not what was edited meanwhile")
        void generated() throws IOException {
            open(CYCLE);
            onEdt(() -> panel.getRemoteWeeksSpinner().setValue(1));
            assertCounts(5, 15, 1, 3);
            click(panel.getGenerateButton());
            assertCounts(5, 15, 1, 3);
            onEdt(() -> panel.getOnSiteWeeksSpinner().setValue(4));
            finish();
            assertCounts(10, 10, 2, 2);
            assertShares("50% on-site", "50% remote");
        }

        @Test
        @DisplayName("A save that fails, of a cycle or of a reset, leaves them as they were")
        void failures() throws IOException {
            open(CYCLE);
            onEdt(() -> panel.getRemoteWeeksSpinner().setValue(1));
            refuseSaves();
            generate();
            assertCounts(5, 15, 1, 3);
            click(panel.getResetButton());
            finish();
            assertCounts(5, 15, 1, 3);
            allowSaves(CYCLE);
            click(panel.getResetButton());
            finish();
            assertUnavailable();
        }

        @Test
        @DisplayName("One on-site day: its week is on-site; the type counts once applied")
        void singleDay() throws IOException {
            open(CYCLE);
            choose(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.WEDNESDAY));
            assertCounts(5, 15, 1, 3);
            generate();
            assertCounts(1, 19, 1, 3);
            assertShares("5% on-site", "95% remote");
        }

        @Test
        @DisplayName("Work that is not hybrid has none, also while a cycle is set up to replace it, until it is applied")
        void notHybrid() throws IOException {
            open(REMOTE + "lastHybrid.scheduleType=WEEKLY\nlastHybrid.remoteWeeks=3\nlastHybrid.onSiteWeeks=1\n"
                    + "lastHybrid.referenceWeekStart=2027-01-31\n");
            assertFalse(onEdt(statistics::isVisible));
            choose(ScheduleType.WEEKLY);
            assertEquals(PlanningMode.WORK_SCHEDULE, onEdt(panel::getMode));
            assertUnavailable();
            String before = config();
            refuseSaves();
            generate();
            assertUnavailable();
            allowSaves(before);
            generate();
            assertCounts(5, 15, 1, 3);
            choose(ScheduleType.FULLY_ON_SITE);
            assertCounts(5, 15, 1, 3);
            generate();
            assertAll(
                    () -> assertEquals(PlanningMode.VACATION_PLANNER, onEdt(panel::getMode)),
                    () -> assertFalse(onEdt(statistics::isVisible)),
                    () -> assertTrue(onEdt(planner.getSummary()::isVisible)));
        }
    }

    @Nested
    @DisplayName("Registered days and vacations")
    class Plan {

        @Test
        @DisplayName("Each mode has its summary, and going from one to the other changes neither")
        void modes() throws IOException {
            open(CYCLE);
            for (int times = 0; times < 3; times++) {
                show(PlanningMode.VACATION_PLANNER);
                assertAll(
                        () -> assertFalse(onEdt(statistics::isVisible)),
                        () -> assertTrue(onEdt(planner.getSummary()::isVisible)));
                simulate(february(1), 5);
                click(panel.getNextMonthButton());
                show(PlanningMode.WORK_SCHEDULE);
                assertCounts(8, 15, 2, 3);
                click(panel.getPreviousMonthButton());
                assertCounts(5, 15, 1, 3);
                assertFalse(onEdt(planner.getSummary()::isVisible));
            }
            assertEquals(february(1), onEdt(() -> planner.getState().getDraftStart()));
        }

        @Test
        @DisplayName("Both kinds of registered days are left out once they are saved, a date with both only once")
        void registeredDays() throws IOException {
            open(CYCLE);
            applyDays(HolidayCalendar.of(List.of(new Holiday(february(1), "One"), new CompanyDayOff(february(1), "One too"),
                    new CompanyDayOff(february(8), "Two"), new Holiday(february(13), "Saturday"))));
            assertCounts(5, 15, 1, 3);
            finish();
            assertCounts(4, 14, 1, 3);
            applyDays(HolidayCalendar.empty());
            refuseSaves();
            finish();
            assertCounts(4, 14, 1, 3);
        }

        @Test
        @DisplayName("Only the saved vacation is left out: saved, replaced and deleted, not simulated or restored")
        void savedVacation() throws IOException {
            open(CYCLE);
            simulate(february(1), 5);
            assertCounts(5, 15, 1, 3);
            click(planner.getSaveButton());
            assertCounts(5, 15, 1, 3);
            finish();
            assertCounts(0, 15, 0, 3);
            dialogs.confirm = true;
            simulate(february(8), 5);
            assertCounts(0, 15, 0, 3);
            click(planner.getSaveButton());
            finish();
            assertCounts(5, 10, 1, 2);
            assertShares("33.3% on-site", "66.7% remote");
            simulate(february(22), 1);
            click(planner.getRestoreItem());
            assertCounts(5, 10, 1, 2);
            dialogs.confirm = false;
            click(planner.getDeleteItem());
            finish();
            assertCounts(5, 10, 1, 2);
            dialogs.confirm = true;
            click(planner.getDeleteItem());
            finish();
            assertCounts(5, 15, 1, 3);
        }

        @Test
        @DisplayName("A holiday moves the end of the saved vacation, or makes it invalid, and removing it brings it back")
        void vacationAndHolidays() throws IOException {
            open(CYCLE + "vacation.start=2027-02-03\nvacation.days=3\n");
            assertCounts(2, 15, 1, 3);
            applyDays(HolidayCalendar.of(List.of(new Holiday(february(4), ""))));
            finish();
            // Days 3, 5 and 8 are spent.
            assertCounts(2, 14, 1, 3);
            applyDays(HolidayCalendar.of(List.of(new Holiday(february(3), ""))));
            finish();
            // It would start on a holiday, so it is not planned.
            assertCounts(4, 15, 1, 3);
            applyDays(HolidayCalendar.empty());
            finish();
            assertCounts(2, 15, 1, 3);
        }

        @Test
        @DisplayName("Of a vacation in progress the days left are left out; a completed one changes nothing")
        void vacationInTime() throws IOException {
            String vacation = CYCLE + "vacation.start=2027-02-02\nvacation.days=3\n";
            clock.set("2027-02-03T08:00");
            open(vacation);
            assertCounts(1, 15, 1, 3);
            clock.set("2027-02-05T08:00");
            onEdt(panel::refreshDate);
            assertCounts(1, 15, 1, 3);
        }
    }

    // ---- Presentation ----------------------------------------------------------------------

    @Test
    @DisplayName("Another language changes the texts and the decimal sign, not the values, and it comes back")
    void language() throws IOException {
        open(CYCLE + "vacation.start=2027-02-08\nvacation.days=5\n");
        for (int times = 0; times < 2; times++) {
            onEdt(() -> panel.applyLanguage(Messages.of(ApplicationLanguage.SPANISH)));
            assertShares("33,3% presencial", "66,7% remoto");
            assertAll(
                    () -> assertEquals(List.of("5", "10", "1", "2", "15"), values()),
                    () -> assertEquals("Estadísticas de trabajo", onEdt(() -> statistics.getTitleLabel().getText())),
                    () -> assertEquals(List.of("Días presenciales", "Días remotos", "Semanas presenciales", "Semanas remotas",
                            "Total de días laborables"), onEdt(() -> Arrays.stream(Metric.values())
                            .map(metric -> statistics.getCaptionLabel(metric).getText()).toList())),
                    () -> assertEquals("33,3% presencial, 66,7% remoto",
                            onEdt(() -> statistics.getBar().getAccessibleContext().getAccessibleDescription())),
                    () -> assertTrue(onEdt(() -> statistics.getCaptionLabel(Metric.ON_SITE_WEEKS).getToolTipText())
                            .contains("También pueden tener días remotos")),
                    () -> assertTrue(onEdt(() -> statistics.getAccessibleContext().getAccessibleDescription())
                            .contains("a partir de hoy")));
            onEdt(() -> panel.applyLanguage(Messages.of(ApplicationLanguage.ENGLISH)));
            assertShares("33.3% on-site", "66.7% remote");
        }
        onEdt(() -> panel.applyLanguage(Messages.of(ApplicationLanguage.SPANISH)));
        for (int month = 0; month < 3; month++) {
            click(panel.getNextMonthButton());
        }
        applyDays(HolidayCalendar.of(LocalDate.of(2027, 5, 1).datesUntil(LocalDate.of(2027, 6, 1))
                .map(date -> new Holiday(date, "")).toList()));
        finish();
        assertEquals("No hay días laborables planificados en este período", onEdt(statistics::getMessageText));
    }

    @ParameterizedTest
    @EnumSource(ApplicationTheme.class)
    @DisplayName("The bar has the colors of the calendar in proportion to the days, and none for a mode without days")
    void bar(ApplicationTheme theme) {
        onEdt(() -> Appearance.install(theme));
        WorkScheduleStatisticsPanel alone = onEdt(() -> new WorkScheduleStatisticsPanel(Messages.english()));
        int onSite = onEdt(() -> DayCell.modeBackground(WorkMode.ON_SITE).getRGB());
        int remote = onEdt(() -> DayCell.modeBackground(WorkMode.REMOTE).getRGB());
        for (WorkScheduleStatistics shown : List.of(new WorkScheduleStatistics(5, 15, 1, 3),
                new WorkScheduleStatistics(0, 15, 0, 3), new WorkScheduleStatistics(5, 0, 1, 0))) {
            BufferedImage image = onEdt(() -> {
                alone.show(Optional.of(shown));
                alone.getBar().setSize(200, 10);
                BufferedImage painted = new BufferedImage(200, 10, BufferedImage.TYPE_INT_ARGB);
                alone.getBar().paint(painted.getGraphics());
                return painted;
            });
            int limit = 200 * shown.onSiteDays() / shown.totalDays();
            // Away from the outline at both ends.
            for (int x = 3; x < 197; x++) {
                assertEquals(x < limit ? onSite : remote, image.getRGB(x, 5), shown + " at " + x);
            }
        }
        assertNull(onEdt(() -> {
            alone.show(Optional.empty());
            return alone.getBar().getToolTipText();
        }));
    }

    @ParameterizedTest
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("Its size is the same whatever it shows, so nothing moves from one period to another")
    void stableSize(ApplicationLanguage language) {
        WorkScheduleStatisticsPanel alone = onEdt(() -> new WorkScheduleStatisticsPanel(Messages.of(language)));
        Dimension unavailable = onEdt(alone::getPreferredSize);
        for (WorkScheduleStatistics shown : List.of(new WorkScheduleStatistics(0, 0, 0, 0),
                new WorkScheduleStatistics(5, 10, 1, 2), new WorkScheduleStatistics(131, 130, 27, 26))) {
            assertEquals(unavailable, onEdt(() -> {
                alone.show(Optional.of(shown));
                return alone.getPreferredSize();
            }), shown.toString());
        }
    }
}
