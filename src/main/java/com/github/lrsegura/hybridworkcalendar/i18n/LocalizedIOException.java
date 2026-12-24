package com.github.lrsegura.hybridworkcalendar.i18n;

import java.io.IOException;
import java.util.Objects;

/**
 * A file problem the application detects itself, such as a configuration file it refuses to
 * change, with its explanation in the user's language. Its message is the English explanation.
 */
public class LocalizedIOException extends IOException implements LocalizedReason {

    private final LocalizedMessage reason;

    public LocalizedIOException(LocalizedMessage reason) {
        this(reason, null);
    }

    public LocalizedIOException(LocalizedMessage reason, Throwable cause) {
        super(Messages.english().render(Objects.requireNonNull(reason, "Reason must not be null.")), cause);
        this.reason = reason;
    }

    @Override
    public LocalizedMessage localizedReason() {
        return reason;
    }
}
