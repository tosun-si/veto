package fr.groupbees.veto;

import java.util.Optional;

import static java.util.Objects.requireNonNull;

/**
 * A validation error.
 *
 * @param path          the path of the invalid field ({@code address.street}, {@code cars[2].brand}), empty for the
 *                      validated object itself
 * @param message       the message, that can also be a key for a translation
 * @param rejectedValue the invalid value, can be null. Not in {@link #toString()}, to keep sensitive values out of
 *                      the logs
 * @param cause         the exception thrown by the rule, when the rule failed instead of returning false: kept to
 *                      not hide a bug in a predicate. Null when the rule returned false
 */
public record Violation(String path, String message, Object rejectedValue, Throwable cause) {

    public Violation {
        requireNonNull(path, "path");
        requireNonNull(message, "message");
    }

    public static Violation of(String path, String message) {
        return new Violation(path, message, null, null);
    }

    public static Violation of(String path, String message, Object rejectedValue) {
        return new Violation(path, message, rejectedValue, null);
    }

    public Optional<Throwable> failure() {
        return Optional.ofNullable(cause);
    }

    /**
     * Returns the violation with its path prefixed by the parent path: {@code street} in {@code address} gives
     * {@code address.street}.
     */
    public Violation under(String parentPath) {
        if (parentPath.isEmpty()) {
            return this;
        }

        var fullPath = path.isEmpty() ? parentPath : parentPath + "." + path;
        return new Violation(fullPath, message, rejectedValue, cause);
    }

    @Override
    public String toString() {
        return path.isEmpty() ? message : path + ": " + message;
    }
}
