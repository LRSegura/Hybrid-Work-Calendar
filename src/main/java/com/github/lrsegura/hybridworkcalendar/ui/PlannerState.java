package com.github.lrsegura.hybridworkcalendar.ui;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

import com.github.lrsegura.hybridworkcalendar.config.StoredPlanner;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon;
import com.github.lrsegura.hybridworkcalendar.domain.VacationCalculator;
import com.github.lrsegura.hybridworkcalendar.domain.VacationOutcome;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * The state of the vacation planner (RF-17), without components: the holidays and the plan the
 * file holds, and the simulation of this session. The simulation and the saved plan are separate:
 * changing one never changes the other. Everything calculated follows from them, the holidays and
 * the active schedule, and is calculated again whenever one of these changes, so no result is ever
 * out of date.
 *
 * <p>The current date is one of the things they depend on (RF-25). The saved plan may have started,
 * and keeps its dates until the user replaces or deletes it. A simulation that is not the saved plan
 * is a new vacation, which cannot start on a past date: one whose start passes stays as typed, and
 * has no result.
 *
 * <p>It is used on the Event Dispatch Thread only.
 */
final class PlannerState {

    private HolidayCalendar holidays;
    private VacationRequest saved;
    /** True while the file holds vacation entries that could not be read. */
    private boolean unreadablePlan;
    private WorkSchedule schedule;
    private PlanningHorizon horizon;

    private boolean draftStarted;
    private LocalDate draftStart;
    /** The number of days typed, or null while the text is not a valid number of days. */
    private Integer draftDays = VacationRequest.DEFAULT_DAYS;

    private VacationOutcome savedOutcome;
    private VacationOutcome draftOutcome;

    PlannerState(StoredPlanner stored, PlanningHorizon horizon) {
        this.horizon = Objects.requireNonNull(horizon, "Horizon must not be null.");
        this.holidays = stored.holidays();
        this.saved = stored.vacation().orElse(null);
        this.unreadablePlan = stored.vacationWarning().isPresent();
        recalculate();
    }

    private void recalculate() {
        savedOutcome = saved == null ? null : VacationCalculator.calculate(saved, holidays, schedule, horizon);
        draftOutcome = getDraftRequest().map(request -> isDraftSaved() ? savedOutcome
                : VacationCalculator.calculateNew(request, holidays, schedule, horizon)).orElse(null);
    }

    // ---- Saved state and what it depends on ------------------------------------------------

    HolidayCalendar getHolidays() {
        return holidays;
    }

    /** Takes the holidays the file holds now; both vacations are calculated again with them. */
    void setHolidays(HolidayCalendar holidays) {
        this.holidays = Objects.requireNonNull(holidays, "Holidays must not be null.");
        recalculate();
    }

    PlanningHorizon getHorizon() {
        return horizon;
    }

    /** Takes the current date. Nothing is moved to it, and nothing is saved. */
    void setHorizon(PlanningHorizon horizon) {
        this.horizon = Objects.requireNonNull(horizon, "Horizon must not be null.");
        recalculate();
    }

    /** The active schedule, or null. */
    WorkSchedule getSchedule() {
        return schedule;
    }

    /** Takes the active schedule, or null; it changes statistics, never dates. */
    void setSchedule(WorkSchedule schedule) {
        this.schedule = schedule;
        recalculate();
    }

    Optional<VacationRequest> getSaved() {
        return Optional.ofNullable(saved);
    }

    Optional<VacationOutcome> getSavedOutcome() {
        return Optional.ofNullable(savedOutcome);
    }

    /** Takes the plan the file holds now, or null once it was deleted. The simulation is kept. */
    void setSaved(VacationRequest saved) {
        this.saved = saved;
        this.unreadablePlan = false;
        recalculate();
    }

    /** Whether the file holds vacation entries, valid or not, that can be deleted and are replaced by a save. */
    boolean hasSavedEntry() {
        return saved != null || unreadablePlan;
    }

    // ---- Simulation ------------------------------------------------------------------------

    /** Starts the simulation of the session from the saved plan, if any; only the first call does. */
    void startDraft() {
        if (!draftStarted) {
            draftStarted = true;
            restoreSaved();
        }
    }

    /** Copies the saved plan, if any, into the simulation. */
    void restoreSaved() {
        if (saved != null) {
            setDraft(saved);
        }
    }

    void setDraft(VacationRequest request) {
        draftStart = request.start();
        draftDays = request.days();
        recalculate();
    }

    LocalDate getDraftStart() {
        return draftStart;
    }

    /** Sets the start, or null for none. */
    void setDraftStart(LocalDate start) {
        draftStart = start;
        recalculate();
    }

    /** The number of days, or null while the text is not valid. */
    Integer getDraftDays() {
        return draftDays;
    }

    void setDraftDays(Integer days) {
        if (days != null && !VacationRequest.isValidDayCount(days)) {
            throw new IllegalArgumentException("Not a valid number of vacation days: " + days + ".");
        }
        draftDays = days;
        recalculate();
    }

    /** The simulated request, or empty without a start or a valid number of days. */
    Optional<VacationRequest> getDraftRequest() {
        return draftStart == null || draftDays == null ? Optional.empty()
                : Optional.of(new VacationRequest(draftStart, draftDays));
    }

    Optional<VacationOutcome> getDraftOutcome() {
        return Optional.ofNullable(draftOutcome);
    }

    boolean isDraftSaved() {
        return saved != null && getDraftRequest().equals(Optional.of(saved));
    }

    // ---- Presentation ----------------------------------------------------------------------

    /**
     * The holidays and the valid vacation of a mode: the simulation in the planner, the saved plan
     * otherwise. They never show together, and an invalid or completed one is not shown at all.
     */
    CalendarOverlay overlay(PlanningMode mode) {
        VacationOutcome outcome = mode == PlanningMode.VACATION_PLANNER ? draftOutcome : savedOutcome;
        return new CalendarOverlay(holidays, outcome instanceof VacationResult result && !result.isCompleted(horizon)
                ? Optional.of(result) : Optional.empty());
    }

    CalendarPlan calendarPlan(PlanningMode mode) {
        boolean planning = mode == PlanningMode.VACATION_PLANNER;
        CalendarOverlay overlay = overlay(mode);
        LocalDate start = planning && draftStart != null && horizon.includes(draftStart)
                && holidays.isWorkingDay(draftStart) ? draftStart : null;
        return new CalendarPlan(overlay, planning, start);
    }
}
