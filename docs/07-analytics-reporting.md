# Module 2.7 — Treasury Analytics & Reporting

LiquidityHub — Spring Boot 3.3 / Java 21 treasury backend
Package root: `com.liquidityhub`
Study documentation. Every statement below is grounded in the actual source code of the module; nothing was modified.

---

## 1. Purpose & Business Context

This module is the **read-only analytics and reporting layer** of LiquidityHub. It does not own any business process of its own; instead it sits *on top of* every data-producing module (daily positions, placements, intercompany loans, payment instructions, cash pools) and computes aggregate views that a treasurer or finance controller needs in order to monitor group liquidity.

There are two distinct concerns:

1. **Live analytics** (`AnalyticsService` / `AnalyticsController`, base path `/api/v1/analytics`). Every call is computed on the fly from the current contents of the underlying repositories. Nothing is written. The results are returned as *computed DTOs* (`DashboardResponse`, `PoolUtilResponse`, `IdleCashResponse`, `FXExposureResponse`, `PaymentVolumeResponse`, and the reused `MaturityLadderResponse`). These DTOs have no corresponding database table.

2. **Saved treasury reports** (`TreasuryReportService` / `TreasuryReportController`, base path `/api/v1/reports/treasury`). A report freezes one of those analytic computations at a point in time, serialises the metrics into a JSON `TEXT` column, assigns a unique human-readable reference (`TR-yyyyMMdd-NNNN`), records who generated it and when, and persists it as a `TreasuryReport` entity so it can be retrieved later. This is the *only* place in the module that performs a database write.

The design intent is a clean dependency direction: analytics depends on the domain modules; the domain modules never depend on analytics.

---

## 2. Domain Theory — What Each Metric Means to a Treasurer

- **Liquidity dashboard** (`DashboardResponse`): a single-screen snapshot of the group's (or one entity's) cash position for a given date. It answers "how much cash do we hold today, in which currencies, how much is locked in placements, how much is owed/lent intercompany, and how many payments are still waiting?" It combines closing balances, active placement principal, outstanding intercompany loan balances, and the count of pending payments.

- **Idle cash** (`IdleCashResponse`): cash sitting in **current accounts** with a **positive closing balance** that is not being "put to work" (not placed on deposit, not lent). Idle cash is a treasury inefficiency — money earning nothing — so surfacing it lets a treasurer sweep it into placements or pools. The module specifically restricts the measure to `AccountType.CURRENT` accounts with `closingBalance > 0`.

- **Pool utilisation %** (`PoolUtilResponse`): for each active cash pool, how close the members' actual aggregate balance is to their aggregate **target balance**. Computed as `totalMemberBalance / totalTargetBalance × 100`. A treasurer uses this to see whether pooled accounts are funded to target (≈100%), under-funded (<100%), or over-funded (>100%).

- **FX exposure by currency** (`FXExposureResponse`): the net cash position aggregated per currency for a date. This is the raw currency exposure the group carries — large balances in a non-functional currency represent FX risk that may need hedging.

- **Payment volume** (`PaymentVolumeResponse`): how many payments and how much value flowed over a period, broken down by payment status and by currency. Used to monitor throughput, spot stuck payments by status, and understand currency flow.

- **Placement maturity ladder** (`MaturityLadderResponse`, reused from the placements module): active deposits bucketed by days-to-maturity, showing when cash will return. Relevant here because the analytics layer re-exposes it and a treasury report can freeze it.

---

## 3. Request Flow

Both controllers follow the same simple, stateless shape:

```
HTTP (Controller) → Service interface → ServiceImpl (aggregation) → cross-module Repositories → computed DTO
```

Key properties:

- **Analytics endpoints are read models.** Each `AnalyticsServiceImpl` method is annotated `@Transactional(readOnly = true)`. It reads from one or more repositories, folds the rows into in-memory accumulators (`BigDecimal` totals and `HashMap` breakdowns), wraps the result in a builder-constructed DTO, and returns. No new business state is created.
- **Aggregation happens in the service, not the database.** With one exception (`countByStatus` on payments, and `findByStatusIn`/`findByStatus` filters), the repositories return collections and the service performs the summation/grouping in Java. There are no custom JPQL aggregate queries in this module.
- **Report generation is the only write path.** `TreasuryReportServiceImpl.generateReport` is `@Transactional` (read-write): it computes metrics (often by delegating straight back to `AnalyticsService`), serialises them, builds a `TreasuryReport`, saves it, and writes an audit record.

---

## 4. Data Model — `TreasuryReport`

File: `entity/TreasuryReport.java`. Table `treasury_reports`. Extends `BaseEntity` (which supplies `createdAt` / `updatedAt`, managed by `@PrePersist` / `@PreUpdate`).

| Field | Column | Type / constraints | Notes |
|---|---|---|---|
| `reportId` | `report_id` | `Long`, `@Id`, `IDENTITY` | PK |
| `reportReference` | `report_reference` | `varchar(50)`, **not null, unique** | `TR-yyyyMMdd-NNNN` |
| `reportType` | `report_type` | `varchar(50)`, not null, `@Enumerated(STRING)` | one of `ReportType` (8 values) |
| `scopeType` | `scope_type` | `varchar(20)`, not null | free-text scope label supplied by the client (e.g. "GROUP", "ENTITY") |
| `entityScope` | `entity_scope` | `varchar(200)`, nullable | optional free-text scope detail |
| `periodFrom` | `period_from` | `LocalDate`, not null | reporting window start |
| `periodTo` | `period_to` | `LocalDate`, not null | reporting window end |
| `metrics` | `metrics` | `TEXT`, not null | the computed result, serialised as JSON |
| `generatedBy` | `generated_by_id` | `@ManyToOne(LAZY, optional=false)` → `User` | author |
| `generatedAt` | `generated_at` | `LocalDateTime`, not null | set explicitly in service to `LocalDateTime.now()` |

**The analytics responses are NOT entities.** `DashboardResponse`, `PoolUtilResponse`, `IdleCashResponse`, `FXExposureResponse`, `PaymentVolumeResponse` and `MaturityLadderResponse` are pure DTOs computed per request. They are never persisted directly; their only durable form is the JSON snapshot embedded inside a `TreasuryReport.metrics` column when a report is generated.

Note also that `scopeType` / `entityScope` on the report are **descriptive metadata supplied by the caller**; they are *not* the same mechanism as the runtime entity-scoping enforced by `EntityAccessGuard` (see §11). When a report is generated, the metric computations are invoked with `entityId = null` (group scope) regardless of these string fields.

---

## 5. Enumerations — `ReportType`

File: `entity/enums/ReportType.java`. Eight values. The meaning of each is fixed by the `switch` in `TreasuryReportServiceImpl.computeMetrics`:

| Value | What the report contains | Computation source |
|---|---|---|
| `DAILY_POSITION` | Dashboard snapshot as of `periodTo` | `analyticsService.getDashboard(null, to)` |
| `LIQUIDITY_SUMMARY` | Same as `DAILY_POSITION` — dashboard snapshot as of `periodTo` | `analyticsService.getDashboard(null, to)` |
| `PLACEMENT_LADDER` | Active placement maturity ladder | `analyticsService.getPlacementLadder()` |
| `IC_LOAN_BOOK` | Intercompany loan book summary (totals + status breakdown) | `buildLoanBook()` (built locally from `loanRepository.findAll()`) |
| `PAYMENT_VOLUME` | Payment volume between `periodFrom` and `periodTo` | `analyticsService.getPaymentVolume(from, to)` |
| `FX_EXPOSURE` | FX exposure as of `periodTo` | `analyticsService.getFxExposure(to)` |
| `POOL_UTILISATION` | Utilisation across all active pools | `analyticsService.getPoolUtilisation()` |
| `IDLE_CASH` | Idle cash as of `periodTo` | `analyticsService.getIdleCash(null, to)` |

`DAILY_POSITION` and `LIQUIDITY_SUMMARY` are deliberately collapsed into the same dashboard computation (they share a `case` arm).

---

## 6. Repository Layer

### Module-owned repository

`repository/TreasuryReportRepository.java` — `extends JpaRepository<TreasuryReport, Long>`. It declares **no custom methods**. The service uses only inherited operations: `save`, `count` (for the reference sequence), `findAll(Pageable)`, and `findById`.

### Cross-module repository methods consumed by analytics

`AnalyticsServiceImpl` is wired with six external repositories plus `PlacementService`. The exact methods it calls:

| Repository | Method called | Used in |
|---|---|---|
| `DailyPositionRepository` | `findByPositionDate(date)` | dashboard (group scope), FX exposure, idle cash (group scope) — via `positionsFor(...)` |
| `DailyPositionRepository` | `findByEntity_EntityIdAndPositionDate(entityId, date)` | dashboard & idle cash when scoped to an entity — via `positionsFor(...)` |
| `DailyPositionRepository` | `findByAccount_AccountIdAndPositionDate(accountId, date)` → `Optional<DailyPosition>` | pool utilisation (`memberClosingBalance`) |
| `PlacementRepository` | `findByStatus(PlacementStatus.ACTIVE)` | dashboard (active placement count/principal) |
| `IntercompanyLoanRepository` | `findByStatusIn(List.of(ACTIVE, PARTIALLY_REPAID))` | dashboard (active loan count/outstanding) |
| `PaymentInstructionRepository` | `countByStatus(PaymentStatus.PENDING)` → `long` | dashboard (pending payment count) |
| `PaymentInstructionRepository` | `findByPaymentDateBetween(from, to)` | payment volume |
| `PoolStructureRepository` | `findAll()` | pool utilisation (iterates and filters `ACTIVE`) |
| `PoolMembershipRepository` | `findByPool_PoolIdAndStatus(poolId, MembershipStatus.ACTIVE)` | pool utilisation (active members per pool) |

`TreasuryReportServiceImpl` additionally calls `IntercompanyLoanRepository.findAll()` (for `IC_LOAN_BOOK`) and `UserRepository.findById(...)` (to resolve the generating user).

`PlacementService.getMaturityLadder()` is delegated to for the placement ladder (the implementation lives in `PlacementServiceImpl`, not in this module).

---

## 7. DTOs — Analytics Response Shapes

All DTOs are Lombok `@Getter/@Setter/@Builder/@NoArgsConstructor/@AllArgsConstructor`.

**`DashboardResponse`**
```
LocalDate asOfDate
Long entityId                              // the effective entity (after scoping); null = group
int totalAccounts                          // number of positions for the date
BigDecimal totalClosingBalance             // sum of all closing balances
Map<String,BigDecimal> closingBalanceByCurrency
int activePlacementCount
BigDecimal activePlacementPrincipal
int activeLoanCount
BigDecimal totalLoanOutstanding
long pendingPaymentCount
```

**`PoolUtilResponse`** (one per active pool)
```
Long poolId
String poolName
Long headerAccountId                       // null if pool has no header account
int activeMemberCount
BigDecimal totalTargetBalance
BigDecimal totalMemberBalance
BigDecimal utilisationPercent              // scale 2, HALF_UP
```

**`IdleCashResponse`**
```
LocalDate asOfDate
Long entityId
int idleAccountCount
BigDecimal totalIdleCash
Map<String,BigDecimal> idleCashByCurrency
```

**`FXExposureResponse`**
```
LocalDate asOfDate
int currencyCount                          // = exposureByCurrency.size()
Map<String,BigDecimal> exposureByCurrency
```

**`PaymentVolumeResponse`**
```
LocalDate periodFrom
LocalDate periodTo
long totalCount
BigDecimal totalAmount
Map<String,Long> countByStatus            // keyed by PaymentStatus.name()
Map<String,BigDecimal> amountByCurrency
```

**`TreasuryReportResponse`** (projection of the entity)
```
Long reportId, String reportReference, ReportType reportType,
String scopeType, String entityScope,
LocalDate periodFrom, LocalDate periodTo,
String metrics,                            // raw JSON string passed through
Long generatedById, String generatedByName,
LocalDateTime generatedAt, createdAt, updatedAt
```

Note: `metrics` is returned to the client verbatim as the JSON string — it is not re-parsed into a structured object.

---

## 8. Mapper

`mapper/TreasuryReportMapper.java` is a hand-written `@Component` (not MapStruct). Single method `toResponse(TreasuryReport)`:

- Null-safe: returns `null` for a null report.
- Flattens the `generatedBy` association into `generatedById` and `generatedByName`, guarding against a null `User` (`generatedBy != null ? ... : null`).
- Copies the `metrics` JSON string through unchanged.
- Carries `createdAt` / `updatedAt` from `BaseEntity`.

There is no mapper for the analytics DTOs — they are constructed directly via their builders inside `AnalyticsServiceImpl`.

---

## 9. Service Logic In Depth

### 9.1 `AnalyticsServiceImpl`

Constant: `PERCENT_SCALE = 2`. Monetary values are normalised through `MoneyUtil.scaled(...)` (scale 4, HALF_UP — `AppConstants.MONETARY_SCALE = 4`).

Two private helpers underpin several methods:
- `positionsFor(entityId, date)` → if `entityId != null` calls `findByEntity_EntityIdAndPositionDate`, else `findByPositionDate`.
- `memberClosingBalance(accountId, date)` → `findByAccount_AccountIdAndPositionDate(...)` mapped to `closingBalance`, defaulting to `ZERO` if absent.
- `matchesLoanEntity(loan, entityId)` → true if the entity is either the lender or borrower.

#### `getDashboard(requestedEntityId, date)`
1. **Entity-scoping override:** `Long scopedEntityId = EntityAccessGuard.scopedEntityId()`. If non-null (the caller is an entity-restricted user), the effective `entityId` is forced to `scopedEntityId`, **ignoring the `requestedEntityId` parameter**. Group-level users get `null` from the guard, so their `requestedEntityId` (which may itself be `null` = whole group) is honoured.
2. Load positions via `positionsFor(entityId, date)`. Sum `closingBalance` into `totalClosing`; build `closingByCurrency` by `merge(currency, closingBalance, BigDecimal::add)`. `totalAccounts = positions.size()`.
3. Active placements: `placementRepository.findByStatus(ACTIVE)`, then a Java stream filter keeping placements whose `entity.entityId` equals `entityId` (or all, if `entityId == null`). Sum `principal` → `activePlacementPrincipal`; count → `activePlacementCount`.
4. Active loans: `loanRepository.findByStatusIn([ACTIVE, PARTIALLY_REPAID])`, filtered by `matchesLoanEntity`. Sum `outstandingBalance` → `totalLoanOutstanding`; count → `activeLoanCount`.
5. `pendingPaymentCount = paymentRepository.countByStatus(PENDING)`. **This count is NOT entity-scoped** — it is always the group-wide count of pending payments regardless of `entityId`.
6. Monetary outputs are wrapped in `MoneyUtil.scaled(...)`.

#### `getPlacementLadder()`
Pure delegation: `return placementService.getMaturityLadder();`. That method (in `PlacementServiceImpl`) loads `findByStatus(ACTIVE)`, computes `daysToMaturity = max(0, DAYS.between(today, maturityDate))`, buckets each placement, and returns a `MaturityLadderResponse` of `MaturityBucketResponse` rows with per-bucket principal, expected interest, and counts. The ladder is **not** entity-scoped.

#### `getPoolUtilisation()`
1. `today = LocalDate.now()`. Iterate `poolRepository.findAll()`, **skipping any pool whose status != `PoolStatus.ACTIVE`**.
2. For each active pool, load active members via `membershipRepository.findByPool_PoolIdAndStatus(poolId, ACTIVE)`.
3. Accumulate `totalTarget += member.targetBalance` and `totalBalance += memberClosingBalance(member.memberAccount.accountId, today)` — i.e. each member's closing balance from *today's* daily position (zero if no position exists for today).
4. **Utilisation %** = if `totalTarget.signum() > 0`: `totalBalance × 100 / totalTarget` at `PERCENT_SCALE=2`, `HALF_UP`; otherwise `BigDecimal.ZERO` (guards against divide-by-zero when targets are zero).
5. Emit one `PoolUtilResponse` per active pool, with `headerAccountId` null-guarded.

#### `getIdleCash(entityId, date)`
1. **Entity-scoping override** identical in spirit to the dashboard: if `EntityAccessGuard.scopedEntityId()` is non-null, `entityId` is overwritten with it.
2. Load positions via `positionsFor(entityId, date)`.
3. For each position, it counts as idle only when **both** conditions hold: the account is non-null and `account.accountType == AccountType.CURRENT`, **and** `closingBalance.signum() > 0` (strictly positive). For those, add to `totalIdle`, merge into `idleByCurrency`, and increment `count`.
4. Return `IdleCashResponse` with `idleAccountCount=count`, `totalIdleCash=scaled(totalIdle)`, and the per-currency map.

#### `getFxExposure(date)`
1. `positionRepository.findByPositionDate(date)` — **always group-wide; no entity scoping at all**.
2. Build `exposureByCurrency` by merging `closingBalance` per currency.
3. `currencyCount = exposureByCurrency.size()`. Note the map values here are *not* run through `MoneyUtil.scaled` (they are summed raw closing balances).

#### `getPaymentVolume(from, to)`
1. `paymentRepository.findByPaymentDateBetween(from, to)`.
2. Accumulate `totalAmount`, `countByStatus` (keyed by `status.name()`, `merge(..., 1L, Long::sum)`), and `amountByCurrency` (`merge(currency, amount, BigDecimal::add)`).
3. `totalCount = payments.size()`. `totalAmount` is scaled; the per-currency map is raw.

### 9.2 `TreasuryReportServiceImpl.generateReport(request)`

Constants: `REPORT_TYPE = "TREASURY_REPORT"` (audit target type), `REFERENCE_WIDTH = 4`.

1. **Compute metrics** via `computeMetrics(request)` — a `switch` on `request.getReportType()` (see §5 table). Most arms delegate to `AnalyticsService`; `IC_LOAN_BOOK` is built locally by `buildLoanBook()`. The switch is exhaustive over all 8 enum values, so no `default` is needed (and the compiler enforces completeness for the sealed set of enum constants).
2. **Resolve the author:** `currentUserId = SecurityUtil.getCurrentUserId()`, then `userRepository.findById(currentUserId)` or throw `ResourceNotFoundException("User", "id", ...)`.
3. **Generate the reference:** `ReferenceGenerator.generate("TR", LocalDate.now(), reportRepository.count() + 1, 4)` → e.g. `TR-20260615-0001`. The sequence is `count() + 1`.
4. **Build & persist** the `TreasuryReport`: copies `reportType`, `scopeType`, `entityScope`, `periodFrom`, `periodTo`; sets `metrics = JsonUtil.toJson(metrics)`; `generatedBy = user`; `generatedAt = LocalDateTime.now()`. Then `reportRepository.save(report)`.
5. **Audit:** `auditService.logSuccess(currentUserId, email, AuditAction.REPORT_GENERATED, "TREASURY_REPORT", reportId, SecurityUtil.getClientIp())`. An INFO log line is also written.
6. Return `reportMapper.toResponse(saved)`.

`buildLoanBook()` (for `IC_LOAN_BOOK`): loads `loanRepository.findAll()`, sums `outstandingBalance` → `totalOutstanding`, sums `totalRepaid` → `totalRepaid`, builds `countByStatus` keyed by `status.name()`, and returns a `Map<String,Object>` with keys `totalLoans`, `totalOutstanding`, `totalRepaid`, `countByStatus`. Monetary totals scaled via `MoneyUtil.scaled`.

`getAllReports(pageable)` → `findAll(pageable).map(reportMapper::toResponse)`.
`getReportById(id)` → `findById` or `ResourceNotFoundException("TreasuryReport", "id", id)`.

---

## 10. Controller Endpoints

### `AnalyticsController` — base `/api/v1/analytics`

| Method | Path | Role guard | Params | Response |
|---|---|---|---|---|
| GET | `/dashboard` | (none) + entity-scoping | `entityId?` (Long), `date` (ISO date, required) | `ApiResponse<DashboardResponse>` |
| GET | `/placement-ladder` | (none) | — | `ApiResponse<MaturityLadderResponse>` |
| GET | `/pool-utilisation` | (none) | — | `ApiResponse<List<PoolUtilResponse>>` |
| GET | `/idle-cash` | (none) + entity-scoping | `entityId?` (Long), `date` (ISO date, required) | `ApiResponse<IdleCashResponse>` |
| GET | `/fx-exposure` | `TREASURY_MANAGER`, `FINANCE_CONTROLLER`, `TREASURY_ADMIN` | `date` (ISO date, required) | `ApiResponse<FXExposureResponse>` |
| GET | `/payment-volume` | `TREASURY_MANAGER`, `FINANCE_CONTROLLER`, `TREASURY_ADMIN` | `from`, `to` (ISO date, required) | `ApiResponse<PaymentVolumeResponse>` |

### `TreasuryReportController` — base `/api/v1/reports/treasury`

| Method | Path | Role guard | Params | Response |
|---|---|---|---|---|
| POST | `/generate` | `TREASURY_MANAGER`, `FINANCE_CONTROLLER`, `TREASURY_ADMIN` | `@Valid` body `GenerateTreasuryReportRequest` | `201 CREATED`, `ApiResponse<TreasuryReportResponse>` ("Treasury report generated successfully") |
| GET | (root) | (none) | `Pageable` (default size 10) | `ApiResponse<Page<TreasuryReportResponse>>` |
| GET | `/{id}` | (none) | `id` path var | `ApiResponse<TreasuryReportResponse>` |

All responses are wrapped in the platform's standard `ApiResponse` envelope.

---

## 11. Security & RBAC

Role guards use Spring's `@PreAuthorize("hasAnyRole(...)")`. The full role set is `TREASURY_ANALYST, TREASURY_MANAGER, CASH_OPS, IC_LOAN_OFFICER, FINANCE_CONTROLLER, TREASURY_ADMIN` (`entity/enums/UserRole.java`).

**Method-level RBAC:**
- *Open to any authenticated role* (no `@PreAuthorize`): `/dashboard`, `/placement-ladder`, `/pool-utilisation`, `/idle-cash`, plus the report reads `GET /` and `GET /{id}`.
- *Restricted* to `TREASURY_MANAGER` + `FINANCE_CONTROLLER` + `TREASURY_ADMIN`: `/fx-exposure`, `/payment-volume`, and `POST /generate`. (The task brief abbreviates these as "MANAGER / FINANCE_CONTROLLER"; in code the exact role constants are `TREASURY_MANAGER`, `FINANCE_CONTROLLER`, and `TREASURY_ADMIN` is also included.)

**Entity-scoping (`security/EntityAccessGuard`):**
- `GROUP_LEVEL_ROLES = {TREASURY_ADMIN, TREASURY_MANAGER, FINANCE_CONTROLLER}`. For these (and for an anonymous/null user, which `isGroupLevel()` treats as group-level), `scopedEntityId()` returns `null` → no restriction.
- For any other role (e.g. `TREASURY_ANALYST`, `CASH_OPS`, `IC_LOAN_OFFICER`), `scopedEntityId()` returns the user's own `entityId`.
- **Applied on `/dashboard` and `/idle-cash` only.** In both service methods the guard's `scopedEntityId()` overrides whatever `entityId` the client passed, so an entity-scoped user can never use the `entityId` query param to peek at another entity's positions/placements/loans — they are silently confined to their own entity.
- `/fx-exposure`, `/payment-volume`, `/pool-utilisation`, and `/placement-ladder` do **not** apply entity scoping; the first two are already restricted to group-level roles by `@PreAuthorize`, so the open visibility is consistent. (Pool utilisation and the placement ladder are open to all roles and group-wide — a deliberate or at least notable choice; see §15.)

The combination is *defence in two layers*: coarse role gating via `@PreAuthorize`, plus row-scoping via `EntityAccessGuard` for the two entity-parameterised endpoints.

---

## 12. Cross-Cutting Concerns

- **Dependency direction:** this module depends on the daily-position, placement, intercompany-loan, payment, and pool modules (via their repositories and `PlacementService`). None of those modules depend back on analytics. Analytics is a strict consumer / leaf-on-top.
- **Read-only by design:** every analytics method is `@Transactional(readOnly = true)`. The single write in the entire module is `reportRepository.save(...)` inside `generateReport` (a read-write `@Transactional`).
- **Auditing:** report generation logs `AuditAction.REPORT_GENERATED` (`"REPORT_GENERATED"`) against target type `"TREASURY_REPORT"` and the saved report id, including the client IP. Analytics reads are not audited (no state change).
- **Money handling:** `MoneyUtil.scaled` enforces scale 4 / HALF_UP on the headline monetary totals; `PERCENT_SCALE = 2` is used for the utilisation percentage. Per-currency maps in FX exposure and payment volume hold raw summed balances (not re-scaled).
- **JSON storage:** `JsonUtil.toJson` (a shared `ObjectMapper` wrapper) serialises the computed metric object; on `JsonProcessingException` it throws `BusinessRuleViolationException`.
- **Reference generation:** `ReferenceGenerator.generate("TR", today, count()+1, 4)` produces sortable `TR-yyyyMMdd-NNNN` references, the same utility used for payments and IC loans.

---

## 13. Complete File Inventory

| Layer | File |
|---|---|
| Entity | `entity/TreasuryReport.java` |
| Enum | `entity/enums/ReportType.java` |
| Repository | `repository/TreasuryReportRepository.java` |
| Request DTO | `dto/request/GenerateTreasuryReportRequest.java` |
| Response DTOs | `dto/response/DashboardResponse.java`, `PoolUtilResponse.java`, `IdleCashResponse.java`, `FXExposureResponse.java`, `PaymentVolumeResponse.java`, `TreasuryReportResponse.java`, `MaturityLadderResponse.java` (reused), `MaturityBucketResponse.java` (nested in ladder) |
| Mapper | `mapper/TreasuryReportMapper.java` |
| Service interfaces | `service/AnalyticsService.java`, `service/TreasuryReportService.java` |
| Service impls | `service/impl/AnalyticsServiceImpl.java`, `service/impl/TreasuryReportServiceImpl.java` |
| Controllers | `controller/AnalyticsController.java`, `controller/TreasuryReportController.java` |
| Utilities | `util/JsonUtil.java`, `util/MoneyUtil.java`, `util/ReferenceGenerator.java` |
| Security | `security/EntityAccessGuard.java` |
| Consumed (cross-module) | `repository/{DailyPosition,Placement,IntercompanyLoan,PaymentInstruction,PoolStructure,PoolMembership}Repository.java`, `service/PlacementService.java` (`getMaturityLadder`), `constants/AuditAction.java`, `audit/AuditService.java`, `util/SecurityUtil.java`, `entity/DailyPosition.java`, `entity/enums/AccountType.java` |

---

## 14. Evaluator Q&A

**Q1. Why is the analytics layer read-only and "computed" rather than persisted?**
Analytics figures are derived projections of mutable source data (positions, placements, loans, payments, pools) that change continuously. Persisting them would risk staleness and duplicated source-of-truth. Every `AnalyticsServiceImpl` method is `@Transactional(readOnly = true)` and builds a fresh DTO on each call. Durability is provided *only on demand* via a `TreasuryReport`, which deliberately freezes a point-in-time snapshot as JSON.

**Q2. How exactly is pool utilisation % calculated, and how is divide-by-zero avoided?**
For each active pool: `utilisation = totalMemberBalance × 100 / totalTargetBalance`, computed with `.divide(totalTarget, 2, HALF_UP)`. The division only runs when `totalTarget.signum() > 0`; otherwise utilisation is set to `BigDecimal.ZERO`. `totalMemberBalance` is the sum of each active member account's closing balance from *today's* daily position (zero if none exists), and `totalTargetBalance` is the sum of members' `targetBalance`.

**Q3. How is idle cash determined?**
A position counts as idle iff the account exists and is of type `AccountType.CURRENT` **and** its `closingBalance.signum() > 0` (strictly positive). Such balances are summed into `totalIdleCash`, grouped by currency, and counted. Non-current accounts (overdraft, pool header/member, escrow) and zero/negative balances are excluded — the metric measures uninvested positive cash sitting in operating accounts.

**Q4. How is FX exposure aggregated, and is it net or gross?**
`getFxExposure(date)` loads all daily positions for the date and merges each position's `closingBalance` into a per-currency map. Because closing balances can be positive or negative and are simply summed, the per-currency figure is the **net** position in that currency. `currencyCount` is just the number of distinct currencies present. It is always group-wide (no entity scoping).

**Q5. How does the dashboard scope data for a non-group user?**
At the top of `getDashboard`, `EntityAccessGuard.scopedEntityId()` is consulted. For non-group roles it returns the user's own entity id, which **overrides** the `requestedEntityId` parameter: `entityId = (scopedEntityId != null) ? scopedEntityId : requestedEntityId`. Positions, placements, and loans are then all filtered to that entity. The same override exists in `getIdleCash`.

**Q6. Is the pending-payment count on the dashboard entity-scoped?**
No. `pendingPaymentCount` is always `paymentRepository.countByStatus(PENDING)` — a group-wide count, independent of the resolved `entityId`. This is a subtle inconsistency: every other dashboard figure respects scoping, but the pending-payment count does not.

**Q7. Why are the metrics stored as a JSON `TEXT` column instead of normalised tables?**
The six report types produce heterogeneous shapes (a dashboard, a list of pool rows, a bucketed ladder, currency maps, a loan-book map). Modelling each as relational tables would be heavy and brittle. Storing the already-computed DTO as a JSON blob (`JsonUtil.toJson`) keeps the report schema uniform (`metrics TEXT`) while preserving the exact computed structure for later display. The trade-off is that the JSON is opaque to SQL querying.

**Q8. How are treasury report references generated and are they guaranteed unique?**
`ReferenceGenerator.generate("TR", LocalDate.now(), reportRepository.count() + 1, 4)` yields `TR-yyyyMMdd-NNNN`. The column is declared `unique`. However, the sequence is derived from `count() + 1`, which is not concurrency-safe: two simultaneous transactions could compute the same sequence. The unique constraint would then cause one save to fail rather than produce a duplicate — uniqueness is enforced by the DB, not by the sequence logic.

**Q9. What is the dependency direction of this module?**
Strictly downstream-consuming. Analytics depends on the data-producing modules' repositories and on `PlacementService`; those modules have no compile-time dependency on analytics. `TreasuryReportServiceImpl` further depends on `AnalyticsService`. This keeps the platform's core domain free of any reporting concerns.

**Q10. Where is the only database write in this module, and what guards it?**
`reportRepository.save(report)` inside `TreasuryReportServiceImpl.generateReport`, which runs in a read-write `@Transactional`. It is guarded by `@PreAuthorize("hasAnyRole('TREASURY_MANAGER','FINANCE_CONTROLLER','TREASURY_ADMIN')")` on `POST /generate` and followed by an `AuditAction.REPORT_GENERATED` audit entry. All analytics endpoints perform no writes.

**Q11. Why do `DAILY_POSITION` and `LIQUIDITY_SUMMARY` produce identical output?**
Both `case` arms in `computeMetrics` delegate to `analyticsService.getDashboard(null, to)`. They are two named report categories backed by the same underlying dashboard computation — the distinction is purely a label for the consumer.

**Q12. How does `IC_LOAN_BOOK` differ from the other report types in how it is computed?**
It is the only type *not* delegated to `AnalyticsService`. `buildLoanBook()` is implemented locally in the report service: it loads all loans (`findAll()`), sums `outstandingBalance` and `totalRepaid`, counts by status, and returns a `Map<String,Object>` (`totalLoans`, `totalOutstanding`, `totalRepaid`, `countByStatus`). There is no corresponding live analytics endpoint for the loan book.

**Q13. When a report is generated, how is the entity scope applied to the computed metrics?**
It is not. `computeMetrics` invokes the analytics methods with `entityId = null` (group scope) for `IDLE_CASH` and the dashboard arms. The `scopeType` / `entityScope` fields on the request/entity are stored as descriptive metadata only; they do not drive the computation. (Note also that report generation is restricted to group-level roles, for whom `EntityAccessGuard` would return `null` anyway.)

**Q14. Why is aggregation done in Java rather than via database aggregate queries?**
The repositories expose only finder methods returning entity collections (e.g. `findByPositionDate`, `findByPaymentDateBetween`, `findByStatus`). The services fold these into `BigDecimal` totals and `HashMap` breakdowns in memory. This keeps the queries simple and reusable across modules, at the cost of pulling full rows; the one DB-side aggregate used is `countByStatus` for the pending-payment count.

**Q15. Are the per-currency map values rounded to the monetary scale?**
Inconsistently. Headline totals (`totalClosingBalance`, `totalIdleCash`, `totalAmount`, etc.) are run through `MoneyUtil.scaled` (scale 4, HALF_UP). The per-currency maps in `FXExposureResponse.exposureByCurrency`, `PaymentVolumeResponse.amountByCurrency`, `IdleCashResponse.idleCashByCurrency`, and `DashboardResponse.closingBalanceByCurrency` hold the raw summed `BigDecimal`s without an explicit re-scale.

**Q16. What happens if metric serialisation fails?**
`JsonUtil.toJson` catches `JsonProcessingException` and rethrows a `BusinessRuleViolationException("Failed to serialise data to JSON: ...")`, which the global exception handler surfaces as an error response. The transaction would roll back, so no partial report is saved.

---

## 15. Pitfalls & Design Decisions

- **`pendingPaymentCount` ignores entity scope.** As noted in Q6, the dashboard's pending-payment count is always group-wide even for an entity-scoped user. This is the one dashboard figure that leaks group-level information; if strict isolation is required, this should be replaced with an entity-filtered count.
- **Pool utilisation and placement ladder are open to all roles and never entity-scoped.** Any authenticated user can see group-wide pool funding and the full maturity ladder. This may be intentional (operational transparency) but is asymmetric with the scoping applied to dashboard/idle-cash.
- **Reference sequence is not concurrency-safe.** `count() + 1` can collide under concurrent generation; the DB unique constraint catches it as a failed save rather than producing a wrong reference. A DB sequence or retry would be more robust.
- **`scopeType` / `entityScope` are free text and unvalidated against actual entities.** They are descriptive labels (`@Size`-limited only) and do not influence the computed metrics, which always run at group scope. A reader could be misled into thinking a report labelled with an `entityScope` was filtered to that entity — it is not.
- **`FX_EXPOSURE` net summation hides gross risk.** Because positive and negative closing balances net within a currency, a currency that is large-long in one account and large-short in another shows near-zero exposure. For risk management a gross/long-short split may be preferable.
- **Per-currency maps unrounded.** Minor display inconsistency (Q15) — totals are scale-4 but the breakdown values are raw.
- **JSON metrics are opaque to SQL.** Storing metrics as a `TEXT` blob simplifies the schema but prevents querying or aggregating across saved reports in the database; any analysis of historical reports must parse the JSON application-side.
- **Exhaustive `switch` on `ReportType`.** Using a Java 21 arrow-`switch` with no `default` means adding a new `ReportType` constant will cause a compile error until a `case` is added — a deliberate safety property.
- **Anonymous user treated as group-level.** `EntityAccessGuard.isGroupLevel()` returns `true` when the current user is `null`. In normal operation endpoints are authenticated, but this default is worth noting.
