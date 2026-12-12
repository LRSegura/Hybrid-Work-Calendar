package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Color;

/**
 * Colors and sizes shared by the calendar components.
 */
final class CalendarStyle {

    static final Color WORKING_DAY_BACKGROUND = Color.WHITE;
    static final Color NON_WORKING_DAY_BACKGROUND = new Color(0xE9E9E9);
    static final Color REMOTE_BACKGROUND = new Color(0xDAEDE0);
    static final Color ON_SITE_BACKGROUND = new Color(0xFFE0B2);

    static final Color DAY_TEXT = new Color(0x212121);
    static final Color NON_WORKING_DAY_TEXT = new Color(0x6B6B6B);
    // Adjacent-month days are dimmed but keep at least 3:1 contrast on every background
    // (#767676 is 3.6:1 on the on-site orange; #808080 is 3.25:1 on the weekend gray).
    static final Color ADJACENT_MONTH_DAY_TEXT = new Color(0x767676);
    static final Color ADJACENT_MONTH_NON_WORKING_DAY_TEXT = new Color(0x808080);

    static final Color CELL_BORDER = new Color(0xD6D6D6);
    static final Color TODAY_BORDER = new Color(0xC62828);

    // Row decorations are translucent overlays, so they tint but never replace the colors below.
    // Over white, the hover overlay renders close to #E5EDF6. The selection is identified by its
    // solid border; its tint is kept very light because a stronger blue (such as #A9C4E8) turns
    // the on-site orange brownish and the remote green gray.
    static final Color ROW_HOVER_FILL = new Color(0x2F, 0x6F, 0xBF, 31);
    static final Color ROW_SELECTION_FILL = new Color(0x2F, 0x6F, 0xBF, 20);
    static final Color ROW_SELECTION_BORDER = new Color(0x2F6FBF);
    static final Color ROW_FOCUS_BORDER = new Color(0x202020);

    static final Color MODE_TEXT = new Color(0x424242);
    static final Color ADJACENT_MONTH_MODE_TEXT = new Color(0x757575);

    static final Color STATUS_INFO_TEXT = new Color(0x424242);
    static final Color STATUS_ERROR_TEXT = new Color(0xB00020);

    static final float DAY_FONT_SIZE = 18f;
    static final float MODE_FONT_SIZE = 12f;
    static final float HEADER_FONT_SIZE = 14f;
    static final float MONTH_FONT_SIZE = 20f;

    private CalendarStyle() {
    }
}
