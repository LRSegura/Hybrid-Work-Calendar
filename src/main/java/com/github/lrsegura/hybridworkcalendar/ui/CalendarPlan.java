package com.github.lrsegura.hybridworkcalendar.ui;

import java.time.LocalDate;
import java.util.Objects;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;

/**
 * What a calendar view shows and allows for the planner, the same for the monthly and the annual
 * view.
 *
 * @param overlay       the holidays and the vacation to mark
 * @param selectable    true in the vacation planner, where a click chooses a date and not a week
 * @param selectedStart the vacation start to outline, or null for none
 */
record CalendarPlan(CalendarOverlay overlay, boolean selectable, LocalDate selectedStart) {

    /** Nothing marked, and no date selection. */
    static final CalendarPlan NONE = new CalendarPlan(CalendarOverlay.NONE, false, null);

    CalendarPlan {
        Objects.requireNonNull(overlay, "Overlay must not be null.");
    }

    /** Whether a vacation can start on a date: only then the date reacts to the pointer. */
    boolean canStartOn(LocalDate date) {
        return selectable && overlay.holidays().isWorkingDay(date);
    }
}
