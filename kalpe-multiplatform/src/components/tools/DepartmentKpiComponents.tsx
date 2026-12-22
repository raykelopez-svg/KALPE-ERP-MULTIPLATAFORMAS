import React, { useMemo, useState } from 'react';
import {
  Award,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  Printer,
  TrendingDown,
  TrendingUp,
  Users,
} from 'lucide-react';
import type { ErpModuleId, ErpSnapshot } from '../../lib/types';
import {
  computeCompanyDepartmentKpis,
  formatKpiMonthLabel,
  printDepartmentKpisReportPdf,
  shiftKpiYearMonth,
  type DepartmentKpiItem,
  type KpiTone,
} from '../../lib/departmentKpis';
import { todayIso } from '../../lib/formatters';
import { StatusBadge } from '../UiPrimitives';

function barColorClass(tone: KpiTone): string {
  switch (tone) {
    case 'emerald':
      return 'bg-kalpe-emerald';
    case 'amber':
      return 'bg-kalpe-amber';
    case 'crimson':
      return 'bg-kalpe-crimson';
    default:
      return 'bg-kalpe-primary';
  }
}

function pctTextClass(tone: KpiTone): string {
  switch (tone) {
    case 'emerald':
      return 'text-kalpe-emerald';
    case 'amber':
      return 'text-kalpe-amber';
    case 'crimson':
      return 'text-kalpe-crimson';
    default:
      return 'text-kalpe-primary';
  }
}

export const ExecutiveDepartmentKpiBoard: React.FC<{
  snapshot: ErpSnapshot;
  onNavigate?: (id: ErpModuleId) => void;
}> = ({ snapshot, onNavigate }) => {
  const [yearMonth, setYearMonth] = useState(() => todayIso().slice(0, 7));
  const [showLeaders, setShowLeaders] = useState(true);

  const report = useMemo(
    () => computeCompanyDepartmentKpis(snapshot, yearMonth),
    [snapshot, yearMonth]
  );

  const purchaseSummary = report.purchasePriceSummary;

  return (
    <div className="space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-5 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-kalpe-primary text-kalpe-primaryInk">
            <Award className="h-5 w-5" />
          </div>
          <div>
            <h3 className="text-base font-extrabold text-kalpe-ink">
              Indicadores de Gestión y Eficiencia por Departamento
            </h3>
            <p className="text-xs text-kalpe-inkMuted">
              Cálculo en vivo sobre datos reales de {snapshot.activeCompany?.shortName || 'la empresa'} · Comparativa vs {formatKpiMonthLabel(report.prevYearMonth)}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="flex items-center rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-1 py-1 text-xs">
            <button
              type="button"
              onClick={() => setYearMonth((m) => shiftKpiYearMonth(m, -1))}
              className="rounded-lg p-1 hover:bg-kalpe-surface"
              title="Mes anterior"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>
            <span className="min-w-[118px] text-center font-bold">
              {formatKpiMonthLabel(yearMonth)}
            </span>
            <button
              type="button"
              onClick={() => setYearMonth((m) => shiftKpiYearMonth(m, 1))}
              className="rounded-lg p-1 hover:bg-kalpe-surface"
              title="Mes siguiente"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>

          <div className="flex items-center gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-1.5">
            <span className="text-[11px] font-semibold text-kalpe-inkMuted">Eficiencia Global</span>
            <span className={`font-mono text-base font-extrabold ${pctTextClass(report.globalTone)}`}>
              {report.globalEfficiencyPct}%
            </span>
          </div>

          <button
            type="button"
            onClick={() => printDepartmentKpisReportPdf(report, snapshot.activeCompany)}
            className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold hover:border-kalpe-primary"
          >
            <Printer className="h-3.5 w-3.5" /> Informe KPI PDF
          </button>
        </div>
      </div>

      {/* Compras MoM Price Variance Callout */}
      <div
        className={`flex flex-wrap items-center justify-between gap-2 rounded-xl border px-4 py-2.5 text-xs ${
          purchaseSummary.tone === 'emerald'
            ? 'border-kalpe-emerald/30 bg-kalpe-emerald/10'
            : purchaseSummary.tone === 'crimson'
              ? 'border-kalpe-crimson/30 bg-kalpe-crimson/10'
              : purchaseSummary.tone === 'amber'
                ? 'border-kalpe-amber/30 bg-kalpe-amber/10'
                : 'border-kalpe-border bg-kalpe-surfaceAlt/60'
        }`}
      >
        <div className="flex items-center gap-2">
          {purchaseSummary.variancePct !== null && purchaseSummary.variancePct <= 0 ? (
            <TrendingDown className="h-4 w-4 text-kalpe-emerald" />
          ) : (
            <TrendingUp className="h-4 w-4 text-kalpe-amber" />
          )}
          <span className="font-bold">Variación de Precios en Compras:</span>
          <span>{purchaseSummary.verdictLabel}</span>
        </div>
        <StatusBadge
          label={`${purchaseSummary.comparedSkus} SKUs auditados`}
          tone={purchaseSummary.tone}
        />
      </div>

      {/* 9 Department Efficiency Cards */}
      <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">
        {report.departments.map((dept) => (
          <div
            key={dept.id}
            onClick={() => onNavigate?.(dept.moduleId)}
            className="cursor-pointer rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3.5 transition hover:border-kalpe-primary hover:bg-kalpe-surface"
          >
            <div className="flex items-start justify-between gap-2">
              <div className="min-w-0">
                <div className="truncate text-xs font-extrabold text-kalpe-ink">{dept.title}</div>
                <div className="mt-0.5 text-[11px] text-kalpe-inkMuted">{dept.headline}</div>
              </div>
              <div className="shrink-0 text-right">
                <div className={`font-mono text-lg font-extrabold leading-none ${pctTextClass(dept.tone)}`}>
                  {dept.efficiencyPct}%
                </div>
                {dept.trendLabel && (
                  <div className="mt-1">
                    <StatusBadge label={dept.trendLabel} tone={dept.trendTone || dept.tone} />
                  </div>
                )}
              </div>
            </div>

            <div className="mt-2.5 h-2 w-full overflow-hidden rounded-full bg-kalpe-border/60">
              <div
                className={`h-full rounded-full transition-all ${barColorClass(dept.tone)}`}
                style={{ width: `${dept.efficiencyPct}%` }}
              />
            </div>

            <div className="mt-2.5 space-y-1 border-t border-kalpe-border/60 pt-2 text-[11px]">
              {dept.metrics.map((m) => (
                <div key={m.label} className="flex items-center justify-between gap-2">
                  <span className="text-kalpe-inkMuted">{m.label}</span>
                  <span className={`font-mono font-bold ${m.tone ? pctTextClass(m.tone) : 'text-kalpe-ink'}`}>
                    {m.value}
                  </span>
                </div>
              ))}
            </div>
          </div>
        ))}
      </div>

      {/* Individual Leader Efficiency Breakdown */}
      {report.leaders.length > 0 && (
        <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3.5">
          <button
            type="button"
            onClick={() => setShowLeaders((v) => !v)}
            className="flex w-full items-center justify-between text-left"
          >
            <div className="flex items-center gap-2 text-xs font-extrabold text-kalpe-ink">
              <Users className="h-4 w-4 text-kalpe-primary" />
              Cumplimiento Individual por Líder de Operaciones ({report.leaders.length})
            </div>
            {showLeaders ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
          </button>

          {showLeaders && (
            <div className="mt-3 overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-kalpe-border text-[10px] uppercase text-kalpe-inkMuted">
                  <tr>
                    <th className="py-1.5 pr-3">Líder</th>
                    <th className="px-2 py-1.5 text-center">Sedes</th>
                    <th className="px-2 py-1.5 text-center">Visitas</th>
                    <th className="px-2 py-1.5 text-center">Limpieza Serv.</th>
                    <th className="px-2 py-1.5 text-center">Supervisiones OK</th>
                    <th className="px-2 py-1.5 text-center">Asistencia</th>
                    <th className="pl-2 py-1.5 text-right">Eficiencia</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-kalpe-border/50">
                  {report.leaders.map((l) => (
                    <tr key={l.leaderName}>
                      <td className="py-2 pr-3 font-bold">{l.leaderName}</td>
                      <td className="px-2 py-2 text-center font-mono">{l.assignedSites}</td>
                      <td className="px-2 py-2 text-center font-mono">
                        {l.visitsDone}/{l.visitsTotal}
                      </td>
                      <td className="px-2 py-2 text-center font-mono">
                        {l.cleaningDone}/{l.cleaningTotal}
                      </td>
                      <td className="px-2 py-2 text-center font-mono">
                        {l.conformeCount}/{l.supervisionsCount}
                      </td>
                      <td className="px-2 py-2 text-center font-mono">
                        {l.attendancePresent}/{l.attendanceTotal}
                      </td>
                      <td className="pl-2 py-2 text-right">
                        <StatusBadge label={`${l.efficiencyPct}%`} tone={l.tone} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </div>
  );
};

export const DepartmentEfficiencyBanner: React.FC<{
  snapshot: ErpSnapshot;
  departmentId: DepartmentKpiItem['id'];
}> = ({ snapshot, departmentId }) => {
  const [expanded, setExpanded] = useState(false);
  const yearMonth = todayIso().slice(0, 7);
  const report = useMemo(
    () => computeCompanyDepartmentKpis(snapshot, yearMonth),
    [snapshot, yearMonth]
  );
  const item = report.departments.find((d) => d.id === departmentId);
  if (!item) return null;

  return (
    <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface px-4 py-3 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-kalpe-surfaceAlt font-mono text-sm font-extrabold">
            <span className={pctTextClass(item.tone)}>{item.efficiencyPct}%</span>
          </div>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-xs font-extrabold uppercase tracking-wide text-kalpe-ink">
                Indicador de Eficiencia · {item.title}
              </span>
              {item.trendLabel && (
                <StatusBadge label={item.trendLabel} tone={item.trendTone || item.tone} />
              )}
            </div>
            <div className="text-xs text-kalpe-inkMuted">{item.headline}</div>
          </div>
        </div>

        <button
          type="button"
          onClick={() => setExpanded((v) => !v)}
          className="flex items-center gap-1 rounded-xl border border-kalpe-border px-2.5 py-1.5 text-[11px] font-bold hover:border-kalpe-primary"
        >
          {expanded ? 'Ocultar detalle' : 'Ver KPIs'}
          {expanded ? <ChevronUp className="h-3.5 w-3.5" /> : <ChevronDown className="h-3.5 w-3.5" />}
        </button>
      </div>

      <div className="mt-2.5 h-1.5 w-full overflow-hidden rounded-full bg-kalpe-border/60">
        <div
          className={`h-full rounded-full ${barColorClass(item.tone)}`}
          style={{ width: `${item.efficiencyPct}%` }}
        />
      </div>

      {expanded && (
        <div className="mt-3 grid gap-2 border-t border-kalpe-border/60 pt-2.5 sm:grid-cols-3">
          {item.metrics.map((m) => (
            <div key={m.label} className="rounded-xl bg-kalpe-surfaceAlt/60 px-3 py-2 text-xs">
              <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">{m.label}</div>
              <div className={`mt-0.5 font-mono font-extrabold ${m.tone ? pctTextClass(m.tone) : 'text-kalpe-ink'}`}>
                {m.value}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
