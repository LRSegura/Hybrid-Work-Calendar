package com.github.lrsegura.hybridworkcalendar.ui;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.RegisteredDay;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis;
import com.github.lrsegura.hybridworkcalendar.imports.ImportSource;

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
     * Shows the public holidays and company days off to edit.
     *
     * @param holidays the registered days of both categories
     * @param proposed the date the entry fields show first, in the month the calendar shows, whose year
     *                 an import proposes; nothing is registered by it
     * @param saver    saves the edited collection when the user applies it
     * @param analyzer reads the calendars the user imports from
     */
    void manageHolidays(Messages messages, HolidayCalendar holidays, LocalDate proposed, HolidaySaver saver,
            ImportAnalyzer analyzer);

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

    /**
     * Reads a calendar in the background, without changing anything, and tells the outcome on the
     * Event Dispatch Thread.
     */
    @FunctionalInterface
    interface ImportAnalyzer {

        /**
         * Reads a calendar.
         *
         * @param cancelled becomes true, on any thread, when the outcome is no longer wanted; it may
         *                  be told all the same
         */
        void analyze(ImportSource source, int firstYear, int lastYear, BooleanSupplier cancelled,
                Consumer<ImportAnalysis> onAnalyzed, Consumer<Localizable> onFailed);
    }

    /** Lets the user import days into the manager. */
    @FunctionalInterface
    interface DayImporter {

        /**
         * Shows the import dialog.
         *
         * @param category   the category proposed for the days
         * @param registered the days in the manager now, which no import changes
         * @param year       the year proposed
         * @return the days the user chose, or an empty list if they cancelled
         */
        List<RegisteredDay> importDays(DayCategory category, HolidayCalendar registered, int year);
    }
}
