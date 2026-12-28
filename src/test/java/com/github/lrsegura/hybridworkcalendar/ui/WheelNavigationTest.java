package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import java.awt.event.MouseWheelEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JSpinner;
import javax.swing.KeyStroke;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The mouse wheel over the calendars (RF-20), with real wheel events whose times are given by the
 * test. Headless components have no peer, and without one AWT does not pass a wheel event on to an
 * ancestor: {@link #wheel(Component, double, long, int)} does it as
 * {@code Component.dispatchMouseWheelToAncestor} would, so the events reach the listeners of the
 * application, and those of the scroll pane, as in a window.
 */
@ExtendWith(FlatLafExtension.class)
class WheelNavigationTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"), ZoneOffset.UTC);
    private static final String REST = "theme=LIGHT\nlanguage=ENGLISH\n";
    private static final String NO_CYCLE =
            "schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n" + REST;
    private static final String CYCLE = NO_CYCLE.replace("Start=", "Start=2027-01-17");
    private static final String SINGLE_DAY = "schemaVersion=3\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\n"
            + "referenceWeekStart=2027-01-17\nonSiteDay=TUESDAY\n" + REST;
    private static final String REMOTE = "schemaVersion=3\nscheduleType=FULLY_REMOTE\n" + REST;
    private static final String PLANNER = "holiday.2027-01-21=Sample\nvacation.start=2027-01-11\nvacation.days=10\n";
    private static final LocalDate DECEMBER_27 = LocalDate.of(2026, 12, 27);

    @TempDir
    Path temporaryDirectory;

    private final ManualExecutor executor = new ManualExecutor();
    private MainPanel panel;
    private AnnualCalendarPanel annual;
    private CalendarPanel monthly;
    /** The time of the next event, moved far enough for each movement to be isolated. */
    private long now = 1_000_000;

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
        panel = onEdt(() -> new MainPanel(CLOCK, store, loaded, executor, Messages.of(ApplicationLanguage.ENGLISH)));
        annual = panel.getAnnualCalendarPanel();
        monthly = panel.getCalendarPanel();
        layOut(738);
    }

    private void openAnnual(String content) throws IOException {
        open(content);
        click(panel.getAnnualViewButton());
        layOut(738);
    }

    private void layOut(int height) {
        onEdt(() -> {
            invalidateTree(panel);
            // As wide as the window opens: beside the statistics, Annual has its four columns also in a wide font.
            panel.setSize(1100, height);
            for (int pass = 0; pass < 4; pass++) {
                layOutTree(panel);
            }
        });
    }

    private static void click(AbstractButton button) {
        onEdt(() -> button.doClick(0));
    }

    private void choose(ScheduleType type) {
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(type));
    }

    /** One notch, or a part of one, by itself. */
    private void wheel(Component target, double rotation) {
        now += 1_000;
        wheel(target, rotation, now, 0);
    }

    private static MouseWheelEvent wheel(Component target, double rotation, long when, int modifiers) {
        return onEdt(() -> {
            Component receiver = target;
            Point point = new Point(1, 1);
            while (receiver != null && receiver.getMouseWheelListeners().length == 0) {
                point.translate(receiver.getX(), receiver.getY());
                receiver = receiver.getParent();
            }
            Component source = receiver == null ? target : receiver;
            MouseWheelEvent event = new MouseWheelEvent(source, MouseEvent.MOUSE_WHEEL, when, modifiers, point.x, point.y,
                    0, 0, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, (int) rotation, rotation);
            source.dispatchEvent(event);
            return event;
        });
    }

    private YearMonth cursor() {
        return onEdt(panel::getNavigationCursor);
    }

    private DayCell monthlyCell(int index) {
        return onEdt(monthly::getCells).get(index);
    }

    private CompactDayCell annualCell(LocalDate date) {
        return onEdt(() -> annual.getMonthPanels().get(date.getMonthValue() - 1).cellOf(date));
    }

    private static void press(JComponent component) {
        onEdt(() -> component.dispatchEvent(new MouseEvent(component, MouseEvent.MOUSE_PRESSED, 0, 0, 3, 3, 1, false,
                MouseEvent.BUTTON1)));
    }

    private void generate() {
        click(panel.getGenerateButton());
        finish();
    }

    private void finish() {
        executor.runAll();
        waitOnEdtUntil(() -> !panel.isBusy(), "the file operation finishes");
    }

    @Nested
    @DisplayName("Periods")
    class Periods {

        @Test
        @DisplayName("Monthly: up is the previous month and down the next one, across years and in February")
        void months() throws IOException {
            open(CYCLE);
            wheel(monthlyCell(10), -1);
            assertAll(
                    () -> assertEquals(YearMonth.of(2027, 1), cursor(), "the current month is the first one"),
                    () -> assertEquals("January 2027", onEdt(panel::getMonthText)),
                    () -> assertEquals(DECEMBER_27, onEdt(() -> monthly.getCells().getFirst().getDate())));
            wheel(monthlyCell(10), 1);
            assertEquals(YearMonth.of(2027, 2), cursor());
            assertEquals(28, datesOfTheMonth());
            for (int month = 0; month < 12; month++) {
                wheel(monthlyCell(10), 1);
            }
            assertAll(() -> assertEquals(YearMonth.of(2028, 2), cursor()), () -> assertEquals(29, datesOfTheMonth()));
        }

        private long datesOfTheMonth() {
            return onEdt(() -> monthly.getCells().stream().filter(cell -> YearMonth.from(cell.getDate())
                    .equals(panel.getNavigationCursor())).count());
        }

        @Test
        @DisplayName("Annual: a year at a time keeping the month of the cursor, whatever month is under the pointer")
        void years() throws IOException {
            open(CYCLE);
            for (int month = 0; month < 5; month++) {
                click(panel.getNextMonthButton());
            }
            click(panel.getAnnualViewButton());
            layOut(738);
            wheel(annualCell(LocalDate.of(2027, 11, 3)), 1);
            assertAll(
                    () -> assertEquals(YearMonth.of(2028, 6), cursor()),
                    () -> assertEquals("2028", onEdt(panel::getMonthText)),
                    () -> assertEquals(Year.of(2028), onEdt(annual::getYear)),
                    () -> assertEquals(LocalDate.of(2028, 2, 29), annualCell(LocalDate.of(2028, 2, 29)).getDate()));
            wheel(annualCell(LocalDate.of(2028, 1, 3)), -1);
            assertEquals(YearMonth.of(2027, 6), cursor());
            wheel(annualCell(LocalDate.of(2027, 1, 3)), 1);
            click(panel.getMonthlyViewButton());
            assertEquals("June 2028", onEdt(panel::getMonthText));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("The wheel leaves the window as the arrow does, without asking for the focus or writing anything")
        void sameAsTheArrows(CalendarView view) throws IOException {
            List<List<Object>> states = new ArrayList<>();
            for (boolean byWheel : new boolean[] {true, false}) {
                open(CYCLE + PLANNER);
                if (view == CalendarView.ANNUAL) {
                    click(panel.getAnnualViewButton());
                    layOut(523);
                    onEdt(() -> annual.getScrollPane().getVerticalScrollBar().setValue(60));
                }
                if (byWheel) {
                    wheel(view == CalendarView.ANNUAL ? annualCell(LocalDate.of(2027, 5, 5)) : monthlyCell(9), 1);
                } else {
                    click(panel.getNextMonthButton());
                }
                layOut(view == CalendarView.ANNUAL ? 523 : 698);
                states.add(onEdt(() -> {
                    List<Object> state = new ArrayList<>(List.of(panel.getNavigationCursor(), panel.getMonthText(),
                            panel.getStatusText(), panel.getSelectedWeekText(), monthly.getFocusedWeekStart(),
                            monthly.getFocusedDate(), annual.getScrollPane().getVerticalScrollBar().getValue()));
                    state.add(annual.getFocusedDate());
                    state.add(annual.getYear());
                    return state;
                }));
                assertAll(
                        () -> assertEquals(0, executor.pendingCount()),
                        () -> assertEquals(CYCLE + PLANNER, config()));
            }
            assertEquals(states.getLast(), states.getFirst());
        }
    }

    @Nested
    @DisplayName("Where the wheel works")
    class Targets {

        @Test
        @DisplayName("Everything in the monthly calendar moves one month: dates, their labels, headings and gaps")
        void monthlyContent() throws IOException {
            open(NO_CYCLE);
            List<Component> targets = new ArrayList<>(List.of(monthly, onEdt(monthly::getGrid)));
            targets.addAll(onEdt(monthly::getDayNameLabels));
            targets.addAll(onEdt(monthly::getCells));
            targets.addAll(monthlyCell(8).getInteractiveComponents());
            assertEachMovesOnce(targets, 1);
            assertAll(
                    () -> assertNull(onEdt(panel::getSelectedWeekStart)),
                    () -> assertEquals(CalendarView.MONTHLY, onEdt(panel::getView)));
        }

        @Test
        @DisplayName("Everything among the months moves one year: dates, empty slots, names, headings and gaps")
        void annualContent() throws IOException {
            openAnnual(NO_CYCLE);
            CompactMonthPanel january = onEdt(annual::getMonthPanels).getFirst();
            List<Component> targets = new ArrayList<>(List.of(onEdt(() -> annual.getScrollPane().getViewport()),
                    onEdt(annual::getMonthGrid), january, january.getCellsPanel(), january.getHeadingButton()));
            targets.addAll(january.getDayNameLabels());
            targets.addAll(january.getCells());
            assertTrue(january.getCells().getFirst().isPlaceholder());
            assertEachMovesOnce(targets, 12);
            assertAll(
                    () -> assertNull(onEdt(panel::getSelectedWeekStart)),
                    () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)));
        }

        private void assertEachMovesOnce(List<Component> targets, int months) {
            for (Component target : targets) {
                YearMonth before = cursor();
                wheel(target, 1);
                assertEquals(before.plusMonths(months), cursor(), target::toString);
                wheel(target, -1);
                assertEquals(before, cursor(), target::toString);
            }
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("Nothing outside the calendar has a wheel, except what it already had")
        void outside(CalendarView view) throws IOException {
            open(CYCLE);
            click(view == CalendarView.ANNUAL ? panel.getAnnualViewButton() : panel.getMonthlyViewButton());
            click(panel.getModeButton(PlanningMode.VACATION_PLANNER));
            click(panel.getModeButton(PlanningMode.WORK_SCHEDULE));
            layOut(738);
            List<Component> others = new ArrayList<>();
            onEdt(() -> collectOutside(panel, others));
            assertTrue(others.stream().anyMatch(JSpinner.class::isInstance)
                    && others.contains(panel.getNextMonthButton()) && others.contains(panel.getScheduleTypeComboBox())
                    && others.contains(panel.getLegendEntries().getFirst()));
            YearMonth before = cursor();
            Object weeks = onEdt(() -> panel.getRemoteWeeksSpinner().getValue());
            others.forEach(other -> wheel(other, 1));
            assertAll(
                    () -> assertEquals(before, cursor()),
                    () -> assertEquals(weeks, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())));
        }

        private void collectOutside(Container root, List<Component> found) {
            for (Component child : root.getComponents()) {
                if (child != monthly && child != annual) {
                    found.add(child);
                    if (child instanceof Container container) {
                        collectOutside(container, found);
                    }
                }
            }
        }

        @Test
        @DisplayName("Without rotation, with a modifier key, handled before, or outside the area: nothing")
        void ignoredEvents() throws IOException {
            open(NO_CYCLE);
            YearMonth before = cursor();
            wheel(monthly, 0);
            for (int modifier : new int[] {InputEvent.CTRL_DOWN_MASK, InputEvent.ALT_DOWN_MASK, InputEvent.SHIFT_DOWN_MASK,
                    InputEvent.META_DOWN_MASK, InputEvent.ALT_GRAPH_DOWN_MASK}) {
                now += 1_000;
                assertFalse(wheel(monthlyCell(3), 1, now, modifier).isConsumed());
            }
            onEdt(() -> {
                MouseWheelEvent consumed = event(new Point(5, 5));
                consumed.consume();
                monthly.dispatchEvent(consumed);
                monthly.dispatchEvent(event(new Point(5, -5)));
                monthly.setEnabled(false);
                monthly.dispatchEvent(event(new Point(5, 5)));
                monthly.setEnabled(true);
            });
            assertEquals(before, cursor());
            onEdt(() -> monthly.dispatchEvent(event(new Point(5, 5))));
            assertEquals(before.plusMonths(1), cursor(), "the same event without the impediment");
        }

        private MouseWheelEvent event(Point point) {
            return new MouseWheelEvent(monthly, MouseEvent.MOUSE_WHEEL, 1, 0, point.x, point.y, 0, false,
                    MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 1);
        }

        @Test
        @DisplayName("The wheel of the hidden view does nothing, and works once the view is shown")
        void hiddenView() throws IOException {
            open(NO_CYCLE);
            YearMonth before = cursor();
            wheel(annual.getScrollPane().getViewport(), 1);
            assertEquals(before, cursor());
            click(panel.getAnnualViewButton());
            layOut(738);
            wheel(monthlyCell(10), 1);
            assertAll(
                    () -> assertEquals(before, cursor()),
                    () -> assertEquals(before, onEdt(monthly::getVisibleMonth).getYearMonth()));
            wheel(annualCell(LocalDate.of(2027, 3, 3)), 1);
            assertAll(
                    () -> assertEquals(before.plusYears(1), cursor()),
                    () -> assertEquals(before.plusYears(1), onEdt(monthly::getVisibleMonth).getYearMonth(),
                            "the hidden view still follows"));
            click(panel.getMonthlyViewButton());
            wheel(monthlyCell(10), 1);
            assertEquals(before.plusYears(1).plusMonths(1), cursor());
        }
    }

    @Nested
    @DisplayName("Scrolling within the year")
    class Scrolling {

        @Test
        @DisplayName("At the top, in the middle and at the end the wheel changes the year and never scrolls")
        void yearNotScroll() throws IOException {
            openAnnual(CYCLE);
            layOut(523);
            JScrollBar bar = onEdt(() -> annual.getScrollPane().getVerticalScrollBar());
            int end = onEdt(() -> bar.getMaximum() - bar.getVisibleAmount());
            assertTrue(end > 40, "room to scroll");
            for (int position : new int[] {0, end / 2, end}) {
                for (int rotation : new int[] {1, -1}) {
                    onEdt(() -> bar.setValue(position));
                    Year before = onEdt(annual::getYear);
                    wheel(annualCell(before.atDay(180)), rotation);
                    layOut(523);
                    assertAll(
                            () -> assertEquals(before.plusYears(rotation), onEdt(annual::getYear)),
                            () -> assertEquals(position, onEdt(bar::getValue)));
                }
            }
        }

        @Test
        @DisplayName("The scroll bar, also with the wheel over it, and the keys still move within the same year")
        void scrollBar() throws IOException {
            openAnnual(CYCLE);
            layOut(523);
            JScrollBar bar = onEdt(() -> annual.getScrollPane().getVerticalScrollBar());
            onEdt(() -> bar.setValue(0));
            assertTrue(onEdt(bar::isVisible));
            wheel(bar, 1);
            assertTrue(onEdt(bar::getValue) > 0, "the scroll pane keeps its own wheel there");
            onEdt(() -> bar.setValue(bar.getMaximum()));
            CompactMonthPanel december = onEdt(annual::getMonthPanels).getLast();
            assertFalse(onEdt(() -> december.getVisibleRect().isEmpty()));
            onEdt(() -> annual.scrollToMonth(Month.JANUARY));
            assertEquals(0, onEdt(bar::getValue));
            for (int week = 0; week < 40; week++) {
                onEdt(() -> annual.moveDateFocus(7));
            }
            assertAll(
                    () -> assertTrue(onEdt(bar::getValue) > 0),
                    () -> assertEquals(Year.of(2027), onEdt(annual::getYear)),
                    () -> assertEquals(YearMonth.of(2027, 1), cursor()));
        }
    }

    @Nested
    @DisplayName("Small, large and fast movements")
    class Rate {

        private static final int INTERVAL = WheelNavigation.MINIMUM_INTERVAL_MILLIS;
        private static final int IDLE = WheelNavigation.IDLE_MILLIS;

        private final List<Integer> steps = new ArrayList<>();
        private final JPanel area = onEdt(() -> {
            JPanel created = new JPanel(null);
            created.setSize(100, 100);
            return created;
        });
        private final WheelNavigation navigation = onEdt(() -> WheelNavigation.install(area, area, steps::add));

        private void move(double rotation, long when) {
            wheel(area, rotation, when, 0);
        }

        @Test
        @DisplayName("Parts of a notch add up to one step, for ten tenths as well as for eight eighths")
        void fractions() {
            for (int part = 0; part < 10; part++) {
                assertEquals(List.of(), steps, "after " + part + " tenths");
                move(0.1, 1_000 + part * 20);
            }
            assertEquals(List.of(1), steps);
            for (int part = 0; part < 8; part++) {
                move(-0.125, 5_000 + part * 20);
            }
            assertEquals(List.of(1, -1), steps);
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(doubles = {1, 1.7, 3, 40, 1e9})
        @DisplayName("A movement is one step at most, and leaves nothing for the next one")
        void magnitude(double rotation) {
            move(rotation, 1_000);
            move(0.9, 1_000 + INTERVAL);
            assertEquals(List.of(1), steps);
        }

        @Test
        @DisplayName("A burst is held to one step per interval; what is left over is not made up for later")
        void burst() {
            for (int time = 0; time < 10 * INTERVAL; time += INTERVAL / 10) {
                move(1, 1_000 + time);
            }
            assertEquals(10, steps.size());
            move(0.5, 1_000 + 11 * INTERVAL);
            assertEquals(10, steps.size(), "no backlog");
        }

        @Test
        @DisplayName("Separate notches are a step each, also in a wheel that divides them")
        void consecutive() {
            move(1, 1_000);
            move(1, 1_000 + INTERVAL);
            assertEquals(List.of(1, 1), steps);
            steps.clear();
            // Three slow notches in eighths, without a pause: the parts within the interval count.
            for (int part = 0; part < 24; part++) {
                move(0.125, 5_000 + part * 40);
            }
            assertEquals(List.of(1, 1, 1), steps);
        }

        @Test
        @DisplayName("The other direction answers at once, without the part that was turned before")
        void reversal() {
            move(1, 1_000);
            move(-1, 1_010);
            assertEquals(List.of(1, -1), steps);
            move(0.9, 1_020);
            move(-0.9, 1_030);
            move(0.2, 1_040);
            assertEquals(List.of(1, -1), steps);
        }

        @Test
        @DisplayName("A part is forgotten after a pause, when the pointer leaves, and when the clock goes back")
        void forgotten() {
            move(0.6, 1_000);
            move(0.6, 1_000 + IDLE);
            assertEquals(List.of(), steps);
            onEdt(() -> area.dispatchEvent(new MouseEvent(area, MouseEvent.MOUSE_EXITED, 0, 0, 50, 50, 0, false)));
            move(0.4, 1_010 + IDLE);
            assertEquals(List.of(1), steps, "over a component of the area it goes on");
            steps.clear();
            move(0.6, 5_000);
            onEdt(() -> area.dispatchEvent(new MouseEvent(area, MouseEvent.MOUSE_EXITED, 0, 0, -1, 50, 0, false)));
            move(0.6, 5_010);
            assertEquals(List.of(), steps);
            onEdt(navigation::reset);
            move(0.6, 5_020);
            assertEquals(List.of(), steps);
            move(0.6, 10);
            assertEquals(List.of(), steps);
            move(1, 20);
            assertEquals(List.of(1), steps);
        }

        @Test
        @DisplayName("Leaving a date through the edge of the calendar, and changing the view, forget it too")
        void forgottenByTheCalendars() throws IOException {
            open(NO_CYCLE);
            YearMonth before = cursor();
            DayCell cell = monthlyCell(7);
            wheel(cell, 0.6, 1_000, 0);
            onEdt(() -> cell.dispatchEvent(new MouseEvent(cell, MouseEvent.MOUSE_EXITED, 0, 0, -50, 3, 0, false)));
            wheel(cell, 0.6, 1_010, 0);
            assertEquals(before, cursor());
            click(panel.getAnnualViewButton());
            layOut(738);
            wheel(annualCell(LocalDate.of(2027, 1, 4)), 0.6, 1_020, 0);
            click(panel.getMonthlyViewButton());
            wheel(cell, 0.6, 1_030, 0);
            click(panel.getAnnualViewButton());
            wheel(annualCell(LocalDate.of(2027, 1, 4)), 0.6, 1_040, 0);
            assertEquals(before, cursor());
        }
    }

    @Nested
    @DisplayName("What the wheel keeps")
    class Kept {

        @ParameterizedTest(name = "{0}, {1}")
        @CsvSource({"WEEKLY, MONTHLY", "WEEKLY, ANNUAL", "SINGLE_DAY_EVERY_FOUR_WEEKS, MONTHLY",
                "SINGLE_DAY_EVERY_FOUR_WEEKS, ANNUAL", "FULLY_REMOTE, MONTHLY", "FULLY_REMOTE, ANNUAL"})
        @DisplayName("Pending settings, invalid text and the active schedule, whatever type is chosen")
        void settings(ScheduleType pending, CalendarView view) throws IOException {
            open(SINGLE_DAY);
            WorkSchedule active = onEdt(panel::getActiveSchedule);
            choose(ScheduleType.WEEKLY);
            onEdt(() -> ((JSpinner.DefaultEditor) panel.getRemoteWeeksSpinner().getEditor()).getTextField().setText("x7"));
            choose(pending);
            click(view == CalendarView.ANNUAL ? panel.getAnnualViewButton() : panel.getMonthlyViewButton());
            layOut(738);
            String status = onEdt(panel::getStatusText);
            LocalDate week = onEdt(panel::getSelectedWeekStart);
            YearMonth before = cursor();
            wheel(view == CalendarView.ANNUAL ? annualCell(LocalDate.of(2027, 4, 4)) : monthlyCell(20), 1);
            assertAll(
                    () -> assertNotEquals(before, cursor()),
                    () -> assertEquals(active, onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(pending, onEdt(() -> panel.getScheduleTypeComboBox().getSelectedItem())),
                    () -> assertEquals("x7", onEdt(() -> ((JSpinner.DefaultEditor) panel.getRemoteWeeksSpinner().getEditor())
                            .getTextField().getText())),
                    () -> assertEquals(DayOfWeek.TUESDAY, onEdt(() -> panel.getOnSiteDayComboBox().getSelectedItem())),
                    () -> assertEquals(week, onEdt(panel::getSelectedWeekStart)),
                    () -> assertEquals(status, onEdt(panel::getStatusText)),
                    () -> assertEquals(0, executor.pendingCount()),
                    () -> assertEquals(SINGLE_DAY, config()));
        }

        @Test
        @DisplayName("The selected week goes out of sight and comes back; the hover goes; a click takes the new date")
        void selection() throws IOException {
            openAnnual(NO_CYCLE);
            press(annualCell(LocalDate.of(2027, 12, 30)));
            LocalDate december26 = LocalDate.of(2027, 12, 26);
            CompactDayCell march = annualCell(LocalDate.of(2027, 3, 10));
            onEdt(() -> march.dispatchEvent(new MouseEvent(march, MouseEvent.MOUSE_ENTERED, 0, 0, 3, 3, 0, false)));
            assertEquals(7, highlighted(CompactDayCell.Highlight::hovered).size());
            wheel(march, 1);
            assertAll(
                    () -> assertEquals(december26, onEdt(panel::getSelectedWeekStart)),
                    () -> assertEquals(List.of(LocalDate.of(2028, 1, 1)),
                            highlighted(CompactDayCell.Highlight::inSelectedWeek)),
                    () -> assertEquals(List.of(), highlighted(CompactDayCell.Highlight::hovered)));
            wheel(march, 1);
            assertEquals(List.of(), highlighted(CompactDayCell.Highlight::inSelectedWeek));
            wheel(march, -1);
            wheel(march, -1);
            assertEquals(december26.datesUntil(LocalDate.of(2028, 1, 1)).toList(),
                    highlighted(CompactDayCell.Highlight::inSelectedWeek));

            click(panel.getMonthlyViewButton());
            layOut(738);
            DayCell cell = monthlyCell(15);
            onEdt(() -> cell.dispatchEvent(new MouseEvent(cell, MouseEvent.MOUSE_ENTERED, 0, 0, 3, 3, 0, false)));
            assertEquals(LocalDate.of(2027, 1, 10), onEdt(monthly::getHoveredWeekStart));
            wheel(cell, 1);
            assertAll(
                    () -> assertNull(onEdt(monthly::getHoveredWeekStart)),
                    () -> assertEquals(december26, onEdt(panel::getSelectedWeekStart)));
            press(cell);
            assertEquals(LocalDate.of(2027, 2, 14), onEdt(panel::getSelectedWeekStart));
        }

        private List<LocalDate> highlighted(Predicate<CompactDayCell.Highlight> shown) {
            return onEdt(() -> annual.getMonthPanels().stream().flatMap(month -> month.getCells().stream())
                    .filter(cell -> shown.test(cell.getHighlight())).map(CompactDayCell::getDate).toList());
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("The planner's start, plan and holidays, with a cycle, without one and with 100% remote")
        void planner(CalendarView view) throws IOException {
            for (String schedule : List.of(CYCLE, NO_CYCLE, REMOTE)) {
                open(schedule + PLANNER);
                click(panel.getModeButton(PlanningMode.VACATION_PLANNER));
                click(view == CalendarView.ANNUAL ? panel.getAnnualViewButton() : panel.getMonthlyViewButton());
                layOut(738);
                press(view == CalendarView.ANNUAL ? annualCell(LocalDate.of(2027, 1, 18)) : monthlyCell(22));
                PlannerState state = panel.getPlanner().getState();
                LocalDate start = onEdt(state::getDraftStart);
                assertEquals(LocalDate.of(2027, 1, 18), start);
                List<Object> before = onEdt(() -> List.of(state.getDraftRequest(), state.getSaved(), state.getHolidays()));
                Component target = view == CalendarView.ANNUAL ? annualCell(LocalDate.of(2027, 6, 9)) : monthlyCell(24);
                wheel(target, 1);
                wheel(target, 1);
                wheel(target, -1);
                assertAll(
                        () -> assertEquals(view == CalendarView.ANNUAL ? YearMonth.of(2028, 1) : YearMonth.of(2027, 2), cursor()),
                        () -> assertEquals(before, onEdt(() -> List.of(state.getDraftRequest(), state.getSaved(),
                                state.getHolidays()))),
                        () -> assertEquals(new VacationRequest(LocalDate.of(2027, 1, 11), 10),
                                onEdt(state::getSaved).orElseThrow()),
                        () -> assertTrue(onEdt(() -> panel.getModeButton(PlanningMode.VACATION_PLANNER).isSelected())),
                        () -> assertEquals(schedule.equals(REMOTE),
                                !onEdt(() -> panel.getModeButton(PlanningMode.WORK_SCHEDULE).isEnabled())),
                        () -> assertEquals(schedule + PLANNER, config()));
            }
        }

        @Test
        @DisplayName("During a save the wheel works as the arrows; exports take the period shown and the active schedule")
        void savesAndExports() throws IOException {
            open(CYCLE);
            WorkSchedule active = onEdt(panel::getActiveSchedule);
            press(monthlyCell(8));
            CalendarExportRequest captured = onEdt(panel::exportRequest).orElseThrow();
            click(panel.getGenerateButton());
            wheel(monthlyCell(8), 1);
            assertAll(
                    () -> assertEquals(CalendarExportRequest.forMonth(YearMonth.of(2027, 1), active, Horizons.asOf(CLOCK)), captured),
                    () -> assertEquals(CalendarExportRequest.forMonth(YearMonth.of(2027, 2), active, Horizons.asOf(CLOCK)),
                            onEdt(panel::exportRequest).orElseThrow()));
            finish();
            WorkSchedule applied = new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1);
            assertAll(
                    () -> assertEquals(applied, onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(YearMonth.of(2027, 2), cursor()));
            click(panel.getAnnualViewButton());
            layOut(738);
            wheel(annualCell(LocalDate.of(2027, 2, 2)), 1);
            assertEquals(CalendarExportRequest.forYear(Year.of(2028), applied, Horizons.asOf(CLOCK)), onEdt(panel::exportRequest).orElseThrow());
        }

        @Test
        @DisplayName("After Generate, and after changes of view, language and theme, a notch is still one step")
        void noDuplicates() throws IOException {
            open(NO_CYCLE);
            press(monthlyCell(8));
            generate();
            for (int round = 0; round < 3; round++) {
                click(panel.getAnnualViewButton());
                ApplicationLanguage language = ApplicationLanguage.values()[round % 2];
                onEdt(() -> panel.applyLanguage(Messages.of(language)));
                FlatLafExtension.changeTheme(round % 2 == 0 ? ApplicationTheme.DARK : ApplicationTheme.LIGHT, panel,
                        panel::refreshTheme);
                layOut(523);
                YearMonth before = cursor();
                int scrolled = onEdt(() -> annual.getScrollPane().getVerticalScrollBar().getValue());
                wheel(annualCell(before.atDay(1)), 1);
                assertAll(
                        () -> assertEquals(before.plusYears(1), cursor()),
                        () -> assertEquals(scrolled, onEdt(() -> annual.getScrollPane().getVerticalScrollBar().getValue())));
                click(panel.getMonthlyViewButton());
                layOut(738);
                wheel(monthlyCell(10), 1);
                assertEquals(before.plusYears(1).plusMonths(1), cursor());
            }
        }

        @Test
        @DisplayName("The arrows, Today, the month names and the keys work after the wheel")
        void otherNavigation() throws IOException {
            openAnnual(NO_CYCLE);
            wheel(annualCell(LocalDate.of(2027, 5, 5)), 1);
            JComponent grid = onEdt(annual::getMonthGrid);
            assertEquals(LocalDate.of(2028, 1, 1), onEdt(annual::getFocusedDate), "as with the arrows");
            onEdt(() -> grid.getActionMap().get(grid.getInputMap(JComponent.WHEN_FOCUSED)
                    .get(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0))).actionPerformed(new ActionEvent(grid, 0, "")));
            assertEquals(DECEMBER_27.plusDays(364), onEdt(panel::getSelectedWeekStart));
            click(panel.getPreviousMonthButton());
            assertEquals(YearMonth.of(2027, 1), cursor());
            wheel(annualCell(LocalDate.of(2027, 5, 5)), 1);
            click(onEdt(() -> annual.getMonthPanels().get(8).getHeadingButton()));
            assertEquals(YearMonth.of(2028, 9), cursor());
            wheel(monthlyCell(3), 1);
            click(panel.getTodayButton());
            assertEquals(YearMonth.of(2027, 1), cursor());
        }
    }

    private static void invalidateTree(Component component) {
        component.invalidate();
        if (component instanceof Container container) {
            Stream.of(container.getComponents()).forEach(WheelNavigationTest::invalidateTree);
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
