import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  CheckCircle2,
  Download,
  Edit3,
  Plus,
  Printer,
  Trash2,
  UserCheck,
  UserMinus,
  UserPlus,
} from 'lucide-react';
import type {
  EppRecord,
  ErpRole,
  ErpSnapshot,
  PayrollRecord,
  RecruitmentCandidate,
  Worker,
} from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  hireCandidateToWorker,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  exportRowsToCsv,
  formatUsd,
  getCompanyScopedWorkers,
  normalizeSearch,
  printPayrollReceiptDocument,
  todayIso,
} from '../../lib/formatters';
import {
  ConfirmDialog,
  EmptyState,
  Field,
  ModalDialog,
  SearchFilterBar,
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

export const HrModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [tab, setTab] = useState<'workers' | 'payroll' | 'recruitment' | 'epp'>('workers');
  const [search, setSearch] = useState('');
  // DEFAULT ACTIVO so retired workers NEVER flood the top like in old screenshots!
  const [workerStatusFilter, setWorkerStatusFilter] = useState<'ACTIVO' | 'RETIRADO' | 'PRESTAMO' | 'TODOS'>('ACTIVO');
  const [subFilter, setSubFilter] = useState('TODOS');
  const [busy, setBusy] = useState(false);

  // Modals
  const [workerModal, setWorkerModal] = useState(false);
  const [editWorker, setEditWorker] = useState<Worker | null>(null);
  const [payModal, setPayModal] = useState(false);
  const [editPay, setEditPay] = useState<PayrollRecord | null>(null);
  const [candModal, setCandModal] = useState(false);
  const [editCand, setEditCand] = useState<RecruitmentCandidate | null>(null);
  const [eppModal, setEppModal] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState<{ col: string; id: string; label: string } | null>(null);

  // Worker form
  const [wCed, setWCed] = useState('');
  const [wName, setWName] = useState('');
  const [wRole, setWRole] = useState('');
  const [wCenter, setWCenter] = useState('');
  const [wHire, setWHire] = useState(todayIso());
  const [wShirt, setWShirt] = useState('');
  const [wPants, setWPants] = useState('');
  const [wBoot, setWBoot] = useState('');

  // Payroll form
  const [prWorkerId, setPrWorkerId] = useState('');
  const [prPeriod, setPrPeriod] = useState('');
  const [prBase, setPrBase] = useState('0');
  const [prCesta, setPrCesta] = useState('0');
  const [prBonus, setPrBonus] = useState('0');
  const [prDed, setPrDed] = useState('0');
  const [prRef, setPrRef] = useState('');
  const [prReason, setPrReason] = useState('REGULAR');
  const [prNotes, setPrNotes] = useState('');

  // Candidate form
  const [caName, setCaName] = useState('');
  const [caCed, setCaCed] = useState('');
  const [caPhone, setCaPhone] = useState('');
  const [caEmail, setCaEmail] = useState('');
  const [caRole, setCaRole] = useState('');
  const [caCenter, setCaCenter] = useState('');
  const [caStage, setCaStage] = useState<RecruitmentCandidate['stage']>('POSTULADO');
  const [caSalary, setCaSalary] = useState('0');
  const [caNotes, setCaNotes] = useState('');

  // EPP form
  const [epType, setEpType] = useState<'ENTREGA' | 'RETORNO'>('ENTREGA');
  const [epWorkerId, setEpWorkerId] = useState('');
  const [epDesc, setEpDesc] = useState('');
  const [epSize, setEpSize] = useState('');
  const [epQty, setEpQty] = useState('1');
  const [epReason, setEpReason] = useState('DOTACIÓN REGULAR');
  const [epNotes, setEpNotes] = useState('');

  const scopedWorkers = useMemo(
    () => getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid),
    [snapshot.workers, snapshot.workerLoans, cid]
  );
  const companyPayroll = useMemo(() => snapshot.payrollRecords.filter((p) => p.companyId === cid), [snapshot.payrollRecords, cid]);
  const companyCands = useMemo(() => snapshot.candidates.filter((c) => c.companyId === cid), [snapshot.candidates, cid]);
  const companyEpp = useMemo(() => snapshot.eppRecords.filter((e) => e.companyId === cid), [snapshot.eppRecords, cid]);

  const filteredWorkers = useMemo(() => {
    const q = normalizeSearch(search);
    return scopedWorkers.filter((w) => {
      if (workerStatusFilter === 'ACTIVO' && w.status !== 'ACTIVO') return false;
      if (workerStatusFilter === 'RETIRADO' && w.status !== 'RETIRADO') return false;
      if (workerStatusFilter === 'PRESTAMO' && !w.isLoanedIn) return false;
      if (!q) return true;
      return normalizeSearch(`${w.fullName} ${w.cedula} ${w.role} ${w.workCenter}`).includes(q);
    });
  }, [scopedWorkers, search, workerStatusFilter]);

  const filteredPayroll = useMemo(() => {
    const q = normalizeSearch(search);
    return companyPayroll.filter((p) => (subFilter === 'TODOS' || p.status === subFilter) && (!q || normalizeSearch(`${p.workerName} ${p.workerCedula} ${p.periodLabel} ${p.workCenter}`).includes(q)));
  }, [companyPayroll, search, subFilter]);

  const filteredCands = useMemo(() => {
    const q = normalizeSearch(search);
    return companyCands.filter((c) => (subFilter === 'TODOS' || c.stage === subFilter) && (!q || normalizeSearch(`${c.fullName} ${c.cedula} ${c.targetRole} ${c.phone}`).includes(q)));
  }, [companyCands, search, subFilter]);

  const filteredEpp = useMemo(() => {
    const q = normalizeSearch(search);
    return companyEpp.filter((e) => (subFilter === 'TODOS' || e.recordType === subFilter) && (!q || normalizeSearch(`${e.workerName} ${e.workerCedula} ${e.itemDescription} ${e.size}`).includes(q)));
  }, [companyEpp, search, subFilter]);

  const activeCount = scopedWorkers.filter((w) => w.status === 'ACTIVO').length;
  const retiredCount = scopedWorkers.filter((w) => w.status === 'RETIRADO').length;
  const loanedCount = scopedWorkers.filter((w) => w.isLoanedIn).length;
  const totalPayrollUsd = companyPayroll.filter((p) => p.status !== 'ANULADA').reduce((s, p) => s + p.netPayUsd, 0);

  const openWorkerForm = (w?: Worker) => {
    setEditWorker(w || null);
    setWCed(w?.cedula || ''); setWName(w?.fullName || ''); setWRole(w?.role || '');
    setWCenter(w?.workCenter || ''); setWHire(w?.hireDate || todayIso());
    setWShirt(w?.shirtSize || ''); setWPants(w?.pantsSize || ''); setWBoot(w?.bootSize || '');
    setWorkerModal(true);
  };

  const saveWorker = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !wsId) return;
    setBusy(true);
    const payload = {
      userId: user.uid,
      companyId: editWorker?.companyId || company.id,
      companyName: editWorker?.companyName || company.name,
      cedula: wCed.trim().toUpperCase(),
      fullName: wName.trim().toUpperCase(),
      role: wRole.trim().toUpperCase(),
      workCenter: wCenter.trim(),
      status: editWorker?.status || 'ACTIVO',
      hireDate: wHire,
      exitDate: editWorker?.exitDate || '',
      shirtSize: wShirt.trim().toUpperCase(),
      pantsSize: wPants.trim().toUpperCase(),
      bootSize: wBoot.trim().toUpperCase(),
    };
    try {
      if (editWorker) await updateGenericWorkspaceRecord(db, wsId, 'workers', editWorker.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'workers', 'wrk', payload);
      onNotify('Trabajador guardado.');
      setWorkerModal(false);
    } finally { setBusy(false); }
  };

  const toggleWorkerStatus = async (w: Worker) => {
    const next = w.status === 'ACTIVO' ? 'RETIRADO' : 'ACTIVO';
    await updateGenericWorkspaceRecord(db, wsId, 'workers', w.id, {
      status: next,
      exitDate: next === 'RETIRADO' ? todayIso() : '',
    });
    onNotify(`${w.fullName} marcado como ${next}.`);
  };

  const openPayForm = (r?: PayrollRecord) => {
    setEditPay(r || null);
    setPrWorkerId(r?.workerId || scopedWorkers.find((w) => w.status === 'ACTIVO')?.id || '');
    setPrPeriod(r?.periodLabel || `Quincena ${todayIso()}`);
    setPrBase(String(r?.baseSalaryUsd ?? 0)); setPrCesta(String(r?.cestaticketUsd ?? 0));
    setPrBonus(String(r?.bonusesUsd ?? 0)); setPrDed(String(r?.deductionsUsd ?? 0));
    setPrRef(r?.paymentRef || ''); setPrReason(r?.settlementReason || 'REGULAR'); setPrNotes(r?.notes || '');
    setPayModal(true);
  };

  const savePayroll = async (e: React.FormEvent) => {
    e.preventDefault();
    const w = scopedWorkers.find((x) => x.id === prWorkerId);
    if (!w || !wsId || !cid) return;
    const base = parseFloat(prBase) || 0;
    const cesta = parseFloat(prCesta) || 0;
    const bonus = parseFloat(prBonus) || 0;
    const ded = parseFloat(prDed) || 0;
    const net = Number((base + cesta + bonus - ded).toFixed(2));
    setBusy(true);
    const payload = {
      userId: user.uid, companyId: cid, workerId: w.id, workerCedula: w.cedula,
      workerName: w.fullName, role: w.role, workCenter: w.workCenter, periodLabel: prPeriod.trim(),
      baseSalaryUsd: base, cestaticketUsd: cesta, bonusesUsd: bonus, deductionsUsd: ded,
      netPayUsd: net, bcvRate, settlementReason: prReason, paymentRef: prRef.trim(),
      status: editPay?.status || 'BORRADOR', notes: prNotes.trim(),
    };
    try {
      if (editPay) await updateGenericWorkspaceRecord(db, wsId, 'payroll_records', editPay.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'payroll_records', 'pay', payload);
      onNotify('Recibo de nómina guardado.');
      setPayModal(false);
    } finally { setBusy(false); }
  };

  const openCandForm = (c?: RecruitmentCandidate) => {
    setEditCand(c || null);
    setCaName(c?.fullName || ''); setCaCed(c?.cedula || ''); setCaPhone(c?.phone || '');
    setCaEmail(c?.email || ''); setCaRole(c?.targetRole || ''); setCaCenter(c?.targetWorkCenter || '');
    setCaStage(c?.stage || 'POSTULADO'); setCaSalary(String(c?.salaryExpectationUsd ?? 0)); setCaNotes(c?.interviewNotes || '');
    setCandModal(true);
  };

  const saveCand = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true);
    const payload = {
      userId: user.uid, companyId: cid, fullName: caName.trim().toUpperCase(), cedula: caCed.trim().toUpperCase(),
      phone: caPhone.trim(), email: caEmail.trim(), targetRole: caRole.trim().toUpperCase(),
      targetWorkCenter: caCenter.trim(), stage: caStage, salaryExpectationUsd: parseFloat(caSalary) || 0,
      interviewNotes: caNotes.trim(),
    };
    try {
      if (editCand) await updateGenericWorkspaceRecord(db, wsId, 'recruitment_candidates', editCand.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'recruitment_candidates', 'cnd', payload);
      onNotify('Candidato guardado.'); setCandModal(false);
    } finally { setBusy(false); }
  };

  const saveEpp = async (e: React.FormEvent) => {
    e.preventDefault();
    const w = scopedWorkers.find((x) => x.id === epWorkerId);
    if (!w || !wsId || !cid) return;
    setBusy(true);
    try {
      await createGenericWorkspaceRecord(db, wsId, 'epp_records', 'epp', {
        userId: user.uid, companyId: cid, controlNumber: `EPP-${String(Date.now()).slice(-5)}`,
        recordType: epType, workerId: w.id, workerCedula: w.cedula, workerName: w.fullName,
        workerRole: w.role, workCenter: w.workCenter, productId: '', itemCode: 'EPP',
        itemDescription: epDesc.trim(), size: epSize.trim().toUpperCase(),
        quantity: parseFloat(epQty) || 1, reason: epReason.trim(), notes: epNotes.trim(),
        deliveredBy: user.displayName || user.email || 'RRHH', recordDate: todayIso(),
      });
      onNotify('Entrega/retorno EPP registrado.');
      setEppModal(false);
    } finally { setBusy(false); }
  };

  const exportCsv = () => {
    if (tab === 'workers') exportRowsToCsv(`personal_${company?.shortName}.csv`, ['Cédula', 'Nombre', 'Cargo', 'Sede', 'Estado', 'Camisa', 'Pantalón', 'Bota'], filteredWorkers.map((w) => [w.cedula, w.fullName, w.role, w.workCenter, w.isLoanedIn ? 'PRESTAMO' : w.status, w.shirtSize, w.pantsSize, w.bootSize]));
    else if (tab === 'payroll') exportRowsToCsv(`nomina_${company?.shortName}.csv`, ['Periodo', 'Trabajador', 'Cédula', 'Base', 'Cestaticket', 'Bonos', 'Deducciones', 'Neto USD', 'Estado'], filteredPayroll.map((p) => [p.periodLabel, p.workerName, p.workerCedula, p.baseSalaryUsd, p.cestaticketUsd || 0, p.bonusesUsd, p.deductionsUsd, p.netPayUsd, p.status]));
    else if (tab === 'epp') exportRowsToCsv(`epp_${company?.shortName}.csv`, ['Control', 'Tipo', 'Trabajador', 'Ítem', 'Talla', 'Cantidad', 'Motivo'], filteredEpp.map((e) => [e.controlNumber, e.recordType, e.workerName, e.itemDescription, e.size, e.quantity, e.reason]));
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="RRHH, Nómina, Selección y EPP"
        subtitle={`Personal aislado para ${company?.name || ''} · Incluye préstamo activo entrante`}
        actions={
          <>
            {tab !== 'recruitment' && (
              <button type="button" onClick={exportCsv} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"><Download className="h-3.5 w-3.5" /> CSV</button>
            )}
            <button
              type="button"
              onClick={() => {
                if (tab === 'workers') openWorkerForm();
                else if (tab === 'payroll') openPayForm();
                else if (tab === 'recruitment') openCandForm();
                else { setEpWorkerId(scopedWorkers.find((w) => w.status === 'ACTIVO')?.id || ''); setEppModal(true); }
              }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> Nuevo registro
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Personal Activo" value={String(activeCount)} tone="emerald" helper={`${loanedCount} en préstamo entrante`} onClick={() => { setTab('workers'); setWorkerStatusFilter('ACTIVO'); }} />
        <StatTile label="Retirados" value={String(retiredCount)} helper="Ocultos por defecto" onClick={() => { setTab('workers'); setWorkerStatusFilter('RETIRADO'); }} />
        <StatTile label="Candidatos" value={String(companyCands.length)} tone="primary" onClick={() => setTab('recruitment')} />
        <StatTile label="Nómina Acumulada" value={formatUsd(totalPayrollUsd)} helper={`${companyPayroll.length} recibos`} onClick={() => setTab('payroll')} />
      </div>

      <TabPills
        active={tab}
        onChange={(id) => { setTab(id as typeof tab); setSearch(''); setSubFilter('TODOS'); }}
        tabs={[
          { id: 'workers', label: 'Personal', count: activeCount },
          { id: 'payroll', label: 'Nómina', count: companyPayroll.length },
          { id: 'recruitment', label: 'Selección', count: companyCands.length },
          { id: 'epp', label: 'EPP y Uniformes', count: companyEpp.length },
        ]}
      />

      <SearchFilterBar
        search={search}
        onSearchChange={setSearch}
        placeholder="Buscar por nombre, cédula, cargo, sede..."
        resultCount={tab === 'workers' ? filteredWorkers.length : tab === 'payroll' ? filteredPayroll.length : tab === 'recruitment' ? filteredCands.length : filteredEpp.length}
      >
        {tab === 'workers' && (
          <select value={workerStatusFilter} onChange={(e) => setWorkerStatusFilter(e.target.value as typeof workerStatusFilter)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs font-semibold">
            <option value="ACTIVO">Activos ({activeCount})</option>
            <option value="PRESTAMO">Préstamo entrante ({loanedCount})</option>
            <option value="RETIRADO">Retirados ({retiredCount})</option>
            <option value="TODOS">Todos ({scopedWorkers.length})</option>
          </select>
        )}
        {tab === 'payroll' && (
          <select value={subFilter} onChange={(e) => setSubFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
            <option value="TODOS">Todos</option><option value="BORRADOR">Borrador</option><option value="APROBADA">Aprobada</option><option value="PAGADA">Pagada</option><option value="ANULADA">Anulada</option>
          </select>
        )}
        {tab === 'recruitment' && (
          <select value={subFilter} onChange={(e) => setSubFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
            <option value="TODOS">Todas las etapas</option><option value="POSTULADO">Postulado</option><option value="ENTREVISTA">Entrevista</option><option value="PRUEBA_TECNICA">Prueba técnica</option><option value="SELECCIONADO">Seleccionado</option><option value="CONTRATADO">Contratado</option><option value="DESCARTADO">Descartado</option>
          </select>
        )}
        {tab === 'epp' && (
          <select value={subFilter} onChange={(e) => setSubFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
            <option value="TODOS">Todos</option><option value="ENTREGA">Entregas</option><option value="RETORNO">Retornos</option>
          </select>
        )}
      </SearchFilterBar>

      {tab === 'workers' && (
        filteredWorkers.length === 0 ? <EmptyState title="Sin trabajadores en este filtro" subtitle="Por defecto solo se muestra personal ACTIVO. Cambia el filtro si buscas retirados." /> : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr><th className="px-4 py-3">Trabajador</th><th className="px-4 py-3">Cargo</th><th className="px-4 py-3">Sede / Centro</th><th className="px-4 py-3">Tallas</th><th className="px-4 py-3">Estado</th><th className="px-4 py-3 text-right">Acciones</th></tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredWorkers.map((w) => (
                  <tr key={w.id} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-3"><div className="font-bold">{w.fullName}</div><div className="font-mono text-[10px] text-kalpe-inkMuted">{w.cedula}</div></td>
                    <td className="px-4 py-3">{w.role}</td>
                    <td className="px-4 py-3">{w.workCenter || '—'}{w.isLoanedIn && <div className="text-[10px] text-kalpe-primary">Desde {w.loanOriginCompany}</div>}</td>
                    <td className="px-4 py-3 font-mono text-[10px] text-kalpe-inkMuted">C:{w.shirtSize || '-'} P:{w.pantsSize || '-'} B:{w.bootSize || '-'}</td>
                    <td className="px-4 py-3"><StatusBadge label={w.isLoanedIn ? 'PRÉSTAMO' : w.status} tone={w.isLoanedIn ? 'primary' : w.status === 'ACTIVO' ? 'emerald' : 'neutral'} /></td>
                    <td className="px-4 py-3 text-right">
                      <div className="flex justify-end gap-1">
                        <button type="button" onClick={() => openWorkerForm(w)} className="rounded-lg border border-kalpe-border p-1.5" title="Editar"><Edit3 className="h-3.5 w-3.5" /></button>
                        {!w.isLoanedIn && (
                          <button type="button" onClick={() => void toggleWorkerStatus(w)} className="rounded-lg border border-kalpe-border p-1.5" title={w.status === 'ACTIVO' ? 'Retirar' : 'Reingresar'}>
                            {w.status === 'ACTIVO' ? <UserMinus className="h-3.5 w-3.5 text-kalpe-crimson" /> : <UserCheck className="h-3.5 w-3.5 text-kalpe-emerald" />}
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {tab === 'payroll' && (
        filteredPayroll.length === 0 ? <EmptyState title="Sin recibos de nómina" subtitle="Crea el primer recibo con salario base, cestaticket, bonos y deducciones." /> : (
          <div className="space-y-2.5">
            {filteredPayroll.map((p) => (
              <div key={p.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex items-center gap-2"><span className="font-bold">{p.workerName}</span><StatusBadge label={p.status} tone={p.status === 'PAGADA' ? 'emerald' : p.status === 'APROBADA' ? 'primary' : p.status === 'ANULADA' ? 'crimson' : 'amber'} /></div>
                  <div className="text-[11px] text-kalpe-inkMuted">{p.periodLabel} · {p.workerCedula} · {p.role}</div>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <span className="mr-2 font-mono text-sm font-bold">{formatUsd(p.netPayUsd)}</span>
                  <button type="button" onClick={() => printPayrollReceiptDocument(p, company)} className="rounded-lg border border-kalpe-border p-1.5" title="Imprimir recibo"><Printer className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => openPayForm(p)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  {p.status === 'BORRADOR' && <button type="button" onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'payroll_records', p.id, { status: 'APROBADA' }).then(() => onNotify('Nómina aprobada.'))} className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk">Aprobar</button>}
                  {p.status === 'APROBADA' && <button type="button" onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'payroll_records', p.id, { status: 'PAGADA' }).then(() => onNotify('Nómina marcada pagada.'))} className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"><CheckCircle2 className="inline h-3 w-3" /> Pagar</button>}
                  <button type="button" onClick={() => setDeleteTarget({ col: 'payroll_records', id: p.id, label: p.workerName })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'recruitment' && (
        filteredCands.length === 0 ? <EmptyState title="Sin candidatos en selección" subtitle="Registra postulantes y promuévelos a nómina en un clic." /> : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredCands.map((c) => (
              <div key={c.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2">
                  <div><div className="font-bold">{c.fullName}</div><div className="font-mono text-[10px] text-kalpe-inkMuted">{c.cedula} · {c.phone}</div></div>
                  <StatusBadge label={c.stage} tone={c.stage === 'CONTRATADO' ? 'emerald' : c.stage === 'DESCARTADO' ? 'crimson' : 'primary'} />
                </div>
                <div className="mt-2 text-[11px] text-kalpe-inkMuted">Cargo: <strong>{c.targetRole}</strong> · Asp. {formatUsd(c.salaryExpectationUsd)}</div>
                <div className="mt-3 flex flex-wrap justify-end gap-1.5">
                  {c.stage !== 'CONTRATADO' && company && (
                    <button type="button" onClick={() => void hireCandidateToWorker(db, wsId, user, role, company, c).then(() => onNotify(`${c.fullName} contratado e incorporado a personal activo.`))} className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"><UserPlus className="h-3 w-3" /> Contratar</button>
                  )}
                  <button type="button" onClick={() => openCandForm(c)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDeleteTarget({ col: 'recruitment_candidates', id: c.id, label: c.fullName })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'epp' && (
        filteredEpp.length === 0 ? <EmptyState title="Sin entregas de EPP / Uniformes" subtitle="Registra dotaciones y retornos por trabajador y talla." /> : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr><th className="px-4 py-3">Control</th><th className="px-4 py-3">Tipo</th><th className="px-4 py-3">Trabajador</th><th className="px-4 py-3">Ítem</th><th className="px-4 py-3">Talla</th><th className="px-4 py-3 text-right">Cant.</th><th className="px-4 py-3 text-right">Eliminar</th></tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredEpp.map((e) => (
                  <tr key={e.id}>
                    <td className="px-4 py-2.5 font-mono font-bold">{e.controlNumber}</td>
                    <td className="px-4 py-2.5"><StatusBadge label={e.recordType} tone={e.recordType === 'ENTREGA' ? 'primary' : 'amber'} /></td>
                    <td className="px-4 py-2.5"><div className="font-semibold">{e.workerName}</div><div className="text-[10px] text-kalpe-inkMuted">{e.workCenter}</div></td>
                    <td className="px-4 py-2.5">{e.itemDescription}</td>
                    <td className="px-4 py-2.5 font-mono">{e.size || '—'}</td>
                    <td className="px-4 py-2.5 text-right font-mono font-bold">{e.quantity}</td>
                    <td className="px-4 py-2.5 text-right"><button type="button" onClick={() => setDeleteTarget({ col: 'epp_records', id: e.id, label: e.controlNumber })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {/* Worker Modal */}
      <ModalDialog open={workerModal} title={editWorker ? 'Editar Trabajador' : 'Nuevo Trabajador'} size="md" onClose={() => setWorkerModal(false)}>
        <form onSubmit={saveWorker} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cédula *"><input required value={wCed} onChange={(e) => setWCed(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha ingreso"><input type="date" value={wHire} onChange={(e) => setWHire(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Nombre completo *"><input required value={wName} onChange={(e) => setWName(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cargo *"><input required value={wRole} onChange={(e) => setWRole(e.target.value)} className={inputCls} /></Field>
            <Field label="Centro / Sede"><input value={wCenter} onChange={(e) => setWCenter(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Talla Camisa"><input value={wShirt} onChange={(e) => setWShirt(e.target.value)} className={inputCls} /></Field>
            <Field label="Talla Pantalón"><input value={wPants} onChange={(e) => setWPants(e.target.value)} className={inputCls} /></Field>
            <Field label="Talla Bota"><input value={wBoot} onChange={(e) => setWBoot(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setWorkerModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      {/* Payroll Modal */}
      <ModalDialog open={payModal} title={editPay ? 'Editar Recibo' : 'Nuevo Recibo de Nómina'} size="md" onClose={() => setPayModal(false)}>
        <form onSubmit={savePayroll} className="space-y-3">
          <Field label="Trabajador *">
            <select required value={prWorkerId} onChange={(e) => setPrWorkerId(e.target.value)} className={inputCls}>
              {scopedWorkers.filter((w) => w.status === 'ACTIVO').map((w) => <option key={w.id} value={w.id}>{w.fullName} ({w.cedula})</option>)}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Periodo *"><input required value={prPeriod} onChange={(e) => setPrPeriod(e.target.value)} className={inputCls} /></Field>
            <Field label="Motivo"><select value={prReason} onChange={(e) => setPrReason(e.target.value)} className={inputCls}><option value="REGULAR">Regular</option><option value="VACACIONES">Vacaciones</option><option value="LIQUIDACION">Liquidación</option><option value="UTILIDADES">Utilidades</option></select></Field>
            <Field label="Salario base USD"><input type="number" step="0.01" value={prBase} onChange={(e) => setPrBase(e.target.value)} className={inputCls} /></Field>
            <Field label="Cestaticket USD"><input type="number" step="0.01" value={prCesta} onChange={(e) => setPrCesta(e.target.value)} className={inputCls} /></Field>
            <Field label="Bonos USD"><input type="number" step="0.01" value={prBonus} onChange={(e) => setPrBonus(e.target.value)} className={inputCls} /></Field>
            <Field label="Deducciones USD"><input type="number" step="0.01" value={prDed} onChange={(e) => setPrDed(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Referencia pago"><input value={prRef} onChange={(e) => setPrRef(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><input value={prNotes} onChange={(e) => setPrNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setPayModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      {/* Candidate Modal */}
      <ModalDialog open={candModal} title={editCand ? 'Editar Candidato' : 'Nuevo Candidato'} size="md" onClose={() => setCandModal(false)}>
        <form onSubmit={saveCand} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Nombre completo *"><input required value={caName} onChange={(e) => setCaName(e.target.value)} className={inputCls} /></Field>
            <Field label="Cédula *"><input required value={caCed} onChange={(e) => setCaCed(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={caPhone} onChange={(e) => setCaPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Email"><input value={caEmail} onChange={(e) => setCaEmail(e.target.value)} className={inputCls} /></Field>
            <Field label="Cargo aspirado *"><input required value={caRole} onChange={(e) => setCaRole(e.target.value)} className={inputCls} /></Field>
            <Field label="Sede objetivo"><input value={caCenter} onChange={(e) => setCaCenter(e.target.value)} className={inputCls} /></Field>
            <Field label="Etapa"><select value={caStage} onChange={(e) => setCaStage(e.target.value as RecruitmentCandidate['stage'])} className={inputCls}><option value="POSTULADO">Postulado</option><option value="ENTREVISTA">Entrevista</option><option value="PRUEBA_TECNICA">Prueba técnica</option><option value="EN_ESPERA">En espera</option><option value="SELECCIONADO">Seleccionado</option><option value="DESCARTADO">Descartado</option></select></Field>
            <Field label="Aspiración USD"><input type="number" step="0.01" value={caSalary} onChange={(e) => setCaSalary(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Notas de entrevista"><textarea rows={2} value={caNotes} onChange={(e) => setCaNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setCandModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      {/* EPP Modal */}
      <ModalDialog open={eppModal} title="Registrar EPP / Uniforme" size="sm" onClose={() => setEppModal(false)}>
        <form onSubmit={saveEpp} className="space-y-3">
          <Field label="Tipo"><select value={epType} onChange={(e) => setEpType(e.target.value as 'ENTREGA' | 'RETORNO')} className={inputCls}><option value="ENTREGA">Entrega</option><option value="RETORNO">Retorno</option></select></Field>
          <Field label="Trabajador *"><select required value={epWorkerId} onChange={(e) => setEpWorkerId(e.target.value)} className={inputCls}>{scopedWorkers.filter((w) => w.status === 'ACTIVO').map((w) => <option key={w.id} value={w.id}>{w.fullName}</option>)}</select></Field>
          <Field label="Descripción ítem *"><input required value={epDesc} onChange={(e) => setEpDesc(e.target.value)} placeholder="Ej: Botas de seguridad" className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Talla"><input value={epSize} onChange={(e) => setEpSize(e.target.value)} className={inputCls} /></Field>
            <Field label="Cantidad"><input type="number" value={epQty} onChange={(e) => setEpQty(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Motivo"><input value={epReason} onChange={(e) => setEpReason(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><input value={epNotes} onChange={(e) => setEpNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2"><button type="button" onClick={() => setEppModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button><button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button></div>
        </form>
      </ModalDialog>

      <ConfirmDialog open={Boolean(deleteTarget)} title="Eliminar registro" message={`¿Eliminar "${deleteTarget?.label || ''}"?`} danger busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => { if (!deleteTarget) return; setBusy(true); void deleteGenericWorkspaceRecord(db, wsId, deleteTarget.col, deleteTarget.id).then(() => { onNotify('Eliminado.'); setDeleteTarget(null); }).finally(() => setBusy(false)); }} />
    </div>
  );
};
