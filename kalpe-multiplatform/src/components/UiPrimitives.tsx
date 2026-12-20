import React from 'react';
import { X } from 'lucide-react';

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
  tone?: 'default' | 'amber' | 'emerald' | 'crimson';
}> = ({ label, value, helper, tone = 'default' }) => {
  const toneStyle =
    tone === 'amber'
      ? 'text-kalpe-amber'
      : tone === 'emerald'
        ? 'text-kalpe-emerald'
        : tone === 'crimson'
          ? 'text-kalpe-crimson'
          : 'text-kalpe-ink';
  return (
    <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4">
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
    <span className={`inline-flex items-center rounded-full px-2.5 py-0.5 font-mono text-[11px] font-bold ${cls}`}>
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
  onClose: () => void;
  children: React.ReactNode;
}> = ({ open, title, subtitle, onClose, children }) => {
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
      <div className="flex max-h-[90vh] w-full max-w-xl flex-col overflow-hidden rounded-2xl border border-kalpe-border bg-kalpe-surface shadow-2xl">
        <div className="flex items-center justify-between border-b border-kalpe-border px-5 py-4">
          <div>
            <h3 className="text-base font-bold text-kalpe-ink">{title}</h3>
            {subtitle && <p className="text-xs text-kalpe-inkMuted">{subtitle}</p>}
          </div>
          <button
            onClick={onClose}
            className="flex h-9 w-9 items-center justify-center rounded-xl text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt hover:text-kalpe-ink"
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

export const TabPills: React.FC<{
  tabs: Array<{ id: string; label: string; count?: number }>;
  active: string;
  onChange: (id: string) => void;
}> = ({ tabs, active, onChange }) => (
  <div className="mb-4 flex flex-wrap gap-2">
    {tabs.map((tab) => (
      <button
        key={tab.id}
        onClick={() => onChange(tab.id)}
        className={`flex items-center gap-2 rounded-xl px-3.5 py-2 text-xs font-bold transition ${
          active === tab.id
            ? 'bg-kalpe-primary text-kalpe-primaryInk'
            : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:text-kalpe-ink'
        }`}
      >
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
