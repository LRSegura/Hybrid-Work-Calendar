package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.util.Objects;

import com.formdev.flatlaf.icons.FlatAbstractIcon;

/**
 * Small filled circle that tells at a glance whether a cycle is active. FlatLaf scales it for
 * the display.
 */
final class IndicatorIcon extends FlatAbstractIcon {

    private static final int SIZE = 8;

    IndicatorIcon(Color color) {
        super(SIZE, SIZE, Objects.requireNonNull(color, "Color must not be null."));
    }

    Color getColor() {
        return color;
    }

    @Override
    protected void paintIcon(Component component, Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(color);
        graphics.fill(new Ellipse2D.Float(0, 0, SIZE, SIZE));
    }
}
