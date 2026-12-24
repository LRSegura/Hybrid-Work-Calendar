package com.github.lrsegura.hybridworkcalendar.ui;

import java.nio.file.Path;

/**
 * The file dialogs every export uses, on the Event Dispatch Thread: where to save, whether to
 * replace an existing file, and why a chosen file cannot be used. Tests answer them without
 * windows.
 */
interface ExportFileDialogs {

    /**
     * Asks where to save the file.
     *
     * @param suggested a file name, or a file in the folder last used
     * @return the chosen file, or null if the user cancelled
     */
    Path chooseDestination(Path suggested);

    /** Asks whether to replace an existing file; false keeps it. */
    boolean confirmReplace(Path file);

    /** Explains why a choice cannot be used; the user then chooses again. */
    void showProblem(String message);
}
