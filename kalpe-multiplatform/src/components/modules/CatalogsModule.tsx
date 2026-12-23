import React, { useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import QRCode from 'qrcode';
import {
  ArrowLeftRight,
  ChevronDown,
  ChevronUp,
  Download,
  Edit3,
  ExternalLink,
  FileSpreadsheet,
  History,
  ImagePlus,
  MapPin,
  MessageCircle,
  MessageSquare,
  Phone,
  Plus,
  Printer,
  QrCode,
  RefreshCw,
  Search,
  Sparkles,
  Store,
  Tag,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import type {
  ClientDotationItem,
  ClientSite,
  Company,
  DirectoryContact,
  ErpRole,
  ErpSnapshot,
  ImportEntityType,
  Product,
  SpecialServiceInventoryItem,
  Supplier,
  SupplierPriceEntry,
} from '../../lib/types';
import {
  adjustProductStock,
  createClientSite,
  createCompany,
  createGenericWorkspaceRecord,
  createOrUpdateSupplierPrice,
  createProduct,
  createSupplier,
  deleteClientSite,
  deleteGenericWorkspaceRecord,
  deleteProduct,
  deleteSupplier,
  deleteSupplierPrice,
  publishMarketListing,
  syncMarketVendorPricesToErp,
  updateClientSite,
  updateCompany,
  updateGenericWorkspaceRecord,
  updateProduct,
  updateSupplier,
  updateWorkspaceSettings,
} from '../../lib/erpService';
import {
  belongsToCompanyInviteCode,
  buildInventoryPreviewSheets,
  classifyProductRubro,
  dialPhoneNumber,
  encodeImageFileToLogoBase64,
  exportInventoryXlsx,
  exportRowsToCsv,
  formatQty,
  formatUsd,
  getCompanyScopedWorkers,
  INVENTORY_EXPORT_GROUPS,
  type InventoryExportGroup,
  normalizeSearch,
  openExternalLink,
  openWhatsAppChat,
  sendSmsMessage,
} from '../../lib/formatters';
import { formatFirestoreError, getRoleCapabilities } from '../../lib/permissions';
import {
  CompanyLogoBadge,
  ConfirmDialog,
  EmptyState,
  Field,
  ModalDialog,
  SearchFilterBar,
  SectionHeader,
  StatusBadge,
  TabPills,
  inputCls,
} from '../UiPrimitives';
import { LocationPinPickerModal } from '../tools/InteractiveMapComponents';
import { QrLabelModal } from '../tools/QrScannerModal';
import { UniversalExportModal } from '../tools/UniversalExportModal';
import {
  HAZARD_COMPATIBILITY_LABELS,
  INDUSTRY_PROFILES,
  SYSTEM_MODULE_CATALOG,
  resolveEffectiveProfileCode,
  resolveEnabledModules,
  type IndustryProfileCode,
} from '../../types/industrial';
import { POS_BUSINESS_SUBTYPES, type PosBusinessSubtype } from '../../types/pos';
import { uploadIndustrialPdf } from '../../services/industrialService';

interface Props {
  db: Firestore;
  user: User;
  role: ErpRole;
  snapshot: ErpSnapshot;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
  onRequestSwitchCompany?: (company: Company) => Promise<void>;
  onOpenImport?: (entity: ImportEntityType) => void;
  onNavigate?: (mod: import('../../lib/types').ErpModuleId) => void;
}

const DEFAULT_STOCK_CATEGORIES = [
  'Productos y Materiales',
  'Uniformes Nuevos',
  'Uniformes Usados',
  'EPP',
  'Oficina',
  'PRODUCTO QUIMICO',
  'MATERIAL DE LIMPIEZA',
  'MAQUINARIA',
  'FERRETERIA',
  'GENERAL',
];

type StockUnifiedBucket =
  | 'TODOS'
  | 'MATERIALES'
  | 'UNIFORMES_UN24'
  | 'UNIFORMES_UM24'
  | 'EPP'
  | 'OFICINA'
  | 'MAQUINARIA';

function classifyStockUnifiedCategory(p: Product): Exclude<StockUnifiedBucket, 'TODOS'> {
  const cat = (p.category || '').trim().toLowerCase();
  const sku = (p.sku || '').trim().toLowerCase();
  const specs = (p.specs || '').trim().toLowerCase();
  const desc = (p.description || '').trim().toLowerCase();
  const tag = `${cat} ${sku} ${specs}`;

  if (
    cat.includes('um24') ||
    cat.includes('unifu') ||
    sku.startsWith('um24') ||
    sku.startsWith('unifu') ||
    specs.includes('um24') ||
    specs.includes('unifu') ||
    (cat.includes('uniforme') && cat.includes('usad'))
  ) {
    return 'UNIFORMES_UM24';
  }
  if (
    cat.includes('un24') ||
    cat.includes('unifn') ||
    sku.startsWith('un24') ||
    sku.startsWith('unifn') ||
    specs.includes('un24') ||
    specs.includes('unifn') ||
    (cat.includes('uniforme') && !cat.includes('usad'))
  ) {
    return 'UNIFORMES_UN24';
  }
  if (cat.includes('epp') || sku.startsWith('epp-') || cat.includes('protecc') || cat.includes('seguridad')) {
    return 'EPP';
  }
  if (cat.includes('oficina') || cat.includes('papeler') || sku.startsWith('ofi-')) {
    return 'OFICINA';
  }
  if (cat.includes('maquin') || sku.startsWith('maq-')) {
    return 'MAQUINARIA';
  }
  const cleaningTokens = [
    'quim', 'quím', 'cloro', 'desinf', 'deterg', 'limpi', 'jabon', 'jabón',
    'mopa', 'escoba', 'bolsa', 'cera', 'coleto', 'esponja', 'microfibra',
    'trapo', 'papel higien', 'papel toalla', 'servilleta', 'toalla',
    'desengras', 'ambientador', 'hipoclor', 'suaviz', 'haragan', 'haragán',
    'tobo', 'cepillo', 'pala', 'recogedor', 'dispensador', 'atomizador',
    'galon', 'galón', 'acido', 'ácido', 'lavaplat', 'shampoo',
  ];
  if (cleaningTokens.some((tok) => desc.includes(tok) || cat.includes(tok))) {
    return 'MATERIALES';
  }
  if (cat && !cat.includes('general') && !cat.includes('sin cat')) {
    return 'MATERIALES';
  }
  if (
    ['bota de seguridad', 'botas de seguridad', 'casco', 'arnes', 'arnés', 'lente de seguridad', 'chaleco reflect', 'mascarilla', 'tapaboca', 'guante de nitrilo', 'guante carnaza'].some(
      (tok) => tag.includes(tok) || desc.includes(tok)
    )
  ) {
    return 'EPP';
  }
  if (['uniforme', 'chemise', 'braga industrial', 'pantalon jean', 'pantalón jean'].some((tok) => desc.includes(tok))) {
    return desc.includes('usad') || desc.includes('recuper') ? 'UNIFORMES_UM24' : 'UNIFORMES_UN24';
  }
  if (['resma', 'boligrafo', 'bolígrafo', 'carpeta', 'toner', 'tóner', 'grapadora', 'hoja carta', 'hoja oficio'].some((tok) => desc.includes(tok))) {
    return 'OFICINA';
  }
  return 'MATERIALES';
}

export const CatalogsModule: React.FC<Props> = ({
  db,
  user,
  role,
  snapshot,
  onNotify,
  onRequestSwitchCompany,
  onOpenImport,
  onNavigate,
}) => {
  const company = snapshot.activeCompany;
  const cid = company?.id || '';
  const bcvRate = snapshot.settings?.bcvRate || 45;

  const [tab, setTab] = useState<'inventory' | 'returnable' | 'suppliers' | 'clients' | 'companies'>('inventory');
  const [supplierSubView, setSupplierSubView] = useState<'directory' | 'prices'>('directory');
  const [supplierPriceFilterSupId, setSupplierPriceFilterSupId] = useState('TODOS');
  const [search, setSearch] = useState('');
  const [rubroFilter, setRubroFilter] = useState('TODOS');
  const [returnableStatusFilter, setReturnableStatusFilter] = useState<'TODOS' | 'DISPONIBLE' | 'EN_SERVICIO' | 'EN_REVISION'>('TODOS');
  const [lowOnly, setLowOnly] = useState(false);
  const [clientActiveFilter, setClientActiveFilter] = useState<'TODOS' | 'ACTIVOS' | 'INACTIVOS'>('TODOS');
  const [busy, setBusy] = useState(false);
  const [uploadingLogoCmpId, setUploadingLogoCmpId] = useState<string | null>(null);
  const [syncingMarketPrices, setSyncingMarketPrices] = useState(false);

  // Publish to Market B2B modal
  const [publishProd, setPublishProd] = useState<Product | null>(null);
  const [pubPriceUsd, setPubPriceUsd] = useState('');
  const [pubPriceMode, setPubPriceMode] = useState<'PUBLICO' | 'BAJO_COTIZACION'>('PUBLICO');
  const [pubIncludesIva, setPubIncludesIva] = useState(false);
  const [pubMinQty, setPubMinQty] = useState('1');
  const [pubValidUntil, setPubValidUntil] = useState('');

  // Multi-sheet Excel export modal & Universal Export modal
  const [exportModalOpen, setExportModalOpen] = useState(false);
  const [universalExportOpen, setUniversalExportOpen] = useState(false);
  const [exportGroup, setExportGroup] = useState<InventoryExportGroup>('ALL_SEPARATED');
  const [previewSheetIdx, setPreviewSheetIdx] = useState(0);

  // Modals
  const [prodModal, setProdModal] = useState(false);
  const [editProd, setEditProd] = useState<Product | null>(null);
  const [adjustProd, setAdjustProd] = useState<Product | null>(null);
  const [kardexProd, setKardexProd] = useState<Product | null>(null);
  const [delProd, setDelProd] = useState<Product | null>(null);
  const [qrProduct, setQrProduct] = useState<Product | null>(null);
  const [catManagerOpen, setCatManagerOpen] = useState(false);
  const [newCategoryName, setNewCategoryName] = useState('');

  // Returnable inventory modal
  const [retModal, setRetModal] = useState(false);
  const [editRet, setEditRet] = useState<SpecialServiceInventoryItem | null>(null);
  const [rCode, setRCode] = useState('');
  const [rName, setRName] = useState('');
  const [rCat, setRCat] = useState('HERRAMIENTA / EQUIPO');
  const [rUom, setRUom] = useState('UND');
  const [rTotal, setRTotal] = useState('1');
  const [rAvail, setRAvail] = useState('1');
  const [rVal, setRVal] = useState('0');
  const [rStatus, setRStatus] = useState<SpecialServiceInventoryItem['conditionStatus']>('DISPONIBLE');
  const [rNotes, setRNotes] = useState('');

  // Supplier price modal
  const [priceModal, setPriceModal] = useState(false);
  const [editPrice, setEditPrice] = useState<SupplierPriceEntry | null>(null);
  const [spSku, setSpSku] = useState('');
  const [spDesc, setSpDesc] = useState('');
  const [spSupId, setSpSupId] = useState('');
  const [spPrice, setSpPrice] = useState('0');
  const [spIva, setSpIva] = useState(false);
  const [spPres, setSpPres] = useState('');
  const [spNotes, setSpNotes] = useState('');

  // Company modal
  const [cmpModal, setCmpModal] = useState(false);
  const [editCmp, setEditCmp] = useState<Company | null>(null);
  const [qrCmp, setQrCmp] = useState<Company | null>(null);
  const [qrDataUrl, setQrDataUrl] = useState('');

  // Client modal
  const [cliModal, setCliModal] = useState(false);
  const [editCli, setEditCli] = useState<ClientSite | null>(null);
  const [delCli, setDelCli] = useState<ClientSite | null>(null);

  // Supplier modal
  const [supModal, setSupModal] = useState(false);
  const [editSup, setEditSup] = useState<Supplier | null>(null);
  const [delSup, setDelSup] = useState<Supplier | null>(null);

  // Map picker target
  const [pinTarget, setPinTarget] = useState<'COMPANY' | 'CLIENT' | 'SUPPLIER' | null>(null);

  // Product form
  const [pSku, setPSku] = useState('');
  const [pCat, setPCat] = useState('GENERAL');
  const [pDesc, setPDesc] = useState('');
  const [pUom, setPUom] = useState('UND');
  const [pIva, setPIva] = useState<0 | 16>(16);
  const [pCost, setPCost] = useState('0');
  const [pMin, setPMin] = useState('0');
  const [pStock, setPStock] = useState('0');
  const [pSpecs, setPSpecs] = useState('');
  const [pIndExpanded, setPIndExpanded] = useState(false);
  const [pItemClass, setPItemClass] = useState('');
  const [pBaseUom, setPBaseUom] = useState('');
  const [pPurchaseUom, setPPurchaseUom] = useState('');
  const [pPurchaseFactor, setPPurchaseFactor] = useState('1');
  const [pSalesUom, setPSalesUom] = useState('');
  const [pSalesFactor, setPSalesFactor] = useState('1');
  const [pWeightKg, setPWeightKg] = useState('0');
  const [pBatchCtrl, setPBatchCtrl] = useState(false);
  const [pColdChain, setPColdChain] = useState(false);
  const [pHazard, setPHazard] = useState('');
  const [pSanitaryReg, setPSanitaryReg] = useState('');
  const [pMsdsUrl, setPMsdsUrl] = useState('');
  const [pMsdsUploading, setPMsdsUploading] = useState(false);
  const [adjDelta, setAdjDelta] = useState('0');
  const [adjReason, setAdjReason] = useState('');

  // Company form
  const [cName, setCName] = useState('');
  const [cShort, setCShort] = useState('');
  const [cRif, setCRif] = useState('');
  const [cAddr, setCAddr] = useState('');
  const [cMaps, setCMaps] = useState('');
  const [cLat, setCLat] = useState<number | undefined>(undefined);
  const [cLng, setCLng] = useState<number | undefined>(undefined);
  const [cWh, setCWh] = useState('Almacén Principal');
  const [cWhPct, setCWhPct] = useState<0 | 75 | 100>(75);
  const [cPreNe, setCPreNe] = useState('NE');
  const [cPreOc, setCPreOc] = useState('OC');
  const [cCustomLogo, setCCustomLogo] = useState('');
  const [cLogoBusy, setCLogoBusy] = useState(false);
  const [cPdfExpanded, setCPdfExpanded] = useState(false);
  const [cHeader, setCHeader] = useState('');
  const [cDeliveryIntro, setCDeliveryIntro] = useState('');
  const [cMachineryIntro, setCMachineryIntro] = useState('');
  const [cFooter, setCFooter] = useState('');
  const [cIndustryProfile, setCIndustryProfile] = useState<IndustryProfileCode>('SERVICIOS_MANTENIMIENTO');
  const [cEnabledModules, setCEnabledModules] = useState<string[]>(
    INDUSTRY_PROFILES[0].defaultModules
  );
  const [cPosSubtype, setCPosSubtype] = useState<PosBusinessSubtype>('COMERCIO_RAPIDO');
  const [cPosTablesKds, setCPosTablesKds] = useState(false);
  const [cPosAutoBom, setCPosAutoBom] = useState(false);
  const [cPosNegStock, setCPosNegStock] = useState(false);
  const [cPosPaperMm, setCPosPaperMm] = useState<58 | 80>(80);

  // Client form (full APK fields)
  const [clName, setClName] = useState('');
  const [clAddr, setClAddr] = useState('');
  const [clMaps, setClMaps] = useState('');
  const [clLat, setClLat] = useState<number | undefined>(undefined);
  const [clLng, setClLng] = useState<number | undefined>(undefined);
  const [clContact, setClContact] = useState('');
  const [clPhone, setClPhone] = useState('');
  const [clLeader, setClLeader] = useState('');
  const [clLeaderUid, setClLeaderUid] = useState('');
  const [clOps, setClOps] = useState('0');
  const [clUtil, setClUtil] = useState('0');
  const [clVac, setClVac] = useState('0');
  const [clUniform, setClUniform] = useState('');
  const [clEppFreq, setClEppFreq] = useState('MENSUAL');
  const [clEppProfile, setClEppProfile] = useState('');
  const [clStart, setClStart] = useState('07:00');
  const [clEnd, setClEnd] = useState('16:00');
  const [clPattern, setClPattern] = useState('LUN-VIE');
  const [clInterdiario, setClInterdiario] = useState(false);
  const [clVisitMins, setClVisitMins] = useState('60');
  const [clDot, setClDot] = useState('');
  const [clDotItems, setClDotItems] = useState<Array<{
    existingId?: string;
    productSku: string;
    productDescription: string;
    uom: string;
    monthlyQuantity: number;
    frequency: string;
  }>>([]);
  const [clDotProductSearch, setClDotProductSearch] = useState('');
  const [clDotSelectedSku, setClDotSelectedSku] = useState('');
  const [clDotQty, setClDotQty] = useState('1');
  const [clDotFreq, setClDotFreq] = useState('MENSUAL');
  const [clLeaderSearch, setClLeaderSearch] = useState('');
  const [clLeaderPickerOpen, setClLeaderPickerOpen] = useState(false);
  const [clRif, setClRif] = useState('');
  const [clLegal, setClLegal] = useState('');
  const [clFiscalAddr, setClFiscalAddr] = useState('');
  const [clEmails, setClEmails] = useState('');
  const [clContacts, setClContacts] = useState<DirectoryContact[]>([]);
  const [clTerms, setClTerms] = useState('CONTADO');
  const [clNotes, setClNotes] = useState('');
  const [clActive, setClActive] = useState(true);
  const [clDsdOpen, setClDsdOpen] = useState(false);
  const [clSalesChannel, setClSalesChannel] = useState('');
  const [clRouteZone, setClRouteZone] = useState('');
  const [clVisitDays, setClVisitDays] = useState('');
  const [clSellerName, setClSellerName] = useState('');
  const [clCreditLimit, setClCreditLimit] = useState('');
  const [clCreditDays, setClCreditDays] = useState('');
  const [clCreditBlocked, setClCreditBlocked] = useState(false);

  // Supplier form
  const [sName, setSName] = useState('');
  const [sRif, setSRif] = useState('');
  const [sTerms, setSTerms] = useState('CONTADO');
  const [sIva, setSIva] = useState(false);
  const [sMin, setSMin] = useState('0');
  const [sLog, setSLog] = useState<Supplier['logisticsMode']>('DELIVERY_GRATIS');
  const [sFreight, setSFreight] = useState('0');
  const [sCorr, setSCorr] = useState('');
  const [sDist, setSDist] = useState('0');
  const [sMins, setSMins] = useState('0');
  const [sPhone, setSPhone] = useState('');
  const [sWa, setSWa] = useState('');
  const [sEmails, setSEmails] = useState('');
  const [sContacts, setSContacts] = useState<DirectoryContact[]>([]);
  const [sContact, setSContact] = useState('');
  const [sCat, setSCat] = useState('');
  const [sAddr, setSAddr] = useState('');
  const [sMaps, setSMaps] = useState('');
  const [sLat, setSLat] = useState<number | undefined>(undefined);
  const [sLng, setSLng] = useState<number | undefined>(undefined);
  const [sBank, setSBank] = useState('');
  const [sNotes, setSNotes] = useState('');

  const stockCategories = useMemo(() => {
    const custom = snapshot.settings?.customStockCategories || [];
    return Array.from(new Set([...DEFAULT_STOCK_CATEGORIES, ...custom]));
  }, [snapshot.settings?.customStockCategories]);

  const wsId = snapshot.workspace?.id || '';
  const companyProducts = useMemo(() => snapshot.products.filter((p) => p.companyId === cid), [snapshot.products, cid]);
  const companyReturnable = useMemo(() => snapshot.specialServiceInventory.filter((i) => i.companyId === cid), [snapshot.specialServiceInventory, cid]);
  const companyClients = useMemo(() => snapshot.clients.filter((c) => c.companyId === cid), [snapshot.clients, cid]);
  const companyKardex = useMemo(() => snapshot.kardex.filter((k) => k.companyId === cid), [snapshot.kardex, cid]);
  const companyMachinery = useMemo(() => snapshot.machineryAssets.filter((m) => m.companyId === cid), [snapshot.machineryAssets, cid]);
  const companySpecialServices = useMemo(() => snapshot.specialServices.filter((s) => s.companyId === cid), [snapshot.specialServices, cid]);
  const activeCompanyWorkers = useMemo(
    () => getCompanyScopedWorkers(snapshot.workers, snapshot.workerLoans, cid).filter((w) => w.status === 'ACTIVO'),
    [snapshot.workers, snapshot.workerLoans, cid]
  );

  const exportPreviewSheets = useMemo(
    () =>
      exportModalOpen
        ? buildInventoryPreviewSheets(
            company,
            bcvRate,
            companyProducts,
            companyMachinery,
            companySpecialServices,
            exportGroup
          )
        : [],
    [exportModalOpen, company, bcvRate, companyProducts, companyMachinery, companySpecialServices, exportGroup]
  );

  const filteredProducts = useMemo(() => {
    const q = normalizeSearch(search);
    return companyProducts.filter((p) => {
      if (lowOnly && p.currentStock > p.minStock) return false;
      if (rubroFilter !== 'TODOS') {
        if (rubroFilter.startsWith('CAT:')) {
          const targetCat = rubroFilter.slice(4);
          if ((p.category || '').trim().toUpperCase() !== targetCat.toUpperCase()) return false;
        } else if (classifyStockUnifiedCategory(p) !== rubroFilter) {
          return false;
        }
      }
      if (!q) return true;
      return normalizeSearch(`${p.sku} ${p.description} ${p.category} ${p.specs}`).includes(q);
    });
  }, [companyProducts, search, rubroFilter, lowOnly]);

  const filteredMachinery = useMemo(() => {
    const q = normalizeSearch(search);
    return companyMachinery.filter((m) => {
      if (!q) return true;
      return normalizeSearch(
        `${m.code} ${m.previousCode || ''} ${m.category} ${m.description} ${m.model} ${m.currentLocation} ${m.status} ${m.observations}`
      ).includes(q);
    });
  }, [companyMachinery, search]);

  const inventoryStats = useMemo(() => {
    const counts: Record<StockUnifiedBucket, number> = {
      TODOS: companyProducts.length,
      MATERIALES: 0,
      UNIFORMES_UN24: 0,
      UNIFORMES_UM24: 0,
      EPP: 0,
      OFICINA: 0,
      MAQUINARIA: 0,
    };
    let lowCount = 0;
    let totalValueUsd = 0;
    for (const p of companyProducts) {
      counts[classifyStockUnifiedCategory(p)] += 1;
      if (p.currentStock <= p.minStock) lowCount += 1;
      totalValueUsd += p.currentStock * p.averageCostUsd;
    }
    const filteredValueUsd = filteredProducts.reduce((acc, p) => acc + p.currentStock * p.averageCostUsd, 0);
    return { counts, lowCount, totalValueUsd, filteredValueUsd };
  }, [companyProducts, filteredProducts]);

  const workspaceLeaderUsers = useMemo(() => {
    const ws = snapshot.workspace;
    if (!ws) return [];
    return (ws.memberUids || []).map((uid) => ({
      uid,
      name: ws.memberNames?.[uid] || (uid === ws.ownerUid ? ws.ownerName || 'Propietario' : uid.slice(0, 8)),
      role: ws.memberRoles?.[uid] || (uid === ws.ownerUid ? 'GERENCIA' : 'LECTURA'),
      title: ws.memberCustomTitles?.[uid] || '',
    }));
  }, [snapshot.workspace]);

  const filteredReturnable = useMemo(() => {
    const q = normalizeSearch(search);
    return companyReturnable.filter((r) => {
      if (returnableStatusFilter !== 'TODOS' && r.conditionStatus !== returnableStatusFilter) return false;
      return !q || normalizeSearch(`${r.code} ${r.name} ${r.category} ${r.notes}`).includes(q);
    });
  }, [companyReturnable, search, returnableStatusFilter]);

  const myVendorProfile = useMemo(
    () => snapshot.marketVendors.find((v) => v.ownerUid === user.uid),
    [snapshot.marketVendors, user.uid]
  );

  const connectedMarketVendors = useMemo(() => {
    const activeConns = snapshot.marketConnections.filter(
      (c) => c.buyerWorkspaceId === wsId && (c.status === 'VIP_APROBADO' || c.status === 'CONECTADO')
    );
    return activeConns
      .map((conn) => ({
        conn,
        vendor: snapshot.marketVendors.find((v) => v.id === conn.vendorId),
      }))
      .filter((x): x is { conn: typeof activeConns[number]; vendor: NonNullable<typeof x.vendor> } => Boolean(x.vendor));
  }, [snapshot.marketConnections, snapshot.marketVendors, wsId]);

  const handleSyncAllMarketPrices = async () => {
    if (!wsId || connectedMarketVendors.length === 0) {
      onNotify('No tienes proveedores conectados en Kálpe Market B2B todavía.', 'error');
      return;
    }
    setSyncingMarketPrices(true);
    try {
      let totalSynced = 0;
      for (const { conn, vendor } of connectedMarketVendors) {
        const vendorListings = snapshot.marketListings.filter((l) => l.vendorId === vendor.id && l.active);
        const res = await syncMarketVendorPricesToErp(
          db,
          wsId,
          user,
          vendor,
          vendorListings,
          conn,
          snapshot.suppliers,
          snapshot.supplierPrices
        );
        totalSynced += res.syncedCount;
      }
      onNotify(`Precios sincronizados desde Kálpe Market (${totalSynced} SKUs actualizados).`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error sincronizando precios de Market', 'error');
    } finally {
      setSyncingMarketPrices(false);
    }
  };

  const openPublishToMarket = (p: Product) => {
    if (!myVendorProfile) {
      onNotify('Crea tu Perfil de Proveedor Gratuito en el Hub o en Kálpe Market B2B para publicar productos.', 'error');
      return;
    }
    setPublishProd(p);
    setPubPriceUsd('');
    setPubPriceMode('PUBLICO');
    setPubIncludesIva(false);
    setPubMinQty('1');
    setPubValidUntil('');
  };

  const submitPublishToMarket = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!publishProd || !myVendorProfile) return;
    const priceNum = pubPriceMode === 'PUBLICO' ? parseFloat(pubPriceUsd) || 0 : 0;
    if (pubPriceMode === 'PUBLICO' && priceNum <= 0) {
      onNotify('Ingresa un precio público de venta B2B mayor a $0 (tu costo interno nunca se expone).', 'error');
      return;
    }
    setBusy(true);
    try {
      await publishMarketListing(db, user, myVendorProfile, {
        itemType: 'PRODUCTO',
        sku: publishProd.sku,
        title: publishProd.description,
        description: publishProd.specs || publishProd.description,
        category: publishProd.category,
        uom: publishProd.uom,
        priceMode: pubPriceMode === 'PUBLICO' ? 'PRECIO_FIJO' : 'SOLO_COTIZAR',
        publicPriceUsd: priceNum,
        includesIva: pubIncludesIva,
        minQty: Math.max(1, parseFloat(pubMinQty) || 1),
        availability: publishProd.currentStock > 0 ? 'EN_STOCK' : 'BAJO_PEDIDO',
        priceValidUntil: pubValidUntil || undefined,
        linkedProductId: publishProd.id,
      });
      onNotify(`${publishProd.sku} publicado en Kálpe Market B2B.`);
      setPublishProd(null);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error publicando en Market', 'error');
    } finally {
      setBusy(false);
    }
  };

  const suggestSmartSku = () => {
    const prefix = (pCat || 'GEN')
      .replace(/[^A-Z0-9]/gi, '')
      .slice(0, 3)
      .toUpperCase() || 'SKU';
    const nextNum = String(companyProducts.length + 1).padStart(4, '0');
    setPSku(`${prefix}-${nextNum}`);
  };

  const filteredPrices = useMemo(() => {
    const q = normalizeSearch(search);
    return snapshot.supplierPrices.filter((sp) => {
      if (supplierPriceFilterSupId !== 'TODOS' && sp.supplierId !== supplierPriceFilterSupId) return false;
      return !q || normalizeSearch(`${sp.productSku} ${sp.productDescription} ${sp.supplierName} ${sp.presentation}`).includes(q);
    });
  }, [snapshot.supplierPrices, search, supplierPriceFilterSupId]);

  const filteredClients = useMemo(() => {
    const q = normalizeSearch(search);
    return companyClients.filter((c) => {
      if (clientActiveFilter === 'ACTIVOS' && c.active === false) return false;
      if (clientActiveFilter === 'INACTIVOS' && c.active !== false) return false;
      if (!q) return true;
      return normalizeSearch(`${c.name} ${c.address} ${c.contactName} ${c.assignedLeaderName}`).includes(q);
    });
  }, [companyClients, search, clientActiveFilter]);

  const filteredSuppliers = useMemo(() => {
    const q = normalizeSearch(search);
    return snapshot.suppliers.filter(
      (s) => !q || normalizeSearch(`${s.name} ${s.rif} ${s.corridor} ${s.phone} ${s.category}`).includes(q)
    );
  }, [snapshot.suppliers, search]);

  const activeCompanyCodes = useMemo(
    () => (c: Company | null) =>
      snapshot.inviteCodes.filter((code) => code.active && belongsToCompanyInviteCode(code, c)),
    [snapshot.inviteCodes]
  );

  useEffect(() => {
    if (!qrCmp) {
      setQrDataUrl('');
      return;
    }
    const primaryCode = activeCompanyCodes(qrCmp)[0];
    if (!primaryCode) {
      setQrDataUrl('');
      return;
    }
    void QRCode.toDataURL(`KALPE:JOIN:${primaryCode.code}`, { width: 220, margin: 2 }).then(setQrDataUrl).catch(() => setQrDataUrl(''));
  }, [qrCmp, activeCompanyCodes]);

  const addCustomCategory = async (e: React.FormEvent) => {
    e.preventDefault();
    const clean = newCategoryName.trim().toUpperCase();
    if (!clean || !wsId) return;
    const current = snapshot.settings?.customStockCategories || [];
    if (stockCategories.includes(clean)) {
      onNotify('Esa categoría ya existe.', 'error');
      return;
    }
    setBusy(true);
    try {
      await updateWorkspaceSettings(db, wsId, user, {
        customStockCategories: [...current, clean],
        settingsDocId: snapshot.settings?.id,
      });
      setNewCategoryName('');
      onNotify(`Categoría "${clean}" agregada.`);
    } catch (err) {
      onNotify(formatFirestoreError(err), 'error');
    } finally {
      setBusy(false);
    }
  };

  const removeCustomCategory = async (cat: string) => {
    if (!wsId) return;
    const current = snapshot.settings?.customStockCategories || [];
    setBusy(true);
    try {
      await updateWorkspaceSettings(db, wsId, user, {
        customStockCategories: current.filter((c) => c !== cat),
        settingsDocId: snapshot.settings?.id,
      });
      onNotify(`Categoría "${cat}" eliminada.`);
    } catch (err) {
      onNotify(formatFirestoreError(err), 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleExportXlsx = () => {
    const filename = exportInventoryXlsx(
      company,
      bcvRate,
      companyProducts,
      companyMachinery,
      companySpecialServices,
      exportGroup
    );
    onNotify(`Archivo Excel ${filename} descargado.`);
    setExportModalOpen(false);
  };

  const openProductForm = (p?: Product) => {
    setEditProd(p || null);
    setPSku(p?.sku || '');
    setPCat(p?.category || stockCategories[0] || 'GENERAL');
    setPDesc(p?.description || '');
    setPUom(p?.uom || 'UND');
    setPIva(p?.ivaPercent ?? 16);
    setPCost(String(p?.averageCostUsd ?? 0));
    setPMin(String(p?.minStock ?? 0));
    setPStock(String(p?.currentStock ?? 0));
    setPSpecs(p?.specs || '');
    setPItemClass(p?.itemClass || '');
    setPBaseUom(p?.baseUom || p?.uom || '');
    setPPurchaseUom(p?.purchaseUom || '');
    setPPurchaseFactor(String(p?.purchaseToBaseFactor ?? 1));
    setPSalesUom(p?.salesUom || '');
    setPSalesFactor(String(p?.salesToBaseFactor ?? 1));
    setPWeightKg(String(p?.unitWeightKg ?? 0));
    setPBatchCtrl(Boolean(p?.requiresBatchControl));
    setPColdChain(Boolean(p?.requiresColdChain));
    setPHazard(p?.hazardClass || '');
    setPSanitaryReg(p?.sanitaryRegNo || '');
    setPMsdsUrl(p?.msdsUrl || '');
    setPIndExpanded(
      Boolean(
        p?.requiresBatchControl ||
          p?.requiresColdChain ||
          p?.hazardClass ||
          p?.purchaseUom ||
          p?.salesUom ||
          p?.msdsUrl ||
          p?.sanitaryRegNo
      )
    );
    setProdModal(true);
  };

  const handleMsdsUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !wsId || !cid) return;
    setPMsdsUploading(true);
    try {
      const url = await uploadIndustrialPdf(wsId, cid, 'msds', pSku || 'sku', file);
      setPMsdsUrl(url);
      onNotify('Hoja MSDS PDF subida a Firebase Storage.');
    } catch (err) {
      onNotify(formatFirestoreError(err, 'Error subiendo MSDS'), 'error');
    } finally {
      setPMsdsUploading(false);
    }
  };

  const saveProduct = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      const industrialPatch = {
        itemClass: pItemClass,
        baseUom: pBaseUom || pUom,
        purchaseUom: pPurchaseUom,
        purchaseToBaseFactor: Math.max(0.0001, parseFloat(pPurchaseFactor) || 1),
        salesUom: pSalesUom,
        salesToBaseFactor: Math.max(0.0001, parseFloat(pSalesFactor) || 1),
        unitWeightKg: Math.max(0, parseFloat(pWeightKg) || 0),
        requiresBatchControl: pBatchCtrl,
        requiresColdChain: pColdChain,
        hazardClass: pHazard,
        sanitaryRegNo: pSanitaryReg,
        msdsUrl: pMsdsUrl,
      };
      if (editProd) {
        await updateProduct(db, wsId, user, role, editProd, {
          sku: pSku,
          category: pCat,
          description: pDesc,
          uom: pUom,
          ivaPercent: pIva,
          averageCostUsd: parseFloat(pCost) || 0,
          minStock: parseFloat(pMin) || 0,
          specs: pSpecs,
          ...industrialPatch,
        });
        onNotify('Producto actualizado.');
      } else {
        await createProduct(db, wsId, user, cid, role, {
          sku: pSku,
          category: pCat,
          description: pDesc,
          uom: pUom,
          ivaPercent: pIva,
          averageCostUsd: parseFloat(pCost) || 0,
          minStock: parseFloat(pMin) || 0,
          currentStock: parseFloat(pStock) || 0,
          specs: pSpecs,
          ...industrialPatch,
        });
        onNotify('Producto agregado al catálogo.');
      }
      setProdModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando producto', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openReturnableForm = (item?: SpecialServiceInventoryItem) => {
    setEditRet(item || null);
    setRCode(item?.code || `RET-${String(companyReturnable.length + 1).padStart(3, '0')}`);
    setRName(item?.name || '');
    setRCat(item?.category || 'EQUIPO DE SERVICIO');
    setRUom(item?.uom || 'UND');
    setRTotal(String(item?.totalQuantity ?? 1));
    setRAvail(String(item?.availableQuantity ?? 1));
    setRVal(String(item?.unitValueUsd ?? 0));
    setRStatus(item?.conditionStatus || 'DISPONIBLE');
    setRNotes(item?.notes || '');
    setRetModal(true);
  };

  const saveReturnable = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    const totalQty = Math.max(0, parseFloat(rTotal) || 0);
    const availQty = Math.min(totalQty, Math.max(0, parseFloat(rAvail) || 0));
    setBusy(true);
    try {
      const payload = {
        userId: user.uid,
        companyId: cid,
        code: rCode.trim().toUpperCase(),
        name: rName.trim(),
        category: rCat.trim(),
        uom: rUom.trim().toUpperCase() || 'UND',
        totalQuantity: totalQty,
        availableQuantity: availQty,
        unitValueUsd: Math.max(0, parseFloat(rVal) || 0),
        conditionStatus: rStatus,
        notes: rNotes.trim(),
      };
      if (editRet) {
        await updateGenericWorkspaceRecord(db, wsId, 'special_service_inventory', editRet.id, payload);
        onNotify('Ítem retornable actualizado.');
      } else {
        await createGenericWorkspaceRecord(db, wsId, 'special_service_inventory', 'ret', payload);
        onNotify('Ítem retornable registrado.');
      }
      setRetModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando retornable', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openPriceForm = (sp?: SupplierPriceEntry, forcedSupplierId?: string) => {
    setEditPrice(sp || null);
    setSpSku(sp?.productSku || companyProducts[0]?.sku || '');
    setSpDesc(sp?.productDescription || companyProducts[0]?.description || '');
    setSpSupId(sp?.supplierId || forcedSupplierId || (supplierPriceFilterSupId !== 'TODOS' ? supplierPriceFilterSupId : snapshot.suppliers[0]?.id || ''));
    setSpPrice(String(sp?.unitPriceUsd ?? 0));
    setSpIva(Boolean(sp?.includesIva));
    setSpPres(sp?.presentation || '');
    setSpNotes(sp?.notes || '');
    setPriceModal(true);
  };

  const savePrice = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId) return;
    const sup = snapshot.suppliers.find((s) => s.id === spSupId);
    if (!sup) {
      onNotify('Selecciona un proveedor.', 'error');
      return;
    }
    setBusy(true);
    try {
      await createOrUpdateSupplierPrice(db, wsId, user, {
        ...(editPrice ? { id: editPrice.id } : {}),
        productSku: spSku,
        productDescription: spDesc,
        supplierId: sup.id,
        supplierName: sup.name,
        unitPriceUsd: parseFloat(spPrice) || 0,
        includesIva: spIva,
        presentation: spPres,
        notes: spNotes,
      });
      onNotify('Precio de proveedor guardado.');
      setPriceModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando precio', 'error');
    } finally {
      setBusy(false);
    }
  };

  const submitAdjust = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!adjustProd || !wsId) return;
    const delta = parseFloat(adjDelta);
    if (!Number.isFinite(delta) || delta === 0) return;
    setBusy(true);
    try {
      await adjustProductStock(db, wsId, user, role, adjustProd, delta, adjReason);
      onNotify('Ajuste registrado en Kardex.');
      setAdjustProd(null);
      setAdjDelta('0');
      setAdjReason('');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error en ajuste', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openCompanyForm = (c?: Company) => {
    setEditCmp(c || null);
    setCName(c?.name || '');
    setCShort(c?.shortName || '');
    setCRif(c?.rif || '');
    setCAddr(c?.fiscalAddress || '');
    setCMaps(c?.mapsUrl || '');
    setCLat(c?.latitude);
    setCLng(c?.longitude);
    setCWh(c?.warehouseName || 'Almacén Principal');
    setCWhPct(c?.withholdingPercent ?? 75);
    setCPreNe(c?.prefixNe || 'NE');
    setCPreOc(c?.prefixOc || 'OC');
    setCCustomLogo(c?.customLogoBase64 || '');
    setCPdfExpanded(false);
    setCHeader(c?.pdfHeaderNote || '');
    setCDeliveryIntro(c?.pdfDeliveryIntro || '');
    setCMachineryIntro(c?.pdfMachineryIntro || '');
    setCFooter(c?.pdfFooterNote || '');
    const prof = resolveEffectiveProfileCode(c, snapshot.workspace);
    setCIndustryProfile(prof);
    setCEnabledModules(Array.from(resolveEnabledModules(c, snapshot.workspace)));
    const rawSub = (c?.posBusinessSubtype || 'COMERCIO_RAPIDO').toUpperCase() as PosBusinessSubtype;
    const matchedSub = POS_BUSINESS_SUBTYPES.find((s) => s.code === rawSub)?.code || 'COMERCIO_RAPIDO';
    setCPosSubtype(matchedSub);
    setCPosTablesKds(Boolean(c?.posEnableTablesAndKds));
    setCPosAutoBom(Boolean(c?.posAutoDeductBom));
    setCPosNegStock(Boolean(c?.posAllowNegativeStockOverride));
    setCPosPaperMm(c?.posThermalPaperWidthMm === 58 ? 58 : 80);
    setCmpModal(true);
  };

  const handleCompanyLogoPick = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setCLogoBusy(true);
    try {
      const b64 = await encodeImageFileToLogoBase64(file);
      setCCustomLogo(b64);
      onNotify('Logo optimizado y listo (1:1). Guarda los cambios para aplicar en toda la empresa.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'No se pudo procesar la imagen', 'error');
    } finally {
      setCLogoBusy(false);
    }
  };

  const handleDirectCardLogoPick = async (targetCompany: Company, e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !wsId) return;
    setUploadingLogoCmpId(targetCompany.id);
    try {
      const b64 = await encodeImageFileToLogoBase64(file);
      await updateCompany(db, wsId, user, role, targetCompany.id, { customLogoBase64: b64 });
      onNotify(`Logo corporativo guardado para ${targetCompany.shortName}.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'No se pudo subir el logo', 'error');
    } finally {
      setUploadingLogoCmpId(null);
    }
  };

  const handleRemoveDirectCardLogo = async (targetCompany: Company) => {
    if (!wsId) return;
    setUploadingLogoCmpId(targetCompany.id);
    try {
      await updateCompany(db, wsId, user, role, targetCompany.id, { customLogoBase64: '' });
      onNotify(`Logo eliminado de ${targetCompany.shortName}.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error quitando logo', 'error');
    } finally {
      setUploadingLogoCmpId(null);
    }
  };

  const saveCompany = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId) return;
    setBusy(true);
    try {
      const isPosRelevant =
        cIndustryProfile === 'COMERCIO_HORECA' ||
        cEnabledModules.includes('POS_HORECA') ||
        Boolean(editCmp?.posBusinessSubtype);
      const payload = {
        name: cName,
        shortName: cShort.toUpperCase(),
        rif: cRif.toUpperCase(),
        fiscalAddress: cAddr,
        mapsUrl: cMaps,
        ...(typeof cLat === 'number' ? { latitude: cLat } : {}),
        ...(typeof cLng === 'number' ? { longitude: cLng } : {}),
        warehouseName: cWh,
        withholdingPercent: cWhPct,
        prefixNe: cPreNe.toUpperCase(),
        prefixOc: cPreOc.toUpperCase(),
        customLogoBase64: cCustomLogo,
        pdfHeaderNote: cHeader,
        pdfDeliveryIntro: cDeliveryIntro,
        pdfMachineryIntro: cMachineryIntro,
        pdfFooterNote: cFooter,
        industryProfile: cIndustryProfile,
        enabledModules: cEnabledModules,
        ...(isPosRelevant
          ? {
              posBusinessSubtype: cPosSubtype,
              posEnableTablesAndKds: cPosTablesKds,
              posAutoDeductBom: cPosAutoBom,
              posAllowNegativeStockOverride: cPosNegStock,
              posThermalPaperWidthMm: cPosPaperMm,
            }
          : {}),
      };
      if (editCmp) {
        await updateCompany(db, wsId, user, role, editCmp.id, payload);
        onNotify('Empresa y logo corporativo actualizados.');
      } else {
        await createCompany(db, wsId, user, role, payload);
        onNotify('Nueva empresa creada.');
      }
      setCmpModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando empresa', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openClientForm = (cl?: ClientSite) => {
    setEditCli(cl || null);
    setClName(cl?.name || '');
    setClAddr(cl?.address || '');
    setClMaps(cl?.mapsUrl || '');
    setClLat(cl?.latitude);
    setClLng(cl?.longitude);
    setClContact(cl?.contactName || '');
    setClPhone(cl?.contactPhone || '');
    setClLeader(cl?.assignedLeaderName || '');
    setClLeaderUid(cl?.assignedLeaderUid || '');
    setClOps(String(cl?.operatorCount ?? 0));
    setClUtil(String(cl?.utilityCount ?? 0));
    setClVac(String(cl?.vacationerCount ?? 0));
    setClUniform(cl?.uniformType || '');
    setClEppFreq(cl?.eppFrequency || 'MENSUAL');
    setClEppProfile(cl?.eppProfileNotes || '');
    setClStart(cl?.workStartTime || '07:00');
    setClEnd(cl?.workEndTime || '16:00');
    setClPattern(cl?.workDaysPattern || 'LUN-VIE');
    setClInterdiario(Boolean(cl?.isInterdiario));
    setClVisitMins(String(cl?.visitDurationMinutes ?? 60));
    setClDot(cl?.dotationSummary || '');

    const existingDots: ClientDotationItem[] = cl
      ? snapshot.clientDotations.filter(
          (d) =>
            d.companyId === cid &&
            (d.clientId === cl.id || d.clientName.toUpperCase() === cl.name.toUpperCase())
        )
      : [];
    setClDotItems(
      existingDots.map((d) => ({
        existingId: d.id,
        productSku: d.productSku,
        productDescription: d.productDescription,
        uom: d.uom || companyProducts.find((p) => p.sku === d.productSku)?.uom || 'UND',
        monthlyQuantity: d.monthlyQuantity,
        frequency: d.frequency || 'MENSUAL',
      }))
    );
    setClDotProductSearch('');
    setClDotSelectedSku(companyProducts[0]?.sku || '');
    setClDotQty('1');
    setClDotFreq('MENSUAL');
    setClLeaderSearch('');
    setClLeaderPickerOpen(false);

    setClRif(cl?.rif || '');
    setClLegal(cl?.legalName || '');
    setClFiscalAddr(cl?.fiscalAddress || '');
    setClEmails((cl?.corporateEmails || []).join(', '));
    setClContacts(cl?.contacts || []);
    setClTerms(cl?.paymentTerms || 'CONTADO');
    setClNotes(cl?.commercialNotes || '');
    setClActive(cl?.active !== false);
    setClSalesChannel(cl?.salesChannel || '');
    setClRouteZone(cl?.routeZone || '');
    setClVisitDays((cl?.visitDays || []).join(', '));
    setClSellerName(cl?.assignedSellerName || '');
    setClCreditLimit(cl?.creditLimitUsd ? String(cl.creditLimitUsd) : '');
    setClCreditDays(cl?.creditDays ? String(cl.creditDays) : '');
    setClCreditBlocked(Boolean(cl?.creditBlocked));
    setClDsdOpen(Boolean(cl?.salesChannel || cl?.routeZone || cl?.creditLimitUsd));
    setCliModal(true);
  };

  const addDotationProductRow = () => {
    const prod = companyProducts.find((p) => p.sku === clDotSelectedSku);
    const qty = Math.max(0.1, parseFloat(clDotQty) || 0);
    if (!prod) {
      onNotify('Selecciona un producto válido del inventario desplegable.', 'error');
      return;
    }
    setClDotItems((prev) => {
      const idx = prev.findIndex((x) => x.productSku === prod.sku);
      if (idx >= 0) {
        return prev.map((x, i) =>
          i === idx ? { ...x, monthlyQuantity: qty, frequency: clDotFreq } : x
        );
      }
      return [
        ...prev,
        {
          productSku: prod.sku,
          productDescription: prod.description,
          uom: prod.uom,
          monthlyQuantity: qty,
          frequency: clDotFreq,
        },
      ];
    });
    setClDotQty('1');
  };

  const saveClient = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId || !cid) return;
    setBusy(true);
    try {
      const parsedEmails = clEmails
        .split(/[,;\s]+/)
        .map((s) => s.trim())
        .filter(Boolean);
      const cleanContacts = clContacts.filter((c) => c.name.trim() || c.phone.trim() || c.email.trim());
      const syncedSummary =
        clDotItems.length > 0
          ? clDotItems
              .map((d) => `${d.productDescription} x${formatQty(d.monthlyQuantity)} ${d.uom} (${d.frequency})`)
              .join(', ')
          : clDot;

      const payload: Partial<ClientSite> & { name: string } = {
        name: clName,
        address: clAddr,
        mapsUrl: clMaps,
        ...(typeof clLat === 'number' ? { latitude: clLat } : {}),
        ...(typeof clLng === 'number' ? { longitude: clLng } : {}),
        contactName: clContact || cleanContacts[0]?.name || '',
        contactPhone: clPhone || cleanContacts[0]?.phone || '',
        assignedLeaderUid: clLeaderUid,
        assignedLeaderName: clLeader,
        operatorCount: parseInt(clOps, 10) || 0,
        utilityCount: parseInt(clUtil, 10) || 0,
        vacationerCount: parseInt(clVac, 10) || 0,
        uniformType: clUniform,
        eppFrequency: clEppFreq,
        eppProfileNotes: clEppProfile,
        workStartTime: clStart,
        workEndTime: clEnd,
        workDaysPattern: clPattern,
        isInterdiario: clInterdiario,
        visitDurationMinutes: parseInt(clVisitMins, 10) || 0,
        dotationSummary: syncedSummary,
        rif: clRif,
        legalName: clLegal,
        fiscalAddress: clFiscalAddr,
        corporateEmails: parsedEmails,
        contacts: cleanContacts,
        paymentTerms: clTerms,
        commercialNotes: clNotes,
        active: clActive,
        ...(clDsdOpen || clSalesChannel || clRouteZone || clCreditLimit ? {
          salesChannel: clSalesChannel.trim().toUpperCase(),
          routeZone: clRouteZone.trim(),
          visitDays: clVisitDays.split(/[,;]+/).map((s) => s.trim().toUpperCase()).filter(Boolean),
          assignedSellerName: clSellerName.trim(),
          creditLimitUsd: Math.max(0, parseFloat(clCreditLimit) || 0),
          creditDays: Math.max(0, parseInt(clCreditDays, 10) || 0),
          creditBlocked: clCreditBlocked,
        } : {}),
      };
      let targetClientId = editCli?.id || '';
      if (editCli) {
        await updateClientSite(db, wsId, editCli.id, payload);
      } else {
        targetClientId = await createClientSite(db, wsId, user, cid, payload);
      }

      // Sync client_dotations records from dropdown items
      if (targetClientId) {
        const existingDots = snapshot.clientDotations.filter(
          (d) =>
            d.companyId === cid &&
            (d.clientId === targetClientId || (editCli && d.clientName.toUpperCase() === editCli.name.toUpperCase()))
        );
        const keptIds = new Set(clDotItems.map((i) => i.existingId).filter(Boolean) as string[]);
        for (const oldDoc of existingDots) {
          if (!keptIds.has(oldDoc.id)) {
            await deleteGenericWorkspaceRecord(db, wsId, 'client_dotations', oldDoc.id);
          }
        }
        for (const row of clDotItems) {
          const dotPayload = {
            userId: user.uid,
            companyId: cid,
            clientId: targetClientId,
            clientName: clName.trim(),
            productSku: row.productSku,
            productDescription: row.productDescription,
            monthlyQuantity: row.monthlyQuantity,
            frequency: row.frequency || 'MENSUAL',
            uom: row.uom || 'UND',
          };
          if (row.existingId) {
            await updateGenericWorkspaceRecord(db, wsId, 'client_dotations', row.existingId, dotPayload);
          } else {
            await createGenericWorkspaceRecord(db, wsId, 'client_dotations', 'dot', dotPayload);
          }
        }
      }

      onNotify(editCli ? 'Cliente y dotación actualizados.' : 'Cliente / Sede y dotación creados.');
      setCliModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando cliente', 'error');
    } finally {
      setBusy(false);
    }
  };

  const openSupplierForm = (s?: Supplier) => {
    setEditSup(s || null);
    setSName(s?.name || '');
    setSRif(s?.rif || '');
    setSTerms(s?.paymentTerms || 'CONTADO');
    setSIva(Boolean(s?.pricesIncludeIva));
    setSMin(String(s?.minOrderUsd ?? 0));
    setSLog(s?.logisticsMode || 'DELIVERY_GRATIS');
    setSFreight(String(s?.fixedFreightUsd ?? 0));
    setSCorr(s?.corridor || '');
    setSDist(String(s?.distanceKm ?? 0));
    setSMins(String(s?.travelMinutes ?? 0));
    setSPhone(s?.phone || '');
    setSWa(s?.whatsapp || '');
    setSEmails((s?.emails || []).join(', '));
    setSContacts(s?.contacts || []);
    setSContact(s?.contactName || '');
    setSCat(s?.category || '');
    setSAddr(s?.address || '');
    setSMaps(s?.mapsUrl || '');
    setSLat(s?.latitude);
    setSLng(s?.longitude);
    setSBank(s?.bankDetails || '');
    setSNotes(s?.notes || '');
    setSupModal(true);
  };

  const saveSupplier = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wsId) return;
    setBusy(true);
    try {
      const parsedEmails = sEmails
        .split(/[,;\s]+/)
        .map((x) => x.trim())
        .filter(Boolean);
      const cleanContacts = sContacts.filter((c) => c.name.trim() || c.phone.trim() || c.email.trim());
      const payload: Partial<Supplier> & { name: string } = {
        name: sName,
        rif: sRif,
        paymentTerms: sTerms,
        pricesIncludeIva: sIva,
        minOrderUsd: parseFloat(sMin) || 0,
        logisticsMode: sLog,
        fixedFreightUsd: parseFloat(sFreight) || 0,
        corridor: sCorr,
        distanceKm: parseFloat(sDist) || 0,
        travelMinutes: parseInt(sMins, 10) || 0,
        phone: sPhone || cleanContacts[0]?.phone || '',
        whatsapp: sWa,
        emails: parsedEmails,
        contacts: cleanContacts,
        contactName: sContact || cleanContacts[0]?.name || '',
        category: sCat,
        address: sAddr,
        mapsUrl: sMaps,
        ...(typeof sLat === 'number' ? { latitude: sLat } : {}),
        ...(typeof sLng === 'number' ? { longitude: sLng } : {}),
        bankDetails: sBank,
        notes: sNotes,
      };
      if (editSup) {
        await updateSupplier(db, wsId, editSup.id, payload);
        onNotify('Proveedor actualizado.');
      } else {
        await createSupplier(db, wsId, user, payload);
        onNotify('Proveedor agregado.');
      }
      setSupModal(false);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Error guardando proveedor', 'error');
    } finally {
      setBusy(false);
    }
  };

  const exportCurrentCsv = () => {
    if (tab === 'inventory') {
      exportRowsToCsv(`inventario_${company?.shortName}.csv`, ['SKU', 'Rubro', 'Categoría', 'Descripción', 'UOM', 'Stock', 'Mínimo', 'Costo USD'], filteredProducts.map((p) => [p.sku, classifyProductRubro(p).label, p.category, p.description, p.uom, p.currentStock, p.minStock, p.averageCostUsd.toFixed(2)]));
    } else if (tab === 'returnable') {
      exportRowsToCsv(`retornables_${company?.shortName}.csv`, ['Código', 'Equipo', 'Categoría', 'Total', 'Disponible', 'Valor USD', 'Estado'], filteredReturnable.map((r) => [r.code, r.name, r.category, r.totalQuantity, r.availableQuantity, r.unitValueUsd.toFixed(2), r.conditionStatus]));
    } else if (tab === 'clients') {
      exportRowsToCsv(`clientes_${company?.shortName}.csv`, ['Nombre', 'RIF', 'Dirección', 'Contacto', 'Teléfono', 'Líder', 'Operarios', 'Estado'], filteredClients.map((c) => [c.name, c.rif || '', c.address, c.contactName, c.contactPhone, c.assignedLeaderName || '', c.operatorCount || 0, c.active === false ? 'INACTIVO' : 'ACTIVO']));
    } else if (tab === 'suppliers' && supplierSubView === 'prices') {
      exportRowsToCsv('precios_proveedores.csv', ['SKU', 'Descripción', 'Proveedor', 'Precio USD', 'Incl. IVA', 'Presentación'], filteredPrices.map((sp) => [sp.productSku, sp.productDescription, sp.supplierName, sp.unitPriceUsd.toFixed(2), sp.includesIva ? 'SI' : 'NO', sp.presentation]));
    } else if (tab === 'suppliers') {
      exportRowsToCsv('proveedores.csv', ['Nombre', 'RIF', 'Condiciones', 'Logística', 'Flete USD', 'Corredor', 'Teléfono'], filteredSuppliers.map((s) => [s.name, s.rif, s.paymentTerms, s.logisticsMode, s.fixedFreightUsd, s.corridor, s.phone]));
    }
  };

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Catálogos y Estructuras Maestras"
        subtitle={`Inventario general, retornables, proveedores con lista de precios, sedes y logos de empresas — ${company?.name || ''}`}
        actions={
          <>
            {onOpenImport && (tab === 'inventory' || tab === 'suppliers') && (
              <button
                type="button"
                onClick={() => onOpenImport(tab === 'suppliers' ? (supplierSubView === 'prices' ? 'SUPPLIER_PRICES' : 'SUPPLIERS') : 'PRODUCTS')}
                className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold"
              >
                <Upload className="h-3.5 w-3.5" /> Importar Excel/CSV
              </button>
            )}
            {tab === 'inventory' && (
              <button type="button" onClick={() => setCatManagerOpen(true)} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                <Tag className="h-3.5 w-3.5" /> Categorías
              </button>
            )}
            <button
              type="button"
              onClick={() => setUniversalExportOpen(true)}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary/50 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary"
            >
              <Printer className="h-3.5 w-3.5" /> PDF / Universal
            </button>
            <button
              type="button"
              data-tour-id="catalog_export_xlsx_btn"
              onClick={() => { setPreviewSheetIdx(0); setExportModalOpen(true); }}
              className="flex items-center gap-1.5 rounded-xl border border-kalpe-emerald/60 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-emerald"
            >
              <FileSpreadsheet className="h-3.5 w-3.5" /> Exportar Excel (.xlsx)
            </button>
            {tab !== 'companies' && (
              <button type="button" onClick={exportCurrentCsv} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2 text-xs font-bold">
                <Download className="h-3.5 w-3.5" /> CSV
              </button>
            )}
            {tab === 'suppliers' && (
              <>
                <button
                  type="button"
                  disabled={syncingMarketPrices}
                  onClick={() => void handleSyncAllMarketPrices()}
                  className="flex items-center gap-1.5 rounded-xl border border-kalpe-teal/60 bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-teal disabled:opacity-50"
                >
                  <RefreshCw className={`h-3.5 w-3.5 ${syncingMarketPrices ? 'animate-spin' : ''}`} />
                  {syncingMarketPrices ? 'Sincronizando...' : `Sync Market (${connectedMarketVendors.length})`}
                </button>
                <button type="button" onClick={() => openPriceForm()} className="flex items-center gap-1.5 rounded-xl border border-kalpe-primary bg-kalpe-surface px-3 py-2 text-xs font-bold text-kalpe-primary">
                  <Plus className="h-3.5 w-3.5" /> + Precio SKU
                </button>
              </>
            )}
            <button
              type="button"
              data-tour-id="catalog_add_fab"
              onClick={() => {
                if (tab === 'inventory') openProductForm();
                else if (tab === 'returnable') openReturnableForm();
                else if (tab === 'suppliers') {
                  if (supplierSubView === 'prices') openPriceForm();
                  else openSupplierForm();
                } else if (tab === 'clients') openClientForm();
                else openCompanyForm();
              }}
              className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3.5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              <Plus className="h-3.5 w-3.5" /> {tab === 'suppliers' && supplierSubView === 'prices' ? 'Nuevo precio' : 'Nuevo registro'}
            </button>
          </>
        }
      />

      <div data-tour-id="catalog_tabs_bar">
        <TabPills
          active={tab}
          onChange={(id) => {
            setTab(id as typeof tab);
            setSearch('');
          }}
          tabs={[
            { id: 'inventory', label: 'Inventario General', count: companyProducts.length },
            { id: 'returnable', label: 'Retornables / Equipos', count: companyReturnable.length },
            { id: 'suppliers', label: 'Proveedores y Precios', count: snapshot.suppliers.length },
            { id: 'clients', label: 'Estructuras Clientes', count: companyClients.length },
            { id: 'companies', label: 'Empresas y Logos', count: snapshot.companies.length },
          ]}
        />
      </div>

      {tab === 'suppliers' && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-kalpe-border bg-kalpe-surface p-2.5">
          <div className="flex flex-wrap gap-1.5">
            <button
              type="button"
              onClick={() => { setSupplierSubView('directory'); setSupplierPriceFilterSupId('TODOS'); }}
              className={`rounded-xl px-3 py-1.5 text-xs font-bold transition ${supplierSubView === 'directory' ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'bg-kalpe-surfaceAlt text-kalpe-inkMuted hover:text-kalpe-ink'}`}
            >
              Cartera de Proveedores ({snapshot.suppliers.length})
            </button>
            <button
              type="button"
              onClick={() => setSupplierSubView('prices')}
              className={`rounded-xl px-3 py-1.5 text-xs font-bold transition ${supplierSubView === 'prices' ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'bg-kalpe-surfaceAlt text-kalpe-inkMuted hover:text-kalpe-ink'}`}
            >
              Lista de Precios por Proveedor ({snapshot.supplierPrices.length})
            </button>
          </div>
          {supplierSubView === 'prices' && (
            <div className="flex items-center gap-2 text-xs">
              <select
                value={supplierPriceFilterSupId}
                onChange={(e) => setSupplierPriceFilterSupId(e.target.value)}
                className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-1.5 text-xs"
              >
                <option value="TODOS">Todos los proveedores</option>
                {snapshot.suppliers.map((s) => (
                  <option key={s.id} value={s.id}>{s.name}</option>
                ))}
              </select>
            </div>
          )}
        </div>
      )}

      {tab !== 'companies' && (
        <div data-tour-id="catalog_search_input">
          <SearchFilterBar
            search={search}
            onSearchChange={setSearch}
            placeholder="Buscar registros..."
            resultCount={
              tab === 'inventory'
                ? filteredProducts.length
                : tab === 'returnable'
                ? filteredReturnable.length
                : tab === 'suppliers'
                ? supplierSubView === 'prices'
                  ? filteredPrices.length
                  : filteredSuppliers.length
                : filteredClients.length
            }
          >
            {tab === 'returnable' && (
              <select
                value={returnableStatusFilter}
                onChange={(e) => setReturnableStatusFilter(e.target.value as typeof returnableStatusFilter)}
                className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs"
              >
                <option value="TODOS">Estado: Todos</option>
                <option value="DISPONIBLE">Disponible</option>
                <option value="EN_SERVICIO">En Servicio</option>
                <option value="EN_REVISION">En Revisión</option>
              </select>
            )}
            {tab === 'clients' && (
              <select value={clientActiveFilter} onChange={(e) => setClientActiveFilter(e.target.value as typeof clientActiveFilter)} className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt px-2.5 py-2 text-xs">
                <option value="TODOS">Todos</option>
                <option value="ACTIVOS">Activos</option>
                <option value="INACTIVOS">Inactivos</option>
              </select>
            )}
          </SearchFilterBar>
        </div>
      )}

      {tab === 'inventory' && (
        <div className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-3">
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5">
              <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Artículos en Inventario</div>
              <div className="mt-1 font-mono text-2xl font-extrabold text-kalpe-primary">{filteredProducts.length}</div>
              <div className="text-[11px] text-kalpe-inkMuted">de {inventoryStats.counts.TODOS} SKUs totales</div>
            </div>
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5">
              <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Stock Bajo Mínimo</div>
              <div className={`mt-1 font-mono text-2xl font-extrabold ${inventoryStats.lowCount > 0 ? 'text-kalpe-crimson' : 'text-kalpe-emerald'}`}>
                {inventoryStats.lowCount}
              </div>
              <div className="text-[11px] text-kalpe-inkMuted">Artículos requieren reposición</div>
            </div>
            <div className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-3.5">
              <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Valor Inventario (Vista)</div>
              <div className="mt-1 font-mono text-2xl font-extrabold text-kalpe-emerald">{formatUsd(inventoryStats.filteredValueUsd)}</div>
              <div className="text-[11px] text-kalpe-inkMuted">Total almacén: {formatUsd(inventoryStats.totalValueUsd)}</div>
            </div>
          </div>

          <div className="flex flex-wrap gap-1.5">
            {[
              { id: 'TODOS', label: 'Todos', count: inventoryStats.counts.TODOS, low: false },
              { id: 'MATERIALES', label: 'Productos y Materiales', count: inventoryStats.counts.MATERIALES, low: false },
              { id: 'UNIFORMES_UN24', label: 'Uniformes Nuevos', count: inventoryStats.counts.UNIFORMES_UN24, low: false },
              { id: 'UNIFORMES_UM24', label: 'Uniformes Usados', count: inventoryStats.counts.UNIFORMES_UM24, low: false },
              { id: 'EPP', label: 'EPP', count: inventoryStats.counts.EPP, low: false },
              { id: 'OFICINA', label: 'Oficina', count: inventoryStats.counts.OFICINA, low: false },
              {
                id: 'MAQUINARIA',
                label: 'Maquinaria',
                count: inventoryStats.counts.MAQUINARIA + companyMachinery.length,
                low: false,
              },
              ...(snapshot.settings?.customStockCategories || []).map((c) => ({
                id: `CAT:${c}`,
                label: c,
                count: companyProducts.filter((p) => (p.category || '').trim().toUpperCase() === c.toUpperCase()).length,
                low: false,
              })),
              { id: 'BAJO_MINIMO', label: 'Bajo Mínimo', count: inventoryStats.lowCount, low: true },
            ].map((chip) => {
              const active = chip.low ? lowOnly : !lowOnly && rubroFilter === chip.id;
              return (
                <button
                  key={chip.id}
                  type="button"
                  onClick={() => {
                    if (chip.low) {
                      setLowOnly(true);
                      setRubroFilter('TODOS');
                    } else {
                      setLowOnly(false);
                      setRubroFilter(chip.id);
                    }
                  }}
                  className={`rounded-full px-3 py-1.5 text-[11px] font-bold transition ${
                    active
                      ? chip.low
                        ? 'bg-kalpe-crimson text-white'
                        : 'bg-kalpe-primary text-kalpe-primaryInk'
                      : 'border border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:text-kalpe-ink'
                  }`}
                >
                  {chip.label} ({chip.count})
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* 1. INVENTORY */}
      {tab === 'inventory' && (
        <div className="space-y-4">
          {/* Connected Machinery Fleet Panel when Maquinaria chip is active */}
          {!lowOnly && rubroFilter === 'MAQUINARIA' && (
            <div className="rounded-2xl border border-kalpe-primary/30 bg-kalpe-surface p-4 shadow-sm">
              <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="text-sm font-extrabold text-kalpe-ink">
                      Flota de Maquinarias Conectada ({filteredMachinery.length})
                    </h3>
                    <StatusBadge
                      label={`${companyMachinery.filter((m) => m.status === 'OPERATIVA').length} Operativas`}
                      tone="emerald"
                    />
                    {companyMachinery.some((m) => m.status === 'POR_REPARAR') && (
                      <StatusBadge
                        label={`${companyMachinery.filter((m) => m.status === 'POR_REPARAR').length} Por Reparar`}
                        tone="amber"
                      />
                    )}
                    {companyMachinery.some((m) => m.status === 'SIN_REPARACION') && (
                      <StatusBadge
                        label={`${companyMachinery.filter((m) => m.status === 'SIN_REPARACION').length} Sin Reparación`}
                        tone="crimson"
                      />
                    )}
                  </div>
                  <p className="text-[11px] text-kalpe-inkMuted">
                    Sincronizada en tiempo real con el módulo de Maquinarias y Mantenimiento.
                  </p>
                </div>
                {onNavigate && (
                  <button
                    type="button"
                    onClick={() => onNavigate('machinery')}
                    className="rounded-xl bg-kalpe-primary px-3 py-1.5 text-xs font-bold text-kalpe-primaryInk hover:opacity-95"
                  >
                    Abrir Maquinarias y Cronograma
                  </button>
                )}
              </div>

              {filteredMachinery.length === 0 ? (
                <div className="rounded-xl border border-dashed border-kalpe-border p-4 text-center text-xs text-kalpe-inkMuted">
                  No hay equipos en flota que coincidan con la búsqueda actual.
                </div>
              ) : (
                <div className="overflow-x-auto rounded-xl border border-kalpe-border">
                  <table className="w-full text-left text-xs">
                    <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                      <tr>
                        <th className="px-3 py-2.5">Código / Equipo</th>
                        <th className="px-3 py-2.5">Categoría / Modelo</th>
                        <th className="px-3 py-2.5">Ubicación Actual</th>
                        <th className="px-3 py-2.5 text-right">Cant.</th>
                        <th className="px-3 py-2.5">Estado</th>
                        <th className="px-3 py-2.5">Observaciones</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-kalpe-border">
                      {filteredMachinery.map((m) => (
                        <tr key={m.id} className="hover:bg-kalpe-surfaceAlt/40">
                          <td className="px-3 py-2.5">
                            <div className="font-mono font-bold text-kalpe-primary">{m.code}</div>
                            {m.previousCode && (
                              <div className="font-mono text-[10px] text-kalpe-inkMuted">Ant: {m.previousCode}</div>
                            )}
                            <div className="font-semibold text-kalpe-ink">{m.description}</div>
                          </td>
                          <td className="px-3 py-2.5">
                            <StatusBadge label={m.category || 'EQUIPO'} tone="neutral" />
                            {m.model && <div className="mt-0.5 text-[11px] text-kalpe-inkMuted">{m.model}</div>}
                          </td>
                          <td className="px-3 py-2.5 font-semibold">{m.currentLocation || 'ALMACÉN PRINCIPAL'}</td>
                          <td className="px-3 py-2.5 text-right font-mono font-bold">{formatQty(m.quantity || 1)}</td>
                          <td className="px-3 py-2.5">
                            <StatusBadge
                              label={
                                m.status === 'OPERATIVA'
                                  ? 'Operativa'
                                  : m.status === 'POR_REPARAR'
                                    ? 'Por Reparar'
                                    : 'Sin Reparación'
                              }
                              tone={m.status === 'OPERATIVA' ? 'emerald' : m.status === 'POR_REPARAR' ? 'amber' : 'crimson'}
                            />
                          </td>
                          <td className="max-w-[220px] truncate px-3 py-2.5 text-kalpe-inkMuted" title={m.observations}>
                            {m.observations || '—'}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          )}

          {filteredProducts.length === 0 ? (
            !lowOnly && rubroFilter === 'MAQUINARIA' && filteredMachinery.length > 0 ? null : (
              <EmptyState title="Sin productos" subtitle="Agrega productos manualmente o usa Importar Excel/CSV." />
            )
          ) : (
            <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">SKU / Producto</th>
                  <th className="px-4 py-3">Rubro</th>
                  <th className="px-4 py-3 text-right">Stock</th>
                  <th className="px-4 py-3 text-right">Mín.</th>
                  <th className="px-4 py-3 text-right">Costo Unit.</th>
                  <th className="px-4 py-3 text-right">Valor Total</th>
                  <th className="px-4 py-3 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredProducts.map((p) => {
                  const low = p.currentStock <= p.minStock;
                  const rubro = classifyProductRubro(p);
                  return (
                    <tr key={p.id} className="hover:bg-kalpe-surfaceAlt/40">
                      <td className="px-4 py-3">
                        <div className="font-mono font-bold text-kalpe-primary">{p.sku}</div>
                        <div className="font-semibold">{p.description}</div>
                        <div className="text-[10px] text-kalpe-inkMuted">{p.category} · {p.uom} · IVA {p.ivaPercent}%</div>
                        {(p.requiresBatchControl || p.requiresColdChain || p.hazardClass || p.msdsUrl) && (
                          <div className="mt-1 flex flex-wrap gap-1">
                            {p.requiresBatchControl && <span className="rounded bg-kalpe-primary/15 px-1.5 py-0.5 text-[9px] font-bold text-kalpe-primary">LOTE FEFO</span>}
                            {p.requiresColdChain && <span className="rounded bg-sky-500/15 px-1.5 py-0.5 text-[9px] font-bold text-sky-500">FRÍO</span>}
                            {p.hazardClass && <span className="rounded bg-kalpe-amber/15 px-1.5 py-0.5 text-[9px] font-bold text-kalpe-amber">{p.hazardClass}</span>}
                            {p.msdsUrl && <a href={p.msdsUrl} target="_blank" rel="noreferrer" className="rounded bg-kalpe-emerald/15 px-1.5 py-0.5 text-[9px] font-bold text-kalpe-emerald">MSDS</a>}
                          </div>
                        )}
                      </td>
                      <td className="px-4 py-3"><StatusBadge label={rubro.label} tone="neutral" /></td>
                      <td className={`px-4 py-3 text-right font-mono font-bold ${low ? 'text-kalpe-crimson' : 'text-kalpe-emerald'}`}>{formatQty(p.currentStock)}</td>
                      <td className="px-4 py-3 text-right font-mono text-kalpe-inkMuted">{formatQty(p.minStock)}</td>
                      <td className="px-4 py-3 text-right font-mono">{formatUsd(p.averageCostUsd)}</td>
                      <td className="px-4 py-3 text-right font-mono font-bold">{formatUsd(p.currentStock * p.averageCostUsd)}</td>
                      <td className="px-4 py-3 text-right">
                        <div className="flex justify-end gap-1">
                          <button type="button" onClick={() => openPublishToMarket(p)} className="rounded-lg border border-kalpe-teal/50 p-1.5 text-kalpe-teal hover:bg-kalpe-teal/10" title="Publicar en Kálpe Market B2B"><Store className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => setQrProduct(p)} className="rounded-lg border border-kalpe-border p-1.5" title="Etiqueta QR"><QrCode className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => setAdjustProd(p)} className="rounded-lg border border-kalpe-border p-1.5" title="Ajustar stock"><ArrowLeftRight className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => setKardexProd(p)} className="rounded-lg border border-kalpe-border p-1.5" title="Historial Kardex"><History className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => openProductForm(p)} className="rounded-lg border border-kalpe-border p-1.5" title="Editar"><Edit3 className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => setDelProd(p)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson" title="Eliminar"><Trash2 className="h-3.5 w-3.5" /></button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          )}
        </div>
      )}

      {/* 2. RETURNABLE INVENTORY */}
      {tab === 'returnable' && (
        filteredReturnable.length === 0 ? (
          <EmptyState title="Sin inventario retornable" subtitle="Registra herramientas, andamios o equipos prestables para Servicios Especiales." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredReturnable.map((r) => (
              <div key={r.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="font-mono font-bold text-kalpe-primary">{r.code}</div>
                    <div className="text-sm font-bold">{r.name}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">{r.category} · {r.uom}</div>
                  </div>
                  <StatusBadge label={r.conditionStatus} tone={r.conditionStatus === 'DISPONIBLE' ? 'emerald' : r.conditionStatus === 'EN_SERVICIO' ? 'amber' : 'crimson'} />
                </div>
                <div className="mt-2 flex items-center justify-between rounded-xl bg-kalpe-surfaceAlt/50 px-3 py-2 text-[11px]">
                  <span>Disponible: <strong className="text-kalpe-emerald">{formatQty(r.availableQuantity)}</strong> / {formatQty(r.totalQuantity)}</span>
                  <span className="font-mono">{formatUsd(r.unitValueUsd)}</span>
                </div>
                <div className="mt-2 flex justify-end gap-1.5">
                  <button type="button" onClick={() => openReturnableForm(r)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  {getRoleCapabilities(snapshot.workspace, user.uid, role).canDeleteSpecialInventory && (
                    <button type="button" onClick={() => void deleteGenericWorkspaceRecord(db, wsId, 'special_service_inventory', r.id).then(() => onNotify('Ítem retornable eliminado.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* 3 & 4. SUPPLIERS + SUPPLIER PRICES UNIFIED */}
      {tab === 'suppliers' && supplierSubView === 'prices' && (
        filteredPrices.length === 0 ? (
          <EmptyState title="Sin lista de precios de proveedores" subtitle="Carga precios por SKU y proveedor para alimentar el Cotizador inteligente." />
        ) : (
          <div className="overflow-x-auto rounded-2xl border border-kalpe-border bg-kalpe-surface">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-kalpe-border bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                <tr>
                  <th className="px-4 py-3">SKU / Descripción</th>
                  <th className="px-4 py-3">Proveedor</th>
                  <th className="px-4 py-3">Presentación</th>
                  <th className="px-4 py-3 text-right">Precio USD</th>
                  <th className="px-4 py-3">IVA</th>
                  <th className="px-4 py-3 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-kalpe-border">
                {filteredPrices.map((sp) => (
                  <tr key={sp.id} className="hover:bg-kalpe-surfaceAlt/40">
                    <td className="px-4 py-3"><span className="font-mono font-bold text-kalpe-primary">{sp.productSku}</span> {sp.productDescription}</td>
                    <td className="px-4 py-3 font-semibold">{sp.supplierName}</td>
                    <td className="px-4 py-3 text-kalpe-inkMuted">{sp.presentation || '—'}</td>
                    <td className="px-4 py-3 text-right font-mono font-bold text-kalpe-emerald">{formatUsd(sp.unitPriceUsd)}</td>
                    <td className="px-4 py-3"><StatusBadge label={sp.includesIva ? 'INCLUIDO' : '+ IVA'} tone={sp.includesIva ? 'emerald' : 'neutral'} /></td>
                    <td className="px-4 py-3 text-right">
                      <div className="flex justify-end gap-1">
                        <button type="button" onClick={() => openPriceForm(sp)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                        <button type="button" onClick={() => void deleteSupplierPrice(db, wsId, sp.id).then(() => onNotify('Precio eliminado.')).catch((err) => onNotify(formatFirestoreError(err), 'error'))} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}

      {tab === 'suppliers' && supplierSubView === 'directory' && (
        filteredSuppliers.length === 0 ? (
          <EmptyState title="Sin proveedores" subtitle="Registra proveedores compartidos del grupo y sus precios por SKU." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredSuppliers.map((s) => {
              const supPriceCount = snapshot.supplierPrices.filter((sp) => sp.supplierId === s.id).length;
              return (
                <div key={s.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="truncate text-sm font-bold">{s.name}</div>
                      <div className="font-mono text-[10px] text-kalpe-inkMuted">{s.rif || 'Sin RIF'}</div>
                    </div>
                    <StatusBadge label={s.logisticsMode} tone="primary" />
                  </div>
                  <div className="mt-2 space-y-0.5 text-[11px] text-kalpe-inkMuted">
                    <div>Condiciones: {s.paymentTerms} · {s.pricesIncludeIva ? 'Incl. IVA' : '+ IVA'} · Mín: {formatUsd(s.minOrderUsd)}</div>
                    <div>Corredor: {s.corridor || '—'} ({s.distanceKm || 0} km · {s.travelMinutes || 0} min)</div>
                    <div>Tel: {s.phone || '—'} {s.fixedFreightUsd > 0 ? `· Flete: ${formatUsd(s.fixedFreightUsd)}` : ''}</div>
                    {(s.emails?.length || s.contacts?.length) ? (
                      <div className="truncate">{s.contacts?.length || 0} contacto(s) · {s.emails?.[0] || ''}</div>
                    ) : null}
                  </div>
                  <div className="mt-3 flex flex-wrap items-center justify-between gap-1.5 border-t border-kalpe-border pt-2.5">
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => { setSupplierPriceFilterSupId(s.id); setSupplierSubView('prices'); }}
                        className="rounded-lg bg-kalpe-primary-soft/50 px-2.5 py-1 text-[11px] font-bold text-kalpe-primary hover:bg-kalpe-primary-soft"
                      >
                        Precios ({supPriceCount})
                      </button>
                      <button
                        type="button"
                        onClick={() => openPriceForm(undefined, s.id)}
                        className="rounded-lg border border-kalpe-primary/50 px-2 py-1 text-[11px] font-bold text-kalpe-primary"
                      >
                        + SKU
                      </button>
                    </div>
                    <div className="flex items-center gap-1">
                      {(s.phone || s.whatsapp) && (
                        <>
                          <button type="button" onClick={() => dialPhoneNumber(s.phone || s.whatsapp || '')} className="rounded-lg border border-kalpe-border p-1.5 text-kalpe-primary" title="Llamar"><Phone className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => sendSmsMessage(s.phone || s.whatsapp || '')} className="rounded-lg border border-kalpe-border p-1.5 text-kalpe-teal" title="Enviar SMS"><MessageSquare className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => openWhatsAppChat(s.whatsapp || s.phone || '', `Hola ${s.name}, le escribimos desde ${company?.shortName || 'Kálpe ERP'}.`)} className="rounded-lg border border-kalpe-emerald/40 p-1.5 text-kalpe-emerald" title="WhatsApp"><MessageCircle className="h-3.5 w-3.5" /></button>
                        </>
                      )}
                      {s.mapsUrl && (
                        <button type="button" onClick={() => openExternalLink(s.mapsUrl || '')} className="rounded-lg border border-kalpe-border p-1.5" title="Abrir Maps"><ExternalLink className="h-3.5 w-3.5" /></button>
                      )}
                      <button type="button" onClick={() => openSupplierForm(s)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                      <button type="button" onClick={() => setDelSup(s)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        )
      )}

      {/* 5. CLIENTS */}
      {tab === 'clients' && (
        filteredClients.length === 0 ? (
          <EmptyState title="Sin clientes / sedes" subtitle="Registra sedes para emitir notas, dotaciones MRP y cronogramas." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {filteredClients.map((c) => (
              <div key={c.id} className="rounded-2xl border border-kalpe-border bg-kalpe-surface p-4 text-xs">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="truncate text-sm font-bold">{c.name}</div>
                    <div className="text-[11px] text-kalpe-inkMuted">{c.address || 'Sin dirección'}</div>
                  </div>
                  <StatusBadge label={c.active === false ? 'INACTIVO' : 'ACTIVO'} tone={c.active === false ? 'neutral' : 'emerald'} />
                </div>
                <div className="mt-2 space-y-0.5 text-[11px] text-kalpe-inkMuted">
                  <div>Contacto: <strong className="text-kalpe-ink">{c.contactName || '—'}</strong> {c.contactPhone}</div>
                  <div>Líder: {c.assignedLeaderName || '—'} · Op: {c.operatorCount || 0} / Util: {c.utilityCount || 0} / Vac: {c.vacationerCount || 0}</div>
                  <div>Horario: {c.workStartTime || '07:00'}-{c.workEndTime || '16:00'} ({c.workDaysPattern || 'LUN-VIE'}) {c.isInterdiario ? '· Interdiario' : ''}</div>
                  {c.dotationSummary && <div className="truncate">Dotación: {c.dotationSummary}</div>}
                  {c.eppProfileNotes && <div className="truncate text-kalpe-primary">EPP: {c.eppProfileNotes}</div>}
                </div>
                <div className="mt-3 flex items-center justify-end gap-1.5">
                  {c.contactPhone && (
                    <>
                      <button type="button" onClick={() => dialPhoneNumber(c.contactPhone)} className="rounded-lg border border-kalpe-border p-1.5 text-kalpe-primary" title="Llamar"><Phone className="h-3.5 w-3.5" /></button>
                      <button type="button" onClick={() => sendSmsMessage(c.contactPhone)} className="rounded-lg border border-kalpe-border p-1.5 text-kalpe-teal" title="Enviar SMS"><MessageSquare className="h-3.5 w-3.5" /></button>
                      <button type="button" onClick={() => openWhatsAppChat(c.contactPhone, `Hola ${c.contactName || c.name}, le escribimos desde ${company?.shortName || 'Kálpe ERP'}.`)} className="rounded-lg border border-kalpe-emerald/40 p-1.5 text-kalpe-emerald" title="WhatsApp"><MessageCircle className="h-3.5 w-3.5" /></button>
                    </>
                  )}
                  {c.mapsUrl && (
                    <button type="button" onClick={() => openExternalLink(c.mapsUrl || '')} className="rounded-lg border border-kalpe-border p-1.5" title="Abrir Maps"><ExternalLink className="h-3.5 w-3.5" /></button>
                  )}
                  <button type="button" onClick={() => openClientForm(c)} className="rounded-lg border border-kalpe-border p-1.5"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setDelCli(c)} className="rounded-lg border border-kalpe-crimson/40 p-1.5 text-kalpe-crimson"><Trash2 className="h-3.5 w-3.5" /></button>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {/* 6. COMPANIES + DIRECT LOGO UPLOAD */}
      {tab === 'companies' && (
        <div className="space-y-4">
          {company && (
            <div className="rounded-2xl border border-kalpe-primary/60 bg-kalpe-surface p-5">
              <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
                <div className="flex items-start gap-3.5">
                  <CompanyLogoBadge company={company} size={60} />
                  <div className="space-y-1">
                    <StatusBadge label="EMPRESA ACTIVA" tone="primary" />
                    <h3 className="text-lg font-extrabold">{company.name}</h3>
                    <div className="text-xs text-kalpe-inkMuted">
                      RIF {company.rif} · {company.warehouseName} · Retención IVA: {company.withholdingPercent}% · Prefijos: {company.prefixNe}/{company.prefixOc}
                    </div>
                    <div className="text-xs">
                      Códigos exclusivos activos:{' '}
                      {activeCompanyCodes(company).length > 0 ? (
                        <span className="font-mono font-bold text-kalpe-emerald">
                          {activeCompanyCodes(company).map((c) => c.code).join(', ')}
                        </span>
                      ) : (
                        <span className="font-semibold text-kalpe-amber">Sin código activo (créalo en Equipo)</span>
                      )}
                    </div>
                  </div>
                </div>
                <div className="flex flex-wrap gap-2">
                  <label className="flex cursor-pointer items-center gap-1.5 rounded-xl border border-kalpe-primary bg-kalpe-primary-soft/30 px-3 py-2 text-xs font-bold text-kalpe-primary hover:bg-kalpe-primary-soft/60">
                    <ImagePlus className="h-3.5 w-3.5" />
                    {uploadingLogoCmpId === company.id ? 'Subiendo...' : company.customLogoBase64 ? 'Cambiar Logo' : 'Subir Logo'}
                    <input
                      type="file"
                      accept="image/*"
                      className="hidden"
                      disabled={uploadingLogoCmpId === company.id}
                      onChange={(e) => void handleDirectCardLogoPick(company, e)}
                    />
                  </label>
                  {company.customLogoBase64 && (
                    <button
                      type="button"
                      disabled={uploadingLogoCmpId === company.id}
                      onClick={() => void handleRemoveDirectCardLogo(company)}
                      className="rounded-xl border border-kalpe-crimson/40 px-2.5 py-2 text-xs font-bold text-kalpe-crimson"
                    >
                      Quitar Logo
                    </button>
                  )}
                  <button type="button" onClick={() => openCompanyForm(company)} className="flex items-center gap-1.5 rounded-xl border border-kalpe-border px-3 py-2 text-xs font-bold hover:border-kalpe-primary">
                    <Edit3 className="h-3.5 w-3.5" /> Editar datos y PDFs
                  </button>
                  <button type="button" onClick={() => setQrCmp(company)} className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-3 py-2 text-xs font-bold text-kalpe-primaryInk">
                    <QrCode className="h-3.5 w-3.5" /> Código y QR
                  </button>
                </div>
              </div>
            </div>
          )}

          <div className="grid gap-3 sm:grid-cols-2">
            {snapshot.companies.filter((c) => c.id !== company?.id).map((c) => (
              <div key={c.id} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surface p-4">
                <div className="flex min-w-0 items-center gap-3">
                  <CompanyLogoBadge company={c} size={46} />
                  <div className="min-w-0">
                    <div className="truncate text-sm font-bold">{c.name}</div>
                    <div className="font-mono text-[11px] text-kalpe-inkMuted">{c.rif} · {activeCompanyCodes(c).length} código(s)</div>
                  </div>
                </div>
                <div className="flex shrink-0 flex-wrap items-center gap-1.5">
                  <label className="flex cursor-pointer items-center gap-1 rounded-xl border border-kalpe-primary/60 bg-kalpe-primary-soft/20 px-2.5 py-1.5 text-[11px] font-bold text-kalpe-primary hover:bg-kalpe-primary-soft/50" title="Subir o cambiar logo directo">
                    <ImagePlus className="h-3.5 w-3.5" />
                    {uploadingLogoCmpId === c.id ? '...' : 'Logo'}
                    <input
                      type="file"
                      accept="image/*"
                      className="hidden"
                      disabled={uploadingLogoCmpId === c.id}
                      onChange={(e) => void handleDirectCardLogoPick(c, e)}
                    />
                  </label>
                  <button type="button" onClick={() => openCompanyForm(c)} className="rounded-xl border border-kalpe-border p-2" title="Editar datos y logo"><Edit3 className="h-3.5 w-3.5" /></button>
                  <button type="button" onClick={() => setQrCmp(c)} className="rounded-xl border border-kalpe-border p-2" title="QR"><QrCode className="h-3.5 w-3.5" /></button>
                  {onRequestSwitchCompany && (
                    <button type="button" onClick={() => void onRequestSwitchCompany(c)} className="rounded-xl border border-kalpe-border px-3 py-2 text-xs font-bold hover:border-kalpe-primary">
                      Cambiar aquí
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Custom Category Modal */}
      <ModalDialog open={catManagerOpen} title="Categorías Personalizadas de Inventario" size="sm" onClose={() => setCatManagerOpen(false)}>
        <div className="space-y-3 text-xs">
          <form onSubmit={addCustomCategory} className="flex gap-2">
            <input value={newCategoryName} onChange={(e) => setNewCategoryName(e.target.value)} placeholder="Ej: EQUIPOS DE ALTURA" className={inputCls} />
            <button type="submit" className="shrink-0 rounded-xl bg-kalpe-primary px-3 py-2 font-bold text-kalpe-primaryInk">Agregar</button>
          </form>
          <div className="space-y-1.5">
            <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Categorías Base</div>
            <div className="flex flex-wrap gap-1.5">
              {DEFAULT_STOCK_CATEGORIES.map((c) => <StatusBadge key={c} label={c} tone="neutral" />)}
            </div>
          </div>
          {(snapshot.settings?.customStockCategories || []).length > 0 && (
            <div className="space-y-1.5">
              <div className="text-[10px] font-bold uppercase text-kalpe-inkMuted">Personalizadas</div>
              <div className="flex flex-wrap gap-1.5">
                {(snapshot.settings?.customStockCategories || []).map((c) => (
                  <span key={c} className="inline-flex items-center gap-1.5 rounded-full border border-kalpe-primary/30 bg-kalpe-primary/10 px-2.5 py-1 text-[11px] font-bold text-kalpe-primary">
                    {c}
                    <button type="button" onClick={() => void removeCustomCategory(c)} className="text-kalpe-crimson hover:opacity-80" title="Eliminar categoría">×</button>
                  </span>
                ))}
              </div>
            </div>
          )}
        </div>
      </ModalDialog>

      {/* Product Modal */}
      <ModalDialog open={prodModal} title={editProd ? `Editar ${editProd.sku}` : 'Nuevo Producto'} size="md" onClose={() => setProdModal(false)}>
        <form onSubmit={saveProduct} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="SKU *">
              <div className="flex gap-1.5">
                <input required value={pSku} onChange={(e) => setPSku(e.target.value)} className={inputCls} />
                {!editProd && (
                  <button
                    type="button"
                    onClick={suggestSmartSku}
                    className="shrink-0 rounded-xl border border-kalpe-primary/50 px-2.5 text-[11px] font-bold text-kalpe-primary"
                    title="Generar SKU automático"
                  >
                    <Sparkles className="h-3.5 w-3.5" />
                  </button>
                )}
              </div>
            </Field>
            <Field label="Categoría">
              <select value={pCat} onChange={(e) => setPCat(e.target.value)} className={inputCls}>
                {stockCategories.map((c) => <option key={c} value={c}>{c}</option>)}
              </select>
            </Field>
          </div>
          <Field label="Descripción *"><input required value={pDesc} onChange={(e) => setPDesc(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Unidad"><input value={pUom} onChange={(e) => setPUom(e.target.value)} className={inputCls} /></Field>
            <Field label="IVA %">
              <select value={pIva} onChange={(e) => setPIva(Number(e.target.value) as 0 | 16)} className={inputCls}>
                <option value={16}>16%</option><option value={0}>Exento (0%)</option>
              </select>
            </Field>
            <Field label="Costo USD"><input type="number" step="0.01" value={pCost} onChange={(e) => setPCost(e.target.value)} className={inputCls} /></Field>
            <Field label="Stock mínimo"><input type="number" step="0.01" value={pMin} onChange={(e) => setPMin(e.target.value)} className={inputCls} /></Field>
            {!editProd && <Field label="Stock inicial"><input type="number" step="0.01" value={pStock} onChange={(e) => setPStock(e.target.value)} className={inputCls} /></Field>}
          </div>
          <Field label="Especificaciones"><input value={pSpecs} onChange={(e) => setPSpecs(e.target.value)} className={inputCls} /></Field>
          <div className="rounded-xl border border-kalpe-border p-3">
            <button
              type="button"
              onClick={() => setPIndExpanded((v) => !v)}
              className="flex w-full items-center justify-between text-xs font-bold"
            >
              <span>Propiedades Industriales, UOMs y Seguridad (FEFO / MSDS)</span>
              {pIndExpanded ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
            </button>
            {pIndExpanded && (
              <div className="mt-3 space-y-3">
                <div className="grid gap-3 sm:grid-cols-3">
                  <Field label="Clase">
                    <select value={pItemClass} onChange={(e) => setPItemClass(e.target.value)} className={inputCls}>
                      <option value="">Estándar</option>
                      <option value="MATERIA_PRIMA">Materia Prima</option>
                      <option value="PRODUCTO_TERMINADO">Producto Terminado</option>
                      <option value="ENVASE">Envase / Empaque</option>
                      <option value="REPUESTO">Repuesto</option>
                    </select>
                  </Field>
                  <Field label="UOM Base"><input value={pBaseUom} onChange={(e) => setPBaseUom(e.target.value)} placeholder={pUom} className={inputCls} /></Field>
                  <Field label="Peso Unit. (kg)"><input type="number" step="0.001" value={pWeightKg} onChange={(e) => setPWeightKg(e.target.value)} className={inputCls} /></Field>
                  <Field label="UOM Compra"><input value={pPurchaseUom} onChange={(e) => setPPurchaseUom(e.target.value)} placeholder="Ej: TAMBOR" className={inputCls} /></Field>
                  <Field label="Factor Compra → Base"><input type="number" step="0.01" value={pPurchaseFactor} onChange={(e) => setPPurchaseFactor(e.target.value)} className={inputCls} /></Field>
                  <Field label="UOM Venta"><input value={pSalesUom} onChange={(e) => setPSalesUom(e.target.value)} placeholder="Ej: CAJA" className={inputCls} /></Field>
                  <Field label="Factor Venta → Base"><input type="number" step="0.01" value={pSalesFactor} onChange={(e) => setPSalesFactor(e.target.value)} className={inputCls} /></Field>
                  <Field label="Compatibilidad Química">
                    <select value={pHazard} onChange={(e) => setPHazard(e.target.value)} className={inputCls}>
                      <option value="">Sin clasificación</option>
                      {Object.entries(HAZARD_COMPATIBILITY_LABELS).map(([k, l]) => <option key={k} value={k}>{l}</option>)}
                    </select>
                  </Field>
                  <Field label="Registro Sanitario / SENCAMER"><input value={pSanitaryReg} onChange={(e) => setPSanitaryReg(e.target.value)} className={inputCls} /></Field>
                </div>
                <div className="flex flex-wrap gap-4 text-xs">
                  <label className="flex items-center gap-2 font-semibold"><input type="checkbox" checked={pBatchCtrl} onChange={(e) => setPBatchCtrl(e.target.checked)} /> Control por Lote y FEFO</label>
                  <label className="flex items-center gap-2 font-semibold"><input type="checkbox" checked={pColdChain} onChange={(e) => setPColdChain(e.target.checked)} /> Requiere Cadena de Frío</label>
                </div>
                <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-2.5 text-xs">
                  <span>{pMsdsUrl ? 'Hoja MSDS PDF vinculada.' : 'Subir Hoja de Seguridad MSDS (PDF)'}</span>
                  <label className="cursor-pointer rounded-xl border border-kalpe-primary px-3 py-1 font-bold text-kalpe-primary">
                    {pMsdsUploading ? 'Subiendo...' : 'Subir MSDS PDF'}
                    <input type="file" accept="application/pdf" className="hidden" onChange={handleMsdsUpload} disabled={pMsdsUploading} />
                  </label>
                </div>
              </div>
            )}
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setProdModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy || pMsdsUploading} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Returnable Modal */}
      <ModalDialog open={retModal} title={editRet ? `Editar ${editRet.code}` : 'Nuevo Equipo Retornable'} size="md" onClose={() => setRetModal(false)}>
        <form onSubmit={saveReturnable} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Código *"><input required value={rCode} onChange={(e) => setRCode(e.target.value)} className={inputCls} /></Field>
            <Field label="Categoría"><input value={rCat} onChange={(e) => setRCat(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Nombre del Equipo *"><input required value={rName} onChange={(e) => setRName(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-4">
            <Field label="Unidad"><input value={rUom} onChange={(e) => setRUom(e.target.value)} className={inputCls} /></Field>
            <Field label="Cant. Total"><input type="number" step="1" min="0" value={rTotal} onChange={(e) => setRTotal(e.target.value)} className={inputCls} /></Field>
            <Field label="Disponible"><input type="number" step="1" min="0" value={rAvail} onChange={(e) => setRAvail(e.target.value)} className={inputCls} /></Field>
            <Field label="Valor USD"><input type="number" step="0.01" value={rVal} onChange={(e) => setRVal(e.target.value)} className={inputCls} /></Field>
          </div>
          <Field label="Estado">
            <select value={rStatus} onChange={(e) => setRStatus(e.target.value as SpecialServiceInventoryItem['conditionStatus'])} className={inputCls}>
              <option value="DISPONIBLE">Disponible</option>
              <option value="EN_SERVICIO">En Servicio</option>
              <option value="EN_REVISION">En Revisión</option>
            </select>
          </Field>
          <Field label="Notas"><input value={rNotes} onChange={(e) => setRNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setRetModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Supplier Price Modal */}
      <ModalDialog open={priceModal} title={editPrice ? 'Editar Precio de Proveedor' : 'Nuevo Precio de Proveedor'} size="md" onClose={() => setPriceModal(false)}>
        <form onSubmit={savePrice} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="SKU *">
              <input required list="sku-list" value={spSku} onChange={(e) => {
                setSpSku(e.target.value);
                const m = companyProducts.find((p) => p.sku.toUpperCase() === e.target.value.toUpperCase());
                if (m) setSpDesc(m.description);
              }} className={inputCls} />
              <datalist id="sku-list">{companyProducts.map((p) => <option key={p.id} value={p.sku}>{p.description}</option>)}</datalist>
            </Field>
            <Field label="Proveedor *">
              <select required value={spSupId} onChange={(e) => setSpSupId(e.target.value)} className={inputCls}>
                {snapshot.suppliers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </Field>
          </div>
          <Field label="Descripción del producto"><input value={spDesc} onChange={(e) => setSpDesc(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Precio unitario USD *"><input required type="number" step="0.01" value={spPrice} onChange={(e) => setSpPrice(e.target.value)} className={inputCls} /></Field>
            <Field label="Presentación"><input value={spPres} onChange={(e) => setSpPres(e.target.value)} placeholder="Ej: Galón, Caja x24" className={inputCls} /></Field>
          </div>
          <label className="flex items-center gap-2 text-xs"><input type="checkbox" checked={spIva} onChange={(e) => setSpIva(e.target.checked)} /> Precio incluye IVA (16%)</label>
          <Field label="Notas"><input value={spNotes} onChange={(e) => setSpNotes(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setPriceModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar Precio</button>
          </div>
        </form>
      </ModalDialog>

      {/* Adjust Stock Modal */}
      <ModalDialog open={Boolean(adjustProd)} title={`Ajustar stock — ${adjustProd?.sku || ''}`} size="sm" onClose={() => setAdjustProd(null)}>
        <form onSubmit={submitAdjust} className="space-y-3">
          <p className="text-xs text-kalpe-inkMuted">Actual: <strong>{formatQty(adjustProd?.currentStock || 0)} {adjustProd?.uom}</strong>. Usa positivo para sumar o negativo para restar.</p>
          <Field label="Cantidad (+/-) *"><input required type="number" step="0.01" value={adjDelta} onChange={(e) => setAdjDelta(e.target.value)} className={inputCls} /></Field>
          <Field label="Motivo *"><input required value={adjReason} onChange={(e) => setAdjReason(e.target.value)} className={inputCls} /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setAdjustProd(null)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Registrar ajuste</button>
          </div>
        </form>
      </ModalDialog>

      {/* Product Kardex Modal */}
      <ModalDialog open={Boolean(kardexProd)} title={`Kardex — ${kardexProd?.sku || ''}`} subtitle={kardexProd?.description} size="lg" onClose={() => setKardexProd(null)}>
        {kardexProd && (
          <div className="space-y-2 text-xs">
            {companyKardex.filter((k) => k.productId === kardexProd.id || k.productSku === kardexProd.sku).map((k) => (
              <div key={k.id} className="flex items-center justify-between rounded-xl border border-kalpe-border p-2.5">
                <div><div className="font-bold">{k.movementType} · {k.documentRef}</div><div className="text-[11px] text-kalpe-inkMuted">{k.notes} · {k.actorName}</div></div>
                <div className="text-right font-mono"><div className="font-bold">{formatQty(k.quantity)}</div><div className="text-[10px] text-kalpe-inkMuted">Final: {formatQty(k.resultingStock)}</div></div>
              </div>
            ))}
            {companyKardex.filter((k) => k.productId === kardexProd.id || k.productSku === kardexProd.sku).length === 0 && (
              <p className="py-6 text-center text-kalpe-inkMuted">Sin movimientos registrados para este SKU.</p>
            )}
          </div>
        )}
      </ModalDialog>

      {/* Company Modal */}
      <ModalDialog open={cmpModal} title={editCmp ? `Editar ${editCmp.shortName}` : 'Nueva Empresa'} size="lg" onClose={() => setCmpModal(false)}>
        <form onSubmit={saveCompany} className="space-y-3">
          {/* Logo Corporativo 1:1 (exacto APK) */}
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3.5">
            <div className="flex items-center gap-3">
              <CompanyLogoBadge
                company={{
                  id: editCmp?.id || '',
                  shortName: cShort || editCmp?.shortName || 'EMP',
                  name: cName || editCmp?.name || 'Empresa',
                  customLogoBase64: cCustomLogo,
                }}
                size={56}
              />
              <div>
                <div className="text-xs font-bold">Logo Corporativo (1:1)</div>
                <div className="text-[11px] text-kalpe-inkMuted">
                  {cCustomLogo ? 'Logo personalizado cargado · Aparece en barra lateral y PDFs.' : 'Opcional. Recorta márgenes blancos automáticamente a 512×512.'}
                </div>
              </div>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <label className="flex cursor-pointer items-center gap-1.5 rounded-xl bg-kalpe-primary px-3 py-2 text-xs font-bold text-kalpe-primaryInk">
                <ImagePlus className="h-3.5 w-3.5" />
                {cLogoBusy ? 'Procesando...' : cCustomLogo ? 'Cambiar Logo' : 'Insertar Logo'}
                <input type="file" accept="image/*" className="hidden" onChange={handleCompanyLogoPick} disabled={cLogoBusy} />
              </label>
              {cCustomLogo && (
                <button type="button" onClick={() => setCCustomLogo('')} className="rounded-xl border border-kalpe-crimson/40 px-3 py-2 text-xs font-bold text-kalpe-crimson">
                  Quitar logo
                </button>
              )}
            </div>
          </div>

          <Field label="Razón Social *"><input required value={cName} onChange={(e) => setCName(e.target.value)} className={inputCls} /></Field>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Nombre corto *"><input required value={cShort} onChange={(e) => setCShort(e.target.value)} className={inputCls} /></Field>
            <Field label="RIF *"><input required value={cRif} onChange={(e) => setCRif(e.target.value)} className={inputCls} /></Field>
            <Field label="Almacén"><input value={cWh} onChange={(e) => setCWh(e.target.value)} className={inputCls} /></Field>
            <Field label="Retención IVA">
              <select value={cWhPct} onChange={(e) => setCWhPct(Number(e.target.value) as 0 | 75 | 100)} className={inputCls}>
                <option value={0}>0% (No agente)</option><option value={75}>75%</option><option value={100}>100%</option>
              </select>
            </Field>
            <Field label="Prefijo NE"><input value={cPreNe} onChange={(e) => setCPreNe(e.target.value)} className={inputCls} /></Field>
            <Field label="Prefijo OC"><input value={cPreOc} onChange={(e) => setCPreOc(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="flex gap-2">
            <div className="flex-1"><Field label="Dirección Fiscal / Base de Salida"><input value={cAddr} onChange={(e) => setCAddr(e.target.value)} className={inputCls} /></Field></div>
            <button type="button" onClick={() => setPinTarget('COMPANY')} className="mt-5 flex items-center gap-1 rounded-xl border border-kalpe-primary px-3 py-2 text-xs font-bold text-kalpe-primary"><MapPin className="h-3.5 w-3.5" /> Mapa</button>
          </div>

          <div className="rounded-xl border border-kalpe-border p-3 space-y-2">
            <Field label="Perfil de Industria / Giro Operativo">
              <select
                value={cIndustryProfile}
                onChange={(e) => {
                  const code = e.target.value as IndustryProfileCode;
                  setCIndustryProfile(code);
                  const found = INDUSTRY_PROFILES.find((p) => p.code === code);
                  if (found) setCEnabledModules([...found.defaultModules]);
                  if (code === 'COMERCIO_HORECA' && !editCmp?.posBusinessSubtype) {
                    const preset = POS_BUSINESS_SUBTYPES.find((s) => s.code === 'CAFETERIA_RESTAURANTE')!;
                    setCPosSubtype(preset.code);
                    setCEnabledModules([...preset.defaultModules]);
                    setCPosTablesKds(preset.enableTablesAndKds);
                    setCPosAutoBom(preset.autoDeductBom);
                  }
                }}
                className={inputCls}
              >
                {INDUSTRY_PROFILES.map((p) => <option key={p.code} value={p.code}>{p.label}</option>)}
              </select>
            </Field>
            {(cIndustryProfile === 'COMERCIO_HORECA' || cEnabledModules.includes('POS_HORECA')) && (
              <div className="rounded-xl border border-kalpe-primary/30 bg-kalpe-primary-soft/15 p-3 space-y-2.5 text-xs">
                <div className="font-bold text-kalpe-ink">Sub-Preset Rápido HoReCa y POS</div>
                <div className="flex flex-wrap gap-1.5">
                  {POS_BUSINESS_SUBTYPES.map((sub) => (
                    <button
                      key={sub.code}
                      type="button"
                      onClick={() => {
                        setCPosSubtype(sub.code);
                        setCEnabledModules([...sub.defaultModules]);
                        setCPosTablesKds(sub.enableTablesAndKds);
                        setCPosAutoBom(sub.autoDeductBom);
                      }}
                      className={`rounded-full border px-2.5 py-1 text-[10px] font-bold transition ${
                        cPosSubtype === sub.code
                          ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk'
                          : 'border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted hover:border-kalpe-primary'
                      }`}
                    >
                      {sub.label}
                    </button>
                  ))}
                </div>
                <p className="text-[11px] text-kalpe-inkMuted">
                  {POS_BUSINESS_SUBTYPES.find((s) => s.code === cPosSubtype)?.summary}
                </p>
                <div className="grid gap-2 sm:grid-cols-2">
                  <label className="flex items-center gap-2 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={cPosTablesKds}
                      onChange={(e) => setCPosTablesKds(e.target.checked)}
                    />
                    <span>Mesas y Comandas KDS</span>
                  </label>
                  <label className="flex items-center gap-2 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={cPosAutoBom}
                      onChange={(e) => setCPosAutoBom(e.target.checked)}
                    />
                    <span>Descontar recetas BOM en POS</span>
                  </label>
                  <label className="flex items-center gap-2 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={cPosNegStock}
                      onChange={(e) => setCPosNegStock(e.target.checked)}
                    />
                    <span>Permitir venta stock negativo</span>
                  </label>
                  <div className="flex items-center gap-2">
                    <span className="text-kalpe-inkMuted">Papel térmico:</span>
                    {([58, 80] as const).map((mm) => (
                      <button
                        key={mm}
                        type="button"
                        onClick={() => setCPosPaperMm(mm)}
                        className={`rounded-lg px-2.5 py-1 text-[10px] font-bold border ${
                          cPosPaperMm === mm
                            ? 'border-kalpe-primary bg-kalpe-primary text-kalpe-primaryInk'
                            : 'border-kalpe-border bg-kalpe-surface text-kalpe-inkMuted'
                        }`}
                      >
                        {mm} mm
                      </button>
                    ))}
                  </div>
                </div>
              </div>
            )}
            <div className="flex flex-wrap gap-1.5">
              {SYSTEM_MODULE_CATALOG.map((mod) => {
                const active = cEnabledModules.includes(mod.code);
                return (
                  <button
                    key={mod.code}
                    type="button"
                    onClick={() => {
                      if (mod.code === 'CORE_ERP') return;
                      setCEnabledModules((prev) =>
                        prev.includes(mod.code) ? prev.filter((x) => x !== mod.code) : [...prev, mod.code]
                      );
                    }}
                    className={`rounded-full border px-2.5 py-1 text-[10px] font-bold transition ${
                      active
                        ? 'border-kalpe-primary bg-kalpe-primary-soft text-kalpe-primary'
                        : 'border-kalpe-border bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                    }`}
                  >
                    {mod.label}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="rounded-xl border border-kalpe-border p-3">
            <button
              type="button"
              onClick={() => setCPdfExpanded((v) => !v)}
              className="flex w-full items-center justify-between text-xs font-bold"
            >
              <span>Plantillas de Texto para PDFs (Encabezado, Entregas, Maquinaria, Pie)</span>
              {cPdfExpanded ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
            </button>
            {cPdfExpanded && (
              <div className="mt-3 grid gap-3 sm:grid-cols-2">
                <Field label="Nota encabezado PDF"><input value={cHeader} onChange={(e) => setCHeader(e.target.value)} className={inputCls} /></Field>
                <Field label="Intro Notas de Entrega PDF"><input value={cDeliveryIntro} onChange={(e) => setCDeliveryIntro(e.target.value)} className={inputCls} /></Field>
                <Field label="Intro Actas Maquinaria PDF"><input value={cMachineryIntro} onChange={(e) => setCMachineryIntro(e.target.value)} className={inputCls} /></Field>
                <Field label="Pie de página PDF"><input value={cFooter} onChange={(e) => setCFooter(e.target.value)} className={inputCls} /></Field>
              </div>
            )}
          </div>

          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCmpModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy || cLogoBusy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* QR Company Modal */}
      <ModalDialog open={Boolean(qrCmp)} title={`Códigos y QR — ${qrCmp?.shortName || ''}`} size="sm" onClose={() => setQrCmp(null)}>
        {qrCmp && (
          <div className="space-y-3 text-center text-xs">
            {activeCompanyCodes(qrCmp).length === 0 ? (
              <p className="text-kalpe-inkMuted">No hay códigos activos asignados a {qrCmp.name}. Créalo desde el módulo Equipo.</p>
            ) : (
              <>
                {qrDataUrl && <img src={qrDataUrl} alt="QR de empresa" className="mx-auto rounded-xl bg-white p-2 shadow" />}
                <div className="space-y-1.5 text-left">
                  {activeCompanyCodes(qrCmp).map((code) => (
                    <div key={code.id} className="flex items-center justify-between rounded-xl border border-kalpe-border p-2.5">
                      <div><div className="font-mono font-bold text-kalpe-primary">{code.code}</div><div className="text-[10px] text-kalpe-inkMuted">{code.assignedRole} · {code.usedCount}/{code.maxUses} usos</div></div>
                      <button type="button" onClick={() => { void navigator.clipboard.writeText(code.code); onNotify(`Código ${code.code} copiado.`); }} className="rounded-lg border border-kalpe-border px-2.5 py-1 text-[11px] font-bold">Copiar</button>
                    </div>
                  ))}
                </div>
              </>
            )}
          </div>
        )}
      </ModalDialog>

      {/* Client Modal (Full 1:1 APK fields + Dropdown Product Dotations + Active Leader Picker + Contacts) */}
      <ModalDialog open={cliModal} title={editCli ? 'Editar Estructura de Cliente' : 'Nueva Estructura de Cliente'} size="xl" onClose={() => setCliModal(false)}>
        <form onSubmit={saveClient} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Nombre de sede / cliente *"><input required value={clName} onChange={(e) => setClName(e.target.value)} className={inputCls} /></Field>
            <Field label="RIF Cliente"><input value={clRif} onChange={(e) => setClRif(e.target.value)} placeholder="J-00000000-0" className={inputCls} /></Field>
            <Field label="Razón Social"><input value={clLegal} onChange={(e) => setClLegal(e.target.value)} className={inputCls} /></Field>
            <Field label="Dirección Fiscal"><input value={clFiscalAddr} onChange={(e) => setClFiscalAddr(e.target.value)} className={inputCls} /></Field>
          </div>
          <div className="flex gap-2">
            <div className="flex-1"><Field label="Dirección Operativa / Sede"><input value={clAddr} onChange={(e) => setClAddr(e.target.value)} className={inputCls} /></Field></div>
            <button type="button" onClick={() => setPinTarget('CLIENT')} className="mt-5 flex items-center gap-1 rounded-xl border border-kalpe-primary px-3 py-2 text-xs font-bold text-kalpe-primary"><MapPin className="h-3.5 w-3.5" /> Fijar en Mapa</button>
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Contacto principal"><input value={clContact} onChange={(e) => setClContact(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={clPhone} onChange={(e) => setClPhone(e.target.value)} className={inputCls} /></Field>
            <div className="relative">
              <Field label={`Líder asignado (${activeCompanyWorkers.length} activos)`}>
                <div className="flex gap-1">
                  <input
                    value={clLeader}
                    onChange={(e) => setClLeader(e.target.value)}
                    placeholder="Escribir o seleccionar líder..."
                    className={inputCls}
                  />
                  <button
                    type="button"
                    onClick={() => setClLeaderPickerOpen((v) => !v)}
                    className="shrink-0 rounded-xl border border-kalpe-primary px-2.5 text-xs font-bold text-kalpe-primary"
                    title="Elegir de personal activo"
                  >
                    <Search className="h-3.5 w-3.5" />
                  </button>
                </div>
              </Field>
              {clLeaderPickerOpen && (
                <div className="absolute right-0 z-20 mt-1 w-72 rounded-xl border border-kalpe-border bg-kalpe-surface p-2 shadow-xl">
                  <input
                    value={clLeaderSearch}
                    onChange={(e) => setClLeaderSearch(e.target.value)}
                    placeholder="Buscar trabajador activo..."
                    className={`${inputCls} mb-1.5`}
                  />
                  <div className="max-h-40 space-y-1 overflow-y-auto text-xs">
                    {activeCompanyWorkers
                      .filter((w) => !clLeaderSearch || normalizeSearch(`${w.fullName} ${w.cedula} ${w.role}`).includes(normalizeSearch(clLeaderSearch)))
                      .slice(0, 30)
                      .map((w) => (
                        <button
                          key={w.id}
                          type="button"
                          onClick={() => {
                            setClLeader(w.fullName);
                            const matchedUser = workspaceLeaderUsers.find(
                              (u) => normalizeSearch(u.name) === normalizeSearch(w.fullName)
                            );
                            if (matchedUser) setClLeaderUid(matchedUser.uid);
                            setClLeaderPickerOpen(false);
                          }}
                          className="flex w-full items-center justify-between rounded-lg px-2 py-1.5 text-left hover:bg-kalpe-primary-soft/40"
                        >
                          <span className="truncate font-semibold">{w.fullName}</span>
                          <span className="ml-2 shrink-0 text-[10px] text-kalpe-inkMuted">{w.role}</span>
                        </button>
                      ))}
                  </div>
                </div>
              )}
            </div>
            <Field label="Usuario Líder de Operaciones (Acceso Estricto)">
              <select
                value={clLeaderUid}
                onChange={(e) => {
                  const uid = e.target.value;
                  setClLeaderUid(uid);
                  const found = workspaceLeaderUsers.find((u) => u.uid === uid);
                  if (found && !clLeader.trim()) setClLeader(found.name);
                }}
                className={inputCls}
              >
                <option value="">— Sin usuario líder vinculado —</option>
                {workspaceLeaderUsers.map((u) => (
                  <option key={u.uid} value={u.uid}>
                    {u.name} ({u.title || u.role})
                  </option>
                ))}
              </select>
            </Field>
            <Field label="Operarios"><input type="number" value={clOps} onChange={(e) => setClOps(e.target.value)} className={inputCls} /></Field>
            <Field label="Utileros"><input type="number" value={clUtil} onChange={(e) => setClUtil(e.target.value)} className={inputCls} /></Field>
            <Field label="Vacacioneros"><input type="number" value={clVac} onChange={(e) => setClVac(e.target.value)} className={inputCls} /></Field>
            <Field label="Hora Entrada"><input value={clStart} onChange={(e) => setClStart(e.target.value)} className={inputCls} /></Field>
            <Field label="Hora Salida"><input value={clEnd} onChange={(e) => setClEnd(e.target.value)} className={inputCls} /></Field>
            <Field label="Patrón días"><input value={clPattern} onChange={(e) => setClPattern(e.target.value)} className={inputCls} /></Field>
            <Field label="Duración visita (min)"><input type="number" value={clVisitMins} onChange={(e) => setClVisitMins(e.target.value)} className={inputCls} /></Field>
            <Field label="Condiciones pago"><input value={clTerms} onChange={(e) => setClTerms(e.target.value)} className={inputCls} /></Field>
            <Field label="Correos corporativos"><input value={clEmails} onChange={(e) => setClEmails(e.target.value)} placeholder="correo1@empresa.com, ..." className={inputCls} /></Field>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <div className="space-y-1.5 rounded-xl border border-kalpe-border p-3 text-xs">
              <Field label="Tipo Uniforme"><input value={clUniform} onChange={(e) => setClUniform(e.target.value)} placeholder="Franela + Pantalón + Bota" className={inputCls} /></Field>
              <div className="flex flex-wrap gap-1 pt-1">
                {['Franela + Pantalón + Bota', 'Chemise + Pantalón + Bota', 'Braga Industrial'].map((preset) => (
                  <button key={preset} type="button" onClick={() => setClUniform(preset)} className="rounded-full border border-kalpe-border px-2.5 py-0.5 text-[10px] font-semibold hover:border-kalpe-primary">
                    {preset}
                  </button>
                ))}
              </div>
            </div>
            <div className="space-y-1.5 rounded-xl border border-kalpe-border p-3 text-xs">
              <Field label="Frecuencia Dotación EPP"><input value={clEppFreq} onChange={(e) => setClEppFreq(e.target.value)} className={inputCls} /></Field>
              <div className="flex flex-wrap gap-1 pt-1">
                {['MENSUAL', 'QUINCENAL', 'TRIMESTRAL', 'SEMANAL'].map((freq) => (
                  <button
                    key={freq}
                    type="button"
                    onClick={() => setClEppFreq(freq)}
                    className={`rounded-full px-2.5 py-0.5 text-[10px] font-bold ${clEppFreq === freq ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border'}`}
                  >
                    {freq}
                  </button>
                ))}
              </div>
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Notas de perfil EPP / Uniformes"><input value={clEppProfile} onChange={(e) => setClEppProfile(e.target.value)} placeholder="Ej: Bota punta acero, franela azul marina..." className={inputCls} /></Field>
            <Field label="Link Google Maps"><input value={clMaps} onChange={(e) => setClMaps(e.target.value)} className={inputCls} /></Field>
          </div>

          {/* Interactive Dropdown Dotation Picker (1:1 APK — replaces manual product code input) */}
          <div className="space-y-2.5 rounded-2xl border border-kalpe-primary/40 bg-kalpe-primary-soft/15 p-3.5 text-xs">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <div className="font-extrabold text-kalpe-ink">Dotación de Productos e Insumos por Sede ({clDotItems.length})</div>
                <div className="text-[11px] text-kalpe-inkMuted">Selecciona productos directamente del inventario desplegable sin escribir códigos manuales.</div>
              </div>
            </div>
            <div className="grid gap-2 sm:grid-cols-12">
              <div className="sm:col-span-3">
                <input
                  value={clDotProductSearch}
                  onChange={(e) => setClDotProductSearch(e.target.value)}
                  placeholder="Filtrar insumo..."
                  className={inputCls}
                />
              </div>
              <div className="sm:col-span-5">
                <select
                  value={clDotSelectedSku}
                  onChange={(e) => setClDotSelectedSku(e.target.value)}
                  className={inputCls}
                >
                  <option value="">-- Elegir producto del catálogo --</option>
                  {companyProducts
                    .filter((p) => !clDotProductSearch || normalizeSearch(`${p.description} ${p.sku} ${p.category}`).includes(normalizeSearch(clDotProductSearch)))
                    .map((p) => (
                      <option key={p.id} value={p.sku}>
                        {p.description} ({p.uom}) — Stock {formatQty(p.currentStock)}
                      </option>
                    ))}
                </select>
              </div>
              <div className="sm:col-span-2">
                <input
                  type="number"
                  step="0.5"
                  min="0.1"
                  value={clDotQty}
                  onChange={(e) => setClDotQty(e.target.value)}
                  placeholder="Cant."
                  className={inputCls}
                />
              </div>
              <div className="flex gap-1.5 sm:col-span-2">
                <select value={clDotFreq} onChange={(e) => setClDotFreq(e.target.value)} className={inputCls}>
                  <option value="MENSUAL">Mensual</option>
                  <option value="QUINCENAL">Quincenal</option>
                  <option value="SEMANAL">Semanal</option>
                  <option value="TRIMESTRAL">Trimestral</option>
                </select>
                <button
                  type="button"
                  onClick={addDotationProductRow}
                  className="shrink-0 rounded-xl bg-kalpe-primary px-3 py-2 font-bold text-kalpe-primaryInk"
                >
                  +
                </button>
              </div>
            </div>
            {clDotItems.length > 0 && (
              <div className="space-y-1.5">
                {clDotItems.map((it, idx) => (
                  <div key={`${it.productSku}_${idx}`} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-kalpe-border bg-kalpe-surface px-3 py-2">
                    <div className="min-w-0 flex-1">
                      <div className="truncate font-bold">{it.productDescription}</div>
                      <div className="text-[10px] text-kalpe-inkMuted">{it.productSku} · {it.uom}</div>
                    </div>
                    <div className="flex items-center gap-2">
                      <input
                        type="number"
                        step="0.5"
                        min="0.1"
                        value={it.monthlyQuantity}
                        onChange={(e) =>
                          setClDotItems((prev) =>
                            prev.map((x, i) => i === idx ? { ...x, monthlyQuantity: Math.max(0.1, parseFloat(e.target.value) || 0.1) } : x)
                          )
                        }
                        className="w-16 rounded-lg border border-kalpe-border bg-kalpe-bg px-2 py-1 text-right font-mono"
                      />
                      <select
                        value={it.frequency}
                        onChange={(e) =>
                          setClDotItems((prev) => prev.map((x, i) => i === idx ? { ...x, frequency: e.target.value } : x))
                        }
                        className="rounded-lg border border-kalpe-border bg-kalpe-bg px-2 py-1 text-[11px]"
                      >
                        <option value="MENSUAL">MENSUAL</option>
                        <option value="QUINCENAL">QUINCENAL</option>
                        <option value="SEMANAL">SEMANAL</option>
                        <option value="TRIMESTRAL">TRIMESTRAL</option>
                      </select>
                      <button
                        type="button"
                        onClick={() => setClDotItems((prev) => prev.filter((_, i) => i !== idx))}
                        className="rounded-lg border border-kalpe-crimson/40 p-1 text-kalpe-crimson"
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          <Field label="Notas comerciales / fiscales"><input value={clNotes} onChange={(e) => setClNotes(e.target.value)} className={inputCls} /></Field>
          <div className="rounded-xl border border-kalpe-border p-3 space-y-2">
            <button type="button" onClick={() => setClDsdOpen((v) => !v)} className="flex w-full items-center justify-between text-xs font-bold text-kalpe-navy">
              <span>Distribución DSD y Crédito (Opcional)</span>
              <span>{clDsdOpen ? '▲' : '▼'}</span>
            </button>
            {clDsdOpen && (
              <div className="grid gap-2 sm:grid-cols-3 pt-1">
                <Field label="Canal Ventas"><input placeholder="DETAL / MAYORISTA / HORECA" value={clSalesChannel} onChange={(e) => setClSalesChannel(e.target.value)} className={inputCls} /></Field>
                <Field label="Zona / Ruta"><input value={clRouteZone} onChange={(e) => setClRouteZone(e.target.value)} className={inputCls} /></Field>
                <Field label="Vendedor Asignado"><input value={clSellerName} onChange={(e) => setClSellerName(e.target.value)} className={inputCls} /></Field>
                <Field label="Días Visita"><input placeholder="LUN, MIE, VIE" value={clVisitDays} onChange={(e) => setClVisitDays(e.target.value)} className={inputCls} /></Field>
                <Field label="Límite Crédito USD"><input type="number" step="0.01" value={clCreditLimit} onChange={(e) => setClCreditLimit(e.target.value)} className={inputCls} /></Field>
                <Field label="Días Crédito"><input type="number" value={clCreditDays} onChange={(e) => setClCreditDays(e.target.value)} className={inputCls} /></Field>
                <label className="flex items-center gap-2 text-xs sm:col-span-3"><input type="checkbox" checked={clCreditBlocked} onChange={(e) => setClCreditBlocked(e.target.checked)} /> Crédito bloqueado manualmente</label>
              </div>
            )}
          </div>
          <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold">Contactos de la Sede ({clContacts.length})</span>
              <button type="button" onClick={() => setClContacts((p) => [...p, { name: '', role: '', phone: '', email: '' }])} className="rounded-lg border border-kalpe-border px-2.5 py-1 text-[11px] font-bold">+ Contacto</button>
            </div>
            {clContacts.map((ct, idx) => (
              <div key={idx} className="grid gap-2 sm:grid-cols-5">
                <input placeholder="Nombre" value={ct.name} onChange={(e) => setClContacts((p) => p.map((x, i) => i === idx ? { ...x, name: e.target.value } : x))} className={inputCls} />
                <input placeholder="Cargo" value={ct.role} onChange={(e) => setClContacts((p) => p.map((x, i) => i === idx ? { ...x, role: e.target.value } : x))} className={inputCls} />
                <input placeholder="Teléfono" value={ct.phone} onChange={(e) => setClContacts((p) => p.map((x, i) => i === idx ? { ...x, phone: e.target.value } : x))} className={inputCls} />
                <input placeholder="Email" value={ct.email} onChange={(e) => setClContacts((p) => p.map((x, i) => i === idx ? { ...x, email: e.target.value } : x))} className={inputCls} />
                <button type="button" onClick={() => setClContacts((p) => p.filter((_, i) => i !== idx))} className="rounded-lg border border-kalpe-crimson/40 px-2 py-1 text-xs font-bold text-kalpe-crimson">Quitar</button>
              </div>
            ))}
          </div>
          <div className="flex flex-wrap gap-4 text-xs">
            <label className="flex items-center gap-2"><input type="checkbox" checked={clActive} onChange={(e) => setClActive(e.target.checked)} /> Sede activa</label>
            <label className="flex items-center gap-2"><input type="checkbox" checked={clInterdiario} onChange={(e) => setClInterdiario(e.target.checked)} /> Servicio Interdiario</label>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCliModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Supplier Modal */}
      <ModalDialog open={supModal} title={editSup ? 'Editar Proveedor' : 'Nuevo Proveedor'} size="lg" onClose={() => setSupModal(false)}>
        <form onSubmit={saveSupplier} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Nombre *"><input required value={sName} onChange={(e) => setSName(e.target.value)} className={inputCls} /></Field>
            <Field label="RIF"><input value={sRif} onChange={(e) => setSRif(e.target.value)} className={inputCls} /></Field>
            <Field label="Categoría"><input value={sCat} onChange={(e) => setSCat(e.target.value)} className={inputCls} /></Field>
            <Field label="Condiciones pago"><input value={sTerms} onChange={(e) => setSTerms(e.target.value)} className={inputCls} /></Field>
            <Field label="Logística">
              <select value={sLog} onChange={(e) => setSLog(e.target.value as Supplier['logisticsMode'])} className={inputCls}>
                <option value="DELIVERY_GRATIS">Delivery gratis</option><option value="RETIRO_PROPIO">Retiro propio</option><option value="FLETE_FIJO">Flete fijo</option>
              </select>
            </Field>
            <Field label="Flete fijo USD"><input type="number" step="0.01" value={sFreight} onChange={(e) => setSFreight(e.target.value)} className={inputCls} /></Field>
            <Field label="Pedido mín. USD"><input type="number" step="0.01" value={sMin} onChange={(e) => setSMin(e.target.value)} className={inputCls} /></Field>
            <Field label="Contacto"><input value={sContact} onChange={(e) => setSContact(e.target.value)} className={inputCls} /></Field>
            <Field label="Teléfono"><input value={sPhone} onChange={(e) => setSPhone(e.target.value)} className={inputCls} /></Field>
            <Field label="WhatsApp"><input value={sWa} onChange={(e) => setSWa(e.target.value)} className={inputCls} /></Field>
            <Field label="Correos"><input value={sEmails} onChange={(e) => setSEmails(e.target.value)} placeholder="ventas@prov.com, ..." className={inputCls} /></Field>
            <Field label="Corredor / Zona"><input value={sCorr} onChange={(e) => setSCorr(e.target.value)} className={inputCls} /></Field>
            <Field label="Dist. (km) / Minutos">
              <div className="flex gap-1"><input type="number" step="0.1" value={sDist} onChange={(e) => setSDist(e.target.value)} className={inputCls} /><input type="number" value={sMins} onChange={(e) => setSMins(e.target.value)} className={inputCls} /></div>
            </Field>
          </div>
          <div className="flex gap-2">
            <div className="flex-1"><Field label="Dirección"><input value={sAddr} onChange={(e) => setSAddr(e.target.value)} className={inputCls} /></Field></div>
            <button type="button" onClick={() => setPinTarget('SUPPLIER')} className="mt-5 flex items-center gap-1 rounded-xl border border-kalpe-primary px-3 py-2 text-xs font-bold text-kalpe-primary"><MapPin className="h-3.5 w-3.5" /> Mapa</button>
          </div>
          <div className="space-y-2 rounded-xl border border-kalpe-border p-3">
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold">Contactos del Proveedor ({sContacts.length})</span>
              <button type="button" onClick={() => setSContacts((p) => [...p, { name: '', role: '', phone: '', email: '' }])} className="rounded-lg border border-kalpe-border px-2.5 py-1 text-[11px] font-bold">+ Contacto</button>
            </div>
            {sContacts.map((ct, idx) => (
              <div key={idx} className="grid gap-2 sm:grid-cols-5">
                <input placeholder="Nombre" value={ct.name} onChange={(e) => setSContacts((p) => p.map((x, i) => i === idx ? { ...x, name: e.target.value } : x))} className={inputCls} />
                <input placeholder="Cargo" value={ct.role} onChange={(e) => setSContacts((p) => p.map((x, i) => i === idx ? { ...x, role: e.target.value } : x))} className={inputCls} />
                <input placeholder="Teléfono" value={ct.phone} onChange={(e) => setSContacts((p) => p.map((x, i) => i === idx ? { ...x, phone: e.target.value } : x))} className={inputCls} />
                <input placeholder="Email" value={ct.email} onChange={(e) => setSContacts((p) => p.map((x, i) => i === idx ? { ...x, email: e.target.value } : x))} className={inputCls} />
                <button type="button" onClick={() => setSContacts((p) => p.filter((_, i) => i !== idx))} className="rounded-lg border border-kalpe-crimson/40 px-2 py-1 text-xs font-bold text-kalpe-crimson">Quitar</button>
              </div>
            ))}
          </div>
          <Field label="Datos Bancarios"><input value={sBank} onChange={(e) => setSBank(e.target.value)} className={inputCls} /></Field>
          <Field label="Notas"><input value={sNotes} onChange={(e) => setSNotes(e.target.value)} className={inputCls} /></Field>
          <label className="flex items-center gap-2 text-xs"><input type="checkbox" checked={sIva} onChange={(e) => setSIva(e.target.checked)} /> Precios incluyen IVA</label>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setSupModal(false)} className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-semibold">Cancelar</button>
            <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk">Guardar</button>
          </div>
        </form>
      </ModalDialog>

      {/* Location Pin Picker */}
      <LocationPinPickerModal
        open={Boolean(pinTarget)}
        title={pinTarget === 'COMPANY' ? 'Ubicación Base Empresa' : pinTarget === 'CLIENT' ? 'Ubicación Cliente / Sede' : 'Ubicación Proveedor'}
        initialLat={pinTarget === 'COMPANY' ? cLat : pinTarget === 'CLIENT' ? clLat : sLat}
        initialLng={pinTarget === 'COMPANY' ? cLng : pinTarget === 'CLIENT' ? clLng : sLng}
        initialAddress={pinTarget === 'COMPANY' ? cAddr : pinTarget === 'CLIENT' ? clAddr : sAddr}
        onClose={() => setPinTarget(null)}
        onSelect={(loc) => {
          if (pinTarget === 'COMPANY') {
            setCLat(loc.lat); setCLng(loc.lng); setCAddr(loc.address); setCMaps(loc.mapsUrl);
          } else if (pinTarget === 'CLIENT') {
            setClLat(loc.lat); setClLng(loc.lng); setClAddr(loc.address); setClMaps(loc.mapsUrl);
          } else if (pinTarget === 'SUPPLIER') {
            setSLat(loc.lat); setSLng(loc.lng); setSAddr(loc.address); setSMaps(loc.mapsUrl);
          }
          setPinTarget(null);
        }}
      />

      {/* QR Product Label */}
      <QrLabelModal
        open={Boolean(qrProduct)}
        code={qrProduct?.sku || ''}
        title={qrProduct?.description || ''}
        subtitle={`${qrProduct?.category || ''} · ${qrProduct?.uom || ''}`}
        onClose={() => setQrProduct(null)}
      />

      {/* Multi-sheet Excel (.xlsx) Export Modal */}
      <ModalDialog
        open={exportModalOpen}
        title="Exportar Catálogos e Inventarios (.xlsx Multi-Hoja)"
        subtitle={`Libros Excel compatibles 1:1 con Android APK — ${company?.name || ''}`}
        size="xl"
        onClose={() => setExportModalOpen(false)}
      >
        <div className="space-y-4 text-xs">
          <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
            {INVENTORY_EXPORT_GROUPS.map((g) => (
              <button
                key={g.code}
                type="button"
                onClick={() => { setExportGroup(g.code); setPreviewSheetIdx(0); }}
                className={`rounded-xl border p-3 text-left transition ${
                  exportGroup === g.code
                    ? 'border-kalpe-primary bg-kalpe-primary-soft/40'
                    : 'border-kalpe-border bg-kalpe-bg/40 hover:border-kalpe-primary/60'
                }`}
              >
                <div className="font-bold text-kalpe-ink">{g.label}</div>
                <div className="mt-0.5 line-clamp-2 text-[11px] text-kalpe-inkMuted">{g.subtitle}</div>
              </button>
            ))}
          </div>

          {exportPreviewSheets.length > 0 && (
            <div className="space-y-2 rounded-2xl border border-kalpe-border bg-kalpe-bg/40 p-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="font-bold">Vista Previa ({exportPreviewSheets.length} hoja(s))</span>
                <div className="flex flex-wrap gap-1">
                  {exportPreviewSheets.map((sh, idx) => (
                    <button
                      key={sh.sheetName}
                      type="button"
                      onClick={() => setPreviewSheetIdx(idx)}
                      className={`rounded-lg px-2.5 py-1 text-[11px] font-bold ${
                        previewSheetIdx === idx ? 'bg-kalpe-primary text-kalpe-primaryInk' : 'border border-kalpe-border bg-kalpe-surface'
                      }`}
                    >
                      {sh.sheetName} ({sh.rows.length})
                    </button>
                  ))}
                </div>
              </div>
              {(() => {
                const activeSheet = exportPreviewSheets[previewSheetIdx] || exportPreviewSheets[0];
                if (!activeSheet) return null;
                return (
                  <div className="max-h-56 overflow-auto rounded-xl border border-kalpe-border bg-kalpe-surface">
                    <table className="w-full text-left text-[11px]">
                      <thead className="bg-kalpe-surfaceAlt text-[10px] uppercase text-kalpe-inkMuted">
                        <tr>{activeSheet.headers.map((h) => <th key={h} className="whitespace-nowrap px-2.5 py-1.5">{h}</th>)}</tr>
                      </thead>
                      <tbody className="divide-y divide-kalpe-border">
                        {activeSheet.rows.slice(0, 12).map((row, ri) => (
                          <tr key={ri}>{row.map((cell, ci) => <td key={ci} className="whitespace-nowrap px-2.5 py-1.5">{cell}</td>)}</tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                );
              })()}
            </div>
          )}

          <div className="flex flex-wrap justify-end gap-2">
            <button type="button" onClick={() => setExportModalOpen(false)} className="rounded-xl border border-kalpe-border px-4 py-2 font-semibold">Cerrar</button>
            <button type="button" onClick={handleExportXlsx} className="flex items-center gap-1.5 rounded-xl bg-kalpe-emerald px-4 py-2 font-bold text-white">
              <FileSpreadsheet className="h-3.5 w-3.5" /> Descargar Excel (.xlsx)
            </button>
          </div>
        </div>
      </ModalDialog>

      {/* Publish Product to Market B2B Modal */}
      <ModalDialog
        open={Boolean(publishProd)}
        title={`Publicar en Kálpe Market B2B — ${publishProd?.sku || ''}`}
        subtitle="Tu costo interno ERP nunca se muestra. Define el precio comercial B2B para otros compradores."
        size="md"
        onClose={() => setPublishProd(null)}
      >
        {publishProd && (
          <form onSubmit={submitPublishToMarket} className="space-y-3 text-xs">
            <div className="rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt/50 p-3">
              <div className="font-bold">{publishProd.description}</div>
              <div className="text-[11px] text-kalpe-inkMuted">
                SKU {publishProd.sku} · {publishProd.category} · {publishProd.uom} · Stock ERP: {formatQty(publishProd.currentStock)}
              </div>
            </div>
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Modalidad de Precio">
                <select value={pubPriceMode} onChange={(e) => setPubPriceMode(e.target.value as 'PUBLICO' | 'BAJO_COTIZACION')} className={inputCls}>
                  <option value="PUBLICO">Precio Público B2B</option>
                  <option value="BAJO_COTIZACION">Bajo Cotización</option>
                </select>
              </Field>
              {pubPriceMode === 'PUBLICO' && (
                <Field label="Precio Venta B2B (USD) *">
                  <input required type="number" step="0.01" min="0.01" value={pubPriceUsd} onChange={(e) => setPubPriceUsd(e.target.value)} placeholder="Ej: 18.50" className={inputCls} />
                </Field>
              )}
              <Field label="Cantidad Mínima Pedido">
                <input type="number" min="1" value={pubMinQty} onChange={(e) => setPubMinQty(e.target.value)} className={inputCls} />
              </Field>
              <Field label="Precio válido hasta (Opcional)">
                <input type="date" value={pubValidUntil} onChange={(e) => setPubValidUntil(e.target.value)} className={inputCls} />
              </Field>
            </div>
            <label className="flex items-center gap-2 font-semibold">
              <input type="checkbox" checked={pubIncludesIva} onChange={(e) => setPubIncludesIva(e.target.checked)} />
              El precio publicado incluye IVA (16%)
            </label>
            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setPublishProd(null)} className="rounded-xl border border-kalpe-border px-4 py-2">Cancelar</button>
              <button type="submit" disabled={busy} className="rounded-xl bg-kalpe-teal px-4 py-2 font-bold text-white">
                {busy ? 'Publicando...' : 'Publicar en Market B2B'}
              </button>
            </div>
          </form>
        )}
      </ModalDialog>

      <UniversalExportModal
        open={universalExportOpen}
        title="Exportador Universal de Catálogos"
        subtitle={`Previsualiza y exporta en PDF, Excel multi-hoja o CSV — ${company?.name || ''}`}
        company={company}
        fileBaseName={`Catalogos_${company?.shortName || 'Kalpe'}`}
        datasets={[
          {
            id: 'productos',
            label: 'Inventario SKUs',
            headers: ['SKU', 'Rubro', 'Categoría', 'Descripción', 'UOM', 'Stock', 'Mínimo', 'Costo USD', 'Valor USD'],
            rows: filteredProducts.map((p) => [p.sku, classifyProductRubro(p).label, p.category, p.description, p.uom, p.currentStock, p.minStock, p.averageCostUsd.toFixed(2), (p.currentStock * p.averageCostUsd).toFixed(2)]),
          },
          {
            id: 'retornables',
            label: 'Retornables',
            headers: ['Código', 'Equipo', 'Categoría', 'Total', 'Disponible', 'Valor USD', 'Estado'],
            rows: filteredReturnable.map((r) => [r.code, r.name, r.category, r.totalQuantity, r.availableQuantity, r.unitValueUsd.toFixed(2), r.conditionStatus]),
          },
          {
            id: 'proveedores',
            label: 'Proveedores',
            headers: ['Nombre', 'RIF', 'Condiciones', 'Logística', 'Flete USD', 'Corredor', 'Teléfono'],
            rows: filteredSuppliers.map((s) => [s.name, s.rif, s.paymentTerms, s.logisticsMode, s.fixedFreightUsd, s.corridor, s.phone]),
          },
          {
            id: 'precios',
            label: 'Precios Proveedores',
            headers: ['SKU', 'Descripción', 'Proveedor', 'Precio USD', 'IVA', 'Presentación'],
            rows: filteredPrices.map((sp) => [sp.productSku, sp.productDescription, sp.supplierName, sp.unitPriceUsd.toFixed(2), sp.includesIva ? 'INCLUIDO' : '+ IVA', sp.presentation]),
          },
          {
            id: 'clientes',
            label: 'Clientes y Sedes',
            headers: ['Nombre', 'RIF', 'Dirección', 'Contacto', 'Teléfono', 'Líder', 'Operarios', 'Estado'],
            rows: filteredClients.map((c) => [c.name, c.rif || '', c.address, c.contactName, c.contactPhone, c.assignedLeaderName || '', c.operatorCount || 0, c.active === false ? 'INACTIVO' : 'ACTIVO']),
          },
        ]}
        onClose={() => setUniversalExportOpen(false)}
        onNotify={onNotify}
      />

      <ConfirmDialog open={Boolean(delProd)} title={`Eliminar ${delProd?.sku || ''}`} message="¿Eliminar este producto del catálogo?" danger busy={busy} onCancel={() => setDelProd(null)} onConfirm={() => { if (!delProd) return; setBusy(true); void deleteProduct(db, wsId, user, role, delProd).then(() => { onNotify('Producto eliminado.'); setDelProd(null); }).catch((err) => onNotify(formatFirestoreError(err), 'error')).finally(() => setBusy(false)); }} />
      <ConfirmDialog open={Boolean(delCli)} title="Eliminar cliente / sede" message={`¿Eliminar ${delCli?.name || ''}?`} danger busy={busy} onCancel={() => setDelCli(null)} onConfirm={() => { if (!delCli) return; setBusy(true); void deleteClientSite(db, wsId, delCli.id).then(() => { onNotify('Cliente eliminado.'); setDelCli(null); }).catch((err) => onNotify(formatFirestoreError(err), 'error')).finally(() => setBusy(false)); }} />
      <ConfirmDialog open={Boolean(delSup)} title="Eliminar proveedor" message={`¿Eliminar ${delSup?.name || ''}?`} danger busy={busy} onCancel={() => setDelSup(null)} onConfirm={() => { if (!delSup) return; setBusy(true); void deleteSupplier(db, wsId, delSup.id).then(() => { onNotify('Proveedor eliminado.'); setDelSup(null); }).catch((err) => onNotify(formatFirestoreError(err), 'error')).finally(() => setBusy(false)); }} />
    </div>
  );
};
