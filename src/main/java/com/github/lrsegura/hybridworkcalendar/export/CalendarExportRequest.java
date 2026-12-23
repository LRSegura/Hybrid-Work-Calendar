package com.github.lrsegura.hybridworkcalendar.export;

import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Immutable description of one PDF export: the period (a month or a whole year) and the schedule
 * that was active when the export was requested. It is captured once, on the Event Dispatch
 * Thread, before the save dialog opens; later navigation, pending edits, theme changes or a new
 * active schedule do not change it, so the document always shows what was on screen.
 */
public final class CalendarExportRequest {

    private static final DateTimeFormatter MONTH_TITLE = DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH);
    private static final String FILE_NAME_PREFIX = "hybrid-work-calendar-";

    private final ExportScope scope;
    private final Year year;
    /** The exported month, or null when the whole year is exported. */
    private final Month month;
    private final WorkSchedule schedule;

    private CalendarExportRequest(ExportScope scope, Year year, Month month, WorkSchedule schedule) {
        this.scope = scope;
        this.year = year;
        this.month = month;
        this.schedule = Objects.requireNonNull(schedule, "An export needs an active schedule.");
    }

    /**
     * Requests the export of one month.
     *
     * @param month    the month shown in the monthly view
     * @param schedule the active schedule
     * @throws NullPointerException if an argument is null
     */
    public static CalendarExportRequest forMonth(YearMonth month, WorkSchedule schedule) {
        Objects.requireNonNull(month, "Month must not be null.");
        return new CalendarExportRequest(ExportScope.MONTH, Year.of(month.getYear()), month.getMonth(), schedule);
    }

    /**
     * Requests the export of the twelve months of a year.
     *
     * @param year     the year shown in the annual view
     * @param schedule the active schedule
     * @throws NullPointerException if an argument is null
     */
    public static CalendarExportRequest forYear(Year year, WorkSchedule schedule) {
        Objects.requireNonNull(year, "Year must not be null.");
        return new CalendarExportRequest(ExportScope.YEAR, year, null, schedule);
    }

    public ExportScope getScope() {
        return scope;
    }

    public Year getYear() {
        return year;
    }

    /**
     * Returns the exported month.
     *
     * @throws IllegalStateException if the whole year is exported
     */
    public YearMonth getMonth() {
        if (scope != ExportScope.MONTH) {
            throw new IllegalStateException("A year export has no single month.");
        }
        return year.atMonth(month);
    }

    public WorkSchedule getSchedule() {
        return schedule;
    }

    /** The period in English, as the document title shows it: {@code January 2027} or {@code 2027}. */
    public String getPeriodTitle() {
        return switch (scope) {
            case MONTH -> getMonth().format(MONTH_TITLE);
            case YEAR -> Integer.toString(year.getValue());
        };
    }

    /**
     * The suggested file name, from the period only, whatever the locale or the current date:
     * {@code hybrid-work-calendar-2027-01.pdf} or {@code hybrid-work-calendar-2027.pdf}.
     */
    public String getDefaultFileName() {
        return switch (scope) {
            case MONTH -> String.format(Locale.ROOT, "%s%04d-%02d.pdf", FILE_NAME_PREFIX, year.getValue(), month.getValue());
            case YEAR -> String.format(Locale.ROOT, "%s%04d.pdf", FILE_NAME_PREFIX, year.getValue());
        };
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CalendarExportRequest that)) {
            return false;
        }
        return scope == that.scope && year.equals(that.year) && month == that.month && schedule.equals(that.schedule);
    }

    @Override
    public int hashCode() {
        return Objects.hash(scope, year, month, schedule);
    }

    @Override
    public String toString() {
        return "CalendarExportRequest[" + getPeriodTitle() + ", " + schedule + "]";
    }
}
