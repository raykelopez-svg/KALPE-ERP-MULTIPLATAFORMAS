import * as admin from "firebase-admin";
import { getFirestore, Firestore } from "firebase-admin/firestore";
import { HttpsError, CallableRequest } from "firebase-functions/v2/https";
import * as logger from "firebase-functions/logger";

export const REGION = "us-central1";
export const DATABASE_ID =
  process.env.KALPE_DATABASE_ID ||
  "ai-studio-android-nexuserp-1d2ce68c-daa9-464b-ae98-4b37525eb777";

if (admin.apps.length === 0) {
  admin.initializeApp();
}

let cachedDb: Firestore | null = null;

export function getDb(): Firestore {
  if (!cachedDb) {
    cachedDb = getFirestore(admin.app(), DATABASE_ID);
  }
  return cachedDb;
}

export function assertAuthenticated(request: CallableRequest): string {
  const uid = request.auth?.uid;
  if (!uid) {
    throw new HttpsError("unauthenticated", "Debes iniciar sesión en Kálpe.");
  }
  return uid;
}

export function assertSuperAdmin(request: CallableRequest): string {
  const uid = assertAuthenticated(request);
  const claims = request.auth?.token as Record<string, unknown> | undefined;
  if (claims?.kalpeSuperAdmin !== true) {
    throw new HttpsError(
      "permission-denied",
      "Acceso restringido exclusivamente a Super-Administradores de Kálpe."
    );
  }
  return uid;
}

export interface PushPayload {
  title: string;
  body: string;
  channelId: string;
  route: string;
  entityId?: string;
}

/**
 * Dispatches FCM multicast notifications to all registered devices of the target UIDs
 * and automatically prunes unregistered/expired tokens from Firestore.
 */
export async function sendPushToUids(
  uids: string[],
  payload: PushPayload
): Promise<void> {
  const uniqueUids = Array.from(
    new Set(uids.map((u) => u.trim()).filter((u) => u.length > 0))
  );
  if (uniqueUids.length === 0) return;

  const db = getDb();
  const tokenRefs: Array<{
    uid: string;
    docId: string;
    token: string;
  }> = [];

  for (const uid of uniqueUids) {
    try {
      const snap = await db
        .collection("users")
        .doc(uid)
        .collection("fcm_tokens")
        .where("active", "==", true)
        .limit(10)
        .get();
      snap.forEach((doc) => {
        const token = doc.get("token");
        if (typeof token === "string" && token.length >= 20) {
          tokenRefs.push({ uid, docId: doc.id, token });
        }
      });
    } catch (err) {
      logger.warn("Failed reading fcm_tokens for user", { uid, err });
    }
  }

  if (tokenRefs.length === 0) return;

  const messaging = admin.messaging();
  const batchSize = 500;
  for (let i = 0; i < tokenRefs.length; i += batchSize) {
    const chunk = tokenRefs.slice(i, i + batchSize);
    const response = await messaging.sendEachForMulticast({
      tokens: chunk.map((c) => c.token),
      notification: {
        title: payload.title,
        body: payload.body,
      },
      data: {
        route: payload.route,
        entityId: payload.entityId ?? "",
        channelId: payload.channelId,
      },
      android: {
        priority: "high",
        notification: {
          channelId: payload.channelId,
          sound: "default",
        },
      },
    });

    const staleDeletes: Promise<unknown>[] = [];
    response.responses.forEach((res, idx) => {
      if (!res.success) {
        const code = res.error?.code ?? "";
        if (
          code === "messaging/registration-token-not-registered" ||
          code === "messaging/invalid-registration-token"
        ) {
          const item = chunk[idx];
          staleDeletes.push(
            db
              .collection("users")
              .doc(item.uid)
              .collection("fcm_tokens")
              .doc(item.docId)
              .delete()
              .catch(() => undefined)
          );
        }
      }
    });
    if (staleDeletes.length > 0) {
      await Promise.all(staleDeletes);
    }
  }
}
