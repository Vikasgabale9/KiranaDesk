import React, { useEffect, useMemo, useState } from 'react';
import { ArrowDown, ArrowUp, ArrowUpDown, Boxes, ChevronLeft, ChevronRight, Columns3, Download, Search, X } from 'lucide-react';

const HIDDEN_COLUMNS = new Set([
  'id', 'shopId', 'shop_id', 'createdBy', 'created_by', 'createdByUserId', 'created_by_user_id',
  'updatedBy', 'updated_by', 'requestFingerprint', 'idempotencyKey', 'categoryId', 'category_id',
  'productId', 'product_id', 'skuId', 'sku_id', 'customerId', 'customer_id', 'supplierId', 'supplier_id',
  'accountId', 'account_id', 'sourceId', 'source_id', 'transferGroupId', 'transfer_group_id',
]);

const MONEY_KEY_RE = /(amount|total|price|cost|balance|limit|sales|expenses|cogs|profit|credit|debit|value|paid|due|discount|tax)$/i;
const ISO_TS_RE = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/;

const BADGE_TONE = {
  PAID: 'green', ACTIVE: 'green', IN: 'green', RECEIVED: 'green', ACCEPTED: 'green', COMPLETED: 'green', IN_STOCK: 'green',
  PARTIALLY_PAID: 'amber', PARTIAL: 'amber', PENDING: 'amber', DRAFT: 'amber', ORDERED: 'blue',
  EXPIRING_SOON: 'amber', SLOW_MOVING: 'amber', LOW_STOCK: 'amber',
  UNPAID: 'red', EXPIRED: 'red', OUT: 'red', CANCELLED: 'red', DISABLED: 'red', ARCHIVED: 'red', NEVER_SOLD: 'red', OUT_OF_STOCK: 'red',
  CASH: 'blue', UPI: 'blue', BANK: 'blue', CARD: 'blue', CREDIT: 'amber',
};

function formatCurrency(val) {
  const n = Number(val ?? 0);
  if (!Number.isFinite(n)) return String(val ?? '—');
  return new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 2 }).format(n);
}

function labelize(key) {
  return key
    .replace(/([A-Z])/g, ' $1')
    .replace(/[_-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .replace(/^./, c => c.toUpperCase());
}

export function StatusBadge({ value }) {
  if (value === null || value === undefined || value === '') return <span className="cell-muted">—</span>;
  const str = String(value);
  const tone = BADGE_TONE[str.toUpperCase()] || 'neutral';
  return <span className={`pill ${tone}`}>{str.replace(/_/g, ' ')}</span>;
}

export function EmptyState({ title = 'No records found', subtitle = 'Try adjusting your filters or adding a new record.', action }) {
  return (
    <div className="empty">
      <Boxes size={26} />
      <strong>{title}</strong>
      <span>{subtitle}</span>
      {action}
    </div>
  );
}

export function LoadingSkeleton({ rows = 5 }) {
  return (
    <div className="skeleton-wrap" aria-label="Loading data">
      {Array.from({ length: rows }).map((_, i) => (
        <div className="skeleton-row" key={i} style={{ width: `${96 - (i % 3) * 8}%` }} />
      ))}
    </div>
  );
}

export function ConfirmationDialog({ open, title, message, confirmLabel = 'Confirm', danger = false, busy = false, onConfirm, onCancel }) {
  useEffect(() => {
    if (!open) return;
    const onKey = e => { if (e.key === 'Escape' && !busy) onCancel(); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, busy, onCancel]);

  if (!open) return null;
  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="confirm-title" onClick={() => !busy && onCancel()}>
      <div className="modal-card" onClick={e => e.stopPropagation()}>
        <h3 id="confirm-title">{title}</h3>
        <p>{message}</p>
        <div className="inline-actions" style={{ justifyContent: 'flex-end', marginTop: 6 }}>
          <button type="button" className="outline" disabled={busy} onClick={onCancel}>Cancel</button>
          <button type="button" className={danger ? 'danger-btn' : 'primary'} disabled={busy} onClick={onConfirm}>
            {busy ? 'Please wait…' : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}

export function DetailsDrawer({ open, title, subtitle, onClose, children }) {
  useEffect(() => {
    if (!open) return;
    const onKey = e => { if (e.key === 'Escape') onClose(); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);

  if (!open) return null;
  return (
    <div className="drawer-backdrop" role="dialog" aria-modal="true" onClick={onClose}>
      <aside className="drawer-panel" onClick={e => e.stopPropagation()}>
        <div className="drawer-head">
          <div>
            <h2>{title}</h2>
            {subtitle && <p>{subtitle}</p>}
          </div>
          <button type="button" className="outline small-btn" aria-label="Close details" onClick={onClose}>
            <X size={15} />
          </button>
        </div>
        <div className="drawer-body">{children}</div>
      </aside>
    </div>
  );
}

export function TableSearch({ value, onChange, placeholder = 'Search records…' }) {
  return (
    <label className="searchbox">
      <Search size={14} />
      <input value={value} onChange={e => onChange(e.target.value)} placeholder={placeholder} />
      {value && (
        <button type="button" className="search-clear" aria-label="Clear search" onClick={() => onChange('')}>
          <X size={13} />
        </button>
      )}
    </label>
  );
}

export function TableFilters({ filters = [], values = {}, onChange }) {
  if (!filters.length) return null;
  return (
    <>
      {filters.map(f => (
        <select
          key={f.key}
          className="filter-select"
          aria-label={f.label}
          value={values[f.key] ?? ''}
          onChange={e => onChange(f.key, e.target.value)}
        >
          <option value="">All {f.label}</option>
          {f.options.map(opt => (
            <option key={opt.value ?? opt} value={opt.value ?? opt}>
              {opt.label ?? opt}
            </option>
          ))}
        </select>
      ))}
    </>
  );
}

export function TableActions({ children }) {
  return <div className="inline-actions" onClick={e => e.stopPropagation()}>{children}</div>;
}

export function TableHeader({ title, subtitle, children }) {
  return (
    <div className="table-head">
      <div>
        <h3>{title}</h3>
        {subtitle && <p>{subtitle}</p>}
      </div>
      {children}
    </div>
  );
}

export function TableToolbar({ children }) {
  return <div className="table-toolbar">{children}</div>;
}

export function TablePagination({ page, totalPages, totalItems, pageSize, onPageChange, onPageSizeChange }) {
  if (totalItems === 0) return null;
  const start = (page - 1) * pageSize + 1;
  const end = Math.min(totalItems, page * pageSize);
  return (
    <div className="table-pagination">
      <span>Showing <strong>{start}–{end}</strong> of <strong>{totalItems}</strong></span>
      <div className="inline-actions">
        <select
          className="filter-select"
          aria-label="Rows per page"
          value={pageSize}
          onChange={e => onPageSizeChange(Number(e.target.value))}
        >
          {[10, 25, 50].map(n => <option key={n} value={n}>{n} / page</option>)}
        </select>
        <button type="button" className="outline small-btn" disabled={page <= 1} onClick={() => onPageChange(page - 1)} aria-label="Previous page">
          <ChevronLeft size={14} />
        </button>
        <span>Page {page} of {Math.max(1, totalPages)}</span>
        <button type="button" className="outline small-btn" disabled={page >= totalPages} onClick={() => onPageChange(page + 1)} aria-label="Next page">
          <ChevronRight size={14} />
        </button>
      </div>
    </div>
  );
}

function defaultCell(key, value) {
  if (value === null || value === undefined || value === '') return <span className="cell-muted">—</span>;
  if (typeof value === 'boolean') return <StatusBadge value={value ? 'ACTIVE' : 'DISABLED'} />;
  if (Array.isArray(value)) return <span className="pill blue">{value.length} item{value.length === 1 ? '' : 's'}</span>;
  if (typeof value === 'object') return <span className="cell-muted" title={JSON.stringify(value)}>Details</span>;

  const str = String(value);
  const upper = str.toUpperCase();
  if (BADGE_TONE[upper] && (/(status|direction|type|method|role|alert)/i.test(key) || (upper.length <= 16 && /^[A-Z_]+$/.test(upper)))) {
    return <StatusBadge value={str} />;
  }
  if (typeof value === 'number' || (typeof value === 'string' && /^-?\d+(\.\d+)?$/.test(str) && !/phone|code|number|gstin/i.test(key))) {
    const num = Number(value);
    if (Number.isFinite(num) && MONEY_KEY_RE.test(key) && !/rate|percent|count|qty|quantity/i.test(key)) {
      return <span className="cell-num">{formatCurrency(num)}</span>;
    }
    if (Number.isFinite(num)) {
      return <span className="cell-num">{new Intl.NumberFormat('en-IN', { maximumFractionDigits: 4 }).format(num)}</span>;
    }
  }
  if (ISO_TS_RE.test(str)) {
    const d = new Date(str);
    if (!Number.isNaN(d.getTime())) {
      return <span className="cell-date" title={str}>{d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' })}</span>;
    }
  }
  return <span title={str}>{str}</span>;
}

export function exportRowsToCsv(rows, columns, filename = 'export.csv') {
  const esc = v => `"${String(v ?? '').replace(/"/g, '""')}"`;
  const header = columns.map(c => esc(c.label || labelize(c.key))).join(',');
  const lines = rows.map(row => columns.map(c => esc(row?.[c.key])).join(','));
  const blob = new Blob([[header, ...lines].join('\n')], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

export function DataTable({
  rows = [],
  columns: customColumns,
  loading = false,
  empty = 'No records found',
  search = true,
  filters = [],
  onRowClick,
  selectedId,
  title = 'Records',
  rowActions,
  exportFilename,
  initialPageSize = 10,
}) {
  const [query, setQuery] = useState('');
  const [filterVals, setFilterVals] = useState({});
  const [sortKey, setSortKey] = useState(null);
  const [sortDir, setSortDir] = useState('asc');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(initialPageSize);
  const [hiddenCols, setHiddenCols] = useState(() => new Set());
  const [showColMenu, setShowColMenu] = useState(false);

  const allColumns = useMemo(() => {
    if (customColumns && customColumns.length > 0) return customColumns;
    const allKeys = [...new Set(rows.flatMap(row => Object.keys(row || {})))];
    const clean = allKeys.filter(k => !HIDDEN_COLUMNS.has(k));
    const keys = (clean.length > 0 ? clean : allKeys).slice(0, 8);
    return keys.map(k => ({ key: k, label: labelize(k) }));
  }, [rows, customColumns]);

  const visibleColumns = useMemo(
    () => allColumns.filter(c => !hiddenCols.has(c.key)),
    [allColumns, hiddenCols]
  );

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    let list = rows.filter(row => {
      for (const [fk, fv] of Object.entries(filterVals)) {
        if (fv && String(row?.[fk] ?? '').toLowerCase() !== String(fv).toLowerCase()) return false;
      }
      if (q && !JSON.stringify(row).toLowerCase().includes(q)) return false;
      return true;
    });
    if (sortKey) {
      list = [...list].sort((a, b) => {
        const av = a?.[sortKey];
        const bv = b?.[sortKey];
        if (av == null && bv == null) return 0;
        if (av == null) return 1;
        if (bv == null) return -1;
        const an = Number(av);
        const bn = Number(bv);
        const cmp = (!Number.isNaN(an) && !Number.isNaN(bn) && av !== '' && bv !== '')
          ? an - bn
          : String(av).localeCompare(String(bv), undefined, { numeric: true, sensitivity: 'base' });
        return sortDir === 'asc' ? cmp : -cmp;
      });
    }
    return list;
  }, [rows, query, filterVals, sortKey, sortDir]);

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const safePage = Math.min(page, totalPages);
  const pagedRows = useMemo(
    () => filtered.slice((safePage - 1) * pageSize, safePage * pageSize),
    [filtered, safePage, pageSize]
  );

  const toggleSort = key => {
    if (sortKey === key) setSortDir(d => (d === 'asc' ? 'desc' : 'asc'));
    else { setSortKey(key); setSortDir('asc'); }
  };

  return (
    <section className="table-card">
      <TableHeader
        title={title}
        subtitle={query.trim() || Object.values(filterVals).some(Boolean)
          ? `${filtered.length} matching of ${rows.length} records`
          : `${rows.length} record${rows.length === 1 ? '' : 's'}`}
      >
        <TableToolbar>
          {search && <TableSearch value={query} onChange={v => { setQuery(v); setPage(1); }} />}
          <TableFilters
            filters={filters}
            values={filterVals}
            onChange={(k, v) => { setFilterVals(prev => ({ ...prev, [k]: v })); setPage(1); }}
          />
          {allColumns.length > 3 && (
            <div className="col-toggle-wrap">
              <button type="button" className="outline small-btn" onClick={() => setShowColMenu(s => !s)} title="Toggle columns">
                <Columns3 size={14} /> Columns
              </button>
              {showColMenu && (
                <div className="col-popover">
                  {allColumns.map(c => (
                    <label key={c.key}>
                      <input
                        type="checkbox"
                        checked={!hiddenCols.has(c.key)}
                        onChange={() => setHiddenCols(prev => {
                          const next = new Set(prev);
                          if (next.has(c.key)) next.delete(c.key);
                          else if (visibleColumns.length > 1) next.add(c.key);
                          return next;
                        })}
                      />
                      {c.label}
                    </label>
                  ))}
                </div>
              )}
            </div>
          )}
          {exportFilename && filtered.length > 0 && (
            <button type="button" className="outline small-btn" onClick={() => exportRowsToCsv(filtered, visibleColumns, exportFilename)}>
              <Download size={14} /> CSV
            </button>
          )}
        </TableToolbar>
      </TableHeader>

      {loading ? (
        <LoadingSkeleton rows={6} />
      ) : pagedRows.length === 0 ? (
        <EmptyState title={empty} />
      ) : (
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                {visibleColumns.map(c => {
                  const active = sortKey === c.key;
                  return (
                    <th key={c.key} onClick={() => toggleSort(c.key)} className="th-sortable" title={`Sort by ${c.label}`}>
                      <span className="th-inner">
                        {c.label}
                        {active ? (sortDir === 'asc' ? <ArrowUp size={12} /> : <ArrowDown size={12} />) : <ArrowUpDown size={11} className="sort-idle" />}
                      </span>
                    </th>
                  );
                })}
                {rowActions && <th>Actions</th>}
              </tr>
            </thead>
            <tbody>
              {pagedRows.map((row, i) => {
                const rowId = row.id || row.invoiceId || row.customerId || row.supplierId || row.skuId;
                const clickable = Boolean(onRowClick);
                return (
                  <tr
                    key={rowId || i}
                    onClick={clickable ? () => onRowClick(row) : undefined}
                    className={clickable ? (selectedId && rowId === selectedId ? 'row-clickable row-selected' : 'row-clickable') : undefined}
                  >
                    {visibleColumns.map(c => (
                      <td key={c.key}>{c.render ? c.render(row[c.key], row) : defaultCell(c.key, row[c.key])}</td>
                    ))}
                    {rowActions && <td><TableActions>{rowActions(row)}</TableActions></td>}
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <TablePagination
        page={safePage}
        totalPages={totalPages}
        totalItems={filtered.length}
        pageSize={pageSize}
        onPageChange={setPage}
        onPageSizeChange={n => { setPageSize(n); setPage(1); }}
      />
    </section>
  );
}
