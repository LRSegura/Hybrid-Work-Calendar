package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.io.File;
import java.nio.file.Path;
import java.util.Objects;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;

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

    static final String TITLE = "Export calendar to PDF";
    static final String ICALENDAR_TITLE = "Export calendar to iCalendar";
    private static final String REPLACE = "Replace";
    private static final String CANCEL = "Cancel";

    private final Component owner;
    private final String title;
    private final FileNameExtensionFilter filter;
    /** Folder of the last export of this session, or null to start in the platform default. */
    private File lastFolder;

    /** The dialogs of the PDF export. */
    FileChooserExportDialogs(Component owner) {
        this(owner, TITLE, new FileNameExtensionFilter("PDF documents (*.pdf)", "pdf"));
    }

    private FileChooserExportDialogs(Component owner, String title, FileNameExtensionFilter filter) {
        this.owner = Objects.requireNonNull(owner, "Owner must not be null.");
        this.title = title;
        this.filter = filter;
    }

    /** The file dialogs of the iCalendar export. */
    static FileChooserExportDialogs forICalendar(Component owner) {
        return new FileChooserExportDialogs(owner, ICALENDAR_TITLE,
                new FileNameExtensionFilter("iCalendar files (*.ics)", "ics"));
    }

    @Override
    public Path chooseDestination(Path suggested) {
        JFileChooser chooser = lastFolder == null ? new JFileChooser() : new JFileChooser(lastFolder);
        chooser.setDialogTitle(title);
        chooser.setDialogType(JFileChooser.SAVE_DIALOG);
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setMultiSelectionEnabled(false);
        // The filter only lists files of the format: the action itself gives the name its extension.
        chooser.setFileFilter(filter);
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
        Object[] options = {REPLACE, CANCEL};
        int answer = JOptionPane.showOptionDialog(owner,
                "\"" + file.getFileName() + "\" already exists in " + file.getParent() + ".\n"
                        + "Do you want to replace it?",
                title, JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null, options, CANCEL);
        return answer == 0;
    }

    @Override
    public void showProblem(String message) {
        JOptionPane.showMessageDialog(owner, message, title, JOptionPane.ERROR_MESSAGE);
    }
}
