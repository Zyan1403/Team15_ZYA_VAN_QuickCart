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
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Ordering rules 1-5 from PROJECT_SPECIFICATION.md.
 * Real PricingService and InMemoryInventory; PaymentGateway is a Mockito mock.
 */
@DisplayName("OrderService - quantities and inventory")
class OrderServiceInventoryTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 15);
    private static final Product A = new Product("A", "Widget", new BigDecimal("10.00"));
    private static final Product B = new Product("B", "Gadget", new BigDecimal("5.00"));

    private static PaymentGateway gateway(boolean approves) {
        PaymentGateway g = mock(PaymentGateway.class);
        when(g.authorize(anyString(), any(BigDecimal.class))).thenReturn(approves);
        return g;
    }

    private static OrderResult place(InventoryService inventory, PaymentGateway gateway, List<CartItem> items) {
        return new OrderService(new PricingService(), inventory, gateway)
                .placeOrder("C1", items, CustomerTier.STANDARD, null, "ON", DATE);
    }

    @Nested
    @DisplayName("Stock sufficiency (Ordering 1)")
    class StockSufficiency {

        @ParameterizedTest(name = "stock 5, ask {0} -> {1}, stock left {2}")
        @CsvSource({
                "4, ACCEPTED,     1",
                "6, OUT_OF_STOCK, 5"
        })
        @DisplayName("order against stock of 5")
        void stockBoundary(int qty, OrderResult.Status expected, int stockLeft) {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", 5));
            OrderResult r = place(inv, gateway(true), List.of(new CartItem(A, qty)));
            assertAll(
                    () -> assertEquals(expected, r.status()),
                    () -> assertEquals(stockLeft, inv.available("A")));
        }

        @Test
        @Tag("defect")
        @DisplayName("ordering exactly the available quantity is accepted")
        void exactlyAvailable() {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", 5));
            OrderResult r = place(inv, gateway(true), List.of(new CartItem(A, 5)));
            assertAll(
                    () -> assertEquals(OrderResult.Status.ACCEPTED, r.status()),
                    () -> assertEquals(0, inv.available("A")));
        }

        @Test
        @DisplayName("product with no inventory record is out of stock")
        void unknownProduct() {
            OrderResult r = place(new InMemoryInventory(Map.of()), gateway(true), List.of(new CartItem(A, 1)));
            assertEquals(OrderResult.Status.OUT_OF_STOCK, r.status());
        }

        @Test
        @Tag("defect")
        @DisplayName("same product on two lines is checked against total stock (5 in stock, 3 + 3 asked)")
        void sameProductTwoLines() {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", 5));
            PaymentGateway g = gateway(true);
            OrderResult r = place(inv, g, List.of(new CartItem(A, 3), new CartItem(A, 3)));
            assertAll(
                    () -> assertEquals(OrderResult.Status.OUT_OF_STOCK, r.status()),
                    () -> assertEquals(5, inv.available("A")),
                    () -> verify(g, never()).authorize(anyString(), any()));
        }
    }

    @Nested
    @DisplayName("Out of stock has no side effects (Ordering 2)")
    class OutOfStock {

        @Test
        @DisplayName("payment is not attempted")
        void noPayment() {
            PaymentGateway g = gateway(true);
            place(new InMemoryInventory(Map.of("A", 5)), g, List.of(new CartItem(A, 6)));
            verify(g, never()).authorize(anyString(), any());
        }

        @Test
        @DisplayName("stock of the in-stock item is unchanged when another item is short")
        void otherItemsUnchanged() {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", 5, "B", 1));
            OrderResult r = place(inv, gateway(true), List.of(new CartItem(A, 2), new CartItem(B, 3)));
            assertAll(
                    () -> assertEquals(OrderResult.Status.OUT_OF_STOCK, r.status()),
                    () -> assertEquals(5, inv.available("A")),
                    () -> assertEquals(1, inv.available("B")));
        }
    }

    @Nested
    @DisplayName("Payment (Ordering 3, 4, 5)")
    class Payment {

        @Test
        @DisplayName("payment is authorized for exactly the quoted total")
        void chargesQuotedTotal() {
            PaymentGateway g = gateway(true);
            OrderResult r = place(new InMemoryInventory(Map.of("A", 5)), g, List.of(new CartItem(A, 2)));
            verify(g).authorize(eq("C1"), eq(r.quote().total()));
        }

        @Test
        @Tag("defect")
        @DisplayName("inventory is reserved only after payment is authorized")
        void reserveAfterPayment() {
            InventoryService inv = mock(InventoryService.class);
            when(inv.available(anyString())).thenReturn(100);
            PaymentGateway g = gateway(true);
            place(inv, g, List.of(new CartItem(A, 2)));
            InOrder order = inOrder(g, inv);
            order.verify(g).authorize(anyString(), any());
            order.verify(inv).reserve(anyString(), anyInt());
        }

        @Test
        @DisplayName("declined payment returns PAYMENT_DECLINED")
        void declinedStatus() {
            OrderResult r = place(new InMemoryInventory(Map.of("A", 5)), gateway(false), List.of(new CartItem(A, 2)));
            assertEquals(OrderResult.Status.PAYMENT_DECLINED, r.status());
        }

        @Test
        @Tag("defect")
        @DisplayName("declined payment leaves inventory unchanged")
        void declinedKeepsStock() {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", 5));
            place(inv, gateway(false), List.of(new CartItem(A, 2)));
            assertEquals(5, inv.available("A"));
        }
    }

    /**
     * Strategy row 13: the gateway throws (e.g. timeout) instead of returning true/false.
     * The spec does not define this case, so the expectations come from Ordering 4:
     * inventory is reserved only after authorization *succeeds*, and a throw is not a success.
     */
    @Nested
    @DisplayName("Payment gateway throws (Ordering 4, strategy row 13)")
    class GatewayThrows {

        private PaymentGateway throwingGateway() {
            PaymentGateway g = mock(PaymentGateway.class);
            when(g.authorize(anyString(), any(BigDecimal.class))).thenThrow(new IllegalStateException("gateway timeout"));
            return g;
        }

        /** Places the order; returns the result, or null if the gateway's exception propagated. */
        private OrderResult placeCatching(InventoryService inv, List<CartItem> items) {
            try {
                return place(inv, throwingGateway(), items);
            } catch (IllegalStateException e) {
                return null;
            }
        }

        @Test
        @DisplayName("order is not reported as ACCEPTED")
        void notAccepted() {
            OrderResult r = placeCatching(new InMemoryInventory(Map.of("A", 5)), List.of(new CartItem(A, 2)));
            // Spec does not say whether the error propagates or becomes a status; either is fine,
            // but an unauthorized order must never be ACCEPTED.
            if (r != null) {
                assertNotEquals(OrderResult.Status.ACCEPTED, r.status());
            }
        }

        @Test
        @Tag("defect")
        @DisplayName("stock is unchanged after the gateway throws")
        void stockUnchanged() {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", 5));
            placeCatching(inv, List.of(new CartItem(A, 2)));
            assertEquals(5, inv.available("A"));
        }

        @Test
        @Tag("defect")
        @DisplayName("no item in a multi-item cart is partially reserved after the gateway throws")
        void noPartialReservation() {
            InMemoryInventory inv = new InMemoryInventory(Map.of("A", 5, "B", 4));
            placeCatching(inv, List.of(new CartItem(A, 2), new CartItem(B, 1)));
            assertAll(
                    () -> assertEquals(5, inv.available("A")),
                    () -> assertEquals(4, inv.available("B")));
        }
    }
}
