package edu.testing.quickcart.service;

import edu.testing.quickcart.model.CartItem;
import edu.testing.quickcart.model.Coupon;
import edu.testing.quickcart.model.CustomerTier;
import edu.testing.quickcart.model.OrderQuote;
import edu.testing.quickcart.model.Product;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.Tag;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Property-based tests for the pricing invariants (strategy row 7, spec Pricing 5-8).
 * Each property holds for any valid cart, tier, province and coupon, so the inputs are generated.
 * Expected values come from the spec, never from the implementation.
 * Properties tagged "defect" fail against the current code (jqwik's own @Tag, which the
 * surefire excludedGroups filter honours for the jqwik engine).
 */
@Label("PricingService properties")
class PricingPropertiesTest {

    private static final LocalDate ORDER_DATE = LocalDate.of(2026, 11, 15);
    private static final BigDecimal SHIPPING = new BigDecimal("8.99");
    private static final BigDecimal HUNDRED = new BigDecimal("100.00");
    private static final Map<String, BigDecimal> TAX_RATES = Map.of(
            "ON", new BigDecimal("0.13"),
            "BC", new BigDecimal("0.12"),
            "AB", new BigDecimal("0.05"));

    private final PricingService pricing = new PricingService();

    /** A generated order: everything quote() needs. */
    record Order(List<CartItem> items, CustomerTier tier, Coupon coupon, String province) {
        OrderQuote quote(PricingService pricing) {
            return pricing.quote(items, tier, coupon, province, ORDER_DATE);
        }
    }

    // ---------- generators ----------

    private static Arbitrary<BigDecimal> money(int maxCents) {
        return Arbitraries.integers().between(0, maxCents).map(cents -> BigDecimal.valueOf(cents, 2));
    }

    private static Arbitrary<CartItem> cartItems() {
        // Quantities 1-25 cross the bulk boundary at 10; prices up to $200.00 cross the $50 and $100 thresholds.
        return Combinators.combine(money(20_000), Arbitraries.integers().between(1, 25))
                .as((price, qty) -> new CartItem(new Product("P", "Item", price), qty));
    }

    /** Coupons active on ORDER_DATE (strictly inside the window, so the date defect does not matter here). */
    private static Arbitrary<Coupon> coupons() {
        return money(30_000).map(amount -> new Coupon("SAVE", amount,
                ORDER_DATE.minusDays(5), ORDER_DATE.plusDays(5)));
    }

    private static Arbitrary<String> provinces() {
        return Arbitraries.of("ON", "BC", "AB");
    }

    @Provide
    Arbitrary<Order> orders() {
        // Coupon amounts up to $300 can exceed the merchandise, to exercise the $0 floor.
        return Combinators.combine(
                        cartItems().list().ofMinSize(1).ofMaxSize(5),
                        Arbitraries.of(CustomerTier.class),
                        coupons().injectNull(0.3),
                        provinces())
                .as(Order::new);
    }

    /** STANDARD carts with no coupon whose line prices (qty 1, no discounts) add up to exactly $100.00. */
    @Provide
    Arbitrary<Order> ordersOfExactlyHundred() {
        Arbitrary<List<Integer>> cuts = Arbitraries.integers().between(1, 9_999).set().ofMaxSize(4)
                .map(set -> set.stream().sorted().toList());
        return Combinators.combine(cuts, provinces()).as((sortedCuts, province) -> {
            List<CartItem> items = new ArrayList<>();
            int previous = 0;
            for (int cut : sortedCuts) {
                items.add(new CartItem(new Product("P", "Item", BigDecimal.valueOf(cut - previous, 2)), 1));
                previous = cut;
            }
            items.add(new CartItem(new Product("P", "Item", BigDecimal.valueOf(10_000 - previous, 2)), 1));
            return new Order(items, CustomerTier.STANDARD, null, province);
        });
    }

    private static void assertMoney(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual), () -> "expected " + expected + " but was " + actual);
    }

    // ---------- properties that hold (default suite) ----------

    @Property
    @Label("discounted merchandise is never negative (Pricing 5)")
    void merchandiseNeverNegative(@ForAll("orders") Order order) {
        OrderQuote q = order.quote(pricing);
        assertTrue(q.merchandise().signum() >= 0, () -> "merchandise was " + q.merchandise());
    }

    /**
     * Shipping is $8.99 below $100.00 and free above it (Pricing 6).
     * Orders whose merchandise is exactly $100.00 are left to exactlyHundredShipsFree,
     * which is tagged "defect".
     */
    @Property
    @Label("shipping is 8.99 below $100.00 and free above (Pricing 6)")
    void shippingFlatOrFree(@ForAll("orders") Order order) {
        OrderQuote q = order.quote(pricing);
        Assume.that(q.merchandise().compareTo(HUNDRED) != 0);

        BigDecimal expected = q.merchandise().compareTo(HUNDRED) > 0 ? BigDecimal.ZERO : SHIPPING;
        assertMoney(expected, q.shipping());
    }

    @Property
    @Label("total equals merchandise + shipping + tax (Pricing 8)")
    void totalIsSumOfParts(@ForAll("orders") Order order) {
        OrderQuote q = order.quote(pricing);
        assertMoney(q.merchandise().add(q.shipping()).add(q.tax()), q.total());
    }

    // ---------- properties that reveal defects ----------

    @Property
    @Tag("defect")
    @Label("tax is HALF_UP of (merchandise + shipping) x rate (Pricing 7, 8)")
    void taxOnMerchandisePlusShipping(@ForAll("orders") Order order) {
        OrderQuote q = order.quote(pricing);
        BigDecimal expected = q.merchandise().add(q.shipping())
                .multiply(TAX_RATES.get(order.province()))
                .setScale(2, RoundingMode.HALF_UP);
        assertMoney(expected, q.tax());
    }

    @Property
    @Tag("defect")
    @Label("merchandise of exactly $100.00 ships free (Pricing 6)")
    void exactlyHundredShipsFree(@ForAll("ordersOfExactlyHundred") Order order) {
        OrderQuote q = order.quote(pricing);
        assertMoney(HUNDRED, q.merchandise());
        assertMoney(BigDecimal.ZERO, q.shipping());
    }
}
