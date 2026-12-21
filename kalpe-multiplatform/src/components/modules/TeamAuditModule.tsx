import React, { useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import QRCode from 'qrcode';
import {
  CheckCircle2,
  Copy,
  Download,
  Eye,
  Plus,
  QrCode,
  Trash2,
  XCircle,
} from 'lucide-react';
import {
  BUILTIN_ROLES,
  type AuditLogEntry,
  type ErpRole,
  type ErpSnapshot,
  type WorkspaceInviteCode,
} from '../../lib/types';
import {
  approveAccessRequest,
  assignWorkspaceMemberCompany,
  createCompanyScopedInviteCode,
  deleteInviteCode,
  rejectAccessRequest,
  removeWorkspaceMember,
  toggleInviteCodeActive,
  updateWorkspaceMemberRole,
} from '../../lib/erpService';
import {
  belongsToCompanyAccessRequest,
  belongsToCompanyInviteCode,
  exportRowsToCsv,
  formatTimestamp,
  normalizeSearch,
} from '../../lib/formatters';
import {
  ConfirmDialog,
  EmptyState,
  Field,
  ModalDialog,
  SearchFilterBar,
  SectionHeader,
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

export const TeamAuditModule: React.FC<Props> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const ws = snapshot.workspace;
  const wsId = ws?.id || '';

  const [tab, setTab] = useState<'codes' | 'requests' | 'members' | 'audit'>('codes');
  const [search, setSearch] = useState('');
  const [auditModuleFilter, setAuditModuleFilter] = useState('TODOS');
  const [showAllMembers, setShowAllMembers] = useState(true);
  const [busy, setBusy] = useState(false);

  const [codeModal, setCodeModal] = useState(false);
  const [qrCodeItem, setQrCodeItem] = useState<WorkspaceInviteCode | null>(null);
  const [qrUrl, setQrUrl] = useState('');
  const [detailLog, setDetailLog] = useState<AuditLogEntry | null>(null);
  const [deleteCodeTarget, setDeleteCodeTarget] = useState<WorkspaceInviteCode | null>(null);

  // Create code form
  const [newRole, setNewRole] = useState<ErpRole>('ALMACEN');
  const [customCode, setCustomCode] = useState('');
  const [areaPos, setAreaPos] = useState('');
  const [maxUses, setMaxUses] = useState('10');

  const companyCodes = useMemo(
    () => snapshot.inviteCodes.filter((c) => belongsToCompanyInviteCode(c, company)),
    [snapshot.inviteCodes, company]
  );
  const companyRequests = useMemo(
    () => snapshot.accessRequests.filter((r) => belongsToCompanyAccessRequest(r, company, snapshot.inviteCodes)),
    [snapshot.accessRequests, company, snapshot.inviteCodes]
  );
  const companyAudit = useMemo(
    () => snapshot.auditLogs.filter((a) => a.companyId === cid),
    [snapshot.auditLogs, cid]
  );

  const filteredAudit = useMemo(() => {
    const q = normalizeSearch(search);
    return companyAudit.filter(
      (a) => (auditModuleFilter === 'TODOS' || a.module === auditModuleFilter) && (!q || normalizeSearch(`${a.action} ${a.documentRef} ${a.summary} ${a.actorName}`).includes(q))
    );
  }, [companyAudit, search, auditModuleFilter]);

  const auditModules = useMemo(() => Array.from(new Set(companyAudit.map((a) => a.module))).sort(), [companyAudit]);

  const membersList = useMemo(() => {
    if (!ws) return [];
    const uids = Array.isArray(ws.memberUids) ? ws.memberUids : [];
    return uids
      .map((uid) => ({
        uid,
        name: ws.memberNames?.[uid] || uid,
        email: ws.memberEmails?.[uid] || '',
        role: ws.memberRoles?.[uid] || 'ALMACEN',
        companyId: ws.memberCompanyIds?.[uid] || '',
        isOwner: ws.ownerUid === uid,
      }))
      .filter((m) => showAllMembers || !cid || m.companyId === cid || m.isOwner);
  }, [ws, showAllMembers, cid]);

  useEffect(() => {
    if (!qrCodeItem) { setQrUrl(''); return; }
    void QRCode.toDataURL(qrCodeItem.code, { width: 220, margin: 2 }).then(setQrUrl).catch(() => setQrUrl(''));
  }, [qrCodeItem]);

  const submitCode = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !ws) return;
    setBusy(true);
    try {
      const code = await createCompanyScopedInviteCode(db, ws.id, ws.name, user, company, {
        assignedRole: newRole,
        customCode,
        areaPosition: areaPos,
        maxUses: parseInt(maxUses, 10) || 5,
      });
      onNotify(`Código exclusivo ${code} creado para ${company.shortName}.`);
      setCodeModal(false);
      setCustomCode('');
      setAreaPos('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error creando código', 'error');
    } finally { setBusy(false); }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Equipo, Códigos Exclusivos y Auditoría"
        subtitle={`Acceso por empresa y bitácora inmutable para ${company?.name || ''}`}
        actions={
          <>
            {tab === 'audit' && (
              <button type="button" onClick={() => exportRowsToCsv(`auditoria_${company?.shortName}.csv`, ['Fecha', 'Módulo', 'Acción', 'Ref', 'Actor', 'Rol', 'Resumen'], filteredAudit.map((a) => [formatTimestamp(a.createdAt), a.module, a.action, a.documentRef, a.actorName, a.actorRole, a.summary]))} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"><Download className="h-3.5 w-3.5" /> CSV</button>
            )}
            <button type="button" onClick={() => setCodeModal(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"><Plus className="h-3.5 w-3.5" /> Nuevo Código {company?.shortName}</button>
          </>
        }
      />

      <TabPills
        active={tab}
        onChange={(id) => { setTab(id as typeof tab); setSearch(''); }}
        tabs={[
          { id: 'codes', label: `Códigos ${company?.shortName || ''}`, count: companyCodes.length },
          { id: 'requests', label: 'Solicitudes', count: companyRequests.filter((r) => r.status === 'PENDIENTE').length },
          { id: 'members', label: 'Miembros y Roles', count: membersList.length },
          { id: 'audit', label: 'Auditoría', count: companyAudit.length },
        ]}
      />

      {tab === 'codes' && (
        companyCodes.length === 0 ? <EmptyState title={`Sin códigos exclusivos para ${company?.shortName || ''}`} subtitle="Genera un código para invitar personal únicamente a esta empresa." /> : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {companyCodes.map((c) => (
              <div key={c.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="font-mono text-base font-extrabold text-kalpe-primary">{c.code}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">{c.assignedRole} {c.areaPosition ? `· ${c.areaPosition}` : ''}</div>
                  </div>
                  <StatusBadge label={c.active ? 'ACTIVO' : 'INACTIVO'} tone={c.active ? 'emerald' : 'neutral'} />
                </div>
                <div className="mt-2 font-mono text-[11px] text-kalpe-inkMuted">Usos: {c.usedCount} / {c.maxUses}</div>
                <div className="mt-3 flex flex-wrap gap-1.5">
                  <button type="button" onClick={() => { void navigator.clipboard.writeText(c.code); onNotify(`Código ${c.code} copiado.`); }} className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2 py-1"><Copy className="h-3 w-3" /> Copiar</button>
                  <button type="button" onClick={() => setQrCodeItem(c)} className="flex items-center gap-1 rounded-lg border border-kalpe-border px-2 py-1"><QrCode className="h-3 w-3" /> QR</button>
                  <button type="button" onClick={() => void toggleInviteCodeActive(db, c.code, !c.active).then(() => onNotify(c.active ? 'Código pausado.' : 'Código reactivado.'))} className="rounded-lg border border-kalpe-border px-2 py-1">{c.active ? 'Pausar' : 'Activar'}</button>
                  <button type="button" onClick={() => setDeleteCodeTarget(c)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3 w-3" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'requests' && (
        companyRequests.length === 0 ? <EmptyState title="Sin solicitudes pendientes" subtitle="Cuando alguien ingrese un código de esta empresa aparecerá aquí para aprobación." /> : (
          <div className="space-y-2.5">
            {companyRequests.map((r) => (
              <div key={r.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex items-center gap-2"><span className="font-bold">{r.applicantName}</span><StatusBadge label={r.status} tone={r.status === 'PENDIENTE' ? 'amber' : r.status === 'APROBADA' ? 'emerald' : 'crimson'} /></div>
                  <div className="text-[11px] text-kalpe-inkMuted">{r.applicantEmail} · Código {r.inviteCode} · Rol {r.requestedRole}</div>
                </div>
                {r.status === 'PENDIENTE' && (
                  <div className="flex gap-1.5">
                    <button type="button" onClick={() => void approveAccessRequest(db, r, cid).then(() => onNotify(`${r.applicantName} aprobado.`))} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-3 py-1.5 font-bold text-white"><CheckCircle2 className="h-3.5 w-3.5" /> Aprobar</button>
                    <button type="button" onClick={() => void rejectAccessRequest(db, r.id, 'Rechazado por Gerencia').then(() => onNotify('Solicitud rechazada.'))} className="flex items-center gap-1 rounded-lg bg-kalpe-crimson px-3 py-1.5 font-bold text-white"><XCircle className="h-3.5 w-3.5" /> Rechazar</button>
                  </div>
                )}
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'members' && (
        <div className="space-y-3">
          <label className="flex items-center gap-2 text-xs">
            <input type="checkbox" checked={showAllMembers} onChange={(e) => setShowAllMembers(e.target.checked)} />
            Mostrar todos los miembros del grupo (desmarca para ver solo {company?.shortName})
          </label>
          <div className="space-y-2.5">
            {membersList.map((m) => (
              <div key={m.uid} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex items-center gap-2"><span className="font-bold">{m.name}</span>{m.isOwner && <StatusBadge label="PROPIETARIO" tone="primary" />}</div>
                  <div className="text-[11px] text-kalpe-inkMuted">{m.email}</div>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <select
                    value={m.role}
                    disabled={m.isOwner}
                    onChange={(e) => void updateWorkspaceMemberRole(db, wsId, m.uid, e.target.value).then(() => onNotify('Rol actualizado.'))}
                    className="rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-[11px]"
                  >
                    {BUILTIN_ROLES.map((br) => <option key={br.code} value={br.code}>{br.code}</option>)}
                  </select>
                  <select
                    value={m.companyId}
                    onChange={(e) => void assignWorkspaceMemberCompany(db, wsId, m.uid, e.target.value).then(() => onNotify('Empresa asignada.'))}
                    className="rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-[11px]"
                  >
                    <option value="">Todas</option>
                    {snapshot.companies.map((c) => <option key={c.id} value={c.id}>{c.shortName}</option>)}
                  </select>
                  {!m.isOwner && (
                    <button type="button" onClick={() => void removeWorkspaceMember(db, wsId, m.uid).then(() => onNotify('Miembro removido.'))} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'audit' && (
        <div className="space-y-3">
          <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar acción, documento, usuario..." resultCount={filteredAudit.length}>
            <select value={auditModuleFilter} onChange={(e) => setAuditModuleFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Módulo: Todos</option>
              {auditModules.map((mod) => <option key={mod} value={mod}>{mod}</option>)}
            </select>
          </SearchFilterBar>
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr><th className="px-4 py-3">Fecha</th><th className="px-4 py-3">Módulo</th><th className="px-4 py-3">Acción</th><th className="px-4 py-3">Usuario</th><th className="px-4 py-3">Resumen</th><th className="px-4 py-3 text-right">Ver</th></tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredAudit.slice(0, 150).map((a) => (
                  <tr key={a.id}>
                    <td className="px-4 py-2.5 text-[11px] text-kalpe-inkMuted">{formatTimestamp(a.createdAt)}</td>
                    <td className="px-4 py-2.5"><StatusBadge label={a.module} tone="neutral" /></td>
                    <td className="px-4 py-2.5 font-mono font-bold">{a.action}</td>
                    <td className="px-4 py-2.5">{a.actorName}</td>
                    <td className="px-4 py-2.5 text-kalpe-inkMuted">{a.summary}</td>
                    <td className="px-4 py-2.5 text-right"><button type="button" onClick={() => setDetailLog(a)} className="rounded-lg border border-kalpe-border p-1.5"><Eye className="h-3.5 w-3.5" /></button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      <ModalDialog open={codeModal} title={`Nuevo Código para ${company?.shortName || ''}`} size="sm" onClose={() => setCodeModal(false)}>
        <form onSubmit={submitCode} className="space-y-3">
          <Field label="Rol asignado"><select value={newRole} onChange={(e) => setNewRole(e.target.value)} className={inputCls}>{BUILTIN_ROLES.map((br) => <option key={br.code} value={br.code}>{br.label}</option>)}</select></Field>
          <Field label="Código personalizado (opcional)"><input value={customCode} onChange={(e) => setCustomCode(e.target.value)} placeholder={`Ej: ${company?.shortName || 'EMP'}-ALM1`} className={inputCls} /></Field>
          <Field label="Área / Puesto"><input value={areaPos} onChange={(e) => setAreaPos(e.target.value)} className={inputCls} /></Field>
          <Field label="Máximo de usos"><input type="number" min="1" max="500" value={maxUses} onChange={(e) => setMaxUses(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setCodeModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Crear código</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={Boolean(qrCodeItem)} title={`QR — ${qrCodeItem?.code || ''}`} size="sm" onClose={() => setQrCodeItem(null)}>
        <div className="space-y-2 text-center text-xs">
          {qrUrl && <img src={qrUrl} alt="QR código" className="mx-auto rounded-xl bg-white p-2 shadow" />}
          <div className="font-mono text-base font-bold text-kalpe-primary">{qrCodeItem?.code}</div>
          <div className="text-kalpe-inkMuted">{qrCodeItem?.label}</div>
        </div>
      </ModalDialog>

      <ModalDialog open={Boolean(detailLog)} title={`Auditoría — ${detailLog?.action || ''}`} size="sm" onClose={() => setDetailLog(null)}>
        {detailLog && (
          <div className="space-y-2 text-xs">
            <div><strong>Fecha:</strong> {formatTimestamp(detailLog.createdAt)}</div>
            <div><strong>Módulo:</strong> {detailLog.module}</div>
            <div><strong>Documento Ref:</strong> {detailLog.documentRef || '—'}</div>
            <div><strong>Actor:</strong> {detailLog.actorName} ({detailLog.actorRole})</div>
            <div><strong>Resumen:</strong> {detailLog.summary}</div>
          </div>
        )}
      </ModalDialog>

      <ConfirmDialog open={Boolean(deleteCodeTarget)} title={`Eliminar código ${deleteCodeTarget?.code || ''}`} message="Los usuarios ya no podrán usarlo para solicitar ingreso." danger busy={busy} onCancel={() => setDeleteCodeTarget(null)} onConfirm={() => { if (!deleteCodeTarget) return; setBusy(true); void deleteInviteCode(db, deleteCodeTarget.code).then(() => { onNotify('Código eliminado.'); setDeleteCodeTarget(null); }).finally(() => setBusy(false)); }} />
    </div>
  );
};
