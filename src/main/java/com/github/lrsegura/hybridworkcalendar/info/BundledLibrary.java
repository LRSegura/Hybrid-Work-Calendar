package com.github.lrsegura.hybridworkcalendar.info;

import java.util.List;
import java.util.Objects;

/**
 * A third-party library distributed inside the application, as the About dialog summarizes it
 * (RF-14). The legal texts themselves are the files in the executable JAR: {@code META-INF/NOTICE}
 * and the {@code licenseFiles} of each library.
 *
 * @param name         such as {@code Apache PDFBox}
 * @param artifact     the Maven artifact, such as {@code org.apache.pdfbox:pdfbox}
 * @param license      such as {@code Apache License 2.0}
 * @param licenseFiles where the JAR holds the library's license and notice
 */
public record BundledLibrary(String name, String artifact, String license, List<String> licenseFiles) {

    private static final String APACHE_2 = "Apache License 2.0";

    /**
     * Every runtime library in the executable JAR: FlatLaf and Apache PDFBox with the libraries
     * PDFBox requires. Test-only libraries are not distributed and are not listed.
     */
    public static final List<BundledLibrary> ALL = List.of(
            new BundledLibrary("FlatLaf", "com.formdev:flatlaf", APACHE_2, List.of("META-INF/LICENSE")),
            apache("Apache PDFBox", "org.apache.pdfbox:pdfbox", "pdfbox"),
            apache("Apache PDFBox io", "org.apache.pdfbox:pdfbox-io", "pdfbox-io"),
            apache("Apache FontBox", "org.apache.pdfbox:fontbox", "fontbox"),
            apache("Apache Commons Logging", "commons-logging:commons-logging", "commons-logging"));

    public BundledLibrary {
        Objects.requireNonNull(name, "Name must not be null.");
        Objects.requireNonNull(artifact, "Artifact must not be null.");
        Objects.requireNonNull(license, "License must not be null.");
        licenseFiles = List.copyOf(licenseFiles);
    }

    /** An Apache library whose license and notice copies are in {@code META-INF/licenses/<folder>/}. */
    private static BundledLibrary apache(String name, String artifact, String folder) {
        String files = "META-INF/licenses/" + folder + "/";
        return new BundledLibrary(name, artifact, APACHE_2, List.of(files + "LICENSE.txt", files + "NOTICE.txt"));
    }
}
