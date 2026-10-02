package fr.groupbees.veto;

import fr.groupbees.veto.Fixtures.Person;
import fr.groupbees.veto.Validation.Invalid;
import fr.groupbees.veto.Validation.Valid;
import org.junit.jupiter.api.Test;

import java.util.List;

import static fr.groupbees.veto.Checks.notBlank;
import static fr.groupbees.veto.Fixtures.validAddress;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Java 21+ only: the switch with record patterns on the result. Compiled and run by the java21 profile.
 */
class PatternMatchingTest {

    private static final Validator<Person> PERSON = Validator.of(Person.class)
            .rule("firstName", Person::firstName, notBlank());

    private static String response(Validation<Person> result) {
        return switch (result) {
            case Valid<Person>(var person) -> "201 " + person.firstName();
            case Invalid<Person>(var violations) -> "400 " + violations;
        };
    }

    @Test
    void givenInvalidResult_whenSwitchWithRecordPatterns_thenInvalidCase() {
        assertThat(response(PERSON.validate(new Person("", "Ibrahimovic", 45, validAddress()))))
                .isEqualTo("400 [firstName: must not be blank]");
    }

    @Test
    void givenValidResult_whenSwitchWithRecordPatterns_thenValidCase() {
        assertThat(response(PERSON.validate(new Person("Zlatan", "Ibrahimovic", 45, validAddress()))))
                .isEqualTo("201 Zlatan");
    }

    @Test
    void givenSequence_whenSwitchWithNestedRecordPatterns_thenValuesDeconstructed() {
        // When.
        var result = Validation.sequence(List.of(Validation.valid("a"), Validation.valid("b")));

        // Then.
        var size = switch (result) {
            case Valid<List<String>>(var values) -> values.size();
            case Invalid<List<String>> invalid -> -1;
        };
        assertThat(size).isEqualTo(2);
    }
}
