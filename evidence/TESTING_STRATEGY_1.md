# QuickCart — Testing Strategy (Part A)

**Goal:** produce evidence about whether QuickCart meets `PROJECT_SPECIFICATION.md`, with most effort on the behaviours where a fault would cost money or corrupt inventory.

**Oracle policy:** expected values are hand-computed from the **specification**, never copied from the program's output. Money is compared with `BigDecimal.compareTo` (or after `setScale(2)`), because `BigDecimal.equals` is scale-sensitive (`50.0 ≠ 50.00`).

Rule IDs: **P** = Pricing rule n, **O** = Ordering rule n, **I** = Input constraint (spec order).

## Strategy table

| # | Behaviour / risk | Spec | Risk | Level | Technique | Why this technique |
|---|---|---|---|---|---|---|
| 1 | Bulk discount on a line | P1, P2 | High | Unit | **BVA** on quantity (9, **10**, 11) + **EP** (single line / mixed bulk and non-bulk lines), parameterized | Behaviour changes at qty 10, so off-by-one faults (`>` vs `≥`) sit exactly there. The discount is per line, so multi-line partitions matter |
| 2 | GOLD discount and order of discounts | P3 | Med | Unit | **Decision table** (tier × bulk line present) | The result depends on the combination and on the order of application. One rule column per combination makes the expected value explicit |
| 3 | Coupon eligibility | P4, P5 | High | Unit | **Decision table** (coupon active? × merch ≥ $50?) + **BVA** on dates (start−1, **start**, mid, **end**, end+1) and on amount ($49.99, **$50.00**, $50.01 *after* discounts) | Two independent conditions combine. Inclusive date ranges are a classic off-by-one area. The $50 threshold is measured after bulk/GOLD, so discounts must push values across it |
| 4 | Merchandise never negative | P6 | Med | Unit + **Property** | BVA: coupon amount < / = / > merchandise | The floor at $0 is a boundary. A property over generated carts covers it more broadly |
| 5 | Free-shipping threshold | P7 | High | Unit | **BVA** on discounted merchandise ($99.99, **$100.00**, $100.01), including cases where a GOLD discount drops an order below $100 | An inclusive money threshold, measured on the *discounted* value, so tests must not use the raw subtotal |
| 6 | Tax base, rates and rounding | P7, P8 | High | Unit | **EP** on province (ON / BC / AB / unsupported), parameterized; orders that **pay shipping** (to test the base); a HALF_UP **.005 rounding** case | Affects every order's total. The tax base is only distinguishable when shipping > 0. Rounding mode is only revealed at exactly .005 |
| 7 | Total and pricing invariants | P5–P8 | High | **Property-based (jqwik)** | For any valid cart, tier, province and coupon: merch ≥ 0; shipping ∈ {0, 8.99} and shipping = 0 ⇔ merch ≥ 100; tax = round((merch + shipping) × rate); total = merch + shipping + tax | Arithmetic and rounding faults can hide in a huge input space that a few examples will never reach. Generated inputs check the invariants everywhere |
| 8 | Input validation | I1–I4 | Med | Unit | **Robust BVA** / negative tests: qty 0, −1, 1; price −0.01, 0.00; empty cart; unsupported province | Checks correct *rejection* as well as correct acceptance (robust boundary testing) |
| 9 | Stock sufficiency | O1 | High | **Integration** (OrderService + real PricingService + real InMemoryInventory) | **BVA** on requested qty vs stock (stock−1, **= stock**, stock+1); a multi-item cart where only one line is short; **the same product on two lines** | Behaviour depends on the interaction of real components. "Exactly available is valid" is an explicit boundary. Duplicate lines test whether stock is totalled per product |
| 10 | No side effects when out of stock | O2 | High | Integration + **mock** `PaymentGateway` | `verify(gateway, never()).authorize(..)`; assert stock unchanged in the real inventory | "Payment not attempted" is an interaction with no return value, so it can only be **revealed** (RIPR) by observing the dependency |
| 11 | Payment charged the quoted total | O3 | Med | Unit + **mock** | `verify(gateway).authorize(customerId, quote.total())` | Contract between components: wrong-amount faults pass every pricing test and only show at the boundary between services |
| 12 | Reserve only after payment; decline leaves stock unchanged | O4, O5 | **Critical** | Integration + **stub** (gateway returns `false`) + `InOrder` verification with a mocked inventory | A declined payment must leave the real inventory unchanged; on success, `authorize` must happen **before** `reserve` | A transactional-ordering fault is invisible in the returned result. Only the state after the call (real inventory) or the call order (mock) reveals it |
| 13 | Gateway throws (timeout/error) | O4 (stock); status — (spec silent) | Med | Integration + mock (`thenThrow`) | Assert stock unchanged (multi-item cart, so a partial reservation would also show) and that the order is never ACCEPTED | **Result:** the stock behaviour is the **O4 defect** (reserve before payment): a throwing gateway still removes stock (`OrderServiceMockTest.GatewayThrows.stockUnchanged` and `neverReserves`, both `@Tag("defect")`). **Residual risk:** which error status the caller sees (exception vs. a status) is not defined by the spec; `OrderServiceMockTest.GatewayThrows.notAccepted` only checks it is not ACCEPTED |
| 14 | Rounding of intermediate merchandise | — (spec silent) | Low–Med | Unit | Exploratory: sub-cent prices (e.g. 3 × $16.665 = $49.995) near the $50 / $100 thresholds | The spec only defines tax rounding. Shown amounts and threshold checks may disagree. Recorded as an **ambiguity** |

## Evaluating the suite

| Activity | Tool | Plan |
|---|---|---|
| Structural coverage | JaCoCo | Focus on **branch** coverage of `PricingService` and `OrderService`, since every threshold is a branch. Look for code that is covered but weakly asserted (high coverage ≠ effective tests) |
| Mutation testing | PIT | Record the **baseline** score, then triage survivors. *Conditional-boundary* mutants test our threshold tests directly. Expect some equivalent survivors (e.g. `setScale` on already-scaled values). Add tests, then record the **after** score |
| Property-based | jqwik | Row 7: one invariant suite over generated carts. Main property: "the total always equals merchandise + shipping + tax computed on (merchandise + shipping)" |
| AI-assisted | GenAI tool | Target: **`PricingService` coupon and shipping logic** (rich in boundaries). Key question: does the AI derive assertions from the **spec** or copy the **code's** buggy behaviour into its oracles? Compare coverage, killed mutants and defects found against our own tests |

## Practical policy for defect-revealing tests

Tests that expose real defects **fail** against the current code. PIT requires a green suite, so these tests are tagged `@Tag("defect")`. They are excluded from the default `mvn test` and PIT run, and run separately with `mvn test -Dgroups=defect` as defect evidence. Production code is not modified to make them pass.

## Out of scope / assumptions

- No UI, persistence, concurrency or real payment provider; `PaymentGateway` is always a test double.
- Province matching is case-insensitive in the code (`"on"` accepted); this is treated as an assumption, not a defect.
- Null-input behaviour (NPE vs IAE) is not specified; it is noted but not counted as a defect.
