const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_erp_001";
const BOB_UID = "bob_erp_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write any NexusERP collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("companies").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("products").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("purchase_requests").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("global").set({
      userId: ALICE_UID,
      bcvRate: 52.5,
      activeCompanyId: "comp_1",
      seeded: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Cross-user isolation: Alice cannot read or modify Bob's ERP data", async () => {
  const created = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).collection("companies").doc("comp_bob").set({
      userId: BOB_UID,
      name: "Grupo Bob, C.A.",
      shortName: "BOB",
      rif: "J-123456789",
      fiscalAddress: "Caracas",
      withholdingAgent: true,
      withholdingPercent: 75,
      warehouseName: "Almacén Central",
      prefixOc: "OC",
      prefixNe: "NE",
      nextNeNumber: 1,
      nextOcNumber: 1,
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("companies").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("companies").doc("comp_bob").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("companies").doc("comp_bob").update({
      shortName: "HACK",
      updatedAt: pastDate(1000),
    })
  );
});

test("Settings, Companies, Products, Suppliers, and Clients allow valid Kotlin payloads and reject bad keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  // Settings create + partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("global").set({
      userId: ALICE_UID,
      bcvRate: 52.45,
      activeCompanyId: "comp_manserca",
      seeded: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("global").update({
      bcvRate: 53.1,
      updatedAt: pastDate(1000),
    })
  );
  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("global").update({
      bcvRate: 54.0,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Company create + correlative increment
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("companies").doc("comp_manserca").set({
      userId: ALICE_UID,
      name: "SERVICIOS Y MANTENIMIENTOS MANSERCA, C.A.",
      shortName: "MANSERCA",
      rif: "J-312618442",
      fiscalAddress: "Caracas, Venezuela",
      withholdingAgent: true,
      withholdingPercent: 75,
      warehouseName: "Almacén Manserca",
      prefixOc: "OC",
      prefixNe: "NE",
      nextNeNumber: 1,
      nextOcNumber: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("companies").doc("comp_manserca").update({
      nextNeNumber: 2,
      updatedAt: pastDate(1000),
    })
  );

  // Reject shadow/ghost @DocumentId "id" key on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_bad").set({
      id: "prod_bad",
      userId: ALICE_UID,
      companyId: "comp_manserca",
      sku: "CLOR-001",
      category: "Químicos",
      description: "Cloro concentrado galón",
      uom: "GAL",
      ivaPercent: 16,
      averageCostUsd: 4.5,
      minStock: 10,
      currentStock: 25,
      specs: "Hipoclorito 5.25%",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid product create + stock update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_1").set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      sku: "CLOR-001",
      category: "Químicos",
      description: "Cloro concentrado galón",
      uom: "GAL",
      ivaPercent: 16,
      averageCostUsd: 4.5,
      minStock: 10,
      currentStock: 25,
      specs: "Hipoclorito 5.25%",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_1").update({
      currentStock: 20,
      updatedAt: pastDate(1000),
    })
  );

  // Supplier create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("suppliers").doc("sup_1").set({
      userId: ALICE_UID,
      name: "Químicos Industriales Caracas, C.A.",
      rif: "J-301122334",
      paymentTerms: "Crédito 15d",
      pricesIncludeIva: false,
      minOrderUsd: 150,
      logisticsMode: "DELIVERY_GRATIS",
      fixedFreightUsd: 0,
      corridor: "Este Caracas",
      distanceKm: 12.5,
      travelMinutes: 35,
      phone: "0212-5550101",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Client create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("clients").doc("cli_1").set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      name: "BIMBO GUARENAS",
      address: "Zona Industrial Guarenas",
      contactName: "Ing. Carlos Méndez",
      contactPhone: "0414-5550199",
      dotationSummary: "CLOR-001:10, DET-002:8",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner list queries match Kotlin repositories
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("companies").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("products").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("suppliers").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("clients").get());
});

test("Kardex is immutable (create allowed, update/delete denied)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(5000);
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("kardex").doc("mov_1");

  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      productId: "prod_1",
      productSku: "CLOR-001",
      productName: "Cloro concentrado galón",
      movementType: "ENTRADA_COMPRA",
      documentRef: "OC-2026-0001",
      quantity: 10,
      unitCostUsd: 4.5,
      resultingStock: 35,
      notes: "Recepción inicial",
      actorName: "Raykel López",
      createdAt: created,
    })
  );

  await assertFails(ref.update({ quantity: 99 }));
  await assertFails(ref.delete());
});

test("DeliveryNote enforces controlled voiding and terminal state lock on ANULADA", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(8000);
  const noteRef = aliceDb.collection("users").doc(ALICE_UID).collection("delivery_notes").doc("ne_1");

  await assertSucceeds(
    noteRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      controlNumber: "NE-2026-0001",
      clientId: "cli_1",
      clientName: "BIMBO GUARENAS",
      receiverName: "Carlos Méndez",
      carrierName: "Transporte Propio",
      dispatcherName: "Raykel López",
      notes: "Dotación mensual",
      status: "EMITIDA",
      voidReason: "",
      items: [
        {
          productId: "prod_1",
          sku: "CLOR-001",
          description: "Cloro concentrado galón",
          uom: "GAL",
          quantity: 5,
          unitCostUsd: 4.5,
        },
      ],
      totalUsd: 22.5,
      bcvRateAtIssue: 52.5,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Void without reason fails
  await assertFails(
    noteRef.update({
      status: "ANULADA",
      voidReason: "",
      updatedAt: pastDate(1000),
    })
  );

  // Controlled void succeeds
  await assertSucceeds(
    noteRef.update({
      status: "ANULADA",
      voidReason: "Error en cantidad despachada",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock: cannot reactivate once ANULADA
  await assertFails(
    noteRef.update({
      status: "EMITIDA",
      voidReason: "Intento de reactivación",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(noteRef.delete());
});

test("PurchaseRequest enforces AI analysis, approval workflow, and terminal state lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const reqRef = aliceDb.collection("users").doc(ALICE_UID).collection("purchase_requests").doc("pr_1");

  await assertSucceeds(
    reqRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      requestCode: "OC-2026-0001",
      title: "Reposición críticos Bimbo Guarenas",
      requesterName: "Raykel López",
      supplierId: "sup_1",
      supplierName: "Químicos Industriales Caracas, C.A.",
      urgency: "ALTA",
      status: "PENDIENTE",
      justification: "Stock por debajo del mínimo operativo",
      items: [
        {
          productId: "prod_1",
          sku: "CLOR-001",
          description: "Cloro concentrado galón",
          uom: "GAL",
          quantity: 40,
          unitCostUsd: 4.5,
        },
      ],
      subtotalUsd: 180.0,
      ivaUsd: 28.8,
      withholdingUsd: 21.6,
      totalUsd: 187.2,
      aiRecommendation: "",
      aiRecommendedSupplier: "",
      aiDecisionScore: 0,
      approverNotes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Save Gemini AI decision analysis while PENDIENTE
  await assertSucceeds(
    reqRef.update({
      aiRecommendation: "Aprobar compra con Químicos Industriales: cumple mínimo $150 para Delivery Gratis.",
      aiRecommendedSupplier: "Químicos Industriales Caracas, C.A.",
      aiDecisionScore: 92,
      supplierId: "sup_1",
      supplierName: "Químicos Industriales Caracas, C.A.",
      updatedAt: pastDate(3000),
    })
  );

  // Cannot skip directly from PENDIENTE to RECIBIDA
  await assertFails(
    reqRef.update({
      status: "RECIBIDA",
      approverNotes: "Saltando aprobación",
      updatedAt: pastDate(2000),
    })
  );

  // Approve PENDIENTE -> APROBADA
  await assertSucceeds(
    reqRef.update({
      status: "APROBADA",
      approverNotes: "Aprobado por Gerencia",
      supplierId: "sup_1",
      supplierName: "Químicos Industriales Caracas, C.A.",
      updatedAt: pastDate(2000),
    })
  );

  // Receive APROBADA -> RECIBIDA
  await assertSucceeds(
    reqRef.update({
      status: "RECIBIDA",
      approverNotes: "Mercancía recibida en almacén",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal workflow lock: once RECIBIDA cannot revert status to PENDIENTE
  await assertFails(
    reqRef.update({
      status: "PENDIENTE",
      approverNotes: "Reabrir",
      updatedAt: pastDate(500),
    })
  );
  // Owner (Gerencia) can delete with audit trail; other users cannot
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("purchase_requests").doc("pr_1").delete());
  await assertSucceeds(reqRef.delete());
});

test("SupplierPriceEntry and ClientDotationItem enforce ownership, schema bounds, and valid mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);

  const priceRef = aliceDb.collection("users").doc(ALICE_UID).collection("supplier_prices").doc("sp_clor_sup1");
  await assertSucceeds(
    priceRef.set({
      userId: ALICE_UID,
      productSku: "QUI-CLOR-01",
      productDescription: "Cloro Concentrado Industrial 5.25%",
      supplierId: "sup_1",
      supplierName: "Distribuidora Química del Este, C.A.",
      unitPriceUsd: 3.95,
      includesIva: false,
      presentation: "GAL",
      notes: "Precio lista mayo",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject negative price
  await assertFails(
    priceRef.update({
      unitPriceUsd: -2.0,
      updatedAt: pastDate(1000),
    })
  );

  // Valid price update
  await assertSucceeds(
    priceRef.update({
      unitPriceUsd: 4.10,
      includesIva: true,
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("supplier_prices").get());

  // Client Dotation create & update
  const dotRef = aliceDb.collection("users").doc(ALICE_UID).collection("client_dotations").doc("dot_bimbo_clor");
  await assertSucceeds(
    dotRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      clientId: "cli_bimbo",
      clientName: "BIMBO PLANTA GUARENAS",
      productSku: "QUI-CLOR-01",
      productDescription: "Cloro Concentrado Industrial 5.25%",
      monthlyQuantity: 12.0,
      frequency: "MENSUAL",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid frequency or zero quantity
  await assertFails(
    dotRef.update({
      frequency: "DIARIA",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    dotRef.update({
      monthlyQuantity: 0,
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    dotRef.update({
      monthlyQuantity: 15.0,
      frequency: "BIMESTRAL",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user isolation & delete by owner
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("client_dotations").get());
  await assertSucceeds(dotRef.delete());
  await assertSucceeds(priceRef.delete());
});

test("EPP Workers CRUD and immutable EppRecord ledger enforce schema and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);

  const workerRef = aliceDb.collection("users").doc(ALICE_UID).collection("workers").doc("wrk_1");
  await assertSucceeds(
    workerRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      companyName: "MANSERCA",
      cedula: "V-18456789",
      fullName: "Juan Carlos Pérez",
      role: "Operario de Limpieza",
      workCenter: "BIOTECH",
      status: "ACTIVO",
      hireDate: "2024-03-10",
      exitDate: "",
      shirtSize: "L",
      pantsSize: "34",
      bootSize: "42",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid status
  await assertFails(
    workerRef.update({
      status: "SUSPENDIDO",
      updatedAt: pastDate(1000),
    })
  );

  // Valid update
  await assertSucceeds(
    workerRef.update({
      workCenter: "BIMBO PLANTA GUARENAS",
      bootSize: "43",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("workers").get());

  // Immutable EPP record
  const eppRef = aliceDb.collection("users").doc(ALICE_UID).collection("epp_records").doc("epp_1");
  await assertSucceeds(
    eppRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      controlNumber: "EPP-2026-0001",
      recordType: "ENTREGA",
      workerId: "wrk_1",
      workerCedula: "V-18456789",
      workerName: "Juan Carlos Pérez",
      workerRole: "Operario de Limpieza",
      workCenter: "BIMBO PLANTA GUARENAS",
      productId: "",
      itemCode: "UN24",
      itemDescription: "BOTAS DE SEGURIDAD NEGRO UNISEX",
      size: "43",
      quantity: 1,
      reason: "Dotación Semestral",
      notes: "Entregado con firma y huella",
      deliveredBy: "Raykel López",
      createdAt: created,
    })
  );

  // Immutable: cannot update or delete EPP record
  await assertFails(eppRef.update({ quantity: 5 }));
  await assertFails(eppRef.delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("epp_records").get());
  await assertSucceeds(workerRef.delete());
});

test("MachineryAssets, immutable MachineryMovements, and MaintenanceTasks enforce rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);

  const assetRef = aliceDb.collection("users").doc(ALICE_UID).collection("machinery_assets").doc("mac_1");
  await assertSucceeds(
    assetRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      code: "AM-AS-010",
      previousCode: "ASP-04",
      category: "ASPIRADORA",
      description: "Aspiradora Industrial Polvo/Agua 30L",
      model: "RIDGID WD1270",
      quantity: 1,
      currentLocation: "ALMACEN PRINCIPAL",
      status: "OPERATIVA",
      observations: "Motor revisado",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid status
  await assertFails(
    assetRef.update({
      status: "PERDIDA",
      updatedAt: pastDate(1000),
    })
  );

  // Valid location & status update (as during TR/RT)
  await assertSucceeds(
    assetRef.update({
      currentLocation: "BIOTECH",
      status: "OPERATIVA",
      updatedAt: pastDate(1000),
    })
  );

  // Immutable MachineryMovement (TRASLADO)
  const movRef = aliceDb.collection("users").doc(ALICE_UID).collection("machinery_movements").doc("tr_1");
  await assertSucceeds(
    movRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      controlNumber: "TR-2026-0001",
      movementType: "TRASLADO",
      assetId: "mac_1",
      assetCode: "AM-AS-010",
      assetDescription: "Aspiradora Industrial Polvo/Agua 30L",
      originLocation: "ALMACEN PRINCIPAL",
      destinationLocation: "BIOTECH",
      resultingStatus: "OPERATIVA",
      transportName: "Camioneta Manserca",
      receiverName: "Supervisor Biotech",
      dispatcherName: "Raykel López",
      reason: "Asignación operativa",
      notes: "Incluye boquilla y manguera",
      createdAt: created,
    })
  );

  await assertFails(movRef.update({ destinationLocation: "OTRO" }));
  await assertFails(movRef.delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("machinery_movements").get());

  // Maintenance Task CRUD
  const taskRef = aliceDb.collection("users").doc(ALICE_UID).collection("maintenance_tasks").doc("mnt_1");
  await assertSucceeds(
    taskRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      assetId: "mac_1",
      assetCode: "AM-AS-010",
      assetDescription: "Aspiradora Industrial Polvo/Agua 30L",
      location: "BIOTECH",
      technicianName: "MISAEL VELÁSQUEZ",
      frequency: "MENSUAL",
      shift: "MAÑANA",
      scheduledDate: "2026-12-20",
      status: "PENDIENTE",
      notes: "Limpieza de filtros y revisión de carbones",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid shift or frequency
  await assertFails(taskRef.update({ shift: "NOCHE", updatedAt: pastDate(1000) }));
  await assertFails(taskRef.update({ frequency: "ANUAL", updatedAt: pastDate(1000) }));

  // Valid transition to EJECUTADA
  await assertSucceeds(
    taskRef.update({
      status: "EJECUTADA",
      notes: "Filtros limpios y carbones al 80%",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("maintenance_tasks").get());
  await assertSucceeds(taskRef.delete());
  await assertSucceeds(assetRef.delete());
});

test("VendorInvoices enforce CxP payment lifecycle, SENIAT bounds, and immutable AuditLogs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);

  const invRef = aliceDb.collection("users").doc(ALICE_UID).collection("vendor_invoices").doc("inv_1");
  await assertSucceeds(
    invRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      purchaseRequestId: "pr_1",
      purchaseRequestCode: "OC-2026-0001",
      supplierId: "sup_1",
      supplierName: "Químicos Industriales Caracas, C.A.",
      supplierRif: "J-301122334",
      invoiceNumber: "FAC-0004821",
      controlNumber: "00-0018291",
      issueDate: "2026-12-10",
      dueDate: "2026-12-25",
      subtotalUsd: 200.0,
      ivaUsd: 32.0,
      withholdingPercent: 75,
      withholdingUsd: 24.0,
      withholdingVoucherNo: "20261200000001",
      netPayableUsd: 208.0,
      paidUsd: 0.0,
      bcvRate: 52.5,
      status: "PENDIENTE",
      lastPaymentRef: "",
      notes: "Factura con retención 75% SENIAT",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject overpayment beyond netPayableUsd
  await assertFails(
    invRef.update({
      paidUsd: 250.0,
      status: "PAGADA",
      updatedAt: pastDate(2000),
    })
  );

  // Partial payment PENDIENTE -> ABONADA
  await assertSucceeds(
    invRef.update({
      paidUsd: 100.0,
      status: "ABONADA",
      lastPaymentRef: "Zelle #98123",
      updatedAt: pastDate(2000),
    })
  );

  // Cannot delete once ABONADA (paidUsd > 0)
  await assertFails(invRef.delete());

  // Final settlement ABONADA -> PAGADA
  await assertSucceeds(
    invRef.update({
      paidUsd: 208.0,
      status: "PAGADA",
      lastPaymentRef: "Transferencia Banesco #44190",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock: once PAGADA cannot mutate
  await assertFails(
    invRef.update({
      paidUsd: 0.0,
      status: "PENDIENTE",
      updatedAt: pastDate(500),
    })
  );

  // Cross-user read blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("vendor_invoices").get());

  // Immutable AuditLogEntry
  const auditRef = aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("log_1");
  await assertSucceeds(
    auditRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      module: "CXP_FISCAL",
      action: "PAGO_FACTURA",
      documentRef: "FAC-0004821",
      summary: "Pago total de factura FAC-0004821 por $208.00 (Ref: Transferencia Banesco #44190)",
      actorName: "Raykel López",
      actorRole: "GERENCIA",
      createdAt: created,
    })
  );

  // Reject invalid role
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("log_bad").set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      module: "CXP_FISCAL",
      action: "PAGO_FACTURA",
      documentRef: "FAC-0004821",
      summary: "Test",
      actorName: "Raykel",
      actorRole: "SUPERADMIN_HACK",
      createdAt: created,
    })
  );

  // Audit log is immutable
  await assertFails(auditRef.update({ summary: "Tampered" }));
  await assertFails(auditRef.delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("audit_logs").get());
});

test("Phase 6: SharedWorkspaces, custom invite codes, role escalation defense, and team RBAC", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_erp_003").firestore();
  const created = pastDate(10000);
  const wsId = "ws_grupo_manserca";

  // 1. Alice (Gerencia) creates Shared Workspace
  const wsRef = aliceDb.collection("workspaces").doc(wsId);
  await assertSucceeds(
    wsRef.set({
      ownerUid: ALICE_UID,
      name: "Grupo Manserca Corporativo",
      ownerName: "Raykel López",
      memberUids: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA" },
      memberNames: { [ALICE_UID]: "Raykel López" },
      memberEmails: { [ALICE_UID]: "raykel@manserca.com" },
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Non-member Bob cannot read workspace or its subcollections before joining
  await assertFails(bobDb.collection("workspaces").doc(wsId).get());
  await assertFails(bobDb.collection("workspaces").doc(wsId).collection("products").get());

  // 2. Alice creates custom invite code for ALMACEN
  const code = "MANSERCA-ALM01";
  const codeRef = aliceDb.collection("invite_codes").doc(code);
  await assertSucceeds(
    codeRef.set({
      code,
      workspaceId: wsId,
      workspaceName: "Grupo Manserca Corporativo",
      ownerUid: ALICE_UID,
      assignedRole: "ALMACEN",
      label: "Almacén Central",
      active: true,
      maxUses: 5,
      usedCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob can look up exact invite code by ID, but cannot list Alice's codes
  await assertSucceeds(bobDb.collection("invite_codes").doc(code).get());
  await assertFails(bobDb.collection("invite_codes").where("ownerUid", "==", ALICE_UID).get());

  // 3. Privilege escalation defense: Bob CANNOT join with GERENCIA using an ALMACEN code!
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "GERENCIA" },
      memberNames: { [ALICE_UID]: "Raykel López", [BOB_UID]: "Bob Almacén" },
      memberEmails: { [ALICE_UID]: "raykel@manserca.com", [BOB_UID]: "bob@manserca.com" },
      lastJoinCode: code,
      updatedAt: pastDate(4000),
    })
  );

  // 4. Bob joins validly with assignedRole ALMACEN + increments code usedCount
  await assertSucceeds(
    bobDb.collection("workspaces").doc(wsId).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "ALMACEN" },
      memberNames: { [ALICE_UID]: "Raykel López", [BOB_UID]: "Bob Almacén" },
      memberEmails: { [ALICE_UID]: "raykel@manserca.com", [BOB_UID]: "bob@manserca.com" },
      lastJoinCode: code,
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    bobDb.collection("invite_codes").doc(code).update({
      usedCount: 1,
      updatedAt: pastDate(3000),
    })
  );

  // Bob can list workspaces where he is a member
  await assertSucceeds(
    bobDb.collection("workspaces").where("memberUids", "array-contains", BOB_UID).get()
  );

  // 5. Team RBAC on shared Purchase Request: Bob (ALMACEN) can create PENDIENTE, CANNOT approve, Alice (GERENCIA) CAN approve
  const prRef = bobDb.collection("workspaces").doc(wsId).collection("purchase_requests").doc("pr_team_1");
  await assertSucceeds(
    prRef.set({
      userId: BOB_UID,
      companyId: "comp_manserca",
      requestCode: "OC-2026-0010",
      title: "Reposición Almacén",
      requesterName: "Bob Almacén",
      supplierId: "sup_1",
      supplierName: "Químicos Industriales",
      urgency: "ALTA",
      status: "PENDIENTE",
      justification: "Stock bajo",
      items: [{ productId: "p1", sku: "CLOR-01", description: "Cloro", uom: "GAL", quantity: 10, unitCostUsd: 4.5 }],
      subtotalUsd: 45,
      ivaUsd: 7.2,
      withholdingUsd: 5.4,
      totalUsd: 46.8,
      aiRecommendation: "",
      aiRecommendedSupplier: "",
      aiDecisionScore: 0,
      approverNotes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob (ALMACEN) CANNOT approve purchase request
  await assertFails(
    prRef.update({
      status: "APROBADA",
      approverNotes: "Auto-aprobación ilegal",
      supplierId: "sup_1",
      supplierName: "Químicos Industriales",
      updatedAt: pastDate(2000),
    })
  );

  // Alice (GERENCIA) CAN approve Bob's purchase request
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(wsId).collection("purchase_requests").doc("pr_team_1").update({
      status: "APROBADA",
      approverNotes: "Aprobado por Gerencia",
      supplierId: "sup_1",
      supplierName: "Químicos Industriales",
      updatedAt: pastDate(2000),
    })
  );

  // Bob (ALMACEN) CAN mark approved OC as RECIBIDA
  await assertSucceeds(
    prRef.update({
      status: "RECIBIDA",
      approverNotes: "Recibido en almacén por Bob",
      updatedAt: pastDate(1000),
    })
  );

  // 6. Owner revokes invite code -> Charlie CANNOT join with deactivated code
  await assertSucceeds(
    codeRef.update({
      active: false,
      updatedAt: pastDate(900),
    })
  );
  await assertFails(
    charlieDb.collection("workspaces").doc(wsId).update({
      memberUids: [ALICE_UID, BOB_UID, "charlie_erp_003"],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "ALMACEN", charlie_erp_003: "ALMACEN" },
      memberNames: { [ALICE_UID]: "Raykel López", [BOB_UID]: "Bob Almacén", charlie_erp_003: "Charlie" },
      memberEmails: { [ALICE_UID]: "raykel@manserca.com", [BOB_UID]: "bob@manserca.com", charlie_erp_003: "c@x.com" },
      lastJoinCode: code,
      updatedAt: pastDate(500),
    })
  );
});

test("Return Notes (Materials & EPP), Special Services, Purchase Payment Refs & Refunds enforce rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);

  // 1. Return Note for EPP/Uniforms + Special Service delivery note
  const nrRef = aliceDb.collection("users").doc(ALICE_UID).collection("delivery_notes").doc("nr_epp_1");
  await assertSucceeds(
    nrRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      controlNumber: "NR-EPP-2026-0001",
      noteType: "RETORNO",
      noteScope: "EPP_UNIFORMES",
      serviceType: "SERVICIO_ESPECIAL",
      specialServiceName: "Lavado profundo planta norte",
      returnReason: "Fin de servicio especial - retorno de uniformes",
      referenceNoteCode: "NE-2026-0010",
      workerName: "Juan Pérez",
      workerCedula: "V-18456789",
      clientId: "especial",
      clientName: "Cliente Eventual Norte",
      receiverName: "Almacén Central",
      carrierName: "Transporte Interno",
      dispatcherName: "Raykel López",
      notes: "Retorno completo sin daños",
      status: "EMITIDA",
      voidReason: "",
      items: [{ productId: "p1", sku: "EPP-BOT-42", description: "Botas seguridad 42", uom: "PAR", quantity: 2, unitCostUsd: 28 }],
      totalUsd: 56,
      bcvRateAtIssue: 52.5,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid noteType
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("delivery_notes").doc("nr_bad").set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      controlNumber: "NR-BAD-01",
      noteType: "INVALIDO",
      clientId: "especial",
      clientName: "Cliente X",
      receiverName: "Receptor",
      carrierName: "",
      dispatcherName: "Almacén",
      notes: "",
      status: "EMITIDA",
      voidReason: "",
      items: [{ productId: "p1", sku: "SKU-1", description: "Item", uom: "UND", quantity: 1, unitCostUsd: 5 }],
      totalUsd: 5,
      bcvRateAtIssue: 52.5,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 2. Purchase Request payment reference + refund (including after RECIBIDA)
  const prRef = aliceDb.collection("users").doc(ALICE_UID).collection("purchase_requests").doc("pr_pay_1");
  await assertSucceeds(
    prRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      requestCode: "OC-2026-0055",
      title: "Compra químicos con pago móvil",
      requesterName: "Raykel",
      supplierId: "sup_1",
      supplierName: "Químicos Este",
      urgency: "ALTA",
      status: "PENDIENTE",
      justification: "Reposición",
      items: [{ productId: "p1", sku: "QUI-01", description: "Cloro", uom: "GAL", quantity: 10, unitCostUsd: 4 }],
      subtotalUsd: 40,
      ivaUsd: 6.4,
      withholdingUsd: 4.8,
      totalUsd: 41.6,
      aiRecommendation: "",
      aiRecommendedSupplier: "",
      aiDecisionScore: 0,
      approverNotes: "",
      paymentMethod: "PAGO_MOVIL",
      paymentReference: "PM-998811",
      paymentBank: "Banesco",
      paymentDate: "2026-12-15",
      paidAmountUsd: 41.6,
      refundAmountUsd: 0,
      refundReference: "",
      refundReason: "",
      refundDate: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    prRef.update({
      paymentMethod: "TARJETA",
      paymentReference: "POS-441122",
      paymentBank: "Mercantil",
      paymentDate: "2026-12-15",
      paidAmountUsd: 41.6,
      refundAmountUsd: 8.0,
      refundReference: "REINT-7721",
      refundReason: "Reintegro por 2 galones devueltos",
      refundDate: "2026-12-15",
      updatedAt: pastDate(2000),
    })
  );

  // 3. Special Services CRUD + cross-user isolation
  const seRef = aliceDb.collection("users").doc(ALICE_UID).collection("special_services").doc("se_1");
  await assertSucceeds(
    seRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      serviceCode: "SE-2026-0001",
      clientName: "Torre Financiera Centro",
      siteLocation: "Av. Urdaneta, Caracas",
      serviceDescription: "Limpieza profunda post-remodelación y pulitura de granito",
      scheduledDate: "2026-12-20",
      supervisorName: "Carlos Ruiz",
      estimatedCostUsd: 180,
      billedAmountUsd: 420,
      status: "PROGRAMADO",
      notes: "Servicio eventual no fijo",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    seRef.update({
      status: "COMPLETADO",
      notes: "Ejecutado sin novedades",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("special_services").get());
});

test("Projects support dataVersion settings, CUATRIMESTRAL/ANUAL dotations, and GERENCIA historical APROBADA PO import", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);
  const wsId = "ws_proj_manserca";

  // Seed shared workspace with Alice as GERENCIA and Bob as ALMACEN
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("workspaces").doc(wsId).set({
      ownerUid: ALICE_UID,
      name: "MANSERCA",
      ownerName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "ALMACEN" },
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      memberEmails: { [ALICE_UID]: "a@erp.com", [BOB_UID]: "b@erp.com" },
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  // 1. Settings with optional dataVersion succeeds
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(wsId).collection("settings").doc("global").set({
      userId: ALICE_UID,
      bcvRate: 939.3233,
      activeCompanyId: "comp_manserca",
      seeded: true,
      dataVersion: "archivo1_v23",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 2. CUATRIMESTRAL and ANUAL dotations succeed
  for (const freq of ["CUATRIMESTRAL", "ANUAL"]) {
    await assertSucceeds(
      aliceDb.collection("workspaces").doc(wsId).collection("client_dotations").doc(`dot_${freq}`).set({
        userId: ALICE_UID,
        companyId: "comp_manserca",
        clientId: "cli_manserca_acnur",
        clientName: "ACNUR",
        productSku: "TOB243",
        productDescription: "TOBO",
        monthlyQuantity: 2,
        frequency: freq,
        createdAt: created,
        updatedAt: created,
      })
    );
  }

  // 3. GERENCIA can import historical APROBADA PO; ALMACEN cannot forge APROBADA on create
  const histPo = {
    userId: ALICE_UID,
    companyId: "comp_manserca",
    requestCode: "OCP-2026-0008",
    title: "OC Proyección MANSERCA — EMG",
    requesterName: "Almacén / Compras",
    supplierId: "sup_emg",
    supplierName: "EMG",
    urgency: "MEDIA",
    status: "APROBADA",
    justification: "Orden histórica emitida",
    items: [{ productId: "p_manserca_tbt", sku: "TB3M280", description: "TAPABOCA 3M", uom: "UND", quantity: 20, unitCostUsd: 1.33 }],
    subtotalUsd: 26.6,
    ivaUsd: 4.26,
    withholdingUsd: 3.19,
    totalUsd: 27.67,
    aiRecommendation: "",
    aiRecommendedSupplier: "",
    aiDecisionScore: 0,
    approverNotes: "Importada",
    createdAt: created,
    updatedAt: created,
  };
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(wsId).collection("purchase_requests").doc("pr_ocp_0008").set(histPo)
  );
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).collection("purchase_requests").doc("pr_bob_forge").set({
      ...histPo,
      userId: BOB_UID,
    })
  );
  // GERENCIA can reset/delete PO during project reload
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(wsId).collection("purchase_requests").doc("pr_ocp_0008").delete()
  );
});

test("Companies can be edited by GERENCIA to toggle SENIAT withholdingAgent (75% <-> 0%) while ALMACEN is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);
  const wsId = "ws_company_seniat";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("workspaces").doc(wsId).set({
      ownerUid: ALICE_UID,
      name: "MANSERCA",
      ownerName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "ALMACEN" },
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      memberEmails: { [ALICE_UID]: "a@erp.com", [BOB_UID]: "b@erp.com" },
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  const compRef = aliceDb.collection("workspaces").doc(wsId).collection("companies").doc("comp_grupo");
  await assertSucceeds(
    compRef.set({
      userId: ALICE_UID,
      name: "GRUPO MANSERCA 3000, C.A.",
      shortName: "GRUPO MANSERCA",
      rif: "J-40873837-6",
      fiscalAddress: "Urb. Boleíta Sur, Caracas",
      withholdingAgent: true,
      withholdingPercent: 75,
      warehouseName: "Almacén Principal",
      prefixOc: "OCG",
      prefixNe: "NEG",
      nextOcNumber: 1,
      nextNeNumber: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // GERENCIA toggles GRUPO MANSERCA to NO Agente de Retención (0%)
  await assertSucceeds(
    compRef.update({
      withholdingAgent: false,
      withholdingPercent: 0,
      fiscalAddress: "Calle Tiuna con Calle 4, Edificio Lida, Boleíta Sur, Caracas",
      updatedAt: pastDate(2000),
    })
  );

  // ALMACEN cannot modify company SENIAT fiscal settings
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).collection("companies").doc("comp_grupo").update({
      withholdingAgent: true,
      withholdingPercent: 75,
      updatedAt: pastDate(1000),
    })
  );
});

test("EPP records accept numeric controlNumber + recordDate (UN24/UM24) and remain immutable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(8000);
  const wsId = "ws_epp_archivo3";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("workspaces").doc(wsId).set({
      ownerUid: ALICE_UID,
      name: "MANSERCA",
      ownerName: "Alice",
      memberUids: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA" },
      memberNames: { [ALICE_UID]: "Alice" },
      memberEmails: { [ALICE_UID]: "a@erp.com" },
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  const recRef = aliceDb.collection("workspaces").doc(wsId).collection("epp_records").doc("epp_2643_1");
  await assertSucceeds(
    recRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      controlNumber: "2643",
      recordType: "ENTREGA",
      workerId: "wrk_comp_manserca_24842158",
      workerCedula: "V-24842158",
      workerName: "YULEIKA DEL CARMEN DIAZ ROJAS",
      workerRole: "OPERARIO DE MANTENIMIENTO",
      workCenter: "PROYECTO ESPERANZA",
      productId: "",
      itemCode: "UN24",
      itemDescription: "KIMONO MICROFIBRA AZUL MARINO DAMA",
      size: "L",
      quantity: 2,
      reason: "Dotacion Semestral",
      notes: "",
      deliveredBy: "Seguridad y Salud",
      recordDate: "2026-12-15",
      createdAt: created,
    })
  );

  // Reject oversized recordDate
  await assertFails(
    aliceDb.collection("workspaces").doc(wsId).collection("epp_records").doc("epp_bad_date").set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      controlNumber: "2644",
      recordType: "ENTREGA",
      workerId: "wrk_comp_manserca_24842158",
      workerCedula: "V-24842158",
      workerName: "YULEIKA DEL CARMEN DIAZ ROJAS",
      workerRole: "OPERARIO DE MANTENIMIENTO",
      workCenter: "PROYECTO ESPERANZA",
      productId: "",
      itemCode: "UM24",
      itemDescription: "BOTAS DE SEGURIDAD NEGRO UNISEX",
      size: "36",
      quantity: 1,
      reason: "Dotacion Anual",
      notes: "",
      deliveredBy: "Seguridad y Salud",
      recordDate: "2026-12-15-invalid-string-exceeding-30-characters",
      createdAt: created,
    })
  );

  // Immutable ledger: update & delete must fail
  await assertFails(recRef.update({ quantity: 5 }));
  await assertFails(recRef.delete());
});

test("v2 Security: Blocked user cannot rejoin or read workspace, owner can edit invite codes, GERENCIA can edit/delete APROBADA PO", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "raykelopez@gmail.com" }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@manserca.com" }).firestore();
  const created = pastDate(10000);
  const wsId = "ws_v2_security";

  // 1. Seed workspace with Alice (owner/GERENCIA), Bob (ALMACEN), and rolePermissions
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(wsId).set({
      ownerUid: ALICE_UID,
      name: "MANSERCA V2",
      ownerName: "Raykel López",
      memberUids: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA" },
      memberNames: { [ALICE_UID]: "Raykel López" },
      memberEmails: { [ALICE_UID]: "raykelopez@gmail.com" },
      blockedUids: [],
      blockedEmails: [],
      rolePermissions: { ALMACEN: ["DASHBOARD", "INVENTORY", "NOTES"] },
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 2. Owner creates invite code with areaPosition, then edits maxUses & assignedRole
  const code = "MANSERCA-RRHH1";
  const codeRef = aliceDb.collection("invite_codes").doc(code);
  await assertSucceeds(
    codeRef.set({
      code,
      workspaceId: wsId,
      workspaceName: "MANSERCA V2",
      ownerUid: ALICE_UID,
      assignedRole: "ALMACEN",
      label: "Almacén Caracas",
      areaPosition: "Auxiliar de Almacén",
      active: true,
      maxUses: 3,
      usedCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    codeRef.update({
      assignedRole: "RRHH",
      label: "Talento Humano",
      areaPosition: "Analista de Nómina",
      maxUses: 10,
      active: true,
      updatedAt: pastDate(4000),
    })
  );

  // 3. Bob joins with edited RRHH code
  await assertSucceeds(
    bobDb.collection("workspaces").doc(wsId).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "RRHH" },
      memberNames: { [ALICE_UID]: "Raykel López", [BOB_UID]: "Bob" },
      memberEmails: { [ALICE_UID]: "raykelopez@gmail.com", [BOB_UID]: "bob@manserca.com" },
      lastJoinCode: code,
      updatedAt: pastDate(3000),
    })
  );

  // 4. Owner permanently blocks Bob (removes from memberUids and adds to blockedUids/blockedEmails)
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(wsId).update({
      memberUids: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA" },
      memberNames: { [ALICE_UID]: "Raykel López" },
      memberEmails: { [ALICE_UID]: "raykelopez@gmail.com" },
      blockedUids: [BOB_UID],
      blockedEmails: ["bob@manserca.com"],
      updatedAt: pastDate(2000),
    })
  );

  // Blocked Bob CANNOT read workspace or rejoin even with a valid active code!
  await assertFails(bobDb.collection("workspaces").doc(wsId).get());
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "RRHH" },
      memberNames: { [ALICE_UID]: "Raykel López", [BOB_UID]: "Bob" },
      memberEmails: { [ALICE_UID]: "raykelopez@gmail.com", [BOB_UID]: "bob@manserca.com" },
      lastJoinCode: code,
      updatedAt: pastDate(1000),
    })
  );

  // 5. GERENCIA can edit & delete an APROBADA PO
  const poRef = aliceDb.collection("workspaces").doc(wsId).collection("purchase_requests").doc("po_ger_1");
  await assertSucceeds(
    poRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      requestCode: "OC-2026-0900",
      title: "Orden Original",
      requesterName: "Raykel",
      supplierId: "sup_1",
      supplierName: "Proveedor Uno",
      urgency: "ALTA",
      status: "APROBADA",
      justification: "Compra aprobada",
      items: [{ productId: "p1", sku: "CLOR-1", description: "Cloro", uom: "GAL", quantity: 10, unitCostUsd: 4.0 }],
      subtotalUsd: 40,
      ivaUsd: 6.4,
      withholdingUsd: 4.8,
      totalUsd: 41.6,
      aiRecommendation: "",
      aiRecommendedSupplier: "",
      aiDecisionScore: 0,
      approverNotes: "Aprobada",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    poRef.update({
      title: "Orden Corregida por Gerencia",
      urgency: "CRITICA",
      items: [{ productId: "p1", sku: "CLOR-1", description: "Cloro", uom: "GAL", quantity: 12, unitCostUsd: 4.0 }],
      subtotalUsd: 48,
      ivaUsd: 7.68,
      withholdingUsd: 5.76,
      totalUsd: 49.92,
      approverNotes: "Ajuste de cantidad autorizado",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(poRef.delete());
});

test("v2 Departments: Payroll, Recruitment, Operations Supervision, Sales, and Accounting Ledger CRUD & RBAC", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);
  const wsId = "ws_v2_depts";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("workspaces").doc(wsId).set({
      ownerUid: ALICE_UID,
      name: "MANSERCA DEPTS",
      ownerName: "Raykel",
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "ALMACEN" },
      memberNames: { [ALICE_UID]: "Raykel", [BOB_UID]: "Bob" },
      memberEmails: { [ALICE_UID]: "raykelopez@gmail.com", [BOB_UID]: "bob@manserca.com" },
      blockedUids: [],
      blockedEmails: [],
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  // 1. Payroll record: GERENCIA succeeds, ALMACEN cannot write payroll
  const payRef = aliceDb.collection("workspaces").doc(wsId).collection("payroll_records").doc("pay_1");
  await assertSucceeds(
    payRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      workerId: "wrk_1",
      workerCedula: "V-18456789",
      workerName: "Juan Pérez",
      role: "Operario",
      workCenter: "BIOTECH",
      periodLabel: "1ra Quincena Dic 2026",
      baseSalaryUsd: 120,
      bonusesUsd: 30,
      deductionsUsd: 10,
      netPayUsd: 140,
      bcvRate: 52.5,
      paymentRef: "PM-123456",
      status: "PAGADA",
      notes: "Pago puntual",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).collection("payroll_records").doc("pay_bob").set({
      userId: BOB_UID,
      companyId: "comp_manserca",
      workerId: "",
      workerCedula: "V-9999999",
      workerName: "Intento Bob",
      role: "Operario",
      workCenter: "Sede",
      periodLabel: "Quincena",
      baseSalaryUsd: 100,
      bonusesUsd: 0,
      deductionsUsd: 0,
      netPayUsd: 100,
      bcvRate: 52.5,
      paymentRef: "",
      status: "BORRADOR",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 2. Recruitment candidate
  const candRef = aliceDb.collection("workspaces").doc(wsId).collection("recruitment_candidates").doc("cand_1");
  await assertSucceeds(
    candRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      fullName: "María González",
      cedula: "V-22334455",
      phone: "0412-5551234",
      email: "maria@mail.com",
      targetRole: "Supervisora",
      targetWorkCenter: "ACNUR",
      stage: "ENTREVISTA",
      interviewNotes: "Excelente experiencia en limpieza industrial",
      salaryExpectationUsd: 260,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(candRef.update({ stage: "CONTRATADO", updatedAt: pastDate(1000) }));

  // 3. Operation supervision
  const supRef = aliceDb.collection("workspaces").doc(wsId).collection("operation_supervisions").doc("op_1");
  await assertSucceeds(
    supRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      leaderName: "Carlos Méndez",
      leaderPhone: "0414-8889900",
      clientId: "cli_1",
      clientName: "BIMBO GUARENAS",
      reportDate: "2026-12-16",
      shift: "DIURNO",
      assignedOperators: 12,
      presentOperators: 11,
      serviceStatus: "OBSERVACION",
      checklistSummary: "Áreas limpias y señalizadas",
      incidents: "1 inasistencia justificada",
      actionsTaken: "Reasignación de cobertura",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 4. Sales opportunity
  const salesRef = aliceDb.collection("workspaces").doc(wsId).collection("sales_opportunities").doc("sale_1");
  await assertSucceeds(
    salesRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      proposalCode: "PROP-2026-0001",
      clientName: "Laboratorios Vargas",
      contactName: "Lic. Ana Torres",
      contactPhone: "0212-5559999",
      opportunityType: "LICITACION",
      stage: "COTIZADO",
      estimatedAmountUsd: 4500,
      monthlyRecurringUsd: 1500,
      probabilityPercent: 75,
      expectedCloseDate: "2026-12-30",
      scopeDescription: "Servicio integral de mantenimiento y limpieza industrial",
      notes: "Propuesta enviada",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 5. Accounting entry: GERENCIA succeeds, ALMACEN denied
  const accRef = aliceDb.collection("workspaces").doc(wsId).collection("accounting_entries").doc("acc_1");
  await assertSucceeds(
    accRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      entryDate: "2026-12-16",
      entryType: "INGRESO",
      category: "Servicios",
      concept: "Cobro factura mensual cliente Bimbo",
      documentRef: "FAC-00912",
      paymentMethod: "TRANSFERENCIA",
      amountUsd: 1850,
      bcvRate: 52.5,
      linkedServiceId: "",
      notes: "Abono confirmado",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).collection("accounting_entries").doc("acc_bob").set({
      userId: BOB_UID,
      companyId: "comp_manserca",
      entryDate: "2026-12-16",
      entryType: "EGRESO",
      category: "Caja Chica",
      concept: "Gasto no autorizado",
      documentRef: "",
      paymentMethod: "EFECTIVO",
      amountUsd: 50,
      bcvRate: 52.5,
      linkedServiceId: "",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(payRef.delete());
  await assertSucceeds(candRef.delete());
  await assertSucceeds(supRef.delete());
  await assertSucceeds(salesRef.delete());
  await assertSucceeds(accRef.delete());
});

test("v3 Security: Project PIN/rename/delete, TRANSPORTE role, and 6 new operational collections enforce RBAC", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "raykelopez@gmail.com" }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "chofer@manserca.com" }).firestore();
  const created = pastDate(10000);
  const wsId = "ws_v3_ops";

  // 1. Owner creates workspace with PIN hash and description
  const wsRef = aliceDb.collection("workspaces").doc(wsId);
  await assertSucceeds(
    wsRef.set({
      ownerUid: ALICE_UID,
      name: "MANSERCA V3",
      description: "Operación Nacional",
      ownerName: "Raykel López",
      securityPinHash: "a1b2c3d4e5f60718293a4b5c6d7e8f90",
      hasSecurityPin: true,
      memberUids: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA" },
      memberNames: { [ALICE_UID]: "Raykel López" },
      memberEmails: { [ALICE_UID]: "raykelopez@gmail.com" },
      blockedUids: [],
      blockedEmails: [],
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner updates PIN hash, metadata, and adds Bob with TRANSPORTE role; non-owner Bob cannot
  await assertSucceeds(
    wsRef.update({
      name: "MANSERCA V3 EDITADO",
      description: "Actualizado bajo PIN",
      securityPinHash: "ff00112233445566778899aabbccddee",
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "TRANSPORTE" },
      memberNames: { [ALICE_UID]: "Raykel López", [BOB_UID]: "Carlos Chofer" },
      memberEmails: { [ALICE_UID]: "raykelopez@gmail.com", [BOB_UID]: "chofer@manserca.com" },
      updatedAt: pastDate(3000),
    })
  );
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).update({
      name: "HACKEADO",
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(bobDb.collection("workspaces").doc(wsId).delete());

  // 2. Worker Attendance (Entradas/Salidas)
  const attRef = aliceDb.collection("workspaces").doc(wsId).collection("worker_attendance").doc("att_1");
  await assertSucceeds(
    attRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      clientId: "cli_1",
      clientName: "BIMBO GUARENAS",
      workerId: "w_1",
      workerName: "María Pérez",
      workerCedula: "V-20111222",
      workerCompanyName: "MANSERCA",
      isBackup: true,
      attendanceDate: "2026-12-16",
      checkInTime: "07:00",
      checkOutTime: "16:00",
      status: "BACKUP_CUBIERTO",
      notes: "Cobertura puntual",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 3. Cleaning Schedule
  const cleanRef = aliceDb.collection("workspaces").doc(wsId).collection("cleaning_schedules").doc("cln_1");
  await assertSucceeds(
    cleanRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      clientId: "cli_1",
      clientName: "BIMBO GUARENAS",
      leaderName: "Carlos Méndez",
      areaName: "Planta Producción",
      taskDescription: "Desinfección pisos y áreas comunes",
      frequency: "DIARIA",
      dayOfWeek: "Lunes a Sábado",
      shift: "Diurno",
      assignedOperatorNames: "María Pérez",
      status: "EJECUTADO",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 4. Reception Logs
  const recRef = aliceDb.collection("workspaces").doc(wsId).collection("reception_logs").doc("rec_1");
  await assertSucceeds(
    recRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      logType: "VISITANTE",
      personName: "Ing. Luis Rojas",
      organization: "Bimbo",
      phone: "0414-5551234",
      targetPerson: "Gerencia",
      subject: "Revisión contrato",
      entryTime: "09:30",
      exitTime: "",
      status: "EN_ESPERA",
      notes: "",
      recordedBy: "Recepción",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 5. Transport Trips: TRANSPORTE member Bob CAN create & update trip
  const tripRef = bobDb.collection("workspaces").doc(wsId).collection("transport_trips").doc("trip_1");
  await assertSucceeds(
    tripRef.set({
      userId: BOB_UID,
      companyId: "comp_manserca",
      tripCode: "VIAJE-001",
      driverName: "Carlos Chofer",
      vehicleName: "Camión NPR",
      vehiclePlate: "A12BC3D",
      originName: "Almacén MANSERCA",
      originAddress: "La Urbina, Caracas",
      originLat: 10.4892,
      originLng: -66.8035,
      destinationName: "BIMBO GUARENAS",
      destinationAddress: "Zona Industrial Guarenas",
      destinationMapsUrl: "",
      destinationLat: 10.4697,
      destinationLng: -66.6126,
      distanceKm: 27.4,
      purpose: "Entrega de materiales",
      departureTime: "08:00",
      arrivalTime: "",
      returnTime: "",
      status: "EN_RUTA",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    tripRef.update({
      arrivalTime: "08:45",
      status: "LLEGO",
      updatedAt: pastDate(1000),
    })
  );

  // TRANSPORTE cannot create accounting entries
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).collection("accounting_entries").doc("acc_illegal").set({
      userId: BOB_UID,
      companyId: "comp_manserca",
      entryDate: "2026-12-16",
      entryType: "EGRESO",
      category: "Transporte",
      concept: "Intento no autorizado",
      documentRef: "",
      paymentMethod: "EFECTIVO",
      amountUsd: 20,
      bcvRate: 52.5,
      linkedServiceId: "",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 6. Note Templates & Editable Machinery Technicians
  const tplRef = aliceDb.collection("workspaces").doc(wsId).collection("note_templates").doc("tpl_ne");
  await assertSucceeds(
    tplRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      templateType: "NOTA_ENTREGA",
      customTitle: "NOTA DE ENTREGA CORPORATIVA",
      headerNote: "RIF J-312618442",
      introText: "Se hace entrega formal de los materiales descritos:",
      footerNote: "Documento oficial",
      signatureLeftLabel: "ENTREGADO POR",
      signatureRightLabel: "RECIBIDO POR",
      createdAt: created,
      updatedAt: created,
    })
  );

  const techRef = aliceDb.collection("workspaces").doc(wsId).collection("machinery_technicians").doc("tech_1");
  await assertSucceeds(
    techRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      fullName: "MISAEL VELÁSQUEZ",
      phone: "0412-5550011",
      specialty: "Motores y Pulidoras",
      active: true,
      notes: "Taller La Miranda",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cleanup & owner delete workspace
  await assertSucceeds(attRef.delete());
  await assertSucceeds(cleanRef.delete());
  await assertSucceeds(recRef.delete());
  await assertSucceeds(tripRef.delete());
  await assertSucceeds(tplRef.delete());
  await assertSucceeds(techRef.delete());
  await assertSucceeds(wsRef.delete());
});

test("New user blank workspace lifecycle: create project, auto-company, save ERP records, and reload on fresh session", async () => {
  const CHARLIE_UID = "charlie_new_user_003";
  const created = pastDate(5000);
  const wsId = "ws_new_user_blank";
  const compId = "comp_initial_charlie";

  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, { email: "charlie@nuevaempresa.com" }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@otraempresa.com" }).firestore();

  // 1. Brand-new user creates a blank workspace with exact TeamWorkspaceRepository.createSharedWorkspace payload
  const wsRef = charlieDb.collection("workspaces").doc(wsId);
  await assertSucceeds(
    wsRef.set({
      ownerUid: CHARLIE_UID,
      name: "Servicios Delta",
      description: "",
      ownerName: "Charlie Nuevo",
      securityPinHash: "",
      hasSecurityPin: false,
      memberUids: [CHARLIE_UID],
      memberRoles: { [CHARLIE_UID]: "GERENCIA" },
      memberNames: { [CHARLIE_UID]: "Charlie Nuevo" },
      memberEmails: { [CHARLIE_UID]: "charlie@nuevaempresa.com" },
      blockedUids: [],
      blockedEmails: [],
      rolePermissions: {},
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 2. initializeBlankProject writes settings/global + guaranteed initial company
  const companyRef = wsRef.collection("companies").doc(compId);
  await assertSucceeds(
    companyRef.set({
      userId: CHARLIE_UID,
      name: "Servicios Delta",
      shortName: "SERVICIOS DELTA",
      rif: "J-00000000-0",
      fiscalAddress: "Venezuela",
      withholdingAgent: false,
      withholdingPercent: 75,
      warehouseName: "Almacén Principal",
      prefixOc: "OC-SE",
      prefixNe: "NE-SE",
      nextNeNumber: 1,
      nextOcNumber: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  const settingsRef = wsRef.collection("settings").doc("global");
  await assertSucceeds(
    settingsRef.set({
      userId: CHARLIE_UID,
      bcvRate: 54.0,
      activeCompanyId: compId,
      seeded: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 3. New user saves a product and a client under their auto-created active company
  const prodRef = wsRef.collection("products").doc("prod_charlie_1");
  await assertSucceeds(
    prodRef.set({
      userId: CHARLIE_UID,
      companyId: compId,
      sku: "INS-001",
      category: "Limpieza",
      description: "Detergente Industrial 20L",
      uom: "Bidón",
      ivaPercent: 16,
      averageCostUsd: 18.5,
      minStock: 4,
      currentStock: 12,
      specs: "Estante A1",
      createdAt: created,
      updatedAt: created,
    })
  );

  const clientRef = wsRef.collection("clients").doc("cli_charlie_1");
  await assertSucceeds(
    clientRef.set({
      userId: CHARLIE_UID,
      companyId: compId,
      name: "Torre Empresarial Delta",
      address: "Chacao, Caracas",
      mapsUrl: "",
      latitude: 0,
      longitude: 0,
      active: true,
      contactName: "Ana Ruiz",
      contactPhone: "0414-5551234",
      dotationSummary: "3 operarios, 1 utility",
      assignedLeaderWorkerId: "",
      assignedLeaderName: "",
      operatorCount: 3,
      utilityCount: 1,
      vacationerCount: 0,
      uniformType: "Operario",
      eppFrequency: "TRIMESTRAL",
      eppProfileNotes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 4. Simulate sign-out + fresh re-sign-in query: workspaces where memberUids array-contains uid
  const freshCharlieDb = testEnv.authenticatedContext(CHARLIE_UID, { email: "charlie@nuevaempresa.com" }).firestore();
  const reloadSnap = await assertSucceeds(
    freshCharlieDb.collection("workspaces").where("memberUids", "array-contains", CHARLIE_UID).get()
  );
  if (reloadSnap.empty || reloadSnap.docs[0].id !== wsId) {
    throw new Error("Expected Charlie's newly created workspace to persist across fresh session reload");
  }
  const settingsSnap = await assertSucceeds(
    freshCharlieDb.collection("workspaces").doc(wsId).collection("settings").doc("global").get()
  );
  if (settingsSnap.data().activeCompanyId !== compId) {
    throw new Error("Expected activeCompanyId to remain bound to initial company");
  }

  // 5. Strict isolation: another user cannot read or tamper with Charlie's workspace or data
  await assertFails(aliceDb.collection("workspaces").doc(wsId).get());
  await assertFails(aliceDb.collection("workspaces").doc(wsId).collection("companies").doc(compId).get());
  await assertFails(aliceDb.collection("workspaces").doc(wsId).collection("products").doc("prod_charlie_1").get());
  await assertFails(aliceDb.collection("workspaces").doc(wsId).collection("clients").doc("cli_charlie_1").get());

  // Cleanup: settings/global is protected from deletion, while owner can delete products, clients, companies, and workspace
  await assertSucceeds(prodRef.delete());
  await assertSucceeds(clientRef.delete());
  await assertSucceeds(companyRef.delete());
  await assertFails(settingsRef.delete());
  await assertSucceeds(wsRef.delete());
});

test("v4 Rules: GERENCIA-only PO approval (ADMINISTRACION denied), Multi-email Suppliers, 4-stage CxP, WorkerLoans, InterCompanyRequests, and expanded HR/Ops/Machinery", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "gerencia@manserca.com" }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "admin@manserca.com" }).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_compras_003", { email: "compras@manserca.com" }).firestore();
  const created = pastDate(10000);
  const wsId = "ws_v4_erp_flow";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("workspaces").doc(wsId).set({
      ownerUid: ALICE_UID,
      name: "MANSERCA V4",
      ownerName: "Raykel Gerencia",
      memberUids: [ALICE_UID, BOB_UID, "charlie_compras_003"],
      memberRoles: {
        [ALICE_UID]: "GERENCIA",
        [BOB_UID]: "ADMINISTRACION",
        charlie_compras_003: "COMPRAS",
      },
      memberNames: {
        [ALICE_UID]: "Raykel Gerencia",
        [BOB_UID]: "Bob Admin",
        charlie_compras_003: "Charlie Compras",
      },
      memberEmails: {
        [ALICE_UID]: "gerencia@manserca.com",
        [BOB_UID]: "admin@manserca.com",
        charlie_compras_003: "compras@manserca.com",
      },
      blockedUids: [],
      blockedEmails: [],
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  // 1. Purchase Order Approval strictly limited to GERENCIA (ADMINISTRACION and COMPRAS denied!)
  const poRef = charlieDb.collection("workspaces").doc(wsId).collection("purchase_requests").doc("po_v4_1");
  await assertSucceeds(
    poRef.set({
      userId: "charlie_compras_003",
      companyId: "comp_manserca",
      requestCode: "OC-2026-0401",
      title: "Compra Cloro + Uniformes",
      requesterName: "Charlie Compras",
      supplierId: "sup_multi",
      supplierName: "Suplidora Norte, C.A.",
      urgency: "ALTA",
      status: "PENDIENTE",
      justification: "Stock en cero desde Ventas",
      items: [{ productId: "p1", sku: "CLOR-1", description: "Cloro", uom: "GAL", quantity: 20, unitCostUsd: 4.5 }],
      subtotalUsd: 90,
      ivaUsd: 14.4,
      withholdingUsd: 10.8,
      totalUsd: 93.6,
      aiRecommendation: "",
      aiRecommendedSupplier: "",
      aiDecisionScore: 0,
      approverNotes: "",
      comparisonNotes: "Sup A $4.50 vs Sup B $5.10 (ahorro 11.7%)",
      selectedSupplierReason: "Menor precio unitario + flete incluido",
      createdAt: created,
      updatedAt: created,
    })
  );

  // ADMINISTRACION (Bob) CANNOT approve PO
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).collection("purchase_requests").doc("po_v4_1").update({
      status: "APROBADA",
      approverNotes: "Intento de aprobación desde Administración",
      supplierId: "sup_multi",
      supplierName: "Suplidora Norte, C.A.",
      selectedSupplierReason: "Admin attempt",
      updatedAt: pastDate(3000),
    })
  );

  // COMPRAS (Charlie) CANNOT approve PO
  await assertFails(
    poRef.update({
      status: "APROBADA",
      approverNotes: "Auto-aprobación compras",
      supplierId: "sup_multi",
      supplierName: "Suplidora Norte, C.A.",
      selectedSupplierReason: "Self approve",
      updatedAt: pastDate(3000),
    })
  );

  // GERENCIA (Alice) CAN approve PO
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(wsId).collection("purchase_requests").doc("po_v4_1").update({
      status: "APROBADA",
      approverNotes: "Aprobado por Gerencia General",
      supplierId: "sup_multi",
      supplierName: "Suplidora Norte, C.A.",
      selectedSupplierReason: "Mejor comparativa de costos",
      updatedAt: pastDate(2500),
    })
  );

  // 2. Multi-email Supplier (up to 10 emails allowed, > 10 rejected)
  const supRef = charlieDb.collection("workspaces").doc(wsId).collection("suppliers").doc("sup_multi");
  await assertSucceeds(
    supRef.set({
      userId: "charlie_compras_003",
      name: "Suplidora Norte, C.A.",
      rif: "J-309988776",
      paymentTerms: "Crédito 15d",
      pricesIncludeIva: false,
      minOrderUsd: 50,
      logisticsMode: "DELIVERY_GRATIS",
      fixedFreightUsd: 0,
      corridor: "Caracas",
      distanceKm: 10,
      travelMinutes: 25,
      phone: "0212-5550000",
      emails: ["cobranzas@suplidora.com", "ventas@suplidora.com", "retenciones@suplidora.com"],
      address: "Boleíta Norte",
      mapsUrl: "",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    supRef.update({
      emails: ["1@a.com", "2@a.com", "3@a.com", "4@a.com", "5@a.com", "6@a.com", "7@a.com", "8@a.com", "9@a.com", "10@a.com", "11@a.com"],
      updatedAt: pastDate(1000),
    })
  );

  // 3. 4-Stage Vendor Invoice CxP Flow (CARGADA_COMPRAS -> SOLICITUD_PAGO_ADMIN -> PAGADA_GERENCIA -> RETENCION_ENVIADA)
  const invRef = charlieDb.collection("workspaces").doc(wsId).collection("vendor_invoices").doc("inv_v4_1");
  await assertSucceeds(
    invRef.set({
      userId: "charlie_compras_003",
      companyId: "comp_manserca",
      purchaseRequestId: "po_v4_1",
      purchaseRequestCode: "OC-2026-0401",
      supplierId: "sup_multi",
      supplierName: "Suplidora Norte, C.A.",
      supplierRif: "J-309988776",
      invoiceNumber: "FAC-9001",
      controlNumber: "00-9001",
      issueDate: "2026-12-17",
      dueDate: "2027-01-01",
      subtotalUsd: 90,
      ivaUsd: 14.4,
      withholdingPercent: 75,
      withholdingUsd: 10.8,
      withholdingVoucherNo: "",
      netPayableUsd: 93.6,
      paidUsd: 0,
      bcvRate: 54.0,
      status: "PENDIENTE",
      workflowStage: "CARGADA_COMPRAS",
      paymentProofRef: "",
      paymentBsAmount: 0,
      retencionSentAt: "",
      sentToEmails: [],
      editableLineItems: [{ productId: "p1", sku: "CLOR-1", description: "Cloro", uom: "GAL", quantity: 20, unitCostUsd: 4.5 }],
      lastPaymentRef: "",
      notes: "Factura cargada por Compras",
      createdAt: created,
      updatedAt: created,
    })
  );
  // Admin transitions to SOLICITUD_PAGO_ADMIN with Bs amount
  await assertSucceeds(
    bobDb.collection("workspaces").doc(wsId).collection("vendor_invoices").doc("inv_v4_1").update({
      workflowStage: "SOLICITUD_PAGO_ADMIN",
      paymentBsAmount: 5054.4,
      notes: "Solicitud de pago en Bs generada por Administración",
      updatedAt: pastDate(2000),
    })
  );
  // Gerencia settles payment -> PAGADA + PAGADA_GERENCIA with proof ref
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(wsId).collection("vendor_invoices").doc("inv_v4_1").update({
      paidUsd: 93.6,
      status: "PAGADA",
      workflowStage: "PAGADA_GERENCIA",
      paymentProofRef: "BANESCO-TRF-882190",
      paymentBsAmount: 5054.4,
      lastPaymentRef: "BANESCO-TRF-882190",
      withholdingVoucherNo: "20261200009001",
      notes: "Pagado en Bs por Gerencia",
      updatedAt: pastDate(1500),
    })
  );
  // Admin sends SENIAT voucher + proof to all supplier emails -> RETENCION_ENVIADA
  await assertSucceeds(
    bobDb.collection("workspaces").doc(wsId).collection("vendor_invoices").doc("inv_v4_1").update({
      workflowStage: "RETENCION_ENVIADA",
      withholdingVoucherNo: "20261200009001",
      retencionSentAt: "2026-12-17 14:30",
      sentToEmails: ["cobranzas@suplidora.com", "ventas@suplidora.com", "retenciones@suplidora.com"],
      notes: "Comprobante y retención enviados a 3 correos del proveedor",
      updatedAt: pastDate(1000),
    })
  );

  // 4. Cross-Company Worker Loans & Inter-Company Stock Requests
  const loanRef = aliceDb.collection("workspaces").doc(wsId).collection("worker_loans").doc("loan_1");
  await assertSucceeds(
    loanRef.set({
      userId: ALICE_UID,
      workerId: "wrk_chofer_apt",
      workerName: "Pedro Chofer",
      workerCedula: "V-15223344",
      workerRole: "CHOFER",
      hiringCompanyId: "comp_apt",
      hiringCompanyName: "APT",
      borrowingCompanyId: "comp_manserca",
      borrowingCompanyName: "MANSERCA",
      durationType: "INDEFINIDO",
      indefiniteLoan: true,
      targetClientName: "Todos los servicios",
      startDate: "2026-12-17",
      endDate: "",
      status: "ACTIVO",
      notes: "Chofer contratado en APT y prestado al grupo",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(loanRef.update({ status: "FINALIZADO", endDate: "2026-12-31", updatedAt: pastDate(500) }));

  const reqRef = bobDb.collection("workspaces").doc(wsId).collection("inter_company_requests").doc("icr_1");
  await assertSucceeds(
    reqRef.set({
      userId: BOB_UID,
      requestCode: "SOL-INT-0001",
      requestingCompanyId: "comp_manserca",
      requestingCompanyName: "MANSERCA",
      sourceCompanyId: "comp_grupo",
      sourceCompanyName: "GRUPO MANSERCA",
      requesterName: "Bob Admin",
      approverName: "",
      status: "PENDIENTE",
      items: [{ productId: "p_cloro", sku: "CLOR-1", description: "Cloro", uom: "GAL", quantity: 5, unitCostUsd: 4.5 }],
      linkedDeliveryNoteId: "",
      linkedDeliveryNoteCode: "",
      notes: "Reposición urgente de cloro",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(wsId).collection("inter_company_requests").doc("icr_1").update({
      approverName: "Raykel Gerencia",
      status: "DESPACHADA",
      linkedDeliveryNoteId: "ne_int_1",
      linkedDeliveryNoteCode: "NE-INT-0001",
      updatedAt: pastDate(500),
    })
  );

  // 5. Expanded MachineryTechnician, PayrollRecord, RecruitmentCandidate, ReceptionLog, CleaningSchedule
  const techV4Ref = aliceDb.collection("workspaces").doc(wsId).collection("machinery_technicians").doc("tech_v4");
  await assertSucceeds(
    techV4Ref.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      fullName: "MISAEL VELÁSQUEZ",
      phone: "0412-5550011",
      specialty: "Equipos Industriales",
      active: true,
      availableWeekdays: [3], // Solo miércoles
      allowWeekends: false,
      printSymbol: "▲",
      notes: "Disponible los miércoles",
      createdAt: created,
      updatedAt: created,
    })
  );

  const payV4Ref = aliceDb.collection("workspaces").doc(wsId).collection("payroll_records").doc("pay_v4");
  await assertSucceeds(
    payV4Ref.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      workerId: "w_1",
      workerCedula: "V-20111222",
      workerName: "Ana Operaria",
      role: "Operario",
      workCenter: "BIOTECH",
      periodLabel: "Dic 2026",
      periodMonth: "2026-12",
      baseSalaryUsd: 130,
      cestaticketUsd: 40,
      nonSalaryBonusesUsd: 25,
      weekendHolidayBonusUsd: 20,
      vacationPayUsd: 0,
      prestacionesUsd: 0,
      liquidationUsd: 0,
      bonusesUsd: 45,
      deductionsUsd: 5,
      netPayUsd: 210,
      bcvRate: 54.0,
      settlementReason: "REGULAR",
      weekendDaysWorked: 2,
      holidaysWorked: 1,
      paymentRef: "TRF-001",
      status: "PAGADA",
      notes: "Incluye fines de semana y feriados",
      createdAt: created,
      updatedAt: created,
    })
  );

  const candV4Ref = aliceDb.collection("workspaces").doc(wsId).collection("recruitment_candidates").doc("cand_v4");
  await assertSucceeds(
    candV4Ref.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      fullName: "Luis Aspirante",
      cedula: "V-25999888",
      phone: "0414-0001111",
      email: "luis@mail.com",
      targetRole: "Operario",
      targetWorkCenter: "ACNUR",
      stage: "SELECCIONADO",
      interviewNotes: "Aprobó prueba técnica y médica",
      technicalTestScore: 90,
      technicalTestNotes: "Manejo de pulidora",
      medicalExamStatus: "APTO",
      medicalExamNotes: "Pre-empleo vigente",
      declaredShirtSize: "M",
      declaredPantsSize: "32",
      declaredBootSize: "41",
      fittedShirtSize: "L",
      fittedPantsSize: "34",
      fittedBootSize: "42",
      uniformCondition: "UN24",
      uniformRequestedToWarehouse: true,
      salaryExpectationUsd: 160,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cleanup & RBAC delete verification
  await assertFails(poRef.delete()); // COMPRAS cannot delete APROBADA PO
  await assertSucceeds(aliceDb.collection("workspaces").doc(wsId).collection("purchase_requests").doc("po_v4_1").delete());
  await assertSucceeds(aliceDb.collection("workspaces").doc(wsId).collection("suppliers").doc("sup_multi").delete());
  await assertSucceeds(loanRef.delete());
  await assertSucceeds(aliceDb.collection("workspaces").doc(wsId).collection("inter_company_requests").doc("icr_1").delete());
  await assertSucceeds(techV4Ref.delete());
  await assertSucceeds(payV4Ref.delete());
  await assertSucceeds(candV4Ref.delete());
  await assertSucceeds(aliceDb.collection("workspaces").doc(wsId).delete());
});

test("Google-linked operator_profiles enforce owner-only isolation and salted SHA-256 hash validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@manserca.com" }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@manserca.com" }).firestore();
  const created = pastDate(5000);
  const profileRef = aliceDb.collection("users").doc(ALICE_UID).collection("operator_profiles").doc("op_alice");
  const validSha256 = "a".repeat(64);

  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      username: "alice.admin",
      displayName: "Alice Gerencia",
      passwordSalt: "1234567890abcdef",
      passwordHash: validSha256,
      linkedGoogleEmail: "alice@manserca.com",
      preferredRole: "GERENCIA",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & write strictly denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("operator_profiles").doc("op_alice").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("operator_profiles").doc("op_bob").set({
      userId: ALICE_UID,
      username: "bob",
      displayName: "Bob",
      passwordSalt: "1234567890abcdef",
      passwordHash: validSha256,
      linkedGoogleEmail: "bob@manserca.com",
      preferredRole: "ALMACEN",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Plaintext or malformed hash strictly rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("operator_profiles").doc("op_bad").set({
      userId: ALICE_UID,
      username: "baduser",
      displayName: "Bad User",
      passwordSalt: "1234567890abcdef",
      passwordHash: "plaintext_1234",
      linkedGoogleEmail: "alice@manserca.com",
      preferredRole: "VENTAS",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(profileRef.delete());
});






