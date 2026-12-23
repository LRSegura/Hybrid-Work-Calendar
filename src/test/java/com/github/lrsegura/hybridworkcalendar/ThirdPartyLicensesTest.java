package com.github.lrsegura.hybridworkcalendar;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.apache.commons.logging.LogFactory;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.pdfbox.io.RandomAccessRead;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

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
