import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { FieldValue } from "firebase-admin/firestore";
import * as logger from "firebase-functions/logger";
import { DATABASE_ID, REGION, getDb } from "./config";

/**
 * Pure Kálpe Trust Score calculator (0..1000).
 * - Base score: 500
 * - Verification bonus: +120 when VERIFICADO, -250 when SUSPENDIDO
 * - Completed orders momentum: up to +180 (log-like curve, saturates around 60 orders)
 * - On-time delivery performance: -150 to +200 based on buyerRatingDeliveredOnTime
 */
export function computeTrustScoreValue(params: {
  verifiedStatus: string;
  completedOrdersCount: number;
  onTimeRatePercent: number;
  ratedOrdersCount: number;
}): number {
  let score = 500;
  if (params.verifiedStatus === "VERIFICADO") {
    score += 120;
  } else if (params.verifiedStatus === "SUSPENDIDO") {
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
export const recomputeVendorTrustScore = onDocumentWritten(
  {
    region: REGION,
    database: DATABASE_ID,
    document: "market_orders/{orderId}",
  },
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!after) return;

    const vendorId = String(after.vendorId ?? "");
    if (!vendorId) return;

    const relevantStatuses = new Set(["ENTREGADA", "FACTURADA"]);
    const statusChanged = before?.status !== after.status;
    const ratingChanged =
      before?.buyerRatingDeliveredOnTime !== after.buyerRatingDeliveredOnTime;

    if (!statusChanged && !ratingChanged) return;
    if (
      !relevantStatuses.has(String(after.status ?? "")) &&
      !relevantStatuses.has(String(before?.status ?? "")) &&
      !ratingChanged
    ) {
      return;
    }

    const db = getDb();
    const vendorRef = db.collection("market_vendors").doc(vendorId);
    const vendorSnap = await vendorRef.get();
    if (!vendorSnap.exists) return;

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
        if (rated) onTimeCount += 1;
      }
    });

    const onTimeRatePercent =
      ratedCount > 0 ? Math.round((onTimeCount / ratedCount) * 100) : 100;
    const verifiedStatus = String(
      vendorSnap.get("verifiedStatus") ?? "PENDIENTE"
    );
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
      updatedAt: FieldValue.serverTimestamp(),
    });

    logger.info("Recomputed Kálpe Trust Score", {
      vendorId,
      completedCount,
      onTimeRatePercent,
      trustScore,
    });
  }
);
