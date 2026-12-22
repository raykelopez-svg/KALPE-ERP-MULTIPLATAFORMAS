import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Archive,
  Ban,
  CheckCircle2,
  Download,
  Edit3,
  HardHat,
  Layers,
  PackageCheck,
  Plus,
  Printer,
  ShieldCheck,
  Trash2,
  UserPlus,
  Wallet,
} from 'lucide-react';
import type {
  ErpRole,
  ErpSnapshot,
  ImportEntityType,
  PayrollRecord,
  RecruitmentCandidate,
} from '../../lib/types';
import {
  createBatchPayrollForSite,
  createGenericWorkspaceRecord,
  createPurchaseRequest,
  deleteGenericWorkspaceRecord,
  hireCandidateToWorker,
  updateGenericWorkspaceRecord,
} from '../../lib/erpService';
import {
  formatBs,
  formatUsd,
  getCompanyScopedWorkers,
  normalizeSearch,
  printHtmlDocument,
  printPayrollReceiptDocument,
  resolveCompanyLogoSrc,
  todayIso,
} from '../../lib/formatters';
import { formatFirestoreError, getRoleCapabilities } from '../../lib/permissions';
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
import { UniversalExportModal } from '../tools/UniversalExportModal';
import { EppModule } from './EppModule';
import { SslLopcymatTab } from './SslLopcymatTab';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onOpenImport?: (entity: ImportEntityType) => void;
  initialTab?: 'payroll' | 'recruitment' | 'epp' | 'ssl';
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

export const HrModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport, initialTab }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [tab, setTab] = useState<'payroll' | 'recruitment' | 'epp' | 'ssl'>(initialTab || 'payroll');
  React.useEffect(() => {
    if (initialTab) setTab(initialTab);
  }, [initialTab]);
  const [search, setSearch] = useState('');
  const [subFilter, setSubFilter] = useState('TODOS');
  const [candArchiveMode, setCandArchiveMode] = useState<'ACTIVE' | 'ARCHIVE'>('ACTIVE');
  const [exportOpen, setExportOpen] = useState(false);
  const [busy, setBusy] = useState(false);

  // Modals
  const [payModal, setPayModal] = useState(false);
  const [batchPayModal, setBatchPayModal] = useState(false);
  const [editPay, setEditPay] = useState<PayrollRecord | null>(null);
  const [voidTarget, setVoidTarget] = useState<PayrollRecord | null>(null);
  const [voidReason, setVoidReason] = useState('');
  const [candModal, setCandModal] = useState(false);
  const [editCand, setEditCand] = useState<RecruitmentCandidate | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<{ col: string; id: string; label: string } | null>(null);

  // Batch payroll by site form
  const [bpSite, setBpSite] = useState('TODAS');
  const [bpPeriod, setBpPeriod] = useState(`Quincena ${todayIso()}`);
  const [bpDate, setBpDate] = useState(todayIso());
  const [bpBase, setBpBase] = useState('120');
  const [bpCesta, setBpCesta] = useState('40');
  const [bpBonus, setBpBonus] = useState('0');
  const [bpDed, setBpDed] = useState('0');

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

  // Candidate form (with technicalTestNotes, medicalExamNotes, fitted sizes)
  const [caName, setCaName] = useState('');
  const [caCed, setCaCed] = useState('');
  const [caPhone, setCaPhone] = useState('');
  const [caEmail, setCaEmail] = useState('');
  const [caAddress, setCaAddress] = useState('');
  const [caRole, setCaRole] = useState('');
  const [caCenter, setCaCenter] = useState('');
  const [caStage, setCaStage] = useState<RecruitmentCandidate['stage']>('POSTULADO');
  const [caDecisionReason, setCaDecisionReason] = useState('');
  const [caSalary, setCaSalary] = useState('0');
  const [caIntDate, setCaIntDate] = useState(todayIso());
  const [caScore, setCaScore] = useState('80');
  const [caTechNotes, setCaTechNotes] = useState('');
  const [caMed, setCaMed] = useState('PENDIENTE');
  const [caMedNotes, setCaMedNotes] = useState('');
  const [caShirt, setCaShirt] = useState('M');
  const [caPants, setCaPants] = useState('32');
  const [caBoot, setCaBoot] = useState('42');
  const [caFitShirt, setCaFitShirt] = useState('');
  const [caFitPants, setCaFitPants] = useState('');
  const [caFitBoot, setCaFitBoot] = useState('');
  const [caUnifCond, setCaUnifCond] = useState<'NUEVO' | 'USADO' | 'UN24' | 'UM24'>('NUEVO');
  const [caNotes, setCaNotes] = useState('');

  const scopedWorkers = useMemo(
    () => getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid),
    [snapshot.workers, snapshot.workerLoans, cid]
  );
  const companyPayroll = useMemo(() => snapshot.payrollRecords.filter((p) => p.companyId === cid), [snapshot.payrollRecords, cid]);
  const companyCands = useMemo(() => snapshot.candidates.filter((c) => c.companyId === cid), [snapshot.candidates, cid]);

  const filteredPayroll = useMemo(() => {
    const q = normalizeSearch(search);
    return companyPayroll.filter(
      (p) =>
        (subFilter === 'TODOS' || p.status === subFilter) &&
        (!q || normalizeSearch(`${p.workerName} ${p.workerCedula} ${p.periodLabel} ${p.workCenter} ${p.settlementReason || ''}`).includes(q))
    );
  }, [companyPayroll, search, subFilter]);

  const payrollGroupedBySede = useMemo(() => {
    const groups = new Map<string, { sede: string; totalUsd: number; items: PayrollRecord[] }>();
    for (const p of filteredPayroll) {
      const sede = (p.workCenter || company?.shortName || 'SIN SEDE').trim().toUpperCase();
      const prev = groups.get(sede) || { sede, totalUsd: 0, items: [] };
      if (p.status !== 'ANULADA') prev.totalUsd += p.netPayUsd;
      prev.items.push(p);
      groups.set(sede, prev);
    }
    return Array.from(groups.values()).sort((a, b) => a.sede.localeCompare(b.sede));
  }, [filteredPayroll, company?.shortName]);

  const activeWorkers = useMemo(
    () => scopedWorkers.filter((w) => w.status === 'ACTIVO'),
    [scopedWorkers]
  );

  const activeWorkCenters = useMemo(
    () =>
      Array.from(
        new Set(activeWorkers.map((w) => (w.workCenter || company?.shortName || 'SIN SEDE').trim().toUpperCase()))
      ).sort(),
    [activeWorkers, company?.shortName]
  );

  const ARCHIVE_STAGES = new Set<RecruitmentCandidate['stage']>(['CONTRATADO', 'NO_CALIFICO', 'DESCARTADO']);
  const activeCandCount = useMemo(
    () => companyCands.filter((c) => !ARCHIVE_STAGES.has(c.stage)).length,
    [companyCands]
  );
  const archivedCandCount = useMemo(
    () => companyCands.filter((c) => ARCHIVE_STAGES.has(c.stage)).length,
    [companyCands]
  );

  const filteredCands = useMemo(() => {
    const q = normalizeSearch(search);
    return companyCands.filter((c) => {
      const isArch = ARCHIVE_STAGES.has(c.stage);
      const matchesArchive = candArchiveMode === 'ARCHIVE' ? isArch : !isArch;
      const matchesStage = subFilter === 'TODOS' || c.stage === subFilter;
      return (
        matchesArchive &&
        matchesStage &&
        (!q || normalizeSearch(`${c.fullName} ${c.cedula} ${c.targetRole} ${c.phone} ${c.targetWorkCenter}`).includes(q))
      );
    });
  }, [companyCands, search, subFilter, candArchiveMode]);

  const totalPayrollUsd = companyPayroll.filter((p) => p.status !== 'ANULADA').reduce((s, p) => s + p.netPayUsd, 0);
  const paidPayrollUsd = companyPayroll.filter((p) => p.status === 'PAGADA').reduce((s, p) => s + p.netPayUsd, 0);
  const readyToHireCount = companyCands.filter((c) => c.stage === 'SELECCIONADO').length;
  const hiredCount = companyCands.filter((c) => c.stage === 'CONTRATADO').length;

  const printSedeSummaryPdf = (sede: string, items: PayrollRecord[], totalUsd: number) => {
    const logoSrc = company ? resolveCompanyLogoSrc(company) : '';
    const esc = (s: string) =>
      String(s || '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');
    const rowsHtml = items
      .map(
        (p) => `<tr>
          <td>${esc(p.workerName)}</td>
          <td>${esc(p.workerCedula)}</td>
          <td>${esc(p.role)}</td>
          <td>${esc(p.periodLabel)}</td>
          <td style="text-align:right;">${formatUsd(p.baseSalaryUsd)}</td>
          <td style="text-align:right;">${formatUsd(p.cestaticketUsd || 0)}</td>
          <td style="text-align:right;">${formatUsd(p.bonusesUsd + (p.nonSalaryBonusesUsd || 0) + (p.weekendHolidayBonusUsd || 0))}</td>
          <td style="text-align:right;">${formatUsd(p.deductionsUsd)}</td>
          <td style="text-align:right;font-weight:700;">${formatUsd(p.netPayUsd)}</td>
          <td style="text-align:right;">${formatBs(p.netPayUsd, p.bcvRate || bcvRate)}</td>
          <td>${esc(p.status)}</td>
        </tr>`
      )
      .join('');
    const html = `<!doctype html><html lang="es"><head><meta charset="utf-8"/><title>Planilla Resumen — ${esc(sede)}</title>
      <style>
        @page{size:landscape;margin:12mm;}
        body{font-family:'Plus Jakarta Sans',system-ui,sans-serif;color:#0F172A;margin:0;padding:12px;}
        .hdr{display:flex;justify-content:space-between;align-items:center;border-bottom:2px solid #1B365D;padding-bottom:8px;margin-bottom:12px;}
        table{width:100%;border-collapse:collapse;font-size:10px;}
        th{background:#1B365D;color:#fff;padding:6px;text-align:left;border:1px solid #cbd5e1;}
        td{padding:5px 6px;border:1px solid #e2e8f0;}
        .tot{margin-top:12px;text-align:right;font-size:12px;font-weight:800;}
      </style></head><body>
      <div class="hdr">
        <div style="display:flex;align-items:center;gap:10px;">
          ${logoSrc ? `<img src="${esc(logoSrc)}" style="height:40px;max-width:120px;object-fit:contain;" />` : ''}
          <div>
            <div style="font-size:14px;font-weight:800;">${esc(company?.name || 'Kalpe ERP')}</div>
            <div style="font-size:10px;color:#475569;">RIF: ${esc(company?.rif || '')} · Planilla Resumen de Nómina</div>
          </div>
        </div>
        <div style="text-align:right;">
          <div style="font-size:13px;font-weight:800;color:#1B365D;">SEDE: ${esc(sede)}</div>
          <div style="font-size:10px;color:#475569;">${items.length} recibos · Tasa BCV ${bcvRate.toFixed(2)} · ${todayIso()}</div>
        </div>
      </div>
      <table>
        <thead><tr><th>Trabajador</th><th>Cédula</th><th>Cargo</th><th>Periodo</th><th>Base</th><th>Cestaticket</th><th>Bonos</th><th>Deduc.</th><th>Neto USD</th><th>Equiv. Bs</th><th>Estado</th></tr></thead>
        <tbody>${rowsHtml}</tbody>
      </table>
      <div class="tot">Total Neto Sede: ${formatUsd(totalUsd)} · ${formatBs(totalUsd, bcvRate)}</div>
      <script>window.onload=()=>window.print();</script></body></html>`;
    printHtmlDocument(`Planilla Resumen — ${sede}`, html);
  };

  const submitBatchPayroll = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    const targetWorkers =
      bpSite === 'TODAS'
        ? activeWorkers
        : activeWorkers.filter(
            (w) => (w.workCenter || company?.shortName || 'SIN SEDE').trim().toUpperCase() === bpSite
          );
    if (targetWorkers.length === 0) {
      onNotify('No hay trabajadores activos en esa sede.', 'error');
      return;
    }
    setBusy(true);
    try {
      const created = await createBatchPayrollForSite(
        db,
        wsId,
        user,
        cid,
        bpSite === 'TODAS' ? company?.shortName || 'GENERAL' : bpSite,
        targetWorkers,
        {
          periodLabel: bpPeriod,
          paymentDate: bpDate,
          bcvRate,
          defaultBaseSalaryUsd: parseFloat(bpBase) || 0,
          defaultCestaticketUsd: parseFloat(bpCesta) || 0,
          defaultBonusUsd: parseFloat(bpBonus) || 0,
          defaultDeductionsUsd: parseFloat(bpDed) || 0,
        }
      );
      onNotify(`Nómina en lote creada: ${created} recibos en BORRADOR para ${bpSite}.`);
      setBatchPayModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error generando nómina en lote', 'error');
    } finally {
      setBusy(false);
    }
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

  const confirmVoidPayroll = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!voidTarget || !wsId) return;
    setBusy(true);
    try {
      await updateGenericWorkspaceRecord(db, wsId, 'payroll_records', voidTarget.id, {
        status: 'ANULADA',
        voidReason: voidReason.trim() || 'Anulado por RRHH',
      });
      onNotify(`Recibo de ${voidTarget.workerName} anulado.`);
      setVoidTarget(null);
      setVoidReason('');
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
    setCaDecisionReason(c?.decisionReason || '');
    setCaSalary(String(c?.salaryExpectationUsd ?? 0));
    setCaIntDate(c?.interviewDate || todayIso());
    setCaScore(String(c?.technicalTestScore ?? 80));
    setCaTechNotes(c?.technicalTestNotes || '');
    setCaMed(c?.medicalExamStatus || 'PENDIENTE');
    setCaMedNotes(c?.medicalExamNotes || '');
    setCaShirt(c?.declaredShirtSize || 'M');
    setCaPants(c?.declaredPantsSize || '32');
    setCaBoot(c?.declaredBootSize || '42');
    setCaFitShirt(c?.fittedShirtSize || '');
    setCaFitPants(c?.fittedPantsSize || '');
    setCaFitBoot(c?.fittedBootSize || '');
    setCaUnifCond((c?.uniformCondition as typeof caUnifCond) || 'NUEVO');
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
      decisionReason: caDecisionReason.trim(),
      salaryExpectationUsd: Math.max(0, parseFloat(caSalary) || 0),
      interviewDate: caIntDate,
      technicalTestScore: Math.max(0, Math.min(100, parseInt(caScore, 10) || 0)),
      technicalTestNotes: caTechNotes.trim(),
      medicalExamStatus: caMed.trim(),
      medicalExamNotes: caMedNotes.trim(),
      declaredShirtSize: caShirt.trim().toUpperCase(),
      declaredPantsSize: caPants.trim().toUpperCase(),
      declaredBootSize: caBoot.trim().toUpperCase(),
      fittedShirtSize: caFitShirt.trim().toUpperCase(),
      fittedPantsSize: caFitPants.trim().toUpperCase(),
      fittedBootSize: caFitBoot.trim().toUpperCase(),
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

  const requestUniformForCandidate = async (c: RecruitmentCandidate) => {
    if (!wsId || !company) return;
    setBusy(true);
    try {
      const shirt = (c.fittedShirtSize || c.declaredShirtSize || 'M').trim().toUpperCase();
      const pants = (c.fittedPantsSize || c.declaredPantsSize || '32').trim().toUpperCase();
      const boot = (c.fittedBootSize || c.declaredBootSize || '42').trim().toUpperCase();
      const companyProducts = snapshot.products.filter((p) => p.companyId === cid);
      const findCatalogGarment = (keywords: string[], size: string) => {
        const sizeNorm = normalizeSearch(size);
        const byKeyword = companyProducts.filter((p) => {
          const hay = normalizeSearch(`${p.sku} ${p.description} ${p.category}`);
          return keywords.some((kw) => hay.includes(kw));
        });
        return (
          byKeyword.find((p) => normalizeSearch(`${p.sku} ${p.description}`).includes(sizeNorm)) ||
          byKeyword[0] ||
          null
        );
      };
      const shirtProd = findCatalogGarment(['camisa', 'chemise', 'franela', 'uniforme'], shirt);
      const pantsProd = findCatalogGarment(['pantalon', 'jean', 'braga'], pants);
      const bootProd = findCatalogGarment(['bota', 'zapato', 'calzado'], boot);

      const code = await createPurchaseRequest(db, wsId, user, role, company, {
        title: `Dotación Inicial RRHH — ${c.fullName}`,
        supplierId: '',
        supplierName: 'Almacén / Dotación Interna EPP',
        urgency: 'ALTA',
        justification: `Solicitud automática desde Selección RRHH para ${c.fullName} (${c.cedula}) · Sede: ${c.targetWorkCenter || company.shortName} · Condición: ${c.uniformCondition || 'NUEVO'}`,
        items: [
          {
            productId: shirtProd?.id || '',
            sku: shirtProd?.sku || `EPP-CAM-${shirt}`,
            description: shirtProd
              ? `${shirtProd.description} (Talla ${shirt} · ${c.uniformCondition || 'NUEVO'})`
              : `Camisa / Chemise Uniforme Talla ${shirt} (${c.uniformCondition || 'NUEVO'})`,
            uom: shirtProd?.uom || 'UND',
            quantity: 2,
            unitCostUsd: shirtProd?.averageCostUsd || 0,
            ivaPercent: shirtProd?.ivaPercent ?? 0,
            rubro: 'UNIFORMES_EPP',
          },
          {
            productId: pantsProd?.id || '',
            sku: pantsProd?.sku || `EPP-PAN-${pants}`,
            description: pantsProd
              ? `${pantsProd.description} (Talla ${pants} · ${c.uniformCondition || 'NUEVO'})`
              : `Pantalón Operativo Talla ${pants} (${c.uniformCondition || 'NUEVO'})`,
            uom: pantsProd?.uom || 'UND',
            quantity: 2,
            unitCostUsd: pantsProd?.averageCostUsd || 0,
            ivaPercent: pantsProd?.ivaPercent ?? 0,
            rubro: 'UNIFORMES_EPP',
          },
          {
            productId: bootProd?.id || '',
            sku: bootProd?.sku || `EPP-BOT-${boot}`,
            description: bootProd
              ? `${bootProd.description} (Talla ${boot})`
              : `Botas de Seguridad Talla ${boot}`,
            uom: bootProd?.uom || 'PAR',
            quantity: 1,
            unitCostUsd: bootProd?.averageCostUsd || 0,
            ivaPercent: bootProd?.ivaPercent ?? 0,
            rubro: 'UNIFORMES_EPP',
          },
        ],
      });
      await updateGenericWorkspaceRecord(db, wsId, 'recruitment_candidates', c.id, {
        uniformRequestedToWarehouse: true,
      });
      onNotify(`Solicitud de uniforme ${code} enviada a Almacén/Compras para ${c.fullName}.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error solicitando uniforme', 'error');
    } finally {
      setBusy(false);
    }
  };

  const companyEppCount = useMemo(() => snapshot.eppRecords.filter((e) => e.companyId === cid).length, [snapshot.eppRecords, cid]);
  const companySslCount = useMemo(() => snapshot.sslRecords.filter((s) => s.companyId === cid).length, [snapshot.sslRecords, cid]);

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Nómina, Selección, EPP y Seguridad Laboral (LOPCYMAT)"
        subtitle={`Nómina integral por sede, reclutamiento, control de EPP/uniformes y departamento SSL (INPSASEL) de ${company?.name || ''}`}
        actions={
          (tab === 'payroll' || tab === 'recruitment') ? (
            <>
              {tab === 'payroll' && (
                <button
                  type="button"
                  onClick={() => setBatchPayModal(true)}
                  className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/60 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary"
                >
                  <Layers className="h-3.5 w-3.5" /> Nómina en Lote
                </button>
              )}
              <button
                type="button"
                onClick={() => setExportOpen(true)}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
              >
                <Download className="h-3.5 w-3.5" /> Exportar
              </button>
              <button
                type="button"
                data-tour-id="hr_add_fab"
                onClick={() => (tab === 'payroll' ? openPayForm() : openCandForm())}
                className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
              >
                <Plus className="h-3.5 w-3.5" /> {tab === 'payroll' ? 'Nuevo Recibo' : 'Nuevo Candidato'}
              </button>
            </>
          ) : undefined
        }
      />

      {(tab === 'payroll' || tab === 'recruitment') && (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <StatTile label="Nómina Activa" value={formatUsd(totalPayrollUsd)} helper={`${companyPayroll.filter((p) => p.status !== 'ANULADA').length} recibos · ${formatBs(totalPayrollUsd, bcvRate)}`} tone="primary" onClick={() => setTab('payroll')} />
          <StatTile label="Nómina Pagada" value={formatUsd(paidPayrollUsd)} helper={formatBs(paidPayrollUsd, bcvRate)} tone="emerald" onClick={() => setTab('payroll')} />
          <StatTile label="En Selección" value={String(companyCands.length)} helper={`${readyToHireCount} seleccionados listos`} onClick={() => setTab('recruitment')} />
          <StatTile label="EPP y LOPCYMAT" value={`${companyEppCount} / ${companySslCount}`} helper={`${hiredCount} contratados · Click para SSL`} onClick={() => setTab('ssl')} />
        </div>
      )}

      <div data-tour-id="hr_tabs_bar">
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
            { id: 'epp', label: 'EPP y Uniformes', count: companyEppCount, icon: <HardHat className="h-3.5 w-3.5" /> },
            { id: 'ssl', label: 'Seguridad y Salud Laboral (LOPCYMAT)', count: companySslCount, icon: <ShieldCheck className="h-3.5 w-3.5" /> },
          ]}
        />
      </div>

      {tab === 'epp' && (
        <EppModule
          db={db}
          user={user}
          role={role}
          snapshot={snapshot}
          onNotify={onNotify}
          onOpenImport={onOpenImport}
          embedded
        />
      )}

      {tab === 'ssl' && (
        <SslLopcymatTab
          db={db}
          user={user}
          role={role}
          snapshot={snapshot}
          onNotify={onNotify}
          onOpenEppDelivery={() => setTab('epp')}
        />
      )}

      {(tab === 'payroll' || tab === 'recruitment') && (
        <SearchFilterBar
          search={search}
          onSearchChange={setSearch}
          placeholder={tab === 'payroll' ? 'Buscar trabajador, cédula, sede, periodo...' : 'Buscar candidato, cédula, cargo, sede...'}
          resultCount={tab === 'payroll' ? filteredPayroll.length : filteredCands.length}
        >
          {tab === 'payroll' ? (
            <select value={subFilter} onChange={(e) => setSubFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Estado: Todos</option>
              <option value="BORRADOR">Borrador</option>
              <option value="APROBADA">Aprobada</option>
              <option value="PAGADA">Pagada</option>
              <option value="ANULADA">Anulada</option>
            </select>
          ) : (
            <div className="flex flex-wrap items-center gap-1.5">
              <button
                type="button"
                onClick={() => { setCandArchiveMode('ACTIVE'); setSubFilter('TODOS'); }}
                className={`rounded-xl px-2.5 py-2 text-xs font-bold ${candArchiveMode === 'ACTIVE' ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'}`}
              >
                En Proceso ({activeCandCount})
              </button>
              <button
                type="button"
                onClick={() => { setCandArchiveMode('ARCHIVE'); setSubFilter('TODOS'); }}
                className={`inline-flex items-center gap-1 rounded-xl px-2.5 py-2 text-xs font-bold ${candArchiveMode === 'ARCHIVE' ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'}`}
              >
                <Archive className="h-3.5 w-3.5" /> Archivo / Descartados ({archivedCandCount})
              </button>
              <select value={subFilter} onChange={(e) => setSubFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
                <option value="TODOS">Todas las etapas</option>
                {CANDIDATE_STAGES.map((st) => <option key={st} value={st}>{st}</option>)}
              </select>
            </div>
          )}
        </SearchFilterBar>
      )}

      {tab === 'payroll' && (
        filteredPayroll.length === 0 ? (
          <EmptyState title="Sin recibos de nómina" subtitle="Emite recibos quincenales, vacaciones, prestaciones o liquidaciones agrupados por sede con cálculo BCV." />
        ) : (
          <div className="space-y-4">
            {payrollGroupedBySede.map((grp) => (
              <div key={grp.sede} className="space-y-2">
                <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/60 px-4 py-2 text-xs">
                  <div className="font-extrabold uppercase tracking-wide text-kalpe-primary">
                    Sede: {grp.sede} <span className="ml-1 font-mono text-[11px] font-semibold text-kalpe-inkMuted">({grp.items.length} recibos)</span>
                  </div>
                  <div className="flex flex-wrap items-center gap-3">
                    <div className="font-mono font-bold">
                      Subtotal: {formatUsd(grp.totalUsd)} <span className="text-[11px] text-kalpe-inkMuted">· {formatBs(grp.totalUsd, bcvRate)}</span>
                    </div>
                    <button
                      type="button"
                      onClick={() => printSedeSummaryPdf(grp.sede, grp.items, grp.totalUsd)}
                      className="inline-flex items-center gap-1 rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1 text-[11px] font-bold hover:border-kalpe-primary"
                    >
                      <Printer className="h-3 w-3" /> Planilla Resumen PDF
                    </button>
                  </div>
                </div>
                {grp.items.map((p) => (
                  <div key={p.id} className="flex flex-col justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs sm:flex-row sm:items-center">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-bold">{p.workerName}</span>
                        <StatusBadge label={p.settlementReason || 'REGULAR'} tone="neutral" />
                        <StatusBadge label={p.status} tone={p.status === 'PAGADA' ? 'emerald' : p.status === 'APROBADA' ? 'primary' : p.status === 'ANULADA' ? 'crimson' : 'amber'} />
                      </div>
                      <div className="text-[11px] text-kalpe-inkMuted">{p.periodLabel} · {p.workerCedula} · {p.role}</div>
                      {p.status === 'ANULADA' && p.voidReason && (
                        <div className="mt-1 text-[11px] text-kalpe-crimson">Motivo anulación: {p.voidReason}</div>
                      )}
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      <div className="mr-2 text-right font-mono">
                        <div className="text-sm font-bold">{formatUsd(p.netPayUsd)}</div>
                        <div className="text-[10px] text-kalpe-inkMuted">{formatBs(p.netPayUsd, p.bcvRate || bcvRate)}</div>
                      </div>
                      <button type="button" onClick={() => printPayrollReceiptDocument(p, company, snapshot.noteTemplates)} className="rounded-lg border border-kalpe-border p-1.5" title="Imprimir recibo"><Printer className="h-3.5 w-3.5" /></button>
                      {getRoleCapabilities(snapshot.workspace, user.uid, role).canManagePayroll && (
                        <>
                          <button type="button" onClick={() => openPayForm(p)} className="rounded-lg border border-kalpe-border p-1.5" title="Editar"><Edit3 className="h-3.5 w-3.5" /></button>
                          {p.status === 'BORRADOR' && <button type="button" onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'payroll_records', p.id, { status: 'APROBADA' }).then(() => onNotify('Nómina aprobada.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="rounded-lg bg-kalpe-primary px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primaryInk">Aprobar</button>}
                          {p.status === 'APROBADA' && <button type="button" onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'payroll_records', p.id, { status: 'PAGADA' }).then(() => onNotify('Nómina marcada pagada.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"><CheckCircle2 className="inline h-3 w-3" /> Pagar</button>}
                          {p.status !== 'ANULADA' && (
                            <button type="button" onClick={() => { setVoidTarget(p); setVoidReason(''); }} className="rounded-lg border border-kalpe-amber/50 p-1.5 text-kalpe-amber" title="Anular recibo">
                              <Ban className="h-3.5 w-3.5" />
                            </button>
                          )}
                          <button type="button" onClick={() => setDeleteTarget({ col: 'payroll_records', id: p.id, label: p.workerName })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson" title="Eliminar"><Trash2 className="h-3.5 w-3.5" /></button>
                        </>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'recruitment' && (
        filteredCands.length === 0 ? (
          <EmptyState title="Sin candidatos en selección" subtitle="Registra postulantes con evaluación técnica, examen médico, tallas declaradas/probadas y solicitud de uniforme." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredCands.map((c) => (
              <div key={c.id} className="flex flex-col justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <div className="font-bold">{c.fullName}</div>
                      <div className="font-mono text-[10px] text-kalpe-inkMuted">{c.cedula} · {c.phone}</div>
                    </div>
                    <StatusBadge label={c.stage} tone={c.stage === 'CONTRATADO' ? 'emerald' : c.stage === 'DESCARTADO' || c.stage === 'NO_CALIFICO' ? 'crimson' : 'primary'} />
                  </div>
                  <div className="mt-2 text-[11px] text-kalpe-inkMuted">
                    Cargo: <strong>{c.targetRole}</strong> {c.targetWorkCenter ? `· Sede ${c.targetWorkCenter}` : ''} · Asp. {formatUsd(c.salaryExpectationUsd)}
                  </div>
                  <div className="text-[10px] text-kalpe-inkMuted">
                    Prueba: <strong>{c.technicalTestScore ?? '—'} pts</strong> {c.technicalTestNotes ? `(${c.technicalTestNotes})` : ''}
                  </div>
                  <div className="text-[10px] text-kalpe-inkMuted">
                    Médico: <strong>{c.medicalExamStatus || 'PENDIENTE'}</strong> {c.medicalExamNotes ? `· ${c.medicalExamNotes}` : ''}
                  </div>
                  <div className="mt-1 font-mono text-[10px] text-kalpe-inkMuted">
                    Tallas Decl: {c.declaredShirtSize || '-'}/{c.declaredPantsSize || '-'}/{c.declaredBootSize || '-'}
                    {(c.fittedShirtSize || c.fittedPantsSize || c.fittedBootSize) && (
                      <> · Probadas: <strong>{c.fittedShirtSize || '-'}/{c.fittedPantsSize || '-'}/{c.fittedBootSize || '-'}</strong></>
                    )}
                  </div>
                  {c.uniformRequestedToWarehouse && (
                    <div className="mt-1.5">
                      <StatusBadge label="Uniforme Solicitado a Almacén" tone="emerald" />
                    </div>
                  )}
                </div>
                <div className="mt-3 flex flex-wrap justify-end gap-1.5">
                  {!c.uniformRequestedToWarehouse && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void requestUniformForCandidate(c)}
                      className="flex items-center gap-1 rounded-lg border border-kalpe-primary/60 px-2 py-1.5 text-[11px] font-bold text-kalpe-primary hover:bg-kalpe-primary/10"
                      title="Solicitar Uniforme a Almacén"
                    >
                      <PackageCheck className="h-3 w-3" /> Solicitar Uniforme
                    </button>
                  )}
                  {c.stage !== 'CONTRATADO' && c.stage !== 'DESCARTADO' && c.stage !== 'NO_CALIFICO' && getRoleCapabilities(snapshot.workspace, user.uid, role).canManageCandidates && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void updateGenericWorkspaceRecord(db, wsId, 'recruitment_candidates', c.id, { stage: 'DESCARTADO' }).then(() => onNotify(`${c.fullName} movido al Archivo de Entrevistas.`)).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                      className="flex items-center gap-1 rounded-lg border border-kalpe-amber/60 px-2 py-1.5 text-[11px] font-bold text-kalpe-amber"
                      title="Archivar / Descartar"
                    >
                      <Archive className="h-3 w-3" /> Archivar
                    </button>
                  )}
                  {c.stage !== 'CONTRATADO' && company && getRoleCapabilities(snapshot.workspace, user.uid, role).canManageCandidates && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void hireCandidateToWorker(db, wsId, user, role, company, c).then(() => onNotify(`${c.fullName} contratado e incorporado al módulo Personal y EPP.`)).catch((err) => onNotify(formatFirestoreError(err), 'error'))}
                      className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 text-[11px] font-bold text-white"
                    >
                      <UserPlus className="h-3 w-3" /> Contratar
                    </button>
                  )}
                  {getRoleCapabilities(snapshot.workspace, user.uid, role).canManageCandidates && (
                    <>
                      <button type="button" onClick={() => openCandForm(c)} className="rounded-lg border border-kalpe-border p-1.5" title="Editar"><Edit3 className="h-3.5 w-3.5" /></button>
                      <button type="button" onClick={() => setDeleteTarget({ col: 'recruitment_candidates', id: c.id, label: c.fullName })} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson" title="Eliminar"><Trash2 className="h-3.5 w-3.5" /></button>
                    </>
                  )}
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* Payroll Modal */}
      <ModalDialog open={payModal} title={editPay ? 'Editar Recibo Nómina' : 'Nuevo Recibo de Nómina / Liquidación'} size="lg" onClose={() => setPayModal(false)}>
        <form onSubmit={savePayroll} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Trabajador *">
              <select required value={prWorkerId} onChange={(e) => setPrWorkerId(e.target.value)} className={inputCls}>
                {scopedWorkers.map((w) => <option key={w.id} value={w.id}>{w.fullName} ({w.cedula}) · {w.workCenter || 'Sin sede'}</option>)}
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

      {/* Void Payroll Modal */}
      <ModalDialog open={Boolean(voidTarget)} title={`Anular Recibo — ${voidTarget?.workerName || ''}`} size="sm" onClose={() => setVoidTarget(null)}>
        <form onSubmit={confirmVoidPayroll} className="space-y-3">
          <Field label="Motivo de anulación *">
            <input required minLength={3} value={voidReason} onChange={(e) => setVoidReason(e.target.value)} placeholder="Ej: Error en cálculo de cestaticket" className={inputCls} />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setVoidTarget(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-amber px-4 py-2 text-xs font-bold text-white">Confirmar Anulación</button>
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
            <Field label="Examen médico"><input value={caMed} onChange={(e) => setCaMed(e.target.value)} placeholder="APTO / PENDIENTE" className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Notas de prueba técnica"><input value={caTechNotes} onChange={(e) => setCaTechNotes(e.target.value)} placeholder="Dominio equipos, química, puntualidad" className={inputCls} /></Field>
            <Field label="Observaciones examen médico"><input value={caMedNotes} onChange={(e) => setCaMedNotes(e.target.value)} placeholder="Pre-empleo LOPCYMAT" className={inputCls} /></Field>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Camisa Declarada"><input value={caShirt} onChange={(e) => setCaShirt(e.target.value)} className={inputCls} /></Field>
            <Field label="Pantalón Declarado"><input value={caPants} onChange={(e) => setCaPants(e.target.value)} className={inputCls} /></Field>
            <Field label="Bota Declarada"><input value={caBoot} onChange={(e) => setCaBoot(e.target.value)} className={inputCls} /></Field>
            <Field label="Camisa Probada (Fitting)"><input value={caFitShirt} onChange={(e) => setCaFitShirt(e.target.value)} placeholder="Igual o ajustada" className={inputCls} /></Field>
            <Field label="Pantalón Probado (Fitting)"><input value={caFitPants} onChange={(e) => setCaFitPants(e.target.value)} placeholder="Igual o ajustada" className={inputCls} /></Field>
            <Field label="Bota Probada (Fitting)"><input value={caFitBoot} onChange={(e) => setCaFitBoot(e.target.value)} placeholder="Igual o ajustada" className={inputCls} /></Field>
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
          <Field label="Motivo de decisión / etapa"><input value={caDecisionReason} onChange={(e) => setCaDecisionReason(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas de entrevista"><textarea rows={2} value={caNotes} onChange={(e) => setCaNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCandModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar Candidato</button>
          </div>
        </form>
      </ModalDialog>

      {/* Batch Payroll by Site Modal */}
      <ModalDialog open={batchPayModal} title="Generar Nómina en Lote por Sede" subtitle="Crea recibos en BORRADOR para todo el personal activo de la sede seleccionada" size="md" onClose={() => setBatchPayModal(false)}>
        <form onSubmit={submitBatchPayroll} className="space-y-3 text-xs">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Sede / Centro de Trabajo *">
              <select value={bpSite} onChange={(e) => setBpSite(e.target.value)} className={inputCls}>
                <option value="TODAS">Todas las sedes ({activeWorkers.length} activos)</option>
                {activeWorkCenters.map((s) => (
                  <option key={s} value={s}>
                    {s} ({activeWorkers.filter((w) => (w.workCenter || company?.shortName || 'SIN SEDE').trim().toUpperCase() === s).length} activos)
                  </option>
                ))}
              </select>
            </Field>
            <Field label="Fecha de Corte / Pago">
              <input type="date" value={bpDate} onChange={(e) => setBpDate(e.target.value)} className={inputCls} />
            </Field>
          </div>
          <Field label="Etiqueta del Periodo *">
            <input required minLength={2} value={bpPeriod} onChange={(e) => setBpPeriod(e.target.value)} placeholder="Ej: 1ra Quincena Mayo 2026" className={inputCls} />
          </Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Salario Base USD"><input type="number" min="0" step="0.01" value={bpBase} onChange={(e) => setBpBase(e.target.value)} className={inputCls} /></Field>
            <Field label="Cestaticket USD"><input type="number" min="0" step="0.01" value={bpCesta} onChange={(e) => setBpCesta(e.target.value)} className={inputCls} /></Field>
            <Field label="Bonos USD"><input type="number" min="0" step="0.01" value={bpBonus} onChange={(e) => setBpBonus(e.target.value)} className={inputCls} /></Field>
            <Field label="Deducciones USD"><input type="number" min="0" step="0.01" value={bpDed} onChange={(e) => setBpDed(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setBatchPayModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 font-bold text-kalpe-primaryInk">
              {busy ? 'Generando...' : 'Generar Lote'}
            </button>
          </div>
        </form>
      </ModalDialog>

      <UniversalExportModal
        open={exportOpen}
        title="Exportación Integral de RRHH"
        subtitle={`Nómina, liquidaciones y candidatos de selección para ${company?.name || ''}`}
        company={company}
        fileBaseName={`rrhh_${company?.shortName || 'kalpe'}`}
        datasets={[
          {
            id: 'nomina',
            label: 'Nómina y Liquidaciones',
            headers: ['Periodo', 'Sede', 'Trabajador', 'Cédula', 'Cargo', 'Motivo', 'Base USD', 'Cestaticket USD', 'Bonos/Vac/Prest USD', 'Deducciones USD', 'Neto USD', 'Equiv. Bs', 'Estado'],
            rows: filteredPayroll.map((p) => [
              p.periodLabel,
              p.workCenter,
              p.workerName,
              p.workerCedula,
              p.role,
              p.settlementReason || 'REGULAR',
              p.baseSalaryUsd,
              p.cestaticketUsd || 0,
              Number((p.bonusesUsd + (p.nonSalaryBonusesUsd || 0) + (p.weekendHolidayBonusUsd || 0) + (p.vacationPayUsd || 0) + (p.prestacionesUsd || 0) + (p.liquidationUsd || 0)).toFixed(2)),
              p.deductionsUsd,
              p.netPayUsd,
              formatBs(p.netPayUsd, p.bcvRate || bcvRate),
              p.status,
            ]),
          },
          {
            id: 'seleccion',
            label: 'Selección y Candidatos',
            headers: ['Nombre', 'Cédula', 'Cargo', 'Sede', 'Etapa', 'Aspiración USD', 'Puntaje', 'Médico', 'Tallas Probadas', 'Teléfono'],
            rows: companyCands.map((c) => [
              c.fullName,
              c.cedula,
              c.targetRole,
              c.targetWorkCenter,
              c.stage,
              c.salaryExpectationUsd,
              c.technicalTestScore || 0,
              c.medicalExamStatus || '',
              `${c.fittedShirtSize || c.declaredShirtSize || '-'}/${c.fittedPantsSize || c.declaredPantsSize || '-'}/${c.fittedBootSize || c.declaredBootSize || '-'}`,
              c.phone,
            ]),
          },
        ]}
        onClose={() => setExportOpen(false)}
        onNotify={onNotify}
      />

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
            .catch((err) => onNotify(formatFirestoreError(err), 'error'))
            .finally(() => setBusy(false));
        }}
      />
    </div>
  );
};
