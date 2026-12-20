package com.kalpe.app.ui.components

import com.kalpe.app.viewmodel.ErpDestination

data class ModuleTourAreaStep(
    val areaBadge: String,
    val title: String,
    val whatItIsFor: String,
    val howToUseIt: List<String>
)

data class ModuleTourGuide(
    val destination: ErpDestination,
    val moduleTitle: String,
    val purposeSummary: String,
    val steps: List<ModuleTourAreaStep>
)

object ModuleTourCatalog {

    val allGuides: List<ModuleTourGuide> = listOf(
        ModuleTourGuide(
            destination = ErpDestination.DASHBOARD,
            moduleTitle = "Panel Gerencial",
            purposeSummary = "Vista ejecutiva de la empresa activa con pendientes del día, indicadores y Asesor IA.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Barra Superior • Selector y Campana",
                    title = "Empresa activa, Alertas, BCV y Ayuda",
                    whatItIsFor = "Cambia de empresa al instante, consulta alertas diarias y revisa la tasa BCV.",
                    howToUseIt = listOf(
                        "Toca la insignia de la empresa arriba a la izquierda para cambiar de empresa o volver al selector de proyectos.",
                        "La campana muestra alertas reales del día (stock en 0, OC por aprobar, retenciones, mantenimientos).",
                        "Toca '?' en cualquier módulo para ver el recorrido específico de la pantalla que estés usando."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Bloque Superior • Pendientes y KPIs",
                    title = "Pendientes de Hoy e Indicadores en Vivo",
                    whatItIsFor = "Resume lo más urgente del día junto a inventario, cuentas por pagar, retenciones SENIAT, EPP y flota.",
                    howToUseIt = listOf(
                        "Toca cualquier pendiente en la tarjeta superior para saltar directo al módulo donde se resuelve.",
                        "Usa los botones rápidos del banner para Importar archivos, Exportar reportes o abrir MRP, Entregas y Finanzas."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Bloque Inferior • Asesor IA 3-en-1",
                    title = "Análisis Estratégico con Documentos",
                    whatItIsFor = "Genera diagnósticos ejecutivos o revisa PDF, Excel, Word o imágenes con inteligencia artificial.",
                    howToUseIt = listOf(
                        "Elige el enfoque (Integral 3-en-1, CEO Crítico, Energía o 5 Ideas) y escribe una pregunta puntual.",
                        "Puedes adjuntar cotizaciones o estados para auditoría inmediata."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.CATALOGS,
            moduleTitle = "Catálogos, Empresas y Estructuras",
            purposeSummary = "Base maestra de productos por rubro, proveedores multi-correo, empresas con logo y clientes.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestaña • Productos y Empresas",
                    title = "Inventario por Rubro y Logo Cuadrado",
                    whatItIsFor = "Administra todo tu inventario clasificado (Uniformes/EPP, Productos de Limpieza, Materiales y Maquinaria) y el branding de cada empresa.",
                    howToUseIt = listOf(
                        "En Empresas, sube un logo cuadrado (recomendado 512×512 px) que cambia automáticamente la barra, tarjetas y todos los PDFs.",
                        "Si una empresa no tiene logo aún, mostrará su insignia automática de iniciales con color propio."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Pestaña • Proveedores",
                    title = "Proveedores y Múltiples Correos",
                    whatItIsFor = "Registra datos fiscales, corredor geográfico, condiciones de flete y hasta 10 correos por proveedor.",
                    howToUseIt = listOf(
                        "Agrega todos los correos de cobranzas y administración del proveedor para que reciban pagos y retenciones SENIAT a la vez."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Pestaña • Estructuras / Clientes",
                    title = "Estructuras Operativas de Clientes",
                    whatItIsFor = "Define dirección, Google Maps, líder asignado, cantidad de operarios, utilities, vacacionistas y perfil de uniformes/EPP.",
                    howToUseIt = listOf(
                        "Estos datos alimentan automáticamente a Ventas, Nómina por Cliente, Selección y Cronogramas de Limpieza."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.SALES,
            moduleTitle = "Ventas y Licitaciones",
            purposeSummary = "Arma propuestas con todo tu catálogo y dispara facturación, compras, almacén y reclutamiento al ganar.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Botón • Nueva Oportunidad / Propuesta",
                    title = "Catálogo Completo por Rubro y Modalidad",
                    whatItIsFor = "Cotiza Servicios Fijos, Especiales, Licitaciones o Venta Directa viendo TODOS los productos, incluso con stock en 0.",
                    howToUseIt = listOf(
                        "Filtra por rubro (Uniformes y EPP, Productos de Limpieza, Materiales o Maquinaria) y define si es Venta Fija o Alquiler.",
                        "Los productos de limpieza consumibles se bloquean en Venta Fija para evitar errores operativos."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Acciones Post-Ganancia",
                    title = "Flujo Conectado de Ventas Ganadas",
                    whatItIsFor = "Al marcar una oportunidad como Ganada, puedes activar toda la cadena interna con 1 toque.",
                    howToUseIt = listOf(
                        "Usa 'Pasar a Facturación' para enviar ítems y montos a Administración y Contabilidad.",
                        "Los ítems con stock 0 o insuficiente se envían a Compras (RFQ); si es Servicio Fijo sin operarios, activa Reclutamiento y Selección."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Barra de Herramientas",
                    title = "Historial Exportable y Propuesta PDF",
                    whatItIsFor = "Exporta todo tu pipeline e historial comercial o previsualiza la propuesta formal en PDF.",
                    howToUseIt = listOf(
                        "Pulsa Exportar para descargar en Excel, CSV, PDF, TXT o JSON listos para presentación a Gerencia."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.PURCHASES,
            moduleTitle = "Compras, Cotizador y Aprobaciones",
            purposeSummary = "Compara proveedores, genera Órdenes de Compra (aprobadas solo por Gerencia) y registra variación de precios.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestaña 1 • Órdenes de Compra / Aprobaciones",
                    title = "Aprobación Exclusiva de Gerencia",
                    whatItIsFor = "Centraliza todas las órdenes de compra pendientes, su comparativa de proveedores y el motivo de selección.",
                    howToUseIt = listOf(
                        "Solo Gerencia General puede Aprobar o Rechazar una Orden de Compra.",
                        "Desde una orden aprobada puedes 'Cargar Factura del Proveedor': si cambió algún precio, edítalo ahí mismo y se actualizará el costo promedio del catálogo."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Pestaña 2 • Cotizador y Transporte",
                    title = "Comparativo Multi-Proveedor y Lotes",
                    whatItIsFor = "Evalúa qué proveedor conviene más considerando precio, IVA, pedido mínimo y costo de transporte.",
                    howToUseIt = listOf(
                        "Puedes generar la Cotización Comparativa en PDF para Gerencia antes de emitir la Orden de Compra oficial."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.FINANCE,
            moduleTitle = "Administración, Cuentas por Pagar y Contabilidad",
            purposeSummary = "Ciclo completo de Cuentas por Pagar en 4 pasos, retenciones SENIAT y Libro Contable.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestaña • Facturas Proveedores (Cuentas por Pagar)",
                    title = "Flujo de 4 Etapas: Compras → Admin → Gerencia → Correo",
                    whatItIsFor = "Controla cada factura desde que Compras la carga hasta el envío del comprobante de pago y retención.",
                    howToUseIt = listOf(
                        "1) Compras carga factura (con variación de precios). 2) Administración genera Solicitud de Pago en Bs (con o sin retención).",
                        "3) Gerencia carga el comprobante de pago en Bs. 4) Administración genera la Retención SENIAT y la envía por correo a TODOS los emails del proveedor."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Servicios y Libro Contable",
                    title = "Facturación de Ventas y Libro Diario",
                    whatItIsFor = "Registra facturas recibidas desde Ventas, confirma cobros y lleva ingresos/egresos con cálculo USD y Bs BCV.",
                    howToUseIt = listOf(
                        "Al confirmar pagos de ventas o servicios se habilita despacho en Almacén, ruta en Transporte y aviso a Recepción."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.DELIVERIES,
            moduleTitle = "Notas de Entrega y Retorno",
            purposeSummary = "Despachos de materiales, uniformes/EPP, retornos trazables y servicios especiales.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Botón • Nueva Nota",
                    title = "Notas de Entrega y Retorno Vinculadas",
                    whatItIsFor = "Emite despachos oficiales numerados que descuentan Kardex, generan ruta de transporte y notifican a Recepción.",
                    howToUseIt = listOf(
                        "Para devoluciones, elige 'Nota de Retorno' y selecciona la Nota de Entrega original para devolver stock exacto.",
                        "Incluye vista previa PDF con el logo cuadrado de la empresa activa."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.GROUP_LOANS,
            moduleTitle = "Préstamos y Solicitudes Inter-Empresas",
            purposeSummary = "Presta choferes, líderes o backups entre tus empresas y traslada insumos cuando una se quede sin stock.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestaña 1 • Préstamo de Personal",
                    title = "Personal Compartido sin Duplicar Nómina",
                    whatItIsFor = "Permite que un chofer, líder, backup u operario contratado en APT o Grupo trabaje indefinida o temporalmente en otra empresa.",
                    howToUseIt = listOf(
                        "El trabajador mantiene su nómina en su empresa contratante, pero aparece habilitado en Transporte u Operaciones de la empresa receptora."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Pestaña 2 • Pedidos de Stock Grupo",
                    title = "Solicitar Insumos a Otra Empresa",
                    whatItIsFor = "Si una empresa se queda sin cloro u otro ítem pero otra del grupo tiene stock, solicita el traslado aquí.",
                    howToUseIt = listOf(
                        "La empresa de origen aprueba el pedido y genera la Nota de Entrega Interna con descuento/ingreso automático en Kardex."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.OPERATIONS,
            moduleTitle = "Operaciones, Supervisión y Limpieza",
            purposeSummary = "Cronogramas por líder y estructura, control de faltas/vacantes con Backups y rutas de recorrido.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestaña 1 • Cronograma de Limpieza",
                    title = "Cobertura de Vacantes, Faltas y Fines de Semana",
                    whatItIsFor = "Organiza las tareas por Estructura de cliente según operarios fijos o backups, contemplando fines de semana y feriados.",
                    howToUseIt = listOf(
                        "Marca si el puesto está Asignado, Falta Cubierta/No Cubierta o Vacante Cubierta/No Cubierta por Backup.",
                        "Asigna si el líder se traslada en Transporte Público o con Chofer asignado y exporta su recorrido mensual en PDF."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Pestañas • Supervisión y Asistencia",
                    title = "Entradas, Salidas y Reportes de Líderes",
                    whatItIsFor = "Registra novedades de campo, asistencia diaria y sustituciones en tiempo real.",
                    howToUseIt = listOf(
                        "Los líderes disponibles incluyen tanto los propios como los recibidos en préstamo del grupo."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.HR_PAYROLL,
            moduleTitle = "Nómina, Selección y Recepción",
            purposeSummary = "Nómina integral venezolana, reclutamiento con pruebas médicas/tallas reales y control mensual de Recepción.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Pestaña 1 • Nómina",
                    title = "Salario Base, Cestaticket, Bonos y Liquidaciones",
                    whatItIsFor = "Calcula salario base, ticket de alimentación, bonos no salariales, recargo por fines de semana/feriados, vacaciones, prestaciones, liquidación, renuncia o reenganche.",
                    howToUseIt = listOf(
                        "Emite recibos individuales en PDF y exporta el historial mensual completo en Excel, CSV, PDF, TXT o JSON."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Pestaña 2 • Reclutamiento y Selección",
                    title = "Pruebas Técnicas, Médicas y Talla Real de Uniformes",
                    whatItIsFor = "Evalúa aspirantes con puntaje técnico, examen médico y compara su talla declarada contra la talla real probada.",
                    howToUseIt = listOf(
                        "Al seleccionar al candidato, envía la solicitud de dotación de uniformes directo a Almacén indicando si son nuevos o usados."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Pestaña 3 • Recepción",
                    title = "Control Mensual de Entradas y Salidas",
                    whatItIsFor = "Valida paquetes, visitantes y mercancía que entra o sale desde Almacén o Transporte con historial mensual exportable.",
                    howToUseIt = listOf(
                        "Pulsa Validar en las salidas notificadas automáticamente desde Despachos/Transporte."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.MACHINERY,
            moduleTitle = "Maquinarias, Técnicos y Calendario",
            purposeSummary = "Control de flota, técnicos editables con días hábiles y símbolos imprimibles en Color y B/N.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Botón • Gestionar Técnicos",
                    title = "Días Disponibles y Símbolo Imprimible",
                    whatItIsFor = "Configura qué días de la semana atiende cada técnico (ej. Misael solo miércoles), si trabaja fines de semana y su símbolo geométrico.",
                    howToUseIt = listOf(
                        "Los símbolos (● ▲ ■ ◆ ★ ✚) y tramas garantizan que el PDF mensual se distinga perfectamente tanto a color como en blanco y negro."
                    )
                ),
                ModuleTourAreaStep(
                    areaBadge = "Pestaña • Cronograma Mensual + IA",
                    title = "Calendario Respetando Días del Técnico",
                    whatItIsFor = "Al generar el cronograma con IA, nunca asignará visitas en fin de semana ni días fuera de la disponibilidad de cada técnico.",
                    howToUseIt = listOf(
                        "Descarga el calendario mensual en PDF horizontal con leyenda técnica de color y B/N lista para imprimir."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.TRANSPORT,
            moduleTitle = "Transporte y Rutas Google Maps",
            purposeSummary = "Asigna exclusivamente choferes (propios o prestados del grupo) con navegación GPS y control de horarios.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Selector • Choferes Filtrados",
                    title = "Solo Personal con Cargo de Chofer",
                    whatItIsFor = "Filtra únicamente trabajadores con cargo de Chofer (incluyendo choferes prestados desde otras empresas del grupo).",
                    howToUseIt = listOf(
                        "Registra rutas originadas desde Despachos de Ventas/Almacén o Recorridos de Líderes y abre navegación GPS con Google Maps."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.EPP,
            moduleTitle = "EPP y Uniformes (LOPCYMAT)",
            purposeSummary = "Actas legales Art. 53 y 54, filtros anuales/mensuales y trazabilidad de dotaciones.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Filtros y Actas PDF",
                    title = "Dotación Legal por Estructura y Trabajador",
                    whatItIsFor = "Lleva control exacto de dotaciones de uniformes nuevos o usados y genera Actas LOPCYMAT listas para firma.",
                    howToUseIt = listOf(
                        "Filtra por año, mes o trabajador y exporta cualquier consulta a Excel, CSV o PDF."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.MRP,
            moduleTitle = "Proyección MRP",
            purposeSummary = "Calcula la demanda mensual de insumos según las dotaciones de tus clientes y envíala a Compras.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Tabla de Demanda",
                    title = "Cobertura Automática y Envío a Cotizador",
                    whatItIsFor = "Compara el stock actual de la empresa contra la demanda mensual de todos los clientes.",
                    howToUseIt = listOf(
                        "Selecciona los faltantes y pulsa enviar a Cotizador para crear órdenes en Compras."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.KARDEX,
            moduleTitle = "Kardex de Almacén",
            purposeSummary = "Bitácora inmutable de entradas, salidas, retornos y traslados interempresa.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Historial de Movimientos",
                    title = "Trazabilidad Exacta por Producto",
                    whatItIsFor = "Muestra cada ingreso por compra/retorno, cada despacho y su usuario responsable con stock resultante.",
                    howToUseIt = listOf(
                        "Filtra por SKU, tipo de movimiento o documento de referencia."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.NOTE_EDITOR,
            moduleTitle = "Centro de Notas y Plantillas PDF",
            purposeSummary = "Personaliza títulos, cláusulas legales, encabezados y pies de página por empresa.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Editor de Plantillas",
                    title = "Textos Corporativos para tus 10 Formatos PDF",
                    whatItIsFor = "Define redacción fija para Notas de Entrega, Retorno, Órdenes de Compra, Propuestas, Nómina y Maquinaria en cada empresa.",
                    howToUseIt = listOf(
                        "Cambia los textos base aquí y además edita cualquier detalle en vivo desde la Vista Previa PDF."
                    )
                )
            )
        ),
        ModuleTourGuide(
            destination = ErpDestination.TEAM_AUDIT,
            moduleTitle = "Equipo, Roles, PIN y Auditoría",
            purposeSummary = "Controla invitaciones QR, permisos por módulo, usuarios bloqueados y bitácora de acciones.",
            steps = listOf(
                ModuleTourAreaStep(
                    areaBadge = "Códigos de Invitación y Bitácora",
                    title = "Control de Acceso RBAC y Trazabilidad",
                    whatItIsFor = "Genera códigos con rol asignado (Gerencia, Administración, Compras, Transporte, Talento Humano, entre otros) y audita acciones críticas.",
                    howToUseIt = listOf(
                        "Solo el dueño del proyecto puede bloquear miembros, cambiar permisos de roles o proteger el proyecto con PIN."
                    )
                )
            )
        )
    )

    fun guideFor(destination: ErpDestination): ModuleTourGuide =
        allGuides.firstOrNull { it.destination == destination } ?: allGuides.first()
}
