import React, { useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import QRCode from 'qrcode';
import {
  Ban,
  CheckCircle2,
  Copy,
  Download,
  Eye,
  KeyRound,
  Plus,
  QrCode,
  RotateCcw,
  Shield,
  ShieldCheck,
  Trash2,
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
  type WorkspaceAccessRequest,
  type WorkspaceInviteCode,
} from '../../lib/types';
import {
  MODULE_PERMISSION_CATALOG,
  TOTAL_OPERATIONS_COUNT,
  isOperationGrantedForRole,
} from '../../lib/modulePermissionCatalog';
import {
  approveAccessRequestWithCredential,
  assignWorkspaceMemberCompany,
  blockWorkspaceUser,
  createCompanyScopedInviteCode,
  deleteInviteCode,
  deleteMemberCredential,
  deleteWorkspaceCustomRole,
  rejectAccessRequest,
  removeWorkspaceMember,
  restoreAuditSnapshot,
  saveMemberCredential,
  saveWorkspaceCustomRole,
  toggleInviteCodeActive,
  unblockWorkspaceUser,
  updateWorkspaceMemberRole,
  updateWorkspaceRolePermissions,
} from '../../lib/erpService';
import {
  BUILTIN_ROLE_DEFAULT_MODULE_CODES,
  belongsToCompanyAccessRequest,
  belongsToCompanyInviteCode,
  formatTimestamp,
  getAllowedModuleCodesForRole,
  normalizeSearch,
  resolveCustomRolesList,
} from '../../lib/formatters';
import { formatFirestoreError } from '../../lib/permissions';
import {
  CompanyLogoBadge,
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
import { UniversalExportModal } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onOpenQrScanner?: () => void;
}

const ALL_MODULE_CODES = Array.from(new Set(Object.values(MODULE_CODE_MAP)));

export const TeamAuditModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenQrScanner }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const ws = snapshot.workspace;
  const wsId = ws?.id || '';

  // Exact 3 APK tabs: Equipo | Roles y Áreas | Auditoría
  const [tab, setTab] = useState<'team' | 'roles' | 'audit'>('team');
  const [search, setSearch] = useState('');
  const [auditModuleFilter, setAuditModuleFilter] = useState('TODOS');
  const [showAllMembers, setShowAllMembers] = useState(true);
  const [busy, setBusy] = useState(false);

  const [codeModal, setCodeModal] = useState(false);
  const [exportOpen, setExportOpen] = useState(false);
  const [qrCodeItem, setQrCodeItem] = useState<WorkspaceInviteCode | null>(null);
  const [qrUrl, setQrUrl] = useState('');
  const [detailLog, setDetailLog] = useState<AuditLogEntry | null>(null);
  const [deleteCodeTarget, setDeleteCodeTarget] = useState<WorkspaceInviteCode | null>(null);
  const [confirmSecurityAction, setConfirmSecurityAction] = useState<{
    title: string;
    message: string;
    run: () => Promise<void>;
  } | null>(null);

  // 1-step Approve Access Request + Credential modal
  const [approveTarget, setApproveTarget] = useState<WorkspaceAccessRequest | null>(null);
  const [apRole, setApRole] = useState<ErpRole>('ALMACEN');
  const [apCompanyId, setApCompanyId] = useState(cid);
  const [apUsername, setApUsername] = useState('');
  const [apPassword, setApPassword] = useState('');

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
    canReceivePurchases: false,
    canPayInvoices: false,
    canVoidNotes: false,
    canManageCatalogs: false,
    canManageMaintenance: false,
    canManageQuotes: false,
    canManageSales: false,
    canExportData: true,
  });

  // Built-in Role Matrix selection
  const [matrixRole, setMatrixRole] = useState<ErpRole>('GERENCIA');
  const [showOtherModules, setShowOtherModules] = useState(false);

  // Create code form
  const [newRole, setNewRole] = useState<ErpRole>('ALMACEN');
  const [customCode, setCustomCode] = useState('');
  const [areaPos, setAreaPos] = useState('');
  const [maxUses, setMaxUses] = useState('10');

  // Always resolve customRoles safely (handles both Firestore Map and legacy Array)
  const customRoles = useMemo(() => resolveCustomRolesList(ws), [ws]);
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
  const pendingRequests = useMemo(
    () => companyRequests.filter((r) => r.status === 'PENDIENTE'),
    [companyRequests]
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

  const blockedEntries = useMemo(() => {
    if (!ws) return [];
    const bUids = Array.isArray(ws.blockedUids) ? ws.blockedUids : [];
    const bEmails = Array.isArray(ws.blockedEmails) ? ws.blockedEmails : [];
    const maxLen = Math.max(bUids.length, bEmails.length);
    const list: Array<{ uid: string; email: string }> = [];
    for (let i = 0; i < maxLen; i++) {
      list.push({ uid: bUids[i] || '', email: bEmails[i] || '' });
    }
    return list.filter((x) => x.uid || x.email);
  }, [ws]);

  useEffect(() => {
    if (!qrCodeItem) {
      setQrUrl('');
      return;
    }
    const payload = `KALPE:JOIN:${qrCodeItem.code}`;
    void QRCode.toDataURL(payload, { width: 240, margin: 2 }).then(setQrUrl).catch(() => setQrUrl(''));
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

  const openApproveModal = (req: WorkspaceAccessRequest) => {
    setApproveTarget(req);
    setApRole(req.requestedRole || 'ALMACEN');
    setApCompanyId(req.companyId || cid);
    setApUsername(req.applicantEmail ? req.applicantEmail.split('@')[0].toLowerCase().replace(/[^a-z0-9._-]/g, '') : '');
    setApPassword('');
  };

  const submitApproveWithCred = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!approveTarget) return;
    const comp = snapshot.companies.find((c) => c.id === apCompanyId) || company;
    setBusy(true);
    try {
      await approveAccessRequestWithCredential(
        db,
        approveTarget,
        comp?.id || cid,
        comp?.name || '',
        apRole,
        apUsername,
        apPassword
      );
      onNotify(`${approveTarget.applicantName} aprobado con usuario @${apUsername.toLowerCase()}.`);
      setApproveTarget(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error aprobando solicitud', 'error');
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
      canReceivePurchases: cr?.canReceivePurchases ?? false,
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
    setBusy(true);
    try {
      await saveWorkspaceCustomRole(db, wsId, nextDef);
      onNotify(`Rol personalizado ${cleanCode} guardado.`);
      setRoleModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando rol', 'error');
    } finally {
      setBusy(false);
    }
  };

  const activeMatrixAllowed = useMemo(
    () => getAllowedModuleCodesForRole(ws, matrixRole),
    [ws, matrixRole]
  );

  const toggleBuiltinRoleModule = async (modCode: string) => {
    if (!wsId || matrixRole === 'GERENCIA') return;
    const current = new Set(activeMatrixAllowed);
    if (modCode === 'DASHBOARD') return;
    if (current.has(modCode)) current.delete(modCode);
    else current.add(modCode);
    setBusy(true);
    try {
      await updateWorkspaceRolePermissions(db, wsId, matrixRole, Array.from(current));
      onNotify(`Permiso ${modCode} actualizado para ${matrixRole}.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error actualizando permisos', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleRestoreAudit = async (entry: AuditLogEntry) => {
    if (!wsId) return;
    setBusy(true);
    try {
      await restoreAuditSnapshot(db, wsId, user, role, entry);
      onNotify(`Snapshot ${entry.documentRef || entry.snapshotDocId} restaurado.`);
      setDetailLog(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error restaurando snapshot', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Equipo, Roles y Auditoría"
        subtitle={`Códigos exclusivos por empresa, aprobación de solicitudes con credenciales SHA-256, matriz RBAC y bitácora restaurable de ${company?.name || ''}`}
        actions={
          <>
            {tab === 'audit' && (
              <button
                type="button"
                onClick={() => setExportOpen(true)}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
              >
                <Download className="h-3.5 w-3.5" /> Exportar
              </button>
            )}
            {tab === 'roles' && (
              <button type="button" onClick={() => openRoleForm()} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
                <Plus className="h-3.5 w-3.5" /> Nuevo Rol Personalizado
              </button>
            )}
            {tab === 'team' && (
              <>
                {onOpenQrScanner && (
                  <button type="button" data-tour-id="team_scan_qr_button" onClick={onOpenQrScanner} className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/60 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary">
                    <QrCode className="h-3.5 w-3.5" /> Escanear QR
                  </button>
                )}
                <button type="button" onClick={() => openCredForm()} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                  <KeyRound className="h-3.5 w-3.5" /> Asignar Credencial
                </button>
                <button type="button" onClick={() => setCodeModal(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
                  <Plus className="h-3.5 w-3.5" /> Nuevo Código {company?.shortName}
                </button>
              </>
            )}
          </>
        }
      />

      {/* Exact 3 APK Tabs: Equipo | Roles y Áreas | Auditoría */}
      <div data-tour-id="team_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
          }}
          tabs={[
            { id: 'team', label: 'Equipo', count: membersList.length, icon: <Users className="h-3.5 w-3.5" /> },
            { id: 'roles', label: 'Roles y Áreas', count: BUILTIN_ROLES.length + customRoles.length, icon: <Shield className="h-3.5 w-3.5" /> },
            { id: 'audit', label: 'Auditoría', count: companyAudit.length, icon: <ShieldCheck className="h-3.5 w-3.5" /> },
          ]}
        />
      </div>

      {tab === 'team' && (
        <div className="space-y-5">
          {/* Active Company Banner with Real Logo */}
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
            <div className="flex items-center gap-3">
              <CompanyLogoBadge company={company} size={44} />
              <div>
                <div className="text-[10px] font-bold uppercase tracking-wider text-kalpe-primary">Aislamiento Corporativo Activo</div>
                <div className="text-sm font-extrabold">{company?.name || ws?.name || 'Kalpe ERP'}</div>
                <div className="text-[11px] text-kalpe-inkMuted">RIF: {company?.rif || '—'} · Proyecto: {ws?.name || '—'}</div>
              </div>
            </div>
            <div className="flex flex-wrap gap-2 font-mono text-[11px]">
              <StatusBadge label={`${companyCodes.length} Códigos`} tone="primary" />
              <StatusBadge label={`${pendingRequests.length} Solicitudes`} tone={pendingRequests.length > 0 ? 'amber' : 'neutral'} />
              <StatusBadge label={`${membersList.length} Miembros`} tone="emerald" />
            </div>
          </div>

          {/* 1. Pending Access Requests */}
          <div className="space-y-2">
            <h3 className="text-xs font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
              Solicitudes de Ingreso ({companyRequests.length})
            </h3>
            {companyRequests.length === 0 ? (
              <EmptyState title="Sin solicitudes pendientes" subtitle="Cuando alguien ingrese un código de esta empresa aparecerá aquí para aprobarse en 1 paso." />
            ) : (
              <div className="space-y-2">
                {companyRequests.map((r) => (
                  <div key={r.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="font-bold">{r.applicantName}</span>
                        <StatusBadge label={r.status} tone={r.status === 'PENDIENTE' ? 'amber' : r.status === 'APROBADA' ? 'emerald' : 'crimson'} />
                      </div>
                      <div className="text-[11px] text-kalpe-inkMuted">{r.applicantEmail} · Código {r.inviteCode} · Rol {r.requestedRole}</div>
                    </div>
                    {r.status === 'PENDIENTE' && (
                      <div className="flex gap-1.5">
                        <button type="button" onClick={() => openApproveModal(r)} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-3 py-1.5 font-bold text-white">
                          <CheckCircle2 className="h-3.5 w-3.5" /> Aprobar + Credencial
                        </button>
                        <button type="button" onClick={() => void rejectAccessRequest(db, r.id, 'Rechazado por Gerencia').then(() => onNotify('Solicitud rechazada.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="flex items-center gap-1 rounded-lg bg-kalpe-crimson px-3 py-1.5 font-bold text-white">
                          <XCircle className="h-3.5 w-3.5" /> Rechazar
                        </button>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* 2. Invite Codes */}
          <div className="space-y-2">
            <h3 className="text-xs font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
              Códigos Exclusivos de {company?.shortName || 'Empresa'} ({companyCodes.length})
            </h3>
            {companyCodes.length === 0 ? (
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
                      <button type="button" onClick={() => void toggleInviteCodeActive(db, c.code, !c.active).then(() => onNotify(c.active ? 'Código pausado.' : 'Código reactivado.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="rounded-lg border border-kalpe-border px-2 py-1">{c.active ? 'Pausar' : 'Activar'}</button>
                      <button type="button" onClick={() => setDeleteCodeTarget(c)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3 w-3" /></button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* 3. Active Members */}
          <div className="space-y-2">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="text-xs font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
                Miembros Activos ({membersList.length})
              </h3>
              <label className="flex items-center gap-2 text-xs">
                <input type="checkbox" checked={showAllMembers} onChange={(e) => setShowAllMembers(e.target.checked)} />
                Mostrar todos los miembros del grupo (desmarca para ver solo {company?.shortName})
              </label>
            </div>
            <div className="space-y-2">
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
                      onChange={(e) => void updateWorkspaceMemberRole(db, wsId, m.uid, e.target.value).then(() => onNotify('Rol actualizado.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                      className="rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-[11px]"
                    >
                      {allRoleOptions.map((br) => <option key={br.code} value={br.code}>{br.code}</option>)}
                    </select>
                    <select
                      value={m.companyId}
                      onChange={(e) => void assignWorkspaceMemberCompany(db, wsId, m.uid, e.target.value).then(() => onNotify('Empresa asignada.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                      className="rounded-lg border border-kalpe-border bg-kalpe-surfaceAlt px-2 py-1 text-[11px]"
                    >
                      <option value="">Todas</option>
                      {snapshot.companies.map((c) => <option key={c.id} value={c.id}>{c.shortName}</option>)}
                    </select>
                    <button type="button" onClick={() => openCredForm(m.uid)} className="rounded-lg border border-kalpe-border px-2 py-1 text-[11px] font-semibold" title="Credencial de operador">
                      <KeyRound className="inline h-3 w-3" /> Acceso
                    </button>
                    {!m.isOwner && (
                      <>
                        <button
                          type="button"
                          onClick={() =>
                            setConfirmSecurityAction({
                              title: `Bloquear a ${m.name}`,
                              message: `¿Bloquear a ${m.name} (${m.email})? Perderá acceso inmediato al proyecto en Android, PC, Web y iOS.`,
                              run: async () => {
                                await blockWorkspaceUser(db, wsId, m.uid, m.email);
                                onNotify(`${m.name} bloqueado del proyecto.`);
                              },
                            })
                          }
                          className="flex items-center gap-1 rounded-lg border border-kalpe-amber/50 px-2 py-1 text-[11px] font-bold text-kalpe-amber"
                          title="Bloquear usuario"
                        >
                          <Ban className="h-3 w-3" /> Bloquear
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            setConfirmSecurityAction({
                              title: `Remover miembro`,
                              message: `¿Remover a ${m.name} del equipo de este proyecto?`,
                              run: async () => {
                                await removeWorkspaceMember(db, wsId, m.uid);
                                onNotify('Miembro removido.');
                              },
                            })
                          }
                          className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                          title="Remover"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </>
                    )}
                  </div>
                </div>
              ))}
            </div>
          </div>

          {/* 4. Member Credentials */}
          <div className="space-y-2">
            <h3 className="text-xs font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
              Credenciales de Operador SHA-256 ({snapshot.memberCredentials.length})
            </h3>
            {snapshot.memberCredentials.length === 0 ? (
              <div className="rounded-2xl border border-dashed border-kalpe-border p-4 text-xs text-kalpe-inkMuted">
                Sin credenciales asignadas todavía. Usa "Acceso" en cualquier miembro para habilitar ingreso por usuario/clave.
              </div>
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
                      <button
                        type="button"
                        onClick={() =>
                          setConfirmSecurityAction({
                            title: `Eliminar credencial @${cred.username}`,
                            message: `¿Revocar la credencial de operador de ${cred.memberName}?`,
                            run: async () => {
                              await deleteMemberCredential(db, wsId, cred.memberUid);
                              onNotify('Credencial eliminada.');
                            },
                          })
                        }
                        className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* 5. Blocked Users */}
          {blockedEntries.length > 0 && (
            <div className="space-y-2">
              <h3 className="text-xs font-extrabold uppercase tracking-wider text-kalpe-crimson">
                Usuarios Bloqueados ({blockedEntries.length})
              </h3>
              <div className="space-y-2">
                {blockedEntries.map((b, idx) => (
                  <div key={`${b.uid}_${b.email}_${idx}`} className="flex items-center justify-between rounded-2xl border border-kalpe-crimson/30 bg-kalpe-crimson/5 px-4 py-3 text-xs">
                    <div>
                      <div className="font-bold">{b.email || 'Usuario sin correo'}</div>
                      {b.uid && <div className="font-mono text-[10px] text-kalpe-inkMuted">UID: {b.uid}</div>}
                    </div>
                    <button
                      type="button"
                      onClick={() => void unblockWorkspaceUser(db, wsId, b.uid || null, b.email || null).then(() => onNotify('Usuario desbloqueado.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                      className="rounded-lg border border-kalpe-emerald/60 bg-kalpe-surface px-3 py-1.5 font-bold text-kalpe-emerald"
                    >
                      Desbloquear
                    </button>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}

      {tab === 'roles' && (
        <div className="space-y-5">
          {/* Matrix of Base Built-In Role Permissions */}
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h3 className="text-sm font-extrabold">Matriz de Permisos por Rol Base</h3>
                <p className="text-[11px] text-kalpe-inkMuted">Activa o restringe qué módulos puede ver cada área en Android, Desktop, Web y iOS.</p>
              </div>
              <button
                type="button"
                disabled={matrixRole === 'GERENCIA' || busy}
                onClick={() => {
                  const def = BUILTIN_ROLE_DEFAULT_MODULE_CODES[matrixRole] || Object.values(MODULE_CODE_MAP);
                  void updateWorkspaceRolePermissions(db, wsId, matrixRole, def).then(() => onNotify(`Permisos base restaurados para ${matrixRole}.`)).catch((err) => onNotify(formatFirestoreError(err), 'error'));
                }}
                className="rounded-xl border border-kalpe-border px-3 py-1.5 text-[11px] font-bold disabled:opacity-50"
              >
                Restaurar Defecto
              </button>
            </div>

            <div className="flex flex-wrap gap-1.5">
              {BUILTIN_ROLES.map((br) => (
                <button
                  key={br.code}
                  type="button"
                  onClick={() => setMatrixRole(br.code)}
                  className={`rounded-xl px-3 py-1.5 text-[11px] font-bold ${
                    matrixRole === br.code ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                  }`}
                >
                  {br.code}
                </button>
              ))}
            </div>

            {matrixRole === 'GERENCIA' ? (
              <div className="rounded-xl border border-kalpe-emerald/40 bg-kalpe-emerald/10 p-4 space-y-2">
                <div className="text-sm font-extrabold text-kalpe-emerald">
                  Control Total Activo
                </div>
                <p className="text-xs text-kalpe-ink">
                  {MODULE_PERMISSION_CATALOG.length} de {MODULE_PERMISSION_CATALOG.length} módulos activos · {TOTAL_OPERATIONS_COUNT} operaciones autorizadas sin restricciones.
                </p>
                <p className="text-[11px] text-kalpe-inkMuted">
                  Por seguridad, Gerencia y el Propietario no muestran botones de restricción porque siempre conservan acceso total (crear, editar, aprobar, pagar, recibir, anular, eliminar, exportar y auditar).
                </p>
                <div className="flex flex-wrap gap-1.5 pt-1">
                  {Array.from(new Set(MODULE_PERMISSION_CATALOG.map((g) => g.department))).map((dept) => (
                    <span key={dept} className="rounded-full bg-kalpe-emerald/20 px-2.5 py-0.5 text-[10px] font-bold text-kalpe-emerald">
                      ✓ {dept}
                    </span>
                  ))}
                </div>
              </div>
            ) : (() => {
              const coreDefaults = new Set(BUILTIN_ROLE_DEFAULT_MODULE_CODES[matrixRole] || ['DASHBOARD']);
              const coreGroups = MODULE_PERMISSION_CATALOG.filter(
                (g) => g.code === 'DASHBOARD' || activeMatrixAllowed.has(g.code) || coreDefaults.has(g.code)
              );
              const otherGroups = MODULE_PERMISSION_CATALOG.filter(
                (g) => !coreGroups.some((cg) => cg.code === g.code)
              );
              const renderGroupCard = (group: (typeof MODULE_PERMISSION_CATALOG)[number]) => {
                const enabled = group.code === 'DASHBOARD' || activeMatrixAllowed.has(group.code);
                const locked = group.code === 'DASHBOARD';
                return (
                  <div
                    key={group.code}
                    className={`rounded-xl border p-3 space-y-2 ${enabled ? 'border-kalpe-emerald/40 bg-kalpe-emerald/5' : 'border-kalpe-border bg-kalpe-surfaceAlt/30'}`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <div>
                        <div className="text-xs font-bold">{group.label}</div>
                        <div className="text-[10px] text-kalpe-inkMuted">{group.department}</div>
                      </div>
                      <button
                        type="button"
                        disabled={locked || busy}
                        onClick={() => void toggleBuiltinRoleModule(group.code)}
                        className={`rounded-lg border px-2.5 py-1 text-[10px] font-bold ${enabled ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk' : 'border-kalpe-border text-kalpe-inkMuted'} disabled:opacity-60`}
                      >
                        {enabled ? 'Activo' : 'Activar'}
                      </button>
                    </div>
                    {enabled && (
                      <div className="space-y-1 border-t border-kalpe-border/60 pt-2 pl-2">
                        {group.operations.map((op) => {
                          const ok = isOperationGrantedForRole(op, matrixRole, enabled, null);
                          return (
                            <div key={op.id} className="flex items-center justify-between gap-2 text-[11px]">
                              <div className="min-w-0">
                                <div className="font-medium text-kalpe-ink">{op.label}</div>
                                <div className="text-[10px] text-kalpe-inkMuted">{op.detail}</div>
                              </div>
                              <span className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-bold ${ok ? 'bg-kalpe-emerald/20 text-kalpe-emerald' : 'bg-kalpe-surfaceAlt text-kalpe-inkMuted'}`}>
                                {ok ? 'Permitido' : 'Bloqueado'}
                              </span>
                            </div>
                          );
                        })}
                      </div>
                    )}
                  </div>
                );
              };
              return (
                <div className="space-y-2.5 pt-1">
                  <div className="text-[11px] font-bold uppercase tracking-wider text-kalpe-inkMuted">
                    Módulos del cargo y sus acciones ({coreGroups.length})
                  </div>
                  <div className="grid gap-2.5 md:grid-cols-2">
                    {coreGroups.map(renderGroupCard)}
                  </div>
                  {otherGroups.length > 0 && (
                    <div className="space-y-2 pt-1">
                      <button
                        type="button"
                        onClick={() => setShowOtherModules((v) => !v)}
                        className="w-full rounded-xl border border-kalpe-border px-3 py-2 text-[11px] font-bold hover:border-kalpe-primary"
                      >
                        {showOtherModules ? 'Ocultar otros módulos del ERP' : `Ver / habilitar otros módulos del ERP (${otherGroups.length})`}
                      </button>
                      {showOtherModules && (
                        <div className="grid gap-2.5 md:grid-cols-2">
                          {otherGroups.map(renderGroupCard)}
                        </div>
                      )}
                    </div>
                  )}
                </div>
              );
            })()}
          </div>

          {/* Custom Roles */}
          <div className="space-y-2">
            <h3 className="text-xs font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
              Roles Personalizados ({customRoles.length})
            </h3>
            {customRoles.length === 0 ? (
              <EmptyState title="Sin roles personalizados" subtitle="Crea roles personalizados con permisos granulares por módulo y operación." />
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
                          onClick={() =>
                            setConfirmSecurityAction({
                              title: `Eliminar rol ${cr.code}`,
                              message: `¿Eliminar el rol personalizado "${cr.label}" (${cr.code})?`,
                              run: async () => {
                                await deleteWorkspaceCustomRole(db, wsId, cr.code);
                                onNotify(`Rol ${cr.code} eliminado.`);
                              },
                            })
                          }
                          className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </div>
                    <div className="mt-2 flex flex-wrap gap-1">
                      {(cr.allowedModules || []).map((mod) => <span key={mod} className="rounded bg-kalpe-surfaceAlt px-1.5 py-0.5 font-mono text-[10px]">{mod}</span>)}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {tab === 'audit' && (
        <div className="space-y-3">
          <div data-tour-id="audit_search_input">
            <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar acción, documento, usuario..." resultCount={filteredAudit.length}>
              <select value={auditModuleFilter} onChange={(e) => setAuditModuleFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
                <option value="TODOS">Módulo: Todos</option>
                {auditModules.map((mod) => <option key={mod} value={mod}>{mod}</option>)}
              </select>
            </SearchFilterBar>
          </div>
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr><th className="px-4 py-3">Fecha</th><th className="px-4 py-3">Módulo</th><th className="px-4 py-3">Acción</th><th className="px-4 py-3">Usuario</th><th className="px-4 py-3">Resumen</th><th className="px-4 py-3 text-right">Ver / Snapshot</th></tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredAudit.slice(0, 150).map((a) => (
                  <tr key={a.id}>
                    <td className="px-4 py-2.5 text-[11px] text-kalpe-inkMuted">{formatTimestamp(a.createdAt)}</td>
                    <td className="px-4 py-2.5"><StatusBadge label={a.module} tone="neutral" /></td>
                    <td className="px-4 py-2.5 font-mono font-bold">{a.action}</td>
                    <td className="px-4 py-2.5">{a.actorName}</td>
                    <td className="px-4 py-2.5 text-kalpe-inkMuted">
                      {a.summary}
                      {a.restorable && <span className="ml-1.5 rounded bg-kalpe-primary/15 px-1.5 py-0.5 font-mono text-[9px] font-bold text-kalpe-primary">SNAPSHOT</span>}
                    </td>
                    <td className="px-4 py-2.5 text-right"><button type="button" onClick={() => setDetailLog(a)} className="rounded-lg border border-kalpe-border p-1.5"><Eye className="h-3.5 w-3.5" /></button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Modal 1-step Approve Access Request + Credential */}
      <ModalDialog open={Boolean(approveTarget)} title={`Aprobar Ingreso — ${approveTarget?.applicantName || ''}`} size="sm" onClose={() => setApproveTarget(null)}>
        <form onSubmit={submitApproveWithCred} className="space-y-3 text-xs">
          <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-2.5">
            <div><strong>Correo:</strong> {approveTarget?.applicantEmail}</div>
            <div><strong>Código usado:</strong> {approveTarget?.inviteCode}</div>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Rol asignado *">
              <select value={apRole} onChange={(e) => setApRole(e.target.value)} className={inputCls}>
                {allRoleOptions.map((br) => <option key={br.code} value={br.code}>{br.label}</option>)}
              </select>
            </Field>
            <Field label="Empresa asignada">
              <select value={apCompanyId} onChange={(e) => setApCompanyId(e.target.value)} className={inputCls}>
                {snapshot.companies.map((c) => <option key={c.id} value={c.id}>{c.shortName}</option>)}
              </select>
            </Field>
          </div>
          <Field label="Usuario operador (minúscula) *"><input required minLength={3} value={apUsername} onChange={(e) => setApUsername(e.target.value)} className={inputCls} /></Field>
          <Field label="Contraseña acceso rápido (mín. 4) *"><input required type="password" minLength={4} value={apPassword} onChange={(e) => setApPassword(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setApproveTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-emerald px-4 py-2 font-bold text-white">Aprobar y Activar</button>
          </div>
        </form>
      </ModalDialog>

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
                {allRoleOptions.map((br) => <option key={br.code} value={br.code}>{br.code}</option>)}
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
          <Field label="Módulos y acciones permitidas">
            <div className="space-y-2 max-h-72 overflow-y-auto pr-1">
              {MODULE_PERMISSION_CATALOG.map((group) => {
                const active = group.code === 'DASHBOARD' || rlModules.includes(group.code);
                const actionKeys = Array.from(
                  new Set(group.operations.map((op) => op.configurableAction).filter(Boolean))
                ) as Array<keyof typeof rlPerms>;
                return (
                  <div
                    key={group.code}
                    className={`rounded-xl border p-2.5 space-y-1.5 ${active ? 'border-kalpe-primary/50 bg-kalpe-primary/5' : 'border-kalpe-border'}`}
                  >
                    <label className="flex items-center justify-between gap-2 text-xs font-bold">
                      <span>{group.label} <span className="text-[10px] font-normal text-kalpe-inkMuted">({group.department})</span></span>
                      <input
                        type="checkbox"
                        disabled={group.code === 'DASHBOARD'}
                        checked={active}
                        onChange={() =>
                          setRlModules((prev) =>
                            prev.includes(group.code) ? prev.filter((x) => x !== group.code) : [...prev, group.code]
                          )
                        }
                      />
                    </label>
                    {active && actionKeys.length > 0 && (
                      <div className="space-y-1 border-t border-kalpe-border/60 pt-1.5 pl-2 text-[11px]">
                        {group.operations
                          .filter((op) => op.configurableAction)
                          .map((op) => {
                            const key = op.configurableAction!;
                            return (
                              <label key={op.id} className="flex items-center gap-2">
                                <input
                                  type="checkbox"
                                  checked={Boolean(rlPerms[key])}
                                  onChange={(e) => setRlPerms({ ...rlPerms, [key]: e.target.checked })}
                                />
                                <span>{op.label}</span>
                              </label>
                            );
                          })}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setRoleModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar Rol</button></div>
        </form>
      </ModalDialog>

      <ModalDialog open={Boolean(qrCodeItem)} title={`QR Invitación — ${qrCodeItem?.code || ''}`} size="sm" onClose={() => setQrCodeItem(null)}>
        <div className="space-y-2.5 text-center text-xs">
          {qrUrl && <img src={qrUrl} alt="QR código invitación" className="mx-auto rounded-xl bg-white p-2 shadow" />}
          <div className="font-mono text-base font-bold text-kalpe-primary">{qrCodeItem?.code}</div>
          <div className="font-mono text-[10px] text-kalpe-inkMuted">KALPE:JOIN:{qrCodeItem?.code}</div>
          <div className="text-kalpe-inkMuted">{qrCodeItem?.label}</div>
          <button
            type="button"
            onClick={() => {
              if (!qrCodeItem) return;
              void navigator.clipboard.writeText(`KALPE:JOIN:${qrCodeItem.code}`);
              onNotify('Enlace QR KALPE:JOIN copiado al portapapeles.');
            }}
            className="inline-flex items-center gap-1.5 rounded-xl border border-kalpe-border px-3 py-1.5 text-xs font-bold"
          >
            <Copy className="h-3.5 w-3.5" /> Copiar código QR
          </button>
        </div>
      </ModalDialog>

      <ModalDialog open={Boolean(detailLog)} title={`Auditoría — ${detailLog?.action || ''}`} size="md" onClose={() => setDetailLog(null)}>
        {detailLog && (
          <div className="space-y-3 text-xs">
            <div className="grid gap-1.5 sm:grid-cols-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/40 p-3">
              <div><strong>Fecha:</strong> {formatTimestamp(detailLog.createdAt)}</div>
              <div><strong>Módulo:</strong> {detailLog.module}</div>
              <div><strong>Documento Ref:</strong> {detailLog.documentRef || '—'}</div>
              <div><strong>Actor:</strong> {detailLog.actorName} ({detailLog.actorRole})</div>
            </div>
            <div><strong>Resumen:</strong> {detailLog.summary}</div>
            {detailLog.restoredAt && (
              <div className="rounded-xl border border-kalpe-emerald/40 bg-kalpe-emerald/10 p-2.5 text-kalpe-emerald">
                Restaurado el {detailLog.restoredAt} por {detailLog.restoredBy || 'Gerencia'}.
              </div>
            )}
            {detailLog.snapshotJson && (
              <div className="space-y-1">
                <div className="text-[11px] font-bold text-kalpe-inkMuted">
                  Snapshot ({detailLog.snapshotCollection}/{detailLog.snapshotDocId || 'doc'})
                </div>
                <pre className="max-h-56 overflow-auto rounded-xl border border-kalpe-border bg-kalpe-bg p-3 font-mono text-[10px]">
                  {(() => {
                    try {
                      return JSON.stringify(JSON.parse(detailLog.snapshotJson), null, 2);
                    } catch {
                      return detailLog.snapshotJson;
                    }
                  })()}
                </pre>
              </div>
            )}
            <div className="flex justify-end gap-2">
              {detailLog.restorable && detailLog.snapshotCollection && detailLog.snapshotJson && (
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => void handleRestoreAudit(detailLog)}
                  className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk"
                >
                  <RotateCcw className="h-3.5 w-3.5" /> Restaurar Snapshot
                </button>
              )}
              <button type="button" onClick={() => setDetailLog(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cerrar</button>
            </div>
          </div>
        )}
      </ModalDialog>

      <UniversalExportModal
        open={exportOpen}
        title="Exportación de Auditoría Corporativa"
        subtitle={`Bitácora de eventos, actores y referencias de ${company?.name || ''}`}
        company={company}
        fileBaseName={`auditoria_${company?.shortName || 'kalpe'}`}
        headers={['Fecha', 'Módulo', 'Acción', 'Documento Ref', 'Actor', 'Rol', 'Resumen', 'Restaurable']}
        rows={filteredAudit.map((a) => [
          formatTimestamp(a.createdAt),
          a.module,
          a.action,
          a.documentRef || '',
          a.actorName,
          a.actorRole,
          a.summary,
          a.restorable ? 'SI' : 'NO',
        ])}
        onClose={() => setExportOpen(false)}
        onNotify={onNotify}
      />

      <ConfirmDialog open={Boolean(deleteCodeTarget)} title={`Eliminar código ${deleteCodeTarget?.code || ''}`} message="Los usuarios ya no podrán usarlo para solicitar ingreso." danger busy={busy} onCancel={() => setDeleteCodeTarget(null)} onConfirm={() => { if (!deleteCodeTarget) return; setBusy(true); void deleteInviteCode(db, deleteCodeTarget.code).then(() => { onNotify('Código eliminado.'); setDeleteCodeTarget(null); }).catch((err) => onNotify(formatFirestoreError(err), 'error')).finally(() => setBusy(false)); }} />

      <ConfirmDialog
        open={Boolean(confirmSecurityAction)}
        title={confirmSecurityAction?.title || 'Confirmar acción'}
        message={confirmSecurityAction?.message || ''}
        danger
        busy={busy}
        onCancel={() => setConfirmSecurityAction(null)}
        onConfirm={() => {
          if (!confirmSecurityAction) return;
          setBusy(true);
          void confirmSecurityAction
            .run()
            .then(() => setConfirmSecurityAction(null))
            .catch((err) => onNotify(err instanceof Error ? err.message : 'Error ejecutando acción', 'error'))
            .finally(() => setBusy(false));
        }}
      />
    </div>
  );
};
