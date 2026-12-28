package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.KeyboardFocusManager;
import java.awt.LayoutManager;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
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
import javax.swing.Timer;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;
import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.config.SavedPreferences;
import com.github.lrsegura.hybridworkcalendar.config.StoredPlanner;
import com.github.lrsegura.hybridworkcalendar.config.ThemePreference;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon.ReferenceProblem;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.domain.WorkScheduleStatistics;
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.FileProblems;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedValue;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.ui.ChevronIcon.Direction;

/**
 * Content of the main window: the cycle settings, the month toolbar, the calendar and the legend.
 * It coordinates four separate kinds of state of the work schedule, and hands the vacation planner
 * (RF-17), chosen with the planning mode selector, to {@link VacationPlanner}, which keeps its own:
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
 * week counts for a weekly cycle, the on-site day for a single-day schedule, and neither they nor
 * the selected week for a type that is not hybrid. The hidden controls
 * keep their in-session values, which are neither validated nor saved. Navigation lives in a
 * separate toolbar, which also switches between the monthly calendar and the annual overview. Both
 * views show the same active schedule and select the same pending reference week; the annual one
 * also opens a month in the monthly view.
 *
 * <p>While a schedule that is not hybrid is active (RF-18), 100% on-site or 100% remote, there is
 * no cycle to show, and the vacation planner takes over: the work schedule is not available, and
 * the schedule type, Reset and Generate are shown beside the calendar of the planner. Choosing a
 * hybrid type makes the work schedule available again, only to set the cycle up: nothing about the
 * pending cycle, or about the last one, which is kept to go back to it, is shown as active until
 * Generate saves it. {@link #isWorkScheduleAvailable()} is the only rule about all this.
 *
 * <p>File operations run on the given executor, outside the Event Dispatch Thread, one at a time:
 * Generate and Reset are disabled while one is in progress. A new state becomes active only after
 * it has been saved, so a failed write leaves both the file and the active cycle unchanged.
 *
 * <p>A theme change only touches the presentation: {@link #refreshTheme()} takes the colors, icons
 * and sizes of the new theme and keeps every kind of state above, the status message included.
 * So does a language change: {@link #applyLanguage} shows every text in the new language, the
 * status message too, which is kept as a message rather than as text for that reason.
 *
 * <p>It is a panel rather than part of the window so that this coordination can be tested headless.
 */
final class MainPanel extends JPanel {

    private static final Pattern WHOLE_NUMBER = Pattern.compile("\\d{1,9}");
    /** In English, as the selected week field shows it in English; see {@link #getSelectedWeekText()}. */
    static final String NO_SELECTED_WEEK_TEXT = "Click a week in the calendar";

    /** Working days that a single-day schedule can be on-site, in calendar order. */
    private static final DayOfWeek[] WORKING_DAYS = {
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY};

    /** The first of a year of weeks to measure texts with; it is in two years. */
    private static final LocalDate MEASURED_WEEK = LocalDate.of(2025, 12, 28);

    // Spacing in unscaled pixels: CalendarStyle.padding and CalendarStyle.scale scale it for the
    // display. Control heights come from the theme (controlMinimumHeight).
    /** Space between the window sides and the sections; it lines them up with the calendar cells. */
    private static final int OUTER_PADDING = 11;
    private static final int SECTION_GAP = 8;
    private static final int FIELD_GAP = 16;
    private static final int FIELD_ROW_GAP = 6;
    private static final int CAPTION_GAP = 4;
    private static final int BUTTON_GAP = 8;
    /** Between the groups of the toolbar: the view selector and Today, or two sides of a row. */
    private static final int TOOLBAR_GAP = 16;
    /** Smaller beside the calendar, so that the summary below fits at the minimum window height. */
    private static final int PLANNER_CAPTION_GAP = 2;
    private static final int LEGEND_ROW_GAP = 4;
    private static final int LEGEND_ENTRY_GAP = 24;

    /** How often the current date is checked while the window is open; actions check it too. */
    private static final int DATE_CHECK_MILLIS = 60_000;

    private final Clock clock;
    /**
     * The current date everything shown and decided is based on (RF-25). Only {@link #refreshDate()}
     * replaces it, with everything that depends on it.
     */
    private PlanningHorizon horizon;
    private final Timer dateTimer = new Timer(DATE_CHECK_MILLIS, event -> refreshDate());
    private final ApplicationConfigStore configStore;
    private final Executor ioExecutor;
    private final CalendarPanel calendarPanel = new CalendarPanel();
    private final AnnualCalendarPanel annualPanel = new AnnualCalendarPanel();
    private final CardLayout calendarCards = new CardLayout();
    /** The central area: the monthly calendar or the annual overview, one at a time. */
    private final JPanel calendarViews = new JPanel(calendarCards);
    private final JToggleButton scheduleModeButton = new JToggleButton();
    private final JToggleButton plannerModeButton = new JToggleButton();
    private final JToggleButton monthlyViewButton = new JToggleButton();
    private final JToggleButton annualViewButton = new JToggleButton();
    /** The language of every text shown; a language change replaces it. */
    private Messages messages;
    private final JComboBox<ScheduleType> scheduleTypeComboBox =
            new ChoiceComboBox<>(ScheduleType.values(), type -> scheduleTypeLabel(type, messages), null);
    private final JSpinner remoteWeeksSpinner = createWeeksSpinner(WorkSchedule.DEFAULT_REMOTE_WEEKS);
    private final JSpinner onSiteWeeksSpinner = createWeeksSpinner(WorkSchedule.DEFAULT_ON_SITE_WEEKS);
    private final JComboBox<DayOfWeek> onSiteDayComboBox =
            new ChoiceComboBox<>(WORKING_DAYS, day -> messages.standaloneDayName(day),
                    () -> messages.text("settings.onSiteDay.placeholder"));
    private final JButton generateButton = new JButton();
    private final JButton resetButton = new JButton();
    private final JLabel selectedWeekLabel = new JLabel();
    private final JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
    private final JButton previousMonthButton = new JButton();
    private final JButton nextMonthButton = new JButton();
    private final JButton todayButton = new JButton();
    private final JLabel activeCycleLabel = new JLabel();
    private final JTextArea statusArea = createStatusArea();
    private final Map<LegendItem, JLabel> legendEntries = new EnumMap<>(LegendItem.class);

    // Captions of the fields, whose texts and mnemonics follow the language.
    private JLabel scheduleTypeCaption;
    private JLabel remoteWeeksCaption;
    private JLabel onSiteWeeksCaption;
    private JLabel onSiteDayCaption;
    private JComponent viewSelector;
    private JComponent modeSelector;
    /** The cycle settings, which the settings of the planner replace while planning. */
    private JPanel scheduleSection;

    // Fields shown for one schedule type only, and the caption that names the selected week.
    private JPanel remoteWeeksField;
    private JPanel onSiteWeeksField;
    private JPanel onSiteDayField;
    private JPanel weekField;
    private JLabel selectedWeekCaption;

    // The controls that the planner shows too while a schedule that is not hybrid is active, their
    // places in the cycle settings, and those beside the calendar of the planner.
    private JPanel actionButtons;
    private JPanel scheduleTypeField;
    private JPanel actionsColumn;
    private final JPanel plannerTypeField = new JPanel(new BorderLayout(0, CalendarStyle.scale(PLANNER_CAPTION_GAP)));
    private final JPanel plannerActions = new JPanel(new StackLayout(CalendarStyle.scale(PLANNER_CAPTION_GAP)));
    private JPanel plannerScheduleSection;

    // Sizes measured from the theme fonts and controls; they are measured again after a theme change.
    private JPanel selectedWeekField;
    private ActionRowLayout settingsRows;

    /**
     * Navigation cursor: the month the monthly view shows; the annual view shows its year. Moving
     * by a year keeps its month, so returning to the monthly view shows the same month of the year.
     */
    private CalendarMonth visibleMonth;
    /** The calendar shown in the central area. */
    private CalendarView view = CalendarView.MONTHLY;
    /** What the calendars are used for; the application always starts with the work schedule. */
    private PlanningMode mode = PlanningMode.WORK_SCHEDULE;
    private final VacationPlanner planner;
    private final WorkScheduleStatisticsPanel statisticsPanel;
    /** Pending reference chosen in the calendar; it does not change the active cycle by itself. */
    private LocalDate selectedWeekStart;
    /** Schedule applied by the last successful Generate or restored at startup, or null. */
    private WorkSchedule activeSchedule;
    /** The hybrid cycle the file keeps while the active schedule is not hybrid, or null; never active itself. */
    private WorkSchedule lastHybrid;
    /** The schedule type chosen now, to know which one a new choice replaces. */
    private ScheduleType pendingType = ScheduleType.WEEKLY;
    /** The types whose settings the user changed since a hybrid cycle was applied, restored or reset. */
    private final Set<ScheduleType> editedTypes = EnumSet.noneOf(ScheduleType.class);
    /**
     * The week the user selected for each edited type, while the active schedule is not hybrid.
     * Otherwise the two hybrid types share {@link #selectedWeekStart}.
     */
    private final Map<ScheduleType, LocalDate> draftWeeks = new EnumMap<>(ScheduleType.class);
    /** Told whenever what can be exported may have changed: the cycle, the plan or the period shown. */
    private Runnable exportableListener = () -> {
    };
    /** True while Generate or Reset is saving; no other one may start meanwhile. */
    private boolean busy;
    /** True while restoring or resetting the controls, whose change events then show no pending hint. */
    private boolean settingControls;
    /** True while the status area shows a pending hint, which is cleared once nothing is pending. */
    private boolean pendingHintShown;
    /** The last message about a week that cannot be selected, which the next accepted choice takes away. */
    private LocalizedMessage weekRefusal;
    /**
     * Theme the configuration file holds once the queued file operations complete, or null when
     * that is not known (the file could not be read, holds an invalid theme or a save failed).
     * Choosing this theme again writes nothing.
     */
    private ThemePreference expectedSavedTheme;
    /** Number of theme saves requested, and of those completed; they complete in order. */
    private int themeSavesRequested;
    private int themeSavesCompleted;
    /**
     * The theme save failure reported in the status area, or null; a later successful save
     * replaces it if it is still shown. It is recognized by identity, never by its text.
     */
    private LocalizedMessage themeSaveError;
    /**
     * Language the configuration file holds once the queued file operations complete, or null
     * when that is not known; as for the theme, choosing this language again writes nothing.
     */
    private ApplicationLanguage expectedSavedLanguage;
    /** Number of language saves requested, and of those completed; they complete in order. */
    private int languageSavesRequested;
    private int languageSavesCompleted;
    /** The language save failure reported in the status area, or null, as for the theme. */
    private LocalizedMessage languageSaveError;
    /** The message in the status area, or null for none; it is shown in the current language. */
    private Localizable statusMessage;
    /** Kind of the message in the status area, kept apart from its color, which follows the theme. */
    private StatusSeverity statusSeverity = StatusSeverity.INFO;
    /**
     * The mode an informational message is about, which it does not outlast, or null when it is
     * about neither, such as an export or the theme. Errors stay whatever the mode.
     */
    private PlanningMode statusMode;
    /** What stays of a startup error that begins with the restored cycle once the planner is shown, or null. */
    private Localizable statusWithoutCycle;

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
        this(clock, configStore, loaded, ioExecutor, Messages.english());
    }

    /**
     * Creates the content in a language and restores the configuration read at startup.
     *
     * @param messages the language to start in, already resolved from the saved preference
     */
    MainPanel(Clock clock, ApplicationConfigStore configStore, ConfigLoadResult loaded, Executor ioExecutor,
            Messages messages) {
        super((LayoutManager) null);
        Objects.requireNonNull(loaded, "Loaded configuration must not be null.");
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        this.clock = Objects.requireNonNull(clock, "Clock must not be null.");
        this.horizon = new PlanningHorizon(LocalDate.now(clock));
        this.configStore = Objects.requireNonNull(configStore, "Configuration store must not be null.");
        this.ioExecutor = Objects.requireNonNull(ioExecutor, "Executor must not be null.");

        planner = new VacationPlanner(new PlannerState(loaded.planner(), horizon), configStore,
                createNumberSpinner(VacationRequest.DEFAULT_DAYS, VacationRequest.MIN_DAYS, VacationRequest.MAX_DAYS),
                new PlannerHost(), new SwingPlannerDialogs(this), messages);

        statisticsPanel = new WorkScheduleStatisticsPanel(messages);
        scheduleSection = createConfigurationPanel();
        planner.getSection().setVisible(false);
        planner.getSummary().setVisible(false);
        // Only one of the two sections is visible, and an invisible one takes no room.
        JPanel settingsArea = new JPanel(new StackLayout(0));
        settingsArea.add(scheduleSection);
        settingsArea.add(planner.getSection());
        JPanel headerPanel = new JPanel(new StackLayout(CalendarStyle.scale(SECTION_GAP)));
        headerPanel.setBorder(CalendarStyle.padding(SECTION_GAP, OUTER_PADDING, SECTION_GAP, OUTER_PADDING));
        headerPanel.add(settingsArea);
        headerPanel.add(createNavigationPanel());
        calendarViews.add(calendarPanel, CalendarView.MONTHLY.name());
        calendarViews.add(annualPanel, CalendarView.ANNUAL.name());
        plannerScheduleSection = createPlannerScheduleSection();
        JPanel sidePanel = new JPanel(new StackLayout(0));
        sidePanel.add(plannerScheduleSection);
        sidePanel.add(planner.getSummary(), StackLayout.FLEXIBLE);
        sidePanel.add(statisticsPanel, StackLayout.FLEXIBLE);
        JPanel footerPanel = createFooterPanel();
        // The width that Monthly needs in both views, so that switching them moves nothing.
        setLayout(new MainLayout(headerPanel, calendarViews, this::calendarMinimumSize,
                () -> calendarPanel.getMinimumSize().width, sidePanel, footerPanel));
        for (JPanel part : List.of(headerPanel, calendarViews, sidePanel, footerPanel)) {
            add(part);
        }
        applyTexts();
        updateMeasuredSizes();

        calendarPanel.setWeekSelectionListener(this::onWeekSelected);
        annualPanel.setWeekSelectionListener(this::onWeekSelected);
        calendarPanel.setWeekChecks(this::acceptsWeekOf, this::acceptsWeek);
        annualPanel.setWeekCheck(this::acceptsWeekOf);
        calendarPanel.setWheelListener(step -> navigateFrom(CalendarView.MONTHLY, step));
        annualPanel.setWheelListener(step -> navigateFrom(CalendarView.ANNUAL, step));
        annualPanel.setMonthOpenedListener(this::openMonth);
        calendarPanel.setDateListener(planner::chooseDate);
        annualPanel.setDateListener(planner::chooseDate);
        remoteWeeksSpinner.addChangeListener(event -> onParameterChanged(ScheduleType.WEEKLY));
        onSiteWeeksSpinner.addChangeListener(event -> onParameterChanged(ScheduleType.WEEKLY));
        scheduleTypeComboBox.addActionListener(event -> onScheduleTypeChosen());
        onSiteDayComboBox.addActionListener(event -> onParameterChanged(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS));
        generateButton.addActionListener(event -> generate());
        resetButton.addActionListener(event -> reset());

        calendarPanel.applyLanguage(messages);
        annualPanel.applyLanguage(messages);
        showMonth(currentMonth());
        updateLabels();
        applyLoadResult(loaded);
        showPlan();
        reportStoredWarnings(loaded);
        expectedSavedTheme = loaded.theme().orElse(null);
        expectedSavedLanguage = loaded.language().orElse(null);
    }

    /** The least size of the calendar shown: every week in Monthly, a row of months in Annual. */
    private Dimension calendarMinimumSize() {
        return view == CalendarView.MONTHLY ? calendarPanel.getMinimumSize() : annualPanel.getMinimumSize();
    }

    // ---- Language --------------------------------------------------------------------------

    /**
     * Shows every text in another language. Like {@link #refreshTheme()}, it only changes the
     * presentation: it runs no action, does not touch the file, and keeps the view, the cursor and
     * the annual scroll position, the active cycle, the pending settings (text still being edited
     * included), the selection, the focus and the status message, which is shown in the new
     * language with its severity. Both views are updated, the hidden one too.
     */
    void applyLanguage(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        applyTexts();
        calendarPanel.applyLanguage(messages);
        annualPanel.applyLanguage(messages);
        planner.applyLanguage(messages);
        statisticsPanel.applyLanguage(messages);
        updateNavigationLabels();
        showScheduleTypeControls();
        updateModeAvailability();
        updateLabels();
        renderStatus();
        updateMeasuredSizes();
        revalidate();
        repaint();
    }

    Messages getMessages() {
        return messages;
    }

    /**
     * Saves the language chosen in the menu, once it has been applied, without touching the cycle,
     * the theme or the pending settings. As for the theme, nothing is written if the file holds this
     * language already, or will once the queued operations complete; a failed save is reported and
     * leaves the language shown, and choosing it again retries.
     */
    void saveLanguage(ApplicationLanguage language) {
        Objects.requireNonNull(language, "Language must not be null.");
        if (language == expectedSavedLanguage) {
            return;
        }
        expectedSavedLanguage = language;
        int request = ++languageSavesRequested;
        runInBackground(false, () -> {
            configStore.saveLanguage(language);
            return null;
        }, saved -> {
            languageSavesCompleted = request;
            if (languageSaveError != null && statusMessage == languageSaveError) {
                showInfo(LocalizedMessage.of("status.languageSaved"));
            }
            languageSaveError = null;
        }, failure -> {
            languageSavesCompleted = request;
            // The outcome of an older choice is not reported: the latest choice reports its own.
            if (request == languageSavesRequested) {
                expectedSavedLanguage = null;
                languageSaveError = LocalizedMessage.of("status.languageSaveFailed", FileProblems.describe(failure));
                showError(languageSaveError);
            }
        });
    }

    /** The texts that do not depend on the state: captions, buttons, fixed tooltips, legend. */
    private void applyTexts() {
        applyCaption(scheduleTypeCaption, "settings.scheduleType");
        scheduleTypeComboBox.getAccessibleContext().setAccessibleName(messages.text("settings.scheduleType"));
        applyCaption(onSiteDayCaption, "settings.onSiteDay");
        onSiteDayComboBox.setToolTipText(messages.text("settings.onSiteDay.tooltip"));
        onSiteDayComboBox.getAccessibleContext().setAccessibleName(messages.text("settings.onSiteDay"));
        applyCaption(remoteWeeksCaption, "settings.remoteWeeks");
        remoteWeeksSpinner.setToolTipText(messages.format("settings.remoteWeeks.tooltip",
                WorkSchedule.MIN_WEEKS, WorkSchedule.MAX_WEEKS));
        textField(remoteWeeksSpinner).getAccessibleContext().setAccessibleName(messages.text("settings.remoteWeeks"));
        applyCaption(onSiteWeeksCaption, "settings.onSiteWeeks");
        onSiteWeeksSpinner.setToolTipText(messages.format("settings.onSiteWeeks.tooltip",
                WorkSchedule.MIN_WEEKS, WorkSchedule.MAX_WEEKS));
        textField(onSiteWeeksSpinner).getAccessibleContext().setAccessibleName(messages.text("settings.onSiteWeeks"));
        ((ChoiceComboBox<?>) scheduleTypeComboBox).refreshTexts();
        ((ChoiceComboBox<?>) onSiteDayComboBox).refreshTexts();

        generateButton.setText(messages.text("settings.generate"));
        generateButton.setMnemonic(messages.mnemonic("settings.generate.mnemonic"));
        resetButton.setText(messages.text("settings.reset"));
        resetButton.setToolTipText(messages.text("settings.reset.tooltip"));
        todayButton.setText(messages.text("navigation.today"));

        for (CalendarView shown : CalendarView.values()) {
            JToggleButton button = shown == CalendarView.MONTHLY ? monthlyViewButton : annualViewButton;
            String key = "view." + shown.name();
            button.setText(messages.text(key));
            button.setMnemonic(messages.mnemonic(key + ".mnemonic"));
            button.setToolTipText(messages.text(key + ".tooltip"));
            button.getAccessibleContext().setAccessibleName(messages.text(key + ".accessibleName"));
        }
        for (PlanningMode chosen : PlanningMode.values()) {
            JToggleButton button = modeButton(chosen);
            String key = "planning." + chosen.name();
            button.setText(messages.text(key + ".button"));
            button.setMnemonic(messages.mnemonic(key + ".mnemonic"));
            button.setToolTipText(messages.text(key + ".tooltip"));
            button.getAccessibleContext().setAccessibleName(messages.text(key));
        }
        modeSelector.getAccessibleContext().setAccessibleName(messages.text("planning.selector.accessibleName"));
        viewSelector.getAccessibleContext().setAccessibleName(messages.text("view.selector.accessibleName"));
        statusArea.getAccessibleContext().setAccessibleName(messages.text("status.accessibleName"));
        for (Map.Entry<LegendItem, JLabel> entry : legendEntries.entrySet()) {
            entry.getValue().setText(messages.text(entry.getKey().key));
        }
    }

    private void applyCaption(JLabel caption, String key) {
        caption.setText(messages.text(key));
        caption.setDisplayedMnemonic(messages.mnemonic(key + ".mnemonic"));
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
        planner.refreshTheme();
        statisticsPanel.refreshTheme();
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
            // Only a failure still shown is followed by a message; a normal save shows none.
            if (themeSaveError != null && statusMessage == themeSaveError) {
                showInfo(LocalizedMessage.of("status.themeSaved"));
            }
            themeSaveError = null;
        }, failure -> {
            themeSavesCompleted = request;
            // The outcome of an older choice is not reported: the latest choice reports its own.
            if (request == themeSavesRequested) {
                expectedSavedTheme = null;
                themeSaveError = LocalizedMessage.of("status.themeSaveFailed", FileProblems.describe(failure));
                showError(themeSaveError);
            }
        });
    }

    /**
     * Generate and Reset keep the theme and language the file held; each is the expected one
     * unless a save of that preference follows. A cycle save therefore never marks a language whose
     * save failed as saved: the file still holds the previous one, which it reports. An empty or
     * unknown language entry, which the cycle save keeps, is not a saved language, so choosing the
     * language shown still saves it and repairs the entry.
     */
    private void preferencesKeptBySave(SavedPreferences saved) {
        if (themeSavesCompleted == themeSavesRequested) {
            expectedSavedTheme = saved.theme();
        }
        if (languageSavesCompleted == languageSavesRequested) {
            expectedSavedLanguage = saved.language().orElse(null);
        }
    }

    // ---- Current date ----------------------------------------------------------------------

    /** The date is checked while the panel is in a window that exists, open or minimized. */
    @Override
    public void addNotify() {
        super.addNotify();
        dateTimer.start();
    }

    @Override
    public void removeNotify() {
        dateTimer.stop();
        super.removeNotify();
    }

    boolean isCheckingDate() {
        return dateTimer.isRunning();
    }

    /**
     * Takes the current date if it has changed: at midnight, after the computer was suspended, or
     * when its clock was set. What is over cannot be shown, selected or planned any more, so a month
     * or year that is over gives way to the current one. Everything else stays: the schedule, the
     * saved plan, and the pending choices, which are never moved to another date but may no longer be
     * applied. Nothing is saved.
     *
     * <p>It runs every minute, when the window gets the focus, and before every action that depends
     * on the date, so that none uses an old one.
     */
    void refreshDate() {
        PlanningHorizon current = new PlanningHorizon(LocalDate.now(clock));
        if (current.equals(horizon)) {
            return;
        }
        horizon = current;
        planner.getState().setHorizon(current);
        planner.refresh();
        // The calendars take the date with the month, and then the marks as of that date.
        showMonth(visibleMonth);
        showPlan();
        updateLabels();
        if (isShowingScheduleControls() && (pendingHintShown || statusMessage == null)) {
            showPendingHint();
        }
        exportableListener.run();
    }

    // ---- Actions ---------------------------------------------------------------------------

    private void applyLoadResult(ConfigLoadResult result) {
        switch (result.status()) {
            case RESTORED -> {
                WorkSchedule restored = result.schedule().orElseThrow();
                setControls(() -> {
                    scheduleTypeComboBox.setSelectedItem(restored.getType());
                    showParameters(restored);
                });
                activate(restored, result.lastHybrid().schedule().orElse(null));
                if (restored.isHybrid()) {
                    showInfo(PlanningMode.WORK_SCHEDULE, LocalizedMessage.of("status.restored"));
                } else {
                    showInfo(PlanningMode.VACATION_PLANNER,
                            LocalizedMessage.of("status.restored.notHybrid", scheduleTypeName(restored.getType())));
                }
            }
            case INVALID, UNAVAILABLE -> showError(result.warning().orElseThrow());
            case CREATED, NO_CYCLE -> updateLabels();
        }
    }

    /** Shows the reference week and the parameters of a hybrid cycle in the controls; other schedules have none. */
    private void showParameters(WorkSchedule schedule) {
        selectedWeekStart = schedule.isHybrid() ? schedule.getReferenceWeekStart() : null;
        switch (schedule.getType()) {
            case WEEKLY -> {
                resetSpinner(remoteWeeksSpinner, schedule.getRemoteWeeks());
                resetSpinner(onSiteWeeksSpinner, schedule.getOnSiteWeeks());
            }
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> onSiteDayComboBox.setSelectedItem(schedule.getOnSiteDay());
            case FULLY_ON_SITE, FULLY_REMOTE -> {
                // Nothing to show: the type is the whole schedule.
            }
        }
    }

    private void generate() {
        refreshDate();
        if (busy) {
            return;
        }
        // The candidate is captured here, complete and immutable: edits made while it is being
        // saved stay pending and are neither applied nor saved with it.
        WorkSchedule candidate = switch (selectedScheduleType()) {
            case WEEKLY -> weeklyCandidate();
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> singleDayCandidate();
            // The hidden settings of the hybrid types are not even read.
            case FULLY_ON_SITE -> WorkSchedule.fullyOnSite();
            case FULLY_REMOTE -> WorkSchedule.fullyRemote();
        };
        if (candidate == null) {
            return;
        }
        Optional<ReferenceProblem> problem = isAppliedBefore(candidate) ? Optional.empty() : horizon.problemOfNew(candidate);
        if (problem.isPresent()) {
            showError(referenceProblem(problem.get()));
            updateLabels();
            return;
        }
        List<ScheduleType> editedBefore = List.copyOf(editedTypes);
        if (candidate.isHybrid()) {
            // From here on, only what is edited while saving is newer than the applied cycle.
            editedTypes.clear();
        }
        runInBackground(true, () -> configStore.saveSchedule(candidate), saved -> {
            preferencesKeptBySave(saved);
            activate(candidate, saved.lastHybrid().orElse(null));
            String pendingChanges = pendingDiffersFromActive() ? ".pendingChanges" : "";
            if (candidate.isHybrid()) {
                showInfo(PlanningMode.WORK_SCHEDULE, LocalizedMessage.of("status.generated" + pendingChanges));
            } else {
                showInfo(PlanningMode.VACATION_PLANNER, LocalizedMessage.of("status.generated.notHybrid" + pendingChanges,
                        scheduleTypeName(candidate.getType())));
            }
        }, failure -> {
            editedTypes.addAll(editedBefore);
            showError(LocalizedMessage.of(candidate.isHybrid() && !isNotHybrid(activeSchedule)
                    ? "status.saveFailed" : "status.saveFailed.notHybrid", FileProblems.describe(failure)));
        });
    }

    /**
     * Whether a schedule is the active one or the last hybrid cycle, unchanged. Applying it again
     * restores it, however old its reference is; any other schedule is a new one, which cannot start
     * in the past.
     */
    private boolean isAppliedBefore(WorkSchedule schedule) {
        return schedule.equals(activeSchedule) || schedule.equals(lastHybrid);
    }

    private static LocalizedMessage referenceProblem(ReferenceProblem problem) {
        return LocalizedMessage.of("schedule.problem." + problem.name());
    }

    /**
     * Why the pending reference cannot be applied, or empty if it can, or if something is missing.
     * The number of weeks makes no difference, so text still being edited is not read.
     */
    private Optional<ReferenceProblem> pendingReferenceProblem() {
        ScheduleType chosen = selectedScheduleType();
        if (selectedWeekStart == null || !chosen.isHybrid() || isPending(activeSchedule) || isPending(lastHybrid)) {
            return Optional.empty();
        }
        DayOfWeek onSiteDay = selectedOnSiteDay();
        // Without a day yet, the last working day tells whether any is left.
        return horizon.problemOfNew(WorkSchedule.singleDayEveryFourWeeks(selectedWeekStart,
                chosen == ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS && onSiteDay != null ? onSiteDay : DayOfWeek.FRIDAY));
    }

    /** Reads the weekly controls; only they are validated, the hidden on-site day is ignored. */
    private WorkSchedule weeklyCandidate() {
        Integer remoteWeeks = readWeeks(remoteWeeksSpinner, "settings.remoteWeeks");
        if (remoteWeeks == null) {
            return null;
        }
        Integer onSiteWeeks = readWeeks(onSiteWeeksSpinner, "settings.onSiteWeeks");
        if (onSiteWeeks == null) {
            return null;
        }
        if (selectedWeekStart == null) {
            showError(LocalizedMessage.of("status.noWeek.weekly"));
            return null;
        }
        try {
            return new WorkSchedule(selectedWeekStart, remoteWeeks, onSiteWeeks);
        } catch (IllegalArgumentException exception) {
            // Not expected: the controls are validated above. The domain explains it in English.
            showError(LocalizedMessage.of("status.invalidSchedule", String.valueOf(exception.getMessage())));
            return null;
        }
    }

    /** Reads the single-day controls; the hidden week counts are ignored, even when invalid. */
    private WorkSchedule singleDayCandidate() {
        DayOfWeek onSiteDay = selectedOnSiteDay();
        if (selectedWeekStart == null) {
            showError(LocalizedMessage.of("status.noWeek.singleDay"));
            return null;
        }
        if (onSiteDay == null) {
            showError(LocalizedMessage.of("status.noDay"));
            onSiteDayComboBox.requestFocusInWindow();
            return null;
        }
        try {
            return WorkSchedule.singleDayEveryFourWeeks(selectedWeekStart, onSiteDay);
        } catch (IllegalArgumentException exception) {
            showError(LocalizedMessage.of("status.invalidSchedule", String.valueOf(exception.getMessage())));
            return null;
        }
    }

    /**
     * Makes a schedule active and colors the visible view with it, in the month or year the user is
     * viewing: activating never moves to the reference week. The hidden annual view takes the
     * schedule when it is shown. A schedule that is not hybrid has no colors, and moves to the
     * vacation planner.
     *
     * @param kept the last hybrid cycle the file keeps with the schedule, or null
     */
    private void activate(WorkSchedule schedule, WorkSchedule kept) {
        boolean separateWeeks = isNotHybrid(activeSchedule);
        activeSchedule = schedule;
        lastHybrid = kept;
        if (schedule.isHybrid()) {
            draftWeeks.clear();
            if (!pendingType.isHybrid()) {
                selectedWeekStart = schedule.getReferenceWeekStart();
            }
        } else {
            if (!separateWeeks && selectedWeekStart != null) {
                editedTypes.forEach(type -> draftWeeks.put(type, selectedWeekStart));
            }
            if (!pendingType.isHybrid() || !separateWeeks && !editedTypes.contains(pendingType)
                    && (kept == null || kept.getType() != pendingType)) {
                // The week was that of the replaced cycle, which the other hybrid type does not take.
                selectedWeekStart = null;
            }
        }
        showScheduleTypeControls();
        updateModeAvailability();
        scheduleChanged();
        calendarPanel.setWorkSchedule(activeSchedule);
        if (view == CalendarView.ANNUAL) {
            showAnnualYear();
        }
        updateLabels();
        exportableListener.run();
    }

    private void reset() {
        refreshDate();
        if (busy) {
            return;
        }
        runInBackground(true, configStore::saveWithoutCycle, saved -> {
            preferencesKeptBySave(saved);
            resetInMemory();
        }, failure -> showError(LocalizedMessage.of(isNotHybrid(activeSchedule) ? "status.resetFailed.notHybrid"
                : "status.resetFailed", FileProblems.describe(failure))));
    }

    private void resetInMemory() {
        boolean wasNotHybrid = isNotHybrid(activeSchedule);
        activeSchedule = null;
        lastHybrid = null;
        editedTypes.clear();
        draftWeeks.clear();
        scheduleChanged();
        selectedWeekStart = null;
        calendarPanel.setWorkSchedule(null);
        setControls(() -> {
            scheduleTypeComboBox.setSelectedItem(ScheduleType.WEEKLY);
            onSiteDayComboBox.setSelectedIndex(-1);
            resetSpinner(remoteWeeksSpinner, WorkSchedule.DEFAULT_REMOTE_WEEKS);
            resetSpinner(onSiteWeeksSpinner, WorkSchedule.DEFAULT_ON_SITE_WEEKS);
        });
        updateModeAvailability();
        if (wasNotHybrid) {
            // Only the schedule that is gone had made the planner the main mode.
            showMode(PlanningMode.WORK_SCHEDULE);
        }
        showView(CalendarView.MONTHLY);
        showMonth(currentMonth());
        updateLabels();
        clearStatus();
        exportableListener.run();
    }

    // ---- Schedules that are not hybrid -----------------------------------------------------

    private static boolean isNotHybrid(WorkSchedule schedule) {
        return schedule != null && !schedule.isHybrid();
    }

    /**
     * Whether the work schedule can be shown: always, except while the active schedule is not
     * hybrid and no hybrid type is chosen to replace it. With one chosen, it is available to set
     * the cycle up, without showing any as active.
     */
    private boolean isWorkScheduleAvailable() {
        return !isNotHybrid(activeSchedule) || selectedScheduleType().isHybrid();
    }

    /**
     * Keeps the planning mode, its selector and the place of the schedule type, Reset and Generate
     * in step with {@link #isWorkScheduleAvailable()}. It is called whenever the active schedule or
     * the chosen type may have changed.
     */
    private void updateModeAvailability() {
        boolean available = isWorkScheduleAvailable();
        if (!available) {
            showMode(PlanningMode.VACATION_PLANNER);
        }
        scheduleModeButton.setEnabled(available);
        scheduleModeButton.setToolTipText(messages.text(
                available ? "planning.WORK_SCHEDULE.tooltip" : "planning.WORK_SCHEDULE.unavailable"));
        placeScheduleControls();
    }

    /**
     * Moves the schedule type, the active schedule, Reset and Generate to the planner while it is
     * shown and the active schedule is not hybrid, and back to the cycle settings otherwise. They
     * are the same components in both places, so there is only one pending choice.
     */
    private void placeScheduleControls() {
        boolean inPlanner = mode == PlanningMode.VACATION_PLANNER && isNotHybrid(activeSchedule);
        if (inPlanner == plannerScheduleSection.isVisible()) {
            return;
        }
        Component focusOwner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        boolean focused = focusOwner == scheduleTypeComboBox || focusOwner == resetButton || focusOwner == generateButton;
        // The choice that moves the combo box may come from its open list.
        scheduleTypeComboBox.setPopupVisible(false);
        JPanel typePlace = inPlanner ? plannerTypeField : scheduleTypeField;
        typePlace.add(scheduleTypeCaption, BorderLayout.NORTH);
        typePlace.add(scheduleTypeComboBox, BorderLayout.CENTER);
        JPanel actionsPlace = inPlanner ? plannerActions : actionsColumn;
        actionsPlace.add(activeCycleLabel);
        actionsPlace.add(actionButtons);
        plannerScheduleSection.setVisible(inPlanner);
        if (focused) {
            focusOwner.requestFocusInWindow();
        }
        revalidate();
        repaint();
    }

    /** A type was chosen: by the user, or by a restore or reset. */
    private void onScheduleTypeChosen() {
        ScheduleType previous = pendingType;
        pendingType = selectedScheduleType();
        boolean replacing = !settingControls && isNotHybrid(activeSchedule);
        if (replacing && previous != pendingType) {
            showDraftOf(pendingType, previous);
        }
        showScheduleTypeControls();
        updateSelectedWeekLegend();
        updateModeAvailability();
        if (replacing && pendingType.isHybrid()) {
            // A cycle is set up in the work schedule, whose settings open for it.
            showMode(PlanningMode.WORK_SCHEDULE);
        }
        onPendingControlChanged();
    }

    /**
     * Shows the settings of the type chosen to replace a schedule that is not hybrid: those of the
     * last hybrid cycle, if it is of that type and the user has not changed them since, or else what
     * the controls of the type hold, with the week selected for it, if any.
     */
    private void showDraftOf(ScheduleType chosen, ScheduleType previous) {
        if (selectedWeekStart != null && editedTypes.contains(previous)) {
            draftWeeks.put(previous, selectedWeekStart);
        }
        setControls(() -> {
            if (lastHybrid != null && lastHybrid.getType() == chosen && !editedTypes.contains(chosen)) {
                showParameters(lastHybrid);
                return;
            }
            selectedWeekStart = draftWeeks.get(chosen);
            if (chosen == ScheduleType.WEEKLY) {
                // Text that was never a valid number of weeks is not a draft to go back to.
                resetSpinner(remoteWeeksSpinner, (Integer) remoteWeeksSpinner.getValue());
                resetSpinner(onSiteWeeksSpinner, (Integer) onSiteWeeksSpinner.getValue());
            }
        });
    }

    /** A setting of a hybrid type changed: by the user, whose draft it is then, or by a restore or reset. */
    private void onParameterChanged(ScheduleType type) {
        if (!settingControls) {
            editedTypes.add(type);
        }
        onPendingControlChanged();
    }

    /** Whether the schedule type and Generate are shown, and with them the hints about the pending settings. */
    private boolean isShowingScheduleControls() {
        return mode == PlanningMode.WORK_SCHEDULE || isNotHybrid(activeSchedule);
    }

    // ---- Vacation planner ------------------------------------------------------------------

    /** The active cycle was applied or removed: the vacations keep their dates, not their statistics. */
    private void scheduleChanged() {
        planner.getState().setSchedule(activeSchedule);
        planner.refresh();
        showPlan();
    }

    /**
     * Shows the settings of a planning mode and lets the calendars select weeks or dates. The view,
     * the cursor, the pending cycle settings and the simulation are kept, and nothing is saved. The
     * work schedule is not shown while it is not available, whatever asks for it.
     */
    private void showMode(PlanningMode shown) {
        if (shown == PlanningMode.WORK_SCHEDULE && !isWorkScheduleAvailable()) {
            modeButton(mode).setSelected(true);
            return;
        }
        modeButton(shown).setSelected(true);
        if (shown == mode) {
            return;
        }
        PlanningMode left = mode;
        mode = shown;
        boolean planning = shown == PlanningMode.VACATION_PLANNER;
        // One status line, in whichever section is visible.
        (planning ? planner.getSection() : scheduleSection).add(statusArea);
        scheduleSection.setVisible(!planning);
        planner.getSection().setVisible(planning);
        planner.getSummary().setVisible(planning);
        placeScheduleControls();
        leaveStatusOf(left);
        if (planning) {
            planner.enter();
        } else {
            showPlan();
        }
        updateLabels();
        if (statusMessage == null && isShowingScheduleControls()) {
            showPendingHint();
        }
        exportableListener.run();
        revalidate();
        repaint();
    }

    private JToggleButton modeButton(PlanningMode of) {
        return of == PlanningMode.WORK_SCHEDULE ? scheduleModeButton : plannerModeButton;
    }

    /** Marks the holidays and the vacation of the mode in the visible view; the annual one takes them when shown. */
    private void showPlan() {
        CalendarPlan plan = planner.getState().calendarPlan(mode);
        calendarPanel.setPlan(plan);
        if (view == CalendarView.ANNUAL) {
            annualPanel.setPlan(plan);
        }
        boolean planning = mode == PlanningMode.VACATION_PLANNER;
        boolean vacation = planning || plan.overlay().vacation().isPresent();
        legendEntries.get(LegendItem.VACATION_DAY).setVisible(vacation);
        legendEntries.get(LegendItem.DAY_OFF).setVisible(vacation);
        legendEntries.get(LegendItem.HOLIDAY).setVisible(planning || !plan.overlay().holidays().getHolidays().isEmpty());
        legendEntries.get(LegendItem.COMPANY_DAY).setVisible(!plan.overlay().holidays().getCompanyDays().isEmpty());
        // Without a hybrid cycle to come, no date is colored by its work mode.
        legendEntries.get(LegendItem.REMOTE).setVisible(!isNotHybrid(activeSchedule));
        legendEntries.get(LegendItem.ON_SITE).setVisible(!isNotHybrid(activeSchedule));
        updateSelectedWeekLegend();
        showStatistics();
    }

    /**
     * Shows the statistics (RF-26) of the period shown in the work schedule, and hides them in the
     * planner, which has its own summary. They follow only from what is applied: the active schedule,
     * the current date, and the registered days and the saved plan of the file. Whatever changes one
     * of these, the period or the mode ends here.
     */
    private void showStatistics() {
        boolean shown = mode == PlanningMode.WORK_SCHEDULE;
        statisticsPanel.setVisible(shown);
        if (!shown) {
            return;
        }
        CalendarOverlay applied = planner.getState().overlay(PlanningMode.WORK_SCHEDULE);
        YearMonth cursor = visibleMonth.getYearMonth();
        statisticsPanel.show(view == CalendarView.MONTHLY
                ? WorkScheduleStatistics.ofMonth(cursor, activeSchedule, horizon, applied)
                : WorkScheduleStatistics.ofYear(Year.of(cursor.getYear()), activeSchedule, horizon, applied));
    }

    /** Both calendars draw the selected week, while weeks can be selected. */
    private void updateSelectedWeekLegend() {
        legendEntries.get(LegendItem.SELECTED_WEEK).setVisible(
                mode == PlanningMode.WORK_SCHEDULE && selectedScheduleType().isHybrid());
    }

    /**
     * Shows the pending reference week in both calendars, the hidden one included, or none while the
     * chosen type has no reference; weeks can only be selected while it has one. It is not a
     * selection of the user: no calendar reports it back.
     */
    private void showSelectedWeek() {
        boolean hybrid = selectedScheduleType().isHybrid();
        LocalDate shown = hybrid ? selectedWeekStart : null;
        calendarPanel.setSelectedWeekStart(shown);
        calendarPanel.setWeekSelectable(hybrid);
        annualPanel.setSelectedWeekStart(shown);
        annualPanel.setWeekSelectable(hybrid);
    }

    /**
     * Adds to the startup message what is wrong with the last hybrid cycle, the holidays or the
     * saved plan in the file, none of which affects the active schedule.
     */
    private void reportStoredWarnings(ConfigLoadResult loaded) {
        StoredPlanner stored = loaded.planner();
        LocalizedMessage warnings = null;
        for (LocalizedMessage warning : new LocalizedMessage[] {loaded.lastHybrid().warning().orElse(null),
                stored.holidayWarning().orElse(null), stored.companyDayWarning().orElse(null),
                stored.vacationWarning().orElse(null), planner.savedPlanProblem()}) {
            if (warning != null) {
                warnings = warnings == null ? warning : LocalizedMessage.of("status.twoSentences", warnings, warning);
            }
        }
        if (warnings == null) {
            return;
        }
        boolean aboutCycle = statusMode == PlanningMode.WORK_SCHEDULE;
        showError(statusMessage == null ? warnings
                : LocalizedMessage.of("status.twoSentences", statusMessage, warnings));
        statusWithoutCycle = aboutCycle ? warnings : null;
    }

    /** Connects the planner to the file executor, the status line and the calendars. */
    private final class PlannerHost implements VacationPlanner.Host {

        @Override
        public void refreshDate() {
            MainPanel.this.refreshDate();
        }

        @Override
        public void runInBackground(VacationPlanner.FileOperation operation, Runnable onSuccess,
                Consumer<IOException> onFailure) {
            MainPanel.this.runInBackground(false, () -> {
                operation.run();
                return null;
            }, done -> onSuccess.run(), onFailure);
        }

        @Override
        public void showInfo(Localizable message) {
            MainPanel.this.showInfo(PlanningMode.VACATION_PLANNER, message);
        }

        @Override
        public void showError(Localizable message) {
            MainPanel.this.showError(message);
        }

        @Override
        public void clearStatus(Localizable shown) {
            if (statusMessage == shown) {
                MainPanel.this.clearStatus();
            }
        }

        @Override
        public void plannerChanged() {
            showPlan();
            exportableListener.run();
        }

        @Override
        public LocalDate firstShownDate() {
            YearMonth cursor = visibleMonth.getYearMonth();
            return horizon.from(view == CalendarView.MONTHLY ? cursor.atDay(1) : cursor.withMonth(1).atDay(1));
        }

        @Override
        public LocalDate lastShownDate() {
            YearMonth cursor = visibleMonth.getYearMonth();
            return view == CalendarView.MONTHLY ? cursor.atEndOfMonth() : cursor.withMonth(12).atEndOfMonth();
        }

        @Override
        public void showDate(LocalDate date) {
            showMonth(new CalendarMonth(YearMonth.from(date)));
            if (view == CalendarView.ANNUAL) {
                annualPanel.scrollToMonth(date.getMonth());
            }
        }

        @Override
        public LocalDate proposedDate() {
            LocalDate today = horizon.asOf();
            return visibleMonth.isInMonth(today) ? today : visibleMonth.getYearMonth().atDay(1);
        }
    }

    // ---- PDF and iCalendar export ----------------------------------------------------------

    /**
     * What a PDF export of the current view would contain: the month shown in the monthly view, or
     * the year of the navigation cursor in the annual view, whatever part of it is scrolled into
     * view, with the active cycle. Pending settings and the selected week are never part of it.
     *
     * @return the request, or empty when the period has no workday of a cycle, registered day or
     *         vacation from the current date on
     */
    Optional<CalendarExportRequest> exportRequest() {
        refreshDate();
        ICalendarExportAction.Plan plan = exportedPlan();
        CalendarExportRequest request = CalendarExportRequest
                .of(view == CalendarView.MONTHLY ? ExportScope.MONTH : ExportScope.YEAR, visibleMonth.getYearMonth(),
                        activeSchedule, horizon)
                .withOverlay(plan.overlay(), plan.simulation())
                // The document is in the language shown when the export begins, and its suggested
                // name tells the mode it began in, whatever the document holds.
                .inLanguage(messages.getLanguage()).startedFrom(plan.origin());
        return Optional.of(request).filter(CalendarExportRequest::hasContent);
    }

    /** The holidays and the valid vacation shown: the simulation in the planner, the saved plan otherwise. */
    private ICalendarExportAction.Plan exportedPlan() {
        boolean planning = mode == PlanningMode.VACATION_PLANNER;
        CalendarOverlay overlay = planner.getState().overlay(mode);
        return new ICalendarExportAction.Plan(overlay,
                planning && overlay.vacation().isPresent() && !planner.getState().isDraftSaved(), planning);
    }

    /**
     * What an iCalendar export starts from: the active cycle, the navigation cursor (the month of
     * the monthly view, whose year the annual view shows, whatever part of it is scrolled into
     * view) and the view. Pending settings and the selected week are never part of it.
     *
     * @return the snapshot, or empty when neither the month nor its year has anything to export from
     *         the current date on
     */
    Optional<ICalendarExportAction.Snapshot> exportSnapshot() {
        refreshDate();
        return Optional.of(new ICalendarExportAction.Snapshot(activeSchedule, visibleMonth.getYearMonth(), view,
                messages.getLanguage(), exportedPlan(), horizon)).filter(ICalendarExportAction.Snapshot::hasEvents);
    }

    /**
     * Sets what to tell whenever what can be exported may have changed: a cycle, holidays or a
     * vacation applied or removed, or another period, view or mode shown. What is restored at
     * startup is applied before the listener can be set.
     */
    void setExportableListener(Runnable listener) {
        exportableListener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    /** Shows on the status line that a document was exported, in the language shown. */
    void showExportSucceeded(ExportCompletion completion) {
        showInfo(completion.status());
    }

    /** Shows on the status line why a document could not be exported, in the language shown. */
    void showExportFailed(Localizable message) {
        showError(message);
    }

    /**
     * Whether a date the user acted on in either calendar selects its week today, which may not be
     * the day the calendar was drawn on: a date that has just passed does not, although its week can
     * still be selected from another date.
     */
    private boolean acceptsWeekOf(LocalDate date) {
        refreshDate();
        return acceptOrTell(horizon.canSelectWeekOf(date));
    }

    /** The same for a whole row, which the keyboard acts on in the monthly view: its Sunday may be past. */
    private boolean acceptsWeek(LocalDate weekStart) {
        refreshDate();
        return acceptOrTell(horizon.isReferenceWeek(weekStart));
    }

    /** Tells that a week cannot be selected, or takes that message away. The pending week stays. */
    private boolean acceptOrTell(boolean accepted) {
        if (!accepted) {
            weekRefusal = LocalizedMessage.of("hint.week.unavailable");
            showInfo(PlanningMode.WORK_SCHEDULE, weekRefusal);
            // The next choice, or a change that leaves nothing pending, replaces it.
            pendingHintShown = true;
        } else if (statusMessage != null && statusMessage == weekRefusal) {
            // Also when the week accepted is the one already selected, which reports no selection.
            showPendingHint();
        }
        return accepted;
    }

    /** The user selected another week in either calendar, which one of the checks above has just accepted. */
    private void onWeekSelected(LocalDate weekStart) {
        if (mode == PlanningMode.WORK_SCHEDULE && selectedScheduleType().isHybrid()) {
            selectedWeekStart = weekStart;
            editedTypes.add(selectedScheduleType());
        }
        // The other calendar follows.
        showSelectedWeek();
        updateLabels();
        showPendingHint();
    }

    /** A pending control was changed: by the user, or by a restore or reset (no hint then). */
    private void onPendingControlChanged() {
        updateLabels();
        if (!settingControls && isShowingScheduleControls()) {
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

    /**
     * Shows the fields of the selected schedule type and hides those of the others. A type without
     * a reference week shows no week and lets none be selected; the selection is kept meanwhile.
     */
    private void showScheduleTypeControls() {
        ScheduleType chosen = selectedScheduleType();
        boolean weekly = chosen == ScheduleType.WEEKLY;
        remoteWeeksField.setVisible(weekly);
        onSiteWeeksField.setVisible(weekly);
        onSiteDayField.setVisible(chosen == ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
        weekField.setVisible(chosen.isHybrid());
        showSelectedWeek();
        String type = weekly ? "weekly" : "singleDay";
        selectedWeekCaption.setText(messages.text("settings.selectedWeek." + type));
        String selectedWeekTooltip = messages.text("settings.selectedWeek.tooltip." + type);
        selectedWeekField.setToolTipText(selectedWeekTooltip);
        selectedWeekLabel.setToolTipText(selectedWeekTooltip);
        selectedWeekField.getAccessibleContext().setAccessibleName(
                messages.text("settings.selectedWeek.accessibleName." + type));
        scheduleTypeComboBox.setToolTipText(messages.text(
                "settings.scheduleType.tooltip." + (chosen.isHybrid() ? type : "notHybrid")));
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
     * view shows its year when it is the visible view. Whatever asks for it, a month that is over is
     * not shown: the cursor goes to the current one.
     */
    private void showMonth(CalendarMonth month) {
        visibleMonth = new CalendarMonth(horizon.clamp(month.getYearMonth()));
        calendarPanel.showMonth(visibleMonth, horizon.asOf());
        if (view == CalendarView.ANNUAL) {
            showAnnualYear();
        }
        showStatistics();
        updateNavigationLabels();
    }

    private CalendarMonth currentMonth() {
        return new CalendarMonth(horizon.firstMonth());
    }

    /**
     * Previous or next: a month in the monthly view, a year (same month) in the annual view. Nothing
     * happens at the first or last period.
     */
    private void navigate(int step) {
        refreshDate();
        periodFrom(step).ifPresent(month -> showMonth(new CalendarMonth(month)));
    }

    /** The month the cursor goes to with a step of the shown view, or empty beyond the first or last period. */
    private Optional<YearMonth> periodFrom(int step) {
        YearMonth cursor = visibleMonth.getYearMonth();
        return view == CalendarView.MONTHLY ? horizon.monthFrom(cursor, step) : horizon.yearFrom(cursor, step);
    }

    /** The wheel over a calendar does the same as the arrows, if that calendar is the one shown. */
    private void navigateFrom(CalendarView source, int step) {
        if (source == view) {
            navigate(step);
        }
    }

    /** Today: the current month, or in the annual view the current year with that month in sight. */
    private void goToToday() {
        refreshDate();
        showMonth(currentMonth());
        if (view == CalendarView.ANNUAL) {
            annualPanel.scrollToMonth(visibleMonth.getYearMonth().getMonth());
        }
    }

    /** Opens a month chosen in the annual view in the monthly view; nothing is selected or applied. */
    private void openMonth(YearMonth yearMonth) {
        refreshDate();
        if (!horizon.includes(yearMonth)) {
            return;
        }
        showView(CalendarView.MONTHLY);
        showMonth(new CalendarMonth(yearMonth));
        // The month heading that had the focus is hidden now; the weeks of the month take it.
        calendarPanel.getGrid().requestFocusInWindow();
    }

    /** The view chosen with the view selector; the annual view shows the month of the cursor. */
    private void chooseView(CalendarView chosen) {
        refreshDate();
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
        updateSelectedWeekLegend();
        showStatistics();
        updateNavigationLabels();
        showScheduleTypeControls();
        updateLabels();
        // A guidance message, or none, follows the view; any other message is kept.
        if (isShowingScheduleControls() && (pendingHintShown || statusMessage == null)) {
            showPendingHint();
        }
    }

    private void showAnnualYear() {
        annualPanel.setPlan(planner.getState().calendarPlan(mode));
        annualPanel.showYear(Year.of(visibleMonth.getYearMonth().getYear()), horizon.asOf(), activeSchedule);
    }

    /** Title, tooltips and accessible names of the toolbar, for the visible view. */
    private void updateNavigationLabels() {
        boolean monthly = view == CalendarView.MONTHLY;
        monthLabel.setText(monthly ? messages.monthTitle(visibleMonth.getYearMonth())
                : messages.year(visibleMonth.getYearMonth().getYear()));
        String previous = messages.text(monthly ? "navigation.previousMonth" : "navigation.previousYear");
        String next = messages.text(monthly ? "navigation.nextMonth" : "navigation.nextYear");
        exportableListener.run();
        previousMonthButton.getAccessibleContext().setAccessibleName(previous);
        nextMonthButton.setToolTipText(next);
        nextMonthButton.getAccessibleContext().setAccessibleName(next);
        previousMonthButton.setEnabled(periodFrom(-1).isPresent());
        nextMonthButton.setEnabled(periodFrom(1).isPresent());
        String limit = previousMonthButton.isEnabled() ? null
                : messages.text(monthly ? "navigation.firstMonth" : "navigation.firstYear");
        previousMonthButton.setToolTipText(limit == null ? previous : limit);
        previousMonthButton.getAccessibleContext().setAccessibleDescription(limit);
        String today = messages.text(monthly ? "navigation.today.month" : "navigation.today.year");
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
    private Integer readWeeks(JSpinner spinner, String fieldKey) {
        String text = textField(spinner).getText().strip();
        if (WHOLE_NUMBER.matcher(text).matches()) {
            int weeks = Integer.parseInt(text);
            if (weeks >= WorkSchedule.MIN_WEEKS && weeks <= WorkSchedule.MAX_WEEKS) {
                spinner.setValue(weeks);
                return weeks;
            }
        }
        showError(LocalizedMessage.of("status.invalidWeeks", LocalizedMessage.of(fieldKey), WorkSchedule.MIN_WEEKS,
                WorkSchedule.MAX_WEEKS));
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
            selectedWeekLabel.setText(messages.text("settings.selectedWeek.none"));
            selectedWeekLabel.setForeground(CalendarStyle.color(CalendarStyle.SECONDARY_TEXT));
        } else {
            selectedWeekLabel.setText(messages.weekRange(selectedWeekStart));
            selectedWeekLabel.setForeground(UIManager.getColor("Label.foreground"));
        }

        if (activeSchedule == null) {
            activeCycleLabel.setText(messages.text("cycle.none"));
            activeCycleLabel.setIcon(new IndicatorIcon(CalendarStyle.color(CalendarStyle.NO_CYCLE_INDICATOR)));
        } else {
            activeCycleLabel.setText(messages.format("cycle.active", summarize(activeSchedule, messages)));
            activeCycleLabel.setIcon(new IndicatorIcon(CalendarStyle.color(CalendarStyle.ACTIVE_CYCLE_INDICATOR)));
        }
        // The short summary is completed by a full sentence, with the first on-site week, for
        // the tooltip and screen readers.
        String activeCycleDescription = activeCycleDescription();
        activeCycleLabel.setToolTipText(activeCycleDescription);
        activeCycleLabel.getAccessibleContext().setAccessibleDescription(activeCycleDescription);

        String missing = missingGenerateInputTooltip();
        generateButton.setEnabled(missing == null && !busy);
        generateButton.setToolTipText(missing != null ? missing : switch (selectedScheduleType()) {
            case WEEKLY -> messages.text("settings.generate.tooltip.weekly");
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> messages.text("settings.generate.tooltip.singleDay");
            case FULLY_ON_SITE, FULLY_REMOTE -> messages.format("settings.generate.tooltip.notHybrid",
                    scheduleTypeLabel(selectedScheduleType(), messages));
        });
        resetButton.setEnabled(!busy);
    }

    /** Why Generate cannot apply the pending settings yet, or null when nothing is missing. */
    private String missingGenerateInputTooltip() {
        Optional<ReferenceProblem> problem = pendingReferenceProblem();
        String key = problem.isPresent() ? "schedule.problem." + problem.get().name() : switch (selectedScheduleType()) {
            case WEEKLY -> selectedWeekStart != null ? null : "settings.generate.tooltip.weekly.noWeek";
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> selectedWeekStart == null
                    ? "settings.generate.tooltip.singleDay.noWeek"
                    : selectedOnSiteDay() == null ? "settings.generate.tooltip.singleDay.noDay" : null;
            case FULLY_ON_SITE, FULLY_REMOTE -> null;
        };
        if (key == null) {
            return null;
        }
        // In the planner the calendar chooses vacation dates: the cycle is set up in the work schedule.
        return messages.text(mode == PlanningMode.VACATION_PLANNER ? "settings.generate.tooltip.inWorkSchedule" : key);
    }

    private String activeCycleDescription() {
        return activeSchedule == null ? messages.text("cycle.description.none")
                : messages.format(activeSchedule.isHybrid() ? "cycle.description" : "cycle.description.notHybrid",
                        describe(activeSchedule, messages));
    }

    /**
     * Tells what Generate would apply, or what it still needs, while the pending settings differ
     * from the active schedule. A hint shown before is cleared once they match it again.
     */
    private void showPendingHint() {
        LocalizedMessage hint = pendingHint();
        if (hint != null) {
            showInfo(mode, hint);
            pendingHintShown = true;
        } else if (pendingHintShown) {
            clearStatus();
        }
    }

    private LocalizedMessage pendingHint() {
        if (!selectedScheduleType().isHybrid()) {
            return pendingDiffersFromActive()
                    ? LocalizedMessage.of("hint.notHybrid.pending", scheduleTypeName(selectedScheduleType())) : null;
        }
        if (selectedScheduleType() == ScheduleType.WEEKLY) {
            if (selectedWeekStart == null) {
                // The monthly view starts without a message; in the annual one it is less obvious
                // that a date selects its week.
                return view == CalendarView.ANNUAL ? LocalizedMessage.of("hint.weekly.noWeek") : null;
            }
            return pendingReferenceProblem().map(MainPanel::referenceProblem)
                    .orElse(pendingDiffersFromActive() ? LocalizedMessage.of("hint.weekly.pending") : null);
        }
        Optional<ReferenceProblem> problem = pendingReferenceProblem();
        if (problem.isPresent()) {
            return referenceProblem(problem.get());
        }
        DayOfWeek onSiteDay = selectedOnSiteDay();
        if (selectedWeekStart == null) {
            return LocalizedMessage.of(onSiteDay == null ? "hint.singleDay.noDayNoWeek" : "hint.singleDay.noWeek");
        }
        if (onSiteDay == null) {
            return LocalizedMessage.of("hint.singleDay.noDay");
        }
        if (!pendingDiffersFromActive()) {
            return null;
        }
        WorkSchedule pending = WorkSchedule.singleDayEveryFourWeeks(selectedWeekStart, onSiteDay);
        return LocalizedMessage.of("hint.singleDay.pending",
                LocalizedValue.mediumDateInSentence(pending.getReferenceOnSiteDate()));
    }

    /** True unless the visible pending settings are exactly those of the active schedule. */
    private boolean pendingDiffersFromActive() {
        return !isPending(activeSchedule);
    }

    /** Whether the visible pending settings are exactly those of a schedule, or false for none. */
    private boolean isPending(WorkSchedule schedule) {
        if (schedule == null || schedule.getType() != selectedScheduleType()
                || schedule.isHybrid() && !schedule.getReferenceWeekStart().equals(selectedWeekStart)) {
            return false;
        }
        return switch (schedule.getType()) {
            case WEEKLY -> Objects.equals(remoteWeeksSpinner.getValue(), schedule.getRemoteWeeks())
                    && Objects.equals(onSiteWeeksSpinner.getValue(), schedule.getOnSiteWeeks());
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> selectedOnSiteDay() == schedule.getOnSiteDay();
            case FULLY_ON_SITE, FULLY_REMOTE -> true;
        };
    }

    /** Shows information about neither mode, which stays when the mode changes. */
    private void showInfo(Localizable message) {
        showInfo(null, message);
    }

    /** Shows information about what a mode shows, which goes when the mode is left. */
    private void showInfo(PlanningMode about, Localizable message) {
        showStatus(message, StatusSeverity.INFO);
        statusMode = about;
    }

    private void showError(Localizable message) {
        showStatus(message, StatusSeverity.ERROR);
    }

    /** Empties the status line; it keeps its height, so the layout does not move. */
    private void clearStatus() {
        showStatus(null, StatusSeverity.INFO);
    }

    private void showStatus(Localizable message, StatusSeverity severity) {
        pendingHintShown = false;
        statusMode = null;
        statusWithoutCycle = null;
        statusMessage = message;
        statusSeverity = severity;
        renderStatus();
    }

    /**
     * Removes what the status line says about the mode that is left, which the other mode would
     * show as if it were about itself. Errors, and messages about neither mode, stay.
     */
    private void leaveStatusOf(PlanningMode left) {
        if (left == PlanningMode.WORK_SCHEDULE && statusWithoutCycle != null) {
            showError(statusWithoutCycle);
        } else if (statusMode == left) {
            clearStatus();
        }
    }

    /** Shows the status message in the current language. */
    private void renderStatus() {
        applyStatusColor();
        statusArea.setText(statusMessage == null ? " " : messages.render(statusMessage));
        statusArea.revalidate();
    }

    private void applyStatusColor() {
        statusArea.setForeground(CalendarStyle.color(
                statusSeverity == StatusSeverity.ERROR ? CalendarStyle.STATUS_ERROR_TEXT : CalendarStyle.STATUS_INFO_TEXT));
    }

    /** Full English sentence about a schedule, for tooltips and screen readers. */
    static String describe(WorkSchedule schedule) {
        return describe(schedule, Messages.english());
    }

    /** Full sentence about a schedule, for tooltips and screen readers. */
    static String describe(WorkSchedule schedule, Messages messages) {
        return switch (schedule.getType()) {
            case WEEKLY -> messages.format("cycle.weekly", messages.plural("cycle.remoteWeeks", schedule.getRemoteWeeks()),
                    messages.plural("cycle.onSiteWeeks", schedule.getOnSiteWeeks()),
                    messages.weekRange(schedule.getReferenceWeekStart()));
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> messages.format("cycle.singleDay", messages.dayName(schedule.getOnSiteDay()),
                    messages.mediumDateInSentence(schedule.getReferenceOnSiteDate()),
                    messages.weekRange(schedule.getReferenceWeekStart()));
            case FULLY_ON_SITE -> messages.text("cycle.fullyOnSite");
            case FULLY_REMOTE -> messages.text("cycle.fullyRemote");
        };
    }

    /** Short English summary for the active cycle label, such as {@code 3 remote + 1 on-site}. */
    static String summarize(WorkSchedule schedule) {
        return summarize(schedule, Messages.english());
    }

    /** Short summary for the active cycle label, such as {@code 3 remote + 1 on-site}. */
    static String summarize(WorkSchedule schedule, Messages messages) {
        return switch (schedule.getType()) {
            case WEEKLY -> messages.format("cycle.summary.weekly",
                    messages.plural("cycle.summary.remote", schedule.getRemoteWeeks()),
                    messages.plural("cycle.summary.onSite", schedule.getOnSiteWeeks()));
            case SINGLE_DAY_EVERY_FOUR_WEEKS -> messages.format("cycle.summary.singleDay",
                    messages.dayName(schedule.getOnSiteDay()), WorkSchedule.SINGLE_DAY_RECURRENCE_WEEKS);
            case FULLY_ON_SITE, FULLY_REMOTE -> scheduleTypeLabel(schedule.getType(), messages);
        };
    }

    /** The name of a schedule type within a status message, which can be shown in another language later. */
    private static LocalizedMessage scheduleTypeName(ScheduleType type) {
        return LocalizedMessage.of("scheduleType." + type.name());
    }

    /** The name of a schedule type in the selector; "4 weeks" rather than "four weeks" keeps the settings on one row. */
    static String scheduleTypeLabel(ScheduleType type, Messages messages) {
        return messages.text("scheduleType." + type.name());
    }

    // ---- Construction: cycle settings ------------------------------------------------------

    /**
     * Builds the cycle settings section: the pending controls on the left, the active cycle with
     * Reset and Generate on the right, and the status line below. When the window is too narrow for
     * one row, the reference week moves to a second one, next to the actions; see
     * {@link ActionRowLayout}.
     *
     * <p>A separate title row would leave the calendar too little height at the minimum window
     * size, so the active cycle sits where the captions are, above the actions it results from.
     */
    private JPanel createConfigurationPanel() {
        // The texts and mnemonics of the captions are set by applyTexts, in the current language.
        scheduleTypeCaption = fieldCaption();
        scheduleTypeCaption.setLabelFor(scheduleTypeComboBox);
        scheduleTypeComboBox.setSelectedItem(ScheduleType.WEEKLY);

        onSiteDayCaption = fieldCaption();
        onSiteDayCaption.setLabelFor(onSiteDayComboBox);
        // No day is assumed: the user chooses one.
        onSiteDayComboBox.setSelectedIndex(-1);

        remoteWeeksCaption = fieldCaption();
        remoteWeeksCaption.setLabelFor(remoteWeeksSpinner);

        onSiteWeeksCaption = fieldCaption();
        onSiteWeeksCaption.setLabelFor(onSiteWeeksSpinner);

        JComponent selectedWeekFieldFrame = createSelectedWeekField();
        selectedWeekCaption = fieldCaption();
        selectedWeekCaption.setLabelFor(selectedWeekLabel);

        remoteWeeksField = labeledField(remoteWeeksCaption, remoteWeeksSpinner);
        onSiteWeeksField = labeledField(onSiteWeeksCaption, onSiteWeeksSpinner);
        onSiteDayField = labeledField(onSiteDayCaption, onSiteDayComboBox);
        scheduleTypeField = labeledField(scheduleTypeCaption, scheduleTypeComboBox);
        weekField = labeledField(selectedWeekCaption, selectedWeekFieldFrame);
        // Each field brings the space after it.
        settingsRows = new ActionRowLayout(0, CalendarStyle.scale(FIELD_ROW_GAP));
        JPanel controlsPanel = new JPanel(settingsRows);
        controlsPanel.setOpaque(false);
        controlsPanel.add(scheduleTypeField);
        controlsPanel.add(remoteWeeksField);
        controlsPanel.add(onSiteWeeksField, ActionRowLayout.WITH_PREVIOUS);
        controlsPanel.add(onSiteDayField);
        controlsPanel.add(weekField);
        controlsPanel.add(createActionButtons(), ActionRowLayout.ACTIONS);

        JPanel section = createSection(CalendarStyle.STYLE_SECTION);
        section.setLayout(new StackLayout(CalendarStyle.scale(4)));
        section.add(controlsPanel);
        section.add(statusArea);
        showScheduleTypeControls();
        return section;
    }

    /**
     * Builds the section beside the calendar of the planner that holds the schedule type, the
     * active schedule, Reset and Generate while the active schedule is not hybrid; see
     * {@link #placeScheduleControls()}. Above the summary it takes no height from the calendar,
     * which has none to spare at the minimum window size.
     */
    private JPanel createPlannerScheduleSection() {
        plannerTypeField.setOpaque(false);
        plannerActions.setOpaque(false);
        JPanel section = createSection(CalendarStyle.STYLE_SECTION);
        section.setLayout(new StackLayout(CalendarStyle.scale(CAPTION_GAP)));
        section.add(plannerTypeField);
        section.add(plannerActions);
        JPanel frame = new JPanel(new StackLayout(0));
        // Lines up with the summary below.
        frame.setBorder(CalendarStyle.padding(0, 4, CAPTION_GAP, OUTER_PADDING));
        frame.add(section);
        frame.setVisible(false);
        return frame;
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

        return framedReadOnlyField(selectedWeekField);
    }

    /** Gives a read-only field the parent that {@link ReadOnlyFieldSizer} leaves room in. */
    static JPanel framedReadOnlyField(JPanel field) {
        JPanel frame = new JPanel(new BorderLayout());
        frame.setOpaque(false);
        frame.add(field, BorderLayout.CENTER);
        return frame;
    }

    /** Sizes a framed read-only field from the theme fonts and controls, for the widest of its texts. */
    @FunctionalInterface
    interface ReadOnlyFieldSizer {

        void size(JPanel field, JLabel label, String... texts);
    }

    private void sizeReadOnlyField(JPanel field, JLabel label, String... texts) {
        FontMetrics metrics = label.getFontMetrics(label.getFont());
        int valueWidth = 0;
        for (String text : texts) {
            valueWidth = Math.max(valueWidth, metrics.stringWidth(text));
        }
        int width = valueWidth + field.getInsets().left + field.getInsets().right + CalendarStyle.scale(8);
        // FlatLaf reserves room for the focus ring around spinners and buttons. The field has no
        // focus ring, so it leaves the same room empty around itself to line up with them, and it
        // is as tall as the spinners.
        int focusWidth = UIScale.scale(UIManager.getInt("Component.focusWidth"));
        int height = remoteWeeksSpinner.getPreferredSize().height - 2 * focusWidth;
        field.setPreferredSize(new Dimension(width, height));
        ((JComponent) field.getParent()).setBorder(
                BorderFactory.createEmptyBorder(focusWidth, focusWidth, focusWidth, focusWidth));
    }

    /**
     * Sizes the components whose size is measured from the theme fonts and controls rather than
     * computed by their layout: the selected week field, the month title and the room of the actions.
     */
    private void updateMeasuredSizes() {
        // Measure a year of ranges, including one across two years, to find the widest, so the
        // field does not change width when another week is selected.
        List<String> weekTexts = new ArrayList<>();
        weekTexts.add(messages.text("settings.selectedWeek.none"));
        for (LocalDate weekStart = MEASURED_WEEK; weekStart.getYear() < 2027; weekStart = weekStart.plusWeeks(1)) {
            weekTexts.add(messages.weekRange(weekStart));
        }
        sizeReadOnlyField(selectedWeekField, selectedWeekLabel, weekTexts.toArray(String[]::new));
        planner.updateMeasuredSizes(this::sizeReadOnlyField);

        // As wide as the longest month name, so the arrows do not move between months.
        FontMetrics monthMetrics = monthLabel.getFontMetrics(monthLabel.getFont());
        int monthWidth = 0;
        for (Month month : Month.values()) {
            monthWidth = Math.max(monthWidth,
                    monthMetrics.stringWidth(messages.monthTitle(YearMonth.of(2026, month))));
        }
        monthLabel.setPreferredSize(new Dimension(monthWidth + CalendarStyle.scale(24), monthMetrics.getHeight()));

        settingsRows.setReservedActionsWidth(widestActiveCycle());
    }

    /**
     * The width of the widest summary of an active schedule, so that applying another one does not
     * move the settings to other rows.
     */
    private int widestActiveCycle() {
        List<WorkSchedule> schedules = new ArrayList<>(List.of(WorkSchedule.fullyOnSite(), WorkSchedule.fullyRemote(),
                new WorkSchedule(MEASURED_WEEK, WorkSchedule.MAX_WEEKS, WorkSchedule.MAX_WEEKS)));
        for (DayOfWeek day : WORKING_DAYS) {
            schedules.add(WorkSchedule.singleDayEveryFourWeeks(MEASURED_WEEK, day));
        }
        FontMetrics metrics = activeCycleLabel.getFontMetrics(activeCycleLabel.getFont());
        int width = metrics.stringWidth(messages.text("cycle.none"));
        for (WorkSchedule schedule : schedules) {
            width = Math.max(width, metrics.stringWidth(messages.format("cycle.active", summarize(schedule, messages))));
        }
        return width + UIScale.scale(activeCycleLabel.getIconTextGap())
                + new IndicatorIcon(CalendarStyle.color(CalendarStyle.NO_CYCLE_INDICATOR)).getIconWidth();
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

        // The primary style comes from the theme; FlatLaf keeps its own disabled look.
        generateButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_PRIMARY_BUTTON);
        resetButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);

        actionButtons = buttonRow(resetButton, generateButton);

        // Laid out like a field: the active cycle takes the place of a caption.
        actionsColumn = new JPanel(new StackLayout(CalendarStyle.scale(CAPTION_GAP)));
        actionsColumn.setOpaque(false);
        actionsColumn.add(activeCycleLabel);
        actionsColumn.add(actionButtons);
        return actionsColumn;
    }

    // ---- Construction: month toolbar -------------------------------------------------------

    /**
     * Builds the navigation toolbar: the planning mode selector on the left, the month (or the year,
     * in the annual view) between its arrows in the center, and the view selector and Today on the
     * right. In a narrow window whole groups move to other rows; see {@link ToolbarLayout}. The tooltips and accessible names of the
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

        JPanel toolbar = createSection(CalendarStyle.STYLE_TOOLBAR_SECTION);
        toolbar.setLayout(new ToolbarLayout(CalendarStyle.scale(TOOLBAR_GAP), CalendarStyle.scale(CAPTION_GAP)));
        toolbar.add(createModeSelector());
        toolbar.add(monthSwitcher);
        toolbar.add(createViewSelector());
        toolbar.add(todayButton);
        return toolbar;
    }

    /**
     * Monthly / Annual: two mutually exclusive toggle buttons, reached with Tab and pressed with
     * Space or their mnemonic (Alt+M, Alt+N, in both languages).
     */
    private JComponent createViewSelector() {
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
        viewSelector = selector;
        return selector;
    }

    /** Work Schedule / Vacation Planner: like the view selector, and independent of it. */
    private JComponent createModeSelector() {
        ButtonGroup group = new ButtonGroup();
        JPanel selector = new JPanel();
        selector.setOpaque(false);
        selector.setLayout(new BoxLayout(selector, BoxLayout.X_AXIS));
        for (PlanningMode chosen : PlanningMode.values()) {
            JToggleButton button = modeButton(chosen);
            button.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_VIEW_TOGGLE);
            button.addActionListener(event -> showMode(chosen));
            group.add(button);
            if (selector.getComponentCount() > 0) {
                selector.add(Box.createHorizontalStrut(CalendarStyle.scale(4)));
            }
            selector.add(button);
        }
        scheduleModeButton.setSelected(true);
        modeSelector = selector;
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
        JPanel legendRow = new JPanel(new LegendLayout(CalendarStyle.scale(LEGEND_ENTRY_GAP),
                CalendarStyle.scale(LEGEND_ROW_GAP), entry -> LegendItem.PLAN.stream().map(legendEntries::get)
                        .anyMatch(planEntry -> planEntry == entry)));
        for (LegendItem item : LegendItem.values()) {
            JLabel entry = legendEntry(item.swatch());
            legendEntries.put(item, entry);
            legendRow.add(entry);
        }

        JPanel footerPanel = new JPanel(new StackLayout(0));
        footerPanel.setBorder(CalendarStyle.padding(2, OUTER_PADDING + 2, 8, OUTER_PADDING));
        footerPanel.add(legendRow);
        return footerPanel;
    }

    // ---- Construction: shared helpers ------------------------------------------------------

    /** Buttons at the end of a row, or of the rows they need where they do not fit on one. */
    static JPanel buttonRow(JButton... buttons) {
        // FlowLayout puts its gaps around the components too; the negative insets cancel those.
        JPanel row = new JPanel(new WrapLayout(FlowLayout.TRAILING, CalendarStyle.scale(BUTTON_GAP),
                CalendarStyle.scale(FIELD_ROW_GAP)));
        row.setOpaque(false);
        row.setBorder(CalendarStyle.padding(-FIELD_ROW_GAP, -BUTTON_GAP, -FIELD_ROW_GAP, -BUTTON_GAP));
        for (JButton button : buttons) {
            row.add(button);
        }
        return row;
    }

    private static JSpinner createWeeksSpinner(int initialValue) {
        return createNumberSpinner(initialValue, WorkSchedule.MIN_WEEKS, WorkSchedule.MAX_WEEKS);
    }

    private static JSpinner createNumberSpinner(int initialValue, int minimum, int maximum) {
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(initialValue, minimum, maximum, 1)) {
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

    private static JLabel fieldCaption() {
        JLabel caption = new JLabel();
        caption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_FIELD_CAPTION);
        return caption;
    }

    /** A caption above its control, with room on the right for the next field. */
    static JPanel labeledField(JLabel caption, JComponent control) {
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
        return area;
    }

    private static JLabel legendEntry(Icon swatch) {
        JLabel entry = new JLabel("", swatch, SwingConstants.LEADING);
        entry.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_LEGEND);
        entry.setIconTextGap(8);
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

    /** True if the selected week field is shown, which no type without a reference week does. */
    boolean isShowingSelectedWeek() {
        return weekField.isVisible();
    }

    /** True if the schedule type, Reset and Generate are beside the calendar of the planner. */
    boolean isShowingScheduleControlsInPlanner() {
        return plannerScheduleSection.isVisible() && plannerScheduleSection.isAncestorOf(scheduleTypeComboBox)
                && plannerScheduleSection.isAncestorOf(resetButton) && plannerScheduleSection.isAncestorOf(generateButton);
    }

    /** The hybrid cycle to go back to while the active schedule is not hybrid, or null. */
    WorkSchedule getLastHybrid() {
        return lastHybrid;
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

    PlanningMode getMode() {
        return mode;
    }

    JToggleButton getModeButton(PlanningMode of) {
        return modeButton(of);
    }

    VacationPlanner getPlanner() {
        return planner;
    }

    WorkScheduleStatisticsPanel getStatisticsPanel() {
        return statisticsPanel;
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

    /** True while a language save is queued or running. */
    boolean isLanguageSavePending() {
        return languageSavesCompleted != languageSavesRequested;
    }

    /** Language the file is expected to hold, or null if unknown. */
    ApplicationLanguage getExpectedSavedLanguage() {
        return expectedSavedLanguage;
    }

    /** The message of the status line, or null when it is empty. */
    Localizable getStatusMessage() {
        return statusMessage;
    }

    String getMonthText() {
        return monthLabel.getText();
    }

    /** Text of the selected week field: a week range or, in English, {@value #NO_SELECTED_WEEK_TEXT}. */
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

    JLabel getMonthTitleLabel() {
        return monthLabel;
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
     * A non-editable choice among fixed values, shown by labels in the current language and as
     * tall as the other controls. With no selection it shows its placeholder, if any, and is wide
     * enough for it. The labels are read when they are painted; {@link #refreshTexts()} measures
     * them again after a language change, without changing the selection or firing an action.
     */
    private static final class ChoiceComboBox<T> extends JComboBox<T> {

        private final transient Function<T, String> labeler;
        private final transient Supplier<String> placeholder;

        ChoiceComboBox(T[] values, Function<T, String> labeler, Supplier<String> placeholder) {
            super(values);
            this.labeler = labeler;
            this.placeholder = placeholder;
            installRenderer();
        }

        /** Takes the labels of the current language: a new renderer makes the combo box measure them again. */
        void refreshTexts() {
            installRenderer();
            revalidate();
            repaint();
        }

        private void installRenderer() {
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
                return placeholder == null ? " " : placeholder.get();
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
                    size.width += Math.max(0, metrics.stringWidth(placeholder.get()) - widestItem);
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
        REMOTE("mode.REMOTE"),
        ON_SITE("mode.ON_SITE"),
        NON_WORKING_DAYS("legend.nonWorkingDays"),
        TODAY("legend.today"),
        SELECTED_WEEK("legend.selectedWeek"),
        VACATION_DAY("legend.vacationDay"),
        DAY_OFF("legend.dayOff"),
        HOLIDAY("legend.holiday"),
        COMPANY_DAY("legend.companyDay");

        /** The marks of holidays and vacations, apart from what the cycle and the calendar show. */
        private static final Set<LegendItem> PLAN = EnumSet.of(VACATION_DAY, DAY_OFF, HOLIDAY, COMPANY_DAY);

        /** The message key of its text. */
        private final String key;

        LegendItem(String key) {
            this.key = key;
        }

        /** A sample of the calendar style, in the colors of the installed theme. */
        Icon swatch() {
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
                case VACATION_DAY -> new PlanMarks.StripIcon(CalendarOverlay.VacationDay.CHARGED);
                case DAY_OFF -> new PlanMarks.StripIcon(CalendarOverlay.VacationDay.DAY_OFF);
                case HOLIDAY -> new PlanMarks.HolidayIcon(14);
                case COMPANY_DAY -> new PlanMarks.CompanyDayIcon(14);
            };
        }
    }
}
