package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import com.formdev.flatlaf.util.UIScale;
import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.ui.VacationSummaryPanel.Metric;

import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The main window at normal, minimum and smaller sizes, in both languages and themes and at 100% to
 * 200% scaling (RF-24): real component trees laid out in a content area, never at the size they ask
 * for.
 */
@ExtendWith(FlatLafExtension.class)
class AdaptiveLayoutTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
    /** What the title bar and the menu bar leave of a window, roughly and generously. */
    private static final int BARS = 62;
    private static final String PLAN = "holiday.2026-12-25=Navidad\ncompanyDayOff.2026-12-24=Puente\n"
            + "vacation.start=2026-12-14\nvacation.days=12\n";
    private static final String WEEKLY = "schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
            + "referenceWeekStart=2026-12-27\n" + PLAN;
    private static final String REMOTE = "schemaVersion=3\nscheduleType=FULLY_REMOTE\n" + PLAN;

    @TempDir
    Path folder;

    private final String previousScale = LayoutChecks.currentScale();
    private MainPanel panel;
    private FittingScrollPane window;

    @AfterEach
    void restoreScale() {
        LayoutChecks.restoreScale(previousScale);
    }

    private void open(String configuration, ApplicationLanguage language) {
        Path file = folder.resolve("config-" + System.nanoTime() + ".properties");
        try {
            Files.writeString(file, configuration);
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
        ApplicationConfigStore store = new ApplicationConfigStore(file);
        panel = onEdt(() -> new MainPanel(CLOCK, store, store.load(), Runnable::run, Messages.of(language)));
        window = onEdt(() -> new FittingScrollPane(panel));
    }

    private void show(int width, int height) {
        onEdt(() -> LayoutChecks.show(window, new Dimension(width, height)));
    }

    private static Dimension content(Dimension windowSize) {
        return new Dimension(windowSize.width, windowSize.height - UIScale.scale(BARS));
    }

    private void choose(PlanningMode mode, CalendarView view) {
        onEdt(() -> {
            panel.getModeButton(mode).doClick(0);
            (view == CalendarView.ANNUAL ? panel.getAnnualViewButton() : panel.getMonthlyViewButton()).doClick(0);
        });
    }

    static Stream<Arguments> looks() {
        List<Arguments> looks = new ArrayList<>();
        for (int percent : new int[] {100, 150, 200}) {
            for (ApplicationTheme theme : ApplicationTheme.values()) {
                for (ApplicationLanguage language : ApplicationLanguage.values()) {
                    looks.add(Arguments.of(percent, theme, language));
                }
            }
        }
        return looks.stream();
    }

    // ---- Any size --------------------------------------------------------------------------

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("Every mode, view and schedule type at normal, minimum and smaller sizes: whole controls that can all be reached")
    void usableAtAnySize(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        LayoutChecks.install(theme, percent);
        for (String configuration : List.of(WEEKLY, REMOTE)) {
            open(configuration, language);
            List<ScheduleType> types = configuration.equals(WEEKLY)
                    ? List.of(ScheduleType.WEEKLY, ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS, ScheduleType.FULLY_REMOTE)
                    : List.of(ScheduleType.FULLY_REMOTE);
            for (ScheduleType type : types) {
                onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(type));
                for (PlanningMode mode : configuration.equals(WEEKLY) ? PlanningMode.values()
                        : new PlanningMode[] {PlanningMode.VACATION_PLANNER}) {
                    for (CalendarView view : CalendarView.values()) {
                        choose(mode, view);
                        for (Dimension size : List.of(content(MainFrame.initialSize()),
                                content(UIScale.scale(new Dimension(800, 600))), new Dimension(1024, 488),
                                new Dimension(640, 420), new Dimension(1900, 1000))) {
                            show(size.width, size.height);
                            assertUsable(view);
                        }
                    }
                }
            }
        }
    }

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("Planning from today on (RF-25): vacations in progress, completed and expired, and references that are over, fit too")
    void statesOfThePresent(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        LayoutChecks.install(theme, percent);
        String past = WEEKLY.replace("2026-12-27", "2026-11-15");
        for (String configuration : List.of(past.replace("2026-12-14", "2026-11-26"), past.replace("2026-12-14", "2026-11-02"),
                past)) {
            open(configuration, language);
            choose(PlanningMode.VACATION_PLANNER, CalendarView.MONTHLY);
            assertUsableAtTheUsualSizes();
            // Another count makes it a simulation, whose start is over in the first two.
            onEdt(() -> panel.getPlanner().getDaysSpinner().setValue(11));
            assertUsableAtTheUsualSizes();
        }
        choose(PlanningMode.WORK_SCHEDULE, CalendarView.MONTHLY);
        onEdt(() -> panel.getRemoteWeeksSpinner().setValue(2));
        assertEquals(Messages.of(language).text("schedule.problem.WEEK_PAST"), onEdt(panel::getStatusText));
        assertUsableAtTheUsualSizes();
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS));
        assertUsableAtTheUsualSizes();
    }

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("The statistics of the work schedule (RF-26) are whole with values, without days and without a cycle, beside or below")
    void statistics(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        LayoutChecks.install(theme, percent);
        for (String configuration : List.of(WEEKLY, WEEKLY.replace("2026-12-27", "2027-12-05"), WEEKLY.replace("2026-12-27", ""))) {
            open(configuration, language);
            onEdt(() -> panel.getNextMonthButton().doClick(0));
            for (CalendarView view : CalendarView.values()) {
                choose(PlanningMode.WORK_SCHEDULE, view);
                for (Dimension size : List.of(content(MainFrame.initialSize()), content(UIScale.scale(new Dimension(800, 600))),
                        new Dimension(1024, 488), new Dimension(640, 420), UIScale.scale(new Dimension(560, 900)))) {
                    show(size.width, size.height);
                    assertUsable(view);
                    onEdt(() -> {
                        WorkScheduleStatisticsPanel shown = panel.getStatisticsPanel();
                        assertTrue(shown.isVisible());
                        JScrollPane pane = shown.getScrollPane();
                        assertTrue(pane.getViewport().getWidth() >= pane.getViewport().getView().getPreferredSize().width,
                                () -> "nothing is under the scroll bar at " + size);
                        // Below the calendar it takes the height it needs, and the window scrolls to it.
                        assertTrue(LayoutChecks.in(window, shown).x > 0 || !pane.getVerticalScrollBar().isVisible(),
                                () -> "whole below the calendar at " + size);
                    });
                }
            }
        }
    }

    private void assertUsableAtTheUsualSizes() {
        for (Dimension size : List.of(content(MainFrame.initialSize()), content(UIScale.scale(new Dimension(800, 600))),
                new Dimension(1024, 488))) {
            show(size.width, size.height);
            assertUsable(CalendarView.MONTHLY);
            onEdt(() -> {
                JScrollPane summary = panel.getPlanner().getSummary().getScrollPane();
                int width = summary.getViewport().getWidth();
                for (Metric metric : panel.getPlanner().getSummary().isVisible() ? Metric.values() : new Metric[0]) {
                    JLabel value = panel.getPlanner().getSummary().getValueLabel(metric);
                    assertTrue(value.getText().isEmpty() || value.getWidth() >= value.getPreferredSize().width
                            && SwingUtilities.convertPoint(value, value.getWidth(), 0, summary.getViewport()).x <= width,
                            () -> metric + " is under the scroll bar of the summary at " + size + ", " + width);
                }
            });
        }
    }

    private void assertUsable(CalendarView view) {
        onEdt(() -> {
            LayoutChecks.assertWhole(window);
            if (view == CalendarView.MONTHLY) {
                assertDates();
            } else {
                assertTrue(panel.getAnnualCalendarPanel().getScrollPane().getViewport().getHeight()
                        >= panel.getAnnualCalendarPanel().getMonthPanels().getFirst().getHeight(), "a whole month is shown");
            }
        });
    }

    /** Six whole weeks, whose dates all show their number, and nothing cut. */
    private void assertDates() {
        List<DayCell> cells = panel.getCalendarPanel().getCells();
        assertEquals(42, cells.size());
        assertEquals(6, cells.stream().map(Component::getY).distinct().count());
        assertEquals(7, cells.stream().map(Component::getX).distinct().count());
        assertTrue(new Rectangle(cells.getLast().getParent().getSize()).contains(cells.getLast().getBounds()),
                "the last week is whole");
        for (DayCell cell : cells) {
            Rectangle inside = new Rectangle(cell.getSize());
            for (Component text : cell.getComponents()) {
                if (text.getWidth() > 0 && text instanceof JLabel label && !label.getPreferredSize().equals(new Dimension())) {
                    assertTrue(inside.contains(text.getBounds()), () -> label.getText() + " in " + cell.getDate());
                    if (!label.getText().isBlank()) {
                        assertTrue(text.getWidth() >= label.getPreferredSize().width, () -> label.getText() + " is cut");
                    }
                }
            }
            JLabel day = (JLabel) cell.getComponent(0);
            assertTrue(day.getWidth() > 0 && day.getHeight() >= day.getPreferredSize().height, "the number is whole");
        }
    }

    private int bottom(Component component) {
        Rectangle bounds = LayoutChecks.in(window, component);
        return bounds.y + bounds.height;
    }

    private int centerY(Component component) {
        return (int) LayoutChecks.in(window, component).getCenterY();
    }

    private int centerX(Component component) {
        return (int) LayoutChecks.in(window, component).getCenterX();
    }

    // ---- The sizes the window is meant for -------------------------------------------------

    @ParameterizedTest
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("At the initial size the settings and the toolbar are on one row each, and nothing scrolls")
    void initialSize(ApplicationLanguage language) {
        open(WEEKLY, language);
        Dimension size = content(onEdt(MainFrame::initialSize));
        for (PlanningMode mode : PlanningMode.values()) {
            choose(mode, CalendarView.MONTHLY);
            show(size.width, size.height);
            onEdt(() -> assertAll(
                    () -> assertFalse(window.isScrolling()),
                    () -> assertEquals(centerY(panel.getModeButton(mode)), centerY(panel.getMonthTitleLabel()), 1),
                    () -> assertEquals(centerY(panel.getModeButton(mode)), centerY(panel.getTodayButton()), 1),
                    () -> assertEquals(size.width / 2, centerX(panel.getMonthTitleLabel()), 2, "the period is centered")));
        }
        for (PlanningMode mode : PlanningMode.values()) {
            choose(mode, CalendarView.ANNUAL);
            show(size.width, size.height);
            onEdt(() -> assertFalse(panel.getAnnualCalendarPanel().getScrollPane().getVerticalScrollBar().isVisible(),
                    () -> mode + ": the whole year is shown, in " + panel.getAnnualCalendarPanel().getSize()));
        }
        choose(PlanningMode.WORK_SCHEDULE, CalendarView.MONTHLY);
        show(size.width, size.height);
        onEdt(() -> assertEquals(bottom(panel.getScheduleTypeComboBox()), bottom(panel.getGenerateButton()), 1));
    }

    @ParameterizedTest
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("At the minimum size nothing scrolls: the week goes beside the actions, and the toolbar to two rows")
    void minimumSize(ApplicationLanguage language) {
        open(WEEKLY, language);
        Dimension size = content(UIScale.scale(new Dimension(800, 600 + 25)));
        show(size.width, size.height);
        onEdt(() -> assertAll(
                () -> assertFalse(window.isScrolling()),
                () -> assertEquals(bottom(panel.getRemoteWeeksSpinner()), bottom(panel.getOnSiteWeeksSpinner()),
                        "the counts are together"),
                () -> assertTrue(bottom(panel.getSelectedWeekLabel()) > bottom(panel.getRemoteWeeksSpinner())),
                () -> assertEquals(centerY(panel.getSelectedWeekLabel()), centerY(panel.getGenerateButton()), 2),
                () -> assertEquals(centerY(panel.getResetButton()), centerY(panel.getGenerateButton())),
                () -> assertEquals(centerY(panel.getMonthTitleLabel()), centerY(panel.getTodayButton()), 1),
                () -> assertTrue(centerY(panel.getModeButton(PlanningMode.WORK_SCHEDULE)) < centerY(panel.getTodayButton()))));
        choose(PlanningMode.VACATION_PLANNER, CalendarView.MONTHLY);
        show(size.width, size.height);
        onEdt(() -> assertFalse(window.isScrolling()));
    }

    @Test
    @DisplayName("Changing weeks, summaries and periods moves no control")
    void noJitter() {
        for (int width : new int[] {1100, 1000, 900, 800}) {
            for (ApplicationLanguage language : ApplicationLanguage.values()) {
                open(WEEKLY, language);
                show(width, 740);
                List<Rectangle> before = onEdt(this::places);
                onEdt(() -> panel.getCalendarPanel().selectFocusedWeek());
                for (int step = 0; step < 13; step++) {
                    onEdt(() -> panel.getNextMonthButton().doClick(0));
                    show(width, 740);
                    assertEquals(before, onEdt(this::places), width + " " + language);
                }
                open(WEEKLY.replace("Weeks=3", "Weeks=52").replace("Weeks=1", "Weeks=52"), language);
                show(width, 740);
                assertEquals(before, onEdt(this::places), "with the longest summary");
            }
        }
    }

    private List<Rectangle> places() {
        return Stream.of(panel.getScheduleTypeComboBox(), panel.getOnSiteWeeksSpinner(), panel.getGenerateButton(),
                panel.getResetButton(), panel.getPreviousMonthButton(), panel.getNextMonthButton(), panel.getTodayButton(),
                panel.getAnnualViewButton()).map(control -> LayoutChecks.in(window, control)).toList();
    }

    @Test
    @DisplayName("Growing and shrinking the window, and switching language and theme, end in the layout of a new one")
    void resizing() {
        open(WEEKLY, ApplicationLanguage.ENGLISH);
        for (int width : new int[] {1100, 640, 820, 1400, 700, 1100}) {
            show(width, 600);
        }
        onEdt(() -> panel.applyLanguage(Messages.of(ApplicationLanguage.SPANISH)));
        show(820, 500);
        List<Rectangle> reached = onEdt(() -> LayoutChecks.bounds(window, new ArrayList<>()));
        open(WEEKLY, ApplicationLanguage.SPANISH);
        show(820, 500);
        assertEquals(onEdt(() -> LayoutChecks.bounds(window, new ArrayList<>())), reached);
    }

    @Test
    @DisplayName("With 200% scaling on a small screen the content scrolls to any control that gets the focus, and to any week")
    void scrolling() {
        LayoutChecks.install(ApplicationTheme.LIGHT, 200);
        open(WEEKLY, ApplicationLanguage.SPANISH);
        show(1024, 488);
        onEdt(() -> {
            assertTrue(window.isScrolling());
            for (JComponent control : List.of(panel.getTodayButton(), panel.getScheduleTypeComboBox(), panel.getNextMonthButton())) {
                window.scrollTo(control);
                assertInView(control);
            }
            CalendarPanel calendar = panel.getCalendarPanel();
            calendar.moveFocus(-6);
            assertInView(calendar.getCells().getFirst());
            calendar.moveFocus(6);
            assertInView(calendar.getCells().get(35));
        });
    }

    @ParameterizedTest
    @EnumSource(PlanningMode.class)
    @DisplayName("In Annual on a small screen at 200%, each date the arrow keys reach is in view through both scroll panes")
    void annualDatesInView(PlanningMode mode) {
        LayoutChecks.install(ApplicationTheme.LIGHT, 200);
        open(WEEKLY, ApplicationLanguage.SPANISH);
        choose(mode, CalendarView.ANNUAL);
        for (Dimension size : List.of(new Dimension(1024, 488), new Dimension(640, 420))) {
            show(size.width, size.height);
            onEdt(() -> {
                AnnualCalendarPanel annual = panel.getAnnualCalendarPanel();
                assertTrue(window.isScrolling() && annual.getScrollPane().getVerticalScrollBar().isVisible());
                window.getViewport().setViewPosition(new java.awt.Point());
                annual.getScrollPane().getViewport().setViewPosition(new java.awt.Point());
                String year = panel.getMonthText();
                LocalDate selected = panel.getCalendarPanel().getSelectedWeekStart();
                for (int days : new int[] {-300, -7, -1, 1, 7, 100, 200, 30, 7, -200, -100, 45}) {
                    LocalDate before = annual.getFocusedDate();
                    annual.moveDateFocus(days);
                    if (!annual.getFocusedDate().equals(before)) {
                        LayoutChecks.assertInView(cellOf(annual, annual.getFocusedDate()));
                    }
                }
                assertEquals(year, panel.getMonthText(), "the year stays");
                assertEquals(selected, panel.getCalendarPanel().getSelectedWeekStart(), "nothing is selected");
            });
        }
    }

    @ParameterizedTest
    @EnumSource(CalendarView.class)
    @DisplayName("Tab into a calendar on a small screen shows the date or the week the keys act on, and a click moves nothing")
    void focusOnCalendar(CalendarView view) {
        LayoutChecks.install(ApplicationTheme.LIGHT, 200);
        for (PlanningMode mode : PlanningMode.values()) {
            open(WEEKLY, ApplicationLanguage.SPANISH);
            choose(mode, view);
            show(1024, 488);
            onEdt(() -> {
                AnnualCalendarPanel annual = panel.getAnnualCalendarPanel();
                LocalDate focused = mode == PlanningMode.VACATION_PLANNER ? panel.getCalendarPanel().getFocusedDate()
                        : panel.getCalendarPanel().getFocusedWeekStart();
                Component cell = view == CalendarView.ANNUAL ? cellOf(annual, annual.getFocusedDate())
                        : panel.getCalendarPanel().getCells().stream().filter(shown -> shown.getDate().equals(focused)).findFirst()
                        .orElseThrow();
                JComponent grid = view == CalendarView.ANNUAL ? annual.getMonthGrid() : (JComponent) cell.getParent();
                assertFalse(LayoutChecks.isInView(cell));
                java.awt.Point before = window.getViewport().getViewPosition();
                gainFocus(grid, java.awt.event.FocusEvent.Cause.MOUSE_EVENT);
                assertEquals(before, window.getViewport().getViewPosition());
                gainFocus(grid, java.awt.event.FocusEvent.Cause.TRAVERSAL_FORWARD);
                LayoutChecks.assertInView(cell);
            });
        }
    }

    private static void gainFocus(JComponent component, java.awt.event.FocusEvent.Cause cause) {
        java.awt.event.FocusEvent event = new java.awt.event.FocusEvent(component, java.awt.event.FocusEvent.FOCUS_GAINED,
                false, null, cause);
        for (java.awt.event.FocusListener listener : component.getFocusListeners()) {
            listener.focusGained(event);
        }
    }

    private static CompactDayCell cellOf(AnnualCalendarPanel annual, LocalDate date) {
        return annual.getMonthPanels().get(date.getMonthValue() - 1).getCells().stream()
                .filter(cell -> date.equals(cell.getDate())).findFirst().orElseThrow();
    }

    private void assertInView(Component component) {
        Rectangle shown = SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), window.getViewport());
        Dimension extent = window.getViewport().getExtentSize();
        assertTrue(shown.y >= 0 && shown.y + shown.height <= extent.height, () -> shown + " in " + extent);
    }

    @Test
    @DisplayName("Without room for names, every working date shows a letter; the tooltip and accessible name stay whole")
    void compactDates() {
        open(WEEKLY, ApplicationLanguage.SPANISH);
        show(800, 540);
        onEdt(() -> {
            for (DayCell cell : panel.getCalendarPanel().getCells()) {
                LocalDate date = cell.getDate();
                if (cell.getWorkMode() != null) {
                    assertTrue(cell.getMarkLabel().getWidth() > 0, () -> "a letter on " + date);
                    assertTrue(List.of("R", "P").contains(cell.getMarkLabel().getText()));
                    assertTrue(cell.getToolTipText().contains(cell.getMarkLabel().getText().equals("R") ? "emot" : "resencial"),
                            cell.getToolTipText());
                    assertNotNull(cell.getAccessibleContext().getAccessibleName());
                }
            }
        });
        show(1100, 740);
        onEdt(() -> assertTrue(panel.getCalendarPanel().getCells().stream().allMatch(cell -> cell.getMarkLabel().getWidth() == 0),
                "names again with room for them"));
    }

    @ParameterizedTest
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("At every width, in both modes, a holiday that is a company day off too keeps its number, letter and both marks")
    void bothMarks(ApplicationLanguage language) {
        open(WEEKLY + "companyDayOff.2026-12-25=Puente\n", language);
        for (PlanningMode mode : PlanningMode.values()) {
            choose(mode, CalendarView.MONTHLY);
            for (int width = 500; width <= 1200; width += 20) {
                for (int height : new int[] {480, 760}) {
                    show(width, height);
                    onEdt(() -> {
                        for (DayCell cell : panel.getCalendarPanel().getCells()) {
                            List<JLabel> parts = DayCellLayoutTest.assertParts(cell);
                            assertTrue(cell.getWidth() >= cell.getMinimumSize().width, () -> "squeezed: " + cell.getSize());
                            assertEquals(cell.getWorkMode() != null, parts.contains(cell.getModeLabel())
                                    != parts.contains(cell.getMarkLabel()), () -> cell.getDate() + " in " + cell.getSize());
                        }
                    });
                }
            }
        }
    }

    @ParameterizedTest
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("At every width in between, a step before and after each change of rows too, all is whole after one layout")
    void breakpoints(ApplicationLanguage language) {
        open(WEEKLY, language);
        for (PlanningMode mode : PlanningMode.values()) {
            choose(mode, CalendarView.MONTHLY);
            for (int width = 560; width <= 1200; width += 9) {
                show(width, 600);
                onEdt(() -> LayoutChecks.assertWhole(window));
            }
        }
    }

    @ParameterizedTest
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("The legend leaves no entry alone on a row while another division fits")
    void legend(ApplicationLanguage language) {
        open(WEEKLY, language);
        for (int width = 460; width <= 1200; width += 10) {
            show(width, 700);
            int current = width;
            onEdt(() -> {
                Map<Integer, Long> rows = panel.getLegendEntries().stream().filter(Component::isVisible)
                        .collect(Collectors.groupingBy(this::centerY, Collectors.counting()));
                assertTrue(rows.size() == 1 || rows.values().stream().allMatch(count -> count > 1), current + ": " + rows);
            });
        }
    }

    @Test
    @DisplayName("Invalid text, a long message and a simulation stay as they are while the window and its texts change")
    void stateIsKept() {
        open(WEEKLY, ApplicationLanguage.ENGLISH);
        choose(PlanningMode.VACATION_PLANNER, CalendarView.MONTHLY);
        JFormattedTextField days = ((JSpinner.DefaultEditor) panel.getPlanner().getDaysSpinner().getEditor()).getTextField();
        onEdt(() -> days.setText("abc"));
        for (ApplicationLanguage language : List.of(ApplicationLanguage.SPANISH, ApplicationLanguage.ENGLISH,
                ApplicationLanguage.SPANISH)) {
            onEdt(() -> panel.applyLanguage(Messages.of(language)));
            for (ApplicationTheme theme : ApplicationTheme.values()) {
                FlatLafExtension.changeTheme(theme, window, panel::refreshTheme);
                for (int width : new int[] {1100, 620, 800}) {
                    show(width, 500);
                    onEdt(() -> {
                        LayoutChecks.assertWhole(window);
                        assertEquals("abc", days.getText());
                        assertTrue(panel.getModeButton(PlanningMode.VACATION_PLANNER).isSelected());
                    });
                }
            }
        }
    }

    @Test
    @DisplayName("RF-20: over a calendar the wheel changes the period and never scrolls the window; over the rest it scrolls")
    void wheel() {
        LayoutChecks.install(ApplicationTheme.LIGHT, 200);
        open(WEEKLY, ApplicationLanguage.ENGLISH);
        show(1024, 488);
        onEdt(() -> {
            String month = panel.getMonthText();
            turnWheel(panel.getCalendarPanel().getCells().getFirst());
            assertFalse(month.equals(panel.getMonthText()), "the next month");
            assertEquals(0, window.getVerticalScrollBar().getValue());
            month = panel.getMonthText();
            turnWheel(panel.getGenerateButton());
            assertEquals(month, panel.getMonthText());
            assertTrue(window.getVerticalScrollBar().getValue() > 0, "scrolled");
        });
    }

    /** Gives a notch to the closest ancestor that listens to the wheel, as AWT does. */
    private static void turnWheel(Component target) {
        Component receiver = target;
        while (receiver.getMouseWheelListeners().length == 0) {
            receiver = receiver.getParent();
        }
        receiver.dispatchEvent(new MouseWheelEvent(receiver, MouseEvent.MOUSE_WHEEL, 5_000, 0, 1, 1, 0, 0, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 1, 1));
    }

    // ---- Placement on the screen -----------------------------------------------------------

    @Test
    @DisplayName("A window fits in the usable area of its screen, wherever that area begins")
    void placement() {
        Rectangle second = new Rectangle(-1366, 27, 1366, 701);
        assertAll(
                () -> assertEquals(new Rectangle(-1366, 27, 1366, 701),
                        WindowPlacement.within(new Rectangle(-2000, -500, 2200, 1600), second)),
                () -> assertEquals(new Rectangle(-1100, 28, 1100, 700),
                        WindowPlacement.within(new Rectangle(-900, 400, 1100, 700), second)),
                () -> assertEquals(new Rectangle(-1200, 50, 800, 600),
                        WindowPlacement.within(new Rectangle(-1200, 50, 800, 600), second), "not moved without need"),
                () -> assertEquals(new Dimension(1100, 701), WindowPlacement.limit(new Dimension(1100, 800), second)),
                () -> assertEquals(new Dimension(1100, 800), WindowPlacement.limit(new Dimension(1100, 800), null)));
    }
}
