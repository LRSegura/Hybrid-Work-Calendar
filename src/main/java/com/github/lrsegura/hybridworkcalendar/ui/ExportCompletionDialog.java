package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

import javax.swing.JDialog;
import javax.swing.WindowConstants;

import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The confirmation of a finished export as a modal dialog of the main window (RF-23). Close is the
 * default button and has the focus at first, so Enter alone opens nothing; Escape and the window's
 * own button close it too.
 */
final class ExportCompletionDialog extends JDialog {

    /** One short-lived thread for each request: the file executor never waits for the desktop. */
    private static final Executor LAUNCH_EXECUTOR = command -> Thread.ofVirtual().name("export-desktop").start(command);

    private final ExportCompletionPanel panel;

    private ExportCompletionDialog(Frame owner, ExportCompletion completion, Messages messages) {
        super(owner, messages.text("export.done.title"), ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        panel = new ExportCompletionPanel(completion,
                new ExportedFileLauncher(DesktopService.system()), LAUNCH_EXECUTOR, this::dispose, messages);
        setContentPane(panel);
        getRootPane().setDefaultButton(panel.getCloseButton());
        setResizable(false);
        panel.setLayoutListener(this::fitToContent);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                // Some systems tell the size of the title bar and borders only now.
                fitToContent();
                panel.getCloseButton().requestFocusInWindow();
            }

            @Override
            public void windowClosed(WindowEvent event) {
                panel.dismiss();
            }
        });
        pack();
        fitToContent();
        setLocationRelativeTo(owner);
        WindowPlacement.keepOnScreen(this);
    }

    /**
     * Gives the content the size it asks for in the room the screen leaves inside the title bar
     * and borders, at first and for the outcome of each request. The dialog stays where it is if
     * it fits there.
     */
    private void fitToContent() {
        if (!isDisplayable()) {
            return;
        }
        Dimension preferred = panel.getPreferredSize();
        Dimension whole = getPreferredSize();
        int frameWidth = whole.width - preferred.width;
        int frameHeight = whole.height - preferred.height;
        Rectangle usable = WindowPlacement.usableScreen(this);
        Dimension content = usable == null ? preferred : panel.sizeWithin(
                new Dimension(usable.width - frameWidth, usable.height - frameHeight));
        setSize(content.width + frameWidth, content.height + frameHeight);
        validate();
        WindowPlacement.keepOnScreen(this);
    }

    /**
     * Shows the confirmations over a window.
     *
     * @param messages the language shown when a confirmation opens
     */
    static ExportConfirmations.Host over(Frame owner, Supplier<Messages> messages) {
        return new ExportConfirmations.Host() {
            @Override
            public boolean isClosed() {
                return !owner.isDisplayable();
            }

            @Override
            public boolean isBusy(Runnable onceClosed) {
                for (Window window : owner.getOwnedWindows()) {
                    if (window instanceof Dialog dialog && dialog.isModal() && dialog.isShowing()) {
                        runOnceClosed(dialog, onceClosed);
                        return true;
                    }
                }
                return false;
            }

            @Override
            public void show(ExportCompletion completion) {
                new ExportCompletionDialog(owner, completion, messages.get()).setVisible(true);
            }
        };
    }

    /** A dialog may be disposed or only hidden; running twice does no harm. */
    private static void runOnceClosed(Dialog dialog, Runnable action) {
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                dialog.removeWindowListener(this);
                action.run();
            }
        });
        dialog.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentHidden(ComponentEvent event) {
                dialog.removeComponentListener(this);
                action.run();
            }
        });
    }
}
