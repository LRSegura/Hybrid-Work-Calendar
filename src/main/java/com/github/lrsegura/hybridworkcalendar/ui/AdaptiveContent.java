package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.File;

import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.UIManager;

/**
 * What the application's dialogs share to fit the screen (RF-24): content that scrolls above
 * buttons that are always whole, rows of controls that wrap, tables that become shorter, and
 * messages and file choosers no larger than there is room for. {@link WindowPlacement} sizes the
 * dialogs.
 */
final class AdaptiveContent {

    /** Space between two rows of controls or buttons, before scaling. */
    private static final int ROW_GAP = 6;
    /** The least height of a table and its header, and the height a long message scrolls from. */
    private static final int LEAST_TABLE_HEIGHT = 110;
    private static final int MESSAGE_WIDTH = 480;
    private static final int LONGEST_MESSAGE_HEIGHT = 260;
    /** The least size of a message, in the smallest rooms. */
    private static final Dimension LEAST_MESSAGE = new Dimension(80, 40);

    private AdaptiveContent() {
    }

    /** Puts a body, which scrolls when it is short of room, above a part that never does. */
    static FittingScrollPane fill(JPanel panel, JComponent body, JComponent footer) {
        FittingScrollPane scrollPane = new FittingScrollPane(body);
        panel.setLayout(new StackLayout(CalendarStyle.scale(10)));
        panel.add(scrollPane, StackLayout.FLEXIBLE);
        panel.add(footer);
        return scrollPane;
    }

    /** Components one below another, one of which may be given the height that is left. */
    static JPanel stack(int gap, Component flexible, Component... components) {
        JPanel stack = new JPanel(new StackLayout(CalendarStyle.scale(gap)));
        for (Component component : components) {
            stack.add(component, component == flexible ? StackLayout.FLEXIBLE : null);
        }
        return stack;
    }

    /** Fields that move to more rows where they do not fit on one. They bring the space between them. */
    static JPanel wrappingRow(int alignment, int gap) {
        // FlowLayout puts its gaps around the components too; the negative insets cancel those.
        JPanel row = new JPanel(new WrapLayout(alignment, CalendarStyle.scale(gap), CalendarStyle.scale(ROW_GAP)));
        row.setBorder(CalendarStyle.padding(-ROW_GAP, -gap, -ROW_GAP, -gap));
        return row;
    }

    /** The buttons at the end of a dialog. */
    static JPanel buttons(Component... buttons) {
        JPanel row = wrappingRow(FlowLayout.TRAILING, 8);
        for (Component button : buttons) {
            row.add(button);
        }
        return row;
    }

    /** A table in its scroll pane, which can be as short as a few rows, and narrower than its columns. */
    static JScrollPane scrolling(JTable table, Dimension preferredSize) {
        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setPreferredSize(preferredSize);
        scrollPane.setMinimumSize(new Dimension(CalendarStyle.scale(LEAST_TABLE_HEIGHT) * 2,
                Math.min(preferredSize.height, CalendarStyle.scale(LEAST_TABLE_HEIGHT))));
        return scrollPane;
    }

    /** A table that keeps its columns readable: without room for them it scrolls sideways. */
    static JTable table() {
        return new JTable() {
            @Override
            public boolean getScrollableTracksViewportWidth() {
                return getParent() == null || getPreferredSize().width <= getParent().getWidth();
            }
        };
    }

    /** The text of a message box where there is room enough. */
    static JComponent message(String text) {
        return message(text, new Dimension(Reflow.UNLIMITED, Reflow.UNLIMITED));
    }

    /**
     * The text of a message box, which wraps and scrolls instead of making the box larger than the
     * screen; see {@link MessageBox}. It is plain text, whatever a file name in it looks like.
     *
     * @param room what the rest of the box leaves for the text
     */
    static JComponent message(String text, Dimension room) {
        JTextArea area = new JTextArea(text);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setFont(UIManager.getFont("OptionPane.messageFont") == null ? UIManager.getFont("Label.font")
                : UIManager.getFont("OptionPane.messageFont"));
        area.setBorder(null);
        area.getAccessibleContext().setAccessibleName(text);
        int natural = area.getPreferredSize().width + CalendarStyle.scale(4);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        int width = Math.min(natural, Math.min(CalendarStyle.scale(MESSAGE_WIDTH),
                Math.max(CalendarStyle.scale(LEAST_MESSAGE.width), room.width)));
        int height = Reflow.textHeight(area, width);
        int longest = Math.min(CalendarStyle.scale(LONGEST_MESSAGE_HEIGHT),
                Math.max(CalendarStyle.scale(LEAST_MESSAGE.height), room.height));
        if (height <= longest) {
            area.setPreferredSize(new Dimension(width, height));
            return area;
        }
        JScrollPane scrollPane = new JScrollPane(area);
        scrollPane.setBorder(null);
        scrollPane.setPreferredSize(new Dimension(width, longest));
        area.setFocusable(true);
        return scrollPane;
    }

    /** A file chooser whose dialog is no larger than the screen. */
    static JFileChooser fileChooser(File folder) {
        return new JFileChooser(folder) {
            @Override
            protected JDialog createDialog(Component parent) {
                JDialog dialog = super.createDialog(parent);
                WindowPlacement.keepOnScreen(dialog);
                return dialog;
            }
        };
    }
}
