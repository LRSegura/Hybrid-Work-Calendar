package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.startPanel;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import javax.swing.JComboBox;
import javax.swing.JSpinner;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.formdev.flatlaf.FlatClientProperties;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Headless checks of the cycle flow: pending controls, Generate, Reset and navigation. The
 * configuration file lives in a temporary directory; persistence itself is covered by
 * {@link MainPanelPersistenceTest}.
 */
@ExtendWith(FlatLafExtension.class)
class MainPanelTest {

    /** Friday, December 11, 2026, at noon UTC. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);
    private static final LocalDate WEEK_OF_DECEMBER_6 = LocalDate.of(2026, 12, 6);

    @TempDir
    Path temporaryDirectory;

    private ExecutorService ioExecutor;
    private MainPanel panel;

    @BeforeEach
    void createPanel() {
        ioExecutor = Executors.newSingleThreadExecutor();
        ApplicationConfigStore store = new ApplicationConfigStore(temporaryDirectory.resolve("config.properties"));
        panel = startPanel(CLOCK, store, ioExecutor);
        waitUntilIdle();
    }

    @AfterEach
    void stopExecutor() {
        ioExecutor.shutdownNow();
    }

    @Nested
    @DisplayName("Initial state")
    class InitialState {

        @Test
        @DisplayName("Starts in the current month with 3x1, no selection and no work colors")
        void startsWithoutCycle() {
            assertAll(
                    () -> assertEquals(YearMonth.of(2026, 12), onEdt(panel::getVisibleMonth).getYearMonth()),
                    () -> assertEquals("December 2026", onEdt(panel::getMonthText)),
                    () -> assertEquals(3, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())),
                    () -> assertEquals(1, onEdt(() -> panel.getOnSiteWeeksSpinner().getValue())),
                    () -> assertNull(onEdt(panel::getSelectedWeekStart)),
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertEquals("Click a week in the calendar", onEdt(panel::getSelectedWeekText)),
                    () -> assertEquals("Active cycle: None", onEdt(panel::getActiveCycleText)),
                    () -> assertEquals("No active cycle", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertFalse(onEdt(() -> panel.getGenerateButton().isEnabled())),
                    () -> assertNoWorkColors());
        }

        @Test
        @DisplayName("Spinners accept only 1 to 52 weeks")
        void spinnerBounds() {
            JSpinner spinner = onEdt(panel::getRemoteWeeksSpinner);
            onEdt(() -> spinner.setValue(52));
            assertEquals(52, onEdt(spinner::getValue));
            assertNull(onEdt(spinner::getNextValue));
            onEdt(() -> spinner.setValue(1));
            assertNull(onEdt(spinner::getPreviousValue));
        }
    }

    @Nested
    @DisplayName("Generate")
    class Generate {

        @Test
        @DisplayName("Selecting a week enables Generate without applying anything")
        void selectionEnablesGenerate() {
            selectWeek(WEEK_OF_DECEMBER_13);
            assertAll(
                    () -> assertTrue(onEdt(() -> panel.getGenerateButton().isEnabled())),
                    () -> assertEquals("Dec 13 – Dec 19, 2026", onEdt(panel::getSelectedWeekText)),
                    () -> assertEquals("Press Generate to apply the cycle.", onEdt(panel::getStatusText)),
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertNoWorkColors());
        }

        @Test
        @DisplayName("T25 generating 2x2 from one selected row gives two on-site weeks, then two remote")
        void generatesTwoByTwo() {
            selectWeek(WEEK_OF_DECEMBER_13);
            setSpinners(2, 2);
            generate();

            assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule));
            Map<LocalDate, WorkMode> modes = shownWorkModes();
            assertAll(
                    () -> assertEquals(WorkMode.REMOTE, modes.get(LocalDate.of(2026, 11, 30))),
                    () -> assertEquals(WorkMode.REMOTE, modes.get(LocalDate.of(2026, 12, 7))),
                    () -> assertEquals(WorkMode.ON_SITE, modes.get(LocalDate.of(2026, 12, 14))),
                    () -> assertEquals(WorkMode.ON_SITE, modes.get(LocalDate.of(2026, 12, 18))),
                    () -> assertEquals(WorkMode.ON_SITE, modes.get(LocalDate.of(2026, 12, 21))),
                    () -> assertEquals(WorkMode.REMOTE, modes.get(LocalDate.of(2026, 12, 28))),
                    () -> assertEquals(WorkMode.REMOTE, modes.get(LocalDate.of(2027, 1, 4))),
                    () -> assertNull(modes.get(LocalDate.of(2026, 12, 13)), "Sunday has no work color"),
                    () -> assertNull(modes.get(LocalDate.of(2026, 12, 19)), "Saturday has no work color"));
            assertAll(
                    () -> assertEquals("Active cycle: 2 remote weeks + 2 on-site weeks, starting with the week of "
                            + "Dec 13 – Dec 19, 2026", onEdt(panel::getActiveCycleText)),
                    () -> assertEquals("Active: 2 remote + 2 on-site", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertEquals("Calendar generated and saved.", onEdt(panel::getStatusText)));
        }

        @Test
        @DisplayName("Generating 3x1 colors working days only and matches the domain for every cell")
        void generatesThreeByOne() {
            selectWeek(WEEK_OF_DECEMBER_13);
            generate();
            assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1), onEdt(panel::getActiveSchedule));
            assertCellsMatch(onEdt(panel::getActiveSchedule));
            assertEquals("Active cycle: 3 remote weeks + 1 on-site week, starting with the week of "
                    + "Dec 13 – Dec 19, 2026", onEdt(panel::getActiveCycleText));
        }

        @Test
        @DisplayName("The active cycle summary shows the applied cycle, not the pending edits")
        void activeSummaryIgnoresPendingEdits() {
            selectWeek(WEEK_OF_DECEMBER_13);
            generate();
            selectWeek(LocalDate.of(2026, 12, 27));
            onEdt(() -> {
                panel.getRemoteWeeksSpinner().setValue(2);
                panel.getOnSiteWeeksSpinner().setValue(2);
            });
            assertAll(
                    () -> assertEquals("Dec 27, 2026 – Jan 2, 2027", onEdt(panel::getSelectedWeekText)),
                    () -> assertEquals("Active: 3 remote + 1 on-site", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertEquals("Press Generate to apply the cycle.", onEdt(panel::getStatusText)));
        }

        @Test
        @DisplayName("Generate is styled by the theme as the primary action and Reset as a secondary one")
        void generateIsPrimaryAction() {
            assertAll(
                    () -> assertEquals(CalendarStyle.STYLE_PRIMARY_BUTTON, onEdt(() -> panel.getGenerateButton()
                            .getClientProperty(FlatClientProperties.STYLE_CLASS))),
                    () -> assertEquals(CalendarStyle.STYLE_SECONDARY_BUTTON, onEdt(() -> panel.getResetButton()
                            .getClientProperty(FlatClientProperties.STYLE_CLASS))));
            selectWeek(WEEK_OF_DECEMBER_13);
            assertAll(
                    () -> assertEquals(CalendarStyle.color(CalendarStyle.ACCENT),
                            onEdt(() -> panel.getGenerateButton().getBackground())),
                    () -> assertEquals(CalendarStyle.color(CalendarStyle.PRIMARY_BUTTON_TEXT),
                            onEdt(() -> panel.getGenerateButton().getForeground())),
                    () -> assertNotEquals(CalendarStyle.color(CalendarStyle.ACCENT),
                            onEdt(() -> panel.getResetButton().getBackground())));
        }

        @Test
        @DisplayName("Generate keeps the visible month and the selection")
        void keepsVisibleMonthAndSelection() {
            click(panel.getNextMonthButton());
            selectWeek(LocalDate.of(2027, 1, 10));
            generate();
            assertAll(
                    () -> assertEquals(YearMonth.of(2027, 1), onEdt(panel::getVisibleMonth).getYearMonth()),
                    () -> assertEquals(LocalDate.of(2027, 1, 10), onEdt(panel::getSelectedWeekStart)),
                    () -> assertEquals(LocalDate.of(2027, 1, 10),
                            onEdt(() -> panel.getCalendarPanel().getSelectedWeekStart())));
        }

        @Test
        @DisplayName("Generating again replaces the previous cycle for every date")
        void generatingAgainReplacesCycle() {
            selectWeek(WEEK_OF_DECEMBER_13);
            generate();
            selectWeek(WEEK_OF_DECEMBER_6);
            setSpinners(1, 1);
            generate();
            WorkSchedule expected = new WorkSchedule(WEEK_OF_DECEMBER_6, 1, 1);
            assertEquals(expected, onEdt(panel::getActiveSchedule));
            assertCellsMatch(expected);
        }

        @Test
        @DisplayName("Generate confirms a valid value still being typed in a spinner")
        void confirmsPendingSpinnerText() {
            selectWeek(WEEK_OF_DECEMBER_13);
            typeInSpinner(panel.getRemoteWeeksSpinner(), " 2 ");
            typeInSpinner(panel.getOnSiteWeeksSpinner(), "2");
            generate();
            assertAll(
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(2, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())));
        }
    }

    @Nested
    @DisplayName("Pending changes (T24, in memory)")
    class PendingChanges {

        @Test
        @DisplayName("T24 editing spinners or selecting another row does not change the active cycle")
        void pendingEditsDoNotChangeActiveCycle() {
            selectWeek(WEEK_OF_DECEMBER_13);
            generate();
            WorkSchedule applied = onEdt(panel::getActiveSchedule);
            Map<LocalDate, WorkMode> colorsBefore = shownWorkModes();

            setSpinners(2, 2);
            selectWeek(WEEK_OF_DECEMBER_6);
            typeInSpinner(panel.getOnSiteWeeksSpinner(), "5");

            assertAll(
                    () -> assertEquals(applied, onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(colorsBefore, shownWorkModes()),
                    () -> assertEquals(applied, onEdt(() -> panel.getCalendarPanel().getWorkSchedule())),
                    () -> assertEquals(WEEK_OF_DECEMBER_6, onEdt(panel::getSelectedWeekStart)),
                    () -> assertEquals("Press Generate to apply the cycle.", onEdt(panel::getStatusText)),
                    () -> assertTrue(onEdt(panel::getActiveCycleText).contains("3 remote weeks + 1 on-site week")));
        }

        @Test
        @DisplayName("T24 a pending selection without Generate never colors the calendar")
        void selectionAloneDoesNotColor() {
            selectWeek(WEEK_OF_DECEMBER_13);
            setSpinners(2, 2);
            click(panel.getNextMonthButton());
            assertAll(
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertNoWorkColors());
        }
    }

    @Nested
    @DisplayName("Invalid input")
    class InvalidInput {

        @ParameterizedTest(name = "Remote weeks \"{0}\" is rejected and keeps the active cycle")
        @ValueSource(strings = {"0", "53", "-1", "abc", "2.5", "2abc", "", "99999999999"})
        void rejectsInvalidRemoteWeeks(String text) {
            assertRejected(panel.getRemoteWeeksSpinner(), text,
                    "Remote weeks must be a whole number between 1 and 52.");
        }

        @ParameterizedTest(name = "On-site weeks \"{0}\" is rejected and keeps the active cycle")
        @ValueSource(strings = {"0", "53", "1,5", " "})
        void rejectsInvalidOnSiteWeeks(String text) {
            assertRejected(panel.getOnSiteWeeksSpinner(), text,
                    "On-site weeks must be a whole number between 1 and 52.");
        }

        private void assertRejected(JSpinner spinner, String text, String expectedMessage) {
            selectWeek(WEEK_OF_DECEMBER_13);
            generate();
            WorkSchedule applied = onEdt(panel::getActiveSchedule);
            Map<LocalDate, WorkMode> colorsBefore = shownWorkModes();

            selectWeek(WEEK_OF_DECEMBER_6);
            typeInSpinner(spinner, text);
            generate();

            assertAll(
                    () -> assertEquals(applied, onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(colorsBefore, shownWorkModes()),
                    () -> assertEquals(expectedMessage, onEdt(panel::getStatusText)),
                    () -> assertEquals(CalendarStyle.color(CalendarStyle.STATUS_ERROR_TEXT), onEdt(panel::getStatusColor)));
        }

        @Test
        @DisplayName("An invalid first attempt without an active cycle applies nothing")
        void invalidInputWithoutActiveCycle() {
            selectWeek(WEEK_OF_DECEMBER_13);
            typeInSpinner(panel.getRemoteWeeksSpinner(), "60");
            generate();
            assertAll(
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertNoWorkColors());
        }
    }

    @Nested
    @DisplayName("Navigation with an active cycle")
    class Navigation {

        @Test
        @DisplayName("Navigating in both directions keeps the cycle, the selection and the controls")
        void navigationKeepsState() {
            selectWeek(WEEK_OF_DECEMBER_13);
            generate();
            WorkSchedule applied = onEdt(panel::getActiveSchedule);

            for (int step = 0; step < 3; step++) {
                click(panel.getPreviousMonthButton());
                assertCellsMatch(applied);
            }
            assertEquals(YearMonth.of(2026, 9), onEdt(panel::getVisibleMonth).getYearMonth());
            for (int step = 0; step < 16; step++) {
                click(panel.getNextMonthButton());
                assertCellsMatch(applied);
            }
            assertEquals(YearMonth.of(2028, 1), onEdt(panel::getVisibleMonth).getYearMonth());

            click(panel.getTodayButton());
            assertAll(
                    () -> assertEquals(YearMonth.of(2026, 12), onEdt(panel::getVisibleMonth).getYearMonth()),
                    () -> assertEquals(applied, onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(WEEK_OF_DECEMBER_13, onEdt(panel::getSelectedWeekStart)),
                    () -> assertEquals(3, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())),
                    () -> assertEquals(1, onEdt(() -> panel.getOnSiteWeeksSpinner().getValue())));
            assertCellsMatch(applied);
        }
    }

    @Nested
    @DisplayName("Reset (in memory)")
    class Reset {

        @Test
        @DisplayName("Reset removes the cycle and selection, restores 3x1 and returns to the current month")
        void resetRestoresInitialState() {
            selectWeek(WEEK_OF_DECEMBER_13);
            setSpinners(2, 2);
            generate();
            click(panel.getNextMonthButton());
            click(panel.getNextMonthButton());
            typeInSpinner(panel.getRemoteWeeksSpinner(), "abc");

            reset();

            assertAll(
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertNull(onEdt(panel::getSelectedWeekStart)),
                    () -> assertNull(onEdt(() -> panel.getCalendarPanel().getSelectedWeekStart())),
                    () -> assertNull(onEdt(() -> panel.getCalendarPanel().getHoveredWeekStart())),
                    () -> assertNull(onEdt(() -> panel.getCalendarPanel().getWorkSchedule())),
                    () -> assertEquals(3, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())),
                    () -> assertEquals(1, onEdt(() -> panel.getOnSiteWeeksSpinner().getValue())),
                    () -> assertEquals("3", onEdt(() -> textOf(panel.getRemoteWeeksSpinner()))),
                    () -> assertEquals("1", onEdt(() -> textOf(panel.getOnSiteWeeksSpinner()))),
                    () -> assertEquals(YearMonth.of(2026, 12), onEdt(panel::getVisibleMonth).getYearMonth()),
                    () -> assertEquals("Click a week in the calendar", onEdt(panel::getSelectedWeekText)),
                    () -> assertEquals("Active cycle: None", onEdt(panel::getActiveCycleText)),
                    () -> assertEquals("No active cycle", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertEquals(" ", onEdt(panel::getStatusText)),
                    () -> assertFalse(onEdt(() -> panel.getGenerateButton().isEnabled())),
                    () -> assertNoWorkColors());
        }

        @Test
        @DisplayName("Reset keeps weekends neutral and today highlighted")
        void resetKeepsNeutralStyles() {
            selectWeek(WEEK_OF_DECEMBER_13);
            generate();
            reset();
            List<DayCell> cells = onEdt(() -> panel.getCalendarPanel().getCells());
            assertAll(
                    () -> assertEquals(1, cells.stream().filter(DayCell::isToday).count()),
                    () -> assertTrue(cells.stream().filter(DayCell::isNonWorkingDay)
                            .allMatch(cell -> CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND).equals(cell.getBackground()))));
        }
    }

    @Nested
    @DisplayName("One on-site day every four weeks")
    class SingleDay {

        private static final LocalDate WEEK_OF_NOVEMBER_29 = LocalDate.of(2026, 11, 29);
        private static final WorkSchedule WEDNESDAY_FROM_NOVEMBER_29 =
                WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_NOVEMBER_29, DayOfWeek.WEDNESDAY);

        @Test
        @DisplayName("The weekly cycle is the default type and the on-site day offers Monday to Friday only, none chosen")
        void defaultsToWeekly() {
            JComboBox<DayOfWeek> days = onEdt(panel::getOnSiteDayComboBox);
            List<DayOfWeek> items = onEdt(() -> java.util.stream.IntStream.range(0, days.getItemCount())
                    .mapToObj(days::getItemAt).toList());
            assertAll(
                    () -> assertEquals(ScheduleType.WEEKLY, onEdt(() -> panel.getScheduleTypeComboBox().getSelectedItem())),
                    () -> assertTrue(onEdt(panel::isShowingWeeklyControls)),
                    () -> assertEquals("First on-site week", onEdt(panel::getSelectedWeekCaption)),
                    () -> assertEquals(List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY), items),
                    () -> assertNull(onEdt(days::getSelectedItem)),
                    () -> assertEquals(List.of("Weekly cycle", "One on-site day every 4 weeks"),
                            onEdt(() -> List.of(MainPanel.scheduleTypeLabel(ScheduleType.WEEKLY),
                                    MainPanel.scheduleTypeLabel(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS)))));
        }

        @Test
        @DisplayName("Choosing the type shows the on-site day instead of the week counts and asks for a day")
        void choosingTypeShowsDayControl() {
            chooseType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            assertAll(
                    () -> assertTrue(onEdt(panel::isShowingSingleDayControls)),
                    () -> assertEquals("Reference week", onEdt(panel::getSelectedWeekCaption)),
                    () -> assertNull(onEdt(() -> panel.getOnSiteDayComboBox().getSelectedItem()), "no day is assumed"),
                    () -> assertEquals("Choose the on-site day and select its week in the calendar.",
                            onEdt(panel::getStatusText)),
                    () -> assertFalse(onEdt(() -> panel.getGenerateButton().isEnabled())),
                    () -> assertEquals("Select the week of the on-site day in the calendar first",
                            onEdt(() -> panel.getGenerateButton().getToolTipText())),
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertNoWorkColors());

            chooseType(ScheduleType.WEEKLY);
            assertAll(
                    () -> assertTrue(onEdt(panel::isShowingWeeklyControls)),
                    () -> assertEquals("First on-site week", onEdt(panel::getSelectedWeekCaption)));
        }

        @Test
        @DisplayName("Generate needs both the week and the day, chosen in either order")
        void generateNeedsWeekAndDay() {
            chooseType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            selectWeek(WEEK_OF_DECEMBER_13);
            assertAll(
                    () -> assertFalse(onEdt(() -> panel.getGenerateButton().isEnabled())),
                    () -> assertEquals("Choose the on-site day first",
                            onEdt(() -> panel.getGenerateButton().getToolTipText())),
                    () -> assertEquals("Choose the on-site day, then press Generate.", onEdt(panel::getStatusText)));

            chooseDay(DayOfWeek.WEDNESDAY);
            assertAll(
                    () -> assertTrue(onEdt(() -> panel.getGenerateButton().isEnabled())),
                    () -> assertEquals("Press Generate to apply: on-site on Wednesday, Dec 16, 2026, then every four weeks.",
                            onEdt(panel::getStatusText)),
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertNoWorkColors());

            reset();
            chooseType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            chooseDay(DayOfWeek.FRIDAY);
            assertEquals("Select the week of the on-site day in the calendar.", onEdt(panel::getStatusText));
            selectWeek(WEEK_OF_DECEMBER_6);
            assertAll(
                    () -> assertTrue(onEdt(() -> panel.getGenerateButton().isEnabled())),
                    () -> assertEquals("Press Generate to apply: on-site on Friday, Dec 11, 2026, then every four weeks.",
                            onEdt(panel::getStatusText)));
        }

        @Test
        @DisplayName("Selecting another row keeps the chosen day and moves its date")
        void selectingAnotherRowKeepsDay() {
            chooseType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            chooseDay(DayOfWeek.MONDAY);
            selectWeek(WEEK_OF_DECEMBER_13);
            selectWeek(LocalDate.of(2026, 12, 27));
            assertAll(
                    () -> assertEquals(DayOfWeek.MONDAY, onEdt(() -> panel.getOnSiteDayComboBox().getSelectedItem())),
                    () -> assertEquals("Press Generate to apply: on-site on Monday, Dec 28, 2026, then every four weeks.",
                            onEdt(panel::getStatusText)));
        }

        @Test
        @DisplayName("Generate applies the worked example: only every fourth Wednesday is on-site")
        void generatesWorkedExample() {
            generateSingleDay(WEEK_OF_NOVEMBER_29, DayOfWeek.WEDNESDAY);

            assertEquals(WEDNESDAY_FROM_NOVEMBER_29, onEdt(panel::getActiveSchedule));
            Map<LocalDate, WorkMode> modes = shownWorkModes();
            assertAll(
                    () -> assertEquals(WorkMode.ON_SITE, modes.get(LocalDate.of(2026, 12, 2))),
                    () -> assertEquals(WorkMode.ON_SITE, modes.get(LocalDate.of(2026, 12, 30))),
                    () -> assertEquals(2, modes.values().stream().filter(WorkMode.ON_SITE::equals).count(),
                            "December holds two on-site days"),
                    () -> assertEquals(WorkMode.REMOTE, modes.get(LocalDate.of(2026, 12, 1))),
                    () -> assertEquals(WorkMode.REMOTE, modes.get(LocalDate.of(2026, 12, 3))),
                    () -> assertEquals(WorkMode.REMOTE, modes.get(LocalDate.of(2026, 12, 16))),
                    () -> assertNull(modes.get(WEEK_OF_NOVEMBER_29), "Sunday has no work color"),
                    () -> assertNull(modes.get(LocalDate.of(2026, 12, 5)), "Saturday has no work color"),
                    () -> assertEquals("Active: Wednesday every 4 weeks", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertEquals("Active cycle: one on-site day every four weeks, on Wednesday, starting on "
                            + "Wednesday, Dec 2, 2026 in the week of Nov 29 – Dec 5, 2026; every other working day "
                            + "is remote", onEdt(panel::getActiveCycleText)),
                    () -> assertEquals("Calendar generated and saved.", onEdt(panel::getStatusText)),
                    () -> assertEquals(WEEK_OF_NOVEMBER_29, onEdt(panel::getSelectedWeekStart)));
            assertCellsMatch(WEDNESDAY_FROM_NOVEMBER_29);
        }

        @ParameterizedTest(name = "{0} can be generated")
        @org.junit.jupiter.params.provider.EnumSource(value = DayOfWeek.class,
                names = {"MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"})
        void everyWorkingDayCanBeGenerated(DayOfWeek day) {
            generateSingleDay(WEEK_OF_DECEMBER_13, day);
            WorkSchedule expected = WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_DECEMBER_13, day);
            assertEquals(expected, onEdt(panel::getActiveSchedule));
            assertCellsMatch(expected);
        }

        @Test
        @DisplayName("Navigation, Today and adjacent-month days follow the 28-day recurrence")
        void navigationFollowsRecurrence() {
            generateSingleDay(WEEK_OF_NOVEMBER_29, DayOfWeek.WEDNESDAY);
            click(panel.getNextMonthButton());
            Map<LocalDate, WorkMode> january = shownWorkModes();
            assertAll(
                    () -> assertEquals(WorkMode.ON_SITE, january.get(LocalDate.of(2026, 12, 30)), "adjacent-month day"),
                    () -> assertEquals(WorkMode.ON_SITE, january.get(LocalDate.of(2027, 1, 27))),
                    () -> assertEquals(WorkMode.REMOTE, january.get(LocalDate.of(2027, 1, 13))));
            click(panel.getNextMonthButton());
            assertEquals(WorkMode.ON_SITE, shownWorkModes().get(LocalDate.of(2027, 2, 24)));
            assertCellsMatch(WEDNESDAY_FROM_NOVEMBER_29);
            for (int step = 0; step < 4; step++) {
                click(panel.getPreviousMonthButton());
                assertCellsMatch(WEDNESDAY_FROM_NOVEMBER_29);
            }
            assertEquals(WorkMode.ON_SITE, shownWorkModes().get(LocalDate.of(2026, 11, 4)));
            click(panel.getTodayButton());
            assertAll(
                    () -> assertEquals(YearMonth.of(2026, 12), onEdt(panel::getVisibleMonth).getYearMonth()),
                    () -> assertEquals(WEDNESDAY_FROM_NOVEMBER_29, onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(WEEK_OF_NOVEMBER_29, onEdt(() -> panel.getCalendarPanel().getSelectedWeekStart())),
                    () -> assertEquals(1, onEdt(() -> panel.getCalendarPanel().getCells()).stream()
                            .filter(DayCell::isToday).count()));
            assertCellsMatch(WEDNESDAY_FROM_NOVEMBER_29);
        }

        @Test
        @DisplayName("Pending day, row and type changes neither recolor the calendar nor change the summary")
        void pendingChangesDoNotApply() {
            generateSingleDay(WEEK_OF_NOVEMBER_29, DayOfWeek.WEDNESDAY);
            Map<LocalDate, WorkMode> colorsBefore = shownWorkModes();

            chooseDay(DayOfWeek.FRIDAY);
            assertEquals("Press Generate to apply: on-site on Friday, Dec 4, 2026, then every four weeks.",
                    onEdt(panel::getStatusText));
            selectWeek(WEEK_OF_DECEMBER_13);
            chooseType(ScheduleType.WEEKLY);
            setSpinners(2, 2);

            assertAll(
                    () -> assertEquals(WEDNESDAY_FROM_NOVEMBER_29, onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(WEDNESDAY_FROM_NOVEMBER_29, onEdt(() -> panel.getCalendarPanel().getWorkSchedule())),
                    () -> assertEquals(colorsBefore, shownWorkModes()),
                    () -> assertEquals("Active: Wednesday every 4 weeks", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertEquals("Press Generate to apply the cycle.", onEdt(panel::getStatusText)));
        }

        @Test
        @DisplayName("Returning to the active settings clears the pending hint")
        void returningToActiveSettingsClearsHint() {
            generateSingleDay(WEEK_OF_NOVEMBER_29, DayOfWeek.WEDNESDAY);
            chooseDay(DayOfWeek.THURSDAY);
            chooseType(ScheduleType.WEEKLY);
            assertEquals("Press Generate to apply the cycle.", onEdt(panel::getStatusText));
            chooseType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            chooseDay(DayOfWeek.WEDNESDAY);
            assertEquals(" ", onEdt(panel::getStatusText));
        }

        @Test
        @DisplayName("Switching types keeps the selected row and each type's draft controls")
        void switchingTypesKeepsDrafts() {
            selectWeek(WEEK_OF_DECEMBER_13);
            setSpinners(5, 2);
            chooseType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            chooseDay(DayOfWeek.TUESDAY);
            chooseType(ScheduleType.WEEKLY);
            assertAll(
                    () -> assertEquals(WEEK_OF_DECEMBER_13, onEdt(panel::getSelectedWeekStart)),
                    () -> assertEquals(5, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())),
                    () -> assertEquals(2, onEdt(() -> panel.getOnSiteWeeksSpinner().getValue())));
            chooseType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            assertAll(
                    () -> assertEquals(DayOfWeek.TUESDAY, onEdt(() -> panel.getOnSiteDayComboBox().getSelectedItem())),
                    () -> assertEquals(WEEK_OF_DECEMBER_13, onEdt(() -> panel.getCalendarPanel().getSelectedWeekStart())));
        }

        @Test
        @DisplayName("Invalid text in the hidden week counts does not block a single-day Generate")
        void hiddenInvalidSpinnersDoNotBlock() {
            selectWeek(WEEK_OF_DECEMBER_13);
            typeInSpinner(panel.getRemoteWeeksSpinner(), "abc");
            typeInSpinner(panel.getOnSiteWeeksSpinner(), "99");
            chooseType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            chooseDay(DayOfWeek.THURSDAY);
            generate();
            assertAll(
                    () -> assertEquals(WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_DECEMBER_13, DayOfWeek.THURSDAY),
                            onEdt(panel::getActiveSchedule)),
                    () -> assertEquals("Calendar generated and saved.", onEdt(panel::getStatusText)),
                    () -> assertEquals("abc", onEdt(() -> textOf(panel.getRemoteWeeksSpinner())), "the draft is kept"));

            // Back in the weekly cycle, the invalid draft is still validated and rejected.
            chooseType(ScheduleType.WEEKLY);
            generate();
            assertAll(
                    () -> assertEquals("Remote weeks must be a whole number between 1 and 52.", onEdt(panel::getStatusText)),
                    () -> assertEquals(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS, onEdt(panel::getActiveSchedule).getType()));
        }

        @Test
        @DisplayName("Weekly, single-day and weekly again each replace the active schedule completely")
        void switchingActiveTypes() {
            selectWeek(WEEK_OF_DECEMBER_13);
            setSpinners(2, 2);
            generate();
            generateSingleDay(WEEK_OF_DECEMBER_6, DayOfWeek.MONDAY);
            WorkSchedule singleDay = WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_DECEMBER_6, DayOfWeek.MONDAY);
            assertEquals(singleDay, onEdt(panel::getActiveSchedule));
            assertCellsMatch(singleDay);

            chooseType(ScheduleType.WEEKLY);
            selectWeek(WEEK_OF_DECEMBER_13);
            generate();
            WorkSchedule weekly = new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2);
            assertAll(
                    () -> assertEquals(weekly, onEdt(panel::getActiveSchedule)),
                    () -> assertEquals("Active: 2 remote + 2 on-site", onEdt(panel::getActiveCycleSummaryText)));
            assertCellsMatch(weekly);
        }

        @Test
        @DisplayName("Reset returns to the weekly 3x1 settings and clears the chosen day")
        void resetReturnsToWeekly() {
            generateSingleDay(WEEK_OF_NOVEMBER_29, DayOfWeek.WEDNESDAY);
            click(panel.getNextMonthButton());
            reset();
            assertAll(
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(ScheduleType.WEEKLY, onEdt(() -> panel.getScheduleTypeComboBox().getSelectedItem())),
                    () -> assertTrue(onEdt(panel::isShowingWeeklyControls)),
                    () -> assertNull(onEdt(() -> panel.getOnSiteDayComboBox().getSelectedItem())),
                    () -> assertEquals(3, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())),
                    () -> assertEquals(1, onEdt(() -> panel.getOnSiteWeeksSpinner().getValue())),
                    () -> assertNull(onEdt(panel::getSelectedWeekStart)),
                    () -> assertNull(onEdt(() -> panel.getCalendarPanel().getHoveredWeekStart())),
                    () -> assertEquals(YearMonth.of(2026, 12), onEdt(panel::getVisibleMonth).getYearMonth()),
                    () -> assertEquals("No active cycle", onEdt(panel::getActiveCycleSummaryText)),
                    () -> assertEquals(" ", onEdt(panel::getStatusText)),
                    () -> assertFalse(onEdt(() -> panel.getGenerateButton().isEnabled())),
                    () -> assertNoWorkColors());
        }

        @Test
        @DisplayName("The controls are keyboard accessible: labeled, with mnemonics and accessible names")
        void controlsAreAccessible() {
            chooseType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            assertAll(
                    () -> assertTrue(onEdt(() -> panel.getScheduleTypeComboBox().isFocusable())),
                    () -> assertTrue(onEdt(() -> panel.getOnSiteDayComboBox().isFocusable())),
                    () -> assertEquals("Schedule type", onEdt(() -> panel.getScheduleTypeComboBox()
                            .getAccessibleContext().getAccessibleName())),
                    () -> assertEquals("On-site day", onEdt(() -> panel.getOnSiteDayComboBox()
                            .getAccessibleContext().getAccessibleName())),
                    () -> assertEquals("Selected week, the week of the on-site day", onEdt(() -> panel
                            .getSelectedWeekField().getAccessibleContext().getAccessibleName())),
                    () -> assertTrue(onEdt(() -> panel.getScheduleTypeComboBox().getToolTipText())
                            .contains("every 28 days")));
        }

        private void generateSingleDay(LocalDate weekStart, DayOfWeek day) {
            chooseType(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            chooseDay(day);
            selectWeek(weekStart);
            generate();
        }
    }

    @Test
    @DisplayName("describe() and summarize() explain a single-day schedule")
    void describesSingleDaySchedule() {
        WorkSchedule friday = WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 12, 27), DayOfWeek.FRIDAY);
        assertAll(
                () -> assertEquals("one on-site day every four weeks, on Friday, starting on Friday, Jan 1, 2027 "
                        + "in the week of Dec 27, 2026 – Jan 2, 2027; every other working day is remote",
                        MainPanel.describe(friday)),
                () -> assertEquals("Friday every 4 weeks", MainPanel.summarize(friday)),
                () -> assertEquals("3 remote + 1 on-site", MainPanel.summarize(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1))));
    }

    @Test
    @DisplayName("describe() uses singular and plural week units")
    void describesCycle() {
        assertAll(
                () -> assertEquals("1 remote week + 1 on-site week, starting with the week of Dec 13 – Dec 19, 2026",
                        MainPanel.describe(new WorkSchedule(WEEK_OF_DECEMBER_13, 1, 1))),
                () -> assertEquals("52 remote weeks + 2 on-site weeks, starting with the week of "
                                + "Dec 27, 2026 – Jan 2, 2027",
                        MainPanel.describe(new WorkSchedule(LocalDate.of(2026, 12, 27), 52, 2))));
    }

    // ---- Helpers ---------------------------------------------------------------------------

    /** Selects a visible week through the calendar's own keyboard path, which notifies the panel. */
    private void selectWeek(LocalDate weekStart) {
        onEdt(() -> {
            CalendarPanel calendar = panel.getCalendarPanel();
            int row = calendar.getVisibleMonth().getWeekStarts().indexOf(weekStart);
            assertTrue(row >= 0, () -> weekStart + " is not visible");
            calendar.moveFocus(-CalendarMonth.WEEK_COUNT);
            calendar.moveFocus(row);
            calendar.selectFocusedWeek();
        });
    }

    private void chooseType(ScheduleType type) {
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(type));
    }

    private void chooseDay(DayOfWeek day) {
        onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(day));
    }

    private void setSpinners(int remoteWeeks, int onSiteWeeks) {
        onEdt(() -> {
            panel.getRemoteWeeksSpinner().setValue(remoteWeeks);
            panel.getOnSiteWeeksSpinner().setValue(onSiteWeeks);
        });
    }

    private static void typeInSpinner(JSpinner spinner, String text) {
        onEdt(() -> ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setText(text));
    }

    private static String textOf(JSpinner spinner) {
        return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().getText();
    }

    private void generate() {
        click(panel.getGenerateButton());
        waitUntilIdle();
    }

    private void reset() {
        click(panel.getResetButton());
        waitUntilIdle();
    }

    private void waitUntilIdle() {
        waitOnEdtUntil(() -> !panel.isBusy(), "the configuration operation finishes");
    }

    private static void click(javax.swing.JButton button) {
        onEdt(() -> button.doClick(0));
    }

    private Map<LocalDate, WorkMode> shownWorkModes() {
        return onEdt(() -> panel.getCalendarPanel().getCells().stream()
                .filter(cell -> cell.getWorkMode() != null)
                .collect(Collectors.toMap(DayCell::getDate, DayCell::getWorkMode)));
    }

    private void assertNoWorkColors() {
        List<DayCell> cells = onEdt(() -> panel.getCalendarPanel().getCells());
        for (DayCell cell : cells) {
            assertNull(cell.getWorkMode(), cell.getDate()::toString);
            assertFalse(CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND).equals(cell.getBackground())
                    || CalendarStyle.color(CalendarStyle.ON_SITE_BACKGROUND).equals(cell.getBackground()), cell.getDate()::toString);
        }
    }

    private void assertCellsMatch(WorkSchedule schedule) {
        List<DayCell> cells = onEdt(() -> panel.getCalendarPanel().getCells());
        for (DayCell cell : cells) {
            LocalDate date = cell.getDate();
            if (CalendarMonth.isWeekend(date)) {
                assertNull(cell.getWorkMode(), date::toString);
                assertEquals(CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND), cell.getBackground(), date::toString);
            } else {
                WorkMode expected = schedule.getWorkMode(date);
                assertEquals(expected, cell.getWorkMode(), date::toString);
                assertEquals(DayCell.modeBackground(expected), cell.getBackground(), date::toString);
                assertEquals(DayCell.modeName(expected), cell.getModeLabel().getText(), date::toString);
            }
        }
    }
}
