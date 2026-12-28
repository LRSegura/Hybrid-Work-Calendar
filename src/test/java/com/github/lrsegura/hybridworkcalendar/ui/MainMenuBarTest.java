package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.startPanel;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.UIScale;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;
import com.github.lrsegura.hybridworkcalendar.info.ApplicationInfo;
import com.github.lrsegura.hybridworkcalendar.info.SystemInformation;
import com.github.lrsegura.hybridworkcalendar.ui.Appearance.ThemeChangeException;

/**
 * The menu bar: its File, View and Help menus, the View → Appearance selection, which always
 * shows the installed theme, the theme changes it starts on a running panel, and Help → About,
 * which is always available and changes nothing in the window.
 */
@ExtendWith(FlatLafExtension.class)
class MainMenuBarTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);

    @TempDir
    Path temporaryDirectory;

    private ExecutorService ioExecutor;
    private MainPanel panel;
    /** The menu bar and the panel together, as the window holds them. */
    private JPanel window;
    private MainMenuBar menuBar;
    private final List<ApplicationTheme> requested = new ArrayList<>();
    private final AtomicInteger refreshes = new AtomicInteger();
    private final AtomicInteger aboutRequests = new AtomicInteger();
    /** What Help → About does besides counting; MainFrame opens the About dialog. */
    private Runnable aboutHandler = () -> { };
    private Consumer<ApplicationTheme> installer = Appearance::install;
    private PdfExportAction exportAction;
    private ICalendarExportAction iCalendarExportAction;
    private final ExportGuard exportGuard = new ExportGuard();
    private final ScriptedICalendarDialogs iCalendarDialogs = new ScriptedICalendarDialogs();

    @BeforeEach
    void createMenuBar() {
        ioExecutor = Executors.newSingleThreadExecutor();
        panel = startPanel(CLOCK, new ApplicationConfigStore(temporaryDirectory.resolve("config.properties")), ioExecutor);
        waitOnEdtUntil(() -> !panel.isBusy(), "the configuration is loaded");
        // As MainFrame does, but without real dialogs and reporting failures to the test.
        exportAction = onEdt(() -> {
            PdfExportAction action = new PdfExportAction(panel::exportRequest, new ScriptedExportDialogs(),
                    (request, destination, replace) -> new ExportFiles.Publication(destination, Optional.empty()), ioExecutor,
                    exportGuard, message -> { }, message -> { });
            iCalendarExportAction = new ICalendarExportAction(panel::exportSnapshot, iCalendarDialogs,
                    (request, destination, replace) -> new ExportFiles.Publication(destination, Optional.empty()), ioExecutor,
                    exportGuard, message -> { }, message -> { });
            panel.setExportableListener(exportGuard::refresh);
            return action;
        });
        menuBar = onEdt(() -> new MainMenuBar(exportAction, iCalendarExportAction, () -> {
            aboutRequests.incrementAndGet();
            aboutHandler.run();
        }, theme -> {
            requested.add(theme);
            try {
                Appearance.changeTheme(theme, () -> {
                    SwingUtilities.updateComponentTreeUI(window);
                    refreshes.incrementAndGet();
                    panel.refreshTheme();
                }, installer);
            } catch (ThemeChangeException failure) {
                // MainFrame shows the failure in a dialog.
            }
        }));
        window = onEdt(() -> {
            JPanel holder = new JPanel(new BorderLayout());
            holder.add(menuBar, BorderLayout.NORTH);
            holder.add(panel, BorderLayout.CENTER);
            return holder;
        });
    }

    @AfterEach
    void stopExecutor() {
        ioExecutor.shutdownNow();
    }

    @Test
    @DisplayName("The menu bar holds only File → Export to PDF... and Export to iCalendar..., View → Appearance with Light and Dark, and Help → About")
    void structure() {
        onEdt(() -> {
            assertEquals(3, menuBar.getMenuCount(), "no empty Edit menu");
            JMenu file = menuBar.getMenu(0);
            assertEquals("File", file.getText());
            assertEquals(2, file.getMenuComponentCount());
            JMenuItem export = assertInstanceOf(JMenuItem.class, file.getMenuComponent(0));
            assertEquals("Export to PDF...", export.getText());
            assertSame(exportAction, export.getAction(), "one contextual action for both views");
            JMenuItem iCalendar = assertInstanceOf(JMenuItem.class, file.getMenuComponent(1));
            assertSame(menuBar.getICalendarExportItem(), iCalendar);
            assertEquals("Export to iCalendar...", iCalendar.getText());
            assertSame(iCalendarExportAction, iCalendar.getAction());
            JMenu view = menuBar.getMenu(1);
            assertEquals("View", view.getText());
            assertEquals(2, view.getMenuComponentCount());
            JMenu appearance = assertInstanceOf(JMenu.class, view.getMenuComponent(0));
            assertEquals("Appearance", appearance.getText());
            assertEquals(2, appearance.getMenuComponentCount());
            JRadioButtonMenuItem light = assertInstanceOf(JRadioButtonMenuItem.class, appearance.getMenuComponent(0));
            JRadioButtonMenuItem dark = assertInstanceOf(JRadioButtonMenuItem.class, appearance.getMenuComponent(1));
            assertEquals("Light", light.getText());
            assertEquals("Dark", dark.getText());
            JMenu help = menuBar.getMenu(2);
            assertSame(menuBar.getHelp(), help);
            assertEquals("Help", help.getText());
            assertEquals(1, help.getMenuComponentCount());
            JMenuItem about = assertInstanceOf(JMenuItem.class, help.getMenuComponent(0));
            assertSame(menuBar.getAboutItem(), about);
            assertEquals("About", about.getText());
        });
    }

    @Test
    @DisplayName("Every menu can be reached with the keyboard and is described for screen readers")
    void keyboardAndAccessibility() {
        onEdt(() -> assertAll(
                () -> assertEquals(KeyEvent.VK_F, menuBar.getFileMenu().getMnemonic()),
                () -> assertEquals(KeyEvent.VK_E, menuBar.getExportItem().getMnemonic()),
                () -> assertEquals(KeyStroke.getKeyStroke(KeyEvent.VK_E, InputEvent.CTRL_DOWN_MASK),
                        menuBar.getExportItem().getAccelerator()),
                () -> assertEquals(PdfExportAction.DESCRIPTION,
                        menuBar.getExportItem().getAccessibleContext().getAccessibleDescription()),
                () -> assertEquals(KeyEvent.VK_I, menuBar.getICalendarExportItem().getMnemonic()),
                () -> assertEquals(KeyStroke.getKeyStroke(KeyEvent.VK_I, InputEvent.CTRL_DOWN_MASK),
                        menuBar.getICalendarExportItem().getAccelerator()),
                () -> assertEquals("Save a month or year of the active cycle as an iCalendar file",
                        menuBar.getICalendarExportItem().getAccessibleContext().getAccessibleDescription()),
                () -> assertEquals(KeyEvent.VK_V, menuBar.getViewMenu().getMnemonic()),
                () -> assertEquals(KeyEvent.VK_A, menuBar.getAppearanceMenu().getMnemonic()),
                () -> assertEquals(KeyEvent.VK_L, menuBar.getThemeItem(ApplicationTheme.LIGHT).getMnemonic()),
                () -> assertEquals(KeyEvent.VK_D, menuBar.getThemeItem(ApplicationTheme.DARK).getMnemonic()),
                () -> assertEquals("Use the Dark theme",
                        menuBar.getThemeItem(ApplicationTheme.DARK).getAccessibleContext().getAccessibleDescription()),
                // The panel's own mnemonics (Alt+R, Alt+O, Alt+G) stay free.
                () -> assertFalse(List.of(KeyEvent.VK_R, KeyEvent.VK_O, KeyEvent.VK_G)
                        .contains(menuBar.getViewMenu().getMnemonic())),
                () -> assertFalse(List.of(KeyEvent.VK_R, KeyEvent.VK_O, KeyEvent.VK_G, KeyEvent.VK_M, KeyEvent.VK_N)
                        .contains(menuBar.getFileMenu().getMnemonic())),
                () -> assertEquals(KeyEvent.VK_H, menuBar.getHelp().getMnemonic()),
                () -> assertEquals(KeyEvent.VK_A, menuBar.getAboutItem().getMnemonic()),
                () -> assertNull(menuBar.getAboutItem().getAccelerator(), "no global shortcut"),
                () -> assertEquals("Show the version, author and licenses of Hybrid Work Calendar",
                        menuBar.getAboutItem().getAccessibleContext().getAccessibleDescription()),
                () -> assertFalse(List.of(KeyEvent.VK_S, KeyEvent.VK_D, KeyEvent.VK_R, KeyEvent.VK_O, KeyEvent.VK_G,
                        KeyEvent.VK_M, KeyEvent.VK_N, KeyEvent.VK_F, KeyEvent.VK_V)
                        .contains(menuBar.getHelp().getMnemonic()), "Alt+H is free")));
    }

    @Test
    @DisplayName("Ctrl+E and Ctrl+I reach the menu: no component of the window binds them itself")
    void exportShortcutsAreFree() {
        List<KeyStroke> shortcuts = List.of(KeyStroke.getKeyStroke(KeyEvent.VK_E, InputEvent.CTRL_DOWN_MASK),
                KeyStroke.getKeyStroke(KeyEvent.VK_I, InputEvent.CTRL_DOWN_MASK));
        List<String> bound = onEdt(() -> {
            List<String> found = new ArrayList<>();
            collectBindings(panel, shortcuts, found);
            return found;
        });
        assertEquals(List.of(), bound);
    }

    /** Components whose focused or ancestor key bindings hold one of the shortcuts. */
    private static void collectBindings(java.awt.Component component, List<KeyStroke> shortcuts, List<String> found) {
        if (component instanceof javax.swing.JComponent swing) {
            for (int condition : new int[] {javax.swing.JComponent.WHEN_FOCUSED,
                    javax.swing.JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT}) {
                javax.swing.InputMap map = swing.getInputMap(condition);
                for (KeyStroke shortcut : shortcuts) {
                    if (map != null && map.get(shortcut) != null) {
                        found.add(swing.getClass().getSimpleName() + " binds " + shortcut);
                    }
                }
            }
        }
        if (component instanceof java.awt.Container container) {
            for (java.awt.Component child : container.getComponents()) {
                collectBindings(child, shortcuts, found);
            }
        }
    }

    @Test
    @DisplayName("At startup the Light item is selected, and only it")
    void lightSelectedAtStartup() {
        assertSelection(ApplicationTheme.LIGHT);
    }

    @Test
    @DisplayName("Choosing Dark installs it, refreshes the content once and selects Dark only")
    void choosingDark() {
        choose(ApplicationTheme.DARK);
        assertAll(
                () -> assertEquals(Optional.of(ApplicationTheme.DARK), onEdt(Appearance::activeTheme)),
                () -> assertEquals(1, refreshes.get()),
                () -> assertSelection(ApplicationTheme.DARK),
                // The menu bar takes the new theme like the rest of the window.
                () -> assertEquals(UIManager.getColor("MenuBar.background"), onEdt(menuBar::getBackground)));
        choose(ApplicationTheme.LIGHT);
        assertAll(
                () -> assertEquals(Optional.of(ApplicationTheme.LIGHT), onEdt(Appearance::activeTheme)),
                () -> assertSelection(ApplicationTheme.LIGHT));
    }

    @Test
    @DisplayName("Choosing the active theme again changes and refreshes nothing")
    void choosingActiveTheme() {
        choose(ApplicationTheme.LIGHT);
        assertAll(
                () -> assertEquals(List.of(ApplicationTheme.LIGHT), requested),
                () -> assertEquals(0, refreshes.get()),
                () -> assertSelection(ApplicationTheme.LIGHT));
    }

    @Test
    @DisplayName("Switching many times in a row stays consistent")
    void repeatedSwitching() {
        for (int round = 0; round < 6; round++) {
            ApplicationTheme theme = round % 2 == 0 ? ApplicationTheme.DARK : ApplicationTheme.LIGHT;
            choose(theme);
            assertEquals(Optional.of(theme), onEdt(Appearance::activeTheme));
            assertSelection(theme);
        }
        assertEquals(6, refreshes.get());
    }

    @Test
    @DisplayName("A failed change selects the previous theme again and keeps the calendar state")
    void failedChangeRestoresSelection() {
        selectWeek(WEEK_OF_DECEMBER_13);
        onEdt(() -> panel.getRemoteWeeksSpinner().setValue(5));
        LocalDate selected = onEdt(panel::getSelectedWeekStart);
        CalendarMonth month = onEdt(panel::getVisibleMonth);
        String status = onEdt(panel::getStatusText);
        installer = theme -> {
            Appearance.install(theme);
            if (theme == ApplicationTheme.DARK) {
                throw new IllegalStateException("Simulated failure");
            }
        };

        choose(ApplicationTheme.DARK);
        assertAll(
                () -> assertInstanceOf(FlatLightLaf.class, onEdt(UIManager::getLookAndFeel)),
                () -> assertSelection(ApplicationTheme.LIGHT),
                () -> assertEquals(selected, onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(month, onEdt(panel::getVisibleMonth)),
                () -> assertEquals(5, onEdt(() -> panel.getRemoteWeeksSpinner().getValue())),
                () -> assertEquals(status, onEdt(panel::getStatusText)),
                () -> assertNull(onEdt(panel::getActiveSchedule), "nothing was applied"));
    }

    @Test
    @DisplayName("Without an application theme installed, no item is selected")
    void noThemeNoSelection() {
        onEdt(() -> menuBar.showActiveTheme(Optional.empty()));
        assertAll(
                () -> assertFalse(onEdt(() -> menuBar.getThemeItem(ApplicationTheme.LIGHT).isSelected())),
                () -> assertFalse(onEdt(() -> menuBar.getThemeItem(ApplicationTheme.DARK).isSelected())));
    }

    @Test
    @DisplayName("The window minimum grows by the menu bar height, so the content keeps its minimum room")
    void minimumSizeMakesRoomForMenuBar() {
        Dimension minimum = onEdt(() -> MainFrame.minimumSize(menuBar));
        int menuBarHeight = onEdt(() -> menuBar.getPreferredSize().height);
        assertAll(
                () -> assertTrue(menuBarHeight > 0),
                () -> assertEquals(UIScale.scale(800), minimum.width),
                () -> assertEquals(UIScale.scale(600) + menuBarHeight, minimum.height),
                () -> assertEquals(UIScale.scale(new Dimension(1100, 800)), MainFrame.initialSize()));
    }

    @Test
    @DisplayName("Generate and Reset still work from either theme and do not change it")
    void actionsInDarkTheme() {
        choose(ApplicationTheme.DARK);
        selectWeek(WEEK_OF_DECEMBER_13);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        waitOnEdtUntil(() -> !panel.isBusy(), "the cycle is saved");
        assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 3, 1), onEdt(panel::getActiveSchedule));
        onEdt(() -> panel.getResetButton().doClick(0));
        waitOnEdtUntil(() -> !panel.isBusy(), "the reset is saved");
        assertAll(
                () -> assertNull(onEdt(panel::getActiveSchedule)),
                () -> assertEquals(Optional.of(ApplicationTheme.DARK), onEdt(Appearance::activeTheme)),
                () -> assertSelection(ApplicationTheme.DARK));
    }

    @Test
    @DisplayName("Export to PDF is enabled only with an active cycle, in either theme")
    void exportItemFollowsActiveCycle() {
        assertFalse(onEdt(() -> menuBar.getExportItem().isEnabled()), "no cycle at first startup");
        selectWeek(WEEK_OF_DECEMBER_13);
        assertFalse(onEdt(() -> menuBar.getExportItem().isEnabled()), "a selected week alone is not applied");
        onEdt(() -> panel.getGenerateButton().doClick(0));
        waitOnEdtUntil(() -> !panel.isBusy(), "the cycle is saved");
        assertTrue(onEdt(() -> menuBar.getExportItem().isEnabled()), "enabled once Generate succeeded");
        choose(ApplicationTheme.DARK);
        assertTrue(onEdt(() -> menuBar.getExportItem().isEnabled()), "a theme change keeps it");
        onEdt(() -> panel.getResetButton().doClick(0));
        waitOnEdtUntil(() -> !panel.isBusy(), "the reset is saved");
        assertFalse(onEdt(() -> menuBar.getExportItem().isEnabled()), "disabled once Reset succeeded");
    }

    @Test
    @DisplayName("About is available without a cycle, in both views and during an export, and runs once per click")
    void aboutAlwaysAvailable() {
        assertTrue(onEdt(() -> menuBar.getAboutItem().isEnabled()), "no cycle at first startup");
        onEdt(() -> menuBar.getAboutItem().doClick(0));
        assertEquals(1, aboutRequests.get());
        onEdt(() -> panel.getAnnualViewButton().doClick(0));
        assertTrue(onEdt(() -> menuBar.getAboutItem().isEnabled()), "in the annual view");
        onEdt(() -> menuBar.getAboutItem().doClick(0));
        assertEquals(2, aboutRequests.get());
        // An export waiting for its dialog leaves the export item disabled, never About.
        ScriptedExportDialogs blockingDialogs = new ScriptedExportDialogs();
        onEdt(() -> panel.getMonthlyViewButton().doClick(0));
        selectWeek(WEEK_OF_DECEMBER_13);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        waitOnEdtUntil(() -> !panel.isBusy(), "the cycle is saved");
        ManualExecutor exportExecutor = new ManualExecutor();
        PdfExportAction busyExport = onEdt(() -> new PdfExportAction(panel::exportRequest, blockingDialogs,
                (request, destination, replace) -> new ExportFiles.Publication(destination, Optional.empty()),
                exportExecutor, message -> { }, message -> { }));
        blockingDialogs.choose(temporaryDirectory.resolve("december.pdf"));
        onEdt(busyExport::start);
        assertAll(
                () -> assertTrue(onEdt(busyExport::isBusy)),
                () -> assertTrue(onEdt(() -> menuBar.getAboutItem().isEnabled()), "during an export"));
        onEdt(() -> menuBar.getAboutItem().doClick(0));
        assertEquals(3, aboutRequests.get());
        exportExecutor.runNext();
        waitOnEdtUntil(() -> !busyExport.isBusy(), "the export finishes");
    }

    @Test
    @DisplayName("While an iCalendar export is under way, both export items are disabled; About and the themes are not")
    void iCalendarExportKeepsAboutAndThemes() {
        selectWeek(WEEK_OF_DECEMBER_13);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        waitOnEdtUntil(() -> !panel.isBusy(), "the cycle is saved");
        assertAll(
                () -> assertTrue(onEdt(() -> menuBar.getExportItem().isEnabled())),
                () -> assertTrue(onEdt(() -> menuBar.getICalendarExportItem().isEnabled())));
        List<Boolean> meanwhile = new ArrayList<>();
        iCalendarDialogs.cancelOptions().whileChoosingOptions(() -> {
            meanwhile.add(menuBar.getExportItem().isEnabled());
            meanwhile.add(menuBar.getICalendarExportItem().isEnabled());
            meanwhile.add(menuBar.getAboutItem().isEnabled());
            meanwhile.add(menuBar.getThemeItem(ApplicationTheme.DARK).isEnabled());
            menuBar.getAboutItem().doClick(0);
        });
        onEdt(() -> menuBar.getICalendarExportItem().doClick(0));
        assertAll(
                () -> assertEquals(List.of(false, false, true, true), meanwhile),
                () -> assertEquals(1, aboutRequests.get(), "About works during the export"),
                () -> assertEquals(1, iCalendarDialogs.shownOptions().size()),
                () -> assertTrue(onEdt(() -> menuBar.getExportItem().isEnabled()), "available again after cancelling"),
                () -> assertTrue(onEdt(() -> menuBar.getICalendarExportItem().isEnabled())));
    }

    @Test
    @DisplayName("Using About changes nothing: configuration file, cycle, view, period, selection, pending values, theme")
    void aboutChangesNothing() throws IOException {
        selectWeek(WEEK_OF_DECEMBER_13);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        waitOnEdtUntil(() -> !panel.isBusy(), "the cycle is saved");
        onEdt(() -> panel.getAnnualViewButton().doClick(0));
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        onEdt(() -> panel.getRemoteWeeksSpinner().setValue(5));
        Path configFile = temporaryDirectory.resolve("config.properties");
        byte[] configBefore = Files.readAllBytes(configFile);
        FileTime modifiedBefore = Files.getLastModifiedTime(configFile);
        List<Object> before = state();
        List<URI> opened = new ArrayList<>();
        List<String> copied = new ArrayList<>();
        AtomicInteger closed = new AtomicInteger();
        aboutHandler = () -> {
            // As AboutDialog does, with the browser and clipboard replaced and no window.
            AboutPanel about = new AboutPanel(ApplicationInfo.load(), SystemInformation.current(), List.of(),
                    opened::add, Runnable::run, copied::add, closed::incrementAndGet);
            about.getSystemSection().getHeader().doClick(0);
            about.getLicensesSection().getHeader().doClick(0);
            about.getCopyButton().doClick(0);
            about.getGitHubButton().doClick(0);
            about.getIssueButton().doClick(0);
            about.getCloseButton().doClick(0);
        };
        onEdt(() -> menuBar.getAboutItem().doClick(0));
        onEdt(() -> { });
        assertAll(
                () -> assertEquals(2, opened.size()),
                () -> assertEquals(1, copied.size()),
                () -> assertEquals(1, closed.get()),
                () -> assertFalse(onEdt(panel::isBusy), "nothing was queued"),
                () -> assertArrayEquals(configBefore, Files.readAllBytes(configFile)),
                () -> assertEquals(modifiedBefore, Files.getLastModifiedTime(configFile)),
                () -> assertEquals(before, state()));
    }

    // ---- Helpers ---------------------------------------------------------------------------

    /** What a user sees and has entered in the window. */
    private List<Object> state() {
        return onEdt(() -> List.of(String.valueOf(panel.getActiveSchedule()), panel.getView(),
                panel.getNavigationCursor(), String.valueOf(panel.getSelectedWeekStart()),
                panel.getRemoteWeeksSpinner().getValue(), panel.getOnSiteWeeksSpinner().getValue(),
                String.valueOf(panel.getScheduleTypeComboBox().getSelectedItem()),
                String.valueOf(panel.getOnSiteDayComboBox().getSelectedItem()), panel.getStatusText(),
                Appearance.activeTheme(), UIManager.getLookAndFeel().getClass()));
    }

    private void choose(ApplicationTheme theme) {
        onEdt(() -> menuBar.getThemeItem(theme).doClick(0));
    }

    private void assertSelection(ApplicationTheme expected) {
        onEdt(() -> {
            for (ApplicationTheme theme : ApplicationTheme.values()) {
                JComponent item = menuBar.getThemeItem(theme);
                assertEquals(theme == expected, ((JRadioButtonMenuItem) item).isSelected(), theme.toString());
            }
        });
    }

    private void selectWeek(LocalDate weekStart) {
        onEdt(() -> {
            CalendarPanel calendar = panel.getCalendarPanel();
            int row = calendar.getVisibleMonth().getWeekStarts().indexOf(weekStart);
            calendar.moveFocus(CalendarMonth.WEEK_COUNT);
            calendar.moveFocus(row - CalendarMonth.WEEK_COUNT + 1);
            calendar.selectFocusedWeek();
        });
    }
}
