package edu.testing.quickcart.service;

import edu.testing.quickcart.infra.InMemoryInventory;
import edu.testing.quickcart.model.CartItem;
import edu.testing.quickcart.model.Coupon;
import edu.testing.quickcart.model.CustomerTier;
import edu.testing.quickcart.model.Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Strategy rows 10-13: how OrderService uses its collaborators (Ordering 2-5).
 * PaymentGateway is always a mock: it is an external system, and "payment was not attempted" or
 * "this amount was charged" can only be observed at that boundary. Inventory is a mock where the
 * question is which calls were made and in what order, and the real InMemoryInventory where the
 * question is what stock is left.
 */
@DisplayName("OrderService - interactions with payment and inventory")
class OrderServiceMockTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 15);
    private static final Product A = new Product("A", "Widget", new BigDecimal("10.00"));
    private static final Product B = new Product("B", "Gadget", new BigDecimal("5.00"));
    private static final List<CartItem> TWO_LINES = List.of(new CartItem(A, 2), new CartItem(B, 1));

    private PaymentGateway gateway;

    @BeforeEach
    void createGateway() {
        gateway = mock(PaymentGateway.class);
    }

    private void paymentReturns(boolean approved) {
        when(gateway.authorize(anyString(), any(BigDecimal.class))).thenReturn(approved);
    }

    private OrderResult place(InventoryService inventory, List<CartItem> items) {
        return new OrderService(new PricingService(), inventory, gateway)
                .placeOrder("C1", items, CustomerTier.STANDARD, null, "ON", DATE);
    }

    /** A mocked inventory with plenty of every product, so the stock check always passes. */
    private static InventoryService plentifulInventory() {
        InventoryService inventory = mock(InventoryService.class);
        when(inventory.available(anyString())).thenReturn(100);
        return inventory;
    }

    private static InMemoryInventory realInventory() {
        return new InMemoryInventory(Map.of("A", 5, "B", 4));
    }

    private static void assertStockUntouched(InMemoryInventory inventory) {
        assertAll(
                () -> assertEquals(5, inventory.available("A"), "stock of A"),
                () -> assertEquals(4, inventory.available("B"), "stock of B"));
    }

    @Nested
    @DisplayName("Out of stock: no payment, no reservation (Ordering 2, row 10)")
    class OutOfStock {

        @ParameterizedTest(name = "available A={0}, B={1}; ordering A=2, B=1")
        @CsvSource({
                "1, 100",   // first line short
                "100, 0",   // second line short
                "0, 0"      // everything short
        })
        @DisplayName("neither authorize() nor reserve() is called")
        void nothingCalled(int availableA, int availableB) {
            InventoryService inventory = mock(InventoryService.class);
            when(inventory.available("A")).thenReturn(availableA);
            when(inventory.available("B")).thenReturn(availableB);

            OrderResult result = place(inventory, TWO_LINES);

            assertEquals(OrderResult.Status.OUT_OF_STOCK, result.status());
            verifyNoInteractions(gateway);
            verify(inventory, never()).reserve(anyString(), anyInt());
        }
    }

    @Nested
    @DisplayName("Amount charged (Ordering 3, row 11)")
    class QuotedAmount {

        @ParameterizedTest(name = "{0} customer, {1}, coupon {2}")
        @CsvSource({
                "STANDARD, ON, 0",
                "GOLD,     BC, 0",
                "STANDARD, AB, 10.00",
                "GOLD,     ON, 10.00"
        })
        @DisplayName("authorize() is called once, for this customer and exactly the quoted total")
        void chargesQuotedTotal(CustomerTier tier, String province, BigDecimal couponAmount) {
            paymentReturns(true);
            Coupon coupon = new Coupon("SAVE", couponAmount, DATE.minusDays(1), DATE.plusDays(1));

            OrderResult result = new OrderService(new PricingService(), plentifulInventory(), gateway)
                    .placeOrder("C42", List.of(new CartItem(A, 7)), tier, coupon, province, DATE);

            ArgumentCaptor<BigDecimal> amount = ArgumentCaptor.forClass(BigDecimal.class);
            verify(gateway).authorize(eq("C42"), amount.capture());
            assertEquals(0, result.quote().total().compareTo(amount.getValue()),
                    () -> "charged " + amount.getValue() + ", quoted " + result.quote().total());
        }
    }

    @Nested
    @DisplayName("Approved payment (Ordering 4)")
    class Approved {

        @Test
        @DisplayName("order is accepted and each line is reserved once with its quantity")
        void reservesEachLine() {
            paymentReturns(true);
            InventoryService inventory = plentifulInventory();

            OrderResult result = place(inventory, TWO_LINES);

            assertEquals(OrderResult.Status.ACCEPTED, result.status());
            verify(inventory).reserve("A", 2);
            verify(inventory).reserve("B", 1);
        }

        @Test
        @Tag("defect")
        @DisplayName("authorize() happens before any reserve() (row 12)")
        void authorizeBeforeReserve() {
            paymentReturns(true);
            InventoryService inventory = plentifulInventory();

            place(inventory, TWO_LINES);

            InOrder order = inOrder(gateway, inventory);
            order.verify(gateway).authorize(eq("C1"), any(BigDecimal.class));
            order.verify(inventory).reserve("A", 2);
            order.verify(inventory).reserve("B", 1);
        }
    }

    @Nested
    @DisplayName("Declined payment (Ordering 4, 5, row 12)")
    class Declined {

        @BeforeEach
        void decline() {
            paymentReturns(false);
        }

        @Test
        @DisplayName("result is PAYMENT_DECLINED and payment was attempted once")
        void status() {
            OrderResult result = place(plentifulInventory(), TWO_LINES);

            assertEquals(OrderResult.Status.PAYMENT_DECLINED, result.status());
            verify(gateway).authorize(eq("C1"), any(BigDecimal.class));
        }

        @Test
        @Tag("defect")
        @DisplayName("reserve() is never called")
        void neverReserves() {
            InventoryService inventory = plentifulInventory();

            place(inventory, TWO_LINES);

            verify(inventory, never()).reserve(anyString(), anyInt());
        }

        @Test
        @Tag("defect")
        @DisplayName("real stock is unchanged")
        void stockUnchanged() {
            InMemoryInventory inventory = realInventory();

            place(inventory, TWO_LINES);

            assertStockUntouched(inventory);
        }
    }

    /**
     * The spec does not define what happens when the gateway throws (e.g. a timeout). Either an
     * exception or a non-accepted status is allowed here. Because authorization did not succeed,
     * Ordering 4 still forbids reserving stock.
     */
    @Nested
    @DisplayName("Gateway throws (Ordering 4, row 13)")
    class GatewayThrows {

        @BeforeEach
        void failPayment() {
            when(gateway.authorize(anyString(), any(BigDecimal.class)))
                    .thenThrow(new IllegalStateException("gateway timeout"));
        }

        /** Returns the result, or null if the gateway's exception propagated. */
        private OrderResult placeCatching(InventoryService inventory) {
            try {
                return place(inventory, TWO_LINES);
            } catch (IllegalStateException e) {
                assertEquals("gateway timeout", e.getMessage());
                return null;
            }
        }

        @Test
        @DisplayName("order is not reported as ACCEPTED")
        void notAccepted() {
            OrderResult result = placeCatching(plentifulInventory());

            if (result != null) {
                assertNotEquals(OrderResult.Status.ACCEPTED, result.status());
            }
        }

        @Test
        @Tag("defect")
        @DisplayName("reserve() is never called")
        void neverReserves() {
            InventoryService inventory = plentifulInventory();

            placeCatching(inventory);

            verify(inventory, never()).reserve(anyString(), anyInt());
        }

        @Test
        @Tag("defect")
        @DisplayName("real stock is unchanged")
        void stockUnchanged() {
            InMemoryInventory inventory = realInventory();

            placeCatching(inventory);

            assertStockUntouched(inventory);
        }
    }
}
