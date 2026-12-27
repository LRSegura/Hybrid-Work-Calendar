package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Frame;
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.Executor;
import javax.swing.JDialog;
import javax.swing.WindowConstants;

import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.info.ApplicationInfo;
import com.github.lrsegura.hybridworkcalendar.info.SystemInformation;

/**
 * Help → About (RF-14): a modal dialog owned by the main window, titled
 * {@code About Hybrid Work Calendar}, that shows an {@link AboutPanel}. It is sized to its
 * content, kept within the usable screen area (the content scrolls when it is taller), and
 * centered on its owner. Close, Escape and the window's close control dispose of it; focus then
 * returns to the main window. Each opening creates a new dialog, in the theme installed then.
 */
final class AboutDialog extends JDialog {

    /** Opens links on a short-lived thread of their own, never on the file executor. */
    private static final Executor BROWSER_EXECUTOR = command -> Thread.ofVirtual().name("about-browser").start(command);

    private final AboutPanel panel;

    /** Creates the dialog in the language shown; it stays in it while it is open, being modal. */
    AboutDialog(Frame owner, ApplicationInfo info, Messages messages) {
        super(owner, messages.format("about.title", info.getName()), ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        panel = new AboutPanel(info, SystemInformation.current(), owner.getIconImages(), AboutPanel::openInBrowser,
                BROWSER_EXECUTOR, AboutPanel::copyToSystemClipboard, this::dispose, messages);
        setContentPane(panel);
        // Enter activates Close unless another button has the focus, which then handles it itself.
        getRootPane().setDefaultButton(panel.getCloseButton());
        panel.setLayoutListener(this::fitToContent);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                panel.getCloseButton().requestFocusInWindow();
            }
        });
        pack();
        keepOnScreen();
        setLocationRelativeTo(owner);
        keepOnScreen();
    }

    /** Resizes the dialog after a section opened or closed, keeping its top where it is if it fits. */
    private void fitToContent() {
        if (!isDisplayable()) {
            return;
        }
        pack();
        keepOnScreen();
    }

    /** No larger than the usable screen area of the dialog's screen, and entirely on it. */
    private void keepOnScreen() {
        Rectangle usable = WindowPlacement.usableScreen(this);
        if (usable != null && getHeight() > usable.height) {
            // The content will scroll vertically: room for the scroll bar, so that it needs no
            // horizontal one as well.
            setSize(getWidth() + panel.getScrollPane().getVerticalScrollBar().getPreferredSize().width, getHeight());
        }
        WindowPlacement.keepOnScreen(this);
    }
}
