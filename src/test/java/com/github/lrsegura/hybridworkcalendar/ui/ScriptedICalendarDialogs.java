package com.github.lrsegura.hybridworkcalendar.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.function.UnaryOperator;

/**
 * Answers the iCalendar export dialogs without windows, in the order the test scripts them, and
 * records what they were asked. An options dialog without a scripted answer is cancelled; the file
 * dialogs are those of {@link ScriptedExportDialogs}.
 */
final class ScriptedICalendarDialogs implements ICalendarExportAction.Dialogs {

    /** What the user does in one options dialog, from the options it shows; null cancels it. */
    private final Queue<UnaryOperator<ICalendarExportAction.Options>> optionAnswers = new LinkedList<>();
    private final List<Shown> shownOptions = new ArrayList<>();
    private final List<String> information = new ArrayList<>();
    private final ScriptedExportDialogs files = new ScriptedExportDialogs();
    /** Runs while the options dialog is open, to simulate what the user does meanwhile. */
    private Runnable whileChoosingOptions = () -> {
    };

    /** An options dialog as it was shown. */
    record Shown(ICalendarExportAction.Snapshot snapshot, ICalendarExportAction.Options initial) {
    }

    /** Confirms the options as they are shown. */
    ScriptedICalendarDialogs confirmOptions() {
        optionAnswers.add(UnaryOperator.identity());
        return this;
    }

    /** Confirms these options, whatever is shown. */
    ScriptedICalendarDialogs chooseOptions(ICalendarExportAction.Options options) {
        optionAnswers.add(shown -> options);
        return this;
    }

    ScriptedICalendarDialogs cancelOptions() {
        optionAnswers.add(shown -> null);
        return this;
    }

    ScriptedICalendarDialogs whileChoosingOptions(Runnable action) {
        whileChoosingOptions = action;
        return this;
    }

    /** The save dialog, confirmation and problem messages. */
    ScriptedExportDialogs files() {
        return files;
    }

    @Override
    public ICalendarExportAction.Options chooseOptions(ICalendarExportAction.Snapshot snapshot,
            ICalendarExportAction.Options initial) {
        shownOptions.add(new Shown(snapshot, initial));
        whileChoosingOptions.run();
        UnaryOperator<ICalendarExportAction.Options> answer = optionAnswers.poll();
        return answer == null ? null : answer.apply(initial);
    }

    @Override
    public void showInformation(String message) {
        information.add(message);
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

    List<Shown> shownOptions() {
        return shownOptions;
    }

    List<String> information() {
        return information;
    }
}
