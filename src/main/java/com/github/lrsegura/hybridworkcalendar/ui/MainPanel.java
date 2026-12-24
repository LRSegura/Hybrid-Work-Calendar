package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.config.ThemePreference;
import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.ui.ChevronIcon.Direction;

/**
 * Content of the main window: the cycle settings, the month toolbar, the calendar and the legend.
 * It coordinates four separate kinds of state:
 *
 * <ul>
 *     <li>pending: the schedule type, the spinner values, the on-site day and the selected week,
 *     which change nothing by themselves;</li>
 *     <li>active: the {@link WorkSchedule} applied by the last successful Generate, if any;</li>
 *     <li>persisted: the configuration file, written only by Generate and Reset;</li>
 *     <li>presentation: the calendar view (monthly or annual) and the navigation cursor, the
 *     month the monthly view shows and whose year the annual view shows (the hover is owned by the
 *     calendar panel). It is never saved: the application always starts in the monthly view of the
 *     current month.</li>
 * </ul>
 *
 * <p>The cycle settings section shows the pending controls and, in its header, the active cycle,
 * so the two are never confused. Only the controls of the chosen schedule type are shown: the
 * week counts for a weekly cycle, the on-site day for a single-day schedule. The hidden controls
 * keep their in-session values, which are neither validated nor saved. Navigation lives in a
 * separate toolbar, which also switches between the monthly calendar and the annual overview. Both
 * views show the same active schedule; only the monthly one selects the reference week, while
 * the annual one opens a month in the monthly view.
 *
 * <p>File operations run on the given executor, outside the Event Dispatch Thread, one at a time:
 * Generate and Reset are disabled while one is in progress. A new state becomes active only after
 * it has been saved, so a failed write leaves both the file and the active cycle unchanged.
 *
 * <p>A theme change only touches the presentation: {@link #refreshTheme()} takes the colors, icons
 * and sizes of the new theme and keeps every kind of state above, the status message included.
 *
 * <p>It is a panel rather than part of the window so that this coordination can be tested headless.
 */
final class MainPanel extends JPanel {

    private static final Pattern WHOLE_NUMBER = Pattern.compile("\\d{1,9}");
    private static final String GENERATE_TOOLTIP = "Apply the cycle, starting with the selected week as the first on-site week";
    private static final String GENERATE_DISABLED_TOOLTIP = "Select the first on-site week in the calendar first";
    private static final String SINGLE_DAY_GENERATE_TOOLTIP = "Apply the schedule: the chosen day of the selected week "
            + "is on-site, and again every four weeks";
    private static final String SINGLE_DAY_NO_WEEK_TOOLTIP = "Select the week of the on-site day in the calendar first";
    private static final String SINGLE_DAY_NO_DAY_TOOLTIP = "Choose the on-site day first";
    private static final String SELECTED_WEEK_TOOLTIP = "Click any day of a week, or use the arrow keys and Enter, "
            + "to choose the first on-site week.";
    private static final String SINGLE_DAY_SELECTED_WEEK_TOOLTIP = "Click any day of a week, or use the arrow keys "
            + "and Enter, to choose the week of the on-site day.";
    // In the annual view no week can be selected: the user is guided to open a month first.
    private static final String ANNUAL_GENERATE_DISABLED_TOOLTIP = "Open a month and select the first on-site week first";
    private static final String ANNUAL_SINGLE_DAY_NO_WEEK_TOOLTIP = "Open a month and select the week of the on-site "
            + "day first";
    private static final String ANNUAL_SELECTED_WEEK_TOOLTIP = "Open a month by clicking its name, then click a week "
            + "to choose the first on-site week.";
    private static final String ANNUAL_SINGLE_DAY_SELECTED_WEEK_TOOLTIP = "Open a month by clicking its name, then "
            + "click a week to choose the week of the on-site day.";
    private static final String NO_SELECTED_WEEK_TEXT = "Click a week in the calendar";
    private static final String NO_ACTIVE_CYCLE_TEXT = "No active cycle";
    private static final String WEEKLY_WEEK_CAPTION = "First on-site week";
    private static final String SINGLE_DAY_WEEK_CAPTION = "Reference week";
    private static final String NO_ON_SITE_DAY_TEXT = "Choose a day";
    private static final String SINGLE_DAY_DESCRIPTION = "One on-site day every four weeks: the chosen day of the "
            + "selected week is on-site, every other working day is remote, and the same day is on-site again "
            + "every 28 days.";

    /** Working days that a single-day schedule can be on-site, in calendar order. */
    private static final DayOfWeek[] WORKING_DAYS = {
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY};
    private static final DateTimeFormatter FULL_DATE = DateTimeFormatter.ofPattern("EEEE, MMM d, uuuu", Locale.ENGLISH);

    // Spacing in unscaled pixels: CalendarStyle.padding and CalendarStyle.scale scale it for the
    // display. Control heights come from the theme (controlMinimumHeight).
    /** Space between the window sides and the sections; it lines them up with the calendar cells. */
    private static final int OUTER_PADDING = 11;
    private static final int SECTION_GAP = 8;
    private static final int FIELD_GAP = 16;
    private static final int FIELD_ROW_GAP = 6;
    private static final int CAPTION_GAP = 4;
    private static final int LEGEND_ROW_GAP = 4;

    private final Clock clock;
    private final ApplicationConfigStore configStore;
    private final Executor ioExecutor;
    private final CalendarPanel calendarPanel = new CalendarPanel();
    private final AnnualCalendarPanel annualPanel = new AnnualCalendarPanel();
    private final CardLayout calendarCards = new CardLayout();
    /** The central area: the monthly calendar or the annual overview, one at a time. */
    private final JPanel calendarViews = new JPanel(calendarCards);
    private final JToggleButton monthlyViewButton = new JToggleButton(CalendarView.MONTHLY.getDisplayName());
    private final JToggleButton annualViewButton = new JToggleButton(CalendarView.ANNUAL.getDisplayName());
    private final JComboBox<ScheduleType> scheduleTypeComboBox =
            new ChoiceComboBox<>(ScheduleType.values(), MainPanel::scheduleTypeLabel, null);
    private final JSpinner remoteWeeksSpinner = createWeeksSpinner(WorkSchedule.DEFAULT_REMOTE_WEEKS);
    private final JSpinner onSiteWeeksSpinner = createWeeksSpinner(WorkSchedule.DEFAULT_ON_SITE_WEEKS);
    private final JComboBox<DayOfWeek> onSiteDayComboBox =
            new ChoiceComboBox<>(WORKING_DAYS, MainPanel::dayName, NO_ON_SITE_DAY_TEXT);
    private final JButton generateButton = new JButton("Generate");
    private final JButton resetButton = new JButton("Reset");
    private final JLabel selectedWeekLabel = new JLabel();
    private final JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
    private final JButton previousMonthButton = new JButton();
    private final JButton nextMonthButton = new JButton();
    private final JButton todayButton = new JButton("Today");
    private final JLabel activeCycleLabel = new JLabel();
    private final JTextArea statusArea = createStatusArea();
    private final Map<LegendItem, JLabel> legendEntries = new EnumMap<>(LegendItem.class);

    // Fields shown for one schedule type only, and the caption that names the selected week.
    private JPanel remoteWeeksField;
    private JPanel onSiteWeeksField;
    private JPanel onSiteDayField;
    private JLabel selectedWeekCaption;

    // Sizes measured from the theme fonts and controls; they are measured again after a theme change.
    private JPanel selectedWeekField;
    private JPanel selectedWeekFieldFrame;
    private JPanel[] toolbarSides;

    /**
     * Navigation cursor: the month the monthly view shows; the annual view shows its year. Moving
     * by a year keeps its month, so returning to the monthly view shows the same month of the year.
     */
    private CalendarMonth visibleMonth;
    /** The calendar shown in the central area. */
    private CalendarView view = CalendarView.MONTHLY;
    /** Pending reference chosen in the calendar; it does not change the active cycle by itself. */
    private LocalDate selectedWeekStart;
    /** Cycle applied by the last successful Generate or restored at startup, or null. */
    private WorkSchedule activeSchedule;
    /** Told whenever the active cycle is applied or removed, such as the export actions. */
    private Runnable activeScheduleListener = () -> {
    };
    /** True while Generate or Reset is saving; no other one may start meanwhile. */
    private boolean busy;
    /** True while restoring or resetting the controls, whose change events then show no pending hint. */
    private boolean settingControls;
    /** True while the status area shows a pending hint, which is cleared once nothing is pending. */
    private boolean pendingHintShown;
    /**
     * Theme the configuration file holds once the queued file operations complete, or null when
     * that is not known (the file could not be read, holds an invalid theme or a save failed).
     * Choosing this theme again writes nothing.
     */
    private ThemePreference expectedSavedTheme;
    /** Number of theme saves requested, and of those completed; they complete in order. */
    private int themeSavesRequested;
    private int themeSavesCompleted;
    /** The theme save failure shown in the status area, or null; a later successful save replaces it. */
    private String themeSaveError;
    /** Kind of the message in the status area, kept apart from its color, which follows the theme. */
    private StatusSeverity statusSeverity = StatusSeverity.INFO;

    /**
     * Creates the content and restores the configuration read at startup.
     *
     * @param clock       source of the current date
     * @param configStore where the cycle and the theme are saved
     * @param loaded      the configuration read at startup, before the window was created
     * @param ioExecutor  runs file operations outside the Event Dispatch Thread, one at a time and
     *                    in order
     */
    MainPanel(Clock clock, ApplicationConfigStore configStore, ConfigLoadResult loaded, Executor ioExecutor) {
        super(new BorderLayout());
        Objects.requireNonNull(loaded, "Loaded configuration must not be null.");
        this.clock = Objects.requireNonNull(clock, "Clock must not be null.");
        this.configStore = Objects.requireNonNull(configStore, "Configuration store must not be null.");
        this.ioExecutor = Objects.requireNonNull(ioExecutor, "Executor must not be null.");

        JPanel headerPanel = new JPanel(new BorderLayout(0, CalendarStyle.scale(SECTION_GAP)));
        headerPanel.setBorder(CalendarStyle.padding(SECTION_GAP, OUTER_PADDING, SECTION_GAP, OUTER_PADDING));
        headerPanel.add(createConfigurationPanel(), BorderLayout.NORTH);
        headerPanel.add(createNavigationPanel(), BorderLayout.CENTER);
        add(headerPanel, BorderLayout.NORTH);
        calendarViews.add(calendarPanel, CalendarView.MONTHLY.name());
        calendarViews.add(annualPanel, CalendarView.ANNUAL.name());
        add(calendarViews, BorderLayout.CENTER);
        add(createFooterPanel(), BorderLayout.SOUTH);
        updateMeasuredSizes();

        calendarPanel.setWeekSelectionListener(this::onWeekSelected);
        annualPanel.setMonthOpenedListener(this::openMonth);
        remoteWeeksSpinner.addChangeListener(event -> onPendingControlChanged());
        onSiteWeeksSpinner.addChangeListener(event -> onPendingControlChanged());
        scheduleTypeComboBox.addActionListener(event -> {
            showScheduleTypeControls();
            onPendingControlChanged();
        });
        onSiteDayComboBox.addActionListener(event -> onPendingControlChanged());
        generateButton.addActionListener(event -> generate());
        resetButton.addActionListener(event -> reset());

        showMonth(currentMonth());
        updateLabels();
        applyLoadResult(loaded);
        expectedSavedTheme = loaded.theme().orElse(null);
    }

    // ---- Theme -----------------------------------------------------------------------------

    /**
     * Takes the colors, icons and measured sizes of the installed theme, after its UI delegates
     * have been updated. It only changes the presentation: it runs no action, does not touch the
     * file, keeps the view, the visible month or year (and the annual scroll position), the active
     * cycle, the pending settings (text still being edited included), the selection and the status
     * message with its severity. The hidden view is refreshed too, so it is up to date when shown.
     */
    void refreshTheme() {
        // The UI delegate gives the status area the text area font again.
        statusArea.setFont(UIManager.getFont("Label.font"));
        applyStatusColor();
        installChevronIcons();
        for (Map.Entry<LegendItem, JLabel> entry : legendEntries.entrySet()) {
            entry.getValue().setIcon(entry.getKey().swatch());
        }
        updateLabels();
        updateMeasuredSizes();
        calendarPanel.refreshTheme();
        annualPanel.refreshTheme();
        revalidate();
        repaint();
    }

    /**
     * Saves the theme chosen in the menu, once it has been applied, without touching the cycle,
     * the pending settings or the status message. Nothing is written if the file holds this
     * theme already, or will once the queued operations complete. A failed save is reported and
     * leaves the theme active; choosing the theme again retries it.
     */
    void saveTheme(ThemePreference theme) {
        Objects.requireNonNull(theme, "Theme must not be null.");
        if (theme == expectedSavedTheme) {
            return;
        }
        expectedSavedTheme = theme;
        int request = ++themeSavesRequested;
        runInBackground(false, () -> {
            configStore.saveTheme(theme);
            return null;
        }, saved -> {
            themeSavesCompleted = request;
            // Only a failure reported before is followed by a message; a normal save shows none.
            if (themeSaveError != null && themeSaveError.equals(statusArea.getText())) {
                showInfo("Your appearance preference was saved.");
            }
            themeSaveError = null;
        }, failure -> {
            themeSavesCompleted = request;
            // The outcome of an older choice is not reported: the latest choice reports its own.
            if (request == themeSavesRequested) {
                expectedSavedTheme = null;
                themeSaveError = "The theme was applied, but your appearance preference could not be saved ("
                        + ApplicationConfigStore.describe(failure) + "). Choose the theme again in View > Appearance "
                        + "to retry.";
                showError(themeSaveError);
            }
        });
    }

    /** Generate and Reset write the theme the file held; it is the expected one unless a theme save follows. */
    private void themeKeptBySave(ThemePreference savedTheme) {
        if (themeSavesCompleted == themeSavesRequested) {
            expectedSavedTheme = savedTheme;
        }
    }

    // ---- Actions ---------------------------------------------------------------------------

    private void applyLoadResult(ConfigLoadResult result) {
        switch (result.status()) {
            case RESTORED -> {
                WorkSchedule restored = result.schedule().orElseThrow();
                setControls(() -> {
                    scheduleTypeComboBox.setSelectedItem(restored.getType());
                    switch (restored.getType()) {
                        case WEEKLY -> {
                            resetSpinner(remoteWeeksSpinner, restored.getRemoteWeeks());
                            resetSpinner(onSiteWeeksSpinner, restored.getOnSiteWeeks());
                        }
                        case SINGLE_DAY_EVERY_FOUR_WEEKS -> onSiteDayComboBox.setSelectedItem(restored.getOnSiteDay());
                    }
                });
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
        // The candidate is captured here, complete and immutable: edits made while it is being
        // saved stay pending and are neither applied nor saved with it.
        WorkSchedule candidate = switch (selectedScheduleType()) {
            case WEEKLY -> weeklyCandidate();
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> singleDayCandidate();
        };
        if (candidate == null) {
            return;
        }
        runInBackground(true, () -> configStore.saveSchedule(candidate), savedTheme -> {
            themeKeptBySave(savedTheme);
            activate(candidate);
            showInfo(pendingDiffersFromActive()
                    ? "Calendar generated and saved. Settings changed while saving are not applied yet: "
                            + "press Generate to apply them."
                    : "Calendar generated and saved.");
        }, failure -> showError("Could not save the cycle (" + ApplicationConfigStore.describe(failure)
                + "). The previous cycle is still active."));
    }

    /** Reads the weekly controls; only they are validated, the hidden on-site day is ignored. */
    private WorkSchedule weeklyCandidate() {
        Integer remoteWeeks = readWeeks(remoteWeeksSpinner, "Remote weeks");
        if (remoteWeeks == null) {
            return null;
        }
        Integer onSiteWeeks = readWeeks(onSiteWeeksSpinner, "On-site weeks");
        if (onSiteWeeks == null) {
            return null;
        }
        if (selectedWeekStart == null) {
            showError("Select the first on-site week in the calendar before generating.");
            return null;
        }
        try {
            return new WorkSchedule(selectedWeekStart, remoteWeeks, onSiteWeeks);
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
            return null;
        }
    }

    /** Reads the single-day controls; the hidden week counts are ignored, even when invalid. */
    private WorkSchedule singleDayCandidate() {
        DayOfWeek onSiteDay = selectedOnSiteDay();
        if (selectedWeekStart == null) {
            showError("Select the week of the on-site day in the calendar before generating.");
            return null;
        }
        if (onSiteDay == null) {
            showError("Choose the on-site day before generating.");
            onSiteDayComboBox.requestFocusInWindow();
            return null;
        }
        try {
            return WorkSchedule.singleDayEveryFourWeeks(selectedWeekStart, onSiteDay);
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
            return null;
        }
    }

    /**
     * Makes a schedule active and colors the visible view with it, in the month or year the user is
     * viewing: activating never moves to the reference week. The hidden annual view takes the
     * schedule when it is shown.
     */
    private void activate(WorkSchedule schedule) {
        activeSchedule = schedule;
        calendarPanel.setWorkSchedule(activeSchedule);
        if (view == CalendarView.ANNUAL) {
            showAnnualYear();
        }
        updateLabels();
        activeScheduleListener.run();
    }

    private void reset() {
        if (busy) {
            return;
        }
        runInBackground(true, configStore::saveWithoutCycle, savedTheme -> {
            themeKeptBySave(savedTheme);
            resetInMemory();
        }, failure -> showError("Could not reset the saved configuration ("
                + ApplicationConfigStore.describe(failure) + "). The current cycle and selection were not changed."));
    }

    private void resetInMemory() {
        activeSchedule = null;
        selectedWeekStart = null;
        calendarPanel.setWorkSchedule(null);
        calendarPanel.setSelectedWeekStart(null);
        setControls(() -> {
            scheduleTypeComboBox.setSelectedItem(ScheduleType.WEEKLY);
            onSiteDayComboBox.setSelectedIndex(-1);
            resetSpinner(remoteWeeksSpinner, WorkSchedule.DEFAULT_REMOTE_WEEKS);
            resetSpinner(onSiteWeeksSpinner, WorkSchedule.DEFAULT_ON_SITE_WEEKS);
        });
        showView(CalendarView.MONTHLY);
        showMonth(currentMonth());
        updateLabels();
        showInfo(" ");
        activeScheduleListener.run();
    }

    // ---- PDF and iCalendar export ----------------------------------------------------------

    /**
     * What a PDF export of the current view would contain: the month shown in the monthly view, or
     * the year of the navigation cursor in the annual view, whatever part of it is scrolled into
     * view, with the active cycle. Pending settings and the selected week are never part of it.
     *
     * @return the request, or empty when no cycle is active
     */
    Optional<CalendarExportRequest> exportRequest() {
        if (activeSchedule == null) {
            return Optional.empty();
        }
        YearMonth cursor = visibleMonth.getYearMonth();
        return Optional.of(switch (view) {
            case MONTHLY -> CalendarExportRequest.forMonth(cursor, activeSchedule);
            case ANNUAL -> CalendarExportRequest.forYear(Year.of(cursor.getYear()), activeSchedule);
        });
    }

    /**
     * What an iCalendar export starts from: the active cycle, the navigation cursor (the month of
     * the monthly view, whose year the annual view shows, whatever part of it is scrolled into
     * view) and the view. Pending settings and the selected week are never part of it.
     *
     * @return the snapshot, or empty when no cycle is active
     */
    Optional<ICalendarExportAction.Snapshot> exportSnapshot() {
        if (activeSchedule == null) {
            return Optional.empty();
        }
        return Optional.of(new ICalendarExportAction.Snapshot(activeSchedule, visibleMonth.getYearMonth(), view));
    }

    /**
     * Sets what to tell whenever a cycle is applied or removed: a successful Generate or Reset, or
     * the cycle restored at startup, which is applied before the listener can be set.
     */
    void setActiveScheduleListener(Runnable listener) {
        activeScheduleListener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    /** Shows on the status line that a document was exported. */
    void showExportSucceeded(String message) {
        showInfo(message);
    }

    /** Shows on the status line why a document could not be exported. */
    void showExportFailed(String message) {
        showError(message);
    }

    private void onWeekSelected(LocalDate weekStart) {
        selectedWeekStart = weekStart;
        updateLabels();
        showPendingHint();
    }

    /** A pending control was changed: by the user, or by a restore or reset (no hint then). */
    private void onPendingControlChanged() {
        updateLabels();
        if (!settingControls) {
            showPendingHint();
        }
    }

    /** Changes controls programmatically, without showing a pending hint for each change. */
    private void setControls(Runnable change) {
        settingControls = true;
        try {
            change.run();
        } finally {
            settingControls = false;
        }
        showScheduleTypeControls();
    }

    /** Shows the fields of the selected schedule type and hides those of the other one. */
    private void showScheduleTypeControls() {
        boolean weekly = selectedScheduleType() == ScheduleType.WEEKLY;
        remoteWeeksField.setVisible(weekly);
        onSiteWeeksField.setVisible(weekly);
        onSiteDayField.setVisible(!weekly);
        selectedWeekCaption.setText(weekly ? WEEKLY_WEEK_CAPTION : SINGLE_DAY_WEEK_CAPTION);
        String selectedWeekTooltip = view == CalendarView.ANNUAL
                ? (weekly ? ANNUAL_SELECTED_WEEK_TOOLTIP : ANNUAL_SINGLE_DAY_SELECTED_WEEK_TOOLTIP)
                : (weekly ? SELECTED_WEEK_TOOLTIP : SINGLE_DAY_SELECTED_WEEK_TOOLTIP);
        selectedWeekField.setToolTipText(selectedWeekTooltip);
        selectedWeekLabel.setToolTipText(selectedWeekTooltip);
        selectedWeekField.getAccessibleContext().setAccessibleName(weekly
                ? "Selected week, the first on-site week" : "Selected week, the week of the on-site day");
        scheduleTypeComboBox.setToolTipText(weekly
                ? "Weekly cycle: a block of on-site weeks followed by a block of remote weeks"
                : SINGLE_DAY_DESCRIPTION);
        revalidate();
        repaint();
    }

    private ScheduleType selectedScheduleType() {
        return (ScheduleType) Objects.requireNonNullElse(scheduleTypeComboBox.getSelectedItem(), ScheduleType.WEEKLY);
    }

    private DayOfWeek selectedOnSiteDay() {
        return (DayOfWeek) onSiteDayComboBox.getSelectedItem();
    }

    /**
     * Moves the navigation cursor to a month. The monthly calendar always follows it; the annual
     * view shows its year when it is the visible view.
     */
    private void showMonth(CalendarMonth month) {
        visibleMonth = month;
        calendarPanel.showMonth(month, LocalDate.now(clock));
        if (view == CalendarView.ANNUAL) {
            showAnnualYear();
        }
        updateNavigationLabels();
    }

    private CalendarMonth currentMonth() {
        return new CalendarMonth(YearMonth.now(clock));
    }

    /** Previous or next: a month in the monthly view, a year (same month) in the annual view. */
    private void navigate(int step) {
        YearMonth cursor = visibleMonth.getYearMonth();
        showMonth(new CalendarMonth(view == CalendarView.MONTHLY ? cursor.plusMonths(step) : cursor.plusYears(step)));
    }

    /** Today: the current month, or in the annual view the current year with that month in sight. */
    private void goToToday() {
        showMonth(currentMonth());
        if (view == CalendarView.ANNUAL) {
            annualPanel.scrollToMonth(visibleMonth.getYearMonth().getMonth());
        }
    }

    /** Opens a month chosen in the annual view in the monthly view; nothing is selected or applied. */
    private void openMonth(YearMonth yearMonth) {
        showView(CalendarView.MONTHLY);
        showMonth(new CalendarMonth(yearMonth));
        // The month heading that had the focus is hidden now; the weeks of the month take it.
        calendarPanel.getGrid().requestFocusInWindow();
    }

    /** The view chosen with the view selector; the annual view shows the month of the cursor. */
    private void chooseView(CalendarView chosen) {
        if (chosen == view) {
            return;
        }
        showView(chosen);
        if (chosen == CalendarView.ANNUAL) {
            annualPanel.scrollToMonth(visibleMonth.getYearMonth().getMonth());
        }
    }

    /**
     * Shows a view in the central area and keeps the selector, the toolbar texts, the legend and
     * the guidance in step with it. It changes no pending, active or saved state.
     */
    private void showView(CalendarView shown) {
        CalendarView previous = view;
        view = shown;
        (shown == CalendarView.MONTHLY ? monthlyViewButton : annualViewButton).setSelected(true);
        if (shown == CalendarView.ANNUAL) {
            showAnnualYear();
        }
        Component focusOwner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        JComponent hidden = previous == CalendarView.ANNUAL ? annualPanel : calendarPanel;
        boolean focusWasHidden = previous != shown && focusOwner != null && hidden.isAncestorOf(focusOwner);
        calendarCards.show(calendarViews, shown.name());
        if (focusWasHidden) {
            (shown == CalendarView.MONTHLY ? monthlyViewButton : annualViewButton).requestFocusInWindow();
        }
        // The annual view does not draw the selected week, so its legend entry is shown only with
        // the monthly calendar.
        legendEntries.get(LegendItem.SELECTED_WEEK).setVisible(shown == CalendarView.MONTHLY);
        updateNavigationLabels();
        showScheduleTypeControls();
        updateLabels();
        // A guidance message, or none, follows the view; any other message is kept.
        if (pendingHintShown || statusArea.getText().isBlank()) {
            showPendingHint();
        }
    }

    private void showAnnualYear() {
        annualPanel.showYear(Year.of(visibleMonth.getYearMonth().getYear()), LocalDate.now(clock), activeSchedule);
    }

    /** Title, tooltips and accessible names of the toolbar, for the visible view. */
    private void updateNavigationLabels() {
        boolean monthly = view == CalendarView.MONTHLY;
        monthLabel.setText(monthly ? visibleMonth.getDisplayName()
                : Integer.toString(visibleMonth.getYearMonth().getYear()));
        String previous = monthly ? "Previous month" : "Previous year";
        String next = monthly ? "Next month" : "Next year";
        previousMonthButton.setToolTipText(previous);
        previousMonthButton.getAccessibleContext().setAccessibleName(previous);
        nextMonthButton.setToolTipText(next);
        nextMonthButton.getAccessibleContext().setAccessibleName(next);
        String today = monthly ? "Go to the current month" : "Go to the current year";
        todayButton.setToolTipText(today);
        todayButton.getAccessibleContext().setAccessibleDescription(today);
    }

    /**
     * Runs a file operation on the I/O executor and handles its outcome on the Event Dispatch
     * Thread. Operations run one at a time, in the order they were requested, and their outcomes
     * are handled in the same order. Unexpected (non-I/O) failures are programming errors and are
     * rethrown.
     *
     * @param blocksActions true for Generate and Reset, which disable both buttons until they
     *                      complete; a theme save does not
     */
    private <T> void runInBackground(boolean blocksActions, Callable<T> operation, Consumer<T> onSuccess,
            Consumer<IOException> onFailure) {
        if (blocksActions) {
            setBusy(true);
        }
        SwingWorker<T, Void> worker = new SwingWorker<>() {
            @Override
            protected T doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                if (blocksActions) {
                    setBusy(false);
                }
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
        if (selectedWeekStart == null) {
            selectedWeekLabel.setText(NO_SELECTED_WEEK_TEXT);
            selectedWeekLabel.setForeground(CalendarStyle.color(CalendarStyle.SECONDARY_TEXT));
        } else {
            selectedWeekLabel.setText(WeekRangeFormat.format(selectedWeekStart));
            selectedWeekLabel.setForeground(UIManager.getColor("Label.foreground"));
        }

        if (activeSchedule == null) {
            activeCycleLabel.setText(NO_ACTIVE_CYCLE_TEXT);
            activeCycleLabel.setIcon(new IndicatorIcon(CalendarStyle.color(CalendarStyle.NO_CYCLE_INDICATOR)));
        } else {
            activeCycleLabel.setText("Active: " + summarize(activeSchedule));
            activeCycleLabel.setIcon(new IndicatorIcon(CalendarStyle.color(CalendarStyle.ACTIVE_CYCLE_INDICATOR)));
        }
        // The short summary is completed by a full sentence, with the first on-site week, for
        // the tooltip and screen readers.
        String activeCycleDescription = activeCycleDescription();
        activeCycleLabel.setToolTipText(activeCycleDescription);
        activeCycleLabel.getAccessibleContext().setAccessibleDescription(activeCycleDescription);

        String missing = missingGenerateInputTooltip();
        generateButton.setEnabled(missing == null && !busy);
        generateButton.setToolTipText(missing != null ? missing
                : selectedScheduleType() == ScheduleType.WEEKLY ? GENERATE_TOOLTIP : SINGLE_DAY_GENERATE_TOOLTIP);
        resetButton.setEnabled(!busy);
    }

    /** Why Generate cannot apply the pending settings yet, or null when nothing is missing. */
    private String missingGenerateInputTooltip() {
        boolean annual = view == CalendarView.ANNUAL;
        return switch (selectedScheduleType()) {
            case WEEKLY -> selectedWeekStart != null ? null
                    : annual ? ANNUAL_GENERATE_DISABLED_TOOLTIP : GENERATE_DISABLED_TOOLTIP;
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> selectedWeekStart == null
                    ? (annual ? ANNUAL_SINGLE_DAY_NO_WEEK_TOOLTIP : SINGLE_DAY_NO_WEEK_TOOLTIP)
                    : selectedOnSiteDay() == null ? SINGLE_DAY_NO_DAY_TOOLTIP : null;
        };
    }

    private String activeCycleDescription() {
        return "Active cycle: " + (activeSchedule == null ? "None" : describe(activeSchedule));
    }

    /**
     * Tells what Generate would apply, or what it still needs, while the pending settings differ
     * from the active schedule. A hint shown before is cleared once they match it again.
     */
    private void showPendingHint() {
        String hint = pendingHint();
        if (hint != null) {
            showInfo(hint);
            pendingHintShown = true;
        } else if (pendingHintShown) {
            showInfo(" ");
        }
    }

    private String pendingHint() {
        boolean annual = view == CalendarView.ANNUAL;
        if (selectedScheduleType() == ScheduleType.WEEKLY) {
            if (selectedWeekStart == null) {
                // No week can be selected in the annual view: tell how to get to one.
                return annual ? "To choose the first on-site week, open a month by clicking its name." : null;
            }
            return pendingDiffersFromActive() ? "Press Generate to apply the cycle." : null;
        }
        DayOfWeek onSiteDay = selectedOnSiteDay();
        if (selectedWeekStart == null) {
            if (annual) {
                return onSiteDay == null ? "Choose the on-site day, then open a month and select its week."
                        : "To choose the week of the on-site day, open a month by clicking its name.";
            }
            return onSiteDay == null ? "Choose the on-site day and select its week in the calendar."
                    : "Select the week of the on-site day in the calendar.";
        }
        if (onSiteDay == null) {
            return "Choose the on-site day, then press Generate.";
        }
        if (!pendingDiffersFromActive()) {
            return null;
        }
        WorkSchedule pending = WorkSchedule.singleDayEveryFourWeeks(selectedWeekStart, onSiteDay);
        return "Press Generate to apply: on-site on " + pending.getReferenceOnSiteDate().format(FULL_DATE)
                + ", then every four weeks.";
    }

    /** True unless the visible pending settings are exactly those of the active schedule. */
    private boolean pendingDiffersFromActive() {
        if (activeSchedule == null || selectedWeekStart == null
                || activeSchedule.getType() != selectedScheduleType()
                || !selectedWeekStart.equals(activeSchedule.getReferenceWeekStart())) {
            return true;
        }
        return switch (activeSchedule.getType()) {
            case WEEKLY -> !Objects.equals(remoteWeeksSpinner.getValue(), activeSchedule.getRemoteWeeks())
                    || !Objects.equals(onSiteWeeksSpinner.getValue(), activeSchedule.getOnSiteWeeks());
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> selectedOnSiteDay() != activeSchedule.getOnSiteDay();
        };
    }

    private void showInfo(String message) {
        showStatus(message, StatusSeverity.INFO);
    }

    private void showError(String message) {
        showStatus(message, StatusSeverity.ERROR);
    }

    private void showStatus(String message, StatusSeverity severity) {
        pendingHintShown = false;
        statusSeverity = severity;
        applyStatusColor();
        statusArea.setText(message);
        statusArea.revalidate();
    }

    private void applyStatusColor() {
        statusArea.setForeground(CalendarStyle.color(
                statusSeverity == StatusSeverity.ERROR ? CalendarStyle.STATUS_ERROR_TEXT : CalendarStyle.STATUS_INFO_TEXT));
    }

    /** Full English sentence about a schedule, for tooltips and screen readers. */
    static String describe(WorkSchedule schedule) {
        return switch (schedule.getType()) {
            case WEEKLY -> countOf(schedule.getRemoteWeeks(), "remote week") + " + "
                    + countOf(schedule.getOnSiteWeeks(), "on-site week")
                    + ", starting with the week of " + WeekRangeFormat.format(schedule.getReferenceWeekStart());
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> "one on-site day every four weeks, on " + dayName(schedule.getOnSiteDay())
                    + ", starting on " + schedule.getReferenceOnSiteDate().format(FULL_DATE)
                    + " in the week of " + WeekRangeFormat.format(schedule.getReferenceWeekStart())
                    + "; every other working day is remote";
        };
    }

    /** Short summary for the active cycle label, such as {@code 3 remote + 1 on-site}. */
    static String summarize(WorkSchedule schedule) {
        return switch (schedule.getType()) {
            case WEEKLY -> schedule.getRemoteWeeks() + " remote + " + schedule.getOnSiteWeeks() + " on-site";
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> dayName(schedule.getOnSiteDay()) + " every "
                    + WorkSchedule.SINGLE_DAY_RECURRENCE_WEEKS + " weeks";
        };
    }

    static String scheduleTypeLabel(ScheduleType type) {
        return switch (type) {
            case WEEKLY -> "Weekly cycle";
            // "4 weeks" rather than "four weeks" keeps the settings on one row at the minimum width.
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> "One on-site day every 4 weeks";
        };
    }

    private static String dayName(DayOfWeek day) {
        return day.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    private static String countOf(int count, String unit) {
        return count + " " + unit + (count == 1 ? "" : "s");
    }

    // ---- Construction: cycle settings ------------------------------------------------------

    /**
     * Builds the cycle settings section: the pending controls on the left, the active cycle with
     * Reset and Generate on the right, and the status line below. The controls wrap onto more rows
     * when the window is narrow, and the buttons stay aligned with the last row.
     *
     * <p>A separate title row would leave the calendar too little height at the minimum window
     * size, so the active cycle sits where the captions are, above the actions it results from.
     */
    private JPanel createConfigurationPanel() {
        JLabel scheduleTypeCaption = fieldCaption("Schedule type");
        scheduleTypeCaption.setLabelFor(scheduleTypeComboBox);
        scheduleTypeCaption.setDisplayedMnemonic(KeyEvent.VK_S);
        scheduleTypeComboBox.getAccessibleContext().setAccessibleName("Schedule type");
        scheduleTypeComboBox.setSelectedItem(ScheduleType.WEEKLY);

        JLabel onSiteDayCaption = fieldCaption("On-site day");
        onSiteDayCaption.setLabelFor(onSiteDayComboBox);
        onSiteDayCaption.setDisplayedMnemonic(KeyEvent.VK_D);
        onSiteDayComboBox.setToolTipText("Working day that is on-site in the selected week, and again every four weeks");
        onSiteDayComboBox.getAccessibleContext().setAccessibleName("On-site day");
        // No day is assumed: the user chooses one.
        onSiteDayComboBox.setSelectedIndex(-1);

        JLabel remoteWeeksCaption = fieldCaption("Remote weeks");
        remoteWeeksCaption.setLabelFor(remoteWeeksSpinner);
        remoteWeeksCaption.setDisplayedMnemonic(KeyEvent.VK_R);
        remoteWeeksSpinner.setToolTipText("Number of consecutive remote weeks (1 to 52)");
        textField(remoteWeeksSpinner).getAccessibleContext().setAccessibleName("Remote weeks");

        JLabel onSiteWeeksCaption = fieldCaption("On-site weeks");
        onSiteWeeksCaption.setLabelFor(onSiteWeeksSpinner);
        onSiteWeeksCaption.setDisplayedMnemonic(KeyEvent.VK_O);
        onSiteWeeksSpinner.setToolTipText("Number of consecutive on-site weeks (1 to 52)");
        textField(onSiteWeeksSpinner).getAccessibleContext().setAccessibleName("On-site weeks");

        JComponent selectedWeekField = createSelectedWeekField();
        selectedWeekCaption = fieldCaption(WEEKLY_WEEK_CAPTION);
        selectedWeekCaption.setLabelFor(selectedWeekLabel);

        // FlowLayout puts its vertical gap above the first row and below the last one too; the
        // negative insets cancel those, so the gap only separates rows when the fields wrap.
        JPanel fieldsPanel = new JPanel(new WrapLayout(FlowLayout.LEADING, 0, CalendarStyle.scale(FIELD_ROW_GAP)));
        fieldsPanel.setOpaque(false);
        fieldsPanel.setBorder(CalendarStyle.padding(-FIELD_ROW_GAP, 0, -FIELD_ROW_GAP, 0));
        remoteWeeksField = labeledField(remoteWeeksCaption, remoteWeeksSpinner);
        onSiteWeeksField = labeledField(onSiteWeeksCaption, onSiteWeeksSpinner);
        onSiteDayField = labeledField(onSiteDayCaption, onSiteDayComboBox);
        fieldsPanel.add(labeledField(scheduleTypeCaption, scheduleTypeComboBox));
        fieldsPanel.add(remoteWeeksField);
        fieldsPanel.add(onSiteWeeksField);
        fieldsPanel.add(onSiteDayField);
        fieldsPanel.add(labeledField(selectedWeekCaption, selectedWeekField));

        JPanel controlsPanel = new JPanel(new BorderLayout(CalendarStyle.scale(FIELD_GAP), 0));
        controlsPanel.setOpaque(false);
        controlsPanel.add(fieldsPanel, BorderLayout.CENTER);
        controlsPanel.add(createActionButtons(), BorderLayout.EAST);

        JPanel section = createSection(CalendarStyle.STYLE_SECTION);
        section.setLayout(new BorderLayout(0, CalendarStyle.scale(4)));
        section.add(controlsPanel, BorderLayout.CENTER);
        section.add(statusArea, BorderLayout.SOUTH);
        showScheduleTypeControls();
        return section;
    }

    /**
     * Read-only box showing the pending selected week, the first on-site week of the cycle to
     * generate. It is a filled label, without a caret or focus, so it does not look editable.
     * Its width fits the widest range, so it does not change when another week is selected, and
     * it is as tall as the spinners next to it.
     */
    private JComponent createSelectedWeekField() {
        selectedWeekField = new JPanel(new BorderLayout());
        selectedWeekField.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_READ_ONLY_FIELD);
        selectedWeekField.setFocusable(false);
        selectedWeekField.add(selectedWeekLabel, BorderLayout.CENTER);

        selectedWeekFieldFrame = new JPanel(new BorderLayout());
        selectedWeekFieldFrame.setOpaque(false);
        selectedWeekFieldFrame.add(selectedWeekField, BorderLayout.CENTER);
        return selectedWeekFieldFrame;
    }

    /**
     * Sizes the components whose size is measured from the theme fonts and controls rather than
     * computed by their layout: the selected week field, the month title and the toolbar sides.
     */
    private void updateMeasuredSizes() {
        // Measure a year of ranges, including one across two years, to find the widest, so the
        // field does not change width when another week is selected.
        FontMetrics valueMetrics = selectedWeekLabel.getFontMetrics(selectedWeekLabel.getFont());
        int valueWidth = valueMetrics.stringWidth(NO_SELECTED_WEEK_TEXT);
        for (LocalDate weekStart = LocalDate.of(2025, 12, 28); weekStart.getYear() < 2027; weekStart = weekStart.plusWeeks(1)) {
            valueWidth = Math.max(valueWidth, valueMetrics.stringWidth(WeekRangeFormat.format(weekStart)));
        }
        int width = valueWidth + selectedWeekField.getInsets().left + selectedWeekField.getInsets().right
                + CalendarStyle.scale(8);
        // FlatLaf reserves room for the focus ring around spinners and buttons. The field has no
        // focus ring, so it leaves the same room empty around itself to line up with them, and it
        // is as tall as the spinners.
        int focusWidth = UIScale.scale(UIManager.getInt("Component.focusWidth"));
        int height = remoteWeeksSpinner.getPreferredSize().height - 2 * focusWidth;
        selectedWeekField.setPreferredSize(new Dimension(width, height));
        selectedWeekFieldFrame.setBorder(BorderFactory.createEmptyBorder(focusWidth, focusWidth, focusWidth, focusWidth));

        // As wide as the longest month name, so the arrows do not move between months.
        FontMetrics monthMetrics = monthLabel.getFontMetrics(monthLabel.getFont());
        int monthWidth = 0;
        for (Month month : Month.values()) {
            monthWidth = Math.max(monthWidth,
                    monthMetrics.stringWidth(new CalendarMonth(YearMonth.of(2026, month)).getDisplayName()));
        }
        monthLabel.setPreferredSize(new Dimension(monthWidth + CalendarStyle.scale(24), monthMetrics.getHeight()));

        // Both toolbar sides are as wide as the wider one, so the month stays centered.
        for (JPanel side : toolbarSides) {
            side.setPreferredSize(null);
            side.setMinimumSize(null);
        }
        int sideWidth = 0;
        for (JPanel side : toolbarSides) {
            sideWidth = Math.max(sideWidth, side.getPreferredSize().width);
        }
        for (JPanel side : toolbarSides) {
            Dimension size = new Dimension(sideWidth, side.getPreferredSize().height);
            side.setPreferredSize(size);
            side.setMinimumSize(size);
        }
    }

    /**
     * The active cycle above Reset and Generate, bottom-aligned with the last row of fields.
     * Generate is the primary action.
     */
    private JPanel createActionButtons() {
        activeCycleLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_ACTIVE_CYCLE);
        // FlatLaf scales the gap between icon and text itself.
        activeCycleLabel.setIconTextGap(6);
        activeCycleLabel.setHorizontalAlignment(SwingConstants.TRAILING);

        generateButton.setMnemonic(KeyEvent.VK_G);
        // The primary style comes from the theme; FlatLaf keeps its own disabled look.
        generateButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_PRIMARY_BUTTON);
        resetButton.setToolTipText("Remove the active cycle and restore the initial settings");
        resetButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);

        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.add(resetButton);
        buttons.add(Box.createHorizontalStrut(CalendarStyle.scale(8)));
        buttons.add(generateButton);

        // Laid out like a field: the active cycle takes the place of a caption.
        JPanel column = new JPanel(new BorderLayout(0, CalendarStyle.scale(CAPTION_GAP)));
        column.setOpaque(false);
        column.add(activeCycleLabel, BorderLayout.NORTH);
        column.add(buttons, BorderLayout.CENTER);

        // Keeps the column at the bottom of the fields, next to their last row.
        JPanel aligned = new JPanel(new BorderLayout());
        aligned.setOpaque(false);
        aligned.add(column, BorderLayout.SOUTH);
        return aligned;
    }

    // ---- Construction: month toolbar -------------------------------------------------------

    /**
     * Builds the navigation toolbar: the view selector on the left, the month (or the year, in the
     * annual view) between its arrows in the center and Today on the right. Both sides are as wide
     * as the wider one, so the title stays centered. The tooltips and accessible names of the
     * arrows and Today follow the view (see {@link #updateNavigationLabels()}).
     */
    private JPanel createNavigationPanel() {
        installChevronIcons();
        previousMonthButton.addActionListener(event -> navigate(-1));
        nextMonthButton.addActionListener(event -> navigate(1));
        todayButton.addActionListener(event -> goToToday());
        todayButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);

        for (JButton arrow : new JButton[] {previousMonthButton, nextMonthButton}) {
            arrow.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_MONTH_ARROW);
        }

        monthLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_MONTH_TITLE);

        JPanel monthSwitcher = new JPanel(new FlowLayout(FlowLayout.CENTER, CalendarStyle.scale(4), 0));
        monthSwitcher.setOpaque(false);
        monthSwitcher.add(previousMonthButton);
        monthSwitcher.add(monthLabel);
        monthSwitcher.add(nextMonthButton);

        JPanel leading = new JPanel(new BorderLayout());
        leading.setOpaque(false);
        leading.add(createViewSelector(), BorderLayout.WEST);
        JPanel trailing = new JPanel(new BorderLayout());
        trailing.setOpaque(false);
        trailing.add(todayButton, BorderLayout.EAST);
        toolbarSides = new JPanel[] {leading, trailing};

        JPanel toolbar = createSection(CalendarStyle.STYLE_TOOLBAR_SECTION);
        toolbar.setLayout(new GridBagLayout());
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridy = 0;
        constraints.weightx = 1;
        constraints.anchor = GridBagConstraints.LINE_START;
        toolbar.add(leading, constraints);
        constraints.weightx = 0;
        constraints.anchor = GridBagConstraints.CENTER;
        toolbar.add(monthSwitcher, constraints);
        constraints.weightx = 1;
        constraints.anchor = GridBagConstraints.LINE_END;
        toolbar.add(trailing, constraints);
        return toolbar;
    }

    /**
     * Monthly / Annual: two mutually exclusive toggle buttons, reached with Tab and pressed with
     * Space or their mnemonic (Alt+M, Alt+N).
     */
    private JComponent createViewSelector() {
        monthlyViewButton.setMnemonic(KeyEvent.VK_M);
        monthlyViewButton.setToolTipText("Show one month, where a week can be selected");
        monthlyViewButton.getAccessibleContext().setAccessibleName("Monthly view");
        annualViewButton.setMnemonic(KeyEvent.VK_N);
        annualViewButton.setToolTipText("Show the twelve months of the year");
        annualViewButton.getAccessibleContext().setAccessibleName("Annual view");

        ButtonGroup group = new ButtonGroup();
        JPanel selector = new JPanel();
        selector.setOpaque(false);
        selector.setLayout(new BoxLayout(selector, BoxLayout.X_AXIS));
        for (JToggleButton button : new JToggleButton[] {monthlyViewButton, annualViewButton}) {
            button.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_VIEW_TOGGLE);
            group.add(button);
        }
        monthlyViewButton.setSelected(true);
        monthlyViewButton.addActionListener(event -> chooseView(CalendarView.MONTHLY));
        annualViewButton.addActionListener(event -> chooseView(CalendarView.ANNUAL));
        selector.add(monthlyViewButton);
        selector.add(Box.createHorizontalStrut(CalendarStyle.scale(4)));
        selector.add(annualViewButton);
        selector.getAccessibleContext().setAccessibleName("Calendar view");
        return selector;
    }

    /** Month arrows in the button text color of the installed theme. */
    private void installChevronIcons() {
        Color arrowColor = UIManager.getColor("Button.foreground");
        previousMonthButton.setIcon(new ChevronIcon(Direction.LEFT, arrowColor));
        nextMonthButton.setIcon(new ChevronIcon(Direction.RIGHT, arrowColor));
    }

    // ---- Construction: legend --------------------------------------------------------------

    private JPanel createFooterPanel() {
        // As in the settings, the negative insets keep the row gap only between wrapped rows.
        JPanel legendRow = new JPanel(new WrapLayout(FlowLayout.LEADING, 0, CalendarStyle.scale(LEGEND_ROW_GAP)));
        legendRow.setBorder(CalendarStyle.padding(-LEGEND_ROW_GAP, 0, -LEGEND_ROW_GAP, 0));
        for (LegendItem item : LegendItem.values()) {
            JLabel entry = legendEntry(item.text, item.swatch());
            legendEntries.put(item, entry);
            legendRow.add(entry);
        }

        JPanel footerPanel = new JPanel(new BorderLayout());
        footerPanel.setBorder(CalendarStyle.padding(2, OUTER_PADDING + 2, 8, OUTER_PADDING));
        footerPanel.add(legendRow, BorderLayout.CENTER);
        return footerPanel;
    }

    // ---- Construction: shared helpers ------------------------------------------------------

    private static JSpinner createWeeksSpinner(int initialValue) {
        JSpinner spinner = new JSpinner(
                new SpinnerNumberModel(initialValue, WorkSchedule.MIN_WEEKS, WorkSchedule.MAX_WEEKS, 1)) {
            // FlatLaf has no minimum height for spinners, so their height follows the system font.
            // Like the buttons (minimumHeight in the theme), they are at least as tall as the
            // common control height, plus the room FlatLaf keeps for the focus ring, so that they
            // line up with the buttons whatever font the system provides.
            @Override
            public Dimension getPreferredSize() {
                Dimension size = super.getPreferredSize();
                if (!isPreferredSizeSet()) {
                    size.height = Math.max(size.height, controlHeight());
                }
                return size;
            }
        };
        spinner.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_CYCLE_WEEKS);
        JFormattedTextField field = textField(spinner);
        field.setColumns(3);
        field.setHorizontalAlignment(SwingConstants.LEADING);
        return spinner;
    }

    /** The common control height, plus the room FlatLaf keeps around a control for its focus ring. */
    private static int controlHeight() {
        return UIScale.scale(CalendarStyle.size(CalendarStyle.CONTROL_MINIMUM_HEIGHT))
                + 2 * UIScale.scale(UIManager.getInt("Component.focusWidth"));
    }

    private static JFormattedTextField textField(JSpinner spinner) {
        return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
    }

    /** A panel styled by the theme as a section: white, with a subtle rounded outline. */
    private static JPanel createSection(String styleClass) {
        JPanel section = new JPanel();
        section.putClientProperty(FlatClientProperties.STYLE_CLASS, styleClass);
        return section;
    }

    private static JLabel fieldCaption(String text) {
        JLabel caption = new JLabel(text);
        caption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_FIELD_CAPTION);
        return caption;
    }

    /** A caption above its control, with room on the right for the next field. */
    private static JPanel labeledField(JLabel caption, JComponent control) {
        JPanel field = new JPanel(new BorderLayout(0, CalendarStyle.scale(CAPTION_GAP)));
        field.setOpaque(false);
        field.setBorder(CalendarStyle.padding(0, 0, 0, FIELD_GAP));
        field.add(caption, BorderLayout.NORTH);
        field.add(control, BorderLayout.CENTER);
        return field;
    }

    private static JTextArea createStatusArea() {
        JTextArea area = new JTextArea(" ");
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(UIManager.getFont("Label.font"));
        area.setBorder(BorderFactory.createEmptyBorder());
        area.getAccessibleContext().setAccessibleName("Status");
        return area;
    }

    private static JLabel legendEntry(String text, SwatchIcon swatch) {
        JLabel entry = new JLabel(text, swatch, SwingConstants.LEADING);
        entry.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_LEGEND);
        entry.setIconTextGap(8);
        entry.setBorder(CalendarStyle.padding(0, 0, 0, 24));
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

    JComboBox<ScheduleType> getScheduleTypeComboBox() {
        return scheduleTypeComboBox;
    }

    JComboBox<DayOfWeek> getOnSiteDayComboBox() {
        return onSiteDayComboBox;
    }

    /** True if the week count fields are shown, false if the on-site day field is shown instead. */
    boolean isShowingWeeklyControls() {
        return remoteWeeksField.isVisible() && onSiteWeeksField.isVisible() && !onSiteDayField.isVisible();
    }

    /** True if the on-site day field is shown, and the week count fields are hidden. */
    boolean isShowingSingleDayControls() {
        return onSiteDayField.isVisible() && !remoteWeeksField.isVisible() && !onSiteWeeksField.isVisible();
    }

    String getSelectedWeekCaption() {
        return selectedWeekCaption.getText();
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

    /** The navigation cursor: the month of the monthly view, whose year the annual view shows. */
    YearMonth getNavigationCursor() {
        return visibleMonth.getYearMonth();
    }

    CalendarView getView() {
        return view;
    }

    AnnualCalendarPanel getAnnualCalendarPanel() {
        return annualPanel;
    }

    JToggleButton getMonthlyViewButton() {
        return monthlyViewButton;
    }

    JToggleButton getAnnualViewButton() {
        return annualViewButton;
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

    /** True while a theme save is queued or running. */
    boolean isThemeSavePending() {
        return themeSavesCompleted != themeSavesRequested;
    }

    /** Theme the file is expected to hold, or null if unknown. */
    ThemePreference getExpectedSavedTheme() {
        return expectedSavedTheme;
    }

    String getMonthText() {
        return monthLabel.getText();
    }

    /** Text of the selected week field: a week range or {@value #NO_SELECTED_WEEK_TEXT}. */
    String getSelectedWeekText() {
        return selectedWeekLabel.getText();
    }

    /** Full sentence about the active cycle, given as the tooltip and accessible description. */
    String getActiveCycleText() {
        return activeCycleDescription();
    }

    /** Short visible summary of the active cycle, such as {@code Active: 3 remote + 1 on-site}. */
    String getActiveCycleSummaryText() {
        return activeCycleLabel.getText();
    }

    String getStatusText() {
        return statusArea.getText();
    }

    Color getStatusColor() {
        return statusArea.getForeground();
    }

    StatusSeverity getStatusSeverity() {
        return statusSeverity;
    }

    /** Legend entries, in the order they are shown. */
    List<JLabel> getLegendEntries() {
        return List.copyOf(legendEntries.values());
    }

    JLabel getActiveCycleLabel() {
        return activeCycleLabel;
    }

    JLabel getSelectedWeekLabel() {
        return selectedWeekLabel;
    }

    JComponent getSelectedWeekField() {
        return selectedWeekField;
    }

    // ---- Nested types ----------------------------------------------------------------------

    /**
     * A non-editable choice among fixed values, shown by English labels and as tall as the other
     * controls. With no selection it shows its placeholder, if any, and is wide enough for it.
     */
    private static final class ChoiceComboBox<T> extends JComboBox<T> {

        private final transient Function<T, String> labeler;
        private final String placeholder;

        ChoiceComboBox(T[] values, Function<T, String> labeler, String placeholder) {
            super(values);
            this.labeler = labeler;
            this.placeholder = placeholder;
            // A renderer that is not a UIResource is kept by theme changes; JComboBox.updateUI
            // updates its look and feel together with the combo box.
            setRenderer(new DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                        boolean isSelected, boolean cellHasFocus) {
                    return super.getListCellRendererComponent(list, text(value), index, isSelected, cellHasFocus);
                }
            });
        }

        @SuppressWarnings("unchecked")
        private String text(Object value) {
            if (value == null) {
                return placeholder == null ? " " : placeholder;
            }
            return labeler.apply((T) value);
        }

        // Like the spinners, at least as tall as the common control height, whatever font the
        // system provides; FlatLaf has no minimum height for combo boxes either.
        @Override
        public Dimension getPreferredSize() {
            Dimension size = super.getPreferredSize();
            if (!isPreferredSizeSet()) {
                size.height = Math.max(size.height, controlHeight());
                if (placeholder != null) {
                    // The display size is measured from the items only, not from the placeholder.
                    FontMetrics metrics = getFontMetrics(getFont());
                    int widestItem = 0;
                    for (int index = 0; index < getItemCount(); index++) {
                        widestItem = Math.max(widestItem, metrics.stringWidth(text(getItemAt(index))));
                    }
                    size.width += Math.max(0, metrics.stringWidth(placeholder) - widestItem);
                }
            }
            return size;
        }
    }

    /** Kind of a status message: an error stays an error when the theme changes. */
    enum StatusSeverity {
        INFO, ERROR
    }

    /** Entries of the legend; each one explains a calendar style with a sample of it. */
    private enum LegendItem {
        REMOTE(DayCell.modeName(WorkMode.REMOTE)),
        ON_SITE(DayCell.modeName(WorkMode.ON_SITE)),
        NON_WORKING_DAYS("Non-working days"),
        TODAY("Today"),
        SELECTED_WEEK("Selected week");

        private final String text;

        LegendItem(String text) {
            this.text = text;
        }

        /** A sample of the calendar style, in the colors of the installed theme. */
        SwatchIcon swatch() {
            Color cellBorder = CalendarStyle.color(CalendarStyle.CELL_BORDER);
            Color workingDay = CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND);
            return switch (this) {
                case REMOTE -> new SwatchIcon(DayCell.modeBackground(WorkMode.REMOTE), cellBorder, 1f);
                case ON_SITE -> new SwatchIcon(DayCell.modeBackground(WorkMode.ON_SITE), cellBorder, 1f);
                case NON_WORKING_DAYS -> new SwatchIcon(
                        CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND), cellBorder, 1f);
                case TODAY -> new SwatchIcon(workingDay, CalendarStyle.color(CalendarStyle.TODAY_OUTLINE), 2f);
                case SELECTED_WEEK -> new SwatchIcon(
                        workingDay, CalendarStyle.color(CalendarStyle.WEEK_SELECTION_OUTLINE), 2.5f);
            };
        }
    }
}
