package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.io.File;
import java.nio.file.Path;
import java.util.Objects;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;

import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The file dialogs of an export, owned by the main window: a standard save dialog, the
 * confirmation before replacing a file, and the explanation of a file that cannot be used. The
 * PDF export ({@link PdfExportAction}) and the iCalendar export ({@link ICalendarExportDialogs})
 * each have their own, with their title and file filter.
 *
 * <p>The save dialog is created for each export, in the theme installed at that moment. It opens
 * in the folder last used in this session; no folder is saved in the configuration.
 */
final class FileChooserExportDialogs implements PdfExportAction.Dialogs {

    /** In English; the dialogs show them in the language of the export. */
    static final String TITLE = "Export calendar to PDF";
    static final String ICALENDAR_TITLE = "Export calendar to iCalendar";

    private final Component owner;
    /** The message keys of the title and the file filter, such as {@code export.pdf.dialog.title}. */
    private final String titleKey;
    private final String filterKey;
    private final String extension;
    private Messages messages = Messages.english();
    /** Folder of the last export of this session, or null to start in the platform default. */
    private File lastFolder;

    /** The dialogs of the PDF export. */
    FileChooserExportDialogs(Component owner) {
        this(owner, "export.pdf.dialog", "pdf");
    }

    private FileChooserExportDialogs(Component owner, String keyPrefix, String extension) {
        this.owner = Objects.requireNonNull(owner, "Owner must not be null.");
        this.titleKey = keyPrefix + ".title";
        this.filterKey = keyPrefix + ".filter";
        this.extension = extension;
    }

    /** The file dialogs of the iCalendar export. */
    static FileChooserExportDialogs forICalendar(Component owner) {
        return new FileChooserExportDialogs(owner, "export.ics.dialog", "ics");
    }

    /**
     * Shows the next dialogs in the language of an export. The standard texts of the save dialog
     * and of the message boxes, such as Save and Cancel, follow the default locale of the Swing
     * components, which the window sets to the language shown.
     */
    @Override
    public void useLanguage(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
    }

    private String title() {
        return messages.text(titleKey);
    }

    @Override
    public Path chooseDestination(Path suggested) {
        JFileChooser chooser = AdaptiveContent.fileChooser(lastFolder);
        // Its own buttons and labels come from the default locale of the components, which
        // follows the language shown; a language cannot be changed while this dialog is open.
        chooser.setDialogTitle(title());
        chooser.setDialogType(JFileChooser.SAVE_DIALOG);
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setMultiSelectionEnabled(false);
        // The filter only lists files of the format: the action itself gives the name its extension.
        chooser.setFileFilter(new FileNameExtensionFilter(messages.text(filterKey), extension));
        File suggestedFile = suggested.isAbsolute() ? suggested.toFile()
                : new File(chooser.getCurrentDirectory(), suggested.toString());
        chooser.setSelectedFile(suggestedFile);
        if (chooser.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
            return null;
        }
        File chosen = chooser.getSelectedFile();
        lastFolder = chosen.getParentFile();
        return chosen.toPath();
    }

    @Override
    public boolean confirmReplace(Path file) {
        String cancel = messages.text("export.cancel");
        Object[] options = {messages.text("export.replace"), cancel};
        int answer = JOptionPane.showOptionDialog(owner,
                AdaptiveContent.message(messages.format("export.replace.question", file.getFileName(),
                        String.valueOf(file.getParent()))),
                title(), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null, options, cancel);
        return answer == 0;
    }

    @Override
    public void showProblem(String message) {
        JOptionPane.showMessageDialog(owner, AdaptiveContent.message(message), title(), JOptionPane.ERROR_MESSAGE);
    }
}
