"use strict";
var __createBinding = (this && this.__createBinding) || (Object.create ? (function(o, m, k, k2) {
    if (k2 === undefined) k2 = k;
    var desc = Object.getOwnPropertyDescriptor(m, k);
    if (!desc || ("get" in desc ? !m.__esModule : desc.writable || desc.configurable)) {
      desc = { enumerable: true, get: function() { return m[k]; } };
    }
    Object.defineProperty(o, k2, desc);
}) : (function(o, m, k, k2) {
    if (k2 === undefined) k2 = k;
    o[k2] = m[k];
}));
var __setModuleDefault = (this && this.__setModuleDefault) || (Object.create ? (function(o, v) {
    Object.defineProperty(o, "default", { enumerable: true, value: v });
}) : function(o, v) {
    o["default"] = v;
});
var __importStar = (this && this.__importStar) || (function () {
    var ownKeys = function(o) {
        ownKeys = Object.getOwnPropertyNames || function (o) {
            var ar = [];
            for (var k in o) if (Object.prototype.hasOwnProperty.call(o, k)) ar[ar.length] = k;
            return ar;
        };
        return ownKeys(o);
    };
    return function (mod) {
        if (mod && mod.__esModule) return mod;
        var result = {};
        if (mod != null) for (var k = ownKeys(mod), i = 0; i < k.length; i++) if (k[i] !== "default") __createBinding(result, mod, k[i]);
        __setModuleDefault(result, mod);
        return result;
    };
})();
Object.defineProperty(exports, "__esModule", { value: true });
exports.recomputeVendorTrustScore = void 0;
exports.computeTrustScoreValue = computeTrustScoreValue;
const firestore_1 = require("firebase-functions/v2/firestore");
const firestore_2 = require("firebase-admin/firestore");
const logger = __importStar(require("firebase-functions/logger"));
const config_1 = require("./config");
/**
 * Pure Kálpe Trust Score calculator (0..1000).
 * - Base score: 500
 * - Verification bonus: +120 when VERIFICADO, -250 when SUSPENDIDO
 * - Completed orders momentum: up to +180 (log-like curve, saturates around 60 orders)
 * - On-time delivery performance: -150 to +200 based on buyerRatingDeliveredOnTime
 */
function computeTrustScoreValue(params) {
    let score = 500;
    if (params.verifiedStatus === "VERIFICADO") {
        score += 120;
    }
    else if (params.verifiedStatus === "SUSPENDIDO") {
        score -= 250;
    }
    const volumeRatio = Math.min(1, params.completedOrdersCount / 60);
    score += Math.round(volumeRatio * 180);
    if (params.ratedOrdersCount > 0) {
        const centered = (params.onTimeRatePercent - 50) / 50; // -1.0 to +1.0
        const confidence = Math.min(1, params.ratedOrdersCount / 10);
        score += Math.round(centered * 200 * confidence);
    }
    return Math.max(0, Math.min(1000, score));
}
/**
 * Recomputes vendor completedOrdersCount, onTimeRatePercent, and Kálpe Trust Score
 * whenever a market_order enters a completed/rated state.
 */
exports.recomputeVendorTrustScore = (0, firestore_1.onDocumentWritten)({
    region: config_1.REGION,
    database: config_1.DATABASE_ID,
    document: "market_orders/{orderId}",
}, async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!after)
        return;
    const vendorId = String(after.vendorId ?? "");
    if (!vendorId)
        return;
    const relevantStatuses = new Set(["ENTREGADA", "FACTURADA"]);
    const statusChanged = before?.status !== after.status;
    const ratingChanged = before?.buyerRatingDeliveredOnTime !== after.buyerRatingDeliveredOnTime;
    if (!statusChanged && !ratingChanged)
        return;
    if (!relevantStatuses.has(String(after.status ?? "")) &&
        !relevantStatuses.has(String(before?.status ?? "")) &&
        !ratingChanged) {
        return;
    }
    const db = (0, config_1.getDb)();
    const vendorRef = db.collection("market_vendors").doc(vendorId);
    const vendorSnap = await vendorRef.get();
    if (!vendorSnap.exists)
        return;
    const ordersSnap = await db
        .collection("market_orders")
        .where("vendorId", "==", vendorId)
        .where("status", "in", ["ENTREGADA", "FACTURADA"])
        .get();
    let completedCount = 0;
    let ratedCount = 0;
    let onTimeCount = 0;
    ordersSnap.forEach((doc) => {
        completedCount += 1;
        const rated = doc.get("buyerRatingDeliveredOnTime");
        if (typeof rated === "boolean") {
            ratedCount += 1;
            if (rated)
                onTimeCount += 1;
        }
    });
    const onTimeRatePercent = ratedCount > 0 ? Math.round((onTimeCount / ratedCount) * 100) : 100;
    const verifiedStatus = String(vendorSnap.get("verifiedStatus") ?? "PENDIENTE");
    const trustScore = computeTrustScoreValue({
        verifiedStatus,
        completedOrdersCount: completedCount,
        onTimeRatePercent,
        ratedOrdersCount: ratedCount,
    });
    await vendorRef.update({
        completedOrdersCount: completedCount,
        onTimeRatePercent,
        trustScore,
        updatedAt: firestore_2.FieldValue.serverTimestamp(),
    });
    logger.info("Recomputed Kálpe Trust Score", {
        vendorId,
        completedCount,
        onTimeRatePercent,
        trustScore,
    });
});
//# sourceMappingURL=trustScore.js.map