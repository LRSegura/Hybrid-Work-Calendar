package com.github.lrsegura.hybridworkcalendar.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Objects;
import java.util.Properties;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The texts of the application in one language, from the message bundles in this package, with
 * the formatting of dates, periods and messages in that language (RF-16).
 *
 * <p>An instance is bound to its language for good: it never reads the current language of the
 * window or the default locale of the JVM, so an export captured with one keeps it while the
 * window changes to another. It is immutable and can be used from any thread.
 *
 * <p>Every value of the bundles is a {@link MessageFormat} pattern, also those without arguments,
 * so an apostrophe is always written twice ({@code ''}). Arguments are formatted before they are
 * inserted (numbers with plain digits, dates as below), so the pattern never formats a number or
 * date with the locale's own data.
 *
 * <p>Names of months and weekdays come from the bundles too, not from the JDK's locale data:
 * the texts are exactly those the application defines, in the packaged runtime as well.
 */
public final class Messages {

    static final String BUNDLE = "com.github.lrsegura.hybridworkcalendar.i18n.messages";
    static final String RESOURCE_FOLDER = "/com/github/lrsegura/hybridworkcalendar/i18n/";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");
    /** The year as {@code uuuu} writes it: four digits at least, a sign beyond 9999 or before year 1. */
    private static final DateTimeFormatter YEAR = DateTimeFormatter.ofPattern("uuuu", Locale.ROOT);
    /**
     * The arguments the date formats receive. A language uses those it needs, so their patterns
     * may leave some out; every other text must use exactly the arguments of the English one.
     */
    static final Map<String, Integer> FORMAT_ARGUMENTS = Map.of(
            "format.month", 2,
            "format.date.long", 4,
            "format.date.medium", 5,
            "format.date.compact", 4,
            "format.weekRange.sameMonth", 6,
            "format.weekRange.otherMonth", 6,
            "format.weekRange.otherYear", 6);
    private static final Map<ApplicationLanguage, Messages> LOADED = new EnumMap<>(ApplicationLanguage.class);

    private final ApplicationLanguage language;
    private final ResourceBundle bundle;

    private Messages(ApplicationLanguage language, ResourceBundle bundle) {
        this.language = language;
        this.bundle = bundle;
    }

    /**
     * The messages of a language, checked once: its own bundle file must hold every key of the
     * English one, with a valid pattern that uses the same arguments. A language is never shown
     * with missing texts filled in from another language.
     *
     * @throws MissingResourceException if the bundle of the language is missing, unreadable or
     *                                  incomplete; the message says what is wrong
     */
    public static Messages of(ApplicationLanguage language) {
        Objects.requireNonNull(language, "Language must not be null.");
        synchronized (LOADED) {
            Messages loaded = LOADED.get(language);
            if (loaded == null) {
                loaded = load(language);
                LOADED.put(language, loaded);
            }
            return loaded;
        }
    }

    /** The English messages, which every other language completes. */
    public static Messages english() {
        return of(ApplicationLanguage.ENGLISH);
    }

    private static Messages load(ApplicationLanguage language) {
        Properties english = readBundleFile(ApplicationLanguage.DEFAULT);
        Properties own = language == ApplicationLanguage.DEFAULT ? english : readBundleFile(language);
        checkComplete(language, english, own);
        ResourceBundle bundle;
        try {
            // No fallback to the default locale of the system: an English interface stays
            // English on a Spanish system, and the other way round.
            bundle = ResourceBundle.getBundle(BUNDLE, language.getLocale(), Messages.class.getClassLoader(),
                    ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
        } catch (MissingResourceException exception) {
            throw missing(language, "its messages could not be loaded", exception);
        }
        Locale expected = language == ApplicationLanguage.DEFAULT ? Locale.ROOT : language.getLocale();
        if (!bundle.getLocale().equals(expected)) {
            throw missing(language, "its messages could not be loaded", null);
        }
        return new Messages(language, bundle);
    }

    /** The file name of a language's bundle: {@code messages.properties} for English. */
    static String bundleFileName(ApplicationLanguage language) {
        return language == ApplicationLanguage.DEFAULT ? "messages.properties"
                : "messages_" + language.getLocale().getLanguage() + ".properties";
    }

    /** Reads the bundle file of a language itself, strictly as UTF-8, without its parent. */
    private static Properties readBundleFile(ApplicationLanguage language) {
        String resource = RESOURCE_FOLDER + bundleFileName(language);
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
        try (InputStream input = Messages.class.getResourceAsStream(resource)) {
            if (input == null) {
                throw missing(language, resource + " is missing", null);
            }
            Properties properties = new Properties();
            try (Reader reader = new InputStreamReader(input, decoder)) {
                properties.load(reader);
            }
            return properties;
        } catch (IOException | IllegalArgumentException exception) {
            throw missing(language, resource + " could not be read", exception);
        }
    }

    private static void checkComplete(ApplicationLanguage language, Properties english, Properties own) {
        Set<String> missingKeys = new TreeSet<>(english.stringPropertyNames());
        missingKeys.removeAll(own.stringPropertyNames());
        if (!missingKeys.isEmpty()) {
            throw missing(language, "it has no text for " + missingKeys, null);
        }
        for (String key : own.stringPropertyNames()) {
            String pattern = own.getProperty(key);
            if (!english.containsKey(key)) {
                throw missing(language, "it has a text for the unknown key " + key, null);
            }
            if (pattern.isBlank()) {
                throw missing(language, "its text for " + key + " is empty", null);
            }
            try {
                new MessageFormat(pattern, language.getLocale());
            } catch (IllegalArgumentException exception) {
                throw missing(language, "its text for " + key + " is not a valid pattern", exception);
            }
            if (!usesValidArguments(key, pattern, english.getProperty(key))) {
                throw missing(language, "its text for " + key + " does not use the arguments of the English one", null);
            }
        }
    }

    /** Whether a translated pattern uses the arguments its key receives, as the class describes. */
    static boolean usesValidArguments(String key, String pattern, String englishPattern) {
        Set<Integer> used = placeholders(pattern);
        Integer count = FORMAT_ARGUMENTS.get(key);
        if (count == null) {
            return used.equals(placeholders(englishPattern));
        }
        return !used.isEmpty() && used.stream().allMatch(index -> index < count);
    }

    /** The argument numbers a pattern uses, such as {@code [0, 1]}. */
    static Set<Integer> placeholders(String pattern) {
        Set<Integer> indexes = new TreeSet<>();
        Matcher matcher = PLACEHOLDER.matcher(pattern);
        while (matcher.find()) {
            indexes.add(Integer.parseInt(matcher.group(1)));
        }
        return indexes;
    }

    private static MissingResourceException missing(ApplicationLanguage language, String problem, Exception cause) {
        MissingResourceException exception = new MissingResourceException(
                "The " + language.getAutonym() + " messages cannot be used: " + problem + ".", BUNDLE, "");
        if (cause != null) {
            exception.initCause(cause);
        }
        return exception;
    }

    // ---- Texts ---------------------------------------------------------------------------

    public ApplicationLanguage getLanguage() {
        return language;
    }

    public Locale getLocale() {
        return language.getLocale();
    }

    /** The text of a key without arguments. */
    public String text(String key) {
        return format(key);
    }

    /**
     * The text of a key with its arguments in place.
     *
     * @param arguments as {@link LocalizedMessage} describes them
     * @throws MissingResourceException if there is no such key, a programming error
     */
    public String format(String key, Object... arguments) {
        Object[] formatted = new Object[arguments.length];
        for (int index = 0; index < arguments.length; index++) {
            formatted[index] = argument(arguments[index]);
        }
        // A new MessageFormat each time: instances are not thread-safe.
        return new MessageFormat(bundle.getString(key), getLocale()).format(formatted);
    }

    private String argument(Object argument) {
        if (argument instanceof Localizable localizable) {
            return localizable.localize(this);
        }
        if (argument instanceof Integer || argument instanceof Long) {
            return argument.toString();
        }
        return String.valueOf(argument);
    }

    /** The keys of this language's texts. */
    public Set<String> keys() {
        return bundle.keySet();
    }

    /**
     * The text of a count with its noun, from {@code <key>.one} for 1 and {@code <key>.many}
     * otherwise, as English and Spanish do: {@code 1 remote week}, {@code 3 remote weeks}.
     */
    public String plural(String key, int count) {
        return format(key + (count == 1 ? ".one" : ".many"), count);
    }

    /** The text of a value: a message or a date, in this language. */
    public String render(Localizable value) {
        return value.localize(this);
    }

    /**
     * The mnemonic letter a key gives, such as {@code G} for Generate: one letter of the label it
     * goes with, which the user interface turns into a key code.
     */
    public char mnemonic(String key) {
        String letter = text(key).strip();
        if (letter.codePointCount(0, letter.length()) != 1 || !Character.isLetter(letter.charAt(0))) {
            throw new IllegalStateException("The mnemonic " + key + " is not one letter: " + letter + ".");
        }
        return letter.charAt(0);
    }

    // ---- Calendar ------------------------------------------------------------------------

    /** The name of a month within a sentence: {@code January}, {@code enero}. */
    public String monthName(Month month) {
        return text("month." + month.name());
    }

    /** The name of a month on its own, as a heading: {@code January}, {@code Enero}. */
    public String standaloneMonthName(Month month) {
        return capitalize(monthName(month));
    }

    /** The abbreviated name of a month: {@code Jan}, {@code ene}. */
    public String shortMonthName(Month month) {
        return text("month.short." + month.name());
    }

    /** The name of a weekday within a sentence: {@code Wednesday}, {@code miércoles}. */
    public String dayName(DayOfWeek day) {
        return text("weekday." + day.name());
    }

    /** The name of a weekday on its own, as a heading: {@code Wednesday}, {@code Miércoles}. */
    public String standaloneDayName(DayOfWeek day) {
        return capitalize(dayName(day));
    }

    /** The weekday heading of the monthly calendar: {@code Wed}, {@code Mié}. */
    public String shortDayName(DayOfWeek day) {
        return text("weekday.short." + day.name());
    }

    /** The two-letter weekday heading of a miniature month: {@code We}, {@code Mi}. */
    public String compactDayName(DayOfWeek day) {
        return text("weekday.compact." + day.name());
    }

    /** A year in digits, as in every date: {@code 2027}, {@code 0005}. */
    public String year(int year) {
        return YEAR.format(Year.of(year));
    }

    /** A month within a sentence: {@code January 2027}, {@code enero de 2027}. */
    public String monthInSentence(YearMonth month) {
        return format("format.month", monthName(month.getMonth()), year(month.getYear()));
    }

    /** A month on its own, as a title: {@code January 2027}, {@code Enero de 2027}. */
    public String monthTitle(YearMonth month) {
        return capitalize(monthInSentence(month));
    }

    /** A date on its own, in full: {@code Wednesday, January 27, 2027}, {@code Miércoles, 27 de enero de 2027}. */
    public String longDate(LocalDate date) {
        return capitalize(format("format.date.long", dayName(date.getDayOfWeek()),
                Integer.toString(date.getDayOfMonth()), monthName(date.getMonth()), year(date.getYear())));
    }

    /**
     * A date within a sentence, shorter where the language allows it: {@code Wednesday, Jan 27,
     * 2027}, {@code miércoles, 27 de enero de 2027}.
     */
    public String mediumDateInSentence(LocalDate date) {
        return format("format.date.medium", dayName(date.getDayOfWeek()), Integer.toString(date.getDayOfMonth()),
                monthName(date.getMonth()), shortMonthName(date.getMonth()), year(date.getYear()));
    }

    /** A date on its own in little room: {@code Wed, Jan 27, 2027}, {@code Mié, 27 ene 2027}. */
    public String compactDate(LocalDate date) {
        return format("format.date.compact", shortDayName(date.getDayOfWeek()), Integer.toString(date.getDayOfMonth()),
                shortMonthName(date.getMonth()), year(date.getYear()));
    }

    /**
     * The Sunday-to-Saturday week starting on a Sunday, with both ends unambiguous across a month
     * or a year: {@code Dec 27, 2026 – Jan 2, 2027}, {@code 27 dic 2026 – 2 ene 2027}.
     */
    public String weekRange(LocalDate weekStart) {
        Objects.requireNonNull(weekStart, "Week start must not be null.");
        if (weekStart.getDayOfWeek() != DayOfWeek.SUNDAY) {
            throw new IllegalArgumentException("Week start must be a Sunday, but was " + weekStart + ".");
        }
        LocalDate weekEnd = weekStart.plusDays(6);
        String key = weekStart.getYear() != weekEnd.getYear() ? "format.weekRange.otherYear"
                : weekStart.getMonth() != weekEnd.getMonth() ? "format.weekRange.otherMonth"
                : "format.weekRange.sameMonth";
        return format(key, Integer.toString(weekStart.getDayOfMonth()), shortMonthName(weekStart.getMonth()),
                year(weekStart.getYear()), Integer.toString(weekEnd.getDayOfMonth()),
                shortMonthName(weekEnd.getMonth()), year(weekEnd.getYear()));
    }

    /** The text with its first letter in upper case, as at the start of a title or a sentence. */
    public String capitalize(String text) {
        if (text.isEmpty()) {
            return text;
        }
        int first = text.codePointAt(0);
        int length = Character.charCount(first);
        return text.substring(0, length).toUpperCase(getLocale()) + text.substring(length);
    }

    @Override
    public String toString() {
        return "Messages[" + language + "]";
    }
}
