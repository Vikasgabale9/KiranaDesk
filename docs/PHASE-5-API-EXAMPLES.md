# Phase 5 API examples

All requests require `Authorization: Bearer <access-token>` and an active shop selected
through the existing account/shop flow.

## Create a category

`POST /api/v1/catalog/categories`

```json
{
  "name": "Grocery",
  "description": "Daily essentials"
}
```

## Create a product

`POST /api/v1/catalog/products`

```json
{
  "categoryId": "REPLACE_WITH_CATEGORY_UUID",
  "name": "Cooking Oil",
  "brand": "Sample Brand",
  "description": "Refined cooking oil",
  "imageUrl": null
}
```

## Create a sellable SKU

`POST /api/v1/catalog/products/REPLACE_WITH_PRODUCT_UUID/skus`

```json
{
  "skuCode": "OIL-1L",
  "displayName": "Cooking Oil 1 litre bottle",
  "baseUnitCode": "ML",
  "defaultUnitCode": "BOTTLE",
  "defaultUnitToBaseFactor": 1000,
  "purchasePrice": 100.00,
  "sellingPrice": 120.00,
  "minimumSellingPrice": 110.00,
  "hsnCode": "151219",
  "gstRate": 5.00,
  "taxInclusive": true,
  "barcode": "8901234567890",
  "barcodeType": "EAN_13"
}
```

## Add an alternate unit

`POST /api/v1/catalog/skus/REPLACE_WITH_SKU_UUID/unit-conversions`

```json
{
  "unitCode": "CARTON",
  "toBaseFactor": 12000
}
```

The factor means one CARTON contains 12,000 ML for this SKU. SKU prices are per default selling unit (POUCH in this example); future stock quantities use ML. Never assume that
a conversion is the same for every SKU.

## Update prices

`PATCH /api/v1/catalog/skus/REPLACE_WITH_SKU_UUID/prices`

```json
{
  "purchasePrice": 105.00,
  "sellingPrice": 125.00,
  "minimumSellingPrice": 115.00
}
```

The selling price is required. Omitted optional purchase/minimum values are left unchanged.

## Search

`GET /api/v1/catalog/products?q=oil`

Search matches product name, brand, SKU code, SKU display name and active barcode.

## Barcode lookup

`GET /api/v1/catalog/barcodes/lookup?value=8901234567890`

The lookup only searches active barcodes belonging to the selected shop.

## Archive

Use `DELETE` on a category, product or SKU route. The record is archived, not physically
deleted. Archived records can be included in list responses with `includeArchived=true`.


## Pagination

Collection endpoints accept `page` and `size` query parameters. Defaults are
`page=0` and `size=20`; maximum `size` is 100. Product search accepts `q` and
returns a paginated response.
