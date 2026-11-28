package edu.testing.quickcart.service;

import edu.testing.quickcart.model.CartItem;
import edu.testing.quickcart.model.Coupon;
import edu.testing.quickcart.model.CustomerTier;
import edu.testing.quickcart.model.OrderQuote;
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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Pricing tests. Every expected value is hand-computed from PROJECT_SPECIFICATION.md
 * (Pricing rules 1-8), never copied from the implementation.
 * Tests tagged "defect" fail against the current code because the code disagrees with the spec.
 */
@DisplayName("PricingService")
class PricingServiceTest {

    private static final LocalDate ORDER_DATE = LocalDate.of(2026, 11, 15);
    private static final LocalDate COUPON_START = LocalDate.of(2026, 11, 10);
    private static final LocalDate COUPON_END = LocalDate.of(2026, 11, 20);

    private final PricingService pricing = new PricingService();

    // ---------- helpers (stateless) ----------

    private static CartItem item(String unitPrice, int quantity) {
        return new CartItem(new Product("P-" + unitPrice, "Item", new BigDecimal(unitPrice)), quantity);
    }

    private static Coupon coupon(String amountOff) {
        return new Coupon("SAVE", new BigDecimal(amountOff), COUPON_START, COUPON_END);
    }

    private OrderQuote quote(List<CartItem> items, CustomerTier tier, Coupon coupon, String province, LocalDate date) {
        return pricing.quote(items, tier, coupon, province, date);
    }

    private OrderQuote quote(List<CartItem> items, CustomerTier tier, Coupon coupon, String province) {
        return quote(items, tier, coupon, province, ORDER_DATE);
    }

    private OrderQuote standard(String unitPrice, int quantity) {
        return quote(List.of(item(unitPrice, quantity)), CustomerTier.STANDARD, null, "AB");
    }

    /** Money equality by value (compareTo), so 50.0 and 50.00 are equal; no floating point. */
    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "expected " + expected + " but was " + actual);
    }

    private static boolean isWholeCents(BigDecimal value) {
        return value.remainder(new BigDecimal("0.01")).signum() == 0;
    }

    // =====================================================================
    @Nested
    @DisplayName("Line subtotal and bulk discount (Pricing 1, 2)")
    class LineSubtotalAndBulk {

        @ParameterizedTest(name = "${0} x {1} = ${2}")
        @CsvSource({
                "10.00, 1, 10.00",
                "2.50,  4, 10.00",
                "0.00,  5, 0.00"
        })
        @DisplayName("line subtotal is unit price x quantity")
        void lineSubtotal(String price, int qty, String expected) {
            assertMoney(expected, standard(price, qty).merchandise());
        }

        /**
         * Added after mutation testing (Q22): a PIT mutant that keeps only the last line's subtotal
         * survived, because no passing test priced a cart with more than one line.
         */
        @Test
        @DisplayName("merchandise is the sum of all line subtotals (24.00 + 15.75 + 1.10 = 40.85)")
        void multiLineCartSumsLines() {
            OrderQuote q = quote(List.of(item("12.00", 2), item("5.25", 3), item("1.10", 1)),
                    CustomerTier.STANDARD, null, "AB");
            assertMoney("40.85", q.merchandise());
        }

        @ParameterizedTest(name = "qty {0} -> ${1}")
        @CsvSource({
                "9,  90.00",   // just below threshold: no bulk
                "11, 104.50"   // above threshold: 110 x 0.95
        })
        @DisplayName("bulk discount boundary around quantity 10")
        void bulkBoundary(int qty, String expected) {
            assertMoney(expected, standard("10.00", qty).merchandise());
        }

        @Test
        @Tag("defect")
        @DisplayName("quantity exactly 10 gets the 5% bulk discount")
        void bulkAtExactlyTen() {
            assertMoney("95.00", standard("10.00", 10).merchandise());
        }

        @Test
        @Tag("defect")
        @DisplayName("bulk discount applies per line, not to the whole cart")
        void bulkIsPerLine() {
            // $10 x 10 -> 95.00 (bulk) + $5 x 2 -> 10.00 (no bulk)
            OrderQuote q = quote(List.of(item("10.00", 10), item("5.00", 2)), CustomerTier.STANDARD, null, "AB");
            assertMoney("105.00", q.merchandise());
        }

        @Test
        @DisplayName("maximum quantity does not overflow")
        void maxQuantity() {
            // 2147483647 x $1.00 x 0.95 = 2040109464.65
            assertMoney("2040109464.65", standard("1.00", Integer.MAX_VALUE).merchandise());
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("GOLD discount (Pricing 3)")
    class GoldDiscount {

        @ParameterizedTest(name = "{0}: $50 -> ${1}")
        @CsvSource({"STANDARD, 50.00", "GOLD, 45.00"})
        @DisplayName("GOLD customers get 10% off merchandise")
        void goldTenPercent(CustomerTier tier, String expected) {
            assertMoney(expected, quote(List.of(item("50.00", 1)), tier, null, "AB").merchandise());
        }

        @Test
        @DisplayName("GOLD discount applies after bulk discount (120 -> 114 -> 102.60)")
        void goldAfterBulk() {
            assertMoney("102.60", quote(List.of(item("10.00", 12)), CustomerTier.GOLD, null, "AB").merchandise());
        }

        @Test
        @Tag("defect")
        @DisplayName("GOLD with a quantity-10 bulk line (100 -> 95 -> 85.50)")
        void goldAfterBulkAtTen() {
            assertMoney("85.50", quote(List.of(item("10.00", 10)), CustomerTier.GOLD, null, "AB").merchandise());
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("Coupons (Pricing 4, 5)")
    class Coupons {

        private BigDecimal merchWithCoupon(String price, CustomerTier tier, Coupon c, LocalDate date) {
            return quote(List.of(item(price, 1)), tier, c, "AB", date).merchandise();
        }

        @ParameterizedTest(name = "order on {0} -> ${1}")
        @CsvSource({
                "2026-11-09, 60.00",  // day before start: not active
                "2026-11-15, 55.00",  // inside window
                "2026-11-21, 60.00"   // day after end: expired
        })
        @DisplayName("coupon only applies inside its validity window")
        void validityWindow(LocalDate date, String expected) {
            assertMoney(expected, merchWithCoupon("60.00", CustomerTier.STANDARD, coupon("5.00"), date));
        }

        @ParameterizedTest(name = "order on {0} -> $55.00")
        @CsvSource({"2026-11-10", "2026-11-20"})
        @Tag("defect")
        @DisplayName("coupon is valid on its start and end dates (inclusive)")
        void validOnStartAndEndDates(LocalDate date) {
            assertMoney("55.00", merchWithCoupon("60.00", CustomerTier.STANDARD, coupon("5.00"), date));
        }

        @Test
        @Tag("defect")
        @DisplayName("one-day coupon (start = end) is valid on that day")
        void singleDayCoupon() {
            Coupon oneDay = new Coupon("DAY", new BigDecimal("5.00"), ORDER_DATE, ORDER_DATE);
            assertMoney("55.00", merchWithCoupon("60.00", CustomerTier.STANDARD, oneDay, ORDER_DATE));
        }

        @ParameterizedTest(name = "${0} -> ${1}")
        @CsvSource({
                "49.99, 49.99",  // below minimum: not applied
                "50.00, 45.00",  // exactly minimum: applied
                "50.01, 45.01"
        })
        @DisplayName("coupon needs discounted merchandise of at least $50.00")
        void minimumThreshold(String price, String expected) {
            assertMoney(expected, merchWithCoupon(price, CustomerTier.STANDARD, coupon("5.00"), ORDER_DATE));
        }

        @Test
        @DisplayName("GOLD discount pushing merchandise below $50 blocks the coupon ($55 -> $49.50)")
        void goldBelowMinimum() {
            assertMoney("49.50", merchWithCoupon("55.00", CustomerTier.GOLD, coupon("5.00"), ORDER_DATE));
        }

        @Test
        @DisplayName("GOLD discount leaving merchandise above $50 keeps the coupon ($56 -> $50.40 -> $45.40)")
        void goldAboveMinimum() {
            assertMoney("45.40", merchWithCoupon("56.00", CustomerTier.GOLD, coupon("5.00"), ORDER_DATE));
        }

        @Test
        @Tag("defect")
        @DisplayName("bulk discount pushing merchandise below $50 blocks the coupon ($52 -> $49.40)")
        void bulkBelowMinimum() {
            OrderQuote q = quote(List.of(item("5.20", 10)), CustomerTier.STANDARD, coupon("5.00"), "AB");
            assertMoney("49.40", q.merchandise());
        }

        @Test
        @DisplayName("bulk, GOLD and coupon stack in order (120 -> 114 -> 102.60 -> 97.60, shipping charged)")
        void fullStacking() {
            OrderQuote q = quote(List.of(item("10.00", 12)), CustomerTier.GOLD, coupon("5.00"), "AB");
            assertAll(
                    () -> assertMoney("97.60", q.merchandise()),
                    () -> assertMoney("8.99", q.shipping()));
        }

        @Test
        @DisplayName("no coupon (null) means no coupon discount")
        void noCoupon() {
            assertMoney("60.00", merchWithCoupon("60.00", CustomerTier.STANDARD, null, ORDER_DATE));
        }

        @ParameterizedTest(name = "coupon ${0} on $60 -> ${1}")
        @CsvSource({
                "80.00, 0.00",   // coupon larger than merchandise: floor at 0
                "60.00, 0.00",   // coupon equal to merchandise
                "0.00,  60.00"   // zero-value coupon
        })
        @DisplayName("discounted merchandise never becomes negative (Pricing 5)")
        void neverNegative(String amountOff, String expected) {
            assertMoney(expected, merchWithCoupon("60.00", CustomerTier.STANDARD, coupon(amountOff), ORDER_DATE));
        }

        @Test
        @DisplayName("coupon with a negative amount is rejected")
        void negativeCouponRejected() {
            assertThrows(IllegalArgumentException.class, () -> coupon("-1.00"));
        }

        @Test
        @DisplayName("coupon ending before it starts is rejected")
        void endBeforeStartRejected() {
            assertThrows(IllegalArgumentException.class,
                    () -> new Coupon("BAD", BigDecimal.ONE, COUPON_END, COUPON_START));
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("Shipping (Pricing 6)")
    class Shipping {

        @ParameterizedTest(name = "merchandise ${0} -> shipping ${1}")
        @CsvSource({
                "0.01,   8.99",
                "99.99,  8.99",
                "100.01, 0.00",
                "250.00, 0.00"
        })
        @DisplayName("shipping is $8.99 below $100 and free above")
        void shippingAroundThreshold(String price, String expected) {
            assertMoney(expected, standard(price, 1).shipping());
        }

        @Test
        @Tag("defect")
        @DisplayName("shipping is free at exactly $100.00")
        void freeAtExactlyHundred() {
            assertMoney("0.00", standard("100.00", 1).shipping());
        }

        @Test
        @DisplayName("threshold uses merchandise after GOLD discount ($110 -> $99.00 pays shipping)")
        void goldDropsBelowThreshold() {
            assertMoney("8.99", quote(List.of(item("110.00", 1)), CustomerTier.GOLD, null, "AB").shipping());
        }

        @Test
        @DisplayName("threshold uses merchandise after coupon ($104 - $5 = $99.00 pays shipping)")
        void couponDropsBelowThreshold() {
            assertMoney("8.99", quote(List.of(item("104.00", 1)), CustomerTier.STANDARD, coupon("5.00"), "AB").shipping());
        }

        @Test
        @Tag("defect")
        @DisplayName("threshold uses merchandise after bulk discount ($105 -> $99.75 pays shipping)")
        void bulkDropsBelowThreshold() {
            assertMoney("8.99", standard("10.50", 10).shipping());
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("Tax and total (Pricing 7, 8)")
    class TaxAndTotal {

        private OrderQuote standardIn(String province, String price) {
            return quote(List.of(item(price, 1)), CustomerTier.STANDARD, null, province);
        }

        @ParameterizedTest(name = "{0}: $200 -> tax ${1}")
        @CsvSource({"ON, 26.00", "BC, 24.00", "AB, 10.00"})
        @DisplayName("tax rate per province (free shipping, so base = merchandise)")
        void taxRate(String province, String expectedTax) {
            assertMoney(expectedTax, standardIn(province, "200.00").tax());
        }

        @ParameterizedTest(name = "{0}: $50 + $8.99 shipping -> tax ${1}")
        @CsvSource({
                "ON, 7.67",   // 58.99 x 0.13 = 7.6687
                "BC, 7.08",   // 58.99 x 0.12 = 7.0788
                "AB, 2.95"    // 58.99 x 0.05 = 2.9495
        })
        @Tag("defect")
        @DisplayName("tax base is merchandise plus shipping")
        void taxIncludesShipping(String province, String expectedTax) {
            assertMoney(expectedTax, standardIn(province, "50.00").tax());
        }

        @ParameterizedTest(name = "{0}: ${1} -> tax ${2}")
        @CsvSource({
                "AB, 100.10, 5.01",   // 5.005 -> HALF_UP 5.01 (HALF_EVEN would give 5.00)
                "ON, 100.50, 13.07",  // 13.065 -> HALF_UP 13.07 (HALF_EVEN would give 13.06)
                "ON, 100.03, 13.00"   // 13.0039 -> rounds down
        })
        @DisplayName("tax is rounded to cents with HALF_UP")
        void taxRoundingHalfUp(String province, String price, String expectedTax) {
            assertMoney(expectedTax, standardIn(province, price).tax());
        }

        @Test
        @Tag("defect")
        @DisplayName("HALF_UP rounding on a base that includes shipping (AB: 1.11 + 8.99 = 10.10 -> 0.505 -> 0.51)")
        void halfUpWithShipping() {
            assertMoney("0.51", standardIn("AB", "1.11").tax());
        }

        @Test
        @DisplayName("tax is computed after GOLD discount (ON: $200 -> $180 -> tax 23.40)")
        void taxAfterGold() {
            assertMoney("23.40", quote(List.of(item("200.00", 1)), CustomerTier.GOLD, null, "ON").tax());
        }

        @Test
        @DisplayName("tax is computed after coupon (ON: $120 - $5 = $115 -> tax 14.95)")
        void taxAfterCoupon() {
            assertMoney("14.95", quote(List.of(item("120.00", 1)), CustomerTier.STANDARD, coupon("5.00"), "ON").tax());
        }

        @Test
        @Tag("defect")
        @DisplayName("merchandise floored to $0 is still taxed on shipping (ON: 8.99 -> 1.17)")
        void taxOnShippingOnly() {
            OrderQuote q = quote(List.of(item("60.00", 1)), CustomerTier.STANDARD, coupon("80.00"), "ON");
            assertMoney("1.17", q.tax());
        }

        @ParameterizedTest(name = "{0}: $200 -> total ${1}")
        @CsvSource({"ON, 226.00", "BC, 224.00", "AB, 210.00"})
        @DisplayName("final total with free shipping")
        void totalFreeShipping(String province, String expectedTotal) {
            assertMoney(expectedTotal, standardIn(province, "200.00").total());
        }

        @ParameterizedTest(name = "{0}: $50 -> total ${1}")
        @CsvSource({"ON, 66.66", "BC, 66.07", "AB, 61.94"})
        @Tag("defect")
        @DisplayName("final total when shipping is charged")
        void totalWithShipping(String province, String expectedTotal) {
            assertMoney(expectedTotal, standardIn(province, "50.00").total());
        }

        @ParameterizedTest(name = "{0} ${1} x {2} in {3}")
        @CsvSource({
                "STANDARD, 50.00,  1,  ON",
                "GOLD,     9.99,   1,  ON",
                "STANDARD, 10.00,  12, BC",
                "GOLD,     123.45, 3,  AB"
        })
        @DisplayName("total equals merchandise + shipping + tax, all in whole cents")
        void totalIsSumInCents(CustomerTier tier, String price, int qty, String province) {
            OrderQuote q = quote(List.of(item(price, qty)), tier, null, province);
            assertAll(
                    () -> assertMoney(q.merchandise().add(q.shipping()).add(q.tax()).toPlainString(), q.total()),
                    () -> assertEquals(true, isWholeCents(q.merchandise()), "merchandise in cents"),
                    () -> assertEquals(true, isWholeCents(q.tax()), "tax in cents"),
                    () -> assertEquals(true, isWholeCents(q.total()), "total in cents"));
        }
    }
}
