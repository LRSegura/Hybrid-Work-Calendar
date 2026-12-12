package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.Objects;

import javax.swing.Icon;

/**
 * Small square sample of a calendar style, used by the legend.
 */
final class SwatchIcon implements Icon {

    private static final int SIZE = 16;

    private final Color fill;
    private final Color outline;
    private final int outlineWidth;

    SwatchIcon(Color fill, Color outline, int outlineWidth) {
        this.fill = Objects.requireNonNull(fill, "Fill must not be null.");
        this.outline = Objects.requireNonNull(outline, "Outline must not be null.");
        this.outlineWidth = outlineWidth;
    }

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D swatch = (Graphics2D) graphics.create();
        try {
            swatch.setColor(fill);
            swatch.fillRect(x, y, SIZE, SIZE);
            swatch.setColor(outline);
            swatch.setStroke(new BasicStroke(outlineWidth));
            int half = outlineWidth / 2;
            swatch.drawRect(x + half, y + half, SIZE - outlineWidth, SIZE - outlineWidth);
        } finally {
            swatch.dispose();
        }
    }

    @Override
    public int getIconWidth() {
        return SIZE;
    }

    @Override
    public int getIconHeight() {
        return SIZE;
    }
}
