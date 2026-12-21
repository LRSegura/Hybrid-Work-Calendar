package com.github.lrsegura.hybridworkcalendar.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;
import java.util.regex.Pattern;

import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult.StoredTheme;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Stores the application configuration, the last applied schedule and the theme, in a small Java
 * properties file. Generate and Reset write schema version 2, which names the schedule type and
 * holds only the entries of that type:
 *
 * <pre>
 * schemaVersion=2
 * scheduleType=WEEKLY
 * remoteWeeks=3
 * onSiteWeeks=1
 * referenceWeekStart=2026-12-13
 * theme=DARK
 * </pre>
 *
 * <pre>
 * schemaVersion=2
 * scheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS
 * referenceWeekStart=2026-11-29
 * onSiteDay=WEDNESDAY
 * theme=DARK
 * </pre>
 *
 * <p>Files of schema version 1, written before single-day schedules existed, have no
 * {@code scheduleType} and always hold a weekly cycle; they are still read as such, and are
 * migrated to version 2 by the next Generate or Reset. A theme save keeps the version of the file.
 * Version 1 applications reject version 2 files as an unknown schema, so they never mistake a
 * single-day schedule for a weekly one.
 *
 * <p>An empty {@code referenceWeekStart} in a weekly entry means that no schedule is active; a
 * single-day schedule always has a reference. {@code theme} is optional: files written before it
 * existed hold the Light theme, and get the property on their next save.
 *
 * <p>This is the only class that writes the file. Every save reads the current file and changes
 * only its own entries, so that saving the cycle keeps the theme and saving the theme keeps the
 * cycle as it is in the file, invalid values included. Writes go to a temporary file in the same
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
    static final String THEME_KEY = "theme";

    /** Weekly cycles only, without {@code scheduleType}: read, and kept by theme saves. */
    static final String LEGACY_SCHEMA_VERSION = "1";
    /** Written by Generate, Reset and the first start. */
    static final String SCHEMA_VERSION = "2";

    /** Order of the known entries in a written file; other entries follow in alphabetical order. */
    private static final List<String> KEY_ORDER = List.of(SCHEMA_VERSION_KEY, SCHEDULE_TYPE_KEY, REMOTE_WEEKS_KEY,
            ON_SITE_WEEKS_KEY, REFERENCE_WEEK_START_KEY, ON_SITE_DAY_KEY, THEME_KEY);

    /** Entries owned by a schedule of each type; a save removes those of the other type. */
    private static final List<String> WEEKLY_KEYS = List.of(REMOTE_WEEKS_KEY, ON_SITE_WEEKS_KEY);
    private static final List<String> SINGLE_DAY_KEYS = List.of(ON_SITE_DAY_KEY);

    private static final Pattern WEEK_COUNT = Pattern.compile("\\d{1,2}");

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
     * it creates it without a cycle and with the Light theme. An invalid file is reported and left
     * untouched.
     *
     * @return the outcome; never throws for expected file problems
     */
    public synchronized ConfigLoadResult load() {
        if (Files.notExists(configFile)) {
            try {
                Map<String, String> entries = initialEntries();
                entries.put(THEME_KEY, ThemePreference.DEFAULT.name());
                write(entries);
                return ConfigLoadResult.created();
            } catch (IOException exception) {
                return ConfigLoadResult.unavailable("Could not create the configuration file "
                        + configFile + " (" + describe(exception) + ").");
            }
        }

        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(configFile)) {
            properties.load(input);
        } catch (IOException exception) {
            return ConfigLoadResult.unavailable("Could not read the configuration file "
                    + configFile + " (" + describe(exception) + ").");
        } catch (IllegalArgumentException exception) {
            // Properties throws this for a malformed Unicode escape sequence.
            return invalid("it is not a valid properties file");
        }
        return validate(properties);
    }

    /**
     * Saves an applied schedule of either type, in schema version 2, keeping the saved theme and
     * any unrelated entries, and removing the entries of the other schedule type. It also replaces
     * a file that cannot be used.
     *
     * @param schedule the schedule to save
     * @return the theme the file holds after the save
     * @throws IOException if the file could not be written; the previous file is then left as it was
     */
    public synchronized ThemePreference saveSchedule(WorkSchedule schedule) throws IOException {
        Objects.requireNonNull(schedule, "Schedule must not be null.");
        Map<String, String> cycle = new LinkedHashMap<>();
        cycle.put(SCHEDULE_TYPE_KEY, schedule.getType().name());
        switch (schedule.getType()) {
            case WEEKLY -> {
                cycle.put(REMOTE_WEEKS_KEY, String.valueOf(schedule.getRemoteWeeks()));
                cycle.put(ON_SITE_WEEKS_KEY, String.valueOf(schedule.getOnSiteWeeks()));
                cycle.put(REFERENCE_WEEK_START_KEY, schedule.getReferenceWeekStart().toString());
            }
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> {
                cycle.put(REFERENCE_WEEK_START_KEY, schedule.getReferenceWeekStart().toString());
                cycle.put(ON_SITE_DAY_KEY, schedule.getOnSiteDay().name());
            }
        }
        return saveCycle(cycle);
    }

    /**
     * Saves the state without a schedule (a weekly cycle of 3 remote weeks and 1 on-site week, no
     * reference), in schema version 2, keeping the saved theme. It also replaces a file that cannot
     * be used.
     *
     * @return the theme the file holds after the save
     * @throws IOException if the file could not be written; the previous file is then left as it was
     */
    public synchronized ThemePreference saveWithoutCycle() throws IOException {
        Map<String, String> cycle = initialEntries();
        cycle.remove(SCHEMA_VERSION_KEY);
        return saveCycle(cycle);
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
     * Describes a file error in plain English for the user.
     *
     * @param exception the error
     * @return a short explanation that includes the affected path when known
     */
    public static String describe(IOException exception) {
        if (exception instanceof AccessDeniedException accessDenied) {
            return "permission denied: " + accessDenied.getFile();
        }
        if (exception instanceof NoSuchFileException noSuchFile) {
            return "not found: " + noSuchFile.getFile();
        }
        if (exception instanceof FileSystemException fileSystem) {
            String reason = fileSystem.getReason() == null ? "file system error" : fileSystem.getReason();
            // For a failed move, the other file is the destination: the configuration file the
            // user knows about, rather than the internal temporary file.
            String file = fileSystem.getOtherFile() != null ? fileSystem.getOtherFile() : fileSystem.getFile();
            return file == null ? reason : reason + ": " + file;
        }
        return exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
    }

    // ---- Reading ---------------------------------------------------------------------------

    private ConfigLoadResult validate(Properties properties) {
        String schemaVersion = value(properties, SCHEMA_VERSION_KEY);
        if (schemaVersion == null) {
            return invalid("'" + SCHEMA_VERSION_KEY + "' is missing");
        }
        if (!isKnownSchemaVersion(schemaVersion)) {
            return invalid("unknown " + SCHEMA_VERSION_KEY + " '" + schemaVersion + "'");
        }
        StoredTheme theme = readTheme(properties);
        if (LEGACY_SCHEMA_VERSION.equals(schemaVersion)) {
            // Version 1 knows weekly cycles only; a scheduleType entry in it is not read.
            return validateWeekly(properties, theme);
        }

        String typeText = value(properties, SCHEDULE_TYPE_KEY);
        if (typeText == null) {
            return invalid("'" + SCHEDULE_TYPE_KEY + "' is missing", theme);
        }
        Optional<ScheduleType> type = parseEnum(ScheduleType.class, typeText);
        if (type.isEmpty()) {
            // An unknown type is never read as weekly: it may come from a newer version.
            return invalid("unknown " + SCHEDULE_TYPE_KEY + " '" + typeText + "'", theme);
        }
        return switch (type.get()) {
            case WEEKLY -> validateWeekly(properties, theme);
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> validateSingleDay(properties, theme);
        };
    }

    private ConfigLoadResult validateWeekly(Properties properties, StoredTheme theme) {
        String remoteWeeksText = value(properties, REMOTE_WEEKS_KEY);
        String onSiteWeeksText = value(properties, ON_SITE_WEEKS_KEY);
        String referenceText = value(properties, REFERENCE_WEEK_START_KEY);
        for (String[] field : new String[][] {
                {REMOTE_WEEKS_KEY, remoteWeeksText},
                {ON_SITE_WEEKS_KEY, onSiteWeeksText},
                {REFERENCE_WEEK_START_KEY, referenceText}}) {
            if (field[1] == null) {
                return invalid("'" + field[0] + "' is missing", theme);
            }
        }

        Integer remoteWeeks = parseWeeks(remoteWeeksText);
        if (remoteWeeks == null) {
            return invalid("'" + REMOTE_WEEKS_KEY + "' must be a whole number between "
                    + WorkSchedule.MIN_WEEKS + " and " + WorkSchedule.MAX_WEEKS + ", but was '" + remoteWeeksText + "'",
                    theme);
        }
        Integer onSiteWeeks = parseWeeks(onSiteWeeksText);
        if (onSiteWeeks == null) {
            return invalid("'" + ON_SITE_WEEKS_KEY + "' must be a whole number between "
                    + WorkSchedule.MIN_WEEKS + " and " + WorkSchedule.MAX_WEEKS + ", but was '" + onSiteWeeksText + "'",
                    theme);
        }

        if (referenceText.isEmpty()) {
            return ConfigLoadResult.noCycle(theme);
        }
        ReferenceOrError reference = parseReference(referenceText);
        if (reference.error() != null) {
            return invalid(reference.error(), theme);
        }
        return ConfigLoadResult.restored(new WorkSchedule(reference.weekStart(), remoteWeeks, onSiteWeeks), theme);
    }

    /** A single-day schedule always has a reference: Reset saves the weekly state without one. */
    private ConfigLoadResult validateSingleDay(Properties properties, StoredTheme theme) {
        String referenceText = value(properties, REFERENCE_WEEK_START_KEY);
        if (referenceText == null) {
            return invalid("'" + REFERENCE_WEEK_START_KEY + "' is missing", theme);
        }
        if (referenceText.isEmpty()) {
            return invalid("'" + REFERENCE_WEEK_START_KEY + "' must not be empty for a "
                    + ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS.name() + " schedule", theme);
        }
        String dayText = value(properties, ON_SITE_DAY_KEY);
        if (dayText == null) {
            return invalid("'" + ON_SITE_DAY_KEY + "' is missing", theme);
        }
        Optional<DayOfWeek> onSiteDay = parseEnum(DayOfWeek.class, dayText)
                .filter(day -> day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY);
        if (onSiteDay.isEmpty()) {
            return invalid("'" + ON_SITE_DAY_KEY + "' must be a working day from MONDAY to FRIDAY, but was '"
                    + dayText + "'", theme);
        }
        ReferenceOrError reference = parseReference(referenceText);
        if (reference.error() != null) {
            return invalid(reference.error(), theme);
        }
        return ConfigLoadResult.restored(
                WorkSchedule.singleDayEveryFourWeeks(reference.weekStart(), onSiteDay.get()), theme);
    }

    /** Parses a non-empty reference strictly: an ISO date that falls on a Sunday. */
    private static ReferenceOrError parseReference(String text) {
        LocalDate date;
        try {
            // ISO_LOCAL_DATE resolves strictly: 2026-02-30 or 2026-2-1 are rejected, not adjusted.
            date = LocalDate.parse(text);
        } catch (DateTimeException exception) {
            return new ReferenceOrError(null, "'" + REFERENCE_WEEK_START_KEY
                    + "' must be an ISO date such as 2026-12-13, but was '" + text + "'");
        }
        if (date.getDayOfWeek() != WorkSchedule.WEEK_START) {
            return new ReferenceOrError(null, "'" + REFERENCE_WEEK_START_KEY + "' must be a Sunday, but was "
                    + date + " (" + date.getDayOfWeek() + ")");
        }
        return new ReferenceOrError(date, null);
    }

    /** A parsed reference Sunday, or the reason it cannot be used. */
    private record ReferenceOrError(LocalDate weekStart, String error) {
    }

    private static boolean isKnownSchemaVersion(String schemaVersion) {
        return LEGACY_SCHEMA_VERSION.equals(schemaVersion) || SCHEMA_VERSION.equals(schemaVersion);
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

    /** A missing {@code theme} is the Light theme of files written before it existed, not an error. */
    private StoredTheme readTheme(Properties properties) {
        String text = value(properties, THEME_KEY);
        if (text == null) {
            return StoredTheme.of(ThemePreference.DEFAULT);
        }
        return ThemePreference.parse(text).map(StoredTheme::of).orElseGet(() -> StoredTheme.invalid(
                "The configuration file " + configFile + " has an unknown " + THEME_KEY + " '" + text
                        + "'; starting with the " + ThemePreference.DEFAULT.name() + " theme. The file was not changed."));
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

    /** The file is not usable at all: its theme is not trusted either. */
    private ConfigLoadResult invalid(String reason) {
        return invalid(reason, StoredTheme.UNKNOWN);
    }

    private ConfigLoadResult invalid(String reason, StoredTheme theme) {
        return ConfigLoadResult.invalid("The configuration file " + configFile + " cannot be used: " + reason
                + ". Starting without a cycle; the file was not changed.", theme);
    }

    // ---- Saving ----------------------------------------------------------------------------

    /**
     * Writes the given schedule entries in schema version 2, with the theme the file holds, after
     * removing every schedule entry the new ones do not set, so that no stale value of the other
     * type survives. Unrelated entries are kept.
     */
    private ThemePreference saveCycle(Map<String, String> cycle) throws IOException {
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
        WEEKLY_KEYS.forEach(entries::remove);
        SINGLE_DAY_KEYS.forEach(entries::remove);
        entries.put(SCHEMA_VERSION_KEY, SCHEMA_VERSION);
        entries.putAll(cycle);
        entries.put(THEME_KEY, theme.name());
        write(entries);
        return theme;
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
            throw new IOException("the configuration file " + configFile
                    + " is not a valid properties file, so it was not changed", exception);
        }
        String schemaVersion = value(properties, SCHEMA_VERSION_KEY);
        if (schemaVersion == null || !isKnownSchemaVersion(schemaVersion)) {
            throw new IOException("the configuration file " + configFile + " has "
                    + (schemaVersion == null ? "no " + SCHEMA_VERSION_KEY : "an unknown " + SCHEMA_VERSION_KEY + " '"
                            + schemaVersion + "'") + ", so it was not changed");
        }
        Map<String, String> entries = new LinkedHashMap<>();
        for (String key : properties.stringPropertyNames()) {
            entries.put(key, properties.getProperty(key));
        }
        return Optional.of(entries);
    }

    /** Content of a file without a cycle, as created on first start; the theme is added by the caller. */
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
     * values (numbers, ISO dates, type, day and theme names) contain nothing to escape and are written as they are;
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
