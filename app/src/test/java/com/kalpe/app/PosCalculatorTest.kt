package com.kalpe.app

import com.kalpe.app.data.industrial.BomFormula
import com.kalpe.app.data.industrial.BomIngredient
import com.kalpe.app.data.model.MovementType
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.pos.PosCalculator
import com.kalpe.app.data.pos.PosOrder
import com.kalpe.app.data.pos.PosOrderItem
import com.kalpe.app.data.pos.PosOrderStatus
import com.kalpe.app.data.pos.PosPaymentLine
import com.kalpe.app.data.pos.PosPaymentMethod
import com.kalpe.app.data.pos.PosShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PosCalculatorTest {

    @Test
    fun `computeMixedPayments USD plus Ef Bs plus Pago Movil calculates exact change in USD, BS, and MIXTO`() {
        val dueUsd = 18.50
        val bcvRate = 50.0 // 18.50 USD = 925.00 Bs

        val payments = listOf(
            PosPaymentLine(method = PosPaymentMethod.EFECTIVO_USD.code, amountUsd = 10.0),
            PosPaymentLine(method = PosPaymentMethod.EFECTIVO_BS.code, amountBs = 250.0), // 5.00 USD
            PosPaymentLine(method = PosPaymentMethod.PAGO_MOVIL.code, amountBs = 300.0, reference = "849201") // 6.00 USD
        )
        // Total paid = 10 + 5 + 6 = 21.00 USD => Overpay = 2.50 USD
        val changeUsd = PosCalculator.computeMixedPayments(dueUsd, bcvRate, payments, "USD")
        assertTrue(changeUsd.isFullyPaid)
        assertEquals(21.00, changeUsd.paidUsd, 0.001)
        assertEquals(0.0, changeUsd.remainingUsd, 0.001)
        assertEquals(2.50, changeUsd.changeUsd, 0.001)
        assertEquals(0.0, changeUsd.changeBs, 0.001)

        val changeBs = PosCalculator.computeMixedPayments(dueUsd, bcvRate, payments, "BS")
        assertEquals(0.0, changeBs.changeUsd, 0.001)
        assertEquals(125.0, changeBs.changeBs, 0.001)

        val changeMix = PosCalculator.computeMixedPayments(dueUsd, bcvRate, payments, "MIXTO")
        assertEquals(2.0, changeMix.changeUsd, 0.001)
        assertEquals(25.0, changeMix.changeBs, 0.001)

        val partial = PosCalculator.computeMixedPayments(dueUsd, bcvRate, payments.take(2), "USD")
        assertFalse(partial.isFullyPaid)
        assertEquals(3.50, partial.remainingUsd, 0.001)
        assertEquals(175.0, partial.remainingBs, 0.001)
    }

    @Test
    fun `splitOrderEqual and splitOrderByItemIndexes compute tip and balanced remainders`() {
        val items = listOf(
            PosOrderItem(productId = "p1", sku = "P1", description = "Pizza Margarita", quantity = 1.0, unitPriceUsd = 10.0, ivaPercent = 16, lineTotalUsd = 10.0),
            PosOrderItem(productId = "p2", sku = "P2", description = "Cerveza Artesanal", quantity = 2.0, unitPriceUsd = 5.0, ivaPercent = 16, lineTotalUsd = 10.0)
        )
        val totals = PosCalculator.computeOrderTotals(items, ticketDiscountPercent = 0.0, tipPercent = 10.0, bcvRate = 50.0)
        // Sub = 20.0, IVA = 3.20, Tip = 2.00, Total = 25.20
        assertEquals(20.0, totals.subtotalUsd, 0.001)
        assertEquals(3.20, totals.ivaUsd, 0.001)
        assertEquals(2.00, totals.tipUsd, 0.001)
        assertEquals(25.20, totals.totalUsd, 0.001)

        val order = PosOrder(
            items = items.map { it.toMap() },
            subtotalUsd = totals.subtotalUsd,
            ivaUsd = totals.ivaUsd,
            tipUsd = totals.tipUsd,
            totalUsd = totals.totalUsd,
            bcvRate = 50.0
        )

        val equal3 = PosCalculator.splitOrderEqual(order, 3)
        assertEquals(3, equal3.size)
        assertEquals(25.20, equal3.sumOf { it.totalUsd }, 0.01)

        val (subA, subRest) = PosCalculator.splitOrderByItemIndexes(order, setOf(0), tipPercent = 10.0)
        assertEquals(12.60, subA.totalUsd, 0.001)
        assertEquals(12.60, subRest.totalUsd, 0.001)
    }

    @Test
    fun `explodeOrderStockDeductions expands BOM recipes with UOM and scrap while keeping direct items as SALIDA_POS`() {
        val coffeeGrain = Product(id = "ing_coffee", sku = "MP-CAF", description = "Café en Grano", uom = "KG", baseUom = "GR", purchaseToBaseFactor = 1000.0, currentStock = 2000.0)
        val milk = Product(id = "ing_milk", sku = "MP-LEC", description = "Leche Completa", uom = "L", baseUom = "ML", currentStock = 5000.0)
        val latte = Product(id = "prod_latte", sku = "CAF-LAT", description = "Latte", uom = "UND", baseUom = "UND", salesToBaseFactor = 1.0, currentStock = 0.0)
        val bottle = Product(id = "prod_ron", sku = "LIC-RON", description = "Ron Añejo", uom = "BOT", baseUom = "BOT", salesToBaseFactor = 1.0, currentStock = 12.0)

        val latteBom = BomFormula(
            id = "bom_latte",
            bomCode = "BOM-LAT-01",
            outputProductId = "prod_latte",
            outputQty = 1.0,
            active = true,
            ingredients = listOf(
                BomIngredient(productId = "ing_coffee", productSku = "MP-CAF", productName = "Café en Grano", quantity = 18.0, uom = "GR", baseQuantity = 18.0, scrapAllowancePercent = 10.0).toMap(),
                BomIngredient(productId = "ing_milk", productSku = "MP-LEC", productName = "Leche Completa", quantity = 200.0, uom = "ML", baseQuantity = 200.0, scrapAllowancePercent = 0.0).toMap()
            )
        )

        val deductions = PosCalculator.explodeOrderStockDeductions(
            items = listOf(
                PosOrderItem(productId = "prod_latte", sku = "CAF-LAT", description = "Latte", quantity = 3.0),
                PosOrderItem(productId = "prod_ron", sku = "LIC-RON", description = "Ron Añejo", quantity = 2.0)
            ),
            autoDeductBom = true,
            bomsByProductId = mapOf("prod_latte" to latteBom),
            productsById = mapOf(
                "ing_coffee" to coffeeGrain,
                "ing_milk" to milk,
                "prod_latte" to latte,
                "prod_ron" to bottle
            )
        )

        val coffeeDed = deductions.first { it.productId == "ing_coffee" }
        assertEquals(MovementType.SALIDA_RECETA_POS.code, coffeeDed.movementType)
        // 3 lattes * 18g * 1.10 scrap = 59.4g
        assertEquals(59.4, coffeeDed.baseQty, 0.001)

        val milkDed = deductions.first { it.productId == "ing_milk" }
        assertEquals(600.0, milkDed.baseQty, 0.001)

        val ronDed = deductions.first { it.productId == "prod_ron" }
        assertEquals(MovementType.SALIDA_POS.code, ronDed.movementType)
        assertEquals(2.0, ronDed.baseQty, 0.001)
    }

    @Test
    fun `explodeOrderStockDeductions merges direct sale and BOM ingredient for same productId`() {
        val milk = Product(id = "ing_milk", sku = "MP-LEC", description = "Leche Completa", uom = "ML", baseUom = "ML", salesToBaseFactor = 250.0, currentStock = 5000.0)
        val latte = Product(id = "prod_latte", sku = "CAF-LAT", description = "Latte", uom = "UND", baseUom = "UND", salesToBaseFactor = 1.0, currentStock = 0.0)
        val latteBom = BomFormula(
            id = "bom_latte",
            bomCode = "BOM-LAT-01",
            outputProductId = "prod_latte",
            outputQty = 1.0,
            active = true,
            ingredients = listOf(
                BomIngredient(productId = "ing_milk", productSku = "MP-LEC", productName = "Leche Completa", quantity = 200.0, uom = "ML", baseQuantity = 200.0, scrapAllowancePercent = 0.0).toMap()
            )
        )

        val deductions = PosCalculator.explodeOrderStockDeductions(
            items = listOf(
                PosOrderItem(productId = "prod_latte", sku = "CAF-LAT", description = "Latte", quantity = 2.0),
                PosOrderItem(productId = "ing_milk", sku = "MP-LEC", description = "Leche Completa", quantity = 1.0)
            ),
            autoDeductBom = true,
            bomsByProductId = mapOf("prod_latte" to latteBom),
            productsById = mapOf("ing_milk" to milk, "prod_latte" to latte)
        )

        assertEquals(1, deductions.size)
        assertEquals("ing_milk", deductions[0].productId)
        assertEquals(650.0, deductions[0].baseQty, 0.001)
    }

    @Test
    fun `computeShiftCloseSummary reconciles opening float, collected methods, change, and surplus or shortage`() {
        val shift = PosShift(
            id = "shift_1",
            shiftCode = "CAJA-2026-0001",
            openingCashUsd = 50.0,
            openingCashBs = 500.0,
            bcvRateAtOpen = 50.0
        )
        val paidOrder = PosOrder(
            shiftId = "shift_1",
            totalUsd = 20.0,
            bcvRate = 50.0,
            changeUsd = 5.0,
            changeBs = 0.0,
            status = PosOrderStatus.COBRADA.code,
            payments = listOf(
                PosPaymentLine(method = PosPaymentMethod.EFECTIVO_USD.code, amountUsd = 15.0).toMap(),
                PosPaymentLine(method = PosPaymentMethod.PAGO_MOVIL.code, amountUsd = 10.0, amountBs = 500.0, reference = "1234").toMap()
            )
        )
        val voidedOrder = PosOrder(
            shiftId = "shift_1",
            totalUsd = 8.0,
            status = PosOrderStatus.ANULADA.code
        )

        // Expected Cash USD drawer = 50 (open) + 15 (collected) - 5 (change) = 60.0 USD
        // Expected Cash Bs drawer = 500 (open) + 0 - 0 = 500.0 Bs
        // Expected Pago Movil = 500.0 Bs
        val summary = PosCalculator.computeShiftCloseSummary(
            shift = shift,
            shiftOrders = listOf(paidOrder, voidedOrder),
            declaredTotals = mapOf(
                PosPaymentMethod.EFECTIVO_USD.code to 62.0, // +2.00 surplus USD
                PosPaymentMethod.EFECTIVO_BS.code to 450.0, // -50.00 shortage Bs
                PosPaymentMethod.PAGO_MOVIL.code to 500.0
            )
        )

        assertEquals(1, summary.ticketsCount)
        assertEquals(1, summary.voidedCount)
        assertEquals(20.0, summary.grossSalesUsd, 0.001)
        assertEquals(60.0, summary.expectedCashUsdDrawer, 0.001)
        assertEquals(500.0, summary.expectedCashBsDrawer, 0.001)
        assertEquals(2.0, summary.differenceUsd, 0.001)
        assertEquals(-50.0, summary.differenceBs, 0.001)
    }
}
