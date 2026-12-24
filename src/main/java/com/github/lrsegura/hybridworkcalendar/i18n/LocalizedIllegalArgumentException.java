package com.github.lrsegura.hybridworkcalendar.i18n;

import java.util.Objects;

/**
 * An input the user can correct, such as a file name without the right extension, with its
 * explanation in the user's language. Its message is the English explanation, for logs.
 */
public class LocalizedIllegalArgumentException extends IllegalArgumentException implements LocalizedReason {

    private final LocalizedMessage reason;

    public LocalizedIllegalArgumentException(LocalizedMessage reason) {
        super(Messages.english().render(Objects.requireNonNull(reason, "Reason must not be null.")));
        this.reason = reason;
    }

    @Override
    public LocalizedMessage localizedReason() {
        return reason;
    }
}
