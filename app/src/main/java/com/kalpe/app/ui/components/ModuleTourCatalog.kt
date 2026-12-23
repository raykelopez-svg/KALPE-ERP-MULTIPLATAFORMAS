package com.kalpe.app.ui.components

import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.viewmodel.ErpDestination

enum class TourPlacementHint(val directionLabel: String) {
    TOP_BAR("Mira en la barra superior"),
    BOTTOM_NAV("Mira en la barra de navegación"),
    TABS("Mira en las pestañas superiores"),
    SEARCH_BAR("Mira en el buscador y filtros"),
    ACTION_FAB("Mira en el botón + inferior derecho"),
    CONTENT_AREA("Mira en el área principal de la pantalla")
}

data class ModuleTourAreaStep(
    val areaBadge: String,
    val title: String,
    val whatItIsFor: String,
    val howToUseIt: List<String> = emptyList(),
    val targetKey: String = "",
    val fallbackTargetKeys: List<String> = emptyList(),
    val placementHint: TourPlacementHint = TourPlacementHint.CONTENT_AREA,
    val actionHint: String = "Toca el espacio iluminado o pulsa Probar aquí."
) {
    fun allTargetKeys(): List<String> = buildList {
        if (targetKey.isNotBlank()) add(targetKey)
        addAll(fallbackTargetKeys.filter { it.isNotBlank() })
    }
}

data class ModuleTourMission(
    val title: String,
    val goal: String,
    val actionLabel: String,
    val targetKey: String
)

data class ModuleTourGuide(
    val destination: ErpDestination,
    val moduleTitle: String,
    val purposeSummary: String,
    val steps: List<ModuleTourAreaStep>,
    val mission: ModuleTourMission,
    val estimatedMinutes: Int = 1
)

object ModuleTourCatalog {

    val allGuides: List<ModuleTourGuide> = listOf(
        ModuleTourGuide(
            destination = ErpDestination.DASHBOARD,
            moduleTitle = "Panel Gerencial",
            purposeSummary = "Tu centro de mando: empresas, alertas, QR, tasa BCV, accesos rápidos y navegación.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Barra Superior • Empresa y Proyecto",
                    title = "Cambia de empresa o proyecto aquí",
                    whatItIsFor = "Toca esta insignia para alternar entre empresas del grupo, cambiar de proyecto o ver tu cuenta.",
                    targetKey = "company_selector_chip",
                    placementHint = TourPlacementHint.TOP_BAR,
                    actionHint = "Verás el logo de la empresa activa y tu rol asignado."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Barra Superior • Alertas en Vivo",
                    title = "Revisa tus pendientes del día",
                    whatItIsFor = "La campana agrupa alertas reales: stock en cero, compras por aprobar, facturas por pagar y garita.",
                    targetKey = "topbar_alerts_button",
                    placementHint = TourPlacementHint.TOP_BAR,
                    actionHint = "Cada alerta te lleva directo al módulo donde se resuelve."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Barra Superior • Escáner QR y BCV",
                    title = "Escáner QR y Tasa BCV oficial",
                    whatItIsFor = "Escanea etiquetas de inventario o maquinaria al instante y mantén la tasa BCV siempre actualizada.",
                    targetKey = "topbar_qr_scanner_button",
                    fallbackTargetKeys = listOf("bcv_rate_button"),
                    placementHint = TourPlacementHint.TOP_BAR,
                    actionHint = "Pulsa el chip BCV al lado para refrescar o ajustar la tasa."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Panel • Accesos Rápidos",
                    title = "Importa, exporta y salta en 1 toque",
                    whatItIsFor = "Desde esta franja puedes importar Excel, exportar reportes o entrar directo a MRP, Entregas y Finanzas.",
                    targetKey = "dashboard_quick_actions",
                    fallbackTargetKeys = listOf("quick_import_file_button", "quick_mrp_button"),
                    placementHint = TourPlacementHint.CONTENT_AREA,
                    actionHint = "Debajo de esta franja verás tus indicadores y el Asesor IA."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Navegación • Todos los Espacios",
                    title = "Abre los 18 módulos desde aquí",
                    whatItIsFor = "Usa esta barra para moverte entre los espacios principales y abrir el menú completo de departamentos.",
                    targetKey = "nav_departments_hub",
                    fallbackTargetKeys = listOf("rail_navigation", "nav_dashboard"),
                    placementHint = TourPlacementHint.BOTTOM_NAV,
                    actionHint = "Pulsa Siguiente Módulo para recorrer cada área paso a paso."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Abre la campana de alertas",
                goal = "Pulsa 'Probar aquí', toca la campana superior y revisa si tienes pendientes urgentes hoy.",
                actionLabel = "Probar ahora",
                targetKey = "topbar_alerts_button"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.CATALOGS,
            moduleTitle = "Catálogos, Proveedores y Clientes",
            purposeSummary = "Inventario por rubro, retornables, cartera de proveedores multi-correo, estructuras y empresas.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • 6 Catálogos Maestros",
                    title = "Desliza entre Inventario, Proveedores y Clientes",
                    whatItIsFor = "Aquí gestionas Inventario General, Retornable, Precios, Cartera de Proveedores, Estructuras de Clientes y Empresas.",
                    targetKey = "catalog_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "En Empresas puedes subir tu logo cuadrado para todos los PDFs."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Barra • Búsqueda e Importación",
                    title = "Busca, importa Excel o exporta",
                    whatItIsFor = "Filtra al instante por SKU, nombre o RIF, e importa o descarga tus catálogos en segundos.",
                    targetKey = "catalog_search_input",
                    fallbackTargetKeys = listOf("catalog_actions_bar"),
                    placementHint = TourPlacementHint.SEARCH_BAR,
                    actionHint = "Incluye exportación separada de inventarios y cartera."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Crear Registro",
                    title = "Agrega productos, proveedores o clientes",
                    whatItIsFor = "El botón + crea un nuevo elemento según la pestaña activa (con múltiples contactos y correos corporativos).",
                    targetKey = "catalog_add_fab",
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "Lo que registres aquí alimenta Ventas, Compras, Nómina y Rutas."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisa tu cartera de proveedores o clientes",
                goal = "Desliza a la pestaña Proveedores o Estructuras y verifica sus contactos y correos corporativos.",
                actionLabel = "Ir a explorar",
                targetKey = "catalog_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.SALES,
            moduleTitle = "Ventas y Licitaciones",
            purposeSummary = "Cotiza con todo tu catálogo y dispara facturación, compras y selección al ganar.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Barra • Búsqueda y Exportación",
                    title = "Filtra tu embudo y exporta el historial",
                    whatItIsFor = "Busca oportunidades por cliente o código y descarga el pipeline completo en Excel o PDF.",
                    targetKey = "sales_search_input",
                    fallbackTargetKeys = listOf("sales_export_history_button"),
                    placementHint = TourPlacementHint.SEARCH_BAR,
                    actionHint = "Al ganar una oferta podrás enviar directo a Facturación, Compras o Selección."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Nueva Oferta",
                    title = "Arma propuestas con todo tu inventario",
                    whatItIsFor = "Toca + para crear una propuesta de Servicio Fijo, Especial, Licitación o Venta Directa con ficha de cliente.",
                    targetKey = "sales_add_fab",
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "Puedes incluir artículos incluso con stock 0 para cotizar compra."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Abre el creador de propuestas",
                goal = "Pulsa el botón + para ver cómo se selecciona un cliente y productos por rubro.",
                actionLabel = "Probar ahora",
                targetKey = "sales_add_fab"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.PURCHASES,
            moduleTitle = "Compras y Cotizador",
            purposeSummary = "Órdenes de compra aprobadas por Gerencia y comparativo multi-proveedor.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Órdenes y Cotizador",
                    title = "Alterna entre Órdenes y Cotizador",
                    whatItIsFor = "En Órdenes revisas aprobaciones de Gerencia y cargas facturas; en Cotizador comparas varios proveedores y fletes.",
                    targetKey = "purchases_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Las cotizaciones eliminadas quedan respaldadas en Auditoría."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Nueva Solicitud",
                    title = "Crea una requisición u orden",
                    whatItIsFor = "Registra compras manuales o recibe faltantes automáticos enviados desde Proyección MRP y Ventas.",
                    targetKey = "purchases_add_fab",
                    fallbackTargetKeys = listOf("purchases_search_input"),
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "Solo Gerencia General puede aprobar o rechazar órdenes."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Abre el Cotizador comparativo",
                goal = "Cambia a la pestaña Cotizador para ver cómo se comparan precios y transporte entre proveedores.",
                actionLabel = "Ir al Cotizador",
                targetKey = "purchases_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.FINANCE,
            moduleTitle = "Administración y Contabilidad",
            purposeSummary = "Cuentas por Pagar en 4 etapas, Retenciones SENIAT, Facturación, Libro Diario y Mobiliario.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • 5 Áreas Financieras",
                    title = "Controla CxP, SENIAT, Cobros y Libro",
                    whatItIsFor = "Desliza esta barra entre Cuentas por Pagar, Retenciones SENIAT, Facturación a Clientes, Libro Contable y Mobiliario.",
                    targetKey = "finance_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Los comprobantes y retenciones se envían a todos los correos del proveedor."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Nuevo Movimiento",
                    title = "Registra facturas, asientos o equipos",
                    whatItIsFor = "El botón + se adapta a la pestaña abierta para cargar facturas, cobros, asientos diarios o mobiliario.",
                    targetKey = "finance_add_fab",
                    fallbackTargetKeys = listOf("finance_cxp_search_input"),
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "Todo se calcula en paralelo en USD y Bs a tasa BCV."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Recorre las 5 pestañas financieras",
                goal = "Desliza la barra superior de Finanzas para ubicar CxP, SENIAT y el Libro Contable.",
                actionLabel = "Explorar Finanzas",
                targetKey = "finance_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.DELIVERIES,
            moduleTitle = "Notas de Entrega y Retorno",
            purposeSummary = "Despachos oficiales que descuentan Kardex, retornos vinculados y servicios especiales.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Entregas y Especiales",
                    title = "Separa Despachos y Servicios Especiales",
                    whatItIsFor = "Consulta Notas de Entrega/Retorno con vista previa PDF o gestiona el inventario de Servicios Especiales.",
                    targetKey = "deliveries_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Cada despacho descuenta Kardex, avisa a Transporte y notifica a Recepción."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Emitir Nota",
                    title = "Emite entregas o devoluciones exactas",
                    whatItIsFor = "Toca + para emitir una Nota de Entrega o vincular una Nota de Retorno a una entrega previa.",
                    targetKey = "emit_delivery_note_fab",
                    fallbackTargetKeys = listOf("add_special_service_fab"),
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "Genera PDF oficial listo para imprimir o compartir."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisa el flujo de Nota de Entrega",
                goal = "Toca el botón + para ver cómo se emite un despacho o retorno vinculado a Kardex.",
                actionLabel = "Probar ahora",
                targetKey = "emit_delivery_note_fab"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.MRP,
            moduleTitle = "Proyección MRP",
            purposeSummary = "Calcula demanda mensual de insumos según dotaciones de clientes y envía faltantes a Compras.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Proyección y Dotaciones",
                    title = "Compara demanda vs stock real",
                    whatItIsFor = "En Proyección ves qué insumos faltan este mes; en Dotaciones configuras la cuota mensual de cada cliente.",
                    targetKey = "mrp_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Puedes enviar todos los faltantes directo al Cotizador en 1 toque."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Nueva Dotación",
                    title = "Configura entregas periódicas",
                    whatItIsFor = "Agrega o importa desde Excel las dotaciones mensuales por sede para automatizar el cálculo MRP.",
                    targetKey = "add_dotation_fab",
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "También puedes cambiar el horizonte de 1 a 3 meses arriba."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisa los faltantes del mes",
                goal = "Consulta la pestaña Proyección y verifica si hay artículos por enviar al Cotizador.",
                actionLabel = "Ver Proyección",
                targetKey = "mrp_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.KARDEX,
            moduleTitle = "Kardex de Almacén",
            purposeSummary = "Bitácora inmutable de entradas, salidas, retornos y traslados interempresa.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Bitácora • Trazabilidad Total",
                    title = "Audita cada entrada y salida",
                    whatItIsFor = "Aquí queda grabado cada movimiento automático de compras, notas y traslados con usuario y saldo final.",
                    targetKey = "kardex_filters_bar",
                    placementHint = TourPlacementHint.SEARCH_BAR,
                    actionHint = "Filtra por tipo de movimiento o busca un SKU específico."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Ajuste Manual",
                    title = "Registra ajustes de inventario",
                    whatItIsFor = "Usa este botón para ingresos iniciales, conteos físicos o ajustes justificados en almacén.",
                    targetKey = "kardex_adjust_fab",
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "Cada ajuste queda auditado con motivo y fecha."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Filtra un movimiento en Kardex",
                goal = "Usa el buscador o los filtros superiores para revisar los últimos movimientos de stock.",
                actionLabel = "Explorar Kardex",
                targetKey = "kardex_filters_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.EPP,
            moduleTitle = "EPP y Uniformes (LOPCYMAT)",
            purposeSummary = "Control de personal, actas legales Art. 53/54 y stock de uniformes nuevos o usados.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Personal, Notas e Inventario",
                    title = "Organiza trabajadores, actas y tallas",
                    whatItIsFor = "Cambia entre el expediente de Personal, historial de Notas LOPCYMAT e Inventario de uniformes/EPP.",
                    targetKey = "epp_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Filtra por año o trabajador y genera actas PDF listas para firma."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Acciones • Entregar o Retornar EPP",
                    title = "Registra dotaciones en segundos",
                    whatItIsFor = "Usa estos botones rápidos para emitir una entrega de EPP, registrar devoluciones o añadir trabajadores.",
                    targetKey = "epp_actions_bar",
                    fallbackTargetKeys = listOf("epp_new_delivery_button", "epp_search_input"),
                    placementHint = TourPlacementHint.CONTENT_AREA,
                    actionHint = "También puedes importar trabajadores desde Excel."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Consulta un expediente EPP",
                goal = "Revisa la pestaña Personal o Notas para ver cómo se generan las Actas LOPCYMAT.",
                actionLabel = "Explorar EPP",
                targetKey = "epp_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.MACHINERY,
            moduleTitle = "Maquinarias y Cronograma",
            purposeSummary = "Flota de equipos, calendario técnico respetando días hábiles y notas de traslado.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Flota, Cronograma y Notas",
                    title = "Gestiona flota, calendario y sedes",
                    whatItIsFor = "Alterna entre Flota de equipos, Cronograma mensual con IA, Sedes atendidas y Notas de traslado/retiro.",
                    targetKey = "machinery_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "El calendario PDF usa símbolos distinguibles a color y blanco/negro."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Acciones • Técnicos y Equipos",
                    title = "Registra maquinaria o configura técnicos",
                    whatItIsFor = "Desde aquí agregas equipos, defines días laborables por técnico o generas el cronograma mensual.",
                    targetKey = "machinery_primary_action_button",
                    fallbackTargetKeys = listOf("machinery_search_input"),
                    placementHint = TourPlacementHint.CONTENT_AREA,
                    actionHint = "La IA respeta los días hábiles configurados de cada técnico."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisa el Cronograma técnico",
                goal = "Toca la pestaña Cronograma para ver el calendario mensual de mantenimientos.",
                actionLabel = "Ver Cronograma",
                targetKey = "machinery_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.HR_PAYROLL,
            moduleTitle = "Nómina y Selección",
            purposeSummary = "Nómina venezolana completa y reclutamiento con pruebas médicas y tallas reales.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Nómina y Selección",
                    title = "Dos espacios limpios: Nómina y Selección",
                    whatItIsFor = "En Nómina calculas salarios, bonos y liquidaciones; en Selección evalúas aspirantes y pides uniformes a Almacén.",
                    targetKey = "hr_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Recepción y Vigilancia ahora tiene su propio módulo aparte."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Nuevo Recibo o Candidato",
                    title = "Registra nóminas o postulantes",
                    whatItIsFor = "Pulsa + para emitir un recibo PDF individual o cargar un nuevo candidato con su talla real probada.",
                    targetKey = "hr_add_fab",
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "Al contratar a un candidato pasa automáticamente a tu plantilla."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Alterna entre Nómina y Selección",
                goal = "Cambia a la pestaña Selección para ver el flujo de reclutamiento y solicitud de uniformes.",
                actionLabel = "Explorar Talento",
                targetKey = "hr_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.RECEPTION,
            moduleTitle = "Recepción y Vigilancia",
            purposeSummary = "Módulo independiente para garita: visitas, paquetes, entradas y validación de salidas.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Búsqueda y Exportación • Garita",
                    title = "Filtra entradas, salidas y exporta el mes",
                    whatItIsFor = "Busca por visitante, empresa o nota y filtra por flujo (Entrada, Salida o Sede) o mes.",
                    targetKey = "reception_search_input",
                    fallbackTargetKeys = listOf("reception_export_button"),
                    placementHint = TourPlacementHint.SEARCH_BAR,
                    actionHint = "Los despachos de Almacén y Transporte llegan aquí listos para validar."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Nuevo Registro",
                    title = "Registra visitas y paquetes al momento",
                    whatItIsFor = "Pulsa + para anotar un visitante, paquete o salida, y usa el botón Validar al verificar en garita.",
                    targetKey = "reception_add_fab",
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "Los pendientes sin validar aparecen en la campana de alertas."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Conoce el formulario de garita",
                goal = "Toca el botón + para ver qué rápido se registra una visita o paquete entrante.",
                actionLabel = "Probar ahora",
                targetKey = "reception_add_fab"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.OPERATIONS,
            moduleTitle = "Operaciones y Limpieza",
            purposeSummary = "Supervisión de líderes, Asistencia diaria y Cronogramas de limpieza con Backups.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Supervisión, Asistencia y Limpieza",
                    title = "Controla campo, asistencia y turnos",
                    whatItIsFor = "Cambia entre reportes de Supervisión, control de Asistencia diaria y el Cronograma de Limpieza.",
                    targetKey = "ops_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Incluye líderes propios y los recibidos en préstamo del grupo."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Nuevo Reporte",
                    title = "Registra novedades o asistencia en vivo",
                    whatItIsFor = "Pulsa + para crear un reporte de supervisión, marcar asistencia o programar tareas con backups.",
                    targetKey = "ops_add_supervision_fab",
                    fallbackTargetKeys = listOf("ops_search_input"),
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "En Limpieza puedes exportar el recorrido mensual en PDF."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisa Asistencia y Limpieza",
                goal = "Toca la pestaña Asistencia o Limpieza para ver la cobertura diaria por sede.",
                actionLabel = "Explorar Operaciones",
                targetKey = "ops_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.TRANSPORT,
            moduleTitle = "Transporte y Google Maps",
            purposeSummary = "Rutas con choferes reales vinculados, múltiples paradas y navegación GPS directa.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Filtros • Mis Viajes y Búsqueda",
                    title = "Filtra tus rutas y controla estados",
                    whatItIsFor = "Busca viajes por destino o placa y activa 'Mis viajes' si eres chofer vinculado para ver solo tus rutas.",
                    targetKey = "transport_search_input",
                    fallbackTargetKeys = listOf("transport_my_trips_chip"),
                    placementHint = TourPlacementHint.SEARCH_BAR,
                    actionHint = "Cada viaje tiene botones de Salida, Llegada, Retorno y Google Maps."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Nuevo Viaje",
                    title = "Programa rutas con chofer y GPS",
                    whatItIsFor = "Pulsa + para asignar un chofer propio o prestado, vincular su cuenta de usuario y añadir paradas GPS.",
                    targetKey = "transport_add_trip_fab",
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "Al iniciar salida notifica automáticamente a Recepción."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Abre el programador de viajes",
                goal = "Toca el botón + para ver cómo se asigna un chofer y se agregan paradas con GPS.",
                actionLabel = "Probar ahora",
                targetKey = "transport_add_trip_fab"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.GROUP_LOANS,
            moduleTitle = "Préstamos del Grupo",
            purposeSummary = "Comparte personal entre tus empresas sin duplicar nómina y traslada insumos internos.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Personal y Stock Grupo",
                    title = "Presta talento o traslada insumos",
                    whatItIsFor = "En Préstamo de Personal compartes choferes o líderes; en Pedidos de Stock solicitas insumos a otra empresa del grupo.",
                    targetKey = "grouploans_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Al aprobar un pedido de stock se emite Nota Interna y mueve Kardex."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Botón + • Nueva Solicitud",
                    title = "Crea un préstamo o pedido inter-empresa",
                    whatItIsFor = "Pulsa + para pedir o prestar un trabajador, o solicitar stock a una empresa hermana con inventario disponible.",
                    targetKey = "group_loans_add_fab",
                    placementHint = TourPlacementHint.ACTION_FAB,
                    actionHint = "El trabajador conserva su nómina en su empresa original."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Explora préstamos entre empresas",
                goal = "Revisa las dos pestañas para ver cómo se solicita personal o stock dentro de tu grupo.",
                actionLabel = "Ver Préstamos",
                targetKey = "grouploans_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.NOTE_EDITOR,
            moduleTitle = "Centro de Notas y PDFs",
            purposeSummary = "Personaliza encabezados, cláusulas legales, logos y firmas para tus 10 formatos PDF.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Tarjetas • 10 Formatos Corporativos",
                    title = "Elige el documento que deseas personalizar",
                    whatItIsFor = "Edita los textos base, ubicación del logo y bloque de firmas para Notas, Órdenes, Propuestas y Nómina.",
                    targetKey = "note_template_studio_screen",
                    placementHint = TourPlacementHint.CONTENT_AREA,
                    actionHint = "Toca Editar o Vista Previa en cualquier tarjeta para verlo en vivo."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Previsualiza una plantilla PDF",
                goal = "Toca 'Vista Previa' en cualquier formato para comprobar tu membrete y cláusulas.",
                actionLabel = "Ver Plantillas",
                targetKey = "note_template_studio_screen"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.MARKET,
            moduleTitle = "Kálpe Market B2B",
            purposeSummary = "Directorio B2B de proveedores verificados, licitaciones y pedidos directos a tu Kardex.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Explorar, Licitaciones y Órdenes",
                    title = "Navega el ecosistema de proveedores B2B",
                    whatItIsFor = "Explora catálogos publicados, envía licitaciones RFQ, sigue tus Órdenes B2B y gestiona Conexiones VIP.",
                    targetKey = "market_tabs_bar",
                    fallbackTargetKeys = listOf("market_explorer_search_input"),
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Al confirmar recepción de una orden B2B, el stock entra solo a tu Kardex."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Buscador • Productos y Proveedores",
                    title = "Busca insumos o abre tu Portal Proveedor",
                    whatItIsFor = "Busca artículos por nombre o categoría y sincroniza proveedores directo a tu cartera local.",
                    targetKey = "market_explorer_search_input",
                    fallbackTargetKeys = listOf("explorer_open_vendor_portal_button"),
                    placementHint = TourPlacementHint.SEARCH_BAR,
                    actionHint = "También puedes publicar tu propio catálogo desde el Portal Proveedor."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Busca un insumo en Kálpe Market",
                goal = "Usa el buscador del mercado B2B para explorar proveedores verificados.",
                actionLabel = "Explorar Market",
                targetKey = "market_explorer_search_input"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.TEAM_AUDIT,
            moduleTitle = "Equipo, Roles y Auditoría",
            purposeSummary = "Códigos de acceso por empresa, roles personalizados, PIN del proyecto y bitácora restaurable.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Equipo, Roles y Auditoría",
                    title = "Administra accesos, permisos y respaldo",
                    whatItIsFor = "En Equipo generas códigos dentro de cada empresa; en Roles defines permisos por módulo; en Auditoría restauras eliminaciones.",
                    targetKey = "team_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Los roles personalizados pueden guardar datos en sus módulos permitidos."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Seguridad • Códigos QR y PIN",
                    title = "Invita a tu equipo y protege el proyecto",
                    whatItIsFor = "Escanea o comparte códigos por empresa, aprueba solicitudes y configura o restablece el PIN de administrador.",
                    targetKey = "team_scan_qr_button",
                    fallbackTargetKeys = listOf("create_custom_role_button", "audit_search_input"),
                    placementHint = TourPlacementHint.CONTENT_AREA,
                    actionHint = "Todas las eliminaciones críticas guardan respaldo en Auditoría."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisa Roles y Auditoría",
                goal = "Toca la pestaña Auditoría para verificar la bitácora y la opción de restaurar respaldos.",
                actionLabel = "Abrir Auditoría",
                targetKey = "team_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.WAREHOUSES_BATCHES,
            moduleTitle = "Almacenes, UOM y Lotes FEFO",
            purposeSummary = "Control multialmacén con compatibilidad química, conversión de unidades y rotación FEFO.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Almacenes y Lotes",
                    title = "Gestiona ubicaciones, lotes y traslados",
                    whatItIsFor = "Crea plantas, CEDIs o camiones móviles, consulta semáforos de vencimiento FEFO y realiza traslados atómicos.",
                    targetKey = "wh_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Solo lotes aprobados por QA pueden despacharse."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Configura tu primer almacén",
                goal = "Registra un almacén principal o consulta el conversor UOM para validar presentaciones.",
                actionLabel = "Ir a Almacenes",
                targetKey = "wh_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.MANUFACTURING,
            moduleTitle = "Manufactura BOM y Calidad QA",
            purposeSummary = "Fórmulas BOM, órdenes de producción con costeo real, dictámenes QA y Recall 360°.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • BOM, OP, QA y Recall",
                    title = "Controla el ciclo completo de planta",
                    whatItIsFor = "Define fórmulas con alerta de incompatibilidad química, ejecuta OPs vía FEFO y libera lotes con certificado COA.",
                    targetKey = "mfg_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Usa Recall 360° para rastrear cualquier lote de inicio a fin."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Crea o revisa una fórmula BOM",
                goal = "Abre Fórmulas BOM para calcular el costo teórico y validar seguridad química.",
                actionLabel = "Ver Fórmulas BOM",
                targetKey = "mfg_tabs_bar"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.DISTRIBUTION_DSD,
            moduleTitle = "Distribución y Preventa DSD",
            purposeSummary = "Listas de precios por canal, pedidos con control de crédito, cargas FEFO y liquidación inmutable.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Listas, Preventa, Cargas y Liquidación",
                    title = "Orquesta rutas comerciales y cuadre de caja",
                    whatItIsFor = "Gestiona escalas 12+1, consolida camiones verificando peso en kg y cierra cada ruta con liquidación bloqueada.",
                    targetKey = "dsd_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Las cargas en estado LIQUIDADA no pueden alterarse."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Consolida una carga DSD",
                goal = "Revisa las preventas confirmadas y arma una carga respetando capacidad en kg.",
                actionLabel = "Abrir Cargas",
                targetKey = "dsd_new_load_btn"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.RETURNABLES_ASSETS,
            moduleTitle = "Envases Retornables y Comodatos",
            purposeSummary = "Saldos enteros de botellones/gaveras/tambores y activos en comodato con meta mensual.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Envases y Comodatos",
                    title = "Controla garantías y cumplimiento en clientes",
                    whatItIsFor = "Registra entregas/retornos inmutables en Kardex de envases y audita equipos instalados con meta de compra.",
                    targetKey = "ret_tabs_bar",
                    placementHint = TourPlacementHint.TABS,
                    actionHint = "Los movimientos de envases no permiten edición ni borrado."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisa saldos de envases",
                goal = "Registra un movimiento entero de entrega o retorno y genera el estado de cuenta PDF.",
                actionLabel = "Registrar Movimiento",
                targetKey = "ret_new_movement_btn"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.POS_HORECA,
            moduleTitle = "POS Mostrador HoReCa",
            purposeSummary = "Caja rápida bimoneda USD/Bs, mesas/KDS, descuento automático de recetas BOM y Cierre Z.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Mostrador • Caja Rápida",
                    title = "Cobra en USD, Bs. y Pagos Mixtos",
                    whatItIsFor = "Abre tu turno de caja, escanea productos, aplica modificadores gastronómicos y emite tu comprobante térmico no fiscal.",
                    targetKey = "pos_product_search",
                    placementHint = TourPlacementHint.SEARCH_BAR,
                    actionHint = "Incluye cálculo automático de vuelto USD/Bs/Mixto y descuento FEFO o BOM."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Realiza un cobro rápido",
                goal = "Abre turno de caja, agrega un producto y ejecuta un cobro bimoneda.",
                actionLabel = "Cobrar",
                targetKey = "pos_open_checkout_button"
            )
        )
    )

    fun guideFor(destination: ErpDestination): ModuleTourGuide =
        allGuides.firstOrNull { it.destination == destination } ?: allGuides.first()

    fun guidesForRole(role: ErpUserRole, allowedDestinations: Set<ErpDestination>): List<ModuleTourGuide> {
        val allAllowed = allGuides.filter { it.destination in allowedDestinations }
        val coreDestinations = when (role) {
            ErpUserRole.GERENCIA -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.CATALOGS, ErpDestination.SALES,
                ErpDestination.PURCHASES, ErpDestination.FINANCE, ErpDestination.TEAM_AUDIT
            )
            ErpUserRole.ADMINISTRACION -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.FINANCE, ErpDestination.PURCHASES,
                ErpDestination.SALES, ErpDestination.CATALOGS
            )
            ErpUserRole.COMPRAS -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.PURCHASES, ErpDestination.CATALOGS,
                ErpDestination.MRP, ErpDestination.MARKET, ErpDestination.KARDEX
            )
            ErpUserRole.ALMACEN -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.DELIVERIES, ErpDestination.KARDEX,
                ErpDestination.EPP, ErpDestination.RECEPTION, ErpDestination.CATALOGS
            )
            ErpUserRole.MANTENIMIENTO -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.MACHINERY, ErpDestination.OPERATIONS,
                ErpDestination.NOTE_EDITOR
            )
            ErpUserRole.OPERACIONES -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.OPERATIONS, ErpDestination.TRANSPORT,
                ErpDestination.RECEPTION, ErpDestination.GROUP_LOANS
            )
            ErpUserRole.VENTAS -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.SALES, ErpDestination.CATALOGS,
                ErpDestination.NOTE_EDITOR
            )
            ErpUserRole.RRHH -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.HR_PAYROLL, ErpDestination.RECEPTION,
                ErpDestination.EPP, ErpDestination.GROUP_LOANS
            )
            ErpUserRole.TRANSPORTE -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.TRANSPORT, ErpDestination.RECEPTION,
                ErpDestination.DELIVERIES, ErpDestination.GROUP_LOANS
            )
            ErpUserRole.PRODUCCION -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.WAREHOUSES_BATCHES, ErpDestination.MANUFACTURING,
                ErpDestination.CATALOGS, ErpDestination.KARDEX
            )
            ErpUserRole.CALIDAD -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.MANUFACTURING, ErpDestination.WAREHOUSES_BATCHES,
                ErpDestination.CATALOGS, ErpDestination.KARDEX
            )
            ErpUserRole.CAJERO, ErpUserRole.MESERO -> listOf(
                ErpDestination.DASHBOARD, ErpDestination.POS_HORECA
            )
        }
        val coreOrdered = coreDestinations.mapNotNull { dest -> allAllowed.firstOrNull { it.destination == dest } }
        val rest = allAllowed.filter { it.destination !in coreDestinations }
        return coreOrdered + rest
    }
}
