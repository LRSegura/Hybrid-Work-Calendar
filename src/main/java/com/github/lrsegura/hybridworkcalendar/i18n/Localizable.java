package com.github.lrsegura.hybridworkcalendar.i18n;

/**
 * Something shown to the user that is put into words only when it is displayed, in the language
 * of the {@link Messages} given then: a message, a date, a period. It holds values, never
 * rendered text, so a message on screen can be shown again in another language.
 */
public interface Localizable {

    /** The text of this value in the language of the given messages. */
    String localize(Messages messages);
}
