# Product catalog UI

The Products & stock workspace now exposes six tabs:

1. Products — create product master records and search the product catalog.
2. Categories — create and list product categories.
3. SKU / variants — create sellable SKU variants with unit, prices, HSN/GST and optional initial barcode.
4. Barcodes — assign a barcode to an existing SKU.
5. Unit conversions — define a conversion unit and factor against the SKU base unit.
6. Opening stock — record opening quantity, unit cost, received date, optional expiry/batch and reason.

All forms call the existing `/api/v1/catalog/...` and `/api/v1/inventory/opening-stock` endpoints.
The current backend authorizes catalog and opening-stock writes for OWNER and MANAGER roles.
A user with a STAFF role can view records but will receive the backend authorization response if they try to submit a write.

Suggested setup sequence:
- Create categories.
- Create products.
- Create one or more SKUs for each product.
- Assign any additional barcodes and unit conversions.
- Record opening stock for each SKU.

The app favicon is `frontend/public/kirana-desk-favicon.svg` and is referenced by `frontend/index.html`.

No Flyway migrations or backend source files were modified.
