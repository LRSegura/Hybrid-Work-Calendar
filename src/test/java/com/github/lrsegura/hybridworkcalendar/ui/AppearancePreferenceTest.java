package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;

import javax.swing.JFormattedTextField;
import javax.swing.JSpinner;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.config.ThemePreference;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;
import com.github.lrsegura.hybridworkcalendar.ui.Appearance.ThemeChangeException;
import com.github.lrsegura.hybridworkcalendar.ui.MainPanel.StatusSeverity;

/**
 * Saving the chosen theme and restoring it at startup. Every test works in a temporary
 * directory, never with the real configuration, and runs headless.
 */
@ExtendWith(FlatLafExtension.class)
class AppearancePreferenceTest {

    /** Friday, December 11, 2026. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);
    private static final String CYCLE = "schemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\n";
    private static final Color DARK_REMOTE_DAY = new Color(0x233E34);

    @TempDir
    Path temporaryDirectory;

    private final List<ExecutorService> executors = new ArrayList<>();

    @AfterEach
    void stopExecutors() throws InterruptedException {
        for (ExecutorService executor : executors) {
            executor.shutdown();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    private Path configFile() {
        return temporaryDirectory.resolve(".hybrid-work-calendar").resolve("config.properties");
    }

    private ApplicationConfigStore store() {
        return new ApplicationConfigStore(configFile());
    }

    private void writeConfig(String content) throws IOException {
        Files.createDirectories(configFile().getParent());
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
    }

    private String readConfig() throws IOException {
        return Files.readString(configFile(), StandardCharsets.ISO_8859_1);
    }

    private ExecutorService ioExecutor() {
        // One thread, like the application, so operations run in the order they were requested.
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executors.add(executor);
        return executor;
    }

    /** Starts as Main does: the configuration is read, its theme installed, then the panel created. */
    private MainPanel start(java.util.concurrent.Executor executor) {
        ApplicationConfigStore store = store();
        ConfigLoadResult loaded = store.load();
        return onEdt(() -> {
            Appearance.installAtStartup(loaded.startupTheme());
            return new MainPanel(CLOCK, store, loaded, executor);
        });
    }

    /** Chooses a theme as the View → Appearance menu does; returns the reported install failures. */
    private static List<ThemeChangeException> choose(MainPanel panel, ApplicationTheme theme) {
        return choose(panel, theme, Appearance::install);
    }

    private static List<ThemeChangeException> choose(MainPanel panel, ApplicationTheme theme,
            Consumer<ApplicationTheme> installer) {
        List<ThemeChangeException> failures = new ArrayList<>();
        onEdt(() -> MainFrame.chooseTheme(theme, panel,
                (requested, refresh) -> Appearance.changeTheme(requested, () -> {
                    // Headless there is no window for FlatLaf to update: update the panel instead.
                    SwingUtilities.updateComponentTreeUI(panel);
                    refresh.run();
                }, installer), failures::add));
        return failures;
    }

    private static void waitForThemeSave(MainPanel panel) {
        waitOnEdtUntil(() -> !panel.isThemeSavePending(), "the theme save finishes");
    }

    private static Optional<ApplicationTheme> activeTheme() {
        return onEdt(Appearance::activeTheme);
    }

    // ---- Startup ----------------------------------------------------------------------------

    @Nested
    @DisplayName("Startup")
    class Startup {

        @Test
        @DisplayName("Without a saved theme the application starts with Light")
        void startsWithLight() throws IOException {
            MainPanel panel = start(ioExecutor());
            assertAll(
                    () -> assertEquals(Optional.of(ApplicationTheme.LIGHT), activeTheme()),
                    () -> assertEquals(ThemePreference.LIGHT, onEdt(panel::getExpectedSavedTheme)),
                    () -> assertTrue(readConfig().endsWith("theme=LIGHT\nlanguage=ENGLISH\n")));
        }

        @Test
        @DisplayName("A file written before the theme existed starts with Light and keeps its cycle")
        void olderFileStartsWithLight() throws IOException {
            writeConfig(CYCLE);
            MainPanel panel = start(ioExecutor());
            assertAll(
                    () -> assertEquals(Optional.of(ApplicationTheme.LIGHT), activeTheme()),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(CYCLE, readConfig(), "not rewritten only because the theme is missing"));
        }

        @Test
        @DisplayName("A saved Dark theme is installed before the components are created")
        void startsWithDark() throws IOException {
            writeConfig(CYCLE + "theme=DARK\n");
            MainPanel panel = start(ioExecutor());
            MainMenuBar menuBar = onEdt(() -> new MainMenuBar(new PdfExportAction(panel::exportRequest,
                    new ScriptedExportDialogs(),
                    (request, destination, replace) -> new ExportFiles.Publication(destination, Optional.empty()), Runnable::run,
                    message -> { }, message -> { }), new ICalendarExportAction(panel::exportSnapshot,
                    new ScriptedICalendarDialogs(),
                    (request, destination, replace) -> new ExportFiles.Publication(destination, Optional.empty()), Runnable::run,
                    new ExportGuard(), message -> { }, message -> { }), () -> { }, theme -> { }));
            DayCell remoteDay = onEdt(() -> cellOf(panel, LocalDate.of(2026, 12, 28)));
            assertAll(
                    () -> assertEquals(Optional.of(ApplicationTheme.DARK), activeTheme()),
                    // Created after the installation, the components have the dark colors without
                    // any theme change or refresh.
                    () -> assertEquals(DARK_REMOTE_DAY, onEdt(remoteDay::getBackground)),
                    () -> assertTrue(onEdt(() -> menuBar.getThemeItem(ApplicationTheme.DARK).isSelected())),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(ThemePreference.DARK, onEdt(panel::getExpectedSavedTheme)));
        }

        @Test
        @DisplayName("An invalid theme starts with Light, keeps the valid cycle and leaves the file alone")
        void invalidThemeStartsWithLight() throws IOException {
            String content = CYCLE + "theme=UNKNOWN\n";
            writeConfig(content);
            MainPanel panel = start(ioExecutor());
            assertAll(
                    () -> assertEquals(Optional.of(ApplicationTheme.LIGHT), activeTheme()),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule)),
                    () -> assertEquals("Restored the saved cycle.", onEdt(panel::getStatusText)),
                    () -> assertNull(onEdt(panel::getExpectedSavedTheme)),
                    () -> assertEquals(content, readConfig()));
        }

        @Test
        @DisplayName("A valid theme is restored even when the cycle is invalid")
        void validThemeWithInvalidCycle() throws IOException {
            writeConfig("schemaVersion=1\nremoteWeeks=x\nonSiteWeeks=1\nreferenceWeekStart=\ntheme=DARK\n");
            MainPanel panel = start(ioExecutor());
            assertAll(
                    () -> assertEquals(Optional.of(ApplicationTheme.DARK), activeTheme()),
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(StatusSeverity.ERROR, onEdt(panel::getStatusSeverity)));
        }

        @Test
        @DisplayName("A saved theme that cannot be installed falls back to Light without changing the file")
        void failedSavedThemeFallsBackToLight() throws IOException {
            writeConfig(CYCLE + "theme=DARK\n");
            ConfigLoadResult loaded = store().load();
            List<ApplicationTheme> attempts = new ArrayList<>();
            ApplicationTheme installed = onEdt(() -> Appearance.installAtStartup(ApplicationTheme.of(loaded.startupTheme()),
                    theme -> {
                        attempts.add(theme);
                        if (theme == ApplicationTheme.DARK) {
                            throw new IllegalStateException("simulated failure");
                        }
                        Appearance.install(theme);
                    }));
            MainPanel panel = onEdt(() -> new MainPanel(CLOCK, store(), loaded, ioExecutor()));
            assertAll(
                    () -> assertEquals(ApplicationTheme.LIGHT, installed),
                    () -> assertEquals(List.of(ApplicationTheme.DARK, ApplicationTheme.LIGHT), attempts),
                    () -> assertEquals(Optional.of(ApplicationTheme.LIGHT), activeTheme()),
                    () -> assertEquals(CYCLE + "theme=DARK\n", readConfig(), "the preference is not overwritten"),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule)));

            // The file still holds Dark: choosing Light, the theme in use, saves it.
            choose(panel, ApplicationTheme.LIGHT);
            waitForThemeSave(panel);
            assertEquals(CYCLE + "theme=LIGHT\n", readConfig());
        }

        @Test
        @DisplayName("If Light cannot be installed either, startup fails with both errors")
        void failedFallbackFailsStartup() {
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> onEdt(() -> Appearance.installAtStartup(ApplicationTheme.DARK, theme -> {
                        throw new IllegalStateException("cannot install " + theme);
                    })));
            assertAll(
                    () -> assertEquals("cannot install LIGHT", failure.getMessage()),
                    () -> assertEquals("cannot install DARK", failure.getSuppressed()[0].getMessage()));
        }

        @Test
        @DisplayName("If the default theme fails, it is not tried twice")
        void failedDefaultIsNotRetried() {
            AtomicInteger attempts = new AtomicInteger();
            assertThrows(IllegalStateException.class, () -> onEdt(() -> Appearance.installAtStartup(
                    ApplicationTheme.LIGHT, theme -> {
                        attempts.incrementAndGet();
                        throw new IllegalStateException("simulated failure");
                    })));
            assertEquals(1, attempts.get());
        }
    }

    // ---- Choosing a theme -------------------------------------------------------------------

    @Nested
    @DisplayName("Choosing a theme")
    class Choosing {

        @Test
        @DisplayName("A successful change is saved at once, keeping the cycle")
        void savesAfterSuccessfulChange() throws IOException {
            writeConfig(CYCLE + "theme=LIGHT\n");
            MainPanel panel = start(ioExecutor());

            assertTrue(choose(panel, ApplicationTheme.DARK).isEmpty());
            waitForThemeSave(panel);
            assertAll(
                    () -> assertEquals(Optional.of(ApplicationTheme.DARK), activeTheme()),
                    () -> assertEquals(CYCLE + "theme=DARK\n", readConfig()),
                    () -> assertEquals("Restored the saved cycle.", onEdt(panel::getStatusText), "no new message"),
                    () -> assertEquals(ThemePreference.DARK, onEdt(panel::getExpectedSavedTheme)),
                    () -> assertEquals(ThemePreference.DARK, store().load().startupTheme(), "restored next time"));

            choose(panel, ApplicationTheme.LIGHT);
            waitForThemeSave(panel);
            assertEquals(CYCLE + "theme=LIGHT\n", readConfig());
        }

        @Test
        @DisplayName("A theme that cannot be installed is not saved")
        void failedInstallIsNotSaved() throws IOException {
            writeConfig(CYCLE + "theme=LIGHT\n");
            ManualExecutor executor = new ManualExecutor();
            MainPanel panel = start(executor);
            FileTime modified = Files.getLastModifiedTime(configFile());

            List<ThemeChangeException> failures = choose(panel, ApplicationTheme.DARK, theme -> {
                if (theme == ApplicationTheme.DARK) {
                    throw new IllegalStateException("simulated failure");
                }
                Appearance.install(theme);
            });
            assertAll(
                    () -> assertEquals(1, failures.size()),
                    () -> assertEquals(Optional.of(ApplicationTheme.LIGHT), failures.get(0).getRestored()),
                    () -> assertEquals(Optional.of(ApplicationTheme.LIGHT), activeTheme()),
                    () -> assertEquals(0, executor.pendingCount(), "no save was queued"),
                    () -> assertFalse(onEdt(panel::isThemeSavePending)),
                    () -> assertEquals(CYCLE + "theme=LIGHT\n", readConfig()),
                    () -> assertEquals(modified, Files.getLastModifiedTime(configFile())));
        }

        @Test
        @DisplayName("Choosing the active, saved theme neither reinstalls it nor writes the file")
        void activeSavedThemeIsANoOp() throws IOException {
            writeConfig(CYCLE + "theme=DARK\n");
            ManualExecutor executor = new ManualExecutor();
            MainPanel panel = start(executor);
            LookAndFeel installed = onEdt(UIManager::getLookAndFeel);
            AtomicInteger installs = new AtomicInteger();

            choose(panel, ApplicationTheme.DARK, theme -> {
                installs.incrementAndGet();
                Appearance.install(theme);
            });
            assertAll(
                    () -> assertEquals(0, installs.get()),
                    () -> assertSame(installed, onEdt(UIManager::getLookAndFeel)),
                    () -> assertEquals(0, executor.pendingCount()));
        }

        @Test
        @DisplayName("Choosing a theme again while its save is queued writes it only once")
        void queuedSaveIsNotRepeated() {
            ManualExecutor executor = new ManualExecutor();
            MainPanel panel = start(executor);
            choose(panel, ApplicationTheme.DARK);
            choose(panel, ApplicationTheme.DARK);
            choose(panel, ApplicationTheme.DARK);
            assertEquals(1, executor.pendingCount());
            executor.runAll();
            waitForThemeSave(panel);
        }

        @Test
        @DisplayName("A failed save keeps the theme active, is reported and can be retried")
        void failedSaveKeepsThemeAndRetries() throws IOException {
            ApplicationTheme theme = ApplicationTheme.DARK;
            assumeTrue(Files.getFileStore(temporaryDirectory).supportsFileAttributeView("posix"),
                    "Requires POSIX permissions");
            writeConfig(CYCLE + "theme=LIGHT\n");
            MainPanel panel = start(ioExecutor());
            Path directory = configFile().getParent();
            LookAndFeel installed;

            Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-x------"));
            try {
                assumeFalse(Files.isWritable(directory), "Permissions are not enforced (running as root?)");
                choose(panel, theme);
                waitForThemeSave(panel);
                installed = onEdt(UIManager::getLookAndFeel);
                assertAll(
                        () -> assertEquals(Optional.of(theme), activeTheme(), "the theme stays for the session"),
                        () -> assertEquals(StatusSeverity.ERROR, onEdt(panel::getStatusSeverity)),
                        () -> assertTrue(onEdt(panel::getStatusText).startsWith(
                                "The theme was applied, but your appearance preference could not be saved (permission denied: "
                                        + directory + ")"),
                                () -> onEdt(panel::getStatusText)),
                        () -> assertTrue(onEdt(panel::getStatusText).endsWith("to retry.")),
                        () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule)),
                        () -> assertEquals(CYCLE + "theme=LIGHT\n", readConfig(), "the previous file is kept"),
                        () -> assertNull(onEdt(panel::getExpectedSavedTheme)));
            } finally {
                Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"));
            }

            // Choosing the same theme again saves it, without installing it again.
            choose(panel, theme);
            waitForThemeSave(panel);
            assertAll(
                    () -> assertSame(installed, onEdt(UIManager::getLookAndFeel)),
                    () -> assertEquals("Your appearance preference was saved.", onEdt(panel::getStatusText)),
                    () -> assertEquals(StatusSeverity.INFO, onEdt(panel::getStatusSeverity)),
                    () -> assertEquals(CYCLE + "theme=" + theme.getPreference().name() + "\n", readConfig()),
                    () -> assertEquals(theme.getPreference(), onEdt(panel::getExpectedSavedTheme)));
        }

        @Test
        @DisplayName("A theme save refuses to replace a file it cannot keep, and says so")
        void unknownSchemaIsProtected() throws IOException {
            String content = "schemaVersion=9\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n";
            writeConfig(content);
            MainPanel panel = start(ioExecutor());
            choose(panel, ApplicationTheme.DARK);
            waitForThemeSave(panel);
            assertAll(
                    () -> assertEquals(Optional.of(ApplicationTheme.DARK), activeTheme()),
                    () -> assertEquals(content, readConfig()),
                    () -> assertTrue(onEdt(panel::getStatusText).contains("unknown schemaVersion '9'"),
                            () -> onEdt(panel::getStatusText)));
        }

        @Test
        @DisplayName("Quick consecutive changes are saved in order, and the last choice wins")
        void consecutiveChangesKeepTheLastChoice() throws IOException {
            writeConfig(CYCLE + "theme=LIGHT\n");
            MainPanel panel = start(ioExecutor());
            for (int round = 0; round < 15; round++) {
                choose(panel, round % 2 == 0 ? ApplicationTheme.DARK : ApplicationTheme.LIGHT);
            }
            waitForThemeSave(panel);
            assertAll(
                    () -> assertEquals(Optional.of(ApplicationTheme.DARK), activeTheme()),
                    () -> assertEquals(CYCLE + "theme=DARK\n", readConfig()),
                    () -> assertEquals(List.of(Path.of("config.properties")), filesInConfigDirectory()));
        }

        @Test
        @DisplayName("The failure of an older choice is not reported once a newer choice was saved")
        void olderFailureIsNotReported() throws IOException {
            assumeTrue(Files.getFileStore(temporaryDirectory).supportsFileAttributeView("posix"),
                    "Requires POSIX permissions");
            writeConfig(CYCLE + "theme=LIGHT\n");
            ManualExecutor executor = new ManualExecutor();
            MainPanel panel = start(executor);
            choose(panel, ApplicationTheme.DARK);
            choose(panel, ApplicationTheme.LIGHT);
            assertEquals(2, executor.pendingCount());

            Path directory = configFile().getParent();
            Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-x------"));
            try {
                assumeFalse(Files.isWritable(directory), "Permissions are not enforced (running as root?)");
                executor.runNext();
            } finally {
                Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"));
            }
            executor.runNext();
            waitForThemeSave(panel);
            assertAll(
                    () -> assertEquals(StatusSeverity.INFO, onEdt(panel::getStatusSeverity)),
                    () -> assertEquals("Restored the saved cycle.", onEdt(panel::getStatusText)),
                    () -> assertEquals(CYCLE + "theme=LIGHT\n", readConfig()),
                    () -> assertEquals(ThemePreference.LIGHT, onEdt(panel::getExpectedSavedTheme)));
        }

        @Test
        @DisplayName("A theme change keeps the pending settings unsaved and the calendar as it was")
        void pendingSettingsAreNotSaved() throws IOException {
            writeConfig(CYCLE + "theme=LIGHT\n");
            MainPanel panel = start(ioExecutor());
            onEdt(() -> {
                panel.getRemoteWeeksSpinner().setValue(5);
                textField(panel.getOnSiteWeeksSpinner()).setText("7x");
                selectWeek(panel, LocalDate.of(2026, 12, 27));
            });
            String status = onEdt(panel::getStatusText);

            choose(panel, ApplicationTheme.DARK);
            waitForThemeSave(panel);
            assertAll(
                    () -> assertEquals(CYCLE + "theme=DARK\n", readConfig(), "only the theme changed"),
                    () -> assertEquals(5, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())),
                    () -> assertEquals("7x", onEdt(() -> textField(panel.getOnSiteWeeksSpinner()).getText())),
                    () -> assertEquals(LocalDate.of(2026, 12, 27), onEdt(panel::getSelectedWeekStart)),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(status, onEdt(panel::getStatusText)),
                    () -> assertFalse(onEdt(panel::isBusy)));
        }
    }

    // ---- Generate, Reset and closing -------------------------------------------------------

    @Nested
    @DisplayName("Generate, Reset and closing")
    class OtherOperations {

        @Test
        @DisplayName("Generate after a theme change saves the cycle and keeps the theme")
        void generateKeepsTheme() throws IOException {
            ManualExecutor executor = new ManualExecutor();
            MainPanel panel = start(executor);
            choose(panel, ApplicationTheme.DARK);
            onEdt(() -> selectWeek(panel, WEEK_OF_DECEMBER_13));
            onEdt(() -> panel.getGenerateButton().doClick(0));
            assertEquals(2, executor.pendingCount(), "the theme save, then Generate");

            executor.runAll();
            waitOnEdtUntil(() -> !panel.isBusy() && !panel.isThemeSavePending(), "both saves finish");
            assertAll(
                    () -> assertEquals("schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
                            + "referenceWeekStart=2026-12-13\ntheme=DARK\nlanguage=ENGLISH\n", readConfig()),
                    () -> assertEquals("Calendar generated and saved.", onEdt(panel::getStatusText)),
                    () -> assertEquals(ThemePreference.DARK, onEdt(panel::getExpectedSavedTheme)));
        }

        @Test
        @DisplayName("A theme change while Generate is saving keeps both")
        void themeChangeDuringGenerate() throws IOException {
            ManualExecutor executor = new ManualExecutor();
            MainPanel panel = start(executor);
            onEdt(() -> selectWeek(panel, WEEK_OF_DECEMBER_13));
            onEdt(() -> panel.getGenerateButton().doClick(0));
            choose(panel, ApplicationTheme.DARK);
            assertTrue(onEdt(panel::isBusy));

            executor.runAll();
            waitOnEdtUntil(() -> !panel.isBusy() && !panel.isThemeSavePending(), "both saves finish");
            ConfigLoadResult saved = store().load();
            assertAll(
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1), saved.schedule().orElseThrow()),
                    () -> assertEquals(Optional.of(ThemePreference.DARK), saved.theme()),
                    () -> assertEquals(ThemePreference.DARK, onEdt(panel::getExpectedSavedTheme)));
        }

        @Test
        @DisplayName("Reset after a theme change removes the cycle and keeps the theme")
        void resetKeepsTheme() throws IOException {
            writeConfig(CYCLE + "theme=LIGHT\n");
            ManualExecutor executor = new ManualExecutor();
            MainPanel panel = start(executor);
            choose(panel, ApplicationTheme.DARK);
            onEdt(() -> panel.getResetButton().doClick(0));

            executor.runAll();
            waitOnEdtUntil(() -> !panel.isBusy() && !panel.isThemeSavePending(), "both saves finish");
            assertAll(
                    () -> assertEquals("schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
                            + "referenceWeekStart=\ntheme=DARK\n", readConfig()),
                    () -> assertEquals(Optional.of(ApplicationTheme.DARK), activeTheme(), "Reset does not change the theme"),
                    () -> assertNull(onEdt(panel::getActiveSchedule)));
        }

        @Test
        @DisplayName("Generate repairs an invalid theme with Light; choosing Light then writes nothing")
        void generateRepairsInvalidTheme() throws IOException {
            writeConfig(CYCLE + "theme=PURPLE\n");
            ManualExecutor executor = new ManualExecutor();
            MainPanel panel = start(executor);
            onEdt(() -> panel.getGenerateButton().doClick(0));
            executor.runAll();
            waitOnEdtUntil(() -> !panel.isBusy(), "Generate finishes");
            // Generate also migrates the version 1 file to version 2.
            assertEquals("schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=2\nonSiteWeeks=2\n"
                    + "referenceWeekStart=2026-12-13\ntheme=LIGHT\n", readConfig());

            choose(panel, ApplicationTheme.LIGHT);
            assertEquals(0, executor.pendingCount());
        }

        @Test
        @DisplayName("Closing right after a theme change lets the save finish")
        void closingFinishesTheSave() throws Exception {
            writeConfig(CYCLE + "theme=LIGHT\n");
            ExecutorService executor = Executors.newSingleThreadExecutor();
            MainPanel panel = start(executor);
            choose(panel, ApplicationTheme.DARK);
            // As MainFrame does when the window closes: no new tasks, queued ones still run.
            executor.shutdown();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            assertEquals(CYCLE + "theme=DARK\n", readConfig());
        }
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private List<Path> filesInConfigDirectory() throws IOException {
        try (Stream<Path> files = Files.list(configFile().getParent())) {
            return files.map(Path::getFileName).toList();
        }
    }

    private static DayCell cellOf(MainPanel panel, LocalDate date) {
        return panel.getCalendarPanel().getCells().stream()
                .filter(cell -> cell.getDate().equals(date)).findFirst().orElseThrow();
    }

    private static JFormattedTextField textField(JSpinner spinner) {
        return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
    }

    /** Selects a visible week; must run on the EDT. */
    private static void selectWeek(MainPanel panel, LocalDate weekStart) {
        CalendarPanel calendar = panel.getCalendarPanel();
        int row = calendar.getVisibleMonth().getWeekStarts().indexOf(weekStart);
        assertTrue(row >= 0, () -> weekStart + " is not visible");
        calendar.moveFocus(CalendarMonth.WEEK_COUNT);
        calendar.moveFocus(row - CalendarMonth.WEEK_COUNT + 1);
        calendar.selectFocusedWeek();
    }
}
