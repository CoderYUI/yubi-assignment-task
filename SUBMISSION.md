**Submission Header:** Problem 1 – High-Precision Bond Pricing Engine  
**Candidate Name:** Bhaskar Ojha  
**Institution & Roll Identifier:** VIT Bhopal University | 23BEY10012  
**GitHub Repository Link:** https://github.com/CoderYUI/yubi-assignment-task  
**Target Commit Hash:** 245e662aae6657c13ad3f467cc62445592c237b5

## 1. Problem Definition
Construct a deterministic, high-throughput fixed-income pricing engine supporting term-sheet conventions, day-count fractions (`ACT/360`, `ACT/365 Fixed`, `30/360`), cash-flow schedules, yield-to-maturity (YTM) solving, duration/convexity risk metrics, and price elasticity of demand without IEEE-754 floating-point drift.

## 2. Solution Approach with Use Case
An analyst interacts with the engine in four steps:
1. **Define Instrument (`POST /api/v1/bonds`):** Submit dates, face value, coupon rate, frequency, and day-count convention.
2. **Generate Schedule (`GET /api/v1/bonds/{id}/cashflows`):** Build deterministic coupon and principal cash flows backward from maturity.
3. **Price & Risk (`POST /bonds/{id}/price`, `GET /bonds/{id}/risk`):** Compute clean/dirty price, accrued interest, Macaulay/modified duration, and convexity.
4. **Solve YTM & Elasticity (`POST /bonds/{id}/yield`, `POST /bonds/{id}/elasticity`):** Invert market price to YTM and model order-size liquidity impact.

**Decision Trade-Off:** Because "price elasticity of demand" is not a standard bond-pricing formula, we scoped it as a transparent linear market-impact model (`adjustedPrice = basePrice * (1 + α * (orderSize / availableLiquidity))`) rather than an arbitrary order-book simulation.

## 3. User Interface Design
A zero-build static frontend (`frontend/index.html`, `styles.css`, `app.js`) styled with a warm editorial system (`DM Sans` + `JetBrains Mono`, light/dark theme) provides four interactive panels: Term Sheet Builder, Valuation & Yield Solver, Monotonicity & Elasticity, and Cash Flow Ledger, plus a live API health badge.

## 4. System Architecture & Technical Approach
```mermaid
flowchart LR
    API["BondController"] --> Services["Schedule / Discounting / YieldSolver / Risk"]
    Services --> Strategy["DayCountFactory (ACT360, ACT365, 30/360)"]
    Services --> Math["BigDecimalMath (Deterministic exp/ln)"]
```

- **Precision:** All money/rate math uses `BigDecimal` (`MathContext(20, HALF_UP)` internally, scale 6 for outputs). `BigDecimalMath.pow` uses exact `BigDecimal.pow(int)` for integer exponents and a deterministic Taylor-series `exp(p · ln(base))` for fractional exponents.
- **Strategy Pattern:** `DayCountFactory` maps `DayCountConvention` enums via `EnumMap` to stateless `DayCountCalculator` implementations.
- **Root Finding:** `YieldSolver` uses analytical-derivative Newton-Raphson (tolerance `1e-8`, max 100 iterations) with automatic bisection fallback.
- **Concurrency:** Stateless Spring singletons, immutable Java `record`s, and a `ConcurrentHashMap` store enable lock-free parallel pricing.

## 5. Invariants, Concurrency & Edge Conditions
Our JUnit 5 suite (`14` passing tests) empirically proves:

| Invariant / Edge Case | Verified Property |
|---|---|
| Par Bond Identity | `couponRate == yield` (`30/360`, issue date) ⇒ `cleanPrice == faceValue` |
| Strict Monotonicity | Price strictly decreases as yield increases across `[1%, 15%]` |
| Solver Round-Trip | `solveYield(price(bond, y))` recovers `y` within `1e-6` |
| Duration Bounds | `0 < ModDur < MacDur < Maturity` (coupon); `MacDur == Maturity` (zero-coupon) |
| Mid-Period & Concurrency | Exact `dirty = clean + accrued` on mid-coupon dates; identical prices across `1,000` parallel calls |
| Conventions & Errors | ISDA `31 -> 30` adjustment, leap-year `366/365`, HTTP `400`/`404`/`422` handling |

## 6. Empirical Benchmarks & Performance Metrics
Measured via `BondPricingBenchmark` on **JDK 21.0.6** (Java 17 bytecode), pricing **10,000** 5-to-14-year semi-annual bonds after **1,000** JIT warmup iterations (accumulating prices into a parity checksum to prevent JIT dead-code elimination):

| Mode | Total Time | Throughput | p50 | p95 | p99 |
|---|---|---|---|---|---|
| Sequential | `353 ms` | `28,329 bonds/sec` | `27.8 µs` | `80.2 µs` | `120.7 µs` |
| Parallel (`ForkJoinPool`) | `49 ms` | `204,082 bonds/sec` | `34.9 µs` | `61.6 µs` | `186.2 µs` |

Both runs produced the identical checksum `11451136.105000`.

## 7. Trade-Off Analysis & Scalability Limits
- **Trade-Off:** `BigDecimalMath` Taylor-series `exp`/`ln` trades ~5–10× CPU overhead versus `double Math.pow` for cross-platform determinism and zero IEEE-754 drift.
- **10× Scale Bottlenecks & Remediation:** Above 100k HTTP requests/sec, JSON serialization and servlet threads saturate before CPU math. Remediation: enable Virtual Threads (`spring.threads.virtual.enabled=true`), add a batch pricing endpoint (`POST /bonds/batch-price`), and back `BondRepository` with Redis/PostgreSQL for horizontal scaling.

## 8. AI Assistance Audit Log (Mandatory)
- **Tools Used:** Antigravity AI engineering assistant (Gemini) for scaffolding, invariant test design, and UI styling.
- **Flaws Diagnosed & Fixed:**
  1. **Floating-Point Drift:** Initial discounting drafts used `Math.pow(double, double)` for fractional exponents, breaking `BigDecimal` determinism; replaced with `BigDecimalMath.pow()`.
  2. **Spring Boot 4 Test Package:** Initial integration test scaffolding used Spring Boot 3's `@AutoConfigureMockMvc` import (`org.springframework.boot.test.autoconfigure.web.servlet`), failing compilation on Spring Boot 4.1.3; fixed to `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`.
