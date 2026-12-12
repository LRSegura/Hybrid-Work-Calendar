package com.github.lrsegura.hybridworkcalendar.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CalendarMonthTest {

    private static long countDaysInMonth(CalendarMonth month) {
        return month.getDates().stream().filter(month::isInMonth).count();
    }

    @Nested
    @DisplayName("Grid generation")
    class GridGeneration {

        @ParameterizedTest(name = "T17 {0} shows {1} days of the month in 42 cells")
        @CsvSource({"2024-02, 29", "2027-02, 28"})
        void februaryInLeapAndCommonYears(YearMonth yearMonth, int expectedDays) {
            CalendarMonth month = new CalendarMonth(yearMonth);
            assertAll(
                    () -> assertEquals(CalendarMonth.CELL_COUNT, month.getDates().size()),
                    () -> assertEquals(expectedDays, countDaysInMonth(month)),
                    () -> assertTrue(month.contains(yearMonth.atEndOfMonth())));
        }

        @Test
        @DisplayName("T18 August 2026 starts on Saturday and needs all six rows")
        void monthStartingOnSaturdayUsesSixRows() {
            CalendarMonth month = new CalendarMonth(YearMonth.of(2026, 8));
            assertAll(
                    () -> assertEquals(LocalDate.of(2026, 7, 26), month.getFirstVisibleDay()),
                    () -> assertEquals(LocalDate.of(2026, 8, 1), month.getDate(0, 6)),
                    () -> assertEquals(LocalDate.of(2026, 8, 30), month.getWeekStart(5)),
                    () -> assertEquals(LocalDate.of(2026, 8, 31), month.getDate(5, 1)),
                    () -> assertEquals(LocalDate.of(2026, 9, 5), month.getLastVisibleDay()),
                    () -> assertEquals(31, countDaysInMonth(month)));
        }

        @Test
        @DisplayName("T19 November 2026 starts on Sunday, so the first cell is November 1")
        void monthStartingOnSundayBeginsWithFirstDay() {
            CalendarMonth month = new CalendarMonth(YearMonth.of(2026, 11));
            assertAll(
                    () -> assertEquals(LocalDate.of(2026, 11, 1), month.getFirstVisibleDay()),
                    () -> assertEquals(LocalDate.of(2026, 11, 1), month.getDates().getFirst()),
                    () -> assertEquals(LocalDate.of(2026, 12, 12), month.getLastVisibleDay()),
                    () -> assertEquals(30, countDaysInMonth(month)));
        }

        @Test
        @DisplayName("February 2026 fits in four rows but the grid keeps 42 cells")
        void shortMonthStillHasSixRows() {
            CalendarMonth month = new CalendarMonth(YearMonth.of(2026, 2));
            assertAll(
                    () -> assertEquals(LocalDate.of(2026, 2, 1), month.getFirstVisibleDay()),
                    () -> assertEquals(CalendarMonth.CELL_COUNT, month.getDates().size()),
                    () -> assertEquals(CalendarMonth.WEEK_COUNT, month.getWeekStarts().size()),
                    () -> assertEquals(LocalDate.of(2026, 3, 14), month.getLastVisibleDay()));
        }

        @ParameterizedTest(name = "{0} has {1} days")
        @CsvSource({"2026-04, 30", "2026-12, 31", "2027-01, 31", "2100-02, 28", "2000-02, 29"})
        void showsMonthsOfEveryLength(YearMonth yearMonth, int expectedDays) {
            assertEquals(expectedDays, countDaysInMonth(new CalendarMonth(yearMonth)));
        }

        @Test
        @DisplayName("Every month from 1900 to 2100 has a consistent Sunday-to-Saturday grid")
        void everyMonthHasConsistentGrid() {
            for (YearMonth yearMonth = YearMonth.of(1900, 1);
                 !yearMonth.isAfter(YearMonth.of(2100, 12));
                 yearMonth = yearMonth.plusMonths(1)) {
                assertConsistentGrid(new CalendarMonth(yearMonth));
            }
        }

        private void assertConsistentGrid(CalendarMonth month) {
            YearMonth yearMonth = month.getYearMonth();
            List<LocalDate> dates = month.getDates();
            assertEquals(CalendarMonth.CELL_COUNT, dates.size(), yearMonth::toString);

            for (int index = 0; index < CalendarMonth.CELL_COUNT; index++) {
                LocalDate date = dates.get(index);
                int row = index / CalendarMonth.DAYS_PER_WEEK;
                int column = index % CalendarMonth.DAYS_PER_WEEK;
                if (!date.equals(month.getFirstVisibleDay().plusDays(index))
                        || !date.equals(month.getDate(row, column))
                        || !month.getWeekStart(row).equals(WorkSchedule.weekStartOf(date))
                        || date.getDayOfWeek() != dayOfColumn(column)) {
                    throw new AssertionError("Inconsistent cell " + row + "," + column + " in " + yearMonth);
                }
            }

            assertEquals(DayOfWeek.SUNDAY, month.getFirstVisibleDay().getDayOfWeek(), yearMonth::toString);
            assertEquals(DayOfWeek.SATURDAY, month.getLastVisibleDay().getDayOfWeek(), yearMonth::toString);
            assertTrue(month.getFirstVisibleDay().isAfter(yearMonth.atDay(1).minusDays(7)), yearMonth::toString);
            assertTrue(month.contains(yearMonth.atDay(1)), yearMonth::toString);
            assertTrue(month.contains(yearMonth.atEndOfMonth()), yearMonth::toString);
            assertEquals(yearMonth.lengthOfMonth(), countDaysInMonth(month), yearMonth::toString);
        }

        private DayOfWeek dayOfColumn(int column) {
            return DayOfWeek.SUNDAY.plus(column);
        }

        @Test
        void returnsUnmodifiableLists() {
            CalendarMonth month = new CalendarMonth(YearMonth.of(2026, 12));
            assertAll(
                    () -> assertThrows(UnsupportedOperationException.class,
                            () -> month.getDates().add(LocalDate.of(2027, 1, 1))),
                    () -> assertThrows(UnsupportedOperationException.class,
                            () -> month.getWeekStarts().clear()));
        }

        @Test
        void rejectsOutOfRangeCells() {
            CalendarMonth month = new CalendarMonth(YearMonth.of(2026, 12));
            assertAll(
                    () -> assertThrows(IndexOutOfBoundsException.class, () -> month.getWeekStart(-1)),
                    () -> assertThrows(IndexOutOfBoundsException.class, () -> month.getWeekStart(6)),
                    () -> assertThrows(IndexOutOfBoundsException.class, () -> month.getDate(0, 7)),
                    () -> assertThrows(IndexOutOfBoundsException.class, () -> month.getDate(6, 0)));
        }

        @Test
        void rejectsNullMonth() {
            assertThrows(NullPointerException.class, () -> new CalendarMonth(null));
        }
    }

    @Nested
    @DisplayName("Days and weeks")
    class DaysAndWeeks {

        @Test
        @DisplayName("Adjacent-month days are shown but are not part of the visible month")
        void distinguishesAdjacentMonthDays() {
            CalendarMonth month = new CalendarMonth(YearMonth.of(2026, 12));
            LocalDate previousMonthDay = LocalDate.of(2026, 11, 30);
            LocalDate nextMonthDay = LocalDate.of(2027, 1, 2);
            assertAll(
                    () -> assertTrue(month.contains(previousMonthDay)),
                    () -> assertFalse(month.isInMonth(previousMonthDay)),
                    () -> assertTrue(month.contains(nextMonthDay)),
                    () -> assertFalse(month.isInMonth(nextMonthDay)),
                    () -> assertTrue(month.isInMonth(LocalDate.of(2026, 12, 1))),
                    () -> assertFalse(month.contains(LocalDate.of(2026, 11, 28))),
                    () -> assertFalse(month.contains(LocalDate.of(2027, 1, 10))));
        }

        @ParameterizedTest(name = "{0} is a weekend: {1}")
        @CsvSource({
                "2026-12-13, true",
                "2026-12-14, false",
                "2026-12-16, false",
                "2026-12-18, false",
                "2026-12-19, true"
        })
        void identifiesWeekends(LocalDate date, boolean expected) {
            assertEquals(expected, CalendarMonth.isWeekend(date));
        }

        @Test
        @DisplayName("Weekend cells are exactly the Sunday and Saturday columns")
        void weekendCellsAreFirstAndLastColumns() {
            CalendarMonth month = new CalendarMonth(YearMonth.of(2026, 12));
            for (int row = 0; row < CalendarMonth.WEEK_COUNT; row++) {
                for (int column = 0; column < CalendarMonth.DAYS_PER_WEEK; column++) {
                    boolean expected = column == 0 || column == CalendarMonth.DAYS_PER_WEEK - 1;
                    assertEquals(expected, CalendarMonth.isWeekend(month.getDate(row, column)));
                }
            }
        }

        @Test
        @DisplayName("A week crossing a year boundary has the same identity in both grids")
        void sharedWeekKeepsIdentityAcrossYears() {
            LocalDate sharedWeek = LocalDate.of(2026, 12, 27);
            CalendarMonth december = new CalendarMonth(YearMonth.of(2026, 12));
            CalendarMonth january = new CalendarMonth(YearMonth.of(2027, 1));
            assertAll(
                    () -> assertEquals(sharedWeek, december.getWeekStart(4)),
                    () -> assertEquals(sharedWeek, january.getWeekStart(0)),
                    () -> assertTrue(december.containsWeek(sharedWeek)),
                    () -> assertTrue(january.containsWeek(sharedWeek)),
                    () -> assertEquals(january.getDate(0, 6), december.getDate(4, 6)));
        }

        @Test
        void detectsVisibleWeeks() {
            CalendarMonth month = new CalendarMonth(YearMonth.of(2026, 12));
            assertAll(
                    () -> assertTrue(month.containsWeek(LocalDate.of(2026, 11, 29))),
                    () -> assertTrue(month.containsWeek(LocalDate.of(2027, 1, 3))),
                    () -> assertFalse(month.containsWeek(LocalDate.of(2026, 11, 22))),
                    () -> assertFalse(month.containsWeek(LocalDate.of(2027, 1, 10))),
                    () -> assertThrows(IllegalArgumentException.class,
                            () -> month.containsWeek(LocalDate.of(2026, 12, 14))),
                    () -> assertThrows(NullPointerException.class, () -> month.containsWeek(null)));
        }
    }

    @Nested
    @DisplayName("Navigation")
    class Navigation {

        @Test
        @DisplayName("T20 navigating December 2026 <-> January 2027 changes month and year")
        void navigatesAcrossYearBoundary() {
            CalendarMonth december = new CalendarMonth(YearMonth.of(2026, 12));
            CalendarMonth january = december.next();
            assertAll(
                    () -> assertEquals(YearMonth.of(2027, 1), january.getYearMonth()),
                    () -> assertEquals("January 2027", january.getDisplayName()),
                    () -> assertEquals(december, january.previous()),
                    () -> assertEquals("December 2026", january.previous().getDisplayName()));
        }

        @ParameterizedTest(name = "{0} is displayed as an English month name")
        @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12})
        void displaysEnglishMonthNames(int monthValue) {
            String[] names = {"January", "February", "March", "April", "May", "June", "July",
                    "August", "September", "October", "November", "December"};
            CalendarMonth month = new CalendarMonth(YearMonth.of(2027, monthValue));
            assertEquals(names[monthValue - 1] + " 2027", month.getDisplayName());
        }

        @Test
        @DisplayName("Navigating a full year back and forth returns to the same month")
        void roundTripNavigation() {
            CalendarMonth start = new CalendarMonth(YearMonth.of(2026, 12));
            CalendarMonth current = start;
            for (int step = 0; step < 12; step++) {
                current = current.next();
            }
            assertEquals(new CalendarMonth(YearMonth.of(2027, 12)), current);
            for (int step = 0; step < 24; step++) {
                current = current.previous();
            }
            assertEquals(new CalendarMonth(YearMonth.of(2025, 12)), current);
        }

        @Test
        void navigationDoesNotChangeOriginalMonth() {
            CalendarMonth december = new CalendarMonth(YearMonth.of(2026, 12));
            december.next();
            december.previous();
            assertEquals(YearMonth.of(2026, 12), december.getYearMonth());
        }
    }
}
