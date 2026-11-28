# Overall Quality and Residual Risk (Q27)

## Verdict

**QuickCart is not ready for release.** Our tests confirm 7 violations of the specification. Two of them affect money or stock on ordinary orders: tax is not charged on shipping (every order under $100 is undercharged), and a declined payment still removes stock. We are **confident in the evidence for the rules the specification defines**. Every pricing threshold and every ordering step has a test derived from the spec, and the mutation results back those tests up. The **remaining risk lies where the specification is silent or our tests do not reach**: rounding, error handling when the payment gateway fails, concurrent orders, and a real payment provider.

## What gives us confidence

- **Spec-derived oracles.** Expected values are calculated by hand from `PROJECT_SPECIFICATION.md`, never copied from the code. Each threshold is tested on both sides and exactly on the boundary: quantity 9/10/11, $49.99/$50.00/$50.01, $99.99/$100.00/$100.01, coupon start and end dates, and stock − 1 / stock / stock + 1.
- **Defects are visible.** 29 tests tagged `defect` fail against the current code and show the 7 violations (`DEFECTS.md`, `CODE_REVIEW_NOTES.md`). The 89 other tests pass.
- **Coverage.** 100% line and branch coverage of `PricingService` and `OrderService` (`coverage/NOTES.md`). On its own this only shows that nothing is unexecuted.
- **Mutation testing.** With the default mutators, 27 of 31 mutants are killed. All 4 survivors are explained: 3 would make the code match the spec, and 1 is equivalent. With all mutators, the one real gap (multi-line carts were never priced) was closed by a new test, and every other survivor is explained (`mutation/NOTES.md`).
- **Properties over generated input.** Generated carts, tiers, coupons and provinces confirm that merchandise is never negative, that the shipping rule holds away from $100.00, and that total = merchandise + shipping + tax. Generated cases also show the tax-base and $100.00 defects.
- **Interaction checks.** A mocked gateway with `InOrder` checks, plus a real inventory, show *when* payment and reservation happen. The returned status alone cannot show that.

## Strongest and weakest areas

| Strongest | Weakest |
|---|---|
| Pricing thresholds and the order of discounts: boundary tests, decision tables and properties | **Payment failures:** a gateway exception still reserves stock, and the spec does not say what the caller should see. We only check that the order is not `ACCEPTED` |
| Stock sufficiency with real components, including multi-item carts and the same product on two lines | **Sub-cent rounding:** thresholds and tax use the unrounded amount, so a quote can show $50.00 with no coupon, or $100.00 with shipping charged (`CODE_REVIEW_NOTES.md`). Not a defect under the spec, but the customer can see it |
| Payment ordering: never called when out of stock, exact amount, decline, authorize before reserve | **Unspecified input:** null arguments, blank product or coupon names (3 untested branches), province letter case |

## Limits of our evidence

- **Coverage and mutation measure our tests against our own expectations.** They cannot reveal rules we misread or behaviour the spec does not define. The multi-line mutant passed both 100% coverage and the property tests, because the properties check that the quote's parts agree with each other, not that each part is correct.
- **The property generators are bounded**: at most 5 lines, prices up to $200, quantities up to 25, one order date, coupons always active. Inactive coupons and date boundaries are covered only by example tests.
- **The payment gateway is always a test double**, and the inventory is in memory. Timeouts, retries, partial failures and real persistence are not tested.
- **No concurrency.** Two orders for the same last item at the same time were never tried. Because stock is checked and reserved in separate steps, with no way to release a reservation, a race here is likely.
- **Assumption:** stock is checked per product, not per line, and the spec does not say which.

## With more time

1. Ask the product owner to settle the open questions (rounding, gateway error status, per-product stock), then turn the answers into tests.
2. After the defects are fixed, rerun the full suite and PIT with the `defect` tests included, so the boundary mutants can finally be killed.
3. Add concurrency tests on `OrderService` with a shared inventory.
4. Add contract tests against a payment sandbox: timeouts, duplicate authorizations, and a release or refund path.
5. Widen the generators (order dates, inactive coupons, larger carts), and add a property whose expected merchandise is computed independently from the spec.

## For the Evidence Sheet (one sentence)

> Our spec-derived boundary, integration, mock and property tests give high confidence that QuickCart violates 7 specified rules, including tax not charged on shipping and stock lost on declined payments, so it is not ready for release. Rounding, gateway-failure handling, concurrency and real payment integration remain unverified.
