import { onCall, HttpsError } from "firebase-functions/v2/https";
import { FieldValue } from "firebase-admin/firestore";
import {
  REGION,
  assertSuperAdmin,
  getDb,
  sendPushToUids,
} from "./config";
import { computeTrustScoreValue } from "./trustScore";

const VALID_VENDOR_STATUSES = new Set(["PENDIENTE", "VERIFICADO", "SUSPENDIDO"]);
const VALID_PLAN_TIERS = new Set(["FREE", "PRO", "ENTERPRISE"]);

const PLAN_LIMITS: Record<
  string,
  { maxCompanies: number; maxMembers: number; maxMonthlyRfqs: number }
> = {
  FREE: { maxCompanies: 1, maxMembers: 5, maxMonthlyRfqs: 15 },
  PRO: { maxCompanies: 5, maxMembers: 25, maxMonthlyRfqs: 150 },
  ENTERPRISE: { maxCompanies: 50, maxMembers: 200, maxMonthlyRfqs: 2000 },
};

/**
 * Super-Admin callable: Verify, reset to pending, or suspend a Kálpe Market vendor,
 * synchronize `vendorVerified` across active listings, recompute Trust Score, and log audit.
 */
export const adminVerifyVendor = onCall({ region: REGION }, async (request) => {
  const adminUid = assertSuperAdmin(request);
  const vendorId = String(request.data?.vendorId ?? "").trim();
  const status = String(request.data?.status ?? "").trim().toUpperCase();
  const reason = String(request.data?.reason ?? "").trim().slice(0, 300);

  if (!vendorId || !VALID_VENDOR_STATUSES.has(status)) {
    throw new HttpsError(
      "invalid-argument",
      "Debes indicar vendorId y un estado válido (PENDIENTE, VERIFICADO, SUSPENDIDO)."
    );
  }

  const db = getDb();
  const vendorRef = db.collection("market_vendors").doc(vendorId);
  const vendorSnap = await vendorRef.get();
  if (!vendorSnap.exists) {
    throw new HttpsError("not-found", "Proveedor no encontrado.");
  }

  const completedOrdersCount = Number(vendorSnap.get("completedOrdersCount") ?? 0);
  const onTimeRatePercent = Number(vendorSnap.get("onTimeRatePercent") ?? 100);
  const newTrustScore = computeTrustScoreValue({
    verifiedStatus: status,
    completedOrdersCount,
    onTimeRatePercent,
    ratedOrdersCount: completedOrdersCount,
  });

  await vendorRef.update({
    verifiedStatus: status,
    trustScore: newTrustScore,
    active: status !== "SUSPENDIDO",
    updatedAt: FieldValue.serverTimestamp(),
  });

  // Synchronize vendorVerified flag across listings in batches of 400
  const listingsSnap = await db
    .collection("market_listings")
    .where("vendorId", "==", vendorId)
    .get();
  const isVerified = status === "VERIFICADO";
  for (let i = 0; i < listingsSnap.docs.length; i += 400) {
    const batch = db.batch();
    listingsSnap.docs.slice(i, i + 400).forEach((doc) => {
      batch.update(doc.ref, {
        vendorVerified: isVerified,
        active: status === "SUSPENDIDO" ? false : doc.get("active"),
        updatedAt: FieldValue.serverTimestamp(),
      });
    });
    await batch.commit();
  }

  await db.collection("platform_audit_logs").add({
    action: "ADMIN_VERIFY_VENDOR",
    adminUid,
    targetId: vendorId,
    newStatus: status,
    reason,
    createdAt: FieldValue.serverTimestamp(),
  });

  const ownerUid = String(vendorSnap.get("ownerUid") ?? "");
  if (ownerUid) {
    await sendPushToUids([ownerUid], {
      title:
        status === "VERIFICADO"
          ? "¡Tu empresa fue verificada en Kálpe Market!"
          : `Estado de proveedor actualizado: ${status}`,
      body:
        reason ||
        `El sello de verificación de ${String(
          vendorSnap.get("companyName") ?? "tu perfil"
        )} ahora es ${status}.`,
      channelId: "kalpe_market",
      route: "MARKET_VENDOR_PORTAL",
      entityId: vendorId,
    });
  }

  return {
    ok: true,
    vendorId,
    verifiedStatus: status,
    trustScore: newTrustScore,
    updatedListingsCount: listingsSnap.size,
  };
});

/**
 * Super-Admin callable: Assign SaaS plan tier (FREE / PRO / ENTERPRISE) to a workspace or vendor.
 */
export const adminSetWorkspacePlan = onCall(
  { region: REGION },
  async (request) => {
    const adminUid = assertSuperAdmin(request);
    const targetId = String(request.data?.targetId ?? "").trim();
    const targetType = String(request.data?.targetType ?? "WORKSPACE")
      .trim()
      .toUpperCase();
    const planTier = String(request.data?.planTier ?? "")
      .trim()
      .toUpperCase();
    const notes = String(request.data?.notes ?? "").trim().slice(0, 300);

    if (!targetId || !VALID_PLAN_TIERS.has(planTier)) {
      throw new HttpsError(
        "invalid-argument",
        "Debes indicar targetId y planTier (FREE, PRO o ENTERPRISE)."
      );
    }

    const db = getDb();
    const collectionName =
      targetType === "VENDOR" ? "market_vendors" : "workspaces";
    const docRef = db.collection(collectionName).doc(targetId);
    const snap = await docRef.get();
    if (!snap.exists) {
      throw new HttpsError("not-found", "Registro destino no encontrado.");
    }

    const limits = PLAN_LIMITS[planTier];
    const updatePayload: Record<string, unknown> = {
      planTier,
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (targetType !== "VENDOR") {
      updatePayload.planLimits = limits;
    }
    await docRef.update(updatePayload);

    await db.collection("platform_audit_logs").add({
      action: "ADMIN_SET_PLAN",
      adminUid,
      targetType,
      targetId,
      planTier,
      notes,
      createdAt: FieldValue.serverTimestamp(),
    });

    return {
      ok: true,
      targetType,
      targetId,
      planTier,
      limits,
    };
  }
);

/**
 * Super-Admin callable: Returns live platform metrics, recent workspaces, and vendors.
 */
export const adminGetPlatformOverview = onCall(
  { region: REGION },
  async (request) => {
    assertSuperAdmin(request);
    const db = getDb();

    const [vendorsSnap, workspacesSnap, ordersSnap, bcvDoc] = await Promise.all([
      db.collection("market_vendors").orderBy("updatedAt", "desc").limit(100).get(),
      db.collection("workspaces").orderBy("updatedAt", "desc").limit(100).get(),
      db.collection("market_orders").count().get(),
      db.collection("platform_config").doc("bcv_rate").get(),
    ]);

    const vendors = vendorsSnap.docs.map((doc) => ({
      id: doc.id,
      companyName: String(doc.get("companyName") ?? ""),
      rif: String(doc.get("rif") ?? ""),
      verifiedStatus: String(doc.get("verifiedStatus") ?? "PENDIENTE"),
      trustScore: Number(doc.get("trustScore") ?? 500),
      planTier: String(doc.get("planTier") ?? "FREE"),
      completedOrdersCount: Number(doc.get("completedOrdersCount") ?? 0),
    }));

    const workspaces = workspacesSnap.docs.map((doc) => ({
      id: doc.id,
      name: String(doc.get("name") ?? ""),
      ownerName: String(doc.get("ownerName") ?? ""),
      memberCount: Array.isArray(doc.get("memberUids"))
        ? (doc.get("memberUids") as unknown[]).length
        : 0,
      planTier: String(doc.get("planTier") ?? "FREE"),
      active: Boolean(doc.get("active") ?? true),
    }));

    return {
      totalVendors: vendors.length,
      pendingVendors: vendors.filter((v) => v.verifiedStatus === "PENDIENTE").length,
      verifiedVendors: vendors.filter((v) => v.verifiedStatus === "VERIFICADO").length,
      totalWorkspaces: workspaces.length,
      totalMarketOrders: ordersSnap.data().count,
      bcvRate: bcvDoc.exists ? Number(bcvDoc.get("rate") ?? 0) : 0,
      bcvUpdatedDate: bcvDoc.exists ? String(bcvDoc.get("effectiveDate") ?? "") : "",
      vendors,
      workspaces,
    };
  }
);
