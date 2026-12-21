import React, { useEffect, useMemo, useState } from 'react';
import * as XLSX from 'xlsx';
import { doc, serverTimestamp, writeBatch, type Firestore } from 'firebase/firestore';
import type { User } from 'firebase/auth';
import { AlertTriangle, CheckCircle2, Download, FileSpreadsheet, Loader2, Sparkles, Trash2, Upload, X } from 'lucide-react';
import type { Company, ErpRole, ErpSnapshot, ImportEntityType } from '../../lib/types';
import { downloadTextFile, makeSafeId, normalizeSearch, todayIso } from '../../lib/formatters';
import { logAudit } from '../../lib/erpService';
import {
  extractImportRowsWithAi,
  prepareAttachedAiDocument,
  type AiExtractedImportRow,
  type AttachedAiDocument,
} from '../../lib/aiService';

interface ImportCenterModalProps {
  open: boolean;
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  initialEntity?: ImportEntityType;
  onClose: () => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}

const IMPORT_META: Record<ImportEntityType, { label: string; desc: string; headers: string[]; sample: string[] }> = {
  PRODUCTS: {
    label: 'Catálogo de Productos',
    desc: 'SKU, Rubro/Categoría, Descripción, UDM, IVA (0/16), Costo USD, Stock Mínimo y Stock Actual.',
    headers: ['SKU', 'CATEGORIA', 'DESCRIPCION', 'UDM', 'IVA', 'COSTO_USD', 'MIN_STOCK', 'STOCK_ACTUAL', 'ESPECIFICACIONES'],
    sample: ['QUI-001', 'PRODUCTOS_LIMPIEZA', 'Desinfectante Concentrado Pino 5L', 'GLN', '16', '8.50', '10', '45', 'Presentación galón'],
  },
  SUPPLIER_PRICES: {
    label: 'Precios por Proveedor',
    desc: 'Matriz SKU + Nombre Proveedor + Precio USD + Incluye IVA (SI/NO) + Presentación.',
    headers: ['SKU', 'DESCRIPCION', 'PROVEEDOR', 'PRECIO_USD', 'INCLUYE_IVA', 'PRESENTACION', 'NOTAS'],
    sample: ['QUI-001', 'Desinfectante Concentrado Pino 5L', 'DISTRIBUIDORA DEMO CA', '8.20', 'NO', 'Galón 5L', 'Vigencia 15 días'],
  },
  SUPPLIERS: {
    label: 'Directorio de Proveedores',
    desc: 'Nombre, RIF, Condición Pago, Logística, Mínimo Delivery, Flete, Corredor y Teléfono.',
    headers: ['NOMBRE', 'RIF', 'PAGO', 'INCLUYE_IVA', 'MIN_ORDEN_USD', 'LOGISTICA', 'FLETE_USD', 'CORREDOR', 'TELEFONO', 'DIRECCION'],
    sample: ['DISTRIBUIDORA DEMO CA', 'J-31261844-2', 'CREDITO 15 DIAS', 'NO', '150', 'DELIVERY_GRATIS', '0', 'Guarenas-Caracas', '0412-0000000', 'Boleíta Norte'],
  },
  CLIENT_DOTATIONS: {
    label: 'Dotaciones Clientes (MRP)',
    desc: 'Cliente/Sede, SKU Producto, Descripción, Cantidad Mensual y Frecuencia.',
    headers: ['CLIENTE', 'SKU', 'DESCRIPCION', 'CANTIDAD_MENSUAL', 'FRECUENCIA'],
    sample: ['FARMATODO SEDE PRINCIPAL', 'QUI-001', 'Desinfectante Concentrado Pino 5L', '12', 'MENSUAL'],
  },
  WORKERS: {
    label: 'Trabajadores (RRHH y EPP)',
    desc: 'Cédula, Nombre Completo, Cargo, Centro de Trabajo, Estado (ACTIVO/RETIRADO) y Tallas.',
    headers: ['CEDULA', 'NOMBRE', 'CARGO', 'CENTRO_TRABAJO', 'ESTADO', 'CAMISA', 'PANTALON', 'CALZADO'],
    sample: ['V-20123456', 'JUAN CARLOS PEREZ', 'OPERARIO LIMPIEZA', 'SEDE CENTRO', 'ACTIVO', 'M', '32', '42'],
  },
  MACHINERY: {
    label: 'Inventario de Maquinarias',
    desc: 'Código Nuevo, Código Anterior, Categoría/Servicio, Descripción, Modelo, Ubicación y Estado.',
    headers: ['CODIGO', 'CODIGO_ANTERIOR', 'CATEGORIA', 'DESCRIPCION', 'MODELO', 'CANTIDAD', 'UBICACION', 'ESTADO', 'OBSERVACIONES'],
    sample: ['MAQ-001', 'OLD-12', 'PULIDORA', 'Pulidora Industrial 17"', 'Karcher BDS', '1', 'ALMACEN CENTRAL', 'OPERATIVA', 'Cable revisado'],
  },
};

function findColIndex(headers: string[], candidates: string[]): number {
  const normHeaders = headers.map((h) => normalizeSearch(h).toUpperCase().replace(/[^A-Z0-9]/g, ''));
  for (const cand of candidates) {
    const clean = normalizeSearch(cand).toUpperCase().replace(/[^A-Z0-9]/g, '');
    const exact = normHeaders.findIndex((h) => h === clean);
    if (exact >= 0) return exact;
    const partial = normHeaders.findIndex((h) => h.includes(clean));
    if (partial >= 0) return partial;
  }
  return -1;
}

function parseBool(v: unknown): boolean {
  const s = normalizeSearch(v).toUpperCase();
  return s === 'SI' || s === 'YES' || s === 'TRUE' || s === '1' || s === 'INCLUIDO';
}

function parseNum(v: unknown, fallback = 0): number {
  const clean = String(v ?? '').replace(/[^0-9.,-]/g, '').replace(',', '.');
  const n = Number(clean);
  return Number.isFinite(n) ? n : fallback;
}

function normalizeFrequency(raw: string): string {
  const f = normalizeSearch(raw || 'MENSUAL').toUpperCase();
  if (['MENSUAL', 'BIMESTRAL', 'TRIMESTRAL', 'CUATRIMESTRAL', 'SEMESTRAL', 'ANUAL'].includes(f)) return f;
  if (f.includes('BIMES')) return 'BIMESTRAL';
  if (f.includes('TRIM')) return 'TRIMESTRAL';
  if (f.includes('CUATR')) return 'CUATRIMESTRAL';
  if (f.includes('SEMES')) return 'SEMESTRAL';
  if (f.includes('ANU')) return 'ANUAL';
  return 'MENSUAL';
}

export function ImportCenterModal({
  open,
  db,
  user,
  role,
  snapshot,
  initialEntity = 'PRODUCTS',
  onClose,
  onNotify,
}: ImportCenterModalProps) {
  const [mode, setMode] = useState<'CLASSIC' | 'AI'>('CLASSIC');
  const [entityType, setEntityType] = useState<ImportEntityType>(initialEntity);
  const [fileName, setFileName] = useState('');
  const [sheets, setSheets] = useState<Record<string, string[][]>>({});
  const [selectedSheet, setSelectedSheet] = useState('');
  const [importing, setImporting] = useState(false);

  // AI Multimodal state
  const [aiDoc, setAiDoc] = useState<AttachedAiDocument | null>(null);
  const [aiLoading, setAiLoading] = useState(false);
  const [aiSummary, setAiSummary] = useState('');
  const [aiWarnings, setAiWarnings] = useState<string[]>([]);
  const [aiRows, setAiRows] = useState<AiExtractedImportRow[]>([]);

  useEffect(() => {
    if (open) {
      setEntityType(initialEntity);
    }
  }, [open, initialEntity]);

  const meta = IMPORT_META[entityType];
  const sheetNames = Object.keys(sheets);
  const rows = sheets[selectedSheet] || [];
  const headerRow = rows[0] || [];
  const dataRows = useMemo(
    () => rows.slice(1).filter((r) => r.some((c) => String(c ?? '').trim().length > 0)),
    [rows]
  );

  const existingHints = useMemo(() => {
    const cid = snapshot.activeCompany?.id || '';
    if (entityType === 'PRODUCTS') {
      return snapshot.products.filter((p) => p.companyId === cid).map((p) => `${p.sku}: ${p.description}`);
    }
    if (entityType === 'SUPPLIERS') {
      return snapshot.suppliers.map((s) => `${s.name} (${s.rif})`);
    }
    if (entityType === 'SUPPLIER_PRICES') {
      return snapshot.suppliers.map((s) => s.name);
    }
    if (entityType === 'CLIENT_DOTATIONS') {
      return snapshot.clients.filter((c) => c.companyId === cid).map((c) => c.name);
    }
    if (entityType === 'WORKERS') {
      return snapshot.workers.filter((w) => w.companyId === cid).map((w) => `${w.cedula} ${w.fullName}`);
    }
    return snapshot.machineryAssets.filter((m) => m.companyId === cid).map((m) => `${m.code}: ${m.description}`);
  }, [entityType, snapshot]);

  const handleClassicFile = async (file: File) => {
    setFileName(file.name);
    const buf = await file.arrayBuffer();
    const wb = XLSX.read(buf, { type: 'array' });
    const parsed: Record<string, string[][]> = {};
    for (const sName of wb.SheetNames) {
      const sheet = wb.Sheets[sName];
      const aoa = XLSX.utils.sheet_to_json<string[]>(sheet, { header: 1, raw: false, defval: '' });
      parsed[sName] = aoa.map((r) => r.map((c) => String(c ?? '').trim()));
    }
    setSheets(parsed);
    setSelectedSheet(wb.SheetNames[0] || '');
  };

  const handleAiFile = async (file: File) => {
    setAiLoading(true);
    setAiSummary('');
    setAiWarnings([]);
    setAiRows([]);
    try {
      const prepared = await prepareAttachedAiDocument(file);
      setAiDoc(prepared);
      const res = await extractImportRowsWithAi({
        entityType,
        document: prepared,
        existingHints,
      });
      setAiSummary(res.summary);
      setAiWarnings(res.warnings);
      setAiRows(res.rows);
      if (res.rows.length === 0) {
        onNotify('La IA analizó el archivo pero no encontró filas estructuradas para este módulo.', 'error');
      } else {
        onNotify(`Gemini IA extrajo ${res.rows.length} registros listos para revisar e importar.`);
      }
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error analizando el archivo con IA.', 'error');
    } finally {
      setAiLoading(false);
    }
  };

  const handleDownloadTemplate = () => {
    const csv = [meta.headers.join(','), meta.sample.join(',')].join('\n');
    downloadTextFile(`plantilla_${entityType.toLowerCase()}.csv`, '\uFEFF' + csv, 'text/csv;charset=utf-8;');
  };

  const executeClassicImport = async () => {
    const wsId = snapshot.workspace?.id;
    const company: Company | null = snapshot.activeCompany;
    if (!wsId || !company) {
      onNotify('Selecciona un proyecto y empresa activa antes de importar.', 'error');
      return;
    }
    if (dataRows.length === 0) {
      onNotify('El archivo no contiene filas válidas para importar.', 'error');
      return;
    }

    setImporting(true);
    try {
      const batch = writeBatch(db);
      let ops = 0;

      if (entityType === 'PRODUCTS') {
        const iSku = findColIndex(headerRow, ['SKU', 'CODIGO']);
        const iDesc = findColIndex(headerRow, ['DESCRIPCION', 'NOMBRE', 'PRODUCTO']);
        const iCat = findColIndex(headerRow, ['CATEGORIA', 'RUBRO']);
        const iUom = findColIndex(headerRow, ['UDM', 'UNIDAD']);
        const iIva = findColIndex(headerRow, ['IVA']);
        const iCost = findColIndex(headerRow, ['COSTO', 'PRECIO']);
        const iMin = findColIndex(headerRow, ['MIN', 'MINIMO']);
        const iStk = findColIndex(headerRow, ['STOCK', 'EXISTENCIA', 'CANTIDAD']);
        const iSpc = findColIndex(headerRow, ['ESPEC', 'OBS', 'NOTA']);

        for (const r of dataRows) {
          const sku = (r[iSku >= 0 ? iSku : 0] || '').toUpperCase().trim();
          const desc = (r[iDesc >= 0 ? iDesc : 2] || '').trim();
          if (!sku || desc.length < 2) continue;
          const existing = snapshot.products.find(
            (p) => p.companyId === company.id && p.sku.toUpperCase() === sku
          );
          const payload = {
            sku,
            category: (iCat >= 0 ? r[iCat] : 'GENERAL') || 'GENERAL',
            description: desc,
            uom: (iUom >= 0 ? r[iUom] : 'UND').toUpperCase() || 'UND',
            ivaPercent: parseNum(iIva >= 0 ? r[iIva] : 16, 16) === 0 ? 0 : 16,
            averageCostUsd: Math.max(0, parseNum(iCost >= 0 ? r[iCost] : 0, 0)),
            minStock: Math.max(0, parseNum(iMin >= 0 ? r[iMin] : 0, 0)),
            currentStock: Math.max(0, parseNum(iStk >= 0 ? r[iStk] : 0, 0)),
            specs: (iSpc >= 0 ? r[iSpc] : '').slice(0, 200),
            updatedAt: serverTimestamp(),
          };
          if (existing) {
            batch.update(doc(db, 'workspaces', wsId, 'products', existing.id), payload);
          } else {
            batch.set(doc(db, 'workspaces', wsId, 'products', makeSafeId('prd')), {
              ...payload,
              userId: user.uid,
              companyId: company.id,
              createdAt: serverTimestamp(),
            });
          }
          ops++;
        }
      } else if (entityType === 'SUPPLIER_PRICES') {
        const iSku = findColIndex(headerRow, ['SKU', 'CODIGO']);
        const iDesc = findColIndex(headerRow, ['DESCRIPCION', 'PRODUCTO']);
        const iSup = findColIndex(headerRow, ['PROVEEDOR', 'SUPPLIER']);
        const iPrice = findColIndex(headerRow, ['PRECIO', 'COSTO', 'USD']);
        const iIva = findColIndex(headerRow, ['IVA', 'INCLUYE']);
        const iPres = findColIndex(headerRow, ['PRESENTACION']);
        const iNotes = findColIndex(headerRow, ['NOTA', 'OBS']);

        for (const r of dataRows) {
          const sku = (r[iSku >= 0 ? iSku : 0] || '').toUpperCase().trim();
          const supName = (r[iSup >= 0 ? iSup : 2] || '').trim();
          if (!sku || !supName) continue;
          const sup = snapshot.suppliers.find((s) => normalizeSearch(s.name) === normalizeSearch(supName));
          batch.set(doc(db, 'workspaces', wsId, 'supplier_prices', makeSafeId('spr')), {
            userId: user.uid,
            productSku: sku,
            productDescription: (iDesc >= 0 ? r[iDesc] : sku) || sku,
            supplierId: sup?.id || makeSafeId('sup'),
            supplierName: sup?.name || supName,
            unitPriceUsd: Math.max(0, parseNum(iPrice >= 0 ? r[iPrice] : 0, 0)),
            includesIva: parseBool(iIva >= 0 ? r[iIva] : false),
            presentation: (iPres >= 0 ? r[iPres] : '').slice(0, 80),
            notes: (iNotes >= 0 ? r[iNotes] : '').slice(0, 200),
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
          ops++;
        }
      } else if (entityType === 'SUPPLIERS') {
        const iName = findColIndex(headerRow, ['NOMBRE', 'PROVEEDOR']);
        const iRif = findColIndex(headerRow, ['RIF']);
        const iPay = findColIndex(headerRow, ['PAGO', 'CREDITO']);
        const iIva = findColIndex(headerRow, ['IVA']);
        const iMin = findColIndex(headerRow, ['MIN']);
        const iLog = findColIndex(headerRow, ['LOGISTICA']);
        const iFl = findColIndex(headerRow, ['FLETE']);
        const iCor = findColIndex(headerRow, ['CORREDOR']);
        const iTel = findColIndex(headerRow, ['TEL', 'PHONE']);
        const iDir = findColIndex(headerRow, ['DIR', 'ADDRESS']);

        for (const r of dataRows) {
          const name = (r[iName >= 0 ? iName : 0] || '').trim();
          if (name.length < 2) continue;
          const rawLog = normalizeSearch(iLog >= 0 ? r[iLog] : '').toUpperCase();
          const logisticsMode = rawLog.includes('RETIRO')
            ? 'RETIRO_PROPIO'
            : rawLog.includes('FLETE')
              ? 'FLETE_FIJO'
              : 'DELIVERY_GRATIS';
          batch.set(doc(db, 'workspaces', wsId, 'suppliers', makeSafeId('sup')), {
            userId: user.uid,
            name,
            rif: (iRif >= 0 ? r[iRif] : 'J-00000000-0').toUpperCase() || 'J-00000000-0',
            paymentTerms: (iPay >= 0 ? r[iPay] : 'CONTADO') || 'CONTADO',
            pricesIncludeIva: parseBool(iIva >= 0 ? r[iIva] : false),
            minOrderUsd: Math.max(0, parseNum(iMin >= 0 ? r[iMin] : 0, 0)),
            logisticsMode,
            fixedFreightUsd: Math.max(0, parseNum(iFl >= 0 ? r[iFl] : 0, 0)),
            corridor: iCor >= 0 ? r[iCor] : '',
            distanceKm: 0,
            travelMinutes: 0,
            phone: iTel >= 0 ? r[iTel] : '',
            address: iDir >= 0 ? r[iDir] : '',
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
          ops++;
        }
      } else if (entityType === 'CLIENT_DOTATIONS') {
        const iCli = findColIndex(headerRow, ['CLIENTE', 'SEDE']);
        const iSku = findColIndex(headerRow, ['SKU', 'CODIGO']);
        const iDesc = findColIndex(headerRow, ['DESCRIPCION', 'PRODUCTO']);
        const iQty = findColIndex(headerRow, ['CANTIDAD', 'MENSUAL', 'QTY']);
        const iFreq = findColIndex(headerRow, ['FRECUENCIA']);

        for (const r of dataRows) {
          const clientName = (r[iCli >= 0 ? iCli : 0] || '').trim();
          const sku = (r[iSku >= 0 ? iSku : 1] || '').toUpperCase().trim();
          if (!clientName || !sku) continue;
          const cli = snapshot.clients.find(
            (c) => c.companyId === company.id && normalizeSearch(c.name) === normalizeSearch(clientName)
          );
          batch.set(doc(db, 'workspaces', wsId, 'client_dotations', makeSafeId('dot')), {
            userId: user.uid,
            companyId: company.id,
            clientId: cli?.id || makeSafeId('cli'),
            clientName: cli?.name || clientName,
            productSku: sku,
            productDescription: (iDesc >= 0 ? r[iDesc] : sku) || sku,
            monthlyQuantity: Math.max(0.1, parseNum(iQty >= 0 ? r[iQty] : 1, 1)),
            frequency: normalizeFrequency(iFreq >= 0 ? r[iFreq] : 'MENSUAL'),
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
          ops++;
        }
      } else if (entityType === 'WORKERS') {
        const iCed = findColIndex(headerRow, ['CEDULA', 'CI']);
        const iName = findColIndex(headerRow, ['NOMBRE', 'TRABAJADOR']);
        const iRole = findColIndex(headerRow, ['CARGO', 'ROL']);
        const iCtr = findColIndex(headerRow, ['CENTRO', 'SEDE']);
        const iEst = findColIndex(headerRow, ['ESTADO']);
        const iCam = findColIndex(headerRow, ['CAMISA']);
        const iPan = findColIndex(headerRow, ['PANTALON']);
        const iCal = findColIndex(headerRow, ['CALZADO', 'BOTA']);

        for (const r of dataRows) {
          const ced = (r[iCed >= 0 ? iCed : 0] || '').toUpperCase().trim();
          const name = (r[iName >= 0 ? iName : 1] || '').toUpperCase().trim();
          if (!ced || name.length < 2) continue;
          const rawSt = normalizeSearch(iEst >= 0 ? r[iEst] : 'ACTIVO').toUpperCase();
          batch.set(doc(db, 'workspaces', wsId, 'workers', makeSafeId('wrk')), {
            userId: user.uid,
            companyId: company.id,
            companyName: company.name,
            cedula: ced,
            fullName: name,
            role: (iRole >= 0 ? r[iRole] : 'OPERARIO').toUpperCase() || 'OPERARIO',
            workCenter: (iCtr >= 0 ? r[iCtr] : company.shortName) || company.shortName,
            status: rawSt.includes('RETIR') ? 'RETIRADO' : 'ACTIVO',
            hireDate: todayIso(),
            exitDate: '',
            shirtSize: iCam >= 0 ? r[iCam] : '',
            pantsSize: iPan >= 0 ? r[iPan] : '',
            bootSize: iCal >= 0 ? r[iCal] : '',
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
          ops++;
        }
      } else if (entityType === 'MACHINERY') {
        const iCod = findColIndex(headerRow, ['CODIGO', 'NUEVO']);
        const iOld = findColIndex(headerRow, ['ANTERIOR']);
        const iCat = findColIndex(headerRow, ['CATEGORIA', 'SERVICIO']);
        const iDesc = findColIndex(headerRow, ['DESCRIPCION']);
        const iMod = findColIndex(headerRow, ['MODELO']);
        const iQty = findColIndex(headerRow, ['CANTIDAD']);
        const iLoc = findColIndex(headerRow, ['UBICACION', 'SEDE']);
        const iEst = findColIndex(headerRow, ['ESTADO']);
        const iObs = findColIndex(headerRow, ['OBS']);

        for (const r of dataRows) {
          const code = (r[iCod >= 0 ? iCod : 0] || '').toUpperCase().trim();
          const desc = (r[iDesc >= 0 ? iDesc : 3] || '').trim();
          if (!code || desc.length < 2) continue;
          const rawSt = normalizeSearch(iEst >= 0 ? r[iEst] : '').toUpperCase();
          const status = rawSt.includes('SIN')
            ? 'SIN_REPARACION'
            : rawSt.includes('REPARAR')
              ? 'POR_REPARAR'
              : 'OPERATIVA';
          batch.set(doc(db, 'workspaces', wsId, 'machinery_assets', makeSafeId('maq')), {
            userId: user.uid,
            companyId: company.id,
            code,
            previousCode: iOld >= 0 ? r[iOld] : '',
            category: (iCat >= 0 ? r[iCat] : 'MAQUINARIA') || 'MAQUINARIA',
            description: desc,
            model: iMod >= 0 ? r[iMod] : '',
            quantity: Math.max(1, Math.round(parseNum(iQty >= 0 ? r[iQty] : 1, 1))),
            currentLocation: (iLoc >= 0 ? r[iLoc] : company.warehouseName) || company.warehouseName || 'ALMACEN CENTRAL',
            status,
            observations: iObs >= 0 ? r[iObs] : '',
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
          ops++;
        }
      }

      if (ops === 0) {
        onNotify('No se encontraron registros válidos con las columnas requeridas.', 'error');
        setImporting(false);
        return;
      }

      await batch.commit();
      await logAudit(db, wsId, user, company.id, role, 'IMPORTADOR', 'IMPORTACION_MASIVA', fileName || entityType, `${ops} filas importadas en ${meta.label}`);
      onNotify(`Importación completada: ${ops} registros sincronizados a Firebase.`);
      onClose();
    } catch (e) {
      onNotify(e instanceof Error ? e.message : 'Error importando archivo.', 'error');
    } finally {
      setImporting(false);
    }
  };

  const executeAiImport = async () => {
    const wsId = snapshot.workspace?.id;
    const company: Company | null = snapshot.activeCompany;
    if (!wsId || !company) {
      onNotify('Selecciona un proyecto y empresa activa antes de importar.', 'error');
      return;
    }
    if (aiRows.length === 0) {
      onNotify('No hay filas extraídas por IA para importar.', 'error');
      return;
    }

    setImporting(true);
    try {
      const batch = writeBatch(db);
      let ops = 0;

      for (const r of aiRows) {
        if (entityType === 'PRODUCTS') {
          const sku = (r.code || makeSafeId('SKU').slice(0, 10)).toUpperCase().trim();
          const desc = (r.name || '').trim();
          if (!desc) continue;
          const existing = snapshot.products.find(
            (p) => p.companyId === company.id && p.sku.toUpperCase() === sku
          );
          const payload = {
            sku,
            category: r.category || 'GENERAL',
            description: desc,
            uom: (r.uom || 'UND').toUpperCase(),
            ivaPercent: r.ivaPercent === 0 ? 0 : 16,
            averageCostUsd: Math.max(0, Number(r.amount) || 0),
            minStock: Math.max(0, Number(r.minQty) || 0),
            currentStock: Math.max(0, Number(r.stockQty) || 0),
            specs: (r.extra1 || '').slice(0, 200),
            updatedAt: serverTimestamp(),
          };
          if (existing) {
            batch.update(doc(db, 'workspaces', wsId, 'products', existing.id), payload);
          } else {
            batch.set(doc(db, 'workspaces', wsId, 'products', makeSafeId('prd')), {
              ...payload,
              userId: user.uid,
              companyId: company.id,
              createdAt: serverTimestamp(),
            });
          }
          ops++;
        } else if (entityType === 'SUPPLIER_PRICES') {
          const sku = (r.code || '').toUpperCase().trim();
          const supName = (r.extra1 || '').trim();
          if (!sku || !supName) continue;
          const sup = snapshot.suppliers.find((s) => normalizeSearch(s.name) === normalizeSearch(supName));
          batch.set(doc(db, 'workspaces', wsId, 'supplier_prices', makeSafeId('spr')), {
            userId: user.uid,
            productSku: sku,
            productDescription: r.name || sku,
            supplierId: sup?.id || makeSafeId('sup'),
            supplierName: sup?.name || supName,
            unitPriceUsd: Math.max(0, Number(r.amount) || 0),
            includesIva: Boolean(r.includesIva),
            presentation: (r.uom || '').slice(0, 80),
            notes: (r.extra2 || '').slice(0, 200),
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
          ops++;
        } else if (entityType === 'SUPPLIERS') {
          const name = (r.name || '').trim();
          if (name.length < 2) continue;
          batch.set(doc(db, 'workspaces', wsId, 'suppliers', makeSafeId('sup')), {
            userId: user.uid,
            name,
            rif: (r.code || 'J-00000000-0').toUpperCase(),
            paymentTerms: r.uom || 'CONTADO',
            pricesIncludeIva: Boolean(r.includesIva),
            minOrderUsd: Math.max(0, Number(r.amount) || 0),
            logisticsMode: Number(r.stockQty) > 0 ? 'FLETE_FIJO' : 'DELIVERY_GRATIS',
            fixedFreightUsd: Math.max(0, Number(r.stockQty) || 0),
            corridor: r.category || '',
            distanceKm: Math.max(0, Number(r.minQty) || 0),
            travelMinutes: 0,
            phone: r.extra1 || '',
            address: r.extra2 || '',
            mapsUrl: r.extra3 || '',
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
          ops++;
        } else if (entityType === 'CLIENT_DOTATIONS') {
          const clientName = (r.code || '').trim();
          const sku = (r.secondaryCode || '').toUpperCase().trim();
          if (!clientName || !sku) continue;
          const cli = snapshot.clients.find(
            (c) => c.companyId === company.id && normalizeSearch(c.name) === normalizeSearch(clientName)
          );
          batch.set(doc(db, 'workspaces', wsId, 'client_dotations', makeSafeId('dot')), {
            userId: user.uid,
            companyId: company.id,
            clientId: cli?.id || makeSafeId('cli'),
            clientName: cli?.name || clientName,
            productSku: sku,
            productDescription: r.name || sku,
            monthlyQuantity: Math.max(0.1, Number(r.amount) || 1),
            frequency: normalizeFrequency(r.category || 'MENSUAL'),
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
          ops++;
        } else if (entityType === 'WORKERS') {
          const ced = (r.code || '').toUpperCase().trim();
          const name = (r.name || '').toUpperCase().trim();
          if (!ced || name.length < 2) continue;
          const [pants = '', boot = ''] = (r.extra3 || '').split('|').map((x) => x.trim());
          batch.set(doc(db, 'workspaces', wsId, 'workers', makeSafeId('wrk')), {
            userId: user.uid,
            companyId: company.id,
            companyName: company.name,
            cedula: ced,
            fullName: name,
            role: (r.category || 'OPERARIO').toUpperCase(),
            workCenter: r.uom || company.shortName,
            status: normalizeSearch(r.extra2).toUpperCase().includes('RETIR') ? 'RETIRADO' : 'ACTIVO',
            hireDate: todayIso(),
            exitDate: '',
            shirtSize: r.secondaryCode || '',
            pantsSize: pants,
            bootSize: boot,
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
          ops++;
        } else if (entityType === 'MACHINERY') {
          const code = (r.code || '').toUpperCase().trim();
          const desc = (r.name || '').trim();
          if (!code || desc.length < 2) continue;
          const rawSt = normalizeSearch(r.extra2).toUpperCase();
          const status = rawSt.includes('SIN')
            ? 'SIN_REPARACION'
            : rawSt.includes('REPARAR')
              ? 'POR_REPARAR'
              : 'OPERATIVA';
          batch.set(doc(db, 'workspaces', wsId, 'machinery_assets', makeSafeId('maq')), {
            userId: user.uid,
            companyId: company.id,
            code,
            previousCode: r.secondaryCode || '',
            category: r.category || 'MAQUINARIA',
            description: desc,
            model: r.uom || '',
            quantity: Math.max(1, Math.round(Number(r.stockQty) || 1)),
            currentLocation: r.extra1 || company.warehouseName || 'ALMACEN CENTRAL',
            status,
            observations: r.extra3 || '',
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
          ops++;
        }
      }

      if (ops === 0) {
        onNotify('No hubo filas válidas para sincronizar.', 'error');
        setImporting(false);
        return;
      }

      await batch.commit();
      await logAudit(
        db,
        wsId,
        user,
        company.id,
        role,
        'IMPORTADOR_IA',
        'IMPORTACION_MULTIMODAL_IA',
        aiDoc?.fileName || entityType,
        `${ops} registros extraídos con Gemini IA en ${meta.label}`
      );
      onNotify(`Importación IA completada: ${ops} registros sincronizados a Firebase.`);
      setAiRows([]);
      setAiDoc(null);
      onClose();
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error sincronizando filas extraídas.', 'error');
    } finally {
      setImporting(false);
    }
  };

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm">
      <div className="flex max-h-[92vh] w-full max-w-4xl flex-col overflow-hidden rounded-2xl border border-kalpe-border bg-white shadow-2xl dark:border-slate-700 dark:bg-slate-900">
        <div className="flex items-center justify-between border-b border-kalpe-border px-5 py-3.5 dark:border-slate-800">
          <div className="flex items-center gap-2">
            {mode === 'AI' ? (
              <Sparkles className="h-5 w-5 text-kalpe-teal" />
            ) : (
              <FileSpreadsheet className="h-5 w-5 text-kalpe-teal" />
            )}
            <div>
              <h3 className="text-sm font-extrabold text-slate-900 dark:text-slate-100">
                Centro de Importación Masiva (Excel / CSV + Extractor IA Multimodal)
              </h3>
              <p className="text-[11px] text-kalpe-inkMuted">
                Las 6 entidades oficiales de Kalpe APK · Soporta plantillas estructuradas o extracción inteligente desde PDF, fotos y excels
              </p>
            </div>
          </div>
          <button type="button" onClick={onClose} className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800">
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="space-y-4 overflow-y-auto p-5">
          {/* Mode Switcher */}
          <div className="grid grid-cols-2 gap-2 rounded-2xl bg-slate-100 p-1 dark:bg-slate-800">
            <button
              type="button"
              onClick={() => setMode('CLASSIC')}
              className={`inline-flex items-center justify-center gap-2 rounded-xl px-3 py-2 text-xs font-extrabold transition ${
                mode === 'CLASSIC'
                  ? 'bg-white text-kalpe-navy shadow dark:bg-slate-900 dark:text-white'
                  : 'text-slate-600 dark:text-slate-300'
              }`}
            >
              <FileSpreadsheet className="h-4 w-4 text-kalpe-teal" /> Excel / CSV Clásico
            </button>
            <button
              type="button"
              onClick={() => setMode('AI')}
              className={`inline-flex items-center justify-center gap-2 rounded-xl px-3 py-2 text-xs font-extrabold transition ${
                mode === 'AI'
                  ? 'bg-gradient-to-r from-kalpe-navy to-kalpe-teal text-white shadow'
                  : 'text-slate-600 dark:text-slate-300'
              }`}
            >
              <Sparkles className="h-4 w-4" /> Extractor Inteligente IA (PDF / Foto / Excel)
            </button>
          </div>

          {/* Entity Picker */}
          <div className="grid gap-2 sm:grid-cols-3">
            {(Object.keys(IMPORT_META) as ImportEntityType[]).map((key) => (
              <button
                key={key}
                type="button"
                onClick={() => {
                  setEntityType(key);
                  setAiRows([]);
                  setAiSummary('');
                  setAiWarnings([]);
                }}
                className={`rounded-xl border px-3 py-2 text-left text-xs font-bold transition ${
                  entityType === key
                    ? 'border-kalpe-teal bg-kalpe-tealSoft/60 text-kalpe-teal dark:bg-teal-950/40'
                    : 'border-kalpe-border hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800'
                }`}
              >
                {IMPORT_META[key].label}
              </button>
            ))}
          </div>

          {mode === 'CLASSIC' ? (
            <>
              <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-100 p-3 text-xs dark:bg-slate-800">
                <span>{meta.desc}</span>
                <button
                  type="button"
                  onClick={handleDownloadTemplate}
                  className="inline-flex items-center gap-1.5 rounded-lg bg-white px-3 py-1.5 font-bold text-kalpe-navy shadow-sm dark:bg-slate-700 dark:text-slate-100"
                >
                  <Download className="h-3.5 w-3.5" /> Descargar Plantilla CSV
                </button>
              </div>

              <label className="flex cursor-pointer flex-col items-center justify-center rounded-2xl border-2 border-dashed border-kalpe-border bg-slate-50/70 p-6 text-center transition hover:border-kalpe-teal dark:border-slate-700 dark:bg-slate-800/40">
                <Upload className="mb-2 h-7 w-7 text-kalpe-teal" />
                <div className="text-xs font-bold">{fileName ? `Archivo cargado: ${fileName}` : 'Haz clic para cargar archivo .XLSX o .CSV'}</div>
                <div className="mt-1 text-[11px] text-kalpe-inkMuted">Soporta múltiples hojas Excel y CSV con punto y coma o coma</div>
                <input
                  type="file"
                  accept=".xlsx,.xls,.csv"
                  className="hidden"
                  onChange={(e) => e.target.files?.[0] && void handleClassicFile(e.target.files[0])}
                />
              </label>

              {sheetNames.length > 1 && (
                <div className="flex items-center gap-2 text-xs">
                  <span className="font-bold">Hoja Excel:</span>
                  <select
                    value={selectedSheet}
                    onChange={(e) => setSelectedSheet(e.target.value)}
                    className="rounded-xl border border-kalpe-border bg-white px-3 py-1.5 font-semibold dark:border-slate-700 dark:bg-slate-800"
                  >
                    {sheetNames.map((n) => (
                      <option key={n} value={n}>{n}</option>
                    ))}
                  </select>
                </div>
              )}

              {dataRows.length > 0 && (
                <div className="rounded-xl border border-kalpe-border dark:border-slate-700">
                  <div className="flex items-center justify-between border-b border-kalpe-border bg-slate-50 px-3 py-2 text-xs font-bold dark:border-slate-700 dark:bg-slate-800">
                    <span>Vista Previa ({dataRows.length} registros detectados)</span>
                    <span className="inline-flex items-center gap-1 text-kalpe-teal">
                      <CheckCircle2 className="h-3.5 w-3.5" /> Listo para sincronizar
                    </span>
                  </div>
                  <div className="max-h-44 overflow-auto text-[11px]">
                    <table className="w-full">
                      <thead>
                        <tr className="bg-slate-100 dark:bg-slate-800/80">
                          {headerRow.slice(0, 6).map((h, i) => (
                            <th key={i} className="px-2 py-1.5 text-left font-bold">{h}</th>
                          ))}
                        </tr>
                      </thead>
                      <tbody>
                        {dataRows.slice(0, 8).map((r, ri) => (
                          <tr key={ri} className="border-t border-kalpe-border dark:border-slate-800">
                            {r.slice(0, 6).map((c, ci) => (
                              <td key={ci} className="px-2 py-1.5">{c || '—'}</td>
                            ))}
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
              )}
            </>
          ) : (
            <>
              <div className="rounded-xl border border-teal-500/30 bg-teal-50/70 p-3 text-xs text-teal-950 dark:bg-teal-950/30 dark:text-teal-100">
                <div className="font-extrabold">Extractor Inteligente Gemini IA (1:1 con Kalpe Android)</div>
                <div className="mt-0.5 text-[11px] opacity-90">
                  Sube una lista de precios en PDF, foto de catálogo, factura escaneada o archivo Excel/CSV con cualquier formato de columnas. Gemini IA leerá y normalizará cada fila para que la revises antes de guardar en Firebase.
                </div>
              </div>

              <label className="flex cursor-pointer flex-col items-center justify-center rounded-2xl border-2 border-dashed border-kalpe-teal/50 bg-teal-50/30 p-6 text-center transition hover:border-kalpe-teal dark:bg-teal-950/20">
                {aiLoading ? (
                  <>
                    <Loader2 className="mb-2 h-7 w-7 animate-spin text-kalpe-teal" />
                    <div className="text-xs font-extrabold text-kalpe-teal">Analizando documento con Gemini IA...</div>
                    <div className="mt-1 text-[11px] text-kalpe-inkMuted">Extrayendo tablas, códigos, precios y rubros</div>
                  </>
                ) : (
                  <>
                    <Sparkles className="mb-2 h-7 w-7 text-kalpe-teal" />
                    <div className="text-xs font-bold">
                      {aiDoc ? `Documento analizado: ${aiDoc.fileName} (clic para subir otro)` : 'Haz clic para subir PDF, Imagen (PNG/JPG), Excel o CSV'}
                    </div>
                    <div className="mt-1 text-[11px] text-kalpe-inkMuted">
                      Lectura multimodal real · Puedes editar o descartar cualquier fila antes de importar
                    </div>
                  </>
                )}
                <input
                  type="file"
                  disabled={aiLoading}
                  accept=".pdf,.png,.jpg,.jpeg,.webp,.xlsx,.xls,.csv,.txt"
                  className="hidden"
                  onChange={(e) => e.target.files?.[0] && void handleAiFile(e.target.files[0])}
                />
              </label>

              {aiSummary && (
                <div className="rounded-xl border border-kalpe-border bg-slate-50 p-3 text-xs dark:border-slate-700 dark:bg-slate-800/70">
                  <div className="font-bold text-slate-900 dark:text-slate-100">{aiSummary}</div>
                  {aiWarnings.length > 0 && (
                    <ul className="mt-1.5 space-y-1 text-[11px] text-amber-700 dark:text-amber-300">
                      {aiWarnings.map((w, i) => (
                        <li key={i} className="flex items-start gap-1.5">
                          <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                          <span>{w}</span>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              )}

              {aiRows.length > 0 && (
                <div className="rounded-xl border border-kalpe-border dark:border-slate-700">
                  <div className="flex items-center justify-between border-b border-kalpe-border bg-slate-50 px-3 py-2 text-xs font-bold dark:border-slate-700 dark:bg-slate-800">
                    <span>Revisión de Filas Extraídas por IA ({aiRows.length})</span>
                    <span className="inline-flex items-center gap-1 text-kalpe-teal">
                      <CheckCircle2 className="h-3.5 w-3.5" /> Editables antes de guardar
                    </span>
                  </div>
                  <div className="max-h-60 overflow-auto text-[11px]">
                    <table className="w-full">
                      <thead>
                        <tr className="bg-slate-100 dark:bg-slate-800/80">
                          <th className="px-2 py-1.5 text-left font-bold">Código / Ref</th>
                          <th className="px-2 py-1.5 text-left font-bold">Nombre / Descripción</th>
                          <th className="px-2 py-1.5 text-left font-bold">Categoría / Extra</th>
                          <th className="px-2 py-1.5 text-left font-bold">UDM</th>
                          <th className="px-2 py-1.5 text-right font-bold">Monto / Cant</th>
                          <th className="px-2 py-1.5 text-right font-bold">Stock</th>
                          <th className="px-2 py-1.5 text-center font-bold">Quitar</th>
                        </tr>
                      </thead>
                      <tbody>
                        {aiRows.map((row, idx) => (
                          <tr key={idx} className="border-t border-kalpe-border dark:border-slate-800">
                            <td className="px-2 py-1">
                              <input
                                value={row.code}
                                onChange={(e) =>
                                  setAiRows((prev) =>
                                    prev.map((x, i) => (i === idx ? { ...x, code: e.target.value } : x))
                                  )
                                }
                                className="w-24 rounded border border-kalpe-border bg-transparent px-1.5 py-0.5 font-mono"
                              />
                            </td>
                            <td className="px-2 py-1">
                              <input
                                value={row.name}
                                onChange={(e) =>
                                  setAiRows((prev) =>
                                    prev.map((x, i) => (i === idx ? { ...x, name: e.target.value } : x))
                                  )
                                }
                                className="w-44 rounded border border-kalpe-border bg-transparent px-1.5 py-0.5"
                              />
                            </td>
                            <td className="px-2 py-1 text-kalpe-inkMuted">
                              {row.category || row.extra1 || '—'}
                            </td>
                            <td className="px-2 py-1">{row.uom || '—'}</td>
                            <td className="px-2 py-1 text-right">
                              <input
                                type="number"
                                step="0.01"
                                value={row.amount}
                                onChange={(e) =>
                                  setAiRows((prev) =>
                                    prev.map((x, i) => (i === idx ? { ...x, amount: parseFloat(e.target.value) || 0 } : x))
                                  )
                                }
                                className="w-16 rounded border border-kalpe-border bg-transparent px-1.5 py-0.5 text-right font-mono"
                              />
                            </td>
                            <td className="px-2 py-1 text-right font-mono">{row.stockQty}</td>
                            <td className="px-2 py-1 text-center">
                              <button
                                type="button"
                                onClick={() => setAiRows((prev) => prev.filter((_, i) => i !== idx))}
                                className="rounded p-1 text-kalpe-crimson hover:bg-red-50 dark:hover:bg-red-950/30"
                                title="Descartar fila"
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                              </button>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
              )}
            </>
          )}
        </div>

        <div className="flex justify-end gap-2 border-t border-kalpe-border px-5 py-3 dark:border-slate-800">
          <button type="button" onClick={onClose} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-bold dark:border-slate-700">
            Cancelar
          </button>
          {mode === 'CLASSIC' ? (
            <button
              type="button"
              disabled={importing || dataRows.length === 0}
              onClick={() => void executeClassicImport()}
              className="rounded-xl bg-kalpe-navy px-4 py-2 text-xs font-bold text-white disabled:opacity-50"
            >
              {importing ? 'Sincronizando...' : `Importar ${dataRows.length} Registros`}
            </button>
          ) : (
            <button
              type="button"
              disabled={importing || aiLoading || aiRows.length === 0}
              onClick={() => void executeAiImport()}
              className="inline-flex items-center gap-1.5 rounded-xl bg-kalpe-teal px-4 py-2 text-xs font-bold text-white disabled:opacity-50"
            >
              <Sparkles className="h-3.5 w-3.5" />
              {importing ? 'Sincronizando...' : `Guardar ${aiRows.length} Filas IA en Firebase`}
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
