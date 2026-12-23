import {
  onDocumentCreated,
  onDocumentWritten,
} from "firebase-functions/v2/firestore";
import * as logger from "firebase-functions/logger";
import { DATABASE_ID, REGION, getDb, sendPushToUids } from "./config";

async function resolveBuyerWorkspaceNotifyUids(
  buyerWorkspaceId: string
): Promise<string[]> {
  if (!buyerWorkspaceId) return [];
  const db = getDb();
  const wsDoc = await db.collection("workspaces").doc(buyerWorkspaceId).get();
  if (!wsDoc.exists) {
    // Personal workspace uses uid as workspaceId
    return [buyerWorkspaceId];
  }
  const ownerUid = wsDoc.get("ownerUid");
  const memberRoles = (wsDoc.get("memberRoles") ?? {}) as Record<
    string,
    string
  >;
  const blockedUids = new Set<string>(
    (wsDoc.get("blockedUids") ?? []) as string[]
  );
  const recipients = new Set<string>();
  if (typeof ownerUid === "string" && !blockedUids.has(ownerUid)) {
    recipients.add(ownerUid);
  }
  for (const [uid, role] of Object.entries(memberRoles)) {
    if (
      !blockedUids.has(uid) &&
      (role === "GERENCIA" || role === "COMPRAS" || role === "ADMINISTRACION")
    ) {
      recipients.add(uid);
    }
  }
  return Array.from(recipients);
}

/**
 * 1. Push notifications for Kálpe Market B2B orders lifecycle.
 */
export const onMarketOrderChanged = onDocumentWritten(
  {
    region: REGION,
    database: DATABASE_ID,
    document: "market_orders/{orderId}",
  },
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!after) return;

    const orderId = event.params.orderId;
    const orderCode = String(after.orderCode ?? orderId);
    const vendorOwnerUid = String(after.vendorOwnerUid ?? "");
    const buyerWorkspaceId = String(after.buyerWorkspaceId ?? "");
    const buyerName = String(after.buyerName ?? "Comprador");
    const vendorName = String(after.vendorName ?? "Proveedor");
    const newStatus = String(after.status ?? "");
    const oldStatus = before ? String(before.status ?? "") : "";

    if (!before) {
      if (vendorOwnerUid) {
        await sendPushToUids([vendorOwnerUid], {
          title: `Nueva Orden B2B ${orderCode}`,
          body: `${buyerName} envió una orden por $${Number(
            after.totalUsd ?? 0
          ).toFixed(2)}.`,
          channelId: "kalpe_market",
          route: "MARKET_VENDOR_ORDERS",
          entityId: orderId,
        });
      }
      return;
    }

    if (newStatus === oldStatus) return;

    const buyerUids = await resolveBuyerWorkspaceNotifyUids(buyerWorkspaceId);
    const statusLabelMap: Record<string, string> = {
      ACEPTADA_PROVEEDOR: `${vendorName} aceptó la orden ${orderCode}.`,
      RECHAZADA_PROVEEDOR: `${vendorName} rechazó la orden ${orderCode}.`,
      EN_DESPACHO: `${vendorName} marcó la orden ${orderCode} en despacho.`,
      ENTREGADA: `La orden ${orderCode} fue entregada por ${vendorName}.`,
      FACTURADA: `${vendorName} emitió factura para la orden ${orderCode}.`,
      CANCELADA: `La orden ${orderCode} fue cancelada.`,
    };
    const msg = statusLabelMap[newStatus];
    if (msg && buyerUids.length > 0) {
      await sendPushToUids(buyerUids, {
        title: `Actualización Kálpe Market • ${orderCode}`,
        body: msg,
        channelId: "kalpe_market",
        route: "MARKET_BUYER_ORDERS",
        entityId: orderId,
      });
    }
  }
);

/**
 * 2. Push notifications to invited vendors on new RFQ publication.
 */
export const onMarketRfqCreated = onDocumentCreated(
  {
    region: REGION,
    database: DATABASE_ID,
    document: "market_rfqs/{rfqId}",
  },
  async (event) => {
    const data = event.data?.data();
    if (!data) return;

    const rfqId = event.params.rfqId;
    const invitedUids = (data.invitedVendorOwnerUids ?? []) as string[];
    if (!Array.isArray(invitedUids) || invitedUids.length === 0) return;

    const rfqCode = String(data.rfqCode ?? rfqId);
    const title = String(data.title ?? "Solicitud de cotización");
    const buyerName = String(data.buyerName ?? "Una empresa en Kálpe");

    await sendPushToUids(invitedUids, {
      title: `Nueva RFQ ${rfqCode}`,
      body: `${buyerName} solicita cotización: ${title}.`,
      channelId: "kalpe_market",
      route: "MARKET_VENDOR_RFQS",
      entityId: rfqId,
    });
  }
);

/**
 * 3. Push notifications to buyer when a vendor submits a quote on an RFQ.
 */
export const onMarketQuoteSubmitted = onDocumentCreated(
  {
    region: REGION,
    database: DATABASE_ID,
    document: "market_rfqs/{rfqId}/quotes/{quoteId}",
  },
  async (event) => {
    const quote = event.data?.data();
    if (!quote) return;

    const rfqId = event.params.rfqId;
    const db = getDb();
    const rfqDoc = await db.collection("market_rfqs").doc(rfqId).get();
    if (!rfqDoc.exists) return;

    const buyerWorkspaceId = String(rfqDoc.get("buyerWorkspaceId") ?? "");
    const rfqCode = String(rfqDoc.get("rfqCode") ?? rfqId);
    const vendorName = String(quote.vendorName ?? "Un proveedor");
    const totalUsd = Number(quote.totalUsd ?? 0);

    const recipients = await resolveBuyerWorkspaceNotifyUids(buyerWorkspaceId);
    if (recipients.length === 0) return;

    await sendPushToUids(recipients, {
      title: `Nueva oferta recibida • ${rfqCode}`,
      body: `${vendorName} cotizó por $${totalUsd.toFixed(2)}.`,
      channelId: "kalpe_market",
      route: "MARKET_BUYER_RFQS",
      entityId: rfqId,
    });
  }
);

/**
 * 4. Push notifications on VIP / B2B connection status transitions.
 */
export const onMarketConnectionChanged = onDocumentWritten(
  {
    region: REGION,
    database: DATABASE_ID,
    document: "market_connections/{connectionId}",
  },
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!after) return;

    const oldStatus = before ? String(before.status ?? "") : "";
    const newStatus = String(after.status ?? "");
    if (oldStatus === newStatus) return;

    const connectionId = event.params.connectionId;
    const vendorOwnerUid = String(after.vendorOwnerUid ?? "");
    const buyerWorkspaceId = String(after.buyerWorkspaceId ?? "");
    const buyerName = String(after.buyerName ?? "Empresa compradora");
    const vendorName = String(after.vendorName ?? "Proveedor");

    if (newStatus === "SOLICITUD_VIP" && vendorOwnerUid) {
      await sendPushToUids([vendorOwnerUid], {
        title: "Solicitud de Cliente VIP",
        body: `${buyerName} solicita tarifa preferencial VIP en Kálpe Market.`,
        channelId: "kalpe_market",
        route: "MARKET_VENDOR_CONNECTIONS",
        entityId: connectionId,
      });
    } else if (newStatus === "VIP_APROBADO") {
      const buyerUids = await resolveBuyerWorkspaceNotifyUids(buyerWorkspaceId);
      await sendPushToUids(buyerUids, {
        title: "Acceso VIP Aprobado",
        body: `${vendorName} aprobó tu cuenta VIP con descuento especial.`,
        channelId: "kalpe_market",
        route: "MARKET_EXPLORER",
        entityId: connectionId,
      });
    }
  }
);

/**
 * 5. Push notifications to workspace owner when a collaborator requests access.
 */
export const onJoinRequestCreated = onDocumentCreated(
  {
    region: REGION,
    database: DATABASE_ID,
    document: "workspace_access_requests/{requestId}",
  },
  async (event) => {
    const data = event.data?.data();
    if (!data) return;

    const ownerUid = String(data.ownerUid ?? data.workspaceOwnerUid ?? "");
    if (!ownerUid) return;

    const applicantName = String(data.applicantName ?? "Un colaborador");
    const workspaceName = String(data.workspaceName ?? "tu espacio");

    await sendPushToUids([ownerUid], {
      title: "Nueva solicitud de acceso",
      body: `${applicantName} solicita unirse a ${workspaceName}.`,
      channelId: "kalpe_erp_approvals",
      route: "TEAM_AUDIT",
      entityId: event.params.requestId,
    });
  }
);

/**
 * 6. Push notifications to GERENCIA when a purchase request awaits approval.
 */
export const onPurchaseRequestPending = onDocumentCreated(
  {
    region: REGION,
    database: DATABASE_ID,
    document: "workspaces/{workspaceId}/purchase_requests/{requestId}",
  },
  async (event) => {
    const data = event.data?.data();
    if (!data) return;
    if (String(data.status ?? "") !== "PENDIENTE") return;

    const workspaceId = event.params.workspaceId;
    const db = getDb();
    try {
      const wsDoc = await db.collection("workspaces").doc(workspaceId).get();
      if (!wsDoc.exists) return;

      const ownerUid = String(wsDoc.get("ownerUid") ?? "");
      const memberRoles = (wsDoc.get("memberRoles") ?? {}) as Record<
        string,
        string
      >;
      const blockedUids = new Set<string>(
        (wsDoc.get("blockedUids") ?? []) as string[]
      );
      const gerenciaUids = new Set<string>();
      if (ownerUid && !blockedUids.has(ownerUid)) gerenciaUids.add(ownerUid);
      for (const [uid, role] of Object.entries(memberRoles)) {
        if (role === "GERENCIA" && !blockedUids.has(uid)) {
          gerenciaUids.add(uid);
        }
      }

      const code = String(
        data.requestCode ?? data.code ?? event.params.requestId
      );
      const totalUsd = Number(data.totalUsd ?? 0);
      await sendPushToUids(Array.from(gerenciaUids), {
        title: `Orden pendiente de aprobación • ${code}`,
        body: `Total estimado: $${totalUsd.toFixed(2)}. Requiere firma de Gerencia.`,
        channelId: "kalpe_erp_approvals",
        route: "PURCHASES",
        entityId: event.params.requestId,
      });
    } catch (err) {
      logger.warn("onPurchaseRequestPending notification failed", {
        workspaceId,
        err,
      });
    }
  }
);

/**
 * 7. Push notifications to GERENCIA when an inter-company worker loan awaits approval.
 */
export const onWorkerLoanRequested = onDocumentCreated(
  {
    region: REGION,
    database: DATABASE_ID,
    document: "workspaces/{workspaceId}/worker_loans/{loanId}",
  },
  async (event) => {
    const data = event.data?.data();
    if (!data) return;
    if (String(data.status ?? "") !== "PENDIENTE") return;

    const workspaceId = event.params.workspaceId;
    const db = getDb();
    try {
      const wsDoc = await db.collection("workspaces").doc(workspaceId).get();
      if (!wsDoc.exists) return;

      const ownerUid = String(wsDoc.get("ownerUid") ?? "");
      const memberRoles = (wsDoc.get("memberRoles") ?? {}) as Record<
        string,
        string
      >;
      const blockedUids = new Set<string>(
        (wsDoc.get("blockedUids") ?? []) as string[]
      );
      const gerenciaUids = new Set<string>();
      if (ownerUid && !blockedUids.has(ownerUid)) gerenciaUids.add(ownerUid);
      for (const [uid, role] of Object.entries(memberRoles)) {
        if (role === "GERENCIA" && !blockedUids.has(uid)) {
          gerenciaUids.add(uid);
        }
      }

      const workerName = String(data.workerName ?? "Colaborador");
      const borrowing = String(data.borrowingCompanyName ?? "otra empresa");
      await sendPushToUids(Array.from(gerenciaUids), {
        title: "Solicitud de préstamo inter-empresa",
        body: `${workerName} solicitado por ${borrowing}. Requiere autorización.`,
        channelId: "kalpe_erp_approvals",
        route: "GROUP_LOANS",
        entityId: event.params.loanId,
      });
    } catch (err) {
      logger.warn("onWorkerLoanRequested notification failed", {
        workspaceId,
        err,
      });
    }
  }
);
