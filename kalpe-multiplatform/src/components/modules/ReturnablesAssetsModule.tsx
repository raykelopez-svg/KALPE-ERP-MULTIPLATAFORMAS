import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  AlertTriangle,
  Camera,
  CheckCircle2,
  PackageCheck,
  Plus,
  Printer,
  Refrigerator,
  Search,
  Wrench,
} from 'lucide-react';
import { formatUsd, todayIso } from '../../lib/formatters';
import { formatFirestoreError } from '../../lib/permissions';
import type { ErpRole, ErpSnapshot } from '../../lib/types';
import type { ComodatoAsset, ComodatoStatus, ContainerMovementType } from '../../types/distribution';
import {
  printReturnablesStatementDocument,
  recordContainerMovementAtomic,
  saveComodatoAssetRecord,
  scheduleComodatoMaintenanceRecord,
  uploadComodatoAuditPhoto,
} from '../../services/distributionService';
import {
  EmptyState,
  Field,
  ModalDialog,
  SectionHeader,
  StatTile,
  StatusBadge,
  TabPills,
  inputCls,
} from '../UiPrimitives';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const ReturnablesAssetsModule: React.FC<Props> = ({
  db,
  user,
  snapshot,
  onNotify,
}) => {
  const wsId = snapshot.workspace?.id || '';
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const today = todayIso();
  const currentMonth = today.slice(0, 7);
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [tab, setTab] = useState<'containers' | 'comodatos'>('containers');
  const [busy, setBusy] = useState(false);
  const [search, setSearch] = useState('');

  const clients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const accounts = useMemo(() => (snapshot.returnableContainers || []).filter((a) => a.companyId === cid), [snapshot.returnableContainers, cid]);
  const movements = useMemo(() => (snapshot.containerMovements || []).filter((m) => m.companyId === cid), [snapshot.containerMovements, cid]);
  const comodatos = useMemo(() => (snapshot.comodatoAssets || []).filter((a) => a.companyId === cid), [snapshot.comodatoAssets, cid]);
  const clientInvoices = useMemo(() => snapshot.clientInvoices.filter((i) => i.companyId === cid), [snapshot.clientInvoices, cid]);
  const salesOrders = useMemo(() => (snapshot.salesOrders || []).filter((o) => o.companyId === cid), [snapshot.salesOrders, cid]);

  // Container Movement Modal
  const [movModal, setMovModal] = useState(false);
  const [mClientId, setMClientId] = useState('');
  const [mSku, setMSku] = useState('CAJA-24');
  const [mName, setMName] = useState('Caja Plástica Retornable 24u');
  const [mType, setMType] = useState<ContainerMovementType>('ENTREGA_LLENO');
  const [mQty, setMQty] = useState('10');
  const [mDepUsd, setMDepUsd] = useState('4.50');
  const [mDocRef, setMDocRef] = useState('');
  const [mNotes, setMNotes] = useState('');

  // Comodato Modal
  const [comModal, setComModal] = useState(false);
  const [editCom, setEditCom] = useState<ComodatoAsset | null>(null);
  const [cCode, setCCode] = useState('');
  const [cName, setCName] = useState('');
  const [cSerial, setCSerial] = useState('');
  const [cClientId, setCClientId] = useState('');
  const [cInstalled, setCInstalled] = useState(today);
  const [cGoalUsd, setCGoalUsd] = useState('250');
  const [cStatus, setCStatus] = useState<ComodatoStatus>('INSTALADO');
  const [cPhotoUrl, setCPhotoUrl] = useState('');
  const [cNotes, setCNotes] = useState('');
  const [uploadingPhoto, setUploadingPhoto] = useState(false);

  const clientMonthlySales = useMemo(() => {
    const map: Record<string, number> = {};
    for (const inv of clientInvoices) {
      if (inv.status === 'ANULADA' || !(inv.issueDate || '').startsWith(currentMonth)) continue;
      const key = inv.clientName.trim().toLowerCase();
      map[key] = (map[key] || 0) + Number(inv.totalUsd || 0);
    }
    for (const ord of salesOrders) {
      if (ord.status === 'CANCELADO' || ord.status === 'RECHAZADO' || !(ord.deliveryDate || '').startsWith(currentMonth)) continue;
      const key = ord.clientName.trim().toLowerCase();
      map[key] = Math.max(map[key] || 0, Number(ord.totalUsd || 0));
    }
    return map;
  }, [clientInvoices, salesOrders, currentMonth]);

  const filteredAccounts = useMemo(() => {
    const q = search.trim().toLowerCase();
    return accounts.filter(
      (a) => !q || a.clientName.toLowerCase().includes(q) || a.containerSku.toLowerCase().includes(q) || a.containerName.toLowerCase().includes(q)
    );
  }, [accounts, search]);

  const filteredComodatos = useMemo(() => {
    const q = search.trim().toLowerCase();
    return comodatos.filter(
      (a) =>
        !q ||
        a.assetCode.toLowerCase().includes(q) ||
        a.assetName.toLowerCase().includes(q) ||
        (a.serialNumber || '').toLowerCase().includes(q) ||
        a.clientName.toLowerCase().includes(q)
    );
  }, [comodatos, search]);

  const totalDebtQty = useMemo(
    () => accounts.reduce((acc, a) => acc + Math.max(0, Number(a.balanceQty || 0)), 0),
    [accounts]
  );
  const totalGuaranteeUsd = useMemo(
    () => accounts.reduce((acc, a) => acc + Math.max(0, Number(a.balanceQty || 0)) * Number(a.unitDepositUsd || 0), 0),
    [accounts]
  );

  const openMovementModal = () => {
    setMClientId(clients[0]?.id || '');
    setMSku('CAJA-24');
    setMName('Caja Plástica Retornable 24u');
    setMType('ENTREGA_LLENO');
    setMQty('10');
    setMDepUsd('4.50');
    setMDocRef('');
    setMNotes('');
    setMovModal(true);
  };

  const handleSaveMovement = async (e: React.FormEvent) => {
    e.preventDefault();
    const client = clients.find((c) => c.id === mClientId);
    if (!wsId || !cid || !client) {
      onNotify('Selecciona un cliente válido.', 'error');
      return;
    }
    setBusy(true);
    try {
      const nextBal = await recordContainerMovementAtomic(db, wsId, user, cid, {
        client,
        containerSku: mSku,
        containerName: mName,
        movementType: mType,
        quantity: parseInt(mQty, 10) || 0,
        unitDepositUsd: parseFloat(mDepUsd) || 0,
        documentRef: mDocRef,
        notes: mNotes,
        bcvRate,
        existingAccounts: accounts,
      });
      onNotify(`Movimiento registrado. Nuevo saldo cliente: ${nextBal} envases.`);
      setMovModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error registrando movimiento de envases'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const openComodatoModal = (asset?: ComodatoAsset) => {
    setEditCom(asset || null);
    setCCode(asset?.assetCode || `COM-${String(comodatos.length + 1).padStart(3, '0')}`);
    setCName(asset?.assetName || 'Enfriador Vertical 2 Puertas');
    setCSerial(asset?.serialNumber || '');
    setCClientId(asset?.clientId || clients[0]?.id || '');
    setCInstalled(asset?.installedDate || today);
    setCGoalUsd(String(asset?.minMonthlyPurchaseUsd ?? 250));
    setCStatus((asset?.status as ComodatoStatus) || 'INSTALADO');
    setCPhotoUrl(asset?.photoAuditUrl || '');
    setCNotes(asset?.notes || '');
    setComModal(true);
  };

  const handlePhotoUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !wsId || !cid) return;
    setUploadingPhoto(true);
    try {
      const url = await uploadComodatoAuditPhoto(wsId, cid, cCode || 'comodato', file);
      setCPhotoUrl(url);
      onNotify('Foto de auditoría subida a Firebase Storage.');
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error subiendo foto'), 'error');
    } finally {
      setUploadingPhoto(false);
    }
  };

  const handleSaveComodato = async (e: React.FormEvent) => {
    e.preventDefault();
    const client = clients.find((c) => c.id === cClientId);
    if (!wsId || !cid || !client) {
      onNotify('Selecciona un cliente válido.', 'error');
      return;
    }
    setBusy(true);
    try {
      await saveComodatoAssetRecord(db, wsId, user, cid, {
        id: editCom?.id,
        assetCode: cCode,
        assetName: cName,
        serialNumber: cSerial,
        client,
        installedDate: cInstalled,
        minMonthlyPurchaseUsd: parseFloat(cGoalUsd) || 0,
        status: cStatus,
        lastAuditDate: today,
        photoAuditUrl: cPhotoUrl,
        notes: cNotes,
      });
      onNotify(editCom ? 'Comodato actualizado y auditado.' : 'Activo en comodato registrado.');
      setComModal(false);
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error guardando comodato'), 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-5">
      <SectionHeader
        title="Envases Retornables y Comodatos"
        subtitle="Kardex entero de envases por cliente con garantía contable y auditoría de neveras/dispensadores en comodato vs meta mensual."
        actions={
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={openMovementModal}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary bg-kalpe-primary-soft px-3 py-2 text-xs font-bold text-kalpe-primary"
            >
              <PackageCheck className="h-3.5 w-3.5" /> Mov. Envases
            </button>
            <button
              type="button"
              onClick={() => openComodatoModal()}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> Nuevo Comodato
            </button>
          </div>
        }
      />

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <StatTile label="Envases en Calle" value={`${totalDebtQty} und`} tone="amber" />
        <StatTile label="Garantía Retenida" value={formatUsd(totalGuaranteeUsd)} tone="emerald" />
        <StatTile label="Comodatos Activos" value={String(comodatos.filter((a) => a.status === 'INSTALADO').length)} tone="primary" />
        <StatTile label="Movimientos Kardex" value={String(movements.length)} tone="default" />
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2">
        <TabPills
          active={tab}
          onChange={(id) => setTab(id as typeof tab)}
          tabs={[
            { id: 'containers', label: 'Envases Retornables', count: accounts.length, icon: <PackageCheck className="h-3.5 w-3.5" /> },
            { id: 'comodatos', label: 'Equipos en Comodato', count: comodatos.length, icon: <Refrigerator className="h-3.5 w-3.5" /> },
          ]}
        />
        <div className="relative w-full sm:w-64">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-kalpe-inkMuted" />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Buscar cliente, SKU o código QR..."
            className="w-full rounded-xl border border-kalpe-border bg-kalpe-surface py-2 pl-9 pr-3 text-xs outline-none focus:border-kalpe-primary"
          />
        </div>
      </div>

      {tab === 'containers' && (
        <div className="space-y-4">
          {filteredAccounts.length === 0 ? (
            <EmptyState
              title="Sin cuentas de envases retornables"
              subtitle="Registra la primera entrega de envases llenos o cajas plásticas retornables para iniciar el Kardex por cliente."
            />
          ) : (
            <div className="grid gap-3 md:grid-cols-2">
              {filteredAccounts.map((acc) => {
                const clientObj = clients.find((c) => c.id === acc.clientId);
                return (
                  <div key={acc.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                    <div className="flex items-start justify-between gap-2">
                      <div>
                        <div className="flex items-center gap-2">
                          <span className="font-mono font-bold text-kalpe-primary">{acc.containerSku}</span>
                          <StatusBadge
                            label={`${acc.balanceQty} und`}
                            tone={acc.balanceQty >= 20 ? 'crimson' : acc.balanceQty > 0 ? 'amber' : 'emerald'}
                          />
                        </div>
                        <div className="mt-1 text-sm font-bold">{acc.clientName}</div>
                        <div className="text-[11px] text-kalpe-inkMuted">
                          {acc.containerName} · Depósito unitario: {formatUsd(acc.unitDepositUsd)}
                        </div>
                      </div>
                      {clientObj && (
                        <button
                          type="button"
                          onClick={() =>
                            printReturnablesStatementDocument(
                              company,
                              clientObj,
                              accounts.filter((a) => a.clientId === clientObj.id),
                              movements.filter((m) => m.clientId === clientObj.id),
                              comodatos.filter((c) => c.clientId === clientObj.id)
                            )
                          }
                          className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 font-bold hover:border-kalpe-primary"
                        >
                          <Printer className="h-3.5 w-3.5" /> Estado PDF
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}

          {movements.length > 0 && (
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4">
              <div className="mb-2 text-xs font-bold">Historial Inmutable de Envases ({movements.length})</div>
              <div className="max-h-64 space-y-1.5 overflow-y-auto text-[11px]">
                {movements.slice(0, 30).map((m) => (
                  <div key={m.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-kalpe-bg/60 px-3 py-2">
                    <div>
                      <span className="font-mono font-bold text-kalpe-primary">{m.movementType}</span> ·{' '}
                      <strong>{m.clientName}</strong> ({m.containerSku})
                      {m.documentRef ? ` · Ref: ${m.documentRef}` : ''}
                    </div>
                    <span className="font-mono font-bold">
                      {m.movementType === 'ENTREGA_LLENO' ? '+' : '-'}{m.quantity} und ({formatUsd(m.totalDepositUsd)})
                    </span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}

      {tab === 'comodatos' && (
        filteredComodatos.length === 0 ? (
          <EmptyState
            title="Sin equipos en comodato registrados"
            subtitle="Controla neveras, dispensadores o estanterías asignadas a clientes, con auditoría fotográfica y meta mensual."
          />
        ) : (
          <div className="grid gap-3 md:grid-cols-2">
            {filteredComodatos.map((asset) => {
              const actualSales = clientMonthlySales[asset.clientName.trim().toLowerCase()] || 0;
              const goal = Number(asset.minMonthlyPurchaseUsd || 0);
              const pct = goal > 0 ? Math.min(100, Math.round((actualSales / goal) * 100)) : 100;
              const underTarget = goal > 0 && actualSales < goal;
              return (
                <div key={asset.id} className="space-y-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono font-bold text-kalpe-primary">{asset.assetCode}</span>
                        <StatusBadge
                          label={asset.status}
                          tone={asset.status === 'INSTALADO' ? 'emerald' : asset.status === 'MANTENIMIENTO' ? 'amber' : 'neutral'}
                        />
                        {underTarget && <StatusBadge label="BAJO META" tone="crimson" />}
                      </div>
                      <div className="mt-1 text-sm font-bold">{asset.assetName}</div>
                      <div className="text-[11px] text-kalpe-inkMuted">
                        Cliente: <strong>{asset.clientName}</strong> · Serial: {asset.serialNumber || '-'} · Últ. auditoría: {asset.lastAuditDate || '-'}
                      </div>
                    </div>
                    {asset.photoAuditUrl && (
                      <a href={asset.photoAuditUrl} target="_blank" rel="noreferrer" className="shrink-0">
                        <img src={asset.photoAuditUrl} alt={asset.assetCode} className="h-14 w-14 rounded-xl border border-kalpe-border object-cover" />
                      </a>
                    )}
                  </div>

                  {goal > 0 && (
                    <div>
                      <div className="mb-1 flex justify-between text-[11px]">
                        <span className="font-semibold">Meta Compra Mensual ({currentMonth})</span>
                        <span className={`font-mono font-bold ${underTarget ? 'text-kalpe-crimson' : 'text-kalpe-emerald'}`}>
                          {formatUsd(actualSales)} / {formatUsd(goal)} ({pct}%)
                        </span>
                      </div>
                      <div className="h-2 w-full overflow-hidden rounded-full bg-kalpe-surfaceAlt">
                        <div
                          className={`h-full rounded-full ${underTarget ? 'bg-kalpe-crimson' : 'bg-kalpe-emerald'}`}
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                    </div>
                  )}

                  <div className="flex flex-wrap gap-2 border-t border-kalpe-border pt-2.5">
                    <button
                      type="button"
                      onClick={() => openComodatoModal(asset)}
                      className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1.5 font-bold hover:border-kalpe-primary"
                    >
                      <Camera className="h-3.5 w-3.5 text-kalpe-primary" /> Auditar / Editar
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        void scheduleComodatoMaintenanceRecord(db, wsId, user, asset)
                          .then(() => onNotify(`Mantenimiento preventivo creado para ${asset.assetCode}.`))
                          .catch((err) => onNotify(formatFirestoreError(err), 'error'))
                      }
                      className="flex items-center gap-1 rounded-lg bg-kalpe-amber-soft px-2.5 py-1.5 font-bold text-kalpe-amber"
                    >
                      <Wrench className="h-3.5 w-3.5" /> Programar Mantenimiento
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {/* Container Movement Modal */}
      <ModalDialog open={movModal} title="Registrar Movimiento de Envases Retornables" size="md" onClose={() => setMovModal(false)}>
        <form onSubmit={handleSaveMovement} className="space-y-3 text-xs">
          <Field label="Cliente *">
            <select required value={mClientId} onChange={(e) => setMClientId(e.target.value)} className={inputCls}>
              {clients.map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="SKU Envase *"><input required value={mSku} onChange={(e) => setMSku(e.target.value.toUpperCase())} className={inputCls} /></Field>
            <Field label="Descripción *"><input required value={mName} onChange={(e) => setMName(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Tipo Movimiento">
              <select value={mType} onChange={(e) => setMType(e.target.value as ContainerMovementType)} className={inputCls}>
                <option value="ENTREGA_LLENO">ENTREGA_LLENO (+)</option>
                <option value="RETORNO_VACIO">RETORNO_VACIO (-)</option>
                <option value="AJUSTE_ROTURA">AJUSTE_ROTURA (-)</option>
                <option value="COBRO_DEPOSITO">COBRO_DEPOSITO (- y Contab.)</option>
              </select>
            </Field>
            <Field label="Cantidad (Entero > 0) *"><input required type="number" min="1" step="1" value={mQty} onChange={(e) => setMQty(e.target.value)} className={inputCls} /></Field>
            <Field label="Depósito Unit USD"><input type="number" min="0" step="0.01" value={mDepUsd} onChange={(e) => setMDepUsd(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Referencia / Guía"><input value={mDocRef} onChange={(e) => setMDocRef(e.target.value)} className={inputCls} /></Field>
            <Field label="Notas"><input value={mNotes} onChange={(e) => setMNotes(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setMovModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">
              {busy ? 'Registrando...' : 'Confirmar Kardex Envases'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Comodato Asset Modal */}
      <ModalDialog open={comModal} title={editCom ? 'Auditar / Editar Comodato' : 'Registrar Equipo en Comodato'} size="md" onClose={() => setComModal(false)}>
        <form onSubmit={handleSaveComodato} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Código Activo *"><input required value={cCode} onChange={(e) => setCCode(e.target.value.toUpperCase())} className={inputCls} /></Field>
            <Field label="Nombre / Modelo *"><input required value={cName} onChange={(e) => setCName(e.target.value)} className={inputCls} /></Field>
            <Field label="Serial"><input value={cSerial} onChange={(e) => setCSerial(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cliente Asignado *">
              <select required value={cClientId} onChange={(e) => setCClientId(e.target.value)} className={inputCls}>
                {clients.map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </select>
            </Field>
            <Field label="Meta Compra Mensual USD">
              <input type="number" min="0" step="1" value={cGoalUsd} onChange={(e) => setCGoalUsd(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Estado">
              <select value={cStatus} onChange={(e) => setCStatus(e.target.value as ComodatoStatus)} className={inputCls}>
                <option value="INSTALADO">INSTALADO</option>
                <option value="MANTENIMIENTO">MANTENIMIENTO</option>
                <option value="RETIRADO">RETIRADO</option>
              </select>
            </Field>
            <Field label="Fecha Instalación">
              <input type="date" value={cInstalled} onChange={(e) => setCInstalled(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <Field label="Foto de Auditoría (Firebase Storage)">
            <div className="flex flex-wrap items-center gap-2">
              <label className="cursor-pointer rounded-xl border border-kalpe-primary bg-kalpe-primary-soft px-3 py-2 font-bold text-kalpe-primary">
                {uploadingPhoto ? 'Subiendo foto...' : 'Subir Foto Auditoría'}
                <input type="file" accept="image/*" className="hidden" onChange={(e) => void handlePhotoUpload(e)} />
              </label>
              {cPhotoUrl && (
                <span className="flex items-center gap-1 text-[11px] font-semibold text-kalpe-emerald">
                  <CheckCircle2 className="h-3.5 w-3.5" /> Foto cargada
                </span>
              )}
            </div>
          </Field>
          <Field label="Observaciones de Auditoría">
            <input value={cNotes} onChange={(e) => setCNotes(e.target.value)} className={inputCls} />
          </Field>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setComModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy || uploadingPhoto} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">
              {busy ? 'Guardando...' : 'Guardar Comodato'}
            </button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
