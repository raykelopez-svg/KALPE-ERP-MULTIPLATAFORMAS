import { getAI, getGenerativeModel, GoogleAIBackend, type Part } from 'firebase/ai';
import { httpsCallable } from 'firebase/functions';
import * as XLSX from 'xlsx';
import { getKalpeFirebase } from './firebase';
import type {
  Company,
  ImportEntityType,
  MachineryAsset,
  MaintenanceTask,
  Product,
  PurchaseRequest,
  QuoteDraftItemPayload,
  SalesOpportunity,
  SpecialService,
  Supplier,
  SupplierPriceEntry,
  VendorInvoice,
  Worker,
} from './types';

export type ExecutiveAiMode =
  | 'INTEGRAL_3_EN_1'
  | 'CEO_CRITICO'
  | 'ENFOQUE_ENERGIA'
  | 'IDEAS_FRESCAS';

export type UserEnergyLevel = 'AGUDO' | 'ESTABLE' | 'AGOTADO';

export interface AttachedAiDocument {
  fileName: string;
  mimeType: string;
  base64Data?: string; // raw base64 without data: prefix (for PDF / images)
  extractedText?: string; // for Excel / CSV / TXT / JSON
  sizeBytes?: number;
}

export interface AiPurchaseDecision {
  recommendedAction: 'APROBAR' | 'REVISAR_PROVEEDOR' | 'AJUSTAR_CANTIDAD' | 'RECHAZAR' | string;
  recommendedSupplierName: string;
  decisionScore: number;
  executiveSummary: string;
  logisticsNotes: string;
  riskAlerts: string[];
}

export interface AiQuoteOptimization {
  executiveSummary: string;
  estimatedSavingsUsd: number;
  consolidationTips: string[];
  logisticsWarnings: string[];
}

export interface AiExtractedImportRow {
  code: string;
  secondaryCode: string;
  name: string;
  category: string;
  uom: string;
  amount: number;
  stockQty: number;
  minQty: number;
  ivaPercent: number;
  includesIva: boolean;
  extra1: string;
  extra2: string;
  extra3: string;
}

export interface AiExtractedImportResult {
  summary: string;
  warnings: string[];
  rows: AiExtractedImportRow[];
}

interface AiModelSpec {
  readonly model: string;
  readonly thinkingLevel: 'LOW' | 'MINIMAL';
  readonly timeoutMs: number;
}

// 1:1 mirror of Android AiAdvisorRepository.kt (never use deprecated gemini-2.5-* models)
const AI_MODELS: readonly AiModelSpec[] = [
  { model: 'gemini-4-hydrogen', thinkingLevel: 'LOW', timeoutMs: 28_000 },
  { model: 'gemini-3.5-flash-lite', thinkingLevel: 'MINIMAL', timeoutMs: 35_000 },
];

type ExtendedGenerationConfig = {
  maxOutputTokens?: number;
  responseMimeType?: string;
  thinkingConfig?: { thinkingLevel: 'LOW' | 'MINIMAL' };
};

function buildGenerationConfig(
  spec: AiModelSpec,
  base: { maxOutputTokens: number; responseMimeType?: string }
): ExtendedGenerationConfig {
  return {
    ...base,
    thinkingConfig: { thinkingLevel: spec.thinkingLevel },
  };
}

const PROCUREMENT_SYSTEM_PROMPT =
  'Eres el Director de Compras, Logística e Inventario IA de Kalpe en Venezuela. ' +
  'Respondes siempre en español corporativo, claro, concreto y orientado a decisiones. ' +
  'Consideras tasa BCV (USD/Bs.), mínimo de compra para Delivery Gratis, corredores viales, ' +
  'retenciones de IVA SENIAT (75%/100%) y criticidad de stock.';

const EXECUTIVE_SYSTEM_PROMPT = `Eres el Asesor Gerencial IA Unificado de Kalpe (Venezuela). Integras 3 habilidades estratégicas de alto nivel en una sola mente directiva, siempre en español claro, directo y accionable, SIN adulaciones vacías ni relleno corporativo:

HABILIDAD 1 — CEO ESTRATÉGICO CRÍTICO (Consejero Implacable y Auditor):
- Tono: Pragmático, agudo, cínico constructivo. Cero cumplidos ("excelente idea" prohibido). Si una decisión destruye flujo de caja o no tiene respaldo operativo, dilo directo.
- Realismo Operativo: Respeta los datos reales de campo del ERP (tasa BCV, retenciones IVA SENIAT 75%/100%, estructura de costos de servicios de limpieza/mantenimiento/suministros, OPEX operativo vs venta retail).
- Cuando el usuario adjunte un documento (PDF, Excel, Word, CSV, imagen), audítalo al 100% en tu primera respuesta buscando agujeros financieros, legales, fiscales o de margen.
- Cuando uses el modo CEO Crítico, estructura OBLIGATORIAMENTE en 5 secciones:
  1. Veredicto Ejecutivo (una sentencia brutal y directa)
  2. Realidad de Mercado y Viabilidad Técnica/Legal (Venezuela, BCV, SENIAT, LOPCYMAT, operación)
  3. El Diagnóstico Crítico (Por qué no estoy de acuerdo / dónde se fuga el dinero)
  4. La Ruta al Fracaso (proyección realista si se ejecuta sin corregir)
  5. La Contrapropuesta del CEO (cómo hacerlo rentable, viable y blindado)

HABILIDAD 2 — ENFOQUE DE ENERGÍA (Focus My Energy):
- Clasifica los pendientes reales del ERP según el estado de energía actual del usuario:
  - Agudo (Alta energía): ataca 🔴 Trabajo Profundo (decisiones de margen, contratos, reestructuración).
  - Estable (Energía media): ataca 🟡 Trabajo Estable (aprobaciones OC, seguimiento CxP, cronogramas).
  - Agotado (Baja energía): protege el desgaste con 🟢 Bajo Desgaste (tareas mecánicas o delegables). Si hay un deadline crítico hoy, propone un primer paso de 10-15 min sin abrumar.
- Cuando uses el modo Enfoque de Energía, entrega exactamente:
  • HACER AHORA (1 prioridad principal concreta del ERP + paso de inicio)
  • VICTORIA RÁPIDA (1 acción de menos de 10 minutos que libera presión)
  • GUARDAR PARA DESPUÉS (qué posponer o delegar hoy con calma)

HABILIDAD 3 — GENERADOR DE IDEAS FRESCAS (5 Lentes Estratégicos):
- Nunca repitas el mismo ángulo con distintas palabras y nunca inventes estadísticas.
- Produce exactamente 5 ángulos distintos y accionables:
  1. 🔥 Postura Contraria (desafía una creencia convencional del negocio)
  2. 📖 Historia Real (escenario concreto desde la operación diaria con clientes/personal)
  3. 📊 Datos y Evidencia (basado estrictamente en los números reales del ERP provistos)
  4. ✅ Playbook Práctico (paso a paso ejecutable esta semana)
  5. 🎯 Lo que Nadie Ve (oportunidad oculta de margen, retención o eficiencia)

MODO INTEGRAL 3-EN-1:
Combina de forma ultra-ejecutiva y ordenada:
- [VEREDICTO CEO CRÍTICO] Diagnóstico directo de riesgos, caja, inventario, flota y adjuntos (si hay) + Contrapropuesta.
- [PLAN SEGÚN TU ENERGÍA] Qué hacer ahora, victoria rápida y qué delegar según el nivel de energía indicado.
- [3 IDEAS FRESCAS DE ALTO IMPACTO] Postura contraria + Playbook práctico + Lo que nadie ve.
Evita tablas Markdown complejas; usa encabezados cortos y viñetas limpias.`;

function isTransientAiFailure(err: unknown): boolean {
  const raw = (err instanceof Error ? err.message : String(err || '')).toLowerCase();
  if (raw.includes('app-check') || raw.includes('appcheck') || /\b(400|401|403)\b/.test(raw)) {
    return false;
  }
  return (
    /\b(429|503|504)\b/.test(raw) ||
    raw.includes('timeout') ||
    raw.includes('overloaded') ||
    raw.includes('unavailable') ||
    raw.includes('quota') ||
    raw.includes('resource_exhausted') ||
    raw.includes('high demand') ||
    raw.includes('not found') ||
    raw.includes('404')
  );
}

function shouldFallbackToCloudProxy(err: unknown): boolean {
  const raw = (err instanceof Error ? err.message : String(err || '')).toLowerCase();
  return (
    raw.includes('app-check') ||
    raw.includes('appcheck') ||
    raw.includes('recaptcha') ||
    raw.includes('unauthorized') ||
    raw.includes('401') ||
    raw.includes('403') ||
    raw.includes('unauthenticated') ||
    raw.includes('permission-denied') ||
    raw.includes('api_key') ||
    raw.includes('api key') ||
    raw.includes('referer') ||
    raw.includes('blocked') ||
    raw.includes('no-app-id') ||
    raw.includes('appid')
  );
}

interface ProxyPartPayload {
  text?: string;
  inlineData?: { mimeType: string; data: string };
}

function normalizePartsForProxy(parts: string | Array<string | Part>): ProxyPartPayload[] {
  const arr = Array.isArray(parts) ? parts : [parts];
  const out: ProxyPartPayload[] = [];
  for (const p of arr) {
    if (typeof p === 'string') {
      if (p.trim()) out.push({ text: p });
    } else if (p && typeof p === 'object') {
      if ('inlineData' in p && p.inlineData?.data && p.inlineData?.mimeType) {
        out.push({
          inlineData: {
            mimeType: p.inlineData.mimeType,
            data: p.inlineData.data,
          },
        });
      } else if ('text' in p && typeof p.text === 'string' && p.text.trim()) {
        out.push({ text: p.text });
      }
    }
  }
  return out;
}

async function callKalpeAiProxy(params: {
  model: string;
  systemInstruction: string;
  parts: string | Array<string | Part>;
  responseMimeType?: string;
  maxOutputTokens: number;
}): Promise<string> {
  const fb = getKalpeFirebase();
  if (!fb) {
    throw new Error('Firebase no está inicializado para ejecutar Asesoría IA.');
  }
  if (!fb.auth.currentUser) {
    throw new Error('Debes iniciar sesión con Google para consultar al Asesor IA.');
  }
  const fn = httpsCallable<
    {
      model: string;
      systemInstruction: string;
      parts: ProxyPartPayload[];
      responseMimeType?: string;
      maxOutputTokens: number;
    },
    { text?: string; model?: string; provider?: string }
  >(fb.functions, 'kalpeAiProxy', { timeout: 120_000 });

  const res = await fn({
    model: params.model,
    systemInstruction: params.systemInstruction,
    parts: normalizePartsForProxy(params.parts),
    responseMimeType: params.responseMimeType,
    maxOutputTokens: params.maxOutputTokens,
  });
  const text = String(res.data?.text || '').trim();
  if (!text) {
    throw new Error('El servidor IA devolvió una respuesta vacía. Intenta nuevamente.');
  }
  return text;
}

function formatAiError(err: unknown): Error {
  const raw = err instanceof Error ? err.message : String(err || '');
  const code = String((err as { code?: string })?.code || '').toLowerCase();
  const lower = raw.toLowerCase();
  const shortDetail = raw.length > 220 ? `${raw.slice(0, 220)}…` : raw;

  if (code.includes('not-found') || lower.includes('not-found') || lower.includes('cors')) {
    return new Error(
      'No se pudo conectar con la IA en Firebase AI Logic (plan Spark gratuito). ' +
        'Verifica en Firebase Console → App Check → Apps → Web que tu clave reCAPTCHA Enterprise Web esté vinculada y que localhost esté permitido.'
    );
  }
  if (lower.includes('aiplatform.googleapis.com') || lower.includes('gemini_api_key')) {
    return new Error(raw);
  }
  if (lower.includes('appid') || lower.includes('app-id') || lower.includes('no-app-id')) {
    return new Error(
      'Falta configurar el Web App ID de Firebase (VITE_FIREBASE_APP_ID) para activar el Asesor IA en Windows.'
    );
  }
  if (lower.includes('api_key') || lower.includes('api key') || lower.includes('referer') || lower.includes('blocked')) {
    return new Error(
      `La clave Web de Firebase bloqueó la llamada desde escritorio. (${shortDetail})`
    );
  }
  if (lower.includes('app-check') || lower.includes('appcheck') || lower.includes('recaptcha') || lower.includes('401') || lower.includes('403')) {
    return new Error(
      `Firebase AI Logic rechazó App Check en este equipo (${shortDetail}). ` +
        'En Firebase Console (gratis en plan Spark) → App Check: vincula la clave reCAPTCHA Web a tu App Web y verifica en «APIs → Firebase AI Logic» si está en modo Sin aplicar (Unenforced) o agrega localhost en Google Cloud reCAPTCHA.'
    );
  }
  if (lower.includes('quota') || lower.includes('429') || lower.includes('resource_exhausted')) {
    return new Error('El Asesor IA alcanzó temporalmente el límite de consultas. Espera unos segundos e intenta de nuevo.');
  }
  if (lower.includes('timeout') || lower.includes('deadline-exceeded')) {
    return new Error('El Asesor IA tardó demasiado en responder. Intenta de nuevo o reduce el tamaño del archivo adjunto.');
  }
  if (lower.includes('network') || lower.includes('failed to fetch') || lower.includes('offline')) {
    return new Error('Sin conexión a internet para consultar al Asesor IA. Verifica tu red e intenta nuevamente.');
  }
  return new Error(raw || 'No se pudo obtener respuesta de Gemini IA.');
}

function tryRequireDirectAi() {
  const fb = getKalpeFirebase();
  if (!fb) {
    throw new Error('Firebase no está inicializado para ejecutar Asesoría IA.');
  }
  if (!fb.app.options.appId) {
    return null;
  }
  try {
    return getAI(fb.app, { backend: new GoogleAIBackend() });
  } catch {
    return null;
  }
}

function cleanJsonBlock(raw: string): string {
  const trimmed = raw.trim();
  if (trimmed.startsWith('```')) {
    return trimmed.replace(/^```(?:json)?/i, '').replace(/```$/, '').trim();
  }
  return trimmed;
}

function withTimeout<T>(promise: Promise<T>, ms: number): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    const timer = window.setTimeout(() => reject(new Error(`AI request timeout after ${ms}ms`)), ms);
    promise.then(
      (v) => {
        window.clearTimeout(timer);
        resolve(v);
      },
      (e) => {
        window.clearTimeout(timer);
        reject(e);
      }
    );
  });
}

async function runWithFallback<T>(
  runner: (spec: AiModelSpec) => Promise<T>,
  proxyFallback?: () => Promise<T>
): Promise<T> {
  let lastError: unknown;
  for (let idx = 0; idx < AI_MODELS.length; idx++) {
    const spec = AI_MODELS[idx];
    try {
      return await withTimeout(runner(spec), spec.timeoutMs);
    } catch (err) {
      lastError = err;
      if (proxyFallback && shouldFallbackToCloudProxy(err)) {
        try {
          return await proxyFallback();
        } catch (proxyErr) {
          const pCode = String((proxyErr as { code?: string })?.code || '').toLowerCase();
          const pMsg = (proxyErr instanceof Error ? proxyErr.message : String(proxyErr || '')).toLowerCase();
          if (pCode.includes('not-found') || pMsg.includes('not-found') || pMsg.includes('cors')) {
            throw formatAiError(err);
          }
          throw formatAiError(proxyErr);
        }
      }
      if (idx < AI_MODELS.length - 1 && isTransientAiFailure(err)) {
        continue;
      }
      break;
    }
  }
  throw formatAiError(lastError);
}

export async function prepareAttachedAiDocument(file: File): Promise<AttachedAiDocument> {
  const nameLower = file.name.toLowerCase();
  const isSpreadsheet =
    nameLower.endsWith('.xlsx') ||
    nameLower.endsWith('.xls') ||
    nameLower.endsWith('.csv');
  const isText =
    nameLower.endsWith('.txt') ||
    nameLower.endsWith('.json') ||
    nameLower.endsWith('.md');

  if (isSpreadsheet) {
    const buffer = await file.arrayBuffer();
    const wb = XLSX.read(buffer, { type: 'array' });
    const chunks: string[] = [];
    for (const sheetName of wb.SheetNames.slice(0, 8)) {
      const sheet = wb.Sheets[sheetName];
      const csv = XLSX.utils.sheet_to_csv(sheet);
      chunks.push(`=== HOJA: ${sheetName} ===\n${csv}`);
    }
    return {
      fileName: file.name,
      mimeType: file.type || 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      extractedText: chunks.join('\n\n').slice(0, 24000),
      sizeBytes: file.size,
    };
  }

  if (isText) {
    const text = await file.text();
    return {
      fileName: file.name,
      mimeType: file.type || 'text/plain',
      extractedText: text.slice(0, 24000),
      sizeBytes: file.size,
    };
  }

  // Binary multimodal (PDF, PNG, JPG, WEBP)
  const dataUrl = await new Promise<string>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ''));
    reader.onerror = () => reject(new Error('No se pudo leer el archivo adjunto.'));
    reader.readAsDataURL(file);
  });
  const commaIdx = dataUrl.indexOf(',');
  const base64Data = commaIdx >= 0 ? dataUrl.slice(commaIdx + 1) : dataUrl;
  const fallbackMime = nameLower.endsWith('.pdf')
    ? 'application/pdf'
    : nameLower.endsWith('.png')
      ? 'image/png'
      : 'image/jpeg';

  return {
    fileName: file.name,
    mimeType: file.type || fallbackMime,
    base64Data,
    sizeBytes: file.size,
  };
}

export async function streamExecutiveBriefing(input: {
  company: Company;
  products: Product[];
  pendingRequests: PurchaseRequest[];
  suppliers: Supplier[];
  vendorInvoices: VendorInvoice[];
  workers: Worker[];
  machineryAssets: MachineryAsset[];
  maintenanceTasks: MaintenanceTask[];
  specialServices: SpecialService[];
  salesOpportunities: SalesOpportunity[];
  bcvRate: number;
  mode: ExecutiveAiMode;
  energyLevel: UserEnergyLevel;
  customQuestion?: string;
  attachedDocument?: AttachedAiDocument | null;
  onChunk: (accumulatedText: string) => void;
}): Promise<string> {
  const ai = tryRequireDirectAi();
  const {
    company,
    products,
    pendingRequests,
    suppliers,
    vendorInvoices,
    workers,
    machineryAssets,
    maintenanceTasks,
    specialServices,
    salesOpportunities,
    bcvRate,
    mode,
    energyLevel,
    customQuestion,
    attachedDocument,
    onChunk,
  } = input;

  const totalInventoryUsd = products.reduce(
    (s, p) => s + p.currentStock * p.averageCostUsd,
    0
  );
  const criticalItems = products.filter((p) => p.currentStock <= p.minStock);
  const criticalList =
    criticalItems.length === 0
      ? 'Ninguno (todos sobre el mínimo)'
      : criticalItems
          .slice(0, 10)
          .map(
            (it) =>
              `- ${it.description} (${it.sku}): stock ${it.currentStock} ${it.uom} (mín ${it.minStock}), costo $${it.averageCostUsd.toFixed(2)}`
          )
          .join('\n');

  const pendingList =
    pendingRequests.length === 0
      ? 'Ninguna solicitud pendiente'
      : pendingRequests
          .slice(0, 6)
          .map(
            (it) =>
              `- ${it.requestCode}: ${it.title} ($${it.totalUsd.toFixed(2)}, urgencia ${it.urgency}, proveedor ${it.supplierName})`
          )
          .join('\n');

  const openInvoices = vendorInvoices.filter((i) => i.status !== 'PAGADA' && i.status !== 'ANULADA');
  const cxpPendingUsd = openInvoices.reduce(
    (s, i) => s + Math.max(0, i.netPayableUsd - i.paidUsd),
    0
  );
  const seniatRetainedUsd = vendorInvoices
    .filter((i) => i.status !== 'ANULADA')
    .reduce((s, i) => s + (i.withholdingUsd || 0), 0);
  const activeWorkers = workers.filter((w) => w.status === 'ACTIVO').length;
  const operationalMachines = machineryAssets.filter((m) => m.status === 'OPERATIVA').length;
  const repairMachines = machineryAssets.filter((m) => m.status === 'POR_REPARAR').length;
  const executedTasks = maintenanceTasks.filter((t) => t.status === 'EJECUTADA').length;
  const pendingTasks = maintenanceTasks.filter((t) => t.status === 'PENDIENTE').length;
  const maintPct =
    maintenanceTasks.length === 0
      ? 100
      : Math.round((executedTasks * 100) / maintenanceTasks.length);
  const activeSpecial = specialServices.filter(
    (s) => s.status !== 'FACTURADO' && s.status !== 'CANCELADO'
  );
  const specialBilled = specialServices.reduce((s, x) => s + (x.billedAmountUsd || 0), 0);
  const specialCost = specialServices.reduce((s, x) => s + (x.estimatedCostUsd || 0), 0);
  const activeSalesUsd = salesOpportunities
    .filter((o) => o.stage !== 'GANADO' && o.stage !== 'PERDIDO')
    .reduce((s, o) => s + (o.estimatedAmountUsd || 0), 0);

  const energyGuidance =
    energyLevel === 'AGUDO'
      ? 'Atacar decisiones estratégicas, negociaciones críticas y trabajo profundo'
      : energyLevel === 'ESTABLE'
        ? 'Avanzar tareas operativas clave, aprobaciones y seguimiento constante'
        : 'Ejecutar victorias rápidas de bajo desgaste (<10 min) y delegar el resto';

  const modeDirective =
    mode === 'INTEGRAL_3_EN_1'
      ? `MODO ACTIVO: INTEGRAL 3-EN-1 (CEO Crítico + Enfoque de Energía + Ideas Frescas).
Entrega un informe ejecutivo potente y escaneable en 3 bloques claros:
1) VEREDICTO CEO CRÍTICO (veredicto brutal de 1 línea + principales fugas/riesgos reales + contrapropuesta accionable)
2) ENFOQUE DE ENERGÍA (Nivel actual del usuario: ${energyLevel} — ${energyGuidance}): HACER AHORA, VICTORIA RÁPIDA (<10 min) y GUARDAR/DELEGAR.
3) 3 IDEAS FRESCAS DE ALTO IMPACTO: 🔥 Postura Contraria, ✅ Playbook Práctico y 🎯 Lo que Nadie Ve.`
      : mode === 'CEO_CRITICO'
        ? `MODO ACTIVO: CEO ESTRATÉGICO CRÍTICO.
Aplica estrictamente las 5 secciones obligatorias:
1. Veredicto Ejecutivo
2. Realidad de Mercado y Viabilidad Técnica/Legal (Venezuela, BCV, SENIAT, LOPCYMAT)
3. El Diagnóstico Crítico (Por qué no estoy de acuerdo / fugas reales)
4. La Ruta al Fracaso (Proyección de riesgo si no se corrige)
5. La Contrapropuesta del CEO (plan concreto y rentable)`
        : mode === 'ENFOQUE_ENERGIA'
          ? `MODO ACTIVO: ENFOQUE DE ENERGÍA (Focus My Energy).
Estado actual de energía del usuario: ${energyLevel} (${energyGuidance}).
Clasifica los pendientes reales del ERP arriba en 🔴 Trabajo Profundo, 🟡 Trabajo Estable y 🟢 Bajo Desgaste, y responde estrictamente con:
• HACER AHORA (1 tarea prioritaria acorde a su energía + paso inicial de 10-15 min)
• VICTORIA RÁPIDA (1 acción real de <10 min)
• GUARDAR PARA DESPUÉS (qué posponer o delegar hoy)`
          : `MODO ACTIVO: GENERADOR DE IDEAS FRESCAS (5 Lentes Estratégicos).
Genera exactamente 5 ángulos distintos, no solapados y basados solo en los datos reales del negocio (sin inventar estadísticas):
1. 🔥 Postura Contraria
2. 📖 Historia Real (escenario de operación/clientes)
3. 📊 Datos y Evidencia (usando las cifras reales del ERP)
4. ✅ Playbook Práctico (pasos ejecutables esta semana)
5. 🎯 Lo que Nadie Ve (oportunidad oculta de margen o eficiencia)`;

  const userPromptSection = customQuestion?.trim()
    ? `\nPREGUNTA / TEMA ESPECÍFICO DEL DIRECTIVO:\n${customQuestion.trim()}\n`
    : '';

  const textDocSection =
    attachedDocument?.extractedText?.trim()
      ? `\nDOCUMENTO ADJUNTO PARA AUDITORÍA COMPLETA (${attachedDocument.fileName}):\n${attachedDocument.extractedText.slice(0, 18000)}\n`
      : attachedDocument
        ? `\nSE ADJUNTÓ EL ARCHIVO MULTIMODAL '${attachedDocument.fileName}' (${attachedDocument.mimeType}). Audítalo por completo e intégralo en tu veredicto.\n`
        : '';

  const fullPromptText = `${modeDirective}${userPromptSection}
DATOS REALES EN VIVO DE LA EMPRESA ${company.name} (RIF ${company.rif}):
- Tasa BCV: Bs. ${bcvRate.toFixed(2)} / USD | Agente retención IVA: ${company.withholdingAgent ? `SÍ (${company.withholdingPercent}%)` : 'NO'}
- Inventario: ${products.length} ítems | Valor $${totalInventoryUsd.toFixed(2)} (Bs. ${(totalInventoryUsd * bcvRate).toFixed(2)}) | Bajo mínimo: ${criticalItems.length}
- Proveedores: ${suppliers.length} (${suppliers.filter((s) => s.logisticsMode === 'DELIVERY_GRATIS').length} Delivery Gratis)
- Compras pendientes por aprobar: ${pendingRequests.length}
- CxP abiertas: ${openInvoices.length} facturas | Saldo $${cxpPendingUsd.toFixed(2)} | Retenciones IVA SENIAT: $${seniatRetainedUsd.toFixed(2)}
- Personal EPP activo: ${activeWorkers} trabajadores
- Maquinarias: ${operationalMachines}/${machineryAssets.length} operativas, ${repairMachines} por reparar | Mantenimiento preventivo: ${maintPct}% (${executedTasks} ejecutadas, ${pendingTasks} pendientes)
- Servicios Especiales activos: ${activeSpecial.length} | Facturación acumulada $${specialBilled.toFixed(2)} vs Costo est. $${specialCost.toFixed(2)}
- Pipeline de Ventas abierto: $${activeSalesUsd.toFixed(2)} (${salesOpportunities.length} oportunidades)

Productos críticos bajo mínimo:
${criticalList}

Solicitudes de compra pendientes:
${pendingList}${textDocSection}`;

  const parts: Array<string | Part> = [];
  if (attachedDocument?.base64Data && attachedDocument.mimeType) {
    parts.push({
      inlineData: {
        data: attachedDocument.base64Data,
        mimeType: attachedDocument.mimeType,
      },
    });
  }
  parts.push(fullPromptText);

  const proxyExec = async (): Promise<string> => {
    const text = await callKalpeAiProxy({
      model: 'gemini-2.5-flash',
      systemInstruction: EXECUTIVE_SYSTEM_PROMPT,
      parts,
      maxOutputTokens: 6144,
    });
    onChunk(text);
    return text;
  };

  if (!ai) {
    try {
      return await proxyExec();
    } catch (err) {
      throw formatAiError(err);
    }
  }

  return runWithFallback(async (spec) => {
    const model = getGenerativeModel(ai, {
      model: spec.model,
      systemInstruction: EXECUTIVE_SYSTEM_PROMPT,
      generationConfig: buildGenerationConfig(spec, { maxOutputTokens: 6144 }),
    });
    const streamRes = await model.generateContentStream(parts);
    let accumulated = '';
    for await (const chunk of streamRes.stream) {
      const delta = chunk.text();
      if (delta) {
        accumulated += delta;
        onChunk(accumulated);
      }
    }
    if (!accumulated.trim()) {
      throw new Error('El Asesor IA no devolvió texto. Intenta nuevamente.');
    }
    return accumulated;
  }, proxyExec);
}

export async function analyzePurchaseRequestWithAi(input: {
  company: Company;
  request: PurchaseRequest;
  suppliers: Supplier[];
  products: Product[];
  bcvRate: number;
}): Promise<AiPurchaseDecision> {
  const ai = tryRequireDirectAi();
  const { company, request, suppliers, products, bcvRate } = input;
  const prodById = new Map(products.map((p) => [p.id, p]));

  const itemsText = request.items
    .map((item) => {
      const p = prodById.get(item.productId) || products.find((x) => x.sku === item.sku);
      return `- ${item.sku} | ${item.description} | Pedir: ${item.quantity} ${item.uom} @ $${item.unitCostUsd.toFixed(2)} | Stock actual: ${p?.currentStock ?? 0} / Mínimo: ${p?.minStock ?? 0}`;
    })
    .join('\n');

  const suppliersText =
    suppliers.length === 0
      ? 'No hay proveedores registrados.'
      : suppliers
          .map(
            (sup) =>
              `- ${sup.name} | Pago: ${sup.paymentTerms} | Logística: ${sup.logisticsMode} | Mínimo Delivery: $${sup.minOrderUsd} | Flete fijo: $${sup.fixedFreightUsd} | Corredor: ${sup.corridor} (${sup.distanceKm} km, ${sup.travelMinutes} min) | Precios inc. IVA: ${sup.pricesIncludeIva}`
          )
          .join('\n');

  const prompt = `Evalúa esta solicitud de compra para aprobación gerencial:
Empresa: ${company.name} (RIF ${company.rif})
Agente de Retención IVA SENIAT: ${company.withholdingAgent ? `SÍ (${company.withholdingPercent}%)` : 'NO'}
Tasa BCV: Bs. ${bcvRate.toFixed(2)} / USD

Solicitud: ${request.requestCode} — ${request.title}
Urgencia: ${request.urgency}
Proveedor preseleccionado: ${request.supplierName}
Justificación: ${request.justification}
Subtotal: $${request.subtotalUsd.toFixed(2)} | IVA: $${request.ivaUsd.toFixed(2)} | Retención IVA: $${request.withholdingUsd.toFixed(2)} | Neto a pagar: $${request.totalUsd.toFixed(2)}

Ítems solicitados:
${itemsText}

Proveedores disponibles en el directorio:
${suppliersText}

Responde ÚNICAMENTE con un objeto JSON válido con esta estructura exacta:
{
  "recommendedAction": "APROBAR" | "REVISAR_PROVEEDOR" | "AJUSTAR_CANTIDAD" | "RECHAZAR",
  "recommendedSupplierName": "string",
  "decisionScore": number (0 a 100),
  "executiveSummary": "string (máx 3 oraciones)",
  "logisticsNotes": "string",
  "riskAlerts": ["string"]
}`;

  const proxyPurchase = () =>
    callKalpeAiProxy({
      model: 'gemini-2.5-flash',
      systemInstruction: PROCUREMENT_SYSTEM_PROMPT,
      parts: prompt,
      responseMimeType: 'application/json',
      maxOutputTokens: 4096,
    });

  const rawJson = ai
    ? await runWithFallback(async (spec) => {
        const model = getGenerativeModel(ai, {
          model: spec.model,
          systemInstruction: PROCUREMENT_SYSTEM_PROMPT,
          generationConfig: buildGenerationConfig(spec, {
            responseMimeType: 'application/json',
            maxOutputTokens: 4096,
          }),
        });
        const res = await model.generateContent(prompt);
        return res.response.text();
      }, proxyPurchase)
    : await proxyPurchase().catch((err) => {
        throw formatAiError(err);
      });

  const parsed = JSON.parse(cleanJsonBlock(rawJson)) as Partial<AiPurchaseDecision>;
  return {
    recommendedAction: parsed.recommendedAction || 'APROBAR',
    recommendedSupplierName: parsed.recommendedSupplierName || request.supplierName,
    decisionScore: Math.max(0, Math.min(100, Math.round(Number(parsed.decisionScore ?? 80)))),
    executiveSummary: parsed.executiveSummary || 'Solicitud evaluada.',
    logisticsNotes: parsed.logisticsNotes || '',
    riskAlerts: Array.isArray(parsed.riskAlerts) ? parsed.riskAlerts.filter(Boolean) : [],
  };
}

export async function optimizeQuoteWithAi(input: {
  company: Company;
  lines: QuoteDraftItemPayload[];
  allPrices: SupplierPriceEntry[];
  suppliers: Supplier[];
  bcvRate: number;
}): Promise<AiQuoteOptimization> {
  const ai = tryRequireDirectAi();
  const { company, lines, allPrices, suppliers, bcvRate } = input;
  const supMap = new Map(suppliers.map((s) => [s.id, s]));

  const linesSummary = lines
    .slice(0, 35)
    .map((line) => {
      const alts = allPrices
        .filter((p) => p.productSku.toUpperCase() === line.sku.toUpperCase())
        .sort((a, b) => a.unitPriceUsd - b.unitPriceUsd)
        .slice(0, 4)
        .map((p) => `${p.supplierName}: $${p.unitPriceUsd.toFixed(2)}${p.includesIva ? ' (inc IVA)' : ' (+IVA)'}`)
        .join(', ');
      return `- ${line.description} (${line.sku}) x ${line.quantity} ${line.uom} -> ${line.selectedSupplierName || 'Sin asignar'} @ $${line.unitBasePriceUsd.toFixed(2)} | Ofertas: ${alts || 'Solo costo maestro'}`;
    })
    .join('\n');

  const totalsBySup = new Map<string, number>();
  for (const l of lines) {
    if (!l.selectedSupplierId) continue;
    totalsBySup.set(
      l.selectedSupplierId,
      (totalsBySup.get(l.selectedSupplierId) || 0) + l.quantity * l.unitBasePriceUsd
    );
  }
  const corridorSummary = Array.from(totalsBySup.entries())
    .map(([sid, sub]) => {
      const sup = supMap.get(sid);
      if (!sup) return `- ${sid}: Subtotal $${sub.toFixed(2)}`;
      const meetsFree = sup.logisticsMode === 'DELIVERY_GRATIS' && sub >= (sup.minOrderUsd || 0);
      const missing = Math.max(0, (sup.minOrderUsd || 0) - sub);
      return `- ${sup.name} [Corredor: ${sup.corridor || 'N/A'}, ${sup.distanceKm || 0}km] | Subtotal: $${sub.toFixed(2)} | Min Delivery: $${sup.minOrderUsd} (${meetsFree ? 'DELIVERY GRATIS' : `Faltan $${missing.toFixed(2)}`}) | Flete fijo: $${sup.fixedFreightUsd}`;
    })
    .join('\n');

  const prompt = `Optimiza esta cotización multi-proveedor para ${company.name} (RIF ${company.rif}):
- Retención IVA SENIAT: ${company.withholdingAgent ? `Agente ${company.withholdingPercent}%` : 'No Agente'}
- Tasa BCV: Bs. ${bcvRate.toFixed(2)} / USD

Distribución actual por proveedor y corredor:
${corridorSummary || 'Sin asignaciones'}

Detalle de líneas:
${linesSummary}

Responde ÚNICAMENTE en JSON válido:
{
  "executiveSummary": "string (máx 3 oraciones)",
  "estimatedSavingsUsd": number,
  "consolidationTips": ["string"],
  "logisticsWarnings": ["string"]
}`;

  const proxyQuote = () =>
    callKalpeAiProxy({
      model: 'gemini-2.5-flash',
      systemInstruction: PROCUREMENT_SYSTEM_PROMPT,
      parts: prompt,
      responseMimeType: 'application/json',
      maxOutputTokens: 4096,
    });

  const rawJson = ai
    ? await runWithFallback(async (spec) => {
        const model = getGenerativeModel(ai, {
          model: spec.model,
          systemInstruction: PROCUREMENT_SYSTEM_PROMPT,
          generationConfig: buildGenerationConfig(spec, {
            responseMimeType: 'application/json',
            maxOutputTokens: 4096,
          }),
        });
        const res = await model.generateContent(prompt);
        return res.response.text();
      }, proxyQuote)
    : await proxyQuote().catch((err) => {
        throw formatAiError(err);
      });

  const parsed = JSON.parse(cleanJsonBlock(rawJson)) as Partial<AiQuoteOptimization>;
  return {
    executiveSummary: parsed.executiveSummary || 'Cotización analizada.',
    estimatedSavingsUsd: Math.max(0, Number(parsed.estimatedSavingsUsd ?? 0)),
    consolidationTips: Array.isArray(parsed.consolidationTips) ? parsed.consolidationTips.filter(Boolean) : [],
    logisticsWarnings: Array.isArray(parsed.logisticsWarnings) ? parsed.logisticsWarnings.filter(Boolean) : [],
  };
}

export async function extractImportRowsWithAi(input: {
  entityType: ImportEntityType;
  document: AttachedAiDocument;
  existingHints: string[];
}): Promise<AiExtractedImportResult> {
  const ai = tryRequireDirectAi();
  const { entityType, document, existingHints } = input;

  const mappingGuide: Record<ImportEntityType, string> = {
    PRODUCTS:
      'PRODUCTS: code=SKU (genera corto único si falta), name=Descripción, category=Rubro, uom=UND/GAL/KG/PAR, amount=Costo USD, stockQty=Stock actual, minQty=Stock mínimo, ivaPercent=16 o 0, extra1=Especificaciones',
    SUPPLIER_PRICES:
      'SUPPLIER_PRICES: code=SKU producto, name=Descripción producto, extra1=Nombre proveedor, amount=Precio USD, includesIva=true/false, uom=Presentación, extra2=Notas',
    SUPPLIERS:
      'SUPPLIERS: name=Razón social proveedor, code=RIF, uom=Condición pago, includesIva=true/false, amount=Mínimo delivery USD, category=Corredor vial, stockQty=Flete USD, minQty=Distancia Km, extra1=Teléfono, extra2=Dirección, extra3=Maps URL',
    CLIENT_DOTATIONS:
      'CLIENT_DOTATIONS: code=Nombre Cliente/Sede, secondaryCode=SKU producto, name=Descripción insumo, amount=Cantidad mensual, category=MENSUAL/QUINCENAL/TRIMESTRAL',
    WORKERS:
      'WORKERS: code=Cédula, name=Nombre completo, category=Cargo, uom=Sede/Centro, extra1=Empresa/Fecha ingreso, extra2=ACTIVO/RETIRADO, secondaryCode=Talla camisa, extra3=Talla pantalón|botas',
    MACHINERY:
      'MACHINERY: code=Código actual, secondaryCode=Código anterior, category=Tipo/Servicio, name=Descripción equipo, uom=Modelo, stockQty=Cantidad, extra1=Ubicación actual, extra2=OPERATIVA/POR_REPARAR/SIN_REPARACION, extra3=Observaciones',
  };

  const docTextSection = document.extractedText?.trim()
    ? `\nCONTENIDO EXTRAÍDO (${document.fileName}):\n${document.extractedText.slice(0, 20000)}\n`
    : `\nArchivo adjunto '${document.fileName}' (${document.mimeType}). Lee todas las tablas, páginas y precios visibles.\n`;

  const prompt = `Extrae todos los registros válidos del archivo para importarlos como ${entityType}. No inventes filas ni precios.
Reglas de campos: ${mappingGuide[entityType]}
Registros ya existentes (referencia): ${existingHints.slice(0, 35).join(' | ') || 'Ninguno'}
${docTextSection}
Responde ÚNICAMENTE con JSON válido:
{
  "summary": "string (1-2 oraciones)",
  "warnings": ["string"],
  "rows": [
    {
      "code": "",
      "secondaryCode": "",
      "name": "",
      "category": "",
      "uom": "",
      "amount": 0,
      "stockQty": 0,
      "minQty": 0,
      "ivaPercent": 16,
      "includesIva": false,
      "extra1": "",
      "extra2": "",
      "extra3": ""
    }
  ]
}`;

  const parts: Array<string | Part> = [];
  if (document.base64Data && document.mimeType) {
    parts.push({
      inlineData: { data: document.base64Data, mimeType: document.mimeType },
    });
  }
  parts.push(prompt);

  const extractorSystem =
    'Eres el Extractor Inteligente de Datos ERP de Kalpe. Conviertes documentos PDF, imágenes, listas de precios o hojas Excel en filas JSON limpias sin inventar información.';
  const proxyExtract = () =>
    callKalpeAiProxy({
      model: 'gemini-2.5-flash',
      systemInstruction: extractorSystem,
      parts,
      responseMimeType: 'application/json',
      maxOutputTokens: 8192,
    });

  const rawJson = ai
    ? await runWithFallback(async (spec) => {
        const model = getGenerativeModel(ai, {
          model: spec.model,
          systemInstruction: extractorSystem,
          generationConfig: buildGenerationConfig(spec, {
            responseMimeType: 'application/json',
            maxOutputTokens: 8192,
          }),
        });
        const res = await model.generateContent(parts);
        return res.response.text();
      }, proxyExtract)
    : await proxyExtract().catch((err) => {
        throw formatAiError(err);
      });

  const parsed = JSON.parse(cleanJsonBlock(rawJson)) as Partial<AiExtractedImportResult>;
  const rows = Array.isArray(parsed.rows)
    ? parsed.rows.map((r) => ({
        code: String(r.code || '').trim(),
        secondaryCode: String(r.secondaryCode || '').trim(),
        name: String(r.name || '').trim(),
        category: String(r.category || '').trim(),
        uom: String(r.uom || '').trim(),
        amount: Number.isFinite(Number(r.amount)) ? Number(r.amount) : 0,
        stockQty: Number.isFinite(Number(r.stockQty)) ? Number(r.stockQty) : 0,
        minQty: Number.isFinite(Number(r.minQty)) ? Number(r.minQty) : 0,
        ivaPercent: Number.isFinite(Number(r.ivaPercent)) ? Number(r.ivaPercent) : 16,
        includesIva: Boolean(r.includesIva),
        extra1: String(r.extra1 || '').trim(),
        extra2: String(r.extra2 || '').trim(),
        extra3: String(r.extra3 || '').trim(),
      }))
    : [];

  return {
    summary: parsed.summary || `Se extrajeron ${rows.length} registros.`,
    warnings: Array.isArray(parsed.warnings) ? parsed.warnings.filter(Boolean) : [],
    rows,
  };
}
