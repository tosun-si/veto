package fr.groupbees.veto;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Thrown by {@link Validation#getOrElseThrow()} with all the violations.
 */
public final class ValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient List<Violation> violations;

    public ValidationException(List<Violation> violations) {
        super(violations.stream().map(Violation::toString).collect(Collectors.joining(", ", "Validation failed: [", "]")));
        this.violations = List.copyOf(violations);
    }

    public List<Violation> violations() {
        return violations;
    }
}
