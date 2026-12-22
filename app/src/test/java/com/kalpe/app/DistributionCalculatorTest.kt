package com.kalpe.app

import com.kalpe.app.data.distribution.ContainerMovementType
import com.kalpe.app.data.distribution.DispatchLoadItem
import com.kalpe.app.data.distribution.DistributionCalculator
import com.kalpe.app.data.distribution.PriceListItem
import com.kalpe.app.data.distribution.PromoRule
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DistributionCalculatorTest {

    @Test
    fun `resolvePriceForQty applies 12+1 promo bonus and tiered discount`() {
        val item = PriceListItem(
            productId = "p1",
            productSku = "BEB-01",
            productName = "Bebida 1L",
            salesUom = "CAJA",
            basePriceUsd = 10.0,
            promoRules = listOf(
                PromoRule(minQty = 12.0, unitPriceUsd = 9.0, bonusQty = 1.0)
            )
        )

        val small = DistributionCalculator.resolvePriceForQty(item, 5.0, 12.0)
        assertEquals(10.0, small.unitPriceUsd, 0.001)
        assertEquals(0.0, small.bonusQty, 0.001)

        val promo = DistributionCalculator.resolvePriceForQty(item, 25.0, 12.0)
        assertEquals(9.0, promo.unitPriceUsd, 0.001)
        assertEquals(2.0, promo.bonusQty, 0.001)
    }

    @Test
    fun `checkClientCredit blocks overdue and credit limit but allows cash or managerial override`() {
        val client = ClientSite(
            id = "c1",
            name = "Bodegón Central",
            creditLimitUsd = 500.0,
            currentBalanceUsd = 200.0
        )
        val overdueInv = ClientInvoice(
            id = "inv1",
            clientName = "Bodegón Central",
            dueDate = "2026-11-01",
            totalUsd = 150.0,
            collectedUsd = 0.0,
            status = com.kalpe.app.data.model.ClientInvoiceStatus.EMITIDA.code
        )

        val blockedOverdue = DistributionCalculator.checkClientCredit(
            client = client,
            clientInvoices = listOf(overdueInv),
            newOrderTotalUsd = 100.0,
            todayIso = "2026-12-22",
            isCashOrder = false,
            creditOverrideApproved = false
        )
        assertFalse(blockedOverdue.allowed)
        assertEquals(1, blockedOverdue.overdueInvoicesCount)

        val cashAllowed = DistributionCalculator.checkClientCredit(
            client = client,
            clientInvoices = listOf(overdueInv),
            newOrderTotalUsd = 100.0,
            todayIso = "2026-12-22",
            isCashOrder = true,
            creditOverrideApproved = false
        )
        assertTrue(cashAllowed.allowed)

        val overrideAllowed = DistributionCalculator.checkClientCredit(
            client = client,
            clientInvoices = listOf(overdueInv),
            newOrderTotalUsd = 400.0,
            todayIso = "2026-12-22",
            isCashOrder = false,
            creditOverrideApproved = true
        )
        assertTrue(overrideAllowed.allowed)

        val limitExceeded = DistributionCalculator.checkClientCredit(
            client = client,
            clientInvoices = emptyList(),
            newOrderTotalUsd = 350.0,
            todayIso = "2026-12-22",
            isCashOrder = false,
            creditOverrideApproved = false
        )
        assertFalse(limitExceeded.allowed)
    }

    @Test
    fun `calculateLoadWeightKg converts sales uom to base units before multiplying weight`() {
        val prod = Product(
            id = "p_box",
            sku = "AGU-12",
            uom = "UND",
            baseUom = "UND",
            salesUom = "CAJA",
            salesToBaseFactor = 12.0,
            unitWeightKg = 1.5
        )
        val item = DispatchLoadItem(
            productId = "p_box",
            uom = "CAJA",
            loadedQty = 10.0,
            unitWeightKg = 0.0
        )
        // 10 boxes * 12 units/box * 1.5 kg/unit = 180 kg
        assertEquals(180.0, DistributionCalculator.calculateLoadWeightKg(listOf(item), mapOf(prod.id to prod)), 0.01)
    }

    @Test
    fun `calculateSettlement balances net billable after good returns and damaged units`() {
        val item = DispatchLoadItem(
            productId = "p1",
            loadedQty = 20.0,
            returnedGoodQty = 3.0,
            damagedQty = 2.0,
            deliveredQty = 0.0,
            unitPriceUsd = 10.0
        )
        // Sold: 15 * 10 = 150 USD
        val balanced = DistributionCalculator.calculateSettlement(
            items = listOf(item),
            cashCollectedUsd = 50.0,
            transferCollectedUsd = 40.0,
            posCollectedUsd = 30.0,
            creditAssignedUsd = 30.0
        )
        assertTrue(balanced.balanced)
        assertEquals(150.0, balanced.expectedBillableUsd, 0.01)
        assertEquals(30.0, balanced.totalReturnedValueUsd, 0.01)
        assertEquals(20.0, balanced.totalDamagedValueUsd, 0.01)
        assertEquals(0.0, balanced.cashDifferenceUsd, 0.01)

        val short = DistributionCalculator.calculateSettlement(
            items = listOf(item),
            cashCollectedUsd = 100.0,
            transferCollectedUsd = 0.0,
            posCollectedUsd = 0.0,
            creditAssignedUsd = 0.0
        )
        assertFalse(short.balanced)
        assertEquals(-50.0, short.cashDifferenceUsd, 0.01)
    }

    @Test
    fun `applyIntegerContainerDelta enforces positive integer movements and signed balance`() {
        assertEquals(12, DistributionCalculator.applyIntegerContainerDelta(2, ContainerMovementType.ENTREGA_LLENO, 10))
        assertEquals(7, DistributionCalculator.applyIntegerContainerDelta(12, ContainerMovementType.RETORNO_VACIO, 5))
        assertEquals(5, DistributionCalculator.applyIntegerContainerDelta(7, ContainerMovementType.COBRO_DEPOSITO, 2))
        assertEquals(4, DistributionCalculator.applyIntegerContainerDelta(5, ContainerMovementType.AJUSTE_ROTURA, 1))
    }
}
