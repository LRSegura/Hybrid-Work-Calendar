package com.github.lrsegura.hybridworkcalendar.export;

import java.util.List;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The printed description of a schedule: what repeats, then its reference, in two lines in the
 * document's language, with ISO-8601 dates; or, for a schedule that is not hybrid, only its work
 * mode, in one line. It is formatted from the schedule alone, never from a label of the window.
 */
final class ScheduleDescription {

    private static final int DAYS_PER_WEEK = 7;

    private ScheduleDescription() {
    }

    /**
     * Describes a schedule in a language.
     *
     * @return the cycle line, then the reference line of a hybrid cycle
     */
    static List<String> lines(WorkSchedule schedule, Messages messages) {
        return switch (schedule.getType()) {
            case WEEKLY -> List.of(
                    messages.format("pdf.schedule.weekly", messages.plural("cycle.remoteWeeks", schedule.getRemoteWeeks()),
                            messages.plural("cycle.onSiteWeeks", schedule.getOnSiteWeeks())),
                    messages.format("pdf.reference.weekly", schedule.getReferenceWeekStart().toString()));
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> List.of(
                    messages.format("pdf.schedule.singleDay", WorkSchedule.SINGLE_DAY_RECURRENCE_WEEKS,
                            messages.dayName(schedule.getOnSiteDay())),
                    messages.format("pdf.reference.singleDay", messages.dayName(schedule.getOnSiteDay()),
                            schedule.getReferenceOnSiteDate().toString(), schedule.getReferenceWeekStart().toString(),
                            WorkSchedule.SINGLE_DAY_RECURRENCE_WEEKS * DAYS_PER_WEEK));
            case FULLY_ON_SITE -> List.of(messages.text("pdf.schedule.fullyOnSite"));
            case FULLY_REMOTE -> List.of(messages.text("pdf.schedule.fullyRemote"));
        };
    }
}
