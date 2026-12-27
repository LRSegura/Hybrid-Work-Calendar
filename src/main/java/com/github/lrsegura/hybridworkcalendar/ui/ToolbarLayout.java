package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.util.Arrays;
import java.util.List;

/**
 * The four groups of the navigation toolbar, in the order they are added: the planning mode, the
 * period between its arrows, the calendar view, and Today. On one row, the period is in the center
 * of the toolbar and the others at its sides. Without room for that, whole groups move: first the
 * period and Today to a second row, under the two selectors, and then each selector to its own row.
 */
final class ToolbarLayout implements Reflow.WidthAware {

    private static final int GROUPS = 4;

    private final int gap;
    private final int rowGap;

    /**
     * @param gap    least space between two groups, already scaled
     * @param rowGap space between two rows, already scaled
     */
    ToolbarLayout(int gap, int rowGap) {
        this.gap = gap;
        this.rowGap = rowGap;
    }

    @Override
    public void addLayoutComponent(String name, Component component) {
        // The order of the components says which group each one is.
    }

    @Override
    public void removeLayoutComponent(Component component) {
        // Nothing is kept about the components.
    }

    /** One row: what is at its start, its center and its end, any of them possibly missing. */
    private record Row(Component start, Component center, List<Component> end) {

        List<Component> components() {
            return java.util.stream.Stream.concat(java.util.stream.Stream.of(start, center).filter(group -> group != null),
                    end.stream()).toList();
        }
    }

    private List<Row> rows(Container target, int available) {
        Component[] groups = target.getComponents();
        if (groups.length != GROUPS) {
            throw new IllegalStateException("The toolbar has " + GROUPS + " groups, but there were " + groups.length + ".");
        }
        Component mode = groups[0];
        Component period = groups[1];
        Component view = groups[2];
        Component today = groups[3];
        int side = Math.max(width(mode), width(view, today));
        if (2 * (side + gap) + width(period) <= available) {
            return List.of(new Row(mode, period, List.of(view, today)));
        }
        if (width(mode, view) <= available && width(period, today) <= available) {
            return List.of(new Row(mode, null, List.of(view)), new Row(null, period, List.of(today)));
        }
        return List.of(new Row(mode, null, List.of()), new Row(view, null, List.of(today)),
                new Row(null, period, List.of()));
    }

    private int width(Component... groups) {
        return Arrays.stream(groups).mapToInt(group -> group.getPreferredSize().width).sum() + gap * (groups.length - 1);
    }

    private static int height(Row row) {
        return row.components().stream().mapToInt(group -> group.getPreferredSize().height).max().orElse(0);
    }

    @Override
    public Dimension sizeFor(Container target, int width, boolean minimum) {
        Insets insets = target.getInsets();
        List<Row> rows = rows(target, width - insets.left - insets.right);
        int widest = 0;
        int height = rowGap * (rows.size() - 1);
        for (Row row : rows) {
            widest = Math.max(widest, width(row.components().toArray(Component[]::new)));
            height += height(row);
        }
        return new Dimension(widest + insets.left + insets.right, height + insets.top + insets.bottom);
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        return sizeFor(target, target.getWidth() > 0 ? target.getWidth() : Reflow.UNLIMITED, false);
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        return sizeFor(target, 0, true);
    }

    @Override
    public void layoutContainer(Container target) {
        Insets insets = target.getInsets();
        int available = target.getWidth() - insets.left - insets.right;
        int y = insets.top;
        for (Row row : rows(target, available)) {
            int height = height(row);
            int right = insets.left + available;
            for (Component group : row.end().reversed()) {
                place(group, right - group.getPreferredSize().width, y, height);
                right = group.getX() - gap;
            }
            if (row.start() != null) {
                place(row.start(), insets.left, y, height);
            }
            if (row.center() != null) {
                // In the center of the toolbar, or as near as what is beside it allows.
                int width = row.center().getPreferredSize().width;
                int centered = insets.left + (available - width) / 2;
                place(row.center(), Math.max(insets.left, Math.min(centered, right - width)), y, height);
            }
            y += height + rowGap;
        }
    }

    private static void place(Component group, int x, int y, int rowHeight) {
        Dimension size = group.getPreferredSize();
        group.setBounds(x, y + (rowHeight - size.height) / 2, size.width, size.height);
    }
}
