package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * The content of the main window: the settings and the toolbar, the calendar with what the vacation
 * planner shows beside it, and the legend. The calendar takes the height that is left. Where it
 * would become too narrow, what is beside it goes under the legend instead.
 *
 * <p>The minimum height is the one that still shows every week, so with less the window scrolls
 * rather than hiding any; see {@link FittingScrollPane}.
 */
final class MainLayout implements Reflow.WidthAware {

    private final Component header;
    private final Component calendar;
    private final Supplier<Dimension> calendarMinimum;
    private final IntSupplier widthBeside;
    private final Component side;
    private final Component footer;

    /**
     * @param calendarMinimum the least size of the calendar shown
     * @param widthBeside     the least width of the calendar with something beside it
     * @param side            what is beside the calendar; it takes no room while nothing in it is visible
     */
    MainLayout(Component header, Component calendar, Supplier<Dimension> calendarMinimum, IntSupplier widthBeside,
            Component side, Component footer) {
        this.header = header;
        this.calendar = calendar;
        this.calendarMinimum = calendarMinimum;
        this.widthBeside = widthBeside;
        this.side = side;
        this.footer = footer;
    }

    @Override
    public void addLayoutComponent(String name, Component component) {
        // The components are given when the layout is created.
    }

    @Override
    public void removeLayoutComponent(Component component) {
        // None is ever removed.
    }

    private int sideWidth() {
        return Reflow.sizeFor(side, Reflow.UNLIMITED, false).width;
    }

    private boolean isBeside(int width) {
        return width - sideWidth() >= widthBeside.getAsInt();
    }

    @Override
    public Dimension sizeFor(Container target, int width, boolean minimum) {
        Dimension above = Reflow.sizeFor(header, width, minimum);
        Dimension below = Reflow.sizeFor(footer, width, minimum);
        Dimension dates = minimum ? calendarMinimum.get() : calendar.getPreferredSize();
        int sideWidth = sideWidth();
        int widest = Math.max(above.width, below.width);
        int height = above.height + below.height;
        if (sideWidth == 0) {
            return new Dimension(Math.max(widest, dates.width), height + dates.height);
        }
        if (isBeside(width)) {
            return new Dimension(Math.max(widest, dates.width + sideWidth),
                    height + Math.max(dates.height, Reflow.sizeFor(side, sideWidth, minimum).height));
        }
        Dimension under = Reflow.sizeFor(side, width, false);
        return new Dimension(Math.max(widest, Math.max(dates.width, under.width)), height + dates.height + under.height);
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        return Reflow.naturalSize(target);
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        int width = Reflow.minimumWidth(target);
        return new Dimension(width, sizeFor(target, width, true).height);
    }

    @Override
    public void layoutContainer(Container target) {
        int width = target.getWidth();
        int top = Reflow.sizeFor(header, width, true).height;
        int legend = Reflow.sizeFor(footer, width, true).height;
        int sideWidth = sideWidth();
        boolean beside = sideWidth == 0 || isBeside(width);
        int under = beside ? 0 : Reflow.sizeFor(side, width, false).height;
        int middle = Math.max(calendarMinimum.get().height, target.getHeight() - top - legend - under);
        header.setBounds(0, 0, width, top);
        calendar.setBounds(0, top, beside ? width - sideWidth : width, middle);
        footer.setBounds(0, top + middle, width, legend);
        if (beside) {
            side.setBounds(width - sideWidth, top, sideWidth, middle);
        } else {
            side.setBounds(0, top + middle + legend, width, under);
        }
    }
}
