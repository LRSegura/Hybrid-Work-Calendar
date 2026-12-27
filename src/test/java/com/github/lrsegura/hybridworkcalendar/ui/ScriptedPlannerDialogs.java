package com.github.lrsegura.hybridworkcalendar.ui;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** Answers the planner's dialogs without windows and records what was asked. Cancels by default. */
final class ScriptedPlannerDialogs implements PlannerDialogs {

    final List<String> asked = new ArrayList<>();
    boolean confirm;
    /** The list to apply in the holiday dialog, or null to cancel it. */
    HolidayCalendar applied;
    String holidayFailure;
    int holidaysSaved;
    LocalDate proposed;
    /** Reads calendars for the import dialog, as the planner gave it. */
    ImportAnalyzer analyzer;
    /** What the user chooses with the search dialog's range and inputs. */
    Function<Search, Optional<VacationRequest>> search = shown -> Optional.empty();

    record Search(int days, LocalDate first, LocalDate last, Supplier<VacationSearchPanel.Inputs> inputs) {
    }

    @Override
    public boolean confirmReplacePlan(Messages messages, boolean readable) {
        asked.add(readable ? "replace" : "replace unreadable");
        return confirm;
    }

    @Override
    public boolean confirmDeletePlan(Messages messages) {
        asked.add("delete");
        return confirm;
    }

    @Override
    public void manageHolidays(Messages messages, HolidayCalendar holidays, LocalDate proposed, HolidaySaver saver,
            ImportAnalyzer analyzer) {
        this.analyzer = analyzer;
        asked.add("holidays");
        this.proposed = proposed;
        if (applied != null) {
            saver.save(applied, () -> holidaysSaved++, reason -> holidayFailure = messages.render(reason));
        }
    }

    @Override
    public Optional<VacationRequest> findBestDates(Messages messages, int days, LocalDate first, LocalDate last,
            Supplier<VacationSearchPanel.Inputs> inputs) {
        asked.add("search");
        return search.apply(new Search(days, first, last, inputs));
    }
}
