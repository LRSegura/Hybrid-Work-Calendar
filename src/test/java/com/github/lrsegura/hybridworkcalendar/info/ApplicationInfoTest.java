package com.github.lrsegura.hybridworkcalendar.info;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The build information that Maven writes into application-info.properties, and its checks. */
class ApplicationInfoTest {

    private static final URI PROJECT = URI.create("https://github.com/LRSegura/Hybrid-Work-Calendar");

    @TempDir
    Path folder;

    @Nested
    @DisplayName("The filtered resource of this build")
    class Build {

        @Test
        @DisplayName("Holds the POM's exact version and FlatLaf version, its name and project page")
        void filteredByMaven() {
            String projectVersion = System.getProperty("hybridworkcalendar.test.projectVersion");
            String flatLafVersion = System.getProperty("hybridworkcalendar.test.flatlafVersion");
            assertNotNull(projectVersion, "Surefire passes the Maven project version");
            ApplicationInfo info = ApplicationInfo.load();
            assertAll(
                    () -> assertEquals(Optional.of(projectVersion), info.getVersion()),
                    () -> assertEquals(projectVersion, info.getVersionText()),
                    () -> assertEquals(projectVersion.endsWith("-SNAPSHOT"), info.isDevelopmentBuild()),
                    () -> assertEquals(flatLafVersion, info.getFlatLafVersionText()),
                    () -> assertEquals("Hybrid Work Calendar", info.getName()),
                    () -> assertEquals(PROJECT, info.getProjectUrl()),
                    () -> assertEquals(URI.create(PROJECT + "/issues"), info.getIssuesUrl()),
                    () -> assertEquals(List.of(), info.getProblems()));
        }

        @Test
        @DisplayName("Ships no unresolved Maven expression")
        void noPlaceholders() throws IOException {
            URL resource = ApplicationInfo.class.getResource(ApplicationInfo.RESOURCE);
            assertNotNull(resource);
            try (var input = resource.openStream()) {
                String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                assertFalse(text.contains("${"), text);
            }
        }
    }

    @Nested
    @DisplayName("Valid values")
    class Valid {

        @Test
        @DisplayName("A SNAPSHOT version is a development build")
        void snapshot() {
            ApplicationInfo info = ApplicationInfo.of(properties("0.2.0-SNAPSHOT"));
            assertAll(
                    () -> assertEquals("0.2.0-SNAPSHOT", info.getVersionText()),
                    () -> assertTrue(info.isDevelopmentBuild()),
                    () -> assertEquals(List.of(), info.getProblems()));
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"0.2.0", "1.0", "10.20.30", "0.2.0-rc.1"})
        @DisplayName("A stable or other qualified version is shown as it is, without the development indicator")
        void stable(String version) {
            ApplicationInfo info = ApplicationInfo.of(properties(version));
            assertAll(
                    () -> assertEquals(Optional.of(version), info.getVersion()),
                    () -> assertFalse(info.isDevelopmentBuild()));
        }

        @Test
        @DisplayName("Surrounding spaces are removed, and a trailing slash of the project page")
        void trimmed() {
            Properties properties = properties("  0.3.0  ");
            properties.setProperty(ApplicationInfo.URL_KEY, "https://github.com/Example/Project/");
            properties.setProperty(ApplicationInfo.NAME_KEY, " Calendário ");
            ApplicationInfo info = ApplicationInfo.of(properties);
            assertAll(
                    () -> assertEquals("0.3.0", info.getVersionText()),
                    () -> assertEquals("Calendário", info.getName()),
                    () -> assertEquals(URI.create("https://github.com/Example/Project"), info.getProjectUrl()),
                    () -> assertEquals(URI.create("https://github.com/Example/Project/issues"), info.getIssuesUrl()));
        }

        @Test
        @DisplayName("The file is read as UTF-8")
        void utf8() throws IOException {
            Path file = Files.writeString(folder.resolve("info.properties"), """
                    application.name=Calendário
                    application.version=0.2.0
                    application.url=https://github.com/LRSegura/Hybrid-Work-Calendar
                    flatlaf.version=3.8
                    """, StandardCharsets.UTF_8);
            ApplicationInfo info = ApplicationInfo.load(file.toUri().toURL());
            assertAll(
                    () -> assertEquals("Calendário", info.getName()),
                    () -> assertEquals("3.8", info.getFlatLafVersionText()),
                    () -> assertEquals(List.of(), info.getProblems()));
        }
    }

    @Nested
    @DisplayName("Missing or invalid values")
    class Invalid {

        @ParameterizedTest(name = "\"{0}\"")
        @ValueSource(strings = {"", "   ", "${project.version}", "@project.version@", "SNAPSHOT", "version 1",
                "1.0 beta", "-SNAPSHOT", "1..0", "v0.2.0"})
        @DisplayName("A blank, unresolved or malformed version is unknown, and not a development build")
        void version(String version) {
            ApplicationInfo info = ApplicationInfo.of(properties(version));
            assertAll(
                    () -> assertEquals(Optional.empty(), info.getVersion()),
                    () -> assertEquals("Unknown", info.getVersionText()),
                    () -> assertFalse(info.isDevelopmentBuild()),
                    () -> assertEquals(1, info.getProblems().size(), info.getProblems()::toString),
                    () -> assertTrue(info.getProblems().getFirst().startsWith("application.version is not valid"),
                            info.getProblems()::toString));
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"${project.url}", "http://github.com/LRSegura/Hybrid-Work-Calendar",
                "https://example.com/LRSegura/Hybrid-Work-Calendar", "https://github.com/LRSegura",
                "https://github.com/LRSegura/Hybrid-Work-Calendar?tab=readme",
                "https://github.com/LRSegura/Hybrid-Work-Calendar#readme",
                "https://user@github.com/LRSegura/Hybrid-Work-Calendar",
                "https://github.com:8443/LRSegura/Hybrid-Work-Calendar", "javascript:alert(1)", "not a url",
                "https://github.com/LRSegura/Hybrid-Work-Calendar/issues"})
        @DisplayName("A project page that is not an https GitHub project falls back to the established one")
        void projectUrl(String url) {
            Properties properties = properties("0.2.0");
            properties.setProperty(ApplicationInfo.URL_KEY, url);
            ApplicationInfo info = ApplicationInfo.of(properties);
            assertAll(
                    () -> assertEquals(PROJECT, info.getProjectUrl()),
                    () -> assertEquals(URI.create(PROJECT + "/issues"), info.getIssuesUrl()),
                    () -> assertEquals(1, info.getProblems().size(), info.getProblems()::toString));
        }

        @ParameterizedTest(name = "\"{0}\"")
        @ValueSource(strings = {"", "${project.name}"})
        @DisplayName("A blank or unresolved name falls back to Hybrid Work Calendar")
        void name(String name) {
            Properties properties = properties("0.2.0");
            properties.setProperty(ApplicationInfo.NAME_KEY, name);
            assertEquals("Hybrid Work Calendar", ApplicationInfo.of(properties).getName());
        }

        @Test
        @DisplayName("An unresolved FlatLaf version is unknown")
        void flatLafVersion() {
            Properties properties = properties("0.2.0");
            properties.setProperty(ApplicationInfo.FLATLAF_VERSION_KEY, "${flatlaf.version}");
            assertEquals("Unknown", ApplicationInfo.of(properties).getFlatLafVersionText());
        }

        @Test
        @DisplayName("Without the resource (a launch Maven did not build), only the known name and page remain")
        void missingResource() {
            ApplicationInfo info = ApplicationInfo.load(null);
            assertAll(
                    () -> assertEquals("Hybrid Work Calendar", info.getName()),
                    () -> assertEquals("Unknown", info.getVersionText()),
                    () -> assertFalse(info.isDevelopmentBuild()),
                    () -> assertEquals("Unknown", info.getFlatLafVersionText()),
                    () -> assertEquals(PROJECT, info.getProjectUrl()),
                    () -> assertEquals(List.of("application-info.properties is missing"), info.getProblems()));
        }

        @Test
        @DisplayName("An empty resource has every key missing")
        void emptyResource() throws IOException {
            ApplicationInfo info = ApplicationInfo.load(Files.writeString(folder.resolve("empty.properties"), "")
                    .toUri().toURL());
            assertAll(
                    () -> assertEquals("Unknown", info.getVersionText()),
                    () -> assertEquals(List.of("application.name is missing", "application.version is missing",
                            "application.url is missing", "flatlaf.version is missing"), info.getProblems()));
        }

        @Test
        @DisplayName("An unreadable or malformed resource is reported and treated as missing")
        void unreadableResource() throws IOException {
            ApplicationInfo unreadable = ApplicationInfo.load(folder.resolve("absent.properties").toUri().toURL());
            Path malformed = Files.writeString(folder.resolve("malformed.properties"), "application.version=\\uZZZZ\n");
            ApplicationInfo badEscape = ApplicationInfo.load(malformed.toUri().toURL());
            assertAll(
                    () -> assertEquals("Unknown", unreadable.getVersionText()),
                    () -> assertTrue(unreadable.getProblems().getFirst().startsWith("application-info.properties could not be read"),
                            unreadable.getProblems()::toString),
                    () -> assertEquals("Unknown", badEscape.getVersionText()),
                    () -> assertTrue(badEscape.getProblems().getFirst().startsWith("application-info.properties could not be read"),
                            badEscape.getProblems()::toString));
        }
    }

    private static Properties properties(String version) {
        Properties properties = new Properties();
        properties.setProperty(ApplicationInfo.NAME_KEY, "Hybrid Work Calendar");
        properties.setProperty(ApplicationInfo.VERSION_KEY, version);
        properties.setProperty(ApplicationInfo.URL_KEY, PROJECT.toString());
        properties.setProperty(ApplicationInfo.FLATLAF_VERSION_KEY, "3.8");
        return properties;
    }
}
