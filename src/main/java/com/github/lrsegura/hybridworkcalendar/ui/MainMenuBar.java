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
 * └── Export to PDF...   Ctrl+E
 *
 * View
 * └── Appearance
 *     ├── Light
 *     └── Dark
 * </pre>
 *
 * <p>The export item shows the {@link PdfExportAction}, which enables it, and its shortcut, only
 * while a cycle is active and no export is under way.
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
    private final JMenu viewMenu = new JMenu("View");
    private final JMenu appearanceMenu = new JMenu("Appearance");

    /**
     * Creates the menu bar.
     *
     * @param exportAction exports the month or year shown to a PDF document
     * @param themeChanger changes to the chosen theme; it is called on the Event Dispatch Thread
     */
    MainMenuBar(Action exportAction, Consumer<ApplicationTheme> themeChanger) {
        Objects.requireNonNull(exportAction, "Export action must not be null.");
        Objects.requireNonNull(themeChanger, "Theme changer must not be null.");
        fileMenu.setMnemonic(KeyEvent.VK_F);
        exportItem = new JMenuItem(exportAction);
        Object description = exportAction.getValue(Action.LONG_DESCRIPTION);
        if (description != null) {
            exportItem.getAccessibleContext().setAccessibleDescription(description.toString());
        }
        fileMenu.add(exportItem);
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

    JMenu getViewMenu() {
        return viewMenu;
    }

    JMenu getAppearanceMenu() {
        return appearanceMenu;
    }
}
