# LiquidityHub — Cross-Cutting Foundation & Architecture

> Study documentation for academic evaluation. Every statement below is grounded in the
> actual source of the LiquidityHub backend (Spring Boot 3.3.4, Java 21). File paths are
> given relative to the project root `c:\Users\2507343\Documents\Liquidity-Hub`.

---

## 1. Purpose & how this layer supports all 8 business modules

LiquidityHub is a **corporate cash and liquidity management platform** (a treasury back-end).
Its functionality is split across eight business modules — Users/Auth, Corporate Entities,
Accounts, Positions/Reports, Cash Pools (sweeping), Placements (term deposits),
Payments, and Intercompany (IC) Loans/Interest — plus a Notifications/Audit substrate.

This document covers the **cross-cutting foundation**: the shared infrastructure that every
one of those modules depends on but that contains no module-specific business logic. It is
the "plumbing" layer:

- **A uniform HTTP contract.** Every controller returns `ApiResponse<T>` on success and the
  `GlobalExceptionHandler` produces `ErrorResponse` on failure, so all 8 modules speak the
  same JSON dialect to the front-end.
- **A uniform persistence base.** Every audited entity extends `BaseEntity`, inheriting
  `created_at` / `updated_at` columns managed by JPA lifecycle callbacks.
- **A uniform error taxonomy.** A small hierarchy of domain exceptions
  (`LiquidityHubException` and subclasses) lets each module signal failures semantically;
  the global handler maps them to HTTP status codes once, centrally.
- **Shared computation utilities.** Money scaling (`MoneyUtil`), interest day-count maths
  (`InterestCalculationUtil`), business-reference generation (`ReferenceGenerator`), JSON
  serialisation (`JsonUtil`), and current-principal resolution (`SecurityUtil`) — all used
  by Placements, IC Loans, Payments, Reports, etc.
- **Shared controls.** `MakerCheckerValidator` enforces the four-eyes principle used by
  Placements, Payments, IC Loans and Pools.
- **Centralised constants.** `AppConstants` and `AuditAction` remove magic numbers/strings.
- **Operational wiring.** Async execution + scheduling (`AsyncConfig`), API documentation
  (`OpenApiConfig`), idempotent bootstrap data (`DataInitializer`), and the
  `TreasuryScheduler` background jobs that drive maturities, accruals and sweeps.

Because this layer is shared, a change here (e.g., to the response envelope or the monetary
scale) is felt consistently by all modules — which is exactly why it is documented
separately and first.

---

## 2. Technology stack & rationale

Defined in `pom.xml`. The project inherits from `spring-boot-starter-parent` **3.3.4**, which
manages versions for the Spring ecosystem so most dependencies are declared without an
explicit `<version>`.

| Dependency | Why it is here |
|---|---|
| `spring-boot-starter-web` | Servlet/Spring MVC stack for the REST controllers and the embedded Tomcat server. |
| `spring-boot-starter-data-jpa` | JPA/Hibernate + repository abstraction for all persistence. |
| `spring-boot-starter-security` | Spring Security 6 for authentication/authorization and password encoding. |
| `spring-boot-starter-validation` | Bean Validation (Jakarta) so request DTOs can be annotated (`@NotNull`, etc.) and trigger `MethodArgumentNotValidException`. |
| `mysql-connector-j` (runtime) | MySQL 8 JDBC driver — the default/production datasource. |
| `h2` (runtime) | In-memory DB for the `local` dev profile so no MySQL/Docker is needed. |
| `lombok` (optional) | Boilerplate reduction (`@Getter/@Setter/@Builder/@Slf4j/@RequiredArgsConstructor`). Version managed by the parent; declared `optional` so it does not leak to downstream consumers and is compile-time only. |
| `jjwt-api` / `jjwt-impl` / `jjwt-jackson` (0.12.6) | JSON Web Token creation/parsing for stateless auth. `-impl` and `-jackson` are `runtime` scope (the API is the only compile-time surface). |
| `springdoc-openapi-starter-webmvc-ui` (2.6.0) | OpenAPI 3 spec + Swagger UI. |
| `mapstruct` (1.6.2) | Compile-time DTO ↔ entity mappers (no reflection at runtime). |
| `spring-boot-starter-test`, `spring-security-test`, `mockito-core` (test) | Testing. |

**Java 21.** Set via `<java.version>21</java.version>` and `<maven.compiler.release>21</maven.compiler.release>`,
and re-asserted on the compiler plugin (`<release>${java.version}</release>`). Java 21 is the
current LTS, and the code uses modern language features such as **pattern matching for
`instanceof`** (e.g. `SecurityUtil`: `instanceof CustomUserDetails userDetails`, and
`instanceof ServletRequestAttributes attributes`).

**Lombok + MapStruct annotation-processor ordering.** This is a known correctness hazard and
the `pom.xml` handles it explicitly in the `maven-compiler-plugin`'s
`<annotationProcessorPaths>`. The order is:

1. `lombok` — generates getters/setters/builders first.
2. `lombok-mapstruct-binding` (0.2.0) — the bridge that makes MapStruct aware of the
   Lombok-generated accessors.
3. `mapstruct-processor` — runs last, so when it generates mapper implementations the
   Lombok accessors already exist for it to call.

If MapStruct ran before Lombok (or without the binding), it would not see the generated
getters/setters and would emit empty/incorrect mappers. The build also sets
`<parameters>true</parameters>` and `-parameters` so real parameter names are retained in
bytecode (used by Spring for binding/reflection). Finally, the `spring-boot-maven-plugin`
**excludes Lombok** from the repackaged fat jar (it is only needed at compile time).

---

## 3. Project structure & layered architecture

The code follows a classic layered (n-tier) Spring architecture. Package layout under
`src/main/java/com/liquidityhub`:

```
LiquidityHubApplication.java      ← @SpringBootApplication entry point
config/                           ← cross-cutting Spring @Configuration (async, OpenAPI, seed)
constants/                        ← AppConstants, AuditAction
controller/                       ← REST endpoints (per module)
dto/  request/  response/         ← request & response DTOs (ApiResponse, ErrorResponse, ...)
entity/  enums/                   ← JPA entities (incl. BaseEntity) and domain enums
exception/                        ← domain exception hierarchy + GlobalExceptionHandler
mapper/                           ← MapStruct DTO ↔ entity mappers
repository/                       ← Spring Data JPA repositories
scheduler/                        ← TreasuryScheduler background jobs
security/                         ← JWT/Spring Security plumbing (e.g. CustomUserDetails)
service/                          ← business logic (incl. NotificationPublisher, SweepService)
util/                             ← MoneyUtil, JsonUtil, ReferenceGenerator, InterestCalculationUtil, SecurityUtil
validator/                        ← MakerCheckerValidator
```

**Layering and the DTO/mapper boundary.**

```
HTTP request
   │
   ▼
Controller  ──(request DTO, @Valid)──► Service ──► Repository ──► Entity (JPA/Hibernate ↔ DB)
   ▲                                      │
   │  ApiResponse<T> (response DTO)       │ MapStruct mapper converts entity ↔ DTO
   └──────────────────────────────────────┘
```

- **Controller** receives a request DTO (validated by `@Valid`, which on failure raises
  `MethodArgumentNotValidException`), delegates to a service, and wraps the result in
  `ApiResponse.success(...)`.
- **Service** holds business logic, is `@Transactional`, throws domain exceptions from the
  `exception/` package, and uses utilities/validators (e.g. `MakerCheckerValidator`,
  `InterestCalculationUtil`).
- **Repository** is a Spring Data JPA interface (custom finders like
  `findByStatus(...)`, `existsByLoan_LoanIdAndAccrualPeriod(...)`).
- **Entity** is the persisted state; entities never cross the HTTP boundary directly — a
  **MapStruct mapper** translates entity ↔ DTO, which keeps the API contract decoupled from
  the schema and prevents over-exposure of internal fields.

**End-to-end request flow (success):** client → controller (`@Valid` request DTO) → service
(`@Transactional`, runs business rules, calls repository) → mapper converts entity → response
DTO → controller wraps in `ApiResponse<T>` → Jackson serialises (non-null only) → 200.

**End-to-end request flow (failure):** any layer throws (validation, domain exception, or
unexpected) → `GlobalExceptionHandler` (`@RestControllerAdvice`) catches it → maps to a
status code → returns `ErrorResponse`. The exception bubbles up; `@Transactional` rolls back
on `RuntimeException` (all the domain exceptions are `RuntimeException` subclasses).

Note: `spring.jpa.open-in-view=false` is set deliberately, so lazy associations must be
resolved inside the service/transaction — mapping to DTOs must happen before the session
closes. This avoids `LazyInitializationException` surprises in the view layer.

---

## 4. The `ApiResponse<T>` envelope and `ErrorResponse`

**`ApiResponse<T>`** — `dto/response/ApiResponse.java`. Generic success envelope returned by
every endpoint.

Fields:
- `boolean success`
- `String message`
- `T data` — the payload (any DTO, list, page, etc.)
- `LocalDateTime timestamp`

Annotations: `@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor` (Lombok) and
`@JsonInclude(JsonInclude.Include.NON_NULL)`.

Static factory methods (all set `timestamp = LocalDateTime.now()`):
- `success(T data)` → `success=true`, message `"Operation completed successfully"`.
- `success(T data, String message)` → `success=true`, custom message.
- `error(String message)` → `success=false`, `data=null`.

**`ErrorResponse`** — `dto/response/ErrorResponse.java`. The error payload produced by
`GlobalExceptionHandler`. Stack traces are never included.

Fields:
- `boolean success` — `@Builder.Default private boolean success = false;` (so even when built,
  it defaults to false).
- `String message`
- `List<String> errors` — *"Populated only for field validation failures."* (otherwise null).
- `LocalDateTime timestamp`

Annotations: same Lombok set + `@JsonInclude(JsonInclude.Include.NON_NULL)`.

Factory methods:
- `of(String message)` → message only (no `errors`).
- `of(String message, List<String> errors)` → message + per-field error list.

**Why `@JsonInclude(NON_NULL)`?** It keeps the wire format tidy: a successful response with no
data omits `data`; an error without field-level problems omits `errors`. This is reinforced
globally by `spring.jackson.default-property-inclusion=non_null` in `application.properties`.
Combined with `spring.jackson.serialization.write-dates-as-timestamps=false`, timestamps
serialise as ISO-8601 strings, not epoch numbers.

---

## 5. `BaseEntity` (audit timestamps)

`entity/BaseEntity.java`:

```java
@Getter @Setter
@MappedSuperclass
public abstract class BaseEntity {
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }
    @PreUpdate protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
```

- **`@MappedSuperclass`** — `BaseEntity` is *not* its own table. Its fields are inlined into
  every concrete entity's table at mapping time, so each domain table gets its own
  `created_at` / `updated_at` columns. (Contrast with `@Inheritance`, which would create a
  shared/joined table — not wanted here.)
- **`@PrePersist` (`onCreate`)** — JPA lifecycle callback fired before the first INSERT; sets
  both timestamps to the same `now()` so they are consistent on creation.
- **`@PreUpdate` (`onUpdate`)** — fired before every UPDATE; refreshes `updatedAt` only.
- **`updatable = false` on `created_at`** — Hibernate excludes it from UPDATE statements, so
  the creation time can never be overwritten.
- **`nullable = false`** on both — DB-level guarantee that audit timestamps always exist.

This gives free, consistent, application-clock auditing to every entity that extends it,
without any service code touching the timestamps.

---

## 6. Exception hierarchy + `GlobalExceptionHandler`

All domain exceptions live in `exception/` and extend a single base, **`LiquidityHubException
extends RuntimeException`** (so they are unchecked and trigger `@Transactional` rollback).
The base's Javadoc states it "defaults to HTTP 422 unless a subclass maps to a more specific
status."

Hierarchy:

```
RuntimeException
   └── LiquidityHubException                  (base; default 422)
         ├── ResourceNotFoundException        → 404
         ├── DuplicateResourceException       → 409
         ├── UnauthorizedOperationException   → 403
         ├── BusinessRuleViolationException   → 422
         ├── MakerCheckerViolationException   → 422
         ├── InsufficientBalanceException     → 422
         ├── InvalidStatusTransitionException → 422
         └── AccountFrozenException           → 422
```

Convenience constructors that build consistent messages:
- `ResourceNotFoundException(resource, field, value)` → `"%s not found with %s: '%s'"`.
- `DuplicateResourceException(resource, field, value)` → `"%s already exists with %s: '%s'"`.
- `InvalidStatusTransitionException(entity, from, to)` → `"%s cannot transition from %s to %s"`.
- `MakerCheckerViolationException()` (no-arg) → `"Creator and approver must be different users"`.

**`GlobalExceptionHandler`** — `exception/GlobalExceptionHandler.java`, annotated
`@RestControllerAdvice @Slf4j`. It centralises *all* exception→HTTP translation. Handlers
(in declaration order):

| Handler | Exception(s) | HTTP status | Body |
|---|---|---|---|
| `handleValidation` | `MethodArgumentNotValidException` | **400** | `ErrorResponse.of("Validation failed", errors)` |
| `handleInvalidSort` | `PropertyReferenceException` | **400** | `"Invalid sort or query property: '<prop>'. Use a valid field name, or leave the sort parameter empty."` |
| `handleNotFound` | `ResourceNotFoundException` | **404** | message |
| `handleDuplicate` | `DuplicateResourceException` | **409** | message |
| `handleUnauthorizedOperation` | `UnauthorizedOperationException` | **403** | message |
| `handleBusinessRule` | `BusinessRuleViolationException`, `MakerCheckerViolationException`, `InsufficientBalanceException`, `InvalidStatusTransitionException`, `AccountFrozenException` | **422** | message |
| `handleDomain` | `LiquidityHubException` (catch-all for the base) | **422** | message |
| `handleAccessDenied` | `AccessDeniedException` (Spring Security) | **403** | `"Access is denied: insufficient privileges"` |
| `handleAuthentication` | `AuthenticationException` (Spring Security) | **401** | `"Authentication failed: " + ex.getMessage()` |
| `handleGeneric` | `Exception` (everything else) | **500** | `"An unexpected error occurred. Please contact support."` |

**How validation errors are formatted.** `handleValidation` pulls
`ex.getBindingResult().getFieldErrors()`, maps each via `formatFieldError` to
`"<field>: <defaultMessage>"`, collects to a `List<String>`, and puts it in
`ErrorResponse.errors`. Example body:

```json
{
  "success": false,
  "message": "Validation failed",
  "errors": ["amount: must be greater than 0", "currency: must not be blank"],
  "timestamp": "2026-06-15T10:30:00"
}
```

**Why stack traces are never exposed.** Each handler **logs** the detail (`log.warn` for
expected business/validation conditions, `log.error("Unhandled exception", ex)` for the
generic 500) but returns only a curated message. For truly unexpected errors the client gets
a generic `"An unexpected error occurred. Please contact support."` — no class names, no
stack frames. This prevents information leakage (a security best practice) while preserving
full diagnostics server-side. The most specific handlers are declared before the broad
`LiquidityHubException` / `Exception` catch-alls so the right status is chosen.

---

## 7. Constants — `AppConstants` & `AuditAction`

Both are `final` classes with a private constructor (utility/constant holders that cannot be
instantiated). Centralising these removes magic numbers and magic strings — the Javadoc on
`AppConstants` explicitly cites **SonarQube compliance**.

**`AppConstants`** (`constants/AppConstants.java`):
- Security/JWT: `AUTH_HEADER="Authorization"`, `TOKEN_PREFIX="Bearer "`,
  `ROLE_PREFIX="ROLE_"`, `CLAIM_ROLE="role"`, `CLAIM_USER_ID="userId"`.
- Audit outcomes: `OUTCOME_SUCCESS="SUCCESS"`, `OUTCOME_FAILURE="FAILURE"`.
- Pagination: `DEFAULT_PAGE_SIZE=10`, `MAX_PAGE_SIZE=50` (mirroring the
  `spring.data.web.pageable.*` properties).
- Money/rate maths: `MONETARY_SCALE=4`, `DAYS_IN_YEAR_365=365`, `DAYS_IN_YEAR_360=360`.

These are referenced directly by the utilities and scheduler (e.g. `MoneyUtil` and
`InterestCalculationUtil` use `MONETARY_SCALE`; the scheduler uses `DAYS_IN_YEAR_365`),
guaranteeing one source of truth for the monetary scale and day-count denominators.

**`AuditAction`** (`constants/AuditAction.java`): ~40 canonical action identifiers grouped by
module (User/Auth, Entity, Account, Positions/Reports, Pools, Placements, Payments, IC Loans,
Notifications) — e.g. `USER_LOGIN`, `ACCOUNT_FROZEN`, `SWEEP_EXECUTED`,
`PLACEMENT_APPROVED`, `INTEREST_ACCRUED`, `PAYMENT_EXECUTED`. The Javadoc explains the
deliberate choice to model these as **`String` constants rather than a Java `enum`**: it keeps
the audit log "forward-compatible with new action types without requiring schema or enum
migrations." A persisted string column does not break when a new action is introduced; an enum
column would require migration and risk failures when reading unknown values.

---

## 8. Utility classes

All utilities are `final` classes with a private constructor. Each is documented below.

### `MoneyUtil` (`util/MoneyUtil.java`)
**Purpose:** guarantee every monetary `BigDecimal` is handled at a single, consistent scale
(`DECIMAL(19,4)`) with `HALF_UP` rounding.
- `scaled(BigDecimal value)` → null-safe (null becomes `ZERO`), returns
  `source.setScale(AppConstants.MONETARY_SCALE /*4*/, RoundingMode.HALF_UP)`.
- `nullToZero(BigDecimal value)` → returns `value` or `BigDecimal.ZERO` if null.

**Why:** money must never be a `double` (binary floating point cannot represent decimal cents
exactly). `BigDecimal` at fixed scale 4 + `HALF_UP` produces deterministic, auditable
arithmetic that matches the `DECIMAL(19,4)` columns.

### `JsonUtil` (`util/JsonUtil.java`)
**Purpose:** serialise small computed structures (FX exposure maps, report metrics) into the
JSON `TEXT` columns used across the schema.
- Holds a single static `ObjectMapper MAPPER`.
- `toJson(Object value)` → `MAPPER.writeValueAsString(value)`; on `JsonProcessingException`
  it rethrows as `BusinessRuleViolationException("Failed to serialise data to JSON: ...")`.

**Why:** wrapping the checked Jackson exception in a domain `RuntimeException` lets callers
ignore checked-exception noise, and the global handler maps it to 422 if it ever escapes.

### `ReferenceGenerator` (`util/ReferenceGenerator.java`)
**Purpose:** produce human-readable, sortable business references for payments, IC loans and
treasury reports.
- Format: `PREFIX-yyyyMMdd-NNNN` (zero-padded sequence).
- `generate(String prefix, LocalDate date, long sequence, int width)` →
  `prefix + "-" + date.format("yyyyMMdd") + "-" + String.format("%0<width>d", sequence)`.

**Why:** date-prefixed, zero-padded references sort lexicographically in chronological order
and are readable to humans (e.g. `PAY-20260615-0007`).

### `InterestCalculationUtil` (`util/InterestCalculationUtil.java`)
**Purpose:** simple-interest computation across three day-count conventions:
`ACTUAL/365`, `ACTUAL/360`, `30/360` (the `InterestBasis` enum: `ACTUAL_365`, `ACTUAL_360`,
`THIRTY_360`). All results are `HALF_UP` at scale 4.

- `dayCount(from, to, basis)`:
  - For `THIRTY_360` → `thirty360DayCount(from, to)` (see below).
  - Otherwise (ACTUAL bases) → `ChronoUnit.DAYS.between(from, to)` (true calendar days).

- `computeInterest(principal, annualRatePercent, from, to, basis)`:
  - `days = dayCount(from, to, basis)`.
  - `yearDenominator = (basis == ACTUAL_365) ? 365 : 360`.
    (So both `ACTUAL_360` **and** `THIRTY_360` use 360; only `ACTUAL_365` uses 365.)
  - `divisor = 100 * yearDenominator` (the 100 converts the percentage rate).
  - **Formula:**

    ```
    interest = principal * annualRatePercent * days
               ───────────────────────────────────────   (rounded HALF_UP, scale 4)
                       100 * yearDenominator
    ```

    i.e. `principal.multiply(rate).multiply(days).divide(100 * yearDenom, 4, HALF_UP)`.

- **30/360 day count (`thirty360DayCount`)** — the US/NASD 30/360 simplification:

  ```
  d1 = from.dayOfMonth;   if (d1 == 31) d1 = 30;
  d2 = to.dayOfMonth;     if (d2 == 31 && d1 == 30) d2 = 30;
  days = 360*(to.year - from.year) + 30*(to.month - from.month) + (d2 - d1)
  ```

  Every month is treated as 30 days and the year as 360 days; day-31 is clamped to 30
  (the second clamp only applies when the first day already became 30).

**Why three conventions:** different instruments/jurisdictions quote interest on different
bases; supporting all three lets the placements and IC-loan modules compute interest exactly
as a counterparty would. Note the scheduler's `accrueMonthlyInterest` performs its own inline
ACTUAL/365-style monthly accrual (`outstanding * rate * daysInMonth / (100 * 365)`), using the
same constants and rounding — consistent with this util's conventions.

### `SecurityUtil` (`util/SecurityUtil.java`)
**Purpose:** resolve the currently authenticated principal and request metadata from the
`SecurityContextHolder` / request context — used pervasively for auditing and ownership checks.
- `getCurrentUser()` → reads `SecurityContextHolder.getContext().getAuthentication()`; if
  authenticated and the principal is a `CustomUserDetails` (pattern-match `instanceof`),
  returns it; else `null`.
- `getCurrentUserId()` → `CustomUserDetails.getUserId()` or `null`.
- `getCurrentUserEmail()` → `getUsername()` or `null`.
- `getCurrentUserEntityId()` → `getEntityId()` or `null` (the user's corporate entity).
- `getClientIp()` → if a `ServletRequestAttributes` is available, prefers the first value in
  the `X-Forwarded-For` header (proxy-aware), otherwise `request.getRemoteAddr()`; `null`
  outside a request scope.

**Why:** centralising principal resolution keeps controllers/services from re-deriving the
current user, and the `X-Forwarded-For` handling makes audit IPs correct behind a load
balancer/reverse proxy.

---

## 9. `MakerCheckerValidator`

`validator/MakerCheckerValidator.java` — a `final` class, private constructor, one static
method:

```java
public static void validate(Long makerUserId, Long checkerUserId) {
    if (makerUserId != null && makerUserId.equals(checkerUserId)) {
        throw new MakerCheckerViolationException();
    }
}
```

**The rule (four-eyes / segregation of duties):** the user who *creates* (maker) a record must
not be the same user who *approves* (checker) it. If both IDs are non-null and equal, it throws
`MakerCheckerViolationException` (no-arg → message `"Creator and approver must be different
users"`), which the global handler maps to **422**.

**Where it is used:** in the approval flows of modules that require dual control — Placements
(`PLACEMENT_APPROVED`), Payments (`PAYMENT_APPROVED`), Intercompany Loans (`LOAN_APPROVED`)
and pool/rollover approvals — i.e. wherever an `approve(...)` service method runs before
transitioning a record out of a "pending" state. Centralising the check guarantees identical
enforcement everywhere. (The null-guard means it is a no-op until a checker is actually
supplied.)

---

## 10. Config

### `AsyncConfig` (`config/AsyncConfig.java`)
`@Configuration @EnableAsync @EnableScheduling`. Two responsibilities:
- **`@EnableAsync`** turns on Spring's `@Async` processing (used by the audit subsystem and
  notification publishing so they run off the request thread).
- **`@EnableScheduling`** turns on `@Scheduled` (drives `TreasuryScheduler`).
- Defines a **bounded** `Executor` bean explicitly named `taskExecutor`:

  ```java
  ThreadPoolTaskExecutor: corePoolSize=2, maxPoolSize=5, queueCapacity=100,
                          threadNamePrefix="async-"
  ```

The class Javadoc explains the naming choice: the bean is named **`taskExecutor`** so Spring
selects it as the default for `@Async`, *"and does not fall back to an unbounded executor once
the scheduling `taskScheduler` bean is also present."* A bounded pool with a finite queue
protects the JVM from unbounded thread/queue growth under load; the `async-` prefix makes the
threads identifiable in logs/thread dumps.

### `OpenApiConfig` (`config/OpenApiConfig.java`)
`@Configuration` exposing an `OpenAPI` bean (`liquidityHubOpenAPI`). It sets API
title/description/version/contact and, crucially, registers an HTTP **Bearer JWT** security
scheme named `bearerAuth`:

```java
new SecurityScheme().name("bearerAuth").type(HTTP).scheme("bearer").bearerFormat("JWT")
```

and adds it as a global `SecurityRequirement`. This makes Swagger UI show the **Authorize**
button so evaluators can paste a JWT and exercise protected endpoints. Swagger UI path,
api-docs path and operation sorting are configured in `application.properties`
(`/swagger-ui.html`, `/v3/api-docs`, `operationsSorter=method`).

### `DataInitializer` (`config/DataInitializer.java`)
`@Component @RequiredArgsConstructor @Slf4j`, implements `CommandLineRunner`, method
`run(...)` is `@Transactional`. **Idempotent seeding:**
- Guard: `if (userRepository.count() > 0) { ...skip... return; }` — only seeds when the user
  table is empty, so restarts never create duplicates.
- Otherwise it saves a **root `CorporateEntity`** ("LiquidityHub Group Holdings",
  registration `REG-0001`, country `GB`, currency `GBP`, region `EMEA`, status `ACTIVE`) and a
  **default `TREASURY_ADMIN` user** (`admin@liquidityhub.com` / `Admin@123`), with the
  password run through the injected `PasswordEncoder` (BCrypt-style hash, never plaintext) and
  linked to the root entity.

**Why:** the platform is immediately usable on first start (you can log in as the admin), and
the count-based guard makes the bootstrap safe to run on every boot. Because seeding is done
in Java (not SQL scripts), `application.properties` sets `spring.sql.init.mode=never`.

---

## 11. `TreasuryScheduler`

`scheduler/TreasuryScheduler.java` — `@Component @RequiredArgsConstructor @Slf4j`. Four
`@Scheduled` jobs (cron expressions are Spring 6-field `sec min hour day-of-month month
day-of-week`, server-local time). Constructor-injected collaborators: placement/loan/
interest/pool repositories, `SweepService`, `NotificationPublisher`.

| Method | Cron | Schedule | What it does |
|---|---|---|---|
| `processPlacementMaturities` | `0 0 18 * * *` | Daily 18:00 | Loads `ACTIVE` placements; for each, `daysToMaturity = DAYS.between(today, maturityDate)`. If `<= 0` → status `MATURED`, save, notify maker (HIGH, PLACEMENT) with principal/currency/expected interest. If `== 7` → reminder notification (MEDIUM). Logs counts. `@Transactional`. |
| `accrueMonthlyInterest` | `0 0 1 1 * *` | Monthly, 1st at 01:00 | For the **previous** month (`YearMonth.now().minusMonths(1)`), loads loans in (`ACTIVE`, `PARTIALLY_REPAID`). Skips any loan that already has an accrual for that period (`existsByLoan_LoanIdAndAccrualPeriod` → idempotent). Else computes `outstanding * rate * daysInMonth / (100 * 365)` (HALF_UP, scale 4), saves an `IntercompanyInterest` (`ACCRUED`, settled 0), notifies maker. `@Transactional`. |
| `flagOverdueInterest` | `0 0 2 * * *` | Daily 02:00 | Loads `ACCRUED` interest; flags as `OVERDUE` any whose `accrualPeriod < currentPeriod` (string compare of `YYYY-MM`) **and** whose `settledAmount < accruedAmount`. Notifies maker (HIGH). `@Transactional`. |
| `runEndOfDaySweeps` | `0 30 18 * * *` | Daily 18:30 | Iterates all pools; skips unless `status == ACTIVE && sweepFrequency == EOD && poolType != NOTIONAL` (notional pools have no physical cash movement). For each eligible pool calls `sweepService.executeSweep(poolId)`. **Not** `@Transactional` at the method level — each sweep is its own unit. |

**Failure isolation.** The first three jobs wrap their whole body in `try { ... } catch
(Exception ex) { log.error(...); }`, so a failure is logged but never propagates out of the
scheduled method (which would otherwise suppress future executions or surface as an
uncaught scheduler error). `runEndOfDaySweeps` isolates per-pool: the `try/catch` is *inside*
the loop, so one failing pool is logged and the loop continues sweeping the rest. As the class
Javadoc states, "each job is fully self-contained and isolates its own failures so it can
never affect the others or interrupt the application." Each job ends with an `INFO` summary
log line.

---

## 12. Build & run

**Maven wrapper.** The repo ships `mvnw` (Unix), `mvnw.cmd` (Windows) and
`.mvn/wrapper/maven-wrapper.properties`. The wrapper downloads and uses a pinned Maven version
on demand, so a developer/CI runner does **not** need Maven pre-installed — `./mvnw` (or
`mvnw.cmd` on Windows) bootstraps the exact, reproducible build tool version.

**Two profiles / datasources:**

- **Default (production-like) — MySQL 8.** From `application.properties`:
  `spring.datasource.url=jdbc:mysql://localhost:3306/liquidityhub?...createDatabaseIfNotExist=true...`,
  user/pass `root`/`root`, dialect `MySQLDialect`, `ddl-auto=update` (evolve schema, keep
  data), `open-in-view=false`. **Port 8080.** JWT secret + 24h expiration (`86400000` ms) are
  defined here. Pagination default 10 / max 50.

- **`local` (no-MySQL dev) — H2 in-memory.** From `application-local.properties`: H2 URL
  `jdbc:h2:mem:liquidityhub;MODE=MySQL;DB_CLOSE_DELAY=-1;...` (MySQL-compat mode so the
  MySQL-style column types are accepted), driver `org.h2.Driver`, user `sa`/blank, dialect
  `H2Dialect`, `ddl-auto=create` (schema rebuilt each start; **data resets every restart**).
  **Port 8081** (the comment notes 8080 is taken by Jenkins on the dev machine).

  Activate with:
  ```
  mvnw spring-boot:run "-Dspring-boot.run.profiles=local"
  ```

**Ports summary:** default profile → **8080**; `local` profile → **8081**.
Swagger UI: `http://<host>:<port>/swagger-ui.html`.

---

## 13. Complete file inventory

**Build & config**
- `pom.xml`
- `src/main/resources/application.properties`
- `src/main/resources/application-local.properties`
- `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`

**Entry point**
- `src/main/java/com/liquidityhub/LiquidityHubApplication.java`

**Response DTOs**
- `src/main/java/com/liquidityhub/dto/response/ApiResponse.java`
- `src/main/java/com/liquidityhub/dto/response/ErrorResponse.java`

**Entity base**
- `src/main/java/com/liquidityhub/entity/BaseEntity.java`

**Exceptions**
- `src/main/java/com/liquidityhub/exception/LiquidityHubException.java`
- `src/main/java/com/liquidityhub/exception/ResourceNotFoundException.java`
- `src/main/java/com/liquidityhub/exception/DuplicateResourceException.java`
- `src/main/java/com/liquidityhub/exception/BusinessRuleViolationException.java`
- `src/main/java/com/liquidityhub/exception/MakerCheckerViolationException.java`
- `src/main/java/com/liquidityhub/exception/InsufficientBalanceException.java`
- `src/main/java/com/liquidityhub/exception/InvalidStatusTransitionException.java`
- `src/main/java/com/liquidityhub/exception/AccountFrozenException.java`
- `src/main/java/com/liquidityhub/exception/UnauthorizedOperationException.java`
- `src/main/java/com/liquidityhub/exception/GlobalExceptionHandler.java`

**Constants**
- `src/main/java/com/liquidityhub/constants/AppConstants.java`
- `src/main/java/com/liquidityhub/constants/AuditAction.java`

**Utilities**
- `src/main/java/com/liquidityhub/util/MoneyUtil.java`
- `src/main/java/com/liquidityhub/util/JsonUtil.java`
- `src/main/java/com/liquidityhub/util/ReferenceGenerator.java`
- `src/main/java/com/liquidityhub/util/InterestCalculationUtil.java`
- `src/main/java/com/liquidityhub/util/SecurityUtil.java`

**Validator**
- `src/main/java/com/liquidityhub/validator/MakerCheckerValidator.java`

**Config**
- `src/main/java/com/liquidityhub/config/AsyncConfig.java`
- `src/main/java/com/liquidityhub/config/OpenApiConfig.java`
- `src/main/java/com/liquidityhub/config/DataInitializer.java`

**Scheduler**
- `src/main/java/com/liquidityhub/scheduler/TreasuryScheduler.java`

**Referenced (not in this layer but cited above)**
- `src/main/java/com/liquidityhub/entity/enums/InterestBasis.java`
- `src/main/java/com/liquidityhub/security/CustomUserDetails.java`
- `service/NotificationPublisher`, `service/SweepService`, repositories under `repository/`

---

## 14. Evaluator Q&A

**Q1. Why `BigDecimal` and `DECIMAL(19,4)` for money instead of `double`?**
`double`/`float` are binary floating point and cannot represent decimal fractions like 0.10
exactly, so they accumulate rounding error — unacceptable for financial ledgers.
`BigDecimal` is arbitrary-precision decimal. `MoneyUtil.scaled(...)` pins every amount to
scale 4 (`MONETARY_SCALE`) with `RoundingMode.HALF_UP`, matching the `DECIMAL(19,4)` columns:
19 total significant digits, 4 after the decimal point — enough range for large corporate
balances while keeping deterministic, auditable arithmetic.

**Q2. Why constructor injection (`@RequiredArgsConstructor`) rather than `@Autowired` fields?**
`DataInitializer` and `TreasuryScheduler` use Lombok's `@RequiredArgsConstructor` to inject
their `final` collaborators via the constructor. Constructor injection makes dependencies
explicit and mandatory, allows the fields to be `final` (immutable, thread-safe), makes the
class trivially unit-testable (pass mocks to the constructor), and avoids the circular-
dependency and partially-initialised-bean pitfalls of field injection. It is the Spring team's
recommended style.

**Q3. Why are service/scheduler methods `@Transactional`?**
A treasury operation often touches multiple rows/tables (e.g. accrue interest + save +
notify). `@Transactional` wraps them in one DB transaction that **commits atomically or rolls
back entirely** on a `RuntimeException`. Because every domain exception extends
`LiquidityHubException extends RuntimeException`, a thrown business rule automatically rolls
back partial work — no half-applied state. The scheduler's `accrueMonthlyInterest` relies on
this for consistency, and its idempotency check (`existsByLoan_LoanIdAndAccrualPeriod`) keeps
re-runs safe.

**Q4. Why is auditing/notification done asynchronously (`@Async` + the `taskExecutor`)?**
Audit logging and notifications are side effects that should not slow down or fail the user's
request. Running them on the bounded `taskExecutor` (core 2, max 5, queue 100) off the request
thread keeps API latency low and decouples the audit write from the business transaction. The
pool is **bounded** so a burst cannot exhaust threads/memory; naming the bean `taskExecutor`
ensures Spring uses it (not an unbounded default) once the scheduling `taskScheduler` also
exists.

**Q5. How does the JSON error contract work end to end?**
Any exception is caught by `GlobalExceptionHandler` (`@RestControllerAdvice`). It logs the
detail server-side and returns a `ResponseEntity<ErrorResponse>` with a mapped status. The
body always has `success=false`, a safe `message`, a `timestamp`, and — only for bean-
validation failures — an `errors` list of `"<field>: <message>"` strings. `@JsonInclude(
NON_NULL)` omits the `errors` field when absent. Clients therefore get one predictable shape
for every failure, regardless of which module or layer raised it.

**Q6. Why never expose stack traces?**
Stack traces reveal internal class names, library versions and code paths that help an
attacker, and they are meaningless to API consumers. The handler logs the full exception
(`log.error("Unhandled exception", ex)` for 500s) for operators, but returns only a curated
message — generic (`"An unexpected error occurred. Please contact support."`) for unexpected
errors. This balances debuggability with security and a clean contract.

**Q7. Why `GenerationType.IDENTITY` for primary keys (as used by the entities)?**
LiquidityHub targets MySQL (and H2 in MySQL mode), whose native auto-increment columns map to
JPA `GenerationType.IDENTITY`. IDENTITY lets the database assign the surrogate key on INSERT,
which is simple and works with MySQL's `AUTO_INCREMENT`. (Trade-off: IDENTITY prevents JDBC
batch-inserts because the ID is only known after each INSERT — acceptable here given the
transactional, low-batch workload.)

**Q8. What does `@MappedSuperclass` do, and why use it for `BaseEntity`?**
`@MappedSuperclass` makes `BaseEntity` a mapping template, not a table. Its `created_at` /
`updated_at` columns and `@PrePersist`/`@PreUpdate` callbacks are inherited into every concrete
entity's own table. This gives consistent audit timestamps everywhere with zero per-entity
code and **without** a shared inheritance table or polymorphic queries (which `@Inheritance`
would impose).

**Q9. How does the Maven wrapper avoid installing Maven?**
`mvnw`/`mvnw.cmd` are bootstrap scripts that read `.mvn/wrapper/maven-wrapper.properties` for a
pinned Maven distribution URL/version, download it into a local cache on first use, then
delegate the build to that exact version. CI and new developers run `./mvnw ...` without any
global Maven install, guaranteeing everyone builds with the same tool version (reproducible
builds).

**Q10. Why is the Lombok/MapStruct annotation-processor order specified explicitly?**
MapStruct generates mapper code by *calling* getters/setters. If Lombok hasn't generated those
accessors yet, MapStruct produces broken/empty mappers. The `pom.xml` lists processors as
lombok → lombok-mapstruct-binding → mapstruct-processor so Lombok runs first, the binding makes
MapStruct aware of Lombok-generated members, and MapStruct runs last. `-parameters` is also set
so parameter names survive compilation.

**Q11. Why model `AuditAction` as String constants instead of an `enum`?**
A persisted enum column couples the DB to the Java enum: adding an action needs a code change
and reading an unknown value (after a rollback/old-node) can throw. String constants keep the
audit log forward-compatible — new actions are just new strings, no schema/enum migration —
while still giving compile-time, typo-free references in code. This is stated explicitly in the
class Javadoc.

**Q12. How are the three interest day-count conventions different, with the exact formula?**
`computeInterest = principal * ratePercent * days / (100 * yearDenominator)`, HALF_UP scale 4.
The variables that change per basis: **ACTUAL/365** uses actual calendar days
(`ChronoUnit.DAYS.between`) and denominator 365; **ACTUAL/360** uses actual days but
denominator 360 (so it yields slightly more interest than ACTUAL/365 for the same period);
**30/360** uses the `thirty360DayCount` (every month = 30 days, day-31 clamped to 30) and
denominator 360. The `100` converts the percentage rate to a fraction.

**Q13. What exactly is the maker-checker rule and where is it enforced?**
Segregation of duties: the creator (maker) of a record must not also approve it (checker).
`MakerCheckerValidator.validate(makerUserId, checkerUserId)` throws
`MakerCheckerViolationException` (→ 422) when both IDs are non-null and equal. It is invoked in
the approval paths of Placements, Payments, IC Loans and pool/rollover approvals, giving
identical four-eyes enforcement across modules from one place.

**Q14. Why `spring.jpa.open-in-view=false`, and what does it imply for the code?**
Open-Session-In-View keeps the Hibernate session open through view rendering, which hides lazy
loads and can cause N+1 queries and DB connections held during serialisation. Disabling it
forces lazy associations to be resolved inside the service transaction. In LiquidityHub this is
why entities are mapped to DTOs (via MapStruct) before the transaction ends — preventing
`LazyInitializationException` and making query behaviour explicit and performant.

**Q15. How can the app run with no MySQL installed, and what is the catch?**
The `local` profile (`application-local.properties`) swaps the datasource to H2 in-memory in
MySQL-compatibility mode (`MODE=MySQL`) with `ddl-auto=create`, on port 8081. No MySQL/Docker
needed. Catch: it is `create`, so the schema is rebuilt and **all data is wiped on every
restart** — fine for development/testing, not for persistence. Activate with
`mvnw spring-boot:run "-Dspring-boot.run.profiles=local"`.

**Q16. Why is `taskExecutor` bounded, and what happens when the queue fills?**
`corePoolSize=2, maxPoolSize=5, queueCapacity=100`. Under load, tasks queue (up to 100) and the
pool grows to at most 5 threads; this caps resource use so async side effects can't exhaust the
JVM. If the queue and max pool are both saturated, the default `ThreadPoolTaskExecutor` reject
policy (`AbortPolicy`) applies — a controlled rejection rather than unbounded growth, which is
the intended safety behaviour for non-critical audit/notification work.

---

## 15. Design decisions & trade-offs

- **Uniform envelope (`ApiResponse`/`ErrorResponse`).** *Pro:* one predictable contract for
  the whole API; trivial client handling. *Trade-off:* slight payload overhead and the success
  flag duplicates the HTTP status.
- **Centralised exception handling with a domain hierarchy.** *Pro:* status mapping lives in
  one place; services throw semantic exceptions; no leaked stack traces. *Trade-off:* the
  default base maps to 422, so a new exception type without an explicit handler silently
  inherits 422 until added to `handleBusinessRule` or given its own handler.
- **`String` audit actions over enum.** *Pro:* forward-compatible, migration-free. *Trade-off:*
  weaker compile-time exhaustiveness (a typo in a literal would not be caught — mitigated by
  the `AuditAction` constants).
- **Application-clock timestamps in `BaseEntity` (`LocalDateTime.now()`).** *Pro:* simple, no
  DB-clock dependency. *Trade-off:* `LocalDateTime` has no timezone; relies on a consistent
  server timezone (the DB URL pins `serverTimezone=UTC`, and cron is server-local).
- **`@MappedSuperclass` + `IDENTITY` keys.** *Pro:* simple, MySQL-native. *Trade-off:* IDENTITY
  disables JDBC insert batching.
- **`open-in-view=false` + MapStruct DTO mapping.** *Pro:* explicit, performant, no lazy-load
  leaks into the view. *Trade-off:* more discipline required — mapping must happen inside the
  transaction.
- **Bounded async pool.** *Pro:* protects the JVM, isolates side effects from request latency.
  *Trade-off:* under extreme load async tasks can be rejected; acceptable for audit/notify, but
  not a guaranteed-delivery queue.
- **Scheduler with per-job/per-item failure isolation.** *Pro:* one bad record/pool can't halt
  the platform; jobs are idempotent. *Trade-off:* failures are only surfaced via logs (no retry
  or dead-letter mechanism), and cron is hard-coded (the Javadoc notes it could be externalised
  to properties).
- **Idempotent Java seeding (`DataInitializer`).** *Pro:* usable on first boot, safe on
  restart, password always hashed. *Trade-off:* a well-known default admin credential
  (`admin@liquidityhub.com` / `Admin@123`) must be changed before any real deployment.
- **Maven wrapper + dual profiles.** *Pro:* reproducible builds without local Maven, and a
  zero-infrastructure dev mode (H2). *Trade-off:* H2-in-MySQL-mode is not 100% identical to
  MySQL, so some MySQL-specific behaviour can only be validated against the default profile.
