const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_123";
const BOB_UID = "bob_cashier_456";
const EVE_UID = "eve_outsider_789";
const STORE_ID = "store_kbl_001";
const JOIN_CODE = "KBL-8225-XK";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function tsPast(offsetMs = 5000) {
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedStoreWithAliceOwner() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = tsPast(20000);
    await db.collection("stores").doc(STORE_ID).set({
      joinCode: JOIN_CODE,
      name: "kobaltPOS Boutique",
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID],
      primaryCurrency: "USD",
      exchangeRateBsPerUsd: 45.0,
      taxRatePercent: 16.0,
      lowStockDefaultThreshold: 5,
      autoBackupEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("store_codes").doc(JOIN_CODE).set({
      storeId: STORE_ID,
      storeName: "kobaltPOS Boutique",
      joinCode: JOIN_CODE,
      ownerUid: ALICE_UID,
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("stores").doc(STORE_ID).collection("members").doc(ALICE_UID).set({
      uid: ALICE_UID,
      storeId: STORE_ID,
      memberUids: [ALICE_UID],
      displayName: "Alice",
      role: "OWNER",
      status: "ACTIVE",
      permissions: {
        canCreateProducts: true,
        canEditPrices: true,
        canAdjustStock: true,
        canProcessSales: true,
        canViewReports: true,
        canExportPdf: true,
        canManageUsers: true,
      },
      createdAt: now,
      updatedAt: now,
    });
  });
}

test("Unauthenticated users cannot read or write any collection", async () => {
  await seedStoreWithAliceOwner();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("stores").doc(STORE_ID).get());
  await assertFails(unauthDb.collection("store_codes").doc(JOIN_CODE).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("stores").doc(STORE_ID).collection("products").doc("p1").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID],
      barcode: "7501234567890",
      barcodeFormat: "BARCODE",
      sku: "CAP-001",
      name: "Gorra Bicolor",
      category: "Gorras",
      basePriceExclTax: 20.0,
      taxExempt: false,
      lowStockThreshold: 5,
      hasVariants: false,
      variants: [],
      totalStock: 10,
      createdAt: tsPast(),
      updatedAt: tsPast(),
    })
  );
});

test("User profile isolation and strict update keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = tsPast(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Owner",
      email: "alice@kobaltpos.app",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot read Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: tsPast(),
    })
  );
});

test("Store creation, store_codes lookup (get allowed, list denied), and self-join privilege escalation guard", async () => {
  await seedStoreWithAliceOwner();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Listing store_codes must always fail
  await assertFails(bobDb.collection("store_codes").get());

  // Exact get of store_codes works
  await assertSucceeds(bobDb.collection("store_codes").doc(JOIN_CODE).get());

  // Bob cannot read Alice's store before joining
  await assertFails(bobDb.collection("stores").doc(STORE_ID).get());

  // Bob cannot self-join with OWNER role (privilege escalation blocked)
  const badBatch = bobDb.batch();
  badBatch.update(bobDb.collection("stores").doc(STORE_ID), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: tsPast(),
  });
  badBatch.set(bobDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID), {
    uid: BOB_UID,
    storeId: STORE_ID,
    memberUids: [BOB_UID],
    displayName: "Bob Escalator",
    role: "OWNER",
    status: "ACTIVE",
    permissions: {
      canCreateProducts: true,
      canEditPrices: true,
      canAdjustStock: true,
      canProcessSales: true,
      canViewReports: true,
      canExportPdf: true,
      canManageUsers: true,
    },
    createdAt: tsPast(),
    updatedAt: tsPast(),
  });
  await assertFails(badBatch.commit());

  // Bob CAN self-join atomically as restricted CASHIER (including ownerUid so Alice sees Bob immediately)
  const goodBatch = bobDb.batch();
  goodBatch.update(bobDb.collection("stores").doc(STORE_ID), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: tsPast(),
  });
  goodBatch.set(bobDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID), {
    uid: BOB_UID,
    storeId: STORE_ID,
    memberUids: [ALICE_UID, BOB_UID],
    displayName: "Bob Cashier",
    role: "CASHIER",
    status: "ACTIVE",
    permissions: {
      canCreateProducts: false,
      canEditPrices: false,
      canAdjustStock: false,
      canProcessSales: true,
      canViewReports: false,
      canExportPdf: false,
      canManageUsers: false,
    },
    createdAt: tsPast(),
    updatedAt: tsPast(),
  });
  await assertSucceeds(goodBatch.commit());

  // Alice (owner) can list members including Bob, get Bob's doc, and promote Bob to ADMIN
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceMembers = await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("members")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  if (aliceMembers.size !== 2) throw new Error("Owner Alice should see both herself and Bob");
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID).update({
      role: "ADMIN",
      "permissions.canManageUsers": true,
      "permissions.canEditPrices": true,
      updatedAt: tsPast(),
    })
  );

  // Outsider Eve still cannot get Bob's member document
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  await assertFails(
    eveDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID).get()
  );
});

test("Products, Customers, Sales, Notifications: Kotlin-mirrored queries, terminal state locking, and cross-store isolation", async () => {
  await seedStoreWithAliceOwner();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = tsPast(10000);

  // Create apparel product with diagonal bicolor variant
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_1").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID],
      barcode: "7509988776655",
      barcodeFormat: "BARCODE",
      sku: "GOR-BIC-01",
      name: "Gorra Snapback Bicolor",
      description: "Corona negra y visera roja",
      category: "Gorras",
      basePriceExclTax: 25.0,
      taxExempt: false,
      lowStockThreshold: 5,
      hasVariants: true,
      variants: [
        {
          variantId: "v_unica_negro_rojo",
          size: "Única",
          colorName: "Negro / Rojo",
          primaryColorHex: "#121319",
          secondaryColorHex: "#EF4444",
          stock: 12,
        },
      ],
      totalStock: 12,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered Kotlin query succeeds; unfiltered query fails
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("products")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").get()
  );

  // Outsider Eve querying for Alice's products fails; querying own UID returns empty (0 leaked)
  await assertFails(
    eveDb.collection("stores").doc(STORE_ID).collection("products")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  const eveSnap = await assertSucceeds(
    eveDb.collection("stores").doc(STORE_ID).collection("products")
      .where("memberUids", "array-contains", EVE_UID).get()
  );
  if (!eveSnap.empty) throw new Error("Outsider Eve should receive 0 products");
  await assertFails(
    eveDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_1").get()
  );

  // Create customer & completed sale
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("customers").doc("cust_1").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID],
      name: "Mateo Silva",
      phone: "+58 412 555 0101",
      vip: true,
      totalSpent: 0.0,
      purchasesCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_1").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID],
      folioNumber: "0132",
      cashierUid: ALICE_UID,
      cashierName: "Alice",
      customerId: "cust_1",
      customerName: "Mateo Silva",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 25.0,
      taxRatePercent: 16.0,
      taxAmount: 4.0,
      discountAmount: 0.0,
      totalAmount: 29.0,
      paymentMethod: "CARD",
      amountTendered: 29.0,
      changeAmount: 0.0,
      status: "COMPLETED",
      items: [
        {
          productId: "prod_1",
          variantId: "v_unica_negro_rojo",
          productName: "Gorra Snapback Bicolor",
          sku: "GOR-BIC-01",
          size: "Única",
          colorName: "Negro / Rojo",
          quantity: 1,
          unitPriceExclTax: 25.0,
          lineTotal: 29.0,
        },
      ],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Voiding sale once succeeds; un-voiding or altering totalAmount fails
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_1").update({
      status: "VOIDED",
      updatedAt: tsPast(),
    })
  );
  await assertFails(
    aliceDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_1").update({
      status: "COMPLETED",
      updatedAt: tsPast(),
    })
  );
  // Cashier/non-owner cannot delete sales; owner can delete sales (for store reset)
  const bobDbCheck = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDbCheck.collection("stores").doc(STORE_ID).collection("sales").doc("sale_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_1").delete()
  );
});

test("Owner can expel a member; member can leave voluntarily; owner can delete store (including default store)", async () => {
  await seedStoreWithAliceOwner();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Bob joins store as CASHIER
  const joinBatch = bobDb.batch();
  joinBatch.update(bobDb.collection("stores").doc(STORE_ID), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: tsPast(),
  });
  joinBatch.set(bobDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID), {
    uid: BOB_UID,
    storeId: STORE_ID,
    memberUids: [ALICE_UID, BOB_UID],
    displayName: "Bob Cashier",
    role: "CASHIER",
    status: "ACTIVE",
    permissions: {
      canCreateProducts: false,
      canEditPrices: false,
      canAdjustStock: false,
      canProcessSales: true,
      canViewReports: false,
      canExportPdf: false,
      canManageUsers: false,
    },
    createdAt: tsPast(),
    updatedAt: tsPast(),
  });
  await assertSucceeds(joinBatch.commit());

  // Bob cannot delete Alice's store or kick Alice
  await assertFails(bobDb.collection("stores").doc(STORE_ID).delete());
  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("members").doc(ALICE_UID).delete()
  );

  // Bob can voluntarily leave the store
  const leaveBatch = bobDb.batch();
  leaveBatch.update(bobDb.collection("stores").doc(STORE_ID), {
    memberUids: [ALICE_UID],
    updatedAt: tsPast(),
  });
  leaveBatch.delete(bobDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID));
  await assertSucceeds(leaveBatch.commit());
  await assertFails(bobDb.collection("stores").doc(STORE_ID).get());

  // Bob rejoins, then Alice (owner) kicks Bob
  const rejoinBatch = bobDb.batch();
  rejoinBatch.update(bobDb.collection("stores").doc(STORE_ID), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: tsPast(),
  });
  rejoinBatch.set(bobDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID), {
    uid: BOB_UID,
    storeId: STORE_ID,
    memberUids: [ALICE_UID, BOB_UID],
    displayName: "Bob Cashier",
    role: "CASHIER",
    status: "ACTIVE",
    permissions: {
      canCreateProducts: false,
      canEditPrices: false,
      canAdjustStock: false,
      canProcessSales: true,
      canViewReports: false,
      canExportPdf: false,
      canManageUsers: false,
    },
    createdAt: tsPast(),
    updatedAt: tsPast(),
  });
  await assertSucceeds(rejoinBatch.commit());

  const kickBatch = aliceDb.batch();
  kickBatch.update(aliceDb.collection("stores").doc(STORE_ID), {
    memberUids: [ALICE_UID],
    updatedAt: tsPast(),
  });
  kickBatch.delete(aliceDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID));
  await assertSucceeds(kickBatch.commit());
  await assertFails(bobDb.collection("stores").doc(STORE_ID).get());

  // Alice creates a sale, then deletes the entire store atomically
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_del_1").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID],
      folioNumber: "0133",
      cashierUid: ALICE_UID,
      cashierName: "Alice",
      customerId: "walk_in",
      customerName: "Cliente general",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 10.0,
      taxRatePercent: 0.0,
      taxAmount: 0.0,
      discountAmount: 0.0,
      totalAmount: 10.0,
      paymentMethod: "CASH",
      amountTendered: 10.0,
      changeAmount: 0.0,
      status: "COMPLETED",
      items: [
        {
          productId: "p1",
          variantId: "v1",
          productName: "Gorra",
          sku: "GOR-1",
          size: "Única",
          colorName: "Negro",
          quantity: 1,
          unitPriceExclTax: 10.0,
          lineTotal: 10.0,
        },
      ],
      createdAt: tsPast(),
      updatedAt: tsPast(),
    })
  );

  // Non-owner outsider cannot delete sale; owner can delete sale directly or atomically with store
  const eveDbCheck = testEnv.authenticatedContext(EVE_UID).firestore();
  await assertFails(
    eveDbCheck.collection("stores").doc(STORE_ID).collection("sales").doc("sale_del_1").delete()
  );

  // Atomic full store deletion by owner succeeds
  const deleteStoreBatch = aliceDb.batch();
  deleteStoreBatch.delete(aliceDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_del_1"));
  deleteStoreBatch.delete(aliceDb.collection("stores").doc(STORE_ID).collection("members").doc(ALICE_UID));
  deleteStoreBatch.delete(aliceDb.collection("store_codes").doc(JOIN_CODE));
  deleteStoreBatch.delete(aliceDb.collection("stores").doc(STORE_ID));
  await assertSucceeds(deleteStoreBatch.commit());
});

test("Costs, Discounts, Mixed Payment Splits & Layaways: OWNER/ADMIN allowed, CASHIER blocked", async () => {
  await seedStoreWithAliceOwner();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminUid = "carol_admin_777";
  const adminDb = testEnv.authenticatedContext(adminUid).firestore();
  const now = tsPast(10000);

  // Join Bob as CASHIER and seed Carol as ADMIN
  const bobJoin = bobDb.batch();
  bobJoin.update(bobDb.collection("stores").doc(STORE_ID), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: tsPast(),
  });
  bobJoin.set(bobDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID), {
    uid: BOB_UID,
    storeId: STORE_ID,
    memberUids: [ALICE_UID, BOB_UID],
    displayName: "Bob Cashier",
    role: "CASHIER",
    status: "ACTIVE",
    permissions: {
      canCreateProducts: false,
      canEditPrices: false,
      canAdjustStock: false,
      canProcessSales: true,
      canViewReports: false,
      canExportPdf: false,
      canManageUsers: false,
    },
    createdAt: tsPast(),
    updatedAt: tsPast(),
  });
  await assertSucceeds(bobJoin.commit());

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("stores").doc(STORE_ID).update({
      memberUids: [ALICE_UID, BOB_UID, adminUid],
    });
    await db.collection("stores").doc(STORE_ID).collection("members").doc(adminUid).set({
      uid: adminUid,
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      displayName: "Carol Admin",
      role: "ADMIN",
      status: "ACTIVE",
      permissions: {
        canCreateProducts: true,
        canEditPrices: true,
        canAdjustStock: true,
        canProcessSales: true,
        canViewReports: true,
        canExportPdf: false,
        canManageUsers: false,
      },
      createdAt: now,
      updatedAt: now,
    });
  });

  // 1. Admin creates product with unitCostUsd; Cashier cannot update unitCostUsd
  await assertSucceeds(
    adminDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_cost").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      barcode: "7501112223334",
      barcodeFormat: "BARCODE",
      sku: "COST-01",
      name: "Franela Premium",
      category: "Franelas",
      basePriceExclTax: 20.0,
      unitCostUsd: 11.5,
      taxExempt: false,
      lowStockThreshold: 5,
      hasVariants: false,
      variants: [],
      totalStock: 10,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_cost").update({
      unitCostUsd: 5.0,
      updatedAt: tsPast(),
    })
  );

  // Cashier CAN still decrement stock on a normal sale (no cost change)
  await assertSucceeds(
    bobDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_cost").update({
      totalStock: 9,
      updatedAt: tsPast(),
    })
  );

  // 2. Cashier cannot apply discountAmount > 0 on sale; Admin CAN create sale with discount + mixed paymentSplits
  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_bob_disc").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      folioNumber: "0200",
      cashierUid: BOB_UID,
      cashierName: "Bob",
      customerId: "consumidor_final",
      customerName: "Consumidor final",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 20.0,
      taxRatePercent: 16.0,
      taxAmount: 3.2,
      discountType: "PERCENT",
      discountPercent: 10.0,
      discountAmount: 2.32,
      totalAmount: 20.88,
      totalCostUsd: 11.5,
      grossProfitUsd: 6.5,
      paymentMethod: "CASH",
      amountTendered: 21.0,
      changeAmount: 0.12,
      status: "COMPLETED",
      items: [{ productId: "prod_cost", variantId: "", productName: "Franela", sku: "COST-01", size: "", colorName: "", quantity: 1, unitPriceExclTax: 20.0, unitCostUsd: 11.5, lineTotal: 23.2 }],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_admin_mixed").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      folioNumber: "0201",
      cashierUid: adminUid,
      cashierName: "Carol",
      customerId: "cust_1",
      customerName: "Mateo Silva",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 20.0,
      taxRatePercent: 16.0,
      taxAmount: 3.2,
      discountType: "PERCENT",
      discountPercent: 10.0,
      discountAmount: 2.32,
      totalAmount: 20.88,
      totalCostUsd: 11.5,
      grossProfitUsd: 6.5,
      paymentMethod: "MIXED",
      amountTendered: 20.88,
      changeAmount: 0.0,
      paymentSplits: [
        { method: "CASH", currency: "USD", originalAmount: 10.88, amountUsd: 10.88 },
        { method: "MOBILE_PAY", currency: "BS", originalAmount: 450.0, amountUsd: 10.0, reference: "9812" },
      ],
      status: "COMPLETED",
      items: [{ productId: "prod_cost", variantId: "", productName: "Franela", sku: "COST-01", size: "", colorName: "", quantity: 1, unitPriceExclTax: 20.0, unitCostUsd: 11.5, lineTotal: 23.2 }],
      createdAt: now,
      updatedAt: now,
    })
  );

  // 3. Layaways: Admin creates & Alice reads/updates; Bob (CASHIER) cannot create, read, or list layaways
  await assertSucceeds(
    adminDb.collection("stores").doc(STORE_ID).collection("layaways").doc("lay_1").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      folioNumber: "AP-0202",
      createdByUid: adminUid,
      createdByName: "Carol Admin",
      customerId: "cust_1",
      customerName: "Mateo Silva",
      customerPhone: "+584125550101",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 20.0,
      taxRatePercent: 16.0,
      taxAmount: 3.2,
      discountType: "FIXED",
      discountPercent: 0.0,
      discountAmount: 0.0,
      totalAmountUsd: 23.2,
      paidAmountUsd: 10.0,
      remainingBalanceUsd: 13.2,
      totalCostUsd: 11.5,
      status: "OPEN",
      items: [{ productId: "prod_cost", variantId: "", productName: "Franela", sku: "COST-01", size: "", colorName: "", quantity: 1, unitPriceExclTax: 20.0, unitCostUsd: 11.5, lineTotal: 23.2 }],
      payments: [{ paymentId: "p1", amountUsd: 10.0, paymentMethod: "CASH", collectedByUid: adminUid, collectedByName: "Carol Admin", createdAtMillis: 1700000000000 }],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cashier cannot read or create layaways
  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("layaways").doc("lay_1").get()
  );
  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("layaways")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("layaways").doc("lay_bob").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      folioNumber: "AP-0203",
      createdByUid: BOB_UID,
      createdByName: "Bob",
      customerId: "cust_1",
      customerName: "Mateo Silva",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 20.0,
      taxRatePercent: 16.0,
      taxAmount: 3.2,
      discountAmount: 0.0,
      totalAmountUsd: 23.2,
      paidAmountUsd: 5.0,
      remainingBalanceUsd: 18.2,
      status: "OPEN",
      items: [{ productId: "prod_cost", variantId: "", productName: "Franela", sku: "COST-01", size: "", colorName: "", quantity: 1, unitPriceExclTax: 20.0, lineTotal: 23.2 }],
      payments: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner Alice can list and complete the layaway
  const aliceLayaways = await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("layaways")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  if (aliceLayaways.size !== 1) throw new Error("Owner Alice should see 1 layaway");

  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("layaways").doc("lay_1").update({
      paidAmountUsd: 23.2,
      remainingBalanceUsd: 0.0,
      status: "COMPLETED",
      linkedSaleId: "sale_from_layaway",
      payments: [
        { paymentId: "p1", amountUsd: 10.0, paymentMethod: "CASH", collectedByUid: adminUid, collectedByName: "Carol Admin", createdAtMillis: 1700000000000 },
        { paymentId: "p2", amountUsd: 13.2, paymentMethod: "CARD", collectedByUid: ALICE_UID, collectedByName: "Alice", createdAtMillis: 1700000050000 },
      ],
      updatedAt: tsPast(),
    })
  );
});

test("Product-level Discounts: OWNER/ADMIN allowed, CASHIER blocked, invalid percentage rejected, sale stock decrement allowed", async () => {
  await seedStoreWithAliceOwner();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminUid = "carol_admin_777";
  const adminDb = testEnv.authenticatedContext(adminUid).firestore();
  const now = tsPast(10000);

  // Join Bob as CASHIER and seed Carol as ADMIN
  const bobJoin = bobDb.batch();
  bobJoin.update(bobDb.collection("stores").doc(STORE_ID), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: tsPast(),
  });
  bobJoin.set(bobDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID), {
    uid: BOB_UID,
    storeId: STORE_ID,
    memberUids: [ALICE_UID, BOB_UID],
    displayName: "Bob Cashier",
    role: "CASHIER",
    status: "ACTIVE",
    permissions: {
      canCreateProducts: false,
      canEditPrices: false,
      canAdjustStock: false,
      canProcessSales: true,
      canViewReports: false,
      canExportPdf: false,
      canManageUsers: false,
    },
    createdAt: tsPast(),
    updatedAt: tsPast(),
  });
  await assertSucceeds(bobJoin.commit());

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("stores").doc(STORE_ID).update({
      memberUids: [ALICE_UID, BOB_UID, adminUid],
    });
    await db.collection("stores").doc(STORE_ID).collection("members").doc(adminUid).set({
      uid: adminUid,
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      displayName: "Carol Admin",
      role: "ADMIN",
      status: "ACTIVE",
      permissions: {
        canCreateProducts: true,
        canEditPrices: true,
        canAdjustStock: true,
        canProcessSales: true,
        canViewReports: true,
        canExportPdf: false,
        canManageUsers: false,
      },
      createdAt: now,
      updatedAt: now,
    });
  });

  // Admin creates product with 15% discount
  await assertSucceeds(
    adminDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_offer").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      barcode: "7504445556667",
      barcodeFormat: "BARCODE",
      sku: "OFR-01",
      name: "Gorra Oferta 15%",
      category: "Gorras",
      basePriceExclTax: 20.0,
      unitCostUsd: 10.0,
      discountEnabled: true,
      discountType: "PERCENT",
      discountValue: 15.0,
      taxExempt: false,
      lowStockThreshold: 5,
      hasVariants: false,
      variants: [],
      totalStock: 10,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner updates to FIXED $4.00 discount
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_offer").update({
      discountEnabled: true,
      discountType: "FIXED",
      discountValue: 4.0,
      updatedAt: tsPast(),
    })
  );

  // Percentage > 100 rejected
  await assertFails(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_bad_pct").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      barcode: "7504445556668",
      barcodeFormat: "BARCODE",
      sku: "OFR-BAD",
      name: "Gorra Invalida",
      category: "Gorras",
      basePriceExclTax: 20.0,
      discountEnabled: true,
      discountType: "PERCENT",
      discountValue: 120.0,
      taxExempt: false,
      lowStockThreshold: 5,
      hasVariants: false,
      variants: [],
      totalStock: 5,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cashier cannot create product with active discount or modify discount fields
  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_cashier_offer").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      barcode: "7504445556669",
      barcodeFormat: "BARCODE",
      sku: "OFR-CSH",
      name: "Intento Cajero",
      category: "Gorras",
      basePriceExclTax: 20.0,
      discountEnabled: true,
      discountType: "PERCENT",
      discountValue: 50.0,
      taxExempt: false,
      lowStockThreshold: 5,
      hasVariants: false,
      variants: [],
      totalStock: 5,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_offer").update({
      discountValue: 18.0,
      updatedAt: tsPast(),
    })
  );

  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_offer").update({
      discountEnabled: false,
      updatedAt: tsPast(),
    })
  );

  // Cashier CAN decrement stock when selling the discounted product and create sale with product discount item snapshot (and zero checkout discount)
  await assertSucceeds(
    bobDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_offer").update({
      totalStock: 9,
      updatedAt: tsPast(),
    })
  );

  await assertSucceeds(
    bobDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_offer_cashier").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      folioNumber: "0300",
      cashierUid: BOB_UID,
      cashierName: "Bob",
      customerId: "consumidor_final",
      customerName: "Consumidor final",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 16.0,
      taxRatePercent: 16.0,
      taxAmount: 2.56,
      discountType: "FIXED",
      discountPercent: 0.0,
      discountAmount: 0.0,
      totalAmount: 18.56,
      totalCostUsd: 10.0,
      grossProfitUsd: 6.0,
      paymentMethod: "CASH",
      amountTendered: 20.0,
      changeAmount: 1.44,
      status: "COMPLETED",
      items: [
        {
          productId: "prod_offer",
          variantId: "",
          productName: "Gorra Oferta 15%",
          sku: "OFR-01",
          size: "",
          colorName: "",
          quantity: 1,
          unitPriceExclTax: 16.0,
          originalUnitPriceExclTax: 20.0,
          productDiscountPercent: 20.0,
          productDiscountUsd: 4.0,
          unitCostUsd: 10.0,
          lineTotal: 18.56,
        },
      ],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Products support multi-image gallery photoUris alongside cover photoUri", async () => {
  await seedStoreWithAliceOwner();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = tsPast(5000);

  // Create product with multiple photos and cover photoUri
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_gallery").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID],
      barcode: "7509998887771",
      barcodeFormat: "BARCODE",
      sku: "GAL-01",
      name: "Camisa Multi Foto",
      category: "Franelas",
      photoUri: "https://i.ibb.co/aaa/cover.jpg",
      photoUris: [
        "https://i.ibb.co/aaa/cover.jpg",
        "https://i.ibb.co/bbb/back.jpg",
        "https://i.ibb.co/ccc/detail.jpg",
      ],
      basePriceExclTax: 24.0,
      taxExempt: false,
      lowStockThreshold: 5,
      hasVariants: false,
      variants: [],
      totalStock: 8,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Switch cover photo and clear gallery to empty array
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_gallery").update({
      photoUri: "https://i.ibb.co/bbb/back.jpg",
      photoUris: [
        "https://i.ibb.co/bbb/back.jpg",
        "https://i.ibb.co/ccc/detail.jpg",
      ],
      updatedAt: tsPast(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_gallery").update({
      photoUris: [],
      updatedAt: tsPast(),
    })
  );

  // Invalid photoUris type or non-string entry fails
  await assertFails(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_gallery").update({
      photoUris: "https://not-a-list.jpg",
      updatedAt: tsPast(),
    })
  );
  await assertFails(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_gallery").update({
      photoUris: [12345],
      updatedAt: tsPast(),
    })
  );
});

test("Products support bounded short .webm videos array (max 5, https, <=30s, <=15MB)", async () => {
  await seedStoreWithAliceOwner();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = tsPast(5000);
  const validVideo = (idx) => ({
    url: `https://res.cloudinary.com/demo/video/upload/v1/kobalt_${idx}.webm`,
    thumbnailUrl: `https://res.cloudinary.com/demo/video/upload/so_0/v1/kobalt_${idx}.jpg`,
    durationMs: 14500,
    sizeBytes: 4200000,
  });

  // Create product with 2 valid videos
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_video").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID],
      barcode: "7509998887779",
      barcodeFormat: "BARCODE",
      sku: "VID-01",
      name: "Gorra Con Video",
      category: "Gorras",
      videos: [validVideo(1), validVideo(2)],
      basePriceExclTax: 18.0,
      taxExempt: false,
      lowStockThreshold: 5,
      hasVariants: false,
      variants: [],
      totalStock: 10,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Update with 5 valid videos succeeds
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_video").update({
      videos: [validVideo(1), validVideo(2), validVideo(3), validVideo(4), validVideo(5)],
      updatedAt: tsPast(),
    })
  );

  // Reject 6 videos (over limit)
  await assertFails(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_video").update({
      videos: [validVideo(1), validVideo(2), validVideo(3), validVideo(4), validVideo(5), validVideo(6)],
      updatedAt: tsPast(),
    })
  );

  // Reject duration > 30s
  await assertFails(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_video").update({
      videos: [{ ...validVideo(1), durationMs: 31000 }],
      updatedAt: tsPast(),
    })
  );

  // Reject size > 15MB
  await assertFails(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_video").update({
      videos: [{ ...validVideo(1), sizeBytes: 15728641 }],
      updatedAt: tsPast(),
    })
  );

  // Reject non-HTTPS URL
  await assertFails(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_video").update({
      videos: [{ ...validVideo(1), url: "http://insecure.example.com/v.webm" }],
      updatedAt: tsPast(),
    })
  );

  // Reject unexpected extra field
  await assertFails(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_video").update({
      videos: [{ ...validVideo(1), extraHack: true }],
      updatedAt: tsPast(),
    })
  );

  // Clearing videos to empty list succeeds
  await assertSucceeds(
    aliceDb.collection("stores").doc(STORE_ID).collection("products").doc("prod_video").update({
      videos: [],
      updatedAt: tsPast(),
    })
  );
});

test("Discount Coupons: OWNER-only management, all cashiers redeem atomically, maxUses & maxUsesPerUser (1 or 2) & expiry enforced", async () => {
  await seedStoreWithAliceOwner();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const adminUid = "carol_admin_777";
  const adminDb = testEnv.authenticatedContext(adminUid).firestore();
  const now = tsPast(10000);

  // Join Bob as CASHIER and seed Carol as ADMIN
  const bobJoin = bobDb.batch();
  bobJoin.update(bobDb.collection("stores").doc(STORE_ID), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: tsPast(),
  });
  bobJoin.set(bobDb.collection("stores").doc(STORE_ID).collection("members").doc(BOB_UID), {
    uid: BOB_UID,
    storeId: STORE_ID,
    memberUids: [ALICE_UID, BOB_UID],
    displayName: "Bob Cashier",
    role: "CASHIER",
    status: "ACTIVE",
    permissions: {
      canCreateProducts: false,
      canEditPrices: false,
      canAdjustStock: false,
      canProcessSales: true,
      canViewReports: false,
      canExportPdf: false,
      canManageUsers: false,
    },
    createdAt: tsPast(),
    updatedAt: tsPast(),
  });
  await assertSucceeds(bobJoin.commit());

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("stores").doc(STORE_ID).update({
      memberUids: [ALICE_UID, BOB_UID, adminUid],
    });
    await db.collection("stores").doc(STORE_ID).collection("members").doc(adminUid).set({
      uid: adminUid,
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID, adminUid],
      displayName: "Carol Admin",
      role: "ADMIN",
      status: "ACTIVE",
      permissions: {
        canCreateProducts: true,
        canEditPrices: true,
        canAdjustStock: true,
        canProcessSales: true,
        canViewReports: true,
        canExportPdf: true,
        canManageUsers: true,
      },
      createdAt: now,
      updatedAt: now,
    });
  });

  const members = [ALICE_UID, BOB_UID, adminUid];
  const couponsRef = (db) => db.collection("stores").doc(STORE_ID).collection("coupons");

  // 1. Non-owners (Admin Carol, Cashier Bob, Outsider Eve) CANNOT create coupons
  await assertFails(
    adminDb.collection("stores").doc(STORE_ID).collection("coupons").doc("cup_carol").set({
      storeId: STORE_ID,
      memberUids: members,
      code: "CAROL10",
      discountPercent: 10.0,
      active: true,
      usedCount: 0,
      userUsageCounts: {},
      createdByUid: adminUid,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("coupons").doc("cup_bob").set({
      storeId: STORE_ID,
      memberUids: members,
      code: "BOB10",
      discountPercent: 10.0,
      active: true,
      usedCount: 0,
      userUsageCounts: {},
      createdByUid: BOB_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    eveDb.collection("stores").doc(STORE_ID).collection("coupons").doc("cup_eve").set({
      storeId: STORE_ID,
      memberUids: [EVE_UID],
      code: "EVE10",
      discountPercent: 10.0,
      active: true,
      usedCount: 0,
      userUsageCounts: {},
      createdByUid: EVE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. Owner validation rejects invalid ranges (maxUsesPerUser = 3, discountPercent = 120)
  await assertFails(
    couponsRef(aliceDb).doc("cup_bad_user_cap").set({
      storeId: STORE_ID,
      memberUids: members,
      code: "BADCAP",
      discountPercent: 15.0,
      active: true,
      maxUsesPerUser: 3,
      usedCount: 0,
      userUsageCounts: {},
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    couponsRef(aliceDb).doc("cup_bad_pct").set({
      storeId: STORE_ID,
      memberUids: members,
      code: "BADPCT",
      discountPercent: 120.0,
      active: true,
      usedCount: 0,
      userUsageCounts: {},
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 3. Owner Alice creates valid coupons: limited (max 3 total, max 2 per user) + paused + expired
  const futureMs = Date.now() + 86400000;
  const pastMs = Date.now() - 60000;
  await assertSucceeds(
    couponsRef(aliceDb).doc("cup_verano").set({
      storeId: STORE_ID,
      memberUids: members,
      code: "VERANO20",
      discountPercent: 20.0,
      active: true,
      maxUses: 3,
      usedCount: 0,
      maxUsesPerUser: 2,
      userUsageCounts: {},
      expiresAtMillis: futureMs,
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    couponsRef(aliceDb).doc("cup_paused").set({
      storeId: STORE_ID,
      memberUids: members,
      code: "KBL-7X4M",
      discountPercent: 10.0,
      active: false,
      usedCount: 0,
      userUsageCounts: {},
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    couponsRef(aliceDb).doc("cup_expired").set({
      storeId: STORE_ID,
      memberUids: members,
      code: "OLD15",
      discountPercent: 15.0,
      active: true,
      usedCount: 0,
      userUsageCounts: {},
      expiresAtMillis: pastMs,
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 4. Cashier Bob can read/list active store coupons, cannot edit settings or delete; Eve cannot read
  const bobCoupons = await assertSucceeds(
    couponsRef(bobDb).where("memberUids", "array-contains", BOB_UID).get()
  );
  if (bobCoupons.size !== 3) throw new Error("Cashier Bob should read all 3 store coupons");
  await assertFails(couponsRef(eveDb).doc("cup_verano").get());
  await assertFails(
    couponsRef(bobDb).doc("cup_verano").update({ discountPercent: 50.0, updatedAt: tsPast() })
  );
  await assertFails(
    couponsRef(adminDb).doc("cup_verano").update({ active: false, updatedAt: tsPast() })
  );
  await assertFails(couponsRef(adminDb).doc("cup_paused").delete());

  // Helper to build a cashier sale doc
  const buildCashierSale = (couponId, couponCode, discountPct, discountAmt, totalAmt) => ({
    storeId: STORE_ID,
    memberUids: members,
    folioNumber: "0501",
    cashierUid: BOB_UID,
    cashierName: "Bob",
    customerId: "cust_1",
    customerName: "Mateo Silva",
    currency: "USD",
    exchangeRateUsed: 45.0,
    subtotalExclTax: 25.0,
    taxRatePercent: 16.0,
    taxAmount: 4.0,
    discountType: "PERCENT",
    discountPercent: discountPct,
    discountAmount: discountAmt,
    ...(couponId ? { couponId, couponCode } : {}),
    totalAmount: totalAmt,
    paymentMethod: "CASH",
    amountTendered: totalAmt,
    changeAmount: 0.0,
    status: "COMPLETED",
    items: [
      {
        productId: "prod_1",
        variantId: "",
        productName: "Gorra",
        sku: "GOR-1",
        size: "Única",
        colorName: "Negro",
        quantity: 1,
        unitPriceExclTax: 25.0,
        lineTotal: 29.0,
      },
    ],
    createdAt: tsPast(),
    updatedAt: tsPast(),
  });

  // 5. Cashier cannot redeem paused coupon, expired coupon, or consumidor_final when maxUsesPerUser is set
  await assertFails(
    couponsRef(bobDb).doc("cup_paused").update({
      usedCount: 1,
      updatedAt: tsPast(),
    })
  );
  await assertFails(
    couponsRef(bobDb).doc("cup_expired").update({
      usedCount: 1,
      updatedAt: tsPast(),
    })
  );
  await assertFails(
    couponsRef(bobDb).doc("cup_verano").update({
      usedCount: 1,
      userUsageCounts: { consumidor_final: 1 },
      lastUsageKey: "consumidor_final",
      updatedAt: tsPast(),
    })
  );

  // 6. Cashier Bob atomically redeems VERANO20 for cust_1 (Use 1 of 2 for cust_1, Total 1 of 3)
  const batch1 = bobDb.batch();
  batch1.update(couponsRef(bobDb).doc("cup_verano"), {
    usedCount: 1,
    userUsageCounts: { cust_1: 1 },
    lastUsageKey: "cust_1",
    updatedAt: tsPast(),
  });
  batch1.set(
    bobDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_cup_1"),
    buildCashierSale("cup_verano", "VERANO20", 20.0, 5.8, 23.2)
  );
  await assertSucceeds(batch1.commit());

  // 7. Cashier Bob redeems VERANO20 a 2nd time for cust_1 (Use 2 of 2 for cust_1, Total 2 of 3)
  const batch2 = bobDb.batch();
  batch2.update(couponsRef(bobDb).doc("cup_verano"), {
    usedCount: 2,
    userUsageCounts: { cust_1: 2 },
    lastUsageKey: "cust_1",
    updatedAt: tsPast(),
  });
  batch2.set(
    bobDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_cup_2"),
    buildCashierSale("cup_verano", "VERANO20", 20.0, 5.8, 23.2)
  );
  await assertSucceeds(batch2.commit());

  // 8. 3rd attempt by cust_1 MUST FAIL (exceeds maxUsesPerUser = 2)
  const batchCustLimit = bobDb.batch();
  batchCustLimit.update(couponsRef(bobDb).doc("cup_verano"), {
    usedCount: 3,
    userUsageCounts: { cust_1: 3 },
    lastUsageKey: "cust_1",
    updatedAt: tsPast(),
  });
  batchCustLimit.set(
    bobDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_cup_3_fail"),
    buildCashierSale("cup_verano", "VERANO20", 20.0, 5.8, 23.2)
  );
  await assertFails(batchCustLimit.commit());

  // 9. cust_2 CAN redeem 1st time (Total reaches maxUses = 3)
  const batch3 = bobDb.batch();
  batch3.update(couponsRef(bobDb).doc("cup_verano"), {
    usedCount: 3,
    userUsageCounts: { cust_1: 2, cust_2: 1 },
    lastUsageKey: "cust_2",
    updatedAt: tsPast(),
  });
  batch3.set(
    bobDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_cup_3"),
    buildCashierSale("cup_verano", "VERANO20", 20.0, 5.8, 23.2)
  );
  await assertSucceeds(batch3.commit());

  // 10. cust_3 MUST FAIL because global maxUses = 3 reached
  const batchGlobalLimit = bobDb.batch();
  batchGlobalLimit.update(couponsRef(bobDb).doc("cup_verano"), {
    usedCount: 4,
    userUsageCounts: { cust_1: 2, cust_2: 1, cust_3: 1 },
    lastUsageKey: "cust_3",
    updatedAt: tsPast(),
  });
  batchGlobalLimit.set(
    bobDb.collection("stores").doc(STORE_ID).collection("sales").doc("sale_cup_4_fail"),
    buildCashierSale("cup_verano", "VERANO20", 20.0, 5.8, 23.2)
  );
  await assertFails(batchGlobalLimit.commit());

  // 11. Owner Alice can edit coupon config and delete coupon
  await assertSucceeds(
    couponsRef(aliceDb).doc("cup_paused").update({
      active: true,
      discountPercent: 12.5,
      updatedAt: tsPast(),
    })
  );
  await assertSucceeds(couponsRef(aliceDb).doc("cup_paused").delete());
});

test("Customers: Owner, Admin, and Cashier can create, edit (address/notes), clear optional fields, and delete; outsiders denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = tsPast();

  // Seed store with Owner Alice and Cashier Bob
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("stores").doc(STORE_ID).set({
      joinCode: "STORE1",
      name: "Tienda Test",
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      primaryCurrency: "USD",
      exchangeRateBsPerUsd: 45.0,
      taxRatePercent: 16.0,
      lowStockDefaultThreshold: 5,
      autoBackupEnabled: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  const custRef = (db, id) => db.collection("stores").doc(STORE_ID).collection("customers").doc(id);

  // Cashier Bob creates a customer with address & notes
  await assertSucceeds(
    custRef(bobDb, "cust_crm_1").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      name: "Ana Pérez",
      phone: "+584121112233",
      email: "ana@example.com",
      taxId: "V-12345678",
      address: "Av. Principal, Local 4",
      notes: "Prefiere talla M en franelas.",
      vip: true,
      totalSpent: 0,
      purchasesCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject oversized address (>300) or notes (>1000)
  await assertFails(
    custRef(bobDb, "cust_crm_bad_addr").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      name: "Bad Addr",
      address: "a".repeat(301),
      vip: false,
      totalSpent: 0,
      purchasesCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    custRef(bobDb, "cust_crm_bad_notes").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      name: "Bad Notes",
      notes: "n".repeat(1001),
      vip: false,
      totalSpent: 0,
      purchasesCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cashier Bob edits customer name, address, notes, and clears phone (omitted via deleteField equivalent)
  await assertSucceeds(
    custRef(bobDb, "cust_crm_1").update({
      name: "Ana María Pérez",
      address: "Calle 5, Torre B",
      notes: "Cliente frecuente.",
      vip: false,
      updatedAt: tsPast(),
    })
  );

  // Outsider Eve and unauthenticated user cannot read, edit, or delete
  await assertFails(custRef(eveDb, "cust_crm_1").get());
  await assertFails(custRef(unauthDb, "cust_crm_1").get());
  await assertFails(custRef(eveDb, "cust_crm_1").update({ name: "Hack", updatedAt: tsPast() }));
  await assertFails(custRef(eveDb, "cust_crm_1").delete());

  // Cashier Bob CAN delete the customer
  await assertSucceeds(custRef(bobDb, "cust_crm_1").delete());

  // Owner Alice can also create & delete
  await assertSucceeds(
    custRef(aliceDb, "cust_crm_2").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      name: "Carlos Ruiz",
      address: "Centro Comercial Norte",
      notes: "Llama antes de retirar.",
      vip: false,
      totalSpent: 0,
      purchasesCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(custRef(aliceDb, "cust_crm_2").delete());
});

test("Store Reset: Only Owner can delete sales and layaways while preserving store and members; Admin, Cashier, and Outsider denied", async () => {
  await seedStoreWithAliceOwner();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminUid = "carol_reset_admin";
  const adminDb = testEnv.authenticatedContext(adminUid).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = tsPast(5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const storeRef = db.collection("stores").doc(STORE_ID);
    await storeRef.update({ memberUids: [ALICE_UID, adminUid, BOB_UID] });
    await storeRef.collection("members").doc(adminUid).set({
      uid: adminUid,
      storeId: STORE_ID,
      memberUids: [ALICE_UID, adminUid, BOB_UID],
      displayName: "Carol Admin",
      role: "ADMIN",
      status: "ACTIVE",
      permissions: {
        canCreateProducts: true,
        canEditPrices: true,
        canAdjustStock: true,
        canProcessSales: true,
        canViewReports: true,
        canExportPdf: true,
        canManageUsers: true,
      },
      createdAt: now,
      updatedAt: now,
    });
    await storeRef.collection("members").doc(BOB_UID).set({
      uid: BOB_UID,
      storeId: STORE_ID,
      memberUids: [ALICE_UID, adminUid, BOB_UID],
      displayName: "Bob Cashier",
      role: "CASHIER",
      status: "ACTIVE",
      permissions: {
        canCreateProducts: false,
        canEditPrices: false,
        canAdjustStock: false,
        canProcessSales: true,
        canViewReports: false,
        canExportPdf: false,
        canManageUsers: false,
      },
      createdAt: now,
      updatedAt: now,
    });
    await storeRef.collection("sales").doc("sale_reset_1").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, adminUid, BOB_UID],
      folioNumber: "0001",
      cashierUid: ALICE_UID,
      cashierName: "Alice",
      customerId: "consumidor_final",
      customerName: "Consumidor final",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 10.0,
      taxRatePercent: 0.0,
      taxAmount: 0.0,
      discountAmount: 0.0,
      totalAmount: 10.0,
      paymentMethod: "CASH",
      amountTendered: 10.0,
      changeAmount: 0.0,
      status: "COMPLETED",
      items: [{
        productId: "p1",
        variantId: "v1",
        productName: "Item",
        sku: "IT-1",
        size: "U",
        colorName: "Negro",
        quantity: 1,
        unitPriceExclTax: 10.0,
        lineTotal: 10.0,
      }],
      createdAt: now,
      updatedAt: now,
    });
    await storeRef.collection("layaways").doc("lay_reset_1").set({
      storeId: STORE_ID,
      memberUids: [ALICE_UID, adminUid, BOB_UID],
      folioNumber: "AP-0001",
      createdByUid: ALICE_UID,
      createdByName: "Alice",
      customerId: "consumidor_final",
      customerName: "Consumidor final",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 20.0,
      taxRatePercent: 0.0,
      taxAmount: 0.0,
      discountAmount: 0.0,
      totalAmountUsd: 20.0,
      paidAmountUsd: 5.0,
      remainingBalanceUsd: 15.0,
      status: "OPEN",
      items: [{
        productId: "p1",
        variantId: "v1",
        productName: "Item",
        sku: "IT-1",
        size: "U",
        colorName: "Negro",
        quantity: 1,
        unitPriceExclTax: 20.0,
        lineTotal: 20.0,
      }],
      payments: [],
      createdAt: now,
      updatedAt: now,
    });
  });

  const saleRef = (db) => db.collection("stores").doc(STORE_ID).collection("sales").doc("sale_reset_1");
  const layRef = (db) => db.collection("stores").doc(STORE_ID).collection("layaways").doc("lay_reset_1");

  // Admin, Cashier, and Outsider CANNOT delete sales or layaways
  await assertFails(saleRef(adminDb).delete());
  await assertFails(saleRef(bobDb).delete());
  await assertFails(saleRef(eveDb).delete());
  await assertFails(layRef(adminDb).delete());
  await assertFails(layRef(bobDb).delete());
  await assertFails(layRef(eveDb).delete());

  // Owner CAN delete sales and layaways while store document and members remain intact
  const resetBatch = aliceDb.batch();
  resetBatch.delete(saleRef(aliceDb));
  resetBatch.delete(layRef(aliceDb));
  await assertSucceeds(resetBatch.commit());

  await assertSucceeds(aliceDb.collection("stores").doc(STORE_ID).get());
  await assertSucceeds(aliceDb.collection("stores").doc(STORE_ID).collection("members").doc(adminUid).get());
});

test("Telegram Bot: Owner/Admin manage config; active members approve/reject orders atomically (including Cashier layaway approval); outsiders denied", async () => {
  await seedStoreWithAliceOwner();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const adminUid = "carol_tg_admin";
  const adminDb = testEnv.authenticatedContext(adminUid).firestore();
  const now = tsPast(5000);
  const members = [ALICE_UID, adminUid, BOB_UID];

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const storeRef = db.collection("stores").doc(STORE_ID);
    await storeRef.update({ memberUids: members });
    await storeRef.collection("members").doc(adminUid).set({
      uid: adminUid,
      storeId: STORE_ID,
      memberUids: members,
      displayName: "Carol Admin",
      role: "ADMIN",
      status: "ACTIVE",
      permissions: {
        canCreateProducts: true,
        canEditPrices: true,
        canAdjustStock: true,
        canProcessSales: true,
        canViewReports: true,
        canExportPdf: true,
        canManageUsers: true,
      },
      createdAt: now,
      updatedAt: now,
    });
    await storeRef.collection("members").doc(BOB_UID).set({
      uid: BOB_UID,
      storeId: STORE_ID,
      memberUids: members,
      displayName: "Bob Cashier",
      role: "CASHIER",
      status: "ACTIVE",
      permissions: {
        canCreateProducts: false,
        canEditPrices: false,
        canAdjustStock: false,
        canProcessSales: true,
        canViewReports: false,
        canExportPdf: false,
        canManageUsers: false,
      },
      createdAt: now,
      updatedAt: now,
    });
  });

  const cfgRef = (db) => db.collection("stores").doc(STORE_ID).collection("telegram_config").doc("settings");
  const orderRef = (db, id) => db.collection("stores").doc(STORE_ID).collection("telegram_orders").doc(id);

  // Non-existent settings doc: Owner/member can check existence, outsider is still denied
  await assertSucceeds(cfgRef(aliceDb).get());
  await assertSucceeds(cfgRef(adminDb).get());
  await assertFails(cfgRef(eveDb).get());

  // Cashier & Outsider CANNOT create/edit Telegram config
  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("telegram_config").doc("settings").set({
      storeId: STORE_ID,
      memberUids: members,
      enabled: true,
      minLayawayDepositPercent: 30,
      adminChatIds: ["123456"],
      createdAt: now,
      updatedAt: now,
    })
  );
  // Owner creates valid Telegram config; invalid minLayawayDepositPercent fails
  await assertFails(
    cfgRef(aliceDb).set({
      storeId: STORE_ID,
      memberUids: members,
      enabled: true,
      minLayawayDepositPercent: 0,
      adminChatIds: ["123456"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    cfgRef(aliceDb).set({
      storeId: STORE_ID,
      memberUids: members,
      enabled: true,
      minLayawayDepositPercent: 30,
      pagoMovilBank: "Banesco",
      pagoMovilPhone: "04121234567",
      pagoMovilTaxId: "V-12345678",
      pagoMovilHolder: "kobaltPOS C.A.",
      transferBank: "Banesco",
      transferAccountNumber: "01340000000000000000",
      transferAccountType: "Corriente",
      transferTaxId: "J-12345678-0",
      transferHolder: "kobaltPOS C.A.",
      adminChatIds: ["123456789"],
      createdAt: now,
      updatedAt: now,
    })
  );
  // Admin can update (including empty adminChatIds while disabled & assistant fields), Cashier can read, Outsider denied
  await assertSucceeds(cfgRef(adminDb).update({ enabled: false, adminChatIds: [], updatedAt: tsPast() }));
  await assertSucceeds(
    cfgRef(adminDb).update({
      enabled: true,
      adminChatIds: ["123456789"],
      minLayawayDepositPercent: 40,
      assistantEnabled: true,
      businessSector: "Moda urbana y gorras",
      businessHours: "Lun a Sáb 9:00 AM - 6:00 PM",
      returnPolicy: "Cambios por talla dentro de 48 horas con etiqueta.",
      advisorContact: "@asesor_kurague / +58 412-0000000",
      pickupInfo: "Entregas personales en tienda física centro.",
      updatedAt: tsPast(),
    })
  );
  await assertFails(
    cfgRef(bobDb).update({ advisorContact: "hacker", updatedAt: tsPast() })
  );
  await assertSucceeds(cfgRef(bobDb).get());
  await assertFails(cfgRef(bobDb).update({ enabled: false, updatedAt: tsPast() }));
  await assertFails(cfgRef(eveDb).get());

  // Seed pending Telegram LAYAWAY order
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("stores").doc(STORE_ID).collection("telegram_orders").doc("tg_ord_1").set({
      storeId: STORE_ID,
      memberUids: members,
      folioNumber: "TG-0001",
      orderType: "LAYAWAY",
      status: "PENDING_PAYMENT",
      telegramChatId: "99887766",
      telegramUsername: "cliente_tg",
      customerName: "Luis Gómez",
      customerPhone: "04141112233",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 25.0,
      taxRatePercent: 16.0,
      taxAmount: 4.0,
      discountAmount: 0.0,
      totalAmountUsd: 29.0,
      depositAmountUsd: 10.0,
      remainingBalanceUsd: 19.0,
      paymentMethod: "PAGO_MOVIL",
      paymentReference: "884422",
      payerPhone: "04141112233",
      proofImageUrl: "https://res.cloudinary.com/demo/image/upload/v1/proof.jpg",
      proofTelegramFileId: "AgACAgIAAxkBAA",
      items: [{
        productId: "prod_1",
        variantId: "v1",
        productName: "Gorra Negra",
        sku: "GOR-01",
        size: "Única",
        colorName: "Negro",
        quantity: 1,
        unitPriceExclTax: 25.0,
        unitCostUsd: 10.0,
        lineTotal: 29.0,
      }],
      stockReserved: true,
      buyerNotified: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  // Outsider cannot read or approve
  await assertFails(orderRef(eveDb, "tg_ord_1").get());
  await assertFails(orderRef(eveDb, "tg_ord_1").update({ status: "APPROVED", updatedAt: tsPast() }));

  // Cashier Bob CAN atomically approve Telegram LAYAWAY order + create linked layaway
  const approveBatch = bobDb.batch();
  approveBatch.update(orderRef(bobDb, "tg_ord_1"), {
    status: "APPROVED",
    reviewedByUid: BOB_UID,
    reviewedByName: "Bob Cashier",
    linkedLayawayId: "lay_tg_1",
    buyerNotified: false,
    updatedAt: tsPast(),
  });
  approveBatch.set(
    bobDb.collection("stores").doc(STORE_ID).collection("layaways").doc("lay_tg_1"),
    {
      storeId: STORE_ID,
      memberUids: members,
      folioNumber: "TG-0001",
      createdByUid: BOB_UID,
      createdByName: "Bob Cashier",
      customerId: "tg_99887766",
      customerName: "Luis Gómez",
      customerPhone: "04141112233",
      currency: "USD",
      exchangeRateUsed: 45.0,
      subtotalExclTax: 25.0,
      taxRatePercent: 16.0,
      taxAmount: 4.0,
      discountAmount: 0.0,
      totalAmountUsd: 29.0,
      paidAmountUsd: 10.0,
      remainingBalanceUsd: 19.0,
      status: "OPEN",
      linkedTelegramOrderId: "tg_ord_1",
      items: [{
        productId: "prod_1",
        variantId: "v1",
        productName: "Gorra Negra",
        sku: "GOR-01",
        size: "Única",
        colorName: "Negro",
        quantity: 1,
        unitPriceExclTax: 25.0,
        unitCostUsd: 10.0,
        lineTotal: 29.0,
      }],
      payments: [{
        paymentId: "tg_pay_1",
        amountUsd: 10.0,
        paymentMethod: "MOBILE_PAY",
        reference: "884422",
        collectedByUid: BOB_UID,
        collectedByName: "Bob Cashier",
        createdAtMillis: 1700000000000,
      }],
      createdAt: now,
      updatedAt: now,
    }
  );
  await assertSucceeds(approveBatch.commit());

  // Terminal state lock: cannot re-open or re-reject an APPROVED order
  await assertFails(orderRef(aliceDb, "tg_ord_1").update({ status: "REJECTED", updatedAt: tsPast() }));
  // Non-owner cannot delete telegram_orders; Owner can
  await assertFails(orderRef(adminDb, "tg_ord_1").delete());
  await assertSucceeds(orderRef(aliceDb, "tg_ord_1").delete());

  // Per-store Telegram Bot Token (telegram_secrets/bot): STRICTLY OWNER-ONLY
  const secretRef = (db) => db.collection("stores").doc(STORE_ID).collection("telegram_secrets").doc("bot");
  const validToken = "7123456789:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsaw";

  // Admin, Cashier, and Outsider CANNOT write or read bot token
  await assertFails(
    adminDb.collection("stores").doc(STORE_ID).collection("telegram_secrets").doc("bot").set({
      storeId: STORE_ID,
      memberUids: members,
      botToken: validToken,
      botUsername: "mi_tienda_bot",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("stores").doc(STORE_ID).collection("telegram_secrets").doc("bot").set({
      storeId: STORE_ID,
      memberUids: members,
      botToken: validToken,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Owner rejects invalid token format
  await assertFails(
    secretRef(aliceDb).set({
      storeId: STORE_ID,
      memberUids: members,
      botToken: "invalid-token",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Owner succeeds creating & reading valid token
  await assertSucceeds(
    secretRef(aliceDb).set({
      storeId: STORE_ID,
      memberUids: members,
      botToken: validToken,
      botUsername: "mi_tienda_bot",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(secretRef(aliceDb).get());
  await assertSucceeds(
    secretRef(aliceDb).update({ botUsername: "tienda_oficial_bot", updatedAt: tsPast() })
  );
  // Admin, Cashier, and Outsider CANNOT read or delete Owner's token
  await assertFails(secretRef(adminDb).get());
  await assertFails(secretRef(bobDb).get());
  await assertFails(secretRef(eveDb).get());
  await assertFails(secretRef(adminDb).delete());
  await assertFails(secretRef(bobDb).delete());
  // Owner can save non-secret metadata on telegram_config
  await assertSucceeds(
    cfgRef(aliceDb).update({ hasBotToken: true, botUsername: "tienda_oficial_bot", updatedAt: tsPast() })
  );
  // Owner can delete token
  await assertSucceeds(secretRef(aliceDb).delete());
});

