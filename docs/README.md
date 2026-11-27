# LiquidityHub — Documentation & Evaluation Study Guide

Corporate Cash & Liquidity Management Platform — **Java 21 / Spring Boot 3.3** monolithic REST backend
(Spring MVC, Spring Security 6 + JWT, Spring Data JPA / Hibernate, MySQL 8, Lombok, Springdoc OpenAPI, Maven).

This `docs/` folder is the **single source of study material** for the interim and final evaluations.
Each module has a dedicated, in-depth file (theory + every code file + business rules + evaluator Q&A).

---

## 1. How to use these docs

- Each developer **owns the doc(s) for their module(s)** and must be able to defend every design decision in it.
- Every module doc follows the same structure: Purpose → Domain theory → Request flow → Data model → Enums → Repository → DTOs → Mapper → Service logic → Controller/API → Security/RBAC → Cross-cutting → File inventory → **Evaluator Q&A** → Pitfalls.
- Start with **[00-architecture-and-foundation.md](00-architecture-and-foundation.md)** — it explains the shared infrastructure every module relies on. Read it first regardless of your module.

## 2. Document map

| Doc | Module | Covers |
|---|---|---|
| [00-architecture-and-foundation.md](00-architecture-and-foundation.md) | Cross-cutting | Layered architecture, `ApiResponse`/`ErrorResponse`, `BaseEntity`, exception hierarchy + `GlobalExceptionHandler`, constants, all utils (`MoneyUtil`, `InterestCalculationUtil`, `JsonUtil`, `ReferenceGenerator`, `SecurityUtil`), `MakerCheckerValidator`, config, scheduler, build/run, tech-stack rationale |
| [01-identity-access-management.md](01-identity-access-management.md) | 2.1 | Users, 6-role RBAC, JWT (HS256) flow, `SecurityConfig`, `EntityAccessGuard`, audit trail, `/auth` `/users` `/audit` |
| [02-bank-account-entity-registry.md](02-bank-account-entity-registry.md) | 2.2 | Corporate entity hierarchy, bank accounts, signatories, account lifecycle, `/entities` `/accounts` |
| [03-cash-position-reporting.md](03-cash-position-reporting.md) | 2.3 | Daily positions (computed closing balance), consolidated cash reports, `/positions` `/reports/cash` |
| [04-cash-pooling-sweep.md](04-cash-pooling-sweep.md) | 2.4 | Pool structures, memberships, the full sweep algorithm, `/pools` |
| [05-placements.md](05-placements.md) | 2.5 | Placements, interest computation (3 day-count bases), maker-checker, rollovers, maturity ladder, `/placements` |
| [06-payments-intercompany.md](06-payments-intercompany.md) | 2.6 | Payment state machine, intercompany loans + interest accrual/settlement, `/payments` `/ic-loans` |
| [07-analytics-reporting.md](07-analytics-reporting.md) | 2.7 | Dashboard, idle cash, pool utilisation, FX exposure, payment volume, treasury reports, `/analytics` `/reports/treasury` |
| [08-notifications-alerts.md](08-notifications-alerts.md) | 2.8 | Notifications, async publisher, auto-alerts, scheduled reminders, `/notifications` |

## 3. Team-of-6 ownership & build order

| Dev | Modules | Notes |
|---|---|---|
| **Dev 1 (Platform lead)** | 2.1 IAM + 2.8 Notifications | Owns shared base classes & security; both are cross-cutting infra |
| **Dev 2** | 2.2 Bank Account & Entity Registry | Reference data everyone depends on |
| **Dev 3 (Reporting)** | 2.3 Cash Positions + 2.7 Analytics | Positions feed the dashboards/metrics |
| **Dev 4** | 2.4 Cash Pooling & Sweep | Algorithm-heavy; depends on accounts + positions |
| **Dev 5** | 2.5 Placements | Maker-checker + interest math + rollovers |
| **Dev 6** | 2.6 Payments & Intercompany | Largest module (3 tables, state machine) |

**Build order:** `2.1 IAM` + `2.2 Registry` first (everything imports `User`/`CorporateEntity`/`BankAccount`) → then `2.3 Positions` (sweeps & payment execution write into positions) → then `2.4 / 2.5 / 2.6` in parallel → `2.7 Analytics` + scheduled/notification triggers integrate last.

## 4. Cross-cutting concepts every evaluator will probe

Be ready to explain these regardless of your module (all detailed in doc 00):

- **Layered architecture & why** — controller (HTTP only) → service (business logic, `@Transactional`) → repository (Spring Data) → entity; **DTOs at the boundary so JPA entities are never exposed**; manual mappers.
- **Money** — `BigDecimal` in Java, `DECIMAL(19,4)` in MySQL, `RoundingMode.HALF_UP`; never `double`.
- **Computed values are server-side** — closing balance (`opening + credits − debits`), expected interest, net cash position, sweep amounts — never trusted from the client.
- **Security** — stateless **JWT** (HS256, claims `sub`/`role`/`userId`), `JwtAuthenticationFilter` → `SecurityContext`, **method-level RBAC** via `@PreAuthorize`, **entity-scoped access** via `EntityAccessGuard`.
- **Maker-checker** — the creator of a placement/payment/loan cannot approve it (`MakerCheckerValidator` → HTTP 422).
- **Audit** — every write recorded **asynchronously** to an immutable `audit_logs` table; failures swallowed so auditing never breaks business actions.
- **Notifications** — same async/failure-isolated pattern (`NotificationPublisher`); auto-raised by services + scheduler.
- **Soft state, never physical delete** — financial records change `status`, they aren't removed.
- **Global error contract** — `GlobalExceptionHandler` maps exceptions to 400/401/403/404/409/422/500 with a consistent JSON shape; stack traces never leak.

## 5. Technology choices — quick rationale

| Choice | Why |
|---|---|
| Java 21 + Spring Boot 3.3 | LTS, modern records/switch, mature ecosystem |
| Monolith, layered | Single deployable; clear separation without microservice overhead |
| MySQL 8 + `GenerationType.IDENTITY` | Auto-increment PKs per spec; ANSI SQL |
| JWT (jjwt) | Stateless auth; scales horizontally, no server session |
| BCrypt | Salted, adaptive password hashing |
| Lombok | Removes boilerplate (getters/builders/loggers) |
| Springdoc OpenAPI | Interactive Swagger UI for testing/demo |
| Maven wrapper | Build without installing Maven |

## 6. Demo script (proven end-to-end on MySQL)

1. `POST /api/v1/auth/login` (`admin@liquidityhub.com` / `Admin@123`) → token → **Authorize** in Swagger.
2. Create entity-owned **bank account** → record a **daily position** (watch closing balance auto-computed).
3. **Placement** maker-checker: analyst creates → admin self-approve **blocked (422)** → manager approves → `ACTIVE`.
4. **Cash pool + sweep**: header + member accounts, member target balance, run sweep → surplus moves to header, money conserved.
5. **Payment** lifecycle: create → authorise → execute (debits the paying position).
6. Inspect **audit trail** and **notifications** — every action recorded; alerts auto-raised.

Run: `./mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"` → `http://localhost:8081/swagger-ui.html`.
(Local throwaway mode: add `"-Dspring-boot.run.profiles=local"` for in-memory H2.)

## 7. Known gaps & honest answers (be transparent if asked)

These are real code/spec deltas surfaced while documenting — knowing them is better than being caught out:

- **Self-registration is public** (`POST /api/v1/auth/register`) and lets the caller choose their role → privilege-escalation risk; in production it should be admin-only or default to a low-privilege role.
- **No JWT revocation/refresh** — a token is valid until it expires (24h); logout is client-side only.
- **Signatory removal** is a soft `PUT /accounts/signatories/{id}/revoke` (returns 200), not a `DELETE`/204.
- **`updatePosition`** reuses the `POSITION_CREATED` audit action (no separate `POSITION_UPDATED`).
- **`PLACEMENT_MATURED`** audit action and the placement/rollover **`CANCELLED`** states exist but aren't currently written by any code path.
- **Pool `updateMember`** audits as `MEMBER_ADDED` (no `MEMBER_UPDATED` constant).
- **Position summary / per-currency maps** sum amounts per currency but do **not** FX-convert to a single base currency (FX conversion is out of Phase-1 scope).
- **Reference generators** (`PAY-…`, `ICL-…`, `TR-…`) use a count-based sequence — fine for single-instance, not safe under high concurrency.
- **Scheduled jobs** use real cron times (e.g. 18:00); to demo one firing, temporarily set its cron to every minute and revert.
- **"Netting settlements"** appears in the project PDF prose but has **no entity/table** — it was not a build item.
- **Entity-scoping** applies to transactional data + dashboard/idle-cash; some aggregate analytics (placement ladder, pool utilisation) and the dashboard's `pendingPaymentCount` are group-level views.

## 8. Out of scope (per the project PDF — Phase 2)

Bank statement import (MT940/CAMT), ERP payment integration, live FX rate feeds, email/SMS delivery (notifications are in-app only), real-time hedging/derivatives, and the Angular/React **frontend** (this repo is the backend/REST API only).

---

*Generated as living documentation. Keep each module doc in sync with its code as the project evolves.*
