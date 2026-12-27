package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Desktop;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Path;

/**
 * What the operating system can do with a file. Its calls may block, so they never run on the
 * Event Dispatch Thread. Tests replace it: they never start another application.
 */
interface DesktopService {

    /** Whether files and folders can be opened with the application associated with them. */
    boolean canOpen();

    /** Whether the file manager can be asked to show a file in its folder. */
    boolean canReveal();

    /** Asks the system to open a file or folder; what it does with it is not known. */
    void open(Path file) throws IOException;

    /** Asks the file manager to show a file in its folder; what it does with it is not known. */
    void reveal(Path file) throws IOException;

    /** The desktop of this computer, through {@link Desktop}: no command and no address is built. */
    static DesktopService system() {
        return new DesktopService() {
            @Override
            public boolean canOpen() {
                return supports(Desktop.Action.OPEN);
            }

            @Override
            public boolean canReveal() {
                return supports(Desktop.Action.BROWSE_FILE_DIR);
            }

            @Override
            public void open(Path file) throws IOException {
                Desktop.getDesktop().open(file.toFile());
            }

            @Override
            public void reveal(Path file) {
                Desktop.getDesktop().browseFileDirectory(file.toFile());
            }

            private boolean supports(Desktop.Action action) {
                return !GraphicsEnvironment.isHeadless() && Desktop.isDesktopSupported()
                        && Desktop.getDesktop().isSupported(action);
            }
        };
    }
}
