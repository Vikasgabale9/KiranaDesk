# Phase 14 — User-facing application

Phase 14 adds a responsive browser application to the cumulative backend project.

## Included
- Owner registration and sign-in screens.
- Session-scoped access-token storage and authenticated API requests.
- Active-shop switching using the backend-issued token.
- Role-aware backend authorization remains authoritative; the browser does not grant permissions.
- Dashboard with current-month financial metrics, inventory attention counters and quick navigation.
- Operational list views for products/stock movements, sales invoices, customers, suppliers/purchases, expenses and cashbook.
- Insight views for low stock, expiry, slow-moving stock, financial reports, customer/supplier insights and purchase planning.
- Responsive layout for narrow and wide browser windows.
- Loading, empty, refresh and API-error states.

## Run locally
1. Start the backend and PostgreSQL using the root project instructions.
2. In `frontend`, copy `.env.example` to `.env` if the backend is not at the default address.
3. Install the frontend package dependencies with the package manager used by your environment.
4. Start the frontend development server.
5. Open the local frontend address shown by the development server.

The backend must allow the frontend origin through `app.cors.allowed-origins`. For local development, set it to `http://localhost:5173` in the backend environment. Do not use wildcard origins with credentials in production.

## Important scope boundaries
- This phase provides authentication, navigation, dashboard and read-oriented operational views.
- Full interactive create/edit forms for every business workflow, barcode camera scanning, thermal printing, offline/PWA support and mobile-native packaging are not included.
- The access token is held in `sessionStorage`, which reduces persistence across browser restarts but is still accessible to same-origin JavaScript. Production hardening should move authentication to secure HttpOnly cookies with CSRF protection before public deployment.
- The frontend uses the backend's existing API contracts. Some screens may show an authorization message for roles that are not allowed to access a report or cashbook.
- The dashboard reads the current month's report and inventory summary. It does not calculate accounting totals in the browser.

## Verification checklist
- Register an owner and first shop, then sign in.
- Switch between shops and verify the new active-shop context is reflected after the backend issues a new token.
- Open each navigation section and confirm data or an explicit empty/error state appears.
- Sign in as staff and confirm restricted reporting and finance routes remain denied by the backend.
- Resize the browser to a narrow viewport and confirm navigation and tables remain usable.
