package com.github.lrsegura.hybridworkcalendar.export;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedIllegalArgumentException;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable description of one iCalendar export (RF-15): the period and schedule of a
 * {@link CalendarExportRequest}, the workdays to include, and the resulting {@link Workday}s.
 *
 * <p>The workdays are the dates of the period itself, from its first day up to the day after it,
 * never the adjacent days a month grid shows; Saturdays and Sundays are left out first, because
 * the schedule classifies them too, and each remaining date keeps the work mode
 * {@link PlanningHorizon#workModeOf} gives it, if the filter includes that mode. They are computed
 * once, when the request is created, from at most 366 dates.
 *
 * <p>No event is on a date before the current one of the {@link CalendarExportRequest}, and no
 * workday before the reference of the cycle (RF-25); the other events do not depend on the cycle.
 *
 * <p>It can include the vacation days, the public holidays (RF-17) and the company days off
 * (RF-22) too. Each date has at most one event: an included vacation day, holiday or company day
 * off takes the place of the workday on its date, a date with both of the last two has one event
 * that names both, and one that is not included leaves the workday as the schedule has it. Without a hybrid cycle there are
 * no workdays to export, whatever categories are asked for (RF-18).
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
    private final Set<EventCategory> categories;
    private final List<Event> events;

    /** What an event of the export is about. */
    public enum EventKind {
        ON_SITE, REMOTE, VACATION, HOLIDAY, COMPANY_DAY_OFF, HOLIDAY_AND_COMPANY_DAY_OFF
    }

    /**
     * One all-day event of the export.
     *
     * @param date the date, in the period
     * @param kind what it is about
     * @param name the name the user gave the holiday or the company day off; empty without one and
     *             for any other event
     * @param companyDayName the name of the company day off, if the event is about a holiday too
     */
    public record Event(LocalDate date, EventKind kind, String name, String companyDayName) {

        public Event {
            Objects.requireNonNull(date, "Date must not be null.");
            Objects.requireNonNull(kind, "Kind must not be null.");
            Objects.requireNonNull(name, "Name must not be null.");
            Objects.requireNonNull(companyDayName, "Company day name must not be null.");
        }

        /** An event about one thing. */
        public Event(LocalDate date, EventKind kind, String name) {
            this(date, kind, name, "");
        }
    }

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

    private ICalendarExportRequest(CalendarExportRequest period, WorkdayFilter filter, Set<EventCategory> categories) {
        this.period = period;
        this.filter = filter;
        this.categories = Set.copyOf(categories);
        this.events = List.copyOf(selectEvents(period, filter, categories));
    }

    /** Creates the request of the workdays of a period only, whatever vacation or holidays it has. */
    public static ICalendarExportRequest of(CalendarExportRequest period, WorkdayFilter filter) {
        return of(period, filter, Set.of(EventCategory.WORK_SCHEDULE));
    }

    /**
     * Creates the request of a period, the categories to include and a filter for its workdays.
     *
     * @param period     the period, the schedule, the holidays and the vacation, captured when the
     *                   export began
     * @param filter     which workdays to include, with {@link EventCategory#WORK_SCHEDULE}
     * @param categories what to include
     * @throws NullPointerException     if an argument is null
     * @throws LocalizedIllegalArgumentException with a message for the user, if the period, or
     *                                           the day after it, is outside the years 0001 to 9999
     */
    public static ICalendarExportRequest of(CalendarExportRequest period, WorkdayFilter filter,
            Set<EventCategory> categories) {
        Objects.requireNonNull(period, "Period must not be null.");
        Objects.requireNonNull(categories, "Categories must not be null.");
        Objects.requireNonNull(filter, "Filter must not be null.");
        if (!isSupported(period)) {
            throw new LocalizedIllegalArgumentException(LocalizedMessage.of("export.ics.unsupported",
                    period.getPeriodName()));
        }
        return new ICalendarExportRequest(period, filter, categories);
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

    public Set<EventCategory> getCategories() {
        return categories;
    }

    /** The period as a title, in the language of the export: {@code January 2027} or {@code 2027}. */
    public String getPeriodTitle() {
        return period.getPeriodTitle();
    }

    /** The suggested file name: {@code work-calendar-2027-01.ics} or {@code vacation-calendar-2027.ics}. */
    public String getDefaultFileName() {
        return period.getDefaultFileName(EXTENSION);
    }

    /** The events to export, in date order, at most one for a date; empty if nothing matches. */
    public List<Event> getEvents() {
        return events;
    }

    /** The workdays among the {@link #getEvents() events}, with their work modes. */
    public List<Workday> getWorkdays() {
        return events.stream().filter(event -> event.kind() == EventKind.ON_SITE || event.kind() == EventKind.REMOTE)
                .map(event -> new Workday(event.date(),
                        event.kind() == EventKind.ON_SITE ? WorkMode.ON_SITE : WorkMode.REMOTE)).toList();
    }

    private static List<Event> selectEvents(CalendarExportRequest period, WorkdayFilter filter,
            Set<EventCategory> categories) {
        PlanningHorizon horizon = period.getHorizon();
        WorkSchedule schedule = categories.contains(EventCategory.WORK_SCHEDULE) ? period.getHybridCycle().orElse(null)
                : null;
        List<Event> selected = new ArrayList<>();
        LocalDate end = period.getEndExclusive();
        for (LocalDate date = period.getFirstPlannedDate(); date.isBefore(end); date = date.plusDays(1)) {
            CalendarOverlay.DayStatus status = period.getOverlay().statusOf(date, horizon);
            Optional<String> holiday = status.holiday().map(Holiday::name)
                    .filter(name -> categories.contains(EventCategory.HOLIDAYS));
            Optional<String> companyDay = status.companyDay().map(CompanyDayOff::name)
                    .filter(name -> categories.contains(EventCategory.COMPANY_DAYS_OFF));
            if (holiday.isPresent() || companyDay.isPresent()) {
                selected.add(holiday.isEmpty() ? new Event(date, EventKind.COMPANY_DAY_OFF, companyDay.get())
                        : companyDay.isEmpty() ? new Event(date, EventKind.HOLIDAY, holiday.get())
                        : new Event(date, EventKind.HOLIDAY_AND_COMPANY_DAY_OFF, holiday.get(), companyDay.get()));
                continue;
            }
            if (categories.contains(EventCategory.VACATION)
                    && status.vacation() == CalendarOverlay.VacationDay.CHARGED) {
                selected.add(new Event(date, EventKind.VACATION, ""));
                continue;
            }
            Optional<WorkMode> mode = horizon.workModeOf(date, schedule).filter(filter::includes);
            if (mode.isPresent()) {
                selected.add(new Event(date, mode.get() == WorkMode.ON_SITE ? EventKind.ON_SITE : EventKind.REMOTE, ""));
            }
        }
        return selected;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof ICalendarExportRequest that && period.equals(that.period) && filter == that.filter
                && categories.equals(that.categories);
    }

    @Override
    public int hashCode() {
        return Objects.hash(period, filter, categories);
    }

    @Override
    public String toString() {
        return "ICalendarExportRequest[" + getPeriodTitle() + ", " + filter + ", " + categories + "]";
    }
}
