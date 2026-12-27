package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseWheelEvent;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Function;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Content of the confirmation both exports show once their file is published (RF-23): where the
 * file is, a note about a temporary file left behind, and Open file, Show in folder and Close.
 * Nothing is opened until the user presses one of the first two; Escape closes. It is a panel so
 * that it can be tested without a display; {@link ExportCompletionDialog} shows it.
 *
 * <p>Requests to the desktop run on the executor it is given, one at a time, and their outcome is
 * told here: it is never an export failure. Once the confirmation is dismissed, an outcome that
 * arrives late is ignored.
 *
 * <p>The information scrolls when there is no room for it, above the actions, which take the rows
 * they need and never scroll. {@link #sizeWithin} gives the size for the room a screen has.
 */
final class ExportCompletionPanel extends JPanel {

    /** Width of the texts, before scaling. */
    private static final int TEXT_WIDTH = 460;
    /** Lines of a text shown without scrolling, so that no path makes the dialog outgrow the screen. */
    private static final int VISIBLE_LINES = 4;
    /** More than any screen, for the size without a limit; small enough to add to. */
    private static final int UNLIMITED = Short.MAX_VALUE;

    private static final String CLOSE_ACTION = "closeExportConfirmation";

    private final ExportCompletion completion;
    private final ExportedFileLauncher launcher;
    private final Executor launchExecutor;
    private final Runnable onClose;
    private final Messages messages;
    private final TextBlock fileText = new TextBlock();
    private final TextBlock cleanupText = new TextBlock();
    private final TextBlock resultText = new TextBlock();
    private final JButton openButton = new JButton();
    private final JButton folderButton = new JButton();
    private final JButton closeButton = new JButton();
    private final Information information = new Information();
    private final JScrollPane informationScroll = new JScrollPane(information,
            JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    private final WrapLayout actionRows = new WrapLayout(FlowLayout.TRAILING, UIScale.scale(8), UIScale.scale(8));
    private final JPanel actions = new JPanel(actionRows);
    /** What to do when a text appears or goes and the content needs another size. */
    private Runnable layoutListener = () -> { };
    /** A request the desktop has not answered yet: another click does nothing meanwhile. */
    private boolean launching;
    /** The file is gone, so the second button opens the folder it was in. */
    private boolean folderOnly;
    private boolean dismissed;

    /**
     * Creates the panel.
     *
     * @param launchExecutor runs the requests to the desktop, off the Event Dispatch Thread and
     *                       apart from the file executor
     * @param onClose        runs on Close or Escape
     * @param messages       the language shown
     */
    ExportCompletionPanel(ExportCompletion completion, ExportedFileLauncher launcher, Executor launchExecutor,
            Runnable onClose, Messages messages) {
        setLayout(new ConfirmationLayout());
        this.completion = Objects.requireNonNull(completion, "Completion must not be null.");
        this.launcher = Objects.requireNonNull(launcher, "Launcher must not be null.");
        this.launchExecutor = Objects.requireNonNull(launchExecutor, "Launch executor must not be null.");
        this.onClose = Objects.requireNonNull(onClose, "Close handler must not be null.");
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");

        Heading heading = new Heading(messages.text("export.done.message"));
        heading.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HEADING);
        JLabel caption = new JLabel(messages.text("export.done.savedTo"));
        caption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HINT);
        caption.setLabelFor(fileText.area);
        fileText.setName(messages.text("export.done.file.accessibleName"));
        // A path has few places to break a line, so it breaks anywhere.
        fileText.area.setWrapStyleWord(false);
        fileText.setText(completion.file().toString());
        cleanupText.setText(completion.cleanupNote().map(messages::render).orElse(null));
        resultText.setName(messages.text("export.done.result.accessibleName"));
        resultText.setText(null);

        // The gap above the first row of actions completes the space below the texts.
        information.setBorder(CalendarStyle.padding(16, 20, 4, 20));
        information.add(heading, 0);
        information.add(caption, 10);
        information.add(fileText, 2);
        information.add(cleanupText, 10);
        information.add(resultText, 10);
        informationScroll.setBorder(CalendarStyle.padding(0, 0, 0, 0));
        informationScroll.setOpaque(false);
        informationScroll.getViewport().setOpaque(false);
        informationScroll.getVerticalScrollBar().setUnitIncrement(
                fileText.area.getFontMetrics(fileText.area.getFont()).getHeight());
        for (TextBlock block : List.of(fileText, cleanupText, resultText)) {
            block.area.addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent event) {
                    scrollTo(block);
                }
            });
        }
        add(informationScroll);

        openButton.setText(messages.text("export.done.open"));
        openButton.setMnemonic(messages.mnemonic("export.done.open.mnemonic"));
        describe(openButton, "export.done.open.description");
        openButton.addActionListener(event -> launch(launcher::openFile));
        openButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);
        activateWithEnter(openButton);
        showFolderAction(false);
        folderButton.addActionListener(event -> launch(folderOnly ? launcher::openFolder : launcher::showInFolder));
        folderButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);
        activateWithEnter(folderButton);
        closeButton.setText(messages.text("export.done.close"));
        closeButton.setMnemonic(messages.mnemonic("export.done.close.mnemonic"));
        describe(closeButton, "export.done.close.description");
        closeButton.addActionListener(event -> close());
        closeButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_PRIMARY_BUTTON);
        actions.setBorder(CalendarStyle.padding(0, 12, 8, 12));
        actions.add(openButton);
        actions.add(folderButton);
        actions.add(closeButton);
        add(actions);

        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), CLOSE_ACTION);
        getActionMap().put(CLOSE_ACTION, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                close();
            }
        });
    }

    private void close() {
        dismiss();
        onClose.run();
    }

    /** The confirmation is gone, in whichever way: nothing changes here any more. */
    void dismiss() {
        dismissed = true;
    }

    /** Asks the desktop for something in the background, unless it has not answered the last request. */
    private void launch(Function<Path, ExportedFileLauncher.Outcome> request) {
        if (launching || dismissed) {
            return;
        }
        // The buttons stay enabled, so that the focus stays where the user has it.
        launching = true;
        showResult(LocalizedMessage.of("export.done.waiting"), false);
        launchExecutor.execute(() -> {
            ExportedFileLauncher.Outcome outcome = request.apply(completion.file());
            SwingUtilities.invokeLater(() -> finish(outcome));
        });
    }

    private void finish(ExportedFileLauncher.Outcome outcome) {
        launching = false;
        if (dismissed) {
            return;
        }
        showFolderAction(outcome.offerFolder());
        showResult(outcome.message(), outcome.failed());
    }

    /** Show in folder, or Open folder once the file is known to be gone. */
    private void showFolderAction(boolean onlyFolder) {
        folderOnly = onlyFolder;
        String key = onlyFolder ? "export.done.openFolder" : "export.done.reveal";
        folderButton.setText(messages.text(key));
        folderButton.setMnemonic(messages.mnemonic(key + ".mnemonic"));
        describe(folderButton, key + ".description");
    }

    private void showResult(LocalizedMessage message, boolean failed) {
        resultText.area.setForeground(CalendarStyle.color(failed ? CalendarStyle.STATUS_ERROR_TEXT
                : CalendarStyle.STATUS_INFO_TEXT));
        resultText.setText(messages.render(message));
        revalidate();
        repaint();
        layoutListener.run();
        // Once the dialog has made room for it, or has none left.
        SwingUtilities.invokeLater(() -> scrollTo(resultText));
    }

    /** Scrolls a text into view: the first one with what is above it, if both fit. */
    private void scrollTo(TextBlock block) {
        Rectangle bounds = block.getBounds();
        if (block == fileText && bounds.y + bounds.height <= informationScroll.getViewport().getHeight()) {
            bounds.height += bounds.y;
            bounds.y = 0;
        }
        information.scrollRectToVisible(bounds);
    }

    /**
     * The size for a content area: the preferred one if it fits. Otherwise the texts and the
     * actions wrap to the width there is, and the information scrolls in the height there is.
     */
    Dimension sizeWithin(Dimension available) {
        int natural = Math.max(actionRows.preferredSize(actions, UNLIMITED).width, information.preferredWidth());
        int width = Math.min(natural, available.width);
        int height = information.heightFor(width) + actionsHeight(width);
        if (height > available.height) {
            // Room for the scroll bar, if there is any, so that the texts keep their width.
            return new Dimension(Math.min(width + scrollBarWidth(), available.width), available.height);
        }
        return new Dimension(width, height);
    }

    private int actionsHeight(int width) {
        return actionRows.preferredSize(actions, width).height;
    }

    private int scrollBarWidth() {
        return informationScroll.getVerticalScrollBar().getPreferredSize().width;
    }

    /** The actions at the bottom with the rows they need, and the information in the rest. */
    private final class ConfirmationLayout implements LayoutManager {

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            return sizeWithin(new Dimension(UNLIMITED, UNLIMITED));
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            return new Dimension(0, 0);
        }

        @Override
        public void layoutContainer(Container parent) {
            int width = getWidth();
            int actionsHeight = Math.min(actionsHeight(width), getHeight());
            int informationHeight = getHeight() - actionsHeight;
            // Decided here, once, so that a scroll bar never comes and goes with the width it takes.
            boolean scrolls = information.heightFor(width) > informationHeight;
            information.setAvailableWidth(scrolls ? width - scrollBarWidth() : width);
            informationScroll.setBounds(0, 0, width, informationHeight);
            actions.setBounds(0, informationHeight, width, actionsHeight);
        }

        @Override
        public void addLayoutComponent(String name, Component component) {
        }

        @Override
        public void removeLayoutComponent(Component component) {
        }
    }

    /** The texts, one below another, each as high as it needs to be in the width there is. */
    private static final class Information extends JPanel {

        private final Map<JComponent, Integer> gaps = new LinkedHashMap<>();
        private int availableWidth;

        private Information() {
            super(null);
            setOpaque(false);
        }

        /** Adds a text below the others, with a gap above it, before scaling. */
        private void add(JComponent text, int gap) {
            gaps.put(text, UIScale.scale(gap));
            add(text);
        }

        private int preferredWidth() {
            Insets insets = getInsets();
            return UIScale.scale(TEXT_WIDTH) + insets.left + insets.right;
        }

        private void setAvailableWidth(int width) {
            if (width != availableWidth) {
                availableWidth = width;
                invalidate();
            }
        }

        private int heightFor(int width) {
            return arrange(width, false);
        }

        /** Always computed: it depends on the width as well as on the texts. */
        @Override
        public Dimension getPreferredSize() {
            return new Dimension(availableWidth, heightFor(availableWidth));
        }

        @Override
        public void doLayout() {
            arrange(getWidth(), true);
        }

        /** Goes through the visible texts, and gives them their bounds if asked; the height of all. */
        private int arrange(int width, boolean place) {
            Insets insets = getInsets();
            int textWidth = Math.max(0, width - insets.left - insets.right);
            int y = insets.top;
            for (Map.Entry<JComponent, Integer> entry : gaps.entrySet()) {
                JComponent text = entry.getKey();
                if (text.isVisible()) {
                    int height = switch (text) {
                        case TextBlock block -> block.heightFor(textWidth);
                        case Heading heading -> heading.heightFor(textWidth);
                        default -> text.getPreferredSize().height;
                    };
                    y += entry.getValue();
                    if (place) {
                        text.setBounds(insets.left, y, textWidth, height);
                    }
                    y += height;
                }
            }
            return y + insets.bottom;
        }
    }

    private void describe(JButton button, String key) {
        button.setToolTipText(messages.text(key));
        button.getAccessibleContext().setAccessibleDescription(messages.text(key));
    }

    /**
     * Enter presses the button while it has the focus. Without this it would press the default
     * button, Close, whatever has the focus.
     */
    private static void activateWithEnter(JButton button) {
        button.getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0, false), "pressed");
        button.getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0, true), "released");
    }


    /** Sets what to do when the content needs another size. */
    void setLayoutListener(Runnable listener) {
        layoutListener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    JTextArea getFileArea() {
        return fileText.area;
    }

    JTextArea getCleanupArea() {
        return cleanupText.area;
    }

    JTextArea getResultArea() {
        return resultText.area;
    }

    JButton getOpenButton() {
        return openButton;
    }

    JButton getFolderButton() {
        return folderButton;
    }

    /** The default button, which has the focus when the dialog opens. */
    JButton getCloseButton() {
        return closeButton;
    }

    /**
     * A label that wraps instead of being cut off, which Swing does for HTML only. For the
     * application's own texts, never for a path or a reason.
     */
    private static final class Heading extends JLabel {

        private Heading(String text) {
            super("<html>" + text + "</html>");
            getAccessibleContext().setAccessibleName(text);
        }

        private int heightFor(int width) {
            View view = (View) getClientProperty(BasicHTML.propertyKey);
            view.setSize(width, 0);
            return (int) Math.ceil(view.getPreferredSpan(View.Y_AXIS));
        }
    }

    /**
     * Plain text that can be selected and copied, wrapped at the width it is given. It takes the
     * lines it needs up to a few, and scrolls beyond them. It is hidden without a text.
     */
    private static final class TextBlock extends JScrollPane {

        private final JTextArea area = new JTextArea();

        private TextBlock() {
            super(VERTICAL_SCROLLBAR_AS_NEEDED, HORIZONTAL_SCROLLBAR_NEVER);
            area.setEditable(false);
            area.setLineWrap(true);
            area.setWrapStyleWord(true);
            area.setOpaque(false);
            area.setBorder(CalendarStyle.padding(0, 0, 0, 0));
            area.setMargin(new Insets(0, 0, 0, 0));
            setViewportView(area);
            setBorder(CalendarStyle.padding(0, 0, 0, 0));
            setOpaque(false);
            getViewport().setOpaque(false);
        }

        /** The name assistive technologies read. */
        @Override
        public void setName(String name) {
            super.setName(name);
            area.getAccessibleContext().setAccessibleName(name);
        }

        private void setText(String text) {
            area.setText(text == null ? "" : text);
            area.setCaretPosition(0);
            setVisible(text != null);
        }

        private int heightFor(int width) {
            View root = area.getUI().getRootView(area);
            // A little narrower, as the text area keeps room for its caret: a line that only just
            // fits here would otherwise wrap there, and the last one would be cut off.
            root.setSize(Math.max(1, width - UIScale.scale(2)), 0);
            int line = area.getFontMetrics(area.getFont()).getHeight();
            int height = (int) Math.ceil(root.getPreferredSpan(View.Y_AXIS));
            return Math.min(height, VISIBLE_LINES * line);
        }

        /**
         * A turn of the wheel this text cannot follow, because it is all in view or at its end, is
         * for all the information. AWT itself gives it only to the innermost scroll pane.
         */
        @Override
        protected void processMouseWheelEvent(MouseWheelEvent event) {
            JScrollBar bar = getVerticalScrollBar();
            boolean follows = bar.isVisible() && (event.getPreciseWheelRotation() < 0 ? bar.getValue() > bar.getMinimum()
                    : bar.getValue() + bar.getVisibleAmount() < bar.getMaximum());
            Container outer = SwingUtilities.getAncestorOfClass(JScrollPane.class, this);
            if (follows || outer == null) {
                super.processMouseWheelEvent(event);
            } else {
                outer.dispatchEvent(SwingUtilities.convertMouseEvent(this, event, outer));
                event.consume();
            }
        }
    }
}
