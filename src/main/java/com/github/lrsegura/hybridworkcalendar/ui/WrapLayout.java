package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;

import javax.swing.SwingUtilities;

/**
 * A {@link FlowLayout} whose preferred size accounts for wrapping. {@code FlowLayout} already
 * places components on several rows when they do not fit, but it reports the size of a single
 * row, so the parent gives it the height of one row and the other rows are cut off. This layout
 * reports the height needed for the width the container actually has.
 *
 * <p>A container learns its new width only when it is laid out, after its parent has already
 * asked for its preferred size. When the number of rows changes because of that, the container is
 * revalidated once more so that the parent can make room.
 */
final class WrapLayout extends FlowLayout implements Reflow.WidthAware {

    /** Height last reported as the preferred height, or -1 before the first request. */
    private int reportedHeight = -1;

    WrapLayout(int align, int horizontalGap, int verticalGap) {
        super(align, horizontalGap, verticalGap);
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        Dimension size = layoutSize(target, true);
        reportedHeight = size.height;
        return size;
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        return layoutSize(target, false);
    }

    @Override
    public void layoutContainer(Container target) {
        place(target);
        if (reportedHeight >= 0 && layoutSize(target, true).height != reportedHeight) {
            // Once: a parent that asks sizeFor instead would never report another height.
            reportedHeight = -1;
            SwingUtilities.invokeLater(target::revalidate);
        }
    }

    /** The preferred size in a given width, whatever width the container has now. */
    @Override
    public Dimension sizeFor(Container target, int width, boolean minimum) {
        return layoutSize(target, true, width);
    }

    private Dimension layoutSize(Container target, boolean preferred) {
        return layoutSize(target, preferred, availableWidth(target));
    }

    private Dimension layoutSize(Container target, boolean preferred, int totalWidth) {
        synchronized (target.getTreeLock()) {
            Insets insets = target.getInsets();
            int horizontalSpace = insets.left + insets.right + getHgap() * 2;
            int availableWidth = totalWidth - horizontalSpace;

            int width = 0;
            int height = 0;
            for (List<Component> row : rows(target, preferred, availableWidth)) {
                width = Math.max(width, rowWidth(row, preferred));
                height += (height > 0 ? getVgap() : 0) + rowHeight(row, preferred);
            }
            return new Dimension(width + horizontalSpace, height + insets.top + insets.bottom + getVgap() * 2);
        }
    }

    /**
     * Not that of {@link FlowLayout}, which leaves out the gap when it decides whether a component
     * still fits: the last one of a row could be cut, in a height for one row more.
     */
    private void place(Container target) {
        synchronized (target.getTreeLock()) {
            Insets insets = target.getInsets();
            int available = target.getWidth() - insets.left - insets.right - getHgap() * 2;
            int y = insets.top + getVgap();
            for (List<Component> row : rows(target, true, available)) {
                int spare = Math.max(0, available - rowWidth(row, true));
                int x = insets.left + getHgap() + (getAlignment() == TRAILING ? spare : 0);
                int height = rowHeight(row, true);
                for (Component component : row) {
                    Dimension size = component.getPreferredSize();
                    // One that is wider than any row is only as wide as the row.
                    int width = Math.min(size.width, Math.max(0, available));
                    component.setBounds(x, y + (height - size.height) / 2, width, size.height);
                    x += width + getHgap();
                }
                y += height + getVgap();
            }
        }
    }

    private List<List<Component>> rows(Container target, boolean preferred, int availableWidth) {
        List<List<Component>> rows = new ArrayList<>();
        List<Component> row = new ArrayList<>();
        for (Component component : target.getComponents()) {
            if (!component.isVisible()) {
                continue;
            }
            row.add(component);
            if (row.size() > 1 && rowWidth(row, preferred) > availableWidth) {
                row.removeLast();
                rows.add(row);
                row = new ArrayList<>(List.of(component));
            }
        }
        if (!row.isEmpty()) {
            rows.add(row);
        }
        return rows;
    }

    private int rowWidth(List<Component> row, boolean preferred) {
        return row.stream().mapToInt(component -> size(component, preferred).width).sum() + getHgap() * (row.size() - 1);
    }

    private static int rowHeight(List<Component> row, boolean preferred) {
        return row.stream().mapToInt(component -> size(component, preferred).height).max().orElse(0);
    }

    private static Dimension size(Component component, boolean preferred) {
        return preferred ? component.getPreferredSize() : component.getMinimumSize();
    }

    /** Width of the container, or of its closest ancestor that already has one. */
    static int availableWidth(Container target) {
        for (Container container = target; container != null; container = container.getParent()) {
            if (container.getWidth() > 0) {
                return container.getWidth();
            }
        }
        return Integer.MAX_VALUE;
    }
}
