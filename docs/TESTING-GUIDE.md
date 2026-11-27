# LiquidityHub — Complete End-to-End Testing Guide

This guide tests the **whole stack**: Angular frontend (`:4200`) → Spring Boot API (`:8081`) → MySQL.
You can do every step in the **browser UI**; Swagger (`http://localhost:8081/swagger-ui.html`) and
MySQL Workbench are listed as alternatives/verification.

---

## 0. Environment setup

### 0.1 Start everything
```powershell
# (optional) clean DB for predictable IDs — run in MySQL Workbench:
#   DROP DATABASE IF EXISTS liquidityhub;

# Terminal 1 — backend on 8081 (MySQL profile)
cd C:\Users\2507343\Documents\Liquidity-Hub
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"

# Terminal 2 — frontend
cd C:\Users\2507343\Documents\Liquidity-Hub\frontend
npm start
```
- Backend ready when you see `Started LiquidityHubApplication` + `DataInitializer: seeded … admin`.
- Frontend ready at **http://localhost:4200**.
- A clean start gives: **admin = user 1**, **root entity = entity 1**.

### 0.2 Smoke test (is the stack wired?)
1. Open http://localhost:4200 → login `admin@liquidityhub.com` / `Admin@123`.
2. Dashboard loads with no console errors → **frontend ↔ backend ↔ MySQL all OK**.
3. If login fails: open DevTools → Network. CORS/connection error = backend not on 8081; 401 = bad credentials.

### 0.3 Create the test users (one per role)
As **admin**, go to **Users** isn't where you create — use **register** (public). Easiest: in Swagger `POST /api/v1/auth/register`, or via the login page is only login. Use Swagger or curl for these 5 (all password `Password@123`, `entityId: 1`):

| Role | email |
|---|---|
| TREASURY_MANAGER | manager@liquidityhub.com |
| TREASURY_ANALYST | analyst@liquidityhub.com |
| CASH_OPS | cashops@liquidityhub.com |
| IC_LOAN_OFFICER | icloan@liquidityhub.com |
| FINANCE_CONTROLLER | controller@liquidityhub.com |

Example body:
```json
{ "name":"Tina Manager","email":"manager@liquidityhub.com","password":"Password@123",
  "role":"TREASURY_MANAGER","phone":"+44-1","entityId":1 }
```
> To switch users in the UI: top-right **Logout**, then log in as the other user.

---

## 1. Reference data (Module 2.2) — as **admin**

### 1.1 Create a second entity (for IC loans + entity-scoping)
**Entities → create:** `{ entityName: "Subsidiary APAC", country: "SG", currency: "SGD", treasuryRegionId: "APAC" }`
- ✅ Expect: 201, appears in list as **entity 2**, status ACTIVE.

### 1.2 Create bank accounts
**Accounts → create** (note the returned `accountId`s):
| # | entityId | accountNumber | currency | accountType |
|---|---|---|---|---|
| Acct 1 | 1 | GB-CURRENT-001 | GBP | CURRENT |
| Acct 2 | 1 | GB-POOL-HDR | GBP | POOL_HEADER |
| Acct 3 | 1 | GB-POOL-MEM | GBP | POOL_MEMBER |
| Acct 4 | 2 | SG-CURRENT-001 | SGD | CURRENT |

- ✅ Each returns 201, listed with status ACTIVE.
- 🔎 Verify: `SELECT account_id, account_number, account_type FROM bank_accounts;`
- **Negative:** try creating Acct 1 again (same number+currency) → ❌ **409 duplicate**.
- **Lifecycle:** Freeze then Close any spare account → status changes; creating a position on a closed account later should fail.

### 1.3 Signatories (optional)
On Acct 1 → **Signatories → add** `{ userId: 1, authorisationLevel: SINGLE, effectiveDate: today }` → 201; **Revoke** → status REVOKED.

---

## 2. Cash Positions (Module 2.3) — as **cashops**

Login as `cashops@liquidityhub.com`.

### 2.1 Record positions (today's date)
**Positions → create:**
| accountId | opening | credits | debits | expected closing |
|---|---|---|---|---|
| 1 | 1000000 | 250000 | 100000 | **1,150,000** |
| 3 (member) | 800000 | 0 | 0 | **800,000** |

- ✅ The response `closingBalance` is **computed by the server** (you never sent it).
- 🔎 `SELECT account_id, opening_balance, total_credits, total_debits, closing_balance, status FROM daily_positions;`
- **Negative:** create a 2nd position for account 1 same date → ❌ **409 duplicate**.

### 2.2 Summary
**Positions → summary**: date = today → totals + per-currency (GBP). ✅

### 2.3 Confirm (needs **manager**)
Logout → login `manager@liquidityhub.com` → **Positions** → Confirm the account-1 position → status `CONFIRMED`.
- Back as cashops, try to **update** that confirmed position → ❌ **422** (confirmed is immutable).

---

## 3. Cash Reports (Module 2.3) — as **manager** or **controller**

**Cash Reports → generate:** `{ reportDate: today, scopeType: ALL, entityScope: "ALL" }` → 201, DRAFT, with `netCashPosition` and `fxExposureSummary` JSON.
**Finalise** (as **controller**) → status FINALISED.
- 🔎 `SELECT report_date, total_cash_in_hand, total_borrowings, net_cash_position, status FROM consolidated_cash_reports;`

---

## 4. Cash Pooling & Sweep (Module 2.4)

### 4.1 Create pool — as **admin**
**Pools → create:** `{ poolName: "GBP Pool", poolType: TARGET_BALANCING, headerAccountId: 2, currency: GBP, sweepFrequency: MANUAL }` → pool 1.

### 4.2 Add member — as **admin**
**Pools → Manage (pool 1) → add member:** `{ memberAccountId: 3, targetBalance: 100000, minimumBalance: 50000, sweepDirection: AUTO_SWEEP }`.

### 4.3 Run the sweep — as **analyst** or **manager**
**Pools → Manage → Execute Sweep.**
- ✅ Result: `totalSweepAmount: 700000`, `membersSwept: 1`, `headerBalanceAfter: 700000`, status `EXECUTED`.
- The member (800k) swept its excess above target (100k) → 700k moved to the header.
- 🔎 `SELECT * FROM sweep_executions;` and re-check `daily_positions` (member = 100,000; header = 700,000; total still 800,000 → money conserved).
- **Negative:** create a NOTIONAL pool and sweep it → ❌ **422** ("Notional pools do not perform physical sweeps").

---

## 5. Placements + Maker-Checker (Module 2.5)

### 5.1 Create — as **analyst**
**Placements → create:** `{ entityId:1, bankAccountId:1, placementType: FIXED_DEPOSIT, principal:1000000, currency:GBP, interestRate:5, interestBasis: ACTUAL_365, placementDate: today, maturityDate: today+90d }`.
- ✅ Status `PENDING_APPROVAL`; `expectedInterest` computed; maker = analyst.

### 5.2 Self-approval blocked — as **analyst**
Try **Approve** on your own placement → ❌ **422 "Creator and approver must be different users"** (maker-checker).

### 5.3 Approve — as **manager**
Logout → manager → **Placements → Approve** → status `ACTIVE`, checker = manager. ✅
- 🔎 `SELECT placement_id, status, maker_user_id, checker_user_id, expected_interest FROM placements;`

### 5.4 Maturity ladder
**Placements → Maturity Ladder** → buckets with your active placement. ✅

### 5.5 Rollover (optional)
As analyst, **Rollover** an ACTIVE placement `{ newPrincipal, newInterestRate, newMaturityDate }`; as manager **Approve rollover** → original `ROLLED`, a new ACTIVE placement is created.

---

## 6. Payments (Module 2.6) — the state machine

### 6.1 Create — as **cashops**
**Payments → create:** `{ initiatingEntityId:1, payingAccountId:1, payingEntityId:1, beneficiaryName:"Acme Ltd", beneficiaryAccountRef:"BEN-1", amount:50000, currency:GBP, paymentDate: today, purpose:"Supplier", paymentMethod: WIRE }`.
- ✅ Status `PENDING`, reference `PAY-YYYYMMDD-000001`.

### 6.2 Authorise — as **manager**
**Payments → Authorise** → `AUTHORISED`. (Self-authorise by the maker → 422.)

### 6.3 Execute — as **cashops**
**Payments → Execute** → `EXECUTED`; the paying account's daily position is **debited** by 50,000 (closing drops).
- 🔎 re-check `daily_positions` for account 1.
- **Negative:** try Execute on a still-PENDING payment → ❌ **422 invalid transition**.

### 6.4 Reject / Cancel
- New payment → as manager **Reject** with a reason → `REJECTED`.
- New payment (PENDING) → as **maker** Cancel → `CANCELLED`; as a non-maker → ❌ 403.

---

## 7. Intercompany Loans (Module 2.6) — as **icloan**

### 7.1 Create — as **icloan**
**IC Loans → create:** `{ lenderEntityId:1, lenderAccountId:1, borrowerEntityId:2, borrowerAccountId:4, loanAmount:500000, currency:GBP, interestRate:6, valueDate: today, maturityDate: today+1y }`.
- ✅ `PENDING_APPROVAL`, outstanding = 500,000, reference `ICL-…`.
- **Negative:** lender = borrower (both entity 1) → ❌ **422**.

### 7.2 Approve — as **manager** → `ACTIVE`.

### 7.3 Repay — as **icloan**
Repay 200,000 → outstanding 300,000, status `PARTIALLY_REPAID`. Try repay 999,999,999 → ❌ **422 exceeds outstanding**.

### 7.4 Accrue + settle interest — as **icloan**
- **Accrue** period `2026-06` → an `ACCRUED` interest row (amount = outstanding × 6% × daysInMonth ÷ 36500).
- Accrue same period again → ❌ **409 duplicate**.
- **Details → Settle** the accrual (full amount) → status `SETTLED`, settlementDate set.
- 🔎 `SELECT * FROM intercompany_interest;`

---

## 8. Analytics (Module 2.7) — any role (some gated)

**Analytics** page, run each card:
- **Placement Ladder** → buckets/totals. ✅
- **Pool Utilisation** → pool 1 with target vs member balances + % . ✅
- **Idle Cash** (date=today) → CURRENT-account balances. ✅
- **FX Exposure** (date=today) → per-currency nets — gated to manager/controller/admin (analyst gets 403). ✅
- **Payment Volume** (from/to) → counts/amounts — same gating.

---

## 9. Treasury Reports (Module 2.7) — as **manager/controller**

**Treasury Reports → generate:** `{ reportType: POOL_UTILISATION, scopeType: ALL, periodFrom: month start, periodTo: today }` → 201 with `TR-…` reference. **View metrics** → JSON. Try each reportType. ✅

---

## 10. Notifications (Module 2.8) — per user

Log in as the user who performed actions (e.g., **analyst** who created the placement, **cashops** for payments):
- **Notifications** shows auto-raised alerts ("Placement created", "Payment executed", etc.), with an **unread count**.
- **Mark read** / **Dismiss** / **Mark all read** update the status. ✅
- Notifications are **self-scoped** — you only ever see your own.

---

## 11. Audit Trail (Module 2.1) — as **admin** or **controller**

**Audit** page → reverse-chronological log: `USER_LOGIN`, `ACCOUNT_CREATED`, `POSITION_CREATED`, `SWEEP_EXECUTED`, `PLACEMENT_CREATED/_APPROVED`, `PAYMENT_*`, `LOAN_*`, `INTEREST_*`.
- Filter by entity type + record id.
- As **analyst** (not allowed) → the **Audit** menu is hidden, and hitting `/audit` API → 403. ✅

---

## 12. Cross-cutting tests (these impress evaluators)

### 12.1 RBAC (negative) — log in as each role and confirm forbidden actions are blocked
| Logged in as | Try | Expect |
|---|---|---|
| ANALYST | Approve a placement | 403 / button hidden |
| CASH_OPS | Create a placement | 403 |
| IC_LOAN_OFFICER | Open Audit | 403 / hidden |
| FINANCE_CONTROLLER | Create a placement | 403 |
| Any non-admin | Create an entity/account | 403 |

### 12.2 Maker-checker
Placement & payment: the **creator cannot approve/authorise** → 422 (proven in 5.2, 6.2).

### 12.3 Entity-scoping
1. Register an analyst on **entity 2**: `analyst2@…`, role TREASURY_ANALYST, entityId 2.
2. Log in as analyst2 → **Placements** → you see **none** of entity-1's placements; opening one by URL → 403.
3. Log in as admin → you see **all**. ✅

### 12.4 Validation
Submit a create form with a blank required field / negative amount → ❌ **400** with field messages.

---

## 13. Scheduled jobs (Module 2.5/2.6/2.8)

These run on cron (18:00 maturities, 1st-of-month accrual, 02:00 overdue, 18:30 EOD sweeps), so they won't fire during a short test. To see one fire: temporarily change a cron in `TreasuryScheduler.java` to `"0 * * * * *"` (every minute), restart, watch the log line `… job complete: …`, then revert.

---

## 14. Pass/fail checklist

- [ ] Login + JWT works; dashboard loads
- [ ] Entities + accounts CRUD (admin); duplicate/lifecycle guards
- [ ] Positions computed closing; confirm makes immutable
- [ ] Cash report generate + finalise
- [ ] Pool create/member/sweep moves money (conserved); notional sweep blocked
- [ ] Placement create → maker-checker block → approve; ladder
- [ ] Payment PENDING→AUTHORISED→EXECUTED debits position; invalid transition blocked
- [ ] IC loan create (lender≠borrower) → approve → repay (cap) → accrue (idempotent) → settle
- [ ] Analytics cards; FX/volume gated
- [ ] Treasury report generate + metrics
- [ ] Notifications auto-raised, self-scoped
- [ ] Audit visible to admin/controller only
- [ ] RBAC negative, maker-checker, entity-scoping all enforced

---

## 15. Troubleshooting
| Symptom | Cause / fix |
|---|---|
| Login network/CORS error | Backend not on 8081, or CORS origin mismatch (must be `http://localhost:4200`) |
| 401 on every call | Token expired (24h) — log out & back in |
| `Port 8080 in use` | That's Jenkins — we run on 8081 (already configured) |
| 500 on a paged GET in Swagger | Clear the `sort` box (leave empty) |
| Frontend won't start | Use Node 20/22 LTS if Node 25 misbehaves |
| Data vanished after restart | Only happens on the H2 `local` profile; the MySQL profile persists |

## 16. MySQL verification quick queries
```sql
USE liquidityhub;
SELECT user_id, name, role, status FROM users;
SELECT account_id, account_number, account_type, status FROM bank_accounts;
SELECT account_id, closing_balance, status FROM daily_positions;
SELECT placement_id, status, maker_user_id, checker_user_id FROM placements;
SELECT instruction_reference, status, amount FROM payment_instructions;
SELECT loan_reference, outstanding_balance, total_repaid, status FROM intercompany_loans;
SELECT action, user_email, entity_type, record_id, created_at FROM audit_logs ORDER BY audit_id DESC;
```
