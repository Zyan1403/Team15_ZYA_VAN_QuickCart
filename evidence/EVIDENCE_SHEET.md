# Evidence Sheet: Team 15, QuickCart

**EECS4313 Fall 2026, Section E** · Repository: `Team15_ZYA_VAN_QuickCart`

| Member | Student number |
|---|---|
| Zyan Mulla | 220221289 |
| Vansh Madan | 220150413 |

## 1. Testing strategy

A risk-based plan (`evidence/TESTING_STRATEGY.md`) assigns a technique to each spec rule. Every expected value is calculated from `PROJECT_SPECIFICATION.md`, never copied from the code. Production code is unchanged.

- **Pricing (unit):** boundary values at every threshold (quantity 9/10/11, $49.99/$50.00/$50.01, $99.99/$100.00/$100.01, coupon start and end dates), equivalence classes for provinces, decision tables for discount order, parameterized tests, and a HALF_UP .005 tax case.
- **Ordering (integration):** real `OrderService` + `PricingService` + `InMemoryInventory`. Stock − 1 / = stock / + 1, multi-item carts, and the same product on two lines.
- **Test doubles:** a Mockito `PaymentGateway` confirms that payment is never attempted when stock is short and that the exact quoted total is charged. An `InOrder` check that `authorize` happens before `reserve` fails, because the code reserves stock first. Decline and exception cases also check the stock afterwards.
- **Property-based (jqwik),** coverage (JaCoCo), mutation (PIT), and an AI experiment, as below.

Tests that expose a defect fail against the current code, so they are tagged `defect` and run separately. The main suite stays green for PIT.

## 2. Running the tests (Java 21, Maven)

| What | Command |
|---|---|
| Main suite: 89 tests, all pass, plus JaCoCo | `mvn clean test` |
| Defect tests: 29, all fail as expected | `mvn test -Dgroups=defect -DexcludedGroups=` |
| Mutation testing | `mvn clean test-compile org.pitest:pitest-maven:mutationCoverage` (add `-Dmutators=ALL` for all mutators) |

## 3. Coverage (JaCoCo, `evidence/coverage/`)

`PricingService` 36/36 lines, 26/26 branches; `OrderService` 15/15 lines, 8/8 branches. Whole project: 77/77 lines, 49/52 branches. The 3 missed branches are blank-string checks (`Product` id and name, `Coupon` code) the spec does not require. **100% coverage does not mean the code is correct:** both services reach it and still contain defects. Boundaries, operation order and wrong formulas are invisible to coverage.

## 4. Mutation testing (PIT, `evidence/mutation/`)

| Mutators | Before | After |
|---|---|---|
| Default | 27/31 (87%) | 27/31 (87%) |
| All | 167/184 (90.8%) | 168/184 (91.3%) |

The 4 default survivors were triaged. Three (`qty > 10`, `merch > 100`, `available <= qty`) **turn the code into the spec-correct version**, so only our `defect` tests, which PIT excludes, can kill them. One is equivalent. The all-mutator run showed a **real gap**: a mutant that prices only the last cart line survived, because no passing test priced a multi-line cart. We added `multiLineCartSumsLines`, which kills it. The other survivors are equivalent or cover behaviour the spec does not define.

## 5. Property tested (`PricingPropertiesTest`)

**For any valid cart, customer tier, coupon and province, the tax must equal the province's rate applied to discounted merchandise plus shipping, rounded HALF_UP.** jqwik shrinks the failure to a $0.00 item in ON: expected $1.17, actual $0.00. Of our five properties, two fail: this one, and "merchandise of exactly $100.00 ships free", which fails because the code still charges shipping at $100.00. The other three pass: merchandise ≥ 0, shipping is flat or free, and total = merchandise + shipping + tax.

## 6. Two significant defects (`evidence/DEFECTS.md`)

1. **Tax is not charged on shipping** (Pricing 7, High). For a $50.00 item in ON, tax is $6.50 instead of $7.67: every order that pays shipping is undercharged. Test: `PricingServiceTest.TaxAndTotal.taxIncludesShipping`.
2. **A declined payment still removes stock** (Ordering 4-5, Critical). `reserve()` runs before `authorize()`: with stock 5, a declined order for 2 leaves 3. The status returned is correct, so only the stock afterwards or the call order reveals it. Test: `OrderServiceMockTest.Declined.stockUnchanged`.

In total, our tests confirm 7 spec violations, among them the bulk boundary, coupon dates, the $100.00 free-shipping threshold, exactly-available stock, and the same product on two lines. The last one assumes stock is checked per product, which the spec does not say.

## 7. AI experiment (`evidence/ai/`)

**Tool:** ChatGPT (GPT-6, free), 2026-11-26. Prompts are in `prompts.md`, the output in `relevant-output.md`, and the evaluation in `evaluation.md`. Given only the code, the AI copied the bugs into its expected values (0 of 4 pricing defects found). Given the spec as well, it found all 4, but 2 expected values were wrong, and one test did not exercise the rule it was named after. With the spec, it reached 100% branch coverage, so coverage alone could not tell its tests apart from ours. We would use AI output only as a draft and check every expected value.

## 8. Residual risk (`evidence/RESIDUAL_RISK.md`)

Our spec-derived boundary, integration, mock and property tests give high confidence that QuickCart violates 7 specified rules, including tax not charged on shipping and stock lost on declined payments, so it is not ready for release. Rounding, gateway-failure handling, concurrency and real payment integration remain unverified.

## 9. Contributions

- **Zyan:** build and tag setup; README; spec rules, code review and test strategy; pricing unit, boundary and parameterized tests; inventory unit tests; property-based tests; merging the test sets; mutation testing and the resulting suite improvement; rounding exploration; residual-risk assessment; Evidence Sheet draft.
- **Vansh:** local setup; ordering integration tests; test doubles (mocked payment gateway, interaction-order checks); coverage analysis; AI experiment and evaluation; defect reports; Evidence Sheet review.

