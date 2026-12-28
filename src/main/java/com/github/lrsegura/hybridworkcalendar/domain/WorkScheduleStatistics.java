package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntFunction;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.VacationDay;

/**
 * The working days a hybrid cycle plans in a month or a year, by work mode (RF-26). A date counts if
 * it is in the period, the cycle gives it a work mode as of the current date, it is a working day,
 * and no vacation day is spent on it. It looks at what is planned, not at what was worked.
 *
 * <p>A week goes from Sunday to Saturday and is counted once, by the dates of it that count in the
 * period: as on-site if any of them is, and as remote otherwise. A week that belongs to two months
 * can so be counted in both, and differently, but only once in their year.
 *
 * @param onSiteDays  dates that count and are on-site
 * @param remoteDays  dates that count and are remote
 * @param onSiteWeeks weeks with an on-site date that counts, which may have remote ones too
 * @param remoteWeeks weeks with remote dates that count and no on-site one
 */
public record WorkScheduleStatistics(int onSiteDays, int remoteDays, int onSiteWeeks, int remoteWeeks) {

    public WorkScheduleStatistics {
        if (onSiteWeeks < 0 || onSiteWeeks > onSiteDays || onSiteDays > 0 && onSiteWeeks == 0
                || remoteWeeks < 0 || remoteWeeks > remoteDays) {
            throw new IllegalArgumentException("Not the weeks of these days: " + onSiteDays + " on-site in " + onSiteWeeks
                    + ", " + remoteDays + " remote in " + remoteWeeks + ".");
        }
    }

    /**
     * The statistics of a month, without the dates of other months in its first and last weeks.
     *
     * @param schedule the active schedule, or null
     * @param horizon  the current date
     * @param overlay  the registered days, and the vacation whose days do not count
     * @return the statistics, or empty without an active hybrid cycle, which is not the same as zero
     */
    public static Optional<WorkScheduleStatistics> ofMonth(YearMonth month, WorkSchedule schedule,
            PlanningHorizon horizon, CalendarOverlay overlay) {
        return of(month.lengthOfMonth(), month::atDay, schedule, horizon, overlay);
    }

    /** The statistics of a year, from January 1 to December 31; see {@link #ofMonth}. */
    public static Optional<WorkScheduleStatistics> ofYear(Year year, WorkSchedule schedule, PlanningHorizon horizon,
            CalendarOverlay overlay) {
        return of(year.length(), year::atDay, schedule, horizon, overlay);
    }

    /** The dates are numbered from 1, so that none after the period is ever needed. */
    private static Optional<WorkScheduleStatistics> of(int length, IntFunction<LocalDate> dates, WorkSchedule schedule,
            PlanningHorizon horizon, CalendarOverlay overlay) {
        Objects.requireNonNull(horizon, "Horizon must not be null.");
        Objects.requireNonNull(overlay, "Overlay must not be null.");
        if (WorkSchedule.hybridCycleOf(schedule) == null) {
            return Optional.empty();
        }
        int onSiteDays = 0;
        int remoteDays = 0;
        Set<LocalDate> onSiteWeeks = new HashSet<>();
        Set<LocalDate> remoteWeeks = new HashSet<>();
        for (int day = 1; day <= length; day++) {
            LocalDate date = dates.apply(day);
            Optional<WorkMode> mode = horizon.workModeOf(date, schedule);
            if (mode.isEmpty() || !overlay.holidays().isWorkingDay(date)
                    || overlay.statusOf(date, horizon).vacation() == VacationDay.CHARGED) {
                continue;
            }
            if (mode.get() == WorkMode.ON_SITE) {
                onSiteDays++;
                onSiteWeeks.add(WorkSchedule.weekStartOf(date));
            } else {
                remoteDays++;
                remoteWeeks.add(WorkSchedule.weekStartOf(date));
            }
        }
        remoteWeeks.removeAll(onSiteWeeks);
        return Optional.of(new WorkScheduleStatistics(onSiteDays, remoteDays, onSiteWeeks.size(), remoteWeeks.size()));
    }

    /** Every date that counts. */
    public int totalDays() {
        return onSiteDays + remoteDays;
    }

    /**
     * The part of the days that is on-site, in thousandths and rounded, so a percentage with one
     * decimal. The remote part is what is left up to 1000, so that both always add up.
     *
     * @throws IllegalStateException if no date counts
     */
    public int onSiteThousandths() {
        if (totalDays() == 0) {
            throw new IllegalStateException("There are no days to share out.");
        }
        return Math.round(1000f * onSiteDays / totalDays());
    }
}
