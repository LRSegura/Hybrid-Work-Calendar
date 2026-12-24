package com.github.lrsegura.hybridworkcalendar.ui;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.Action;
import javax.swing.ButtonGroup;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JRadioButtonMenuItem;

import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Menu bar of the main window. It holds only what the application offers:
 *
 * <pre>
 * File
 * ├── Export to PDF...         Ctrl+E
 * └── Export to iCalendar...   Ctrl+I
 *
 * View
 * ├── Appearance
 * │   ├── Light
 * │   └── Dark
 * └── Language
 *     ├── English
 *     └── Español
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
 *
 * <p>The language items work the same way with the language shown. Each is named in its own
 * language, in every language, so that a user who does not read the language shown can still find
 * theirs. {@link #applyLanguage} shows every other text in a new language, mnemonics included,
 * without running an action or changing a selection.
 */
final class MainMenuBar extends JMenuBar {

    private final Map<ApplicationTheme, JRadioButtonMenuItem> themeItems = new EnumMap<>(ApplicationTheme.class);
    private final ButtonGroup themeGroup = new ButtonGroup();
    private final Map<ApplicationLanguage, JRadioButtonMenuItem> languageItems =
            new EnumMap<>(ApplicationLanguage.class);
    private final ButtonGroup languageGroup = new ButtonGroup();
    private final JMenu fileMenu = new JMenu();
    private final JMenuItem exportItem;
    private final JMenuItem iCalendarExportItem;
    private final JMenu viewMenu = new JMenu();
    private final JMenu appearanceMenu = new JMenu();
    private final JMenu languageMenu = new JMenu();
    private final JMenu helpMenu = new JMenu();
    private final JMenuItem aboutItem = new JMenuItem();
    private final Action exportAction;
    private final Action iCalendarExportAction;
    private Messages messages = Messages.english();

    /**
     * Creates the menu bar in English, with English selected, and a language changer that does
     * nothing, as when only one language is used.
     */
    MainMenuBar(Action exportAction, Action iCalendarExportAction, Runnable aboutHandler,
            Consumer<ApplicationTheme> themeChanger) {
        this(exportAction, iCalendarExportAction, aboutHandler, themeChanger, language -> {
        }, Messages::english);
    }

    /**
     * Creates the menu bar.
     *
     * @param exportAction exports the month or year shown to a PDF document
     * @param iCalendarExportAction exports a month or year of the active cycle to an iCalendar file
     * @param aboutHandler shows the About dialog; it is called on the Event Dispatch Thread
     * @param themeChanger changes to the chosen theme; it is called on the Event Dispatch Thread
     * @param languageChanger changes to the chosen language; it is called on the Event Dispatch Thread
     * @param shownLanguage the language shown, read back after every language choice
     */
    MainMenuBar(Action exportAction, Action iCalendarExportAction, Runnable aboutHandler,
            Consumer<ApplicationTheme> themeChanger, Consumer<ApplicationLanguage> languageChanger,
            Supplier<Messages> shownLanguage) {
        this.exportAction = Objects.requireNonNull(exportAction, "Export action must not be null.");
        this.iCalendarExportAction = Objects.requireNonNull(iCalendarExportAction,
                "iCalendar export action must not be null.");
        Objects.requireNonNull(aboutHandler, "About handler must not be null.");
        Objects.requireNonNull(themeChanger, "Theme changer must not be null.");
        Objects.requireNonNull(languageChanger, "Language changer must not be null.");
        Objects.requireNonNull(shownLanguage, "Shown language must not be null.");
        exportItem = actionItem(exportAction);
        fileMenu.add(exportItem);
        iCalendarExportItem = actionItem(iCalendarExportAction);
        fileMenu.add(iCalendarExportItem);
        add(fileMenu);

        for (ApplicationTheme theme : ApplicationTheme.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem();
            item.addActionListener(event -> {
                themeChanger.accept(theme);
                showActiveTheme(Appearance.activeTheme());
            });
            themeGroup.add(item);
            themeItems.put(theme, item);
            appearanceMenu.add(item);
        }
        viewMenu.add(appearanceMenu);

        for (ApplicationLanguage language : ApplicationLanguage.values()) {
            // The autonym, never translated: English, Español.
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(language.getAutonym());
            item.setLocale(language.getLocale());
            item.addActionListener(event -> {
                languageChanger.accept(language);
                showLanguage(shownLanguage.get().getLanguage());
            });
            languageGroup.add(item);
            languageItems.put(language, item);
            languageMenu.add(item);
        }
        viewMenu.add(languageMenu);
        add(viewMenu);

        aboutItem.addActionListener(event -> aboutHandler.run());
        helpMenu.add(aboutItem);
        add(helpMenu);
        showActiveTheme(Appearance.activeTheme());
        applyLanguage(shownLanguage.get());
    }

    /**
     * Shows the menus in a language and selects its item. Selecting it fires no action: only a
     * choice of the user changes the language.
     */
    void applyLanguage(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        menu(fileMenu, "menu.file");
        menu(viewMenu, "menu.view");
        menu(appearanceMenu, "menu.appearance");
        appearanceMenu.getAccessibleContext().setAccessibleDescription(messages.text("menu.appearance.description"));
        for (Map.Entry<ApplicationTheme, JRadioButtonMenuItem> entry : themeItems.entrySet()) {
            String key = "theme." + entry.getKey().name();
            JRadioButtonMenuItem item = entry.getValue();
            item.setText(messages.text(key));
            item.setMnemonic(messages.mnemonic(key + ".mnemonic"));
            item.getAccessibleContext().setAccessibleDescription(
                    messages.format("theme.item.description", messages.text(key)));
        }
        menu(languageMenu, "menu.language");
        languageMenu.getAccessibleContext().setAccessibleDescription(messages.text("menu.language.description"));
        for (Map.Entry<ApplicationLanguage, JRadioButtonMenuItem> entry : languageItems.entrySet()) {
            entry.getValue().getAccessibleContext().setAccessibleDescription(
                    messages.text("language." + entry.getKey().name() + ".description"));
        }
        menu(helpMenu, "menu.help");
        aboutItem.setText(messages.text("menu.about"));
        aboutItem.setMnemonic(messages.mnemonic("menu.about.mnemonic"));
        aboutItem.getAccessibleContext().setAccessibleDescription(messages.text("menu.about.description"));
        describe(exportItem, exportAction);
        describe(iCalendarExportItem, iCalendarExportAction);
        showLanguage(messages.getLanguage());
    }

    private void menu(JMenu menu, String key) {
        menu.setText(messages.text(key));
        menu.setMnemonic(messages.mnemonic(key + ".mnemonic"));
    }

    /** Selects the item of the language shown. */
    void showLanguage(ApplicationLanguage language) {
        languageItems.get(language).setSelected(true);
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
        describe(item, action);
        return item;
    }

    /** The item takes the action's name and mnemonic itself; its description is copied. */
    private static void describe(JMenuItem item, Action action) {
        Object description = action.getValue(Action.LONG_DESCRIPTION);
        if (description != null) {
            item.getAccessibleContext().setAccessibleDescription(description.toString());
        }
    }

    JRadioButtonMenuItem getLanguageItem(ApplicationLanguage language) {
        return languageItems.get(language);
    }

    JMenu getLanguageMenu() {
        return languageMenu;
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
