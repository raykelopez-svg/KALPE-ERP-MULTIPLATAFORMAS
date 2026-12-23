import * as admin from "firebase-admin";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { FieldValue } from "firebase-admin/firestore";
import * as logger from "firebase-functions/logger";
import { REGION, assertAuthenticated, getDb } from "./config";

const ALLOWED_DOC_TYPES: Record<string, string> = {
  DELIVERY_NOTE: "NE",
  RETURN_NOTE: "RT",
  PURCHASE_REQUEST: "OC",
  VENDOR_INVOICE: "CXP",
  CLIENT_INVOICE: "FAC",
  MARKET_RFQ: "RFQ",
  MARKET_ORDER: "ORD",
  TRANSPORT_TRIP: "TRP",
  WAREHOUSE_TRANSFER: "TRS",
  PRODUCTION_ORDER: "OP",
  SALES_ORDER: "PED",
  DISPATCH_LOAD: "CARGA",
  POS_SHIFT: "CAJA",
  POS_ORDER: "TK",
};

/**
 * Scheduled job (Mon-Fri 12:00 PM America/Caracas): fetches official BCV rate
 * and stores it in `platform_config/bcv_rate` for instant zero-scraping client reads.
 */
export const syncDailyBcvRate = onSchedule(
  {
    region: REGION,
    schedule: "0 12 * * 1-5",
    timeZone: "America/Caracas",
    retryCount: 2,
  },
  async () => {
    const db = getDb();
    let resolvedRate: number | null = null;
    let source = "dolarapi";

    try {
      const response = await fetch("https://ve.dolarapi.com/v1/dolares/oficial", {
        headers: { "User-Agent": "Kalpe-CloudFunctions/1.0" },
      });
      if (response.ok) {
        const json = (await response.json()) as { promedio?: number };
        if (
          typeof json.promedio === "number" &&
          json.promedio >= 1 &&
          json.promedio <= 100000
        ) {
          resolvedRate = Math.round(json.promedio * 10000) / 10000;
        }
      }
    } catch (err) {
      logger.warn("Primary BCV API failed, trying fallback", { err });
    }

    if (resolvedRate === null) {
      try {
        const fallback = await fetch(
          "https://pydolarve.org/api/v1/dollar?page=bcv",
          { headers: { "User-Agent": "Kalpe-CloudFunctions/1.0" } }
        );
        if (fallback.ok) {
          const json = (await fallback.json()) as {
            monitors?: { usd?: { price?: number } };
          };
          const price = json.monitors?.usd?.price;
          if (typeof price === "number" && price >= 1 && price <= 100000) {
            resolvedRate = Math.round(price * 10000) / 10000;
            source = "pydolarve";
          }
        }
      } catch (err) {
        logger.error("Fallback BCV API failed", { err });
      }
    }

    if (resolvedRate === null) {
      logger.warn("BCV sync skipped: no valid rate returned from providers.");
      return;
    }

    const todayCaracas = new Intl.DateTimeFormat("en-CA", {
      timeZone: "America/Caracas",
    }).format(new Date());

    await db.collection("platform_config").doc("bcv_rate").set(
      {
        rate: resolvedRate,
        currency: "USD_VES",
        source,
        effectiveDate: todayCaracas,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    logger.info("Synced daily BCV rate", { resolvedRate, source, todayCaracas });
  }
);

/**
 * Atomic server-side correlative generator (prevents duplicate NE/OC/FAC/RFQ codes under concurrency).
 */
export const getNextAtomicCorrelative = onCall(
  { region: REGION },
  async (request) => {
    const uid = assertAuthenticated(request);
    const workspaceId = String(request.data?.workspaceId ?? "").trim();
    const docType = String(request.data?.docType ?? "").trim().toUpperCase();
    const customPrefix = String(request.data?.prefix ?? "").trim().toUpperCase();

    if (!ALLOWED_DOC_TYPES[docType]) {
      throw new HttpsError(
        "invalid-argument",
        "Tipo de documento no soportado para correlativo atómico."
      );
    }

    const db = getDb();
    let counterRef;
    if (workspaceId && workspaceId !== uid) {
      const wsSnap = await db.collection("workspaces").doc(workspaceId).get();
      if (!wsSnap.exists) {
        throw new HttpsError("not-found", "Espacio corporativo no encontrado.");
      }
      const memberUids = (wsSnap.get("memberUids") ?? []) as string[];
      const blockedUids = (wsSnap.get("blockedUids") ?? []) as string[];
      if (!memberUids.includes(uid) || blockedUids.includes(uid)) {
        throw new HttpsError(
          "permission-denied",
          "No tienes permiso en este espacio corporativo."
        );
      }
      counterRef = db
        .collection("workspaces")
        .doc(workspaceId)
        .collection("counters")
        .doc(docType);
    } else {
      counterRef = db
        .collection("users")
        .doc(uid)
        .collection("counters")
        .doc(docType);
    }

    const prefix =
      customPrefix && /^[A-Z0-9]{1,8}$/.test(customPrefix)
        ? customPrefix
        : ALLOWED_DOC_TYPES[docType];

    const nextNumber = await db.runTransaction(async (tx) => {
      const snap = await tx.get(counterRef);
      const current = snap.exists ? Number(snap.get("seq") ?? 0) : 0;
      const next = current + 1;
      tx.set(
        counterRef,
        {
          docType,
          prefix,
          seq: next,
          updatedByUid: uid,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      return next;
    });

    const formattedCode = `${prefix}-${String(nextNumber).padStart(6, "0")}`;
    return {
      seq: nextNumber,
      code: formattedCode,
      docType,
    };
  }
);

async function deleteCollectionRecursively(
  db: FirebaseFirestore.Firestore,
  collectionRef: FirebaseFirestore.CollectionReference
): Promise<number> {
  let deleted = 0;
  while (true) {
    const snap = await collectionRef.limit(200).get();
    if (snap.empty) break;
    const batch = db.batch();
    snap.docs.forEach((doc) => batch.delete(doc.ref));
    await batch.commit();
    deleted += snap.size;
  }
  return deleted;
}

/**
 * Google Play User Data Policy compliant account & data deletion callable.
 * Requires explicit confirmation token `"ELIMINAR"` from the authenticated user.
 */
export const deleteUserAccountData = onCall(
  { region: REGION, timeoutSeconds: 180 },
  async (request) => {
    const uid = assertAuthenticated(request);
    const confirmation = String(request.data?.confirmation ?? "")
      .trim()
      .toUpperCase();
    if (confirmation !== "ELIMINAR") {
      throw new HttpsError(
        "invalid-argument",
        "Debes confirmar escribiendo ELIMINAR para borrar tu cuenta."
      );
    }

    const db = getDb();
    let purgedDocs = 0;

    // 0. Guard: prevent orphaning multi-member workspaces owned by this user
    const wsSnap = await db
      .collection("workspaces")
      .where("memberUids", "array-contains", uid)
      .get();
    for (const wsDoc of wsSnap.docs) {
      const ownerUid = String(wsDoc.get("ownerUid") ?? "");
      const members = (wsDoc.get("memberUids") ?? []) as string[];
      if (ownerUid === uid && members.length > 1) {
        throw new HttpsError(
          "failed-precondition",
          `Eres propietario del espacio "${String(wsDoc.get("name") ?? wsDoc.id)}" con ${members.length} miembros activos. Remueve a los demás miembros o elimina el espacio antes de borrar tu cuenta.`
        );
      }
    }

    // 1. Delete all personal subcollections under /users/{uid}
    const userDocRef = db.collection("users").doc(uid);
    const subcollections = await userDocRef.listCollections();
    for (const col of subcollections) {
      purgedDocs += await deleteCollectionRecursively(db, col);
    }
    await userDocRef.delete().catch(() => undefined);

    // 2. Remove user from shared workspaces (delete single-member owned workspaces)
    for (const wsDoc of wsSnap.docs) {
      const ownerUid = String(wsDoc.get("ownerUid") ?? "");
      const members = (wsDoc.get("memberUids") ?? []) as string[];
      if (ownerUid === uid && members.length <= 1) {
        const wsSubs = await wsDoc.ref.listCollections();
        for (const sub of wsSubs) {
          purgedDocs += await deleteCollectionRecursively(db, sub);
        }
        await wsDoc.ref.delete();
        purgedDocs += 1;
      } else if (ownerUid !== uid) {
        await wsDoc.ref.update({
          memberUids: FieldValue.arrayRemove(uid),
          [`memberRoles.${uid}`]: FieldValue.delete(),
          [`memberNames.${uid}`]: FieldValue.delete(),
          [`memberEmails.${uid}`]: FieldValue.delete(),
          updatedAt: FieldValue.serverTimestamp(),
        });
        await wsDoc.ref
          .collection("member_credentials")
          .doc(uid)
          .delete()
          .catch(() => undefined);
      }
    }

    // 3. Deactivate/purge user's Kálpe Market vendor profiles, listings, and connections
    const vendorsSnap = await db
      .collection("market_vendors")
      .where("ownerUid", "==", uid)
      .get();
    for (const vDoc of vendorsSnap.docs) {
      const listingsSnap = await db
        .collection("market_listings")
        .where("vendorId", "==", vDoc.id)
        .get();
      for (let i = 0; i < listingsSnap.docs.length; i += 400) {
        const batch = db.batch();
        listingsSnap.docs.slice(i, i + 400).forEach((l) => batch.delete(l.ref));
        await batch.commit();
        purgedDocs += Math.min(400, listingsSnap.docs.length - i);
      }
      await vDoc.ref.delete();
      purgedDocs += 1;
    }

    const connSnap = await db
      .collection("market_connections")
      .where("vendorOwnerUid", "==", uid)
      .get();
    if (!connSnap.empty) {
      for (let i = 0; i < connSnap.docs.length; i += 400) {
        const batch = db.batch();
        connSnap.docs.slice(i, i + 400).forEach((c) => batch.delete(c.ref));
        await batch.commit();
        purgedDocs += Math.min(400, connSnap.docs.length - i);
      }
    }

    // 4. Delete pending access & legacy join requests authored by this user
    for (const colName of ["workspace_access_requests", "join_requests"]) {
      const reqSnap = await db
        .collection(colName)
        .where("applicantUid", "==", uid)
        .get();
      if (!reqSnap.empty) {
        const batch = db.batch();
        reqSnap.docs.forEach((doc) => batch.delete(doc.ref));
        await batch.commit();
        purgedDocs += reqSnap.size;
      }
    }

    // 5. Delete personal Firebase Storage media under users/{uid}/
    try {
      const bucket = admin.storage().bucket();
      await bucket.deleteFiles({ prefix: `users/${uid}/` });
    } catch (err) {
      logger.warn("Storage cleanup skipped or bucket not initialized", {
        uid,
        err,
      });
    }

    // 6. Delete Firebase Authentication account
    await admin.auth().deleteUser(uid);

    logger.info("Completed user account deletion", { uid, purgedDocs });
    return {
      ok: true,
      purgedDocs,
    };
  }
);
