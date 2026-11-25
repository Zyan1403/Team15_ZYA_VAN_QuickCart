# QuickCart — Work Split (Zyan & Vansh)

**Due:** Wed Dec 2, 10:00 pm · **Rule IDs** refer to `TESTING_STRATEGY.md`

The split follows the system's two halves, so each person owns separate test files (few merge conflicts) and presents what they built in the video.

- **Zyan — Pricing side:** `PricingService` tests, mutation testing, the property-based test, residual risk.
- **Vansh — Ordering side:** `OrderService` integration tests and test doubles, JaCoCo coverage, the AI experiment, defect reports.

## Ownership

| Area | Owner | Files / outputs | Strategy rows |
|---|---|---|---|
| Build setup: `@Tag("defect")` exclusion in `pom.xml`, README run commands | **Zyan** | `pom.xml`, `README.md` | — |
| Pricing unit tests: bulk, GOLD, coupon, shipping, tax, rounding, input validation (BVA, EP, decision tables, parameterized) | **Zyan** | `PricingServiceTest.java`, `InputValidationTest.java` | 1–6, 8, 14 |
| Property-based test (jqwik) | **Zyan** | `PricingPropertiesTest.java` | 7 |
| Mutation testing (PIT): baseline, survivor triage, new tests, after score | **Zyan** | `evidence/mutation/` (before/after reports + `NOTES.md`) | — |
| Ordering integration tests: stock boundary, multi-item, same product on two lines | **Vansh** | `OrderServiceIntegrationTest.java` | 9 |
| Test doubles: mock `PaymentGateway` (never called / exact amount / decline / throws), `InOrder` check | **Vansh** | `OrderServiceMockTest.java` | 10–13 |
| Coverage (JaCoCo): report + interpretation | **Vansh** | `evidence/coverage/` (report + `NOTES.md`) | — |
| AI experiment: prompts, output, running the AI's tests, evaluation | **Vansh** | `evidence/ai/prompts.md`, `relevant-output.md`, `evaluation.md` | — |
| 2 defect reports (tax base; decline still reserves stock) | **Vansh** | `evidence/DEFECTS.md` | — |
| Residual-risk assessment | **Zyan** | `evidence/RESIDUAL_RISK.md` | — |
| Evidence Sheet (≤ 2 pages) | **Both** (Zyan drafts, Vansh reviews) | `Evidence_Sheet.pdf` | — |
| Video script, recording, editing | **Both** | `video.mp4` | — |

**Hand-offs:** Zyan's PIT run needs Vansh's tests merged first, because PIT mutates against the whole suite. The AI experiment targets the **pricing coupon/shipping logic**, so Vansh compares the AI's tests against Zyan's `PricingServiceTest`. That way both members understand both halves, which matters for any oral check.

## Timeline

| Date | Zyan | Vansh |
|---|---|---|
| Wed Nov 25 | pom `defect` tag setup; `PricingServiceTest` (bulk, GOLD, coupon) | `OrderServiceIntegrationTest` (stock boundaries, multi-item, duplicate lines) |
| Thu Nov 26 | `PricingServiceTest` (shipping, tax, rounding) + input validation | `OrderServiceMockTest` (never-called, exact amount, decline, throws, InOrder) |
| Fri Nov 27 | jqwik property test; **merge both test sets** | JaCoCo report + notes; start AI experiment (save prompts and output) |
| Sat Nov 28 | PIT baseline → triage survivors → new tests → PIT after | AI evaluation (coverage, mutants, defects vs. our suite) |
| Sun Nov 29 | Residual-risk write-up; draft Evidence Sheet | Write the 2 defect reports; review Evidence Sheet |
| Mon Nov 30 | **Together:** write the video script, rehearse, time it (4:30–5:30) | ← |
| Tue Dec 1 | **Together:** record the video; fresh-clone check that `mvn test` works | ← |
| Wed Dec 2 | **Together:** final push, submit repo + Evidence Sheet + video before 10:00 pm | ← |

## Video speaking split (≈ 50/50)

| Time | Segment | Speaker |
|---|---|---|
| 0:00–0:30 | Strongest pricing tests: boundary choices (qty 10, $50, $100, coupon dates), parameterized | Zyan |
| 0:30–1:00 | Integration test + mocked `PaymentGateway`: why it's mocked, what is verified | Vansh |
| 1:00–1:20 | JaCoCo coverage and what it does *not* show | Vansh |
| 1:20–2:00 | PIT before/after, one surviving mutant and our response | Zyan |
| 2:00–2:40 | Property-based test | Zyan |
| 2:40–3:50 | AI experiment: what it got right and wrong, evidence | Vansh |
| 3:50–4:20 | Two defects with failing-test evidence | Vansh |
| 4:20–4:40 | Residual risk | Zyan |
| 4:40–5:00 | Conclusion (10 s each) | Both |

**Approximate totals:** Zyan ≈ 2:30, Vansh ≈ 2:30.

## Contribution statement (for the Evidence Sheet; update at the end)

- **Zyan:** build/tag setup; pricing unit, boundary and parameterized tests; property-based test; mutation testing analysis and suite improvements; residual-risk assessment; Evidence Sheet draft.
- **Vansh:** ordering integration tests; test doubles (mocked payment gateway, interaction-order checks); coverage analysis; AI-assisted testing experiment and evaluation; defect reports.

## Working rules

- `git pull` before starting and push at the end of every session; commit under your own account.
- Only edit your own test files. Ask before touching the other person's.
- Defect-revealing tests get `@Tag("defect")` so the main suite stays green for PIT.
- Before recording, each person should be able to explain the other's main tests in one sentence each (oral-check insurance).
