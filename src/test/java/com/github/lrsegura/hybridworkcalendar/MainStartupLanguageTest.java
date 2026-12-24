package com.github.lrsegura.hybridworkcalendar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.MissingResourceException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** The language the application starts in (RF-16), resolved before any window exists. */
class MainStartupLanguageTest {

    @Test
    @DisplayName("The saved language is used when its texts can be loaded")
    void savedLanguage() {
        assertSame(Messages.of(ApplicationLanguage.SPANISH),
                Main.startupMessages(ApplicationLanguage.SPANISH, Messages::of));
        assertSame(Messages.english(), Main.startupMessages(ApplicationLanguage.ENGLISH, Messages::of));
    }

    @Test
    @DisplayName("Spanish texts that cannot be used start the application in English")
    void brokenSpanishFallsBackToEnglish() {
        List<ApplicationLanguage> asked = new ArrayList<>();
        Messages messages = Main.startupMessages(ApplicationLanguage.SPANISH, language -> {
            asked.add(language);
            if (language == ApplicationLanguage.SPANISH) {
                throw new MissingResourceException("damaged", Messages.class.getName(), "");
            }
            return Messages.of(language);
        });
        assertEquals(ApplicationLanguage.ENGLISH, messages.getLanguage());
        assertEquals(List.of(ApplicationLanguage.SPANISH, ApplicationLanguage.ENGLISH), asked);
    }

    @Test
    @DisplayName("Without usable English texts the application cannot start")
    void brokenEnglishIsFatal() {
        assertThrows(MissingResourceException.class, () -> Main.startupMessages(ApplicationLanguage.SPANISH, language -> {
            throw new MissingResourceException("damaged", Messages.class.getName(), "");
        }));
    }
}
