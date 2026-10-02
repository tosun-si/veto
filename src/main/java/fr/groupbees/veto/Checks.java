package fr.groupbees.veto;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import static java.util.Objects.requireNonNull;

/**
 * Common null-safe predicates for the rules: a null value never passes, except for {@link #isNull()}.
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

    public static <T> Predicate<T> notNull() {
        return Objects::nonNull;
    }

    public static <T> Predicate<T> isNull() {
        return Objects::isNull;
    }

    public static Predicate<CharSequence> notEmpty() {
        return value -> value != null && !value.isEmpty();
    }

    public static Predicate<CharSequence> notBlank() {
        return value -> value != null && !value.toString().isBlank();
    }

    public static Predicate<CharSequence> length(int min, int max) {
        return value -> value != null && value.length() >= min && value.length() <= max;
    }

    public static Predicate<CharSequence> matches(String regex) {
        var pattern = Pattern.compile(requireNonNull(regex, "regex"));
        return value -> value != null && pattern.matcher(value).matches();
    }

    public static Predicate<Collection<?>> notEmptyCollection() {
        return value -> value != null && !value.isEmpty();
    }

    public static Predicate<Collection<?>> size(int min, int max) {
        return value -> value != null && value.size() >= min && value.size() <= max;
    }

    public static <C extends Comparable<? super C>> Predicate<C> min(C min) {
        requireNonNull(min, "min");
        return value -> value != null && value.compareTo(min) >= 0;
    }

    public static <C extends Comparable<? super C>> Predicate<C> max(C max) {
        requireNonNull(max, "max");
        return value -> value != null && value.compareTo(max) <= 0;
    }

    public static <C extends Comparable<? super C>> Predicate<C> between(C min, C max) {
        return Checks.<C>min(min).and(max(max));
    }
}
