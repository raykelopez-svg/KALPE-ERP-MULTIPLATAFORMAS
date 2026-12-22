package com.kalpe.app

import com.kalpe.app.data.industrial.BatchExpirySemaphore
import com.kalpe.app.data.industrial.BatchQaStatus
import com.kalpe.app.data.industrial.BomCostEngine
import com.kalpe.app.data.industrial.BomFormula
import com.kalpe.app.data.industrial.BomIngredient
import com.kalpe.app.data.industrial.FefoBatchEngine
import com.kalpe.app.data.industrial.IndustryProfile
import com.kalpe.app.data.industrial.IndustryProfileResolver
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.industrial.KalpeSystemModule
import com.kalpe.app.data.industrial.ProductionCostEngine
import com.kalpe.app.data.industrial.UomConverter
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.SharedWorkspace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndustrialEnginesTest {

    @Test
    fun `industry profile resolver preserves legacy defaults and gates industrial modules`() {
        val legacyCompany = Company(id = "c1", name = "Manserca")
        val legacyWs = SharedWorkspace(id = "ws1", name = "Manserca")
        val legacyMods = IndustryProfileResolver.resolveEnabledModules(legacyCompany, legacyWs)

        assertEquals(IndustryProfile.SERVICIOS_MANTENIMIENTO, IndustryProfileResolver.resolveProfile(legacyCompany, legacyWs))
        assertTrue(KalpeSystemModule.SERVICIOS_EPP.code in legacyMods)
        assertTrue(KalpeSystemModule.MAQUINARIA.code in legacyMods)
        assertFalse(IndustryProfileResolver.isDestinationAllowedByIndustryProfile("WAREHOUSES_BATCHES", legacyMods))
        assertFalse(IndustryProfileResolver.isDestinationAllowedByIndustryProfile("MANUFACTURING", legacyMods))
        assertFalse(IndustryProfileResolver.isDestinationAllowedByIndustryProfile("DISTRIBUTION_DSD", legacyMods))
        assertFalse(IndustryProfileResolver.isDestinationAllowedByIndustryProfile("RETURNABLES_ASSETS", legacyMods))

        val foodCompany = Company(id = "c2", name = "Alimentos Sol", industryProfile = IndustryProfile.ALIMENTOS_BEBIDAS.code)
        val foodMods = IndustryProfileResolver.resolveEnabledModules(foodCompany, null)
        assertTrue(IndustryProfileResolver.isDestinationAllowedByIndustryProfile("WAREHOUSES_BATCHES", foodMods))
        assertTrue(IndustryProfileResolver.isDestinationAllowedByIndustryProfile("MANUFACTURING", foodMods))
        assertTrue(IndustryProfileResolver.isDestinationAllowedByIndustryProfile("DISTRIBUTION_DSD", foodMods))
        assertTrue(IndustryProfileResolver.isDestinationAllowedByIndustryProfile("RETURNABLES_ASSETS", foodMods))
    }

    @Test
    fun `uom converter translates purchase sales and metric units accurately`() {
        val product = Product(
            id = "p1",
            sku = "DET-01",
            description = "Detergente Líquido",
            uom = "L",
            baseUom = "L",
            purchaseUom = "TAMBOR",
            purchaseToBaseFactor = 200.0,
            salesUom = "CAJA",
            salesToBaseFactor = 12.0
        )

        assertEquals(200.0, UomConverter.toBaseQty(1.0, "TAMBOR", product), 0.001)
        assertEquals(36.0, UomConverter.toBaseQty(3.0, "CAJA", product), 0.001)
        assertEquals(3.0, UomConverter.fromBaseQty(36.0, "CAJA", product), 0.001)
        assertEquals(0.001, UomConverter.factorToBase("ML", product), 0.0001)
    }

    @Test
    fun `fefo engine evaluates semaphore and allocates earliest approved non expired batches first`() {
        val today = "2026-12-22"
        assertEquals(BatchExpirySemaphore.VENCIDO, FefoBatchEngine.evaluateSemaphore("2026-12-20", today))
        assertEquals(BatchExpirySemaphore.CRITICO_30D, FefoBatchEngine.evaluateSemaphore("2027-01-10", today))
        assertEquals(BatchExpirySemaphore.PREVENTIVO_90D, FefoBatchEngine.evaluateSemaphore("2027-03-01", today))
        assertEquals(BatchExpirySemaphore.VIGENTE, FefoBatchEngine.evaluateSemaphore("2027-12-31", today))

        val batches = listOf(
            InventoryBatch(id = "b_exp", productId = "p1", warehouseId = "w1", batchCode = "L-EXP", expirationDate = "2026-12-01", availableQty = 50.0, qaStatus = BatchQaStatus.APROBADO.code),
            InventoryBatch(id = "b_quar", productId = "p1", warehouseId = "w1", batchCode = "L-Q", expirationDate = "2026-12-25", availableQty = 50.0, qaStatus = BatchQaStatus.CUARENTENA.code),
            InventoryBatch(id = "b_late", productId = "p1", warehouseId = "w1", batchCode = "L-2", expirationDate = "2027-06-01", availableQty = 40.0, qaStatus = BatchQaStatus.APROBADO.code),
            InventoryBatch(id = "b_soon", productId = "p1", warehouseId = "w1", batchCode = "L-1", expirationDate = "2027-01-15", availableQty = 30.0, qaStatus = BatchQaStatus.APROBADO.code)
        )

        val alloc = FefoBatchEngine.allocateFefo(batches, "p1", 50.0, "w1", today)
        assertTrue(alloc.fulfilled)
        assertEquals(2, alloc.allocations.size)
        assertEquals("L-1", alloc.allocations[0].batch.batchCode)
        assertEquals(30.0, alloc.allocations[0].takeBaseQty, 0.001)
        assertEquals("L-2", alloc.allocations[1].batch.batchCode)
        assertEquals(20.0, alloc.allocations[1].takeBaseQty, 0.001)
    }

    @Test
    fun `bom cost engine flags chemical incompatibilities and computes theoretical batch cost`() {
        val acid = Product(id = "m_acid", sku = "AC-1", description = "Ácido Clorhídrico", uom = "L", baseUom = "L", averageCostUsd = 2.0, hazardClass = "ACIDOS")
        val bleach = Product(id = "m_bleach", sku = "CL-1", description = "Hipoclorito", uom = "L", baseUom = "L", averageCostUsd = 1.5, hazardClass = "ALCALINOS_CLORADOS")
        val productsById = mapOf(acid.id to acid, bleach.id to bleach)

        val ing1 = BomIngredient(productId = acid.id, productSku = acid.sku, productName = acid.description, quantity = 10.0, uom = "L", baseQuantity = 10.0, scrapAllowancePercent = 10.0)
        val ing2 = BomIngredient(productId = bleach.id, productSku = bleach.sku, productName = bleach.description, quantity = 20.0, uom = "L", baseQuantity = 20.0, scrapAllowancePercent = 0.0)

        val bom = BomFormula(
            id = "bom1",
            bomCode = "FORM-01",
            outputQty = 30.0,
            estimatedLaborCostUsd = 5.0,
            estimatedOverheadCostUsd = 3.0,
            ingredients = listOf(ing1.toMap(), ing2.toMap())
        )

        val warnings = BomCostEngine.detectChemicalIncompatibilities(listOf(ing1, ing2), productsById)
        assertTrue(warnings.isNotEmpty())
        // Cost: (10 * 1.1 * 2.0) + (20 * 1.5) + 5 + 3 = 22 + 30 + 8 = 60
        assertEquals(60.0, BomCostEngine.calculateTheoreticalBatchCost(bom, productsById), 0.01)
    }

    @Test
    fun `production cost engine calculates unit cost scrap deviation and weighted average cost`() {
        assertEquals(3.0, ProductionCostEngine.calculateActualUnitCost(120.0, 20.0, 10.0, 50.0), 0.001)
        assertTrue(ProductionCostEngine.requiresScrapDeviationReason(plannedQty = 100.0, actualProducedQty = 90.0, expectedYieldPercent = 98.0))
        assertFalse(ProductionCostEngine.requiresScrapDeviationReason(plannedQty = 100.0, actualProducedQty = 97.0, expectedYieldPercent = 98.0))
        // Weighted average: (100 * 2.0 + 50 * 5.0) / 150 = 450 / 150 = 3.0
        assertEquals(3.0, ProductionCostEngine.calculateWeightedAverageCost(100.0, 2.0, 50.0, 5.0), 0.001)
    }
}
