package fr.groupbees.veto;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static java.util.Objects.requireNonNull;

/**
 * A predicate with its default message: a rule with a check doesn't need a message.
 *
 * <pre>{@code
 * Check<String> noDigit = Check.of(value -> value.chars().noneMatch(Character::isDigit), "must not contain digits");
 *
 * Validator.of(Person.class)
 *     .rule("firstName", Person::firstName, notBlank().then(noDigit));
 * // firstName: must not be blank, or firstName: must not contain digits
 * }</pre>
 *
 * <p>Checks combined with {@link #then(Check)} are evaluated in order and stop at the first failing one, whose message
 * is the message of the violation. Immutable. A check is also a {@link Predicate}: combined with {@code and},
 * {@code or} or a plain predicate ({@code notBlank().and(value -> ...)}), it's a predicate and the rule needs a
 * message.
 */
public final class Check<T> implements Predicate<T> {

    private record Step<T>(Predicate<? super T> predicate, String message) {
    }

    private final List<Step<T>> steps;

    private Check(List<Step<T>> steps) {
        this.steps = List.copyOf(steps);
    }

    public static <T> Check<T> of(Predicate<? super T> predicate, String message) {
        requireNonNull(predicate, "predicate");
        requireNonNull(message, "message");

        return new Check<>(List.of(new Step<>(predicate, message)));
    }

    /**
     * This check, then the other one: the message is the one of the first failing check. The type can be narrowed:
     * {@code notBlank().then(noDigit)} is a {@code Check<String>} when {@code noDigit} is a {@code Check<String>}.
     */
    public <U extends T> Check<U> then(Check<? super U> other) {
        requireNonNull(other, "other");

        var allSteps = new ArrayList<Step<U>>();
        steps.forEach(step -> allSteps.add(new Step<>(step.predicate(), step.message())));
        other.steps.forEach(step -> allSteps.add(new Step<>(step.predicate(), step.message())));

        return new Check<>(allSteps);
    }

    /**
     * The same check with another message.
     */
    public Check<T> withMessage(String message) {
        requireNonNull(message, "message");

        return new Check<>(steps.stream()
                .map(step -> new Step<T>(step.predicate(), message))
                .toList());
    }

    /**
     * Returns the value when it passes, throws a {@link ValidationException} with the violation otherwise. For the
     * compact constructors of the records:
     *
     * <pre>{@code
     * record Email(String value) {
     *     Email { value = notBlank().then(EMAIL).require("value", value); }
     * }
     * }</pre>
     *
     * The value keeps its type: {@code notBlank()} is a {@code Check<CharSequence>}, the result is a {@code String}.
     */
    public <V extends T> V require(String path, V value) {
        requireNonNull(path, "path");

        var violation = violation(path, value);
        if (violation.isPresent()) {
            throw new ValidationException(List.of(violation.get()));
        }

        return value;
    }

    /**
     * The message of the check, the one of its first step when combined.
     */
    public String message() {
        return steps.getFirst().message();
    }

    /**
     * Passes when all the steps pass. A step throwing doesn't pass.
     */
    @Override
    public boolean test(T value) {
        return violation("", value).isEmpty();
    }

    /**
     * The violation of the first failing step, with the exception as cause when the step threw.
     */
    Optional<Violation> violation(String path, T value) {
        for (var step : steps) {
            try {
                if (!step.predicate().test(value)) {
                    return Optional.of(Violation.of(path, step.message(), value));
                }
            } catch (RuntimeException e) {
                return Optional.of(new Violation(path, step.message(), value, e));
            }
        }

        return Optional.empty();
    }
}
