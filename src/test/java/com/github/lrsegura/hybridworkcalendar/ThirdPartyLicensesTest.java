package com.github.lrsegura.hybridworkcalendar;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import com.formdev.flatlaf.FlatLaf;
import org.apache.commons.logging.LogFactory;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.pdfbox.io.RandomAccessRead;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.lrsegura.hybridworkcalendar.info.BundledLibrary;

/**
 * The executable JAR includes the license and notice files of the bundled Apache libraries from
 * {@code META-INF/licenses/}, because their own files share names and would overwrite one another.
 * These tests keep those copies identical to the files in the dependencies actually used, so that
 * updating a library without updating its files fails the build.
 */
class ThirdPartyLicensesTest {

    static Stream<Arguments> bundledFiles() {
        return Stream.of(
                Arguments.of("pdfbox", PDDocument.class, "META-INF/LICENSE", "LICENSE.txt"),
                Arguments.of("pdfbox", PDDocument.class, "META-INF/NOTICE", "NOTICE.txt"),
                Arguments.of("pdfbox-io", RandomAccessRead.class, "META-INF/LICENSE", "LICENSE.txt"),
                Arguments.of("pdfbox-io", RandomAccessRead.class, "META-INF/NOTICE", "NOTICE.txt"),
                Arguments.of("fontbox", TTFParser.class, "META-INF/LICENSE", "LICENSE.txt"),
                Arguments.of("fontbox", TTFParser.class, "META-INF/NOTICE", "NOTICE.txt"),
                Arguments.of("commons-logging", LogFactory.class, "META-INF/LICENSE.txt", "LICENSE.txt"),
                Arguments.of("commons-logging", LogFactory.class, "META-INF/NOTICE.txt", "NOTICE.txt"));
    }

    @ParameterizedTest(name = "{0} {3}")
    @MethodSource("bundledFiles")
    @DisplayName("Each included license or notice is the one in the dependency, byte for byte")
    void sameAsDependency(String artifact, Class<?> libraryClass, String original, String copy)
            throws IOException, URISyntaxException {
        Path jar = Path.of(libraryClass.getProtectionDomain().getCodeSource().getLocation().toURI());
        assertTrue(jar.getFileName().toString().startsWith(artifact + "-"), jar::toString);
        byte[] expected;
        try (FileSystem jarFiles = FileSystems.newFileSystem(jar)) {
            expected = Files.readAllBytes(jarFiles.getPath(original));
        }
        assertArrayEquals(expected, resource("META-INF/licenses/" + artifact + "/" + copy),
                () -> "Copy " + original + " from " + jar.getFileName() + " to META-INF/licenses/" + artifact + "/" + copy);
    }

    @Test
    @DisplayName("META-INF/NOTICE names the license of every library in the JAR")
    void noticeNamesEveryLicense() throws IOException {
        String notice = new String(resource("META-INF/NOTICE"), StandardCharsets.UTF_8);
        for (String expected : new String[] {"MIT License", "META-INF/LICENSE-hybrid-work-calendar.txt",
                "FlatLaf", "META-INF/LICENSE.", "Apache PDFBox", "META-INF/licenses/pdfbox/",
                "META-INF/licenses/pdfbox-io/", "META-INF/licenses/fontbox/", "Apache Commons Logging",
                "META-INF/licenses/commons-logging/"}) {
            assertTrue(notice.contains(expected), () -> "META-INF/NOTICE does not mention " + expected);
        }
    }

    static Stream<Arguments> bundledLibraries() {
        return Stream.of(
                Arguments.of("com.formdev:flatlaf", FlatLaf.class),
                Arguments.of("org.apache.pdfbox:pdfbox", PDDocument.class),
                Arguments.of("org.apache.pdfbox:pdfbox-io", RandomAccessRead.class),
                Arguments.of("org.apache.pdfbox:fontbox", TTFParser.class),
                Arguments.of("commons-logging:commons-logging", LogFactory.class));
    }

    @Test
    @DisplayName("The About dialog lists exactly the libraries bundled in the JAR, test libraries excluded")
    void aboutListsBundledLibraries() {
        assertEquals(bundledLibraries().map(arguments -> arguments.get()[0]).toList(),
                BundledLibrary.ALL.stream().map(BundledLibrary::artifact).toList());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("bundledLibraries")
    @DisplayName("Each library the About dialog lists is the dependency in use, with its license files in the JAR")
    void aboutLibraryMatchesDependency(String artifact, Class<?> libraryClass) throws IOException, URISyntaxException {
        BundledLibrary library = BundledLibrary.ALL.stream().filter(candidate -> candidate.artifact().equals(artifact))
                .findFirst().orElseThrow();
        Path jar = Path.of(libraryClass.getProtectionDomain().getCodeSource().getLocation().toURI());
        String artifactId = artifact.substring(artifact.indexOf(':') + 1);
        String notice = new String(resource("META-INF/NOTICE"), StandardCharsets.UTF_8);
        assertAll(
                () -> assertTrue(jar.getFileName().toString().startsWith(artifactId + "-"), jar::toString),
                () -> assertEquals("Apache License 2.0", library.license()),
                () -> assertTrue(notice.contains(library.name()), () -> "META-INF/NOTICE does not name " + library.name()));
        for (String file : library.licenseFiles()) {
            if (file.equals("META-INF/LICENSE")) {
                // FlatLaf's own license, which Shade keeps in the JAR from FlatLaf's JAR.
                try (FileSystem jarFiles = FileSystems.newFileSystem(jar)) {
                    assertTrue(Files.isRegularFile(jarFiles.getPath(file)), file);
                }
            } else {
                assertTrue(resource(file).length > 0, file);
            }
        }
    }

    @Test
    @DisplayName("Every folder of META-INF/licenses belongs to a library the About dialog lists")
    void everyLicenseFolderListed() throws IOException, URISyntaxException {
        Path classes = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<String> folders;
        try (Stream<Path> entries = Files.list(classes.resolve("META-INF/licenses"))) {
            folders = entries.map(path -> "META-INF/licenses/" + path.getFileName() + "/").sorted().toList();
        }
        List<String> listed = BundledLibrary.ALL.stream().flatMap(library -> library.licenseFiles().stream())
                .filter(file -> file.startsWith("META-INF/licenses/"))
                .map(file -> file.substring(0, file.lastIndexOf('/') + 1)).distinct().sorted().toList();
        assertEquals(folders, listed);
    }

    /**
     * A file of the application's own resources. The class loader cannot be asked by name, since
     * the dependencies hold files of the same names, such as {@code META-INF/NOTICE}.
     */
    private static byte[] resource(String name) throws IOException {
        try {
            Path classes = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            assertTrue(Files.isDirectory(classes), classes::toString);
            return Files.readAllBytes(classes.resolve(name));
        } catch (URISyntaxException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
