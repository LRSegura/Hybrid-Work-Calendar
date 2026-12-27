package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedIOException;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

/**
 * Asks the file manager of a Linux desktop to select a file in its folder (RF-23), which
 * {@link java.awt.Desktop} cannot do there. File managers such as GNOME Files offer it to every
 * application of the session as {@code ShowItems} of the service {@code org.freedesktop.FileManager1}.
 *
 * <p>The request goes through {@code gdbus}, the client most desktops come with, as a program with
 * separate arguments: there is no shell, nothing else can be run, and the only thing that varies is
 * the address of the file. Without that program or that service, the file cannot be selected, which
 * is not an error.
 */
final class LinuxFileManager {

    /** Its full path, so that what runs never depends on the user's search path. */
    static final Path CLIENT = Path.of("/usr/bin/gdbus");

    private static final Logger LOGGER = System.getLogger(LinuxFileManager.class.getName());

    /** How long the client waits for the file manager, which may have to start first. */
    private static final int ANSWER_SECONDS = 5;
    /** How long the client itself may take, with its start and end. */
    private static final Duration LONGEST_RUN = Duration.ofSeconds(8);
    private static final Duration LONGEST_END = Duration.ofSeconds(1);
    /** What is kept of the client's output: the start tells the error. The rest is read and dropped. */
    private static final int KEPT_OUTPUT = 4096;

    /** The client tells an error of the bus or of the service with its name, in every language. */
    private static final Pattern ERROR_NAME = Pattern.compile("^Error: GDBus\\.Error:([\\w.]+):", Pattern.MULTILINE);
    /** There is no session bus, so nobody was asked. */
    private static final Pattern NOT_CONNECTED = Pattern.compile("^Error connecting:", Pattern.MULTILINE);
    /** Errors that tell that nobody took the request, rather than that it went wrong. */
    private static final Set<String> NOBODY_TOOK_IT = Set.of(
            "org.freedesktop.DBus.Error.ServiceUnknown",
            "org.freedesktop.DBus.Error.NameHasNoOwner",
            "org.freedesktop.DBus.Error.UnknownObject",
            "org.freedesktop.DBus.Error.UnknownInterface",
            "org.freedesktop.DBus.Error.UnknownMethod");

    private final boolean available;
    private final ProgramStarter starter;
    private final Duration longestRun;

    /**
     * Creates the client.
     *
     * @param available  whether this is a Linux desktop with the client program
     * @param starter    starts the program, replaced in tests
     * @param longestRun how long the program may take
     */
    LinuxFileManager(boolean available, ProgramStarter starter, Duration longestRun) {
        this.available = available;
        this.starter = Objects.requireNonNull(starter, "Starter must not be null.");
        this.longestRun = Objects.requireNonNull(longestRun, "Longest run must not be null.");
    }

    /** Starts a program with its arguments as they are, and its output and errors as one. */
    @FunctionalInterface
    interface ProgramStarter {

        Process start(List<String> command) throws IOException;
    }

    /** The file manager of this session. */
    static LinuxFileManager system() {
        return new LinuxFileManager(isDesktop(System.getProperty("os.name", ""), GraphicsEnvironment.isHeadless())
                && Files.isExecutable(CLIENT), LinuxFileManager::startProgram, LONGEST_RUN);
    }

    static boolean isDesktop(String operatingSystem, boolean headless) {
        return !headless && operatingSystem.equals("Linux");
    }

    private static Process startProgram(List<String> command) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        // The client's own words are in English, whatever the language of the session.
        builder.environment().put("LC_ALL", "C");
        return builder.start();
    }

    /** Whether it is worth asking; only the answer tells whether there is such a file manager. */
    boolean isAvailable() {
        return available;
    }

    /**
     * Asks the file manager to select a file, once, and waits for its answer for a few seconds.
     *
     * @throws UnsupportedOperationException if there is nobody to ask: nothing was opened
     * @throws IOException                   if the file manager was asked and refused, or did not
     *                                       answer: it may still have opened something
     */
    void show(Path file) throws IOException {
        if (!available) {
            throw new UnsupportedOperationException("No file manager can be asked to select a file.");
        }
        Process process;
        try {
            process = starter.start(command(file));
        } catch (IOException exception) {
            throw new UnsupportedOperationException("The client of the session bus could not be started.", exception);
        }
        Answer answer = await(process);
        if (answer.exitCode() == 0) {
            return;
        }
        Matcher error = ERROR_NAME.matcher(answer.output());
        String name = error.find() ? error.group(1) : "";
        if (NOBODY_TOOK_IT.contains(name) || NOT_CONNECTED.matcher(answer.output()).find()) {
            throw new UnsupportedOperationException("No file manager of this session can select a file. " + name);
        }
        // The rest of the output may name the file: it is neither logged nor shown.
        LOGGER.log(Level.WARNING, "The file manager could not select a file (exit code {0}). {1}",
                answer.exitCode(), name);
        throw new LocalizedIOException(LocalizedMessage.of("export.done.reveal.refused"));
    }

    /** The program and its arguments: a list with the file's own address, and no startup identifier. */
    static List<String> command(Path file) {
        return List.of(CLIENT.toString(), "call", "--session",
                "--dest", "org.freedesktop.FileManager1",
                "--object-path", "/org/freedesktop/FileManager1",
                "--method", "org.freedesktop.FileManager1.ShowItems",
                "--timeout", Integer.toString(ANSWER_SECONDS),
                "[" + quoted(file.toUri().toASCIIString()) + "]", "");
    }

    /** A text as the client reads it: an address may hold an apostrophe, which would end it. */
    private static String quoted(String text) {
        return "'" + text.replace("\\", "\\\\").replace("'", "\\'") + "'";
    }

    private record Answer(int exitCode, String output) {
    }

    /** Waits for the program to end, and ends it if it takes too long or nobody waits any more. */
    private Answer await(Process process) throws IOException {
        CompletableFuture<String> output = new CompletableFuture<>();
        // Read while it runs: a program whose output nobody reads may never end.
        Thread.ofVirtual().name("file-manager-output").start(() -> output.complete(read(process)));
        try {
            process.getOutputStream().close();
            if (!process.waitFor(longestRun.toMillis(), TimeUnit.MILLISECONDS)) {
                LOGGER.log(Level.WARNING, "The file manager did not answer in time.");
                throw new LocalizedIOException(LocalizedMessage.of("export.done.reveal.noAnswer"));
            }
            return new Answer(process.exitValue(), output.get(LONGEST_END.toMillis(), TimeUnit.MILLISECONDS));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new LocalizedIOException(LocalizedMessage.of("export.done.reveal.noAnswer"), exception);
        } catch (TimeoutException | ExecutionException exception) {
            // It ended, but something else holds its output: only its exit code is known.
            return new Answer(process.exitValue(), "");
        } finally {
            end(process);
        }
    }

    /** Leaves no program behind. */
    private static void end(Process process) {
        if (process.isAlive()) {
            process.destroyForcibly();
        }
        try {
            process.getInputStream().close();
        } catch (IOException exception) {
            LOGGER.log(Level.DEBUG, "The output of the client of the session bus could not be closed.", exception);
        }
    }

    /** The start of the output, once all of it was read. */
    private static String read(Process process) {
        byte[] kept = new byte[KEPT_OUTPUT];
        int length = 0;
        try {
            InputStream output = process.getInputStream();
            length = output.readNBytes(kept, 0, kept.length);
            output.transferTo(OutputStream.nullOutputStream());
        } catch (IOException exception) {
            // Closed because it took too long: what was read is enough, or is not used.
            LOGGER.log(Level.DEBUG, "The output of the client of the session bus ended early.", exception);
        }
        return new String(kept, 0, length, StandardCharsets.UTF_8);
    }
}
