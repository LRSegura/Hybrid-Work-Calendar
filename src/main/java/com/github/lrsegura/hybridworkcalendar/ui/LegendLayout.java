package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

import javax.swing.SwingUtilities;

/**
 * Lays out the entries of the legend in one row when they fit. When they do not, it uses two rows
 * instead of leaving the last entry alone on the second one: the first group and the second group
 * if each has a row's worth of entries, or otherwise the two rows closest in width. Only a width that
 * two rows cannot fit fills as many rows as needed.
 *
 * <p>Like {@link WrapLayout}, it reports the height that the width of the container needs, and
 * revalidates once more when a new width changes it.
 */
final class LegendLayout implements LayoutManager {

    /** A row with fewer entries looks like a leftover of the other one. */
    private static final int MIN_ROW_ENTRIES = 2;

    private final int horizontalGap;
    private final int verticalGap;
    private final Predicate<Component> secondGroup;
    /** Height last reported as the preferred height, or -1 before the first request. */
    private int reportedHeight = -1;

    /**
     * Creates the layout.
     *
     * @param secondGroup whether an entry belongs to the second group, whose entries come last
     */
    LegendLayout(int horizontalGap, int verticalGap, Predicate<Component> secondGroup) {
        this.horizontalGap = horizontalGap;
        this.verticalGap = verticalGap;
        this.secondGroup = Objects.requireNonNull(secondGroup, "Group must not be null.");
    }

    @Override
    public void addLayoutComponent(String name, Component component) {
        // The components need no constraints.
    }

    @Override
    public void removeLayoutComponent(Component component) {
        // Nothing is kept about the components.
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        Dimension size = size(target);
        reportedHeight = size.height;
        return size;
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        return size(target);
    }

    private Dimension size(Container target) {
        synchronized (target.getTreeLock()) {
            Insets insets = target.getInsets();
            int width = 0;
            int height = 0;
            for (List<Component> row : rows(target)) {
                width = Math.max(width, width(row));
                height += (height > 0 ? verticalGap : 0) + height(row);
            }
            return new Dimension(width + insets.left + insets.right, height + insets.top + insets.bottom);
        }
    }

    @Override
    public void layoutContainer(Container target) {
        synchronized (target.getTreeLock()) {
            Insets insets = target.getInsets();
            int y = insets.top;
            for (List<Component> row : rows(target)) {
                int x = insets.left;
                int height = height(row);
                for (Component entry : row) {
                    Dimension size = entry.getPreferredSize();
                    entry.setBounds(x, y + (height - size.height) / 2, size.width, size.height);
                    x += size.width + horizontalGap;
                }
                y += height + verticalGap;
            }
        }
        if (reportedHeight >= 0 && size(target).height != reportedHeight) {
            SwingUtilities.invokeLater(target::revalidate);
        }
    }

    private List<List<Component>> rows(Container target) {
        List<Component> entries = new ArrayList<>();
        for (Component component : target.getComponents()) {
            if (component.isVisible()) {
                entries.add(component);
            }
        }
        if (entries.isEmpty()) {
            return List.of();
        }
        Insets insets = target.getInsets();
        int available = WrapLayout.availableWidth(target) - insets.left - insets.right;
        if (width(entries) <= available) {
            return List.of(entries);
        }
        int split = split(entries, available);
        return split > 0 ? List.of(entries.subList(0, split), entries.subList(split, entries.size()))
                : fill(entries, available);
    }

    /** The first entry of the second of two rows, or 0 if two rows do not fit. */
    private int split(List<Component> entries, int available) {
        int best = 0;
        int bestWidth = Integer.MAX_VALUE;
        boolean bestIsFull = false;
        for (int split = 1; split < entries.size(); split++) {
            int width = Math.max(width(entries.subList(0, split)), width(entries.subList(split, entries.size())));
            if (width > available) {
                continue;
            }
            boolean full = Math.min(split, entries.size() - split) >= MIN_ROW_ENTRIES;
            if (full && secondGroup.test(entries.get(split)) && !secondGroup.test(entries.get(split - 1))) {
                return split;
            }
            if (full && !bestIsFull || full == bestIsFull && width < bestWidth) {
                best = split;
                bestWidth = width;
                bestIsFull = full;
            }
        }
        return best;
    }

    /** Fills one row after another. */
    private List<List<Component>> fill(List<Component> entries, int available) {
        List<List<Component>> rows = new ArrayList<>();
        int start = 0;
        for (int end = 1; end <= entries.size(); end++) {
            if (end == entries.size() || width(entries.subList(start, end + 1)) > available) {
                rows.add(entries.subList(start, end));
                start = end;
            }
        }
        return rows;
    }

    private int width(List<Component> row) {
        return row.stream().mapToInt(entry -> entry.getPreferredSize().width).sum() + horizontalGap * (row.size() - 1);
    }

    private static int height(List<Component> row) {
        return row.stream().mapToInt(entry -> entry.getPreferredSize().height).max().orElse(0);
    }
}
