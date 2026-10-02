package fr.groupbees.veto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;

/**
 * The result of a validation: {@link Valid} with the value, or {@link Invalid} with all the violations.
 *
 * <p>Immutable. The results can be combined with {@link #combine}: all the violations are accumulated, the value is
 * built only when every result is valid.
 *
 * <p>On Java 17, use {@link #fold}, {@link #map} or {@link #getOrElseThrow()}. On Java 21+, a {@code switch} with
 * record patterns, the compiler checking that both cases are handled:
 *
 * <pre>{@code
 * switch (validator.validate(person)) {
 *     case Valid<Person>(var value) -> save(value);
 *     case Invalid<Person>(var violations) -> badRequest(violations);
 * }
 * }</pre>
 */
public sealed interface Validation<T> permits Validation.Valid, Validation.Invalid {

    record Valid<T>(T value) implements Validation<T> {

        @Override
        public List<Violation> violations() {
            return List.of();
        }
    }

    record Invalid<T>(List<Violation> violations) implements Validation<T> {

        public Invalid {
            violations = List.copyOf(violations);

            if (violations.isEmpty()) {
                throw new IllegalArgumentException("An invalid result needs at least one violation");
            }
        }
    }

    static <T> Validation<T> valid(T value) {
        return new Valid<>(value);
    }

    static <T> Validation<T> invalid(List<Violation> violations) {
        return new Invalid<>(violations);
    }

    static <T> Validation<T> invalid(Violation violation) {
        return new Invalid<>(List.of(violation));
    }

    /**
     * The violations, empty when valid.
     */
    List<Violation> violations();

    default boolean isValid() {
        return this instanceof Valid;
    }

    default <R> Validation<R> map(Function<? super T, ? extends R> mapper) {
        requireNonNull(mapper, "mapper");

        if (this instanceof Valid<T> valid) {
            return valid(mapper.apply(valid.value()));
        }

        return invalid(violations());
    }

    /**
     * Chains a validation depending on the valid value. Not evaluated when invalid: use {@link #combine} to
     * accumulate the violations of independent validations.
     */
    default <R> Validation<R> flatMap(Function<? super T, ? extends Validation<R>> mapper) {
        requireNonNull(mapper, "mapper");

        if (this instanceof Valid<T> valid) {
            return mapper.apply(valid.value());
        }

        return invalid(violations());
    }

    default <R> R fold(Function<? super List<Violation>, ? extends R> onInvalid,
                       Function<? super T, ? extends R> onValid) {
        if (this instanceof Valid<T> valid) {
            return onValid.apply(valid.value());
        }

        return onInvalid.apply(violations());
    }

    /**
     * Returns the value, or throws a {@link ValidationException} with all the violations.
     */
    default T getOrElseThrow() {
        if (this instanceof Valid<T> valid) {
            return valid.value();
        }

        throw new ValidationException(violations());
    }

    /**
     * Combines two independent results: the violations of both are accumulated, the value is built only when both
     * are valid.
     */
    static <A, B, R> Validation<R> combine(Validation<A> first,
                                           Validation<B> second,
                                           BiFunction<? super A, ? super B, ? extends R> combiner) {
        if (first instanceof Valid<A> a && second instanceof Valid<B> b) {
            return valid(combiner.apply(a.value(), b.value()));
        }

        return invalid(concat(first.violations(), second.violations()));
    }

    static <A, B, C, R> Validation<R> combine(Validation<A> first,
                                              Validation<B> second,
                                              Validation<C> third,
                                              Function3<? super A, ? super B, ? super C, ? extends R> combiner) {
        if (first instanceof Valid<A> a && second instanceof Valid<B> b && third instanceof Valid<C> c) {
            return valid(combiner.apply(a.value(), b.value(), c.value()));
        }

        return invalid(concat(first.violations(), second.violations(), third.violations()));
    }

    /**
     * Turns a list of validations into a validation of the list: valid with all the values when they're all valid,
     * invalid with the violations of all of them otherwise. The paths are unchanged: to get the index of the
     * elements in the paths ({@code [2].name}), validate the list with {@link Validator#each}.
     *
     * <pre>{@code
     * Validation<List<Person>> people = Validation.sequence(rows.stream().map(PERSON::validate).toList());
     * }</pre>
     */
    static <T> Validation<List<T>> sequence(Iterable<? extends Validation<? extends T>> validations) {
        requireNonNull(validations, "validations");

        var values = new ArrayList<T>();
        var violations = new ArrayList<Violation>();
        for (Validation<? extends T> validation : validations) {
            if (validation instanceof Valid<? extends T> valid) {
                values.add(valid.value());
            } else {
                violations.addAll(validation.violations());
            }
        }

        return violations.isEmpty() ? valid(Collections.unmodifiableList(values)) : invalid(violations);
    }

    @FunctionalInterface
    interface Function3<A, B, C, R> {
        R apply(A a, B b, C c);
    }

    @SafeVarargs
    private static List<Violation> concat(List<Violation>... violationLists) {
        var all = new ArrayList<Violation>();
        for (var violations : violationLists) {
            all.addAll(violations);
        }

        return all;
    }
}
