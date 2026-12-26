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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult.Status;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** RF-18: schedules that are not hybrid in the file, and the last hybrid cycle kept with them. */
class ApplicationConfigStoreNonHybridTest {

    private static final WorkSchedule WEEKLY = new WorkSchedule(LocalDate.of(2026, 12, 13), 2, 2);
    private static final WorkSchedule SINGLE_DAY =
            WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), DayOfWeek.WEDNESDAY);
    private static final String WEEKLY_ENTRIES =
            "scheduleType=WEEKLY\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\n";
    private static final String LAST_WEEKLY = "lastHybrid.scheduleType=WEEKLY\nlastHybrid.remoteWeeks=2\n"
            + "lastHybrid.onSiteWeeks=2\nlastHybrid.referenceWeekStart=2026-12-13\n";
    private static final String REST = "theme=DARK\nlanguage=SPANISH\n";
    private static final String PLANNER =
            "holiday.2027-01-06=Sample\nvacation.start=2027-01-11\nvacation.days=10\nunrelated=kept\n";

    @TempDir
    Path temporaryDirectory;

    private Path file() {
        return temporaryDirectory.resolve("config.properties");
    }

    private ApplicationConfigStore store() {
        return new ApplicationConfigStore(file());
    }

    private void write(String content) throws IOException {
        Files.writeString(file(), content, StandardCharsets.ISO_8859_1);
    }

    private String read() throws IOException {
        return Files.readString(file(), StandardCharsets.ISO_8859_1);
    }

    /** The lines of a file, whatever their order. */
    private static List<String> lines(String content) {
        return content.lines().sorted().toList();
    }

    static Stream<WorkSchedule> notHybrid() {
        return Stream.of(WorkSchedule.fullyOnSite(), WorkSchedule.fullyRemote());
    }

    @ParameterizedTest
    @MethodSource("notHybrid")
    @DisplayName("Saved without ever having a cycle: only the type, no reference made up")
    void roundTrip(WorkSchedule schedule) throws IOException {
        store().load();
        SavedPreferences saved = store().saveSchedule(schedule);
        ConfigLoadResult loaded = store().load();
        assertAll(
                () -> assertEquals("schemaVersion=3\nscheduleType=" + schedule.getType().name()
                        + "\ntheme=LIGHT\nlanguage=ENGLISH\n", read()),
                () -> assertEquals(Optional.empty(), saved.lastHybrid()),
                () -> assertEquals(Status.RESTORED, loaded.status()),
                () -> assertEquals(schedule, loaded.schedule().orElseThrow()),
                () -> assertEquals(StoredHybrid.EMPTY, loaded.lastHybrid()));
    }

    static Stream<WorkSchedule> hybrid() {
        return Stream.of(WEEKLY, SINGLE_DAY);
    }

    @ParameterizedTest
    @MethodSource("hybrid")
    @DisplayName("The last applied cycle survives both types that are not hybrid and restarts, until a cycle is applied")
    void retention(WorkSchedule cycle) throws IOException {
        store().saveSchedule(cycle);
        for (WorkSchedule schedule : notHybrid().toList()) {
            assertEquals(Optional.of(cycle), store().saveSchedule(schedule).lastHybrid());
            ConfigLoadResult loaded = store().load();
            assertAll(
                    () -> assertEquals(schedule, loaded.schedule().orElseThrow()),
                    () -> assertEquals(Optional.of(cycle), loaded.lastHybrid().schedule()),
                    () -> assertEquals(Optional.empty(), loaded.lastHybrid().warning()));
        }
        assertEquals(Optional.empty(), store().saveSchedule(cycle).lastHybrid());
        assertAll(
                () -> assertFalse(read().contains("lastHybrid"), read()),
                () -> assertEquals(cycle, store().load().schedule().orElseThrow()));
    }

    @ParameterizedTest(name = "version {0}")
    @ValueSource(strings = {"1", "2"})
    @DisplayName("The cycle of an older file is kept too, with every other entry")
    void olderVersions(String version) throws IOException {
        String entries = version.equals("1") ? WEEKLY_ENTRIES.replace("scheduleType=WEEKLY\n", "") : WEEKLY_ENTRIES;
        String older = "schemaVersion=" + version + "\n" + entries + REST + PLANNER;
        write(older);
        assertEquals(WEEKLY, store().load().schedule().orElseThrow());
        assertEquals(older, read(), "reading does not migrate the file");
        store().saveSchedule(WorkSchedule.fullyRemote());
        assertEquals(lines("schemaVersion=3\nscheduleType=FULLY_REMOTE\n" + LAST_WEEKLY + REST + PLANNER), lines(read()));
    }

    @Test
    @DisplayName("Reset removes the kept cycle too, and nothing of the planner or the preferences")
    void reset() throws IOException {
        write("schemaVersion=3\nscheduleType=FULLY_ON_SITE\n" + LAST_WEEKLY + REST + PLANNER);
        assertEquals(Optional.empty(), store().saveWithoutCycle().lastHybrid());
        assertAll(
                () -> assertEquals(lines("schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
                        + "referenceWeekStart=\n" + REST + PLANNER), lines(read())),
                () -> assertEquals(Status.NO_CYCLE, store().load().status()));
    }

    @Test
    @DisplayName("Saving the theme, the language, the holidays or the plan keeps the schedule and the kept cycle")
    void scopedSaves() throws IOException {
        write("schemaVersion=3\nscheduleType=FULLY_ON_SITE\n" + LAST_WEEKLY + REST + PLANNER);
        store().saveTheme(ThemePreference.LIGHT);
        store().saveLanguage(ApplicationLanguage.ENGLISH);
        store().saveHolidays(HolidayCalendar.of(List.of(new Holiday(LocalDate.of(2027, 1, 7), "Other"))));
        store().saveVacation(new VacationRequest(LocalDate.of(2027, 2, 1), 3));
        assertEquals(lines("schemaVersion=3\nscheduleType=FULLY_ON_SITE\n" + LAST_WEEKLY
                + "theme=LIGHT\nlanguage=ENGLISH\nholiday.2027-01-07=Other\nvacation.start=2027-02-01\nvacation.days=3\n"
                + "unrelated=kept\n"), lines(read()));
    }

    @Test
    @DisplayName("A theme save keeps a valid version 2 file in version 2")
    void preferencesDoNotMigrate() throws IOException {
        write("schemaVersion=2\n" + WEEKLY_ENTRIES + REST);
        store().saveTheme(ThemePreference.LIGHT);
        assertEquals("schemaVersion=2\n" + WEEKLY_ENTRIES + "theme=LIGHT\nlanguage=SPANISH\n", read());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "lastHybrid.scheduleType=WEEKLY\nlastHybrid.remoteWeeks=2\nlastHybrid.onSiteWeeks=2\n",
            "lastHybrid.scheduleType=WEEKLY\nlastHybrid.remoteWeeks=2\nlastHybrid.onSiteWeeks=2\nlastHybrid.referenceWeekStart=\n",
            "lastHybrid.scheduleType=WEEKLY\nlastHybrid.remoteWeeks=99\nlastHybrid.onSiteWeeks=2\nlastHybrid.referenceWeekStart=2026-12-13\n",
            "lastHybrid.scheduleType=WEEKLY\nlastHybrid.remoteWeeks=2\nlastHybrid.onSiteWeeks=2\nlastHybrid.referenceWeekStart=2026-12-14\n",
            "lastHybrid.scheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\nlastHybrid.referenceWeekStart=2026-12-13\nlastHybrid.onSiteDay=SUNDAY\n",
            "lastHybrid.scheduleType=FULLY_REMOTE\n",
            "lastHybrid.scheduleType=OTHER\n",
            "lastHybrid.referenceWeekStart=2026-12-13\n"})
    @DisplayName("A kept cycle that is not valid is reported and not used; the active schedule still loads, and the file stays")
    void invalidRetained(String retained) throws IOException {
        String content = "schemaVersion=3\nscheduleType=FULLY_ON_SITE\n" + retained + REST;
        write(content);
        ConfigLoadResult loaded = store().load();
        assertAll(
                () -> assertEquals(Status.RESTORED, loaded.status()),
                () -> assertEquals(WorkSchedule.fullyOnSite(), loaded.schedule().orElseThrow()),
                () -> assertEquals(Optional.empty(), loaded.lastHybrid().schedule()),
                () -> assertTrue(Messages.english().render(loaded.lastHybrid().warning().orElseThrow()).contains("previous hybrid")),
                () -> assertEquals(content, read()));
        store().saveSchedule(WorkSchedule.fullyRemote());
        assertTrue(lines(read()).containsAll(lines(retained)), "nothing valid replaces it");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "schemaVersion=2\nscheduleType=FULLY_ON_SITE\n",
            "schemaVersion=2\nscheduleType=FULLY_REMOTE\n",
            "schemaVersion=3\nscheduleType=fully_remote\n",
            "schemaVersion=3\nscheduleType=REMOTE\n",
            "schemaVersion=3\nscheduleType=\n",
            "schemaVersion=3\n",
            "schemaVersion=4\nscheduleType=FULLY_REMOTE\n"})
    @DisplayName("Another type or version is never read as a schedule that is not hybrid, and the file stays")
    void neverInferred(String content) throws IOException {
        write(content);
        ConfigLoadResult loaded = store().load();
        assertAll(
                () -> assertEquals(Status.INVALID, loaded.status()),
                () -> assertEquals(Optional.empty(), loaded.schedule()),
                () -> assertEquals(StoredHybrid.EMPTY, loaded.lastHybrid()),
                () -> assertEquals(content, read()));
    }

    @Test
    @DisplayName("The kept group means nothing beside a hybrid cycle")
    void besideCycle() throws IOException {
        write("schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n" + LAST_WEEKLY);
        ConfigLoadResult loaded = store().load();
        assertAll(
                () -> assertEquals(Status.NO_CYCLE, loaded.status()),
                () -> assertEquals(StoredHybrid.EMPTY, loaded.lastHybrid()));
    }

    @Test
    @DisplayName("A failed save reports the error")
    void failure() throws IOException {
        // A directory in the place of the file cannot be read as one nor replaced.
        Files.createDirectories(file().resolve("content"));
        assertThrows(IOException.class, () -> store().saveSchedule(WorkSchedule.fullyOnSite()));
        try (Stream<Path> files = Files.list(temporaryDirectory)) {
            assertEquals(List.of(file()), files.toList(), "no temporary file is left");
        }
    }
}
