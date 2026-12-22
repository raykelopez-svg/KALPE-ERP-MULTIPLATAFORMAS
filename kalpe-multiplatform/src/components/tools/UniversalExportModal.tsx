import React, { useMemo, useState } from 'react';
import { Download, FileSpreadsheet, Printer, Table2, X } from 'lucide-react';
import * as XLSX from 'xlsx';
import type { Company } from '../../lib/types';
import { exportRowsToCsv, printHtmlDocument, resolveCompanyLogoSrc, saveBinaryFile } from '../../lib/formatters';

export interface UniversalExportDataset {
  id: string;
  label: string;
  headers: string[];
  rows: (string | number)[][];
}

interface Props {
  open: boolean;
  title: string;
  subtitle?: string;
  company?: Company | null;
  fileBaseName: string;
  headers?: string[];
  rows?: (string | number)[][];
  datasets?: UniversalExportDataset[];
  multiSheets?: Array<{ name: string; headers: string[]; rows: (string | number)[][] }>;
  onClose: () => void;
  onNotify?: (msg: string, tone?: 'success' | 'error') => void;
}

function escapeHtmlSafe(val: string): string {
  return val
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function sanitizeFile(name: string): string {
  return name.replace(/[^a-zA-Z0-9_-]+/g, '_').replace(/_+/g, '_').replace(/^_|_$/g, '');
}

export const UniversalExportModal: React.FC<Props> = ({
  open,
  title,
  subtitle,
  company,
  fileBaseName,
  headers,
  rows,
  datasets,
  multiSheets,
  onClose,
  onNotify,
}) => {
  const effectiveDatasets: UniversalExportDataset[] = useMemo(() => {
    if (datasets && datasets.length > 0) return datasets;
    if (multiSheets && multiSheets.length > 0) {
      return multiSheets.map((s, idx) => ({
        id: sanitizeFile(s.name || `hoja_${idx + 1}`).toLowerCase() || `hoja_${idx + 1}`,
        label: s.name || `Hoja ${idx + 1}`,
        headers: s.headers,
        rows: s.rows,
      }));
    }
    return [
      {
        id: 'default',
        label: title,
        headers: headers || [],
        rows: rows || [],
      },
    ];
  }, [datasets, multiSheets, headers, rows, title]);

  const [selectedId, setSelectedId] = useState<string>(effectiveDatasets[0]?.id || 'default');

  const activeDataset =
    effectiveDatasets.find((d) => d.id === selectedId) || effectiveDatasets[0];

  if (!open || !activeDataset) return null;

  const previewRows = activeDataset.rows.slice(0, 50);
  const stamp = new Date().toISOString().slice(0, 10);
  const safeBase = sanitizeFile(`${fileBaseName}_${activeDataset.id}_${stamp}`);

  const handleExportCsv = () => {
    exportRowsToCsv(
      `${safeBase}.csv`,
      activeDataset.headers,
      activeDataset.rows.map((r) => r.map((cell) => String(cell ?? '')))
    );
    onNotify?.(`CSV exportado (${activeDataset.rows.length} registros).`);
  };

  const handleExportExcel = async (allSheets: boolean) => {
    const wb = XLSX.utils.book_new();
    const list = allSheets ? effectiveDatasets : [activeDataset];
    list.forEach((ds, idx) => {
      const sheetData = [ds.headers, ...ds.rows];
      const ws = XLSX.utils.aoa_to_sheet(sheetData);
      const sheetName =
        (ds.label || `Hoja_${idx + 1}`)
          .replace(/[\\/*?:[\]]/g, ' ')
          .trim()
          .slice(0, 31) || `Hoja_${idx + 1}`;
      XLSX.utils.book_append_sheet(wb, ws, sheetName);
    });
    const outName = allSheets
      ? `${sanitizeFile(fileBaseName)}_COMPLETO_${stamp}.xlsx`
      : `${safeBase}.xlsx`;
    const ab = XLSX.write(wb, { bookType: 'xlsx', type: 'array' }) as ArrayBuffer;
    const res = await saveBinaryFile(
      outName,
      new Uint8Array(ab),
      'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      'Libro Excel (.xlsx)'
    );
    if (res.ok) {
      onNotify?.(
        allSheets
          ? `Libro Excel multi-hoja exportado (${list.length} hojas).`
          : `Excel exportado (${activeDataset.rows.length} registros).`
      );
    }
  };

  const handleExportPdf = () => {
    const logoSrc = company ? resolveCompanyLogoSrc(company) : '';
    const logoHtml = logoSrc
      ? `<img src="${escapeHtmlSafe(logoSrc)}" alt="Logo" style="height:44px;max-width:130px;object-fit:contain;border-radius:6px;" />`
      : '';
    const thead = `<tr>${activeDataset.headers
      .map((h) => `<th>${escapeHtmlSafe(h)}</th>`)
      .join('')}</tr>`;
    const tbody = activeDataset.rows
      .map(
        (r) =>
          `<tr>${r
            .map((cell) => `<td>${escapeHtmlSafe(String(cell ?? ''))}</td>`)
            .join('')}</tr>`
      )
      .join('');

    const html = `<!doctype html><html lang="es"><head><meta charset="utf-8"/><title>${escapeHtmlSafe(title)}</title>
      <style>
        @page{size:landscape;margin:12mm;}
        body{font-family:'Plus Jakarta Sans',system-ui,sans-serif;color:#0F172A;margin:0;padding:12px;}
        .hdr{display:flex;justify-content:space-between;align-items:center;border-bottom:2px solid #1B365D;padding-bottom:10px;margin-bottom:14px;}
        table{width:100%;border-collapse:collapse;font-size:10px;}
        th{background:#1B365D;color:#fff;text-align:left;padding:6px 8px;border:1px solid #cbd5e1;}
        td{padding:5px 8px;border:1px solid #e2e8f0;}
        tr:nth-child(even) td{background:#f8fafc;}
        .ftr{margin-top:12px;font-size:9px;color:#64748b;display:flex;justify-content:space-between;}
      </style></head><body>
      <div class="hdr">
        <div style="display:flex;align-items:center;gap:10px;">
          ${logoHtml}
          <div>
            <div style="font-size:15px;font-weight:800;">${escapeHtmlSafe(company?.name || 'Kalpe ERP')}</div>
            <div style="font-size:10px;color:#475569;">${escapeHtmlSafe(company?.rif || '')}${company?.fiscalAddress ? ` · ${escapeHtmlSafe(company.fiscalAddress)}` : ''}</div>
          </div>
        </div>
        <div style="text-align:right;">
          <div style="font-size:14px;font-weight:800;color:#1B365D;">${escapeHtmlSafe(title)}</div>
          <div style="font-size:10px;color:#475569;">${escapeHtmlSafe(activeDataset.label)} · ${activeDataset.rows.length} registros · ${stamp}</div>
        </div>
      </div>
      <table><thead>${thead}</thead><tbody>${tbody || '<tr><td colspan="99" style="text-align:center;">Sin registros</td></tr>'}</tbody></table>
      <div class="ftr"><span>Generado desde Kalpe ERP — Exportador Universal</span><span>Emitido: ${new Date().toLocaleString('es-VE')}</span></div>
      </body></html>`;

    printHtmlDocument(`${title} — ${activeDataset.label}`, html);
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-sm">
      <div className="flex max-h-[90vh] w-full max-w-5xl flex-col overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-2xl dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4 dark:border-slate-800">
          <div>
            <div className="flex items-center gap-2">
              <Table2 className="h-5 w-5 text-blue-600 dark:text-blue-400" />
              <h3 className="text-lg font-bold text-slate-900 dark:text-white">{title}</h3>
            </div>
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
              {subtitle || 'Vista previa y exportación corporativa en PDF, Excel (.xlsx) y CSV.'}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-xl p-2 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
            aria-label="Cerrar exportador"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {effectiveDatasets.length > 1 && (
          <div className="flex flex-wrap items-center gap-2 border-b border-slate-200 bg-slate-50 px-6 py-3 dark:border-slate-800 dark:bg-slate-950/40">
            {effectiveDatasets.map((ds) => {
              const active = ds.id === activeDataset.id;
              return (
                <button
                  key={ds.id}
                  type="button"
                  onClick={() => setSelectedId(ds.id)}
                  className={`rounded-xl px-3 py-1.5 text-xs font-semibold transition ${
                    active
                      ? 'bg-slate-900 text-white dark:bg-blue-600'
                      : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200'
                  }`}
                >
                  {ds.label} ({ds.rows.length})
                </button>
              );
            })}
          </div>
        )}

        <div className="flex-1 overflow-auto p-5">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500 dark:text-slate-400">
            <span>
              Mostrando <strong>{previewRows.length}</strong> de{' '}
              <strong>{activeDataset.rows.length}</strong> registros ({activeDataset.headers.length}{' '}
              columnas)
            </span>
            {company?.name && (
              <span className="rounded-lg bg-slate-100 px-2.5 py-1 font-medium text-slate-700 dark:bg-slate-800 dark:text-slate-300">
                {company.name}
              </span>
            )}
          </div>

          <div className="overflow-x-auto rounded-2xl border border-slate-200 dark:border-slate-800">
            <table className="min-w-full divide-y divide-slate-200 text-left text-xs dark:divide-slate-800">
              <thead className="bg-slate-50 text-[11px] font-bold uppercase tracking-wide text-slate-600 dark:bg-slate-800/70 dark:text-slate-300">
                <tr>
                  {activeDataset.headers.map((h, i) => (
                    <th key={i} className="whitespace-nowrap px-3 py-2.5">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 bg-white dark:divide-slate-800/60 dark:bg-slate-900">
                {previewRows.length === 0 ? (
                  <tr>
                    <td
                      colSpan={Math.max(activeDataset.headers.length, 1)}
                      className="px-4 py-8 text-center text-slate-400"
                    >
                      No hay registros disponibles en esta vista.
                    </td>
                  </tr>
                ) : (
                  previewRows.map((row, rIdx) => (
                    <tr key={rIdx} className="hover:bg-slate-50/80 dark:hover:bg-slate-800/40">
                      {row.map((cell, cIdx) => (
                        <td
                          key={cIdx}
                          className="max-w-[240px] truncate whitespace-nowrap px-3 py-2 text-slate-700 dark:text-slate-200"
                          title={String(cell ?? '')}
                        >
                          {String(cell ?? '')}
                        </td>
                      ))}
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 bg-slate-50 px-6 py-4 dark:border-slate-800 dark:bg-slate-950/60">
          <button
            type="button"
            onClick={onClose}
            className="rounded-xl border border-slate-200 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200"
          >
            Cerrar
          </button>
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={handleExportCsv}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-800 hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            >
              <Download className="h-3.5 w-3.5" />
              CSV
            </button>
            <button
              type="button"
              onClick={() => void handleExportExcel(false)}
              className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-emerald-700"
            >
              <FileSpreadsheet className="h-3.5 w-3.5" />
              Excel (.xlsx)
            </button>
            {effectiveDatasets.length > 1 && (
              <button
                type="button"
                onClick={() => void handleExportExcel(true)}
                className="inline-flex items-center gap-1.5 rounded-xl bg-teal-700 px-3.5 py-2 text-xs font-semibold text-white hover:bg-teal-800"
              >
                <FileSpreadsheet className="h-3.5 w-3.5" />
                Excel Completo ({effectiveDatasets.length} hojas)
              </button>
            )}
            <button
              type="button"
              onClick={handleExportPdf}
              className="inline-flex items-center gap-1.5 rounded-xl bg-slate-900 px-4 py-2 text-xs font-semibold text-white hover:bg-slate-800 dark:bg-blue-600 dark:hover:bg-blue-500"
            >
              <Printer className="h-3.5 w-3.5" />
              PDF / Imprimir
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
