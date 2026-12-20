package com.kalpe.app

import com.kalpe.app.data.exporter.InventoryExcelExporter
import com.kalpe.app.data.exporter.StockUnifiedCategory
import com.kalpe.app.data.market.MarketSearchTokens
import com.kalpe.app.data.model.ClientDotationItem
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.CompanyFixedAsset
import com.kalpe.app.data.model.CustomRoleDefinition
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.DotationFrequency
import com.kalpe.app.data.model.ErpActionPermission
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.ErpModuleKey
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.FixedAssetStatus
import com.kalpe.app.data.model.LogisticsMode
import com.kalpe.app.data.model.NoteTemplateConfig
import com.kalpe.app.data.model.NoteTemplateType
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.ProjectSecurityHelper
import com.kalpe.app.data.model.QuoteDraftDocument
import com.kalpe.app.data.model.QuoteDraftItemPayload
import com.kalpe.app.data.model.QuoteDraftLine
import com.kalpe.app.data.model.QuoteDraftStatus
import com.kalpe.app.data.model.SharedWorkspace
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierPriceEntry
import com.kalpe.app.data.util.InventoryCorrelativeHelper
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import com.kalpe.app.viewmodel.HistoricalPageReducer
import com.kalpe.app.viewmodel.MrpQuoterCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Kálpe ERP & Market core business engines:
 * - Workspace PIN & salted member password hashing
 * - Marketplace Spanish diacritic-tolerant search tokenization
 * - Cursor pagination merge & deduplication reducer
 * - MRP demand projection & pack-rounding calculator
 * - Multi-supplier corridor logistics consolidation & SENIAT IVA withholding
 * - Delivery Note transport lock & dual-inventory return targets
 */
class KalpeDomainUnitTest {

    @Test
    fun `project security helper isolates pin hashes per workspace and validates formats`() {
        assertTrue(ProjectSecurityHelper.isValidPinFormat("1234"))
        assertTrue(ProjectSecurityHelper.isValidPinFormat("987654"))
        assertFalse(ProjectSecurityHelper.isValidPinFormat("123"))
        assertFalse(ProjectSecurityHelper.isValidPinFormat("12a4"))

        val hashWsA = ProjectSecurityHelper.hashPin("ws_alpha", "4589")
        val hashWsB = ProjectSecurityHelper.hashPin("ws_beta", "4589")
        assertEquals(64, hashWsA.length)
        assertNotEquals(hashWsA, hashWsB)
        assertEquals(hashWsA, ProjectSecurityHelper.hashPin("ws_alpha", " 4589 "))

        val salt1 = ProjectSecurityHelper.generateSalt()
        val salt2 = ProjectSecurityHelper.generateSalt()
        assertNotEquals(salt1, salt2)
        assertNotEquals(
            ProjectSecurityHelper.hashMemberPassword(salt1, "clave2026"),
            ProjectSecurityHelper.hashMemberPassword(salt2, "clave2026")
        )
    }

    @Test
    fun `market search tokens strip Spanish accents deduplicate and enforce 30-token cap`() {
        val tokens = MarketSearchTokens.buildTokens(
            "Desinfectante Industrial Aromático",
            "Químicos & Limpieza",
            "SKU-CLORO-01"
        )
        assertTrue("desinfectante" in tokens)
        assertTrue("aromatico" in tokens)
        assertTrue("quimicos" in tokens)
        assertTrue("cloro" in tokens)
        assertEquals("desinfectante", MarketSearchTokens.firstSearchToken("Desinfectante rápido"))

        val hugeInput = (1..50).joinToString(" ") { "producto$it" }
        val capped = MarketSearchTokens.buildTokens(hugeInput)
        assertEquals(30, capped.size)
    }

    @Test
    fun `historical page reducer merges live over archive without duplicates and preserves descending order`() {
        data class StubRecord(val id: String, val label: String, val ts: Long)

        val live = listOf(
            StubRecord("doc_3", "live_newest", 3000L),
            StubRecord("doc_2", "live_updated", 2000L)
        )
        val archived = listOf(
            StubRecord("doc_2", "stale_archive_copy", 2000L),
            StubRecord("doc_1", "oldest_archive", 1000L)
        )

        val merged = HistoricalPageReducer.mergeLiveAndArchived(
            liveItems = live,
            archivedItems = archived,
            idSelector = { it.id },
            timestampMillisSelector = { it.ts }
        )

        assertEquals(3, merged.size)
        assertEquals(listOf("doc_3", "doc_2", "doc_1"), merged.map { it.id })
        assertEquals("live_updated", merged[1].label)
        assertTrue(HistoricalPageReducer.hasMorePages(40, 40))
        assertFalse(HistoricalPageReducer.hasMorePages(19, 40))
    }

    @Test
    fun `mrp calculator projects horizon months calculates deficit and picks lowest net supplier price`() {
        val months = MrpQuoterCalculator.projectedYearMonths("2026-11", 3)
        assertEquals(listOf("2026-11", "2026-12", "2027-01"), months)

        val company = Company(id = "c1", name = "Kálpe Demo C.A.", shortName = "KLP")
        val prod = Product(
            id = "p1",
            companyId = "c1",
            sku = "CLORO-5L",
            description = "Hipoclorito 5L",
            uom = "GAL",
            ivaPercent = 16,
            currentStock = 8.0,
            minStock = 5.0,
            averageCostUsd = 4.5
        )
        val dotation = ClientDotationItem(
            id = "d1",
            companyId = "c1",
            clientId = "cli1",
            clientName = "Torre Norte",
            productSku = "CLORO-5L",
            productDescription = "Hipoclorito 5L",
            monthlyQuantity = 10.0,
            frequency = DotationFrequency.MENSUAL.code
        )
        val expensivePrice = SupplierPriceEntry(
            id = "sp1",
            productSku = "CLORO-5L",
            supplierId = "sup1",
            supplierName = "Proveedor A",
            unitPriceUsd = 6.0,
            includesIva = false
        )
        val cheaperPrice = SupplierPriceEntry(
            id = "sp2",
            productSku = "CLORO-5L",
            supplierId = "sup2",
            supplierName = "Proveedor B",
            unitPriceUsd = 4.64,
            includesIva = true // Net base = 4.64 / 1.16 = 4.00
        )

        val snapshot = ErpWorkspaceSnapshot(
            settings = com.kalpe.app.data.model.WorkspaceSettings(),
            companies = listOf(company),
            activeCompany = company,
            products = listOf(prod),
            allProducts = listOf(prod),
            suppliers = emptyList(),
            clients = emptyList(),
            allClients = emptyList(),
            kardex = emptyList(),
            deliveryNotes = emptyList(),
            purchaseRequests = emptyList(),
            supplierPrices = listOf(expensivePrice, cheaperPrice),
            clientDotations = listOf(dotation),
            allClientDotations = listOf(dotation),
            workers = emptyList(),
            eppRecords = emptyList(),
            machineryAssets = emptyList(),
            machineryMovements = emptyList(),
            maintenanceTasks = emptyList(),
            vendorInvoices = emptyList(),
            auditLogs = emptyList()
        )

        val rows = MrpQuoterCalculator.computeMrpRows(
            snapshot = snapshot,
            horizonMonths = 2,
            groupWide = false,
            targetStartYearMonth = "2026-05"
        )
        assertEquals(1, rows.size)
        val row = rows.first()
        // 2 months * 10 = 20 demand + 5 minStock = 25 target - 8 currentStock = 17 deficit
        assertEquals(20.0, row.projectedDemand, 0.001)
        assertEquals(25.0, row.targetStock, 0.001)
        assertEquals(17.0, row.suggestedBuyQty, 0.001)
        assertEquals("sup2", row.bestSupplierPrice?.supplierId)
    }

    @Test
    fun `corridor consolidation caps extra stop freight at 1_88 USD and computes SENIAT withholding`() {
        val company = Company(
            id = "c1",
            name = "Kálpe Operaciones",
            withholdingAgent = true,
            withholdingPercent = 75
        )
        val product = Product(id = "p1", companyId = "c1", sku = "BOL-40", description = "Bolsas 40kg", ivaPercent = 16)

        val anchorSupplier = Supplier(
            id = "sup_anchor",
            name = "Distribuidora Este",
            corridor = "EJE-ESTE",
            logisticsMode = LogisticsMode.RETIRO_PROPIO.code,
            fixedFreightUsd = 10.0,
            minOrderUsd = 0.0
        )
        val secondaryCorridorSupplier = Supplier(
            id = "sup_stop2",
            name = "Químicos Este",
            corridor = "eje-este",
            logisticsMode = LogisticsMode.RETIRO_PROPIO.code,
            fixedFreightUsd = 8.0,
            minOrderUsd = 0.0
        )
        val freeDeliverySupplier = Supplier(
            id = "sup_free",
            name = "Mayorista Free",
            corridor = "OESTE",
            logisticsMode = LogisticsMode.DELIVERY_GRATIS.code,
            fixedFreightUsd = 12.0,
            minOrderUsd = 100.0
        )

        val lines = listOf(
            QuoteDraftLine(product = product, quantity = 10.0, selectedSupplierId = "sup_anchor", unitBasePriceUsd = 5.0),
            QuoteDraftLine(product = product, quantity = 10.0, selectedSupplierId = "sup_stop2", unitBasePriceUsd = 4.0),
            QuoteDraftLine(product = product, quantity = 25.0, selectedSupplierId = "sup_free", unitBasePriceUsd = 5.0)
        )

        val plans = MrpQuoterCalculator.computeCorridorPlans(
            company = company,
            lines = lines,
            suppliers = listOf(anchorSupplier, secondaryCorridorSupplier, freeDeliverySupplier)
        )
        val bySup = plans.associateBy { it.supplier.id }

        // Anchor pays full $10.00 round-trip
        val anchorPlan = bySup.getValue("sup_anchor")
        assertEquals(10.0, anchorPlan.freightUsd, 0.001)
        assertEquals(0.0, anchorPlan.logisticsSavingsUsd, 0.001)
        // Subtotal 50, IVA 8 (16%), 75% withholding = 6, netPayable = 50 + 8 - 6 + 10 = 62
        assertEquals(8.0, anchorPlan.ivaUsd, 0.001)
        assertEquals(6.0, anchorPlan.withholdingUsd, 0.001)
        assertEquals(62.0, anchorPlan.netPayableUsd, 0.001)

        // Second stop on same corridor pays $1.88 instead of $8.00 -> saves $6.12
        val stop2Plan = bySup.getValue("sup_stop2")
        assertEquals(1.88, stop2Plan.freightUsd, 0.001)
        assertEquals(6.12, stop2Plan.logisticsSavingsUsd, 0.001)

        // Free delivery supplier meets $100 minimum ($125 subtotal) -> freight $0
        val freePlan = bySup.getValue("sup_free")
        assertTrue(freePlan.meetsFreeDelivery)
        assertEquals(0.0, freePlan.freightUsd, 0.001)
        assertEquals(0.0, freePlan.missingForFreeDeliveryUsd, 0.001)
    }

    @Test
    fun `delivery note transport lock and line item return target rules behave deterministically`() {
        val activeDispatchNote = DeliveryNote(
            id = "ne_1",
            controlNumber = "NE-KLP-2026-0001",
            status = "EMITIDA",
            dispatchStatus = "EN_RUTA",
            transportTripId = "trip_77"
        )
        assertTrue(activeDispatchNote.hasActiveDispatch())
        assertFalse(activeDispatchNote.voided())

        val completedDispatchNote = activeDispatchNote.copy(dispatchStatus = "ENTREGADO")
        assertFalse(completedDispatchNote.hasActiveDispatch())

        val specialItemDefault = ErpLineItem(sku = "HID-01", inventorySource = "SPECIAL_POOL", returnTargetInventory = "")
        assertTrue(specialItemDefault.isFromSpecialPool())
        assertEquals("RETORNABLE", specialItemDefault.effectiveReturnTarget())

        val specialItemToMain = specialItemDefault.copy(returnTargetInventory = "MAIN")
        assertEquals("PRINCIPAL", specialItemToMain.effectiveReturnTarget())
    }

    @Test
    fun `company fixed asset resolves status enum and computes bolivares cost safely`() {
        val asset = CompanyFixedAsset(
            id = "fa_1",
            companyId = "c1",
            assetCode = "MOB-001",
            name = "Escritorio Ejecutivo",
            category = "Mobiliario de Oficina",
            locationArea = "Gerencia",
            acquisitionCostUsd = 250.0,
            status = FixedAssetStatus.EN_MANTENIMIENTO.code
        )
        assertEquals(FixedAssetStatus.EN_MANTENIMIENTO, asset.statusEnum())
        assertEquals(25000.0, asset.costBs(100.0), 0.001)
        // Guards against invalid <= 0 BCV rates
        assertEquals(250.0, asset.costBs(0.0), 0.001)

        val unknownStatusAsset = asset.copy(status = "INVALID_CODE")
        assertEquals(FixedAssetStatus.OPERATIVO, unknownStatusAsset.statusEnum())
    }

    @Test
    fun `note template config propagates colors signatures and merges fallbacks cleanly`() {
        val template = NoteTemplateConfig(
            templateType = NoteTemplateType.NOTA_ENTREGA.code,
            customTitle = "NOTA DE DESPACHO CORPORATIVA",
            customSubtitle = "",
            legalClause = "Cláusula de custodia verificada.",
            signatureLeftLabel = "ALMACÉN",
            signatureCenterLabel = "CHOFER",
            signatureRightLabel = "CLIENTE",
            primaryColorHex = "#1E3A8A",
            accentColorHex = "#0EA5E9",
            showPrices = false
        )
        val merged = template.toOverrides().mergedWith(
            fallbackTitle = "TÍTULO FALLBACK",
            fallbackSubtitle = "Subtítulo por defecto",
            fallbackObservations = "Obs fallback"
        )
        assertEquals("NOTA DE DESPACHO CORPORATIVA", merged.title)
        assertEquals("Subtítulo por defecto", merged.subtitle)
        assertEquals("Cláusula de custodia verificada.", merged.observations)
        assertEquals("#1E3A8A", merged.primaryColorHex)
        assertEquals("#0EA5E9", merged.accentColorHex)
        assertEquals("ALMACÉN", merged.signatureLeftLabel)
        assertEquals("CHOFER", merged.signatureCenterLabel)
        assertEquals("CLIENTE", merged.signatureRightLabel)
        assertFalse(merged.showPrices)
    }

    @Test
    fun `inventory categories use Productos y Materiales and preserve legacy uniform classification compatibility`() {
        assertEquals("Productos y Materiales", StockUnifiedCategory.MATERIALES.label)
        assertTrue(
            InventoryCorrelativeHelper.BASE_STOCK_CATEGORIES.any {
                it.prefix == "MAT" && it.name == "Productos y Materiales"
            }
        )
        assertEquals("UNIFN-001", InventoryCorrelativeHelper.suggestNextSku("Uniformes Nuevos", emptyList()))
        assertEquals("UNIFU-001", InventoryCorrelativeHelper.suggestNextSku("Uniformes Usados", emptyList()))

        val legacyNewUniform = Product(id = "u1", sku = "UN24-CAM-01", category = "un24", description = "Camisa")
        val legacyUsedUniform = Product(id = "u2", sku = "UM24-PAN-01", category = "um24", description = "Pantalón")
        val generalMaterial = Product(id = "m1", sku = "MAT-001", category = "Productos y Materiales", description = "Repuesto")

        assertEquals(StockUnifiedCategory.UNIFORMES_UN24, InventoryExcelExporter.classifyStockCategory(legacyNewUniform))
        assertEquals(StockUnifiedCategory.UNIFORMES_UM24, InventoryExcelExporter.classifyStockCategory(legacyUsedUniform))
        assertEquals(StockUnifiedCategory.MATERIALES, InventoryExcelExporter.classifyStockCategory(generalMaterial))
    }

    @Test
    fun `custom roles enforce visible modules granular actions and workspace role lookups`() {
        val customCoord = CustomRoleDefinition(
            code = "CUSTOM_COORDINADOR",
            label = "Coordinador de Logística",
            description = "Coordina cotizaciones y pagos menores",
            allowedModules = listOf(ErpModuleKey.PURCHASES.code, ErpModuleKey.FINANCE.code),
            canApprovePurchases = true,
            canPayInvoices = false,
            canManageQuotes = true,
            canExportData = true
        )
        val workspace = SharedWorkspace(
            id = "ws_test",
            name = "Proyecto Demo",
            ownerUid = "owner_1",
            memberUids = listOf("owner_1", "user_2"),
            memberRoles = mapOf("user_2" to "CUSTOM_COORDINADOR"),
            memberCompanyIds = mapOf("user_2" to "comp_99"),
            customRoles = mapOf("CUSTOM_COORDINADOR" to customCoord)
        )

        assertEquals("CUSTOM_COORDINADOR", workspace.roleCodeForUser("user_2"))
        assertEquals("comp_99", workspace.companyIdForUser("user_2"))
        assertEquals("Coordinador de Logística", workspace.roleLabelForCode("CUSTOM_COORDINADOR"))
        assertTrue(workspace.allRoleOptions().any { it.isCustom && it.code == "CUSTOM_COORDINADOR" })

        val allowed = workspace.allowedModuleCodesForRoleCode("CUSTOM_COORDINADOR")
        assertTrue(ErpModuleKey.DASHBOARD.code in allowed)
        assertTrue(ErpModuleKey.PURCHASES.code in allowed)
        assertTrue(ErpModuleKey.FINANCE.code in allowed)
        assertFalse(ErpModuleKey.TEAM_AUDIT.code in allowed)

        assertTrue(workspace.hasActionPermission("CUSTOM_COORDINADOR", false, ErpActionPermission.APPROVE_PURCHASES))
        assertTrue(workspace.hasActionPermission("CUSTOM_COORDINADOR", false, ErpActionPermission.MANAGE_QUOTES))
        assertFalse(workspace.hasActionPermission("CUSTOM_COORDINADOR", false, ErpActionPermission.PAY_INVOICES))
        assertTrue(workspace.hasActionPermission(ErpUserRole.ALMACEN.code, true, ErpActionPermission.PAY_INVOICES))
    }

    @Test
    fun `quote draft document round trips status enum and line item payloads cleanly`() {
        val payload = QuoteDraftItemPayload(
            productId = "p_1",
            sku = "MAT-010",
            description = "Guante de Carnaza",
            uom = "PAR",
            quantity = 12.0,
            selectedSupplierId = "sup_5",
            selectedSupplierName = "Suministros Central",
            unitBasePriceUsd = 3.25,
            manualSelection = true,
            observation = "Entrega inmediata",
            presentation = "Paquete x 6",
            packUnits = 6.0,
            ivaPercent = 16
        )
        val restored = QuoteDraftItemPayload.fromRawMap(payload.toMap())
        assertEquals("MAT-010", restored.sku)
        assertEquals(12.0, restored.quantity, 0.001)
        assertEquals("sup_5", restored.selectedSupplierId)
        assertEquals(3.25, restored.unitBasePriceUsd, 0.001)
        assertTrue(restored.manualSelection)
        assertEquals(6.0, restored.packUnits, 0.001)

        val draft = QuoteDraftDocument(
            id = "qd_1",
            quoteCode = "COT-KLP-2026-0001",
            title = "Reposición urgente",
            status = QuoteDraftStatus.POR_APROBACION.code,
            items = listOf(payload.toMap())
        )
        assertEquals(QuoteDraftStatus.POR_APROBACION, draft.statusEnum())
        assertEquals(QuoteDraftStatus.EN_PROCESO, draft.copy(status = "DESCONOCIDO").statusEnum())
        assertEquals(1, draft.parsedItems().size)
    }

    @Test
    fun `error formatter translates permission denied into clear spanish cause and solution`() {
        val formatted = com.kalpe.app.data.util.ErpErrorFormatter.format(
            RuntimeException("PERMISSION_DENIED: Missing or insufficient permissions."),
            contextLabel = "iniciar la ruta de transporte"
        )
        assertTrue(formatted.contains("Causa:", ignoreCase = true))
        assertTrue(formatted.contains("Solución:", ignoreCase = true))
        assertTrue(formatted.contains("iniciar la ruta de transporte"))
        assertFalse(formatted.contains("Missing or insufficient permissions"))
    }

    @Test
    fun `audit snapshot helper resolves spanish labels and tracks restore eligibility`() {
        assertEquals("Código de Viaje", com.kalpe.app.data.util.AuditSnapshotHelper.fieldLabel("tripCode"))
        assertEquals("Chofer", com.kalpe.app.data.util.AuditSnapshotHelper.fieldLabel("driverName"))
        assertEquals("Viajes de Transporte", com.kalpe.app.data.util.AuditSnapshotHelper.collectionLabel("transport_trips"))
        assertEquals("Mobiliario y Equipos", com.kalpe.app.data.util.AuditSnapshotHelper.collectionLabel("company_fixed_assets"))

        val entry = com.kalpe.app.data.model.AuditLogEntry(
            id = "log_1",
            snapshotCollection = "transport_trips",
            snapshotDocId = "t_3",
            snapshotJson = "{\"tripCode\":\"VIAJE-003\"}",
            restorable = true
        )
        assertTrue(entry.hasSnapshot())
        assertTrue(entry.canRestore())
        assertFalse(entry.isRestored())
        assertFalse(entry.copy(restoredAt = "19/12/2026 17:00").canRestore())
    }

    @Test
    fun `google maps multi-stop url contextualizes bare names and encodes cleanly`() {
        val url = com.kalpe.app.data.util.GeoDistanceHelper.buildGoogleMapsMultiStopDirectionsUrl(
            origin = com.kalpe.app.data.util.GeoPoint(0.0, 0.0),
            originAddress = "",
            orderedStops = listOf(
                com.kalpe.app.data.util.GeoPoint(0.0, 0.0, "EPA"),
                com.kalpe.app.data.util.GeoPoint(0.0, 0.0, "EL GAMA"),
                com.kalpe.app.data.util.GeoPoint(0.0, 0.0, "FARMATODO")
            ),
            stopAddresses = listOf("EPA", "EL GAMA", "FARMATODO"),
            fallbackRegion = "Venezuela",
            useMyLocationFallback = true,
            navigateAction = false
        )
        assertTrue(url.contains("&origin=My%20Location"))
        assertTrue(url.contains("&waypoints=EPA%2C%20Venezuela%7CEL%20GAMA%2C%20Venezuela"))
        assertTrue(url.contains("&destination=FARMATODO%2C%20Venezuela"))
        assertFalse(url.contains("+"))

        val navUrl = com.kalpe.app.data.util.GeoDistanceHelper.buildGoogleMapsDirectionsUrl(
            originAddress = "GPS",
            originLat = 10.4880,
            originLng = -66.8792,
            destAddress = "FARMATODO",
            destMapsUrl = "",
            destLat = 10.4910,
            destLng = -66.8510,
            navigateAction = true
        )
        assertTrue(navUrl.contains("origin=10.488,-66.8792"))
        assertTrue(navUrl.contains("destination=10.491,-66.851"))
        assertTrue(navUrl.contains("&dir_action=navigate"))
    }

    @Test
    fun `safe deletion policy enforces fiscal and dependency guards and produces deterministic accounting ids`() {
        val pendingVendor = com.kalpe.app.data.model.VendorInvoice(
            id = "inv_1",
            invoiceNumber = "FAC-001",
            status = com.kalpe.app.data.model.InvoiceStatus.PENDIENTE.code,
            paidUsd = 0.0
        )
        assertTrue(com.kalpe.app.data.util.SafeDeletionPolicy.checkVendorInvoiceDeletion(pendingVendor).allowed)
        val paidVendor = pendingVendor.copy(status = com.kalpe.app.data.model.InvoiceStatus.ABONADA.code, paidUsd = 50.0)
        assertFalse(com.kalpe.app.data.util.SafeDeletionPolicy.checkVendorInvoiceDeletion(paidVendor).allowed)
        val voidVendor = pendingVendor.copy(status = com.kalpe.app.data.model.InvoiceStatus.ANULADA.code)
        assertFalse(com.kalpe.app.data.util.SafeDeletionPolicy.checkVendorInvoiceDeletion(voidVendor).allowed)

        val draftPayroll = com.kalpe.app.data.model.PayrollRecord(
            id = "pay_1",
            workerName = "Ana Pérez",
            status = com.kalpe.app.data.model.PayrollStatus.BORRADOR.code
        )
        assertTrue(com.kalpe.app.data.util.SafeDeletionPolicy.checkPayrollDeletion(draftPayroll).allowed)
        assertFalse(
            com.kalpe.app.data.util.SafeDeletionPolicy.checkPayrollDeletion(
                draftPayroll.copy(status = com.kalpe.app.data.model.PayrollStatus.PAGADA.code)
            ).allowed
        )
        assertFalse(
            com.kalpe.app.data.util.SafeDeletionPolicy.checkPayrollDeletion(
                draftPayroll.copy(status = com.kalpe.app.data.model.PayrollStatus.ANULADA.code)
            ).allowed
        )

        val activeTask = com.kalpe.app.data.model.MaintenanceTask(
            id = "mt_1",
            technicianName = "Carlos Ruiz",
            status = com.kalpe.app.data.model.MaintenanceStatus.PENDIENTE.code
        )
        assertFalse(
            com.kalpe.app.data.util.SafeDeletionPolicy.checkMachineryTechnicianDeletion(
                technicianId = "t1",
                technicianName = "Carlos Ruiz",
                maintenanceTasks = listOf(activeTask)
            ).allowed
        )
        assertTrue(
            com.kalpe.app.data.util.SafeDeletionPolicy.checkMachineryTechnicianDeletion(
                technicianId = "t1",
                technicianName = "Carlos Ruiz",
                maintenanceTasks = listOf(activeTask.copy(status = com.kalpe.app.data.model.MaintenanceStatus.EJECUTADA.code))
            ).allowed
        )

        val idA = com.kalpe.app.data.util.SafeDeletionPolicy.vendorPaymentAccountingId("inv/001", 125.50, "REF 99-A")
        val idB = com.kalpe.app.data.util.SafeDeletionPolicy.vendorPaymentAccountingId("inv/001", 125.50, "REF 99-A")
        assertEquals(idA, idB)
        assertTrue(idA.startsWith("auto_cxp_"))
        assertEquals("auto_nom_pay_1", com.kalpe.app.data.util.SafeDeletionPolicy.payrollPaymentAccountingId("pay_1"))
        assertEquals("auto_nom_rev_pay_1", com.kalpe.app.data.util.SafeDeletionPolicy.payrollVoidReversalAccountingId("pay_1"))
        assertEquals("auto_cxp_rev_inv_1", com.kalpe.app.data.util.SafeDeletionPolicy.vendorVoidReversalAccountingId("inv_1"))
    }

    @Test
    fun `reception module is included in operational roles and anulada enums round trip`() {
        assertTrue(ErpModuleKey.RECEPTION.code in ErpUserRole.GERENCIA.defaultModuleCodes())
        assertTrue(ErpModuleKey.RECEPTION.code in ErpUserRole.ADMINISTRACION.defaultModuleCodes())
        assertTrue(ErpModuleKey.RECEPTION.code in ErpUserRole.RRHH.defaultModuleCodes())
        assertTrue(ErpModuleKey.RECEPTION.code in ErpUserRole.OPERACIONES.defaultModuleCodes())
        assertEquals(
            com.kalpe.app.data.model.InvoiceStatus.ANULADA,
            com.kalpe.app.data.model.InvoiceStatus.fromCode("ANULADA")
        )
        assertEquals(
            com.kalpe.app.data.model.InvoiceWorkflowStage.ANULADA,
            com.kalpe.app.data.model.InvoiceWorkflowStage.fromCode("ANULADA")
        )
        assertEquals(
            com.kalpe.app.data.model.PayrollStatus.ANULADA,
            com.kalpe.app.data.model.PayrollStatus.fromCode("ANULADA")
        )
    }

    @Test
    fun `directory contact round trip and supplier client sales helpers work accurately`() {
        val primary = com.kalpe.app.data.model.DirectoryContact(
            name = "Ana Pérez",
            role = "Cobranzas",
            phone = "0414-1234567",
            email = "ANA@EMPRESA.COM",
            isPrimary = true
        )
        val secondary = com.kalpe.app.data.model.DirectoryContact(
            name = "Carlos Ruiz",
            role = "Compras",
            phone = "0412-9876543",
            email = "compras@empresa.com",
            isPrimary = false
        )
        val mapped = primary.toMap()
        val parsed = com.kalpe.app.data.model.DirectoryContact.fromRawMap(mapped)
        assertEquals("Ana Pérez", parsed.name)
        assertEquals("Cobranzas", parsed.role)
        assertEquals("0414-1234567", parsed.phone)
        assertEquals("ana@empresa.com", parsed.email)
        assertTrue(parsed.isPrimary)

        val sup = Supplier(
            name = "Químicos Demo",
            rif = "J-12345678-9",
            emails = listOf("pagos@demo.com"),
            contacts = listOf(secondary.toMap(), primary.toMap())
        )
        assertEquals("Ana Pérez", sup.primaryContactName())
        assertEquals("0414-1234567", sup.primaryPhone())
        assertEquals(listOf("pagos@demo.com", "compras@empresa.com", "ana@empresa.com"), sup.allEmails())

        val client = com.kalpe.app.data.model.ClientSite(
            name = "Torre Centro",
            rif = "J-99999999-1",
            corporateEmails = listOf("admin@torre.com"),
            contacts = listOf(primary.toMap())
        )
        assertEquals("Ana Pérez", client.primaryContactName())
        assertEquals("0414-1234567", client.primaryPhone())
        assertEquals(listOf("admin@torre.com", "ana@empresa.com"), client.allCorporateEmails())

        val opp = com.kalpe.app.data.model.SalesOpportunity(
            clientName = "Torre Centro",
            corporateEmails = listOf("gerencia@torre.com"),
            contacts = listOf(primary.toMap())
        )
        assertEquals(1, opp.parsedContacts().size)
        assertEquals(listOf("gerencia@torre.com", "ana@empresa.com"), opp.allCorporateEmails())
    }

    @Test
    fun `error formatter preserves preformatted spanish transport diagnostic with cause`() {
        val rawCause = RuntimeException("PERMISSION_DENIED: Missing or insufficient permissions.")
        val diagMsg = "No se pudo actualizar el viaje VIAJE-003 (permiso denegado).\n" +
            "Causa: El viaje guardado tiene fecha de creación (createdAt) nula o faltante.\n" +
            "Solución: Revisa el dato indicado."
        val formatted = com.kalpe.app.data.util.ErpErrorFormatter.format(
            IllegalStateException(diagMsg, rawCause),
            contextLabel = "actualizar el viaje VIAJE-003"
        )
        assertEquals(diagMsg, formatted)
    }

    @Test
    fun `project security helper validates pin format and hashes deterministically per workspace`() {
        assertTrue(com.kalpe.app.data.model.ProjectSecurityHelper.isValidPinFormat("1234"))
        assertTrue(com.kalpe.app.data.model.ProjectSecurityHelper.isValidPinFormat(" 987654 "))
        assertFalse(com.kalpe.app.data.model.ProjectSecurityHelper.isValidPinFormat("123"))
        assertFalse(com.kalpe.app.data.model.ProjectSecurityHelper.isValidPinFormat("1234567"))
        assertFalse(com.kalpe.app.data.model.ProjectSecurityHelper.isValidPinFormat("12a4"))

        val h1 = com.kalpe.app.data.model.ProjectSecurityHelper.hashPin("ws_alpha", "482910")
        val h2 = com.kalpe.app.data.model.ProjectSecurityHelper.hashPin(" ws_alpha ", " 482910 ")
        val hOther = com.kalpe.app.data.model.ProjectSecurityHelper.hashPin("ws_beta", "482910")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, hOther)
    }

    @Test
    fun `module tour catalog covers every destination and separates hr from reception`() {
        val guides = com.kalpe.app.ui.components.ModuleTourCatalog.allGuides
        val covered = guides.map { it.destination }.toSet()
        assertEquals(
            com.kalpe.app.viewmodel.ErpDestination.entries.toSet(),
            covered
        )
        val hrGuide = guides.first { it.destination == com.kalpe.app.viewmodel.ErpDestination.HR_PAYROLL }
        assertTrue(hrGuide.steps.none { it.areaBadge.contains("Pestaña 3", ignoreCase = true) })
        assertTrue(hrGuide.steps.none { it.title.contains("Recepción", ignoreCase = true) })
        val receptionGuide = guides.first { it.destination == com.kalpe.app.viewmodel.ErpDestination.RECEPTION }
        assertTrue(receptionGuide.steps.isNotEmpty())
        val marketGuide = guides.first { it.destination == com.kalpe.app.viewmodel.ErpDestination.MARKET }
        assertTrue(marketGuide.steps.isNotEmpty())
    }

    @Test
    fun `reception alerts route independently from hr payroll`() {
        val company = com.kalpe.app.data.model.Company(id = "c1", name = "Empresa Demo", shortName = "Demo")
        val snapshot = com.kalpe.app.viewmodel.ErpWorkspaceSnapshot(
            settings = com.kalpe.app.data.model.WorkspaceSettings(),
            companies = listOf(company),
            activeCompany = company,
            products = emptyList(),
            allProducts = emptyList(),
            suppliers = emptyList(),
            clients = emptyList(),
            allClients = emptyList(),
            kardex = emptyList(),
            deliveryNotes = emptyList(),
            purchaseRequests = emptyList(),
            supplierPrices = emptyList(),
            clientDotations = emptyList(),
            allClientDotations = emptyList(),
            workers = emptyList(),
            eppRecords = emptyList(),
            machineryAssets = emptyList(),
            machineryMovements = emptyList(),
            maintenanceTasks = emptyList(),
            vendorInvoices = emptyList(),
            auditLogs = emptyList(),
            receptionLogs = listOf(
                com.kalpe.app.data.model.ReceptionLogEntry(
                    id = "r1",
                    companyId = "c1",
                    personName = "Visita Proveedor",
                    validated = false,
                    status = com.kalpe.app.data.model.ReceptionStatus.EN_ESPERA.code
                )
            )
        )
        val hrOnlyAlerts = com.kalpe.app.viewmodel.ErpAlertsEngine.compute(
            snapshot = snapshot,
            allowedDestinations = setOf(com.kalpe.app.viewmodel.ErpDestination.HR_PAYROLL),
            activeRole = com.kalpe.app.data.model.ErpUserRole.RRHH
        )
        assertTrue(hrOnlyAlerts.none { it.id == "alert_hr_reception" })

        val receptionOnlyAlerts = com.kalpe.app.viewmodel.ErpAlertsEngine.compute(
            snapshot = snapshot,
            allowedDestinations = setOf(com.kalpe.app.viewmodel.ErpDestination.RECEPTION),
            activeRole = com.kalpe.app.data.model.ErpUserRole.OPERACIONES
        )
        val recAlert = receptionOnlyAlerts.firstOrNull { it.id == "alert_hr_reception" }
        assertTrue(recAlert != null)
        assertEquals(com.kalpe.app.viewmodel.ErpDestination.RECEPTION, recAlert?.targetDestination)
    }

    @Test
    fun `module tour catalog provides live target keys missions and role ordered full-app routes`() {
        val allDestinations = com.kalpe.app.viewmodel.ErpDestination.entries.toSet()
        for (guide in com.kalpe.app.ui.components.ModuleTourCatalog.allGuides) {
            assertTrue("Guide ${guide.destination} must have steps", guide.steps.isNotEmpty())
            assertTrue("Guide ${guide.destination} mission title blank", guide.mission.title.isNotBlank())
            assertTrue("Guide ${guide.destination} mission goal blank", guide.mission.goal.isNotBlank())
            assertTrue("Guide ${guide.destination} mission targetKey blank", guide.mission.targetKey.isNotBlank())
            for (step in guide.steps) {
                assertTrue("Step '${step.title}' in ${guide.destination} must declare at least one spotlight target key", step.allTargetKeys().isNotEmpty())
                assertTrue(step.title.isNotBlank())
                assertTrue(step.whatItIsFor.isNotBlank())
            }
        }

        for (role in ErpUserRole.entries) {
            val ordered = com.kalpe.app.ui.components.ModuleTourCatalog.guidesForRole(role, allDestinations)
            assertEquals(allDestinations.size, ordered.size)
            assertEquals(allDestinations, ordered.map { it.destination }.toSet())
            assertEquals(com.kalpe.app.viewmodel.ErpDestination.DASHBOARD, ordered.first().destination)
        }
    }

    @Test
    fun `spotlight target registry resolves first visible non-empty rect and skips zero-sized bounds`() {
        val zeroRect = androidx.compose.ui.geometry.Rect(10f, 10f, 10f, 10f)
        val validRect = androidx.compose.ui.geometry.Rect(24f, 80f, 220f, 140f)
        val secondaryRect = androidx.compose.ui.geometry.Rect(300f, 500f, 380f, 560f)
        val boundsMap = mapOf(
            "hidden_key" to zeroRect,
            "fallback_key" to validRect,
            "third_key" to secondaryRect
        )

        val resolved = com.kalpe.app.ui.components.SpotlightTargetRegistry.findFirstVisible(
            keys = listOf("missing_key", "hidden_key", "fallback_key", "third_key"),
            boundsMap = boundsMap
        )
        assertEquals(validRect, resolved)

        val noneResolved = com.kalpe.app.ui.components.SpotlightTargetRegistry.findFirstVisible(
            keys = listOf("missing_key", "hidden_key"),
            boundsMap = boundsMap
        )
        assertEquals(null, noneResolved)
    }

    @Test
    fun `onboarding help guides cover sign-in project hub playbooks and mastery ranks`() {
        val guides = com.kalpe.app.ui.components.OnboardingHelpGuides
        assertTrue(guides.authSteps.size >= 3)
        assertTrue(guides.authSteps.all { it.allTargetKeys().isNotEmpty() && it.proTip.isNotBlank() })
        assertTrue(guides.authTips.size >= 3)

        assertTrue(guides.projectSelectorSteps.size >= 4)
        assertTrue(guides.projectSelectorSteps.all { it.allTargetKeys().isNotEmpty() && it.proTip.isNotBlank() })
        assertTrue(guides.projectSelectorTips.size >= 4)
        assertTrue(guides.createProjectInlineTips.isNotEmpty())

        val allDest = com.kalpe.app.viewmodel.ErpDestination.entries.toSet()
        val transportMatches = guides.filterPlaybooks("chofer", allDest)
        assertTrue(transportMatches.any { it.targetDestination == com.kalpe.app.viewmodel.ErpDestination.TRANSPORT })

        val restricted = guides.filterPlaybooks("", setOf(com.kalpe.app.viewmodel.ErpDestination.CATALOGS))
        assertTrue(restricted.all { it.targetDestination == com.kalpe.app.viewmodel.ErpDestination.CATALOGS })

        assertEquals("Listo para Despegar", guides.computeMasteryRank(0, 18, 0).title)
        assertEquals("Explorador Kálpe", guides.computeMasteryRank(2, 18, 0).title)
        assertEquals("Operador en Marcha", guides.computeMasteryRank(8, 18, 2).title)
        assertEquals("Especialista Operativo", guides.computeMasteryRank(15, 18, 4).title)
        assertEquals("Maestro Kálpe", guides.computeMasteryRank(18, 18, 10).title)
    }
}



