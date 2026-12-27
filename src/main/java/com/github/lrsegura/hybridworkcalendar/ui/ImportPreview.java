package com.github.lrsegura.hybridworkcalendar.ui;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.RegisteredDay;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis;

/**
 * The dates a calendar offers for one category, compared with the days already in the manager, and
 * which of them the user wants (RF-21), without components. An import only adds: what is registered
 * always stays as it is, and a date gets at most one of the names the calendar has for it.
 */
final class ImportPreview {

    /** What can be done with a date. */
    enum Status {
        /** Not registered in the category: selected at first. */
        NEW,
        /** Not registered, and the calendar has several names for it: the user chooses one, or none. */
        CHOICE,
        /** Registered in the category with the same name. */
        DUPLICATE,
        /** Registered in the category with another name, which stays. */
        CONFLICT,
        /** Not registered, but the name is too long or not on one line: the user corrects it, or leaves the date out. */
        INVALID_NAME
    }

    /** One line of the preview. */
    static final class Row {

        private final LocalDate date;
        private final boolean correctable;
        private String name;
        private Status status;
        private boolean selected;

        private Row(LocalDate date, String name) {
            this.date = date;
            this.name = name;
            this.correctable = !Holiday.isValidName(name);
        }

        LocalDate date() {
            return date;
        }

        /** The name in the calendar, or the one the user corrected it to. */
        String name() {
            return name;
        }

        Status status() {
            return status;
        }

        boolean isSelected() {
            return selected;
        }

        boolean isSelectable() {
            return status == Status.NEW || status == Status.CHOICE;
        }

        /** Whether the user can change the name: only one that is not valid as it came. */
        boolean isCorrectable() {
            return correctable && status != Status.CONFLICT;
        }
    }

    private final DayCategory category;
    private final HolidayCalendar registered;
    private final List<Row> rows;

    /**
     * Creates the preview.
     *
     * @param category   what the dates are to be registered as
     * @param registered the days in the manager now, those not applied yet included
     */
    ImportPreview(ImportAnalysis analysis, DayCategory category, HolidayCalendar registered) {
        this.category = Objects.requireNonNull(category, "Category must not be null.");
        this.registered = Objects.requireNonNull(registered, "Registered days must not be null.");
        this.rows = analysis.candidates().stream().map(candidate -> new Row(candidate.date(), candidate.name())).toList();
        updateStatus();
        selectAllNew();
    }

    private void updateStatus() {
        Map<LocalDate, Set<String>> names = new HashMap<>();
        for (Row row : rows) {
            if (Holiday.isValidName(row.name)) {
                names.computeIfAbsent(row.date, date -> new HashSet<>()).add(row.name.strip());
            }
        }
        Set<LocalDate> chosen = new HashSet<>();
        for (Row row : rows) {
            Optional<RegisteredDay> existing = find(category, row.date);
            if (existing.isPresent()) {
                row.status = existing.get().name().equals(row.name.strip()) ? Status.DUPLICATE : Status.CONFLICT;
            } else if (!Holiday.isValidName(row.name)) {
                row.status = Status.INVALID_NAME;
            } else {
                row.status = names.get(row.date).size() > 1 ? Status.CHOICE : Status.NEW;
            }
            // A corrected name may give a date a second one: what was selected stays selected.
            row.selected = row.selected && row.isSelectable() && chosen.add(row.date);
        }
    }

    private Optional<RegisteredDay> find(DayCategory of, LocalDate date) {
        return switch (of) {
            case PUBLIC_HOLIDAY -> registered.find(date).map(RegisteredDay.class::cast);
            case COMPANY_DAY_OFF -> registered.findCompanyDay(date).map(RegisteredDay.class::cast);
        };
    }

    List<Row> getRows() {
        return rows;
    }

    DayCategory getCategory() {
        return category;
    }

    /** The day registered in the category on a date, which an import never changes. */
    Optional<RegisteredDay> getExisting(LocalDate date) {
        return find(category, date);
    }

    /** The day of the other category on a date: a second, independent reason. */
    Optional<RegisteredDay> getOther(LocalDate date) {
        return find(category == DayCategory.PUBLIC_HOLIDAY ? DayCategory.COMPANY_DAY_OFF : DayCategory.PUBLIC_HOLIDAY, date);
    }

    /** Selects a line or not; selecting one leaves out the other names of its date. */
    void setSelected(Row row, boolean selected) {
        if (!row.isSelectable()) {
            return;
        }
        if (selected) {
            rows.stream().filter(other -> other.date.equals(row.date)).forEach(other -> other.selected = false);
        }
        row.selected = selected;
    }

    /** Selects every new date; those with several names are left for the user to choose. */
    void selectAllNew() {
        selectNew(rows);
    }

    private void selectNew(List<Row> among) {
        Set<LocalDate> chosen = new HashSet<>();
        rows.stream().filter(Row::isSelected).forEach(row -> chosen.add(row.date));
        among.stream().filter(row -> row.status == Status.NEW && chosen.add(row.date)).forEach(row -> row.selected = true);
    }

    void clearSelection() {
        rows.forEach(row -> row.selected = false);
    }

    /**
     * Corrects a name that was not valid, on every date where the calendar has it, and selects
     * the dates this makes new.
     *
     * @return false, changing nothing, if the name is not valid either
     */
    boolean correctName(Row corrected, String name) {
        if (!corrected.isCorrectable() || !Holiday.isValidName(name)) {
            return false;
        }
        String previous = corrected.name;
        List<Row> changed = new ArrayList<>();
        for (Row row : rows) {
            if (row.isCorrectable() && row.name.equals(previous)) {
                row.name = name.strip();
                changed.add(row);
            }
        }
        updateStatus();
        selectNew(changed);
        return true;
    }

    int count(Status status) {
        return Math.toIntExact(rows.stream().filter(row -> row.status == status).count());
    }

    /** The dates the calendar offers, each once however many names it has. */
    int countDates() {
        return Math.toIntExact(rows.stream().map(Row::date).distinct().count());
    }

    /** The dates that have a line with a status, each once. */
    int countDates(Status status) {
        return Math.toIntExact(rows.stream().filter(row -> row.status == status).map(Row::date).distinct().count());
    }

    int countSelected() {
        return Math.toIntExact(rows.stream().filter(Row::isSelected).count());
    }

    /** The days to add, at most one for a date. */
    List<RegisteredDay> getSelectedDays() {
        return rows.stream().filter(Row::isSelected).map(row -> RegisteredDay.of(category, row.date, row.name)).toList();
    }
}
