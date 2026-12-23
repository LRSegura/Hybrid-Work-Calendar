package com.github.lrsegura.hybridworkcalendar.info;

import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * The runtime the application runs on, for troubleshooting (RF-14): the Java version, the
 * operating system and the architecture, as the running Java reports them. It holds nothing
 * personal: no user name, folder, host name, address or environment variable.
 *
 * @param javaVersion     such as {@code 25.0.1}, or {@value ApplicationInfo#UNKNOWN}
 * @param operatingSystem the name and, if known, the version, or {@value ApplicationInfo#UNKNOWN}
 * @param architecture    such as {@code amd64}, or {@value ApplicationInfo#UNKNOWN}
 */
public record SystemInformation(String javaVersion, String operatingSystem, String architecture) {

    public SystemInformation {
        Objects.requireNonNull(javaVersion, "Java version must not be null.");
        Objects.requireNonNull(operatingSystem, "Operating system must not be null.");
        Objects.requireNonNull(architecture, "Architecture must not be null.");
    }

    /** The running Java's own report. Reading system properties does no I/O. */
    public static SystemInformation current() {
        return from(System::getProperty);
    }

    /**
     * Information from system properties.
     *
     * @param properties gives the value of a system property, or null
     */
    static SystemInformation from(UnaryOperator<String> properties) {
        String javaVersion = known(properties.apply("java.version"));
        String osName = known(properties.apply("os.name"));
        String osVersion = properties.apply("os.version");
        String operatingSystem = osName.equals(ApplicationInfo.UNKNOWN) || osVersion == null || osVersion.isBlank()
                ? osName : osName + " " + osVersion.strip();
        return new SystemInformation(javaVersion, operatingSystem, known(properties.apply("os.arch")));
    }

    private static String known(String value) {
        return value == null || value.isBlank() ? ApplicationInfo.UNKNOWN : value.strip();
    }
}
