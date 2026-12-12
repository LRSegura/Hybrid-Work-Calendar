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

    // Sections above the calendar: white cards with a light outline. Every text color keeps at
    // least 4.5:1 contrast on white and on the field background.
    static final Color SECTION_BACKGROUND = Color.WHITE;
    static final Color SECTION_BORDER = new Color(0xD5DCE5);
    static final Color SECTION_TITLE_TEXT = new Color(0x263348);
    static final Color FIELD_CAPTION_TEXT = new Color(0x566577);
    static final Color FIELD_BACKGROUND = new Color(0xF8FBFF);
    static final Color FIELD_BORDER = new Color(0xC3CDDA);
    static final Color VALUE_TEXT = new Color(0x28394E);
    static final Color SECONDARY_TEXT = new Color(0x5F6D7E);
    static final Color ACTIVE_CYCLE_INDICATOR = new Color(0x2E8A5F);
    static final Color NO_CYCLE_INDICATOR = new Color(0x9AA5B1);
    // White on this blue is 5.9:1.
    static final Color PRIMARY_BUTTON_BACKGROUND = new Color(0x2E65A9);
    static final Color PRIMARY_BUTTON_TEXT = Color.WHITE;

    static final float DAY_FONT_SIZE = 18f;
    static final float MODE_FONT_SIZE = 12f;
    static final float HEADER_FONT_SIZE = 14f;
    static final float MONTH_FONT_SIZE = 20f;
    static final float SECTION_TITLE_FONT_SIZE = 15f;
    static final float FIELD_CAPTION_FONT_SIZE = 11f;
    static final float FIELD_VALUE_FONT_SIZE = 14f;
    static final float NAVIGATION_ARROW_FONT_SIZE = 18f;

    private CalendarStyle() {
    }
}
