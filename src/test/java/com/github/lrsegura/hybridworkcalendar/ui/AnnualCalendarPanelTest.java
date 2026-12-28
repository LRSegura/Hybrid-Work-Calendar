package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import javax.swing.AbstractButton;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatLineBorder;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon.DayPhase;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * The annual overview on its own: the placement of every date of a year, its work modes compared
 * with the domain and with the monthly calendar, today, the month headings, the layout and the
 * theme. It runs headless, without a window.
 */
@ExtendWith(FlatLafExtension.class)
class AnnualCalendarPanelTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);
    /** Before every year these tests show, so that no date is past. */
    private static final LocalDate EARLIER = LocalDate.of(2020, 1, 1);
    private static final LocalDate WEEK_OF_NOVEMBER_29 = LocalDate.of(2026, 11, 29);
    private static final WorkSchedule WEDNESDAY_EVERY_FOUR_WEEKS =
            WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_NOVEMBER_29, DayOfWeek.WEDNESDAY);

    private AnnualCalendarPanel panel;

    @BeforeEach
    void createPanel() {
        panel = onEdt(AnnualCalendarPanel::new);
    }

    @Nested
    @DisplayName("Dates of the year")
    class Dates {

        @Test
        @DisplayName("Twelve months, January to December, each a 6x7 grid with English names and Su to Sa headings")
        void twelveMonthsInOrder() {
            show(2027, null);
            onEdt(() -> {
                List<CompactMonthPanel> months = panel.getMonthPanels();
                assertEquals(12, months.size());
                for (int index = 0; index < months.size(); index++) {
                    CompactMonthPanel month = months.get(index);
                    Month expected = Month.of(index + 1);
                    assertEquals(YearMonth.of(2027, expected), month.getCalendarMonth().getYearMonth());
                    assertEquals(expected.getDisplayName(TextStyle.FULL, Locale.ENGLISH), month.getHeadingButton().getText());
                    assertEquals(CalendarMonth.CELL_COUNT, month.getCells().size());
                    assertEquals(List.of("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa"),
                            month.getDayNameLabels().stream().map(JLabel::getText).toList());
                }
            });
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(ints = {2024, 2026, 2027, 2028, 2100})
        @DisplayName("Every date of the year appears exactly once, in its month and in its weekday column")
        void everyDateOnce(int year) {
            show(year, null);
            onEdt(() -> {
                List<LocalDate> shown = new ArrayList<>();
                for (CompactMonthPanel month : panel.getMonthPanels()) {
                    List<CompactDayCell> cells = month.getCells();
                    for (int index = 0; index < cells.size(); index++) {
                        CompactDayCell cell = cells.get(index);
                        if (cell.isPlaceholder()) {
                            continue;
                        }
                        LocalDate date = cell.getDate();
                        shown.add(date);
                        assertEquals(month.getMonth(), date.getMonth(), date::toString);
                        assertEquals(Integer.toString(date.getDayOfMonth()), cell.getText(), date::toString);
                        // Column 0 is Sunday: DayOfWeek numbers Sunday as 7.
                        assertEquals(date.getDayOfWeek().getValue() % 7, index % CalendarMonth.DAYS_PER_WEEK,
                                date::toString);
                    }
                }
                int length = Year.of(year).length();
                assertEquals(length, shown.size());
                assertEquals(length, new HashSet<>(shown).size(), "no date appears twice");
                assertEquals(Year.of(year).atDay(1), shown.getFirst());
                assertEquals(Year.of(year).atDay(length), shown.getLast());
                for (int day = 1; day < shown.size(); day++) {
                    assertEquals(shown.get(day - 1).plusDays(1), shown.get(day), "chronological order");
                }
            });
        }

        @Test
        @DisplayName("Leap year 2024: February has 29 dates and February 29 is a Thursday")
        void leapDay() {
            show(2024, null);
            onEdt(() -> {
                CompactMonthPanel february = panel.getMonthPanels().get(1);
                List<CompactDayCell> dated = february.getCells().stream().filter(cell -> !cell.isPlaceholder()).toList();
                assertEquals(29, dated.size());
                int index = february.getCells().indexOf(dated.getLast());
                assertAll(
                        () -> assertEquals(LocalDate.of(2024, 2, 29), dated.getLast().getDate()),
                        () -> assertEquals(4, index % CalendarMonth.DAYS_PER_WEEK, "Thursday column"));
            });
            show(2026, null);
            assertEquals(28, onEdt(() -> panel.getMonthPanels().get(1).getCells().stream()
                    .filter(cell -> !cell.isPlaceholder()).count()));
        }

        @Test
        @DisplayName("Slots of adjacent months are blank placeholders: no number, color, outline, tooltip or name")
        void placeholders() {
            show(2026, WEDNESDAY_EVERY_FOUR_WEEKS);
            onEdt(() -> {
                // December 2026 starts on a Tuesday; its grid ends with January 2027 slots.
                CompactMonthPanel december = panel.getMonthPanels().get(11);
                List<CompactDayCell> cells = december.getCells();
                for (int index : new int[] {0, 1, 33, 41}) {
                    CompactDayCell cell = cells.get(index);
                    assertAll("slot " + index,
                            () -> assertTrue(cell.isPlaceholder()),
                            () -> assertNull(cell.getDate()),
                            () -> assertEquals("", cell.getText()),
                            () -> assertFalse(cell.isOpaque()),
                            () -> assertNull(cell.getToolTipText()),
                            () -> assertTrue(isNullOrEmpty(cell.getAccessibleContext().getAccessibleName())),
                            () -> assertNull(cell.getWorkMode()),
                            () -> assertFalse(cell.isToday()),
                            () -> assertFalse(cell.getBorder() instanceof FlatLineBorder));
                }
                assertEquals(LocalDate.of(2026, 12, 1), cells.get(2).getDate());
                assertEquals(LocalDate.of(2026, 12, 31), cells.get(32).getDate());
                // A placeholder takes the room of a date, so the grid does not move.
                assertEquals(cells.get(2).getPreferredSize(), cells.get(0).getPreferredSize());
            });
        }

        @Test
        @DisplayName("The December/January boundary is not duplicated, and the next year starts on its real weekday")
        void yearBoundary() {
            show(2027, null);
            onEdt(() -> {
                List<CompactDayCell> january = panel.getMonthPanels().get(0).getCells();
                // January 1, 2027 is a Friday: Sunday to Thursday of that row are placeholders.
                for (int index = 0; index < 5; index++) {
                    assertTrue(january.get(index).isPlaceholder(), "slot " + index);
                }
                assertEquals(LocalDate.of(2027, 1, 1), january.get(5).getDate());
                assertTrue(panel.getMonthPanels().stream().flatMap(month -> month.getCells().stream())
                        .noneMatch(cell -> cell.getDate() != null && cell.getDate().getYear() != 2027));
            });
        }
    }

    @Nested
    @DisplayName("Work modes")
    class WorkModes {

        @ParameterizedTest(name = "{0}")
        @MethodSource("com.github.lrsegura.hybridworkcalendar.ui.AnnualCalendarPanelTest#schedules")
        @DisplayName("Every date has the work mode of the domain and the same one as the monthly calendar")
        void matchesDomainAndMonthlyCalendar(String name, WorkSchedule schedule) {
            CalendarPanel monthly = onEdt(CalendarPanel::new);
            for (int year : new int[] {2025, 2026, 2027, 2028}) {
                show(year, schedule, EARLIER);
                onEdt(() -> {
                    Map<LocalDate, WorkMode> monthlyModes = new HashMap<>();
                    monthly.setWorkSchedule(schedule);
                    for (Month month : Month.values()) {
                        CalendarMonth calendarMonth = new CalendarMonth(YearMonth.of(year, month));
                        monthly.showMonth(calendarMonth, EARLIER);
                        for (DayCell cell : monthly.getCells()) {
                            if (cell.isInVisibleMonth()) {
                                monthlyModes.put(cell.getDate(), cell.getWorkMode());
                            }
                        }
                    }
                    for (CompactDayCell cell : datedCells()) {
                        LocalDate date = cell.getDate();
                        WorkMode expected = Horizons.expectedMode(date, schedule, EARLIER);
                        assertEquals(expected, cell.getWorkMode(), date::toString);
                        assertEquals(monthlyModes.get(date), cell.getWorkMode(), () -> "monthly differs on " + date);
                        assertEquals(expectedBackground(cell), cell.getBackground(), date::toString);
                    }
                });
            }
        }

        @Test
        @DisplayName("Without an active cycle, working days are neutral and say so; weekends stay non-working")
        void noActiveCycle() {
            show(2026, null, EARLIER);
            onEdt(() -> {
                for (CompactDayCell cell : datedCells()) {
                    LocalDate date = cell.getDate();
                    assertNull(cell.getWorkMode(), date::toString);
                    if (CalendarMonth.isWeekend(date)) {
                        assertEquals(CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND), cell.getBackground());
                        assertTrue(cell.getToolTipText().contains(" — Non-working day"), cell::getToolTipText);
                    } else {
                        assertEquals(CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND), cell.getBackground());
                        assertTrue(cell.getToolTipText().contains(" — No active cycle"), cell::getToolTipText);
                    }
                }
            });
        }

        @Test
        @DisplayName("Worked example: Wednesday every 4 weeks from Nov 29, 2026 has Dec 2 and Dec 30 in one December")
        void workedExample() {
            show(2026, WEDNESDAY_EVERY_FOUR_WEEKS, EARLIER);
            assertEquals(Set.of(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 30)),
                    onSiteDatesIn(Month.NOVEMBER, Month.DECEMBER));
            List<CompactDayCell> december = onEdt(() -> panel.getMonthPanels().get(11).getCells());
            assertEquals("Wednesday, December 30, 2026 — On-site",
                    onEdt(() -> december.stream().filter(cell -> LocalDate.of(2026, 12, 30).equals(cell.getDate()))
                            .findFirst().orElseThrow().getToolTipText()));

            // The cycle does not restart on January 1.
            show(2027, WEDNESDAY_EVERY_FOUR_WEEKS, EARLIER);
            assertEquals(Set.of(LocalDate.of(2027, 1, 27), LocalDate.of(2027, 2, 24), LocalDate.of(2027, 3, 24)),
                    onSiteDatesIn(Month.JANUARY, Month.FEBRUARY, Month.MARCH));
            assertEquals(13, onEdt(() -> datedCells().stream().filter(cell -> cell.getWorkMode() == WorkMode.ON_SITE).count()));
        }

        @Test
        @DisplayName("A new schedule recolors the same year, and removing it makes the year neutral again")
        void scheduleChangesRecolor() {
            show(2026, null, EARLIER);
            WorkSchedule schedule = new WorkSchedule(LocalDate.of(2026, 1, 4), 3, 1);
            show(2026, schedule, EARLIER);
            assertEquals(schedule, onEdt(panel::getWorkSchedule));
            assertTrue(onEdt(() -> datedCells().stream().filter(cell -> !cell.isNonWorkingDay())
                    .allMatch(cell -> cell.getWorkMode()
                            == Horizons.expectedMode(cell.getDate(), schedule, EARLIER))));
            show(2026, null, EARLIER);
            assertTrue(onEdt(() -> datedCells().stream().allMatch(cell -> cell.getWorkMode() == null)));
        }

        private Set<LocalDate> onSiteDatesIn(Month... months) {
            return onEdt(() -> {
                Set<LocalDate> dates = new HashSet<>();
                for (Month month : months) {
                    for (CompactDayCell cell : panel.getMonthPanels().get(month.ordinal()).getCells()) {
                        if (cell.getWorkMode() == WorkMode.ON_SITE) {
                            dates.add(cell.getDate());
                        }
                    }
                }
                return dates;
            });
        }
    }

    @Nested
    @DisplayName("Today")
    class Today {

        @Test
        @DisplayName("Today is outlined exactly once, keeps its work color and is bold, without changing the cell size")
        void todayOnce() {
            show(2026, WEDNESDAY_EVERY_FOUR_WEEKS);
            onEdt(() -> {
                List<CompactDayCell> todayCells = datedCells().stream().filter(CompactDayCell::isToday).toList();
                assertEquals(1, todayCells.size());
                CompactDayCell today = todayCells.getFirst();
                CompactDayCell other = datedCells().stream().filter(cell -> !cell.isToday()).findFirst().orElseThrow();
                FlatLineBorder outline = assertInstanceOf(FlatLineBorder.class, today.getBorder());
                assertAll(
                        () -> assertEquals(TODAY, today.getDate()),
                        () -> assertEquals(WorkMode.REMOTE, today.getWorkMode()),
                        () -> assertEquals(DayCell.modeBackground(WorkMode.REMOTE), today.getBackground()),
                        () -> assertEquals(CalendarStyle.color(CalendarStyle.TODAY_OUTLINE), outline.getLineColor()),
                        () -> assertEquals("Friday, December 11, 2026 — Remote (Today)", today.getToolTipText()),
                        () -> assertEquals(today.getToolTipText(), today.getAccessibleContext().getAccessibleName()),
                        () -> assertTrue(today.getFont().isBold()),
                        () -> assertFalse(other.getFont().isBold()),
                        () -> assertEquals(other.getInsets(), today.getInsets()),
                        () -> assertEquals(other.getPreferredSize(), today.getPreferredSize()));
            });
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(ints = {2025, 2027})
        @DisplayName("Other years have no today marker")
        void noTodayInOtherYears(int year) {
            show(year, null);
            assertTrue(onEdt(() -> datedCells().stream().noneMatch(CompactDayCell::isToday)));
        }
    }

    @Nested
    @DisplayName("Opening a month")
    class OpeningAMonth {

        @Test
        @DisplayName("Each heading opens exactly its month of the shown year")
        void headingsOpenTheirMonth() {
            List<YearMonth> opened = new ArrayList<>();
            onEdt(() -> panel.setMonthOpenedListener(opened::add));
            show(2028, null);
            onEdt(() -> panel.getMonthPanels().forEach(month -> month.getHeadingButton().doClick(0)));
            List<YearMonth> expected = Stream.of(Month.values()).map(month -> YearMonth.of(2028, month)).toList();
            assertEquals(expected, opened);
        }

        @Test
        @DisplayName("Headings are buttons opened with Space; they name the month for tooltips and screen readers")
        void headingsWorkWithTheKeyboard() {
            List<YearMonth> opened = new ArrayList<>();
            onEdt(() -> panel.setMonthOpenedListener(opened::add));
            show(2027, null);
            JButton september = onEdt(() -> panel.getMonthPanels().get(8).getHeadingButton());
            // The standard button bindings of the look and feel: Space presses, releasing it clicks.
            onEdt(() -> {
                InputMap keys = september.getInputMap(JComponent.WHEN_FOCUSED);
                Object pressed = keys.get(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0, false));
                Object released = keys.get(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0, true));
                september.getActionMap().get(pressed).actionPerformed(new ActionEvent(september, ActionEvent.ACTION_PERFORMED, ""));
                september.getActionMap().get(released).actionPerformed(new ActionEvent(september, ActionEvent.ACTION_PERFORMED, ""));
            });
            assertAll(
                    () -> assertEquals(List.of(YearMonth.of(2027, 9)), opened),
                    () -> assertTrue(onEdt(september::isFocusable)),
                    () -> assertEquals("Open September 2027 in the monthly view", onEdt(() -> september.getToolTipText())),
                    () -> assertEquals("Open September 2027", onEdt(() -> september.getAccessibleContext().getAccessibleName())),
                    () -> assertEquals(FlatClientProperties.BUTTON_TYPE_BORDERLESS,
                            onEdt(() -> september.getClientProperty(FlatClientProperties.BUTTON_TYPE))),
                    () -> assertInstanceOf(ChevronIcon.class, onEdt(september::getIcon)));
        }

        @Test
        @DisplayName("Only the twelve headings take the focus: no day cell is a Tab stop")
        void onlyHeadingsAreFocusable() {
            show(2027, null);
            onEdt(() -> {
                List<Component> focusable = descendants(panel).stream()
                        .filter(component -> component instanceof AbstractButton && component.isFocusable()).toList();
                assertEquals(12, focusable.size());
                assertTrue(descendants(panel).stream().filter(CompactDayCell.class::isInstance)
                        .noneMatch(Component::isFocusable));
            });
        }
    }

    @Nested
    @DisplayName("Layout")
    class Layout {

        @Test
        @DisplayName("With room for the whole year, four columns by three rows and no scroll bar")
        void fourByThree() {
            show(2026, null);
            onEdt(() -> {
                layOut(panel, 1000, 520);
                assertEquals(4, panel.getColumnCount());
                assertFalse(panel.getScrollPane().getVerticalScrollBar().isVisible());
                List<Rectangle> bounds = monthBounds();
                for (int index = 0; index < 12; index++) {
                    Rectangle month = bounds.get(index);
                    assertEquals(bounds.get(index - index % 4).y, month.y, "same row as its first month");
                    if (index % 4 > 0) {
                        assertTrue(month.x > bounds.get(index - 1).x + bounds.get(index - 1).width, "after its left neighbor");
                    }
                    if (index >= 4) {
                        assertTrue(month.y >= bounds.get(index - 4).y + bounds.get(index - 4).height, "below the month above");
                    }
                    assertTrue(new Rectangle(panel.getScrollPane().getViewport().getSize()).contains(month),
                            "visible without scrolling: " + month);
                }
                assertCellsLegible();
            });
        }

        @Test
        @DisplayName("When the year does not fit in the height, the months scroll vertically and stay reachable")
        void scrollsWhenShort() {
            show(2026, null);
            onEdt(() -> {
                layOut(panel, 1000, 300);
                assertEquals(4, panel.getColumnCount());
                assertTrue(panel.getScrollPane().getVerticalScrollBar().isVisible());
                panel.scrollToMonth(Month.DECEMBER);
                layOut(panel, 1000, 300);
                Rectangle visible = panel.getScrollPane().getViewport().getViewRect();
                assertTrue(visible.contains(monthBounds().get(11)), visible + " shows December");
                assertCellsLegible();
            });
        }

        @ParameterizedTest(name = "room for {0} columns")
        @ValueSource(ints = {3, 2, 1})
        @DisplayName("When four months do not fit side by side, fewer columns keep the chronological order")
        void fewerColumnsWhenNarrow(int expectedColumns) {
            show(2026, null);
            onEdt(() -> {
                layOut(panel, widthForColumns(expectedColumns), 400);
                assertEquals(expectedColumns, panel.getColumnCount());
                List<Rectangle> bounds = monthBounds();
                for (int index = 1; index < 12; index++) {
                    Rectangle previous = bounds.get(index - 1);
                    Rectangle month = bounds.get(index);
                    boolean nextInRow = month.y == previous.y && month.x > previous.x;
                    boolean nextRow = month.y > previous.y && month.x == bounds.getFirst().x;
                    assertTrue(nextInRow || nextRow, "row-major order at month " + (index + 1));
                }
                int viewWidth = panel.getScrollPane().getViewport().getWidth();
                assertTrue(bounds.stream().allMatch(month -> month.x + month.width <= viewWidth), "no month is cut off");
            });
        }

        /**
         * A panel width with room for exactly that many months side by side, plus half a gap. It
         * is measured from the months rather than fixed in pixels: the width of a month follows
         * the font, and DejaVu Sans, common on Linux and in CI, makes it about a fifth wider than
         * Noto Sans. The months scroll vertically at this height, so the scroll bar takes room.
         */
        private int widthForColumns(int columns) {
            Insets insets = panel.getInsets();
            int monthWidth = panel.getMonthPanels().getFirst().getPreferredSize().width;
            int gap = CalendarStyle.scale(AnnualCalendarPanel.MONTH_HORIZONTAL_GAP);
            return insets.left + insets.right + panel.getScrollPane().getVerticalScrollBar().getPreferredSize().width
                    + columns * monthWidth + (columns - 1) * gap + gap / 2;
        }

        private List<Rectangle> monthBounds() {
            Container view = (Container) panel.getScrollPane().getViewport().getView();
            return panel.getMonthPanels().stream()
                    .map(month -> SwingUtilities.convertRectangle(month.getParent(), month.getBounds(), view)).toList();
        }

        /** Every dated cell is large enough for its number. */
        private void assertCellsLegible() {
            for (CompactDayCell cell : datedCells()) {
                Rectangle bounds = cell.getBounds();
                int textWidth = cell.getFontMetrics(cell.getFont()).stringWidth(cell.getText());
                int textHeight = cell.getFontMetrics(cell.getFont()).getAscent();
                assertTrue(bounds.width >= textWidth && bounds.height >= textHeight, cell.getDate() + ": " + bounds);
            }
        }
    }

    @Nested
    @DisplayName("Themes")
    class Themes {

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationTheme.class)
        @DisplayName("Cells, outlines, headings and day names take the colors of the installed theme")
        void takesThemeColors(ApplicationTheme theme) {
            show(2026, WEDNESDAY_EVERY_FOUR_WEEKS, EARLIER);
            FlatLafExtension.changeTheme(ApplicationTheme.DARK, panel, panel::refreshTheme);
            if (theme == ApplicationTheme.LIGHT) {
                FlatLafExtension.changeTheme(ApplicationTheme.LIGHT, panel, panel::refreshTheme);
            }
            onEdt(() -> {
                for (CompactDayCell cell : datedCells()) {
                    assertEquals(expectedBackground(cell), cell.getBackground(), cell.getDate()::toString);
                    assertEquals(CalendarStyle.color(cell.isNonWorkingDay() ? CalendarStyle.NON_WORKING_DAY_TEXT
                            : CalendarStyle.DAY_TEXT), cell.getForeground(), cell.getDate()::toString);
                    FlatLineBorder border = assertInstanceOf(FlatLineBorder.class, cell.getBorder());
                    assertEquals(CalendarStyle.color(cell.isToday() ? CalendarStyle.TODAY_OUTLINE : CalendarStyle.CELL_BORDER),
                            border.getLineColor(), cell.getDate()::toString);
                }
                CompactMonthPanel january = panel.getMonthPanels().getFirst();
                assertEquals(UIManager.getColor("Button.foreground"),
                        ((ChevronIcon) january.getHeadingButton().getIcon()).getColor());
                List<JLabel> dayNames = january.getDayNameLabels();
                for (int column = 0; column < dayNames.size(); column++) {
                    boolean weekend = column == 0 || column == 6;
                    assertEquals(CalendarStyle.color(weekend ? CalendarStyle.WEEKEND_DAY_NAME_TEXT : CalendarStyle.DAY_NAME_TEXT),
                            dayNames.get(column).getForeground());
                }
            });
        }

        @Test
        @DisplayName("Dark really changes the compact cells and keeps the year and schedule")
        void darkChangesCells() {
            show(2026, WEDNESDAY_EVERY_FOUR_WEEKS, EARLIER);
            CompactDayCell onSite = onEdt(() -> datedCells().stream()
                    .filter(cell -> LocalDate.of(2026, 12, 2).equals(cell.getDate())).findFirst().orElseThrow());
            Color light = onEdt(onSite::getBackground);
            FlatLafExtension.changeTheme(ApplicationTheme.DARK, panel, panel::refreshTheme);
            assertAll(
                    () -> assertNotEquals(light, onEdt(onSite::getBackground)),
                    () -> assertEquals(new Color(0x503C26), onEdt(onSite::getBackground)),
                    () -> assertEquals(Year.of(2026), onEdt(panel::getYear)),
                    () -> assertEquals(WEDNESDAY_EVERY_FOUR_WEEKS, onEdt(panel::getWorkSchedule)),
                    () -> assertEquals(LocalDate.of(2026, 12, 2), onEdt(onSite::getDate)));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationTheme.class)
        @DisplayName("A colored date that becomes a placeholder paints nothing: no work-mode color is left behind")
        void placeholderLeavesNoColor(ApplicationTheme theme) {
            FlatLafExtension.changeTheme(theme, panel, panel::refreshTheme);
            show(2026, new WorkSchedule(LocalDate.of(2025, 12, 28), 3, 1), EARLIER);
            onEdt(() -> {
                layOut(panel, 1000, 520);
                // The Thursday of the first row of January: January 1 in 2026, on-site in this
                // cycle; in 2027 it holds December 31, 2026, so it becomes a placeholder.
                CompactDayCell cell = panel.getMonthPanels().getFirst().getCells().get(4);
                assertEquals(LocalDate.of(2026, 1, 1), cell.getDate());
                assertEquals(WorkMode.ON_SITE, cell.getWorkMode());
                Color modeColor = DayCell.modeBackground(WorkMode.ON_SITE);

                BufferedImage date = paint(cell);
                assertTrue(countPixels(date, modeColor) * 2 > date.getWidth() * date.getHeight(),
                        "the date is painted on its work-mode color");
                assertNotEquals(modeColor.getRGB(), date.getRGB(0, 0), "the date keeps its rounded corners");

                panel.showYear(Year.of(2027), EARLIER, new WorkSchedule(LocalDate.of(2025, 12, 28), 3, 1));
                layOut(panel, 1000, 520);
                assertTrue(cell.isPlaceholder());
                assertFalse(cell.isOpaque());
                BufferedImage placeholder = paint(cell);
                assertEquals(placeholder.getWidth() * placeholder.getHeight(), countPixels(placeholder, PAINT_SENTINEL),
                        "the placeholder is transparent");
            });
        }
    }

    @Test
    @DisplayName("A month panel refuses a month of another month of the year, and a weekend with a work mode")
    void rejectsInconsistentInput() {
        onEdt(() -> {
            CompactMonthPanel january = panel.getMonthPanels().getFirst();
            assertThrows(IllegalArgumentException.class,
                    () -> january.showMonth(new CalendarMonth(YearMonth.of(2026, 2)), TODAY, null));
            assertThrows(IllegalArgumentException.class,
                    () -> new CompactDayCell().showDate(LocalDate.of(2026, 12, 12), false, WorkMode.REMOTE,
                            DayPhase.OPEN, false));
        });
    }

    // ---- Helpers ------------------------------------------------------------------------

    /** A color of no theme: what a transparent component leaves visible when painted on it. */
    private static final Color PAINT_SENTINEL = new Color(0xFF00FF);

    /** Paints a component alone, at its size, on an image filled with {@link #PAINT_SENTINEL}. */
    private static BufferedImage paint(JComponent component) {
        BufferedImage image = new BufferedImage(component.getWidth(), component.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(PAINT_SENTINEL);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            component.paint(graphics);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static int countPixels(BufferedImage image, Color color) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) & 0xFFFFFF) == (color.getRGB() & 0xFFFFFF)) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Weekly cycles of three week counts, and the single-day schedule on every working day. */
    static Stream<Arguments> schedules() {
        List<Arguments> schedules = new ArrayList<>(List.of(
                Arguments.of("3x1", new WorkSchedule(LocalDate.of(2026, 12, 13), 3, 1)),
                Arguments.of("2x2", new WorkSchedule(LocalDate.of(2026, 12, 27), 2, 2)),
                Arguments.of("5x3", new WorkSchedule(LocalDate.of(2025, 3, 2), 5, 3))));
        for (DayOfWeek day : new DayOfWeek[] {DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY}) {
            schedules.add(Arguments.of("every 4 weeks on " + day,
                    WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_NOVEMBER_29, day)));
        }
        return schedules.stream();
    }

    private void show(int year, WorkSchedule schedule) {
        show(year, schedule, TODAY);
    }

    private void show(int year, WorkSchedule schedule, LocalDate today) {
        onEdt(() -> panel.showYear(Year.of(year), today, schedule));
    }

    private List<CompactDayCell> datedCells() {
        return panel.getMonthPanels().stream().flatMap(month -> month.getCells().stream())
                .filter(cell -> !cell.isPlaceholder()).toList();
    }

    private static boolean isNullOrEmpty(String text) {
        return text == null || text.isEmpty();
    }

    private static Color expectedBackground(CompactDayCell cell) {
        if (cell.isNonWorkingDay()) {
            return CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND);
        }
        return cell.getWorkMode() == null ? CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND)
                : DayCell.modeBackground(cell.getWorkMode());
    }

    /** Lays out the panel at a size; the column count needs a pass to settle the scroll pane. */
    private static void layOut(Container root, int width, int height) {
        root.setSize(width, height);
        for (int pass = 0; pass < 3; pass++) {
            layOutTree(root);
        }
    }

    private static void layOutTree(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container childContainer) {
                layOutTree(childContainer);
            }
        }
    }

    private static List<Component> descendants(Container root) {
        List<Component> found = new ArrayList<>();
        for (Component child : root.getComponents()) {
            found.add(child);
            if (child instanceof Container container) {
                found.addAll(descendants(container));
            }
        }
        return found;
    }
}
