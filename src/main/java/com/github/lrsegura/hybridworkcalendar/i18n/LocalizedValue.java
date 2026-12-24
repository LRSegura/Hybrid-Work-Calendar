package com.github.lrsegura.hybridworkcalendar.i18n;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.util.Objects;

/**
 * A calendar value to show in a message, formatted when the message is shown, in its language:
 * the arguments that dates and periods take in a {@link LocalizedMessage}.
 *
 * @param kind  how the value is written
 * @param value a {@link YearMonth}, {@link Year}, {@link LocalDate} or {@link DayOfWeek}, as the kind requires
 */
public record LocalizedValue(Kind kind, Object value) implements Localizable {

    /** How a value is written; see the formatting methods of {@link Messages}. */
    public enum Kind {
        /** {@link Messages#monthInSentence(YearMonth)}: {@code January 2027}, {@code enero de 2027}. */
        MONTH_IN_SENTENCE,
        /** {@link Messages#year(int)}: {@code 2027}. */
        YEAR,
        /** {@link Messages#mediumDateInSentence(LocalDate)}: {@code Wednesday, Jan 27, 2027}. */
        MEDIUM_DATE_IN_SENTENCE,
        /** {@link Messages#weekRange(LocalDate)} of a Sunday: {@code Jan 24 – Jan 30, 2027}. */
        WEEK_RANGE,
        /** {@link Messages#dayName(DayOfWeek)}: {@code Wednesday}, {@code miércoles}. */
        DAY_NAME
    }

    public LocalizedValue {
        Objects.requireNonNull(kind, "Kind must not be null.");
        Objects.requireNonNull(value, "Value must not be null.");
        Class<?> expected = switch (kind) {
            case MONTH_IN_SENTENCE -> YearMonth.class;
            case YEAR -> Year.class;
            case MEDIUM_DATE_IN_SENTENCE, WEEK_RANGE -> LocalDate.class;
            case DAY_NAME -> DayOfWeek.class;
        };
        if (!expected.isInstance(value)) {
            throw new IllegalArgumentException(kind + " needs a " + expected.getSimpleName() + ", not " + value + ".");
        }
    }

    public static LocalizedValue monthInSentence(YearMonth month) {
        return new LocalizedValue(Kind.MONTH_IN_SENTENCE, month);
    }

    public static LocalizedValue year(Year year) {
        return new LocalizedValue(Kind.YEAR, year);
    }

    public static LocalizedValue mediumDateInSentence(LocalDate date) {
        return new LocalizedValue(Kind.MEDIUM_DATE_IN_SENTENCE, date);
    }

    public static LocalizedValue weekRange(LocalDate weekStart) {
        return new LocalizedValue(Kind.WEEK_RANGE, weekStart);
    }

    public static LocalizedValue dayName(DayOfWeek day) {
        return new LocalizedValue(Kind.DAY_NAME, day);
    }

    @Override
    public String localize(Messages messages) {
        return switch (kind) {
            case MONTH_IN_SENTENCE -> messages.monthInSentence((YearMonth) value);
            case YEAR -> messages.year(((Year) value).getValue());
            case MEDIUM_DATE_IN_SENTENCE -> messages.mediumDateInSentence((LocalDate) value);
            case WEEK_RANGE -> messages.weekRange((LocalDate) value);
            case DAY_NAME -> messages.dayName((DayOfWeek) value);
        };
    }
}
