package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.UIManager;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

import com.formdev.flatlaf.FlatClientProperties;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.PlannerDates;
import com.github.lrsegura.hybridworkcalendar.domain.RegisteredDay;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Content of the Manage non-working days dialog: the public holidays (RF-17) and the company days
 * off (RF-22), each on its own tab in date order, and the fields to add one, or several consecutive
 * ones, or to change the selected one. The fields and buttons are about the tab shown. Days can
 * also be imported (RF-21), which only adds to the list.
 *
 * <p>The edits of both categories stay in this panel until Apply saves them together; a failed save
 * keeps them for another try, and Cancel or Escape discards them. It is a panel so that it can be
 * tested without a display.
 */
final class HolidayManagerPanel extends JPanel {

    private static final String CANCEL_ACTION = "cancelHolidays";
    /** The most consecutive dates added at once: a leap year. */
    static final int MAX_RANGE_DAYS = 366;
    /** Dates named in a message; more are only told as "and others". */
    private static final int MAX_NAMED_DATES = 3;

    private final Messages messages;
    private final HolidayCalendar original;
    private final LocalDate proposed;
    private final PlannerDialogs.HolidaySaver saver;
    private final PlannerDialogs.DayImporter importer;
    private final Runnable onClose;

    private final Map<DayCategory, CategoryTab> tabs = new EnumMap<>(DayCategory.class);
    private final JTabbedPane tabbedPane = new JTabbedPane();
    private boolean saving;
    /** What Add will add to when it is pressed again, after telling which dates are already registered, or null. */
    private Entry confirmed;

    private final DateField dateField;
    private final JCheckBox rangeCheckBox = new JCheckBox();
    private final DateField lastDateField;
    private final JTextField nameField = new JTextField(22);
    private final JButton addButton = new JButton();
    private final JButton updateButton = new JButton();
    private final JButton removeButton = new JButton();
    private final JButton importButton = new JButton();
    private final JButton applyButton = new JButton();
    private final JButton cancelButton = new JButton();
    private final JTextArea messageArea = new JTextArea(2, 0);

    /**
     * Creates the panel.
     *
     * @param holidays the registered days of both categories
     * @param proposed the date the fields show first, in the month the calendar shows; an import
     *                 proposes its year
     * @param saver    saves both lists when Apply is pressed
     * @param importer lets the user import days
     * @param onClose  runs after a successful save, on Cancel and on Escape
     */
    HolidayManagerPanel(Messages messages, HolidayCalendar holidays, LocalDate proposed,
            PlannerDialogs.HolidaySaver saver, PlannerDialogs.DayImporter importer, Runnable onClose) {
        super(new BorderLayout(0, CalendarStyle.scale(10)));
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        this.original = Objects.requireNonNull(holidays, "Holidays must not be null.");
        this.proposed = Objects.requireNonNull(proposed, "Date must not be null.");
        this.saver = Objects.requireNonNull(saver, "Saver must not be null.");
        this.importer = Objects.requireNonNull(importer, "Importer must not be null.");
        this.onClose = Objects.requireNonNull(onClose, "Close handler must not be null.");
        dateField = new DateField(messages, messages.text("holidays.column.date"));
        lastDateField = new DateField(messages, messages.text("holidays.lastDate"));

        setBorder(CalendarStyle.padding(16, 20, 16, 20));
        add(createTabs(), BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(0, CalendarStyle.scale(8)));
        south.add(createForm(), BorderLayout.NORTH);
        south.add(createMessageArea(), BorderLayout.CENTER);
        south.add(createButtons(), BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);

        dateField.setDate(proposed);
        lastDateField.setDate(proposed);
        updateRange();
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), CANCEL_ACTION);
        getActionMap().put(CANCEL_ACTION, action(this::cancel));
        tabs.values().forEach(tab -> tab.refreshRows(null));
        tabbedPane.addChangeListener(event -> tabChanged());
        tabChanged();
    }

    // ---- Construction ----------------------------------------------------------------------

    private JComponent createTabs() {
        for (DayCategory category : DayCategory.values()) {
            CategoryTab tab = new CategoryTab(category);
            original.getDays(category).forEach(day -> tab.edited.put(day.date(), day));
            tabs.put(category, tab);
            String key = "holidays.tab." + category.name();
            tabbedPane.addTab(messages.text(key), createTable(tab));
            tabbedPane.setMnemonicAt(tabbedPane.getTabCount() - 1, messages.mnemonic(key + ".mnemonic"));
        }
        return tabbedPane;
    }

    private JComponent createTable(CategoryTab tab) {
        JTable table = tab.table;
        // Not in the field initializer: the column names need the messages.
        table.setModel(tab.tableModel);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName(messages.text("holidays.list." + tab.category.name() + ".accessibleName"));
        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer();
        // A name is the user's text: one that starts with <html> is shown as it was typed.
        renderer.putClientProperty("html.disable", Boolean.TRUE);
        table.setDefaultRenderer(Object.class, renderer);
        table.getColumnModel().getColumn(0).setPreferredWidth(CalendarStyle.scale(230));
        table.getColumnModel().getColumn(1).setPreferredWidth(CalendarStyle.scale(290));
        // Tab leaves the table for the fields; the arrow keys move between the holidays.
        table.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
        table.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
        table.getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "removeHoliday");
        table.getActionMap().put("removeHoliday", action(this::remove));
        // The table would swallow Escape, which cancels the dialog.
        table.getActionMap().put("cancel", action(this::cancel));
        table.getSelectionModel().addListSelectionListener(event -> {
            RegisteredDay selected = tab.getSelected();
            if (!event.getValueIsAdjusting() && selected != null) {
                showInForm(selected);
                showMessage(null, false);
            }
            updateButtons();
        });
        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setPreferredSize(new Dimension(CalendarStyle.scale(520), CalendarStyle.scale(210)));
        return scrollPane;
    }

    private JComponent createForm() {
        JPanel fields = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        fields.add(field("holidays.date", dateField, dateField.getDayField()));
        rangeCheckBox.setText(messages.text("holidays.range"));
        rangeCheckBox.setMnemonic(messages.mnemonic("holidays.range.mnemonic"));
        rangeCheckBox.setToolTipText(messages.text("holidays.range.tooltip"));
        rangeCheckBox.addActionListener(event -> rangeChosen());
        JPanel range = new JPanel(new BorderLayout(0, CalendarStyle.scale(4)));
        range.add(rangeCheckBox, BorderLayout.NORTH);
        range.add(lastDateField, BorderLayout.CENTER);
        fields.add(range);
        JPanel name = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        name.add(field("holidays.name", nameField, nameField));
        nameField.addActionListener(event -> add());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        configure(addButton, "holidays.add", this::add);
        configure(updateButton, "holidays.update", this::update);
        configure(removeButton, "holidays.remove", this::remove);
        configure(importButton, "holidays.import", this::importDays);
        for (JButton button : new JButton[] {addButton, updateButton, removeButton, importButton}) {
            JPanel spaced = new JPanel(new BorderLayout());
            spaced.setBorder(CalendarStyle.padding(0, 0, 0, 8));
            spaced.add(button);
            actions.add(spaced);
        }

        JPanel form = new JPanel(new BorderLayout(0, CalendarStyle.scale(8)));
        form.add(fields, BorderLayout.NORTH);
        form.add(name, BorderLayout.CENTER);
        form.add(actions, BorderLayout.SOUTH);
        return form;
    }

    private JPanel field(String key, JComponent control, JComponent focused) {
        JLabel caption = new JLabel(messages.text(key));
        caption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_FIELD_CAPTION);
        caption.setDisplayedMnemonic(messages.mnemonic(key + ".mnemonic"));
        caption.setLabelFor(focused);
        JPanel field = new JPanel(new BorderLayout(0, CalendarStyle.scale(4)));
        field.setBorder(CalendarStyle.padding(0, 0, 0, 10));
        field.add(caption, BorderLayout.NORTH);
        field.add(control, BorderLayout.CENTER);
        return field;
    }

    private JComponent createMessageArea() {
        messageArea.setEditable(false);
        messageArea.setFocusable(false);
        messageArea.setOpaque(false);
        messageArea.setLineWrap(true);
        messageArea.setWrapStyleWord(true);
        messageArea.setFont(UIManager.getFont("Label.font"));
        messageArea.setBorder(BorderFactory.createEmptyBorder());
        messageArea.getAccessibleContext().setAccessibleName(messages.text("status.accessibleName"));
        return messageArea;
    }

    private JComponent createButtons() {
        configure(applyButton, "holidays.apply", this::apply);
        cancelButton.setText(messages.text("export.cancel"));
        cancelButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);
        cancelButton.addActionListener(event -> cancel());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, CalendarStyle.scale(8), 0));
        applyButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_PRIMARY_BUTTON);
        buttons.add(applyButton);
        buttons.add(cancelButton);
        return buttons;
    }

    private void configure(JButton button, String key, Runnable action) {
        button.setText(messages.text(key));
        if (button != applyButton) {
            button.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);
        }
        button.setMnemonic(messages.mnemonic(key + ".mnemonic"));
        button.setToolTipText(messages.text(key + ".tooltip"));
        button.addActionListener(event -> action.run());
    }

    private static AbstractAction action(Runnable action) {
        return new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
            }
        };
    }

    // ---- Editing ---------------------------------------------------------------------------

    /** What the fields ask to add: a date, or several consecutive ones, in the category shown. */
    private record Entry(DayCategory category, LocalDate first, LocalDate last, String name) {

        List<LocalDate> dates() {
            return first.datesUntil(last.plusDays(1)).toList();
        }
    }

    private CategoryTab getTab() {
        return tabs.get(DayCategory.values()[tabbedPane.getSelectedIndex()]);
    }

    /** The fields and the messages are about the category shown now. */
    private void tabChanged() {
        CategoryTab tab = getTab();
        RegisteredDay selected = tab.getSelected();
        if (selected != null) {
            showInForm(selected);
        }
        confirmed = null;
        showMessage(isChanged() ? LocalizedMessage.of("holidays.pending")
                : tab.edited.isEmpty() ? LocalizedMessage.of("holidays.empty." + tab.category.name()) : null, false);
        updateButtons();
    }

    private void rangeChosen() {
        if (rangeCheckBox.isSelected()) {
            LocalDate first = dateField.getDate();
            LocalDate last = lastDateField.getDate();
            if (first != null && (last == null || last.isBefore(first))) {
                lastDateField.setDate(first);
            }
        }
        updateRange();
        updateButtons();
    }

    private void updateRange() {
        lastDateField.setEnabled(rangeCheckBox.isSelected());
    }

    /**
     * Adds the date, or every date of the range, weekends included. Registered dates are never
     * replaced: for a range they are told first, and pressing Add again adds the others.
     */
    private void add() {
        if (saving) {
            return;
        }
        CategoryTab tab = getTab();
        Entry entry = readForm(rangeCheckBox.isSelected());
        if (entry == null) {
            return;
        }
        List<LocalDate> dates = entry.dates();
        List<LocalDate> registered = dates.stream().filter(tab.edited::containsKey).toList();
        if (registered.size() == dates.size()) {
            showError(dates.size() == 1 ? duplicate(entry.first()) : LocalizedMessage.of("holidays.problem.allRegistered"));
            return;
        }
        if (!registered.isEmpty() && !entry.equals(confirmed)) {
            String named = String.join("; ", registered.stream().limit(MAX_NAMED_DATES).map(messages::compactDate).toList());
            showError(LocalizedMessage.of(registered.size() > MAX_NAMED_DATES ? "holidays.range.registered.andOthers"
                    : "holidays.range.registered", registered.size(), dates.size(), named));
            confirmed = entry;
            return;
        }
        List<RegisteredDay> added = dates.stream().filter(date -> !tab.edited.containsKey(date))
                .map(date -> RegisteredDay.of(entry.category(), date, entry.name())).toList();
        merge(tab, added);
    }

    /** Adds days whose dates are not registered in the category; those that are stay as they are. */
    private void merge(CategoryTab tab, List<? extends RegisteredDay> days) {
        List<RegisteredDay> added = new ArrayList<>();
        for (RegisteredDay day : days) {
            if (tab.edited.putIfAbsent(day.date(), day) == null) {
                added.add(day);
            }
        }
        if (added.isEmpty()) {
            return;
        }
        tab.refreshRows(added.getFirst().date());
        showMessage(added.size() == 1 ? LocalizedMessage.of("holidays.pending")
                : LocalizedMessage.of("holidays.added", added.size()), false);
    }

    private LocalizedMessage duplicate(LocalDate date) {
        return LocalizedMessage.of("holidays.problem.duplicate", messages.longDate(date));
    }

    private void update() {
        CategoryTab tab = getTab();
        RegisteredDay selected = tab.getSelected();
        if (saving || selected == null || rangeCheckBox.isSelected()) {
            return;
        }
        Entry entry = readForm(false);
        if (entry == null) {
            return;
        }
        if (!entry.first().equals(selected.date()) && tab.edited.containsKey(entry.first())) {
            showError(duplicate(entry.first()));
            return;
        }
        tab.edited.remove(selected.date());
        tab.edited.put(entry.first(), RegisteredDay.of(tab.category, entry.first(), entry.name()));
        tab.refreshRows(entry.first());
        showMessage(LocalizedMessage.of("holidays.pending"), false);
    }

    private void remove() {
        CategoryTab tab = getTab();
        RegisteredDay selected = tab.getSelected();
        if (saving || selected == null) {
            return;
        }
        tab.edited.remove(selected.date());
        tab.refreshRows(null);
        showMessage(isChanged() || !tab.edited.isEmpty() ? LocalizedMessage.of("holidays.pending")
                : LocalizedMessage.of("holidays.empty." + tab.category.name()), false);
    }

    /** Adds what the user chooses in the import dialog, to the tab of its category. */
    private void importDays() {
        if (saving) {
            return;
        }
        // The year of the calendar behind, whatever date is being entered or selected here.
        int year = Math.clamp(proposed.getYear(), PlannerDates.FIRST.getYear(), PlannerDates.LAST.getYear());
        List<RegisteredDay> days = importer.importDays(getTab().category, getEditedHolidays(), year);
        if (!days.isEmpty()) {
            CategoryTab tab = tabs.get(days.getFirst().category());
            tabbedPane.setSelectedIndex(tab.category.ordinal());
            merge(tab, days);
        }
    }

    /** What is in the fields, or null after telling what is wrong with them. */
    private Entry readForm(boolean range) {
        LocalDate first = dateField.getDate();
        LocalDate last = range ? lastDateField.getDate() : first;
        if (first == null || last == null) {
            showError(LocalizedMessage.of("holidays.problem.date"));
            (first == null ? dateField : lastDateField).getDayField().requestFocusInWindow();
            return null;
        }
        if (last.isBefore(first) || first.until(last, ChronoUnit.DAYS) >= MAX_RANGE_DAYS) {
            showError(last.isBefore(first) ? LocalizedMessage.of("holidays.problem.range.reversed")
                    : LocalizedMessage.of("holidays.problem.range.tooLong", MAX_RANGE_DAYS));
            lastDateField.getDayField().requestFocusInWindow();
            return null;
        }
        if (!Holiday.isValidName(nameField.getText())) {
            showError(LocalizedMessage.of("holidays.problem.name", Holiday.MAX_NAME_LENGTH));
            nameField.requestFocusInWindow();
            return null;
        }
        return new Entry(getTab().category, first, last, nameField.getText().strip());
    }

    /** Shows a registered day to change it: one date, never a range. */
    private void showInForm(RegisteredDay day) {
        dateField.setDate(day.date());
        nameField.setText(day.name());
        rangeCheckBox.setSelected(false);
        updateRange();
    }

    // ---- Apply and cancel ------------------------------------------------------------------

    private void apply() {
        if (saving || !isChanged()) {
            return;
        }
        saving = true;
        showMessage(LocalizedMessage.of("holidays.saving"), false);
        updateButtons();
        saver.save(getEditedHolidays(), () -> {
            saving = false;
            onClose.run();
        }, reason -> {
            saving = false;
            showError(LocalizedMessage.of("holidays.saveFailed", reason));
            updateButtons();
        });
    }

    /** Closes without saving; not while a save is under way, whose outcome closes or reports. */
    void cancel() {
        if (!saving) {
            onClose.run();
        }
    }

    private boolean isChanged() {
        return !getEditedHolidays().equals(original);
    }

    HolidayCalendar getEditedHolidays() {
        return HolidayCalendar.of(tabs.values().stream().flatMap(tab -> tab.edited.values().stream()).toList());
    }

    // ---- Presentation ----------------------------------------------------------------------

    private void updateButtons() {
        boolean selected = getTab().getSelected() != null;
        addButton.setEnabled(!saving);
        updateButton.setEnabled(!saving && selected && !rangeCheckBox.isSelected());
        removeButton.setEnabled(!saving && selected);
        importButton.setEnabled(!saving);
        applyButton.setEnabled(!saving && isChanged());
        cancelButton.setEnabled(!saving);
    }

    private void showError(Localizable message) {
        showMessage(message, true);
    }

    private void showMessage(Localizable message, boolean error) {
        // Add asks again for whatever is told now.
        confirmed = null;
        messageArea.setForeground(CalendarStyle.color(
                error ? CalendarStyle.STATUS_ERROR_TEXT : CalendarStyle.STATUS_INFO_TEXT));
        messageArea.setText(message == null ? "" : messages.render(message));
    }

    JComponent getInitialFocus() {
        return dateField.getDayField();
    }

    // ---- Accessors for tests ---------------------------------------------------------------

    /** The list of the category shown. */
    JTable getTable() {
        return getTab().table;
    }

    JTabbedPane getTabbedPane() {
        return tabbedPane;
    }

    JCheckBox getRangeCheckBox() {
        return rangeCheckBox;
    }

    DateField getLastDateField() {
        return lastDateField;
    }

    JButton getImportButton() {
        return importButton;
    }

    DateField getDateField() {
        return dateField;
    }

    JTextField getNameField() {
        return nameField;
    }

    JButton getAddButton() {
        return addButton;
    }

    JButton getUpdateButton() {
        return updateButton;
    }

    JButton getRemoveButton() {
        return removeButton;
    }

    JButton getApplyButton() {
        return applyButton;
    }

    JButton getCancelButton() {
        return cancelButton;
    }

    String getMessageText() {
        return messageArea.getText();
    }

    /** The edited days of a category and their list. */
    private final class CategoryTab {

        private final DayCategory category;
        private final NavigableMap<LocalDate, RegisteredDay> edited = new TreeMap<>();
        private List<RegisteredDay> rows = List.of();
        private final DayTableModel tableModel = new DayTableModel(this);
        private final JTable table = new JTable();

        CategoryTab(DayCategory category) {
            this.category = category;
        }

        /** Shows the edited days, with that of a date selected, or none. */
        void refreshRows(LocalDate selected) {
            rows = List.copyOf(edited.values());
            tableModel.fireTableDataChanged();
            if (selected != null) {
                int row = List.copyOf(edited.keySet()).indexOf(selected);
                table.getSelectionModel().setSelectionInterval(row, row);
                table.scrollRectToVisible(table.getCellRect(row, 0, true));
            }
            updateButtons();
        }

        RegisteredDay getSelected() {
            int row = table.getSelectedRow();
            return row < 0 || row >= rows.size() ? null : rows.get(row);
        }
    }

    private final class DayTableModel extends AbstractTableModel {

        private final CategoryTab tab;

        DayTableModel(CategoryTab tab) {
            this.tab = tab;
        }

        @Override
        public int getRowCount() {
            return tab.rows.size();
        }

        @Override
        public int getColumnCount() {
            return 2;
        }

        @Override
        public String getColumnName(int column) {
            return messages.text(column == 0 ? "holidays.column.date" : "holidays.column.name." + tab.category.name());
        }

        @Override
        public Object getValueAt(int row, int column) {
            RegisteredDay day = tab.rows.get(row);
            return column == 0 ? messages.longDate(day.date()) : day.name();
        }
    }
}
