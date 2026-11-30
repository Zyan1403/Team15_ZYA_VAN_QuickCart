# Coverage (JaCoCo): Results and Interpretation (Q20)

Measured at commit `663a10f`, after the property-based tests (Q14), the merge of the two test sets (Q19) and the test added after mutation testing (Q22).

## How to reproduce

Use Java 21 (JaCoCo 0.8.12 cannot read Java 25 class files).

```bash
mvn clean test
```

The report is written to `target/site/jacoco/`. The copy in `report/` (open `report/index.html`) is from the default run; the only edit is that the session ID, which contained a computer name, was replaced.

## Results: default suite (89 tests, all pass)

| Class | Line coverage | Branch coverage |
|---|---|---|
| `PricingService` | 36/36 (100%) | **26/26 (100%)** |
| `OrderService` | 15/15 (100%) | **8/8 (100%)** |
| `InMemoryInventory` | 7/7 (100%) | 4/4 (100%) |
| Whole project | 77/77 (100%) | 49/52 (94.2%) |

**The three missed branches** are blank-string checks in the model classes:

- `Product`: a blank `id` or a blank `name` is never tested (2 branches).
- `Coupon`: a blank `code` is never tested (1 branch).

The specification's input constraints do not require non-blank strings, so these are low risk.

## With the defect tests included (118 tests, 29 fail)

Running every test (`-DexcludedGroups=`) gives **the same line and branch coverage**. The report is only produced if the build is also told to continue past the failures (`-Dmaven.test.failure.ignore=true`).

| Run | Tests that fail | Branch coverage, `PricingService` / `OrderService` |
|---|---|---|
| Default | 0 of 89 | 100% / 100% |
| Including defect tests | 29 of 118 | 100% / 100% |

## What this coverage does not show

**Full coverage here means every line and branch ran. It does not mean the behaviour is correct.** The default suite reaches 100% on both services and passes, while both contain defects.

| Blind spot | Example in QuickCart | What revealed it |
|---|---|---|
| **Boundaries.** Both outcomes of a branch can run without the boundary value being tested | `quantity > 10` should be `>= 10`; `merchandise > 100` should be `>= 100`. In a mutation run on `PricingService` using the team's passing pricing tests, changing either boundary went unnoticed (`../ai/results.json`) | Boundary tests at exactly 10 and $100.00 |
| **Missing code.** Coverage only measures code that exists | Stock is never totalled per product, so the same product on two lines (3 + 3 of 5) throws instead of returning `OUT_OF_STOCK`. There is no line to leave uncovered | `OrderServiceIntegrationTest`, duplicate-line cases |
| **Order of operations.** Every line runs, in the wrong order | `reserve()` is called before `authorize()` (`OrderService` lines 29 and 31), so a declined payment removes stock | `OrderServiceMockTest`: `InOrder` check and stock after a decline |
| **Exceptions from collaborators.** A thrown exception is not a branch JaCoCo reports | If the gateway throws, stock stays reserved | `OrderServiceMockTest.GatewayThrows` |
| **Wrong formula.** A line is covered whatever it calculates | Tax is charged on merchandise only, not merchandise + shipping | Tax tests with hand-calculated expected values |
| **Wrong expected values.** Coverage ignores whether assertions are right | An AI-generated suite reached 100% branch coverage of `PricingService` with two wrong expected values (`../ai/evaluation.md`) | Checking against corrected code |

## How we use the numbers

- Coverage is a way to **find untested code**: it showed that the only unexercised branches are the three blank-string checks.
- It is **not** our measure of test effectiveness. For that we use defect-revealing tests derived from the specification, and mutation testing (PIT, `../mutation/NOTES.md`).
