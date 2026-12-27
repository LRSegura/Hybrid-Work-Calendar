package com.github.lrsegura.hybridworkcalendar.imports;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Objects;

import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedIOException;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

/** Where an iCalendar text comes from: a local file the user chose, or what the user pasted. Never an address. */
public sealed interface ImportSource {

    /** A local file. */
    record LocalFile(Path path) implements ImportSource {

        public LocalFile {
            Objects.requireNonNull(path, "Path must not be null.");
        }

        @Override
        public byte[] read(int maximumBytes) throws IOException {
            if (Files.exists(path) && !Files.isRegularFile(path)) {
                // Reading a device or a pipe may never end.
                throw new LocalizedIOException(LocalizedMessage.of("import.problem.notFile", path.toString()));
            }
            if (Files.notExists(path)) {
                throw new NoSuchFileException(path.toString());
            }
            try (InputStream input = Files.newInputStream(path)) {
                // Not the size the file system tells, which may change while it is read.
                return require(input.readNBytes(maximumBytes + 1), maximumBytes);
            }
        }

        /** Without the path, which does not belong in a log. */
        @Override
        public String toString() {
            return "LocalFile";
        }
    }

    /** Text the user pasted or typed. */
    record PastedText(String text) implements ImportSource {

        public PastedText {
            Objects.requireNonNull(text, "Text must not be null.");
        }

        @Override
        public byte[] read(int maximumBytes) throws IOException {
            if (text.length() > maximumBytes) {
                throw tooLarge(maximumBytes);
            }
            try {
                ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(text));
                byte[] content = new byte[encoded.remaining()];
                encoded.get(content);
                return require(content, maximumBytes);
            } catch (CharacterCodingException unpairedSurrogate) {
                throw new LocalizedIOException(LocalizedMessage.of("import.problem.pastedEncoding"), unpairedSurrogate);
            }
        }

        /** Without the text, which does not belong in a log. */
        @Override
        public String toString() {
            return "PastedText";
        }
    }

    /**
     * Returns the content as UTF-8, reading no more than the limit; it blocks, so it is not for
     * the Event Dispatch Thread.
     *
     * @throws IOException if it cannot be read or is longer than the limit
     */
    byte[] read(int maximumBytes) throws IOException;

    private static byte[] require(byte[] content, int maximumBytes) throws LocalizedIOException {
        if (content.length > maximumBytes) {
            throw tooLarge(maximumBytes);
        }
        return content;
    }

    private static LocalizedIOException tooLarge(int maximumBytes) {
        return new LocalizedIOException(LocalizedMessage.of("import.problem.tooLarge", maximumBytes / (1024 * 1024)));
    }
}
