package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;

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
final class WrapLayout extends FlowLayout {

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
        super.layoutContainer(target);
        if (reportedHeight >= 0 && layoutSize(target, true).height != reportedHeight) {
            SwingUtilities.invokeLater(target::revalidate);
        }
    }

    /** The preferred size in a given width, whatever width the container has now. */
    Dimension preferredSize(Container target, int width) {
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
            int rowWidth = 0;
            int rowHeight = 0;
            for (Component component : target.getComponents()) {
                if (!component.isVisible()) {
                    continue;
                }
                Dimension size = preferred ? component.getPreferredSize() : component.getMinimumSize();
                if (rowWidth > 0 && rowWidth + getHgap() + size.width > availableWidth) {
                    width = Math.max(width, rowWidth);
                    height += (height > 0 ? getVgap() : 0) + rowHeight;
                    rowWidth = 0;
                    rowHeight = 0;
                }
                rowWidth += (rowWidth > 0 ? getHgap() : 0) + size.width;
                rowHeight = Math.max(rowHeight, size.height);
            }
            width = Math.max(width, rowWidth);
            height += (height > 0 && rowHeight > 0 ? getVgap() : 0) + rowHeight;
            return new Dimension(width + horizontalSpace, height + insets.top + insets.bottom + getVgap() * 2);
        }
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
