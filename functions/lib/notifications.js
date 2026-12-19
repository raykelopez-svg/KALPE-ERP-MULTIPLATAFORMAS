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
exports.onPurchaseRequestPending = exports.onJoinRequestCreated = exports.onMarketConnectionChanged = exports.onMarketQuoteSubmitted = exports.onMarketRfqCreated = exports.onMarketOrderChanged = void 0;
const firestore_1 = require("firebase-functions/v2/firestore");
const logger = __importStar(require("firebase-functions/logger"));
const config_1 = require("./config");
async function resolveBuyerWorkspaceNotifyUids(buyerWorkspaceId) {
    if (!buyerWorkspaceId)
        return [];
    const db = (0, config_1.getDb)();
    const wsDoc = await db.collection("workspaces").doc(buyerWorkspaceId).get();
    if (!wsDoc.exists) {
        // Personal workspace uses uid as workspaceId
        return [buyerWorkspaceId];
    }
    const ownerUid = wsDoc.get("ownerUid");
    const memberRoles = (wsDoc.get("memberRoles") ?? {});
    const blockedUids = new Set((wsDoc.get("blockedUids") ?? []));
    const recipients = new Set();
    if (typeof ownerUid === "string" && !blockedUids.has(ownerUid)) {
        recipients.add(ownerUid);
    }
    for (const [uid, role] of Object.entries(memberRoles)) {
        if (!blockedUids.has(uid) &&
            (role === "GERENCIA" || role === "COMPRAS" || role === "ADMINISTRACION")) {
            recipients.add(uid);
        }
    }
    return Array.from(recipients);
}
/**
 * 1. Push notifications for Kálpe Market B2B orders lifecycle.
 */
exports.onMarketOrderChanged = (0, firestore_1.onDocumentWritten)({
    region: config_1.REGION,
    database: config_1.DATABASE_ID,
    document: "market_orders/{orderId}",
}, async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!after)
        return;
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
            await (0, config_1.sendPushToUids)([vendorOwnerUid], {
                title: `Nueva Orden B2B ${orderCode}`,
                body: `${buyerName} envió una orden por $${Number(after.totalUsd ?? 0).toFixed(2)}.`,
                channelId: "kalpe_market",
                route: "MARKET_VENDOR_ORDERS",
                entityId: orderId,
            });
        }
        return;
    }
    if (newStatus === oldStatus)
        return;
    const buyerUids = await resolveBuyerWorkspaceNotifyUids(buyerWorkspaceId);
    const statusLabelMap = {
        ACEPTADA_PROVEEDOR: `${vendorName} aceptó la orden ${orderCode}.`,
        RECHAZADA_PROVEEDOR: `${vendorName} rechazó la orden ${orderCode}.`,
        EN_DESPACHO: `${vendorName} marcó la orden ${orderCode} en despacho.`,
        ENTREGADA: `La orden ${orderCode} fue entregada por ${vendorName}.`,
        FACTURADA: `${vendorName} emitió factura para la orden ${orderCode}.`,
        CANCELADA: `La orden ${orderCode} fue cancelada.`,
    };
    const msg = statusLabelMap[newStatus];
    if (msg && buyerUids.length > 0) {
        await (0, config_1.sendPushToUids)(buyerUids, {
            title: `Actualización Kálpe Market • ${orderCode}`,
            body: msg,
            channelId: "kalpe_market",
            route: "MARKET_BUYER_ORDERS",
            entityId: orderId,
        });
    }
});
/**
 * 2. Push notifications to invited vendors on new RFQ publication.
 */
exports.onMarketRfqCreated = (0, firestore_1.onDocumentCreated)({
    region: config_1.REGION,
    database: config_1.DATABASE_ID,
    document: "market_rfqs/{rfqId}",
}, async (event) => {
    const data = event.data?.data();
    if (!data)
        return;
    const rfqId = event.params.rfqId;
    const invitedUids = (data.invitedVendorOwnerUids ?? []);
    if (!Array.isArray(invitedUids) || invitedUids.length === 0)
        return;
    const rfqCode = String(data.rfqCode ?? rfqId);
    const title = String(data.title ?? "Solicitud de cotización");
    const buyerName = String(data.buyerName ?? "Una empresa en Kálpe");
    await (0, config_1.sendPushToUids)(invitedUids, {
        title: `Nueva RFQ ${rfqCode}`,
        body: `${buyerName} solicita cotización: ${title}.`,
        channelId: "kalpe_market",
        route: "MARKET_VENDOR_RFQS",
        entityId: rfqId,
    });
});
/**
 * 3. Push notifications to buyer when a vendor submits a quote on an RFQ.
 */
exports.onMarketQuoteSubmitted = (0, firestore_1.onDocumentCreated)({
    region: config_1.REGION,
    database: config_1.DATABASE_ID,
    document: "market_rfqs/{rfqId}/quotes/{quoteId}",
}, async (event) => {
    const quote = event.data?.data();
    if (!quote)
        return;
    const rfqId = event.params.rfqId;
    const db = (0, config_1.getDb)();
    const rfqDoc = await db.collection("market_rfqs").doc(rfqId).get();
    if (!rfqDoc.exists)
        return;
    const buyerWorkspaceId = String(rfqDoc.get("buyerWorkspaceId") ?? "");
    const rfqCode = String(rfqDoc.get("rfqCode") ?? rfqId);
    const vendorName = String(quote.vendorName ?? "Un proveedor");
    const totalUsd = Number(quote.totalUsd ?? 0);
    const recipients = await resolveBuyerWorkspaceNotifyUids(buyerWorkspaceId);
    if (recipients.length === 0)
        return;
    await (0, config_1.sendPushToUids)(recipients, {
        title: `Nueva oferta recibida • ${rfqCode}`,
        body: `${vendorName} cotizó por $${totalUsd.toFixed(2)}.`,
        channelId: "kalpe_market",
        route: "MARKET_BUYER_RFQS",
        entityId: rfqId,
    });
});
/**
 * 4. Push notifications on VIP / B2B connection status transitions.
 */
exports.onMarketConnectionChanged = (0, firestore_1.onDocumentWritten)({
    region: config_1.REGION,
    database: config_1.DATABASE_ID,
    document: "market_connections/{connectionId}",
}, async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!after)
        return;
    const oldStatus = before ? String(before.status ?? "") : "";
    const newStatus = String(after.status ?? "");
    if (oldStatus === newStatus)
        return;
    const connectionId = event.params.connectionId;
    const vendorOwnerUid = String(after.vendorOwnerUid ?? "");
    const buyerWorkspaceId = String(after.buyerWorkspaceId ?? "");
    const buyerName = String(after.buyerName ?? "Empresa compradora");
    const vendorName = String(after.vendorName ?? "Proveedor");
    if (newStatus === "SOLICITUD_VIP" && vendorOwnerUid) {
        await (0, config_1.sendPushToUids)([vendorOwnerUid], {
            title: "Solicitud de Cliente VIP",
            body: `${buyerName} solicita tarifa preferencial VIP en Kálpe Market.`,
            channelId: "kalpe_market",
            route: "MARKET_VENDOR_CONNECTIONS",
            entityId: connectionId,
        });
    }
    else if (newStatus === "VIP_APROBADO") {
        const buyerUids = await resolveBuyerWorkspaceNotifyUids(buyerWorkspaceId);
        await (0, config_1.sendPushToUids)(buyerUids, {
            title: "Acceso VIP Aprobado",
            body: `${vendorName} aprobó tu cuenta VIP con descuento especial.`,
            channelId: "kalpe_market",
            route: "MARKET_EXPLORER",
            entityId: connectionId,
        });
    }
});
/**
 * 5. Push notifications to workspace owner when a collaborator requests access.
 */
exports.onJoinRequestCreated = (0, firestore_1.onDocumentCreated)({
    region: config_1.REGION,
    database: config_1.DATABASE_ID,
    document: "join_requests/{requestId}",
}, async (event) => {
    const data = event.data?.data();
    if (!data)
        return;
    const ownerUid = String(data.workspaceOwnerUid ?? "");
    if (!ownerUid)
        return;
    const applicantName = String(data.applicantName ?? "Un colaborador");
    const workspaceName = String(data.workspaceName ?? "tu espacio");
    await (0, config_1.sendPushToUids)([ownerUid], {
        title: "Nueva solicitud de acceso",
        body: `${applicantName} solicita unirse a ${workspaceName}.`,
        channelId: "kalpe_erp_approvals",
        route: "TEAM_AUDIT",
        entityId: event.params.requestId,
    });
});
/**
 * 6. Push notifications to GERENCIA when a purchase request awaits approval.
 */
exports.onPurchaseRequestPending = (0, firestore_1.onDocumentCreated)({
    region: config_1.REGION,
    database: config_1.DATABASE_ID,
    document: "workspaces/{workspaceId}/purchase_requests/{requestId}",
}, async (event) => {
    const data = event.data?.data();
    if (!data)
        return;
    if (String(data.status ?? "") !== "PENDIENTE")
        return;
    const workspaceId = event.params.workspaceId;
    const db = (0, config_1.getDb)();
    try {
        const wsDoc = await db.collection("workspaces").doc(workspaceId).get();
        if (!wsDoc.exists)
            return;
        const ownerUid = String(wsDoc.get("ownerUid") ?? "");
        const memberRoles = (wsDoc.get("memberRoles") ?? {});
        const blockedUids = new Set((wsDoc.get("blockedUids") ?? []));
        const gerenciaUids = new Set();
        if (ownerUid && !blockedUids.has(ownerUid))
            gerenciaUids.add(ownerUid);
        for (const [uid, role] of Object.entries(memberRoles)) {
            if (role === "GERENCIA" && !blockedUids.has(uid)) {
                gerenciaUids.add(uid);
            }
        }
        const code = String(data.code ?? event.params.requestId);
        const totalUsd = Number(data.totalUsd ?? 0);
        await (0, config_1.sendPushToUids)(Array.from(gerenciaUids), {
            title: `Orden pendiente de aprobación • ${code}`,
            body: `Total estimado: $${totalUsd.toFixed(2)}. Requiere firma de Gerencia.`,
            channelId: "kalpe_erp_approvals",
            route: "PURCHASES",
            entityId: event.params.requestId,
        });
    }
    catch (err) {
        logger.warn("onPurchaseRequestPending notification failed", {
            workspaceId,
            err,
        });
    }
});
//# sourceMappingURL=notifications.js.map