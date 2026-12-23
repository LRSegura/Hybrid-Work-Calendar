package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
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
import java.nio.file.Path;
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
import com.github.lrsegura.hybridworkcalendar.ui.Appearance.ThemeChangeException;

/**
 * The View → Appearance menu: its structure, its selection, which always shows the installed
 * theme, and the theme changes it starts on a running panel.
 */
@ExtendWith(FlatLafExtension.class)
class MainMenuBarTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T12:00:00Z"), ZoneOffset.UTC);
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
    private Consumer<ApplicationTheme> installer = Appearance::install;
    private PdfExportAction exportAction;

    @BeforeEach
    void createMenuBar() {
        ioExecutor = Executors.newSingleThreadExecutor();
        panel = startPanel(CLOCK, new ApplicationConfigStore(temporaryDirectory.resolve("config.properties")), ioExecutor);
        waitOnEdtUntil(() -> !panel.isBusy(), "the configuration is loaded");
        // As MainFrame does, but without real dialogs and reporting failures to the test.
        exportAction = onEdt(() -> {
            PdfExportAction action = new PdfExportAction(panel::exportRequest, new ScriptedExportDialogs(),
                    (request, destination, replace) -> new ExportFiles.Publication(destination, Optional.empty()), ioExecutor, message -> { }, message -> { });
            panel.setActiveScheduleListener(action::refreshEnabled);
            return action;
        });
        menuBar = onEdt(() -> new MainMenuBar(exportAction, theme -> {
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
    @DisplayName("The menu bar holds only File → Export to PDF... and View → Appearance with Light and Dark")
    void structure() {
        onEdt(() -> {
            assertEquals(2, menuBar.getMenuCount(), "no empty Edit or Help menus");
            JMenu file = menuBar.getMenu(0);
            assertEquals("File", file.getText());
            assertEquals(1, file.getMenuComponentCount());
            JMenuItem export = assertInstanceOf(JMenuItem.class, file.getMenuComponent(0));
            assertEquals("Export to PDF...", export.getText());
            assertSame(exportAction, export.getAction(), "one contextual action for both views");
            JMenu view = menuBar.getMenu(1);
            assertEquals("View", view.getText());
            assertEquals(1, view.getMenuComponentCount());
            JMenu appearance = assertInstanceOf(JMenu.class, view.getMenuComponent(0));
            assertEquals("Appearance", appearance.getText());
            assertEquals(2, appearance.getMenuComponentCount());
            JRadioButtonMenuItem light = assertInstanceOf(JRadioButtonMenuItem.class, appearance.getMenuComponent(0));
            JRadioButtonMenuItem dark = assertInstanceOf(JRadioButtonMenuItem.class, appearance.getMenuComponent(1));
            assertEquals("Light", light.getText());
            assertEquals("Dark", dark.getText());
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
                        .contains(menuBar.getFileMenu().getMnemonic()))));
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
                () -> assertEquals(UIScale.scale(1000), minimum.width),
                () -> assertEquals(UIScale.scale(560) + menuBarHeight, minimum.height));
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

    // ---- Helpers ---------------------------------------------------------------------------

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
            calendar.moveFocus(-CalendarMonth.WEEK_COUNT);
            calendar.moveFocus(row);
            calendar.selectFocusedWeek();
        });
    }
}
