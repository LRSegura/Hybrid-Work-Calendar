package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.event.ActionEvent;
import java.text.ParseException;
import java.util.Objects;
import java.util.regex.Pattern;

import javax.swing.AbstractAction;
import javax.swing.JFormattedTextField;
import javax.swing.JSpinner;
import javax.swing.text.DefaultFormatterFactory;

import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;

/**
 * The only rule for the text of the vacation days field: a whole number of vacation days, and
 * nothing else. The formatter Swing gives a number spinner reads {@code 2.5} and {@code 2abc} as 2,
 * and its field goes back to the previous number when the text has none, so leaving the field
 * would turn text shown as invalid into a number the user did not type.
 *
 * <p>Leaving the field, Enter and the arrows of the spinner all commit the text through this
 * formatter: valid text becomes the value of the spinner, and any other text is refused and stays.
 */
final class VacationDaysFormatter extends JFormattedTextField.AbstractFormatter {

    private static final Pattern WHOLE_NUMBER = Pattern.compile("\\d{1,9}");
    /** Name of the Swing action of Escape in a formatted field. */
    private static final String RESET_ACTION = "reset-field-edit";

    private final transient Runnable onShown;
    private boolean showing;

    private VacationDaysFormatter(Runnable onShown) {
        this.onShown = onShown;
    }

    /**
     * Makes the field of a spinner strict; other spinners are not affected.
     *
     * @param onShown runs after the field has shown a value, instead of for each of the changes of
     *                the document that takes; see {@link #isShowing()}
     */
    static VacationDaysFormatter install(JSpinner spinner, Runnable onShown) {
        VacationDaysFormatter formatter = new VacationDaysFormatter(
                Objects.requireNonNull(onShown, "Handler must not be null."));
        JFormattedTextField field = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
        field.setFormatterFactory(new DefaultFormatterFactory(formatter));
        // Commits valid text when the focus leaves, and keeps any other text as it was typed.
        field.setFocusLostBehavior(JFormattedTextField.COMMIT);
        // Escape would bring back the last committed number, which may not be the one simulated.
        field.getActionMap().put(RESET_ACTION, new DisabledAction());
        return formatter;
    }

    /** The number of days a text holds, or null unless all of it is a valid number of days. */
    static Integer parse(String text) {
        String stripped = text.strip();
        if (!WHOLE_NUMBER.matcher(stripped).matches()) {
            return null;
        }
        int days = Integer.parseInt(stripped);
        return VacationRequest.isValidDayCount(days) ? days : null;
    }

    /** Whether the field is replacing its text with a value, which empties it for a moment. */
    boolean isShowing() {
        return showing;
    }

    @Override
    public void install(JFormattedTextField field) {
        showing = true;
        try {
            super.install(field);
        } finally {
            showing = false;
        }
        onShown.run();
    }

    @Override
    public Object stringToValue(String text) throws ParseException {
        Integer days = parse(text);
        if (days == null) {
            throw new ParseException("Not a valid number of vacation days.", 0);
        }
        return days;
    }

    @Override
    public String valueToString(Object value) {
        return value == null ? "" : value.toString();
    }

    /** Hides the action of the same name of the field; the key stays available to the window. */
    private static final class DisabledAction extends AbstractAction {

        @Override
        public boolean isEnabled() {
            return false;
        }

        @Override
        public void actionPerformed(ActionEvent event) {
            // Never enabled.
        }
    }
}
