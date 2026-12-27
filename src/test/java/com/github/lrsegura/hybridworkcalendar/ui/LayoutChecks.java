package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JScrollBar;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JViewport;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.JTextComponent;
import javax.swing.text.View;

import com.formdev.flatlaf.util.UIScale;

import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What must hold in every size, language, theme and scale (RF-24): each control is whole in each
 * of its containers, or in what a scroll pane shows by scrolling, with its whole text, and over no
 * other. All on the Event Dispatch Thread.
 */
final class LayoutChecks {

    private static final String SCALE_PROPERTY = "flatlaf.uiScale";

    private LayoutChecks() {
    }

    // ---- Scale -----------------------------------------------------------------------------

    /** Installs a theme at a scale; {@link #restoreScale} must follow the test. */
    static void install(ApplicationTheme theme, int percent) {
        System.setProperty(SCALE_PROPERTY, percent + "%");
        onEdt(() -> Appearance.install(theme));
        assertEquals(percent / 100f, UIScale.getUserScaleFactor(), 0.001f, "the scale is in use");
    }

    static String currentScale() {
        return System.getProperty(SCALE_PROPERTY);
    }

    static void restoreScale(String previous) {
        if (previous == null) {
            System.clearProperty(SCALE_PROPERTY);
        } else {
            System.setProperty(SCALE_PROPERTY, previous);
        }
        onEdt(() -> Appearance.install());
    }

    // ---- Layout ----------------------------------------------------------------------------

    /** Lays out as a window of a content area does, and requires that nothing keeps moving. */
    static void show(Container root, Dimension size) {
        root.setSize(size);
        invalidate(root);
        layOut(root);
        layOut(root);
        layOut(root);
        List<Rectangle> settled = bounds(root, new ArrayList<>());
        invalidate(root);
        layOut(root);
        assertEquals(settled, bounds(root, new ArrayList<>()), "the layout is stable");
    }

    private static void invalidate(Component component) {
        component.invalidate();
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                invalidate(child);
            }
        }
    }

    private static void layOut(Component component) {
        component.doLayout();
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                layOut(child);
            }
        }
    }

    static List<Rectangle> bounds(Container container, List<Rectangle> found) {
        for (Component child : container.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            found.add(child.getBounds());
            if (child instanceof Container nested) {
                bounds(nested, found);
            }
        }
        return found;
    }

    // ---- Checks ----------------------------------------------------------------------------

    /** Requires a component to be in view through every scroll pane around it, not only the closest one. */
    static void assertInView(Component component) {
        int viewports = 0;
        for (Container parent = component.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof JViewport viewport) {
                viewports++;
                Rectangle shown = in(viewport, component);
                assertTrue(new Rectangle(viewport.getExtentSize()).contains(shown),
                        () -> component.getClass().getSimpleName() + " " + shown + " in " + viewport.getExtentSize());
            }
        }
        assertTrue(viewports > 0, "something scrolls");
    }

    static boolean isInView(Component component) {
        try {
            assertInView(component);
            return true;
        } catch (AssertionError hidden) {
            return false;
        }
    }

    /** Requires every visible control below a component to be usable, and returns them. */
    static List<Component> assertWhole(Container root) {
        List<Component> controls = new ArrayList<>();
        collect(root, controls);
        assertTrue(!controls.isEmpty(), "something is shown");
        for (Component control : controls) {
            assertInParents(root, control);
            assertText(control);
        }
        for (Component control : controls) {
            for (Component other : controls) {
                if (control != other && page(control) == page(other)) {
                    Rectangle common = in(root, control).intersection(in(root, other));
                    assertTrue(common.isEmpty(), () -> describe(control) + " over " + describe(other));
                }
            }
        }
        return controls;
    }

    private static void collect(Component component, List<Component> controls) {
        if (!component.isVisible() || component instanceof JScrollBar) {
            return;
        }
        // The dates and the tables have their own checks: their contents are cut on purpose.
        if (component instanceof DayCell || component instanceof CompactMonthPanel || component instanceof JTable) {
            return;
        }
        if (component instanceof AbstractButton || component instanceof JSpinner || component instanceof JComboBox<?>
                || component instanceof JTextComponent
                || component instanceof JLabel label && label.getText() != null && !label.getText().isBlank()) {
            controls.add(component);
        } else if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                collect(child, controls);
            }
        }
    }

    private static void assertInParents(Container root, Component control) {
        for (Component child = control; child != root; child = child.getParent()) {
            Container parent = child.getParent();
            if (parent instanceof JViewport) {
                // What scrolls is larger than what shows it.
                continue;
            }
            assertTrue(new Rectangle(parent.getSize()).contains(child.getBounds()) && !child.getBounds().isEmpty()
                            || child instanceof JTextArea area && area.getText().isBlank(),
                    describe(control) + ": " + child.getBounds() + " in " + parent.getClass().getSimpleName()
                            + " of " + parent.getSize());
        }
    }

    private static void assertText(Component control) {
        if (control instanceof JLabel label) {
            View view = (View) label.getClientProperty(BasicHTML.propertyKey);
            if (view == null) {
                assertTrue(label.getWidth() >= label.getPreferredSize().width, describe(label) + " is cut");
            } else {
                view.setSize(label.getWidth(), 0);
                assertTrue(view.getMinimumSpan(View.X_AXIS) <= label.getWidth()
                        && view.getPreferredSpan(View.Y_AXIS) <= label.getHeight(), describe(label) + " is cut");
            }
        } else if (control instanceof AbstractButton button) {
            FontMetrics metrics = button.getFontMetrics(button.getFont());
            Insets insets = button.getInsets();
            assertTrue(button.getWidth() - insets.left - insets.right >= metrics.stringWidth(button.getText())
                    && button.getHeight() >= metrics.getHeight(), describe(button) + " is cut");
        } else if (control instanceof JTextArea area && !(area.getParent() instanceof JViewport)) {
            assertTrue(area.getHeight() >= Reflow.textHeight(area, area.getWidth()) || area.getText().isBlank(),
                    describe(area) + " is cut");
        } else if (!(control instanceof JTextArea)) {
            assertTrue(control.getHeight() >= control.getPreferredSize().height, describe(control) + " is too low");
        }
    }

    /** What a control scrolls with, or null: what scrolls passes under what does not. */
    private static Component page(Component control) {
        for (Component current = control; current != null; current = current.getParent()) {
            if (current.getParent() instanceof JViewport) {
                return current;
            }
        }
        return null;
    }

    static Rectangle in(Container root, Component component) {
        return javax.swing.SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), root);
    }

    private static String describe(Component control) {
        String text = switch (control) {
            case JLabel label -> label.getText();
            case AbstractButton button -> button.getText();
            case JTextComponent field -> field.getText();
            default -> String.valueOf(control.getAccessibleContext().getAccessibleName());
        };
        return control.getClass().getSimpleName() + " \"" + text + "\" " + control.getBounds();
    }
}
