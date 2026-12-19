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
exports.deleteUserAccountData = exports.getNextAtomicCorrelative = exports.syncDailyBcvRate = void 0;
const admin = __importStar(require("firebase-admin"));
const https_1 = require("firebase-functions/v2/https");
const scheduler_1 = require("firebase-functions/v2/scheduler");
const firestore_1 = require("firebase-admin/firestore");
const logger = __importStar(require("firebase-functions/logger"));
const config_1 = require("./config");
const ALLOWED_DOC_TYPES = {
    DELIVERY_NOTE: "NE",
    RETURN_NOTE: "RT",
    PURCHASE_REQUEST: "OC",
    VENDOR_INVOICE: "CXP",
    CLIENT_INVOICE: "FAC",
    MARKET_RFQ: "RFQ",
    MARKET_ORDER: "ORD",
    TRANSPORT_TRIP: "TRP",
};
/**
 * Scheduled job (Mon-Fri 12:00 PM America/Caracas): fetches official BCV rate
 * and stores it in `platform_config/bcv_rate` for instant zero-scraping client reads.
 */
exports.syncDailyBcvRate = (0, scheduler_1.onSchedule)({
    region: config_1.REGION,
    schedule: "0 12 * * 1-5",
    timeZone: "America/Caracas",
    retryCount: 2,
}, async () => {
    const db = (0, config_1.getDb)();
    let resolvedRate = null;
    let source = "dolarapi";
    try {
        const response = await fetch("https://ve.dolarapi.com/v1/dolares/oficial", {
            headers: { "User-Agent": "Kalpe-CloudFunctions/1.0" },
        });
        if (response.ok) {
            const json = (await response.json());
            if (typeof json.promedio === "number" &&
                json.promedio >= 1 &&
                json.promedio <= 100000) {
                resolvedRate = Math.round(json.promedio * 10000) / 10000;
            }
        }
    }
    catch (err) {
        logger.warn("Primary BCV API failed, trying fallback", { err });
    }
    if (resolvedRate === null) {
        try {
            const fallback = await fetch("https://pydolarve.org/api/v1/dollar?page=bcv", { headers: { "User-Agent": "Kalpe-CloudFunctions/1.0" } });
            if (fallback.ok) {
                const json = (await fallback.json());
                const price = json.monitors?.usd?.price;
                if (typeof price === "number" && price >= 1 && price <= 100000) {
                    resolvedRate = Math.round(price * 10000) / 10000;
                    source = "pydolarve";
                }
            }
        }
        catch (err) {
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
    await db.collection("platform_config").doc("bcv_rate").set({
        rate: resolvedRate,
        currency: "USD_VES",
        source,
        effectiveDate: todayCaracas,
        updatedAt: firestore_1.FieldValue.serverTimestamp(),
    }, { merge: true });
    logger.info("Synced daily BCV rate", { resolvedRate, source, todayCaracas });
});
/**
 * Atomic server-side correlative generator (prevents duplicate NE/OC/FAC/RFQ codes under concurrency).
 */
exports.getNextAtomicCorrelative = (0, https_1.onCall)({ region: config_1.REGION }, async (request) => {
    const uid = (0, config_1.assertAuthenticated)(request);
    const workspaceId = String(request.data?.workspaceId ?? "").trim();
    const docType = String(request.data?.docType ?? "").trim().toUpperCase();
    const customPrefix = String(request.data?.prefix ?? "").trim().toUpperCase();
    if (!ALLOWED_DOC_TYPES[docType]) {
        throw new https_1.HttpsError("invalid-argument", "Tipo de documento no soportado para correlativo atómico.");
    }
    const db = (0, config_1.getDb)();
    let counterRef;
    if (workspaceId && workspaceId !== uid) {
        const wsSnap = await db.collection("workspaces").doc(workspaceId).get();
        if (!wsSnap.exists) {
            throw new https_1.HttpsError("not-found", "Espacio corporativo no encontrado.");
        }
        const memberUids = (wsSnap.get("memberUids") ?? []);
        const blockedUids = (wsSnap.get("blockedUids") ?? []);
        if (!memberUids.includes(uid) || blockedUids.includes(uid)) {
            throw new https_1.HttpsError("permission-denied", "No tienes permiso en este espacio corporativo.");
        }
        counterRef = db
            .collection("workspaces")
            .doc(workspaceId)
            .collection("counters")
            .doc(docType);
    }
    else {
        counterRef = db
            .collection("users")
            .doc(uid)
            .collection("counters")
            .doc(docType);
    }
    const prefix = customPrefix && /^[A-Z0-9]{1,8}$/.test(customPrefix)
        ? customPrefix
        : ALLOWED_DOC_TYPES[docType];
    const nextNumber = await db.runTransaction(async (tx) => {
        const snap = await tx.get(counterRef);
        const current = snap.exists ? Number(snap.get("seq") ?? 0) : 0;
        const next = current + 1;
        tx.set(counterRef, {
            docType,
            prefix,
            seq: next,
            updatedByUid: uid,
            updatedAt: firestore_1.FieldValue.serverTimestamp(),
        }, { merge: true });
        return next;
    });
    const formattedCode = `${prefix}-${String(nextNumber).padStart(6, "0")}`;
    return {
        seq: nextNumber,
        code: formattedCode,
        docType,
    };
});
async function deleteCollectionRecursively(db, collectionRef) {
    let deleted = 0;
    while (true) {
        const snap = await collectionRef.limit(200).get();
        if (snap.empty)
            break;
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
exports.deleteUserAccountData = (0, https_1.onCall)({ region: config_1.REGION, timeoutSeconds: 180 }, async (request) => {
    const uid = (0, config_1.assertAuthenticated)(request);
    const confirmation = String(request.data?.confirmation ?? "")
        .trim()
        .toUpperCase();
    if (confirmation !== "ELIMINAR") {
        throw new https_1.HttpsError("invalid-argument", "Debes confirmar escribiendo ELIMINAR para borrar tu cuenta.");
    }
    const db = (0, config_1.getDb)();
    let purgedDocs = 0;
    // 1. Delete all personal subcollections under /users/{uid}
    const userDocRef = db.collection("users").doc(uid);
    const subcollections = await userDocRef.listCollections();
    for (const col of subcollections) {
        purgedDocs += await deleteCollectionRecursively(db, col);
    }
    await userDocRef.delete().catch(() => undefined);
    // 2. Remove user from shared workspaces (delete single-member owned workspaces)
    const wsSnap = await db
        .collection("workspaces")
        .where("memberUids", "array-contains", uid)
        .get();
    for (const wsDoc of wsSnap.docs) {
        const ownerUid = String(wsDoc.get("ownerUid") ?? "");
        const members = (wsDoc.get("memberUids") ?? []);
        if (ownerUid === uid && members.length <= 1) {
            const wsSubs = await wsDoc.ref.listCollections();
            for (const sub of wsSubs) {
                purgedDocs += await deleteCollectionRecursively(db, sub);
            }
            await wsDoc.ref.delete();
            purgedDocs += 1;
        }
        else if (ownerUid !== uid) {
            await wsDoc.ref.update({
                memberUids: firestore_1.FieldValue.arrayRemove(uid),
                [`memberRoles.${uid}`]: firestore_1.FieldValue.delete(),
                [`memberNames.${uid}`]: firestore_1.FieldValue.delete(),
                [`memberEmails.${uid}`]: firestore_1.FieldValue.delete(),
                updatedAt: firestore_1.FieldValue.serverTimestamp(),
            });
        }
    }
    // 3. Deactivate/purge user's Kálpe Market vendor profiles and listings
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
    // 4. Delete pending join_requests authored by this user
    const joinSnap = await db
        .collection("join_requests")
        .where("applicantUid", "==", uid)
        .get();
    if (!joinSnap.empty) {
        const batch = db.batch();
        joinSnap.docs.forEach((doc) => batch.delete(doc.ref));
        await batch.commit();
        purgedDocs += joinSnap.size;
    }
    // 5. Delete personal Firebase Storage media under users/{uid}/
    try {
        const bucket = admin.storage().bucket();
        await bucket.deleteFiles({ prefix: `users/${uid}/` });
    }
    catch (err) {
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
});
//# sourceMappingURL=operations.js.map