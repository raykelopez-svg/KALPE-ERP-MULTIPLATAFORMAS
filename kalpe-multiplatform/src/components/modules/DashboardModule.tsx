import React, { useMemo } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  AlertTriangle,
  ArrowRight,
  Building2,
  ClipboardList,
  FilePlus2,
  ShoppingCart,
  Truck,
  Users,
  Wrench,
} from 'lucide-react';
import type { Company, ErpModuleId, ErpRole, ErpSnapshot } from '../../lib/types';
import {
  belongsToCompanyAccessRequest,
  classifyProductRubro,
  formatBs,
  formatUsd,
  getCompanyScopedWorkers,
} from '../../lib/formatters';
import { InlineBarChart, SectionHeader, StatTile, StatusBadge } from '../UiPrimitives';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onNavigate: (id: ErpModuleId) => void;
  onRequestSwitchCompany?: (company: Company) => Promise<void>;
}

export const DashboardModule: React.FC<Props> = ({ snapshot, onNavigate }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const data = useMemo(() => {
    const products = snapshot.products.filter((p) => p.companyId === cid);
    const inventoryValue = products.reduce((s, p) => s + p.currentStock * p.averageCostUsd, 0);
    const lowStock = products.filter((p) => p.currentStock <= p.minStock);

    const notes = snapshot.deliveryNotes.filter((n) => n.companyId === cid);
    const issuedNotes = notes.filter((n) => n.status === 'EMITIDA');

    const purchases = snapshot.purchaseRequests.filter((r) => r.companyId === cid);
    const pendingPurchases = purchases.filter((r) => r.status === 'PENDIENTE');

    const vInvoices = snapshot.vendorInvoices.filter((i) => i.companyId === cid && i.status !== 'ANULADA');
    const apTotal = vInvoices.reduce((s, i) => s + Math.max(0, i.netPayableUsd - i.paidUsd), 0);

    const cInvoices = snapshot.clientInvoices.filter((i) => i.companyId === cid && i.status !== 'ANULADA');
    const arTotal = cInvoices.reduce((s, i) => s + Math.max(0, i.totalUsd - i.collectedUsd), 0);

    const ledger = snapshot.accountingEntries.filter((e) => e.companyId === cid);
    const income = ledger.filter((e) => e.entryType === 'INGRESO').reduce((s, e) => s + e.amountUsd, 0);
    const expense = ledger.filter((e) => e.entryType === 'EGRESO').reduce((s, e) => s + e.amountUsd, 0);

    const workers = getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid);
    const activeWorkers = workers.filter((w) => w.status === 'ACTIVO');
    const retiredWorkers = workers.filter((w) => w.status === 'RETIRADO');
    const loanedIn = activeWorkers.filter((w) => w.isLoanedIn);

    const machinery = snapshot.machineryAssets.filter((m) => m.companyId === cid);
    const machOk = machinery.filter((m) => m.status === 'OPERATIVA').length;
    const machRepair = machinery.filter((m) => m.status === 'POR_REPARAR').length;
    const machDown = machinery.filter((m) => m.status === 'SIN_REPARACION').length;

    const trips = snapshot.transportTrips.filter((t) => t.companyId === cid);
    const activeTrips = trips.filter((t) =>
      ['PROGRAMADO', 'EN_RUTA', 'LLEGO', 'RETORNANDO'].includes(t.status)
    );

    const pendingLoans = snapshot.workerLoans.filter(
      (l) => l.status === 'PENDIENTE' && (l.hiringCompanyId === cid || l.borrowingCompanyId === cid)
    );
    const activeLoans = snapshot.workerLoans.filter(
      (l) => l.status === 'ACTIVO' && (l.hiringCompanyId === cid || l.borrowingCompanyId === cid)
    );
    const pendingInter = snapshot.interCompanyRequests.filter(
      (r) => r.status === 'PENDIENTE' && (r.sourceCompanyId === cid || r.requestingCompanyId === cid)
    );
    const pendingAccess = snapshot.accessRequests.filter(
      (r) => r.status === 'PENDIENTE' && belongsToCompanyAccessRequest(r, company, snapshot.inviteCodes)
    );

    const rubroBuckets: Record<string, number> = {
      'Uniformes y EPP': 0,
      'Productos Limpieza': 0,
      'Materiales Limpieza': 0,
      Maquinaria: 0,
    };
    for (const p of products) {
      const r = classifyProductRubro(p);
      rubroBuckets[r.label] = (rubroBuckets[r.label] || 0) + p.currentStock * p.averageCostUsd;
    }

    return {
      products,
      inventoryValue,
      lowStock,
      notes,
      issuedNotes,
      purchases,
      pendingPurchases,
      apTotal,
      arTotal,
      income,
      expense,
      activeWorkers,
      retiredWorkers,
      loanedIn,
      machinery,
      machOk,
      machRepair,
      machDown,
      activeTrips,
      pendingLoans,
      activeLoans,
      pendingInter,
      pendingAccess,
      rubroBuckets,
    };
  }, [snapshot, cid, company]);

  const netBalance = data.income - data.expense;
  const totalAlertCount =
    data.lowStock.length +
    data.pendingPurchases.length +
    data.machRepair +
    data.pendingLoans.length +
    data.pendingInter.length +
    data.pendingAccess.length;

  return (
    <div className="space-y-6">
      <SectionHeader
        title={`Panel Ejecutivo — ${company?.name || 'Sin empresa'}`}
        subtitle={`RIF ${company?.rif || '—'} · ${company?.warehouseName || 'Almacén'} · Tasa BCV Bs. ${bcvRate.toFixed(2)} · Sincronización en vivo`}
        actions={
          <>
            <button
              type="button"
              onClick={() => onNavigate('deliveries')}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <FilePlus2 className="h-3.5 w-3.5" /> Nueva Nota
            </button>
            <button
              type="button"
              onClick={() => onNavigate('purchases')}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3.5 py-2 text-xs font-bold text-kalpe-ink hover:border-kalpe-primary"
            >
              <ShoppingCart className="h-3.5 w-3.5" /> Nueva Compra
            </button>
            <button
              type="button"
              onClick={() => onNavigate('transport')}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3.5 py-2 text-xs font-bold text-kalpe-ink hover:border-kalpe-primary"
            >
              <Truck className="h-3.5 w-3.5" /> Despacho
            </button>
          </>
        }
      />

      {/* 8 Clickable Executive KPI Tiles */}
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile
          label="Valor Inventario"
          value={formatUsd(data.inventoryValue)}
          helper={`${data.products.length} SKUs · ${formatBs(data.inventoryValue, bcvRate)}`}
          tone="primary"
          onClick={() => onNavigate('catalogs')}
        />
        <StatTile
          label="Stock en Alerta"
          value={String(data.lowStock.length)}
          helper="Productos en o bajo mínimo"
          tone={data.lowStock.length > 0 ? 'crimson' : 'emerald'}
          onClick={() => onNavigate('catalogs')}
        />
        <StatTile
          label="Notas Emitidas"
          value={String(data.issuedNotes.length)}
          helper={`${data.notes.length} totales (incl. anuladas)`}
          onClick={() => onNavigate('deliveries')}
        />
        <StatTile
          label="Compras Pendientes"
          value={String(data.pendingPurchases.length)}
          helper={`${data.purchases.length} solicitudes OC`}
          tone={data.pendingPurchases.length > 0 ? 'amber' : 'emerald'}
          onClick={() => onNavigate('purchases')}
        />
        <StatTile
          label="Cuentas por Pagar"
          value={formatUsd(data.apTotal)}
          helper="Saldo proveedores abierto"
          tone={data.apTotal > 0 ? 'amber' : 'emerald'}
          onClick={() => onNavigate('finance')}
        />
        <StatTile
          label="Cuentas por Cobrar"
          value={formatUsd(data.arTotal)}
          helper="Facturas clientes pendientes"
          tone="primary"
          onClick={() => onNavigate('finance')}
        />
        <StatTile
          label="Balance Neto Libro"
          value={formatUsd(netBalance)}
          helper={`Ing ${formatUsd(data.income)} · Egr ${formatUsd(data.expense)}`}
          tone={netBalance >= 0 ? 'emerald' : 'crimson'}
          onClick={() => onNavigate('finance')}
        />
        <StatTile
          label="Personal / Flota"
          value={`${data.activeWorkers.length} / ${data.machOk}`}
          helper={`${data.loanedIn.length} préstamo · ${data.machRepair} por reparar · ${data.activeTrips.length} viajes`}
          onClick={() => onNavigate('hr')}
        />
      </div>

      {/* Visual Breakdown Charts */}
      <div className="grid gap-4 lg:grid-cols-2">
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="text-sm font-bold">Inventario por Rubro (USD)</h3>
            <button
              type="button"
              onClick={() => onNavigate('catalogs')}
              className="text-[11px] font-semibold text-kalpe-primary hover:underline"
            >
              Ver catálogo
            </button>
          </div>
          <InlineBarChart
            items={[
              {
                label: 'Uniformes y EPP',
                value: data.rubroBuckets['Uniformes y EPP'] || 0,
                displayValue: formatUsd(data.rubroBuckets['Uniformes y EPP'] || 0),
                colorClass: 'bg-kalpe-primary',
              },
              {
                label: 'Productos de Limpieza',
                value: data.rubroBuckets['Productos Limpieza'] || 0,
                displayValue: formatUsd(data.rubroBuckets['Productos Limpieza'] || 0),
                colorClass: 'bg-kalpe-emerald',
              },
              {
                label: 'Materiales de Limpieza',
                value: data.rubroBuckets['Materiales Limpieza'] || 0,
                displayValue: formatUsd(data.rubroBuckets['Materiales Limpieza'] || 0),
                colorClass: 'bg-kalpe-amber',
              },
              {
                label: 'Maquinaria en Stock',
                value: data.rubroBuckets['Maquinaria'] || 0,
                displayValue: formatUsd(data.rubroBuckets['Maquinaria'] || 0),
                colorClass: 'bg-slate-400',
              },
            ]}
          />
        </div>

        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="text-sm font-bold">Resumen Operativo y Financiero</h3>
            <span className="font-mono text-[11px] text-kalpe-inkMuted">{company?.shortName}</span>
          </div>
          <div className="space-y-4">
            <InlineBarChart
              items={[
                {
                  label: 'Ingresos Libro Contable',
                  value: data.income,
                  displayValue: formatUsd(data.income),
                  colorClass: 'bg-kalpe-emerald',
                },
                {
                  label: 'Egresos Libro Contable',
                  value: data.expense,
                  displayValue: formatUsd(data.expense),
                  colorClass: 'bg-kalpe-crimson',
                },
                {
                  label: `Maquinaria Operativa (${data.machOk})`,
                  value: data.machOk,
                  displayValue: `${data.machOk} / ${data.machinery.length}`,
                  colorClass: 'bg-kalpe-primary',
                },
                {
                  label: `Personal Activo (${data.activeWorkers.length})`,
                  value: data.activeWorkers.length,
                  displayValue: `${data.activeWorkers.length} act. / ${data.retiredWorkers.length} ret.`,
                  colorClass: 'bg-kalpe-emerald',
                },
              ]}
            />
          </div>
        </div>
      </div>

      {/* Smart Alerts + Recent Activity */}
      <div className="grid gap-4 lg:grid-cols-3">
        {/* Alerts Center */}
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="flex items-center gap-2 text-sm font-bold">
              <AlertTriangle className="h-4 w-4 text-kalpe-amber" /> Centro de Alertas
            </h3>
            <StatusBadge
              label={`${totalAlertCount}`}
              tone={totalAlertCount > 0 ? 'amber' : 'emerald'}
            />
          </div>
          <div className="space-y-2 text-xs">
            {[
              { label: 'SKUs en stock crítico', count: data.lowStock.length, target: 'catalogs' as ErpModuleId, tone: 'crimson' as const },
              { label: 'OC pendientes por aprobar', count: data.pendingPurchases.length, target: 'purchases' as ErpModuleId, tone: 'amber' as const },
              { label: 'Equipos por reparar', count: data.machRepair, target: 'machinery' as ErpModuleId, tone: 'amber' as const },
              { label: 'Préstamos personal pend.', count: data.pendingLoans.length, target: 'group_loans' as ErpModuleId, tone: 'primary' as const },
              { label: 'Stock interempresa pend.', count: data.pendingInter.length, target: 'group_loans' as ErpModuleId, tone: 'primary' as const },
              { label: `Accesos equipo (${company?.shortName || ''})`, count: data.pendingAccess.length, target: 'team' as ErpModuleId, tone: 'primary' as const },
            ].map((row) => (
              <button
                key={row.label}
                type="button"
                onClick={() => onNavigate(row.target)}
                className="flex w-full items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-bg/50 px-3 py-2 text-left transition hover:border-kalpe-primary"
              >
                <span className="text-kalpe-ink">{row.label}</span>
                <div className="flex items-center gap-1.5">
                  <StatusBadge label={String(row.count)} tone={row.count > 0 ? row.tone : 'neutral'} />
                  <ArrowRight className="h-3 w-3 text-kalpe-inkMuted" />
                </div>
              </button>
            ))}
          </div>
        </div>

        {/* Recent Delivery Notes */}
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="flex items-center gap-2 text-sm font-bold">
              <ClipboardList className="h-4 w-4 text-kalpe-primary" /> Últimas Notas
            </h3>
            <button
              type="button"
              onClick={() => onNavigate('deliveries')}
              className="text-[11px] font-semibold text-kalpe-primary hover:underline"
            >
              Ver todas
            </button>
          </div>
          {data.notes.length === 0 ? (
            <p className="text-xs text-kalpe-inkMuted">Aún no hay notas emitidas para {company?.shortName}.</p>
          ) : (
            <div className="space-y-2">
              {data.notes.slice(0, 6).map((n) => (
                <div
                  key={n.id}
                  onClick={() => onNavigate('deliveries')}
                  className="flex cursor-pointer items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-bg/40 px-3 py-2 hover:border-kalpe-primary/60"
                >
                  <div className="min-w-0 pr-2">
                    <div className="font-mono text-xs font-bold text-kalpe-ink">{n.controlNumber}</div>
                    <div className="truncate text-[11px] text-kalpe-inkMuted">{n.clientName}</div>
                  </div>
                  <div className="text-right">
                    <div className="font-mono text-xs font-bold">{formatUsd(n.totalUsd)}</div>
                    <StatusBadge
                      label={n.status}
                      tone={n.status === 'ANULADA' ? 'crimson' : 'emerald'}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Active Loans & Trips */}
        <div className="space-y-4">
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
            <div className="mb-3 flex items-center justify-between">
              <h3 className="flex items-center gap-2 text-sm font-bold">
                <Users className="h-4 w-4 text-kalpe-emerald" /> Préstamos Activos
              </h3>
              <button
                type="button"
                onClick={() => onNavigate('group_loans')}
                className="text-[11px] font-semibold text-kalpe-primary hover:underline"
              >
                Gestionar
              </button>
            </div>
            {data.activeLoans.length === 0 ? (
              <p className="text-xs text-kalpe-inkMuted">Sin personal en préstamo activo.</p>
            ) : (
              <div className="space-y-2">
                {data.activeLoans.slice(0, 4).map((l) => (
                  <div key={l.id} className="rounded-xl border border-kalpe-border bg-kalpe-bg/40 px-3 py-2 text-xs">
                    <div className="font-bold">{l.workerName}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">
                      {l.hiringCompanyName} → {l.borrowingCompanyName}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
            <div className="mb-3 flex items-center justify-between">
              <h3 className="flex items-center gap-2 text-sm font-bold">
                <Truck className="h-4 w-4 text-kalpe-primary" /> Viajes Activos ({data.activeTrips.length})
              </h3>
              <button
                type="button"
                onClick={() => onNavigate('transport')}
                className="text-[11px] font-semibold text-kalpe-primary hover:underline"
              >
                Ver rutas
              </button>
            </div>
            {data.activeTrips.length === 0 ? (
              <p className="text-xs text-kalpe-inkMuted">No hay viajes en ruta en este momento.</p>
            ) : (
              <div className="space-y-2">
                {data.activeTrips.slice(0, 3).map((t) => (
                  <div key={t.id} className="flex items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-bg/40 px-3 py-2 text-xs">
                    <div className="min-w-0 pr-2">
                      <div className="font-mono font-bold">{t.tripCode}</div>
                      <div className="truncate text-[11px] text-kalpe-inkMuted">{t.destinationName}</div>
                    </div>
                    <StatusBadge label={t.status} tone="primary" />
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Quick Company Group Summary */}
      <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
        <div className="mb-3 flex items-center justify-between">
          <h3 className="flex items-center gap-2 text-sm font-bold">
            <Building2 className="h-4 w-4 text-kalpe-primary" /> Estado de Empresas del Grupo ({snapshot.companies.length})
          </h3>
          <button
            type="button"
            onClick={() => onNavigate('catalogs')}
            className="text-[11px] font-semibold text-kalpe-primary hover:underline"
          >
            Administrar empresas
          </button>
        </div>
        <div className="grid gap-2.5 sm:grid-cols-2 lg:grid-cols-4">
          {snapshot.companies.map((c) => {
            const cProds = snapshot.products.filter((p) => p.companyId === c.id).length;
            const cWorkers = snapshot.workers.filter((w) => w.companyId === c.id && w.status === 'ACTIVO').length;
            const cMach = snapshot.machineryAssets.filter((m) => m.companyId === c.id).length;
            const isAct = c.id === cid;
            return (
              <div
                key={c.id}
                className={`rounded-xl border p-3 ${
                  isAct ? 'border-kalpe-primary bg-kalpe-primary-soft/30' : 'border-kalpe-border bg-kalpe-bg/40'
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <div className="truncate text-xs font-bold">{c.shortName}</div>
                  {isAct && <StatusBadge label="ACTIVA" tone="primary" />}
                </div>
                <div className="mt-0.5 truncate font-mono text-[10px] text-kalpe-inkMuted">{c.rif}</div>
                <div className="mt-2 flex flex-wrap items-center gap-3 text-[11px] text-kalpe-inkMuted">
                  <span>{cProds} SKUs</span>
                  <span>{cWorkers} pers.</span>
                  <span className="flex items-center gap-1"><Wrench className="h-3 w-3" />{cMach}</span>
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
};
