package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.EventCategory;
import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;
import com.github.lrsegura.hybridworkcalendar.export.ExportOrigin;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.WorkdayFilter;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.FileProblems;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedReason;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * File → Export to iCalendar...: saves the workdays of a month or a year of the active schedule as
 * an iCalendar file (RF-15), which other calendar applications can import.
 *
 * <p>The vacation shown and the holidays can be included too (RF-17), with or without an active
 * schedule. They are all there is to export while the active schedule is not hybrid (RF-18).
 *
 * <p>The action is enabled only while the cursor's month or year has any of them from the current
 * date on (RF-25) and no export of either format is under way, the {@link ExportGuard} it shares with the PDF export; it checks both again when it runs.
 * When it starts, it captures a {@link Snapshot} on the Event Dispatch Thread, before its first
 * dialog: the active schedule, the holidays, the vacation, the navigation cursor and the view. The options dialog then offers
 * the cursor's month or year, and which workdays to include; the file holds what was chosen from
 * that snapshot, whatever happens meanwhile (navigation, pending edits, Generate, Reset, a theme
 * change). A choice with no matching workday, or a period an iCalendar file cannot hold, is
 * explained and the options dialog opens again; no file is created for it.
 *
 * <p>The file is created and written on the file executor, the one the configuration uses, and the
 * outcome is reported on the Event Dispatch Thread. Exporting reads and writes no configuration and
 * changes no state of the window.
 */
final class ICalendarExportAction extends AbstractAction {

    /** In English, as the action starts; {@link #applyLanguage} shows it in another language. */
    static final String NAME_TEXT = "Export to iCalendar...";
    static final String DESCRIPTION = "Save a month or year of the active cycle as an iCalendar file";

    private static final Logger LOGGER = System.getLogger(ICalendarExportAction.class.getName());

    private String nothingText;
    private final Supplier<Optional<Snapshot>> snapshots;
    private final Dialogs dialogs;
    private final Exporter exporter;
    private final Executor executor;
    private final ExportGuard guard;
    private final Consumer<ExportCompletion> onSuccess;
    private final Consumer<LocalizedMessage> onFailure;

    /**
     * What an export starts from, captured on the Event Dispatch Thread before its first dialog.
     *
     * @param schedule the active schedule, or null if there is only a vacation or holidays
     * @param cursor   the navigation cursor: the month of the monthly view, whose year the annual
     *                 view shows, whatever part of the year is scrolled into view
     * @param view     the view shown, which chooses the period offered first
     * @param language the language shown, of the dialogs and the file's event summaries
     * @param plan     the holidays and vacation shown, and how
     * @param horizon  the current date, before which nothing is exported
     */
    record Snapshot(WorkSchedule schedule, YearMonth cursor, CalendarView view, ApplicationLanguage language,
            Plan plan, PlanningHorizon horizon) {

        Snapshot {
            Objects.requireNonNull(plan, "Plan must not be null.");
            Objects.requireNonNull(cursor, "Cursor must not be null.");
            Objects.requireNonNull(view, "View must not be null.");
            Objects.requireNonNull(language, "Language must not be null.");
            Objects.requireNonNull(horizon, "Horizon must not be null.");
        }

        /** A snapshot of a schedule only. */
        Snapshot(WorkSchedule schedule, YearMonth cursor, CalendarView view, ApplicationLanguage language,
                PlanningHorizon horizon) {
            this(Objects.requireNonNull(schedule, "Schedule must not be null."), cursor, view, language, Plan.NONE, horizon);
        }

        /** The texts of the export, in its language. */
        Messages messages() {
            return Messages.of(language);
        }

        /** The period of a scope: the cursor's month or its year, with the captured schedule and language. */
        CalendarExportRequest period(ExportScope scope) {
            return CalendarExportRequest.of(scope, cursor, schedule, horizon).withOverlay(plan.overlay(), plan.simulation())
                    .inLanguage(language).startedFrom(plan.origin());
        }

        /** Whether either period offered has an event of a category; the year has every event of its month. */
        boolean isAvailable(EventCategory category) {
            return isAvailable(category, ExportScope.YEAR);
        }

        /** Whether a period has an event of a category, whatever the filter of the workdays. */
        boolean isAvailable(EventCategory category, ExportScope scope) {
            CalendarExportRequest period = period(scope);
            return switch (category) {
                case WORK_SCHEDULE -> period.hasWorkdays();
                case VACATION -> period.hasVacationDays();
                case HOLIDAYS -> period.hasDays(DayCategory.PUBLIC_HOLIDAY);
                case COMPANY_DAYS_OFF -> period.hasDays(DayCategory.COMPANY_DAY_OFF);
            };
        }

        /** Whether either period offered has any event. */
        boolean hasEvents() {
            return Arrays.stream(EventCategory.values()).anyMatch(this::isAvailable);
        }

        /**
         * The options offered first: the period of the view shown, and on-site days only. From the
         * vacation planner, or if that period has no workday, the vacation, the holidays and the
         * company days off instead. What only the other period has is chosen too, for that one.
         */
        Options defaultOptions() {
            ExportScope shown = view == CalendarView.ANNUAL ? ExportScope.YEAR : ExportScope.MONTH;
            Set<EventCategory> categories = EnumSet.noneOf(EventCategory.class);
            if (!plan.planning() && isAvailable(EventCategory.WORK_SCHEDULE)) {
                categories.add(EventCategory.WORK_SCHEDULE);
            }
            if (plan.planning() || !isAvailable(EventCategory.WORK_SCHEDULE, shown)) {
                for (EventCategory category : EnumSet.complementOf(EnumSet.of(EventCategory.WORK_SCHEDULE))) {
                    if (isAvailable(category)) {
                        categories.add(category);
                    }
                }
            }
            if (categories.isEmpty()) {
                categories.add(EventCategory.WORK_SCHEDULE);
            }
            return new Options(shown, WorkdayFilter.ON_SITE_ONLY, categories);
        }
    }

    /**
     * What the vacation planner adds to an export.
     *
     * @param overlay    the holidays and the valid vacation shown
     * @param simulation true if that vacation is not the saved plan
     * @param planning   true if the export starts from the vacation planner
     */
    record Plan(CalendarOverlay overlay, boolean simulation, boolean planning) {

        static final Plan NONE = new Plan(CalendarOverlay.NONE, false, false);

        /** Where the export starts, whatever there is to export (RF-23). */
        ExportOrigin origin() {
            return planning ? ExportOrigin.VACATION_PLANNER : ExportOrigin.WORK_SCHEDULE;
        }

    }

    /**
     * The choices of the options dialog, for one export only; they are not saved.
     *
     * @param scope      the cursor's month or its year
     * @param filter     which workdays to include, with the work schedule
     * @param categories what to include, at least one
     */
    record Options(ExportScope scope, WorkdayFilter filter, Set<EventCategory> categories) {

        /** The workdays only. */
        Options(ExportScope scope, WorkdayFilter filter) {
            this(scope, filter, Set.of(EventCategory.WORK_SCHEDULE));
        }

        Options {
            Objects.requireNonNull(scope, "Scope must not be null.");
            Objects.requireNonNull(filter, "Filter must not be null.");
            categories = Set.copyOf(categories);
            if (categories.isEmpty()) {
                throw new IllegalArgumentException("An export includes at least one category.");
            }
        }
    }

    /** The dialogs of an iCalendar export, on the Event Dispatch Thread. Tests answer them without windows. */
    interface Dialogs extends ExportFileDialogs {

        /**
         * Asks for the period and the workdays to include.
         *
         * @param snapshot what the export started from, for the period labels and file name
         * @param initial  the choices to show selected
         * @return the chosen options, or null if the user cancelled
         */
        Options chooseOptions(Snapshot snapshot, Options initial);

        /** Tells something that is not an error, such as a choice without matching workdays. */
        void showInformation(String message);
    }

    /**
     * Creates the file and writes it; it runs on the file executor. It returns once the file is
     * published, and throws if nothing was published.
     */
    @FunctionalInterface
    interface Exporter {

        ExportFiles.Publication export(ICalendarExportRequest request, Path destination, boolean replaceExisting)
                throws IOException;
    }

    /**
     * Creates the action, disabled until {@link #refreshEnabled()} finds something to export.
     *
     * @param snapshots what to start from now, or empty without anything to export
     * @param executor  runs file operations one at a time, off the Event Dispatch Thread
     * @param guard     the export under way, shared with the other export actions
     * @param onSuccess receives, once and only after the file is published, where it was saved and
     *                  the message that tells it with the number of events; it is shown in the
     *                  language of the window when it arrives. The next export can start already.
     * @param onFailure receives a message that tells why no file was saved
     */
    ICalendarExportAction(Supplier<Optional<Snapshot>> snapshots, Dialogs dialogs, Exporter exporter,
            Executor executor, ExportGuard guard, Consumer<ExportCompletion> onSuccess,
            Consumer<LocalizedMessage> onFailure) {
        super(NAME_TEXT);
        this.snapshots = Objects.requireNonNull(snapshots, "Snapshot source must not be null.");
        this.dialogs = Objects.requireNonNull(dialogs, "Dialogs must not be null.");
        this.exporter = Objects.requireNonNull(exporter, "Exporter must not be null.");
        this.executor = Objects.requireNonNull(executor, "Executor must not be null.");
        this.guard = Objects.requireNonNull(guard, "Export guard must not be null.");
        this.onSuccess = Objects.requireNonNull(onSuccess, "Success handler must not be null.");
        this.onFailure = Objects.requireNonNull(onFailure, "Failure handler must not be null.");
        // The shortcut is the same in every language.
        putValue(ACCELERATOR_KEY, KeyStroke.getKeyStroke(KeyEvent.VK_I, ExportDestinations.menuShortcutModifier()));
        applyLanguage(Messages.english());
        guard.addListener(this::refreshEnabled);
        refreshEnabled();
    }

    /** Shows the name, mnemonic and description of the action in a language. */
    void applyLanguage(Messages messages) {
        putValue(NAME, messages.text("export.ics.action"));
        putValue(MNEMONIC_KEY, (int) messages.mnemonic("export.ics.action.mnemonic"));
        putValue(LONG_DESCRIPTION, messages.text("export.ics.action.description"));
        nothingText = messages.text("export.ics.nothing");
        refreshEnabled();
    }

    /**
     * Enables the action when there is something to export and no export is under way. It is called
     * when the active schedule, the holidays or the vacation shown change and when an export of either format starts or ends.
     */
    void refreshEnabled() {
        boolean available = snapshots.get().isPresent();
        setEnabled(!guard.isBusy() && available);
        // The tooltip of its menu item, only to tell why there is nothing to export.
        putValue(SHORT_DESCRIPTION, available ? null : nothingText);
    }

    /** True while an export of either format is under way. */
    boolean isBusy() {
        return guard.isBusy();
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        start();
    }

    /** Captures the snapshot, asks for the options and the destination, and queues the export. */
    void start() {
        if (guard.isBusy()) {
            return;
        }
        Optional<Snapshot> captured = snapshots.get();
        if (captured.isEmpty()) {
            // A stale menu item or shortcut: nothing to export now.
            refreshEnabled();
            return;
        }
        Snapshot snapshot = captured.get();
        if (!guard.acquire()) {
            return;
        }
        boolean queued = false;
        try {
            dialogs.useLanguage(snapshot.messages());
            ICalendarExportRequest request = chooseRequest(snapshot);
            if (request == null) {
                return;
            }
            ExportDestinations.Destination destination = ExportDestinations.choose(dialogs,
                    Path.of(request.getDefaultFileName()), ExportFiles::withIcsExtension, "export.ics.document",
                    snapshot.messages());
            if (destination != null) {
                queued = queue(request, destination);
            }
        } finally {
            if (!queued) {
                guard.release();
            }
        }
    }

    /**
     * Asks for the options until the user cancels or chooses a period an iCalendar file can hold
     * with at least one matching workday. The choices are kept when the dialog opens again.
     *
     * @return the request, or null if the user cancelled
     */
    private ICalendarExportRequest chooseRequest(Snapshot snapshot) {
        Options options = snapshot.defaultOptions();
        while (true) {
            Options chosen = dialogs.chooseOptions(snapshot, options);
            if (chosen == null) {
                return null;
            }
            options = chosen;
            ICalendarExportRequest request;
            try {
                request = ICalendarExportRequest.of(snapshot.period(chosen.scope()), chosen.filter(),
                        chosen.categories());
            } catch (IllegalArgumentException unsupported) {
                dialogs.showProblem(unsupported instanceof LocalizedReason localized
                        ? snapshot.messages().render(localized.localizedReason()) : unsupported.getMessage());
                continue;
            }
            if (request.getEvents().isEmpty()) {
                // A calendar must hold at least one event: no file for an empty choice.
                dialogs.showInformation(snapshot.messages().format(
                        isWorkOnly(request) ? "export.ics.noMatches" : "export.ics.noEvents",
                        request.getPeriod().getPeriodName()));
                continue;
            }
            return request;
        }
    }

    /** Queues the export; false, after reporting it, if the executor no longer accepts work. */
    private boolean queue(ICalendarExportRequest request, ExportDestinations.Destination destination) {
        SwingWorker<ExportCompletion, Void> worker = new SwingWorker<>() {
            @Override
            protected ExportCompletion doInBackground() throws IOException {
                return ExportCompletion.of(exporter.export(request, destination.file(), destination.replaceExisting()),
                        file -> successMessage(request, file));
            }

            @Override
            protected void done() {
                guard.release();
                ExportCompletion completion;
                try {
                    completion = get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException exception) {
                    onFailure.accept(failureMessage(request, exception.getCause()));
                    return;
                }
                onSuccess.accept(completion);
            }
        };
        try {
            executor.execute(worker);
        } catch (RejectedExecutionException closing) {
            // Only once the window is closing: nothing was written.
            onFailure.accept(LocalizedMessage.of("export.ics.failure", request.getPeriod().getPeriodName(),
                    LocalizedMessage.of("export.closing")));
            return false;
        }
        return true;
    }

    private static LocalizedMessage successMessage(ICalendarExportRequest request, Path file) {
        int count = request.getEvents().size();
        String key = isWorkOnly(request) ? "export.ics.success" : "export.ics.success.events";
        return LocalizedMessage.of(key + (count == 1 ? ".one" : ".many"), count, request.getPeriod().getPeriodName(), file);
    }

    private static boolean isWorkOnly(ICalendarExportRequest request) {
        return request.getCategories().equals(Set.of(EventCategory.WORK_SCHEDULE));
    }

    private static LocalizedMessage failureMessage(ICalendarExportRequest request, Throwable cause) {
        LocalizedMessage reason;
        if (cause instanceof IOException ioException) {
            reason = FileProblems.describe(ioException);
        } else {
            // Not an expected file problem: the details go to the log, not to the window.
            LOGGER.log(Level.ERROR, "The iCalendar file of " + Messages.english().render(request.getPeriod().getPeriodName())
                    + " could not be created.", cause);
            reason = LocalizedMessage.of("export.unexpectedError");
        }
        return LocalizedMessage.of("export.ics.failure", request.getPeriod().getPeriodName(), reason);
    }
}
