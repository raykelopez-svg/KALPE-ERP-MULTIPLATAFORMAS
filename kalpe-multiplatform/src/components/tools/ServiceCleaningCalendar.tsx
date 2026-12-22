import React, { useMemo, useState } from 'react';
import {
  CalendarDays,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Columns3,
  Edit3,
  List,
  Plus,
  Printer,
  Trash2,
} from 'lucide-react';
import type { Company, ServiceCleaningPlan } from '../../lib/types';
import { todayIso } from '../../lib/formatters';
import { EmptyState, StatusBadge } from '../UiPrimitives';

export type ServiceCalendarViewMode = 'month' | 'week' | 'list';

const WEEKDAY_HEADERS = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'];
const MONTH_NAMES = [
  'Enero',
  'Febrero',
  'Marzo',
  'Abril',
  'Mayo',
  'Junio',
  'Julio',
  'Agosto',
  'Septiembre',
  'Octubre',
  'Noviembre',
  'Diciembre',
];

function pad2(n: number): string {
  return String(n).padStart(2, '0');
}

function toIsoDate(d: Date): string {
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
}

function parseIsoDate(iso: string): Date {
  const [y, m, d] = iso.split('-').map((x) => parseInt(x, 10));
  return new Date(y || new Date().getFullYear(), (m || 1) - 1, d || 1);
}

/** ISO weekday: 1=Mon ... 7=Sun */
function isoWeekday(d: Date): number {
  const js = d.getDay();
  return js === 0 ? 7 : js;
}

function parseAllowedWeekdays(daysOfWeek: string, frequency: string): Set<number> {
  const raw = (daysOfWeek || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toUpperCase()
    .trim();

  if (!raw) {
    const f = (frequency || '').toUpperCase();
    if (f === 'SEMANAL') return new Set([1]);
    if (f === 'PROFUNDA' || f === 'ESPECIAL') return new Set([6]);
    return new Set([1, 2, 3, 4, 5]);
  }
  if (raw.includes('TODOS') || raw.includes('DIARIO') || raw.includes('LUN-DOM') || raw.includes('LUN A DOM') || raw.includes('L-D')) {
    return new Set([1, 2, 3, 4, 5, 6, 7]);
  }
  if (raw.includes('LUN-SAB') || raw.includes('LUN A SAB') || raw.includes('L-S')) {
    return new Set([1, 2, 3, 4, 5, 6]);
  }
  if (raw.includes('LUN-VIE') || raw.includes('LUN A VIE') || raw.includes('L-V') || raw.includes('HABIL')) {
    return new Set([1, 2, 3, 4, 5]);
  }
  if (raw.includes('FIN DE SEMANA') || raw.includes('SAB-DOM')) {
    return new Set([6, 7]);
  }

  const out = new Set<number>();
  if (raw.includes('LUN')) out.add(1);
  if (raw.includes('MAR')) out.add(2);
  if (raw.includes('MIE')) out.add(3);
  if (raw.includes('JUE')) out.add(4);
  if (raw.includes('VIE')) out.add(5);
  if (raw.includes('SAB')) out.add(6);
  if (raw.includes('DOM')) out.add(7);
  return out.size > 0 ? out : new Set([1, 2, 3, 4, 5]);
}

export function servicePlanAppliesToDate(plan: ServiceCleaningPlan, isoDate: string): boolean {
  const d = parseIsoDate(isoDate);
  const wd = isoWeekday(d);
  const dom = d.getDate();
  const freq = (plan.frequency || 'DIARIA').toUpperCase();
  const allowed = parseAllowedWeekdays(plan.daysOfWeek || '', freq);

  if (!allowed.has(wd)) return false;

  if (freq === 'INTERDIARIA') {
    if (allowed.size <= 3) return true;
    return dom % 2 === 1;
  }
  if (freq === 'QUINCENAL') {
    return (dom >= 1 && dom <= 7) || (dom >= 15 && dom <= 21);
  }
  if (freq === 'MENSUAL') {
    return dom <= 7;
  }
  if (freq === 'PROFUNDA' || freq === 'ESPECIAL') {
    return dom <= 7 || (dom >= 15 && dom <= 21);
  }
  return true;
}

export function isPlanCompletedForDate(plan: ServiceCleaningPlan, isoDate: string): boolean {
  const st = (plan.status || '').toUpperCase();
  if (st !== 'CUMPLIDO' && st !== 'CUMPLIDA') return false;
  if (!plan.lastVerifiedDate) return true;
  return plan.lastVerifiedDate === isoDate || plan.lastVerifiedDate >= isoDate;
}

function getMondayOfWeek(isoDate: string): Date {
  const d = parseIsoDate(isoDate);
  const diff = isoWeekday(d) - 1;
  d.setDate(d.getDate() - diff);
  return d;
}

export function printServiceCleaningCalendarPdf(
  plans: ServiceCleaningPlan[],
  company: Company | null,
  mode: 'month' | 'week',
  year: number,
  monthIndex: number,
  weekStartIso: string
) {
  const dates: string[] = [];
  let periodTitle = '';

  if (mode === 'month') {
    const daysInMonth = new Date(year, monthIndex + 1, 0).getDate();
    for (let day = 1; day <= daysInMonth; day++) {
      dates.push(`${year}-${pad2(monthIndex + 1)}-${pad2(day)}`);
    }
    periodTitle = `${MONTH_NAMES[monthIndex]} ${year} (Vista Mensual)`;
  } else {
    const mon = parseIsoDate(weekStartIso);
    for (let i = 0; i < 7; i++) {
      const d = new Date(mon.getFullYear(), mon.getMonth(), mon.getDate() + i);
      dates.push(toIsoDate(d));
    }
    periodTitle = `Semana ${dates[0]} al ${dates[6]} (Vista Semanal)`;
  }

  let totalScheduled = 0;
  let totalDone = 0;
  const rowsHtml = dates
    .map((iso) => {
      const d = parseIsoDate(iso);
      const dayLabel = WEEKDAY_HEADERS[isoWeekday(d) - 1];
      const dayPlans = plans.filter((p) => servicePlanAppliesToDate(p, iso));
      const done = dayPlans.filter((p) => isPlanCompletedForDate(p, iso)).length;
      totalScheduled += dayPlans.length;
      totalDone += done;
      const detail =
        dayPlans.length === 0
          ? '<span style="color:#94a3b8">Sin rutinas programadas</span>'
          : dayPlans
              .map((p) => {
                const ok = isPlanCompletedForDate(p, iso);
                return `<div style="margin-bottom:4px"><strong>[${ok ? 'OK' : p.status}]</strong> ${p.clientName} — ${p.areaName}: <em>${p.taskTitle}</em> (${p.shift}${p.assignedWorkerNames ? ` · ${p.assignedWorkerNames}` : ''})</div>`;
              })
              .join('');
      return `<tr>
        <td style="white-space:nowrap;font-weight:700">${dayLabel} ${iso}</td>
        <td style="text-align:center;font-weight:700">${dayPlans.length}</td>
        <td style="text-align:center;color:${done === dayPlans.length && dayPlans.length > 0 ? '#059669' : '#d97706'};font-weight:700">${done}/${dayPlans.length}</td>
        <td>${detail}</td>
      </tr>`;
    })
    .join('');

  const pct = totalScheduled > 0 ? Math.round((totalDone / totalScheduled) * 100) : 100;
  const win = window.open('', '_blank', 'width=1080,height=780');
  if (!win) return;
  win.document.write(`<!doctype html><html lang="es"><head><meta charset="utf-8"/>
    <title>Calendario Limpieza por Servicio — ${periodTitle}</title>
    <style>
      body{font-family:Inter,Arial,sans-serif;padding:24px;color:#0f172a;font-size:11.5px}
      h1{font-size:18px;margin:0 0 4px}
      .sub{color:#475569;margin-bottom:14px}
      .kpi{display:flex;gap:12px;margin-bottom:14px}
      .box{border:1px solid #cbd5e1;border-radius:8px;padding:8px 12px;min-width:130px}
      .box small{display:block;color:#64748b;font-size:10px;text-transform:uppercase}
      .box strong{font-size:16px}
      table{width:100%;border-collapse:collapse}
      th,td{border:1px solid #cbd5e1;padding:6px 8px;text-align:left;vertical-align:top}
      th{background:#0f172a;color:#fff;font-size:10.5px;text-transform:uppercase}
    </style></head><body>
    <h1>${company?.name || 'Kálpe ERP'} — Cronograma de Limpieza por Servicio</h1>
    <div class="sub">${periodTitle} · ${plans.length} rutinas activas · Emitido ${todayIso()}</div>
    <div class="kpi">
      <div class="box"><small>Cumplimiento</small><strong>${pct}%</strong></div>
      <div class="box"><small>Ejecuciones Programadas</small><strong>${totalScheduled}</strong></div>
      <div class="box"><small>Verificadas</small><strong>${totalDone}</strong></div>
    </div>
    <table>
      <thead><tr><th>Día / Fecha</th><th>Prog.</th><th>Cumpl.</th><th>Detalle de Rutinas por Servicio y Área</th></tr></thead>
      <tbody>${rowsHtml}</tbody>
    </table>
    <script>window.onload=()=>window.print()</script></body></html>`);
  win.document.close();
}

interface Props {
  plans: ServiceCleaningPlan[];
  company: Company | null;
  canDelete: boolean;
  onMarkCompleted: (plan: ServiceCleaningPlan, verifiedDate: string) => void;
  onEditPlan: (plan: ServiceCleaningPlan) => void;
  onDeletePlan: (plan: ServiceCleaningPlan) => void;
  onCreatePlan: () => void;
}

export const ServiceCleaningCalendar: React.FC<Props> = ({
  plans,
  company,
  canDelete,
  onMarkCompleted,
  onEditPlan,
  onDeletePlan,
  onCreatePlan,
}) => {
  const today = todayIso();
  const [viewMode, setViewMode] = useState<ServiceCalendarViewMode>('month');
  const [selectedDate, setSelectedDate] = useState<string>(today);
  const [calYear, setCalYear] = useState<number>(() => parseIsoDate(today).getFullYear());
  const [calMonth, setCalMonth] = useState<number>(() => parseIsoDate(today).getMonth());
  const [weekStartIso, setWeekStartIso] = useState<string>(() => toIsoDate(getMondayOfWeek(today)));

  const monthCells = useMemo(() => {
    const firstDay = new Date(calYear, calMonth, 1);
    const leadingBlanks = isoWeekday(firstDay) - 1;
    const daysInMonth = new Date(calYear, calMonth + 1, 0).getDate();
    const cells: Array<{ iso: string | null; day: number | null }> = [];
    for (let i = 0; i < leadingBlanks; i++) cells.push({ iso: null, day: null });
    for (let d = 1; d <= daysInMonth; d++) {
      cells.push({ iso: `${calYear}-${pad2(calMonth + 1)}-${pad2(d)}`, day: d });
    }
    while (cells.length % 7 !== 0) cells.push({ iso: null, day: null });
    return cells;
  }, [calYear, calMonth]);

  const weekDates = useMemo(() => {
    const mon = parseIsoDate(weekStartIso);
    return Array.from({ length: 7 }, (_, i) => {
      const d = new Date(mon.getFullYear(), mon.getMonth(), mon.getDate() + i);
      return toIsoDate(d);
    });
  }, [weekStartIso]);

  const selectedDayPlans = useMemo(
    () => plans.filter((p) => servicePlanAppliesToDate(p, selectedDate)),
    [plans, selectedDate]
  );

  const shiftMonth = (delta: number) => {
    const next = new Date(calYear, calMonth + delta, 1);
    setCalYear(next.getFullYear());
    setCalMonth(next.getMonth());
  };

  const shiftWeek = (deltaDays: number) => {
    const d = parseIsoDate(weekStartIso);
    d.setDate(d.getDate() + deltaDays);
    setWeekStartIso(toIsoDate(d));
  };

  const goToday = () => {
    const t = parseIsoDate(today);
    setSelectedDate(today);
    setCalYear(t.getFullYear());
    setCalMonth(t.getMonth());
    setWeekStartIso(toIsoDate(getMondayOfWeek(today)));
  };

  return (
    <div className="space-y-4">
      {/* Toolbar: View Switcher + Period Navigation + PDF Export */}
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-3 shadow-sm">
        <div className="flex flex-wrap items-center gap-1.5">
          {[
            { id: 'month' as const, label: 'Calendario Mensual', icon: <CalendarDays className="h-3.5 w-3.5" /> },
            { id: 'week' as const, label: 'Calendario Semanal', icon: <Columns3 className="h-3.5 w-3.5" /> },
            { id: 'list' as const, label: 'Lista', icon: <List className="h-3.5 w-3.5" /> },
          ].map((m) => (
            <button
              key={m.id}
              type="button"
              onClick={() => setViewMode(m.id)}
              className={`flex items-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-bold transition ${
                viewMode === m.id
                  ? 'bg-kalpe-primary text-kalpe-primaryInk'
                  : 'border border-kalpe-border bg-kalpe-surfaceAlt/50 text-kalpe-inkMuted hover:text-kalpe-ink'
              }`}
            >
              {m.icon} {m.label}
            </button>
          ))}
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          {viewMode === 'month' && (
            <>
              <button type="button" onClick={() => shiftMonth(-1)} className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary" title="Mes anterior">
                <ChevronLeft className="h-4 w-4" />
              </button>
              <span className="min-w-[140px] text-center text-xs font-extrabold capitalize">
                {MONTH_NAMES[calMonth]} {calYear}
              </span>
              <button type="button" onClick={() => shiftMonth(1)} className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary" title="Mes siguiente">
                <ChevronRight className="h-4 w-4" />
              </button>
            </>
          )}
          {viewMode === 'week' && (
            <>
              <button type="button" onClick={() => shiftWeek(-7)} className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary" title="Semana anterior">
                <ChevronLeft className="h-4 w-4" />
              </button>
              <span className="min-w-[175px] text-center font-mono text-[11px] font-bold">
                {weekDates[0]} → {weekDates[6]}
              </span>
              <button type="button" onClick={() => shiftWeek(7)} className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary" title="Semana siguiente">
                <ChevronRight className="h-4 w-4" />
              </button>
            </>
          )}
          {viewMode !== 'list' && (
            <button type="button" onClick={goToday} className="rounded-lg border border-kalpe-border px-2.5 py-1.5 text-[11px] font-bold hover:border-kalpe-primary">
              Hoy
            </button>
          )}
          <button
            type="button"
            onClick={() =>
              printServiceCleaningCalendarPdf(
                plans,
                company,
                viewMode === 'week' ? 'week' : 'month',
                calYear,
                calMonth,
                weekStartIso
              )
            }
            className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/40 bg-kalpe-primary/10 px-3 py-1.5 text-xs font-bold text-kalpe-primary hover:bg-kalpe-primary hover:text-kalpe-primaryInk"
          >
            <Printer className="h-3.5 w-3.5" /> PDF {viewMode === 'week' ? 'Semanal' : 'Calendario'}
          </button>
        </div>
      </div>

      {/* MONTHLY CALENDAR VIEW */}
      {viewMode === 'month' && (
        <div className="space-y-4">
          <div className="overflow-hidden rounded-2xl border border-kalpe-border bg-kalpe-surface shadow-sm">
            <div className="grid grid-cols-7 border-b border-kalpe-border bg-kalpe-surfaceAlt text-center text-[11px] font-extrabold uppercase text-kalpe-inkMuted">
              {WEEKDAY_HEADERS.map((h) => (
                <div key={h} className="py-2">{h}</div>
              ))}
            </div>
            <div className="grid grid-cols-7 divide-x divide-y divide-kalpe-border/70">
              {monthCells.map((cell, idx) => {
                if (!cell.iso || !cell.day) {
                  return <div key={`blank_${idx}`} className="min-h-[86px] bg-kalpe-surfaceAlt/30" />;
                }
                const dayPlans = plans.filter((p) => servicePlanAppliesToDate(p, cell.iso!));
                const doneCount = dayPlans.filter((p) => isPlanCompletedForDate(p, cell.iso!)).length;
                const obsCount = dayPlans.filter((p) => p.status === 'OBSERVACION').length;
                const isToday = cell.iso === today;
                const isSelected = cell.iso === selectedDate;
                return (
                  <button
                    key={cell.iso}
                    type="button"
                    onClick={() => setSelectedDate(cell.iso!)}
                    className={`flex min-h-[92px] flex-col items-stretch p-2 text-left transition ${
                      isSelected
                        ? 'bg-kalpe-primary/10 ring-2 ring-inset ring-kalpe-primary'
                        : 'hover:bg-kalpe-surfaceAlt/50'
                    }`}
                  >
                    <div className="flex items-center justify-between">
                      <span
                        className={`inline-flex h-6 w-6 items-center justify-center rounded-full font-mono text-xs font-extrabold ${
                          isToday
                            ? 'bg-kalpe-primary text-kalpe-primaryInk'
                            : 'text-kalpe-ink'
                        }`}
                      >
                        {cell.day}
                      </span>
                      {dayPlans.length > 0 && (
                        <span
                          className={`rounded-full px-1.5 py-0.5 font-mono text-[10px] font-bold ${
                            obsCount > 0
                              ? 'bg-kalpe-crimson/15 text-kalpe-crimson'
                              : doneCount === dayPlans.length
                                ? 'bg-kalpe-emerald/15 text-kalpe-emerald'
                                : 'bg-kalpe-amber/15 text-kalpe-amber'
                          }`}
                        >
                          {doneCount}/{dayPlans.length}
                        </span>
                      )}
                    </div>
                    <div className="mt-1.5 space-y-1">
                      {dayPlans.slice(0, 2).map((p) => {
                        const ok = isPlanCompletedForDate(p, cell.iso!);
                        return (
                          <div
                            key={`${cell.iso}_${p.id}`}
                            className={`truncate rounded px-1.5 py-0.5 text-[10px] font-semibold ${
                              p.status === 'OBSERVACION'
                                ? 'bg-kalpe-crimson/15 text-kalpe-crimson'
                                : ok
                                  ? 'bg-kalpe-emerald/15 text-kalpe-emerald'
                                  : 'bg-kalpe-surfaceAlt text-kalpe-ink'
                            }`}
                            title={`${p.clientName} — ${p.areaName}: ${p.taskTitle}`}
                          >
                            {p.clientName} · {p.areaName}
                          </div>
                        );
                      })}
                      {dayPlans.length > 2 && (
                        <div className="text-[10px] font-bold text-kalpe-primary">
                          +{dayPlans.length - 2} más
                        </div>
                      )}
                    </div>
                  </button>
                );
              })}
            </div>
          </div>

          {/* Selected Day Panel */}
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 shadow-sm">
            <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
              <div>
                <h4 className="text-sm font-extrabold text-kalpe-ink">
                  Rutinas programadas para el {selectedDate} ({selectedDayPlans.length})
                </h4>
                <p className="text-[11px] text-kalpe-inkMuted">
                  Marca el cumplimiento diario o edita cada rutina de limpieza asignada al servicio.
                </p>
              </div>
              <button
                type="button"
                onClick={onCreatePlan}
                className="flex items-center gap-1 rounded-xl bg-kalpe-primary px-3 py-1.5 text-xs font-bold text-kalpe-primaryInk"
              >
                <Plus className="h-3.5 w-3.5" /> Nueva Tarea Limpieza
              </button>
            </div>
            {selectedDayPlans.length === 0 ? (
              <div className="rounded-xl border border-dashed border-kalpe-border p-4 text-center text-xs text-kalpe-inkMuted">
                No hay rutinas de limpieza programadas para el {selectedDate}. Selecciona otro día o crea una nueva tarea.
              </div>
            ) : (
              <div className="space-y-2">
                {selectedDayPlans.map((p) => {
                  const ok = isPlanCompletedForDate(p, selectedDate);
                  return (
                    <div
                      key={p.id}
                      className="flex flex-col justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3 text-xs sm:flex-row sm:items-center"
                    >
                      <div className="space-y-0.5">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <StatusBadge label={p.frequency} tone="primary" />
                          <StatusBadge
                            label={ok ? 'CUMPLIDO' : p.status}
                            tone={ok ? 'emerald' : p.status === 'OBSERVACION' ? 'crimson' : 'amber'}
                          />
                          <span className="font-mono text-[10px] text-kalpe-inkMuted">
                            {p.daysOfWeek} · Turno {p.shift}
                          </span>
                        </div>
                        <div className="font-bold text-kalpe-ink">
                          {p.clientName} — {p.areaName}: <span className="font-semibold">{p.taskTitle}</span>
                        </div>
                        <div className="text-[11px] text-kalpe-inkMuted">
                          Operarios: <strong className="text-kalpe-ink">{p.assignedWorkerNames || 'Por asignar'}</strong>
                          {p.requiredSupplies ? ` · Insumos: ${p.requiredSupplies}` : ''}
                        </div>
                      </div>
                      <div className="flex shrink-0 items-center gap-1.5">
                        {!ok && (
                          <button
                            type="button"
                            onClick={() => onMarkCompleted(p, selectedDate)}
                            className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                          >
                            <CheckCircle2 className="h-3.5 w-3.5" /> Cumplida
                          </button>
                        )}
                        <button type="button" onClick={() => onEditPlan(p)} className="rounded-lg border border-kalpe-border p-1.5">
                          <Edit3 className="h-3.5 w-3.5" />
                        </button>
                        {canDelete && (
                          <button type="button" onClick={() => onDeletePlan(p)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson">
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      )}

      {/* WEEKLY CALENDAR VIEW */}
      {viewMode === 'week' && (
        <div className="grid gap-3 md:grid-cols-7">
          {weekDates.map((iso, idx) => {
            const dayPlans = plans.filter((p) => servicePlanAppliesToDate(p, iso));
            const done = dayPlans.filter((p) => isPlanCompletedForDate(p, iso)).length;
            const isToday = iso === today;
            return (
              <div
                key={iso}
                className={`flex flex-col rounded-2xl border bg-kalpe-surface p-3 shadow-sm ${
                  isToday ? 'border-kalpe-primary ring-1 ring-kalpe-primary/30' : 'border-kalpe-border'
                }`}
              >
                <div className="mb-2 flex items-center justify-between border-b border-kalpe-border/60 pb-2">
                  <div>
                    <div className="text-[10px] font-extrabold uppercase text-kalpe-inkMuted">{WEEKDAY_HEADERS[idx]}</div>
                    <div className={`font-mono text-xs font-extrabold ${isToday ? 'text-kalpe-primary' : 'text-kalpe-ink'}`}>
                      {iso.slice(5)}
                    </div>
                  </div>
                  <StatusBadge
                    label={`${done}/${dayPlans.length}`}
                    tone={dayPlans.length === 0 ? 'neutral' : done === dayPlans.length ? 'emerald' : 'amber'}
                  />
                </div>
                <div className="flex-1 space-y-2">
                  {dayPlans.length === 0 ? (
                    <div className="py-4 text-center text-[10px] text-kalpe-inkMuted">Libre</div>
                  ) : (
                    dayPlans.map((p) => {
                      const ok = isPlanCompletedForDate(p, iso);
                      return (
                        <div
                          key={`${iso}_${p.id}`}
                          className={`rounded-xl border p-2 text-[11px] ${
                            ok
                              ? 'border-kalpe-emerald/40 bg-kalpe-emerald/5'
                              : p.status === 'OBSERVACION'
                                ? 'border-kalpe-crimson/40 bg-kalpe-crimson/5'
                                : 'border-kalpe-border bg-kalpe-surfaceAlt/50'
                          }`}
                        >
                          <div className="font-bold text-kalpe-ink">{p.clientName}</div>
                          <div className="text-[10px] font-semibold text-kalpe-primary">{p.areaName}</div>
                          <div className="mt-0.5 text-[10px] text-kalpe-inkMuted">{p.taskTitle}</div>
                          <div className="mt-1.5 flex items-center justify-between gap-1">
                            <span className="font-mono text-[9px] text-kalpe-inkMuted">{p.shift}</span>
                            {!ok ? (
                              <button
                                type="button"
                                onClick={() => onMarkCompleted(p, iso)}
                                className="rounded bg-kalpe-emerald px-1.5 py-0.5 text-[9px] font-bold text-white"
                              >
                                ✓ Listo
                              </button>
                            ) : (
                              <span className="text-[9px] font-bold text-kalpe-emerald">✓ Cumplida</span>
                            )}
                          </div>
                        </div>
                      );
                    })
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* CLASSIC LIST VIEW */}
      {viewMode === 'list' && (
        plans.length === 0 ? (
          <EmptyState
            title="Sin cronograma de limpieza por servicio"
            subtitle="Define las rutinas diarias, semanales y profundas que deben cumplir los trabajadores de limpieza y mantenimiento en cada sede."
          />
        ) : (
          <div className="space-y-2.5">
            {plans.map((p) => (
              <div key={p.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge label={p.frequency} tone="primary" />
                    <StatusBadge label={p.status} tone={p.status === 'CUMPLIDO' ? 'emerald' : p.status === 'OBSERVACION' ? 'crimson' : 'amber'} />
                    <span className="rounded bg-kalpe-surfaceAlt px-2 py-0.5 text-[10px] font-semibold">{p.daysOfWeek} · Turno {p.shift}</span>
                    {p.lastVerifiedDate && <span className="font-mono text-[10px] text-kalpe-emerald">Verificado: {p.lastVerifiedDate}</span>}
                  </div>
                  <div className="text-sm font-bold">{p.clientName} — {p.areaName}</div>
                  <div className="font-semibold text-kalpe-ink">{p.taskTitle}</div>
                  {p.checklistItems && <div className="text-[11px] text-kalpe-inkMuted">Checklist: {p.checklistItems}</div>}
                  <div className="text-[11px] text-kalpe-inkMuted">
                    Operarios: <strong className="text-kalpe-ink">{p.assignedWorkerNames || 'Por asignar'}</strong>
                    {p.requiredSupplies ? ` · Insumos: ${p.requiredSupplies}` : ''}
                    {p.assignedLeaderName ? ` · Líder: ${p.assignedLeaderName}` : ''}
                  </div>
                  {p.notes && <div className="text-[11px] text-kalpe-amber">Obs: {p.notes}</div>}
                </div>
                <div className="flex shrink-0 flex-wrap items-center gap-1.5">
                  {p.status !== 'CUMPLIDO' && (
                    <button
                      type="button"
                      onClick={() => onMarkCompleted(p, today)}
                      className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                    >
                      Cumplido
                    </button>
                  )}
                  <button type="button" onClick={() => onEditPlan(p)} className="rounded-lg border border-kalpe-border p-2"><Edit3 className="h-3.5 w-3.5" /></button>
                  {canDelete && (
                    <button
                      type="button"
                      onClick={() => onDeletePlan(p)}
                      className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )
      )}
    </div>
  );
};
