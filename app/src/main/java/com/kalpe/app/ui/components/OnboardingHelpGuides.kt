package com.kalpe.app.ui.components

import com.kalpe.app.viewmodel.ErpDestination

data class OnboardingSpotlightStep(
    val badge: String,
    val title: String,
    val description: String,
    val proTip: String,
    val targetKey: String,
    val fallbackTargetKeys: List<String> = emptyList(),
    val preferTopCard: Boolean = false
) {
    fun allTargetKeys(): List<String> = buildList {
        if (targetKey.isNotBlank()) add(targetKey)
        addAll(fallbackTargetKeys.filter { it.isNotBlank() })
    }
}

data class OnboardingHelpTip(
    val category: String,
    val title: String,
    val body: String,
    val actionLabel: String? = null,
    val actionId: String? = null
)

data class ErpQuickPlaybook(
    val id: String,
    val badge: String,
    val title: String,
    val summary: String,
    val steps: List<String>,
    val targetDestination: ErpDestination,
    val searchKeywords: List<String>
)

data class TourMasteryRank(
    val title: String,
    val subtitle: String,
    val percent: Int
)

/**
 * Curated Spanish onboarding tours, practical advice, creation tips,
 * and quick-solve ERP playbooks covering the full Kálpe user journey:
 * Sign-In -> Project Creation & Hub -> All 18 ERP Modules.
 */
object OnboardingHelpGuides {

    const val ACTION_CREATE_PROJECT = "create_project"
    const val ACTION_JOIN_CODE = "join_code"
    const val ACTION_SCAN_QR = "scan_qr"
    const val ACTION_OPEN_VENDOR_PORTAL = "open_vendor_portal"
    const val ACTION_CREATE_DEMO = "create_demo"

    val authSteps: List<OnboardingSpotlightStep> = listOf(
        OnboardingSpotlightStep(
            badge = "Acceso Único • Cuenta Google",
            title = "Inicia sesión en 1 toque con Google",
            description = "Tu cuenta de Google funciona como llave segura en la nube. No necesitas memorizar otra contraseña para empezar.",
            proTip = "Consejo: Usa el mismo correo en tu teléfono o tablet para mantener todos tus proyectos sincronizados al instante.",
            targetKey = "auth_google_button",
            preferTopCard = true
        ),
        OnboardingSpotlightStep(
            badge = "Qué Incluye • Suite Multiempresa",
            title = "Un ERP completo + Mercado B2B",
            description = "Al entrar podrás crear tus propios proyectos con varias empresas, unirte a un equipo existente por código/QR o abrir tu Portal de Proveedor gratuito.",
            proTip = "Consejo: Si eres colaborador o empleado, primero inicia con tu Google aquí y en la siguiente pantalla ingresa el código o QR que te dé Gerencia.",
            targetKey = "auth_capabilities_grid",
            preferTopCard = true
        ),
        OnboardingSpotlightStep(
            badge = "Privacidad y Respaldo • Nube Cifrada",
            title = "Tus datos nunca se pierden",
            description = "Cada proyecto vive aislado y respaldado en Firebase en tiempo real. Aunque cambies de equipo o reinstales la app, tu empresa sigue intacta.",
            proTip = "Consejo: Puedes administrar la privacidad y eliminación de tu cuenta en cualquier momento desde el panel de proyectos.",
            targetKey = "auth_security_footer",
            preferTopCard = true
        )
    )

    val authTips: List<OnboardingHelpTip> = listOf(
        OnboardingHelpTip(
            category = "Propietario",
            title = "¿Vas a crear tu propia empresa o grupo?",
            body = "Pulsa 'Continuar con Google'. En la siguiente pantalla toca 'Nuevo Espacio', coloca el nombre de tu organización y listo: entrarás como Gerencia General con control total."
        ),
        OnboardingHelpTip(
            category = "Equipo",
            title = "¿Te invitaron a trabajar en una empresa?",
            body = "Inicia sesión con tu cuenta Google aquí. Luego toca 'Código' o 'Escanear QR' en la pantalla de espacios. Gerencia aprobará tu solicitud y te entregará tu usuario y clave interna."
        ),
        OnboardingHelpTip(
            category = "Proveedor B2B",
            title = "¿Solo quieres vender a empresas en Kálpe Market?",
            body = "También entras con tu Google y eliges 'Kálpe Market — Proveedores'. Puedes publicar tu catálogo, recibir licitaciones y vender gratis sin configurar un ERP."
        ),
        OnboardingHelpTip(
            category = "Seguridad",
            title = "¿Puedo tener varios proyectos con un solo correo?",
            body = "Sí. Una sola cuenta Google puede administrar múltiples proyectos independientes y, al mismo tiempo, participar como colaborador en proyectos de otros dueños."
        )
    )

    val projectSelectorSteps: List<OnboardingSpotlightStep> = listOf(
        OnboardingSpotlightStep(
            badge = "Paso 1 • Crear tu Organización",
            title = "Crea un Nuevo Espacio Corporativo",
            description = "Aquí creas tu proyecto desde cero. Un proyecto es como un grupo o holding: nace con tu primera empresa lista y luego puedes agregar más empresas dentro.",
            proTip = "Consejo: Solo necesitas el nombre del proyecto para empezar; la Razón Social, Alias y RIF los puedes completar ahora o editar después en Catálogos.",
            targetKey = "selector_create_project_btn",
            preferTopCard = false
        ),
        OnboardingSpotlightStep(
            badge = "Paso 2 • Unirte a un Equipo",
            title = "Entra con Código de Invitación o QR",
            description = "Si tu empresa ya usa Kálpe, toca 'Código' o 'Escanear QR' para enviar tu solicitud directa a Gerencia y recibir tu rol asignado.",
            proTip = "Consejo: Las invitaciones ahora se generan dentro de cada empresa para que entres automáticamente a la sede correcta.",
            targetKey = "selector_join_code_btn",
            fallbackTargetKeys = listOf("selector_join_qr_btn"),
            preferTopCard = false
        ),
        OnboardingSpotlightStep(
            badge = "Paso 3 • Kálpe Market B2B",
            title = "Tu Portal de Proveedor Gratuito",
            description = "Si vendes insumos, uniformes, maquinaria o servicios, abre este portal para publicar tus productos y recibir solicitudes de compra de otras empresas.",
            proTip = "Consejo: No interfiere con tu ERP interno y puedes manejar varios perfiles comerciales desde aquí.",
            targetKey = "selector_vendor_portal_card",
            preferTopCard = false
        ),
        OnboardingSpotlightStep(
            badge = "Paso 4 • Tus Proyectos y PIN",
            title = "Ingresa o Administra con PIN de Seguridad",
            description = "Aquí ves tus espacios sincronizados en la nube. Toca 'Ingresar' para trabajar o 'Administrar' para proteger con PIN (4 a 6 dígitos), renombrar o borrar el proyecto.",
            proTip = "Consejo: Si olvidas el PIN, como propietario autenticado con Google siempre podrás restablecerlo desde el botón '¿Olvidaste tu PIN?'.",
            targetKey = "selector_first_project_card",
            fallbackTargetKeys = listOf("selector_empty_state_card", "selector_projects_header"),
            preferTopCard = true
        ),
        OnboardingSpotlightStep(
            badge = "Paso 5 • Sincronización y Privacidad",
            title = "Refresca desde la nube cuando necesites",
            description = "Usa el botón de actualizar arriba a la derecha si acabas de ser aprobado en una empresa o creaste un espacio desde otro dispositivo.",
            proTip = "Consejo: Si aún no tienes proyectos, puedes tocar 'Explorar con Datos de Ejemplo' para probar todo sin miedo a dañar datos reales.",
            targetKey = "selector_refresh_btn",
            fallbackTargetKeys = listOf("selector_legal_privacy_btn"),
            preferTopCard = false
        )
    )

    val projectSelectorTips: List<OnboardingHelpTip> = listOf(
        OnboardingHelpTip(
            category = "Crear Proyecto",
            title = "¿Qué diferencia hay entre Proyecto y Empresa?",
            body = "El Proyecto (Espacio Corporativo) es tu contenedor principal donde invitas a tu equipo. Dentro de un mismo proyecto puedes tener 1 o varias Empresas (ej. Servicios C.A., Logística C.A.), cada una con su propio RIF, logo, Kardex y facturación, pero pudiendo prestarse personal o insumos.",
            actionLabel = "Crear Nuevo Espacio ahora",
            actionId = ACTION_CREATE_PROJECT
        ),
        OnboardingHelpTip(
            category = "Datos al Crear",
            title = "¿Cómo llenar Razón Social, Alias y RIF?",
            body = "• Nombre del Proyecto: nombre de tu grupo o negocio (ej. Grupo Horizonte).\n• Razón Social: nombre legal que saldrá en PDFs y facturas.\n• Alias: sigla corta de 3 a 8 letras (ej. HRZ) usada en correlativos de Notas de Entrega.\n• RIF: formato fiscal (ej. J-12345678-9) para retenciones SENIAT y comprobantes."
        ),
        OnboardingHelpTip(
            category = "Invitaciones",
            title = "¿Cómo entrar si ya me dieron un código o QR?",
            body = "Toca 'Código' o 'Escanear QR'. Tu correo Google se enviará a Gerencia; apenas te aprueben, verás la tarjeta en verde y podrás tocar 'Ingresar c/ Clave' con el usuario y clave que te entreguen.",
            actionLabel = "Ingresar código de invitación",
            actionId = ACTION_JOIN_CODE
        ),
        OnboardingHelpTip(
            category = "Seguridad PIN",
            title = "¿Para qué sirve el botón Administrar y el PIN?",
            body = "Protege cambios sensibles del proyecto (cambiar nombre, descripción o eliminar el espacio) con un PIN numérico de 4 a 6 dígitos. Solo el dueño puede administrarlo y restablecer el PIN en caso de olvido."
        ),
        OnboardingHelpTip(
            category = "Prueba Segura",
            title = "¿Quieres practicar antes de cargar tus datos reales?",
            body = "Crea un entorno con Datos de Ejemplo para recorrer inventario, ventas, compras, nómina, transporte y PDFs ya llenos. Luego podrás borrarlo cuando quieras.",
            actionLabel = "Explorar con Datos de Ejemplo",
            actionId = ACTION_CREATE_DEMO
        )
    )

    val createProjectInlineTips: List<String> = listOf(
        "Un Proyecto puede alojar varias empresas del mismo grupo con inventarios separados y préstamos entre ellas.",
        "El Alias corto (ej. KLP o HORIZONTE) se usa automáticamente en los códigos de Notas de Entrega y Cotizaciones.",
        "Si aún no tienes el RIF o la Razón Social a mano, déjalos en blanco: crearemos una empresa base editable en Catálogos."
    )

    val erpPlaybooks: List<ErpQuickPlaybook> = listOf(
        ErpQuickPlaybook(
            id = "playbook_first_5_min",
            badge = "Inicio Rápido • 5 min",
            title = "Configura tu empresa por primera vez",
            summary = "Sube tu logo, registra tus primeros productos, proveedores y clientes para dejar todo listo.",
            steps = listOf(
                "1. Abre Catálogos → Empresas para cargar tu logo cuadrado y RIF.",
                "2. Registra o importa por Excel tu inventario inicial y cartera de Proveedores.",
                "3. Agrega tus Clientes/Sedes con sus contactos y correos corporativos."
            ),
            targetDestination = ErpDestination.CATALOGS,
            searchKeywords = listOf("empezar", "inicio", "logo", "empresa", "catalogo", "proveedor", "cliente", "excel")
        ),
        ErpQuickPlaybook(
            id = "playbook_sales_to_ops",
            badge = "Flujo Comercial",
            title = "De Oferta Ganada a Factura, Compras y Personal",
            summary = "Conecta Ventas con toda la operación sin volver a transcribir datos.",
            steps = listOf(
                "1. Crea la propuesta en Ventas eligiendo cliente y productos (incluso en stock 0).",
                "2. Al marcarla como Ganada, envía los ítems faltantes directo a Compras.",
                "3. Dispara la facturación en Finanzas o solicita el personal a Selección."
            ),
            targetDestination = ErpDestination.SALES,
            searchKeywords = listOf("venta", "oferta", "licitacion", "propuesta", "ganada", "cliente", "cotizacion")
        ),
        ErpQuickPlaybook(
            id = "playbook_purchase_kardex_pay",
            badge = "Abastecimiento y Pago",
            title = "Ciclo completo: MRP → Compras → Kardex → Finanzas",
            summary = "Compra al mejor precio con retención SENIAT y actualiza tu almacén automáticamente.",
            steps = listOf(
                "1. Detecta faltantes en MRP y envíalos al Cotizador de Compras.",
                "2. Aprueba la orden con Gerencia y recibe la factura: el stock sube solo al Kardex.",
                "3. Emite retención SENIAT y registra el pago en Finanzas (CxP)."
            ),
            targetDestination = ErpDestination.PURCHASES,
            searchKeywords = listOf("compra", "cotizador", "mrp", "factura", "seniat", "retencion", "pago", "cxp", "kardex")
        ),
        ErpQuickPlaybook(
            id = "playbook_dispatch_transport_reception",
            badge = "Logística en Vivo",
            title = "Despacha, navega con Google Maps y valida en Garita",
            summary = "Controla salidas desde almacén hasta entrega con choferes vinculados.",
            steps = listOf(
                "1. Emite la Nota de Entrega (descuenta Kardex y genera PDF).",
                "2. Programa el viaje en Transporte con paradas GPS y abre Google Maps.",
                "3. Vigilancia valida la salida o llegada desde el módulo independiente de Recepción."
            ),
            targetDestination = ErpDestination.TRANSPORT,
            searchKeywords = listOf("transporte", "maps", "chofer", "viaje", "ruta", "nota", "entrega", "recepcion", "garita")
        ),
        ErpQuickPlaybook(
            id = "playbook_team_roles_security",
            badge = "Control y Respaldo",
            title = "Invita a tu equipo con roles exactos y audita cambios",
            summary = "Genera códigos dentro de cada empresa y recupera cualquier registro eliminado.",
            steps = listOf(
                "1. En Equipo y Roles → pestaña Equipo, selecciona la empresa y genera su código o QR.",
                "2. Crea roles personalizados marcando solo los módulos que ese cargo debe ver.",
                "3. Revisa la pestaña Auditoría para restaurar registros borrados con 1 toque."
            ),
            targetDestination = ErpDestination.TEAM_AUDIT,
            searchKeywords = listOf("equipo", "rol", "codigo", "qr", "permiso", "pin", "auditoria", "restaurar", "borrar")
        ),
        ErpQuickPlaybook(
            id = "playbook_hr_epp_machinery",
            badge = "Talento y Campo",
            title = "Contrata personal, entrega EPP y programa mantenimientos",
            summary = "Conecta Nómina y Selección con dotaciones LOPCYMAT y cronograma técnico.",
            steps = listOf(
                "1. Evalúa candidatos en Nómina y Selección (con tallas reales) y contrátalos.",
                "2. Emite su Acta de Entrega LOPCYMAT en EPP y Uniformes.",
                "3. Asigna técnicos con sus días hábiles en Maquinarias y genera el calendario PDF."
            ),
            targetDestination = ErpDestination.HR_PAYROLL,
            searchKeywords = listOf("nomina", "seleccion", "epp", "uniforme", "lopcymat", "maquinaria", "tecnico", "limpieza")
        )
    )

    fun computeMasteryRank(completedModules: Int, totalModules: Int, completedMissions: Int): TourMasteryRank {
        val safeTotal = totalModules.coerceAtLeast(1)
        val pct = ((completedModules * 100) / safeTotal).coerceIn(0, 100)
        return when {
            pct >= 100 && completedMissions >= (safeTotal / 2).coerceAtLeast(1) -> TourMasteryRank(
                title = "Maestro Kálpe",
                subtitle = "Dominas todos tus espacios y misiones prácticas.",
                percent = pct
            )
            pct >= 75 -> TourMasteryRank(
                title = "Especialista Operativo",
                subtitle = "¡Ya casi completas toda tu ruta guiada!",
                percent = pct
            )
            pct >= 35 -> TourMasteryRank(
                title = "Operador en Marcha",
                subtitle = "Buen avance: sigue explorando y probando cada módulo.",
                percent = pct
            )
            completedModules > 0 || completedMissions > 0 -> TourMasteryRank(
                title = "Explorador Kálpe",
                subtitle = "Excelente comienzo. Recorre tus módulos clave paso a paso.",
                percent = pct
            )
            else -> TourMasteryRank(
                title = "Listo para Despegar",
                subtitle = "Inicia el recorrido interactivo y conoce cada botón en acción.",
                percent = 0
            )
        }
    }

    fun filterPlaybooks(query: String, allowedDestinations: Set<ErpDestination>): List<ErpQuickPlaybook> {
        val allowed = erpPlaybooks.filter { it.targetDestination in allowedDestinations }
        val q = query.trim().lowercase()
        if (q.isBlank()) return allowed
        return allowed.filter { pb ->
            pb.title.lowercase().contains(q) ||
                pb.summary.lowercase().contains(q) ||
                pb.badge.lowercase().contains(q) ||
                pb.searchKeywords.any { it.contains(q) } ||
                pb.steps.any { it.lowercase().contains(q) }
        }
    }
}
