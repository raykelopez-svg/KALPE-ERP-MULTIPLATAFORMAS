import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { onAuthStateChanged, type User } from 'firebase/auth';
import {
  collection,
  disableNetwork,
  doc,
  enableNetwork,
  onSnapshot,
  query,
  where,
  type Unsubscribe,
} from 'firebase/firestore';
import { getKalpeFirebase, isCurrentUserSuperAdmin, signOutKalpe } from './lib/firebase';
import { fetchOfficialBcvRate } from './lib/cloudFunctionsService';
import type {
  AccountingEntry,
  AuditLogEntry,
  CleaningScheduleItem,
  ClientDotationItem,
  ClientInvoice,
  ClientSite,
  Company,
  CompanyFixedAsset,
  DeliveryNote,
  EppRecord,
  ErpModuleId,
  ErpSnapshot,
  ImportEntityType,
  InterCompanyStockRequest,
  KardexMovement,
  MachineryAsset,
  MachineryMovement,
  MachineryTechnician,
  MaintenanceTask,
  MarketConnection,
  MarketListing,
  MarketOrder,
  MarketRfq,
  MarketVendor,
  NoteTemplateConfig,
  OperationSupervision,
  PayrollRecord,
  Product,
  PurchaseRequest,
  QuoteDraftDocument,
  ReceptionLog,
  RecruitmentCandidate,
  SalesOpportunity,
  SalesQuoteRequest,
  ServiceCleaningPlan,
  SharedWorkspace,
  SpecialService,
  SpecialServiceInventoryItem,
  SslRecord,
  Supplier,
  SupplierPriceEntry,
  TransportTrip,
  VendorInvoice,
  Worker,
  WorkerAttendanceEntry,
  WorkerLoan,
  WorkspaceAccessRequest,
  WorkspaceInviteCode,
  WorkspaceMemberCredential,
  WorkspaceSettings,
} from './lib/types';
import { updateWorkspaceSettings } from './lib/erpService';
import { formatFirestoreError, getRoleCapabilities } from './lib/permissions';
import { AuthScreen } from './components/AuthScreen';
import { ProjectHubScreen } from './components/ProjectHubScreen';
import { VendorPortalScreen } from './components/VendorPortalScreen';
import { AppShell } from './components/AppShell';
import { QrScannerModal } from './components/tools/QrScannerModal';
import { ImportCenterModal } from './components/tools/ImportCenterModal';
import { LegalPrivacyModal } from './components/tools/LegalPrivacyModal';
import { PrintPreviewModal } from './components/tools/PrintPreviewModal';
import { SuperAdminModal } from './components/tools/SuperAdminModal';
import { ModuleErrorBoundary } from './components/tools/ModuleErrorBoundary';
import {
  MANUAL_SIGNAL_SAVER_KEY,
  PermissionsSignalModal,
  STARTUP_PERMS_STORAGE_KEY,
} from './components/tools/PermissionsSignalModal';
import { DepartmentEfficiencyBanner } from './components/tools/DepartmentKpiComponents';
import type { DepartmentKpiItem } from './lib/departmentKpis';
import {
  subscribeExportFeedback,
  subscribePrintPreview,
  type PrintPreviewRequest,
} from './lib/formatters';
import { DashboardModule } from './components/modules/DashboardModule';
import { DeliveryNotesModule } from './components/modules/DeliveryNotesModule';
import { PurchasesModule } from './components/modules/PurchasesModule';
import { CatalogsModule } from './components/modules/CatalogsModule';
import { MrpModule } from './components/modules/MrpModule';
import { KardexModule } from './components/modules/KardexModule';
import { MarketModule } from './components/modules/MarketModule';
import { FinanceModule } from './components/modules/FinanceModule';
import { OperationsModule } from './components/modules/OperationsModule';
import { TransportModule } from './components/modules/TransportModule';
import { MachineryModule } from './components/modules/MachineryModule';
import { HrModule } from './components/modules/HrModule';
import { ReceptionModule } from './components/modules/ReceptionModule';
import { SalesModule } from './components/modules/SalesModule';
import { GroupLoansModule } from './components/modules/GroupLoansModule';
import { NoteTemplateStudioModule } from './components/modules/NoteTemplateStudioModule';
import { TeamAuditModule } from './components/modules/TeamAuditModule';
import { WarehousesBatchesModule } from './components/modules/WarehousesBatchesModule';
import { ManufacturingModule } from './components/modules/ManufacturingModule';
import { DistributionDsdModule } from './components/modules/DistributionDsdModule';
import { ReturnablesAssetsModule } from './components/modules/ReturnablesAssetsModule';
import { PosHorecaModule } from './components/modules/PosHorecaModule';
import type {
  BomFormula,
  InventoryBatch,
  ProductionOrder,
  QaInspection,
  Warehouse,
  WarehouseTransfer,
} from './types/industrial';
import type {
  ComodatoAsset,
  ContainerMovement,
  DispatchLoad,
  PriceList,
  ReturnableContainerAccount,
  SalesOrder,
} from './types/distribution';
import type { PosOrder, PosShift, PosTable } from './types/pos';

const EMPTY_SNAPSHOT: ErpSnapshot = {
  workspace: null,
  settings: null,
  companies: [],
  activeCompany: null,
  products: [],
  suppliers: [],
  clients: [],
  kardex: [],
  deliveryNotes: [],
  purchaseRequests: [],
  quoteDrafts: [],
  supplierPrices: [],
  clientDotations: [],
  vendorInvoices: [],
  clientInvoices: [],
  accountingEntries: [],
  fixedAssets: [],
  workers: [],
  workerLoans: [],
  interCompanyRequests: [],
  eppRecords: [],
  payrollRecords: [],
  candidates: [],
  receptionLogs: [],
  transportTrips: [],
  machineryAssets: [],
  machineryMovements: [],
  maintenanceTasks: [],
  machineryTechnicians: [],
  supervisions: [],
  workerAttendance: [],
  cleaningSchedules: [],
  serviceCleaningPlans: [],
  sslRecords: [],
  salesQuoteRequests: [],
  specialServices: [],
  specialServiceInventory: [],
  salesOpportunities: [],
  noteTemplates: [],
  memberCredentials: [],
  inviteCodes: [],
  accessRequests: [],
  auditLogs: [],
  marketVendors: [],
  marketConnections: [],
  marketListings: [],
  marketRfqs: [],
  marketOrders: [],
  warehouses: [],
  warehouseTransfers: [],
  inventoryBatches: [],
  bomFormulas: [],
  productionOrders: [],
  qaInspections: [],
  priceLists: [],
  salesOrders: [],
  dispatchLoads: [],
  returnableContainers: [],
  containerMovements: [],
  comodatoAssets: [],
  posShifts: [],
  posOrders: [],
  posTables: [],
};

export function App() {
  const [configEpoch, setConfigEpoch] = useState(0);
  const fb = useMemo(() => getKalpeFirebase(), [configEpoch]);

  const [user, setUser] = useState<User | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [workspaces, setWorkspaces] = useState<SharedWorkspace[]>([]);
  const [loadingWorkspaces, setLoadingWorkspaces] = useState(false);
  const [selectedWorkspaceId, setSelectedWorkspaceId] = useState<string | null>(() =>
    localStorage.getItem('kalpe_selected_ws')
  );
  const [activeModule, setActiveModule] = useState<ErpModuleId>('dashboard');
  const [snapshot, setSnapshot] = useState<ErpSnapshot>(EMPTY_SNAPSHOT);
  const [darkMode, setDarkMode] = useState<boolean>(() => localStorage.getItem('kalpe_theme') !== 'light');
  const [toast, setToast] = useState<{ msg: string; tone: 'success' | 'error' } | null>(null);
  const [isOnline, setIsOnline] = useState<boolean>(() =>
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );
  const [syncFromCache, setSyncFromCache] = useState(false);
  const [hasPendingWrites, setHasPendingWrites] = useState(false);
  const [qrOpen, setQrOpen] = useState(false);
  const [importOpen, setImportOpen] = useState(false);
  const [importEntity, setImportEntity] = useState<ImportEntityType>('PRODUCTS');
  const [vendorPortalOpen, setVendorPortalOpen] = useState(false);
  const [legalOpen, setLegalOpen] = useState(false);
  const [superAdminOpen, setSuperAdminOpen] = useState(false);
  const [isSuperAdmin, setIsSuperAdmin] = useState(false);
  const [manualSignalSaver, setManualSignalSaver] = useState<boolean>(() => {
    try {
      return localStorage.getItem(MANUAL_SIGNAL_SAVER_KEY) === '1';
    } catch {
      return false;
    }
  });
  const [slowConnection, setSlowConnection] = useState(false);
  const [connectionLabel, setConnectionLabel] = useState('Red estable');
  const [permissionsModalOpen, setPermissionsModalOpen] = useState(false);
  const [firstLaunchPermsPrompt, setFirstLaunchPermsPrompt] = useState(false);
  const [printPreviewReq, setPrintPreviewReq] = useState<PrintPreviewRequest | null>(null);

  const lastLocalCompanySwitchRef = useRef<string | null>(null);
  const prevKnownCompanyIdRef = useRef<string | null>(null);
  const lastListenerErrorAtRef = useRef<number>(0);

  const notify = useCallback((msg: string, tone: 'success' | 'error' = 'success') => {
    if (tone === 'error') {
      const lower = String(msg || '').toLowerCase();
      const isRawFirebase =
        lower.includes('missing or insufficient permissions') ||
        lower.includes('permission_denied') ||
        lower.includes('unsupported field value') ||
        lower.includes('firebaseerror') ||
        lower.includes('function updatedoc()') ||
        lower.includes('function setdoc()');
      setToast({ msg: isRawFirebase ? formatFirestoreError(new Error(msg)) : msg, tone });
      return;
    }
    setToast({ msg, tone });
  }, []);

  useEffect(() => {
    const unsubPrint = subscribePrintPreview((req) => {
      setPrintPreviewReq(req);
    });
    const unsubExport = subscribeExportFeedback((msg, tone) => {
      notify(msg, tone);
    });
    return () => {
      unsubPrint();
      unsubExport();
    };
  }, [notify]);

  const openImport = useCallback((entity: ImportEntityType = 'PRODUCTS') => {
    setImportEntity(entity);
    setImportOpen(true);
  }, []);

  const handleToggleManualSignalSaver = useCallback(
    (enabled: boolean) => {
      setManualSignalSaver(enabled);
      try {
        localStorage.setItem(MANUAL_SIGNAL_SAVER_KEY, enabled ? '1' : '0');
      } catch {
        // ignore
      }
      notify(
        enabled
          ? 'Modo Ahorro de Señal activado. Los cambios se guardarán en caché local hasta reconectar.'
          : 'Modo en línea restaurado. Sincronizando cambios pendientes...'
      );
    },
    [notify]
  );

  useEffect(() => {
    const updateConnectionInfo = () => {
      const navConn = (
        navigator as Navigator & {
          connection?: {
            effectiveType?: string;
            saveData?: boolean;
            addEventListener?: (t: string, cb: () => void) => void;
            removeEventListener?: (t: string, cb: () => void) => void;
          };
        }
      ).connection;
      if (!navigator.onLine) {
        setIsOnline(false);
        setSlowConnection(false);
        setConnectionLabel('Sin señal');
        return;
      }
      setIsOnline(true);
      const eff = String(navConn?.effectiveType || '').toLowerCase();
      const saveData = Boolean(navConn?.saveData);
      const isSlow = saveData || eff === 'slow-2g' || eff === '2g';
      setSlowConnection(isSlow);
      setConnectionLabel(
        saveData
          ? 'Ahorro de datos'
          : eff
            ? eff.toUpperCase()
            : 'Red estable'
      );
    };

    updateConnectionInfo();
    window.addEventListener('online', updateConnectionInfo);
    window.addEventListener('offline', updateConnectionInfo);
    const navConn = (
      navigator as Navigator & {
        connection?: {
          addEventListener?: (t: string, cb: () => void) => void;
          removeEventListener?: (t: string, cb: () => void) => void;
        };
      }
    ).connection;
    navConn?.addEventListener?.('change', updateConnectionInfo);
    return () => {
      window.removeEventListener('online', updateConnectionInfo);
      window.removeEventListener('offline', updateConnectionInfo);
      navConn?.removeEventListener?.('change', updateConnectionInfo);
    };
  }, []);

  // Real Firestore network suspension when offline or in Signal-Saver mode (stops retry churn & saves data/battery)
  useEffect(() => {
    if (!fb) return;
    const shouldStayOnline = isOnline && !manualSignalSaver;
    if (shouldStayOnline) {
      void enableNetwork(fb.db).catch(() => {});
    } else {
      void disableNetwork(fb.db).catch(() => {});
    }
  }, [fb, isOnline, manualSignalSaver]);

  // Prompt device permissions & signal center once on first startup after entering a project
  useEffect(() => {
    if (!user || !selectedWorkspaceId) return;
    try {
      if (!localStorage.getItem(STARTUP_PERMS_STORAGE_KEY)) {
        setFirstLaunchPermsPrompt(true);
        setPermissionsModalOpen(true);
      }
    } catch {
      // ignore
    }
  }, [user, selectedWorkspaceId]);

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(null), 4000);
    return () => clearTimeout(t);
  }, [toast]);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', darkMode);
    localStorage.setItem('kalpe_theme', darkMode ? 'dark' : 'light');
  }, [darkMode]);

  useEffect(() => {
    if (!fb) {
      setAuthReady(true);
      setUser(null);
      return;
    }
    const unsub = onAuthStateChanged(fb.auth, (nextUser) => {
      setUser(nextUser);
      setAuthReady(true);
      if (nextUser) {
        void isCurrentUserSuperAdmin().then(setIsSuperAdmin);
      } else {
        setIsSuperAdmin(false);
      }
    });
    return () => unsub();
  }, [fb]);

  useEffect(() => {
    if (!fb || !user) {
      setWorkspaces([]);
      return;
    }
    setLoadingWorkspaces(true);
    const q = query(collection(fb.db, 'workspaces'), where('memberUids', 'array-contains', user.uid));
    const unsub = onSnapshot(
      q,
      (snap) => {
        const list = snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<SharedWorkspace, 'id'>) }));
        setWorkspaces(list);
        setLoadingWorkspaces(false);
      },
      (err) => {
        notify(formatFirestoreError(err, 'No se pudieron cargar los proyectos'), 'error');
        setLoadingWorkspaces(false);
      }
    );
    return () => unsub();
  }, [fb, user, notify]);

  const activeWorkspaceFromList = useMemo(
    () => workspaces.find((w) => w.id === selectedWorkspaceId) || null,
    [workspaces, selectedWorkspaceId]
  );
  const activeRoleKey = activeWorkspaceFromList?.memberRoles?.[user?.uid || ''] || '';
  const activeOwnerUid = activeWorkspaceFromList?.ownerUid || '';

  useEffect(() => {
    if (!fb || !user || !selectedWorkspaceId) {
      setSnapshot(EMPTY_SNAPSHOT);
      setSyncFromCache(false);
      setHasPendingWrites(false);
      prevKnownCompanyIdRef.current = null;
      lastLocalCompanySwitchRef.current = null;
      return;
    }
    let disposed = false;
    const wsId = selectedWorkspaceId;
    const roleCaps = getRoleCapabilities(activeWorkspaceFromList, user.uid, activeRoleKey);
    const unsubs: Unsubscribe[] = [];
    const reportListenerError = (label: string, err: { code?: string; message?: string }) => {
      if (disposed) return;
      const now = Date.now();
      if (now - lastListenerErrorAtRef.current < 12000) return;
      lastListenerErrorAtRef.current = now;
      notify(formatFirestoreError(err, `Sincronización (${label})`), 'error');
    };

    const bindCol = <T extends { id: string }>(colName: string, key: keyof ErpSnapshot, silent = false) => {
      const u = onSnapshot(
        collection(fb.db, 'workspaces', wsId, colName),
        (snap) => {
          if (disposed) return;
          const items = snap.docs.map((d) => ({ id: d.id, ...d.data() }) as T);
          setSnapshot((prev) => ({ ...prev, [key]: items }));
        },
        (err) => {
          if (!silent) reportListenerError(colName, err);
        }
      );
      unsubs.push(u);
    };

    unsubs.push(
      onSnapshot(
        doc(fb.db, 'workspaces', wsId),
        { includeMetadataChanges: true },
        (d) => {
          setSyncFromCache(d.metadata.fromCache);
          setHasPendingWrites(d.metadata.hasPendingWrites);
          if (!d.exists()) {
            setSelectedWorkspaceId(null);
            localStorage.removeItem('kalpe_selected_ws');
            return;
          }
          setSnapshot((prev) => ({
            ...prev,
            workspace: { id: d.id, ...(d.data() as Omit<SharedWorkspace, 'id'>) },
          }));
        },
        (err) => reportListenerError('proyecto', err)
      )
    );

    unsubs.push(
      onSnapshot(
        collection(fb.db, 'workspaces', wsId, 'settings'),
        { includeMetadataChanges: true },
        (snap) => {
          setSyncFromCache(snap.metadata.fromCache);
          setHasPendingWrites(snap.metadata.hasPendingWrites);
          const chosen =
            snap.docs.find((d) => d.id === 'global') ||
            snap.docs.find((d) => d.id === 'main') ||
            snap.docs[0];
          const settings = chosen ? ({ id: chosen.id, ...chosen.data() } as WorkspaceSettings) : null;
          setSnapshot((prev) => ({ ...prev, settings }));
        },
        (err) => reportListenerError('configuración', err)
      )
    );

    bindCol<Company>('companies', 'companies');
    bindCol<Product>('products', 'products');
    bindCol<Supplier>('suppliers', 'suppliers');
    bindCol<ClientSite>('clients', 'clients');
    bindCol<KardexMovement>('kardex', 'kardex');
    bindCol<DeliveryNote>('delivery_notes', 'deliveryNotes');
    bindCol<PurchaseRequest>('purchase_requests', 'purchaseRequests');
    bindCol<QuoteDraftDocument>('quote_drafts', 'quoteDrafts', true);
    bindCol<SupplierPriceEntry>('supplier_prices', 'supplierPrices');
    bindCol<ClientDotationItem>('client_dotations', 'clientDotations', true);
    bindCol<VendorInvoice>('vendor_invoices', 'vendorInvoices');
    bindCol<ClientInvoice>('client_invoices', 'clientInvoices');
    bindCol<AccountingEntry>('accounting_entries', 'accountingEntries');
    bindCol<CompanyFixedAsset>('company_fixed_assets', 'fixedAssets');
    bindCol<Worker>('workers', 'workers');
    bindCol<WorkerLoan>('worker_loans', 'workerLoans');
    bindCol<InterCompanyStockRequest>('inter_company_requests', 'interCompanyRequests', true);
    bindCol<EppRecord>('epp_records', 'eppRecords');
    bindCol<PayrollRecord>('payroll_records', 'payrollRecords');
    bindCol<RecruitmentCandidate>('recruitment_candidates', 'candidates');
    bindCol<ReceptionLog>('reception_logs', 'receptionLogs');
    bindCol<TransportTrip>('transport_trips', 'transportTrips');
    bindCol<MachineryAsset>('machinery_assets', 'machineryAssets');
    bindCol<MachineryMovement>('machinery_movements', 'machineryMovements', true);
    bindCol<MaintenanceTask>('maintenance_tasks', 'maintenanceTasks');
    bindCol<MachineryTechnician>('machinery_technicians', 'machineryTechnicians', true);
    bindCol<OperationSupervision>('operation_supervisions', 'supervisions');
    bindCol<WorkerAttendanceEntry>('worker_attendance', 'workerAttendance', true);
    bindCol<CleaningScheduleItem>('cleaning_schedules', 'cleaningSchedules', true);
    bindCol<ServiceCleaningPlan>('service_cleaning_plans', 'serviceCleaningPlans', true);
    bindCol<SslRecord>('ssl_records', 'sslRecords', true);
    bindCol<SalesQuoteRequest>('sales_quote_requests', 'salesQuoteRequests', true);
    bindCol<SpecialService>('special_services', 'specialServices');
    bindCol<SpecialServiceInventoryItem>('special_service_inventory', 'specialServiceInventory', true);
    bindCol<SalesOpportunity>('sales_opportunities', 'salesOpportunities');
    bindCol<NoteTemplateConfig>('note_templates', 'noteTemplates', true);
    if (roleCaps.canListMemberCredentials) {
      bindCol<WorkspaceMemberCredential>('member_credentials', 'memberCredentials', true);
    } else {
      setSnapshot((prev) => ({ ...prev, memberCredentials: [] }));
    }
    bindCol<AuditLogEntry>('audit_logs', 'auditLogs', true);
    bindCol<Warehouse>('warehouses', 'warehouses', true);
    bindCol<WarehouseTransfer>('warehouse_transfers', 'warehouseTransfers', true);
    bindCol<InventoryBatch>('inventory_batches', 'inventoryBatches', true);
    bindCol<BomFormula>('bom_formulas', 'bomFormulas', true);
    bindCol<ProductionOrder>('production_orders', 'productionOrders', true);
    bindCol<QaInspection>('qa_inspections', 'qaInspections', true);
    bindCol<PriceList>('price_lists', 'priceLists', true);
    bindCol<SalesOrder>('sales_orders', 'salesOrders', true);
    bindCol<DispatchLoad>('dispatch_loads', 'dispatchLoads', true);
    bindCol<ReturnableContainerAccount>('returnable_containers', 'returnableContainers', true);
    bindCol<ContainerMovement>('container_movements', 'containerMovements', true);
    bindCol<ComodatoAsset>('comodato_assets', 'comodatoAssets', true);
    bindCol<PosShift>('pos_shifts', 'posShifts', true);
    bindCol<PosOrder>('pos_orders', 'posOrders', true);
    bindCol<PosTable>('pos_tables', 'posTables', true);

    if (roleCaps.isOwner || roleCaps.isGerencia) {
      unsubs.push(
        onSnapshot(
          query(collection(fb.db, 'invite_codes'), where('ownerUid', '==', user.uid)),
          (snap) => {
            if (disposed) return;
            const list = snap.docs
              .map((d) => ({ id: d.id, ...(d.data() as Omit<WorkspaceInviteCode, 'id'>) }))
              .filter((c) => c.workspaceId === wsId);
            setSnapshot((prev) => ({ ...prev, inviteCodes: list }));
          },
          () => {}
        )
      );

      unsubs.push(
        onSnapshot(
          query(collection(fb.db, 'workspace_access_requests'), where('ownerUid', '==', user.uid)),
          (snap) => {
            if (disposed) return;
            const list = snap.docs
              .map((d) => ({ id: d.id, ...(d.data() as Omit<WorkspaceAccessRequest, 'id'>) }))
              .filter((r) => r.workspaceId === wsId);
            setSnapshot((prev) => ({ ...prev, accessRequests: list }));
          },
          () => {}
        )
      );
    } else {
      setSnapshot((prev) => ({ ...prev, inviteCodes: [], accessRequests: [] }));
    }

    unsubs.push(
      onSnapshot(
        collection(fb.db, 'market_vendors'),
        (snap) => {
          if (disposed) return;
          const list = snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketVendor, 'id'>) }));
          setSnapshot((prev) => ({ ...prev, marketVendors: list }));
        },
        () => {}
      )
    );

    if (roleCaps.canListMarketConnections) {
      unsubs.push(
        onSnapshot(
          query(collection(fb.db, 'market_connections'), where('buyerWorkspaceId', '==', wsId)),
          (snap) => {
            if (disposed) return;
            const list = snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketConnection, 'id'>) }));
            setSnapshot((prev) => ({ ...prev, marketConnections: list }));
          },
          () => {}
        )
      );
    } else {
      setSnapshot((prev) => ({ ...prev, marketConnections: [] }));
    }

    unsubs.push(
      onSnapshot(
        collection(fb.db, 'market_listings'),
        (snap) => {
          const list = snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketListing, 'id'>) }));
          setSnapshot((prev) => ({ ...prev, marketListings: list }));
        },
        () => {}
      )
    );

    let wsRfqs: MarketRfq[] = [];
    let openRfqs: MarketRfq[] = [];
    const mergeRfqs = () => {
      const map = new Map<string, MarketRfq>();
      for (const r of wsRfqs) map.set(r.id, r);
      for (const r of openRfqs) map.set(r.id, r);
      setSnapshot((prev) => ({ ...prev, marketRfqs: Array.from(map.values()) }));
    };

    unsubs.push(
      onSnapshot(
        query(collection(fb.db, 'market_rfqs'), where('buyerWorkspaceId', '==', wsId)),
        (snap) => {
          wsRfqs = snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketRfq, 'id'>) }));
          mergeRfqs();
        },
        () => {}
      )
    );

    unsubs.push(
      onSnapshot(
        query(
          collection(fb.db, 'market_rfqs'),
          where('isOpenMarket', '==', true),
          where('status', '==', 'ABIERTA')
        ),
        (snap) => {
          openRfqs = snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketRfq, 'id'>) }));
          mergeRfqs();
        },
        () => {}
      )
    );

    unsubs.push(
      onSnapshot(
        query(collection(fb.db, 'market_orders'), where('buyerWorkspaceId', '==', wsId)),
        (snap) => {
          const list = snap.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<MarketOrder, 'id'>) }));
          setSnapshot((prev) => ({ ...prev, marketOrders: list }));
        },
        () => {}
      )
    );

    return () => {
      disposed = true;
      unsubs.forEach((u) => u());
    };
  }, [fb, user, selectedWorkspaceId, activeRoleKey, activeOwnerUid, notify]);

  const resolvedSnapshot: ErpSnapshot = useMemo(() => {
    const nat = (a?: string, b?: string) =>
      (a || '').localeCompare(b || '', 'es', { numeric: true, sensitivity: 'base' });
    const tsSec = (v: unknown): number => {
      if (!v) return 0;
      if (typeof v === 'object' && v !== null) {
        const o = v as { seconds?: number; toMillis?: () => number };
        if (typeof o.seconds === 'number') return o.seconds;
        if (typeof o.toMillis === 'function') return Math.floor(o.toMillis() / 1000);
      }
      if (typeof v === 'number') return v > 1e12 ? Math.floor(v / 1000) : v;
      if (typeof v === 'string') {
        const t = Date.parse(v);
        return Number.isNaN(t) ? 0 : Math.floor(t / 1000);
      }
      return 0;
    };
    const byCreatedDesc = <T extends object>(
      list: T[],
      codeFallback?: (item: T) => string | undefined
    ): T[] =>
      [...list].sort((a, b) => {
        const diff =
          tsSec((b as { createdAt?: unknown }).createdAt) -
          tsSec((a as { createdAt?: unknown }).createdAt);
        if (diff !== 0) return diff;
        return codeFallback ? nat(codeFallback(b), codeFallback(a)) : 0;
      });

    const sortedCompanies = [...snapshot.companies].sort((a, b) => nat(a.shortName || a.name, b.shortName || b.name));
    const activeCompany =
      sortedCompanies.find((c) => c.id === snapshot.settings?.activeCompanyId) ||
      sortedCompanies[0] ||
      null;

    return {
      ...snapshot,
      companies: sortedCompanies,
      activeCompany,
      products: [...snapshot.products].sort((a, b) => nat(a.sku, b.sku) || nat(a.description, b.description)),
      suppliers: [...snapshot.suppliers].sort((a, b) => nat(a.name, b.name)),
      clients: [...snapshot.clients].sort((a, b) => nat(a.name, b.name)),
      kardex: byCreatedDesc(snapshot.kardex, (x) => x.documentRef),
      deliveryNotes: byCreatedDesc(snapshot.deliveryNotes, (x) => x.controlNumber),
      purchaseRequests: byCreatedDesc(snapshot.purchaseRequests, (x) => x.requestCode),
      quoteDrafts: [...snapshot.quoteDrafts].sort(
        (a, b) => (tsSec(b.updatedAt) || tsSec(b.createdAt)) - (tsSec(a.updatedAt) || tsSec(a.createdAt))
      ),
      supplierPrices: [...snapshot.supplierPrices].sort(
        (a, b) => nat(a.productSku, b.productSku) || (a.unitPriceUsd || 0) - (b.unitPriceUsd || 0)
      ),
      clientDotations: [...snapshot.clientDotations].sort(
        (a, b) => nat(a.clientName, b.clientName) || nat(a.productSku, b.productSku)
      ),
      vendorInvoices: [...snapshot.vendorInvoices].sort((a, b) => {
        const aPaid = a.status === 'PAGADA' ? 1 : 0;
        const bPaid = b.status === 'PAGADA' ? 1 : 0;
        if (aPaid !== bPaid) return aPaid - bPaid;
        const tDiff = tsSec(b.createdAt) - tsSec(a.createdAt);
        if (tDiff !== 0) return tDiff;
        return nat(b.issueDate || b.invoiceNumber, a.issueDate || a.invoiceNumber);
      }),
      clientInvoices: [...snapshot.clientInvoices].sort((a, b) => {
        const aDone = a.status === 'COBRADA' || a.status === 'ANULADA' ? 1 : 0;
        const bDone = b.status === 'COBRADA' || b.status === 'ANULADA' ? 1 : 0;
        if (aDone !== bDone) return aDone - bDone;
        const tDiff = tsSec(b.createdAt) - tsSec(a.createdAt);
        if (tDiff !== 0) return tDiff;
        return nat(b.issueDate || b.invoiceNumber, a.issueDate || a.invoiceNumber);
      }),
      accountingEntries: [...snapshot.accountingEntries].sort(
        (a, b) => nat(b.entryDate, a.entryDate) || tsSec(b.createdAt) - tsSec(a.createdAt)
      ),
      fixedAssets: [...snapshot.fixedAssets].sort((a, b) => nat(a.assetCode, b.assetCode)),
      workers: [...snapshot.workers].sort((a, b) => nat(a.fullName, b.fullName)),
      workerLoans: byCreatedDesc(snapshot.workerLoans),
      interCompanyRequests: byCreatedDesc(snapshot.interCompanyRequests),
      eppRecords: [...snapshot.eppRecords].sort(
        (a, b) =>
          nat(b.recordDate, a.recordDate) ||
          tsSec(b.createdAt) - tsSec(a.createdAt) ||
          nat(b.controlNumber, a.controlNumber)
      ),
      payrollRecords: byCreatedDesc(snapshot.payrollRecords, (x) => `${x.periodMonth}-${x.workerName}`),
      candidates: byCreatedDesc(snapshot.candidates),
      receptionLogs: byCreatedDesc(snapshot.receptionLogs),
      transportTrips: byCreatedDesc(snapshot.transportTrips, (x) => x.tripCode),
      machineryAssets: [...snapshot.machineryAssets].sort((a, b) => nat(a.code, b.code)),
      machineryMovements: byCreatedDesc(snapshot.machineryMovements, (x) => x.controlNumber),
      maintenanceTasks: [...snapshot.maintenanceTasks].sort((a, b) => {
        const aDone = a.status === 'EJECUTADA' ? 1 : 0;
        const bDone = b.status === 'EJECUTADA' ? 1 : 0;
        if (aDone !== bDone) return aDone - bDone;
        return (
          (a.scheduledDate || '').localeCompare(b.scheduledDate || '') ||
          nat(a.location, b.location) ||
          nat(a.assetCode, b.assetCode)
        );
      }),
      machineryTechnicians: [...snapshot.machineryTechnicians].sort((a, b) => nat(a.fullName, b.fullName)),
      supervisions: [...snapshot.supervisions].sort(
        (a, b) => nat(b.reportDate, a.reportDate) || tsSec(b.createdAt) - tsSec(a.createdAt)
      ),
      workerAttendance: [...snapshot.workerAttendance].sort(
        (a, b) => nat(b.attendanceDate, a.attendanceDate) || tsSec(b.createdAt) - tsSec(a.createdAt)
      ),
      cleaningSchedules: [...snapshot.cleaningSchedules].sort(
        (a, b) => nat(a.scheduledVisitDate, b.scheduledVisitDate) || nat(a.clientName, b.clientName)
      ),
      specialServices: byCreatedDesc(snapshot.specialServices, (x) => x.serviceCode),
      specialServiceInventory: [...snapshot.specialServiceInventory].sort((a, b) => nat(a.code, b.code)),
      salesOpportunities: byCreatedDesc(snapshot.salesOpportunities, (x) => x.proposalCode),
      auditLogs: byCreatedDesc(snapshot.auditLogs),
      inviteCodes: byCreatedDesc(snapshot.inviteCodes, (x) => x.code),
      accessRequests: byCreatedDesc(snapshot.accessRequests),
      marketOrders: byCreatedDesc(snapshot.marketOrders, (x) => x.orderCode),
      marketRfqs: byCreatedDesc(snapshot.marketRfqs, (x) => x.rfqCode),
      posShifts: byCreatedDesc(snapshot.posShifts || [], (x) => x.shiftCode),
      posOrders: byCreatedDesc(snapshot.posOrders || [], (x) => x.ticketCode),
      posTables: [...(snapshot.posTables || [])].sort((a, b) => nat(a.zone, b.zone) || nat(a.tableCode, b.tableCode)),
    };
  }, [snapshot]);

  useEffect(() => {
    const remoteCompany = resolvedSnapshot.activeCompany;
    if (!remoteCompany) return;
    if (prevKnownCompanyIdRef.current === null) {
      prevKnownCompanyIdRef.current = remoteCompany.id;
      return;
    }
    if (prevKnownCompanyIdRef.current !== remoteCompany.id) {
      const wasLocal = lastLocalCompanySwitchRef.current === remoteCompany.id;
      prevKnownCompanyIdRef.current = remoteCompany.id;
      lastLocalCompanySwitchRef.current = null;
      if (!wasLocal) {
        notify(`Otro dispositivo cambió la empresa activa a ${remoteCompany.name}.`);
      }
    }
  }, [resolvedSnapshot.activeCompany, notify]);

  const handleSelectWorkspace = (id: string) => {
    setSelectedWorkspaceId(id);
    localStorage.setItem('kalpe_selected_ws', id);
    setActiveModule('dashboard');
  };

  const handleSignOut = async () => {
    setSelectedWorkspaceId(null);
    localStorage.removeItem('kalpe_selected_ws');
    await signOutKalpe();
  };

  if (!authReady) {
    return (
      <div className="flex h-screen items-center justify-center bg-kalpe-bg text-sm font-semibold text-kalpe-inkMuted">
        Iniciando Kalpe ERP...
      </div>
    );
  }

  if (!fb || !user) {
    return <AuthScreen onConfigSaved={() => setConfigEpoch((e) => e + 1)} />;
  }

  if (vendorPortalOpen) {
    return (
      <>
        <VendorPortalScreen
          db={fb.db}
          user={user}
          availableWorkspaces={workspaces}
          onBack={() => setVendorPortalOpen(false)}
          onNotify={notify}
        />
        <PrintPreviewModal
          request={printPreviewReq}
          onClose={() => setPrintPreviewReq(null)}
          onNotify={notify}
        />
        {toast && (
          <div
            className={`fixed bottom-5 right-5 z-50 rounded-xl px-4 py-3 text-xs font-bold shadow-xl ${
              toast.tone === 'error' ? 'bg-kalpe-crimson text-white' : 'bg-kalpe-emerald text-white'
            }`}
          >
            {toast.msg}
          </div>
        )}
      </>
    );
  }

  const activeWorkspace = workspaces.find((w) => w.id === selectedWorkspaceId);

  if (!selectedWorkspaceId || !activeWorkspace) {
    return (
      <>
        <ProjectHubScreen
          user={user}
          db={fb.db}
          workspaces={workspaces}
          loading={loadingWorkspaces}
          onSelectWorkspace={handleSelectWorkspace}
          onOpenVendorPortal={() => setVendorPortalOpen(true)}
          onSignOut={() => void handleSignOut()}
          onNotify={notify}
        />
        {toast && (
          <div
            className={`fixed bottom-5 right-5 z-50 rounded-xl px-4 py-3 text-xs font-bold shadow-xl ${
              toast.tone === 'error' ? 'bg-kalpe-crimson text-white' : 'bg-kalpe-emerald text-white'
            }`}
          >
            {toast.msg}
          </div>
        )}
      </>
    );
  }

  const userRole = activeWorkspace.memberRoles?.[user.uid] || 'GERENCIA';

  const handleSwitchCompany = async (company: Company) => {
    try {
      lastLocalCompanySwitchRef.current = company.id;
      await updateWorkspaceSettings(fb.db, activeWorkspace.id, user, {
        activeCompanyId: company.id,
        settingsDocId: resolvedSnapshot.settings?.id,
      });
      notify(`Empresa activa sincronizada a ${company.name}.`);
    } catch (err) {
      notify(formatFirestoreError(err, 'No se pudo cambiar la empresa activa'), 'error');
    }
  };

  const handleUpdateBcv = async (rate: number) => {
    try {
      await updateWorkspaceSettings(fb.db, activeWorkspace.id, user, {
        bcvRate: rate,
        bcvLastSyncDate: new Date().toISOString().slice(0, 10),
        bcvSource: 'Manual',
        settingsDocId: resolvedSnapshot.settings?.id,
      });
      notify(`Tasa BCV actualizada a Bs. ${rate.toFixed(2)}.`);
    } catch (err) {
      notify(formatFirestoreError(err, 'No se pudo actualizar la tasa BCV'), 'error');
    }
  };

  const handleSyncBcv = async (): Promise<number | null> => {
    try {
      const res = await fetchOfficialBcvRate(fb.db);
      await updateWorkspaceSettings(fb.db, activeWorkspace.id, user, {
        bcvRate: res.rate,
        bcvLastSyncDate: res.effectiveDate,
        bcvSource: res.source,
        settingsDocId: resolvedSnapshot.settings?.id,
      });
      notify(`Tasa oficial BCV sincronizada: Bs. ${res.rate.toFixed(2)} (${res.source}).`);
      return res.rate;
    } catch (err) {
      notify(formatFirestoreError(err, 'Error sincronizando tasa BCV'), 'error');
      return null;
    }
  };

  const commonProps = {
    db: fb.db,
    user,
    role: userRole,
    snapshot: resolvedSnapshot,
    onNotify: notify,
  };

  return (
    <>
      <AppShell
        snapshot={resolvedSnapshot}
        activeModule={activeModule}
        userRole={userRole}
        userName={user.displayName || user.email || 'Usuario'}
        darkMode={darkMode}
        isOnline={isOnline}
        syncFromCache={syncFromCache}
        hasPendingWrites={hasPendingWrites}
        manualSignalSaver={manualSignalSaver}
        slowConnection={slowConnection}
        connectionLabel={connectionLabel}
        onToggleManualSignalSaver={handleToggleManualSignalSaver}
        onOpenPermissionsSignal={() => {
          setFirstLaunchPermsPrompt(false);
          setPermissionsModalOpen(true);
        }}
        onToggleTheme={() => setDarkMode((d) => !d)}
        onSelectModule={setActiveModule}
        onConfirmSwitchCompany={handleSwitchCompany}
        onUpdateBcvRate={handleUpdateBcv}
        onSyncBcvRate={handleSyncBcv}
        onOpenQrScanner={() => setQrOpen(true)}
        onOpenImport={() => openImport('PRODUCTS')}
        onOpenLegal={() => setLegalOpen(true)}
        onOpenSuperAdmin={() => setSuperAdminOpen(true)}
        isSuperAdmin={isSuperAdmin}
        onBackToProjects={() => {
          setSelectedWorkspaceId(null);
          localStorage.removeItem('kalpe_selected_ws');
        }}
        onSignOut={() => void handleSignOut()}
      >
        <ModuleErrorBoundary key={activeModule} moduleName={activeModule}>
        {(() => {
          const deptMap: Partial<Record<ErpModuleId, DepartmentKpiItem['id']>> = {
            purchases: 'purchases',
            market: 'purchases',
            operations: 'operations',
            catalogs: 'catalogs',
            deliveries: 'catalogs',
            kardex: 'catalogs',
            mrp: 'catalogs',
            group_loans: 'catalogs',
            transport: 'transport',
            machinery: 'machinery',
            finance: 'finance',
            hr: 'hr',
            epp: 'hr',
            sales: 'sales',
            reception: 'reception',
          };
          const deptId = deptMap[activeModule];
          return deptId ? (
            <div className="mb-4">
              <DepartmentEfficiencyBanner snapshot={resolvedSnapshot} departmentId={deptId} />
            </div>
          ) : null;
        })()}
        {activeModule === 'dashboard' && (
          <DashboardModule
            {...commonProps}
            onNavigate={setActiveModule}
            onRequestSwitchCompany={handleSwitchCompany}
            onOpenQrScanner={() => setQrOpen(true)}
            onOpenImport={openImport}
          />
        )}
        {activeModule === 'catalogs' && (
          <CatalogsModule
            {...commonProps}
            onRequestSwitchCompany={handleSwitchCompany}
            onOpenImport={openImport}
            onNavigate={setActiveModule}
          />
        )}
        {activeModule === 'deliveries' && <DeliveryNotesModule {...commonProps} />}
        {activeModule === 'transport' && <TransportModule {...commonProps} />}
        {activeModule === 'group_loans' && <GroupLoansModule {...commonProps} />}
        {activeModule === 'mrp' && <MrpModule {...commonProps} onOpenImport={openImport} />}
        {activeModule === 'kardex' && <KardexModule {...commonProps} />}
        {activeModule === 'warehouses_batches' && <WarehousesBatchesModule {...commonProps} />}
        {activeModule === 'manufacturing' && <ManufacturingModule {...commonProps} />}
        {activeModule === 'distribution_dsd' && <DistributionDsdModule {...commonProps} />}
        {activeModule === 'returnables_assets' && <ReturnablesAssetsModule {...commonProps} />}
        {activeModule === 'pos_horeca' && <PosHorecaModule {...commonProps} />}
        {activeModule === 'purchases' && <PurchasesModule {...commonProps} />}
        {activeModule === 'market' && (
          <MarketModule {...commonProps} onOpenVendorPortal={() => setVendorPortalOpen(true)} />
        )}
        {activeModule === 'finance' && <FinanceModule {...commonProps} />}
        {activeModule === 'operations' && <OperationsModule {...commonProps} />}
        {activeModule === 'epp' && <HrModule {...commonProps} onOpenImport={openImport} initialTab="epp" />}
        {activeModule === 'machinery' && <MachineryModule {...commonProps} onOpenImport={openImport} />}
        {activeModule === 'hr' && <HrModule {...commonProps} onOpenImport={openImport} initialTab="payroll" />}
        {activeModule === 'reception' && (
          <ReceptionModule {...commonProps} onOpenQrScanner={() => setQrOpen(true)} />
        )}
        {activeModule === 'sales' && (
          <SalesModule {...commonProps} onNavigate={setActiveModule} />
        )}
        {activeModule === 'note_editor' && <NoteTemplateStudioModule {...commonProps} />}
        {activeModule === 'team' && (
          <TeamAuditModule {...commonProps} onOpenQrScanner={() => setQrOpen(true)} />
        )}
        </ModuleErrorBoundary>
      </AppShell>

      <QrScannerModal
        open={qrOpen}
        snapshot={resolvedSnapshot}
        onClose={() => setQrOpen(false)}
        onNavigateModule={(mod) => setActiveModule(mod)}
      />

      <ImportCenterModal
        open={importOpen}
        db={fb.db}
        user={user}
        role={userRole}
        snapshot={resolvedSnapshot}
        initialEntity={importEntity}
        onClose={() => setImportOpen(false)}
        onNotify={notify}
      />

      <LegalPrivacyModal
        open={legalOpen}
        userEmail={user.email}
        onClose={() => setLegalOpen(false)}
        onAccountDeleted={() => void handleSignOut()}
        onNotify={notify}
      />

      <SuperAdminModal
        open={superAdminOpen}
        onClose={() => setSuperAdminOpen(false)}
        onNotify={notify}
      />

      <PermissionsSignalModal
        open={permissionsModalOpen}
        isFirstLaunchPrompt={firstLaunchPermsPrompt}
        isOnline={isOnline}
        syncFromCache={syncFromCache}
        hasPendingWrites={hasPendingWrites}
        manualSignalSaver={manualSignalSaver}
        slowConnection={slowConnection}
        connectionLabel={connectionLabel}
        bcvRate={resolvedSnapshot.settings?.bcvRate || 45}
        bcvLastSyncDate={resolvedSnapshot.settings?.bcvLastSyncDate}
        onToggleManualSignalSaver={handleToggleManualSignalSaver}
        onSyncBcvRate={handleSyncBcv}
        onNotify={notify}
        onClose={() => {
          setPermissionsModalOpen(false);
          setFirstLaunchPermsPrompt(false);
        }}
      />

      <PrintPreviewModal
        request={printPreviewReq}
        onClose={() => setPrintPreviewReq(null)}
        onNotify={notify}
      />

      {toast && (
        <div
          className={`no-print fixed bottom-20 right-5 z-50 rounded-xl px-4 py-3 text-xs font-bold shadow-xl lg:bottom-5 ${
            toast.tone === 'error' ? 'bg-kalpe-crimson text-white' : 'bg-kalpe-emerald text-white'
          }`}
        >
          {toast.msg}
        </div>
      )}
    </>
  );
}
