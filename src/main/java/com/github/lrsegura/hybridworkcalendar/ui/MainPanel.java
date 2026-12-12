package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.config.ScheduleConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Content of the main window: cycle controls, month navigation, the calendar, the legend and the
 * active cycle information. It coordinates four separate kinds of state:
 *
 * <ul>
 *     <li>pending: the spinner values and the selected week, which change nothing by themselves;</li>
 *     <li>active: the {@link WorkSchedule} applied by the last successful Generate, if any;</li>
 *     <li>persisted: the configuration file, written only by Generate and Reset;</li>
 *     <li>presentation: the visible month (the hover is owned by the calendar panel).</li>
 * </ul>
 *
 * <p>File operations run on the given executor, outside the Event Dispatch Thread, one at a time:
 * Generate and Reset are disabled while one is in progress. A new state becomes active only after
 * it has been saved, so a failed write leaves both the file and the active cycle unchanged.
 *
 * <p>It is a panel rather than part of the window so that this coordination can be tested headless.
 */
final class MainPanel extends JPanel {

    private static final Pattern WHOLE_NUMBER = Pattern.compile("\\d{1,9}");
    private static final String GENERATE_TOOLTIP = "Apply the cycle, starting with the selected week as the first on-site week";
    private static final String GENERATE_DISABLED_TOOLTIP = "Select the first on-site week in the calendar first";

    private final Clock clock;
    private final ScheduleConfigStore configStore;
    private final Executor ioExecutor;
    private final CalendarPanel calendarPanel = new CalendarPanel();
    private final JSpinner remoteWeeksSpinner = createWeeksSpinner(WorkSchedule.DEFAULT_REMOTE_WEEKS);
    private final JSpinner onSiteWeeksSpinner = createWeeksSpinner(WorkSchedule.DEFAULT_ON_SITE_WEEKS);
    private final JButton generateButton = new JButton("Generate");
    private final JButton resetButton = new JButton("Reset");
    private final JLabel selectedWeekLabel = new JLabel();
    private final JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
    private final JButton previousMonthButton = new JButton("<");
    private final JButton nextMonthButton = new JButton(">");
    private final JButton todayButton = new JButton("Today");
    private final JLabel activeCycleLabel = new JLabel();
    private final JTextArea statusArea = createStatusArea();

    private CalendarMonth visibleMonth;
    /** Pending reference chosen in the calendar; it does not change the active cycle by itself. */
    private LocalDate selectedWeekStart;
    /** Cycle applied by the last successful Generate or restored at startup, or null. */
    private WorkSchedule activeSchedule;
    /** True while a file operation is running; no other one may start meanwhile. */
    private boolean busy;

    /**
     * Creates the content and starts restoring the saved cycle in the background.
     *
     * @param clock       source of the current date
     * @param configStore where the applied cycle is saved
     * @param ioExecutor  runs file operations outside the Event Dispatch Thread
     */
    MainPanel(Clock clock, ScheduleConfigStore configStore, Executor ioExecutor) {
        super(new BorderLayout());
        this.clock = Objects.requireNonNull(clock, "Clock must not be null.");
        this.configStore = Objects.requireNonNull(configStore, "Configuration store must not be null.");
        this.ioExecutor = Objects.requireNonNull(ioExecutor, "Executor must not be null.");

        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.add(createConfigurationPanel(), BorderLayout.NORTH);
        headerPanel.add(createNavigationPanel(), BorderLayout.CENTER);
        add(headerPanel, BorderLayout.NORTH);
        add(calendarPanel, BorderLayout.CENTER);
        add(createFooterPanel(), BorderLayout.SOUTH);

        calendarPanel.setWeekSelectionListener(this::onWeekSelected);
        remoteWeeksSpinner.addChangeListener(event -> showPendingHint());
        onSiteWeeksSpinner.addChangeListener(event -> showPendingHint());
        generateButton.addActionListener(event -> generate());
        resetButton.addActionListener(event -> reset());

        showMonth(currentMonth());
        updateLabels();
        runInBackground(configStore::load, this::applyLoadResult,
                failure -> showError(ScheduleConfigStore.describe(failure)));
    }

    // ---- Actions ---------------------------------------------------------------------------

    private void applyLoadResult(ConfigLoadResult result) {
        switch (result.status()) {
            case RESTORED -> {
                WorkSchedule restored = result.schedule().orElseThrow();
                resetSpinner(remoteWeeksSpinner, restored.getRemoteWeeks());
                resetSpinner(onSiteWeeksSpinner, restored.getOnSiteWeeks());
                selectedWeekStart = restored.getReferenceWeekStart();
                calendarPanel.setSelectedWeekStart(selectedWeekStart);
                activate(restored);
                showInfo("Restored the saved cycle.");
            }
            case INVALID, UNAVAILABLE -> showError(result.warning().orElseThrow());
            case CREATED, NO_CYCLE -> updateLabels();
        }
    }

    private void generate() {
        if (busy) {
            return;
        }
        Integer remoteWeeks = readWeeks(remoteWeeksSpinner, "Remote weeks");
        if (remoteWeeks == null) {
            return;
        }
        Integer onSiteWeeks = readWeeks(onSiteWeeksSpinner, "On-site weeks");
        if (onSiteWeeks == null) {
            return;
        }
        if (selectedWeekStart == null) {
            showError("Select the first on-site week in the calendar before generating.");
            return;
        }
        WorkSchedule candidate;
        try {
            candidate = new WorkSchedule(selectedWeekStart, remoteWeeks, onSiteWeeks);
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
            return;
        }
        runInBackground(() -> {
            configStore.save(candidate);
            return null;
        }, saved -> {
            activate(candidate);
            showInfo("Calendar generated and saved.");
        }, failure -> showError("Could not save the cycle (" + ScheduleConfigStore.describe(failure)
                + "). The previous cycle is still active."));
    }

    private void activate(WorkSchedule schedule) {
        activeSchedule = schedule;
        calendarPanel.setWorkSchedule(activeSchedule);
        updateLabels();
    }

    private void reset() {
        if (busy) {
            return;
        }
        runInBackground(() -> {
            configStore.saveWithoutCycle();
            return null;
        }, saved -> resetInMemory(), failure -> showError("Could not reset the saved configuration ("
                + ScheduleConfigStore.describe(failure) + "). The current cycle and selection were not changed."));
    }

    private void resetInMemory() {
        activeSchedule = null;
        selectedWeekStart = null;
        calendarPanel.setWorkSchedule(null);
        calendarPanel.setSelectedWeekStart(null);
        resetSpinner(remoteWeeksSpinner, WorkSchedule.DEFAULT_REMOTE_WEEKS);
        resetSpinner(onSiteWeeksSpinner, WorkSchedule.DEFAULT_ON_SITE_WEEKS);
        showMonth(currentMonth());
        updateLabels();
        showInfo(" ");
    }

    private void onWeekSelected(LocalDate weekStart) {
        selectedWeekStart = weekStart;
        updateLabels();
        showPendingHint();
    }

    private void showMonth(CalendarMonth month) {
        visibleMonth = month;
        monthLabel.setText(month.getDisplayName());
        calendarPanel.showMonth(month, LocalDate.now(clock));
    }

    private CalendarMonth currentMonth() {
        return new CalendarMonth(YearMonth.now(clock));
    }

    /**
     * Runs a file operation on the I/O executor and handles its outcome on the Event Dispatch
     * Thread. Unexpected (non-I/O) failures are programming errors and are rethrown.
     */
    private <T> void runInBackground(Callable<T> operation, Consumer<T> onSuccess, Consumer<IOException> onFailure) {
        setBusy(true);
        SwingWorker<T, Void> worker = new SwingWorker<>() {
            @Override
            protected T doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                setBusy(false);
                T result;
                try {
                    result = get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException exception) {
                    if (exception.getCause() instanceof IOException ioException) {
                        onFailure.accept(ioException);
                        return;
                    }
                    throw new IllegalStateException("Unexpected failure in a configuration operation.",
                            exception.getCause());
                }
                onSuccess.accept(result);
            }
        };
        ioExecutor.execute(worker);
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        updateLabels();
    }

    // ---- Validation ------------------------------------------------------------------------

    /**
     * Reads and confirms the text being edited in a spinner. Swing number formatters accept
     * input such as {@code 2.5} or {@code 2abc} and silently truncate it, so the text is checked
     * strictly here before it becomes the spinner value.
     *
     * @return the number of weeks, or null after showing an error
     */
    private Integer readWeeks(JSpinner spinner, String fieldName) {
        String text = textField(spinner).getText().strip();
        if (WHOLE_NUMBER.matcher(text).matches()) {
            int weeks = Integer.parseInt(text);
            if (weeks >= WorkSchedule.MIN_WEEKS && weeks <= WorkSchedule.MAX_WEEKS) {
                spinner.setValue(weeks);
                return weeks;
            }
        }
        showError(fieldName + " must be a whole number between " + WorkSchedule.MIN_WEEKS
                + " and " + WorkSchedule.MAX_WEEKS + ".");
        textField(spinner).requestFocusInWindow();
        return null;
    }

    private static void resetSpinner(JSpinner spinner, int value) {
        spinner.setValue(value);
        // Setting the model value does not replace invalid text still being edited.
        textField(spinner).setValue(value);
    }

    // ---- Labels and messages ---------------------------------------------------------------

    private void updateLabels() {
        selectedWeekLabel.setText("Selected week: "
                + (selectedWeekStart == null ? "None" : WeekRangeFormat.format(selectedWeekStart)));
        activeCycleLabel.setText("Active cycle: "
                + (activeSchedule == null ? "None" : describe(activeSchedule)));
        generateButton.setEnabled(selectedWeekStart != null && !busy);
        generateButton.setToolTipText(selectedWeekStart == null ? GENERATE_DISABLED_TOOLTIP : GENERATE_TOOLTIP);
        resetButton.setEnabled(!busy);
    }

    private void showPendingHint() {
        if (selectedWeekStart == null) {
            return;
        }
        boolean pendingDiffers = activeSchedule == null
                || !selectedWeekStart.equals(activeSchedule.getReferenceWeekStart())
                || !Objects.equals(remoteWeeksSpinner.getValue(), activeSchedule.getRemoteWeeks())
                || !Objects.equals(onSiteWeeksSpinner.getValue(), activeSchedule.getOnSiteWeeks());
        if (pendingDiffers) {
            showInfo("Press Generate to apply the cycle.");
        }
    }

    private void showInfo(String message) {
        showStatus(message, CalendarStyle.STATUS_INFO_TEXT);
    }

    private void showError(String message) {
        showStatus(message, CalendarStyle.STATUS_ERROR_TEXT);
    }

    private void showStatus(String message, Color color) {
        statusArea.setForeground(color);
        statusArea.setText(message);
        statusArea.revalidate();
    }

    static String describe(WorkSchedule schedule) {
        return countOf(schedule.getRemoteWeeks(), "remote week") + " + "
                + countOf(schedule.getOnSiteWeeks(), "on-site week")
                + ", starting with the week of " + WeekRangeFormat.format(schedule.getReferenceWeekStart());
    }

    private static String countOf(int count, String unit) {
        return count + " " + unit + (count == 1 ? "" : "s");
    }

    // ---- Construction ----------------------------------------------------------------------

    private static JSpinner createWeeksSpinner(int initialValue) {
        JSpinner spinner = new JSpinner(
                new SpinnerNumberModel(initialValue, WorkSchedule.MIN_WEEKS, WorkSchedule.MAX_WEEKS, 1));
        textField(spinner).setColumns(3);
        return spinner;
    }

    private static JFormattedTextField textField(JSpinner spinner) {
        return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
    }

    private JPanel createConfigurationPanel() {
        JLabel remoteWeeksLabel = new JLabel("Remote weeks");
        remoteWeeksLabel.setLabelFor(remoteWeeksSpinner);
        remoteWeeksLabel.setDisplayedMnemonic(KeyEvent.VK_R);
        remoteWeeksSpinner.setToolTipText("Number of consecutive remote weeks (1 to 52)");

        JLabel onSiteWeeksLabel = new JLabel("On-site weeks");
        onSiteWeeksLabel.setLabelFor(onSiteWeeksSpinner);
        onSiteWeeksLabel.setDisplayedMnemonic(KeyEvent.VK_O);
        onSiteWeeksSpinner.setToolTipText("Number of consecutive on-site weeks (1 to 52)");

        generateButton.setMnemonic(KeyEvent.VK_G);
        resetButton.setToolTipText("Remove the active cycle and restore the initial settings");

        JPanel controlsRow = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        controlsRow.add(remoteWeeksLabel);
        controlsRow.add(remoteWeeksSpinner);
        controlsRow.add(onSiteWeeksLabel);
        controlsRow.add(onSiteWeeksSpinner);
        controlsRow.add(generateButton);
        controlsRow.add(resetButton);

        selectedWeekLabel.setToolTipText("Click any day of a week, or use the arrow keys and Enter, "
                + "to choose the first on-site week.");
        JPanel selectionRow = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        selectionRow.add(selectedWeekLabel);

        JPanel configurationPanel = new JPanel();
        configurationPanel.setLayout(new BoxLayout(configurationPanel, BoxLayout.Y_AXIS));
        configurationPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
        configurationPanel.add(controlsRow);
        configurationPanel.add(selectionRow);
        return configurationPanel;
    }

    private JPanel createNavigationPanel() {
        previousMonthButton.setToolTipText("Previous month");
        previousMonthButton.getAccessibleContext().setAccessibleName("Previous month");
        previousMonthButton.addActionListener(event -> showMonth(visibleMonth.previous()));

        nextMonthButton.setToolTipText("Next month");
        nextMonthButton.getAccessibleContext().setAccessibleName("Next month");
        nextMonthButton.addActionListener(event -> showMonth(visibleMonth.next()));

        todayButton.setToolTipText("Go to the current month");
        todayButton.addActionListener(event -> showMonth(currentMonth()));

        monthLabel.setFont(monthLabel.getFont().deriveFont(Font.BOLD, CalendarStyle.MONTH_FONT_SIZE));

        JPanel leadingButtons = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        leadingButtons.add(previousMonthButton);

        JPanel trailingButtons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
        trailingButtons.add(nextMonthButton);
        trailingButtons.add(todayButton);

        // Three equal columns keep the month name centered in the window.
        JPanel navigationPanel = new JPanel(new GridLayout(1, 3, 8, 0));
        navigationPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        navigationPanel.add(leadingButtons);
        navigationPanel.add(monthLabel);
        navigationPanel.add(trailingButtons);
        return navigationPanel;
    }

    private JPanel createFooterPanel() {
        JPanel legendRow = new JPanel(new FlowLayout(FlowLayout.LEADING, 16, 0));
        legendRow.add(legendEntry(DayCell.modeName(WorkMode.REMOTE),
                DayCell.modeBackground(WorkMode.REMOTE), CalendarStyle.CELL_BORDER, 1));
        legendRow.add(legendEntry(DayCell.modeName(WorkMode.ON_SITE),
                DayCell.modeBackground(WorkMode.ON_SITE), CalendarStyle.CELL_BORDER, 1));
        legendRow.add(legendEntry("Non-working days",
                CalendarStyle.NON_WORKING_DAY_BACKGROUND, CalendarStyle.CELL_BORDER, 1));
        legendRow.add(legendEntry("Today", CalendarStyle.WORKING_DAY_BACKGROUND, CalendarStyle.TODAY_BORDER, 2));
        legendRow.add(legendEntry("Selected week",
                CalendarStyle.WORKING_DAY_BACKGROUND, CalendarStyle.ROW_SELECTION_BORDER, 3));

        JPanel activeCycleRow = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        activeCycleRow.add(activeCycleLabel);

        JPanel summaryRows = new JPanel(new GridLayout(2, 1, 0, 4));
        summaryRows.add(legendRow);
        summaryRows.add(activeCycleRow);

        // The status area wraps long messages, such as file problems, instead of cutting them off.
        JPanel footerPanel = new JPanel(new BorderLayout(0, 4));
        footerPanel.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
        footerPanel.add(summaryRows, BorderLayout.NORTH);
        footerPanel.add(statusArea, BorderLayout.CENTER);
        return footerPanel;
    }

    private static JTextArea createStatusArea() {
        JTextArea area = new JTextArea(" ");
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(UIManager.getFont("Label.font"));
        area.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        area.getAccessibleContext().setAccessibleName("Status");
        return area;
    }

    private static JLabel legendEntry(String text, Color fill, Color outline, int outlineWidth) {
        JLabel entry = new JLabel(text, new SwatchIcon(fill, outline, outlineWidth), SwingConstants.LEADING);
        entry.setIconTextGap(6);
        return entry;
    }

    // ---- Accessors for tests ---------------------------------------------------------------

    CalendarPanel getCalendarPanel() {
        return calendarPanel;
    }

    JSpinner getRemoteWeeksSpinner() {
        return remoteWeeksSpinner;
    }

    JSpinner getOnSiteWeeksSpinner() {
        return onSiteWeeksSpinner;
    }

    JButton getGenerateButton() {
        return generateButton;
    }

    JButton getResetButton() {
        return resetButton;
    }

    JButton getPreviousMonthButton() {
        return previousMonthButton;
    }

    JButton getNextMonthButton() {
        return nextMonthButton;
    }

    JButton getTodayButton() {
        return todayButton;
    }

    CalendarMonth getVisibleMonth() {
        return visibleMonth;
    }

    LocalDate getSelectedWeekStart() {
        return selectedWeekStart;
    }

    WorkSchedule getActiveSchedule() {
        return activeSchedule;
    }

    boolean isBusy() {
        return busy;
    }

    String getMonthText() {
        return monthLabel.getText();
    }

    String getSelectedWeekText() {
        return selectedWeekLabel.getText();
    }

    String getActiveCycleText() {
        return activeCycleLabel.getText();
    }

    String getStatusText() {
        return statusArea.getText();
    }

    Color getStatusColor() {
        return statusArea.getForeground();
    }
}
