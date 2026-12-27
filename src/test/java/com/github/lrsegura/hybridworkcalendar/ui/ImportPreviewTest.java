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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.RegisteredDay;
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
    @DisplayName("A name that is not valid is out until it is corrected, on all its dates at once; it competes all along")
    void corrections() {
        String wrong = "x".repeat(121);
        ImportPreview preview = preview(DayCategory.PUBLIC_HOLIDAY, HolidayCalendar.of(List.of(new Holiday(may(4), "Mine"))),
                new Candidate(may(1), wrong), new Candidate(may(2), "Fine"), new Candidate(may(2), wrong),
                new Candidate(may(3), "two\nlines"), new Candidate(may(4), wrong));
        ImportPreview.Row first = preview.getRows().getFirst();
        assertAll(
                () -> assertEquals(List.of(Status.INVALID_NAME, Status.CHOICE, Status.INVALID_NAME, Status.INVALID_NAME, Status.CONFLICT),
                        statuses(preview)),
                () -> assertEquals(List.of(), preview.getSelectedDays()),
                () -> assertFalse(preview.correctName(first, "still\nwrong")),
                () -> assertFalse(preview.correctName(preview.getRows().get(1), "Fine names stay")),
                () -> assertTrue(preview.correctName(first, " Short ")),
                () -> assertEquals(List.of(Status.NEW, Status.CHOICE, Status.CHOICE, Status.INVALID_NAME, Status.CONFLICT),
                        statuses(preview)),
                () -> assertEquals(List.of(new Holiday(may(1), "Short")), preview.getSelectedDays()));
    }

    private static RegisteredDay day(DayCategory category, int day, String name) {
        return RegisteredDay.of(category, may(day), name);
    }

    @ParameterizedTest
    @EnumSource(DayCategory.class)
    @DisplayName("A valid name beside one that is not is selected neither at first nor by Select all new, only by the user")
    void validBesideInvalid(DayCategory category) {
        for (String wrong : List.of("x".repeat(121), "\nCompany event\n", "two\nlines")) {
            ImportPreview preview = preview(category, HolidayCalendar.empty(), new Candidate(may(1), "Company event"),
                    new Candidate(may(1), wrong), new Candidate(may(2), "Other"));
            preview.selectAllNew();
            assertEquals(List.of(day(category, 2, "Other")), preview.getSelectedDays());
            preview.setSelected(preview.getRows().get(1), true);
            assertAll(
                    () -> assertEquals(List.of(Status.CHOICE, Status.INVALID_NAME, Status.NEW), statuses(preview)),
                    () -> assertFalse(preview.getRows().get(1).isSelected(), "not valid"));
            preview.setSelected(preview.getRows().get(0), true);
            assertEquals(List.of(day(category, 1, "Company event"), day(category, 2, "Other")), preview.getSelectedDays());
        }
    }

    @Test
    @DisplayName("Correcting one of two wrong names leaves the choice open; correcting both to the same name closes it")
    void correctionsOfOneDate() {
        ImportPreview preview = preview(DayCategory.PUBLIC_HOLIDAY, HolidayCalendar.empty(),
                new Candidate(may(1), "one\n"), new Candidate(may(1), "two\n"));
        ImportPreview.Row first = preview.getRows().get(0);
        ImportPreview.Row second = preview.getRows().get(1);
        assertTrue(preview.correctName(first, "Same"));
        preview.selectAllNew();
        assertAll(
                () -> assertEquals(List.of(Status.CHOICE, Status.INVALID_NAME), statuses(preview)),
                () -> assertEquals(List.of(), preview.getSelectedDays()));
        assertTrue(preview.correctName(second, "Same"));
        assertAll(
                () -> assertEquals(List.of(Status.NEW, Status.NEW), statuses(preview)),
                () -> assertEquals(List.of(new Holiday(may(1), "Same")), preview.getSelectedDays()));
        // It was selected as the only name, not chosen between two.
        assertTrue(preview.correctName(second, "Different"));
        assertAll(
                () -> assertEquals(List.of(Status.CHOICE, Status.CHOICE), statuses(preview)),
                () -> assertEquals(List.of(), preview.getSelectedDays()));
    }

    @Test
    @DisplayName("A correction neither changes nor makes a choice: the chosen name stays, and the corrected one is not selected")
    void correctionsKeepTheChoice() {
        ImportPreview preview = preview(DayCategory.COMPANY_DAY_OFF, HolidayCalendar.empty(),
                new Candidate(may(1), "Fine"), new Candidate(may(1), "wrong\n"), new Candidate(may(1), "worse\n"));
        ImportPreview.Row fine = preview.getRows().get(0);
        ImportPreview.Row wrong = preview.getRows().get(1);
        preview.setSelected(fine, true);
        assertTrue(preview.correctName(wrong, "Short"));
        assertEquals(List.of(new CompanyDayOff(may(1), "Fine")), preview.getSelectedDays());
        // What was chosen was the other text.
        preview.setSelected(wrong, true);
        assertTrue(preview.correctName(wrong, "Shorter"));
        assertEquals(List.of(), preview.getSelectedDays());
        preview.setSelected(wrong, true);
        assertTrue(preview.correctName(wrong, " Shorter "), "the same name");
        assertEquals(List.of(new CompanyDayOff(may(1), "Shorter")), preview.getSelectedDays());
        preview.setSelected(fine, true);
        assertTrue(preview.correctName(wrong, "Fine"));
        assertTrue(preview.correctName(preview.getRows().get(2), "Fine"));
        assertAll(
                () -> assertEquals(List.of(Status.NEW, Status.NEW, Status.NEW), statuses(preview)),
                () -> assertEquals(List.of(new CompanyDayOff(may(1), "Fine")), preview.getSelectedDays()));
    }

    @Test
    @DisplayName("Line breaks around a name are not removed by themselves; a correction may be the name without them, or none")
    void lineBreaksAround() {
        ImportPreview preview = preview(DayCategory.PUBLIC_HOLIDAY, HolidayCalendar.of(List.of(new CompanyDayOff(may(1), "Mine"),
                new Holiday(may(3), "Closing"))), new Candidate(may(1), "\nClosing\n"), new Candidate(may(2), "\n"),
                new Candidate(may(3), "\nClosing"));
        assertAll(
                () -> assertEquals(List.of(Status.INVALID_NAME, Status.INVALID_NAME, Status.CONFLICT), statuses(preview)),
                () -> assertEquals("Closing", preview.getRows().getFirst().name()),
                () -> assertEquals(List.of(), preview.getSelectedDays()),
                () -> assertTrue(preview.getOther(may(1)).isPresent(), "independent"));
        assertTrue(preview.correctName(preview.getRows().get(0), "Closing"));
        assertTrue(preview.correctName(preview.getRows().get(1), ""));
        assertEquals(List.of(new Holiday(may(1), "Closing"), new Holiday(may(2), "")), preview.getSelectedDays());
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
