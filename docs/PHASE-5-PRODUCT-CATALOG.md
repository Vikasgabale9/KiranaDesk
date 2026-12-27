# Phase 5 — Product catalog

## Scope delivered

- Shop-scoped product categories.
- Product identity separate from sellable SKU variants.
- Multiple SKUs per product.
- SKU code uniqueness within a shop.
- Multiple barcodes per SKU, with one active primary barcode.
- Barcode lookup constrained to the active shop.
- Immutable base-unit and default-unit definitions per SKU.
- Additional append-only unit conversion records.
- Purchase, selling and minimum selling prices using decimal values.
- Append-only price history for non-null price values.
- HSN, GST rate and tax-inclusive classification fields.
- Soft archival for categories, products and SKUs.
- Audit events for catalog mutations.
- Role-restricted catalog endpoints.
- Search by product name, brand, SKU code, SKU display name and barcode.

## Domain example

Product: Cooking Oil

| SKU | Base unit | Default unit | Conversion |
|---|---|---|---:|
| OIL-1L | ML | BOTTLE | 1,000 |
| OIL-5L | ML | CAN | 5,000 |

Purchase, selling and minimum selling prices are per default selling unit; future inventory quantities will use the base unit. A carton conversion can be added to a SKU without changing the base unit.
For an OIL-1L SKU, a carton of 12 bottles would convert to 12,000 ML.

## Important decisions

1. Product and SKU are distinct.
2. Inventory is not created in this phase.
3. Prices are decimal values, never floating-point.
4. SKU code remains unique even after archival.
5. Barcode uniqueness applies to active barcodes within a shop.
6. A SKU can have multiple active barcodes, but only one active primary barcode.
7. Conversion factors are not updated in place. Historical conversion rows are retained.
8. The base unit and default selling unit cannot be changed after SKU creation.
9. HSN and GST fields are stored for future billing; invoice tax calculation is not implemented here.
10. Product archival archives its active SKUs and deactivates their barcodes.
11. All catalog reads and writes require an active shop context.
12. Staff can read; owners and managers can mutate catalog data. Purchase and minimum selling prices are redacted from staff responses.

## API routes

See `README.md` for the full route list and request examples in `PHASE-5-API-EXAMPLES.md`.

## Known boundary

The inventory module does not yet exist. Therefore this phase cannot verify on-hand quantity before archiving a SKU. Phase 7 must enforce stock-aware archive restrictions before production use.


## Pagination and search

Category, product and SKU collection endpoints use database pagination.
The default page is 0, default size is 20, and maximum size is 100.
Product search runs in the database across product name, brand, SKU code,
SKU display name and active barcode.
