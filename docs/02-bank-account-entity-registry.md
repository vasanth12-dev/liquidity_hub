# Module 2.2 — Bank Account & Entity Registry

*LiquidityHub — Spring Boot 3.3 / Java 21 treasury backend. Academic study documentation.*

This module is the **master data foundation** of the treasury platform. It models the corporate
group structure (legal entities and their parent/child holding relationships), the **multi-bank
account master** held by those entities, and the **authorised-signatory mandates** that govern who
may operate each account. Every downstream module (cash positions, notional/physical pooling,
inter-company loans, payments) references the entities and accounts registered here, so the
correctness, immutability guarantees, and lifecycle controls in this module underpin the whole system.

All statements below are grounded directly in the source files listed in section 13.

---

## 1. Purpose & Business Context

A corporate treasury does not manage a single company — it manages a **group**: a holding company
with subsidiaries, regional sub-holdings, and operating companies, each a separate legal entity with
its own registration, country of incorporation, and functional currency. This module captures that
structure and the banking relationships hanging off it.

Four business capabilities are delivered:

1. **Group structure (legal entity hierarchy).** `CorporateEntity` is self-referencing: every entity
   may have a `parentEntity` and a list of `children`. This builds the holding/subsidiary tree the
   group reports and pools against. (`CorporateEntity.java` lines 55–61.)

2. **Multi-bank account master.** `BankAccount` records every account an entity holds at any bank —
   bank name, branch, account number, IBAN, currency, type and free-text purpose. One entity owns
   many accounts across many banks; the pairing of **account number + currency** is globally unique
   (`@UniqueConstraint uk_account_number`, `BankAccount.java` lines 33–36).

3. **Signatory mandates.** `AccountSignatory` links a `User` to a `BankAccount` with an
   `AuthorisationLevel` and an `effectiveDate`. This is the bank-mandate concept: who is authorised
   to sign/operate the account and under what signing rule.

4. **Account purpose classification.** Each account carries an `AccountType`
   (CURRENT / OVERDRAFT / POOL_HEADER / POOL_MEMBER / ESCROW) plus a `purpose` description. The type
   is the machine-readable classification consumed downstream (notably by the pooling engine); the
   `purpose` is human-readable annotation.

---

## 2. Domain Theory

### 2.1 Legal entity hierarchy (parent/child)
Group treasury reporting and cash pooling both depend on knowing the ownership tree. The module
models this with a single self-referencing table rather than separate "holding" and "subsidiary"
tables, because the relationship is recursive and homogeneous — a subsidiary can itself be the parent
of further entities. `parentEntity` (`@ManyToOne`) points upward; `children` (`@OneToMany mappedBy`)
is the inverse view downward. The root holding company simply has a `null` parent.

### 2.2 Account types and why they matter downstream
`AccountType` (`AccountType.java`) is not cosmetic — it classifies an account's treasury function:

| Type | Meaning / downstream relevance |
|------|--------------------------------|
| `CURRENT` | Ordinary operating account. |
| `OVERDRAFT` | Account with a credit line; relevant to net-position and funding logic. |
| `POOL_HEADER` | The **master/header account** of a cash pool — the account into/out of which member balances are swept or notionally aggregated. The pooling module designates a header. |
| `POOL_MEMBER` | A **participant account** in a cash pool, whose balance is swept to or offset against the header. |
| `ESCROW` | Ring-fenced account; balances are restricted and typically excluded from free-cash and pooling calculations. |

The header/member distinction is what lets the pooling engine identify the cash-concentration
topology. Because the type drives downstream behaviour, it is one of the few mutable account
attributes (it can be changed via `UpdateAccountRequest`), but account number / currency / owning
entity are immutable.

### 2.3 Account lifecycle
`AccountStatus` (`AccountStatus.java`) has three states: `ACTIVE → FROZEN → CLOSED`.
- New accounts open as `ACTIVE`.
- **Freeze** is permitted **only from ACTIVE** (suspends operations while keeping the account).
- **Close** is permitted from any state **except CLOSED** (terminal).
- A `CLOSED` account cannot be updated and cannot accept new signatories.

These are enforced as explicit guarded transitions in `AccountServiceImpl` (section 9.2).

### 2.4 Entity lifecycle
`EntityStatus` (`EntityStatus.java`): `ACTIVE`, `DORMANT`, `LIQUIDATING`. Unlike accounts, entity
status is a **free-form set** (no transition guard) — any status may be set via the dedicated status
endpoint, reflecting that legal-entity state changes (going dormant, entering liquidation) are
administrative decisions rather than strict state machines.

### 2.5 Authorised signatories
`AuthorisationLevel` (`AuthorisationLevel.java`) captures the bank signing rule:
- `SINGLE` — the signatory may authorise alone.
- `JOINT_A` / `JOINT_B` — the signatory belongs to a joint-signing class; a valid instruction
  typically requires one signatory from class A together with one from class B (the classic
  "two-to-sign" mandate). The two classes let the system distinguish the *roles* in a joint mandate.

A mandate has its own lifecycle (`SignatoryStatus`: `ACTIVE`, `REVOKED`) and an `effectiveDate`
recording when the authority takes effect.

---

## 3. Request Flow

All write paths follow the same layered pipeline:

```
HTTP Request
  → Controller (@RestController, @PreAuthorize role check, @Valid bean validation)
  → Service interface (EntityService / AccountService)
  → Service impl (@Transactional, business-rule guards, EntityAccessGuard scoping)
      → Repository (Spring Data JPA derived queries)
      → Mapper (entity → response DTO, null-safe, resolves related names)
      → AuditService.logSuccess(...) (audit trail)
  → ApiResponse<T> envelope returned
```

Example — create account:
1. `POST /api/v1/accounts` hits `AccountController.createAccount`; `@PreAuthorize("hasRole('TREASURY_ADMIN')")`
   and `@Valid` run first.
2. `AccountServiceImpl.createAccount` checks `existsByAccountNumberAndCurrency` (duplicate guard),
   loads the owning `CorporateEntity` (404 if missing), builds the account with status `ACTIVE`,
   saves, records `ACCOUNT_CREATED` audit, and returns the mapped DTO.
3. The controller wraps it in `ApiResponse.success(...)` with HTTP 201.

Reads on accounts additionally pass through `EntityAccessGuard` for entity scoping (section 9.3).

---

## 4. Data Model

All three entities extend `BaseEntity` (`BaseEntity.java`), a `@MappedSuperclass` providing
`createdAt` (non-null, non-updatable) and `updatedAt` (non-null), populated automatically by JPA
`@PrePersist` / `@PreUpdate` callbacks.

### 4.1 CorporateEntity  (`@Table(name = "corporate_entities")`)

| Field | Java type | Column | Constraints / annotations |
|-------|-----------|--------|---------------------------|
| `entityId` | `Long` | `entity_id` | `@Id`, `@GeneratedValue(IDENTITY)` |
| `entityName` | `String` | `entity_name` | `nullable=false`, `length=200` |
| `registrationNumber` | `String` | `registration_number` | `length=100` (nullable) |
| `country` | `String` | `country` | `nullable=false`, `length=5` |
| `currency` | `String` | `currency` | `nullable=false`, `length=5` |
| `parentEntity` | `CorporateEntity` | `parent_entity_id` (FK) | `@ManyToOne(fetch=LAZY)`, `@JoinColumn` (nullable — root has none) |
| `children` | `List<CorporateEntity>` | — | `@OneToMany(mappedBy="parentEntity", fetch=LAZY)`, `@Builder.Default = new ArrayList<>()` |
| `treasuryRegionId` | `String` | `treasury_region_id` | `length=50` (nullable) |
| `status` | `EntityStatus` | `status` | `@Enumerated(STRING)`, `nullable=false`, `length=20` |

The self-reference (`parentEntity` ManyToOne + `children` OneToMany inverse) is the heart of the
hierarchy. Both sides are `LAZY` to avoid loading the whole tree on every fetch.

### 4.2 BankAccount  (`@Table(name = "bank_accounts")`)
Table-level constraint: `@UniqueConstraint(name="uk_account_number", columnNames={"account_number","currency"})`.

| Field | Java type | Column | Constraints / annotations |
|-------|-----------|--------|---------------------------|
| `accountId` | `Long` | `account_id` | `@Id`, `@GeneratedValue(IDENTITY)` |
| `entity` | `CorporateEntity` | `entity_id` (FK) | `@ManyToOne(fetch=LAZY, optional=false)`, `@JoinColumn(nullable=false)` |
| `bankName` | `String` | `bank_name` | `nullable=false`, `length=200` |
| `branchName` | `String` | `branch_name` | `length=200` (nullable) |
| `accountNumber` | `String` | `account_number` | `nullable=false`, `length=50`; part of unique key |
| `iban` | `String` | `iban` | `length=34` (nullable) |
| `currency` | `String` | `currency` | `nullable=false`, `length=5`; part of unique key |
| `accountType` | `AccountType` | `account_type` | `@Enumerated(STRING)`, `nullable=false`, `length=30` |
| `purpose` | `String` | `purpose` | `length=500` (nullable) |
| `status` | `AccountStatus` | `status` | `@Enumerated(STRING)`, `nullable=false`, `length=20` |

### 4.3 AccountSignatory  (`@Table(name = "account_signatories")`)

| Field | Java type | Column | Constraints / annotations |
|-------|-----------|--------|---------------------------|
| `signatoryId` | `Long` | `signatory_id` | `@Id`, `@GeneratedValue(IDENTITY)` |
| `account` | `BankAccount` | `account_id` (FK) | `@ManyToOne(fetch=LAZY, optional=false)`, `@JoinColumn(nullable=false)` |
| `user` | `User` | `user_id` (FK) | `@ManyToOne(fetch=LAZY, optional=false)`, `@JoinColumn(nullable=false)` |
| `authorisationLevel` | `AuthorisationLevel` | `authorisation_level` | `@Enumerated(STRING)`, `nullable=false`, `length=20` |
| `effectiveDate` | `LocalDate` | `effective_date` | `nullable=false` |
| `status` | `SignatoryStatus` | `status` | `@Enumerated(STRING)`, `nullable=false`, `length=20` |

All three classes use Lombok `@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor`.

---

## 5. Enumerations

| Enum | Values | Persistence | Role |
|------|--------|-------------|------|
| `EntityStatus` | `ACTIVE`, `DORMANT`, `LIQUIDATING` | `@Enumerated(STRING)`, col len 20 | Legal-entity lifecycle (no transition guard). |
| `AccountType` | `CURRENT`, `OVERDRAFT`, `POOL_HEADER`, `POOL_MEMBER`, `ESCROW` | `@Enumerated(STRING)`, col len 30 | Treasury-function classification; drives pooling. |
| `AccountStatus` | `ACTIVE`, `FROZEN`, `CLOSED` | `@Enumerated(STRING)`, col len 20 | Account lifecycle with guarded transitions. |
| `AuthorisationLevel` | `SINGLE`, `JOINT_A`, `JOINT_B` | `@Enumerated(STRING)`, col len 20 | Signatory signing rule. |
| `SignatoryStatus` | `ACTIVE`, `REVOKED` | `@Enumerated(STRING)`, col len 20 | Mandate lifecycle (soft-revoke). |

All enums are stored as `STRING` (not ordinal), so reordering or inserting values does not corrupt
existing rows — a deliberate durability choice for a financial system.

---

## 6. Repository Layer

All three are `@Repository` interfaces extending `JpaRepository<T, Long>`, inheriting
`findById`, `findAll`, `findAll(Pageable)`, `save`, etc.

### `CorporateEntityRepository`
| Method | Derived query |
|--------|---------------|
| `findByParentEntity_EntityId(Long parentEntityId)` → `List<CorporateEntity>` | Traverses the `parentEntity` association to its `entityId`: `WHERE parent_entity.entity_id = ?`. Returns the direct children of an entity. |
| `existsByEntityNameIgnoreCase(String entityName)` → `boolean` | `SELECT count > 0 ... WHERE lower(entity_name) = lower(?)`. Case-insensitive duplicate-name probe used at creation. |

### `BankAccountRepository`
| Method | Derived query |
|--------|---------------|
| `existsByAccountNumberAndCurrency(String accountNumber, String currency)` → `boolean` | `... WHERE account_number = ? AND currency = ?` → exists. Enforces the unique pairing *before* hitting the DB constraint, yielding a clean `DuplicateResourceException`. |
| `findByEntity_EntityId(Long entityId, Pageable pageable)` → `Page<BankAccount>` | Traverses the `entity` association: `WHERE entity.entity_id = ?`, paginated. Used to entity-scope the account list. |

### `AccountSignatoryRepository`
| Method | Derived query |
|--------|---------------|
| `findByAccount_AccountId(Long accountId)` → `List<AccountSignatory>` | Traverses the `account` association: `WHERE account.account_id = ?`. Lists all signatory mandates (active and revoked) for an account. |

The underscore (`_`) in the property path is Spring Data's explicit nested-property traversal
syntax (`parentEntity.entityId`, `entity.entityId`, `account.accountId`).

---

## 7. DTOs

### Requests
`CreateEntityRequest`
- `entityName` — `@NotBlank`, `@Size(max=200)`.
- `registrationNumber` — `@Size(max=100)` (optional).
- `country` — `@NotBlank`, `@Size(min=2, max=5)` → a 2-to-5 char ISO country code.
- `currency` — `@NotBlank`, `@Size(min=3, max=5)` → a 3-to-5 char ISO currency code.
- `parentEntityId` — `Long`, optional (null = root entity).
- `treasuryRegionId` — `@Size(max=50)` (optional).

`UpdateEntityRequest` — identical field set / validation to `CreateEntityRequest`. **Note:** status is
deliberately *not* present (its Javadoc states status changes go through the dedicated status endpoint).

`UpdateEntityStatusRequest`
- `status` — `EntityStatus`, `@NotNull`.

`CreateAccountRequest`
- `entityId` — `@NotNull` (owning entity).
- `bankName` — `@NotBlank`, `@Size(max=200)`.
- `branchName` — `@Size(max=200)` (optional).
- `accountNumber` — `@NotBlank`, `@Size(max=50)`.
- `iban` — `@Size(max=34)` (optional; 34 = max IBAN length).
- `currency` — `@NotBlank`, `@Size(min=3, max=5)`.
- `accountType` — `AccountType`, `@NotNull`.
- `purpose` — `@Size(max=500)` (optional).

`UpdateAccountRequest` — `bankName`, `branchName`, `iban`, `accountType` (`@NotNull`), `purpose`.
Its Javadoc explicitly states **account number, currency, and owning entity are immutable** and are
absent from this DTO.

`CreateSignatoryRequest`
- `userId` — `@NotNull`.
- `authorisationLevel` — `AuthorisationLevel`, `@NotNull`.
- `effectiveDate` — `LocalDate`, `@NotNull`.

**Country/currency size rules:** country `min=2, max=5`; currency `min=3, max=5`. The bounds permit
standard ISO codes (ISO 3166-1 alpha-2 countries, ISO 4217 alpha-3 currencies) while leaving slack
for extended/internal codes, and the matching entity columns are `length=5`.

### Responses
`EntityResponse` — `entityId, entityName, registrationNumber, country, currency, parentEntityId,
parentEntityName, treasuryRegionId, status, createdAt, updatedAt`. Note it exposes both the parent's
id **and** its resolved name.

`AccountResponse` — `accountId, entityId, entityName, bankName, branchName, accountNumber, iban,
currency, accountType, purpose, status, createdAt, updatedAt`. Surfaces the owning entity's id and name.

`SignatoryResponse` — `signatoryId, accountId, userId, userName, authorisationLevel, effectiveDate,
status, createdAt, updatedAt`. Surfaces the signatory user's id and name.

All response DTOs are Lombok `@Builder` projections (read-only; no setters used by mappers).

---

## 8. Mappers

Three `@Component` manual mappers convert entity → response DTO. They are deliberately hand-written
(not MapStruct) and share two properties:

1. **Null-safe.** Each `toResponse(...)` returns `null` if the argument is null
   (`EntityMapper` line 14, `AccountMapper` line 15, `SignatoryMapper` line 15).

2. **Related-name resolution with null guards.** Rather than serialise the whole related entity,
   the mapper extracts only id + display name from associations, each behind a null check:
   - `EntityMapper`: `parentEntityId` / `parentEntityName` from `entity.getParentEntity()`
     (`parent != null ? ... : null`).
   - `AccountMapper`: `entityId` / `entityName` from `account.getEntity()`.
   - `SignatoryMapper`: `accountId` from `signatory.getAccount()`; `userId` / `userName` from
     `signatory.getUser()`.

Because these getters are invoked **inside the `@Transactional(readOnly = true)` service method**, the
JPA session is still open, so the lazy associations load on demand without throwing
`LazyInitializationException` (see section 14, Q5).

---

## 9. Service Logic In Depth

### 9.1 EntityServiceImpl
Dependencies: `CorporateEntityRepository`, `EntityMapper`, `AuditService`. Audit `entityType = "ENTITY"`.

- **`createEntity`** (`@Transactional`): first calls `existsByEntityNameIgnoreCase` — on a hit it logs
  a warning and throws `DuplicateResourceException("CorporateEntity","name",...)` (duplicate-name
  guard). Then `resolveParent(parentEntityId)` loads the parent (or `null` if no id; 404 if the id is
  given but not found). Builds the entity with `status = ACTIVE`, saves, audits `ENTITY_CREATED`.
- **`updateEntity`** (`@Transactional`): loads the target (`findEntityOrThrow` → 404). Resolves the
  requested parent, then the **self-parent guard**: if the resolved parent's id equals the entity's own
  id it throws `BusinessRuleViolationException("An entity cannot be its own parent")`. Otherwise
  copies all mutable fields (name, registration, country, currency, parent, treasuryRegion), saves,
  audits `ENTITY_UPDATED`. (Status is *not* touched here.)
- **`updateStatus`** (`@Transactional`): loads, sets the new `EntityStatus` (no transition guard —
  any value accepted), saves, audits `ENTITY_STATUS_CHANGED`.
- **`getChildren`** (`@Transactional(readOnly=true)`): validates the parent exists, then returns
  `findByParentEntity_EntityId(...)` mapped to DTOs.
- Reads (`getAllEntities`, `getEntityById`) are `readOnly` and **not** entity-scoped.

### 9.2 AccountServiceImpl — account lifecycle as guarded transitions
Dependencies: `BankAccountRepository`, `AccountSignatoryRepository`, `CorporateEntityRepository`,
`UserRepository`, `AccountMapper`, `SignatoryMapper`, `AuditService`. Audit types `"ACCOUNT"` and `"SIGNATORY"`.

- **`createAccount`** (`@Transactional`): duplicate guard via `existsByAccountNumberAndCurrency` →
  `DuplicateResourceException("BankAccount","accountNumber/currency", "<num>/<ccy>")`. Loads the owning
  entity (404 if missing). Builds with `status = ACTIVE`, saves, audits `ACCOUNT_CREATED`.
- **`updateAccount`** (`@Transactional`): loads (404). **Blocked on CLOSED** — if status is `CLOSED`
  throws `BusinessRuleViolationException("A closed account cannot be updated")`. Otherwise updates
  bankName, branchName, iban, accountType, purpose (note: number/currency/entity untouched), saves,
  audits `ACCOUNT_UPDATED`.
- **`freezeAccount`** (`@Transactional`): loads (404). Transition guard — if status is **not**
  `ACTIVE`, throws `InvalidStatusTransitionException("Account", <current>, "FROZEN")`. So freeze is
  only legal from ACTIVE. Sets `FROZEN`, saves, audits `ACCOUNT_FROZEN`.
- **`closeAccount`** (`@Transactional`): loads (404). Transition guard — if status is already
  `CLOSED`, throws `InvalidStatusTransitionException("Account","CLOSED","CLOSED")`. Otherwise (from
  ACTIVE or FROZEN) sets `CLOSED`, saves, audits `ACCOUNT_CLOSED`. **Soft state — no physical delete.**
- **`addSignatory`** (`@Transactional`): loads account (404). **Blocked on closed account** — if
  status is `CLOSED` throws `BusinessRuleViolationException("Cannot add a signatory to a closed
  account")`. Loads the user (404). Builds mandate with `status = ACTIVE`, saves, audits
  `SIGNATORY_ADDED`.
- **`revokeSignatory`** (`@Transactional`): loads mandate (404). If already `REVOKED` →
  `BusinessRuleViolationException("Signatory mandate is already revoked")`. Otherwise sets `REVOKED`
  (soft-revoke; the row is kept), saves, audits `SIGNATORY_REVOKED`.
- **`getSignatories`** (`readOnly`): validates account exists, returns all mandates for the account
  (active and revoked) mapped to DTOs.

**No physical deletes anywhere in the module.** Accounts close, mandates revoke, entities change
status — all soft-state transitions that preserve the historical record.

### 9.3 Entity-scoping via EntityAccessGuard (account reads)
`EntityAccessGuard` (`security/EntityAccessGuard.java`) layers entity-level access control on top of
RBAC. Group-level roles — `TREASURY_ADMIN`, `TREASURY_MANAGER`, `FINANCE_CONTROLLER` — see all
entities; all other roles are confined to their own entity.

- `getAllAccounts`: `scopedEntityId()` returns `null` for group-level users (→ `findAll`) or the
  user's own `entityId` (→ `findByEntity_EntityId`). Entity-scoped users therefore only list their
  own accounts.
- `getAccountById`: after loading, calls `assertCanAccessEntity(account.getEntity().getEntityId())`,
  which throws `UnauthorizedOperationException` if an entity-scoped user requests an account belonging
  to a different entity.

(Entity reads in `EntityServiceImpl` are **not** scoped — the hierarchy is group-visible.)

---

## 10. Controller Endpoints

Base paths: `/api/v1/entities` (`EntityController`), `/api/v1/accounts` (`AccountController`).
All responses are wrapped in `ApiResponse<T>`.

### Entities
| Method | Path | Role | Request body | Response payload | Status |
|--------|------|------|--------------|------------------|--------|
| GET | `/api/v1/entities` | any authenticated | — (Pageable, default size 10) | `Page<EntityResponse>` | 200 |
| GET | `/api/v1/entities/{id}` | any authenticated | — | `EntityResponse` | 200 |
| GET | `/api/v1/entities/{id}/children` | any authenticated | — | `List<EntityResponse>` | 200 |
| POST | `/api/v1/entities` | `TREASURY_ADMIN` | `CreateEntityRequest` | `EntityResponse` | 201 |
| PUT | `/api/v1/entities/{id}` | `TREASURY_ADMIN` | `UpdateEntityRequest` | `EntityResponse` | 200 |
| PUT | `/api/v1/entities/{id}/status` | `TREASURY_ADMIN` | `UpdateEntityStatusRequest` | `EntityResponse` | 200 |

### Accounts & signatory sub-resources
| Method | Path | Role | Request body | Response payload | Status |
|--------|------|------|--------------|------------------|--------|
| GET | `/api/v1/accounts` | any authenticated (entity-scoped) | — (Pageable, default size 10) | `Page<AccountResponse>` | 200 |
| GET | `/api/v1/accounts/{id}` | any authenticated (entity-scoped) | — | `AccountResponse` | 200 |
| POST | `/api/v1/accounts` | `TREASURY_ADMIN` | `CreateAccountRequest` | `AccountResponse` | 201 |
| PUT | `/api/v1/accounts/{id}` | `TREASURY_ADMIN` | `UpdateAccountRequest` | `AccountResponse` | 200 |
| PUT | `/api/v1/accounts/{id}/freeze` | `TREASURY_ADMIN` | — | `Void` | 200 |
| PUT | `/api/v1/accounts/{id}/close` | `TREASURY_ADMIN` | — | `Void` | 200 |
| GET | `/api/v1/accounts/{id}/signatories` | any authenticated | — | `List<SignatoryResponse>` | 200 |
| POST | `/api/v1/accounts/{id}/signatories` | `TREASURY_ADMIN` | `CreateSignatoryRequest` | `SignatoryResponse` | 201 |
| PUT | `/api/v1/accounts/signatories/{id}/revoke` | `TREASURY_ADMIN` | — | `Void` | 200 |

> **Note on the spec's "DELETE member returns 204":** this module's controllers expose **no DELETE
> endpoint**. Signatory removal is a **soft revoke** via `PUT /api/v1/accounts/signatories/{id}/revoke`
> returning **200** (not 204). The DELETE-member/204 pattern belongs to the pooling module
> (member removal), not the Bank Account & Entity Registry. Documented here to match the actual code.

---

## 11. Security & RBAC

- **Writes are `TREASURY_ADMIN`-only.** Every mutating endpoint in both controllers carries
  `@PreAuthorize("hasRole('TREASURY_ADMIN')")` (entity create/update/status; account
  create/update/freeze/close; signatory add/revoke).
- **Reads are open to any authenticated role** — no `@PreAuthorize` on GET endpoints.
- **Entity-scoping (account reads only).** On top of RBAC, `EntityAccessGuard` confines
  non-group-level users to their own entity's accounts (section 9.3). Group-level roles
  (`TREASURY_ADMIN`, `TREASURY_MANAGER`, `FINANCE_CONTROLLER`) are unrestricted; violations raise
  `UnauthorizedOperationException`.
- Entity (hierarchy) reads are intentionally not entity-scoped — the group tree is broadly visible.

---

## 12. Cross-Cutting Concerns

- **Audit trail.** Every successful write calls `AuditService.logSuccess(userId, email, action,
  entityType, recordId, clientIp)` (user context from `SecurityUtil`). Actions emitted by this module
  (constants in `constants/AuditAction.java`):
  - Entities: `ENTITY_CREATED`, `ENTITY_UPDATED`, `ENTITY_STATUS_CHANGED`.
  - Accounts: `ACCOUNT_CREATED`, `ACCOUNT_UPDATED`, `ACCOUNT_FROZEN`, `ACCOUNT_CLOSED`.
  - Signatories: `SIGNATORY_ADDED`, `SIGNATORY_REVOKED`.
  Actions are **String constants, not an enum**, so new action types need no schema/enum migration.
- **Transactions.** Writes are `@Transactional`; reads `@Transactional(readOnly = true)`. The open
  session also enables lazy mapping (section 8).
- **Audit timestamps.** `BaseEntity` `@PrePersist`/`@PreUpdate` populate `createdAt`/`updatedAt`.
- **Logging.** SLF4J via `@Slf4j`; rejections log at WARN, successes at INFO with the acting user.
- **Uniform response envelope.** All endpoints return `ApiResponse<T>` (`success(...)` factory).
- **Exceptions** (resolved centrally elsewhere): `ResourceNotFoundException` (404),
  `DuplicateResourceException` (409), `BusinessRuleViolationException` (422-style),
  `InvalidStatusTransitionException` (illegal lifecycle move), `UnauthorizedOperationException` (403).

---

## 13. Complete File Inventory

Root: `src/main/java/com/liquidityhub/`

**Entities**
- `entity/CorporateEntity.java`
- `entity/BankAccount.java`
- `entity/AccountSignatory.java`
- `entity/BaseEntity.java` *(mapped superclass — audit timestamps; supporting)*

**Enums**
- `entity/enums/EntityStatus.java`
- `entity/enums/AccountType.java`
- `entity/enums/AccountStatus.java`
- `entity/enums/AuthorisationLevel.java`
- `entity/enums/SignatoryStatus.java`

**Repositories**
- `repository/CorporateEntityRepository.java`
- `repository/BankAccountRepository.java`
- `repository/AccountSignatoryRepository.java`

**Request DTOs**
- `dto/request/CreateEntityRequest.java`
- `dto/request/UpdateEntityRequest.java`
- `dto/request/UpdateEntityStatusRequest.java`
- `dto/request/CreateAccountRequest.java`
- `dto/request/UpdateAccountRequest.java`
- `dto/request/CreateSignatoryRequest.java`

**Response DTOs**
- `dto/response/EntityResponse.java`
- `dto/response/AccountResponse.java`
- `dto/response/SignatoryResponse.java`

**Mappers**
- `mapper/EntityMapper.java`
- `mapper/AccountMapper.java`
- `mapper/SignatoryMapper.java`

**Services**
- `service/EntityService.java`
- `service/AccountService.java`
- `service/impl/EntityServiceImpl.java`
- `service/impl/AccountServiceImpl.java`

**Controllers**
- `controller/EntityController.java`
- `controller/AccountController.java`

**Cross-cutting (referenced)**
- `security/EntityAccessGuard.java`
- `constants/AuditAction.java`

---

## 14. Evaluator Q&A

**Q1. Why is `CorporateEntity` self-referencing rather than two tables?**
A holding/subsidiary structure is recursive and homogeneous — a subsidiary can itself parent further
entities to arbitrary depth. A single self-referencing table (`parentEntity` `@ManyToOne` +
`children` `@OneToMany mappedBy`) models the whole adjacency tree with one schema; the root simply has
`parent_entity_id = null`. Two tables would duplicate columns and cap the depth.

**Q2. Why the unique constraint on `(account_number, currency)` rather than `account_number` alone?**
The same physical account number can legitimately exist for different currency sub-accounts (multi-CCY
accounts), and account numbers are not globally unique across banks. Uniqueness on the *pair* prevents
true duplicates while permitting per-currency entries. It is declared at table level
(`uk_account_number`) **and** pre-checked in code via `existsByAccountNumberAndCurrency`, giving a
friendly `DuplicateResourceException` before the DB constraint would fire.

**Q3. How do freeze and close enforce valid lifecycle transitions?**
`freezeAccount` throws `InvalidStatusTransitionException` unless the current status is exactly
`ACTIVE` — so you cannot freeze a FROZEN or CLOSED account. `closeAccount` throws the same exception
only when already `CLOSED` — so close is reachable from ACTIVE *or* FROZEN but CLOSED is terminal.
The guards live in the service before any state mutation, so an illegal move never persists.

**Q4. Why soft-state (freeze/close/revoke) instead of physical deletes?**
Finance requires an immutable historical record for audit, regulatory reconciliation, and
traceability of every account and mandate that ever existed. Deleting an account or signatory would
destroy the chain backing past positions, payments, and pooling. The module therefore only transitions
status (`CLOSED`, `REVOKED`) and keeps every row; no repository or service issues a delete.

**Q5. How do lazy fetching + the mappers avoid `LazyInitializationException`?**
All associations (`parentEntity`, `entity`, `account`, `user`, `children`) are `FetchType.LAZY`, so
they are not loaded eagerly. The mappers touch those associations (e.g. `entity.getParentEntity()
.getEntityName()`) only while invoked **inside** a service method annotated `@Transactional` (reads use
`readOnly = true`). The persistence context/session is still open at that point, so the proxy resolves
on access. If mapping happened after the transaction closed, the lazy proxy would throw
`LazyInitializationException`. Each access is also null-guarded so optional relations (a root entity's
parent) map cleanly to `null`.

**Q6. Why `@ManyToOne(optional = false)` on `BankAccount.entity` and both `AccountSignatory` FKs?**
These are mandatory relationships: an account *must* belong to an entity, and a mandate *must* link an
account and a user. `optional = false` (plus `@JoinColumn(nullable = false)`) tells JPA the FK is
non-null, lets Hibernate optimise (it knows the association always exists), and pushes the integrity
rule down to the schema. `CorporateEntity.parentEntity` deliberately omits `optional=false` because the
root entity has no parent.

**Q7. Why does account type matter for pooling?**
The pooling engine needs to know each account's role in a cash-concentration structure.
`POOL_HEADER` marks the master account that aggregates/receives swept balances; `POOL_MEMBER` marks a
participant whose balance is offset against or swept to the header; `ESCROW` flags ring-fenced cash
that must be excluded from free-cash and pooling math. Without this machine-readable classification the
downstream pooling module could not identify the topology or exclude restricted accounts.

**Q8. How does duplicate detection work for entities vs accounts?**
Entities: `existsByEntityNameIgnoreCase(name)` — a **case-insensitive** name probe, so "Acme Ltd" and
"acme ltd" collide; a hit throws `DuplicateResourceException("CorporateEntity","name",...)`.
Accounts: `existsByAccountNumberAndCurrency(number, ccy)` — an exact pair probe matching the unique
constraint; a hit throws `DuplicateResourceException("BankAccount","accountNumber/currency",...)`.
Both run before save so the conflict surfaces as a clean 409-style error rather than a raw SQL violation.

**Q9. What stops an entity from becoming its own parent, and why does it matter?**
`updateEntity` checks `parent.getEntityId().equals(entityId)` after resolving the requested parent and
throws `BusinessRuleViolationException("An entity cannot be its own parent")`. A self-parenting node
would create a trivial cycle in the hierarchy, breaking tree traversal (children listing, group
roll-ups, pooling). Note the guard catches *direct* self-parenting only; it does not detect deeper
multi-hop cycles (see Pitfalls).

**Q10. Why is entity status changed via a separate endpoint/DTO instead of in `updateEntity`?**
Status is a lifecycle concern with distinct semantics and auditing (`ENTITY_STATUS_CHANGED` vs
`ENTITY_UPDATED`). Separating it (`UpdateEntityStatusRequest` + `PUT /{id}/status`) keeps attribute
edits and lifecycle transitions independently authorisable and auditable, and prevents an attribute
update from silently flipping status. `UpdateEntityRequest` deliberately omits the status field.

**Q11. Why are reads open while writes are TREASURY_ADMIN-only, and how is entity-scoping layered on?**
Master data must be broadly visible so other roles can build positions, payments, and reports, but
mutating the registry is sensitive, so writes are confined to `TREASURY_ADMIN` via `@PreAuthorize`.
On account *reads*, `EntityAccessGuard` adds a second dimension: non-group-level users are limited to
their own entity's accounts (`scopedEntityId` for the list, `assertCanAccessEntity` for get-by-id),
while `TREASURY_ADMIN`/`TREASURY_MANAGER`/`FINANCE_CONTROLLER` see everything.

**Q12. Why store enums as STRING and size the columns generously?**
`@Enumerated(EnumType.STRING)` persists the literal name, so reordering or inserting enum values never
remaps existing rows (an ordinal scheme would silently corrupt data) and the DB is self-describing.
Columns are sized for the longest current value plus headroom (e.g. `account_type length=30` covers
`POOL_HEADER`/`POOL_MEMBER`), avoiding truncation if new values are added.

**Q13. What exactly is immutable on a bank account after creation, and how is it enforced?**
Account number, currency, and owning entity are immutable. `UpdateAccountRequest` simply does not
expose them (its Javadoc says so), and `updateAccount` only copies bankName, branchName, iban,
accountType, purpose — never the number/currency/entity. Currency/number immutability also protects the
unique `(account_number, currency)` constraint and the downstream references that rely on the account's
identity.

**Q14. Why can you add a signatory to a FROZEN account but not a CLOSED one, and what about updates?**
`addSignatory` blocks only when status is `CLOSED` ("Cannot add a signatory to a closed account"); a
FROZEN account is suspended but still exists, so mandate administration remains valid. Similarly
`updateAccount` blocks only on `CLOSED` ("A closed account cannot be updated"). CLOSED is terminal —
no edits, no new mandates — whereas FROZEN is a reversible operational suspension.

**Q15. Why pre-check duplicates/existence in code when the database already enforces constraints/FKs?**
DB constraints throw low-level vendor exceptions (constraint-violation / FK errors) that are opaque to
API consumers and hard to map to clean HTTP semantics. Pre-checking with derived queries
(`existsBy...`, `findById(...).orElseThrow`) lets the service raise typed, message-rich exceptions
(`DuplicateResourceException`, `ResourceNotFoundException`) that the global handler maps to 409/404 —
better DX while the DB constraint remains the ultimate safety net.

**Q16. What is the difference between `purpose` and `accountType`?**
`accountType` is the constrained, machine-readable classification (the enum) consumed by downstream
logic such as pooling; `purpose` is an optional free-text annotation (≤500 chars) for human context.
They serve different audiences — one drives behaviour, the other documents intent.

---

## 15. Pitfalls & Design Decisions

**Design decisions**
- **Single self-referencing entity table** for the whole group hierarchy — simple, unbounded depth.
- **Unique `(account_number, currency)`** — supports multi-currency sub-accounts while blocking true
  duplicates; enforced both in DB and in code.
- **Soft-state everywhere** (`CLOSED`, `REVOKED`, status changes) — no physical deletes; preserves the
  financial audit trail.
- **Guarded lifecycle transitions** for accounts (`InvalidStatusTransitionException`) vs **free-form**
  entity status — reflecting that account states are a strict machine and legal-entity states are
  administrative.
- **Immutable account identity** (number/currency/entity) enforced by DTO shape, not just convention.
- **String-typed audit actions and STRING enums** — forward-compatible without migrations.
- **Manual, null-safe mappers** invoked inside open transactions — explicit control and no lazy-load
  surprises.
- **RBAC + entity-scoping in two layers** — coarse role gate plus fine entity confinement on account reads.

**Pitfalls / things to watch**
- **Self-parent guard is shallow.** `updateEntity` blocks only *direct* self-parenting. A multi-hop
  cycle (A→B→A) is *not* detected; deep-cycle prevention would need an ancestor walk.
- **`createEntity` has no self/cycle parent check** — only `updateEntity` does. (Creation can't
  self-parent since the id doesn't exist yet, but it does not detect inherited cycles via the chosen
  parent.)
- **Entity reads are not entity-scoped** — any authenticated user can read the full hierarchy and any
  entity by id. Only *account* reads are scoped. Intentional, but worth noting for least-privilege.
- **Duplicate-name check is global and case-insensitive** but not scoped to parent — two subsidiaries
  in different sub-groups cannot share a name even if legally distinct.
- **No cross-field currency/country validation** — `@Size` bounds permit non-ISO strings (e.g. a
  4-char "currency"); the format is not validated against an actual ISO list.
- **Freeze→close is allowed, but there is no unfreeze/reopen path** — once FROZEN you can only close;
  there is no transition back to ACTIVE in this module.
- **Closing an account does not cascade to its signatories** — mandates on a closed account remain in
  whatever status they held (they are not auto-revoked).
- **The spec's "DELETE member / 204" does not exist in this module** — signatory removal is a
  `PUT .../revoke` returning 200; the DELETE/204 pattern lives in the pooling module.
