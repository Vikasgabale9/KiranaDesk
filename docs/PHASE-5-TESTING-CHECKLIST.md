# Phase 5 testing checklist

## Database migration

- [ ] Flyway applies V1, V2 and V3 in order.
- [ ] All six catalog tables exist.
- [ ] Composite shop-scoped foreign keys reject cross-shop references.
- [ ] Active category names are unique within a shop.
- [ ] SKU codes are unique within a shop, including archived SKUs.
- [ ] Active barcodes are unique within a shop.
- [ ] At most one active primary barcode exists per SKU.
- [ ] At most one active default conversion exists per SKU.
- [ ] Conversion factors and prices reject negative or zero values as appropriate.

## Categories and products

- [ ] Create, list, update and archive category.
- [ ] Duplicate active category name returns conflict.
- [ ] Archived category can be recreated with the same name.
- [ ] Create product with and without category.
- [ ] Product cannot reference a category from another shop.
- [ ] Archived category cannot be assigned to a new/updated product.
- [ ] Product search matches name and brand.
- [ ] Product archive also archives active SKUs.
- [ ] Archived products remain retrievable with includeArchived=true.

## SKUs

- [ ] Create a product with multiple SKUs.
- [ ] Duplicate SKU code is rejected within the same shop.
- [ ] Same SKU code is allowed in a different shop.
- [ ] Selling price cannot be negative.
- [ ] Minimum selling price cannot exceed selling price.
- [ ] HSN accepts 4, 6 or 8 digits.
- [ ] GST rate is between 0 and 100.
- [ ] Tax-inclusive flag is retained.
- [ ] Base and default units are normalized and immutable.
- [ ] A base/default unit factor must be exactly 1 when both units match.

## Barcodes

- [ ] Create a SKU with its first primary barcode.
- [ ] Add secondary barcode.
- [ ] Promote another barcode to primary.
- [ ] Only one active primary barcode remains.
- [ ] Duplicate active barcode in the same shop returns conflict.
- [ ] EAN-13 and UPC-A check digits are validated.\n- [ ] Barcode lookup returns the matching SKU.
- [ ] Barcode lookup from another shop does not reveal the SKU.
- [ ] Deactivating primary barcode promotes another active barcode if available.
- [ ] Archived SKU barcode is no longer resolvable.

## Unit conversions

- [ ] Base unit conversion is exactly 1.
- [ ] Default selling unit conversion is stored.
- [ ] Add an alternate unit conversion.
- [ ] Zero and negative factors are rejected.
- [ ] Duplicate active unit code is rejected.
- [ ] Alternate conversion can be deactivated.
- [ ] Default and base conversions cannot be deactivated.
- [ ] Old conversion rows remain stored after deactivation.
- [ ] A deactivated unit code can be re-added with a new factor.

## Price history

- [ ] Initial purchase price is recorded when supplied.
- [ ] Initial selling price is recorded.
- [ ] Initial minimum selling price is recorded when supplied.
- [ ] Price changes create history rows.
- [ ] Unchanged prices do not create duplicate history rows.
- [ ] History is scoped to the active shop.
- [ ] Price values use exact decimal storage.

## Authorization and isolation

- [ ] Owner can mutate catalog.
- [ ] Manager can mutate catalog.
- [ ] Staff can read catalog.
- [ ] Staff cannot create, update or archive catalog records.\n- [ ] Staff responses do not expose purchase or minimum selling prices.
- [ ] User from another shop cannot read or mutate the record by guessing its UUID.
- [ ] Missing active shop context is rejected.

## Final operational checks

- [ ] Full Maven test suite passes.
- [ ] Application starts against a fresh database.
- [ ] Application starts against an existing database migrated from V1 and V2.
- [ ] API documentation lists catalog routes.
- [ ] No secrets or local credentials are committed.

## Pagination

- [ ] Categories, products and SKUs return page metadata.
- [ ] Default page is zero and default size is 20.
- [ ] Page size above 100 is rejected with HTTP 400.
- [ ] Product search is performed in the database and paginated.
