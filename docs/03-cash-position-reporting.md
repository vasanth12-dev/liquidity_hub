# Module 2.3 — Cash Position & Balance Reporting

*LiquidityHub — Spring Boot 3.3 / Java 21 treasury backend*

This document describes the **daily cash position** and **consolidated cash report** sub-domain of LiquidityHub. Everything below is grounded directly in the source under `src/main/java/com/liquidityhub/`. No code was modified to produce this document.

---

## 1. Purpose & Business Context

A corporate treasury must know, every business day, **how much cash it controls and where it sits**. LiquidityHub models this in two layers:

1. **Daily cash positioning** (`DailyPosition`) — the end-of-day cash position for *one* bank account on *one* date. It captures the opening balance, the day's total credits and debits, and a server-computed closing balance. This is the atomic unit of cash visibility.

2. **Consolidated group reporting** (`ConsolidatedCashReport`) — a point-in-time roll-up across many accounts/entities for a chosen *scope* (the whole group, a single legal entity, a treasury region, or a currency). It separates **cash in hand** from **borrowings**, computes a **net cash position**, and attaches an **FX exposure summary** broken down by currency.

The business problems this solves:

- **Multi-bank / multi-currency aggregation.** A single corporate entity typically holds many bank accounts across multiple banks and currencies. Each account's position is recorded individually (`DailyPosition`), then summarised (`PositionSummaryResponse`) or consolidated (`ConsolidatedCashReport`).
- **Group reporting.** Treasury management and finance controllers need a consolidated view that nets surplus cash against overdrafts/borrowings, with the residual FX exposure visible per currency, so they can fund shortfalls, invest surpluses, and report group liquidity to the board.
- **Provisional vs confirmed control.** Positions start as `PROVISIONAL` (still being assembled / reconciled during the day) and are promoted to `CONFIRMED` by a treasury manager. Reports start as `DRAFT` and are promoted to `FINALISED` by a finance controller. This gives a clean four-eyes-style separation between data entry and sign-off.

---

## 2. Domain Theory

### Opening / credits / debits / closing
The fundamental cash identity used throughout the module is:

```
closingBalance = openingBalance + totalCredits − totalDebits
```

This is implemented in `PositionServiceImpl.computeClosing(...)`:

```java
private BigDecimal computeClosing(BigDecimal opening, BigDecimal credits, BigDecimal debits) {
    return MoneyUtil.scaled(opening.add(credits).subtract(debits));
}
```

The closing balance is **always derived server-side** and is **never accepted from the client** (see §7). The same identity is re-applied incrementally by Payment execution (`applyDebitToPosition`) and by Pooling sweeps (`recomputeClosing`) when they move money through an account during the day (see §12).

### Provisional vs confirmed positions
- **PROVISIONAL** — the position is still mutable. Cash Ops can revise it via `updatePosition`, and automated processes (sweeps, payment execution) can keep mutating its credits/debits. Newly created positions always start here.
- **CONFIRMED** — a treasury manager has signed off. The position becomes **immutable**: `updatePosition` rejects any further change with a `BusinessRuleViolationException` ("A confirmed position cannot be modified").

### Cash-in-hand vs borrowings
When consolidating, the report classifies each account's closing balance **by sign**:
- A **non-negative** closing balance (`signum() >= 0`) is **cash in hand** — money the group holds.
- A **negative** closing balance is treated as a **borrowing** (e.g. an overdraft). Its absolute value is added to `totalBorrowings`.

This is exactly the logic in `CashReportServiceImpl.generateReport`:

```java
if (closing.signum() >= 0) {
    totalCash = totalCash.add(closing);
} else {
    totalBorrowings = totalBorrowings.add(closing.abs());
}
```

Note that **zero counts as cash in hand**, not borrowings (`>= 0`).

### Net cash position
The consolidated **net cash position** is the group's true liquidity after offsetting borrowings:

```
netCashPosition = totalCashInHand − totalBorrowings
```

Implemented as `MoneyUtil.scaled(scaledCash.subtract(scaledBorrowings))`.

### FX exposure summary
While consolidating, the service also accumulates closing balances **per currency** into a `Map<String, BigDecimal>` (`fxExposure`). This map is what tells treasury how much net exposure it carries in each currency. It is serialised to JSON and stored in the `fx_exposure_summary` `TEXT` column (see §4, §9). Because it sums the *signed* closing balance per currency, a currency can show a negative net exposure (a net borrowing in that currency).

---

## 3. Request Flow

The module exposes two REST surfaces. The flow for both is the standard LiquidityHub layered pipeline.

**Daily position (write):**
```
HTTP request
  → PositionController                       (@PreAuthorize role gate, @Valid DTO)
    → PositionService (interface)
      → PositionServiceImpl                  (@Transactional business logic)
        → EntityAccessGuard                  (entity-scope check)
        → BankAccountRepository              (load + validate account)
        → DailyPositionRepository            (duplicate guard, persist)
        → MoneyUtil                          (scale + compute closing)
        → AuditService                       (audit trail)
        → PositionMapper                     (entity → PositionResponse)
  ← ApiResponse<PositionResponse> wrapped in ResponseEntity
```

**Consolidated report (write):**
```
HTTP request
  → CashReportController                     (@PreAuthorize role gate, @Valid DTO)
    → CashReportService (interface)
      → CashReportServiceImpl                (@Transactional business logic)
        → validate scopeType against VALID_SCOPE_TYPES
        → UserRepository                     (resolve generatedBy)
        → DailyPositionRepository            (findByPositionDate + scope filter)
        → MoneyUtil / JsonUtil               (scale totals, serialise FX map)
        → ConsolidatedCashReportRepository   (persist)
        → AuditService                       (audit trail)
        → CashReportMapper                   (entity → CashReportResponse)
  ← ApiResponse<CashReportResponse> wrapped in ResponseEntity
```

Reads (`GET`) follow the same layering minus the role gate (they are open to all authenticated users), with entity-scoping applied inside the service for position reads.

---

## 4. Data Model

### `DailyPosition` (table `daily_positions`)
File: `entity/DailyPosition.java`. Extends `BaseEntity` (which supplies `createdAt` / `updatedAt`, surfaced in `PositionResponse`).

Class-level annotations: `@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor @Entity`, plus:

```java
@Table(name = "daily_positions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_position",
                columnNames = {"account_id", "position_date"}))
```

A **unique constraint `uk_position` on `(account_id, position_date)`** enforces at most one position row per account per day.

| Field | Java type | Column | Type / constraints | Annotations |
|---|---|---|---|---|
| `positionId` | `Long` | `position_id` | PK, identity | `@Id`, `@GeneratedValue(IDENTITY)`, `@Column` |
| `account` | `BankAccount` | `account_id` | FK, NOT NULL | `@ManyToOne(LAZY, optional=false)`, `@JoinColumn(nullable=false)` |
| `entity` | `CorporateEntity` | `entity_id` | FK, NOT NULL | `@ManyToOne(LAZY, optional=false)`, `@JoinColumn(nullable=false)` |
| `positionDate` | `LocalDate` | `position_date` | NOT NULL; part of unique key | `@Column(nullable=false)` |
| `currency` | `String` | `currency` | NOT NULL, `length=5` | `@Column(nullable=false, length=5)` |
| `openingBalance` | `BigDecimal` | `opening_balance` | NOT NULL, `DECIMAL(19,4)` | `@Column(nullable=false, precision=19, scale=4)` |
| `totalCredits` | `BigDecimal` | `total_credits` | NOT NULL, `DECIMAL(19,4)` | `@Column(nullable=false, precision=19, scale=4)` |
| `totalDebits` | `BigDecimal` | `total_debits` | NOT NULL, `DECIMAL(19,4)` | `@Column(nullable=false, precision=19, scale=4)` |
| `closingBalance` | `BigDecimal` | `closing_balance` | NOT NULL, `DECIMAL(19,4)`; **computed** | `@Column(nullable=false, precision=19, scale=4)` |
| `status` | `PositionStatus` | `status` | NOT NULL, `length=20`, stored as STRING | `@Enumerated(STRING)`, `@Column(nullable=false, length=20)` |

Notes:
- **Both** `account_id` and `entity_id` are stored as direct FKs. The entity is denormalised onto the position (copied from `account.getEntity()` at creation) so positions can be queried and scoped by entity without traversing the account.
- All four monetary fields are `DECIMAL(19,4)` — see §14 for the rationale.
- The class Javadoc explicitly states `closingBalance` is "always computed server-side ... and is never accepted from a client request."

### `ConsolidatedCashReport` (table `consolidated_cash_reports`)
File: `entity/ConsolidatedCashReport.java`. Extends `BaseEntity`. No unique constraint (multiple reports may exist for the same date/scope — e.g. successive drafts).

Class-level annotations: `@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor @Entity @Table(name = "consolidated_cash_reports")`.

| Field | Java type | Column | Type / constraints | Annotations |
|---|---|---|---|---|
| `reportId` | `Long` | `report_id` | PK, identity | `@Id`, `@GeneratedValue(IDENTITY)`, `@Column` |
| `reportDate` | `LocalDate` | `report_date` | NOT NULL | `@Column(nullable=false)` |
| `entityScope` | `String` | `entity_scope` | NOT NULL, `length=200` | `@Column(nullable=false, length=200)` |
| `scopeType` | `String` | `scope_type` | NOT NULL, `length=20` | `@Column(nullable=false, length=20)` |
| `totalCashInHand` | `BigDecimal` | `total_cash_in_hand` | NOT NULL, `DECIMAL(19,4)` | `@Column(nullable=false, precision=19, scale=4)` |
| `totalBorrowings` | `BigDecimal` | `total_borrowings` | NOT NULL, `DECIMAL(19,4)` | `@Column(nullable=false, precision=19, scale=4)` |
| `netCashPosition` | `BigDecimal` | `net_cash_position` | NOT NULL, `DECIMAL(19,4)`; **computed** | `@Column(nullable=false, precision=19, scale=4)` |
| `fxExposureSummary` | `String` | `fx_exposure_summary` | `TEXT` (nullable), JSON payload | `@Column(columnDefinition = "TEXT")` |
| `generatedBy` | `User` | `generated_by_id` | FK, NOT NULL | `@ManyToOne(LAZY, optional=false)`, `@JoinColumn(nullable=false)` |
| `status` | `ReportStatus` | `status` | NOT NULL, `length=20`, stored as STRING | `@Enumerated(STRING)`, `@Column(nullable=false, length=20)` |

Notes:
- `scopeType` is stored as a free-text `String` (validated against a fixed set in the service), **not** as a JPA enum. `entityScope` is the scope *value* (an entity name, a region id, a currency code, or ignored for `ALL`).
- `fxExposureSummary` is a JSON document (currency → net closing balance) stored in a `TEXT` column. It is the only non-scalar field.
- `netCashPosition` is computed server-side; the class Javadoc states `netCashPosition = totalCashInHand - totalBorrowings`.

---

## 5. Enumerations

### `PositionStatus` (`entity/enums/PositionStatus.java`)
```java
public enum PositionStatus {
    PROVISIONAL,
    CONFIRMED
}
```
Confirmation status of a daily cash position. New positions are `PROVISIONAL`; `confirmPosition` promotes to `CONFIRMED`, after which the position is immutable.

### `ReportStatus` (`entity/enums/ReportStatus.java`)
```java
public enum ReportStatus {
    DRAFT,
    FINALISED
}
```
Lifecycle status of a consolidated cash report. Generated reports are `DRAFT`; `finaliseReport` promotes to `FINALISED`.

Both enums are persisted as `EnumType.STRING` (column length 20), so the stored value is the literal name, not an ordinal.

The valid **scope types** for a report are *not* an enum; they are a `Set<String>` constant in `CashReportServiceImpl`:
```java
private static final Set<String> VALID_SCOPE_TYPES = Set.of("ALL", "ENTITY", "REGION", "CURRENCY");
```

---

## 6. Repository Layer

### `DailyPositionRepository` (`repository/DailyPositionRepository.java`)
Extends `JpaRepository<DailyPosition, Long>`. Five derived (method-name) queries:

| Method | Returns | Generated query / purpose |
|---|---|---|
| `findByAccount_AccountIdAndPositionDate(Long accountId, LocalDate positionDate)` | `Optional<DailyPosition>` | Traverses the `account` association down to `account.accountId` and matches `positionDate`. Looks up the single (account, date) position — used by Payment execution and Sweeps to load-or-create the day's position. Backed by the `uk_position` unique key, so at most one row matches. |
| `existsByAccount_AccountIdAndPositionDate(Long accountId, LocalDate positionDate)` | `boolean` | Existence check for the same (account, date) key — used as the **duplicate guard** in `createPosition` before inserting. Cheaper than fetching the row. |
| `findByPositionDate(LocalDate positionDate)` | `List<DailyPosition>` | All positions on a date (across every account/entity). Used by `getSummary` (group view) and as the base set for `CashReportServiceImpl.resolvePositions`. |
| `findByEntity_EntityIdAndPositionDate(Long entityId, LocalDate positionDate)` | `List<DailyPosition>` | Traverses the `entity` association to `entity.entityId` and matches `positionDate`. Used by `getSummary` when scoped to a single entity. |
| `findByEntity_EntityId(Long entityId, Pageable pageable)` | `Page<DailyPosition>` | Paged listing of all positions for an entity. Used by `getAllPositions` when the caller is entity-scoped (non-group-level). |

The `_` in `findByAccount_AccountId` / `findByEntity_EntityId` is Spring Data's explicit **property traversal** separator, telling the parser to navigate into the nested association rather than treating `AccountAccountId` as a single property.

### `ConsolidatedCashReportRepository` (`repository/ConsolidatedCashReportRepository.java`)
Extends `JpaRepository<ConsolidatedCashReport, Long>` with **no custom methods**. Reports are only ever retrieved by id (`findById`) or paged (`findAll(Pageable)`); the consolidation reads positions, not prior reports.

---

## 7. DTOs

### Requests

**`CreatePositionRequest`** (`dto/request/CreatePositionRequest.java`)
| Field | Type | Validation |
|---|---|---|
| `accountId` | `Long` | `@NotNull` |
| `positionDate` | `LocalDate` | `@NotNull` |
| `openingBalance` | `BigDecimal` | `@NotNull` (may be negative — no sign constraint) |
| `totalCredits` | `BigDecimal` | `@NotNull`, `@PositiveOrZero` |
| `totalDebits` | `BigDecimal` | `@NotNull`, `@PositiveOrZero` |

**Critically, there is no `closingBalance` field.** The client cannot supply it; it is computed server-side. There is also no `currency` field — currency is copied from the account. `openingBalance` deliberately has no sign constraint (an account can open the day overdrawn), whereas credits and debits must be non-negative.

**`UpdatePositionRequest`** (`dto/request/UpdatePositionRequest.java`)
| Field | Type | Validation |
|---|---|---|
| `openingBalance` | `BigDecimal` | `@NotNull` |
| `totalCredits` | `BigDecimal` | `@NotNull`, `@PositiveOrZero` |
| `totalDebits` | `BigDecimal` | `@NotNull`, `@PositiveOrZero` |

The account and date are **immutable** on update (no fields for them), and again **no `closingBalance`** — it is recomputed. The Javadoc states "The account and date are immutable; the closing balance is recomputed server-side."

**`GenerateCashReportRequest`** (`dto/request/GenerateCashReportRequest.java`)
| Field | Type | Validation |
|---|---|---|
| `reportDate` | `LocalDate` | `@NotNull` |
| `scopeType` | `String` | `@NotBlank`, `@Size(max=20)` (then validated against `ALL/ENTITY/REGION/CURRENCY`) |
| `entityScope` | `String` | `@NotBlank`, `@Size(max=200)` |

`@Size(max=20)` and `@Size(max=200)` mirror the column lengths in `consolidated_cash_reports`. Bean Validation only checks `scopeType` is non-blank and ≤20 chars; the **enumerated membership** check happens in the service.

### Responses

**`PositionResponse`** (`dto/response/PositionResponse.java`) — flat projection of a position: `positionId`, `accountId`, `accountNumber`, `entityId`, `entityName`, `positionDate`, `currency`, `openingBalance`, `totalCredits`, `totalDebits`, `closingBalance`, `status` (`PositionStatus`), `createdAt`, `updatedAt`. It flattens both FK associations to id + display name.

**`PositionSummaryResponse`** (`dto/response/PositionSummaryResponse.java`) — aggregate view: `positionDate`, `entityId` (the resolved scope, may be null for group), `totalAccounts` (`int`), `totalOpeningBalance`, `totalCredits`, `totalDebits`, `totalClosingBalance`, and `closingBalanceByCurrency` (`Map<String, BigDecimal>`).

**`CashReportResponse`** (`dto/response/CashReportResponse.java`) — projection of a report: `reportId`, `reportDate`, `entityScope`, `scopeType`, `totalCashInHand`, `totalBorrowings`, `netCashPosition`, `fxExposureSummary` (the raw JSON string), `generatedById`, `generatedByName`, `status` (`ReportStatus`), `createdAt`, `updatedAt`.

All response DTOs are `@Builder`-based immutable-style projections; the controllers wrap them in the shared `ApiResponse<T>` envelope.

---

## 8. Mappers

Both mappers are hand-written `@Component` classes (not MapStruct), each exposing a single `toResponse` method that null-guards the input and null-guards each association before dereferencing.

**`PositionMapper.toResponse(DailyPosition)`** (`mapper/PositionMapper.java`)
- Returns `null` if the position is null.
- Reads `account` and `entity`; emits `accountId`/`accountNumber` from `BankAccount`, `entityId`/`entityName` from `CorporateEntity`, each guarded with `account != null ? ... : null` so a missing association degrades gracefully rather than NPE-ing.
- Copies the scalar fields and `createdAt`/`updatedAt` straight through.

**`CashReportMapper.toResponse(ConsolidatedCashReport)`** (`mapper/CashReportMapper.java`)
- Returns `null` if the report is null.
- Flattens `generatedBy` (`User`) to `generatedById` (`getUserId`) and `generatedByName` (`getName`), null-guarded.
- Passes `fxExposureSummary` through verbatim as the JSON string (no deserialisation — the consumer receives raw JSON).

Neither mapper performs any computation; they are pure projections.

---

## 9. Service Logic in Depth

### `PositionServiceImpl` (`service/impl/PositionServiceImpl.java`)
Annotated `@Service @RequiredArgsConstructor @Slf4j`. Dependencies: `DailyPositionRepository`, `BankAccountRepository`, `PositionMapper`, `AuditService`.

#### `createPosition(CreatePositionRequest)` — `@Transactional`
1. **Load account** via `accountRepository.findById`; throws `ResourceNotFoundException("BankAccount", "id", ...)` if absent.
2. **Entity-scope assertion:** `EntityAccessGuard.assertCanAccessEntity(account.getEntity().getEntityId())` — an entity-scoped user may not record a position for an account belonging to another entity.
3. **Closed-account guard:** if `account.getStatus() == AccountStatus.CLOSED`, throws `AccountFrozenException("Cannot record a position for a closed account")`. (Note: only `CLOSED` is blocked here, not `FROZEN`.)
4. **Duplicate guard:** if `existsByAccount_AccountIdAndPositionDate(accountId, positionDate)` is true, throws `DuplicateResourceException("DailyPosition", "account/date", accountId + "/" + date)` — enforcing the one-position-per-account-per-day rule at the application layer (backed by the DB unique key).
5. **Scale inputs** through `MoneyUtil.scaled(...)` (HALF_UP to scale 4) for opening, credits, debits.
6. **Compute closing** = `MoneyUtil.scaled(opening + credits − debits)` via `computeClosing`.
7. **Build the entity:** account, `entity = account.getEntity()` (denormalised), date, `currency = account.getCurrency()` (copied from the account, never from the client), the three scaled amounts, computed closing, and `status = PROVISIONAL`.
8. **Persist**, log, **audit** `AuditAction.POSITION_CREATED`, and map to `PositionResponse`.

#### `updatePosition(Long, UpdatePositionRequest)` — `@Transactional`
1. Load via `findPositionOrThrow` (`ResourceNotFoundException` if absent).
2. **Confirmed guard:** if `status == CONFIRMED`, throws `BusinessRuleViolationException("A confirmed position cannot be modified")`.
3. Re-scale opening/credits/debits, set them, and **recompute** the closing balance.
4. Persist, log (with `SecurityUtil.getCurrentUserEmail()`), audit, map.
   - *Observation:* the audit action recorded here is `AuditAction.POSITION_CREATED` (not a distinct "updated" action). There is no `POSITION_UPDATED` constant in `AuditAction` (§12), so updates reuse the create action.

#### `confirmPosition(Long)` — `@Transactional`
1. Load via `findPositionOrThrow`.
2. **Idempotency/repeat guard:** if already `CONFIRMED`, throws `BusinessRuleViolationException("Position is already confirmed")`.
3. Set `status = CONFIRMED`, persist, log, audit `AuditAction.POSITION_CONFIRMED`, map.
   - Confirmation does **not** recompute balances; it only flips status (and thereby locks the row against further edits).

#### `getAllPositions(Pageable)` — `@Transactional(readOnly = true)`
Uses `EntityAccessGuard.scopedEntityId()`: group-level users get `findAll(pageable)` (all entities); entity-scoped users get `findByEntity_EntityId(scopedEntityId, pageable)`. Maps each element to `PositionResponse`.

#### `getPositionById(Long)` — `@Transactional(readOnly = true)`
Loads, then `assertCanAccessEntity(position.getEntity().getEntityId())` so an entity-scoped user cannot read another entity's position by id, then maps.

#### `getSummary(LocalDate date, Long entityId)` — `@Transactional(readOnly = true)`
1. **Entity-scope override:** if `scopedEntityId()` is non-null (caller is entity-scoped), the passed-in `entityId` is **overridden** with the caller's own entity id — an entity-scoped user can never summarise another entity, regardless of the query param.
2. Select positions: `findByEntity_EntityIdAndPositionDate(entityId, date)` if an entity id is in play, else `findByPositionDate(date)` for the group.
3. **Aggregate** by iterating: sum opening, credits, debits, closing; and `closingByCurrency.merge(currency, closingBalance, BigDecimal::add)` to build the **per-currency closing map**.
4. Build `PositionSummaryResponse` with `totalAccounts = positions.size()`, the four scaled totals, and the per-currency map. (The per-currency map values are *not* re-scaled in the builder; only the four scalar totals are passed through `MoneyUtil.scaled`.)

### `CashReportServiceImpl` (`service/impl/CashReportServiceImpl.java`)
Annotated `@Service @RequiredArgsConstructor @Slf4j`. Dependencies: `ConsolidatedCashReportRepository`, `DailyPositionRepository`, `UserRepository`, `CashReportMapper`, `AuditService`.

#### `generateReport(GenerateCashReportRequest)` — `@Transactional`
1. **Validate scope type:** `scopeType = request.getScopeType().toUpperCase()`; if not in `VALID_SCOPE_TYPES` (`ALL/ENTITY/REGION/CURRENCY`), throws `BusinessRuleViolationException("Scope type must be one of ...")`. (Case-insensitive because of the `toUpperCase()`.)
2. **Resolve generator:** load the current user (`SecurityUtil.getCurrentUserId()` → `userRepository.findById`), else `ResourceNotFoundException("User", ...)`. This becomes `generatedBy`.
3. **Resolve positions** via `resolvePositions(scopeType, request)`:
   - Base set = `findByPositionDate(reportDate)` (every position on the date).
   - `ENTITY` → filter where `entity.entityName` equals `entityScope` (case-insensitive).
   - `REGION` → filter where `entity.treasuryRegionId` equals `entityScope` (case-insensitive).
   - `CURRENCY` → filter where `position.currency` equals `entityScope` (case-insensitive).
   - `ALL` (default branch) → no filter; use the whole base set.
   - All filters null-guard `p.getEntity()` before dereferencing.
4. **Derive totals by sign:** iterate positions; for each `closing = position.getClosingBalance()`:
   - `closing.signum() >= 0` → add to `totalCash` (cash in hand);
   - else → add `closing.abs()` to `totalBorrowings`.
   - Always: `fxExposure.merge(currency, closing, BigDecimal::add)` (signed per-currency net).
5. **Scale and net:** `scaledCash = MoneyUtil.scaled(totalCash)`, `scaledBorrowings = MoneyUtil.scaled(totalBorrowings)`, `netCashPosition = MoneyUtil.scaled(scaledCash − scaledBorrowings)`.
6. **Serialise FX:** `fxExposureSummary = JsonUtil.toJson(fxExposure)` (JSON `TEXT`).
7. **Build** the report with the scaled totals, net, FX JSON, `entityScope`, normalised `scopeType`, `generatedBy`, and `status = DRAFT`. Persist, log, audit `AuditAction.REPORT_GENERATED`, map.

#### `finaliseReport(Long)` — `@Transactional`
1. Load via `findReportOrThrow` (`ResourceNotFoundException` if absent).
2. **DRAFT→FINALISED guard:** if already `FINALISED`, throws `BusinessRuleViolationException("Report is already finalised")`.
3. Set `status = FINALISED`, persist, log, audit `AuditAction.REPORT_FINALISED`, map. Finalisation does **not** recompute totals — it is purely a sign-off flag; the snapshot computed at generation time is what gets locked.

#### Reads
`getAllReports(Pageable)` → `findAll(pageable).map(toResponse)` (no entity-scope filtering — reports are group artefacts). `getReportById(Long)` → load-or-throw then map.

---

## 10. Controller Endpoints

### `PositionController` — base path `/api/v1/positions`

| Method | Path | Role (`@PreAuthorize`) | Request | Response (`ApiResponse<…>`) | HTTP status |
|---|---|---|---|---|---|
| POST | `/api/v1/positions` | `CASH_OPS`, `TREASURY_ADMIN` | `CreatePositionRequest` (`@Valid` body) | `PositionResponse` | `201 CREATED` |
| PUT | `/api/v1/positions/{id}` | `CASH_OPS`, `TREASURY_ADMIN` | `UpdatePositionRequest` (`@Valid` body) | `PositionResponse` | `200 OK` |
| PUT | `/api/v1/positions/{id}/confirm` | `TREASURY_MANAGER`, `TREASURY_ADMIN` | path id | `PositionResponse` | `200 OK` |
| GET | `/api/v1/positions` | any authenticated | `Pageable` (default size 10) | `Page<PositionResponse>` | `200 OK` |
| GET | `/api/v1/positions/summary` | any authenticated | `date` (ISO date, required), `entityId` (optional) query params | `PositionSummaryResponse` | `200 OK` |
| GET | `/api/v1/positions/{id}` | any authenticated | path id | `PositionResponse` | `200 OK` |

### `CashReportController` — base path `/api/v1/reports/cash`

| Method | Path | Role (`@PreAuthorize`) | Request | Response (`ApiResponse<…>`) | HTTP status |
|---|---|---|---|---|---|
| POST | `/api/v1/reports/cash/generate` | `TREASURY_MANAGER`, `FINANCE_CONTROLLER`, `TREASURY_ADMIN` | `GenerateCashReportRequest` (`@Valid` body) | `CashReportResponse` | `201 CREATED` |
| PUT | `/api/v1/reports/cash/{id}/finalise` | `FINANCE_CONTROLLER`, `TREASURY_ADMIN` | path id | `CashReportResponse` | `200 OK` |
| GET | `/api/v1/reports/cash` | any authenticated | `Pageable` (default size 10) | `Page<CashReportResponse>` | `200 OK` |
| GET | `/api/v1/reports/cash/{id}` | any authenticated | path id | `CashReportResponse` | `200 OK` |

All responses are wrapped in the shared `ApiResponse<T>` envelope; write endpoints include a success message ("Position recorded successfully", "Cash report finalised successfully", etc.). GET endpoints carry no `@PreAuthorize` and so are available to any authenticated principal, with finer entity-scoping enforced inside the service layer (positions only).

---

## 11. Security & RBAC

Two layers combine: **role-based** (`@PreAuthorize` at the controller) and **entity-scoped** (`EntityAccessGuard` inside the service).

**Role gates (from `@PreAuthorize`):**
- **Record / revise a position** → `CASH_OPS` or `TREASURY_ADMIN` (data entry is an operational task).
- **Confirm a position** → `TREASURY_MANAGER` or `TREASURY_ADMIN` (sign-off is segregated from entry).
- **Generate a report** → `TREASURY_MANAGER`, `FINANCE_CONTROLLER`, or `TREASURY_ADMIN`.
- **Finalise a report** → `FINANCE_CONTROLLER` or `TREASURY_ADMIN` (final sign-off restricted to the controller function).
- **All reads** → no role annotation; open to any authenticated user.

`TREASURY_ADMIN` appears on every write as a super-role.

**Entity-scoping (`EntityAccessGuard`, used only on the position side):**
- Group-level roles — `TREASURY_ADMIN`, `TREASURY_MANAGER`, `FINANCE_CONTROLLER` — have **cross-entity visibility** (`scopedEntityId()` returns `null`).
- Other roles (e.g. `CASH_OPS`) are restricted to their own entity.
- `createPosition` and `getPositionById` call `assertCanAccessEntity(...)`, throwing `UnauthorizedOperationException` on a cross-entity attempt.
- `getAllPositions` and `getSummary` silently **narrow** the result set / override the `entityId` param to the caller's own entity for scoped users — they cannot widen scope via query params.
- **Reports are *not* entity-scoped** in the service. Report read/list and the consolidation itself operate group-wide; access is governed purely by the role gates (which only group-level + admin roles can pass for generate/finalise).

---

## 12. Cross-Cutting Concerns

### Audit trail
Every state-changing operation writes an audit record via `AuditService.logSuccess(userId, email, action, recordType, recordId, clientIp)` using `SecurityUtil` for the actor/IP. Record types are the constants `"POSITION"` and `"REPORT"`. Actions (from `constants/AuditAction.java`):
- `POSITION_CREATED` — emitted by **both** `createPosition` *and* `updatePosition` (there is no separate `POSITION_UPDATED` constant).
- `POSITION_CONFIRMED` — by `confirmPosition`.
- `REPORT_GENERATED` — by `generateReport`.
- `REPORT_FINALISED` — by `finaliseReport`.

### Monetary & JSON utilities
- `MoneyUtil.scaled(BigDecimal)` forces scale 4 with `RoundingMode.HALF_UP` (scale from `AppConstants.MONETARY_SCALE = 4`), treating `null` as zero. Every monetary value written by this module passes through it, guaranteeing consistency with the `DECIMAL(19,4)` columns. `MoneyUtil.nullToZero` exists as a helper but is not used by this module's paths.
- `JsonUtil.toJson(Object)` serialises the FX map via a shared Jackson `ObjectMapper`, wrapping failures in `BusinessRuleViolationException`.

### Positions are written into by Pooling sweeps and Payment execution
This is a key dependency: **the position table is not only written through the position API.** Two other modules mutate `DailyPosition` rows for the day using the *same* repository (`DailyPositionRepository`) and the *same* closing identity:

- **Payment execution** (`PaymentServiceImpl.applyDebitToPosition`): when a payment is executed, it loads the (account, date) position via `findByAccount_AccountIdAndPositionDate`, **or creates a fresh PROVISIONAL one** (all amounts zero) if none exists, adds the payment amount to `totalDebits`, recomputes `closingBalance = opening + credits − debits` via `MoneyUtil.scaled`, and saves. So an executed outbound payment increases that account's debits and lowers its closing balance for the day.

- **Pooling sweeps** (`SweepServiceImpl`): a sweep run calls `getOrCreatePosition` for the header account and each member account (again creating a zeroed PROVISIONAL position if absent), then `debit(...)` / `credit(...)` the member and header positions as cash is physically swept, each followed by `recomputeClosing(...)` (identical identity). Both ends are saved.

**Implications for evaluators:**
1. A `DailyPosition` can come into existence **without** anyone calling `POST /positions` — it may be auto-created by a payment or a sweep.
2. The manually entered `totalCredits`/`totalDebits` and the system-applied amounts share the same fields; a position's closing balance reflects the cumulative effect of manual entry + payments + sweeps for that day.
3. Because both downstream writers operate only while a position is mutable, the **CONFIRMED lock matters operationally** — once confirmed, the position should no longer be moving, but note the downstream writers do not themselves check `status` before mutating (they recompute closing regardless). The intended discipline is to confirm positions only at end of day after all sweeps/payments have settled.

---

## 13. Complete File Inventory

| Layer | File (under `src/main/java/com/liquidityhub/`) |
|---|---|
| Entity | `entity/DailyPosition.java` |
| Entity | `entity/ConsolidatedCashReport.java` |
| Enum | `entity/enums/PositionStatus.java` |
| Enum | `entity/enums/ReportStatus.java` |
| Repository | `repository/DailyPositionRepository.java` |
| Repository | `repository/ConsolidatedCashReportRepository.java` |
| DTO (request) | `dto/request/CreatePositionRequest.java` |
| DTO (request) | `dto/request/UpdatePositionRequest.java` |
| DTO (request) | `dto/request/GenerateCashReportRequest.java` |
| DTO (response) | `dto/response/PositionResponse.java` |
| DTO (response) | `dto/response/PositionSummaryResponse.java` |
| DTO (response) | `dto/response/CashReportResponse.java` |
| Mapper | `mapper/PositionMapper.java` |
| Mapper | `mapper/CashReportMapper.java` |
| Service (iface) | `service/PositionService.java` |
| Service (iface) | `service/CashReportService.java` |
| Service (impl) | `service/impl/PositionServiceImpl.java` |
| Service (impl) | `service/impl/CashReportServiceImpl.java` |
| Controller | `controller/PositionController.java` |
| Controller | `controller/CashReportController.java` |
| Util | `util/MoneyUtil.java` |
| Util | `util/JsonUtil.java` |
| Supporting (referenced) | `security/EntityAccessGuard.java`, `constants/AuditAction.java`, `constants/AppConstants.java`, `entity/BaseEntity.java` (createdAt/updatedAt), `dto/response/ApiResponse.java` |
| Cross-module writers | `service/impl/PaymentServiceImpl.java` (`applyDebitToPosition`), `service/impl/SweepServiceImpl.java` (`getOrCreatePosition`, `debit`/`credit`/`recomputeClosing`) |

---

## 14. Evaluator Q&A

**Q1. Why is `closingBalance` computed server-side instead of accepted from the client?**
Closing is a *derived* quantity (`opening + credits − debits`). Accepting it from the client would let a caller submit an inconsistent triple (e.g. credits/debits that don't reconcile to the stated closing), corrupting every downstream consolidation. The DTOs (`CreatePositionRequest`, `UpdatePositionRequest`) deliberately omit the field, and the service computes it via `computeClosing` in both create and update so the invariant cannot be violated.

**Q2. Why `DECIMAL(19,4)` and `RoundingMode.HALF_UP`?**
Money must never be stored as a binary floating-point type (`double`/`float`) because base-2 cannot represent decimal fractions like 0.10 exactly, producing drift that accumulates across millions of aggregated rows. `DECIMAL(19,4)` gives exact base-10 arithmetic with 4 decimal places (enough for sub-cent / FX precision) and up to 15 integer digits (large group totals). HALF_UP is the conventional commercial rounding rule ("round half away from zero"), centralised in `MoneyUtil.scaled` so every amount in the module rounds identically — matching the column scale exactly and avoiding scale-mismatch surprises on persistence.

**Q3. Why can't a position be edited once `CONFIRMED`?**
Confirmation is the treasury manager's sign-off that the day's cash figure is final and trustworthy. If it could still be edited, the sign-off would be meaningless and the audit trail unreliable. `updatePosition` therefore throws `BusinessRuleViolationException` when `status == CONFIRMED`. This enforces a one-way `PROVISIONAL → CONFIRMED` lifecycle with a clean separation between mutable working data and immutable signed-off data.

**Q4. Why the unique constraint on `(account_id, position_date)`?**
A bank account has exactly one cash position per calendar day. The unique key `uk_position` makes a second insert impossible at the database level, preventing double-counting in summaries and reports. The application also checks `existsByAccount_AccountIdAndPositionDate` first to return a clean `DuplicateResourceException` instead of surfacing a raw constraint-violation SQL error.

**Q5. How does `getSummary` aggregate across currencies?**
It sums the scalar totals (opening/credits/debits/closing) across all matching positions *regardless of currency* — which is acceptable only as a count-and-roll figure — and separately builds `closingBalanceByCurrency` via `merge(currency, closing, BigDecimal::add)`. The per-currency map is the meaningful FX-aware view; the flat `totalClosingBalance` is a naive arithmetic sum of mixed-currency amounts (no FX conversion is performed), so consumers should read it as an aggregate counter, not a single-currency figure.

**Q6. How is the consolidated net cash position derived?**
During `generateReport`, each position's closing balance is bucketed by sign: non-negative into `totalCashInHand`, negative (as absolute value) into `totalBorrowings`. The net is `totalCashInHand − totalBorrowings` (re-scaled). This nets surplus cash against overdrafts/borrowings to give the group's true available liquidity.

**Q7. Why is FX exposure stored as JSON text rather than as columns or a child table?**
The set of currencies in a report is open-ended and varies per report, so fixed columns won't work and a child table would be heavyweight for a read-only summary. A JSON `TEXT` blob (currency → net amount) is a compact, schema-flexible snapshot frozen at generation time. `JsonUtil.toJson` serialises it; `CashReportResponse` returns it verbatim for the client to parse. The trade-off is that it is not queryable via SQL.

**Q8. What do `PROVISIONAL` vs `CONFIRMED` mean operationally?**
`PROVISIONAL` = the position is still being assembled/reconciled during the day and may keep changing (manual revisions, sweeps, payment execution). `CONFIRMED` = a treasury manager has signed it off as the final end-of-day figure; it is then immutable. The intended workflow is to confirm only after all intraday cash movements have settled.

**Q9. What do `DRAFT` vs `FINALISED` mean for a report, and does finalising recompute anything?**
`DRAFT` is a generated-but-not-signed report; `FINALISED` is controller-approved. `finaliseReport` only flips the status — it does **not** recompute totals. The numbers are a snapshot taken at generation time, so finalisation freezes that exact snapshot rather than re-reading positions (which might have changed since).

**Q10. How does the `scopeType` filtering work, and what does `entityScope` mean per type?**
`resolvePositions` starts from all positions on the report date, then filters: `ENTITY` matches `entity.entityName == entityScope`; `REGION` matches `entity.treasuryRegionId == entityScope`; `CURRENCY` matches `position.currency == entityScope`; `ALL` applies no filter (and `entityScope` is effectively ignored). All comparisons are case-insensitive (`equalsIgnoreCase`), and `scopeType` itself is upper-cased and validated against `{ALL, ENTITY, REGION, CURRENCY}`.

**Q11. Why is `scopeType` validated in two places (Bean Validation and the service)?**
`@NotBlank`/`@Size(max=20)` on the DTO is structural validation (present, not too long for the column). The *semantic* check — that the value is one of the four allowed scope types — lives in the service as a `Set` membership test, throwing `BusinessRuleViolationException`. Keeping the enumerated business rule in the service means it can evolve (and emit a domain-specific error) without coupling to annotation constraints.

**Q12. Why is `currency` copied from the account instead of taken from the request?**
A position's currency is an attribute of the underlying bank account, not a free choice of the data-entry user. Copying `account.getCurrency()` (and denormalising it onto the position) prevents a mismatch between an account and the currency recorded against its position, and is why `CreatePositionRequest` has no currency field.

**Q13. Can a `DailyPosition` exist without anyone calling the position API?**
Yes. Both `PaymentServiceImpl.applyDebitToPosition` and `SweepServiceImpl.getOrCreatePosition` create a zeroed `PROVISIONAL` position on demand (via `findByAccount_AccountIdAndPositionDate(...).orElseGet(...)`) when one doesn't already exist for the account/date, then mutate its credits/debits. So payments and sweeps can materialise positions implicitly.

**Q14. Why does `updatePosition` audit as `POSITION_CREATED` rather than a distinct update action?**
`AuditAction` defines only `POSITION_CREATED` and `POSITION_CONFIRMED` for positions — there is no `POSITION_UPDATED` constant — so `updatePosition` reuses `POSITION_CREATED`. This is a real characteristic of the code (arguably an imprecision in the audit taxonomy): an evaluator reading the audit log cannot distinguish an initial create from a subsequent provisional revision by action name alone (only by record id repetition / timestamps).

**Q15. How is cross-entity data leakage prevented on the read paths?**
For positions: `getPositionById` calls `assertCanAccessEntity`, and `getAllPositions`/`getSummary` use `scopedEntityId()` to narrow/override the query to the caller's own entity for non-group-level roles. Group-level roles (admin/manager/controller) get unrestricted visibility. Reports are intentionally group-wide and rely solely on the role gates for protection.

**Q16. Why are the FK associations `FetchType.LAZY`?**
`DailyPosition.account`/`entity` and `ConsolidatedCashReport.generatedBy` are `@ManyToOne(fetch = LAZY)` to avoid eagerly loading the full parent graph on every query (important when listing pages of positions). The mappers run inside `@Transactional` service methods, so the lazy associations are still initialised within the open persistence context when projected to DTOs.

---

## 15. Pitfalls & Design Decisions

1. **Mixed-currency scalar totals in the summary.** `PositionSummaryResponse.totalClosingBalance` (and the other scalar totals) sums amounts across currencies with no FX conversion. The per-currency map is the FX-correct view; the scalar total is a naive aggregate. Consumers must not treat it as a single-currency figure.

2. **Per-currency map values are not re-scaled.** In `getSummary`, only the four scalar totals pass through `MoneyUtil.scaled`. The `closingBalanceByCurrency` values are sums of already-scaled stored balances, so they remain at scale 4 in practice — but they are not explicitly normalised in the builder.

3. **Reports are immutable snapshots.** Finalisation does not refresh totals. A report generated against `PROVISIONAL` positions that later change will not reflect those changes, by design. Regenerate (a new report row) rather than expecting `finalise` to update figures.

4. **Audit taxonomy gap for updates.** Updates reuse `POSITION_CREATED` (see Q14). If precise update auditing is required, a `POSITION_UPDATED` action would need to be added.

5. **Closed vs frozen accounts.** `createPosition` blocks only `AccountStatus.CLOSED` (via `AccountFrozenException`, despite the name). It does not block a `FROZEN` account from receiving a manually entered position. Evaluate whether frozen accounts should also be blocked.

6. **Downstream writers ignore `status`.** Payment execution and sweeps recompute the closing balance whether or not the position is `CONFIRMED`; the lock is only enforced on the manual `updatePosition` path. Operational discipline (confirm only at end of day) is what prevents a confirmed position from drifting.

7. **`signum() >= 0` puts zero into cash, not borrowings.** A zero closing balance is classified as cash in hand. This is a deliberate boundary choice but worth noting when reconciling counts.

8. **No entity-scoping on reports.** Any role that can pass the report role gate sees/generates group-wide data. This is intentional (consolidation is a group function) but means there is no per-entity report isolation.

9. **`scopeType` stored as free text.** It is a `String` column (validated by a service-side `Set`), not a JPA enum, so a future invalid value reaching the DB by another path would not be caught by the schema. The service validation is the only guard.

10. **Manual mappers, not MapStruct.** `PositionMapper`/`CashReportMapper` are hand-written and null-defensive. They are simple and explicit, at the cost of being maintained by hand when DTOs change.
