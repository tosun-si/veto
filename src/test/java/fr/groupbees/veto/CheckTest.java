package fr.groupbees.veto;

import org.junit.jupiter.api.Test;

import java.util.function.Predicate;
import java.util.regex.Pattern;

import static fr.groupbees.veto.Checks.between;
import static fr.groupbees.veto.Checks.length;
import static fr.groupbees.veto.Checks.matches;
import static fr.groupbees.veto.Checks.max;
import static fr.groupbees.veto.Checks.min;
import static fr.groupbees.veto.Checks.notBlank;
import static fr.groupbees.veto.Checks.notNull;
import static fr.groupbees.veto.Checks.size;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CheckTest {

    private static final Check<String> NO_DIGIT =
            Check.of(value -> value.chars().noneMatch(Character::isDigit), "must not contain digits");

    @Test
    void givenBuiltInChecks_whenFailing_thenTheirDefaultMessage() {
        assertThat(notNull().violation("name", null)).map(Violation::message).contains("must not be null");
        assertThat(notBlank().violation("name", " ")).map(Violation::message).contains("must not be blank");
        assertThat(length(1, 3).violation("name", "abcd")).map(Violation::message)
                .contains("must have between 1 and 3 characters");
        assertThat(matches("\\d{5}").violation("zipCode", "7500")).map(Violation::message)
                .contains("must match \\d{5}");
        assertThat(size(1, 2).violation("cars", java.util.List.of())).map(Violation::message)
                .contains("must have between 1 and 2 elements");
        assertThat(min(18).violation("age", 17)).map(Violation::message).contains("must be greater than or equal to 18");
        assertThat(max(10).violation("age", 11)).map(Violation::message).contains("must be less than or equal to 10");
        assertThat(between(0, 150).violation("age", 200)).map(Violation::message).contains("must be between 0 and 150");
    }

    @Test
    void givenPassingCheck_whenViolation_thenEmpty() {
        assertThat(notBlank().violation("name", "Ibra")).isEmpty();
        assertThat(notBlank().test("Ibra")).isTrue();
    }

    @Test
    void givenCombinedChecks_whenThen_thenTheMessageOfTheFirstFailingCheck() {
        // Given.
        var name = Checks.<String>notNull().then(notBlank()).then(NO_DIGIT).then(length(1, 10));

        // When / Then: evaluated in order, stopping at the first failing check.
        assertThat(name.violation("name", null)).map(Violation::message).contains("must not be null");
        assertThat(name.violation("name", " ")).map(Violation::message).contains("must not be blank");
        assertThat(name.violation("name", "Ibra9")).map(Violation::message).contains("must not contain digits");
        assertThat(name.violation("name", "Ibrahimovic")).map(Violation::message)
                .contains("must have between 1 and 10 characters");
        assertThat(name.violation("name", "Ibra")).isEmpty();
    }

    @Test
    void givenCheckOnASuperType_whenThenWithAStringCheck_thenTheTypeIsNarrowedToString() {
        // When: a CharSequence check, then a String check.
        Check<String> name = notBlank().then(NO_DIGIT);

        // Then.
        assertThat(name.test("Ibra")).isTrue();
        assertThat(name.test("Ibra9")).isFalse();
    }

    @Test
    void givenCheck_whenWithMessage_thenSameCheckWithTheNewMessage() {
        // When.
        var check = notBlank().then(length(1, 3)).withMessage("1 to 3 letters");

        // Then: the message of all the steps is replaced.
        assertThat(check.violation("code", " ")).map(Violation::message).contains("1 to 3 letters");
        assertThat(check.violation("code", "abcd")).map(Violation::message).contains("1 to 3 letters");
        assertThat(check.message()).isEqualTo("1 to 3 letters");
    }

    @Test
    void givenStepThrowing_whenViolation_thenViolationWithTheCause() {
        // When: NO_DIGIT isn't null-safe.
        var violation = NO_DIGIT.violation("name", null);

        // Then.
        assertThat(violation).map(Violation::message).contains("must not contain digits");
        assertThat(violation.flatMap(Violation::failure)).containsInstanceOf(NullPointerException.class);
        assertThat(NO_DIGIT.test(null)).isFalse();
    }

    @Test
    void givenCheckAndPlainLambda_whenAnd_thenPlainPredicate() {
        // When: a lambda has no message, the result is a Predicate, not a Check.
        Predicate<CharSequence> predicate = notBlank().and(value -> value.length() < 5);

        // Then.
        assertThat(predicate).isNotInstanceOf(Check.class);
        assertThat(predicate.test("Ibra")).isTrue();
        assertThat(predicate.test("Zlatan")).isFalse();
    }

    record Email(String value) {
        private static final Check<String> EMAIL = Check.of(
                value -> Pattern.matches("[^@\\s]+@[^@\\s]+", value), "must be an email");

        Email {
            value = notBlank().then(EMAIL).require("value", value.strip());
        }
    }

    @Test
    void givenValidValue_whenRequireInARecordConstructor_thenRecordBuiltWithTheValue() {
        // When.
        var email = new Email("  zlatan@psg.fr ");

        // Then: the value keeps its String type, even with a CharSequence check first.
        assertThat(email.value()).isEqualTo("zlatan@psg.fr");
    }

    @Test
    void givenInvalidValue_whenRequireInARecordConstructor_thenValidationExceptionWithTheViolation() {
        assertThatThrownBy(() -> new Email("zlatan"))
                .isInstanceOfSatisfying(ValidationException.class, e -> assertThat(e.violations())
                        .containsExactly(Violation.of("value", "must be an email", "zlatan")))
                .hasMessage("Validation failed: [value: must be an email]");
    }
}
