package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.event.KeyEvent;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import javax.swing.Action;
import javax.swing.ButtonGroup;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JRadioButtonMenuItem;

/**
 * Menu bar of the main window. It holds only what the application offers:
 *
 * <pre>
 * File
 * ├── Export to PDF...         Ctrl+E
 * └── Export to iCalendar...   Ctrl+I
 *
 * View
 * └── Appearance
 *     ├── Light
 *     └── Dark
 *
 * Help
 * └── About
 * </pre>
 *
 * <p>The export items show the {@link PdfExportAction} and the {@link ICalendarExportAction}, which
 * enable them, and their shortcuts, only while a cycle is active and no export of either format is
 * under way.
 *
 * <p>About is always enabled: with or without a cycle, in both views, and while a save or an
 * export is under way.
 *
 * <p>The theme items are mutually exclusive and always show the installed theme: after every
 * choice the selection is read back from {@link Appearance}, so a theme that fails to install
 * leaves the previous item selected.
 */
final class MainMenuBar extends JMenuBar {

    private final Map<ApplicationTheme, JRadioButtonMenuItem> themeItems = new EnumMap<>(ApplicationTheme.class);
    private final ButtonGroup themeGroup = new ButtonGroup();
    private final JMenu fileMenu = new JMenu("File");
    private final JMenuItem exportItem;
    private final JMenuItem iCalendarExportItem;
    private final JMenu viewMenu = new JMenu("View");
    private final JMenu appearanceMenu = new JMenu("Appearance");
    private final JMenu helpMenu = new JMenu("Help");
    private final JMenuItem aboutItem = new JMenuItem("About");

    /**
     * Creates the menu bar.
     *
     * @param exportAction exports the month or year shown to a PDF document
     * @param iCalendarExportAction exports a month or year of the active cycle to an iCalendar file
     * @param aboutHandler shows the About dialog; it is called on the Event Dispatch Thread
     * @param themeChanger changes to the chosen theme; it is called on the Event Dispatch Thread
     */
    MainMenuBar(Action exportAction, Action iCalendarExportAction, Runnable aboutHandler,
            Consumer<ApplicationTheme> themeChanger) {
        Objects.requireNonNull(exportAction, "Export action must not be null.");
        Objects.requireNonNull(iCalendarExportAction, "iCalendar export action must not be null.");
        Objects.requireNonNull(aboutHandler, "About handler must not be null.");
        Objects.requireNonNull(themeChanger, "Theme changer must not be null.");
        fileMenu.setMnemonic(KeyEvent.VK_F);
        exportItem = actionItem(exportAction);
        fileMenu.add(exportItem);
        iCalendarExportItem = actionItem(iCalendarExportAction);
        fileMenu.add(iCalendarExportItem);
        add(fileMenu);

        viewMenu.setMnemonic(KeyEvent.VK_V);
        appearanceMenu.setMnemonic(KeyEvent.VK_A);
        appearanceMenu.getAccessibleContext().setAccessibleDescription("Choose the theme of the application");
        for (ApplicationTheme theme : ApplicationTheme.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(theme.getDisplayName());
            item.setMnemonic(theme.getMnemonic());
            item.getAccessibleContext().setAccessibleDescription("Use the " + theme.getDisplayName() + " theme");
            item.addActionListener(event -> {
                themeChanger.accept(theme);
                showActiveTheme(Appearance.activeTheme());
            });
            themeGroup.add(item);
            themeItems.put(theme, item);
            appearanceMenu.add(item);
        }
        viewMenu.add(appearanceMenu);
        add(viewMenu);

        helpMenu.setMnemonic(KeyEvent.VK_H);
        aboutItem.setMnemonic(KeyEvent.VK_A);
        aboutItem.getAccessibleContext().setAccessibleDescription(
                "Show the version, author and licenses of Hybrid Work Calendar");
        aboutItem.addActionListener(event -> aboutHandler.run());
        helpMenu.add(aboutItem);
        add(helpMenu);
        showActiveTheme(Appearance.activeTheme());
    }

    /** Selects the item of a theme, or none if no application theme is installed. */
    void showActiveTheme(Optional<ApplicationTheme> theme) {
        theme.ifPresentOrElse(active -> themeItems.get(active).setSelected(true), themeGroup::clearSelection);
    }

    JRadioButtonMenuItem getThemeItem(ApplicationTheme theme) {
        return themeItems.get(theme);
    }

    JMenu getFileMenu() {
        return fileMenu;
    }

    JMenuItem getExportItem() {
        return exportItem;
    }

    JMenuItem getICalendarExportItem() {
        return iCalendarExportItem;
    }

    /** A menu item of an action, whose long description is read by assistive technologies. */
    private static JMenuItem actionItem(Action action) {
        JMenuItem item = new JMenuItem(action);
        Object description = action.getValue(Action.LONG_DESCRIPTION);
        if (description != null) {
            item.getAccessibleContext().setAccessibleDescription(description.toString());
        }
        return item;
    }

    JMenu getViewMenu() {
        return viewMenu;
    }

    JMenu getAppearanceMenu() {
        return appearanceMenu;
    }

    /** The Help menu. Not named getHelpMenu, which JMenuBar declares and does not implement. */
    JMenu getHelp() {
        return helpMenu;
    }

    JMenuItem getAboutItem() {
        return aboutItem;
    }
}
