package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Insets;

import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

/**
 * The message boxes and confirmations of the application: a standard {@link JOptionPane}, whose
 * text gets the room that its icon, its buttons, and the title bar and borders of its window leave
 * on the screen (RF-24). A longer text wraps and scrolls above the buttons.
 *
 * <p>What it returns, its default button, Escape and its modality are those of
 * {@link JOptionPane#showOptionDialog}.
 */
final class MessageBox {

    private final String text;
    private final Object[] options;
    private final JOptionPane pane;
    private Dimension room = new Dimension(Reflow.UNLIMITED, Reflow.UNLIMITED);

    /**
     * @param options the texts of the buttons, or null for the usual OK
     * @param initial the option that has the focus and that Enter chooses, or null
     */
    MessageBox(String text, int messageType, Object[] options, Object initial) {
        this.text = text;
        this.options = options == null ? null : options.clone();
        this.pane = new JOptionPane(AdaptiveContent.message(text), messageType, JOptionPane.DEFAULT_OPTION, null,
                this.options, initial) {
            /** At least the usual size of a message box, but only where there is room for it. */
            @Override
            public Dimension getPreferredSize() {
                Dimension usual = super.getPreferredSize();
                Dimension parts = getLayout().preferredLayoutSize(this);
                return new Dimension(Math.max(parts.width, Math.min(usual.width, room.width)),
                        Math.max(parts.height, Math.min(usual.height, room.height)));
            }
        };
    }

    /** Tells the user something, and returns once the box is closed. */
    static void show(Component parent, String text, String title, int messageType) {
        new MessageBox(text, messageType, null, null).show(parent, title);
    }

    /**
     * Asks the user to confirm something. Cancelling is the default: Enter alone, Escape and
     * closing the box never confirm.
     */
    static boolean confirm(Component parent, String text, String title, String confirm, String cancel) {
        MessageBox box = new MessageBox(text, JOptionPane.WARNING_MESSAGE, new Object[] {confirm, cancel}, cancel);
        box.show(parent, title);
        return box.isConfirmed();
    }

    /** Whether the first option, and nothing else, was chosen. */
    boolean isConfirmed() {
        return options != null && options[0].equals(pane.getValue());
    }

    JOptionPane getPane() {
        return pane;
    }

    private void show(Component parent, String title) {
        JDialog dialog = pane.createDialog(parent, title);
        FittingScrollPane content = fit(WindowPlacement.roomFor(dialog));
        dialog.setContentPane(content);
        WindowPlacement.fit(dialog, content, parent);
        pane.selectInitialValue();
        dialog.setVisible(true);
        dialog.dispose();
    }

    /**
     * Adapts the box to the room for the content of its window.
     *
     * @return the content of the window, to be given {@link WindowPlacement#sizeWithin its size}. It
     *         scrolls as a whole only where not even a few lines and the buttons fit.
     */
    FittingScrollPane fit(Dimension room) {
        this.room = room;
        // Measured with something larger than the icon and the buttons, so that what is around the
        // text is what remains.
        JPanel probe = new JPanel();
        probe.setPreferredSize(new Dimension(room.width, room.height));
        pane.setMessage(probe);
        stackButtons(room.width);
        Dimension whole = pane.getPreferredSize();
        pane.setMessage(AdaptiveContent.message(text,
                new Dimension(2 * room.width - whole.width, 2 * room.height - whole.height)));
        // A new message creates the buttons again.
        stackButtons(room.width);
        return new FittingScrollPane(pane);
    }

    /** Puts the buttons one below another if they are wider than the room. */
    private void stackButtons(int width) {
        Container buttons = buttonArea(pane);
        Insets insets = pane.getInsets();
        if (buttons != null && buttons.getPreferredSize().width > width - insets.left - insets.right) {
            buttons.setLayout(new GridLayout(0, 1, 0, CalendarStyle.scale(6)));
        }
    }

    /** By the name that every look and feel of the JDK gives it. */
    private static Container buttonArea(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof Container nested) {
                Container found = "OptionPane.buttonArea".equals(nested.getName()) ? nested : buttonArea(nested);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
