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
 * Lays out the entries of the legend in as few rows as they fit in, without leaving one entry alone
 * on a row if another division avoids it. The second group starts a row if each row still has its
 * worth of entries; otherwise the rows are the closest in width.
 *
 * <p>Like {@link WrapLayout}, it reports the height that the width of the container needs, and
 * revalidates once more when a new width changes it.
 */
final class LegendLayout implements LayoutManager, Reflow.WidthAware {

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
        return sizeFor(target, WrapLayout.availableWidth(target), false);
    }

    @Override
    public Dimension sizeFor(Container target, int totalWidth, boolean minimum) {
        synchronized (target.getTreeLock()) {
            Insets insets = target.getInsets();
            int width = 0;
            int height = 0;
            for (List<Component> row : rows(target, totalWidth)) {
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
        return rows(target, WrapLayout.availableWidth(target));
    }

    private List<List<Component>> rows(Container target, int totalWidth) {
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
        return rows(entries, totalWidth - insets.left - insets.right);
    }

    /**
     * The rows that fit a width: as few as possible, then with as few entries alone on one, then
     * with a row that starts with the second group, and then of the most even widths.
     */
    private List<List<Component>> rows(List<Component> entries, int available) {
        // Every way to divide a few entries: a bit for each entry after which a row ends.
        List<List<Component>> best = null;
        long bestCost = Long.MAX_VALUE;
        for (int breaks = 0; breaks < 1 << entries.size() - 1; breaks++) {
            List<List<Component>> rows = new ArrayList<>();
            int start = 0;
            for (int end = 1; end <= entries.size(); end++) {
                if (end == entries.size() || (breaks & 1 << end - 1) != 0) {
                    rows.add(entries.subList(start, end));
                    start = end;
                }
            }
            long cost = cost(rows, available);
            if (cost < bestCost) {
                best = rows;
                bestCost = cost;
            }
        }
        return best;
    }

    private long cost(List<List<Component>> rows, int available) {
        int widest = 0;
        int tooWide = 0;
        int leftovers = 0;
        boolean groupsApart = false;
        Component previous = null;
        for (List<Component> row : rows) {
            int width = width(row);
            widest = Math.max(widest, width);
            // An entry wider than the row has nowhere else to go.
            tooWide += width > available && row.size() > 1 ? 1 : 0;
            leftovers += row.size() < MIN_ROW_ENTRIES ? 1 : 0;
            groupsApart |= previous != null && secondGroup.test(row.getFirst()) && !secondGroup.test(previous);
            previous = row.getLast();
        }
        return ((tooWide * 100L + rows.size()) * 100 + (rows.size() > 1 ? leftovers : 0)) * 1_000_000
                + (groupsApart || rows.size() == 1 ? 0 : 500_000) + Math.min(widest, 499_999);
    }

    private int width(List<Component> row) {
        return row.stream().mapToInt(entry -> entry.getPreferredSize().width).sum() + horizontalGap * (row.size() - 1);
    }

    private static int height(List<Component> row) {
        return row.stream().mapToInt(entry -> entry.getPreferredSize().height).max().orElse(0);
    }
}
