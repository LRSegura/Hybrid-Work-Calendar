package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.Objects;

import javax.swing.UIManager;

import com.formdev.flatlaf.icons.FlatAbstractIcon;

/**
 * Chevron pointing left or right, drawn with Java2D for the month navigation buttons.
 * FlatLaf scales it for the display, so it stays sharp at every scale factor. Its color comes
 * from the theme, so a new icon is set when the theme changes.
 */
final class ChevronIcon extends FlatAbstractIcon {

    /** Direction the chevron points to. */
    enum Direction {
        LEFT, RIGHT
    }

    private static final int SIZE = 16;
    private static final float STROKE_WIDTH = 2f;

    private final Direction direction;

    ChevronIcon(Direction direction, Color color) {
        super(SIZE, SIZE, Objects.requireNonNull(color, "Color must not be null."));
        this.direction = Objects.requireNonNull(direction, "Direction must not be null.");
    }

    Direction getDirection() {
        return direction;
    }

    Color getColor() {
        return color;
    }

    @Override
    protected void paintIcon(Component component, Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        boolean enabled = component == null || component.isEnabled();
        graphics.setColor(enabled ? color : UIManager.getColor("Button.disabledText"));
        graphics.setStroke(new BasicStroke(STROKE_WIDTH, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        // The point sits at the side the chevron points to, centered vertically.
        float tip = direction == Direction.LEFT ? 6f : 10f;
        float tail = direction == Direction.LEFT ? 10f : 6f;
        Path2D chevron = new Path2D.Float();
        chevron.moveTo(tail, 4f);
        chevron.lineTo(tip, 8f);
        chevron.lineTo(tail, 12f);
        graphics.draw(chevron);
    }
}
