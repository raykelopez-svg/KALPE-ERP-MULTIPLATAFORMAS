import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Plus,
  Printer,
  Download,
  CheckCircle2,
  XCircle,
  PackageCheck,
  QrCode,
  ArrowUpDown,
  Lock,
  Ban,
} from 'lucide-react';
import type { Company, DeliveryNote, ErpModuleId, ErpRole, ErpSnapshot, Product } from '../lib/types';
import {
  adjustProductStock,
  createClientSite,
  createCompany,
  createProduct,
  createPurchaseRequest,
  createSupplier,
  decidePurchaseRequest,
  issueDeliveryNote,
  receivePurchaseRequest,
  voidDeliveryNote,
} from '../lib/erpService';
import {
  belongsToCompanyInviteCode,
  exportRowsToCsv,
  formatBs,
  formatQty,
  formatTimestamp,
  formatUsd,
  printDeliveryNoteDocument,
} from '../lib/formatters';
import { EmptyState, ModalDialog, SectionHeader, StatTile, StatusBadge, TabPills } from './UiPrimitives';

interface CoreProps {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNavigate: (mod: ErpModuleId) => void;
  onRequestSwitchCompany: (company: Company) => Promise<void>;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const DashboardModule: React.FC<CoreProps> = ({ snapshot, onNavigate }) => {
  const company = snapshot.activeCompany;
  const bcv = snapshot.settings?.bcvRate || 45;
  const products = snapshot.products.filter((p) => p.companyId === company?.id);
  const notes = snapshot.deliveryNotes.filter((n) => n.companyId === company?.id);
  const purchases = snapshot.purchaseRequests.filter((p) => p.companyId === company?.id);
  const payables = snapshot.vendorInvoices.filter((i) => i.companyId === company?.id && i.status !== 'PAGADA' && i.status !== 'ANULADA');
  const inventoryValue = products.reduce((acc, p) => acc + p.currentStock * p.averageCostUsd, 0);
  const pendingPayablesUsd = payables.reduce((acc, i) => acc + Math.max(0, i.netPayableUsd - i.paidUsd), 0);
  const lowStock = products.filter((p) => p.currentStock <= p.minStock);

  return (
    <div className="space-y-6">
      <SectionHeader
        title={`Panel Ejecutivo — ${company?.name || 'Sin empresa'}`}
        subtitle={`RIF ${company?.rif || '—'} · Almacén: ${company?.warehouseName || 'Principal'} · Sincronización en vivo con Android`}
        actions={
          <div className="flex gap-2">
            <button
              onClick={() => onNavigate('deliveries')}
              className="rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              Nueva Nota de Entrega
            </button>
            <button
              onClick={() => onNavigate('purchases')}
              className="rounded-xl border border-kalpe-border bg-kalpe-surface px-3.5 py-2 text-xs font-bold"
            >
              Nueva Compra
            </button>
          </div>
        }
      />

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatTile
          label="Valor Inventario"
          value={formatUsd(inventoryValue)}
          helper={`${products.length} productos · ${formatBs(inventoryValue, bcv)}`}
        />
        <StatTile
          label="Stock en Alerta"
          value={String(lowStock.length)}
          helper="Productos en o bajo mínimo"
          tone={lowStock.length > 0 ? 'crimson' : 'emerald'}
        />
        <StatTile
          label="Compras Pendientes"
          value={String(purchases.filter((p) => p.status === 'PENDIENTE').length)}
          helper={`${purchases.length} solicitudes registradas`}
          tone="amber"
        />
        <StatTile
          label="Cuentas por Pagar"
          value={formatUsd(pendingPayablesUsd)}
          helper={`${payables.length} facturas abiertas`}
          tone={pendingPayablesUsd > 0 ? 'amber' : 'emerald'}
        />
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="text-sm font-bold">Últimas Notas de Entrega</h3>
            <button onClick={() => onNavigate('deliveries')} className="text-xs font-semibold text-kalpe-primary">
              Ver todas
            </button>
          </div>
          {notes.length === 0 ? (
            <p className="text-xs text-kalpe-inkMuted">No hay notas emitidas en esta empresa.</p>
          ) : (
            <div className="space-y-2">
              {notes.slice(0, 5).map((n) => (
                <div
                  key={n.id}
                  className="flex items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-bg/50 px-3.5 py-2.5 text-xs"
                >
                  <div>
                    <div className="font-mono font-bold">{n.controlNumber}</div>
                    <div className="text-kalpe-inkMuted">{n.clientName}</div>
                  </div>
                  <div className="text-right">
                    <div className="font-mono font-bold tabular-nums">{formatUsd(n.totalUsd)}</div>
                    <StatusBadge label={n.status} tone={n.status === 'ANULADA' ? 'crimson' : 'emerald'} />
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="text-sm font-bold">Alertas de Reposición</h3>
            <button onClick={() => onNavigate('catalogs')} className="text-xs font-semibold text-kalpe-primary">
              Ir a inventario
            </button>
          </div>
          {lowStock.length === 0 ? (
            <p className="text-xs text-kalpe-emerald">Todo el catálogo tiene stock saludable.</p>
          ) : (
            <div className="space-y-2">
              {lowStock.slice(0, 5).map((p) => (
                <div
                  key={p.id}
                  className="flex items-center justify-between rounded-xl border border-kalpe-crimson/30 bg-kalpe-crimson-soft/50 px-3.5 py-2.5 text-xs"
                >
                  <div>
                    <div className="font-semibold">{p.description}</div>
                    <div className="font-mono text-[11px] text-kalpe-inkMuted">{p.sku}</div>
                  </div>
                  <div className="text-right font-mono font-bold text-kalpe-crimson">
                    {formatQty(p.currentStock)} / mín {formatQty(p.minStock)} {p.uom}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};

export const DeliveryNotesModule: React.FC<CoreProps> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const bcv = snapshot.settings?.bcvRate || 45;
  const notes = snapshot.deliveryNotes.filter((n) => n.companyId === company?.id);
  const products = snapshot.products.filter((p) => p.companyId === company?.id);
  const clients = snapshot.clients.filter((c) => c.companyId === company?.id);

  const [createOpen, setCreateOpen] = useState(false);
  const [voidTarget, setVoidTarget] = useState<DeliveryNote | null>(null);
  const [voidReason, setVoidReason] = useState('');
  const [clientId, setClientId] = useState('');
  const [receiverName, setReceiverName] = useState('');
  const [carrierName, setCarrierName] = useState('');
  const [noteType, setNoteType] = useState<'ENTREGA' | 'RETORNO'>('ENTREGA');
  const [notesText, setNotesText] = useState('');
  const [selectedProductId, setSelectedProductId] = useState('');
  const [qty, setQty] = useState('1');
  const [cart, setCart] = useState<Array<{ product: Product; quantity: number }>>([]);
  const [busy, setBusy] = useState(false);

  const addLine = () => {
    const prod = products.find((p) => p.id === selectedProductId);
    const num = parseFloat(qty);
    if (!prod || !Number.isFinite(num) || num <= 0) return;
    setCart((prev) => [...prev, { product: prod, quantity: num }]);
    setQty('1');
  };

  const handleIssue = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !snapshot.workspace) return;
    const client = clients.find((c) => c.id === clientId);
    if (!client || cart.length === 0 || receiverName.trim().length < 2) {
      onNotify('Selecciona cliente, receptor y al menos un producto.', 'error');
      return;
    }
    setBusy(true);
    try {
      const code = await issueDeliveryNote(db, snapshot.workspace.id, user, role, company, bcv, {
        clientId: client.id,
        clientName: client.name,
        receiverName,
        carrierName,
        notes: notesText,
        noteType,
        items: cart,
      });
      setCreateOpen(false);
      setCart([]);
      setReceiverName('');
      setNotesText('');
      onNotify(`Nota ${code} emitida y descontada en Kardex.`);
    } catch (err: unknown) {
      onNotify(err instanceof Error ? err.message : 'Error al emitir nota.', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleVoid = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!voidTarget || !snapshot.workspace || voidReason.trim().length < 3) return;
    setBusy(true);
    try {
      await voidDeliveryNote(db, snapshot.workspace.id, user, role, voidTarget, products, voidReason);
      setVoidTarget(null);
      setVoidReason('');
      onNotify(`Nota ${voidTarget.controlNumber} anulada con reverso en inventario.`);
    } catch (err: unknown) {
      onNotify(err instanceof Error ? err.message : 'No tienes permiso o no se pudo anular.', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <SectionHeader
        title="Notas de Entrega y Retornos"
        subtitle={`Empresa activa: ${company?.name || '—'} · Impresión corporativa PDF y reverso controlado`}
        actions={
          <>
            <button
              onClick={() =>
                exportRowsToCsv(
                  `notas_${company?.shortName || 'kalpe'}.csv`,
                  ['Control', 'Tipo', 'Cliente', 'Receptor', 'Total USD', 'Estado'],
                  notes.map((n) => [n.controlNumber, n.noteType || 'ENTREGA', n.clientName, n.receiverName, n.totalUsd, n.status])
                )
              }
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-semibold"
            >
              <Download className="h-4 w-4" />
              CSV
            </button>
            <button
              onClick={() => setCreateOpen(true)}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-4 w-4" />
              Emitir Nota
            </button>
          </>
        }
      />

      {notes.length === 0 ? (
        <EmptyState title="Sin notas de entrega" subtitle="Emite la primera nota para descontar existencias y generar el comprobante PDF." />
      ) : (
        <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[11px] uppercase text-kalpe-inkMuted">
              <tr>
                <th className="px-4 py-3">Control</th>
                <th className="px-4 py-3">Cliente / Sede</th>
                <th className="px-4 py-3">Receptor</th>
                <th className="px-4 py-3 text-right">Total USD</th>
                <th className="px-4 py-3">Estado</th>
                <th className="px-4 py-3 text-right">Acciones</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-kalpe-border">
              {notes.map((n) => (
                <tr key={n.id} className="hover:bg-kalpe-surfaceAlt/40">
                  <td className="px-4 py-3 font-mono font-bold">
                    {n.controlNumber}
                    <div className="text-[10px] font-normal text-kalpe-inkMuted">{n.noteType || 'ENTREGA'}</div>
                  </td>
                  <td className="px-4 py-3 font-semibold">{n.clientName}</td>
                  <td className="px-4 py-3 text-kalpe-inkMuted">{n.receiverName}</td>
                  <td className="px-4 py-3 text-right font-mono font-bold tabular-nums">
                    {formatUsd(n.totalUsd)}
                    <div className="text-[10px] font-normal text-kalpe-inkMuted">
                      {formatBs(n.totalUsd, n.bcvRateAtIssue || bcv)}
                    </div>
                  </td>
                  <td className="px-4 py-3">
                    <StatusBadge label={n.status} tone={n.status === 'ANULADA' ? 'crimson' : 'emerald'} />
                  </td>
                  <td className="px-4 py-3 text-right">
                    <div className="inline-flex gap-1.5">
                      <button
                        onClick={() => printDeliveryNoteDocument(n, company, bcv)}
                        className="rounded-lg border border-kalpe-border px-2.5 py-1.5 text-[11px] font-semibold hover:border-kalpe-primary"
                        title="Imprimir PDF"
                      >
                        <Printer className="inline h-3.5 w-3.5" /> PDF
                      </button>
                      {n.status === 'EMITIDA' && (role === 'GERENCIA' || role === 'ADMINISTRACION') && (
                        <button
                          onClick={() => setVoidTarget(n)}
                          className="rounded-lg border border-kalpe-crimson/40 px-2.5 py-1.5 text-[11px] font-semibold text-kalpe-crimson hover:bg-kalpe-crimson-soft"
                        >
                          <Ban className="inline h-3.5 w-3.5" /> Anular
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <ModalDialog open={createOpen} title="Emitir Nota de Entrega / Retorno" onClose={() => setCreateOpen(false)}>
        <form onSubmit={handleIssue} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label className="mb-1 block font-semibold text-kalpe-inkMuted">Tipo</label>
              <select
                value={noteType}
                onChange={(e) => setNoteType(e.target.value as 'ENTREGA' | 'RETORNO')}
                className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
              >
                <option value="ENTREGA">Entrega (descuenta stock)</option>
                <option value="RETORNO">Retorno (reingresa stock)</option>
              </select>
            </div>
            <div>
              <label className="mb-1 block font-semibold text-kalpe-inkMuted">Cliente / Sede *</label>
              <select
                required
                value={clientId}
                onChange={(e) => setClientId(e.target.value)}
                className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
              >
                <option value="">Selecciona cliente...</option>
                {clients.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="mb-1 block font-semibold text-kalpe-inkMuted">Quien recibe *</label>
              <input
                required
                value={receiverName}
                onChange={(e) => setReceiverName(e.target.value)}
                className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
              />
            </div>
            <div>
              <label className="mb-1 block font-semibold text-kalpe-inkMuted">Transporte / Chofer</label>
              <input
                value={carrierName}
                onChange={(e) => setCarrierName(e.target.value)}
                className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
              />
            </div>
          </div>

          <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
            <div className="mb-2 font-bold">Agregar renglones</div>
            <div className="flex gap-2">
              <select
                value={selectedProductId}
                onChange={(e) => setSelectedProductId(e.target.value)}
                className="flex-1 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2"
              >
                <option value="">Producto...</option>
                {products.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.sku} — {p.description} (Stock: {formatQty(p.currentStock)})
                  </option>
                ))}
              </select>
              <input
                type="number"
                step="0.01"
                value={qty}
                onChange={(e) => setQty(e.target.value)}
                className="w-20 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-2 font-mono"
              />
              <button
                type="button"
                onClick={addLine}
                className="rounded-xl bg-kalpe-secondary px-3 py-2 font-bold text-white"
              >
                +
              </button>
            </div>
            {cart.length > 0 && (
              <ul className="mt-2 space-y-1">
                {cart.map((item, idx) => (
                  <li key={idx} className="flex justify-between rounded-lg bg-kalpe-surface px-2.5 py-1.5">
                    <span>
                      {item.product.sku} · {item.product.description}
                    </span>
                    <span className="font-mono font-bold">
                      {formatQty(item.quantity)} {item.product.uom}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </div>

          <input
            value={notesText}
            onChange={(e) => setNotesText(e.target.value)}
            placeholder="Observaciones adicionales..."
            className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
          />

          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCreateOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">
              Cancelar
            </button>
            <button
              type="submit"
              disabled={busy || cart.length === 0}
              className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk disabled:opacity-50"
            >
              {busy ? 'Emitiendo...' : 'Emitir Nota'}
            </button>
          </div>
        </form>
      </ModalDialog>

      <ModalDialog open={Boolean(voidTarget)} title={`Anular ${voidTarget?.controlNumber || ''}`} onClose={() => setVoidTarget(null)}>
        <form onSubmit={handleVoid} className="space-y-3 text-xs">
          <p className="text-kalpe-inkMuted">
            Al anular esta nota, las cantidades se revertirán automáticamente al inventario con un movimiento en Kardex.
          </p>
          <input
            required
            minLength={3}
            value={voidReason}
            onChange={(e) => setVoidReason(e.target.value)}
            placeholder="Motivo de anulación (obligatorio)..."
            className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
          />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setVoidTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2">
              Cancelar
            </button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-crimson px-4 py-2 font-bold text-white">
              Confirmar anulación
            </button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};

export const PurchasesModule: React.FC<CoreProps> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const requests = snapshot.purchaseRequests.filter((r) => r.companyId === company?.id);
  const products = snapshot.products.filter((p) => p.companyId === company?.id);
  const [open, setOpen] = useState(false);
  const [title, setTitle] = useState('');
  const [supplierId, setSupplierId] = useState('');
  const [urgency, setUrgency] = useState<'BAJA' | 'MEDIA' | 'ALTA' | 'CRITICA'>('MEDIA');
  const [justification, setJustification] = useState('');
  const [productId, setProductId] = useState('');
  const [qty, setQty] = useState('1');
  const [unitCost, setUnitCost] = useState('0');
  const [busy, setBusy] = useState(false);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !snapshot.workspace) return;
    const prod = products.find((p) => p.id === productId);
    const sup = snapshot.suppliers.find((s) => s.id === supplierId);
    if (!prod || !title.trim()) {
      onNotify('Completa título y producto.', 'error');
      return;
    }
    setBusy(true);
    try {
      const code = await createPurchaseRequest(db, snapshot.workspace.id, user, role, company, {
        title,
        supplierId: sup?.id || '',
        supplierName: sup?.name || 'Por asignar',
        urgency,
        justification,
        items: [
          {
            productId: prod.id,
            sku: prod.sku,
            description: prod.description,
            uom: prod.uom,
            quantity: Math.max(1, parseFloat(qty) || 1),
            unitCostUsd: Math.max(0, parseFloat(unitCost) || prod.averageCostUsd),
            ivaPercent: prod.ivaPercent,
          },
        ],
      });
      setOpen(false);
      setTitle('');
      setJustification('');
      onNotify(`Solicitud ${code} creada con cálculo IVA y retención SENIAT.`);
    } catch (err: unknown) {
      onNotify(err instanceof Error ? err.message : 'Error creando solicitud.', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <SectionHeader
        title="Compras, Cotizador y Aprobaciones"
        subtitle={`Retención SENIAT activa: ${company?.withholdingAgent ? `${company.withholdingPercent}%` : 'No aplica'} · Flujo Gerencia → Almacén`}
        actions={
          <button
            onClick={() => setOpen(true)}
            className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
          >
            <Plus className="h-4 w-4" />
            Nueva Solicitud OC
          </button>
        }
      />

      {requests.length === 0 ? (
        <EmptyState title="Sin órdenes de compra" subtitle="Crea una solicitud de compra para enviar a aprobación de Gerencia." />
      ) : (
        <div className="space-y-3">
          {requests.map((r) => (
            <div key={r.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono text-xs font-bold text-kalpe-primary">{r.requestCode}</span>
                    <StatusBadge
                      label={r.status}
                      tone={
                        r.status === 'RECIBIDA'
                          ? 'emerald'
                          : r.status === 'APROBADA'
                            ? 'primary'
                            : r.status === 'RECHAZADA'
                              ? 'crimson'
                              : 'amber'
                      }
                    />
                    <StatusBadge label={r.urgency} tone={r.urgency === 'CRITICA' ? 'crimson' : 'neutral'} />
                  </div>
                  <h3 className="mt-1 text-sm font-bold">{r.title}</h3>
                  <p className="text-xs text-kalpe-inkMuted">
                    Proveedor: {r.supplierName || 'Por definir'} · Solicita: {r.requesterName}
                  </p>
                </div>
                <div className="text-right font-mono">
                  <div className="text-base font-bold tabular-nums">{formatUsd(r.totalUsd)}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">
                    Sub {formatUsd(r.subtotalUsd)} · IVA {formatUsd(r.ivaUsd)} · Ret -{formatUsd(r.withholdingUsd)}
                  </div>
                </div>
              </div>
              <div className="mt-3 flex flex-wrap justify-end gap-2 border-t border-kalpe-border pt-3">
                {r.status === 'PENDIENTE' && role === 'GERENCIA' && (
                  <>
                    <button
                      onClick={async () => {
                        if (!snapshot.workspace) return;
                        await decidePurchaseRequest(db, snapshot.workspace.id, user, role, r, 'APROBADA', 'Aprobada desde escritorio');
                        onNotify(`OC ${r.requestCode} aprobada.`);
                      }}
                      className="flex items-center gap-1 rounded-xl bg-kalpe-emerald px-3 py-1.5 text-xs font-bold text-white"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" /> Aprobar
                    </button>
                    <button
                      onClick={async () => {
                        if (!snapshot.workspace) return;
                        await decidePurchaseRequest(db, snapshot.workspace.id, user, role, r, 'RECHAZADA', 'Rechazada por Gerencia');
                        onNotify(`OC ${r.requestCode} rechazada.`);
                      }}
                      className="flex items-center gap-1 rounded-xl bg-kalpe-crimson px-3 py-1.5 text-xs font-bold text-white"
                    >
                      <XCircle className="h-3.5 w-3.5" /> Rechazar
                    </button>
                  </>
                )}
                {r.status === 'APROBADA' && (
                  <button
                    onClick={async () => {
                      if (!snapshot.workspace) return;
                      await receivePurchaseRequest(db, snapshot.workspace.id, user, role, r, products);
                      onNotify(`Mercancía de ${r.requestCode} recibida en inventario y Kardex.`);
                    }}
                    className="flex items-center gap-1 rounded-xl bg-kalpe-primary px-3 py-1.5 text-xs font-bold text-kalpe-primaryInk"
                  >
                    <PackageCheck className="h-3.5 w-3.5" /> Recibir en Almacén
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={open} title="Nueva Solicitud de Compra" onClose={() => setOpen(false)}>
        <form onSubmit={handleCreate} className="space-y-3 text-xs">
          <input
            required
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="Título de la compra *"
            className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
          />
          <div className="grid gap-3 sm:grid-cols-2">
            <select
              value={supplierId}
              onChange={(e) => setSupplierId(e.target.value)}
              className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
            >
              <option value="">Proveedor (opcional)...</option>
              {snapshot.suppliers.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
            <select
              value={urgency}
              onChange={(e) => setUrgency(e.target.value as 'BAJA' | 'MEDIA' | 'ALTA' | 'CRITICA')}
              className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
            >
              <option value="BAJA">Urgencia Baja</option>
              <option value="MEDIA">Urgencia Media</option>
              <option value="ALTA">Urgencia Alta</option>
              <option value="CRITICA">Urgencia Crítica</option>
            </select>
          </div>
          <select
            required
            value={productId}
            onChange={(e) => {
              setProductId(e.target.value);
              const found = products.find((p) => p.id === e.target.value);
              if (found) setUnitCost(String(found.averageCostUsd));
            }}
            className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
          >
            <option value="">Selecciona producto del catálogo *</option>
            {products.map((p) => (
              <option key={p.id} value={p.id}>
                {p.sku} — {p.description}
              </option>
            ))}
          </select>
          <div className="grid gap-3 sm:grid-cols-2">
            <input
              type="number"
              step="0.01"
              value={qty}
              onChange={(e) => setQty(e.target.value)}
              placeholder="Cantidad"
              className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono"
            />
            <input
              type="number"
              step="0.01"
              value={unitCost}
              onChange={(e) => setUnitCost(e.target.value)}
              placeholder="Costo unitario USD"
              className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono"
            />
          </div>
          <input
            value={justification}
            onChange={(e) => setJustification(e.target.value)}
            placeholder="Justificación..."
            className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
          />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">
              Cancelar
            </button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">
              {busy ? 'Guardando...' : 'Crear OC'}
            </button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};

export const CatalogsModule: React.FC<CoreProps> = ({
  db,
  user,
  role,
  snapshot,
  onNavigate,
  onRequestSwitchCompany,
  onNotify,
}) => {
  const company = snapshot.activeCompany;
  const [tab, setTab] = useState<'companies' | 'products' | 'clients' | 'suppliers' | 'kardex'>('products');
  const [modal, setModal] = useState<'company' | 'product' | 'client' | 'supplier' | null>(null);
  const [adjustTarget, setAdjustTarget] = useState<Product | null>(null);
  const [adjustDelta, setAdjustDelta] = useState('0');
  const [adjustReason, setAdjustReason] = useState('');
  const [form, setForm] = useState<Record<string, string>>({});

  const products = snapshot.products.filter((p) => p.companyId === company?.id);
  const clients = snapshot.clients.filter((c) => c.companyId === company?.id);
  const kardex = snapshot.kardex.filter((k) => k.companyId === company?.id);
  const activeCompanyCode = useMemo(
    () => snapshot.inviteCodes.find((c) => c.active && belongsToCompanyInviteCode(c, company)),
    [snapshot.inviteCodes, company]
  );

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!snapshot.workspace) return;
    try {
      if (modal === 'company') {
        await createCompany(db, snapshot.workspace.id, user, role, {
          name: form.name || '',
          shortName: form.shortName || '',
          rif: form.rif || '',
          fiscalAddress: form.fiscalAddress || '',
          warehouseName: form.warehouseName || 'Almacén Principal',
          withholdingPercent: (Number(form.withholdingPercent) as 0 | 75 | 100) || 75,
        });
        onNotify('Empresa creada correctamente.');
      } else if (modal === 'product' && company) {
        await createProduct(db, snapshot.workspace.id, user, company.id, role, {
          sku: form.sku || '',
          category: form.category || 'GENERAL',
          description: form.description || '',
          uom: form.uom || 'UND',
          ivaPercent: Number(form.ivaPercent) === 0 ? 0 : 16,
          averageCostUsd: parseFloat(form.cost || '0') || 0,
          minStock: parseFloat(form.minStock || '0') || 0,
          currentStock: parseFloat(form.stock || '0') || 0,
          specs: form.specs || '',
        });
        onNotify('Producto agregado al inventario.');
      } else if (modal === 'client' && company) {
        await createClientSite(db, snapshot.workspace.id, user, company.id, {
          name: form.name || '',
          address: form.address || '',
          contactName: form.contactName || '',
          contactPhone: form.contactPhone || '',
          dotationSummary: form.dotationSummary || '',
        });
        onNotify('Cliente / Sede creado.');
      } else if (modal === 'supplier') {
        await createSupplier(db, snapshot.workspace.id, user, {
          name: form.name || '',
          rif: form.rif || '',
          paymentTerms: form.paymentTerms || 'CONTADO',
          pricesIncludeIva: false,
          minOrderUsd: parseFloat(form.minOrder || '0') || 0,
          logisticsMode: 'DELIVERY_GRATIS',
          fixedFreightUsd: 0,
          corridor: form.corridor || '',
          phone: form.phone || '',
        });
        onNotify('Proveedor registrado.');
      }
      setModal(null);
      setForm({});
    } catch (err: unknown) {
      onNotify(err instanceof Error ? err.message : 'Error guardando registro.', 'error');
    }
  };

  return (
    <div>
      <SectionHeader
        title="Catálogos, Empresas y Kardex"
        subtitle={`Aislamiento estricto para ${company?.name || '—'}`}
        actions={
          tab !== 'kardex' ? (
            <button
              onClick={() => {
                setForm({});
                setModal(tab === 'companies' ? 'company' : tab === 'products' ? 'product' : tab === 'clients' ? 'client' : 'supplier');
              }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-4 w-4" />
              Nuevo registro
            </button>
          ) : (
            <button
              onClick={() =>
                exportRowsToCsv(
                  `kardex_${company?.shortName || 'kalpe'}.csv`,
                  ['Fecha', 'Tipo', 'SKU', 'Producto', 'Documento', 'Cantidad', 'Stock Final'],
                  kardex.map((k) => [
                    formatTimestamp(k.createdAt),
                    k.movementType,
                    k.productSku,
                    k.productName,
                    k.documentRef,
                    k.quantity,
                    k.resultingStock,
                  ])
                )
              }
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-semibold"
            >
              <Download className="h-4 w-4" /> Exportar Kardex CSV
            </button>
          )
        }
      />

      <TabPills
        active={tab}
        onChange={(id) => setTab(id as typeof tab)}
        tabs={[
          { id: 'products', label: 'Inventario', count: products.length },
          { id: 'companies', label: 'Empresas', count: snapshot.companies.length },
          { id: 'clients', label: 'Clientes / Sedes', count: clients.length },
          { id: 'suppliers', label: 'Proveedores', count: snapshot.suppliers.length },
          { id: 'kardex', label: 'Kardex', count: kardex.length },
        ]}
      />

      {tab === 'companies' && (
        <div className="space-y-4">
          {company && (
            <div className="rounded-2xl border-2 border-kalpe-primary bg-kalpe-surface p-5">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <StatusBadge label="EMPRESA ACTIVA" tone="primary" />
                  <h3 className="mt-2 text-lg font-bold">{company.name}</h3>
                  <p className="font-mono text-xs text-kalpe-inkMuted">
                    RIF {company.rif} · Almacén: {company.warehouseName} · Retención IVA: {company.withholdingPercent}%
                  </p>
                  <p className="mt-2 text-xs text-kalpe-inkMuted">
                    Código exclusivo activo:{' '}
                    <span className="font-mono font-bold text-kalpe-amber">
                      {activeCompanyCode?.code || 'Sin código generado aún'}
                    </span>
                  </p>
                </div>
                <button
                  onClick={() => onNavigate('team')}
                  className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
                >
                  <QrCode className="h-4 w-4" />
                  Código y QR de {company.shortName}
                </button>
              </div>
            </div>
          )}

          <div className="grid gap-3 sm:grid-cols-2">
            {snapshot.companies
              .filter((c) => c.id !== company?.id)
              .map((other) => (
                <div
                  key={other.id}
                  className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface/70 p-4"
                >
                  <div>
                    <div className="flex items-center gap-1.5 text-sm font-bold">
                      <Lock className="h-3.5 w-3.5 text-kalpe-inkMuted" />
                      {other.name}
                    </div>
                    <div className="font-mono text-[11px] text-kalpe-inkMuted">{other.rif}</div>
                  </div>
                  <button
                    onClick={() => {
                      if (window.confirm(`¿Seguro que deseas cambiar de ${company?.name} a ${other.name}?`)) {
                        void onRequestSwitchCompany(other);
                      }
                    }}
                    className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-xs font-semibold hover:border-kalpe-primary"
                  >
                    Cambiar aquí
                  </button>
                </div>
              ))}
          </div>
        </div>
      )}

      {tab === 'products' && (
        <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[11px] uppercase text-kalpe-inkMuted">
              <tr>
                <th className="px-4 py-3">SKU</th>
                <th className="px-4 py-3">Descripción</th>
                <th className="px-4 py-3 text-right">Stock</th>
                <th className="px-4 py-3 text-right">Costo USD</th>
                <th className="px-4 py-3 text-right">Ajuste</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-kalpe-border">
              {products.map((p) => (
                <tr key={p.id}>
                  <td className="px-4 py-3 font-mono font-bold">{p.sku}</td>
                  <td className="px-4 py-3">
                    <div className="font-semibold">{p.description}</div>
                    <div className="text-[10px] text-kalpe-inkMuted">{p.category}</div>
                  </td>
                  <td className={`px-4 py-3 text-right font-mono font-bold ${p.currentStock <= p.minStock ? 'text-kalpe-crimson' : ''}`}>
                    {formatQty(p.currentStock)} {p.uom}
                  </td>
                  <td className="px-4 py-3 text-right font-mono">{formatUsd(p.averageCostUsd)}</td>
                  <td className="px-4 py-3 text-right">
                    <button
                      onClick={() => {
                        setAdjustTarget(p);
                        setAdjustDelta('0');
                        setAdjustReason('');
                      }}
                      className="inline-flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1 text-[11px] font-semibold hover:border-kalpe-primary"
                    >
                      <ArrowUpDown className="h-3 w-3" /> Ajustar
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'clients' && (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {clients.map((c) => (
            <div key={c.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div className="text-sm font-bold">{c.name}</div>
              <div className="mt-1 text-kalpe-inkMuted">{c.address || 'Sin dirección'}</div>
              <div className="mt-2 font-mono text-[11px]">
                {c.contactName || '—'} · {c.contactPhone || '—'}
              </div>
            </div>
          ))}
        </div>
      )}

      {tab === 'suppliers' && (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {snapshot.suppliers.map((s) => (
            <div key={s.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div className="text-sm font-bold">{s.name}</div>
              <div className="font-mono text-[11px] text-kalpe-inkMuted">RIF {s.rif}</div>
              <div className="mt-2 text-kalpe-inkMuted">
                {s.paymentTerms} · {s.logisticsMode} · {s.phone || '—'}
              </div>
            </div>
          ))}
        </div>
      )}

      {tab === 'kardex' && (
        <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[11px] uppercase text-kalpe-inkMuted">
              <tr>
                <th className="px-4 py-3">Fecha</th>
                <th className="px-4 py-3">Movimiento</th>
                <th className="px-4 py-3">Producto</th>
                <th className="px-4 py-3">Ref</th>
                <th className="px-4 py-3 text-right">Cant.</th>
                <th className="px-4 py-3 text-right">Stock Final</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-kalpe-border">
              {kardex.slice(0, 60).map((k) => (
                <tr key={k.id}>
                  <td className="px-4 py-2.5 text-kalpe-inkMuted">{formatTimestamp(k.createdAt)}</td>
                  <td className="px-4 py-2.5">
                    <StatusBadge
                      label={k.movementType}
                      tone={k.movementType.includes('SALIDA') || k.movementType.includes('NEGATIVO') ? 'amber' : 'emerald'}
                    />
                  </td>
                  <td className="px-4 py-2.5">
                    <span className="font-mono font-bold">{k.productSku}</span> · {k.productName}
                  </td>
                  <td className="px-4 py-2.5 font-mono">{k.documentRef}</td>
                  <td className="px-4 py-2.5 text-right font-mono font-bold">{formatQty(k.quantity)}</td>
                  <td className="px-4 py-2.5 text-right font-mono">{formatQty(k.resultingStock)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <ModalDialog open={modal !== null} title="Nuevo registro de catálogo" onClose={() => setModal(null)}>
        <form onSubmit={handleSubmit} className="space-y-3 text-xs">
          {modal === 'company' && (
            <>
              <input required placeholder="Razón social *" onChange={(e) => setForm({ ...form, name: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
              <input required placeholder="Nombre corto / Siglas *" onChange={(e) => setForm({ ...form, shortName: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono uppercase" />
              <input required placeholder="RIF *" onChange={(e) => setForm({ ...form, rif: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono uppercase" />
              <input placeholder="Dirección fiscal" onChange={(e) => setForm({ ...form, fiscalAddress: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
            </>
          )}
          {modal === 'product' && (
            <>
              <input required placeholder="SKU *" onChange={(e) => setForm({ ...form, sku: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono uppercase" />
              <input required placeholder="Descripción *" onChange={(e) => setForm({ ...form, description: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
              <div className="grid grid-cols-2 gap-2">
                <input placeholder="Categoría (ej. LIMPIEZA)" onChange={(e) => setForm({ ...form, category: e.target.value })} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
                <input placeholder="Unidad (UND, LT, KG)" onChange={(e) => setForm({ ...form, uom: e.target.value })} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
                <input type="number" step="0.01" placeholder="Stock inicial" onChange={(e) => setForm({ ...form, stock: e.target.value })} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono" />
                <input type="number" step="0.01" placeholder="Stock mínimo" onChange={(e) => setForm({ ...form, minStock: e.target.value })} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono" />
                <input type="number" step="0.01" placeholder="Costo USD" onChange={(e) => setForm({ ...form, cost: e.target.value })} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono" />
              </div>
            </>
          )}
          {modal === 'client' && (
            <>
              <input required placeholder="Nombre del cliente / sede *" onChange={(e) => setForm({ ...form, name: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
              <input placeholder="Dirección" onChange={(e) => setForm({ ...form, address: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
              <input placeholder="Contacto" onChange={(e) => setForm({ ...form, contactName: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
              <input placeholder="Teléfono" onChange={(e) => setForm({ ...form, contactPhone: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
            </>
          )}
          {modal === 'supplier' && (
            <>
              <input required placeholder="Nombre del proveedor *" onChange={(e) => setForm({ ...form, name: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
              <input required placeholder="RIF *" onChange={(e) => setForm({ ...form, rif: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono uppercase" />
              <input placeholder="Condiciones de pago (CONTADO / 15 DIAS)" onChange={(e) => setForm({ ...form, paymentTerms: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
              <input placeholder="Teléfono" onChange={(e) => setForm({ ...form, phone: e.target.value })} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
            </>
          )}
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setModal(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      <ModalDialog open={Boolean(adjustTarget)} title={`Ajustar stock: ${adjustTarget?.sku || ''}`} onClose={() => setAdjustTarget(null)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!adjustTarget || !snapshot.workspace) return;
            const delta = parseFloat(adjustDelta);
            if (!Number.isFinite(delta) || delta === 0) return;
            await adjustProductStock(db, snapshot.workspace.id, user, role, adjustTarget, delta, adjustReason);
            setAdjustTarget(null);
            onNotify('Stock ajustado y registrado en Kardex.');
          }}
          className="space-y-3 text-xs"
        >
          <p className="text-kalpe-inkMuted">
            Usa números positivos (+10) para entradas o negativos (-5) para salidas. Stock actual:{' '}
            <strong className="font-mono text-kalpe-ink">{formatQty(adjustTarget?.currentStock || 0)}</strong>
          </p>
          <input
            type="number"
            step="0.01"
            required
            value={adjustDelta}
            onChange={(e) => setAdjustDelta(e.target.value)}
            className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono"
          />
          <input
            required
            value={adjustReason}
            onChange={(e) => setAdjustReason(e.target.value)}
            placeholder="Motivo del ajuste..."
            className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2"
          />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setAdjustTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Aplicar ajuste</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
