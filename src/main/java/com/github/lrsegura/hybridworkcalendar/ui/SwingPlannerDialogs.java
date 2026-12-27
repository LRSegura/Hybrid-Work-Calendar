package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileNameExtensionFilter;

import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.RegisteredDay;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** The planner's dialogs as standard application-modal Swing dialogs, owned by the window of a component. */
final class SwingPlannerDialogs implements PlannerDialogs {

    private final Component parent;
    /** Folder of the last imported file of this session, or null to start in the platform default. */
    private File lastImportFolder;

    SwingPlannerDialogs(Component parent) {
        this.parent = Objects.requireNonNull(parent, "Parent must not be null.");
    }

    @Override
    public boolean confirmReplacePlan(Messages messages, boolean readable) {
        return confirm(messages, readable ? "planner.replace.question" : "planner.replace.question.unreadable",
                "planner.replace.confirm");
    }

    @Override
    public boolean confirmDeletePlan(Messages messages) {
        return confirm(messages, "planner.delete.question", "planner.delete.confirm");
    }

    /** Cancel is the default, so that Enter alone never discards the saved plan. */
    private boolean confirm(Messages messages, String questionKey, String confirmKey) {
        String cancel = messages.text("export.cancel");
        Object[] options = {messages.text(confirmKey), cancel};
        return JOptionPane.showOptionDialog(parent, messages.text(questionKey), messages.text("planning.VACATION_PLANNER"),
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, cancel) == 0;
    }

    @Override
    public void manageHolidays(Messages messages, HolidayCalendar holidays, LocalDate proposed, HolidaySaver saver,
            ImportAnalyzer analyzer) {
        Window owner = SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, messages.text("holidays.title"), JDialog.ModalityType.APPLICATION_MODAL);
        HolidayManagerPanel panel = new HolidayManagerPanel(messages, holidays, proposed, saver,
                (category, registered, year) -> importDays(dialog, messages, category, registered, year, analyzer),
                dialog::dispose);
        // While a save is under way the window stays, so that its outcome is seen.
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                panel.getInitialFocus().requestFocusInWindow();
            }

            @Override
            public void windowClosing(WindowEvent event) {
                panel.cancel();
            }
        });
        show(dialog, panel, owner);
    }

    /** Shows the import dialog over the manager, which waits for it. */
    private List<RegisteredDay> importDays(JDialog manager, Messages messages, DayCategory category,
            HolidayCalendar registered, int year, ImportAnalyzer analyzer) {
        JDialog dialog = new JDialog(manager, messages.text("import.title"), JDialog.ModalityType.APPLICATION_MODAL);
        List<RegisteredDay> chosen = new ArrayList<>();
        ImportPanel panel = new ImportPanel(messages, category, registered, year, analyzer,
                () -> chooseCalendar(dialog, messages), days -> {
                    chosen.addAll(days);
                    dialog.dispose();
                }, dialog::dispose);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                panel.getInitialFocus().requestFocusInWindow();
            }

            @Override
            public void windowClosing(WindowEvent event) {
                // An analysis under way is given up.
                panel.cancel();
            }
        });
        show(dialog, panel, manager);
        return List.copyOf(chosen);
    }

    /** Asks for an iCalendar file to open, or returns null if the user cancels. */
    private Path chooseCalendar(Component owner, Messages messages) {
        JFileChooser chooser = lastImportFolder == null ? new JFileChooser() : new JFileChooser(lastImportFolder);
        chooser.setDialogTitle(messages.text("import.choose.title"));
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setMultiSelectionEnabled(false);
        chooser.setFileFilter(new FileNameExtensionFilter(messages.text("export.ics.dialog.filter"), "ics"));
        if (chooser.showOpenDialog(owner) != JFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
            return null;
        }
        lastImportFolder = chooser.getSelectedFile().getParentFile();
        return chooser.getSelectedFile().toPath();
    }

    @Override
    public Optional<VacationRequest> findBestDates(Messages messages, int days, LocalDate first, LocalDate last,
            Supplier<VacationSearchPanel.Inputs> inputs) {
        Window owner = SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, messages.text("search.title"), JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        VacationRequest[] chosen = new VacationRequest[1];
        VacationSearchPanel panel = new VacationSearchPanel(messages, days, first, last, inputs, request -> {
            chosen[0] = request;
            dialog.dispose();
        }, dialog::dispose);
        dialog.getRootPane().setDefaultButton(panel.getSearchButton());
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                panel.getInitialFocus().requestFocusInWindow();
            }
        });
        show(dialog, panel, owner);
        return Optional.ofNullable(chosen[0]);
    }

    /** Modal: returns once the dialog is closed, in whichever way. */
    private static void show(JDialog dialog, JPanel content, Window owner) {
        dialog.setContentPane(content);
        dialog.pack();
        dialog.setMinimumSize(dialog.getSize());
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }
}
