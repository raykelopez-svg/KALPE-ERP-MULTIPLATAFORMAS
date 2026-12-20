package com.kalpe.app.ui.components

import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.viewmodel.ErpDestination

data class ModuleTourAreaStep(
    val areaBadge: String,
    val title: String,
    val whatItIsFor: String,
    val howToUseIt: List<String>,
    val targetKey: String = "", // e.g. "topbar_alerts_button", "company_selector_chip", etc.
    val actionHint: String = "Toca el elemento iluminado para interactuar."
)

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
            purposeSummary = "Vista ejecutiva con pendientes del día, indicadores y Asesor IA.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Barra Superior • Selector y Campana",
                    title = "Empresa activa, Alertas y Tasa BCV",
                    whatItIsFor = "Cambia de empresa al instante, consulta pendientes urgentes y revisa la tasa BCV oficial.",
                    howToUseIt = listOf(
                        "Toca la insignia de la empresa arriba para cambiar de empresa o gestionar el proyecto.",
                        "La campana muestra alertas reales del día (stock 0, Órdenes por aprobar, retenciones)."
                    ),
                    targetKey = "company_selector_chip",
                    actionHint = "Toca la insignia de empresa para abrir el selector rápido."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Bloque Superior • Pendientes y KPIs",
                    title = "Resumen Operativo e Indicadores",
                    whatItIsFor = "Resume lo más urgente del día y da acceso rápido a MRP, Entregas y Finanzas.",
                    howToUseIt = listOf(
                        "Toca cualquier pendiente en la tarjeta superior para saltar directo al módulo correspondiente."
                    ),
                    targetKey = "quick_mrp_button",
                    actionHint = "Usa los accesos rápidos para saltar aMRP o Finanzas."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Bloque Inferior • Asesor IA 3-en-1",
                    title = "Diagnóstico Estratégico con IA",
                    whatItIsFor = "Genera análisis ejecutivos o audita archivos PDF, Excel o fotos al instante.",
                    howToUseIt = listOf(
                        "Elige un enfoque (Integral, CEO, Energía o 5 Ideas) y escribe tu consulta."
                    ),
                    targetKey = "executive_ai_advisor_card",
                    actionHint = "Escribe una consulta estratégica al Asesor IA."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisar Alertas del Día",
                goal = "Abre el centro de alertas desde la campana superior y revisa un pendiente urgente.",
                actionLabel = "Abrir Alertas",
                targetKey = "topbar_alerts_button"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.CATALOGS,
            moduleTitle = "Catálogos, Empresas y Estructuras",
            purposeSummary = "Base maestra de productos, proveedores multi-correo, empresas con logo y clientes.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestaña • Productos y Empresas",
                    title = "Inventario por Rubro y Logo Cuadrado",
                    whatItIsFor = "Administra tu inventario clasificado y el branding oficial de cada empresa.",
                    howToUseIt = listOf(
                        "Sube un logo cuadrado (512×512 px) en Empresas para actualizar la app y todos los PDFs."
                    ),
                    targetKey = "catalog_products_tab",
                    actionHint = "Explora las pestañas de inventario y empresas."
                ),
                ModuleTourAreaStep(
                    areaBadge = "Pestaña • Proveedores y Estructuras",
                    title = "Proveedores y Múltiples Correos",
                    whatItIsFor = "Registra datos fiscales y hasta 10 correos por proveedor para pagos y retenciones.",
                    howToUseIt = listOf(
                        "Agrega los correos de administración para enviar comprobantes automáticamente."
                    ),
                    targetKey = "catalog_suppliers_tab",
                    actionHint = "Revisa la lista de proveedores."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Registrar o Verificar un Proveedor",
                goal = "Abre la pestaña de proveedores y comprueba que tenga sus correos corporativos registrados.",
                actionLabel = "Ir a Proveedores",
                targetKey = "catalog_suppliers_tab"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.SALES,
            moduleTitle = "Ventas y Licitaciones",
            purposeSummary = "Arma propuestas con todo tu catálogo y dispara facturación, compras y reclutamiento al ganar.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Botón • Nueva Oportunidad",
                    title = "Catálogo Completo y Modalidad",
                    whatItIsFor = "Cotiza Servicios Fijos, Especiales, Licitaciones o Venta Directa viendo todo el inventario.",
                    howToUseIt = listOf(
                        "Filtra por rubro y selecciona si es Venta Fija o Alquiler con vista previa PDF inmediata."
                    ),
                    targetKey = "sales_add_opportunity_fab",
                    actionHint = "Toca el botón flotante para crear una propuesta comercial."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Crear Cotización Comercial",
                goal = "Inicia una nueva oportunidad de venta y selecciona un cliente de la estructura.",
                actionLabel = "Crear Oportunidad",
                targetKey = "sales_add_opportunity_fab"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.PURCHASES,
            moduleTitle = "Compras y Cotizador",
            purposeSummary = "Compara proveedores, genera Órdenes de Compra (aprobadas por Gerencia) y registra variación.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestaña 1 • Órdenes y Aprobaciones",
                    title = "Aprobación Exclusiva de Gerencia",
                    whatItIsFor = "Centraliza órdenes pendientes, comparativa y carga de facturas de proveedores.",
                    howToUseIt = listOf(
                        "Solo Gerencia puede aprobar órdenes; al cargar factura puedes actualizar precios."
                    ),
                    targetKey = "purchases_tab_orders",
                    actionHint = "Revisa las órdenes de compra pendientes de aprobación."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisar Órdenes de Compra",
                goal = "Entra al módulo de compras para verificar el estado de las requisiciones.",
                actionLabel = "Ver Compras",
                targetKey = "purchases_tab_orders"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.FINANCE,
            moduleTitle = "Administración y Contabilidad",
            purposeSummary = "Ciclo de Cuentas por Pagar en 4 pasos, retenciones SENIAT y Libro Contable.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestaña • Cuentas por Pagar",
                    title = "Flujo de Facturas y Retenciones",
                    whatItIsFor = "Controla facturas desde la carga en Compras hasta el pago y retención SENIAT por correo.",
                    howToUseIt = listOf(
                        "Sigue las 4 etapas para liberar pagos en bolívares y enviar comprobantes fiscales."
                    ),
                    targetKey = "finance_tab_cxp",
                    actionHint = "Abre Cuentas por Pagar para gestionar facturas."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Gestionar Cuentas por Pagar",
                goal = "Consulta las facturas pendientes de pago y sus retenciones asociadas.",
                actionLabel = "Abrir CxP",
                targetKey = "finance_tab_cxp"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.DELIVERIES,
            moduleTitle = "Notas de Entrega y Retorno",
            purposeSummary = "Despachos de materiales, uniformes/EPP, retornos trazables y servicios especiales.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Botón • Nueva Nota",
                    title = "Despachos y Retornos con Kardex",
                    whatItIsFor = "Emite notas numeradas que descuentan inventario, generan ruta de transporte y aviso a Recepción.",
                    howToUseIt = listOf(
                        "Usa Nota de Retorno vinculada a la entrega original para reingresar stock exacto."
                    ),
                    targetKey = "delivery_add_fab",
                    actionHint = "Pulsa el botón para emitir una nota de entrega o retorno."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Emitir Nota de Despacho",
                goal = "Genera una nota de entrega para un cliente o estructura activa.",
                actionLabel = "Nueva Nota",
                targetKey = "delivery_add_fab"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.GROUP_LOANS,
            moduleTitle = "Préstamos y Solicitudes Grupo",
            purposeSummary = "Presta choferes, líderes o backups entre tus empresas e intercambia stock.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Personal y Stock Grupo",
                    title = "Colaboración Inter-Empresas",
                    whatItIsFor = "Permite que personal contratado en una empresa preste servicios en otra sin duplicar nómina.",
                    howToUseIt = listOf(
                        "Solicita insumos o personal temporal con aprobación instantánea."
                    ),
                    targetKey = "grouploans_tab_personnel",
                    actionHint = "Explora el préstamo de personal y pedidos de stock."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Solicitar Préstamo de Personal",
                goal = "Revisa el personal disponible para préstamo inter-empresas.",
                actionLabel = "Ver Préstamos",
                targetKey = "grouploans_tab_personnel"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.OPERATIONS,
            moduleTitle = "Operaciones y Limpieza",
            purposeSummary = "Cronogramas por líder y estructura, control de faltas/vacantes con Backups y asistencia.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestaña • Cronograma y Asistencia",
                    title = "Cobertura de Turnos y Vacantes",
                    whatItIsFor = "Organiza turnos de limpieza, cubre faltas con backups y exporta el recorrido en PDF.",
                    howToUseIt = listOf(
                        "Cambia entre supervisión, asistencia y cronograma de limpieza."
                    ),
                    targetKey = "ops_tab_cleaning",
                    actionHint = "Revisa el cronograma de limpieza y asistencia."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisar Asistencia Operativa",
                goal = "Entra al módulo de operaciones para verificar la asistencia y cobertura del día.",
                actionLabel = "Abrir Operaciones",
                targetKey = "ops_tab_cleaning"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.HR_PAYROLL,
            moduleTitle = "Nómina y Selección",
            purposeSummary = "Nómina integral venezolana y reclutamiento con pruebas médicas y tallas reales.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Nómina y Selección",
                    title = "Salarios, Bonos y Reclutamiento",
                    whatItIsFor = "Calcula salarios, prestaciones y evalúa aspirantes con tallas reales de uniformes.",
                    howToUseIt = listOf(
                        "Usa la pestaña de Selección para enviar solicitudes directo a Almacén."
                    ),
                    targetKey = "hr_tab_payroll",
                    actionHint = "Navega entre Nómina y Reclutamiento."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Calcular o Revisar Nómina",
                goal = "Consulta el recibo o la lista de candidatos en proceso de selección.",
                actionLabel = "Ver Nómina",
                targetKey = "hr_tab_payroll"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.RECEPTION,
            moduleTitle = "Recepción y Vigilancia",
            purposeSummary = "Control mensual de entradas, salidas, visitas, paquetes y validaciones de garita.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Control de Garita",
                    title = "Validación Física en Portería",
                    whatItIsFor = "Centraliza visitantes, paquetes y salidas notificadas desde Transporte o Almacén.",
                    howToUseIt = listOf(
                        "Filtra por flujo y valida cada movimiento tras verificar en garita."
                    ),
                    targetKey = "reception_add_fab",
                    actionHint = "Registra un visitante o valida un movimiento en garita."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Registrar Movimiento en Garita",
                goal = "Agrega una visita o paquete entrante en el módulo de recepción.",
                actionLabel = "Nuevo Registro",
                targetKey = "reception_add_fab"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.MACHINERY,
            moduleTitle = "Maquinarias y Cronograma",
            purposeSummary = "Flota de maquinarias, técnicos editables con días hábiles y símbolos B/N y Color.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Gestión de Técnicos y Cronograma",
                    title = "Calendario sin Fines de Semana Inadecuados",
                    whatItIsFor = "Configura días laborables por técnico y genera cronogramas mensuales con IA.",
                    howToUseIt = listOf(
                        "Usa los símbolos geométricos para distinguir el PDF a color y blanco y negro."
                    ),
                    targetKey = "machinery_screen",
                    actionHint = "Revisa el cronograma de maquinaria y técnicos."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisar Cronograma de Maquinaria",
                goal = "Verifica los mantenimientos y la disponibilidad de los técnicos en el calendario.",
                actionLabel = "Ver Maquinaria",
                targetKey = "machinery_screen"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.TRANSPORT,
            moduleTitle = "Transporte y Mapas",
            purposeSummary = "Asigna choferes (propios o del grupo) con navegación GPS y control de rutas.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Selector de Choferes y GPS",
                    title = "Rutas y Navegación en Vivo",
                    whatItIsFor = "Filtra choferes acreditados y abre la ruta optimizada con Google Maps.",
                    howToUseIt = listOf(
                        "Registra el despacho y lanza la navegación GPS para el conductor."
                    ),
                    targetKey = "transport_screen",
                    actionHint = "Abre el panel de rutas y choferes asignados."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Asignar Ruta de Transporte",
                goal = "Selecciona un chofer y revisa las direcciones de entrega en el mapa.",
                actionLabel = "Ver Transporte",
                targetKey = "transport_screen"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.EPP,
            moduleTitle = "EPP y Uniformes LOPCYMAT",
            purposeSummary = "Actas legales Art. 53 y 54, filtros anuales y trazabilidad de dotaciones.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Filtros y Actas Legales",
                    title = "Dotaciones por Trabajador y Estructura",
                    whatItIsFor = "Lleva control de uniformes nuevos o usados y genera Actas LOPCYMAT listas para firma.",
                    howToUseIt = listOf(
                        "Filtra por año o trabajador y exporta actas firmables."
                    ),
                    targetKey = "epp_screen",
                    actionHint = "Consulta el inventario y actas de entrega de EPP."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Consultar Dotación EPP",
                goal = "Revisa el historial de entrega de equipos de protección para un trabajador.",
                actionLabel = "Ver EPP",
                targetKey = "epp_screen"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.MRP,
            moduleTitle = "Proyección MRP",
            purposeSummary = "Calcula la demanda mensual de insumos según tus contratos y envíala a Compras.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Tabla de Demanda y Cobertura",
                    title = "Cálculo Automático de Insumos",
                    whatItIsFor = "Compara el stock actual contra la demanda de clientes para generar requisiciones.",
                    howToUseIt = listOf(
                        "Selecciona los faltantes y envíalos directo al cotizador de Compras."
                    ),
                    targetKey = "mrp_screen",
                    actionHint = "Calcula la proyección de demanda mensual."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Ejecutar Proyección MRP",
                goal = "Analiza los requerimientos de insumos y traslada los faltantes a Compras.",
                actionLabel = "Ver MRP",
                targetKey = "mrp_screen"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.KARDEX,
            moduleTitle = "Kardex de Almacén",
            purposeSummary = "Bitácora inmutable de entradas, salidas, retornos y traslados interempresa.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Historial Inmutable",
                    title = "Trazabilidad por Producto y Usuario",
                    whatItIsFor = "Registra cada movimiento de almacén con su responsable y stock resultante.",
                    howToUseIt = listOf(
                        "Filtra por SKU o tipo de movimiento para auditar existencias."
                    ),
                    targetKey = "kardex_screen",
                    actionHint = "Consulta la bitácora inmutable de movimientos."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Auditar Movimientos en Kardex",
                goal = "Revisa las últimas entradas y salidas registradas en el inventario.",
                actionLabel = "Ver Kardex",
                targetKey = "kardex_screen"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.NOTE_EDITOR,
            moduleTitle = "Centro de Notas y Plantillas PDF",
            purposeSummary = "Personaliza títulos, cláusulas legales y encabezados por empresa.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Editor de Plantillas",
                    title = "Redacción Corporativa para tus 10 Formatos",
                    whatItIsFor = "Define textos fijos para notas, órdenes, propuestas y nóminas en cada empresa.",
                    howToUseIt = listOf(
                        "Modifica los textos base y previsualiza los cambios en los PDFs oficiales."
                    ),
                    targetKey = "note_editor_screen",
                    actionHint = "Personaliza las plantillas de documentos."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Configurar Plantilla PDF",
                goal = "Edita el encabezado o cláusula de una nota de entrega corporativa.",
                actionLabel = "Ver Plantillas",
                targetKey = "note_editor_screen"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.MARKET,
            moduleTitle = "Kálpe Market B2B",
            purposeSummary = "Explora proveedores verificados, envía solicitudes RFQ y sincroniza pedidos B2B.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Directorio y Pedidos B2B",
                    title = "Conexión Directa con Proveedores",
                    whatItIsFor = "Explora proveedores, cotiza lotes y registra ingresos B2B en tu inventario.",
                    howToUseIt = listOf(
                        "Usa las pestañas para explorar el directorio y gestionar pedidos."
                    ),
                    targetKey = "market_screen",
                    actionHint = "Explora el mercado B2B de proveedores."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Explorar Proveedores B2B",
                goal = "Busca un producto o proveedor verificado dentro de Kálpe Market.",
                actionLabel = "Ver Market",
                targetKey = "market_screen"
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.TEAM_AUDIT,
            moduleTitle = "Equipo, Roles, PIN y Auditoría",
            purposeSummary = "Controla códigos QR, permisos por módulo, PIN de proyecto y bitácora de auditoría.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Códigos, Permisos y PIN",
                    title = "Seguridad RBAC y Respaldo",
                    whatItIsFor = "Genera códigos de invitación por rol, protege el proyecto con PIN y revisa eliminaciones con opción de restaurar.",
                    howToUseIt = listOf(
                        "El dueño puede cambiar permisos, restablecer PIN y auditar la bitácora."
                    ),
                    targetKey = "teamaudit_screen",
                    actionHint = "Gestiona el equipo y la seguridad del proyecto."
                )
            ),
            mission = ModuleTourMission(
                title = "Misión: Revisar Bitácora de Auditoría",
                goal = "Abre el historial de auditoría para comprobar las acciones recientes del equipo.",
                actionLabel = "Ver Auditoría",
                targetKey = "teamaudit_screen"
            )
        )
    )

    fun guideFor(destination: ErpDestination): ModuleTourGuide =
        allGuides.firstOrNull { it.destination == destination } ?: allGuides.first()

    fun guidesForRole(role: ErpUserRole, allowedDestinations: Set<ErpDestination>): List<ModuleTourGuide> {
        val allAllowed = allGuides.filter { it.destination in allowedDestinations }
        // Prioritize core modules based on role
        val coreDestinations = when (role) {
            ErpUserRole.GERENCIA -> listOf(ErpDestination.DASHBOARD, ErpDestination.TEAM_AUDIT, ErpDestination.PURCHASES, ErpDestination.FINANCE, ErpDestination.SALES)
            ErpUserRole.ADMINISTRACION -> listOf(ErpDestination.FINANCE, ErpDestination.PURCHASES, ErpDestination.SALES, ErpDestination.DASHBOARD)
            ErpUserRole.COMPRAS -> listOf(ErpDestination.PURCHASES, ErpDestination.CATALOGS, ErpDestination.MRP, ErpDestination.KARDEX)
            ErpUserRole.ALMACEN -> listOf(ErpDestination.DELIVERIES, ErpDestination.KARDEX, ErpDestination.EPP, ErpDestination.RECEPTION)
            ErpUserRole.MANTENIMIENTO -> listOf(ErpDestination.MACHINERY, ErpDestination.OPERATIONS, ErpDestination.NOTE_EDITOR)
            ErpUserRole.OPERACIONES -> listOf(ErpDestination.OPERATIONS, ErpDestination.TRANSPORT, ErpDestination.RECEPTION)
            ErpUserRole.VENTAS -> listOf(ErpDestination.SALES, ErpDestination.CATALOGS, ErpDestination.MARKET)
            ErpUserRole.RRHH -> listOf(ErpDestination.HR_PAYROLL, ErpDestination.RECEPTION, ErpDestination.EPP)
            ErpUserRole.TRANSPORTE -> listOf(ErpDestination.TRANSPORT, ErpDestination.RECEPTION, ErpDestination.DELIVERIES)
            else -> listOf(ErpDestination.DASHBOARD)
        }
        val core = allAllowed.filter { it.destination in coreDestinations }
        val rest = allAllowed.filter { it.destination !in coreDestinations }
        return core + rest
    }
}
