package com.github.lrsegura.hybridworkcalendar.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** RF-17, VP-01: holidays and the working-day predicate. */
class HolidayCalendarTest {

    private static final LocalDate THURSDAY = LocalDate.of(2027, 1, 21);

    @ParameterizedTest(name = "{0} without holidays: {1}")
    @CsvSource({"2027-01-17,false", "2027-01-18,true", "2027-01-19,true", "2027-01-20,true", "2027-01-21,true",
            "2027-01-22,true", "2027-01-23,false", "2028-02-29,true"})
    @DisplayName("VP-01 Monday to Friday are working days, Saturday and Sunday are not")
    void weekdays(LocalDate date, boolean working) {
        assertEquals(working, HolidayCalendar.empty().isWorkingDay(date));
    }

    @Test
    @DisplayName("VP-01 a holiday is not a working day, on a weekday, a weekend or a leap day")
    void holidays() {
        LocalDate sunday = LocalDate.of(2027, 1, 17);
        LocalDate leapDay = LocalDate.of(2028, 2, 29);
        HolidayCalendar calendar = HolidayCalendar.of(List.of(new Holiday(leapDay, ""), new Holiday(THURSDAY, "Example"),
                new Holiday(sunday, "")));
        assertAll(
                () -> assertFalse(calendar.isWorkingDay(THURSDAY)),
                () -> assertFalse(calendar.isWorkingDay(leapDay)),
                () -> assertFalse(calendar.isWorkingDay(sunday)),
                () -> assertTrue(calendar.isHoliday(sunday)),
                () -> assertTrue(calendar.isWorkingDay(sunday.plusDays(1)), "a weekend holiday is not moved"),
                () -> assertTrue(calendar.isWorkingDay(THURSDAY.plusYears(1)), "a holiday does not repeat"),
                () -> assertEquals(Optional.of(new Holiday(THURSDAY, "Example")), calendar.find(THURSDAY)),
                () -> assertEquals(List.of(sunday, THURSDAY, leapDay),
                        calendar.getHolidays().stream().map(Holiday::date).toList()));
    }

    @Test
    @DisplayName("VP-01 two holidays on one date are refused, whatever their names")
    void duplicates() {
        assertThrows(IllegalArgumentException.class, () -> HolidayCalendar.of(
                List.of(new Holiday(THURSDAY, "One"), new Holiday(THURSDAY, "Two"))));
    }

    @Test
    @DisplayName("VP-01 the calendar keeps its own copy and tells no date or name in its text")
    void immutable() {
        List<Holiday> source = new ArrayList<>(List.of(new Holiday(THURSDAY, "Private")));
        HolidayCalendar calendar = HolidayCalendar.of(source);
        source.clear();
        assertAll(
                () -> assertTrue(calendar.isHoliday(THURSDAY)),
                () -> assertThrows(UnsupportedOperationException.class, () -> calendar.getHolidays().clear()),
                () -> assertEquals(HolidayCalendar.of(List.of(new Holiday(THURSDAY, "Private"))), calendar),
                () -> assertEquals("HolidayCalendar[1 holidays, 0 company days off]", calendar.toString()));
    }

    @Test
    @DisplayName("VP-01 names are trimmed, may be empty and are measured in code points")
    void names() {
        String longest = "\uD83C\uDF89".repeat(Holiday.MAX_NAME_LENGTH);
        assertAll(
                () -> assertEquals("Año Nuevo", new Holiday(THURSDAY, "  Año Nuevo \n").name()),
                () -> assertEquals("", new Holiday(THURSDAY, "   ").name()),
                () -> assertEquals(longest, new Holiday(THURSDAY, longest).name()),
                () -> assertThrows(IllegalArgumentException.class, () -> new Holiday(THURSDAY, longest + "x")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"two\nlines", "carriage\rreturn", "a\tb", "nul\u0000l", "line\u2028separator", "half \uD83C pair"})
    @DisplayName("VP-01 names with line breaks or control characters are refused without quoting them")
    void forbiddenNames(String name) {
        IllegalArgumentException refused =
                assertThrows(IllegalArgumentException.class, () -> new Holiday(THURSDAY, name));
        assertFalse(refused.getMessage().contains(name));
    }

    @Test
    @DisplayName("VP-02 holidays are limited to the years 0001 to 9999")
    void supportedDates() {
        assertAll(
                () -> assertEquals(PlannerDates.FIRST, new Holiday(PlannerDates.FIRST, "").date()),
                () -> assertEquals(PlannerDates.LAST, new Holiday(PlannerDates.LAST, "").date()),
                () -> assertThrows(IllegalArgumentException.class, () -> new Holiday(PlannerDates.FIRST.minusDays(1), "")),
                () -> assertThrows(IllegalArgumentException.class, () -> new Holiday(PlannerDates.LAST.plusDays(1), "")),
                () -> assertThrows(NullPointerException.class, () -> new Holiday(null, "")));
    }

    @Test
    @DisplayName("RF-22: both categories in one calendar, a date in either or both, and one rule for working days")
    void categories() {
        LocalDate both = LocalDate.of(2027, 12, 24);
        LocalDate company = LocalDate.of(2027, 12, 23);
        HolidayCalendar calendar = HolidayCalendar.of(List.of(new CompanyDayOff(both, "Closing"), new Holiday(both, "Eve"),
                new CompanyDayOff(company, "")));
        assertAll(
                () -> assertEquals(List.of(new Holiday(both, "Eve")), calendar.getHolidays()),
                () -> assertEquals(List.of(new CompanyDayOff(company, ""), new CompanyDayOff(both, "Closing")), calendar.getCompanyDays()),
                () -> assertTrue(calendar.isHoliday(both) && calendar.isCompanyDay(both)),
                () -> assertFalse(calendar.isHoliday(company)),
                () -> assertFalse(calendar.isWorkingDay(company) || calendar.isWorkingDay(both)),
                () -> assertTrue(calendar.isWorkingDay(LocalDate.of(2027, 12, 22))),
                () -> assertTrue(HolidayCalendar.of(List.of(new Holiday(both, ""))).hashCode() != 0),
                () -> assertFalse(HolidayCalendar.of(List.of(new Holiday(both, ""))).equals(
                        HolidayCalendar.of(List.of(new CompanyDayOff(both, "")))), "the category is part of what is registered"),
                () -> assertThrows(IllegalArgumentException.class, () -> HolidayCalendar.of(
                        List.of(new CompanyDayOff(both, "a"), new CompanyDayOff(both, "b")))),
                () -> assertThrows(IllegalArgumentException.class, () -> new CompanyDayOff(both, "x".repeat(121))));
    }
}
