import React, { useCallback, useEffect, useState } from 'react';
import { ArrowDownRight, ArrowLeftRight, ArrowUpRight, CircleDollarSign, CreditCard, Layers, RefreshCw, Wallet } from 'lucide-react';
import { api } from '../api';
import { ExplainBox, HorizontalBarList } from '../components/Charts';
import { DataTable, Field, Metric, PageTitle, StatusBadge, iso, money, today, unwrapArray } from '../components/ui';

export function ExpensesWorkspace({ currency }) {
  const [tab, setTab] = useState('expenses');
  const [expenses, setExpenses] = useState([]);
  const [categories, setCategories] = useState([]);
  const [selectedExpense, setSelectedExpense] = useState(null);
  const [catForm, setCatForm] = useState({ name: '', description: '' });
  const [expForm, setExpForm] = useState({ categoryId: '', expenseDate: iso(today), description: '', payee: '', amount: '', dueDate: '', notes: '' });
  const [payForm, setPayForm] = useState({ paymentDate: iso(today), paymentMethod: 'CASH', amount: '', referenceNumber: '', notes: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    setBusy(true);
    setError('');
    try {
      const [e, c] = await Promise.all([api('/api/v1/expenses'), api('/api/v1/expenses/categories')]);
      setExpenses(unwrapArray(e));
      setCategories(unwrapArray(c));
    } catch (err) {
      setError(err.message || 'Unable to load expenses.');
    } finally {
      setBusy(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  async function createCategory(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api('/api/v1/expenses/categories', { method: 'POST', body: { name: catForm.name, description: catForm.description || null } });
      setMessage('Expense category created.');
      setCatForm({ name: '', description: '' });
      await load();
    } catch (err) {
      setError(err.message || 'Unable to create category.');
    } finally {
      setBusy(false);
    }
  }

  async function createExpense(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api('/api/v1/expenses', {
        method: 'POST',
        body: {
          categoryId: expForm.categoryId,
          expenseDate: expForm.expenseDate,
          description: expForm.description,
          payee: expForm.payee || null,
          amount: Number(expForm.amount),
          dueDate: expForm.dueDate || null,
          notes: expForm.notes || null,
        },
      });
      setMessage('Expense recorded.');
      setExpForm({ categoryId: expForm.categoryId, expenseDate: iso(today), description: '', payee: '', amount: '', dueDate: '', notes: '' });
      await load();
    } catch (err) {
      setError(err.message || 'Unable to record expense.');
    } finally {
      setBusy(false);
    }
  }

  async function payExpense(e) {
    e.preventDefault();
    if (!selectedExpense?.id) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api(`/api/v1/expenses/${selectedExpense.id}/payments`, {
        method: 'POST',
        body: {
          paymentDate: payForm.paymentDate,
          paymentMethod: payForm.paymentMethod,
          amount: Number(payForm.amount),
          referenceNumber: payForm.referenceNumber || null,
          notes: payForm.notes || null,
        },
      });
      setMessage('Expense payment recorded.');
      setPayForm({ paymentDate: iso(today), paymentMethod: 'CASH', amount: '', referenceNumber: '', notes: '' });
      await load();
    } catch (err) {
      setError(err.message || 'Unable to record payment.');
    } finally {
      setBusy(false);
    }
  }

  const totalExpenses = expenses.reduce((s, x) => s + Number(x.amount ?? 0), 0);
  const totalDue = expenses.reduce((s, x) => s + Number(x.dueAmount ?? 0), 0);
  const totalPaid = Math.max(0, totalExpenses - totalDue);
  const byCat = Object.values(expenses.reduce((acc, x) => {
    const name = x.categoryName || 'Uncategorized';
    if (!acc[name]) acc[name] = { key: name, label: name, value: 0, count: 0 };
    acc[name].value += Number(x.amount ?? 0);
    acc[name].count += 1;
    return acc;
  }, {})).sort((a, b) => b.value - a.value).map(c => ({ ...c, sub: `${c.count} expense(s)` }));

  return (
    <>
      <PageTitle
        title="Expenses"
        subtitle="Track shop operating costs, categories, and expense payments."
        action={<button className="outline" onClick={load} disabled={busy}><RefreshCw size={15} /> Refresh</button>}
      />
      {error && <div className="alert error">{error}</div>}
      {message && <div className="alert success">{message}</div>}

      <div className="metrics-grid" style={{ marginBottom: 18 }}>
        <Metric title="Total expenses" value={money(totalExpenses, currency)} note={`${expenses.length} recorded bills`} icon={Wallet} tone="orange" />
        <Metric title="Paid" value={money(totalPaid, currency)} note="Settled expenses" icon={CircleDollarSign} />
        <Metric title="Unpaid / due" value={money(totalDue, currency)} note="Pending payment" icon={CreditCard} tone="purple" />
        <Metric title="Categories" value={String(categories.length)} note="Active cost buckets" icon={Layers} tone="blue" />
      </div>

      {byCat.length > 0 && (
        <div style={{ marginBottom: 20 }}>
          <HorizontalBarList title="Spending by category" subtitle="Visual breakdown of shop overheads" items={byCat} color="amber" currency={currency} />
        </div>
      )}

      <div className="workspace-tabs" role="tablist">
        <button role="tab" aria-selected={tab === 'expenses'} className={tab === 'expenses' ? 'selected' : ''} onClick={() => setTab('expenses')}>Expenses & payments</button>
        <button role="tab" aria-selected={tab === 'categories'} className={tab === 'categories' ? 'selected' : ''} onClick={() => setTab('categories')}>Categories</button>
      </div>

      {tab === 'expenses' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Record expense</h2><p>Log rent, utilities, wages, or other shop expenses.</p></div><Wallet size={20} /></div>
            <form className="action-form" onSubmit={createExpense}>
              <div className="form-grid">
                <label className="field">
                  <span>Category *</span>
                  <select value={expForm.categoryId} onChange={e => setExpForm(f => ({ ...f, categoryId: e.target.value }))} required>
                    <option value="">Select category</option>
                    {categories.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}
                  </select>
                </label>
                <Field label="Expense date *" type="date" value={expForm.expenseDate} onChange={e => setExpForm(f => ({ ...f, expenseDate: e.target.value }))} required />
                <Field label="Amount *" type="number" min="0.01" step="0.01" value={expForm.amount} onChange={e => setExpForm(f => ({ ...f, amount: e.target.value }))} required />
                <Field label="Payee" value={expForm.payee} onChange={e => setExpForm(f => ({ ...f, payee: e.target.value }))} maxLength={160} />
                <Field label="Due date" type="date" value={expForm.dueDate} onChange={e => setExpForm(f => ({ ...f, dueDate: e.target.value }))} />
                <Field label="Description *" value={expForm.description} onChange={e => setExpForm(f => ({ ...f, description: e.target.value }))} required maxLength={300} />
                <Field label="Notes" value={expForm.notes} onChange={e => setExpForm(f => ({ ...f, notes: e.target.value }))} maxLength={500} />
              </div>
              <button className="primary" disabled={busy || !expForm.categoryId}>Record expense</button>
            </form>
          </section>

          <div className="data-section-title"><h2>Expenses</h2><span>Click a row to record a payment</span></div>
          <DataTable
            rows={expenses}
            loading={busy}
            empty="No expenses recorded."
            selectedId={selectedExpense?.id}
            onRowClick={row => {
              setSelectedExpense(row);
              setPayForm(f => ({ ...f, amount: String(row.balanceDue ?? row.amount ?? '') }));
            }}
          />

          {selectedExpense && (
            <section className="table-card form-card">
              <div className="form-card-head"><div><h2>Pay expense: {selectedExpense.description}</h2><p>Amount: {money(selectedExpense.amount, currency)}</p></div><CreditCard size={20} /></div>
              <form className="action-form" onSubmit={payExpense}>
                <div className="form-grid">
                  <Field label="Payment date *" type="date" value={payForm.paymentDate} onChange={e => setPayForm(f => ({ ...f, paymentDate: e.target.value }))} required />
                  <label className="field">
                    <span>Payment method *</span>
                    <select value={payForm.paymentMethod} onChange={e => setPayForm(f => ({ ...f, paymentMethod: e.target.value }))}>
                      {['CASH', 'UPI', 'BANK', 'CARD'].map(m => <option key={m} value={m}>{m}</option>)}
                    </select>
                  </label>
                  <Field label="Amount *" type="number" min="0.01" step="0.01" value={payForm.amount} onChange={e => setPayForm(f => ({ ...f, amount: e.target.value }))} required />
                  <Field label="Reference number" value={payForm.referenceNumber} onChange={e => setPayForm(f => ({ ...f, referenceNumber: e.target.value }))} maxLength={100} />
                  <Field label="Notes" value={payForm.notes} onChange={e => setPayForm(f => ({ ...f, notes: e.target.value }))} maxLength={500} />
                </div>
                <button className="primary" disabled={busy}>Record expense payment</button>
              </form>
            </section>
          )}
        </>
      )}

      {tab === 'categories' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Create expense category</h2><p>Organize operating costs into categories.</p></div><Layers size={20} /></div>
            <form className="action-form" onSubmit={createCategory}>
              <div className="form-grid">
                <Field label="Category name *" value={catForm.name} onChange={e => setCatForm(f => ({ ...f, name: e.target.value }))} required maxLength={100} />
                <Field label="Description" value={catForm.description} onChange={e => setCatForm(f => ({ ...f, description: e.target.value }))} maxLength={300} />
              </div>
              <button className="primary" disabled={busy || !catForm.name.trim()}>Create category</button>
            </form>
          </section>
          <div className="data-section-title"><h2>Expense categories</h2><span>{categories.length} categories</span></div>
          <DataTable rows={categories} loading={busy} empty="No expense categories yet." />
        </>
      )}
    </>
  );
}

export function CashbookWorkspace({ currency = 'INR' }) {
  const [accounts, setAccounts] = useState([]);
  const [entries, setEntries] = useState([]);
  const [manualForm, setManualForm] = useState({ accountId: '', entryDate: iso(today), direction: 'IN', amount: '', description: '', reason: '' });
  const [transferForm, setTransferForm] = useState({ fromAccountId: '', toAccountId: '', entryDate: iso(today), amount: '', description: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    setBusy(true);
    setError('');
    try {
      const [acc, ent] = await Promise.all([api('/api/v1/cashbook/accounts'), api('/api/v1/cashbook/entries')]);
      const accList = unwrapArray(acc);
      setAccounts(accList);
      setEntries(unwrapArray(ent));
      if (accList.length > 0 && !manualForm.accountId) {
        setManualForm(f => ({ ...f, accountId: accList[0].id }));
      }
    } catch (err) {
      setError(err.message || 'Unable to load cashbook.');
    } finally {
      setBusy(false);
    }
  }, [manualForm.accountId]);

  useEffect(() => { load(); }, [load]);

  async function submitManual(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api('/api/v1/cashbook/manual-entries', {
        method: 'POST',
        body: {
          accountId: manualForm.accountId,
          entryDate: manualForm.entryDate,
          direction: manualForm.direction,
          amount: Number(manualForm.amount),
          description: manualForm.description,
          reason: manualForm.reason,
        },
      });
      setMessage('Manual cashbook entry posted.');
      setManualForm(f => ({ ...f, amount: '', description: '', reason: '' }));
      await load();
    } catch (err) {
      setError(err.message || 'Unable to post manual entry.');
    } finally {
      setBusy(false);
    }
  }

  async function submitTransfer(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api('/api/v1/cashbook/transfers', {
        method: 'POST',
        body: {
          fromAccountId: transferForm.fromAccountId,
          toAccountId: transferForm.toAccountId,
          entryDate: transferForm.entryDate,
          amount: Number(transferForm.amount),
          description: transferForm.description,
        },
      });
      setMessage('Account transfer posted.');
      setTransferForm({ fromAccountId: '', toAccountId: '', entryDate: iso(today), amount: '', description: '' });
      await load();
    } catch (err) {
      setError(err.message || 'Unable to transfer funds.');
    } finally {
      setBusy(false);
    }
  }

  const totalBalance = accounts.reduce((s, a) => s + Number(a.balance ?? 0), 0);
  const totalIn = entries.filter(e => e.direction === 'IN').reduce((s, e) => s + Number(e.amount ?? 0), 0);
  const totalOut = entries.filter(e => e.direction === 'OUT').reduce((s, e) => s + Number(e.amount ?? 0), 0);
  const accountBars = accounts.map(a => ({
    key: a.id,
    label: `${a.name} (${a.accountType})`,
    value: Math.max(0, Number(a.balance ?? 0)),
    sub: `Code: ${a.accountCode} · Current balance: ${money(a.balance ?? 0, currency)}`,
  }));

  return (
    <>
      <PageTitle
        title="Cashbook"
        subtitle="View account balances, post manual cash/bank entries, and transfer between accounts."
        action={<button className="outline" onClick={load} disabled={busy}><RefreshCw size={15} /> Refresh</button>}
      />
      {error && <div className="alert error">{error}</div>}
      {message && <div className="alert success">{message}</div>}

      <ExplainBox title="How the Cashbook works" tone="info">
        Sales, customer collections, supplier payments, and expense payments automatically post into your Cash, UPI, Bank, and Card accounts. Use <strong>Manual entry</strong> for owner capital/withdrawals and <strong>Transfer</strong> when depositing cash into the bank.
      </ExplainBox>

      <div className="metrics-grid" style={{ marginBottom: 18 }}>
        <Metric title="Total balance" value={money(totalBalance, currency)} note={`Across ${accounts.length} account(s)`} icon={Wallet} />
        <Metric title="Total inflows (IN)" value={money(totalIn, currency)} note="Receipts & deposits" icon={ArrowUpRight} tone="blue" />
        <Metric title="Total outflows (OUT)" value={money(totalOut, currency)} note="Payments & withdrawals" icon={ArrowDownRight} tone="orange" />
        <Metric title="Net cash movement" value={money(totalIn - totalOut, currency)} note="Inflows minus outflows" icon={CircleDollarSign} tone="purple" />
      </div>

      {accountBars.length > 0 && (
        <div style={{ marginBottom: 20 }}>
          <HorizontalBarList title="Balance by account" subtitle="Where your liquid funds are held" items={accountBars} color="emerald" currency={currency} />
        </div>
      )}

      <section className="table-card form-card">
        <div className="form-card-head"><div><h2>Post manual entry</h2><p>Record owner capital injection, withdrawal, or cash adjustment.</p></div><CreditCard size={20} /></div>
        <form className="action-form" onSubmit={submitManual}>
          <div className="form-grid">
            <label className="field">
              <span>Account *</span>
              <select value={manualForm.accountId} onChange={e => setManualForm(f => ({ ...f, accountId: e.target.value }))} required>
                <option value="">Select account</option>
                {accounts.map(a => <option key={a.id} value={a.id}>{a.name} ({a.accountType})</option>)}
              </select>
            </label>
            <Field label="Entry date *" type="date" value={manualForm.entryDate} onChange={e => setManualForm(f => ({ ...f, entryDate: e.target.value }))} required />
            <label className="field">
              <span>Direction *</span>
              <select value={manualForm.direction} onChange={e => setManualForm(f => ({ ...f, direction: e.target.value }))}>
                <option value="IN">IN (Cash / funds in)</option>
                <option value="OUT">OUT (Cash / funds out)</option>
              </select>
            </label>
            <Field label="Amount *" type="number" min="0.01" step="0.01" value={manualForm.amount} onChange={e => setManualForm(f => ({ ...f, amount: e.target.value }))} required />
            <Field label="Description *" value={manualForm.description} onChange={e => setManualForm(f => ({ ...f, description: e.target.value }))} required maxLength={300} />
            <Field label="Reason *" value={manualForm.reason} onChange={e => setManualForm(f => ({ ...f, reason: e.target.value }))} required maxLength={300} />
          </div>
          <button className="primary" disabled={busy || !manualForm.accountId}>Post manual entry</button>
        </form>
      </section>

      <section className="table-card form-card">
        <div className="form-card-head"><div><h2>Transfer between accounts</h2><p>Move money between cash drawer and bank/UPI accounts.</p></div><ArrowLeftRight size={20} /></div>
        <form className="action-form" onSubmit={submitTransfer}>
          <div className="form-grid">
            <label className="field">
              <span>From account *</span>
              <select value={transferForm.fromAccountId} onChange={e => setTransferForm(f => ({ ...f, fromAccountId: e.target.value }))} required>
                <option value="">Select source</option>
                {accounts.map(a => <option key={a.id} value={a.id}>{a.name}</option>)}
              </select>
            </label>
            <label className="field">
              <span>To account *</span>
              <select value={transferForm.toAccountId} onChange={e => setTransferForm(f => ({ ...f, toAccountId: e.target.value }))} required>
                <option value="">Select destination</option>
                {accounts.map(a => <option key={a.id} value={a.id}>{a.name}</option>)}
              </select>
            </label>
            <Field label="Date *" type="date" value={transferForm.entryDate} onChange={e => setTransferForm(f => ({ ...f, entryDate: e.target.value }))} required />
            <Field label="Amount *" type="number" min="0.01" step="0.01" value={transferForm.amount} onChange={e => setTransferForm(f => ({ ...f, amount: e.target.value }))} required />
            <Field label="Description *" value={transferForm.description} onChange={e => setTransferForm(f => ({ ...f, description: e.target.value }))} required maxLength={300} />
          </div>
          <button className="primary" disabled={busy || !transferForm.fromAccountId || !transferForm.toAccountId}>Post transfer</button>
        </form>
      </section>

      <DataTable
        title="Cashbook Accounts"
        rows={accounts}
        loading={busy}
        empty="No cashbook accounts found."
        exportFilename="cashbook-accounts.csv"
      />
      <DataTable
        title="Cashbook Transactions"
        rows={entries.map(e => ({
          ...e,
          debit: e.direction === 'OUT' ? e.amount : null,
          credit: e.direction === 'IN' ? e.amount : null,
        }))}
        columns={[
          { key: 'entryDate', label: 'Date' },
          { key: 'sourceType', label: 'Type', render: v => <StatusBadge value={v} /> },
          { key: 'description', label: 'Description' },
          { key: 'direction', label: 'Direction', render: v => <StatusBadge value={v} /> },
          { key: 'debit', label: 'Debit (OUT)', render: v => v ? <span className="cell-num" style={{ color: 'var(--danger)' }}>{money(v, currency)}</span> : <span className="cell-muted">—</span> },
          { key: 'credit', label: 'Credit (IN)', render: v => v ? <span className="cell-num" style={{ color: 'var(--success)' }}>{money(v, currency)}</span> : <span className="cell-muted">—</span> },
        ]}
        filters={[{ key: 'direction', label: 'Directions', options: ['IN', 'OUT'] }]}
        loading={busy}
        empty="No cashbook entries yet."
        exportFilename="cashbook-entries.csv"
      />
    </>
  );
}
