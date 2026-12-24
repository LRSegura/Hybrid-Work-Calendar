package com.github.lrsegura.hybridworkcalendar.info;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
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

    /** The facts of the report, in their order. */
    public enum Field {
        APPLICATION_VERSION("Application version"),
        JAVA_VERSION("Java version"),
        OPERATING_SYSTEM("Operating system"),
        ARCHITECTURE("Architecture"),
        FLATLAF_VERSION("FlatLaf version");

        private final String englishLabel;

        Field(String englishLabel) {
            this.englishLabel = englishLabel;
        }

        public String getEnglishLabel() {
            return englishLabel;
        }
    }

    public DiagnosticReport {
        Objects.requireNonNull(applicationName, "Application name must not be null.");
        entries = List.copyOf(entries);
    }

    /** The report of the running build on the running system, in English. */
    public static DiagnosticReport of(ApplicationInfo application, SystemInformation system) {
        return of(application, system, Field::getEnglishLabel, ApplicationInfo.UNKNOWN);
    }

    /**
     * The report of the running build on the running system, with labels in the user's language.
     * The facts themselves are never translated, only a missing one.
     *
     * @param labels  the label of each field
     * @param unknown the text of a fact that is not known, such as {@code Unknown}
     */
    public static DiagnosticReport of(ApplicationInfo application, SystemInformation system,
            Function<Field, String> labels, String unknown) {
        Objects.requireNonNull(labels, "Labels must not be null.");
        Objects.requireNonNull(unknown, "Unknown text must not be null.");
        return new DiagnosticReport(application.getName(), List.of(
                new Entry(labels.apply(Field.APPLICATION_VERSION), application.getVersion().orElse(unknown)),
                new Entry(labels.apply(Field.JAVA_VERSION), known(system.javaVersion(), unknown)),
                new Entry(labels.apply(Field.OPERATING_SYSTEM), known(system.operatingSystem(), unknown)),
                new Entry(labels.apply(Field.ARCHITECTURE), known(system.architecture(), unknown)),
                new Entry(labels.apply(Field.FLATLAF_VERSION),
                        known(application.getFlatLafVersionText(), unknown))));
    }

    /** {@link SystemInformation} and {@link ApplicationInfo} write a missing fact as {@value ApplicationInfo#UNKNOWN}. */
    private static String known(String value, String unknown) {
        return ApplicationInfo.UNKNOWN.equals(value) ? unknown : value;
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
