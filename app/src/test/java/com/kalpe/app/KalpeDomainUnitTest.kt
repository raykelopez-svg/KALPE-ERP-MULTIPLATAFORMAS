package com.kalpe.app

import com.kalpe.app.data.market.MarketSearchTokens
import com.kalpe.app.data.model.ClientDotationItem
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.DotationFrequency
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.LogisticsMode
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.ProjectSecurityHelper
import com.kalpe.app.data.model.QuoteDraftLine
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierPriceEntry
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
}
