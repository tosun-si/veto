package fr.groupbees.veto;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static fr.groupbees.veto.Checks.all;
import static fr.groupbees.veto.Checks.any;
import static fr.groupbees.veto.Checks.between;
import static fr.groupbees.veto.Checks.isNull;
import static fr.groupbees.veto.Checks.length;
import static fr.groupbees.veto.Checks.matches;
import static fr.groupbees.veto.Checks.max;
import static fr.groupbees.veto.Checks.min;
import static fr.groupbees.veto.Checks.notBlank;
import static fr.groupbees.veto.Checks.notEmpty;
import static fr.groupbees.veto.Checks.notEmptyCollection;
import static fr.groupbees.veto.Checks.notNull;
import static fr.groupbees.veto.Checks.size;
import static java.util.function.Predicate.not;
import static org.assertj.core.api.Assertions.assertThat;

class ChecksTest {

    @Test
    void givenNullValue_whenAnyCheckExceptIsNull_thenFalseWithoutException() {
        assertThat(notNull().test(null)).isFalse();
        assertThat(notEmpty().test(null)).isFalse();
        assertThat(notBlank().test(null)).isFalse();
        assertThat(length(0, 10).test(null)).isFalse();
        assertThat(matches(".*").test(null)).isFalse();
        assertThat(notEmptyCollection().test(null)).isFalse();
        assertThat(size(0, 10).test(null)).isFalse();
        assertThat(min(0).test(null)).isFalse();
        assertThat(max(0).test(null)).isFalse();
        assertThat(between(0, 1).test(null)).isFalse();
        assertThat(isNull().test(null)).isTrue();
    }

    @Test
    void givenStrings_whenStringChecks_thenExpectedResults() {
        assertThat(notEmpty().test(" ")).isTrue();
        assertThat(notEmpty().test("")).isFalse();
        assertThat(notBlank().test(" ")).isFalse();
        assertThat(notBlank().test("a")).isTrue();
        assertThat(length(2, 3).test("ab")).isTrue();
        assertThat(length(2, 3).test("abcd")).isFalse();
        assertThat(matches("\\d{5}").test("75001")).isTrue();
        assertThat(matches("\\d{5}").test("7500")).isFalse();
    }

    @Test
    void givenCollections_whenCollectionChecks_thenExpectedResults() {
        assertThat(notEmptyCollection().test(List.of(1))).isTrue();
        assertThat(notEmptyCollection().test(List.of())).isFalse();
        assertThat(size(1, 2).test(List.of(1, 2))).isTrue();
        assertThat(size(1, 2).test(List.of(1, 2, 3))).isFalse();
    }

    @Test
    void givenComparables_whenBoundChecks_thenBoundsIncluded() {
        assertThat(min(18).test(18)).isTrue();
        assertThat(min(18).test(17)).isFalse();
        assertThat(max(10).test(10)).isTrue();
        assertThat(max(10).test(11)).isFalse();
        assertThat(between("b", "d").test("c")).isTrue();
        assertThat(between("b", "d").test("e")).isFalse();
    }

    @Test
    void givenChecksAndStringPredicates_whenAll_thenPassesOnlyWhenAllPass() {
        // Given: a CharSequence check mixed with String predicates, the type inferred as String.
        Predicate<String> name = all(notBlank(), not(String::isEmpty), value -> value.length() < 5);

        // When / Then.
        assertThat(name.test("Ibra")).isTrue();
        assertThat(name.test(" ")).isFalse();
        assertThat(name.test("Zlatan")).isFalse();
    }

    @Test
    void givenPredicates_whenAny_thenPassesWhenAtLeastOnePasses() {
        // Given.
        Predicate<String> frenchOrBelgianZipCode = any(matches("\\d{5}"), matches("\\d{4}"));

        // When / Then.
        assertThat(frenchOrBelgianZipCode.test("75001")).isTrue();
        assertThat(frenchOrBelgianZipCode.test("1000")).isTrue();
        assertThat(frenchOrBelgianZipCode.test("abc")).isFalse();
    }

    @Test
    void givenFailingPredicate_whenAll_thenNextPredicatesNotEvaluated() {
        // Given.
        var evaluated = new ArrayList<String>();
        Predicate<String> first = value -> evaluated.add("first") && false;
        Predicate<String> second = value -> evaluated.add("second");

        // When.
        var result = all(first, second).test("value");

        // Then: short-circuit, a null-unsafe predicate placed after notNull() is never called on null.
        assertThat(result).isFalse();
        assertThat(evaluated).containsExactly("first");
    }

    @Test
    void givenPassingPredicate_whenAny_thenNextPredicatesNotEvaluated() {
        // Given.
        var evaluated = new ArrayList<String>();
        Predicate<String> first = value -> evaluated.add("first");
        Predicate<String> second = value -> evaluated.add("second");

        // When.
        var result = any(first, second).test("value");

        // Then.
        assertThat(result).isTrue();
        assertThat(evaluated).containsExactly("first");
    }

    @Test
    void givenNoPredicate_whenAllAndAny_thenNeutralElements() {
        assertThat(Checks.<String>all().test("value")).isTrue();
        assertThat(Checks.<String>any().test("value")).isFalse();
    }
}
