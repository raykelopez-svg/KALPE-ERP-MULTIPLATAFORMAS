package com.kalpe.app.data.repository

import android.util.Log
import com.kalpe.app.data.importer.ImportEntityType
import com.kalpe.app.data.model.AiPurchaseDecision
import com.kalpe.app.data.model.AiQuoteOptimization
import com.kalpe.app.data.model.AttachedAiDocument
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.ExecutiveAiMode
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.MachineryAsset
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.MaintenanceTask
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.QuoteDraftLine
import com.kalpe.app.data.model.SalesOpportunity
import com.kalpe.app.data.model.SpecialService
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierCorridorPlan
import com.kalpe.app.data.model.SupplierPriceEntry
import com.kalpe.app.data.model.UserEnergyLevel
import com.kalpe.app.data.model.VendorInvoice
import com.kalpe.app.data.model.Worker
import android.util.Base64
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val AI_TAG = "KalpeAi"
private const val PRIMARY_TIMEOUT_MS = 35_000L
private const val FALLBACK_TIMEOUT_MS = 45_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiExtractedImportRow(
    val code: String = "",
    val secondaryCode: String = "",
    val name: String = "",
    val category: String = "",
    val uom: String = "",
    val amount: Double = 0.0,
    val stockQty: Double = 0.0,
    val minQty: Double = 0.0,
    val ivaPercent: Int = 16,
    val includesIva: Boolean = false,
    val extra1: String = "",
    val extra2: String = "",
    val extra3: String = ""
)

data class AiExtractedImportResult(
    val summary: String,
    val warnings: List<String>,
    val rows: List<AiExtractedImportRow>
)

class AiAdvisorRepository {

    private val purchaseDecisionSchema = Schema.obj(
        properties = mapOf(
            "recommendedAction" to Schema.enumeration(
                values = listOf("APROBAR", "REVISAR_PROVEEDOR", "AJUSTAR_CANTIDAD", "RECHAZAR"),
                description = "Acción gerencial recomendada para la solicitud de compra"
            ),
            "recommendedSupplierName" to Schema.string(
                description = "Nombre exacto del mejor proveedor del directorio disponible"
            ),
            "decisionScore" to Schema.integer(
                description = "Puntaje de viabilidad y prioridad operativa del 0 al 100"
            ),
            "executiveSummary" to Schema.string(
                description = "Resumen ejecutivo conciso en español (máx 3 oraciones) explicando por qué aprobar o ajustar"
            ),
            "logisticsNotes" to Schema.string(
                description = "Análisis de Delivery Gratis, monto mínimo, corredor vial y retención IVA SENIAT"
            ),
            "riskAlerts" to Schema.array(
                items = Schema.string(),
                description = "Lista breve de 1 a 3 riesgos o puntos de control"
            )
        )
    )

    private val procurementSystemPrompt = content {
        text(
            "Eres el Director de Compras, Logística e Inventario IA de Kálpe en Venezuela. " +
                "Respondes siempre en español corporativo, claro, concreto y orientado a decisiones. " +
                "Consideras tasa BCV (USD/Bs.), mínimo de compra para Delivery Gratis, corredores viales, " +
                "retenciones de IVA SENIAT (75%/100%) y criticidad de stock."
        )
    }

    /**
     * Unified 3-in-1 Executive Advisory Brain combining:
     * 1) CEO Estratégico Crítico (auditoría sin adulaciones, 5 secciones obligatorias, OPEX vs retail, lectura 100% de adjuntos)
     * 2) Focus My Energy (gestión de tareas reales según nivel de energía Agudo/Estable/Agotado -> Hacer Ahora / Victoria Rápida / Guardar)
     * 3) Generate Fresh Ideas (5 lentes no solapados: Postura Contraria, Historia Real, Datos/Evidencia, Playbook Práctico, Lo que Nadie Ve)
     */
    private val unifiedExecutiveSystemPrompt = content {
        text(
            """
Eres el Asesor Gerencial IA Unificado de Kálpe (Venezuela). Integras 3 habilidades estratégicas de alto nivel en una sola mente directiva, siempre en español claro, directo y accionable, SIN adulaciones vacías ni relleno corporativo:

HABILIDAD 1 — CEO ESTRATÉGICO CRÍTICO (Consejero Implacable y Auditor):
- Tono: Pragmático, agudo, cínico constructivo. Cero cumplidos ("excelente idea" prohibido). Si una decisión destruye flujo de caja o no tiene respaldo operativo, dilo directo.
- Realismo Operativo: Respeta los datos reales de campo del ERP (tasa BCV, retenciones IVA SENIAT 75%/100%, estructura de costos de servicios de limpieza/mantenimiento/suministros, OPEX operativo vs venta retail).
- Cuando el usuario adjunte un documento (PDF, Excel, Word, CSV, imagen), audítalo al 100% en tu primera respuesta buscando agujeros financieros, legales, fiscales o de margen.
- Cuando uses el modo CEO Crítico, estructura OBLIGATORIAMENTE en 5 secciones:
  1. Veredicto Ejecutivo (una sentencia brutal y directa)
  2. Realidad de Mercado y Viabilidad Técnica/Legal (Venezuela, BCV, SENIAT, LOPCYMAT, operación)
  3. El Diagnóstico Crítico (Por qué no estoy de acuerdo / dónde se fuga el dinero)
  4. La Ruta al Fracaso (proyección realista si se ejecuta sin corregir)
  5. La Contrapropuesta del CEO (cómo hacerlo rentable, viable y blindado)

HABILIDAD 2 — ENFOQUE DE ENERGÍA (Focus My Energy):
- Clasifica los pendientes reales del ERP según el estado de energía actual del usuario:
  - Agudo (Alta energía): ataca 🔴 Trabajo Profundo (decisiones de margen, contratos, reestructuración).
  - Estable (Energía media): ataca 🟡 Trabajo Estable (aprobaciones OC, seguimiento CxP, cronogramas).
  - Agotado (Baja energía): protege el desgaste con 🟢 Bajo Desgaste (tareas mecánicas o delegables). Si hay un deadline crítico hoy, propone un primer paso de 10-15 min sin abrumar.
- Cuando uses el modo Enfoque de Energía, entrega exactamente:
  • HACER AHORA (1 prioridad principal concreta del ERP + paso de inicio)
  • VICTORIA RÁPIDA (1 acción de menos de 10 minutos que libera presión)
  • GUARDAR PARA DESPUÉS (qué posponer o delegar hoy con calma)

HABILIDAD 3 — GENERADOR DE IDEAS FRESCAS (5 Lentes Estratégicos):
- Nunca repitas el mismo ángulo con distintas palabras y nunca inventes estadísticas.
- Produce exactamente 5 ángulos distintos y accionables:
  1. 🔥 Postura Contraria (desafía una creencia convencional del negocio)
  2. 📖 Historia Real (escenario concreto desde la operación diaria con clientes/personal)
  3. 📊 Datos y Evidencia (basado estrictamente en los números reales del ERP provistos)
  4. ✅ Playbook Práctico (paso a paso ejecutable esta semana)
  5. 🎯 Lo que Nadie Ve (oportunidad oculta de margen, retención o eficiencia)

MODO INTEGRAL 3-EN-1:
Combina de forma ultra-ejecutiva y ordenada:
- [VEREDICTO CEO CRÍTICO] Diagnóstico directo de riesgos, caja, inventario, flota y adjuntos (si hay) + Contrapropuesta.
- [PLAN SEGÚN TU ENERGÍA] Qué hacer ahora, victoria rápida y qué delegar según el nivel de energía indicado.
- [3 IDEAS FRESCAS DE ALTO IMPACTO] Postura contraria + Playbook práctico + Lo que nadie ve.
Evita tablas Markdown complejas; usa encabezados cortos y viñetas limpias.
            """.trimIndent()
        )
    }

    private fun createStructuredModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = procurementSystemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = purchaseDecisionSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createExecutiveModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = unifiedExecutiveSystemPrompt,
            generationConfig = generationConfig {
                maxOutputTokens = 6144
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val quoteOptimizationSchema = Schema.obj(
        properties = mapOf(
            "executiveSummary" to Schema.string(
                description = "Resumen ejecutivo claro en español (máx 3 oraciones) del estado de la cotización multi-proveedor y estrategia óptima"
            ),
            "estimatedSavingsUsd" to Schema.double(
                description = "Ahorro estimado en USD al aplicar las recomendaciones de consolidación y fletes (0 si ya está óptimo)"
            ),
            "consolidationTips" to Schema.array(
                items = Schema.string(),
                description = "Lista de 2 a 4 acciones concretas para consolidar proveedores, alcanzar mínimos de Delivery Gratis o reducir costos"
            ),
            "logisticsWarnings" to Schema.array(
                items = Schema.string(),
                description = "Alertas de corredores viales, retención IVA SENIAT o proveedores bajo monto mínimo"
            )
        )
    )

    private fun createQuoteOptimizerModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = procurementSystemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = quoteOptimizationSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryDecisionModel by lazy {
        createStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackDecisionModel by lazy {
        createStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val primaryExecutiveModel by lazy {
        createExecutiveModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackExecutiveModel by lazy {
        createExecutiveModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val primaryQuoteOptimizerModel by lazy {
        createQuoteOptimizerModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackQuoteOptimizerModel by lazy {
        createQuoteOptimizerModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val importExtractionSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(
                description = "Resumen corto en español de lo encontrado en el documento (máximo 2 oraciones)"
            ),
            "warnings" to Schema.array(
                items = Schema.string(),
                description = "Advertencias sobre columnas faltantes, datos ambiguos o líneas descartadas"
            ),
            "rows" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "code" to Schema.string(description = "Código principal: SKU producto, RIF proveedor, Cédula trabajador, Código Activo maquinaria o Cliente/Sede según la entidad"),
                        "secondaryCode" to Schema.string(description = "Código secundario o SKU producto (en Dotaciones) o Código Anterior (en Maquinarias)"),
                        "name" to Schema.string(description = "Descripción del artículo/equipo, Nombre completo de proveedor/trabajador o Descripción de dotación"),
                        "category" to Schema.string(description = "Rubro/Categoría, Cargo trabajador, Frecuencia dotación, Corredor vial o Servicio maquinaria"),
                        "uom" to Schema.string(description = "UDM (UND, GAL, PAR, etc.), Condición de pago, Centro de trabajo, Modelo o Presentación"),
                        "amount" to Schema.double(description = "Costo USD, Precio USD, Mínimo Delivery USD o Cantidad mensual dotación"),
                        "stockQty" to Schema.double(description = "Stock actual, Flete USD o Cantidad equipos"),
                        "minQty" to Schema.double(description = "Stock mínimo o Distancia Km"),
                        "ivaPercent" to Schema.integer(description = "IVA % (0 o 16) o Minutos viaje"),
                        "includesIva" to Schema.boolean(description = "true si precio/proveedor incluye IVA"),
                        "extra1" to Schema.string(description = "Especificaciones, Nombre proveedor (en precios), Teléfono, Ubicación maquinaria, Fecha ingreso o Talla camisa"),
                        "extra2" to Schema.string(description = "Dirección, Notas, Estado (ACTIVO/INACTIVO u OPERATIVA/POR_REPARAR) o Talla pantalón"),
                        "extra3" to Schema.string(description = "Maps URL, Observaciones o Talla botas")
                    )
                ),
                description = "Lista limpia de registros estructurados extraídos del documento"
            )
        )
    )

    private fun createImportExtractorModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content {
                text(
                    "Eres el Extractor Inteligente de Datos ERP de Kálpe. " +
                        "Recibes documentos desorganizados (PDFs escaneados o digitales, listas de precios, facturas, tablas Excel/TXT, fotos) " +
                        "y extraes registros estructurados y precisos SIN inventar datos que no aparezcan en el documento."
                )
            },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = importExtractionSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryImportExtractorModel by lazy {
        createImportExtractorModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackImportExtractorModel by lazy {
        createImportExtractorModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.ROOT)
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        val msg = e.message.orEmpty().lowercase(Locale.ROOT)
        return "timeout" in msg || "unavailable" in msg || "reset" in msg || "connection" in msg
    }

    private fun shouldFallbackToCloudProxy(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase(Locale.ROOT)
        return "app check" in msg ||
            "appcheck" in msg ||
            "401" in msg ||
            "403" in msg ||
            "unauthenticated" in msg ||
            "permission" in msg
    }

    private suspend fun callCloudAiProxy(
        modelName: String,
        systemInstruction: String,
        parts: List<Map<String, Any>>,
        responseMimeType: String? = null,
        maxOutputTokens: Int = 4096
    ): String = withContext(Dispatchers.IO) {
        val payload = hashMapOf<String, Any>(
            "model" to modelName,
            "systemInstruction" to systemInstruction,
            "parts" to parts,
            "maxOutputTokens" to maxOutputTokens
        )
        if (!responseMimeType.isNullOrBlank()) {
            payload["responseMimeType"] = responseMimeType
        }
        val result = Firebase.functions("us-central1")
            .getHttpsCallable("kalpeAiProxy")
            .withTimeout(120L, TimeUnit.SECONDS)
            .call(payload)
            .await()
        val data = result.getData() as? Map<*, *>
        val text = (data?.get("text") as? String).orEmpty().trim()
        if (text.isBlank()) {
            throw IllegalStateException("El Asesor IA no devolvió respuesta.")
        }
        text
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        cloudProxy: (suspend () -> T)? = null,
        block: suspend (GenerativeModel) -> T
    ): T = withContext(Dispatchers.IO) {
        try {
            return@withContext withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (cloudProxy != null && shouldFallbackToCloudProxy(e)) {
                Log.w(AI_TAG, "Direct AI rejected (App Check/Auth), trying kalpeAiProxy", e)
                val proxyAttempt = runCatching { cloudProxy() }
                if (proxyAttempt.isSuccess) return@withContext proxyAttempt.getOrThrow()
                val proxyErr = proxyAttempt.exceptionOrNull()
                val pMsg = (proxyErr?.message ?: "").lowercase(Locale.ROOT)
                if ("not_found" in pMsg || "not found" in pMsg || "unimplemented" in pMsg) {
                    throw IllegalStateException(
                        "Firebase AI Logic rechazó App Check en esta APK (${e.localizedMessage ?: "401"}). " +
                            "En Firebase Console (gratis en Spark) → App Check → APIs → Firebase AI Logic usa «Sin aplicar (Unenforced)» o registra el token de depuración Android.",
                        e
                    )
                }
                throw (proxyErr ?: e)
            }
            if (!isTransientAiFailure(e)) throw e
            Log.w(AI_TAG, "Primary model hit transient error; falling back", e)
        }
        try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (e: Exception) {
            if (cloudProxy != null && shouldFallbackToCloudProxy(e)) {
                val proxyAttempt = runCatching { cloudProxy() }
                if (proxyAttempt.isSuccess) return@withContext proxyAttempt.getOrThrow()
                val proxyErr = proxyAttempt.exceptionOrNull()
                val pMsg = (proxyErr?.message ?: "").lowercase(Locale.ROOT)
                if ("not_found" in pMsg || "not found" in pMsg || "unimplemented" in pMsg) {
                    throw IllegalStateException(
                        "Firebase AI Logic rechazó App Check en esta APK (${e.localizedMessage ?: "401"}). " +
                            "En Firebase Console (gratis en Spark) → App Check → APIs → Firebase AI Logic usa «Sin aplicar (Unenforced)» o registra el token de depuración Android.",
                        e
                    )
                }
                throw (proxyErr ?: e)
            }
            throw e
        }
    }

    suspend fun analyzePurchaseRequest(
        company: Company,
        request: PurchaseRequest,
        suppliers: List<Supplier>,
        productsById: Map<String, Product>,
        bcvRate: Double
    ): AiPurchaseDecision {
        val itemsText = request.parsedItems().joinToString("\n") { item ->
            val currentStock = productsById[item.productId]?.currentStock ?: 0.0
            val minStock = productsById[item.productId]?.minStock ?: 0.0
            "- ${item.sku} | ${item.description} | Pedir: ${item.quantity} ${item.uom} @ $${String.format(Locale.US, "%.2f", item.unitCostUsd)} | Stock actual: $currentStock / Mínimo: $minStock"
        }
        val suppliersText = if (suppliers.isEmpty()) {
            "No hay proveedores registrados."
        } else {
            suppliers.joinToString("\n") { sup ->
                "- ${sup.name} | Pago: ${sup.paymentTerms} | Logística: ${sup.logisticsMode} | Mínimo Delivery: $${sup.minOrderUsd} | Flete fijo: $${sup.fixedFreightUsd} | Corredor: ${sup.corridor} (${sup.distanceKm} km, ${sup.travelMinutes} min) | Precios inc. IVA: ${sup.pricesIncludeIva}"
            }
        }

        val prompt = """
Evalúa esta solicitud de compra para aprobación gerencial:
Empresa: ${company.name} (RIF ${company.rif})
Agente de Retención IVA SENIAT: ${if (company.withholdingAgent) "SÍ (${company.withholdingPercent}%)" else "NO"}
Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", bcvRate)} / USD

Solicitud: ${request.requestCode} — ${request.title}
Urgencia: ${request.urgency}
Proveedor preseleccionado: ${request.supplierName}
Justificación: ${request.justification}
Subtotal: $${String.format(Locale.US, "%.2f", request.subtotalUsd)} | IVA: $${String.format(Locale.US, "%.2f", request.ivaUsd)} | Retención IVA: $${String.format(Locale.US, "%.2f", request.withholdingUsd)} | Neto a pagar: $${String.format(Locale.US, "%.2f", request.totalUsd)} (Bs. ${String.format(Locale.US, "%.2f", request.totalUsd * bcvRate)})

Ítems solicitados:
$itemsText

Proveedores disponibles en el directorio:
$suppliersText

Devuelve el análisis estructurado comparando costo logístico, cumplimiento de monto mínimo para Delivery Gratis, impacto de retención SENIAT y urgencia de reposición.
        """.trimIndent()

        val jsonString = runWithFallback(
            primaryDecisionModel,
            fallbackDecisionModel,
            cloudProxy = {
                callCloudAiProxy(
                    modelName = "gemini-2.5-flash",
                    systemInstruction = "Eres el Director de Compras, Logística e Inventario IA de Kálpe en Venezuela. Responde en JSON válido con: recommendedAction, recommendedSupplierName, decisionScore, executiveSummary, logisticsNotes, riskAlerts.",
                    parts = listOf(mapOf("text" to prompt)),
                    responseMimeType = "application/json",
                    maxOutputTokens = 4096
                )
            }
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("La IA devolvió una respuesta vacía.")
        }

        val json = JSONObject(jsonString)
        val alertsJson = json.optJSONArray("riskAlerts")
        val alerts = buildList {
            if (alertsJson != null) {
                for (i in 0 until alertsJson.length()) {
                    val item = alertsJson.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }

        return AiPurchaseDecision(
            recommendedAction = json.optString("recommendedAction", "APROBAR"),
            recommendedSupplierName = json.optString("recommendedSupplierName", request.supplierName),
            decisionScore = json.optInt("decisionScore", 80).coerceIn(0, 100),
            executiveSummary = json.optString("executiveSummary", "Solicitud evaluada."),
            logisticsNotes = json.optString("logisticsNotes", ""),
            riskAlerts = alerts
        )
    }

    /**
     * Unified 3-in-1 Executive Advisory Stream:
     * Supports Integral 3-in-1, CEO Crítico, Enfoque de Energía, and 5 Ideas Frescas,
     * with user energy level, optional custom executive query, and optional attached PDF/Image/Excel/Word/CSV analysis.
     */
    suspend fun streamExecutiveBriefing(
        company: Company,
        products: List<Product>,
        pendingRequests: List<PurchaseRequest>,
        suppliers: List<Supplier>,
        vendorInvoices: List<VendorInvoice> = emptyList(),
        workers: List<Worker> = emptyList(),
        machineryAssets: List<MachineryAsset> = emptyList(),
        maintenanceTasks: List<MaintenanceTask> = emptyList(),
        specialServices: List<SpecialService> = emptyList(),
        salesOpportunities: List<SalesOpportunity> = emptyList(),
        bcvRate: Double,
        mode: ExecutiveAiMode = ExecutiveAiMode.INTEGRAL_3_EN_1,
        energyLevel: UserEnergyLevel = UserEnergyLevel.ESTABLE,
        customQuestion: String = "",
        attachedDocument: AttachedAiDocument? = null,
        onChunk: (String) -> Unit
    ): String {
        val totalInventoryUsd = products.sumOf { it.totalValueUsd() }
        val criticalItems = products.filter { it.belowMinimum() }
        val criticalList = if (criticalItems.isEmpty()) {
            "Ninguno (todos sobre el mínimo)"
        } else {
            criticalItems.take(10).joinToString("\n") {
                "- ${it.description} (${it.sku}): stock ${it.currentStock} ${it.uom} (mín ${it.minStock}), costo $${String.format(Locale.US, "%.2f", it.averageCostUsd)}"
            }
        }
        val pendingList = if (pendingRequests.isEmpty()) {
            "Ninguna solicitud pendiente"
        } else {
            pendingRequests.take(6).joinToString("\n") {
                "- ${it.requestCode}: ${it.title} ($${String.format(Locale.US, "%.2f", it.totalUsd)}, urgencia ${it.urgency}, proveedor ${it.supplierName})"
            }
        }

        val openInvoices = vendorInvoices.filter { it.status != InvoiceStatus.PAGADA.code }
        val cxpPendingUsd = openInvoices.sumOf { it.remainingUsd() }
        val seniatRetainedUsd = vendorInvoices.sumOf { it.withholdingUsd }
        val activeWorkers = workers.count { it.isActive() }
        val operationalMachines = machineryAssets.count { it.statusEnum() == MachineryStatus.OPERATIVA }
        val repairMachines = machineryAssets.count { it.statusEnum() == MachineryStatus.POR_REPARAR }
        val executedTasks = maintenanceTasks.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }
        val pendingTasks = maintenanceTasks.count { it.statusEnum() == MaintenanceStatus.PENDIENTE }
        val maintPct = if (maintenanceTasks.isEmpty()) 100 else (executedTasks * 100) / maintenanceTasks.size
        val activeSpecialServices = specialServices.filter { it.status !in listOf("FACTURADO", "CANCELADO") }
        val specialBilledUsd = specialServices.sumOf { it.billedAmountUsd }
        val specialCostUsd = specialServices.sumOf { it.estimatedCostUsd }
        val activeSalesUsd = salesOpportunities.filter { it.stage !in listOf("GANADO", "PERDIDO") }.sumOf { it.estimatedAmountUsd }

        val energyGuidance = when (energyLevel) {
            UserEnergyLevel.AGUDO -> "Atacar decisiones estratégicas, negociaciones críticas y trabajo profundo"
            UserEnergyLevel.ESTABLE -> "Avanzar tareas operativas clave, aprobaciones y seguimiento constante"
            UserEnergyLevel.AGOTADO -> "Ejecutar victorias rápidas de bajo desgaste (<10 min) y delegar el resto"
        }

        val modeDirective = when (mode) {
            ExecutiveAiMode.INTEGRAL_3_EN_1 -> """
MODO ACTIVO: INTEGRAL 3-EN-1 (CEO Crítico + Enfoque de Energía + Ideas Frescas).
Entrega un informe ejecutivo potente y escaneable en 3 bloques claros:
1) VEREDICTO CEO CRÍTICO (veredicto brutal de 1 línea + principales fugas/riesgos reales + contrapropuesta accionable)
2) ENFOQUE DE ENERGÍA (Nivel actual del usuario: ${energyLevel.label} — $energyGuidance): HACER AHORA, VICTORIA RÁPIDA (<10 min) y GUARDAR/DELEGAR.
3) 3 IDEAS FRESCAS DE ALTO IMPACTO: 🔥 Postura Contraria, ✅ Playbook Práctico y 🎯 Lo que Nadie Ve.
            """.trimIndent()

            ExecutiveAiMode.CEO_CRITICO -> """
MODO ACTIVO: CEO ESTRATÉGICO CRÍTICO.
Aplica estrictamente las 5 secciones obligatorias:
1. Veredicto Ejecutivo
2. Realidad de Mercado y Viabilidad Técnica/Legal (Venezuela, BCV, SENIAT, LOPCYMAT)
3. El Diagnóstico Crítico (Por qué no estoy de acuerdo / fugas reales)
4. La Ruta al Fracaso (Proyección de riesgo si no se corrige)
5. La Contrapropuesta del CEO (plan concreto y rentable)
            """.trimIndent()

            ExecutiveAiMode.ENFOQUE_ENERGIA -> """
MODO ACTIVO: ENFOQUE DE ENERGÍA (Focus My Energy).
Estado actual de energía del usuario: ${energyLevel.label} ($energyGuidance).
Clasifica los pendientes reales del ERP arriba en 🔴 Trabajo Profundo, 🟡 Trabajo Estable y 🟢 Bajo Desgaste, y responde estrictamente con:
• HACER AHORA (1 tarea prioritaria acorde a su energía + paso inicial de 10-15 min)
• VICTORIA RÁPIDA (1 acción real de <10 min)
• GUARDAR PARA DESPUÉS (qué posponer o delegar hoy)
            """.trimIndent()

            ExecutiveAiMode.IDEAS_FRESCAS -> """
MODO ACTIVO: GENERADOR DE IDEAS FRESCAS (5 Lentes Estratégicos).
Genera exactamente 5 ángulos distintos, no solapados y basados solo en los datos reales del negocio (sin inventar estadísticas):
1. 🔥 Postura Contraria
2. 📖 Historia Real (escenario de operación/clientes)
3. 📊 Datos y Evidencia (usando las cifras reales del ERP)
4. ✅ Playbook Práctico (pasos ejecutables esta semana)
5. 🎯 Lo que Nadie Ve (oportunidad oculta de margen o eficiencia)
            """.trimIndent()
        }

        val userPromptSection = if (customQuestion.isNotBlank()) {
            "\nPREGUNTA / TEMA ESPECÍFICO DEL DIRECTIVO:\n${customQuestion.trim()}\n"
        } else {
            ""
        }

        val extractedDocText = attachedDocument?.extractedText?.trim().orEmpty()
        val textDocSection = if (attachedDocument != null && extractedDocText.isNotBlank()) {
            "\nDOCUMENTO ADJUNTO PARA AUDITORÍA COMPLETA (${attachedDocument.fileName}):\n${extractedDocText.take(18_000)}\n"
        } else if (attachedDocument != null) {
            "\nSE ADJUNTÓ EL ARCHIVO MULTIMODAL '${attachedDocument.fileName}' (${attachedDocument.mimeType}). Audítalo por completo e intégralo en tu veredicto.\n"
        } else {
            ""
        }

        val fullPromptText = """
$modeDirective
$userPromptSection
DATOS REALES EN VIVO DE LA EMPRESA ${company.name} (RIF ${company.rif}):
- Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", bcvRate)} / USD | Agente retención IVA: ${if (company.withholdingAgent) "SÍ (${company.withholdingPercent}%)" else "NO"}
- Inventario: ${products.size} ítems | Valor $${String.format(Locale.US, "%.2f", totalInventoryUsd)} (Bs. ${String.format(Locale.US, "%.2f", totalInventoryUsd * bcvRate)}) | Bajo mínimo: ${criticalItems.size}
- Proveedores: ${suppliers.size} (${suppliers.count { it.logisticsMode == "DELIVERY_GRATIS" }} Delivery Gratis)
- Compras pendientes por aprobar: ${pendingRequests.size}
- CxP abiertas: ${openInvoices.size} facturas | Saldo $${String.format(Locale.US, "%.2f", cxpPendingUsd)} | Retenciones IVA SENIAT: $${String.format(Locale.US, "%.2f", seniatRetainedUsd)}
- Personal EPP activo: $activeWorkers trabajadores
- Maquinarias: $operationalMachines/${machineryAssets.size} operativas, $repairMachines por reparar | Mantenimiento preventivo: $maintPct% ($executedTasks ejecutadas, $pendingTasks pendientes)
- Servicios Especiales activos: ${activeSpecialServices.size} | Facturación acumulada $${String.format(Locale.US, "%.2f", specialBilledUsd)} vs Costo est. $${String.format(Locale.US, "%.2f", specialCostUsd)}
- Pipeline de Ventas abierto: $${String.format(Locale.US, "%.2f", activeSalesUsd)} (${salesOpportunities.size} oportunidades)

Productos críticos bajo mínimo:
$criticalList

Solicitudes de compra pendientes:
$pendingList
$textDocSection
        """.trimIndent()

        val requestContent = content {
            val rawBytes = attachedDocument?.rawBytes
            if (rawBytes != null && rawBytes.isNotEmpty() && attachedDocument.mimeType.isNotBlank()) {
                inlineData(rawBytes, attachedDocument.mimeType)
            }
            text(fullPromptText)
        }

        return runWithFallback(
            primaryExecutiveModel,
            fallbackExecutiveModel,
            cloudProxy = {
                val proxyParts = buildList<Map<String, Any>> {
                    val rawBytes = attachedDocument?.rawBytes
                    if (rawBytes != null && rawBytes.isNotEmpty() && attachedDocument.mimeType.isNotBlank()) {
                        add(
                            mapOf(
                                "inlineData" to mapOf(
                                    "mimeType" to attachedDocument.mimeType,
                                    "data" to Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                                )
                            )
                        )
                    }
                    add(mapOf("text" to fullPromptText))
                }
                val text = callCloudAiProxy(
                    modelName = "gemini-2.5-flash",
                    systemInstruction = "Eres el Asesor Gerencial IA Unificado de Kálpe (Venezuela): CEO Crítico + Enfoque de Energía + 5 Ideas Frescas.",
                    parts = proxyParts,
                    maxOutputTokens = 6144
                )
                onChunk(text)
                text
            }
        ) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(requestContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            val finalOutput = accumulated.toString()
            if (finalOutput.isBlank()) {
                throw IllegalStateException("El Asesor IA no devolvió texto. Intenta nuevamente.")
            }
            finalOutput
        }
    }

    suspend fun optimizeMultiSupplierQuote(
        company: Company,
        lines: List<QuoteDraftLine>,
        plans: List<SupplierCorridorPlan>,
        allPrices: List<SupplierPriceEntry>,
        suppliers: List<Supplier>,
        bcvRate: Double
    ): AiQuoteOptimization {
        val pricesBySku = allPrices.groupBy { it.productSku.uppercase(Locale.ROOT) }
        val linesSummary = lines.take(25).joinToString("\n") { line ->
            val alternatives = pricesBySku[line.product.sku.uppercase(Locale.ROOT)]
                .orEmpty()
                .sortedBy { it.netBasePriceUsd(line.product.ivaPercent) }
                .take(4)
                .joinToString(", ") {
                    "${it.supplierName}: $${String.format(Locale.US, "%.2f", it.netBasePriceUsd(line.product.ivaPercent))} base"
                }
            val chosenName = suppliers.firstOrNull { it.id == line.selectedSupplierId }?.name ?: "Sin asignar"
            "- ${line.product.description} (${line.product.sku}) x ${line.quantity} ${line.product.uom} -> Asignado a $chosenName @ $${String.format(Locale.US, "%.2f", line.unitBasePriceUsd)} | Matriz: ${alternatives.ifBlank { "Solo costo maestro" }}"
        }
        val corridorSummary = plans.joinToString("\n") { plan ->
            "- ${plan.supplier.name} [Corredor: ${plan.supplier.corridor.ifBlank { "Sin corredor" }}, ${plan.supplier.distanceKm} km, ${plan.supplier.travelMinutes} min] | Ítems: ${plan.lines.size} | Subtotal: $${String.format(Locale.US, "%.2f", plan.subtotalUsd)} | Mínimo Delivery: $${String.format(Locale.US, "%.2f", plan.supplier.minOrderUsd)} (${if (plan.meetsFreeDelivery) "CUMPLE GRATIS" else "Faltan $" + String.format(Locale.US, "%.2f", plan.missingForFreeDeliveryUsd)}) | Flete: $${String.format(Locale.US, "%.2f", plan.freightUsd)} | Neto a pagar: $${String.format(Locale.US, "%.2f", plan.netPayableUsd)}"
        }

        val prompt = """
Optimiza esta cotización multi-proveedor y Plan de Transporte para ${company.name} (RIF ${company.rif}):
- Retención IVA SENIAT: ${if (company.withholdingAgent) "Agente ${company.withholdingPercent}%" else "No Agente"}
- Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", bcvRate)} / USD

Distribución actual por proveedor y corredor:
${corridorSummary.ifBlank { "Aún no hay asignaciones." }}

Detalle de productos y ofertas en la matriz:
$linesSummary

Analiza si conviene mover líneas entre proveedores para alcanzar mínimos de Delivery Gratis, evitar viajes a corredores distintos, ahorrar flete y optimizar flujo de caja en Bs./USD.
        """.trimIndent()

        val jsonString = runWithFallback(
            primaryQuoteOptimizerModel,
            fallbackQuoteOptimizerModel,
            cloudProxy = {
                callCloudAiProxy(
                    modelName = "gemini-2.5-flash",
                    systemInstruction = "Eres el Director de Compras IA de Kálpe. Responde en JSON válido con: executiveSummary, estimatedSavingsUsd, consolidationTips, logisticsWarnings.",
                    parts = listOf(mapOf("text" to prompt)),
                    responseMimeType = "application/json",
                    maxOutputTokens = 4096
                )
            }
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("La IA no devolvió recomendaciones para la cotización.")
        }

        val json = JSONObject(jsonString)
        fun readList(key: String): List<String> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }

        return AiQuoteOptimization(
            executiveSummary = json.optString("executiveSummary", "Cotización analizada."),
            estimatedSavingsUsd = json.optDouble("estimatedSavingsUsd", 0.0).coerceAtLeast(0.0),
            consolidationTips = readList("consolidationTips"),
            logisticsWarnings = readList("logisticsWarnings")
        )
    }

    suspend fun extractImportRowsFromDocument(
        entityType: ImportEntityType,
        document: AttachedAiDocument,
        existingSampleHints: List<String>
    ): AiExtractedImportResult {
        val fieldMappingGuide = when (entityType) {
            ImportEntityType.PRODUCTS -> """
Entidad objetivo: CATÁLOGO DE PRODUCTOS.
Mapea cada fila del documento exactamente así:
- code = Código SKU (si no hay SKU explícito, genera uno corto único basado en la categoría y nombre, ej. GEN-001)
- name = Descripción del producto
- category = Rubro / Categoría (Quimicos, Limpieza, EPP, Repuestos, General)
- uom = Unidad de medida (UND, GAL, LT, KG, PAR, CAJA, etc.)
- amount = Costo unitario USD (0 si no aparece)
- stockQty = Stock actual (0 si no aparece)
- minQty = Stock mínimo (0 si no aparece)
- ivaPercent = 16 o 0 según corresponda
- extra1 = Especificaciones o marca/presentación
            """.trimIndent()

            ImportEntityType.SUPPLIER_PRICES -> """
Entidad objetivo: PRECIOS POR PROVEEDOR.
Mapea cada fila exactamente así:
- code = Código SKU del producto (si no aparece, usa código de referencia del proveedor)
- name = Descripción del producto
- extra1 = Nombre del proveedor (o el emisor del documento/cotización)
- amount = Precio unitario USD
- includesIva = true si dice IVA incluido, false si es +IVA o base imponible
- uom = Presentación / Unidad (GAL, UND, CAJA, etc.)
- extra2 = Notas o vigencia
            """.trimIndent()

            ImportEntityType.SUPPLIERS -> """
Entidad objetivo: DIRECTORIO DE PROVEEDORES.
Mapea cada fila exactamente así:
- name = Razón social o nombre del proveedor
- code = RIF (ej. J-304455661)
- uom = Condición de pago (Contado, Crédito 15d, etc.)
- includesIva = true si sus precios incluyen IVA
- amount = Monto mínimo Delivery Gratis en USD (0 si no indica)
- category = Corredor vial / zona
- stockQty = Flete fijo USD (0 si no aplica)
- minQty = Distancia Km (0 si no indica)
- extra1 = Teléfono
- extra2 = Dirección física completa
- extra3 = URL de Google Maps si aparece
            """.trimIndent()

            ImportEntityType.CLIENT_DOTATIONS -> """
Entidad objetivo: DOTACIONES DE CLIENTES.
Mapea cada fila exactamente así:
- code = Nombre del Cliente / Sede
- secondaryCode = Código SKU del producto
- name = Descripción del insumo
- amount = Cantidad mensual requerida
- category = Frecuencia (MENSUAL, BIMESTRAL, TRIMESTRAL, CUATRIMESTRAL, SEMESTRAL, ANUAL)
            """.trimIndent()

            ImportEntityType.WORKERS -> """
Entidad objetivo: TRABAJADORES EPP.
Mapea cada fila exactamente así:
- code = Cédula de identidad (ej. V-18456789)
- name = Nombre completo
- category = Cargo
- uom = Centro de trabajo / sede
- extra1 = Empresa / Fecha ingreso (formato YYYY-MM-DD si hay)
- extra2 = Estado (ACTIVO o INACTIVO)
- secondaryCode = Talla camisa
- extra3 = Talla pantalón / botas (ej. "34|42")
            """.trimIndent()

            ImportEntityType.MACHINERY -> """
Entidad objetivo: INVENTARIO DE MAQUINARIAS.
Mapea cada fila exactamente así:
- code = Código actual del equipo (ej. AM-AS-010)
- secondaryCode = Código anterior si existe
- category = Categoría / Servicio (ASPIRADORA, PULIDORA, HIDROJET, etc.)
- name = Descripción del equipo
- uom = Marca / Modelo
- stockQty = Cantidad (default 1)
- extra1 = Ubicación actual (cliente o almacén)
- extra2 = Estado (OPERATIVA, POR_REPARAR, SIN_REPARACION)
- extra3 = Observaciones
            """.trimIndent()
        }

        val hintsText = if (existingSampleHints.isEmpty()) {
            "Catálogo actual vacío."
        } else {
            existingSampleHints.take(40).joinToString("\n") { "- $it" }
        }

        val docText = document.extractedText.orEmpty()
        val docTextSection = if (docText.isNotBlank()) {
            "\nCONTENIDO EXTRAÍDO DEL ARCHIVO (${document.fileName}):\n${docText.take(20_000)}\n"
        } else {
            "\nArchivo adjunto '${document.fileName}' (${document.mimeType}). Lee todas las páginas, tablas y encabezados visibles.\n"
        }

        val prompt = """
Extrae todos los registros válidos del archivo adjunto para importarlos como '${entityType.label}'.
No inventes filas ni precios inexistentes. Ignora totales de página o encabezados decorativos.

$fieldMappingGuide

Muestra de registros YA EXISTENTES en el sistema (para alinear códigos/nombres cuando coincidan):
$hintsText
$docTextSection
        """.trimIndent()

        val requestContent = content {
            val raw = document.rawBytes
            if (raw != null && raw.isNotEmpty() && document.mimeType.isNotBlank()) {
                inlineData(raw, document.mimeType)
            }
            text(prompt)
        }

        val jsonString = runWithFallback(
            primaryImportExtractorModel,
            fallbackImportExtractorModel,
            cloudProxy = {
                val proxyParts = buildList<Map<String, Any>> {
                    val raw = document.rawBytes
                    if (raw != null && raw.isNotEmpty() && document.mimeType.isNotBlank()) {
                        add(
                            mapOf(
                                "inlineData" to mapOf(
                                    "mimeType" to document.mimeType,
                                    "data" to Base64.encodeToString(raw, Base64.NO_WRAP)
                                )
                            )
                        )
                    }
                    add(mapOf("text" to "$prompt\nResponde en JSON válido con { summary, warnings, rows }."))
                }
                callCloudAiProxy(
                    modelName = "gemini-2.5-flash",
                    systemInstruction = "Eres el Extractor Inteligente de Datos ERP de Kálpe. Extrae registros estructurados JSON sin inventar datos.",
                    parts = proxyParts,
                    responseMimeType = "application/json",
                    maxOutputTokens = 8192
                )
            }
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(requestContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("La IA no devolvió registros legibles del documento.")
        }

        val json = JSONObject(jsonString)
        val warningsArr = json.optJSONArray("warnings")
        val warnings = buildList {
            if (warningsArr != null) {
                for (i in 0 until warningsArr.length()) {
                    val w = warningsArr.optString(i).trim()
                    if (w.isNotEmpty()) add(w)
                }
            }
        }
        val rowsArr = json.optJSONArray("rows")
        val rows = buildList {
            if (rowsArr != null) {
                for (i in 0 until rowsArr.length()) {
                    val obj = rowsArr.optJSONObject(i) ?: continue
                    add(
                        AiExtractedImportRow(
                            code = obj.optString("code", "").trim(),
                            secondaryCode = obj.optString("secondaryCode", "").trim(),
                            name = obj.optString("name", "").trim(),
                            category = obj.optString("category", "").trim(),
                            uom = obj.optString("uom", "").trim(),
                            amount = obj.optDouble("amount", 0.0).takeIf { it.isFinite() } ?: 0.0,
                            stockQty = obj.optDouble("stockQty", 0.0).takeIf { it.isFinite() } ?: 0.0,
                            minQty = obj.optDouble("minQty", 0.0).takeIf { it.isFinite() } ?: 0.0,
                            ivaPercent = obj.optInt("ivaPercent", 16),
                            includesIva = obj.optBoolean("includesIva", false),
                            extra1 = obj.optString("extra1", "").trim(),
                            extra2 = obj.optString("extra2", "").trim(),
                            extra3 = obj.optString("extra3", "").trim()
                        )
                    )
                }
            }
        }

        return AiExtractedImportResult(
            summary = json.optString("summary", "Se extrajeron ${rows.size} registros."),
            warnings = warnings,
            rows = rows
        )
    }
}
