package com.github.lrsegura.hybridworkcalendar.export;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.DayStatus;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * What a printed month shows, before any drawing: the 42 slots of the {@link CalendarMonth} grid,
 * Sunday first, each with its kind. Only the dates of the month are printed; the slots of the
 * adjacent months are blank, so every date appears once in a printed month and once in a printed
 * year. Saturdays and Sundays are non-working days; every other date has the work mode that the
 * {@link PlanningHorizon} takes from the schedule, or none: without a cycle, before its reference,
 * or on a past date (RF-25). Holidays and vacation days are told apart from the kind, which they
 * never change, and are not marked on past dates.
 */
final class PrintedMonth {

    /** How a slot is printed. */
    enum Kind {
        /** A slot of an adjacent month: no date, no classification. */
        BLANK,
        /** Saturday or Sunday of the month. */
        NON_WORKING,
        /** Monday to Friday before the current date. */
        PAST,
        /** Monday to Friday without an active hybrid schedule. */
        UNSCHEDULED,
        /** Monday to Friday, not past, before the reference of the active hybrid schedule. */
        BEFORE_CYCLE,
        REMOTE,
        ON_SITE
    }

    /**
     * One slot of the grid.
     *
     * @param date   the date, or null for a blank slot
     * @param kind   how the slot is printed
     * @param status the holiday and the vacation on the date
     */
    record Day(LocalDate date, Kind kind, DayStatus status) {

        Day(LocalDate date, Kind kind) {
            this(date, kind, DayStatus.NONE);
        }

        Day {
            Objects.requireNonNull(kind, "Kind must not be null.");
            Objects.requireNonNull(status, "Status must not be null.");
            if ((date == null) != (kind == Kind.BLANK)) {
                throw new IllegalArgumentException("Only a blank slot has no date: " + date + ", " + kind + ".");
            }
        }
    }

    private final YearMonth yearMonth;
    private final List<Day> days;

    private PrintedMonth(YearMonth yearMonth, List<Day> days) {
        this.yearMonth = yearMonth;
        this.days = List.copyOf(days);
    }

    /**
     * Classifies the slots of a month with its holidays and vacation.
     *
     * @param yearMonth the month to print
     * @param schedule  the active schedule, or null; one that is not hybrid classifies nothing here
     * @param horizon   the current date of the export
     */
    static PrintedMonth of(YearMonth yearMonth, WorkSchedule schedule, CalendarOverlay overlay, PlanningHorizon horizon) {
        CalendarMonth month = new CalendarMonth(yearMonth);
        List<Day> days = new ArrayList<>(CalendarMonth.CELL_COUNT);
        for (LocalDate date : month.getDates()) {
            if (!month.isInMonth(date)) {
                days.add(new Day(null, Kind.BLANK));
            } else if (CalendarMonth.isWeekend(date)) {
                // The domain classifies weekends too, but they are never printed with a work mode.
                days.add(new Day(date, Kind.NON_WORKING, overlay.statusOf(date, horizon)));
            } else {
                Kind kind = horizon.workModeOf(date, schedule)
                        .map(mode -> mode == WorkMode.ON_SITE ? Kind.ON_SITE : Kind.REMOTE)
                        .orElseGet(() -> switch (horizon.phaseOf(date, schedule)) {
                            case PAST -> Kind.PAST;
                            case BEFORE_CYCLE -> Kind.BEFORE_CYCLE;
                            case OPEN -> Kind.UNSCHEDULED;
                        });
                days.add(new Day(date, kind, overlay.statusOf(date, horizon)));
            }
        }
        return new PrintedMonth(yearMonth, days);
    }

    YearMonth getYearMonth() {
        return yearMonth;
    }

    /** The 42 slots, row by row, each row from Sunday to Saturday. */
    List<Day> getDays() {
        return days;
    }

    Day getDay(int row, int column) {
        if (row < 0 || row >= CalendarMonth.WEEK_COUNT || column < 0 || column >= CalendarMonth.DAYS_PER_WEEK) {
            throw new IndexOutOfBoundsException("No slot at row " + row + ", column " + column + ".");
        }
        return days.get(row * CalendarMonth.DAYS_PER_WEEK + column);
    }
}
