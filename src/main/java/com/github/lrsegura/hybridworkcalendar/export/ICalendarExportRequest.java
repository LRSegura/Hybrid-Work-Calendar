package com.github.lrsegura.hybridworkcalendar.export;

import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedIllegalArgumentException;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Immutable description of one iCalendar export (RF-15): the period and schedule of a
 * {@link CalendarExportRequest}, the workdays to include, and the resulting {@link Workday}s.
 *
 * <p>The workdays are the dates of the period itself, from its first day up to the day after it,
 * never the adjacent days a month grid shows; Saturdays and Sundays are left out first, because
 * the schedule classifies them too, and each remaining date keeps the work mode
 * {@link WorkSchedule#getWorkMode} gives it, if the filter includes that mode. They are computed
 * once, when the request is created, from at most 366 dates.
 *
 * <p>An iCalendar date has four digits for its year, so the period and the day after it must fall
 * in the years 0001 to 9999.
 */
public final class ICalendarExportRequest {

    /** The extension of an iCalendar file. */
    public static final String EXTENSION = ".ics";

    private static final int FIRST_YEAR = 1;
    private static final int LAST_YEAR = 9999;

    private final CalendarExportRequest period;
    private final WorkdayFilter filter;
    private final List<Workday> workdays;

    /**
     * A workday of the export: the date and its work mode.
     *
     * @param date a Monday to Friday in the period
     * @param mode its work mode, from the schedule
     */
    public record Workday(LocalDate date, WorkMode mode) {

        public Workday {
            Objects.requireNonNull(date, "Date must not be null.");
            Objects.requireNonNull(mode, "Work mode must not be null.");
        }
    }

    private ICalendarExportRequest(CalendarExportRequest period, WorkdayFilter filter) {
        this.period = period;
        this.filter = filter;
        this.workdays = List.copyOf(selectWorkdays(period, filter));
    }

    /**
     * Creates the request of a period and a filter.
     *
     * @param period the period and the active schedule, captured when the export began
     * @param filter which workdays to include
     * @throws NullPointerException     if an argument is null
     * @throws LocalizedIllegalArgumentException with a message for the user, if the period, or
     *                                           the day after it, is outside the years 0001 to 9999
     */
    public static ICalendarExportRequest of(CalendarExportRequest period, WorkdayFilter filter) {
        Objects.requireNonNull(period, "Period must not be null.");
        Objects.requireNonNull(filter, "Filter must not be null.");
        if (!isSupported(period)) {
            throw new LocalizedIllegalArgumentException(LocalizedMessage.of("export.ics.unsupported",
                    period.getPeriodName()));
        }
        return new ICalendarExportRequest(period, filter);
    }

    /**
     * True if an iCalendar file can hold the period: its first day and the day after it are in
     * the years 0001 to 9999. December 9999 is not, because its last workday ends on January 1,
     * 10000.
     */
    public static boolean isSupported(CalendarExportRequest period) {
        Objects.requireNonNull(period, "Period must not be null.");
        LocalDate first = period.getFirstDate();
        if (first.getYear() < FIRST_YEAR) {
            return false;
        }
        try {
            return period.getEndExclusive().getYear() <= LAST_YEAR;
        } catch (DateTimeException beyondLocalDate) {
            return false;
        }
    }

    public CalendarExportRequest getPeriod() {
        return period;
    }

    public WorkdayFilter getFilter() {
        return filter;
    }

    public WorkSchedule getSchedule() {
        return period.getSchedule();
    }

    /** The period as a title, in the language of the export: {@code January 2027} or {@code 2027}. */
    public String getPeriodTitle() {
        return period.getPeriodTitle();
    }

    /** The suggested file name: {@code hybrid-work-calendar-2027-01.ics} or {@code hybrid-work-calendar-2027.ics}. */
    public String getDefaultFileName() {
        return period.getDefaultFileName(EXTENSION);
    }

    /** The workdays to export, in date order, each once; empty if none matches the filter. */
    public List<Workday> getWorkdays() {
        return workdays;
    }

    private static List<Workday> selectWorkdays(CalendarExportRequest period, WorkdayFilter filter) {
        WorkSchedule schedule = period.getSchedule();
        List<Workday> selected = new ArrayList<>();
        LocalDate end = period.getEndExclusive();
        for (LocalDate date = period.getFirstDate(); date.isBefore(end); date = date.plusDays(1)) {
            // The schedule classifies weekends too, so they are left out before the filter.
            if (date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY) {
                continue;
            }
            WorkMode mode = schedule.getWorkMode(date);
            if (filter.includes(mode)) {
                selected.add(new Workday(date, mode));
            }
        }
        return selected;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof ICalendarExportRequest that && period.equals(that.period) && filter == that.filter;
    }

    @Override
    public int hashCode() {
        return Objects.hash(period, filter);
    }

    @Override
    public String toString() {
        return "ICalendarExportRequest[" + getPeriodTitle() + ", " + filter + ", " + period.getSchedule() + "]";
    }
}
