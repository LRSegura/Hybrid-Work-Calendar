package com.github.lrsegura.hybridworkcalendar.i18n;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;

/**
 * Explains a file error to the user, in their language: the kind of problem the application
 * recognizes from the exception type, never from its text, with the affected file. A reason given
 * by the operating system, such as {@code Read-only file system}, is shown as it is.
 */
public final class FileProblems {

    private FileProblems() {
    }

    /**
     * Describes a file error.
     *
     * @param exception the error
     * @return a short explanation that includes the affected path when known, such as
     *         {@code permission denied: /home/user/file}
     */
    public static LocalizedMessage describe(IOException exception) {
        if (exception instanceof AccessDeniedException accessDenied) {
            return LocalizedMessage.of("file.problem.permissionDenied", String.valueOf(accessDenied.getFile()));
        }
        if (exception instanceof NoSuchFileException noSuchFile) {
            return LocalizedMessage.of("file.problem.notFound", String.valueOf(noSuchFile.getFile()));
        }
        if (exception instanceof FileSystemException fileSystem) {
            Object reason = exception instanceof LocalizedReason localized ? localized.localizedReason()
                    : fileSystem.getReason() == null ? LocalizedMessage.of("file.problem.fileSystemError")
                    : fileSystem.getReason();
            // For a failed move, the other file is the destination: the file the user knows
            // about, rather than an internal temporary file.
            String file = fileSystem.getOtherFile() != null ? fileSystem.getOtherFile() : fileSystem.getFile();
            return file == null ? LocalizedMessage.of("file.problem.reason", reason)
                    : LocalizedMessage.of("file.problem.reasonAndFile", reason, file);
        }
        if (exception instanceof LocalizedReason localized) {
            return localized.localizedReason();
        }
        return LocalizedMessage.of("file.problem.reason", exception.getMessage() == null
                ? exception.getClass().getSimpleName() : exception.getMessage());
    }
}
