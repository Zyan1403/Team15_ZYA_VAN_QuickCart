# QuickCart — Specification Rules, Thresholds and Error Cases

Derived from `PROJECT_SPECIFICATION.md`. Rule IDs are used throughout the tests and `TESTING_STRATEGY.md`.

## Pricing (P)

| ID | Rule | Threshold / limit | Test values |
|---|---|---|---|
| P1 | Line subtotal = unit price × quantity | — | normal values; price $0 |
| P2 | 5% bulk discount per line when quantity is **≥ 10** | qty 10, inclusive | qty 9, **10**, 11 |
| P3 | GOLD gets an extra 10% off merchandise, applied **after** bulk | order: bulk → GOLD | STANDARD vs GOLD, with and without a bulk line |
| P4 | Coupon applied after bulk and GOLD, only if discounted merchandise is **≥ $50.00** | $50.00, inclusive | $49.99, **$50.00**, $50.01 (after discounts) |
| P5 | Coupon valid on **both start and end dates** | start ≤ date ≤ end | day before start, **start**, middle, **end**, day after end |
| P6 | Discounted merchandise cannot become negative (floors at $0) | 0 | coupon amount > merchandise; coupon = merchandise |
| P7 | Shipping $8.99, free when discounted merchandise **≥ $100.00** | $100.00, inclusive | $99.99, **$100.00**, $100.01 |
| P8 | Tax base = merchandise **+ shipping** | — | any order that pays shipping |
| P9 | Tax rates: ON 13%, BC 12%, AB 5% | 3 provinces | one test each |
| P10 | Tax rounded to 2 decimals, HALF_UP | .xx5 cases | a base that makes tax end in exactly .005 |
| P11 | Total = merchandise + shipping + tax | — | check the total adds up |

## Ordering (O)

| ID | Rule | Threshold / limit | Test values |
|---|---|---|---|
| O1 | Every item needs enough stock; requesting **exactly** the available quantity is valid | qty = stock, inclusive | stock − 1, **= stock**, stock + 1 |
| O2 | If any item is out of stock: **no payment attempt** and **inventory unchanged** | — | 2-item cart where only the 2nd is short |
| O3 | If stock is sufficient, payment is authorized **for the quoted total** | amount = `quote.total()` | verify the exact amount passed to the gateway |
| O4 | Inventory reserved **only after** payment succeeds | order: pay → reserve | approved payment → stock goes down |
| O5 | If payment is declined, inventory **unchanged** | — | gateway returns false, then check stock |

## Input constraints and error cases (I)

| ID | Rule | Test values |
|---|---|---|
| I1 | Cart must contain at least one item | empty list → exception |
| I2 | Item quantity must be positive | 0 and −1 → exception; 1 OK |
| I3 | Product price must be nonnegative | −0.01 → exception; 0.00 OK |
| I4 | Supported provinces: ON, BC, AB | "QC" or "" → exception |

## Not specified (assumptions / residual risk)

- When intermediate merchandise is rounded (only tax rounding is specified).
- Whether province matching is case-sensitive (`"on"`).
- Same product on two cart lines: stock checked per line or per product total.
- Coupon validation (negative amount, end before start) and null inputs.
- Behaviour when the payment gateway throws instead of returning `false`.
