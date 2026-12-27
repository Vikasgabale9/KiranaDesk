import React, { useCallback, useEffect, useState } from 'react';
import { ClipboardList, CreditCard, Eye, Plus, Receipt, RefreshCw, Store, Trash2, Truck } from 'lucide-react';
import { api } from '../api';
import { ExplainBox } from '../components/Charts';
import { ConfirmationDialog, DataTable, DetailsDrawer, Field, Metric, PageTitle, StatusBadge, iso, money, today, unwrapArray } from '../components/ui';

export function ProcurementWorkspace({ currency }) {
  const [tab, setTab] = useState('suppliers');
  const [suppliers, setSuppliers] = useState([]);
  const [orders, setOrders] = useState([]);
  const [invoices, setInvoices] = useState([]);
  const [products, setProducts] = useState([]);
  const [skus, setSkus] = useState([]);
  const [selectedProduct, setSelectedProduct] = useState('');
  const [selectedSkuId, setSelectedSkuId] = useState('');

  const [editingSupplierId, setEditingSupplierId] = useState(null);
  const [selectedSupplierId, setSelectedSupplierId] = useState('');
  const [supplierBalance, setSupplierBalance] = useState(null);
  const [supplierPayments, setSupplierPayments] = useState([]);
  const [supplierForm, setSupplierForm] = useState({ name: '', contactPerson: '', phone: '', email: '', address: '', gstin: '', notes: '' });
  const [supPaymentForm, setSupPaymentForm] = useState({ paymentDate: iso(today), paymentMethod: 'BANK', amount: '', referenceNumber: '', notes: '', purchaseInvoiceId: '' });

  const [poForm, setPoForm] = useState({ supplierId: '', expectedDate: '', notes: '' });
  const [poItems, setPoItems] = useState([]);
  const [selectedPo, setSelectedPo] = useState(null);
  const [poDrawerOpen, setPoDrawerOpen] = useState(false);
  const [receiptForm, setReceiptForm] = useState({ notes: '', purchaseOrderItemId: '', acceptedQuantity: '1', rejectedQuantity: '0', rejectionReason: '', postToInventory: true, receivedDate: iso(today), expiryDate: '', batchNumber: '' });

  const [piForm, setPiForm] = useState({ supplierId: '', purchaseOrderId: '', supplierInvoiceNumber: '', invoiceDate: iso(today), dueDate: '', additionalCharges: '0', notes: '' });
  const [piItems, setPiItems] = useState([]);
  const [selectedPi, setSelectedPi] = useState(null);
  const [piDrawerOpen, setPiDrawerOpen] = useState(false);
  const [deleteSupplierTarget, setDeleteSupplierTarget] = useState(null);
  const [prForm, setPrForm] = useState({ returnDate: iso(today), reasonCode: 'DAMAGED', reason: '', purchaseInvoiceItemId: '', quantity: '1' });
  const [priceComparison, setPriceComparison] = useState([]);

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    setBusy(true);
    setError('');
    try {
      const [sup, po, pi, prod] = await Promise.all([
        api('/api/v1/procurement/suppliers'),
        api('/api/v1/procurement/purchase-orders'),
        api('/api/v1/procurement/purchase-invoices'),
        api('/api/v1/catalog/products?size=100'),
      ]);
      const supList = unwrapArray(sup);
      setSuppliers(supList);
      setOrders(unwrapArray(po));
      setInvoices(unwrapArray(pi));
      setProducts(unwrapArray(prod));
      if (!selectedSupplierId && supList.length > 0) setSelectedSupplierId(supList[0].id);
    } catch (e) {
      setError(e.message || 'Unable to load procurement data.');
    } finally {
      setBusy(false);
    }
  }, [selectedSupplierId]);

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

  useEffect(() => {
    if (!selectedSupplierId) return;
    Promise.all([
      api(`/api/v1/procurement/suppliers/${selectedSupplierId}/balance`),
      api(`/api/v1/procurement/suppliers/${selectedSupplierId}/payments`),
    ])
      .then(([bal, pay]) => {
        setSupplierBalance(bal);
        setSupplierPayments(unwrapArray(pay));
      })
      .catch(() => {});
  }, [selectedSupplierId]);

  async function saveSupplier(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const body = {
        name: supplierForm.name,
        contactPerson: supplierForm.contactPerson || null,
        phone: supplierForm.phone || null,
        email: supplierForm.email || null,
        address: supplierForm.address || null,
        gstin: supplierForm.gstin || null,
        notes: supplierForm.notes || null,
      };
      if (editingSupplierId) {
        await api(`/api/v1/procurement/suppliers/${editingSupplierId}`, { method: 'PUT', body });
        setMessage('Supplier updated.');
      } else {
        const created = await api('/api/v1/procurement/suppliers', { method: 'POST', body });
        setSelectedSupplierId(created?.id || '');
        setMessage('Supplier created.');
      }
      setEditingSupplierId(null);
      setSupplierForm({ name: '', contactPerson: '', phone: '', email: '', address: '', gstin: '', notes: '' });
      await load();
    } catch (err) {
      setError(err.message || 'Unable to save supplier.');
    } finally {
      setBusy(false);
    }
  }

  async function confirmDeleteSupplier() {
    if (!deleteSupplierTarget) return;
    setBusy(true);
    setError('');
    try {
      await api(`/api/v1/procurement/suppliers/${deleteSupplierTarget.id}`, { method: 'DELETE' });
      setMessage('Supplier deleted.');
      setEditingSupplierId(null);
      setDeleteSupplierTarget(null);
      await load();
    } catch (err) {
      setError(err.message || 'Unable to delete supplier.');
    } finally {
      setBusy(false);
    }
  }

  async function submitSupplierPayment(e) {
    e.preventDefault();
    if (!selectedSupplierId) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const amount = Number(supPaymentForm.amount);
      await api(`/api/v1/procurement/suppliers/${selectedSupplierId}/payments`, {
        method: 'POST',
        body: {
          paymentDate: supPaymentForm.paymentDate,
          paymentMethod: supPaymentForm.paymentMethod,
          amount,
          referenceNumber: supPaymentForm.referenceNumber || null,
          notes: supPaymentForm.notes || null,
          allocations: supPaymentForm.purchaseInvoiceId ? [{ purchaseInvoiceId: supPaymentForm.purchaseInvoiceId, amount }] : [],
        },
      });
      setMessage('Supplier payment recorded.');
      setSupPaymentForm({ paymentDate: iso(today), paymentMethod: 'BANK', amount: '', referenceNumber: '', notes: '', purchaseInvoiceId: '' });
      await load();
    } catch (err) {
      setError(err.message || 'Unable to record supplier payment.');
    } finally {
      setBusy(false);
    }
  }

  const addSkuToPo = () => {
    const sku = skus.find(s => s.id === selectedSkuId);
    if (!sku) return;
    setPoItems(prev => [...prev, { skuId: sku.id, label: sku.displayName, unitCode: sku.defaultUnitCode || sku.baseUnitCode || 'PCS', quantity: '1', quotedUnitPrice: String(sku.purchasePrice ?? 0) }]);
  };

  async function createPo(e) {
    e.preventDefault();
    if (!poForm.supplierId || poItems.length === 0) { setError('Select a supplier and add at least one item.'); return; }
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const created = await api('/api/v1/procurement/purchase-orders', {
        method: 'POST',
        body: {
          supplierId: poForm.supplierId,
          expectedDate: poForm.expectedDate || null,
          notes: poForm.notes || null,
          items: poItems.map(it => ({
            skuId: it.skuId,
            unitCode: it.unitCode,
            quantity: Number(it.quantity),
            quotedUnitPrice: Number(it.quotedUnitPrice),
          })),
        },
      });
      setMessage(`Purchase order ${created?.poNumber || created?.id || ''} created.`);
      setPoItems([]);
      setPoForm({ supplierId: '', expectedDate: '', notes: '' });
      setSelectedPo(created || null);
      await load();
    } catch (err) {
      setError(err.message || 'Unable to create purchase order.');
    } finally {
      setBusy(false);
    }
  }

  async function poAction(orderId, action) {
    setBusy(true);
    setError('');
    try {
      const updated = await api(`/api/v1/procurement/purchase-orders/${orderId}/${action}`, { method: 'POST' });
      setSelectedPo(updated);
      setMessage(`Purchase order ${action}d.`);
      await load();
    } catch (err) {
      setError(err.message || `Unable to ${action} purchase order.`);
    } finally {
      setBusy(false);
    }
  }

  async function inspectPo(row) {
    setBusy(true);
    setError('');
    try {
      const detail = await api(`/api/v1/procurement/purchase-orders/${row.id}`);
      setSelectedPo(detail);
      setPoDrawerOpen(true);
      setReceiptForm(f => ({ ...f, purchaseOrderItemId: detail?.items?.[0]?.id || '' }));
    } catch (err) {
      setError(err.message || 'Unable to load purchase order.');
    } finally {
      setBusy(false);
    }
  }

  async function submitReceipt(e) {
    e.preventDefault();
    if (!selectedPo?.id || !receiptForm.purchaseOrderItemId) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const receipt = await api(`/api/v1/procurement/purchase-orders/${selectedPo.id}/receipts`, {
        method: 'POST',
        body: {
          notes: receiptForm.notes || null,
          items: [{
            purchaseOrderItemId: receiptForm.purchaseOrderItemId,
            acceptedQuantity: Number(receiptForm.acceptedQuantity),
            rejectedQuantity: Number(receiptForm.rejectedQuantity || 0),
            rejectionReason: receiptForm.rejectionReason || null,
          }],
        },
      });
      if (receiptForm.postToInventory && receipt?.id && Number(receiptForm.acceptedQuantity) > 0) {
        await api('/api/v1/inventory/receipts/post', {
          method: 'POST',
          body: {
            goodsReceiptId: receipt.id,
            batches: [{
              purchaseOrderItemId: receiptForm.purchaseOrderItemId,
              receivedDate: receiptForm.receivedDate,
              expiryDate: receiptForm.expiryDate || null,
              batchNumber: receiptForm.batchNumber || null,
            }],
          },
        });
        setMessage('Goods receipt recorded and posted to inventory.');
      } else {
        setMessage('Goods receipt recorded.');
      }
      await inspectPo(selectedPo);
      await load();
    } catch (err) {
      setError(err.message || 'Unable to record goods receipt.');
    } finally {
      setBusy(false);
    }
  }

  const addSkuToPi = () => {
    const sku = skus.find(s => s.id === selectedSkuId);
    if (!sku) return;
    setPiItems(prev => [...prev, {
      skuId: sku.id,
      label: sku.displayName,
      unitCode: sku.defaultUnitCode || sku.baseUnitCode || 'PCS',
      quantity: '1',
      unitPrice: String(sku.purchasePrice ?? 0),
      discountAmount: '0',
      taxRate: String(sku.gstRate ?? 0),
      taxAmount: '0',
      taxRecoverable: true,
    }]);
  };

  async function createPi(e) {
    e.preventDefault();
    if (!piForm.supplierId || piItems.length === 0) { setError('Select a supplier and add at least one item.'); return; }
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const created = await api('/api/v1/procurement/purchase-invoices', {
        method: 'POST',
        body: {
          supplierId: piForm.supplierId,
          purchaseOrderId: piForm.purchaseOrderId || null,
          supplierInvoiceNumber: piForm.supplierInvoiceNumber || null,
          invoiceDate: piForm.invoiceDate,
          dueDate: piForm.dueDate || null,
          additionalCharges: Number(piForm.additionalCharges || 0),
          notes: piForm.notes || null,
          items: piItems.map(it => ({
            skuId: it.skuId,
            unitCode: it.unitCode,
            quantity: Number(it.quantity),
            unitPrice: Number(it.unitPrice),
            discountAmount: Number(it.discountAmount || 0),
            taxRate: Number(it.taxRate || 0),
            taxAmount: Number(it.taxAmount || 0),
            taxRecoverable: Boolean(it.taxRecoverable),
          })),
        },
      });
      setMessage(`Purchase invoice ${created?.invoiceNumber || created?.id || ''} created.`);
      setPiItems([]);
      setSelectedPi(created || null);
      await load();
    } catch (err) {
      setError(err.message || 'Unable to create purchase invoice.');
    } finally {
      setBusy(false);
    }
  }

  async function inspectPi(row) {
    setBusy(true);
    setError('');
    try {
      const detail = await api(`/api/v1/procurement/purchase-invoices/${row.id}`);
      setSelectedPi(detail);
      setPiDrawerOpen(true);
      setPrForm(f => ({ ...f, purchaseInvoiceItemId: detail?.items?.[0]?.id || '' }));
    } catch (err) {
      setError(err.message || 'Unable to load purchase invoice.');
    } finally {
      setBusy(false);
    }
  }

  async function submitPurchaseReturn(e) {
    e.preventDefault();
    if (!selectedPi?.id || !prForm.purchaseInvoiceItemId) return;
    setBusy(true);
    setError('');
    try {
      await api(`/api/v1/procurement/purchase-invoices/${selectedPi.id}/returns`, {
        method: 'POST',
        body: {
          returnDate: prForm.returnDate,
          reasonCode: prForm.reasonCode,
          reason: prForm.reason || null,
          items: [{ purchaseInvoiceItemId: prForm.purchaseInvoiceItemId, quantity: Number(prForm.quantity) }],
        },
      });
      setMessage('Purchase return recorded.');
      await inspectPi(selectedPi);
      await load();
    } catch (err) {
      setError(err.message || 'Unable to record purchase return.');
    } finally {
      setBusy(false);
    }
  }

  async function loadPriceComparison(skuId) {
    if (!skuId) return;
    setBusy(true);
    setError('');
    try {
      const res = await api(`/api/v1/procurement/price-comparison?skuId=${skuId}`);
      setPriceComparison(unwrapArray(res));
    } catch (err) {
      setError(err.message || 'Unable to load price comparison.');
    } finally {
      setBusy(false);
    }
  }

  const skuPicker = (
    <div className="form-grid" style={{ marginBottom: 10 }}>
      <label className="field">
        <span>Product</span>
        <select value={selectedProduct} onChange={e => setSelectedProduct(e.target.value)}>
          <option value="">Select product</option>
          {products.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}
        </select>
      </label>
      <label className="field">
        <span>SKU</span>
        <select value={selectedSkuId} onChange={e => setSelectedSkuId(e.target.value)} disabled={!selectedProduct}>
          <option value="">Select SKU</option>
          {skus.map(s => <option key={s.id} value={s.id}>{s.displayName} ({s.skuCode})</option>)}
        </select>
      </label>
    </div>
  );

  const totalInvoiced = invoices.reduce((s, inv) => s + Number(inv.totalAmount ?? 0), 0);

  return (
    <>
      <PageTitle
        title="Suppliers & purchases"
        subtitle="Manage suppliers, purchase orders, goods receipts, purchase invoices, and payments."
        action={<button className="outline" onClick={load} disabled={busy}><RefreshCw size={15} /> Refresh</button>}
      />
      {error && <div className="alert error">{error}</div>}
      {message && <div className="alert success">{message}</div>}

      <div className="metrics-grid" style={{ marginBottom: 18 }}>
        <Metric title="Active suppliers" value={String(suppliers.length)} note="Wholesale vendors" icon={Store} />
        <Metric title="Purchase orders" value={String(orders.length)} note="Draft & ordered POs" icon={ClipboardList} tone="blue" />
        <Metric title="Purchase bills" value={String(invoices.length)} note="Recorded supplier invoices" icon={Receipt} tone="purple" />
        <Metric title="Total billed" value={money(totalInvoiced, currency)} note="Supplier invoice volume" icon={CreditCard} tone="orange" />
      </div>

      <ExplainBox title="Procurement workflow" tone="info">
        Create a <strong>Purchase Order</strong>, click it to <strong>Place order</strong>, and record a <strong>Goods Receipt</strong> (which posts accepted stock into inventory batches). Record supplier bills and payments in the tabs below.
      </ExplainBox>

      <div className="workspace-tabs" role="tablist">
        <button role="tab" aria-selected={tab === 'suppliers'} className={tab === 'suppliers' ? 'selected' : ''} onClick={() => setTab('suppliers')}>Suppliers & payments</button>
        <button role="tab" aria-selected={tab === 'orders'} className={tab === 'orders' ? 'selected' : ''} onClick={() => setTab('orders')}>Purchase orders & receipts</button>
        <button role="tab" aria-selected={tab === 'invoices'} className={tab === 'invoices' ? 'selected' : ''} onClick={() => setTab('invoices')}>Purchase invoices & returns</button>
      </div>

      {tab === 'suppliers' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>{editingSupplierId ? 'Edit supplier' : 'Add supplier'}</h2><p>Maintain supplier contact details and GSTIN.</p></div><Store size={20} /></div>
            <form className="action-form" onSubmit={saveSupplier}>
              <div className="form-grid">
                <Field label="Name *" value={supplierForm.name} onChange={e => setSupplierForm(f => ({ ...f, name: e.target.value }))} required maxLength={160} />
                <Field label="Contact person" value={supplierForm.contactPerson} onChange={e => setSupplierForm(f => ({ ...f, contactPerson: e.target.value }))} maxLength={120} />
                <Field label="Phone" value={supplierForm.phone} onChange={e => setSupplierForm(f => ({ ...f, phone: e.target.value }))} maxLength={20} />
                <Field label="Email" type="email" value={supplierForm.email} onChange={e => setSupplierForm(f => ({ ...f, email: e.target.value }))} maxLength={254} />
                <Field label="GSTIN" value={supplierForm.gstin} onChange={e => setSupplierForm(f => ({ ...f, gstin: e.target.value }))} maxLength={15} />
                <Field label="Address" value={supplierForm.address} onChange={e => setSupplierForm(f => ({ ...f, address: e.target.value }))} maxLength={500} />
                <Field label="Notes" value={supplierForm.notes} onChange={e => setSupplierForm(f => ({ ...f, notes: e.target.value }))} maxLength={1000} />
              </div>
              <div className="inline-actions">
                <button className="primary" disabled={busy || !supplierForm.name.trim()}>{editingSupplierId ? 'Update supplier' : 'Create supplier'}</button>
                {editingSupplierId && (
                  <>
                    <button type="button" className="outline" onClick={() => { setEditingSupplierId(null); setSupplierForm({ name: '', contactPerson: '', phone: '', email: '', address: '', gstin: '', notes: '' }); }}>Cancel</button>
                    <button type="button" className="danger-btn" onClick={() => setDeleteSupplierTarget({ id: editingSupplierId, name: supplierForm.name })}>Delete supplier</button>
                  </>
                )}
              </div>
            </form>
          </section>

          <div className="data-section-title"><h2>Suppliers</h2><span>Click a row to edit or pay</span></div>
          <DataTable
            rows={suppliers}
            loading={busy}
            empty="No suppliers yet."
            selectedId={selectedSupplierId}
            onRowClick={row => {
              setSelectedSupplierId(row.id);
              setEditingSupplierId(row.id);
              setSupplierForm({
                name: row.name || '', contactPerson: row.contactPerson || '', phone: row.phone || '',
                email: row.email || '', address: row.address || '', gstin: row.gstin || '', notes: row.notes || '',
              });
            }}
          />

          {selectedSupplierId && (
            <section className="table-card form-card">
              <div className="form-card-head">
                <div><h2>Record supplier payment</h2><p>{supplierBalance ? `Outstanding balance: ${money(supplierBalance.outstandingBalance ?? supplierBalance.balance ?? 0, currency)}` : 'Pay supplier invoice or on-account'}</p></div>
                <CreditCard size={20} />
              </div>
              <form className="action-form" onSubmit={submitSupplierPayment}>
                <div className="form-grid">
                  <Field label="Payment date *" type="date" value={supPaymentForm.paymentDate} onChange={e => setSupPaymentForm(f => ({ ...f, paymentDate: e.target.value }))} required />
                  <label className="field">
                    <span>Payment method *</span>
                    <select value={supPaymentForm.paymentMethod} onChange={e => setSupPaymentForm(f => ({ ...f, paymentMethod: e.target.value }))}>
                      {['BANK', 'CASH', 'UPI', 'CARD'].map(m => <option key={m} value={m}>{m}</option>)}
                    </select>
                  </label>
                  <Field label="Amount *" type="number" min="0.0001" step="0.01" value={supPaymentForm.amount} onChange={e => setSupPaymentForm(f => ({ ...f, amount: e.target.value }))} required />
                  <label className="field">
                    <span>Allocate to invoice (optional)</span>
                    <select value={supPaymentForm.purchaseInvoiceId} onChange={e => setSupPaymentForm(f => ({ ...f, purchaseInvoiceId: e.target.value }))}>
                      <option value="">Unallocated</option>
                      {invoices.filter(i => i.supplierId === selectedSupplierId).map(i => <option key={i.id} value={i.id}>{i.invoiceNumber || i.id} · {money(i.totalAmount, currency)}</option>)}
                    </select>
                  </label>
                  <Field label="Reference number" value={supPaymentForm.referenceNumber} onChange={e => setSupPaymentForm(f => ({ ...f, referenceNumber: e.target.value }))} maxLength={100} />
                  <Field label="Notes" value={supPaymentForm.notes} onChange={e => setSupPaymentForm(f => ({ ...f, notes: e.target.value }))} maxLength={500} />
                </div>
                <button className="primary" disabled={busy}>Record supplier payment</button>
              </form>
              <div className="data-section-title" style={{ marginTop: 16 }}><h3>Supplier payments</h3><span>{supplierPayments.length} payments</span></div>
              <DataTable rows={supplierPayments} empty="No payments recorded for this supplier." />
            </section>
          )}
        </>
      )}

      {tab === 'orders' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Create purchase order</h2><p>Select a supplier and add SKUs with quoted prices.</p></div><ClipboardList size={20} /></div>
            {skuPicker}
            <button type="button" className="outline" disabled={!selectedSkuId} onClick={addSkuToPo} style={{ marginBottom: 12 }}><Plus size={15} /> Add SKU to PO</button>
            <form className="action-form" onSubmit={createPo}>
              {poItems.map((it, idx) => (
                <div className="cart-row" key={`${it.skuId}-${idx}`}>
                  <strong>{it.label}</strong>
                  <Field label="Unit" value={it.unitCode} onChange={e => setPoItems(p => p.map((r, i) => i === idx ? { ...r, unitCode: e.target.value } : r))} required />
                  <Field label="Qty" type="number" min="0.000001" step="0.000001" value={it.quantity} onChange={e => setPoItems(p => p.map((r, i) => i === idx ? { ...r, quantity: e.target.value } : r))} required />
                  <Field label="Quoted price" type="number" min="0" step="0.01" value={it.quotedUnitPrice} onChange={e => setPoItems(p => p.map((r, i) => i === idx ? { ...r, quotedUnitPrice: e.target.value } : r))} required />
                  <button type="button" className="outline small-btn" onClick={() => setPoItems(p => p.filter((_, i) => i !== idx))}><Trash2 size={14} /></button>
                </div>
              ))}
              <div className="form-grid">
                <label className="field">
                  <span>Supplier *</span>
                  <select value={poForm.supplierId} onChange={e => setPoForm(f => ({ ...f, supplierId: e.target.value }))} required>
                    <option value="">Select supplier</option>
                    {suppliers.map(s => <option key={s.id} value={s.id}>{s.name}</option>)}
                  </select>
                </label>
                <Field label="Expected date" type="date" value={poForm.expectedDate} onChange={e => setPoForm(f => ({ ...f, expectedDate: e.target.value }))} />
                <Field label="Notes" value={poForm.notes} onChange={e => setPoForm(f => ({ ...f, notes: e.target.value }))} maxLength={1000} />
              </div>
              <button className="primary" disabled={busy || !poForm.supplierId || poItems.length === 0}>Create purchase order</button>
            </form>
          </section>

          <div className="data-section-title"><h2>Purchase orders</h2><span>Click a row to place, cancel, or receive goods</span></div>
          <DataTable rows={orders} loading={busy} empty="No purchase orders yet." onRowClick={inspectPo} selectedId={selectedPo?.id} />

          {selectedPo && (
            <section className="table-card form-card">
              <div className="form-card-head">
                <div><h2>Order {selectedPo.poNumber || selectedPo.id} ({selectedPo.status})</h2><p>Place draft orders or record goods receipts.</p></div>
                <Truck size={20} />
              </div>
              <div className="inline-actions" style={{ marginBottom: 14 }}>
                <button type="button" className="primary small-btn" disabled={busy || selectedPo.status !== 'DRAFT'} onClick={() => poAction(selectedPo.id, 'place')}>Place order</button>
                <button type="button" className="danger-btn small-btn" disabled={busy || ['CANCELLED', 'RECEIVED'].includes(selectedPo.status)} onClick={() => poAction(selectedPo.id, 'cancel')}>Cancel order</button>
              </div>
              <form className="action-form" onSubmit={submitReceipt}>
                <div className="form-grid">
                  <label className="field field-wide">
                    <span>Order item *</span>
                    <select value={receiptForm.purchaseOrderItemId} onChange={e => setReceiptForm(f => ({ ...f, purchaseOrderItemId: e.target.value }))} required>
                      <option value="">Select item</option>
                      {(selectedPo.items || []).map(it => <option key={it.id} value={it.id}>{it.skuName || it.skuCode || it.skuId} · Ordered {it.quantity}</option>)}
                    </select>
                  </label>
                  <Field label="Accepted qty *" type="number" min="0" step="0.000001" value={receiptForm.acceptedQuantity} onChange={e => setReceiptForm(f => ({ ...f, acceptedQuantity: e.target.value }))} required />
                  <Field label="Rejected qty *" type="number" min="0" step="0.000001" value={receiptForm.rejectedQuantity} onChange={e => setReceiptForm(f => ({ ...f, rejectedQuantity: e.target.value }))} required />
                  <Field label="Received date *" type="date" value={receiptForm.receivedDate} onChange={e => setReceiptForm(f => ({ ...f, receivedDate: e.target.value }))} required />
                  <Field label="Batch number" value={receiptForm.batchNumber} onChange={e => setReceiptForm(f => ({ ...f, batchNumber: e.target.value }))} maxLength={60} />
                  <Field label="Expiry date" type="date" value={receiptForm.expiryDate} onChange={e => setReceiptForm(f => ({ ...f, expiryDate: e.target.value }))} />
                  <Field label="Notes" value={receiptForm.notes} onChange={e => setReceiptForm(f => ({ ...f, notes: e.target.value }))} maxLength={1000} />
                  <label className="check-field"><input type="checkbox" checked={receiptForm.postToInventory} onChange={e => setReceiptForm(f => ({ ...f, postToInventory: e.target.checked }))} /> Post accepted stock to inventory immediately</label>
                </div>
                <button className="primary" disabled={busy || !receiptForm.purchaseOrderItemId}>Record goods receipt</button>
              </form>
            </section>
          )}
        </>
      )}

      {tab === 'invoices' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Record purchase invoice</h2><p>Enter supplier bill items and taxes.</p></div><ClipboardList size={20} /></div>
            {skuPicker}
            <div className="inline-actions" style={{ marginBottom: 12 }}>
              <button type="button" className="outline" disabled={!selectedSkuId} onClick={addSkuToPi}><Plus size={15} /> Add SKU to invoice</button>
              <button type="button" className="outline" disabled={!selectedSkuId} onClick={() => loadPriceComparison(selectedSkuId)}>Compare supplier prices for SKU</button>
            </div>
            <form className="action-form" onSubmit={createPi}>
              {piItems.map((it, idx) => (
                <div className="cart-row" key={`${it.skuId}-${idx}`}>
                  <strong>{it.label}</strong>
                  <Field label="Unit" value={it.unitCode} onChange={e => setPiItems(p => p.map((r, i) => i === idx ? { ...r, unitCode: e.target.value } : r))} required />
                  <Field label="Qty" type="number" min="0.000001" step="0.000001" value={it.quantity} onChange={e => setPiItems(p => p.map((r, i) => i === idx ? { ...r, quantity: e.target.value } : r))} required />
                  <Field label="Unit price" type="number" min="0" step="0.01" value={it.unitPrice} onChange={e => setPiItems(p => p.map((r, i) => i === idx ? { ...r, unitPrice: e.target.value } : r))} required />
                  <button type="button" className="outline small-btn" onClick={() => setPiItems(p => p.filter((_, i) => i !== idx))}><Trash2 size={14} /></button>
                </div>
              ))}
              <div className="form-grid">
                <label className="field">
                  <span>Supplier *</span>
                  <select value={piForm.supplierId} onChange={e => setPiForm(f => ({ ...f, supplierId: e.target.value }))} required>
                    <option value="">Select supplier</option>
                    {suppliers.map(s => <option key={s.id} value={s.id}>{s.name}</option>)}
                  </select>
                </label>
                <label className="field">
                  <span>Purchase order (optional)</span>
                  <select value={piForm.purchaseOrderId} onChange={e => setPiForm(f => ({ ...f, purchaseOrderId: e.target.value }))}>
                    <option value="">None</option>
                    {orders.map(o => <option key={o.id} value={o.id}>{o.poNumber || o.id}</option>)}
                  </select>
                </label>
                <Field label="Supplier invoice #" value={piForm.supplierInvoiceNumber} onChange={e => setPiForm(f => ({ ...f, supplierInvoiceNumber: e.target.value }))} maxLength={80} />
                <Field label="Invoice date *" type="date" value={piForm.invoiceDate} onChange={e => setPiForm(f => ({ ...f, invoiceDate: e.target.value }))} required />
                <Field label="Due date" type="date" value={piForm.dueDate} onChange={e => setPiForm(f => ({ ...f, dueDate: e.target.value }))} />
                <Field label="Additional charges" type="number" min="0" step="0.01" value={piForm.additionalCharges} onChange={e => setPiForm(f => ({ ...f, additionalCharges: e.target.value }))} />
              </div>
              <button className="primary" disabled={busy || !piForm.supplierId || piItems.length === 0}>Create purchase invoice</button>
            </form>
          </section>

          {priceComparison.length > 0 && (
            <>
              <div className="data-section-title"><h2>Supplier price comparison</h2><span>{priceComparison.length} quotes</span></div>
              <DataTable rows={priceComparison} empty="No price history for this SKU." />
            </>
          )}

          <div className="data-section-title"><h2>Purchase invoices</h2><span>Click a row to record a purchase return</span></div>
          <DataTable rows={invoices} loading={busy} empty="No purchase invoices yet." onRowClick={inspectPi} selectedId={selectedPi?.id} />

          {selectedPi && (
            <section className="table-card form-card">
              <div className="form-card-head"><div><h2>Record purchase return</h2><p>Return items on invoice {selectedPi.invoiceNumber || selectedPi.id}.</p></div><Truck size={20} /></div>
              <form className="action-form" onSubmit={submitPurchaseReturn}>
                <div className="form-grid">
                  <label className="field field-wide">
                    <span>Invoice item *</span>
                    <select value={prForm.purchaseInvoiceItemId} onChange={e => setPrForm(f => ({ ...f, purchaseInvoiceItemId: e.target.value }))} required>
                      <option value="">Select item</option>
                      {(selectedPi.items || []).map(it => <option key={it.id} value={it.id}>{it.skuName || it.skuCode || it.skuId} · Qty {it.quantity}</option>)}
                    </select>
                  </label>
                  <Field label="Return date *" type="date" value={prForm.returnDate} onChange={e => setPrForm(f => ({ ...f, returnDate: e.target.value }))} required />
                  <label className="field">
                    <span>Reason code *</span>
                    <select value={prForm.reasonCode} onChange={e => setPrForm(f => ({ ...f, reasonCode: e.target.value }))}>
                      {['DAMAGED', 'EXPIRED', 'DEFECTIVE', 'WRONG_ITEM', 'OTHER'].map(r => <option key={r} value={r}>{r}</option>)}
                    </select>
                  </label>
                  <Field label="Quantity *" type="number" min="0.000001" step="0.000001" value={prForm.quantity} onChange={e => setPrForm(f => ({ ...f, quantity: e.target.value }))} required />
                  <Field label="Reason details" value={prForm.reason} onChange={e => setPrForm(f => ({ ...f, reason: e.target.value }))} maxLength={500} />
                </div>
                <button className="primary" disabled={busy || !prForm.purchaseInvoiceItemId}>Record purchase return</button>
              </form>
            </section>
          )}
        </>
      )}
    </>
  );
}
