package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.Icon;

import com.formdev.flatlaf.icons.FlatAbstractIcon;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.DayStatus;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.VacationDay;

/**
 * The marks of the planner, drawn the same way in both calendars and in the legend: a filled strip
 * for a vacation day, a hollow one for a day off that spends none, a diamond for a public holiday
 * and a square for a company day off, which may be on the same date.
 * They differ in shape as well as in color, and leave the work-mode color of the date visible.
 */
final class PlanMarks {

    private PlanMarks() {
    }

    /** Draws the strip of a date, in pixels of the graphics; nothing for a date that is not a day off. */
    static void paintStrip(Graphics2D graphics, VacationDay day, float x, float y, float width, float height) {
        if (day == VacationDay.NONE) {
            return;
        }
        prepare(graphics);
        graphics.setColor(CalendarStyle.color(CalendarStyle.VACATION_MARK));
        if (day == VacationDay.CHARGED) {
            float arc = Math.min(width, height);
            graphics.fill(new RoundRectangle2D.Float(x, y, width, height, arc, arc));
        } else {
            float stroke = Math.max(1f, Math.min(width, height) / 4f);
            float arc = Math.min(width, height) - stroke;
            graphics.setStroke(new BasicStroke(stroke));
            graphics.draw(new RoundRectangle2D.Float(x + stroke / 2f, y + stroke / 2f, width - stroke, height - stroke,
                    arc, arc));
        }
    }

    /** Draws the holiday diamond inside a square. */
    static void paintHoliday(Graphics2D graphics, float x, float y, float size) {
        prepare(graphics);
        graphics.setColor(CalendarStyle.color(CalendarStyle.HOLIDAY_MARK));
        Path2D diamond = new Path2D.Float();
        diamond.moveTo(x + size / 2f, y);
        diamond.lineTo(x + size, y + size / 2f);
        diamond.lineTo(x + size / 2f, y + size);
        diamond.lineTo(x, y + size / 2f);
        diamond.closePath();
        graphics.fill(diamond);
    }

    /** Draws the square of a company day off inside a larger one, so that it looks as large as the diamond. */
    static void paintCompanyDay(Graphics2D graphics, float x, float y, float size) {
        prepare(graphics);
        graphics.setColor(CalendarStyle.color(CalendarStyle.COMPANY_DAY_MARK));
        float inset = size / 8f;
        graphics.fill(new Rectangle2D.Float(x + inset, y + inset, size - 2 * inset, size - 2 * inset));
    }

    /** The marks of the registered days of a date, side by side, or null if it has none. */
    static Icon dayIcon(DayStatus status, int size) {
        boolean holiday = status.holiday().isPresent();
        boolean companyDay = status.companyDay().isPresent();
        return holiday && companyDay ? new BothIcon(size) : holiday ? new HolidayIcon(size)
                : companyDay ? new CompanyDayIcon(size) : null;
    }

    private static void prepare(Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    /** The strip as a legend sample; FlatLaf scales it. */
    static final class StripIcon extends FlatAbstractIcon {

        private final VacationDay day;

        StripIcon(VacationDay day) {
            super(16, 16, null);
            this.day = day;
        }

        @Override
        protected void paintIcon(Component component, Graphics2D graphics) {
            paintStrip(graphics, day, 6, 1, 4, 14);
        }
    }

    /** The holiday diamond, for the legend and the cells of the monthly calendar; FlatLaf scales it. */
    static final class HolidayIcon extends FlatAbstractIcon {

        private final int size;

        HolidayIcon(int size) {
            super(size, size, null);
            this.size = size;
        }

        @Override
        protected void paintIcon(Component component, Graphics2D graphics) {
            paintHoliday(graphics, 1, 1, size - 2);
        }
    }

    /** The square of a company day off, for the same places as the diamond. */
    static final class CompanyDayIcon extends FlatAbstractIcon {

        private final int size;

        CompanyDayIcon(int size) {
            super(size, size, null);
            this.size = size;
        }

        @Override
        protected void paintIcon(Component component, Graphics2D graphics) {
            paintCompanyDay(graphics, 1, 1, size - 2);
        }
    }

    /** Both marks, for a public holiday that is a company day off too. */
    static final class BothIcon extends FlatAbstractIcon {

        private final int size;

        BothIcon(int size) {
            super(2 * size, size, null);
            this.size = size;
        }

        @Override
        protected void paintIcon(Component component, Graphics2D graphics) {
            paintCompanyDay(graphics, 1, 1, size - 2);
            paintHoliday(graphics, size + 1, 1, size - 2);
        }
    }
}
