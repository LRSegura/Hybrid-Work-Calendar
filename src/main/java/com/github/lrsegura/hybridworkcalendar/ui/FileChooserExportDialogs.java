package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.io.File;
import java.nio.file.Path;
import java.util.Objects;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * The dialogs of {@link PdfExportAction}, owned by the main window: a standard save dialog, the
 * confirmation before replacing a file, and the explanation of a file that cannot be used.
 *
 * <p>The save dialog is created for each export, in the theme installed at that moment. It opens
 * in the folder last used in this session; no folder is saved in the configuration.
 */
final class FileChooserExportDialogs implements PdfExportAction.Dialogs {

    static final String TITLE = "Export calendar to PDF";
    private static final String REPLACE = "Replace";
    private static final String CANCEL = "Cancel";

    private final Component owner;
    /** Folder of the last export of this session, or null to start in the platform default. */
    private File lastFolder;

    FileChooserExportDialogs(Component owner) {
        this.owner = Objects.requireNonNull(owner, "Owner must not be null.");
    }

    @Override
    public Path chooseDestination(Path suggested) {
        JFileChooser chooser = lastFolder == null ? new JFileChooser() : new JFileChooser(lastFolder);
        chooser.setDialogTitle(TITLE);
        chooser.setDialogType(JFileChooser.SAVE_DIALOG);
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setMultiSelectionEnabled(false);
        // The filter only lists PDF files: the action itself gives the name its .pdf extension.
        chooser.setFileFilter(new FileNameExtensionFilter("PDF documents (*.pdf)", "pdf"));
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
                TITLE, JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null, options, CANCEL);
        return answer == 0;
    }

    @Override
    public void showProblem(String message) {
        JOptionPane.showMessageDialog(owner, message, TITLE, JOptionPane.ERROR_MESSAGE);
    }
}
