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

  // 1. Owner creates workspace without exposing securityPinHash on shared document
  const wsRef = aliceDb.collection("workspaces").doc(wsId);
  await assertSucceeds(
    wsRef.set({
      ownerUid: ALICE_UID,
      name: "KALPE V3",
      description: "Operación Nacional",
      ownerName: "Owner Demo",
      hasSecurityPin: true,
      memberUids: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA" },
      memberNames: { [ALICE_UID]: "Owner Demo" },
      memberEmails: { [ALICE_UID]: "owner@kalpe.app" },
      blockedUids: [],
      blockedEmails: [],
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // PIN hash is stored strictly in private_security/pin (owner-only)
  const pinRef = aliceDb.collection("workspaces").doc(wsId).collection("private_security").doc("pin");
  await assertSucceeds(
    pinRef.set({
      ownerUid: ALICE_UID,
      pinHash: "a1b2c3d4e5f60718293a4b5c6d7e8f90",
      updatedAt: created,
    })
  );

  // Owner updates metadata and adds Bob with TRANSPORTE role; non-owner Bob cannot
  await assertSucceeds(
    wsRef.update({
      name: "KALPE V3 EDITADO",
      description: "Actualizado bajo PIN",
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "TRANSPORTE" },
      memberNames: { [ALICE_UID]: "Owner Demo", [BOB_UID]: "Carlos Chofer" },
      memberEmails: { [ALICE_UID]: "owner@kalpe.app", [BOB_UID]: "chofer@kalpe.app" },
      updatedAt: pastDate(3000),
    })
  );
  // Non-owner Bob CANNOT read or write private_security/pin
  await assertFails(bobDb.collection("workspaces").doc(wsId).collection("private_security").doc("pin").get());
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).collection("private_security").doc("pin").set({
      ownerUid: BOB_UID,
      pinHash: "ff00112233445566778899aabbccddee",
      updatedAt: pastDate(2000),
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

test("v5 Rules: special_service_inventory, SERVICIO_NO_FIJO delivery notes, ADMINISTRATIVO cleaning schedules, and client/worker shifts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "gerencia@manserca.com" }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "operaciones@manserca.com" }).firestore();
  const created = pastDate(10000);
  const wsId = "ws_v5_features";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("workspaces").doc(wsId).set({
      ownerUid: ALICE_UID,
      name: "MANSERCA V5",
      ownerName: "Raykel Gerencia",
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "OPERACIONES" },
      memberNames: { [ALICE_UID]: "Raykel Gerencia", [BOB_UID]: "Bob Ops" },
      memberEmails: { [ALICE_UID]: "gerencia@manserca.com", [BOB_UID]: "operaciones@manserca.com" },
      blockedUids: [],
      blockedEmails: [],
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  // 1. Reusable Special Service Inventory (OPERACIONES can create/update, cross-user denied, only GERENCIA/ADMIN can delete)
  const invRetRef = bobDb.collection("workspaces").doc(wsId).collection("special_service_inventory").doc("ret_1");
  await assertSucceeds(
    invRetRef.set({
      userId: BOB_UID,
      companyId: "comp_manserca",
      code: "RET-PUL-01",
      name: "Disco Abrillantador Diamante 17p",
      category: "Abrasivos Reutilizables",
      uom: "UND",
      totalQuantity: 10,
      availableQuantity: 8,
      unitValueUsd: 24.5,
      conditionStatus: "DISPONIBLE",
      notes: "Stock retornable para servicios eventuales",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    invRetRef.update({
      availableQuantity: 6,
      conditionStatus: "EN_SERVICIO",
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(bobDb.collection("workspaces").doc(wsId).collection("special_service_inventory").doc("ret_1").delete());
  await assertSucceeds(aliceDb.collection("workspaces").doc(wsId).collection("special_service_inventory").doc("ret_1").delete());

  // 2. Delivery note with SERVICIO_NO_FIJO modality + multiple assignedWorkers
  const neRef = aliceDb.collection("workspaces").doc(wsId).collection("delivery_notes").doc("ne_nofijo_1");
  await assertSucceeds(
    neRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      controlNumber: "NE-NF-2026-0001",
      noteType: "ENTREGA",
      noteScope: "MIXTO",
      serviceType: "SERVICIO_NO_FIJO",
      assignedWorkers: ["wrk_1|V-18111222|Pedro Pérez", "wrk_2|V-19333444|Ana Gómez"],
      clientId: "cli_1",
      clientName: "Cliente Eventual Plaza",
      receiverName: "Supervisor Plaza",
      carrierName: "Camioneta 02",
      dispatcherName: "Almacén Central",
      notes: "Entrega única para servicio no fijo",
      status: "EMITIDA",
      voidReason: "",
      items: [{ productId: "p1", sku: "CLOR-1", description: "Cloro", uom: "GAL", quantity: 4, unitCostUsd: 4.5 }],
      totalUsd: 18.0,
      bcvRateAtIssue: 54.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 3. Client & Worker schedules + ADMINISTRATIVO cleaning schedule
  const cliRef = aliceDb.collection("workspaces").doc(wsId).collection("clients").doc("cli_sched_1");
  await assertSucceeds(
    cliRef.set({
      userId: ALICE_UID,
      companyId: "comp_manserca",
      name: "BIMBO GUARENAS",
      address: "Zona Industrial",
      contactName: "Ing. Ruiz",
      contactPhone: "0414-5551122",
      dotationSummary: "Limpieza integral",
      workStartTime: "07:00",
      workEndTime: "16:00",
      workDaysPattern: "Lun-Vie",
      isInterdiario: true,
      visitDurationMinutes: 90,
      createdAt: created,
      updatedAt: created,
    })
  );

  const clnRef = bobDb.collection("workspaces").doc(wsId).collection("cleaning_schedules").doc("cln_admin_1");
  await assertSucceeds(
    clnRef.set({
      userId: BOB_UID,
      companyId: "comp_manserca",
      clientId: "cli_sched_1",
      clientName: "BIMBO GUARENAS",
      leaderName: "Líder Carlos",
      areaName: "Oficina Operativa",
      taskDescription: "Documentación, reporte de asistencias y papeleo mensual",
      frequency: "SEMANAL",
      dayOfWeek: "Lunes y Viernes",
      shift: "Diurno",
      assignedOperatorNames: "Líder Carlos",
      activityType: "ADMINISTRATIVO",
      selectedWeekdays: [1, 5],
      weeklyFrequencyCount: 2,
      monthlyFrequencyCount: 0,
      scheduledTimeRange: "08:00 - 09:30",
      estimatedTransitMinutes: 35,
      status: "PENDIENTE",
      notes: "Jornada administrativa",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(clnRef.delete());
  await assertSucceeds(cliRef.delete());
  await assertSucceeds(aliceDb.collection("workspaces").doc(wsId).delete());
});

test("6 Pillars & Transport Blindaje: 1:1 NE lock, void guard, multi-stop trip & Sunday schedule", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "raykelopez@gmail.com" }).firestore();
  const created = pastDate(10000);

  // 1. Personal /users DeliveryNote with transport lock fields + void blocked while EN_RUTA
  const neRef = aliceDb.collection("users").doc(ALICE_UID).collection("delivery_notes").doc("ne_lock_1");
  await assertSucceeds(
    neRef.set({
      userId: ALICE_UID,
      companyId: "comp_1",
      controlNumber: "NE-2026-0099",
      noteType: "ENTREGA",
      noteScope: "MIXTO",
      serviceType: "FIJO",
      transportTripId: "",
      transportTripCode: "",
      dispatchStatus: "SIN_DESPACHO",
      clientId: "cli_1",
      clientName: "Cliente Central",
      receiverName: "Juan Pérez",
      carrierName: "Camión 01",
      dispatcherName: "Almacén",
      notes: "Test candado transporte",
      status: "EMITIDA",
      voidReason: "",
      items: [{ productId: "p1", sku: "SKU-1", description: "Cloro", uom: "GAL", quantity: 2, unitCostUsd: 5.0 }],
      totalUsd: 10.0,
      bcvRateAtIssue: 54.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Sync transport lock -> EN_RUTA succeeds
  await assertSucceeds(
    neRef.update({
      transportTripId: "trip_ms_1",
      transportTripCode: "VJ-2026-0009",
      dispatchStatus: "EN_RUTA",
      updatedAt: pastDate(4000),
    })
  );

  // Voiding while EN_RUTA MUST fail
  await assertFails(
    neRef.update({
      status: "ANULADA",
      voidReason: "Intento inválido mientras viaja",
      updatedAt: pastDate(3000),
    })
  );

  // Release lock -> REPROGRAMAR allows voiding
  await assertSucceeds(
    neRef.update({
      transportTripId: "",
      transportTripCode: "",
      dispatchStatus: "REPROGRAMAR",
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    neRef.update({
      status: "ANULADA",
      voidReason: "Cancelado antes de re-despacho",
      updatedAt: pastDate(1000),
    })
  );

  // 2. Multi-stop TransportTrip (PROGRAMADO -> RETORNANDO -> COMPLETADO)
  const tripRef = aliceDb.collection("users").doc(ALICE_UID).collection("transport_trips").doc("trip_ms_1");
  await assertSucceeds(
    tripRef.set({
      userId: ALICE_UID,
      companyId: "comp_1",
      tripCode: "VJ-2026-0009",
      driverName: "Luis Chofer",
      vehicleName: "Hilux Blanca",
      vehiclePlate: "AB123CD",
      originName: "Sede Principal",
      originAddress: "Caracas",
      originLat: 10.4806,
      originLng: -66.9036,
      destinationName: "Cliente Central",
      destinationAddress: "Guarenas",
      destinationMapsUrl: "https://www.google.com/maps/dir/?api=1&origin=10.48,-66.90&destination=10.47,-66.61",
      destinationLat: 10.4701,
      destinationLng: -66.6102,
      purpose: "Despacho multi-parada",
      tripDate: "2026-12-18",
      departureTime: "",
      arrivalTime: "",
      returnTime: "",
      distanceKm: 32.5,
      estimatedMinutes: 55,
      status: "PROGRAMADO",
      linkedDocumentRef: "NE-2026-0099",
      linkedDeliveryNoteIds: ["ne_lock_1"],
      stops: [{ id: "s1", orderIndex: 0, label: "Cliente Central", status: "PENDIENTE" }],
      activeStopId: "s1",
      odometerStartKm: 12000,
      odometerEndKm: 0,
      fuelCostUsd: 10,
      tollCostUsd: 2,
      cancelReason: "",
      earlyReturnReason: "",
      requestNonce: "nonce_12345",
      notes: "Ruta programada",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(tripRef.update({ status: "RETORNANDO", updatedAt: pastDate(2000) }));
  await assertSucceeds(tripRef.update({ status: "COMPLETADO", odometerEndKm: 12065, updatedAt: pastDate(1000) }));
  await assertSucceeds(tripRef.delete());

  // 3. Sunday (weekday 7) cleaning schedule
  const sunRef = aliceDb.collection("users").doc(ALICE_UID).collection("cleaning_schedules").doc("cln_sunday_1");
  await assertSucceeds(
    sunRef.set({
      userId: ALICE_UID,
      companyId: "comp_1",
      clientId: "cli_1",
      clientName: "Sede Domingo",
      leaderName: "Supervisor Día 7",
      areaName: "Planta",
      taskDescription: "Inspección dominical programada",
      frequency: "SEMANAL",
      dayOfWeek: "Domingo",
      shift: "Diurno",
      assignedOperatorNames: "Supervisor Día 7",
      activityType: "INSPECCION",
      selectedWeekdays: [7],
      weeklyFrequencyCount: 1,
      monthlyFrequencyCount: 0,
      scheduledTimeRange: "08:00 - 10:00",
      estimatedTransitMinutes: 25,
      status: "PENDIENTE",
      notes: "Guardia domingo",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(sunRef.delete());
});

test("Stabilization 6-Phase Rules: custom categories, SE locks, WorkerLoan approval/rejection, Sales margins & Template layout", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "raykelopez@gmail.com" }).firestore();
  const created = pastDate(10000);

  // 1. WorkspaceSettings custom categories (create + partial update)
  const settingsRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("global");
  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      bcvRate: 54.2,
      activeCompanyId: "comp_1",
      seeded: true,
      customStockCategories: ["QUI|Químicos", "HER|Herramientas"],
      customMachineryCategories: ["PUL|Pulidora"],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    settingsRef.update({
      customStockCategories: ["QUI|Químicos", "HER|Herramientas", "FER|Ferretería"],
      updatedAt: pastDate(1000),
    })
  );

  // 2. SpecialService dispatchedNoteId & returnClosed lock fields
  const seRef = aliceDb.collection("users").doc(ALICE_UID).collection("special_services").doc("se_lock_1");
  await assertSucceeds(
    seRef.set({
      userId: ALICE_UID,
      companyId: "comp_1",
      serviceCode: "SE-2026-0099",
      clientName: "Torre Corporativa",
      siteLocation: "Altamira, Caracas",
      serviceDescription: "Limpieza integral post-obra",
      scheduledDate: "2026-12-20",
      supervisorName: "Carlos Ruiz",
      estimatedCostUsd: 150,
      billedAmountUsd: 350,
      status: "PROGRAMADO",
      dispatchedNoteId: "",
      returnClosed: false,
      notes: "Listo para despacho",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    seRef.update({
      dispatchedNoteId: "ne_se_0099",
      status: "EN_EJECUCION",
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    seRef.update({
      returnClosed: true,
      status: "COMPLETADO",
      missingObservation: "Todo retornado al almacén",
      updatedAt: pastDate(1000),
    })
  );

  // 3. WorkerLoan approval & rejection workflow (PENDIENTE -> ACTIVO, PENDIENTE -> RECHAZADO)
  const loanRef = aliceDb.collection("users").doc(ALICE_UID).collection("worker_loans").doc("loan_ap_1");
  await assertSucceeds(
    loanRef.set({
      userId: ALICE_UID,
      workerId: "wrk_1",
      workerName: "Pedro Gómez",
      workerCedula: "V-19222333",
      workerRole: "Operario",
      hiringCompanyId: "comp_1",
      hiringCompanyName: "Empresa A",
      borrowingCompanyId: "comp_2",
      borrowingCompanyName: "Empresa B",
      durationType: "TEMPORAL",
      indefiniteLoan: false,
      targetClientName: "Cliente Norte",
      startDate: "2026-12-19",
      endDate: "2026-12-25",
      status: "PENDIENTE",
      approvedBy: "",
      approvedAt: "",
      rejectionReason: "",
      notes: "Solicitud de apoyo",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    loanRef.update({
      status: "ACTIVO",
      approvedBy: "Raykel López",
      approvedAt: "2026-12-19",
      rejectionReason: "",
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    loanRef.update({
      status: "RECHAZADO",
      approvedBy: "Raykel López",
      approvedAt: "2026-12-19",
      rejectionReason: "Operario asignado a servicio crítico",
      updatedAt: pastDate(1000),
    })
  );
  // Reject invalid status
  await assertFails(
    loanRef.update({
      status: "ESTADO_INVALIDO",
      updatedAt: pastDate(500),
    })
  );

  // 4. SalesOpportunity costBaseUsd, marginPercent, pricingMode, linkedQuoteTitle, selectedSupplierName
  const oppRef = aliceDb.collection("users").doc(ALICE_UID).collection("sales_opportunities").doc("opp_margin_1");
  await assertSucceeds(
    oppRef.set({
      userId: ALICE_UID,
      companyId: "comp_1",
      proposalCode: "COT-2026-0099",
      clientName: "Cliente Corporativo",
      contactName: "María Torres",
      contactPhone: "0412-5550100",
      opportunityType: "VENTA_PRODUCTOS",
      stage: "COTIZADO",
      estimatedAmountUsd: 1300.0,
      monthlyRecurringUsd: 0.0,
      probabilityPercent: 70,
      expectedCloseDate: "2026-12-30",
      scopeDescription: "Suministro de insumos de limpieza",
      costBaseUsd: 1000.0,
      marginPercent: 30.0,
      pricingMode: "AUTO_MARGIN",
      linkedQuoteTitle: "Lote Químicos Diciembre",
      selectedSupplierName: "Químicos Este",
      notes: "Enviado desde Cotizador de Compras",
      createdAt: created,
      updatedAt: created,
    })
  );
  // Reject invalid pricingMode
  await assertFails(
    oppRef.update({
      pricingMode: "DESCONOCIDO",
      updatedAt: pastDate(500),
    })
  );

  // 5. NoteTemplateConfig with new types & layout options
  const tplRef = aliceDb.collection("users").doc(ALICE_UID).collection("note_templates").doc("tpl_crono_1");
  await assertSucceeds(
    tplRef.set({
      userId: ALICE_UID,
      companyId: "comp_1",
      templateType: "CRONOGRAMA_OPERACIONES",
      customTitle: "CRONOGRAMA OPERATIVO SEMANAL",
      headerNote: "Control de Supervisión",
      introText: "Programación semanal por líder y estructura.",
      footerNote: "Documento oficial",
      signatureLeftLabel: "Líder de Operaciones",
      signatureRightLabel: "Gerencia General",
      logoPosition: "CENTER",
      logoScale: 1.15,
      fontScale: 1.0,
      showPrices: false,
      showCodes: true,
      showSignatures: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  // Reject invalid logoPosition
  await assertFails(
    tplRef.update({
      logoPosition: "BOTTOM",
      updatedAt: pastDate(500),
    })
  );
});

test("Nexus Market M0: market_vendors, market_listings, market_connections, competitive-blind RFQs, and market_orders", async () => {
  const buyerUid = ALICE_UID;
  const vendorAUid = BOB_UID;
  const vendorBUid = "vendor_charlie_003";
  const buyerDb = testEnv.authenticatedContext(buyerUid).firestore();
  const vendorADb = testEnv.authenticatedContext(vendorAUid).firestore();
  const vendorBDb = testEnv.authenticatedContext(vendorBUid).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = pastDate(8000);

  // 0. Unauthenticated reads blocked on market collections
  await assertFails(unauthDb.collection("market_vendors").get());
  await assertFails(unauthDb.collection("market_listings").get());

  // 1. market_vendors: anti-spoofing (cannot forge VERIFICADO, trustScore != 500, or PRO plan)
  const vendorAId = "vnd_quimicos_este";
  const vendorBId = "vnd_suministros_centro";
  const baseVendorPayload = (ownerUid, name, rif) => ({
    ownerUid,
    linkedWorkspaceId: "",
    companyName: name,
    rif,
    vendorType: "PRODUCTOS",
    categories: ["Químicos de Limpieza", "Materiales e Insumos"],
    description: "Distribuidor mayorista B2B",
    phone: "0212-5550101",
    emails: ["ventas@proveedor.com"],
    address: "Zona Industrial Boleita, Caracas",
    mapsUrl: "https://maps.google.com/?q=10.491,-66.821",
    latitude: 10.491,
    longitude: -66.821,
    coverageZones: ["Gran Caracas", "Miranda"],
    logisticsMode: "DELIVERY_GRATIS",
    minOrderUsd: 150.0,
    fixedFreightUsd: 0.0,
    paymentTerms: "Crédito 15 días",
    verifiedStatus: "PENDIENTE",
    trustScore: 500,
    completedOrdersCount: 0,
    onTimeRatePercent: 100,
    planTier: "FREE",
    acceptedTermsAt: created,
    active: true,
    createdAt: created,
    updatedAt: created,
  });

  // Spoof VERIFICADO or trustScore 999 fails
  await assertFails(
    vendorADb.collection("market_vendors").doc("vnd_spoof").set({
      ...baseVendorPayload(vendorAUid, "Spoof SA", "J-99999999-1"),
      verifiedStatus: "VERIFICADO",
    })
  );
  await assertFails(
    vendorADb.collection("market_vendors").doc("vnd_spoof2").set({
      ...baseVendorPayload(vendorAUid, "Spoof2 SA", "J-99999999-2"),
      trustScore: 950,
    })
  );

  // Valid creation for Vendor A and Vendor B
  await assertSucceeds(
    vendorADb.collection("market_vendors").doc(vendorAId).set(
      baseVendorPayload(vendorAUid, "Químicos del Este C.A.", "J-30445566-1")
    )
  );
  await assertSucceeds(
    vendorBDb.collection("market_vendors").doc(vendorBId).set(
      baseVendorPayload(vendorBUid, "Suministros Centro C.A.", "J-40112233-9")
    )
  );

  // Owner cannot self-upgrade trustScore, verifiedStatus, or planTier on update
  await assertFails(
    vendorADb.collection("market_vendors").doc(vendorAId).update({
      verifiedStatus: "VERIFICADO",
      updatedAt: pastDate(4000),
    })
  );
  await assertFails(
    vendorADb.collection("market_vendors").doc(vendorAId).update({
      planTier: "ENTERPRISE",
      updatedAt: pastDate(4000),
    })
  );
  // Non-owner cannot edit Vendor A
  await assertFails(
    vendorBDb.collection("market_vendors").doc(vendorAId).update({
      phone: "0414-0000000",
      updatedAt: pastDate(4000),
    })
  );
  // Owner valid update
  await assertSucceeds(
    vendorADb.collection("market_vendors").doc(vendorAId).update({
      phone: "0212-5559999",
      updatedAt: pastDate(4000),
    })
  );

  // 2. market_listings: owner CRUD, anti-spoofing vendorVerified, public search read
  const listingAId = "lst_cloro_01";
  const listingPayload = {
    vendorId: vendorAId,
    ownerUid: vendorAUid,
    vendorName: "Químicos del Este C.A.",
    vendorVerified: false,
    sourceWorkspaceId: "",
    sourceProductId: "",
    itemType: "PRODUCTO",
    sku: "QUI-CLOR-01",
    title: "Cloro Industrial 5.25% Bidón 20L",
    description: "Concentrado grado industrial",
    category: "Químicos de Limpieza",
    uom: "BID",
    priceMode: "PRECIO_FIJO",
    publicPriceUsd: 18.5,
    includesIva: false,
    minQty: 2.0,
    availability: "EN_STOCK",
    coverageZones: ["Gran Caracas"],
    searchTokens: ["cloro", "industrial", "bidon", "qui", "quimicos"],
    priceValidUntil: "2026-12-31",
    active: true,
    createdAt: created,
    updatedAt: created,
  };
  // Spoofing vendorVerified=true when vendor is PENDIENTE fails
  await assertFails(
    vendorADb.collection("market_listings").doc("lst_spoof").set({
      ...listingPayload,
      vendorVerified: true,
    })
  );
  // Vendor B cannot publish under Vendor A's vendorId
  await assertFails(
    vendorBDb.collection("market_listings").doc("lst_hijack").set({
      ...listingPayload,
      ownerUid: vendorBUid,
    })
  );
  // Valid listing creation by Vendor A
  await assertSucceeds(
    vendorADb.collection("market_listings").doc(listingAId).set(listingPayload)
  );
  // Authenticated buyer can search via array-contains on searchTokens
  await assertSucceeds(
    buyerDb.collection("market_listings")
      .where("active", "==", true)
      .where("searchTokens", "array-contains", "cloro")
      .get()
  );

  // 3. market_connections: deterministic ID, buyer cannot self-approve VIP_APROBADO
  const buyerWsId = buyerUid; // personal workspace mode
  const connId = `${buyerWsId}_${vendorAId}`;
  const connRefBuyer = buyerDb.collection("market_connections").doc(connId);
  const connRefVendor = vendorADb.collection("market_connections").doc(connId);

  // Buyer attempting to self-create VIP_APROBADO or discount > 0 MUST FAIL
  await assertFails(
    connRefBuyer.set({
      buyerWorkspaceId: buyerWsId,
      buyerName: "Empresa Compradora C.A.",
      vendorId: vendorAId,
      vendorOwnerUid: vendorAUid,
      vendorName: "Químicos del Este C.A.",
      localSupplierId: "sup_local_1",
      status: "VIP_APROBADO",
      vipDiscountPercent: 15.0,
      customPrices: { [listingAId]: 14.0 },
      approvedCreditDays: 30,
      autoSyncPrices: true,
      lastSyncedAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Buyer creates valid CONECTADO connection
  await assertSucceeds(
    connRefBuyer.set({
      buyerWorkspaceId: buyerWsId,
      buyerName: "Empresa Compradora C.A.",
      vendorId: vendorAId,
      vendorOwnerUid: vendorAUid,
      vendorName: "Químicos del Este C.A.",
      localSupplierId: "sup_local_1",
      status: "CONECTADO",
      vipDiscountPercent: 0.0,
      customPrices: {},
      approvedCreditDays: 0,
      autoSyncPrices: true,
      lastSyncedAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Buyer attempting to escalate status to VIP_APROBADO or mutate discount MUST FAIL
  await assertFails(
    connRefBuyer.update({
      status: "VIP_APROBADO",
      vipDiscountPercent: 20.0,
      updatedAt: pastDate(3000),
    })
  );

  // Buyer requests VIP (SOLICITUD_VIP) succeeds
  await assertSucceeds(
    connRefBuyer.update({
      status: "SOLICITUD_VIP",
      updatedAt: pastDate(3000),
    })
  );

  // Vendor A approves VIP with custom discount & prices
  await assertSucceeds(
    connRefVendor.update({
      status: "VIP_APROBADO",
      vipDiscountPercent: 10.0,
      customPrices: { [listingAId]: 16.25 },
      approvedCreditDays: 15,
      updatedAt: pastDate(2000),
    })
  );

  // Unrelated Vendor B cannot read the private connection
  await assertFails(vendorBDb.collection("market_connections").doc(connId).get());

  // 4. market_rfqs + competitive blindness on /quotes/{vendorId}
  const rfqId = "rfq_2026_001";
  const rfqRef = buyerDb.collection("market_rfqs").doc(rfqId);
  await assertSucceeds(
    rfqRef.set({
      rfqCode: "RFQ-2026-0001",
      buyerWorkspaceId: buyerWsId,
      buyerOwnerUid: buyerUid,
      buyerName: "Empresa Compradora C.A.",
      sourceModule: "COMPRAS",
      linkedSalesOpportunityId: "",
      title: "Lote Mensual Químicos Planta Guarenas",
      category: "Químicos de Limpieza",
      deliveryZone: "Guarenas",
      requiredDate: "2026-12-28",
      notes: "Entrega con ficha técnica",
      items: [{ sku: "QUI-CLOR-01", description: "Cloro 20L", uom: "BID", quantity: 20 }],
      invitedVendorIds: [vendorAId, vendorBId],
      invitedVendorOwnerUids: [vendorAUid, vendorBUid],
      isOpenMarket: false,
      status: "ABIERTA",
      awardedVendorId: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Vendor A and Vendor B both submit blind quotes
  await assertSucceeds(
    vendorADb.collection("market_rfqs").doc(rfqId).collection("quotes").doc(vendorAId).set({
      rfqId,
      vendorId: vendorAId,
      vendorOwnerUid: vendorAUid,
      vendorName: "Químicos del Este C.A.",
      items: [{ sku: "QUI-CLOR-01", unitPriceUsd: 16.0, includesIva: false, subtotalUsd: 320.0 }],
      subtotalUsd: 320.0,
      ivaUsd: 51.2,
      freightUsd: 0.0,
      totalUsd: 371.2,
      deliveryDays: 2,
      paymentTerms: "Crédito 15d",
      validUntil: "2026-12-31",
      notes: "Entrega inmediata",
      status: "ENVIADA",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    vendorBDb.collection("market_rfqs").doc(rfqId).collection("quotes").doc(vendorBId).set({
      rfqId,
      vendorId: vendorBId,
      vendorOwnerUid: vendorBUid,
      vendorName: "Suministros Centro C.A.",
      items: [{ sku: "QUI-CLOR-01", unitPriceUsd: 17.5, includesIva: false, subtotalUsd: 350.0 }],
      subtotalUsd: 350.0,
      ivaUsd: 56.0,
      freightUsd: 15.0,
      totalUsd: 421.0,
      deliveryDays: 3,
      paymentTerms: "Contado",
      validUntil: "2026-12-31",
      notes: "Stock disponible",
      status: "ENVIADA",
      createdAt: created,
      updatedAt: created,
    })
  );

  // STRICT COMPETITIVE BLINDNESS: Vendor B CANNOT read Vendor A's quote and vice-versa!
  await assertFails(
    vendorBDb.collection("market_rfqs").doc(rfqId).collection("quotes").doc(vendorAId).get()
  );
  await assertFails(
    vendorADb.collection("market_rfqs").doc(rfqId).collection("quotes").doc(vendorBId).get()
  );
  // Each vendor CAN read their own quote
  await assertSucceeds(
    vendorADb.collection("market_rfqs").doc(rfqId).collection("quotes").doc(vendorAId).get()
  );
  // Vendor CANNOT self-award quote
  await assertFails(
    vendorADb.collection("market_rfqs").doc(rfqId).collection("quotes").doc(vendorAId).update({
      status: "SELECCIONADA",
      updatedAt: pastDate(1500),
    })
  );
  // Buyer CAN read all quotes and award Vendor A
  await assertSucceeds(buyerDb.collection("market_rfqs").doc(rfqId).collection("quotes").get());
  await assertSucceeds(
    buyerDb.collection("market_rfqs").doc(rfqId).collection("quotes").doc(vendorAId).update({
      status: "SELECCIONADA",
      updatedAt: pastDate(1500),
    })
  );
  await assertSucceeds(
    buyerDb.collection("market_rfqs").doc(rfqId).collection("quotes").doc(vendorBId).update({
      status: "NO_SELECCIONADA",
      updatedAt: pastDate(1500),
    })
  );

  // 5. market_orders: strict role-gated state machine & no delete
  const orderId = "ord_mkt_2026_001";
  const orderBuyerRef = buyerDb.collection("market_orders").doc(orderId);
  const orderVendorRef = vendorADb.collection("market_orders").doc(orderId);
  await assertSucceeds(
    orderBuyerRef.set({
      orderCode: "MKT-2026-0001",
      buyerWorkspaceId: buyerWsId,
      buyerName: "Empresa Compradora C.A.",
      buyerRif: "J-12345678-0",
      buyerPurchaseRequestId: "pr_001",
      vendorId: vendorAId,
      vendorOwnerUid: vendorAUid,
      vendorWorkspaceId: "",
      vendorName: "Químicos del Este C.A.",
      sourceRfqId: rfqId,
      items: [{ sku: "QUI-CLOR-01", description: "Cloro 20L", qty: 20, unitPriceUsd: 16.0 }],
      subtotalUsd: 320.0,
      ivaUsd: 51.2,
      freightUsd: 0.0,
      totalUsd: 371.2,
      deliveryAddress: "Planta Guarenas",
      deliveryMapsUrl: "",
      paymentTerms: "Crédito 15d",
      status: "ENVIADA",
      vendorInvoiceNumber: "",
      vendorControlNumber: "",
      notes: "Adjudicada desde RFQ-2026-0001",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Buyer CANNOT accept on behalf of vendor
  await assertFails(
    orderBuyerRef.update({ status: "ACEPTADA_PROVEEDOR", updatedAt: pastDate(1200) })
  );
  // Vendor B (unrelated) CANNOT read order
  await assertFails(vendorBDb.collection("market_orders").doc(orderId).get());

  // Vendor A transitions: ENVIADA -> ACEPTADA_PROVEEDOR -> EN_DESPACHO
  await assertSucceeds(
    orderVendorRef.update({ status: "ACEPTADA_PROVEEDOR", updatedAt: pastDate(1200) })
  );
  await assertSucceeds(
    orderVendorRef.update({ status: "EN_DESPACHO", updatedAt: pastDate(1000) })
  );
  // Buyer confirms delivery: EN_DESPACHO -> ENTREGADA
  await assertSucceeds(
    orderBuyerRef.update({
      status: "ENTREGADA",
      buyerConfirmedAt: pastDate(800),
      buyerRatingDeliveredOnTime: true,
      updatedAt: pastDate(800),
    })
  );
  // Vendor A invoices: ENTREGADA -> FACTURADA
  await assertSucceeds(
    orderVendorRef.update({
      status: "FACTURADA",
      vendorInvoiceNumber: "FAC-00981",
      vendorControlNumber: "00-001122",
      updatedAt: pastDate(500),
    })
  );
  // Delete is strictly forbidden
  await assertFails(orderBuyerRef.delete());
  await assertFails(orderVendorRef.delete());
});

test("Fase P2.1 Hardening: private PIN isolation, blocked-user defense, vendor_invoice financial integrity, and invite_codes containment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "owner@kalpe.app" }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@kalpe.app" }).firestore();
  const strangerDb = testEnv.authenticatedContext("stranger_999", { email: "stranger@kalpe.app" }).firestore();
  const created = pastDate(10000);
  const wsId = "ws_kalpe_p21";

  // 1. Writing non-empty securityPinHash directly on shared workspace doc MUST FAIL
  await assertFails(
    aliceDb.collection("workspaces").doc("ws_bad_pin").set({
      ownerUid: ALICE_UID,
      name: "Bad PIN Workspace",
      ownerName: "Owner",
      securityPinHash: "leaked_hash_1234567890",
      hasSecurityPin: true,
      memberUids: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA" },
      memberNames: { [ALICE_UID]: "Owner" },
      memberEmails: { [ALICE_UID]: "owner@kalpe.app" },
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Create valid workspace + add Bob + owner-only private_security/pin
  const wsRef = aliceDb.collection("workspaces").doc(wsId);
  await assertSucceeds(
    wsRef.set({
      ownerUid: ALICE_UID,
      name: "Kálpe Corporativo",
      ownerName: "Owner",
      hasSecurityPin: true,
      memberUids: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA" },
      memberNames: { [ALICE_UID]: "Owner" },
      memberEmails: { [ALICE_UID]: "owner@kalpe.app" },
      blockedUids: [],
      blockedEmails: [],
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    wsRef.update({
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "ALMACEN" },
      memberNames: { [ALICE_UID]: "Owner", [BOB_UID]: "Bob" },
      memberEmails: { [ALICE_UID]: "owner@kalpe.app", [BOB_UID]: "bob@kalpe.app" },
      updatedAt: pastDate(5000),
    })
  );
  const pinRef = aliceDb.collection("workspaces").doc(wsId).collection("private_security").doc("pin");
  await assertSucceeds(
    pinRef.set({
      ownerUid: ALICE_UID,
      pinHash: "0123456789abcdef0123456789abcdef",
      updatedAt: created,
    })
  );
  await assertSucceeds(pinRef.get());
  await assertFails(bobDb.collection("workspaces").doc(wsId).collection("private_security").doc("pin").get());
  await assertFails(aliceDb.collection("workspaces").doc(wsId).collection("private_security").get());

  // 2. Invite code anti-exhaustion: stranger CANNOT bump usedCount on Alice's invite code
  const code = "KALPE-TEAM01";
  const codeRef = aliceDb.collection("invite_codes").doc(code);
  await assertSucceeds(
    codeRef.set({
      code,
      workspaceId: wsId,
      workspaceName: "Kálpe Corporativo",
      ownerUid: ALICE_UID,
      assignedRole: "ALMACEN",
      label: "Almacén",
      active: true,
      maxUses: 5,
      usedCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    strangerDb.collection("invite_codes").doc(code).update({
      usedCount: 1,
      updatedAt: pastDate(2000),
    })
  );
  // Owner CAN increment usedCount during approval flow
  await assertSucceeds(
    codeRef.update({
      usedCount: 1,
      updatedAt: pastDate(1500),
    })
  );

  // 3. vendor_invoices financial consistency: PAGADA with paidUsd < netPayableUsd or ABONADA with paidUsd == 0 MUST FAIL
  const invBase = {
    userId: ALICE_UID,
    companyId: "comp_1",
    purchaseRequestId: "pr_1",
    purchaseRequestCode: "OC-0001",
    supplierId: "sup_1",
    supplierName: "Proveedor Demo",
    supplierRif: "J-00001001-1",
    invoiceNumber: "FAC-001",
    controlNumber: "00-0001",
    issueDate: "2026-12-01",
    dueDate: "2026-12-15",
    subtotalUsd: 100,
    ivaUsd: 16,
    withholdingPercent: 0,
    withholdingUsd: 0,
    withholdingVoucherNo: "",
    netPayableUsd: 116,
    bcvRate: 52.0,
    lastPaymentRef: "",
    notes: "",
    createdAt: created,
    updatedAt: created,
  };
  await assertFails(
    aliceDb.collection("workspaces").doc(wsId).collection("vendor_invoices").doc("inv_bad_pagada").set({
      ...invBase,
      paidUsd: 10,
      status: "PAGADA",
    })
  );
  await assertFails(
    aliceDb.collection("workspaces").doc(wsId).collection("vendor_invoices").doc("inv_bad_abonada").set({
      ...invBase,
      paidUsd: 0,
      status: "ABONADA",
    })
  );
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(wsId).collection("vendor_invoices").doc("inv_good_pagada").set({
      ...invBase,
      paidUsd: 116,
      status: "PAGADA",
    })
  );

  // 4. Consistent blocking: once Bob is blocked, Bob CANNOT read workspace, subcollections, or member_credentials
  await assertSucceeds(
    wsRef.update({
      blockedUids: [BOB_UID],
      blockedEmails: ["bob@kalpe.app"],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(bobDb.collection("workspaces").doc(wsId).get());
  await assertFails(bobDb.collection("workspaces").doc(wsId).collection("vendor_invoices").get());
  await assertFails(bobDb.collection("workspaces").doc(wsId).collection("member_credentials").doc(BOB_UID).get());
});

test("Fase P3/P4 Backend & SaaS Security: fcm_tokens isolation, server-only counters/platform_config, superAdmin claim audit logs, and planTier lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "owner@kalpe.app" }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@kalpe.app" }).firestore();
  const superAdminDb = testEnv
    .authenticatedContext("kalpe_admin_01", { email: "admin@kalpe.app", kalpeSuperAdmin: true })
    .firestore();
  const created = pastDate(8000);

  // 1. FCM token CRUD strictly owner-only
  const tokenRef = aliceDb.collection("users").doc(ALICE_UID).collection("fcm_tokens").doc("dev_01");
  await assertSucceeds(
    tokenRef.set({
      userId: ALICE_UID,
      token: "fcm_token_abcdef1234567890_valid_device",
      platform: "ANDROID",
      deviceModel: "Pixel 8",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(tokenRef.get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("fcm_tokens").doc("dev_01").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("fcm_tokens").doc("dev_01").update({
      active: false,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    tokenRef.update({
      active: false,
      updatedAt: pastDate(2000),
    })
  );

  // 2. Atomic counters are server-write-only
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("counters").doc("DELIVERY_NOTE").set({
      seq: 999,
      updatedAt: created,
    })
  );

  // 3. platform_config/bcv_rate: client write denied, authenticated get allowed
  await assertFails(
    aliceDb.collection("platform_config").doc("bcv_rate").set({
      rate: 999.99,
      updatedAt: created,
    })
  );
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("platform_config").doc("bcv_rate").set({
      rate: 54.12,
      currency: "USD_VES",
      effectiveDate: "2026-12-19",
      updatedAt: created,
    });
    await ctx.firestore().collection("platform_audit_logs").doc("log_01").set({
      action: "ADMIN_VERIFY_VENDOR",
      adminUid: "kalpe_admin_01",
      targetId: "vendor_1",
      createdAt: created,
    });
  });
  await assertSucceeds(aliceDb.collection("platform_config").doc("bcv_rate").get());
  await assertFails(aliceDb.collection("platform_config").get());

  // 4. platform_audit_logs strictly gated by kalpeSuperAdmin custom claim
  await assertFails(aliceDb.collection("platform_audit_logs").doc("log_01").get());
  await assertFails(aliceDb.collection("platform_audit_logs").get());
  await assertSucceeds(superAdminDb.collection("platform_audit_logs").doc("log_01").get());
  await assertSucceeds(superAdminDb.collection("platform_audit_logs").get());
  await assertFails(
    superAdminDb.collection("platform_audit_logs").doc("log_02").set({
      action: "FORGED",
      createdAt: created,
    })
  );

  // 5. Workspace owner CANNOT self-upgrade planTier directly from client
  const wsRef = aliceDb.collection("workspaces").doc("ws_plan_lock");
  await assertSucceeds(
    wsRef.set({
      ownerUid: ALICE_UID,
      name: "Plan Lock Org",
      ownerName: "Owner",
      hasSecurityPin: false,
      memberUids: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA" },
      memberNames: { [ALICE_UID]: "Owner" },
      memberEmails: { [ALICE_UID]: "owner@kalpe.app" },
      blockedUids: [],
      blockedEmails: [],
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    wsRef.update({
      planTier: "ENTERPRISE",
      updatedAt: pastDate(1000),
    })
  );
});

test("Mobiliario y Equipos (company_fixed_assets), plantillas PDF con colores y uniformCondition NUEVO/USADO", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "owner@kalpe.app" }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@kalpe.app" }).firestore();
  const created = pastDate(9000);

  // 1. Personal company_fixed_assets CRUD & validation
  const assetRef = aliceDb.collection("users").doc(ALICE_UID).collection("company_fixed_assets").doc("asset_01");
  await assertSucceeds(
    assetRef.set({
      userId: ALICE_UID,
      companyId: "comp_1",
      assetCode: "MOB-001",
      name: "Escritorio Ejecutivo L",
      category: "Mobiliario de Oficina",
      locationArea: "Oficina Principal",
      assignedResponsible: "Administración",
      brandModelSerial: "Melamina Roble / SN-2026",
      acquisitionDate: "2026-12-10",
      acquisitionCostUsd: 320.0,
      status: "OPERATIVO",
      notes: "Buen estado",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("company_fixed_assets").doc("asset_bad").set({
      userId: ALICE_UID,
      companyId: "comp_1",
      assetCode: "EQP-001",
      name: "Laptop",
      category: "Equipos de Computación",
      locationArea: "Oficina",
      assignedResponsible: "",
      acquisitionCostUsd: -10,
      status: "INVALID_STATE",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("company_fixed_assets").get());

  // 2. Shared workspace company_fixed_assets RBAC
  const wsId = "ws_assets_01";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("workspaces").doc(wsId).set({
      ownerUid: ALICE_UID,
      name: "Grupo Kálpe",
      ownerName: "Owner",
      hasSecurityPin: false,
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "ALMACEN" },
      memberNames: { [ALICE_UID]: "Owner", [BOB_UID]: "Bob" },
      memberEmails: { [ALICE_UID]: "owner@kalpe.app", [BOB_UID]: "bob@kalpe.app" },
      blockedUids: [],
      blockedEmails: [],
      lastJoinCode: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  const wsAssetRef = aliceDb.collection("workspaces").doc(wsId).collection("company_fixed_assets").doc("eqp_01");
  await assertSucceeds(
    wsAssetRef.set({
      userId: ALICE_UID,
      companyId: "comp_1",
      assetCode: "EQP-001",
      name: "Impresora Multifuncional",
      category: "Equipos de Computación",
      locationArea: "Recepción",
      assignedResponsible: "Ana Pérez",
      brandModelSerial: "Epson L3250",
      acquisitionDate: "2026-12-12",
      acquisitionCostUsd: 245.5,
      status: "OPERATIVO",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(bobDb.collection("workspaces").doc(wsId).collection("company_fixed_assets").get());
  await assertFails(
    bobDb.collection("workspaces").doc(wsId).collection("company_fixed_assets").doc("eqp_02").set({
      userId: BOB_UID,
      companyId: "comp_1",
      assetCode: "EQP-002",
      name: "Silla",
      category: "Mobiliario de Oficina",
      locationArea: "Almacén",
      assignedResponsible: "",
      acquisitionCostUsd: 80,
      status: "OPERATIVO",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 3. Expanded NoteTemplateConfig with colors & customSubtitle/legalClause/signatureCenterLabel
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("note_templates").doc("comp_1__NOTA_ENTREGA").set({
      userId: ALICE_UID,
      companyId: "comp_1",
      templateType: "NOTA_ENTREGA",
      customTitle: "NOTA DE ENTREGA CORPORATIVA",
      customSubtitle: "División Operaciones",
      headerNote: "Documento oficial",
      introText: "Detalle de despacho autorizado:",
      legalClause: "El receptor asume custodia del material entregado.",
      footerNote: "Emitido por Kálpe",
      signatureLeftLabel: "ENTREGADO POR",
      signatureCenterLabel: "TRANSPORTADO POR",
      signatureRightLabel: "RECIBIDO POR",
      logoPosition: "LEFT",
      logoScale: 1.0,
      fontScale: 1.0,
      primaryColorHex: "#1E3A8A",
      accentColorHex: "#0EA5E9",
      showPrices: true,
      showCodes: true,
      showSignatures: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 4. Recruitment candidate uniformCondition NUEVO / USADO
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recruitment_candidates").doc("cand_nuevo").set({
      userId: ALICE_UID,
      companyId: "comp_1",
      fullName: "Carlos Rivas",
      cedula: "V-20111222",
      phone: "04141112233",
      email: "",
      targetRole: "Operario",
      targetWorkCenter: "Sede Principal",
      stage: "PRUEBA_TECNICA",
      interviewNotes: "",
      uniformCondition: "NUEVO",
      salaryExpectationUsd: 250,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("workspace transport VIAJE-003 repairs legacy null createdAt/empty userId and accepts driver GPS fields", async () => {
  const wsId = "ws_transport_viaje3";
  const created = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("workspaces").doc(wsId).set({
      ownerUid: ALICE_UID,
      name: "Grupo Manserca",
      ownerName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "GERENCIA", [BOB_UID]: "TRANSPORTE" },
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Luis" },
      memberEmails: { [ALICE_UID]: "alice@test.com", [BOB_UID]: "luis@test.com" },
      lastJoinCode: "MANS1234",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("workspaces").doc(wsId).collection("transport_trips").doc("viaje_003").set({
      userId: "",
      companyId: "comp_manserca",
      tripCode: "VIAJE-003",
      driverName: "LUIS MANUEL GONZALEZ",
      vehicleName: "vans",
      vehiclePlate: "JHJJJ",
      originName: "Sede Principal",
      originAddress: "Caracas",
      originLat: 10.4806,
      originLng: -66.9036,
      destinationName: "EPA",
      destinationAddress: "",
      destinationMapsUrl: "",
      destinationLat: 0,
      destinationLng: 0,
      purpose: "retiro de materiales",
      tripDate: "19/12/2026",
      departureTime: "",
      arrivalTime: "",
      returnTime: "",
      distanceKm: 0,
      estimatedMinutes: 0,
      status: "PROGRAMADO",
      linkedDocumentRef: "",
      linkedDeliveryNoteIds: [],
      stops: [
        { stopId: "s1", order: 1, destinationType: "PROVEEDOR", destinationName: "EPA", address: "", mapsUrl: "", latitude: 0, longitude: 0, status: "PENDIENTE" },
        { stopId: "s2", order: 2, destinationType: "PROVEEDOR", destinationName: "EL GAMA", address: "", mapsUrl: "", latitude: 0, longitude: 0, status: "PENDIENTE" },
        { stopId: "s3", order: 3, destinationType: "PROVEEDOR", destinationName: "FARMATODO", address: "", mapsUrl: "", latitude: 0, longitude: 0, status: "PENDIENTE" },
      ],
      activeStopId: "s1",
      notes: "",
      createdAt: null,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const tripRef = bobDb.collection("workspaces").doc(wsId).collection("transport_trips").doc("viaje_003");
  await assertSucceeds(
    tripRef.update({
      userId: BOB_UID,
      status: "EN_RUTA",
      departureTime: "09:43",
      driverUserId: BOB_UID,
      driverWorkerId: "worker_luis",
      driverLat: 10.488,
      driverLng: -66.879,
      driverLocationAddress: "Av. Principal, Caracas, Venezuela",
      driverLocationUpdatedAt: "2026-12-19 09:43",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    tripRef.update({
      driverLat: 95.0,
      updatedAt: pastDate(500),
    })
  );
});

test("Industrial Wave A & Distribution Wave B rules enforce roles, immutability, LIQUIDADA lock, and B2B market fields", async () => {
  const wsId = "ws_industrial_full";
  const PROD_UID = "prod_user_001";
  const QA_UID = "qa_user_001";
  const SALES_UID = "sales_user_001";
  const created = pastDate(5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("workspaces").doc(wsId).set({
      ownerUid: ALICE_UID,
      name: "Industrias Kálpe",
      ownerName: "Alice",
      memberUids: [ALICE_UID, PROD_UID, QA_UID, SALES_UID],
      memberRoles: {
        [ALICE_UID]: "GERENCIA",
        [PROD_UID]: "PRODUCCION",
        [QA_UID]: "CALIDAD",
        [SALES_UID]: "VENTAS",
      },
      memberNames: {
        [ALICE_UID]: "Alice",
        [PROD_UID]: "Pedro",
        [QA_UID]: "Quique",
        [SALES_UID]: "Sara",
      },
      memberEmails: {
        [ALICE_UID]: "alice@test.com",
        [PROD_UID]: "prod@test.com",
        [QA_UID]: "qa@test.com",
        [SALES_UID]: "sales@test.com",
      },
      industryProfile: "MULTIGIRO",
      enabledModules: [
        "CORE_ERP",
        "MULTIALMACEN_FEFO",
        "MANUFACTURA_QA",
        "DISTRIBUCION_DSD",
        "ENVASES_COMODATO",
        "KALPE_MARKET",
      ],
      lastJoinCode: "IND2026X",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("market_vendors").doc("vnd_01").set({
      ownerUid: ALICE_UID,
      companyName: "Industrias Kálpe",
      rif: "J-50123456-7",
      vendorType: "PRODUCTOS",
      categories: ["Alimentos y Bebidas"],
      description: "Planta distribuidora",
      phone: "+584141234567",
      emails: ["alice@test.com"],
      address: "Caracas",
      mapsUrl: "",
      latitude: 10.48,
      longitude: -66.9,
      coverageZones: ["Caracas"],
      logisticsMode: "DELIVERY_GRATIS",
      minOrderUsd: 50,
      fixedFreightUsd: 0,
      paymentTerms: "CONTADO",
      verifiedStatus: "PENDIENTE",
      trustScore: 500,
      completedOrdersCount: 0,
      onTimeRatePercent: 100,
      planTier: "FREE",
      acceptedTermsAt: created,
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  const prodDb = testEnv.authenticatedContext(PROD_UID).firestore();
  const qaDb = testEnv.authenticatedContext(QA_UID).firestore();
  const salesDb = testEnv.authenticatedContext(SALES_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const wsProd = prodDb.collection("workspaces").doc(wsId);
  const wsQa = qaDb.collection("workspaces").doc(wsId);
  const wsSales = salesDb.collection("workspaces").doc(wsId);
  const wsAlice = aliceDb.collection("workspaces").doc(wsId);

  // Wave A: Warehouse & Batch & BOM & OP & QA
  await assertSucceeds(
    wsProd.collection("warehouses").doc("wh_planta").set({
      userId: PROD_UID,
      companyId: "comp_ind",
      code: "ALM-PLANTA",
      name: "Planta Principal",
      warehouseType: "PLANTA",
      hazardCompatibility: "ALIMENTOS",
      temperatureControl: false,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  // VENTAS cannot create BOM formulas
  await assertFails(
    wsSales.collection("bom_formulas").doc("bom_fail").set({
      userId: SALES_UID,
      companyId: "comp_ind",
      bomCode: "FORM-NO",
      version: 1,
      outputProductId: "p_out",
      outputSku: "OUT-1",
      outputName: "Producto Final",
      outputQty: 100,
      outputUom: "L",
      expectedYieldPercent: 98,
      ingredients: [{ productId: "m1", quantity: 100, uom: "L" }],
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    wsProd.collection("bom_formulas").doc("bom_01").set({
      userId: PROD_UID,
      companyId: "comp_ind",
      bomCode: "FORM-01",
      version: 1,
      outputProductId: "p_out",
      outputSku: "OUT-1",
      outputName: "Desinfectante Pino",
      outputQty: 100,
      outputUom: "L",
      expectedYieldPercent: 98,
      ingredients: [{ productId: "m1", quantity: 100, uom: "L" }],
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    wsProd.collection("inventory_batches").doc("batch_01").set({
      userId: PROD_UID,
      companyId: "comp_ind",
      productId: "p_out",
      productSku: "OUT-1",
      productName: "Desinfectante Pino",
      warehouseId: "wh_planta",
      batchCode: "L-2026-001",
      sourceType: "PRODUCCION",
      initialQty: 100,
      availableQty: 100,
      unitCostUsd: 2.5,
      qaStatus: "CUARENTENA",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    wsProd.collection("production_orders").doc("op_01").set({
      userId: PROD_UID,
      companyId: "comp_ind",
      orderCode: "OP-2026-0001",
      bomId: "bom_01",
      outputProductId: "p_out",
      outputSku: "OUT-1",
      outputName: "Desinfectante Pino",
      sourceWarehouseId: "wh_planta",
      targetWarehouseId: "wh_planta",
      plannedQty: 100,
      actualProducedQty: 98,
      scrapQty: 2,
      status: "EN_CUARENTENA_QA",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    wsQa.collection("qa_inspections").doc("qa_01").set({
      userId: QA_UID,
      companyId: "comp_ind",
      batchId: "batch_01",
      batchCode: "L-2026-001",
      productId: "p_out",
      productName: "Desinfectante Pino",
      inspectorName: "Quique QA",
      parameters: [{ parameterName: "pH", expectedSpec: "6.5-7.5", measuredValue: "7.0", passed: true }],
      decision: "APROBADO",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Wave B: Price lists, sales orders, dispatch loads (lock after LIQUIDADA)
  await assertSucceeds(
    wsSales.collection("price_lists").doc("pl_01").set({
      userId: SALES_UID,
      companyId: "comp_ind",
      name: "Mayorista Caracas",
      channel: "MAYORISTA",
      items: [],
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    wsSales.collection("sales_orders").doc("ped_01").set({
      userId: SALES_UID,
      companyId: "comp_ind",
      orderCode: "PED-2026-0001",
      clientId: "cli_1",
      clientName: "Automercado Sol",
      orderMode: "MARKET_B2B",
      items: [{ productId: "p_out", quantity: 12, unitPriceUsd: 10 }],
      subtotalUsd: 120,
      ivaUsd: 19.2,
      totalUsd: 139.2,
      status: "CONFIRMADO",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    wsSales.collection("dispatch_loads").doc("load_01").set({
      userId: SALES_UID,
      companyId: "comp_ind",
      loadCode: "CARGA-2026-0001",
      sourceWarehouseId: "wh_planta",
      loadType: "DESPACHO_PREVENTA",
      driverName: "Luis",
      vehiclePlate: "AB123CD",
      maxCapacityKg: 3500,
      totalLoadedKg: 120,
      items: [{ productId: "p_out", loadedQty: 12 }],
      status: "EN_RUTA",
      createdAt: created,
      updatedAt: created,
    })
  );
  // Transition to LIQUIDADA succeeds, subsequent update MUST fail (immutable)
  await assertSucceeds(
    wsAlice.collection("dispatch_loads").doc("load_01").update({
      status: "LIQUIDADA",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    wsAlice.collection("dispatch_loads").doc("load_01").update({
      driverName: "Alterado",
      updatedAt: pastDate(500),
    })
  );

  // Returnable containers & immutable container_movements
  await assertSucceeds(
    wsSales.collection("returnable_containers").doc("rc_01").set({
      userId: SALES_UID,
      companyId: "comp_ind",
      clientId: "cli_1",
      clientName: "Automercado Sol",
      containerSku: "ENV-BOT-19L",
      containerName: "Botellón 19L",
      balanceQty: 10,
      unitDepositUsd: 8,
      createdAt: created,
      updatedAt: created,
    })
  );
  // Non-integer or zero movement quantity rejected
  await assertFails(
    wsSales.collection("container_movements").doc("cm_bad").set({
      userId: SALES_UID,
      companyId: "comp_ind",
      clientId: "cli_1",
      containerSku: "ENV-BOT-19L",
      movementType: "ENTREGA_LLENO",
      quantity: 0,
      createdAt: created,
    })
  );
  await assertSucceeds(
    wsSales.collection("container_movements").doc("cm_01").set({
      userId: SALES_UID,
      companyId: "comp_ind",
      clientId: "cli_1",
      containerSku: "ENV-BOT-19L",
      movementType: "ENTREGA_LLENO",
      quantity: 10,
      createdAt: created,
    })
  );
  await assertFails(
    wsAlice.collection("container_movements").doc("cm_01").update({ quantity: 5 })
  );
  await assertFails(wsAlice.collection("container_movements").doc("cm_01").delete());

  // Comodato assets
  await assertSucceeds(
    wsSales.collection("comodato_assets").doc("com_01").set({
      userId: SALES_UID,
      companyId: "comp_ind",
      assetCode: "DISP-001",
      assetName: "Dispensador Industrial",
      clientId: "cli_1",
      clientName: "Automercado Sol",
      minMonthlyPurchaseUsd: 250,
      status: "INSTALADO",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Market listings accept optional B2B DSD / returnable fields
  await assertSucceeds(
    aliceDb.collection("market_listings").doc("mlst_b2b_01").set({
      vendorId: "vnd_01",
      ownerUid: ALICE_UID,
      vendorName: "Industrias Kálpe",
      vendorVerified: false,
      itemType: "PRODUCTO",
      sku: "AGU-19L",
      title: "Botellón Agua 19L",
      description: "Agua purificada retornable",
      category: "Alimentos y Bebidas",
      uom: "UND",
      priceMode: "PRECIO_FIJO",
      publicPriceUsd: 3.5,
      includesIva: true,
      minQty: 10,
      availability: "EN_STOCK",
      coverageZones: ["Caracas"],
      searchTokens: ["agua", "botellon"],
      priceValidUntil: "2027-01-31",
      salesUom: "PALETA",
      tierPricing: [{ minQty: 50, unitPriceUsd: 3.0 }],
      requiresReturnableContainer: true,
      returnableContainerSku: "ENV-BOT-19L",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Pre-Prod Audit v2 (1): market_orders price/items immutability and SUSPENDIDO vendor block", async () => {
  const buyerUid = "buyer_v2_01";
  const vendorUid = "vendor_v2_01";
  const created = pastDate(10000);
  const buyerDb = testEnv.authenticatedContext(buyerUid, { email: "buyer_v2@kalpe.app" }).firestore();
  const vendorDb = testEnv.authenticatedContext(vendorUid, { email: "vendor_v2@kalpe.app" }).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("market_vendors").doc("vnd_active").set({
      ownerUid: vendorUid,
      companyName: "Proveedor Activo C.A.",
      rif: "J-11111111-1",
      vendorType: "PRODUCTOS",
      categories: ["Quimicos"],
      description: "Activo",
      phone: "04141111111",
      emails: ["vendor_v2@kalpe.app"],
      address: "Caracas",
      mapsUrl: "",
      latitude: 10.5,
      longitude: -66.9,
      coverageZones: ["Caracas"],
      logisticsMode: "DELIVERY_GRATIS",
      minOrderUsd: 10,
      fixedFreightUsd: 0,
      paymentTerms: "CONTADO",
      verifiedStatus: "VERIFICADO",
      trustScore: 700,
      completedOrdersCount: 5,
      onTimeRatePercent: 100,
      planTier: "PRO",
      acceptedTermsAt: created,
      active: true,
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("market_vendors").doc("vnd_suspended").set({
      ownerUid: vendorUid,
      companyName: "Proveedor Suspendido C.A.",
      rif: "J-22222222-2",
      vendorType: "PRODUCTOS",
      categories: ["Quimicos"],
      description: "Suspendido",
      phone: "04142222222",
      emails: ["vendor_v2@kalpe.app"],
      address: "Caracas",
      mapsUrl: "",
      latitude: 10.5,
      longitude: -66.9,
      coverageZones: ["Caracas"],
      logisticsMode: "DELIVERY_GRATIS",
      minOrderUsd: 10,
      fixedFreightUsd: 0,
      paymentTerms: "CONTADO",
      verifiedStatus: "SUSPENDIDO",
      trustScore: 100,
      completedOrdersCount: 0,
      onTimeRatePercent: 0,
      planTier: "FREE",
      acceptedTermsAt: created,
      active: false,
      createdAt: created,
      updatedAt: created,
    });
  });

  const baseOrder = {
    orderCode: "MKT-V2-001",
    buyerWorkspaceId: buyerUid,
    buyerName: "Comprador V2 C.A.",
    buyerRif: "J-33333333-3",
    buyerPurchaseRequestId: "pr_v2_1",
    vendorId: "vnd_suspended",
    vendorOwnerUid: vendorUid,
    vendorWorkspaceId: "",
    vendorName: "Proveedor Suspendido C.A.",
    sourceRfqId: "",
    items: [{ sku: "CL-1", description: "Cloro", qty: 10, unitPriceUsd: 5.0 }],
    subtotalUsd: 50,
    ivaUsd: 8,
    freightUsd: 0,
    totalUsd: 58,
    deliveryAddress: "Chacao",
    deliveryMapsUrl: "",
    paymentTerms: "CONTADO",
    status: "ENVIADA",
    vendorInvoiceNumber: "",
    vendorControlNumber: "",
    notes: "",
    createdAt: created,
    updatedAt: created,
  };

  // Creating order for SUSPENDIDO vendor or mismatched vendorOwnerUid MUST FAIL
  await assertFails(buyerDb.collection("market_orders").doc("ord_susp").set(baseOrder));
  await assertFails(
    buyerDb.collection("market_orders").doc("ord_spoof_owner").set({
      ...baseOrder,
      vendorId: "vnd_active",
      vendorOwnerUid: "someone_else",
    })
  );

  // Valid order for VERIFICADO vendor succeeds
  const orderRef = buyerDb.collection("market_orders").doc("ord_ok_v2");
  await assertSucceeds(
    orderRef.set({
      ...baseOrder,
      vendorId: "vnd_active",
      vendorName: "Proveedor Activo C.A.",
    })
  );

  // Vendor attempting to inflate totalUsd / items while accepting MUST FAIL
  await assertFails(
    vendorDb.collection("market_orders").doc("ord_ok_v2").update({
      status: "ACEPTADA_PROVEEDOR",
      totalUsd: 999,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    vendorDb.collection("market_orders").doc("ord_ok_v2").update({
      status: "ACEPTADA_PROVEEDOR",
      items: [{ sku: "CL-1", description: "Cloro", qty: 10, unitPriceUsd: 50.0 }],
      subtotalUsd: 500,
      updatedAt: pastDate(2000),
    })
  );
  // Buyer attempting to reduce totalUsd while cancelling MUST FAIL
  await assertFails(
    orderRef.update({
      status: "CANCELADA",
      totalUsd: 1,
      updatedAt: pastDate(1500),
    })
  );
  // Legitimate accept without financial tampering succeeds
  await assertSucceeds(
    vendorDb.collection("market_orders").doc("ord_ok_v2").update({
      status: "ACEPTADA_PROVEEDOR",
      notes: "Confirmado",
      updatedAt: pastDate(1200),
    })
  );
});

test("Pre-Prod Audit v2 (2-3): QA bypass block, product cost protection, and COMPRAS vendor_invoice restrictions", async () => {
  const created = pastDate(12000);
  const wsId = "ws_rbac_v2";
  const OWNER_UID = "owner_v2";
  const SALES_UID = "sales_v2";
  const TRANS_UID = "trans_v2";
  const QA_UID = "qa_v2";
  const COMPRAS_UID = "compras_v2";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("workspaces").doc(wsId).set({
      ownerUid: OWNER_UID,
      name: "Planta Segura",
      ownerName: "Owner",
      memberUids: [OWNER_UID, SALES_UID, TRANS_UID, QA_UID, COMPRAS_UID],
      memberRoles: {
        [OWNER_UID]: "GERENCIA",
        [SALES_UID]: "VENTAS",
        [TRANS_UID]: "TRANSPORTE",
        [QA_UID]: "CALIDAD",
        [COMPRAS_UID]: "COMPRAS",
      },
      memberNames: {
        [OWNER_UID]: "Owner",
        [SALES_UID]: "Ventas",
        [TRANS_UID]: "Transporte",
        [QA_UID]: "Calidad",
        [COMPRAS_UID]: "Compras",
      },
      memberEmails: {
        [OWNER_UID]: "owner@v2.app",
        [SALES_UID]: "sales@v2.app",
        [TRANS_UID]: "trans@v2.app",
        [QA_UID]: "qa@v2.app",
        [COMPRAS_UID]: "compras@v2.app",
      },
      lastJoinCode: "SEC2026V",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("workspaces").doc(wsId).collection("inventory_batches").doc("batch_qa_1").set({
      userId: OWNER_UID,
      companyId: "comp_1",
      productId: "prod_1",
      productSku: "SKU-1",
      productName: "Quimico Base",
      warehouseId: "wh_1",
      batchCode: "L-QA-01",
      sourceType: "PRODUCCION",
      initialQty: 50,
      availableQty: 50,
      unitCostUsd: 4,
      qaStatus: "CUARENTENA",
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("workspaces").doc(wsId).collection("products").doc("prod_1").set({
      userId: OWNER_UID,
      companyId: "comp_1",
      sku: "SKU-1",
      category: "Quimicos",
      description: "Quimico Base",
      uom: "L",
      ivaPercent: 16,
      averageCostUsd: 4,
      minStock: 5,
      currentStock: 100,
      specs: "N/A",
      createdAt: created,
      updatedAt: created,
    });
  });

  const salesWs = testEnv.authenticatedContext(SALES_UID).firestore().collection("workspaces").doc(wsId);
  const transWs = testEnv.authenticatedContext(TRANS_UID).firestore().collection("workspaces").doc(wsId);
  const qaWs = testEnv.authenticatedContext(QA_UID).firestore().collection("workspaces").doc(wsId);
  const comprasWs = testEnv.authenticatedContext(COMPRAS_UID).firestore().collection("workspaces").doc(wsId);

  // VENTAS and TRANSPORTE CANNOT approve/change qaStatus on inventory_batches
  await assertFails(
    salesWs.collection("inventory_batches").doc("batch_qa_1").update({
      qaStatus: "APROBADO",
      updatedAt: pastDate(3000),
    })
  );
  await assertFails(
    transWs.collection("inventory_batches").doc("batch_qa_1").update({
      qaStatus: "APROBADO",
      updatedAt: pastDate(3000),
    })
  );
  // CALIDAD CAN release qaStatus
  await assertSucceeds(
    qaWs.collection("inventory_batches").doc("batch_qa_1").update({
      qaStatus: "APROBADO",
      updatedAt: pastDate(2500),
    })
  );

  // TRANSPORTE CANNOT alter averageCostUsd on products, but CAN update currentStock only
  await assertFails(
    transWs.collection("products").doc("prod_1").update({
      averageCostUsd: 0.01,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    transWs.collection("products").doc("prod_1").update({
      currentStock: 92,
      updatedAt: pastDate(1800),
    })
  );

  // COMPRAS CANNOT create a vendor_invoice already marked PAGADA or with paidUsd > 0
  const baseVInv = {
    userId: COMPRAS_UID,
    companyId: "comp_1",
    purchaseRequestId: "pr_1",
    purchaseRequestCode: "OC-01",
    supplierId: "sup_1",
    supplierName: "Proveedor Uno",
    supplierRif: "J-99999999-9",
    invoiceNumber: "F-001",
    controlNumber: "00-001",
    issueDate: "2026-12-20",
    dueDate: "2027-01-20",
    subtotalUsd: 100,
    ivaUsd: 16,
    withholdingPercent: 75,
    withholdingUsd: 12,
    withholdingVoucherNo: "",
    netPayableUsd: 104,
    paidUsd: 104,
    bcvRate: 54,
    status: "PAGADA",
    lastPaymentRef: "FAKE-REF",
    notes: "Intento fraude",
    createdAt: created,
    updatedAt: created,
  };
  await assertFails(comprasWs.collection("vendor_invoices").doc("vinv_fraud").set(baseVInv));
  await assertSucceeds(
    comprasWs.collection("vendor_invoices").doc("vinv_ok").set({
      ...baseVInv,
      paidUsd: 0,
      status: "PENDIENTE",
      lastPaymentRef: "",
      notes: "Factura pendiente",
    })
  );
});

test("Pre-Prod Audit v2 (4-5): Private RFQ invite enforcement, unilateral vendor connection denial, and blocked workspace list block", async () => {
  const created = pastDate(10000);
  const buyerUid = "buyer_v2_p4";
  const invitedVendorUid = "inv_vnd_uid";
  const uninvitedVendorUid = "uninv_vnd_uid";
  const blockedUid = "blocked_member_uid";

  const buyerDb = testEnv.authenticatedContext(buyerUid, { email: "buyer4@kalpe.app" }).firestore();
  const invitedDb = testEnv.authenticatedContext(invitedVendorUid, { email: "inv@kalpe.app" }).firestore();
  const uninvitedDb = testEnv.authenticatedContext(uninvitedVendorUid, { email: "uninv@kalpe.app" }).firestore();
  const blockedDb = testEnv.authenticatedContext(blockedUid, { email: "blocked@kalpe.app" }).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    for (const [vid, uid] of [["vnd_inv", invitedVendorUid], ["vnd_uninv", uninvitedVendorUid]]) {
      await adminDb.collection("market_vendors").doc(vid).set({
        ownerUid: uid,
        companyName: `Vendor ${vid}`,
        rif: "J-44444444-4",
        vendorType: "PRODUCTOS",
        categories: ["General"],
        description: "Test",
        phone: "04140000000",
        emails: ["v@kalpe.app"],
        address: "Caracas",
        mapsUrl: "",
        latitude: 10.5,
        longitude: -66.9,
        coverageZones: ["Caracas"],
        logisticsMode: "DELIVERY_GRATIS",
        minOrderUsd: 1,
        fixedFreightUsd: 0,
        paymentTerms: "CONTADO",
        verifiedStatus: "VERIFICADO",
        trustScore: 600,
        completedOrdersCount: 1,
        onTimeRatePercent: 100,
        planTier: "FREE",
        acceptedTermsAt: created,
        active: true,
        createdAt: created,
        updatedAt: created,
      });
    }
    await adminDb.collection("market_rfqs").doc("rfq_priv_1").set({
      rfqCode: "RFQ-PRIV-1",
      buyerWorkspaceId: buyerUid,
      buyerOwnerUid: buyerUid,
      buyerName: "Buyer Privado",
      sourceModule: "COMPRAS",
      title: "Compra Cerrada",
      category: "Quimicos",
      deliveryZone: "Caracas",
      requiredDate: "2026-12-30",
      notes: "",
      items: [{ sku: "X1", description: "Insumo", uom: "UND", quantity: 5 }],
      invitedVendorIds: ["vnd_inv"],
      invitedVendorOwnerUids: [invitedVendorUid],
      isOpenMarket: false,
      status: "ABIERTA",
      awardedVendorId: "",
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("workspaces").doc("ws_blocked_list").set({
      ownerUid: buyerUid,
      name: "Workspace Bloqueo",
      ownerName: "Buyer",
      memberUids: [buyerUid, blockedUid],
      blockedUids: [blockedUid],
      blockedEmails: ["blocked@kalpe.app"],
      memberRoles: { [buyerUid]: "GERENCIA", [blockedUid]: "VENTAS" },
      memberNames: { [buyerUid]: "Buyer", [blockedUid]: "Blocked" },
      memberEmails: { [buyerUid]: "buyer4@kalpe.app", [blockedUid]: "blocked@kalpe.app" },
      lastJoinCode: "BLK2026X",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  // Uninvited vendor CANNOT quote private RFQ
  const quoteBase = {
    rfqId: "rfq_priv_1",
    items: [{ sku: "X1", unitPriceUsd: 10, includesIva: false, subtotalUsd: 50 }],
    subtotalUsd: 50,
    ivaUsd: 8,
    freightUsd: 0,
    totalUsd: 58,
    deliveryDays: 2,
    paymentTerms: "CONTADO",
    validUntil: "2026-12-31",
    notes: "",
    status: "ENVIADA",
    createdAt: created,
    updatedAt: created,
  };
  await assertFails(
    uninvitedDb.collection("market_rfqs").doc("rfq_priv_1").collection("quotes").doc("vnd_uninv").set({
      ...quoteBase,
      vendorId: "vnd_uninv",
      vendorOwnerUid: uninvitedVendorUid,
      vendorName: "Vendor vnd_uninv",
    })
  );
  // Invited vendor CAN quote private RFQ
  await assertSucceeds(
    invitedDb.collection("market_rfqs").doc("rfq_priv_1").collection("quotes").doc("vnd_inv").set({
      ...quoteBase,
      vendorId: "vnd_inv",
      vendorOwnerUid: invitedVendorUid,
      vendorName: "Vendor vnd_inv",
    })
  );

  // Vendor CANNOT create unilateral market_connections in buyer's workspace
  await assertFails(
    invitedDb.collection("market_connections").doc(`${buyerUid}_vnd_inv`).set({
      buyerWorkspaceId: buyerUid,
      buyerName: "Buyer",
      vendorId: "vnd_inv",
      vendorOwnerUid: invitedVendorUid,
      vendorName: "Vendor vnd_inv",
      localSupplierId: "",
      status: "VIP_APROBADO",
      vipDiscountPercent: 5,
      customPrices: {},
      approvedCreditDays: 30,
      autoSyncPrices: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Blocked user CANNOT get workspace doc, subcollections, unfiltered list, or list buyer's workspaces
  await assertFails(blockedDb.collection("workspaces").doc("ws_blocked_list").get());
  await assertFails(blockedDb.collection("workspaces").doc("ws_blocked_list").collection("products").get());
  await assertFails(blockedDb.collection("workspaces").get());
  await assertFails(
    blockedDb.collection("workspaces").where("memberUids", "array-contains", buyerUid).get()
  );
  // Active owner CAN list
  await assertSucceeds(
    buyerDb.collection("workspaces").where("memberUids", "array-contains", buyerUid).get()
  );
});

test("Pre-Prod Audit v2 (6): warehouse_transfers userId acceptance, LIQUIDADA delete block, and companyId immutability", async () => {
  const created = pastDate(10000);
  const wsId = "ws_dsd_v2";
  const OWNER_UID = "owner_dsd_v2";
  const ALMACEN_UID = "almacen_dsd_v2";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("workspaces").doc(wsId).set({
      ownerUid: OWNER_UID,
      name: "Distribuidora DSD",
      ownerName: "Owner",
      memberUids: [OWNER_UID, ALMACEN_UID],
      memberRoles: { [OWNER_UID]: "GERENCIA", [ALMACEN_UID]: "ALMACEN" },
      memberNames: { [OWNER_UID]: "Owner", [ALMACEN_UID]: "Almacen" },
      memberEmails: { [OWNER_UID]: "owner@dsd.app", [ALMACEN_UID]: "almacen@dsd.app" },
      lastJoinCode: "DSD2026X",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("workspaces").doc(wsId).collection("dispatch_loads").doc("load_liq").set({
      userId: ALMACEN_UID,
      companyId: "comp_a",
      loadCode: "CARGA-LIQ-1",
      sourceWarehouseId: "wh_a",
      loadType: "DESPACHO_PREVENTA",
      driverName: "Carlos",
      vehiclePlate: "XYZ987",
      maxCapacityKg: 3000,
      totalLoadedKg: 200,
      items: [{ productId: "p1", loadedQty: 10 }],
      status: "LIQUIDADA",
      createdAt: created,
      updatedAt: created,
    });
  });

  const ownerWs = testEnv.authenticatedContext(OWNER_UID).firestore().collection("workspaces").doc(wsId);
  const almWs = testEnv.authenticatedContext(ALMACEN_UID).firestore().collection("workspaces").doc(wsId);

  // warehouse_transfers with userId succeeds; missing userId fails
  await assertFails(
    almWs.collection("warehouse_transfers").doc("trs_missing_uid").set({
      companyId: "comp_a",
      transferCode: "TRS-000001",
      fromWarehouseId: "wh_a",
      toWarehouseId: "wh_b",
      status: "EN_TRANSITO",
      items: [{ productId: "p1", quantity: 5 }],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    almWs.collection("warehouse_transfers").doc("trs_ok").set({
      userId: ALMACEN_UID,
      companyId: "comp_a",
      transferCode: "TRS-000002",
      fromWarehouseId: "wh_a",
      toWarehouseId: "wh_b",
      status: "EN_TRANSITO",
      items: [{ productId: "p1", quantity: 5 }],
      createdAt: created,
      updatedAt: created,
    })
  );

  // companyId immutability on update
  await assertFails(
    almWs.collection("warehouse_transfers").doc("trs_ok").update({
      companyId: "comp_b",
      updatedAt: pastDate(2000),
    })
  );

  // LIQUIDADA dispatch_loads CANNOT be deleted even by GERENCIA
  await assertFails(ownerWs.collection("dispatch_loads").doc("load_liq").delete());
});

test("Wave C (POS_HORECA): COMERCIO_HORECA company config, MESERO vs CAJERO RBAC, immutable CERRADA shift, and GERENCIA-only void", async () => {
  const created = pastDate(10000);
  const wsId = "ws_horeca_c";
  const GERENCIA_UID = "gerencia_horeca_c";
  const CAJERO_UID = "cajero_horeca_c";
  const MESERO_UID = "mesero_horeca_c";
  const COMPANY_ID = "comp_horeca_1";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("workspaces").doc(wsId).set({
      ownerUid: GERENCIA_UID,
      name: "Bodegón & Café Kálpe",
      ownerName: "Owner",
      memberUids: [GERENCIA_UID, CAJERO_UID, MESERO_UID],
      blockedUids: [],
      blockedEmails: [],
      memberRoles: {
        [GERENCIA_UID]: "GERENCIA",
        [CAJERO_UID]: "CAJERO",
        [MESERO_UID]: "MESERO",
      },
      memberNames: {
        [GERENCIA_UID]: "Gerente",
        [CAJERO_UID]: "Cajero 1",
        [MESERO_UID]: "Mesero 1",
      },
      memberEmails: {
        [GERENCIA_UID]: "ger@horeca.app",
        [CAJERO_UID]: "caj@horeca.app",
        [MESERO_UID]: "mes@horeca.app",
      },
      industryProfile: "COMERCIO_HORECA",
      enabledModules: ["CORE_ERP", "POS_HORECA", "MULTIALMACEN_FEFO", "MANUFACTURA_QA"],
      lastJoinCode: "HORECA26",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("workspaces").doc(wsId).collection("products").doc("prod_cafe").set({
      userId: GERENCIA_UID,
      companyId: COMPANY_ID,
      sku: "CAF-01",
      category: "Cafetería",
      description: "Café Latte Grande",
      uom: "UND",
      ivaPercent: 16,
      averageCostUsd: 1.0,
      minStock: 5,
      currentStock: 20,
      specs: "",
      createdAt: created,
      updatedAt: created,
    });
  });

  const gerenciaWs = testEnv.authenticatedContext(GERENCIA_UID).firestore().collection("workspaces").doc(wsId);
  const cajeroWs = testEnv.authenticatedContext(CAJERO_UID).firestore().collection("workspaces").doc(wsId);
  const meseroWs = testEnv.authenticatedContext(MESERO_UID).firestore().collection("workspaces").doc(wsId);

  // 1. Create company with COMERCIO_HORECA & POS_HORECA settings
  await assertSucceeds(
    gerenciaWs.collection("companies").doc(COMPANY_ID).set({
      userId: GERENCIA_UID,
      name: "Café & Licor Caracas C.A.",
      shortName: "CAFELICOR",
      rif: "J-50123456-7",
      fiscalAddress: "Chacao, Caracas",
      withholdingAgent: true,
      withholdingPercent: 75,
      warehouseName: "Barra Principal",
      prefixOc: "OC",
      prefixNe: "NE",
      nextNeNumber: 1,
      nextOcNumber: 1,
      industryProfile: "COMERCIO_HORECA",
      enabledModules: ["CORE_ERP", "POS_HORECA", "MULTIALMACEN_FEFO", "MANUFACTURA_QA"],
      posBusinessSubtype: "CAFETERIA_RESTAURANTE",
      posEnableTablesAndKds: true,
      posAutoDeductBom: true,
      posAllowNegativeStockOverride: false,
      posThermalPaperWidthMm: 80,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 2. MESERO cannot open a shift; CAJERO can open shift
  const shiftBase = {
    companyId: COMPANY_ID,
    shiftCode: "CAJA-2026-0001",
    registerName: "Caja 1",
    cashierUid: CAJERO_UID,
    cashierName: "Cajero 1",
    bcvRateAtOpen: 55.0,
    openingCashUsd: 50.0,
    openingCashBs: 500.0,
    status: "ABIERTA",
    expectedTotals: { EFECTIVO_USD: 0 },
    declaredTotals: {},
    differenceUsd: 0,
    differenceBs: 0,
    ticketsCount: 0,
    voidedCount: 0,
    openedAt: "2026-12-23T08:00:00Z",
    closedAt: "",
    notes: "",
    createdAt: created,
    updatedAt: created,
  };
  await assertFails(
    meseroWs.collection("pos_shifts").doc("shift_fail").set({ ...shiftBase, userId: MESERO_UID })
  );
  await assertSucceeds(
    cajeroWs.collection("pos_shifts").doc("shift_1").set({ ...shiftBase, userId: CAJERO_UID })
  );

  // 3. MESERO can manage tables and create/update EN_COCINA orders, CANNOT charge (COBRADA)
  await assertSucceeds(
    meseroWs.collection("pos_tables").doc("table_1").set({
      userId: MESERO_UID,
      companyId: COMPANY_ID,
      tableCode: "M01",
      name: "Mesa 1",
      zone: "SALON",
      capacity: 4,
      status: "OCUPADA",
      activeOrderId: "order_1",
      activeOrderTotalUsd: 11.6,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  const orderBase = {
    companyId: COMPANY_ID,
    shiftId: "shift_1",
    ticketCode: "TK-2026-0001",
    orderChannel: "MESA",
    tableId: "table_1",
    tableName: "Mesa 1",
    cashierName: "Cajero 1",
    waiterName: "Mesero 1",
    customerName: "Cliente Contado",
    customerRif: "",
    items: [
      {
        productId: "prod_cafe",
        sku: "CAF-01",
        description: "Café Latte Grande",
        quantity: 2,
        unitPriceUsd: 5.0,
        discountPercent: 0,
        modifiers: ["Sin azúcar"],
        station: "BARRA",
        kdsStatus: "PENDIENTE",
        bomId: "",
        lineTotalUsd: 10.0,
      },
    ],
    subtotalUsd: 10.0,
    ivaUsd: 1.6,
    tipUsd: 0.0,
    totalUsd: 11.6,
    bcvRate: 55.0,
    payments: [],
    changeUsd: 0,
    changeBs: 0,
    voidReason: "",
    isNonFiscalNotice: true,
    notes: "",
    createdAt: created,
    updatedAt: created,
  };

  await assertFails(
    meseroWs.collection("pos_orders").doc("order_fail_cob").set({
      ...orderBase,
      userId: MESERO_UID,
      status: "COBRADA",
    })
  );
  await assertSucceeds(
    meseroWs.collection("pos_orders").doc("order_1").set({
      ...orderBase,
      userId: MESERO_UID,
      status: "EN_COCINA",
    })
  );
  await assertFails(
    meseroWs.collection("pos_orders").doc("order_1").update({
      status: "COBRADA",
      updatedAt: pastDate(2000),
    })
  );

  // 4. CAJERO can charge order_1 (COBRADA), deduct stock & create SALIDA_POS kardex, CANNOT void COBRADA, CANNOT delete
  await assertSucceeds(
    cajeroWs.collection("pos_orders").doc("order_1").update({
      status: "COBRADA",
      payments: [{ method: "EFECTIVO_USD", amountUsd: 11.6, amountBs: 0, reference: "" }],
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    cajeroWs.collection("products").doc("prod_cafe").update({
      currentStock: 18,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    cajeroWs.collection("kardex").doc("kdx_pos_1").set({
      userId: CAJERO_UID,
      companyId: COMPANY_ID,
      productId: "prod_cafe",
      productSku: "CAF-01",
      productName: "Café Latte Grande",
      movementType: "SALIDA_POS",
      documentRef: "TK-2026-0001",
      quantity: 2,
      unitCostUsd: 1.0,
      resultingStock: 18,
      notes: "Venta mostrador",
      actorName: "Cajero 1",
      createdAt: created,
    })
  );

  await assertFails(
    cajeroWs.collection("pos_orders").doc("order_1").update({
      status: "ANULADA",
      voidReason: "Intento cajero",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(cajeroWs.collection("pos_orders").doc("order_1").delete());

  // 5. Only GERENCIA/ADMINISTRACION can void COBRADA with voidReason, and ANULADA becomes immutable
  await assertFails(
    gerenciaWs.collection("pos_orders").doc("order_1").update({
      status: "ANULADA",
      voidReason: "",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    gerenciaWs.collection("pos_orders").doc("order_1").update({
      status: "ANULADA",
      voidReason: "Error en bebida",
      notes: "Reversado",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    gerenciaWs.collection("pos_orders").doc("order_1").update({
      status: "COBRADA",
      updatedAt: pastDate(500),
    })
  );

  // 6. CAJERO can record VENTA_POS entry and close shift (CERRADA); CERRADA shift is immutable and cannot be deleted
  await assertSucceeds(
    cajeroWs.collection("accounting_entries").doc("acc_pos_z1").set({
      userId: CAJERO_UID,
      companyId: COMPANY_ID,
      entryDate: "2026-12-23",
      entryType: "INGRESO",
      category: "VENTA_POS",
      concept: "Cierre Z CAJA-2026-0001",
      documentRef: "CAJA-2026-0001",
      paymentMethod: "MIXTO",
      amountUsd: 11.6,
      bcvRate: 55.0,
      linkedServiceId: "",
      notes: "Cierre POS",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    cajeroWs.collection("pos_shifts").doc("shift_1").update({
      status: "CERRADA",
      declaredTotals: { EFECTIVO_USD: 61.6 },
      closedAt: "2026-12-23T18:00:00Z",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    gerenciaWs.collection("pos_shifts").doc("shift_1").update({
      notes: "Editar turno cerrado",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(gerenciaWs.collection("pos_shifts").doc("shift_1").delete());
});

test("Final Audit Patch: CAJERO permissions on inventory_batches, returnables, clients balance, and CREDITO_POS invoices", async () => {
  const created = pastDate(10000);
  const wsId = "ws_cajero_audit_final";
  const GERENCIA_UID = "gerencia_caj_final";
  const CAJERO_UID = "cajero_caj_final";
  const COMPANY_ID = "comp_caj_1";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("workspaces").doc(wsId).set({
      ownerUid: GERENCIA_UID,
      name: "Bodegón Kálpe Audit",
      ownerName: "Owner",
      memberUids: [GERENCIA_UID, CAJERO_UID],
      blockedUids: [],
      blockedEmails: [],
      memberRoles: { [GERENCIA_UID]: "GERENCIA", [CAJERO_UID]: "CAJERO" },
      memberNames: { [GERENCIA_UID]: "Gerente", [CAJERO_UID]: "Cajero Audit" },
      memberEmails: { [GERENCIA_UID]: "ger@audit.app", [CAJERO_UID]: "caj@audit.app" },
      industryProfile: "COMERCIO_HORECA",
      enabledModules: ["CORE_ERP", "POS_HORECA", "MULTIALMACEN_FEFO"],
      lastJoinCode: "AUDIT26X",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("workspaces").doc(wsId).collection("inventory_batches").doc("batch_pos_1").set({
      userId: GERENCIA_UID,
      companyId: COMPANY_ID,
      productId: "prod_licor",
      productSku: "LIC-01",
      productName: "Cerveza Retornable",
      warehouseId: "wh_barra",
      batchCode: "L-POS-01",
      sourceType: "COMPRA",
      initialQty: 50,
      availableQty: 50,
      unitCostUsd: 1.2,
      qaStatus: "APROBADO",
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("workspaces").doc(wsId).collection("inventory_batches").doc("batch_quar_1").set({
      userId: GERENCIA_UID,
      companyId: COMPANY_ID,
      productId: "prod_licor",
      productSku: "LIC-01",
      productName: "Cerveza Retornable",
      warehouseId: "wh_barra",
      batchCode: "L-QUAR-01",
      sourceType: "COMPRA",
      initialQty: 10,
      availableQty: 10,
      unitCostUsd: 1.2,
      qaStatus: "CUARENTENA",
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("workspaces").doc(wsId).collection("clients").doc("cli_pos_1").set({
      userId: GERENCIA_UID,
      companyId: COMPANY_ID,
      name: "Cliente VIP POS",
      address: "Altamira, Caracas",
      contactName: "Juan Pérez",
      contactPhone: "0414-0001122",
      dotationSummary: "Cliente mostrador",
      rif: "V-12345678",
      creditLimitUsd: 200,
      creditDays: 15,
      currentBalanceUsd: 20,
      creditBlocked: false,
      createdAt: created,
      updatedAt: created,
    });
  });

  const cajeroWs = testEnv.authenticatedContext(CAJERO_UID).firestore().collection("workspaces").doc(wsId);

  // 1. CAJERO CAN deduct inventory_batches.availableQty, CANNOT change qaStatus or unitCostUsd
  await assertSucceeds(
    cajeroWs.collection("inventory_batches").doc("batch_pos_1").update({
      availableQty: 44,
      updatedAt: pastDate(3000),
    })
  );
  await assertFails(
    cajeroWs.collection("inventory_batches").doc("batch_quar_1").update({
      qaStatus: "APROBADO",
      updatedAt: pastDate(3000),
    })
  );
  await assertFails(
    cajeroWs.collection("inventory_batches").doc("batch_pos_1").update({
      availableQty: 40,
      unitCostUsd: 0.01,
      updatedAt: pastDate(2500),
    })
  );

  // 2. CAJERO CAN create & update returnable_containers and create container_movements
  const retAccRef = cajeroWs.collection("returnable_containers").doc("cacc_pos_1");
  await assertSucceeds(
    retAccRef.set({
      userId: CAJERO_UID,
      companyId: COMPANY_ID,
      clientId: "cli_pos_1",
      clientName: "Cliente VIP POS",
      containerSku: "ENV-355",
      containerName: "Caja 355ml",
      balanceQty: 2,
      unitDepositUsd: 3.0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    retAccRef.update({
      balanceQty: 1,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    cajeroWs.collection("container_movements").doc("cmov_pos_1").set({
      userId: CAJERO_UID,
      companyId: COMPANY_ID,
      clientId: "cli_pos_1",
      clientName: "Cliente VIP POS",
      containerSku: "ENV-355",
      containerName: "Caja 355ml",
      movementType: "ENTREGA_LLENO",
      quantity: 2,
      unitDepositUsd: 3.0,
      totalDepositUsd: 6.0,
      documentRef: "TK-2026-0099",
      actorName: "Cajero Audit",
      notes: "Entrega mostrador",
      createdAt: created,
    })
  );

  // 3. CAJERO CAN update ONLY clients.currentBalanceUsd + updatedAt, CANNOT alter creditLimitUsd or other fields
  await assertSucceeds(
    cajeroWs.collection("clients").doc("cli_pos_1").update({
      currentBalanceUsd: 45,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    cajeroWs.collection("clients").doc("cli_pos_1").update({
      currentBalanceUsd: 0,
      creditLimitUsd: 99999,
      updatedAt: pastDate(1500),
    })
  );
  await assertFails(
    cajeroWs.collection("clients").doc("cli_pos_1").update({
      creditBlocked: true,
      updatedAt: pastDate(1500),
    })
  );
  const gerenciaWs = testEnv.authenticatedContext(GERENCIA_UID).firestore().collection("workspaces").doc(wsId);
  await assertSucceeds(
    gerenciaWs.collection("clients").doc("cli_pos_1").update({
      creditLimitUsd: 350,
      updatedAt: pastDate(1200),
    })
  );

  // 4. CAJERO CAN create client_invoices ONLY with paymentMethod == 'CREDITO_POS'
  const basePosInvoice = {
    userId: CAJERO_UID,
    companyId: COMPANY_ID,
    invoiceNumber: "POS-CRED-0001",
    controlNumber: "TK-2026-0099",
    salesOpportunityId: "order_pos_99",
    salesProposalCode: "TK-2026-0099",
    clientName: "Cliente VIP POS",
    clientRif: "V-12345678",
    issueDate: "2026-12-23",
    dueDate: "2027-01-07",
    items: [{ productId: "prod_licor", sku: "LIC-01", description: "Cerveza", quantity: 5, unitPriceUsd: 5 }],
    subtotalUsd: 25,
    ivaPercent: 0,
    ivaUsd: 0,
    totalUsd: 25,
    collectedUsd: 0,
    bcvRate: 55.0,
    status: "EMITIDA",
    paymentMethod: "CREDITO_POS",
    paymentRef: "TK-2026-0099",
    notes: "Venta a crédito desde Caja POS",
    createdAt: created,
    updatedAt: created,
  };
  await assertSucceeds(cajeroWs.collection("client_invoices").doc("cinv_pos_ok").set(basePosInvoice));
  await assertFails(
    cajeroWs.collection("client_invoices").doc("cinv_pos_bad_method").set({
      ...basePosInvoice,
      paymentMethod: "CREDITO_DSD",
    })
  );
});

test("Adenda Final: multi-user updates preserve userId and ALMACEN/CAJERO DEPOSITO_ENVASES entries", async () => {
  const created = pastDate(10000);
  const wsId = "ws_adenda_final";
  const GERENCIA_UID = "ger_adenda";
  const ALMACEN_UID = "alm_adenda";
  const PRODUCCION_UID = "prod_adenda";
  const CALIDAD_UID = "qa_adenda";
  const VENTAS_UID = "ven_adenda";
  const CAJERO_UID = "caj_adenda";
  const COMPANY_ID = "comp_adenda_1";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("workspaces").doc(wsId).set({
      ownerUid: GERENCIA_UID,
      name: "Planta Integral Kálpe",
      ownerName: "Gerente",
      memberUids: [GERENCIA_UID, ALMACEN_UID, PRODUCCION_UID, CALIDAD_UID, VENTAS_UID, CAJERO_UID],
      blockedUids: [],
      blockedEmails: [],
      memberRoles: {
        [GERENCIA_UID]: "GERENCIA",
        [ALMACEN_UID]: "ALMACEN",
        [PRODUCCION_UID]: "PRODUCCION",
        [CALIDAD_UID]: "CALIDAD",
        [VENTAS_UID]: "VENTAS",
        [CAJERO_UID]: "CAJERO",
      },
      memberNames: {
        [GERENCIA_UID]: "Gerente",
        [ALMACEN_UID]: "Almacen",
        [PRODUCCION_UID]: "Produccion",
        [CALIDAD_UID]: "Calidad",
        [VENTAS_UID]: "Ventas",
        [CAJERO_UID]: "Cajero",
      },
      memberEmails: {
        [GERENCIA_UID]: "g@kalpe.app",
        [ALMACEN_UID]: "a@kalpe.app",
        [PRODUCCION_UID]: "p@kalpe.app",
        [CALIDAD_UID]: "q@kalpe.app",
        [VENTAS_UID]: "v@kalpe.app",
        [CAJERO_UID]: "c@kalpe.app",
      },
      industryProfile: "MANUFACTURA_QUIMICA",
      enabledModules: ["CORE_ERP", "MULTIALMACEN_FEFO", "MANUFACTURA_BOM", "DISTRIBUCION_DSD", "POS_HORECA"],
      lastJoinCode: "ADENDA26",
      active: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  const gerenciaWs = testEnv.authenticatedContext(GERENCIA_UID).firestore().collection("workspaces").doc(wsId);
  const almacenWs = testEnv.authenticatedContext(ALMACEN_UID).firestore().collection("workspaces").doc(wsId);
  const prodWs = testEnv.authenticatedContext(PRODUCCION_UID).firestore().collection("workspaces").doc(wsId);
  const qaWs = testEnv.authenticatedContext(CALIDAD_UID).firestore().collection("workspaces").doc(wsId);
  const ventasWs = testEnv.authenticatedContext(VENTAS_UID).firestore().collection("workspaces").doc(wsId);
  const cajeroWs = testEnv.authenticatedContext(CAJERO_UID).firestore().collection("workspaces").doc(wsId);

  // 1. Multi-user update on warehouses (created by ALMACEN, updated by PRODUCCION without changing userId)
  const whRef = almacenWs.collection("warehouses").doc("wh_adenda_1");
  await assertSucceeds(
    whRef.set({
      userId: ALMACEN_UID,
      companyId: COMPANY_ID,
      code: "ALM-PT",
      name: "Almacén Producto Terminado",
      warehouseType: "PRODUCTO_TERMINADO",
      hazardCompatibility: "GENERAL",
      temperatureControl: false,
      address: "Zona Industrial",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    prodWs.collection("warehouses").doc("wh_adenda_1").update({
      name: "Almacén PT Actualizado",
      active: true,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    prodWs.collection("warehouses").doc("wh_adenda_1").update({
      userId: PRODUCCION_UID,
      name: "Hijack userId",
      updatedAt: pastDate(1500),
    })
  );

  // 2. Multi-user update on bom_formulas (created by PRODUCCION, updated by CALIDAD without changing userId)
  const bomRef = prodWs.collection("bom_formulas").doc("bom_adenda_1");
  await assertSucceeds(
    bomRef.set({
      userId: PRODUCCION_UID,
      companyId: COMPANY_ID,
      bomCode: "BOM-CLORO-01",
      version: 1,
      outputProductId: "prod_cloro",
      outputSku: "CLORO-5L",
      outputName: "Cloro Industrial 5L",
      outputQty: 100,
      outputUom: "LT",
      expectedYieldPercent: 98,
      estimatedLaborCostUsd: 10,
      estimatedOverheadCostUsd: 5,
      ingredients: [{ productId: "mp_hipo", productSku: "HIPO-01", productName: "Hipoclorito", quantity: 15, uom: "LT", baseQuantity: 15, scrapAllowancePercent: 2 }],
      processSteps: ["Mezcla"],
      safetyPpeNotes: "Guantes",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    qaWs.collection("bom_formulas").doc("bom_adenda_1").update({
      expectedYieldPercent: 97,
      safetyPpeNotes: "Guantes y gafas",
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    qaWs.collection("bom_formulas").doc("bom_adenda_1").update({
      userId: CALIDAD_UID,
      expectedYieldPercent: 95,
      updatedAt: pastDate(1500),
    })
  );

  // 3. Multi-user update on price_lists (created by VENTAS, updated by GERENCIA without changing userId)
  const plistRef = ventasWs.collection("price_lists").doc("plist_adenda_1");
  await assertSucceeds(
    plistRef.set({
      userId: VENTAS_UID,
      companyId: COMPANY_ID,
      name: "Lista Mayorista Q1",
      channel: "MAYORISTA",
      currency: "USD",
      items: [{ productId: "prod_cloro", productSku: "CLORO-5L", productName: "Cloro 5L", unitPriceUsd: 4.5, uom: "GAL", minQty: 1 }],
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    gerenciaWs.collection("price_lists").doc("plist_adenda_1").update({
      name: "Lista Mayorista Q1 Revisada",
      active: true,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    gerenciaWs.collection("price_lists").doc("plist_adenda_1").update({
      userId: GERENCIA_UID,
      name: "Overwrite userId",
      updatedAt: pastDate(1500),
    })
  );

  // 4. ALMACEN & CAJERO can record accounting_entries with category == DEPOSITO_ENVASES (blocked for disallowed categories)
  const baseDepEntry = {
    companyId: COMPANY_ID,
    entryDate: "2026-12-23",
    entryType: "INGRESO",
    category: "DEPOSITO_ENVASES",
    concept: "Cobro garantía ENV-355 x5 — Bodegón Central",
    documentRef: "DEP-0001",
    paymentMethod: "GARANTIA_ENVASE",
    amountUsd: 15.0,
    bcvRate: 55.0,
    linkedServiceId: "cli_1",
    notes: "Garantía envases",
    createdAt: created,
    updatedAt: created,
  };
  await assertSucceeds(
    almacenWs.collection("accounting_entries").doc("acc_dep_alm").set({ ...baseDepEntry, userId: ALMACEN_UID })
  );
  await assertSucceeds(
    cajeroWs.collection("accounting_entries").doc("acc_dep_caj").set({ ...baseDepEntry, userId: CAJERO_UID })
  );
  await assertFails(
    almacenWs.collection("accounting_entries").doc("acc_alm_bad").set({
      ...baseDepEntry,
      userId: ALMACEN_UID,
      category: "GASTO_OPERATIVO",
    })
  );
  await assertFails(
    cajeroWs.collection("accounting_entries").doc("acc_caj_bad").set({
      ...baseDepEntry,
      userId: CAJERO_UID,
      category: "VENTA_DSD",
    })
  );
});

test("Cierre Definitivo: fcm_tokens createdAt immutability, CAJERO CREDITO_POS constraints, CAJERO/MESERO RBAC denials, and terminal locks", async () => {
  const created = pastDate(10000);
  const wsId = "ws_cierre_definitivo";
  const GERENCIA_UID = "ger_cierre";
  const CAJERO_UID = "caj_cierre";
  const MESERO_UID = "mes_cierre";
  const PRODUCCION_UID = "prod_cierre";
  const VENTAS_UID = "ven_cierre";
  const COMPANY_ID = "comp_cierre_1";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("workspaces").doc(wsId).set({
      ownerUid: GERENCIA_UID,
      name: "Restaurante & Planta Kálpe",
      ownerName: "Gerente",
      memberUids: [GERENCIA_UID, CAJERO_UID, MESERO_UID, PRODUCCION_UID, VENTAS_UID],
      blockedUids: [],
      blockedEmails: [],
      memberRoles: {
        [GERENCIA_UID]: "GERENCIA",
        [CAJERO_UID]: "CAJERO",
        [MESERO_UID]: "MESERO",
        [PRODUCCION_UID]: "PRODUCCION",
        [VENTAS_UID]: "VENTAS",
      },
      memberNames: {
        [GERENCIA_UID]: "Gerente",
        [CAJERO_UID]: "Cajero",
        [MESERO_UID]: "Mesero",
        [PRODUCCION_UID]: "Produccion",
        [VENTAS_UID]: "Ventas",
      },
      memberEmails: {
        [GERENCIA_UID]: "g@kalpe.app",
        [CAJERO_UID]: "c@kalpe.app",
        [MESERO_UID]: "m@kalpe.app",
        [PRODUCCION_UID]: "p@kalpe.app",
        [VENTAS_UID]: "v@kalpe.app",
      },
      industryProfile: "COMERCIO_HORECA",
      enabledModules: ["CORE_ERP", "POS_HORECA", "CATALOGS", "FINANCE", "OPERATIONS", "HR_PAYROLL", "MACHINERY", "PURCHASES"],
      lastJoinCode: "CIERRE26",
      active: true,
      createdAt: created,
      updatedAt: created,
    });

    const wsRef = ctx.firestore().collection("workspaces").doc(wsId);
    await wsRef.collection("client_dotations").doc("dot_seed_1").set({
      userId: GERENCIA_UID,
      companyId: COMPANY_ID,
      clientId: "cli_1",
      clientName: "Cliente Seed",
      productSku: "SKU-01",
      productDescription: "Producto Seed",
      monthlyQuantity: 10,
      frequency: "MENSUAL",
      createdAt: created,
      updatedAt: created,
    });
    await wsRef.collection("production_orders").doc("op_done_1").set({
      userId: PRODUCCION_UID,
      companyId: COMPANY_ID,
      orderCode: "OP-2026-0001",
      bomId: "bom_1",
      outputProductId: "prod_1",
      outputSku: "SKU-01",
      outputName: "Producto Terminado",
      sourceWarehouseId: "wh_1",
      targetWarehouseId: "wh_2",
      plannedQty: 10,
      actualProducedQty: 10,
      scrapQty: 0,
      status: "COMPLETADA",
      createdAt: created,
      updatedAt: created,
    });
    await wsRef.collection("sales_orders").doc("ped_done_1").set({
      userId: VENTAS_UID,
      companyId: COMPANY_ID,
      orderCode: "PED-2026-0001",
      clientId: "cli_1",
      clientName: "Cliente Seed",
      orderMode: "PREVENTA",
      items: [{ productId: "prod_1", productSku: "SKU-01", productName: "Producto", uom: "UND", quantity: 1, unitPriceUsd: 10 }],
      subtotalUsd: 10,
      ivaUsd: 1.6,
      totalUsd: 11.6,
      status: "ENTREGADO",
      createdAt: created,
      updatedAt: created,
    });
  });

  // 1. fcm_tokens: create and update preserving createdAt; reject modifying createdAt
  const cajeroUserRoot = testEnv.authenticatedContext(CAJERO_UID).firestore().collection("users").doc(CAJERO_UID);
  const fcmRef = cajeroUserRoot.collection("fcm_tokens").doc("dev_android_1");
  await assertSucceeds(
    fcmRef.set({
      userId: CAJERO_UID,
      token: "fcm_token_valid_sample_1234567890",
      platform: "ANDROID",
      deviceModel: "Pixel 8",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    fcmRef.update({
      token: "fcm_token_rotated_sample_1234567890",
      platform: "ANDROID",
      deviceModel: "Pixel 8",
      active: true,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    fcmRef.update({
      token: "fcm_token_tamper_sample_1234567890",
      createdAt: pastDate(1000),
      updatedAt: pastDate(500),
    })
  );

  const gerenciaWs = testEnv.authenticatedContext(GERENCIA_UID).firestore().collection("workspaces").doc(wsId);
  const cajeroWs = testEnv.authenticatedContext(CAJERO_UID).firestore().collection("workspaces").doc(wsId);
  const meseroWs = testEnv.authenticatedContext(MESERO_UID).firestore().collection("workspaces").doc(wsId);
  const prodWs = testEnv.authenticatedContext(PRODUCCION_UID).firestore().collection("workspaces").doc(wsId);
  const ventasWs = testEnv.authenticatedContext(VENTAS_UID).firestore().collection("workspaces").doc(wsId);

  // 2. CAJERO client_invoices CREDITO_POS: reject collectedUsd > 0 or status != 'EMITIDA'
  const basePosInvoice = {
    userId: CAJERO_UID,
    companyId: COMPANY_ID,
    invoiceNumber: "FAC-POS-TK-0001",
    controlNumber: "CTRL-TK-0001",
    salesOpportunityId: "ord_pos_1",
    salesProposalCode: "TK-2026-0001",
    clientName: "Bodegón La Esquina",
    clientRif: "J-12345678-9",
    issueDate: "2026-12-23",
    dueDate: "2026-12-30",
    items: [],
    subtotalUsd: 40,
    ivaPercent: 0,
    ivaUsd: 0,
    totalUsd: 40,
    collectedUsd: 0,
    bcvRate: 55,
    status: "EMITIDA",
    paymentMethod: "CREDITO_POS",
    paymentRef: "TK-2026-0001",
    notes: "Crédito POS",
    createdAt: created,
    updatedAt: created,
  };
  await assertSucceeds(cajeroWs.collection("client_invoices").doc("inv_cajero_ok").set(basePosInvoice));
  await assertFails(
    cajeroWs.collection("client_invoices").doc("inv_cajero_paid").set({
      ...basePosInvoice,
      collectedUsd: 10,
    })
  );
  await assertFails(
    cajeroWs.collection("client_invoices").doc("inv_cajero_status").set({
      ...basePosInvoice,
      status: "COBRADA",
    })
  );

  // 3. CAJERO and MESERO denied from writing suppliers, workers, delivery_notes (create), or deleting client_dotations
  const supplierDoc = {
    name: "Proveedor Test",
    rif: "J-99999999-1",
    paymentTerms: "CONTADO",
    pricesIncludeIva: true,
    minOrderUsd: 50,
    logisticsMode: "RETIRO_PROPIO",
    fixedFreightUsd: 0,
    corridor: "Caracas",
    distanceKm: 5,
    travelMinutes: 15,
    phone: "+584140000000",
    createdAt: created,
    updatedAt: created,
  };
  await assertFails(cajeroWs.collection("suppliers").doc("sup_caj").set({ ...supplierDoc, userId: CAJERO_UID }));
  await assertFails(meseroWs.collection("suppliers").doc("sup_mes").set({ ...supplierDoc, userId: MESERO_UID }));

  const workerDoc = {
    companyId: COMPANY_ID,
    companyName: "Restaurante",
    cedula: "V-12345678",
    fullName: "Juan Pérez",
    role: "OPERADOR",
    workCenter: "Sede 1",
    status: "ACTIVO",
    hireDate: "2026-01-01",
    exitDate: "",
    shirtSize: "M",
    pantsSize: "32",
    bootSize: "42",
    createdAt: created,
    updatedAt: created,
  };
  await assertFails(cajeroWs.collection("workers").doc("wrk_caj").set({ ...workerDoc, userId: CAJERO_UID }));
  await assertFails(meseroWs.collection("workers").doc("wrk_mes").set({ ...workerDoc, userId: MESERO_UID }));
  await assertFails(cajeroWs.collection("client_dotations").doc("dot_seed_1").delete());
  await assertFails(meseroWs.collection("client_dotations").doc("dot_seed_1").delete());

  // 4. Terminal locks: production_orders COMPLETADA immutable; sales_orders ENTREGADO blocked for VENTAS, allowed for GERENCIA
  await assertFails(
    prodWs.collection("production_orders").doc("op_done_1").update({
      notes: "Mutación post-completada",
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    ventasWs.collection("sales_orders").doc("ped_done_1").update({
      notes: "Mutación post-entrega por ventas",
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    gerenciaWs.collection("sales_orders").doc("ped_done_1").update({
      notes: "Ajuste autorizado por gerencia",
      updatedAt: pastDate(2000),
    })
  );
});
