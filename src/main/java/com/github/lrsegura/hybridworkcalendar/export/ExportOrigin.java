package com.github.lrsegura.hybridworkcalendar.export;

import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The part of the application an export started from, which gives its file the name suggested
 * (RF-23). It is captured when the export begins, and says nothing about what the file holds: an
 * export of the work schedule may include the saved vacation, and one of the vacation planner may
 * hold holidays only.
 */
public enum ExportOrigin {

    WORK_SCHEDULE,
    VACATION_PLANNER;

    /** The beginning of a suggested file name in a language: {@code work-calendar-}, {@code calendario-laboral-}. */
    String fileNamePrefix(Messages messages) {
        return messages.text("export.fileName." + name());
    }
}
