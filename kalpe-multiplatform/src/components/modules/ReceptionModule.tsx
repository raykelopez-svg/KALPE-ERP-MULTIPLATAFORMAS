import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { CheckCircle2, Download, Edit3, Plus, Trash2 } from 'lucide-react';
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

export const ReceptionModule: React.FC<Props> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [search, setSearch] = useState('');
  const [typeFilter, setTypeFilter] = useState('TODOS');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<ReceptionLog | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<ReceptionLog | null>(null);
  const [busy, setBusy] = useState(false);

  const [logType, setLogType] = useState<ReceptionLog['logType']>('VISITANTE');
  const [personName, setPersonName] = useState('');
  const [org, setOrg] = useState('');
  const [phone, setPhone] = useState('');
  const [target, setTarget] = useState('');
  const [subject, setSubject] = useState('');
  const [status, setStatus] = useState<ReceptionLog['status']>('EN_ESPERA');
  const [notes, setNotes] = useState('');

  const logs = useMemo(() => snapshot.receptionLogs.filter((l) => l.companyId === cid), [snapshot.receptionLogs, cid]);
  const filtered = useMemo(() => {
    const q = normalizeSearch(search);
    return logs.filter((l) => (typeFilter === 'TODOS' || l.logType === typeFilter) && (statusFilter === 'TODOS' || l.status === statusFilter) && (!q || normalizeSearch(`${l.personName} ${l.organization} ${l.targetPerson} ${l.subject}`).includes(q)));
  }, [logs, search, typeFilter, statusFilter]);

  const openForm = (r?: ReceptionLog) => {
    setEditing(r || null);
    setLogType(r?.logType || 'VISITANTE'); setPersonName(r?.personName || ''); setOrg(r?.organization || '');
    setPhone(r?.phone || ''); setTarget(r?.targetPerson || ''); setSubject(r?.subject || '');
    setStatus(r?.status || 'EN_ESPERA'); setNotes(r?.notes || '');
    setModalOpen(true);
  };

  const save = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true);
    const payload = {
      userId: user.uid, companyId: cid, logDate: editing?.logDate || todayIso(),
      entryTime: editing?.entryTime || nowTimeHm(), logType, personName: personName.trim(),
      organization: org.trim(), phone: phone.trim(), targetPerson: target.trim(),
      subject: subject.trim(), status, recordedBy: user.displayName || user.email || 'Recepción', notes: notes.trim(),
    };
    try {
      if (editing) await updateGenericWorkspaceRecord(db, wsId, 'reception_logs', editing.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'reception_logs', 'rec', payload);
      onNotify('Registro de recepción guardado.'); setModalOpen(false);
    } finally { setBusy(false); }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Recepción y Bitácora"
        subtitle={`Control de visitantes, llamadas, correspondencia y citas para ${company?.name || ''}`}
        actions={
          <>
            <button type="button" onClick={() => exportRowsToCsv(`recepcion_${company?.shortName}.csv`, ['Fecha', 'Entrada', 'Salida', 'Tipo', 'Persona', 'Empresa', 'Atendido por', 'Asunto', 'Estado'], filtered.map((l) => [l.logDate || '', l.entryTime, l.exitTime || '', l.logType, l.personName, l.organization, l.targetPerson, l.subject, l.status]))} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"><Download className="h-3.5 w-3.5" /> CSV</button>
            <button type="button" onClick={() => openForm()} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"><Plus className="h-3.5 w-3.5" /> Nuevo registro</button>
          </>
        }
      />

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar visitante, empresa, asunto..." resultCount={filtered.length}>
        <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Tipo: Todos</option><option value="VISITANTE">Visitante</option><option value="LLAMADA">Llamada</option><option value="CORRESPONDENCIA">Correspondencia</option><option value="PAQUETE">Paquete</option><option value="CITA">Cita</option>
        </select>
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Estado: Todos</option><option value="EN_ESPERA">En espera</option><option value="ATENDIDO">Atendido</option><option value="ENTREGADO">Entregado</option><option value="CERRADO">Cerrado</option>
        </select>
      </SearchFilterBar>

      {filtered.length === 0 ? <EmptyState title="Sin registros en bitácora" subtitle="Registra visitantes, llamadas o paquetes recibidos." /> : (
        <div className="space-y-2.5">
          {filtered.map((l) => (
            <div key={l.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
              <div>
                <div className="flex flex-wrap items-center gap-2">
                  <StatusBadge label={l.logType} tone="primary" />
                  <StatusBadge label={l.status} tone={l.status === 'CERRADO' || l.status === 'ENTREGADO' ? 'emerald' : 'amber'} />
                  <span className="font-mono text-[10px] text-kalpe-inkMuted">{l.logDate || ''} · {l.entryTime}{l.exitTime ? ` → ${l.exitTime}` : ''}</span>
                </div>
                <div className="mt-1 font-bold">{l.personName} {l.organization ? `(${l.organization})` : ''}</div>
                <div className="text-[11px] text-kalpe-inkMuted">Para: {l.targetPerson || '—'} · Asunto: {l.subject}</div>
              </div>
              <div className="flex items-center gap-1.5">
                {l.status !== 'CERRADO' && (
                  <button type="button" onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'reception_logs', l.id, { status: 'CERRADO', exitTime: nowTimeHm() }).then(() => onNotify('Salida registrada.'))} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"><CheckCircle2 className="h-3.5 w-3.5" /> Cerrar / Salida</button>
                )}
                <button type="button" onClick={() => openForm(l)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                <button type="button" onClick={() => setDeleteTarget(l)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
              </div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={modalOpen} title={editing ? 'Editar Registro' : 'Nuevo Registro de Recepción'} size="md" onClose={() => setModalOpen(false)}>
        <form onSubmit={save} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Tipo"><select value={logType} onChange={(e) => setLogType(e.target.value as ReceptionLog['logType'])} className={inputCls}><option value="VISITANTE">Visitante</option><option value="LLAMADA">Llamada</option><option value="CORRESPONDENCIA">Correspondencia</option><option value="PAQUETE">Paquete</option><option value="CITA">Cita</option></select></Field>
            <Field label="Estado"><select value={status} onChange={(e) => setStatus(e.target.value as ReceptionLog['status'])} className={inputCls}><option value="EN_ESPERA">En espera</option><option value="ATENDIDO">Atendido</option><option value="ENTREGADO">Entregado</option><option value="CERRADO">Cerrado</option></select></Field>
            <Field label="Persona *"><input required value={personName} onChange={(e) => setPersonName(e.target.value)} className={inputCls} /></Field>
            <Field label="Empresa / Org."><input value={org} onChange={(e) => setOrg(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={phone} onChange={(e) => setPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Dirigido a"><input value={target} onChange={(e) => setTarget(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Asunto *"><input required value={subject} onChange={(e) => setSubject(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><textarea rows={2} value={notes} onChange={(e) => setNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ConfirmDialog open={Boolean(deleteTarget)} title="Eliminar registro" message={`¿Eliminar "${deleteTarget?.personName || ''}"?`} danger busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => { if (!deleteTarget) return; setBusy(true); void deleteGenericWorkspaceRecord(db, wsId, 'reception_logs', deleteTarget.id).then(() => { onNotify('Eliminado.'); setDeleteTarget(null); }).finally(() => setBusy(false)); }} />
    </div>
  );
};
