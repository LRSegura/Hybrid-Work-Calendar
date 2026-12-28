package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JSpinner;
import javax.swing.KeyStroke;
import javax.swing.UIManager;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExporter;
import com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporter;
import com.github.lrsegura.hybridworkcalendar.export.WorkdayFilter;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.ui.MainPanel.StatusSeverity;

/**
 * Changing the language in place (RF-16): the window's menus, content and actions are shown in
 * the chosen language, without creating anything again, running an action or changing state, and
 * the choice is saved like the theme. A JFrame cannot be created headless, so the window is
 * assembled here from its parts, which {@link MainFrame#presentLanguage} and
 * {@link MainFrame#chooseLanguage} drive as the real window does.
 */
@ExtendWith(FlatLafExtension.class)
class LanguageSwitchTest {

    /** Friday, December 11, 2026. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);
    private static final Messages ENGLISH = Messages.english();
    private static final Messages SPANISH = Messages.of(ApplicationLanguage.SPANISH);

    @TempDir
    Path temporaryDirectory;

    private final List<ExecutorService> executors = new ArrayList<>();
    private Locale previousComponentLocale;
    private Locale previousDefaultsLocale;

    @BeforeEach
    void rememberLocales() {
        previousComponentLocale = onEdt(JComponent::getDefaultLocale);
        previousDefaultsLocale = onEdt(() -> UIManager.getDefaults().getDefaultLocale());
    }

    @AfterEach
    void restore() throws InterruptedException {
        for (ExecutorService executor : executors) {
            executor.shutdown();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
        onEdt(() -> {
            JComponent.setDefaultLocale(previousComponentLocale);
            UIManager.getDefaults().setDefaultLocale(previousDefaultsLocale);
            UIManager.getLookAndFeelDefaults().setDefaultLocale(previousDefaultsLocale);
        });
    }

    // ---- The window, assembled headless ------------------------------------------------------

    /** The parts of the main window that a language change touches. */
    private final class Window {

        final MainPanel panel;
        final ScriptedExportDialogs pdfDialogs = new ScriptedExportDialogs();
        final ScriptedICalendarDialogs iCalendarDialogs = new ScriptedICalendarDialogs();
        final ManualExecutor exportExecutor = new ManualExecutor();
        final PdfExportAction pdfAction;
        final ICalendarExportAction iCalendarAction;
        final MainMenuBar menuBar;
        final List<String> reportedFailures = new ArrayList<>();
        MainFrame.LanguageLoader loader = Messages::of;
        /** When set, showing this language fails after the content has changed. */
        ApplicationLanguage failToShow;
        Messages shown;
        /** How many times the texts of a language were shown after the window was assembled. */
        int presentations;

        Window(java.util.concurrent.Executor ioExecutor, Messages start) {
            ApplicationConfigStore store = store();
            ConfigLoadResult loaded = store.load();
            shown = start;
            panel = onEdt(() -> new MainPanel(CLOCK, store, loaded, ioExecutor, start));
            ExportGuard guard = new ExportGuard();
            pdfAction = onEdt(() -> new PdfExportAction(panel::exportRequest, pdfDialogs,
                    new PdfCalendarExporter()::export, exportExecutor, guard, panel::showExportSucceeded,
                    panel::showExportFailed));
            iCalendarAction = onEdt(() -> new ICalendarExportAction(panel::exportSnapshot, iCalendarDialogs,
                    new ICalendarExporter()::export, exportExecutor, guard, panel::showExportSucceeded,
                    panel::showExportFailed));
            panel.setExportableListener(guard::refresh);
            menuBar = onEdt(() -> new MainMenuBar(pdfAction, iCalendarAction, () -> {
            }, theme -> {
            }, this::choose, () -> shown));
            onEdt(() -> MainFrame.presentLanguage(start, pdfAction, iCalendarAction, panel, menuBar));
        }

        /** What the View → Language items do. */
        void choose(ApplicationLanguage language) {
            shown = MainFrame.chooseLanguage(language, shown, loader, next -> {
                presentations++;
                MainFrame.presentLanguage(next, pdfAction, iCalendarAction, panel, menuBar);
                if (next.getLanguage() == failToShow) {
                    throw new IllegalStateException("simulated failure");
                }
            }, panel::saveLanguage, (failed, failure) -> reportedFailures.add(failed + ": " + failure.getMessage()));
        }

        void chooseOnEdt(ApplicationLanguage language) {
            onEdt(() -> choose(language));
        }

        /** Chooses a language as the user does, from the menu. */
        void clickLanguage(ApplicationLanguage language) {
            onEdt(() -> menuBar.getLanguageItem(language).doClick(0));
        }

        void waitForSaves() {
            waitOnEdtUntil(() -> !panel.isLanguageSavePending() && !panel.isBusy(), "the saves finish");
        }
    }

    private Path configFile() {
        return temporaryDirectory.resolve(".hybrid-work-calendar").resolve("config.properties");
    }

    private ApplicationConfigStore store() {
        return new ApplicationConfigStore(configFile());
    }

    private String readConfig() throws IOException {
        return Files.readString(configFile(), StandardCharsets.ISO_8859_1);
    }

    private void writeConfig(String content) throws IOException {
        Files.createDirectories(configFile().getParent());
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
    }

    private ExecutorService ioExecutor() {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executors.add(executor);
        return executor;
    }

    private Window window() {
        Window window = new Window(ioExecutor(), ENGLISH);
        window.waitForSaves();
        return window;
    }

    // ---- Menus ------------------------------------------------------------------------------

    @Nested
    @DisplayName("Menus")
    class Menus {

        @Test
        @DisplayName("View → Language holds English and Español, named in their own language, English selected")
        void languageMenu() {
            Window window = window();
            onEdt(() -> {
                JMenu view = window.menuBar.getViewMenu();
                JMenu language = assertInstanceOfMenu(view.getMenuComponent(1));
                assertSame(window.menuBar.getLanguageMenu(), language);
                assertAll(
                        () -> assertEquals("Language", language.getText()),
                        () -> assertEquals(KeyEvent.VK_L, language.getMnemonic()),
                        () -> assertEquals(2, language.getMenuComponentCount()),
                        () -> assertEquals("English", window.menuBar.getLanguageItem(ApplicationLanguage.ENGLISH).getText()),
                        () -> assertEquals("Español", window.menuBar.getLanguageItem(ApplicationLanguage.SPANISH).getText()),
                        () -> assertTrue(window.menuBar.getLanguageItem(ApplicationLanguage.ENGLISH).isSelected()),
                        () -> assertFalse(window.menuBar.getLanguageItem(ApplicationLanguage.SPANISH).isSelected()));
            });
        }

        @Test
        @DisplayName("In Spanish every menu, item and action is in Spanish; the autonyms, actions and shortcuts stay")
        void spanishMenus() {
            Window window = window();
            KeyStroke pdfShortcut = onEdt(() -> window.menuBar.getExportItem().getAccelerator());
            KeyStroke iCalendarShortcut = onEdt(() -> window.menuBar.getICalendarExportItem().getAccelerator());
            window.clickLanguage(ApplicationLanguage.SPANISH);
            onEdt(() -> {
                MainMenuBar menus = window.menuBar;
                assertAll(
                        () -> assertEquals("Archivo", menus.getFileMenu().getText()),
                        () -> assertEquals(KeyEvent.VK_A, menus.getFileMenu().getMnemonic()),
                        () -> assertEquals("Vista", menus.getViewMenu().getText()),
                        () -> assertEquals("Apariencia", menus.getAppearanceMenu().getText()),
                        () -> assertEquals("Idioma", menus.getLanguageMenu().getText()),
                        () -> assertEquals(KeyEvent.VK_I, menus.getLanguageMenu().getMnemonic()),
                        () -> assertEquals("Ayuda", menus.getHelp().getText()),
                        () -> assertEquals(KeyEvent.VK_Y, menus.getHelp().getMnemonic()),
                        () -> assertEquals("Acerca de", menus.getAboutItem().getText()),
                        () -> assertEquals("Claro", menus.getThemeItem(ApplicationTheme.LIGHT).getText()),
                        () -> assertEquals("Oscuro", menus.getThemeItem(ApplicationTheme.DARK).getText()),
                        () -> assertEquals("Exportar a PDF...", menus.getExportItem().getText()),
                        () -> assertEquals(KeyEvent.VK_P, menus.getExportItem().getMnemonic()),
                        () -> assertEquals("Exportar a iCalendar...", menus.getICalendarExportItem().getText()),
                        () -> assertSame(window.pdfAction, menus.getExportItem().getAction()),
                        () -> assertSame(window.iCalendarAction, menus.getICalendarExportItem().getAction()),
                        () -> assertEquals(pdfShortcut, menus.getExportItem().getAccelerator()),
                        () -> assertEquals(iCalendarShortcut, menus.getICalendarExportItem().getAccelerator()),
                        () -> assertEquals(SPANISH.text("export.pdf.action.description"),
                                menus.getExportItem().getAccessibleContext().getAccessibleDescription()),
                        () -> assertEquals("Mostrar la aplicación en español",
                                menus.getLanguageItem(ApplicationLanguage.SPANISH).getAccessibleContext()
                                        .getAccessibleDescription()),
                        () -> assertEquals("English", menus.getLanguageItem(ApplicationLanguage.ENGLISH).getText()),
                        () -> assertEquals("Español", menus.getLanguageItem(ApplicationLanguage.SPANISH).getText()),
                        () -> assertTrue(menus.getLanguageItem(ApplicationLanguage.SPANISH).isSelected()),
                        () -> assertFalse(menus.getLanguageItem(ApplicationLanguage.ENGLISH).isSelected()));
            });
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("Mnemonics are unique within each menu, and every one is a letter of its text")
        void uniqueMnemonics(ApplicationLanguage language) {
            Window window = window();
            window.chooseOnEdt(language);
            onEdt(() -> {
                List<List<AbstractButton>> levels = new ArrayList<>();
                List<AbstractButton> top = new ArrayList<>();
                for (int index = 0; index < window.menuBar.getMenuCount(); index++) {
                    JMenu menu = window.menuBar.getMenu(index);
                    top.add(menu);
                    levels.add(items(menu));
                    for (AbstractButton item : items(menu)) {
                        if (item instanceof JMenu submenu && submenu != window.menuBar.getLanguageMenu()) {
                            levels.add(items(submenu));
                        }
                    }
                }
                levels.add(top);
                for (List<AbstractButton> level : levels) {
                    Set<Integer> seen = new HashSet<>();
                    for (AbstractButton button : level) {
                        int mnemonic = button.getMnemonic();
                        assertTrue(mnemonic != 0, button::getText);
                        assertTrue(seen.add(mnemonic), () -> language + ": duplicate mnemonic on " + button.getText());
                        assertTrue(button.getText().toUpperCase(Locale.ROOT).indexOf(mnemonic) >= 0, button::getText);
                    }
                }
            });
        }

        @Test
        @DisplayName("Switching back and forth adds no listener and keeps one handler per item")
        void noDuplicateHandlers() {
            Window window = window();
            List<Integer> before = listenerCounts(window);
            for (int round = 0; round < 3; round++) {
                window.clickLanguage(ApplicationLanguage.SPANISH);
                window.clickLanguage(ApplicationLanguage.ENGLISH);
            }
            assertEquals(before, listenerCounts(window));
        }

        @Test
        @DisplayName("Choosing the saved language writes nothing")
        void savedLanguageIsNoOp() throws IOException {
            Window window = window();
            window.clickLanguage(ApplicationLanguage.SPANISH);
            window.waitForSaves();
            assertTrue(readConfig().endsWith("language=SPANISH\n"));
            Files.delete(configFile());
            window.clickLanguage(ApplicationLanguage.SPANISH);
            window.waitForSaves();
            assertAll(
                    () -> assertFalse(Files.exists(configFile()), "nothing was written"),
                    () -> assertEquals(ApplicationLanguage.SPANISH, window.shown.getLanguage()),
                    () -> assertNull(onEdt(window.panel::getStatusMessage)));
        }

        @Test
        @DisplayName("Texts that cannot be loaded keep the language shown, are reported and are not saved")
        void unloadableLanguage() throws IOException {
            Window window = window();
            String before = readConfig();
            window.loader = language -> {
                throw new MissingResourceException("damaged", Messages.class.getName(), "");
            };
            window.clickLanguage(ApplicationLanguage.SPANISH);
            window.waitForSaves();
            assertAll(
                    () -> assertEquals(ApplicationLanguage.ENGLISH, window.shown.getLanguage()),
                    () -> assertEquals(List.of("SPANISH: damaged"), window.reportedFailures),
                    () -> assertTrue(onEdt(() -> window.menuBar.getLanguageItem(ApplicationLanguage.ENGLISH).isSelected())),
                    () -> assertEquals("Generate", onEdt(window.panel.getGenerateButton()::getText)),
                    () -> assertEquals("File", onEdt(window.menuBar.getFileMenu()::getText)),
                    () -> assertEquals(before, readConfig()));
        }

        @Test
        @DisplayName("A failure while showing the texts shows every text in the previous language again, unsaved")
        void failedRefreshRestoresPreviousLanguage() throws IOException {
            Window window = window();
            String before = readConfig();
            window.failToShow = ApplicationLanguage.SPANISH;
            window.clickLanguage(ApplicationLanguage.SPANISH);
            window.waitForSaves();
            assertAll(
                    () -> assertEquals(ApplicationLanguage.ENGLISH, window.shown.getLanguage()),
                    () -> assertEquals(1, window.reportedFailures.size()),
                    () -> assertTrue(onEdt(() -> window.menuBar.getLanguageItem(ApplicationLanguage.ENGLISH).isSelected())),
                    () -> assertEquals("Generate", onEdt(window.panel.getGenerateButton()::getText)),
                    () -> assertEquals("File", onEdt(window.menuBar.getFileMenu()::getText)),
                    () -> assertEquals("Export to PDF...", onEdt(() -> window.pdfAction.getValue(javax.swing.Action.NAME))),
                    () -> assertEquals(ENGLISH, onEdt(window.panel::getMessages)),
                    () -> assertEquals(before, readConfig()));
        }
    }

    // ---- Content ----------------------------------------------------------------------------

    @Nested
    @DisplayName("Content")
    class Content {

        @Test
        @DisplayName("Every visible text of the window follows the language, the hidden annual view too")
        void textsFollowLanguage() {
            Window window = window();
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            onEdt(() -> {
                MainPanel panel = window.panel;
                CompactMonthPanel january = panel.getAnnualCalendarPanel().getMonthPanels().getFirst();
                assertAll(
                        () -> assertEquals("Generar", panel.getGenerateButton().getText()),
                        () -> assertEquals("Restablecer", panel.getResetButton().getText()),
                        () -> assertEquals("Hoy", panel.getTodayButton().getText()),
                        () -> assertEquals("Mensual", panel.getMonthlyViewButton().getText()),
                        () -> assertEquals("Anual", panel.getAnnualViewButton().getText()),
                        () -> assertEquals("Diciembre de 2026", panel.getMonthText()),
                        () -> assertEquals("Haz clic en una semana", panel.getSelectedWeekText()),
                        () -> assertEquals("Sin ciclo activo", panel.getActiveCycleSummaryText()),
                        () -> assertEquals("Ciclo activo: ninguno", panel.getActiveCycleText()),
                        () -> assertEquals(List.of("Dom", "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb"),
                                panel.getCalendarPanel().getDayNameLabels().stream().map(javax.swing.JLabel::getText).toList()),
                        () -> assertEquals("Enero", january.getHeadingButton().getText()),
                        () -> assertEquals(List.of("Do", "Lu", "Ma", "Mi", "Ju", "Vi", "Sá"),
                                january.getDayNameLabels().stream().map(javax.swing.JLabel::getText).toList()),
                        () -> assertEquals(List.of("Remoto", "Presencial", "Días no laborables", "Hoy", "Semana seleccionada",
                                "Día de vacaciones", "Día de descanso", "Día feriado", "Día libre de empresa"),
                                panel.getLegendEntries().stream().map(javax.swing.JLabel::getText).toList()),
                        () -> assertEquals("Ciclo semanal", rendered(panel.getScheduleTypeComboBox(), ScheduleType.WEEKLY)),
                        () -> assertEquals("Elige un día", rendered(panel.getOnSiteDayComboBox(), null)),
                        () -> assertEquals("Miércoles", rendered(panel.getOnSiteDayComboBox(), DayOfWeek.WEDNESDAY)));
            });
            window.chooseOnEdt(ApplicationLanguage.ENGLISH);
            onEdt(() -> assertAll(
                    () -> assertEquals("Generate", window.panel.getGenerateButton().getText()),
                    () -> assertEquals("December 2026", window.panel.getMonthText()),
                    () -> assertEquals("January", window.panel.getAnnualCalendarPanel().getMonthPanels().getFirst()
                            .getHeadingButton().getText()),
                    () -> assertEquals("Sun", window.panel.getCalendarPanel().getDayNameLabels().getFirst().getText())));
        }

        @Test
        @DisplayName("Repeated switches keep the cycle, the selection, the hover, pending text, drafts, the view and the scroll")
        void stateIsKept() throws IOException {
            Window window = window();
            generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            MainPanel panel = window.panel;
            onEdt(() -> {
                panel.getNextMonthButton().doClick(0);
                selectWeek(panel, LocalDate.of(2027, 1, 10));
                // The hover follows the pointer's position, so the cells need their bounds.
                panel.setSize(1000, 760);
                layOutTree(panel);
                DayCell monday = cellOf(panel, LocalDate.of(2027, 1, 18));
                monday.dispatchEvent(new MouseEvent(monday, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0,
                        2, 2, 0, false, MouseEvent.NOBUTTON));
                // Typed but not committed: a language change must neither commit nor discard it.
                textField(panel.getRemoteWeeksSpinner()).setText("7");
                textField(panel.getOnSiteWeeksSpinner()).setText("x");
            });
            String fileBefore = readConfig();
            PanelState before = PanelState.of(panel);
            assertNotNull(before.hoveredWeek(), "the hover is set");
            for (int round = 0; round < 3; round++) {
                window.chooseOnEdt(ApplicationLanguage.SPANISH);
                assertEquals(before, PanelState.of(panel));
                window.chooseOnEdt(ApplicationLanguage.ENGLISH);
                assertEquals(before, PanelState.of(panel));
            }
            window.waitForSaves();
            assertEquals(fileBefore, readConfig(), "no cycle was saved, and the file ends where it began");
        }

        @Test
        @DisplayName("Switches in the annual view keep the view, the year and the scroll position")
        void annualViewIsKept() {
            Window window = window();
            MainPanel panel = window.panel;
            onEdt(() -> {
                panel.getAnnualViewButton().doClick(0);
                panel.getNextMonthButton().doClick(0);
                panel.setSize(1000, 380);
                layOutTree(panel);
                panel.getAnnualCalendarPanel().getScrollPane().getVerticalScrollBar().setValue(120);
            });
            int scroll = onEdt(() -> panel.getAnnualCalendarPanel().getScrollPane().getVerticalScrollBar().getValue());
            YearMonth cursor = onEdt(panel::getNavigationCursor);
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            onEdt(() -> assertAll(
                    () -> assertEquals(CalendarView.ANNUAL, panel.getView()),
                    () -> assertEquals(cursor, panel.getNavigationCursor()),
                    () -> assertEquals("2027", panel.getMonthText()),
                    () -> assertEquals(scroll, panel.getAnnualCalendarPanel().getScrollPane().getVerticalScrollBar().getValue()),
                    () -> assertEquals(SPANISH.text("navigation.previousYear"),
                            panel.getPreviousMonthButton().getToolTipText()),
                    () -> assertEquals("Dom", panel.getCalendarPanel().getDayNameLabels().getFirst().getText(),
                            "the hidden monthly calendar is not stale")));
        }

        @Test
        @DisplayName("The single-day drafts stay selected and are shown in the new language")
        void singleDayDrafts() {
            Window window = window();
            MainPanel panel = window.panel;
            onEdt(() -> {
                panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
                panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.THURSDAY);
            });
            List<String> actions = new ArrayList<>();
            onEdt(() -> {
                panel.getScheduleTypeComboBox().addActionListener(event -> actions.add("type"));
                panel.getOnSiteDayComboBox().addActionListener(event -> actions.add("day"));
            });
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            onEdt(() -> assertAll(
                    () -> assertEquals(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS, panel.getScheduleTypeComboBox().getSelectedItem()),
                    () -> assertEquals(DayOfWeek.THURSDAY, panel.getOnSiteDayComboBox().getSelectedItem()),
                    () -> assertTrue(panel.isShowingSingleDayControls()),
                    () -> assertEquals("Semana de referencia", panel.getSelectedWeekCaption()),
                    () -> assertEquals("Jueves", rendered(panel.getOnSiteDayComboBox(), DayOfWeek.THURSDAY)),
                    () -> assertEquals(List.of(), actions, "selecting a localized label applies nothing"),
                    () -> assertNull(panel.getActiveSchedule())));
        }
    }

    // ---- Status -----------------------------------------------------------------------------

    @Nested
    @DisplayName("Status messages")
    class Status {

        @Test
        @DisplayName("A message already shown is shown again in the new language, with its severity")
        void statusIsRerendered() {
            Window window = window();
            generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            assertEquals("Calendar generated and saved.", onEdt(window.panel::getStatusText));
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            window.waitForSaves();
            assertAll(
                    () -> assertEquals("Calendario generado y guardado.", onEdt(window.panel::getStatusText),
                            "a language save does not replace an unrelated message"),
                    () -> assertEquals(StatusSeverity.INFO, onEdt(window.panel::getStatusSeverity)),
                    () -> assertEquals("Activo: 3 remotas + 1 presencial", onEdt(window.panel::getActiveCycleSummaryText)),
                    () -> assertEquals("Ciclo activo: 3 semanas remotas + 1 semana presencial, empezando por la semana "
                            + "del 13 – 19 dic 2026", onEdt(window.panel::getActiveCycleText)));

            onEdt(() -> {
                textField(window.panel.getRemoteWeeksSpinner()).setText("x");
                window.panel.getGenerateButton().doClick(0);
            });
            assertAll(
                    () -> assertEquals("Semanas remotas: debe ser un número entero entre 1 y 52.",
                            onEdt(window.panel::getStatusText)),
                    () -> assertEquals(StatusSeverity.ERROR, onEdt(window.panel::getStatusSeverity)));
            window.chooseOnEdt(ApplicationLanguage.ENGLISH);
            assertAll(
                    () -> assertEquals("Remote weeks must be a whole number between 1 and 52.",
                            onEdt(window.panel::getStatusText)),
                    () -> assertEquals(StatusSeverity.ERROR, onEdt(window.panel::getStatusSeverity)));
        }

        @Test
        @DisplayName("A saved Spanish preference starts in Spanish and reports the restored cycle in Spanish")
        void startupInSpanish() throws IOException {
            writeConfig("schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=2\nonSiteWeeks=2\n"
                    + "referenceWeekStart=2026-12-13\ntheme=LIGHT\nlanguage=SPANISH\n");
            ConfigLoadResult loaded = store().load();
            assertEquals(ApplicationLanguage.SPANISH, loaded.startupLanguage());
            Window window = new Window(ioExecutor(), Messages.of(loaded.startupLanguage()));
            assertAll(
                    () -> assertEquals("Se restauró el ciclo guardado.", onEdt(window.panel::getStatusText)),
                    () -> assertEquals("Generar", onEdt(window.panel.getGenerateButton()::getText)),
                    () -> assertTrue(onEdt(() -> window.menuBar.getLanguageItem(ApplicationLanguage.SPANISH).isSelected())),
                    () -> assertEquals(ApplicationLanguage.SPANISH, onEdt(window.panel::getExpectedSavedLanguage)));
        }

        @Test
        @DisplayName("A configuration warning is shown in the language of the window, and again after a switch")
        void loadWarningFollowsLanguage() throws IOException {
            writeConfig("schemaVersion=4\nlanguage=SPANISH\n");
            ConfigLoadResult loaded = store().load();
            // The language save runs when the test says so, after the warning has been read.
            ManualExecutor files = new ManualExecutor();
            Window window = new Window(files, Messages.of(loaded.startupLanguage()));
            files.runAll();
            String english = ENGLISH.render(loaded.warning().orElseThrow());
            assertEquals(english, onEdt(window.panel::getStatusText), "an unreliable file opens in English");
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            assertAll(
                    () -> assertEquals(SPANISH.render(loaded.warning().orElseThrow()), onEdt(window.panel::getStatusText)),
                    () -> assertEquals(StatusSeverity.ERROR, onEdt(window.panel::getStatusSeverity)));
            // The file cannot be kept as it is, so the language is not saved, and the window says so.
            files.runAll();
            window.waitForSaves();
            assertAll(
                    () -> assertTrue(onEdt(window.panel::getStatusText).startsWith(
                            "Se aplicó el idioma, pero no se pudo guardar tu preferencia de idioma ("),
                            () -> onEdt(window.panel::getStatusText)),
                    () -> assertEquals("schemaVersion=4\nlanguage=SPANISH\n", readConfig()));
        }

        @Test
        @DisplayName("A failed language save is reported in the language shown; choosing it again retries")
        void failedSaveAndRetry() throws IOException {
            Window window = window();
            String content = readConfig();
            // A folder where the file should be: the file can be neither read nor replaced.
            Files.delete(configFile());
            Files.createDirectories(configFile().resolve("blocked"));
            window.clickLanguage(ApplicationLanguage.SPANISH);
            window.waitForSaves();
            assertAll(
                    () -> assertTrue(onEdt(window.panel::getStatusText).startsWith(
                            "Se aplicó el idioma, pero no se pudo guardar tu preferencia de idioma ("),
                            () -> onEdt(window.panel::getStatusText)),
                    () -> assertEquals(StatusSeverity.ERROR, onEdt(window.panel::getStatusSeverity)),
                    () -> assertNull(onEdt(window.panel::getExpectedSavedLanguage)),
                    () -> assertEquals(ApplicationLanguage.SPANISH, window.shown.getLanguage(),
                            "the language stays for the session"));

            Files.delete(configFile().resolve("blocked"));
            Files.delete(configFile());
            writeConfig(content);
            window.clickLanguage(ApplicationLanguage.SPANISH);
            window.waitForSaves();
            assertAll(
                    () -> assertEquals("Se guardó tu preferencia de idioma.", onEdt(window.panel::getStatusText)),
                    () -> assertEquals(StatusSeverity.INFO, onEdt(window.panel::getStatusSeverity)),
                    () -> assertTrue(readConfig().endsWith("language=SPANISH\n")),
                    () -> assertEquals(ApplicationLanguage.SPANISH, onEdt(window.panel::getExpectedSavedLanguage)));
        }
    }

    // ---- Saves ------------------------------------------------------------------------------

    @Nested
    @DisplayName("Saves")
    class Saves {

        @Test
        @DisplayName("Rapid switches are saved in order: the file holds the last choice")
        void rapidSwitches() throws IOException {
            ManualExecutor files = new ManualExecutor();
            Window window = new Window(files, ENGLISH);
            files.runAll();
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            window.chooseOnEdt(ApplicationLanguage.ENGLISH);
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            assertEquals(3, files.pendingCount());
            assertTrue(readConfig().endsWith("language=ENGLISH\n"), "nothing is written on the EDT");
            files.runAll();
            window.waitForSaves();
            assertAll(
                    () -> assertTrue(readConfig().endsWith("language=SPANISH\n")),
                    () -> assertEquals(ApplicationLanguage.SPANISH, onEdt(window.panel::getExpectedSavedLanguage)),
                    () -> assertEquals(ApplicationLanguage.SPANISH, window.shown.getLanguage()));
        }

        @Test
        @DisplayName("Generate and Reset keep the saved language and the theme")
        void cycleSavesKeepLanguage() throws IOException {
            Window window = window();
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            window.waitForSaves();
            generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2));
            assertTrue(readConfig().endsWith("theme=LIGHT\nlanguage=SPANISH\n"), this::toString);
            onEdt(() -> window.panel.getResetButton().doClick(0));
            window.waitForSaves();
            assertAll(
                    () -> assertTrue(readConfig().endsWith("referenceWeekStart=\ntheme=LIGHT\nlanguage=SPANISH\n")),
                    () -> assertEquals(ApplicationLanguage.SPANISH, onEdt(window.panel::getExpectedSavedLanguage)),
                    () -> assertEquals("Generar", onEdt(window.panel.getGenerateButton()::getText)));
        }

        @Test
        @DisplayName("After a failed language save, a successful Generate does not pass it for saved")
        void cycleSaveDoesNotHideFailedLanguageSave() throws IOException {
            Window window = window();
            String content = readConfig();
            Files.delete(configFile());
            Files.createDirectories(configFile().resolve("blocked"));
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            window.waitForSaves();
            Files.delete(configFile().resolve("blocked"));
            Files.delete(configFile());
            writeConfig(content);

            generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            assertAll(
                    () -> assertTrue(readConfig().endsWith("language=ENGLISH\n"), "the file still holds English"),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, onEdt(window.panel::getExpectedSavedLanguage)));
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            window.waitForSaves();
            assertTrue(readConfig().endsWith("language=SPANISH\n"), "choosing Spanish again saves it");
        }
    }

    // ---- Repairing an invalid language ------------------------------------------------------

    @Nested
    @DisplayName("Saved language state")
    class SavedLanguageState {

        private static final String WEEKLY_V2 =
                "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=2026-12-13\n";

        @ParameterizedTest(name = "language=\"{0}\", {1}")
        @CsvSource({"FRENCH, GENERATE", "FRENCH, RESET", "'', GENERATE", "'', RESET"})
        @DisplayName("An empty or unknown language survives Generate and Reset, and choosing English repairs it")
        void choosingEnglishRepairsInvalidLanguage(String value, String cycleSave) throws IOException {
            String content = WEEKLY_V2 + "theme=DARK\nlanguage=" + value + "\nnote=kept\n";
            writeConfig(content);
            Window window = window();
            assertAll(
                    () -> assertEquals(content, readConfig(), "startup does not rewrite the file"),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, window.shown.getLanguage()),
                    () -> assertNull(onEdt(window.panel::getExpectedSavedLanguage)));

            if (cycleSave.equals("GENERATE")) {
                generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2));
            } else {
                onEdt(() -> window.panel.getResetButton().doClick(0));
                window.waitForSaves();
                assertNull(onEdt(window.panel::getActiveSchedule));
            }
            Properties afterCycleSave = readProperties();
            WorkSchedule active = onEdt(window.panel::getActiveSchedule);
            Localizable status = onEdt(window.panel::getStatusMessage);
            assertAll(
                    () -> assertEquals(value, afterCycleSave.getProperty("language"), "the cycle save keeps the entry"),
                    () -> assertNull(onEdt(window.panel::getExpectedSavedLanguage), "English is not the saved language"));

            window.clickLanguage(ApplicationLanguage.ENGLISH);
            window.waitForSaves();
            Properties repaired = readProperties();
            Properties expected = new Properties();
            expected.putAll(afterCycleSave);
            expected.setProperty("language", "ENGLISH");
            assertAll(
                    () -> assertEquals(expected, repaired, "only the language changes: cycle, theme, schema and note stay"),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, onEdt(window.panel::getExpectedSavedLanguage)),
                    () -> assertEquals(0, window.presentations, "the texts shown are not shown again"),
                    () -> assertEquals(active, onEdt(window.panel::getActiveSchedule), "no cycle is applied"),
                    () -> assertSame(status, onEdt(window.panel::getStatusMessage)));

            // Once saved, choosing English again writes nothing.
            Files.delete(configFile());
            window.clickLanguage(ApplicationLanguage.ENGLISH);
            window.waitForSaves();
            assertAll(
                    () -> assertFalse(Files.exists(configFile()), "nothing was written"),
                    () -> assertEquals(0, window.presentations));
        }

        @Test
        @DisplayName("A file without a language holds English: Generate and Reset add none, and choosing English writes nothing")
        void missingLanguageIsSavedEnglish() throws IOException {
            String content = "schemaVersion=1\nremoteWeeks=2\nonSiteWeeks=2\nreferenceWeekStart=2026-12-13\ntheme=DARK\n";
            writeConfig(content);
            Window window = window();
            assertAll(
                    () -> assertEquals(content, readConfig(), "startup does not rewrite the file"),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, onEdt(window.panel::getExpectedSavedLanguage)));
            generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            assertFalse(readConfig().contains("language"), "Generate adds no language");
            onEdt(() -> window.panel.getResetButton().doClick(0));
            window.waitForSaves();
            String afterReset = readConfig();
            assertAll(
                    () -> assertFalse(afterReset.contains("language"), "Reset adds no language"),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, onEdt(window.panel::getExpectedSavedLanguage)));
            window.clickLanguage(ApplicationLanguage.ENGLISH);
            window.waitForSaves();
            assertAll(
                    () -> assertEquals(afterReset, readConfig(), "nothing was written"),
                    () -> assertEquals(0, window.presentations));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("A valid saved language stays known after Generate and Reset: choosing it again writes nothing")
        void validLanguageStaysKnown(ApplicationLanguage language) throws IOException {
            writeConfig(WEEKLY_V2 + "theme=DARK\nlanguage=" + language.name() + "\n");
            Window window = new Window(ioExecutor(), Messages.of(language));
            window.waitForSaves();
            generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2));
            onEdt(() -> window.panel.getResetButton().doClick(0));
            window.waitForSaves();
            assertAll(
                    () -> assertTrue(readConfig().endsWith("theme=DARK\nlanguage=" + language.name() + "\n")),
                    () -> assertEquals(language, onEdt(window.panel::getExpectedSavedLanguage)));
            Files.delete(configFile());
            window.clickLanguage(language);
            window.waitForSaves();
            assertFalse(Files.exists(configFile()), "nothing was written");
        }

        @Test
        @DisplayName("A failed English save over an invalid entry is retried after a successful Generate")
        void failedSaveIsRetriedAfterCycleSave() throws IOException {
            String content = WEEKLY_V2 + "theme=DARK\nlanguage=FRENCH\n";
            writeConfig(content);
            Window window = window();
            block();
            window.clickLanguage(ApplicationLanguage.ENGLISH);
            window.waitForSaves();
            assertEquals(StatusSeverity.ERROR, onEdt(window.panel::getStatusSeverity), "the failure is reported");
            unblock(content);

            generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2));
            assertAll(
                    () -> assertTrue(readConfig().endsWith("language=FRENCH\n"), "the file still holds the invalid entry"),
                    () -> assertNull(onEdt(window.panel::getExpectedSavedLanguage),
                            "the cycle save does not pass English for saved"));

            window.clickLanguage(ApplicationLanguage.ENGLISH);
            window.waitForSaves();
            assertAll(
                    () -> assertTrue(readConfig().endsWith("language=ENGLISH\n"), "choosing English again saves it"),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, onEdt(window.panel::getExpectedSavedLanguage)),
                    () -> assertEquals(StatusSeverity.INFO, onEdt(window.panel::getStatusSeverity)),
                    () -> assertEquals(0, window.presentations));
        }

        @Test
        @DisplayName("A cycle save completing between queued language choices keeps the newest one")
        void queuedCycleSaveKeepsNewestChoice() throws IOException {
            String content = WEEKLY_V2 + "theme=DARK\nlanguage=FRENCH\n";
            writeConfig(content);
            ManualExecutor files = new ManualExecutor();
            Window window = new Window(files, ENGLISH);
            files.runAll();
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            clickGenerate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2));
            window.chooseOnEdt(ApplicationLanguage.ENGLISH);
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            window.chooseOnEdt(ApplicationLanguage.ENGLISH);
            assertEquals(5, files.pendingCount());

            // The first Spanish save fails; it is superseded, so it is not reported.
            block();
            files.runNext();
            unblock(content);
            onEdt(() -> {
            });
            files.runAll();
            window.waitForSaves();
            assertAll(
                    () -> assertTrue(readConfig().endsWith("language=ENGLISH\n")),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, onEdt(window.panel::getExpectedSavedLanguage)),
                    () -> assertEquals(ApplicationLanguage.ENGLISH, window.shown.getLanguage()),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(window.panel::getActiveSchedule)),
                    () -> assertEquals(StatusSeverity.INFO, onEdt(window.panel::getStatusSeverity),
                            "the superseded failure is not reported"));
        }

        /** A folder where the file should be: it can be neither read nor replaced. */
        private void block() throws IOException {
            Files.delete(configFile());
            Files.createDirectories(configFile().resolve("blocked"));
        }

        private void unblock(String content) throws IOException {
            Files.delete(configFile().resolve("blocked"));
            Files.delete(configFile());
            writeConfig(content);
        }

        private Properties readProperties() throws IOException {
            Properties properties = new Properties();
            try (var reader = Files.newBufferedReader(configFile(), StandardCharsets.ISO_8859_1)) {
                properties.load(reader);
            }
            return properties;
        }
    }

    // ---- Themes -----------------------------------------------------------------------------

    @Nested
    @DisplayName("Themes")
    class Themes {

        @Test
        @DisplayName("Every theme and language combination keeps the texts of the language and the state")
        void themeAndLanguageCombinations() {
            Window window = window();
            generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            PanelState before = PanelState.of(window.panel);
            for (ApplicationTheme theme : List.of(ApplicationTheme.DARK, ApplicationTheme.LIGHT)) {
                for (ApplicationLanguage language : List.of(ApplicationLanguage.SPANISH, ApplicationLanguage.ENGLISH)) {
                    window.chooseOnEdt(language);
                    FlatLafExtension.changeTheme(theme, window.panel, window.panel::refreshTheme);
                    Messages messages = Messages.of(language);
                    onEdt(() -> assertAll(theme + " " + language,
                            () -> assertEquals(messages.text("settings.generate"), window.panel.getGenerateButton().getText()),
                            () -> assertEquals(messages.text("mode.REMOTE"), window.panel.getLegendEntries().getFirst().getText()),
                            () -> assertEquals(messages.text("menu.file"), window.menuBar.getFileMenu().getText())));
                    assertEquals(before, PanelState.of(window.panel));
                }
            }
        }

        @Test
        @DisplayName("Standard Swing texts follow the language, after a theme change too")
        void standardTextsFollowLanguage() {
            onEdt(() -> {
                MainFrame.useLocale(SPANISH.getLocale());
                assertAll(
                        () -> assertEquals("Cancelar", UIManager.getString("OptionPane.cancelButtonText")),
                        () -> assertEquals("Guardar", UIManager.getString("FileChooser.saveButtonText", SPANISH.getLocale())),
                        () -> assertEquals(SPANISH.getLocale(), new javax.swing.JPanel().getLocale()));
            });
            FlatLafExtension.changeTheme(ApplicationTheme.DARK, new javax.swing.JPanel(), () -> MainFrame.useLocale(
                    SPANISH.getLocale()));
            onEdt(() -> {
                assertEquals("Cancelar", UIManager.getString("OptionPane.cancelButtonText"), "after a theme change");
                MainFrame.useLocale(ENGLISH.getLocale());
                assertEquals("Cancel", UIManager.getString("OptionPane.cancelButtonText"));
                assertEquals("Save", UIManager.getString("FileChooser.saveButtonText", ENGLISH.getLocale()));
            });
        }
    }

    // ---- Exports ----------------------------------------------------------------------------

    @Nested
    @DisplayName("Exports")
    class Exports {

        @Test
        @DisplayName("A PDF export keeps the language it began in; its outcome is shown in the language shown")
        void pdfSnapshot() throws IOException {
            Window window = window();
            generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            Path file = temporaryDirectory.resolve("december.pdf");
            window.pdfDialogs.choose(file);
            onEdt(() -> window.pdfAction.start());
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            onEdt(() -> window.panel.getNextMonthButton().doClick(0));
            window.exportExecutor.runAll();
            waitOnEdtUntil(() -> !window.pdfAction.isBusy(), "the export finishes");
            try (PDDocument document = Loader.loadPDF(file.toFile())) {
                assertEquals("Hybrid Work Calendar - December 2026", document.getDocumentInformation().getTitle());
            }
            assertEquals("Se exportó diciembre de 2026 a " + file + ".", onEdt(window.panel::getStatusText));
            window.chooseOnEdt(ApplicationLanguage.ENGLISH);
            assertEquals("Exported December 2026 to " + file + ".", onEdt(window.panel::getStatusText));
        }

        @Test
        @DisplayName("An iCalendar export keeps the language it began in, for its dialogs and its summaries")
        void iCalendarSnapshot() throws IOException {
            Window window = window();
            generate(window, new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1));
            window.chooseOnEdt(ApplicationLanguage.SPANISH);
            Path file = temporaryDirectory.resolve("december.ics");
            window.iCalendarDialogs.chooseOptions(new ICalendarExportAction.Options(ExportScope.MONTH,
                    WorkdayFilter.ON_SITE_AND_REMOTE));
            window.iCalendarDialogs.files().choose(file);
            onEdt(() -> window.iCalendarAction.start());
            assertEquals(ApplicationLanguage.SPANISH,
                    window.iCalendarDialogs.shownOptions().getFirst().snapshot().language());
            window.chooseOnEdt(ApplicationLanguage.ENGLISH);
            window.exportExecutor.runAll();
            waitOnEdtUntil(() -> !window.iCalendarAction.isBusy(), "the export finishes");
            String content = Files.readString(file, StandardCharsets.UTF_8);
            assertAll(
                    () -> assertTrue(content.contains("SUMMARY:Trabajo presencial\r\n"), content),
                    () -> assertTrue(content.contains("SUMMARY:Trabajo remoto\r\n"), content),
                    () -> assertFalse(content.contains("Work\r\n"), content),
                    () -> assertEquals("Exported 14 workdays for December 2026 to " + file + ".",
                            onEdt(window.panel::getStatusText)));
        }
    }

    // ---- Helpers ----------------------------------------------------------------------------

    /**
     * Everything a language change must keep, read on the EDT. The status text is in the language
     * shown, so it is left out of the comparison; the message it renders must be the same one.
     */
    private record PanelState(WorkSchedule activeSchedule, LocalDate selectedWeek, LocalDate calendarSelection,
            LocalDate focusedWeek, LocalDate hoveredWeek, YearMonth cursor, CalendarView view, Object remoteValue,
            Object onSiteValue, String remoteText, String onSiteText, Object scheduleType, Object onSiteDay,
            boolean generateEnabled, boolean resetEnabled, boolean busy, StatusSeverity severity, Object status,
            String statusText) {

        static PanelState of(MainPanel panel) {
            return onEdt(() -> new PanelState(panel.getActiveSchedule(), panel.getSelectedWeekStart(),
                    panel.getCalendarPanel().getSelectedWeekStart(), panel.getCalendarPanel().getFocusedWeekStart(),
                    panel.getCalendarPanel().getHoveredWeekStart(), panel.getNavigationCursor(), panel.getView(),
                    panel.getRemoteWeeksSpinner().getValue(), panel.getOnSiteWeeksSpinner().getValue(),
                    textField(panel.getRemoteWeeksSpinner()).getText(), textField(panel.getOnSiteWeeksSpinner()).getText(),
                    panel.getScheduleTypeComboBox().getSelectedItem(), panel.getOnSiteDayComboBox().getSelectedItem(),
                    panel.getGenerateButton().isEnabled(), panel.getResetButton().isEnabled(), panel.isBusy(),
                    panel.getStatusSeverity(), panel.getStatusMessage(), panel.getStatusText()));
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof PanelState state && java.util.Objects.equals(activeSchedule, state.activeSchedule)
                    && java.util.Objects.equals(selectedWeek, state.selectedWeek)
                    && java.util.Objects.equals(calendarSelection, state.calendarSelection)
                    && java.util.Objects.equals(focusedWeek, state.focusedWeek)
                    && java.util.Objects.equals(hoveredWeek, state.hoveredWeek) && cursor.equals(state.cursor)
                    && view == state.view && remoteValue.equals(state.remoteValue) && onSiteValue.equals(state.onSiteValue)
                    && remoteText.equals(state.remoteText) && onSiteText.equals(state.onSiteText)
                    && java.util.Objects.equals(scheduleType, state.scheduleType)
                    && java.util.Objects.equals(onSiteDay, state.onSiteDay) && generateEnabled == state.generateEnabled
                    && resetEnabled == state.resetEnabled && busy == state.busy && severity == state.severity
                    && status == state.status;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(activeSchedule, selectedWeek, cursor, view);
        }
    }

    private static void generate(Window window, WorkSchedule schedule) {
        clickGenerate(window, schedule);
        window.waitForSaves();
        assertEquals(schedule, onEdt(window.panel::getActiveSchedule));
    }

    /** Sets up a weekly schedule and clicks Generate, without waiting for its save. */
    private static void clickGenerate(Window window, WorkSchedule schedule) {
        onEdt(() -> {
            MainPanel panel = window.panel;
            panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.WEEKLY);
            selectWeek(panel, schedule.getReferenceWeekStart());
            panel.getRemoteWeeksSpinner().setValue(schedule.getRemoteWeeks());
            panel.getOnSiteWeeksSpinner().setValue(schedule.getOnSiteWeeks());
            panel.getGenerateButton().doClick(0);
        });
    }

    private static void selectWeek(MainPanel panel, LocalDate weekStart) {
        CalendarPanel calendar = panel.getCalendarPanel();
        int row = calendar.getVisibleMonth().getWeekStarts().indexOf(weekStart);
        assertTrue(row >= 0, () -> weekStart + " is not visible");
        calendar.moveFocus(CalendarMonth.WEEK_COUNT);
        calendar.moveFocus(row - CalendarMonth.WEEK_COUNT + 1);
        calendar.selectFocusedWeek();
    }

    private static DayCell cellOf(MainPanel panel, LocalDate date) {
        return panel.getCalendarPanel().getCells().stream().filter(cell -> cell.getDate().equals(date)).findFirst()
                .orElseThrow(() -> new AssertionError(date + " is not visible"));
    }

    private static JFormattedTextField textField(JSpinner spinner) {
        return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
    }

    /** The text a combo box shows for a value, through its renderer. */
    private static <T> String rendered(JComboBox<T> comboBox, T value) {
        java.awt.Component component = comboBox.getRenderer().getListCellRendererComponent(new JList<>(), value, -1,
                false, false);
        return ((javax.swing.JLabel) component).getText();
    }

    private static JMenu assertInstanceOfMenu(Object component) {
        assertTrue(component instanceof JMenu, String.valueOf(component));
        return (JMenu) component;
    }

    private static List<AbstractButton> items(JMenu menu) {
        List<AbstractButton> items = new ArrayList<>();
        for (int index = 0; index < menu.getItemCount(); index++) {
            JMenuItem item = menu.getItem(index);
            if (item != null) {
                items.add(item);
            }
        }
        return items;
    }

    private static List<Integer> listenerCounts(Window window) {
        return onEdt(() -> {
            List<Integer> counts = new ArrayList<>();
            List<AbstractButton> buttons = new ArrayList<>();
            for (ApplicationLanguage language : ApplicationLanguage.values()) {
                buttons.add(window.menuBar.getLanguageItem(language));
            }
            for (ApplicationTheme theme : ApplicationTheme.values()) {
                buttons.add(window.menuBar.getThemeItem(theme));
            }
            buttons.addAll(List.of(window.menuBar.getExportItem(), window.menuBar.getAboutItem(),
                    window.panel.getGenerateButton(), window.panel.getResetButton(), window.panel.getTodayButton(),
                    window.panel.getMonthlyViewButton(), window.panel.getAnnualViewButton()));
            for (AbstractButton button : buttons) {
                counts.add(button.getActionListeners().length);
            }
            counts.add(window.panel.getScheduleTypeComboBox().getActionListeners().length);
            counts.add(window.panel.getOnSiteDayComboBox().getActionListeners().length);
            counts.add(window.pdfAction.getPropertyChangeListeners().length);
            return counts;
        });
    }

    private static void layOutTree(java.awt.Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof java.awt.Container nested) {
                layOutTree(nested);
            }
        }
    }
}
