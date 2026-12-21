import React, { useRef, useState } from 'react';
import {
  Bot,
  Copy,
  Maximize2,
  Paperclip,
  Printer,
  Send,
  Sparkles,
  Square,
  X,
} from 'lucide-react';
import type { ErpSnapshot } from '../../lib/types';
import {
  type AttachedAiDocument,
  type ExecutiveAiMode,
  prepareAttachedAiDocument,
  streamExecutiveBriefing,
  type UserEnergyLevel,
} from '../../lib/aiService';
import { todayIso } from '../../lib/formatters';

interface Props {
  snapshot: ErpSnapshot;
  onNotify?: (msg: string, tone?: 'success' | 'error') => void;
  compact?: boolean;
  onExpandModal?: () => void;
}

const AI_MODES: Array<{ id: ExecutiveAiMode; label: string; description: string }> = [
  {
    id: 'INTEGRAL_3_EN_1',
    label: '3-en-1 Integral',
    description: 'Combina Veredicto CEO Crítico + Enfoque según tu Energía + 3 Ideas Frescas de alto impacto.',
  },
  {
    id: 'CEO_CRITICO',
    label: 'CEO Crítico',
    description: 'Auditoría implacable en 5 secciones: Veredicto, Mercado/SENIAT, Diagnóstico, Ruta al Fracaso y Contrapropuesta.',
  },
  {
    id: 'ENFOQUE_ENERGIA',
    label: 'Enfoque Energía',
    description: 'Clasifica tus pendientes reales del ERP según tu energía de hoy: Hacer Ahora, Victoria Rápida y Delegar.',
  },
  {
    id: 'IDEAS_FRESCAS',
    label: '5 Ideas Frescas',
    description: '5 lentes estratégicos distintos basados en tus cifras reales: Postura Contraria, Historia, Datos, Playbook y Oportunidad Oculta.',
  },
];

const ENERGY_LEVELS: Array<{ id: UserEnergyLevel; label: string }> = [
  { id: 'AGUDO', label: '🔴 Agudo (Alta)' },
  { id: 'ESTABLE', label: '🟡 Estable (Media)' },
  { id: 'AGOTADO', label: '🟢 Agotado (Baja)' },
];

const QUICK_PROMPTS = [
  'Auditar flujo de caja, CxP y retenciones SENIAT',
  'Plan de reposición urgente para stock crítico',
  'Prioridades operativas de flota y personal hoy',
  'Ideas frescas para subir rentabilidad comercial',
];

export const ExecutiveAiPanel: React.FC<Props> = ({ snapshot, onNotify, compact = false, onExpandModal }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [aiMode, setAiMode] = useState<ExecutiveAiMode>('INTEGRAL_3_EN_1');
  const [aiEnergy, setAiEnergy] = useState<UserEnergyLevel>('ESTABLE');
  const [aiQuestion, setAiQuestion] = useState('');
  const [aiAttachment, setAiAttachment] = useState<AttachedAiDocument | null>(null);
  const [aiOutput, setAiOutput] = useState('');
  const [aiStreaming, setAiStreaming] = useState(false);
  const [aiError, setAiError] = useState('');
  const runIdRef = useRef(0);

  const activeModeMeta = AI_MODES.find((m) => m.id === aiMode) || AI_MODES[0];

  const handleAttachAiFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      const prepared = await prepareAttachedAiDocument(file);
      setAiAttachment(prepared);
      onNotify?.(`Documento adjunto listo para auditoría IA: ${file.name}`);
    } catch (err) {
      onNotify?.(err instanceof Error ? err.message : 'Error leyendo documento adjunto', 'error');
    }
  };

  const handleCancelAi = () => {
    runIdRef.current += 1;
    setAiStreaming(false);
    onNotify?.('Análisis IA cancelado.');
  };

  const handleRunExecutiveAi = async (overrideQuestion?: string) => {
    if (!company) {
      onNotify?.('Selecciona una empresa activa primero.', 'error');
      return;
    }
    const myRunId = ++runIdRef.current;
    setAiStreaming(true);
    setAiError('');
    setAiOutput('');
    try {
      await streamExecutiveBriefing({
        company,
        bcvRate,
        products: snapshot.products.filter((p) => p.companyId === cid),
        suppliers: snapshot.suppliers,
        pendingRequests: snapshot.purchaseRequests.filter(
          (r) => r.companyId === cid && r.status === 'PENDIENTE'
        ),
        vendorInvoices: snapshot.vendorInvoices.filter((v) => v.companyId === cid),
        workers: snapshot.workers.filter((w) => w.companyId === cid),
        machineryAssets: snapshot.machineryAssets.filter((m) => m.companyId === cid),
        maintenanceTasks: snapshot.maintenanceTasks.filter((t) => t.companyId === cid),
        specialServices: snapshot.specialServices.filter((s) => s.companyId === cid),
        salesOpportunities: snapshot.salesOpportunities.filter((o) => o.companyId === cid),
        mode: aiMode,
        energyLevel: aiEnergy,
        customQuestion: overrideQuestion ?? aiQuestion,
        attachedDocument: aiAttachment,
        onChunk: (txt) => {
          if (runIdRef.current === myRunId) {
            setAiOutput(txt);
          }
        },
      });
    } catch (err) {
      if (runIdRef.current === myRunId) {
        const msg = err instanceof Error ? err.message : 'No se pudo consultar al Asesor IA';
        setAiError(msg);
        onNotify?.(msg, 'error');
      }
    } finally {
      if (runIdRef.current === myRunId) {
        setAiStreaming(false);
      }
    }
  };

  const handleCopy = async () => {
    if (!aiOutput) return;
    try {
      await navigator.clipboard.writeText(aiOutput);
      onNotify?.('Análisis copiado al portapapeles.');
    } catch {
      onNotify?.('No se pudo copiar al portapapeles.', 'error');
    }
  };

  const printAiBriefWindow = () => {
    if (!aiOutput) return;
    const win = window.open('', '_blank', 'width=900,height=720');
    if (!win) {
      onNotify?.('Permite ventanas emergentes para imprimir el informe IA.', 'error');
      return;
    }
    const escaped = aiOutput
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/\n/g, '<br/>');
    win.document.write(
      `<!doctype html><html lang="es"><head><meta charset="utf-8"/><title>Briefing IA — ${company?.shortName || 'Kalpe'}</title><style>body{font-family:'Plus Jakarta Sans',system-ui,sans-serif;padding:28px 36px;color:#111827;line-height:1.55;}h1{color:#1B365D;border-bottom:2px solid #1B365D;padding-bottom:8px;font-size:18px;}</style></head><body><h1>Asesor Gerencial IA — ${company?.name || 'Kalpe'} (${todayIso()})</h1><p><strong>Modo:</strong> ${activeModeMeta.label} · <strong>Energía:</strong> ${aiEnergy} · <strong>Tasa BCV:</strong> Bs. ${bcvRate.toFixed(2)}</p><div>${escaped}</div><script>window.onload=()=>window.print();</script></body></html>`
    );
    win.document.close();
  };

  return (
    <div
      data-tour-id="dashboard_executive_ai_card"
      className={
        compact
          ? 'space-y-3.5 rounded-2xl border border-violet-500/35 bg-gradient-to-br from-kalpe-surface via-kalpe-surface to-violet-500/5 p-4 text-xs shadow-sm'
          : 'space-y-4 text-xs'
      }
    >
      {compact && (
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="flex items-start gap-2.5">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-gradient-to-br from-[#7C3AED] to-[#2563EB] text-white shadow-sm">
              <Sparkles className="h-4 w-4" />
            </div>
            <div>
              <h3 className="text-sm font-extrabold text-kalpe-ink">Asesor Gerencial IA 3-en-1</h3>
              <p className="text-[11px] text-kalpe-inkMuted">{activeModeMeta.description}</p>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-1.5">
            {onExpandModal && (
              <button
                type="button"
                onClick={onExpandModal}
                className="inline-flex items-center gap-1 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-1.5 text-[11px] font-bold hover:border-kalpe-primary"
                title="Ampliar panel IA"
              >
                <Maximize2 className="h-3.5 w-3.5" /> Ampliar
              </button>
            )}
            {aiStreaming ? (
              <button
                type="button"
                onClick={handleCancelAi}
                className="inline-flex items-center gap-1 rounded-xl border border-kalpe-crimson px-3 py-1.5 text-[11px] font-bold text-kalpe-crimson hover:bg-kalpe-crimson/10"
              >
                <Square className="h-3 w-3 fill-current" /> Cancelar
              </button>
            ) : (
              <button
                type="button"
                onClick={() => void handleRunExecutiveAi()}
                className="inline-flex items-center gap-1.5 rounded-xl bg-gradient-to-r from-[#7C3AED] to-[#2563EB] px-3.5 py-1.5 text-[11px] font-extrabold text-white shadow-sm hover:opacity-95"
              >
                <Sparkles className="h-3.5 w-3.5" /> Analizar Empresa
              </button>
            )}
          </div>
        </div>
      )}

      {/* Mode & Energy Selectors (1:1 APK DashboardScreen.kt) */}
      <div className="grid gap-3 md:grid-cols-2">
        <div className="space-y-1.5 rounded-xl border border-kalpe-border bg-kalpe-bg/40 p-3">
          <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Modo Estratégico</div>
          <div className="flex flex-wrap gap-1.5">
            {AI_MODES.map((m) => (
              <button
                key={m.id}
                type="button"
                onClick={() => setAiMode(m.id)}
                className={`rounded-full px-3 py-1 font-bold transition ${
                  aiMode === m.id
                    ? 'bg-kalpe-primary text-kalpe-primaryInk'
                    : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:border-kalpe-primary/60'
                }`}
              >
                {m.label}
              </button>
            ))}
          </div>
        </div>

        {(aiMode === 'INTEGRAL_3_EN_1' || aiMode === 'ENFOQUE_ENERGIA') && (
          <div className="space-y-1.5 rounded-xl border border-kalpe-border bg-kalpe-bg/40 p-3">
            <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Tu Nivel de Energía Hoy</div>
            <div className="flex flex-wrap gap-1.5">
              {ENERGY_LEVELS.map((en) => (
                <button
                  key={en.id}
                  type="button"
                  onClick={() => setAiEnergy(en.id)}
                  className={`rounded-full px-3 py-1 font-bold transition ${
                    aiEnergy === en.id
                      ? 'bg-kalpe-emerald text-white'
                      : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:border-kalpe-emerald/60'
                  }`}
                >
                  {en.label}
                </button>
              ))}
            </div>
          </div>
        )}
      </div>

      {/* Quick Prompts */}
      <div className="flex flex-wrap gap-1.5">
        {QUICK_PROMPTS.map((preset) => (
          <button
            key={preset}
            type="button"
            onClick={() => {
              setAiQuestion(preset);
              void handleRunExecutiveAi(preset);
            }}
            disabled={aiStreaming}
            className="rounded-full border border-kalpe-primary/40 bg-kalpe-primary-soft/30 px-3 py-1 text-[11px] font-semibold text-kalpe-primary hover:bg-kalpe-primary-soft/60 disabled:opacity-50"
          >
            {preset}
          </button>
        ))}
      </div>

      {/* Custom Directive & Document Attachment */}
      <div className="space-y-2">
        <textarea
          rows={2}
          value={aiQuestion}
          onChange={(e) => setAiQuestion(e.target.value)}
          placeholder="Consulta, decisión o propuesta a auditar (opcional — si la dejas vacía genera el briefing ejecutivo general en vivo)..."
          className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt p-3 text-xs text-kalpe-ink focus:border-kalpe-primary focus:outline-none"
        />
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap items-center gap-2">
            <label className="flex cursor-pointer items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 font-bold hover:border-kalpe-primary">
              <Paperclip className="h-3.5 w-3.5 text-kalpe-primary" />
              Adjuntar Doc (PDF/Excel/Word/Img)
              <input
                type="file"
                accept=".xlsx,.xls,.csv,.pdf,.doc,.docx,.png,.jpg,.jpeg,.webp,.txt"
                className="hidden"
                onChange={handleAttachAiFile}
              />
            </label>
            {aiAttachment && (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-kalpe-primary-soft/50 px-2.5 py-1 text-[11px] font-bold text-kalpe-primary">
                {aiAttachment.fileName}
                <button type="button" onClick={() => setAiAttachment(null)} aria-label="Quitar adjunto">
                  <X className="h-3 w-3 text-kalpe-crimson" />
                </button>
              </span>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {aiOutput && (
              <>
                <button
                  type="button"
                  onClick={() => void handleCopy()}
                  className="flex items-center gap-1 rounded-xl border border-kalpe-border px-3 py-2 font-bold hover:border-kalpe-primary"
                >
                  <Copy className="h-3.5 w-3.5" /> Copiar
                </button>
                <button
                  type="button"
                  onClick={printAiBriefWindow}
                  className="flex items-center gap-1 rounded-xl border border-kalpe-border px-3 py-2 font-bold hover:border-kalpe-primary"
                >
                  <Printer className="h-3.5 w-3.5" /> Imprimir PDF
                </button>
              </>
            )}
            {aiStreaming ? (
              <button
                type="button"
                onClick={handleCancelAi}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-crimson px-4 py-2 font-bold text-kalpe-crimson"
              >
                <Square className="h-3.5 w-3.5 fill-current" /> Detener
              </button>
            ) : (
              <button
                type="button"
                onClick={() => void handleRunExecutiveAi()}
                className="flex items-center gap-1.5 rounded-xl bg-gradient-to-r from-[#7C3AED] to-[#2563EB] px-4 py-2 font-bold text-white shadow-sm hover:opacity-95"
              >
                <Send className="h-3.5 w-3.5" /> Generar Análisis IA
              </button>
            )}
          </div>
        </div>
      </div>

      {aiError && (
        <div className="rounded-xl border border-kalpe-crimson/40 bg-kalpe-crimson/10 p-3 text-xs text-kalpe-crimson">
          {aiError}
        </div>
      )}

      {(aiOutput || aiStreaming || !compact) && (
        <div className={`${compact ? 'max-h-[300px]' : 'min-h-[200px] max-h-[380px]'} overflow-y-auto rounded-2xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-4`}>
          {!aiOutput && !aiStreaming ? (
            <div className="flex flex-col items-center justify-center py-8 text-center text-kalpe-inkMuted">
              <Bot className="mb-2 h-8 w-8 text-kalpe-primary" />
              <div className="font-bold text-kalpe-ink">Listo para auditar {company?.name || 'tu empresa'}</div>
              <p className="mt-1 max-w-md text-[11px]">
                Selecciona un modo (3-en-1 Integral, CEO Crítico, Energía o 5 Ideas), adjunta un PDF/Excel si deseas y pulsa «Generar Análisis IA».
              </p>
            </div>
          ) : (
            <pre className="whitespace-pre-wrap font-sans text-xs leading-relaxed text-kalpe-ink">
              {aiOutput}
              {aiStreaming ? ' ▌' : ''}
            </pre>
          )}
        </div>
      )}
    </div>
  );
};
