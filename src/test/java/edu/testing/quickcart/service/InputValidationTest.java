package edu.testing.quickcart.service;

import edu.testing.quickcart.model.CartItem;
import edu.testing.quickcart.model.CustomerTier;
import edu.testing.quickcart.model.Product;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Input constraints from PROJECT_SPECIFICATION.md ("Input constraints"). */
@DisplayName("Input validation")
class InputValidationTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 15);

    private final PricingService pricing = new PricingService();

    private static Product product(String price) {
        return new Product("P1", "Item", new BigDecimal(price));
    }

    private static List<CartItem> oneItemCart() {
        return List.of(new CartItem(product("10.00"), 1));
    }

    @Nested
    @DisplayName("Cart")
    class Cart {
        @Test
        @DisplayName("empty cart is rejected")
        void emptyCart() {
            assertThrows(IllegalArgumentException.class,
                    () -> pricing.quote(List.of(), CustomerTier.STANDARD, null, "ON", DATE));
        }
    }

    @Nested
    @DisplayName("Quantity")
    class Quantity {
        @ParameterizedTest(name = "quantity {0} is rejected")
        @ValueSource(ints = {0, -1})
        @DisplayName("non-positive quantity is rejected")
        void nonPositive(int qty) {
            assertThrows(IllegalArgumentException.class, () -> new CartItem(product("10.00"), qty));
        }

        @Test
        @DisplayName("quantity 1 is accepted")
        void one() {
            assertDoesNotThrow(() -> new CartItem(product("10.00"), 1));
        }
    }

    @Nested
    @DisplayName("Price")
    class Price {
        @Test
        @DisplayName("negative price is rejected")
        void negative() {
            assertThrows(IllegalArgumentException.class, () -> product("-0.01"));
        }

        @Test
        @DisplayName("zero price is accepted")
        void zero() {
            assertDoesNotThrow(() -> product("0.00"));
        }
    }

    @Nested
    @DisplayName("Province")
    class Province {
        @ParameterizedTest(name = "province \"{0}\" is rejected")
        @ValueSource(strings = {"QC", ""})
        @DisplayName("unsupported province is rejected")
        void unsupported(String province) {
            assertThrows(IllegalArgumentException.class,
                    () -> pricing.quote(oneItemCart(), CustomerTier.STANDARD, null, province, DATE));
        }
    }

    /** The spec does not say which exception a null should raise, only that it must be rejected. */
    @Nested
    @DisplayName("Null inputs")
    class Nulls {
        @Test
        @DisplayName("null cart is rejected")
        void nullCart() {
            assertThrows(RuntimeException.class, () -> pricing.quote(null, CustomerTier.STANDARD, null, "ON", DATE));
        }

        @Test
        @DisplayName("null tier is rejected")
        void nullTier() {
            assertThrows(RuntimeException.class, () -> pricing.quote(oneItemCart(), null, null, "ON", DATE));
        }

        @Test
        @DisplayName("null province is rejected")
        void nullProvince() {
            assertThrows(RuntimeException.class,
                    () -> pricing.quote(oneItemCart(), CustomerTier.STANDARD, null, null, DATE));
        }

        @Test
        @DisplayName("null order date is rejected")
        void nullDate() {
            assertThrows(RuntimeException.class,
                    () -> pricing.quote(oneItemCart(), CustomerTier.STANDARD, null, "ON", null));
        }
    }
}
