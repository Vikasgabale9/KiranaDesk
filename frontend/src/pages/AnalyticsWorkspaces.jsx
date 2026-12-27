import React, { useCallback, useEffect, useState } from 'react';
import { ArrowDownRight, ArrowUpRight, CircleDollarSign, RefreshCw, ShoppingBag, TrendingUp, Truck, Users } from 'lucide-react';
import { api } from '../api';
import { DailyTrendChart, ExplainBox, HorizontalBarList } from '../components/Charts';
import { DataTable, Field, Metric, PageTitle, money, monthStart, todayText, unwrapArray } from '../components/ui';

export function ReportsWorkspace({ currency }) {
  const [from, setFrom] = useState(monthStart);
  const [to, setTo] = useState(todayText);
  const [pnl, setPnl] = useState({});
  const [daily, setDaily] = useState([]);
  const [topProducts, setTopProducts] = useState([]);
  const [expenses, setExpenses] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setBusy(true);
    setError('');
    const range = `from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`;
    try {
      const [p, d, t, e] = await Promise.all([
        api(`/api/v1/reports/profit-and-loss?${range}`),
        api(`/api/v1/reports/sales-daily?${range}`),
        api(`/api/v1/reports/top-products?${range}&limit=10`),
        api(`/api/v1/reports/expense-breakdown?${range}`),
      ]);
      setPnl(p || {});
      setDaily(unwrapArray(d));
      setTopProducts(unwrapArray(t));
      setExpenses(unwrapArray(e));
    } catch (err) {
      setError(err.message || 'Unable to load financial reports.');
    } finally {
      setBusy(false);
    }
  }, [from, to]);

  useEffect(() => { load(); }, [load]);

  const netSales = Number(pnl.netSales ?? 0);
  const grossProfit = Number(pnl.grossProfit ?? 0);
  const operatingExpenses = Number(pnl.operatingExpenses ?? 0);
  const netResult = Number(pnl.netOperatingResult ?? 0);
  const marginPct = netSales > 0 ? ((grossProfit / netSales) * 100).toFixed(1) : '0.0';

  const productBars = topProducts.map(p => {
    const sales = Number(p.net_sales ?? 0);
    const cogs = Number(p.net_cogs ?? 0);
    const profit = sales - cogs;
    return {
      key: p.sku_id,
      label: `${p.product_name} (${p.sku_code})`,
      value: sales,
      sub: `Qty sold: ${Number(p.sold_quantity ?? 0)} · Cost: ${money(cogs, currency)} · Gross margin: ${money(profit, currency)}`,
    };
  });

  const expenseBars = expenses
    .filter(e => Number(e.total_amount ?? 0) > 0)
    .map(e => ({
      key: e.category_id,
      label: e.category,
      value: Number(e.total_amount ?? 0),
      sub: `${e.expense_count ?? 0} expense record(s)`,
    }));

  return (
    <>
      <PageTitle
        title="Financial reports"
        subtitle="Clear profitability, daily sales vs expenses, top products, and cost breakdown."
        action={<button className="outline" onClick={load} disabled={busy}><RefreshCw size={15} /> Refresh</button>}
      />
      {error && <div className="alert error">{error}</div>}

      <div className="filter-bar">
        <Field label="From date" type="date" value={from} onChange={e => setFrom(e.target.value)} />
        <Field label="To date" type="date" value={to} onChange={e => setTo(e.target.value)} />
        <button className="primary" onClick={load} disabled={busy}>{busy ? 'Updating…' : 'Apply range'}</button>
      </div>

      <ExplainBox title="How to read your Profit & Loss" tone="info">
        <strong>Net Sales</strong> is total sales minus returns. <strong>Gross Profit</strong> is Net Sales minus item cost (COGS), giving a <strong>{marginPct}%</strong> margin. Subtracting <strong>Operating Expenses</strong> leaves your <strong>Net Operating Result</strong> ({netResult >= 0 ? 'Profit' : 'Loss'}).
      </ExplainBox>

      <div className="metrics-grid" style={{ marginBottom: 20 }}>
        <Metric title="Net sales" value={money(netSales, currency)} note="After returns & discounts" icon={ShoppingBag} />
        <Metric title="Gross profit" value={money(grossProfit, currency)} note={`${marginPct}% gross margin`} icon={ArrowUpRight} tone="blue" />
        <Metric title="Operating expenses" value={money(operatingExpenses, currency)} note="Shop overheads" icon={ArrowDownRight} tone="orange" />
        <Metric title="Net result" value={money(netResult, currency)} note={netResult >= 0 ? 'Net profit for period' : 'Net loss for period'} icon={CircleDollarSign} tone="purple" />
      </div>

      <div style={{ marginBottom: 20 }}>
        <DailyTrendChart rows={daily} currency={currency} />
      </div>

      <div className="analytics-grid">
        <HorizontalBarList
          title="Top selling products"
          subtitle="Ranked by net sales revenue"
          items={productBars}
          color="emerald"
          currency={currency}
          emptyText="No product sales in this date range."
        />
        <HorizontalBarList
          title="Expense breakdown"
          subtitle="Where your operating cash is going"
          items={expenseBars}
          color="amber"
          currency={currency}
          emptyText="No expenses recorded in this date range."
        />
      </div>

      <DataTable title="Detailed Daily Breakdown" rows={daily} loading={busy} empty="No daily data." exportFilename="daily-sales-expenses.csv" />
    </>
  );
}

export function BusinessInsightsWorkspace({ currency }) {
  const [from, setFrom] = useState(monthStart);
  const [to, setTo] = useState(todayText);
  const [lookback, setLookback] = useState('30');
  const [coverage, setCoverage] = useState('14');
  const [customers, setCustomers] = useState([]);
  const [suppliers, setSuppliers] = useState([]);
  const [plan, setPlan] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setBusy(true);
    setError('');
    const range = `from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`;
    try {
      const [c, s, p] = await Promise.all([
        api(`/api/v1/business-insights/customers?${range}&limit=20`),
        api(`/api/v1/business-insights/suppliers?${range}&limit=20`),
        api(`/api/v1/business-insights/purchase-plan?salesLookbackDays=${lookback}&targetCoverageDays=${coverage}&limit=100`),
      ]);
      setCustomers(unwrapArray(c));
      setSuppliers(unwrapArray(s));
      setPlan(unwrapArray(p));
    } catch (err) {
      setError(err.message || 'Unable to load business insights.');
    } finally {
      setBusy(false);
    }
  }, [from, to, lookback, coverage]);

  useEffect(() => { load(); }, [load]);

  const totalCustomerNet = customers.reduce((s, c) => s + Number(c.net_sales ?? 0), 0);
  const totalCustomerDue = customers.reduce((s, c) => s + Number(c.outstanding_balance ?? 0), 0);
  const totalSupplierNet = suppliers.reduce((s, sup) => s + Number(sup.net_purchase_value ?? 0), 0);

  const customerBars = customers.slice(0, 8).map(c => ({
    key: c.customer_id,
    label: c.customer_name,
    value: Number(c.net_sales ?? 0),
    sub: `${c.invoice_count ?? 0} bill(s) · Last visit: ${c.last_purchase_date || '—'} · Credit due: ${money(c.outstanding_balance ?? 0, currency)}`,
  }));

  const supplierBars = suppliers.slice(0, 8).map(s => ({
    key: s.supplier_id,
    label: s.supplier_name,
    value: Number(s.net_purchase_value ?? 0),
    sub: `${s.invoice_count ?? 0} bill(s) · Paid: ${money(s.paid_amount ?? 0, currency)} · Acceptance: ${s.acceptance_rate_percent ?? '—'}%`,
  }));

  const planBars = plan.slice(0, 8).map(p => ({
    key: p.sku_id,
    label: `${p.sku_name} (${p.sku_code})`,
    value: Number(p.suggested_order_quantity ?? 0),
    sub: `On hand: ${Number(p.quantity_on_hand ?? 0)} ${p.base_unit_code} · Avg/day: ${Number(p.average_daily_demand ?? 0).toFixed(2)} · Supplier: ${p.suggested_supplier_name || 'Any'}`,
  }));

  return (
    <>
      <PageTitle
        title="Business insights"
        subtitle="Understand your top customers, supplier reliability, and what to reorder next."
        action={<button className="outline" onClick={load} disabled={busy}><RefreshCw size={15} /> Refresh</button>}
      />
      {error && <div className="alert error">{error}</div>}

      <div className="filter-bar">
        <Field label="From date" type="date" value={from} onChange={e => setFrom(e.target.value)} />
        <Field label="To date" type="date" value={to} onChange={e => setTo(e.target.value)} />
        <Field label="Sales lookback (days)" type="number" min="7" max="365" value={lookback} onChange={e => setLookback(e.target.value)} />
        <Field label="Target stock cover (days)" type="number" min="1" max="180" value={coverage} onChange={e => setCoverage(e.target.value)} />
        <button className="primary" onClick={load} disabled={busy}>{busy ? 'Analyzing…' : 'Update insights'}</button>
      </div>

      <ExplainBox title="What these insights tell you">
        <strong>Customers</strong> shows who drives your revenue and how much credit is pending. <strong>Suppliers</strong> compares purchase volume, payments, and delivery acceptance. <strong>Purchase Plan</strong> flags items where current stock won’t cover your next <strong>{coverage} days</strong> of demand (based on the last {lookback} days).
      </ExplainBox>

      <div className="metrics-grid" style={{ marginBottom: 20 }}>
        <Metric title="Active buyers" value={String(customers.length)} note="Customers with bills in range" icon={Users} />
        <Metric title="Customer net sales" value={money(totalCustomerNet, currency)} note={`Credit due: ${money(totalCustomerDue, currency)}`} icon={TrendingUp} tone="blue" />
        <Metric title="Supplier spend" value={money(totalSupplierNet, currency)} note={`${suppliers.length} active supplier(s)`} icon={Truck} tone="orange" />
        <Metric title="Items to reorder" value={String(plan.length)} note={`For ${coverage}-day coverage`} icon={ShoppingBag} tone="purple" />
      </div>

      <div className="analytics-grid">
        <HorizontalBarList
          title="Top customers by net sales"
          subtitle="Includes visit count and pending credit balance"
          items={customerBars}
          color="indigo"
          currency={currency}
          emptyText="No customer-linked sales in this period."
        />
        <HorizontalBarList
          title="Supplier spend & reliability"
          subtitle="Net purchase value, payments, and acceptance rate"
          items={supplierBars}
          color="emerald"
          currency={currency}
          emptyText="No supplier activity in this period."
        />
      </div>

      {plan.length > 0 ? (
        <div style={{ marginBottom: 22 }}>
          <HorizontalBarList
            title="Smart restock recommendations"
            subtitle={`Suggested order quantities (in base units) to cover ${coverage} days`}
            items={planBars}
            color="rose"
            valueFormatter={v => `${Number(v).toFixed(0)} units`}
          />
        </div>
      ) : (
        <ExplainBox title="Stock coverage looks healthy" tone="info">
          No SKUs currently fall below your {coverage}-day demand target or reorder level.
        </ExplainBox>
      )}

      <DataTable title="Customer Insights" rows={customers} loading={busy} empty="No customer insights available." exportFilename="customer-insights.csv" />
      <DataTable title="Supplier Performance" rows={suppliers} loading={busy} empty="No supplier performance data." exportFilename="supplier-performance.csv" />
    </>
  );
}
