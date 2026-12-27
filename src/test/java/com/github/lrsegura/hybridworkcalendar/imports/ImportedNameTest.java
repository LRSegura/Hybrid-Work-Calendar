package com.github.lrsegura.hybridworkcalendar.imports;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis.Candidate;
import com.github.lrsegura.hybridworkcalendar.imports.ImportedName.Problem;

/** RF-21: names are checked as the calendar has them, and a name that is not valid never becomes one by itself. */
class ImportedNameTest {

    /** One character that takes two units of a string. */
    private static final String WIDE = "\uD83D\uDE00";

    private static ImportAnalysis analyze(int lastYear, String... lines) {
        String text = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\n" + String.join("\r\n", lines) + "\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n";
        try {
            return new CalendarImporter().analyze(new ImportSource.PastedText(text), 2027, lastYear, () -> false);
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
    }

    private static ImportedName read(String... summaryLines) {
        String[] lines = new String[summaryLines.length + 1];
        lines[0] = "DTSTART;VALUE=DATE:20270501";
        System.arraycopy(summaryLines, 0, lines, 1, summaryLines.length);
        return analyze(2027, lines).candidates().getFirst().name();
    }

    @ParameterizedTest
    @ValueSource(strings = {"\\nCompany closure\\n", "\\NCompany closure", "Company closure\\N", "Company\\nclosure", "\\n", " \\n ",
            "\tCompany closure", "Company closure\t", "\u2028Company closure", "Company closure\u2029", "Company\u2028closure",
            "\u0085Company closure", "Company closure\u0000", "\u001FCompany closure", "\u000BCompany closure"})
    @DisplayName("Line breaks and control characters make a name invalid at its ends too, whatever trimming leaves")
    void forbidden(String summary) {
        ImportedName name = read("SUMMARY:" + summary);
        assertAll(
                () -> assertEquals(Optional.of(Problem.FORBIDDEN_CHARACTERS), name.problem()),
                () -> assertEquals(Optional.empty(), name.value()),
                () -> assertFalse(Holiday.hasForbiddenCharacters(name.display())),
                () -> assertNotEquals(ImportedName.of(name.display()), name, "not the same name as the tidy one"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "\"SUMMARY:\"                             | \"\"",
            "\"SUMMARY:   \"                          | \"\"",
            "\"SUMMARY:  Company closure  \"          | \"Company closure\"",
            "\"SUMMARY:Cierre\\, a\\;b \\\\n\"        | \"Cierre, a;b \\n\"",
            "\"SUMMARY:Día de la España, ñandú\"      | \"Día de la España, ñandú\"",
            "\"X-OTHER:no summary\"                   | \"\""})
    @DisplayName("Names without a summary, empty, with spaces around, with escapes or accents are valid")
    void valid(String line, String expected) {
        assertEquals(Optional.of(expected), read(line).value());
    }

    @Test
    @DisplayName("A folded line is one line, with a space or a tab as the fold")
    void folded() {
        assertAll(
                () -> assertEquals(Optional.of("Company closure"), read("SUMMARY:Company", "  closure").value()),
                () -> assertEquals(Optional.of("Company closure"), read("SUMMARY:Company clo", "\tsure").value()));
    }

    @Test
    @DisplayName("The length is counted in characters, not in units: 120 are valid and 121 are not")
    void length() {
        ImportedName longest = ImportedName.of(" " + WIDE.repeat(120) + " ");
        ImportedName tooLong = ImportedName.of(WIDE.repeat(121));
        assertAll(
                () -> assertEquals(Optional.of(WIDE.repeat(120)), longest.value()),
                () -> assertTrue(Holiday.isValidName(WIDE.repeat(120))),
                () -> assertFalse(Holiday.isValidName(WIDE.repeat(121))),
                () -> assertFalse(Holiday.isValidName("x".repeat(241))),
                () -> assertEquals(Optional.of(Problem.TOO_LONG), tooLong.problem()),
                () -> assertEquals(WIDE.repeat(120) + "…", tooLong.display()),
                () -> assertFalse(Holiday.isValidName(tooLong.display()), "not a valid name by itself"));
    }

    @Test
    @DisplayName("What is shown of any long name is short, on one line, and too long to be valid")
    void display() {
        for (String text : List.of("x".repeat(100_000), "x\n".repeat(50_000), "x".repeat(119) + "\n" + "y".repeat(9),
                "\n".repeat(9_000) + "x y".repeat(9_000))) {
            String shown = ImportedName.of(text).display();
            assertAll(
                    () -> assertEquals(121, shown.codePointCount(0, shown.length())),
                    () -> assertTrue(shown.endsWith("…")),
                    () -> assertFalse(Holiday.isValidName(shown)));
        }
        assertEquals("two lines", ImportedName.of("\ntwo\r\n\nlines\n").display());
    }

    @Test
    @DisplayName("Names that look the same when shortened are different, and none is told by its text")
    void identity() {
        ImportedName first = ImportedName.of("x".repeat(500) + "1");
        ImportedName second = ImportedName.of("x".repeat(500) + "2");
        assertAll(
                () -> assertEquals(first.display(), second.display()),
                () -> assertNotEquals(first, second),
                () -> assertEquals(first, ImportedName.of("x".repeat(500) + "1")),
                () -> assertFalse(first.toString().contains("xx")),
                () -> assertFalse(new Candidate(LocalDate.of(2027, 5, 1), "Secret").toString().contains("Secret")));
    }

    @Test
    @DisplayName("A name of 450,000 characters on 3,653 dates is checked once: every date has the same object")
    void sharedByItsDates() {
        ImportAnalysis analysis = analyze(2036, "DTSTART;VALUE=DATE:20270101", "DTEND;VALUE=DATE:20370101",
                "SUMMARY:" + WIDE.repeat(450_000));
        ImportedName name = analysis.candidates().getFirst().name();
        assertAll(
                () -> assertEquals(3_653, analysis.candidates().size()),
                () -> assertEquals(Optional.of(Problem.TOO_LONG), name.problem()),
                () -> assertEquals(241, name.display().length()));
        analysis.candidates().forEach(candidate -> assertSame(name, candidate.name()));
        // However it is made, an analysis has equal names once.
        List<Candidate> apart = List.of(new Candidate(LocalDate.of(2027, 5, 1), "Same"), new Candidate(LocalDate.of(2027, 5, 2), "Same"));
        ImportAnalysis made = new ImportAnalysis(apart, 2, 0, 0, 0, List.of());
        assertSame(made.candidates().getFirst().name(), made.candidates().getLast().name());
    }
}
