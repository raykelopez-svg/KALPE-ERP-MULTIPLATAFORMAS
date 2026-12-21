import React, { useEffect, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { Eye, FileText, RotateCcw, Save } from 'lucide-react';
import {
  NOTE_TEMPLATE_TYPES,
  type Company,
  type ErpRole,
  type ErpSnapshot,
  type NoteTemplateConfig,
  type NoteTemplateType,
} from '../../lib/types';
import { saveNoteTemplateConfig } from '../../lib/erpService';
import { previewNoteTemplateSample } from '../../lib/formatters';
import { CompanyLogoBadge, Field, SectionHeader, inputCls } from '../UiPrimitives';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

const PDF_COLOR_PRESETS = [
  { label: 'Marina / Esmeralda', primary: '#1B365D', accent: '#0F766E' },
  { label: 'Grafito / Ámbar', primary: '#1F2937', accent: '#D97706' },
  { label: 'Vino / Azul', primary: '#7F1D1D', accent: '#1D4ED8' },
  { label: 'Bosque / Teal', primary: '#14532D', accent: '#0D9488' },
];

function buildDefaultTemplate(
  company: Company | null,
  type: NoteTemplateType,
  userId: string
): NoteTemplateConfig {
  const meta = NOTE_TEMPLATE_TYPES.find((t) => t.code === type) || NOTE_TEMPLATE_TYPES[0];
  return {
    id: `${company?.id || ''}_${type}`,
    userId,
    companyId: company?.id || '',
    templateType: type,
    customTitle: meta.defaultTitle,
    customSubtitle: company?.name || 'Kalpe ERP',
    headerNote: company?.pdfHeaderNote || '',
    introText:
      type === 'NOTA_ENTREGA' || type === 'NOTA_RETORNO'
        ? company?.pdfDeliveryIntro || ''
        : type === 'MAQUINARIA_TR_RT'
        ? company?.pdfMachineryIntro || ''
        : '',
    legalClause: '',
    footerNote: company?.pdfFooterNote || 'Documento generado electrónicamente desde Kalpe ERP',
    signatureLeftLabel: 'Emitido / Despachado por',
    signatureCenterLabel: 'Autorizado / Transporte',
    signatureRightLabel: 'Recibido Conforme',
    logoPosition: 'LEFT',
    logoScale: 1,
    fontScale: 1,
    primaryColorHex: '#1B365D',
    accentColorHex: '#0F766E',
    showPrices: type !== 'ACTA_EPP' && type !== 'CRONOGRAMA_MAQUINARIA' && type !== 'CRONOGRAMA_OPERACIONES',
    showCodes: true,
    showSignatures: true,
  };
}

export const NoteTemplateStudioModule: React.FC<Props> = ({ db, user, role, snapshot, onNotify }) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const wsId = snapshot.workspace?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [selectedType, setSelectedType] = useState<NoteTemplateType>('NOTA_ENTREGA');
  const [form, setForm] = useState<NoteTemplateConfig>(() => buildDefaultTemplate(company, 'NOTA_ENTREGA', user.uid));
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    const existing = snapshot.noteTemplates.find((t) => t.companyId === cid && t.templateType === selectedType);
    if (existing) {
      setForm({ ...buildDefaultTemplate(company, selectedType, user.uid), ...existing });
    } else {
      setForm(buildDefaultTemplate(company, selectedType, user.uid));
    }
  }, [snapshot.noteTemplates, cid, selectedType, company, user.uid]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      await saveNoteTemplateConfig(db, wsId, user, role, { ...form, companyId: cid, templateType: selectedType });
      onNotify(`Plantilla ${selectedType} guardada y aplicada a PDFs.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando plantilla', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div data-tour-id="note_template_studio_screen" className="space-y-4">
      <SectionHeader
        title="Editor de Plantillas y Formatos PDF"
        subtitle={`Personaliza los 12 documentos PDF oficiales de ${company?.name || ''}: títulos, logos, colores, cláusulas y firmas`}
        actions={
          <>
            <button
              type="button"
              onClick={() => setForm(buildDefaultTemplate(company, selectedType, user.uid))}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
            >
              <RotateCcw className="h-3.5 w-3.5" /> Restablecer
            </button>
            <button
              type="button"
              onClick={() => previewNoteTemplateSample(form, company, bcvRate)}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/50 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary"
            >
              <Eye className="h-3.5 w-3.5" /> Vista Previa Imprimible
            </button>
          </>
        }
      />

      <div className="grid gap-4 lg:grid-cols-12">
        {/* Selector de los 12 formatos de la APK */}
        <div className="space-y-1.5 rounded-2xl border border-kalpe-border bg-kalpe-surface p-3 lg:col-span-4">
          <div className="px-2 pb-1 text-[11px] font-extrabold uppercase tracking-wider text-kalpe-inkMuted">
            12 Formatos Oficiales
          </div>
          {NOTE_TEMPLATE_TYPES.map((tpl) => {
            const isCustomized = snapshot.noteTemplates.some((t) => t.companyId === cid && t.templateType === tpl.code);
            const active = selectedType === tpl.code;
            return (
              <button
                key={tpl.code}
                type="button"
                onClick={() => setSelectedType(tpl.code)}
                className={`flex w-full items-center justify-between rounded-xl px-3 py-2 text-left text-xs transition ${
                  active ? 'bg-kalpe-primary font-bold text-kalpe-primaryInk' : 'hover:bg-kalpe-surfaceAlt'
                }`}
              >
                <span className="flex items-center gap-2">
                  <FileText className="h-3.5 w-3.5 shrink-0" />
                  <span>{tpl.label}</span>
                </span>
                {isCustomized && (
                  <span className={`rounded-full px-2 py-0.5 text-[9px] font-bold ${active ? 'bg-white/20 text-white' : 'bg-kalpe-emerald/15 text-kalpe-emerald'}`}>
                    EDITADO
                  </span>
                )}
              </button>
            );
          })}
        </div>

        {/* Editor y Mini-Preview */}
        <form onSubmit={handleSave} className="space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-5 lg:col-span-8">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Título del Documento *">
              <input required value={form.customTitle} onChange={(e) => setForm({ ...form, customTitle: e.target.value })} className={inputCls} />
            </Field>
            <Field label="Subtítulo / Referencia">
              <input value={form.customSubtitle} onChange={(e) => setForm({ ...form, customSubtitle: e.target.value })} className={inputCls} />
            </Field>
          </div>

          <Field label="Nota de Encabezado (bajo RIF)">
            <input value={form.headerNote} onChange={(e) => setForm({ ...form, headerNote: e.target.value })} className={inputCls} />
          </Field>

          <Field label="Texto Introductorio / Descripción del Formato">
            <textarea rows={2} value={form.introText} onChange={(e) => setForm({ ...form, introText: e.target.value })} className={inputCls} />
          </Field>

          <Field label="Cláusula Legal / Condiciones (LOPCYMAT, Garantía, etc.)">
            <textarea rows={2} value={form.legalClause} onChange={(e) => setForm({ ...form, legalClause: e.target.value })} className={inputCls} />
          </Field>

          <Field label="Pie de Página">
            <input value={form.footerNote} onChange={(e) => setForm({ ...form, footerNote: e.target.value })} className={inputCls} />
          </Field>

          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Firma Izquierda"><input value={form.signatureLeftLabel} onChange={(e) => setForm({ ...form, signatureLeftLabel: e.target.value })} className={inputCls} /></Field>
            <Field label="Firma Centro"><input value={form.signatureCenterLabel} onChange={(e) => setForm({ ...form, signatureCenterLabel: e.target.value })} className={inputCls} /></Field>
            <Field label="Firma Derecha"><input value={form.signatureRightLabel} onChange={(e) => setForm({ ...form, signatureRightLabel: e.target.value })} className={inputCls} /></Field>
          </div>

          <div className="space-y-1.5">
            <span className="block text-[11px] font-semibold text-kalpe-inkMuted">Paletas Corporativas Rápidas</span>
            <div className="flex flex-wrap gap-2">
              {PDF_COLOR_PRESETS.map((preset) => (
                <button
                  key={preset.label}
                  type="button"
                  onClick={() => setForm({ ...form, primaryColorHex: preset.primary, accentColorHex: preset.accent })}
                  className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 px-2.5 py-1.5 text-[11px] font-semibold hover:border-kalpe-primary"
                >
                  <span className="h-3 w-3 rounded-full" style={{ backgroundColor: preset.primary }} />
                  <span className="h-3 w-3 rounded-full" style={{ backgroundColor: preset.accent }} />
                  <span>{preset.label}</span>
                </button>
              ))}
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-5">
            <Field label="Posición Logo">
              <select value={form.logoPosition} onChange={(e) => setForm({ ...form, logoPosition: e.target.value as NoteTemplateConfig['logoPosition'] })} className={inputCls}>
                <option value="LEFT">Izquierda</option>
                <option value="CENTER">Centro</option>
                <option value="RIGHT">Derecha</option>
              </select>
            </Field>
            <Field label={`Escala Logo (${form.logoScale.toFixed(1)}x)`}>
              <input type="range" min="0.5" max="2.0" step="0.1" value={form.logoScale} onChange={(e) => setForm({ ...form, logoScale: parseFloat(e.target.value) })} className="w-full accent-kalpe-primary" />
            </Field>
            <Field label={`Escala Fuente (${form.fontScale.toFixed(1)}x)`}>
              <input type="range" min="0.7" max="1.5" step="0.1" value={form.fontScale} onChange={(e) => setForm({ ...form, fontScale: parseFloat(e.target.value) })} className="w-full accent-kalpe-primary" />
            </Field>
            <Field label="Color Primario">
              <div className="flex items-center gap-1.5">
                <input type="color" value={form.primaryColorHex} onChange={(e) => setForm({ ...form, primaryColorHex: e.target.value })} className="h-9 w-10 cursor-pointer rounded border border-kalpe-border" />
                <input value={form.primaryColorHex} onChange={(e) => setForm({ ...form, primaryColorHex: e.target.value })} className={inputCls} />
              </div>
            </Field>
            <Field label="Color Acento">
              <div className="flex items-center gap-1.5">
                <input type="color" value={form.accentColorHex} onChange={(e) => setForm({ ...form, accentColorHex: e.target.value })} className="h-9 w-10 cursor-pointer rounded border border-kalpe-border" />
                <input value={form.accentColorHex} onChange={(e) => setForm({ ...form, accentColorHex: e.target.value })} className={inputCls} />
              </div>
            </Field>
          </div>

          <div className="flex flex-wrap gap-4 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3 text-xs font-semibold">
            <label className="flex items-center gap-2"><input type="checkbox" checked={form.showCodes} onChange={(e) => setForm({ ...form, showCodes: e.target.checked })} /> Mostrar Códigos / SKU</label>
            <label className="flex items-center gap-2"><input type="checkbox" checked={form.showPrices} onChange={(e) => setForm({ ...form, showPrices: e.target.checked })} /> Mostrar Precios y Totales</label>
            <label className="flex items-center gap-2"><input type="checkbox" checked={form.showSignatures} onChange={(e) => setForm({ ...form, showSignatures: e.target.checked })} /> Mostrar Caja de 3 Firmas</label>
          </div>

          {/* Vista previa visual rápida con Logo Corporativo real */}
          <div
            className="rounded-xl border border-kalpe-border bg-white p-4 text-slate-900 shadow-sm"
            style={{ fontSize: `${Math.round(11 * form.fontScale)}px` }}
          >
            <div
              className="flex items-start justify-between gap-3 pb-2"
              style={{
                borderBottom: `3px solid ${form.primaryColorHex}`,
                flexDirection: form.logoPosition === 'RIGHT' ? 'row-reverse' : form.logoPosition === 'CENTER' ? 'column' : 'row',
                alignItems: form.logoPosition === 'CENTER' ? 'center' : 'flex-start',
              }}
            >
              <div className={`flex items-center gap-2.5 ${form.logoPosition === 'CENTER' ? 'flex-col text-center' : ''}`}>
                <CompanyLogoBadge company={company} size={Math.max(24, Math.min(64, Math.round(36 * form.logoScale)))} />
                <div>
                  <div className="font-extrabold" style={{ color: form.primaryColorHex, fontSize: `${Math.round(14 * form.fontScale)}px` }}>{company?.name || 'Kalpe ERP'}</div>
                  <div className="text-[10px] text-slate-500">RIF: {company?.rif || 'J-00000000-0'}</div>
                  {form.headerNote && <div className="text-[10px] font-bold" style={{ color: form.accentColorHex }}>{form.headerNote}</div>}
                </div>
              </div>
              <div className={form.logoPosition === 'CENTER' ? 'text-center' : form.logoPosition === 'RIGHT' ? 'text-left' : 'text-right'}>
                <div className="font-extrabold uppercase" style={{ color: form.primaryColorHex }}>{form.customTitle}</div>
                {form.customSubtitle && <div className="text-[10px] text-slate-500">{form.customSubtitle}</div>}
                {form.showCodes && <div className="font-mono text-xs font-bold">DOC-00001</div>}
              </div>
            </div>
            {form.introText && <p className="mt-2 text-[10px] text-slate-600">{form.introText}</p>}

            {/* Tabla de muestra dinámica que responde a showCodes / showPrices */}
            <div className="mt-2.5 overflow-hidden rounded-lg border border-slate-200">
              <table className="w-full border-collapse text-left text-[10px]">
                <thead>
                  <tr style={{ backgroundColor: form.primaryColorHex, color: '#ffffff' }}>
                    {form.showCodes && <th className="px-2 py-1">Código</th>}
                    <th className="px-2 py-1">Descripción</th>
                    <th className="px-2 py-1 text-right">Cant.</th>
                    {form.showPrices && <th className="px-2 py-1 text-right">Total USD</th>}
                  </tr>
                </thead>
                <tbody>
                  <tr className="border-t border-slate-200">
                    {form.showCodes && <td className="px-2 py-1 font-mono">SKU-001</td>}
                    <td className="px-2 py-1">Ítem / Servicio de ejemplo oficial</td>
                    <td className="px-2 py-1 text-right font-mono">2 UND</td>
                    {form.showPrices && <td className="px-2 py-1 text-right font-mono font-bold">$25.00</td>}
                  </tr>
                </tbody>
              </table>
            </div>

            {form.legalClause && <div className="mt-2 rounded bg-slate-50 p-2 text-[10px] text-slate-600" style={{ borderLeft: `3px solid ${form.accentColorHex}` }}>{form.legalClause}</div>}
            {form.showSignatures && (
              <div className="mt-5 grid grid-cols-3 gap-3 text-center text-[9px] text-slate-600">
                <div className="border-t border-slate-400 pt-1 font-bold">{form.signatureLeftLabel}</div>
                <div className="border-t border-slate-400 pt-1 font-bold">{form.signatureCenterLabel}</div>
                <div className="border-t border-slate-400 pt-1 font-bold">{form.signatureRightLabel}</div>
              </div>
            )}
            {form.footerNote && <div className="mt-3 border-t border-slate-200 pt-1.5 text-center text-[9px] text-slate-400">{form.footerNote}</div>}
          </div>

          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => previewNoteTemplateSample(form, company, bcvRate)}
              className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-bold"
            >
              Probar PDF Real
            </button>
            <button type="submit" disabled={busy} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-bold text-kalpe-primaryInk">
              <Save className="h-3.5 w-3.5" /> {busy ? 'Guardando...' : 'Guardar Plantilla'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
