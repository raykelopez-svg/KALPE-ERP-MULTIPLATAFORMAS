import React, { useEffect, useRef, useState } from 'react';
import jsQR from 'jsqr';
import QRCode from 'qrcode';
import { Camera, Copy, ImageUp, Printer, QrCode, Search, X } from 'lucide-react';
import type {
  ClientInvoice,
  DeliveryNote,
  EppRecord,
  ErpModuleId,
  ErpSnapshot,
  MachineryAsset,
  Product,
  PurchaseRequest,
  VendorInvoice,
  Worker,
  WorkspaceInviteCode,
} from '../../lib/types';
import { formatQty, formatUsd, printHtmlDocument } from '../../lib/formatters';

interface QrScannerModalProps {
  open: boolean;
  snapshot: ErpSnapshot;
  onClose: () => void;
  onNavigateModule: (mod: ErpModuleId) => void;
}

type QrMatchResult =
  | { kind: 'JOIN_CODE'; code: string; invite?: WorkspaceInviteCode }
  | { kind: 'PRODUCT'; item: Product }
  | { kind: 'MACHINERY'; item: MachineryAsset }
  | { kind: 'DELIVERY_NOTE'; item: DeliveryNote }
  | { kind: 'PURCHASE'; item: PurchaseRequest }
  | { kind: 'VENDOR_INVOICE'; item: VendorInvoice }
  | { kind: 'CLIENT_INVOICE'; item: ClientInvoice }
  | { kind: 'EPP'; item: EppRecord }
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
    if (!navigator.mediaDevices?.getUserMedia) {
      setCameraError('Este equipo Windows no expone acceso a cámara web. Puedes subir una imagen QR o usar un lector USB / búsqueda manual.');
      return;
    }
    const attempts: MediaStreamConstraints[] = [
      { video: { facingMode: { ideal: 'environment' } } },
      { video: true },
    ];
    let stream: MediaStream | null = null;
    let lastErr: unknown = null;
    for (const constraints of attempts) {
      try {
        stream = await navigator.mediaDevices.getUserMedia(constraints);
        break;
      } catch (err) {
        lastErr = err;
      }
    }
    if (!stream) {
      const name = String((lastErr as { name?: string })?.name || '');
      if (name === 'NotAllowedError' || name === 'PermissionDeniedError') {
        setCameraError('Permiso de cámara denegado en Windows. Actívalo en Configuración → Privacidad → Cámara o usa «Subir Imagen QR».');
      } else if (name === 'NotFoundError' || name === 'DevicesNotFoundError') {
        setCameraError('No se detectó ninguna webcam conectada en este PC. Puedes subir una imagen QR o escanear con lector USB en el campo manual.');
      } else {
        setCameraError('No se pudo activar la cámara en este equipo. Puedes subir una imagen QR o escribir/escanear el código abajo.');
      }
      return;
    }
    try {
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        await videoRef.current.play();
      }
      setCameraActive(true);
    } catch {
      stopCamera();
      setCameraError('La cámara está ocupada por otra aplicación en Windows. Cierra otras apps de video o sube una imagen QR.');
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

    // 1. Invite / Join QR prefixes (APK 1:1 parity)
    const joinMatch = clean.match(/^(?:KALPE:JOIN:|NEXUSERP:JOIN:|NEXUS_INVITE:)(.+)$/);
    if (joinMatch) {
      const code = joinMatch[1].trim();
      const invite = snapshot.inviteCodes.find((ic) => ic.code.toUpperCase() === code);
      return { kind: 'JOIN_CODE', code, invite };
    }

    // 2. Explicit typed prefix detection
    const prefixMatch = clean.match(/^(?:KALPE:)?(SKU|MAQ|NE|OC|FAC|EPP):(.+)$/);
    const forcedPrefix = prefixMatch ? prefixMatch[1] : '';
    const stripped = prefixMatch ? prefixMatch[2].trim() : clean;

    const cid = snapshot.activeCompany?.id || '';

    if (!forcedPrefix || forcedPrefix === 'SKU') {
      const prod =
        snapshot.products.find((p) => p.companyId === cid && p.sku.toUpperCase() === stripped) ||
        snapshot.products.find((p) => p.sku.toUpperCase() === stripped);
      if (prod) return { kind: 'PRODUCT', item: prod };
    }

    if (!forcedPrefix || forcedPrefix === 'MAQ') {
      const maq =
        snapshot.machineryAssets.find((m) => m.companyId === cid && m.code.toUpperCase() === stripped) ||
        snapshot.machineryAssets.find((m) => m.code.toUpperCase() === stripped);
      if (maq) return { kind: 'MACHINERY', item: maq };
    }

    if (!forcedPrefix || forcedPrefix === 'NE') {
      const note = snapshot.deliveryNotes.find((n) => n.controlNumber.toUpperCase() === stripped);
      if (note) return { kind: 'DELIVERY_NOTE', item: note };
    }

    if (!forcedPrefix || forcedPrefix === 'OC') {
      const purchase = snapshot.purchaseRequests.find((p) => p.requestCode.toUpperCase() === stripped);
      if (purchase) return { kind: 'PURCHASE', item: purchase };
    }

    if (!forcedPrefix || forcedPrefix === 'FAC') {
      const vInv = snapshot.vendorInvoices.find(
        (v) => v.invoiceNumber.toUpperCase() === stripped || v.controlNumber.toUpperCase() === stripped
      );
      if (vInv) return { kind: 'VENDOR_INVOICE', item: vInv };
      const cInv = snapshot.clientInvoices.find(
        (c) => c.invoiceNumber.toUpperCase() === stripped || c.controlNumber.toUpperCase() === stripped
      );
      if (cInv) return { kind: 'CLIENT_INVOICE', item: cInv };
    }

    if (!forcedPrefix || forcedPrefix === 'EPP') {
      const eppRec = snapshot.eppRecords.find(
        (e) => e.controlNumber.toUpperCase() === stripped || e.workerCedula.toUpperCase() === stripped
      );
      if (eppRec && forcedPrefix === 'EPP') return { kind: 'EPP', item: eppRec };
      const worker =
        snapshot.workers.find((w) => w.companyId === cid && w.cedula.toUpperCase() === stripped) ||
        snapshot.workers.find((w) => w.cedula.toUpperCase() === stripped);
      if (worker) return { kind: 'WORKER', item: worker };
      if (eppRec) return { kind: 'EPP', item: eppRec };
    }

    const inviteFallback = snapshot.inviteCodes.find((ic) => ic.code.toUpperCase() === stripped);
    if (inviteFallback) return { kind: 'JOIN_CODE', code: inviteFallback.code, invite: inviteFallback };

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
              <p className="text-[11px] text-kalpe-inkMuted">Compatible 1:1 con APK: JOIN, SKU, MAQ, NE, OC, FAC y EPP</p>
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
            <label className="text-[11px] font-bold text-kalpe-inkMuted">Búsqueda / Lectura Manual (KALPE:SKU, MAQ, NE, OC, FAC, EPP, JOIN)</label>
            <div className="mt-1 flex items-center gap-2 rounded-xl border border-kalpe-border bg-slate-50 px-3 py-2 dark:border-slate-700 dark:bg-slate-800">
              <Search className="h-4 w-4 text-slate-400" />
              <input
                value={manualCode}
                onChange={(e) => {
                  setManualCode(e.target.value);
                  setDecodedRaw('');
                }}
                placeholder="Ej. KALPE:SKU:QUI-001, KALPE:MAQ:PUL-04, NE-00012, OC-00008, FAC-104"
                className="w-full bg-transparent text-xs font-mono outline-none dark:text-slate-100"
              />
            </div>
          </div>

          {match && (
            <div className="rounded-xl border border-kalpe-teal/40 bg-kalpe-tealSoft/40 p-4 dark:bg-teal-950/30">
              {match.kind === 'JOIN_CODE' && (
                <div className="space-y-2 text-xs">
                  <div className="font-extrabold text-kalpe-teal">CÓDIGO DE INVITACIÓN KALPE · {match.code}</div>
                  <div className="text-sm font-bold">
                    {match.invite ? `${match.invite.companyName || match.invite.workspaceName} — Rol ${match.invite.assignedRole}` : 'Código de acceso corporativo'}
                  </div>
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={() => void navigator.clipboard.writeText(match.code)}
                      className="inline-flex items-center gap-1 rounded-lg border border-kalpe-border bg-white px-3 py-1.5 font-bold text-slate-800"
                    >
                      <Copy className="h-3.5 w-3.5" /> Copiar Código
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        onNavigateModule('team');
                        onClose();
                      }}
                      className="rounded-lg bg-kalpe-teal px-3 py-1.5 font-bold text-white"
                    >
                      Ir a Equipo y Códigos
                    </button>
                  </div>
                </div>
              )}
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
              {match.kind === 'VENDOR_INVOICE' && (
                <div className="space-y-2 text-xs">
                  <div className="font-extrabold text-kalpe-teal">FACTURA PROVEEDOR CxP · {match.item.invoiceNumber}</div>
                  <div className="text-sm font-bold">{match.item.supplierName}</div>
                  <div className="text-kalpe-inkMuted">
                    Control: {match.item.controlNumber || '—'} · Total: {formatUsd(match.item.subtotalUsd + match.item.ivaUsd)} · Estado: {match.item.status}
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      onNavigateModule('finance');
                      onClose();
                    }}
                    className="rounded-lg bg-kalpe-teal px-3 py-1.5 font-bold text-white"
                  >
                    Abrir en Administración / CxP
                  </button>
                </div>
              )}
              {match.kind === 'CLIENT_INVOICE' && (
                <div className="space-y-2 text-xs">
                  <div className="font-extrabold text-kalpe-teal">FACTURA CLIENTE CxC · {match.item.invoiceNumber}</div>
                  <div className="text-sm font-bold">{match.item.clientName}</div>
                  <div className="text-kalpe-inkMuted">
                    Total: {formatUsd(match.item.totalUsd)} · Saldo: {formatUsd(Math.max(0, match.item.totalUsd - match.item.collectedUsd))} · Estado: {match.item.status}
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      onNavigateModule('finance');
                      onClose();
                    }}
                    className="rounded-lg bg-kalpe-teal px-3 py-1.5 font-bold text-white"
                  >
                    Abrir en Administración / CxC
                  </button>
                </div>
              )}
              {match.kind === 'EPP' && (
                <div className="space-y-2 text-xs">
                  <div className="font-extrabold text-kalpe-teal">ACTA EPP / UNIFORMES · {match.item.controlNumber}</div>
                  <div className="text-sm font-bold">{match.item.workerName} ({match.item.workerCedula})</div>
                  <div className="text-kalpe-inkMuted">
                    Fecha: {match.item.recordDate || '—'} · Sede: {match.item.workCenter || '—'} · {match.item.quantity} × {match.item.itemDescription}
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      onNavigateModule('epp');
                      onClose();
                    }}
                    className="rounded-lg bg-kalpe-teal px-3 py-1.5 font-bold text-white"
                  >
                    Abrir en EPP y Uniformes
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
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={() => {
                        onNavigateModule('epp');
                        onClose();
                      }}
                      className="rounded-lg bg-kalpe-teal px-3 py-1.5 font-bold text-white"
                    >
                      Expediente Personal / EPP
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        onNavigateModule('hr');
                        onClose();
                      }}
                      className="rounded-lg border border-kalpe-border bg-white px-3 py-1.5 font-bold text-slate-800"
                    >
                      Abrir Nómina RRHH
                    </button>
                  </div>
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
    printHtmlDocument(
      `Etiqueta QR ${code}`,
      `<div style="text-align:center;padding:24px;">
        <img src="${dataUrl}" style="width:200px;height:200px;" alt="${code}" />
        <h2 style="margin:8px 0 4px;font-family:monospace;">${code}</h2>
        <div style="font-weight:bold;">${title}</div>
        <div style="color:#555;font-size:12px;margin-top:4px;">${subtitle || ''}</div>
      </div>`
    );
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
