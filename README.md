# LiquidityHub — Corporate Cash & Liquidity Management Platform

A production-grade, monolithic Spring Boot backend for corporate treasury: entity &
account management, daily cash positions, cash pooling with automated sweeps,
treasury placements, payments, intercompany loans, analytics and reporting — all
under JWT authentication, role-based access control, maker-checker controls and a
full audit trail.

## Technology Stack

| Concern        | Technology                                   |
|----------------|----------------------------------------------|
| Language       | Java 21                                       |
| Framework      | Spring Boot 3.3 (Web, Data JPA, Security 6)   |
| ORM            | Hibernate / Spring Data JPA                   |
| Database       | MySQL 8 (`DECIMAL(19,4)` money, `IDENTITY` keys) |
| Auth           | JWT (jjwt 0.12.x), BCrypt, RBAC `@PreAuthorize` |
| API docs       | Springdoc OpenAPI 3 / Swagger UI              |
| Build          | Maven                                         |
| Testing        | JUnit 5, Mockito                              |
| Packaging      | Docker, Docker Compose                        |

## Architecture

Strict layered MVC + service-repository:

```
controller  -> REST endpoints, HTTP mapping, validation only
service      -> all business logic, @Transactional boundaries
repository   -> Spring Data JPA interfaces
entity       -> JPA entities (extend BaseEntity for timestamps)
dto          -> request/response objects (entities never exposed)
mapper       -> entity <-> DTO conversion
exception    -> custom exceptions + GlobalExceptionHandler
security     -> JWT filter, UserDetailsService, SecurityConfig
config       -> application beans (Async, OpenAPI, DataInitializer)
audit        -> immutable AuditLog + async AuditService
util         -> Money, Interest, Json, Reference, Security helpers
validator    -> reusable business validators (maker-checker)
constants    -> AppConstants, AuditAction
```

Every response is wrapped in `ApiResponse<T>` (`{ success, message, data, timestamp }`);
errors are translated centrally by `GlobalExceptionHandler` into a structured payload
without leaking stack traces.

## Running

### Option A — Docker Compose (recommended)

```bash
docker compose up --build
```

This starts MySQL 8 and the application. The API is available at
`http://localhost:8080`.

### Option B — Local Maven

Requires Java 21 and a running MySQL 8 on `localhost:3306` (credentials `root`/`root`,
database `liquidityhub` is created automatically).

```bash
mvn clean package
mvn spring-boot:run
```

### Default administrator

On first start, `DataInitializer` seeds a root corporate entity and an administrator
(only when the user table is empty):

```
email    : admin@liquidityhub.com
password : Admin@123
```

## API Documentation

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

Authenticate via `POST /api/v1/auth/login`, then supply `Authorization: Bearer <token>`.

## Modules & Base Paths

| Module                | Base path                     |
|-----------------------|-------------------------------|
| Authentication        | `/api/v1/auth`                |
| Users                 | `/api/v1/users`               |
| Corporate Entities    | `/api/v1/entities`            |
| Bank Accounts         | `/api/v1/accounts`            |
| Cash Positions        | `/api/v1/positions`           |
| Cash Reports          | `/api/v1/reports/cash`        |
| Cash Pools            | `/api/v1/pools`               |
| Placements            | `/api/v1/placements`          |
| Payments              | `/api/v1/payments`            |
| Intercompany Loans    | `/api/v1/ic-loans`            |
| Analytics             | `/api/v1/analytics`           |
| Treasury Reports      | `/api/v1/reports/treasury`    |
| Notifications         | `/api/v1/notifications`       |
| Audit                 | `/api/v1/audit`               |

## Roles

`TREASURY_ADMIN`, `TREASURY_MANAGER`, `TREASURY_ANALYST`, `CASH_OPS`,
`IC_LOAN_OFFICER`, `FINANCE_CONTROLLER` — enforced via method-level `@PreAuthorize`.

## Key Domain Controls

- **Maker-checker** — the creator of a placement / payment / loan cannot approve it.
- **Computed money** — closing balances, expected interest, net positions and accruals
  are always derived server-side (never accepted from a request).
- **Soft state** — financial records are never physically deleted; status transitions
  are validated by an explicit state machine.
- **Audit** — every write is recorded asynchronously to an immutable audit log.

## Testing

```bash
mvn test
```

Unit tests cover the financial utilities (interest day-count conventions, money
scaling, reference generation), the maker-checker validator, and the core service
business rules (placement lifecycle, payment state machine, loan repayment guards).
