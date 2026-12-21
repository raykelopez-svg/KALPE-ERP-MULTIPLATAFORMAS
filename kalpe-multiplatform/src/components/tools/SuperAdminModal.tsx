import React, { useCallback, useEffect, useState } from 'react';
import {
  Building2,
  CheckCircle2,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  Store,
  X,
} from 'lucide-react';
import {
  adminGetPlatformOverviewCloud,
  adminSetWorkspacePlanCloud,
  adminVerifyVendorCloud,
  type PlatformOverviewData,
} from '../../lib/cloudFunctionsService';
import { StatusBadge } from '../UiPrimitives';

interface SuperAdminModalProps {
  open: boolean;
  onClose: () => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const SuperAdminModal: React.FC<SuperAdminModalProps> = ({
  open,
  onClose,
  onNotify,
}) => {
  const [tab, setTab] = useState<'vendors' | 'workspaces'>('vendors');
  const [data, setData] = useState<PlatformOverviewData | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const overview = await adminGetPlatformOverviewCloud();
      setData(overview);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : 'No se pudo consultar la consola Super-Admin. Verifica el despliegue de Cloud Functions y tu claim kalpeSuperAdmin.'
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (open) void load();
  }, [open, load]);

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
      <div className="flex max-h-[90vh] w-full max-w-4xl flex-col overflow-hidden rounded-2xl border border-kalpe-border bg-kalpe-surface text-xs shadow-2xl">
        <div className="flex items-center justify-between border-b border-kalpe-border px-5 py-4">
          <div className="flex items-center gap-2.5">
            <ShieldCheck className="h-5 w-5 text-kalpe-primary" />
            <div>
              <h3 className="text-sm font-extrabold">Consola Super-Admin Kálpe (Cloud Functions)</h3>
              <p className="text-[11px] text-kalpe-inkMuted">
                Verificación de proveedores B2B, planes SaaS y métricas globales en tiempo real
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => void load()}
              disabled={loading}
              className="flex h-9 items-center gap-1.5 rounded-xl border border-kalpe-border px-3 font-bold text-kalpe-inkMuted hover:text-kalpe-ink"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Actualizar
            </button>
            <button
              type="button"
              onClick={onClose}
              className="flex h-9 w-9 items-center justify-center rounded-xl text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt"
              aria-label="Cerrar Super-Admin"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        <div className="space-y-4 overflow-y-auto p-5">
          {error ? (
            <div className="flex items-start gap-2.5 rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson-soft p-4 text-kalpe-crimson">
              <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0" />
              <div>
                <div className="font-bold">Acceso restringido o servicio no disponible</div>
                <p className="mt-1">{error}</p>
              </div>
            </div>
          ) : loading && !data ? (
            <div className="h-40 animate-pulse rounded-2xl bg-kalpe-surfaceAlt" />
          ) : data ? (
            <>
              <div className="grid gap-3 sm:grid-cols-5">
                <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                  <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Espacios ERP</div>
                  <div className="mt-1 font-mono text-lg font-extrabold">{data.totalWorkspaces}</div>
                </div>
                <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                  <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Proveedores</div>
                  <div className="mt-1 font-mono text-lg font-extrabold">{data.totalVendors}</div>
                </div>
                <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                  <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Por Verificar</div>
                  <div className="mt-1 font-mono text-lg font-extrabold text-kalpe-amber">{data.pendingVendors}</div>
                </div>
                <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                  <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Órdenes Market</div>
                  <div className="mt-1 font-mono text-lg font-extrabold text-kalpe-emerald">{data.totalMarketOrders}</div>
                </div>
                <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-3">
                  <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">BCV Cloud</div>
                  <div className="mt-1 font-mono text-lg font-extrabold text-kalpe-primary">
                    {data.bcvRate > 0 ? data.bcvRate.toFixed(2) : '—'}
                  </div>
                  {data.bcvUpdatedDate && (
                    <div className="text-[10px] text-kalpe-inkMuted">{data.bcvUpdatedDate}</div>
                  )}
                </div>
              </div>

              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => setTab('vendors')}
                  className={`flex items-center gap-1.5 rounded-xl px-4 py-2 font-bold ${
                    tab === 'vendors'
                      ? 'bg-kalpe-primary text-kalpe-primaryInk'
                      : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                  }`}
                >
                  <Store className="h-3.5 w-3.5" /> Proveedores B2B ({data.vendors.length})
                </button>
                <button
                  type="button"
                  onClick={() => setTab('workspaces')}
                  className={`flex items-center gap-1.5 rounded-xl px-4 py-2 font-bold ${
                    tab === 'workspaces'
                      ? 'bg-kalpe-primary text-kalpe-primaryInk'
                      : 'border border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                  }`}
                >
                  <Building2 className="h-3.5 w-3.5" /> Espacios Corporativos ({data.workspaces.length})
                </button>
              </div>

              {tab === 'vendors' ? (
                <div className="space-y-2">
                  {data.vendors.map((v) => (
                    <div
                      key={v.id}
                      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-kalpe-border bg-kalpe-bg/50 p-3.5"
                    >
                      <div>
                        <div className="flex items-center gap-2">
                          <span className="font-bold">{v.companyName}</span>
                          <span className="font-mono text-[11px] text-kalpe-inkMuted">{v.rif}</span>
                          <StatusBadge
                            label={v.verifiedStatus}
                            tone={
                              v.verifiedStatus === 'VERIFICADO'
                                ? 'emerald'
                                : v.verifiedStatus === 'SUSPENDIDO'
                                  ? 'crimson'
                                  : 'amber'
                            }
                          />
                          <StatusBadge label={`Plan ${v.planTier}`} tone="primary" />
                        </div>
                        <div className="mt-0.5 text-[11px] text-kalpe-inkMuted">
                          Trust {v.trustScore}/1000 · {v.completedOrdersCount} pedidos completados
                        </div>
                      </div>
                      <div className="flex flex-wrap items-center gap-1.5">
                        <button
                          type="button"
                          disabled={busyId === v.id}
                          onClick={async () => {
                            setBusyId(v.id);
                            try {
                              await adminVerifyVendorCloud(v.id, 'VERIFICADO', 'Verificado por Super-Admin');
                              onNotify(`${v.companyName} verificado.`);
                              await load();
                            } catch (e) {
                              onNotify(e instanceof Error ? e.message : 'Error', 'error');
                            } finally {
                              setBusyId(null);
                            }
                          }}
                          className="flex items-center gap-1 rounded-lg bg-kalpe-emerald px-2.5 py-1.5 font-bold text-white"
                        >
                          <CheckCircle2 className="h-3.5 w-3.5" /> Verificar
                        </button>
                        <button
                          type="button"
                          disabled={busyId === v.id}
                          onClick={async () => {
                            setBusyId(v.id);
                            try {
                              await adminVerifyVendorCloud(v.id, 'SUSPENDIDO', 'Suspendido por revisión');
                              onNotify(`${v.companyName} suspendido.`);
                              await load();
                            } catch (e) {
                              onNotify(e instanceof Error ? e.message : 'Error', 'error');
                            } finally {
                              setBusyId(null);
                            }
                          }}
                          className="rounded-lg border border-kalpe-crimson/40 px-2.5 py-1.5 font-bold text-kalpe-crimson"
                        >
                          Suspender
                        </button>
                        <select
                          value={v.planTier}
                          disabled={busyId === v.id}
                          onChange={async (e) => {
                            const tier = e.target.value as 'FREE' | 'PRO' | 'ENTERPRISE';
                            setBusyId(v.id);
                            try {
                              await adminSetWorkspacePlanCloud(v.id, 'VENDOR', tier);
                              onNotify(`Plan de ${v.companyName} actualizado a ${tier}.`);
                              await load();
                            } catch (err) {
                              onNotify(err instanceof Error ? err.message : 'Error', 'error');
                            } finally {
                              setBusyId(null);
                            }
                          }}
                          className="rounded-lg border border-kalpe-border bg-kalpe-surface px-2 py-1.5 font-bold"
                        >
                          <option value="FREE">FREE</option>
                          <option value="PRO">PRO</option>
                          <option value="ENTERPRISE">ENTERPRISE</option>
                        </select>
                      </div>
                    </div>
                  ))}
                </div>
              ) : (
                <div className="space-y-2">
                  {data.workspaces.map((w) => (
                    <div
                      key={w.id}
                      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-kalpe-border bg-kalpe-bg/50 p-3.5"
                    >
                      <div>
                        <div className="flex items-center gap-2">
                          <span className="font-bold">{w.name}</span>
                          <StatusBadge label={`Plan ${w.planTier}`} tone="primary" />
                        </div>
                        <div className="mt-0.5 text-[11px] text-kalpe-inkMuted">
                          Propietario: {w.ownerName} · {w.memberCount} miembro(s)
                        </div>
                      </div>
                      <select
                        value={w.planTier}
                        disabled={busyId === w.id}
                        onChange={async (e) => {
                          const tier = e.target.value as 'FREE' | 'PRO' | 'ENTERPRISE';
                          setBusyId(w.id);
                          try {
                            await adminSetWorkspacePlanCloud(w.id, 'WORKSPACE', tier);
                            onNotify(`Plan de ${w.name} actualizado a ${tier}.`);
                            await load();
                          } catch (err) {
                            onNotify(err instanceof Error ? err.message : 'Error', 'error');
                          } finally {
                            setBusyId(null);
                          }
                        }}
                        className="rounded-lg border border-kalpe-border bg-kalpe-surface px-2.5 py-1.5 font-bold"
                      >
                        <option value="FREE">FREE</option>
                        <option value="PRO">PRO</option>
                        <option value="ENTERPRISE">ENTERPRISE</option>
                      </select>
                    </div>
                  ))}
                </div>
              )}
            </>
          ) : null}
        </div>
      </div>
    </div>
  );
};
