# Defect Reports

Evidence gathered at commit `663a10f` with Java 21. Expected values come from `PROJECT_SPECIFICATION.md`; rule IDs are those in the spec rules document. Production code is unchanged.

To run every defect-revealing test:

```bash
mvn test -Dgroups=defect -DexcludedGroups=
```

---

## Defect 1: Tax is not charged on shipping

| | |
|---|---|
| **Rule** | P8: tax is applied to discounted merchandise **plus shipping** (Pricing rule 7) |
| **Severity** | High: every order that pays shipping is undercharged |
| **Location** | `PricingService.quote`, line 44 |

### Failing test

`PricingServiceTest.TaxAndTotal.taxIncludesShipping`: a standard customer buys one $50.00 item, so shipping of $8.99 applies.

```bash
mvn test -DexcludedGroups= '-Dtest=PricingServiceTest$TaxAndTotal'
```

### Expected and actual

| Province | Taxable base (spec) | Expected tax / total | Actual tax / total | Undercharge |
|---|---|---|---|---|
| ON (13%) | $58.99 | $7.67 / $66.66 | $6.50 / $65.49 | $1.17 |
| BC (12%) | $58.99 | $7.08 / $66.07 | $6.00 / $64.99 | $1.08 |
| AB (5%) | $58.99 | $2.95 / $61.94 | $2.50 / $61.49 | $0.45 |

Failure output: `expected 7.67 but was 6.50`

9 tests fail because of this defect: in `PricingServiceTest.TaxAndTotal`, `taxIncludesShipping` (3 provinces), `totalWithShipping` (3 provinces), `halfUpWithShipping` and `taxOnShippingOnly`; and the property `PricingPropertiesTest.taxOnMerchandisePlusShipping`. `taxOnShippingOnly` shows the clearest case: when a coupon reduces merchandise to $0.00, tax should be $1.17 on the shipping, but is $0.00.

### Cause

```java
BigDecimal tax = merchandise.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
```

The tax base is `merchandise` alone, although `shipping` has already been calculated on the line above.

### Impact

The amount quoted, and therefore the amount sent to the payment gateway, is too low whenever shipping is charged. Orders with free shipping are not affected, so tests that only use large orders would miss it.

### Suggested fix

```java
BigDecimal tax = merchandise.add(shipping).multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
```

---

## Defect 2: A declined payment still removes stock

| | |
|---|---|
| **Rules** | O4: inventory is reserved only after payment authorization succeeds. O5: if payment is declined, inventory remains unchanged (Ordering rules 4 and 5) |
| **Severity** | Critical: stock is lost for orders that were never paid for |
| **Location** | `OrderService.placeOrder`, lines 29–34 |

### Failing test

`OrderServiceMockTest.Declined.stockUnchanged`: stock is A = 5 and B = 4; the cart is 2 × A and 1 × B; the mocked gateway returns `false`.

```bash
mvn test -DexcludedGroups= '-Dtest=OrderServiceMockTest$Declined'
```

### Expected and actual

| | Expected | Actual |
|---|---|---|
| Result | `PAYMENT_DECLINED` | `PAYMENT_DECLINED` |
| Stock of A | 5 | **3** |
| Stock of B | 4 | **3** |
| Calls to `reserve()` | none | `reserve("A", 2)`, `reserve("B", 1)` |

Failure output: `stock of A ==> expected: <5> but was: <3>`

**The returned status is correct**, so a test that only checks the result passes. The defect is visible only in the stock afterwards or in the calls made to the inventory.

5 tests fail because of this defect:

| What they show | Tests |
|---|---|
| Declined payment changes stock | `OrderServiceMockTest.Declined`: `stockUnchanged`, `neverReserves` |
| `reserve()` happens before `authorize()` | `OrderServiceMockTest.Approved.authorizeBeforeReserve` |
| A gateway exception also leaves stock reserved | `OrderServiceMockTest.GatewayThrows`: `stockUnchanged`, `neverReserves` |

The spec does not define the gateway-exception case. We include it because authorization did not succeed, so O4 does not allow a reservation.

### Cause

```java
for (CartItem item : items) inventory.reserve(item.product().id(), item.quantity());

boolean approved = payment.authorize(customerId, quote.total());
if (!approved) {
    return new OrderResult(OrderResult.Status.PAYMENT_DECLINED, quote, "Payment declined");
}
```

Stock is reserved before payment is requested. `InventoryService` has no method to release it, so the early return leaves it reserved.

### Impact

Each declined or failed payment permanently reduces available stock. Later customers can be told an item is out of stock although it was never sold.

### Suggested fix

Move the reservation loop below the declined-payment check, so it runs only after `authorize()` returns `true`. This does not address what should happen if `reserve()` itself fails after a successful payment; that remains a residual risk.

---

## Verification of the suggested fixes

Both fixes were applied to a **scratch copy** only. Running `PricingServiceTest.TaxAndTotal` and the payment, decline and gateway-exception test groups of both order test classes:

| Code | Tests run | Failures |
|---|---|---|
| Current | 31 | 13 (8 for defect 1, 5 for defect 2) |
| With both fixes | 31 | 0 |

The default suite also still passed on the fixed copy (89 tests, 0 failures). This confirms that these failures are caused by the two defects and that the expected values are reachable.

The tax property is not in the table. It still fails with both fixes, for a second reason: it calculates tax from the merchandise rounded to cents, while the code uses the unrounded amount. The specification does not say which is correct (see the sub-cent rounding exploration in `CODE_REVIEW_NOTES.md`).

## Other defects found

These two reports are not the only defects. Other tests tagged `defect` cover the bulk-discount boundary, coupon dates, the free-shipping threshold, ordering exactly the available stock, and the same product on two cart lines.
