package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;

import javax.swing.JTextArea;
import javax.swing.text.View;

import com.formdev.flatlaf.util.UIScale;

/**
 * The size of a component for a given width (RF-24). Swing asks a component for one preferred size,
 * whatever width it will get, so what wraps reports the height of another width until it is laid
 * out again. Here the height follows from the width before anything is laid out, which gives the
 * final layout at once, without revalidating.
 */
final class Reflow {

    /** More than any screen, for the size without a limit; small enough to add to. */
    static final int UNLIMITED = Short.MAX_VALUE;

    private Reflow() {
    }

    /** A layout whose height depends on its width. */
    interface WidthAware extends LayoutManager {

        /**
         * The size of a container for a width.
         *
         * @param width   the width available: {@link #UNLIMITED} gives the width without wrapping,
         *                and 0 that of the widest part that cannot be divided
         * @param minimum whether parts that can be shortened, such as a table, count at their minimum
         * @return the width used, which may be larger than the one available, and the height needed
         */
        Dimension sizeFor(Container target, int width, boolean minimum);
    }

    /** A component whose height depends on its width by itself, rather than by its layout. */
    interface WidthAwareComponent {

        Dimension sizeFor(int width, boolean minimum);
    }

    /** The size of a component for a width; an invisible one takes no room. */
    static Dimension sizeFor(Component component, int width, boolean minimum) {
        if (!component.isVisible()) {
            return new Dimension();
        }
        if (component instanceof WidthAwareComponent aware) {
            return aware.sizeFor(width, minimum);
        }
        if (component instanceof JTextArea text && text.getLineWrap() && !text.isPreferredSizeSet()) {
            return new Dimension(0, textHeight(text, width));
        }
        if (component instanceof Container container && container.getLayout() instanceof WidthAware layout) {
            return layout.sizeFor(container, width, minimum);
        }
        return minimum && component.isMinimumSizeSet() ? component.getMinimumSize() : component.getPreferredSize();
    }

    /** The height of a text wrapped at a width, and at least its rows. It asks for no width. */
    static int textHeight(JTextArea text, int width) {
        Insets insets = text.getInsets();
        View root = text.getUI().getRootView(text);
        // A little narrower, as the text area keeps room for its caret: a line that only just fits
        // here would otherwise wrap there, and the last one would be cut off.
        root.setSize(Math.max(1, width - insets.left - insets.right - UIScale.scale(2)), 0);
        int lines = (int) Math.ceil(root.getPreferredSpan(View.Y_AXIS));
        int rows = Math.max(1, text.getRows()) * text.getFontMetrics(text.getFont()).getHeight();
        return Math.max(lines, rows) + insets.top + insets.bottom;
    }

    /** The widest part of a component that cannot be divided. */
    static int minimumWidth(Component component) {
        return sizeFor(component, 0, true).width;
    }

    /** The size without wrapping anything. */
    static Dimension naturalSize(Component component) {
        int width = sizeFor(component, UNLIMITED, false).width;
        return new Dimension(width, sizeFor(component, width, false).height);
    }
}
