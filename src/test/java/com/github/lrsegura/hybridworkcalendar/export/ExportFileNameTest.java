package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;

/**
 * The suggested file names (RF-23): from where the export started, its language, its period and its
 * format, and from nothing else.
 */
class ExportFileNameTest {

    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1);

    private static CalendarExportRequest request(ExportOrigin origin, ApplicationLanguage language, ExportScope scope) {
        return CalendarExportRequest.of(scope, YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING).inLanguage(language).startedFrom(origin);
    }

    @ParameterizedTest(name = "{0}, {1}, {2}: {3}")
    @DisplayName("Every origin, language, period and format")
    @CsvSource({
            "WORK_SCHEDULE,    ENGLISH, MONTH, work-calendar-2027-01",
            "WORK_SCHEDULE,    ENGLISH, YEAR,  work-calendar-2027",
            "VACATION_PLANNER, ENGLISH, MONTH, vacation-calendar-2027-01",
            "VACATION_PLANNER, ENGLISH, YEAR,  vacation-calendar-2027",
            "WORK_SCHEDULE,    SPANISH, MONTH, calendario-laboral-2027-01",
            "WORK_SCHEDULE,    SPANISH, YEAR,  calendario-laboral-2027",
            "VACATION_PLANNER, SPANISH, MONTH, calendario-vacaciones-2027-01",
            "VACATION_PLANNER, SPANISH, YEAR,  calendario-vacaciones-2027"
    })
    void matrix(ExportOrigin origin, ApplicationLanguage language, ExportScope scope, String name) {
        CalendarExportRequest request = request(origin, language, scope);
        assertAll(
                () -> assertEquals(name + ".pdf", request.getDefaultFileName()),
                () -> assertEquals(name + ".ics",
                        ICalendarExportRequest.of(request, WorkdayFilter.ON_SITE_ONLY).getDefaultFileName()));
    }

    @ParameterizedTest
    @DisplayName("Four-digit years and two-digit months in ASCII digits, whatever the locale of the computer")
    @ValueSource(strings = {"en-US", "es-MX", "tr-TR", "ar-EG-u-nu-arab", "th-TH-u-ca-buddhist-nu-thai"})
    void hostLocale(String tag) {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag(tag));
            for (ApplicationLanguage language : ApplicationLanguage.values()) {
                for (ExportOrigin origin : ExportOrigin.values()) {
                    CalendarExportRequest early = CalendarExportRequest.of(ExportScope.MONTH, YearMonth.of(1, 3), WEEKLY_3X1, Horizons.EVERYTHING)
                            .inLanguage(language).startedFrom(origin);
                    CalendarExportRequest late = CalendarExportRequest.of(ExportScope.YEAR, YearMonth.of(9999, 12), WEEKLY_3X1, Horizons.EVERYTHING)
                            .inLanguage(language).startedFrom(origin);
                    assertAll(
                            () -> assertTrue(early.getDefaultFileName(".ics").matches("[a-z]+-[a-z]+-0001-03\\.ics"),
                                    early.getDefaultFileName(".ics")),
                            () -> assertTrue(late.getDefaultFileName().matches("[a-z]+-[a-z]+-9999\\.pdf"),
                                    late.getDefaultFileName()));
                }
            }
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    @DisplayName("Copies of a request keep where it started, which is part of its value")
    void copies() {
        CalendarExportRequest planner = request(ExportOrigin.VACATION_PLANNER, ApplicationLanguage.ENGLISH, ExportScope.MONTH);
        assertAll(
                () -> assertEquals(ExportOrigin.WORK_SCHEDULE,
                        CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING).getOrigin(), "the default"),
                () -> assertEquals(ExportOrigin.VACATION_PLANNER, planner.withOverlay(CalendarOverlay.NONE, false).getOrigin()),
                () -> assertEquals("calendario-vacaciones-2027-01.pdf",
                        planner.inLanguage(ApplicationLanguage.SPANISH).getDefaultFileName()),
                () -> assertNotEquals(planner, planner.startedFrom(ExportOrigin.WORK_SCHEDULE)),
                () -> assertEquals(planner, planner.startedFrom(ExportOrigin.WORK_SCHEDULE)
                        .startedFrom(ExportOrigin.VACATION_PLANNER)),
                () -> assertThrows(NullPointerException.class, () -> planner.startedFrom(null)));
    }

    @Test
    @DisplayName("Neither the workday filter nor what is included changes the name")
    void contents() {
        CalendarExportRequest planner = request(ExportOrigin.VACATION_PLANNER, ApplicationLanguage.ENGLISH, ExportScope.YEAR);
        for (WorkdayFilter filter : WorkdayFilter.values()) {
            for (Set<EventCategory> categories : List.of(Set.of(EventCategory.WORK_SCHEDULE),
                    Set.of(EventCategory.HOLIDAYS), Set.of(EventCategory.values()))) {
                assertEquals("vacation-calendar-2027.ics",
                        ICalendarExportRequest.of(planner, filter, categories).getDefaultFileName());
            }
        }
    }
}
