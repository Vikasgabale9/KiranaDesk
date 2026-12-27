import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Boxes, CircleDollarSign, Layers, Package, RefreshCw, Trash2 } from 'lucide-react';
import { api } from '../api';
import { ExplainBox, HorizontalBarList } from '../components/Charts';
import { ConfirmationDialog, DataTable, Field, Metric, PageTitle, StatusBadge, iso, money, today, unwrapArray } from '../components/ui';

export function ProductWorkspace({ currency = 'INR' }) {
  const [tab, setTab] = useState('products');
  const [products, setProducts] = useState([]);
  const [categories, setCategories] = useState([]);
  const [movements, setMovements] = useState([]);
  const [balances, setBalances] = useState([]);
  const [selectedProduct, setSelectedProduct] = useState('');
  const [selectedSku, setSelectedSku] = useState('');
  const [skus, setSkus] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [archiveTarget, setArchiveTarget] = useState(null);

  const [category, setCategory] = useState({ name: '', description: '' });
  const [product, setProduct] = useState({ name: '', brand: '', categoryId: '', description: '', imageUrl: '' });
  const [sku, setSku] = useState({
    skuCode: '', displayName: '', baseUnitCode: 'PCS', defaultUnitCode: 'PCS', defaultUnitToBaseFactor: '1',
    purchasePrice: '0', sellingPrice: '0', minimumSellingPrice: '', hsnCode: '', gstRate: '0',
    taxInclusive: false, barcode: '', barcodeType: 'INTERNAL',
  });
  const [barcode, setBarcode] = useState({ barcode: '', barcodeType: 'INTERNAL', primary: true });
  const [conversion, setConversion] = useState({ unitCode: '', toBaseFactor: '1' });
  const [opening, setOpening] = useState({ quantity: '', unitCost: '', receivedDate: iso(today), expiryDate: '', batchNumber: '', reason: 'Initial stock entry' });

  const load = useCallback(async () => {
    setBusy(true);
    setError('');
    try {
      const [p, c, m, b] = await Promise.all([
        api('/api/v1/catalog/products?size=100'),
        api('/api/v1/catalog/categories?size=100'),
        api('/api/v1/inventory/movements'),
        api('/api/v1/inventory/balances'),
      ]);
      setProducts(unwrapArray(p));
      setCategories(unwrapArray(c));
      setMovements(unwrapArray(m));
      setBalances(unwrapArray(b));
    } catch (e) {
      setError(e.message || 'Unable to load catalog data.');
    } finally {
      setBusy(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  useEffect(() => {
    setSelectedSku('');
    if (!selectedProduct) { setSkus([]); return; }
    api(`/api/v1/catalog/products/${selectedProduct}/skus?size=100`)
      .then(v => setSkus(unwrapArray(v)))
      .catch(e => setError(e.message));
  }, [selectedProduct]);

  const categoryMap = useMemo(() => Object.fromEntries(categories.map(c => [c.id, c.name])), [categories]);

  const enrichedProducts = useMemo(() => products.map(p => ({
    ...p,
    categoryName: categoryMap[p.categoryId] || 'Uncategorized',
  })), [products, categoryMap]);

  const enrichedBalances = useMemo(() => balances.map(b => {
    const qty = Number(b.quantityOnHand ?? 0);
    const stockStatus = qty <= 0 ? 'OUT_OF_STOCK' : qty <= 10 ? 'LOW_STOCK' : 'IN_STOCK';
    return { ...b, stockStatus };
  }), [balances]);

  async function submitRequest(path, method, body, success, after) {
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const result = await api(path, { method, body });
      setMessage(success);
      if (after) after(result);
      await load();
      if (selectedProduct) {
        const current = await api(`/api/v1/catalog/products/${selectedProduct}/skus?size=100`);
        setSkus(unwrapArray(current));
      }
    } catch (e) {
      setError(e.message || 'Request failed.');
    } finally {
      setBusy(false);
    }
  }

  async function confirmArchive() {
    if (!archiveTarget) return;
    setBusy(true);
    try {
      await api(archiveTarget.url, { method: 'DELETE' });
      setMessage(archiveTarget.doneMsg);
      setArchiveTarget(null);
      await load();
    } catch (e) {
      setError(e.message || 'Unable to archive item.');
    } finally {
      setBusy(false);
    }
  }

  const setForm = setter => e => setter(v => ({ ...v, [e.target.name]: e.target.type === 'checkbox' ? e.target.checked : e.target.value }));
  const selectedSkuRow = skus.find(x => x.id === selectedSku);
  const totalStockValue = balances.reduce((s, b) => s + Number(b.inventoryValue ?? 0), 0);

  const stockValueBars = [...balances]
    .sort((a, b) => Number(b.inventoryValue ?? 0) - Number(a.inventoryValue ?? 0))
    .slice(0, 6)
    .map(b => ({
      key: b.skuId,
      label: `${b.skuName || b.skuCode}`,
      value: Number(b.inventoryValue ?? 0),
      sub: `On hand: ${Number(b.quantityOnHand ?? 0)} ${b.baseUnitCode || ''}`,
    }));

  const tabs = [
    ['products', 'Products'],
    ['categories', 'Categories'],
    ['sku', 'SKU / Variants'],
    ['barcode', 'Barcodes'],
    ['conversion', 'Unit Conversions'],
    ['opening', 'Opening Stock & Balances'],
  ];

  const productColumns = [
    {
      key: 'name',
      label: 'Product',
      render: (v, row) => (
        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
          {row.imageUrl
            ? <img src={row.imageUrl} alt={v} className="thumb-img" onError={e => { e.currentTarget.style.display = 'none'; }} />
            : <div className="avatar" style={{ width: 32, height: 32, flexBasis: 32, fontSize: 12, borderRadius: 8 }}>{String(v || 'P').slice(0, 1).toUpperCase()}</div>}
          <div>
            <strong>{v}</strong>
            {row.brand && <div style={{ fontSize: 11.5, color: 'var(--muted)' }}>{row.brand}</div>}
          </div>
        </div>
      ),
    },
    { key: 'categoryName', label: 'Category' },
    { key: 'description', label: 'Description' },
    { key: 'status', label: 'Status', render: v => <StatusBadge value={v} /> },
  ];

  const balanceColumns = [
    { key: 'skuName', label: 'SKU' },
    { key: 'skuCode', label: 'Code' },
    { key: 'quantityOnHand', label: 'Available Stock', render: (v, r) => <span className="cell-num">{Number(v ?? 0)} {r.baseUnitCode || ''}</span> },
    { key: 'inventoryValue', label: 'Stock Value', render: v => <span className="cell-num">{money(v, currency)}</span> },
    { key: 'stockStatus', label: 'Stock Status', render: v => <StatusBadge value={v} /> },
  ];

  return (
    <>
      <PageTitle
        title="Products & stock"
        subtitle="Manage your catalog, sellable SKUs, barcodes, unit conversions, and stock balances."
        action={<button className="outline" onClick={load} disabled={busy}><RefreshCw size={15} /> Refresh</button>}
      />
      {error && <div className="alert error">{error}</div>}
      {message && <div className="alert success">{message}</div>}

      <div className="metrics-grid" style={{ marginBottom: 18 }}>
        <Metric title="Products" value={String(products.length)} note="Active catalog items" icon={Package} />
        <Metric title="Categories" value={String(categories.length)} note="Product groups" icon={Layers} tone="blue" />
        <Metric title="Stocked SKUs" value={String(balances.length)} note="Tracked inventory items" icon={Boxes} tone="purple" />
        <Metric title="Inventory value" value={money(totalStockValue, currency)} note="Current FIFO stock cost" icon={CircleDollarSign} />
      </div>

      {stockValueBars.length > 0 && (
        <div style={{ marginBottom: 18 }}>
          <HorizontalBarList title="Top stock value by SKU" subtitle="Highest value inventory on hand" items={stockValueBars} color="indigo" currency={currency} />
        </div>
      )}

      <ExplainBox title="Catalog setup order" tone="info">
        Create a <strong>Product</strong> → add its <strong>SKU / variant</strong> (with price, GST, and unit factor) → record <strong>Opening stock</strong> once before billing.
      </ExplainBox>

      <div className="workspace-tabs" role="tablist" aria-label="Product management sections">
        {tabs.map(([id, label]) => (
          <button key={id} role="tab" aria-selected={tab === id} className={tab === id ? 'selected' : ''} onClick={() => setTab(id)}>{label}</button>
        ))}
      </div>

      {tab === 'products' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Add product</h2><p>Create the product master record before adding its SKU and stock.</p></div><Package size={20} /></div>
            <form className="action-form" onSubmit={e => { e.preventDefault(); submitRequest('/api/v1/catalog/products', 'POST', { ...product, categoryId: product.categoryId || null }, 'Product created. Add a SKU in the SKU / Variants tab.', r => { setSelectedProduct(r?.id || ''); setProduct({ name: '', brand: '', categoryId: '', description: '', imageUrl: '' }); }); }}>
              <div className="form-grid">
                <Field label="Product name *" name="name" value={product.name} onChange={setForm(setProduct)} required maxLength={160} placeholder="e.g. Basmati Rice" />
                <Field label="Brand" name="brand" value={product.brand} onChange={setForm(setProduct)} maxLength={120} placeholder="e.g. India Gate" />
                <label className="field"><span>Category</span><select name="categoryId" value={product.categoryId} onChange={setForm(setProduct)}><option value="">No category</option>{categories.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}</select></label>
                <Field label="Image URL" name="imageUrl" type="url" value={product.imageUrl} onChange={setForm(setProduct)} maxLength={1000} placeholder="https://…" />
                <label className="field field-wide"><span>Description</span><textarea name="description" value={product.description} onChange={setForm(setProduct)} maxLength={1000} rows="2" placeholder="Product details" /></label>
              </div>
              <button className="primary" disabled={busy || !product.name.trim()}>{busy ? 'Saving…' : 'Create product'}</button>
            </form>
          </section>

          <DataTable
            title="Product Catalog"
            rows={enrichedProducts}
            columns={productColumns}
            loading={busy}
            empty="No products yet. Create your first product above."
            filters={[{ key: 'categoryName', label: 'Categories', options: categories.map(c => c.name) }]}
            exportFilename="products.csv"
            rowActions={row => (
              <button
                type="button"
                className="outline small-btn"
                onClick={() => setArchiveTarget({ url: `/api/v1/catalog/products/${row.id}`, title: 'Archive product?', message: `Archive "${row.name}"?`, doneMsg: 'Product archived.' })}
              >
                <Trash2 size={13} /> Archive
              </button>
            )}
          />
        </>
      )}

      {tab === 'categories' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Create category</h2><p>Organize products into shop categories.</p></div><Layers size={20} /></div>
            <form className="action-form" onSubmit={e => { e.preventDefault(); submitRequest('/api/v1/catalog/categories', 'POST', category, 'Category created.', () => setCategory({ name: '', description: '' })); }}>
              <div className="form-grid">
                <Field label="Category name *" name="name" value={category.name} onChange={setForm(setCategory)} required maxLength={100} placeholder="e.g. Staples" />
                <Field label="Description" name="description" value={category.description} onChange={setForm(setCategory)} maxLength={500} placeholder="Rice, wheat, pulses…" />
              </div>
              <button className="primary" disabled={busy || !category.name.trim()}>Create category</button>
            </form>
          </section>
          <DataTable title="Categories" rows={categories} loading={busy} empty="No categories created." />
        </>
      )}

      {tab === 'sku' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Create SKU / variant</h2><p>A product can have multiple sellable pack sizes or variants.</p></div><Boxes size={20} /></div>
            <form className="action-form" onSubmit={e => { e.preventDefault(); submitRequest(`/api/v1/catalog/products/${selectedProduct}/skus`, 'POST', { ...sku, defaultUnitToBaseFactor: Number(sku.defaultUnitToBaseFactor), purchasePrice: sku.purchasePrice === '' ? null : Number(sku.purchasePrice), sellingPrice: Number(sku.sellingPrice), minimumSellingPrice: sku.minimumSellingPrice === '' ? null : Number(sku.minimumSellingPrice), gstRate: Number(sku.gstRate), barcode: sku.barcode || null, barcodeType: sku.barcode ? sku.barcodeType : null }, 'SKU created successfully.', r => { setSelectedSku(r?.id || ''); setSku({ skuCode: '', displayName: '', baseUnitCode: 'PCS', defaultUnitCode: 'PCS', defaultUnitToBaseFactor: '1', purchasePrice: '0', sellingPrice: '0', minimumSellingPrice: '', hsnCode: '', gstRate: '0', taxInclusive: false, barcode: '', barcodeType: 'INTERNAL' }); }); }}>
              <div className="form-grid">
                <label className="field field-wide"><span>Product *</span><select value={selectedProduct} onChange={e => setSelectedProduct(e.target.value)} required><option value="">Select product</option>{products.map(p => <option key={p.id} value={p.id}>{p.name}{p.brand ? ` · ${p.brand}` : ''}</option>)}</select></label>
                <Field label="SKU code *" name="skuCode" value={sku.skuCode} onChange={setForm(setSku)} required maxLength={64} placeholder="RICE-BASM-1KG" />
                <Field label="Variant display name *" name="displayName" value={sku.displayName} onChange={setForm(setSku)} required maxLength={160} placeholder="Basmati Rice 1 kg" />
                <Field label="Base unit code *" name="baseUnitCode" value={sku.baseUnitCode} onChange={setForm(setSku)} required maxLength={12} placeholder="GRAM" />
                <Field label="Default unit code *" name="defaultUnitCode" value={sku.defaultUnitCode} onChange={setForm(setSku)} required maxLength={12} placeholder="KG" />
                <Field label="Default unit to base factor *" name="defaultUnitToBaseFactor" type="number" step="0.000001" min="0.000001" value={sku.defaultUnitToBaseFactor} onChange={setForm(setSku)} required />
                <Field label="Purchase price" name="purchasePrice" type="number" min="0" step="0.0001" value={sku.purchasePrice} onChange={setForm(setSku)} />
                <Field label="Selling price *" name="sellingPrice" type="number" min="0" step="0.0001" value={sku.sellingPrice} onChange={setForm(setSku)} required />
                <Field label="Minimum selling price" name="minimumSellingPrice" type="number" min="0" step="0.0001" value={sku.minimumSellingPrice} onChange={setForm(setSku)} />
                <Field label="HSN code" name="hsnCode" value={sku.hsnCode} onChange={setForm(setSku)} placeholder="4, 6 or 8 digits" />
                <Field label="GST rate (%) *" name="gstRate" type="number" min="0" max="100" step="0.01" value={sku.gstRate} onChange={setForm(setSku)} required />
                <Field label="Barcode (optional)" name="barcode" value={sku.barcode} onChange={setForm(setSku)} maxLength={64} />
                <label className="field"><span>Barcode type</span><select name="barcodeType" value={sku.barcodeType} onChange={setForm(setSku)}>{['EAN_13', 'UPC_A', 'INTERNAL', 'OTHER'].map(x => <option key={x}>{x}</option>)}</select></label>
                <label className="check-field"><input type="checkbox" name="taxInclusive" checked={sku.taxInclusive} onChange={setForm(setSku)} /> Prices include tax</label>
              </div>
              <button className="primary" disabled={busy || !selectedProduct || !sku.skuCode.trim() || !sku.displayName.trim()}>Create SKU</button>
            </form>
          </section>
          {selectedProduct && <DataTable title="SKUs for Selected Product" rows={skus} loading={busy} empty="No variants for this product yet." />}
        </>
      )}

      {tab === 'barcode' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Assign barcode</h2><p>Attach a barcode to an existing SKU.</p></div></div>
            <form className="action-form" onSubmit={e => { e.preventDefault(); submitRequest(`/api/v1/catalog/skus/${selectedSku}/barcodes`, 'POST', barcode, 'Barcode assigned.', () => setBarcode({ barcode: '', barcodeType: 'INTERNAL', primary: true })); }}>
              <div className="form-grid">
                <label className="field field-wide"><span>Product *</span><select value={selectedProduct} onChange={e => setSelectedProduct(e.target.value)} required><option value="">Select product</option>{products.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}</select></label>
                <label className="field field-wide"><span>SKU / variant *</span><select value={selectedSku} onChange={e => setSelectedSku(e.target.value)} required><option value="">Select SKU</option>{skus.map(s => <option key={s.id} value={s.id}>{s.displayName} · {s.skuCode}</option>)}</select></label>
                <Field label="Barcode *" name="barcode" value={barcode.barcode} onChange={setForm(setBarcode)} required minLength={3} maxLength={64} />
                <label className="field"><span>Barcode type *</span><select name="barcodeType" value={barcode.barcodeType} onChange={setForm(setBarcode)}>{['EAN_13', 'UPC_A', 'INTERNAL', 'OTHER'].map(x => <option key={x}>{x}</option>)}</select></label>
                <label className="check-field"><input type="checkbox" name="primary" checked={barcode.primary} onChange={setForm(setBarcode)} /> Primary barcode</label>
              </div>
              <button className="primary" disabled={busy || !selectedSku || !barcode.barcode.trim()}>Assign barcode</button>
            </form>
          </section>
          {selectedSkuRow && <DataTable title="Assigned Barcodes" rows={selectedSkuRow.barcodes || []} empty="No barcode assigned to this SKU." />}
        </>
      )}

      {tab === 'conversion' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Add unit conversion</h2><p>Define how a sale or purchase unit converts to the SKU base unit.</p></div></div>
            <form className="action-form" onSubmit={e => { e.preventDefault(); submitRequest(`/api/v1/catalog/skus/${selectedSku}/unit-conversions`, 'POST', { ...conversion, toBaseFactor: Number(conversion.toBaseFactor) }, 'Unit conversion added.', () => setConversion({ unitCode: '', toBaseFactor: '1' })); }}>
              <div className="form-grid">
                <label className="field field-wide"><span>Product *</span><select value={selectedProduct} onChange={e => setSelectedProduct(e.target.value)} required><option value="">Select product</option>{products.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}</select></label>
                <label className="field field-wide"><span>SKU / variant *</span><select value={selectedSku} onChange={e => setSelectedSku(e.target.value)} required><option value="">Select SKU</option>{skus.map(s => <option key={s.id} value={s.id}>{s.displayName} · {s.skuCode}</option>)}</select></label>
                <Field label="Unit code *" name="unitCode" value={conversion.unitCode} onChange={setForm(setConversion)} required maxLength={12} placeholder="BOX" />
                <Field label="To base factor *" name="toBaseFactor" type="number" step="0.000001" min="0.000001" value={conversion.toBaseFactor} onChange={setForm(setConversion)} required placeholder="e.g. 12" />
              </div>
              <button className="primary" disabled={busy || !selectedSku || !conversion.unitCode.trim()}>Add conversion</button>
            </form>
          </section>
          {selectedSkuRow && <DataTable title="Unit Conversions" rows={selectedSkuRow.conversions || []} empty="No unit conversions defined." />}
        </>
      )}

      {tab === 'opening' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Record opening stock</h2><p>Enter initial stock once when onboarding your shop (in base units).</p></div><Boxes size={20} /></div>
            <form className="action-form" onSubmit={e => { e.preventDefault(); submitRequest('/api/v1/inventory/opening-stock', 'POST', { skuId: selectedSku, quantity: Number(opening.quantity), unitCost: Number(opening.unitCost), receivedDate: opening.receivedDate, expiryDate: opening.expiryDate || null, batchNumber: opening.batchNumber || null, reason: opening.reason }, 'Opening stock recorded.', () => setOpening({ quantity: '', unitCost: '', receivedDate: iso(today), expiryDate: '', batchNumber: '', reason: 'Initial stock entry' })); }}>
              <div className="form-grid">
                <label className="field field-wide"><span>Product *</span><select value={selectedProduct} onChange={e => setSelectedProduct(e.target.value)} required><option value="">Select product</option>{products.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}</select></label>
                <label className="field field-wide"><span>SKU / variant *</span><select value={selectedSku} onChange={e => setSelectedSku(e.target.value)} required><option value="">Select SKU</option>{skus.map(s => <option key={s.id} value={s.id}>{s.displayName} · {s.skuCode}</option>)}</select></label>
                <Field label="Opening quantity (base units) *" name="quantity" type="number" min="0.000001" step="0.000001" value={opening.quantity} onChange={setForm(setOpening)} required />
                <Field label="Unit cost (per base unit) *" name="unitCost" type="number" min="0" step="0.0001" value={opening.unitCost} onChange={setForm(setOpening)} required />
                <Field label="Received date *" name="receivedDate" type="date" value={opening.receivedDate} onChange={setForm(setOpening)} required />
                <Field label="Expiry date" name="expiryDate" type="date" value={opening.expiryDate} onChange={setForm(setOpening)} />
                <Field label="Batch number" name="batchNumber" value={opening.batchNumber} onChange={setForm(setOpening)} maxLength={60} />
                <Field label="Reason *" name="reason" value={opening.reason} onChange={setForm(setOpening)} required maxLength={500} />
              </div>
              <button className="primary" disabled={busy || !selectedSku || !opening.quantity || !opening.unitCost}>Record opening stock</button>
            </form>
          </section>
          <DataTable
            title="Current Inventory Balances"
            rows={enrichedBalances}
            columns={balanceColumns}
            loading={busy}
            empty="No stock balances recorded yet."
            filters={[{ key: 'stockStatus', label: 'Stock Status', options: ['IN_STOCK', 'LOW_STOCK', 'OUT_OF_STOCK'] }]}
            exportFilename="inventory-balances.csv"
          />
          <DataTable title="Recent Stock Movements" rows={movements} loading={busy} empty="No stock movements yet." exportFilename="stock-movements.csv" />
        </>
      )}

      <ConfirmationDialog
        open={Boolean(archiveTarget)}
        title={archiveTarget?.title}
        message={archiveTarget?.message}
        confirmLabel="Archive"
        danger
        busy={busy}
        onConfirm={confirmArchive}
        onCancel={() => setArchiveTarget(null)}
      />
    </>
  );
}
