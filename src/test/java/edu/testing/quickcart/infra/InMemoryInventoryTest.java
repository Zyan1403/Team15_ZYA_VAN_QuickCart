package edu.testing.quickcart.infra;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("InMemoryInventory (Ordering 1)")
class InMemoryInventoryTest {

    private static InMemoryInventory stockOf(int qty) {
        return new InMemoryInventory(Map.of("A", qty));
    }

    @Test
    @DisplayName("reserving part of the stock reduces it")
    void reservePart() {
        InMemoryInventory inv = stockOf(5);
        inv.reserve("A", 2);
        assertEquals(3, inv.available("A"));
    }

    @Test
    @DisplayName("reserving exactly the available quantity is allowed")
    void reserveExactly() {
        InMemoryInventory inv = stockOf(5);
        inv.reserve("A", 5);
        assertEquals(0, inv.available("A"));
    }

    @Test
    @DisplayName("reserving more than available is rejected and stock is unchanged")
    void reserveTooMany() {
        InMemoryInventory inv = stockOf(5);
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> inv.reserve("A", 6)),
                () -> assertEquals(5, inv.available("A")));
    }

    @ParameterizedTest(name = "reserve {0} is rejected")
    @ValueSource(ints = {0, -1})
    @DisplayName("non-positive reservation is rejected")
    void reserveNonPositive(int qty) {
        assertThrows(IllegalArgumentException.class, () -> stockOf(5).reserve("A", qty));
    }

    @Test
    @DisplayName("unknown product has 0 available")
    void unknownProduct() {
        assertEquals(0, stockOf(5).available("X"));
    }
}
