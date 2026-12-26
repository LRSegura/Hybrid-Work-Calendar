package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.KeyStroke;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.VacationDay;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.ui.VacationSummaryPanel.Metric;

/**
 * The vacation planner in the window (RF-17): its mode, the choice of dates in both calendars, the
 * simulation and the saved plan, and what other operations leave unchanged. File operations run
 * when the test lets them.
 */
@ExtendWith(FlatLafExtension.class)
class VacationPlannerTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-13T12:00:00Z"), ZoneOffset.UTC);
    private static final String CYCLE = "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
            + "referenceWeekStart=2027-01-17\ntheme=LIGHT\nlanguage=ENGLISH\n";
    private static final String HOLIDAY = "holiday.2027-01-21=Sample holiday\n";
    private static final String PLAN = "vacation.start=2027-01-11\nvacation.days=10\n";
    private static final VacationRequest SAVED = new VacationRequest(LocalDate.of(2027, 1, 11), 10);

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

    private void open(String content, ApplicationLanguage language) throws IOException {
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
        ApplicationConfigStore store = new ApplicationConfigStore(configFile());
        ConfigLoadResult loaded = store.load();
        panel = onEdt(() -> new MainPanel(CLOCK, store, loaded, executor, Messages.of(language)));
        planner = panel.getPlanner();
        planner.setDialogs(dialogs);
    }

    private void open(String content) throws IOException {
        open(content, ApplicationLanguage.ENGLISH);
    }

    private void openPlanner(String content) throws IOException {
        open(content);
        show(PlanningMode.VACATION_PLANNER);
    }

    private void show(PlanningMode mode) {
        click(panel.getModeButton(mode));
    }

    private static void click(AbstractButton button) {
        onEdt(() -> button.doClick(0));
    }

    private void choose(LocalDate date) {
        onEdt(() -> planner.chooseDate(date));
    }

    private void type(String text) {
        onEdt(() -> ((JSpinner.DefaultEditor) planner.getDaysSpinner().getEditor()).getTextField().setText(text));
    }

    private void finishFileOperations() {
        executor.runAll();
        waitOnEdtUntil(() -> !planner.isBusy() && !panel.isBusy(), "the file operations finish");
    }

    private String value(Metric metric) {
        return onEdt(() -> planner.getSummary().getValue(metric));
    }

    private String message() {
        return onEdt(() -> planner.getSummary().getMessageText());
    }

    private List<LocalDate> marked(VacationDay day) {
        return onEdt(() -> panel.getCalendarPanel().getCells().stream().filter(cell -> cell.getStatus().vacation() == day)
                .map(DayCell::getDate).toList());
    }

    private static LocalDate january(int day) {
        return LocalDate.of(2027, 1, day);
    }

    @Nested
    @DisplayName("VP-09 simulation")
    class Simulation {

        @Test
        @DisplayName("The second worked example: a holiday within ten days, with the cycle's statistics")
        void workedExample() throws IOException {
            openPlanner(CYCLE + HOLIDAY);
            assertAll(
                    () -> assertEquals("No vacation selected", onEdt(planner.getSummary()::getStateText)),
                    () -> assertEquals("Select a working day", onEdt(planner::getStartText)),
                    () -> assertEquals(20, onEdt(planner.getDaysSpinner()::getValue)),
                    () -> assertEquals("", value(Metric.END)));
            onEdt(() -> planner.getDaysSpinner().setValue(10));
            choose(january(11));
            assertAll(
                    () -> assertEquals("Mon, Jan 11, 2027", value(Metric.START)),
                    () -> assertEquals("Mon, Jan 25, 2027", value(Metric.END)),
                    () -> assertEquals("Tue, Jan 26, 2027", value(Metric.RETURN)),
                    () -> assertEquals("10", value(Metric.USED)),
                    () -> assertEquals("15", value(Metric.CALENDAR_DAYS)),
                    () -> assertEquals("17", value(Metric.DAYS_OFF)),
                    () -> assertEquals("1", value(Metric.HOLIDAYS)),
                    () -> assertEquals("4", value(Metric.ON_SITE)),
                    () -> assertEquals("6", value(Metric.REMOTE)),
                    () -> assertEquals("Unsaved simulation", onEdt(planner.getSummary()::getStateText)),
                    () -> assertEquals(List.of(11, 12, 13, 14, 15, 18, 19, 20, 22, 25),
                            marked(VacationDay.CHARGED).stream().map(LocalDate::getDayOfMonth).toList()),
                    () -> assertEquals(List.of(9, 10, 16, 17, 21, 23, 24),
                            marked(VacationDay.DAY_OFF).stream().map(LocalDate::getDayOfMonth).toList()),
                    () -> assertEquals(0, executor.pendingCount(), "a simulation writes nothing"));
        }

        @Test
        @DisplayName("Typing recalculates at once; text that is not a number of days removes the result and is explained")
        void typedDays() throws IOException {
            openPlanner(CYCLE);
            choose(january(15));
            type("1");
            assertEquals("Mon, Jan 18, 2027", value(Metric.RETURN));
            for (String invalid : List.of("", "0", "-3", "2.5", "2abc", "367", "99999999999")) {
                type(invalid);
                assertAll(
                        () -> assertEquals("", value(Metric.RETURN), invalid),
                        () -> assertEquals("Vacation days must be a whole number between 1 and 366.", message()),
                        () -> assertEquals(List.of(), marked(VacationDay.CHARGED)),
                        () -> assertFalse(onEdt(planner.getSaveButton()::isEnabled)),
                        () -> assertFalse(onEdt(planner.getFindButton()::isEnabled)));
            }
            type("366");
            assertEquals("366", value(Metric.USED));
        }

        @Test
        @DisplayName("Without a cycle a vacation is planned and saved; work modes are unavailable, not zero")
        void withoutCycle() throws IOException {
            openPlanner("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n");
            choose(january(11));
            assertAll(
                    () -> assertEquals("Unavailable", value(Metric.ON_SITE)),
                    () -> assertEquals("Unavailable", value(Metric.REMOTE)),
                    () -> assertTrue(onEdt(planner.getSaveButton()::isEnabled)));
            click(planner.getSaveButton());
            finishFileOperations();
            assertTrue(config().contains("vacation.start=2027-01-11"));
        }

        @Test
        @DisplayName("Weekends and holidays are refused with the reason, and the valid start is kept")
        void refusedDates() throws IOException {
            openPlanner(CYCLE + HOLIDAY);
            choose(january(11));
            choose(january(16));
            assertTrue(onEdt(panel::getStatusText).endsWith("Jan 16, 2027: it is not a working day."),
                    () -> onEdt(panel::getStatusText));
            choose(january(21));
            assertAll(
                    () -> assertTrue(onEdt(panel::getStatusText).endsWith("it is a registered holiday.")),
                    () -> assertEquals(january(11), onEdt(() -> planner.getState().getDraftStart())));
            choose(january(12));
            assertEquals("", onEdt(panel::getStatusText).strip(), "the explanation is gone");
        }

        @Test
        @DisplayName("Modes, views and navigation keep the simulation, hide it in Work Schedule and write nothing")
        void modesAndViews() throws IOException {
            openPlanner(CYCLE + PLAN);
            choose(january(4));
            type("abc");
            show(PlanningMode.WORK_SCHEDULE);
            assertAll(
                    () -> assertEquals(10, marked(VacationDay.CHARGED).size(), "the saved plan"),
                    () -> assertEquals(january(11), marked(VacationDay.CHARGED).getFirst()),
                    () -> assertFalse(onEdt(planner.getSection()::isVisible)),
                    () -> assertFalse(onEdt(planner.getSummary()::isVisible)));
            show(PlanningMode.VACATION_PLANNER);
            assertEquals("Vacation days must be a whole number between 1 and 366.", message(), "also the invalid text");
            type("3");
            click(panel.getAnnualViewButton());
            click(panel.getNextMonthButton());
            click(panel.getTodayButton());
            click(panel.getMonthlyViewButton());
            assertAll(
                    () -> assertEquals(List.of(january(4), january(5), january(6)), marked(VacationDay.CHARGED)),
                    () -> assertEquals(Optional.of(SAVED), onEdt(() -> planner.getState().getSaved())),
                    () -> assertEquals(0, executor.pendingCount()),
                    () -> assertEquals(CYCLE + PLAN, config()));
        }

        @Test
        @DisplayName("Both calendars mark the same dates in both modes, and only the simulation or the plan")
        void viewsAgree() throws IOException {
            openPlanner(CYCLE + HOLIDAY + PLAN);
            for (PlanningMode mode : List.of(PlanningMode.VACATION_PLANNER, PlanningMode.WORK_SCHEDULE)) {
                show(mode);
                if (mode == PlanningMode.VACATION_PLANNER) {
                    choose(january(5));
                }
                click(panel.getAnnualViewButton());
                Map<LocalDate, Object> annual = new HashMap<>();
                onEdt(() -> panel.getAnnualCalendarPanel().getMonthPanels().getFirst().getCells().stream()
                        .filter(cell -> !cell.isPlaceholder()).forEach(cell -> annual.put(cell.getDate(), cell.getStatus())));
                click(panel.getMonthlyViewButton());
                Map<LocalDate, Object> monthly = new HashMap<>();
                onEdt(() -> panel.getCalendarPanel().getCells().stream()
                        .filter(cell -> cell.getDate().getMonthValue() == 1 && cell.getDate().getYear() == 2027)
                        .forEach(cell -> monthly.put(cell.getDate(), cell.getStatus())));
                assertEquals(31, monthly.size());
                assertEquals(monthly, annual, mode::name);
            }
        }
    }

    @Nested
    @DisplayName("VP-06, VP-09 saved plan")
    class SavedPlan {

        @Test
        @DisplayName("At startup only the saved plan is restored; the planner starts from it")
        void startup() throws IOException {
            open(CYCLE + HOLIDAY + PLAN);
            assertAll(
                    () -> assertEquals(PlanningMode.WORK_SCHEDULE, onEdt(panel::getMode)),
                    () -> assertEquals(10, marked(VacationDay.CHARGED).size()),
                    () -> assertEquals(MainPanel.StatusSeverity.INFO, onEdt(panel::getStatusSeverity)));
            show(PlanningMode.VACATION_PLANNER);
            assertAll(
                    () -> assertEquals("Saved plan", onEdt(planner.getSummary()::getStateText)),
                    () -> assertEquals(10, onEdt(planner.getDaysSpinner()::getValue)),
                    () -> assertFalse(onEdt(planner.getSaveButton()::isEnabled), "nothing to save"));
        }

        @Test
        @DisplayName("Replacing asks first; cancelling keeps the plan, confirming replaces only its two entries")
        void replace() throws IOException {
            openPlanner(CYCLE + HOLIDAY + PLAN);
            choose(january(4));
            click(planner.getSaveButton());
            assertAll(
                    () -> assertEquals(List.of("replace"), dialogs.asked),
                    () -> assertEquals(0, executor.pendingCount()));
            dialogs.confirm = true;
            click(planner.getSaveButton());
            assertFalse(onEdt(planner.getSaveButton()::isEnabled), "one save at a time");
            finishFileOperations();
            assertAll(
                    () -> assertEquals("Vacation plan saved.", onEdt(panel::getStatusText)),
                    () -> assertEquals(new ApplicationConfigStore(configFile()).load().planner().vacation(),
                            Optional.of(new VacationRequest(january(4), 10))),
                    () -> assertTrue(config().contains("holiday.2027-01-21=Sample\\ holiday")),
                    () -> assertTrue(config().contains("referenceWeekStart=2027-01-17")));
        }

        @Test
        @DisplayName("What is edited while a plan is being saved stays an unsaved simulation")
        void editedMeanwhile() throws IOException {
            openPlanner(CYCLE);
            choose(january(4));
            click(planner.getSaveButton());
            choose(january(6));
            finishFileOperations();
            assertAll(
                    () -> assertEquals(Optional.of(new VacationRequest(january(4), 20)), onEdt(() -> planner.getState().getSaved())),
                    () -> assertEquals(january(6), onEdt(() -> planner.getState().getDraftStart())),
                    () -> assertEquals("Unsaved simulation", onEdt(planner.getSummary()::getStateText)),
                    () -> assertTrue(onEdt(panel::getStatusText).contains("unsaved simulation")));
        }

        @Test
        @DisplayName("Failed saves and deletions keep the saved plan and the simulation, and can be tried again")
        void failures() throws IOException {
            openPlanner(CYCLE + PLAN);
            dialogs.confirm = true;
            choose(january(4));
            // A directory in the place of the file cannot be read nor replaced.
            byte[] original = Files.readAllBytes(configFile());
            Files.delete(configFile());
            Files.createDirectory(configFile());
            Files.writeString(configFile().resolve("inside"), "");
            click(planner.getSaveButton());
            finishFileOperations();
            assertAll(
                    () -> assertTrue(onEdt(panel::getStatusText).startsWith("Could not save the vacation plan (")),
                    () -> assertEquals(Optional.of(SAVED), onEdt(() -> planner.getState().getSaved())),
                    () -> assertEquals(january(4), onEdt(() -> planner.getState().getDraftStart())));
            click(planner.getDeleteItem());
            finishFileOperations();
            assertAll(
                    () -> assertTrue(onEdt(panel::getStatusText).startsWith("Could not delete the saved vacation plan (")),
                    () -> assertEquals(Optional.of(SAVED), onEdt(() -> planner.getState().getSaved())));
            Files.delete(configFile().resolve("inside"));
            Files.delete(configFile());
            Files.write(configFile(), original);
            click(planner.getSaveButton());
            finishFileOperations();
            assertEquals(Optional.of(new VacationRequest(january(4), 10)), onEdt(() -> planner.getState().getSaved()));
        }

        @Test
        @DisplayName("Clear keeps the plan and the days; Restore brings the plan back; Delete asks and removes it")
        void clearRestoreDelete() throws IOException {
            openPlanner(CYCLE + PLAN);
            type("5");
            click(planner.getClearItem());
            assertAll(
                    () -> assertNull(onEdt(() -> planner.getState().getDraftStart())),
                    () -> assertEquals(5, onEdt(() -> planner.getState().getDraftDays())),
                    () -> assertTrue(message().startsWith("Select a working day")),
                    () -> assertEquals(CYCLE + PLAN, config()));
            type("junk");
            click(planner.getRestoreItem());
            assertAll(
                    () -> assertEquals(Optional.of(SAVED), onEdt(() -> planner.getState().getDraftRequest())),
                    () -> assertEquals("10", onEdt(() -> ((JSpinner.DefaultEditor) planner.getDaysSpinner().getEditor())
                            .getTextField().getText())));
            click(planner.getDeleteItem());
            assertEquals(List.of("delete"), dialogs.asked);
            dialogs.confirm = true;
            click(planner.getDeleteItem());
            finishFileOperations();
            assertAll(
                    () -> assertFalse(config().contains("vacation.")),
                    () -> assertTrue(config().contains("referenceWeekStart=2027-01-17")),
                    () -> assertNull(onEdt(() -> planner.getState().getDraftStart()), "it was the deleted plan"),
                    () -> assertFalse(onEdt(planner.getDeleteItem()::isEnabled)));
        }

        @Test
        @DisplayName("Deleting the plan keeps another simulation")
        void deleteKeepsOtherSimulation() throws IOException {
            openPlanner(CYCLE + PLAN);
            choose(january(4));
            dialogs.confirm = true;
            click(planner.getDeleteItem());
            finishFileOperations();
            assertEquals(january(4), onEdt(() -> planner.getState().getDraftStart()));
        }

        @Test
        @DisplayName("Entries that cannot be read are reported, kept, and can be deleted; the cycle still loads")
        void unreadableEntries() throws IOException {
            openPlanner(CYCLE + "vacation.start=2027-01-11\nholiday.2027-02-30=Secret name\n");
            String status = onEdt(panel::getStatusText);
            assertAll(
                    () -> assertNotNull(onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(MainPanel.StatusSeverity.ERROR, onEdt(panel::getStatusSeverity)),
                    () -> assertFalse(status.contains("Secret name"), status),
                    () -> assertTrue(status.contains("vacation"), status),
                    () -> assertTrue(onEdt(planner.getDeleteItem()::isEnabled)));
            dialogs.confirm = true;
            click(planner.getDeleteItem());
            finishFileOperations();
            assertAll(
                    () -> assertFalse(config().contains("vacation.")),
                    () -> assertTrue(config().contains("holiday.2027-02-30")));
        }

        @Test
        @DisplayName("Reset and Generate keep the holidays, the plan and the simulation, and only change the statistics")
        void independentOfCycle() throws IOException {
            openPlanner(CYCLE + HOLIDAY + PLAN);
            choose(january(12));
            LocalDate end = onEdt(() -> ((VacationResult) planner.getState().getDraftOutcome().orElseThrow()).end());
            show(PlanningMode.WORK_SCHEDULE);
            click(panel.getResetButton());
            finishFileOperations();
            assertAll(
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(10, marked(VacationDay.CHARGED).size()),
                    () -> assertTrue(config().contains("vacation.start=2027-01-11")),
                    () -> assertTrue(config().contains("holiday.2027-01-21")));
            show(PlanningMode.VACATION_PLANNER);
            assertAll(
                    () -> assertEquals("Unavailable", value(Metric.ON_SITE)),
                    () -> assertEquals(january(12), onEdt(() -> planner.getState().getDraftStart())));
            show(PlanningMode.WORK_SCHEDULE);
            onEdt(() -> {
                panel.getCalendarPanel().moveFocus(3);
                panel.getCalendarPanel().selectFocusedWeek();
            });
            click(panel.getGenerateButton());
            finishFileOperations();
            show(PlanningMode.VACATION_PLANNER);
            assertAll(
                    () -> assertEquals("4", value(Metric.ON_SITE)),
                    () -> assertEquals(end, onEdt(() -> ((VacationResult) planner.getState().getDraftOutcome().orElseThrow()).end())));
        }
    }

    @Nested
    @DisplayName("VP-07 holidays")
    class Holidays {

        @Test
        @DisplayName("Applied holidays are saved, mark both calendars and recalculate; a failed save changes nothing")
        void apply() throws IOException {
            openPlanner(CYCLE + PLAN);
            dialogs.applied = HolidayCalendar.of(List.of(new Holiday(january(21), "Sample holiday")));
            click(planner.getHolidaysButton());
            assertAll(
                    () -> assertEquals(january(13), dialogs.proposed, "today, in the month shown"),
                    () -> assertEquals("Fri, Jan 22, 2027", value(Metric.END), "not before it is saved"));
            finishFileOperations();
            DayCell cell = onEdt(() -> panel.getCalendarPanel().getCells().stream()
                    .filter(candidate -> candidate.getDate().equals(january(21))).findFirst().orElseThrow());
            assertAll(
                    () -> assertEquals(1, dialogs.holidaysSaved),
                    () -> assertEquals("Mon, Jan 25, 2027", value(Metric.END)),
                    () -> assertTrue(config().contains("holiday.2027-01-21=Sample\\ holiday")),
                    () -> assertTrue(config().contains("vacation.days=10")),
                    () -> assertEquals("Holiday", onEdt(() -> cell.getPlanLabel().getText())),
                    () -> assertEquals("On-site", onEdt(() -> cell.getModeLabel().getText()), "the mode stays"),
                    () -> assertTrue(onEdt(() -> cell.getToolTipText()).contains("Public holiday: Sample holiday")));
            Files.delete(configFile());
            Files.createDirectory(configFile());
            Files.writeString(configFile().resolve("inside"), "");
            dialogs.applied = HolidayCalendar.empty();
            click(planner.getHolidaysButton());
            finishFileOperations();
            assertAll(
                    () -> assertNotNull(dialogs.holidayFailure),
                    () -> assertTrue(onEdt(() -> planner.getState().getHolidays().isHoliday(january(21)))));
        }

        @Test
        @DisplayName("A holiday on the start of the plan makes it invalid without moving it; removing it repairs it")
        void holidayOnStart() throws IOException {
            openPlanner(CYCLE + PLAN);
            dialogs.applied = HolidayCalendar.of(List.of(new Holiday(january(11), "")));
            click(planner.getHolidaysButton());
            finishFileOperations();
            assertAll(
                    () -> assertTrue(onEdt(panel::getStatusText).contains("kept but cannot be shown")),
                    () -> assertTrue(message().contains("registered holiday")),
                    () -> assertEquals("", value(Metric.END)),
                    () -> assertEquals(List.of(), marked(VacationDay.CHARGED)),
                    () -> assertEquals(Optional.of(SAVED), onEdt(() -> planner.getState().getSaved())),
                    () -> assertTrue(config().contains("vacation.start=2027-01-11")));
            dialogs.applied = HolidayCalendar.empty();
            click(planner.getHolidaysButton());
            finishFileOperations();
            assertEquals("Fri, Jan 22, 2027", value(Metric.END));
        }

        @Test
        @DisplayName("A saved plan that starts on a holiday is reported at startup")
        void startup() throws IOException {
            open(CYCLE + PLAN + "holiday.2027-01-11=\n");
            assertAll(
                    () -> assertTrue(onEdt(panel::getStatusText).contains("kept but cannot be shown")),
                    () -> assertEquals(List.of(), marked(VacationDay.CHARGED)));
        }
    }

    @Nested
    @DisplayName("VP-08 choosing dates")
    class ChoosingDates {

        private void press(JComponent component, Point point) {
            onEdt(() -> component.dispatchEvent(new MouseEvent(component, MouseEvent.MOUSE_PRESSED, 0,
                    InputEvent.BUTTON1_DOWN_MASK, point.x, point.y, 1, false, MouseEvent.BUTTON1)));
        }

        private void enter(JComponent component) {
            onEdt(() -> component.dispatchEvent(new MouseEvent(component, MouseEvent.MOUSE_ENTERED, 0, 0, 3, 3, 0, false)));
        }

        private void key(JComponent component, int keyCode) {
            onEdt(() -> component.getActionMap().get(component.getInputMap(JComponent.WHEN_FOCUSED)
                    .get(KeyStroke.getKeyStroke(keyCode, 0))).actionPerformed(new ActionEvent(component, 0, "")));
        }

        private DayCell cell(LocalDate date) {
            return onEdt(() -> panel.getCalendarPanel().getCells().stream().filter(cell -> cell.getDate().equals(date))
                    .findFirst().orElseThrow());
        }

        private CompactDayCell annualCell(LocalDate date) {
            return onEdt(() -> panel.getAnnualCalendarPanel().getMonthPanels().get(date.getMonthValue() - 1).cellOf(date));
        }

        private LocalDate start() {
            return onEdt(() -> planner.getState().getDraftStart());
        }

        @Test
        @DisplayName("Monthly: a click chooses its date, also of the next month; weekends keep the start; no week is selected")
        void monthly() throws IOException {
            openPlanner(CYCLE);
            onEdt(() -> layOut(panel, 1000, 698));
            LocalDate selectedWeek = onEdt(panel::getSelectedWeekStart);
            press(cell(january(28)), new Point(30, 20));
            assertEquals(january(28), start());
            press(cell(january(28)).getDayLabel(), new Point(1, 1));
            assertEquals(january(28), start());
            press(cell(january(30)), new Point(30, 20));
            assertEquals(january(28), start());
            press(cell(LocalDate.of(2027, 2, 3)), new Point(30, 20));
            assertAll(
                    () -> assertEquals(LocalDate.of(2027, 2, 3), start()),
                    () -> assertEquals(YearMonth.of(2027, 1), onEdt(panel::getNavigationCursor)),
                    () -> assertEquals(selectedWeek, onEdt(panel::getSelectedWeekStart)));
            enter(cell(january(6)));
            assertEquals(january(6), onEdt(panel.getCalendarPanel()::getHoveredDate));
            enter(cell(january(9)));
            assertAll(
                    () -> assertNull(onEdt(panel.getCalendarPanel()::getHoveredDate), "a Saturday cannot be chosen"),
                    () -> assertNull(onEdt(panel.getCalendarPanel()::getHoveredWeekStart)));
        }

        @Test
        @DisplayName("Work Schedule still selects whole weeks, on weekends too, after using the planner")
        void weeksAfterPlanner() throws IOException {
            openPlanner(CYCLE);
            onEdt(() -> layOut(panel, 1000, 698));
            choose(january(12));
            show(PlanningMode.WORK_SCHEDULE);
            press(cell(january(30)), new Point(30, 20));
            assertAll(
                    () -> assertEquals(january(24), onEdt(panel::getSelectedWeekStart)),
                    () -> assertEquals(january(12), start()));
            assertFalse(onEdt(() -> panel.getCalendarPanel().getGrid().getActionMap().get("focusNextDay").isEnabled()),
                    "Left and Right do nothing with weeks");
        }

        @Test
        @DisplayName("Keyboard: in both calendars the arrows move by a day and a week, and Enter and Space choose")
        void keyboard() throws IOException {
            openPlanner(CYCLE);
            JComponent grid = onEdt(panel.getCalendarPanel()::getGrid);
            assertEquals(january(13), onEdt(panel.getCalendarPanel()::getFocusedDate), "today");
            key(grid, KeyEvent.VK_RIGHT);
            key(grid, KeyEvent.VK_DOWN);
            key(grid, KeyEvent.VK_ENTER);
            assertEquals(january(21), start());
            key(grid, KeyEvent.VK_LEFT);
            key(grid, KeyEvent.VK_UP);
            key(grid, KeyEvent.VK_SPACE);
            assertAll(
                    () -> assertEquals(january(13), start()),
                    () -> assertTrue(onEdt(() -> grid.getAccessibleContext().getAccessibleDescription())
                            .startsWith("Wednesday, January 13, 2027")));
            click(panel.getAnnualViewButton());
            JComponent annual = onEdt(panel.getAnnualCalendarPanel()::getMonthGrid);
            assertEquals(january(13), onEdt(panel.getAnnualCalendarPanel()::getFocusedDate), "the start");
            for (int week = 0; week < 3; week++) {
                key(annual, KeyEvent.VK_DOWN);
            }
            key(annual, KeyEvent.VK_ENTER);
            assertEquals(LocalDate.of(2027, 2, 3), start());
        }

        @Test
        @DisplayName("Annual: a click chooses a date without leaving the view; blanks do nothing; one Tab stop for all dates")
        void annual() throws IOException {
            openPlanner(CYCLE);
            click(panel.getAnnualViewButton());
            press(annualCell(LocalDate.of(2027, 8, 4)), new Point(2, 2));
            CompactDayCell blank = onEdt(() -> panel.getAnnualCalendarPanel().getMonthPanels().getFirst().getCells().getFirst());
            press(blank, new Point(2, 2));
            press(annualCell(LocalDate.of(2027, 8, 7)), new Point(2, 2));
            enter(annualCell(LocalDate.of(2027, 8, 5)));
            assertAll(
                    () -> assertTrue(onEdt(blank::isPlaceholder)),
                    () -> assertEquals(LocalDate.of(2027, 8, 4), start()),
                    () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)),
                    () -> assertEquals(LocalDate.of(2027, 8, 5), onEdt(panel.getAnnualCalendarPanel()::getHoveredDate)),
                    () -> assertTrue(annualCell(LocalDate.of(2027, 8, 4)).getHighlight().selected()),
                    () -> assertTrue(onEdt(panel.getAnnualCalendarPanel().getMonthGrid()::isFocusable)),
                    () -> assertFalse(annualCell(january(4)).isFocusable()));
            click(onEdt(() -> panel.getAnnualCalendarPanel().getMonthPanels().get(7).getHeadingButton()));
            assertAll(
                    () -> assertEquals(YearMonth.of(2027, 8), onEdt(panel::getNavigationCursor)),
                    () -> assertEquals(CalendarView.MONTHLY, onEdt(panel::getView)),
                    () -> assertEquals(LocalDate.of(2027, 8, 4), start()));
            show(PlanningMode.WORK_SCHEDULE);
            click(panel.getAnnualViewButton());
            press(annualCell(january(6)), new Point(2, 2));
            assertAll(
                    () -> assertEquals(LocalDate.of(2027, 8, 4), start(), "an overview again"),
                    () -> assertFalse(onEdt(panel.getAnnualCalendarPanel().getMonthGrid()::isFocusable)));
        }
    }

    @Nested
    @DisplayName("VP-15 best dates")
    class BestDates {

        @Test
        @DisplayName("Offers the period shown, and a result becomes the simulation, in the same view, without saving")
        void use() throws IOException {
            openPlanner(CYCLE + PLAN);
            List<ScriptedPlannerDialogs.Search> shown = new ArrayList<>();
            VacationRequest chosen = new VacationRequest(LocalDate.of(2027, 6, 7), 10);
            dialogs.search = search -> {
                shown.add(search);
                return shown.size() == 1 ? Optional.empty() : Optional.of(chosen);
            };
            click(planner.getFindButton());
            assertEquals(Optional.of(SAVED), onEdt(() -> planner.getState().getDraftRequest()), "cancelled");
            click(panel.getAnnualViewButton());
            click(planner.getFindButton());
            assertAll(
                    () -> assertEquals(january(1), shown.getFirst().first()),
                    () -> assertEquals(january(31), shown.getFirst().last()),
                    () -> assertEquals(10, shown.getFirst().days()),
                    () -> assertEquals(LocalDate.of(2027, 12, 31), shown.getLast().last()),
                    () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)),
                    () -> assertEquals(YearMonth.of(2027, 6), onEdt(panel::getNavigationCursor)),
                    () -> assertEquals(Optional.of(chosen), onEdt(() -> planner.getState().getDraftRequest())),
                    () -> assertEquals(Optional.of(SAVED), onEdt(() -> planner.getState().getSaved())),
                    () -> assertEquals(0, executor.pendingCount()),
                    () -> assertEquals(CYCLE + PLAN, config()));
        }

        @Test
        @DisplayName("Needs a number of days, but no start")
        void available() throws IOException {
            openPlanner(CYCLE);
            assertTrue(onEdt(planner.getFindButton()::isEnabled));
        }
    }

    @Nested
    @DisplayName("VP-10 languages, themes and layout")
    class Presentation {

        @Test
        @DisplayName("Switching the language and the theme keeps the simulation, invalid text included, and writes nothing")
        void switches() throws IOException {
            openPlanner(CYCLE + PLAN);
            choose(january(4));
            type("many");
            onEdt(() -> panel.applyLanguage(Messages.of(ApplicationLanguage.SPANISH)));
            FlatLafExtension.changeTheme(ApplicationTheme.DARK, panel, panel::refreshTheme);
            assertAll(
                    () -> assertEquals("many", onEdt(() -> ((JSpinner.DefaultEditor) planner.getDaysSpinner().getEditor())
                            .getTextField().getText())),
                    () -> assertEquals("Los días de vacaciones deben ser un número entero entre 1 y 366.", message()),
                    () -> assertEquals(january(4), onEdt(() -> planner.getState().getDraftStart())),
                    () -> assertEquals("Lun, 4 ene 2027", onEdt(planner::getStartText)),
                    () -> assertEquals("Guardar plan", onEdt(planner.getSaveButton()::getText)),
                    () -> assertEquals(0, executor.pendingCount()));
            type("2");
            assertEquals("Mié, 6 ene 2027", value(Metric.RETURN));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("At the initial and minimum sizes no text is cut, all six weeks are usable, and the title stays centered")
        void layout(ApplicationLanguage language) throws IOException {
            open(CYCLE + HOLIDAY + PLAN, language);
            show(PlanningMode.VACATION_PLANNER);
            for (int height : new int[] {698, 523}) {
                for (CalendarView view : CalendarView.values()) {
                    click(view == CalendarView.MONTHLY ? panel.getMonthlyViewButton() : panel.getAnnualViewButton());
                    onEdt(() -> {
                        layOut(panel, 1000, height);
                        List<String> cut = new ArrayList<>();
                        collectCut(panel, cut);
                        assertEquals(List.of(), cut, language + " " + view + " " + height);
                        if (view == CalendarView.MONTHLY) {
                            panel.getCalendarPanel().getCells().forEach(cell ->
                                    assertTrue(cell.getHeight() >= cell.getPreferredSize().height,
                                            cell.getHeight() + " < " + cell.getPreferredSize().height));
                        }
                    });
                }
            }
        }

        @Test
        @DisplayName("A narrow cell leaves out the word but never the day number or the holiday mark")
        void narrowCells() throws IOException {
            openPlanner(CYCLE + HOLIDAY);
            DayCell cell = onEdt(() -> panel.getCalendarPanel().getCells().stream()
                    .filter(candidate -> candidate.getDate().equals(january(21))).findFirst().orElseThrow());
            onEdt(() -> {
                for (int width : new int[] {200, 60}) {
                    cell.setSize(width, 60);
                    layOutTree(cell);
                    assertAll(
                            () -> assertEquals(cell.getDayLabel().getPreferredSize().width, cell.getDayLabel().getWidth()),
                            () -> assertTrue(cell.getHolidayLabel().getWidth() > 0),
                            () -> assertTrue(cell.getHolidayLabel().getX() >= cell.getDayLabel().getWidth()),
                            () -> assertEquals(width == 200, cell.getPlanLabel().getWidth() > 0));
                }
            });
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("The mnemonics of what is visible at once are different, and letters of their texts")
        void mnemonics(ApplicationLanguage language) throws IOException {
            open(CYCLE, language);
            for (PlanningMode mode : PlanningMode.values()) {
                show(mode);
                Map<Integer, String> used = new HashMap<>();
                onEdt(() -> collectMnemonics(panel, used, language + " " + mode));
                assertTrue(used.size() >= 6, used::toString);
            }
        }
    }

    private static void collectMnemonics(Container root, Map<Integer, String> used, String where) {
        for (Component child : root.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            int mnemonic = child instanceof AbstractButton button ? button.getMnemonic()
                    : child instanceof JLabel label ? label.getDisplayedMnemonic() : 0;
            if (mnemonic != 0) {
                String text = child instanceof AbstractButton button ? button.getText() : ((JLabel) child).getText();
                assertNull(used.put(mnemonic, text), () -> where + ": " + (char) mnemonic + " of " + text + " in " + used);
                assertTrue(text.toUpperCase(java.util.Locale.ROOT).indexOf(mnemonic) >= 0, text);
            }
            if (child instanceof Container container) {
                collectMnemonics(container, used, where);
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
            if (text != null && !text.isEmpty() && child.getWidth() > 0 && child.getWidth() < child.getPreferredSize().width) {
                cut.add(text + ": " + child.getWidth() + " < " + child.getPreferredSize().width);
            }
            if (child instanceof Container container) {
                collectCut(container, cut);
            }
        }
    }

    private static void layOut(Container root, int width, int height) {
        invalidateTree(root);
        root.setSize(width, height);
        for (int pass = 0; pass < 3; pass++) {
            layOutTree(root);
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
