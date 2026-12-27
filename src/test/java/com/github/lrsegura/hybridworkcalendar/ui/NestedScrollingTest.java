package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.DefaultKeyboardFocusManager;
import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the keyboard reaches is scrolled into view through every scroll pane around it (RF-24), also
 * where an inner one is larger than what the outer one shows.
 */
@ExtendWith(FlatLafExtension.class)
class NestedScrollingTest {

    private final JButton early = new JButton("Early");
    private final JButton late = new JButton("Late");
    private FittingScrollPane outer;
    private JScrollPane inner;

    /** An inner viewport higher and wider than the outer one, below a header that fills it. */
    @BeforeEach
    void open() {
        onEdt(() -> {
            JPanel page = new JPanel(null);
            page.setPreferredSize(new Dimension(1500, 1400));
            early.setBounds(20, 10, 90, 30);
            late.setBounds(1300, 1200, 90, 30);
            page.add(early);
            page.add(late);
            inner = new JScrollPane(page);
            inner.setPreferredSize(new Dimension(900, 500));
            JPanel header = new JPanel();
            header.setPreferredSize(new Dimension(100, 400));
            outer = new FittingScrollPane(AdaptiveContent.stack(0, null, header, inner));
            LayoutChecks.show(outer, new Dimension(780, 400));
        });
    }

    @Test
    @DisplayName("A control outside both is in view in both, and going back too, on both axes")
    void bothScroll() {
        onEdt(() -> {
            assertTrue(inner.getViewport().getHeight() > outer.getViewport().getHeight(), "a larger one inside");
            for (JButton target : new JButton[] {late, early, late}) {
                assertFalse(LayoutChecks.isInView(target));
                outer.scrollTo(target);
                LayoutChecks.assertInView(target);
            }
            assertTrue(outer.getHorizontalScrollBar().getValue() > 0 && inner.getHorizontalScrollBar().getValue() > 0);
        });
    }

    @Test
    @DisplayName("What is in view already moves nothing")
    void noJitter() {
        onEdt(() -> {
            outer.scrollTo(late);
            Point outside = outer.getViewport().getViewPosition();
            Point inside = inner.getViewport().getViewPosition();
            outer.scrollTo(late);
            assertEquals(outside, outer.getViewport().getViewPosition());
            assertEquals(inside, inner.getViewport().getViewPosition());
        });
    }

    @Test
    @DisplayName("Of a component larger than the room, a part is shown rather than nothing")
    void largerThanTheRoom() {
        onEdt(() -> {
            Component page = inner.getViewport().getView();
            outer.scrollTo(page);
            Rectangle shown = LayoutChecks.in(outer.getViewport(), inner);
            assertTrue(shown.y <= 0 && shown.y + shown.height >= outer.getViewport().getHeight(), shown.toString());
        });
    }

    @Test
    @DisplayName("The keyboard scrolls to what it reaches; a click, and a window that is activated, do not")
    void focus() {
        onEdt(() -> {
            for (FocusEvent.Cause cause : new FocusEvent.Cause[] {FocusEvent.Cause.MOUSE_EVENT, FocusEvent.Cause.ACTIVATION}) {
                gainFocus(late, cause);
                assertFalse(LayoutChecks.isInView(late));
                assertEquals(new Point(), outer.getViewport().getViewPosition());
                assertEquals(new Point(), inner.getViewport().getViewPosition());
            }
            for (JButton target : new JButton[] {late, early}) {
                gainFocus(target, FocusEvent.Cause.TRAVERSAL_FORWARD);
                LayoutChecks.assertInView(target);
            }
        });
    }

    private static void gainFocus(Component component, FocusEvent.Cause cause) {
        FocusEvent event = new FocusEvent(component, FocusEvent.FOCUS_GAINED, false, null, cause);
        for (FocusListener listener : component.getFocusListeners()) {
            listener.focusGained(event);
        }
    }

    @Test
    @DisplayName("The arrow keys in a table show its row in both, while it has the focus")
    void tableRows() {
        JTable table = onEdt(() -> {
            JTable created = AdaptiveContent.table();
            created.setModel(new DefaultTableModel(100, 3));
            JPanel header = new JPanel();
            header.setPreferredSize(new Dimension(100, 300));
            JScrollPane rows = new JScrollPane(created);
            rows.setPreferredSize(new Dimension(300, 500));
            outer = new FittingScrollPane(AdaptiveContent.stack(0, null, header, rows));
            LayoutChecks.show(outer, new Dimension(500, 250));
            return created;
        });
        KeyboardFocusManager previous = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        try {
            pressDown(table, 60);
            assertEquals(0, onEdt(() -> outer.getVerticalScrollBar().getValue()), "it does not have the focus");
            KeyboardFocusManager.setCurrentKeyboardFocusManager(new DefaultKeyboardFocusManager() {
                @Override
                public Component getFocusOwner() {
                    return table;
                }
            });
            for (int row : new int[] {60, 2, 99}) {
                pressDown(table, row);
                onEdt(() -> {
                    Rectangle cell = table.getCellRect(row, 0, true);
                    for (JViewport viewport : new JViewport[] {(JViewport) table.getParent(), outer.getViewport()}) {
                        Rectangle shown = SwingUtilities.convertRectangle(table, cell, viewport);
                        assertTrue(new Rectangle(viewport.getExtentSize()).contains(shown), row + ": " + shown);
                    }
                });
            }
        } finally {
            KeyboardFocusManager.setCurrentKeyboardFocusManager(previous);
        }
    }

    /** Moves the row as the key does, after the listeners of the key. */
    private static void pressDown(JTable table, int row) {
        onEdt(() -> {
            KeyEvent event = new KeyEvent(table, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_DOWN, KeyEvent.CHAR_UNDEFINED);
            for (KeyListener listener : table.getKeyListeners()) {
                listener.keyPressed(event);
            }
            table.changeSelection(row, 0, false, false);
        });
        onEdt(() -> { });
    }
}
