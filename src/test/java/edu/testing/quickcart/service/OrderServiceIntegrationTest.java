package edu.testing.quickcart.service;

import edu.testing.quickcart.infra.InMemoryInventory;
import edu.testing.quickcart.model.CartItem;
import edu.testing.quickcart.model.CustomerTier;
import edu.testing.quickcart.model.Product;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Strategy row 9: stock sufficiency (Ordering 1), plus the "inventory must not change" half of Ordering 2.
 * OrderService is wired to the real PricingService and the real InMemoryInventory, and the oracle is the
 * returned status together with the stock left afterwards. PaymentGateway is an external system, so it is
 * replaced by a stub that always approves; interactions with it are tested separately.
 */
@DisplayName("OrderService integration - stock sufficiency")
class OrderServiceIntegrationTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 15);
    private static final Product A = new Product("A", "Widget", new BigDecimal("10.00"));
    private static final Product B = new Product("B", "Gadget", new BigDecimal("5.00"));
    private static final Product C = new Product("C", "Doohickey", new BigDecimal("2.50"));

    private static OrderResult place(InMemoryInventory inventory, CartItem... items) {
        PaymentGateway approving = (customerId, amount) -> true;
        return new OrderService(new PricingService(), inventory, approving)
                .placeOrder("C1", List.of(items), CustomerTier.STANDARD, null, "ON", DATE);
    }

    private static CartItem line(Product product, int quantity) {
        return new CartItem(product, quantity);
    }

    private static void assertOutcome(OrderResult result, OrderResult.Status expected,
                                      InMemoryInventory inventory, Map<String, Integer> stockLeft) {
        assertAll(
                () -> assertEquals(expected, result.status(), "status"),
                () -> stockLeft.forEach((id, qty) ->
                        assertEquals(qty, inventory.available(id), "stock left of " + id)));
    }

    @Nested
    @DisplayName("Single line: boundary on requested quantity vs stock")
    class SingleLine {

        @ParameterizedTest(name = "stock {0}, ask {1} -> {2}, stock left {3}")
        @CsvSource({
                "5, 1, ACCEPTED,     4",
                "5, 4, ACCEPTED,     1",   // stock - 1
                "5, 6, OUT_OF_STOCK, 5",   // stock + 1
                "0, 1, OUT_OF_STOCK, 0"    // sold out
        })
        @DisplayName("below and above the stock level")
        void belowAndAbove(int stock, int asked, OrderResult.Status expected, int left) {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", stock));
            OrderResult r = place(inv, line(A, asked));
            assertOutcome(r, expected, inv, Map.of("A", left));
        }

        @ParameterizedTest(name = "stock {0}, ask {0} -> ACCEPTED, stock left 0")
        @CsvSource({"1", "5"})
        @Tag("defect")
        @DisplayName("exactly the available quantity is accepted")
        void exactlyAvailable(int stock) {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", stock));
            OrderResult r = place(inv, line(A, stock));
            assertOutcome(r, OrderResult.Status.ACCEPTED, inv, Map.of("A", 0));
        }

        @Test
        @DisplayName("product with no inventory record is out of stock")
        void unknownProduct() {
            InMemoryInventory inv = new InMemoryInventory(Map.of("B", 5));
            OrderResult r = place(inv, line(A, 1));
            assertOutcome(r, OrderResult.Status.OUT_OF_STOCK, inv, Map.of("A", 0, "B", 5));
        }
    }

    @Nested
    @DisplayName("Multi-item cart: every line needs enough stock")
    class MultiItemCart {

        private InMemoryInventory stocked() {
            return new InMemoryInventory(Map.of("A", 5, "B", 4, "C", 3));
        }

        @Test
        @DisplayName("all lines below stock: accepted, each product reduced by its own quantity")
        void allSufficient() {
            InMemoryInventory inv = stocked();
            OrderResult r = place(inv, line(A, 3), line(B, 2), line(C, 1));
            assertOutcome(r, OrderResult.Status.ACCEPTED, inv, Map.of("A", 2, "B", 2, "C", 2));
        }

        @ParameterizedTest(name = "ask A={0}, B={1}, C={2}")
        @CsvSource({
                "6, 1, 1",   // first line short
                "1, 5, 1",   // middle line short
                "1, 1, 4"    // last line short
        })
        @DisplayName("one short line rejects the whole order and no stock changes")
        void oneLineShort(int a, int b, int c) {
            InMemoryInventory inv = stocked();
            OrderResult r = place(inv, line(A, a), line(B, b), line(C, c));
            assertOutcome(r, OrderResult.Status.OUT_OF_STOCK, inv, Map.of("A", 5, "B", 4, "C", 3));
        }

        @Test
        @Tag("defect")
        @DisplayName("one line asking exactly its stock does not block the order")
        void oneLineExactlyAvailable() {
            InMemoryInventory inv = stocked();
            OrderResult r = place(inv, line(A, 2), line(B, 4), line(C, 1));
            assertOutcome(r, OrderResult.Status.ACCEPTED, inv, Map.of("A", 3, "B", 0, "C", 2));
        }
    }

    /**
     * The spec does not say whether stock is checked per line or per product. These tests assume per
     * product: an order is only sufficiently stocked if the summed quantity can actually be supplied.
     */
    @Nested
    @DisplayName("Same product on two lines")
    class SameProductTwoLines {

        @ParameterizedTest(name = "stock 5, ask {0} + {1} -> ACCEPTED, stock left {2}")
        @CsvSource({
                "2, 2, 1",   // total = stock - 1
                "2, 3, 0"    // total = stock
        })
        @DisplayName("total within stock is accepted and both lines are deducted")
        void totalWithinStock(int first, int second, int left) {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", 5));
            OrderResult r = place(inv, line(A, first), line(A, second));
            assertOutcome(r, OrderResult.Status.ACCEPTED, inv, Map.of("A", left));
        }

        @ParameterizedTest(name = "stock 5, ask {0} + {1} -> OUT_OF_STOCK, stock left 5")
        @CsvSource({
                "3, 3",
                "4, 2"
        })
        @Tag("defect")
        @DisplayName("total above stock is out of stock, even though each line fits on its own")
        void totalAboveStock(int first, int second) {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", 5));
            OrderResult r = place(inv, line(A, first), line(A, second));
            assertOutcome(r, OrderResult.Status.OUT_OF_STOCK, inv, Map.of("A", 5));
        }
    }
}
