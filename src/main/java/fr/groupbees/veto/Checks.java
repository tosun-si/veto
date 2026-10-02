package fr.groupbees.veto;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import static java.util.Objects.requireNonNull;

/**
 * Common null-safe checks for the rules, with their default message: a null value never passes, except for
 * {@link #isNull()}.
 */
public final class Checks {

    private Checks() {
    }

    /**
     * Passes when all the predicates pass, evaluated in order and stopping at the first failure. Mixes predicates of
     * different types, the type being inferred from the rule: {@code all(notBlank(), not(String::isEmpty))}.
     */
    @SafeVarargs
    public static <T> Predicate<T> all(Predicate<? super T>... predicates) {
        var all = List.of(predicates);
        return value -> all.stream().allMatch(predicate -> predicate.test(value));
    }

    /**
     * Passes when at least one predicate passes, evaluated in order and stopping at the first success.
     */
    @SafeVarargs
    public static <T> Predicate<T> any(Predicate<? super T>... predicates) {
        var any = List.of(predicates);
        return value -> any.stream().anyMatch(predicate -> predicate.test(value));
    }

    public static <T> Check<T> notNull() {
        return Check.of(Objects::nonNull, "must not be null");
    }

    public static <T> Check<T> isNull() {
        return Check.of(Objects::isNull, "must be null");
    }

    public static Check<CharSequence> notEmpty() {
        return Check.of(value -> value != null && !value.isEmpty(), "must not be empty");
    }

    public static Check<CharSequence> notBlank() {
        return Check.of(value -> value != null && !value.toString().isBlank(), "must not be blank");
    }

    public static Check<CharSequence> length(int min, int max) {
        return Check.of(value -> value != null && value.length() >= min && value.length() <= max,
                "must have between " + min + " and " + max + " characters");
    }

    public static Check<CharSequence> matches(String regex) {
        var pattern = Pattern.compile(requireNonNull(regex, "regex"));
        return Check.of(value -> value != null && pattern.matcher(value).matches(), "must match " + regex);
    }

    public static Check<Collection<?>> notEmptyCollection() {
        return Check.of(value -> value != null && !value.isEmpty(), "must not be empty");
    }

    public static Check<Collection<?>> size(int min, int max) {
        return Check.of(value -> value != null && value.size() >= min && value.size() <= max,
                "must have between " + min + " and " + max + " elements");
    }

    public static <C extends Comparable<? super C>> Check<C> min(C min) {
        requireNonNull(min, "min");
        return Check.of(value -> value != null && value.compareTo(min) >= 0,
                "must be greater than or equal to " + min);
    }

    public static <C extends Comparable<? super C>> Check<C> max(C max) {
        requireNonNull(max, "max");
        return Check.of(value -> value != null && value.compareTo(max) <= 0, "must be less than or equal to " + max);
    }

    public static <C extends Comparable<? super C>> Check<C> between(C min, C max) {
        requireNonNull(min, "min");
        requireNonNull(max, "max");
        return Check.of(value -> value != null && value.compareTo(min) >= 0 && value.compareTo(max) <= 0,
                "must be between " + min + " and " + max);
    }
}
