package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;

/** Keeps the application's own dialogs on the screen they are on. */
final class WindowPlacement {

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
        if (usable == null) {
            return;
        }
        Dimension size = window.getSize();
        size.width = Math.min(size.width, usable.width);
        size.height = Math.min(size.height, usable.height);
        window.setSize(size);
        Point location = window.getLocation();
        location.x = Math.max(usable.x, Math.min(location.x, usable.x + usable.width - size.width));
        location.y = Math.max(usable.y, Math.min(location.y, usable.y + usable.height - size.height));
        window.setLocation(location);
    }
}
