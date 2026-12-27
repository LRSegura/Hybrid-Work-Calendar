package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JSpinner;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.VacationDay;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.VacationObjective;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.EventCategory;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.ui.VacationSummaryPanel.Metric;

/**
 * Work that is not hybrid in the window (RF-18): 100% on-site and 100% remote, how they replace a
 * cycle and are replaced by one, and what they leave of the planner, the calendars and the exports.
 */
@ExtendWith(FlatLafExtension.class)
class NonHybridModesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"), ZoneOffset.UTC);
    private static final String REST = "theme=LIGHT\nlanguage=ENGLISH\n";
    private static final String NO_CYCLE =
            "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n" + REST;
    private static final String CYCLE = NO_CYCLE.replace("remoteWeeks=3", "remoteWeeks=2").replace("Start=", "Start=2027-01-17");
    private static final String SINGLE_DAY = "schemaVersion=2\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\n"
            + "referenceWeekStart=2027-01-17\nonSiteDay=TUESDAY\n" + REST;
    private static final String LAST_WEEKLY = "lastHybrid.scheduleType=WEEKLY\nlastHybrid.remoteWeeks=2\n"
            + "lastHybrid.onSiteWeeks=1\nlastHybrid.referenceWeekStart=2027-01-17\n";
    private static final String ON_SITE = "schemaVersion=3\nscheduleType=FULLY_ON_SITE\n" + REST;
    private static final String PLANNER = "holiday.2027-01-21=Sample\nvacation.start=2027-01-11\nvacation.days=10\n";
    private static final WorkSchedule WEEKLY_2X1 = new WorkSchedule(LocalDate.of(2027, 1, 17), 2, 1);

    @TempDir
    Path temporaryDirectory;

    private final ManualExecutor executor = new ManualExecutor();
    private final ScriptedPlannerDialogs dialogs = new ScriptedPlannerDialogs();
    private MainPanel panel;
    private VacationPlanner planner;

    private Path configFile() {
        return temporaryDirectory.resolve("config.properties");
    }

    private String config() throws IOException {
        return Files.readString(configFile(), StandardCharsets.ISO_8859_1);
    }

    private void open(String content) throws IOException {
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
        restart(ApplicationLanguage.ENGLISH);
    }

    /** Opens the window again with the file as it is. */
    private void restart(ApplicationLanguage language) {
        ApplicationConfigStore store = new ApplicationConfigStore(configFile());
        ConfigLoadResult loaded = store.load();
        panel = onEdt(() -> new MainPanel(CLOCK, store, loaded, executor, Messages.of(language)));
        planner = panel.getPlanner();
        planner.setDialogs(dialogs);
    }

    private static void click(AbstractButton button) {
        onEdt(() -> button.doClick(0));
    }

    private void choose(ScheduleType type) {
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(type));
    }

    private void select(LocalDate weekStart) {
        onEdt(() -> {
            if (panel.getAnnualViewButton().isSelected()) {
                panel.getMonthlyViewButton().doClick(0);
            }
            DayCell cell = panel.getCalendarPanel().getCells().stream()
                    .filter(candidate -> candidate.getDate().equals(weekStart)).findFirst().orElseThrow();
            press(cell, MouseEvent.MOUSE_PRESSED);
        });
    }

    /** Sends an event of the left button inside a cell, whose position decides its week. */
    private void press(DayCell cell, int id) {
        CalendarPanel calendar = panel.getCalendarPanel();
        calendar.setSize(700, 400);
        layOutTree(calendar);
        cell.dispatchEvent(new MouseEvent(cell, id, 0, 0, 3, 3, 1, false, MouseEvent.BUTTON1));
    }

    private void generate() {
        click(panel.getGenerateButton());
    }

    private void apply(ScheduleType type) {
        choose(type);
        generate();
        finish();
        assertEquals(type, onEdt(panel::getActiveSchedule).getType(), this::status);
    }

    private void finish() {
        executor.runAll();
        waitOnEdtUntil(() -> !planner.isBusy() && !panel.isBusy(), "the file operations finish");
    }

    /** Makes every save fail until it is undone: a directory is in the place of the file. */
    private void breakFile() throws IOException {
        Files.move(configFile(), temporaryDirectory.resolve("saved"));
        Files.createDirectories(configFile().resolve("content"));
    }

    private void repairFile() throws IOException {
        Files.delete(configFile().resolve("content"));
        Files.delete(configFile());
        Files.move(temporaryDirectory.resolve("saved"), configFile());
    }

    private String status() {
        return onEdt(panel::getStatusText).strip();
    }

    private boolean isShown(PlanningMode mode) {
        return onEdt(() -> panel.getModeButton(mode).isSelected());
    }

    private boolean isWorkScheduleEnabled() {
        return onEdt(() -> panel.getModeButton(PlanningMode.WORK_SCHEDULE).isEnabled());
    }

    private void assertPlannerOnly() {
        assertAll(
                () -> assertTrue(isShown(PlanningMode.VACATION_PLANNER)),
                () -> assertFalse(isWorkScheduleEnabled()),
                () -> assertTrue(onEdt(panel::isShowingScheduleControlsInPlanner)),
                () -> assertTrue(onEdt(() -> planner.getSection().isVisible())));
    }

    /** No date of either calendar shows a work mode, a selected week or that a cycle is missing. */
    private void assertNoWorkModes() {
        onEdt(() -> {
            CalendarView view = panel.getAnnualViewButton().isSelected() ? CalendarView.ANNUAL : CalendarView.MONTHLY;
            panel.getMonthlyViewButton().doClick(0);
            assertNull(panel.getCalendarPanel().getSelectedWeekStart());
            for (DayCell cell : panel.getCalendarPanel().getCells()) {
                assertNull(cell.getWorkMode(), () -> "" + cell.getDate());
                assertNoMode(cell.getToolTipText());
            }
            panel.getAnnualViewButton().doClick(0);
            for (CompactMonthPanel month : panel.getAnnualCalendarPanel().getMonthPanels()) {
                for (CompactDayCell cell : month.getCells()) {
                    if (!cell.isPlaceholder()) {
                        assertNull(cell.getWorkMode(), () -> "" + cell.getDate());
                        assertNoMode(cell.getToolTipText());
                    }
                }
            }
            (view == CalendarView.ANNUAL ? panel.getAnnualViewButton() : panel.getMonthlyViewButton()).doClick(0);
            List<String> legend = visibleLegend();
            assertFalse(legend.contains("Remote") || legend.contains("On-site") || legend.contains("Selected week"),
                    legend::toString);
        });
    }

    private static void assertNoMode(String description) {
        assertFalse(description.contains("Remote") || description.contains("On-site") || description.contains("cycle"),
                description);
    }

    private List<String> visibleLegend() {
        return panel.getLegendEntries().stream().filter(Component::isVisible).map(JLabel::getText).toList();
    }

    @Nested
    @DisplayName("Choosing and applying")
    class Applying {

        @Test
        @DisplayName("The selector has the four types, in both languages")
        void selector() throws IOException {
            open(NO_CYCLE);
            for (var expected : Map.of(ApplicationLanguage.ENGLISH, List.of("100% on-site", "100% remote"),
                    ApplicationLanguage.SPANISH, List.of("100% presencial", "100% remoto")).entrySet()) {
                onEdt(() -> panel.applyLanguage(Messages.of(expected.getKey())));
                assertAll(
                        () -> assertEquals(List.of(ScheduleType.values()), onEdt(() -> IntStream.range(0, 4)
                                .mapToObj(panel.getScheduleTypeComboBox()::getItemAt).toList())),
                        () -> assertEquals(expected.getValue(), List.of(
                                Messages.of(expected.getKey()).text("scheduleType.FULLY_ON_SITE"),
                                Messages.of(expected.getKey()).text("scheduleType.FULLY_REMOTE"))));
            }
        }

        @ParameterizedTest
        @EnumSource(value = ScheduleType.class, names = {"FULLY_ON_SITE", "FULLY_REMOTE"})
        @DisplayName("On a first start: no week is needed, and nothing changes until it is saved")
        void withoutCycle(ScheduleType type) throws IOException {
            open(NO_CYCLE);
            click(panel.getAnnualViewButton());
            click(panel.getNextMonthButton());
            choose(type);
            assertAll(
                    () -> assertTrue(onEdt(panel.getGenerateButton()::isEnabled)),
                    () -> assertFalse(onEdt(panel::isShowingSelectedWeek)),
                    () -> assertFalse(onEdt(() -> panel.getRemoteWeeksSpinner().getParent().isVisible())),
                    () -> assertFalse(onEdt(() -> panel.getOnSiteDayComboBox().getParent().isVisible())),
                    () -> assertTrue(isShown(PlanningMode.WORK_SCHEDULE)),
                    () -> assertTrue(status().startsWith("Press Generate to apply: 100%"), status()),
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(NO_CYCLE, config()));
            generate();
            assertNull(onEdt(panel::getActiveSchedule), "not active until it is saved");
            finish();
            assertPlannerOnly();
            assertAll(
                    () -> assertEquals("schemaVersion=3\nscheduleType=" + type.name() + "\n" + REST, config()),
                    () -> assertTrue(status().startsWith("Schedule applied and saved: 100%"), status()),
                    () -> assertTrue(onEdt(panel.getAnnualViewButton()::isSelected), "the view is kept"),
                    () -> assertEquals(Year.of(2028), onEdt(panel.getAnnualCalendarPanel()::getYear), "and the year"));
            assertNoWorkModes();
        }

        @Test
        @DisplayName("Over a cycle: it stays until saved, then its colors, week and reference go, also from the hidden view")
        void overCycle() throws IOException {
            open(CYCLE + PLANNER);
            click(panel.getNextMonthButton());
            choose(ScheduleType.FULLY_ON_SITE);
            assertAll(
                    () -> assertEquals(WEEKLY_2X1, onEdt(panel::getActiveSchedule)),
                    () -> assertTrue(onEdt(() -> panel.getCalendarPanel().getCells().stream()
                            .anyMatch(cell -> cell.getWorkMode() == WorkMode.ON_SITE))),
                    () -> assertNull(onEdt(panel.getCalendarPanel()::getSelectedWeekStart)),
                    () -> assertFalse(onEdt(panel.getCalendarPanel()::isWeekSelectable)),
                    () -> assertTrue(isWorkScheduleEnabled()));
            generate();
            finish();
            assertPlannerOnly();
            assertNoWorkModes();
            assertAll(
                    () -> assertEquals("Active: 100% on-site", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertEquals(YearMonth.of(2027, 2), onEdt(panel::getNavigationCursor)),
                    () -> assertTrue(config().contains(LAST_WEEKLY), config()),
                    () -> assertEquals(Optional.of(new VacationRequest(LocalDate.of(2027, 1, 11), 10)),
                            onEdt(() -> planner.getState().getSaved())),
                    () -> assertEquals(LocalDate.of(2027, 1, 11), onEdt(() -> planner.getState().getDraftStart()),
                            "the planner starts from the plan"));
        }

        @Test
        @DisplayName("Weeks cannot be hovered or selected while the type needs none, and come back with one that does")
        void selection() throws IOException {
            open(CYCLE);
            choose(ScheduleType.FULLY_REMOTE);
            onEdt(() -> {
                CalendarPanel calendar = panel.getCalendarPanel();
                press(calendar.getCells().get(9), MouseEvent.MOUSE_MOVED);
                press(calendar.getCells().get(9), MouseEvent.MOUSE_PRESSED);
                assertAll(
                        () -> assertNull(calendar.getHoveredWeekStart()),
                        () -> assertNull(calendar.getSelectedWeekStart()));
            });
            choose(ScheduleType.WEEKLY);
            assertAll(
                    () -> assertEquals(WEEKLY_2X1.getReferenceWeekStart(),
                            onEdt(panel.getCalendarPanel()::getSelectedWeekStart)),
                    () -> assertTrue(onEdt(panel.getCalendarPanel()::isWeekSelectable)));
        }

        @Test
        @DisplayName("Hidden text that is not a number of weeks does not matter")
        void invalidHiddenText() throws IOException {
            open(CYCLE);
            onEdt(() -> ((JSpinner.DefaultEditor) panel.getRemoteWeeksSpinner().getEditor()).getTextField().setText("many"));
            choose(ScheduleType.FULLY_ON_SITE);
            generate();
            finish();
            assertEquals(WorkSchedule.fullyOnSite(), onEdt(panel::getActiveSchedule), status());
            choose(ScheduleType.WEEKLY);
            assertAll(
                    () -> assertTrue(onEdt(panel.getGenerateButton()::isEnabled)),
                    () -> assertEquals(2, onEdt(panel.getRemoteWeeksSpinner()::getValue)));
        }

        @Test
        @DisplayName("From one to the other directly in the planner, keeping the cycle in the file")
        void directly() throws IOException {
            open(CYCLE);
            apply(ScheduleType.FULLY_ON_SITE);
            choose(ScheduleType.FULLY_REMOTE);
            assertPlannerOnly();
            assertAll(
                    () -> assertEquals("Active: 100% on-site", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertEquals("Press Generate to apply: 100% remote.", status()));
            generate();
            finish();
            assertPlannerOnly();
            restart(ApplicationLanguage.ENGLISH);
            assertAll(
                    () -> assertEquals(WorkSchedule.fullyRemote(), onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(WEEKLY_2X1, onEdt(panel::getLastHybrid)));
        }

        @Test
        @DisplayName("A failed save changes nothing, and Generate can be tried again")
        void failure() throws IOException {
            open(CYCLE);
            choose(ScheduleType.FULLY_ON_SITE);
            breakFile();
            generate();
            finish();
            assertAll(
                    () -> assertTrue(status().startsWith("Could not save the schedule"), status()),
                    () -> assertEquals(WEEKLY_2X1, onEdt(panel::getActiveSchedule)),
                    () -> assertTrue(isShown(PlanningMode.WORK_SCHEDULE)),
                    () -> assertEquals(ScheduleType.FULLY_ON_SITE, onEdt(panel.getScheduleTypeComboBox()::getSelectedItem)));
            repairFile();
            assertEquals(CYCLE, config());
            generate();
            finish();
            assertPlannerOnly();
        }

        @Test
        @DisplayName("A type chosen while saving is not applied, and is what the window goes on with")
        void editsWhileSaving() throws IOException {
            open(CYCLE);
            choose(ScheduleType.FULLY_ON_SITE);
            generate();
            choose(ScheduleType.WEEKLY);
            finish();
            assertAll(
                    () -> assertEquals(WorkSchedule.fullyOnSite(), onEdt(panel::getActiveSchedule)),
                    () -> assertTrue(isWorkScheduleEnabled()),
                    () -> assertEquals(WEEKLY_2X1.getReferenceWeekStart(),
                            onEdt(panel.getCalendarPanel()::getSelectedWeekStart)),
                    () -> assertTrue(onEdt(panel.getGenerateButton()::isEnabled)),
                    () -> assertTrue(config().contains("scheduleType=FULLY_ON_SITE")));
            choose(ScheduleType.FULLY_REMOTE);
            generate();
            choose(ScheduleType.FULLY_ON_SITE);
            finish();
            assertPlannerOnly();
            assertTrue(status().contains("changed while saving"), status());
        }

        @Test
        @DisplayName("The other hybrid type, chosen while saving, does not take the week of the replaced cycle")
        void otherTypeWhileSaving() throws IOException {
            open(CYCLE);
            choose(ScheduleType.FULLY_ON_SITE);
            generate();
            choose(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            finish();
            assertAll(
                    () -> assertEquals(WorkSchedule.fullyOnSite(), onEdt(panel::getActiveSchedule)),
                    () -> assertNull(onEdt(panel.getCalendarPanel()::getSelectedWeekStart)),
                    () -> assertFalse(onEdt(panel.getGenerateButton()::isEnabled)));
            choose(ScheduleType.WEEKLY);
            assertEquals(LocalDate.of(2027, 1, 17), onEdt(panel.getCalendarPanel()::getSelectedWeekStart));
        }

        @Test
        @DisplayName("The simulation and the invalid number of days of the planner stay")
        void plannerDraft() throws IOException {
            open(CYCLE);
            click(panel.getModeButton(PlanningMode.VACATION_PLANNER));
            onEdt(() -> planner.chooseDate(LocalDate.of(2027, 1, 4)));
            onEdt(() -> ((JSpinner.DefaultEditor) planner.getDaysSpinner().getEditor()).getTextField().setText("many"));
            click(panel.getModeButton(PlanningMode.WORK_SCHEDULE));
            apply(ScheduleType.FULLY_REMOTE);
            assertAll(
                    () -> assertEquals(LocalDate.of(2027, 1, 4), onEdt(() -> planner.getState().getDraftStart())),
                    () -> assertEquals("many", onEdt(() -> ((JSpinner.DefaultEditor) planner.getDaysSpinner().getEditor())
                            .getTextField().getText())));
        }
    }

    @Nested
    @DisplayName("Going back to a hybrid cycle")
    class GoingBack {

        @ParameterizedTest
        @CsvSource({"WEEKLY", "SINGLE_DAY_EVERY_FOUR_WEEKS"})
        @DisplayName("The kept type opens Work Schedule with its settings, active only after Generate, also after a restart")
        void keptType(ScheduleType type) throws IOException {
            open(type == ScheduleType.WEEKLY ? CYCLE : SINGLE_DAY);
            WorkSchedule cycle = onEdt(panel::getActiveSchedule);
            apply(ScheduleType.FULLY_ON_SITE);
            restart(ApplicationLanguage.ENGLISH);
            click(panel.getAnnualViewButton());
            choose(type);
            assertAll(
                    () -> assertTrue(isShown(PlanningMode.WORK_SCHEDULE)),
                    () -> assertTrue(isWorkScheduleEnabled()),
                    () -> assertFalse(onEdt(panel::isShowingScheduleControlsInPlanner)),
                    () -> assertTrue(onEdt(panel.getAnnualViewButton()::isSelected), "the view is kept"),
                    () -> assertEquals(WorkSchedule.fullyOnSite(), onEdt(panel::getActiveSchedule)),
                    () -> assertEquals("Active: 100% on-site", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertEquals(Optional.empty(), onEdt(panel::exportSnapshot), "there is no cycle to export"),
                    () -> assertTrue(onEdt(panel.getGenerateButton()::isEnabled)));
            onEdt(() -> assertTrue(panel.getCalendarPanel().getCells().stream().allMatch(cell -> cell.getWorkMode() == null)));
            generate();
            finish();
            assertAll(
                    () -> assertEquals(cycle, onEdt(panel::getActiveSchedule)),
                    () -> assertTrue(isShown(PlanningMode.WORK_SCHEDULE)),
                    () -> assertNull(onEdt(panel::getLastHybrid)),
                    () -> assertFalse(config().contains("lastHybrid")),
                    () -> assertTrue(onEdt(() -> visibleLegend().contains("On-site"))),
                    () -> assertTrue(onEdt(panel::exportSnapshot).orElseThrow().isAvailable(EventCategory.WORK_SCHEDULE)));
        }

        @Test
        @DisplayName("Generate can be pressed in the planner too, which stays, with the measures of the cycle")
        void fromPlanner() throws IOException {
            open(ON_SITE + LAST_WEEKLY + PLANNER);
            choose(ScheduleType.WEEKLY);
            click(panel.getModeButton(PlanningMode.VACATION_PLANNER));
            generate();
            finish();
            assertAll(
                    () -> assertEquals(WEEKLY_2X1, onEdt(panel::getActiveSchedule)),
                    () -> assertTrue(isShown(PlanningMode.VACATION_PLANNER)),
                    () -> assertTrue(isWorkScheduleEnabled()),
                    () -> assertFalse(onEdt(panel::isShowingScheduleControlsInPlanner)),
                    // The vacation starts on January 11, before the reference week of the 17th.
                    () -> assertEquals("Unavailable", onEdt(() -> planner.getSummary().getValue(Metric.ON_SITE))),
                    () -> assertEquals("Unavailable", onEdt(() -> planner.getSummary().getValue(Metric.REMOTE))));
            click(panel.getModeButton(PlanningMode.WORK_SCHEDULE));
            assertTrue(onEdt(() -> panel.getScheduleTypeComboBox().getParent().isVisible()));
        }

        @Test
        @DisplayName("In the planner, Generate says where an incomplete cycle is set up")
        void incompleteFromPlanner() throws IOException {
            open(ON_SITE);
            choose(ScheduleType.WEEKLY);
            click(panel.getModeButton(PlanningMode.VACATION_PLANNER));
            assertAll(
                    () -> assertFalse(onEdt(panel.getGenerateButton()::isEnabled)),
                    () -> assertEquals("Set up the cycle in Work Schedule first",
                            onEdt(() -> panel.getGenerateButton().getToolTipText())));
        }

        @Test
        @DisplayName("Another type starts from its own settings, never with the week of the kept one")
        void otherType() throws IOException {
            open(CYCLE);
            apply(ScheduleType.FULLY_REMOTE);
            choose(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            assertAll(
                    () -> assertNull(onEdt(panel.getCalendarPanel()::getSelectedWeekStart)),
                    () -> assertNull(onEdt(panel.getOnSiteDayComboBox()::getSelectedItem)),
                    () -> assertFalse(onEdt(panel.getGenerateButton()::isEnabled)));
            select(LocalDate.of(2027, 1, 10));
            onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.FRIDAY));
            choose(ScheduleType.WEEKLY);
            assertEquals(LocalDate.of(2027, 1, 17), onEdt(panel.getCalendarPanel()::getSelectedWeekStart), "the kept one");
            choose(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            assertEquals(LocalDate.of(2027, 1, 10), onEdt(panel.getCalendarPanel()::getSelectedWeekStart), "the draft");
            generate();
            finish();
            assertEquals(WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2027, 1, 10), DayOfWeek.FRIDAY),
                    onEdt(panel::getActiveSchedule));
        }

        @Test
        @DisplayName("A newer draft of the kept type is not replaced by what the file keeps")
        void newerDraft() throws IOException {
            open(CYCLE);
            apply(ScheduleType.FULLY_REMOTE);
            choose(ScheduleType.WEEKLY);
            onEdt(() -> panel.getRemoteWeeksSpinner().setValue(5));
            select(LocalDate.of(2027, 1, 24));
            choose(ScheduleType.FULLY_ON_SITE);
            generate();
            finish();
            choose(ScheduleType.WEEKLY);
            assertAll(
                    () -> assertEquals(5, onEdt(panel.getRemoteWeeksSpinner()::getValue)),
                    () -> assertEquals(LocalDate.of(2027, 1, 24), onEdt(panel.getCalendarPanel()::getSelectedWeekStart)),
                    () -> assertEquals(WEEKLY_2X1, onEdt(panel::getLastHybrid), "a draft was never applied"));
        }

        @Test
        @DisplayName("Choosing again a type that is not hybrid goes back to the planner; the applied one never changed")
        void changedMind() throws IOException {
            open(CYCLE);
            apply(ScheduleType.FULLY_ON_SITE);
            String saved = config();
            choose(ScheduleType.WEEKLY);
            click(panel.getModeButton(PlanningMode.VACATION_PLANNER));
            assertAll(
                    () -> assertTrue(isWorkScheduleEnabled(), "a cycle is being set up"),
                    () -> assertTrue(onEdt(panel::isShowingScheduleControlsInPlanner)));
            click(panel.getModeButton(PlanningMode.WORK_SCHEDULE));
            choose(ScheduleType.FULLY_ON_SITE);
            assertPlannerOnly();
            assertNoWorkModes();
            assertAll(
                    () -> assertEquals("", status(), "nothing is pending"),
                    () -> assertEquals(saved, config()),
                    () -> assertEquals(0, executor.pendingCount()));
        }

        @Test
        @DisplayName("A disabled Work Schedule is not opened by its button either")
        void disabledButton() throws IOException {
            open(ON_SITE);
            click(panel.getModeButton(PlanningMode.WORK_SCHEDULE));
            onEdt(() -> panel.getModeButton(PlanningMode.WORK_SCHEDULE).getActionListeners()[0].actionPerformed(null));
            assertPlannerOnly();
            assertEquals("Work Schedule is unavailable in this work mode. Choose a hybrid schedule type to set up a cycle.",
                    onEdt(() -> panel.getModeButton(PlanningMode.WORK_SCHEDULE).getToolTipText()));
        }

        @Test
        @DisplayName("A failed save of the cycle keeps the applied type and the settings to try again")
        void failure() throws IOException {
            open(ON_SITE + LAST_WEEKLY);
            choose(ScheduleType.WEEKLY);
            breakFile();
            generate();
            finish();
            assertAll(
                    () -> assertTrue(status().startsWith("Could not save the schedule"), status()),
                    () -> assertEquals(WorkSchedule.fullyOnSite(), onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(WEEKLY_2X1, onEdt(panel::getLastHybrid)),
                    () -> assertEquals(LocalDate.of(2027, 1, 17), onEdt(panel.getCalendarPanel()::getSelectedWeekStart)));
            repairFile();
            generate();
            finish();
            assertEquals(WEEKLY_2X1, onEdt(panel::getActiveSchedule));
        }
    }

    @Nested
    @DisplayName("Startup and Reset")
    class StartupAndReset {

        @Test
        @DisplayName("The applied type starts in the planner, in the month of today, with the plan and the holidays")
        void startup() throws IOException {
            open(ON_SITE + LAST_WEEKLY + PLANNER);
            assertPlannerOnly();
            assertNoWorkModes();
            assertAll(
                    () -> assertTrue(onEdt(panel.getMonthlyViewButton()::isSelected)),
                    () -> assertEquals(YearMonth.of(2027, 1), onEdt(panel::getNavigationCursor)),
                    () -> assertEquals("Restored the saved schedule: 100% on-site.", status()),
                    () -> assertEquals(10, onEdt(() -> panel.getCalendarPanel().getCells().stream()
                            .filter(cell -> cell.getStatus().vacation() == VacationDay.CHARGED).count())),
                    () -> assertEquals(ON_SITE + LAST_WEEKLY + PLANNER, config()));
        }

        @Test
        @DisplayName("A kept cycle that cannot be read is reported, and going back starts from the defaults")
        void invalidKept() throws IOException {
            open(ON_SITE + LAST_WEEKLY.replace("2027-01-17", "2027-01-18"));
            assertPlannerOnly();
            assertTrue(status().contains("previous hybrid"), status());
            choose(ScheduleType.WEEKLY);
            assertAll(
                    () -> assertNull(onEdt(panel.getCalendarPanel()::getSelectedWeekStart)),
                    () -> assertEquals(3, onEdt(panel.getRemoteWeeksSpinner()::getValue)));
        }

        @Test
        @DisplayName("Reset from the planner forgets the kept cycle too, and nothing of the planner")
        void reset() throws IOException {
            open(ON_SITE + LAST_WEEKLY + PLANNER);
            onEdt(() -> planner.chooseDate(LocalDate.of(2027, 1, 4)));
            click(panel.getAnnualViewButton());
            click(panel.getNextMonthButton());
            click(panel.getResetButton());
            finish();
            assertAll(
                    () -> assertTrue(isShown(PlanningMode.WORK_SCHEDULE)),
                    () -> assertTrue(isWorkScheduleEnabled()),
                    () -> assertFalse(onEdt(panel::isShowingScheduleControlsInPlanner)),
                    () -> assertTrue(onEdt(panel.getMonthlyViewButton()::isSelected)),
                    () -> assertEquals(YearMonth.of(2027, 1), onEdt(panel::getNavigationCursor)),
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertNull(onEdt(panel::getLastHybrid)),
                    () -> assertNull(onEdt(panel.getCalendarPanel()::getSelectedWeekStart)),
                    () -> assertEquals(ScheduleType.WEEKLY, onEdt(panel.getScheduleTypeComboBox()::getSelectedItem)),
                    () -> assertEquals(3, onEdt(panel.getRemoteWeeksSpinner()::getValue)),
                    () -> assertEquals(LocalDate.of(2027, 1, 4), onEdt(() -> planner.getState().getDraftStart())),
                    () -> assertTrue(onEdt(() -> visibleLegend().contains("On-site"))),
                    () -> assertFalse(config().contains("lastHybrid")),
                    () -> assertTrue(config().contains("holiday.2027-01-21=Sample")
                            && config().contains("vacation.start=2027-01-11")));
            restart(ApplicationLanguage.ENGLISH);
            assertTrue(isShown(PlanningMode.WORK_SCHEDULE));
        }

        @Test
        @DisplayName("A failed Reset keeps the schedule, the kept cycle and the mode")
        void failedReset() throws IOException {
            open(ON_SITE + LAST_WEEKLY);
            breakFile();
            click(panel.getResetButton());
            finish();
            assertPlannerOnly();
            assertAll(
                    () -> assertTrue(status().endsWith("The current schedule did not change."), status()),
                    () -> assertEquals(WEEKLY_2X1, onEdt(panel::getLastHybrid)));
        }
    }

    @Nested
    @DisplayName("Planner and exports")
    class PlannerAndExports {

        @Test
        @DisplayName("The dates of a vacation are those of any schedule; on-site and remote days are not applicable")
        void measures() throws IOException {
            open(ON_SITE + PLANNER);
            assertAll(
                    () -> assertEquals("Mon, Jan 25, 2027", onEdt(() -> planner.getSummary().getValue(Metric.END))),
                    () -> assertEquals("17", onEdt(() -> planner.getSummary().getValue(Metric.DAYS_OFF))),
                    () -> assertTrue(onEdt(() -> planner.getSummary().isShown(Metric.HOLIDAYS))),
                    () -> assertFalse(onEdt(() -> planner.getSummary().isShown(Metric.ON_SITE))),
                    () -> assertFalse(onEdt(() -> planner.getSummary().isShown(Metric.REMOTE))));
            click(panel.getResetButton());
            finish();
            click(panel.getModeButton(PlanningMode.VACATION_PLANNER));
            assertAll(
                    () -> assertTrue(onEdt(() -> planner.getSummary().isShown(Metric.ON_SITE))),
                    () -> assertEquals("Unavailable", onEdt(() -> planner.getSummary().getValue(Metric.ON_SITE))));
        }

        @Test
        @DisplayName("The search is offered what the schedule allows, also while a cycle is only being set up")
        void search() throws IOException {
            open(ON_SITE + LAST_WEEKLY);
            choose(ScheduleType.WEEKLY);
            click(panel.getModeButton(PlanningMode.VACATION_PLANNER));
            dialogs.search = shown -> {
                assertFalse(shown.inputs().get().hasCycle());
                VacationSearchPanel search = new VacationSearchPanel(Messages.english(), shown.days(), shown.first(),
                        shown.last(), shown.inputs(), request -> { }, () -> { });
                assertEquals(VacationObjective.CONTINUOUS_DAYS_OFF, search.getObjectiveComboBox().getSelectedItem());
                return Optional.of(new VacationRequest(LocalDate.of(2027, 1, 4), 5));
            };
            click(planner.getFindButton());
            assertAll(
                    () -> assertEquals(List.of("search"), dialogs.asked),
                    () -> assertEquals(LocalDate.of(2027, 1, 4), onEdt(() -> planner.getState().getDraftStart())));
        }

        @Test
        @DisplayName("Only holidays and the vacation are exported, and nothing where there are none")
        void exports() throws IOException {
            open(ON_SITE + LAST_WEEKLY);
            assertAll(
                    () -> assertFalse(onEdt(panel::exportRequest).filter(request -> request.hasContent()).isPresent()),
                    () -> assertEquals(Optional.empty(), onEdt(panel::exportSnapshot)));
            open(ON_SITE + LAST_WEEKLY + PLANNER);
            ICalendarExportAction.Snapshot snapshot = onEdt(panel::exportSnapshot).orElseThrow();
            assertAll(
                    () -> assertTrue(onEdt(panel::exportRequest).orElseThrow().hasContent()),
                    () -> assertFalse(snapshot.isAvailable(EventCategory.WORK_SCHEDULE)),
                    () -> assertEquals(Set.of(EventCategory.VACATION, EventCategory.HOLIDAYS),
                            snapshot.defaultOptions().categories()));
            onEdt(() -> {
                ICalendarOptionsPanel options = new ICalendarOptionsPanel(snapshot, snapshot.defaultOptions(),
                        chosen -> { }, () -> { });
                assertFalse(options.getCategoryButton(EventCategory.WORK_SCHEDULE).isEnabled());
            });
            click(panel.getNextMonthButton());
            assertFalse(onEdt(panel::exportRequest).filter(request -> request.hasContent()).isPresent(), "nothing in February");
        }
    }

    @Nested
    @DisplayName("Languages, themes and layout")
    class Presentation {

        @Test
        @DisplayName("Switching the language and the theme keeps the active, pending and kept schedules")
        void switches() throws IOException {
            open(ON_SITE + LAST_WEEKLY);
            choose(ScheduleType.FULLY_REMOTE);
            onEdt(() -> panel.applyLanguage(Messages.of(ApplicationLanguage.SPANISH)));
            FlatLafExtension.changeTheme(ApplicationTheme.DARK, panel, panel::refreshTheme);
            assertPlannerOnly();
            assertAll(
                    () -> assertEquals("Activo: 100% presencial", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertEquals("Pulsa Generar para aplicar: 100% remoto.", status()),
                    () -> assertEquals("Elimina la modalidad aplicada y el último ciclo híbrido; se conservan feriados, "
                            + "vacaciones, tema e idioma", onEdt(() -> panel.getResetButton().getToolTipText())),
                    () -> assertTrue(onEdt(() -> panel.getModeButton(PlanningMode.WORK_SCHEDULE).getToolTipText())
                            .startsWith("El calendario laboral no está disponible")),
                    () -> assertEquals(ScheduleType.FULLY_REMOTE, onEdt(panel.getScheduleTypeComboBox()::getSelectedItem)),
                    () -> assertEquals(WEEKLY_2X1, onEdt(panel::getLastHybrid)),
                    () -> assertEquals(0, executor.pendingCount()));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("At the initial and minimum sizes nothing is cut or left out, in the planner and in Work Schedule")
        void layout(ApplicationLanguage language) throws IOException {
            open(ON_SITE + LAST_WEEKLY + PLANNER);
            restart(language);
            for (ScheduleType pending : List.of(ScheduleType.FULLY_REMOTE, ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS)) {
                choose(pending);
                for (PlanningMode mode : PlanningMode.values()) {
                    if (mode == PlanningMode.WORK_SCHEDULE && !isWorkScheduleEnabled()) {
                        continue;
                    }
                    click(panel.getModeButton(mode));
                    for (int height : new int[] {698, 523}) {
                        for (AbstractButton view : List.of(panel.getAnnualViewButton(), panel.getMonthlyViewButton())) {
                            click(view);
                            onEdt(() -> assertFits(height, language + " " + pending + " " + mode + " " + height + " "
                                    + view.getText()));
                        }
                    }
                }
            }
        }

        private void assertFits(int height, String where) {
            invalidateTree(panel);
            panel.setSize(1000, height);
            for (int pass = 0; pass < 3; pass++) {
                layOutTree(panel);
            }
            List<String> cut = new ArrayList<>();
            collectCut(panel, cut);
            assertEquals(List.of(), cut, where);
            VacationSummaryPanel summary = planner.getSummary();
            if (summary.isVisible()) {
                assertTrue(summary.getHeight() >= summary.getPreferredSize().height,
                        () -> where + ": summary " + summary.getHeight() + " < " + summary.getPreferredSize().height);
            }
            if (panel.getMonthlyViewButton().isSelected()) {
                panel.getCalendarPanel().getCells().forEach(cell -> assertTrue(
                        cell.getHeight() >= cell.getPreferredSize().height, where));
            }
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("The mnemonics of what is visible at once are different")
        void mnemonics(ApplicationLanguage language) throws IOException {
            open(ON_SITE + LAST_WEEKLY);
            restart(language);
            Map<Integer, String> used = new HashMap<>();
            onEdt(() -> collectMnemonics(panel, used));
            assertTrue(used.containsKey((int) 'G') && used.containsKey((int) 'T'), used::toString);
        }
    }

    private static void collectMnemonics(Container root, Map<Integer, String> used) {
        for (Component child : root.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            int mnemonic = child instanceof AbstractButton button ? button.getMnemonic()
                    : child instanceof JLabel label ? label.getDisplayedMnemonic() : 0;
            if (mnemonic != 0) {
                String text = child instanceof AbstractButton button ? button.getText() : ((JLabel) child).getText();
                assertNull(used.put(mnemonic, text), () -> (char) mnemonic + " of " + text + " in " + used);
            }
            if (child instanceof Container container) {
                collectMnemonics(container, used);
            }
        }
    }

    private static void collectCut(Container root, List<String> cut) {
        for (Component child : root.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            String text = child instanceof JLabel label ? label.getText()
                    : child instanceof AbstractButton button ? button.getText() : null;
            // A word left out of a narrow cell has no width at all.
            if (text != null && !text.isEmpty() && child.getWidth() > 0
                    && (child.getWidth() < child.getPreferredSize().width
                    || child.getHeight() < child.getPreferredSize().height)) {
                cut.add(text + ": " + child.getSize() + " < " + child.getPreferredSize());
            }
            if (child instanceof Container container) {
                collectCut(container, cut);
            }
        }
    }

    private static void invalidateTree(Component component) {
        component.invalidate();
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                invalidateTree(child);
            }
        }
    }

    private static void layOutTree(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container nested) {
                layOutTree(nested);
            }
        }
    }
}
