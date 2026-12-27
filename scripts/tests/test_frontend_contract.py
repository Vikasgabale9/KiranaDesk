#!/usr/bin/env python3
"""Static contract checks for Kirana Desk frontend routes and catalog forms."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[2]
APP = (ROOT / "frontend/src/App.jsx").read_text(encoding="utf-8")
API = (ROOT / "frontend/src/api.js").read_text(encoding="utf-8")

def check(condition, message):
    if not condition:
        raise AssertionError(message)
    print(f"PASS: {message}")

# The main router must have a concrete page component for all routed sections.
check("function DataPage({ page })" in APP, "shared DataPage component exists")
check("page==='products'?<ProductWorkspace/>:<DataPage page={page}/>" in APP,
      "main router renders ProductsWorkspace and DataPage correctly")

route_block = re.search(r"const ROUTE_BY_PAGE = \{(.*?)\};", APP, re.S)
assert route_block, "ROUTE_BY_PAGE not found"
routes = dict(re.findall(r"(\w+):\s*'([^']+)'", route_block.group(1)))
pages_block = re.search(r"const pages = \{(.*?)\n\};", APP, re.S)
assert pages_block, "pages config not found"
for page in ("sales", "customers", "suppliers", "expenses", "cashbook",
             "inventory", "reports", "business"):
    check(page in routes and re.search(rf"\b{page}\s*:", pages_block.group(1)),
          f"{page} has route and page configuration")

check("window.addEventListener('popstate', sync)" in APP,
      "browser back/forward navigation is synchronized")
check("window.history.pushState" in APP, "sidebar navigation updates browser history")
check("try_files $uri $uri/ /index.html;" in (ROOT / "frontend/nginx.conf").read_text(),
      "production Nginx serves SPA deep links")
check("proxy:" in (ROOT / "frontend/vite.config.js").read_text(),
      "Vite development API proxy is configured")

# No inert buttons: each button must navigate, handle a click, submit, or be explicitly disabled.
buttons = re.findall(r"<button\b([^>]*)>", APP)
for index, attrs in enumerate(buttons, 1):
    check(("onClick=" in attrs or "type=\"submit\"" in attrs or
           "type='submit'" in attrs or "disabled" in attrs),
          f"button {index} has an action/submit/disabled state")

# Form submission paths are cross-checked against controller mappings.
form_paths = (
    "/api/v1/catalog/products",
    "/api/v1/catalog/categories",
    "/api/v1/catalog/products/${selectedProduct}/skus",
    "/api/v1/catalog/skus/${selectedSku}/barcodes",
    "/api/v1/catalog/skus/${selectedSku}/unit-conversions",
    "/api/v1/inventory/opening-stock",
)
for path in form_paths:
    check(path in APP, f"frontend form calls {path}")

java_sources = list((ROOT / "src/main/java").rglob("*Controller.java"))
mappings = set()
for source in java_sources:
    text = source.read_text(encoding="utf-8")
    base = re.search(r'@RequestMapping\("([^"]+)"\)', text)
    if not base:
        continue
    for match in re.finditer(r'@(Get|Post|Put|Patch|Delete)Mapping(?:\("([^"]*)"\))?', text):
        verb = match.group(1).upper()
        suffix = match.group(2) or ""
        mappings.add((verb, base.group(1) + suffix))

for path, verb in (
    ("/api/v1/catalog/products", "POST"),
    ("/api/v1/catalog/categories", "POST"),
    ("/api/v1/catalog/products/{productId}/skus", "POST"),
    ("/api/v1/catalog/skus/{skuId}/barcodes", "POST"),
    ("/api/v1/catalog/skus/{skuId}/unit-conversions", "POST"),
    ("/api/v1/inventory/opening-stock", "POST"),
):
    check((verb, path) in mappings, f"backend exposes {verb} {path}")

# Product/SKU selectors and all product-workspace tabs remain wired.
for tab in ("products", "categories", "sku", "barcode", "conversion", "opening"):
    check(f"['{tab}'" in APP, f"product workspace tab {tab} exists")
check("function ProductWorkspace()" in APP, "product workspace component exists")
check("payload?.data" in API, "API client unwraps standard ApiResponse data")
print("All static frontend/backend contract checks passed.")
