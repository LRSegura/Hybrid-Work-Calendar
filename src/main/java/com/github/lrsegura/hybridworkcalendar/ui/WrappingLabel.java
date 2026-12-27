package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Dimension;
import java.awt.Insets;

import javax.swing.JLabel;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;

/**
 * A label that wraps instead of being cut off, which Swing does for HTML only. The text itself is
 * plain; {@link #getPlainText()} and the accessible name give it as it is.
 */
final class WrappingLabel extends JLabel implements Reflow.WidthAwareComponent {

    private String plainText = "";

    WrappingLabel(String text) {
        showText(text);
    }

    /** Shows a plain text, whatever characters it has. */
    void showText(String text) {
        plainText = text;
        setText("<html>" + text.replace("&", "&amp;").replace("<", "&lt;") + "</html>");
        getAccessibleContext().setAccessibleName(text);
    }

    String getPlainText() {
        return plainText;
    }

    @Override
    public Dimension sizeFor(int width, boolean minimum) {
        View view = (View) getClientProperty(BasicHTML.propertyKey);
        Insets insets = getInsets();
        int sides = insets.left + insets.right;
        // The width it has when it is on one line, or that of its longest word. Only the view inside
        // knows the first one: that of the label gives the width it was last laid out in.
        int widest = (int) Math.ceil(view.getView(0).getPreferredSpan(View.X_AXIS));
        int used = Math.max((int) Math.ceil(view.getMinimumSpan(View.X_AXIS)), Math.min(widest, Math.max(0, width - sides)));
        view.setSize(Math.max(1, used), 0);
        return new Dimension(used + sides, (int) Math.ceil(view.getPreferredSpan(View.Y_AXIS)) + insets.top + insets.bottom);
    }
}
