package com.github.lrsegura.hybridworkcalendar.ui;

/**
 * The calendar shown in the central area of the main window. The choice lasts for the session
 * only: it is never saved, and the application always starts in {@link #MONTHLY}.
 */
enum CalendarView {

    /** The large, interactive monthly calendar, where the reference week is selected. */
    MONTHLY("Monthly"),

    /** The twelve months of a year at a glance; an overview that only navigates. */
    ANNUAL("Annual");

    private final String displayName;

    CalendarView(String displayName) {
        this.displayName = displayName;
    }

    /** English name shown in the view selector. */
    String getDisplayName() {
        return displayName;
    }
}
