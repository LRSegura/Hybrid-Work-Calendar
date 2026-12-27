package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;

import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JScrollBar;

import com.formdev.flatlaf.util.UIScale;

/** Sizes the application's own windows for the screen they are on, and keeps them on it. */
final class WindowPlacement {

    /** The least size a dialog can be given, unless it opens smaller, before scaling. */
    private static final Dimension SMALLEST_DIALOG = new Dimension(420, 320);

    private WindowPlacement() {
    }

    /** The part of the window's screen that panels and docks leave free, or null if it is on none. */
    static Rectangle usableScreen(Window window) {
        GraphicsConfiguration configuration = window.getGraphicsConfiguration();
        if (configuration == null) {
            return null;
        }
        Rectangle screen = configuration.getBounds();
        Insets reserved = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        return new Rectangle(screen.x + reserved.left, screen.y + reserved.top,
                screen.width - reserved.left - reserved.right, screen.height - reserved.top - reserved.bottom);
    }

    /** Makes a window no larger than the usable screen, and puts it entirely on it. */
    static void keepOnScreen(Window window) {
        Rectangle usable = usableScreen(window);
        if (usable != null) {
            Rectangle bounds = within(window.getBounds(), usable);
            if (bounds.getSize().equals(window.getSize())) {
                // Setting the same size again would not be the same: a packed window keeps its
                // content whole if the title bar is known later, and one with a set size does not.
                window.setLocation(bounds.getLocation());
            } else {
                window.setBounds(bounds);
            }
        }
    }

    /**
     * Sizes a dialog for its content in the room the screen leaves inside its title bar and
     * borders, and puts it over its owner. The content adapts to less room than it asks for, so the
     * dialog can also be made smaller than it opens.
     */
    static void fit(JDialog dialog, JComponent content, Component owner) {
        dialog.pack();
        Rectangle usable = usableScreen(dialog);
        if (usable != null) {
            Dimension frame = frameOf(dialog);
            Dimension size = sizeWithin(content, inside(usable, frame));
            dialog.setSize(size.width + frame.width, size.height + frame.height);
        }
        Dimension smallest = UIScale.scale(SMALLEST_DIALOG);
        dialog.setMinimumSize(limit(smallest, new Rectangle(dialog.getSize())));
        dialog.setLocationRelativeTo(owner);
        keepOnScreen(dialog);
    }

    /** The room for the content of a dialog that has been packed: what its frame leaves of the screen. */
    static Dimension roomFor(JDialog dialog) {
        Rectangle usable = usableScreen(dialog);
        return usable == null ? new Dimension(Reflow.UNLIMITED, Reflow.UNLIMITED) : inside(usable, frameOf(dialog));
    }

    /** What the title bar and the borders add to the content. */
    private static Dimension frameOf(JDialog dialog) {
        Dimension whole = dialog.getPreferredSize();
        Dimension content = dialog.getContentPane().getPreferredSize();
        return new Dimension(whole.width - content.width, whole.height - content.height);
    }

    static Dimension inside(Rectangle usable, Dimension frame) {
        return new Dimension(usable.width - frame.width, usable.height - frame.height);
    }

    /**
     * The size of a content for the room there is: its own if it fits, or else the height it needs
     * in the width there is, with room for the scroll bar it gets when that height is not there.
     */
    static Dimension sizeWithin(JComponent content, Dimension available) {
        int width = Math.min(Reflow.naturalSize(content).width, available.width);
        int height = Reflow.sizeFor(content, width, false).height;
        if (height > available.height) {
            int scrollBar = new JScrollBar().getPreferredSize().width;
            return new Dimension(Math.min(width + scrollBar, available.width), available.height);
        }
        return new Dimension(width, height);
    }

    /** A size no larger than an area, or as it is if the area is not known. */
    static Dimension limit(Dimension size, Rectangle usable) {
        return usable == null ? size
                : new Dimension(Math.min(size.width, usable.width), Math.min(size.height, usable.height));
    }

    /** Bounds no larger than an area and entirely in it, moved as little as possible. */
    static Rectangle within(Rectangle bounds, Rectangle usable) {
        Dimension size = limit(bounds.getSize(), usable);
        int x = Math.max(usable.x, Math.min(bounds.x, usable.x + usable.width - size.width));
        int y = Math.max(usable.y, Math.min(bounds.y, usable.y + usable.height - size.height));
        return new Rectangle(new Point(x, y), size);
    }
}
