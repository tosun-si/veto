package fr.groupbees.veto;

import fr.groupbees.veto.Fixtures.Address;
import fr.groupbees.veto.Validation.Invalid;
import fr.groupbees.veto.Validation.Valid;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static fr.groupbees.veto.Checks.matches;
import static fr.groupbees.veto.Checks.notBlank;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValidationTest {

    private static final Violation STREET = Violation.of("street", "must not be blank");
    private static final Violation ZIP_CODE = Violation.of("zipCode", "must have 5 digits");

    @Test
    void givenValid_whenMap_thenMappedValue() {
        // When.
        var result = Validation.valid("psg").map(String::toUpperCase);

        // Then.
        assertThat(result).isEqualTo(new Valid<>("PSG"));
    }

    @Test
    void givenInvalid_whenMapOrFlatMap_thenFunctionNotCalledAndSameViolations() {
        // Given.
        Validation<String> invalid = Validation.invalid(STREET);

        // When.
        var mapped = invalid.map(value -> {
            throw new AssertionError("must not be called");
        });
        var flatMapped = invalid.flatMap(value -> {
            throw new AssertionError("must not be called");
        });

        // Then.
        assertThat(mapped.violations()).containsExactly(STREET);
        assertThat(flatMapped.violations()).containsExactly(STREET);
    }

    @Test
    void givenValid_whenFlatMapToInvalid_thenInvalid() {
        // When.
        var result = Validation.valid("").flatMap(value -> Validation.<Integer>invalid(STREET));

        // Then.
        assertThat(result.violations()).containsExactly(STREET);
    }

    @Test
    void givenValidAndInvalid_whenFold_thenTheMatchingFunction() {
        // When.
        var valid = Validation.valid(1).fold(violations -> "ko", value -> "ok " + value);
        var invalid = Validation.<Integer>invalid(STREET).fold(violations -> "ko " + violations, value -> "ok");

        // Then.
        assertThat(valid).isEqualTo("ok 1");
        assertThat(invalid).isEqualTo("ko [street: must not be blank]");
    }

    @Test
    void givenInvalid_whenGetOrElseThrow_thenExceptionWithAllTheViolations() {
        // Given.
        var invalid = Validation.<Address>invalid(List.of(STREET, ZIP_CODE));

        // When / Then.
        assertThatThrownBy(invalid::getOrElseThrow)
                .isInstanceOfSatisfying(ValidationException.class,
                        e -> assertThat(e.violations()).containsExactly(STREET, ZIP_CODE))
                .hasMessage("Validation failed: [street: must not be blank, zipCode: must have 5 digits]");
    }

    @Test
    void givenIndependentValidations_whenCombine_thenAllViolationsAccumulated() {
        // Given: validating the arguments before building an object, the applicative style.
        var street = Validator.<String>of().rule(notBlank(), "must not be blank");
        var zipCode = Validator.<String>of().rule(matches("\\d{5}"), "must have 5 digits");

        // When.
        var invalid = Validation.combine(street.validate(""), zipCode.validate("bad"), Address::new);
        var valid = Validation.combine(street.validate("10 rue de Rivoli"), zipCode.validate("75001"), Address::new);

        // Then.
        assertThat(invalid.violations()).extracting(Violation::message)
                .containsExactly("must not be blank", "must have 5 digits");
        assertThat(valid).isEqualTo(new Valid<>(new Address("10 rue de Rivoli", "75001")));
    }

    @Test
    void givenThreeValidations_whenCombine_thenBuiltOnlyWhenAllValid() {
        // Given.
        record Team(String name, String city, int players) {
        }

        // When.
        var valid = Validation.combine(Validation.valid("PSG"), Validation.valid("Paris"), Validation.valid(11),
                Team::new);
        var invalid = Validation.combine(Validation.valid("PSG"), Validation.<String>invalid(STREET),
                Validation.<Integer>invalid(ZIP_CODE), Team::new);

        // Then.
        assertThat(valid).isEqualTo(new Valid<>(new Team("PSG", "Paris", 11)));
        assertThat(invalid.violations()).containsExactly(STREET, ZIP_CODE);
    }

    @Test
    void givenMutableList_whenInvalid_thenViolationsCopied() {
        // Given.
        var violations = new ArrayList<>(List.of(STREET));

        // When.
        var invalid = new Invalid<Address>(violations);
        violations.add(ZIP_CODE);

        // Then.
        assertThat(invalid.violations()).containsExactly(STREET);
    }

    @Test
    void givenNoViolation_whenInvalid_thenIllegalArgumentException() {
        assertThatThrownBy(() -> Validation.invalid(List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void givenAllValid_whenSequence_thenValidWithAllTheValuesInOrder() {
        // Given.
        var street = Validator.<String>of().rule(notBlank());

        // When.
        var result = Validation.sequence(List.of(street.validate("a"), street.validate("b"), street.validate("c")));

        // Then.
        assertThat(result).isEqualTo(new Valid<>(List.of("a", "b", "c")));
    }

    @Test
    void givenSomeInvalid_whenSequence_thenViolationsOfAllTheInvalidOnes() {
        // Given.
        List<Validation<String>> validations = List.of(
                Validation.valid("a"),
                Validation.invalid(STREET),
                Validation.valid("c"),
                Validation.invalid(ZIP_CODE));

        // When.
        var result = Validation.sequence(validations);

        // Then.
        assertThat(result.violations()).containsExactly(STREET, ZIP_CODE);
    }

    @Test
    void givenNoValidation_whenSequence_thenValidEmptyList() {
        assertThat(Validation.sequence(List.<Validation<String>>of())).isEqualTo(new Valid<>(List.of()));
    }

    @Test
    void givenValidWithANullValue_whenSequence_thenNullKeptInTheList() {
        // When.
        var result = Validation.sequence(List.of(Validation.<String>valid(null), Validation.valid("b")));

        // Then.
        assertThat(result.getOrElseThrow()).containsExactly(null, "b");
    }

    @Test
    void givenSequenceResult_whenModifyingTheList_thenUnsupportedOperationException() {
        // When.
        var values = Validation.sequence(List.of(Validation.valid("a"))).getOrElseThrow();

        // Then.
        assertThatThrownBy(() -> values.add("b")).isInstanceOf(UnsupportedOperationException.class);
    }
}
