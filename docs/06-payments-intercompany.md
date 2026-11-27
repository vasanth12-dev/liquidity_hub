# Module 2.6 — Payment Factory & Intercompany Management

> Spring Boot 3.3 / Java 21 — LiquidityHub treasury backend
> Scope: the centralised payment instruction state machine, intercompany lending, and intercompany interest accrual/settlement.
> Every statement below is grounded in the source under `src/main/java/com/liquidityhub/`. No code was modified to produce this document.

---

## 1. Purpose & business context

A corporate treasury function in a multi-entity group needs two tightly-controlled capabilities that this module provides:

1. **A centralised payment factory.** Rather than each subsidiary issuing outbound payments through its own ad-hoc channel, all payment instructions are funnelled through one workflow (`PaymentInstruction`). Every instruction is created by one user (the *maker*), authorised or rejected by a second user (the *checker*), and finally executed by an operations user (the *executor*). This separation of duties is the core control over outbound cash movement. The act of execution is what actually consumes liquidity: it debits the paying account's `DailyPosition` for the value date.

2. **Intercompany lending & interest.** Group entities lend to one another (`IntercompanyLoan`): a *lender* entity advances funds to a distinct *borrower* entity. The system tracks the outstanding balance and total repaid over the loan's life, accrues interest monthly against the outstanding balance (`IntercompanyInterest`), and records cumulative settlement of that interest. Loans are subject to the same maker-checker control as payments, plus an entity-scoping rule (a non-group user must be on either side of the loan to see it).

Both areas share infrastructure: server-side reference generation (`ReferenceGenerator`), consistent money scaling (`MoneyUtil`), the maker-checker rule (`MakerCheckerValidator`), entity-scoped visibility (`EntityAccessGuard`), audit logging (`AuditService` / `AuditAction`), and user notifications (`NotificationPublisher`). A background scheduler (`TreasuryScheduler`) automates the monthly accrual and the daily flagging of overdue interest.

---

## 2. Domain theory

### 2.1 Payment maker-checker-executor workflow

Three distinct human roles touch a payment, recorded as three FKs on the entity (`makerUser`, `authorisedBy`, `executedBy`):

- **Maker** — creates the instruction. It starts `PENDING`.
- **Checker** — either **authorises** (`PENDING → AUTHORISED`) or **rejects** (`PENDING → REJECTED`, with a reason). The checker must not be the maker (`MakerCheckerValidator`).
- **Executor** — **executes** an authorised payment (`AUTHORISED → EXECUTED`), which is the step that actually debits the paying account's daily position.

A payment can also be **cancelled** from `PENDING` (by the maker) or from `AUTHORISED` (by a manager/admin). `EXECUTED`, `REJECTED` and `CANCELLED` are terminal.

### 2.2 Payment methods

`CreatePaymentRequest.paymentMethod` is a free-text string, but `PaymentServiceImpl` validates it against a fixed set, upper-casing the input first:

```
WIRE, ACH, SEPA, INTERNAL, BOOK_TRANSFER
```

Anything else raises `BusinessRuleViolationException`. The method is stored on the entity (`payment_method`, length 20) but does **not** change the execution mechanics — every method debits the daily position identically.

### 2.3 Intercompany loan: lender ≠ borrower, outstanding balance, repayment

An intercompany loan models a real advance of funds between two **distinct** group entities. Key invariants enforced in code:

- **Lender ≠ borrower** — `createLoan` rejects equal entity ids. A self-loan is economically meaningless.
- **Maturity after value date** — `maturityDate` must be strictly after `valueDate`.
- **Outstanding balance** starts equal to the principal (`loanAmount`) and is decremented by each repayment; `totalRepaid` is the complementary running total, starting at zero.
- **Repayment** is only allowed while the loan is `ACTIVE` or `PARTIALLY_REPAID`, and may never exceed the current outstanding balance. When outstanding reaches zero the loan flips to `REPAID`; otherwise to `PARTIALLY_REPAID`.

### 2.4 Monthly interest accrual & settlement; OVERDUE

Interest is accrued **per calendar month** (`accrualPeriod` in `YYYY-MM`), at most once per loan/period (DB unique constraint + a service-level guard). The accrual formula is a simple actual/365 day-count on the outstanding balance:

```
accrued = outstandingBalance × interestRate% × daysInMonth / (100 × 365)
```

Each accrual starts `ACCRUED` with `settledAmount = 0`. Settlement is **cumulative and partial**: each settlement adds to `settledAmount`, may not exceed the unsettled remainder, and only when the accrued amount is fully covered does the accrual flip to `SETTLED` (stamping `settlementDate`). The daily scheduler flags any `ACCRUED` accrual from a **past** period that remains unsettled as `OVERDUE`.

---

## 3. Request flow

A representative write request (e.g. `POST /api/v1/payments`):

```
HTTP request
  → Controller (PaymentController / LoanController)
      · @PreAuthorize role gate (RBAC)
      · @Valid bean-validation of the request DTO
  → Service interface (PaymentService / LoanService)
  → Service impl (PaymentServiceImpl / LoanServiceImpl), @Transactional
      · business-rule validation (method set, lender≠borrower, status guards, amount limits)
      · EntityAccessGuard entity-scope assertion
      · MakerCheckerValidator (on authorise/reject/approve)
      · server-side mutation (reference generation, balances, position debit)
      · repository.save(...)
      · AuditService.logSuccess(AuditAction.*)
      · NotificationPublisher.notifyUser(...)
  → Mapper (PaymentMapper / LoanMapper / InterestMapper) → response DTO
  → ApiResponse.success(...) wrapper → HTTP response
```

Reads (`getAllPayments`, `getAllLoans`) are `@Transactional(readOnly = true)` and apply entity scoping by switching repository methods based on `EntityAccessGuard.scopedEntityId()`.

---

## 4. Data model

### 4.1 `PaymentInstruction` (`payment_instructions`)

Extends `BaseEntity` (supplies `createdAt` / `updatedAt`, surfaced in `PaymentResponse`).

| Field | Column | Type / constraints | Notes |
|---|---|---|---|
| `instructionId` | `instruction_id` | `@Id`, `IDENTITY` | PK |
| `instructionReference` | `instruction_reference` | `nullable=false, unique=true, length=50` | server-generated `PAY-yyyyMMdd-NNNNNN` |
| `initiatingEntity` | `initiating_entity_id` | `@ManyToOne(LAZY, optional=false)`, FK not null | `CorporateEntity` that originated the request |
| `payingAccount` | `paying_account_id` | `@ManyToOne(LAZY, optional=false)`, FK not null | `BankAccount` debited on execution |
| `payingEntity` | `paying_entity_id` | `@ManyToOne(LAZY, optional=false)`, FK not null | the entity whose cash is used; basis of entity-scoping |
| `beneficiaryName` | `beneficiary_name` | `nullable=false, length=200` | |
| `beneficiaryAccountRef` | `beneficiary_account_ref` | `nullable=false, length=100` | |
| `amount` | `amount` | `nullable=false, precision=19, scale=4` | scaled via `MoneyUtil` on create |
| `currency` | `currency` | `nullable=false, length=5` | ISO code |
| `paymentDate` | `payment_date` | `nullable=false` | value date; selects the `DailyPosition` debited |
| `purpose` | `purpose` | `nullable=false, length=500` | |
| `paymentMethod` | `payment_method` | `nullable=false, length=20` | one of the 5 valid methods (stored upper-cased) |
| `makerUser` | `maker_user_id` | `@ManyToOne(LAZY, optional=false)`, FK not null | creator |
| `authorisedBy` | `authorised_by_id` | `@ManyToOne(LAZY)`, FK nullable | set on authorise **and** on reject |
| `executedBy` | `executed_by_id` | `@ManyToOne(LAZY)`, FK nullable | set on execute |
| `rejectionReason` | `rejection_reason` | `length=500`, nullable | set only on reject |
| `status` | `status` | `@Enumerated(STRING), nullable=false, length=20` | `PaymentStatus` |

### 4.2 `IntercompanyLoan` (`intercompany_loans`)

| Field | Column | Type / constraints | Notes |
|---|---|---|---|
| `loanId` | `loan_id` | `@Id`, `IDENTITY` | PK |
| `loanReference` | `loan_reference` | `nullable=false, unique=true, length=50` | server-generated `ICL-yyyyMMdd-NNNN` |
| `lenderEntity` | `lender_entity_id` | `@ManyToOne(LAZY, optional=false)` | distinct from borrower |
| `lenderAccount` | `lender_account_id` | `@ManyToOne(LAZY, optional=false)` | |
| `borrowerEntity` | `borrower_entity_id` | `@ManyToOne(LAZY, optional=false)` | |
| `borrowerAccount` | `borrower_account_id` | `@ManyToOne(LAZY, optional=false)` | |
| `loanAmount` | `loan_amount` | `nullable=false, precision=19, scale=4` | principal; scaled on create |
| `currency` | `currency` | `nullable=false, length=5` | |
| `interestRate` | `interest_rate` | `nullable=false, precision=7, scale=4` | percent p.a. (e.g. `5.0000` = 5%) |
| `valueDate` | `value_date` | `nullable=false` | |
| `maturityDate` | `maturity_date` | `nullable=false` | must be after value date |
| `outstandingBalance` | `outstanding_balance` | `nullable=false, precision=19, scale=4` | starts = principal |
| `totalRepaid` | `total_repaid` | `nullable=false, precision=19, scale=4` | starts = 0 |
| `makerUser` | `maker_user_id` | `@ManyToOne(LAZY, optional=false)` | creator |
| `checkerUser` | `checker_user_id` | `@ManyToOne(LAZY)`, nullable | set on approve |
| `status` | `status` | `@Enumerated(STRING), nullable=false, length=30` | `LoanStatus` |

### 4.3 `IntercompanyInterest` (`intercompany_interest`)

Table-level unique constraint `uk_loan_period` on `(loan_id, accrual_period)` — the structural guarantee of at most one accrual per loan per month.

| Field | Column | Type / constraints | Notes |
|---|---|---|---|
| `interestId` | `interest_id` | `@Id`, `IDENTITY` | PK |
| `loan` | `loan_id` | `@ManyToOne(LAZY, optional=false)` | owning loan |
| `accrualPeriod` | `accrual_period` | `nullable=false, length=20` | `YYYY-MM` |
| `accruedAmount` | `accrued_amount` | `nullable=false, precision=19, scale=4` | computed by the formula |
| `settledAmount` | `settled_amount` | `nullable=false, precision=19, scale=4` | cumulative; starts 0 |
| `settlementDate` | `settlement_date` | nullable | stamped only when fully settled |
| `status` | `status` | `@Enumerated(STRING), nullable=false, length=20` | `InterestStatus` |

---

## 5. Enumerations

### `PaymentStatus`
`PENDING`, `AUTHORISED`, `EXECUTED`, `REJECTED`, `CANCELLED`

### `LoanStatus`
`PENDING_APPROVAL`, `ACTIVE`, `PARTIALLY_REPAID`, `REPAID`, `DEFAULTED`, `CANCELLED`

> Note: `DEFAULTED` and `CANCELLED` are declared but **never written** by any code path in this module — there is no loan-cancel or loan-default operation. They are reserved for future use.

### `InterestStatus`
`ACCRUED`, `SETTLED`, `OVERDUE`

---

## 6. Repository layer

### `PaymentInstructionRepository extends JpaRepository<PaymentInstruction, Long>`

| Method | Purpose |
|---|---|
| `Page<PaymentInstruction> findByStatus(PaymentStatus, Pageable)` | backs the *pending-approval* queue (`getPendingApproval` queries `PENDING`). |
| `Page<PaymentInstruction> findByPayingEntity_EntityId(Long, Pageable)` | entity-scoped listing — used by `getAllPayments` when the caller is restricted to one entity. |
| `long countByStatus(PaymentStatus)` | aggregate count by status (e.g. dashboards/metrics). |
| `List<PaymentInstruction> findByPaymentDateBetween(LocalDate, LocalDate)` | date-range fetch (reporting / position reconciliation). |

### `IntercompanyLoanRepository extends JpaRepository<IntercompanyLoan, Long>`

| Method | Purpose |
|---|---|
| `List<IntercompanyLoan> findByStatusIn(Collection<LoanStatus>)` | the scheduler pulls `ACTIVE` + `PARTIALLY_REPAID` loans to accrue interest. |
| `Page<IntercompanyLoan> findByLenderEntity_EntityIdOrBorrowerEntity_EntityId(Long, Long, Pageable)` | entity-scoped listing returning loans where the user's entity is **either** lender or borrower; `getAllLoans` passes the scoped id as both args. |

### `IntercompanyInterestRepository extends JpaRepository<IntercompanyInterest, Long>`

| Method | Purpose |
|---|---|
| `Page<IntercompanyInterest> findByLoan_LoanId(Long, Pageable)` | paged interest schedule for a loan (`getInterest`). |
| `List<IntercompanyInterest> findByLoan_LoanId(Long)` | full schedule for `LoanDetailResponse` aggregation. |
| `boolean existsByLoan_LoanIdAndAccrualPeriod(Long, String)` | idempotency guard for accrual (service + scheduler). |
| `List<IntercompanyInterest> findByStatus(InterestStatus)` | scheduler pulls `ACCRUED` accruals to flag overdue. |

---

## 7. DTOs (validation)

**`CreatePaymentRequest`** — `initiatingEntityId`, `payingAccountId`, `payingEntityId` `@NotNull`; `beneficiaryName` `@NotBlank @Size(max=200)`; `beneficiaryAccountRef` `@NotBlank @Size(max=100)`; `amount` `@NotNull @Positive`; `currency` `@NotBlank @Size(min=3,max=5)`; `paymentDate` `@NotNull`; `purpose` `@NotBlank @Size(max=500)`; `paymentMethod` `@NotBlank @Size(max=20)` (set membership checked in the service, not here).

**`RejectPaymentRequest`** — `rejectionReason` `@NotBlank @Size(max=500)`.

**`CreateLoanRequest`** — `lenderEntityId`, `lenderAccountId`, `borrowerEntityId`, `borrowerAccountId` `@NotNull`; `loanAmount` `@NotNull @Positive`; `currency` `@NotBlank @Size(min=3,max=5)`; `interestRate` `@NotNull @Positive @DecimalMax("100.0")`; `valueDate`, `maturityDate` `@NotNull` (ordering checked in the service).

**`RepayLoanRequest`** — `amount` `@NotNull @Positive`.

**`AccrueInterestRequest`** — `accrualPeriod` `@NotBlank @Pattern("\\d{4}-\\d{2}")` (i.e. `YYYY-MM`).

**`SettleInterestRequest`** — `settlementAmount` `@NotNull @Positive`.

**Responses** — `PaymentResponse`, `LoanResponse`, `LoanDetailResponse` (adds `totalAccruedInterest`, `totalSettledInterest`, `interestAccruals` list), `InterestResponse`. All are flat, builder-based projections carrying ids + denormalised names and `createdAt`/`updatedAt`.

---

## 8. Mappers

All three mappers are hand-written `@Component`s (no MapStruct) and are null-safe.

- **`PaymentMapper.toResponse`** — flattens the three entity FKs and three user FKs into id+name pairs, guarding each association against null (the association may be lazy / unset, e.g. `authorisedBy` before authorisation).
- **`LoanMapper`** — `toResponse` mirrors the loan fields; `toDetailResponse(loan, accruals)` additionally **computes** `totalAccruedInterest` and `totalSettledInterest` by summing the supplied accrual list and maps each accrual via the injected `InterestMapper`.
- **`InterestMapper.toResponse`** — flat projection; resolves `loanId` null-safely from the owning loan.

---

## 9. Service logic in depth

### 9.1 `PaymentServiceImpl` — the payment state machine

Constants: `VALID_METHODS = {WIRE, ACH, SEPA, INTERNAL, BOOK_TRANSFER}`, `REFERENCE_WIDTH = 6`, audit `PAYMENT_TYPE = "PAYMENT"`.

**`createPayment`**
1. Upper-case the method; reject if not in `VALID_METHODS` (`BusinessRuleViolationException`).
2. `EntityAccessGuard.assertCanAccessEntity(payingEntityId)` — an entity-scoped user can only pay from their own entity.
3. Resolve initiating entity, paying entity, paying account, and current user (maker).
4. Generate reference `PAY-yyyyMMdd-NNNNNN` where `NNNNNN = paymentRepository.count() + 1`, width 6.
5. Build the instruction with `amount = MoneyUtil.scaled(...)`, `status = PENDING`, save.
6. Audit `PAYMENT_CREATED`; notify the maker (`PAYMENT`, `MEDIUM`).

**`authorisePayment`** — `requireStatus(PENDING)`; `MakerCheckerValidator.validate(maker, checker)`; set `authorisedBy`, status `AUTHORISED`; audit `PAYMENT_APPROVED`.

**`rejectPayment`** — `requireStatus(PENDING)`; maker-checker check; set `rejectionReason`, `authorisedBy = checker` (the rejector is recorded in `authorisedBy`), status `REJECTED`; audit `PAYMENT_REJECTED`.

**`executePayment`** — `requireStatus(AUTHORISED)`; guard: if `payingAccount.status != ACTIVE` throw `AccountFrozenException`; then **debit the daily position** (see below); set `executedBy`, status `EXECUTED`; audit `PAYMENT_EXECUTED`; notify the maker (`PAYMENT`, `HIGH`).

*Daily-position debit (`applyDebitToPosition`)*: get-or-create the `DailyPosition` for `(payingAccount, paymentDate)`. A newly-created position is `PROVISIONAL` with zeroed balances and the account's currency/entity. If the existing position is `CONFIRMED`, throw `BusinessRuleViolationException` (you cannot post against a locked end-of-day position). Otherwise add the amount to `totalDebits` and recompute `closingBalance = opening + credits − debits` (both scaled), then save.

**`cancelPayment`** — branches on current status:
- `PENDING` → only the **maker** may cancel; otherwise `UnauthorizedOperationException`.
- `AUTHORISED` → only `TREASURY_MANAGER` or `TREASURY_ADMIN`; otherwise `UnauthorizedOperationException`.
- any other status → `InvalidStatusTransitionException` (`EXECUTED`/`REJECTED`/`CANCELLED` cannot be cancelled).
On success, status `CANCELLED`; audit `PAYMENT_CANCELLED`.

`requireStatus(payment, required, target)` throws `InvalidStatusTransitionException("Payment", from, to)` whenever the current status is not the required one — this is what blocks every illegal transition (e.g. executing a `PENDING` payment, authorising an already-`AUTHORISED` one).

#### Payment state diagram

```
                    create
                      │
                      ▼
                  ┌─────────┐
        cancel    │         │   reject (+reason)
   (maker only) ◄─┤ PENDING ├─────────────► REJECTED  [terminal]
        │         │         │
        ▼         └────┬────┘
   CANCELLED           │ authorise (checker ≠ maker)
   [terminal]          ▼
                  ┌────────────┐
       cancel     │            │   execute (account ACTIVE,
   (manager/admin)│ AUTHORISED │    position not CONFIRMED)
        ◄─────────┤            ├───────────────► EXECUTED  [terminal]
        │         └────────────┘                 (debits DailyPosition)
        ▼
   CANCELLED [terminal]
```

Invalid transitions all raise `InvalidStatusTransitionException`, except the cancel-authorisation failures which raise `UnauthorizedOperationException`.

### 9.2 `LoanServiceImpl` — loans & interest

Constants: `LOAN_TYPE = "IC_LOAN"`, `INTEREST_TYPE = "IC_INTEREST"`, `REFERENCE_WIDTH = 4`.

**`createLoan`**
1. **Lender ≠ borrower** guard (`BusinessRuleViolationException`).
2. **Maturity after value** guard.
3. `assertLoanEntityAccess(lender, borrower)` — group users pass; otherwise the caller's own entity must equal the lender **or** the borrower.
4. Resolve both entities, both accounts, the maker.
5. `principal = MoneyUtil.scaled(loanAmount)`; reference `ICL-yyyyMMdd-NNNN` (`count + 1`, width 4).
6. Build loan: `outstandingBalance = principal`, `totalRepaid = 0`, `status = PENDING_APPROVAL`; save.
7. Audit `LOAN_CREATED`.

**`approveLoan`** — require `PENDING_APPROVAL` (else `InvalidStatusTransitionException` → `ACTIVE`); `MakerCheckerValidator.validate(maker, checker)`; set `checkerUser`, status `ACTIVE`; audit `LOAN_APPROVED`.

**`repayLoan`** — require `ACTIVE` or `PARTIALLY_REPAID` (else `BusinessRuleViolationException`); `amount = scaled`; reject if `amount > outstandingBalance`; decrement outstanding, increment `totalRepaid`; status becomes `REPAID` if outstanding hits zero (`signum() == 0`), else `PARTIALLY_REPAID`; audit `LOAN_REPAYMENT`.

**`accrueInterest`** — require `ACTIVE`/`PARTIALLY_REPAID`; if `existsByLoan_LoanIdAndAccrualPeriod` → `DuplicateResourceException` (idempotency); `daysInMonth = YearMonth.parse(period).lengthOfMonth()`; compute via `computeMonthlyInterest`; save accrual `ACCRUED`, `settledAmount = 0`; audit `INTEREST_ACCRUED`.

Formula (`computeMonthlyInterest`), `divisor = 100 × DAYS_IN_YEAR_365 (365)`, scale 4, `HALF_UP`:
```
accrued = outstanding × ratePercent × daysInMonth / (100 × 365)
```

**`settleInterest`** — load accrual; if already `SETTLED` → `BusinessRuleViolationException`; `amount = scaled`; `remaining = accrued − settled`; reject if `amount > remaining`; `newSettled = settled + amount`; if `newSettled >= accrued` set status `SETTLED` and `settlementDate = today`; audit `INTEREST_SETTLED`. Partial settlements simply accumulate and leave the status `ACCRUED`.

**Entity-scoping for loans** (`assertLoanEntityAccess`): group-level users pass unconditionally; otherwise the user's own entity id must match the lender **or** the borrower entity, else `UnauthorizedOperationException`. Reads (`getAllLoans`) use `findByLenderEntity_EntityIdOrBorrowerEntity_EntityId` for scoped users.

**Scheduled jobs** (in `TreasuryScheduler`, not in the service): monthly accrual and daily overdue flagging — see §12.

---

## 10. Controller endpoints

### `/api/v1/payments` (`PaymentController`)

| Method | Path | Role gate | Request | Response | Status |
|---|---|---|---|---|---|
| POST | `/api/v1/payments` | CASH_OPS, TREASURY_ANALYST, TREASURY_ADMIN | `CreatePaymentRequest` | `PaymentResponse` | 201 |
| GET | `/api/v1/payments` | any authenticated | `Pageable` (size 10) | `Page<PaymentResponse>` | 200 |
| GET | `/api/v1/payments/pending-approval` | TREASURY_MANAGER, TREASURY_ADMIN | `Pageable` | `Page<PaymentResponse>` | 200 |
| GET | `/api/v1/payments/{id}` | any authenticated | — | `PaymentResponse` | 200 |
| PUT | `/api/v1/payments/{id}/authorise` | TREASURY_MANAGER, TREASURY_ADMIN | — | `PaymentResponse` | 200 |
| PUT | `/api/v1/payments/{id}/reject` | TREASURY_MANAGER, TREASURY_ADMIN | `RejectPaymentRequest` | `PaymentResponse` | 200 |
| PUT | `/api/v1/payments/{id}/execute` | CASH_OPS, TREASURY_ADMIN | — | `PaymentResponse` | 200 |
| PUT | `/api/v1/payments/{id}/cancel` | CASH_OPS, TREASURY_MANAGER, TREASURY_ADMIN | — | `PaymentResponse` | 200 |

### `/api/v1/ic-loans` (`LoanController`)

| Method | Path | Role gate | Request | Response | Status |
|---|---|---|---|---|---|
| POST | `/api/v1/ic-loans` | IC_LOAN_OFFICER, TREASURY_ADMIN | `CreateLoanRequest` | `LoanResponse` | 201 |
| GET | `/api/v1/ic-loans` | any authenticated | `Pageable` | `Page<LoanResponse>` | 200 |
| GET | `/api/v1/ic-loans/{id}` | any authenticated | — | `LoanDetailResponse` | 200 |
| PUT | `/api/v1/ic-loans/{id}/approve` | TREASURY_MANAGER, TREASURY_ADMIN | — | `LoanResponse` | 200 |
| PUT | `/api/v1/ic-loans/{id}/repay` | IC_LOAN_OFFICER, TREASURY_ADMIN | `RepayLoanRequest` | `LoanResponse` | 200 |
| POST | `/api/v1/ic-loans/{id}/accrue` | IC_LOAN_OFFICER, TREASURY_ADMIN | `AccrueInterestRequest` | `InterestResponse` | 201 |
| GET | `/api/v1/ic-loans/{id}/interest` | any authenticated | `Pageable` | `Page<InterestResponse>` | 200 |
| PUT | `/api/v1/ic-loans/interest/{id}/settle` | IC_LOAN_OFFICER, TREASURY_ADMIN | `SettleInterestRequest` | `InterestResponse` | 200 |

> All responses are wrapped in `ApiResponse<…>`. The settle endpoint's `{id}` is the **interest** id, not the loan id.

---

## 11. Security & RBAC

**Two layers stack:** coarse role gates via `@PreAuthorize` at the controller, and fine entity-scoping via `EntityAccessGuard` / `assertLoanEntityAccess` inside the service.

Role gates (from the annotations):

| Action | Allowed roles |
|---|---|
| Payment create | CASH_OPS, TREASURY_ANALYST, (+ TREASURY_ADMIN) |
| Payment authorise / reject | TREASURY_MANAGER, (+ TREASURY_ADMIN) |
| Payment execute | CASH_OPS, (+ TREASURY_ADMIN) |
| Payment cancel | CASH_OPS, TREASURY_MANAGER, (+ TREASURY_ADMIN) |
| Payment pending-approval list | TREASURY_MANAGER, (+ TREASURY_ADMIN) |
| Loan create / repay / accrue / settle | IC_LOAN_OFFICER, (+ TREASURY_ADMIN) |
| Loan approve | TREASURY_MANAGER, (+ TREASURY_ADMIN) |

`TREASURY_ADMIN` appears on every gated endpoint as a superuser.

**Entity-scoping** (`EntityAccessGuard`): group-level roles (`TREASURY_ADMIN`, `TREASURY_MANAGER`, `FINANCE_CONTROLLER`) see all entities (`scopedEntityId()` returns null, queries fall back to `findAll`). Other roles are restricted to their own entity — payments are scoped by `payingEntity`; loans are scoped by lender **or** borrower. Violations raise `UnauthorizedOperationException`.

**Maker-checker** (`MakerCheckerValidator`): on payment authorise/reject and loan approve, the checker's user id must differ from the maker's, else `MakerCheckerViolationException`. The cancel branch separately enforces "maker only" (pending) via direct id comparison.

---

## 12. Cross-cutting concerns

- **Position side-effects.** The *only* place this module writes a `DailyPosition` is `executePayment` → `applyDebitToPosition`. Loan repayment/accrual/settlement do **not** touch positions (they adjust loan/interest balances only).
- **Audit.** Constants in `AuditAction`: `PAYMENT_CREATED`, `PAYMENT_APPROVED`, `PAYMENT_EXECUTED`, `PAYMENT_REJECTED`, `PAYMENT_CANCELLED`, `LOAN_CREATED`, `LOAN_APPROVED`, `LOAN_REPAYMENT`, `INTEREST_ACCRUED`, `INTEREST_SETTLED`. Every successful mutation logs via `AuditService.logSuccess(userId, email, action, type, recordId, ip)` with audit type `PAYMENT`, `IC_LOAN`, or `IC_INTEREST`.
- **Notifications.** Payments notify on create (`PAYMENT`, MEDIUM) and execute (`PAYMENT`, HIGH). The scheduler notifies on monthly accrual (`IC_LOAN`, MEDIUM) and overdue flagging (`IC_LOAN`, HIGH). Loan create/approve/repay/manual-accrue/settle in the service do not push notifications (only audit + log).
- **Scheduler** (`TreasuryScheduler`, all jobs wrapped in try/catch so one failure never affects the others):
  - `accrueMonthlyInterest` — cron `0 0 1 1 * *` (1st of month, 01:00). Accrues the **previous** month (`YearMonth.now().minusMonths(1)`) for all `ACTIVE`/`PARTIALLY_REPAID` loans, skipping any that already have that period (idempotent via `existsByLoan_LoanIdAndAccrualPeriod`). Uses the same formula as the service.
  - `flagOverdueInterest` — cron `0 0 2 * * *` (daily, 02:00). Pulls all `ACCRUED` accruals; if the period is strictly before the current `YYYY-MM` **and** `settledAmount < accruedAmount`, sets `OVERDUE` and notifies.
  - (Also in the same scheduler but outside this module: `processPlacementMaturities`, `runEndOfDaySweeps`.)

---

## 13. Complete file inventory

| Layer | File |
|---|---|
| Entity | `entity/PaymentInstruction.java`, `entity/IntercompanyLoan.java`, `entity/IntercompanyInterest.java` |
| Enums | `entity/enums/PaymentStatus.java`, `entity/enums/LoanStatus.java`, `entity/enums/InterestStatus.java` |
| Repository | `repository/PaymentInstructionRepository.java`, `repository/IntercompanyLoanRepository.java`, `repository/IntercompanyInterestRepository.java` |
| Request DTOs | `dto/request/CreatePaymentRequest.java`, `RejectPaymentRequest.java`, `CreateLoanRequest.java`, `RepayLoanRequest.java`, `AccrueInterestRequest.java`, `SettleInterestRequest.java` |
| Response DTOs | `dto/response/PaymentResponse.java`, `LoanResponse.java`, `LoanDetailResponse.java`, `InterestResponse.java` |
| Mapper | `mapper/PaymentMapper.java`, `mapper/LoanMapper.java`, `mapper/InterestMapper.java` |
| Service | `service/PaymentService.java`, `service/LoanService.java`, `service/impl/PaymentServiceImpl.java`, `service/impl/LoanServiceImpl.java` |
| Controller | `controller/PaymentController.java`, `controller/LoanController.java` |
| Util / Security | `util/ReferenceGenerator.java`, `util/MoneyUtil.java`, `validator/MakerCheckerValidator.java`, `security/EntityAccessGuard.java` |
| Scheduler | `scheduler/TreasuryScheduler.java` |
| Supporting (referenced) | `constants/AppConstants.java`, `constants/AuditAction.java`, `util/SecurityUtil.java`, `audit/AuditService.java`, `service/NotificationPublisher.java`, `entity/DailyPosition.java` |

---

## 14. Evaluator Q&A

**Q1. What is the full payment state machine and which transitions are legal?**
Legal: `create → PENDING`; `PENDING → AUTHORISED` (authorise); `PENDING → REJECTED` (reject); `PENDING → CANCELLED` (maker cancel); `AUTHORISED → EXECUTED` (execute); `AUTHORISED → CANCELLED` (manager/admin cancel). `EXECUTED`, `REJECTED`, `CANCELLED` are terminal. Everything else is illegal.

**Q2. What happens if you try to execute a `PENDING` payment, or authorise an `EXECUTED` one?**
`requireStatus` compares the current status to the required one and, on mismatch, throws `InvalidStatusTransitionException("Payment", currentStatus, targetStatus)`. So executing a `PENDING` payment (execute requires `AUTHORISED`) and authorising an `EXECUTED` payment (authorise requires `PENDING`) both fail with that exception. No state change occurs.

**Q3. Why is the instruction reference generated server-side rather than supplied by the client?**
Uniqueness and integrity. The reference is `unique=true` and follows a sortable, human-readable scheme `PAY-yyyyMMdd-NNNNNN`. Generating it server-side (via `ReferenceGenerator` using `repository.count()+1`) means the client cannot collide, forge, or skip references, and the format is guaranteed consistent. The same rationale applies to loans (`ICL-yyyyMMdd-NNNN`).

**Q4. How does executing a payment affect liquidity positions?**
`executePayment` calls `applyDebitToPosition(payingAccount, paymentDate, amount)`. It gets-or-creates the `DailyPosition` for that account and value date (new ones start `PROVISIONAL`, zeroed, in the account's currency/entity), adds the amount to `totalDebits`, and recomputes `closingBalance = opening + credits − debits`. This is the single point where the module mutates positions.

**Q5. Can a payment be executed against a confirmed (locked) position?**
No. If the target `DailyPosition` is `CONFIRMED`, `applyDebitToPosition` throws `BusinessRuleViolationException` — a confirmed end-of-day position is immutable and cannot absorb new debits.

**Q6. What stops executing a payment from a frozen account?**
Before the debit, `executePayment` checks `payingAccount.getStatus() != AccountStatus.ACTIVE` and throws `AccountFrozenException`. Only ACTIVE accounts can be debited.

**Q7. How is maker-checker enforced on payments and loans?**
`MakerCheckerValidator.validate(makerId, checkerId)` throws `MakerCheckerViolationException` if the two ids are equal. It is invoked on payment authorise, payment reject, and loan approve. The maker therefore cannot self-approve or self-reject their own work.

**Q8. Where is the rejector recorded?**
In `authorisedBy` — `rejectPayment` sets `payment.setAuthorisedBy(checker)` alongside `rejectionReason` and status `REJECTED`. There is no separate "rejectedBy" column; the authorise/reject decision-maker shares one FK.

**Q9. Why must lender ≠ borrower on an intercompany loan?**
`createLoan` rejects equal lender/borrower entity ids with `BusinessRuleViolationException`. An entity lending to itself is economically meaningless (no transfer of funds between balance sheets) and would corrupt outstanding-balance accounting. The maturity-after-value-date guard is enforced in the same step.

**Q10. How does the system guarantee a repayment can't exceed the outstanding balance?**
`repayLoan` scales the amount and checks `amount.compareTo(outstandingBalance) > 0`; if so it throws `BusinessRuleViolationException`. Only `ACTIVE`/`PARTIALLY_REPAID` loans accept repayments. On success it decrements outstanding and increments `totalRepaid`, flipping to `REPAID` when outstanding reaches zero (`signum()==0`), else `PARTIALLY_REPAID`.

**Q11. What is the monthly interest formula, with a worked example?**
`accrued = outstanding × ratePercent × daysInMonth / (100 × 365)`, scale 4 HALF_UP. Example: outstanding = 1,000,000, rate = 5% (`5.0000`), period `2026-03` (31 days):
`1,000,000 × 5 × 31 / (100 × 365) = 155,000,000 / 36,500 = 4,246.5753`.
So `accruedAmount = 4246.5753`.

**Q12. How is accrual made idempotent — what guarantees one accrual per loan per month?**
Two layers: (1) the DB unique constraint `uk_loan_period` on `(loan_id, accrual_period)`; (2) the service guard `existsByLoan_LoanIdAndAccrualPeriod` which raises `DuplicateResourceException` before insert. The scheduler uses the same `exists` check and simply skips (continues) instead of throwing.

**Q13. How does partial interest settlement work, and when does an accrual become SETTLED?**
`settleInterest` computes `remaining = accruedAmount − settledAmount`, rejects amounts greater than `remaining`, and adds the amount to `settledAmount` cumulatively. The status flips to `SETTLED` (and `settlementDate = today`) only when `newSettled >= accruedAmount`. Until then it stays `ACCRUED`. Settling an already-`SETTLED` accrual throws `BusinessRuleViolationException`.

**Q14. What are the cancel role rules for payments?**
`PENDING` → only the **maker** (id match) may cancel, else `UnauthorizedOperationException`. `AUTHORISED` → only `TREASURY_MANAGER` or `TREASURY_ADMIN`, else `UnauthorizedOperationException`. Any other status → `InvalidStatusTransitionException`. Note the controller `@PreAuthorize` already restricts the endpoint to CASH_OPS/MANAGER/ADMIN; the service adds the finer maker-only / manager-only logic per status.

**Q15. How does interest become OVERDUE, and is it via user action?**
Not user action — it is the scheduled `flagOverdueInterest` job (daily 02:00). It scans `ACCRUED` accruals and, for any whose `accrualPeriod` is strictly earlier than the current `YYYY-MM` and whose `settledAmount < accruedAmount`, sets status `OVERDUE` and notifies the loan's maker.

**Q16. How does the monthly scheduler choose which loans and which period to accrue?**
`accrueMonthlyInterest` (cron `0 0 1 1 * *`) takes `period = YearMonth.now().minusMonths(1)` (previous month) and `findByStatusIn([ACTIVE, PARTIALLY_REPAID])`. For each loan lacking that period it applies the same formula and saves an `ACCRUED` accrual, notifying the maker. PENDING_APPROVAL / REPAID / DEFAULTED / CANCELLED loans are excluded.

**Q17. How is entity-scoping applied differently to payments vs loans?**
Payments scope on `payingEntity` (single FK): create asserts access to `payingEntityId`; listing uses `findByPayingEntity_EntityId`. Loans scope on lender **or** borrower: `assertLoanEntityAccess` requires the user's entity to match either side; listing uses `findByLenderEntity_EntityIdOrBorrowerEntity_EntityId`. Group-level roles bypass both.

**Q18. Why is `paymentMethod` a String column instead of an enum, and where is it validated?**
The column/DTO store a plain `String` (length 20). Validation is a runtime set-membership check in `PaymentServiceImpl.createPayment` against `{WIRE, ACH, SEPA, INTERNAL, BOOK_TRANSFER}` after upper-casing, throwing `BusinessRuleViolationException` on a bad value. (A design trade-off — see Pitfalls.)

**Q19. Does the settle endpoint take a loan id or an interest id?**
An **interest** id. `PUT /api/v1/ic-loans/interest/{id}/settle` resolves `IntercompanyInterest` by `{id}` directly via `findById`; it does not go through the loan.

**Q20. Are `DEFAULTED` and loan `CANCELLED` reachable?**
No. No service or scheduler path ever sets `LoanStatus.DEFAULTED` or `LoanStatus.CANCELLED`. They exist in the enum but are dead/reserved states in the current code.

---

## 15. Pitfalls & design decisions

- **No netting entity.** The project narrative (PDF prose) mentions intercompany "netting", but there is **no netting entity, service, repository, or endpoint** anywhere in the codebase. Intercompany exposure is tracked only as individual loans and their interest; settlement is per-accrual, not netted across positions. Evaluators should not expect a netting feature.
- **Reference generation uses `count()+1`, not a DB sequence.** `ReferenceGenerator` is fed `repository.count()+1`. Under concurrent creates this can collide (two callers see the same count); the `unique` constraint would then reject the second insert. It is also non-monotonic if rows are ever deleted. Acceptable for a study/demo, but not production-safe without a real sequence.
- **`paymentMethod` as free-text string.** Storing the method as a String with service-side validation (rather than a JPA enum) means an invalid value could in principle reach the DB if any future code path bypasses `createPayment`. The set is the single source of truth and lives in the service, not the type system.
- **Loan reference width is 4 (`ICL-yyyyMMdd-NNNN`)** vs payments' 6 — the loan sequence will overflow its zero-padding sooner (after 9999 loans), though `String.format` does not truncate, so it merely stops being fixed-width.
- **`authorisedBy` overloads two meanings** (authoriser *and* rejector). Reporting code must read `status` to disambiguate; there is no dedicated "rejectedBy".
- **Manual accrual/settlement send no notifications**, only the scheduled accrual and overdue jobs do. Loan create/approve/repay are audited and logged but not notified — a deliberate asymmetry vs payments.
- **Repayment and interest settlement do not move cash / positions.** They adjust loan and interest balances only; there is no corresponding `DailyPosition` debit/credit on the lender or borrower accounts. Only payment execution writes positions.
- **Self-loan and maturity guards are pre-DB business checks**, not DB constraints — they live solely in `createLoan`, so direct DB inserts could bypass them.
- **Position get-or-create on execute** means executing a payment for a date with no prior position silently creates a fresh `PROVISIONAL` position with a zero opening balance, which can drive `closingBalance` negative (no overdraft check exists in this path).
