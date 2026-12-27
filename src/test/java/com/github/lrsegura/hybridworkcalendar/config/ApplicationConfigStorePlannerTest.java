package com.github.lrsegura.hybridworkcalendar.config;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** RF-17, VP-05 and VP-06: the holiday and vacation entries of the configuration file. */
class ApplicationConfigStorePlannerTest {

    private static final String WEEKLY_V1 = "schemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\n";
    private static final String WEEKLY_V2 = "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
            + "referenceWeekStart=2026-12-13\ntheme=DARK\nlanguage=SPANISH\n";
    private static final String PLANNER = "holiday.2027-01-21=Example\nholiday.2028-02-29=\n"
            + "vacation.days=10\nvacation.start=2027-01-11\n";
    private static final HolidayCalendar HOLIDAYS = HolidayCalendar.of(List.of(
            new Holiday(LocalDate.of(2027, 1, 21), "Example"), new Holiday(LocalDate.of(2028, 2, 29), "")));
    private static final VacationRequest VACATION = new VacationRequest(LocalDate.of(2027, 1, 11), 10);

    @TempDir
    Path directory;

    private Path file() {
        return directory.resolve("config.properties");
    }

    private ApplicationConfigStore store() {
        return new ApplicationConfigStore(file());
    }

    private ApplicationConfigStore storeWith(String content) throws IOException {
        Files.writeString(file(), content, StandardCharsets.ISO_8859_1);
        return store();
    }

    private String content() throws IOException {
        return Files.readString(file(), StandardCharsets.ISO_8859_1);
    }

    @ParameterizedTest
    @ValueSource(strings = {WEEKLY_V1, WEEKLY_V2})
    @DisplayName("VP-05 files without planner entries load as before and are not rewritten")
    void absentEntries(String original) throws IOException {
        ConfigLoadResult loaded = storeWith(original).load();
        assertAll(
                () -> assertEquals(ConfigLoadResult.Status.RESTORED, loaded.status()),
                () -> assertEquals(StoredPlanner.EMPTY, loaded.planner()),
                () -> assertEquals(original, content()));
    }

    @Test
    @DisplayName("VP-05 the first start writes no planner entry")
    void firstStart() throws IOException {
        assertEquals(StoredPlanner.EMPTY, store().load().planner());
        assertFalse(content().contains("holiday") || content().contains("vacation"));
    }

    @ParameterizedTest
    @ValueSource(strings = {WEEKLY_V1, WEEKLY_V2})
    @DisplayName("VP-05 holidays and the plan are read from both schema versions")
    void readsEntries(String cycle) throws IOException {
        StoredPlanner planner = storeWith(cycle + PLANNER).load().planner();
        assertEquals(new StoredPlanner(HOLIDAYS, Optional.empty(), Optional.of(VACATION), Optional.empty()), planner);
    }

    @ParameterizedTest
    @ValueSource(strings = {WEEKLY_V1, WEEKLY_V2})
    @DisplayName("VP-06 planner saves add only their own entries and keep the schema version")
    void scopedSaves(String cycle) throws IOException {
        ApplicationConfigStore store = storeWith(cycle);
        store.saveHolidays(HOLIDAYS);
        assertEquals(cycle + "holiday.2027-01-21=Example\nholiday.2028-02-29=\n", content());
        store.saveVacation(VACATION);
        assertEquals(cycle + PLANNER, content());
        store.saveVacation(new VacationRequest(LocalDate.of(2027, 3, 1), 366));
        assertEquals(Optional.of(new VacationRequest(LocalDate.of(2027, 3, 1), 366)), store.load().planner().vacation());
        store.deleteVacation();
        assertEquals(cycle + "holiday.2027-01-21=Example\nholiday.2028-02-29=\n", content());
        store.saveHolidays(HolidayCalendar.empty());
        assertEquals(cycle, content());
    }

    @Test
    @DisplayName("VP-05 names of any language and with separators survive a round trip")
    void nameRoundTrip() throws IOException {
        HolidayCalendar holidays = HolidayCalendar.of(List.of(
                new Holiday(LocalDate.of(2027, 1, 1), "Año Nuevo = día 1: ¡fiesta! # \\o/"),
                new Holiday(LocalDate.of(2027, 1, 6), "\uD83C\uDF89 \u4E3B\u663E\u8282")));
        storeWith(WEEKLY_V2).saveHolidays(holidays);
        assertAll(
                () -> assertEquals(holidays, store().load().planner().holidays()),
                () -> assertTrue(content().chars().allMatch(character -> character < 0x7F)));
    }

    @Test
    @DisplayName("VP-06 cycle, theme and language saves keep the holidays and the plan, invalid entries included")
    void otherSavesKeepPlanner() throws IOException {
        String planner = "holiday.2027-01-21=Example\nholiday.nonsense=x\nvacation.days=ten\nvacation.start=2027-01-11\n";
        ApplicationConfigStore store = storeWith(WEEKLY_V1 + planner);
        store.saveTheme(ThemePreference.DARK);
        assertTrue(content().endsWith(planner));
        store.saveLanguage(ApplicationLanguage.SPANISH);
        assertTrue(content().endsWith(planner));
        store.saveSchedule(new WorkSchedule(LocalDate.of(2027, 1, 17), 3, 1));
        assertTrue(content().endsWith(planner));
        store.saveWithoutCycle();
        assertTrue(content().endsWith(planner));
    }

    @Test
    @DisplayName("VP-05 invalid holidays are reported and left out; everything else still loads")
    void partlyInvalidHolidays() throws IOException {
        String original = WEEKLY_V2 + PLANNER + "holiday.2027-02-30=x\nholiday.2027-3-1=x\nholiday.=x\n"
                + "holiday.10000-01-01=x\nholiday.2027-05-01=two\\nlines\n";
        ConfigLoadResult loaded = storeWith(original).load();
        String warning = Messages.english().render(loaded.planner().holidayWarning().orElseThrow());
        assertAll(
                () -> assertEquals(ConfigLoadResult.Status.RESTORED, loaded.status()),
                () -> assertEquals(ThemePreference.DARK, loaded.startupTheme()),
                () -> assertEquals(HOLIDAYS, loaded.planner().holidays()),
                () -> assertEquals(Optional.of(VACATION), loaded.planner().vacation()),
                () -> assertTrue(warning.contains("holiday., holiday.10000-01-01, holiday.2027-02-30 and others"), warning),
                () -> assertEquals(original, content()));
    }

    @Test
    @DisplayName("VP-06 a holiday save keeps invalid entries, except one whose date it saves")
    void holidaySaveKeepsInvalidEntries() throws IOException {
        ApplicationConfigStore store = storeWith(
                WEEKLY_V2 + "holiday.2027-02-30=x\nholiday.2027-05-01=two\\nlines\nholiday.2027-06-01=Old\n");
        store.saveHolidays(HolidayCalendar.of(List.of(new Holiday(LocalDate.of(2027, 5, 1), "Repaired"))));
        assertEquals(WEEKLY_V2 + "holiday.2027-02-30=x\nholiday.2027-05-01=Repaired\n", content());
    }

    @ParameterizedTest(name = "{0} / {1}")
    @CsvSource(nullValues = "-", value = {"-,10", "2027-01-11,-", "2027-02-30,10", "11/01/2027,10", "'',10",
            "+10000-01-03,10", "2027-01-11,0", "2027-01-11,367", "2027-01-11,-5", "2027-01-11,2.5", "2027-01-11,''",
            "2027-01-11,99999999999"})
    @DisplayName("VP-05 an incomplete or invalid plan is reported without affecting anything else")
    void invalidVacation(String start, String days) throws IOException {
        ConfigLoadResult loaded = storeWith(WEEKLY_V2 + "holiday.2027-01-21=Example\nholiday.2028-02-29=\n"
                + (start == null ? "" : "vacation.start=" + start + "\n")
                + (days == null ? "" : "vacation.days=" + days + "\n")).load();
        assertAll(
                () -> assertEquals(ConfigLoadResult.Status.RESTORED, loaded.status()),
                () -> assertEquals(HOLIDAYS, loaded.planner().holidays()),
                () -> assertEquals(Optional.empty(), loaded.planner().holidayWarning()),
                () -> assertEquals(Optional.empty(), loaded.planner().vacation()),
                () -> assertTrue(loaded.planner().vacationWarning().isPresent()));
        store().deleteVacation();
        assertFalse(content().contains("vacation"));
    }

    @Test
    @DisplayName("VP-05 an invalid cycle does not discard the holidays or the plan, and planner saves keep it")
    void invalidCycle() throws IOException {
        String cycle = "schemaVersion=2\nscheduleType=MONTHLY\n";
        ConfigLoadResult loaded = storeWith(cycle + PLANNER).load();
        assertAll(
                () -> assertEquals(ConfigLoadResult.Status.INVALID, loaded.status()),
                () -> assertEquals(HOLIDAYS, loaded.planner().holidays()),
                () -> assertEquals(Optional.of(VACATION), loaded.planner().vacation()));
        store().deleteVacation();
        assertTrue(content().startsWith(cycle));
    }

    @ParameterizedTest
    @ValueSource(strings = {"schemaVersion=4\n" + PLANNER, PLANNER, "schemaVersion=2\nbroken=\\u00zz\n"})
    @DisplayName("VP-05 a file that cannot be trusted gives no planner data and is never overwritten by it")
    void unusableFile(String original) throws IOException {
        ApplicationConfigStore store = storeWith(original);
        assertAll(
                () -> assertEquals(StoredPlanner.EMPTY, store.load().planner()),
                () -> assertThrows(IOException.class, () -> store.saveHolidays(HOLIDAYS)),
                () -> assertThrows(IOException.class, () -> store.saveVacation(VACATION)),
                () -> assertThrows(IOException.class, store::deleteVacation),
                () -> assertEquals(original, content()));
    }

    @Test
    @DisplayName("VP-06 without a file a planner save creates the initial one with its entries")
    void missingFile() throws IOException {
        store().saveVacation(VACATION);
        assertEquals("schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n"
                + "theme=LIGHT\nlanguage=ENGLISH\nvacation.days=10\nvacation.start=2027-01-11\n", content());
    }

    @Test
    @DisplayName("VP-06 a failed write is reported, and the save can be retried")
    void failedWrite() throws IOException {
        Path blocker = directory.resolve("folder");
        Files.writeString(blocker, "a file, not a folder");
        ApplicationConfigStore store = new ApplicationConfigStore(blocker.resolve("config.properties"));
        assertThrows(IOException.class, () -> store.saveHolidays(HOLIDAYS));
        Files.delete(blocker);
        store.saveHolidays(HOLIDAYS);
        assertEquals(HOLIDAYS, store.load().planner().holidays());
    }

    @ParameterizedTest
    @ValueSource(strings = {WEEKLY_V1, WEEKLY_V2})
    @DisplayName("RF-22 company days off have their own entries, saved with the holidays, without a new schema")
    void companyDays(String cycle) throws IOException {
        LocalDate both = LocalDate.of(2027, 1, 21);
        HolidayCalendar days = HolidayCalendar.of(List.of(new Holiday(both, "Example"),
                new CompanyDayOff(both, "Cierre = año"), new CompanyDayOff(LocalDate.of(2027, 12, 24), "")));
        ApplicationConfigStore store = storeWith(cycle);
        store.saveHolidays(days);
        String saved = content();
        store.saveVacation(VACATION);
        store.saveTheme(ThemePreference.DARK);
        store.saveSchedule(new WorkSchedule(LocalDate.of(2027, 1, 17), 3, 1));
        assertAll(
                () -> assertTrue(saved.startsWith(cycle), "the version and the other entries stay"),
                () -> assertTrue(saved.contains("companyDayOff.2027-12-24=\n")),
                () -> assertEquals(days, store().load().planner().holidays(), "every other save keeps them"));
        store.saveHolidays(HOLIDAYS);
        assertFalse(content().contains("companyDayOff"));
    }

    @Test
    @DisplayName("RF-22 invalid company days off are reported apart, without their names, and kept; the rest loads")
    void invalidCompanyDays() throws IOException {
        String original = WEEKLY_V2 + PLANNER + "companyDayOff.2027-02-30=Secret\ncompanyDayOff.2027-12-24=Closing\n";
        StoredPlanner planner = storeWith(original).load().planner();
        String warning = Messages.english().render(planner.companyDayWarning().orElseThrow());
        store().saveHolidays(HolidayCalendar.empty());
        assertAll(
                () -> assertTrue(warning.contains("companyDayOff.2027-02-30") && !warning.contains("Secret"), warning),
                () -> assertEquals(Optional.empty(), planner.holidayWarning()),
                () -> assertEquals(HOLIDAYS.getHolidays(), planner.holidays().getHolidays()),
                () -> assertEquals(List.of(new CompanyDayOff(LocalDate.of(2027, 12, 24), "Closing")), planner.holidays().getCompanyDays()),
                () -> assertTrue(content().contains("companyDayOff.2027-02-30=Secret") && !content().contains("2027-12-24")));
    }
}
