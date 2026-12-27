import React, { useCallback, useEffect, useState } from 'react';
import { CircleDollarSign, CreditCard, Eye, RefreshCw, ShieldCheck, Trash2, UserPlus, Users } from 'lucide-react';
import { api } from '../api';
import { ExplainBox } from '../components/Charts';
import { ConfirmationDialog, DataTable, DetailsDrawer, Field, Metric, PageTitle, StatusBadge, iso, money, today, unwrapArray } from '../components/ui';

export function CustomersWorkspace({ currency = 'INR' }) {
  const [tab, setTab] = useState('directory');
  const [customers, setCustomers] = useState([]);
  const [selectedId, setSelectedId] = useState('');
  const [selectedCustomer, setSelectedCustomer] = useState(null);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [balance, setBalance] = useState(null);
  const [charges, setCharges] = useState([]);
  const [payments, setPayments] = useState([]);
  const [ledger, setLedger] = useState([]);
  const [customerInvoices, setCustomerInvoices] = useState([]);
  const [editingId, setEditingId] = useState(null);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [customerForm, setCustomerForm] = useState({ name: '', phone: '', email: '', address: '', notes: '', creditLimit: '0' });
  const [chargeForm, setChargeForm] = useState({ chargeDate: iso(today), description: '', amount: '' });
  const [paymentForm, setPaymentForm] = useState({ paymentDate: iso(today), paymentMethod: 'CASH', amount: '', referenceNumber: '', notes: '', chargeId: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    setBusy(true);
    setError('');
    try {
      const list = unwrapArray(await api('/api/v1/customers'));
      setCustomers(list);
      if (!selectedId && list.length > 0) setSelectedId(list[0].id);
    } catch (e) {
      setError(e.message || 'Unable to load customers.');
    } finally {
      setBusy(false);
    }
  }, [selectedId]);

  useEffect(() => { load(); }, [load]);

  const loadCustomerDetail = useCallback(async id => {
    if (!id) return;
    try {
      const [bal, ch, pay, led, allInvoices] = await Promise.all([
        api(`/api/v1/customers/${id}/balance`),
        api(`/api/v1/customers/${id}/charges`),
        api(`/api/v1/customers/${id}/payments`),
        api(`/api/v1/customers/${id}/ledger`),
        api('/api/v1/sales/invoices').catch(() => []),
      ]);
      setBalance(bal);
      setCharges(unwrapArray(ch));
      setPayments(unwrapArray(pay));
      setLedger(unwrapArray(led));
      setCustomerInvoices(unwrapArray(allInvoices).filter(inv => inv.customerId === id));
    } catch (e) {
      setError(e.message || 'Unable to load customer ledger.');
    }
  }, []);

  useEffect(() => {
    if (selectedId) loadCustomerDetail(selectedId);
  }, [selectedId, loadCustomerDetail]);

  const openCustomerDrawer = async row => {
    setSelectedId(row.id);
    setSelectedCustomer(row);
    setDrawerOpen(true);
    await loadCustomerDetail(row.id);
  };

  async function saveCustomer(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const body = {
        name: customerForm.name,
        phone: customerForm.phone || null,
        email: customerForm.email || null,
        address: customerForm.address || null,
        notes: customerForm.notes || null,
        creditLimit: customerForm.creditLimit === '' ? null : Number(customerForm.creditLimit),
      };
      if (editingId) {
        await api(`/api/v1/customers/${editingId}`, { method: 'PUT', body });
        setMessage('Customer updated.');
      } else {
        const created = await api('/api/v1/customers', { method: 'POST', body });
        setSelectedId(created?.id || '');
        setMessage('Customer created.');
      }
      setEditingId(null);
      setCustomerForm({ name: '', phone: '', email: '', address: '', notes: '', creditLimit: '0' });
      await load();
    } catch (err) {
      setError(err.message || 'Unable to save customer.');
    } finally {
      setBusy(false);
    }
  }

  async function confirmDeleteCustomer() {
    if (!deleteTarget) return;
    setBusy(true);
    setError('');
    try {
      await api(`/api/v1/customers/${deleteTarget.id}`, { method: 'DELETE' });
      setMessage('Customer archived.');
      if (selectedId === deleteTarget.id) setSelectedId('');
      if (editingId === deleteTarget.id) setEditingId(null);
      setDeleteTarget(null);
      setDrawerOpen(false);
      await load();
    } catch (err) {
      setError(err.message || 'Unable to delete customer.');
    } finally {
      setBusy(false);
    }
  }

  async function submitCharge(e) {
    e.preventDefault();
    if (!selectedId) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api(`/api/v1/customers/${selectedId}/charges`, {
        method: 'POST',
        body: {
          chargeDate: chargeForm.chargeDate,
          description: chargeForm.description,
          amount: Number(chargeForm.amount),
          referenceType: null,
          referenceId: null,
        },
      });
      setMessage('Customer charge recorded.');
      setChargeForm({ chargeDate: iso(today), description: '', amount: '' });
      await loadCustomerDetail(selectedId);
      await load();
    } catch (err) {
      setError(err.message || 'Unable to record charge.');
    } finally {
      setBusy(false);
    }
  }

  async function submitPayment(e) {
    e.preventDefault();
    if (!selectedId) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const amount = Number(paymentForm.amount);
      await api(`/api/v1/customers/${selectedId}/payments`, {
        method: 'POST',
        body: {
          paymentDate: paymentForm.paymentDate,
          paymentMethod: paymentForm.paymentMethod,
          amount,
          referenceNumber: paymentForm.referenceNumber || null,
          notes: paymentForm.notes || null,
          allocations: paymentForm.chargeId ? [{ chargeId: paymentForm.chargeId, amount }] : [],
        },
      });
      setMessage('Customer payment recorded.');
      setPaymentForm({ paymentDate: iso(today), paymentMethod: 'CASH', amount: '', referenceNumber: '', notes: '', chargeId: '' });
      await loadCustomerDetail(selectedId);
      await load();
    } catch (err) {
      setError(err.message || 'Unable to record payment.');
    } finally {
      setBusy(false);
    }
  }

  const totalCreditLimit = customers.reduce((s, c) => s + Number(c.creditLimit ?? 0), 0);
  const selectedBalanceVal = Number(balance?.outstandingBalance ?? balance?.balance ?? 0);
  const selectedLimitVal = Number(balance?.creditLimit ?? 0);

  const customerColumns = [
    {
      key: 'name',
      label: 'Customer',
      render: (v, row) => (
        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
          <div className="avatar" style={{ width: 32, height: 32, flexBasis: 32, fontSize: 12 }}>
            {String(v || 'C').slice(0, 2).toUpperCase()}
          </div>
          <div>
            <strong>{v}</strong>
            <div style={{ fontSize: 11.5, color: 'var(--muted)' }}>{row.phone || row.email || '—'}</div>
          </div>
        </div>
      ),
    },
    { key: 'address', label: 'Address' },
    { key: 'creditLimit', label: 'Credit Limit', render: v => <span className="cell-num">{money(v, currency)}</span> },
    { key: 'outstandingBalance', label: 'Outstanding', render: v => <span className="cell-num">{money(v ?? 0, currency)}</span> },
    { key: 'status', label: 'Status', render: v => <StatusBadge value={v || 'ACTIVE'} /> },
  ];

  return (
    <>
      <PageTitle
        title="Customers & credit"
        subtitle="Manage customer profiles, credit limits, charges, payments, and ledgers."
        action={<button className="outline" onClick={load} disabled={busy}><RefreshCw size={15} /> Refresh</button>}
      />
      {error && <div className="alert error">{error}</div>}
      {message && <div className="alert success">{message}</div>}

      <div className="metrics-grid" style={{ marginBottom: 18 }}>
        <Metric title="Active customers" value={String(customers.length)} note="Registered credit accounts" icon={Users} />
        <Metric title="Total credit limits" value={money(totalCreditLimit, currency)} note="Combined shop limit" icon={ShieldCheck} tone="blue" />
        <Metric title="Selected balance" value={money(selectedBalanceVal, currency)} note="Current customer due" icon={CreditCard} tone="orange" />
        <Metric title="Selected limit" value={money(selectedLimitVal, currency)} note="Max allowed credit" icon={CircleDollarSign} tone="purple" />
      </div>

      <ExplainBox title="Managing customer khata / credit" tone="info">
        Click any customer row to open their full <strong>Customer Details Drawer</strong> (profile, sales history, credit ledger, and payments), or switch to <strong>Credit, Payments & Ledger</strong> to post manual charges or receive payments.
      </ExplainBox>

      <div className="workspace-tabs" role="tablist">
        <button role="tab" aria-selected={tab === 'directory'} className={tab === 'directory' ? 'selected' : ''} onClick={() => setTab('directory')}>Customers Directory</button>
        <button role="tab" aria-selected={tab === 'credit'} className={tab === 'credit' ? 'selected' : ''} onClick={() => setTab('credit')}>Credit, Payments & Ledger</button>
      </div>

      {tab === 'directory' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head">
              <div><h2>{editingId ? 'Edit customer' : 'Add customer'}</h2><p>Create or update a customer account and credit limit.</p></div>
              <UserPlus size={20} />
            </div>
            <form className="action-form" onSubmit={saveCustomer}>
              <div className="form-grid">
                <Field label="Name *" value={customerForm.name} onChange={e => setCustomerForm(f => ({ ...f, name: e.target.value }))} required maxLength={160} />
                <Field label="Phone" value={customerForm.phone} onChange={e => setCustomerForm(f => ({ ...f, phone: e.target.value }))} maxLength={20} />
                <Field label="Email" type="email" value={customerForm.email} onChange={e => setCustomerForm(f => ({ ...f, email: e.target.value }))} maxLength={254} />
                <Field label="Credit limit" type="number" min="0" step="0.01" value={customerForm.creditLimit} onChange={e => setCustomerForm(f => ({ ...f, creditLimit: e.target.value }))} />
                <Field label="Address" value={customerForm.address} onChange={e => setCustomerForm(f => ({ ...f, address: e.target.value }))} maxLength={500} />
                <Field label="Notes" value={customerForm.notes} onChange={e => setCustomerForm(f => ({ ...f, notes: e.target.value }))} maxLength={1000} />
              </div>
              <div className="inline-actions">
                <button className="primary" disabled={busy || !customerForm.name.trim()}>{editingId ? 'Update customer' : 'Create customer'}</button>
                {editingId && (
                  <button type="button" className="outline" onClick={() => { setEditingId(null); setCustomerForm({ name: '', phone: '', email: '', address: '', notes: '', creditLimit: '0' }); }}>Cancel</button>
                )}
              </div>
            </form>
          </section>

          <DataTable
            title="Customer Directory"
            rows={customers}
            columns={customerColumns}
            loading={busy}
            empty="No customers yet."
            selectedId={selectedId}
            exportFilename="customers.csv"
            onRowClick={openCustomerDrawer}
            rowActions={row => (
              <>
                <button type="button" className="outline small-btn" onClick={() => openCustomerDrawer(row)}>
                  <Eye size={13} /> Details
                </button>
                <button
                  type="button"
                  className="outline small-btn"
                  onClick={() => {
                    setEditingId(row.id);
                    setCustomerForm({
                      name: row.name || '', phone: row.phone || '', email: row.email || '',
                      address: row.address || '', notes: row.notes || '', creditLimit: String(row.creditLimit ?? '0'),
                    });
                  }}
                >
                  Edit
                </button>
                <button type="button" className="outline small-btn" onClick={() => setDeleteTarget(row)}>
                  <Trash2 size={13} />
                </button>
              </>
            )}
          />
        </>
      )}

      {tab === 'credit' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head">
              <div><h2>Select customer</h2><p>View outstanding balance, record charges, or receive credit payments.</p></div>
              <Users size={20} />
            </div>
            <div className="form-grid" style={{ paddingTop: 14 }}>
              <label className="field field-wide">
                <span>Customer</span>
                <select value={selectedId} onChange={e => setSelectedId(e.target.value)}>
                  <option value="">Select customer</option>
                  {customers.map(c => <option key={c.id} value={c.id}>{c.name}{c.phone ? ` · ${c.phone}` : ''}</option>)}
                </select>
              </label>
            </div>
            {balance && (
              <div className="summary-strip">
                <span>Outstanding balance: <strong>{money(balance.outstandingBalance ?? balance.balance ?? 0, currency)}</strong></span>
                <span>Credit limit: <strong>{money(balance.creditLimit ?? 0, currency)}</strong></span>
              </div>
            )}
          </section>

          {selectedId && (
            <>
              <section className="table-card form-card">
                <div className="form-card-head"><div><h2>Record charge</h2><p>Add a manual credit charge to this customer.</p></div><CreditCard size={20} /></div>
                <form className="action-form" onSubmit={submitCharge}>
                  <div className="form-grid">
                    <Field label="Charge date *" type="date" value={chargeForm.chargeDate} onChange={e => setChargeForm(f => ({ ...f, chargeDate: e.target.value }))} required />
                    <Field label="Amount *" type="number" min="0.0001" step="0.01" value={chargeForm.amount} onChange={e => setChargeForm(f => ({ ...f, amount: e.target.value }))} required />
                    <Field label="Description *" value={chargeForm.description} onChange={e => setChargeForm(f => ({ ...f, description: e.target.value }))} required maxLength={300} />
                  </div>
                  <button className="primary" disabled={busy}>Record charge</button>
                </form>
              </section>

              <section className="table-card form-card">
                <div className="form-card-head"><div><h2>Record payment</h2><p>Receive a payment from the customer and optionally allocate to a charge.</p></div><CreditCard size={20} /></div>
                <form className="action-form" onSubmit={submitPayment}>
                  <div className="form-grid">
                    <Field label="Payment date *" type="date" value={paymentForm.paymentDate} onChange={e => setPaymentForm(f => ({ ...f, paymentDate: e.target.value }))} required />
                    <label className="field">
                      <span>Payment method *</span>
                      <select value={paymentForm.paymentMethod} onChange={e => setPaymentForm(f => ({ ...f, paymentMethod: e.target.value }))}>
                        {['CASH', 'UPI', 'CARD', 'BANK'].map(m => <option key={m} value={m}>{m}</option>)}
                      </select>
                    </label>
                    <Field label="Amount *" type="number" min="0.0001" step="0.01" value={paymentForm.amount} onChange={e => setPaymentForm(f => ({ ...f, amount: e.target.value }))} required />
                    <label className="field">
                      <span>Allocate to charge (optional)</span>
                      <select value={paymentForm.chargeId} onChange={e => setPaymentForm(f => ({ ...f, chargeId: e.target.value }))}>
                        <option value="">Unallocated / auto</option>
                        {charges.map(ch => <option key={ch.id} value={ch.id}>{ch.description} · {money(ch.amount, currency)}</option>)}
                      </select>
                    </label>
                    <Field label="Reference number" value={paymentForm.referenceNumber} onChange={e => setPaymentForm(f => ({ ...f, referenceNumber: e.target.value }))} maxLength={100} />
                    <Field label="Notes" value={paymentForm.notes} onChange={e => setPaymentForm(f => ({ ...f, notes: e.target.value }))} maxLength={500} />
                  </div>
                  <button className="primary" disabled={busy}>Record payment</button>
                </form>
              </section>

              <DataTable title="Customer Ledger" rows={ledger} empty="No ledger entries yet." exportFilename="customer-ledger.csv" />
              <DataTable title="Charges" rows={charges} empty="No charges yet." />
              <DataTable title="Payments" rows={payments} empty="No payments yet." />
            </>
          )}
        </>
      )}

      <DetailsDrawer
        open={drawerOpen && Boolean(selectedCustomer)}
        title={selectedCustomer?.name || 'Customer Details'}
        subtitle={selectedCustomer?.phone || selectedCustomer?.email || 'Customer profile & khata'}
        onClose={() => setDrawerOpen(false)}
      >
        {selectedCustomer && (
          <>
            <div className="detail-kv-grid">
              <div className="detail-kv"><span>Phone</span><strong>{selectedCustomer.phone || '—'}</strong></div>
              <div className="detail-kv"><span>Email</span><strong>{selectedCustomer.email || '—'}</strong></div>
              <div className="detail-kv"><span>Credit Limit</span><strong>{money(balance?.creditLimit ?? selectedCustomer.creditLimit ?? 0, currency)}</strong></div>
              <div className="detail-kv"><span>Outstanding Balance</span><strong>{money(balance?.outstandingBalance ?? balance?.balance ?? 0, currency)}</strong></div>
              <div className="detail-kv" style={{ gridColumn: '1 / -1' }}><span>Address</span><strong>{selectedCustomer.address || '—'}</strong></div>
            </div>

            <DataTable title="Sales History" rows={customerInvoices} search={false} empty="No sales invoices for this customer." />
            <DataTable title="Credit Ledger" rows={ledger} search={false} empty="No ledger entries." />
            <DataTable title="Payment History" rows={payments} search={false} empty="No payments recorded." />
          </>
        )}
      </DetailsDrawer>

      <ConfirmationDialog
        open={Boolean(deleteTarget)}
        title="Delete customer?"
        message={`Are you sure you want to archive "${deleteTarget?.name}"?`}
        confirmLabel="Delete"
        danger
        busy={busy}
        onConfirm={confirmDeleteCustomer}
        onCancel={() => setDeleteTarget(null)}
      />
    </>
  );
}
