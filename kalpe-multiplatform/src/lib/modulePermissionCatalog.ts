import type { CustomRoleDefinition, ErpRole } from './types';

export type ConfigurableActionKey =
  | 'canApprovePurchases'
  | 'canReceivePurchases'
  | 'canPayInvoices'
  | 'canVoidNotes'
  | 'canManageCatalogs'
  | 'canManageMaintenance'
  | 'canManageQuotes'
  | 'canManageSales'
  | 'canExportData';

export interface ModuleOperationSpec {
  id: string;
  label: string;
  detail: string;
  configurableAction?: ConfigurableActionKey;
  builtInRoles: string[];
  strictRoles?: string[];
  customFlag?: ConfigurableActionKey;
  alwaysGranted?: boolean;
}

export interface ModulePermissionGroup {
  code: string;
  label: string;
  department: string;
  operations: ModuleOperationSpec[];
}

export const MODULE_PERMISSION_CATALOG: ModulePermissionGroup[] = [
  {
    code: 'DASHBOARD',
    label: 'Panel Principal',
    department: 'General',
    operations: [
      { id: 'dash_view', label: 'Ver indicadores y alertas ejecutivas', detail: 'Acceso base al resumen del proyecto.', builtInRoles: [], alwaysGranted: true },
      { id: 'dash_export', label: 'Exportar documentos PDF y reportes', detail: 'Genera reportes PDF y hojas de cálculo.', configurableAction: 'canExportData', customFlag: 'canExportData', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'ALMACEN', 'MANTENIMIENTO', 'OPERACIONES', 'VENTAS', 'RRHH', 'TRANSPORTE', 'PRODUCCION', 'CALIDAD', 'CAJERO', 'MESERO'] },
    ],
  },
  {
    code: 'PURCHASES',
    label: 'Compras y Cotizador',
    department: 'Compras y Finanzas',
    operations: [
      { id: 'pur_quote', label: 'Crear y enviar cotizaciones / OC', detail: 'Arma borradores multi-proveedor y solicitudes.', configurableAction: 'canManageQuotes', customFlag: 'canManageQuotes', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'VENTAS'] },
      { id: 'pur_approve', label: 'Aprobar, rechazar o editar OC', detail: 'Autoriza compras y cotizaciones en revisión.', configurableAction: 'canApprovePurchases', customFlag: 'canApprovePurchases', builtInRoles: ['GERENCIA'] },
      { id: 'pur_pay', label: 'Registrar pagos y reintegros en OC', detail: 'Habilitado para Gerencia, Administración y Compras.', customFlag: 'canPayInvoices', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'COMPRAS'] },
      { id: 'pur_delete', label: 'Eliminar órdenes de compra', detail: 'Gerencia elimina cualquier estado; Admin solo pendientes.', customFlag: 'canApprovePurchases', builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
      { id: 'pur_market', label: 'Gestionar conexiones Kálpe Market B2B', detail: 'Envío y seguimiento a proveedores.', strictRoles: ['GERENCIA', 'ADMINISTRACION', 'COMPRAS'], builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'COMPRAS'] },
    ],
  },
  {
    code: 'FINANCE',
    label: 'Finanzas, CxP y Contabilidad',
    department: 'Compras y Finanzas',
    operations: [
      { id: 'fin_view', label: 'Consultar facturas, balances y vencimientos', detail: 'Cuentas por Pagar y Cobrar.', builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
      { id: 'fin_pay', label: 'Pagar facturas CxP y retenciones', detail: 'Registra abonos y comprobantes en Tesorería.', configurableAction: 'canPayInvoices', customFlag: 'canPayInvoices', builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
      { id: 'fin_accounting', label: 'Registrar asientos contables', detail: 'Libro diario y movimientos financieros.', builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
      { id: 'fin_client_inv', label: 'Emitir facturación a clientes', detail: 'Facturas de venta y cobros.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'VENTAS'] },
      { id: 'fin_assets', label: 'Gestionar activos fijos y vehículos', detail: 'Control patrimonial.', builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
      { id: 'fin_delete', label: 'Eliminar facturas o asientos contables', detail: 'Exclusivo de Gerencia y Administración.', strictRoles: ['GERENCIA', 'ADMINISTRACION'], builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
      { id: 'fin_credit', label: 'Anular bloqueo de crédito de clientes', detail: 'Sobrescribe límite crediticio.', strictRoles: ['GERENCIA', 'ADMINISTRACION'], builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
    ],
  },
  {
    code: 'INVENTORY',
    label: 'Inventario y Kardex',
    department: 'Almacén y Logística',
    operations: [
      { id: 'inv_view', label: 'Consultar existencias y Kardex', detail: 'Consulta en tiempo real de stock por SKU.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'COMPRAS', 'PRODUCCION', 'CALIDAD'] },
      { id: 'inv_receive', label: 'Recibir mercancía de OC al Kardex', detail: 'Ingresa compras aprobadas y actualiza costo promedio.', configurableAction: 'canReceivePurchases', customFlag: 'canReceivePurchases', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN'] },
      { id: 'inv_adjust', label: 'Registrar ajustes de inventario', detail: 'Entradas/salidas positivas o negativas.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'PRODUCCION', 'CALIDAD'] },
    ],
  },
  {
    code: 'WAREHOUSES_BATCHES',
    label: 'Almacenes, UOM y Lotes FEFO',
    department: 'Almacén y Logística',
    operations: [
      { id: 'wh_manage', label: 'Gestionar almacenes, lotes FEFO y UOM', detail: 'Control de vencimientos y ubicaciones.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'COMPRAS', 'PRODUCCION', 'CALIDAD'] },
      { id: 'wh_transfer', label: 'Registrar traslados entre almacenes', detail: 'Movimientos internos trazables.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'PRODUCCION'] },
    ],
  },
  {
    code: 'NOTES',
    label: 'Notas de Entrega y Retorno',
    department: 'Almacén y Logística',
    operations: [
      { id: 'note_emit', label: 'Emitir notas de entrega y retorno', detail: 'Despacho a sedes clientes y devoluciones.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'OPERACIONES', 'TRANSPORTE'] },
      { id: 'note_void', label: 'Anular notas y revertir Kardex', detail: 'Revierte el stock descontado.', configurableAction: 'canVoidNotes', customFlag: 'canVoidNotes', builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
      { id: 'note_delete', label: 'Eliminar notas definitivamente', detail: 'Exclusivo de Gerencia o Propietario.', customFlag: 'canVoidNotes', strictRoles: ['GERENCIA'], builtInRoles: ['GERENCIA'] },
    ],
  },
  {
    code: 'NOTE_EDITOR',
    label: 'Centro de Notas y PDFs',
    department: 'Almacén y Logística',
    operations: [
      { id: 'pdf_generate', label: 'Generar e imprimir PDFs oficiales', detail: 'Notas, OCs y cronogramas.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'ALMACEN', 'MANTENIMIENTO', 'VENTAS'] },
      { id: 'pdf_templates', label: 'Editar plantillas maestras', detail: 'Encabezados, pies y textos legales.', builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
    ],
  },
  {
    code: 'EPP',
    label: 'Control EPP y Uniformes',
    department: 'Almacén y Logística',
    operations: [
      { id: 'epp_deliver', label: 'Registrar dotaciones EPP y uniformes', detail: 'Entregas por trabajador y tallas.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'OPERACIONES', 'RRHH'] },
    ],
  },
  {
    code: 'CATALOGS',
    label: 'Catálogos y Estructuras',
    department: 'General',
    operations: [
      { id: 'cat_view', label: 'Consultar productos, proveedores y clientes', detail: 'Lectura del directorio maestro.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'ALMACEN', 'VENTAS', 'PRODUCCION', 'CALIDAD'] },
      { id: 'cat_edit', label: 'Editar catálogos, precios y activos', detail: 'Crea y actualiza SKUs, precios y sedes.', configurableAction: 'canManageCatalogs', customFlag: 'canManageCatalogs', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'ALMACEN', 'PRODUCCION'] },
      { id: 'cat_delete', label: 'Eliminar productos, proveedores o clientes', detail: 'Exclusivo de Gerencia y Administración.', strictRoles: ['GERENCIA', 'ADMINISTRACION'], builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
    ],
  },
  {
    code: 'MACHINERY',
    label: 'Maquinarias y Cronograma',
    department: 'Operaciones y Flota',
    operations: [
      { id: 'maq_view', label: 'Consultar flota y cronograma técnico', detail: 'Ubicación y estado de maquinarias.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'MANTENIMIENTO', 'OPERACIONES', 'PRODUCCION'] },
      { id: 'maq_manage', label: 'Gestionar mantenimiento, traslados y técnicos', detail: 'Programa servicios y retiros.', configurableAction: 'canManageMaintenance', customFlag: 'canManageMaintenance', builtInRoles: ['GERENCIA', 'MANTENIMIENTO'] },
      { id: 'maq_delete', label: 'Eliminar maquinarias o técnicos', detail: 'Gerencia, Administración y Mantenimiento.', strictRoles: ['GERENCIA', 'ADMINISTRACION', 'MANTENIMIENTO'], builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'MANTENIMIENTO'] },
    ],
  },
  {
    code: 'TRANSPORT',
    label: 'Transporte y Choferes',
    department: 'Operaciones y Flota',
    operations: [
      { id: 'tr_trips', label: 'Gestionar rutas, viajes y entregas en mapa', detail: 'Seguimiento GPS de salidas y llegadas.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'COMPRAS', 'ALMACEN', 'OPERACIONES', 'TRANSPORTE'] },
      { id: 'tr_vehicles', label: 'Administrar vehículos y flota', detail: 'Registro de unidades de transporte.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'OPERACIONES', 'TRANSPORTE'] },
      { id: 'tr_delete', label: 'Eliminar viajes registrados', detail: 'Depuración autorizada.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'OPERACIONES', 'TRANSPORTE'] },
    ],
  },
  {
    code: 'OPERATIONS',
    label: 'Operaciones y Líderes',
    department: 'Operaciones y Flota',
    operations: [
      { id: 'ops_reports', label: 'Registrar reportes, asistencia e incidencias', detail: 'Control operativo diario.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'OPERACIONES', 'MANTENIMIENTO', 'RRHH'] },
      { id: 'ops_edit', label: 'Editar o eliminar registros operativos', detail: 'Supervisión y corrección.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'OPERACIONES'] },
      { id: 'ops_leaders', label: 'Asignar líderes de proyecto en sedes', detail: 'Responsables por cliente.', strictRoles: ['GERENCIA', 'ADMINISTRACION'], builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
    ],
  },
  {
    code: 'HR_PAYROLL',
    label: 'Nómina y Selección',
    department: 'Talento Humano',
    operations: [
      { id: 'hr_payroll', label: 'Gestionar nómina y expedientes', detail: 'Cálculos y datos de trabajadores.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'RRHH'] },
      { id: 'hr_ssl', label: 'Gestionar seguridad laboral SSL / LOPCYMAT', detail: 'Inspecciones y prevención.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'RRHH', 'OPERACIONES'] },
      { id: 'hr_candidates', label: 'Gestionar reclutamiento y candidatos', detail: 'Selección e ingreso de personal.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'RRHH'] },
      { id: 'hr_delete', label: 'Eliminar trabajadores del sistema', detail: 'Exclusivo de Gerencia y Administración.', strictRoles: ['GERENCIA', 'ADMINISTRACION'], builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
    ],
  },
  {
    code: 'RECEPTION',
    label: 'Recepción y Vigilancia',
    department: 'Seguridad y Control',
    operations: [
      { id: 'rec_log', label: 'Registrar visitantes, encomiendas y acceso', detail: 'Bitácora de portería.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'OPERACIONES', 'RRHH', 'TRANSPORTE'] },
      { id: 'rec_delete', label: 'Eliminar registros de recepción', detail: 'Depuración autorizada.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'OPERACIONES', 'RRHH'] },
    ],
  },
  {
    code: 'SALES',
    label: 'Ventas y Licitaciones',
    department: 'Comercial',
    operations: [
      { id: 'sal_manage', label: 'Gestionar ventas, embudo y licitaciones', detail: 'Propuestas y cotizaciones a clientes.', configurableAction: 'canManageSales', customFlag: 'canManageSales', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'VENTAS'] },
      { id: 'sal_rfq', label: 'Solicitar cotizaciones internas a Compras', detail: 'Requerimientos para licitaciones.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'VENTAS', 'COMPRAS'] },
    ],
  },
  {
    code: 'GROUP_LOANS',
    label: 'Préstamos y Grupo',
    department: 'Grupo Empresarial',
    operations: [
      { id: 'gl_loans', label: 'Gestionar préstamos de personal y grupo', detail: 'Movimientos entre empresas.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'OPERACIONES', 'RRHH', 'TRANSPORTE'] },
      { id: 'gl_delete', label: 'Eliminar préstamos o traspasos de grupo', detail: 'Depuración autorizada.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'RRHH'] },
    ],
  },
  {
    code: 'MANUFACTURING',
    label: 'Manufactura BOM y Calidad QA',
    department: 'Planta y Calidad',
    operations: [
      { id: 'mfg_bom', label: 'Gestionar fórmulas BOM y órdenes de producción', detail: 'Consumo FEFO y control de mermas.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'PRODUCCION', 'CALIDAD'] },
      { id: 'mfg_qa', label: 'Inspeccionar lotes, liberación/cuarentena QA y COA', detail: 'Aseguramiento de calidad.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'CALIDAD'] },
    ],
  },
  {
    code: 'DISTRIBUTION_DSD',
    label: 'Distribución, Preventa y DSD',
    department: 'Comercial y Flota',
    operations: [
      { id: 'dsd_routes', label: 'Gestionar preventa, despachos y liquidación DSD', detail: 'Rutas de distribución.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'VENTAS', 'TRANSPORTE'] },
    ],
  },
  {
    code: 'RETURNABLES_ASSETS',
    label: 'Envases Retornables y Comodatos',
    department: 'Comercial y Flota',
    operations: [
      { id: 'ret_assets', label: 'Registrar envases retornables y comodatos', detail: 'Saldos, préstamos y retornos.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'ALMACEN', 'MANTENIMIENTO', 'VENTAS', 'TRANSPORTE'] },
    ],
  },
  {
    code: 'POS_HORECA',
    label: 'POS Mostrador HoReCa',
    department: 'Comercial y Punto de Venta',
    operations: [
      { id: 'pos_cash', label: 'Apertura y Cierre Z de caja bimoneda', detail: 'Cobro en mostrador USD/Bs.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'CAJERO'] },
      { id: 'pos_tables', label: 'Toma de pedidos en mesa y comandas KDS', detail: 'Atención sin acceso financiero.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'VENTAS', 'CAJERO', 'MESERO'] },
      { id: 'pos_stock', label: 'Descuento automático de stock por venta POS', detail: 'Salida automática de inventario.', builtInRoles: ['GERENCIA', 'ADMINISTRACION', 'CAJERO'] },
    ],
  },
  {
    code: 'TEAM_AUDIT',
    label: 'Equipo, Roles y Auditoría',
    department: 'Seguridad',
    operations: [
      { id: 'aud_view', label: 'Consultar registro de auditoría', detail: 'Trazabilidad por usuario.', builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
      { id: 'aud_restore', label: 'Restaurar respaldos eliminados', detail: 'Recuperación desde snapshots.', builtInRoles: ['GERENCIA', 'ADMINISTRACION'] },
      { id: 'aud_team', label: 'Gestionar equipo, invitaciones, roles y claves', detail: 'Exclusivo de Propietario y Gerencia.', strictRoles: ['GERENCIA'], builtInRoles: ['GERENCIA'] },
    ],
  },
];

export const TOTAL_OPERATIONS_COUNT = MODULE_PERMISSION_CATALOG.reduce((sum, g) => sum + g.operations.length, 0);

export function isOperationGrantedForRole(
  op: ModuleOperationSpec,
  roleCode: ErpRole,
  moduleEnabled: boolean,
  customDef?: CustomRoleDefinition | null
): boolean {
  const code = (roleCode || '').trim().toUpperCase();
  if (op.alwaysGranted || code === 'GERENCIA') return true;
  if (op.strictRoles) return op.strictRoles.includes(code);
  if (!moduleEnabled) return false;
  if (customDef) {
    if (op.customFlag) return Boolean(customDef[op.customFlag]);
    return true;
  }
  return op.builtInRoles.includes(code);
}
