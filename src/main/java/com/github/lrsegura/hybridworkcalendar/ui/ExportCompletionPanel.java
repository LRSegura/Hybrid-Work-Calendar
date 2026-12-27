package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Function;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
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
 */
final class ExportCompletionPanel extends JPanel {

    /** Width of the texts, before scaling. */
    private static final int TEXT_WIDTH = 460;
    /** Lines of a text shown without scrolling, so that no path makes the dialog outgrow the screen. */
    private static final int VISIBLE_LINES = 4;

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
        super(new BorderLayout());
        this.completion = Objects.requireNonNull(completion, "Completion must not be null.");
        this.launcher = Objects.requireNonNull(launcher, "Launcher must not be null.");
        this.launchExecutor = Objects.requireNonNull(launchExecutor, "Launch executor must not be null.");
        this.onClose = Objects.requireNonNull(onClose, "Close handler must not be null.");
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");

        JLabel heading = new JLabel(messages.text("export.done.message"));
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

        JPanel content = new JPanel(new GridBagLayout());
        content.setBorder(CalendarStyle.padding(16, 20, 12, 20));
        content.add(heading, cell(0, 0));
        content.add(caption, cell(1, 10));
        content.add(fileText, cell(2, 2));
        content.add(cleanupText, cell(3, 10));
        content.add(resultText, cell(4, 10));
        add(content, BorderLayout.CENTER);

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
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, UIScale.scale(8), 0));
        buttons.setBorder(CalendarStyle.padding(0, 12, 16, 12));
        buttons.add(openButton);
        buttons.add(folderButton);
        buttons.add(closeButton);
        add(buttons, BorderLayout.SOUTH);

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

    private static GridBagConstraints cell(int row, int top) {
        GridBagConstraints cell = new GridBagConstraints();
        cell.gridx = 0;
        cell.gridy = row;
        cell.anchor = GridBagConstraints.LINE_START;
        cell.fill = GridBagConstraints.HORIZONTAL;
        cell.weightx = 1;
        cell.insets = new Insets(UIScale.scale(top), 0, 0, 0);
        return cell;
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
     * Plain text that can be selected and copied, wrapped at a fixed width. It takes the lines it
     * needs up to a few, and scrolls beyond them. It is hidden without a text.
     */
    private static final class TextBlock extends JScrollPane {

        private final JTextArea area = new JTextArea() {
            @Override
            public Dimension getPreferredScrollableViewportSize() {
                int width = UIScale.scale(TEXT_WIDTH);
                View root = getUI().getRootView(this);
                // A little narrower, as the text area keeps room for its caret: a line that only
                // just fits here would otherwise wrap there, and the last one would be cut off.
                root.setSize(width - UIScale.scale(2), 0);
                int line = getFontMetrics(getFont()).getHeight();
                int height = (int) Math.ceil(root.getPreferredSpan(View.Y_AXIS));
                return new Dimension(width, Math.min(height, VISIBLE_LINES * line));
            }
        };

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

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }
    }
}
