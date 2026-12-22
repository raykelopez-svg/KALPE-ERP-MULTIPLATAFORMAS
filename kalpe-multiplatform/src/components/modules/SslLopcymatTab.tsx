import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  ClipboardCheck,
  Edit3,
  FileCheck2,
  Plus,
  Printer,
  ShieldAlert,
  ShieldCheck,
  Stethoscope,
  Trash2,
  Users,
} from 'lucide-react';
import type { ErpRole, ErpSnapshot, SslRecord } from '../../lib/types';
import { deleteSslRecord, saveSslRecord } from '../../lib/erpService';
import { getCompanyScopedWorkers, normalizeSearch, todayIso } from '../../lib/formatters';
import { formatFirestoreError, getRoleCapabilities } from '../../lib/permissions';
import {
  ConfirmDialog,
  EmptyState,
  Field,
  ModalDialog,
  SearchFilterBar,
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
  onOpenEppDelivery?: () => void;
}

type SslPillar = 'ALL' | 'RIESGO_EXAMEN' | 'ACCIDENTES' | 'CSSL' | 'VIGENCIA_EPP';

const RECORD_TYPE_META: Record<string, { label: string; pillar: Exclude<SslPillar, 'ALL'> }> = {
  RIESGO_NOTIFICACION: { label: 'Notificación de Riesgos (Art. 56)', pillar: 'RIESGO_EXAMEN' },
  EXAMEN_MEDICO: { label: 'Examen Médico Ocupacional', pillar: 'RIESGO_EXAMEN' },
  INDUCCION_CHARLA: { label: 'Inducción / Charla LOPCYMAT', pillar: 'RIESGO_EXAMEN' },
  ACCIDENTE_INCIDENTE: { label: 'Accidente / Incidente (INPSASEL)', pillar: 'ACCIDENTES' },
  CSSL_ACTA: { label: 'Acta Mensual Comité SSL (CSSL)', pillar: 'CSSL' },
  DELEGADO_PREVENCION: { label: 'Delegado de Prevención', pillar: 'CSSL' },
  VIGENCIA_EPP: { label: 'Control Vigencia EPP', pillar: 'VIGENCIA_EPP' },
};

export const SslLopcymatTab: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenEppDelivery }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const roleCaps = useMemo(() => getRoleCapabilities(snapshot.workspace, user.uid, role), [snapshot.workspace, user.uid, role]);

  const [pillar, setPillar] = useState<SslPillar>('ALL');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('TODOS');
  const [busy, setBusy] = useState(false);

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<SslRecord | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<SslRecord | null>(null);

  // Form state
  const [recordType, setRecordType] = useState<SslRecord['recordType']>('RIESGO_NOTIFICACION');
  const [title, setTitle] = useState('');
  const [workerId, setWorkerId] = useState('');
  const [workerName, setWorkerName] = useState('');
  const [workerCedula, setWorkerCedula] = useState('');
  const [clientName, setClientName] = useState('');
  const [recordDate, setRecordDate] = useState(todayIso());
  const [dueDate, setDueDate] = useState('');
  const [status, setStatus] = useState<SslRecord['status']>('VIGENTE');
  const [severity, setSeverity] = useState<NonNullable<SslRecord['severity']>>('LEVE');
  const [inpsasel60, setInpsasel60] = useState(false);
  const [inpsasel24, setInpsasel24] = useState(false);
  const [inpsaselCode, setInpsaselCode] = useState('');
  const [medicalFitness, setMedicalFitness] = useState<NonNullable<SslRecord['medicalFitness']>>('APTO');
  const [findings, setFindings] = useState('');
  const [correctiveActions, setCorrectiveActions] = useState('');
  const [responsibleName, setResponsibleName] = useState(user.displayName || '');
  const [notes, setNotes] = useState('');

  const scopedWorkers = useMemo(
    () => getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid).filter((w) => w.status === 'ACTIVO'),
    [snapshot.workers, snapshot.workerLoans, cid]
  );
  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const companyRecords = useMemo(() => snapshot.sslRecords.filter((r) => r.companyId === cid), [snapshot.sslRecords, cid]);
  const companyEpp = useMemo(() => snapshot.eppRecords.filter((e) => e.companyId === cid), [snapshot.eppRecords, cid]);

  // Automatic EPP expiration alerts computed live from epp_records
  const autoEppExpiryAlerts = useMemo(() => {
    const latestByWorkerItem = new Map<string, { workerName: string; workerCedula: string; workCenter: string; item: string; lastDate: string; daysElapsed: number; state: 'VIGENTE' | 'POR_VENCER' | 'VENCIDO' }>();
    const nowMs = Date.now();
    for (const r of companyEpp) {
      if (r.recordType !== 'ENTREGA' || !r.recordDate) continue;
      const key = `${(r.workerCedula || r.workerId || r.workerName).toUpperCase()}__${r.itemDescription.toUpperCase()}`;
      const prev = latestByWorkerItem.get(key);
      if (!prev || r.recordDate > prev.lastDate) {
        const ts = new Date(r.recordDate).getTime();
        const daysElapsed = Number.isFinite(ts) ? Math.max(0, Math.floor((nowMs - ts) / 86400000)) : 0;
        const state: 'VIGENTE' | 'POR_VENCER' | 'VENCIDO' =
          daysElapsed >= 180 ? 'VENCIDO' : daysElapsed >= 150 ? 'POR_VENCER' : 'VIGENTE';
        latestByWorkerItem.set(key, {
          workerName: r.workerName,
          workerCedula: r.workerCedula,
          workCenter: r.workCenter || '',
          item: r.itemDescription,
          lastDate: r.recordDate,
          daysElapsed,
          state,
        });
      }
    }
    return Array.from(latestByWorkerItem.values()).sort((a, b) => b.daysElapsed - a.daysElapsed);
  }, [companyEpp]);

  const filteredRecords = useMemo(() => {
    const q = normalizeSearch(search);
    return companyRecords.filter((r) => {
      const rt = r.recordType || r.category || '';
      if (pillar !== 'ALL' && RECORD_TYPE_META[rt]?.pillar !== pillar) return false;
      if (statusFilter !== 'TODOS' && r.status !== statusFilter) return false;
      if (!q) return true;
      return normalizeSearch(
        `${r.title} ${r.workerName || ''} ${r.workerCedula || ''} ${r.clientName || r.workCenter || ''} ${r.inpsaselCode || r.inpsaselRefCode || ''} ${r.findings || r.details || ''} ${r.correctiveActions || ''}`
      ).includes(q);
    });
  }, [companyRecords, pillar, statusFilter, search]);

  const stats = useMemo(() => {
    const risksAndMed = companyRecords.filter((r) => RECORD_TYPE_META[r.recordType || r.category || '']?.pillar === 'RIESGO_EXAMEN').length;
    const accidents = companyRecords.filter((r) => (r.recordType || r.category) === 'ACCIDENTE_INCIDENTE');
    const pendingInpsasel = accidents.filter((a) => !(a.inpsasel60MinNotified ?? a.inpsasel60MinDone) || !(a.inpsasel24hDeclared ?? a.inpsasel24HrDone)).length;
    const csslCount = companyRecords.filter((r) => RECORD_TYPE_META[r.recordType || r.category || '']?.pillar === 'CSSL').length;
    const expiredEpp = autoEppExpiryAlerts.filter((a) => a.state === 'VENCIDO').length;
    const soonEpp = autoEppExpiryAlerts.filter((a) => a.state === 'POR_VENCER').length;
    return { risksAndMed, accidentsCount: accidents.length, pendingInpsasel, csslCount, expiredEpp, soonEpp };
  }, [companyRecords, autoEppExpiryAlerts]);

  const openModal = (rec?: SslRecord, presetType?: SslRecord['recordType']) => {
    const rt = rec?.recordType || presetType || 'RIESGO_NOTIFICACION';
    setEditing(rec || null);
    setRecordType(rt);
    setTitle(rec?.title || '');
    setWorkerId(rec?.workerId || '');
    setWorkerName(rec?.workerName || '');
    setWorkerCedula(rec?.workerCedula || '');
    setClientName(rec?.clientName || '');
    setRecordDate(rec?.recordDate || todayIso());
    setDueDate(rec?.dueDate || '');
    setStatus(rec?.status || 'VIGENTE');
    setSeverity(rec?.severity || 'LEVE');
    setInpsasel60(Boolean(rec?.inpsasel60MinNotified));
    setInpsasel24(Boolean(rec?.inpsasel24hDeclared));
    setInpsaselCode(rec?.inpsaselCode || '');
    setMedicalFitness(rec?.medicalFitness || 'APTO');
    setFindings(rec?.findings || '');
    setCorrectiveActions(rec?.correctiveActions || '');
    setResponsibleName(rec?.responsibleName || user.displayName || '');
    setNotes(rec?.notes || '');
    setModalOpen(true);
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    if (!title.trim()) {
      onNotify('Ingresa un título o asunto para el registro LOPCYMAT.', 'error');
      return;
    }
    setBusy(true);
    try {
      await saveSslRecord(db, wsId, user, {
        ...(editing ? { id: editing.id } : {}),
        companyId: cid,
        recordType,
        title: title.trim(),
        workerId,
        workerName: workerName.trim(),
        workerCedula: workerCedula.trim().toUpperCase(),
        clientName: clientName.trim(),
        recordDate: recordDate || todayIso(),
        dueDate: dueDate.trim(),
        status,
        ...(recordType === 'ACCIDENTE_INCIDENTE'
          ? {
              severity,
              inpsasel60MinNotified: inpsasel60,
              inpsasel24hDeclared: inpsasel24,
              inpsaselCode: inpsaselCode.trim().toUpperCase(),
            }
          : {}),
        ...(recordType === 'EXAMEN_MEDICO' ? { medicalFitness } : {}),
        findings: findings.trim(),
        correctiveActions: correctiveActions.trim(),
        responsibleName: responsibleName.trim(),
        notes: notes.trim(),
      });
      onNotify('Registro de Seguridad y Salud Laboral (LOPCYMAT) guardado.');
      setModalOpen(false);
    } catch (err) {
      onNotify(formatFirestoreError(err), 'error');
    } finally {
      setBusy(false);
    }
  };

  const printLopcymatDossierPdf = () => {
    const rows = filteredRecords
      .map(
        (r) => `<tr>
          <td>${r.recordDate || r.eventDate || ''}</td>
          <td><strong>${RECORD_TYPE_META[r.recordType || r.category || '']?.label || r.recordType || r.category}</strong></td>
          <td>${r.title}${r.inpsaselCode || r.inpsaselRefCode ? `<br/><small>INPSASEL: ${r.inpsaselCode || r.inpsaselRefCode}</small>` : ''}</td>
          <td>${r.workerName ? `${r.workerName} (${r.workerCedula || ''})` : r.clientName || r.workCenter || 'Empresa General'}</td>
          <td>${r.findings || r.details || '—'}</td>
          <td>${r.correctiveActions || '—'}</td>
          <td><strong>${r.status}</strong>${r.dueDate || r.expiryDate ? `<br/><small>Vence: ${r.dueDate || r.expiryDate}</small>` : ''}</td>
        </tr>`
      )
      .join('');
    const win = window.open('', '_blank', 'width=1050,height=780');
    if (!win) return;
    win.document.write(`<!doctype html><html lang="es"><head><meta charset="utf-8"/><title>Expediente LOPCYMAT / INPSASEL</title>
      <style>body{font-family:Inter,Arial,sans-serif;padding:24px;color:#0f172a;font-size:12px}
      h1{font-size:18px;margin:0 0 4px} .sub{color:#475569;margin-bottom:16px}
      table{width:100%;border-collapse:collapse} th,td{border:1px solid #cbd5e1;padding:6px 8px;text-align:left;vertical-align:top}
      th{background:#0f172a;color:#fff;font-size:11px;text-transform:uppercase}</style></head>
      <body><h1>${company?.name || 'Kálpe ERP'} — Servicio de Seguridad y Salud en el Trabajo (SSST)</h1>
      <div class="sub">Expediente de Cumplimiento LOPCYMAT / INPSASEL · Emitido ${todayIso()} · ${filteredRecords.length} registro(s)</div>
      <table><thead><tr><th>Fecha</th><th>Tipo LOPCYMAT</th><th>Asunto / Código</th><th>Trabajador / Sede</th><th>Hallazgos / Riesgos</th><th>Medidas Preventivas</th><th>Estado</th></tr></thead>
      <tbody>${rows || '<tr><td colspan="7">Sin registros en este filtro</td></tr>'}</tbody></table>
      <script>window.onload=()=>window.print()</script></body></html>`);
    win.document.close();
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-kalpe-primary/40 bg-kalpe-primary-soft/15 p-3.5 text-xs">
        <div>
          <div className="flex items-center gap-2 font-extrabold text-kalpe-primary">
            <ShieldCheck className="h-4 w-4" /> Departamento de Seguridad y Salud Laboral (LOPCYMAT / INPSASEL)
          </div>
          <div className="mt-0.5 text-[11px] text-kalpe-inkMuted">
            Gestión integral de Notificación de Riesgos (Art. 56), Exámenes Médicos, Accidentes INPSASEL (60 min / 24h), Comité SSL (CSSL) y Vigencia EPP.
          </div>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={printLopcymatDossierPdf}
            className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 font-bold"
          >
            <Printer className="h-3.5 w-3.5" /> PDF Expediente SSL
          </button>
          <button
            type="button"
            onClick={() => openModal(undefined, 'ACCIDENTE_INCIDENTE')}
            className="flex items-center gap-1.5 rounded-xl border border-kalpe-crimson/60 bg-kalpe-crimson/10 px-3 py-2 font-bold text-kalpe-crimson"
          >
            <ShieldAlert className="h-3.5 w-3.5" /> Reportar Accidente INPSASEL
          </button>
          <button
            type="button"
            onClick={() => openModal()}
            className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 font-bold text-kalpe-primaryInk"
          >
            <Plus className="h-3.5 w-3.5" /> Nuevo Registro LOPCYMAT
          </button>
        </div>
      </div>

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Riesgos / Exámenes / Inducción" value={String(stats.risksAndMed)} tone="primary" onClick={() => setPillar('RIESGO_EXAMEN')} />
        <StatTile
          label="Accidentes INPSASEL"
          value={String(stats.accidentsCount)}
          tone={stats.pendingInpsasel > 0 ? 'crimson' : 'emerald'}
          helper={stats.pendingInpsasel > 0 ? `${stats.pendingInpsasel} con aviso 60m/24h pendiente` : 'Declaraciones al día'}
          onClick={() => setPillar('ACCIDENTES')}
        />
        <StatTile label="Comité SSL y Delegados" value={String(stats.csslCount)} tone="emerald" helper="Actas mensuales y delegados" onClick={() => setPillar('CSSL')} />
        <StatTile
          label="Alertas Reposición EPP"
          value={String(stats.expiredEpp)}
          tone={stats.expiredEpp > 0 ? 'crimson' : stats.soonEpp > 0 ? 'amber' : 'emerald'}
          helper={`${stats.soonEpp} por vencer (>150d) · ${stats.expiredEpp} vencidos (>180d)`}
          onClick={() => setPillar('VIGENCIA_EPP')}
        />
      </div>

      {/* 4 LOPCYMAT Pillar Pills */}
      <div className="flex flex-wrap gap-1.5">
        {[
          { id: 'ALL' as SslPillar, label: `Todos (${companyRecords.length})`, icon: <ClipboardCheck className="h-3.5 w-3.5" /> },
          { id: 'RIESGO_EXAMEN' as SslPillar, label: 'Riesgos, Exámenes e Inducción', icon: <Stethoscope className="h-3.5 w-3.5" /> },
          { id: 'ACCIDENTES' as SslPillar, label: 'Accidentes / INPSASEL (60m / 24h)', icon: <AlertTriangle className="h-3.5 w-3.5" /> },
          { id: 'CSSL' as SslPillar, label: 'Comité SSL, Delegados y Actas', icon: <Users className="h-3.5 w-3.5" /> },
          { id: 'VIGENCIA_EPP' as SslPillar, label: `Vigencia y Reposición EPP (${stats.expiredEpp + stats.soonEpp})`, icon: <CalendarClock className="h-3.5 w-3.5" /> },
        ].map((p) => (
          <button
            key={p.id}
            type="button"
            onClick={() => setPillar(p.id)}
            className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-[11px] font-bold transition ${
              pillar === p.id ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:text-kalpe-ink'
            }`}
          >
            {p.icon} {p.label}
          </button>
        ))}
      </div>

      {/* Automatic EPP Replacement & Expiration Dashboard */}
      {pillar === 'VIGENCIA_EPP' && (
        <div className="space-y-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <div className="text-sm font-extrabold">Semáforo Automático de Vigencia y Reposición EPP (Ciclo 180 días)</div>
              <div className="text-[11px] text-kalpe-inkMuted">Calculado automáticamente desde las Actas de Entrega EPP del personal activo.</div>
            </div>
            {onOpenEppDelivery && (
              <button type="button" onClick={onOpenEppDelivery} className="rounded-xl bg-kalpe-primary px-3 py-1.5 font-bold text-kalpe-primaryInk">
                Ir a Renovar EPP
              </button>
            )}
          </div>
          {autoEppExpiryAlerts.length === 0 ? (
            <EmptyState title="Sin entregas EPP registradas aún" subtitle="Registra entregas en la pestaña EPP y Uniformes para activar el control automático de vigencia." />
          ) : (
            <div className="overflow-x-auto rounded-xl border border-kalpe-border">
              <table className="w-full text-left text-xs">
                <thead className="bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                  <tr>
                    <th className="px-3 py-2">Trabajador</th>
                    <th className="px-3 py-2">Artículo EPP / Uniforme</th>
                    <th className="px-3 py-2">Última Entrega</th>
                    <th className="px-3 py-2 text-right">Días</th>
                    <th className="px-3 py-2">Semáforo</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-kalpe-border">
                  {autoEppExpiryAlerts.slice(0, 60).map((a, idx) => (
                    <tr key={`${a.workerCedula}_${a.item}_${idx}`}>
                      <td className="px-3 py-2">
                        <div className="font-bold">{a.workerName}</div>
                        <div className="font-mono text-[10px] text-kalpe-inkMuted">{a.workerCedula} {a.workCenter ? `· ${a.workCenter}` : ''}</div>
                      </td>
                      <td className="px-3 py-2 font-semibold">{a.item}</td>
                      <td className="px-3 py-2 font-mono">{a.lastDate}</td>
                      <td className="px-3 py-2 text-right font-mono font-bold">{a.daysElapsed}d</td>
                      <td className="px-3 py-2">
                        <StatusBadge
                          label={a.state === 'VENCIDO' ? 'VENCIDO (REPONER)' : a.state === 'POR_VENCER' ? 'POR VENCER' : 'VIGENTE'}
                          tone={a.state === 'VENCIDO' ? 'crimson' : a.state === 'POR_VENCER' ? 'amber' : 'emerald'}
                        />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      <SearchFilterBar
        search={search}
        onSearchChange={setSearch}
        placeholder="Buscar trabajador, cédula, acta CSSL, código INPSASEL, riesgo..."
        resultCount={filteredRecords.length}
      >
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
          <option value="TODOS">Estado: Todos</option>
          <option value="VIGENTE">Vigente</option>
          <option value="POR_VENCER">Por Vencer</option>
          <option value="VENCIDO">Vencido</option>
          <option value="ABIERTO">Abierto</option>
          <option value="DECLARADO_INPSASEL">Declarado INPSASEL</option>
          <option value="CERRADO">Cerrado</option>
        </select>
      </SearchFilterBar>

      {filteredRecords.length === 0 ? (
        <EmptyState
          title="Sin registros LOPCYMAT en este filtro"
          subtitle="Registra Notificaciones de Riesgo, Exámenes Médicos, Inducciones, Accidentes INPSASEL o Actas del Comité SSL."
        />
      ) : (
        <div className="space-y-2.5">
          {filteredRecords.map((r) => (
            <div key={r.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
              <div className="space-y-1">
                <div className="flex flex-wrap items-center gap-1.5">
                  <span className="font-mono text-[11px] font-bold text-kalpe-inkMuted">{r.recordDate || r.eventDate}</span>
                  <StatusBadge label={RECORD_TYPE_META[r.recordType || r.category || '']?.label || r.recordType || r.category} tone={(r.recordType || r.category) === 'ACCIDENTE_INCIDENTE' ? 'crimson' : 'primary'} />
                  <StatusBadge
                    label={r.status}
                    tone={r.status === 'VIGENTE' || r.status === 'CERRADO' || r.status === 'DECLARADO_INPSASEL' ? 'emerald' : r.status === 'VENCIDO' || r.status === 'ABIERTO' ? 'crimson' : 'amber'}
                  />
                  {r.medicalFitness && <StatusBadge label={`Aptitud: ${r.medicalFitness}`} tone={r.medicalFitness === 'APTO' ? 'emerald' : 'amber'} />}
                  {r.severity && <StatusBadge label={`Gravedad: ${r.severity}`} tone={r.severity === 'GRAVE' || r.severity === 'MORTAL' ? 'crimson' : 'amber'} />}
                  {r.dueDate && <span className="font-mono text-[10px] text-kalpe-inkMuted">Vence: {r.dueDate}</span>}
                </div>
                <div className="text-sm font-bold">{r.title}</div>
                <div className="text-[11px] text-kalpe-inkMuted">
                  {r.workerName ? `Trabajador: ${r.workerName} (${r.workerCedula || ''})` : 'Registro Corporativo / Sede'}
                  {r.clientName ? ` · Sede: ${r.clientName}` : ''}
                  {r.responsibleName ? ` · Responsable: ${r.responsibleName}` : ''}
                </div>
                {r.recordType === 'ACCIDENTE_INCIDENTE' && (
                  <div className="mt-1 flex flex-wrap gap-2">
                    <span className={`inline-flex items-center gap-1 rounded-lg px-2 py-0.5 text-[10px] font-bold ${r.inpsasel60MinNotified ? 'bg-kalpe-emerald/15 text-kalpe-emerald' : 'bg-kalpe-crimson/15 text-kalpe-crimson'}`}>
                      {r.inpsasel60MinNotified ? <CheckCircle2 className="h-3 w-3" /> : <AlertTriangle className="h-3 w-3" />}
                      Notificación Inmediata 60 min INPSASEL: {r.inpsasel60MinNotified ? 'CUMPLIDA' : 'PENDIENTE'}
                    </span>
                    <span className={`inline-flex items-center gap-1 rounded-lg px-2 py-0.5 text-[10px] font-bold ${r.inpsasel24hDeclared ? 'bg-kalpe-emerald/15 text-kalpe-emerald' : 'bg-kalpe-crimson/15 text-kalpe-crimson'}`}>
                      {r.inpsasel24hDeclared ? <FileCheck2 className="h-3 w-3" /> : <AlertTriangle className="h-3 w-3" />}
                      Declaración Formal 24h INPSASEL: {r.inpsasel24hDeclared ? 'DECLARADA' : 'PENDIENTE'}
                    </span>
                    {r.inpsaselCode && <span className="font-mono text-[10px] font-bold text-kalpe-primary">Código: {r.inpsaselCode}</span>}
                  </div>
                )}
                {r.findings && <div className="text-[11px]">Hallazgos / Riesgos: {r.findings}</div>}
                {r.correctiveActions && <div className="text-[11px] text-kalpe-emerald">Medidas preventivas / correctivas: {r.correctiveActions}</div>}
              </div>
              <div className="flex shrink-0 items-center gap-1.5">
                <button type="button" onClick={() => openModal(r)} className="rounded-lg border border-kalpe-border p-2"><Edit3 className="h-3.5 w-3.5" /></button>
                {roleCaps.canManageSsl && (
                  <button type="button" onClick={() => setDeleteTarget(r)} className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {/* LOPCYMAT Record Modal */}
      <ModalDialog open={modalOpen} title={editing ? 'Editar Registro LOPCYMAT' : 'Nuevo Registro Seguridad y Salud Laboral'} size="lg" onClose={() => setModalOpen(false)}>
        <form onSubmit={handleSave} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Tipo de Registro LOPCYMAT *">
              <select value={recordType} onChange={(e) => setRecordType(e.target.value as SslRecord['recordType'])} className={inputCls}>
                <option value="RIESGO_NOTIFICACION">Notificación de Riesgos (Art. 56 LOPCYMAT)</option>
                <option value="EXAMEN_MEDICO">Examen Médico Pre/Post Empleo o Periódico</option>
                <option value="INDUCCION_CHARLA">Inducción / Charla de Seguridad (16h trimestrales)</option>
                <option value="ACCIDENTE_INCIDENTE">Accidente / Incidente Laboral (INPSASEL 60m / 24h)</option>
                <option value="CSSL_ACTA">Acta Mensual Comité SSL (CSSL)</option>
                <option value="DELEGADO_PREVENCION">Registro / Vigencia Delegado de Prevención</option>
                <option value="VIGENCIA_EPP">Inspección / Vigencia Reposición EPP</option>
              </select>
            </Field>
            <Field label="Estado de Cumplimiento">
              <select value={status} onChange={(e) => setStatus(e.target.value as SslRecord['status'])} className={inputCls}>
                <option value="VIGENTE">Vigente</option>
                <option value="POR_VENCER">Por Vencer</option>
                <option value="VENCIDO">Vencido</option>
                <option value="ABIERTO">Abierto / En Investigación</option>
                <option value="DECLARADO_INPSASEL">Declarado ante INPSASEL</option>
                <option value="CERRADO">Cerrado</option>
              </select>
            </Field>
          </div>

          <Field label="Título / Asunto del Registro *">
            <input required value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Ej: Notificación de riesgos químicos operario / Acta CSSL Mes Marzo" className={inputCls} />
          </Field>

          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Trabajador (opcional)">
              <select
                value={workerId}
                onChange={(e) => {
                  const id = e.target.value;
                  setWorkerId(id);
                  const w = scopedWorkers.find((x) => x.id === id);
                  if (w) {
                    setWorkerName(w.fullName);
                    setWorkerCedula(w.cedula);
                    if (!clientName && w.workCenter) setClientName(w.workCenter);
                  }
                }}
                className={inputCls}
              >
                <option value="">— Registro general / Comité —</option>
                {scopedWorkers.map((w) => (
                  <option key={w.id} value={w.id}>{w.fullName} ({w.cedula})</option>
                ))}
              </select>
            </Field>
            <Field label="Sede / Centro de Trabajo">
              <select value={clientName} onChange={(e) => setClientName(e.target.value)} className={inputCls}>
                <option value="">— Toda la empresa —</option>
                {companyClients.map((c) => <option key={c.id} value={c.name}>{c.name}</option>)}
              </select>
            </Field>
            <Field label="Responsable SSL / Médico / Inspector">
              <input value={responsibleName} onChange={(e) => setResponsibleName(e.target.value)} className={inputCls} />
            </Field>
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Fecha del Registro *">
              <input type="date" required value={recordDate} onChange={(e) => setRecordDate(e.target.value)} className={inputCls} />
            </Field>
            <Field label="Fecha de Vencimiento / Próximo Control">
              <input type="date" value={dueDate} onChange={(e) => setDueDate(e.target.value)} className={inputCls} />
            </Field>
            {recordType === 'EXAMEN_MEDICO' && (
              <Field label="Aptitud Médica Ocupacional">
                <select value={medicalFitness} onChange={(e) => setMedicalFitness(e.target.value as NonNullable<SslRecord['medicalFitness']>)} className={inputCls}>
                  <option value="APTO">Apto</option>
                  <option value="APTO_CON_RESTRICCIONES">Apto con Restricciones</option>
                  <option value="NO_APTO">No Apto</option>
                  <option value="PENDIENTE">Pendiente</option>
                </select>
              </Field>
            )}
          </div>

          {recordType === 'ACCIDENTE_INCIDENTE' && (
            <div className="space-y-2.5 rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson/5 p-3">
              <div className="font-bold text-kalpe-crimson">Cumplimiento Obligatorio INPSASEL (Art. 73 LOPCYMAT)</div>
              <div className="grid gap-3 sm:grid-cols-2">
                <Field label="Gravedad del Evento">
                  <select value={severity} onChange={(e) => setSeverity(e.target.value as NonNullable<SslRecord['severity']>)} className={inputCls}>
                    <option value="INCIDENTE">Incidente (Sin lesión)</option>
                    <option value="LEVE">Accidente Leve</option>
                    <option value="MODERADO">Accidente Moderado</option>
                    <option value="GRAVE">Accidente Grave</option>
                    <option value="MORTAL">Accidente Mortal</option>
                  </select>
                </Field>
                <Field label="N° Constancia / Código INPSASEL">
                  <input value={inpsaselCode} onChange={(e) => setInpsaselCode(e.target.value)} placeholder="Ej: INP-2026-00412" className={inputCls} />
                </Field>
              </div>
              <div className="flex flex-wrap gap-4">
                <label className="flex items-center gap-2 font-semibold">
                  <input type="checkbox" checked={inpsasel60} onChange={(e) => setInpsasel60(e.target.checked)} />
                  Notificación Inmediata en línea (60 minutos) realizada
                </label>
                <label className="flex items-center gap-2 font-semibold">
                  <input type="checkbox" checked={inpsasel24} onChange={(e) => setInpsasel24(e.target.checked)} />
                  Declaración Formal ante INPSASEL (24 horas) realizada
                </label>
              </div>
            </div>
          )}

          <Field label="Hallazgos, Riesgos Identificados o Resumen del Acta">
            <textarea rows={2} value={findings} onChange={(e) => setFindings(e.target.value)} className={inputCls} />
          </Field>
          <Field label="Medidas Preventivas / Acciones Correctivas">
            <textarea rows={2} value={correctiveActions} onChange={(e) => setCorrectiveActions(e.target.value)} className={inputCls} />
          </Field>
          <Field label="Notas adicionales">
            <input value={notes} onChange={(e) => setNotes(e.target.value)} className={inputCls} />
          </Field>

          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">
              {busy ? 'Guardando...' : 'Guardar Registro'}
            </button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Eliminar registro LOPCYMAT"
        message={`¿Eliminar "${deleteTarget?.title || ''}" del historial SSL?`}
        danger
        busy={busy}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={() => {
          if (!deleteTarget) return;
          setBusy(true);
          void deleteSslRecord(db, wsId, deleteTarget.id)
            .then(() => {
              onNotify('Registro LOPCYMAT eliminado.');
              setDeleteTarget(null);
            })
            .catch((err) => onNotify(formatFirestoreError(err), 'error'))
            .finally(() => setBusy(false));
        }}
      />
    </div>
  );
};
