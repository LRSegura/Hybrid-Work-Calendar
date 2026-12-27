package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis.Candidate;
import com.github.lrsegura.hybridworkcalendar.ui.ImportPreview.Status;

/** RF-21: what an import may add to the days already in the manager. */
class ImportPreviewTest {

    private static LocalDate may(int day) {
        return LocalDate.of(2027, 5, day);
    }

    private static ImportPreview preview(DayCategory category, HolidayCalendar registered, Candidate... candidates) {
        return new ImportPreview(new ImportAnalysis(List.of(candidates), candidates.length, 0, 0, 0, List.of()), category, registered);
    }

    private static List<Status> statuses(ImportPreview preview) {
        return preview.getRows().stream().map(ImportPreview.Row::status).toList();
    }

    @Test
    @DisplayName("New dates are selected; registered ones never, whatever their name; the other category is only told")
    void statuses() {
        HolidayCalendar registered = HolidayCalendar.of(List.of(new Holiday(may(2), "Same"), new Holiday(may(3), "Mine"),
                new CompanyDayOff(may(1), "Closing")));
        ImportPreview holidays = preview(DayCategory.PUBLIC_HOLIDAY, registered, new Candidate(may(1), "New"),
                new Candidate(may(2), "Same"), new Candidate(may(3), "Theirs"));
        holidays.setSelected(holidays.getRows().get(1), true);
        holidays.setSelected(holidays.getRows().get(2), true);
        ImportPreview company = preview(DayCategory.COMPANY_DAY_OFF, registered, new Candidate(may(1), "x"), new Candidate(may(2), "Same"));
        assertAll(
                () -> assertEquals(List.of(Status.NEW, Status.DUPLICATE, Status.CONFLICT), statuses(holidays)),
                () -> assertEquals(List.of(new Holiday(may(1), "New")), holidays.getSelectedDays()),
                () -> assertTrue(holidays.getOther(may(1)).isPresent()),
                () -> assertEquals(List.of(Status.CONFLICT, Status.NEW), statuses(company)),
                () -> assertEquals(List.of(new CompanyDayOff(may(2), "Same")), company.getSelectedDays()));
    }

    @Test
    @DisplayName("Of several names for a date none is selected at first, and at most one can be")
    void competingNames() {
        ImportPreview preview = preview(DayCategory.PUBLIC_HOLIDAY, HolidayCalendar.empty(),
                new Candidate(may(1), "One"), new Candidate(may(1), "Two"), new Candidate(may(2), ""));
        assertAll(
                () -> assertEquals(List.of(Status.CHOICE, Status.CHOICE, Status.NEW), statuses(preview)),
                () -> assertEquals(1, preview.countSelected()));
        preview.setSelected(preview.getRows().get(0), true);
        preview.setSelected(preview.getRows().get(1), true);
        preview.selectAllNew();
        assertEquals(List.of(new Holiday(may(1), "Two"), new Holiday(may(2), "")), preview.getSelectedDays());
        preview.clearSelection();
        assertEquals(List.of(), preview.getSelectedDays());
        preview.selectAllNew();
        assertEquals(List.of(new Holiday(may(2), "")), preview.getSelectedDays());
    }

    @Test
    @DisplayName("A name that is not valid is out until it is corrected, on all its dates at once; it may then compete")
    void corrections() {
        String wrong = "x".repeat(121);
        ImportPreview preview = preview(DayCategory.PUBLIC_HOLIDAY, HolidayCalendar.of(List.of(new Holiday(may(4), "Mine"))),
                new Candidate(may(1), wrong), new Candidate(may(2), "Fine"), new Candidate(may(2), wrong),
                new Candidate(may(3), "two\nlines"), new Candidate(may(4), wrong));
        ImportPreview.Row first = preview.getRows().getFirst();
        assertAll(
                () -> assertEquals(List.of(Status.INVALID_NAME, Status.NEW, Status.INVALID_NAME, Status.INVALID_NAME, Status.CONFLICT),
                        statuses(preview)),
                () -> assertEquals(List.of(new Holiday(may(2), "Fine")), preview.getSelectedDays()),
                () -> assertFalse(preview.correctName(first, "still\nwrong")),
                () -> assertFalse(preview.correctName(preview.getRows().get(1), "Fine names stay")),
                () -> assertTrue(preview.correctName(first, " Short ")),
                () -> assertEquals(List.of(Status.NEW, Status.CHOICE, Status.CHOICE, Status.INVALID_NAME, Status.CONFLICT),
                        statuses(preview)),
                () -> assertEquals(List.of(new Holiday(may(1), "Short"), new Holiday(may(2), "Fine")), preview.getSelectedDays()));
    }

    @Test
    @DisplayName("Twenty thousand dates are selected and cleared without delay")
    void large() {
        Candidate[] many = IntStream.range(0, 3650).boxed().flatMap(day -> Stream.of("a", "b", "c", "d", "e")
                .map(name -> new Candidate(LocalDate.of(2027, 1, 1).plusDays(day), name))).toArray(Candidate[]::new);
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            ImportPreview preview = preview(DayCategory.PUBLIC_HOLIDAY, HolidayCalendar.empty(), many);
            preview.selectAllNew();
            preview.clearSelection();
            assertEquals(18_250, preview.count(Status.CHOICE));
        });
    }
}
