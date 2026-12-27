# Changelog

All notable changes to Kirana Desk are documented here.

## [Unreleased]

### Added
- **SaaS ERP Frontend Redesign**:
  - Unified design system in `frontend/src/styles.css` (deep forest green `#0f3d2e`, warm off-white `#f6f7f5`, card borders, responsive mobile navigation drawer, and collapsible desktop sidebar).
  - Reusable table and overlay components in `frontend/src/components/DataTable.jsx`: `DataTable`, `TableHeader`, `TableToolbar`, `TableSearch`, `TableFilters`, `TablePagination`, `TableActions`, `StatusBadge`, `EmptyState`, `LoadingSkeleton`, `ConfirmationDialog`, `DetailsDrawer`, and `exportRowsToCsv`.
  - Analytics visualization components in `frontend/src/components/Charts.jsx`: `DailyTrendChart` (SVG grouped bar chart), `HorizontalBarList`, and `ExplainBox`.
  - Domain workspaces in `frontend/src/pages/`: `SalesWorkspace.jsx`, `CustomersWorkspace.jsx`, `ProcurementWorkspace.jsx`, `FinanceWorkspaces.jsx`, `AnalyticsWorkspaces.jsx`, and `ShopAndAccountWorkspaces.jsx`, plus enhanced `Dashboard` in `frontend/src/App.jsx`.
- **Demo Dataset Initializer (`LocalDataInitializer`)**:
  - Added `src/main/java/com/kirana/config/LocalDataInitializer.java` (`app.seed.enabled`, `matchIfMissing = true`) to idempotently seed demo dataset `KD-DEMO-2026-12-B` (10 products, SKUs with `INTERNAL` barcodes and unit conversions, opening stock in base units, 10 customers, 10 suppliers, 10 purchase invoices, 10 sales invoices, 10 expenses, and cashbook accounts).

### Changed
- Disabled `LocalDataInitializer` in `KiranaBackendApplicationTests` (`app.seed.enabled=false`) so integration tests start with an empty database.
- Consolidated root project documentation into `README.md` and `CHANGELOG.md`.

### Verification
- `Push-Location frontend; npm.cmd run build`: **Succeeded** (`vite build`, 1587 modules transformed).
- Backend integration tests (`mvn verify`) were **not** re-run after these changes.

---

## [2026-12-27]

### Added
- **Refresh Token Authentication**:
  - Added `RefreshToken`, `RefreshTokenRepository`, and `RefreshTokenService` with single-use token rotation, reuse detection (revoking all active user tokens), and revocation on logout or password change.
  - Added `POST /api/v1/auth/refresh` and `POST /api/v1/auth/logout` in `AuthController` and permitted both in `SecurityConfig`.
  - Added `refreshTokenTtlSeconds` (`JWT_REFRESH_TOKEN_TTL_SECONDS`, default `604800`) to `JwtProperties`, `application.yml`, and `.env.example`.
  - Updated `frontend/src/api.js` to store `refreshToken` in `sessionStorage`, intercept `401` responses, deduplicate concurrent refresh calls, retry the failed request once, and dispatch `kirana:auth-expired` on failure.
  - Added unit tests in `RefreshTokenServiceTests`.
- **Full Frontend Operational Workspaces**:
  - Added POS billing & sales returns UI, customer directory & khata ledger UI, supplier & procurement (POs, goods receipts, purchase invoices, returns, payments, price comparison) UI, expenses & cashbook manual/transfer UI, shop & team management UI, and invitation acceptance on the sign-in screen.

### Changed
- Updated `AuthService` and `ShopInvitationService` to issue both access tokens and refresh tokens (`AuthView`).

### Fixed
- **Flyway Auto-Configuration**: Added `org.springframework.boot:spring-boot-starter-flyway` to `pom.xml` so Spring Boot 4.2.1 executes Flyway migrations automatically on startup; updated `KiranaBackendApplicationTests` to expect `13` migrations and `52` tables.
- **Daily Sales Trend SQL**: Fixed PostgreSQL syntax error in `FinancialReportService.dailyTrend` (`::date AS day_date` instead of `::date day`).
- **Sales Checkout & Unit Conversion**: Fixed `SalesWorkspace.jsx` unit conversion factor lookup from `sku.conversions` and auto-filled `paidAmount` with tax-inclusive totals for walk-in sales.
- **Test Compilation**: Updated `SecurityErrorResponseWriterTests` AssertJ media-type assertion.

### Security
- Enforced single-use refresh token rotation with SHA-256 hashing at rest and family revocation on token reuse.
- Revoked all active refresh tokens for a user upon password change in `AccountService`.

### Database
- Added Flyway migration `V13__create_refresh_tokens.sql` (`refresh_tokens` table and indexes).

### Verification
- `mvn.cmd test "-Dtest=RefreshTokenServiceTests,JwtTokenServiceTests,JwtAuthenticationFilterTests,SecurityErrorResponseWriterTests"`: **15 tests run, 0 failures, 0 errors, 0 skipped**.
- `npm.cmd run build` in `frontend/`: **Succeeded** (`vite build`).
- Full `KiranaBackendApplicationTests` (Testcontainers PostgreSQL) was **not** executed.

---

## Previous Development Phases

### Phase 15 — Release Preparation & CI Security
- **Added**: `compose.production.yaml` (isolated `data` network for PostgreSQL, `app` network for Nginx + Spring Boot `prod` profile), `frontend/Dockerfile`, `frontend/nginx.conf` (same-origin `/api/` reverse proxy and security headers), `.github/workflows/ci.yml` (`mvn -B verify`, OWASP `dependency-check-maven:12.1.0:check`, `npm ci`, `npm audit --audit-level=high`, `npm run build`, Gitleaks secret scan, PR dependency review), and `scripts/` (`backup-postgres.sh`, `restore-postgres.sh`, `release-preflight.sh`, `tests/test_release_preflight.py`).
- **Known Limitations**: `nginx.conf` serves HTTP only (external TLS termination required); tokens are stored in `sessionStorage`.

### Phase 14 — Browser Application
- **Added**: React 18 + Vite frontend (`frontend/`) with authentication, shop switcher, dashboard, `Products & stock` forms, and `DataPage` views for operational modules.

### Phases 11–13 — Financial Reporting, Inventory Alerts & Business Insights
- **Added**: `FinancialReportController` (`/api/v1/reports/*`), `InventoryInsightController` (`/api/v1/inventory/insights/*`), and `BusinessInsightsController` (`/api/v1/business-insights/*`).
- **Database**: Added `V9__add_reporting_indexes.sql`, `V10__add_inventory_reorder_settings_and_alert_indexes.sql`, and `V11__add_business_insight_indexes.sql`.

### Phases 8–10 — Customers, Sales Billing, Expenses & Cashbook
- **Added**: Customer credit ledger, transactional sales invoices with FEFO batch deduction and FIFO COGS, sales returns with store credit, expenses, and PostgreSQL trigger-backed `cashbook_accounts` / `cashbook_entries`.
- **Database**: Added `V6__create_customer_credit_and_ledger.sql`, `V7__create_sales_billing_and_returns.sql`, and `V8__create_expenses_and_cashbook.sql`.

### Phases 5–7 — Catalog, Procurement & Inventory
- **Added**: Categories, products, SKUs, barcodes (`BarcodeRules`), unit conversions, price history, suppliers, purchase orders, goods receipts, purchase invoices, supplier payments, landed-cost comparison, opening stock, adjustments, and transactional receipt/return posting with `PENDING`/`POSTED`/`FAILED` state tracking.
- **Database**: Added `V3__create_product_catalog.sql`, `V4__create_supplier_procurement_and_payables.sql`, `V5__create_inventory_and_stock_ledger.sql`, and `V12__reliable_procurement_inventory_posting.sql`.

### Phases 1–4 — Foundation, Identity & Multi-Shop Management
- **Added**: `UserAccount`, `Shop`, `ShopMembership`, `ShopInvitation`, `AuditEvent`, `JwtTokenService`, `JwtAuthenticationFilter`, `ShopScopeGuard`, and `@ValidPassword` policy enforcement (12–72 UTF-8 bytes, uppercase, digit, special character).
- **Database**: Added `V1__create_identity_and_shop_tables.sql` and `V2__complete_identity_and_shop_management.sql`.
