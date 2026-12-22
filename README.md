# Veto

[![CI](https://github.com/tosun-si/veto/actions/workflows/ci.yml/badge.svg)](https://github.com/tosun-si/veto/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/fr.groupbees/veto)](https://central.sonatype.com/artifact/fr.groupbees/veto)
[![Java 17+](https://img.shields.io/badge/Java-17%2B-blue)](#installation)
[![License](https://img.shields.io/github/license/tosun-si/veto)](LICENSE)

**Immutable and composable validation for Java 17+, without dependencies.**

Veto validates your objects with a fluent chain of rules built on plain `java.util.function.Predicate`s. All the
rules are evaluated and every violation is returned, with the path of the invalid field. The result is a sealed
type: handle it with `fold`, or with pattern matching on Java 21+.

```java
static final Validator<Person> PERSON = Validator.of(Person.class)
        .rule("firstName", Person::firstName, notBlank().then(length(1, 50)))
        .rule("age", Person::age, age -> age >= 18, "must be an adult")
        .nested("address", Person::address, address -> address
                .rule("street", Address::street, notBlank())
                .rule("zipCode", Address::zipCode, matches("\\d{5}")))
        .each("cars", Person::cars, car -> car
                .rule("brand", Car::brand, notBlank()));

switch (PERSON.validate(person)) {                          // Java 21+
    case Valid<Person>(var valid) -> save(valid);
    case Invalid<Person>(var violations) -> badRequest(violations);
}
// Java 17: PERSON.validate(person).fold(violations -> badRequest(violations), valid -> save(valid));
// [age: must be an adult, address.zipCode: must match \d{5}, cars[1].brand: must not be blank]
```

## Origin

Veto started from a functional `Validator` that [Rémi Forax](https://github.com/forax) showed at the Paris JUG: a
fluent chain of `validate(projection, predicate, message)` calls, accumulating the error messages. Veto keeps that
style and builds on it: immutable and reusable validators, nested objects and collections with paths, default
messages, a sealed result and pattern matching.

## Installation

Java 17 or later. No runtime dependency. The pattern matching on the result needs Java 21+.

```xml
<dependency>
    <groupId>fr.groupbees</groupId>
    <artifactId>veto</artifactId>
    <version>0.1.0</version>
</dependency>
```

Veto is a JPMS module: `requires fr.groupbees.veto;`.

## Rules

A rule applies a predicate on a field, given by its path and a projection:

```java
Validator.of(Person.class)
        // A check: the message is the default one of the check.
        .rule("lastName", Person::lastName, notBlank())
        // Your own predicate: the message is required.
        .rule("age", Person::age, age -> age >= 18, "must be an adult")
        // A rule on the object itself, for the constraints between fields: the path is empty.
        .rule(person -> !person.firstName().equals(person.lastName()), "first and last names must differ");
```

All the rules are evaluated, in order. The violations are accumulated: the validation doesn't stop at the first one.

## Checks

A `Check` is a predicate with its default message. The built-in checks are in `Checks`, and they're all null-safe:
a null value never passes, except for `isNull()`.

| Check                                                    | Default message                                |
|----------------------------------------------------------|------------------------------------------------|
| `notNull()`, `isNull()`                                  | must not be null / must be null                |
| `notEmpty()`, `notBlank()`                               | must not be empty / must not be blank          |
| `length(min, max)`                                       | must have between min and max characters       |
| `matches(regex)`                                         | must match regex                               |
| `notEmptyCollection()`, `size(min, max)`                 | must not be empty / must have between min and max elements |
| `min(value)`, `max(value)`, `between(min, max)`          | must be greater than or equal to... / ...      |

Create your own checks with `Check.of`, and chain them with `then`: they're evaluated in order, and the message is
the one of the first failing check.

```java
static final Check<String> NO_DIGIT = Check.of(s -> s.chars().noneMatch(Character::isDigit), "must not contain digits");

.rule("firstName", Person::firstName, notBlank().then(NO_DIGIT).then(length(1, 50)))
.rule("code", Product::code, notBlank().then(length(3, 3)).withMessage("must have 3 characters"))
```

A check is also a `Predicate`: combine it with your own predicates using `and`, `or`, `Predicate.not`, or
`Checks.all(...)` / `Checks.any(...)` to mix predicates of different types. The result is a plain predicate, the rule
then needs a message:

```java
.rule("firstName", Person::firstName, all(notBlank(), not(String::isEmpty), s -> s.length() < 50), "1 to 50 letters")
.rule("zipCode", Address::zipCode, any(matches("\\d{5}"), matches("\\d{4}")), "must be a french or belgian zip code")
```

## Nested objects and collections

`nested` validates a field with the rules of its type, `each` validates each element of a collection. The paths of
the violations are prefixed: `address.street`, `cars[1].brand`.

The rules can be written inline, or in a separate validator to be reused and tested on their own:

```java
static final Validator<Car> CAR = Validator.of(Car.class)
        .rule("brand", Car::brand, notBlank())
        .rule("year", Car::year, min(1950));

Validator.of(Person.class)
        .nested("address", Person::address, address -> address
                .rule("street", Address::street, notBlank()))
        .each("cars", Person::cars, CAR);
```

A null nested object or collection is skipped: add a `notNull()` rule when it's mandatory. A null element of a
collection is a violation.

## Conditional rules and composition

```java
static final Validator<Order> ORDER = Validator.of(Order.class)
        .rule("lines", Order::lines, notEmptyCollection())
        .when(Order::express, Validator.of(Order.class)
                .rule("phone", Order::phone, notBlank().withMessage("is mandatory for an express order")));

// The rules of both validators.
Validator<Order> strict = ORDER.and(EXTRA_RULES);
```

## Immutability

Each method of a validator returns a new validator: the original one is never modified. A validator can be a
`static final` constant, shared between threads and requests, and reused in other validators.

## The result

`validate` returns a `Validation<T>`: `Valid<T>(value)` or `Invalid<T>(violations)`, both records of a sealed
interface.

```java
Validation<Person> result = PERSON.validate(person);

result.isValid();
result.violations();                                   // empty when valid
result.map(Person::id);                                // Validation<Long>
result.fold(violations -> badRequest(violations), person -> created(person));
result.getOrElseThrow();                               // the value, or a ValidationException with all the violations
```

On Java 21+, a `switch` on the result must handle both cases: forgetting `Invalid` is a compilation error ("the switch expression
does not cover all possible input values"), not a bug found in production. No checked exception is involved.

`Validation.combine` accumulates the violations of independent validations and builds a value only when all of them
are valid, the applicative style:

```java
Validation<Address> address = Validation.combine(
        STREET.validate(street),
        ZIP_CODE.validate(zipCode),
        Address::new);
```

`Validation.sequence` turns a list of validations into a validation of the list, with the violations of all the
invalid ones:

```java
Validation<List<Person>> people = Validation.sequence(rows.stream().map(PERSON::validate).toList());
```

## Require: validate or throw

`require` returns the value when valid and throws a `ValidationException` with the violations otherwise, for the
places where an invalid value must stop the processing.

```java
var person = PERSON.require(request.person());
```

In the compact constructor of a record, a check makes the invalid instances impossible to build. The value keeps its
type:

```java
record Email(String value) {
    Email {
        value = notBlank().then(EMAIL_FORMAT).require("value", value.strip());
    }
}
```

## Violations

A `Violation` has:

- the `path` of the invalid field, empty for the object itself;
- the `message`, that can also be a key for your translations;
- the `rejectedValue`, kept out of `toString()` so sensitive values don't end up in the logs;
- the `cause`, when the rule threw an exception instead of returning false.

The validation never throws because of the validated object. A predicate or a projection throwing, on a null field
for example, gives a violation, with the exception as `cause` so a bug in a rule stays visible.

## Veto, YAVI and Bean Validation

- **[Bean Validation](https://beanvalidation.org/)** (Hibernate Validator) is the standard, with annotations and
  integrated in Spring and Quarkus. Choose it for its ecosystem.
- **[YAVI](https://github.com/making/yavi)** is a mature functional validator, broader than Veto: i18n messages,
  arguments validation, Kotlin DSL, Spring integration. Choose it if you need these features today.
- **Veto** makes different choices:
  - built for modern Java: records and a sealed result, with pattern matching on Java 21+, so a `switch` on the
    result that forgets a case doesn't compile;
  - the extension point is a plain `Predicate`: your own predicates are first class, there is no constraint DSL to
    learn;
  - a small API, readable in a few minutes, and no dependency.

## License

[Apache License 2.0](LICENSE)
