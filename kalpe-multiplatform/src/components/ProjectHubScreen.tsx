import React, { useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import {
  Building2,
  Plus,
  KeyRound,
  HelpCircle,
  LogOut,
  Users,
  ArrowRight,
  ChevronDown,
  ChevronUp,
} from 'lucide-react';
import type { SharedWorkspace } from '../lib/types';
import { createBlankWorkspace, requestJoinWithInviteCode } from '../lib/erpService';
import { HelpCenterModal } from './HelpCenterModal';

interface ProjectHubScreenProps {
  user: User;
  db: Firestore;
  workspaces: SharedWorkspace[];
  loading: boolean;
  onSelectWorkspace: (workspaceId: string) => void;
  onSignOut: () => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const ProjectHubScreen: React.FC<ProjectHubScreenProps> = ({
  user,
  db,
  workspaces,
  loading,
  onSelectWorkspace,
  onSignOut,
  onNotify,
}) => {
  const [showCreate, setShowCreate] = useState(false);
  const [showJoin, setShowJoin] = useState(false);
  const [helpOpen, setHelpOpen] = useState(false);
  const [showCreateTip, setShowCreateTip] = useState(true);
  const [submitting, setSubmitting] = useState(false);

  const [wsName, setWsName] = useState('');
  const [wsDesc, setWsDesc] = useState('');
  const [companyName, setCompanyName] = useState('');
  const [companyShort, setCompanyShort] = useState('');
  const [rif, setRif] = useState('J-');
  const [bcvRate, setBcvRate] = useState('45.00');
  const [joinCode, setJoinCode] = useState('');

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (wsName.trim().length < 2 || companyName.trim().length < 2 || companyShort.trim().length < 2) {
      onNotify('Completa nombre del proyecto, empresa y nombre corto.', 'error');
      return;
    }
    setSubmitting(true);
    try {
      const id = await createBlankWorkspace(db, user, {
        workspaceName: wsName,
        description: wsDesc,
        companyName,
        companyShortName: companyShort,
        rif,
        bcvRate: parseFloat(bcvRate) || 45,
      });
      setShowCreate(false);
      onNotify('Proyecto creado y sincronizado con Firebase.');
      onSelectWorkspace(id);
    } catch (err: unknown) {
      onNotify(err instanceof Error ? err.message : 'Error creando proyecto.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const handleJoin = async (e: React.FormEvent) => {
    e.preventDefault();
    if (joinCode.trim().length < 4) {
      onNotify('Ingresa un código de empresa válido.', 'error');
      return;
    }
    setSubmitting(true);
    try {
      const msg = await requestJoinWithInviteCode(db, user, joinCode);
      setShowJoin(false);
      setJoinCode('');
      onNotify(msg);
    } catch (err: unknown) {
      onNotify(err instanceof Error ? err.message : 'No se pudo enviar la solicitud.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="safe-top safe-bottom min-h-screen bg-kalpe-bg text-kalpe-ink">
      <header className="sticky top-0 z-20 border-b border-kalpe-border bg-kalpe-surface/95 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-6 py-4">
          <div className="flex items-center gap-3">
            <img
              src="/kalpe-logo-192.png"
              alt="Kálpe"
              className="h-10 w-10 rounded-xl bg-white object-contain p-1 shadow-sm"
            />
            <div>
              <h1 className="text-base font-bold">Hub de Proyectos Kálpe</h1>
              <p className="text-xs text-kalpe-inkMuted">{user.displayName || user.email}</p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <button
              onClick={() => setHelpOpen(true)}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/40 bg-kalpe-primary-soft px-3.5 py-2 text-xs font-semibold text-kalpe-primary"
            >
              <HelpCircle className="h-4 w-4" />
              Cómo empezar
            </button>
            <button
              onClick={onSignOut}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-xs font-semibold text-kalpe-inkMuted hover:text-kalpe-ink"
            >
              <LogOut className="h-4 w-4" />
              Salir
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl space-y-6 p-6">
        <div className="flex flex-col justify-between gap-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 sm:flex-row sm:items-center">
          <div>
            <h2 className="text-xl font-bold">Tus espacios de trabajo corporativos</h2>
            <p className="mt-1 text-xs text-kalpe-inkMuted">
              Selecciona un proyecto sincronizado con tu celular Android, crea uno nuevo en blanco o
              únete con un código de empresa.
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              onClick={() => setShowJoin(true)}
              className="flex items-center gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-4 py-2.5 text-xs font-bold text-kalpe-ink hover:border-kalpe-primary"
            >
              <KeyRound className="h-4 w-4 text-kalpe-amber" />
              Unirme con código
            </button>
            <button
              onClick={() => setShowCreate(true)}
              className="flex items-center gap-2 rounded-xl bg-kalpe-primary px-4 py-2.5 text-xs font-bold text-kalpe-primaryInk hover:opacity-95"
            >
              <Plus className="h-4 w-4" />
              Nuevo proyecto
            </button>
          </div>
        </div>

        {loading ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {[1, 2, 3].map((i) => (
              <div key={i} className="h-36 animate-pulse rounded-2xl border border-kalpe-border bg-kalpe-surface" />
            ))}
          </div>
        ) : workspaces.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-kalpe-border bg-kalpe-surface p-12 text-center">
            <Building2 className="mx-auto mb-3 h-10 w-10 text-kalpe-inkMuted" />
            <h3 className="text-base font-bold">Aún no tienes proyectos asignados</h3>
            <p className="mx-auto mt-1 max-w-md text-xs text-kalpe-inkMuted">
              Crea tu primer proyecto corporativo como Gerencia o ingresa el código de acceso de una
              empresa existente.
            </p>
          </div>
        ) : (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {workspaces.map((ws) => {
              const myRole = ws.memberRoles?.[user.uid] || 'MIEMBRO';
              return (
                <button
                  key={ws.id}
                  onClick={() => onSelectWorkspace(ws.id)}
                  className="group flex flex-col justify-between rounded-2xl border border-kalpe-border bg-kalpe-surface p-5 text-left transition hover:border-kalpe-primary hover:shadow-lg"
                >
                  <div>
                    <div className="flex items-center justify-between gap-2">
                      <span className="rounded-full bg-kalpe-primary-soft px-2.5 py-0.5 font-mono text-[11px] font-bold text-kalpe-primary">
                        {myRole}
                      </span>
                      <span className="flex items-center gap-1 text-xs text-kalpe-inkMuted">
                        <Users className="h-3.5 w-3.5" />
                        {ws.memberUids?.length || 1}
                      </span>
                    </div>
                    <h3 className="mt-3 text-base font-bold text-kalpe-ink group-hover:text-kalpe-primary">
                      {ws.name}
                    </h3>
                    <p className="mt-1 line-clamp-2 text-xs text-kalpe-inkMuted">
                      {ws.description || `Propietario: ${ws.ownerName}`}
                    </p>
                  </div>
                  <div className="mt-4 flex items-center justify-between border-t border-kalpe-border pt-3 text-xs font-semibold text-kalpe-primary">
                    <span>Abrir ERP</span>
                    <ArrowRight className="h-4 w-4 transition group-hover:translate-x-1" />
                  </div>
                </button>
              );
            })}
          </div>
        )}
      </main>

      {showCreate && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleCreate}
            className="w-full max-w-lg space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 shadow-2xl"
          >
            <h3 className="text-lg font-bold">Crear nuevo proyecto Kálpe</h3>
            <button
              type="button"
              onClick={() => setShowCreateTip((v) => !v)}
              className="flex w-full items-center justify-between rounded-xl border border-kalpe-amber/40 bg-kalpe-amber-soft px-3 py-2 text-left text-xs font-semibold text-kalpe-amber"
            >
              <span>¿Cómo funciona un proyecto con varias empresas?</span>
              {showCreateTip ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
            </button>
            {showCreateTip && (
              <p className="rounded-xl bg-kalpe-bg/70 p-3 text-xs leading-relaxed text-kalpe-inkMuted">
                Un proyecto agrupa a tu grupo corporativo. Luego podrás crear más empresas dentro de
                Catálogos, y cada una mantendrá separados sus códigos de acceso, clientes, inventario
                y personal.
              </p>
            )}
            <div className="grid gap-3 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                  Nombre del proyecto *
                </label>
                <input
                  required
                  value={wsName}
                  onChange={(e) => setWsName(e.target.value)}
                  placeholder="Ej. Grupo Corporativo 2026"
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-sm outline-none focus:border-kalpe-primary"
                />
              </div>
              <div className="sm:col-span-2">
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                  Empresa inicial *
                </label>
                <input
                  required
                  value={companyName}
                  onChange={(e) => setCompanyName(e.target.value)}
                  placeholder="Ej. MANSERCA C.A."
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-sm outline-none focus:border-kalpe-primary"
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                  Siglas / Corto *
                </label>
                <input
                  required
                  value={companyShort}
                  onChange={(e) => setCompanyShort(e.target.value)}
                  placeholder="MANSERCA"
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-sm uppercase outline-none focus:border-kalpe-primary"
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">RIF *</label>
                <input
                  required
                  value={rif}
                  onChange={(e) => setRif(e.target.value)}
                  placeholder="J-30500693-8"
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-sm uppercase outline-none focus:border-kalpe-primary"
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                  Tasa BCV (Bs./USD)
                </label>
                <input
                  type="number"
                  step="0.01"
                  value={bcvRate}
                  onChange={(e) => setBcvRate(e.target.value)}
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 font-mono text-sm outline-none focus:border-kalpe-primary"
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-semibold text-kalpe-inkMuted">
                  Descripción
                </label>
                <input
                  value={wsDesc}
                  onChange={(e) => setWsDesc(e.target.value)}
                  placeholder="Opcional"
                  className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3 py-2 text-sm outline-none focus:border-kalpe-primary"
                />
              </div>
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setShowCreate(false)}
                className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold text-kalpe-inkMuted"
              >
                Cancelar
              </button>
              <button
                type="submit"
                disabled={submitting}
                className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-60"
              >
                {submitting ? 'Creando...' : 'Crear proyecto'}
              </button>
            </div>
          </form>
        </div>
      )}

      {showJoin && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <form
            onSubmit={handleJoin}
            className="w-full max-w-md space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 shadow-2xl"
          >
            <h3 className="text-lg font-bold">Unirme con código de empresa</h3>
            <p className="text-xs text-kalpe-inkMuted">
              Solicita a Gerencia el código exclusivo de la empresa a la que perteneces. Una vez
              enviado, Gerencia aprobará tu acceso en Equipo y Roles.
            </p>
            <input
              required
              value={joinCode}
              onChange={(e) => setJoinCode(e.target.value.toUpperCase())}
              placeholder="Ej. MANSERCA-7K2P"
              className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-3.5 py-2.5 font-mono text-sm uppercase tracking-wider outline-none focus:border-kalpe-primary"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowJoin(false)}
                className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold text-kalpe-inkMuted"
              >
                Cancelar
              </button>
              <button
                type="submit"
                disabled={submitting}
                className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk disabled:opacity-60"
              >
                {submitting ? 'Enviando...' : 'Solicitar ingreso'}
              </button>
            </div>
          </form>
        </div>
      )}

      <HelpCenterModal open={helpOpen} onClose={() => setHelpOpen(false)} context="hub" />
    </div>
  );
};
