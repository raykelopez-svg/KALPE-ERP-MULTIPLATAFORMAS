import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { Calculator, Download, Plus, ShoppingCart, Trash2, Upload } from 'lucide-react';
import type { ErpRole, ErpSnapshot, ImportEntityType, QuoteDraftItemPayload } from '../../lib/types';
import {
  createGenericWorkspaceRecord,
  deleteGenericWorkspaceRecord,
  logAudit,
  saveQuoteDraft,
} from '../../lib/erpService';
import { exportRowsToCsv, formatQty, formatUsd, normalizeSearch } from '../../lib/formatters';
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

function monthlyMultiplier(freq?: string): number {
  switch ((freq || 'MENSUAL').toUpperCase()) {
    case 'BIMESTRAL':
      return 0.5;
    case 'TRIMESTRAL':
      return 1 / 3;
    case 'CUATRIMESTRAL':
      return 0.25;
    case 'SEMESTRAL':
      return 1 / 6;
    case 'ANUAL':
      return 1 / 12;
    default:
      return 1;
  }
}

export const MrpModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify, onOpenImport }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [tab, setTab] = useState<'projection' | 'dotations'>('projection');
  const [search, setSearch] = useState('');
  const [deficitOnly, setDeficitOnly] = useState(false);
  const [busy, setBusy] = useState(false);

  const [dotModal, setDotModal] = useState(false);
  const [clientId, setClientId] = useState('');
  const [sku, setSku] = useState('');
  const [qty, setQty] = useState('1');
  const [freq, setFreq] = useState('MENSUAL');
  const [nextDate, setNextDate] = useState('');

  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const companyDotations = useMemo(() => snapshot.clientDotations.filter((d) => d.companyId === cid), [snapshot.clientDotations, cid]);

  const mrpRows = useMemo(() => {
    const demandBySku = new Map<string, { demand: number; clients: Set<string>; desc: string }>();
    for (const d of companyDotations) {
      const k = d.productSku.toUpperCase();
      const mult = monthlyMultiplier(d.frequency);
      const prev = demandBySku.get(k) || { demand: 0, clients: new Set<string>(), desc: d.productDescription };
      prev.demand += d.monthlyQuantity * mult;
      prev.clients.add(d.clientName);
      demandBySku.set(k, prev);
    }

    const allSkus = new Set<string>([
      ...Array.from(demandBySku.keys()),
      ...companyProducts.map((p) => p.sku.toUpperCase()),
    ]);

    return Array.from(allSkus)
      .map((code) => {
        const prod = companyProducts.find((p) => p.sku.toUpperCase() === code);
        const dem = demandBySku.get(code);
        const monthlyDemand = Number((dem?.demand || 0).toFixed(2));
        const stock = prod?.currentStock || 0;
        const minStock = prod?.minStock || 0;
        const targetStock = Math.max(monthlyDemand, minStock);
        const deficit = Number(Math.max(0, targetStock - stock).toFixed(2));
        const estCost = Number((deficit * (prod?.averageCostUsd || 0)).toFixed(2));
        return {
          sku: code,
          productId: prod?.id || '',
          description: prod?.description || dem?.desc || code,
          uom: prod?.uom || 'UND',
          stock,
          minStock,
          monthlyDemand,
          deficit,
          unitCost: prod?.averageCostUsd || 0,
          estCost,
          clientCount: dem?.clients.size || 0,
          ivaPercent: prod?.ivaPercent ?? 16,
        };
      })
      .filter((r) => r.monthlyDemand > 0 || r.stock <= r.minStock);
  }, [companyDotations, companyProducts]);

  const filteredProjection = useMemo(() => {
    const q = normalizeSearch(search);
    return mrpRows.filter((r) => {
      if (deficitOnly && r.deficit <= 0) return false;
      if (!q) return true;
      return normalizeSearch(`${r.sku} ${r.description}`).includes(q);
    });
  }, [mrpRows, search, deficitOnly]);

  const filteredDotations = useMemo(() => {
    const q = normalizeSearch(search);
    return companyDotations.filter(
      (d) => !q || normalizeSearch(`${d.clientName} ${d.productSku} ${d.productDescription} ${d.frequency}`).includes(q)
    );
  }, [companyDotations, search]);

  const totalDeficitUsd = useMemo(() => mrpRows.reduce((s, r) => s + r.estCost, 0), [mrpRows]);
  const skuWithDeficit = useMemo(() => mrpRows.filter((r) => r.deficit > 0), [mrpRows]);

  const handleSaveDotation = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    const cli = companyClients.find((c) => c.id === clientId);
    const prod = companyProducts.find((p) => p.sku.toUpperCase() === sku.toUpperCase());
    if (!cli || !prod) {
      onNotify('Selecciona un cliente y un producto SKU válido.', 'error');
      return;
    }
    setBusy(true);
    try {
      await createGenericWorkspaceRecord(db, wsId, 'client_dotations', 'dot', {
        userId: user.uid,
        companyId: cid,
        clientId: cli.id,
        clientName: cli.name,
        productSku: prod.sku,
        productDescription: prod.description,
        monthlyQuantity: Math.max(0.1, parseFloat(qty) || 1),
        frequency: freq,
        ...(nextDate ? { nextDeliveryDate: nextDate } : {}),
      });
      await logAudit(db, wsId, user, cid, role, 'MRP', 'CREAR_DOTACION', prod.sku, `${cli.name}: ${qty} ${prod.uom} (${freq})`);
      onNotify('Dotación mensual registrada para proyección MRP.');
      setDotModal(false);
    } finally {
      setBusy(false);
    }
  };

  const handleGeneratePurchaseDraft = async () => {
    if (!wsId || !cid || skuWithDeficit.length === 0) return;
    setBusy(true);
    try {
      const items: QuoteDraftItemPayload[] = skuWithDeficit.map((r) => ({
        productId: r.productId || r.sku,
        sku: r.sku,
        description: r.description,
        uom: r.uom,
        quantity: r.deficit,
        selectedSupplierId: '',
        selectedSupplierName: 'Por cotizar en Compras',
        unitBasePriceUsd: r.unitCost,
        ivaPercent: r.ivaPercent,
      }));
      const subtotal = Number(items.reduce((s, i) => s + i.quantity * i.unitBasePriceUsd, 0).toFixed(2));
      const iva = Number(items.reduce((s, i) => s + i.quantity * i.unitBasePriceUsd * (i.ivaPercent / 100), 0).toFixed(2));
      await saveQuoteDraft(db, wsId, user, role, {
        companyId: cid,
        title: `Reposición MRP ${company?.shortName || ''} (${skuWithDeficit.length} SKUs)`,
        status: 'EN_PROCESO',
        batchMode: 'MENSUAL',
        observation: 'Generado automáticamente desde Proyección MRP',
        items,
        subtotalUsd: subtotal,
        ivaUsd: iva,
        totalUsd: Number((subtotal + iva).toFixed(2)),
      });
      onNotify(`Borrador de cotización generado con ${items.length} SKUs en déficit. Ábrelo en Compras y Cotizador.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error generando borrador', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Proyección MRP y Dotaciones"
        subtitle={`Cálculo de demanda mensual por dotación de clientes vs stock en ${company?.name || ''}`}
        actions={
          <>
            {onOpenImport && (
              <button
                type="button"
                onClick={() => onOpenImport('CLIENT_DOTATIONS')}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
              >
                <Upload className="h-3.5 w-3.5" /> Importar Dotaciones
              </button>
            )}
            <button
              type="button"
              onClick={() =>
                exportRowsToCsv(
                  `mrp_${company?.shortName || 'kalpe'}.csv`,
                  ['SKU', 'Descripción', 'Clientes', 'Demanda/Mes', 'Stock', 'Mínimo', 'Déficit', 'Inversión Est. USD'],
                  filteredProjection.map((r) => [
                    r.sku,
                    r.description,
                    r.clientCount,
                    r.monthlyDemand,
                    r.stock,
                    r.minStock,
                    r.deficit,
                    r.estCost.toFixed(2),
                  ])
                )
              }
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button
              type="button"
              disabled={busy || skuWithDeficit.length === 0}
              onClick={() => void handleGeneratePurchaseDraft()}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-emerald px-3.5 py-2 text-xs font-bold text-white disabled:opacity-50"
            >
              <ShoppingCart className="h-3.5 w-3.5" /> Generar Borrador Compras ({skuWithDeficit.length})
            </button>
            <button
              type="button"
              data-tour-id="add_dotation_fab"
              onClick={() => {
                setClientId(companyClients[0]?.id || '');
                setSku(companyProducts[0]?.sku || '');
                setDotModal(true);
              }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> Nueva Dotación
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="SKUs en Déficit" value={String(skuWithDeficit.length)} tone={skuWithDeficit.length > 0 ? 'crimson' : 'emerald'} />
        <StatTile label="Reposición Estimada" value={formatUsd(totalDeficitUsd)} tone="amber" />
        <StatTile label="Dotaciones Config." value={String(companyDotations.length)} tone="primary" />
        <StatTile label="Clientes Activos" value={String(companyClients.filter((c) => c.active !== false).length)} />
      </div>

      <div data-tour-id="mrp_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
          }}
          tabs={[
            { id: 'projection', label: 'Proyección MRP (Déficit vs Stock)', count: mrpRows.length },
            { id: 'dotations', label: 'Dotaciones por Cliente', count: companyDotations.length },
          ]}
        />
      </div>

      <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar SKU, producto o cliente...">
        {tab === 'projection' && (
          <label className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-xs font-semibold">
            <input type="checkbox" checked={deficitOnly} onChange={(e) => setDeficitOnly(e.target.checked)} /> Solo con déficit
          </label>
        )}
      </SearchFilterBar>

      {tab === 'projection' && (
        filteredProjection.length === 0 ? (
          <EmptyState
            title="Sin déficit ni demanda configurada"
            subtitle="Asigna dotaciones mensuales a tus clientes o ajusta stock mínimo en Catálogo."
          />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">SKU / Insumo</th>
                  <th className="px-4 py-3 text-right">Sedes</th>
                  <th className="px-4 py-3 text-right">Demanda / Mes</th>
                  <th className="px-4 py-3 text-right">Stock Actual</th>
                  <th className="px-4 py-3 text-right">Mínimo</th>
                  <th className="px-4 py-3 text-right">Déficit a Comprar</th>
                  <th className="px-4 py-3 text-right">Inversión Est.</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredProjection.map((r) => (
                  <tr key={r.sku} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-3">
                      <div className="font-mono font-bold text-kalpe-primary">{r.sku}</div>
                      <div className="font-semibold">{r.description}</div>
                    </td>
                    <td className="px-4 py-3 text-right font-mono">{r.clientCount}</td>
                    <td className="px-4 py-3 text-right font-mono font-bold">{formatQty(r.monthlyDemand)} {r.uom}</td>
                    <td className="px-4 py-3 text-right font-mono">{formatQty(r.stock)}</td>
                    <td className="px-4 py-3 text-right font-mono text-kalpe-inkMuted">{formatQty(r.minStock)}</td>
                    <td className="px-4 py-3 text-right">
                      <StatusBadge
                        label={r.deficit > 0 ? `-${formatQty(r.deficit)} ${r.uom}` : 'CUBIERTO'}
                        tone={r.deficit > 0 ? 'crimson' : 'emerald'}
                      />
                    </td>
                    <td className="px-4 py-3 text-right font-mono font-bold">{formatUsd(r.estCost)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {tab === 'dotations' && (
        filteredDotations.length === 0 ? (
          <EmptyState title="Sin dotaciones registradas" subtitle="Configura cuánto consume cada cliente por mes o importa un Excel de dotaciones." />
        ) : (
          <div className="space-y-2">
            {filteredDotations.map((d) => (
              <div key={d.id} className="flex items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div>
                  <div className="flex items-center gap-2">
                    <Calculator className="h-3.5 w-3.5 text-kalpe-primary" />
                    <span className="font-bold">{d.clientName}</span>
                    <StatusBadge label={d.frequency || 'MENSUAL'} tone="primary" />
                  </div>
                  <div className="mt-1 text-[11px] text-kalpe-inkMuted">
                    <span className="font-mono font-bold">{d.productSku}</span> · {d.productDescription} · Cant.:{' '}
                    <strong className="text-kalpe-ink">{formatQty(d.monthlyQuantity)}</strong>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => void deleteGenericWorkspaceRecord(db, wsId, 'client_dotations', d.id).then(() => onNotify('Dotación eliminada.'))}
                  className="rounded-lg border border-kalpe-crimson/40 p-2 text-kalpe-crimson"
                  title="Eliminar dotación"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            ))}
          </div>
        )
      )}

      <ModalDialog open={dotModal} title="Asignar Dotación de Cliente (MRP)" size="md" onClose={() => setDotModal(false)}>
        <form onSubmit={handleSaveDotation} className="space-y-3">
          <Field label="Cliente / Sede *">
            <select required value={clientId} onChange={(e) => setClientId(e.target.value)} className={inputCls}>
              {companyClients.map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </select>
          </Field>
          <Field label="Producto (SKU) *">
            <select required value={sku} onChange={(e) => setSku(e.target.value)} className={inputCls}>
              {companyProducts.map((p) => (
                <option key={p.id} value={p.sku}>{p.sku} — {p.description} ({p.uom})</option>
              ))}
            </select>
          </Field>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Cantidad por periodo *"><input required type="number" step="0.1" min="0.1" value={qty} onChange={(e) => setQty(e.target.value)} className={inputCls} /></Field>
            <Field label="Frecuencia">
              <select value={freq} onChange={(e) => setFreq(e.target.value)} className={inputCls}>
                <option value="MENSUAL">Mensual (x1)</option>
                <option value="BIMESTRAL">Bimestral (/2)</option>
                <option value="TRIMESTRAL">Trimestral (/3)</option>
                <option value="CUATRIMESTRAL">Cuatrimestral (/4)</option>
                <option value="SEMESTRAL">Semestral (/6)</option>
                <option value="ANUAL">Anual (/12)</option>
              </select>
            </Field>
            <Field label="Próxima entrega"><input type="date" value={nextDate} onChange={(e) => setNextDate(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setDotModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar Dotación</button>
          </div>
        </form>
      </ModalDialog>
    </div>
  );
};
