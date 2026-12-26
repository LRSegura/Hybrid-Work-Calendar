package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Component;
import java.awt.Dimension;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Stream;

import javax.swing.JLabel;
import javax.swing.JPanel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The rows of the legend, with entries of known sizes: 10 pixels high, with gaps of 10 and 4. */
class LegendLayoutTest {

    /** Entries of the given widths, the last ones of the second group, laid out at a width. */
    private static JPanel layOut(int width, int secondGroupSize, int... entryWidths) {
        JPanel panel = new JPanel();
        panel.setLayout(new LegendLayout(10, 4, entry -> "second".equals(entry.getName())));
        for (int index = 0; index < entryWidths.length; index++) {
            JLabel entry = new JLabel();
            entry.setPreferredSize(new Dimension(entryWidths[index], 10));
            entry.setName(index >= entryWidths.length - secondGroupSize ? "second" : "first");
            panel.add(entry);
        }
        panel.setSize(width, 100);
        panel.doLayout();
        return panel;
    }

    /** The number of entries of each row. */
    private static List<Integer> rows(JPanel panel) {
        TreeMap<Integer, Integer> rows = new TreeMap<>();
        for (Component entry : panel.getComponents()) {
            if (entry.isVisible()) {
                assertTrue(entry.getX() + entry.getWidth() <= panel.getWidth(), "inside the panel");
                rows.merge(entry.getY(), 1, Integer::sum);
            }
        }
        return List.copyOf(rows.values());
    }

    @ParameterizedTest(name = "width {0}, second group {1}: {2}")
    @CsvSource({
            "350, 3, '6'",      // 6 x 50 + 5 x 10: exactly one row
            "349, 3, '3 3'",    // one pixel less
            "349, 2, '4 2'",    // the groups
            "349, 1, '3 3'",    // the second group would be alone: balanced instead
            "349, 0, '3 3'",
            "229, 2, '3 3'",    // the first group does not fit in a row
            "169, 3, '2 2 2'"}) // two rows are not enough
    @DisplayName("One row if everything fits; otherwise the groups, or balanced rows, but never a single entry")
    void rows(int width, int secondGroupSize, String expected) {
        onEdt(() -> {
            JPanel panel = layOut(width, secondGroupSize, 50, 50, 50, 50, 50, 50);
            List<Integer> rows = rows(panel);
            assertEquals(expected, String.join(" ", rows.stream().map(String::valueOf).toList()));
            assertEquals(rows.size() * 10 + (rows.size() - 1) * 4, panel.getPreferredSize().height);
        });
    }

    @Test
    @DisplayName("Entries that are not visible take no room, and the height follows them and the width")
    void visibility() {
        onEdt(() -> {
            JPanel panel = layOut(349, 3, 50, 50, 50, 50, 50, 50);
            panel.getComponent(4).setVisible(false);
            panel.doLayout();
            assertEquals(List.of(5), rows(panel));
            assertEquals(10, panel.getPreferredSize().height);
            Stream.of(panel.getComponents()).forEach(entry -> entry.setVisible(false));
            assertEquals(0, panel.getPreferredSize().height);
        });
    }
}
