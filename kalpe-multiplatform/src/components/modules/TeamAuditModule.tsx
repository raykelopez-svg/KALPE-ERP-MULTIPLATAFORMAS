import React, { useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import QRCode from 'qrcode';
import {
  CheckCircle2,
  Copy,
  Download,
  Eye,
  KeyRound,
  Plus,
  QrCode,
  Shield,
  Trash2,
  UserCheck,
  Users,
  XCircle,
} from 'lucide-react';
import {
  BUILTIN_ROLES,
  MODULE_CODE_MAP,
  type AuditLogEntry,
  type CustomRoleDefinition,
  type ErpRole,
  type ErpSnapshot,
  type WorkspaceInviteCode,
} from '../../lib/types';
import {
  approveAccessRequest,
  assignWorkspaceMemberCompany,
  createCompanyScopedInviteCode,
  deleteInviteCode,
  deleteMemberCredential,
  rejectAccessRequest,
  removeWorkspaceMember,
  saveMemberCredential,
  saveWorkspaceCustomRoles,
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

const ALL_MODULE_CODES = Array.from(new Set(Object.values(MODULE_CODE_MAP)));

export const TeamAuditModule: React.FC<Props> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const ws = snapshot.workspace;
  const wsId = ws?.id || '';

  const [tab, setTab] = useState<'codes' | 'requests' | 'members' | 'credentials' | 'roles' | 'audit'>('codes');
  const [search, setSearch] = useState('');
  const [auditModuleFilter, setAuditModuleFilter] = useState('TODOS');
  const [showAllMembers, setShowAllMembers] = useState(true);
  const [busy, setBusy] = useState(false);

  const [codeModal, setCodeModal] = useState(false);
  const [qrCodeItem, setQrCodeItem] = useState<WorkspaceInviteCode | null>(null);
  const [qrUrl, setQrUrl] = useState('');
  const [detailLog, setDetailLog] = useState<AuditLogEntry | null>(null);
  const [deleteCodeTarget, setDeleteCodeTarget] = useState<WorkspaceInviteCode | null>(null);

  // Credential modal
  const [credModal, setCredModal] = useState(false);
  const [crUid, setCrUid] = useState('');
  const [crUsername, setCrUsername] = useState('');
  const [crPassword, setCrPassword] = useState('');
  const [crRole, setCrRole] = useState<ErpRole>('ALMACEN');
  const [crCompanyId, setCrCompanyId] = useState(cid);
  const [crActive, setCrActive] = useState(true);

  // Custom role modal
  const [roleModal, setRoleModal] = useState(false);
  const [editCustomRole, setEditCustomRole] = useState<CustomRoleDefinition | null>(null);
  const [rlCode, setRlCode] = useState('');
  const [rlLabel, setRlLabel] = useState('');
  const [rlDesc, setRlDesc] = useState('');
  const [rlModules, setRlModules] = useState<string[]>(['DASHBOARD', 'NOTES']);
  const [rlPerms, setRlPerms] = useState({
    canApprovePurchases: false,
    canPayInvoices: false,
    canVoidNotes: false,
    canManageCatalogs: false,
    canManageMaintenance: false,
    canManageQuotes: false,
    canManageSales: false,
    canExportData: true,
  });

  // Create code form
  const [newRole, setNewRole] = useState<ErpRole>('ALMACEN');
  const [customCode, setCustomCode] = useState('');
  const [areaPos, setAreaPos] = useState('');
  const [maxUses, setMaxUses] = useState('10');

  const customRoles = ws?.customRoles || [];
  const allRoleOptions = useMemo(
    () => [
      ...BUILTIN_ROLES,
      ...customRoles.map((cr) => ({ code: cr.code, label: `${cr.label} (Personalizado)` })),
    ],
    [customRoles]
  );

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
      (a) =>
        (auditModuleFilter === 'TODOS' || a.module === auditModuleFilter) &&
        (!q || normalizeSearch(`${a.action} ${a.documentRef} ${a.summary} ${a.actorName}`).includes(q))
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
    if (!qrCodeItem) {
      setQrUrl('');
      return;
    }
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
    } finally {
      setBusy(false);
    }
  };

  const openCredForm = (memberUid?: string) => {
    const m = membersList.find((x) => x.uid === memberUid) || membersList[0];
    const existing = snapshot.memberCredentials.find((c) => c.memberUid === (m?.uid || ''));
    setCrUid(m?.uid || '');
    setCrUsername(existing?.username || (m?.email ? m.email.split('@')[0].toLowerCase().replace(/[^a-z0-9._-]/g, '') : ''));
    setCrPassword('');
    setCrRole(existing?.assignedRole || m?.role || 'ALMACEN');
    setCrCompanyId(existing?.companyId || m?.companyId || cid);
    setCrActive(existing?.active ?? true);
    setCredModal(true);
  };

  const submitCred = async (e: React.FormEvent) => {
    e.preventDefault();
    const member = membersList.find((m) => m.uid === crUid);
    if (!member || !wsId) return;
    const comp = snapshot.companies.find((c) => c.id === crCompanyId) || company;
    setBusy(true);
    try {
      await saveMemberCredential(db, wsId, {
        memberUid: member.uid,
        memberEmail: member.email,
        memberName: member.name,
        companyId: comp?.id || cid,
        companyName: comp?.name || '',
        username: crUsername,
        rawPassword: crPassword,
        assignedRole: crRole,
        active: crActive,
      });
      onNotify(`Credencial de operador asignada a ${member.name}.`);
      setCredModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando credencial', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openRoleForm = (cr?: CustomRoleDefinition) => {
    setEditCustomRole(cr || null);
    setRlCode(cr?.code || '');
    setRlLabel(cr?.label || '');
    setRlDesc(cr?.description || '');
    setRlModules(cr?.allowedModules?.length ? cr.allowedModules : ['DASHBOARD', 'NOTES']);
    setRlPerms({
      canApprovePurchases: cr?.canApprovePurchases ?? false,
      canPayInvoices: cr?.canPayInvoices ?? false,
      canVoidNotes: cr?.canVoidNotes ?? false,
      canManageCatalogs: cr?.canManageCatalogs ?? false,
      canManageMaintenance: cr?.canManageMaintenance ?? false,
      canManageQuotes: cr?.canManageQuotes ?? false,
      canManageSales: cr?.canManageSales ?? false,
      canExportData: cr?.canExportData ?? true,
    });
    setRoleModal(true);
  };

  const submitCustomRole = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId) return;
    const cleanCode = rlCode.trim().toUpperCase().replace(/[^A-Z0-9_]/g, '_');
    if (cleanCode.length < 3) {
      onNotify('Código de rol mínimo 3 caracteres.', 'error');
      return;
    }
    const nextDef: CustomRoleDefinition = {
      code: cleanCode,
      label: rlLabel.trim() || cleanCode,
      description: rlDesc.trim(),
      allowedModules: rlModules,
      ...rlPerms,
    };
    const nextList = editCustomRole
      ? customRoles.map((r) => (r.code === editCustomRole.code ? nextDef : r))
      : [...customRoles.filter((r) => r.code !== cleanCode), nextDef];
    setBusy(true);
    try {
      await saveWorkspaceCustomRoles(db, wsId, nextList);
      onNotify(`Rol personalizado ${cleanCode} guardado.`);
      setRoleModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando rol', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Seguridad, Equipo, Roles y Auditoría"
        subtitle={`Códigos exclusivos por empresa, credenciales de operador, roles personalizados y bitácora de ${company?.name || ''}`}
        actions={
          <>
            {tab === 'audit' && (
              <button
                type="button"
                onClick={() => exportRowsToCsv(`auditoria_${company?.shortName}.csv`, ['Fecha', 'Módulo', 'Acción', 'Ref', 'Actor', 'Rol', 'Resumen'], filteredAudit.map((a) => [formatTimestamp(a.createdAt), a.module, a.action, a.documentRef, a.actorName, a.actorRole, a.summary]))}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
              >
                <Download className="h-3.5 w-3.5" /> CSV
              </button>
            )}
            {tab === 'credentials' && (
              <button type="button" onClick={() => openCredForm()} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
                <Plus className="h-3.5 w-3.5" /> Asignar Credencial
              </button>
            )}
            {tab === 'roles' && (
              <button type="button" onClick={() => openRoleForm()} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
                <Plus className="h-3.5 w-3.5" /> Nuevo Rol Personalizado
              </button>
            )}
            {(tab === 'codes' || tab === 'requests' || tab === 'members') && (
              <button type="button" onClick={() => setCodeModal(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
                <Plus className="h-3.5 w-3.5" /> Nuevo Código {company?.shortName}
              </button>
            )}
          </>
        }
      />

      <TabPills
        active={tab}
        onChange={(id) => {
          setTab(id as typeof tab);
          setSearch('');
        }}
        tabs={[
          { id: 'codes', label: `Códigos ${company?.shortName || ''}`, count: companyCodes.length, icon: <QrCode className="h-3.5 w-3.5" /> },
          { id: 'requests', label: 'Solicitudes', count: companyRequests.filter((r) => r.status === 'PENDIENTE').length, icon: <UserCheck className="h-3.5 w-3.5" /> },
          { id: 'members', label: 'Miembros', count: membersList.length, icon: <Users className="h-3.5 w-3.5" /> },
          { id: 'credentials', label: 'Credenciales Operador', count: snapshot.memberCredentials.length, icon: <KeyRound className="h-3.5 w-3.5" /> },
          { id: 'roles', label: 'Roles Personalizados', count: customRoles.length, icon: <Shield className="h-3.5 w-3.5" /> },
          { id: 'audit', label: 'Auditoría', count: companyAudit.length },
        ]}
      />

      {tab === 'codes' && (
        companyCodes.length === 0 ? (
          <EmptyState title={`Sin códigos exclusivos para ${company?.shortName || ''}`} subtitle="Genera un código para invitar personal únicamente a esta empresa." />
        ) : (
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
        companyRequests.length === 0 ? (
          <EmptyState title="Sin solicitudes pendientes" subtitle="Cuando alguien ingrese un código de esta empresa aparecerá aquí para aprobación." />
        ) : (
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
                    {allRoleOptions.map((br) => <option key={br.code} value={br.code}>{br.code}</option>)}
                  </select>
                  <select
                    value={m.companyId}
                    onChange={(e) => void assignWorkspaceMemberCompany(db, wsId, m.uid, e.target.value).then(() => onNotify('Empresa asignada.'))}
                    className="rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-[11px]"
                  >
                    <option value="">Todas</option>
                    {snapshot.companies.map((c) => <option key={c.id} value={c.id}>{c.shortName}</option>)}
                  </select>
                  <button type="button" onClick={() => openCredForm(m.uid)} className="rounded-lg border border-kalpe-border px-2 py-1 text-[11px] font-semibold" title="Credencial de operador">
                    <KeyRound className="inline h-3 w-3" /> Acceso
                  </button>
                  {!m.isOwner && (
                    <button type="button" onClick={() => void removeWorkspaceMember(db, wsId, m.uid).then(() => onNotify('Miembro removido.'))} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'credentials' && (
        snapshot.memberCredentials.length === 0 ? (
          <EmptyState title="Sin credenciales de operador asignadas" subtitle="Crea usuario y contraseña SHA-256 para acceso rápido de operadores aprobados." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {snapshot.memberCredentials.map((cred) => (
              <div key={cred.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between">
                  <div>
                    <div className="font-mono text-sm font-extrabold text-kalpe-primary">@{cred.username}</div>
                    <div className="font-bold">{cred.memberName}</div>
                    <div className="text-[10px] text-kalpe-inkMuted">{cred.memberEmail}</div>
                  </div>
                  <StatusBadge label={cred.active ? 'ACTIVO' : 'PAUSADO'} tone={cred.active ? 'emerald' : 'neutral'} />
                </div>
                <div className="mt-2 text-[11px] text-kalpe-inkMuted">Rol: <strong>{cred.assignedRole}</strong> · Empresa: {cred.companyName || 'Todas'}</div>
                <div className="mt-3 flex justify-end gap-1.5">
                  <button type="button" onClick={() => openCredForm(cred.memberUid)} className="rounded-lg border border-kalpe-border px-2.5 py-1 text-[11px] font-bold">Cambiar Clave</button>
                  <button type="button" onClick={() => void deleteMemberCredential(db, wsId, cred.memberUid).then(() => onNotify('Credencial eliminada.'))} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'roles' && (
        customRoles.length === 0 ? (
          <EmptyState title="Sin roles personalizados" subtitle="Define roles granulares con permisos exactos por módulo y operación." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2">
            {customRoles.map((cr) => (
              <div key={cr.code} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between">
                  <div>
                    <div className="font-mono font-extrabold text-kalpe-primary">{cr.code}</div>
                    <div className="font-bold">{cr.label}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">{cr.description || 'Sin descripción'}</div>
                  </div>
                  <div className="flex gap-1">
                    <button type="button" onClick={() => openRoleForm(cr)} className="rounded-lg border border-kalpe-border px-2 py-1 text-[11px] font-bold">Editar</button>
                    <button
                      type="button"
                      onClick={() => void saveWorkspaceCustomRoles(db, wsId, customRoles.filter((x) => x.code !== cr.code)).then(() => onNotify('Rol eliminado.'))}
                      className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
                <div className="mt-2 flex flex-wrap gap-1">
                  {cr.allowedModules.map((mod) => <span key={mod} className="rounded bg-kalpe-surfaceAlt px-1.5 py-0.5 font-mono text-[10px]">{mod}</span>)}
                </div>
              </div>
            ))}
          </div>
        )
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

      {/* Modal Nuevo Código */}
      <ModalDialog open={codeModal} title={`Nuevo Código para ${company?.shortName || ''}`} size="sm" onClose={() => setCodeModal(false)}>
        <form onSubmit={submitCode} className="space-y-3">
          <Field label="Rol asignado">
            <select value={newRole} onChange={(e) => setNewRole(e.target.value)} className={inputCls}>
              {allRoleOptions.map((br) => <option key={br.code} value={br.code}>{br.label}</option>)}
            </select>
          </Field>
          <Field label="Código personalizado (opcional)"><input value={customCode} onChange={(e) => setCustomCode(e.target.value)} placeholder={`Ej: ${company?.shortName || 'EMP'}-ALM1`} className={inputCls} /></Field>
          <Field label="Área / Puesto"><input value={areaPos} onChange={(e) => setAreaPos(e.target.value)} className={inputCls} /></Field>
          <Field label="Máximo de usos"><input type="number" min="1" max="500" value={maxUses} onChange={(e) => setMaxUses(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setCodeModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Crear código</button></div>
        </form>
      </ModalDialog>

      {/* Modal Credencial Operador */}
      <ModalDialog open={credModal} title="Credencial de Operador (SHA-256)" size="sm" onClose={() => setCredModal(false)}>
        <form onSubmit={submitCred} className="space-y-3">
          <Field label="Miembro del Proyecto *">
            <select required value={crUid} onChange={(e) => setCrUid(e.target.value)} className={inputCls}>
              {membersList.map((m) => <option key={m.uid} value={m.uid}>{m.name} ({m.email})</option>)}
            </select>
          </Field>
          <Field label="Usuario (minúscula, sin espacios) *"><input required minLength={3} value={crUsername} onChange={(e) => setCrUsername(e.target.value)} className={inputCls} /></Field>
          <Field label="Nueva Contraseña (mín. 4 caracteres) *"><input required type="password" minLength={4} value={crPassword} onChange={(e) => setCrPassword(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Rol">
              <select value={crRole} onChange={(e) => setCrRole(e.target.value)} className={inputCls}>
                {BUILTIN_ROLES.map((br) => <option key={br.code} value={br.code}>{br.code}</option>)}
              </select>
            </Field>
            <Field label="Empresa asignada">
              <select value={crCompanyId} onChange={(e) => setCrCompanyId(e.target.value)} className={inputCls}>
                {snapshot.companies.map((c) => <option key={c.id} value={c.id}>{c.shortName}</option>)}
              </select>
            </Field>
          </div>
          <label className="flex items-center gap-2 text-xs"><input type="checkbox" checked={crActive} onChange={(e) => setCrActive(e.target.checked)} /> Credencial activa</label>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setCredModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      {/* Modal Rol Personalizado */}
      <ModalDialog open={roleModal} title={editCustomRole ? `Editar Rol ${editCustomRole.code}` : 'Nuevo Rol Personalizado'} size="lg" onClose={() => setRoleModal(false)}>
        <form onSubmit={submitCustomRole} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código Rol (MAYÚSCULAS) *"><input required disabled={Boolean(editCustomRole)} value={rlCode} onChange={(e) => setRlCode(e.target.value.toUpperCase())} placeholder="SUPERVISOR_SEDE" className={inputCls} /></Field>
            <Field label="Nombre Visible *"><input required value={rlLabel} onChange={(e) => setRlLabel(e.target.value)} placeholder="Supervisor de Sede" className={inputCls} /></Field>
          </div>
          <Field label="Descripción"><input value={rlDesc} onChange={(e) => setRlDesc(e.target.value)} className={inputCls} /></Field>
          <Field label="Módulos Permitidos">
            <div className="flex flex-wrap gap-1.5">
              {ALL_MODULE_CODES.map((mod) => {
                const active = rlModules.includes(mod);
                return (
                  <button
                    key={mod}
                    type="button"
                    onClick={() => setRlModules((prev) => (prev.includes(mod) ? prev.filter((x) => x !== mod) : [...prev, mod]))}
                    className={`rounded-lg border px-2.5 py-1 font-mono text-[10px] font-bold ${active ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border'}`}
                  >
                    {mod}
                  </button>
                );
              })}
            </div>
          </Field>
          <Field label="Permisos Granulares de Acción">
            <div className="grid gap-2 sm:grid-cols-2 text-xs">
              <label className="flex items-center gap-2"><input type="checkbox" checked={rlPerms.canApprovePurchases} onChange={(e) => setRlPerms({ ...rlPerms, canApprovePurchases: e.target.checked })} /> Aprobar Órdenes de Compra</label>
              <label className="flex items-center gap-2"><input type="checkbox" checked={rlPerms.canPayInvoices} onChange={(e) => setRlPerms({ ...rlPerms, canPayInvoices: e.target.checked })} /> Pagar Facturas CxP</label>
              <label className="flex items-center gap-2"><input type="checkbox" checked={rlPerms.canVoidNotes} onChange={(e) => setRlPerms({ ...rlPerms, canVoidNotes: e.target.checked })} /> Anular Notas de Entrega</label>
              <label className="flex items-center gap-2"><input type="checkbox" checked={rlPerms.canManageCatalogs} onChange={(e) => setRlPerms({ ...rlPerms, canManageCatalogs: e.target.checked })} /> Gestionar Catálogos y Sedes</label>
              <label className="flex items-center gap-2"><input type="checkbox" checked={rlPerms.canManageMaintenance} onChange={(e) => setRlPerms({ ...rlPerms, canManageMaintenance: e.target.checked })} /> Gestionar Maquinaria</label>
              <label className="flex items-center gap-2"><input type="checkbox" checked={rlPerms.canManageQuotes} onChange={(e) => setRlPerms({ ...rlPerms, canManageQuotes: e.target.checked })} /> Gestionar Cotizaciones</label>
              <label className="flex items-center gap-2"><input type="checkbox" checked={rlPerms.canManageSales} onChange={(e) => setRlPerms({ ...rlPerms, canManageSales: e.target.checked })} /> Gestionar Ventas</label>
              <label className="flex items-center gap-2"><input type="checkbox" checked={rlPerms.canExportData} onChange={(e) => setRlPerms({ ...rlPerms, canExportData: e.target.checked })} /> Exportar Reportes CSV/PDF</label>
            </div>
          </Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setRoleModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar Rol</button></div>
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
