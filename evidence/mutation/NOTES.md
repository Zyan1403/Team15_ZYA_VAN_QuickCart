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
