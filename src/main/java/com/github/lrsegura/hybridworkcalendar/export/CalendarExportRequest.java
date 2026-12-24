package com.github.lrsegura.hybridworkcalendar.export;

import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Immutable description of one export: the period (a month or a whole year) and the schedule
 * that was active when the export was requested. It is captured once, on the Event Dispatch
 * Thread, before the first dialog opens; later navigation, pending edits, theme changes or a new
 * active schedule do not change it, so the document always shows what was on screen. A PDF export
 * (RF-13) uses it as it is; an iCalendar export (RF-15) wraps it in an
 * {@link ICalendarExportRequest} with the workdays to include.
 */
public final class CalendarExportRequest {

    private static final DateTimeFormatter MONTH_TITLE = DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH);
    private static final String FILE_NAME_PREFIX = "hybrid-work-calendar-";
    private static final String PDF_EXTENSION = ".pdf";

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

    /** The first date of the period: the first day of the month, or January 1. */
    public LocalDate getFirstDate() {
        return switch (scope) {
            case MONTH -> getMonth().atDay(1);
            case YEAR -> year.atDay(1);
        };
    }

    /**
     * The day after the period, which the period does not include: the first day of the next month,
     * or January 1 of the next year.
     *
     * @throws java.time.DateTimeException if that day is beyond the dates {@link LocalDate} supports
     */
    public LocalDate getEndExclusive() {
        return switch (scope) {
            case MONTH -> getMonth().plusMonths(1).atDay(1);
            case YEAR -> year.plusYears(1).atDay(1);
        };
    }

    /**
     * The suggested PDF file name, from the period only, whatever the locale or the current date:
     * {@code hybrid-work-calendar-2027-01.pdf} or {@code hybrid-work-calendar-2027.pdf}.
     */
    public String getDefaultFileName() {
        return getDefaultFileName(PDF_EXTENSION);
    }

    /**
     * The suggested file name with another extension, from the period only, as
     * {@link #getDefaultFileName()} builds it: {@code hybrid-work-calendar-2027-01.ics}.
     *
     * @param extension the extension with its dot, such as {@code .ics}
     */
    public String getDefaultFileName(String extension) {
        Objects.requireNonNull(extension, "Extension must not be null.");
        return switch (scope) {
            case MONTH -> String.format(Locale.ROOT, "%s%04d-%02d%s", FILE_NAME_PREFIX, year.getValue(),
                    month.getValue(), extension);
            case YEAR -> String.format(Locale.ROOT, "%s%04d%s", FILE_NAME_PREFIX, year.getValue(), extension);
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
