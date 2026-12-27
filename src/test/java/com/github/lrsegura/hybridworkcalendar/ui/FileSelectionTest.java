package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Selecting the exported file in its folder (RF-23): Java's own way first, then the file manager of
 * a Linux desktop, then only the folder. No program is started and no service is called.
 */
class FileSelectionTest {

    private static final Duration LONG = Duration.ofSeconds(30);
    private static final String SELECTED = "The system was asked to show the file in its folder.";
    private static final String FOLDER_ONLY = "The system was asked to open the folder. The file may not be selected in it.";
    private static final String REFUSED = "The file could not be shown in its folder (the file manager reported an error). "
            + "It is still saved at the location above.";
    private static final String NO_ANSWER = "The file could not be shown in its folder (the file manager did not answer in "
            + "time). It is still saved at the location above.";

    @TempDir
    Path folder;

    private final FakeDesktop desktop = new FakeDesktop();
    private Path file;

    @BeforeEach
    void createFile() throws IOException {
        file = Files.createFile(folder.resolve("work-calendar-2027-01.pdf"));
        // What Java itself offers, on most Linux desktops: nothing but opening the folder.
        desktop.canReveal = false;
    }

    /** The real service with the recorded desktop as Java's own way, and a program that never runs. */
    private ExportedFileLauncher launcher(boolean linuxDesktop, FakeProcess process, Duration longestRun) {
        FileRevealer revealer = new FileRevealer(new FileRevealer.NativeWay() {
            @Override
            public boolean isSupported() {
                return desktop.canReveal();
            }

            @Override
            public void show(Path target) throws IOException {
                desktop.reveal(target);
            }
        }, new LinuxFileManager(linuxDesktop, process::start, longestRun));
        return new ExportedFileLauncher(new DesktopService() {
            @Override
            public boolean canOpen() {
                return desktop.canOpen();
            }

            @Override
            public boolean canReveal() {
                return revealer.isPossible();
            }

            @Override
            public void open(Path target) throws IOException {
                desktop.open(target);
            }

            @Override
            public void reveal(Path target) throws IOException {
                revealer.show(target);
            }
        });
    }

    private static void assertOutcome(String text, boolean failed, ExportedFileLauncher.Outcome outcome) {
        assertAll(
                () -> assertEquals(text, Messages.english().render(outcome.message())),
                () -> assertEquals(failed, outcome.failed()));
    }

    private static FakeProcess error(String name) {
        // Other lines may come first, such as a warning of the system's loader.
        return FakeProcess.ending(1, "ERROR: ld.so: object 'x.so' cannot be preloaded: ignored.\nError: GDBus.Error:"
                + name + ": Some words\n");
    }

    // ---- Which way -------------------------------------------------------------------------

    @Test
    @DisplayName("Java's own way selects the exact file, and neither the file manager nor the folder is asked")
    void nativeWay() {
        desktop.canReveal = true;
        FakeProcess process = FakeProcess.ending(0, "()\n");
        assertOutcome(SELECTED, false, launcher(true, process, LONG).showInFolder(file));
        assertEquals(List.of("reveal " + file), desktop.requests);
        assertEquals(List.of(), process.commands);
    }

    @Test
    @DisplayName("Java's own way fails: told, without another way that could open a second window")
    void nativeFailure() {
        desktop.canReveal = true;
        desktop.failure = new IOException("no answer");
        FakeProcess process = FakeProcess.ending(0, "()\n");
        assertOutcome("The file could not be shown in its folder (no answer). It is still saved at the location above.", true,
                launcher(true, process, LONG).showInFolder(file));
        assertAll(() -> assertEquals(List.of(), desktop.requests), () -> assertEquals(List.of(), process.commands));
    }

    @Test
    @DisplayName("Announced by Java only: nothing was started, so the file manager is asked")
    void nativeAnnouncedOnly() {
        desktop.canReveal = true;
        desktop.failure = new UnsupportedOperationException("announced only");
        FakeProcess process = FakeProcess.ending(0, "()\n");
        assertOutcome(SELECTED, false, launcher(true, process, LONG).showInFolder(file));
        assertAll(() -> assertEquals(List.of(), desktop.requests), () -> assertEquals(1, process.commands.size()));
    }

    @Test
    @DisplayName("On a Linux desktop the file manager is asked once for the exact file, with no startup identifier")
    void linuxFileManager() {
        FakeProcess process = FakeProcess.ending(0, "()\n");
        assertOutcome(SELECTED, false, launcher(true, process, LONG).showInFolder(file));
        assertEquals(List.of(List.of("/usr/bin/gdbus", "call", "--session",
                "--dest", "org.freedesktop.FileManager1",
                "--object-path", "/org/freedesktop/FileManager1",
                "--method", "org.freedesktop.FileManager1.ShowItems",
                "--timeout", "5",
                "['" + file.toUri().toASCIIString() + "']", "")), process.commands);
        assertAll(
                () -> assertEquals(List.of(), desktop.requests, "the folder is not opened as well"),
                () -> assertTrue(process.isOutputClosed()));
    }

    @Test
    @DisplayName("Another system, no display or no client: the folder is opened once, and nothing claims a selection")
    void unavailable() {
        FakeProcess process = FakeProcess.ending(0, "()\n");
        assertOutcome(FOLDER_ONLY, false, launcher(false, process, LONG).showInFolder(file));
        assertAll(
                () -> assertEquals(List.of("open " + folder), desktop.requests),
                () -> assertEquals(List.of(), process.commands),
                () -> assertTrue(LinuxFileManager.isDesktop("Linux", false)),
                () -> assertFalse(LinuxFileManager.isDesktop("Linux", true)),
                () -> assertFalse(LinuxFileManager.isDesktop("Windows 11", false)),
                () -> assertFalse(LinuxFileManager.isDesktop("Mac OS X", false)));
        LinuxFileManager absent = new LinuxFileManager(false, process::start, LONG);
        assertThrows(UnsupportedOperationException.class, () -> absent.show(file));
    }

    @Test
    @DisplayName("The client cannot be started: nobody was asked, so the folder is opened once")
    void clientMissing() {
        FakeProcess process = FakeProcess.ending(0, "");
        process.startFailure = new IOException("No such file or directory");
        assertOutcome(FOLDER_ONLY, false, launcher(true, process, LONG).showInFolder(file));
        assertAll(() -> assertEquals(List.of("open " + folder), desktop.requests),
                () -> assertEquals(1, process.commands.size()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ServiceUnknown", "NameHasNoOwner", "UnknownObject", "UnknownInterface", "UnknownMethod"})
    @DisplayName("No such service or method in the session: the folder is opened once")
    void serviceMissing(String name) {
        assertOutcome(FOLDER_ONLY, false,
                launcher(true, error("org.freedesktop.DBus.Error." + name), LONG).showInFolder(file));
        assertEquals(List.of("open " + folder), desktop.requests);
    }

    @Test
    @DisplayName("No session bus: the folder is opened once")
    void noSessionBus() {
        FakeProcess process = FakeProcess.ending(1, "Error connecting: Could not connect: No such file or directory\n");
        assertOutcome(FOLDER_ONLY, false, launcher(true, process, LONG).showInFolder(file));
        assertEquals(List.of("open " + folder), desktop.requests);
    }

    // ---- Failures --------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {"org.freedesktop.DBus.Error.NoReply", "org.freedesktop.DBus.Error.Failed",
            "org.freedesktop.DBus.Error.AccessDenied", "org.freedesktop.DBus.Error.Spawn.ExecFailed",
            "org.gtk.GDBus.UnmappedGError.Quark._g_2dio_2derror_2dquark.Code24"})
    @DisplayName("The file manager was asked and did not do it: told without its words, and no other window is opened")
    void refused(String name) {
        FakeProcess process = error(name);
        ExportedFileLauncher launcher = launcher(true, process, LONG);
        ExportedFileLauncher.Outcome outcome = launcher.showInFolder(file);
        assertOutcome(REFUSED, true, outcome);
        assertEquals("No se pudo mostrar el archivo en su carpeta (el administrador de archivos informó un error). Sigue "
                + "guardado en la ubicación indicada arriba.", Messages.of(ApplicationLanguage.SPANISH).render(outcome.message()));
        assertEquals(List.of(), desktop.requests);
        launcher.showInFolder(file);
        assertEquals(2, process.commands.size(), "the user may try again");
    }

    @Test
    @DisplayName("A name of an error inside the words of another one, or no words at all, is a failure")
    void ambiguous() {
        for (String output : List.of("", "Error: Timeout was reached\n", "Error: GDBus.Error:org.example.Failed: GDBus.Error:"
                + "org.freedesktop.DBus.Error.ServiceUnknown: no\n")) {
            assertOutcome(REFUSED, true, launcher(true, FakeProcess.ending(1, output), LONG).showInFolder(file));
        }
        assertEquals(List.of(), desktop.requests);
    }

    @Test
    @DisplayName("No answer in time: the program is ended, and no folder is opened, as the file manager may still open one")
    void timeout() {
        FakeProcess process = FakeProcess.hanging();
        assertTimeoutPreemptively(LONG, () -> assertOutcome(NO_ANSWER, true,
                launcher(true, process, Duration.ofMillis(20)).showInFolder(file)));
        assertAll(
                () -> assertTrue(process.wasDestroyed()),
                () -> assertTrue(process.isOutputClosed()),
                () -> assertEquals(1, process.commands.size()),
                () -> assertEquals(List.of(), desktop.requests));
    }

    @Test
    @DisplayName("Interrupted while waiting: the program is ended, and the thread stays interrupted")
    void interruption() throws InterruptedException {
        FakeProcess process = FakeProcess.hanging();
        AtomicReference<ExportedFileLauncher.Outcome> outcome = new AtomicReference<>();
        AtomicBoolean interrupted = new AtomicBoolean();
        Thread thread = Thread.ofVirtual().start(() -> {
            outcome.set(launcher(true, process, LONG).showInFolder(file));
            interrupted.set(Thread.currentThread().isInterrupted());
        });
        process.waiting.await();
        thread.interrupt();
        assertTrue(thread.join(LONG));
        assertOutcome(NO_ANSWER, true, outcome.get());
        assertAll(() -> assertTrue(interrupted.get()), () -> assertTrue(process.wasDestroyed()),
                () -> assertEquals(List.of(), desktop.requests));
    }

    @Test
    @DisplayName("Endless words are read to the end, so that the program can finish, and only their start is kept")
    void largeOutput() {
        byte[] start = "Error: GDBus.Error:org.freedesktop.DBus.Error.ServiceUnknown: ".getBytes(StandardCharsets.UTF_8);
        int[] position = {0};
        int length = 5_000_000;
        FakeProcess process = FakeProcess.ending(1, new InputStream() {
            @Override
            public int read() {
                int at = position[0]++;
                return at < start.length ? start[at] : at < length ? 'x' : -1;
            }
        });
        assertOutcome(FOLDER_ONLY, false, launcher(true, process, LONG).showInFolder(file));
        assertTrue(position[0] > length, "all of it was read");
    }

    @Test
    @DisplayName("A file that is gone is told, and its folder offered, without asking the file manager")
    void missingFile() throws IOException {
        Files.delete(file);
        FakeProcess process = FakeProcess.ending(0, "()\n");
        ExportedFileLauncher.Outcome outcome = launcher(true, process, LONG).showInFolder(file);
        assertAll(
                () -> assertTrue(outcome.failed() && outcome.offerFolder()),
                () -> assertEquals(List.of(), process.commands),
                () -> assertEquals(List.of(), desktop.requests));
    }

    // ---- The address of the file -----------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {"plain.pdf", "with spaces.pdf", "año ñ 日本 🗓.ics", "it's 'quoted'.pdf", "100% %20 #1; $(id) `id` & |.pdf",
            "back\\slash\\'.pdf", "two\nlines\t.pdf", "'], '', ['file:///etc/passwd.pdf", "--help.pdf", "\"double\".pdf"})
    @DisplayName("Any name is one address in one argument, which reads back as the same file")
    void address(String name) {
        Path target = folder.resolve(name);
        List<String> command = LinuxFileManager.command(target);
        assertEquals(LinuxFileManager.command(file).subList(0, 11), command.subList(0, 11), "only the address changes");
        String list = command.get(11);
        assertAll(
                () -> assertEquals(13, command.size()),
                () -> assertTrue(list.chars().allMatch(character -> character >= ' ' && character < 127), list),
                () -> assertEquals(target, Path.of(URI.create(onlyElement(list)))),
                () -> assertEquals("", command.get(12)));
    }

    @Test
    @DisplayName("Apostrophes are escaped for the client, and an address that goes through a link keeps it")
    void exactAddress() throws IOException {
        assertEquals("['file:///a/it\\'s%20100%25%20%231.pdf']", LinuxFileManager.command(Path.of("/a/it's 100% #1.pdf")).get(11));
        assertEquals("['file:///a/b%5Cc.pdf']", LinuxFileManager.command(Path.of("/a/b\\c.pdf")).get(11));
        Path link = Files.createSymbolicLink(folder.resolve("link"), folder);
        Path through = link.resolve("..").resolve("x.pdf");
        assertEquals("['" + folder.toUri().toASCIIString() + "link/../x.pdf']", LinuxFileManager.command(through).get(11));
    }

    /** Reads a list of one text as the client does: quoted, with backslashes before what they protect. */
    private static String onlyElement(String list) {
        assertTrue(list.startsWith("['") && list.endsWith("']"), list);
        StringBuilder text = new StringBuilder();
        int at = 2;
        while (list.charAt(at) != '\'') {
            if (list.charAt(at) == '\\') {
                at++;
            }
            text.append(list.charAt(at++));
        }
        assertEquals(list.length() - 2, at, "one element: " + list);
        return text.toString();
    }
}
