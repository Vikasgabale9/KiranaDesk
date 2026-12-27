import React, { useCallback, useEffect, useState } from 'react';
import { AlertTriangle, Boxes, Clock, Eye, EyeOff, KeyRound, RefreshCw, Settings2, ShieldAlert, Store, UserPlus, UserRound, Users } from 'lucide-react';
import { api } from '../api';
import { ExplainBox, HorizontalBarList } from '../components/Charts';
import { DataTable, Field, Metric, PageTitle, isPasswordPolicyValid, unwrapArray } from '../components/ui';

export function AccountSettings({ onProfileUpdated }) {
  const [profileName, setProfileName] = useState('');
  const [profileEmail, setProfileEmail] = useState('');
  const [profilePhone, setProfilePhone] = useState('');
  const [form, setForm] = useState({ currentPassword: '', newPassword: '', confirmPassword: '' });
  const [visible, setVisible] = useState({ current: false, next: false, confirm: false });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  useEffect(() => {
    api('/api/v1/me/profile')
      .then(p => {
        if (p) {
          setProfileName(p.fullName || '');
          setProfileEmail(p.email || '');
          setProfilePhone(p.phone || '');
        }
      })
      .catch(() => {});
  }, []);

  const update = e => setForm(v => ({ ...v, [e.target.name]: e.target.value }));

  async function saveProfile(e) {
    e.preventDefault();
    setError('');
    setMessage('');
    setBusy(true);
    try {
      const updated = await api('/api/v1/me/profile', { method: 'PUT', body: { fullName: profileName } });
      setMessage('Profile updated.');
      if (onProfileUpdated) onProfileUpdated(updated);
    } catch (err) {
      setError(err.message || 'Unable to update profile.');
    } finally {
      setBusy(false);
    }
  }

  async function submitPassword(e) {
    e.preventDefault();
    setError('');
    setMessage('');
    if (form.newPassword !== form.confirmPassword) { setError('New password and confirmation do not match.'); return; }
    if (!isPasswordPolicyValid(form.newPassword)) { setError('Password must be at least 12 characters, include an uppercase letter, a number and a special character, and not exceed 72 UTF-8 bytes.'); return; }
    if (form.currentPassword === form.newPassword) { setError('New password must be different from your current password.'); return; }
    setBusy(true);
    try {
      await api('/api/v1/me/change-password', { method: 'POST', body: { currentPassword: form.currentPassword, newPassword: form.newPassword } });
      setMessage('Password updated successfully.');
      setForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
    } catch (err) {
      setError(err.message || 'Unable to update password.');
    } finally {
      setBusy(false);
    }
  }

  const passwordField = (label, name, key, placeholder) => (
    <label className="field password-setting-field">
      <span>{label}</span>
      <div className="password-wrap">
        <input
          name={name}
          type={visible[key] ? 'text' : 'password'}
          value={form[name]}
          onChange={update}
          autoComplete="current-password"
          required
          minLength={name === 'currentPassword' ? 1 : 12}
          placeholder={placeholder}
        />
        <button type="button" className="password-toggle" aria-label={visible[key] ? 'Hide password' : 'Show password'} onClick={() => setVisible(v => ({ ...v, [key]: !v[key] }))}>
          {visible[key] ? <EyeOff size={17} /> : <Eye size={17} />}
        </button>
      </div>
    </label>
  );

  return (
    <>
      <PageTitle title="Account settings" subtitle="Manage your profile details and sign-in password." />
      {error && <div className="alert error">{error}</div>}
      {message && <div className="alert success">{message}</div>}

      <section className="table-card form-card">
        <div className="form-card-head"><div><h2>Profile</h2><p>Update your display name.</p></div><UserRound size={20} /></div>
        <form className="action-form" onSubmit={saveProfile}>
          <div className="form-grid">
            <Field label="Full name *" value={profileName} onChange={e => setProfileName(e.target.value)} required maxLength={120} />
            <Field label="Email" value={profileEmail} disabled />
            <Field label="Phone" value={profilePhone} disabled />
          </div>
          <button className="primary" disabled={busy || !profileName.trim()}>Save profile</button>
        </form>
      </section>

      <section className="table-card account-settings-card">
        <div className="account-settings-heading"><div className="metric-icon"><KeyRound size={20} /></div><div><h2>Update password</h2><p>Confirm your current password before choosing a new one.</p></div></div>
        <form className="account-password-form" onSubmit={submitPassword}>
          {passwordField('Current password', 'currentPassword', 'current', 'Enter current password')}
          {passwordField('New password', 'newPassword', 'next', 'At least 12 characters')}
          {passwordField('Confirm new password', 'confirmPassword', 'confirm', 'Re-enter new password')}
          <div className="password-policy"><strong>Password requirements</strong><span>At least 12 characters, one uppercase letter, one number and one special character.</span></div>
          <button className="primary account-submit" disabled={busy}>{busy ? 'Updating…' : 'Update password'}</button>
        </form>
      </section>
    </>
  );
}

export function ShopManagementWorkspace({ activeShop, onShopsChanged }) {
  const shopId = activeShop?.id;
  const [tab, setTab] = useState('shop');
  const [inactiveShops, setInactiveShops] = useState([]);
  const [members, setMembers] = useState([]);
  const [invitations, setInvitations] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);
  const [shopForm, setShopForm] = useState({
    name: activeShop?.name || '',
    phone: activeShop?.phone || '',
    address: activeShop?.address || '',
    gstin: activeShop?.gstin || '',
    currency: activeShop?.currency || 'INR',
    timezone: activeShop?.timezone || 'Asia/Kolkata',
    financialYearStartMonth: String(activeShop?.financialYearStartMonth || 4),
  });
  const [newShopForm, setNewShopForm] = useState({ name: '', phone: '', address: '', gstin: '', currency: 'INR', timezone: 'Asia/Kolkata', financialYearStartMonth: '4' });
  const [memberForm, setMemberForm] = useState({ email: '', phone: '', role: 'STAFF' });
  const [inviteForm, setInviteForm] = useState({ email: '', phone: '', role: 'STAFF' });
  const [lastInviteToken, setLastInviteToken] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    if (!shopId) return;
    setBusy(true);
    setError('');
    try {
      const [inact, mem, inv, aud] = await Promise.all([
        api('/api/v1/shops/inactive').catch(() => []),
        api(`/api/v1/shops/${shopId}/members`).catch(() => []),
        api(`/api/v1/shops/${shopId}/invitations`).catch(() => []),
        api(`/api/v1/shops/${shopId}/audit`).catch(() => []),
      ]);
      setInactiveShops(unwrapArray(inact));
      setMembers(unwrapArray(mem));
      setInvitations(unwrapArray(inv));
      setAuditLogs(unwrapArray(aud));
    } catch (e) {
      setError(e.message || 'Unable to load shop settings.');
    } finally {
      setBusy(false);
    }
  }, [shopId]);

  useEffect(() => { load(); }, [load]);

  async function updateShop(e) {
    e.preventDefault();
    if (!shopId) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api(`/api/v1/shops/${shopId}`, {
        method: 'PUT',
        body: {
          name: shopForm.name,
          phone: shopForm.phone || null,
          address: shopForm.address || null,
          gstin: shopForm.gstin || null,
          currency: shopForm.currency,
          timezone: shopForm.timezone,
          financialYearStartMonth: Number(shopForm.financialYearStartMonth),
        },
      });
      setMessage('Shop details updated.');
      if (onShopsChanged) await onShopsChanged();
    } catch (err) {
      setError(err.message || 'Unable to update shop.');
    } finally {
      setBusy(false);
    }
  }

  async function createShop(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api('/api/v1/shops', {
        method: 'POST',
        body: {
          name: newShopForm.name,
          phone: newShopForm.phone || null,
          address: newShopForm.address || null,
          gstin: newShopForm.gstin || null,
          currency: newShopForm.currency || 'INR',
          timezone: newShopForm.timezone || 'Asia/Kolkata',
          financialYearStartMonth: Number(newShopForm.financialYearStartMonth || 4),
        },
      });
      setMessage('New shop created.');
      setNewShopForm({ name: '', phone: '', address: '', gstin: '', currency: 'INR', timezone: 'Asia/Kolkata', financialYearStartMonth: '4' });
      if (onShopsChanged) await onShopsChanged();
    } catch (err) {
      setError(err.message || 'Unable to create shop.');
    } finally {
      setBusy(false);
    }
  }

  async function reactivateShop(id) {
    setBusy(true);
    setError('');
    try {
      await api(`/api/v1/shops/${id}/reactivate`, { method: 'POST' });
      setMessage('Shop reactivated.');
      await load();
      if (onShopsChanged) await onShopsChanged();
    } catch (err) {
      setError(err.message || 'Unable to reactivate shop.');
    } finally {
      setBusy(false);
    }
  }

  async function addMember(e) {
    e.preventDefault();
    if (!shopId) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api(`/api/v1/shops/${shopId}/members`, {
        method: 'POST',
        body: { email: memberForm.email || null, phone: memberForm.phone || null, role: memberForm.role },
      });
      setMessage('Member added to shop.');
      setMemberForm({ email: '', phone: '', role: 'STAFF' });
      await load();
    } catch (err) {
      setError(err.message || 'Unable to add member.');
    } finally {
      setBusy(false);
    }
  }

  async function sendInvitation(e) {
    e.preventDefault();
    if (!shopId) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const res = await api(`/api/v1/shops/${shopId}/invitations`, {
        method: 'POST',
        body: { email: inviteForm.email || null, phone: inviteForm.phone || null, role: inviteForm.role },
      });
      setLastInviteToken(res?.token || res?.inviteToken || '');
      setMessage('Invitation created.');
      setInviteForm({ email: '', phone: '', role: 'STAFF' });
      await load();
    } catch (err) {
      setError(err.message || 'Unable to create invitation.');
    } finally {
      setBusy(false);
    }
  }

  async function revokeInvitation(invitationId) {
    setBusy(true);
    setError('');
    try {
      await api(`/api/v1/shops/${shopId}/invitations/${invitationId}`, { method: 'DELETE' });
      setMessage('Invitation revoked.');
      await load();
    } catch (err) {
      setError(err.message || 'Unable to revoke invitation.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <PageTitle
        title="Shop & team"
        subtitle="Configure shop settings, manage staff members, invitations, and audit logs."
        action={<button className="outline" onClick={load} disabled={busy}><RefreshCw size={15} /> Refresh</button>}
      />
      {error && <div className="alert error">{error}</div>}
      {message && <div className="alert success">{message}</div>}
      {lastInviteToken && <div className="alert success">Share this invitation token with the employee: <code>{lastInviteToken}</code></div>}

      <div className="workspace-tabs" role="tablist">
        <button role="tab" aria-selected={tab === 'shop'} className={tab === 'shop' ? 'selected' : ''} onClick={() => setTab('shop')}>Shop settings</button>
        <button role="tab" aria-selected={tab === 'team'} className={tab === 'team' ? 'selected' : ''} onClick={() => setTab('team')}>Members & invitations</button>
        <button role="tab" aria-selected={tab === 'audit'} className={tab === 'audit' ? 'selected' : ''} onClick={() => setTab('audit')}>Audit log</button>
      </div>

      {tab === 'shop' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Active shop settings</h2><p>Update shop profile, GSTIN, currency, and financial year.</p></div><Settings2 size={20} /></div>
            <form className="action-form" onSubmit={updateShop}>
              <div className="form-grid">
                <Field label="Shop name *" value={shopForm.name} onChange={e => setShopForm(f => ({ ...f, name: e.target.value }))} required maxLength={150} />
                <Field label="Phone" value={shopForm.phone} onChange={e => setShopForm(f => ({ ...f, phone: e.target.value }))} maxLength={15} />
                <Field label="GSTIN" value={shopForm.gstin} onChange={e => setShopForm(f => ({ ...f, gstin: e.target.value }))} maxLength={15} />
                <Field label="Currency *" value={shopForm.currency} onChange={e => setShopForm(f => ({ ...f, currency: e.target.value }))} required maxLength={3} />
                <Field label="Timezone *" value={shopForm.timezone} onChange={e => setShopForm(f => ({ ...f, timezone: e.target.value }))} required maxLength={50} />
                <Field label="FY start month (1-12) *" type="number" min="1" max="12" value={shopForm.financialYearStartMonth} onChange={e => setShopForm(f => ({ ...f, financialYearStartMonth: e.target.value }))} required />
                <Field label="Address" value={shopForm.address} onChange={e => setShopForm(f => ({ ...f, address: e.target.value }))} maxLength={2000} />
              </div>
              <button className="primary" disabled={busy || !shopId}>Save shop settings</button>
            </form>
          </section>

          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Create another shop</h2><p>Add a new branch or store under your owner account.</p></div><Store size={20} /></div>
            <form className="action-form" onSubmit={createShop}>
              <div className="form-grid">
                <Field label="Shop name *" value={newShopForm.name} onChange={e => setNewShopForm(f => ({ ...f, name: e.target.value }))} required maxLength={150} />
                <Field label="Phone" value={newShopForm.phone} onChange={e => setNewShopForm(f => ({ ...f, phone: e.target.value }))} maxLength={15} />
                <Field label="GSTIN" value={newShopForm.gstin} onChange={e => setNewShopForm(f => ({ ...f, gstin: e.target.value }))} maxLength={15} />
                <Field label="Address" value={newShopForm.address} onChange={e => setNewShopForm(f => ({ ...f, address: e.target.value }))} maxLength={2000} />
              </div>
              <button className="primary" disabled={busy || !newShopForm.name.trim()}>Create shop</button>
            </form>
          </section>

          {inactiveShops.length > 0 && (
            <>
              <div className="data-section-title"><h2>Inactive shops</h2><span>Click a shop to reactivate</span></div>
              <DataTable rows={inactiveShops} empty="No inactive shops." onRowClick={row => reactivateShop(row.id)} />
            </>
          )}
        </>
      )}

      {tab === 'team' && (
        <>
          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Invite employee</h2><p>Generate an invitation token for a new manager or staff member.</p></div><UserPlus size={20} /></div>
            <form className="action-form" onSubmit={sendInvitation}>
              <div className="form-grid">
                <Field label="Email (or phone)" type="email" value={inviteForm.email} onChange={e => setInviteForm(f => ({ ...f, email: e.target.value }))} />
                <Field label="Phone (international)" value={inviteForm.phone} onChange={e => setInviteForm(f => ({ ...f, phone: e.target.value }))} />
                <label className="field">
                  <span>Role *</span>
                  <select value={inviteForm.role} onChange={e => setInviteForm(f => ({ ...f, role: e.target.value }))}>
                    <option value="STAFF">STAFF</option>
                    <option value="MANAGER">MANAGER</option>
                  </select>
                </label>
              </div>
              <button className="primary" disabled={busy}>Create invitation</button>
            </form>
          </section>

          <section className="table-card form-card">
            <div className="form-card-head"><div><h2>Add existing user</h2><p>Link an already-registered user to this shop.</p></div><Users size={20} /></div>
            <form className="action-form" onSubmit={addMember}>
              <div className="form-grid">
                <Field label="Email (or phone)" type="email" value={memberForm.email} onChange={e => setMemberForm(f => ({ ...f, email: e.target.value }))} />
                <Field label="Phone (international)" value={memberForm.phone} onChange={e => setMemberForm(f => ({ ...f, phone: e.target.value }))} />
                <label className="field">
                  <span>Role *</span>
                  <select value={memberForm.role} onChange={e => setMemberForm(f => ({ ...f, role: e.target.value }))}>
                    <option value="STAFF">STAFF</option>
                    <option value="MANAGER">MANAGER</option>
                  </select>
                </label>
              </div>
              <button className="primary" disabled={busy}>Add member</button>
            </form>
          </section>

          <div className="data-section-title"><h2>Shop members</h2><span>{members.length} members</span></div>
          <DataTable rows={members} empty="No members found." />

          <div className="data-section-title"><h2>Pending invitations</h2><span>Click a pending invitation to revoke</span></div>
          <DataTable rows={invitations} empty="No invitations." onRowClick={row => { if (row.id && window.confirm('Revoke this invitation?')) revokeInvitation(row.id); }} />
        </>
      )}

      {tab === 'audit' && (
        <>
          <div className="data-section-title"><h2>Shop audit log</h2><span>{auditLogs.length} events</span></div>
          <DataTable rows={auditLogs} loading={busy} empty="No audit events recorded." />
        </>
      )}
    </>
  );
}

export function InventoryAlertsWorkspace() {
  const [expiryDays, setExpiryDays] = useState('30');
  const [inactiveDays, setInactiveDays] = useState('60');
  const [lowStock, setLowStock] = useState([]);
  const [expiry, setExpiry] = useState([]);
  const [slowMoving, setSlowMoving] = useState([]);
  const [reconciliation, setReconciliation] = useState([]);
  const [products, setProducts] = useState([]);
  const [skus, setSkus] = useState([]);
  const [selectedProduct, setSelectedProduct] = useState('');
  const [selectedSkuId, setSelectedSkuId] = useState('');
  const [reorderLevel, setReorderLevel] = useState('');
  const [adjForm, setAdjForm] = useState({ quantity: '', unitCost: '0', increase: true, batchNumber: '', expiryDate: '', reason: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    setBusy(true);
    setError('');
    try {
      const [ls, ex, sm, rec, prod] = await Promise.all([
        api('/api/v1/inventory/insights/low-stock'),
        api(`/api/v1/inventory/insights/expiry?days=${expiryDays || 30}`),
        api(`/api/v1/inventory/insights/slow-moving?inactiveDays=${inactiveDays || 60}`),
        api('/api/v1/inventory/reconciliation').catch(() => []),
        api('/api/v1/catalog/products?size=100'),
      ]);
      setLowStock(unwrapArray(ls));
      setExpiry(unwrapArray(ex));
      setSlowMoving(unwrapArray(sm));
      setReconciliation(unwrapArray(rec));
      setProducts(unwrapArray(prod));
    } catch (e) {
      setError(e.message || 'Unable to load inventory insights.');
    } finally {
      setBusy(false);
    }
  }, [expiryDays, inactiveDays]);

  useEffect(() => { load(); }, [load]);

  useEffect(() => {
    setSelectedSkuId('');
    if (!selectedProduct) { setSkus([]); return; }
    api(`/api/v1/catalog/products/${selectedProduct}/skus?size=100`).then(v => setSkus(unwrapArray(v))).catch(() => {});
  }, [selectedProduct]);

  async function saveReorderLevel(e) {
    e.preventDefault();
    if (!selectedSkuId) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api(`/api/v1/inventory/insights/sku/${selectedSkuId}/reorder-level`, {
        method: 'PUT',
        body: { reorderLevel: Number(reorderLevel) },
      });
      setMessage('Reorder level saved.');
      setReorderLevel('');
      await load();
    } catch (err) {
      setError(err.message || 'Unable to save reorder level.');
    } finally {
      setBusy(false);
    }
  }

  async function submitAdjustment(e) {
    e.preventDefault();
    if (!selectedSkuId) return;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api('/api/v1/inventory/adjustments', {
        method: 'POST',
        body: {
          skuId: selectedSkuId,
          quantity: Number(adjForm.quantity),
          unitCost: Number(adjForm.unitCost || 0),
          increase: Boolean(adjForm.increase),
          expiryDate: adjForm.expiryDate || null,
          batchNumber: adjForm.batchNumber || null,
          reason: adjForm.reason,
        },
      });
      setMessage('Inventory adjustment posted.');
      setAdjForm({ quantity: '', unitCost: '0', increase: true, batchNumber: '', expiryDate: '', reason: '' });
      await load();
    } catch (err) {
      setError(err.message || 'Unable to post adjustment.');
    } finally {
      setBusy(false);
    }
  }

  const lowStockBars = lowStock.slice(0, 8).map(r => ({
    key: r.sku_id,
    label: `${r.sku_name} (${r.sku_code})`,
    value: Number(r.shortage_quantity ?? 0),
    sub: `On hand: ${Number(r.quantity_on_hand ?? 0)} · Reorder level: ${Number(r.reorder_level ?? 0)}`,
  }));

  const slowMovingBars = slowMoving.slice(0, 8).map(r => ({
    key: r.sku_id,
    label: `${r.sku_name} (${r.sku_code})`,
    value: Number(r.quantity_on_hand ?? 0),
    sub: `${r.insight_type === 'NEVER_SOLD' ? 'Never sold yet' : `Last sold ${r.days_since_last_sale} days ago`} · Recent qty: ${Number(r.recent_sold_quantity ?? 0)}`,
  }));

  const expiredCount = expiry.filter(e => e.alert_type === 'EXPIRED').length;

  return (
    <>
      <PageTitle
        title="Inventory alerts & adjustments"
        subtitle="Spot low-stock items, approaching expiries, slow-moving stock, and post manual stock fixes."
        action={<button className="outline" onClick={load} disabled={busy}><RefreshCw size={15} /> Refresh</button>}
      />
      {error && <div className="alert error">{error}</div>}
      {message && <div className="alert success">{message}</div>}

      <div className="filter-bar">
        <Field label="Expiry window (days)" type="number" min="1" max="365" value={expiryDays} onChange={e => setExpiryDays(e.target.value)} />
        <Field label="Slow-moving lookback (days)" type="number" min="1" max="730" value={inactiveDays} onChange={e => setInactiveDays(e.target.value)} />
        <button className="primary" onClick={load} disabled={busy}>{busy ? 'Checking…' : 'Update alerts'}</button>
      </div>

      <ExplainBox title="How inventory alerts help your shop" tone={lowStock.length > 0 || expiredCount > 0 ? 'warn' : 'info'}>
        <strong>Low Stock</strong> compares your current balance against the reorder level you set below. <strong>Expiry Alerts</strong> flags batches expiring within {expiryDays} days (or already expired). <strong>Slow-Moving</strong> highlights stocked items with no recent sales in {inactiveDays} days.
      </ExplainBox>

      <div className="metrics-grid" style={{ marginBottom: 20 }}>
        <Metric title="Low stock SKUs" value={String(lowStock.length)} note="At or below reorder level" icon={AlertTriangle} tone="orange" />
        <Metric title="Expiring / expired" value={String(expiry.length)} note={`${expiredCount} already expired`} icon={Clock} tone="purple" />
        <Metric title="Slow-moving SKUs" value={String(slowMoving.length)} note={`No sale in ${inactiveDays}+ days`} icon={Boxes} tone="blue" />
        <Metric title="Reconciliation" value={String(reconciliation.length)} note="Batch vs balance checks" icon={ShieldAlert} />
      </div>

      <div className="analytics-grid">
        <HorizontalBarList
          title="Low stock shortages"
          subtitle="Units needed to reach reorder level"
          items={lowStockBars}
          color="rose"
          emptyText="No SKUs are below their reorder level."
          valueFormatter={v => `${Number(v).toFixed(0)} short`}
        />
        <HorizontalBarList
          title="Slow-moving stock on hand"
          subtitle="Stocked SKUs without recent movement"
          items={slowMovingBars}
          color="amber"
          emptyText="All stocked items are moving well."
          valueFormatter={v => `${Number(v).toFixed(0)} on hand`}
        />
      </div>

      <section className="table-card form-card">
        <div className="form-card-head"><div><h2>Reorder level & stock adjustment</h2><p>Set low-stock threshold or post a manual stock increase/decrease.</p></div><AlertTriangle size={20} /></div>
        <div className="form-grid" style={{ marginBottom: 12 }}>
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

        <form className="action-form" onSubmit={saveReorderLevel} style={{ marginBottom: 16 }}>
          <div className="form-grid">
            <Field label="Reorder level (in base units) *" type="number" min="0" step="0.000001" value={reorderLevel} onChange={e => setReorderLevel(e.target.value)} required />
          </div>
          <button className="outline" disabled={busy || !selectedSkuId}>Save reorder level</button>
        </form>

        <form className="action-form" onSubmit={submitAdjustment}>
          <div className="form-grid">
            <Field label="Adjustment quantity *" type="number" min="0.000001" step="0.000001" value={adjForm.quantity} onChange={e => setAdjForm(f => ({ ...f, quantity: e.target.value }))} required />
            <Field label="Unit cost *" type="number" min="0" step="0.0001" value={adjForm.unitCost} onChange={e => setAdjForm(f => ({ ...f, unitCost: e.target.value }))} required />
            <label className="field">
              <span>Direction</span>
              <select value={String(adjForm.increase)} onChange={e => setAdjForm(f => ({ ...f, increase: e.target.value === 'true' }))}>
                <option value="true">Increase stock (+)</option>
                <option value="false">Decrease stock (-)</option>
              </select>
            </label>
            <Field label="Reason *" value={adjForm.reason} onChange={e => setAdjForm(f => ({ ...f, reason: e.target.value }))} required maxLength={500} />
          </div>
          <button className="primary" disabled={busy || !selectedSkuId}>Post stock adjustment</button>
        </form>
      </section>

      <div className="data-section-title"><h2>Low stock details</h2><span>{lowStock.length} items</span></div>
      <DataTable rows={lowStock} loading={busy} empty="No low stock alerts." />
      <div className="data-section-title"><h2>Expiry alerts (next {expiryDays} days)</h2><span>{expiry.length} batches</span></div>
      <DataTable rows={expiry} loading={busy} empty="No approaching expiry alerts." />
      <div className="data-section-title"><h2>Slow-moving stock ({inactiveDays}+ days)</h2><span>{slowMoving.length} SKUs</span></div>
      <DataTable rows={slowMoving} loading={busy} empty="No slow-moving stock." />
      <div className="data-section-title"><h2>Inventory reconciliation</h2><span>{reconciliation.length} records</span></div>
      <DataTable rows={reconciliation} loading={busy} empty="No reconciliation discrepancies." />
    </>
  );
}
