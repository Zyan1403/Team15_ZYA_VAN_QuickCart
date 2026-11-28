# Mutation Testing (PIT): Baseline (Q21)

## How to reproduce

Use Java 21. From the repository root:

```bash
mvn clean test-compile org.pitest:pitest-maven:mutationCoverage -DoutputFormats=HTML,XML,CSV -DtimestampedReports=false
```

The report is written to `target/pit-reports/`. The copy in `baseline/` (open `baseline/index.html`) is from commit `e1ea452`, after both test sets were merged (Q19). PIT 1.17.3 with its default mutators targets every class in `edu.testing.quickcart.*`. It runs the default suite (88 tests), so tests tagged `defect` are excluded, because PIT needs a passing suite.

## Baseline result

| Class | Killed / generated |
|---|---|
| `PricingService` | 14 / 17 |
| `OrderService` | 6 / 7 |
| `InMemoryInventory` | 7 / 7 |
| **Total** | **27 / 31 (87%)** |

Line coverage of the mutated classes is 58/58 (100%), and no mutant was left uncovered. All four survivors are conditional-boundary mutants.

## Surviving mutants

| # | Location | Mutation | Verdict |
|---|---|---|---|
| S1 | `PricingService.quote`, line 24 | `quantity > 10` changed to `>= 10` | **The mutant is the spec-correct code** (Pricing 2: bulk discount at 10 or more). Only a test at quantity 10 can kill it, and `PricingServiceTest`'s quantity-10 test is tagged `defect` because the real code fails it. |
| S2 | `PricingService.quote`, line 37 | `merchandise.signum() < 0` changed to `<= 0` | **Equivalent.** When merchandise is exactly 0, the mutant replaces 0 with 0. No input can tell the two apart. |
| S3 | `PricingService.quote`, line 40 | `merchandise > 100` changed to `>= 100` | **The mutant is the spec-correct code** (Pricing 6: free shipping at $100.00 or more). It is killed only by the $100.00 tests, which are tagged `defect`, including the property `exactlyHundredShipsFree`. |
| S4 | `OrderService.placeOrder`, line 23 | `available <= quantity` changed to `<` | **The mutant is the spec-correct code** (Ordering 1: ordering exactly the available quantity is valid). It is killed only by the exactly-available tests, which are tagged `defect`. |

## What the baseline shows

- **87% is not a weakness in the boundary tests.** S1, S3 and S4 sit exactly on the three seeded boundary defects. Our tests at those boundaries exist and fail against the real code. Because they fail, they are tagged `defect`, and PIT does not run them. A mutant that *fixes* a defect can only be killed by a test that asserts the buggy behaviour, and we will not write such a test. These survivors are a cost of the green-suite policy, not missing tests.
- **S2 cannot be killed**, because it is equivalent.
- So none of the four survivors calls for a new test. Q22 covers the follow-up and the after score.

# Survivor follow-up and after score (Q22)

## Why we ran a stronger mutator set

The default mutators left nothing to act on, so we reran PIT with all of its mutators (`-Dmutators=ALL`). That set also changes method calls, arguments and constants, not only conditions and return values. The same command with that flag reproduces it:

```bash
mvn clean test-compile org.pitest:pitest-maven:mutationCoverage -Dmutators=ALL -DoutputFormats=HTML,XML,CSV -DtimestampedReports=false
```

Reports: `baseline-all/` (before the new test) and `after-all/` (after). The default-mutator run after the change is in `after/`.

## Triage of the extra survivors (ALL mutators, 17 survivors before the new test)

| Location | Mutation | Verdict and response |
|---|---|---|
| `PricingService.quote`, line 27 | `merchandise.add(line)` replaced by `line`, so only the **last** cart line is priced | **Real weakness.** No passing test priced a cart with more than one line. The only one that does, `bulkIsPerLine`, is tagged `defect`. The ordering tests use multi-line carts but check stock, not prices. The property tests check that the quote's parts agree with each other (total = merchandise + shipping + tax), not that merchandise is correct, so this mutant passes them too. **Response:** added `PricingServiceTest.LineSubtotalAndBulk.multiLineCartSumsLines` (Pricing 1: three lines, 24.00 + 15.75 + 1.10 = 40.85). It kills the mutant. |
| line 46 (`setScale` on shipping: constant changed, or call removed) | Shipping is not rounded to cents | **Equivalent.** Shipping is always 8.99 or 0, which are already exact. |
| line 47 (`setScale` on the total: constant changed, or call removed) | The total is not rounded to cents | **Equivalent.** The total is the sum of three amounts that each already have two decimal places, so rounding it changes nothing. (The mutants on line 45, which rounds merchandise, are all killed.) |
| line 56 (`toUpperCase` removed) | Lowercase provinces are rejected | **Not specified.** The spec lists ON, BC and AB but says nothing about letter case. The strategy treats case-insensitive matching as an assumption. |
| `PricingService` lines 17-18, `OrderService` lines 13-15 (`requireNonNull` removed) | Null arguments are no longer rejected immediately | **Not specified.** The input constraints in the spec say nothing about null arguments (strategy, "Out of scope"). |
| Default-set survivors (lines 24, 37, 40 and `OrderService` line 23) | As in the baseline | Unchanged: three are the spec fixes, one is equivalent. |

## Result

| Run | Before | After |
|---|---|---|
| Default mutators | 27 / 31 (87%) | 27 / 31 (87%) |
| All mutators | 167 / 184 (90.8%) | 168 / 184 (91.3%) |

All-mutator results per class, after the change: `PricingService` 116/128 (was 115), `OrderService` 29/33, `InMemoryInventory` 23/23. The default suite now has 89 tests, all passing.

**Interpretation.** The score rose by one mutant, but that mutant showed a real gap: rule 1 (the cart total is the sum of its lines) had no passing test, even with 100% line coverage and the property tests. The other 16 survivors are equivalent, cover behaviour the spec does not define, or would make the code match the spec (only our `defect` tests can kill those). Killing them would mean either asserting behaviour the spec does not require or asserting the defects themselves, so we left them.
