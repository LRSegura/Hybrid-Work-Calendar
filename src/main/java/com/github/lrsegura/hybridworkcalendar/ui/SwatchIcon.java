package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.Objects;

import com.formdev.flatlaf.icons.FlatAbstractIcon;

/**
 * Small rounded square sample of a calendar style, used by the legend. FlatLaf scales it for
 * the display.
 */
final class SwatchIcon extends FlatAbstractIcon {

    private static final int SIZE = 16;
    private static final float ARC = 4f;

    private final Color fill;
    private final Color outline;
    private final float outlineWidth;

    SwatchIcon(Color fill, Color outline, float outlineWidth) {
        super(SIZE, SIZE, null);
        this.fill = Objects.requireNonNull(fill, "Fill must not be null.");
        this.outline = Objects.requireNonNull(outline, "Outline must not be null.");
        this.outlineWidth = outlineWidth;
    }

    Color getFill() {
        return fill;
    }

    Color getOutline() {
        return outline;
    }

    @Override
    protected void paintIcon(Component component, Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        // The outline is drawn inside the square, so a thicker outline does not make it larger.
        float half = outlineWidth / 2f;
        RoundRectangle2D square = new RoundRectangle2D.Float(half, half, SIZE - outlineWidth, SIZE - outlineWidth, ARC, ARC);
        graphics.setColor(fill);
        graphics.fill(square);
        graphics.setColor(outline);
        graphics.setStroke(new BasicStroke(outlineWidth));
        graphics.draw(square);
    }
}
