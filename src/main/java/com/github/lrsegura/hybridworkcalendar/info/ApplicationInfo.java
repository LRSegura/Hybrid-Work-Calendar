package com.github.lrsegura.hybridworkcalendar.info;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * What the application knows about its own build: its name, its version, its project page and the
 * FlatLaf version it was built with (RF-14).
 *
 * <p>The values come from {@code application-info.properties}, next to this class, which Maven
 * completes from {@code pom.xml} when it builds the application: the POM stays the only place
 * that states the version. A value that is missing, blank, malformed or still a Maven expression
 * (a launch from source files that Maven did not process) is not shown as if it were real: the
 * version and the FlatLaf version are then unknown, and the name and project page fall back to
 * the established ones. The problems are logged; the application starts anyway.
 *
 * <p>Immutable, and independent of Swing and of the work schedule.
 */
public final class ApplicationInfo {

    /** Shown for a value the build did not provide. */
    public static final String UNKNOWN = "Unknown";

    /** The metadata resource, relative to this class. */
    static final String RESOURCE = "application-info.properties";
    static final String NAME_KEY = "application.name";
    static final String VERSION_KEY = "application.version";
    static final String URL_KEY = "application.url";
    static final String FLATLAF_VERSION_KEY = "flatlaf.version";

    static final String DEFAULT_NAME = "Hybrid Work Calendar";
    static final URI DEFAULT_PROJECT_URL = URI.create("https://github.com/LRSegura/Hybrid-Work-Calendar");

    private static final String SNAPSHOT_SUFFIX = "-SNAPSHOT";
    private static final String PROJECT_HOST = "github.com";
    private static final int MAXIMUM_NAME_LENGTH = 80;
    /** A version such as 0.2.0, 0.2.0-SNAPSHOT or 3.8: digits first, then no spaces or expressions. */
    private static final Pattern VERSION = Pattern.compile("[0-9]+(\\.[0-9]+)*([-.+][0-9A-Za-z][0-9A-Za-z.+-]*)?");
    /** The path of a project: /owner/repository. */
    private static final Pattern PROJECT_PATH = Pattern.compile("/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+");

    private static final Logger LOGGER = System.getLogger(ApplicationInfo.class.getName());

    private final String name;
    private final Optional<String> version;
    private final URI projectUrl;
    private final Optional<String> flatLafVersion;
    private final List<String> problems;

    private ApplicationInfo(String name, Optional<String> version, URI projectUrl, Optional<String> flatLafVersion,
            List<String> problems) {
        this.name = name;
        this.version = version;
        this.projectUrl = projectUrl;
        this.flatLafVersion = flatLafVersion;
        this.problems = List.copyOf(problems);
    }

    /**
     * Reads the build information of the running application. It reads a resource, so it is
     * called once at startup, before the window exists, not on the Event Dispatch Thread.
     */
    public static ApplicationInfo load() {
        ApplicationInfo info = load(ApplicationInfo.class.getResource(RESOURCE));
        if (!info.problems.isEmpty()) {
            LOGGER.log(Level.WARNING, "Incomplete build information (" + String.join("; ", info.problems)
                    + "). This happens when the application is started without being built by Maven.");
        }
        return info;
    }

    /**
     * Reads build information from a resource.
     *
     * @param resource the metadata resource, or null if it is missing
     */
    static ApplicationInfo load(URL resource) {
        if (resource == null) {
            return of(new Properties(), List.of(RESOURCE + " is missing"));
        }
        Properties properties = new Properties();
        try (InputStream input = resource.openStream();
                Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException | IllegalArgumentException exception) {
            // IllegalArgumentException: a malformed \\u escape in the file.
            return of(new Properties(), List.of(RESOURCE + " could not be read: " + exception.getMessage()));
        }
        return of(properties, List.of());
    }

    /**
     * Build information from metadata values given directly, each checked as {@link #load()}
     * checks the resource's; used to show other builds, such as a stable version, in tests.
     *
     * @param properties values under the keys of {@code application-info.properties}
     */
    public static ApplicationInfo of(Properties properties) {
        Objects.requireNonNull(properties, "Properties must not be null.");
        return of(properties, List.of());
    }

    private static ApplicationInfo of(Properties properties, List<String> earlierProblems) {
        List<String> problems = new ArrayList<>(earlierProblems);
        boolean missingResource = !earlierProblems.isEmpty();
        Optional<String> name = value(properties, NAME_KEY)
                .filter(candidate -> candidate.length() <= MAXIMUM_NAME_LENGTH);
        Optional<String> version = value(properties, VERSION_KEY).filter(ApplicationInfo::isVersion);
        Optional<URI> projectUrl = value(properties, URL_KEY).flatMap(ApplicationInfo::projectUrl);
        Optional<String> flatLafVersion = value(properties, FLATLAF_VERSION_KEY).filter(ApplicationInfo::isVersion);
        if (!missingResource) {
            reportInvalid(problems, properties, NAME_KEY, name);
            reportInvalid(problems, properties, VERSION_KEY, version);
            reportInvalid(problems, properties, URL_KEY, projectUrl);
            reportInvalid(problems, properties, FLATLAF_VERSION_KEY, flatLafVersion);
        }
        return new ApplicationInfo(name.orElse(DEFAULT_NAME), version, projectUrl.orElse(DEFAULT_PROJECT_URL),
                flatLafVersion, problems);
    }

    private static void reportInvalid(List<String> problems, Properties properties, String key, Optional<?> valid) {
        if (valid.isPresent()) {
            return;
        }
        String raw = properties.getProperty(key);
        problems.add(raw == null ? key + " is missing" : key + " is not valid: '" + raw.strip() + "'");
    }

    /** A trimmed, nonblank value that is not an unresolved Maven expression. */
    private static Optional<String> value(Properties properties, String key) {
        String raw = properties.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String value = raw.strip();
        return value.contains("${") || value.startsWith("@") ? Optional.empty() : Optional.of(value);
    }

    private static boolean isVersion(String value) {
        return VERSION.matcher(value).matches();
    }

    /**
     * The project page, if it is an https address of a GitHub project, so that its issue tracker
     * is the same project's. A trailing slash is removed.
     */
    private static Optional<URI> projectUrl(String value) {
        String withoutSlash = value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
        try {
            URI uri = new URI(withoutSlash);
            boolean valid = "https".equals(uri.getScheme()) && uri.getRawUserInfo() == null
                    && PROJECT_HOST.equals(uri.getHost() == null ? null : uri.getHost().toLowerCase(Locale.ROOT))
                    && uri.getPort() == -1 && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && uri.getRawPath() != null && PROJECT_PATH.matcher(uri.getRawPath()).matches();
            return valid ? Optional.of(uri) : Optional.empty();
        } catch (URISyntaxException exception) {
            return Optional.empty();
        }
    }

    /** The application name, such as {@code Hybrid Work Calendar}. */
    public String getName() {
        return name;
    }

    /** The exact Maven version of the running build, such as {@code 0.2.0-SNAPSHOT}; empty if unknown. */
    public Optional<String> getVersion() {
        return version;
    }

    /** The version, or {@value #UNKNOWN}. */
    public String getVersionText() {
        return version.orElse(UNKNOWN);
    }

    /** True for a known version ending in {@code -SNAPSHOT}; never for an unknown version. */
    public boolean isDevelopmentBuild() {
        return version.map(known -> known.endsWith(SNAPSHOT_SUFFIX)).orElse(false);
    }

    /** The project page, such as {@code https://github.com/LRSegura/Hybrid-Work-Calendar}. */
    public URI getProjectUrl() {
        return projectUrl;
    }

    /** The issue tracker of the same project. */
    public URI getIssuesUrl() {
        return URI.create(projectUrl + "/issues");
    }

    /** The FlatLaf version the application was built with, or {@value #UNKNOWN}. */
    public String getFlatLafVersionText() {
        return flatLafVersion.orElse(UNKNOWN);
    }

    /** What was missing or invalid in the build information; empty for a normal build. */
    public List<String> getProblems() {
        return problems;
    }

    @Override
    public String toString() {
        return name + " " + getVersionText();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ApplicationInfo info && name.equals(info.name) && version.equals(info.version)
                && projectUrl.equals(info.projectUrl) && flatLafVersion.equals(info.flatLafVersion);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, version, projectUrl, flatLafVersion);
    }
}
