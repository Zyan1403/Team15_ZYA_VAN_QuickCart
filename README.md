# QuickCart: Testing and Quality Evaluation (Team 15)

**Team:** Zyan (ZYA) and Vansh (VAN), EECS4313 Fall 2026, Section E.

QuickCart is a small Java ordering system: pricing, discounts, coupons, shipping, tax, inventory and payment. This repository holds our tests of it and the evidence we collected. `PROJECT_SPECIFICATION.md` is the authoritative behaviour. Where the code disagrees with it, we treat that as a defect. **The production code under `src/main` is unchanged from the starter.**

## Requirements

- **Java 21.** JaCoCo 0.8.12 cannot read Java 25 class files, so `mvn test` reports errors on Java 25.
- Maven 3.9+
- JUnit 5, Mockito, jqwik, JaCoCo and PIT are declared in `pom.xml` and download automatically.

## Running the tests

| What | Command |
|---|---|
| Main suite (all pass) + JaCoCo report | `mvn clean test` |
| Defect-revealing tests (expected to **fail**) | `mvn test -Dgroups=defect -DexcludedGroups=` |
| Mutation testing, default mutators | `mvn clean test-compile org.pitest:pitest-maven:mutationCoverage` |
| Mutation testing, all mutators | add `-Dmutators=ALL` to the command above |

Tests that expose a defect fail against the current code, so they are tagged `defect`. They are excluded from the main suite and from PIT, because PIT needs a passing suite. Run them separately with the second command. Reports are written to `target/site/jacoco/` (coverage) and `target/pit-reports/` (mutation).

## Tests (`src/test/java/edu/testing/quickcart/`)

| File | What it covers |
|---|---|
| `service/PricingServiceTest.java` | Pricing rules 1-8: boundary values, equivalence classes, decision tables, parameterized tests |
| `service/InputValidationTest.java` | Rejection of invalid input (empty cart, quantity ≤ 0, negative price, unsupported province) |
| `service/PricingPropertiesTest.java` | jqwik properties over generated carts, tiers, coupons and provinces (merchandise ≥ 0, shipping rule, tax base, total) |
| `service/OrderServiceIntegrationTest.java` | Integration of real `OrderService` + `PricingService` + `InMemoryInventory`: stock boundaries, multi-item carts, same product on two lines |
| `service/OrderServiceMockTest.java` | Mocked `PaymentGateway`: never called when out of stock, exact amount charged, decline, gateway throws, authorize-before-reserve order |
| `infra/InMemoryInventoryTest.java` | The in-memory inventory used by the integration tests |
| `SmokeTest.java` | Build sanity check from the starter |

## Evidence (`evidence/`)

| Path | Contents |
|---|---|
| `SPEC_RULES.md` | Spec rules, thresholds and error cases, with the rule IDs used in the tests |
| `TESTING_STRATEGY.md` | Risk-based strategy: which technique for which behaviour, and why |
| `CODE_REVIEW_NOTES.md` | Static review of the code against the spec (defect candidates) |
| `DEFECTS.md` | The two defect reports |
| `coverage/` | JaCoCo report (`report/index.html`) and interpretation (`NOTES.md`) |
| `mutation/` | PIT reports (baseline and after, default and all mutators), survivor triage and scores (`NOTES.md`) |
| `ai/` | AI experiment: `prompts.md`, `relevant-output.md`, `evaluation.md`, plus the script and results used to evaluate the AI's tests |
| `WORK_SPLIT.md` | Who did what |
