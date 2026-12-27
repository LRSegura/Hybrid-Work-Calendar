package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Color;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import javax.swing.JLabel;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon.DayPhase;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Headless checks of the calendar panel state. Visual appearance is verified manually.
 */
@ExtendWith(FlatLafExtension.class)
class CalendarPanelTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);
    /** The day before the first date shown with December: none is past. */
    private static final LocalDate EARLIER = LocalDate.of(2026, 11, 28);
    private static final CalendarMonth DECEMBER_2026 = new CalendarMonth(YearMonth.of(2026, 12));

    private CalendarPanel panel;

    @BeforeEach
    void createPanel() {
        panel = onEdt(CalendarPanel::new);
    }

    @Test
    @DisplayName("Day name headers are in English, from Sun to Sat")
    void showsEnglishDayNames() {
        List<String> names = onEdt(() -> panel.getDayNameLabels().stream().map(JLabel::getText).toList());
        assertEquals(List.of("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"), names);
    }

    @Test
    @DisplayName("The grid always has 42 cells showing consecutive dates")
    void showsFortyTwoConsecutiveDates() {
        CalendarMonth november = new CalendarMonth(YearMonth.of(2026, 11));
        onEdt(() -> panel.showMonth(november, TODAY));
        List<DayCell> cells = onEdt(panel::getCells);

        assertEquals(CalendarMonth.CELL_COUNT, cells.size());
        for (int index = 0; index < cells.size(); index++) {
            LocalDate expected = LocalDate.of(2026, 11, 1).plusDays(index);
            DayCell cell = cells.get(index);
            assertEquals(expected, cell.getDate());
            assertEquals(Integer.toString(expected.getDayOfMonth()), onEdt(() -> cell.getDayLabel().getText()));
        }
    }

    @Test
    @DisplayName("Weekends look non-working but stay enabled for row interaction")
    void weekendsAreNeutralButEnabled() {
        onEdt(() -> panel.showMonth(DECEMBER_2026, EARLIER));
        for (DayCell cell : onEdt(panel::getCells)) {
            Color expectedBackground = CalendarMonth.isWeekend(cell.getDate())
                    ? CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND)
                    : CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND);
            assertAll(cell.getDate().toString(),
                    () -> assertEquals(expectedBackground, cell.getBackground()),
                    () -> assertTrue(cell.isEnabled()),
                    () -> assertEquals(CalendarMonth.isWeekend(cell.getDate()),
                            cell.getToolTipText().endsWith("Non-working day")));
        }
    }

    @Test
    @DisplayName("Adjacent-month days are dimmed")
    void adjacentMonthDaysAreDimmed() {
        onEdt(() -> panel.showMonth(DECEMBER_2026, EARLIER));
        List<DayCell> cells = onEdt(panel::getCells);
        DayCell novemberMonday = cells.get(1);
        DayCell decemberMonday = cells.get(8);
        DayCell januarySaturday = cells.get(41);
        assertAll(
                () -> assertEquals(LocalDate.of(2026, 11, 30), novemberMonday.getDate()),
                () -> assertFalse(novemberMonday.isInVisibleMonth()),
                () -> assertEquals(CalendarStyle.color(CalendarStyle.ADJACENT_MONTH_DAY_TEXT),
                        novemberMonday.getDayLabel().getForeground()),
                () -> assertTrue(decemberMonday.isInVisibleMonth()),
                () -> assertEquals(CalendarStyle.color(CalendarStyle.DAY_TEXT), decemberMonday.getDayLabel().getForeground()),
                () -> assertEquals(LocalDate.of(2027, 1, 9), januarySaturday.getDate()),
                () -> assertEquals(CalendarStyle.color(CalendarStyle.ADJACENT_MONTH_NON_WORKING_DAY_TEXT),
                        januarySaturday.getDayLabel().getForeground()));
    }

    @Test
    @DisplayName("Only today's cell is highlighted, including on a weekend")
    void highlightsToday() {
        LocalDate saturday = LocalDate.of(2026, 12, 12);
        onEdt(() -> panel.showMonth(DECEMBER_2026, saturday));
        List<DayCell> todayCells = onEdt(panel::getCells).stream().filter(DayCell::isToday).toList();

        assertEquals(1, todayCells.size());
        DayCell todayCell = todayCells.getFirst();
        assertAll(
                () -> assertEquals(saturday, todayCell.getDate()),
                () -> assertEquals(CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND), todayCell.getBackground()),
                () -> assertTrue(todayCell.getToolTipText().endsWith("(Today)")));
    }

    @Test
    @DisplayName("No cell is highlighted when today is not visible")
    void noTodayHighlightOutsideVisibleDates() {
        onEdt(() -> panel.showMonth(new CalendarMonth(YearMonth.of(2027, 3)), TODAY));
        assertTrue(onEdt(panel::getCells).stream().noneMatch(DayCell::isToday));
    }

    @Test
    @DisplayName("Showing another month reuses the same 42 cells with the new dates")
    void navigationUpdatesCells() {
        onEdt(() -> panel.showMonth(DECEMBER_2026, TODAY));
        List<DayCell> decemberCells = onEdt(panel::getCells);
        CalendarMonth january = DECEMBER_2026.next();
        onEdt(() -> panel.showMonth(january, TODAY));
        List<DayCell> januaryCells = onEdt(panel::getCells);

        assertAll(
                () -> assertSame(decemberCells.getFirst(), januaryCells.getFirst()),
                () -> assertEquals(january, onEdt(panel::getVisibleMonth)),
                () -> assertEquals(LocalDate.of(2026, 12, 27), januaryCells.getFirst().getDate()),
                () -> assertFalse(januaryCells.getFirst().isInVisibleMonth()),
                () -> assertTrue(januaryCells.get(5).isInVisibleMonth()),
                () -> assertEquals(LocalDate.of(2027, 1, 1), januaryCells.get(5).getDate()));
    }

    @Test
    @DisplayName("Tooltips describe the date in English")
    void tooltipsAreInEnglish() {
        onEdt(() -> panel.showMonth(DECEMBER_2026, TODAY));
        List<DayCell> cells = onEdt(panel::getCells);
        assertAll(
                () -> assertEquals("Sunday, November 29, 2026 — Past date, unavailable for planning",
                        cells.get(0).getToolTipText()),
                () -> assertEquals("Sunday, December 13, 2026 — Non-working day", cells.get(14).getToolTipText()),
                () -> assertEquals("Monday, December 14, 2026", cells.get(15).getToolTipText()),
                () -> assertEquals("Friday, December 11, 2026 (Today)", cells.get(12).getToolTipText()));
    }

    @Test
    @DisplayName("An active cycle colors working days only, delegating to WorkSchedule")
    void colorsWorkingDaysFromSchedule() {
        WorkSchedule schedule = new WorkSchedule(LocalDate.of(2026, 11, 29), 3, 1);
        onEdt(() -> panel.showMonth(DECEMBER_2026, EARLIER));
        onEdt(() -> panel.setWorkSchedule(schedule));
        for (DayCell cell : onEdt(panel::getCells)) {
            LocalDate date = cell.getDate();
            WorkMode expected = CalendarMonth.isWeekend(date) ? null : schedule.getWorkMode(date);
            assertAll(date.toString(),
                    () -> assertEquals(expected, cell.getWorkMode()),
                    () -> assertEquals(expected == null ? CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND)
                            : DayCell.modeBackground(expected), cell.getBackground()),
                    () -> assertEquals(expected == null ? " " : DayCell.modeName(expected),
                            cell.getModeLabel().getText()));
        }
    }

    @Test
    @DisplayName("A single-day schedule colors one day of a recurrence row on-site and the rest of the row remote")
    void colorsMixedRecurrenceRows() {
        WorkSchedule schedule = WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), DayOfWeek.WEDNESDAY);
        onEdt(() -> panel.showMonth(DECEMBER_2026, EARLIER));
        onEdt(() -> panel.setWorkSchedule(schedule));
        List<DayCell> cells = onEdt(panel::getCells);
        for (DayCell cell : cells) {
            LocalDate date = cell.getDate();
            WorkMode expected = CalendarMonth.isWeekend(date) ? null
                    : date.equals(LocalDate.of(2026, 12, 2)) || date.equals(LocalDate.of(2026, 12, 30))
                    ? WorkMode.ON_SITE : WorkMode.REMOTE;
            assertAll(date.toString(),
                    () -> assertEquals(expected, cell.getWorkMode()),
                    () -> assertEquals(expected == null ? CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND)
                            : DayCell.modeBackground(expected), cell.getBackground()));
        }
        assertAll(
                () -> assertEquals("Wednesday, December 2, 2026 — On-site", cells.get(3).getToolTipText()),
                () -> assertEquals("Thursday, December 3, 2026 — Remote", cells.get(4).getToolTipText()),
                () -> assertEquals("Sunday, November 29, 2026 — Non-working day", cells.get(0).getToolTipText()));

        // Selecting the row is a reference indication only: it changes no cell's work mode.
        onEdt(() -> panel.setSelectedWeekStart(LocalDate.of(2026, 11, 29)));
        assertEquals(WorkMode.REMOTE, onEdt(() -> panel.getCells().get(1).getWorkMode()));
    }

    @Test
    @DisplayName("Mode text and tooltip describe the work mode, not only the color")
    void describesWorkModeInText() {
        onEdt(() -> panel.showMonth(DECEMBER_2026, TODAY));
        onEdt(() -> panel.setWorkSchedule(new WorkSchedule(LocalDate.of(2026, 12, 13), 3, 1)));
        List<DayCell> cells = onEdt(panel::getCells);
        assertAll(
                () -> assertEquals("On-site", cells.get(15).getModeLabel().getText()),
                () -> assertEquals("Monday, December 14, 2026 — On-site", cells.get(15).getToolTipText()),
                () -> assertEquals("Friday, December 11, 2026 — Work cycle has not started (Today)", cells.get(12).getToolTipText()),
                () -> assertEquals("Sunday, December 13, 2026 — Non-working day", cells.get(14).getToolTipText()));
    }

    @Test
    @DisplayName("Removing the cycle restores neutral working days")
    void removingScheduleRemovesColors() {
        onEdt(() -> panel.showMonth(DECEMBER_2026, EARLIER));
        onEdt(() -> panel.setWorkSchedule(new WorkSchedule(LocalDate.of(2026, 12, 13), 2, 2)));
        onEdt(() -> panel.setWorkSchedule(null));
        assertTrue(onEdt(panel::getCells).stream().allMatch(cell -> cell.getWorkMode() == null
                && (cell.isNonWorkingDay() ? CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND)
                : CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND)).equals(cell.getBackground())));
    }

    @Test
    @DisplayName("A cell refuses a work mode on a weekend")
    void cellRejectsWeekendWorkMode() {
        DayCell cell = onEdt(DayCell::new);
        assertThrows(IllegalArgumentException.class,
                () -> onEdt(() -> cell.showDate(LocalDate.of(2026, 12, 13), true, false, WorkMode.ON_SITE,
                        DayPhase.OPEN)));
    }
}
