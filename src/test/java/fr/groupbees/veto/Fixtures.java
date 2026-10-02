package fr.groupbees.veto;

import java.util.List;

final class Fixtures {

    private Fixtures() {
    }

    record Address(String street, String zipCode) {
    }

    record Person(String firstName, String lastName, int age, Address address) {
    }

    record Car(String brand, int year) {
    }

    record Driver(String name, Address address, List<Car> cars) {
    }

    record OrderLine(String product, int quantity) {
    }

    record Order(String id, List<OrderLine> lines, boolean express, String phone) {
    }

    static Address validAddress() {
        return new Address("10 rue de Rivoli", "75001");
    }

    static Person validPerson() {
        return new Person("Zlatan", "Ibrahimovic", 45, validAddress());
    }
}
