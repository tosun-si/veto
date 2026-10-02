package fr.groupbees.veto;

import static java.util.Objects.requireNonNull;

/**
 * A validation error: the path of the invalid field ({@code address.street}, {@code lines[2].quantity}, empty for the
 * validated object itself) and the message.
 */
public record Violation(String path, String message) {

    public Violation {
        requireNonNull(path, "path");
        requireNonNull(message, "message");
    }

    public static Violation of(String path, String message) {
        return new Violation(path, message);
    }

    /**
     * Returns the violation with its path prefixed by the parent path: {@code street} in {@code address} gives
     * {@code address.street}.
     */
    public Violation under(String parentPath) {
        if (parentPath.isEmpty()) {
            return this;
        }

        return new Violation(path.isEmpty() ? parentPath : parentPath + "." + path, message);
    }

    @Override
    public String toString() {
        return path.isEmpty() ? message : path + ": " + message;
    }
}
