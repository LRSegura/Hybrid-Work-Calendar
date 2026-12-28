package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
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

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource(delimiter = '|', value = {
                "hybrid-work-calendar-2027-01.ics | hybrid-work-calendar-2027-01.ics",
                "calendar | calendar.ics",
                "calendar.ICS | calendar.ICS",
                "Calendar.Ics | Calendar.Ics",
                "January 2027 | January 2027.ics",
                "calendar 2027.1 | calendar 2027.1.ics",
                "calendario de año | calendario de año.ics",
                ".hidden | .hidden.ics",
                "calendar. | calendar..ics"})
        @DisplayName("No extension receives .ics; an .ics extension in any case is kept, by the same rule as .pdf")
        void icsExtension(String chosen, String expected) {
            Path inFolder = folder.resolve("with space").resolve(chosen);
            assertEquals(folder.resolve("with space").resolve(expected), ExportFiles.withIcsExtension(inFolder));
        }

        @ParameterizedTest
        @CsvSource({"notes.txt, notes.ics", "calendar.pdf, calendar.ics", "calendar.ics.pdf, calendar.ics.ics"})
        @DisplayName("Another extension, .pdf included, is refused for an iCalendar file with a suggestion")
        void otherExtensionRefusedForIcs(String chosen, String suggestion) {
            IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                    () -> ExportFiles.withIcsExtension(folder.resolve(chosen)));
            assertAll(
                    () -> assertTrue(refused.getMessage().contains("\"" + chosen + "\" is not an iCalendar file name"),
                            refused.getMessage()),
                    () -> assertTrue(refused.getMessage().contains("\"" + suggestion + "\""), refused.getMessage()),
                    () -> assertThrows(IllegalArgumentException.class,
                            () -> ExportFiles.withPdfExtension(folder.resolve("calendar.ics")), "and .ics for a PDF"));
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
                    new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1), Horizons.EVERYTHING), file, false);
            try (PDDocument document = Loader.loadPDF(file.toFile())) {
                assertEquals(1, document.getNumberOfPages());
            }
            assertTrue(Files.readString(file, StandardCharsets.ISO_8859_1).startsWith("%PDF-"));
        }
    }

    @Nested
    @DisplayName("Publication")
    class Publication {

        @Test
        @DisplayName("A new file appears only once complete, as a link to the finished temporary file, which then goes")
        void newFileAppearsComplete() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            List<String> steps = new ArrayList<>();
            ExportFiles.Publication published = ExportFiles.write(file, false, output -> {
                output.write(NEW_CONTENT);
                steps.add("writing, destination exists: " + Files.exists(file));
            }, new Delegating() {
                @Override
                public void createLink(Path link, Path existing) throws IOException {
                    steps.add("linking, destination exists: " + Files.exists(link));
                    steps.add("temporary file complete: " + Arrays.equals(NEW_CONTENT, Files.readAllBytes(existing)));
                    super.createLink(link, existing);
                }

                @Override
                public void replaceAtomically(Path source, Path target) {
                    throw new AssertionError("a new file is not moved into place");
                }
            });
            assertAll(
                    () -> assertEquals(List.of("writing, destination exists: false", "linking, destination exists: false",
                            "temporary file complete: true"), steps),
                    () -> assertEquals(new ExportFiles.Publication(file, Optional.empty()), published),
                    () -> assertArrayEquals(NEW_CONTENT, Files.readAllBytes(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("A file another program creates just before publication is kept, and the temporary file removed")
        void fileCreatedJustBeforePublication() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            byte[] otherProgram = "written by another program".getBytes(StandardCharsets.US_ASCII);
            FileAlreadyExistsException refused = assertThrows(FileAlreadyExistsException.class,
                    () -> ExportFiles.write(file, false, output -> output.write(NEW_CONTENT), new Delegating() {
                        @Override
                        public void createLink(Path link, Path existing) throws IOException {
                            Files.write(link, otherProgram);
                            super.createLink(link, existing);
                        }
                    }));
            assertAll(
                    () -> assertEquals(file.toString(), refused.getFile()),
                    () -> assertTrue(refused.getMessage().contains("another program created the file meanwhile"),
                            refused.getMessage()),
                    () -> assertArrayEquals(otherProgram, Files.readAllBytes(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("A confirmed replacement is one atomic move of the complete file, and leaves nothing behind")
        void confirmedReplacementIsAtomicMove() throws IOException {
            Path file = existing("calendar.pdf");
            List<String> steps = new ArrayList<>();
            ExportFiles.Publication published = ExportFiles.write(file, true, output -> output.write(NEW_CONTENT),
                    new Delegating() {
                        @Override
                        public void createLink(Path link, Path existing) {
                            throw new AssertionError("a replacement is not linked");
                        }

                        @Override
                        public void replaceAtomically(Path source, Path target) throws IOException {
                            steps.add("old file kept until the move: " + Arrays.equals(OLD_CONTENT, Files.readAllBytes(target)));
                            steps.add("temporary file complete: " + Arrays.equals(NEW_CONTENT, Files.readAllBytes(source)));
                            super.replaceAtomically(source, target);
                        }
                    });
            assertAll(
                    () -> assertEquals(List.of("old file kept until the move: true", "temporary file complete: true"), steps),
                    () -> assertEquals(new ExportFiles.Publication(file, Optional.empty()), published),
                    () -> assertArrayEquals(NEW_CONTENT, Files.readAllBytes(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("A failed atomic replacement keeps the existing document whole and removes the temporary file")
        void failedReplacementKeepsDocument() throws IOException {
            Path file = existing("calendar.pdf");
            AtomicMoveNotSupportedException failure = new AtomicMoveNotSupportedException("a", "b", "simulated");
            IOException thrown = assertThrows(IOException.class,
                    () -> ExportFiles.write(file, true, output -> output.write(NEW_CONTENT), new Delegating() {
                        @Override
                        public void replaceAtomically(Path source, Path target) throws IOException {
                            throw failure;
                        }
                    }));
            assertAll(
                    () -> assertSame(failure, thrown),
                    () -> assertArrayEquals(OLD_CONTENT, Files.readAllBytes(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("A failed publication of a new file publishes nothing and removes the temporary file")
        void failedNewPublication() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            Path other = existing("other.pdf");
            IOException failure = new IOException("simulated disk failure");
            IOException thrown = assertThrows(IOException.class,
                    () -> ExportFiles.write(file, false, output -> output.write(NEW_CONTENT), new Delegating() {
                        @Override
                        public void createLink(Path link, Path existing) throws IOException {
                            throw failure;
                        }
                    }));
            assertAll(
                    () -> assertSame(failure, thrown),
                    () -> assertArrayEquals(OLD_CONTENT, Files.readAllBytes(other)),
                    () -> assertEquals(List.of(other), filesInFolder()));
        }

        @Test
        @DisplayName("Permission denied while publishing is reported as it is, for the destination")
        void accessDeniedWhilePublishing() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            AccessDeniedException failure = new AccessDeniedException(file.toString());
            IOException thrown = assertThrows(IOException.class,
                    () -> ExportFiles.write(file, false, output -> output.write(NEW_CONTENT), new Delegating() {
                        @Override
                        public void createLink(Path link, Path existing) throws IOException {
                            throw failure;
                        }
                    }));
            assertAll(
                    () -> assertSame(failure, thrown),
                    () -> assertEquals(List.of(), filesInFolder()));
        }

        @Test
        @DisplayName("Without hard links, a new file is refused with a clear reason, never copied or moved into place")
        void hardLinksUnsupported() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            UnsupportedOperationException unsupported = new UnsupportedOperationException("no links here");
            FileSystemException thrown = assertThrows(FileSystemException.class,
                    () -> ExportFiles.write(file, false, output -> output.write(NEW_CONTENT), new Delegating() {
                        @Override
                        public void createLink(Path link, Path existing) {
                            throw unsupported;
                        }

                        @Override
                        public void replaceAtomically(Path source, Path target) {
                            throw new AssertionError("no fallback to a move");
                        }
                    }));
            assertAll(
                    () -> assertEquals(file.toString(), thrown.getFile()),
                    () -> assertEquals(ExportFiles.CANNOT_PUBLISH_NEW, thrown.getReason()),
                    () -> assertSame(unsupported, thrown.getCause()),
                    () -> assertEquals(List.of(), filesInFolder()));
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({"Operation not permitted", "Operation not supported"})
        @DisplayName("A file system that refuses hard links is reported with its own reason, and nothing is published")
        void hardLinksRefused(String reason) throws IOException {
            Path file = folder.resolve("calendar.pdf");
            FileSystemException refusal = new FileSystemException(file.toString(), "temporary", reason);
            FileSystemException thrown = assertThrows(FileSystemException.class,
                    () -> ExportFiles.write(file, false, output -> output.write(NEW_CONTENT), new Delegating() {
                        @Override
                        public void createLink(Path link, Path existing) throws IOException {
                            throw refusal;
                        }
                    }));
            assertAll(
                    () -> assertEquals(file.toString(), thrown.getFile()),
                    () -> assertEquals(ExportFiles.CANNOT_PUBLISH_NEW + ", " + reason, thrown.getReason()),
                    () -> assertNull(thrown.getOtherFile(), "the temporary file is not the user's concern"),
                    () -> assertSame(refusal, thrown.getCause()),
                    () -> assertEquals(List.of(), filesInFolder()));
        }

        @Test
        @DisplayName("A temporary file that cannot be removed after publication is reported, and the document kept")
        void cleanupFailureAfterPublication() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            AccessDeniedException cleanupFailure = new AccessDeniedException("temporary");
            List<Path> temporaryFiles = new ArrayList<>();
            ExportFiles.Publication published = ExportFiles.write(file, false, output -> output.write(NEW_CONTENT),
                    new Delegating() {
                        @Override
                        public void deleteIfExists(Path temporary) throws IOException {
                            temporaryFiles.add(temporary);
                            throw cleanupFailure;
                        }
                    });
            Path temporary = temporaryFiles.getFirst();
            assertAll(
                    () -> assertEquals(1, temporaryFiles.size()),
                    () -> assertEquals(file, published.file()),
                    () -> assertEquals(Optional.of(new ExportFiles.CleanupFailure(temporary, cleanupFailure)),
                            published.cleanupFailure()),
                    () -> assertArrayEquals(NEW_CONTENT, Files.readAllBytes(file)),
                    () -> assertTrue(temporary.getFileName().toString().startsWith(".calendar.pdf."), temporary.toString()),
                    () -> assertEquals(List.of(temporary, file), filesInFolder()),
                    () -> assertTrue(Files.isSameFile(file, temporary), "both names refer to the one document"));
        }

        @Test
        @DisplayName("An unexpected error while removing the temporary file still leaves a successful export")
        void unexpectedCleanupErrorAfterPublication() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            SecurityException denied = new SecurityException("simulated");
            ExportFiles.Publication published = ExportFiles.write(file, false, output -> output.write(NEW_CONTENT),
                    new Delegating() {
                        @Override
                        public void deleteIfExists(Path temporary) {
                            throw denied;
                        }
                    });
            assertAll(
                    () -> assertSame(denied, published.cleanupFailure().orElseThrow().cause().getCause()),
                    () -> assertArrayEquals(NEW_CONTENT, Files.readAllBytes(file)));
        }

        @Test
        @DisplayName("When both publication and cleanup fail, the publication failure is thrown with the cleanup one")
        void cleanupFailureAfterFailedPublication() throws IOException {
            Path file = existing("calendar.pdf");
            IOException failure = new IOException("simulated move failure");
            IOException cleanupFailure = new IOException("simulated cleanup failure");
            IOException thrown = assertThrows(IOException.class,
                    () -> ExportFiles.write(file, true, output -> output.write(NEW_CONTENT), new Delegating() {
                        @Override
                        public void replaceAtomically(Path source, Path target) throws IOException {
                            throw failure;
                        }

                        @Override
                        public void deleteIfExists(Path temporary) throws IOException {
                            throw cleanupFailure;
                        }
                    }));
            assertAll(
                    () -> assertSame(failure, thrown),
                    () -> assertArrayEquals(new Throwable[] {cleanupFailure}, thrown.getSuppressed()),
                    () -> assertArrayEquals(OLD_CONTENT, Files.readAllBytes(file)));
        }

        @Test
        @DisplayName("A generation failure removes the temporary file before anything is published")
        void generationFailurePublishesNothing() throws IOException {
            Path file = folder.resolve("calendar.pdf");
            IOException failure = new IOException("simulated generation failure");
            List<String> published = new ArrayList<>();
            IOException thrown = assertThrows(IOException.class, () -> ExportFiles.write(file, false, output -> {
                output.write(NEW_CONTENT);
                throw failure;
            }, new Delegating() {
                @Override
                public void createLink(Path link, Path existing) {
                    published.add("linked");
                }
            }));
            assertAll(
                    () -> assertSame(failure, thrown),
                    () -> assertEquals(List.of(), published),
                    () -> assertEquals(List.of(), filesInFolder()));
        }

        @Test
        @DisplayName("On POSIX, a new document is not accessible to the group or other users")
        void newDocumentIsPrivate() throws IOException {
            assumePosix();
            Path file = folder.resolve("calendar.pdf");
            ExportFiles.write(file, false, output -> output.write(NEW_CONTENT));
            assertAll(
                    () -> assertArrayEquals(NEW_CONTENT, Files.readAllBytes(file)),
                    () -> assertOwnerOnly(file));
        }

        @Test
        @DisplayName("On POSIX, replacing a private document keeps it private")
        void replacedPrivateDocumentStaysPrivate() throws IOException {
            assumePosix();
            Set<PosixFilePermission> ownerReadWrite = PosixFilePermissions.fromString("rw-------");
            Path file = Files.write(folder.resolve("calendar.pdf"), OLD_CONTENT);
            Files.setPosixFilePermissions(file, ownerReadWrite);
            ExportFiles.write(file, true, output -> output.write(NEW_CONTENT));
            Set<PosixFilePermission> after = Files.getPosixFilePermissions(file);
            assertAll(
                    () -> assertArrayEquals(NEW_CONTENT, Files.readAllBytes(file)),
                    () -> assertTrue(ownerReadWrite.containsAll(after), "access did not widen: " + PosixFilePermissions.toString(after)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @ParameterizedTest(name = "replace existing: {0}")
        @CsvSource({"false", "true"})
        @DisplayName("On POSIX, the temporary file is owner-only while written and when published")
        void temporaryFileIsPrivate(boolean replaceExisting) throws IOException {
            assumePosix();
            Path file = replaceExisting ? existing("calendar.pdf") : folder.resolve("calendar.pdf");
            List<String> checked = new ArrayList<>();
            ExportFiles.write(file, replaceExisting, output -> {
                output.write(NEW_CONTENT);
                Path temporary = temporaryFileOf(file);
                assertOwnerOnly(temporary);
                checked.add("while written");
            }, new Delegating() {
                @Override
                public void createLink(Path link, Path existing) throws IOException {
                    assertArrayEquals(NEW_CONTENT, Files.readAllBytes(existing));
                    assertOwnerOnly(existing);
                    checked.add("before publication");
                    super.createLink(link, existing);
                }

                @Override
                public void replaceAtomically(Path source, Path target) throws IOException {
                    assertArrayEquals(NEW_CONTENT, Files.readAllBytes(source));
                    assertOwnerOnly(source);
                    checked.add("before publication");
                    super.replaceAtomically(source, target);
                }
            });
            assertEquals(List.of("while written", "before publication"), checked);
        }
    }

    private static void assumePosix() {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"), "POSIX permissions");
    }

    /** No group or other-user permission at all, whatever the process's umask. */
    private static void assertOwnerOnly(Path file) throws IOException {
        Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(file);
        Set<PosixFilePermission> shared = EnumSet.complementOf(
                EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
        shared.retainAll(permissions);
        assertEquals(Set.of(), shared, file.getFileName() + " is " + PosixFilePermissions.toString(permissions));
    }

    /** The one hidden temporary file of a destination being written. */
    private Path temporaryFileOf(Path file) throws IOException {
        String prefix = "." + file.getFileName() + ".";
        List<Path> temporary = filesInFolder().stream()
                .filter(path -> path.getFileName().toString().startsWith(prefix) && path.toString().endsWith(".tmp"))
                .toList();
        assertEquals(1, temporary.size(), temporary::toString);
        return temporary.getFirst();
    }

    /** The real file operations; a test overrides the one it makes fail or watches. */
    private static class Delegating implements ExportFiles.FileOperations {

        @Override
        public void createLink(Path link, Path existing) throws IOException {
            ExportFiles.SYSTEM_OPERATIONS.createLink(link, existing);
        }

        @Override
        public void replaceAtomically(Path source, Path target) throws IOException {
            ExportFiles.SYSTEM_OPERATIONS.replaceAtomically(source, target);
        }

        @Override
        public void deleteIfExists(Path file) throws IOException {
            ExportFiles.SYSTEM_OPERATIONS.deleteIfExists(file);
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
