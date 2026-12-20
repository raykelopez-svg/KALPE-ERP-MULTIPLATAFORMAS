import React, { useEffect, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import QRCode from 'qrcode';
import { Plus, QrCode, CheckCircle2, XCircle, Copy, Power } from 'lucide-react';
import type { ErpRole, ErpSnapshot } from '../lib/types';
import {
  approveAccessRequest,
  createCompanyScopedInviteCode,
  createGenericWorkspaceRecord,
  rejectAccessRequest,
  toggleInviteCodeActive,
  updateGenericWorkspaceRecord,
} from '../lib/erpService';
import {
  belongsToCompanyInviteCode,
  formatTimestamp,
  formatUsd,
  getCompanyScopedWorkers,
  nowTimeHm,
  todayIso,
} from '../lib/formatters';
import { EmptyState, ModalDialog, SectionHeader, StatusBadge, TabPills } from './UiPrimitives';

interface ModuleProps {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const HrModule: React.FC<ModuleProps> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const [tab, setTab] = useState<'workers' | 'payroll' | 'recruitment' | 'epp'>('workers');
  const [open, setOpen] = useState(false);
  const [fullName, setFullName] = useState('');
  const [cedula, setCedula] = useState('');
  const [workerRole, setWorkerRole] = useState('OPERARIO');
  const [workCenter, setWorkCenter] = useState('');

  const scopedWorkers = getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, company?.id || '');
  const payroll = snapshot.payrollRecords.filter((p) => p.companyId === company?.id);
  const candidates = snapshot.candidates.filter((c) => c.companyId === company?.id);
  const epps = snapshot.eppRecords.filter((e) => e.companyId === company?.id);

  return (
    <div>
      <SectionHeader
        title="RRHH, Nómina, Selección y EPP"
        subtitle={`Personal aislado de ${company?.shortName || '—'} (incluye préstamos interempresa activos únicamente)`}
        actions={
          <button onClick={() => setOpen(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
            <Plus className="h-4 w-4" /> Nuevo Trabajador
          </button>
        }
      />

      <TabPills
        active={tab}
        onChange={(id) => setTab(id as typeof tab)}
        tabs={[
          { id: 'workers', label: 'Personal', count: scopedWorkers.length },
          { id: 'payroll', label: 'Nómina', count: payroll.length },
          { id: 'recruitment', label: 'Selección', count: candidates.length },
          { id: 'epp', label: 'EPP y Uniformes', count: epps.length },
        ]}
      />

      {tab === 'workers' && (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {scopedWorkers.map((w) => (
            <div key={w.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div className="flex items-center justify-between gap-2">
                <span className="font-mono text-[11px] text-kalpe-inkMuted">{w.cedula}</span>
                {w.isLoanedIn ? (
                  <StatusBadge label={`PRÉSTAMO (${w.loanOriginCompany})`} tone="amber" />
                ) : (
                  <StatusBadge label={w.status} tone={w.status === 'ACTIVO' ? 'emerald' : 'neutral'} />
                )}
              </div>
              <div className="mt-1.5 text-sm font-bold">{w.fullName}</div>
              <div className="text-kalpe-inkMuted">{w.role} · {w.workCenter || 'Sede Principal'}</div>
              <div className="mt-2 font-mono text-[10px] text-kalpe-inkMuted">
                Tallas: Camisa {w.shirtSize || '—'} · Pant. {w.pantsSize || '—'} · Botas {w.bootSize || '—'}
              </div>
            </div>
          ))}
        </div>
      )}

      {tab === 'payroll' &&
        (payroll.length === 0 ? (
          <EmptyState title="Sin registros de nómina" subtitle="Los recibos de nómina y liquidaciones de esta empresa aparecerán aquí." />
        ) : (
          <div className="space-y-2">
            {payroll.map((p) => (
              <div key={p.id} className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="font-bold">{p.workerName}</div>
                  <div className="text-kalpe-inkMuted">{p.periodLabel} · {p.role}</div>
                </div>
                <div className="text-right">
                  <div className="font-mono font-bold">{formatUsd(p.netPayUsd)}</div>
                  <StatusBadge label={p.status} tone={p.status === 'PAGADA' ? 'emerald' : 'primary'} />
                </div>
              </div>
            ))}
          </div>
        ))}

      {tab === 'recruitment' && (
        <div className="space-y-2">
          {candidates.map((c) => (
            <div key={c.id} className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div>
                <div className="font-bold">{c.fullName}</div>
                <div className="text-kalpe-inkMuted">{c.targetRole} · {c.phone || c.email}</div>
              </div>
              <StatusBadge label={c.stage} tone="primary" />
            </div>
          ))}
        </div>
      )}

      {tab === 'epp' && (
        <div className="space-y-2">
          {epps.map((e) => (
            <div key={e.id} className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div>
                <div className="font-mono font-bold">{e.controlNumber} · {e.itemDescription}</div>
                <div className="text-kalpe-inkMuted">{e.workerName} · Talla {e.size} · Cant. {e.quantity}</div>
              </div>
              <StatusBadge label={e.recordType} tone={e.recordType === 'ENTREGA' ? 'amber' : 'emerald'} />
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={open} title={`Nuevo trabajador en ${company?.shortName || ''}`} onClose={() => setOpen(false)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!company || !snapshot.workspace) return;
            await createGenericWorkspaceRecord(db, snapshot.workspace.id, 'workers', 'wrk', {
              userId: user.uid,
              companyId: company.id,
              companyName: company.name,
              cedula: cedula.trim().toUpperCase(),
              fullName: fullName.trim(),
              role: workerRole.trim(),
              workCenter: workCenter.trim() || company.warehouseName,
              status: 'ACTIVO',
              hireDate: todayIso(),
              exitDate: '',
              shirtSize: 'M',
              pantsSize: '32',
              bootSize: '41',
            });
            setOpen(false);
            setFullName('');
            setCedula('');
            onNotify(`Trabajador registrado en ${company.shortName}.`);
          }}
          className="space-y-3 text-xs"
        >
          <input required value={fullName} onChange={(e) => setFullName(e.target.value)} placeholder="Nombre completo *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input required value={cedula} onChange={(e) => setCedula(e.target.value)} placeholder="Cédula (ej. V-20123456) *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono" />
          <input value={workerRole} onChange={(e) => setWorkerRole(e.target.value)} placeholder="Cargo" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input value={workCenter} onChange={(e) => setWorkCenter(e.target.value)} placeholder="Centro de trabajo" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};

export const ReceptionModule: React.FC<ModuleProps> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const logs = snapshot.receptionLogs.filter((l) => l.companyId === company?.id);
  const [open, setOpen] = useState(false);
  const [logType, setLogType] = useState<'VISITANTE' | 'LLAMADA' | 'CORRESPONDENCIA' | 'PAQUETE' | 'CITA'>('VISITANTE');
  const [personName, setPersonName] = useState('');
  const [targetPerson, setTargetPerson] = useState('');
  const [subject, setSubject] = useState('');

  return (
    <div>
      <SectionHeader
        title="Recepción Independiente"
        subtitle={`Bitácora exclusiva de visitantes, llamadas, correspondencia y paquetes de ${company?.shortName || '—'}`}
        actions={
          <button onClick={() => setOpen(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
            <Plus className="h-4 w-4" /> Registrar Entrada
          </button>
        }
      />
      {logs.length === 0 ? (
        <EmptyState title="Sin registros en Recepción" subtitle="Registra visitantes, llamadas o entregas recibidas en sede." />
      ) : (
        <div className="space-y-2.5">
          {logs.map((l) => (
            <div key={l.id} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div>
                <div className="flex items-center gap-2">
                  <StatusBadge label={l.logType} tone="primary" />
                  <span className="font-mono text-kalpe-inkMuted">{l.logDate || ''} {l.entryTime}</span>
                </div>
                <div className="mt-1 font-bold">{l.personName} → {l.targetPerson || 'Recepción'}</div>
                <div className="text-kalpe-inkMuted">{l.subject}</div>
              </div>
              <div className="flex items-center gap-2">
                <StatusBadge label={l.status} tone={l.status === 'CERRADO' || l.status === 'ATENDIDO' ? 'emerald' : 'amber'} />
                {l.status === 'EN_ESPERA' && (
                  <button
                    onClick={async () => {
                      if (!snapshot.workspace) return;
                      await updateGenericWorkspaceRecord(db, snapshot.workspace.id, 'reception_logs', l.id, {
                        status: 'ATENDIDO',
                        exitTime: nowTimeHm(),
                      });
                      onNotify('Registro marcado como atendido.');
                    }}
                    className="rounded-xl bg-kalpe-emerald px-3 py-1.5 font-bold text-white"
                  >
                    Atendido
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={open} title="Nuevo Registro de Recepción" onClose={() => setOpen(false)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!company || !snapshot.workspace) return;
            await createGenericWorkspaceRecord(db, snapshot.workspace.id, 'reception_logs', 'rcp', {
              userId: user.uid,
              companyId: company.id,
              logDate: todayIso(),
              entryTime: nowTimeHm(),
              exitTime: '',
              logType,
              direction: 'ENTRADA',
              personName: personName.trim(),
              organization: '',
              phone: '',
              targetPerson: targetPerson.trim(),
              subject: subject.trim(),
              status: 'EN_ESPERA',
              recordedBy: (user.displayName || user.email || 'Recepción').slice(0, 100),
              notes: '',
            });
            setOpen(false);
            setPersonName('');
            setTargetPerson('');
            setSubject('');
            onNotify('Entrada registrada en Recepción.');
          }}
          className="space-y-3 text-xs"
        >
          <select value={logType} onChange={(e) => setLogType(e.target.value as typeof logType)} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2">
            <option value="VISITANTE">Visitante</option>
            <option value="LLAMADA">Llamada</option>
            <option value="CORRESPONDENCIA">Correspondencia</option>
            <option value="PAQUETE">Paquete</option>
            <option value="CITA">Cita</option>
          </select>
          <input required value={personName} onChange={(e) => setPersonName(e.target.value)} placeholder="Persona / Remitente *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input value={targetPerson} onChange={(e) => setTargetPerson(e.target.value)} placeholder="Dirigido a..." className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input required value={subject} onChange={(e) => setSubject(e.target.value)} placeholder="Asunto *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Registrar</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};

export const SalesModule: React.FC<ModuleProps> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const opps = snapshot.salesOpportunities.filter((o) => o.companyId === company?.id);
  const [tab, setTab] = useState<'crm' | 'market'>('crm');
  const [open, setOpen] = useState(false);
  const [clientName, setClientName] = useState('');
  const [amount, setAmount] = useState('');
  const [scope, setScope] = useState('');

  return (
    <div>
      <SectionHeader
        title="Ventas (CRM) y Market B2B"
        subtitle={`Propuestas comerciales de ${company?.shortName || '—'} y catálogo conectado de proveedores`}
        actions={
          <button onClick={() => setOpen(true)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk">
            <Plus className="h-4 w-4" /> Nueva Propuesta
          </button>
        }
      />
      <TabPills
        active={tab}
        onChange={(id) => setTab(id as typeof tab)}
        tabs={[
          { id: 'crm', label: 'Embudo Comercial', count: opps.length },
          { id: 'market', label: 'Market B2B', count: snapshot.marketListings.length },
        ]}
      />
      {tab === 'crm' ? (
        <div className="space-y-2.5">
          {opps.map((o) => (
            <div key={o.id} className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div>
                <div className="font-mono font-bold text-kalpe-primary">{o.proposalCode}</div>
                <div className="font-bold">{o.clientName}</div>
                <div className="text-kalpe-inkMuted">{o.scopeDescription || o.opportunityType}</div>
              </div>
              <div className="text-right">
                <div className="font-mono font-bold">{formatUsd(o.estimatedAmountUsd)}</div>
                <StatusBadge label={o.stage} tone={o.stage === 'GANADO' ? 'emerald' : 'primary'} />
              </div>
            </div>
          ))}
        </div>
      ) : (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {snapshot.marketListings.map((m) => (
            <div key={m.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div className="flex items-center justify-between">
                <span className="font-mono text-[11px] text-kalpe-inkMuted">{m.sku}</span>
                <StatusBadge label={m.availability} tone={m.availability === 'EN_STOCK' ? 'emerald' : 'amber'} />
              </div>
              <div className="mt-1 text-sm font-bold">{m.title}</div>
              <div className="text-kalpe-inkMuted">{m.vendorName}</div>
              <div className="mt-2 font-mono font-bold text-kalpe-primary">
                {m.priceMode === 'PRECIO_FIJO' ? formatUsd(m.publicPriceUsd) : 'Solo cotizar'}
              </div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={open} title="Nueva Oportunidad Comercial" onClose={() => setOpen(false)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!company || !snapshot.workspace) return;
            await createGenericWorkspaceRecord(db, snapshot.workspace.id, 'sales_opportunities', 'vnt', {
              userId: user.uid,
              companyId: company.id,
              proposalCode: `PR-${Date.now().toString().slice(-5)}`,
              clientName: clientName.trim(),
              contactName: '',
              contactPhone: '',
              opportunityType: 'SERVICIO_FIJO',
              stage: 'COTIZADO',
              estimatedAmountUsd: Math.max(0, parseFloat(amount) || 0),
              monthlyRecurringUsd: 0,
              probabilityPercent: 50,
              expectedCloseDate: todayIso(),
              scopeDescription: scope.trim(),
              notes: '',
            });
            setOpen(false);
            setClientName('');
            setAmount('');
            setScope('');
            onNotify('Propuesta registrada en CRM.');
          }}
          className="space-y-3 text-xs"
        >
          <input required value={clientName} onChange={(e) => setClientName(e.target.value)} placeholder="Cliente *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <input type="number" step="0.01" required value={amount} onChange={(e) => setAmount(e.target.value)} placeholder="Monto estimado USD *" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono" />
          <input value={scope} onChange={(e) => setScope(e.target.value)} placeholder="Alcance del servicio" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2" />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};

export const TeamAuditModule: React.FC<ModuleProps> = ({ db, user, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const ws = snapshot.workspace;
  const [tab, setTab] = useState<'codes' | 'requests' | 'members' | 'audit'>('codes');
  const [openCreateCode, setOpenCreateCode] = useState(false);
  const [assignedRole, setAssignedRole] = useState<ErpRole>('ALMACEN');
  const [customCode, setCustomCode] = useState('');
  const [maxUses, setMaxUses] = useState('10');
  const [qrCodeModal, setQrCodeModal] = useState<{ code: string; dataUrl: string } | null>(null);

  // Strict per-company isolation for invite codes & pending requests
  const companyCodes = snapshot.inviteCodes.filter((c) => belongsToCompanyInviteCode(c, company));
  const companyCodeSet = new Set(companyCodes.map((c) => c.code.toUpperCase()));
  const companyRequests = snapshot.accessRequests.filter(
    (r) => r.status === 'PENDIENTE' && (companyCodeSet.size === 0 || companyCodeSet.has((r.inviteCode || '').toUpperCase()))
  );
  const companyAudits = snapshot.auditLogs.filter((a) => a.companyId === company?.id);

  const memberIds = (ws?.memberUids || []).filter((uid) => {
    const mapped = ws?.memberCompanyIds?.[uid];
    return !mapped || mapped === company?.id || uid === ws?.ownerUid;
  });

  const openQr = async (code: string) => {
    const dataUrl = await QRCode.toDataURL(code, { width: 280, margin: 2 });
    setQrCodeModal({ code, dataUrl });
  };

  useEffect(() => {
    setQrCodeModal(null);
  }, [company?.id]);

  return (
    <div>
      <SectionHeader
        title={`Equipo, Códigos y Auditoría — ${company?.shortName || '—'}`}
        subtitle={`Solo se muestran códigos QR, solicitudes y miembros de ${company?.name || 'la empresa activa'} (empresas separadas)`}
        actions={
          ws?.ownerUid === user.uid && company ? (
            <button
              onClick={() => setOpenCreateCode(true)}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-4 w-4" /> Generar Código de {company.shortName}
            </button>
          ) : null
        }
      />

      <TabPills
        active={tab}
        onChange={(id) => setTab(id as typeof tab)}
        tabs={[
          { id: 'codes', label: `Códigos ${company?.shortName || ''}`, count: companyCodes.length },
          { id: 'requests', label: 'Solicitudes Pendientes', count: companyRequests.length },
          { id: 'members', label: 'Miembros', count: memberIds.length },
          { id: 'audit', label: 'Auditoría', count: companyAudits.length },
        ]}
      />

      {tab === 'codes' &&
        (companyCodes.length === 0 ? (
          <EmptyState
            title={`Sin códigos creados para ${company?.shortName || 'esta empresa'}`}
            subtitle="Genera un código exclusivo de esta empresa para compartirlo por texto o QR con tu equipo."
          />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2">
            {companyCodes.map((c) => (
              <div key={c.code} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-mono text-base font-extrabold tracking-wider text-kalpe-primary">{c.code}</span>
                  <StatusBadge label={c.active ? 'ACTIVO' : 'INACTIVO'} tone={c.active ? 'emerald' : 'neutral'} />
                </div>
                <div className="mt-1 text-kalpe-inkMuted">
                  Rol: <strong className="text-kalpe-ink">{c.assignedRole}</strong> · Usos: {c.usedCount}/{c.maxUses}
                </div>
                <div className="mt-3 flex flex-wrap gap-2">
                  <button
                    onClick={() => {
                      void navigator.clipboard.writeText(c.code);
                      onNotify(`Código ${c.code} copiado.`);
                    }}
                    className="flex items-center gap-1 rounded-xl border border-kalpe-border px-3 py-1.5 font-semibold"
                  >
                    <Copy className="h-3.5 w-3.5" /> Copiar
                  </button>
                  <button
                    onClick={() => void openQr(c.code)}
                    className="flex items-center gap-1 rounded-xl bg-kalpe-primary-soft px-3 py-1.5 font-bold text-kalpe-primary"
                  >
                    <QrCode className="h-3.5 w-3.5" /> Ver QR
                  </button>
                  {ws?.ownerUid === user.uid && (
                    <button
                      onClick={async () => {
                        await toggleInviteCodeActive(db, c.code, !c.active);
                        onNotify(`Código ${c.code} ${!c.active ? 'activado' : 'desactivado'}.`);
                      }}
                      className="flex items-center gap-1 rounded-xl border border-kalpe-border px-3 py-1.5 font-semibold"
                    >
                      <Power className="h-3.5 w-3.5" /> {c.active ? 'Pausar' : 'Activar'}
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        ))}

      {tab === 'requests' &&
        (companyRequests.length === 0 ? (
          <EmptyState title="Sin solicitudes pendientes" subtitle="Las solicitudes enviadas con códigos de esta empresa aparecerán aquí." />
        ) : (
          <div className="space-y-2.5">
            {companyRequests.map((r) => (
              <div key={r.id} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="font-bold">{r.applicantName}</div>
                  <div className="text-kalpe-inkMuted">{r.applicantEmail} · Código {r.inviteCode} · Rol {r.requestedRole}</div>
                </div>
                <div className="flex gap-2">
                  <button
                    onClick={async () => {
                      await approveAccessRequest(db, r, company?.id || '');
                      onNotify(`Acceso aprobado para ${r.applicantName}.`);
                    }}
                    className="flex items-center gap-1 rounded-xl bg-kalpe-emerald px-3 py-1.5 font-bold text-white"
                  >
                    <CheckCircle2 className="h-3.5 w-3.5" /> Aprobar
                  </button>
                  <button
                    onClick={async () => {
                      await rejectAccessRequest(db, r.id, 'Rechazado por Gerencia');
                      onNotify('Solicitud rechazada.');
                    }}
                    className="flex items-center gap-1 rounded-xl bg-kalpe-crimson px-3 py-1.5 font-bold text-white"
                  >
                    <XCircle className="h-3.5 w-3.5" /> Rechazar
                  </button>
                </div>
              </div>
            ))}
          </div>
        ))}

      {tab === 'members' && (
        <div className="space-y-2">
          {memberIds.map((uid) => (
            <div key={uid} className="flex items-center justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
              <div>
                <div className="font-bold">{ws?.memberNames?.[uid] || uid}</div>
                <div className="text-kalpe-inkMuted">{ws?.memberEmails?.[uid] || '—'}</div>
              </div>
              <StatusBadge label={ws?.memberRoles?.[uid] || 'MIEMBRO'} tone="primary" />
            </div>
          ))}
        </div>
      )}

      {tab === 'audit' && (
        <div className="space-y-2">
          {companyAudits.slice(0, 60).map((a) => (
            <div key={a.id} className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface px-4 py-3 text-xs">
              <div>
                <div className="font-semibold">{a.summary}</div>
                <div className="text-kalpe-inkMuted">{a.actorName} ({a.actorRole}) · {a.module} · Ref {a.documentRef || '—'}</div>
              </div>
              <div className="font-mono text-[11px] text-kalpe-inkMuted">{formatTimestamp(a.createdAt)}</div>
            </div>
          ))}
        </div>
      )}

      <ModalDialog open={openCreateCode} title={`Generar código para ${company?.name || ''}`} onClose={() => setOpenCreateCode(false)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!company || !ws) return;
            const created = await createCompanyScopedInviteCode(db, ws.id, ws.name, user, company, {
              assignedRole,
              customCode,
              maxUses: parseInt(maxUses, 10) || 10,
            });
            setOpenCreateCode(false);
            setCustomCode('');
            onNotify(`Código exclusivo ${created} creado para ${company.shortName}.`);
          }}
          className="space-y-3 text-xs"
        >
          <select value={assignedRole} onChange={(e) => setAssignedRole(e.target.value)} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2">
            {['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'ALMACEN', 'MANTENIMIENTO', 'OPERACIONES', 'VENTAS', 'RRHH', 'TRANSPORTE'].map((r) => (
              <option key={r} value={r}>{r}</option>
            ))}
          </select>
          <input value={customCode} onChange={(e) => setCustomCode(e.target.value.toUpperCase())} placeholder={`Código opcional (ej. ${company?.shortName || 'EMP'}-ALMACEN)`} className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono uppercase" />
          <input type="number" min={1} max={500} value={maxUses} onChange={(e) => setMaxUses(e.target.value)} placeholder="Cupo máximo de usuarios" className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono" />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setOpenCreateCode(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">Generar código</button>
          </div>
        </form>
      </ModalDialog>

      <ModalDialog open={Boolean(qrCodeModal)} title={`QR de acceso: ${qrCodeModal?.code || ''}`} subtitle={`Exclusivo para ${company?.name || ''}`} onClose={() => setQrCodeModal(null)}>
        {qrCodeModal && (
          <div className="flex flex-col items-center space-y-4">
            <img src={qrCodeModal.dataUrl} alt={qrCodeModal.code} className="h-60 w-60 rounded-2xl border border-kalpe-border bg-white p-2" />
            <div className="font-mono text-lg font-extrabold tracking-widest">{qrCodeModal.code}</div>
            <button
              onClick={() => window.print()}
              className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              Imprimir código QR
            </button>
          </div>
        )}
      </ModalDialog>
    </div>
  );
};
