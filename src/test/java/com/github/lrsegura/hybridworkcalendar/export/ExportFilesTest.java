package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Stream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/** File names of exported documents and their safe writing. */
class ExportFilesTest {

    private static final byte[] OLD_CONTENT = "previous document".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] NEW_CONTENT = "new document".getBytes(StandardCharsets.US_ASCII);

    @TempDir
    Path folder;

    @Nested
    @DisplayName("File names")
    class Names {

        @ParameterizedTest(name = "\"{0}\" -> \"{1}\"")
        @CsvSource(delimiter = '|', value = {
                "hybrid-work-calendar-2027-01.pdf | hybrid-work-calendar-2027-01.pdf",
                "calendar | calendar.pdf",
                "calendar.PDF | calendar.PDF",
                "Calendar.Pdf | Calendar.Pdf",
                "January 2027 | January 2027.pdf",
                "calendar 2027.1 | calendar 2027.1.pdf",
                ".hidden | .hidden.pdf",
                "calendar. | calendar..pdf"})
        @DisplayName("No extension receives .pdf; a .pdf extension in any case is kept")
        void pdfExtension(String chosen, String expected) {
            Path inFolder = folder.resolve("with space").resolve(chosen);
            assertEquals(folder.resolve("with space").resolve(expected), ExportFiles.withPdfExtension(inFolder));
        }

        @Test
        @DisplayName("Another extension is refused with a suggestion, rather than mislabeling a PDF")
        void otherExtensionRefused() {
            IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                    () -> ExportFiles.withPdfExtension(folder.resolve("notes.txt")));
            assertAll(
                    () -> assertTrue(refused.getMessage().contains("\"notes.txt\" is not a PDF file name"), refused.getMessage()),
                    () -> assertTrue(refused.getMessage().contains("\"notes.pdf\""), refused.getMessage()),
                    () -> assertThrows(IllegalArgumentException.class,
                            () -> ExportFiles.withPdfExtension(folder.resolve("calendar.pdf.docx"))));
        }
    }

    @Nested
    @DisplayName("Writing")
    class Writing {

        @Test
        @DisplayName("A new file receives the whole content, and no temporary file remains")
        void newFile() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            ExportFiles.write(file, false, output -> output.write(NEW_CONTENT));
            assertAll(
                    () -> assertArrayEquals(NEW_CONTENT, Files.readAllBytes(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("An existing file is not replaced without the user's agreement, and nothing is generated")
        void existingFileKept() throws IOException {
            Path file = existing("calendar.pdf");
            boolean[] generated = {false};
            FileAlreadyExistsException refused = assertThrows(FileAlreadyExistsException.class,
                    () -> ExportFiles.write(file, false, output -> generated[0] = true));
            assertAll(
                    () -> assertFalse(generated[0]),
                    () -> assertEquals(file.toString(), refused.getFile()),
                    () -> assertArrayEquals(OLD_CONTENT, Files.readAllBytes(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("A file the user agreed to replace is replaced as a whole")
        void confirmedReplacement() throws IOException {
            Path file = existing("calendar.pdf");
            ExportFiles.write(file, true, output -> output.write(NEW_CONTENT));
            assertAll(
                    () -> assertArrayEquals(NEW_CONTENT, Files.readAllBytes(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("A file created by another program after the name was chosen is never replaced")
        void fileAppearingMeanwhileKept() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            byte[] otherProgram = "written by another program".getBytes(StandardCharsets.US_ASCII);
            assertThrows(FileAlreadyExistsException.class, () -> ExportFiles.write(file, false, output -> {
                output.write(NEW_CONTENT);
                Files.write(file, otherProgram);
            }));
            assertAll(
                    () -> assertArrayEquals(otherProgram, Files.readAllBytes(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("A generation failure leaves the existing file whole and no temporary file")
        void generationFailureKeepsFile() throws IOException {
            Path file = existing("calendar.pdf");
            IOException failure = new IOException("simulated generation failure");
            IOException thrown = assertThrows(IOException.class, () -> ExportFiles.write(file, true, output -> {
                output.write(NEW_CONTENT);
                throw failure;
            }));
            assertAll(
                    () -> assertSame(failure, thrown),
                    () -> assertArrayEquals(OLD_CONTENT, Files.readAllBytes(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("An unexpected failure while generating a new file creates no file at all")
        void unexpectedFailureCreatesNothing() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            assertThrows(UncheckedIOException.class, () -> ExportFiles.write(file, false, output -> {
                output.write(NEW_CONTENT);
                throw new UncheckedIOException(new IOException("simulated"));
            }));
            assertEquals(List.of(), filesInFolder());
        }

        @Test
        @DisplayName("A missing folder is reported and not created")
        void missingFolder() {
            Path file = folder.resolve("missing").resolve("calendar.pdf");
            assertThrows(NoSuchFileException.class, () -> ExportFiles.write(file, false, output -> output.write(NEW_CONTENT)));
            assertFalse(Files.exists(folder.resolve("missing")));
        }

        @Test
        @DisplayName("A folder chosen as the file is reported and left as it is")
        void folderAsFile() throws IOException {
            Path directory = Files.createDirectory(folder.resolve("calendar.pdf"));
            Files.write(directory.resolve("inside"), OLD_CONTENT);
            FileSystemException thrown = assertThrows(FileSystemException.class,
                    () -> ExportFiles.write(directory, true, output -> output.write(NEW_CONTENT)));
            assertAll(
                    () -> assertTrue(thrown.getMessage().contains("it is a folder"), thrown.getMessage()),
                    () -> assertArrayEquals(OLD_CONTENT, Files.readAllBytes(directory.resolve("inside"))),
                    () -> assertEquals(List.of(directory), filesInFolder()));
        }

        @Test
        @DisplayName("A folder without write permission is reported, the old file kept, and a retry succeeds")
        void unwritableFolderThenRetry() throws IOException {
            assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"), "POSIX permissions");
            Path file = existing("calendar.pdf");
            Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("r-xr-xr-x"));
            try {
                assumeTrue(!Files.isWritable(folder), "the user can write anywhere, as root can");
                assertThrows(AccessDeniedException.class,
                        () -> ExportFiles.write(file, true, output -> output.write(NEW_CONTENT)));
                assertArrayEquals(OLD_CONTENT, Files.readAllBytes(file));
            } finally {
                Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwxr-xr-x"));
            }
            ExportFiles.write(file, true, output -> output.write(NEW_CONTENT));
            assertAll(
                    () -> assertArrayEquals(NEW_CONTENT, Files.readAllBytes(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("A writer that closes the stream still produces the whole file")
        void writerClosingStream() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            ExportFiles.write(file, false, output -> {
                output.write(NEW_CONTENT);
                output.close();
            });
            assertArrayEquals(NEW_CONTENT, Files.readAllBytes(file));
        }

        @Test
        @DisplayName("The exporter writes a document PDFBox opens, in a folder whose name has spaces")
        void exportedDocumentOpens() throws IOException {
            Path file = Files.createDirectory(folder.resolve("My exports")).resolve("hybrid-work-calendar-2027-01.pdf");
            new PdfCalendarExporter().export(CalendarExportRequest.forMonth(YearMonth.of(2027, 1),
                    new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1)), file, false);
            try (PDDocument document = Loader.loadPDF(file.toFile())) {
                assertEquals(1, document.getNumberOfPages());
            }
            assertTrue(Files.readString(file, StandardCharsets.ISO_8859_1).startsWith("%PDF-"));
        }
    }

    private Path existing(String name) throws IOException {
        return Files.write(folder.resolve(name), OLD_CONTENT);
    }

    /** Every file in the folder, hidden temporary files included. */
    private List<Path> filesInFolder() throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.sorted().toList();
        }
    }
}
