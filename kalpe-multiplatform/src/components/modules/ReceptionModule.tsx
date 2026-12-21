import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  CheckCircle2,
  Download,
  Edit3,
  Link2,
  Plus,
  ShieldAlert,
  ShieldCheck,
  Trash2,
} from 'lucide-react';
import type { ErpRole, ErpSnapshot, ReceptionLog } from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import { exportRowsToCsv, normalizeSearch, nowTimeHm, todayIso } from '../../lib/formatters';
import {
  ConfirmDialog,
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

const LINKED_MODULES = [
  { value: 'NINGUNO', label: 'Sin vínculo externo' },
  { value: 'ALMACEN', label: 'Almacén (Nota Entrega / Retorno)' },
  { value: 'COMPRAS', label: 'Compras (Orden de Compra OC)' },
  { value: 'TRANSPORTE', label: 'Transporte (Hoja de Ruta / Viaje)' },
  { value: 'FINANZAS', label: 'Finanzas (Factura CxP / CxC)' },
  { value: 'OPERACIONES', label: 'Operaciones (Servicio Especial)' },
  { value: 'VENTAS', label: 'Ventas (Propuesta Comercial)' },
  { value: 'RRHH', label: 'RRHH / Selección' },
];

export const ReceptionModule: React.FC<Props> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [search, setSearch] = useState('');
  const [typeFilter, setTypeFilter] = useState('TODOS');
  const [dirFilter, setDirFilter] = useState('TODOS');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<ReceptionLog | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<ReceptionLog | null>(null);
  const [busy, setBusy] = useState(false);

  const [logType, setLogType] = useState<ReceptionLog['logType']>('VISITANTE');
  const [direction, setDirection] = useState<'ENTRADA' | 'SALIDA' | 'SEDE'>('ENTRADA');
  const [linkedModule, setLinkedModule] = useState('NINGUNO');
  const [documentRef, setDocumentRef] = useState('');
  const [personName, setPersonName] = useState('');
  const [org, setOrg] = useState('');
  const [phone, setPhone] = useState('');
  const [target, setTarget] = useState('');
  const [subject, setSubject] = useState('');
  const [status, setStatus] = useState<ReceptionLog['status']>('EN_ESPERA');
  const [notes, setNotes] = useState('');

  const logs = useMemo(() => snapshot.receptionLogs.filter((l) => l.companyId === cid), [snapshot.receptionLogs, cid]);

  // Known references in current company to validate reception deliveries/visits
  const knownDocumentRefs = useMemo(() => {
    const refs = new Set<string>();
    snapshot.deliveryNotes.filter((n) => n.companyId === cid).forEach((n) => refs.add(n.controlNumber.toUpperCase()));
    snapshot.purchaseRequests.filter((p) => p.companyId === cid).forEach((p) => refs.add(p.requestCode.toUpperCase()));
    snapshot.transportTrips.filter((t) => t.companyId === cid).forEach((t) => refs.add(t.tripCode.toUpperCase()));
    snapshot.vendorInvoices.filter((v) => v.companyId === cid).forEach((v) => refs.add(v.invoiceNumber.toUpperCase()));
    snapshot.clientInvoices.filter((c) => c.companyId === cid).forEach((c) => refs.add(c.invoiceNumber.toUpperCase()));
    snapshot.specialServices.filter((s) => s.companyId === cid).forEach((s) => refs.add(s.serviceCode.toUpperCase()));
    snapshot.salesOpportunities.filter((o) => o.companyId === cid).forEach((o) => refs.add(o.proposalCode.toUpperCase()));
    return refs;
  }, [snapshot, cid]);

  const docRefMatched = useMemo(() => {
    const clean = documentRef.trim().toUpperCase();
    return clean.length >= 2 && knownDocumentRefs.has(clean);
  }, [documentRef, knownDocumentRefs]);

  const filtered = useMemo(() => {
    const q = normalizeSearch(search);
    return logs.filter(
      (l) =>
        (typeFilter === 'TODOS' || l.logType === typeFilter) &&
        (dirFilter === 'TODOS' || (l.direction || 'ENTRADA') === dirFilter) &&
        (statusFilter === 'TODOS' || l.status === statusFilter) &&
        (!q || normalizeSearch(`${l.personName} ${l.organization} ${l.targetPerson} ${l.subject} ${l.documentRef || ''}`).includes(q))
    );
  }, [logs, search, typeFilter, dirFilter, statusFilter]);

  const openForm = (r?: ReceptionLog) => {
    setEditing(r || null);
    setLogType(r?.logType || 'VISITANTE');
    setDirection(r?.direction || 'ENTRADA');
    setLinkedModule(r?.linkedModule || 'NINGUNO');
    setDocumentRef(r?.documentRef || '');
    setPersonName(r?.personName || '');
    setOrg(r?.organization || '');
    setPhone(r?.phone || '');
    setTarget(r?.targetPerson || '');
    setSubject(r?.subject || '');
    setStatus(r?.status || 'EN_ESPERA');
    setNotes(r?.notes || '');
    setModalOpen(true);
  };

  const save = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const refUpper = documentRef.trim().toUpperCase();
    const isValidated = refUpper.length >= 2 && knownDocumentRefs.has(refUpper);
    const payload = {
      companyId: cid,
      logDate: editing?.logDate || todayIso(),
      entryTime: editing?.entryTime || nowTimeHm(),
      ...(editing?.exitTime ? { exitTime: editing.exitTime } : status === 'CERRADO' ? { exitTime: nowTimeHm() } : {}),
      logType,
      direction,
      linkedModule,
      documentRef: refUpper,
      validated: isValidated,
      personName: personName.trim(),
      organization: org.trim(),
      phone: phone.trim(),
      targetPerson: target.trim(),
      subject: subject.trim(),
      status,
      recordedBy: user.displayName || user.email || 'Recepción',
      notes: notes.trim(),
    };
    try {
      if (editing) await updateGenericWorkspaceRecord(db, wsId, 'reception_logs', editing.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'reception_logs', 'rec', { ...payload, userId: user.uid });
      onNotify('Registro de recepción guardado.');
      setModalOpen(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando registro', 'error');
    } finally {
      setBusy(false);
    }
  };

  const advanceStatus = async (l: ReceptionLog, next: ReceptionLog['status']) => {
    await updateGenericWorkspaceRecord(db, wsId, 'reception_logs', l.id, {
      status: next,
      ...(next === 'CERRADO' || next === 'ENTREGADO' ? { exitTime: nowTimeHm() } : {}),
    });
    onNotify(`Estado actualizado a ${next}.`);
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Recepción, Garita y Control Documental"
        subtitle={`Visitantes, llamadas, paquetes, citas y validación cruzada de documentos para ${company?.name || ''}`}
        actions={
          <>
            <button
              type="button"
              onClick={() =>
                exportRowsToCsv(
                  `recepcion_${company?.shortName}.csv`,
                  ['Fecha', 'Entrada', 'Salida', 'Tipo', 'Sentido', 'Módulo', 'Doc Ref', 'Validado', 'Persona', 'Empresa', 'Dirigido a', 'Asunto', 'Estado'],
                  filtered.map((l) => [l.logDate || '', l.entryTime, l.exitTime || '', l.logType, l.direction || 'ENTRADA', l.linkedModule || '', l.documentRef || '', l.validated ? 'SI' : 'NO', l.personName, l.organization, l.targetPerson, l.subject, l.status])
                )
              }
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button type="button" data-tour-id="reception_add_fab" onClick={() => openForm()} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
              <Plus className="h-3.5 w-3.5" /> Nuevo Registro
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="En Espera" value={String(logs.filter((l) => l.status === 'EN_ESPERA').length)} tone="amber" />
        <StatTile label="Atendidos / Entregados" value={String(logs.filter((l) => l.status === 'ATENDIDO' || l.status === 'ENTREGADO').length)} tone="primary" />
        <StatTile label="Docs Validados" value={String(logs.filter((l) => l.validated).length)} tone="emerald" />
        <StatTile label="Cerrados Hoy" value={String(logs.filter((l) => l.status === 'CERRADO' && l.logDate === todayIso()).length)} />
      </div>

      <div data-tour-id="reception_search_input">
        <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar visitante, empresa, asunto, código documento..." resultCount={filtered.length}>
          <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
            <option value="TODOS">Tipo: Todos</option>
            <option value="VISITANTE">Visitante</option>
            <option value="LLAMADA">Llamada</option>
            <option value="CORRESPONDENCIA">Correspondencia</option>
            <option value="PAQUETE">Paquete</option>
            <option value="CITA">Cita</option>
          </select>
          <select value={dirFilter} onChange={(e) => setDirFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
            <option value="TODOS">Sentido: Todos</option>
            <option value="ENTRADA">Entrada</option>
            <option value="SALIDA">Salida</option>
            <option value="SEDE">En Sede</option>
          </select>
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
            <option value="TODOS">Estado: Todos</option>
            <option value="EN_ESPERA">En espera</option>
            <option value="ATENDIDO">Atendido</option>
            <option value="ENTREGADO">Entregado</option>
            <option value="CERRADO">Cerrado</option>
          </select>
        </SearchFilterBar>
      </div>

      {filtered.length === 0 ? (
        <EmptyState title="Sin registros en bitácora" subtitle="Registra visitantes, llamadas, correspondencia o valida documentos entrantes/salientes." />
      ) : (
        <div className="space-y-2.5">
          {filtered.map((l) => (
            <div key={l.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
              <div>
                <div className="flex flex-wrap items-center gap-2">
                  <StatusBadge label={l.logType} tone="primary" />
                  {l.direction && <StatusBadge label={l.direction} tone="neutral" />}
                  <StatusBadge label={l.status} tone={l.status === 'CERRADO' || l.status === 'ENTREGADO' ? 'emerald' : 'amber'} />
                  {l.documentRef && (
                    <span className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 font-mono text-[10px] font-bold ${l.validated ? 'bg-kalpe-emerald/15 text-kalpe-emerald' : 'bg-kalpe-amber/15 text-kalpe-amber'}`}>
                      {l.validated ? <ShieldCheck className="h-3 w-3" /> : <ShieldAlert className="h-3 w-3" />}
                      {l.documentRef}
                    </span>
                  )}
                  <span className="font-mono text-[10px] text-kalpe-inkMuted">{l.logDate || ''} · {l.entryTime}{l.exitTime ? ` → ${l.exitTime}` : ''}</span>
                </div>
                <div className="mt-1 font-bold">{l.personName} {l.organization ? `(${l.organization})` : ''}</div>
                <div className="text-[11px] text-kalpe-inkMuted">
                  Para: {l.targetPerson || '—'} · Asunto: {l.subject}
                  {l.linkedModule && l.linkedModule !== 'NINGUNO' ? ` · Módulo: ${l.linkedModule}` : ''}
                </div>
              </div>
              <div className="flex flex-wrap items-center gap-1.5">
                {l.status === 'EN_ESPERA' && (
                  <button type="button" onClick={() => void advanceStatus(l, 'ATENDIDO')} className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk">Atender</button>
                )}
                {(l.logType === 'PAQUETE' || l.logType === 'CORRESPONDENCIA') && l.status !== 'ENTREGADO' && l.status !== 'CERRADO' && (
                  <button type="button" onClick={() => void advanceStatus(l, 'ENTREGADO')} className="rounded-lg bg-kalpe-teal px-2.5 py-1.5 text-[11px] font-bold text-white">Entregado</button>
                )}
                {l.status !== 'CERRADO' && (
                  <button type="button" onClick={() => void advanceStatus(l, 'CERRADO')} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"><CheckCircle2 className="h-3.5 w-3.5" /> Cerrar / Salida</button>
                )}
                <button type="button" onClick={() => openForm(l)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                <button type="button" onClick={() => setDeleteTarget(l)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
              </div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={modalOpen} title={editing ? 'Editar Registro de Recepción' : 'Nuevo Registro de Recepción'} size="lg" onClose={() => setModalOpen(false)}>
        <form onSubmit={save} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Tipo">
              <select value={logType} onChange={(e) => setLogType(e.target.value as ReceptionLog['logType'])} className={inputCls}>
                <option value="VISITANTE">Visitante</option>
                <option value="LLAMADA">Llamada</option>
                <option value="CORRESPONDENCIA">Correspondencia</option>
                <option value="PAQUETE">Paquete</option>
                <option value="CITA">Cita</option>
              </select>
            </Field>
            <Field label="Sentido">
              <select value={direction} onChange={(e) => setDirection(e.target.value as typeof direction)} className={inputCls}>
                <option value="ENTRADA">Entrada</option>
                <option value="SALIDA">Salida</option>
                <option value="SEDE">En Sede</option>
              </select>
            </Field>
            <Field label="Estado">
              <select value={status} onChange={(e) => setStatus(e.target.value as ReceptionLog['status'])} className={inputCls}>
                <option value="EN_ESPERA">En espera</option>
                <option value="ATENDIDO">Atendido</option>
                <option value="ENTREGADO">Entregado</option>
                <option value="CERRADO">Cerrado</option>
              </select>
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Persona *"><input required minLength={2} value={personName} onChange={(e) => setPersonName(e.target.value)} className={inputCls} /></Field>
            <Field label="Empresa / Org."><input value={org} onChange={(e) => setOrg(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={phone} onChange={(e) => setPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Dirigido a"><input value={target} onChange={(e) => setTarget(e.target.value)} className={inputCls} /></Field>
            <Field label="Módulo vinculado">
              <select value={linkedModule} onChange={(e) => setLinkedModule(e.target.value)} className={inputCls}>
                {LINKED_MODULES.map((m) => <option key={m.value} value={m.value}>{m.label}</option>)}
              </select>
            </Field>
            <Field label="Referencia Documento (NE, OC, VIAJE, FAC)">
              <div className="relative">
                <input value={documentRef} onChange={(e) => setDocumentRef(e.target.value)} placeholder="Ej: NE-00012, OC-00005" className={inputCls} />
                {documentRef.trim().length >= 2 && (
                  <div className={`mt-1 flex items-center gap-1 text-[10px] font-bold ${docRefMatched ? 'text-kalpe-emerald' : 'text-kalpe-amber'}`}>
                    <Link2 className="h-3 w-3" />
                    {docRefMatched ? 'Documento verificado en el sistema' : 'Referencia externa (no hallada en esta empresa)'}
                  </div>
                )}
              </div>
            </Field>
          </div>
          <Field label="Asunto *"><input required minLength={2} value={subject} onChange={(e) => setSubject(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><textarea rows={2} value={notes} onChange={(e) => setNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Eliminar registro"
        message={`¿Eliminar "${deleteTarget?.personName || ''}"?`}
        danger
        busy={busy}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={() => {
          if (!deleteTarget) return;
          setBusy(true);
          void deleteGenericWorkspaceRecord(db, wsId, 'reception_logs', deleteTarget.id)
            .then(() => {
              onNotify('Eliminado.');
              setDeleteTarget(null);
            })
            .finally(() => setBusy(false));
        }}
      />
    </div>
  );
};
