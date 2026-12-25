import fs from "node:fs";
import admin from "firebase-admin";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { round2 } from "./logic.js";

export function initFirebaseAdmin() {
  if (!admin.apps.length) {
    const rawJson = process.env.FIREBASE_SERVICE_ACCOUNT_JSON?.trim();
    const credPath = process.env.GOOGLE_APPLICATION_CREDENTIALS?.trim();

    if (rawJson) {
      const parsed = JSON.parse(rawJson);
      admin.initializeApp({ credential: admin.credential.cert(parsed) });
    } else if (credPath && fs.existsSync(credPath)) {
      const parsed = JSON.parse(fs.readFileSync(credPath, "utf8"));
      admin.initializeApp({ credential: admin.credential.cert(parsed) });
    } else {
      throw new Error(
        "Faltan credenciales de Firebase Admin. Configura FIREBASE_SERVICE_ACCOUNT_JSON o GOOGLE_APPLICATION_CREDENTIALS en .env"
      );
    }
  }

  const databaseId =
    process.env.FIRESTORE_DATABASE_ID?.trim() ||
    "ai-studio-android-kobaltpo-ae84d013-e939-4c12-9ce6-feab76260da6";
  return getFirestore(admin.app(), databaseId);
}

export function initFirebase() {
  const db = initFirebaseAdmin();
  const storeId = process.env.STORE_ID?.trim();
  if (!storeId) {
    throw new Error("Falta STORE_ID en .env para modo mono-tienda.");
  }
  return { db, storeId, storeRef: db.collection("stores").document(storeId) };
}

/**
 * Watches all per-store Owner-configured bot tokens (`/stores/{storeId}/telegram_secrets/bot`)
 * in real time so a single Node.js server serves every store automatically.
 */
export function watchAllStoreBotSecrets(db, onChange) {
  return db.collectionGroup("telegram_secrets").onSnapshot(
    (snapshot) => {
      const secretsByStore = new Map();
      for (const doc of snapshot.docs) {
        if (doc.id !== "bot") continue;
        const data = doc.data() || {};
        const storeId = data.storeId || doc.ref.parent.parent?.id;
        const botToken = String(data.botToken || "").trim();
        if (storeId && botToken) {
          secretsByStore.set(storeId, {
            storeId,
            botToken,
            botUsername: String(data.botUsername || "").trim(),
          });
        }
      }
      onChange(secretsByStore);
    },
    (err) => console.error("[watchAllStoreBotSecrets] Error:", err.message)
  );
}

export async function getStoreSnapshot(storeRef) {
  const snap = await storeRef.get();
  if (!snap.exists) {
    throw new Error(`No existe la tienda con STORE_ID="${storeRef.id}" en Firestore.`);
  }
  return { id: snap.id, ...snap.data() };
}

export async function getTelegramConfig(storeRef) {
  const snap = await storeRef.collection("telegram_config").document("settings").get();
  if (!snap.exists) return null;
  return snap.data();
}

export async function getProducts(storeRef) {
  const snap = await storeRef.collection("products").get();
  return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
}

export async function getOrdersByChatId(storeRef, chatId, limit = 10) {
  const snap = await storeRef
    .collection("telegram_orders")
    .where("telegramChatId", "==", String(chatId))
    .get();
  return snap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => {
      const ta = a.createdAt?.toMillis?.() || 0;
      const tb = b.createdAt?.toMillis?.() || 0;
      return tb - ta;
    })
    .slice(0, limit);
}

/**
 * Atomically checks stock, reserves/decrements inventory, creates PENDING_PAYMENT order,
 * and inserts a store notification for the Android app.
 */
export async function createOrderAndReserveStock(storeRef, orderInput) {
  return storeRef.firestore.runTransaction(async (tx) => {
    const storeSnap = await tx.get(storeRef);
    if (!storeSnap.exists) throw new Error("Tienda no encontrada.");
    const store = storeSnap.data();
    const memberUids = Array.isArray(store.memberUids) ? store.memberUids.slice(0, 25) : [];

    // Group items by productId so each product doc is read & updated once
    const byProduct = new Map();
    for (const item of orderInput.items) {
      if (!byProduct.has(item.productId)) byProduct.set(item.productId, []);
      byProduct.get(item.productId).push(item);
    }

    const updates = [];
    for (const [productId, prodItems] of byProduct.entries()) {
      const prodRef = storeRef.collection("products").document(productId);
      const prodSnap = await tx.get(prodRef);
      if (!prodSnap.exists) {
        throw new Error(`Uno de los productos ya no está disponible.`);
      }
      const prod = prodSnap.data();
      if (prod.hasVariants && Array.isArray(prod.variants) && prod.variants.length > 0) {
        const updatedVariants = prod.variants.map((variant) => {
          const reqQty = prodItems
            .filter((i) => i.variantId === variant.variantId)
            .reduce((sum, i) => sum + i.quantity, 0);
          if (reqQty <= 0) return variant;
          const avail = Math.max(0, Number(variant.stock) || 0);
          if (avail < reqQty) {
            throw new Error(
              `Stock insuficiente para ${prod.name} (${variant.size} ${variant.colorName}). Disponible: ${avail}`
            );
          }
          return { ...variant, stock: avail - reqQty };
        });
        const newTotal = updatedVariants.reduce((sum, v) => sum + Math.max(0, Number(v.stock) || 0), 0);
        updates.push({
          ref: prodRef,
          data: {
            variants: updatedVariants,
            totalStock: newTotal,
            updatedAt: FieldValue.serverTimestamp(),
          },
        });
      } else {
        const reqQty = prodItems.reduce((sum, i) => sum + i.quantity, 0);
        const avail = Math.max(0, Number(prod.totalStock) || 0);
        if (avail < reqQty) {
          throw new Error(`Stock insuficiente para ${prod.name}. Disponible: ${avail}`);
        }
        updates.push({
          ref: prodRef,
          data: {
            totalStock: avail - reqQty,
            updatedAt: FieldValue.serverTimestamp(),
          },
        });
      }
    }

    const folioSuffix = String(Math.floor(1000 + Math.random() * 9000));
    const folioNumber = `TG-${folioSuffix}`;
    const orderRef = storeRef.collection("telegram_orders").document();

    const orderDoc = {
      storeId: storeRef.id,
      memberUids,
      folioNumber,
      orderType: orderInput.orderType,
      status: "PENDING_PAYMENT",
      telegramChatId: String(orderInput.telegramChatId),
      telegramUserId: String(orderInput.telegramUserId || orderInput.telegramChatId),
      ...(orderInput.telegramUsername ? { telegramUsername: String(orderInput.telegramUsername).slice(0, 80) } : {}),
      customerName: String(orderInput.customerName || "Cliente Telegram").slice(0, 120),
      ...(orderInput.customerPhone ? { customerPhone: String(orderInput.customerPhone).slice(0, 40) } : {}),
      currency: store.primaryCurrency || "USD",
      exchangeRateUsed: Number(store.exchangeRateBsPerUsd) || 45,
      subtotalExclTax: orderInput.subtotalExclTax,
      taxRatePercent: orderInput.taxRatePercent,
      taxAmount: orderInput.taxAmount,
      discountAmount: 0,
      totalAmountUsd: orderInput.totalAmountUsd,
      totalCostUsd: orderInput.totalCostUsd,
      depositAmountUsd: orderInput.depositAmountUsd,
      remainingBalanceUsd: orderInput.remainingBalanceUsd,
      paymentMethod: orderInput.paymentMethod,
      paymentReference: String(orderInput.paymentReference).slice(0, 120),
      payerPhone: String(orderInput.payerPhone).slice(0, 40),
      ...(orderInput.proofImageUrl ? { proofImageUrl: orderInput.proofImageUrl } : {}),
      ...(orderInput.proofTelegramFileId ? { proofTelegramFileId: String(orderInput.proofTelegramFileId).slice(0, 256) } : {}),
      items: orderInput.items,
      stockReserved: true,
      buyerNotified: false,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    };

    for (const u of updates) {
      tx.update(u.ref, u.data);
    }
    tx.set(orderRef, orderDoc);

    const notifRef = storeRef.collection("notifications").document();
    tx.set(notifRef, {
      storeId: storeRef.id,
      memberUids,
      type: "SALE",
      title: orderInput.orderType === "LAYAWAY" ? "Nuevo apartado por Telegram" : "Nuevo pedido por Telegram",
      message: `${folioNumber} • ${orderDoc.customerName} • Ref ${orderDoc.paymentReference} ($${orderDoc.depositAmountUsd.toFixed(2)})`,
      read: false,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    return { id: orderRef.id, ...orderDoc };
  });
}

/**
 * Atomically approves a PENDING_PAYMENT order from Telegram inline buttons.
 * Does NOT double-deduct stock because stock was reserved at creation time.
 */
export async function approveOrderFromTelegram(storeRef, orderId, reviewerName) {
  return storeRef.firestore.runTransaction(async (tx) => {
    const orderRef = storeRef.collection("telegram_orders").document(orderId);
    const snap = await tx.get(orderRef);
    if (!snap.exists) throw new Error("Pedido no encontrado.");
    const live = snap.data();
    if (live.status !== "PENDING_PAYMENT") {
      throw new Error(`Este pedido ya fue procesado (${live.status}).`);
    }

    const storeSnap = await tx.get(storeRef);
    const store = storeSnap.data() || {};
    const ownerUid = store.ownerUid || "telegram_bot";
    const memberUids = Array.isArray(live.memberUids) ? live.memberUids : [];
    const refSummary = `${live.paymentMethod} Ref:${live.paymentReference} Tel:${live.payerPhone}`.slice(0, 120);
    const customerId = `tg_${live.telegramChatId}`;

    if (live.orderType === "LAYAWAY") {
      const layRef = storeRef.collection("layaways").document();
      tx.set(layRef, {
        storeId: storeRef.id,
        memberUids,
        folioNumber: live.folioNumber,
        createdByUid: ownerUid,
        createdByName: String(reviewerName || "Admin Telegram").slice(0, 100),
        customerId,
        customerName: live.customerName,
        customerPhone: live.customerPhone || live.payerPhone,
        currency: live.currency || "USD",
        exchangeRateUsed: live.exchangeRateUsed || 45,
        subtotalExclTax: live.subtotalExclTax,
        taxRatePercent: live.taxRatePercent,
        taxAmount: live.taxAmount,
        discountAmount: 0,
        totalAmountUsd: Math.max(0.01, live.totalAmountUsd),
        paidAmountUsd: live.depositAmountUsd,
        remainingBalanceUsd: Math.max(0, live.remainingBalanceUsd),
        totalCostUsd: live.totalCostUsd || 0,
        status: "OPEN",
        linkedTelegramOrderId: orderId,
        items: live.items,
        payments: [
          {
            paymentId: `tg_${Date.now()}`,
            amountUsd: live.depositAmountUsd,
            paymentMethod: "MOBILE_PAY",
            reference: refSummary,
            collectedByUid: ownerUid,
            collectedByName: String(reviewerName || "Admin Telegram").slice(0, 100),
            createdAtMillis: Date.now(),
          },
        ],
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.update(orderRef, {
        status: "APPROVED",
        reviewedByUid: ownerUid,
        reviewedByName: String(reviewerName || "Admin Telegram").slice(0, 100),
        linkedLayawayId: layRef.id,
        buyerNotified: true,
        updatedAt: FieldValue.serverTimestamp(),
      });
    } else {
      const saleRef = storeRef.collection("sales").document();
      const grossProfit = round2((live.subtotalExclTax || 0) - (live.totalCostUsd || 0));
      tx.set(saleRef, {
        storeId: storeRef.id,
        memberUids,
        folioNumber: live.folioNumber,
        cashierUid: ownerUid,
        cashierName: String(reviewerName || "Admin Telegram").slice(0, 100),
        customerId,
        customerName: live.customerName,
        currency: live.currency || "USD",
        exchangeRateUsed: live.exchangeRateUsed || 45,
        subtotalExclTax: live.subtotalExclTax,
        taxRatePercent: live.taxRatePercent,
        taxAmount: live.taxAmount,
        discountAmount: 0,
        totalAmount: live.totalAmountUsd,
        totalCostUsd: live.totalCostUsd || 0,
        grossProfitUsd: grossProfit,
        paymentMethod: "MOBILE_PAY",
        amountTendered: live.depositAmountUsd,
        changeAmount: 0,
        paymentReference: refSummary,
        status: "COMPLETED",
        items: live.items,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.update(orderRef, {
        status: "APPROVED",
        reviewedByUid: ownerUid,
        reviewedByName: String(reviewerName || "Admin Telegram").slice(0, 100),
        linkedSaleId: saleRef.id,
        buyerNotified: true,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    return { id: orderId, ...live, status: "APPROVED" };
  });
}

/**
 * Atomically rejects a PENDING_PAYMENT order and restores reserved stock.
 */
export async function rejectOrderFromTelegram(storeRef, orderId, reviewerName, reason = "Comprobante rechazado por el administrador.") {
  return storeRef.firestore.runTransaction(async (tx) => {
    const orderRef = storeRef.collection("telegram_orders").document(orderId);
    const snap = await tx.get(orderRef);
    if (!snap.exists) throw new Error("Pedido no encontrado.");
    const live = snap.data();
    if (live.status !== "PENDING_PAYMENT") {
      throw new Error(`Este pedido ya fue procesado (${live.status}).`);
    }

    if (live.stockReserved && Array.isArray(live.items)) {
      const byProduct = new Map();
      for (const item of live.items) {
        if (!item.productId) continue;
        if (!byProduct.has(item.productId)) byProduct.set(item.productId, []);
        byProduct.get(item.productId).push(item);
      }

      for (const [productId, prodItems] of byProduct.entries()) {
        const prodRef = storeRef.collection("products").document(productId);
        const prodSnap = await tx.get(prodRef);
        if (!prodSnap.exists) continue;
        const prod = prodSnap.data();
        if (prod.hasVariants && Array.isArray(prod.variants) && prod.variants.length > 0) {
          const restored = prod.variants.map((v) => {
            const qty = prodItems
              .filter((i) => i.variantId === v.variantId)
              .reduce((sum, i) => sum + (Number(i.quantity) || 0), 0);
            return qty > 0 ? { ...v, stock: (Number(v.stock) || 0) + qty } : v;
          });
          const newTotal = restored.reduce((sum, v) => sum + Math.max(0, Number(v.stock) || 0), 0);
          tx.update(prodRef, {
            variants: restored,
            totalStock: newTotal,
            updatedAt: FieldValue.serverTimestamp(),
          });
        } else {
          const qty = prodItems.reduce((sum, i) => sum + (Number(i.quantity) || 0), 0);
          tx.update(prodRef, {
            totalStock: (Number(prod.totalStock) || 0) + qty,
            updatedAt: FieldValue.serverTimestamp(),
          });
        }
      }
    }

    tx.update(orderRef, {
      status: "REJECTED",
      stockReserved: false,
      reviewedByName: String(reviewerName || "Admin Telegram").slice(0, 100),
      rejectionReason: String(reason).slice(0, 300),
      buyerNotified: true,
      updatedAt: FieldValue.serverTimestamp(),
    });

    return { id: orderId, ...live, status: "REJECTED", rejectionReason: reason };
  });
}

/**
 * Listens for orders that were approved or rejected in the Android app (buyerNotified == false)
 * and dispatches a Telegram message to the buyer, then marks buyerNotified = true.
 */
export function watchOrdersForBuyerNotifications(storeRef, onDecision) {
  return storeRef
    .collection("telegram_orders")
    .where("buyerNotified", "==", false)
    .onSnapshot(
      async (snapshot) => {
        for (const change of snapshot.docChanges()) {
          if (change.type !== "added" && change.type !== "modified") continue;
          const data = change.doc.data();
          if (data.status !== "APPROVED" && data.status !== "REJECTED") continue;
          try {
            await onDecision({ id: change.doc.id, ...data });
            await change.doc.ref.update({
              buyerNotified: true,
              updatedAt: FieldValue.serverTimestamp(),
            });
          } catch (err) {
            console.error("[notify-buyer] Error:", err.message);
          }
        }
      },
      (err) => console.error("[watchOrdersForBuyerNotifications] Error:", err.message)
    );
}
