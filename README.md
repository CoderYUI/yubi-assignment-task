# High-Precision Bond Pricing Engine

> **Yubi Engineering Campus Challenge — Problem 1**  
> Deterministic, high-throughput fixed-income valuation, yield-to-maturity solving, and risk analytics built with **Java 17** and **Spring Boot 4.1.3**.

![Java](https://img.shields.io/badge/Java-17-orange?style=flat-square)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.3-brightgreen?style=flat-square)
![Tests](https://img.shields.io/badge/Tests-14%20Passing-success?style=flat-square)
![Docker](https://img.shields.io/badge/Docker-Multi--Stage-blue?style=flat-square)

---

### 🌐 Live Demo
**API Base URL:** https://yubi-assignment-task.onrender.com

**Health Check:** https://yubi-assignment-task.onrender.com/api/v1/health

## System Architecture

```mermaid
flowchart LR
    UI["Static Web UI<br/>(frontend/)"] -->|HTTP/JSON /api/v1| API["BondController &<br/>GlobalExceptionHandler"]
    API --> Repo["BondRepository<br/>(ConcurrentHashMap)"]
    API --> Sched["CashFlowScheduleGenerator"]
    API --> Disc["DiscountingEngine"]
    API --> Solver["YieldSolver<br/>(Newton-Raphson + Bisection)"]
    API --> Risk["DurationConvexityCalculator"]
    API --> Elast["ElasticityService"]

    Sched --> DCF["DayCountFactory<br/>(Strategy Pattern)"]
    Disc --> DCF
    Solver --> DCF
    Risk --> DCF

    Disc --> Math["BigDecimalMath<br/>(Deterministic exp/ln)"]
    Solver --> Math
    Risk --> Math
```

---

## Pricing & Yield-Solving Flow

```mermaid
flowchart TD
    A["POST /api/v1/bonds/{id}/yield<br/>(targetCleanPrice, settlementDate)"] --> B["Compute Accrued Interest<br/>targetDirty = clean + accrued"]
    B --> C["Initial Guess: y₀ = couponRate"]
    C --> D{"|PV(yₙ) - targetDirty| ≤ 1e-8?"}
    D -- Yes --> E["Return Converged YTM"]
    D -- No --> F["Compute Analytical Derivative dP/dy"]
    F --> G{"Derivative flat or yₙ₊₁ out of bounds?"}
    G -- No --> H["Newton-Raphson Step:<br/>yₙ₊₁ = yₙ - f(yₙ) / f'(yₙ)"]
    H --> D
    G -- Yes --> I["Bisection Fallback<br/>on (-freq, 2.0]"]
    I --> E
```

---

## One-Command Execution Routine

### Option A: Docker (Builds & runs end-to-end)
```bash
docker build -t yubi-bond-pricing . && docker run -p 8080:8080 yubi-bond-pricing
```

### Option B: Maven Wrapper (Runs all 14 tests & starts API)
```bash
./mvnw test && ./mvnw spring-boot:run
```

### Quick Verification Against Sample Data
Once running on port `8080`, verify health and price a 5-year par bond (`sample-data/sample-bonds.json`):
```bash
curl http://localhost:8080/api/v1/health
```
```bash
curl -X POST http://localhost:8080/api/v1/bonds \
  -H "Content-Type: application/json" \
  -d '{"issueDate":"2025-01-15","maturityDate":"2030-01-15","faceValue":1000,"couponRate":0.06,"frequency":"SEMI_ANNUAL","dayCount":"THIRTY_360"}'
```

---

## REST API Contract (`/api/v1`)

Interactive OpenAPI / Swagger UI is available at **`/swagger-ui.html`** (spec at `/v3/api-docs`), and the web UI is served at **`/`**.

| Method | Endpoint | Description | Success Status |
|---|---|---|---|
| `POST` | `/bonds` | Create bond instrument from term sheet | `201 Created` |
| `GET` | `/bonds/{id}/cashflows` | Generate deterministic coupon & principal schedule | `200 OK` |
| `POST` | `/bonds/{id}/price` | Compute clean price, dirty price, and accrued interest | `200 OK` |
| `POST` | `/bonds/{id}/yield` | Solve YTM via Newton-Raphson (+ bisection fallback) | `200 OK` / `422` |
| `GET` | `/bonds/{id}/risk` | Calculate Macaulay duration, modified duration, convexity | `200 OK` |
| `POST` | `/bonds/{id}/elasticity` | Model order-size liquidity impact on quoted price | `200 OK` |
| `GET` | `/health` | Lightweight liveness check for uptime monitoring | `200 OK` |

All error responses return `{ "error": "...", "message": "...", "timestamp": "..." }` (`400` validation/bad terms, `404` unknown bond, `422` solver non-convergence).

---

## Core Financial Formulations

- **Discounting (Dirty Price):**  
  $$PV = \sum_{i} \frac{CF_i}{(1 + y / f)^{f \cdot t_i}}$$  
  Computed deterministically in `BigDecimal` (`MathContext(20, HALF_UP)`) via `BigDecimalMath.pow`.
- **Day-Count Conventions (Strategy Pattern):**
  - `ACT/360`: actual days / 360
  - `ACT/365 Fixed`: actual days / 365
  - `30/360 (ISDA)`: month-end `31 -> 30` adjustment rules
- **Price Elasticity of Demand (Scoped Model):**  
  $$\text{adjustedPrice} = \text{basePrice} \times \left(1 + \alpha \cdot \frac{\text{orderSize}}{\text{availableLiquidity}}\right)$$

---

## Empirical Benchmarks (10,000 Bonds, JDK 21.0.6)

| Execution Mode | Total Time | Throughput | p50 Latency | p95 Latency | p99 Latency | Checksum |
|---|---|---|---|---|---|---|
| Sequential | `353 ms` | `28,329 bonds/sec` | `27.8 µs` | `80.2 µs` | `120.7 µs` | `11451136.105000` |
| Parallel (`ForkJoinPool`) | `49 ms` | **`204,082 bonds/sec`** | `34.9 µs` | `61.6 µs` | `186.2 µs` | `11451136.105000` |

### Reproducing Benchmarks
`BondPricingBenchmark` consumes every computed `cleanPrice` into a checksum (preventing JIT dead-code elimination) and verifies sequential/parallel parity:
```bash
# Linux / macOS
./mvnw test-compile && java -cp "target/test-classes:target/classes" com.yubi.bondpricing.BondPricingBenchmark

# Windows PowerShell
./mvnw test-compile; java -cp "target/test-classes;target/classes" com.yubi.bondpricing.BondPricingBenchmark
```

---

## Repository Structure

```text
├── README.md
├── SUBMISSION.md
├── Dockerfile
├── pom.xml
├── .github/workflows/keep-alive.yml
├── sample-data/sample-bonds.json
├── frontend/
│   ├── index.html
│   ├── styles.css
│   └── app.js
├── src/main/java/com/yubi/bondpricing/
│   ├── domain/          # Bond, CashFlow, CouponFrequency, DayCountConvention
│   ├── repository/      # Thread-safe ConcurrentHashMap store
│   ├── service/
│   │   ├── daycount/    # Strategy pattern day-count calculators
│   │   └── math/        # Deterministic BigDecimalMath (exp/ln + exact pow)
│   ├── api/             # BondController, HealthController, DTOs, GlobalExceptionHandler
│   └── config/          # Explicit origin CORS configuration
└── src/test/java/com/yubi/bondpricing/
    ├── BondControllerIntegrationTest.java
    ├── BondPricingApplicationTests.java
    ├── BondPricingBenchmark.java
    ├── BondPricingInvariantsTests.java
    └── DayCountControllerTest.java
```
