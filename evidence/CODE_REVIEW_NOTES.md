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
3. **Thresholds checked on unrounded merchandise** (PricingService, P4/P7). 3 × $16.665 = $49.995: the quote shows merchandise **$50.00** but the coupon was **not** applied. The spec doesn't say when merchandise is rounded, so this is an ambiguity. Tax is also computed from unrounded merchandise.
4. **Province is case-insensitive** (`"on"` accepted). The spec is silent; treated as an assumption.
5. **Null inputs** throw `NullPointerException` while other invalid inputs throw `IllegalArgumentException`. The error contract is inconsistent but unspecified.
6. **No release/rollback in `InventoryService`.** Once `reserve()` runs it cannot be undone, which makes the reserve-before-payment ordering and findings 1–2 irreversible.
7. **`InMemoryInventory.reserve` is correct for O1** (allows qty = stock) but `OrderService` rejects that case: each component is right on its own, but the integration is wrong.
