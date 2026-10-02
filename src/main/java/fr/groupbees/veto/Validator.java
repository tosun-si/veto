package fr.groupbees.veto;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import static java.util.Objects.requireNonNull;

/**
 * An immutable validator of {@code T}: a list of rules, all evaluated, whose violations are accumulated.
 *
 * <p>Each method returns a new validator: a validator can be shared, reused and composed ({@link #nested},
 * {@link #each}, {@link #when}, {@link #and}).
 *
 * <p>The validation never throws because of the validated object: a projection or a predicate throwing (a null
 * field for example) gives a violation, with the exception as {@link Violation#cause()} to keep a bug visible.
 *
 * <pre>{@code
 * Validator<Address> address = Validator.of(Address.class)
 *     .rule("street", Address::street, notBlank(), "must not be blank");
 *
 * Validator<Person> person = Validator.of(Person.class)
 *     .rule("firstName", Person::firstName, notBlank(), "must not be blank")
 *     .nested("address", Person::address, address);
 * }</pre>
 */
public final class Validator<T> {

    static final String NULL_MESSAGE = "must not be null";
    static final String READ_FAILURE_MESSAGE = "could not be read";
    static final String CONDITION_FAILURE_MESSAGE = "condition could not be evaluated";

    @FunctionalInterface
    private interface Rule<T> {
        List<Violation> check(T value);
    }

    private final List<Rule<T>> rules;

    private Validator(List<Rule<T>> rules) {
        this.rules = List.copyOf(rules);
    }

    public static <T> Validator<T> of() {
        return new Validator<>(List.of());
    }

    /**
     * Same as {@link #of()}, the type helps the inference: {@code Validator.of(Person.class).rule(...)}.
     */
    public static <T> Validator<T> of(Class<T> type) {
        requireNonNull(type, "type");
        return of();
    }

    /**
     * A rule on the object itself, for the constraints between several fields.
     */
    public Validator<T> rule(Predicate<? super T> predicate, String message) {
        requireNonNull(predicate, "predicate");
        requireNonNull(message, "message");

        return with(value -> check("", value, predicate, message));
    }

    /**
     * A rule on a field: the predicate is applied on the projection of the object.
     */
    public <R> Validator<T> rule(String path,
                                 Function<? super T, ? extends R> projection,
                                 Predicate<? super R> predicate,
                                 String message) {
        requireNonNull(path, "path");
        requireNonNull(projection, "projection");
        requireNonNull(predicate, "predicate");
        requireNonNull(message, "message");

        return with(value -> {
            final R field;
            try {
                field = projection.apply(value);
            } catch (RuntimeException e) {
                return List.of(new Violation(path, message, null, e));
            }

            return check(path, field, predicate, message);
        });
    }

    /**
     * Validates a field with its own validator, the violations being prefixed by the path. A null field is skipped:
     * add a {@code notNull()} rule when it's mandatory.
     */
    public <R> Validator<T> nested(String path, Function<? super T, ? extends R> projection, Validator<R> validator) {
        requireNonNull(path, "path");
        requireNonNull(projection, "projection");
        requireNonNull(validator, "validator");

        return with(value -> {
            final R field;
            try {
                field = projection.apply(value);
            } catch (RuntimeException e) {
                return List.of(new Violation(path, READ_FAILURE_MESSAGE, null, e));
            }

            return field == null ? List.of() : under(path, validator.violationsOf(field));
        });
    }

    /**
     * Validates each element of a collection, the violations being prefixed by the path and the index:
     * {@code cars[2].brand}. A null collection is skipped, a null element is a violation.
     */
    public <R> Validator<T> each(String path,
                                 Function<? super T, ? extends Iterable<? extends R>> projection,
                                 Validator<R> validator) {
        requireNonNull(path, "path");
        requireNonNull(projection, "projection");
        requireNonNull(validator, "validator");

        return with(value -> {
            final Iterable<? extends R> elements;
            try {
                elements = projection.apply(value);
            } catch (RuntimeException e) {
                return List.of(new Violation(path, READ_FAILURE_MESSAGE, null, e));
            }

            if (elements == null) {
                return List.of();
            }

            var violations = new ArrayList<Violation>();
            var index = 0;
            for (R element : elements) {
                violations.addAll(under(path + "[" + index++ + "]", validator.violationsOf(element)));
            }

            return violations;
        });
    }

    /**
     * Applies the validator only when the condition is true. A condition throwing gives a violation: the rules
     * aren't skipped silently.
     */
    public Validator<T> when(Predicate<? super T> condition, Validator<T> validator) {
        requireNonNull(condition, "condition");
        requireNonNull(validator, "validator");

        return with(value -> {
            final boolean applies;
            try {
                applies = condition.test(value);
            } catch (RuntimeException e) {
                return List.of(new Violation("", CONDITION_FAILURE_MESSAGE, value, e));
            }

            return applies ? validator.violationsOf(value) : List.of();
        });
    }

    /**
     * The rules of this validator, then the rules of the other one.
     */
    public Validator<T> and(Validator<T> other) {
        requireNonNull(other, "other");

        var allRules = new ArrayList<>(rules);
        allRules.addAll(other.rules);

        return new Validator<>(allRules);
    }

    /**
     * Validates the value: all the rules are evaluated, a null value is invalid.
     */
    public Validation<T> validate(T value) {
        var violations = violationsOf(value);

        return violations.isEmpty() ? Validation.valid(value) : Validation.invalid(violations);
    }

    private List<Violation> violationsOf(T value) {
        if (value == null) {
            return List.of(Violation.of("", NULL_MESSAGE));
        }

        return rules.stream()
                .flatMap(rule -> rule.check(value).stream())
                .toList();
    }

    private Validator<T> with(Rule<T> rule) {
        var allRules = new ArrayList<>(rules);
        allRules.add(rule);

        return new Validator<>(allRules);
    }

    /**
     * A predicate throwing means an invalid value, the exception being kept as the cause of the violation.
     */
    private static <V> List<Violation> check(String path, V value, Predicate<? super V> predicate, String message) {
        try {
            return predicate.test(value) ? List.of() : List.of(Violation.of(path, message, value));
        } catch (RuntimeException e) {
            return List.of(new Violation(path, message, value, e));
        }
    }

    private static List<Violation> under(String path, List<Violation> violations) {
        return violations.stream()
                .map(violation -> violation.under(path))
                .toList();
    }
}
