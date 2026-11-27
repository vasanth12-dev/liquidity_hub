# LiquidityHub — Frontend Data-Entry Reference (CRUD per page)

For every left-nav page: **who can use it**, each **form**, every **field** (type + allowed values), and a
**sample value** that forms one consistent end-to-end dataset (assumes a clean DB: admin = user 1, root entity = entity 1).

Switch users with top-right **Logout** → log in as the next role. All sample passwords are `Password@123`
(admin is `Admin@123`). Dates use the date-picker; enums are dropdowns in the UI.

> **Creating the role users** has no UI form (the app only has a Login screen). Register them once via Swagger
> `POST /api/v1/auth/register` (public). Fields: `name`, `email`, `password` (min 8), `role`, `phone`, `entityId`.

Legend for "Who": A=TREASURY_ADMIN, M=TREASURY_MANAGER, AN=TREASURY_ANALYST, C=CASH_OPS, IC=IC_LOAN_OFFICER, F=FINANCE_CONTROLLER.

---

## 1. Dashboard  — *all roles*
No data entry. One filter: **As-of date** (date) → defaults to today. Shows totals + closing-by-currency.

---

## 2. Entities  — *create/edit: A*
**Create Entity**
| Field | Type | Allowed / sample |
|---|---|---|
| entityName | text | `Subsidiary APAC` |
| registrationNumber | text | `REG-APAC-01` |
| country | text (2–5) | ISO code, `SG` |
| currency | text (3–5) | ISO code, `SGD` |
| parentEntityId | number (optional) | `1` (root) or leave blank |
| treasuryRegionId | text | `APAC` |

**Change Status:** status dropdown → `ACTIVE` \| `DORMANT` \| `LIQUIDATING`.

*Seeded already: entity 1 = "LiquidityHub Group Holdings" (GBP). Create the above as entity 2 for IC-loan/scoping tests.*

---

## 3. Bank Accounts  — *create/freeze/close/signatories: A*
**Create Account** (make all four for full testing)
| Field | Type | Allowed / sample |
|---|---|---|
| entityId | number | `1` |
| bankName | text | `HSBC` |
| branchName | text | `London` |
| accountNumber | text | `GB-CURRENT-001` |
| iban | text | `GB29HSBC60161331926819` |
| currency | text (3–5) | `GBP` |
| accountType | dropdown | `CURRENT` \| `OVERDRAFT` \| `POOL_HEADER` \| `POOL_MEMBER` \| `ESCROW` |
| purpose | text | `Operating account` |

Suggested set: **Acct1** CURRENT/entity1, **Acct2** POOL_HEADER/entity1, **Acct3** POOL_MEMBER/entity1, **Acct4** CURRENT/entity2 (`SG-CURRENT-001`, SGD).

**Add Signatory** (per account): `userId` (number, e.g. `1`), `authorisationLevel` → `SINGLE`\|`JOINT_A`\|`JOINT_B`, `effectiveDate` (date).
**Row actions:** Freeze, Close, Revoke signatory.

---

## 4. Cash Positions  — *create/update: C (or A); confirm: M (or A)*
**Create Position** (closing balance is computed by the server — you do NOT enter it)
| Field | Type | Sample |
|---|---|---|
| accountId | number | `1` |
| positionDate | date | today |
| openingBalance | number | `1000000` |
| totalCredits | number | `250000` |
| totalDebits | number | `100000` |

→ closing = **1,150,000**. (For the sweep test also create one for Acct3: opening `800000`, credits `0`, debits `0`.)

**Update Position** (only while PROVISIONAL): openingBalance, totalCredits, totalDebits.
**Summary:** date (+ optional entityId).
**Confirm** (M): locks the position (then it can't be updated).

---

## 5. Cash Reports  — *generate: M/F/A; finalise: F/A*
**Generate Report**
| Field | Type | Allowed / sample |
|---|---|---|
| reportDate | date | today |
| scopeType | dropdown | `ALL` \| `ENTITY` \| `REGION` \| `CURRENCY` |
| entityScope | text | `ALL` (or an entity name / region code / currency, matching scopeType) |

**Row action:** Finalise (F) — only when status DRAFT.

---

## 6. Cash Pools  — *create/members/suspend: A; sweep: AN/M/A*
**Create Pool**
| Field | Type | Allowed / sample |
|---|---|---|
| poolName | text | `GBP Domestic Pool` |
| poolType | dropdown | `NOTIONAL` \| `ZERO_BALANCING` \| `TARGET_BALANCING` |
| headerAccountId | number | `2` (must be a POOL_HEADER account, same currency) |
| currency | text | `GBP` |
| sweepFrequency | dropdown | `EOD` \| `INTRADAY` \| `MANUAL` |

**Add Member** (Manage → add)
| Field | Type | Sample |
|---|---|---|
| memberAccountId | number | `3` (POOL_MEMBER, same currency) |
| targetBalance | number | `100000` |
| minimumBalance | number | `50000` (must be ≤ target) |
| sweepDirection | dropdown | `AUTO_SWEEP` \| `AUTO_TOP_UP` \| `BOTH` |

**Actions:** Execute Sweep (AN/M), Suspend pool (A), Remove member (A). *(NOTIONAL pools can't be swept → 422.)*

---

## 7. Placements  — *create/rollover: AN/A; approve/withdraw/approve-rollover: M/A*
**Create Placement** (expectedInterest is computed by the server)
| Field | Type | Allowed / sample |
|---|---|---|
| entityId | number | `1` |
| bankAccountId | number | `1` |
| placementType | dropdown | `FIXED_DEPOSIT` \| `CALL_DEPOSIT` \| `MONEY_MARKET` \| `TREASURY_BILL` |
| principal | number | `1000000` |
| currency | text | `GBP` |
| interestRate | number (0–100) | `5` |
| interestBasis | dropdown | `ACTUAL_365` \| `ACTUAL_360` \| `THIRTY_360` |
| placementDate | date | today |
| maturityDate | date | today + 90 days (must be after placementDate) |

**Rollover** (per ACTIVE placement): newPrincipal (number), newInterestRate (number), newMaturityDate (date).
**Actions:** Approve / Withdraw (M); Approve-rollover (M). *(Maker can't approve own placement → 422.)*

---

## 8. Payments  — *create: C/AN/A; authorise/reject: M/A; execute: C/A; cancel: maker or M/A*
**Create Payment**
| Field | Type | Allowed / sample |
|---|---|---|
| initiatingEntityId | number | `1` |
| payingAccountId | number | `1` |
| payingEntityId | number | `1` |
| beneficiaryName | text | `Acme Supplies Ltd` |
| beneficiaryAccountRef | text | `BEN-ACME-01` |
| amount | number | `50000` |
| currency | text | `GBP` |
| paymentDate | date | today |
| purpose | text | `Supplier invoice` |
| paymentMethod | dropdown | `WIRE` \| `ACH` \| `SEPA` \| `INTERNAL` \| `BOOK_TRANSFER` |

**Reject** (M): `rejectionReason` (text). **Actions by state:** PENDING→Authorise/Reject/Cancel; AUTHORISED→Execute/Cancel.

---

## 9. IC Loans  — *create/repay/accrue/settle: IC/A; approve: M/A*
**Create Loan** (lender entity must differ from borrower entity)
| Field | Type | Sample |
|---|---|---|
| lenderEntityId | number | `1` |
| lenderAccountId | number | `1` |
| borrowerEntityId | number | `2` |
| borrowerAccountId | number | `4` |
| loanAmount | number | `500000` |
| currency | text | `GBP` |
| interestRate | number (0–100) | `6` |
| valueDate | date | today |
| maturityDate | date | today + 1 year |

**Repay:** `amount` (number, ≤ outstanding). **Accrue:** `accrualPeriod` (text `YYYY-MM`, e.g. `2026-06`).
**Settle** (Details → per accrual): `settlementAmount` (number, ≤ unsettled).

---

## 10. Analytics  — *all (FX & Payment-Volume: M/F/A)*
Read-only. Inputs per card: **Idle Cash** date (+ entityId); **FX Exposure** date; **Payment Volume** from + to. Placement Ladder & Pool Utilisation take no input.

---

## 11. Treasury Reports  — *generate: M/F/A*
**Generate Report**
| Field | Type | Allowed / sample |
|---|---|---|
| reportType | dropdown | `DAILY_POSITION` \| `LIQUIDITY_SUMMARY` \| `PLACEMENT_LADDER` \| `IC_LOAN_BOOK` \| `PAYMENT_VOLUME` \| `FX_EXPOSURE` \| `POOL_UTILISATION` \| `IDLE_CASH` |
| scopeType | dropdown | `ALL` \| `ENTITY` \| `REGION` \| `CURRENCY` |
| entityScope | text (optional) | `ALL` |
| periodFrom | date | month start |
| periodTo | date | today |

**Row action:** View metrics (shows the computed JSON).

---

## 12. Notifications  — *all (self only)*
No create form in the UI. Actions: **Mark read**, **Dismiss**, **Mark all read**; shows unread count. You only see your own notifications. *(System/admin can create one via API `POST /api/v1/notifications`: userId, title, message, category ∈ [BALANCE, SWEEP, PLACEMENT, PAYMENT, IC_LOAN, COMPLIANCE, SYSTEM], priority ∈ [LOW, MEDIUM, HIGH, CRITICAL].)*

---

## 13. Audit Trail  — *A / F only*
Read-only. Optional filter: `entityType` (text, e.g. `PLACEMENT`) + `recordId` (number) → Search; Clear resets.

---

## 14. Users  — *A only*
List of all users. Row actions: **Activate**, **Deactivate**, **Lock**. *(No create/edit form in UI — register via `/auth/register`; profile update via API `PUT /api/v1/users/{id}`: name, role, phone, entityId.)*

---

## Suggested "one-pass" dataset (clean DB, predictable IDs)
1. **admin**: Entity 2 (APAC/SGD); Accounts 1 CURRENT, 2 POOL_HEADER, 3 POOL_MEMBER (entity 1, GBP), 4 CURRENT (entity 2, SGD).
2. **cashops**: Position acct 1 (1,000,000 / 250,000 / 100,000); Position acct 3 (800,000 / 0 / 0).
3. **admin**: Pool (header acct 2) + member (acct 3, target 100,000, min 50,000, AUTO_SWEEP).
4. **analyst**: Placement (entity 1, acct 1, FIXED_DEPOSIT, 1,000,000, 5%, ACTUAL_365, today→+90d). **manager**: approve it.
5. **analyst/manager**: Pools → Execute Sweep (moves 700,000 to header).
6. **cashops**: Payment (acct 1, 50,000, WIRE) → **manager** authorise → **cashops** execute.
7. **icloan**: Loan (lender entity 1 / acct 1 → borrower entity 2 / acct 4, 500,000, 6%) → **manager** approve → **icloan** repay 200,000 → accrue `2026-06` → settle.
8. **manager/controller**: Cash report + Treasury report. **admin**: Audit. Each actor: Notifications.
