package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** Open file and Show in folder against a recorded desktop (RF-23): what is handed over, and what is told. */
class ExportedFileLauncherTest {

    private static final String KEPT = " The file is still saved at the location above.";

    @TempDir
    Path temporary;

    private final FakeDesktop desktop = new FakeDesktop();
    private final ExportedFileLauncher launcher = new ExportedFileLauncher(desktop);
    private Path file;

    @BeforeEach
    void createFile() throws IOException {
        // A name chosen by the user, with everything a shell or an address would trip over.
        Path folder = Files.createDirectories(temporary.resolve("Mis año & días; $(x) #1"));
        file = Files.writeString(folder.resolve("vacaciones 2027 «ñ» 日 'a' %20.pdf"), "content");
    }

    private static void assertOutcome(String text, boolean failed, ExportedFileLauncher.Outcome outcome) {
        assertAll(
                () -> assertEquals(text, Messages.english().render(outcome.message())),
                () -> assertEquals(failed, outcome.failed()));
    }

    // ---- Open file -------------------------------------------------------------------------

    @Test
    @DisplayName("Open file hands over exactly the exported file, once")
    void open() throws IOException {
        assertOutcome("The system was asked to open the file.", false, launcher.openFile(file));
        assertAll(
                () -> assertEquals(List.of("open " + file), desktop.requests),
                () -> assertEquals("content", Files.readString(file)));
    }

    @Test
    @DisplayName("Without the capability nothing is started, not even the folder")
    void openUnsupported() {
        desktop.canOpen = false;
        assertOutcome("This system cannot open files from the application. The file is saved at the location above.", true,
                launcher.openFile(file));
        assertEquals(List.of(), desktop.requests);
    }

    @Test
    @DisplayName("No associated application, a refusal and a broken desktop are told as such; a retry works")
    void openFailures() {
        desktop.failure = new IOException("no application is associated");
        assertOutcome("The file could not be opened (no application is associated). It is still saved at the location above.",
                true, launcher.openFile(file));
        String unexpected = "The file could not be opened (unexpected error). It is still saved at the location above.";
        for (Throwable failure : List.of(new SecurityException("denied"), new IllegalArgumentException("gone"),
                new UnsupportedOperationException("no"), new UnsatisfiedLinkError("library"))) {
            desktop.failure = failure;
            assertOutcome(unexpected, true, launcher.openFile(file));
        }
        assertEquals(List.of(), desktop.requests, "no folder or other file in its place");
        assertFalse(launcher.openFile(file).failed());
        assertEquals(List.of("open " + file), desktop.requests);
    }

    @Test
    @DisplayName("A file that is gone, or replaced by a folder, is not handed over; its folder is offered, not opened")
    void missingFile() throws IOException {
        Files.delete(file);
        String text = "The file is no longer at the location above, or it cannot be read. Choose Open folder to see the "
                + "folder it was saved in.";
        for (ExportedFileLauncher.Outcome outcome : List.of(launcher.openFile(file), launcher.showInFolder(file))) {
            assertOutcome(text, true, outcome);
            assertTrue(outcome.offerFolder());
        }
        Files.createDirectory(file);
        assertOutcome(text, true, launcher.openFile(file));
        assertEquals(List.of(), desktop.requests);

        assertFalse(launcher.openFolder(file).failed());
        assertEquals(List.of("open " + file.getParent()), desktop.requests);
    }

    @Test
    @DisplayName("Without the folder, or a way to open it, a missing file offers nothing more")
    void missingFolder() throws IOException {
        Files.delete(file);
        desktop.canOpen = false;
        ExportedFileLauncher.Outcome noDesktop = launcher.showInFolder(file);
        desktop.canOpen = true;
        Files.delete(file.getParent());
        ExportedFileLauncher.Outcome noFolder = launcher.showInFolder(file);
        String text = "The file is no longer at the location above, or it cannot be read.";
        assertOutcome(text, true, noDesktop);
        assertOutcome(text, true, noFolder);
        assertOutcome("The folder is no longer at the location above, or it cannot be read.", true, launcher.openFolder(file));
        assertAll(
                () -> assertFalse(noDesktop.offerFolder()),
                () -> assertFalse(noFolder.offerFolder()),
                () -> assertEquals(List.of(), desktop.requests));
    }

    // ---- Show in folder --------------------------------------------------------------------

    @Test
    @DisplayName("Show in folder asks the file manager for the file, and opens nothing else")
    void reveal() {
        assertOutcome("The system was asked to show the file in its folder.", false, launcher.showInFolder(file));
        assertEquals(List.of("reveal " + file), desktop.requests);
    }

    @Test
    @DisplayName("Without that capability, or if it is not available after all, only the folder is opened, once, and it is said")
    void folderOnly() {
        String text = "The system was asked to open the folder. The file may not be selected in it.";
        desktop.canReveal = false;
        assertOutcome(text, false, launcher.showInFolder(file));
        assertEquals(List.of("open " + file.getParent()), desktop.requests);

        desktop.requests.clear();
        desktop.canReveal = true;
        desktop.failure = new UnsupportedOperationException("announced only");
        assertOutcome(text, false, launcher.showInFolder(file));
        assertEquals(List.of("open " + file.getParent()), desktop.requests);
    }

    @Test
    @DisplayName("A failure to show the file is told, without trying the folder")
    void revealFailure() {
        desktop.failure = new IOException("no file manager");
        assertOutcome("The file could not be shown in its folder (no file manager). It is still saved at the location above.",
                true, launcher.showInFolder(file));
        assertEquals(List.of(), desktop.requests);
    }

    @Test
    @DisplayName("A failure to open the folder is told, and neither capability means neither request")
    void folderFailures() {
        desktop.canReveal = false;
        desktop.failure = new IOException("no file manager");
        assertOutcome("The folder could not be opened (no file manager)." + KEPT, true, launcher.showInFolder(file));
        desktop.canOpen = false;
        assertOutcome("This system cannot open folders from the application. The file is saved at the location above.", true,
                launcher.showInFolder(file));
        assertEquals(List.of(), desktop.requests);
    }

    @Test
    @DisplayName("The real desktop service has no capability without a display")
    void headless() {
        if (GraphicsEnvironment.isHeadless()) {
            DesktopService system = DesktopService.system();
            assertAll(() -> assertFalse(system.canOpen()), () -> assertFalse(system.canReveal()));
        }
    }
}
