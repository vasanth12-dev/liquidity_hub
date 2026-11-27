# LiquidityHub — Frontend (Angular 20)

Single-page web client for the LiquidityHub treasury platform. Built with **Angular 20** (standalone components, new `@if`/`@for` control flow, functional interceptor/guard), **TypeScript**, and **Bootstrap 5**. It consumes the Spring Boot REST API.

## Prerequisites
- **Node.js 20+** and npm (Angular 20 requires Node 20.11+).
- The **backend running** on `http://localhost:8081` (see the project root README). The API base URL is set in `src/environments/environment.ts`.

## Install & run
```bash
cd frontend
npm install
npm start          # → ng serve, opens http://localhost:4200
```
Open **http://localhost:4200**, log in with `admin@liquidityhub.com` / `Admin@123`.

> If you don't have the Angular CLI globally, `npm start` still works (it uses the local CLI via the `ng` script). To install the CLI globally: `npm install -g @angular/cli@20`.

## Build for production
```bash
npm run build      # output in dist/liquidityhub-frontend
```

## How it talks to the backend
- **API base URL**: `src/environments/environment.ts` → `http://localhost:8081/api/v1`. Change it if your backend runs elsewhere.
- **Auth**: `POST /auth/login` returns a JWT; it's stored in `localStorage` and attached as `Authorization: Bearer <token>` by `core/auth.interceptor.ts`. A 401 clears the session and redirects to `/login`.
- **CORS**: the backend `SecurityConfig` allows origin `http://localhost:4200`. If you serve the frontend from another origin, update the backend CORS config.

## Project structure
```
src/app/
  core/        models.ts, api.service.ts (all endpoints), auth.service.ts,
               auth.interceptor.ts, auth.guard.ts
  layout/      shell (top bar + sidebar + <router-outlet>)
  features/    auth/login, dashboard, entities, accounts, positions, cash-reports,
               pools, placements, payments, ic-loans, analytics, treasury-reports,
               notifications, audit, users
  app.routes.ts   lazy-loaded routes, guarded by authGuard
  app.config.ts   providers (router, http + interceptor)
```
Each feature is a **standalone component** that injects `ApiService` (typed client) and `AuthService` (role-aware UI gating).

## Pages → backend modules
| Page | Module |
|---|---|
| Dashboard | 2.7 Analytics (summary) |
| Entities, Accounts | 2.2 Registry |
| Cash Positions, Cash Reports | 2.3 |
| Cash Pools | 2.4 (incl. sweep execution) |
| Placements | 2.5 (maker-checker, rollovers, ladder) |
| Payments, IC Loans | 2.6 |
| Analytics, Treasury Reports | 2.7 |
| Notifications | 2.8 |
| Audit, Users | 2.1 (admin) |

The sidebar shows **Audit** and **Users** only to `TREASURY_ADMIN` / `FINANCE_CONTROLLER`; the backend still enforces all RBAC regardless of what the UI shows.

## Notes
- Role-based buttons are hidden client-side for convenience, but **security is enforced by the backend** (`@PreAuthorize` + entity-scoping). A hidden action attempted directly returns 403/422 from the API.
- For paginated lists, use the **Prev/Next** controls. For the `sort` query, leave it empty (the UI does).
- This is the Phase-1 frontend; charts (e.g., Chart.js) and i18n can be layered on later.
