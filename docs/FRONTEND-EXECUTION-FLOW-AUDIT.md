# Frontend Execution-Flow Audit

Date: 2026-12-27

## Scope
Audited the latest `kirana-management-sidebar-pages-fixed.zip`, including the React router,
all sidebar page configurations, product/catalog forms, API client, matching Spring
controllers/request DTOs, Vite proxy and production Nginx SPA routing.

## Findings and fixes
- The shared `DataPage` component is present and is the target for all non-dashboard,
  non-account and non-products sidebar pages. This restores rendering for Sales,
  Customers, Suppliers, Expenses, Cashbook, Inventory, Reports and Business Insights.
- Browser navigation uses `history.pushState`; `popstate` updates the React page state.
- Vite proxies `/api` to the backend and production Nginx uses `try_files ... /index.html`
  so deep links such as `/customers` and `/account` resolve to the SPA entry point.
- All configured API endpoints were matched to backend controller mappings. All
  read/list endpoints used by page configurations have matching GET mappings.
- Product forms were traced against backend endpoints and request DTOs:
  - Category create: POST `/api/v1/catalog/categories` / `CategoryRequest`.
  - Product create: POST `/api/v1/catalog/products` / `ProductRequest`.
  - SKU create: POST `/api/v1/catalog/products/{productId}/skus` / `CreateSkuRequest`.
  - Barcode assign: POST `/api/v1/catalog/skus/{skuId}/barcodes` / `AddBarcodeRequest`.
  - Unit conversion: POST `/api/v1/catalog/skus/{skuId}/unit-conversions` / `AddUnitConversionRequest`.
  - Opening stock: POST `/api/v1/inventory/opening-stock` / `OpeningStockRequest`.
- Confirmed the API helper JSON-serializes request bodies, attaches the bearer token,
  and unwraps the standard `ApiResponse.data` payload.
- All 27 JSX button elements have a click handler, submit behavior, or explicit
  disabled state. No anchor links exist in this SPA source.
- Product workspace tabs and all six forms are wired to state and submit handlers.
- Backend role checks for catalog and opening-stock writes require OWNER or MANAGER;
  the frontend surfaces backend authorization errors rather than bypassing them.

## Automated static checks
Run:
```bash
python scripts/tests/test_frontend_contract.py
```
Result: all static contract checks passed, including route/page presence, all button
action/submit states, deep-link routing configuration, and the six frontend-to-backend
write endpoint mappings.

## Important verification boundary
This is a source-level execution-flow audit. It does NOT prove that every button works
in a live browser or that each POST succeeds against the user's current database.
The current environment has no installed `frontend/node_modules`, and registry access
was previously unavailable, so `npm ci`, Vite production build, browser automation,
authenticated end-to-end form submissions and backend integration tests were not run.

## Manual runtime smoke test still required
1. Start backend and frontend; sign in as OWNER or MANAGER.
2. Click every sidebar item, then use browser Back and Forward.
3. Open each direct URL (`/sales`, `/customers`, `/suppliers`, `/expenses`,
   `/cashbook`, `/inventory`, `/reports`, `/insights`, `/account`) and refresh it.
4. Create a category, product, SKU, barcode and unit conversion; confirm each appears
   after refresh.
5. Record opening stock; confirm balance and movement appear.
6. Sign in as STAFF and verify read access while write forms show expected authorization
   errors (where applicable).
7. Check DevTools Console and Network for failed requests.

No backend source or Flyway migration was changed during this audit.
