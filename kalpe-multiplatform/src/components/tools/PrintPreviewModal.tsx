import React, { useEffect, useRef, useState } from 'react';
import { Download, FileText, Printer, X, ZoomIn, ZoomOut } from 'lucide-react';
import {
  downloadTextFile,
  printHtmlDirect,
  savePdfDocument,
  type PrintPreviewRequest,
} from '../../lib/formatters';

interface Props {
  request: PrintPreviewRequest | null;
  onClose: () => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

export const PrintPreviewModal: React.FC<Props> = ({ request, onClose, onNotify }) => {
  const [zoom, setZoom] = useState<'FIT' | '100'>('FIT');
  const [busyAction, setBusyAction] = useState<'PRINT' | 'PDF' | null>(null);
  const iframeRef = useRef<HTMLIFrameElement | null>(null);

  useEffect(() => {
    if (!request) return;
    setZoom('FIT');
    setBusyAction(null);
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [request, onClose]);

  if (!request) return null;

  const hasDesktopPdf = typeof window !== 'undefined' && Boolean(window.kalpeDesktop?.savePdf);

  const handlePrint = async () => {
    if (busyAction) return;
    setBusyAction('PRINT');
    try {
      // On browser/PWA, printing the already-rendered preview iframe directly is instantaneous
      if (!window.kalpeDesktop?.printHtml && iframeRef.current?.contentWindow) {
        iframeRef.current.contentWindow.focus();
        iframeRef.current.contentWindow.print();
        return;
      }
      const res = await printHtmlDirect(request.title, request.fullHtml);
      if (!res.ok) {
        onNotify(res.reason || 'No se pudo enviar el documento a la impresora.', 'error');
      }
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error preparando impresión.', 'error');
    } finally {
      setBusyAction(null);
    }
  };

  const handleSavePdf = async () => {
    if (busyAction) return;
    setBusyAction('PDF');
    try {
      if (!hasDesktopPdf && iframeRef.current?.contentWindow) {
        iframeRef.current.contentWindow.focus();
        iframeRef.current.contentWindow.print();
        onNotify('Selecciona "Guardar como PDF" en el cuadro del navegador.');
        return;
      }
      const res = await savePdfDocument(
        request.title,
        request.defaultFileName,
        request.fullHtml,
        request.isLandscape
      );
      if (res.canceled) {
        onNotify('Guardado de PDF cancelado.');
      } else if (res.ok) {
        onNotify(
          res.usedPrintDialog
            ? 'Selecciona "Guardar como PDF" en el diálogo de impresión.'
            : `PDF guardado correctamente: ${request.defaultFileName}`
        );
      } else {
        onNotify(res.reason || 'No se pudo guardar el PDF.', 'error');
      }
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando PDF.', 'error');
    } finally {
      setBusyAction(null);
    }
  };

  const handleDownloadHtml = () => {
    const htmlName = request.defaultFileName.replace(/\.pdf$/i, '.html');
    downloadTextFile(htmlName, request.fullHtml, 'text/html;charset=utf-8;');
    onNotify(`Documento HTML descargado: ${htmlName}`);
  };

  return (
    <div
      className="fixed inset-0 z-[70] flex items-center justify-center bg-slate-950/70 p-3 backdrop-blur-sm sm:p-5"
      role="dialog"
      aria-modal="true"
      aria-label={`Vista previa de impresión: ${request.title}`}
    >
      <div className="flex h-[92vh] w-full max-w-6xl flex-col overflow-hidden rounded-3xl border border-kalpe-border bg-kalpe-surface shadow-2xl">
        {/* Header toolbar */}
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-kalpe-border bg-kalpe-surface px-4 py-3 sm:px-6">
          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <FileText className="h-5 w-5 shrink-0 text-kalpe-primary" />
              <h2 className="truncate text-base font-extrabold text-kalpe-ink">{request.title}</h2>
              {request.isLandscape && (
                <span className="hidden rounded-full bg-kalpe-primary/15 px-2.5 py-0.5 text-[10px] font-bold text-kalpe-primary sm:inline-block">
                  Horizontal
                </span>
              )}
            </div>
            <p className="mt-0.5 truncate text-[11px] text-kalpe-inkMuted">
              Vista previa instantánea — revisa el documento antes de imprimir o guardar como PDF.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setZoom((z) => (z === 'FIT' ? '100' : 'FIT'))}
              className="inline-flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/60 px-3 py-2 text-xs font-bold text-kalpe-ink hover:border-kalpe-primary"
              title="Cambiar escala de lectura"
            >
              {zoom === 'FIT' ? <ZoomIn className="h-3.5 w-3.5" /> : <ZoomOut className="h-3.5 w-3.5" />}
              {zoom === 'FIT' ? 'Tamaño real' : 'Ajustar ancho'}
            </button>

            <button
              type="button"
              onClick={handleDownloadHtml}
              className="hidden items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-ink hover:border-kalpe-primary sm:inline-flex"
              title="Descargar copia editable HTML"
            >
              <Download className="h-3.5 w-3.5" />
              HTML
            </button>

            <button
              type="button"
              onClick={() => void handleSavePdf()}
              disabled={busyAction !== null}
              className="inline-flex items-center gap-1.5 rounded-xl bg-kalpe-emerald px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:opacity-95 disabled:opacity-50"
            >
              <Download className="h-3.5 w-3.5" />
              {busyAction === 'PDF' ? 'Generando PDF...' : hasDesktopPdf ? 'Guardar PDF (.pdf)' : 'Guardar PDF'}
            </button>

            <button
              type="button"
              onClick={() => void handlePrint()}
              disabled={busyAction !== null}
              className="inline-flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk shadow-sm hover:opacity-95 disabled:opacity-50"
            >
              <Printer className="h-3.5 w-3.5" />
              {busyAction === 'PRINT' ? 'Abriendo impresora...' : 'Imprimir'}
            </button>

            <button
              type="button"
              onClick={onClose}
              className="inline-flex h-10 w-10 items-center justify-center rounded-xl border border-kalpe-border text-kalpe-ink hover:bg-kalpe-surfaceAlt"
              aria-label="Cerrar vista previa"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        {/* Document paper canvas */}
        <div className="flex-1 overflow-auto bg-slate-200/80 p-3 dark:bg-slate-950/80 sm:p-6">
          <div
            className={`mx-auto overflow-hidden rounded-2xl border border-slate-300 bg-white shadow-xl transition-all ${
              zoom === '100'
                ? request.isLandscape
                  ? 'w-[1120px]'
                  : 'w-[860px]'
                : request.isLandscape
                  ? 'w-full max-w-[1120px]'
                  : 'w-full max-w-[860px]'
            }`}
          >
            <iframe
              ref={iframeRef}
              title={request.title}
              srcDoc={request.fullHtml}
              className="h-[74vh] w-full border-0 bg-white"
            />
          </div>
        </div>
      </div>
    </div>
  );
};
