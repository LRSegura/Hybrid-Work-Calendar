package com.github.lrsegura.hybridworkcalendar.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;

/**
 * Answers the export dialogs without windows, in the order the test scripts them, and records
 * what they were asked. A save dialog with no scripted answer is cancelled, and so is a
 * confirmation.
 */
final class ScriptedExportDialogs implements PdfExportAction.Dialogs {

    /** Scripted save dialog answers; a null element cancels the dialog. */
    private final Queue<Path> destinations = new LinkedList<>();
    private final Queue<Boolean> replaceAnswers = new LinkedList<>();
    private final List<Path> suggestions = new ArrayList<>();
    private final List<Path> confirmations = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();
    /** Runs while the save dialog is open, to simulate what the user does meanwhile. */
    private Runnable whileChoosing = () -> {
    };

    ScriptedExportDialogs choose(Path destination) {
        destinations.add(destination);
        return this;
    }

    ScriptedExportDialogs cancel() {
        destinations.add(null);
        return this;
    }

    ScriptedExportDialogs answerReplace(boolean replace) {
        replaceAnswers.add(replace);
        return this;
    }

    ScriptedExportDialogs whileChoosing(Runnable action) {
        whileChoosing = action;
        return this;
    }

    @Override
    public Path chooseDestination(Path suggested) {
        suggestions.add(suggested);
        whileChoosing.run();
        return destinations.poll();
    }

    @Override
    public boolean confirmReplace(Path file) {
        confirmations.add(file);
        Boolean answer = replaceAnswers.poll();
        return answer != null && answer;
    }

    @Override
    public void showProblem(String message) {
        problems.add(message);
    }

    /** The file each save dialog suggested, in order. */
    List<Path> suggestions() {
        return suggestions;
    }

    /** The files the user was asked to replace. */
    List<Path> confirmations() {
        return confirmations;
    }

    List<String> problems() {
        return problems;
    }
}
