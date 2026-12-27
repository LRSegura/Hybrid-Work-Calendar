package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;

import javax.swing.JRootPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;

/**
 * Scrolls what the keyboard reaches into view (RF-24). Swing stops at the closest scroll pane,
 * which may itself be out of view in the one around it; here every one of them scrolls, from the
 * inside out and only as far as needed.
 */
final class Reveal {

    private Reveal() {
    }

    /** A component that has the keyboard focus for one of its parts, such as a date. */
    interface FocusedPart {

        /** The bounds of that part in the component, or null if it has none. */
        Rectangle getFocusedPart();
    }

    /** Shows a whole component, or as much of it as there is room for. */
    static void show(Component component) {
        show(component, new Rectangle(component.getSize()));
    }

    /** Shows an area of a component through every scroll pane around it. */
    static void show(Component component, Rectangle area) {
        JRootPane window = SwingUtilities.getRootPane(component);
        if (window != null) {
            // Where things are now, after a change of the texts or of what is shown.
            window.validate();
        }
        Rectangle target = new Rectangle(area);
        Component child = component;
        for (Container parent = child.getParent(); parent != null; parent = parent.getParent()) {
            target.translate(child.getX(), child.getY());
            if (parent instanceof JViewport viewport) {
                int x = child.getX();
                int y = child.getY();
                viewport.scrollRectToVisible(new Rectangle(target));
                target.translate(child.getX() - x, child.getY() - y);
                // What is still outside, of something larger than the room, is not to be shown further out.
                Rectangle visible = target.intersection(new Rectangle(viewport.getSize()));
                target = visible.isEmpty() ? new Rectangle(viewport.getSize()) : visible;
            }
            child = parent;
        }
    }

    /** Shows the part of a component that the keyboard acts on. */
    static void showFocused(Component component) {
        show(component, focusedPart(component));
    }

    private static Rectangle focusedPart(Component component) {
        Rectangle part = switch (component) {
            case FocusedPart parts -> parts.getFocusedPart();
            case JTable table -> focusedCell(table);
            case JTextArea text -> caret(text);
            default -> null;
        };
        return part == null ? new Rectangle(component.getSize()) : part;
    }

    /** The cell with the focus, or the first row in view. */
    private static Rectangle focusedCell(JTable table) {
        int row = table.getSelectionModel().getLeadSelectionIndex();
        if (row >= 0 && row < table.getRowCount()) {
            int column = table.getColumnModel().getSelectionModel().getLeadSelectionIndex();
            return table.getCellRect(row, Math.clamp(column, 0, Math.max(0, table.getColumnCount() - 1)), true);
        }
        Rectangle visible = table.getVisibleRect();
        return new Rectangle(visible.x, visible.y, visible.width, table.getRowHeight());
    }

    private static Rectangle caret(JTextArea text) {
        try {
            Rectangle2D caret = text.modelToView2D(text.getCaretPosition());
            return caret == null ? null : caret.getBounds();
        } catch (BadLocationException exception) {
            // The caret is always in the text; without a place, the text area itself is shown.
            return null;
        }
    }
}
