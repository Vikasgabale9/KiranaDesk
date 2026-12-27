# Kirana Desk — Shop Operations Management System

**Kirana Desk** is a full-stack, multi-shop retail and inventory management ERP built for Indian kirana stores and neighborhood retail businesses. Designed for **shop owners**, **managers**, and **staff**, it brings product cataloging, supplier procurement, batch-tracked inventory, point-of-sale billing, customer khata (credit) ledgers, expense tracking, cashbook accounting, and business reporting into a single unified system.

Instead of juggling paper notebooks, spreadsheets, and disconnected billing tools, every transaction flows through one shop-scoped relational database and REST API—keeping stock balances, cost of goods sold (COGS), customer/supplier balances, and cashbook accounts consistent.

---

## Problems Kirana Desk Solves

Traditional Indian kirana shops often rely on manual registers, memory, or separate billing apps that do not communicate with each other. This creates operational blind spots:

- **Manual inventory tracking**: Stock levels are estimated by shelf checks rather than tracked per SKU and unit.
- **Stock shortages and expiry management**: Fast-moving items run out unexpectedly while older or perishable batches expire unnoticed.
- **Disorganized supplier purchasing**: Purchase orders, partial deliveries, and rejected/damaged goods are tracked on loose slips.
- **Difficulty tracking supplier invoices and payments**: Outstanding payables, partial bill payments, and supplier return credits are hard to reconcile.
- **Manual customer khata and credit balances**: Credit sales and partial repayments in paper ledgers are prone to calculation errors and disputes.
- **Billing and inventory inconsistencies**: Sales are billed without deducting exact pack-to-base units or blocking negative stock.
- **Difficulty tracking expenses and cash flow**: Daily shop overheads and cash/UPI/bank/card movements are not consolidated.
- **Lack of consolidated business reporting**: Owners lack clear visibility into gross profit, net operating result, top-selling items, and reorder demand.
- **Disconnected records across notebooks, spreadsheets, and applications**: Data must be re-entered manually across tools, and multi-branch/multi-staff access is hard to control.

### How Kirana Desk Solves Them

| Traditional Shop Problem | How Kirana Desk Helps | Implemented Modules / Boundaries |
| :--- | :--- | :--- |
| **Manual inventory tracking** | Tracks stock in immutable base units (`GRAM`, `ML`, `PCS`) with unit conversions (`KG`, `LTR`, `PACK`, `BOTTLE`) and an append-only movement ledger. | `catalog`, `inventory` (`stock_movements`, `inventory_balances`). Physical shelf counts still require periodic manual reconciliation. |
| **Stock shortages & expiry** | Monitors per-SKU reorder thresholds, batch expiry dates (`FEFO` allocation), and slow-moving stock. | `inventory/analytics` (`/low-stock`, `/expiry`, `/slow-moving`). Alerts are informational and do not auto-place supplier orders. |
| **Disorganized purchasing** | Separates draft/placed Purchase Orders from Goods Receipts (tracking accepted vs. rejected quantities) and transactional inventory posting. | `procurement`, `inventory` (`V12` posting state `PENDING`/`POSTED`/`FAILED`). |
| **Supplier invoices & payments** | Links purchase invoices to suppliers/POs, allocates additional charges and tax recoverability into landed cost, and tracks partial payments & return credits. | `procurement` (`purchase_invoices`, `supplier_payments`, `purchase_returns`). Does not perform statutory GST portal filing. |
| **Manual customer khata** | Enforces customer credit limits, records unpaid invoice balances as charges, supports partial payment allocations, and maintains an immutable ledger. | `customer` (`customer_charges`, `customer_payments`, `customer_ledger_entries`). No automated WhatsApp/SMS payment reminders yet. |
| **Billing & stock mismatches** | Converts selling units to base units, deducts physical batches (`FEFO`) and `FIFO` cost layers transactionally, and blocks negative inventory. | `sales` (`sales_invoices`, `sale_line_batch_allocations`, `sale_line_cost_allocations`). |
| **Expenses & cash flow** | Records categorized expenses and payments; PostgreSQL triggers auto-post sales, customer, supplier, and expense payments into channel cashbook accounts. | `expense`, `finance` (`cashbook_accounts`, `cashbook_entries`). Bank statement auto-import/reconciliation is not included. |
| **Lack of business reporting** | Aggregates Profit & Loss, daily sales vs. expenses trends, top products, expense breakdowns, customer/supplier rankings, and demand-based restock plans. | `analytics` (`/api/v1/reports/*`), `businessinsights` (`/api/v1/business-insights/*`). Operational summaries only, not statutory tax filings. |
| **Disconnected records & multi-staff access** | Unifies all workflows in one React UI + Spring Boot API with shop-scoped data isolation and `OWNER`/`MANAGER`/`STAFF` role permissions. | `identity`, `shop`, `audit`, `frontend/`. |

---

## Real-World Business Workflows

Every workflow below reflects the exact backend execution flow:

### 1. Procurement to Inventory
`Supplier` → `Purchase Order` (`DRAFT` → `ORDERED`) → `Goods Receipt` (accepted & rejected quantities) → `Purchase Invoice` (records unit price, tax recoverability, and landed cost) → `Inventory Posting` (`POST /api/v1/inventory/receipts/post` creates `inventory_batches`, `inventory_cost_layers`, `stock_movements`, and updates `inventory_balances`).

### 2. Inventory to Sales
`Product` → `SKU` (with base unit, unit conversions, selling/minimum price, GST rate, and barcodes) → `Stock Availability` (opening stock or posted receipts) → `Sales Invoice` (`POST /api/v1/sales/invoices` validates stock and minimum price) → `Payment` (`CASH`, `UPI`, `CARD`, `BANK`, or `CREDIT` via `sales_payments`) → `Stock Deduction` (deducts batches via FEFO, consumes FIFO cost layers, and records `stock_movements`).

### 3. Customer Credit Management
`Customer` (with `creditLimit`) → `Credit Sale` (any unpaid balance `dueAmount > 0` requires a selected `customerId` and checks remaining credit limit) → `Ledger Entry` (automatically creates a `customer_charges` row and debit entry in `customer_ledger_entries`) → `Partial Payment` (`POST /api/v1/customers/{customerId}/payments` allocates payment to specific charges and posts a credit ledger entry) → `Outstanding Balance` (`GET /api/v1/customers/{customerId}/balance`).

### 4. Expense and Cash Management
`Expense` (`POST /api/v1/expenses` under an expense category) → `Payment` (`POST /api/v1/expenses/{id}/payments`) → `Cashbook Entry` (PostgreSQL trigger `post_cashbook_source()` automatically creates/updates the channel account `CASH`/`UPI`/`BANK`/`CARD` and inserts an `IN` or `OUT` `cashbook_entries` row; manual entries and inter-account transfers are also supported) → `Financial Reporting` (`GET /api/v1/reports/profit-and-loss`, `/sales-daily`, `/expense-breakdown`).

---

## Value of the Project

- **Centralized shop operations**: Catalog, purchasing, inventory, billing, credit, expenses, and cashbook share one source of truth.
- **Better inventory visibility**: Batch-level expiry tracking, base-unit stock balances, and low-stock/slow-moving alerts reduce blind spots.
- **More traceable supplier transactions**: POs, partial receipts, landed costs, supplier balances, and return credits are auditable end to end.
- **Accurate customer credit tracking**: Every credit sale and repayment is recorded in an immutable ledger with credit-limit enforcement.
- **Better visibility into daily financial activity**: Channel-wise cashbook balances and daily sales vs. expense charts show where money enters and leaves.
- **Reduced dependence on disconnected manual records**: Eliminates re-entering numbers between billing, stock registers, and khata notebooks.
- **Multi-user and multi-shop management**: Owners can manage multiple stores and onboard managers/staff with role-scoped permissions and audit trails.

---

## Application Screenshots

### Dashboard
![Dashboard](Screenshots/Dashboard.png)

### Products & Stock
![Products & Stock](Screenshots/Product%20&%20stock.png)

### Customers & Credit
![Customers & Credit](Screenshots/customer%20&%20credit.png)

### Suppliers & Purchases
![Suppliers & Purchases](Screenshots/suppliers%20%20&%20purchases.png)

### Expenses
![Expenses](Screenshots/Expenses.png)

### Cashbook
![Cashbook](Screenshots/Cashbook.png)

### Inventory Alerts
![Inventory Alerts](Screenshots/Inventory%20alerts.png)

### Financial Reports
![Financial Reports](Screenshots/Finalcial%20reposrts.png)

### Business Insights
![Business Insights](Screenshots/Business%20insights.png)

---

## Key Features

- **Authentication & Account Security**: Email/phone login, owner registration, HS256 JWT access tokens (`900s` default), rotating SHA-256-hashed refresh tokens (`604800s` default) stored in `refresh_tokens` with reuse detection, `/api/v1/auth/logout` revocation, and `@ValidPassword` policy (12–72 UTF-8 bytes, uppercase, digit, special character).
- **Multi-Shop & Team Management**: Active-shop switching (`/api/v1/auth/switch-shop`), shop creation/deactivation/reactivation, 48-hour one-time hashed employee invitations, member role/status management (`OWNER`, `MANAGER`, `STAFF`), and append-only audit logs.
- **Catalog & Inventory**: Categories, products, SKUs, `EAN_13`/`UPC_A`/`INTERNAL`/`OTHER` barcodes, unit conversions, price history, opening stock, adjustments, FEFO batches, FIFO cost layers, reconciliation, and low-stock/expiry/slow-moving alerts.
- **Procurement, Sales, Khata & Finance**: POs, goods receipts, purchase invoices & returns, supplier payments & price comparison, sales invoices & returns, customer charges/payments/ledger, expenses, channel cashbook, financial reports, and demand-based purchase planning.
- **Responsive React Frontend**: Collapsible dark-green sidebar, mobile drawer, reusable `DataTable` system (`DataTable`, `TableHeader`, `TableToolbar`, `TableSearch`, `TableFilters`, `TablePagination`, `TableActions`, `StatusBadge`, `EmptyState`, `LoadingSkeleton`, `ConfirmationDialog`, `DetailsDrawer`), CSV export, SVG/bar charts, and automatic `401` token refresh.

---

## Technology Stack

| Layer | Technologies & Versions |
| :--- | :--- |
| **Backend** | Java 21, Spring Boot `4.2.1`, Spring WebMVC, Spring Security, Spring Data JPA, Spring Validation, Spring Actuator, JJWT `0.12.6`, Springdoc OpenAPI `3.3.1` |
| **Database** | PostgreSQL (`postgres:17-alpine` in Compose), Flyway (`spring-boot-starter-flyway` + `flyway-database-postgresql`, migrations `V1`–`V13`) |
| **Frontend** | React `18.3.1`, React DOM `18.3.1`, Vite `6.4.6`, `@vitejs/plugin-react` `4.7.0`, `lucide-react` `^0.468.0` |
| **Build & CI/CD** | Maven (`pom.xml`), npm (`frontend/package-lock.json`), Docker & Docker Compose, Nginx, GitHub Actions (`.github/workflows/ci.yml`) |

---

## Architecture

```mermaid
flowchart LR
    Browser["Browser (React 18 + Vite)"] -->|"/api/* & static assets"| Nginx["Nginx Reverse Proxy (:8088 in prod)"]
    Browser -->|"Vite dev proxy /api -> :8080"| Backend["Spring Boot 4.2.1 Modular Monolith (:8080)"]
    Nginx -->|"/api/* -> http://backend:8080"| Backend
    Backend -->|"JwtAuthenticationFilter + ShopScopeGuard"| Security["JWT + Active Shop + RBAC"]
    Security --> Modules["Identity · Shop · Catalog · Procurement · Inventory · Customer · Sales · Expense · Finance · Analytics"]
    Modules -->|"Spring Data JPA / JdbcTemplate + Flyway V1-V13"| DB[("PostgreSQL 17")]
```

- **Frontend Architecture**: React 18 SPA (`frontend/src/App.jsx`) organized into domain workspaces (`frontend/src/pages/*`) and reusable components (`frontend/src/components/DataTable.jsx`, `ui.jsx`, `Charts.jsx`). All API requests go through `frontend/src/api.js`, which attaches the Bearer token and deduplicates concurrent `/api/v1/auth/refresh` calls on `401`.
- **Backend Architecture**: Modular monolith under `src/main/java/com/kirana/` separated by business domain (`identity`, `shop`, `catalog`, `procurement`, `inventory`, `customer`, `sales`, `expense`, `finance`, `analytics`, `businessinsights`, `audit`, `common`, `config`).
- **Multi-Shop Data Isolation**: Each JWT carries `userId`, `activeShopId`, `roles`, and `token_version`. `JwtAuthenticationFilter` verifies live user, membership, and shop status on every request; `ShopScopeGuard` enforces active-shop context; and PostgreSQL composite foreign keys (`(shop_id, id)`) prevent cross-shop references at the database layer.

---

## Project Structure

```text
kirana-management-system/
├── .github/workflows/ci.yml          # CI pipeline (Maven, OWASP, npm audit/build, Gitleaks)
├── compose.yaml                      # Local PostgreSQL 17 container
├── compose.production.yaml           # Production-rehearsal stack (Postgres + Backend + Nginx)
├── Dockerfile                        # Multi-stage Maven + JRE 21 backend image
├── pom.xml                           # Backend dependencies and build configuration
├── .env.example                      # Environment variable template
├── Screenshots/                      # Application UI screenshots
├── scripts/                          # Backup, restore, and release preflight scripts
├── src/
│   ├── main/java/com/kirana/         # Backend modular monolith packages
│   ├── main/resources/
│   │   ├── application.yml           # Base Spring Boot configuration
│   │   ├── application-local.yml     # Local profile (imports .env, enables Swagger)
│   │   ├── application-prod.yml      # Prod profile (disables Swagger, strict error handling)
│   │   └── db/migration/             # Flyway SQL migrations V1 through V13
│   └── test/java/com/kirana/         # Unit and Testcontainers integration tests
└── frontend/
    ├── Dockerfile                    # Multi-stage Node build + Nginx runtime
    ├── nginx.conf                    # Same-origin /api proxy and security headers
    ├── package.json                  # Frontend dependencies
    ├── vite.config.js                # Vite dev server and /api proxy config
    └── src/                          # React components, workspaces, API client, and styles
```

---

## Prerequisites

- **Java Development Kit (JDK) 21**
- **Apache Maven 3.9+**
- **Node.js 20+ / 22+** and **npm**
- **Docker** and **Docker Compose V2** (for PostgreSQL and Testcontainers integration tests)

---

## Local Installation

1. **Navigate to the project root** (after cloning your repository):
   ```bash
   cd kirana-management-system
   ```

2. **Configure environment variables**:
   - **Bash / macOS / Linux**:
     ```bash
     cp .env.example .env
     ```
   - **Windows PowerShell**:
     ```powershell
     Copy-Item .env.example .env
     ```
   Edit `.env` and replace `DB_PASSWORD` and `JWT_SECRET` (at least 32 characters; 64+ recommended) with unique local values.

3. **Start PostgreSQL via Docker Compose**:
   ```bash
   docker compose up -d
   ```

4. **Start the Spring Boot backend** (runs on `http://localhost:8080` using the default `local` profile):
   - **Bash / macOS / Linux**:
     ```bash
     mvn spring-boot:run
     ```
   - **Windows PowerShell**:
     ```powershell
     mvn.cmd spring-boot:run
     ```
   Flyway automatically applies migrations `V1` through `V13` on startup.

5. **Install frontend dependencies and start the Vite dev server** (runs on `http://localhost:5173`):
   - **Bash / macOS / Linux**:
     ```bash
     cd frontend
     npm install
     npm run dev
     ```
   - **Windows PowerShell**:
     ```powershell
     Set-Location frontend
     npm.cmd install
     npm.cmd run dev
     ```
   Vite proxies `/api` requests to `http://127.0.0.1:8080` (configurable via `KIRANA_DEV_API_TARGET`).

---

## Environment Variables

Defined in `.env.example`, `application.yml`, and `compose.production.yaml`:

| Variable | Description | Default / Example |
| :--- | :--- | :--- |
| `DB_NAME` | PostgreSQL database name | `kirana_db` |
| `DB_USERNAME` | PostgreSQL user | `kirana_app` |
| `DB_PASSWORD` | PostgreSQL password (required) | Set a unique password |
| `DB_URL` | JDBC connection URL | `jdbc:postgresql://localhost:5432/kirana_db` |
| `DB_PORT` | Host port mapped to Postgres `5432` | `5432` |
| `SERVER_PORT` | Spring Boot HTTP port | `8080` |
| `DB_POOL_MAX_SIZE` | HikariCP max pool size | `5` (local) / `15` (prod) |
| `DB_POOL_MIN_IDLE` | HikariCP min idle connections | `1` (local) / `3` (prod) |
| `DB_CONNECTION_TIMEOUT_MS` | HikariCP connection timeout | `30000` |
| `JWT_SECRET` | HS256 signing secret (min 32 bytes) | Set a unique random secret |
| `JWT_ISSUER` | JWT `iss` claim | `kirana-backend` |
| `JWT_ACCESS_TOKEN_TTL_SECONDS` | Access token lifetime in seconds | `900` |
| `JWT_REFRESH_TOKEN_TTL_SECONDS` | Refresh token lifetime in seconds | `604800` |
| `CORS_ALLOWED_ORIGINS` | Comma-separated allowed origins | `http://localhost:5173,http://127.0.0.1:5173` |
| `APP_HTTP_PORT` | Nginx public port in production Compose | `8088` |
| `APP_SEED_ENABLED` | Controls `LocalDataInitializer` startup seeding | `true` (if unset) |

---

## API Documentation

In `local` mode, interactive OpenAPI / Swagger UI is available at `http://localhost:8080/swagger-ui.html` (OpenAPI spec at `/v3/api-docs`). Both are disabled in `application-prod.yml`.

### Core API Route Groups
- **Auth & Account**: `/api/v1/auth/*` (`register`, `login`, `refresh`, `logout`, `accept-invitation`, `switch-shop`), `/api/v1/me/*` (`profile`, `change-password`)
- **Shops & Team**: `/api/v1/shops/*` (CRUD, `inactive`, `reactivate`, `members`, `invitations`, `audit`)
- **Catalog**: `/api/v1/catalog/*` (`categories`, `products`, `skus`, `barcodes`, `unit-conversions`, `price-history`)
- **Procurement**: `/api/v1/procurement/*` (`suppliers`, `purchase-orders`, `receipts`, `purchase-invoices`, `returns`, `payments`, `price-comparison`)
- **Inventory & Alerts**: `/api/v1/inventory/*` (`opening-stock`, `adjustments`, `receipts/post`, `purchase-returns/post`, `balances`, `batches`, `movements`, `reconciliation`), `/api/v1/inventory/insights/*`
- **Customers, Sales, Expenses, Cashbook**: `/api/v1/customers/*`, `/api/v1/sales/*`, `/api/v1/expenses/*`, `/api/v1/cashbook/*`
- **Reports & Insights**: `/api/v1/reports/*`, `/api/v1/business-insights/*`

---

## Database

- **Engine**: PostgreSQL (`postgres:17-alpine` in Docker Compose).
- **Migrations**: Managed by Flyway in `src/main/resources/db/migration/` (`V1__create_identity_and_shop_tables.sql` through `V13__create_refresh_tokens.sql`).
- **Schema Validation**: Hibernate runs with `ddl-auto: validate` and `open-in-view: false`.

---

## Testing

### Executed & Verified in Current Environment
- **Backend targeted unit tests**:
  ```powershell
  mvn.cmd test "-Dtest=RefreshTokenServiceTests,JwtTokenServiceTests,JwtAuthenticationFilterTests,SecurityErrorResponseWriterTests"
  ```
  Result: **15 tests run, 0 failures, 0 errors, 0 skipped**.
- **Frontend production build**:
  ```powershell
  Set-Location frontend; npm.cmd run build
  ```
  Result: **Succeeded** (`vite build`, 1587 modules transformed).

### Full Suite (For Developers / CI)
- **Full backend suite (includes Testcontainers PostgreSQL integration tests; requires Docker)**:
  ```bash
  mvn verify
  ```
- **Release preflight & script tests**:
  ```bash
  python3 -m unittest discover -s scripts/tests
  ./scripts/release-preflight.sh
  ```

---

## Deployment

A container-based production rehearsal is defined in `compose.production.yaml`:
```bash
docker compose -f compose.production.yaml up --build -d
```
- **Nginx (`frontend`)** serves the built React app on `APP_HTTP_PORT` (default `8088`) and proxies `/api/` and `/actuator/health` to `backend:8080` over the `app` bridge network.
- **PostgreSQL (`postgres`)** runs on an isolated `internal: true` `data` network.

### Deployment Limitations & Release Blockers
1. **TLS Termination**: `frontend/nginx.conf` listens on HTTP port `80` only; place behind a TLS-terminating reverse proxy/load balancer before exposing to public networks.
2. **Startup Demo Seeding**: `LocalDataInitializer` defaults to enabled (`app.seed.enabled` `matchIfMissing = true`). Set `APP_SEED_ENABLED=false` in production so demo records are not seeded into live databases.
3. **Browser Token Storage**: Access and refresh tokens are stored in browser `sessionStorage` rather than `HttpOnly` cookies.
4. **External Fonts & CSP**: `frontend/src/styles.css` imports Google Fonts (`fonts.googleapis.com`), whereas `frontend/nginx.conf` sets `style-src 'self' 'unsafe-inline'` (system font fallbacks apply if external fonts are blocked).

---

## Security

- **Authentication**: Stateless Bearer JWT (`HS256`) + single-use rotating refresh tokens stored as SHA-256 hashes in `refresh_tokens`. Reusing a revoked refresh token revokes all active refresh tokens for that user.
- **Password Policy**: BCrypt (`strength = 12`) with server-side `@ValidPassword` enforcement (12–72 UTF-8 bytes, uppercase letter, digit, special character).
- **Authorization**: Method-level `@PreAuthorize` (`OWNER`, `MANAGER`, `STAFF`), `JwtAuthenticationFilter` live status checks, and `ShopScopeGuard`.
- **HTTP Headers**: Spring Security and Nginx configure `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, and `Permissions-Policy`.

---

## Current Project Status

- **Implemented**: All 13 Flyway migrations (`V1`–`V13`), 14 REST controllers across all core retail ERP domains, refresh-token rotation, React SPA with reusable `DataTable` system, charts/analytics views, detail drawers, and Docker/CI definitions.
- **Outstanding Work**: Full `mvn verify` Testcontainers run in a Docker-enabled environment, `HttpOnly` cookie migration for refresh tokens, TLS termination configuration, and external email/SMS delivery for employee invitations (currently shown once in the UI/API response for out-of-band sharing).

---

## Future Improvements

- Migrate refresh token transport from `sessionStorage` + JSON body to `HttpOnly; Secure; SameSite=Strict` cookies with CSRF protection.
- Add automated email/SMS dispatch for employee invitations and password resets.
- Add automated browser end-to-end tests (e.g., Playwright) covering login, token refresh, POS checkout, and reports.
- Self-host typography assets to satisfy strict `Content-Security-Policy` rules without external font requests.

---

## License

No `LICENSE` file is currently present in this repository. All rights reserved by the repository owner unless a license is added.
