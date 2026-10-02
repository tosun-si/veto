package fr.groupbees.veto;

import fr.groupbees.veto.Fixtures.Address;
import fr.groupbees.veto.Fixtures.Car;
import fr.groupbees.veto.Fixtures.Driver;
import fr.groupbees.veto.Fixtures.Order;
import fr.groupbees.veto.Fixtures.OrderLine;
import fr.groupbees.veto.Fixtures.Person;
import fr.groupbees.veto.Validation.Invalid;
import fr.groupbees.veto.Validation.Valid;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static fr.groupbees.veto.Checks.between;
import static fr.groupbees.veto.Checks.length;
import static fr.groupbees.veto.Checks.matches;
import static fr.groupbees.veto.Checks.min;
import static fr.groupbees.veto.Checks.notBlank;
import static fr.groupbees.veto.Checks.notEmptyCollection;
import static fr.groupbees.veto.Checks.notNull;
import static fr.groupbees.veto.Fixtures.validAddress;
import static fr.groupbees.veto.Fixtures.validPerson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValidatorTest {

    private static final Validator<Address> ADDRESS_VALIDATOR = Validator.of(Address.class)
            .rule("street", Address::street, notBlank(), "must not be blank")
            .rule("zipCode", Address::zipCode, matches("\\d{5}"), "must have 5 digits");

    private static final Validator<Person> PERSON_VALIDATOR = Validator.of(Person.class)
            .rule("firstName", Person::firstName, notBlank(), "must not be blank")
            .rule("lastName", Person::lastName, notBlank(), "must not be blank")
            .rule("age", Person::age, between(0, 150), "must be between 0 and 150")
            .rule("address", Person::address, notNull(), "must not be null")
            .nested("address", Person::address, ADDRESS_VALIDATOR);

    private static final Validator<OrderLine> LINE_VALIDATOR = Validator.of(OrderLine.class)
            .rule("product", OrderLine::product, notBlank(), "must not be blank")
            .rule("quantity", OrderLine::quantity, min(1), "must be at least 1");

    private static List<String> messages(Validation<?> result) {
        return result.violations().stream().map(Violation::toString).toList();
    }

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
        assertThat(messages(result)).containsExactly(
                "firstName: must not be blank",
                "lastName: must not be blank",
                "age: must be between 0 and 150");
    }

    @Test
    void givenInvalidField_whenValidate_thenViolationWithTheRejectedValueAndNoCause() {
        // When.
        var result = PERSON_VALIDATOR.validate(new Person("Zlatan", "Ibrahimovic", 200, validAddress()));

        // Then.
        assertThat(result.violations()).containsExactly(new Violation("age", "must be between 0 and 150", 200, null));
        assertThat(result.violations().getFirst().failure()).isEmpty();
    }

    @Test
    void givenInvalidNestedObject_whenValidate_thenViolationsPrefixedByTheNestedPath() {
        // Given.
        var person = new Person("Zlatan", "Ibrahimovic", 45, new Address("", "7500"));

        // When.
        var result = PERSON_VALIDATOR.validate(person);

        // Then.
        assertThat(messages(result)).containsExactly(
                "address.street: must not be blank",
                "address.zipCode: must have 5 digits");
        assertThat(result.violations()).extracting(Violation::rejectedValue).containsExactly("", "7500");
    }

    @Test
    void givenNullNestedObject_whenValidate_thenOnlyTheNotNullRuleViolation() {
        // Given.
        var person = new Person("Zlatan", "Ibrahimovic", 45, null);

        // When.
        var result = PERSON_VALIDATOR.validate(person);

        // Then: the nested validator skips a null field, no NullPointerException.
        assertThat(messages(result)).containsExactly("address: must not be null");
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
                .nested("ceo", Company::ceo, PERSON_VALIDATOR);
        var company = new Company("GroupBees", new Person("Zlatan", "Ibrahimovic", 45, new Address("", "75001")));

        // When.
        var result = companyValidator.validate(company);

        // Then.
        assertThat(messages(result)).containsExactly("ceo.address.street: must not be blank");
    }

    @Test
    void givenCollectionWithInvalidElements_whenValidateEach_thenViolationsWithTheIndexOfTheElements() {
        // Given.
        var orderValidator = Validator.of(Order.class)
                .rule("lines", Order::lines, notEmptyCollection(), "must not be empty")
                .each("lines", Order::lines, LINE_VALIDATOR);
        var order = new Order("1", List.of(
                new OrderLine("Ball", 1),
                new OrderLine("", 0),
                new OrderLine("Shirt", -1)), false, null);

        // When.
        var result = orderValidator.validate(order);

        // Then.
        assertThat(messages(result)).containsExactly(
                "lines[1].product: must not be blank",
                "lines[1].quantity: must be at least 1",
                "lines[2].quantity: must be at least 1");
    }

    @Test
    void givenNullElementInCollection_whenValidateEach_thenNullViolationWithTheIndex() {
        // Given.
        var orderValidator = Validator.of(Order.class).each("lines", Order::lines, LINE_VALIDATOR);
        var order = new Order("1", Arrays.asList(new OrderLine("Ball", 1), null), false, null);

        // When.
        var result = orderValidator.validate(order);

        // Then.
        assertThat(messages(result)).containsExactly("lines[1]: must not be null");
    }

    @Test
    void givenNullCollection_whenValidateEach_thenSkipped() {
        // Given.
        var orderValidator = Validator.of(Order.class).each("lines", Order::lines, LINE_VALIDATOR);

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
                        .rule("phone", Order::phone, notBlank(), "is mandatory for an express order"));

        // When.
        var express = orderValidator.validate(new Order("1", List.of(), true, null));
        var standard = orderValidator.validate(new Order("2", List.of(), false, null));

        // Then.
        assertThat(messages(express)).containsExactly("phone: is mandatory for an express order");
        assertThat(standard.isValid()).isTrue();
    }

    @Test
    void givenConditionThrowing_whenValidate_thenViolationWithTheCauseInsteadOfSkippingTheRules() {
        // Given: a buggy condition.
        var orderValidator = Validator.of(Order.class)
                .when(order -> order.phone().startsWith("+33"), Validator.of(Order.class)
                        .rule("phone", Order::phone, matches("\\+33\\d{9}"), "must be a french number"));

        // When.
        var result = orderValidator.validate(new Order("1", List.of(), false, null));

        // Then.
        assertThat(messages(result)).containsExactly("condition could not be evaluated");
        assertThat(result.violations().getFirst().failure()).containsInstanceOf(NullPointerException.class);
    }

    @Test
    void givenRuleOnTheObject_whenValidate_thenViolationWithAnEmptyPathAndTheObjectAsRejectedValue() {
        // Given: a constraint between two fields.
        record Period(int start, int end) {
        }

        var periodValidator = Validator.of(Period.class)
                .rule(period -> period.start() <= period.end(), "start must be before end");
        var period = new Period(10, 1);

        // When.
        var result = periodValidator.validate(period);

        // Then.
        assertThat(result.violations()).containsExactly(Violation.of("", "start must be before end", period));
        assertThat(result.violations().getFirst()).hasToString("start must be before end");
    }

    @Test
    void givenPredicateThrowingOnTheValue_whenValidate_thenViolationWithTheCauseInsteadOfException() {
        // Given: a non null-safe predicate.
        var validator = Validator.of(Address.class)
                .rule("street", Address::street, street -> !street.isEmpty(), "must not be empty");

        // When.
        var result = validator.validate(new Address(null, "75001"));

        // Then: a violation, the bug of the predicate stays visible with the cause.
        assertThat(messages(result)).containsExactly("street: must not be empty");
        assertThat(result.violations().getFirst().failure()).containsInstanceOf(NullPointerException.class);
    }

    @Test
    void givenProjectionThrowing_whenValidateRuleOrNested_thenViolationWithTheCause() {
        // Given: projections reading a null address.
        var validator = Validator.of(Person.class)
                .rule("address.street", person -> person.address().street(), notBlank(), "must not be blank")
                .nested("address.zipCode", person -> person.address().zipCode(), Validator.of(String.class));

        // When.
        var result = validator.validate(new Person("Zlatan", "Ibrahimovic", 45, null));

        // Then.
        assertThat(messages(result)).containsExactly(
                "address.street: must not be blank",
                "address.zipCode: could not be read");
        assertThat(result.violations()).allSatisfy(violation ->
                assertThat(violation.failure()).containsInstanceOf(NullPointerException.class));
    }

    @Test
    void givenNullObject_whenValidate_thenNullViolation() {
        // When.
        var result = PERSON_VALIDATOR.validate(null);

        // Then.
        assertThat(messages(result)).containsExactly("must not be null");
    }

    @Test
    void givenValidator_whenAddingRules_thenTheOriginalValidatorIsUnchanged() {
        // Given.
        var base = Validator.of(Address.class)
                .rule("street", Address::street, notBlank(), "must not be blank");

        // When.
        var extended = base.rule("zipCode", Address::zipCode, matches("\\d{5}"), "must have 5 digits");

        // Then: immutable, the base validator can be shared and reused.
        var address = new Address("10 rue de Rivoli", "bad");
        assertThat(base.validate(address).isValid()).isTrue();
        assertThat(messages(extended.validate(address))).containsExactly("zipCode: must have 5 digits");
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
        var street = Validator.of(Address.class).rule("street", Address::street, notBlank(), "must not be blank");
        var zipCode = Validator.of(Address.class).rule("zipCode", Address::zipCode, notBlank(), "must not be blank");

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

    @Test
    void givenRulesWithChecks_whenValidate_thenTheDefaultMessagesOfTheChecks() {
        // Given: no message, the one of the first failing check.
        var validator = Validator.of(Person.class)
                .rule("firstName", Person::firstName, notBlank().then(length(1, 10)))
                .rule("age", Person::age, between(0, 150))
                .rule("address", Person::address, notNull());

        // When.
        var result = validator.validate(new Person("Zlatan Ibrahimovic", "Ibrahimovic", 200, null));

        // Then.
        assertThat(messages(result)).containsExactly(
                "firstName: must have between 1 and 10 characters",
                "age: must be between 0 and 150",
                "address: must not be null");
    }

    @Test
    void givenRuleWithCheckAndProjectionThrowing_whenValidate_thenTheMessageOfTheCheckWithTheCause() {
        // Given.
        var validator = Validator.of(Person.class)
                .rule("address.street", person -> person.address().street(), notBlank());

        // When.
        var result = validator.validate(new Person("Zlatan", "Ibrahimovic", 45, null));

        // Then.
        assertThat(messages(result)).containsExactly("address.street: must not be blank");
        assertThat(result.violations().getFirst().failure()).containsInstanceOf(NullPointerException.class);
    }

    @Test
    void givenCheckOnTheObject_whenValidate_thenViolationWithTheMessageOfTheCheck() {
        // Given.
        record Period(int start, int end) {
        }

        var periodValidator = Validator.of(Period.class)
                .rule(Check.of(period -> period.start() <= period.end(), "start must be before end"));

        // When.
        var result = periodValidator.validate(new Period(10, 1));

        // Then.
        assertThat(messages(result)).containsExactly("start must be before end");
    }

    @Test
    void givenInlineRulesForNestedAndEach_whenValidate_thenSameResultAsSeparateValidators() {
        // Given: the rules of the address and of each car written inline, in the fluent chain.
        var inline = Validator.of(Driver.class)
                .rule("name", Driver::name, notBlank())
                .nested("address", Driver::address, address -> address
                        .rule("street", Address::street, notBlank()))
                .each("cars", Driver::cars, car -> car
                        .rule("brand", Car::brand, notBlank())
                        .rule("year", Car::year, min(1950)));

        var separate = Validator.of(Driver.class)
                .rule("name", Driver::name, notBlank())
                .nested("address", Driver::address, Validator.of(Address.class)
                        .rule("street", Address::street, notBlank()))
                .each("cars", Driver::cars, Validator.of(Car.class)
                        .rule("brand", Car::brand, notBlank())
                        .rule("year", Car::year, min(1950)));

        var driver = new Driver("Zlatan", new Address("", "75001"), List.of(
                new Car("Ferrari", 2020),
                new Car("", 1900)));

        // When.
        var inlineResult = inline.validate(driver);
        var separateResult = separate.validate(driver);

        // Then.
        assertThat(messages(inlineResult)).containsExactly(
                "address.street: must not be blank",
                "cars[1].brand: must not be blank",
                "cars[1].year: must be greater than or equal to 1950");
        assertThat(inlineResult.violations()).isEqualTo(separateResult.violations());
    }

    @Test
    void givenInlineRulesReturningNull_whenDefiningTheValidator_thenNullPointerException() {
        org.assertj.core.api.Assertions.assertThatNullPointerException()
                .isThrownBy(() -> Validator.of(Driver.class).each("cars", Driver::cars, car -> null))
                .withMessage("the inline rules must return a validator");
    }

    @Test
    void givenValidObject_whenRequire_thenTheSameObject() {
        // Given.
        var person = validPerson();

        // When / Then.
        assertThat(PERSON_VALIDATOR.require(person)).isSameAs(person);
    }

    @Test
    void givenInvalidObject_whenRequire_thenValidationExceptionWithAllTheViolations() {
        // Given.
        var person = new Person("", "", 45, validAddress());

        // When / Then.
        assertThatThrownBy(() -> PERSON_VALIDATOR.require(person))
                .isInstanceOfSatisfying(ValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::path).containsExactly("firstName", "lastName"));
    }
}
