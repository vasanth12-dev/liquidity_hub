# Module 2.8 — Notifications & Alerts

> Study documentation for the LiquidityHub treasury backend (Spring Boot 3.3 / Java 21).
> Scope: in-app notifications, asynchronous auto-alerts, and scheduler-driven reminders.
> Everything below is grounded in the actual source under `src/main/java/com/liquidityhub/`.

---

## 1. Purpose & business context

The Notifications & Alerts module gives every LiquidityHub user a personal, in-app
inbox. A notification is a single message addressed to exactly one recipient user,
carrying a functional **category**, a **priority**, and a read **status**.

Notifications arise in two ways:

1. **Explicit creation** by a treasury administrator through the REST API
   (`POST /api/v1/notifications`). This is the manual / broadcast-by-admin path.
2. **Automatic alerts** raised by business services and the background scheduler as a
   side effect of treasury events. These are published asynchronously through
   `NotificationPublisher.notifyUser(...)`.

The functional categories (`NotificationCategory`) map directly onto the treasury
domains the platform manages:

- **BALANCE** — account balance events (category is defined; no automatic producer is
  wired in the current code base — reserved for balance alerts).
- **SWEEP** — pool sweep executed (`SweepServiceImpl`, and indirectly the EOD sweep job).
- **PLACEMENT** — placement created / approved (`PlacementServiceImpl`) and placement
  matured / maturing-soon reminders (`TreasuryScheduler`).
- **PAYMENT** — payment created / executed (`PaymentServiceImpl`).
- **IC_LOAN** — intercompany interest accrued / overdue (`TreasuryScheduler`).
- **COMPLIANCE** — compliance alerts (category defined; reserved, no producer wired).
- **SYSTEM** — generic system messages (category defined; reserved for admin-created
  system messages).

**Maturity reminders** are scheduler-driven: seven calendar days before a placement's
maturity date, the holder (maker) receives a "Placement maturing soon" reminder; on or
after the maturity date the placement is marked `MATURED` and a "Placement matured"
alert is sent.

**Phase-1 scope — in-app only.** There is no email/SMS/push transport in the code. A
notification is persisted to the `notifications` table and surfaced through the REST API
for the recipient to poll (`GET /api/v1/notifications`, `GET .../unread-count`). The
delivery channel is the database row plus the recipient's self-scoped queries — nothing
leaves the application boundary.

---

## 2. Domain theory

### Notification anatomy
A notification is a recipient-addressed message with three classifying axes:

- **Category** (`NotificationCategory`, 7 values) — *what domain* the message is about.
- **Priority** (`NotificationPriority`, 4 values) — *how urgent* it is.
- **Status** (`NotificationStatus`, 3 values) — *where it is* in the read lifecycle.

### Read / unread / dismissed lifecycle
Every notification is born `UNREAD` (set explicitly in both `createNotification` and
`NotificationPublisher.notifyUser`). The recipient then transitions it:

```
UNREAD ──markAsRead──▶ READ
   │
   └──dismiss──▶ DISMISSED
```

- `markAsRead` (single) and `markAllAsRead` (bulk over all `UNREAD`) move to `READ`.
- `dismiss` moves to `DISMISSED`.
- There is no enforced state machine guard; the status is simply set. (e.g. dismissing a
  `READ` notification or re-reading a `DISMISSED` one is mechanically allowed, because
  the operations just call `setStatus(...)`.)
- The unread count (`getUnreadCount`) only counts rows with status `UNREAD`, so both
  `READ` and `DISMISSED` drop out of the badge.

### Self-scoped delivery
Notifications are strictly personal. All *read* and *state-change* operations resolve the
target rows from the **authenticated user's id** (`SecurityUtil.getCurrentUserId()`),
never from a client-supplied id. A user can only list, count, read, dismiss, or mark-all
their *own* notifications. Any attempt to mutate another user's notification is rejected
with `UnauthorizedOperationException` via the `findOwnedOrThrow` ownership check. The only
operation that targets *another* user is admin creation, which is locked behind the
`TREASURY_ADMIN` role.

### Why async / failure-isolated alerts
Automatic alerts are a *secondary* concern. A placement approval, a payment execution, or
a sweep must succeed (or fail) on its own merits; the act of telling the user about it
must never change that outcome. Therefore `NotificationPublisher.notifyUser` is:

- **`@Async`** — it runs on a separate thread pool, so it does not add latency to the
  request/transaction that triggered it.
- **`@Transactional`** with a **try/catch that swallows all exceptions** — a failure to
  persist a notification is logged and suppressed, never propagated. Because it runs in a
  *separate* transaction on a *separate* thread, even a rollback inside the publisher
  cannot roll back the business transaction.

This design **mirrors the audit subsystem** (`AuditServiceImpl` is also `@Async`), and
both share the same bounded executor (`AsyncConfig.taskExecutor`).

---

## 3. Request flow

### A. Recipient reading / managing their inbox (synchronous)
```
Client (JWT) ──▶ NotificationController
                    │  (no @PreAuthorize on reads/state-changes → any authenticated user)
                    ▼
              NotificationService  (impl)
                    │  resolves SecurityUtil.getCurrentUserId()
                    │  findOwnedOrThrow on per-id mutations
                    ▼
              NotificationRepository ──▶ notifications table
                    ▼
              NotificationMapper ──▶ NotificationResponse / UnreadCountResponse
                    ▼
              ApiResponse<...>  (wrapped success envelope)
```

### B. Admin creating a notification (synchronous)
```
Admin (TREASURY_ADMIN JWT) ──▶ POST /api/v1/notifications
   @PreAuthorize hasRole('TREASURY_ADMIN')
   @Valid CreateNotificationRequest
        ▼
   NotificationServiceImpl.createNotification
     - load recipient User by request.userId (404 if missing)
     - build Notification (status = UNREAD)
     - save
     - AuditService.logSuccess(NOTIFICATION_CREATED)
        ▼
   201 CREATED + NotificationResponse
```

### C. Automatic alert (asynchronous, fire-and-forget)
```
Business op (Placement/Payment/Sweep) OR TreasuryScheduler job
   ... completes its own work + audit ...
        ▼
   notificationPublisher.notifyUser(userId, title, message, category, priority)
        │  @Async  → returns immediately on the caller's thread
        ▼  (async-* pool thread, separate @Transactional)
   guard: userId == null → return
   load recipient (null → log warn + return)
   build Notification (status = UNREAD) + save
   any Exception → log.error(...suppressed...) and return
```

---

## 4. Data model — `Notification`

File: `entity/Notification.java`. `@Entity @Table(name = "notifications")`, extends
`BaseEntity` (timestamps).

| Field | Column | Type / mapping | Constraints |
|-------|--------|----------------|-------------|
| `notificationId` | `notification_id` | `Long`, `@Id`, `@GeneratedValue(IDENTITY)` | Primary key, DB identity |
| `user` | `user_id` | `@ManyToOne(fetch = LAZY, optional = false)`, `@JoinColumn(nullable = false)` | Recipient FK to `User`; mandatory, lazily loaded |
| `title` | `title` | `String`, `length = 200` | `nullable = false`, max 200 chars |
| `message` | `message` | `String`, `length = 2000` | `nullable = false`, max 2000 chars |
| `category` | `category` | `NotificationCategory`, `@Enumerated(STRING)`, `length = 20` | `nullable = false` |
| `priority` | `priority` | `NotificationPriority`, `@Enumerated(STRING)`, `length = 10` | `nullable = false` |
| `status` | `status` | `NotificationStatus`, `@Enumerated(STRING)`, `length = 20` | `nullable = false` |
| `createdAt` | `created_at` | `LocalDateTime` (from `BaseEntity`) | `nullable = false`, `updatable = false`, set in `@PrePersist` |
| `updatedAt` | `updated_at` | `LocalDateTime` (from `BaseEntity`) | `nullable = false`, set in `@PrePersist`/`@PreUpdate` |

Notes:
- All enums are stored as **strings** (`EnumType.STRING`), so the database holds readable
  names and reordering enum constants is safe.
- The recipient association is **lazy** and **mandatory** (`optional = false`,
  `nullable = false`) — a notification cannot exist without a user.
- Lombok `@Getter/@Setter/@Builder/@NoArgsConstructor/@AllArgsConstructor` generate the
  boilerplate; the builder is used by both `createNotification` and the publisher.
- Timestamps are managed by JPA lifecycle callbacks in `BaseEntity` (`@PrePersist`
  sets both `createdAt` and `updatedAt`; `@PreUpdate` refreshes `updatedAt`). Setting
  status therefore also bumps `updatedAt`, giving an implicit "last touched" time.

---

## 5. Enumerations

### `NotificationCategory` (7 values) — `entity/enums/NotificationCategory.java`
`BALANCE`, `SWEEP`, `PLACEMENT`, `PAYMENT`, `IC_LOAN`, `COMPLIANCE`, `SYSTEM`.
Functional domain of the message. Of these, `SWEEP`, `PLACEMENT`, `PAYMENT`, and
`IC_LOAN` have automatic producers in the current code; `BALANCE`, `COMPLIANCE`, and
`SYSTEM` are defined for admin-created or future-use messages.

### `NotificationPriority` (4 values) — `entity/enums/NotificationPriority.java`
`LOW`, `MEDIUM`, `HIGH`, `CRITICAL`. Urgency. Observed usage:
- `MEDIUM` — placement created/approved, payment created, sweep executed, maturity
  reminder, interest accrued.
- `HIGH` — placement matured, payment executed, interest overdue.
- `LOW` and `CRITICAL` are defined but not produced by any current automatic alert
  (available to admin-created notifications).

### `NotificationStatus` (3 values) — `entity/enums/NotificationStatus.java`
`UNREAD`, `READ`, `DISMISSED`. The read lifecycle (see §2). New notifications are always
`UNREAD`.

---

## 6. Repository layer

File: `repository/NotificationRepository.java` — `extends JpaRepository<Notification, Long>`.

| Method | Returns | Purpose |
|--------|---------|---------|
| `findByUser_UserId(Long userId, Pageable pageable)` | `Page<Notification>` | Paged list of a user's notifications. The `User_UserId` property path navigates the `user` association to its `userId` — Spring Data generates the join + where clause. Backs `getMyNotifications`. |
| `countByUser_UserIdAndStatus(Long userId, NotificationStatus status)` | `long` | Efficient `COUNT(*)` with a status filter; backs `getUnreadCount` (status = `UNREAD`). Counts in the DB instead of loading rows. |
| `findByUser_UserIdAndStatus(Long userId, NotificationStatus status)` | `List<Notification>` | Loads all of a user's notifications in a given status; backs `markAllAsRead` (loads all `UNREAD` to flip them to `READ`). |

All three are **derived queries** (no `@Query`). The `User_UserId` traversal keeps the
filter on the foreign-key column without forcing the lazy `User` entity to be fully
materialised for filtering.

---

## 7. DTOs

### `CreateNotificationRequest` — `dto/request/CreateNotificationRequest.java`
Admin-supplied payload for `POST /api/v1/notifications`. Bean Validation:

| Field | Type | Validation |
|-------|------|-----------|
| `userId` | `Long` | `@NotNull` — recipient is required |
| `title` | `String` | `@NotBlank`, `@Size(max = 200)` |
| `message` | `String` | `@NotBlank`, `@Size(max = 2000)` |
| `category` | `NotificationCategory` | `@NotNull` |
| `priority` | `NotificationPriority` | `@NotNull` |

Note: there is **no `status` field** — status is server-assigned to `UNREAD` on
creation, so a caller can never inject an already-read notification. The `@Size` limits
mirror the entity column lengths exactly (200 / 2000).

### `NotificationResponse` — `dto/response/NotificationResponse.java`
Read-only projection returned by all read endpoints (and create). Fields:
`notificationId`, `userId`, `title`, `message`, `category`, `priority`, `status`,
`createdAt`, `updatedAt`. The recipient is flattened to a scalar `userId` (no nested
`User`), avoiding lazy-loading and PII leakage.

### `UnreadCountResponse` — `dto/response/UnreadCountResponse.java`
A single primitive `long count`. Tiny payload tailored for an unread badge so the client
does not need to fetch and count the list.

---

## 8. Mapper

File: `mapper/NotificationMapper.java` — a hand-written `@Component` (not MapStruct).
`toResponse(Notification)`:
- Null-safe: returns `null` for a `null` input.
- Flattens `notification.getUser().getUserId()` to `userId`, **null-guarded** in case the
  association is absent (`notification.getUser() != null ? ... : null`).
- Copies title, message, category, priority, status, and both timestamps via the
  response builder.

There is no reverse (DTO → entity) mapping; both write paths build the `Notification`
directly with the entity builder. `UnreadCountResponse` is built inline in the controller,
not by the mapper.

---

## 9. Service logic in depth

### 9.1 `NotificationServiceImpl` (`service/impl/NotificationServiceImpl.java`)
Dependencies: `NotificationRepository`, `UserRepository`, `NotificationMapper`,
`AuditService`. Constant `NOTIFICATION_TYPE = "NOTIFICATION"`.

**`createNotification(CreateNotificationRequest)`** — `@Transactional`
1. Load the recipient `User` by `request.getUserId()`; `ResourceNotFoundException` if
   absent.
2. Build a `Notification` (status forced to `UNREAD`) and `save`.
3. Log, then `AuditService.logSuccess(currentUserId, currentEmail,
   NOTIFICATION_CREATED, "NOTIFICATION", id, clientIp)` — the **acting admin** is the
   audit actor, while the **recipient** is the notification's `user`.
4. Return `notificationMapper.toResponse(saved)`.

This is the only operation that addresses someone *else*; it is RBAC-gated to
`TREASURY_ADMIN` at the controller.

**Self-scoped read operations** (resolve `SecurityUtil.getCurrentUserId()`):
- **`getMyNotifications(Pageable)`** — `@Transactional(readOnly = true)`. Pages
  `findByUser_UserId(currentUserId, pageable)` and maps each to a response.
- **`getUnreadCount()`** — `@Transactional(readOnly = true)`. Returns
  `countByUser_UserIdAndStatus(currentUserId, UNREAD)`.

**Self-scoped mutate operations** (all `@Transactional`):
- **`markAsRead(id)`** — `findOwnedOrThrow(id)` → `setStatus(READ)` → save.
- **`dismiss(id)`** — `findOwnedOrThrow(id)` → `setStatus(DISMISSED)` → save.
- **`markAllAsRead()`** — load `findByUser_UserIdAndStatus(currentUserId, UNREAD)`, flip
  each to `READ`, `saveAll`. Bulk operation scoped to the current user only.

**`findOwnedOrThrow(Long notificationId)`** — the ownership guard:
1. `findById` → `ResourceNotFoundException("Notification", "id", id)` if missing.
2. Compare `notification.getUser().getUserId()` to `SecurityUtil.getCurrentUserId()`.
3. If the user is `null` **or** the ids differ → `UnauthorizedOperationException(
   "Notification does not belong to the current user")`.

This is what prevents a user from reading or dismissing notifications they do not own,
even though they know (or guess) the id. Note the design choice: a cross-user id returns
**403-style Unauthorized**, not 404 — it confirms the id exists but is not yours. (A
strict information-hiding alternative would return 404; the code deliberately
distinguishes "not found" from "not yours".)

### 9.2 `NotificationPublisher` (`service/NotificationPublisher.java`)
A `@Component` (deliberately *not* part of the `NotificationService` interface) with two
dependencies: `NotificationRepository`, `UserRepository`.

**`notifyUser(Long userId, String title, String message, NotificationCategory category,
NotificationPriority priority)`** — annotated **`@Async`** and **`@Transactional`**:

1. **Null-user guard:** `if (userId == null) return;` — silently does nothing rather than
   NPE, so callers need not pre-check.
2. **try block:** load recipient (`findById(userId).orElse(null)`); if `null`, log a warn
   ("Skipping notification: recipient user … not found") and return without saving.
3. Build a `Notification` (status `UNREAD`) and `save`; log success.
4. **catch (Exception):** `log.error("Failed to publish notification … (suppressed) …")`
   and return — **never rethrow**.

**Why it can never break the triggering business operation:**
- `@Async` dispatches the call onto the `taskExecutor` pool; the business thread returns
  immediately and its transaction commits/rolls back independently.
- The publisher runs in its **own** transaction on the async thread, so a publisher
  failure cannot enlist in or roll back the caller's transaction.
- Every failure is caught and swallowed; nothing propagates back to the (already
  returned) caller.

This is the exact pattern used by `AuditServiceImpl` — auditing and alerting are both
best-effort side channels that must not jeopardise treasury operations.

### 9.3 All automatic triggers (`notificationPublisher.notifyUser` — full grep)

| # | Caller (file · method) | Recipient | Category | Priority | Title | When |
|---|------------------------|-----------|----------|----------|-------|------|
| 1 | `PlacementServiceImpl` · create | `maker.getUserId()` | PLACEMENT | MEDIUM | "Placement created" | New placement saved, pending approval |
| 2 | `PlacementServiceImpl` · approve | `placement.getMakerUser().getUserId()` | PLACEMENT | MEDIUM | "Placement approved" | Placement approved → ACTIVE |
| 3 | `PaymentServiceImpl` · create | `maker.getUserId()` | PAYMENT | MEDIUM | "Payment created" | Payment saved, pending authorisation |
| 4 | `PaymentServiceImpl` · execute | `payment.getMakerUser().getUserId()` | PAYMENT | HIGH | "Payment executed" | Payment executed (funds debited) |
| 5 | `SweepServiceImpl` · executeSweep | `SecurityUtil.getCurrentUserId()` | SWEEP | MEDIUM | "Sweep executed" | Sweep completed for a pool |
| 6 | `TreasuryScheduler` · processPlacementMaturities | `placement.getMakerUser().getUserId()` | PLACEMENT | HIGH | "Placement matured" | `daysToMaturity <= 0` → status MATURED |
| 7 | `TreasuryScheduler` · processPlacementMaturities | `placement.getMakerUser().getUserId()` | PLACEMENT | MEDIUM | "Placement maturing soon" | `daysToMaturity == 7` (maturity reminder) |
| 8 | `TreasuryScheduler` · accrueMonthlyInterest | `loan.getMakerUser().getUserId()` | IC_LOAN | MEDIUM | "Interest accrued" | Monthly accrual row created for a loan |
| 9 | `TreasuryScheduler` · flagOverdueInterest | `accrual.getLoan().getMakerUser().getUserId()` | IC_LOAN | HIGH | "Interest overdue" | Past-period accrual still unsettled |

Observations:
- Triggers 1–4 alert the **placement/payment maker** (the originator), giving them
  feedback on their own instruments' lifecycle.
- Trigger 5 alerts the **currently authenticated user** who initiated the sweep
  (`SecurityUtil.getCurrentUserId()`). Note: when the **EOD sweep job**
  (`runEndOfDaySweeps`) calls `sweepService.executeSweep`, it runs in a scheduler thread
  with no HTTP security context — so the resolved "current user" depends on
  `SecurityUtil` behaviour in a non-request context (a subtle coupling; see §15).
- Triggers 6–9 are purely scheduler-driven and target the **maker** of the affected
  placement / loan.

---

## 10. Controller endpoints

File: `controller/NotificationController.java`, base path `/api/v1/notifications`.
All responses are wrapped in `ApiResponse<...>`.

| Method | Path | Role required | Request | Response body | Status |
|--------|------|---------------|---------|---------------|--------|
| POST | `/api/v1/notifications` | `TREASURY_ADMIN` (`@PreAuthorize`) | `@Valid CreateNotificationRequest` | `ApiResponse<NotificationResponse>` | 201 CREATED |
| GET | `/api/v1/notifications` | any authenticated (self) | `Pageable` (`@PageableDefault(size = 10)`) | `ApiResponse<Page<NotificationResponse>>` | 200 OK |
| GET | `/api/v1/notifications/unread-count` | any authenticated (self) | — | `ApiResponse<UnreadCountResponse>` | 200 OK |
| PUT | `/api/v1/notifications/{id}/read` | any authenticated (self, owner-checked) | path `id` | `ApiResponse<Void>` | 200 OK |
| PUT | `/api/v1/notifications/{id}/dismiss` | any authenticated (self, owner-checked) | path `id` | `ApiResponse<Void>` | 200 OK |
| PUT | `/api/v1/notifications/read-all` | any authenticated (self) | — | `ApiResponse<Void>` | 200 OK |

**Self-scoping:** none of the read/state-change endpoints accept a user id from the
client. The target user is always resolved from the JWT via
`SecurityUtil.getCurrentUserId()` inside the service, and per-id mutations additionally
pass through `findOwnedOrThrow`. **Admin-only create** is the single exception that
addresses another user and is gated by `@PreAuthorize("hasRole('TREASURY_ADMIN')")`.

---

## 11. Security & RBAC

- **Reads & state changes (list, unread-count, read, dismiss, read-all):** no method-level
  `@PreAuthorize`. Authentication (a valid JWT) is required by the application security
  config; authorisation is **data-scoped** — the service uses the authenticated user id,
  so a user can only ever see/affect their own rows. `findOwnedOrThrow` is the last line
  of defence on per-id operations, raising `UnauthorizedOperationException` on cross-user
  access.
- **Create:** `@PreAuthorize("hasRole('TREASURY_ADMIN')")`. Only a treasury admin can mint
  a notification for an arbitrary recipient. The act is audited
  (`AuditAction.NOTIFICATION_CREATED`) with the admin as actor.
- **Automatic alerts:** raised internally by trusted services / the scheduler through
  `NotificationPublisher`; they are not exposed via any endpoint and carry no client-facing
  authorisation surface.

Result: a user can never enumerate, read, or change another user's notifications through
the API; only admins can create on behalf of others.

---

## 12. Cross-cutting concerns

**Modules that trigger notifications:**
- **Placement** (`PlacementServiceImpl`) — created, approved.
- **Payment** (`PaymentServiceImpl`) — created, executed.
- **Sweep** (`SweepServiceImpl`) — executed.
- **Scheduler** (`TreasuryScheduler`) — placement matured + maturity reminder, IC interest
  accrued, IC interest overdue.

**The scheduler** (`scheduler/TreasuryScheduler.java`) — `@Component`, each job
`@Transactional` (except the EOD sweep loop) with its own top-level try/catch so a job
failure is logged and isolated:
- `processPlacementMaturities` — `cron = "0 0 18 * * *"` (daily 18:00): mark matured,
  send matured + 7-day reminder alerts.
- `accrueMonthlyInterest` — `cron = "0 0 1 1 * *"` (1st of month, 01:00): idempotent
  per-period accrual + "Interest accrued" alerts.
- `flagOverdueInterest` — `cron = "0 0 2 * * *"` (daily 02:00): flag overdue + "Interest
  overdue" alerts.
- `runEndOfDaySweeps` — `cron = "0 30 18 * * *"` (daily 18:30): EOD sweeps; each sweep can
  raise a "Sweep executed" alert via `SweepServiceImpl`.

**Async executor pool** (`config/AsyncConfig.java`) — `@EnableAsync @EnableScheduling`.
A single bean named **`taskExecutor`** backs *all* `@Async` work (audit **and**
notification publishing):
- `corePoolSize = 2`, `maxPoolSize = 5`, `queueCapacity = 100`, thread prefix `async-`.
- The bean is named `taskExecutor` deliberately so Spring picks it as the default async
  executor instead of falling back to an unbounded `SimpleAsyncTaskExecutor` once the
  scheduling `taskScheduler` bean also exists. This bounds resource use under bursts.

---

## 13. Complete file inventory

| Layer | File |
|-------|------|
| Entity | `entity/Notification.java` |
| Entity base | `entity/BaseEntity.java` (timestamps; shared) |
| Enum | `entity/enums/NotificationCategory.java` |
| Enum | `entity/enums/NotificationPriority.java` |
| Enum | `entity/enums/NotificationStatus.java` |
| Repository | `repository/NotificationRepository.java` |
| Request DTO | `dto/request/CreateNotificationRequest.java` |
| Response DTO | `dto/response/NotificationResponse.java` |
| Response DTO | `dto/response/UnreadCountResponse.java` |
| Mapper | `mapper/NotificationMapper.java` |
| Service (API) | `service/NotificationService.java` |
| Service (impl) | `service/impl/NotificationServiceImpl.java` |
| Publisher | `service/NotificationPublisher.java` |
| Controller | `controller/NotificationController.java` |
| Scheduler | `scheduler/TreasuryScheduler.java` |
| Async config | `config/AsyncConfig.java` (shared executor + scheduling) |
| Producers | `service/impl/PlacementServiceImpl.java`, `service/impl/PaymentServiceImpl.java`, `service/impl/SweepServiceImpl.java` |

---

## 14. Evaluator Q&A

**Q1. Why is `NotificationPublisher.notifyUser` `@Async`?**
So raising an alert runs on a separate `taskExecutor` thread and adds no latency to the
business request that triggered it. The business thread fires the call and returns
immediately; the notification is persisted out of band.

**Q2. Why does the publisher swallow all exceptions instead of throwing?**
Alerting is a best-effort side channel. If persisting a notification failed and the
exception propagated, it could (in a synchronous design) roll back the surrounding
treasury operation. The try/catch logs the error and returns, guaranteeing that a sweep,
payment, or accrual is never undone because a notification could not be written. Combined
with `@Async` (separate thread + separate transaction), a publisher failure is fully
isolated.

**Q3. What is the difference between `NotificationService` and `NotificationPublisher`?**
`NotificationService` (impl `NotificationServiceImpl`) is the **user-facing, synchronous**
API: admin creation plus the recipient's self-scoped read/state-change operations, with
ownership checks and auditing. `NotificationPublisher` is an **internal, asynchronous,
fire-and-forget** producer used by business services and the scheduler to raise automatic
alerts; it is not part of the service interface and has no authorisation logic. They both
write to the same table but serve opposite directions (pull vs. push).

**Q4. How does self-scoping prevent a user from seeing others' notifications?**
The service never trusts a client-supplied user id for reads. It calls
`SecurityUtil.getCurrentUserId()` and queries `findByUser_UserId(currentUserId, ...)` /
`countByUser_UserIdAndStatus(currentUserId, ...)`. Per-id mutations additionally call
`findOwnedOrThrow`, which compares the row's `user.userId` against the authenticated id
and throws `UnauthorizedOperationException` on mismatch.

**Q5. What happens if I call `PUT /{id}/read` with another user's notification id?**
`findOwnedOrThrow` finds the row, sees that its owner differs from the current user, and
throws `UnauthorizedOperationException("Notification does not belong to the current
user")` — a 403-style failure, not a state change.

**Q6. Why does a cross-user id raise Unauthorized rather than 404?**
The code first does `findById` (which would 404 only if the id truly doesn't exist), then
a separate ownership check that throws `UnauthorizedOperationException`. So a *non-existent*
id yields `ResourceNotFoundException`; an *existing but foreign* id yields Unauthorized.
This deliberately distinguishes the two cases (a stricter design could mask both as 404 to
avoid leaking existence).

**Q7. How are auto-alerts wired into business services without coupling?**
Services depend only on the `NotificationPublisher` bean and call `notifyUser(...)` after
their own work + audit. Because the call is `@Async` and exception-swallowing, the service
has no behavioural dependency on the outcome — it cannot fail, slow down, or alter the
service. The publisher knows nothing about placements, payments, or sweeps; it only
receives primitives + enums. Coupling is reduced to a single method signature.

**Q8. How do scheduled reminders work?**
`TreasuryScheduler.processPlacementMaturities` runs daily at 18:00. For each ACTIVE
placement it computes `ChronoUnit.DAYS.between(today, maturityDate)`. If `<= 0` it marks
the placement `MATURED` and sends a HIGH "Placement matured" alert; if exactly
`MATURITY_REMINDER_DAYS` (7) it sends a MEDIUM "Placement maturing soon" reminder. The
alerts go to the placement's maker.

**Q9. Why is the maturity reminder `== 7` rather than `<= 7`?**
Using `==` fires the reminder exactly once, on the day that is 7 days out. Because the job
runs daily, a `<= 7` condition would re-send the reminder every day for the final week.
The `== 7` guard makes it a single, idempotent reminder per placement.

**Q10. Why is the message column 2000 characters?**
Auto-alert messages concatenate identifiers, amounts, currencies, and dates (e.g. the
"Placement matured" message embeds id, principal, currency, and expected interest), and
admin-created messages may be free-form. 2000 chars comfortably accommodates descriptive
text without resorting to a LOB column, and the DTO `@Size(max = 2000)` mirrors the column
exactly so over-length input is rejected at the edge.

**Q11. Why store the enums as STRING and not ORDINAL?**
`@Enumerated(EnumType.STRING)` keeps the database human-readable and makes the schema
robust to reordering enum constants. With ORDINAL, inserting a value in the middle of
`NotificationCategory` would silently corrupt existing rows.

**Q12. Why a dedicated `UnreadCountResponse` and `countBy...` query instead of fetching
the list and counting?**
The unread badge needs only a number. `countByUser_UserIdAndStatus` issues a `COUNT(*)`
in the database (no row hydration), and `UnreadCountResponse` returns a single `long`.
This is far cheaper than paging and mapping the full list client-side.

**Q13. Who is the recipient when a sweep alert is raised, and what is the subtle issue?**
`SweepServiceImpl.executeSweep` sends the "Sweep executed" alert to
`SecurityUtil.getCurrentUserId()` — the user who triggered the sweep. When invoked from an
HTTP request this is the authenticated treasurer. When invoked from the EOD scheduler
(`runEndOfDaySweeps`), there is no HTTP security context, so the resolved "current user"
depends on how `SecurityUtil` behaves off-request — a coupling worth noting (see §15). By
contrast, placement/loan scheduler alerts target the stored **maker** and have no such
dependency.

**Q14. Why share one executor for both audit and notifications, and why bound it?**
`AsyncConfig.taskExecutor` (core 2 / max 5 / queue 100) backs every `@Async` method. A
single bounded pool caps the number of background threads and queued tasks so a burst of
operations cannot exhaust threads or memory. It is named `taskExecutor` precisely so
Spring uses it as the default async executor rather than falling back to an unbounded one
after `@EnableScheduling` adds a `taskScheduler` bean.

**Q15. Can a client create a notification that is already READ, or for themselves with
elevated priority bypassing rules?**
No. `CreateNotificationRequest` has no `status` field; the service forces `UNREAD`. Create
is gated to `TREASURY_ADMIN`, and priority/category are validated `@NotNull` enums — there
is no rule engine to bypass, but ordinary users cannot reach the endpoint at all.

**Q16. Does marking a notification read or dismissed delete it?**
No. All state changes are status updates (`setStatus`) on the persisted row; nothing is
deleted. `DISMISSED` simply removes it from the unread count and signals the recipient is
done with it. There is no delete endpoint in this module.

---

## 15. Pitfalls & design decisions

- **Best-effort, not guaranteed, delivery.** Because the publisher swallows exceptions and
  runs async, a failed save means the alert is silently lost (only an error log remains).
  This is an intentional trade-off favouring business-operation integrity over alert
  guarantees. There is no retry / dead-letter mechanism.
- **Sweep alert recipient via `SecurityUtil` in scheduled context.** `SweepServiceImpl`
  uses `SecurityUtil.getCurrentUserId()` for the recipient. From the EOD job there is no
  request-bound principal, so the recipient resolution depends entirely on `SecurityUtil`'s
  off-request behaviour. Placement/loan jobs avoid this by using the stored maker.
- **No state-transition guards.** `markAsRead`, `dismiss`, and `markAllAsRead` set status
  unconditionally; a `DISMISSED` item can be re-read and a `READ` item re-dismissed. If a
  strict lifecycle were required it would need explicit guards.
- **Unauthorized vs. NotFound leakage.** Distinguishing "exists but not yours" (403) from
  "doesn't exist" (404) confirms existence of foreign ids. Acceptable for an internal
  treasury tool; a hardened public API might collapse both to 404.
- **`markAllAsRead` loads then saves.** It fetches all `UNREAD` rows and `saveAll`s them
  rather than issuing a bulk `UPDATE`. Simple and audit-friendly (each entity goes through
  `@PreUpdate`), but O(n) row loads for users with very large unread backlogs.
- **In-app only (Phase-1).** No external transport. Recipients must poll the API; there is
  no websocket/SSE push, so "real-time" is client-poll-driven.
- **`BALANCE`, `COMPLIANCE`, `SYSTEM`, `LOW`, `CRITICAL` are defined but unused by
  automatic producers.** They exist for admin-created notifications and future expansion;
  an evaluator should not assume every enum value has a wired producer.
- **Mirrors the audit subsystem.** The async + transactional + exception-swallowing +
  shared-executor pattern is deliberately identical to `AuditServiceImpl`, giving the
  platform one consistent model for non-critical side effects.
