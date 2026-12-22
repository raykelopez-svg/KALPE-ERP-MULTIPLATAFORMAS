import React from 'react';
import { X, Search } from 'lucide-react';
import type { Company } from '../lib/types';
import {
  getCompanyBrandColor,
  getCompanyInitials,
  resolveCompanyLogoSrc,
} from '../lib/formatters';

export const CompanyLogoBadge: React.FC<{
  company?: Pick<Company, 'id' | 'name' | 'shortName' | 'customLogoBase64'> | null;
  fallbackName?: string;
  size?: number;
  className?: string;
}> = ({ company, fallbackName, size = 40, className = '' }) => {
  const effectiveCompany: Pick<Company, 'id' | 'name' | 'shortName' | 'customLogoBase64'> | null =
    company || (fallbackName ? { id: '', name: fallbackName, shortName: fallbackName, customLogoBase64: '' } : null);
  const logoSrc = resolveCompanyLogoSrc(effectiveCompany);
  const initials = getCompanyInitials(effectiveCompany);
  const bg = getCompanyBrandColor(effectiveCompany);
  const fontSize = Math.max(9, Math.min(20, Math.round(size * (initials.length >= 3 ? 0.33 : 0.4))));

  return (
    <div
      style={{
        width: `${size}px`,
        height: `${size}px`,
        backgroundColor: logoSrc ? '#FFFFFF' : bg,
      }}
      className={`relative flex shrink-0 items-center justify-center overflow-hidden rounded-xl border ${
        logoSrc ? 'border-kalpe-border bg-white p-0.5' : 'border-white/30'
      } shadow-sm ${className}`}
    >
      {logoSrc ? (
        <img
          src={logoSrc}
          alt={`Logo ${effectiveCompany?.shortName || effectiveCompany?.name || 'Empresa'}`}
          className="h-full w-full object-contain"
        />
      ) : (
        <span
          style={{ fontSize: `${fontSize}px` }}
          className="select-none font-extrabold tracking-tight text-white"
        >
          {initials}
        </span>
      )}
    </div>
  );
};

export const SectionHeader: React.FC<{
  title: string;
  subtitle?: string;
  actions?: React.ReactNode;
}> = ({ title, subtitle, actions }) => (
  <div className="mb-5 flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
    <div>
      <h2 className="text-xl font-bold tracking-tight text-kalpe-ink">{title}</h2>
      {subtitle && <p className="mt-0.5 text-xs text-kalpe-inkMuted">{subtitle}</p>}
    </div>
    {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
  </div>
);

export const StatTile: React.FC<{
  label: string;
  value: string;
  helper?: string;
  tone?: 'default' | 'primary' | 'amber' | 'emerald' | 'crimson';
  onClick?: () => void;
}> = ({ label, value, helper, tone = 'default', onClick }) => {
  const toneStyle =
    tone === 'primary'
      ? 'text-kalpe-primary'
      : tone === 'amber'
        ? 'text-kalpe-amber'
        : tone === 'emerald'
          ? 'text-kalpe-emerald'
          : tone === 'crimson'
            ? 'text-kalpe-crimson'
            : 'text-kalpe-ink';
  return (
    <div
      onClick={onClick}
      className={`rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 transition ${
        onClick ? 'cursor-pointer hover:border-kalpe-primary/60 hover:bg-kalpe-surfaceAlt/50' : ''
      }`}
    >
      <div className="text-[11px] font-semibold uppercase tracking-wider text-kalpe-inkMuted">
        {label}
      </div>
      <div className={`mt-1.5 font-mono text-2xl font-bold tabular-nums ${toneStyle}`}>{value}</div>
      {helper && <div className="mt-1 text-[11px] text-kalpe-inkMuted">{helper}</div>}
    </div>
  );
};

export const StatusBadge: React.FC<{
  label: string;
  tone?: 'neutral' | 'primary' | 'amber' | 'emerald' | 'crimson';
}> = ({ label, tone = 'neutral' }) => {
  const cls = {
    neutral: 'bg-kalpe-surfaceAlt text-kalpe-inkMuted',
    primary: 'bg-kalpe-primary-soft text-kalpe-primary',
    amber: 'bg-kalpe-amber-soft text-kalpe-amber',
    emerald: 'bg-kalpe-emerald-soft text-kalpe-emerald',
    crimson: 'bg-kalpe-crimson-soft text-kalpe-crimson',
  }[tone];
  return (
    <span className={`inline-flex items-center rounded-full px-2.5 py-0.5 font-mono text-[10px] font-bold uppercase tracking-wide ${cls}`}>
      {label}
    </span>
  );
};

export const EmptyState: React.FC<{ title: string; subtitle: string; action?: React.ReactNode }> = ({
  title,
  subtitle,
  action,
}) => (
  <div className="rounded-2xl border border-dashed border-kalpe-border bg-kalpe-surface/70 p-10 text-center">
    <div className="text-sm font-bold text-kalpe-ink">{title}</div>
    <p className="mx-auto mt-1 max-w-md text-xs text-kalpe-inkMuted">{subtitle}</p>
    {action && <div className="mt-4 flex justify-center">{action}</div>}
  </div>
);

export const ModalDialog: React.FC<{
  open: boolean;
  title: string;
  subtitle?: string;
  size?: 'sm' | 'md' | 'lg' | 'xl';
  onClose: () => void;
  children: React.ReactNode;
}> = ({ open, title, subtitle, size = 'md', onClose, children }) => {
  if (!open) return null;
  const maxW = {
    sm: 'max-w-md',
    md: 'max-w-xl',
    lg: 'max-w-3xl',
    xl: 'max-w-5xl',
  }[size];
  return (
    <div className="fixed inset-0 z-[1000] flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
      <div className={`flex max-h-[92vh] w-full ${maxW} flex-col overflow-hidden rounded-2xl border border-kalpe-border bg-kalpe-surface shadow-2xl`}>
        <div className="flex items-center justify-between border-b border-kalpe-border px-5 py-3.5">
          <div className="min-w-0 pr-3">
            <h3 className="truncate text-base font-bold text-kalpe-ink">{title}</h3>
            {subtitle && <p className="truncate text-xs text-kalpe-inkMuted">{subtitle}</p>}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt hover:text-kalpe-ink"
            aria-label="Cerrar"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="overflow-y-auto p-5">{children}</div>
      </div>
    </div>
  );
};

export const ConfirmDialog: React.FC<{
  open: boolean;
  title: string;
  message: string;
  confirmLabel?: string;
  danger?: boolean;
  busy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}> = ({ open, title, message, confirmLabel = 'Confirmar', danger = false, busy = false, onConfirm, onCancel }) => (
  <ModalDialog open={open} title={title} size="sm" onClose={onCancel}>
    <p className="text-xs leading-relaxed text-kalpe-inkMuted">{message}</p>
    <div className="mt-5 flex justify-end gap-2">
      <button
        type="button"
        onClick={onCancel}
        className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold hover:bg-kalpe-surfaceAlt"
      >
        Cancelar
      </button>
      <button
        type="button"
        disabled={busy}
        onClick={onConfirm}
        className={`rounded-xl px-4 py-2 text-xs font-bold disabled:opacity-60 ${
          danger ? 'bg-kalpe-crimson text-white' : 'bg-kalpe-primary text-kalpe-primaryInk'
        }`}
      >
        {busy ? 'Procesando...' : confirmLabel}
      </button>
    </div>
  </ModalDialog>
);

export const TabPills: React.FC<{
  tabs: Array<{ id: string; label: string; count?: number; icon?: React.ReactNode }>;
  active: string;
  onChange: (id: string) => void;
}> = ({ tabs, active, onChange }) => (
  <div className="mb-4 flex flex-wrap gap-2">
    {tabs.map((tab) => (
      <button
        key={tab.id}
        type="button"
        onClick={() => onChange(tab.id)}
        className={`flex items-center gap-2 rounded-xl px-3.5 py-2 text-xs font-bold transition ${
          active === tab.id
            ? 'bg-kalpe-primary text-kalpe-primaryInk shadow-sm'
            : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:border-kalpe-primary/50 hover:text-kalpe-ink'
        }`}
      >
        {tab.icon}
        <span>{tab.label}</span>
        {typeof tab.count === 'number' && (
          <span
            className={`rounded-full px-1.5 py-0.5 font-mono text-[10px] ${
              active === tab.id ? 'bg-black/20' : 'bg-kalpe-surfaceAlt'
            }`}
          >
            {tab.count}
          </span>
        )}
      </button>
    ))}
  </div>
);

export const SearchFilterBar: React.FC<{
  search: string;
  onSearchChange: (val: string) => void;
  placeholder?: string;
  children?: React.ReactNode;
  resultCount?: number;
}> = ({ search, onSearchChange, placeholder = 'Buscar...', children, resultCount }) => (
  <div className="mb-4 flex flex-wrap items-center gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-2.5">
    <div className="relative min-w-[200px] flex-1">
      <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-kalpe-inkMuted" />
      <input
        value={search}
        onChange={(e) => onSearchChange(e.target.value)}
        placeholder={placeholder}
        className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt py-2 pl-9 pr-8 text-xs text-kalpe-ink outline-none focus:border-kalpe-primary"
      />
      {search && (
        <button
          type="button"
          onClick={() => onSearchChange('')}
          className="absolute right-2 top-1/2 -translate-y-1/2 rounded-lg p-1 text-kalpe-inkMuted hover:text-kalpe-ink"
          aria-label="Limpiar búsqueda"
        >
          <X className="h-3 w-3" />
        </button>
      )}
    </div>
    {children}
    {typeof resultCount === 'number' && (
      <span className="px-2 font-mono text-[11px] font-semibold text-kalpe-inkMuted">
        {resultCount} reg.
      </span>
    )}
  </div>
);

export const InlineBarChart: React.FC<{
  items: Array<{ label: string; value: number; displayValue?: string; colorClass?: string }>;
}> = ({ items }) => {
  const max = Math.max(1, ...items.map((i) => i.value));
  return (
    <div className="space-y-3">
      {items.map((item) => {
        const pct = Math.max(2, Math.round((item.value / max) * 100));
        return (
          <div key={item.label} className="space-y-1">
            <div className="flex items-center justify-between text-xs">
              <span className="truncate font-semibold text-kalpe-ink">{item.label}</span>
              <span className="font-mono font-bold tabular-nums text-kalpe-inkMuted">
                {item.displayValue ?? item.value}
              </span>
            </div>
            <div className="h-2.5 w-full overflow-hidden rounded-full bg-kalpe-surfaceAlt">
              <div
                className={`h-full rounded-full transition-all duration-300 ${item.colorClass || 'bg-kalpe-primary'}`}
                style={{ width: `${item.value === 0 ? 0 : pct}%` }}
              />
            </div>
          </div>
        );
      })}
    </div>
  );
};

export const Field: React.FC<{ label: string; children: React.ReactNode }> = ({ label, children }) => (
  <label className="block space-y-1">
    <span className="block text-[11px] font-semibold text-kalpe-inkMuted">{label}</span>
    {children}
  </label>
);

export const inputCls =
  'w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-xs text-kalpe-ink outline-none focus:border-kalpe-primary';
