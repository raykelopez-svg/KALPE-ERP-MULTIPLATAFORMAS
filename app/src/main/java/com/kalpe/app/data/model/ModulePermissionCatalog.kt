package com.kalpe.app.data.model

import java.util.Locale

/**
 * Describes a single real operation belonging to an ERP module.
 * - If [configurableAction] is non-null, custom roles can toggle it explicitly via CustomRoleDefinition.
 * - [isGrantedFor] mirrors the real authorization enforced in ViewModel and Firestore rules.
 */
data class ModuleOperationSpec(
    val id: String,
    val label: String,
    val detail: String,
    val configurableAction: ErpActionPermission? = null,
    val isGrantedFor: (roleCode: String, isOwnerOrGerencia: Boolean, moduleEnabled: Boolean, customDef: CustomRoleDefinition?) -> Boolean
)

data class ModulePermissionGroup(
    val module: ErpModuleKey,
    val operations: List<ModuleOperationSpec>
)

/**
 * Unified 21-module permission catalog matching Kálpe's real Firestore rules and role capabilities 1:1.
 * Every operation lives directly under the module it belongs to — no disconnected flat lists.
 */
object ModulePermissionCatalog {

    private fun roleIn(roleCode: String, vararg allowed: String): Boolean =
        roleCode.trim().uppercase(Locale.ROOT) in allowed

    private fun builtInAction(
        roleCode: String,
        isOwnerOrGerencia: Boolean,
        customDef: CustomRoleDefinition?,
        action: ErpActionPermission
    ): Boolean {
        if (isOwnerOrGerencia) return true
        if (customDef != null) return customDef.hasAction(action)
        return ErpUserRole.entries
            .firstOrNull { it.code.equals(roleCode, ignoreCase = true) }
            ?.hasAction(action) ?: false
    }

    private fun op(
        id: String,
        label: String,
        detail: String,
        action: ErpActionPermission? = null,
        eval: (roleCode: String, isOwnerOrGerencia: Boolean, moduleEnabled: Boolean, customDef: CustomRoleDefinition?) -> Boolean
    ) = ModuleOperationSpec(id, label, detail, action, eval)

    private fun moduleOp(
        id: String,
        label: String,
        detail: String,
        vararg builtInRoles: String
    ) = op(id, label, detail) { role, isOwner, modEnabled, custom ->
        isOwner || (modEnabled && (custom != null || roleIn(role, *builtInRoles)))
    }

    private fun strictRoleOp(
        id: String,
        label: String,
        detail: String,
        vararg allowedRoles: String
    ) = op(id, label, detail) { role, isOwner, _, _ ->
        isOwner || roleIn(role, *allowedRoles)
    }

    val allGroups: List<ModulePermissionGroup> by lazy {
        listOf(
            ModulePermissionGroup(
                module = ErpModuleKey.DASHBOARD,
                operations = listOf(
                    op("dash_view", "Ver indicadores y alertas ejecutivas", "Acceso base al resumen del proyecto.") { _, _, _, _ -> true },
                    op("dash_export", "Exportar documentos PDF y reportes", "Genera reportes PDF y hojas de cálculo.", ErpActionPermission.EXPORT_DATA) { r, o, m, c ->
                        o || (m && builtInAction(r, o, c, ErpActionPermission.EXPORT_DATA))
                    }
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.PURCHASES,
                operations = listOf(
                    op("pur_quote", "Crear y enviar cotizaciones / OC", "Arma borradores multi-proveedor y solicitudes.", ErpActionPermission.MANAGE_QUOTES) { r, o, m, c ->
                        o || (m && builtInAction(r, o, c, ErpActionPermission.MANAGE_QUOTES))
                    },
                    op("pur_approve", "Aprobar, rechazar o editar OC", "Autoriza compras y cotizaciones en revisión.", ErpActionPermission.APPROVE_PURCHASES) { r, o, m, c ->
                        o || (m && builtInAction(r, o, c, ErpActionPermission.APPROVE_PURCHASES))
                    },
                    op("pur_pay", "Registrar pagos y reintegros en OC", "Habilitado para Gerencia, Administración y Compras.") { r, o, m, c ->
                        o || (m && (roleIn(r, "ADMINISTRACION", "COMPRAS") || c?.canPayInvoices == true))
                    },
                    op("pur_delete", "Eliminar órdenes de compra", "Gerencia elimina cualquier estado; Admin solo pendientes.") { r, o, m, c ->
                        o || (m && (c?.canApprovePurchases == true || roleIn(r, "ADMINISTRACION")))
                    },
                    strictRoleOp("pur_market", "Gestionar conexiones Kálpe Market B2B", "Envío y seguimiento de órdenes a proveedores.", "GERENCIA", "ADMINISTRACION", "COMPRAS")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.FINANCE,
                operations = listOf(
                    moduleOp("fin_view", "Consultar facturas, balances y vencimientos", "Visualización de Cuentas por Pagar y Cobrar.", "GERENCIA", "ADMINISTRACION"),
                    op("fin_pay", "Pagar facturas CxP y retenciones", "Registra abonos y comprobantes en Tesorería.", ErpActionPermission.PAY_INVOICES) { r, o, m, c ->
                        o || (m && builtInAction(r, o, c, ErpActionPermission.PAY_INVOICES))
                    },
                    moduleOp("fin_accounting", "Registrar asientos contables", "Libro diario y movimientos financieros.", "GERENCIA", "ADMINISTRACION"),
                    moduleOp("fin_client_inv", "Emitir facturación a clientes", "Facturas de venta y cobros.", "GERENCIA", "ADMINISTRACION", "VENTAS"),
                    moduleOp("fin_assets", "Gestionar activos fijos y vehículos", "Control patrimonial de la empresa.", "GERENCIA", "ADMINISTRACION"),
                    strictRoleOp("fin_delete", "Eliminar facturas o asientos contables", "Exclusivo de Gerencia y Administración.", "GERENCIA", "ADMINISTRACION"),
                    strictRoleOp("fin_credit", "Anular bloqueo de crédito de clientes", "Sobrescribe límite crediticio.", "GERENCIA", "ADMINISTRACION")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.INVENTORY,
                operations = listOf(
                    moduleOp("inv_view", "Consultar existencias y Kardex", "Consulta en tiempo real de stock por SKU.", "GERENCIA", "ADMINISTRACION", "ALMACEN", "COMPRAS", "PRODUCCION", "CALIDAD"),
                    op("inv_receive", "Recibir mercancía de OC al Kardex", "Ingresa compras aprobadas y actualiza costo promedio.", ErpActionPermission.RECEIVE_PURCHASES) { r, o, m, c ->
                        o || (m && builtInAction(r, o, c, ErpActionPermission.RECEIVE_PURCHASES))
                    },
                    moduleOp("inv_adjust", "Registrar ajustes de inventario", "Entradas/salidas positivas o negativas.", "GERENCIA", "ADMINISTRACION", "ALMACEN", "PRODUCCION", "CALIDAD")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.WAREHOUSES_BATCHES,
                operations = listOf(
                    moduleOp("wh_manage", "Gestionar almacenes, lotes FEFO y UOM", "Control de vencimientos y ubicaciones.", "GERENCIA", "ADMINISTRACION", "ALMACEN", "COMPRAS", "PRODUCCION", "CALIDAD"),
                    moduleOp("wh_transfer", "Registrar traslados entre almacenes", "Movimientos internos trazables en Kardex.", "GERENCIA", "ADMINISTRACION", "ALMACEN", "PRODUCCION")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.NOTES,
                operations = listOf(
                    moduleOp("note_emit", "Emitir notas de entrega y retorno", "Despacho a sedes clientes y devoluciones.", "GERENCIA", "ADMINISTRACION", "ALMACEN", "OPERACIONES", "TRANSPORTE"),
                    op("note_void", "Anular notas y revertir Kardex", "Revierte el stock descontado de notas emitidas.", ErpActionPermission.VOID_NOTES) { r, o, m, c ->
                        o || (m && builtInAction(r, o, c, ErpActionPermission.VOID_NOTES))
                    },
                    op("note_delete", "Eliminar notas definitivamente", "Exclusivo de Gerencia o Propietario.") { _, o, _, c ->
                        o || c?.canVoidNotes == true
                    }
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.NOTE_EDITOR,
                operations = listOf(
                    moduleOp("pdf_generate", "Generar e imprimir PDFs oficiales", "Notas, órdenes de compra y cronogramas.", "GERENCIA", "ADMINISTRACION", "COMPRAS", "ALMACEN", "MANTENIMIENTO", "VENTAS"),
                    moduleOp("pdf_templates", "Editar plantillas maestras de documentos", "Encabezados, pies y textos legales.", "GERENCIA", "ADMINISTRACION")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.EPP,
                operations = listOf(
                    moduleOp("epp_deliver", "Registrar dotaciones EPP y uniformes", "Entregas por trabajador, talla y frecuencia.", "GERENCIA", "ADMINISTRACION", "ALMACEN", "OPERACIONES", "RRHH")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.CATALOGS,
                operations = listOf(
                    moduleOp("cat_view", "Consultar productos, proveedores y clientes", "Lectura del directorio maestro.", "GERENCIA", "ADMINISTRACION", "COMPRAS", "ALMACEN", "VENTAS", "PRODUCCION", "CALIDAD"),
                    op("cat_edit", "Editar catálogos, precios y activos", "Crea y actualiza SKUs, precios y sedes.", ErpActionPermission.MANAGE_CATALOGS) { r, o, m, c ->
                        o || (m && builtInAction(r, o, c, ErpActionPermission.MANAGE_CATALOGS))
                    },
                    strictRoleOp("cat_delete", "Eliminar productos, proveedores o clientes", "Exclusivo de Gerencia y Administración.", "GERENCIA", "ADMINISTRACION")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.MACHINERY,
                operations = listOf(
                    moduleOp("maq_view", "Consultar flota y cronograma técnico", "Ubicación y estado de maquinarias.", "GERENCIA", "ADMINISTRACION", "MANTENIMIENTO", "OPERACIONES", "PRODUCCION"),
                    op("maq_manage", "Gestionar mantenimiento, traslados y técnicos", "Programa servicios, retiros y ejecución técnica.", ErpActionPermission.MANAGE_MAINTENANCE) { r, o, m, c ->
                        o || (m && builtInAction(r, o, c, ErpActionPermission.MANAGE_MAINTENANCE))
                    },
                    strictRoleOp("maq_delete", "Eliminar maquinarias o técnicos", "Gerencia, Administración y Mantenimiento.", "GERENCIA", "ADMINISTRACION", "MANTENIMIENTO")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.TRANSPORT,
                operations = listOf(
                    moduleOp("tr_trips", "Gestionar rutas, viajes y entregas en mapa", "Seguimiento GPS de salidas y llegadas.", "GERENCIA", "ADMINISTRACION", "COMPRAS", "ALMACEN", "OPERACIONES", "TRANSPORTE"),
                    moduleOp("tr_vehicles", "Administrar vehículos y flota", "Registro de unidades de transporte.", "GERENCIA", "ADMINISTRACION", "OPERACIONES", "TRANSPORTE"),
                    moduleOp("tr_delete", "Eliminar viajes registrados", "Limpieza de viajes anulados o erróneos.", "GERENCIA", "ADMINISTRACION", "OPERACIONES", "TRANSPORTE")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.OPERATIONS,
                operations = listOf(
                    moduleOp("ops_reports", "Registrar reportes, asistencia e incidencias", "Control operativo diario en sedes.", "GERENCIA", "ADMINISTRACION", "OPERACIONES", "MANTENIMIENTO", "RRHH"),
                    moduleOp("ops_edit", "Editar o eliminar registros operativos", "Supervisión y corrección de reportes.", "GERENCIA", "ADMINISTRACION", "OPERACIONES"),
                    strictRoleOp("ops_leaders", "Asignar líderes de proyecto en sedes", "Responsables operativos por cliente.", "GERENCIA", "ADMINISTRACION")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.HR_PAYROLL,
                operations = listOf(
                    moduleOp("hr_payroll", "Gestionar nómina y expedientes", "Cálculos, pagos y datos de trabajadores.", "GERENCIA", "ADMINISTRACION", "RRHH"),
                    moduleOp("hr_ssl", "Gestionar seguridad laboral SSL / LOPCYMAT", "Inspecciones y prevención en campo.", "GERENCIA", "ADMINISTRACION", "RRHH", "OPERACIONES"),
                    moduleOp("hr_candidates", "Gestionar reclutamiento y candidatos", "Selección e ingreso de personal.", "GERENCIA", "ADMINISTRACION", "RRHH"),
                    strictRoleOp("hr_delete", "Eliminar trabajadores del sistema", "Exclusivo de Gerencia y Administración.", "GERENCIA", "ADMINISTRACION")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.RECEPTION,
                operations = listOf(
                    moduleOp("rec_log", "Registrar visitantes, encomiendas y acceso", "Bitácora de portería y vigilancia.", "GERENCIA", "ADMINISTRACION", "ALMACEN", "OPERACIONES", "RRHH", "TRANSPORTE"),
                    moduleOp("rec_delete", "Eliminar registros de recepción", "Depuración autorizada de bitácora.", "GERENCIA", "ADMINISTRACION", "OPERACIONES", "RRHH")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.SALES,
                operations = listOf(
                    op("sal_manage", "Gestionar ventas, embudo y licitaciones", "Propuestas comerciales y cotizaciones a clientes.", ErpActionPermission.MANAGE_SALES) { r, o, m, c ->
                        o || (m && builtInAction(r, o, c, ErpActionPermission.MANAGE_SALES))
                    },
                    moduleOp("sal_rfq", "Solicitar cotizaciones internas a Compras", "Envío de requerimientos para licitaciones.", "GERENCIA", "ADMINISTRACION", "VENTAS", "COMPRAS")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.GROUP_LOANS,
                operations = listOf(
                    moduleOp("gl_loans", "Gestionar préstamos de personal y grupo", "Movimientos entre empresas del grupo.", "GERENCIA", "ADMINISTRACION", "ALMACEN", "OPERACIONES", "RRHH", "TRANSPORTE"),
                    moduleOp("gl_delete", "Eliminar préstamos o traspasos de grupo", "Depuración autorizada.", "GERENCIA", "ADMINISTRACION", "RRHH")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.MANUFACTURING,
                operations = listOf(
                    moduleOp("mfg_bom", "Gestionar fórmulas BOM y órdenes de producción", "Consumo FEFO y control de mermas.", "GERENCIA", "ADMINISTRACION", "PRODUCCION", "CALIDAD"),
                    moduleOp("mfg_qa", "Inspeccionar lotes, liberación/cuarentena QA y COA", "Aseguramiento de calidad y trazabilidad Recall.", "GERENCIA", "ADMINISTRACION", "CALIDAD")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.DISTRIBUTION_DSD,
                operations = listOf(
                    moduleOp("dsd_routes", "Gestionar preventa, despachos y liquidación DSD", "Rutas de distribución y cierre diario.", "GERENCIA", "ADMINISTRACION", "ALMACEN", "VENTAS", "TRANSPORTE")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.RETURNABLES_ASSETS,
                operations = listOf(
                    moduleOp("ret_assets", "Registrar envases retornables y comodatos", "Saldos, préstamos y retornos de activos.", "GERENCIA", "ADMINISTRACION", "ALMACEN", "MANTENIMIENTO", "VENTAS", "TRANSPORTE")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.POS_HORECA,
                operations = listOf(
                    moduleOp("pos_cash", "Apertura y Cierre Z de caja bimoneda", "Cobro en mostrador USD/Bs.", "GERENCIA", "ADMINISTRACION", "CAJERO"),
                    moduleOp("pos_tables", "Toma de pedidos en mesa y comandas KDS", "Atención de salón sin acceso financiero.", "GERENCIA", "ADMINISTRACION", "VENTAS", "CAJERO", "MESERO"),
                    moduleOp("pos_stock", "Descuento automático de stock por venta POS", "Salida de inventario/recetas al facturar.", "GERENCIA", "ADMINISTRACION", "CAJERO")
                )
            ),
            ModulePermissionGroup(
                module = ErpModuleKey.TEAM_AUDIT,
                operations = listOf(
                    moduleOp("aud_view", "Consultar registro de auditoría", "Trazabilidad de acciones por usuario.", "GERENCIA", "ADMINISTRACION"),
                    moduleOp("aud_restore", "Restaurar respaldos eliminados", "Recuperación desde snapshots de auditoría.", "GERENCIA", "ADMINISTRACION"),
                    strictRoleOp("aud_team", "Gestionar equipo, invitaciones, roles y claves", "Exclusivo de Propietario y Gerencia.", "GERENCIA")
                )
            )
        )
    }

    fun groupFor(module: ErpModuleKey): ModulePermissionGroup =
        allGroups.firstOrNull { it.module == module } ?: ModulePermissionGroup(module, emptyList())

    fun totalOperationsCount(visibleModules: List<ErpModuleKey>): Int =
        visibleModules.sumOf { groupFor(it).operations.size }

    fun coreModuleCodesForRole(roleCode: String, customDef: CustomRoleDefinition?): Set<String> {
        val clean = roleCode.trim().uppercase(Locale.ROOT)
        if (clean == ErpUserRole.GERENCIA.code) return ErpModuleKey.entries.map { it.code }.toSet()
        if (customDef != null) return (customDef.allowedModules + ErpModuleKey.DASHBOARD.code).toSet()
        val builtIn = ErpUserRole.entries.firstOrNull { it.code.equals(clean, ignoreCase = true) }
        return builtIn?.defaultModuleCodes()?.toSet() ?: setOf(ErpModuleKey.DASHBOARD.code)
    }

    fun isCoreOrEnabledForRole(
        roleCode: String,
        module: ErpModuleKey,
        enabledModuleCodes: Set<String>,
        customDef: CustomRoleDefinition?
    ): Boolean {
        if (module == ErpModuleKey.DASHBOARD) return true
        if (module.code in enabledModuleCodes) return true
        return module.code in coreModuleCodesForRole(roleCode, customDef)
    }

    fun actionPermissionsForModule(module: ErpModuleKey): List<ErpActionPermission> =
        groupFor(module).operations.mapNotNull { it.configurableAction }.distinct()
}
