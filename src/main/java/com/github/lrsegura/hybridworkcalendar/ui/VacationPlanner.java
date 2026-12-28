package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.formdev.flatlaf.FlatClientProperties;
import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.PlannerDates;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult;
import com.github.lrsegura.hybridworkcalendar.i18n.FileProblems;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedValue;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.imports.CalendarImporter;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis;
import com.github.lrsegura.hybridworkcalendar.imports.ImportSource;

/**
 * The vacation planner of the main window (RF-17): its settings section, which takes the place of
 * the cycle settings, its {@link VacationSummaryPanel} and what their controls do.
 *
 * <p>Choosing a date and editing the number of days change only the simulation of the
 * {@link PlannerState}, at once and in memory. Only Save plan, Delete saved plan and applying the
 * holidays write the file, through the background runner of the window, and the state follows the
 * file: it changes after a successful write and stays as it was after a failed one. While one of
 * these is under way the others are disabled; the simulation can still be edited, and is kept.
 */
final class VacationPlanner {

    private final PlannerState state;
    private final ApplicationConfigStore configStore;
    private final Host host;
    private final CalendarImporter importer = new CalendarImporter();
    private PlannerDialogs dialogs;
    private Messages messages;
    private boolean busy;
    /** The explanation of a date that cannot be chosen, cleared by the next valid choice. */
    private Localizable dateProblem;

    private final JSpinner daysSpinner;
    private final JLabel daysCaption = new JLabel();
    private final JLabel startCaption = new JLabel();
    private final JLabel startLabel = new JLabel();
    private final JPanel startField = new JPanel(new BorderLayout());
    private final JButton findButton = new JButton();
    private final JButton holidaysButton = new JButton();
    private final JButton optionsButton = new JButton();
    private final JButton saveButton = new JButton();
    private final JPopupMenu optionsMenu = new JPopupMenu();
    private final JMenuItem clearItem = new JMenuItem();
    private final JMenuItem restoreItem = new JMenuItem();
    private final JMenuItem deleteItem = new JMenuItem();
    private final JPanel section;
    private final VacationSummaryPanel summary;

    /** What the planner needs from the window. */
    interface Host {

        /** Takes the current date if it has changed, before an action that depends on it. */
        void refreshDate();

        /** Runs a file operation in the background, after those already queued. */
        void runInBackground(FileOperation operation, Runnable onSuccess, Consumer<IOException> onFailure);

        void showInfo(Localizable message);

        void showError(Localizable message);

        /** Clears the status line if it still shows a message. */
        void clearStatus(Localizable shown);

        /** Called after any change of the holidays, the saved plan or the simulation. */
        void plannerChanged();

        /** The first day of the month shown, or of the year in the annual view, that is not past. */
        LocalDate firstShownDate();

        /** The last day of the month shown, or of the year in the annual view. */
        LocalDate lastShownDate();

        /** Shows the month of a date, or its year, in the current view. */
        void showDate(LocalDate date);

        /** A date of the period shown, proposed when a holiday is registered. */
        LocalDate proposedDate();
    }

    @FunctionalInterface
    interface FileOperation {

        void run() throws IOException;
    }

    /**
     * Creates the planner.
     *
     * @param daysSpinner a spinner for {@link VacationRequest#MIN_DAYS} to {@link VacationRequest#MAX_DAYS},
     *                    in the style of the window's other spinners
     */
    VacationPlanner(PlannerState state, ApplicationConfigStore configStore, JSpinner daysSpinner, Host host,
            PlannerDialogs dialogs, Messages messages) {
        this.state = Objects.requireNonNull(state, "State must not be null.");
        this.configStore = Objects.requireNonNull(configStore, "Configuration store must not be null.");
        this.daysSpinner = Objects.requireNonNull(daysSpinner, "Spinner must not be null.");
        this.host = Objects.requireNonNull(host, "Host must not be null.");
        this.dialogs = Objects.requireNonNull(dialogs, "Dialogs must not be null.");
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        this.summary = new VacationSummaryPanel(state, messages);
        this.section = createSection();
        installActions();
        applyLanguage(messages);
    }

    // ---- Construction ----------------------------------------------------------------------

    private JPanel createSection() {
        daysCaption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_FIELD_CAPTION);
        daysCaption.setLabelFor(daysSpinner);
        startCaption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_FIELD_CAPTION);
        startCaption.setLabelFor(startLabel);
        startField.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_READ_ONLY_FIELD);
        startField.setFocusable(false);
        startField.add(startLabel, BorderLayout.CENTER);

        saveButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_PRIMARY_BUTTON);
        for (JButton button : new JButton[] {findButton, holidaysButton, optionsButton}) {
            button.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);
        }
        JPanel controls = new JPanel(new ActionRowLayout(0, CalendarStyle.scale(6)));
        controls.setOpaque(false);
        controls.add(MainPanel.labeledField(daysCaption, daysSpinner));
        controls.add(MainPanel.labeledField(startCaption, MainPanel.framedReadOnlyField(startField)),
                ActionRowLayout.WITH_PREVIOUS);
        controls.add(MainPanel.buttonRow(findButton, holidaysButton, optionsButton, saveButton), ActionRowLayout.ACTIONS);

        JPanel created = new JPanel(new StackLayout(CalendarStyle.scale(4)));
        created.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECTION);
        created.add(controls);
        return created;
    }

    private void installActions() {
        VacationDaysFormatter formatter = VacationDaysFormatter.install(daysSpinner, this::daysEdited);
        textField().getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                textChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                textChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                // Attributes only: the text is the same.
            }

            private void textChanged() {
                // A value being shown is reported once, when it is complete.
                if (!formatter.isShowing()) {
                    daysEdited();
                }
            }
        });
        findButton.addActionListener(event -> findBestDates());
        holidaysButton.addActionListener(event -> manageHolidays());
        saveButton.addActionListener(event -> save());
        optionsMenu.add(clearItem);
        optionsMenu.add(restoreItem);
        optionsMenu.addSeparator();
        optionsMenu.add(deleteItem);
        optionsButton.addActionListener(event -> optionsMenu.show(optionsButton, 0, optionsButton.getHeight()));
        clearItem.addActionListener(event -> clear());
        restoreItem.addActionListener(event -> restore());
        deleteItem.addActionListener(event -> delete());
    }

    // ---- Simulation ------------------------------------------------------------------------

    /** Called when the planner is shown: the first time in a session it starts from the saved plan. */
    void enter() {
        state.startDraft();
        showDraftDays();
        changed();
    }

    /** A date was chosen in a calendar: it becomes the start, or the reason it cannot is shown. */
    void chooseDate(LocalDate date) {
        host.refreshDate();
        LocalizedMessage problem = !PlannerDates.isSupported(date) ? LocalizedMessage.of("planner.date.unsupported")
                : !state.getHorizon().includes(date) ? LocalizedMessage.of("planner.date.past")
                : state.getHolidays().isWorkingDay(date) ? null
                : LocalizedMessage.of(state.getHolidays().isHoliday(date) ? "planner.date.holiday"
                        : state.getHolidays().isCompanyDay(date) ? "planner.date.companyDay" : "planner.date.weekend",
                        LocalizedValue.mediumDateInSentence(date));
        if (problem != null) {
            dateProblem = problem;
            host.showError(problem);
            return;
        }
        clearDateProblem();
        state.setDraftStart(date);
        changed();
    }

    private void clearDateProblem() {
        if (dateProblem != null) {
            host.clearStatus(dateProblem);
            dateProblem = null;
        }
    }

    /** Reads the text of the field, at every change, by the same rule that commits it. */
    private void daysEdited() {
        Integer days = VacationDaysFormatter.parse(textField().getText());
        if (!Objects.equals(days, state.getDraftDays())) {
            state.setDraftDays(days);
            changed();
        }
    }

    /** Shows the number of days of the simulation, replacing text that is not valid. */
    private void showDraftDays() {
        Integer days = state.getDraftDays();
        if (days != null) {
            daysSpinner.setValue(days);
            // Setting the same value does not replace invalid text still being edited.
            textField().setValue(days);
        }
    }

    /** Applies a request to the simulation only, as choosing its start and typing its days would. */
    void simulate(VacationRequest request) {
        clearDateProblem();
        state.setDraft(request);
        showDraftDays();
        changed();
    }

    /** Searches with the days typed, whatever the start is; the result becomes the simulation. */
    private void findBestDates() {
        host.refreshDate();
        Integer days = state.getDraftDays();
        if (days == null) {
            return;
        }
        dialogs.findBestDates(messages, days, host.firstShownDate(), host.lastShownDate(), this::searchInputs)
                .ifPresent(request -> {
                    host.refreshDate();
                    if (!state.getHorizon().includes(request.start())) {
                        // The day changed as the dialog closed.
                        dateProblem = LocalizedMessage.of("planner.date.past");
                        host.showError(dateProblem);
                        return;
                    }
                    simulate(request);
                    host.showDate(request.start());
                });
    }

    /** What a search depends on now, the current date included. */
    private VacationSearchPanel.Inputs searchInputs() {
        host.refreshDate();
        return new VacationSearchPanel.Inputs(state.getHolidays(), state.getSchedule(), state.getHorizon());
    }

    private void clear() {
        clearDateProblem();
        state.setDraftStart(null);
        changed();
    }

    private void restore() {
        state.getSaved().ifPresent(this::simulate);
    }

    // ---- File operations -------------------------------------------------------------------

    private void save() {
        host.refreshDate();
        if (busy || !isDraftValid() || state.isDraftSaved()) {
            return;
        }
        // Entries that could not be read are saved data too: they are not replaced without asking.
        if (state.hasSavedEntry()) {
            if (!dialogs.confirmReplacePlan(messages, state.getSaved().isPresent())) {
                return;
            }
            // The day may have changed while the question was open; the summary tells why then.
            host.refreshDate();
            if (!isDraftValid()) {
                return;
            }
        }
        // Captured here: what is edited while it is saved stays an unsaved simulation, and a start
        // that passes meanwhile is that of a vacation already accepted.
        VacationRequest captured = state.getDraftRequest().orElseThrow();
        run(() -> configStore.saveVacation(captured), () -> {
            state.setSaved(captured);
            changed();
            host.showInfo(LocalizedMessage.of(state.isDraftSaved() ? "planner.saved" : "planner.saved.pendingChanges"));
        }, reason -> host.showError(LocalizedMessage.of("planner.saveFailed", reason)));
    }

    private boolean isDraftValid() {
        return state.getDraftOutcome().orElse(null) instanceof VacationResult;
    }

    private void delete() {
        if (busy || !state.hasSavedEntry() || !dialogs.confirmDeletePlan(messages)) {
            return;
        }
        Optional<VacationRequest> deleted = state.getSaved();
        run(configStore::deleteVacation, () -> {
            state.setSaved(null);
            if (deleted.isPresent() && state.getDraftRequest().equals(deleted)) {
                state.setDraftStart(null);
            }
            changed();
            host.showInfo(LocalizedMessage.of("planner.deleted"));
        }, reason -> host.showError(LocalizedMessage.of("planner.deleteFailed", reason)));
    }

    private void manageHolidays() {
        if (!busy) {
            dialogs.manageHolidays(messages, state.getHolidays(), host.proposedDate(), this::saveHolidays,
                    this::analyzeCalendar);
        }
    }

    /** Reads a calendar on the file executor; the state and the file do not change. */
    private void analyzeCalendar(ImportSource source, int firstYear, int lastYear, BooleanSupplier cancelled,
            Consumer<ImportAnalysis> onAnalyzed, Consumer<Localizable> onFailed) {
        ImportAnalysis[] analysis = new ImportAnalysis[1];
        host.runInBackground(() -> analysis[0] = importer.analyze(source, firstYear, lastYear, cancelled),
                () -> onAnalyzed.accept(analysis[0]), failure -> onFailed.accept(FileProblems.describe(failure)));
    }

    private void saveHolidays(HolidayCalendar holidays, Runnable onSaved, Consumer<Localizable> onFailed) {
        run(() -> configStore.saveHolidays(holidays), () -> {
            state.setHolidays(holidays);
            changed();
            LocalizedMessage saved = LocalizedMessage.of("planner.holidaysSaved");
            LocalizedMessage planProblem = savedPlanProblem();
            if (planProblem == null) {
                host.showInfo(saved);
            } else {
                host.showError(LocalizedMessage.of("status.twoSentences", saved, planProblem));
            }
            onSaved.run();
        }, onFailed::accept);
    }

    private void run(FileOperation operation, Runnable onSuccess, Consumer<LocalizedMessage> onFailure) {
        setBusy(true);
        host.runInBackground(operation, () -> {
            setBusy(false);
            onSuccess.run();
        }, failure -> {
            setBusy(false);
            onFailure.accept(FileProblems.describe(failure));
        });
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        updateControls();
    }

    /** Why the saved plan has no result, such as a start that is now a holiday, or null. */
    LocalizedMessage savedPlanProblem() {
        return state.getSavedOutcome().map(VacationSummaryPanel::problemOf)
                .map(problem -> LocalizedMessage.of("planner.savedPlanInvalid", problem)).orElse(null);
    }

    // ---- Presentation ----------------------------------------------------------------------

    private void changed() {
        refresh();
        host.plannerChanged();
    }

    /** Shows the current state, for example after the schedule changed. */
    void refresh() {
        summary.refresh();
        updateControls();
    }

    private void updateControls() {
        LocalDate start = state.getDraftStart();
        startLabel.setText(start == null ? messages.text("planner.start.none") : messages.compactDate(start));
        startLabel.setForeground(start == null ? CalendarStyle.color(CalendarStyle.SECONDARY_TEXT)
                : UIManager.getColor("Label.foreground"));
        boolean valid = isDraftValid();
        saveButton.setEnabled(!busy && valid && !state.isDraftSaved());
        saveButton.setToolTipText(messages.text(!valid ? "planner.save.tooltip.invalid"
                : state.isDraftSaved() ? "planner.save.tooltip.unchanged" : "planner.save.tooltip"));
        findButton.setEnabled(state.getDraftDays() != null);
        holidaysButton.setEnabled(!busy);
        clearItem.setEnabled(start != null);
        restoreItem.setEnabled(state.getSaved().isPresent() && !state.isDraftSaved());
        deleteItem.setEnabled(!busy && state.hasSavedEntry());
    }

    void applyLanguage(Messages messages) {
        this.messages = messages;
        daysCaption.setText(messages.text("planner.days"));
        daysCaption.setDisplayedMnemonic(messages.mnemonic("planner.days.mnemonic"));
        daysSpinner.setToolTipText(messages.format("planner.days.tooltip", VacationRequest.MIN_DAYS, VacationRequest.MAX_DAYS));
        textField().getAccessibleContext().setAccessibleName(messages.text("planner.days"));
        startCaption.setText(messages.text("planner.start"));
        String startTooltip = messages.text("planner.start.tooltip");
        startField.setToolTipText(startTooltip);
        startLabel.setToolTipText(startTooltip);
        startField.getAccessibleContext().setAccessibleName(messages.text("planner.start"));
        applyButton(findButton, "planner.find");
        findButton.setToolTipText(messages.text("planner.find.tooltip"));
        applyButton(holidaysButton, "planner.holidays");
        holidaysButton.setToolTipText(messages.text("planner.holidays.tooltip"));
        applyButton(optionsButton, "planner.options");
        optionsButton.setToolTipText(messages.text("planner.options.tooltip"));
        applyButton(saveButton, "planner.save");
        clearItem.setText(messages.text("planner.clear"));
        restoreItem.setText(messages.text("planner.restore"));
        deleteItem.setText(messages.text("planner.delete"));
        summary.applyLanguage(messages);
        updateControls();
    }

    private void applyButton(JButton button, String key) {
        button.setText(messages.text(key));
        button.setMnemonic(messages.mnemonic(key + ".mnemonic"));
    }

    /** Takes the installed theme; the menu is not part of the window while it is closed. */
    void refreshTheme() {
        SwingUtilities.updateComponentTreeUI(optionsMenu);
        summary.refreshTheme();
        updateControls();
    }

    /** Fits the start field to the widest text it shows, and to the height of the other fields. */
    void updateMeasuredSizes(MainPanel.ReadOnlyFieldSizer sizer) {
        sizer.size(startField, startLabel, messages.text("planner.start.none"),
                messages.compactDate(LocalDate.of(2026, 9, 30)));
    }

    private JFormattedTextField textField() {
        return ((JSpinner.DefaultEditor) daysSpinner.getEditor()).getTextField();
    }

    JComponent getSection() {
        return section;
    }

    VacationSummaryPanel getSummary() {
        return summary;
    }

    PlannerState getState() {
        return state;
    }

    // ---- Accessors for tests ---------------------------------------------------------------

    void setDialogs(PlannerDialogs dialogs) {
        this.dialogs = Objects.requireNonNull(dialogs, "Dialogs must not be null.");
    }

    JSpinner getDaysSpinner() {
        return daysSpinner;
    }

    String getStartText() {
        return startLabel.getText();
    }

    JButton getFindButton() {
        return findButton;
    }

    JButton getHolidaysButton() {
        return holidaysButton;
    }

    JButton getOptionsButton() {
        return optionsButton;
    }

    JButton getSaveButton() {
        return saveButton;
    }

    JMenuItem getClearItem() {
        return clearItem;
    }

    JMenuItem getRestoreItem() {
        return restoreItem;
    }

    JMenuItem getDeleteItem() {
        return deleteItem;
    }

    boolean isBusy() {
        return busy;
    }
}
