package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager2;
import java.util.HashSet;
import java.util.Set;

/**
 * Components one below another, each as wide as the container and as high as it needs to be in that
 * width. At most one visible at a time is added as {@link #FLEXIBLE}: it takes the height that is
 * left, and can be shortened down to its minimum.
 */
final class StackLayout implements LayoutManager2, Reflow.WidthAware {

    /** The constraint of the component that takes the height that is left. */
    static final Object FLEXIBLE = new Object();

    private final int gap;
    private final Set<Component> flexible = new HashSet<>();

    /** @param gap space between two components, already scaled */
    StackLayout(int gap) {
        this.gap = gap;
    }

    @Override
    public void addLayoutComponent(Component component, Object constraints) {
        if (constraints == FLEXIBLE) {
            flexible.add(component);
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
        flexible.remove(component);
    }

    @Override
    public Dimension sizeFor(Container target, int width, boolean minimum) {
        Insets insets = target.getInsets();
        int sides = insets.left + insets.right;
        int widest = 0;
        int height = 0;
        for (Component component : target.getComponents()) {
            if (component.isVisible()) {
                Dimension size = Reflow.sizeFor(component, Math.max(0, width - sides), minimum);
                widest = Math.max(widest, size.width);
                height += (height > 0 ? gap : 0) + size.height;
            }
        }
        return new Dimension(widest + sides, height + insets.top + insets.bottom);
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
    public Dimension maximumLayoutSize(Container target) {
        return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);
    }

    @Override
    public void layoutContainer(Container target) {
        Insets insets = target.getInsets();
        int width = target.getWidth() - insets.left - insets.right;
        int spare = target.getHeight() - sizeFor(target, target.getWidth(), false).height;
        int y = insets.top;
        for (Component component : target.getComponents()) {
            if (component.isVisible()) {
                int height = Reflow.sizeFor(component, width, false).height;
                if (flexible.contains(component)) {
                    height = Math.max(height + spare, Reflow.sizeFor(component, width, true).height);
                }
                component.setBounds(insets.left, y, width, height);
                y += height + gap;
            }
        }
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
        // Nothing is kept: the sizes depend on the width as well as on the components.
    }
}
