package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.util.regex.Pattern;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.github.lrsegura.hybridworkcalendar.domain.PlannerDates;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * A date to type in the planner's dialogs: day, month by name, and year, so that no language's
 * order of numbers can be misread. A day that does not exist is not a date, never the nearest one.
 */
final class DateField extends JPanel {

    private static final Pattern NUMBER = Pattern.compile("\\d{1,4}");

    private final Messages messages;
    private final JTextField dayField = new JTextField(3);
    private final JComboBox<Month> monthComboBox = new JComboBox<>(Month.values());
    private final JTextField yearField = new JTextField(5);

    /**
     * Creates the field.
     *
     * @param name what the date is, for assistive technologies
     */
    DateField(Messages messages, String name) {
        super(new FlowLayout(FlowLayout.LEADING, 0, 0));
        this.messages = messages;
        monthComboBox.setMaximumRowCount(Month.values().length);
        monthComboBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
                    boolean cellHasFocus) {
                return super.getListCellRendererComponent(list,
                        value == null ? "" : messages.standaloneMonthName((Month) value), index, isSelected, cellHasFocus);
            }
        });
        add(part(dayField, name, "date.day"));
        add(part(monthComboBox, name, "date.month"));
        add(part(yearField, name, "date.year"));
    }

    private JComponent part(JComponent control, String name, String key) {
        control.setToolTipText(messages.text(key));
        control.getAccessibleContext().setAccessibleName(messages.format("date.part", name, messages.text(key)));
        JPanel spaced = new JPanel(new BorderLayout());
        spaced.setBorder(CalendarStyle.padding(0, 0, 0, 6));
        spaced.add(control);
        return spaced;
    }

    void setDate(LocalDate date) {
        dayField.setText(Integer.toString(date.getDayOfMonth()));
        monthComboBox.setSelectedItem(date.getMonth());
        yearField.setText(messages.year(date.getYear()));
    }

    /** The date typed, or null if it does not exist or is outside the years 0001 to 9999. */
    LocalDate getDate() {
        String day = dayField.getText().strip();
        String year = yearField.getText().strip();
        if (!NUMBER.matcher(day).matches() || !NUMBER.matcher(year).matches()) {
            return null;
        }
        try {
            LocalDate date = LocalDate.of(Integer.parseInt(year), (Month) monthComboBox.getSelectedItem(),
                    Integer.parseInt(day));
            return PlannerDates.isSupported(date) ? date : null;
        } catch (DateTimeException noSuchDay) {
            return null;
        }
    }

    /** Whether the date can be edited. */
    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        dayField.setEnabled(enabled);
        monthComboBox.setEnabled(enabled);
        yearField.setEnabled(enabled);
    }

    /** Runs an action at every change of the date. */
    void onChange(Runnable action) {
        DocumentListener listener = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                action.run();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                action.run();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                // Attributes only: the text is the same.
            }
        };
        dayField.getDocument().addDocumentListener(listener);
        yearField.getDocument().addDocumentListener(listener);
        monthComboBox.addActionListener(event -> action.run());
    }

    /** What a caption's mnemonic focuses. */
    JTextField getDayField() {
        return dayField;
    }

    JComboBox<Month> getMonthComboBox() {
        return monthComboBox;
    }

    JTextField getYearField() {
        return yearField;
    }
}
