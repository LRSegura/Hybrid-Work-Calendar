package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.Objects;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.WindowConstants;

import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The dialogs of {@link ICalendarExportAction}, owned by the main window: the application-modal
 * Export to iCalendar options dialog, then the save dialog, replacement confirmation and problem
 * messages of {@link FileChooserExportDialogs}. Each options dialog is created for one export, in
 * the theme installed at that moment; Escape, Cancel and the window's close button cancel it.
 */
final class ICalendarExportDialogs implements ICalendarExportAction.Dialogs {

    /** In English; the dialog shows it in the language of the export. */
    static final String TITLE = "Export to iCalendar";

    private final Window owner;
    private final FileChooserExportDialogs files;
    private Messages messages = Messages.english();

    ICalendarExportDialogs(Window owner) {
        this.owner = Objects.requireNonNull(owner, "Owner must not be null.");
        this.files = FileChooserExportDialogs.forICalendar(owner);
    }

    @Override
    public ICalendarExportAction.Options chooseOptions(ICalendarExportAction.Snapshot snapshot,
            ICalendarExportAction.Options initial) {
        JDialog dialog = new JDialog(owner, snapshot.messages().text("ics.options.title"),
                JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        ICalendarExportAction.Options[] chosen = new ICalendarExportAction.Options[1];
        ICalendarOptionsPanel panel = new ICalendarOptionsPanel(snapshot, initial, options -> {
            chosen[0] = options;
            dialog.dispose();
        }, dialog::dispose);
        dialog.setContentPane(panel);
        dialog.getRootPane().setDefaultButton(panel.getExportButton());
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                panel.getInitialFocus().requestFocusInWindow();
            }
        });
        dialog.pack();
        dialog.setMinimumSize(dialog.getSize());
        dialog.setLocationRelativeTo(owner);
        // Modal: returns once the dialog is closed, in whichever way.
        dialog.setVisible(true);
        return chosen[0];
    }

    @Override
    public void showInformation(String message) {
        JOptionPane.showMessageDialog(owner, message, messages.text("ics.options.title"), JOptionPane.INFORMATION_MESSAGE);
    }

    @Override
    public void useLanguage(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        files.useLanguage(messages);
    }

    @Override
    public Path chooseDestination(Path suggested) {
        return files.chooseDestination(suggested);
    }

    @Override
    public boolean confirmReplace(Path file) {
        return files.confirmReplace(file);
    }

    @Override
    public void showProblem(String message) {
        files.showProblem(message);
    }
}
