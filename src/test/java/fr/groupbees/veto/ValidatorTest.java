package fr.groupbees.veto;

import fr.groupbees.veto.Fixtures.Address;
import fr.groupbees.veto.Fixtures.Order;
import fr.groupbees.veto.Fixtures.OrderLine;
import fr.groupbees.veto.Fixtures.Person;
import fr.groupbees.veto.Validation.Invalid;
import fr.groupbees.veto.Validation.Valid;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static fr.groupbees.veto.Checks.between;
import static fr.groupbees.veto.Checks.matches;
import static fr.groupbees.veto.Checks.min;
import static fr.groupbees.veto.Checks.notBlank;
import static fr.groupbees.veto.Checks.notEmptyCollection;
import static fr.groupbees.veto.Checks.notNull;
import static fr.groupbees.veto.Fixtures.validAddress;
import static fr.groupbees.veto.Fixtures.validPerson;
import static org.assertj.core.api.Assertions.assertThat;

class ValidatorTest {

    private static final Validator<Address> ADDRESS_VALIDATOR = Validator.of(Address.class)
            .rule(Address::street, notBlank(), "street", "must not be blank")
            .rule(Address::zipCode, matches("\\d{5}"), "zipCode", "must have 5 digits");

    private static final Validator<Person> PERSON_VALIDATOR = Validator.of(Person.class)
            .rule(Person::firstName, notBlank(), "firstName", "must not be blank")
            .rule(Person::lastName, notBlank(), "lastName", "must not be blank")
            .rule(Person::age, between(0, 150), "age", "must be between 0 and 150")
            .rule(Person::address, notNull(), "address", "must not be null")
            .nested(Person::address, "address", ADDRESS_VALIDATOR);

    private static final Validator<OrderLine> LINE_VALIDATOR = Validator.of(OrderLine.class)
            .rule(OrderLine::product, notBlank(), "product", "must not be blank")
            .rule(OrderLine::quantity, min(1), "quantity", "must be at least 1");

    @Test
    void givenValidObject_whenValidate_thenValidWithTheSameObject() {
        // Given.
        var person = validPerson();

        // When.
        var result = PERSON_VALIDATOR.validate(person);

        // Then.
        assertThat(result).isEqualTo(new Valid<>(person));
        assertThat(result.isValid()).isTrue();
        assertThat(result.violations()).isEmpty();
    }

    @Test
    void givenSeveralInvalidFields_whenValidate_thenAllViolationsAccumulatedInTheRulesOrder() {
        // Given.
        var person = new Person(" ", "", 200, validAddress());

        // When.
        var result = PERSON_VALIDATOR.validate(person);

        // Then.
        assertThat(result).isInstanceOf(Invalid.class);
        assertThat(result.violations()).containsExactly(
                Violation.of("firstName", "must not be blank"),
                Violation.of("lastName", "must not be blank"),
                Violation.of("age", "must be between 0 and 150"));
    }

    @Test
    void givenInvalidNestedObject_whenValidate_thenViolationsPrefixedByTheNestedPath() {
        // Given.
        var person = new Person("Zlatan", "Ibrahimovic", 45, new Address("", "7500"));

        // When.
        var result = PERSON_VALIDATOR.validate(person);

        // Then.
        assertThat(result.violations()).containsExactly(
                Violation.of("address.street", "must not be blank"),
                Violation.of("address.zipCode", "must have 5 digits"));
    }

    @Test
    void givenNullNestedObject_whenValidate_thenOnlyTheNotNullRuleViolation() {
        // Given.
        var person = new Person("Zlatan", "Ibrahimovic", 45, null);

        // When.
        var result = PERSON_VALIDATOR.validate(person);

        // Then: the nested validator skips a null field, no NullPointerException.
        assertThat(result.violations()).containsExactly(Violation.of("address", "must not be null"));
    }

    @Test
    void givenNestedValidation_whenValidate_thenTheValidValueIsTheParentObject() {
        // Given.
        var person = validPerson();

        // When.
        var value = PERSON_VALIDATOR.validate(person).getOrElseThrow();

        // Then: unlike a "thenTo" projection, the parent object is kept.
        assertThat(value).isSameAs(person);
    }

    @Test
    void givenNestedValidatorsOnSeveralLevels_whenValidate_thenFullPathOfTheViolation() {
        // Given.
        record Company(String name, Person ceo) {
        }

        var companyValidator = Validator.of(Company.class)
                .nested(Company::ceo, "ceo", PERSON_VALIDATOR);
        var company = new Company("GroupBees", new Person("Zlatan", "Ibrahimovic", 45, new Address("", "75001")));

        // When.
        var result = companyValidator.validate(company);

        // Then.
        assertThat(result.violations()).containsExactly(Violation.of("ceo.address.street", "must not be blank"));
    }

    @Test
    void givenCollectionWithInvalidElements_whenValidateEach_thenViolationsWithTheIndexOfTheElements() {
        // Given.
        var orderValidator = Validator.of(Order.class)
                .rule(Order::lines, notEmptyCollection(), "lines", "must not be empty")
                .each(Order::lines, "lines", LINE_VALIDATOR);
        var order = new Order("1", List.of(
                new OrderLine("Ball", 1),
                new OrderLine("", 0),
                new OrderLine("Shirt", -1)), false, null);

        // When.
        var result = orderValidator.validate(order);

        // Then.
        assertThat(result.violations()).containsExactly(
                Violation.of("lines[1].product", "must not be blank"),
                Violation.of("lines[1].quantity", "must be at least 1"),
                Violation.of("lines[2].quantity", "must be at least 1"));
    }

    @Test
    void givenNullElementInCollection_whenValidateEach_thenNullViolationWithTheIndex() {
        // Given.
        var orderValidator = Validator.of(Order.class).each(Order::lines, "lines", LINE_VALIDATOR);
        var order = new Order("1", Arrays.asList(new OrderLine("Ball", 1), null), false, null);

        // When.
        var result = orderValidator.validate(order);

        // Then.
        assertThat(result.violations()).containsExactly(Violation.of("lines[1]", "must not be null"));
    }

    @Test
    void givenNullCollection_whenValidateEach_thenSkipped() {
        // Given.
        var orderValidator = Validator.of(Order.class).each(Order::lines, "lines", LINE_VALIDATOR);

        // When.
        var result = orderValidator.validate(new Order("1", null, false, null));

        // Then.
        assertThat(result.isValid()).isTrue();
    }

    @Test
    void givenConditionalRule_whenValidate_thenAppliedOnlyWhenTheConditionIsTrue() {
        // Given: an express order needs a phone.
        var orderValidator = Validator.of(Order.class)
                .when(Order::express, Validator.of(Order.class)
                        .rule(Order::phone, notBlank(), "phone", "is mandatory for an express order"));

        // When.
        var express = orderValidator.validate(new Order("1", List.of(), true, null));
        var standard = orderValidator.validate(new Order("2", List.of(), false, null));

        // Then.
        assertThat(express.violations()).containsExactly(Violation.of("phone", "is mandatory for an express order"));
        assertThat(standard.isValid()).isTrue();
    }

    @Test
    void givenRuleOnTheObject_whenValidate_thenViolationWithAnEmptyPath() {
        // Given: a constraint between two fields.
        record Period(int start, int end) {
        }

        var periodValidator = Validator.of(Period.class)
                .rule(period -> period.start() <= period.end(), "start must be before end");

        // When.
        var result = periodValidator.validate(new Period(10, 1));

        // Then.
        assertThat(result.violations()).containsExactly(Violation.of("", "start must be before end"));
        assertThat(result.violations().getFirst()).hasToString("start must be before end");
    }

    @Test
    void givenPredicateThrowingOnTheValue_whenValidate_thenViolationInsteadOfException() {
        // Given: a non null-safe predicate.
        var validator = Validator.of(Address.class)
                .rule(Address::street, street -> !street.isEmpty(), "street", "must not be empty");

        // When.
        var result = validator.validate(new Address(null, "75001"));

        // Then.
        assertThat(result.violations()).containsExactly(Violation.of("street", "must not be empty"));
    }

    @Test
    void givenProjectionThrowing_whenValidateNested_thenReadViolationInsteadOfException() {
        // Given.
        var validator = Validator.of(Person.class)
                .nested(person -> person.address().street().isEmpty() ? null : person.address(), "address",
                        ADDRESS_VALIDATOR);

        // When.
        var result = validator.validate(new Person("Zlatan", "Ibrahimovic", 45, null));

        // Then.
        assertThat(result.violations())
                .containsExactly(Violation.of("address", "could not be read: NullPointerException"));
    }

    @Test
    void givenNullObject_whenValidate_thenNullViolation() {
        // When.
        var result = PERSON_VALIDATOR.validate(null);

        // Then.
        assertThat(result.violations()).containsExactly(Violation.of("", "must not be null"));
    }

    @Test
    void givenValidator_whenAddingRules_thenTheOriginalValidatorIsUnchanged() {
        // Given.
        var base = Validator.of(Address.class)
                .rule(Address::street, notBlank(), "street", "must not be blank");

        // When.
        var extended = base.rule(Address::zipCode, matches("\\d{5}"), "zipCode", "must have 5 digits");

        // Then: immutable, the base validator can be shared and reused.
        var address = new Address("10 rue de Rivoli", "bad");
        assertThat(base.validate(address).isValid()).isTrue();
        assertThat(extended.validate(address).violations())
                .containsExactly(Violation.of("zipCode", "must have 5 digits"));
    }

    @Test
    void givenSameValidatorUsedTwice_whenValidate_thenNoViolationLeaksBetweenValidations() {
        // Given.
        var invalid = new Address("", "75001");
        var valid = validAddress();

        // When.
        var first = ADDRESS_VALIDATOR.validate(invalid);
        var second = ADDRESS_VALIDATOR.validate(valid);

        // Then.
        assertThat(first.violations()).hasSize(1);
        assertThat(second.isValid()).isTrue();
    }

    @Test
    void givenTwoValidators_whenAnd_thenRulesOfBothInOrder() {
        // Given.
        var street = Validator.of(Address.class).rule(Address::street, notBlank(), "street", "must not be blank");
        var zipCode = Validator.of(Address.class).rule(Address::zipCode, notBlank(), "zipCode", "must not be blank");

        // When.
        var result = street.and(zipCode).validate(new Address("", ""));

        // Then.
        assertThat(result.violations()).extracting(Violation::path).containsExactly("street", "zipCode");
    }

    @Test
    void givenValidationResult_whenPatternMatching_thenEachCaseHandled() {
        // Given.
        var result = PERSON_VALIDATOR.validate(new Person("", "Ibrahimovic", 45, validAddress()));

        // When.
        var response = switch (result) {
            case Valid<Person>(var person) -> "201 " + person.firstName();
            case Invalid<Person>(var violations) -> "400 " + violations;
        };

        // Then.
        assertThat(response).isEqualTo("400 [firstName: must not be blank]");
    }
}
