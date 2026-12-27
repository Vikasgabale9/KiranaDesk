import React from 'react';
export {
  ConfirmationDialog,
  DataTable,
  DetailsDrawer,
  EmptyState,
  LoadingSkeleton,
  StatusBadge,
  TableActions,
  TableFilters,
  TableHeader,
  TablePagination,
  TableSearch,
  TableToolbar,
  exportRowsToCsv,
} from './DataTable';

export const today = new Date();
export function iso(d) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(d);
}
export const todayText = iso(today);
export const monthStart = `${todayText.slice(0, 8)}01`;

export function formatIndianDate(value, withYear = false) {
  if (!value) return '—';
  const raw = String(value).trim();
  const dateObj = /^\d{4}-\d{2}-\d{2}$/.test(raw)
    ? new Date(`${raw}T12:00:00+05:30`)
    : new Date(raw);
  if (Number.isNaN(dateObj.getTime())) return raw;
  return new Intl.DateTimeFormat('en-IN', {
    day: '2-digit',
    month: 'short',
    ...(withYear ? { year: 'numeric' } : {}),
    timeZone: 'Asia/Kolkata',
  }).format(dateObj);
}

export function money(value, currency = 'INR') {
  const n = Number(value ?? 0);
  if (!Number.isFinite(n)) return String(value ?? '—');
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency,
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(n);
}

export function dateRange() {
  return `from=${monthStart}&to=${todayText}`;
}

export function unwrapArray(data) {
  if (Array.isArray(data)) return data;
  if (Array.isArray(data?.content)) return data.content;
  return [];
}

export function prettyKey(key) {
  return key
    .replace(/([A-Z])/g, ' $1')
    .replace(/[_-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .replace(/^./, c => c.toUpperCase());
}

export function isPasswordPolicyValid(value) {
  return value.length >= 12
    && new TextEncoder().encode(value).length <= 72
    && /[A-Z]/.test(value)
    && /[0-9]/.test(value)
    && /[^A-Za-z0-9]/.test(value);
}

export function PageTitle({ title, subtitle, action }) {
  return (
    <div className="page-title">
      <div><h1>{title}</h1><p>{subtitle}</p></div>
      {action}
    </div>
  );
}

export function Field({ label, ...props }) {
  return <label className="field"><span>{label}</span><input {...props} /></label>;
}

export function Metric({ title, value, note, icon: Icon, tone = 'green' }) {
  return (
    <div className="metric">
      <div className={`metric-icon ${tone}`}><Icon size={19} /></div>
      <div><span>{title}</span><strong>{value}</strong><small>{note}</small></div>
    </div>
  );
}

export function newIdempotencyKey(prefix = 'req') {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) return `${prefix}-${crypto.randomUUID()}`;
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}
