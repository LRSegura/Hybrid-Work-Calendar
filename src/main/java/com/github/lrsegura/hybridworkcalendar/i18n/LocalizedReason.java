package com.github.lrsegura.hybridworkcalendar.i18n;

/**
 * An exception that knows how to explain itself in the user's language. Its own message stays in
 * English, for logs; {@link FileProblems#describe} uses this reason instead.
 */
public interface LocalizedReason {

    /** Why the operation failed, without the affected file, which the description adds. */
    LocalizedMessage localizedReason();
}
