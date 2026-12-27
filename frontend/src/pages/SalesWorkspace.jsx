import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Barcode, CircleDollarSign, CreditCard, Eye, Plus, Printer, Receipt, RefreshCw, RotateCcw, ShoppingBag, Trash2 } from 'lucide-react';
import { api } from '../api';
import { ExplainBox } from '../components/Charts';
import { DataTable, DetailsDrawer, Field, Metric, PageTitle, StatusBadge, iso, money, newIdempotencyKey, today, unwrapArray } from '../components/ui';

export function SalesWorkspace({ currency = 'INR' }) {
  const [tab, setTab] = useState('invoices');
  const [products, setProducts] = useState([]);
  const [selectedProduct, setSelectedProduct] = useState('');
  const [skus, setSkus] = useState([]);
  const [selectedSkuId, setSelectedSkuId] = useState('');
  const [customers, setCustomers] = useState([]);
  const [invoices, setInvoices] = useState([]);
  const [selectedInvoice, setSelectedInvoice] = useState(null);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [barcodeInput, setBarcodeInput] = useState('');
  const [cart, setCart] = useState([]);
  const [saleForm, setSaleForm] = useState({
    invoiceDate: iso(today),
    customerId: '',
    paymentMethod: 'CASH',
    paidAmount: '0.00',
    paidManually: false,
    paymentReference: '',
    notes: '',
  });
  const [returnForm, setReturnForm] = useState({
    returnDate: iso(today),
    reasonCode: 'DAMAGED',
    reason: '',
    salesInvoiceItemId: '',
    quantity: '1',
    acceptedQuantity: '1',
    rejectedQuantity: '0',
  });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    setBusy(true);
    setError('');
    try {
      const [p, c, inv] = await Promise.all([
        api('/api/v1/catalog/products?size=100'),
        api('/api/v1/customers'),
        api('/api/v1/sales/invoices'),
      ]);
      setProducts(unwrapArray(p));
      setCustomers(unwrapArray(c));
      setInvoices(unwrapArray(inv));
    } catch (e) {
      setError(e.message || 'Unable to load sales workspace.');
    } finally {
      setBusy(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  useEffect(() => {
    setSelectedSkuId('');
    if (!selectedProduct) { setSkus([]); return; }
    api(`/api/v1/catalog/products/${selectedProduct}/skus?size=100`)
      .then(v => {
        const list = unwrapArray(v);
        setSkus(list);
        if (list.length === 1) setSelectedSkuId(list[0].id);
      })
      .catch(e => setError(e.message));
  }, [selectedProduct]);

  const customerMap = useMemo(() => Object.fromEntries(customers.map(c => [c.id, c.name])), [customers]);

  const enrichedInvoices = useMemo(() => invoices.map(inv => ({
    ...inv,
    customerName: inv.customerId ? (customerMap[inv.customerId] || 'Customer') : 'Walk-in',
  })), [invoices, customerMap]);

  const addSkuToCart = sku => {
    if (!sku) return;
    setCart(prev => {
      const idx = prev.findIndex(item => item.skuId === sku.id);
      if (idx >= 0) {
        return prev.map((item, i) => i === idx ? { ...item, quantity: String(Number(item.quantity || 0) + 1) } : item);
      }
      const unitOptions = [sku.defaultUnitCode, sku.baseUnitCode, ...(sku.conversions || []).map(c => c.unitCode)]
        .filter((v, i, arr) => v && arr.indexOf(v) === i);
      const unitFactors = { [sku.baseUnitCode]: 1 };
      for (const conv of sku.conversions || []) {
        if (conv.active !== false) unitFactors[conv.unitCode] = Number(conv.toBaseFactor || 1);
      }
      const defaultFactor = Number(
        unitFactors[sku.defaultUnitCode]
        ?? (sku.conversions || []).find(c => c.defaultUnit)?.toBaseFactor
        ?? 1
      );
      return [
        ...prev,
        {
          skuId: sku.id,
          label: `${sku.displayName} (${sku.skuCode})`,
          unitCode: sku.defaultUnitCode || sku.baseUnitCode || 'PCS',
          unitOptions,
          unitFactors,
          defaultFactor,
          unitPrice: Number(sku.sellingPrice ?? 0),
          gstRate: Number(sku.gstRate ?? 0),
          taxInclusive: Boolean(sku.taxInclusive),
          quantity: '1',
          discountAmount: '0',
        },
      ];
    });
    setError('');
  };

  async function lookupBarcode(e) {
    e.preventDefault();
    if (!barcodeInput.trim()) return;
    setBusy(true);
    setError('');
    try {
      const sku = await api(`/api/v1/catalog/barcodes/lookup?barcode=${encodeURIComponent(barcodeInput.trim())}`);
      addSkuToCart(sku);
      setBarcodeInput('');
      setMessage(`Added ${sku.displayName} from barcode.`);
    } catch (err) {
      setError(err.message || 'Barcode not found.');
    } finally {
      setBusy(false);
    }
  }

  const totals = useMemo(() => {
    let taxableTotal = 0;
    let taxTotal = 0;
    let grandTotal = 0;
    for (const item of cart) {
      const selectedFactor = Number(item.unitFactors?.[item.unitCode] ?? item.defaultFactor ?? 1);
      const priceMultiplier = item.defaultFactor ? selectedFactor / item.defaultFactor : 1;
      const gross = item.unitPrice * priceMultiplier * Number(item.quantity || 0);
      const net = Math.max(0, gross - Number(item.discountAmount || 0));
      const rate = Number(item.gstRate || 0);
      const tax = item.taxInclusive ? (net * rate) / (100 + rate) : (net * rate) / 100;
      const lineTotal = item.taxInclusive ? net : net + tax;
      taxableTotal += net;
      taxTotal += tax;
      grandTotal += lineTotal;
    }
    return { taxableTotal, taxTotal, grandTotal };
  }, [cart]);
  const estimatedTotal = totals.grandTotal;

  useEffect(() => {
    if (!saleForm.paidManually) {
      setSaleForm(f => ({ ...f, paidAmount: estimatedTotal.toFixed(2) }));
    }
  }, [estimatedTotal, saleForm.paidManually]);

  async function submitSale(e) {
    e.preventDefault();
    if (cart.length === 0) { setError('Add at least one item to the sale.'); return; }
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const payload = {
        invoiceDate: saleForm.invoiceDate,
        customerId: saleForm.customerId || null,
        idempotencyKey: newIdempotencyKey('sale'),
        notes: saleForm.notes || null,
        paidAmount: Number(saleForm.paidAmount || 0),
        paymentMethod: saleForm.paymentMethod,
        paymentReference: saleForm.paymentReference || null,
        items: cart.map(item => ({
          skuId: item.skuId,
          unitCode: item.unitCode,
          quantity: Number(item.quantity),
          discountAmount: Number(item.discountAmount || 0),
        })),
      };
      const created = await api('/api/v1/sales/invoices', { method: 'POST', body: payload });
      setMessage(`Sale completed. Invoice ${created?.invoiceNumber || created?.id || ''} created.`);
      setCart([]);
      setSaleForm(f => ({ ...f, paidAmount: '0.00', paidManually: false, paymentReference: '', notes: '' }));
      setSelectedInvoice(created || null);
      await load();
    } catch (err) {
      setError(err.message || 'Unable to complete sale.');
    } finally {
      setBusy(false);
    }
  }

  async function inspectInvoice(row) {
    const id = row.id || row.invoiceId;
    if (!id) return;
    setBusy(true);
    setError('');
    try {
      const detail = await api(`/api/v1/sales/invoices/${id}`);
      setSelectedInvoice(detail);
      setDrawerOpen(true);
      const firstItem = detail?.items?.[0];
      setReturnForm(f => ({ ...f, salesInvoiceItemId: firstItem?.id || '' }));
    } catch (err) {
      setError(err.message || 'Unable to load invoice details.');
    } finally {
      setBusy(false);
    }
  }

  async function submitReturn(e) {
    e.preventDefault();
    if (!selectedInvoice?.id || !returnForm.salesInvoiceItemId) {
      setError('Select an invoice and item to return.');
      return;
    }
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api(`/api/v1/sales/invoices/${selectedInvoice.id}/returns`, {
        method: 'POST',
        body: {
          returnDate: returnForm.returnDate,
          reasonCode: returnForm.reasonCode,
          reason: returnForm.reason || null,
          items: [{
            salesInvoiceItemId: returnForm.salesInvoiceItemId,
            quantity: Number(returnForm.quantity),
            acceptedQuantity: Number(returnForm.acceptedQuantity),
            rejectedQuantity: Number(returnForm.rejectedQuantity),
          }],
        },
      });
      setMessage('Sales return recorded.');
      await inspectInvoice(selectedInvoice);
      await load();
    } catch (err) {
      setError(err.message || 'Unable to record sales return.');
    } finally {
      setBusy(false);
    }
  }

  const totalSalesAmount = invoices.reduce((s, inv) => s + Number(inv.totalAmount ?? 0), 0);
  const totalCollected = invoices.reduce((s, inv) => s + Number(inv.paidAmount ?? 0), 0);
  const totalDue = invoices.reduce((s, inv) => s + Number(inv.dueAmount ?? 0), 0);

  const invoiceColumns = [
    { key: 'invoiceNumber', label: 'Invoice #' },
    { key: 'customerName', label: 'Customer' },
    { key: 'invoiceDate', label: 'Invoice Date' },
    { key: 'totalAmount', label: 'Total', render: v => <span className="cell-num">{money(v, currency)}</span> },
    { key: 'paidAmount', label: 'Paid', render: v => <span className="cell-num">{money(v, currency)}</span> },
    { key: 'dueAmount', label: 'Outstanding', render: v => <span className="cell-num">{money(v, currency)}</span> },
    { key: 'status', label: 'Status', render: v => <StatusBadge value={v} /> },
  ];

  return (
    <>
      <PageTitle
        title="Sales & invoices"
        subtitle="Create new sales bills, inspect invoices, print receipts, and process customer returns."
        action={
          <div className="inline-actions">
            <button className="primary" onClick={() => setTab('new')}><Plus size={15} /> New Sale</button>
            <button className="outline" onClick={load} disabled={busy}><RefreshCw size={15} /> Refresh</button>
          </div>
        }
      />
      {error && <div className="alert error">{error}</div>}
      {message && <div className="alert success">{message}</div>}

      <div className="metrics-grid" style={{ marginBottom: 18 }}>
        <Metric title="Total invoices" value={String(invoices.length)} note="Completed sales bills" icon={Receipt} />
        <Metric title="Gross sales value" value={money(totalSalesAmount, currency)} note="Total billed amount" icon={ShoppingBag} tone="blue" />
        <Metric title="Amount collected" value={money(totalCollected, currency)} note="Paid at counter / later" icon={CircleDollarSign} />
        <Metric title="Credit pending" value={money(totalDue, currency)} note="Unpaid customer balance" icon={CreditCard} tone="orange" />
      </div>

      <ExplainBox title="Billing & stock rules" tone="info">
        Paid amount auto-fills with the full bill total for walk-in sales. To sell on credit (partial or ₹0 payment), select a customer first. Stock is deducted automatically using FIFO batches.
      </ExplainBox>

      <div className="workspace-tabs" role="tablist">
        <button role="tab" aria-selected={tab === 'invoices'} className={tab === 'invoices' ? 'selected' : ''} onClick={() => setTab('invoices')}>Invoices & Returns</button>
        <button role="tab" aria-selected={tab === 'new'} className={tab === 'new' ? 'selected' : ''} onClick={() => setTab('new')}>New Sale / POS</button>
      </div>

      {tab === 'invoices' && (
        <DataTable
          title="Sales Invoices"
          rows={enrichedInvoices}
          columns={invoiceColumns}
          loading={busy}
          empty="No sales invoices yet."
          filters={[{ key: 'status', label: 'Statuses', options: ['PAID', 'PARTIALLY_PAID', 'CREDIT', 'RETURNED'] }]}
          exportFilename="sales-invoices.csv"
          onRowClick={inspectInvoice}
          selectedId={selectedInvoice?.id}
          rowActions={row => (
            <button type="button" className="outline small-btn" onClick={() => inspectInvoice(row)}>
              <Eye size={13} /> View
            </button>
          )}
        />
      )}

      {tab === 'new' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head">
              <div><h2>Add items to bill</h2><p>Scan/enter a barcode or select a product and SKU.</p></div>
              <Barcode size={20} />
            </div>
            <form className="action-form" onSubmit={lookupBarcode}>
              <div className="form-grid">
                <Field label="Barcode lookup" value={barcodeInput} onChange={e => setBarcodeInput(e.target.value)} placeholder="Scan or type barcode" />
                <div className="field" style={{ justifyContent: 'end' }}>
                  <span>&nbsp;</span>
                  <button type="submit" className="outline" disabled={busy || !barcodeInput.trim()}>Add by barcode</button>
                </div>
                <label className="field">
                  <span>Product</span>
                  <select value={selectedProduct} onChange={e => setSelectedProduct(e.target.value)}>
                    <option value="">Select product</option>
                    {products.map(p => <option key={p.id} value={p.id}>{p.name}{p.brand ? ` · ${p.brand}` : ''}</option>)}
                  </select>
                </label>
                <label className="field">
                  <span>SKU / variant</span>
                  <select value={selectedSkuId} onChange={e => setSelectedSkuId(e.target.value)} disabled={!selectedProduct}>
                    <option value="">Select SKU</option>
                    {skus.map(s => <option key={s.id} value={s.id}>{s.displayName} ({s.skuCode}) · {money(s.sellingPrice, currency)}</option>)}
                  </select>
                </label>
              </div>
              <button
                type="button"
                className="outline"
                disabled={!selectedSkuId}
                onClick={() => addSkuToCart(skus.find(s => s.id === selectedSkuId))}
              >
                <Plus size={15} /> Add selected SKU to bill
              </button>
            </form>
          </section>

          <section className="table-card form-card">
            <div className="form-card-head">
              <div><h2>Checkout & payment</h2><p>Review line items, choose customer and payment method, and complete the sale.</p></div>
              <ShoppingBag size={20} />
            </div>
            <form className="action-form" onSubmit={submitSale}>
              {cart.length === 0 ? (
                <div className="empty"><strong>No items in bill</strong><span>Add items using barcode or product selector above.</span></div>
              ) : (
                <div className="cart-list">
                  {cart.map((item, idx) => (
                    <div className="cart-row" key={item.skuId}>
                      <div>
                        <strong>{item.label}</strong>
                        <div><small>Unit price: {money(item.unitPrice, currency)} · {item.gstRate > 0 ? `GST ${item.gstRate}% (${item.taxInclusive ? 'incl.' : 'excl.'})` : 'No tax'}</small></div>
                      </div>
                      <label className="field">
                        <span>Unit</span>
                        <select
                          value={item.unitCode}
                          onChange={e => setCart(prev => prev.map((r, i) => i === idx ? { ...r, unitCode: e.target.value } : r))}
                        >
                          {item.unitOptions.map(u => <option key={u} value={u}>{u}</option>)}
                        </select>
                      </label>
                      <Field
                        label="Qty"
                        type="number"
                        min="0.000001"
                        step="0.000001"
                        value={item.quantity}
                        onChange={e => setCart(prev => prev.map((r, i) => i === idx ? { ...r, quantity: e.target.value } : r))}
                        required
                      />
                      <Field
                        label="Discount"
                        type="number"
                        min="0"
                        step="0.01"
                        value={item.discountAmount}
                        onChange={e => setCart(prev => prev.map((r, i) => i === idx ? { ...r, discountAmount: e.target.value } : r))}
                      />
                      <button
                        type="button"
                        className="outline small-btn"
                        aria-label="Remove item"
                        onClick={() => setCart(prev => prev.filter((_, i) => i !== idx))}
                      >
                        <Trash2 size={14} />
                      </button>
                    </div>
                  ))}
                </div>
              )}

              <div className="summary-strip">
                <span>
                  Subtotal: <strong>{money(totals.taxableTotal, currency)}</strong>
                  {' · '}Tax: <strong>{money(totals.taxTotal, currency)}</strong>
                  {' · '}Total: <strong>{money(estimatedTotal, currency)}</strong>
                </span>
                <button
                  type="button"
                  className="outline small-btn"
                  onClick={() => setSaleForm(f => ({ ...f, paidAmount: estimatedTotal.toFixed(2), paidManually: false }))}
                >
                  Auto-fill full payment
                </button>
              </div>

              <div className="form-grid">
                <Field label="Invoice date *" type="date" value={saleForm.invoiceDate} onChange={e => setSaleForm(f => ({ ...f, invoiceDate: e.target.value }))} required />
                <label className="field">
                  <span>Customer (optional for cash sale)</span>
                  <select value={saleForm.customerId} onChange={e => setSaleForm(f => ({ ...f, customerId: e.target.value }))}>
                    <option value="">Walk-in customer</option>
                    {customers.map(c => <option key={c.id} value={c.id}>{c.name}{c.phone ? ` · ${c.phone}` : ''}</option>)}
                  </select>
                </label>
                <label className="field">
                  <span>Payment method *</span>
                  <select value={saleForm.paymentMethod} onChange={e => setSaleForm(f => ({ ...f, paymentMethod: e.target.value }))}>
                    {['CASH', 'UPI', 'CARD', 'BANK', 'CREDIT'].map(m => <option key={m} value={m}>{m}</option>)}
                  </select>
                </label>
                <Field label="Paid amount *" type="number" min="0" step="0.01" value={saleForm.paidAmount} onChange={e => setSaleForm(f => ({ ...f, paidAmount: e.target.value, paidManually: true }))} required />
                <Field label="Payment reference" value={saleForm.paymentReference} onChange={e => setSaleForm(f => ({ ...f, paymentReference: e.target.value }))} maxLength={100} placeholder="UPI txn / card ref" />
                <Field label="Notes" value={saleForm.notes} onChange={e => setSaleForm(f => ({ ...f, notes: e.target.value }))} maxLength={500} />
              </div>
              {error && <div className="alert error">{error}</div>}
              {message && <div className="alert success">{message}</div>}
              <button className="primary" disabled={busy || cart.length === 0}>{busy ? 'Completing sale…' : 'Complete sale'}</button>
            </form>
          </section>
        </>
      )}

      <DetailsDrawer
        open={drawerOpen && Boolean(selectedInvoice)}
        title={`Invoice ${selectedInvoice?.invoiceNumber || ''}`}
        subtitle={`Date: ${selectedInvoice?.invoiceDate || '—'} · ${customerMap[selectedInvoice?.customerId] || 'Walk-in customer'}`}
        onClose={() => setDrawerOpen(false)}
      >
        {selectedInvoice && (
          <>
            <div className="inline-actions" style={{ justifyContent: 'space-between' }}>
              <StatusBadge value={selectedInvoice.status} />
              <button type="button" className="outline small-btn" onClick={() => window.print()}>
                <Printer size={14} /> Print Invoice
              </button>
            </div>

            <div className="detail-kv-grid">
              <div className="detail-kv"><span>Total Amount</span><strong>{money(selectedInvoice.totalAmount, currency)}</strong></div>
              <div className="detail-kv"><span>Paid Amount</span><strong>{money(selectedInvoice.paidAmount, currency)}</strong></div>
              <div className="detail-kv"><span>Outstanding</span><strong>{money(selectedInvoice.dueAmount, currency)}</strong></div>
              <div className="detail-kv"><span>Tax Total</span><strong>{money(selectedInvoice.taxTotal, currency)}</strong></div>
            </div>

            <DataTable title="Line Items" rows={selectedInvoice.items || []} search={false} empty="No items." />

            <section className="card" style={{ padding: 16 }}>
              <h3 style={{ fontSize: 15, marginBottom: 4, display: 'flex', alignItems: 'center', gap: 6 }}><RotateCcw size={16} /> Record Sales Return</h3>
              <p style={{ fontSize: 12, color: 'var(--muted)', margin: '0 0 12px' }}>Return accepted or rejected quantities for an item on this invoice.</p>
              <form className="action-form" style={{ paddingTop: 0 }} onSubmit={submitReturn}>
                <div className="form-grid">
                  <label className="field field-wide">
                    <span>Invoice item *</span>
                    <select value={returnForm.salesInvoiceItemId} onChange={e => setReturnForm(f => ({ ...f, salesInvoiceItemId: e.target.value }))} required>
                      <option value="">Select item</option>
                      {(selectedInvoice.items || []).map(it => (
                        <option key={it.id} value={it.id}>{it.skuName || it.skuCode || it.skuId} · Qty {it.quantity}</option>
                      ))}
                    </select>
                  </label>
                  <Field label="Return date *" type="date" value={returnForm.returnDate} onChange={e => setReturnForm(f => ({ ...f, returnDate: e.target.value }))} required />
                  <label className="field">
                    <span>Reason code *</span>
                    <select value={returnForm.reasonCode} onChange={e => setReturnForm(f => ({ ...f, reasonCode: e.target.value }))}>
                      {['DAMAGED', 'EXPIRED', 'DEFECTIVE', 'WRONG_ITEM', 'OTHER'].map(r => <option key={r} value={r}>{r}</option>)}
                    </select>
                  </label>
                  <Field label="Total qty *" type="number" min="0.000001" step="0.000001" value={returnForm.quantity} onChange={e => setReturnForm(f => ({ ...f, quantity: e.target.value }))} required />
                  <Field label="Accepted qty *" type="number" min="0" step="0.000001" value={returnForm.acceptedQuantity} onChange={e => setReturnForm(f => ({ ...f, acceptedQuantity: e.target.value }))} required />
                  <Field label="Rejected qty *" type="number" min="0" step="0.000001" value={returnForm.rejectedQuantity} onChange={e => setReturnForm(f => ({ ...f, rejectedQuantity: e.target.value }))} required />
                  <Field label="Reason" value={returnForm.reason} onChange={e => setReturnForm(f => ({ ...f, reason: e.target.value }))} maxLength={500} />
                </div>
                <button className="primary" disabled={busy || !returnForm.salesInvoiceItemId}>Record sales return</button>
              </form>
            </section>
          </>
        )}
      </DetailsDrawer>
    </>
  );
}
