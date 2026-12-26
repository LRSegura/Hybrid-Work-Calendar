package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.UIManager;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

import com.formdev.flatlaf.FlatClientProperties;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Content of the Manage holidays dialog (RF-17): the holidays in date order and the fields to add
 * one or change the selected one. The edits stay in this panel until Apply saves the whole list; a
 * failed save keeps them for another try, and Cancel or Escape discards them. It is a panel so that
 * it can be tested without a display.
 */
final class HolidayManagerPanel extends JPanel {

    private static final String CANCEL_ACTION = "cancelHolidays";

    private final Messages messages;
    private final HolidayCalendar original;
    private final PlannerDialogs.HolidaySaver saver;
    private final Runnable onClose;

    private final NavigableMap<LocalDate, Holiday> edited = new TreeMap<>();
    private List<Holiday> rows = List.of();
    private boolean saving;

    private final HolidayTableModel tableModel = new HolidayTableModel();
    private final JTable table = new JTable();
    private final DateField dateField;
    private final JTextField nameField = new JTextField(22);
    private final JButton addButton = new JButton();
    private final JButton updateButton = new JButton();
    private final JButton removeButton = new JButton();
    private final JButton applyButton = new JButton();
    private final JButton cancelButton = new JButton();
    private final JTextArea messageArea = new JTextArea(2, 0);

    /**
     * Creates the panel.
     *
     * @param holidays the registered holidays
     * @param proposed the date the fields show first
     * @param saver    saves the list when Apply is pressed
     * @param onClose  runs after a successful save, on Cancel and on Escape
     */
    HolidayManagerPanel(Messages messages, HolidayCalendar holidays, LocalDate proposed,
            PlannerDialogs.HolidaySaver saver, Runnable onClose) {
        super(new BorderLayout(0, CalendarStyle.scale(10)));
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        this.original = Objects.requireNonNull(holidays, "Holidays must not be null.");
        this.saver = Objects.requireNonNull(saver, "Saver must not be null.");
        this.onClose = Objects.requireNonNull(onClose, "Close handler must not be null.");
        dateField = new DateField(messages, messages.text("holidays.column.date"));
        holidays.getHolidays().forEach(holiday -> edited.put(holiday.date(), holiday));

        setBorder(CalendarStyle.padding(16, 20, 16, 20));
        add(createTable(), BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(0, CalendarStyle.scale(8)));
        south.add(createForm(), BorderLayout.NORTH);
        south.add(createMessageArea(), BorderLayout.CENTER);
        south.add(createButtons(), BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);

        showInForm(new Holiday(proposed, ""));
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), CANCEL_ACTION);
        getActionMap().put(CANCEL_ACTION, action(this::cancel));
        refreshRows(null);
    }

    // ---- Construction ----------------------------------------------------------------------

    private JComponent createTable() {
        // Not in the field initializer: the column names need the messages.
        table.setModel(tableModel);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName(messages.text("holidays.list.accessibleName"));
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
            Holiday selected = getSelected();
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
        fields.add(field("holidays.name", nameField, nameField));
        nameField.addActionListener(event -> add());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        configure(addButton, "holidays.add", this::add);
        configure(updateButton, "holidays.update", this::update);
        configure(removeButton, "holidays.remove", this::remove);
        for (JButton button : new JButton[] {addButton, updateButton, removeButton}) {
            JPanel spaced = new JPanel(new BorderLayout());
            spaced.setBorder(CalendarStyle.padding(0, 0, 0, 8));
            spaced.add(button);
            actions.add(spaced);
        }

        JPanel form = new JPanel(new BorderLayout(0, CalendarStyle.scale(8)));
        form.add(fields, BorderLayout.CENTER);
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

    private void add() {
        if (saving) {
            return;
        }
        Holiday entered = readForm();
        if (entered == null) {
            return;
        }
        if (edited.containsKey(entered.date())) {
            showError(LocalizedMessage.of("holidays.problem.duplicate", messages.longDate(entered.date())));
            return;
        }
        edited.put(entered.date(), entered);
        showMessage(LocalizedMessage.of("holidays.pending"), false);
        refreshRows(entered.date());
    }

    private void update() {
        Holiday selected = getSelected();
        if (saving || selected == null) {
            return;
        }
        Holiday entered = readForm();
        if (entered == null) {
            return;
        }
        if (!entered.date().equals(selected.date()) && edited.containsKey(entered.date())) {
            showError(LocalizedMessage.of("holidays.problem.duplicate", messages.longDate(entered.date())));
            return;
        }
        edited.remove(selected.date());
        edited.put(entered.date(), entered);
        showMessage(LocalizedMessage.of("holidays.pending"), false);
        refreshRows(entered.date());
    }

    private void remove() {
        Holiday selected = getSelected();
        if (saving || selected == null) {
            return;
        }
        edited.remove(selected.date());
        showMessage(LocalizedMessage.of("holidays.pending"), false);
        refreshRows(null);
    }

    /** The holiday in the fields, or null after telling what is wrong with them. */
    private Holiday readForm() {
        LocalDate date = dateField.getDate();
        if (date == null) {
            showError(LocalizedMessage.of("holidays.problem.date"));
            dateField.getDayField().requestFocusInWindow();
            return null;
        }
        if (!Holiday.isValidName(nameField.getText())) {
            showError(LocalizedMessage.of("holidays.problem.name", Holiday.MAX_NAME_LENGTH));
            nameField.requestFocusInWindow();
            return null;
        }
        return new Holiday(date, nameField.getText());
    }

    private void showInForm(Holiday holiday) {
        dateField.setDate(holiday.date());
        nameField.setText(holiday.name());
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
        return HolidayCalendar.of(edited.values());
    }

    // ---- Presentation ----------------------------------------------------------------------

    /** Shows the edited list, with the holiday of a date selected, or none. */
    private void refreshRows(LocalDate selected) {
        rows = new ArrayList<>(edited.values());
        tableModel.fireTableDataChanged();
        if (selected != null) {
            int row = List.copyOf(edited.keySet()).indexOf(selected);
            table.getSelectionModel().setSelectionInterval(row, row);
            table.scrollRectToVisible(table.getCellRect(row, 0, true));
            showMessage(LocalizedMessage.of("holidays.pending"), false);
        }
        if (rows.isEmpty() && !isChanged()) {
            showMessage(LocalizedMessage.of("holidays.empty"), false);
        }
        updateButtons();
    }

    private void updateButtons() {
        boolean selected = getSelected() != null;
        addButton.setEnabled(!saving);
        updateButton.setEnabled(!saving && selected);
        removeButton.setEnabled(!saving && selected);
        applyButton.setEnabled(!saving && isChanged());
        cancelButton.setEnabled(!saving);
    }

    private Holiday getSelected() {
        int row = table.getSelectedRow();
        return row < 0 || row >= rows.size() ? null : rows.get(row);
    }

    private void showError(Localizable message) {
        showMessage(message, true);
    }

    private void showMessage(Localizable message, boolean error) {
        messageArea.setForeground(CalendarStyle.color(
                error ? CalendarStyle.STATUS_ERROR_TEXT : CalendarStyle.STATUS_INFO_TEXT));
        messageArea.setText(message == null ? "" : messages.render(message));
    }

    JComponent getInitialFocus() {
        return dateField.getDayField();
    }

    // ---- Accessors for tests ---------------------------------------------------------------

    JTable getTable() {
        return table;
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

    private final class HolidayTableModel extends AbstractTableModel {

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return 2;
        }

        @Override
        public String getColumnName(int column) {
            return messages.text(column == 0 ? "holidays.column.date" : "holidays.column.name");
        }

        @Override
        public Object getValueAt(int row, int column) {
            Holiday holiday = rows.get(row);
            return column == 0 ? messages.longDate(holiday.date()) : holiday.name();
        }
    }
}
