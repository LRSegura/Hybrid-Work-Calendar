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
import java.time.LocalDate;
import java.util.Objects;
import java.util.Properties;
import java.util.regex.Pattern;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Stores the last applied cycle in a small Java properties file:
 *
 * <pre>
 * schemaVersion=1
 * remoteWeeks=3
 * onSiteWeeks=1
 * referenceWeekStart=2026-12-13
 * </pre>
 *
 * <p>An empty {@code referenceWeekStart} means that no cycle is active. Writes go to a temporary
 * file in the same directory that then replaces the target, so a valid file is never truncated in
 * place. Loading never rewrites an existing file, even when its content is invalid.
 *
 * <p>The methods perform blocking file I/O: call them outside the Event Dispatch Thread. They are
 * synchronized so that two operations never overlap.
 */
public final class ScheduleConfigStore {

    static final String SCHEMA_VERSION_KEY = "schemaVersion";
    static final String REMOTE_WEEKS_KEY = "remoteWeeks";
    static final String ON_SITE_WEEKS_KEY = "onSiteWeeks";
    static final String REFERENCE_WEEK_START_KEY = "referenceWeekStart";

    static final String SCHEMA_VERSION = "1";

    private static final Pattern WEEK_COUNT = Pattern.compile("\\d{1,2}");

    private final Path configFile;

    /**
     * Creates a store for the given file. Its parent directory is created when needed.
     *
     * @param configFile the properties file; tests pass a temporary path
     */
    public ScheduleConfigStore(Path configFile) {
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
     * it creates it without a cycle. An invalid file is reported and left untouched.
     *
     * @return the outcome; never throws for expected file problems
     */
    public synchronized ConfigLoadResult load() {
        if (Files.notExists(configFile)) {
            try {
                write(content(WorkSchedule.DEFAULT_REMOTE_WEEKS, WorkSchedule.DEFAULT_ON_SITE_WEEKS, ""));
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
     * Saves an applied cycle, replacing the previous file.
     *
     * @param schedule the cycle to save
     * @throws IOException if the file could not be written; the previous file is then left as it was
     */
    public synchronized void save(WorkSchedule schedule) throws IOException {
        Objects.requireNonNull(schedule, "Schedule must not be null.");
        write(content(schedule.getRemoteWeeks(), schedule.getOnSiteWeeks(),
                schedule.getReferenceWeekStart().toString()));
    }

    /**
     * Saves the state without a cycle (3 remote weeks, 1 on-site week, no reference).
     *
     * @throws IOException if the file could not be written; the previous file is then left as it was
     */
    public synchronized void saveWithoutCycle() throws IOException {
        write(content(WorkSchedule.DEFAULT_REMOTE_WEEKS, WorkSchedule.DEFAULT_ON_SITE_WEEKS, ""));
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
        if (!SCHEMA_VERSION.equals(schemaVersion)) {
            return invalid("unknown " + SCHEMA_VERSION_KEY + " '" + schemaVersion + "'");
        }

        String remoteWeeksText = value(properties, REMOTE_WEEKS_KEY);
        String onSiteWeeksText = value(properties, ON_SITE_WEEKS_KEY);
        String referenceText = value(properties, REFERENCE_WEEK_START_KEY);
        for (String[] field : new String[][] {
                {REMOTE_WEEKS_KEY, remoteWeeksText},
                {ON_SITE_WEEKS_KEY, onSiteWeeksText},
                {REFERENCE_WEEK_START_KEY, referenceText}}) {
            if (field[1] == null) {
                return invalid("'" + field[0] + "' is missing");
            }
        }

        Integer remoteWeeks = parseWeeks(remoteWeeksText);
        if (remoteWeeks == null) {
            return invalid("'" + REMOTE_WEEKS_KEY + "' must be a whole number between "
                    + WorkSchedule.MIN_WEEKS + " and " + WorkSchedule.MAX_WEEKS + ", but was '" + remoteWeeksText + "'");
        }
        Integer onSiteWeeks = parseWeeks(onSiteWeeksText);
        if (onSiteWeeks == null) {
            return invalid("'" + ON_SITE_WEEKS_KEY + "' must be a whole number between "
                    + WorkSchedule.MIN_WEEKS + " and " + WorkSchedule.MAX_WEEKS + ", but was '" + onSiteWeeksText + "'");
        }

        if (referenceText.isEmpty()) {
            return ConfigLoadResult.noCycle();
        }
        LocalDate referenceWeekStart;
        try {
            // ISO_LOCAL_DATE resolves strictly: 2026-02-30 or 2026-2-1 are rejected, not adjusted.
            referenceWeekStart = LocalDate.parse(referenceText);
        } catch (DateTimeException exception) {
            return invalid("'" + REFERENCE_WEEK_START_KEY + "' must be an ISO date such as 2026-12-13, but was '"
                    + referenceText + "'");
        }
        try {
            return ConfigLoadResult.restored(new WorkSchedule(referenceWeekStart, remoteWeeks, onSiteWeeks));
        } catch (IllegalArgumentException exception) {
            return invalid("'" + REFERENCE_WEEK_START_KEY + "' must be a Sunday, but was "
                    + referenceWeekStart + " (" + referenceWeekStart.getDayOfWeek() + ")");
        }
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

    private ConfigLoadResult invalid(String reason) {
        return ConfigLoadResult.invalid("The configuration file " + configFile + " cannot be used: " + reason
                + ". Starting without a cycle; the file was not changed.");
    }

    // ---- Writing ---------------------------------------------------------------------------

    private static String content(int remoteWeeks, int onSiteWeeks, String referenceWeekStart) {
        return SCHEMA_VERSION_KEY + "=" + SCHEMA_VERSION + "\n"
                + REMOTE_WEEKS_KEY + "=" + remoteWeeks + "\n"
                + ON_SITE_WEEKS_KEY + "=" + onSiteWeeks + "\n"
                + REFERENCE_WEEK_START_KEY + "=" + referenceWeekStart + "\n";
    }

    private void write(String content) throws IOException {
        Path directory = configFile.getParent();
        Files.createDirectories(directory);
        Path temporaryFile = Files.createTempFile(directory, configFile.getFileName() + ".", ".tmp");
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
