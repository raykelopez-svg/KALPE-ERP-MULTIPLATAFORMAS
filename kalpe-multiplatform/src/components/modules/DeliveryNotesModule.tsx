import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Ban,
  Download,
  Edit3,
  Eye,
  Plus,
  Printer,
  Trash2,
} from 'lucide-react';
import type { DeliveryNote, ErpRole, ErpSnapshot, Product } from '../../lib/types';
import {
  issueDeliveryNote,
  updateDeliveryNote,
  voidDeliveryNote,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
  formatBs,
  formatQty,
  formatTimestamp,
  formatUsd,
  normalizeSearch,
  printDeliveryNoteDocument,
} from '../../lib/formatters';
import {
  EmptyState,
  Field,
  ModalDialog,
  SearchFilterBar,
  SectionHeader,
  StatTile,
  StatusBadge,
  inputCls,
} from '../UiPrimitives';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const DeliveryNotesModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;
  const wsId = snapshot.workspace?.id || '';

  const [search, setSearch] = useState('');
  const [typeFilter, setTypeFilter] = useState<'TODOS' | 'ENTREGA' | 'RETORNO'>('TODOS');
  const [statusFilter, setStatusFilter] = useState<'TODOS' | 'EMITIDA' | 'ANULADA'>('TODOS');
  const [scopeFilter, setScopeFilter] = useState<string>('TODOS');
  const [dispatchFilter, setDispatchFilter] = useState<string>('TODOS');

  const [createOpen, setCreateOpen] = useState(false);
  const [detailNote, setDetailNote] = useState<DeliveryNote | null>(null);
  const [editNote, setEditNote] = useState<DeliveryNote | null>(null);
  const [voidTarget, setVoidTarget] = useState<DeliveryNote | null>(null);
  const [voidReason, setVoidReason] = useState('');
  const [busy, setBusy] = useState(false);

  // Create form
  const [noteType, setNoteType] = useState<'ENTREGA' | 'RETORNO'>('ENTREGA');
  const [noteScope, setNoteScope] = useState<'MATERIALES' | 'EPP_UNIFORMES' | 'MIXTO'>('MATERIALES');
  const [serviceType, setServiceType] = useState<'FIJO' | 'SERVICIO_NO_FIJO' | 'SERVICIO_ESPECIAL'>('FIJO');
  const [clientId, setClientId] = useState('');
  const [customClientName, setCustomClientName] = useState('');
  const [receiverName, setReceiverName] = useState('');
  const [carrierName, setCarrierName] = useState('');
  const [notesText, setNotesText] = useState('');
  const [skuSearch, setSkuSearch] = useState('');
  const [cart, setCart] = useState<Array<{ product: Product; quantity: number }>>([]);

  // Edit form
  const [editReceiver, setEditReceiver] = useState('');
  const [editCarrier, setEditCarrier] = useState('');
  const [editDispatch, setEditDispatch] = useState<DeliveryNote['dispatchStatus']>('SIN_DESPACHO');
  const [editNotes, setEditNotes] = useState('');

  const companyProducts = useMemo(
    () => snapshot.products.filter((p) => p.companyId === cid),
    [snapshot.products, cid]
  );
  const companyClients = useMemo(
    () => snapshot.clients.filter((c) => c.companyId === cid),
    [snapshot.clients, cid]
  );
  const companyNotes = useMemo(
    () => snapshot.deliveryNotes.filter((n) => n.companyId === cid),
    [snapshot.deliveryNotes, cid]
  );

  const filteredNotes = useMemo(() => {
    const q = normalizeSearch(search);
    return companyNotes.filter((n) => {
      if (typeFilter !== 'TODOS' && (n.noteType || 'ENTREGA') !== typeFilter) return false;
      if (statusFilter !== 'TODOS' && n.status !== statusFilter) return false;
      if (scopeFilter !== 'TODOS' && (n.noteScope || 'MATERIALES') !== scopeFilter) return false;
      if (dispatchFilter !== 'TODOS' && (n.dispatchStatus || 'SIN_DESPACHO') !== dispatchFilter) return false;
      if (!q) return true;
      const hay = normalizeSearch(
        `${n.controlNumber} ${n.clientName} ${n.receiverName} ${n.carrierName} ${n.dispatcherName} ${n.notes}`
      );
      return hay.includes(q);
    });
  }, [companyNotes, search, typeFilter, statusFilter, scopeFilter, dispatchFilter]);

  const pickerProducts = useMemo(() => {
    const q = normalizeSearch(skuSearch);
    return companyProducts
      .filter((p) => !q || normalizeSearch(`${p.sku} ${p.description} ${p.category}`).includes(q))
      .slice(0, 30);
  }, [companyProducts, skuSearch]);

  const stats = useMemo(() => {
    const issued = companyNotes.filter((n) => n.status === 'EMITIDA');
    const returns = companyNotes.filter((n) => n.noteType === 'RETORNO' && n.status === 'EMITIDA');
    const voided = companyNotes.filter((n) => n.status === 'ANULADA');
    const totalUsd = issued.reduce((s, n) => s + n.totalUsd, 0);
    return { issued: issued.length, returns: returns.length, voided: voided.length, totalUsd };
  }, [companyNotes]);

  const addToCart = (product: Product) => {
    setCart((prev) => {
      const idx = prev.findIndex((i) => i.product.id === product.id);
      if (idx >= 0) {
        const next = [...prev];
        next[idx] = { ...next[idx], quantity: next[idx].quantity + 1 };
        return next;
      }
      return [...prev, { product, quantity: 1 }];
    });
  };

  const handleIssue = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !wsId) return;
    if (cart.length === 0) {
      onNotify('Agrega al menos un producto a la nota.', 'error');
      return;
    }
    const chosenClient = companyClients.find((c) => c.id === clientId);
    const finalClientName = chosenClient?.name || customClientName.trim();
    if (!finalClientName) {
      onNotify('Selecciona o escribe el cliente / sede.', 'error');
      return;
    }
    setBusy(true);
    try {
      const code = await issueDeliveryNote(db, wsId, user, role, company, bcvRate, {
        clientId: chosenClient?.id || '',
        clientName: finalClientName,
        receiverName,
        carrierName,
        notes: notesText,
        noteType,
        noteScope,
        serviceType,
        items: cart,
      });
      onNotify(`Nota ${code} emitida correctamente.`);
      setCreateOpen(false);
      setCart([]);
      setReceiverName('');
      setCarrierName('');
      setNotesText('');
      setCustomClientName('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error al emitir nota', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openEdit = (n: DeliveryNote) => {
    setEditNote(n);
    setEditReceiver(n.receiverName || '');
    setEditCarrier(n.carrierName || '');
    setEditDispatch(n.dispatchStatus || 'SIN_DESPACHO');
    setEditNotes(n.notes || '');
  };

  const saveEdit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editNote || !wsId) return;
    setBusy(true);
    try {
      await updateDeliveryNote(db, wsId, user, role, editNote, {
        receiverName: editReceiver.trim(),
        carrierName: editCarrier.trim(),
        dispatchStatus: editDispatch,
        notes: editNotes.trim(),
      });
      onNotify(`Nota ${editNote.controlNumber} actualizada.`);
      setEditNote(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error actualizando nota', 'error');
    } finally {
      setBusy(false);
    }
  };

  const confirmVoid = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!voidTarget || !wsId) return;
    setBusy(true);
    try {
      await voidDeliveryNote(db, wsId, user, role, voidTarget, companyProducts, voidReason || 'Anulada desde escritorio');
      onNotify(`Nota ${voidTarget.controlNumber} anulada y stock revertido en Kardex.`);
      setVoidTarget(null);
      setVoidReason('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error anulando nota', 'error');
    } finally {
      setBusy(false);
    }
  };

  const exportCsv = () => {
    exportRowsToCsv(
      `notas_entrega_${company?.shortName || 'kalpe'}.csv`,
      ['Control', 'Tipo', 'Alcance', 'Servicio', 'Cliente', 'Receptor', 'Transporte', 'Estado', 'Despacho', 'Total USD', 'BCV'],
      filteredNotes.map((n) => [
        n.controlNumber,
        n.noteType || 'ENTREGA',
        n.noteScope || 'MATERIALES',
        n.serviceType || 'FIJO',
        n.clientName,
        n.receiverName,
        n.carrierName,
        n.status,
        n.dispatchStatus || 'SIN_DESPACHO',
        n.totalUsd.toFixed(2),
        (n.bcvRateAtIssue || bcvRate).toFixed(2),
      ])
    );
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Notas de Entrega y Retornos"
        subtitle={`Control correlativo estricto para ${company?.name || ''} · Reverso automático en Kardex`}
        actions={
          <>
            <button
              type="button"
              onClick={exportCsv}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold hover:border-kalpe-primary"
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button
              type="button"
              onClick={() => setCreateOpen(true)}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> Emitir Nota
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Notas Emitidas" value={String(stats.issued)} tone="emerald" />
        <StatTile label="Retornos Activos" value={String(stats.returns)} tone="primary" />
        <StatTile label="Anuladas" value={String(stats.voided)} tone={stats.voided > 0 ? 'crimson' : 'default'} />
        <StatTile label="Valor Emitido" value={formatUsd(stats.totalUsd)} helper={formatBs(stats.totalUsd, bcvRate)} />
      </div>

      <SearchFilterBar
        search={search}
        onSearchChange={setSearch}
        placeholder="Buscar por control, cliente, receptor, transporte..."
        resultCount={filteredNotes.length}
      >
        <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value as 'TODOS' | 'ENTREGA' | 'RETORNO')} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Tipo: Todos</option>
          <option value="ENTREGA">Entregas</option>
          <option value="RETORNO">Retornos</option>
        </select>
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value as 'TODOS' | 'EMITIDA' | 'ANULADA')} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Estado: Todos</option>
          <option value="EMITIDA">Emitidas</option>
          <option value="ANULADA">Anuladas</option>
        </select>
        <select value={scopeFilter} onChange={(e) => setScopeFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Alcance: Todos</option>
          <option value="MATERIALES">Materiales</option>
          <option value="EPP_UNIFORMES">EPP / Uniformes</option>
          <option value="MIXTO">Mixto</option>
        </select>
        <select value={dispatchFilter} onChange={(e) => setDispatchFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Despacho: Todos</option>
          <option value="SIN_DESPACHO">Sin despacho</option>
          <option value="PROGRAMADA">Programada</option>
          <option value="EN_RUTA">En ruta</option>
          <option value="ENTREGADA">Entregada</option>
          <option value="REPROGRAMAR">Reprogramar</option>
        </select>
      </SearchFilterBar>

      {filteredNotes.length === 0 ? (
        <EmptyState
          title="Sin notas para los filtros actuales"
          subtitle="Ajusta los filtros o emite una nueva nota de entrega o retorno."
        />
      ) : (
        <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] font-bold uppercase tracking-wider text-kalpe-inkMuted">
              <tr>
                <th className="px-4 py-3">Control</th>
                <th className="px-4 py-3">Cliente / Sede</th>
                <th className="px-4 py-3">Receptor</th>
                <th className="px-4 py-3">Alcance / Despacho</th>
                <th className="px-4 py-3 text-right">Total USD</th>
                <th className="px-4 py-3">Estado</th>
                <th className="px-4 py-3 text-right">Acciones</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-kalpe-border">
              {filteredNotes.map((n) => (
                <tr key={n.id} className="hover:bg-kalpe-surfaceAlt/40">
                  <td className="px-4 py-3">
                    <div className="font-mono font-bold text-kalpe-ink">{n.controlNumber}</div>
                    <div className="text-[10px] text-kalpe-inkMuted">
                      {n.noteType || 'ENTREGA'} · {n.items.length} ítems
                    </div>
                  </td>
                  <td className="px-4 py-3 font-semibold">{n.clientName}</td>
                  <td className="px-4 py-3 text-kalpe-inkMuted">{n.receiverName || '—'}</td>
                  <td className="px-4 py-3">
                    <div className="text-[11px]">{n.noteScope || 'MATERIALES'}</div>
                    <div className="font-mono text-[10px] text-kalpe-inkMuted">{n.dispatchStatus || 'SIN_DESPACHO'}</div>
                  </td>
                  <td className="px-4 py-3 text-right">
                    <div className="font-mono font-bold">{formatUsd(n.totalUsd)}</div>
                    <div className="font-mono text-[10px] text-kalpe-inkMuted">
                      {formatBs(n.totalUsd, n.bcvRateAtIssue || bcvRate)}
                    </div>
                  </td>
                  <td className="px-4 py-3">
                    <StatusBadge label={n.status} tone={n.status === 'ANULADA' ? 'crimson' : 'emerald'} />
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex items-center justify-end gap-1.5">
                      <button
                        type="button"
                        onClick={() => setDetailNote(n)}
                        className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary"
                        title="Ver detalle"
                      >
                        <Eye className="h-3.5 w-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() => openEdit(n)}
                        className="rounded-lg border border-kalpe-border p-1.5 hover:border-kalpe-primary"
                        title="Editar nota / despacho"
                      >
                        <Edit3 className="h-3.5 w-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() => printDeliveryNoteDocument(n, company, bcvRate)}
                        className="rounded-lg border border-kalpe-border px-2 py-1.5 text-[11px] font-bold hover:border-kalpe-primary"
                        title="Imprimir PDF"
                      >
                        <Printer className="inline h-3.5 w-3.5" />
                      </button>
                      {n.status === 'EMITIDA' && (
                        <button
                          type="button"
                          onClick={() => {
                            setVoidTarget(n);
                            setVoidReason('');
                          }}
                          className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson hover:bg-kalpe-crimson-soft"
                          title="Anular y revertir stock"
                        >
                          <Ban className="h-3.5 w-3.5" />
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

      {/* Detail Modal */}
      <ModalDialog
        open={Boolean(detailNote)}
        title={`Detalle ${detailNote?.controlNumber || ''}`}
        subtitle={`${detailNote?.clientName || ''} · ${formatTimestamp(detailNote?.createdAt)}`}
        size="lg"
        onClose={() => setDetailNote(null)}
      >
        {detailNote && (
          <div className="space-y-4 text-xs">
            <div className="grid gap-2 rounded-xl border border-kalpe-border bg-kalpe-bg/50 p-3 sm:grid-cols-3">
              <div><span className="text-kalpe-inkMuted">Tipo:</span> <strong>{detailNote.noteType || 'ENTREGA'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Alcance:</span> <strong>{detailNote.noteScope || 'MATERIALES'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Servicio:</span> <strong>{detailNote.serviceType || 'FIJO'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Recibe:</span> <strong>{detailNote.receiverName || '—'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Despacha:</span> <strong>{detailNote.dispatcherName || '—'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Transporte:</span> <strong>{detailNote.carrierName || '—'}</strong></div>
              <div><span className="text-kalpe-inkMuted">Despacho:</span> <strong>{detailNote.dispatchStatus || 'SIN_DESPACHO'}</strong></div>
              <div><span className="text-kalpe-inkMuted">BCV:</span> <strong>Bs. {(detailNote.bcvRateAtIssue || bcvRate).toFixed(2)}</strong></div>
              <div><StatusBadge label={detailNote.status} tone={detailNote.status === 'ANULADA' ? 'crimson' : 'emerald'} /></div>
            </div>
            {detailNote.notes && (
              <div className="rounded-xl border border-kalpe-border p-3">
                <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Observaciones</div>
                <p className="mt-1">{detailNote.notes}</p>
              </div>
            )}
            {detailNote.voidReason && (
              <div className="rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson-soft p-3 text-kalpe-crimson">
                <strong>Motivo de anulación:</strong> {detailNote.voidReason}
              </div>
            )}
            <div className="overflow-x-auto rounded-xl border border-kalpe-border">
              <table className="w-full text-left text-xs">
                <thead className="bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                  <tr>
                    <th className="px-3 py-2">SKU</th>
                    <th className="px-3 py-2">Descripción</th>
                    <th className="px-3 py-2 text-right">Cantidad</th>
                    <th className="px-3 py-2 text-right">Costo Unit.</th>
                    <th className="px-3 py-2 text-right">Subtotal</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-kalpe-border">
                  {detailNote.items.map((it, idx) => (
                    <tr key={`${it.productId}_${idx}`}>
                      <td className="px-3 py-2 font-mono">{it.sku}</td>
                      <td className="px-3 py-2">{it.description}</td>
                      <td className="px-3 py-2 text-right font-mono">{formatQty(it.quantity)} {it.uom}</td>
                      <td className="px-3 py-2 text-right font-mono">{formatUsd(it.unitCostUsd)}</td>
                      <td className="px-3 py-2 text-right font-mono font-bold">{formatUsd(it.quantity * it.unitCostUsd)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="flex items-center justify-between pt-2">
              <button
                type="button"
                onClick={() => printDeliveryNoteDocument(detailNote, company, bcvRate)}
                className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk"
              >
                <Printer className="h-3.5 w-3.5" /> Imprimir PDF Corporativo
              </button>
              <div className="text-right">
                <div className="font-mono text-base font-bold">{formatUsd(detailNote.totalUsd)}</div>
                <div className="font-mono text-[11px] text-kalpe-inkMuted">
                  {formatBs(detailNote.totalUsd, detailNote.bcvRateAtIssue || bcvRate)}
                </div>
              </div>
            </div>
          </div>
        )}
      </ModalDialog>

      {/* Edit Modal */}
      <ModalDialog open={Boolean(editNote)} title={`Editar ${editNote?.controlNumber || ''}`} size="sm" onClose={() => setEditNote(null)}>
        <form onSubmit={saveEdit} className="space-y-3">
          <Field label="Receptor">
            <input value={editReceiver} onChange={(e) => setEditReceiver(e.target.value)} className={inputCls} />
          </Field>
          <Field label="Transporte / Chofer">
            <input value={editCarrier} onChange={(e) => setEditCarrier(e.target.value)} className={inputCls} />
          </Field>
          <Field label="Estado de despacho">
            <select
              value={editDispatch || 'SIN_DESPACHO'}
              onChange={(e) => setEditDispatch(e.target.value as DeliveryNote['dispatchStatus'])}
              className={inputCls}
            >
              <option value="SIN_DESPACHO">Sin despacho</option>
              <option value="PROGRAMADA">Programada</option>
              <option value="EN_RUTA">En ruta</option>
              <option value="ENTREGADA">Entregada</option>
              <option value="REPROGRAMAR">Reprogramar</option>
            </select>
          </Field>
          <Field label="Observaciones">
            <textarea rows={3} value={editNotes} onChange={(e) => setEditNotes(e.target.value)} className={inputCls} />
          </Field>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setEditNote(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">
              {busy ? 'Guardando...' : 'Guardar cambios'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Void Modal */}
      <ModalDialog open={Boolean(voidTarget)} title={`Anular ${voidTarget?.controlNumber || ''}`} size="sm" onClose={() => setVoidTarget(null)}>
        <form onSubmit={confirmVoid} className="space-y-3">
          <p className="text-xs text-kalpe-inkMuted">
            Al anular esta nota, el sistema revertirá automáticamente las cantidades en el inventario y registrará el movimiento en Kardex.
          </p>
          <Field label="Motivo de anulación *">
            <input required value={voidReason} onChange={(e) => setVoidReason(e.target.value)} placeholder="Ej: Error en cantidades o devolución total" className={inputCls} />
          </Field>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setVoidTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-crimson px-4 py-2 text-xs font-bold text-white">
              {busy ? 'Anulando...' : 'Confirmar anulación'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Create Note Modal */}
      <ModalDialog open={createOpen} title={`Emitir Nota — ${company?.shortName || ''}`} size="xl" onClose={() => setCreateOpen(false)}>
        <form onSubmit={handleIssue} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Tipo de documento">
              <select value={noteType} onChange={(e) => setNoteType(e.target.value as 'ENTREGA' | 'RETORNO')} className={inputCls}>
                <option value="ENTREGA">Nota de Entrega (Salida)</option>
                <option value="RETORNO">Nota de Retorno (Entrada)</option>
              </select>
            </Field>
            <Field label="Alcance">
              <select value={noteScope} onChange={(e) => setNoteScope(e.target.value as 'MATERIALES' | 'EPP_UNIFORMES' | 'MIXTO')} className={inputCls}>
                <option value="MATERIALES">Materiales / Insumos</option>
                <option value="EPP_UNIFORMES">EPP y Uniformes</option>
                <option value="MIXTO">Mixto</option>
              </select>
            </Field>
            <Field label="Tipo de servicio">
              <select value={serviceType} onChange={(e) => setServiceType(e.target.value as 'FIJO' | 'SERVICIO_NO_FIJO' | 'SERVICIO_ESPECIAL')} className={inputCls}>
                <option value="FIJO">Servicio Fijo</option>
                <option value="SERVICIO_NO_FIJO">No Fijo / Eventual</option>
                <option value="SERVICIO_ESPECIAL">Servicio Especial</option>
              </select>
            </Field>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cliente / Sede registrada">
              <select value={clientId} onChange={(e) => setClientId(e.target.value)} className={inputCls}>
                <option value="">-- Seleccionar o escribir abajo --</option>
                {companyClients.map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </select>
            </Field>
            <Field label="O nombre libre de cliente / sede">
              <input value={customClientName} onChange={(e) => setCustomClientName(e.target.value)} placeholder="Solo si no está en la lista" className={inputCls} />
            </Field>
            <Field label="Persona que recibe">
              <input required value={receiverName} onChange={(e) => setReceiverName(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Transporte / Chofer">
              <input value={carrierName} onChange={(e) => setCarrierName(e.target.value)} placeholder="Opcional" className={inputCls} />
            </Field>
          </div>

          <div className="grid gap-4 lg:grid-cols-2">
            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <div className="text-xs font-bold">Agregar productos ({companyProducts.length} SKUs)</div>
              <input value={skuSearch} onChange={(e) => setSkuSearch(e.target.value)} placeholder="Buscar SKU o descripción..." className={inputCls} />
              <div className="max-h-56 space-y-1 overflow-y-auto">
                {pickerProducts.map((p) => (
                  <button
                    key={p.id}
                    type="button"
                    onClick={() => addToCart(p)}
                    className="flex w-full items-center justify-between rounded-lg border border-kalpe-border bg-kalpe-bg/40 px-2.5 py-1.5 text-left text-[11px] hover:border-kalpe-primary"
                  >
                    <div className="min-w-0 pr-2">
                      <div className="truncate font-semibold">{p.description}</div>
                      <div className="font-mono text-[10px] text-kalpe-inkMuted">
                        {p.sku} · Stock: {formatQty(p.currentStock)} {p.uom}
                      </div>
                    </div>
                    <span className="shrink-0 font-mono font-bold text-kalpe-primary">+ Agregar</span>
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
              <div className="flex items-center justify-between text-xs font-bold">
                <span>Líneas en la nota ({cart.length})</span>
                <span className="font-mono text-kalpe-emerald">
                  {formatUsd(cart.reduce((s, c) => s + c.quantity * c.product.averageCostUsd, 0))}
                </span>
              </div>
              {cart.length === 0 ? (
                <p className="py-8 text-center text-xs text-kalpe-inkMuted">Haz clic en los productos de la izquierda para agregarlos.</p>
              ) : (
                <div className="max-h-56 space-y-2 overflow-y-auto">
                  {cart.map((c, idx) => (
                    <div key={c.product.id} className="flex items-center gap-2 rounded-lg border border-kalpe-border bg-kalpe-bg/40 p-2 text-xs">
                      <div className="min-w-0 flex-1">
                        <div className="truncate font-semibold">{c.product.description}</div>
                        <div className="font-mono text-[10px] text-kalpe-inkMuted">{c.product.sku} · {formatUsd(c.product.averageCostUsd)}</div>
                      </div>
                      <input
                        type="number"
                        step="0.01"
                        min="0.01"
                        value={c.quantity}
                        onChange={(e) => {
                          const qty = parseFloat(e.target.value) || 0;
                          setCart((prev) => prev.map((it, i) => (i === idx ? { ...it, quantity: qty } : it)));
                        }}
                        className="w-20 rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-right font-mono text-xs"
                      />
                      <button
                        type="button"
                        onClick={() => setCart((prev) => prev.filter((_, i) => i !== idx))}
                        className="rounded-lg p-1 text-kalpe-crimson hover:bg-kalpe-crimson-soft"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>

          <Field label="Observaciones">
            <input value={notesText} onChange={(e) => setNotesText(e.target.value)} className={inputCls} />
          </Field>

          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCreateOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-bold text-kalpe-primaryInk">
              {busy ? 'Emitiendo...' : 'Emitir y descontar Kardex'}
            </button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
