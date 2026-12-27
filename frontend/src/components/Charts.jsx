import React from 'react';
import { Info } from 'lucide-react';
import { formatIndianDate, money } from './ui';

export function ExplainBox({ title, children, tone = 'default' }) {
  const cls = tone === 'info' ? 'explain-box info' : tone === 'warn' ? 'explain-box warn' : 'explain-box';
  return (
    <div className={cls}>
      <Info size={18} style={{ flexShrink: 0, marginTop: 2 }} />
      <div>
        {title && <strong>{title}</strong>}
        <span>{children}</span>
      </div>
    </div>
  );
}

export function DailyTrendChart({ rows = [], currency = 'INR', title = 'Daily Sales vs Expenses', subtitle = 'Day-by-day comparison for the selected period' }) {
  const visible = rows.slice(-14);
  const salesOf = r => Number(r.net_sales ?? r.gross_sales ?? r.grossSales ?? 0);
  const maxVal = Math.max(
    1,
    ...visible.flatMap(r => [salesOf(r), Number(r.expenses ?? 0)])
  );
  const totalSales = rows.reduce((s, r) => s + salesOf(r), 0);
  const totalExp = rows.reduce((s, r) => s + Number(r.expenses ?? 0), 0);
  const peakRow = rows.reduce((best, r) => (salesOf(r) > salesOf(best || {}) ? r : best), null);

  const width = Math.max(520, visible.length * 46);
  const height = 210;
  const padLeft = 52;
  const padBottom = 34;
  const padTop = 14;
  const chartW = width - padLeft - 16;
  const chartH = height - padBottom - padTop;
  const groupW = visible.length > 0 ? chartW / visible.length : chartW;
  const barW = Math.min(14, Math.max(6, (groupW - 10) / 2));

  return (
    <section className="chart-card">
      <div className="chart-card-head">
        <div>
          <h3>{title}</h3>
          <p>{subtitle}</p>
        </div>
        <div className="chart-legend">
          <span><span className="legend-dot" style={{ background: '#10b981' }} />Sales ({money(totalSales, currency)})</span>
          <span><span className="legend-dot" style={{ background: '#f59e0b' }} />Expenses ({money(totalExp, currency)})</span>
        </div>
      </div>

      {visible.length === 0 ? (
        <div className="empty"><strong>No daily activity yet</strong><span>Record sales or expenses to see daily bars.</span></div>
      ) : (
        <div className="svg-chart-wrap">
          <svg viewBox={`0 0 ${width} ${height}`} style={{ width: '100%', minWidth: Math.min(520, width), height: 'auto', display: 'block' }} role="img" aria-label={title}>
            {[0, 0.25, 0.5, 0.75, 1].map((t, idx) => {
              const y = padTop + chartH * (1 - t);
              const val = Math.round(maxVal * t);
              return (
                <g key={idx}>
                  <line x1={padLeft} y1={y} x2={width - 10} y2={y} stroke="#e2e8f0" strokeDasharray="3 3" />
                  <text x={padLeft - 8} y={y + 4} textAnchor="end" fontSize="10" fill="#64748b">
                    {val >= 1000 ? `${(val / 1000).toFixed(1)}k` : val}
                  </text>
                </g>
              );
            })}
            {visible.map((r, i) => {
              const sales = salesOf(r);
              const exp = Number(r.expenses ?? 0);
              const sH = (sales / maxVal) * chartH;
              const eH = (exp / maxVal) * chartH;
              const cx = padLeft + i * groupW + groupW / 2;
              const dayLabel = formatIndianDate(r.day, false);
              const fullDate = formatIndianDate(r.day, true);
              return (
                <g key={r.day || i}>
                  <rect x={cx - barW - 1} y={padTop + chartH - sH} width={barW} height={Math.max(sH, sales > 0 ? 3 : 0)} rx="3" fill="#10b981">
                    <title>{`${fullDate}: Net Sales ${money(sales, currency)}`}</title>
                  </rect>
                  <rect x={cx + 1} y={padTop + chartH - eH} width={barW} height={Math.max(eH, exp > 0 ? 3 : 0)} rx="3" fill="#f59e0b">
                    <title>{`${fullDate}: Expenses ${money(exp, currency)}`}</title>
                  </rect>
                  <text x={cx} y={height - 10} textAnchor="middle" fontSize="10" fill="#475569">{dayLabel}</text>
                </g>
              );
            })}
          </svg>
        </div>
      )}

      {peakRow && salesOf(peakRow) > 0 && (
        <p className="bar-row-sub" style={{ marginTop: 10 }}>
          Peak sales day: <strong>{formatIndianDate(peakRow.day, true)}</strong> with <strong>{money(salesOf(peakRow), currency)}</strong> in net sales.
        </p>
      )}
    </section>
  );
}

export function HorizontalBarList({
  title,
  subtitle,
  items = [],
  color = 'emerald',
  currency = 'INR',
  emptyText = 'No data available for this period.',
  valueFormatter,
}) {
  const maxVal = Math.max(1, ...items.map(it => Number(it.value || 0)));
  const totalVal = items.reduce((s, it) => s + Number(it.value || 0), 0);

  return (
    <section className="chart-card">
      <div className="chart-card-head">
        <div>
          <h3>{title}</h3>
          <p>{subtitle}</p>
        </div>
        {totalVal > 0 && (
          <span className="pill green">
            Total: {valueFormatter ? valueFormatter(totalVal) : money(totalVal, currency)}
          </span>
        )}
      </div>

      {items.length === 0 ? (
        <div className="empty"><strong>{emptyText}</strong><span>Try widening the date range.</span></div>
      ) : (
        <div className="bar-list">
          {items.map((it, idx) => {
            const val = Number(it.value || 0);
            const pct = Math.min(100, (val / maxVal) * 100);
            const share = totalVal > 0 ? ((val / totalVal) * 100).toFixed(1) : '0.0';
            return (
              <div className="bar-row" key={it.key || idx}>
                <div className="bar-row-top">
                  <div className="bar-row-title">
                    <span className="bar-rank">{idx + 1}</span>
                    <span>{it.label}</span>
                  </div>
                  <span className="bar-row-val">
                    {valueFormatter ? valueFormatter(val) : money(val, currency)} ({share}%)
                  </span>
                </div>
                <div className="bar-track">
                  <div className={`bar-fill ${color}`} style={{ width: `${Math.max(val > 0 ? 4 : 0, pct)}%` }} />
                </div>
                {it.sub && <div className="bar-row-sub">{it.sub}</div>}
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
}
