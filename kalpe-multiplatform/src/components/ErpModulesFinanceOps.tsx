import React, { useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { Plus, ExternalLink, CreditCard, CheckCircle2 } from 'lucide-react';
import type { ErpRole, ErpSnapshot, TransportTrip, VendorInvoice } from '../lib/types';
import {
  createGenericWorkspaceRecord,
  registerVendorInvoicePayment,
  updateGenericWorkspaceRecord,
} from '../lib/erpService';
import { formatBs, formatUsd, todayIso } from '../lib/formatters';
import { EmptyState, ModalDialog, SectionHeader, StatTile, StatusBadge, TabPills } from './UiPrimitives';

interface ModuleProps {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const FinanceModule: React.FC<ModuleProps> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const bcv = snapshot.settings?.bcvRate || 45;
  const [tab, setTab] = useState<'payables' | 'receivables' | 'ledger'>('payables');
  const [payTarget, setPayTarget] = useState<VendorInvoice | null>(null);
  const [payAmount, setPayAmount] = useState('');
  const [payRef, setPayRef] = useState('');
  const [newEntryOpen, setNewEntryOpen] = useState(false);
  const [entryType, setEntryType] = useState<'INGRESO' | 'EGRESO'>('EGRESO');
  const [category, setCategory] = useState('OPERACION');
  const [concept, setConcept] = useState('');
  const [amount, setAmount] = useState('');

  const payables = snapshot.vendorInvoices.filter((i) => i.companyId === company?.id);
  const receivables = snapshot.clientInvoices.filter((i) => i.companyId === company?.id);
  const entries = snapshot.accountingEntries.filter((e) => e.companyId === company?.id);

  const totalIngresos = entries.filter((e) => e.entryType === 'INGRESO').reduce((s, e) => s + e.amountUsd, 0);
  const totalEgresos = entries.filter((e) => e.entryType === 'EGRESO').reduce((s, e) => s + e.amountUsd, 0);

  return (
    <div>
      <SectionHeader
        title="Finanzas, Facturación y Contabilidad"
        subtitle={`Cuentas por pagar con retenciones IVA SENIAT, cobranzas y libro contable de ${company?.shortName || '—'}`}
        actions={
          <button
            onClick={() => setNewEntryOpen(true)}
            className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
          >
            <Plus className="h-4 w-4" /> Nuevo Asiento
          </button>
        }
      />

      <div className="mb-5 grid gap-4 sm:grid-cols-3">
        <StatTile label="Ingresos Libro" value={formatUsd(totalIngresos)} tone="emerald" />
        <StatTile label="Egresos Libro" value={formatUsd(totalEgresos)} tone="crimson" />
        <StatTile
          label="Balance Neto"
          value={formatUsd(totalIngresos - totalEgresos)}
          helper={formatBs(totalIngresos - totalEgresos, bcv)}
        />
      </div>

      <TabPills
        active={tab}
        onChange={(id) => setTab(id as typeof tab)}
        tabs={[
          { id: 'payables', label: 'Cuentas por Pagar', count: payables.length },
          { id: 'receivables', label: 'Cuentas por Cobrar', count: receivables.length },
          { id: 'ledger', label: 'Libro Contable', count: entries.length },
        ]}
      />

      {tab === 'payables' &&
        (payables.length === 0 ? (
          <EmptyState title="Sin facturas de proveedores" subtitle="Las facturas registradas en Android o PC aparecen aquí en vivo." />
        ) : (
          <div className="space-y-2.5">
            {payables.map((inv) => (
              <div key={inv.id} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono font-bold">{inv.invoiceNumber}</span>
                    <StatusBadge label={inv.status} tone={inv.status === 'PAGADA' ? 'emerald' : inv.status === 'ANULADA' ? 'crimson' : 'amber'} />
                  </div>
                  <div className="mt-1 font-semibold">{inv.supplierName}</div>
                  <div className="text-kalpe-inkMuted">
                    Vence: {inv.dueDate} · Retención IVA ({inv.withholdingPercent}%): {formatUsd(inv.withholdingUsd)}
                  </div>
                </div>
                <div className="flex items-center gap-3">
                  <div className="text-right font-mono">
                    <div className="font-bold">Neto: {formatUsd(inv.netPayableUsd)}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">Pagado: {formatUsd(inv.paidUsd)}</div>
                  </div>
                  {(inv.status === 'PENDIENTE' || inv.status === 'ABONADA') && (role === 'GERENCIA' || role === 'ADMINISTRACION') && (
                    <button
                      onClick={() => {
                        setPayTarget(inv);
                        setPayAmount(String(Math.max(0, Number((inv.netPayableUsd - inv.paidUsd).toFixed(2)))));
                        setPayRef('');
                      }}
                      className="flex items-center gap-1 rounded-xl bg-kalpe-primary px-3 py-2 font-bold text-kalpe-primaryInk"
                    >
                      <CreditCard className="h-3.5 w-3.5" /> Pagar
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        ))}

      {tab === 'receivables' &&
        (receivables.length === 0 ? (
          <EmptyState title="Sin facturas a clientes" subtitle="Registra facturas emitidas a clientes para controlar cobranzas." />
        ) : (
          <div className="space-y-2.5">
            {receivables.map((inv) => (
              <div key={inv.id} className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="font-mono font-bold">{inv.invoiceNumber}</div>
                  <div className="font-semibold">{inv.clientName}</div>
                  <div className="text-kalpe-inkMuted">Emisión: {inv.issueDate}</div>
                </div>
                <div className="text-right">
                  <div className="font-mono font-bold">{formatUsd(inv.totalUsd)}</div>
                  <StatusBadge label={inv.status} tone={inv.status === 'COBRADA' ? 'emerald' : 'primary'} />
                </div>
              </div>
            ))}
          </div>
        ))}

      {tab === 'ledger' && (
        <div className="space-y-2">
          {entries.map((e) => (
            <div key={e.id} className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface px-4 py-3 text-xs">
              <div>
                <div className="font-semibold">{e.concept}</div>
                <div className="text-kalpe-inkMuted">{e.entryDate} · {e.category} · {e.paymentMethod || 'Transferencia'}</div>
              </div>
              <div className={`font-mono font-bold ${e.entryType === 'INGRESO' ? 'text-kalpe-emerald' : 'text-kalpe-crimson'}`}>
                {e.entryType === 'INGRESO' ? '+' : '-'}{formatUsd(e.amountUsd)}
              </div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={Boolean(payTarget)} title={`Registrar pago: ${payTarget?.invoiceNumber || ''}`} onClose={() => setPayTarget(null)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!payTarget || !snapshot.workspace) return;
            await registerVendorInvoicePayment(db, snapshot.workspace.id, user, role, payTarget, parseFloat(payAmount) || 0, payRef);
            setPayTarget(null);
            onNotify('Pago registrado en Cuentas por Pagar.');
          }}
          className="space-y-3 text-xs"
        >
          <input type="number" step="0.01" required value={payAmount} onChange={(e) => setPayAmount(e.target.value)} placeholder="Monto USD" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono" />
          <input required value={payRef} onChange={(e) => setPayRef(e.target.value)} placeholder="Referencia bancaria / comprobante" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setPayTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Registrar pago</button>
          </div>
        </form>
      </ModalDialog>

      <ModalDialog open={newEntryOpen} title="Nuevo Asiento Contable" onClose={() => setNewEntryOpen(false)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!company || !snapshot.workspace) return;
            await createGenericWorkspaceRecord(db, snapshot.workspace.id, 'accounting_entries', 'acc', {
              userId: user.uid,
              companyId: company.id,
              entryDate: todayIso(),
              entryType,
              category,
              concept: concept.trim(),
              documentRef: '',
              paymentMethod: 'TRANSFERENCIA',
              amountUsd: Math.max(0.01, parseFloat(amount) || 0.01),
              bcvRate: bcv,
              linkedServiceId: '',
              notes: '',
            });
            setNewEntryOpen(false);
            setConcept('');
            setAmount('');
            onNotify('Asiento guardado en el Libro Contable.');
          }}
          className="space-y-3 text-xs"
        >
          <select value={entryType} onChange={(e) => setEntryType(e.target.value as 'INGRESO' | 'EGRESO')} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2">
            <option value="INGRESO">Ingreso</option>
            <option value="EGRESO">Egreso</option>
          </select>
          <input required value={category} onChange={(e) => setCategory(e.target.value)} placeholder="Categoría" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input required value={concept} onChange={(e) => setConcept(e.target.value)} placeholder="Concepto *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input type="number" step="0.01" required value={amount} onChange={(e) => setAmount(e.target.value)} placeholder="Monto USD *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono" />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setNewEntryOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar asiento</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};

export const OperationsModule: React.FC<ModuleProps> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const [tab, setTab] = useState<'supervisions' | 'special'>('supervisions');
  const [open, setOpen] = useState(false);
  const [clientName, setClientName] = useState('');
  const [leaderName, setLeaderName] = useState('');
  const [detail, setDetail] = useState('');

  const supervisions = snapshot.supervisions.filter((s) => s.companyId === company?.id);
  const specials = snapshot.specialServices.filter((s) => s.companyId === company?.id);

  return (
    <div>
      <SectionHeader
        title="Operaciones y Servicios Especiales"
        subtitle={`Supervisión diaria y órdenes especiales de ${company?.shortName || '—'}`}
        actions={
          <button onClick={() => setOpen(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
            <Plus className="h-4 w-4" /> Nuevo Registro
          </button>
        }
      />
      <TabPills
        active={tab}
        onChange={(id) => setTab(id as typeof tab)}
        tabs={[
          { id: 'supervisions', label: 'Supervisión Diaria', count: supervisions.length },
          { id: 'special', label: 'Servicios Especiales', count: specials.length },
        ]}
      />
      {tab === 'supervisions' ? (
        supervisions.length === 0 ? (
          <EmptyState title="Sin reportes de supervisión" subtitle="Registra el control diario de presencia y conformidad por sede." />
        ) : (
          <div className="space-y-2.5">
            {supervisions.map((s) => (
              <div key={s.id} className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="font-bold">{s.clientName}</div>
                  <div className="text-kalpe-inkMuted">Líder: {s.leaderName} · {s.reportDate} · {s.presentOperators}/{s.assignedOperators} operarios</div>
                </div>
                <StatusBadge label={s.serviceStatus} tone={s.serviceStatus === 'CONFORME' ? 'emerald' : 'amber'} />
              </div>
            ))}
          </div>
        )
      ) : specials.length === 0 ? (
        <EmptyState title="Sin servicios especiales" subtitle="Crea órdenes de servicio eventuales con presupuesto y seguimiento." />
      ) : (
        <div className="space-y-2.5">
          {specials.map((s) => (
            <div key={s.id} className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div>
                <div className="font-mono font-bold text-kalpe-primary">{s.serviceCode}</div>
                <div className="font-bold">{s.clientName} — {s.serviceDescription}</div>
                <div className="text-kalpe-inkMuted">{s.scheduledDate} · Supervisor: {s.supervisorName || '—'}</div>
              </div>
              <div className="text-right">
                <div className="font-mono font-bold">{formatUsd(s.billedAmountUsd || s.estimatedCostUsd)}</div>
                <StatusBadge label={s.status} tone="primary" />
              </div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={open} title={tab === 'supervisions' ? 'Registrar Supervisión' : 'Nuevo Servicio Especial'} onClose={() => setOpen(false)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!company || !snapshot.workspace) return;
            if (tab === 'supervisions') {
              await createGenericWorkspaceRecord(db, snapshot.workspace.id, 'operation_supervisions', 'sup', {
                userId: user.uid,
                companyId: company.id,
                leaderName: leaderName.trim(),
                leaderPhone: '',
                clientId: '',
                clientName: clientName.trim(),
                reportDate: todayIso(),
                shift: 'DIURNO',
                assignedOperators: 1,
                presentOperators: 1,
                serviceStatus: 'CONFORME',
                checklistSummary: detail.trim(),
                incidents: '',
                actionsTaken: '',
              });
            } else {
              await createGenericWorkspaceRecord(db, snapshot.workspace.id, 'special_services', 'srv', {
                userId: user.uid,
                companyId: company.id,
                serviceCode: `SE-${Date.now().toString().slice(-5)}`,
                clientName: clientName.trim(),
                siteLocation: '',
                serviceDescription: detail.trim(),
                scheduledDate: todayIso(),
                supervisorName: leaderName.trim(),
                estimatedCostUsd: 0,
                billedAmountUsd: 0,
                status: 'PROGRAMADO',
                notes: '',
              });
            }
            setOpen(false);
            setClientName('');
            setLeaderName('');
            setDetail('');
            onNotify('Registro operativo guardado.');
          }}
          className="space-y-3 text-xs"
        >
          <input required value={clientName} onChange={(e) => setClientName(e.target.value)} placeholder="Cliente / Sede *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input required value={leaderName} onChange={(e) => setLeaderName(e.target.value)} placeholder="Líder / Supervisor *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input required value={detail} onChange={(e) => setDetail(e.target.value)} placeholder="Resumen / Descripción *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};

export const TransportModule: React.FC<ModuleProps> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const trips = snapshot.transportTrips.filter((t) => t.companyId === company?.id);
  const [open, setOpen] = useState(false);
  const [driverName, setDriverName] = useState('');
  const [vehicleName, setVehicleName] = useState('');
  const [destinationName, setDestinationName] = useState('');
  const [mapsUrl, setMapsUrl] = useState('');

  const advanceStatus = async (trip: TransportTrip) => {
    if (!snapshot.workspace) return;
    const flow: TransportTrip['status'][] = ['PROGRAMADO', 'EN_RUTA', 'LLEGO', 'RETORNANDO', 'COMPLETADO'];
    const idx = flow.indexOf(trip.status);
    const next = idx >= 0 && idx < flow.length - 1 ? flow[idx + 1] : 'COMPLETADO';
    await updateGenericWorkspaceRecord(db, snapshot.workspace.id, 'transport_trips', trip.id, { status: next });
    onNotify(`Viaje ${trip.tripCode} actualizado a ${next}.`);
  };

  return (
    <div>
      <SectionHeader
        title="Transporte y Rutas (Maps)"
        subtitle="Despachos de flota, estados en ruta y apertura directa en Google Maps"
        actions={
          <button onClick={() => setOpen(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
            <Plus className="h-4 w-4" /> Programar Viaje
          </button>
        }
      />
      {trips.length === 0 ? (
        <EmptyState title="Sin viajes programados" subtitle="Crea rutas para choferes con enlace directo a Google Maps." />
      ) : (
        <div className="space-y-3">
          {trips.map((t) => {
            const url =
              t.destinationMapsUrl ||
              `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(t.destinationAddress || t.destinationName)}`;
            return (
              <div key={t.id} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono font-bold text-kalpe-primary">{t.tripCode}</span>
                    <StatusBadge label={t.status} tone={t.status === 'COMPLETADO' ? 'emerald' : t.status === 'CANCELADO' ? 'crimson' : 'amber'} />
                  </div>
                  <div className="mt-1 font-bold">{t.destinationName}</div>
                  <div className="text-kalpe-inkMuted">Chofer: {t.driverName} · Vehículo: {t.vehicleName} {t.vehiclePlate}</div>
                </div>
                <div className="flex items-center gap-2">
                  <a
                    href={url}
                    target="_blank"
                    rel="noreferrer"
                    className="flex items-center gap-1 rounded-xl border border-kalpe-border px-3 py-2 font-semibold hover:border-kalpe-primary"
                  >
                    <ExternalLink className="h-3.5 w-3.5" /> Abrir Maps
                  </a>
                  {t.status !== 'COMPLETADO' && t.status !== 'CANCELADO' && (
                    <button
                      onClick={() => void advanceStatus(t)}
                      className="rounded-xl bg-kalpe-primary px-3 py-2 font-bold text-kalpe-primaryInk"
                    >
                      Avanzar estado
                    </button>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      <ModalDialog open={open} title="Programar Viaje" onClose={() => setOpen(false)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!company || !snapshot.workspace) return;
            await createGenericWorkspaceRecord(db, snapshot.workspace.id, 'transport_trips', 'trp', {
              userId: user.uid,
              companyId: company.id,
              tripCode: `TR-${Date.now().toString().slice(-5)}`,
              driverName: driverName.trim(),
              vehicleName: vehicleName.trim(),
              vehiclePlate: '',
              originName: company.warehouseName || 'Almacén Principal',
              originAddress: company.fiscalAddress || '',
              originLat: 10.4806,
              originLng: -66.9036,
              destinationName: destinationName.trim(),
              destinationAddress: destinationName.trim(),
              destinationMapsUrl: mapsUrl.trim(),
              destinationLat: 10.4806,
              destinationLng: -66.9036,
              purpose: 'Despacho operativo',
              tripDate: todayIso(),
              departureTime: '',
              arrivalTime: '',
              returnTime: '',
              distanceKm: 0,
              status: 'PROGRAMADO',
              notes: '',
            });
            setOpen(false);
            setDriverName('');
            setVehicleName('');
            setDestinationName('');
            setMapsUrl('');
            onNotify('Viaje programado y sincronizado.');
          }}
          className="space-y-3 text-xs"
        >
          <input required value={driverName} onChange={(e) => setDriverName(e.target.value)} placeholder="Chofer *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input required value={vehicleName} onChange={(e) => setVehicleName(e.target.value)} placeholder="Vehículo / Placa *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input required value={destinationName} onChange={(e) => setDestinationName(e.target.value)} placeholder="Destino *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input value={mapsUrl} onChange={(e) => setMapsUrl(e.target.value)} placeholder="URL de Google Maps (opcional)" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar viaje</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};

export const MachineryModule: React.FC<ModuleProps> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const assets = snapshot.machineryAssets.filter((m) => m.companyId === company?.id);
  const tasks = snapshot.maintenanceTasks.filter((t) => t.companyId === company?.id);
  const [tab, setTab] = useState<'fleet' | 'tasks'>('fleet');
  const [open, setOpen] = useState(false);
  const [code, setCode] = useState('');
  const [desc, setDesc] = useState('');
  const [location, setLocation] = useState('');

  return (
    <div>
      <SectionHeader
        title="Maquinaria y Mantenimiento"
        subtitle={`Flota de equipos industriales y mantenimientos de ${company?.shortName || '—'}`}
        actions={
          <button onClick={() => setOpen(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
            <Plus className="h-4 w-4" /> Nuevo Equipo
          </button>
        }
      />
      <TabPills
        active={tab}
        onChange={(id) => setTab(id as typeof tab)}
        tabs={[
          { id: 'fleet', label: 'Flota de Equipos', count: assets.length },
          { id: 'tasks', label: 'Mantenimientos', count: tasks.length },
        ]}
      />
      {tab === 'fleet' ? (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {assets.map((a) => (
            <div key={a.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div className="flex items-center justify-between">
                <span className="font-mono font-bold text-kalpe-primary">{a.code}</span>
                <StatusBadge label={a.status} tone={a.status === 'OPERATIVA' ? 'emerald' : 'amber'} />
              </div>
              <div className="mt-1.5 text-sm font-bold">{a.description}</div>
              <div className="mt-1 text-kalpe-inkMuted">Ubicación: {a.currentLocation}</div>
            </div>
          ))}
        </div>
      ) : (
        <div className="space-y-2.5">
          {tasks.map((t) => (
            <div key={t.id} className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div>
                <div className="font-bold">{t.assetCode} — {t.assetDescription}</div>
                <div className="text-kalpe-inkMuted">Técnico: {t.technicianName} · {t.scheduledDate} · {t.frequency}</div>
              </div>
              <div className="flex items-center gap-2">
                <StatusBadge label={t.status} tone={t.status === 'EJECUTADA' ? 'emerald' : 'amber'} />
                {t.status === 'PENDIENTE' && (
                  <button
                    onClick={async () => {
                      if (!snapshot.workspace) return;
                      await updateGenericWorkspaceRecord(db, snapshot.workspace.id, 'maintenance_tasks', t.id, { status: 'EJECUTADA' });
                      onNotify('Mantenimiento marcado como ejecutado.');
                    }}
                    className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 font-bold text-white"
                  >
                    <CheckCircle2 className="inline h-3.5 w-3.5" /> Listo
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={open} title="Registrar Maquinaria" onClose={() => setOpen(false)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!company || !snapshot.workspace) return;
            await createGenericWorkspaceRecord(db, snapshot.workspace.id, 'machinery_assets', 'maq', {
              userId: user.uid,
              companyId: company.id,
              code: code.trim().toUpperCase(),
              previousCode: '',
              category: 'EQUIPOS',
              description: desc.trim(),
              model: '',
              quantity: 1,
              currentLocation: location.trim() || company.warehouseName,
              status: 'OPERATIVA',
              observations: '',
            });
            setOpen(false);
            setCode('');
            setDesc('');
            setLocation('');
            onNotify('Equipo registrado en flota.');
          }}
          className="space-y-3 text-xs"
        >
          <input required value={code} onChange={(e) => setCode(e.target.value)} placeholder="Código (ej. MAQ-001) *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono uppercase" />
          <input required value={desc} onChange={(e) => setDesc(e.target.value)} placeholder="Descripción *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input value={location} onChange={(e) => setLocation(e.target.value)} placeholder="Ubicación actual" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
