package com.github.lrsegura.hybridworkcalendar.export;

import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedValue;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Immutable description of one export: the period (a month or a whole year), the schedule that was
 * active when the export was requested, if any, and the holidays and vacation shown with it. It is captured once, on the Event Dispatch
 * Thread, before the first dialog opens; later navigation, pending edits, theme changes or a new
 * active schedule do not change it, so the document always shows what was on screen. A PDF export
 * (RF-13) uses it as it is; an iCalendar export (RF-15) wraps it in an
 * {@link ICalendarExportRequest} with the workdays to include.
 *
 * <p>It includes the {@linkplain PlanningHorizon current date} of that moment (RF-25). The dates of
 * the period before it stay in the document, but what was planned on them is not content to export.
 * A period that is over cannot be requested.
 */
public final class CalendarExportRequest {


    private static final String PDF_EXTENSION = ".pdf";

    private final ExportScope scope;
    private final Year year;
    /** The exported month, or null when the whole year is exported. */
    private final Month month;
    /** The current date when the export began, whenever the document is written. */
    private final PlanningHorizon horizon;
    /** The active schedule, or null: holidays and a vacation can be exported without one. */
    private final WorkSchedule schedule;
    private final CalendarOverlay overlay;
    private final boolean simulation;
    private final ApplicationLanguage language;
    /** Where the export started, which only the suggested file name shows. */
    private final ExportOrigin origin;

    private CalendarExportRequest(ExportScope scope, Year year, Month month, PlanningHorizon horizon, WorkSchedule schedule,
            CalendarOverlay overlay, boolean simulation, ApplicationLanguage language, ExportOrigin origin) {
        this.scope = scope;
        this.year = year;
        this.month = month;
        this.horizon = Objects.requireNonNull(horizon, "Horizon must not be null.");
        this.schedule = schedule;
        this.overlay = Objects.requireNonNull(overlay, "Overlay must not be null.");
        this.simulation = simulation && overlay.vacation().isPresent();
        this.language = Objects.requireNonNull(language, "Language must not be null.");
        this.origin = Objects.requireNonNull(origin, "Origin must not be null.");
        if (!horizon.includes(getLastDate())) {
            throw new IllegalArgumentException("The period " + getPeriodTitle() + " was over on " + horizon.asOf() + ".");
        }
    }

    /**
     * Requests the export of one month.
     *
     * @param month    the month shown in the monthly view
     * @param schedule the active schedule
     * @param horizon  the current date
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if the month is over
     */
    public static CalendarExportRequest forMonth(YearMonth month, WorkSchedule schedule, PlanningHorizon horizon) {
        Objects.requireNonNull(month, "Month must not be null.");
        Objects.requireNonNull(schedule, "Schedule must not be null.");
        return of(ExportScope.MONTH, month, schedule, horizon);
    }

    /**
     * Requests the export of the twelve months of a year.
     *
     * @param year     the year shown in the annual view
     * @param schedule the active schedule
     * @param horizon  the current date
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if the year is over
     */
    public static CalendarExportRequest forYear(Year year, WorkSchedule schedule, PlanningHorizon horizon) {
        Objects.requireNonNull(year, "Year must not be null.");
        Objects.requireNonNull(schedule, "Schedule must not be null.");
        return of(ExportScope.YEAR, year.atMonth(Month.JANUARY), schedule, horizon);
    }

    /**
     * Requests the export of a month, or of its year, with or without an active schedule. Without
     * one there is something to export only once {@link #withOverlay} adds it.
     *
     * @param cursor   the month, or any month of the year
     * @param schedule the active schedule, or null
     * @param horizon  the current date
     * @throws IllegalArgumentException if the period is over
     */
    public static CalendarExportRequest of(ExportScope scope, YearMonth cursor, WorkSchedule schedule,
            PlanningHorizon horizon) {
        return new CalendarExportRequest(scope, Year.of(cursor.getYear()),
                scope == ExportScope.MONTH ? cursor.getMonth() : null, horizon, schedule, CalendarOverlay.NONE, false,
                ApplicationLanguage.DEFAULT, ExportOrigin.WORK_SCHEDULE);
    }

    /**
     * The same request with the holidays and the vacation shown (RF-17).
     *
     * @param simulation true if the vacation is not the saved plan, which the document then says
     */
    public CalendarExportRequest withOverlay(CalendarOverlay overlay, boolean simulation) {
        return new CalendarExportRequest(scope, year, month, horizon, schedule, overlay, simulation, language, origin);
    }

    /**
     * The same request in another language: the language of the document's texts, captured with
     * the period when the export begins. The requests of {@link #forMonth} and {@link #forYear}
     * are in English.
     */
    public CalendarExportRequest inLanguage(ApplicationLanguage language) {
        return new CalendarExportRequest(scope, year, month, horizon, schedule, overlay, simulation, language, origin);
    }

    /**
     * The same request started from another part of the application (RF-23), for the suggested file
     * name. The requests of {@link #forMonth}, {@link #forYear} and {@link #of} start from the work
     * schedule.
     */
    public CalendarExportRequest startedFrom(ExportOrigin origin) {
        return new CalendarExportRequest(scope, year, month, horizon, schedule, overlay, simulation, language, origin);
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

    /** The schedule that was active, or empty. */
    public Optional<WorkSchedule> getSchedule() {
        return Optional.ofNullable(schedule);
    }

    /**
     * The hybrid cycle whose work modes the export shows, or empty without an active schedule or
     * with one that is not hybrid (RF-18): one work mode every day is not content to export.
     */
    public Optional<WorkSchedule> getHybridCycle() {
        return Optional.ofNullable(WorkSchedule.hybridCycleOf(schedule));
    }

    /** The current date the export was requested with. */
    public PlanningHorizon getHorizon() {
        return horizon;
    }

    public CalendarOverlay getOverlay() {
        return overlay;
    }

    /** True if the vacation is a simulation and not the saved plan. */
    public boolean isSimulation() {
        return simulation;
    }

    /**
     * True if the vacation, or the weekends and holidays next to it, has a date in the period that
     * is not past.
     */
    public boolean showsVacation() {
        return overlay.vacation().filter(vacation -> !vacation.restStart().isAfter(getLastDate())
                && !vacation.restEnd().isBefore(getFirstPlannedDate())).isPresent();
    }

    /** True if a vacation day is spent on a date of the period that is not past. */
    public boolean hasVacationDays() {
        return overlay.vacation().stream().flatMap(vacation -> vacation.chargedDates().stream())
                .anyMatch(date -> !date.isBefore(getFirstPlannedDate()) && !date.isAfter(getLastDate()));
    }

    /** True if the hybrid cycle, if any, assigns a work mode to a date of the period. */
    public boolean hasWorkdays() {
        return horizon.assignsBetween(getFirstDate(), getLastDate(), schedule);
    }

    /**
     * False for a completely neutral calendar: from the current date on, the period has no workday of
     * a hybrid cycle, no registered day and no vacation.
     */
    public boolean hasContent() {
        return hasWorkdays() || showsVacation() || Arrays.stream(DayCategory.values()).anyMatch(this::hasDays);
    }

    /** Whether a registered day of a category is in the period and not past, on a weekend too. */
    public boolean hasDays(DayCategory category) {
        return overlay.holidays().hasDaysBetween(category, getFirstPlannedDate(), getLastDate());
    }

    /** The first date of the period that is not past. */
    public LocalDate getFirstPlannedDate() {
        return horizon.from(getFirstDate());
    }

    private LocalDate getLastDate() {
        return switch (scope) {
            case MONTH -> getMonth().atEndOfMonth();
            case YEAR -> year.atMonth(Month.DECEMBER).atEndOfMonth();
        };
    }

    /** The part of the application the export started from, whatever it holds. */
    public ExportOrigin getOrigin() {
        return origin;
    }

    /** The language of the document. */
    public ApplicationLanguage getLanguage() {
        return language;
    }

    /** The texts of the document, in its language. */
    public Messages getMessages() {
        return Messages.of(language);
    }

    /**
     * The period in the request's language, as the document title shows it: {@code January 2027}
     * or {@code 2027}, {@code Enero de 2027}.
     */
    public String getPeriodTitle() {
        return switch (scope) {
            case MONTH -> getMessages().monthTitle(getMonth());
            case YEAR -> getMessages().year(year.getValue());
        };
    }

    /**
     * The period as a message shows it, within a sentence, in the language of the message:
     * {@code January 2027}, {@code enero de 2027}, {@code 2027}.
     */
    public LocalizedValue getPeriodName() {
        return switch (scope) {
            case MONTH -> LocalizedValue.monthInSentence(getMonth());
            case YEAR -> LocalizedValue.year(year);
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
     * The suggested PDF file name, from where the export started, its language and its period, and
     * nothing else: {@code work-calendar-2027-01.pdf}, {@code vacation-calendar-2027.pdf} or
     * {@code calendario-laboral-2027-01.pdf}. The digits do not depend on any language or locale.
     */
    public String getDefaultFileName() {
        return getDefaultFileName(PDF_EXTENSION);
    }

    /**
     * The suggested file name with another extension, as {@link #getDefaultFileName()} builds it:
     * {@code work-calendar-2027-01.ics}.
     *
     * @param extension the extension with its dot, such as {@code .ics}
     */
    public String getDefaultFileName(String extension) {
        Objects.requireNonNull(extension, "Extension must not be null.");
        String prefix = origin.fileNamePrefix(getMessages());
        return switch (scope) {
            case MONTH -> String.format(Locale.ROOT, "%s%04d-%02d%s", prefix, year.getValue(),
                    month.getValue(), extension);
            case YEAR -> String.format(Locale.ROOT, "%s%04d%s", prefix, year.getValue(), extension);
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
        return scope == that.scope && year.equals(that.year) && month == that.month && horizon.equals(that.horizon)
                && Objects.equals(schedule, that.schedule) && overlay.equals(that.overlay) && simulation == that.simulation
                && language == that.language && origin == that.origin;
    }

    @Override
    public int hashCode() {
        return Objects.hash(scope, year, month, horizon, schedule, overlay, simulation, language, origin);
    }

    @Override
    public String toString() {
        return "CalendarExportRequest[" + getPeriodTitle() + ", as of " + horizon.asOf() + ", " + schedule + ", " + language + ", " + origin + "]";
    }
}
