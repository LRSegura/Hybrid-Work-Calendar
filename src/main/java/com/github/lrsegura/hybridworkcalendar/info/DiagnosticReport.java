package com.github.lrsegura.hybridworkcalendar.info;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The system information of the About dialog (RF-14): the same entries are shown in the dialog
 * and copied as plain text, for example into an issue report. Only build and runtime facts; no
 * personal data, configuration or work schedule.
 *
 * @param applicationName the first line of the text
 * @param entries         labeled values, in order
 */
public record DiagnosticReport(String applicationName, List<Entry> entries) {

    /** A labeled value, such as {@code Java version} and {@code 25.0.1}. */
    public record Entry(String label, String value) {

        public Entry {
            Objects.requireNonNull(label, "Label must not be null.");
            Objects.requireNonNull(value, "Value must not be null.");
        }
    }

    public DiagnosticReport {
        Objects.requireNonNull(applicationName, "Application name must not be null.");
        entries = List.copyOf(entries);
    }

    /** The report of the running build on the running system. */
    public static DiagnosticReport of(ApplicationInfo application, SystemInformation system) {
        return new DiagnosticReport(application.getName(), List.of(
                new Entry("Application version", application.getVersionText()),
                new Entry("Java version", system.javaVersion()),
                new Entry("Operating system", system.operatingSystem()),
                new Entry("Architecture", system.architecture()),
                new Entry("FlatLaf version", application.getFlatLafVersionText())));
    }

    /**
     * The report as plain text: the application name, then one {@code Label: value} line per
     * entry, each line ending with a line feed whatever the platform.
     */
    public String toText() {
        return applicationName + "\n" + entries.stream()
                .map(entry -> entry.label() + ": " + entry.value() + "\n")
                .collect(Collectors.joining());
    }
}
