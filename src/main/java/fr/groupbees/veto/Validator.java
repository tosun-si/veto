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
 * field for example) gives a violation, not an exception.
 *
 * <pre>{@code
 * Validator<Address> address = Validator.of(Address.class)
 *     .rule(Address::street, notBlank(), "street", "must not be blank");
 *
 * Validator<Person> person = Validator.of(Person.class)
 *     .rule(Person::firstName, notBlank(), "firstName", "must not be blank")
 *     .nested(Person::address, "address", address);
 * }</pre>
 */
public final class Validator<T> {

    static final String NULL_MESSAGE = "must not be null";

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
     * Same as {@link #of()}, the type helps the inference: {@code Validator.of(Person.class).rule(Person::name, ...)}.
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

        return with(value -> passes(value, predicate) ? List.of() : List.of(Violation.of("", message)));
    }

    /**
     * A rule on a field: the predicate is applied on the projection of the object.
     */
    public <R> Validator<T> rule(Function<? super T, ? extends R> projection,
                                 Predicate<? super R> predicate,
                                 String path,
                                 String message) {
        requireNonNull(projection, "projection");
        requireNonNull(predicate, "predicate");
        requireNonNull(path, "path");
        requireNonNull(message, "message");

        return with(value -> passes(value, v -> predicate.test(projection.apply(v)))
                ? List.of()
                : List.of(Violation.of(path, message)));
    }

    /**
     * Validates a field with its own validator, the violations being prefixed by the path. A null field is skipped:
     * add a {@code notNull()} rule when it's mandatory.
     */
    public <R> Validator<T> nested(Function<? super T, ? extends R> projection, String path, Validator<R> validator) {
        requireNonNull(projection, "projection");
        requireNonNull(path, "path");
        requireNonNull(validator, "validator");

        return with(value -> {
            final R field;
            try {
                field = projection.apply(value);
            } catch (RuntimeException e) {
                return List.of(Violation.of(path, readFailure(e)));
            }

            return field == null ? List.of() : under(path, validator.violationsOf(field));
        });
    }

    /**
     * Validates each element of a collection, the violations being prefixed by the path and the index:
     * {@code lines[2].quantity}. A null collection is skipped, a null element is a violation.
     */
    public <R> Validator<T> each(Function<? super T, ? extends Iterable<? extends R>> projection,
                                 String path,
                                 Validator<R> validator) {
        requireNonNull(projection, "projection");
        requireNonNull(path, "path");
        requireNonNull(validator, "validator");

        return with(value -> {
            final Iterable<? extends R> elements;
            try {
                elements = projection.apply(value);
            } catch (RuntimeException e) {
                return List.of(Violation.of(path, readFailure(e)));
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
     * Applies the validator only when the condition is true.
     */
    public Validator<T> when(Predicate<? super T> condition, Validator<T> validator) {
        requireNonNull(condition, "condition");
        requireNonNull(validator, "validator");

        return with(value -> passes(value, condition) ? validator.violationsOf(value) : List.of());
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
     * A predicate throwing means an invalid value: the validation never throws because of the validated object.
     */
    private static <V> boolean passes(V value, Predicate<? super V> predicate) {
        try {
            return predicate.test(value);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static List<Violation> under(String path, List<Violation> violations) {
        return violations.stream()
                .map(violation -> violation.under(path))
                .toList();
    }

    private static String readFailure(RuntimeException e) {
        return "could not be read: " + e.getClass().getSimpleName();
    }
}
