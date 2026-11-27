# Module 2.5 — Short-Term Investment & Placement Management

> Academic study documentation for **LiquidityHub** (Spring Boot 3.3 / Java 21 treasury backend).
> Everything below is grounded in the actual source under `src/main/java/com/liquidityhub/`. No code was modified.

---

## 1. Purpose & Business Context

A corporate treasury rarely holds its cash balances flat in current accounts. Idle operating cash is **parked** in short-term investment instruments to earn interest income while preserving liquidity. Module 2.5 is the LiquidityHub subsystem that records, controls and tracks those investments — called **placements**.

The supported instruments (see `PlacementType`) are the classic short-term treasury vehicles:

- **Fixed deposit** (`FIXED_DEPOSIT`) — cash locked with a bank for a fixed term at a fixed rate.
- **Call deposit** (`CALL_DEPOSIT`) — interest-bearing deposit redeemable on demand / short notice.
- **Money-market** (`MONEY_MARKET`) — money-market fund / instrument placement.
- **Treasury bill** (`TREASURY_BILL`) — short-dated government paper.

The module covers the full life of such an investment:

1. **Placement creation** — an analyst books a placement (principal, rate, term, day-count basis). The system computes the **expected interest income** server-side.
2. **Maker-checker approval** — a manager (a *different* user) approves it, moving it from pending to active. This separation of duties is the central control of the module.
3. **Maturity tracking** — a scheduled job marks placements as matured on/after their maturity date and sends advance maturity reminders. The **maturity ladder** view aggregates active placements by time-to-maturity for liquidity planning.
4. **Rollover** — at/near maturity an active placement can be *rolled over* into a successor placement with fresh terms (new principal, rate, maturity), again under maker-checker.
5. **Pre-mature withdrawal** — an active placement can be broken early (`PRE_MATURELY_WITHDRAWN`).

Business value: visibility of interest income, control over who can commit cash, and a forward view of when cash returns (the ladder) so the treasury can plan funding and reinvestment.

---

## 2. Domain Theory

**Principal** — the amount of cash placed (`Placement.principal`, `DECIMAL(19,4)`).

**Interest rate** — the annualised nominal rate as a *percentage* (`Placement.interestRate`, `DECIMAL(7,4)`; e.g. `4.2500` means 4.25 % p.a.).

**Day-count convention (basis)** — interest accrues over a number of days, but the *number of days* and the *days-in-year denominator* depend on a market convention. LiquidityHub supports three (`InterestBasis`):

- **ACTUAL/365** — actual calendar days elapsed; year denominator 365.
- **ACTUAL/360** — actual calendar days elapsed; year denominator 360 (common for money-market instruments).
- **30/360** — every month treated as 30 days, every year as 360 days, with an end-of-month adjustment for the 31st.

**Maturity** — the date the placement returns principal (plus interest). The system enforces *maturity strictly after placement date*.

**Simple interest** — this module accrues **simple** (non-compounding) interest for the period:
`interest = principal × rate% × days / (100 × yearDenominator)`.

**Maker-checker (separation of duties / four-eyes principle)** — the user who *creates* a financial instruction (the *maker*) must not be the user who *approves* it (the *checker*). This prevents a single individual from committing corporate cash unilaterally and is a standard treasury/banking control. In this module it is enforced for both placement approval and rollover execution.

**Maturity ladder** — a liquidity-management concept: active placements are grouped into time buckets by their days-to-maturity (0–7, 8–30, 31–90, 91–180, 181–365, 365+), with per-bucket totals of principal and expected interest. The ladder shows when, and how much, cash is expected to flow back — supporting reinvestment and funding decisions.

---

## 3. Request Flow

```
HTTP request
   -> PlacementController              (/api/v1/placements, @PreAuthorize RBAC, @Valid DTO)
      -> PlacementService (interface)
         -> PlacementServiceImpl       (@Transactional business logic)
            -> EntityAccessGuard       (entity-scoping)
            -> InterestCalculationUtil (server-side expected interest)
            -> MakerCheckerValidator   (four-eyes on approve / rollover-approve)
            -> MoneyUtil               (consistent DECIMAL(19,4) scaling)
            -> PlacementRepository / PlacementRolloverRepository (JPA persistence)
            -> AuditService            (PLACEMENT_* / ROLLOVER_* audit records)
            -> NotificationPublisher   (PLACEMENT notifications)
            -> PlacementMapper / RolloverMapper (entity -> response DTO)
      <- ApiResponse<...>              (wrapped success envelope)

TreasuryScheduler.processPlacementMaturities()  (daily 18:00, out of band)
   -> PlacementRepository.findByStatus(ACTIVE)  -> mark MATURED / send reminders
```

All write paths are wrapped in `@Transactional`; reads use `@Transactional(readOnly = true)`. Validation runs in three layers: bean validation on the DTO (`@Valid`), business-rule guards in the service, and the maker-checker validator at approval time.

---

## 4. Data Model

### 4.1 `Placement` (table `placements`)

Extends `BaseEntity` (adds `created_at` / `updated_at`, managed by JPA `@PrePersist` / `@PreUpdate`).

| Field | Column | Type / JPA | Constraints | Notes |
|-------|--------|------------|-------------|-------|
| `placementId` | `placement_id` | `Long`, `@Id @GeneratedValue(IDENTITY)` | PK | Auto-increment |
| `entity` | `entity_id` | `CorporateEntity`, `@ManyToOne(LAZY, optional=false)` | `nullable=false` FK | Owning corporate entity |
| `bankAccount` | `bank_account_id` | `BankAccount`, `@ManyToOne(LAZY, optional=false)` | `nullable=false` FK | Funding/settlement account |
| `placementType` | `placement_type` | `PlacementType`, `@Enumerated(STRING)` | `nullable=false`, `length=30` | Instrument type |
| `principal` | `principal` | `BigDecimal` | `nullable=false`, `precision=19, scale=4` | Amount placed |
| `currency` | `currency` | `String` | `nullable=false`, `length=5` | ISO currency code |
| `interestRate` | `interest_rate` | `BigDecimal` | `nullable=false`, **`precision=7, scale=4`** | Annual % rate |
| `interestBasis` | `interest_basis` | `InterestBasis`, `@Enumerated(STRING)` | `nullable=false`, `length=20` | Day-count convention |
| `placementDate` | `placement_date` | `LocalDate` | `nullable=false` | Start date |
| `maturityDate` | `maturity_date` | `LocalDate` | `nullable=false` | End date (must be after start) |
| `expectedInterest` | `expected_interest` | `BigDecimal` | `nullable=false`, `precision=19, scale=4` | **Computed server-side** |
| `makerUser` | `maker_user_id` | `User`, `@ManyToOne(LAZY, optional=false)` | `nullable=false` FK | Creator |
| `checkerUser` | `checker_user_id` | `User`, `@ManyToOne(LAZY)` | nullable FK | Approver (null until approved) |
| `status` | `status` | `PlacementStatus`, `@Enumerated(STRING)` | `nullable=false`, `length=30` | Lifecycle state |

Key observations:
- `expectedInterest` is **not** accepted from the client; it is always derived by `InterestCalculationUtil` (see §9, §10).
- `checkerUser` is nullable because it is only populated at approval (or, for a rollover successor, set to the rollover authoriser).
- All `@ManyToOne` relationships are `LAZY` for query efficiency.

### 4.2 `PlacementRollover` (table `placement_rollovers`)

Also extends `BaseEntity`.

| Field | Column | Type / JPA | Constraints | Notes |
|-------|--------|------------|-------------|-------|
| `rolloverId` | `rollover_id` | `Long`, `@Id @GeneratedValue(IDENTITY)` | PK | |
| `placement` | `placement_id` | `Placement`, `@ManyToOne(LAZY, optional=false)` | `nullable=false` FK | The **original** placement being rolled |
| `newPlacement` | `new_placement_id` | `Placement`, `@ManyToOne(LAZY)` | nullable FK | The **successor** placement; set on execution |
| `rolloverDate` | `rollover_date` | `LocalDate` | `nullable=false` | Effective date (= today at creation) |
| `newPrincipal` | `new_principal` | `BigDecimal` | `nullable=false`, `precision=19, scale=4` | New term |
| `newInterestRate` | `new_interest_rate` | `BigDecimal` | `nullable=false`, `precision=7, scale=4` | New term |
| `newMaturityDate` | `new_maturity_date` | `LocalDate` | `nullable=false` | New term (must be future) |
| `authorisedBy` | `authorised_by_id` | `User`, `@ManyToOne(LAZY)` | nullable FK | Approver; set on execution |
| `status` | `status` | `RolloverStatus`, `@Enumerated(STRING)` | `nullable=false`, `length=20` | Lifecycle state |

The rollover record holds the *intended* new terms while `PENDING`. On approval it both links the spawned successor placement (`newPlacement`) and records who authorised it (`authorisedBy`).

---

## 5. Enumerations

### `PlacementType`
`FIXED_DEPOSIT`, `CALL_DEPOSIT`, `MONEY_MARKET`, `TREASURY_BILL` — the instrument category. Stored as `STRING`.

### `PlacementStatus` (full lifecycle)
`PENDING_APPROVAL`, `ACTIVE`, `MATURED`, `PRE_MATURELY_WITHDRAWN`, `ROLLED`, `CANCELLED`.

Observed transitions in code:

```
            createPlacement
                 |
                 v
        PENDING_APPROVAL --approvePlacement (maker != checker)--> ACTIVE
                 |                                                   |
              (CANCELLED defined but no service transition)          |
                                                                     |-- withdrawPlacement --> PRE_MATURELY_WITHDRAWN
                                                                     |-- scheduler (daysToMaturity <= 0) --> MATURED
                                                                     |-- approveRollover (original) --> ROLLED
```

Notes:
- `CANCELLED` exists in the enum but no service method transitions a placement to it in this module.
- `MATURED` is reached only via the scheduled job, not via a controller endpoint.
- A rollover **successor** placement is created directly in `ACTIVE` (it bypasses `PENDING_APPROVAL` because the rollover itself was the approved instruction).

### `InterestBasis`
`ACTUAL_365`, `ACTUAL_360`, `THIRTY_360` — the day-count convention (see §9).

### `RolloverStatus`
`PENDING`, `EXECUTED`, `CANCELLED`. Observed: created `PENDING`; `approveRollover` moves `PENDING -> EXECUTED`. `CANCELLED` is defined but never set by this module's service code.

---

## 6. Repository Layer

`PlacementRepository extends JpaRepository<Placement, Long>`:

- `List<Placement> findByStatus(PlacementStatus status)` — derived query returning all placements in a given state. Used by **`getMaturityLadder()`** (to scan `ACTIVE` placements) and by the **scheduler** (to find `ACTIVE` placements to mature / remind). Returns an unpaged `List` because both callers iterate the full active set in memory to aggregate.
- `Page<Placement> findByEntity_EntityId(Long entityId, Pageable pageable)` — derived, *nested-property* query: `Entity_EntityId` navigates `Placement.entity.entityId`. The `Page<...>` + `Pageable` signature gives server-side pagination and sorting. Used by `getAllPlacements()` to return **only the calling user's entity** when that user is entity-scoped (non-group-level). Group-level users instead get `findAll(pageable)`.

`PlacementRolloverRepository extends JpaRepository<PlacementRollover, Long>` — no custom queries; only inherited CRUD (`findById`, `save`) are used (`createRollover` saves, `approveRollover` loads by id).

---

## 7. DTOs (validation)

### `CreatePlacementRequest` (inbound)
| Field | Validation |
|-------|------------|
| `entityId` | `@NotNull` |
| `bankAccountId` | `@NotNull` |
| `placementType` | `@NotNull` |
| `principal` | `@NotNull`, `@Positive` |
| `currency` | `@NotBlank`, `@Size(min=3, max=5)` (ISO code) |
| `interestRate` | `@NotNull`, `@Positive`, **`@DecimalMax("100.0")`** |
| `interestBasis` | `@NotNull` |
| `placementDate` | `@NotNull` |
| `maturityDate` | `@NotNull` |

There is **no** `expectedInterest` field — the doc comment on the class states it is computed server-side and never supplied by the client.

### `CreateRolloverRequest` (inbound)
| Field | Validation |
|-------|------------|
| `newPrincipal` | `@NotNull`, `@Positive` |
| `newInterestRate` | `@NotNull`, `@Positive`, `@DecimalMax("100.0")` |
| `newMaturityDate` | `@NotNull` |

Note the rollover request carries no `placementId` — the original placement id comes from the path variable (`/{id}/rollover`).

### Response DTOs (outbound)
- **`PlacementResponse`** — flat projection including ids + display names for entity, bank account, maker and checker, all term fields, `expectedInterest`, `status`, and `createdAt`/`updatedAt`.
- **`RolloverResponse`** — `rolloverId`, `placementId`, `newPlacementId`, dates, new terms, `authorisedById`/`authorisedByName`, `status`, timestamps.
- **`MaturityLadderResponse`** — `asOfDate`, `totalActivePlacements`, `totalPrincipal`, `totalExpectedInterest`, and `List<MaturityBucketResponse> buckets`.
- **`MaturityBucketResponse`** — `label`, `fromDays`, `toDays`, `placementCount`, `totalPrincipal`, `totalExpectedInterest`.

All response DTOs are Lombok `@Builder` value objects.

---

## 8. Mappers

Both mappers are hand-written `@Component` classes (no MapStruct), null-safe at the root and at each association.

- **`PlacementMapper.toResponse(Placement)`** — returns `null` for a null input; otherwise resolves `entity`, `bankAccount`, `makerUser`, `checkerUser` defensively (each association may be null) and copies through display fields (`entityName`, `bankAccountNumber`, maker/checker `name`). It maps `accountId`/`accountNumber` from `BankAccount` and the user `userId`/`name`.
- **`RolloverMapper.toResponse(PlacementRollover)`** — null-safe; resolves `placement`, `newPlacement` and `authorisedBy`, exposing their ids (and the authoriser's display name) plus all rollover term fields and timestamps.

Mappers are read-only projections only; there is no DTO→entity mapping (entities are assembled with the builder inside the service so server-derived fields cannot be spoofed).

---

## 9. Interest Computation — `InterestCalculationUtil` (central)

This final utility class (private constructor, all static methods) is the heart of the module. Constants used: `AppConstants.MONETARY_SCALE = 4`, `DAYS_IN_YEAR_365 = 365`, `DAYS_IN_YEAR_360 = 360`; and a private `PERCENT_DIVISOR = 100`.

### 9.1 `dayCount(from, to, basis)`
Returns the number of accrual days:
- For **`THIRTY_360`**, delegates to `thirty360DayCount`.
- For **`ACTUAL_365`** and **`ACTUAL_360`**, returns `ChronoUnit.DAYS.between(from, to)` — the actual calendar days between the two dates.

### 9.2 30/360 day count (`thirty360DayCount`) — end-of-month adjustment
```
d1 = from.dayOfMonth
d2 = to.dayOfMonth
if d1 == 31:            d1 = 30          // first date's 31st normalised to 30
if d2 == 31 and d1 == 30: d2 = 30        // second date's 31st normalised to 30 ONLY IF d1 is already 30
days = 360*(toYear - fromYear) + 30*(toMonth - fromMonth) + (d2 - d1)
```
The 31→30 adjustment is the standard *30/360 (US/NASD)* convention: the end-of-month 31st is treated as the 30th. Crucially, `d2`'s 31 is only collapsed to 30 **when `d1` has itself become 30** — matching the conventional rule that the day-2 adjustment is conditional on day-1.

### 9.3 `computeInterest(principal, annualRatePercent, from, to, basis)` — the formula
```
days           = dayCount(from, to, basis)
yearDenominator = (basis == ACTUAL_365) ? 365 : 360     // ACTUAL_360 and THIRTY_360 both use 360
divisor        = 100 * yearDenominator
interest       = principal * annualRatePercent * days / divisor
                 .divide(divisor, scale = 4, RoundingMode.HALF_UP)
```
That is precisely **`principal × rate% × days / (100 × yearDenominator)`**, with the final `divide` applying **scale 4** and **`RoundingMode.HALF_UP`**. (Note: `THIRTY_360` uses a 360 denominator since the basis is not `ACTUAL_365`.)

### 9.4 Worked example
Principal = 1,000,000.00; rate = 4.25 %; placement 2025-01-01; maturity 2025-07-01.

- **ACTUAL/365**: actual days from 2025-01-01 to 2025-07-01 = 181.
  `1,000,000 × 4.25 × 181 / (100 × 365) = 769,250,000 / 36,500 = 21,075.3424...` → **21,075.3425** (HALF_UP, scale 4).
- **ACTUAL/360**: same 181 days, denominator 360.
  `769,250,000 / 36,000 = 21,368.0555...` → **21,368.0556**.
- **30/360**: day count `360*(0) + 30*(7-1) + (1-1) = 180`. Denominator 360.
  `1,000,000 × 4.25 × 180 / 36,000 = 765,000,000 / 36,000 = 21,250.0000` → **21,250.0000**.

The three conventions yield materially different interest for the same nominal terms — which is exactly why the chosen `interestBasis` is a first-class, persisted field.

---

## 10. Service Logic In Depth (`PlacementServiceImpl`)

Dependencies (constructor-injected via Lombok `@RequiredArgsConstructor`): placement + rollover + entity + account + user repositories, both mappers, `AuditService`, `NotificationPublisher`. The static helpers `EntityAccessGuard`, `MakerCheckerValidator`, `InterestCalculationUtil`, `MoneyUtil`, `SecurityUtil` are called directly.

### 10.1 `createPlacement` (`@Transactional`)
1. **Maturity-after-placement guard**: `if (!maturityDate.isAfter(placementDate)) throw BusinessRuleViolationException("Maturity date must be after the placement date")`.
2. **Entity-scoping assert**: `EntityAccessGuard.assertCanAccessEntity(request.getEntityId())` — entity-scoped users may only book placements for their own entity.
3. Load `CorporateEntity` and `BankAccount` (404 `ResourceNotFoundException` if missing); resolve `maker = currentUser()` (current authenticated user).
4. **Compute `expectedInterest` server-side** via `InterestCalculationUtil.computeInterest(principal, rate, placementDate, maturityDate, basis)`.
5. Build the `Placement` with `principal = MoneyUtil.scaled(...)` (forced to scale 4), `status = PENDING_APPROVAL`, `makerUser = maker`, `checkerUser` left null.
6. Save; log; **audit `PLACEMENT_CREATED`**; **notify the maker** ("pending approval", `PLACEMENT` / `MEDIUM`); return mapped response (HTTP 201 at the controller).

### 10.2 `approvePlacement` (`@Transactional`)
1. Load or 404.
2. **State guard**: only `PENDING_APPROVAL` is approvable — otherwise `InvalidStatusTransitionException(from, ACTIVE)`.
3. `checker = currentUser()`; **maker-checker**: `MakerCheckerValidator.validate(placement.makerUser.userId, checker.userId)` → if equal, `MakerCheckerViolationException` → **HTTP 422**.
4. Set `checkerUser = checker`, `status = ACTIVE`, save.
5. Log; **audit `PLACEMENT_APPROVED`**; **notify the maker** ("approved and now ACTIVE", `PLACEMENT` / `MEDIUM`); return response.

### 10.3 `withdrawPlacement` (`@Transactional`)
1. Load or 404.
2. **State guard**: only `ACTIVE` → otherwise `InvalidStatusTransitionException(from, PRE_MATURELY_WITHDRAWN)`.
3. Set `status = PRE_MATURELY_WITHDRAWN`, save; log; **audit `PLACEMENT_WITHDRAWN`**. (No notification is published on withdrawal.)

### 10.4 `getAllPlacements` (`@Transactional(readOnly=true)`)
Computes `scopedEntityId = EntityAccessGuard.scopedEntityId()`. If `null` (group-level user) returns `findAll(pageable)`; otherwise returns `findByEntity_EntityId(scopedEntityId, pageable)`. Each page element mapped to `PlacementResponse`.

### 10.5 `getPlacementById` (`@Transactional(readOnly=true)`)
Loads or 404, then `EntityAccessGuard.assertCanAccessEntity(placement.entity.entityId)` before returning — so a scoped user cannot read another entity's placement by guessing its id.

### 10.6 `getMaturityLadder` (`@Transactional(readOnly=true)`)
- `today = LocalDate.now()`; load all `ACTIVE` placements via `findByStatus(ACTIVE)`.
- Bucket definitions (static `BUCKET_DEFS`): `0-7`, `8-30`, `31-90`, `91-180`, `181-365`, `365+` (`366..Integer.MAX_VALUE`).
- For each placement: `daysToMaturity = max(0, ChronoUnit.DAYS.between(today, maturityDate))` (negatives clamped to 0 → fall in the first bucket), find bucket via `bucketIndex`, accumulate per-bucket principal, expected interest and count, plus grand totals.
- Build each `MaturityBucketResponse` (totals scaled with `MoneyUtil.scaled`), then `MaturityLadderResponse` with `asOfDate`, `totalActivePlacements = active.size()`, scaled grand totals, and the bucket list.

### 10.7 `createRollover` (`@Transactional`)
1. Load original placement or 404.
2. **State guard**: original must be `ACTIVE`, else `BusinessRuleViolationException("Only an active placement can be rolled over")`.
3. **Future-maturity guard**: `rolloverDate = today`; require `newMaturityDate.isAfter(rolloverDate)`, else `BusinessRuleViolationException("New maturity date must be in the future")`.
4. Build `PlacementRollover` linked to the original, `newPrincipal = MoneyUtil.scaled(...)`, status `PENDING`, `newPlacement`/`authorisedBy` null. Save; log; **audit `ROLLOVER_CREATED`**. (No notification on rollover creation.) Return mapped response (HTTP 201).

### 10.8 `approveRollover` (`@Transactional`)
1. Load rollover or 404.
2. **Rollover-state guard**: must be `PENDING`, else `InvalidStatusTransitionException(from, EXECUTED)`.
3. **Original still active guard**: original placement must be `ACTIVE`, else `BusinessRuleViolationException("The placement being rolled is no longer active")`.
4. `authoriser = currentUser()`; **maker-checker against the *original* placement's maker**: `MakerCheckerValidator.validate(original.makerUser.userId, authoriser.userId)` → 422 if same.
5. Mark **original `ROLLED`** and save.
6. **Recompute interest** for the successor: `computeInterest(newPrincipal, newInterestRate, rolloverDate, newMaturityDate, original.interestBasis)` — note the successor inherits the *original's* interest basis, type, entity, account and currency.
7. Build **successor placement**: new principal/rate/dates, `placementDate = rolloverDate`, `expectedInterest` recomputed, `makerUser = original.makerUser`, `checkerUser = authoriser`, `status = ACTIVE` (directly active, not pending). Save successor.
8. On the rollover: set `newPlacement = successor`, `authorisedBy = authoriser`, `status = EXECUTED`; save.
9. Log; **audit `ROLLOVER_APPROVED`**. Return mapped rollover response.

### 10.9 Side-effects summary
- **Audit** (`AuditService.logSuccess` with current user id/email, action, type, record id, client IP): `PLACEMENT_CREATED`, `PLACEMENT_APPROVED`, `PLACEMENT_WITHDRAWN`, `ROLLOVER_CREATED`, `ROLLOVER_APPROVED`.
- **Notifications** (`NotificationPublisher.notifyUser`, category `PLACEMENT`): on create (to maker, MEDIUM), on approve (to maker, MEDIUM). Withdraw / rollover-create / rollover-approve publish none from the service.
- **Scheduled maturity job** (out of band): `TreasuryScheduler.processPlacementMaturities()` — daily at `cron = "0 0 18 * * *"`, `@Transactional`. Loads `ACTIVE` placements; for each, `daysToMaturity = ChronoUnit.DAYS.between(today, maturityDate)`:
  - `<= 0` → set `MATURED`, save, notify maker ("matured", `PLACEMENT` / **HIGH**) including the expected interest.
  - `== MATURITY_REMINDER_DAYS (7)` → notify maker ("maturing soon", `PLACEMENT` / MEDIUM).
  - The whole job is wrapped in try/catch so a failure is logged and cannot abort the application or sibling jobs.

---

## 11. Controller Endpoints (`/api/v1/placements`)

| Method | Path | Operation | Auth (`@PreAuthorize`) | Success status |
|--------|------|-----------|------------------------|----------------|
| POST | `/api/v1/placements` | Create placement (pending approval) | `TREASURY_ANALYST`, `TREASURY_ADMIN` | 201 Created |
| PUT | `/api/v1/placements/{id}/approve` | Approve pending placement | `TREASURY_MANAGER`, `TREASURY_ADMIN` | 200 OK |
| PUT | `/api/v1/placements/{id}/withdraw` | Withdraw active placement prematurely | `TREASURY_MANAGER`, `TREASURY_ADMIN` | 200 OK |
| GET | `/api/v1/placements` | List all placements (paged, default size 10) | open (any authenticated) | 200 OK |
| GET | `/api/v1/placements/maturity-ladder` | Active placement maturity ladder | open | 200 OK |
| GET | `/api/v1/placements/{id}` | Retrieve placement by id | open | 200 OK |
| POST | `/api/v1/placements/{id}/rollover` | Instruct a rollover | `TREASURY_ANALYST`, `TREASURY_ADMIN` | 201 Created |
| PUT | `/api/v1/placements/rollovers/{id}/approve` | Approve & execute a rollover | `TREASURY_MANAGER`, `TREASURY_ADMIN` | 200 OK |

All responses are wrapped in `ApiResponse.success(...)`. List endpoint uses `@PageableDefault(size = 10)`.

---

## 12. Security & RBAC

**Role-based (method security via `@PreAuthorize`)**:
- **Create placement** and **instruct rollover** → `TREASURY_ANALYST` or `TREASURY_ADMIN` (the *maker* path).
- **Approve placement**, **withdraw placement**, **approve rollover** → `TREASURY_MANAGER` or `TREASURY_ADMIN` (the *checker* path).
- **Reads** (list, by id, maturity ladder) → open to any authenticated role (no `@PreAuthorize`).

`TREASURY_ADMIN` appears on both maker and checker endpoints; the **maker-checker validator still applies**, so even an admin cannot approve their own placement (the four-eyes check is on *user id*, independent of role).

**Entity-scoping (data-level, via `EntityAccessGuard`)** layered on top of roles:
- Group-level roles (`TREASURY_ADMIN`, `TREASURY_MANAGER`, `FINANCE_CONTROLLER`) see all entities (`scopedEntityId()` returns `null`).
- Other roles are restricted to their own `entityId`.
- `createPlacement` asserts access to the target entity; `getPlacementById` asserts access to the loaded placement's entity; `getAllPlacements` automatically narrows the query for scoped users. A scoped user accessing another entity's data triggers `UnauthorizedOperationException`.

---

## 13. Cross-Cutting Concerns

- **Audit actions** (`AuditAction` String constants): `PLACEMENT_CREATED`, `PLACEMENT_APPROVED`, `PLACEMENT_WITHDRAWN`, `PLACEMENT_MATURED`, `ROLLOVER_CREATED`, `ROLLOVER_APPROVED`. (`PLACEMENT_MATURED` is *defined* in `AuditAction` but, in the code read, the scheduler does not call `recordAudit` for maturation — it only sends a notification.) Audit records are written via `AuditService.logSuccess` capturing user id, email, action, entity type (`"PLACEMENT"` / `"ROLLOVER"`), record id and client IP.
- **Notifications** (`NotificationCategory.PLACEMENT`): created (MEDIUM, to maker), approved (MEDIUM, to maker), matured (HIGH, to maker), maturing-soon reminder at T-7 days (MEDIUM, to maker).
- **Scheduled auto-maturity + reminder**: `TreasuryScheduler.processPlacementMaturities()` (daily 18:00) is the only automated state transition into `MATURED`; it also issues 7-day-ahead reminders. Self-isolating via try/catch.
- **Monetary consistency**: `MoneyUtil.scaled` forces every persisted/aggregated amount to scale 4 with HALF_UP, matching the `DECIMAL(19,4)` columns and the interest util's rounding.

---

## 14. Complete File Inventory

| Layer | File |
|-------|------|
| Entity | `entity/Placement.java` |
| Entity | `entity/PlacementRollover.java` |
| Entity (base) | `entity/BaseEntity.java` (timestamps; superclass) |
| Enum | `entity/enums/PlacementType.java` |
| Enum | `entity/enums/PlacementStatus.java` |
| Enum | `entity/enums/InterestBasis.java` |
| Enum | `entity/enums/RolloverStatus.java` |
| Repository | `repository/PlacementRepository.java` |
| Repository | `repository/PlacementRolloverRepository.java` |
| DTO (request) | `dto/request/CreatePlacementRequest.java` |
| DTO (request) | `dto/request/CreateRolloverRequest.java` |
| DTO (response) | `dto/response/PlacementResponse.java` |
| DTO (response) | `dto/response/RolloverResponse.java` |
| DTO (response) | `dto/response/MaturityLadderResponse.java` |
| DTO (response) | `dto/response/MaturityBucketResponse.java` |
| Mapper | `mapper/PlacementMapper.java` |
| Mapper | `mapper/RolloverMapper.java` |
| Service (interface) | `service/PlacementService.java` |
| Service (impl) | `service/impl/PlacementServiceImpl.java` |
| Controller | `controller/PlacementController.java` |
| Util (central) | `util/InterestCalculationUtil.java` |
| Validator | `validator/MakerCheckerValidator.java` |
| Util | `util/MoneyUtil.java` |
| Scheduler | `scheduler/TreasuryScheduler.java` (`processPlacementMaturities`) |
| Supporting | `constants/AppConstants.java`, `constants/AuditAction.java`, `exception/MakerCheckerViolationException.java`, `security/EntityAccessGuard.java` |

---

## 15. Evaluator Q&A

**Q1. How is interest computed for each basis, with an example?**
All three use `principal × rate% × days / (100 × yearDenominator)` rounded HALF_UP to scale 4. The *days* and *denominator* differ: ACTUAL/365 → actual days, /365; ACTUAL/360 → actual days, /360; 30/360 → 30/360-convention days, /360. Example, 1,000,000 @ 4.25 % for 2025-01-01→2025-07-01: ACTUAL/365 = 21,075.3425; ACTUAL/360 = 21,368.0556; 30/360 = 21,250.0000 (see §9.4).

**Q2. Why is `expectedInterest` computed server-side rather than accepted from the client?**
Integrity and trust: interest income is a financial figure that must follow the bank's own day-count rules, not whatever a client posts. `CreatePlacementRequest` has no such field; the service always derives it from `InterestCalculationUtil`, and the entity is assembled with the builder so the client cannot inject a value. This prevents tampering and guarantees consistency with the persisted `interestRate`/`interestBasis`.

**Q3. How is maker-checker enforced and why HTTP 422?**
`MakerCheckerValidator.validate(makerId, checkerId)` throws `MakerCheckerViolationException` when the two user ids are equal. For placements the check is maker-vs-current-approver in `approvePlacement`; for rollovers it is the *original placement's maker* vs the rollover authoriser in `approveRollover`. The exception is documented (and mapped) to **HTTP 422 Unprocessable Entity** — the request is well-formed and authorised by role, but violates a business rule (separation of duties), which is precisely what 422 conveys (as opposed to 400 malformed or 403 forbidden by role).

**Q4. Which states allow approve vs withdraw?**
Approve: only `PENDING_APPROVAL` (else `InvalidStatusTransitionException`). Withdraw: only `ACTIVE` → `PRE_MATURELY_WITHDRAWN` (else `InvalidStatusTransitionException`).

**Q5. How does a rollover create a successor placement?**
`approveRollover` marks the original `ROLLED`, recomputes interest for the new terms using the original's interest basis, and builds a brand-new `Placement` (inheriting entity, account, type, currency, and original maker; checker = authoriser) directly in `ACTIVE` status with `placementDate = rolloverDate`. It then links that successor back onto the rollover (`newPlacement`), sets `authorisedBy`, and flips the rollover to `EXECUTED`.

**Q6. Why does the successor start `ACTIVE` instead of `PENDING_APPROVAL`?**
Because the rollover *instruction* itself already passed maker-checker (analyst created, manager approved). Re-queuing the successor for a second approval would duplicate the control already exercised on the rollover, so the successor is created live.

**Q7. Why `DECIMAL(7,4)` for the interest rate?**
Scale 4 captures rate granularity to a basis-point-and-beyond (e.g. 4.2500 %). Precision 7 leaves three integer digits, allowing rates up to 999.9999 at the DB level — far above the `@DecimalMax(100)` business cap — while keeping the column tight and exact (no float error). Rates are stored as percentages, matching the `/100` in the formula.

**Q8. Why `@DecimalMax("100.0")` on the rate?**
A short-term placement paying more than 100 % p.a. is economically implausible and almost certainly a data-entry error (e.g. entering 425 instead of 4.25). The cap is a sanity guard at the API boundary on both create and rollover requests.

**Q9. How does the maturity-ladder bucketing work?**
For each `ACTIVE` placement, `daysToMaturity = max(0, days between today and maturityDate)`; it is placed into the first bucket whose `[from, to]` contains that value (`0-7`, `8-30`, `31-90`, `91-180`, `181-365`, `365+`). Each bucket sums principal, expected interest and count; grand totals and `asOfDate` are also returned. Negative (already-overdue-to-mature) values are clamped to 0 and land in `0-7`.

**Q10. Why does `findByStatus` return a `List` while `findByEntity_EntityId` returns a `Page`?**
`findByStatus(ACTIVE)` is consumed by aggregation logic (ladder, scheduler) that must scan *every* active placement, so paging would be counter-productive. `findByEntity_EntityId` backs a user-facing listing where bounded, paged results are appropriate.

**Q11. What is the 30/360 end-of-month adjustment and when does it fire?**
If the start day-of-month is 31 it becomes 30; if the end day-of-month is 31 it becomes 30 **only when the (possibly adjusted) start day is already 30**. This implements the conventional US 30/360 rule where the second-date adjustment is conditional on the first.

**Q12. What happens if maturity date is not after placement date?**
`createPlacement` throws `BusinessRuleViolationException("Maturity date must be after the placement date")` before any persistence; the `isAfter` check makes equal dates invalid too.

**Q13. Can an entity-scoped analyst book or read another entity's placement?**
No. `createPlacement` calls `EntityAccessGuard.assertCanAccessEntity(entityId)`, `getPlacementById` asserts on the loaded placement's entity, and `getAllPlacements` narrows the query to the user's own entity. Group-level roles bypass these checks.

**Q14. What automatically transitions a placement to `MATURED`, and is it audited?**
Only `TreasuryScheduler.processPlacementMaturities()` (daily 18:00). It sets `MATURED` when `daysToMaturity <= 0` and notifies the maker (HIGH). In the code as written it does **not** write a `PLACEMENT_MATURED` audit record, although that action constant exists — a notable gap.

**Q15. What guards protect rollover *execution* beyond maker-checker?**
Two extra guards: the rollover must be `PENDING` (else `InvalidStatusTransitionException`), and the original placement must still be `ACTIVE` at execution time (else `BusinessRuleViolationException`) — so a placement withdrawn or already rolled between instruction and approval cannot be rolled again.

**Q16. Why are amounts pushed through `MoneyUtil.scaled`?**
To guarantee every stored/aggregated monetary value is exactly scale 4 with HALF_UP rounding, matching the `DECIMAL(19,4)` columns and avoiding scale drift when summing in the ladder.

**Q17. Is the successor's interest basis chosen by the client at rollover?**
No. `CreateRolloverRequest` carries only new principal, rate and maturity. The successor inherits `interestBasis` (and type/currency/entity/account) from the original placement.

---

## 16. Pitfalls & Design Decisions

**Design decisions**
- **Server-side interest** keeps the financial figure authoritative and tamper-proof; the DTO deliberately omits it.
- **Maker-checker on user id, role-agnostic** — even `TREASURY_ADMIN` (allowed on both maker and checker endpoints) cannot self-approve, because the check compares user ids.
- **Centralised numeric conventions** — `InterestCalculationUtil` + `MoneyUtil` + `AppConstants` keep day-count denominators, scale and rounding in one place (no magic numbers).
- **Hand-written mappers** produce read-only projections only; entities are built with the builder in the service, so derived/controlled fields cannot be injected from the wire.
- **Self-isolating scheduler** — `processPlacementMaturities` wraps its body in try/catch so a single failure neither aborts the app nor the sibling jobs.
- **422 for business-rule breach** distinguishes a separation-of-duties violation (well-formed, role-authorised, but disallowed) from 400/403.

**Pitfalls / observations**
- **`PLACEMENT_MATURED` not audited**: the action constant exists but the maturity job records no audit entry (only a notification). State changes by the scheduler are therefore less traceable than user-driven ones.
- **`CANCELLED` states unused**: both `PlacementStatus.CANCELLED` and `RolloverStatus.CANCELLED` are defined but no service path sets them — there is no endpoint to cancel a pending placement or rollover.
- **No notification on withdrawal or rollover lifecycle**: `withdrawPlacement`, `createRollover` and `approveRollover` write audit records but publish no notifications, an asymmetry versus create/approve/maturity.
- **30/360 vs ACTUAL clamp semantics differ**: the ladder clamps `daysToMaturity` to ≥ 0, but `InterestCalculationUtil` does not clamp `dayCount`; an inverted date range would yield a negative day count. In practice this is prevented upstream by the maturity-after-placement and future-maturity guards.
- **THIRTY_360 uses a 360 denominator implicitly** (it is "not ACTUAL_365"); correct, but relies on the binary branch rather than an explicit per-basis mapping — a future fourth basis would need care.
- **Withdrawal performs no interest settlement** — `PRE_MATURELY_WITHDRAWN` only flips status; any break-cost or pro-rata interest adjustment is out of scope of this module as coded.
- **Rollover does not validate `bankAccount`/`entity` are still active** — it copies them from the original without re-checking, since the gating is the original placement's `ACTIVE` status.
