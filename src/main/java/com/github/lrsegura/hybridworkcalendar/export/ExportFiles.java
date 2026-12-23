package com.github.lrsegura.hybridworkcalendar.export;

import java.io.BufferedOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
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
import java.util.regex.Pattern;

/**
 * File names and safe writing of exported documents.
 *
 * <p>A document is first written completely to a temporary file next to the destination, then
 * published. A new file is created only if no file has that name, so a file that appeared after
 * the user chose a new name is never replaced. A file the user agreed to replace is replaced in a
 * single atomic move; if the file system cannot do that, the export fails rather than truncating
 * the existing file. The temporary file is removed in every case, and nothing else is written.
 */
public final class ExportFiles {

    private static final String PDF_EXTENSION = ".pdf";
    /**
     * What counts as a file extension: letters and digits, at least one of them a letter. A name
     * such as {@code calendar 2027.1} has no extension and receives {@code .pdf}.
     */
    private static final Pattern EXTENSION = Pattern.compile("[A-Za-z0-9]*[A-Za-z][A-Za-z0-9]*");

    private ExportFiles() {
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
     * @throws IllegalArgumentException with a message for the user, if the name has another
     *                                  extension, which would mislabel a PDF document
     */
    public static Path withPdfExtension(Path chosen) {
        Objects.requireNonNull(chosen, "File must not be null.");
        Path fileName = chosen.getFileName();
        if (fileName == null) {
            throw new IllegalArgumentException("Choose a file name for the PDF document.");
        }
        String name = fileName.toString();
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || !EXTENSION.matcher(name.substring(dot + 1)).matches()) {
            return chosen.resolveSibling(name + PDF_EXTENSION);
        }
        if (name.substring(dot).toLowerCase(Locale.ROOT).equals(PDF_EXTENSION)) {
            return chosen;
        }
        throw new IllegalArgumentException("\"" + name + "\" is not a PDF file name. Use a name that ends in "
                + PDF_EXTENSION + ", such as \"" + name.substring(0, dot) + PDF_EXTENSION + "\".");
    }

    /**
     * Writes a file safely.
     *
     * @param destination     the file to write, in an existing folder
     * @param replaceExisting true if the user agreed to replace an existing file
     * @param content         writes the complete content
     * @throws FileAlreadyExistsException if the file exists and may not be replaced
     * @throws NoSuchFileException        if the folder does not exist
     * @throws IOException                if the file cannot be written, or cannot be replaced
     *                                    atomically; the existing file, if any, is left unchanged
     */
    public static void write(Path destination, boolean replaceExisting, ContentWriter content) throws IOException {
        Objects.requireNonNull(content, "Content must not be null.");
        Path file = destination.toAbsolutePath();
        Path folder = file.getParent();
        if (folder == null || !Files.isDirectory(folder)) {
            throw new NoSuchFileException(String.valueOf(folder), null, "the folder does not exist");
        }
        if (Files.isDirectory(file)) {
            throw new FileSystemException(file.toString(), null, "it is a folder, not a file");
        }
        if (!replaceExisting && Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(file.toString(), null, "the file already exists");
        }

        // Hidden, and named after the destination, so that a leftover is recognizable; it is in
        // the same folder, and so on the same file system, for an atomic replacement.
        Path temporary = Files.createTempFile(folder, "." + file.getFileName() + ".", ".tmp");
        try {
            writeCompletely(temporary, content);
            if (replaceExisting) {
                // Never falls back to a non-atomic move, which could leave a half-replaced file.
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } else {
                publishNew(temporary, file);
            }
        } catch (IOException | RuntimeException exception) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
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
     * Creates the destination from the complete temporary file. Opening it with
     * {@link StandardOpenOption#CREATE_NEW} creates it only if no file has that name, in one
     * operation, so a file created by another program in the meantime is never replaced.
     */
    private static void publishNew(Path temporary, Path file) throws IOException {
        try (OutputStream output = Files.newOutputStream(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            try {
                Files.copy(temporary, output);
            } catch (IOException | RuntimeException exception) {
                // The new file is this export's own, incomplete: it is removed once closed.
                output.close();
                try {
                    Files.deleteIfExists(file);
                } catch (IOException cleanupFailure) {
                    exception.addSuppressed(cleanupFailure);
                }
                throw exception;
            }
        } catch (FileAlreadyExistsException exception) {
            throw new FileAlreadyExistsException(file.toString(), null, "another program created the file meanwhile");
        }
        Files.delete(temporary);
    }
}
