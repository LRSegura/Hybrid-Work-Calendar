package com.github.lrsegura.hybridworkcalendar.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;
import java.util.regex.Pattern;

import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult.StoredPreferences;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.PlannerDates;
import com.github.lrsegura.hybridworkcalendar.domain.RegisteredDay;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.FileProblems;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedIOException;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

/**
 * Stores the application configuration, the last applied schedule, the theme and the language,
 * in a small Java properties file. Generate and Reset write schema version 3, which names the
 * schedule type and holds only the entries of that type:
 *
 * <pre>
 * schemaVersion=3
 * scheduleType=WEEKLY
 * remoteWeeks=3
 * onSiteWeeks=1
 * referenceWeekStart=2026-12-13
 * theme=DARK
 * language=SPANISH
 * </pre>
 *
 * <pre>
 * schemaVersion=3
 * scheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS
 * referenceWeekStart=2026-11-29
 * onSiteDay=WEDNESDAY
 * theme=DARK
 * </pre>
 *
 * <p>A schedule that is not hybrid (RF-18) has no entries besides its type. While one is active,
 * the {@code lastHybrid} entries may hold the last hybrid cycle that was applied, in the same
 * format, so that the user can go back to it; it is not active. A file whose cycle is hybrid, or
 * that has none, does not need them, and they are not read there.
 *
 * <pre>
 * schemaVersion=3
 * scheduleType=FULLY_ON_SITE
 * lastHybrid.scheduleType=WEEKLY
 * lastHybrid.remoteWeeks=3
 * lastHybrid.onSiteWeeks=1
 * lastHybrid.referenceWeekStart=2026-12-13
 * </pre>
 *
 * <p>Files of earlier schema versions are read as they always were, and migrated to version 3 by
 * the next Generate or Reset; any other save keeps the version of the file. Version 1, written
 * before single-day schedules existed, has no {@code scheduleType} and always holds a weekly
 * cycle; version 2 knows only the two hybrid types. Applications that do not know a version reject
 * its files as an unknown schema, so they never mistake one schedule for another.
 *
 * <p>An empty {@code referenceWeekStart} in a weekly entry means that no schedule is active; a
 * single-day schedule always has a reference. {@code theme} is optional: files written before it
 * existed hold the Light theme, and get the property on their next save. {@code language} is optional
 * too: files written before it existed hold English, and are not rewritten to add it; a cycle or
 * theme save keeps it as it is, an invalid value included, and only a language save changes it.
 *
 * <p>The vacation planner (RF-17) adds optional entries to any version, which change nothing in
 * the meaning of the others: one {@code holiday.<ISO date>} entry per registered holiday, whose
 * value is its name or empty, and {@code vacation.start} with {@code vacation.days}, both or none,
 * for the one saved plan. Only what the user entered is stored, never a calculated date. Company
 * days off (RF-22) are {@code companyDayOff.<ISO date>} entries of the same form, independent of
 * the holidays: a date may have both.
 *
 * <pre>
 * companyDayOff.2027-12-24=Example company break
 * holiday.2027-01-21=Example holiday
 * vacation.days=10
 * vacation.start=2027-01-11
 * </pre>
 *
 * <p>This is the only class that writes the file. Every save reads the current file and changes
 * only its own entries, so that saving the cycle keeps the theme and the language, and saving a
 * preference keeps the cycle and the other preference as they are in the file, invalid values included. Writes go to a temporary file in the same
 * directory that then replaces the target, so a valid file is never truncated in place. Loading
 * never rewrites an existing file, even when its content is invalid.
 *
 * <p>The methods perform blocking file I/O: call them outside the Event Dispatch Thread. They are
 * synchronized so that two operations never overlap, and a save never works from an outdated copy
 * of the file.
 */
public final class ApplicationConfigStore {

    static final String SCHEMA_VERSION_KEY = "schemaVersion";
    static final String SCHEDULE_TYPE_KEY = "scheduleType";
    static final String REMOTE_WEEKS_KEY = "remoteWeeks";
    static final String ON_SITE_WEEKS_KEY = "onSiteWeeks";
    static final String REFERENCE_WEEK_START_KEY = "referenceWeekStart";
    static final String ON_SITE_DAY_KEY = "onSiteDay";
    /** Followed by the key of an entry of the last hybrid cycle, kept while a schedule that is not hybrid is active. */
    static final String LAST_HYBRID_KEY_PREFIX = "lastHybrid.";
    static final String THEME_KEY = "theme";
    static final String LANGUAGE_KEY = "language";
    /** Followed by the ISO date of the holiday. */
    static final String HOLIDAY_KEY_PREFIX = "holiday.";
    /** Followed by the ISO date of the company day off. */
    static final String COMPANY_DAY_KEY_PREFIX = "companyDayOff.";
    static final String VACATION_START_KEY = "vacation.start";
    static final String VACATION_DAYS_KEY = "vacation.days";

    /** Weekly cycles only, without {@code scheduleType}: read, and kept by theme saves. */
    static final String LEGACY_SCHEMA_VERSION = "1";
    /** The two hybrid types only: read, and kept by the saves that change no schedule. */
    static final String HYBRID_SCHEMA_VERSION = "2";
    /** Written by Generate, Reset and the first start. */
    static final String SCHEMA_VERSION = "3";

    /** Entries of the active schedule besides its type; a save removes those the new one does not have. */
    private static final List<String> SCHEDULE_KEYS = List.of(REMOTE_WEEKS_KEY, ON_SITE_WEEKS_KEY,
            REFERENCE_WEEK_START_KEY, ON_SITE_DAY_KEY);

    /** Order of the known entries in a written file; other entries follow in alphabetical order. */
    private static final List<String> KEY_ORDER = List.of(SCHEMA_VERSION_KEY, SCHEDULE_TYPE_KEY, REMOTE_WEEKS_KEY,
            ON_SITE_WEEKS_KEY, REFERENCE_WEEK_START_KEY, ON_SITE_DAY_KEY,
            LAST_HYBRID_KEY_PREFIX + SCHEDULE_TYPE_KEY, LAST_HYBRID_KEY_PREFIX + REMOTE_WEEKS_KEY,
            LAST_HYBRID_KEY_PREFIX + ON_SITE_WEEKS_KEY, LAST_HYBRID_KEY_PREFIX + REFERENCE_WEEK_START_KEY,
            LAST_HYBRID_KEY_PREFIX + ON_SITE_DAY_KEY, THEME_KEY, LANGUAGE_KEY);

    private static final Pattern WEEK_COUNT = Pattern.compile("\\d{1,2}");
    private static final Pattern VACATION_DAY_COUNT = Pattern.compile("\\d{1,3}");
    /** Invalid holiday entries named in a warning; more are only counted as "and others". */
    private static final int MAX_NAMED_ENTRIES = 3;

    private final Path configFile;

    /**
     * Creates a store for the given file. Its parent directory is created when needed.
     *
     * @param configFile the properties file; tests pass a temporary path
     */
    public ApplicationConfigStore(Path configFile) {
        this.configFile = Objects.requireNonNull(configFile, "Configuration file must not be null.")
                .toAbsolutePath();
    }

    /** Returns {@code ~/.hybrid-work-calendar/config.properties} for the current user. */
    public static Path defaultConfigFile() {
        return Path.of(System.getProperty("user.home"), ".hybrid-work-calendar", "config.properties");
    }

    public Path getConfigFile() {
        return configFile;
    }

    /**
     * Reads and validates the configuration. On first start, when the file does not exist yet,
     * it creates it without a cycle, with the Light theme and in English. An invalid file is
     * reported and left untouched.
     *
     * @return the outcome; never throws for expected file problems
     */
    public synchronized ConfigLoadResult load() {
        if (Files.notExists(configFile)) {
            try {
                Map<String, String> entries = initialEntries();
                entries.put(THEME_KEY, ThemePreference.DEFAULT.name());
                entries.put(LANGUAGE_KEY, ApplicationLanguage.DEFAULT.name());
                write(entries);
                return ConfigLoadResult.created();
            } catch (IOException exception) {
                return ConfigLoadResult.unavailable(LocalizedMessage.of("config.cannotCreate", configFile.toString(),
                        FileProblems.describe(exception)));
            }
        }

        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(configFile)) {
            properties.load(input);
        } catch (IOException exception) {
            return ConfigLoadResult.unavailable(LocalizedMessage.of("config.cannotRead", configFile.toString(),
                    FileProblems.describe(exception)));
        } catch (IllegalArgumentException exception) {
            // Properties throws this for a malformed Unicode escape sequence.
            return invalid(LocalizedMessage.of("config.reason.notProperties"));
        }
        return validate(properties);
    }

    /**
     * Saves an applied schedule of any type, in schema version 3, keeping the saved theme and
     * language and any unrelated entries, and removing the entries of the other schedule types. It
     * also replaces a file that cannot be used.
     *
     * <p>Saving a schedule that is not hybrid over a hybrid cycle keeps that cycle, the one in the
     * file, as the last hybrid one; over another that is not hybrid, it leaves the last hybrid
     * cycle as the file holds it, an invalid one included. Saving a hybrid cycle removes it.
     *
     * @param schedule the schedule to save
     * @return the theme, the language and the last hybrid cycle the file holds after the save
     * @throws IOException if the file could not be written; the previous file is then left as it was
     */
    public synchronized SavedPreferences saveSchedule(WorkSchedule schedule) throws IOException {
        Objects.requireNonNull(schedule, "Schedule must not be null.");
        return saveCycle(scheduleEntries(schedule, ""), !schedule.isHybrid());
    }

    /** The entries of a schedule, each key after the given prefix. */
    private static Map<String, String> scheduleEntries(WorkSchedule schedule, String prefix) {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put(prefix + SCHEDULE_TYPE_KEY, schedule.getType().name());
        switch (schedule.getType()) {
            case WEEKLY -> {
                entries.put(prefix + REMOTE_WEEKS_KEY, String.valueOf(schedule.getRemoteWeeks()));
                entries.put(prefix + ON_SITE_WEEKS_KEY, String.valueOf(schedule.getOnSiteWeeks()));
                entries.put(prefix + REFERENCE_WEEK_START_KEY, schedule.getReferenceWeekStart().toString());
            }
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> {
                entries.put(prefix + REFERENCE_WEEK_START_KEY, schedule.getReferenceWeekStart().toString());
                entries.put(prefix + ON_SITE_DAY_KEY, schedule.getOnSiteDay().name());
            }
            case FULLY_ON_SITE, FULLY_REMOTE -> {
                // The type says it all: there is no reference to save, and none is made up.
            }
        }
        return entries;
    }

    /**
     * Saves the state without a schedule (a weekly cycle of 3 remote weeks and 1 on-site week, no
     * reference), in schema version 3, keeping the saved theme and language, and removes the last
     * hybrid cycle too. It also replaces a file that cannot be used.
     *
     * @return the theme and language the file holds after the save
     * @throws IOException if the file could not be written; the previous file is then left as it was
     */
    public synchronized SavedPreferences saveWithoutCycle() throws IOException {
        Map<String, String> cycle = initialEntries();
        cycle.remove(SCHEMA_VERSION_KEY);
        return saveCycle(cycle, false);
    }

    /**
     * Saves the theme and keeps every other entry exactly as the file holds it, its schema version
     * and an invalid cycle included. If the file does not exist, it is created without a cycle.
     *
     * @param theme the theme to save
     * @throws IOException if the file could not be read or written, or if it cannot be kept as it
     *                     is (it is not a properties file or has an unknown schema); the file is then
     *                     left unchanged
     */
    public synchronized void saveTheme(ThemePreference theme) throws IOException {
        Objects.requireNonNull(theme, "Theme must not be null.");
        Map<String, String> entries = readEntries().orElseGet(ApplicationConfigStore::initialEntries);
        entries.put(THEME_KEY, theme.name());
        write(entries);
    }

    /**
     * Saves the language and keeps every other entry exactly as the file holds it, its schema
     * version, the theme and an invalid cycle included. If the file does not exist, it is created
     * without a cycle, with the Light theme.
     *
     * @param language the language to save
     * @throws IOException if the file could not be read or written, or if it cannot be kept as it
     *                     is (it is not a properties file or has an unknown schema); the file is then
     *                     left unchanged
     */
    public synchronized void saveLanguage(ApplicationLanguage language) throws IOException {
        Objects.requireNonNull(language, "Language must not be null.");
        Map<String, String> entries = readEntries().orElseGet(() -> {
            Map<String, String> initial = initialEntries();
            initial.put(THEME_KEY, ThemePreference.DEFAULT.name());
            return initial;
        });
        entries.put(LANGUAGE_KEY, language.name());
        write(entries);
    }

    /**
     * Saves the registered holidays and company days off together, replacing those in the file, and
     * keeps every other entry exactly as the file holds it: the schema version, the cycle, the
     * preferences and the saved vacation plan, invalid ones included. An entry of these days that is
     * not valid is kept too, unless its date is among the saved ones of its category.
     *
     * @param holidays the complete collection to save, of both categories
     * @throws IOException if the file could not be read or written, or if it cannot be kept as it
     *                     is (it is not a properties file or has an unknown schema); the file is then
     *                     left unchanged
     */
    public synchronized void saveHolidays(HolidayCalendar holidays) throws IOException {
        Objects.requireNonNull(holidays, "Holidays must not be null.");
        Map<String, String> entries = plannerEntries();
        for (DayCategory category : DayCategory.values()) {
            entries.entrySet().removeIf(entry -> parseDay(category, entry.getKey(), entry.getValue()).isPresent());
            for (RegisteredDay day : holidays.getDays(category)) {
                entries.put(keyPrefix(category) + day.date(), day.name());
            }
        }
        // One write for both categories, so that the file never has only one of the changes.
        write(entries);
    }

    private static String keyPrefix(DayCategory category) {
        return switch (category) {
            case PUBLIC_HOLIDAY -> HOLIDAY_KEY_PREFIX;
            case COMPANY_DAY_OFF -> COMPANY_DAY_KEY_PREFIX;
        };
    }

    /**
     * Saves the one vacation plan, replacing the previous one, and keeps every other entry as
     * {@link #saveHolidays} does.
     *
     * @throws IOException as for {@link #saveHolidays}
     */
    public synchronized void saveVacation(VacationRequest request) throws IOException {
        Objects.requireNonNull(request, "Vacation request must not be null.");
        Map<String, String> entries = plannerEntries();
        entries.put(VACATION_START_KEY, request.start().toString());
        entries.put(VACATION_DAYS_KEY, Integer.toString(request.days()));
        write(entries);
    }

    /**
     * Removes the saved vacation plan, an invalid one included, and keeps every other entry as
     * {@link #saveHolidays} does.
     *
     * @throws IOException as for {@link #saveHolidays}
     */
    public synchronized void deleteVacation() throws IOException {
        Map<String, String> entries = plannerEntries();
        entries.remove(VACATION_START_KEY);
        entries.remove(VACATION_DAYS_KEY);
        write(entries);
    }

    /** The entries a planner save starts from: those of the file, or of a first start. */
    private Map<String, String> plannerEntries() throws IOException {
        return readEntries().orElseGet(() -> {
            Map<String, String> initial = initialEntries();
            initial.put(THEME_KEY, ThemePreference.DEFAULT.name());
            initial.put(LANGUAGE_KEY, ApplicationLanguage.DEFAULT.name());
            return initial;
        });
    }

    // ---- Reading ---------------------------------------------------------------------------

    private ConfigLoadResult validate(Properties properties) {
        String schemaVersion = value(properties, SCHEMA_VERSION_KEY);
        if (schemaVersion == null) {
            return invalid(missing(SCHEMA_VERSION_KEY));
        }
        if (!isKnownSchemaVersion(schemaVersion)) {
            return invalid(unknownValue(SCHEMA_VERSION_KEY, schemaVersion));
        }
        StoredPreferences preferences = readPreferences(properties);
        ScheduleOrError active = readActiveSchedule(properties, schemaVersion);
        ConfigLoadResult result;
        if (active.error() != null) {
            result = invalid(active.error(), preferences);
        } else if (active.schedule() == null) {
            result = ConfigLoadResult.noCycle(preferences);
        } else {
            result = ConfigLoadResult.restored(active.schedule(), preferences);
            if (!active.schedule().isHybrid()) {
                // Valid or not by itself: it never discards the active schedule.
                result = result.withLastHybrid(readLastHybrid(properties));
            }
        }
        // The planner entries are valid or not by themselves, whatever the cycle is.
        return result.withPlanner(readPlanner(properties));
    }

    /** The schedule the file has active, neither a schedule nor an error if it has none, or why it cannot be used. */
    private static ScheduleOrError readActiveSchedule(Properties properties, String schemaVersion) {
        if (LEGACY_SCHEMA_VERSION.equals(schemaVersion)) {
            // Version 1 knows weekly cycles only; a scheduleType entry in it is not read.
            return readWeekly(properties, "");
        }
        String typeText = value(properties, SCHEDULE_TYPE_KEY);
        if (typeText == null) {
            return ScheduleOrError.error(missing(SCHEDULE_TYPE_KEY));
        }
        Optional<ScheduleType> type = parseEnum(ScheduleType.class, typeText)
                .filter(known -> known.isHybrid() || !HYBRID_SCHEMA_VERSION.equals(schemaVersion));
        if (type.isEmpty()) {
            // An unknown type is never read as weekly: it may come from a newer version.
            return ScheduleOrError.error(unknownValue(SCHEDULE_TYPE_KEY, typeText));
        }
        return switch (type.get()) {
            case WEEKLY -> readWeekly(properties, "");
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> readSingleDay(properties, "");
            case FULLY_ON_SITE -> ScheduleOrError.schedule(WorkSchedule.fullyOnSite());
            case FULLY_REMOTE -> ScheduleOrError.schedule(WorkSchedule.fullyRemote());
        };
    }

    /** The hybrid cycle kept while a schedule that is not hybrid is active, if the file has any entry of it. */
    private StoredHybrid readLastHybrid(Properties properties) {
        if (properties.stringPropertyNames().stream().noneMatch(key -> key.startsWith(LAST_HYBRID_KEY_PREFIX))) {
            return StoredHybrid.EMPTY;
        }
        String typeKey = LAST_HYBRID_KEY_PREFIX + SCHEDULE_TYPE_KEY;
        String typeText = value(properties, typeKey);
        ScheduleOrError read;
        if (typeText == null) {
            read = ScheduleOrError.error(missing(typeKey));
        } else if (typeText.equals(ScheduleType.WEEKLY.name())) {
            read = readWeekly(properties, LAST_HYBRID_KEY_PREFIX);
            if (read.schedule() == null && read.error() == null) {
                // An empty reference is the state without a cycle, which is not one to go back to.
                read = ScheduleOrError.error(emptyReference(LAST_HYBRID_KEY_PREFIX, ScheduleType.WEEKLY));
            }
        } else if (typeText.equals(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS.name())) {
            read = readSingleDay(properties, LAST_HYBRID_KEY_PREFIX);
        } else {
            read = ScheduleOrError.error(unknownValue(typeKey, typeText));
        }
        return new StoredHybrid(Optional.ofNullable(read.schedule()), Optional.ofNullable(read.error())
                .map(error -> LocalizedMessage.of("config.lastHybrid.invalid", configFile.toString(), error)));
    }

    /** Reads a weekly cycle; an empty reference means that there is none. */
    private static ScheduleOrError readWeekly(Properties properties, String prefix) {
        String remoteWeeksKey = prefix + REMOTE_WEEKS_KEY;
        String onSiteWeeksKey = prefix + ON_SITE_WEEKS_KEY;
        String referenceKey = prefix + REFERENCE_WEEK_START_KEY;
        for (String key : List.of(remoteWeeksKey, onSiteWeeksKey, referenceKey)) {
            if (value(properties, key) == null) {
                return ScheduleOrError.error(missing(key));
            }
        }

        Integer remoteWeeks = parseWeeks(value(properties, remoteWeeksKey));
        if (remoteWeeks == null) {
            return ScheduleOrError.error(invalidWeeks(remoteWeeksKey, value(properties, remoteWeeksKey)));
        }
        Integer onSiteWeeks = parseWeeks(value(properties, onSiteWeeksKey));
        if (onSiteWeeks == null) {
            return ScheduleOrError.error(invalidWeeks(onSiteWeeksKey, value(properties, onSiteWeeksKey)));
        }

        String referenceText = value(properties, referenceKey);
        if (referenceText.isEmpty()) {
            return ScheduleOrError.NONE;
        }
        ReferenceOrError reference = parseReference(referenceKey, referenceText);
        return reference.error() != null ? ScheduleOrError.error(reference.error())
                : ScheduleOrError.schedule(new WorkSchedule(reference.weekStart(), remoteWeeks, onSiteWeeks));
    }

    /** A single-day schedule always has a reference: Reset saves the weekly state without one. */
    private static ScheduleOrError readSingleDay(Properties properties, String prefix) {
        String referenceKey = prefix + REFERENCE_WEEK_START_KEY;
        String referenceText = value(properties, referenceKey);
        if (referenceText == null) {
            return ScheduleOrError.error(missing(referenceKey));
        }
        if (referenceText.isEmpty()) {
            return ScheduleOrError.error(emptyReference(prefix, ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS));
        }
        String dayKey = prefix + ON_SITE_DAY_KEY;
        String dayText = value(properties, dayKey);
        if (dayText == null) {
            return ScheduleOrError.error(missing(dayKey));
        }
        Optional<DayOfWeek> onSiteDay = parseEnum(DayOfWeek.class, dayText)
                .filter(day -> day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY);
        if (onSiteDay.isEmpty()) {
            return ScheduleOrError.error(LocalizedMessage.of("config.reason.onSiteDay", dayKey, dayText));
        }
        ReferenceOrError reference = parseReference(referenceKey, referenceText);
        return reference.error() != null ? ScheduleOrError.error(reference.error())
                : ScheduleOrError.schedule(WorkSchedule.singleDayEveryFourWeeks(reference.weekStart(), onSiteDay.get()));
    }

    /** A schedule read from its entries, or the reason they cannot be used, or neither if they hold none. */
    private record ScheduleOrError(WorkSchedule schedule, LocalizedMessage error) {

        static final ScheduleOrError NONE = new ScheduleOrError(null, null);

        static ScheduleOrError schedule(WorkSchedule schedule) {
            return new ScheduleOrError(schedule, null);
        }

        static ScheduleOrError error(LocalizedMessage error) {
            return new ScheduleOrError(null, error);
        }
    }

    private static LocalizedMessage emptyReference(String prefix, ScheduleType type) {
        return LocalizedMessage.of("config.reason.emptyReference", prefix + REFERENCE_WEEK_START_KEY, type.name());
    }

    /** Parses a non-empty reference strictly: an ISO date that falls on a Sunday. */
    private static ReferenceOrError parseReference(String key, String text) {
        LocalDate date;
        try {
            // ISO_LOCAL_DATE resolves strictly: 2026-02-30 or 2026-2-1 are rejected, not adjusted.
            date = LocalDate.parse(text);
        } catch (DateTimeException exception) {
            return new ReferenceOrError(null, LocalizedMessage.of("config.reason.isoDate", key, text));
        }
        if (date.getDayOfWeek() != WorkSchedule.WEEK_START) {
            return new ReferenceOrError(null, LocalizedMessage.of("config.reason.notSunday", key,
                    date.toString(), date.getDayOfWeek().name()));
        }
        return new ReferenceOrError(date, null);
    }

    /** A parsed reference Sunday, or the reason it cannot be used. */
    private record ReferenceOrError(LocalDate weekStart, LocalizedMessage error) {
    }

    private static boolean isKnownSchemaVersion(String schemaVersion) {
        return LEGACY_SCHEMA_VERSION.equals(schemaVersion) || HYBRID_SCHEMA_VERSION.equals(schemaVersion)
                || SCHEMA_VERSION.equals(schemaVersion);
    }

    /** Only the exact constant names are accepted, so that a typing mistake is reported, not guessed. */
    private static <E extends Enum<E>> Optional<E> parseEnum(Class<E> type, String text) {
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equals(text)) {
                return Optional.of(constant);
            }
        }
        return Optional.empty();
    }

    /**
     * Reads the preferences of a file whose schema is known. A missing {@code theme} is the Light
     * theme, and a missing {@code language} English, of files written before they existed: not
     * errors. An invalid value of one does not affect the other, nor the cycle.
     */
    private StoredPreferences readPreferences(Properties properties) {
        Optional<ThemePreference> theme;
        Optional<LocalizedMessage> themeWarning = Optional.empty();
        String themeText = value(properties, THEME_KEY);
        if (themeText == null) {
            theme = Optional.of(ThemePreference.DEFAULT);
        } else {
            theme = ThemePreference.parse(themeText);
            if (theme.isEmpty()) {
                themeWarning = Optional.of(LocalizedMessage.of("config.theme.unknown", configFile.toString(), THEME_KEY,
                        themeText, ThemePreference.DEFAULT.name()));
            }
        }
        String languageText = value(properties, LANGUAGE_KEY);
        Optional<ApplicationLanguage> language = storedLanguage(languageText);
        Optional<LocalizedMessage> languageWarning = Optional.empty();
        if (language.isEmpty()) {
            languageWarning = Optional.of(LocalizedMessage.of("config.language.unknown", configFile.toString(),
                    LANGUAGE_KEY, languageText));
        }
        return new StoredPreferences(theme, themeWarning, language, languageWarning);
    }

    /**
     * The valid language a {@code language} entry holds, read the same way at startup and after a
     * cycle save: a missing entry is English, the default of files written before it existed, and
     * an empty or unknown value holds none.
     */
    private static Optional<ApplicationLanguage> storedLanguage(String text) {
        return text == null ? Optional.of(ApplicationLanguage.DEFAULT) : ApplicationLanguage.parse(text.strip());
    }

    private StoredPlanner readPlanner(Properties properties) {
        List<RegisteredDay> days = new ArrayList<>();
        Optional<LocalizedMessage> holidayWarning = readDays(properties, DayCategory.PUBLIC_HOLIDAY,
                "config.holidays.invalid", days);
        Optional<LocalizedMessage> companyDayWarning = readDays(properties, DayCategory.COMPANY_DAY_OFF,
                "config.companyDays.invalid", days);

        // Each key names one date, so the valid entries of a category never repeat a date.
        HolidayCalendar calendar = HolidayCalendar.of(days);
        String startText = value(properties, VACATION_START_KEY);
        String daysText = value(properties, VACATION_DAYS_KEY);
        if (startText == null && daysText == null) {
            return new StoredPlanner(calendar, holidayWarning, companyDayWarning, Optional.empty(), Optional.empty());
        }
        LocalizedMessage error = null;
        VacationRequest vacation = null;
        if (startText == null || daysText == null) {
            error = missing(startText == null ? VACATION_START_KEY : VACATION_DAYS_KEY);
        } else {
            Optional<LocalDate> start = parsePlannerDate(startText);
            if (start.isEmpty()) {
                error = LocalizedMessage.of("config.reason.plannerDate", VACATION_START_KEY, startText);
            } else if (!VACATION_DAY_COUNT.matcher(daysText).matches()
                    || !VacationRequest.isValidDayCount(Integer.parseInt(daysText))) {
                error = LocalizedMessage.of("config.reason.weeks", VACATION_DAYS_KEY,
                        Integer.toString(VacationRequest.MIN_DAYS), Integer.toString(VacationRequest.MAX_DAYS), daysText);
            } else {
                vacation = new VacationRequest(start.get(), Integer.parseInt(daysText));
            }
        }
        return new StoredPlanner(calendar, holidayWarning, companyDayWarning, Optional.ofNullable(vacation), error == null
                ? Optional.empty() : Optional.of(LocalizedMessage.of("config.vacation.invalid", configFile.toString(), error)));
    }

    /** Adds the valid entries of a category to the days, and returns the warning that names the others. */
    private Optional<LocalizedMessage> readDays(Properties properties, DayCategory category, String warningKey,
            List<RegisteredDay> days) {
        List<String> invalidKeys = new ArrayList<>();
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith(keyPrefix(category))) {
                parseDay(category, key, properties.getProperty(key)).ifPresentOrElse(days::add, () -> invalidKeys.add(key));
            }
        }
        if (invalidKeys.isEmpty()) {
            return Optional.empty();
        }
        invalidKeys.sort(null);
        String named = String.join(", ", invalidKeys.subList(0, Math.min(MAX_NAMED_ENTRIES, invalidKeys.size())));
        return Optional.of(LocalizedMessage.of(invalidKeys.size() > MAX_NAMED_ENTRIES ? warningKey + ".andOthers"
                : warningKey, configFile.toString(), named));
    }

    /** The day an entry holds, or empty if it is not an entry of the category or not a valid one. */
    private static Optional<RegisteredDay> parseDay(DayCategory category, String key, String name) {
        if (!key.startsWith(keyPrefix(category)) || !Holiday.isValidName(name)) {
            return Optional.empty();
        }
        return parsePlannerDate(key.substring(keyPrefix(category).length()))
                .map(date -> RegisteredDay.of(category, date, name));
    }

    /** Parses an ISO date strictly, within the years the planner supports. */
    private static Optional<LocalDate> parsePlannerDate(String text) {
        try {
            return Optional.of(LocalDate.parse(text)).filter(PlannerDates::isSupported);
        } catch (DateTimeException exception) {
            return Optional.empty();
        }
    }

    private static LocalizedMessage missing(String key) {
        return LocalizedMessage.of("config.reason.missing", key);
    }

    private static LocalizedMessage unknownValue(String key, String value) {
        return LocalizedMessage.of("config.reason.unknownValue", key, value);
    }

    private static LocalizedMessage invalidWeeks(String key, String value) {
        return LocalizedMessage.of("config.reason.weeks", key, Integer.toString(WorkSchedule.MIN_WEEKS),
                Integer.toString(WorkSchedule.MAX_WEEKS), value);
    }

    private static String value(Properties properties, String key) {
        String value = properties.getProperty(key);
        return value == null ? null : value.strip();
    }

    private static Integer parseWeeks(String text) {
        if (!WEEK_COUNT.matcher(text).matches()) {
            return null;
        }
        int weeks = Integer.parseInt(text);
        return weeks >= WorkSchedule.MIN_WEEKS && weeks <= WorkSchedule.MAX_WEEKS ? weeks : null;
    }

    /** The file is not usable at all: its preferences are not trusted either. */
    private ConfigLoadResult invalid(LocalizedMessage reason) {
        return invalid(reason, StoredPreferences.UNKNOWN);
    }

    private ConfigLoadResult invalid(LocalizedMessage reason, StoredPreferences preferences) {
        return ConfigLoadResult.invalid(LocalizedMessage.of("config.invalid", configFile.toString(), reason), preferences);
    }

    // ---- Saving ----------------------------------------------------------------------------

    /**
     * Writes the given schedule entries in schema version 3, with the theme the file holds, after
     * removing every schedule entry the new ones do not set, so that no stale value of another
     * type survives. Unrelated entries are kept, and so is the language entry, exactly as written:
     * a cycle save neither adds one nor corrects an invalid one.
     *
     * @param keepLastHybrid whether the file keeps a last hybrid cycle: the one it has active, or
     *                       else the one it already keeps. It is read here, from the file being
     *                       replaced, so that it is always one that was applied and saved
     */
    private SavedPreferences saveCycle(Map<String, String> cycle, boolean keepLastHybrid) throws IOException {
        Map<String, String> entries;
        try {
            entries = readEntries().orElseGet(LinkedHashMap::new);
        } catch (IOException unusableFile) {
            // Generate and Reset replace a file that cannot be used, as they always have; there is
            // nothing in it to keep. If it cannot be read because of a file system error, writing
            // fails too and reports that error.
            entries = new LinkedHashMap<>();
        }
        ThemePreference theme = Optional.ofNullable(entries.get(THEME_KEY)).map(String::strip)
                .flatMap(ThemePreference::parse).orElse(ThemePreference.DEFAULT);
        WorkSchedule replacedCycle = entries.isEmpty() ? null : WorkSchedule.hybridCycleOf(readActiveSchedule(
                toProperties(entries), entries.get(SCHEMA_VERSION_KEY).strip()).schedule());
        if (!keepLastHybrid || replacedCycle != null) {
            entries.keySet().removeIf(key -> key.startsWith(LAST_HYBRID_KEY_PREFIX));
        }
        if (keepLastHybrid && replacedCycle != null) {
            entries.putAll(scheduleEntries(replacedCycle, LAST_HYBRID_KEY_PREFIX));
        }
        SCHEDULE_KEYS.forEach(entries::remove);
        entries.put(SCHEMA_VERSION_KEY, SCHEMA_VERSION);
        entries.putAll(cycle);
        entries.put(THEME_KEY, theme.name());
        write(entries);
        return new SavedPreferences(theme, storedLanguage(entries.get(LANGUAGE_KEY)),
                keepLastHybrid ? readLastHybrid(toProperties(entries)).schedule() : Optional.empty());
    }

    private static Properties toProperties(Map<String, String> entries) {
        Properties properties = new Properties();
        entries.forEach(properties::setProperty);
        return properties;
    }

    /**
     * Reads the entries of the current file, values as written (not stripped), so that a save can
     * keep the ones it does not change.
     *
     * @return the entries, or empty if the file does not exist
     * @throws IOException if the file cannot be read, is not a properties file or has a missing
     *                     or unknown schema version, so that its content cannot be kept
     */
    private Optional<Map<String, String>> readEntries() throws IOException {
        if (Files.notExists(configFile)) {
            return Optional.empty();
        }
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(configFile)) {
            properties.load(input);
        } catch (IllegalArgumentException exception) {
            throw new LocalizedIOException(LocalizedMessage.of("config.unchanged.notProperties", configFile.toString()),
                    exception);
        }
        String schemaVersion = value(properties, SCHEMA_VERSION_KEY);
        if (schemaVersion == null) {
            throw new LocalizedIOException(LocalizedMessage.of("config.unchanged.noSchema", configFile.toString(),
                    SCHEMA_VERSION_KEY));
        }
        if (!isKnownSchemaVersion(schemaVersion)) {
            throw new LocalizedIOException(LocalizedMessage.of("config.unchanged.unknownSchema", configFile.toString(),
                    SCHEMA_VERSION_KEY, schemaVersion));
        }
        Map<String, String> entries = new LinkedHashMap<>();
        for (String key : properties.stringPropertyNames()) {
            entries.put(key, properties.getProperty(key));
        }
        return Optional.of(entries);
    }

    /** Content of a file without a cycle, as created on first start; the preferences are added by the caller. */
    private static Map<String, String> initialEntries() {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put(SCHEMA_VERSION_KEY, SCHEMA_VERSION);
        entries.put(SCHEDULE_TYPE_KEY, ScheduleType.WEEKLY.name());
        entries.put(REMOTE_WEEKS_KEY, String.valueOf(WorkSchedule.DEFAULT_REMOTE_WEEKS));
        entries.put(ON_SITE_WEEKS_KEY, String.valueOf(WorkSchedule.DEFAULT_ON_SITE_WEEKS));
        entries.put(REFERENCE_WEEK_START_KEY, "");
        return entries;
    }

    // ---- Writing ---------------------------------------------------------------------------

    /** Formats the entries: the known keys first, in their usual order, then any others. */
    static String format(Map<String, String> entries) {
        StringBuilder content = new StringBuilder();
        for (String key : KEY_ORDER) {
            if (entries.containsKey(key)) {
                appendEntry(content, key, entries.get(key));
            }
        }
        new TreeMap<>(entries).forEach((key, value) -> {
            if (!KEY_ORDER.contains(key)) {
                appendEntry(content, key, value);
            }
        });
        return content.toString();
    }

    private static void appendEntry(StringBuilder content, String key, String value) {
        escape(content, key);
        content.append('=');
        escape(content, value);
        content.append('\n');
    }

    /**
     * Escapes text so that {@link Properties#load(InputStream)} reads it back unchanged. Ordinary
     * values (numbers, ISO dates, type, day, theme and language names) contain nothing to escape and are written as they are;
     * this matters for hand-edited values that a theme save keeps.
     */
    private static void escape(StringBuilder content, String text) {
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            switch (character) {
                case '\\' -> content.append("\\\\");
                case '\t' -> content.append("\\t");
                case '\n' -> content.append("\\n");
                case '\r' -> content.append("\\r");
                case '\f' -> content.append("\\f");
                case ' ', '=', ':', '#', '!' -> content.append('\\').append(character);
                default -> {
                    if (character < 0x20 || character > 0x7E) {
                        content.append(String.format(Locale.ROOT, "\\u%04X", (int) character));
                    } else {
                        content.append(character);
                    }
                }
            }
        }
    }

    private void write(Map<String, String> entries) throws IOException {
        String content = format(entries);
        Path directory = configFile.getParent();
        Files.createDirectories(directory);
        Path temporaryFile;
        try {
            temporaryFile = Files.createTempFile(directory, configFile.getFileName() + ".", ".tmp");
        } catch (AccessDeniedException exception) {
            // Name the directory the user can fix, not the internal temporary file.
            AccessDeniedException denied = new AccessDeniedException(directory.toString());
            denied.initCause(exception);
            throw denied;
        }
        try {
            // The content is plain ASCII, readable by Properties.load(InputStream).
            Files.writeString(temporaryFile, content, StandardCharsets.ISO_8859_1,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.SYNC);
            try {
                Files.move(temporaryFile, configFile,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                // Some file systems cannot rename atomically. The fallback still replaces the
                // target in one move from a complete temporary file, never truncating it in place.
                Files.move(temporaryFile, configFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException exception) {
            // Never leave temporary files behind, without hiding the original error.
            try {
                Files.deleteIfExists(temporaryFile);
            } catch (IOException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
    }
}
