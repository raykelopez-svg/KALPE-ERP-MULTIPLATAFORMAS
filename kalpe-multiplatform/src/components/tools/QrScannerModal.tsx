import React, { useEffect, useRef, useState } from 'react';
import jsQR from 'jsqr';
import QRCode from 'qrcode';
import { Camera, ImageUp, Printer, QrCode, Search, X } from 'lucide-react';
import type { DeliveryNote, ErpModuleId, ErpSnapshot, MachineryAsset, Product, PurchaseRequest, Worker } from '../../lib/types';
import { formatQty, formatUsd } from '../../lib/formatters';

interface QrScannerModalProps {
  open: boolean;
  snapshot: ErpSnapshot;
  onClose: () => void;
  onNavigateModule: (mod: ErpModuleId) => void;
}

type QrMatchResult =
  | { kind: 'PRODUCT'; item: Product }
  | { kind: 'MACHINERY'; item: MachineryAsset }
  | { kind: 'DELIVERY_NOTE'; item: DeliveryNote }
  | { kind: 'PURCHASE'; item: PurchaseRequest }
  | { kind: 'WORKER'; item: Worker }
  | { kind: 'RAW'; value: string };

export function QrScannerModal({ open, snapshot, onClose, onNavigateModule }: QrScannerModalProps) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);

  const [cameraActive, setCameraActive] = useState(false);
  const [cameraError, setCameraError] = useState('');
  const [manualCode, setManualCode] = useState('');
  const [decodedRaw, setDecodedRaw] = useState('');

  const stopCamera = () => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    setCameraActive(false);
  };

  useEffect(() => {
    if (!open) {
      stopCamera();
      return;
    }
    return () => stopCamera();
  }, [open]);

  const startCamera = async () => {
    setCameraError('');
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'environment' },
      });
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        await videoRef.current.play();
      }
      setCameraActive(true);
    } catch (e) {
      setCameraError(
        e instanceof Error
          ? `No se pudo abrir la cámara (${e.message}). Puedes subir una imagen QR o buscar por código.`
          : 'Cámara no disponible en este dispositivo.'
      );
    }
  };

  useEffect(() => {
    if (!cameraActive || !open) return;
    let rafId = 0;
    const scanFrame = () => {
      const video = videoRef.current;
      const canvas = canvasRef.current;
      if (video && canvas && video.readyState === video.HAVE_ENOUGH_DATA) {
        canvas.width = video.videoWidth;
        canvas.height = video.videoHeight;
        const ctx = canvas.getContext('2d');
        if (ctx) {
          ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
          const imgData = ctx.getImageData(0, 0, canvas.width, canvas.height);
          const qr = jsQR(imgData.data, imgData.width, imgData.height);
          if (qr?.data) {
            setDecodedRaw(qr.data);
            setManualCode(qr.data);
            stopCamera();
            return;
          }
        }
      }
      rafId = requestAnimationFrame(scanFrame);
    };
    rafId = requestAnimationFrame(scanFrame);
    return () => cancelAnimationFrame(rafId);
  }, [cameraActive, open]);

  const handleImageUpload = (file: File) => {
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = () => {
        const canvas = document.createElement('canvas');
        canvas.width = img.width;
        canvas.height = img.height;
        const ctx = canvas.getContext('2d');
        if (!ctx) return;
        ctx.drawImage(img, 0, 0);
        const imgData = ctx.getImageData(0, 0, canvas.width, canvas.height);
        const qr = jsQR(imgData.data, imgData.width, imgData.height);
        if (qr?.data) {
          setDecodedRaw(qr.data);
          setManualCode(qr.data);
          setCameraError('');
        } else {
          setCameraError('No se detectó un código QR legible en esa imagen.');
        }
      };
      img.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  };

  const resolveMatch = (rawInput: string): QrMatchResult | null => {
    const clean = rawInput.trim().toUpperCase();
    if (!clean) return null;
    const stripped = clean
      .replace(/^KALPE:SKU:/, '')
      .replace(/^KALPE:MAQ:/, '')
      .replace(/^KALPE:NE:/, '');

    const cid = snapshot.activeCompany?.id || '';
    const prod =
      snapshot.products.find((p) => p.companyId === cid && p.sku.toUpperCase() === stripped) ||
      snapshot.products.find((p) => p.sku.toUpperCase() === stripped);
    if (prod) return { kind: 'PRODUCT', item: prod };

    const maq =
      snapshot.machineryAssets.find((m) => m.companyId === cid && m.code.toUpperCase() === stripped) ||
      snapshot.machineryAssets.find((m) => m.code.toUpperCase() === stripped);
    if (maq) return { kind: 'MACHINERY', item: maq };

    const note = snapshot.deliveryNotes.find((n) => n.controlNumber.toUpperCase() === stripped);
    if (note) return { kind: 'DELIVERY_NOTE', item: note };

    const purchase = snapshot.purchaseRequests.find((p) => p.requestCode.toUpperCase() === stripped);
    if (purchase) return { kind: 'PURCHASE', item: purchase };

    const worker = snapshot.workers.find((w) => w.companyId === cid && w.cedula.toUpperCase() === stripped) ||
      snapshot.workers.find((w) => w.cedula.toUpperCase() === stripped);
    if (worker) return { kind: 'WORKER', item: worker };

    return { kind: 'RAW', value: rawInput.trim() };
  };

  const match = resolveMatch(decodedRaw || manualCode);

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
      <div className="flex max-h-[90vh] w-full max-w-xl flex-col overflow-hidden rounded-2xl border border-kalpe-border bg-white shadow-2xl dark:border-slate-700 dark:bg-slate-900">
        <div className="flex items-center justify-between border-b border-kalpe-border px-5 py-3.5 dark:border-slate-800">
          <div className="flex items-center gap-2">
            <QrCode className="h-5 w-5 text-kalpe-teal" />
            <div>
              <h3 className="text-sm font-extrabold text-slate-900 dark:text-slate-100">Escáner QR Global Kalpe</h3>
              <p className="text-[11px] text-kalpe-inkMuted">Lee SKU de Inventario, Código de Maquinaria o Nota de Entrega</p>
            </div>
          </div>
          <button type="button" onClick={onClose} className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800">
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="space-y-4 overflow-y-auto p-5">
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => (cameraActive ? stopCamera() : void startCamera())}
              className="inline-flex items-center gap-2 rounded-xl bg-kalpe-navy px-3.5 py-2 text-xs font-bold text-white"
            >
              <Camera className="h-4 w-4" />
              {cameraActive ? 'Detener Cámara' : 'Escanear con Cámara'}
            </button>
            <label className="inline-flex cursor-pointer items-center gap-2 rounded-xl border border-kalpe-border px-3.5 py-2 text-xs font-bold dark:border-slate-700">
              <ImageUp className="h-4 w-4 text-kalpe-teal" />
              Subir Imagen QR
              <input
                type="file"
                accept="image/*"
                className="hidden"
                onChange={(e) => e.target.files?.[0] && handleImageUpload(e.target.files[0])}
              />
            </label>
          </div>

          {cameraError && (
            <div className="rounded-xl bg-amber-50 p-3 text-xs font-semibold text-amber-800 dark:bg-amber-950/50 dark:text-amber-200">
              {cameraError}
            </div>
          )}

          {cameraActive && (
            <div className="relative overflow-hidden rounded-xl border border-kalpe-teal bg-black">
              <video ref={videoRef} className="h-56 w-full object-cover" muted playsInline />
              <canvas ref={canvasRef} className="hidden" />
            </div>
          )}

          <div>
            <label className="text-[11px] font-bold text-kalpe-inkMuted">Búsqueda / Lectura Manual (SKU, MAQ, NE)</label>
            <div className="mt-1 flex items-center gap-2 rounded-xl border border-kalpe-border bg-slate-50 px-3 py-2 dark:border-slate-700 dark:bg-slate-800">
              <Search className="h-4 w-4 text-slate-400" />
              <input
                value={manualCode}
                onChange={(e) => {
                  setManualCode(e.target.value);
                  setDecodedRaw('');
                }}
                placeholder="Ej. QUI-001, MAQ-042 o NE-00012"
                className="w-full bg-transparent text-xs font-mono outline-none dark:text-slate-100"
              />
            </div>
          </div>

          {match && (
            <div className="rounded-xl border border-kalpe-teal/40 bg-kalpe-tealSoft/40 p-4 dark:bg-teal-950/30">
              {match.kind === 'PRODUCT' && (
                <div className="space-y-2 text-xs">
                  <div className="font-extrabold text-kalpe-teal">PRODUCTO ENCONTRADO · {match.item.sku}</div>
                  <div className="text-sm font-bold">{match.item.description}</div>
                  <div className="text-kalpe-inkMuted">
                    Stock actual: <strong>{formatQty(match.item.currentStock)} {match.item.uom}</strong> · Costo: {formatUsd(match.item.averageCostUsd)}
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      onNavigateModule('catalogs');
                      onClose();
                    }}
                    className="rounded-lg bg-kalpe-teal px-3 py-1.5 font-bold text-white"
                  >
                    Ir a Catálogo / Kardex
                  </button>
                </div>
              )}
              {match.kind === 'MACHINERY' && (
                <div className="space-y-2 text-xs">
                  <div className="font-extrabold text-kalpe-teal">MAQUINARIA · {match.item.code}</div>
                  <div className="text-sm font-bold">{match.item.description} ({match.item.model})</div>
                  <div className="text-kalpe-inkMuted">
                    Ubicación: <strong>{match.item.currentLocation}</strong> · Estado: {match.item.status}
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      onNavigateModule('machinery');
                      onClose();
                    }}
                    className="rounded-lg bg-kalpe-teal px-3 py-1.5 font-bold text-white"
                  >
                    Abrir en Maquinarias
                  </button>
                </div>
              )}
              {match.kind === 'DELIVERY_NOTE' && (
                <div className="space-y-2 text-xs">
                  <div className="font-extrabold text-kalpe-teal">NOTA · {match.item.controlNumber}</div>
                  <div className="text-sm font-bold">{match.item.clientName}</div>
                  <div className="text-kalpe-inkMuted">
                    Estado: {match.item.status} · Despacho: {match.item.dispatchStatus || 'SIN_DESPACHO'}
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      onNavigateModule('deliveries');
                      onClose();
                    }}
                    className="rounded-lg bg-kalpe-teal px-3 py-1.5 font-bold text-white"
                  >
                    Abrir Notas de Entrega
                  </button>
                </div>
              )}
              {match.kind === 'PURCHASE' && (
                <div className="space-y-2 text-xs">
                  <div className="font-extrabold text-kalpe-teal">ORDEN DE COMPRA · {match.item.requestCode}</div>
                  <div className="text-sm font-bold">{match.item.supplierName}</div>
                  <div className="text-kalpe-inkMuted">
                    Estado: {match.item.status} · Total: {formatUsd(match.item.totalUsd)}
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      onNavigateModule('purchases');
                      onClose();
                    }}
                    className="rounded-lg bg-kalpe-teal px-3 py-1.5 font-bold text-white"
                  >
                    Abrir Compras
                  </button>
                </div>
              )}
              {match.kind === 'WORKER' && (
                <div className="space-y-2 text-xs">
                  <div className="font-extrabold text-kalpe-teal">TRABAJADOR · {match.item.cedula}</div>
                  <div className="text-sm font-bold">{match.item.fullName}</div>
                  <div className="text-kalpe-inkMuted">
                    Cargo: {match.item.role} · Sede: {match.item.workCenter}
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      onNavigateModule('hr');
                      onClose();
                    }}
                    className="rounded-lg bg-kalpe-teal px-3 py-1.5 font-bold text-white"
                  >
                    Abrir RRHH
                  </button>
                </div>
              )}
              {match.kind === 'RAW' && (
                <div className="text-xs">
                  <div className="font-bold text-slate-600 dark:text-slate-300">Contenido leído sin coincidencia directa:</div>
                  <div className="mt-1 font-mono font-bold break-all">{match.value}</div>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

interface QrLabelModalProps {
  open: boolean;
  code: string;
  title: string;
  subtitle?: string;
  qrPayload?: string;
  onClose: () => void;
}

export function QrLabelModal({ open, code, title, subtitle, qrPayload, onClose }: QrLabelModalProps) {
  const [dataUrl, setDataUrl] = useState('');
  const payload = qrPayload || code;

  useEffect(() => {
    if (!open || !payload) return;
    void QRCode.toDataURL(payload, { width: 280, margin: 2 }).then(setDataUrl);
  }, [open, payload]);

  if (!open) return null;

  const handlePrint = () => {
    const win = window.open('', '_blank', 'width=420,height=480');
    if (!win) return;
    win.document.write(`<html><body style="font-family:sans-serif;text-align:center;padding:24px;">
      <img src="${dataUrl}" style="width:200px;height:200px;" />
      <h2 style="margin:8px 0 4px;font-family:monospace;">${code}</h2>
      <div style="font-weight:bold;">${title}</div>
      <div style="color:#555;font-size:12px;margin-top:4px;">${subtitle || ''}</div>
      <script>window.onload = () => window.print();</script>
    </body></html>`);
    win.document.close();
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
      <div className="w-full max-w-sm rounded-2xl border border-kalpe-border bg-white p-5 text-center shadow-2xl dark:border-slate-700 dark:bg-slate-900">
        <div className="flex items-center justify-between">
          <span className="text-xs font-extrabold uppercase text-kalpe-teal">Etiqueta QR Kalpe</span>
          <button type="button" onClick={onClose} className="rounded-lg p-1 text-slate-400 hover:bg-slate-100">
            <X className="h-4 w-4" />
          </button>
        </div>
        {dataUrl && <img src={dataUrl} alt={code} className="mx-auto my-3 h-48 w-48 rounded-xl border p-2" />}
        <div className="font-mono text-lg font-extrabold">{code}</div>
        <div className="text-sm font-bold">{title}</div>
        {subtitle && <div className="mt-1 text-xs text-kalpe-inkMuted">{subtitle}</div>}
        <button
          type="button"
          onClick={handlePrint}
          className="mt-4 inline-flex w-full items-center justify-center gap-2 rounded-xl bg-kalpe-navy py-2.5 text-xs font-bold text-white"
        >
          <Printer className="h-4 w-4" /> Imprimir Etiqueta QR
        </button>
      </div>
    </div>
  );
}
