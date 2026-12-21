import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  CheckCircle2,
  Download,
  Edit3,
  FileSpreadsheet,
  Plus,
  Printer,
  Trash2,
  UserCheck,
  UserMinus,
  UserPlus,
  Users,
  Wallet,
} from 'lucide-react';
import type {
  ErpRole,
  ErpSnapshot,
  ImportEntityType,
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
  formatBs,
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
  onOpenImport?: (entity: ImportEntityType) => void;
}

const CANDIDATE_STAGES: RecruitmentCandidate['stage'][] = [
  'POSTULADO',
  'ENTREVISTA',
  'PRUEBA_TECNICA',
  'EN_ESPERA',
  'POTENCIAL',
  'SELECCIONADO',
  'CONTRATADO',
  'NO_CALIFICO',
  'DESCARTADO',
];

export const HrModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [tab, setTab] = useState<'payroll' | 'recruitment' | 'workers'>('payroll');
  const [search, setSearch] = useState('');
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
  const [wStart, setWStart] = useState('08:00');
  const [wEnd, setWEnd] = useState('17:00');
  const [wDays, setWDays] = useState('LUN-VIE');
  const [wInter, setWInter] = useState(false);

  // Payroll form (aligned 1:1 with firestore.rules)
  const [prWorkerId, setPrWorkerId] = useState('');
  const [prPeriod, setPrPeriod] = useState('');
  const [prReason, setPrReason] = useState<'REGULAR' | 'VACACIONES' | 'PRESTACIONES' | 'LIQUIDACION' | 'RENUNCIA' | 'REENGANCHE'>('REGULAR');
  const [prBase, setPrBase] = useState('0');
  const [prCesta, setPrCesta] = useState('40');
  const [prBonus, setPrBonus] = useState('0');
  const [prNonSal, setPrNonSal] = useState('0');
  const [prWkndBonus, setPrWkndBonus] = useState('0');
  const [prVac, setPrVac] = useState('0');
  const [prPrest, setPrPrest] = useState('0');
  const [prLiq, setPrLiq] = useState('0');
  const [prWkndDays, setPrWkndDays] = useState('0');
  const [prHolidays, setPrHolidays] = useState('0');
  const [prDed, setPrDed] = useState('0');
  const [prRef, setPrRef] = useState('');
  const [prNotes, setPrNotes] = useState('');

  // Candidate form
  const [caName, setCaName] = useState('');
  const [caCed, setCaCed] = useState('');
  const [caPhone, setCaPhone] = useState('');
  const [caEmail, setCaEmail] = useState('');
  const [caAddress, setCaAddress] = useState('');
  const [caRole, setCaRole] = useState('');
  const [caCenter, setCaCenter] = useState('');
  const [caStage, setCaStage] = useState<RecruitmentCandidate['stage']>('POSTULADO');
  const [caSalary, setCaSalary] = useState('0');
  const [caIntDate, setCaIntDate] = useState(todayIso());
  const [caScore, setCaScore] = useState('80');
  const [caMed, setCaMed] = useState('PENDIENTE');
  const [caShirt, setCaShirt] = useState('M');
  const [caPants, setCaPants] = useState('32');
  const [caBoot, setCaBoot] = useState('42');
  const [caUnifCond, setCaUnifCond] = useState<'NUEVO' | 'USADO' | 'UN24' | 'UM24'>('NUEVO');
  const [caNotes, setCaNotes] = useState('');

  const scopedWorkers = useMemo(
    () => getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid),
    [snapshot.workers, snapshot.workerLoans, cid]
  );
  const companyPayroll = useMemo(() => snapshot.payrollRecords.filter((p) => p.companyId === cid), [snapshot.payrollRecords, cid]);
  const companyCands = useMemo(() => snapshot.candidates.filter((c) => c.companyId === cid), [snapshot.candidates, cid]);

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
    return companyPayroll.filter((p) => (subFilter === 'TODOS' || p.status === subFilter) && (!q || normalizeSearch(`${p.workerName} ${p.workerCedula} ${p.periodLabel} ${p.workCenter} ${p.settlementReason || ''}`).includes(q)));
  }, [companyPayroll, search, subFilter]);

  const filteredCands = useMemo(() => {
    const q = normalizeSearch(search);
    return companyCands.filter((c) => (subFilter === 'TODOS' || c.stage === subFilter) && (!q || normalizeSearch(`${c.fullName} ${c.cedula} ${c.targetRole} ${c.phone}`).includes(q)));
  }, [companyCands, search, subFilter]);

  const activeCount = scopedWorkers.filter((w) => w.status === 'ACTIVO').length;
  const retiredCount = scopedWorkers.filter((w) => w.status === 'RETIRADO').length;
  const loanedCount = scopedWorkers.filter((w) => w.isLoanedIn).length;
  const totalPayrollUsd = companyPayroll.filter((p) => p.status !== 'ANULADA').reduce((s, p) => s + p.netPayUsd, 0);

  const openWorkerForm = (w?: Worker) => {
    setEditWorker(w || null);
    setWCed(w?.cedula || '');
    setWName(w?.fullName || '');
    setWRole(w?.role || '');
    setWCenter(w?.workCenter || '');
    setWHire(w?.hireDate || todayIso());
    setWShirt(w?.shirtSize || '');
    setWPants(w?.pantsSize || '');
    setWBoot(w?.bootSize || '');
    setWStart(w?.workStartTime || '08:00');
    setWEnd(w?.workEndTime || '17:00');
    setWDays(w?.workDaysPattern || 'LUN-VIE');
    setWInter(Boolean(w?.isInterdiario));
    setWorkerModal(true);
  };

  const saveWorker = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !wsId) return;
    setBusy(true);
    const payload = {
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
      workStartTime: wStart.trim(),
      workEndTime: wEnd.trim(),
      workDaysPattern: wDays.trim(),
      isInterdiario: wInter,
    };
    try {
      if (editWorker) await updateGenericWorkspaceRecord(db, wsId, 'workers', editWorker.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'workers', 'wrk', { ...payload, userId: user.uid });
      onNotify('Trabajador guardado.');
      setWorkerModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando trabajador', 'error');
    } finally {
      setBusy(false);
    }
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
    setPrReason((r?.settlementReason as typeof prReason) || 'REGULAR');
    setPrBase(String(r?.baseSalaryUsd ?? 0));
    setPrCesta(String(r?.cestaticketUsd ?? 40));
    setPrBonus(String(r?.bonusesUsd ?? 0));
    setPrNonSal(String(r?.nonSalaryBonusesUsd ?? 0));
    setPrWkndBonus(String(r?.weekendHolidayBonusUsd ?? r?.weekendHolidayUsd ?? 0));
    setPrVac(String(r?.vacationPayUsd ?? r?.vacationBonusUsd ?? 0));
    setPrPrest(String(r?.prestacionesUsd ?? r?.severanceUsd ?? 0));
    setPrLiq(String(r?.liquidationUsd ?? 0));
    setPrWkndDays(String(r?.weekendDaysWorked ?? 0));
    setPrHolidays(String(r?.holidaysWorked ?? 0));
    setPrDed(String(r?.deductionsUsd ?? 0));
    setPrRef(r?.paymentRef || '');
    setPrNotes(r?.notes || '');
    setPayModal(true);
  };

  const savePayroll = async (e: React.FormEvent) => {
    e.preventDefault();
    const w = scopedWorkers.find((x) => x.id === prWorkerId);
    if (!w || !wsId || !cid) return;
    const base = Math.max(0, parseFloat(prBase) || 0);
    const cesta = Math.max(0, parseFloat(prCesta) || 0);
    const bonus = Math.max(0, parseFloat(prBonus) || 0);
    const nonSal = Math.max(0, parseFloat(prNonSal) || 0);
    const wknd = Math.max(0, parseFloat(prWkndBonus) || 0);
    const vac = Math.max(0, parseFloat(prVac) || 0);
    const prest = Math.max(0, parseFloat(prPrest) || 0);
    const liq = Math.max(0, parseFloat(prLiq) || 0);
    const ded = Math.max(0, parseFloat(prDed) || 0);
    const net = Math.max(0, Number((base + cesta + bonus + nonSal + wknd + vac + prest + liq - ded).toFixed(2)));
    setBusy(true);
    const payload = {
      companyId: cid,
      workerId: w.id,
      workerCedula: w.cedula,
      workerName: w.fullName,
      role: w.role,
      workCenter: w.workCenter,
      periodLabel: prPeriod.trim(),
      periodMonth: todayIso().slice(0, 7),
      baseSalaryUsd: base,
      cestaticketUsd: cesta,
      nonSalaryBonusesUsd: nonSal,
      weekendHolidayBonusUsd: wknd,
      vacationPayUsd: vac,
      prestacionesUsd: prest,
      liquidationUsd: liq,
      bonusesUsd: bonus,
      deductionsUsd: ded,
      netPayUsd: net,
      bcvRate: bcvRate > 0 ? bcvRate : 45,
      settlementReason: prReason,
      weekendDaysWorked: Math.max(0, Math.min(31, parseInt(prWkndDays, 10) || 0)),
      holidaysWorked: Math.max(0, Math.min(31, parseInt(prHolidays, 10) || 0)),
      paymentRef: prRef.trim(),
      status: editPay?.status || 'BORRADOR',
      notes: prNotes.trim(),
    };
    try {
      if (editPay) await updateGenericWorkspaceRecord(db, wsId, 'payroll_records', editPay.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'payroll_records', 'pay', { ...payload, userId: user.uid });
      onNotify('Recibo de nómina / liquidación guardado.');
      setPayModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando nómina', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openCandForm = (c?: RecruitmentCandidate) => {
    setEditCand(c || null);
    setCaName(c?.fullName || '');
    setCaCed(c?.cedula || '');
    setCaPhone(c?.phone || '');
    setCaEmail(c?.email || '');
    setCaAddress(c?.address || '');
    setCaRole(c?.targetRole || '');
    setCaCenter(c?.targetWorkCenter || '');
    setCaStage(c?.stage || 'POSTULADO');
    setCaSalary(String(c?.salaryExpectationUsd ?? 0));
    setCaIntDate(c?.interviewDate || todayIso());
    setCaScore(String(c?.technicalTestScore ?? 80));
    setCaMed(c?.medicalExamStatus || 'PENDIENTE');
    setCaShirt(c?.declaredShirtSize || 'M');
    setCaPants(c?.declaredPantsSize || '32');
    setCaBoot(c?.declaredBootSize || '42');
    setCaUnifCond('NUEVO');
    setCaNotes(c?.interviewNotes || '');
    setCandModal(true);
  };

  const saveCand = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    const payload = {
      companyId: cid,
      fullName: caName.trim().toUpperCase(),
      cedula: caCed.trim().toUpperCase(),
      phone: caPhone.trim(),
      email: caEmail.trim(),
      address: caAddress.trim(),
      targetRole: caRole.trim().toUpperCase(),
      targetWorkCenter: caCenter.trim(),
      stage: caStage,
      salaryExpectationUsd: Math.max(0, parseFloat(caSalary) || 0),
      interviewDate: caIntDate,
      technicalTestScore: Math.max(0, Math.min(100, parseInt(caScore, 10) || 0)),
      medicalExamStatus: caMed,
      declaredShirtSize: caShirt.trim().toUpperCase(),
      declaredPantsSize: caPants.trim().toUpperCase(),
      declaredBootSize: caBoot.trim().toUpperCase(),
      uniformCondition: caUnifCond,
      interviewNotes: caNotes.trim(),
    };
    try {
      if (editCand) await updateGenericWorkspaceRecord(db, wsId, 'recruitment_candidates', editCand.id, payload);
      else await createGenericWorkspaceRecord(db, wsId, 'recruitment_candidates', 'cnd', { ...payload, userId: user.uid });
      onNotify('Candidato guardado.');
      setCandModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando candidato', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Talento Humano, Nómina y Reclutamiento"
        subtitle={`Gestión de nómina integral, prestaciones, liquidaciones y selección para ${company?.name || ''}`}
        actions={
          <>
            {onOpenImport && (
              <button type="button" onClick={() => onOpenImport('WORKERS')} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                <FileSpreadsheet className="h-3.5 w-3.5" /> Importar Personal
              </button>
            )}
            <button
              type="button"
              onClick={() => {
                if (tab === 'workers') {
                  exportRowsToCsv(`personal_${company?.shortName}.csv`, ['Cédula', 'Nombre', 'Cargo', 'Sede', 'Estado', 'Horario', 'Camisa', 'Pantalón', 'Bota'], filteredWorkers.map((w) => [w.cedula, w.fullName, w.role, w.workCenter, w.isLoanedIn ? 'PRESTAMO' : w.status, `${w.workStartTime || ''}-${w.workEndTime || ''}`, w.shirtSize, w.pantsSize, w.bootSize]));
                } else if (tab === 'payroll') {
                  exportRowsToCsv(`nomina_${company?.shortName}.csv`, ['Periodo', 'Trabajador', 'Cédula', 'Motivo', 'Base', 'Cestaticket', 'Bonos/Vac/Prest', 'Deducciones', 'Neto USD', 'Estado'], filteredPayroll.map((p) => [p.periodLabel, p.workerName, p.workerCedula, p.settlementReason || 'REGULAR', p.baseSalaryUsd, p.cestaticketUsd || 0, p.bonusesUsd + (p.nonSalaryBonusesUsd || 0) + (p.weekendHolidayBonusUsd || 0) + (p.vacationPayUsd || 0) + (p.prestacionesUsd || 0) + (p.liquidationUsd || 0), p.deductionsUsd, p.netPayUsd, p.status]));
                } else {
                  exportRowsToCsv(`candidatos_${company?.shortName}.csv`, ['Nombre', 'Cédula', 'Cargo', 'Etapa', 'Puntaje', 'Médico', 'Teléfono'], filteredCands.map((c) => [c.fullName, c.cedula, c.targetRole, c.stage, c.technicalTestScore || 0, c.medicalExamStatus || '', c.phone]));
                }
              }}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button
              type="button"
              onClick={() => {
                if (tab === 'workers') openWorkerForm();
                else if (tab === 'payroll') openPayForm();
                else openCandForm();
              }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> {tab === 'payroll' ? 'Nuevo Recibo' : tab === 'recruitment' ? 'Nuevo Candidato' : 'Nuevo Trabajador'}
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Nómina Acumulada" value={formatUsd(totalPayrollUsd)} helper={`${companyPayroll.length} recibos · ${formatBs(totalPayrollUsd, bcvRate)}`} tone="primary" onClick={() => setTab('payroll')} />
        <StatTile label="Personal Activo" value={String(activeCount)} tone="emerald" helper={`${loanedCount} en préstamo entrante`} onClick={() => setTab('workers')} />
        <StatTile label="Candidatos Selección" value={String(companyCands.length)} helper={`${companyCands.filter((c) => c.stage === 'SELECCIONADO').length} listos para contratar`} onClick={() => setTab('recruitment')} />
        <StatTile label="Personal Retirado" value={String(retiredCount)} helper="Histórico disponible" onClick={() => { setTab('workers'); setWorkerStatusFilter('RETIRADO'); }} />
      </div>

      <TabPills
        active={tab}
        onChange={(id) => {
          setTab(id as typeof tab);
          setSearch('');
          setSubFilter('TODOS');
        }}
        tabs={[
          { id: 'payroll', label: 'Nómina y Liquidaciones', count: companyPayroll.length, icon: <Wallet className="h-3.5 w-3.5" /> },
          { id: 'recruitment', label: 'Selección y Reclutamiento', count: companyCands.length, icon: <UserPlus className="h-3.5 w-3.5" /> },
          { id: 'workers', label: 'Directorio Personal', count: activeCount, icon: <Users className="h-3.5 w-3.5" /> },
        ]}
      />

      <SearchFilterBar
        search={search}
        onSearchChange={setSearch}
        placeholder="Buscar trabajador, cédula, cargo, periodo..."
        resultCount={tab === 'workers' ? filteredWorkers.length : tab === 'payroll' ? filteredPayroll.length : filteredCands.length}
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
            <option value="TODOS">Estado: Todos</option>
            <option value="BORRADOR">Borrador</option>
            <option value="APROBADA">Aprobada</option>
            <option value="PAGADA">Pagada</option>
            <option value="ANULADA">Anulada</option>
          </select>
        )}
        {tab === 'recruitment' && (
          <select value={subFilter} onChange={(e) => setSubFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
            <option value="TODOS">Todas las etapas</option>
            {CANDIDATE_STAGES.map((st) => <option key={st} value={st}>{st}</option>)}
          </select>
        )}
      </SearchFilterBar>

      {tab === 'payroll' && (
        filteredPayroll.length === 0 ? (
          <EmptyState title="Sin recibos de nómina" subtitle="Emite recibos quincenales, vacaciones, prestaciones o liquidaciones con cálculo BCV." />
        ) : (
          <div className="space-y-2.5">
            {filteredPayroll.map((p) => (
              <div key={p.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-bold">{p.workerName}</span>
                    <StatusBadge label={p.settlementReason || 'REGULAR'} tone="neutral" />
                    <StatusBadge label={p.status} tone={p.status === 'PAGADA' ? 'emerald' : p.status === 'APROBADA' ? 'primary' : p.status === 'ANULADA' ? 'crimson' : 'amber'} />
                  </div>
                  <div className="text-[11px] text-kalpe-inkMuted">{p.periodLabel} · {p.workerCedula} · {p.role} · {p.workCenter || '—'}</div>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <div className="mr-2 text-right font-mono">
                    <div className="text-sm font-bold">{formatUsd(p.netPayUsd)}</div>
                    <div className="text-[10px] text-kalpe-inkMuted">{formatBs(p.netPayUsd, p.bcvRate || bcvRate)}</div>
                  </div>
                  <button type="button" onClick={() => printPayrollReceiptDocument(p, company, snapshot.noteTemplates)} className="rounded-lg border border-kalpe-border p-1.5" title="Imprimir recibo"><Printer className="h-3.5 w-3.5" /></button>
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
        filteredCands.length === 0 ? (
          <EmptyState title="Sin candidatos en selección" subtitle="Registra postulantes con puntaje técnico, examen médico y tallas para incorporarlos en un clic." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredCands.map((c) => (
              <div key={c.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="font-bold">{c.fullName}</div>
                    <div className="font-mono text-[10px] text-kalpe-inkMuted">{c.cedula} · {c.phone}</div>
                  </div>
                  <StatusBadge label={c.stage} tone={c.stage === 'CONTRATADO' ? 'emerald' : c.stage === 'DESCARTADO' || c.stage === 'NO_CALIFICO' ? 'crimson' : 'primary'} />
                </div>
                <div className="mt-2 text-[11px] text-kalpe-inkMuted">Cargo: <strong>{c.targetRole}</strong> · Asp. {formatUsd(c.salaryExpectationUsd)}</div>
                <div className="text-[10px] text-kalpe-inkMuted">Prueba: {c.technicalTestScore ?? '—'} pts · Médico: {c.medicalExamStatus || 'PENDIENTE'}</div>
                <div className="mt-3 flex flex-wrap justify-end gap-1.5">
                  {c.stage !== 'CONTRATADO' && company && (
                    <button
                      type="button"
                      onClick={() => void hireCandidateToWorker(db, wsId, user, role, company, c).then(() => onNotify(`${c.fullName} contratado e incorporado a personal activo.`))}
                      className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                    >
                      <UserPlus className="h-3 w-3" /> Contratar
                    </button>
                  )}
                  <button type="button" onClick={() => openCandForm(c)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDeleteTarget({ col: 'recruitment_candidates', id: c.id, label: c.fullName })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'workers' && (
        filteredWorkers.length === 0 ? (
          <EmptyState title="Sin trabajadores en este filtro" subtitle="Por defecto solo se muestra personal ACTIVO." />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">Trabajador</th>
                  <th className="px-4 py-3">Cargo / Horario</th>
                  <th className="px-4 py-3">Sede / Centro</th>
                  <th className="px-4 py-3">Estado</th>
                  <th className="px-4 py-3 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredWorkers.map((w) => (
                  <tr key={w.id} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-3"><div className="font-bold">{w.fullName}</div><div className="font-mono text-[10px] text-kalpe-inkMuted">{w.cedula}</div></td>
                    <td className="px-4 py-3">
                      <div>{w.role}</div>
                      {w.workDaysPattern && <div className="text-[10px] text-kalpe-inkMuted">{w.workDaysPattern} ({w.workStartTime || '08:00'}-{w.workEndTime || '17:00'})</div>}
                    </td>
                    <td className="px-4 py-3">{w.workCenter || '—'}{w.isLoanedIn && <div className="text-[10px] text-kalpe-primary">Desde {w.loanOriginCompany}</div>}</td>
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

      {/* Worker Modal */}
      <ModalDialog open={workerModal} title={editWorker ? 'Editar Trabajador' : 'Nuevo Trabajador'} size="md" onClose={() => setWorkerModal(false)}>
        <form onSubmit={saveWorker} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cédula *"><input required minLength={4} value={wCed} onChange={(e) => setWCed(e.target.value)} className={inputCls} /></Field>
            <Field label="Fecha ingreso"><input type="date" value={wHire} onChange={(e) => setWHire(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Nombre completo *"><input required minLength={2} value={wName} onChange={(e) => setWName(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Cargo *"><input required value={wRole} onChange={(e) => setWRole(e.target.value)} className={inputCls} /></Field>
            <Field label="Centro / Sede"><input value={wCenter} onChange={(e) => setWCenter(e.target.value)} className={inputCls} /></Field>
            <Field label="Hora entrada"><input type="time" value={wStart} onChange={(e) => setWStart(e.target.value)} className={inputCls} /></Field>
            <Field label="Hora salida"><input type="time" value={wEnd} onChange={(e) => setWEnd(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-4">
            <Field label="Días Laborales"><input value={wDays} onChange={(e) => setWDays(e.target.value)} className={inputCls} /></Field>
            <Field label="Camisa"><input value={wShirt} onChange={(e) => setWShirt(e.target.value)} className={inputCls} /></Field>
            <Field label="Pantalón"><input value={wPants} onChange={(e) => setWPants(e.target.value)} className={inputCls} /></Field>
            <Field label="Bota"><input value={wBoot} onChange={(e) => setWBoot(e.target.value)} className={inputCls} /></Field>
          </div>
          <label className="flex items-center gap-2 text-xs"><input type="checkbox" checked={wInter} onChange={(e) => setWInter(e.target.checked)} /> Régimen Interdiario</label>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setWorkerModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Payroll Modal */}
      <ModalDialog open={payModal} title={editPay ? 'Editar Recibo Nómina' : 'Nuevo Recibo de Nómina / Liquidación'} size="lg" onClose={() => setPayModal(false)}>
        <form onSubmit={savePayroll} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Trabajador *">
              <select required value={prWorkerId} onChange={(e) => setPrWorkerId(e.target.value)} className={inputCls}>
                {scopedWorkers.map((w) => <option key={w.id} value={w.id}>{w.fullName} ({w.cedula})</option>)}
              </select>
            </Field>
            <Field label="Motivo de Pago">
              <select value={prReason} onChange={(e) => setPrReason(e.target.value as typeof prReason)} className={inputCls}>
                <option value="REGULAR">Regular</option>
                <option value="VACACIONES">Vacaciones</option>
                <option value="PRESTACIONES">Prestaciones Sociales</option>
                <option value="LIQUIDACION">Liquidación</option>
                <option value="RENUNCIA">Renuncia</option>
                <option value="REENGANCHE">Reenganche</option>
              </select>
            </Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Periodo *"><input required minLength={2} value={prPeriod} onChange={(e) => setPrPeriod(e.target.value)} className={inputCls} /></Field>
            <Field label="Salario base USD"><input type="number" min="0" step="0.01" value={prBase} onChange={(e) => setPrBase(e.target.value)} className={inputCls} /></Field>
            <Field label="Cestaticket USD"><input type="number" min="0" step="0.01" value={prCesta} onChange={(e) => setPrCesta(e.target.value)} className={inputCls} /></Field>
            <Field label="Bonos salariales USD"><input type="number" min="0" step="0.01" value={prBonus} onChange={(e) => setPrBonus(e.target.value)} className={inputCls} /></Field>
            <Field label="Bonos no salariales USD"><input type="number" min="0" step="0.01" value={prNonSal} onChange={(e) => setPrNonSal(e.target.value)} className={inputCls} /></Field>
            <Field label="Bono fines/feriados USD"><input type="number" min="0" step="0.01" value={prWkndBonus} onChange={(e) => setPrWkndBonus(e.target.value)} className={inputCls} /></Field>
            <Field label="Vacaciones USD"><input type="number" min="0" step="0.01" value={prVac} onChange={(e) => setPrVac(e.target.value)} className={inputCls} /></Field>
            <Field label="Prestaciones USD"><input type="number" min="0" step="0.01" value={prPrest} onChange={(e) => setPrPrest(e.target.value)} className={inputCls} /></Field>
            <Field label="Liquidación USD"><input type="number" min="0" step="0.01" value={prLiq} onChange={(e) => setPrLiq(e.target.value)} className={inputCls} /></Field>
            <Field label="Días fin de semana"><input type="number" min="0" max="31" value={prWkndDays} onChange={(e) => setPrWkndDays(e.target.value)} className={inputCls} /></Field>
            <Field label="Feriados laborados"><input type="number" min="0" max="31" value={prHolidays} onChange={(e) => setPrHolidays(e.target.value)} className={inputCls} /></Field>
            <Field label="Deducciones USD"><input type="number" min="0" step="0.01" value={prDed} onChange={(e) => setPrDed(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Referencia pago"><input value={prRef} onChange={(e) => setPrRef(e.target.value)} className={inputCls} /></Field>
            <Field label="Notas"><input value={prNotes} onChange={(e) => setPrNotes(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setPayModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar Recibo</button>
          </div>
        </form>
      </ModalDialog>

      {/* Candidate Modal */}
      <ModalDialog open={candModal} title={editCand ? 'Editar Candidato' : 'Nuevo Candidato'} size="lg" onClose={() => setCandModal(false)}>
        <form onSubmit={saveCand} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Nombre completo *"><input required minLength={2} value={caName} onChange={(e) => setCaName(e.target.value)} className={inputCls} /></Field>
            <Field label="Cédula *"><input required value={caCed} onChange={(e) => setCaCed(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={caPhone} onChange={(e) => setCaPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="Email"><input value={caEmail} onChange={(e) => setCaEmail(e.target.value)} className={inputCls} /></Field>
            <Field label="Cargo aspirado *"><input required minLength={2} value={caRole} onChange={(e) => setCaRole(e.target.value)} className={inputCls} /></Field>
            <Field label="Sede objetivo"><input value={caCenter} onChange={(e) => setCaCenter(e.target.value)} className={inputCls} /></Field>
            <Field label="Etapa">
              <select value={caStage} onChange={(e) => setCaStage(e.target.value as RecruitmentCandidate['stage'])} className={inputCls}>
                {CANDIDATE_STAGES.map((st) => <option key={st} value={st}>{st}</option>)}
              </select>
            </Field>
            <Field label="Aspiración USD"><input type="number" min="0" step="0.01" value={caSalary} onChange={(e) => setCaSalary(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Fecha entrevista"><input type="date" value={caIntDate} onChange={(e) => setCaIntDate(e.target.value)} className={inputCls} /></Field>
            <Field label="Puntaje prueba (0-100)"><input type="number" min="0" max="100" value={caScore} onChange={(e) => setCaScore(e.target.value)} className={inputCls} /></Field>
            <Field label="Examen médico"><input value={caMed} onChange={(e) => setCaMed(e.target.value)} className={inputCls} /></Field>
            <Field label="Camisa"><input value={caShirt} onChange={(e) => setCaShirt(e.target.value)} className={inputCls} /></Field>
            <Field label="Pantalón"><input value={caPants} onChange={(e) => setCaPants(e.target.value)} className={inputCls} /></Field>
            <Field label="Bota"><input value={caBoot} onChange={(e) => setCaBoot(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Dirección"><input value={caAddress} onChange={(e) => setCaAddress(e.target.value)} className={inputCls} /></Field>
            <Field label="Condición Uniforme">
              <select value={caUnifCond} onChange={(e) => setCaUnifCond(e.target.value as typeof caUnifCond)} className={inputCls}>
                <option value="NUEVO">Nuevo</option>
                <option value="USADO">Usado</option>
                <option value="UN24">UN24</option>
                <option value="UM24">UM24</option>
              </select>
            </Field>
          </div>
          <Field label="Notas de entrevista"><textarea rows={2} value={caNotes} onChange={(e) => setCaNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCandModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar Candidato</button>
          </div>
        </form>
      </ModalDialog>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Eliminar registro"
        message={`¿Eliminar "${deleteTarget?.label || ''}"?`}
        danger
        busy={busy}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={() => {
          if (!deleteTarget) return;
          setBusy(true);
          void deleteGenericWorkspaceRecord(db, wsId, deleteTarget.col, deleteTarget.id)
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
