# Module 2.4 — Cash Pooling & Sweep Management

*LiquidityHub treasury backend — Spring Boot 3.3 / Java 21. This document is grounded entirely in the source code under `src/main/java/com/liquidityhub/`. No code was modified in producing it.*

---

## 1. Purpose & Business Context

A corporate treasury rarely keeps cash in a single account. Operating cash is spread across dozens or hundreds of bank accounts owned by different legal entities, in different currencies, at different banks. Each idle balance is a missed opportunity: surplus cash sitting in a subsidiary account earns little, while another account may be running an overdraft at penal rates. **Cash pooling** is the discipline of concentrating these fragmented balances so that the group's net position can be invested, funded, or hedged centrally.

This module implements the LiquidityHub answer to that problem:

- **Pool structures** (`PoolStructure`) — a logical grouping of bank accounts around a single *header* (concentration) account.
- **Pool memberships** (`PoolMembership`) — the participating *member* accounts, each carrying a *target* and *minimum* balance and a *sweep direction*.
- **Sweep execution** (`SweepExecution` + `SweepServiceImpl.executeSweep`) — the algorithm that, for a given day, compares each member's actual closing balance against its target/minimum and physically moves cash to or from the header account, recording the outcome.

### Cash concentration: physical vs notional pooling

The `PoolType` enum (`entity/enums/PoolType.java`) recognises three structures:

| Pool type | Cash physically moved? | What it models |
|-----------|------------------------|----------------|
| `ZERO_BALANCING` | Yes | Member balances are swept so each member ends at (or near) zero; all surplus concentrates in the header. |
| `TARGET_BALANCING` | Yes | Member balances are swept down to / topped up to a configured *target*, leaving a working buffer in each member. |
| `NOTIONAL` | **No** | Balances are *offset for interest calculation only*; no money actually moves between accounts. |

The code makes the physical-vs-notional distinction explicit and load-bearing: `SweepServiceImpl.executeSweep` **rejects** any attempt to sweep a `NOTIONAL` pool, and `TreasuryScheduler.runEndOfDaySweeps` **skips** notional pools entirely. In a notional pool the bank computes interest on the net combined position while leaving each account's actual cash in place, so there is no debit/credit to apply — which is exactly why this implementation refuses to run the balancing algorithm against it.

### Zero-balancing vs target-balancing in this codebase

The implementation does not branch its arithmetic on `ZERO_BALANCING` vs `TARGET_BALANCING`. Instead, the *effective* behaviour is driven entirely by each membership's `targetBalance`, `minimumBalance` and `sweepDirection`. A zero-balancing arrangement is expressed simply by configuring members with a target (and minimum) of `0`; a target-balancing arrangement sets non-zero targets. The `PoolType` therefore serves as a documentation/classification attribute and as the gate that blocks notional sweeps — the numeric outcome is a function of the membership parameters, not the pool type.

---

## 2. Domain Theory

### Pool header vs member accounts

Every pool has exactly one **header account** (`PoolStructure.headerAccount`, a `@ManyToOne` to `BankAccount`) and zero or more **member accounts** (each represented by a `PoolMembership` row). These are distinguished at the account-type level:

- The header account must be `AccountType.POOL_HEADER` (enforced in `PoolServiceImpl.createPool`).
- Every member account must be `AccountType.POOL_MEMBER` (enforced in `PoolServiceImpl.addMember`).

The header is the concentration point: in a sweep, surplus cash flows *into* the header and top-up cash flows *out of* it. The header therefore acts as the group's central liquidity buffer for that currency.

### Target balance and minimum balance

Each membership carries two thresholds, both `DECIMAL(19,4)`:

- **`targetBalance`** — the balance the member account *should* hold after balancing. Surplus above target is swept out; a shortfall below minimum is topped up *to the target* (not merely to the minimum).
- **`minimumBalance`** — the floor that triggers a top-up. The account is allowed to drift down to the minimum before any top-up fires.

A firm invariant ties these together: **`minimumBalance ≤ targetBalance`**. This is validated in both `addMember` and `updateMember` (`if (request.getMinimumBalance().compareTo(request.getTargetBalance()) > 0) throw ...`). It must hold because a top-up restores the account *to the target* — if the minimum exceeded the target the rule would be self-contradictory.

### Sweep direction (`SweepDirection`)

`entity/enums/SweepDirection.java` defines the per-member balancing policy:

- **`AUTO_SWEEP`** — only *upward* concentration. When the member balance exceeds its target, the excess (`balance − target`) is moved to the header. Shortfalls are left alone.
- **`AUTO_TOP_UP`** — only *downward* funding. When the member balance falls *below* its minimum, the account is funded *from the header* back up to its target (`target − balance`). Surpluses are left alone.
- **`BOTH`** — both behaviours are active; the member is kept inside its `[minimum, target]` band, swept down to target when above and topped up to target when below minimum.

### Sweep frequency (`SweepFrequency`)

`entity/enums/SweepFrequency.java`: `EOD`, `INTRADAY`, `MANUAL`. This is the cadence at which sweeps are *expected*. The automated scheduler (`TreasuryScheduler.runEndOfDaySweeps`) acts only on `EOD` pools; `INTRADAY` and `MANUAL` pools are swept by explicit API calls to `POST /api/v1/pools/{id}/sweep`. (The execution algorithm itself is identical regardless of frequency — frequency only governs *who/what* triggers it.)

### Why notional pools don't physically move cash

In a notional pool the banking arrangement nets balances *for interest purposes* without transferring funds; legal/tax structures often forbid the intercompany loans that physical movement implies. Because LiquidityHub's sweep algorithm models movement as real debits and credits on `DailyPosition` rows, applying it to a notional pool would fabricate cash movements that never occur. The code therefore treats a notional sweep as a business-rule violation rather than silently producing a no-op.

---

## 3. Request Flow

All pool/member/sweep operations enter through `PoolController` (`@RequestMapping("/api/v1/pools")`). The typical write path:

```
HTTP request
  → PoolController (@Valid on body, @PreAuthorize role gate, @PathVariable ids)
    → PoolService / SweepService (interface)
      → PoolServiceImpl / SweepServiceImpl (@Transactional)
          • load aggregate(s) via repositories (findById / findByPool_...)
          • enforce business rules (account type, currency, duplicates, min≤target, status)
          • mutate / persist entities (PoolStructure, PoolMembership, DailyPosition, SweepExecution)
          • record audit via AuditService
          • (sweep only) publish a SWEEP notification
          • map entity → response DTO via PoolMapper / SweepMapper
      ← response DTO
    ← ApiResponse<T> envelope
  ← ResponseEntity (200 / 201 / 204)
```

The scheduled path bypasses the controller: `TreasuryScheduler.runEndOfDaySweeps` calls `SweepService.executeSweep(poolId)` directly for each eligible pool.

---

## 4. Data Model

### 4.1 `PoolStructure` (`entity/PoolStructure.java`, table `pool_structures`)

Extends `BaseEntity` (supplies audit timestamps `createdAt`/`updatedAt` surfaced in responses).

| Field | Column | Type / constraint | Notes |
|-------|--------|-------------------|-------|
| `poolId` | `pool_id` | `@Id`, `IDENTITY` | PK |
| `poolName` | `pool_name` | `nullable=false, unique=true, length=200` | Globally unique pool name (case-insensitive uniqueness enforced in service, see §6). |
| `poolType` | `pool_type` | `@Enumerated(STRING), nullable=false, length=30` | `PoolType`. |
| `headerAccount` | `header_account_id` | `@ManyToOne(LAZY, optional=false)`, `@JoinColumn(nullable=false)` | FK to `BankAccount`; must be `POOL_HEADER`. |
| `currency` | `currency` | `nullable=false, length=5` | Must equal the header account's currency. |
| `sweepFrequency` | `sweep_frequency` | `@Enumerated(STRING), nullable=false, length=20` | `SweepFrequency`. |
| `status` | `status` | `@Enumerated(STRING), nullable=false, length=20` | `PoolStatus` (`ACTIVE` / `SUSPENDED`). |

### 4.2 `PoolMembership` (`entity/PoolMembership.java`, table `pool_memberships`)

Carries a composite unique constraint `uk_pool_member` over `(pool_id, member_account_id)` — an account can belong to a given pool only once.

| Field | Column | Type / constraint | Notes |
|-------|--------|-------------------|-------|
| `membershipId` | `membership_id` | `@Id`, `IDENTITY` | PK |
| `pool` | `pool_id` | `@ManyToOne(LAZY, optional=false)` | FK to `PoolStructure`. |
| `memberAccount` | `member_account_id` | `@ManyToOne(LAZY, optional=false)` | FK to `BankAccount`; must be `POOL_MEMBER`. |
| `targetBalance` | `target_balance` | `precision=19, scale=4, nullable=false` | Desired post-sweep balance. |
| `minimumBalance` | `minimum_balance` | `precision=19, scale=4, nullable=false` | Top-up trigger floor; `≤ targetBalance`. |
| `sweepDirection` | `sweep_direction` | `@Enumerated(STRING), nullable=false, length=20` | `SweepDirection`. |
| `status` | `status` | `@Enumerated(STRING), nullable=false, length=20` | `MembershipStatus` (`ACTIVE` / `INACTIVE`). |
| | unique | `uk_pool_member (pool_id, member_account_id)` | One membership per (pool, account). |

### 4.3 `SweepExecution` (`entity/SweepExecution.java`, table `sweep_executions`)

The immutable audit record of one sweep run.

| Field | Column | Type / constraint | Notes |
|-------|--------|-------------------|-------|
| `sweepId` | `sweep_id` | `@Id`, `IDENTITY` | PK |
| `pool` | `pool_id` | `@ManyToOne(LAZY, optional=false)` | FK to `PoolStructure`. |
| `executionDate` | `execution_date` | `LocalDate, nullable=false` | The business day swept (`LocalDate.now()`). |
| `totalSweepAmount` | `total_sweep_amount` | `precision=19, scale=4, nullable=false` | Sum of all positive amounts moved (sweeps + top-ups). |
| `membersSwept` | `members_swept` | `int, nullable=false` | Count of members where a non-zero amount actually moved. |
| `headerBalanceAfter` | `header_balance_after` | `precision=19, scale=4, nullable=false` | Header `closingBalance` at the end of the run. |
| `triggeredByUser` | `triggered_by_user_id` | `@ManyToOne(LAZY)` — **nullable** | The user who triggered it; `null` for scheduled (system) runs. |
| `status` | `status` | `@Enumerated(STRING), nullable=false, length=30` | `SweepStatus`. |

`triggeredByUser` is the only nullable FK in the three entities, and it is nullable *by design*: a scheduled EOD sweep has no authenticated user (see §9 and §14).

### 4.4 `DailyPosition` (`entity/DailyPosition.java`, table `daily_positions`) — the sweep substrate

Sweeps do not move cash in the abstract; they adjust `DailyPosition` rows. Relevant fields:

- Unique constraint `uk_position (account_id, position_date)` — one position per account per day.
- `openingBalance`, `totalCredits`, `totalDebits`, `closingBalance` — all `DECIMAL(19,4)`.
- **Invariant** (documented in the class javadoc and enforced by the sweep recompute logic): `closingBalance = openingBalance + totalCredits − totalDebits`, *always computed server-side and never accepted from a client*.
- `status` — `PositionStatus`; `CONFIRMED` positions are locked (the sweep skips them, see §9).

The sweep moves money by adjusting `totalDebits`/`totalCredits` on the member and header positions and recomputing each closing balance through this invariant.

---

## 5. Enumerations

| Enum | File | Values | Meaning |
|------|------|--------|---------|
| `PoolType` | `enums/PoolType.java` | `NOTIONAL`, `ZERO_BALANCING`, `TARGET_BALANCING` | Pooling structure; `NOTIONAL` blocks physical sweeps. |
| `PoolStatus` | `enums/PoolStatus.java` | `ACTIVE`, `SUSPENDED` | Pool lifecycle; only `ACTIVE` pools may sweep. |
| `SweepFrequency` | `enums/SweepFrequency.java` | `EOD`, `INTRADAY`, `MANUAL` | Cadence; scheduler runs `EOD` pools only. |
| `SweepDirection` | `enums/SweepDirection.java` | `AUTO_SWEEP`, `AUTO_TOP_UP`, `BOTH` | Per-member balancing policy. |
| `MembershipStatus` | `enums/MembershipStatus.java` | `ACTIVE`, `INACTIVE` | Only `ACTIVE` members participate in sweeps; removal sets `INACTIVE`. |
| `SweepStatus` | `enums/SweepStatus.java` | `EXECUTED`, `PARTIALLY_EXECUTED`, `FAILED` | Outcome of a run (see §9 resolveStatus). |

All enums are persisted `@Enumerated(EnumType.STRING)` — values are stored as text, so order changes are safe and renames are breaking.

---

## 6. Repository Layer

### `PoolStructureRepository` (`JpaRepository<PoolStructure, Long>`)
- **`existsByPoolNameIgnoreCase(String poolName)`** — case-insensitive existence check used by `createPool` to reject duplicate pool names *before* relying on the DB unique constraint, producing a clean `DuplicateResourceException` instead of a constraint-violation error.
- Inherited `findAll(Pageable)`, `findById`, `existsById`, `save` are used throughout.

### `PoolMembershipRepository` (`JpaRepository<PoolMembership, Long>`)
- **`findByPool_PoolId(Long poolId)`** → `List<PoolMembership>` — all memberships (any status) for a pool; used by `getPoolById` to build the detail response.
- **`findByPool_PoolIdAndStatus(Long poolId, MembershipStatus status)`** → `List<PoolMembership>` — used by `executeSweep` with `ACTIVE` to fetch only participating members (skips `INACTIVE`/removed ones).
- **`findByMembershipIdAndPool_PoolId(Long membershipId, Long poolId)`** → `Optional<PoolMembership>` — scopes a membership lookup to its parent pool so a caller cannot mutate a membership via the wrong pool's URL (defends `updateMember`/`removeMember`).
- **`existsByPool_PoolIdAndMemberAccount_AccountId(Long poolId, Long memberAccountId)`** → `boolean` — duplicate-membership guard in `addMember`, mirroring the `uk_pool_member` constraint.

### `SweepExecutionRepository` (`JpaRepository<SweepExecution, Long>`)
- **`findByPool_PoolId(Long poolId, Pageable)`** → `Page<SweepExecution>` — paged sweep history for one pool, backing `GET /{id}/sweeps`.

---

## 7. DTOs & Validation

### Request DTOs

**`CreatePoolRequest`** — `poolName` (`@NotBlank`, `@Size max 200`), `poolType` (`@NotNull`), `headerAccountId` (`@NotNull`), `currency` (`@NotBlank`, `@Size min 3 max 5`), `sweepFrequency` (`@NotNull`).

**`UpdatePoolRequest`** — `poolName`, `poolType`, `sweepFrequency` (same validations). **Header account and currency are deliberately absent** — the class javadoc states they are immutable after creation, and `updatePool` only mutates name/type/frequency.

**`AddMemberRequest`** — `memberAccountId` (`@NotNull`), `targetBalance` (`@NotNull`, `@PositiveOrZero`), `minimumBalance` (`@NotNull`, `@PositiveOrZero`), `sweepDirection` (`@NotNull`).

**`UpdateMemberRequest`** — `targetBalance`, `minimumBalance`, `sweepDirection` (same as add) plus `status` (`@NotNull`, `MembershipStatus`). No `memberAccountId` — the account a membership points to is immutable.

**The `min ≤ target` rule** is *not* a bean-validation annotation (it spans two fields); it is enforced imperatively in the service (`addMember` and `updateMember`) and throws `BusinessRuleViolationException("Minimum balance cannot exceed target balance")`.

### Response DTOs

- **`PoolResponse`** — flat pool projection incl. `headerAccountId` + `headerAccountNumber` and audit timestamps.
- **`PoolDetailResponse`** — `PoolResponse` fields plus `List<MembershipResponse> members`.
- **`MembershipResponse`** — membership fields incl. `memberAccountId`/`memberAccountNumber`, target/minimum, direction, status, timestamps.
- **`SweepResponse`** — sweep fields incl. `poolName`, `triggeredByUserId`/`triggeredByUserName` (both null for scheduled runs), `status`, `createdAt`. Used both as the *result* of triggering a sweep and as a *history* list element.

---

## 8. Mappers

Both mappers are hand-written `@Component`s (no MapStruct), each null-guarding entity and nested associations.

**`PoolMapper`**
- `toResponse(PoolStructure)` — flattens header into `headerAccountId`/`headerAccountNumber` (null-safe).
- `toMembershipResponse(PoolMembership)` — flattens pool id and member account id/number.
- `toDetailResponse(PoolStructure, List<PoolMembership>)` — builds `PoolDetailResponse`, streaming the membership list through `toMembershipResponse` into `members`.

**`SweepMapper`**
- `toResponse(SweepExecution)` — flattens pool (`poolId`/`poolName`) and `triggeredByUser` (`triggeredByUserId`/`triggeredByUserName`), each guarded for null so a system-triggered sweep maps cleanly.

---

## 9. Service Logic (In Depth)

### 9.1 `PoolServiceImpl`

`@Service`, constructor-injected, every write method `@Transactional`, reads `@Transactional(readOnly = true)`.

**`createPool(CreatePoolRequest)`**
1. Reject duplicate name: `existsByPoolNameIgnoreCase` → `DuplicateResourceException`.
2. Load header account by id → `ResourceNotFoundException` if missing.
3. **Header must be `POOL_HEADER`** → else `BusinessRuleViolationException`.
4. **Pool currency must match header currency** (`equalsIgnoreCase`) → else `BusinessRuleViolationException`.
5. Build pool with `status = ACTIVE`, save, log, audit `POOL_CREATED`, map to `PoolResponse`.

**`updatePool(id, UpdatePoolRequest)`** — load or 404; set name/type/frequency only (header & currency untouched); save; audit `POOL_UPDATED`.

**`suspendPool(id)`** — load or 404; if already `SUSPENDED` → `BusinessRuleViolationException`; set `SUSPENDED`; save; audit `POOL_UPDATED`. (Suspension is the gate that stops future sweeps — see `executeSweep`.)

**`addMember(poolId, AddMemberRequest)`**
1. Load pool or 404.
2. Load member account or 404.
3. **Member must be `POOL_MEMBER`** → else business-rule violation.
4. **Member account must not be `CLOSED`** → else "Cannot add a closed account to a pool".
5. **Member currency must match pool currency** (`equalsIgnoreCase`).
6. **No duplicate membership** (`existsByPool_PoolIdAndMemberAccount_AccountId`) → `DuplicateResourceException`.
7. **`minimum ≤ target`** → else business-rule violation.
8. Build membership with `status = ACTIVE`, **scaling target & minimum via `MoneyUtil.scaled`** (4 dp, HALF_UP); save; audit `MEMBER_ADDED`.

**`updateMember(poolId, membershipId, UpdateMemberRequest)`** — load membership *scoped to pool* (`findByMembershipIdAndPool_PoolId`) or 404; re-check `minimum ≤ target`; set scaled target/minimum, direction, and status (allowing reactivation/deactivation); save. *(Note: this path records audit action `MEMBER_ADDED`, not a distinct "updated" action — see §15 Pitfalls.)*

**`removeMember(poolId, membershipId)`** — **soft delete**: load membership scoped to pool, set `status = INACTIVE`, save, audit `MEMBER_REMOVED`. The row is retained so historical sweeps remain explainable; future sweeps ignore it because they query only `ACTIVE` members.

### 9.2 `SweepServiceImpl.executeSweep(poolId)` — full algorithm

`@Transactional` (single read-write transaction wrapping the entire run). Step by step:

**Pre-flight gates**
1. Load pool by id → `ResourceNotFoundException` if missing.
2. **If `pool.status != ACTIVE`** → `BusinessRuleViolationException("Cannot sweep a suspended pool")`.
3. **If `pool.poolType == NOTIONAL`** → `BusinessRuleViolationException("Notional pools do not perform physical sweeps")`.

**Setup**
4. `executionDate = LocalDate.now()`.
5. Load **active** members: `findByPool_PoolIdAndStatus(poolId, ACTIVE)`.
6. **Header position get-or-create**: `getOrCreatePosition(headerAccount, executionDate)`. If today's header position is missing it is created with all balances `0` and `status = PROVISIONAL` (entity/currency copied from the account). This guarantees there is always a header position to credit/debit against.

**Per-member loop** (accumulators `totalSwept = 0`, `membersSwept = 0`, `processedCount = 0`):
7. Load the member's position for today (`findByAccount_AccountIdAndPositionDate`, `.orElse(null)`).
8. **Skip if** the position is `null` (no position posted for today) **or** its status is `CONFIRMED` (locked, must not be altered). A warning is logged and the member is *not* counted in `processedCount`.
9. Otherwise increment `processedCount` and call `applyBalancing(member, memberPosition, headerPosition)`:
   - Read member's `closingBalance`, `direction`, `target`, `minimum`.
   - `sweepAllowed = direction ∈ {AUTO_SWEEP, BOTH}`; `topUpAllowed = direction ∈ {AUTO_TOP_UP, BOTH}`.
   - **Sweep branch** — if `sweepAllowed && balance > target`: `amount = balance − target`; `debit(memberPosition, amount)`; `credit(headerPosition, amount)`; return `amount`.
   - **Top-up branch** (checked only if the sweep branch did not fire) — if `topUpAllowed && balance < minimum`: `amount = target − balance`; `debit(headerPosition, amount)`; `credit(memberPosition, amount)`; return `amount`.
   - Otherwise return `0` (balance already within band, or direction doesn't permit the needed action).
10. If `moved > 0`: add to `totalSwept`, increment `membersSwept`.
11. Persist the member position (`positionRepository.save(memberPosition)`).

**Finalise**
12. Persist the header position once after the loop.
13. `status = resolveStatus(activeMembers.size(), processedCount)`:
    - `0` active members → `EXECUTED` (nothing to do is a success).
    - `processedCount == 0` (members existed but all skipped) → `FAILED`.
    - `0 < processedCount < activeCount` → `PARTIALLY_EXECUTED`.
    - `processedCount == activeCount` → `EXECUTED`.
    *(Note `membersSwept` — how many actually moved money — does not affect status; status is about how many members were* processable*, not how many required a move.)*
14. Build & save `SweepExecution`: scaled `totalSweepAmount`, `membersSwept`, `headerBalanceAfter = headerPosition.closingBalance`, `triggeredByUser = resolveCurrentUser()` (null if no authenticated user), `status`.
15. Log, audit `SWEEP_EXECUTED`, publish a `SWEEP` notification (category `SWEEP`, priority `MEDIUM`) to the current user.
16. Map to `SweepResponse`.

**Money helpers**
- `debit(position, amount)` → `totalDebits += amount` (scaled) then `recomputeClosing`.
- `credit(position, amount)` → `totalCredits += amount` (scaled) then `recomputeClosing`.
- `recomputeClosing(position)` → `closing = opening + totalCredits − totalDebits`, scaled. The closing balance is **never set directly** — it is always derived, upholding the `DailyPosition` invariant.

**Why money is conserved.** Every movement is a *paired* debit/credit of the *same `amount`* across exactly two positions:
- Sweep: member debited `amount`, header credited `amount`.
- Top-up: header debited `amount`, member credited `amount`.
Because both legs recompute their closing from the same invariant with the same value, the sum of all closing balances across (members + header) is unchanged by any sweep. Cash is relocated, never created or destroyed.

#### Worked numeric example

Pool: `TARGET_BALANCING`, ACTIVE. One active member account, `direction = AUTO_SWEEP`, `target = 100,000`, `minimum = 50,000`. Today's positions (PROVISIONAL):

| Account | opening | credits | debits | closing |
|---------|--------:|--------:|-------:|--------:|
| Member  | 800,000 | 0 | 0 | 800,000 |
| Header  | 0 (created) | 0 | 0 | 0 |

`applyBalancing`: `sweepAllowed = true`, `balance (800,000) > target (100,000)` → `amount = 800,000 − 100,000 = 700,000`.
- `debit(member, 700,000)` → member `totalDebits = 700,000`, member `closing = 800,000 + 0 − 700,000 = 100,000`.
- `credit(header, 700,000)` → header `totalCredits = 700,000`, header `closing = 0 + 700,000 − 0 = 700,000`.

Result:

| Account | closing |
|---------|--------:|
| Member  | 100,000 (= target) |
| Header  | 700,000 |

`totalSwept = 700,000`, `membersSwept = 1`, `headerBalanceAfter = 700,000`, `status = EXECUTED` (1 of 1 processed). **Conservation check:** before = 800,000 + 0; after = 100,000 + 700,000 = 800,000. ✔

*(Top-up mirror:* if instead the member held 30,000 with `minimum = 50,000`, `target = 100,000` and `direction = AUTO_TOP_UP`/`BOTH`: `30,000 < 50,000` → `amount = 100,000 − 30,000 = 70,000`; header debited 70,000, member credited 70,000 → member closes at the target 100,000.)*

### 9.3 `getSweeps(poolId, pageable)`
`@Transactional(readOnly = true)`: 404 if pool absent (`existsById`), else page `findByPool_PoolId` mapped to `SweepResponse`.

---

## 10. Controller Endpoints

Base: `/api/v1/pools`. Responses wrapped in `ApiResponse<T>`.

| Method | Path | Auth (`@PreAuthorize`) | Body | Success | Service call |
|--------|------|------------------------|------|---------|--------------|
| GET | `/` | none (authenticated) | — | 200, `Page<PoolResponse>` | `getAllPools` |
| GET | `/{id}` | none | — | 200, `PoolDetailResponse` | `getPoolById` |
| POST | `/` | `hasRole('TREASURY_ADMIN')` | `CreatePoolRequest` | 201, `PoolResponse` | `createPool` |
| PUT | `/{id}` | `TREASURY_ADMIN` | `UpdatePoolRequest` | 200, `PoolResponse` | `updatePool` |
| PUT | `/{id}/suspend` | `TREASURY_ADMIN` | — | 200, `Void` | `suspendPool` |
| POST | `/{id}/members` | `TREASURY_ADMIN` | `AddMemberRequest` | 201, `MembershipResponse` | `addMember` |
| PUT | `/{id}/members/{memberId}` | `TREASURY_ADMIN` | `UpdateMemberRequest` | 200, `MembershipResponse` | `updateMember` |
| DELETE | `/{id}/members/{memberId}` | `TREASURY_ADMIN` | — | 204, no body | `removeMember` |
| POST | `/{id}/sweep` | `hasAnyRole('TREASURY_ANALYST','TREASURY_MANAGER','TREASURY_ADMIN')` | — | 200, `SweepResponse` | `executeSweep` |
| GET | `/{id}/sweeps` | none | — | 200, `Page<SweepResponse>` | `getSweeps` |

`@PageableDefault(size = 10)` on the two paged reads.

---

## 11. Security & RBAC

- **Pool administration (create/update/suspend, all member CRUD)** — restricted to `TREASURY_ADMIN`. Structural changes to who is concentrated where are the highest-trust operations.
- **Sweep execution** — `POST /{id}/sweep` allows `TREASURY_ANALYST`, `TREASURY_MANAGER`, *and* `TREASURY_ADMIN`. Running a sweep is an operational, not structural, act, so it is delegated more widely.
- **Reads** (`GET /`, `GET /{id}`, `GET /{id}/sweeps`) carry no `@PreAuthorize`, so they are open to any authenticated principal (subject to the global security filter chain).

**Entity considerations for RBAC.** `SweepExecution.triggeredByUser` records *who* ran a manual sweep, captured via `SecurityUtil.getCurrentUserId()` → `userRepository.findById`. When the scheduler runs the sweep there is no authentication context, so `resolveCurrentUser()` returns `null` and the field is stored null — which the schema permits and the mapper renders as null user id/name, cleanly attributing the run to the system.

---

## 12. Cross-Cutting Concerns

- **Writes to `DailyPosition`.** Sweeps are the cash-movement engine; they mutate (and may *create*) `daily_positions` rows for the day. The header position is get-or-created; member positions are only mutated if they already exist and are not `CONFIRMED`.
- **Auditing.** `AuditService.logSuccess` is called for `POOL_CREATED`, `POOL_UPDATED` (also for suspend), `MEMBER_ADDED` (also for member update), `MEMBER_REMOVED`, and `SWEEP_EXECUTED` — all constants defined in `constants/AuditAction`. Each audit captures user id, email, action, entity type, record id and client IP.
- **Notifications.** A successful sweep publishes a `NotificationCategory.SWEEP` / `NotificationPriority.MEDIUM` message summarising amount, currency and members swept.
- **Scheduled EOD sweeps.** `TreasuryScheduler.runEndOfDaySweeps` (`@Scheduled(cron = "0 30 18 * * *")`, daily 18:30) iterates all pools and calls `executeSweep` only when `status == ACTIVE && sweepFrequency == EOD && poolType != NOTIONAL`. Each pool is swept in its own `try/catch` so one failure cannot abort the batch. Notably this scheduler method is **not** annotated `@Transactional` (unlike the other three jobs in the class) — each `executeSweep` call carries its own transaction, so a failure mid-batch does not roll back already-committed pool sweeps.
- **Money conservation invariant.** Guaranteed by paired debit/credit of equal amounts and server-side closing recomputation (`opening + credits − debits`) via `MoneyUtil.scaled` (4 dp, HALF_UP) — see §9. The `DailyPosition` closing balance is never client-supplied.

---

## 13. File Inventory

**Entities** — `entity/PoolStructure.java`, `entity/PoolMembership.java`, `entity/SweepExecution.java`, `entity/DailyPosition.java` (sweep substrate).
**Enums** — `entity/enums/PoolType.java`, `PoolStatus.java`, `SweepFrequency.java`, `SweepDirection.java`, `MembershipStatus.java`, `SweepStatus.java`.
**Repositories** — `repository/PoolStructureRepository.java`, `PoolMembershipRepository.java`, `SweepExecutionRepository.java` (and `DailyPositionRepository.findByAccount_AccountIdAndPositionDate`).
**Request DTOs** — `dto/request/CreatePoolRequest.java`, `UpdatePoolRequest.java`, `AddMemberRequest.java`, `UpdateMemberRequest.java`.
**Response DTOs** — `dto/response/PoolResponse.java`, `PoolDetailResponse.java`, `MembershipResponse.java`, `SweepResponse.java`.
**Mappers** — `mapper/PoolMapper.java`, `SweepMapper.java`.
**Services** — `service/PoolService.java`, `SweepService.java`, `service/impl/PoolServiceImpl.java`, `service/impl/SweepServiceImpl.java`.
**Controller** — `controller/PoolController.java`.
**Supporting** — `util/MoneyUtil.java`, `scheduler/TreasuryScheduler.java` (`runEndOfDaySweeps`), `constants/AuditAction.java`, `constants/AppConstants.java` (`MONETARY_SCALE = 4`).

---

## 14. Evaluator Q&A

**Q1. Why is money conserved across a sweep?**
Every movement applies the *same* `amount` as a debit to one position and a credit to the other (sweep: member→header; top-up: header→member). Both legs recompute closing from `opening + credits − debits`, so the total of all closing balances is invariant. Cash is relocated, never minted or burned.

**Q2. How is the closing balance recomputed, and why never set directly?**
`recomputeClosing` sets `closing = opening + totalCredits − totalDebits`, scaled to 4 dp HALF_UP. It is always derived from the credit/debit columns so the stored closing can never disagree with the components — matching the `DailyPosition` javadoc invariant that closing is server-computed and never client-supplied.

**Q3. Why are notional pools blocked from sweeping?**
A notional pool offsets balances for interest only; no cash physically moves. The algorithm models movement as real debits/credits, so running it on a notional pool would fabricate non-existent transfers. `executeSweep` throws `BusinessRuleViolationException` and the scheduler skips notional pools.

**Q4. What happens when a member has no position for the day?**
`findByAccount_AccountIdAndPositionDate` returns empty → `null`; the member is skipped with a warning and excluded from `processedCount`. Many such skips drive the run toward `PARTIALLY_EXECUTED` or `FAILED`.

**Q5. What happens when a member's position is `CONFIRMED`?**
It is treated identically to "no modifiable position": skipped, not processed. A `CONFIRMED` position is finalised and must not be altered by an automated sweep.

**Q6. How is `PARTIALLY_EXECUTED` vs `FAILED` vs `EXECUTED` decided?**
`resolveStatus(activeCount, processedCount)`: no active members → `EXECUTED`; `processedCount == 0` → `FAILED`; `0 < processedCount < activeCount` → `PARTIALLY_EXECUTED`; all processed → `EXECUTED`. It measures *processability*, not how many actually moved money.

**Q7. Can a sweep be `EXECUTED` while moving zero cash?**
Yes. If every active member's position is modifiable but already inside its band (or direction doesn't permit the needed action), each returns `0`. `processedCount == activeCount` → `EXECUTED`, with `totalSweepAmount = 0` and `membersSwept = 0`.

**Q8. Why is `triggeredByUser` nullable?**
A scheduled EOD sweep has no authenticated user. `resolveCurrentUser()` returns `null` when `SecurityUtil.getCurrentUserId()` is null, so the field stores null, cleanly attributing system-initiated runs. Manual sweeps populate it.

**Q9. Explain the header position get-or-create logic.**
`getOrCreatePosition` looks up today's header position; if absent it creates and saves one with zero balances and `PROVISIONAL` status (entity/currency copied from the account). This guarantees a target for credits/debits even on the pool's first sweep of the day.

**Q10. What is the difference between a sweep and a top-up?**
A *sweep* moves surplus *from member to header* when `balance > target` (`amount = balance − target`). A *top-up* moves funds *from header to member* when `balance < minimum` (`amount = target − balance`, restoring to target). Direction is gated by `sweepDirection`; both can apply under `BOTH`, but only one fires per member per run (sweep checked first).

**Q11. Why does top-up restore to `target` rather than `minimum`?**
The trigger is "fell below minimum", but the *goal* is the working target. Topping up only to the minimum would leave the account on the edge, likely re-triggering. `target − balance` restores the intended operating buffer in one move. This is also why `minimum ≤ target` is mandatory.

**Q12. Why `DECIMAL(19,4)` and HALF_UP everywhere?**
Money requires exact base-10 arithmetic; `double` would introduce binary rounding error. `BigDecimal` at scale 4 (`AppConstants.MONETARY_SCALE`) via `MoneyUtil.scaled` gives a uniform 4-dp representation, and HALF_UP is the conventional banker-friendly commercial rounding, applied consistently to amounts and recomputed closings.

**Q13. What is the transaction boundary of a sweep?**
The entire `executeSweep` is one `@Transactional` unit: all member/header position updates and the `SweepExecution` insert commit or roll back together — there is no partially-persisted cash state. The *scheduler* method is not transactional, so each pool's sweep is its own committed transaction and one pool's failure won't undo others.

**Q14. How does the system prevent the same account joining a pool twice?**
Two layers: the DB unique constraint `uk_pool_member (pool_id, member_account_id)`, and the service-level `existsByPool_PoolIdAndMemberAccount_AccountId` check in `addMember` that throws a friendly `DuplicateResourceException` before hitting the constraint.

**Q15. Why is membership removal a soft delete (`INACTIVE`) instead of a hard delete?**
Historical `SweepExecution` records and audit trails reference the pool's membership configuration. Keeping the row (status `INACTIVE`) preserves explainability of past sweeps, while `findByPool_PoolIdAndStatus(..., ACTIVE)` ensures the deactivated member never participates in future sweeps. It can also be reactivated via `updateMember`.

**Q16. Why must pool currency equal the header currency, and member currency equal pool currency?**
Sweeps move raw amounts between positions with no FX conversion. If currencies differed, a "movement" of an amount would be meaningless and break conservation in economic terms. `createPool` and `addMember` enforce single-currency consistency (`equalsIgnoreCase`).

**Q17. Can a suspended pool still be swept manually or by the scheduler?**
No. `executeSweep` rejects any pool whose status is not `ACTIVE` (`"Cannot sweep a suspended pool"`), and the scheduler filters on `status == ACTIVE`. Suspension is the kill-switch for both paths.

**Q18. Does `membersSwept` equal the number of active members?**
Not necessarily. `membersSwept` counts only members where a *non-zero* amount actually moved. Members within band (zero move) are processed but not counted. `processedCount` (which drives status) counts all members that were modifiable.

---

## 15. Pitfalls & Design Decisions

- **`updateMember` audits as `MEMBER_ADDED`.** The update path calls `recordAudit(AuditAction.MEMBER_ADDED, ...)` rather than a distinct "member updated" action. There is no `MEMBER_UPDATED` constant, so member edits and member additions are indistinguishable in the audit log — a known fidelity gap.
- **Status driven by processability, not movement.** A run where every position is locked/missing is `FAILED` even though "nothing needed doing"; conversely a run that moves no cash but had all positions modifiable is `EXECUTED`. Operators must read `totalSweepAmount`/`membersSwept` to know whether cash actually moved.
- **Header position auto-created at zero opening.** If the header's true opening balance for the day hasn't been posted yet, the get-or-create starts it at `0`; a top-up could then drive the header's recorded position negative on paper. The model assumes positions are posted before sweeps run (the scheduler at 18:30 follows the 18:00 maturity job, but header opening provisioning is out of scope here).
- **Scheduler method intentionally non-transactional.** Unlike the other three jobs in `TreasuryScheduler`, `runEndOfDaySweeps` omits `@Transactional` so each pool commits independently. This is deliberate isolation, but means a crash mid-batch leaves earlier pools swept and later ones untouched — the next run is not idempotent-aware (a second EOD run the same day would sweep again against the now-adjusted positions).
- **`PoolType` does not branch the algorithm.** Zero- vs target-balancing is expressed purely through membership `target`/`minimum`; only `NOTIONAL` changes control flow. A pool typed `ZERO_BALANCING` but configured with non-zero targets will behave as target-balancing — type and parameters can drift out of sync.
- **Sweep checked before top-up; never both in one run.** Under `BOTH`, only one branch fires per member per execution because the sweep `if` returns early. A member far below minimum is topped up; a member above target is swept; a member inside the band is untouched — consistent and intentional.
- **Currency/header immutability** is enforced only by omission from `UpdatePoolRequest`; there is no explicit guard, so the design relies on the DTO surface to keep them fixed.
