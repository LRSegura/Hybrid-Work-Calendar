package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Insets;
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
    /** The title bar and borders the current size was worked out with. */
    private Insets fittedFrame;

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
                fitToContent();
                panel.getCloseButton().requestFocusInWindow();
            }

            @Override
            public void windowClosed(WindowEvent event) {
                panel.dismiss();
            }
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                // The system tells the title bar and borders when it likes, also after the window
                // has opened. Only another frame asks for another size, so this ends by itself.
                if (!getInsets().equals(fittedFrame)) {
                    fitToContent();
                }
            }
        });
        pack();
        fitToContent();
        setLocationRelativeTo(owner);
        WindowPlacement.keepOnScreen(this);
    }

    /**
     * Gives the content the size it asks for in the room the screen leaves inside the title bar
     * and borders, at first, for the outcome of each request, and when the frame changes. The
     * dialog stays where it is if it fits there.
     *
     * <p>It is always {@link #pack()} that sizes it. A window sized by its content keeps that
     * content when the title bar turns out to be another, and grows; after {@code setSize} or
     * {@code setBounds} it keeps its outer size, and the title bar is taken from the content.
     */
    private void fitToContent() {
        if (!isDisplayable()) {
            return;
        }
        fittedFrame = getInsets();
        panel.setPreferredSize(contentSize(panel, WindowPlacement.usableScreen(this), fittedFrame));
        pack();
        // The next time the content is asked again.
        panel.setPreferredSize(null);
        WindowPlacement.keepOnScreen(this);
    }

    /**
     * The size of the content on a screen: what it asks for, whatever the frame, unless that and
     * the frame do not fit.
     *
     * @param usable the usable area of the screen, or null if it is not known
     */
    static Dimension contentSize(ExportCompletionPanel panel, Rectangle usable, Insets frame) {
        if (usable == null) {
            return panel.getPreferredSize();
        }
        return panel.sizeWithin(new Dimension(
                usable.width - Math.max(0, frame.left) - Math.max(0, frame.right),
                usable.height - Math.max(0, frame.top) - Math.max(0, frame.bottom)));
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
