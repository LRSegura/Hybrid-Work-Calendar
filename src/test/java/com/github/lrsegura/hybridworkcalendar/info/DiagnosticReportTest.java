package com.github.lrsegura.hybridworkcalendar.info;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The runtime facts of the About dialog and the plain text that is copied from it. */
class DiagnosticReportTest {

    private static final Map<String, String> RUNTIME = Map.of(
            "java.version", "25.0.1",
            "os.name", "Linux",
            "os.version", "6.8.0-generic",
            "os.arch", "amd64",
            // Personal values the report must never include.
            "user.name", "alice-private",
            "user.home", "/home/alice-private",
            "user.dir", "/home/alice-private/projects");

    @Test
    @DisplayName("The runtime is read from the Java system properties")
    void runtimeFields() {
        assertEquals(new SystemInformation("25.0.1", "Linux 6.8.0-generic", "amd64"),
                SystemInformation.from(RUNTIME::get));
    }

    @Test
    @DisplayName("A missing or blank property is Unknown; an operating system without version is its name")
    void unknownFields() {
        Map<String, String> partial = new HashMap<>();
        partial.put("java.version", " ");
        partial.put("os.name", "Windows 11");
        assertAll(
                () -> assertEquals(new SystemInformation("Unknown", "Windows 11", "Unknown"),
                        SystemInformation.from(partial::get)),
                () -> assertEquals(new SystemInformation("Unknown", "Unknown", "Unknown"),
                        SystemInformation.from(key -> null)));
    }

    @Test
    @DisplayName("The copied text is deterministic: the name, then one line per field, in order")
    void text() {
        DiagnosticReport report = DiagnosticReport.of(info("0.2.0-SNAPSHOT"), SystemInformation.from(RUNTIME::get));
        assertEquals("""
                Hybrid Work Calendar
                Application version: 0.2.0-SNAPSHOT
                Java version: 25.0.1
                Operating system: Linux 6.8.0-generic
                Architecture: amd64
                FlatLaf version: 3.8
                """, report.toText());
        assertEquals(List.of("Application version", "Java version", "Operating system", "Architecture",
                "FlatLaf version"), report.entries().stream().map(DiagnosticReport.Entry::label).toList());
    }

    @Test
    @DisplayName("Unknown values are written as Unknown, never as null or empty")
    void unknownInText() {
        DiagnosticReport report = DiagnosticReport.of(ApplicationInfo.load(null), SystemInformation.from(key -> null));
        assertEquals("""
                Hybrid Work Calendar
                Application version: Unknown
                Java version: Unknown
                Operating system: Unknown
                Architecture: Unknown
                FlatLaf version: Unknown
                """, report.toText());
    }

    @Test
    @DisplayName("The report of the real runtime holds no user name or folder")
    void noPersonalData() {
        String text = DiagnosticReport.of(ApplicationInfo.load(), SystemInformation.current()).toText();
        String injected = DiagnosticReport.of(info("0.2.0"), SystemInformation.from(RUNTIME::get)).toText();
        assertAll(
                () -> assertFalse(text.contains(System.getProperty("user.home")), text),
                () -> assertFalse(text.contains(System.getProperty("user.dir")), text),
                () -> assertFalse(injected.contains("alice-private"), injected),
                () -> assertEquals(6, text.lines().count(), text));
    }

    private static ApplicationInfo info(String version) {
        Properties properties = new Properties();
        properties.setProperty(ApplicationInfo.NAME_KEY, "Hybrid Work Calendar");
        properties.setProperty(ApplicationInfo.VERSION_KEY, version);
        properties.setProperty(ApplicationInfo.URL_KEY, "https://github.com/LRSegura/Hybrid-Work-Calendar");
        properties.setProperty(ApplicationInfo.FLATLAF_VERSION_KEY, "3.8");
        return ApplicationInfo.of(properties);
    }
}
