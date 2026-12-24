package com.github.lrsegura.hybridworkcalendar.export;

import java.io.BufferedOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedIllegalArgumentException;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedReason;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * File names and safe writing of exported documents.
 *
 * <p>A document is first written completely to a temporary file next to the destination, forced
 * to the storage device and closed, then published under its final name in a single operation, so
 * the destination never shows an incomplete document:
 *
 * <ul>
 *   <li>A new file is published as a hard link to the temporary file, which the file system
 *       creates only if no file has that name: a file that appeared after the user chose a new
 *       name is never replaced. A file system without hard links cannot publish a new file this
 *       way; the export then fails with a message saying so, rather than falling back to a copy
 *       that would show a partial file, or to a move that might replace a file.</li>
 *   <li>A file the user agreed to replace is replaced in a single atomic move; if the file system
 *       cannot do that, the export fails rather than truncating the existing file.</li>
 * </ul>
 *
 * <p>On failure the temporary file is removed and an existing file is left as it was. Once the
 * document is published, the export has succeeded: if the temporary file then cannot be removed,
 * the {@link Publication} says so, and the published document stays. Nothing else is written.
 */
public final class ExportFiles {

    private static final String PDF_EXTENSION = ".pdf";
    private static final String ICS_EXTENSION = ".ics";
    /**
     * What counts as a file extension: letters and digits, at least one of them a letter. A name
     * such as {@code calendar 2027.1} has no extension and receives {@code .pdf} or {@code .ics}.
     */
    private static final Pattern EXTENSION = Pattern.compile("[A-Za-z0-9]*[A-Za-z][A-Za-z0-9]*");

    /** Why a new file cannot be published, on a file system without hard links. */
    /** The English reason of {@link #cannotPublishNew}, as {@link FileSystemException#getReason()} gives it. */
    static final String CANNOT_PUBLISH_NEW = "this folder's file system cannot create the file safely";

    private static final Logger LOGGER = System.getLogger(ExportFiles.class.getName());

    /** The file system operations that publish a document. */
    static final FileOperations SYSTEM_OPERATIONS = new FileOperations() {
        @Override
        public void createLink(Path link, Path existing) throws IOException {
            Files.createLink(link, existing);
        }

        @Override
        public void replaceAtomically(Path source, Path target) throws IOException {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }

        @Override
        public void deleteIfExists(Path file) throws IOException {
            Files.deleteIfExists(file);
        }
    };

    private ExportFiles() {
    }

    /**
     * The file system operations that publish a document and remove its temporary file. Tests
     * replace them to make one fail at a chosen moment; the application always uses
     * {@link #SYSTEM_OPERATIONS}.
     */
    interface FileOperations {

        /** As {@link Files#createLink}: fails if {@code link} exists. */
        void createLink(Path link, Path existing) throws IOException;

        /** As {@link Files#move} with {@code ATOMIC_MOVE} and {@code REPLACE_EXISTING}. */
        void replaceAtomically(Path source, Path target) throws IOException;

        /** As {@link Files#deleteIfExists}. */
        void deleteIfExists(Path file) throws IOException;
    }

    /**
     * A published document.
     *
     * @param file           the document, complete under its final name
     * @param cleanupFailure why its temporary file, which is still there, could not be removed;
     *                       empty when it was removed
     */
    public record Publication(Path file, Optional<CleanupFailure> cleanupFailure) {

        public Publication {
            Objects.requireNonNull(file, "File must not be null.");
            Objects.requireNonNull(cleanupFailure, "Cleanup failure must not be null; use Optional.empty().");
        }
    }

    /**
     * A temporary file left behind next to a published document.
     *
     * @param temporaryFile the file that remains, and that the user can delete
     * @param cause         why it could not be removed
     */
    public record CleanupFailure(Path temporaryFile, IOException cause) {

        public CleanupFailure {
            Objects.requireNonNull(temporaryFile, "Temporary file must not be null.");
            Objects.requireNonNull(cause, "Cause must not be null.");
        }
    }

    /** Writes the content of a document to a stream, which the writer does not need to close. */
    @FunctionalInterface
    public interface ContentWriter {

        void writeTo(OutputStream output) throws IOException;
    }

    /**
     * Gives a chosen file the {@code .pdf} extension. A name without extension receives it; a
     * {@code .pdf} extension in any case is kept as it is.
     *
     * @param chosen the file the user chose
     * @return the file to write
     * @throws LocalizedIllegalArgumentException with a message for the user, if the name has
     *                                           another extension, which would mislabel a PDF document
     */
    public static Path withPdfExtension(Path chosen) {
        return withExtension(chosen, PDF_EXTENSION, "export.name.notPdf", "export.pdf.document");
    }

    /**
     * Gives a chosen file the {@code .ics} extension, by the same rule as
     * {@link #withPdfExtension}: a name without extension receives it, an {@code .ics} extension in
     * any case is kept, and another extension is refused.
     *
     * @param chosen the file the user chose
     * @return the file to write
     * @throws LocalizedIllegalArgumentException with a message for the user, if the name has
     *                                           another extension, which would mislabel an iCalendar file
     */
    public static Path withIcsExtension(Path chosen) {
        return withExtension(chosen, ICS_EXTENSION, "export.name.notIcs", "export.ics.document");
    }

    /**
     * @param wrongName   the message key of a name with another extension: {@code "x" is not a PDF file name}
     * @param documentKey the message key of what the file holds: {@code PDF document}
     */
    private static Path withExtension(Path chosen, String extension, String wrongName, String documentKey) {
        Objects.requireNonNull(chosen, "File must not be null.");
        Path fileName = chosen.getFileName();
        if (fileName == null) {
            throw new LocalizedIllegalArgumentException(LocalizedMessage.of("export.name.missing",
                    LocalizedMessage.of(documentKey)));
        }
        String name = fileName.toString();
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || !EXTENSION.matcher(name.substring(dot + 1)).matches()) {
            return chosen.resolveSibling(name + extension);
        }
        if (name.substring(dot).toLowerCase(Locale.ROOT).equals(extension)) {
            return chosen;
        }
        throw new LocalizedIllegalArgumentException(LocalizedMessage.of(wrongName, name, extension,
                name.substring(0, dot) + extension));
    }

    /**
     * Writes a file safely.
     *
     * @param destination     the file to write, in an existing folder
     * @param replaceExisting true if the user agreed to replace an existing file
     * @param content         writes the complete content
     * @return the published file, and whether its temporary file was left behind
     * @throws FileAlreadyExistsException if the file exists and may not be replaced
     * @throws NoSuchFileException        if the folder does not exist
     * @throws IOException                if the file cannot be written, or cannot be published in
     *                                    one operation; nothing is published, and the existing
     *                                    file, if any, is left unchanged
     */
    public static Publication write(Path destination, boolean replaceExisting, ContentWriter content)
            throws IOException {
        return write(destination, replaceExisting, content, SYSTEM_OPERATIONS);
    }

    /** {@link #write(Path, boolean, ContentWriter)} with the given file operations, for tests. */
    static Publication write(Path destination, boolean replaceExisting, ContentWriter content,
            FileOperations operations) throws IOException {
        Objects.requireNonNull(content, "Content must not be null.");
        Objects.requireNonNull(operations, "File operations must not be null.");
        Path file = destination.toAbsolutePath();
        Path folder = file.getParent();
        if (folder == null || !Files.isDirectory(folder)) {
            throw new NoSuchFileException(String.valueOf(folder), null, "the folder does not exist");
        }
        if (Files.isDirectory(file)) {
            throw new Problem(file.toString(), LocalizedMessage.of("export.file.isFolder"));
        }
        if (!replaceExisting && Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new AlreadyExists(file.toString(), LocalizedMessage.of("export.file.alreadyExists"));
        }

        // Hidden, and named after the destination, so that a leftover is recognizable; it is in
        // the same folder, and so on the same file system, for a hard link or an atomic replacement.
        Path temporary = Files.createTempFile(folder, "." + file.getFileName() + ".", ".tmp");
        try {
            writeCompletely(temporary, content);
            if (replaceExisting) {
                // Never falls back to a non-atomic move, which could leave a half-replaced file.
                // The move leaves no temporary file behind.
                operations.replaceAtomically(temporary, file);
                return new Publication(file, Optional.empty());
            }
            publishNew(temporary, file, operations);
        } catch (IOException | RuntimeException exception) {
            // Nothing was published: the failure is the export's, and the temporary file goes.
            try {
                operations.deleteIfExists(temporary);
            } catch (IOException | RuntimeException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
        // The document is published: from here on, a failure only leaves the temporary file.
        return new Publication(file, removeAfterPublication(temporary, file, operations));
    }

    /** Writes the content and forces it to the storage device before it is published. */
    private static void writeCompletely(Path temporary, ContentWriter content) throws IOException {
        try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            OutputStream output = new BufferedOutputStream(new FilterOutputStream(Channels.newOutputStream(channel)) {
                // The channel stays open until the content is forced, whatever the writer closes.
                @Override
                public void close() throws IOException {
                    flush();
                }

                @Override
                public void write(byte[] bytes, int offset, int length) throws IOException {
                    out.write(bytes, offset, length);
                }
            });
            content.writeTo(output);
            output.flush();
            channel.force(true);
        }
    }

    /**
     * Publishes the complete temporary file under the destination's name as a hard link: one
     * operation, which fails if a file has that name, so a file created by another program in the
     * meantime is never replaced, and which copies nothing, so the destination never holds part of
     * the document. The temporary name still refers to the document until it is removed.
     */
    private static void publishNew(Path temporary, Path file, FileOperations operations) throws IOException {
        try {
            operations.createLink(file, temporary);
        } catch (FileAlreadyExistsException exception) {
            throw new AlreadyExists(file.toString(), LocalizedMessage.of("export.file.createdMeanwhile"));
        } catch (UnsupportedOperationException exception) {
            throw cannotPublishNew(file, exception);
        } catch (FileSystemException exception) {
            if (exception instanceof AccessDeniedException || exception instanceof NoSuchFileException) {
                throw exception;
            }
            // Typically a file system without hard links, such as FAT, exFAT or some network
            // shares ("Operation not permitted" or "Operation not supported").
            throw cannotPublishNew(file, exception);
        }
    }

    /**
     * The failure to report when the file system cannot create the new file as a hard link. The
     * file system's own reason, such as "Operation not permitted", is kept in the message and the
     * cause.
     */
    private static FileSystemException cannotPublishNew(Path file, Exception cause) {
        String systemReason = cause instanceof FileSystemException fileSystem ? fileSystem.getReason() : null;
        FileSystemException exception = new Problem(file.toString(), systemReason == null
                ? LocalizedMessage.of("export.file.cannotPublishNew")
                : LocalizedMessage.of("export.file.cannotPublishNew.because", systemReason));
        exception.initCause(cause);
        return exception;
    }

    // The exceptions of the problems this class detects keep their usual types, with an English
    // reason for logs and a reason in the user's language for the window.

    private static final class AlreadyExists extends FileAlreadyExistsException implements LocalizedReason {

        private final transient LocalizedMessage reason;

        AlreadyExists(String file, LocalizedMessage reason) {
            super(file, null, english(reason));
            this.reason = reason;
        }

        @Override
        public LocalizedMessage localizedReason() {
            return reason;
        }
    }

    private static final class Problem extends FileSystemException implements LocalizedReason {

        private final transient LocalizedMessage reason;

        Problem(String file, LocalizedMessage reason) {
            super(file, null, english(reason));
            this.reason = reason;
        }

        @Override
        public LocalizedMessage localizedReason() {
            return reason;
        }
    }

    private static String english(LocalizedMessage message) {
        return Messages.english().render(message);
    }

    /**
     * Removes the temporary name of a published document. The document stays under its final
     * name either way; a failure is logged and returned, never thrown, since the export succeeded.
     */
    private static Optional<CleanupFailure> removeAfterPublication(Path temporary, Path file,
            FileOperations operations) {
        try {
            operations.deleteIfExists(temporary);
            return Optional.empty();
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.WARNING, "The document " + file + " was exported, but its temporary file " + temporary
                    + " could not be removed.", exception);
            IOException cause = exception instanceof IOException ioException ? ioException
                    : new IOException(exception.getMessage(), exception);
            return Optional.of(new CleanupFailure(temporary, cause));
        }
    }
}
