import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { ArrowLeftRight, ChevronDown, Download, Printer } from 'lucide-react';
import type { ErpRole, ErpSnapshot, Product } from '../../lib/types';
import { adjustProductStock } from '../../lib/erpService';
import { exportRowsToCsv, formatQty, formatTimestamp, formatUsd, normalizeSearch } from '../../lib/formatters';
import {
  EmptyState,
  Field,
  ModalDialog,
  SearchFilterBar,
  SectionHeader,
  StatTile,
  StatusBadge,
  inputCls,
} from '../UiPrimitives';
import { UniversalExportModal } from '../tools/UniversalExportModal';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const KardexModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';

  const [search, setSearch] = useState('');
  const [typeFilter, setTypeFilter] = useState('TODOS');
  const [skuFilter, setSkuFilter] = useState('TODOS');
  const [visibleLimit, setVisibleLimit] = useState(120);
  const [exportOpen, setExportOpen] = useState(false);

  const [adjustOpen, setAdjustOpen] = useState(false);
  const [selectedProductId, setSelectedProductId] = useState('');
  const [delta, setDelta] = useState('1');
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);

  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const companyKardex = useMemo(() => snapshot.kardex.filter((k) => k.companyId === cid), [snapshot.kardex, cid]);

  const filtered = useMemo(() => {
    const q = normalizeSearch(search);
    return companyKardex.filter((k) => {
      if (typeFilter !== 'TODOS' && k.movementType !== typeFilter) return false;
      if (skuFilter !== 'TODOS' && k.productSku.toUpperCase() !== skuFilter) return false;
      if (!q) return true;
      return normalizeSearch(`${k.productSku} ${k.productName} ${k.documentRef} ${k.notes} ${k.actorName}`).includes(q);
    });
  }, [companyKardex, search, typeFilter, skuFilter]);

  const stats = useMemo(() => {
    const entries = companyKardex.filter(
      (k) => k.movementType === 'ENTRADA_COMPRA' || k.movementType === 'AJUSTE_POSITIVO' || k.movementType === 'RETORNO'
    ).length;
    const exits = companyKardex.filter(
      (k) => k.movementType === 'SALIDA_ENTREGA' || k.movementType === 'AJUSTE_NEGATIVO'
    ).length;
    const stockVal = companyProducts.reduce((s, p) => s + p.currentStock * p.averageCostUsd, 0);
    return { entries, exits, stockVal };
  }, [companyKardex, companyProducts]);

  const exportHeaders = ['Fecha', 'SKU', 'Producto', 'Movimiento', 'Documento', 'Cantidad', 'Costo Unit.', 'Stock Final', 'Responsable', 'Notas'];
  const exportRows = useMemo(
    () =>
      filtered.map((k) => [
        formatTimestamp(k.createdAt),
        k.productSku,
        k.productName,
        k.movementType,
        k.documentRef,
        k.quantity,
        k.unitCostUsd.toFixed(2),
        k.resultingStock,
        k.actorName,
        k.notes,
      ]),
    [filtered]
  );

  const handleAdjust = async (e: React.FormEvent) => {
    e.preventDefault();
    const prod: Product | undefined = companyProducts.find((p) => p.id === selectedProductId);
    const num = parseFloat(delta);
    if (!prod || !Number.isFinite(num) || num === 0) return;
    setBusy(true);
    try {
      await adjustProductStock(db, wsId, user, role, prod, num, reason);
      onNotify(`Ajuste registrado en Kardex para ${prod.sku}.`);
      setAdjustOpen(false);
      setReason('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error registrando ajuste', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Kardex Almacén y Trazabilidad"
        subtitle={`Historial auditable de entradas, salidas, retornos y ajustes en ${company?.name || ''}`}
        actions={
          <>
            <button
              type="button"
              onClick={() => setExportOpen(true)}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/50 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary"
            >
              <Printer className="h-3.5 w-3.5" /> PDF / Excel
            </button>
            <button
              type="button"
              onClick={() =>
                exportRowsToCsv(`kardex_${company?.shortName || 'kalpe'}.csv`, exportHeaders, exportRows.map((r) => r.map(String)))
              }
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
            <button
              type="button"
              onClick={() => {
                setSelectedProductId(companyProducts[0]?.id || '');
                setDelta('1');
                setAdjustOpen(true);
              }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <ArrowLeftRight className="h-3.5 w-3.5" /> Ajuste Manual Stock
            </button>
          </>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Movimientos Totales" value={String(companyKardex.length)} tone="primary" />
        <StatTile label="Entradas / Retornos" value={String(stats.entries)} tone="emerald" />
        <StatTile label="Salidas / Ajustes (-)" value={String(stats.exits)} tone="amber" />
        <StatTile label="Valor Inventario" value={formatUsd(stats.stockVal)} />
      </div>

      <div data-tour-id="kardex_filters_bar">
        <SearchFilterBar search={search} onSearchChange={setSearch} placeholder="Buscar SKU, documento, producto o usuario..." resultCount={filtered.length}>
          <select
            value={skuFilter}
            onChange={(e) => { setSkuFilter(e.target.value); setVisibleLimit(120); }}
            className="max-w-[220px] rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs"
          >
            <option value="TODOS">Todos los productos (SKU)</option>
            {companyProducts.map((p) => (
              <option key={p.id} value={p.sku.toUpperCase()}>
                {p.sku} — {p.description.slice(0, 34)}
              </option>
            ))}
          </select>
          <select
            value={typeFilter}
            onChange={(e) => { setTypeFilter(e.target.value); setVisibleLimit(120); }}
            className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs"
          >
            <option value="TODOS">Todos los movimientos</option>
            <option value="ENTRADA_COMPRA">Entrada Compra</option>
            <option value="SALIDA_ENTREGA">Salida Nota Entrega</option>
            <option value="RETORNO">Retorno a Almacén</option>
            <option value="AJUSTE_POSITIVO">Ajuste Positivo (+)</option>
            <option value="AJUSTE_NEGATIVO">Ajuste Negativo (-)</option>
            <option value="REVERSO_ANULACION">Reverso Anulación</option>
          </select>
        </SearchFilterBar>
      </div>

      {filtered.length === 0 ? (
        <EmptyState title="Sin movimientos Kardex" subtitle="Los despachos, compras recibidas y ajustes manuales aparecerán aquí en tiempo real." />
      ) : (
        <div className="space-y-3">
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">Fecha</th>
                  <th className="px-4 py-3">SKU / Producto</th>
                  <th className="px-4 py-3">Movimiento</th>
                  <th className="px-4 py-3">Ref. Doc</th>
                  <th className="px-4 py-3 text-right">Cant.</th>
                  <th className="px-4 py-3 text-right">Stock Final</th>
                  <th className="px-4 py-3">Responsable / Motivo</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filtered.slice(0, visibleLimit).map((k) => {
                  const isNeg = k.movementType === 'SALIDA_ENTREGA' || k.movementType === 'AJUSTE_NEGATIVO';
                  return (
                    <tr key={k.id} className="hover:bg-kalpe-surfaceAlt/40">
                      <td className="px-4 py-2.5 text-[11px] text-kalpe-inkMuted">{formatTimestamp(k.createdAt)}</td>
                      <td className="px-4 py-2.5">
                        <span className="font-mono font-bold text-kalpe-primary">{k.productSku}</span>{' '}
                        <span className="font-semibold">{k.productName}</span>
                      </td>
                      <td className="px-4 py-2.5">
                        <StatusBadge label={k.movementType} tone={isNeg ? 'crimson' : 'emerald'} />
                      </td>
                      <td className="px-4 py-2.5 font-mono">{k.documentRef}</td>
                      <td className="px-4 py-2.5 text-right font-mono font-bold">
                        {isNeg ? '-' : '+'}
                        {formatQty(k.quantity)}
                      </td>
                      <td className="px-4 py-2.5 text-right font-mono font-bold">{formatQty(k.resultingStock)}</td>
                      <td className="px-4 py-2.5 text-[11px] text-kalpe-inkMuted">
                        <strong>{k.actorName}</strong> · {k.notes}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          {filtered.length > visibleLimit && (
            <div className="flex justify-center">
              <button
                type="button"
                onClick={() => setVisibleLimit((prev) => prev + 150)}
                className="inline-flex items-center gap-2 rounded-xl border border-kalpe-border bg-kalpe-surface px-4 py-2 text-xs font-bold text-kalpe-primary hover:border-kalpe-primary"
              >
                <ChevronDown className="h-4 w-4" />
                Cargar más movimientos anteriores ({visibleLimit} de {filtered.length})
              </button>
            </div>
          )}
        </div>
      )}

      <ModalDialog open={adjustOpen} title="Registrar Ajuste Manual de Inventario" size="sm" onClose={() => setAdjustOpen(false)}>
        <form onSubmit={handleAdjust} className="space-y-3">
          <Field label="Producto *">
            <select required value={selectedProductId} onChange={(e) => setSelectedProductId(e.target.value)} className={inputCls}>
              {companyProducts.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.sku} — {p.description} (Stock: {formatQty(p.currentStock)})
                </option>
              ))}
            </select>
          </Field>
          <Field label="Cantidad (+ entrada / - salida) *">
            <input required type="number" step="0.01" value={delta} onChange={(e) => setDelta(e.target.value)} className={inputCls} />
          </Field>
          <Field label="Motivo del ajuste *">
            <input required value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Conteo físico, merma, corrección..." className={inputCls} />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setAdjustOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Aplicar Ajuste</button>
          </div>
        </form>
      </ModalDialog>

      <UniversalExportModal
        open={exportOpen}
        title="Exportar Kardex de Almacén"
        subtitle={`${filtered.length} movimientos filtrados — ${company?.name || ''}`}
        company={company}
        fileBaseName={`Kardex_${company?.shortName || 'Kalpe'}`}
        headers={exportHeaders}
        rows={exportRows}
        onClose={() => setExportOpen(false)}
        onNotify={onNotify}
      />
    </div>
  );
};
