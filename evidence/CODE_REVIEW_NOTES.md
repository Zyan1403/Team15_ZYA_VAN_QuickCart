# QuickCart — Code Review vs. Specification

Static review of `PricingService`, `OrderService`, `InventoryService`, `InMemoryInventory` and `PaymentGateway` against `SPEC_RULES.md`. These are **defect candidates**: each one is confirmed only by a failing automated test (tagged `@Tag("defect")`).

## Defect candidates marked in the source ("seeded" comments)

| Class | Code | Rule | Spec says → code does |
|---|---|---|---|
| PricingService | `quantity > 10` | P2 | bulk at qty ≥ 10 → code requires > 10 |
| PricingService | `isAfter(start) && isBefore(end)` | P5 | coupon valid on start/end dates → code excludes both |
| PricingService | `merchandise > 100` | P7 | free shipping at ≥ $100 → code requires > $100 |
| PricingService | `tax = merchandise × rate` | P8 | tax on merchandise + shipping → code taxes merchandise only |
| OrderService | `available <= quantity` → out of stock | O1 | qty = stock is valid → code rejects it |
| OrderService | `reserve()` before `authorize()` | O4, O5 | reserve after payment → a declined payment still removes stock |

## Additional findings (not marked in the source)

1. **Same product on two cart lines** (OrderService, O1/O2). The stock check is per line, not per product total. Stock A = 5, cart [A×3, A×3]: both lines pass, the first reserve succeeds (5 → 2), the second throws `IllegalArgumentException`. The result is an exception instead of `OUT_OF_STOCK`, no payment, and inventory **partially changed**. *Observed by manual execution.*
2. **Gateway exception leaves stock reserved** (OrderService). If `authorize()` throws, stock has already been reserved (5 → 3 observed). The spec only covers a declined payment, so this is residual risk.
3. **Thresholds checked on unrounded merchandise** (PricingService, P4/P7/P10). 3 × $16.665 = $49.995: the quote shows merchandise **$50.00** but the coupon was **not** applied. The spec doesn't say when merchandise is rounded, so this is an ambiguity. Tax is also computed from unrounded merchandise. *Confirmed by execution; see "Sub-cent rounding exploration" below.*
4. **Province is case-insensitive** (`"on"` accepted). The spec is silent; treated as an assumption.
5. **Null inputs** throw `NullPointerException` while other invalid inputs throw `IllegalArgumentException`. The error contract is inconsistent but unspecified.
6. **No release/rollback in `InventoryService`.** Once `reserve()` runs it cannot be undone, which makes the reserve-before-payment ordering and findings 1–2 irreversible.
7. **`InMemoryInventory.reserve` is correct for O1** (allows qty = stock) but `OrderService` rejects that case: each component is right on its own, but the integration is wrong.

## Sub-cent rounding exploration (strategy row 14)

The code compares merchandise with the $50 and $100 thresholds, and computes tax, **before** rounding it. It rounds merchandise to cents only for the quote. Whole-cent prices are enough to cause this, because the GOLD 10% and bulk 5% discounts produce fractions of a cent. Run against the current code (coupon = $5.00, active):

| # | Order | Unrounded merchandise | Quote shows | What happens |
|---|---|---|---|---|
| A | 3 × $16.665, STANDARD, coupon, AB | 49.995 | merch **50.00**, ship 8.99, tax 2.50, total 61.49 | Coupon **not** applied, although the merchandise shown meets the $50.00 minimum (P4) |
| B | 1 × $55.55, GOLD, coupon, AB | 49.995 | merch **50.00**, ship 8.99, tax 2.50, total 61.49 | Same as A, with a whole-cent price |
| B' | 1 × $55.56, GOLD, coupon, AB | 50.004 | merch 45.00, ship 8.99, tax 2.25, total 56.24 | Coupon applied. Before the coupon, B and B' both round to $50.00, yet only one gets the coupon |
| C | 1 × $111.11, GOLD, AB | 99.999 | merch **100.00**, ship **8.99**, tax 5.00, total 113.99 | Shipping charged although the merchandise shown is $100.00 (P7). This is not the seeded `> 100` defect: a correct `>= 100` check on the unrounded value would also charge shipping |
| D | 1 × $112.11, GOLD, AB (free shipping) | 100.899 | merch **100.90**, ship 0.00, tax **5.04**, total 105.94 | Tax from the merchandise shown would be 100.90 × 5% = 5.045, rounded **5.05**. The code taxes 100.899, giving 5.04, so the total is one cent lower than the quote's own lines suggest (P10) |

In D, shipping is free so that the tax-base defect (P8) does not affect the result. In A and B, the tax shown excludes shipping because of that defect.

**Two readings of the spec.** (1) Rules P4, P7 and P8 apply to the exact discounted amount, which is what the code does. (2) They apply to the amount in cents that the customer sees. The spec defines rounding only for tax (P10), so neither reading can be called a defect. The amounts are at most a cent apart, but they decide a $5 coupon or $8.99 of shipping, and the customer can see the inconsistency (cases A to C). **Recorded as an ambiguity and residual risk; no automated test**, because any expected value would assume one reading.
