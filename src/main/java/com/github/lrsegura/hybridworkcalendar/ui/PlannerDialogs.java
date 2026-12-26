package com.github.lrsegura.hybridworkcalendar.ui;

import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** The dialogs of the vacation planner, on the Event Dispatch Thread. Tests answer them without windows. */
interface PlannerDialogs {

    /**
     * Asks whether to replace the saved plan with the simulation.
     *
     * @param readable false if the file holds vacation entries that are not a valid plan
     */
    boolean confirmReplacePlan(Messages messages, boolean readable);

    /** Asks whether to delete the saved plan. */
    boolean confirmDeletePlan(Messages messages);

    /**
     * Shows the holidays to edit.
     *
     * @param holidays the registered holidays
     * @param proposed the date the entry fields show first; nothing is registered by it
     * @param saver    saves the edited collection when the user applies it
     */
    void manageHolidays(Messages messages, HolidayCalendar holidays, LocalDate proposed, HolidaySaver saver);

    /**
     * Shows the search for the best dates.
     *
     * @param days   the vacation days to spend
     * @param first  the first possible start shown first
     * @param last   the last possible start shown first
     * @param inputs the registered holidays and the active schedule now
     * @return the vacation the user chose, or empty if they cancelled
     */
    Optional<VacationRequest> findBestDates(Messages messages, int days, LocalDate first, LocalDate last,
            Supplier<VacationSearchPanel.Inputs> inputs);

    /** Saves holidays in the background and tells the outcome on the Event Dispatch Thread. */
    @FunctionalInterface
    interface HolidaySaver {

        void save(HolidayCalendar holidays, Runnable onSaved, Consumer<Localizable> onFailed);
    }
}
