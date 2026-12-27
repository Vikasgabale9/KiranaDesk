import React, { useCallback, useEffect, useState } from 'react';
import {
  Activity, AlertTriangle, ArrowDownRight, ArrowUpRight, BarChart3, Boxes,
  ChevronDown, ChevronLeft, ChevronRight, CircleDollarSign, ClipboardList,
  CreditCard, Eye, EyeOff, LayoutDashboard, LogOut, Menu, Package,
  RefreshCw, Settings2, ShoppingBag, Store, UserRound, Users, Wallet, X
} from 'lucide-react';
import { api, apiBase, authExpiredEvent, clearToken, getRefreshToken, getToken, logoutSession, saveToken } from './api';
import { DailyTrendChart, HorizontalBarList } from './components/Charts';
import { Field, Metric, PageTitle, dateRange, isPasswordPolicyValid, money, today, unwrapArray } from './components/ui';
import { BusinessInsightsWorkspace, ReportsWorkspace } from './pages/AnalyticsWorkspaces';
import { CustomersWorkspace } from './pages/CustomersWorkspace';
import { CashbookWorkspace, ExpensesWorkspace } from './pages/FinanceWorkspaces';
import { ProcurementWorkspace } from './pages/ProcurementWorkspace';
import { ProductWorkspace } from './pages/ProductsWorkspace';
import { SalesWorkspace } from './pages/SalesWorkspace';
import { AccountSettings, InventoryAlertsWorkspace, ShopManagementWorkspace } from './pages/ShopAndAccountWorkspaces';

const nav = [
  { group: 'Overview', items: [{ id: 'dashboard', label: 'Dashboard', icon: LayoutDashboard }] },
  {
    group: 'Shop operations',
    items: [
      { id: 'products', label: 'Products & stock', icon: Package },
      { id: 'sales', label: 'Sales & invoices', icon: ShoppingBag },
      { id: 'customers', label: 'Customers & credit', icon: Users },
      { id: 'suppliers', label: 'Suppliers & purchases', icon: Store },
      { id: 'expenses', label: 'Expenses', icon: Wallet },
      { id: 'cashbook', label: 'Cashbook', icon: CreditCard },
    ],
  },
  {
    group: 'Insights',
    items: [
      { id: 'inventory', label: 'Inventory alerts', icon: AlertTriangle },
      { id: 'reports', label: 'Financial reports', icon: BarChart3 },
      { id: 'business', label: 'Business insights', icon: Activity },
    ],
  },
  {
    group: 'Administration',
    items: [
      { id: 'shop', label: 'Shop & team', icon: Settings2 },
      { id: 'account', label: 'Account settings', icon: UserRound },
    ],
  },
];

function Auth({ onAuthenticated }) {
  const [mode, setMode] = useState('login');
  const [passwordVisible, setPasswordVisible] = useState(false);
  const [form, setForm] = useState({ identifier: '', password: '', fullName: '', email: '', phone: '', shopName: '', shopPhone: '', shopAddress: '', token: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const update = e => setForm(f => ({ ...f, [e.target.name]: e.target.value }));

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    if ((mode === 'register' || mode === 'invite') && !isPasswordPolicyValid(form.password)) {
      setError('Password must be at least 12 characters, include an uppercase letter, a number and a special character, and not exceed 72 UTF-8 bytes.');
      setBusy(false);
      return;
    }
    try {
      const endpoint = mode === 'login' ? 'login' : mode === 'invite' ? 'accept-invitation' : 'register';
      const body = mode === 'login'
        ? { identifier: form.identifier, password: form.password }
        : mode === 'invite'
          ? { token: form.token, fullName: form.fullName, password: form.password }
          : {
              fullName: form.fullName,
              email: form.email || null,
              phone: form.phone || null,
              password: form.password,
              shopName: form.shopName,
              shopPhone: form.shopPhone || null,
              shopAddress: form.shopAddress || null,
            };
      const result = await api(`/api/v1/auth/${endpoint}`, { method: 'POST', body });
      saveToken(result.accessToken, result.refreshToken);
      onAuthenticated(result);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="auth-shell">
      <div className="auth-brand"><div className="brand-mark"><Store size={22} /></div><span>Kirana Desk</span></div>
      <section className="auth-card">
        <div className="eyebrow">SHOP MANAGEMENT</div>
        <h1>{mode === 'login' ? 'Welcome back' : mode === 'invite' ? 'Accept team invitation' : 'Set up your shop'}</h1>
        <p>{mode === 'login' ? 'Sign in to manage your daily shop operations.' : mode === 'invite' ? 'Enter your invitation token and create your password.' : 'Create your owner account and first shop.'}</p>
        <form onSubmit={submit} className="auth-form">
          {mode === 'invite' && (
            <>
              <Field label="Invitation token *" name="token" value={form.token} onChange={update} required maxLength={100} />
              <Field label="Your full name *" name="fullName" value={form.fullName} onChange={update} required maxLength={120} />
            </>
          )}
          {mode === 'register' && (
            <>
              <Field label="Your name *" name="fullName" value={form.fullName} onChange={update} required />
              <Field label="Shop name *" name="shopName" value={form.shopName} onChange={update} required />
              <Field label="Email (or use phone)" name="email" type="email" value={form.email} onChange={update} />
              <Field label="Phone in international format" name="phone" value={form.phone} onChange={update} />
              <Field label="Shop phone (optional)" name="shopPhone" value={form.shopPhone} onChange={update} />
              <Field label="Shop address (optional)" name="shopAddress" value={form.shopAddress} onChange={update} />
            </>
          )}
          {mode === 'login' && <Field label="Email or phone *" name="identifier" value={form.identifier} onChange={update} required />}
          <label className="field">
            <span>Password *</span>
            <div className="password-wrap">
              <input
                name="password"
                type={passwordVisible ? 'text' : 'password'}
                value={form.password}
                onChange={update}
                autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                required
                minLength={mode === 'login' ? 1 : 12}
              />
              <button
                type="button"
                className="password-toggle"
                aria-label={passwordVisible ? 'Hide password' : 'Show password'}
                onClick={() => setPasswordVisible(v => !v)}
              >
                {passwordVisible ? <EyeOff size={17} /> : <Eye size={17} />}
              </button>
            </div>
          </label>
          {error && <div className="alert error">{error}</div>}
          <button className="primary full" disabled={busy}>
            {busy ? 'Please wait…' : mode === 'login' ? 'Sign in' : mode === 'invite' ? 'Join shop' : 'Create shop account'}
          </button>
        </form>
        <div className="auth-switch">
          {mode === 'login' ? 'New to Kirana Desk?' : 'Already have an account?'}{' '}
          <button type="button" onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setPasswordVisible(false); setError(''); }}>
            {mode === 'login' ? 'Create account' : 'Sign in'}
          </button>
          {' · '}
          <button type="button" onClick={() => { setMode(mode === 'invite' ? 'login' : 'invite'); setPasswordVisible(false); setError(''); }}>
            {mode === 'invite' ? 'Back to sign in' : 'Have an invite token?'}
          </button>
        </div>
        <small className="api-hint">{apiBase ? `Service address: ${apiBase}` : 'Connected through this site'}</small>
      </section>
      <p className="auth-foot">Your shop data is separated by your active shop and account permissions.</p>
    </main>
  );
}

function Dashboard({ shopId, role, currency, setPage }) {
  const [data, setData] = useState({});
  const [loading, setLoading] = useState(true);
  const [errors, setErrors] = useState({});
  const canViewReports = role === 'OWNER' || role === 'MANAGER';

  const load = useCallback(async () => {
    if (!canViewReports) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setErrors({});
    const tasks = [
      ['dash', `/api/v1/reports/dashboard?${dateRange()}`],
      ['daily', `/api/v1/reports/sales-daily?${dateRange()}`],
      ['top', `/api/v1/reports/top-products?${dateRange()}&limit=5`],
      ['alerts', '/api/v1/inventory/insights/summary?expiryDays=30&inactiveDays=60'],
    ];
    const settled = await Promise.all(tasks.map(async ([key, path]) => {
      try { return [key, { value: await api(path) }]; }
      catch (error) { return [key, { error: error.message }]; }
    }));
    const next = Object.fromEntries(settled);
    setData(Object.fromEntries(Object.entries(next).filter(([, v]) => v.value !== undefined).map(([k, v]) => [k, v.value])));
    setErrors(Object.fromEntries(Object.entries(next).filter(([, v]) => v.error).map(([k, v]) => [k, v.error])));
    setLoading(false);
  }, [canViewReports, shopId]);

  useEffect(() => { load(); }, [load]);

  const values = data?.dash?.profitAndLoss || {};
  const alert = data?.alerts || {};
  const dailyRows = unwrapArray(data?.daily);
  const topRows = unwrapArray(data?.top).map(p => ({
    key: p.sku_id,
    label: `${p.product_name} (${p.sku_code})`,
    value: Number(p.net_sales ?? 0),
    sub: `Sold: ${Number(p.sold_quantity ?? 0)} · Cost: ${money(p.net_cogs ?? 0, currency)}`,
  }));
  const pick = (obj, keys) => {
    for (const key of keys) if (obj?.[key] !== undefined) return obj[key];
    return 0;
  };

  if (!canViewReports) {
    return (
      <>
        <PageTitle title="Shop Operations" subtitle="Quick access to your daily billing, catalog, and customer tools." />
        <section className="quick-panel">
          <div><h3>Quick navigation</h3><p>Open the operational area you need.</p></div>
          <div className="quick-links">
            <button type="button" onClick={() => setPage('sales')}>New Sale / Invoices <ShoppingBag size={15} /></button>
            <button type="button" onClick={() => setPage('products')}>Products & Stock <Package size={15} /></button>
            <button type="button" onClick={() => setPage('customers')}>Customers <Users size={15} /></button>
          </div>
        </section>
      </>
    );
  }

  return (
    <>
      <PageTitle
        title="Good business starts with clear numbers"
        subtitle="Your shop's activity, cash flow, and attention points for this month."
        action={<button type="button" className="outline" onClick={load} disabled={loading}><RefreshCw size={15} /> Refresh</button>}
      />
      {Object.keys(errors).length > 0 && (
        <div className="alert error">
          <span>Some dashboard data could not be loaded. {Object.entries(errors).map(([key, msg]) => `${key}: ${msg}`).join(' · ')}</span>
          <button type="button" onClick={load}>Retry</button>
        </div>
      )}

      <div className="section-label">THIS MONTH</div>
      <div className="metrics-grid">
        <Metric title="Net sales" value={money(pick(values, ['netSales', 'net_sales', 'salesNet']), currency)} note="After recorded returns" icon={ShoppingBag} />
        <Metric title="Gross profit" value={money(pick(values, ['grossProfit', 'gross_profit']), currency)} note="Sales less cost of goods" icon={ArrowUpRight} tone="blue" />
        <Metric title="Expenses" value={money(pick(values, ['operatingExpenses', 'expenses', 'totalExpenses', 'total_expenses']), currency)} note="Recorded operating expenses" icon={ArrowDownRight} tone="orange" />
        <Metric title="Net result" value={money(pick(values, ['netOperatingResult', 'netProfit', 'net_profit', 'netResult']), currency)} note="Based on available report data" icon={CircleDollarSign} tone="purple" />
      </div>

      <div className="summary-strip" style={{ marginTop: 16 }}>
        <span>Cash In: <strong>{money(data?.dash?.cashIn ?? 0, currency)}</strong></span>
        <span>Cash Out: <strong>{money(data?.dash?.cashOut ?? 0, currency)}</strong></span>
        <span>Net Cash Flow: <strong>{money(data?.dash?.netCashMovement ?? 0, currency)}</strong></span>
        <span>Stock Valuation: <strong>{money(data?.dash?.inventoryValue ?? 0, currency)}</strong></span>
      </div>

      <div className="analytics-grid" style={{ marginTop: 18 }}>
        <DailyTrendChart rows={dailyRows} currency={currency} title="Sales vs Expenses (this month)" subtitle="Hover bars to inspect daily totals" />
        <HorizontalBarList title="Top 5 products" subtitle="Best-performing items this month" items={topRows} color="emerald" currency={currency} emptyText="No product sales this month." />
      </div>

      <div className="section-label">NEEDS ATTENTION</div>
      <div className="metrics-grid">
        <button type="button" className="alert-tile" onClick={() => setPage('inventory')}><AlertTriangle size={20} /><strong>{loading ? '—' : pick(alert, ['lowStockCount', 'lowStock', 'low_stock_count'])}</strong><span>Low stock</span></button>
        <button type="button" className="alert-tile" onClick={() => setPage('inventory')}><ClipboardList size={20} /><strong>{loading ? '—' : pick(alert, ['expiryAlertCount', 'expiringBatchCount', 'expiringSoon', 'expiring_batch_count'])}</strong><span>Expiring batches</span></button>
        <button type="button" className="alert-tile" onClick={() => setPage('inventory')}><Boxes size={20} /><strong>{loading ? '—' : pick(alert, ['expiredBatchCount', 'expired', 'expired_batch_count'])}</strong><span>Expired batches</span></button>
        <button type="button" className="alert-tile" onClick={() => setPage('inventory')}><Activity size={20} /><strong>{loading ? '—' : pick(alert, ['slowMovingSkuCount', 'slowMoving', 'slow_moving_sku_count'])}</strong><span>Slow-moving SKUs</span></button>
      </div>

      <section className="quick-panel">
        <div><h3>Quick navigation</h3><p>Open the operational area you need.</p></div>
        <div className="quick-links">
          <button type="button" onClick={() => setPage('sales')}>View sales <ShoppingBag size={15} /></button>
          <button type="button" onClick={() => setPage('products')}>Manage stock <Package size={15} /></button>
          <button type="button" onClick={() => setPage('cashbook')}>Open cashbook <Wallet size={15} /></button>
          <button type="button" onClick={() => setPage('reports')}>View reports <BarChart3 size={15} /></button>
        </div>
      </section>
    </>
  );
}

const ROUTE_BY_PAGE = {
  dashboard: '/dashboard', products: '/products', sales: '/sales', customers: '/customers',
  suppliers: '/suppliers', expenses: '/expenses', cashbook: '/cashbook', inventory: '/inventory',
  reports: '/reports', business: '/insights', shop: '/shop', account: '/account',
};
const PAGE_BY_ROUTE = Object.fromEntries(Object.entries(ROUTE_BY_PAGE).map(([page, path]) => [path, page]));

function readPageFromLocation() {
  const path = window.location.pathname.replace(/\/+$/, '') || '/';
  if (path === '/' || path === '/admin') return 'dashboard';
  return PAGE_BY_ROUTE[path] || 'dashboard';
}

function usePageRoute() {
  const [page, setPageState] = useState(readPageFromLocation);
  useEffect(() => {
    const sync = () => setPageState(readPageFromLocation());
    window.addEventListener('popstate', sync);
    return () => window.removeEventListener('popstate', sync);
  }, []);
  const navigate = useCallback(nextPage => {
    const path = ROUTE_BY_PAGE[nextPage] || ROUTE_BY_PAGE.dashboard;
    if (window.location.pathname !== path) window.history.pushState({ page: nextPage }, '', path);
    setPageState(nextPage);
  }, []);
  return [page, navigate];
}

export default function App() {
  const [auth, setAuth] = useState(null);
  const [page, setPage] = usePageRoute();
  const [checking, setChecking] = useState(Boolean(getToken() || getRefreshToken()));
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [profileMenuOpen, setProfileMenuOpen] = useState(false);

  useEffect(() => {
    const onExpired = () => { clearToken(); setAuth(null); setPage('dashboard'); };
    window.addEventListener(authExpiredEvent, onExpired);
    return () => window.removeEventListener(authExpiredEvent, onExpired);
  }, [setPage]);

  useEffect(() => {
    if (!getToken() && !getRefreshToken()) {
      setChecking(false);
      return;
    }
    Promise.all([
      api('/api/v1/shops'),
      api('/api/v1/me/profile').catch(() => null),
    ])
      .then(([shops, user]) => setAuth(current => current || ({ shops, activeShop: shops?.[0], user })))
      .catch(() => { clearToken(); setAuth(null); })
      .finally(() => setChecking(false));
  }, []);

  async function acceptAuthentication(result) {
    setAuth(result);
    setPage('dashboard');
  }

  async function switchShop(shopId) {
    try {
      const result = await api('/api/v1/auth/switch-shop', { method: 'POST', body: { shopId } });
      saveToken(result.accessToken, result.refreshToken);
      setAuth(result);
      setPage('dashboard');
    } catch (e) {
      window.alert(e.message);
    }
  }

  function signOut() {
    logoutSession();
    setAuth(null);
    setProfileMenuOpen(false);
    setPage('dashboard');
  }

  async function refreshShops() {
    try {
      const shops = await api('/api/v1/shops');
      setAuth(current => current ? ({ ...current, shops, activeShop: shops?.find(s => s.id === current.activeShop?.id) || shops?.[0] }) : current);
    } catch {}
  }

  const navigateTo = id => {
    setPage(id);
    setMobileOpen(false);
    setProfileMenuOpen(false);
  };

  if (checking) return <div className="center-state"><span className="spinner" /> Checking session…</div>;
  if (!auth) return <Auth onAuthenticated={acceptAuthentication} />;

  const role = auth.activeShop?.role || auth.shops?.[0]?.role || 'USER';
  const currency = auth.activeShop?.currency || 'INR';
  const currentTitle = page === 'account'
    ? 'Account settings'
    : [...nav.flatMap(g => g.items)].find(i => i.id === page)?.label || 'Dashboard';

  const shellClass = [
    'app-shell',
    collapsed ? 'sidebar-collapsed' : '',
    mobileOpen ? 'mobile-nav-open' : '',
  ].filter(Boolean).join(' ');

  return (
    <div className={shellClass}>
      <div className="mobile-drawer-backdrop" onClick={() => setMobileOpen(false)} />

      <aside className="sidebar" aria-label="Primary navigation">
        <div className="sidebar-top">
          <div className="brand">
            <div className="brand-mark"><Store size={20} /></div>
            <div className="brand-text">
              <strong>Kirana Desk</strong>
              <small>SHOP OPERATIONS</small>
            </div>
          </div>
          <button
            type="button"
            className="collapse-btn"
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            onClick={() => setCollapsed(c => !c)}
          >
            {collapsed ? <ChevronRight size={15} /> : <ChevronLeft size={15} />}
          </button>
        </div>

        <div className="shop-switch">
          <span>ACTIVE SHOP</span>
          <select value={auth.activeShop?.id || ''} onChange={e => switchShop(e.target.value)} aria-label="Active shop">
            {(auth.shops || [auth.activeShop].filter(Boolean)).map(s => <option value={s.id} key={s.id}>{s.name}</option>)}
          </select>
          <small>{role.toLowerCase()}</small>
        </div>

        <nav>
          {nav.map(group => (
            <div className="nav-group" key={group.group}>
              <span className="nav-caption">{group.group}</span>
              {group.items.map(item => {
                const Icon = item.icon;
                return (
                  <button
                    type="button"
                    className={`nav-item ${page === item.id ? 'active' : ''}`}
                    key={item.id}
                    title={collapsed ? item.label : undefined}
                    onClick={() => navigateTo(item.id)}
                  >
                    <Icon size={17} />
                    <span className="nav-label">{item.label}</span>
                  </button>
                );
              })}
            </div>
          ))}
        </nav>

        <div className="sidebar-bottom">
          <div className="user-chip">
            <div className="avatar">{(auth.user?.fullName || 'U').slice(0, 1).toUpperCase()}</div>
            <div className="user-meta">
              <strong>{auth.user?.fullName || 'Shop user'}</strong>
              <small>{role.toLowerCase()}</small>
            </div>
            <button type="button" className="icon-btn-dark" title="Account settings" onClick={() => navigateTo('account')}><UserRound size={16} /></button>
            <button type="button" className="icon-btn-dark" title="Sign out" onClick={signOut}><LogOut size={16} /></button>
          </div>
        </div>
      </aside>

      <main className="main-area">
        <header className="topbar">
          <div className="topbar-left">
            <button type="button" className="mobile-menu-btn" aria-label="Open menu" onClick={() => setMobileOpen(o => !o)}>
              {mobileOpen ? <X size={18} /> : <Menu size={18} />}
            </button>
            <div className="breadcrumb-wrap">
              <span className="breadcrumb">Workspace /</span>
              <strong>{currentTitle}</strong>
            </div>
          </div>
          <div className="topbar-right">
            <span className="conn-pill"><span className="status-dot" /> Connected</span>
            <span className="top-date">{today.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' })}</span>
            <div className="profile-menu-wrap">
              <button type="button" className="profile-trigger" onClick={() => setProfileMenuOpen(o => !o)}>
                <span className="avatar" style={{ width: 24, height: 24, flexBasis: 24, fontSize: 11 }}>
                  {(auth.user?.fullName || 'U').slice(0, 1).toUpperCase()}
                </span>
                <span>{auth.user?.fullName || 'Account'}</span>
                <ChevronDown size={13} />
              </button>
              {profileMenuOpen && (
                <div className="profile-dropdown">
                  <button type="button" onClick={() => navigateTo('account')}><UserRound size={14} /> Account settings</button>
                  <button type="button" onClick={() => navigateTo('shop')}><Settings2 size={14} /> Shop & team</button>
                  <button type="button" className="danger" onClick={signOut}><LogOut size={14} /> Sign out</button>
                </div>
              )}
            </div>
          </div>
        </header>

        <div className="content">
          {page === 'dashboard' ? (
            <Dashboard shopId={auth.activeShop?.id} role={role} currency={currency} setPage={navigateTo} />
          ) : page === 'account' ? (
            <AccountSettings onProfileUpdated={u => setAuth(a => a ? ({ ...a, user: u }) : a)} />
          ) : page === 'shop' ? (
            <ShopManagementWorkspace activeShop={auth.activeShop} onShopsChanged={refreshShops} />
          ) : page === 'products' ? (
            <ProductWorkspace currency={currency} />
          ) : page === 'sales' ? (
            <SalesWorkspace currency={currency} />
          ) : page === 'customers' ? (
            <CustomersWorkspace currency={currency} />
          ) : page === 'suppliers' ? (
            <ProcurementWorkspace currency={currency} />
          ) : page === 'expenses' ? (
            <ExpensesWorkspace currency={currency} />
          ) : page === 'cashbook' ? (
            <CashbookWorkspace currency={currency} />
          ) : page === 'inventory' ? (
            <InventoryAlertsWorkspace />
          ) : page === 'reports' ? (
            <ReportsWorkspace currency={currency} />
          ) : page === 'business' ? (
            <BusinessInsightsWorkspace currency={currency} />
          ) : (
            <Dashboard shopId={auth.activeShop?.id} role={role} currency={currency} setPage={navigateTo} />
          )}
          <footer>Operational workspace · Financial and inventory data follows your account permissions.</footer>
        </div>
      </main>
    </div>
  );
}
