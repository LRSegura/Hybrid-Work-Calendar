package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WeekRangeFormatTest {

    @ParameterizedTest(name = "Week of {0} is \"{1}\"")
    @CsvSource(delimiter = '|', value = {
            "2026-12-13 | Dec 13 – Dec 19, 2026",
            "2027-01-10 | Jan 10 – Jan 16, 2027",
            "2026-11-29 | Nov 29 – Dec 5, 2026",
            "2026-12-27 | Dec 27, 2026 – Jan 2, 2027",
            "2026-08-30 | Aug 30 – Sep 5, 2026",
            "2028-02-27 | Feb 27 – Mar 4, 2028"
    })
    void formatsWeekRangeInEnglish(LocalDate weekStart, String expected) {
        assertEquals(expected, WeekRangeFormat.format(weekStart));
    }

    @Test
    void rejectsInvalidWeekStarts() {
        assertThrows(NullPointerException.class, () -> WeekRangeFormat.format(null));
        assertThrows(IllegalArgumentException.class, () -> WeekRangeFormat.format(LocalDate.of(2026, 12, 14)));
    }
}
