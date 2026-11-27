# Module 2.1 — Identity & Access Management

LiquidityHub corporate-treasury backend — Spring Boot 3.3 / Java 21

This module covers authentication, role-based access control (RBAC), stateless JWT sessions, entity-scoped (multi-tenant) access, and the immutable audit trail. Everything below is grounded directly in the source under `src/main/java/com/liquidityhub/`.

---

## 1. Purpose & business context

LiquidityHub is a corporate-treasury platform used by treasury staff to manage corporate entities, bank accounts, cash positions, pools, intercompany loans and payments across a group of legal entities. Because the platform touches money movement and sensitive financial data, identity and access control is a first-class concern:

- Every actor is a **`User`** with exactly one functional **role** (`UserRole`) and a lifecycle **status** (`UserStatus`).
- Most users are tied to a single **corporate entity** (`User.entity`), which scopes the data they can see/touch. A subset of "group-level" roles see across all entities.
- All security-relevant actions are written to an **immutable audit trail** (`AuditLog`) so changes can be reconstructed and attributed.

### The 6 roles (`entity/enums/UserRole.java`)

| Role | Typical responsibility | Scope |
|------|------------------------|-------|
| `TREASURY_ANALYST` | Day-to-day analysis, position entry | Entity-scoped |
| `TREASURY_MANAGER` | Oversight / approvals (checker) | Group-level |
| `CASH_OPS` | Cash operations execution | Entity-scoped |
| `IC_LOAN_OFFICER` | Intercompany loan origination | Entity-scoped |
| `FINANCE_CONTROLLER` | Controls, reporting, audit review | Group-level |
| `TREASURY_ADMIN` | Platform administration (user mgmt) | Group-level |

### Separation of duties

The role split supports separation of duties / **maker-checker**: the user who *creates* a financial action (maker, e.g. `TREASURY_ANALYST`, `CASH_OPS`, `IC_LOAN_OFFICER`) is generally different from the one who *approves* it (checker, e.g. `TREASURY_MANAGER`). Within this IAM module specifically:

- **User administration** is reserved for `TREASURY_ADMIN`.
- **Audit review** is reserved for `TREASURY_ADMIN` and `FINANCE_CONTROLLER` — i.e. those who govern controls, not those who perform the operational transactions, so the audit reader is segregated from the audited actor.

> Note: maker-checker for financial transactions (payments, loans, placements) is enforced in other modules; this module provides the identity, role and audit primitives those modules build on. The exception type `MakerCheckerViolationException` exists in the codebase for that purpose.

---

## 2. Domain theory

### Authentication vs Authorization
- **Authentication** ("who are you?") — proving identity. Here it is username/password (email + password) verified against a BCrypt hash, after which a signed JWT is issued. Implemented via Spring's `AuthenticationManager` + `CustomUserDetailsService`.
- **Authorization** ("what may you do?") — deciding whether the proven identity may perform an action. Here it is RBAC via `@PreAuthorize` method security plus entity-scoping via `EntityAccessGuard`.

### What JWT is and why stateless
A **JWT (JSON Web Token)** is a compact, signed token of three Base64URL parts: `header.payload.signature`. The payload carries *claims* (subject, role, user id, issued-at, expiry). LiquidityHub signs with **HS256** (HMAC-SHA-256) using a shared secret (`jwt.secret`). Because the token is self-contained and signed, the server can verify it without any server-side session store — this is **stateless** authentication (`SessionCreationPolicy.STATELESS`). Benefits: horizontal scalability (no sticky sessions / shared session DB), and each request is independently verifiable. Trade-off: tokens cannot be trivially revoked before expiry (mitigated here by a short-ish 24h TTL and per-request re-validation of user status — see §3).

### RBAC (Role-Based Access Control)
Permissions are attached to **roles**, not individual users. A user's single `UserRole` is mapped to a Spring authority `ROLE_<NAME>` (`CustomUserDetails.getAuthorities()` prepends `AppConstants.ROLE_PREFIX = "ROLE_"`). Endpoints declare required roles with `@PreAuthorize("hasRole(...)")` / `hasAnyRole(...)`, evaluated by `@EnableMethodSecurity`.

### Entity-scoped access (multi-tenancy)
On top of RBAC, data visibility is partitioned by corporate entity. A user carries an `entityId` (from `User.entity`). **Group-level roles** (`TREASURY_ADMIN`, `TREASURY_MANAGER`, `FINANCE_CONTROLLER`) see all entities; everyone else is restricted to their own entity. `EntityAccessGuard` centralises this rule.

### Maker-checker
A control where one user proposes/creates and a different user authorises. The role taxonomy and audit trail in this module are the foundation; the actual two-person enforcement lives in the financial modules.

### Audit trails
An append-only record of who did what, when, from where and with what outcome. LiquidityHub models this as the **immutable** `AuditLog` entity, written **asynchronously** so auditing never slows or breaks the primary request, with failures isolated (logged, never propagated).

---

## 3. End-to-end auth flow

### Step 1 — Login (`POST /api/v1/auth/login`, public)
1. `AuthController.login` receives a validated `LoginRequest` (email + password).
2. `AuthServiceImpl.login` builds a `UsernamePasswordAuthenticationToken(email, password)` and calls `authenticationManager.authenticate(...)`.
3. The manager delegates to `CustomUserDetailsService.loadUserByUsername(email)` which loads the `User` by email and **rejects any non-`ACTIVE` account** (throws `UsernameNotFoundException`). The raw password is then matched against the stored BCrypt hash by the `BCryptPasswordEncoder` `PasswordEncoder` bean.
4. On success, the authenticated principal is a `CustomUserDetails`. `JwtTokenProvider.generateToken(userDetails)` issues a JWT.
5. A `USER_LOGIN` audit record is written (async). A `LoginResponse` is returned: `token`, `userId`, `name`, `role`, `expiresAt`.

### Step 2 — Token issued (claims & signing)
`JwtTokenProvider.generateToken` produces an HS256-signed JWT carrying:

| Claim | Source | Notes |
|-------|--------|-------|
| `sub` (subject) | `userDetails.getUsername()` = email | identity used to reload the user |
| `role` (`CLAIM_ROLE`) | `userDetails.getRole().name()` | e.g. `TREASURY_ADMIN` (no `ROLE_` prefix in the claim) |
| `userId` (`CLAIM_USER_ID`) | `String.valueOf(userDetails.getUserId())` | stored as a string |
| `iat` (issued-at) | `new Date()` | |
| `exp` (expiration) | `now + jwt.expiration` | `jwt.expiration=86400000` ms = **24 hours** |

Signing: `Keys.hmacShaKeyFor(secret.getBytes(UTF-8))` derives a `SecretKey` from `jwt.secret`; `.signWith(secretKey)` with a 256-bit+ key selects **HS256**. The configured secret is 256+ bits long (required for HS256).

### Step 3 — Subsequent request → `JwtAuthenticationFilter`
1. `JwtAuthenticationFilter` (a `OncePerRequestFilter`) runs on every request. `resolveToken` reads the `Authorization` header and strips the `Bearer ` prefix.
2. If a token is present **and** `jwtTokenProvider.validateToken(token)` returns true **and** the `SecurityContext` is currently empty:
   - `extractEmail(token)` → reload via `userDetailsService.loadUserByUsername(email)` (this re-checks the user is still `ACTIVE`/exists on every request — a key revocation mitigation).
   - Build a `UsernamePasswordAuthenticationToken(userDetails, null, authorities)`, attach request details, and set it on `SecurityContextHolder`.
   - Any exception clears the context (fail-closed).
3. `validateToken` returns false for an expired/tampered/malformed token (catches `JwtException`/`IllegalArgumentException`); the filter then simply doesn't authenticate and the chain proceeds unauthenticated.

### Step 4 — `SecurityContext` → `@PreAuthorize`
With the authentication populated, the request reaches the controller. `@EnableMethodSecurity` causes `@PreAuthorize` expressions to be evaluated against the principal's authorities (and SpEL like `#id == authentication.principal.userId`). If the check fails → `CustomAccessDeniedHandler` (403). If no authentication was set and the endpoint is protected → `JwtAuthenticationEntryPoint` (401).

---

## 4. Data model

### `User` (`entity/User.java`, extends `BaseEntity`)
`@Entity @Table(name="users")`.

| Field | Column | Type / constraints |
|-------|--------|--------------------|
| `userId` | `user_id` | PK, `IDENTITY` |
| `name` | `name` | `nullable=false, length=150` |
| `email` | `email` | `nullable=false, unique=true, length=255` (login identity) |
| `password` | `password` | `nullable=false, length=255` — **BCrypt hash**, never returned |
| `role` | `role` | `@Enumerated(STRING)`, `nullable=false, length=30`, `UserRole` |
| `phone` | `phone` | `length=30`, nullable |
| `entity` | `entity_id` | `@ManyToOne(LAZY)` → `CorporateEntity` (nullable FK; scoping anchor) |
| `status` | `status` | `@Enumerated(STRING)`, `nullable=false, length=20`, `UserStatus` |

From `BaseEntity`: `createdAt` (`nullable=false, updatable=false`) and `updatedAt` (`nullable=false`), set by `@PrePersist`/`@PreUpdate`.

The password is enum/STRING-stored as a BCrypt hash and is **never** present on any response DTO — `UserResponse` and `LoginResponse` have no password field, and the hand-written `UserMapper` never copies it (see §7/§8).

### `AuditLog` (`audit/AuditLog.java`)
`@Entity @Table(name="audit_logs")`. **Deliberately does not extend `BaseEntity`** — audit rows are write-once, so there is **no `updatedAt`** column.

| Field | Column | Notes |
|-------|--------|-------|
| `auditId` | `audit_id` | PK, `IDENTITY` |
| `userId` | `user_id` | `nullable=false` — acting user |
| `userEmail` | `user_email` | `length=255` — email snapshot at action time |
| `action` | `action` | `nullable=false, length=100` — an `AuditAction` constant |
| `entityType` | `entity_type` | `nullable=false, length=100` — domain type affected (e.g. `"USER"`) |
| `recordId` | `record_id` | id of affected record (nullable) |
| `oldValue` | `old_value` | `TEXT` — JSON snapshot before (nullable) |
| `newValue` | `new_value` | `TEXT` — JSON snapshot after (nullable) |
| `ipAddress` | `ip_address` | `length=50` — originating client IP |
| `outcome` | `outcome` | `nullable=false, length=20` — `SUCCESS`/`FAILURE` |
| `createdAt` | `created_at` | `nullable=false, updatable=false`, set by its own `@PrePersist` |

Immutability is structural: only `createdAt` timestamping, no update callback, no `updatedAt`, and there is no service path that updates an existing audit row (writes go through `AuditServiceImpl.log` which only `save`s new rows; reads are separate via `AuditQueryService`). Writes are **async** (see §13).

---

## 5. Enumerations

### `UserRole` (6 values)
`TREASURY_ANALYST`, `TREASURY_MANAGER`, `CASH_OPS`, `IC_LOAN_OFFICER`, `FINANCE_CONTROLLER`, `TREASURY_ADMIN`. Persisted as STRING. Surfaced as authority `ROLE_<name>`.

### `UserStatus`
`ACTIVE`, `INACTIVE`, `LOCKED`. Drives both login eligibility and Spring `UserDetails` flags:
- `isEnabled()` → `status == ACTIVE`
- `isAccountNonLocked()` → `status != LOCKED`
- `CustomUserDetailsService` additionally hard-blocks any non-`ACTIVE` user at lookup time, so both `INACTIVE` and `LOCKED` users are denied authentication.

---

## 6. Repository layer

### `UserRepository extends JpaRepository<User, Long>`
- `Optional<User> findByEmail(String email)` — used by login/userdetails lookup and by `AuthServiceImpl` to re-fetch the user for the `LoginResponse`.
- `boolean existsByEmail(String email)` — duplicate-email guard in `register`.

### `AuditLogRepository extends JpaRepository<AuditLog, Long>`
- `Page<AuditLog> findByEntityTypeAndRecordId(String entityType, Long recordId, Pageable)` — per-record audit history.
- `Page<AuditLog> findByUserId(Long userId, Pageable)` — per-user history (defined; not currently wired to a controller endpoint).
- Inherited `findAll(Pageable)` powers the "all audit logs" query.

---

## 7. DTOs

### Requests
- **`LoginRequest`** — `email` (`@NotBlank`, `@Email`), `password` (`@NotBlank`).
- **`RegisterRequest`** — `name` (`@NotBlank`, `@Size max 150`), `email` (`@NotBlank`, `@Email`, `@Size max 255`), `password` (`@NotBlank`, `@Size min 8 max 100`), `role` (`@NotNull`, `UserRole`), `phone` (`@Size max 30`, optional), `entityId` (optional `Long`).
- **`UpdateUserRequest`** — `name` (`@NotBlank`, `@Size max 150`), `role` (`@NotNull`), `phone` (`@Size max 30`), `entityId` (optional). Note: it cannot change email, password or status — status changes go through dedicated activate/deactivate/lock endpoints.

### Responses
- **`UserResponse`** — `userId`, `name`, `email`, `role`, `phone`, `entityId`, `entityName`, `status`, `createdAt`, `updatedAt`. **No password field** (password hash is structurally excluded from the API surface).
- **`LoginResponse`** — `token`, `userId`, `name`, `role`, `expiresAt`. (Email is not returned; `name` and `role` are.)
- **`AuditResponse`** — mirrors `AuditLog`: `auditId`, `userId`, `userEmail`, `action`, `entityType`, `recordId`, `oldValue`, `newValue`, `ipAddress`, `outcome`, `createdAt`.

All endpoints wrap payloads in `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`, `@JsonInclude(NON_NULL)`). Errors use `ErrorResponse` (`success=false`, `message`, optional `errors` list, `timestamp`).

---

## 8. Mappers

Both are **hand-written `@Component` mappers** (not MapStruct/generated) to keep entity→DTO projection explicit and avoid accidental field exposure.

- **`UserMapper.toResponse(User)`** — null-safe; copies the safe subset of fields and flattens the related `CorporateEntity` into `entityId` + `entityName`. Crucially it never references `password`, guaranteeing the hash stays out of responses.
- **`AuditMapper.toResponse(AuditLog)`** — null-safe; one-to-one copy of audit fields into `AuditResponse`.

---

## 9. Service layer logic

### `AuthServiceImpl`
**`login(LoginRequest)`** (not `@Transactional`):
1. `authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, password))` — performs credential verification (BCrypt match) and status checks via `CustomUserDetailsService`.
2. Cast principal to `CustomUserDetails`; `jwtTokenProvider.generateToken(...)`.
3. Re-fetch `User` via `findByEmail` (to obtain `name`) — `ResourceNotFoundException` if missing.
4. Async `auditService.log(... USER_LOGIN, "USER", userId, ... clientIp, OUTCOME_SUCCESS)`.
5. Return `LoginResponse` with `expiresAt = jwtTokenProvider.extractExpiration(token)`.

**`register(RegisterRequest)`** (`@Transactional`):
1. **Duplicate-email guard**: `if (userRepository.existsByEmail(email)) throw new DuplicateResourceException("User","email",email)`.
2. `resolveEntity(entityId)` — null if not provided, else load `CorporateEntity` or `ResourceNotFoundException`.
3. Build `User` with `passwordEncoder.encode(rawPassword)` (**BCrypt**) and `status = ACTIVE`.
4. `save`, async audit `USER_CREATED`, return `userMapper.toResponse(saved)`.

### `UserServiceImpl` (all admin ops `@Transactional`; reads `readOnly`)
- `getAllUsers(Pageable)` → `findAll(pageable).map(toResponse)`.
- `getUserById(Long)` → load-or-`ResourceNotFoundException`, map.
- `updateUser(Long, UpdateUserRequest)` → load, set name/role/phone/entity, save, audit `USER_UPDATED`.
- `activateUser` / `deactivateUser` / `lockUser` → `changeStatus(...)` sets `ACTIVE`/`INACTIVE`/`LOCKED`, saves, audits `USER_ACTIVATED` / `USER_DEACTIVATED` / `USER_LOCKED`.
- Audit helper `recordAudit` uses `SecurityUtil` to capture the **current** acting admin's id/email and the client IP, with `entityType="USER"`, `outcome=SUCCESS` (via `logSuccess`).

### `AuditQueryServiceImpl` (`@Transactional(readOnly=true)`)
- `getAllAuditLogs(Pageable)` → `findAll(...).map(toResponse)`.
- `getAuditLogsForEntity(type, recordId, Pageable)` → `findByEntityTypeAndRecordId(...).map(toResponse)`.
Read-only; it never mutates audit rows, reinforcing immutability.

---

## 10. Security components in depth

### `SecurityConfig` (`@Configuration @EnableMethodSecurity`)
- **CSRF disabled** (`csrf.disable`) — safe because the API is token-based (no cookie-based session to forge).
- **Stateless** sessions: `SessionCreationPolicy.STATELESS` — no `HttpSession` is created/used.
- **Public endpoints**: `POST /api/v1/auth/login`, `POST /api/v1/auth/register`, and `PUBLIC_ENDPOINTS` = `/api/v1/auth/**`, `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**`. Everything else `anyRequest().authenticated()`.
- **Filter ordering**: `addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)` — the JWT filter runs before the standard username/password filter so the `SecurityContext` is populated from the token first.
- **Exception handling**: `authenticationEntryPoint = JwtAuthenticationEntryPoint` (401), `accessDeniedHandler = CustomAccessDeniedHandler` (403).
- **Beans**: `PasswordEncoder` = `BCryptPasswordEncoder`; `AuthenticationManager` from `AuthenticationConfiguration`.

### `CustomUserDetails` / `CustomUserDetailsService`
- `CustomUserDetails` adapts the domain `User` to Spring's `UserDetails`. It exposes `userId`, `role`, `entityId` (used by `@PreAuthorize` SpEL and `SecurityUtil`/`EntityAccessGuard`). `getUsername()` = email; `getAuthorities()` = single `ROLE_<role>`. Status flags map to `UserStatus` as in §5.
- `CustomUserDetailsService.loadUserByUsername(email)` loads by email (`@Transactional(readOnly=true)`), throws `UsernameNotFoundException` if absent, and **rejects any non-`ACTIVE`** user — blocking `INACTIVE` and `LOCKED` accounts at every authentication point (login and per-request token re-validation).

### `JwtTokenProvider` methods
- Constructor: derives `SecretKey` from `jwt.secret`, stores `jwt.expiration` ms.
- `generateToken(CustomUserDetails)` — builds the signed token (claims per §3).
- `validateToken(token)` — parse+verify; returns false on `JwtException`/`IllegalArgumentException` (covers expired, bad signature, malformed).
- `extractEmail` / `extractRole` / `extractUserId` / `extractExpiration` — read claims from a verified token.
- `parseClaims` — `Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token).getPayload()` (signature is verified here).

### `JwtAuthenticationFilter`
Per §3: resolves Bearer token, validates, reloads user, sets authentication; fail-closed on error; delegates down the chain regardless (unauthenticated requests are rejected later by the entry point).

### `EntityAccessGuard`
Final utility class enforcing entity scoping on top of RBAC.
- `GROUP_LEVEL_ROLES = {TREASURY_ADMIN, TREASURY_MANAGER, FINANCE_CONTROLLER}`.
- `isGroupLevel()` — true if no current user (defensive null → treated as group-level/no restriction) or the current role is group-level.
- `scopedEntityId()` — returns `null` for group-level users (meaning "no filter / all entities"), otherwise the current user's `entityId` (so queries can be filtered to one entity).
- `assertCanAccessEntity(Long entityId)` — group-level passes unconditionally; otherwise throws `UnauthorizedOperationException` unless the user's own `entityId` equals the requested one (also throws if the scoped user has no entity).

### `SecurityUtil`
Final utility resolving the current principal/request: `getCurrentUser` (instanceof `CustomUserDetails`), `getCurrentUserId`, `getCurrentUserEmail`, `getCurrentUserEntityId`, and `getClientIp` (prefers first `X-Forwarded-For` hop, else `getRemoteAddr()`).

---

## 11. Controller endpoints

### `/api/v1/auth` (`AuthController`) — public
| Method | Path | @PreAuthorize | Request | Response | Status |
|--------|------|---------------|---------|----------|--------|
| POST | `/api/v1/auth/login` | none (permitAll) | `LoginRequest` | `ApiResponse<LoginResponse>` | 200 |
| POST | `/api/v1/auth/register` | none (permitAll) | `RegisterRequest` | `ApiResponse<UserResponse>` | 201 Created |

### `/api/v1/users` (`UserController`)
| Method | Path | @PreAuthorize | Request | Response | Status |
|--------|------|---------------|---------|----------|--------|
| GET | `/api/v1/users` | `hasRole('TREASURY_ADMIN')` | `Pageable` (default size 10) | `ApiResponse<Page<UserResponse>>` | 200 |
| GET | `/api/v1/users/{id}` | `hasRole('TREASURY_ADMIN') or #id == authentication.principal.userId` | path `id` | `ApiResponse<UserResponse>` | 200 |
| PUT | `/api/v1/users/{id}` | `hasRole('TREASURY_ADMIN')` | `UpdateUserRequest` | `ApiResponse<UserResponse>` | 200 |
| PUT | `/api/v1/users/{id}/activate` | `hasRole('TREASURY_ADMIN')` | path `id` | `ApiResponse<Void>` | 200 |
| PUT | `/api/v1/users/{id}/deactivate` | `hasRole('TREASURY_ADMIN')` | path `id` | `ApiResponse<Void>` | 200 |
| PUT | `/api/v1/users/{id}/lock` | `hasRole('TREASURY_ADMIN')` | path `id` | `ApiResponse<Void>` | 200 |

### `/api/v1/audit` (`AuditController`)
| Method | Path | @PreAuthorize | Request | Response | Status |
|--------|------|---------------|---------|----------|--------|
| GET | `/api/v1/audit` | `hasAnyRole('TREASURY_ADMIN','FINANCE_CONTROLLER')` | `Pageable` | `ApiResponse<Page<AuditResponse>>` | 200 |
| GET | `/api/v1/audit/entity/{type}/{id}` | `hasAnyRole('TREASURY_ADMIN','FINANCE_CONTROLLER')` | path `type`,`id` | `ApiResponse<Page<AuditResponse>>` | 200 |

---

## 12. RBAC matrix + entity-scoping rules

### RBAC matrix (within this IAM module)
| Endpoint | ANALYST | MANAGER | CASH_OPS | IC_LOAN | CONTROLLER | ADMIN |
|----------|:-------:|:-------:|:--------:|:-------:|:----------:|:-----:|
| `POST /auth/login` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ (public) |
| `POST /auth/register` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ (public) |
| `GET /users` | ✗ | ✗ | ✗ | ✗ | ✗ | ✓ |
| `GET /users/{id}` | self only | self only | self only | self only | self only | ✓ (any) |
| `PUT /users/{id}` | ✗ | ✗ | ✗ | ✗ | ✗ | ✓ |
| `PUT /users/{id}/activate\|deactivate\|lock` | ✗ | ✗ | ✗ | ✗ | ✗ | ✓ |
| `GET /audit`, `GET /audit/entity/...` | ✗ | ✗ | ✗ | ✗ | ✓ | ✓ |

"self only" = allowed only when `#id == authentication.principal.userId`.

### Entity-scoping rules (`EntityAccessGuard`)
- **Group-level** (`TREASURY_ADMIN`, `TREASURY_MANAGER`, `FINANCE_CONTROLLER`): no entity restriction (`scopedEntityId()` → `null`, `assertCanAccessEntity` always passes).
- **Entity-scoped** (`TREASURY_ANALYST`, `CASH_OPS`, `IC_LOAN_OFFICER`): restricted to their own `entityId`; cross-entity access throws `UnauthorizedOperationException`.
- This guard is the shared primitive consumed by the financial/data modules; within IAM, user/audit endpoints are gated purely by role (admin/controller), so cross-entity scoping is not separately applied there.

---

## 13. Cross-cutting

### `AuditAction` constants emitted by this module
String constants (in `constants/AuditAction.java`) — deliberately **not an enum**, so new actions can be added without schema/enum migration. Emitted within IAM:
- `USER_LOGIN` — on successful login (`AuthServiceImpl.login`).
- `USER_CREATED` — on registration (`AuthServiceImpl.register`).
- `USER_UPDATED` — on profile update (`UserServiceImpl.updateUser`).
- `USER_ACTIVATED` / `USER_DEACTIVATED` / `USER_LOCKED` — on status changes.
- `USER_LOGOUT` is defined but not currently emitted (stateless JWT has no server-side logout).

### How audit is async & failure-isolated
- `AsyncConfig` (`@EnableAsync @EnableScheduling`) defines a **bounded** `taskExecutor` (core 2, max 5, queue 100, prefix `async-`), explicitly named `taskExecutor` so `@Async` doesn't fall back to an unbounded executor.
- `AuditServiceImpl.log(...)` is `@Async @Transactional` — it runs on the async pool, off the request thread, so auditing never blocks or slows the caller.
- It wraps the build+`save` in try/catch: on any exception it logs an error (`log.error`) and **swallows it** — auditing failure never propagates to or fails the business operation. `logSuccess(...)` is a convenience overload delegating to `log(...)` with null value snapshots and `OUTCOME_SUCCESS`.
- Outcome constants come from `AppConstants.OUTCOME_SUCCESS` / `OUTCOME_FAILURE`.

---

## 14. Complete file inventory (by layer)

**Entity / enums**
- `entity/User.java`, `entity/BaseEntity.java`, `entity/CorporateEntity.java`
- `entity/enums/UserRole.java`, `entity/enums/UserStatus.java`
- `audit/AuditLog.java`

**Repository**
- `repository/UserRepository.java`, `repository/AuditLogRepository.java`

**DTO — request**
- `dto/request/LoginRequest.java`, `RegisterRequest.java`, `UpdateUserRequest.java`

**DTO — response**
- `dto/response/UserResponse.java`, `LoginResponse.java`, `AuditResponse.java`, `ApiResponse.java`, `ErrorResponse.java`

**Mapper**
- `mapper/UserMapper.java`, `mapper/AuditMapper.java`

**Service (interfaces)**
- `service/AuthService.java`, `service/UserService.java`, `service/AuditQueryService.java`, `audit/AuditService.java`

**Service (impl)**
- `service/impl/AuthServiceImpl.java`, `service/impl/UserServiceImpl.java`, `service/impl/AuditQueryServiceImpl.java`, `audit/AuditServiceImpl.java`

**Security**
- `security/CustomUserDetails.java`, `security/CustomUserDetailsService.java`
- `security/JwtTokenProvider.java`, `security/JwtAuthenticationFilter.java`
- `security/JwtAuthenticationEntryPoint.java`, `security/CustomAccessDeniedHandler.java`
- `security/SecurityConfig.java`, `security/EntityAccessGuard.java`

**Util / constants / config**
- `util/SecurityUtil.java`, `constants/AppConstants.java`, `constants/AuditAction.java`
- `config/AsyncConfig.java`, `config/DataInitializer.java`

**Controller**
- `controller/AuthController.java`, `controller/UserController.java`, `controller/AuditController.java`

---

## 15. Evaluator Q&A

**Q1. Why BCrypt for passwords?**
BCrypt is an adaptive, salted one-way hash designed to be deliberately slow, resisting brute-force and rainbow-table attacks. The `PasswordEncoder` bean is `BCryptPasswordEncoder`; `register` stores `passwordEncoder.encode(rawPassword)`, and authentication compares via the same encoder. Salting is built-in so identical passwords yield different hashes.

**Q2. How is the password hash kept out of API responses?**
Structurally. The hash lives only on `User.password`. No response DTO (`UserResponse`, `LoginResponse`) declares a password field, and the hand-written `UserMapper.toResponse` never reads `getPassword()`. There is no serialization path from the entity to the client, so the hash cannot leak.

**Q3. Why stateless JWT instead of server sessions?**
The token is self-contained and signed, so each request is independently verifiable without a session store. This enables horizontal scaling (no sticky sessions / shared session DB) and matches `SessionCreationPolicy.STATELESS`. CSRF can be safely disabled because there's no auth cookie to forge.

**Q4. What exactly does the JWT carry and how is it signed?**
Claims: `sub` = email, `role` = role name, `userId` (string), `iat`, `exp`. Signed with HS256 via an HMAC key derived from `jwt.secret` (`Keys.hmacShaKeyFor`). The secret is 256+ bits as HS256 requires. Expiry = `jwt.expiration` = 86,400,000 ms = 24h.

**Q5. What happens if the token is expired or invalid?**
`JwtTokenProvider.validateToken` parses with `verifyWith(secretKey)`; expiry, bad signature or malformed token throw `JwtException`/`IllegalArgumentException`, caught and turned into `false`. The filter then doesn't authenticate. When the request hits a protected endpoint with no authentication, `JwtAuthenticationEntryPoint` returns a structured **401**.

**Q6. How is RBAC enforced at the method level?**
`@EnableMethodSecurity` in `SecurityConfig` activates `@PreAuthorize`. Each controller method declares `hasRole(...)`/`hasAnyRole(...)`. Spring matches against the principal's authorities, which is `ROLE_<role>` produced by `CustomUserDetails.getAuthorities()` (note `hasRole('X')` auto-prepends `ROLE_`, matching the `ROLE_` prefix added by the authority).

**Q7. Difference between 401 and 403 here?**
**401 Unauthorized** (`JwtAuthenticationEntryPoint`) = not authenticated (no/invalid token) reaching a protected endpoint. **403 Forbidden** (`CustomAccessDeniedHandler`) = authenticated but lacking the required role/authority. Both return JSON `ErrorResponse`, never a redirect.

**Q8. How does entity-scoping work and who bypasses it?**
`EntityAccessGuard` defines group-level roles (`TREASURY_ADMIN`, `TREASURY_MANAGER`, `FINANCE_CONTROLLER`) that bypass scoping. Other roles are restricted to their own `entityId`: `scopedEntityId()` returns their entity for query filtering, and `assertCanAccessEntity(entityId)` throws `UnauthorizedOperationException` on a cross-entity attempt.

**Q9. Why is audit `@Async`, and what if it fails?**
`@Async` runs auditing on a bounded background pool (`AsyncConfig.taskExecutor`) so it never blocks/slows the request thread. `AuditServiceImpl.log` wraps everything in try/catch: a persistence failure is logged via `log.error` and swallowed, so audit failure never breaks the business operation (failure-isolated).

**Q10. How does login actually authenticate the user?**
`AuthServiceImpl.login` hands `(email, password)` to `authenticationManager.authenticate(...)`. The manager uses `CustomUserDetailsService.loadUserByUsername` to fetch the user and the `BCryptPasswordEncoder` to match the password against the stored hash. Only on success is a JWT generated.

**Q11. What do `UserDetails` and `UserDetailsService` do?**
`UserDetails` (`CustomUserDetails`) is Spring Security's view of a principal — username (email), password hash, authorities, and account-state flags. `UserDetailsService` (`CustomUserDetailsService`) loads a `UserDetails` by username (email) for the authentication provider; here it also enforces that the account is `ACTIVE`.

**Q12. How is a locked or inactive user blocked from logging in?**
Two layers. (1) `CustomUserDetailsService.loadUserByUsername` throws `UsernameNotFoundException` for any non-`ACTIVE` user (covers both `LOCKED` and `INACTIVE`). (2) `CustomUserDetails` flags: `isEnabled()` is false unless `ACTIVE`, `isAccountNonLocked()` false when `LOCKED`. Because the filter reloads the user on every request, deactivating/locking a user invalidates their existing token on the next call.

**Q13. Can an existing JWT still be used after a user is locked?**
Not for long. The token signature stays valid until expiry, but `JwtAuthenticationFilter` reloads the user via `loadUserByUsername` on every request, which now throws for the non-`ACTIVE` user; the filter clears the context, and the request is rejected (401). This is the practical revocation mechanism for stateless tokens.

**Q14. Why isn't there a logout endpoint, despite `USER_LOGOUT` existing?**
With stateless JWT there is no server-side session to invalidate, so logout is a client-side concern (discard the token). The `USER_LOGOUT` constant exists for completeness/future server-side token denylisting but is not emitted in current code.

**Q15. How is the acting user captured for audit on admin operations?**
`UserServiceImpl.recordAudit` reads the current principal via `SecurityUtil.getCurrentUserId()`/`getCurrentUserEmail()` (populated by the JWT filter into the `SecurityContext`) plus `getClientIp()`. So even though the *target* is the affected user id, the *actor* recorded is the authenticated admin.

**Q16. Why does `AuditLog` not extend `BaseEntity`?**
Audit rows are write-once. `BaseEntity` brings `updatedAt` + a `@PreUpdate` callback, which would imply mutability. `AuditLog` instead has only `createdAt` with its own `@PrePersist`, expressing immutability at the schema level.

**Q17. Why store `userEmail` on the audit row when `userId` exists?**
It's a point-in-time snapshot. If a user is later renamed/re-emailed or deleted, the audit record still shows the email as it was at action time — important for a forensic trail.

**Q18. Why are `AuditAction` values String constants rather than an enum?**
Forward compatibility: new action types can be introduced without an enum/schema migration, and the `action` column (`length=100`) tolerates any new string. The class is documented as deliberately non-enum for this reason.

**Q19. Why is the `taskExecutor` bean named exactly `taskExecutor`?**
So Spring's `@Async` infrastructure picks it as the default executor. Because `@EnableScheduling` also registers a `taskScheduler`, an unnamed/mismatched executor could let `@Async` fall back to a SimpleAsyncTaskExecutor (unbounded). The explicit name keeps all `@Async` work on the bounded pool.

**Q20. Can a regular user read another user's profile?**
No. `GET /users/{id}` requires `hasRole('TREASURY_ADMIN') or #id == authentication.principal.userId`. A non-admin can only read their own id; any other id yields 403.

---

## 16. Pitfalls & design decisions

- **JWT revocation gap**: a stolen/over-privileged token is valid until `exp` (24h). Mitigated by per-request user reload (status re-check) but there is no denylist; reducing `jwt.expiration` or adding a token blacklist would tighten this.
- **Secret in `application.properties`**: `jwt.secret` is committed in plaintext. For production it should be externalised (env var / vault). Its length is correct for HS256.
- **`register` is public and accepts a `role`**: anyone reaching `/api/v1/auth/register` can self-assign any role, including `TREASURY_ADMIN`. This is convenient for an academic build but is a privilege-escalation risk; in production registration should be admin-gated or default to a least-privilege role. (The `DataInitializer` seeds an initial `TREASURY_ADMIN` = `admin@liquidityhub.com`.)
- **CSRF disabled**: correct for a stateless bearer-token API, but would be unsafe if cookie-based auth were ever added.
- **Hand-written mappers**: chosen over generated mappers specifically to prevent accidental exposure of the password hash — an explicit, auditable projection.
- **Entity-scoping not applied to IAM endpoints**: user/audit endpoints are role-gated only; `EntityAccessGuard` is the primitive used by data modules. Audit reads are visible group-wide to admins/controllers by design.
- **`scopedEntityId()` returns null for "no restriction"**: callers must treat `null` as "all entities", not "no entity" — a subtle contract worth noting when wiring queries.
- **`isGroupLevel()` treats a null principal as group-level**: defensive, but means unauthenticated/util-misuse paths get unrestricted scoping; this is safe only because controllers are already authentication-gated.
- **Status change vs update separation**: `UpdateUserRequest` cannot change status, email or password; lifecycle transitions go through dedicated, individually-audited endpoints — good for clean audit semantics.
