import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  BarChart3,
  Download,
  FileSpreadsheet,
  HardHat,
  Plus,
  Printer,
  ShieldCheck,
  Users,
} from 'lucide-react';
import type {
  ErpRole,
  ErpSnapshot,
  ImportEntityType,
  Worker,
} from '../../lib/types';
import { recordEppDeliveryOrReturn } from '../../lib/erpService';
import {
  exportRowsToCsv,
  formatQty,
  getCompanyScopedWorkers,
  normalizeSearch,
  printEppActaDocument,
} from '../../lib/formatters';
import {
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

export const EppModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'workers' | 'actas' | 'stats'>('actas');
  const [search, setSearch] = useState('');
  const [workerFilter, setWorkerFilter] = useState<'ACTIVO' | 'PRESTAMO' | 'RETIRADO' | 'TODOS'>('ACTIVO');
  const [typeFilter, setTypeFilter] = useState<'TODOS' | 'ENTREGA' | 'RETORNO'>('TODOS');
  const [yearFilter, setYearFilter] = useState('');
  const [monthFilter, setMonthFilter] = useState('');
  const [busy, setBusy] = useState(false);

  // Modal state
  const [eppModal, setEppModal] = useState(false);
  const [epType, setEpType] = useState<'ENTREGA' | 'RETORNO'>('ENTREGA');
  const [epWorkerId, setEpWorkerId] = useState('');
  const [epProductId, setEpProductId] = useState('');
  const [epCode, setEpCode] = useState('EPP');
  const [epDesc, setEpDesc] = useState('');
  const [epSize, setEpSize] = useState('');
  const [epQty, setEpQty] = useState('1');
  const [epReason, setEpReason] = useState('DOTACIÓN REGLAMENTARIA LOPCYMAT');
  const [epNotes, setEpNotes] = useState('');

  const scopedWorkers = useMemo(
    () => getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid),
    [snapshot.workers, snapshot.workerLoans, cid]
  );
  const companyEpp = useMemo(
    () => snapshot.eppRecords.filter((e) => e.companyId === cid),
    [snapshot.eppRecords, cid]
  );
  const eppProducts = useMemo(
    () =>
      snapshot.products.filter(
        (p) =>
          p.companyId === cid &&
          normalizeSearch(`${p.category} ${p.description} ${p.sku}`).match(/epp|unif|bota|guante|camis|pant|casco|lente|segur|cofia|tapa/)
      ),
    [snapshot.products, cid]
  );
  const allCompanyProducts = useMemo(
    () => snapshot.products.filter((p) => p.companyId === cid),
    [snapshot.products, cid]
  );

  const filteredWorkers = useMemo(() => {
    const q = normalizeSearch(search);
    return scopedWorkers.filter((w) => {
      if (workerFilter === 'ACTIVO' && w.status !== 'ACTIVO') return false;
      if (workerFilter === 'RETIRADO' && w.status !== 'RETIRADO') return false;
      if (workerFilter === 'PRESTAMO' && !w.isLoanedIn) return false;
      if (!q) return true;
      return normalizeSearch(`${w.fullName} ${w.cedula} ${w.role} ${w.workCenter}`).includes(q);
    });
  }, [scopedWorkers, search, workerFilter]);

  const filteredEpp = useMemo(() => {
    const q = normalizeSearch(search);
    return companyEpp.filter((e) => {
      if (typeFilter !== 'TODOS' && e.recordType !== typeFilter) return false;
      const d = e.recordDate || '';
      if (yearFilter && !d.startsWith(yearFilter)) return false;
      if (monthFilter && d.slice(5, 7) !== monthFilter) return false;
      if (!q) return true;
      return normalizeSearch(`${e.controlNumber} ${e.workerName} ${e.workerCedula} ${e.itemCode} ${e.itemDescription} ${e.size} ${e.reason}`).includes(q);
    });
  }, [companyEpp, search, typeFilter, yearFilter, monthFilter]);

  const itemStats = useMemo(() => {
    const map = new Map<string, { item: string; delivered: number; returned: number; sizes: Set<string> }>();
    for (const r of filteredEpp) {
      const key = r.itemDescription.toUpperCase();
      const prev = map.get(key) || { item: r.itemDescription, delivered: 0, returned: 0, sizes: new Set<string>() };
      if (r.recordType === 'ENTREGA') prev.delivered += r.quantity;
      else prev.returned += r.quantity;
      if (r.size) prev.sizes.add(r.size);
      map.set(key, prev);
    }
    return Array.from(map.values()).sort((a, b) => b.delivered - a.delivered);
  }, [filteredEpp]);

  const years = useMemo(
    () => Array.from(new Set(companyEpp.map((e) => (e.recordDate || '').slice(0, 4)).filter((y) => y.length === 4))).sort().reverse(),
    [companyEpp]
  );

  const openEppForm = (type: 'ENTREGA' | 'RETORNO', prefillWorker?: Worker) => {
    const activeList = scopedWorkers.filter((w) => w.status === 'ACTIVO');
    const chosen = prefillWorker || activeList[0];
    setEpType(type);
    setEpWorkerId(chosen?.id || '');
    setEpProductId('');
    setEpCode('EPP');
    setEpDesc('');
    setEpSize(chosen?.bootSize || chosen?.shirtSize || 'UNICA');
    setEpQty('1');
    setEpReason(type === 'ENTREGA' ? 'DOTACIÓN REGLAMENTARIA LOPCYMAT' : 'RETORNO POR RECAMBIO / EGRESO');
    setEpNotes('');
    setEppModal(true);
  };

  const handleSelectProduct = (prodId: string) => {
    setEpProductId(prodId);
    const prod = allCompanyProducts.find((p) => p.id === prodId);
    if (prod) {
      setEpCode(prod.sku);
      setEpDesc(prod.description);
      const w = scopedWorkers.find((x) => x.id === epWorkerId);
      if (w) {
        const desc = prod.description.toLowerCase();
        if (desc.includes('bota') || desc.includes('zapato') || desc.includes('calzado')) setEpSize(w.bootSize || 'UNICA');
        else if (desc.includes('pantalon') || desc.includes('pantalón')) setEpSize(w.pantsSize || 'UNICA');
        else if (desc.includes('camisa') || desc.includes('chemise') || desc.includes('kimono') || desc.includes('braga')) setEpSize(w.shirtSize || 'UNICA');
      }
    }
  };

  const saveEpp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!company || !wsId) return;
    const worker = scopedWorkers.find((w) => w.id === epWorkerId);
    if (!worker) {
      onNotify('Selecciona un trabajador válido.', 'error');
      return;
    }
    const product = allCompanyProducts.find((p) => p.id === epProductId) || null;
    setBusy(true);
    try {
      const code = await recordEppDeliveryOrReturn(db, wsId, user, role, company, {
        recordType: epType,
        worker,
        product,
        itemCode: epCode || 'EPP',
        itemDescription: epDesc,
        size: epSize || 'UNICA',
        quantity: Math.max(1, parseFloat(epQty) || 1),
        reason: epReason,
        notes: epNotes,
      });
      onNotify(`Acta ${code} (${epType}) registrada${product ? ' e inventario Kardex actualizado' : ''}.`);
      setEppModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error registrando EPP', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="EPP, Uniformes y Dotación Personal (LOPCYMAT)"
        subtitle={`Control independiente de tallas, entregas, retornos y actas firmadas para ${company?.name || ''}`}
        actions={
          <>
            {onOpenImport && (
              <button
                type="button"
                onClick={() => onOpenImport('WORKERS')}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
              >
                <FileSpreadsheet className="h-3.5 w-3.5" /> Importar Tallas
              </button>
            )}
            <button
              type="button"
              onClick={() =>
                exportRowsToCsv(
                  `epp_${company?.shortName}.csv`,
                  ['Control', 'Fecha', 'Tipo', 'Cédula', 'Trabajador', 'Sede', 'Código', 'Ítem', 'Talla', 'Cantidad', 'Motivo'],
                  filteredEpp.map((e) => [e.controlNumber, e.recordDate || '', e.recordType, e.workerCedula, e.workerName, e.workCenter, e.itemCode, e.itemDescription, e.size, e.quantity, e.reason])
                )
              }
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button
              type="button"
              onClick={() => openEppForm('RETORNO')}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-amber/50 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-amber"
            >
              + Retorno EPP
            </button>
            <button
              type="button"
              onClick={() => openEppForm('ENTREGA')}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> Entregar EPP / Uniforme
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Personal Activo" value={String(scopedWorkers.filter((w) => w.status === 'ACTIVO').length)} tone="emerald" />
        <StatTile label="Entregas EPP" value={String(companyEpp.filter((e) => e.recordType === 'ENTREGA').length)} tone="primary" />
        <StatTile label="Retornos EPP" value={String(companyEpp.filter((e) => e.recordType === 'RETORNO').length)} />
        <StatTile label="SKUs EPP en Almacén" value={String(eppProducts.length)} helper="Vinculado a Kardex" />
      </div>

      <TabPills
        active={tab}
        onChange={(id) => {
          setTab(id as typeof tab);
          setSearch('');
        }}
        tabs={[
          { id: 'actas', label: 'Actas EPP / Uniformes', count: companyEpp.length, icon: <ShieldCheck className="h-3.5 w-3.5" /> },
          { id: 'workers', label: 'Personal y Tallas', count: scopedWorkers.filter((w) => w.status === 'ACTIVO').length, icon: <Users className="h-3.5 w-3.5" /> },
          { id: 'stats', label: 'Estadísticas e Inventario EPP', count: eppProducts.length, icon: <BarChart3 className="h-3.5 w-3.5" /> },
        ]}
      />

      <SearchFilterBar
        search={search}
        onSearchChange={setSearch}
        placeholder="Buscar trabajador, cédula, ítem EPP, talla, control..."
        resultCount={tab === 'workers' ? filteredWorkers.length : tab === 'actas' ? filteredEpp.length : itemStats.length}
      >
        {tab === 'workers' && (
          <select value={workerFilter} onChange={(e) => setWorkerFilter(e.target.value as typeof workerFilter)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs font-semibold">
            <option value="ACTIVO">Activos</option>
            <option value="PRESTAMO">En Préstamo</option>
            <option value="RETIRADO">Retirados</option>
            <option value="TODOS">Todos</option>
          </select>
        )}
        {tab === 'actas' && (
          <>
            <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value as typeof typeFilter)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="TODOS">Tipo: Todos</option>
              <option value="ENTREGA">Entregas</option>
              <option value="RETORNO">Retornos</option>
            </select>
            <select value={yearFilter} onChange={(e) => setYearFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="">Año: Todos</option>
              {years.map((y) => <option key={y} value={y}>{y}</option>)}
            </select>
            <select value={monthFilter} onChange={(e) => setMonthFilter(e.target.value)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
              <option value="">Mes: Todos</option>
              {['01', '02', '03', '04', '05', '06', '07', '08', '09', '10', '11', '12'].map((m) => <option key={m} value={m}>{m}</option>)}
            </select>
          </>
        )}
      </SearchFilterBar>

      {tab === 'actas' && (
        filteredEpp.length === 0 ? (
          <EmptyState title="Sin actas EPP registradas" subtitle="Registra entregas o retornos de botas, uniformes y equipos de protección con Acta PDF LOPCYMAT." />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">Control / Fecha</th>
                  <th className="px-4 py-3">Tipo</th>
                  <th className="px-4 py-3">Trabajador</th>
                  <th className="px-4 py-3">Artículo EPP</th>
                  <th className="px-4 py-3">Talla</th>
                  <th className="px-4 py-3 text-right">Cant.</th>
                  <th className="px-4 py-3 text-right">Acta PDF</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredEpp.map((e) => (
                  <tr key={e.id} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-2.5">
                      <div className="font-mono font-bold text-kalpe-primary">{e.controlNumber}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">{e.recordDate || '—'}</div>
                    </td>
                    <td className="px-4 py-2.5"><StatusBadge label={e.recordType} tone={e.recordType === 'ENTREGA' ? 'primary' : 'amber'} /></td>
                    <td className="px-4 py-2.5">
                      <div className="font-semibold">{e.workerName}</div>
                      <div className="font-mono text-[10px] text-kalpe-inkMuted">{e.workerCedula} · {e.workCenter}</div>
                    </td>
                    <td className="px-4 py-2.5">
                      <div className="font-semibold">{e.itemDescription}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">{e.itemCode} · {e.reason}</div>
                    </td>
                    <td className="px-4 py-2.5 font-mono">{e.size || 'UNICA'}</td>
                    <td className="px-4 py-2.5 text-right font-mono font-bold">{formatQty(e.quantity)}</td>
                    <td className="px-4 py-2.5 text-right">
                      <button
                        type="button"
                        onClick={() => printEppActaDocument([e], company, snapshot.noteTemplates)}
                        className="inline-flex items-center gap-1 rounded-lg border border-kalpe-border px-2.5 py-1 text-[11px] font-bold hover:border-kalpe-primary"
                      >
                        <Printer className="h-3.5 w-3.5" /> Acta PDF
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {tab === 'workers' && (
        filteredWorkers.length === 0 ? (
          <EmptyState title="Sin trabajadores en este filtro" subtitle="Importa o crea trabajadores en RRHH para asignarles tallas y dotaciones EPP." />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">Trabajador</th>
                  <th className="px-4 py-3">Sede / Cargo</th>
                  <th className="px-4 py-3">Camisa</th>
                  <th className="px-4 py-3">Pantalón</th>
                  <th className="px-4 py-3">Bota</th>
                  <th className="px-4 py-3 text-right">Dotación Rápida</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredWorkers.map((w) => (
                  <tr key={w.id} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-2.5">
                      <div className="font-bold">{w.fullName}</div>
                      <div className="font-mono text-[10px] text-kalpe-inkMuted">{w.cedula}</div>
                    </td>
                    <td className="px-4 py-2.5">
                      <div>{w.workCenter || '—'}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">{w.role}</div>
                    </td>
                    <td className="px-4 py-2.5 font-mono">{w.shirtSize || '—'}</td>
                    <td className="px-4 py-2.5 font-mono">{w.pantsSize || '—'}</td>
                    <td className="px-4 py-2.5 font-mono">{w.bootSize || '—'}</td>
                    <td className="px-4 py-2.5 text-right">
                      <div className="flex justify-end gap-1.5">
                        <button
                          type="button"
                          onClick={() => openEppForm('ENTREGA', w)}
                          className="inline-flex items-center gap-1 rounded-lg bg-kalpe-primary px-2.5 py-1 text-[11px] font-bold text-kalpe-primaryInk"
                        >
                          <HardHat className="h-3 w-3" /> Entregar
                        </button>
                        <button
                          type="button"
                          onClick={() => openEppForm('RETORNO', w)}
                          className="rounded-lg border border-kalpe-border px-2.5 py-1 text-[11px] font-bold"
                        >
                          Retorno
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {tab === 'stats' && (
        <div className="grid gap-4 lg:grid-cols-2">
          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
            <h4 className="mb-3 text-sm font-extrabold">Resumen por Artículo EPP / Uniforme</h4>
            {itemStats.length === 0 ? (
              <p className="text-kalpe-inkMuted">No hay movimientos en el periodo seleccionado.</p>
            ) : (
              <div className="space-y-2">
                {itemStats.map((st) => (
                  <div key={st.item} className="flex items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 px-3 py-2">
                    <div>
                      <div className="font-bold">{st.item}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">Tallas: {Array.from(st.sizes).join(', ') || 'UNICA'}</div>
                    </div>
                    <div className="text-right font-mono">
                      <div className="font-bold text-kalpe-emerald">Entregado: {formatQty(st.delivered)}</div>
                      {st.returned > 0 && <div className="text-[10px] text-kalpe-amber">Retornado: {formatQty(st.returned)}</div>}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
            <h4 className="mb-3 text-sm font-extrabold">Stock Disponible EPP en Almacén</h4>
            {eppProducts.length === 0 ? (
              <p className="text-kalpe-inkMuted">No se detectaron productos de EPP o Uniformes en el inventario de esta empresa.</p>
            ) : (
              <div className="space-y-2">
                {eppProducts.map((p) => (
                  <div key={p.id} className="flex items-center justify-between rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 px-3 py-2">
                    <div>
                      <div className="font-mono text-[10px] font-bold text-kalpe-primary">{p.sku}</div>
                      <div className="font-semibold">{p.description}</div>
                    </div>
                    <StatusBadge label={`${formatQty(p.currentStock)} ${p.uom}`} tone={p.currentStock <= p.minStock ? 'crimson' : 'emerald'} />
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {/* Modal Entrega/Retorno */}
      <ModalDialog open={eppModal} title={epType === 'ENTREGA' ? 'Nueva Acta de Entrega EPP' : 'Registrar Retorno EPP'} size="md" onClose={() => setEppModal(false)}>
        <form onSubmit={saveEpp} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Tipo de Acta">
              <select value={epType} onChange={(e) => setEpType(e.target.value as 'ENTREGA' | 'RETORNO')} className={inputCls}>
                <option value="ENTREGA">Entrega de EPP / Uniforme</option>
                <option value="RETORNO">Retorno a Almacén</option>
              </select>
            </Field>
            <Field label="Trabajador *">
              <select required value={epWorkerId} onChange={(e) => setEpWorkerId(e.target.value)} className={inputCls}>
                {scopedWorkers.map((w) => (
                  <option key={w.id} value={w.id}>{w.fullName} ({w.cedula})</option>
                ))}
              </select>
            </Field>
          </div>
          <Field label="Descontar / Ingresar desde Inventario Almacén (opcional)">
            <select value={epProductId} onChange={(e) => handleSelectProduct(e.target.value)} className={inputCls}>
              <option value="">-- Solo acta administrativa (sin mover Kardex) --</option>
              {(eppProducts.length > 0 ? eppProducts : allCompanyProducts).map((p) => (
                <option key={p.id} value={p.id}>{p.sku} — {p.description} (Stock: {formatQty(p.currentStock)})</option>
              ))}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Código Ítem *"><input required minLength={1} value={epCode} onChange={(e) => setEpCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Talla *"><input required minLength={1} value={epSize} onChange={(e) => setEpSize(e.target.value)} className={inputCls} /></Field>
            <Field label="Cantidad *"><input required type="number" min="1" step="1" value={epQty} onChange={(e) => setEpQty(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Descripción Artículo EPP / Uniforme *"><input required minLength={2} value={epDesc} onChange={(e) => setEpDesc(e.target.value)} placeholder="Ej: Botas de seguridad puntera de acero" className={inputCls} /></Field>
          <Field label="Motivo (LOPCYMAT) *"><input required minLength={2} value={epReason} onChange={(e) => setEpReason(e.target.value)} className={inputCls} /></Field>
          <Field label="Observaciones"><input value={epNotes} onChange={(e) => setEpNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setEppModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Registrar y Emitir Acta</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
