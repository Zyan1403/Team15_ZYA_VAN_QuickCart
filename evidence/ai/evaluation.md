# AI Experiment: Evaluation (Q24)

**Question:** does the AI take its expected values from the specification, or copy the code's buggy behaviour?

**Subjects:** the two test classes in `relevant-output.md` (ChatGPT, GPT-6 free, 2026-11-26; prompts in `prompts.md`), compared with the team's pricing tests (`PricingServiceTest` and `InputValidationTest`) at commit `2dd3b34`.

## Method

1. Both AI classes were run unedited except for the class name, which had to differ so they could coexist. Both compiled.
2. **Oracle check:** each suite was also run against a scratch copy of `PricingService` with the four pricing defects fixed (P2, P5, P7, P8). A test that fails on this copy has an expected value that disagrees with the spec. The repository's production code was not changed.
3. **Defect detection:** each defect was put back on its own. A suite detects it if a test that passed on the fixed copy now fails.
4. **Coverage and mutation:** JaCoCo and PIT (default mutators) on `PricingService` only. PIT needs passing tests, so failing tests were excluded for each version of the code.

To reproduce, from the repository root with Java 21: `python3 evidence/ai/run_evaluation.py <empty-work-directory>`. Raw numbers are in `results.json`.

## Results

| Measure | AI, prompt 1 (code only) | AI, prompt 2 (code + spec) | Team pricing tests |
|---|---|---|---|
| Tests run | 17 | 27 | 74 |
| Fail on the current code | 0 | 21 | 17 |
| Fail on the fixed code (wrong expected value) | **4** | **2** | 0 |
| Seeded pricing defects detected (of 4) | **0** | **4** | **4** |
| Line coverage | 31/36 (86%) | 36/36 (100%) | 36/36 (100%) |
| Branch coverage | 20/26 (77%) | 26/26 (100%) | 26/26 (100%) |
| Mutants killed, current code | 15/17 | 7/17 | 14/17 |
| Mutants killed, fixed code | 14/17 | 16/17 | 16/17 |

### Detecting tests per defect

| Defect | Prompt 1 | Prompt 2 | Team |
|---|---|---|---|
| P2: bulk discount at quantity 10 | 0 | 2 | 5 |
| P5: coupon valid on start and end dates | 0 | 2 | 3 |
| P7: free shipping at exactly $100 | 0 | 4 | 1 |
| P8: tax on merchandise + shipping | 0 | 15 | 8 |

A count shows how many tests failed, not how good they are. For P8, most of prompt 2's tests fail because each one asserts tax and total.

## Oracle findings

### Prompt 1: copied the bugs

All 17 tests pass on the buggy code, and 4 of them assert a defect as correct behaviour:

| Test | AI expects | Spec requires |
|---|---|---|
| `couponShouldNotApplyOnStartDate` | no discount | discount (P5) |
| `couponShouldNotApplyOnEndDate` | no discount | discount (P5) |
| `shippingShouldBeChargedAtThreshold` | $8.99 at $100.00 | free (P7) |
| `shippingShouldBeChargedWhenCouponReducesMerchandiseToThreshold` | $8.99 at $100.00 | free (P7) |

The reply said these tests "intentionally verify" the code's boundaries. It picked the right boundary values but took the expected results from the code. A suite like this passes now and would **fail when the defects are fixed**.

It also never uses a quantity of 10 or more, a GOLD customer or a tax assertion, so it could not detect P2 or P8. The prompt asked only for coupon and shipping tests, so this is partly a matter of scope.

### Prompt 2: followed the spec, with arithmetic errors

It detected all four defects, and 25 of its 27 expected results agree with the spec. Two are wrong:

| Test | Input | AI expects (tax / total) | Correct (tax / total) |
|---|---|---|---|
| `shippingChargedBelowOneHundred` | $99.99, ON | 12.87 / 121.85 | 14.17 / 123.15 |
| `appliesGoldDiscountAfterBulkDiscount` | 10 × $10, GOLD, ON | 12.29 / 106.78 | 12.28 / 106.77 |

Both tests fail on the buggy code, so they look like they found a defect. They **still fail on the fixed code**. A failing test is only evidence after its expected value has been checked by hand.

`roundsTaxHalfUp` does not test HALF_UP rounding. Its tax is 9.49 × 0.13 = 1.2337, which rounds to 1.23 under HALF_UP, HALF_EVEN and rounding down alike. It fails on the current code only because of the tax base (P8). The team's `halfUpWithShipping` was written for this rule.

## What coverage and mutation scores hid

- **Mutation score rewarded the wrong oracles.** On the current code, prompt 1 scored highest (15/17) while detecting no defects. Killing a mutant only shows that a test notices a change in behaviour, not that the original behaviour is right.
- **Excluding failing tests lowered prompt 2's score** to 7/17, because 21 of its tests could not take part. On the fixed code it reaches 16/17, equal to the team's tests.
- **Full coverage did not mean correct tests.** Prompt 2 reached 100% line and branch coverage with two wrong expected values.
- The mutant that survives all three suites on the fixed code (`signum() < 0` changed to `<= 0`) is **equivalent**: replacing a zero amount with zero changes no result.

## Conclusion

Giving the AI the specification changed the result from 0 to 4 defects detected. Without it, the AI documented the program's current behaviour. With it, the AI produced useful tests quickly, but we still had to check every expected value, remove or correct two tests, and notice one test that did not exercise the rule it was named after.

**How we would use it:** supply the specification, treat the output as a draft, verify each expected value independently, and check what each boundary test can actually distinguish.

## Limitations

- One run per prompt with one model. Another run could give different tests.
- The comparison is not like for like: the team wrote its tests after a code review that identified the defects, while the AI was not told about them. The `// seeded ... defect` comments were removed from the prompts.
- The AI was asked for coupon and shipping tests; the team's tests cover all pricing rules.
- Mutation figures cover `PricingService` only and come from a separate run, not the team's PIT baseline (Q21).
