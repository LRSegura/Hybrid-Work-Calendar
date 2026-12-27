package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Point;

import javax.swing.JComponent;
import javax.swing.JPanel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WrapLayoutTest {

    private static final int ITEM_WIDTH = 100;
    private static final int ITEM_HEIGHT = 20;
    private static final int GAP = 10;

    @Test
    @DisplayName("Reports a single row when every component fits")
    void singleRowWhenWide() {
        JPanel panel = onEdt(() -> panelWithItems(3, 500));
        assertEquals(new Dimension(3 * ITEM_WIDTH + 2 * GAP + 2 * GAP, ITEM_HEIGHT + 2 * GAP),
                onEdt(panel::getPreferredSize));
    }

    @Test
    @DisplayName("Reports the height of every row when the width forces wrapping")
    void wrapsWhenNarrow() {
        // 250 px leave room for two items per row: three items need two rows.
        JPanel panel = onEdt(() -> panelWithItems(3, 250));
        Dimension preferred = onEdt(panel::getPreferredSize);
        assertAll(
                () -> assertEquals(2 * ITEM_HEIGHT + GAP + 2 * GAP, preferred.height),
                () -> assertEquals(2 * ITEM_WIDTH + GAP + 2 * GAP, preferred.width));
    }

    @Test
    @DisplayName("Lays out the wrapped component on the second row")
    void placesWrappedComponentBelow() {
        JPanel panel = onEdt(() -> {
            JPanel wrapped = panelWithItems(3, 250);
            wrapped.setSize(250, wrapped.getPreferredSize().height);
            wrapped.doLayout();
            return wrapped;
        });
        assertAll(
                () -> assertEquals(new Point(GAP, GAP), onEdt(() -> panel.getComponent(0).getLocation())),
                () -> assertEquals(new Point(GAP, 2 * GAP + ITEM_HEIGHT),
                        onEdt(() -> panel.getComponent(2).getLocation())));
    }

    @Test
    @DisplayName("Ignores hidden components")
    void ignoresHiddenComponents() {
        JPanel panel = onEdt(() -> {
            JPanel withHidden = panelWithItems(3, 250);
            withHidden.getComponent(2).setVisible(false);
            return withHidden;
        });
        assertEquals(ITEM_HEIGHT + 2 * GAP, onEdt(panel::getPreferredSize).height);
    }

    private static JPanel panelWithItems(int count, int width) {
        JPanel panel = new JPanel(new WrapLayout(FlowLayout.LEADING, GAP, GAP));
        for (int index = 0; index < count; index++) {
            JComponent item = new JPanel();
            item.setPreferredSize(new Dimension(ITEM_WIDTH, ITEM_HEIGHT));
            panel.add(item);
        }
        panel.setSize(width, 1);
        return panel;
    }

    @Test
    @DisplayName("A height that is out of date asks for one more pass, and not for one after each")
    void oneMorePass() {
        int[] passes = new int[1];
        onEdt(() -> {
            JPanel row = new JPanel(new WrapLayout(FlowLayout.LEADING, 0, 0)) {
                @Override
                public void revalidate() {
                    passes[0]++;
                }
            };
            for (int index = 0; index < 4; index++) {
                JPanel box = new JPanel();
                box.setPreferredSize(new Dimension(100, 20));
                row.add(box);
            }
            row.setSize(400, 20);
            row.getPreferredSize();
            row.setSize(200, 40);
            passes[0] = 0;
            for (int pass = 0; pass < 5; pass++) {
                row.doLayout();
            }
        });
        onEdt(() -> { });
        assertEquals(1, passes[0]);
    }
}
