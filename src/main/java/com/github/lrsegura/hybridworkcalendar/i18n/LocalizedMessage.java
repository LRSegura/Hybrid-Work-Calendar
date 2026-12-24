package com.github.lrsegura.hybridworkcalendar.i18n;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * A message identified by its key in the message bundles, with its arguments, rendered only
 * when it is shown. The key is the message's identity: it is never compared with displayed text.
 *
 * <p>An argument is a {@link String} (shown as it is: a file name, a reason given by the
 * operating system), an {@link Integer} or {@link Long} (shown with plain digits), a
 * {@link Path}, or another {@link Localizable}, such as a nested message or a date, rendered in
 * the same language.
 *
 * @param key       the key in the bundles
 * @param arguments the values of the placeholders {@code {0}}, {@code {1}}..., in order
 */
public record LocalizedMessage(String key, List<Object> arguments) implements Localizable {

    public LocalizedMessage {
        Objects.requireNonNull(key, "Key must not be null.");
        arguments = List.copyOf(arguments);
        for (Object argument : arguments) {
            if (!(argument instanceof String || argument instanceof Integer || argument instanceof Long
                    || argument instanceof Path || argument instanceof Localizable)) {
                throw new IllegalArgumentException("Unsupported message argument: " + argument.getClass() + ".");
            }
        }
    }

    /** A message with the given arguments, none of which may be null. */
    public static LocalizedMessage of(String key, Object... arguments) {
        return new LocalizedMessage(key, Arrays.asList(arguments));
    }

    @Override
    public String localize(Messages messages) {
        return messages.format(key, arguments.toArray());
    }
}
