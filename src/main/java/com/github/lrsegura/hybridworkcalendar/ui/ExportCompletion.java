package com.github.lrsegura.hybridworkcalendar.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

/**
 * An export of either format whose file is published (RF-23). There is none for an export that was
 * cancelled, refused or failed.
 *
 * @param file        the published file, as an absolute path
 * @param cleanupNote which temporary file was left behind and why, if any; the export succeeded
 * @param status      what the status line tells, the cleanup note included
 */
record ExportCompletion(Path file, Optional<LocalizedMessage> cleanupNote, LocalizedMessage status) {

    ExportCompletion {
        Objects.requireNonNull(file, "File must not be null.");
        Objects.requireNonNull(cleanupNote, "Cleanup note must not be null; use Optional.empty().");
        Objects.requireNonNull(status, "Status must not be null.");
    }

    /**
     * Describes a published file. It may ask the file system about the path, so it runs on the
     * file executor.
     *
     * @param success gives the success message of the export for its file
     */
    static ExportCompletion of(ExportFiles.Publication publication, Function<Path, LocalizedMessage> success) {
        Path file = readablePath(publication.file().toAbsolutePath());
        return new ExportCompletion(file, ExportDestinations.cleanupNote(publication),
                ExportDestinations.withCleanupNote(success.apply(file), publication));
    }

    /**
     * The path without {@code .} and {@code ..}, unless a symbolic link makes that another file. A
     * path that cannot be checked is kept: the file is saved whatever happens here.
     */
    private static Path readablePath(Path file) {
        Path normalized = file.normalize();
        if (normalized.equals(file)) {
            return file;
        }
        try {
            return Files.isSameFile(file, normalized) ? normalized : file;
        } catch (IOException | SecurityException exception) {
            return file;
        }
    }
}
