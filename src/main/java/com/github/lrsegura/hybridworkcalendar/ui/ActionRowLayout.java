package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager2;
import java.util.ArrayList;
import java.util.List;

/**
 * Groups of controls from the start of a row, and one group of actions at its end. Everything is on
 * one row if it fits. Otherwise the last groups move to a second row, next to the actions, so that
 * no group is left alone between two others; and with still less room the groups fill the rows they
 * need and the actions take one of their own. A group is one component, such as a caption with its
 * control, and is never divided; one added as {@link #WITH_PREVIOUS} stays next to the one before it
 * for as long as both fit.
 *
 * <p>The components of a row are aligned at the bottom, where the controls are.
 */
final class ActionRowLayout implements LayoutManager2, Reflow.WidthAware {

    /** The constraint of a group that belongs with the one before it. */
    static final Object WITH_PREVIOUS = new Object();
    /** The constraint of the actions. */
    static final Object ACTIONS = new Object();

    private final int gap;
    private final int rowGap;
    private final List<Component> withPrevious = new ArrayList<>();
    private Component actions;
    private int reservedActionsWidth;

    /**
     * @param gap    least space between the groups and the actions, already scaled; the groups bring
     *               the space between them
     * @param rowGap space between two rows, already scaled
     */
    ActionRowLayout(int gap, int rowGap) {
        this.gap = gap;
        this.rowGap = rowGap;
    }

    /**
     * Keeps room for the widest content the actions can have, so that the rows do not change with it.
     */
    void setReservedActionsWidth(int width) {
        reservedActionsWidth = width;
    }

    @Override
    public void addLayoutComponent(Component component, Object constraints) {
        if (constraints == ACTIONS) {
            actions = component;
        } else if (constraints == WITH_PREVIOUS) {
            withPrevious.add(component);
        } else if (constraints != null) {
            throw new IllegalArgumentException("Unknown constraint: " + constraints + ".");
        }
    }

    @Override
    public void addLayoutComponent(String name, Component component) {
        // Only for components added with a name, which says nothing here.
    }

    @Override
    public void removeLayoutComponent(Component component) {
        withPrevious.remove(component);
        if (component == actions) {
            actions = null;
        }
    }

    /** Components side by side; the actions, if they are among them, come last. */
    private record Row(List<Component> groups, boolean withActions) {
    }

    @Override
    public Dimension sizeFor(Container target, int width, boolean minimum) {
        Insets insets = target.getInsets();
        int available = Math.max(0, width - insets.left - insets.right);
        int widest = 0;
        int height = 0;
        for (Row row : rows(target, available)) {
            // A group alone on its row may wrap.
            int rowWidth = row.groups().size() == 1 ? sizeOf(row.groups().getFirst(), available).width
                    : widthOf(row.groups());
            if (row.withActions()) {
                // Alone on their row, they may wrap.
                rowWidth += row.groups().isEmpty() ? Math.min(actionsWidth(), actionsSize(available).width)
                        : gap + actionsWidth();
            }
            widest = Math.max(widest, rowWidth);
            height += (height > 0 ? rowGap : 0) + heightOf(row, available);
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
    public Dimension maximumLayoutSize(Container target) {
        return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);
    }

    @Override
    public void layoutContainer(Container target) {
        Insets insets = target.getInsets();
        int available = target.getWidth() - insets.left - insets.right;
        int y = insets.top;
        for (Row row : rows(target, available)) {
            int height = heightOf(row, available);
            int x = insets.left;
            for (Component group : row.groups()) {
                Dimension size = sizeOf(group, available);
                group.setBounds(x, y + height - size.height, size.width, size.height);
                x += size.width;
            }
            if (row.withActions()) {
                Dimension size = actionsSize(available);
                int width = Math.min(size.width, available);
                actions.setBounds(insets.left + available - width, y + height - size.height, width, size.height);
            }
            y += height + rowGap;
        }
    }

    private List<Row> rows(Container target, int available) {
        List<List<Component>> units = units(target, available);
        List<Component> all = join(units);
        boolean hasActions = actions != null && actions.isVisible();
        if (!hasActions) {
            return fill(units, available);
        }
        int beside = available - gap - actionsWidth();
        if (widthOf(all) <= beside) {
            return List.of(new Row(all, true));
        }
        for (int split = units.size() - 1; split > 0; split--) {
            List<Component> first = join(units.subList(0, split));
            List<Component> second = join(units.subList(split, units.size()));
            if (widthOf(first) <= available && widthOf(second) <= beside) {
                return List.of(new Row(first, false), new Row(second, true));
            }
        }
        List<Row> rows = new ArrayList<>(fill(units, available));
        rows.add(new Row(List.of(), true));
        return rows;
    }

    /** The visible groups, with those that belong together in one unit if it fits a row. */
    private List<List<Component>> units(Container target, int available) {
        List<List<Component>> units = new ArrayList<>();
        for (Component component : target.getComponents()) {
            if (component == actions || !component.isVisible()) {
                continue;
            }
            if (withPrevious.contains(component) && !units.isEmpty()) {
                List<Component> together = new ArrayList<>(units.getLast());
                together.add(component);
                if (widthOf(together) <= available) {
                    units.set(units.size() - 1, together);
                    continue;
                }
            }
            units.add(List.of(component));
        }
        return units;
    }

    private static List<Row> fill(List<List<Component>> units, int available) {
        List<Row> rows = new ArrayList<>();
        List<Component> row = new ArrayList<>();
        for (List<Component> unit : units) {
            if (!row.isEmpty() && widthOf(row) + widthOf(unit) > available) {
                rows.add(new Row(row, false));
                row = new ArrayList<>();
            }
            row.addAll(unit);
        }
        if (!row.isEmpty()) {
            rows.add(new Row(row, false));
        }
        return rows;
    }

    private static List<Component> join(List<List<Component>> units) {
        return units.stream().flatMap(List::stream).toList();
    }

    private static int widthOf(List<Component> groups) {
        return groups.stream().mapToInt(ActionRowLayout::naturalWidth).sum();
    }

    /** The width of the actions side by side, with what is reserved for them. */
    private int actionsWidth() {
        return Math.max(reservedActionsWidth, naturalWidth(actions));
    }

    private Dimension actionsSize(int available) {
        return sizeOf(actions, available);
    }

    /** Without wrapping, whatever width the group has now. */
    private static int naturalWidth(Component group) {
        return Reflow.sizeFor(group, Reflow.UNLIMITED, false).width;
    }

    /** The size of a group on one line, or wrapped in the width there is if it can. */
    private static Dimension sizeOf(Component group, int available) {
        int width = Math.min(naturalWidth(group), available);
        Dimension size = Reflow.sizeFor(group, width, false);
        return new Dimension(Math.max(width, size.width), size.height);
    }

    private int heightOf(Row row, int available) {
        int height = row.groups().stream().mapToInt(group -> sizeOf(group, available).height).max().orElse(0);
        return row.withActions() ? Math.max(height, actionsSize(available).height) : height;
    }

    @Override
    public float getLayoutAlignmentX(Container target) {
        return 0;
    }

    @Override
    public float getLayoutAlignmentY(Container target) {
        return 0;
    }

    @Override
    public void invalidateLayout(Container target) {
        // Nothing is kept: the rows depend on the width as well as on the components.
    }
}
