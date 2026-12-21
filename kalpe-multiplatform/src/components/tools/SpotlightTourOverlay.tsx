import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  Award,
  BookOpen,
  CheckCircle2,
  Compass,
  Flag,
  HelpCircle,
  Lightbulb,
  Monitor,
  Play,
  RotateCcw,
  Search,
  Sparkles,
  Target,
  X,
} from 'lucide-react';
import type { ErpModuleId, ErpRole } from '../../lib/types';

export interface TourStep {
  areaBadge: string;
  title: string;
  whatItIsFor: string;
  targetKey: string;
  fallbackTargetKeys?: string[];
  placementHint: string;
  actionHint: string;
}

export interface TourMission {
  title: string;
  goal: string;
  actionLabel: string;
  targetKey: string;
}

export interface ModuleTourGuide {
  id: ErpModuleId | 'auth' | 'hub';
  moduleTitle: string;
  purposeSummary: string;
  steps: TourStep[];
  mission: TourMission;
  estimatedMinutes: number;
}

const AUTH_GUIDE: ModuleTourGuide = {
  id: 'auth',
  moduleTitle: 'Acceso Seguro Kalpe ERP',
  purposeSummary: 'Inicia sesión con tu cuenta Google y sincroniza tu mismo proyecto Android en PC, Mac e iOS.',
  estimatedMinutes: 1,
  steps: [
    {
      areaBadge: 'Acceso • Cuenta Corporativa',
      title: 'Inicia sesión con Google en un toque',
      whatItIsFor: 'Usa exactamente la misma cuenta de Google de tu celular Android para ver tus empresas, inventario y permisos al instante.',
      targetKey: 'auth_google_button',
      placementHint: 'Mira el botón principal de acceso',
      actionHint: 'Al entrar irás directo al Hub de Proyectos o a tu Portal de Proveedor.',
    },
    {
      areaBadge: 'Ecosistema • 4 Plataformas',
      title: 'Android, Windows, macOS e iOS en tiempo real',
      whatItIsFor: 'Todo lo que hagas en Windows o Mac aparece al segundo en la APK Android y viceversa, con aislamiento estricto por empresa.',
      targetKey: 'auth_capabilities_grid',
      placementHint: 'Mira las tarjetas informativas',
      actionHint: 'En iPhone/iPad puedes instalar Kalpe desde Safari → Agregar a pantalla de inicio.',
    },
    {
      areaBadge: 'Privacidad • Cifrado Firebase',
      title: 'Consejo rápido e instalación',
      whatItIsFor: 'Tus datos viajan cifrados bajo reglas de seguridad por usuario, rol y empresa.',
      targetKey: 'auth_security_footer',
      placementHint: 'Mira el bloque de consejo inferior',
      actionHint: 'Pulsa Continuar con Google cuando estés listo.',
    },
  ],
  mission: {
    title: 'Misión: Inicia sesión con Google',
    goal: 'Pulsa "Probar aquí" y presiona Continuar con Google para abrir tu Hub de Proyectos.',
    actionLabel: 'Probar ahora',
    targetKey: 'auth_google_button',
  },
};

const HUB_GUIDE: ModuleTourGuide = {
  id: 'hub',
  moduleTitle: 'Hub de Proyectos y Proveedores',
  purposeSummary: 'Crea un espacio corporativo, únete con código/QR, explora datos de ejemplo o abre tu Portal de Proveedor gratuito.',
  estimatedMinutes: 2,
  steps: [
    {
      areaBadge: 'Portal B2B • Gratuito',
      title: 'Vende en Kálpe Market sin crear un ERP',
      whatItIsFor: 'Desde esta tarjeta puedes crear gratis tu Perfil de Proveedor B2B, publicar catálogos, responder licitaciones RFQ y gestionar pedidos.',
      targetKey: 'selector_vendor_portal_card',
      placementHint: 'Mira la tarjeta de Kálpe Market — Proveedores',
      actionHint: 'Funciona de forma independiente o vinculado a tu espacio corporativo.',
    },
    {
      areaBadge: 'Creación • Nuevo Espacio',
      title: 'Crea tu organización corporativa',
      whatItIsFor: 'Define el nombre de tu grupo, la empresa inicial, su RIF y tasa BCV. Quedarás automáticamente como Gerencia General.',
      targetKey: 'selector_create_project_btn',
      placementHint: 'Mira el botón Nuevo Espacio',
      actionHint: 'Luego podrás añadir más empresas hermanas en Catálogos.',
    },
    {
      areaBadge: 'Colaboradores • Código y QR',
      title: 'Únete a una empresa existente',
      whatItIsFor: 'Ingresa el código exclusivo generado por Gerencia o escanea el QR de la empresa para solicitar acceso.',
      targetKey: 'selector_join_code_btn',
      fallbackTargetKeys: ['selector_join_qr_btn'],
      placementHint: 'Mira los botones Código y Escanear QR',
      actionHint: 'Gerencia aprobará tu ingreso desde Equipo, Roles y Auditoría.',
    },
    {
      areaBadge: 'Práctica • Sandbox Seguro',
      title: 'Explora con datos de ejemplo o administra PIN',
      whatItIsFor: 'Puedes crear un proyecto de demostración precargado o proteger cada espacio con PIN de administrador.',
      targetKey: 'selector_demo_btn',
      fallbackTargetKeys: ['selector_projects_header'],
      placementHint: 'Mira el botón Explorar con Datos de Ejemplo',
      actionHint: 'En cada tarjeta de proyecto tienes el botón Administrar (PIN, renombrar o eliminar).',
    },
  ],
  mission: {
    title: 'Misión: Conoce tu punto de partida',
    goal: 'Pulsa "Probar aquí" para abrir tu Portal de Proveedores, unirte con código o entrar a tu proyecto.',
    actionLabel: 'Probar ahora',
    targetKey: 'selector_vendor_portal_card',
  },
};

export const ERP_TOUR_GUIDES: ModuleTourGuide[] = [
  {
    id: 'dashboard',
    moduleTitle: 'Panel Gerencial',
    purposeSummary: 'Tu centro de mando: empresas, alertas, QR, tasa BCV, exportación Excel, Asesor IA 3-en-1 y navegación.',
    estimatedMinutes: 2,
    steps: [
      {
        areaBadge: 'Barra Superior • Empresa y Proyecto',
        title: 'Cambia de empresa o proyecto aquí',
        whatItIsFor: 'Toca esta insignia para alternar entre empresas del grupo con confirmación estricta de aislamiento.',
        targetKey: 'company_selector_chip',
        placementHint: 'Mira en la barra superior izquierda',
        actionHint: 'Verás el logo de la empresa activa y tu rol asignado.',
      },
      {
        areaBadge: 'Barra Superior • Alertas en Vivo',
        title: 'Revisa tus pendientes del día',
        whatItIsFor: 'La campana agrupa alertas reales: stock mínimo, compras por aprobar, facturas CxP, maquinaria por reparar y garita.',
        targetKey: 'topbar_alerts_button',
        placementHint: 'Mira en la barra superior derecha',
        actionHint: 'Cada alerta te lleva directo al módulo donde se resuelve.',
      },
      {
        areaBadge: 'Barra Superior • Escáner QR y BCV',
        title: 'Escáner QR Global y Tasa BCV oficial',
        whatItIsFor: 'Escanea etiquetas de inventario, maquinaria o notas al instante y mantén la tasa BCV siempre actualizada.',
        targetKey: 'topbar_qr_scanner_button',
        fallbackTargetKeys: ['bcv_rate_button', 'quick_import_file_button'],
        placementHint: 'Mira en la barra superior',
        actionHint: 'Al lado tienes el Importador Excel/CSV y el chip BCV.',
      },
      {
        areaBadge: 'Panel • Accesos, Excel y Asesor IA',
        title: 'Exporta Excel multi-hoja y consulta al Asesor IA',
        whatItIsFor: 'Exporta inventarios segmentados por categorías en Excel (.xlsx), consulta al Asesor Gerencial IA 3-en-1 o salta directo a MRP y Entregas.',
        targetKey: 'dashboard_quick_actions',
        fallbackTargetKeys: ['dashboard_ai_advisor_btn', 'dashboard_export_xlsx_btn'],
        placementHint: 'Mira en las acciones del Panel Ejecutivo',
        actionHint: 'El Asesor IA lee tus métricas reales y acepta adjuntos PDF/Excel/Imagen.',
      },
      {
        areaBadge: 'Navegación • 18 Módulos en 5 Departamentos',
        title: 'Recorre los 5 departamentos corporativos',
        whatItIsFor: 'Usa el menú lateral izquierdo para navegar exactamente por los mismos 18 módulos y 5 departamentos de la APK Android.',
        targetKey: 'nav_departments_hub',
        placementHint: 'Mira el menú lateral izquierdo',
        actionHint: 'Pulsa Siguiente Módulo para recorrer cada área paso a paso.',
      },
    ],
    mission: {
      title: 'Misión: Abre el Asesor Gerencial IA o Alertas',
      goal: 'Pulsa "Probar aquí" y toca la campana superior o el botón de Asesor IA para ver diagnósticos reales.',
      actionLabel: 'Probar ahora',
      targetKey: 'topbar_alerts_button',
    },
  },
  {
    id: 'catalogs',
    moduleTitle: 'Catálogos, Proveedores y Clientes',
    purposeSummary: 'Inventario por rubro, lista de precios junto a proveedores, clientes con productos desplegables y logos.',
    estimatedMinutes: 2,
    steps: [
      {
        areaBadge: 'Pestañas • Inventario, Proveedores+Precios, Clientes y Empresas',
        title: 'Alterna entre Inventario, Proveedores y Clientes',
        whatItIsFor: 'La lista de precios de proveedores vive integrada dentro de Proveedores; en Clientes asignas dotaciones desde desplegables y en Empresas subes logos.',
        targetKey: 'catalog_tabs_bar',
        placementHint: 'Mira en las pestañas de Catálogos',
        actionHint: 'En Empresas puedes subir o cambiar el logo directamente desde cada tarjeta.',
      },
      {
        areaBadge: 'Barra • Búsqueda, Exportación Excel e Importador',
        title: 'Busca, exporta multi-hoja o importa Excel',
        whatItIsFor: 'Filtra al instante por SKU, nombre o RIF, o exporta tus hojas Excel de Inventario y Cartera igual que en la APK.',
        targetKey: 'catalog_search_input',
        fallbackTargetKeys: ['catalog_export_xlsx_btn'],
        placementHint: 'Mira en el buscador y botones de exportación',
        actionHint: 'Incluye separación de Uniformes Nuevos (UN24) y Usados (UM24).',
      },
      {
        areaBadge: 'Botón + • Crear Registro',
        title: 'Agrega productos, precios, clientes o empresas',
        whatItIsFor: 'Crea nuevos registros con múltiples contactos, correos, líderes de operación y dotaciones seleccionables.',
        targetKey: 'catalog_add_fab',
        placementHint: 'Mira el botón superior derecho + Nuevo',
        actionHint: 'Lo que registres aquí alimenta Compras, MRP, Ventas, Nómina y Rutas.',
      },
    ],
    mission: {
      title: 'Misión: Explora Proveedores y Precios o sube un Logo',
      goal: 'Pulsa "Probar aquí" y revisa la pestaña Proveedores (con sus precios integrados) o Empresas.',
      actionLabel: 'Ir a explorar',
      targetKey: 'catalog_tabs_bar',
    },
  },
  {
    id: 'deliveries',
    moduleTitle: 'Notas de Entrega y Retorno',
    purposeSummary: 'Despachos oficiales que descuentan Kardex, retornos vinculados y servicios especiales.',
    estimatedMinutes: 1,
    steps: [
      {
        areaBadge: 'Pestañas • Entregas y Servicios Especiales',
        title: 'Separa Despachos y Servicios Especiales',
        whatItIsFor: 'Consulta Notas de Entrega/Retorno con vista previa PDF oficial o administra los Servicios Especiales y su inventario.',
        targetKey: 'deliveries_tabs_bar',
        placementHint: 'Mira las pestañas superiores',
        actionHint: 'Cada despacho descuenta Kardex y notifica a Transporte y Recepción.',
      },
      {
        areaBadge: 'Acción • Emitir Nota',
        title: 'Emite entregas o devoluciones vinculadas',
        whatItIsFor: 'Registra entregas por rubro o retorna artículos desde una Nota previa con PDF listo para imprimir.',
        targetKey: 'emit_delivery_note_fab',
        placementHint: 'Mira el botón principal superior',
        actionHint: 'Soporta impresión corporativa con el logo y plantillas de la empresa.',
      },
    ],
    mission: {
      title: 'Misión: Abre el emisor de Notas de Entrega',
      goal: 'Pulsa "Probar aquí" y explora la emisión de Notas de Entrega o Retorno.',
      actionLabel: 'Probar ahora',
      targetKey: 'emit_delivery_note_fab',
    },
  },
  {
    id: 'transport',
    moduleTitle: 'Transporte y Google Maps',
    purposeSummary: 'Ubicación GPS real del dispositivo, múltiples paradas (Cliente/Proveedor/Manual) y rutas Google Maps.',
    estimatedMinutes: 2,
    steps: [
      {
        areaBadge: 'GPS Real • Sin Coordenadas Falsas',
        title: 'Tu ubicación actual como punto de salida',
        whatItIsFor: 'Kalpe toma automáticamente tu GPS real al crear rutas y permite añadir múltiples paradas con direcciones reales en Google Maps.',
        targetKey: 'transport_add_trip_fab',
        placementHint: 'Mira el botón Nuevo Viaje',
        actionHint: 'Puedes elegir Cliente, Proveedor, Servicio Especial o punto manual.',
      },
      {
        areaBadge: 'Filtros • Seguimiento en Ruta',
        title: 'Filtra viajes y abre navegación GPS',
        whatItIsFor: 'Controla estados Salida → En Ruta → Llegada → Retorno y abre la ruta completa en Google Maps.',
        targetKey: 'transport_search_input',
        placementHint: 'Mira la barra de búsqueda y estados',
        actionHint: 'Al iniciar viaje notifica automáticamente a Recepción.',
      },
    ],
    mission: {
      title: 'Misión: Programa un viaje desde tu GPS actual',
      goal: 'Pulsa "Probar aquí" y abre Nuevo Viaje para capturar tu ubicación GPS real y agregar paradas.',
      actionLabel: 'Probar ahora',
      targetKey: 'transport_add_trip_fab',
    },
  },
  {
    id: 'group_loans',
    moduleTitle: 'Préstamos del Grupo',
    purposeSummary: 'Comparte personal entre empresas del grupo sin duplicar nómina y traslada insumos entre almacenes.',
    estimatedMinutes: 1,
    steps: [
      {
        areaBadge: 'Pestañas • Personal y Stock Grupo',
        title: 'Presta talento o traslada insumos entre empresas',
        whatItIsFor: 'Comparte choferes, técnicos o líderes temporalmente y solicita stock a una empresa hermana del grupo.',
        targetKey: 'grouploans_tabs_bar',
        placementHint: 'Mira las pestañas de Préstamos',
        actionHint: 'Al aprobar un pedido de stock se actualiza automáticamente el Kardex.',
      },
    ],
    mission: {
      title: 'Misión: Revisa préstamos de personal e insumos',
      goal: 'Alterna entre Personal Prestado y Pedidos Inter-Empresa.',
      actionLabel: 'Ver Préstamos',
      targetKey: 'grouploans_tabs_bar',
    },
  },
  {
    id: 'mrp',
    moduleTitle: 'Proyección MRP',
    purposeSummary: 'Calcula demanda mensual/multimes por dotaciones, compara empresa vs grupo y envía faltantes a Compras.',
    estimatedMinutes: 1,
    steps: [
      {
        areaBadge: 'Pestañas • Proyección y Dotaciones',
        title: 'Proyecta demanda por mes, horizonte y alcance',
        whatItIsFor: 'Elige el mes objetivo, horizonte de 1 a 6 meses y compara stock en empresa activa o grupo completo, con precios sugeridos por proveedor.',
        targetKey: 'mrp_tabs_bar',
        placementHint: 'Mira en las pestañas y controles MRP',
        actionHint: 'Marca ítems con déficit, edita cantidades y envíalos en 1 clic a Compras.',
      },
      {
        areaBadge: 'Acción • Nueva Dotación',
        title: 'Configura frecuencias y fechas de entrega',
        whatItIsFor: 'Define frecuencia (Mensual, Quincenal, Trimestral) y próxima fecha de entrega por cliente.',
        targetKey: 'add_dotation_fab',
        placementHint: 'Mira el botón superior derecho',
        actionHint: 'También puedes importar matrices de dotación desde Excel.',
      },
    ],
    mission: {
      title: 'Misión: Simula la proyección de compra',
      goal: 'Cambia el horizonte de meses o activa "Solo déficit" para calcular qué comprar.',
      actionLabel: 'Ver Proyección',
      targetKey: 'mrp_tabs_bar',
    },
  },
  {
    id: 'kardex',
    moduleTitle: 'Kardex de Almacén',
    purposeSummary: 'Bitácora inmutable de entradas, salidas, retornos, ajustes y traslados interempresa.',
    estimatedMinutes: 1,
    steps: [
      {
        areaBadge: 'Bitácora • Trazabilidad Total',
        title: 'Audita cada entrada y salida por SKU',
        whatItIsFor: 'Revisa movimientos automáticos de compras, notas de entrega y ajustes manuales con saldo resultante y responsable.',
        targetKey: 'kardex_filters_bar',
        placementHint: 'Mira en el buscador y filtros',
        actionHint: 'Usa Ajustes para conteos físicos o carga inicial.',
      },
    ],
    mission: {
      title: 'Misión: Filtra un movimiento en Kardex',
      goal: 'Busca un SKU o filtra por tipo de movimiento.',
      actionLabel: 'Explorar Kardex',
      targetKey: 'kardex_filters_bar',
    },
  },
  {
    id: 'purchases',
    moduleTitle: 'Compras y Cotizador',
    purposeSummary: 'Órdenes aprobadas con análisis IA Gerencial, Cotizador multi-SKU, Cuadro Comparativo y Optimizador IA.',
    estimatedMinutes: 2,
    steps: [
      {
        areaBadge: 'Pestañas • Órdenes y Cotizador Multi-SKU',
        title: 'Alterna entre Solicitudes, Cotizador y Comparativo',
        whatItIsFor: 'Aquí recibes solicitudes, comparas TODOS los ítems del inventario contra proveedores, optimizas con IA o envías a Ventas/Market.',
        targetKey: 'purchases_tabs_bar',
        placementHint: 'Mira en las pestañas de Compras',
        actionHint: 'La lista de precios de proveedores ahora vive ordenada junto a Proveedores en Catálogos.',
      },
      {
        areaBadge: 'Acción • Nueva Orden y Análisis IA',
        title: 'Genera órdenes o pide Análisis IA Gerencial',
        whatItIsFor: 'Crea solicitudes, ejecuta recomendaciones de IA antes de aprobar y exporta Órdenes o Cuadros Comparativos en PDF.',
        targetKey: 'purchases_add_fab',
        placementHint: 'Mira el botón + Nueva Orden',
        actionHint: 'Solo Gerencia General aprueba o rechaza órdenes críticas.',
      },
    ],
    mission: {
      title: 'Misión: Abre el Cotizador Multi-Proveedor',
      goal: 'Cambia a la pestaña Cotizador y prueba "Stock Bajo Real" o "Optimizar con IA".',
      actionLabel: 'Ir al Cotizador',
      targetKey: 'purchases_tabs_bar',
    },
  },
  {
    id: 'market',
    moduleTitle: 'Kálpe Market B2B',
    purposeSummary: 'Directorio de proveedores B2B, licitaciones RFQ, órdenes directas y conexiones VIP.',
    estimatedMinutes: 1,
    steps: [
      {
        areaBadge: 'Pestañas • Vitrina, Proveedores, RFQ y Órdenes',
        title: 'Explora proveedores verificados y solicita VIP',
        whatItIsFor: 'Compara vitrinas B2B, publica licitaciones RFQ abiertas y haz seguimiento de tus órdenes corporativas.',
        targetKey: 'market_tabs_bar',
        placementHint: 'Mira en las pestañas de Kálpe Market',
        actionHint: 'Los proveedores externos también pueden entrar gratis desde el Hub.',
      },
    ],
    mission: {
      title: 'Misión: Explora la Vitrina B2B',
      goal: 'Filtra productos o proveedores verificados en Kálpe Market.',
      actionLabel: 'Explorar Market',
      targetKey: 'market_tabs_bar',
    },
  },
  {
    id: 'finance',
    moduleTitle: 'Administración y Contabilidad',
    purposeSummary: 'CxP en 4 etapas, Retenciones SENIAT TXT/PDF, Facturación Clientes desde Ventas Ganadas, Libro Diario y Activos.',
    estimatedMinutes: 2,
    steps: [
      {
        areaBadge: 'Pestañas • 5 Áreas Financieras Completas',
        title: 'Controla CxP, SENIAT, Facturación Clientes y Libro',
        whatItIsFor: 'Emite facturas a clientes directamente desde Ventas Ganadas, registra cobros, gestiona CxP y genera libros e IVA SENIAT.',
        targetKey: 'finance_tabs_bar',
        placementHint: 'Mira las pestañas de Finanzas',
        actionHint: 'Cada factura de cliente calcula IVA 16%, saldo pendiente en Bs/USD y genera PDF.',
      },
      {
        areaBadge: 'Acción • Cargar Factura o Movimiento',
        title: 'Registra facturas, cobros o asientos diarios',
        whatItIsFor: 'El botón superior crea registros según la pestaña activa.',
        targetKey: 'finance_add_fab',
        placementHint: 'Mira el botón de nuevo registro',
        actionHint: 'Todas las cifras muestran equivalente a tasa BCV del día.',
      },
    ],
    mission: {
      title: 'Misión: Abre Facturación a Clientes',
      goal: 'Pulsa la pestaña Facturación Clientes para ver las Ventas Ganadas por facturar.',
      actionLabel: 'Ver Facturación',
      targetKey: 'finance_tabs_bar',
    },
  },
  {
    id: 'operations',
    moduleTitle: 'Operaciones y Limpieza',
    purposeSummary: 'Supervisión, asistencia diaria y Planificador Mensual con Calendario Visual, Generador por Líder y Choferes.',
    estimatedMinutes: 2,
    steps: [
      {
        areaBadge: 'Pestañas • Supervisión, Asistencia y Planificador',
        title: 'Alterna entre Supervisión, Asistencia y Cronograma',
        whatItIsFor: 'Planifica el mes completo en vista Calendario o Lista, genera visitas por líder con horarios reales, asigna choferes y abre rutas Maps.',
        targetKey: 'ops_tabs_bar',
        placementHint: 'Mira en las pestañas de Operaciones',
        actionHint: 'Incluye KPIs de Faltas/Vacantes y Fin de Semana/Feriados.',
      },
      {
        areaBadge: 'Acción • Nuevo Reporte o Lote Mensual',
        title: 'Genera el mes por líder o exporta PDF',
        whatItIsFor: 'Usa "Generar Mes (Líder)" en el cronograma para poblar automáticamente los días de supervisión y exporta el PDF mensual.',
        targetKey: 'ops_add_supervision_fab',
        placementHint: 'Mira los botones de acción superiores',
        actionHint: 'Cada visita programada permite abrir su ubicación directo en Google Maps.',
      },
    ],
    mission: {
      title: 'Misión: Abre el Planificador Calendario',
      goal: 'Cambia a la pestaña Cronograma de Limpieza para alternar entre Calendario y Lista.',
      actionLabel: 'Ver Planificador',
      targetKey: 'ops_tabs_bar',
    },
  },
  {
    id: 'epp',
    moduleTitle: 'EPP y Uniformes (LOPCYMAT)',
    purposeSummary: 'Expediente por trabajador con alertas de vigencia, Actas agrupadas por control, y stock Nuevo/Usado.',
    estimatedMinutes: 2,
    steps: [
      {
        areaBadge: 'Pestañas • Personal, Notas LOPCYMAT e Inventario',
        title: 'Expediente de vigencia, Actas agrupadas y Stock',
        whatItIsFor: 'Revisa vencimientos por trabajador (Vigente/Por Vencer/Vencido), filtra Actas por Año/Mes y controla uniformes Nuevos (UN24) vs Usados (UM24).',
        targetKey: 'epp_tabs_bar',
        placementHint: 'Mira en las pestañas de EPP',
        actionHint: 'Al emitir un acta multi-ítem genera un único PDF Art. 53/54 LOPCYMAT.',
      },
      {
        areaBadge: 'Acción • Entregar o Retornar EPP',
        title: 'Registra dotaciones o devoluciones',
        whatItIsFor: 'Emite entregas a trabajadores activos o prestados, o retorna uniformes al almacén usado.',
        targetKey: 'epp_actions_bar',
        placementHint: 'Mira la barra superior de acciones',
        actionHint: 'También puedes consultar el perfil completo tocando cualquier trabajador.',
      },
    ],
    mission: {
      title: 'Misión: Revisa el Kardex Entregado vs Retornado',
      goal: 'Alterna entre Notas LOPCYMAT e Inventario Nuevo/Usado con filtros de Año y Mes.',
      actionLabel: 'Explorar EPP',
      targetKey: 'epp_tabs_bar',
    },
  },
  {
    id: 'machinery',
    moduleTitle: 'Maquinarias y Cronograma',
    purposeSummary: 'Control por categoría, Calendario Visual interactivo, cumplimiento por técnico, Sedes V1/V2 y Notas TR/RT.',
    estimatedMinutes: 2,
    steps: [
      {
        areaBadge: 'Pestañas • Flota, Cronograma, Sedes y Notas TR/RT',
        title: 'Controla Flota, Calendario Visual y Sedes',
        whatItIsFor: 'Consulta el tablero Operativa/Reparar/Baja por categoría, genera el cronograma respetando días hábiles por técnico y configura visitas V1/V2 por sede.',
        targetKey: 'machinery_tabs_bar',
        placementHint: 'Mira las pestañas de Maquinarias',
        actionHint: 'Incluye PDF Informe Gerencial y PDF Cronograma de Calendario separados.',
      },
      {
        areaBadge: 'Acción • Equipos, Técnicos y Mantenimiento',
        title: 'Registra equipos, técnicos o resultados de visita',
        whatItIsFor: 'Reasigna técnicos en 1 clic y marca ejecuciones, reprogramaciones o fallas.',
        targetKey: 'machinery_primary_action_button',
        placementHint: 'Mira el botón de acción superior',
        actionHint: 'El calendario PDF asigna símbolos únicos para impresión B/N.',
      },
    ],
    mission: {
      title: 'Misión: Abre el Calendario Visual de Maquinaria',
      goal: 'Entra a la pestaña Cronograma para ver la matriz visual mensual y cumplimiento por técnico.',
      actionLabel: 'Ver Cronograma',
      targetKey: 'machinery_tabs_bar',
    },
  },
  {
    id: 'hr',
    moduleTitle: 'Nómina y Selección',
    purposeSummary: 'Cálculo venezolano completo (cestaticket, bonos, vacaciones, liquidación) y reclutamiento con tallas reales.',
    estimatedMinutes: 1,
    steps: [
      {
        areaBadge: 'Pestañas • Nómina, Personal y Selección',
        title: 'Gestiona plantilla, nómina y aspirantes',
        whatItIsFor: 'Emite recibos de nómina PDF con fórmulas venezolanas, evalúa candidatos con exámenes médicos/tallas y contrátalos en 1 clic.',
        targetKey: 'hr_tabs_bar',
        placementHint: 'Mira en las pestañas de Nómina y Selección',
        actionHint: 'Al contratar un candidato pasa directo al listado de Personal activo.',
      },
      {
        areaBadge: 'Acción • Nuevo Recibo o Candidato',
        title: 'Carga recibos o nuevos aspirantes',
        whatItIsFor: 'Usa el botón superior para registrar recibos, trabajadores o postulantes.',
        targetKey: 'hr_add_fab',
        placementHint: 'Mira los botones de creación superiores',
        actionHint: 'También puedes importar nómina o plantilla desde Excel.',
      },
    ],
    mission: {
      title: 'Misión: Revisa Selección y Solicitud de Uniformes',
      goal: 'Entra a la pestaña Selección para ver las etapas de reclutamiento y tallas.',
      actionLabel: 'Explorar RRHH',
      targetKey: 'hr_tabs_bar',
    },
  },
  {
    id: 'reception',
    moduleTitle: 'Recepción y Vigilancia',
    purposeSummary: 'Garita independiente: visitas, paquetes, llamadas y validación de salidas de almacén y transporte.',
    estimatedMinutes: 1,
    steps: [
      {
        areaBadge: 'Garita • Filtros y Exportación',
        title: 'Controla entradas, salidas y valida despachos',
        whatItIsFor: 'Filtra registros por flujo (Entrada/Salida/Sede), valida salidas provenientes de Notas o Transporte y exporta bitácoras CSV/Excel.',
        targetKey: 'reception_search_input',
        placementHint: 'Mira la barra de búsqueda y filtros',
        actionHint: 'Los registros en espera aparecen en la campana superior.',
      },
      {
        areaBadge: 'Acción • Nuevo Registro de Garita',
        title: 'Anota visitantes o encomiendas al instante',
        whatItIsFor: 'Registra hora de entrada, empresa, destinatario y marca salida o cierre cuando finalice.',
        targetKey: 'reception_add_fab',
        placementHint: 'Mira el botón + Nuevo Registro',
        actionHint: 'Mantiene trazabilidad completa por fecha y operador.',
      },
    ],
    mission: {
      title: 'Misión: Valida el movimiento de garita',
      goal: 'Pulsa "Probar aquí" y abre + Nuevo Registro o filtra por flujo.',
      actionLabel: 'Probar ahora',
      targetKey: 'reception_add_fab',
    },
  },
  {
    id: 'sales',
    moduleTitle: 'Ventas y Licitaciones',
    purposeSummary: 'Cotiza con todo el inventario, calcula margen, exporta propuestas PDF y dispara flujos automáticos al ganar.',
    estimatedMinutes: 2,
    steps: [
      {
        areaBadge: 'Embudo • Búsqueda y Exportación',
        title: 'Gestiona tu pipeline comercial completo',
        whatItIsFor: 'Filtra propuestas por etapa, exporta tu embudo comercial y marca oportunidades Ganadas para disparar Facturación, Compras y RRHH.',
        targetKey: 'sales_search_input',
        placementHint: 'Mira el buscador y filtros',
        actionHint: 'Los costos base jamás se muestran al cliente en la propuesta PDF.',
      },
      {
        areaBadge: 'Acción • Nueva Propuesta',
        title: 'Arma propuestas de Servicio o Licitación',
        whatItIsFor: 'Selecciona cliente, añade productos desplegables del inventario (incluso con stock 0 para cotizar compra) y define tu margen.',
        targetKey: 'sales_add_fab',
        placementHint: 'Mira el botón + Nueva Propuesta',
        actionHint: 'Genera el documento PDF corporativo en segundos.',
      },
    ],
    mission: {
      title: 'Misión: Abre el creador de propuestas comerciales',
      goal: 'Pulsa "Probar aquí" y toca + Nueva Propuesta para explorar el cotizador comercial.',
      actionLabel: 'Probar ahora',
      targetKey: 'sales_add_fab',
    },
  },
  {
    id: 'note_editor',
    moduleTitle: 'Centro de Notas y Plantillas PDF',
    purposeSummary: 'Personaliza encabezados, cláusulas legales, ubicación del logo y firmas para los 12 formatos PDF.',
    estimatedMinutes: 1,
    steps: [
      {
        areaBadge: 'Formatos • 12 Plantillas Corporativas',
        title: 'Edita y previsualiza todos los PDFs de Kalpe',
        whatItIsFor: 'Configura título, subtítulo, cláusula legal, firmas, escala de logo y colores por empresa para Notas, Órdenes, Actas, Nómina y Finanzas.',
        targetKey: 'note_template_studio_screen',
        placementHint: 'Mira las tarjetas de formatos',
        actionHint: 'Usa Vista Previa en cualquier formato para validar antes de imprimir.',
      },
    ],
    mission: {
      title: 'Misión: Previsualiza una plantilla PDF',
      goal: 'Abre o previsualiza cualquier formato para comprobar tu membrete y cláusulas.',
      actionLabel: 'Ver Plantillas',
      targetKey: 'note_template_studio_screen',
    },
  },
  {
    id: 'team',
    moduleTitle: 'Equipo, Roles y Auditoría',
    purposeSummary: 'Códigos QR por empresa, credenciales de acceso, roles personalizados y bitácora restaurable.',
    estimatedMinutes: 2,
    steps: [
      {
        areaBadge: 'Pestañas • Equipo, Roles y Auditoría',
        title: 'Administra códigos, permisos y respaldos',
        whatItIsFor: 'Genera códigos exclusivos de la empresa activa, crea roles con permisos granulares y restaura eliminaciones desde Auditoría.',
        targetKey: 'team_tabs_bar',
        placementHint: 'Mira en las pestañas de Equipo y Roles',
        actionHint: 'Solo Gerencia puede gestionar roles, bloqueos y restauraciones.',
      },
      {
        areaBadge: 'Seguridad • Códigos QR y Solicitudes',
        title: 'Invita colaboradores de forma aislada',
        whatItIsFor: 'Comparte el código QR de la empresa activa y aprueba solicitudes asignando usuario y rol.',
        targetKey: 'team_scan_qr_button',
        fallbackTargetKeys: ['audit_search_input'],
        placementHint: 'Mira las acciones de invitación y auditoría',
        actionHint: 'Cada acción queda firmada en la bitácora de auditoría.',
      },
    ],
    mission: {
      title: 'Misión: Revisa Roles y Bitácora de Auditoría',
      goal: 'Cambia entre pestañas para inspeccionar los roles permitidos y la bitácora restaurable.',
      actionLabel: 'Explorar Seguridad',
      targetKey: 'team_tabs_bar',
    },
  },
];

const LS_MODULES_KEY = 'kalpe_tour_completed_modules_v1';
const LS_MISSIONS_KEY = 'kalpe_tour_completed_missions_v1';

function readStoredList(key: string): string[] {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((x): x is string => typeof x === 'string') : [];
  } catch {
    return [];
  }
}

function computeMasteryRank(completedCount: number, totalCount: number, missionsCount: number) {
  const safeTotal = Math.max(1, totalCount);
  const score = Math.round(((completedCount + missionsCount * 0.5) / (safeTotal * 1.5)) * 100);
  const percent = Math.max(0, Math.min(100, score));
  if (percent >= 90) return { title: 'Maestro Kalpe', percent };
  if (percent >= 60) return { title: 'Especialista ERP', percent };
  if (percent >= 30) return { title: 'Operador Activo', percent };
  return { title: 'Explorador Inicial', percent };
}

interface SpotlightTourOverlayProps {
  open: boolean;
  onClose: () => void;
  context: 'auth' | 'hub' | 'erp';
  activeModule?: ErpModuleId;
  userRole?: ErpRole;
  allowedModules?: ErpModuleId[];
  onNavigateModule?: (mod: ErpModuleId) => void;
}

export const SpotlightTourOverlay: React.FC<SpotlightTourOverlayProps> = ({
  open,
  onClose,
  context,
  activeModule = 'dashboard',
  userRole = 'GERENCIA',
  allowedModules,
  onNavigateModule,
}) => {
  const orderedGuides = useMemo(() => {
    if (context === 'auth') return [AUTH_GUIDE];
    if (context === 'hub') return [HUB_GUIDE];
    if (!allowedModules || allowedModules.length === 0) return ERP_TOUR_GUIDES;
    const allowedSet = new Set(allowedModules);
    const filtered = ERP_TOUR_GUIDES.filter((g) => g.id !== 'auth' && g.id !== 'hub' && allowedSet.has(g.id));
    return filtered.length > 0 ? filtered : ERP_TOUR_GUIDES;
  }, [context, allowedModules]);

  const currentGuide = useMemo(() => {
    if (context === 'auth') return AUTH_GUIDE;
    if (context === 'hub') return HUB_GUIDE;
    return orderedGuides.find((g) => g.id === activeModule) || orderedGuides[0] || ERP_TOUR_GUIDES[0];
  }, [context, orderedGuides, activeModule]);

  const [stepIdx, setStepIdx] = useState(0);
  const [practicing, setPracticing] = useState(false);
  const [practicingMission, setPracticingMission] = useState(false);
  const [showDirectory, setShowDirectory] = useState(false);
  const [dirTab, setDirTab] = useState<'modules' | 'tips' | 'platforms'>('modules');
  const [dirSearch, setDirSearch] = useState('');
  const [celebrating, setCelebrating] = useState(false);
  const [targetRect, setTargetRect] = useState<DOMRect | null>(null);

  const [completedModules, setCompletedModules] = useState<string[]>(() => readStoredList(LS_MODULES_KEY));
  const [completedMissions, setCompletedMissions] = useState<string[]>(() => readStoredList(LS_MISSIONS_KEY));

  useEffect(() => {
    if (!open) {
      setPracticing(false);
      setPracticingMission(false);
      setCelebrating(false);
      setShowDirectory(false);
    } else {
      setStepIdx(0);
    }
  }, [open, currentGuide.id]);

  const markModuleCompleted = useCallback((id: string) => {
    setCompletedModules((prev) => {
      if (prev.includes(id)) return prev;
      const next = [...prev, id];
      localStorage.setItem(LS_MODULES_KEY, JSON.stringify(next));
      return next;
    });
  }, []);

  const markMissionCompleted = useCallback((key: string) => {
    setCompletedMissions((prev) => {
      if (prev.includes(key)) return prev;
      const next = [...prev, key];
      localStorage.setItem(LS_MISSIONS_KEY, JSON.stringify(next));
      return next;
    });
  }, []);

  const resetProgress = () => {
    localStorage.removeItem(LS_MODULES_KEY);
    localStorage.removeItem(LS_MISSIONS_KEY);
    setCompletedModules([]);
    setCompletedMissions([]);
    setStepIdx(0);
  };

  const isMissionStep = stepIdx >= currentGuide.steps.length;
  const currentStep = currentGuide.steps[Math.min(stepIdx, Math.max(0, currentGuide.steps.length - 1))];

  const findTargetElement = useCallback((): HTMLElement | null => {
    const keys = isMissionStep
      ? [currentGuide.mission.targetKey]
      : [currentStep.targetKey, ...(currentStep.fallbackTargetKeys || [])];
    for (const k of keys) {
      if (!k) continue;
      const el = document.querySelector<HTMLElement>(`[data-tour-id="${k}"]`);
      if (el) {
        const r = el.getBoundingClientRect();
        if (r.width > 0 && r.height > 0) return el;
      }
    }
    return null;
  }, [isMissionStep, currentGuide, currentStep]);

  const measureRect = useCallback(() => {
    if (!open || showDirectory || celebrating) {
      setTargetRect(null);
      return;
    }
    const el = findTargetElement();
    if (!el) {
      setTargetRect(null);
      return;
    }
    setTargetRect(el.getBoundingClientRect());
  }, [open, showDirectory, celebrating, findTargetElement]);

  useEffect(() => {
    if (!open || showDirectory || celebrating) return;
    const el = findTargetElement();
    if (el) {
      el.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'nearest' });
    }
    const t = setTimeout(measureRect, 140);
    window.addEventListener('resize', measureRect);
    window.addEventListener('scroll', measureRect, true);
    const interval = setInterval(measureRect, 350);
    return () => {
      clearTimeout(t);
      window.removeEventListener('resize', measureRect);
      window.removeEventListener('scroll', measureRect, true);
      clearInterval(interval);
    };
  }, [open, showDirectory, celebrating, stepIdx, currentGuide.id, findTargetElement, measureRect]);

  if (!open) return null;

  const currentGuideIdx = orderedGuides.findIndex((g) => g.id === currentGuide.id);
  const nextGuide =
    currentGuideIdx >= 0 && currentGuideIdx + 1 < orderedGuides.length
      ? orderedGuides[currentGuideIdx + 1]
      : null;

  const mastery = computeMasteryRank(
    orderedGuides.filter((g) => completedModules.includes(g.id)).length,
    orderedGuides.length,
    orderedGuides.filter((g) => completedMissions.includes(g.mission.targetKey)).length
  );

  // Live practice mode: let user click anywhere on the real UI with a floating resume pill
  if (practicing) {
    return (
      <div className="pointer-events-none fixed bottom-20 left-1/2 z-[80] flex -translate-x-1/2 items-center gap-2 rounded-full border border-kalpe-primary/60 bg-slate-950/95 px-4 py-2 text-xs text-white shadow-2xl backdrop-blur lg:bottom-6">
        <span className="h-2.5 w-2.5 animate-pulse rounded-full bg-emerald-400" />
        <span className="max-w-[240px] truncate font-semibold">
          {practicingMission ? currentGuide.mission.title : currentStep?.title}
        </span>
        {practicingMission && (
          <button
            type="button"
            onClick={() => {
              markMissionCompleted(currentGuide.mission.targetKey);
              markModuleCompleted(currentGuide.id);
              setPracticing(false);
              setPracticingMission(false);
              if (nextGuide && onNavigateModule && nextGuide.id !== 'auth' && nextGuide.id !== 'hub') {
                onNavigateModule(nextGuide.id);
                setStepIdx(0);
              } else {
                setCelebrating(true);
              }
            }}
            className="pointer-events-auto rounded-full bg-emerald-500 px-2.5 py-1 text-[11px] font-bold text-slate-950 hover:bg-emerald-400"
          >
            ¡Logrado!
          </button>
        )}
        <button
          type="button"
          onClick={() => {
            setPracticing(false);
            setPracticingMission(false);
          }}
          className="pointer-events-auto rounded-full bg-kalpe-primary px-3 py-1 text-[11px] font-bold text-kalpe-primaryInk"
        >
          Volver al tour
        </button>
        <button
          type="button"
          onClick={onClose}
          className="pointer-events-auto rounded-full p-1 text-slate-400 hover:text-white"
          aria-label="Cerrar tour"
        >
          <X className="h-3.5 w-3.5" />
        </button>
      </div>
    );
  }

  // Celebration Screen
  if (celebrating) {
    return (
      <div className="fixed inset-0 z-[80] flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
        <div className="w-full max-w-md space-y-4 rounded-2xl border border-kalpe-border bg-kalpe-surface p-6 text-center shadow-2xl">
          <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-amber-500/15 text-amber-500">
            <Award className="h-8 w-8" />
          </div>
          <h3 className="text-xl font-extrabold text-kalpe-ink">¡Recorrido completado!</h3>
          <div className="rounded-xl border border-kalpe-emerald/30 bg-kalpe-emerald-soft p-3 text-xs">
            <div className="font-bold text-kalpe-emerald">
              Nivel alcanzado: {mastery.title} ({mastery.percent}%)
            </div>
            <div className="mt-1 text-kalpe-inkMuted">
              {completedModules.length} de {orderedGuides.length} espacios recorridos ·{' '}
              {completedMissions.length} misiones logradas
            </div>
          </div>
          <p className="text-xs text-kalpe-inkMuted">
            Ya conoces los controles clave de tu rol ({userRole}). Puedes abrir este guía interactivo en
            cualquier momento desde el botón de Ayuda (?).
          </p>
          <div className="flex justify-center gap-2 pt-1">
            <button
              type="button"
              onClick={() => {
                setCelebrating(false);
                setShowDirectory(true);
                setDirTab('tips');
              }}
              className="rounded-xl border border-kalpe-border px-4 py-2 text-xs font-bold text-kalpe-inkMuted"
            >
              Ver Consejos
            </button>
            <button
              type="button"
              onClick={onClose}
              className="rounded-xl bg-kalpe-primary px-5 py-2 text-xs font-bold text-kalpe-primaryInk"
            >
              Empezar a trabajar
            </button>
          </div>
        </div>
      </div>
    );
  }

  // Full Directory + Playbooks + Platforms modal
  if (showDirectory) {
    const q = dirSearch.trim().toLowerCase();
    const visibleGuides = orderedGuides.filter(
      (g) =>
        !q ||
        g.moduleTitle.toLowerCase().includes(q) ||
        g.purposeSummary.toLowerCase().includes(q) ||
        g.steps.some((s) => s.title.toLowerCase().includes(q) || s.whatItIsFor.toLowerCase().includes(q))
    );
    return (
      <div className="fixed inset-0 z-[80] flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
        <div className="flex max-h-[90vh] w-full max-w-3xl flex-col overflow-hidden rounded-2xl border border-kalpe-border bg-kalpe-surface shadow-2xl">
          <div className="flex items-center justify-between border-b border-kalpe-border px-6 py-4">
            <div className="flex items-center gap-3">
              <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-kalpe-primary-soft text-kalpe-primary">
                <HelpCircle className="h-5 w-5" />
              </div>
              <div>
                <h2 className="text-base font-extrabold text-kalpe-ink">
                  Guía Interactiva Paso a Paso · {mastery.title} ({mastery.percent}%)
                </h2>
                <p className="text-xs text-kalpe-inkMuted">
                  {completedModules.length}/{orderedGuides.length} espacios completados ·{' '}
                  {completedMissions.length} misiones
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={onClose}
              className="flex h-10 w-10 items-center justify-center rounded-xl text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt"
              aria-label="Cerrar guía"
            >
              <X className="h-5 w-5" />
            </button>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-kalpe-border px-6 py-3">
            <div className="flex gap-1.5">
              {[
                { id: 'modules', label: 'Recorrido por Módulos', icon: Compass },
                { id: 'tips', label: 'Flujos Clave', icon: Lightbulb },
                { id: 'platforms', label: 'Android · PC · Mac · iOS', icon: Monitor },
              ].map((t) => {
                const Icon = t.icon;
                return (
                  <button
                    key={t.id}
                    type="button"
                    onClick={() => setDirTab(t.id as typeof dirTab)}
                    className={`flex items-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-bold ${
                      dirTab === t.id
                        ? 'bg-kalpe-primary text-kalpe-primaryInk'
                        : 'bg-kalpe-surfaceAlt text-kalpe-inkMuted'
                    }`}
                  >
                    <Icon className="h-3.5 w-3.5" />
                    {t.label}
                  </button>
                );
              })}
            </div>
            <div className="flex gap-2">
              <button
                type="button"
                onClick={resetProgress}
                className="flex items-center gap-1 rounded-xl border border-kalpe-border px-2.5 py-1.5 text-[11px] font-semibold text-kalpe-inkMuted hover:text-kalpe-ink"
              >
                <RotateCcw className="h-3 w-3" /> Reiniciar
              </button>
              <button
                type="button"
                onClick={() => {
                  setShowDirectory(false);
                  setStepIdx(0);
                }}
                className="flex items-center gap-1 rounded-xl bg-kalpe-emerald px-3 py-1.5 text-xs font-bold text-white"
              >
                <Play className="h-3.5 w-3.5" /> Continuar Tour
              </button>
            </div>
          </div>

          <div className="flex-1 overflow-y-auto p-6">
            {dirTab === 'modules' && (
              <div className="space-y-4">
                <div className="relative">
                  <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-kalpe-inkMuted" />
                  <input
                    value={dirSearch}
                    onChange={(e) => setDirSearch(e.target.value)}
                    placeholder="Buscar módulo o función (ej. GPS, logo, cotizador, facturación, EPP...)"
                    className="w-full rounded-xl border border-kalpe-border bg-kalpe-surfaceAlt py-2.5 pl-10 pr-4 text-xs outline-none focus:border-kalpe-primary"
                  />
                </div>
                <div className="grid gap-3 sm:grid-cols-2">
                  {visibleGuides.map((g) => {
                    const done = completedModules.includes(g.id);
                    const missionDone = completedMissions.includes(g.mission.targetKey);
                    const isCurrent = g.id === currentGuide.id;
                    return (
                      <div
                        key={g.id}
                        className={`flex flex-col justify-between rounded-2xl border p-4 text-xs ${
                          isCurrent
                            ? 'border-kalpe-primary bg-kalpe-primary-soft/30'
                            : 'border-kalpe-border bg-kalpe-bg/60'
                        }`}
                      >
                        <div>
                          <div className="flex items-center justify-between gap-2">
                            <span className="font-bold text-kalpe-ink">{g.moduleTitle}</span>
                            {done ? (
                              <span className="inline-flex items-center gap-1 rounded-full bg-kalpe-emerald-soft px-2 py-0.5 text-[10px] font-bold text-kalpe-emerald">
                                <CheckCircle2 className="h-3 w-3" /> Recorrido
                              </span>
                            ) : (
                              <span className="rounded-full bg-kalpe-surfaceAlt px-2 py-0.5 text-[10px] font-semibold text-kalpe-inkMuted">
                                {g.steps.length} pasos
                              </span>
                            )}
                          </div>
                          <p className="mt-1.5 text-[11px] leading-relaxed text-kalpe-inkMuted">
                            {g.purposeSummary}
                          </p>
                          {missionDone && (
                            <div className="mt-1.5 text-[10px] font-bold text-amber-500">
                              ★ Misión práctica completada
                            </div>
                          )}
                        </div>
                        <button
                          type="button"
                          onClick={() => {
                            if (onNavigateModule && g.id !== 'auth' && g.id !== 'hub') {
                              onNavigateModule(g.id);
                            }
                            setStepIdx(0);
                            setShowDirectory(false);
                          }}
                          className="mt-3 flex w-full items-center justify-center gap-1.5 rounded-xl bg-kalpe-primary px-3 py-2 text-[11px] font-bold text-kalpe-primaryInk"
                        >
                          <Sparkles className="h-3.5 w-3.5" /> Iniciar tour en este módulo
                        </button>
                      </div>
                    );
                  })}
                </div>
              </div>
            )}

            {dirTab === 'tips' && (
              <div className="space-y-3 text-xs">
                {[
                  {
                    tag: 'Aislamiento & Empresas',
                    title: 'Cómo subir Logos y separar empresas',
                    body: 'En Catálogos → Empresas pulsa el botón Logo en cualquier empresa para comprimir e imprimir automáticamente el logo en todas tus Notas, Facturas y Propuestas PDF.',
                  },
                  {
                    tag: 'Compras & Proveedores',
                    title: 'Lista de precios unificada junto a Proveedores',
                    body: 'Gestiona la lista de precios dentro de Catálogos → Proveedores. Luego en Compras → Cotizador podrás cotizar TODOS los productos de tu inventario y compararlos automáticamente.',
                  },
                  {
                    tag: 'Ventas → Facturación',
                    title: 'De Propuesta Ganada a Factura Cliente en 1 clic',
                    body: 'Cuando marcas una oferta como GANADA en Ventas, Finanzas → Facturación Clientes muestra el banner automático para emitir la factura con los ítems exactos.',
                  },
                  {
                    tag: 'Transporte GPS Real',
                    title: 'Rutas desde tu ubicación actual',
                    body: 'Al crear un viaje, Kalpe solicita la ubicación GPS real de tu dispositivo sin coordenadas falsas pregrabadas y enlaza directo a Google Maps.',
                  },
                ].map((tip) => (
                  <div key={tip.title} className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-4">
                    <div className="text-[10px] font-extrabold uppercase tracking-wider text-kalpe-amber">
                      {tip.tag}
                    </div>
                    <div className="mt-1 text-sm font-bold text-kalpe-ink">{tip.title}</div>
                    <p className="mt-1 text-kalpe-inkMuted">{tip.body}</p>
                  </div>
                ))}
              </div>
            )}

            {dirTab === 'platforms' && (
              <div className="grid gap-3 sm:grid-cols-2 text-xs">
                <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-4">
                  <div className="font-bold text-kalpe-ink">Android (.apk)</div>
                  <p className="mt-1 text-kalpe-inkMuted">
                    App nativa Jetpack Compose conectada en vivo al mismo proyecto Firebase y base de datos.
                  </p>
                </div>
                <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-4">
                  <div className="font-bold text-kalpe-ink">Windows (.exe) y macOS (.dmg)</div>
                  <p className="mt-1 text-kalpe-inkMuted">
                    Ejecución de escritorio con exportación Excel multi-hoja, impresión PDF directa y atajos completos.
                  </p>
                </div>
                <div className="rounded-xl border border-kalpe-border bg-kalpe-bg/60 p-4 sm:col-span-2">
                  <div className="font-bold text-kalpe-ink">iPhone / iPad (iOS Safari PWA) & Web</div>
                  <p className="mt-1 text-kalpe-inkMuted">
                    En Safari pulsa Compartir → Agregar a pantalla de inicio para usar los 18 módulos y el Portal de Proveedores en pantalla completa.
                  </p>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    );
  }

  // Spatial spotlight coach-mark UI
  const padding = 8;
  const vw = typeof window !== 'undefined' ? window.innerWidth : 1200;
  const vh = typeof window !== 'undefined' ? window.innerHeight : 800;

  const boxLeft = targetRect ? Math.max(8, targetRect.left - padding) : null;
  const boxTop = targetRect ? Math.max(8, targetRect.top - padding) : null;
  const boxWidth = targetRect ? Math.min(vw - 16, targetRect.width + padding * 2) : null;
  const boxHeight = targetRect ? Math.min(vh - 16, targetRect.height + padding * 2) : null;

  // Decide whether to place the tooltip card below or above the target
  const cardPlaceTop = targetRect ? targetRect.bottom > vh * 0.56 : false;

  const handleNext = () => {
    if (stepIdx < currentGuide.steps.length) {
      setStepIdx((i) => i + 1);
      return;
    }
    // On mission step -> mark module completed & go to next module or celebrate
    markModuleCompleted(currentGuide.id);
    if (nextGuide && onNavigateModule && nextGuide.id !== 'auth' && nextGuide.id !== 'hub') {
      onNavigateModule(nextGuide.id);
      setStepIdx(0);
    } else {
      setCelebrating(true);
    }
  };

  const handlePrev = () => {
    if (stepIdx > 0) {
      setStepIdx((i) => i - 1);
      return;
    }
    if (currentGuideIdx > 0 && onNavigateModule) {
      const prevGuide = orderedGuides[currentGuideIdx - 1];
      if (prevGuide.id !== 'auth' && prevGuide.id !== 'hub') {
        onNavigateModule(prevGuide.id);
      }
    }
  };

  return (
    <div className="fixed inset-0 z-[75]">
      {/* Spotlight Dimmer */}
      {boxLeft !== null && boxTop !== null && boxWidth !== null && boxHeight !== null ? (
        <>
          {/* Outer cutout shadow ring */}
          <div
            onClick={onClose}
            className="fixed inset-0 cursor-pointer"
            style={{ backgroundColor: 'rgba(6, 11, 22, 0.55)' }}
          />
          <div
            className="pointer-events-none fixed rounded-2xl border-2 border-cyan-400 transition-all duration-300"
            style={{
              left: boxLeft,
              top: boxTop,
              width: boxWidth,
              height: boxHeight,
              boxShadow: '0 0 0 9999px rgba(6, 11, 22, 0.65), 0 0 24px rgba(34, 211, 238, 0.7)',
            }}
          >
            <span className="absolute -top-3 left-3 rounded-full bg-cyan-400 px-2 py-0.5 text-[10px] font-extrabold text-slate-950 shadow">
              {isMissionStep ? 'OBJETIVO' : `PASO ${stepIdx + 1}`}
            </span>
          </div>
        </>
      ) : (
        <div
          onClick={onClose}
          className="fixed inset-0 bg-slate-950/70 backdrop-blur-[1px]"
        />
      )}

      {/* Floating Coach-Mark Card */}
      <div
        className={`fixed left-1/2 z-[80] w-[calc(100%-24px)] max-w-lg -translate-x-1/2 rounded-2xl border border-cyan-400/50 bg-kalpe-surface p-5 shadow-2xl transition-all duration-300 ${
          cardPlaceTop ? 'top-6' : 'bottom-6'
        }`}
      >
        <div className="flex items-start justify-between gap-3">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="rounded-full bg-kalpe-primary-soft px-2.5 py-0.5 text-[10px] font-extrabold uppercase tracking-wider text-kalpe-primary">
                {isMissionStep ? 'Misión Práctica' : currentStep.areaBadge}
              </span>
              <span className="font-mono text-[10px] font-bold text-kalpe-inkMuted">
                {currentGuide.moduleTitle} · {Math.min(stepIdx + 1, currentGuide.steps.length + 1)}/
                {currentGuide.steps.length + 1}
              </span>
            </div>
            <h3 className="mt-2 text-base font-extrabold text-kalpe-ink">
              {isMissionStep ? currentGuide.mission.title : currentStep.title}
            </h3>
          </div>
          <div className="flex items-center gap-1">
            <button
              type="button"
              onClick={() => setShowDirectory(true)}
              className="flex h-8 items-center gap-1 rounded-lg border border-kalpe-border px-2.5 text-[11px] font-bold text-kalpe-inkMuted hover:text-kalpe-ink"
              title="Ver todos los módulos y consejos"
            >
              <BookOpen className="h-3.5 w-3.5" />
              Guías
            </button>
            <button
              type="button"
              onClick={onClose}
              className="flex h-8 w-8 items-center justify-center rounded-lg text-kalpe-inkMuted hover:bg-kalpe-surfaceAlt"
              aria-label="Cerrar tour"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        <p className="mt-2 text-xs leading-relaxed text-kalpe-inkMuted">
          {isMissionStep ? currentGuide.mission.goal : currentStep.whatItIsFor}
        </p>

        <div className="mt-2.5 flex items-center gap-2 rounded-xl bg-kalpe-bg/70 px-3 py-2 text-[11px] text-kalpe-inkMuted">
          {isMissionStep ? (
            <Flag className="h-3.5 w-3.5 shrink-0 text-amber-500" />
          ) : (
            <Target className="h-3.5 w-3.5 shrink-0 text-cyan-500" />
          )}
          <span>
            {isMissionStep
              ? 'Pulsa "Probar aquí" para realizar la acción directamente en pantalla.'
              : `${targetRect ? currentStep.actionHint : `${currentStep.placementHint}. ${currentStep.actionHint}`}`}
          </span>
        </div>

        {/* Step Progress Bar */}
        <div className="mt-3 flex gap-1">
          {Array.from({ length: currentGuide.steps.length + 1 }).map((_, idx) => (
            <div
              key={idx}
              className={`h-1.5 flex-1 rounded-full transition ${
                idx <= stepIdx ? 'bg-kalpe-primary' : 'bg-kalpe-border'
              }`}
            />
          ))}
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={handlePrev}
              disabled={stepIdx === 0 && currentGuideIdx <= 0}
              className="flex items-center gap-1 rounded-xl border border-kalpe-border px-3 py-2 text-xs font-bold text-kalpe-inkMuted disabled:opacity-40"
            >
              <ArrowLeft className="h-3.5 w-3.5" />
              Anterior
            </button>
            <button
              type="button"
              onClick={() => {
                setPracticingMission(isMissionStep);
                setPracticing(true);
              }}
              className="flex items-center gap-1 rounded-xl border border-emerald-500/40 bg-emerald-500/10 px-3 py-2 text-xs font-bold text-emerald-600 dark:text-emerald-400"
            >
              <Play className="h-3.5 w-3.5" />
              Probar aquí
            </button>
          </div>

          <button
            type="button"
            onClick={handleNext}
            className="flex items-center gap-1.5 rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
          >
            {isMissionStep
              ? nextGuide
                ? `Ir a ${nextGuide.moduleTitle}`
                : 'Finalizar Recorrido'
              : stepIdx === currentGuide.steps.length - 1
                ? 'Ver Misión'
                : 'Siguiente'}
            <ArrowRight className="h-3.5 w-3.5" />
          </button>
        </div>
      </div>
    </div>
  );
};
